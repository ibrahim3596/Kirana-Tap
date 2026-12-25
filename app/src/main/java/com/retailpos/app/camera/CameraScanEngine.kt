package com.retailpos.app.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import android.util.Size
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.retailpos.app.ui.theme.LocalRetailSemanticColors
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.retailpos.app.domain.RetailUnits
import com.retailpos.app.ui.theme.RetailRadii
import com.retailpos.app.ui.theme.RetailSpacing
import android.hardware.camera2.CaptureRequest
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.ZoomSuggestionOptions
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

private const val DUPLICATE_SCAN_COOLDOWN_MS = 1_500L
private const val CONTINUOUS_OCR_INTERVAL_MS = 450L
private const val AUTO_PAUSE_NO_DETECTION_MS = 45_000L
private const val INVERTED_RETRY_FRAME_INTERVAL = 4

private data class FrameQuality(
    val meanLuma: Int,
    val blownOutRatio: Float,
    val sharpnessScore: Float,
) {
    val isLowLight: Boolean get() = meanLuma < 55
    val hasGlare: Boolean get() = blownOutRatio > 0.25f
}

private data class YPlaneSnapshot(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
    val rowStride: Int,
    val pixelStride: Int,
)

private data class DecodedCodeBundle(
    val barcode: String? = null,
    val eInvoiceQr: GstEInvoiceQrData? = null,
    val route: ScannedCodeRoute? = null,
)

private fun copyYPlaneSnapshot(imageProxy: ImageProxy): YPlaneSnapshot? {
    val plane = imageProxy.planes.firstOrNull() ?: return null
    val buffer = plane.buffer
    val remaining = buffer.remaining()
    if (remaining <= 0) return null
    val bytes = ByteArray(remaining)
    val dup = buffer.duplicate()
    dup.get(bytes)
    return YPlaneSnapshot(
        bytes = bytes,
        width = imageProxy.width,
        height = imageProxy.height,
        rowStride = plane.rowStride,
        pixelStride = plane.pixelStride.coerceAtLeast(1),
    )
}

/**
 * Zero-allocation glare-aware 4-neighbor Laplacian sharpness estimator operating
 * directly on CameraX `planes[0].buffer` without copying ~921 KB per frame.
 */
private fun analyzeLumaAndSharpness(imageProxy: ImageProxy): FrameQuality {
    val plane = imageProxy.planes.firstOrNull() ?: return FrameQuality(128, 0f, 0f)
    val metrics = CameraFramePreprocessor.computeGlareAwareSharpness(
        yBuffer = plane.buffer,
        width = imageProxy.width,
        height = imageProxy.height,
        rowStride = plane.rowStride,
        pixelStride = plane.pixelStride.coerceAtLeast(1),
    )
    return FrameQuality(
        meanLuma = metrics.meanLuma,
        blownOutRatio = metrics.glareRatio,
        sharpnessScore = metrics.sharpnessScore,
    )
}

/**
 * Subtle glare-safe EV compensation step with dead-band hysteresis:
 * drops to `-1` when `glareRatio > 0.28f` (`-2` when `> 0.45f`),
 * restores to `0` when `< 0.18f`, and holds steady in between.
 */
private fun applyGlareSafeExposureCompensation(
    camera: Camera?,
    glareRatio: Float,
) {
    val cam = camera ?: return
    val exposureState = cam.cameraInfo.exposureState
    if (!exposureState.isExposureCompensationSupported) return
    val range = exposureState.exposureCompensationRange
    val current = exposureState.exposureCompensationIndex
    val rawTarget = when {
        glareRatio > 0.45f -> -2
        glareRatio > 0.28f -> -1
        glareRatio < 0.18f -> 0
        else -> current
    }
    val target = rawTarget.coerceIn(range.lower, range.upper)
    if (current != target) {
        runCatching { cam.cameraControl.setExposureCompensationIndex(target) }
    }
}

private fun pickPriorityBarcodeRoute(barcodes: List<Barcode>): DecodedCodeBundle {
    var firstEInvoice: GstEInvoiceQrData? = null
    var firstEInvoiceRoute: ScannedCodeRoute.GstEInvoice? = null
    val retailCandidates = mutableListOf<Pair<String, ScannedCodeRoute>>()

    for (item in barcodes) {
        val raw = item.rawValue?.trim()?.takeIf { it.isNotEmpty() } ?: continue
        when (val route = GstEInvoiceQrParser.classifyScannedCode(raw, item.format)) {
            is ScannedCodeRoute.GstEInvoice -> {
                if (firstEInvoice == null) {
                    firstEInvoice = route.data
                    firstEInvoiceRoute = route
                }
            }
            is ScannedCodeRoute.StandardBarcode -> {
                retailCandidates.add(route.barcode to route)
            }
            is ScannedCodeRoute.WeighingScaleEan -> {
                retailCandidates.add(route.ean to route)
            }
            is ScannedCodeRoute.Gs1Structured -> {
                val normalized = if (route.gtin.length == 14 && route.gtin.startsWith("0")) {
                    route.gtin.substring(1)
                } else {
                    route.gtin
                }
                retailCandidates.add(normalized to route)
            }
            is ScannedCodeRoute.UpiPayment,
            is ScannedCodeRoute.Unknown -> Unit
        }
    }

    val chosenRetail = retailCandidates.firstOrNull { it.first.length == 13 || it.first.length == 12 }
        ?: retailCandidates.firstOrNull()

    return DecodedCodeBundle(
        barcode = chosenRetail?.first,
        eInvoiceQr = firstEInvoice,
        route = chosenRetail?.second ?: firstEInvoiceRoute,
    )
}

