package com.retailpos.app.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import android.view.MotionEvent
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.retailpos.app.ui.theme.LocalRetailSemanticColors
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.dp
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
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private const val DUPLICATE_SCAN_COOLDOWN_MS = 1_500L

private class BoundCameraHandle {
    @Volatile var provider: ProcessCameraProvider? = null
    @Volatile var useCases: List<UseCase> = emptyList()

    fun unbind() {
        val currentProvider = provider
        val bound = useCases
        useCases = emptyList()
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
    val cameraHandle = remember { BoundCameraHandle() }
    val barcodeClient = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_CODE_128
            )
            .build()
        BarcodeScanning.getClient(options)
    }

    DisposableEffect(Unit) {
        isDisposed.set(false)
        onDispose {
            isDisposed.set(true)
            cameraHandle.unbind()
            runCatching { barcodeClient.close() }
            executor.shutdown()
        }
    }

    var previewView by remember { mutableStateOf<PreviewView?>(null) }

    LaunchedEffect(previewView, lifecycleOwner, isPaused) {
        if (isPaused) {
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
            onCameraBound = { camera -> boundCamera = camera },
            onCameraFailed = { cameraUnavailable = true }
        ) { imageProxy ->
            analyzeBarcodeFrame(imageProxy, barcodeClient, isDisposed) { detected ->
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
    captureTriggerSeq: Int,
    onResult: (ParsedProductSuggestion) -> Unit,
    onCaptureUnavailable: () -> Unit,
    accumulatedSuggestion: ParsedProductSuggestion? = null,
    onThumbnailCaptured: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val semantic = LocalRetailSemanticColors.current
    val latestOnResult by rememberUpdatedState(onResult)
    val latestOnUnavailable by rememberUpdatedState(onCaptureUnavailable)
    val latestOnThumbnail by rememberUpdatedState(onThumbnailCaptured)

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
    var flashPulse by remember { mutableStateOf(false) }
    val pendingCapture = remember { AtomicBoolean(false) }
    var lastHandledSeq by remember { mutableStateOf(captureTriggerSeq) }

    LaunchedEffect(captureTriggerSeq, hasCameraPermission, cameraUnavailable) {
        if (captureTriggerSeq > lastHandledSeq) {
            lastHandledSeq = captureTriggerSeq
            if (!hasCameraPermission || cameraUnavailable) {
                latestOnUnavailable()
            } else {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                flashPulse = true
                pendingCapture.set(true)
            }
        }
    }

    LaunchedEffect(flashPulse) {
        if (flashPulse) {
            delay(120L)
            flashPulse = false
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
            heightDp = 160,
            showGrantButton = !hasCameraPermission,
            showOpenSettings = !hasCameraPermission && permissionDenied,
            onGrantCamera = { permissionLauncher.launch(Manifest.permission.CAMERA) }
        )
        return
    }

    val executor = remember { Executors.newSingleThreadExecutor() }
    val isDisposed = remember { AtomicBoolean(false) }
    val cameraHandle = remember { BoundCameraHandle() }
    val barcodeClient = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_CODE_128
            )
            .build()
        BarcodeScanning.getClient(options)
    }
    val textClient = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    DisposableEffect(Unit) {
        isDisposed.set(false)
        onDispose {
            isDisposed.set(true)
            runCatching { boundCamera?.cameraControl?.enableTorch(false) }
            cameraHandle.unbind()
            runCatching { barcodeClient.close() }
            runCatching { textClient.close() }
            executor.shutdown()
        }
    }

    var previewView by remember { mutableStateOf<PreviewView?>(null) }

    LaunchedEffect(previewView, lifecycleOwner) {
        val pv = previewView ?: return@LaunchedEffect
        bindCameraAnalysis(
            context = context,
            lifecycleOwner = lifecycleOwner,
            previewView = pv,
            executor = executor,
            handle = cameraHandle,
            isDisposed = isDisposed,
            onCameraBound = { camera -> boundCamera = camera },
            onCameraFailed = { cameraUnavailable = true }
        ) { imageProxy ->
            if (!pendingCapture.compareAndSet(true, false)) {
                imageProxy.close()
                return@bindCameraAnalysis
            }
            analyzeProductPackFrame(
                context = context,
                imageProxy = imageProxy,
                barcodeClient = barcodeClient,
                textClient = textClient,
                executor = executor,
                isDisposed = isDisposed,
                onResult = latestOnResult,
                onThumbnailCaptured = latestOnThumbnail,
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(190.dp)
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
                    setOnTouchListener { view, event ->
                        if (event.action == MotionEvent.ACTION_UP) {
                            val camera = boundCamera
                            if (camera != null) {
                                val point = meteringPointFactory.createPoint(event.x, event.y)
                                val action = FocusMeteringAction.Builder(point).build()
                                runCatching { camera.cameraControl.startFocusAndMetering(action) }
                            }
                            view.performClick()
                        }
                        true
                    }
                }.also { previewView = it }
            }
        )
        // Subtle corner-bracket viewfinder overlay
        Canvas(modifier = Modifier.fillMaxSize()) {
            val inset = 22.dp.toPx()
            val len = 24.dp.toPx()
            val stroke = 2.dp.toPx()
            val bracketColor = Color.White.copy(alpha = 0.75f)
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
        // Shutter flash pulse
        if (flashPulse) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.55f))
            )
        }
        // Torch / Flash toggle
        IconButton(
            onClick = {
                val next = !torchEnabled
                torchEnabled = next
                runCatching { boundCamera?.cameraControl?.enableTorch(next) }
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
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
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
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
    onBarcode: (String) -> Unit
) {
    if (isDisposed.get()) {
        imageProxy.close()
        return
    }
    val mediaImage = imageProxy.image
    if (mediaImage == null) {
        imageProxy.close()
        return
    }
    try {
        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        scanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                if (isDisposed.get()) return@addOnSuccessListener
                val match = barcodes.firstNotNullOfOrNull { item ->
                    item.rawValue?.trim()?.takeIf { RetailUnits.isValidRetailBarcode(it) }
                }
                if (match != null) onBarcode(match)
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    } catch (_: Throwable) {
        imageProxy.close()
    }
}

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
private fun analyzeProductPackFrame(
    context: android.content.Context,
    imageProxy: ImageProxy,
    barcodeClient: com.google.mlkit.vision.barcode.BarcodeScanner,
    textClient: com.google.mlkit.vision.text.TextRecognizer,
    executor: java.util.concurrent.Executor,
    isDisposed: AtomicBoolean,
    onResult: (ParsedProductSuggestion) -> Unit,
    onThumbnailCaptured: (String) -> Unit = {},
) {
    val mainExecutor = ContextCompat.getMainExecutor(context)
    if (isDisposed.get()) {
        imageProxy.close()
        return
    }
    val mediaImage = imageProxy.image
    if (mediaImage == null) {
        imageProxy.close()
        mainExecutor.execute { onResult(ProductOcrParser.parse(emptyList(), null)) }
        return
    }
    try {
        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        var detectedBarcode: String? = null
        barcodeClient.process(inputImage)
            .addOnSuccessListener { barcodes ->
                detectedBarcode = barcodes.firstNotNullOfOrNull { item ->
                    item.rawValue?.trim()?.takeIf { RetailUnits.isValidRetailBarcode(it) }
                }
            }
            .addOnCompleteListener(executor) {
                if (isDisposed.get()) {
                    imageProxy.close()
                    return@addOnCompleteListener
                }
                val savedThumb = runCatching {
                    ProductThumbnailHelper.saveSquareThumbnail(context, imageProxy, detectedBarcode)
                }.getOrNull()
                if (savedThumb != null && !isDisposed.get()) {
                    mainExecutor.execute { onThumbnailCaptured(savedThumb) }
                }
                try {
                    textClient.process(inputImage)
                        .addOnSuccessListener { visionText ->
                            if (isDisposed.get()) return@addOnSuccessListener
                            val lines = visionText.textBlocks.flatMap { block ->
                                block.lines.map { it.text }
                            }
                            val parsed = ProductOcrParser.parse(lines, detectedBarcode)
                            mainExecutor.execute { onResult(parsed) }
                        }
                        .addOnFailureListener {
                            if (isDisposed.get()) return@addOnFailureListener
                            val fallback = ProductOcrParser.parse(emptyList(), detectedBarcode)
                            mainExecutor.execute { onResult(fallback) }
                        }
                        .addOnCompleteListener {
                            imageProxy.close()
                        }
                } catch (_: Throwable) {
                    imageProxy.close()
                    if (!isDisposed.get()) {
                        val fallback = ProductOcrParser.parse(emptyList(), detectedBarcode)
                        mainExecutor.execute { onResult(fallback) }
                    }
                }
            }
    } catch (_: Throwable) {
        imageProxy.close()
        if (!isDisposed.get()) {
            val fallback = ProductOcrParser.parse(emptyList(), null)
            mainExecutor.execute { onResult(fallback) }
        }
    }
}
