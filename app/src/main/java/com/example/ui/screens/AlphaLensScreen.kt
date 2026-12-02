package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Preview
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.gl.AgslLutEffectHelper
import com.example.gl.LutCameraGLView
import com.example.model.AppMode
import com.example.model.FlashSetting
import com.example.ui.components.ColorGradingPanel
import com.example.ui.components.ExportSocialSheet
import com.example.ui.components.LutFilterCarousel
import com.example.ui.components.LutVaultSheet
import com.example.ui.components.SonyAlphaMark
import com.example.ui.components.SonyCreativeLookBadge
import com.example.ui.components.SonyLutCubeIcon
import com.example.ui.components.SonyShutterButton
import com.example.ui.components.SonyViewfinderOverlay
import com.example.ui.components.ZoomLensDial
import com.example.ui.theme.AlphaAmber
import com.example.ui.theme.AlphaOrange
import com.example.ui.theme.CameraBorder
import com.example.ui.theme.CameraChassis
import com.example.ui.theme.CameraSurface
import com.example.ui.theme.CameraSurfaceElevated
import com.example.ui.theme.HudSilver
import com.example.ui.theme.HudWhite
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalCyan

@Composable
fun AlphaLensScreen(
    viewModel: AlphaLensViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val camState by viewModel.cameraState.collectAsStateWithLifecycle()

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setCameraPermission(granted)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.loadGalleryPhoto(it) }
    }

    val lutDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importLutOrXmp(it) }
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.setCameraPermission(granted)
        if (!granted) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val useAgslPreview = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val agslHelper = remember(useAgslPreview) {
        if (useAgslPreview && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AgslLutEffectHelper()
        } else null
    }
    val previewView: PreviewView? = remember(useAgslPreview) {
        if (useAgslPreview && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            agslHelper?.createCompatiblePreviewView(context)
        } else null
    }
    val legacyCameraGLView: LutCameraGLView? = remember(useAgslPreview) {
        if (!useAgslPreview) LutCameraGLView(context) else null
    }
    val activeSurfaceProvider: Preview.SurfaceProvider = remember(previewView, legacyCameraGLView) {
        previewView?.surfaceProvider ?: requireNotNull(legacyCameraGLView)
    }

    val latestLutData by rememberUpdatedState(uiState.activeLutData)
    val latestGrade by rememberUpdatedState(uiState.gradeParams)
    val latestIsOriginal by rememberUpdatedState(uiState.effectiveIsOriginal)

    LaunchedEffect(
        uiState.activeLutData,
        uiState.gradeParams,
        uiState.effectiveIsOriginal
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && previewView != null && agslHelper != null) {
            agslHelper.applyEffect(
                previewView = previewView,
                lutData = uiState.activeLutData,
                grade = uiState.gradeParams,
                isOriginal = uiState.effectiveIsOriginal
            )
        } else {
            legacyCameraGLView?.updateLutAndGrade(
                lutData = uiState.activeLutData,
                grade = uiState.gradeParams,
                isOriginal = uiState.effectiveIsOriginal
            )
        }
    }

    LaunchedEffect(uiState.hasCameraPermission, uiState.appMode) {
        if (uiState.hasCameraPermission && uiState.appMode == AppMode.CAMERA) {
            legacyCameraGLView?.onResume()
            viewModel.bindCameraIfReady(lifecycleOwner, activeSurfaceProvider)
        } else if (uiState.appMode == AppMode.STUDIO) {
            viewModel.cameraController.unbind()
            legacyCameraGLView?.onPause()
        }
    }

    DisposableEffect(lifecycleOwner, previewView, legacyCameraGLView, agslHelper) {
        val layoutListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && previewView != null && agslHelper != null) {
            View.OnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                val wChanged = (right - left) != (oldRight - oldLeft)
                val hChanged = (bottom - top) != (oldBottom - oldTop)
                if ((wChanged || hChanged) && (right - left) > 0 && (bottom - top) > 0) {
                    agslHelper.applyEffect(
                        previewView = previewView,
                        lutData = latestLutData,
                        grade = latestGrade,
                        isOriginal = latestIsOriginal
                    )
                }
            }.also { previewView.addOnLayoutChangeListener(it) }
        } else null

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (uiState.appMode == AppMode.CAMERA) {
                        legacyCameraGLView?.onResume()
                    }
                }
                Lifecycle.Event.ON_PAUSE -> legacyCameraGLView?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (layoutListener != null) {
                previewView?.removeOnLayoutChangeListener(layoutListener)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                agslHelper?.release()
            }
            legacyCameraGLView?.releaseResources()
            viewModel.cameraController.unbind()
        }
    }

    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var focusKey by remember { mutableIntStateOf(0) }
    var viewportSize by remember { mutableStateOf(IntSize(1, 1)) }
    var accumulatedSwipe by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        val maxContentWidth = if (maxWidth > 680.dp) 560.dp else maxWidth

        Column(
            modifier = Modifier
                .widthIn(max = maxContentWidth)
                .fillMaxSize()
                .align(Alignment.Center)
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. TOP SONY ALPHA HUD BAR
            TopSonyHudBar(
                appMode = uiState.appMode,
                aspectLabel = uiState.aspectRatio.label,
                gridLabel = uiState.gridMode.label,
                flashSetting = uiState.flashSetting,
                timerLabel = uiState.timerSetting.label,
                isOriginal = uiState.effectiveIsOriginal,
                creativeLookCode = uiState.selectedProfile.code,
                onSwitchMode = { viewModel.setAppMode(it) },
                onCycleAspect = { viewModel.cycleAspectRatio() },
                onCycleGrid = { viewModel.cycleGridMode() },
                onCycleFlash = { viewModel.cycleFlash() },
                onCycleTimer = { viewModel.cycleTimer() },
                onToggleOriginal = { viewModel.toggleOriginalTone(!uiState.effectiveIsOriginal) },
                onOpenVault = { viewModel.setShowLutVault(true) },
                onOpenExport = { viewModel.setShowExportSheet(true) }
            )

            // 2. STABLE INSTAGRAM-STYLE VIEWFINDER / STUDIO CANVAS (no SurfaceView resizing)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(CameraChassis)
                    .border(1.dp, CameraBorder, RoundedCornerShape(22.dp))
                    .onSizeChanged { viewportSize = it }
            ) {
                val density = LocalDensity.current
                val containerW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val containerH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val containerRatio = containerW / containerH
                val targetRatio = uiState.aspectRatio.ratio ?: containerRatio
                val animatedRatio by animateFloatAsState(
                    targetValue = targetRatio,
                    label = "viewfinderAspect"
                )
                val (frameWpx, frameHpx) = if (animatedRatio > containerRatio) {
                    containerW to (containerW / animatedRatio)
                } else {
                    (containerH * animatedRatio) to containerH
                }
                val frameWdp = with(density) { frameWpx.toDp() }
                val frameHdp = with(density) { frameHpx.toDp() }
                val frameLeftPx = (containerW - frameWpx) / 2f
                val frameTopPx = (containerH - frameHpx) / 2f

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(uiState.appMode, camState.currentZoomRatio, camState.minZoomRatio, camState.maxZoomRatio) {
                            if (uiState.appMode == AppMode.CAMERA) {
                                detectTransformGestures { _, _, zoomChange, _ ->
                                    if (zoomChange != 1f) {
                                        val nextZoom = (camState.currentZoomRatio * zoomChange)
                                            .coerceIn(camState.minZoomRatio, camState.maxZoomRatio)
                                        viewModel.setZoomRatio(nextZoom)
                                    }
                                }
                            }
                        }
                        .pointerInput(uiState.appMode, frameWpx, frameHpx) {
                            detectTapGestures(
                                onTap = { offset ->
                                    if (uiState.appMode == AppMode.CAMERA && viewportSize.width > 0) {
                                        val nx = (offset.x / viewportSize.width).coerceIn(0f, 1f)
                                        val ny = (offset.y / viewportSize.height).coerceIn(0f, 1f)
                                        val rx = ((offset.x - frameLeftPx) / frameWpx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                        val ry = ((offset.y - frameTopPx) / frameHpx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                        focusPoint = Offset(rx, ry)
                                        focusKey++
                                        viewModel.focusAt(
                                            nx = nx,
                                            ny = ny,
                                            w = viewportSize.width.toFloat(),
                                            h = viewportSize.height.toFloat(),
                                            meteringFactory = previewView?.meteringPointFactory
                                        )
                                    }
                                },
                                onLongPress = {
                                    viewModel.setHoldCompare(true)
                                },
                                onPress = {
                                    tryAwaitRelease()
                                    viewModel.setHoldCompare(false)
                                }
                            )
                        }
                        .pointerInput(uiState.profiles.size) {
                            detectHorizontalDragGestures(
                                onDragStart = { accumulatedSwipe = 0f },
                                onHorizontalDrag = { _, dragAmount ->
                                    accumulatedSwipe += dragAmount
                                },
                                onDragEnd = {
                                    if (accumulatedSwipe > 90f) {
                                        viewModel.cycleProfile(-1)
                                    } else if (accumulatedSwipe < -90f) {
                                        viewModel.cycleProfile(1)
                                    }
                                    accumulatedSwipe = 0f
                                }
                            )
                        }
                ) {
                    if (uiState.appMode == AppMode.CAMERA) {
                        if (uiState.hasCameraPermission && camState.hasError == null) {
                            AndroidView(
                                factory = {
                                    val targetView = previewView ?: requireNotNull(legacyCameraGLView)
                                    (targetView.parent as? android.view.ViewGroup)?.removeView(targetView)
                                    targetView
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            CameraFallbackOverlay(
                                hasPermission = uiState.hasCameraPermission,
                                errorMessage = camState.hasError,
                                onRequestPermission = {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                },
                                onOpenStudio = { viewModel.setAppMode(AppMode.STUDIO) }
                            )
                        }
                    } else {
                        val previewBmp = uiState.studioPreviewBitmap ?: uiState.studioBitmap
                        if (previewBmp != null && !previewBmp.isRecycled) {
                            Image(
                                bitmap = previewBmp.asImageBitmap(),
                                contentDescription = "Studio graded preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // Animated Instagram Aspect Ratio Crop Matte (zero SurfaceView resize)
                    if (uiState.aspectRatio.ratio != null) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val left = ((size.width - frameWpx) / 2f).coerceAtLeast(0f)
                            val top = ((size.height - frameHpx) / 2f).coerceAtLeast(0f)
                            val right = (left + frameWpx).coerceAtMost(size.width)
                            val bottom = (top + frameHpx).coerceAtMost(size.height)
                            val matteColor = ObsidianBlack.copy(alpha = 0.88f)

                            if (top > 0.5f) {
                                drawRect(matteColor, Offset.Zero, Size(size.width, top))
                            }
                            if (bottom < size.height - 0.5f) {
                                drawRect(matteColor, Offset(0f, bottom), Size(size.width, size.height - bottom))
                            }
                            if (left > 0.5f) {
                                drawRect(matteColor, Offset(0f, top), Size(left, bottom - top))
                            }
                            if (right < size.width - 0.5f) {
                                drawRect(matteColor, Offset(right, top), Size(size.width - right, bottom - top))
                            }
                            drawRect(
                                color = HudWhite.copy(alpha = 0.28f),
                                topLeft = Offset(left, top),
                                size = Size(right - left, bottom - top),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                    }

                    // Active Aspect Frame Overlay: Sony Brackets, Grid, AF-C Reticle & Top HUD Pills
                    Box(
                        modifier = Modifier
                            .size(frameWdp, frameHdp)
                            .align(Alignment.Center)
                    ) {
                        SonyViewfinderOverlay(
                            gridMode = uiState.gridMode,
                            focusNormalized = focusPoint,
                            focusEventKey = focusKey
                        )

                        // Top-Left Sony Telemetry Strip inside active Frame
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 12.dp, top = 12.dp, end = 86.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.55f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (uiState.appMode == AppMode.CAMERA) {
                                    camState.activeFocalDescription
                                } else {
                                    val bmp = uiState.studioBitmap
                                    if (bmp != null) "${bmp.width}×${bmp.height}" else "STUDIO"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = HudWhite,
                                maxLines = 1
                            )
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.labelSmall,
                                color = AlphaOrange
                            )
                            Text(
                                text = if (uiState.effectiveIsOriginal) "RAW/ORI" else "${uiState.selectedProfile.name} (${uiState.selectedProfile.sourceType.badgeLabel})",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.effectiveIsOriginal) HudSilver else AlphaAmber,
                                maxLines = 1
                            )
                        }

                        // Top-Right ORI / GRADE Instant Hold-Compare Indicator
                        SonyCreativeLookBadge(
                            code = uiState.selectedProfile.code,
                            isOriginal = uiState.effectiveIsOriginal,
                            onClick = { viewModel.toggleOriginalTone(!uiState.effectiveIsOriginal) },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                                .testTag("hud_creative_look_badge")
                        )
                    }

                    // Hold-to-Compare Toast Pill
                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.isHoldComparing,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black.copy(alpha = 0.72f))
                                .border(1.dp, HudWhite.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "ORIGINAL SENSOR TONE",
                                style = MaterialTheme.typography.labelMedium,
                                color = HudWhite
                            )
                        }
                    }

                    // Native Optical Lens Zoom Bar (Camera Mode, hidden while Color Panel overlays)
                    if (!uiState.showColorPanel && uiState.appMode == AppMode.CAMERA && uiState.hasCameraPermission && camState.isBound) {
                        ZoomLensDial(
                            lensStops = camState.lensStops,
                            currentZoomRatio = camState.currentZoomRatio,
                            minZoomRatio = camState.minZoomRatio,
                            maxZoomRatio = camState.maxZoomRatio,
                            onSelectZoomRatio = { viewModel.setZoomRatio(it) },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 14.dp)
                        )
                    }

                    // Studio Mode Floating Photo Picker & Quick Export Chips
                    if (!uiState.showColorPanel && uiState.appMode == AppMode.STUDIO) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color.Black.copy(alpha = 0.68f))
                                    .border(1.dp, CameraBorder, RoundedCornerShape(20.dp))
                                    .clickable {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                    .testTag("studio_pick_photo_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoLibrary,
                                        contentDescription = null,
                                        tint = HudWhite,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Pick Photo",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = HudWhite
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(AlphaOrange)
                                    .clickable { viewModel.setShowExportSheet(true) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                    .testTag("studio_export_chip")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.IosShare,
                                        contentDescription = null,
                                        tint = ObsidianBlack,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Export HD",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = ObsidianBlack
                                    )
                                }
                            }
                        }
                    }

                    // Status Banner (Saved / Imported / Error)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.statusBanner != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 52.dp, start = 16.dp, end = 16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(CameraSurfaceElevated.copy(alpha = 0.94f))
                                .border(1.dp, AlphaOrange.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = uiState.statusBanner.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = HudWhite,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    // 3. OVERLAY DIRECT COLOR GRADING DECK (never resizes viewfinder)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.showColorPanel,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut(),
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        ColorGradingPanel(
                            grade = uiState.gradeParams,
                            isOriginalBypass = uiState.effectiveIsOriginal,
                            onUpdateGrade = { viewModel.updateGradeParams(it) },
                            onToggleOriginal = { viewModel.toggleOriginalTone(it) },
                            onResetAll = { viewModel.resetGradeParams() },
                            modifier = Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            )
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // 4. INSTAGRAM-STYLE REAL-TIME LUT FILTER CAROUSEL
            LutFilterCarousel(
                profiles = uiState.profiles,
                selectedProfileId = uiState.selectedProfile.id,
                isOriginalBypass = uiState.effectiveIsOriginal,
                previewThumbnails = uiState.previewThumbnails,
                onSelectProfile = { viewModel.selectProfile(it) },
                onOpenImportVault = { viewModel.setShowLutVault(true) }
            )

            Spacer(Modifier.height(10.dp))

            // 5. SHUTTER & STUDIO CONTROLS ROW
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left: Gallery / Last Captured Photo Thumbnail
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CameraSurfaceElevated)
                        .border(1.5.dp, CameraBorder, RoundedCornerShape(12.dp))
                        .clickable {
                            if (uiState.appMode == AppMode.CAMERA && uiState.lastCapturedThumbnail != null) {
                                viewModel.setAppMode(AppMode.STUDIO)
                            } else {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        }
                        .testTag("gallery_thumb_button"),
                    contentAlignment = Alignment.Center
                ) {
                    val thumb = uiState.lastCapturedThumbnail ?: uiState.studioBitmap
                    if (thumb != null && !thumb.isRecycled) {
                        Image(
                            bitmap = thumb.asImageBitmap(),
                            contentDescription = "Open Studio or Gallery",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = "Open Gallery",
                            tint = HudWhite
                        )
                    }
                }

                // Center: Shutter Button (Camera) or High-Res Export Pill (Studio)
                if (uiState.appMode == AppMode.CAMERA) {
                    SonyShutterButton(
                        isOriginalTone = uiState.effectiveIsOriginal,
                        isCapturing = uiState.isCapturing,
                        countdownRemaining = uiState.countdownRemaining,
                        onClick = { viewModel.capturePhoto() }
                    )
                } else {
                    Button(
                        onClick = { viewModel.setShowExportSheet(true) },
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("studio_primary_export_button"),
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AlphaOrange,
                            contentColor = ObsidianBlack
                        )
                    ) {
                        Icon(Icons.Rounded.IosShare, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Export High-Res",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                // Right: Direct Color Edit Toggle + Switch Camera / LUT Vault
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { viewModel.toggleColorPanel() },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (uiState.showColorPanel) AlphaOrange else CameraSurfaceElevated
                            )
                            .testTag("toggle_color_panel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Direct Color Grading",
                            tint = if (uiState.showColorPanel) ObsidianBlack else HudWhite
                        )
                    }

                    if (uiState.appMode == AppMode.CAMERA) {
                        IconButton(
                            onClick = { viewModel.toggleLensFacing(lifecycleOwner, activeSurfaceProvider) },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(CameraSurfaceElevated)
                                .testTag("switch_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cameraswitch,
                                contentDescription = "Switch Front/Rear Camera",
                                tint = HudWhite
                            )
                        }
                    } else {
                        IconButton(
                            onClick = { viewModel.setShowLutVault(true) },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(CameraSurfaceElevated)
                                .testTag("open_lut_vault_button")
                        ) {
                            SonyLutCubeIcon(tint = OpticalCyan, size = 22.dp)
                        }
                    }
                }
            }
        }
    }

    if (uiState.showExportSheet) {
        val bmp = uiState.studioBitmap
        ExportSocialSheet(
            sourceWidth = bmp?.width ?: 2160,
            sourceHeight = bmp?.height ?: 2700,
            activeProfileName = uiState.selectedProfile.name,
            isOriginalTone = uiState.effectiveIsOriginal,
            selectedPreset = uiState.exportPreset,
            selectedFormat = uiState.exportFormat,
            isExporting = uiState.isExporting,
            lastExportOutcome = uiState.lastExportOutcome,
            onSelectPreset = { viewModel.setExportPreset(it) },
            onSelectFormat = { viewModel.setExportFormat(it) },
            onExportSaveOnly = { viewModel.runHighResExport(andShare = false) },
            onExportAndShare = { viewModel.runHighResExport(andShare = true) },
            onDismiss = { viewModel.setShowExportSheet(false) }
        )
    }

    if (uiState.showLutVault) {
        LutVaultSheet(
            profiles = uiState.profiles,
            selectedProfileId = uiState.selectedProfile.id,
            onSelectProfile = { viewModel.selectProfile(it) },
            onImportFileClick = {
                lutDocumentLauncher.launch(arrayOf("*/*"))
            },
            onDeleteImported = { viewModel.deleteImportedProfile(it) },
            onDismiss = { viewModel.setShowLutVault(false) }
        )
    }
}

