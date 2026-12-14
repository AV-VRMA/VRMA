package com.example.ui.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSurface
import com.example.ui.components.rememberHapticController
import com.example.ui.theme.LocalGlassPalette
import kotlinx.coroutines.delay
import java.util.concurrent.Executors

@Composable
fun ScannerScreen(
    isScannerPaused: Boolean,
    onPdf417Scanned: (String) -> Boolean,
    onScanError: (String) -> Unit,
    onOpenManualEntry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = rememberHapticController()
    val palette = LocalGlassPalette.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var torchEnabled by remember { mutableStateOf(false) }
    var justLocked by remember { mutableStateOf(false) }
    var cameraAvailable by remember { mutableStateOf(true) }

    val noBarcodeMsg = stringResource(R.string.error_no_pdf417_in_image)
    val imageReadErrMsg = stringResource(R.string.error_image_read)

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            Pdf417ImageDecoder.decodeFromUri(
                context = context,
                uri = uri,
                onFound = { raw ->
                    val valid = onPdf417Scanned(raw)
                    if (valid) {
                        haptics.confirm()
                    } else {
                        haptics.reject()
                    }
                },
                onNotFound = {
                    haptics.reject()
                    onScanError(noBarcodeMsg)
                },
                onError = {
                    haptics.reject()
                    onScanError(imageReadErrMsg)
                }
            )
        }
    }

    LaunchedEffect(justLocked) {
        if (justLocked) {
            delay(500)
            justLocked = false
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (hasCameraPermission && cameraAvailable) {
            LivePdf417CameraPreview(
                isPaused = isScannerPaused,
                torchEnabled = torchEnabled,
                onCameraUnavailable = { cameraAvailable = false },
                onBarcodeDetected = { raw ->
                    val accepted = onPdf417Scanned(raw)
                    if (accepted) {
                        justLocked = true
                        haptics.confirm()
                    } else {
                        haptics.reject()
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            Pdf417ViewfinderOverlay(
                locked = justLocked,
                modifier = Modifier.fillMaxSize()
            )

            // Floating translucent scanner controls at top
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassIconButton(
                    onClick = { torchEnabled = !torchEnabled },
                    contentDescription = stringResource(R.string.action_toggle_torch),
                    tintOverride = if (torchEnabled) Color(0xCCFFD60A) else Color(0x52121A28),
                    modifier = Modifier.testTag("scanner_torch_button")
                ) {
                    Icon(
                        imageVector = if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                        contentDescription = stringResource(R.string.action_toggle_torch),
                        tint = if (torchEnabled) Color(0xFF0C1524) else Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassSurface(
                        shape = CircleShape,
                        tintOverride = Color(0x5C121A28),
                        contentAlignment = Alignment.Center,
                        onClick = {
                            haptics.tap()
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("scanner_import_photo_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = stringResource(R.string.action_import_photo),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_import_photo),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    GlassIconButton(
                        onClick = onOpenManualEntry,
                        contentDescription = stringResource(R.string.action_manual_entry),
                        tintOverride = Color(0x5C121A28),
                        modifier = Modifier.testTag("scanner_manual_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EditNote,
                            contentDescription = stringResource(R.string.action_manual_entry),
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Minimal floating hint capsule above the dock (respecting navigation bar insets)
            AnimatedVisibility(
                visible = !isScannerPaused,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 104.dp, start = 24.dp, end = 24.dp)
            ) {
                GlassSurface(
                    shape = CircleShape,
                    tintOverride = Color(0x660E1624),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.scanner_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.94f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                    )
                }
            }
        } else {
            // Serene glass permission / no-camera fallback card
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(top = 16.dp, bottom = 108.dp),
                contentAlignment = Alignment.Center
            ) {
                GlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 460.dp),
                    shape = RoundedCornerShape(32.dp),
                    elevated = true
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(palette.accentSoft)
                                .border(
                                    1.dp,
                                    palette.accent.copy(alpha = 0.25f),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        Text(
                            text = stringResource(R.string.scanner_permission_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = palette.inkPrimary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = stringResource(R.string.scanner_permission_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.inkSecondary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        if (!hasCameraPermission) {
                            GlassPrimaryButton(
                                text = stringResource(R.string.action_enable_camera),
                                onClick = {
                                    permissionLauncher.launch(Manifest.permission.CAMERA)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("grant_camera_button")
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        GlassSurface(
                            shape = CircleShape,
                            subtle = false,
                            onClick = {
                                haptics.tap()
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("permission_import_photo_button")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoLibrary,
                                    contentDescription = null,
                                    tint = palette.inkPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.action_import_photo),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.inkPrimary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        GlassSurface(
                            shape = CircleShape,
                            subtle = true,
                            onClick = {
                                haptics.tap()
                                onOpenManualEntry()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("permission_manual_entry_button")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EditNote,
                                    contentDescription = null,
                                    tint = palette.inkSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.action_manual_entry),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.inkSecondary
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
private fun LivePdf417CameraPreview(
    isPaused: Boolean,
    torchEnabled: Boolean,
    onCameraUnavailable: () -> Unit,
    onBarcodeDetected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }

    val currentPaused by rememberUpdatedState(isPaused)
    val currentOnDetected by rememberUpdatedState(onBarcodeDetected)

    var boundCamera by remember { mutableStateOf<Camera?>(null) }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember {
        Pdf417BarcodeAnalyzer(
            isPaused = { currentPaused },
            onPdf417Detected = { raw ->
                mainExecutor.execute {
                    currentOnDetected(raw)
                }
            }
        )
    }

    LaunchedEffect(boundCamera, torchEnabled) {
        try {
            if (boundCamera?.cameraInfo?.hasFlashUnit() == true) {
                boundCamera?.cameraControl?.enableTorch(torchEnabled)
            }
        } catch (_: Exception) {
            // Ignore torch control failure on devices without flash
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            analyzer.close()
            analysisExecutor.shutdown()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            }

            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener(
                {
                    try {
                        val cameraProvider = cameraProviderFuture.get()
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

                        val imageAnalysis = ImageAnalysis.Builder()
                            .setResolutionSelector(resolutionSelector)
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { analysis ->
                                analysis.setAnalyzer(analysisExecutor, analyzer)
                            }

                        cameraProvider.unbindAll()
                        boundCamera = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageAnalysis
                        )
                    } catch (_: Exception) {
                        onCameraUnavailable()
                    }
                },
                mainExecutor
            )
            previewView
        }
    )
}

@Composable
private fun Pdf417ViewfinderOverlay(
    locked: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "scan_beam")
    val beamProgress by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "beam_y"
    )
    val lockPulse by animateFloatAsState(
        targetValue = if (locked) 1.03f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "lock_pulse"
    )

    Canvas(modifier = modifier) {
        // Wide rectangular cutout tuned for PDF417 boarding pass barcodes (~3:1)
        val frameWidth = (size.width * 0.86f * lockPulse).coerceAtMost(size.width * 0.92f)
        val frameHeight = (frameWidth * 0.36f).coerceIn(140.dp.toPx(), 200.dp.toPx())
        val left = (size.width - frameWidth) / 2f
        val top = (size.height - frameHeight) * 0.44f
        val cornerRadius = 22.dp.toPx()

        val cutoutRect = Rect(left, top, left + frameWidth, top + frameHeight)
        val cutoutPath = Path().apply {
            addRoundRect(RoundRect(cutoutRect, CornerRadius(cornerRadius, cornerRadius)))
        }

        // Translucent smoked glass surround outside the PDF417 window
        clipPath(cutoutPath, clipOp = ClipOp.Difference) {
            drawRect(color = Color(0x88060B14))
        }

        // Subtle luminous rim around the viewfinder window
        val frameColor = if (locked) Color(0xFF34D399) else Color.White
        drawRoundRect(
            color = frameColor.copy(alpha = if (locked) 0.88f else 0.34f),
            topLeft = Offset(left, top),
            size = androidx.compose.ui.geometry.Size(frameWidth, frameHeight),
            cornerRadius = CornerRadius(cornerRadius, cornerRadius),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx())
        )

        // Crisp precision corner brackets
        val bracketLen = 24.dp.toPx()
        val strokeWidth = 3.dp.toPx()
        val inset = 2.dp.toPx()

        // Top-Left
        drawLine(
            color = frameColor,
            start = Offset(left + cornerRadius * 0.55f, top + inset),
            end = Offset(left + cornerRadius * 0.55f + bracketLen, top + inset),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
        drawLine(
            color = frameColor,
            start = Offset(left + inset, top + cornerRadius * 0.55f),
            end = Offset(left + inset, top + cornerRadius * 0.55f + bracketLen),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )

        // Top-Right
        drawLine(
            color = frameColor,
            start = Offset(left + frameWidth - cornerRadius * 0.55f, top + inset),
            end = Offset(left + frameWidth - cornerRadius * 0.55f - bracketLen, top + inset),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
        drawLine(
            color = frameColor,
            start = Offset(left + frameWidth - inset, top + cornerRadius * 0.55f),
            end = Offset(left + frameWidth - inset, top + cornerRadius * 0.55f + bracketLen),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )

        // Bottom-Left
        drawLine(
            color = frameColor,
            start = Offset(left + cornerRadius * 0.55f, top + frameHeight - inset),
            end = Offset(left + cornerRadius * 0.55f + bracketLen, top + frameHeight - inset),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
        drawLine(
            color = frameColor,
            start = Offset(left + inset, top + frameHeight - cornerRadius * 0.55f),
            end = Offset(left + inset, top + frameHeight - cornerRadius * 0.55f - bracketLen),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )

        // Bottom-Right
        drawLine(
            color = frameColor,
            start = Offset(left + frameWidth - cornerRadius * 0.55f, top + frameHeight - inset),
            end = Offset(left + frameWidth - cornerRadius * 0.55f - bracketLen, top + frameHeight - inset),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
        drawLine(
            color = frameColor,
            start = Offset(left + frameWidth - inset, top + frameHeight - cornerRadius * 0.55f),
            end = Offset(left + frameWidth - inset, top + frameHeight - cornerRadius * 0.55f - bracketLen),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )

        // Soft glowing laser sweep inside the PDF417 window
        val beamY = top + frameHeight * beamProgress
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    frameColor.copy(alpha = 0.85f),
                    Color.Transparent
                ),
                startX = left + 16.dp.toPx(),
                endX = left + frameWidth - 16.dp.toPx()
            ),
            start = Offset(left + 16.dp.toPx(), beamY),
            end = Offset(left + frameWidth - 16.dp.toPx(), beamY),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}
