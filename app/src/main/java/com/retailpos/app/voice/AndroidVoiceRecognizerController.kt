package com.retailpos.app.voice

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors

sealed interface VoiceRecognizerState {
    data object Idle : VoiceRecognizerState
    data class Listening(val rmsDb: Float = 0f, val partialText: String = "") : VoiceRecognizerState
    data class Result(val hypotheses: List<String>, val scores: FloatArray) : VoiceRecognizerState {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Result) return false
            return hypotheses == other.hypotheses && scores.contentEquals(other.scores)
        }

        override fun hashCode(): Int {
            return 31 * hypotheses.hashCode() + scores.contentHashCode()
        }
    }
    data class Error(val code: Int, val userFriendlyMessage: String) : VoiceRecognizerState
}

/**
 * Lifecycle-safe wrapper around Android [SpeechRecognizer] (0 KB native binaries).
 *
 * - Network-aware: uses standard `createSpeechRecognizer` without forcing `EXTRA_PREFER_OFFLINE`
 *   when online (critical for Indian grocery terms on Android 11 / Nokia 8.1 and devices without
 *   downloaded offline language packs), and enables offline/on-device recognition when offline.
 * - Automatic one-shot online fallback if an on-device recognizer reports `ERROR_LANGUAGE_UNAVAILABLE`
 *   or `ERROR_LANGUAGE_NOT_SUPPORTED` while internet is available.
 * - Rescues non-blank partial transcripts if `ERROR_NO_MATCH` / `ERROR_SPEECH_TIMEOUT` fires after
 *   speech was already partially recognized.
 * - Gates `EXTRA_BIASING_STRINGS` (top 100 SKU names) on API 33+ (`Build.VERSION_CODES.TIRAMISU`).
 * - NEVER auto-restarts in a tight loop on `ERROR_NO_MATCH` / `ERROR_SPEECH_TIMEOUT`.
 */
