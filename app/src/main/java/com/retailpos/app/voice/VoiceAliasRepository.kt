package com.retailpos.app.voice

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
enum class AliasTargetType {
    PRODUCT,
    CUSTOMER,
}

@Serializable
data class VoiceAliasEntry(
    val targetId: String,
    val targetType: AliasTargetType,
    val hitCount: Int = 1,
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
)

/**
 * Offline-first repository for merchant-learned spoken aliases and voice preferences.
 *
 * Persists aliases to `File(context.filesDir, "voice_aliases.json")` via `kotlinx.serialization.json`
 * (NO Room v3 migration). Stores voice locale and haptic toggle in `"retailpos_local_prefs"`.
 * Also supports a pure-Kotlin constructor (`storageFile = null`) for unit tests.
 */
class VoiceAliasRepository(
    private val storageFile: File? = null,
    private val prefs: SharedPreferences? = null,
    initialAliases: Map<String, VoiceAliasEntry> = emptyMap(),
) {
    private val lock = Any()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val aliases = LinkedHashMap<String, VoiceAliasEntry>(initialAliases)
    private var loaded = storageFile == null

    companion object {
        const val PREFS_NAME = "retailpos_local_prefs"
        const val KEY_VOICE_LOCALE = "voice_locale"
        const val KEY_VOICE_HAPTIC_ENABLED = "voice_haptic_enabled"
        const val DEFAULT_LOCALE = "hi-IN"
        const val ALIAS_FILE_NAME = "voice_aliases.json"

        val SUPPORTED_LOCALES: List<String> = listOf(
            "hi-IN",
            "en-IN",
            "te-IN",
            "ta-IN",
            "mr-IN",
            "kn-IN",
        )

        @Volatile
        private var instance: VoiceAliasRepository? = null

        fun getInstance(context: Context): VoiceAliasRepository {
            return instance ?: synchronized(this) {
                val appContext = context.applicationContext
                instance ?: VoiceAliasRepository(
                    storageFile = File(appContext.filesDir, ALIAS_FILE_NAME),
                    prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
                ).also { instance = it }
            }
        }
    }

    init {
        if (storageFile != null) {
            ioScope.launch {
                loadFromDisk()
            }
        }
    }

    fun getPreferredLocale(): String {
        val stored = prefs?.getString(KEY_VOICE_LOCALE, DEFAULT_LOCALE) ?: DEFAULT_LOCALE
        return if (stored in SUPPORTED_LOCALES) stored else DEFAULT_LOCALE
    }

    fun setPreferredLocale(locale: String) {
        val safeLocale = if (locale in SUPPORTED_LOCALES) locale else DEFAULT_LOCALE
        prefs?.edit()?.putString(KEY_VOICE_LOCALE, safeLocale)?.apply()
    }

    fun isHapticEnabled(): Boolean {
        return prefs?.getBoolean(KEY_VOICE_HAPTIC_ENABLED, true) ?: true
    }

    fun setHapticEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_VOICE_HAPTIC_ENABLED, enabled)?.apply()
    }

    fun lookup(spokenPhrase: String): VoiceAliasEntry? {
        val key = IndicTransliterator.kiranaPhoneticFold(spokenPhrase)
        if (key.isEmpty()) return null
        return synchronized(lock) { aliases[key] }
    }

    fun allAliases(): Map<String, VoiceAliasEntry> {
        return synchronized(lock) { LinkedHashMap(aliases) }
    }

    fun recordAlias(
        spokenPhrase: String,
        targetId: String,
        targetType: AliasTargetType,
    ): VoiceAliasEntry? {
        val key = IndicTransliterator.kiranaPhoneticFold(spokenPhrase)
        if (key.isEmpty() || targetId.isBlank()) return null

        val snapshot: Pair<VoiceAliasEntry, Map<String, VoiceAliasEntry>> = synchronized(lock) {
            val existing = aliases[key]
            val nextHitCount = if (existing != null && existing.targetId == targetId && existing.targetType == targetType) {
                existing.hitCount + 1
            } else {
                1
            }
            val updated = VoiceAliasEntry(
                targetId = targetId,
                targetType = targetType,
                hitCount = nextHitCount,
                updatedAtEpochMs = System.currentTimeMillis(),
            )
            aliases[key] = updated
            updated to LinkedHashMap(aliases)
        }

        if (storageFile != null) {
            ioScope.launch {
                saveSnapshotToDisk(snapshot.second)
            }
        }
        return snapshot.first
    }

    private fun loadFromDisk() {
        val file = storageFile ?: return
        synchronized(lock) {
            if (loaded) return
            loaded = true
            if (!file.exists()) return
            runCatching {
                val decoded = json.decodeFromString<Map<String, VoiceAliasEntry>>(file.readText())
                aliases.putAll(decoded)
            }
        }
    }

    private fun saveSnapshotToDisk(snapshot: Map<String, VoiceAliasEntry>) {
        val file = storageFile ?: return
        synchronized(lock) {
            runCatching {
                file.parentFile?.mkdirs()
                val tmpFile = File(file.parentFile, "${file.name}.tmp")
                try {
                    tmpFile.writeText(json.encodeToString(snapshot))
                    if (!tmpFile.renameTo(file)) {
                        tmpFile.copyTo(file, overwrite = true)
                    }
                } finally {
                    if (tmpFile.exists()) {
                        tmpFile.delete()
                    }
                }
            }
        }
    }
}