@Composable
private fun TopSonyHudBar(
    appMode: AppMode,
    aspectLabel: String,
    gridLabel: String,
    flashSetting: FlashSetting,
    timerLabel: String,
    isOriginal: Boolean,
    creativeLookCode: String,
    onSwitchMode: (AppMode) -> Unit,
    onCycleAspect: () -> Unit,
    onCycleGrid: () -> Unit,
    onCycleFlash: () -> Unit,
    onCycleTimer: () -> Unit,
    onToggleOriginal: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenExport: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Sony Alpha Mark + Camera/Studio Mode Switch
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SonyAlphaMark(size = 20.dp)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(CameraSurface)
                    .border(1.dp, CameraBorder, RoundedCornerShape(10.dp))
                    .padding(2.dp)
            ) {
                ModeTabChip(
                    label = "CAM",
                    selected = appMode == AppMode.CAMERA,
                    onClick = { onSwitchMode(AppMode.CAMERA) },
                    modifier = Modifier.testTag("mode_tab_camera")
                )
                ModeTabChip(
                    label = "STUDIO",
                    selected = appMode == AppMode.STUDIO,
                    onClick = { onSwitchMode(AppMode.STUDIO) },
                    modifier = Modifier.testTag("mode_tab_studio")
                )
            }
        }

        // Right: Technical HUD Controls
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HudPillButton(
                text = aspectLabel,
                onClick = onCycleAspect,
                modifier = Modifier.testTag("hud_aspect_button")
            )

            HudPillButton(
                text = if (isOriginal) "ORI" else creativeLookCode,
                accent = !isOriginal,
                onClick = onToggleOriginal,
                modifier = Modifier.testTag("hud_ori_toggle_button")
            )

            IconButton(
                onClick = onCycleGrid,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("hud_grid_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.GridOn,
                    contentDescription = "Cycle Grid $gridLabel",
                    tint = if (gridLabel == "OFF") HudSilver else AlphaOrange,
                    modifier = Modifier.size(18.dp)
                )
            }

            if (appMode == AppMode.CAMERA) {
                IconButton(
                    onClick = onCycleFlash,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("hud_flash_button")
                ) {
                    val icon = when (flashSetting) {
                        FlashSetting.OFF -> Icons.Rounded.FlashOff
                        FlashSetting.AUTO -> Icons.Rounded.FlashAuto
                        FlashSetting.ON -> Icons.Rounded.FlashOn
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = "Flash ${flashSetting.label}",
                        tint = if (flashSetting == FlashSetting.ON) AlphaAmber else HudWhite,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onCycleTimer,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("hud_timer_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = "Timer $timerLabel",
                        tint = if (timerLabel == "OFF") HudSilver else AlphaOrange,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                IconButton(
                    onClick = onOpenExport,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("hud_export_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.IosShare,
                        contentDescription = "Export High-Res",
                        tint = AlphaOrange,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            IconButton(
                onClick = onOpenVault,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("hud_lut_vault_button")
            ) {
                SonyLutCubeIcon(tint = HudWhite, size = 18.dp)
            }
        }
    }
}

@Composable
private fun ModeTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) AlphaOrange else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            ),
            color = if (selected) ObsidianBlack else HudSilver
        )
    }
}