private fun pickPriorityBarcode(barcodes: List<Barcode>): String? =
    pickPriorityBarcodeRoute(barcodes).barcode

private class BoundCameraHandle {
    @Volatile var provider: ProcessCameraProvider? = null
    @Volatile var useCases: List<UseCase> = emptyList()
    @Volatile var camera: Camera? = null

    fun disableTorch() {
        runCatching { camera?.cameraControl?.enableTorch(false) }
    }

    fun unbind() {
        val currentProvider = provider
        val bound = useCases
        useCases = emptyList()
        camera = null
        if (currentProvider != null && bound.isNotEmpty()) {
            runCatching { currentProvider.unbind(*bound.toTypedArray()) }
        }
    }
}

@Composable
private fun ObserveCameraPermissionOnResume(
    context: Context,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    onPermissionChecked: (Boolean) -> Unit,
) {
    val latestCallback by rememberUpdatedState(onPermissionChecked)
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                latestCallback(granted)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

@Composable
fun LiveBarcodeScannerCard(
    title: String,
    subtitle: String,
    heightDp: Int = 220,
    autoPauseMillis: Long = 0L,
    onBarcodeDetected: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val latestCallback by rememberUpdatedState(onBarcodeDetected)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    ObserveCameraPermissionOnResume(context, lifecycleOwner) { granted ->
        hasCameraPermission = granted
    }
    var cameraUnavailable by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var lastCode by remember { mutableStateOf<String?>(null) }
    var lastScanAtMs by remember { mutableLongStateOf(0L) }
    var isPaused by remember { mutableStateOf(false) }
    var activityTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(autoPauseMillis, isPaused, activityTick) {
        if (autoPauseMillis > 0L && !isPaused) {
            kotlinx.coroutines.delay(autoPauseMillis)
            isPaused = true
        }
    }

    var permissionDenied by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) permissionDenied = true
    }

    val toneGenerator = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60) }.getOrNull()
    }
    DisposableEffect(Unit) {
        onDispose { toneGenerator?.release() }
    }

    if (!hasCameraPermission || cameraUnavailable) {
        CameraFallbackCard(
            title = title,
            subtitle = if (cameraUnavailable) "No camera lens detected · use manual entry below." else subtitle,
            isCapture = false,
            heightDp = heightDp,
            showGrantButton = !hasCameraPermission,
            showOpenSettings = !hasCameraPermission && permissionDenied,
            onGrantCamera = { permissionLauncher.launch(Manifest.permission.CAMERA) }
        )
        return
    }

    val executor = remember { Executors.newSingleThreadExecutor() }
    val isDisposed = remember { AtomicBoolean(false) }
    val activeTasks = remember { java.util.concurrent.atomic.AtomicInteger(0) }
    val cameraHandle = remember { BoundCameraHandle() }
    val barcodeClient = remember(cameraHandle) {
        val zoomOptions = ZoomSuggestionOptions.Builder { suggestedZoom ->
            val camera = cameraHandle.camera ?: return@Builder false
            val zoomState = camera.cameraInfo.zoomState.value ?: return@Builder false
            val clamped = suggestedZoom.coerceIn(zoomState.minZoomRatio, zoomState.maxZoomRatio)
            runCatching { camera.cameraControl.setZoomRatio(clamped) }.isSuccess
        }
            .setMaxSupportedZoomRatio(4f)
            .build()
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_QR_CODE,
            )
            .setZoomSuggestionOptions(zoomOptions)
            .build()
        BarcodeScanning.getClient(options)
    }
    val cleanupIfIdle = remember(executor, barcodeClient) {
        {
            if (isDisposed.get() && activeTasks.get() <= 0) {
                runCatching { barcodeClient.close() }
                runCatching { executor.shutdown() }
            }
        }
    }

    DisposableEffect(Unit) {
        isDisposed.set(false)
        onDispose {
            isDisposed.set(true)
            cameraHandle.disableTorch()
            cameraHandle.unbind()
            cleanupIfIdle()
        }
    }

    var previewView by remember { mutableStateOf<PreviewView?>(null) }

    LaunchedEffect(previewView, lifecycleOwner, isPaused) {
        if (isPaused) {
            cameraHandle.disableTorch()
            cameraHandle.unbind()
            boundCamera = null
            torchEnabled = false
            return@LaunchedEffect
        }
        val pv = previewView ?: return@LaunchedEffect
        bindCameraAnalysis(
            context = context,
            lifecycleOwner = lifecycleOwner,
            previewView = pv,
            executor = executor,
            handle = cameraHandle,
            isDisposed = isDisposed,
            onCameraBound = { camera ->
                cameraHandle.camera = camera
                boundCamera = camera
            },
            onCameraFailed = { cameraUnavailable = true }
        ) { imageProxy ->
            activeTasks.incrementAndGet()
            analyzeBarcodeFrame(
                imageProxy = imageProxy,
                scanner = barcodeClient,
                isDisposed = isDisposed,
                onTaskDone = {
                    activeTasks.decrementAndGet()
                    cleanupIfIdle()
                },
            ) { detected ->
                val now = SystemClock.elapsedRealtime()
                if (detected != lastCode || now - lastScanAtMs >= DUPLICATE_SCAN_COOLDOWN_MS) {
                    lastCode = detected
                    lastScanAtMs = now
                    activityTick++
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 90) }
                    latestCallback(detected)
                }
            }
        }
    }

    LaunchedEffect(boundCamera, torchEnabled) {
        boundCamera?.cameraControl?.enableTorch(torchEnabled)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(RoundedCornerShape(RetailRadii.card))
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PreviewView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }.also { previewView = it }
            }
        )
        if (isPaused) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0F172A).copy(alpha = 0.88f))
                    .clickable {
                        isPaused = false
                        activityTick++
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCodeScanner,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        "Scanner paused · Tap to resume",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        } else if (boundCamera?.cameraInfo?.hasFlashUnit() == true) {
            IconButton(
                onClick = { torchEnabled = !torchEnabled },
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = Color.Black.copy(alpha = 0.55f),
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            ) {
                Icon(
                    imageVector = if (torchEnabled) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                    contentDescription = if (torchEnabled) "Turn off flash" else "Turn on flash"
                )
            }
        }
    }
}