class AndroidVoiceRecognizerController(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val supportExecutor = Executors.newSingleThreadExecutor()
    private var recognizer: SpeechRecognizer? = null
    private var isUsingOnDevice = false
    private var isDestroyed = false
    private var latestPartialText = ""
    private var lastLocale = VoiceAliasRepository.DEFAULT_LOCALE
    private var lastBiasingSkuNames: List<String> = emptyList()
    private var lastSegmentedSession = false
    private var retriedOnlineFallback = false

    private val _state = MutableStateFlow<VoiceRecognizerState>(VoiceRecognizerState.Idle)
    val state: StateFlow<VoiceRecognizerState> = _state.asStateFlow()

    fun isRecognitionAvailable(): Boolean {
        return SpeechRecognizer.isRecognitionAvailable(appContext) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext))
    }

    fun startListening(
        locale: String = VoiceAliasRepository.DEFAULT_LOCALE,
        biasingSkuNames: List<String> = emptyList(),
        segmentedSession: Boolean = false,
    ) {
        runOnMain {
            if (isDestroyed) return@runOnMain
            if (!isRecognitionAvailable()) {
                _state.value = VoiceRecognizerState.Error(
                    code = SpeechRecognizer.ERROR_CLIENT,
                    userFriendlyMessage = "Speech recognition is not available on this device.",
                )
                return@runOnMain
            }

            lastLocale = locale
            lastBiasingSkuNames = biasingSkuNames
            lastSegmentedSession = segmentedSession
            retriedOnlineFallback = false

            val online = isNetworkConnected()
            val preferOffline = !online
            ensureRecognizer(preferOnDevice = preferOffline)
            val intent = buildRecognizerIntent(
                locale = locale,
                biasingSkuNames = biasingSkuNames,
                segmentedSession = segmentedSession,
                preferOffline = preferOffline,
            )
            latestPartialText = ""
            _state.value = VoiceRecognizerState.Listening(rmsDb = 0f, partialText = "")
            runCatching {
                recognizer?.startListening(intent)
            }.onFailure {
                _state.value = VoiceRecognizerState.Error(
                    code = SpeechRecognizer.ERROR_CLIENT,
                    userFriendlyMessage = "Could not start voice input. Please try again.",
                )
            }
        }
    }

    fun stopListening() {
        runOnMain {
            if (isDestroyed) return@runOnMain
            runCatching { recognizer?.stopListening() }
        }
    }

    fun cancel() {
        runOnMain {
            if (isDestroyed) return@runOnMain
            runCatching { recognizer?.cancel() }
            latestPartialText = ""
            _state.value = VoiceRecognizerState.Idle
        }
    }

    fun resetToIdle() {
        _state.value = VoiceRecognizerState.Idle
    }

    fun destroy() {
        runOnMain {
            isDestroyed = true
            runCatching { recognizer?.cancel() }
            runCatching { recognizer?.destroy() }
            recognizer = null
            runCatching { supportExecutor.shutdownNow() }
            _state.value = VoiceRecognizerState.Idle
        }
    }

    /**
     * Checks offline language pack availability on API 33+; invokes [onResult] with false on API <= 32.
     */
    fun checkOfflineLanguageSupport(
        locale: String,
        onResult: (installed: Boolean, supported: Boolean) -> Unit,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onResult(false, true)
            return
        }
        runOnMain {
            if (isDestroyed) {
                onResult(false, false)
                return@runOnMain
            }
            ensureRecognizer(preferOnDevice = true)
            val rec = recognizer
            if (rec == null) {
                onResult(false, false)
                return@runOnMain
            }
            checkSupportApi33(rec, locale, onResult)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun checkSupportApi33(
        rec: SpeechRecognizer,
        locale: String,
        onResult: (installed: Boolean, supported: Boolean) -> Unit,
    ) {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
        }
        try {
            rec.checkRecognitionSupport(
                intent,
                supportExecutor,
                object : RecognitionSupportCallback {
                    override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                        val installed = recognitionSupport.installedOnDeviceLanguages.any {
                            it.equals(locale, ignoreCase = true)
                        }
                        val supported = installed || recognitionSupport.supportedOnDeviceLanguages.any {
                            it.equals(locale, ignoreCase = true)
                        }
                        onResult(installed, supported)
                    }

                    override fun onError(error: Int) {
                        onResult(false, false)
                    }
                },
            )
        } catch (_: Throwable) {
            onResult(false, false)
        }
    }

    /**
     * Triggers offline speech model download on API 34+ (or no-arg API 33); safe no-op on API <= 32.
     */
    fun triggerModelDownload(
        locale: String,
        onComplete: (success: Boolean) -> Unit = {},
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onComplete(false)
            return
        }
        runOnMain {
            if (isDestroyed) {
                onComplete(false)
                return@runOnMain
            }
            ensureRecognizer(preferOnDevice = true)
            val rec = recognizer ?: run {
                onComplete(false)
                return@runOnMain
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                triggerDownloadApi34(rec, intent, onComplete)
            } else {
                triggerDownloadApi33(rec, intent, onComplete)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun triggerDownloadApi34(
        rec: SpeechRecognizer,
        intent: Intent,
        onComplete: (success: Boolean) -> Unit,
    ) {
        try {
            rec.triggerModelDownload(
                intent,
                supportExecutor,
                object : ModelDownloadListener {
                    override fun onProgress(completedPercent: Int) = Unit
                    override fun onSuccess() {
                        onComplete(true)
                    }
                    override fun onScheduled() {
                        onComplete(true)
                    }
                    override fun onError(error: Int) {
                        onComplete(false)
                    }
                },
            )
        } catch (_: Throwable) {
            onComplete(false)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun triggerDownloadApi33(
        rec: SpeechRecognizer,
        intent: Intent,
        onComplete: (success: Boolean) -> Unit,
    ) {
        runCatching { rec.triggerModelDownload(intent) }
        onComplete(true)
    }

    private fun isNetworkConnected(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(false)
    }

    private fun ensureRecognizer(preferOnDevice: Boolean) {
        val wantOnDevice = preferOnDevice &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)

        if (recognizer != null && isUsingOnDevice == wantOnDevice) return

        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null

        val created = if (wantOnDevice) {
            isUsingOnDevice = true
            createOnDeviceRecognizerApi31()
        } else {
            isUsingOnDevice = false
            SpeechRecognizer.createSpeechRecognizer(appContext)
        }
        created.setRecognitionListener(listener)
        recognizer = created
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun createOnDeviceRecognizerApi31(): SpeechRecognizer {
        return SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
    }

    private fun buildRecognizerIntent(
        locale: String,
        biasingSkuNames: List<String>,
        segmentedSession: Boolean,
        preferOffline: Boolean,
    ): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, locale)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            if (preferOffline) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (biasingSkuNames.isNotEmpty()) {
                    putStringArrayListExtra(
                        RecognizerIntent.EXTRA_BIASING_STRINGS,
                        ArrayList(biasingSkuNames.take(100)),
                    )
                }
                if (segmentedSession) {
                    putExtra(
                        RecognizerIntent.EXTRA_SEGMENTED_SESSION,
                        RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS,
                    )
                }
            }
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (!isDestroyed) {
                _state.value = VoiceRecognizerState.Listening(rmsDb = 0f, partialText = latestPartialText)
            }
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            if (!isDestroyed) {
                val cur = _state.value
                if (cur is VoiceRecognizerState.Listening) {
                    _state.value = cur.copy(rmsDb = rmsdB)
                }
            }
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() = Unit

        override fun onError(error: Int) {
            if (isDestroyed) return

            // Rescue partial transcript if the user already spoke recognizable words before timeout/no-match
            if ((error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) &&
                latestPartialText.isNotBlank()
            ) {
                val rescued = latestPartialText.trim()
                latestPartialText = ""
                _state.value = VoiceRecognizerState.Result(
                    hypotheses = listOf(rescued),
                    scores = floatArrayOf(0.85f),
                )
                return
            }

            // One-shot online fallback if an on-device language pack is missing while online
            if ((error == ERROR_LANGUAGE_UNAVAILABLE || error == ERROR_LANGUAGE_NOT_SUPPORTED) &&
                isUsingOnDevice && !retriedOnlineFallback && isNetworkConnected()
            ) {
                retriedOnlineFallback = true
                ensureRecognizer(preferOnDevice = false)
                val retryIntent = buildRecognizerIntent(
                    locale = lastLocale,
                    biasingSkuNames = lastBiasingSkuNames,
                    segmentedSession = lastSegmentedSession,
                    preferOffline = false,
                )
                latestPartialText = ""
                _state.value = VoiceRecognizerState.Listening(rmsDb = 0f, partialText = "")
                runCatching { recognizer?.startListening(retryIntent) }
                return
            }

            // NEVER auto-restart in a tight loop on ERROR_NO_MATCH / ERROR_SPEECH_TIMEOUT.
            _state.value = VoiceRecognizerState.Error(
                code = error,
                userFriendlyMessage = friendlyErrorMessage(error),
            )
        }

        override fun onResults(results: Bundle?) {
            if (isDestroyed) return
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                .filter { it.isNotBlank() }
            val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                ?: FloatArray(matches.size) { 0f }
            if (matches.isEmpty()) {
                if (latestPartialText.isNotBlank()) {
                    val rescued = latestPartialText.trim()
                    latestPartialText = ""
                    _state.value = VoiceRecognizerState.Result(
                        hypotheses = listOf(rescued),
                        scores = floatArrayOf(0.85f),
                    )
                } else {
                    _state.value = VoiceRecognizerState.Error(
                        code = SpeechRecognizer.ERROR_NO_MATCH,
                        userFriendlyMessage = friendlyErrorMessage(SpeechRecognizer.ERROR_NO_MATCH),
                    )
                }
            } else {
                latestPartialText = ""
                _state.value = VoiceRecognizerState.Result(matches, scores)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (isDestroyed) return
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (partial.isNotBlank()) {
                latestPartialText = partial
                val cur = _state.value
                val rms = if (cur is VoiceRecognizerState.Listening) cur.rmsDb else 0f
                _state.value = VoiceRecognizerState.Listening(rmsDb = rms, partialText = partial)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun friendlyErrorMessage(code: Int): String {
        return when (code) {
            ERROR_LANGUAGE_UNAVAILABLE -> "Offline voice pack not downloaded for this language. Connect to internet or download the voice pack."
            ERROR_LANGUAGE_NOT_SUPPORTED -> "Selected language is not supported on this device."
            SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap mic to try again."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard. Tap mic when ready."
            SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error. Please check mic permissions."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required for voice billing."
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error. Check connection or use an offline voice pack."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice recognizer is busy. Wait a moment and try again."
            else -> "Voice input error ($code). Tap mic to try again."
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        // Explicit constants matching Android API 31+ codes for clarity on API 30 compile targets
        const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
        const val ERROR_LANGUAGE_UNAVAILABLE = 13
    }
}