@Composable
private fun HudPillButton(
    text: String,
    accent: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (accent) AlphaOrange.copy(alpha = 0.16f) else CameraSurface)
            .border(
                1.dp,
                if (accent) AlphaOrange else CameraBorder,
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            ),
            color = if (accent) AlphaOrange else HudWhite
        )
    }
}

@Composable
private fun CameraFallbackOverlay(
    hasPermission: Boolean,
    errorMessage: String?,
    onRequestPermission: () -> Unit,
    onOpenStudio: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SonyAlphaMark(size = 44.dp)
        Spacer(Modifier.height(14.dp))
        Text(
            text = if (!hasPermission) stringResource(R.string.camera_permission_title) else "Camera Sensor Unavailable",
            style = MaterialTheme.typography.titleMedium,
            color = HudWhite,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = errorMessage ?: stringResource(R.string.camera_permission_desc),
            style = MaterialTheme.typography.bodySmall,
            color = HudSilver,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(18.dp))
        if (!hasPermission) {
            Button(
                onClick = onRequestPermission,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AlphaOrange,
                    contentColor = ObsidianBlack
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("grant_camera_button")
            ) {
                Text(stringResource(R.string.grant_camera), fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
        }
        OutlinedButton(
            onClick = onOpenStudio,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = HudWhite),
            modifier = Modifier.testTag("fallback_open_studio_button")
        ) {
            Text(stringResource(R.string.open_studio_photo))
        }
    }
}