@Composable
fun LiveProductCaptureCard(
    title: String,
    subtitle: String,
    captureTriggerSeq: Int = 0,
    onResult: (ParsedProductSuggestion) -> Unit,
    onCaptureUnavailable: () -> Unit,
    accumulatedSuggestion: ParsedProductSuggestion? = null,
    onThumbnailCaptured: (String) -> Unit = {},
    isScanning: Boolean = true,
    scanBarcodeOnly: Boolean = false,
    lockPulseSeq: Int = 0,
    coachingText: String = "",
    thumbnailSessionSeq: Int = 0,
    onBarcodeLocked: (String) -> Unit = {},
    onResumeRequested: () -> Unit = {},
    onEInvoiceQrDetected: (GstEInvoiceQrData) -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val semantic = LocalRetailSemanticColors.current
    val latestOnResult by rememberUpdatedState(onResult)
    val latestOnUnavailable by rememberUpdatedState(onCaptureUnavailable)
    val latestOnThumbnail by rememberUpdatedState(onThumbnailCaptured)
    val latestOnBarcodeLocked by rememberUpdatedState(onBarcodeLocked)
    val latestOnResume by rememberUpdatedState(onResumeRequested)
    val latestOnEInvoiceQr by rememberUpdatedState(onEInvoiceQrDetected)
    val latestIsScanning by rememberUpdatedState(isScanning)
    val latestScanBarcodeOnly by rememberUpdatedState(scanBarcodeOnly)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    ObserveCameraPermissionOnResume(context, lifecycleOwner) { granted ->
        hasCameraPermission = granted
    }
    var cameraUnavailable by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var zoomRatio by remember { mutableStateOf(1f) }
    var lockPulseActive by remember { mutableStateOf(false) }
    var lastLockPulseSeq by remember { mutableIntStateOf(lockPulseSeq) }
    var isLowLight by remember { mutableStateOf(false) }
    var hasGlare by remember { mutableStateOf(false) }
    var idlePaused by remember { mutableStateOf(false) }
    val lastDetectionAtMs = remember { java.util.concurrent.atomic.AtomicLong(SystemClock.elapsedRealtime()) }
    val lastOcrAtMs = remember { java.util.concurrent.atomic.AtomicLong(0L) }
    val thumbnailCapturedForSession = remember(thumbnailSessionSeq) { AtomicBoolean(false) }
    val hasFrontThumbnailForSession = remember(thumbnailSessionSeq) { AtomicBoolean(false) }
    val bestFrontSideScoreForSession = remember(thumbnailSessionSeq) { AtomicInteger(0) }
    val consecutiveEmptyBarcodeFrames = remember(thumbnailSessionSeq) { AtomicInteger(0) }
    val pendingManualCapture = remember { AtomicBoolean(false) }
    var lastHandledSeq by remember { mutableStateOf(captureTriggerSeq) }

    DisposableEffect(view, isScanning, idlePaused) {
        view.keepScreenOn = isScanning && !idlePaused
        onDispose {
            view.keepScreenOn = false
        }
    }

    LaunchedEffect(isScanning, idlePaused) {
        if (!isScanning || idlePaused) {
            torchEnabled = false
            runCatching { boundCamera?.cameraControl?.enableTorch(false) }
        }
    }

    LaunchedEffect(isScanning) {
        if (isScanning) {
            idlePaused = false
            lastDetectionAtMs.set(SystemClock.elapsedRealtime())
        }
    }

    LaunchedEffect(isScanning, idlePaused) {
        if (isScanning && !idlePaused) {
            while (true) {
                delay(2_000L)
                if (SystemClock.elapsedRealtime() - lastDetectionAtMs.get() >= AUTO_PAUSE_NO_DETECTION_MS) {
                    idlePaused = true
                    break
                }
            }
        }
    }

    LaunchedEffect(lockPulseSeq) {
        if (lockPulseSeq > lastLockPulseSeq) {
            lastLockPulseSeq = lockPulseSeq
            lockPulseActive = true
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            delay(500L)
            lockPulseActive = false
        }
    }

    LaunchedEffect(captureTriggerSeq, hasCameraPermission, cameraUnavailable) {
        if (captureTriggerSeq > lastHandledSeq) {
            lastHandledSeq = captureTriggerSeq
            if (!hasCameraPermission || cameraUnavailable) {
                latestOnUnavailable()
            } else {
                idlePaused = false
                lastDetectionAtMs.set(SystemClock.elapsedRealtime())
                pendingManualCapture.set(true)
            }
        }
    }

    var permissionDenied by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) permissionDenied = true
    }

    if (!hasCameraPermission || cameraUnavailable) {
        CameraFallbackCard(
            title = title,
            subtitle = if (cameraUnavailable) "No camera lens detected · enter details manually below." else subtitle,
            isCapture = true,
            heightDp = 205,
            showGrantButton = !hasCameraPermission,
            showOpenSettings = !hasCameraPermission && permissionDenied,
            onGrantCamera = { permissionLauncher.launch(Manifest.permission.CAMERA) }
        )
        return
    }

    val executor = remember { Executors.newSingleThreadExecutor() }
    val isDisposed = remember { AtomicBoolean(false) }
    val activeTasks = remember { java.util.concurrent.atomic.AtomicInteger(0) }
    val cameraHandle = remember { BoundCameraHandle() }
    val barcodeClient = remember(cameraHandle) {
        val zoomOptions = ZoomSuggestionOptions.Builder { suggestedZoom ->
            val camera = cameraHandle.camera ?: return@Builder false
            val zoomState = camera.cameraInfo.zoomState.value ?: return@Builder false
            val clamped = suggestedZoom.coerceIn(zoomState.minZoomRatio, zoomState.maxZoomRatio)
            runCatching { camera.cameraControl.setZoomRatio(clamped) }.isSuccess
        }
            .setMaxSupportedZoomRatio(4f)
            .build()
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_QR_CODE,
            )
            .setZoomSuggestionOptions(zoomOptions)
            .build()
        BarcodeScanning.getClient(options)
    }
    val textClient = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    val cleanupIfIdle = remember(executor, barcodeClient, textClient) {
        {
            if (isDisposed.get() && activeTasks.get() <= 0) {
                runCatching { barcodeClient.close() }
                runCatching { textClient.close() }
                runCatching { executor.shutdown() }
            }
        }
    }

    DisposableEffect(Unit) {
        isDisposed.set(false)
        onDispose {
            isDisposed.set(true)
            cameraHandle.disableTorch()
            cameraHandle.unbind()
            cleanupIfIdle()
        }
    }

    var previewView by remember { mutableStateOf<PreviewView?>(null) }

    LaunchedEffect(previewView, lifecycleOwner, idlePaused) {
        if (idlePaused) {
            cameraHandle.disableTorch()
            cameraHandle.unbind()
            boundCamera = null
            torchEnabled = false
            return@LaunchedEffect
        }
        val pv = previewView ?: return@LaunchedEffect
        bindCameraAnalysis(
            context = context,
            lifecycleOwner = lifecycleOwner,
            previewView = pv,
            executor = executor,
            handle = cameraHandle,
            isDisposed = isDisposed,
            onCameraBound = { camera ->
                cameraHandle.camera = camera
                boundCamera = camera
            },
            onCameraFailed = { cameraUnavailable = true }
        ) { imageProxy ->
            val manualForce = pendingManualCapture.compareAndSet(true, false)
            if (!manualForce && (!latestIsScanning || idlePaused)) {
                imageProxy.close()
                return@bindCameraAnalysis
            }
            val quality = analyzeLumaAndSharpness(imageProxy)
            val mainExecutor = ContextCompat.getMainExecutor(context)
            mainExecutor.execute {
                isLowLight = quality.isLowLight
                hasGlare = quality.hasGlare
                applyGlareSafeExposureCompensation(cameraHandle.camera, quality.blownOutRatio)
            }
            val now = SystemClock.elapsedRealtime()
            val shouldAttemptOcr = manualForce || (
                !latestScanBarcodeOnly &&
                    !quality.hasGlare &&
                    (now - lastOcrAtMs.get() >= CONTINUOUS_OCR_INTERVAL_MS)
                )
            if (shouldAttemptOcr) {
                lastOcrAtMs.set(now)
            }
            activeTasks.incrementAndGet()
            analyzeProductPackFrame(
                context = context,
                imageProxy = imageProxy,
                frameQuality = quality,
                barcodeClient = barcodeClient,
                textClient = textClient,
                executor = executor,
                isDisposed = isDisposed,
                runOcr = shouldAttemptOcr,
                shouldCaptureThumbnail = !thumbnailCapturedForSession.get() && (manualForce || quality.sharpnessScore >= 8f),
                hasFrontThumbnail = hasFrontThumbnailForSession,
                bestFrontScore = bestFrontSideScoreForSession,
                consecutiveEmptyBarcodeFrames = consecutiveEmptyBarcodeFrames,
                onThumbnailGatePassed = { thumbnailCapturedForSession.set(true) },
                onBarcodeHit = { code ->
                    lastDetectionAtMs.set(SystemClock.elapsedRealtime())
                    latestOnBarcodeLocked(code)
                },
                onEInvoiceQrHit = { qrData ->
                    lastDetectionAtMs.set(SystemClock.elapsedRealtime())
                    latestOnEInvoiceQr(qrData)
                },
                onResult = { suggestion ->
                    if (!suggestion.isLowConfidence ||
                        suggestion.barcode.isNotBlank() ||
                        suggestion.mrpPaise != null ||
                        suggestion.eInvoiceQr != null
                    ) {
                        lastDetectionAtMs.set(SystemClock.elapsedRealtime())
                    }
                    latestOnResult(suggestion)
                },
                onThumbnailCaptured = latestOnThumbnail,
                onTaskDone = {
                    activeTasks.decrementAndGet()
                    cleanupIfIdle()
                },
            )
        }
    }

    val bracketColor = if (lockPulseActive) semantic.success else Color.White.copy(alpha = 0.78f)
    val effectiveCoaching = when {
        idlePaused -> "Paused to save battery · Tap to resume"
        hasGlare -> "Tilt pack to reduce glare"
        coachingText.isNotBlank() -> coachingText
        else -> "Point at front of pack or barcode"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(205.dp)
            .clip(RoundedCornerShape(RetailRadii.card))
            .clickable(enabled = idlePaused) {
                idlePaused = false
                lastDetectionAtMs.set(SystemClock.elapsedRealtime())
                latestOnResume()
            }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                var scaleDetector: ScaleGestureDetector? = null
                PreviewView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    scaleDetector = ScaleGestureDetector(
                        ctx,
                        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                            override fun onScale(detector: ScaleGestureDetector): Boolean {
                                val camera = boundCamera ?: return false
                                val state = camera.cameraInfo.zoomState.value ?: return false
                                val nextZoom = (state.zoomRatio * detector.scaleFactor)
                                    .coerceIn(state.minZoomRatio, state.maxZoomRatio)
                                zoomRatio = nextZoom
                                runCatching { camera.cameraControl.setZoomRatio(nextZoom) }
                                return true
                            }
                        }
                    )
                    setOnTouchListener { view, event ->
                        scaleDetector?.onTouchEvent(event)
                        when (event.action) {
                            MotionEvent.ACTION_DOWN -> true
                            MotionEvent.ACTION_UP -> {
                                val camera = boundCamera
                                if (camera != null && scaleDetector?.isInProgress != true) {
                                    val point = meteringPointFactory.createPoint(event.x, event.y)
                                    val action = FocusMeteringAction.Builder(point)
                                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                        .build()
                                    runCatching { camera.cameraControl.startFocusAndMetering(action) }
                                }
                                view.performClick()
                                true
                            }
                            else -> true
                        }
                    }
                }.also { previewView = it }
            }
        )
        // Corner-bracket viewfinder overlay (pulses emerald on lock)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val inset = 22.dp.toPx()
            val len = 24.dp.toPx()
            val stroke = (if (lockPulseActive) 3.dp else 2.dp).toPx()
            // Top-left
            drawLine(bracketColor, Offset(inset, inset), Offset(inset + len, inset), stroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(inset, inset), Offset(inset, inset + len), stroke, StrokeCap.Round)
            // Top-right
            drawLine(bracketColor, Offset(size.width - inset - len, inset), Offset(size.width - inset, inset), stroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(size.width - inset, inset), Offset(size.width - inset, inset + len), stroke, StrokeCap.Round)
            // Bottom-left
            drawLine(bracketColor, Offset(inset, size.height - inset), Offset(inset + len, size.height - inset), stroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(inset, size.height - inset - len), Offset(inset, size.height - inset), stroke, StrokeCap.Round)
            // Bottom-right
            drawLine(bracketColor, Offset(size.width - inset - len, size.height - inset), Offset(size.width - inset, size.height - inset), stroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(size.width - inset, size.height - inset - len), Offset(size.width - inset, size.height - inset), stroke, StrokeCap.Round)
        }
        // Live coaching pill (TopStart)
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp),
            color = if (lockPulseActive) semantic.success else Color.Black.copy(alpha = 0.55f),
            shape = RoundedCornerShape(100.dp)
        ) {
            Text(
                text = effectiveCoaching,
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
        // Low-light flash prompt pill
        val hasFlash = boundCamera?.cameraInfo?.hasFlashUnit() == true
        if (hasFlash && isLowLight && !torchEnabled && isScanning && !idlePaused) {
            Surface(
                onClick = {
                    torchEnabled = true
                    runCatching { boundCamera?.cameraControl?.enableTorch(true) }
                },
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 16.dp),
                color = semantic.marigold,
                shape = RoundedCornerShape(100.dp)
            ) {
                Text(
                    text = "Low light · Flash?",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
        // TopEnd controls: 1x/2x zoom pill + Torch toggle
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = {
                    val camera = boundCamera ?: return@Surface
                    val state = camera.cameraInfo.zoomState.value ?: return@Surface
                    val next = if (zoomRatio < 1.5f) 2f.coerceAtMost(state.maxZoomRatio) else 1f.coerceAtLeast(state.minZoomRatio)
                    zoomRatio = next
                    runCatching { camera.cameraControl.setZoomRatio(next) }
                },
                color = Color.Black.copy(alpha = 0.45f),
                shape = RoundedCornerShape(100.dp)
            ) {
                Text(
                    text = if (zoomRatio >= 1.5f) "2x" else "1x",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            if (hasFlash) {
                IconButton(
                    onClick = {
                        val next = !torchEnabled
                        torchEnabled = next
                        runCatching { boundCamera?.cameraControl?.enableTorch(next) }
                    },
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.45f),
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = if (torchEnabled) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                        contentDescription = if (torchEnabled) "Turn off flash" else "Turn on flash"
                    )
                }
            }
        }
        if (idlePaused) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(100.dp)
                ) {
                    Text(
                        "Tap to resume scanner",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
        if (accumulatedSuggestion != null) {
            val chips = listOf(
                "Name" to (accumulatedSuggestion.fieldConfidence["name"] ?: 0f),
                "Brand" to (accumulatedSuggestion.fieldConfidence["brand"] ?: 0f),
                "Pack" to (accumulatedSuggestion.fieldConfidence["packVariant"] ?: 0f),
                "MRP" to (accumulatedSuggestion.fieldConfidence["mrp"] ?: 0f),
                "Barcode" to (accumulatedSuggestion.fieldConfidence["barcode"] ?: 0f),
            ).filter { it.second > 0f }
            if (chips.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    chips.forEach { (label, score) ->
                        val isHigh = score >= 0.8f
                        Surface(
                            color = if (isHigh) semantic.success else semantic.marigold,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isHigh) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                                Text(
                                    text = label,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraFallbackCard(
    title: String,
    subtitle: String,
    isCapture: Boolean,
    heightDp: Int,
    showGrantButton: Boolean,
    showOpenSettings: Boolean,
    onGrantCamera: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(RetailRadii.card),
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(RetailSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (isCapture) Icons.Rounded.PhotoCamera else Icons.Rounded.QrCodeScanner,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(title, fontWeight = FontWeight.Bold)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (showGrantButton) {
                val ctx = LocalContext.current
                Row(horizontalArrangement = Arrangement.Center) {
                    TextButton(onClick = onGrantCamera) {
                        Text("Enable camera")
                    }
                    if (showOpenSettings) {
                        TextButton(onClick = {
                            val intent = android.content.Intent(
                                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.fromParts("package", ctx.packageName, null)
                            ).apply {
                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            ctx.startActivity(intent)
                        }) {
                            Text("Open Settings")
                        }
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
private fun bindCameraAnalysis(
    context: Context,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    previewView: PreviewView,
    executor: java.util.concurrent.ExecutorService,
    handle: BoundCameraHandle,
    isDisposed: AtomicBoolean,
    onCameraBound: (Camera) -> Unit,
    onCameraFailed: () -> Unit,
    analyzer: (ImageProxy) -> Unit
) {
    val providerFuture = ProcessCameraProvider.getInstance(context)
    providerFuture.addListener(
        {
            if (isDisposed.get()) return@addListener
            runCatching {
                val cameraProvider = providerFuture.get()
                handle.provider = cameraProvider
                if (!cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                    onCameraFailed()
                    return@addListener
                }
                handle.unbind()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val resolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1280, 720),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
                val analysisBuilder = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                // Indian 50 Hz LED/fluorescent tube anti-flicker tuning via Camera2Interop.
                Camera2Interop.Extender(analysisBuilder).setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_ANTIBANDING_MODE,
                    CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_50HZ,
                )
                val analysis = analysisBuilder
                    .build()
                    .also { it.setAnalyzer(executor, analyzer) }
                val camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
                handle.useCases = listOf(preview, analysis)
                onCameraBound(camera)
            }.onFailure {
                onCameraFailed()
            }
        },
        ContextCompat.getMainExecutor(context)
    )
}

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
private fun analyzeBarcodeFrame(
    imageProxy: ImageProxy,
    scanner: com.google.mlkit.vision.barcode.BarcodeScanner,
    isDisposed: AtomicBoolean,
    onTaskDone: () -> Unit = {},
    onBarcode: (String) -> Unit
) {
    if (isDisposed.get()) {
        imageProxy.close()
        onTaskDone()
        return
    }
    val mediaImage = imageProxy.image
    if (mediaImage == null) {
        imageProxy.close()
        onTaskDone()
        return
    }
    try {
        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        scanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                if (isDisposed.get()) return@addOnSuccessListener
                val match = pickPriorityBarcode(barcodes)
                if (match != null) onBarcode(match)
            }
            .addOnCompleteListener {
                imageProxy.close()
                onTaskDone()
            }
    } catch (_: Throwable) {
        imageProxy.close()
        onTaskDone()
    }
}

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
private fun analyzeProductPackFrame(
    context: android.content.Context,
    imageProxy: ImageProxy,
    frameQuality: FrameQuality = FrameQuality(128, 0f, 0f),
    barcodeClient: com.google.mlkit.vision.barcode.BarcodeScanner,
    textClient: com.google.mlkit.vision.text.TextRecognizer,
    executor: java.util.concurrent.Executor,
    isDisposed: AtomicBoolean,
    runOcr: Boolean = true,
    shouldCaptureThumbnail: Boolean = true,
    hasFrontThumbnail: AtomicBoolean = AtomicBoolean(false),
    bestFrontScore: AtomicInteger = AtomicInteger(0),
    consecutiveEmptyBarcodeFrames: AtomicInteger = AtomicInteger(0),
    onThumbnailGatePassed: () -> Unit = {},
    onBarcodeHit: (String) -> Unit = {},
    onEInvoiceQrHit: (GstEInvoiceQrData) -> Unit = {},
    onResult: (ParsedProductSuggestion) -> Unit,
    onThumbnailCaptured: (String) -> Unit = {},
    onTaskDone: () -> Unit = {},
) {
    val mainExecutor = ContextCompat.getMainExecutor(context)
    if (isDisposed.get()) {
        imageProxy.close()
        onTaskDone()
        return
    }
    val mediaImage = imageProxy.image
    if (mediaImage == null) {
        imageProxy.close()
        if (runOcr) {
            mainExecutor.execute { onResult(ProductOcrParser.parse(emptyList(), null)) }
        }
        onTaskDone()
        return
    }
    val rotation = imageProxy.imageInfo.rotationDegrees
    val uprightHeight = (if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height)
        .coerceAtLeast(1)
        .toFloat()

    fun finalizeFrame(
        bundle: DecodedCodeBundle,
        boxes: List<OcrLineBox>,
        ocrRan: Boolean,
    ) {
        if (isDisposed.get()) {
            imageProxy.close()
            onTaskDone()
            return
        }

        val barcodeFound = bundle.barcode
        val eInvoiceFound = bundle.eInvoiceQr

        if (barcodeFound != null) {
            consecutiveEmptyBarcodeFrames.set(0)
            mainExecutor.execute {
                if (!isDisposed.get()) onBarcodeHit(barcodeFound)
            }
        }
        if (eInvoiceFound != null) {
            consecutiveEmptyBarcodeFrames.set(0)
            mainExecutor.execute {
                if (!isDisposed.get()) onEInvoiceQrHit(eInvoiceFound)
            }
        }

        // 360° Front-vs-Back thumbnail hysteresis: NEVER overwrite a FRONT thumbnail with a BACK barcode frame
        // or a blurry/glare-washed FRONT frame.
        val packSide = ProductOcrParser.classifyPackSide(
            hasBarcode = barcodeFound != null,
            lines = boxes,
        )
        val isFrameSharpAndClean = frameQuality.sharpnessScore >= 8f && !frameQuality.hasGlare
        val canCaptureInitial = shouldCaptureThumbnail && !hasFrontThumbnail.get()
        val isBetterFrontFrame = packSide.side == PackSide.FRONT &&
            isFrameSharpAndClean &&
            packSide.frontScore > bestFrontScore.get()
        val allowThumbnailSave = isBetterFrontFrame || (canCaptureInitial && packSide.side != PackSide.BACK) ||
            (shouldCaptureThumbnail && !hasFrontThumbnail.get() && barcodeFound != null && boxes.isEmpty())

        if (allowThumbnailSave) {
            val savedThumb = runCatching {
                ProductThumbnailHelper.saveSquareThumbnail(context, imageProxy, barcodeFound)
            }.getOrNull()
            if (savedThumb != null && !isDisposed.get()) {
                if (packSide.side == PackSide.FRONT && isFrameSharpAndClean) {
                    hasFrontThumbnail.set(true)
                    bestFrontScore.set(packSide.frontScore)
                }
                mainExecutor.execute {
                    if (!isDisposed.get()) {
                        onThumbnailGatePassed()
                        onThumbnailCaptured(savedThumb)
                    }
                }
            }
        }

        if (ocrRan || barcodeFound != null || eInvoiceFound != null) {
            val parsed = ProductOcrParser.parseBoxes(boxes, barcodeFound).let { base ->
                if (eInvoiceFound != null) base.copy(eInvoiceQr = eInvoiceFound) else base
            }
            mainExecutor.execute {
                if (!isDisposed.get()) onResult(parsed)
            }
        }

        imageProxy.close()
        onTaskDone()
    }

    try {
        val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
        val decodedBundleRef = AtomicReference(DecodedCodeBundle())
        val ocrBoxesRef = AtomicReference<List<OcrLineBox>>(emptyList())

        val barcodeTask = barcodeClient.process(inputImage)
            .addOnSuccessListener(executor) { barcodes ->
                decodedBundleRef.set(pickPriorityBarcodeRoute(barcodes))
            }

        val tasksToAwait = if (runOcr) {
            val ocrTask = textClient.process(inputImage)
                .addOnSuccessListener(executor) { visionText ->
                    val boxes = visionText.textBlocks.flatMap { block ->
                        block.lines.map { line ->
                            val box = line.boundingBox
                            val heightPx = box?.height() ?: 0
                            val centerYNorm = if (box != null) {
                                (box.exactCenterY() / uprightHeight).coerceIn(0f, 1f)
                            } else 0.5f
                            OcrLineBox(
                                text = line.text,
                                heightPx = heightPx,
                                centerYNorm = centerYNorm
                            )
                        }
                    }
                    ocrBoxesRef.set(boxes)
                }
            listOf(barcodeTask, ocrTask)
        } else {
            listOf(barcodeTask)
        }

        // Dispatch barcode + OCR concurrently on the same InputImage and wait for all before closing ImageProxy.
        Tasks.whenAllComplete(tasksToAwait)
            .addOnCompleteListener(executor) {
                if (isDisposed.get()) {
                    imageProxy.close()
                    onTaskDone()
                    return@addOnCompleteListener
                }

                val bundle = decodedBundleRef.get()
                val boxes = ocrBoxesRef.get()

                // Every 4th empty barcode frame, lazily copy Y-plane and retry inverted-luma reticle ROI
                // while imageProxy is still open.
                val shouldRetryInverted = bundle.barcode == null &&
                    bundle.eInvoiceQr == null &&
                    (consecutiveEmptyBarcodeFrames.incrementAndGet() % INVERTED_RETRY_FRAME_INTERVAL == 0)

                if (shouldRetryInverted) {
                    val ySnapshot = runCatching { copyYPlaneSnapshot(imageProxy) }.getOrNull()
                    if (ySnapshot != null) {
                        val cropRect = CropRect(
                            left = ySnapshot.width / 4,
                            top = ySnapshot.height / 4,
                            right = (ySnapshot.width * 3) / 4,
                            bottom = (ySnapshot.height * 3) / 4,
                        )
                        val invertedBitmap = CameraFramePreprocessor.createInvertedBitmap(
                            yPlane = ySnapshot.bytes,
                            width = ySnapshot.width,
                            height = ySnapshot.height,
                            rowStride = ySnapshot.rowStride,
                            pixelStride = ySnapshot.pixelStride,
                            cropRect = cropRect,
                        )
                        if (invertedBitmap != null) {
                            try {
                                val invInput = InputImage.fromBitmap(invertedBitmap, rotation)
                                val invBundleRef = AtomicReference(bundle)
                                barcodeClient.process(invInput)
                                    .addOnSuccessListener(executor) { invBarcodes ->
                                        val invRoute = pickPriorityBarcodeRoute(invBarcodes)
                                        if (invRoute.barcode != null || invRoute.eInvoiceQr != null) {
                                            invBundleRef.set(invRoute)
                                        }
                                    }
                                    .addOnCompleteListener(executor) {
                                        if (!invertedBitmap.isRecycled) invertedBitmap.recycle()
                                        finalizeFrame(invBundleRef.get(), boxes, runOcr)
                                    }
                                return@addOnCompleteListener
                            } catch (_: Throwable) {
                                if (!invertedBitmap.isRecycled) invertedBitmap.recycle()
                                finalizeFrame(bundle, boxes, runOcr)
                                return@addOnCompleteListener
                            }
                        }
                    }
                }

                finalizeFrame(bundle, boxes, runOcr)
            }
    } catch (_: Throwable) {
        imageProxy.close()
        if (!isDisposed.get()) {
            val fallback = ProductOcrParser.parseBoxes(emptyList(), null)
            mainExecutor.execute {
                if (!isDisposed.get()) onResult(fallback)
            }
        }
        onTaskDone()
    }
}
