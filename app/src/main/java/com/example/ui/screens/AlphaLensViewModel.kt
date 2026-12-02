package com.example.ui.screens

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.camera.core.MeteringPointFactory
import androidx.camera.core.Preview
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.camera.CameraController
import com.example.camera.CameraHardwareState
import com.example.camera.PhotoLoader
import com.example.data.LutRepository
import com.example.gl.ExportOutcome
import com.example.gl.LutBitmapExporter
import com.example.lut.BuiltinLutGenerator
import com.example.lut.CpuLutProcessor
import com.example.lut.LutData
import com.example.model.AppMode
import com.example.model.AspectRatioMode
import com.example.model.ColorGradeParams
import com.example.model.ExportFormat
import com.example.model.FlashSetting
import com.example.model.GridOverlayMode
import com.example.model.LutProfile
import com.example.model.SocialExportPreset
import com.example.model.TimerSetting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

data class AlphaLensUiState(
    val appMode: AppMode = AppMode.CAMERA,
    val hasCameraPermission: Boolean = false,
    val profiles: List<LutProfile> = BuiltinLutGenerator.getBuiltinProfiles(),
    val selectedProfile: LutProfile = BuiltinLutGenerator.getBuiltinProfiles()[1], // Sony ST
    val activeLutData: LutData = LutData.identity(),
    val gradeParams: ColorGradeParams = ColorGradeParams.DEFAULT,
    val isOriginalTone: Boolean = false,
    val isHoldComparing: Boolean = false,
    val aspectRatio: AspectRatioMode = AspectRatioMode.RATIO_4_5,
    val gridMode: GridOverlayMode = GridOverlayMode.RULE_OF_THIRDS,
    val flashSetting: FlashSetting = FlashSetting.AUTO,
    val timerSetting: TimerSetting = TimerSetting.OFF,
    val countdownRemaining: Int? = null,
    val isCapturing: Boolean = false,
    val showColorPanel: Boolean = false,
    val showExportSheet: Boolean = false,
    val showLutVault: Boolean = false,
    val exportPreset: SocialExportPreset = SocialExportPreset.IG_FEED_4_5,
    val exportFormat: ExportFormat = ExportFormat.JPEG_ULTRA,
    val isExporting: Boolean = false,
    val lastExportOutcome: ExportOutcome? = null,
    val studioBitmap: Bitmap? = null,
    val studioPreviewBitmap: Bitmap? = null,
    val lastCapturedThumbnail: Bitmap? = null,
    val previewThumbnails: Map<String, Bitmap> = emptyMap(),
    val statusBanner: String? = null
) {
    val effectiveIsOriginal: Boolean
        get() = isOriginalTone || isHoldComparing || selectedProfile.isOriginalBypass
}

class AlphaLensViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = LutRepository(application)
    val cameraController = CameraController(application)

    private val _uiState = MutableStateFlow(AlphaLensUiState())
    val uiState: StateFlow<AlphaLensUiState> = _uiState.asStateFlow()

    val cameraState: StateFlow<CameraHardwareState> = cameraController.state

    private var studioPreviewBase: Bitmap? = null
    private var studioRenderJob: Job? = null
    private var thumbnailJob: Job? = null
    private var bannerJob: Job? = null

    init {
        viewModelScope.launch {
            val prefs = repository.getInitialSettings()
            val profiles = repository.loadAllProfiles()
            val selected = profiles.find { it.id == prefs.selectedLutId }
                ?: profiles.getOrElse(1) { profiles.first() }
            val lutData = repository.getLutData(selected)

            val sampleBmp = PhotoLoader.loadFromDrawable(application, R.drawable.img_sample_studio_1796189207083)
            studioPreviewBase = createPreviewBase(sampleBmp)

            _uiState.update {
                it.copy(
                    profiles = profiles,
                    selectedProfile = selected,
                    activeLutData = lutData,
                    isOriginalTone = selected.isOriginalBypass,
                    aspectRatio = prefs.aspectRatio,
                    gridMode = prefs.gridOverlay,
                    exportPreset = prefs.exportPreset,
                    exportFormat = prefs.exportFormat,
                    studioBitmap = sampleBmp,
                    studioPreviewBitmap = studioPreviewBase
                )
            }
            refreshStudioPreview()
            regenerateThumbnails(sampleBmp, profiles)
        }
    }

    fun setCameraPermission(granted: Boolean) {
        _uiState.update { it.copy(hasCameraPermission = granted) }
    }

    fun bindCameraIfReady(
        lifecycleOwner: LifecycleOwner,
        surfaceProvider: Preview.SurfaceProvider,
        lensFacing: Int = cameraState.value.lensFacing
    ) {
        if (!_uiState.value.hasCameraPermission || _uiState.value.appMode != AppMode.CAMERA) return
        cameraController.bindCamera(
            lifecycleOwner = lifecycleOwner,
            surfaceProvider = surfaceProvider,
            lensFacing = lensFacing,
            flashSetting = _uiState.value.flashSetting
        )
    }

    fun setAppMode(mode: AppMode) {
        _uiState.update { it.copy(appMode = mode, lastExportOutcome = null) }
        if (mode == AppMode.STUDIO) {
            refreshStudioPreview()
        }
    }

    fun selectProfile(profile: LutProfile) {
        viewModelScope.launch {
            val lutData = repository.getLutData(profile)
            repository.saveSelectedLutId(profile.id)
            _uiState.update { state ->
                val newGrade = if (!profile.defaultGrade.isNeutral()) {
                    profile.defaultGrade
                } else {
                    state.gradeParams
                }
                state.copy(
                    selectedProfile = profile,
                    activeLutData = lutData,
                    isOriginalTone = profile.isOriginalBypass,
                    gradeParams = newGrade
                )
            }
            refreshStudioPreview()
        }
    }

    fun cycleProfile(direction: Int) {
        val state = _uiState.value
        val list = state.profiles
        if (list.isEmpty()) return
        val currentIdx = list.indexOfFirst { it.id == state.selectedProfile.id }.coerceAtLeast(0)
        val nextIdx = (currentIdx + direction + list.size) % list.size
        selectProfile(list[nextIdx])
    }

    fun toggleOriginalTone(original: Boolean) {
        _uiState.update { state ->
            if (!original && state.selectedProfile.isOriginalBypass) {
                val fallback = state.profiles.firstOrNull { !it.isOriginalBypass } ?: state.selectedProfile
                viewModelScope.launch { selectProfile(fallback) }
                state.copy(isOriginalTone = false)
            } else {
                state.copy(isOriginalTone = original)
            }
        }
        refreshStudioPreview()
    }

    fun setHoldCompare(holding: Boolean) {
        _uiState.update { it.copy(isHoldComparing = holding) }
        refreshStudioPreview()
    }

    fun updateGradeParams(params: ColorGradeParams) {
        _uiState.update { it.copy(gradeParams = params, isOriginalTone = false) }
        refreshStudioPreview()
    }

    fun resetGradeParams() {
        _uiState.update { it.copy(gradeParams = ColorGradeParams.DEFAULT) }
        refreshStudioPreview()
    }

    fun toggleColorPanel() {
        _uiState.update { it.copy(showColorPanel = !it.showColorPanel) }
    }

    fun cycleAspectRatio() {
        val entries = AspectRatioMode.entries
        val next = entries[(_uiState.value.aspectRatio.ordinal + 1) % entries.size]
        _uiState.update { it.copy(aspectRatio = next) }
        viewModelScope.launch { repository.saveAspectRatio(next) }
    }

    fun cycleGridMode() {
        val entries = GridOverlayMode.entries
        val next = entries[(_uiState.value.gridMode.ordinal + 1) % entries.size]
        _uiState.update { it.copy(gridMode = next) }
        viewModelScope.launch { repository.saveGridOverlay(next) }
    }

    fun cycleFlash() {
        val entries = FlashSetting.entries
        val next = entries[(_uiState.value.flashSetting.ordinal + 1) % entries.size]
        _uiState.update { it.copy(flashSetting = next) }
        cameraController.updateFlashMode(next)
    }

    fun cycleTimer() {
        val entries = TimerSetting.entries
        val next = entries[(_uiState.value.timerSetting.ordinal + 1) % entries.size]
        _uiState.update { it.copy(timerSetting = next) }
    }

    fun setZoomRatio(ratio: Float) {
        cameraController.setZoomRatio(ratio)
    }

    fun toggleLensFacing(lifecycleOwner: LifecycleOwner, surfaceProvider: Preview.SurfaceProvider) {
        val nextFacing = if (cameraState.value.lensFacing == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        bindCameraIfReady(lifecycleOwner, surfaceProvider, nextFacing)
    }

    fun focusAt(
        nx: Float,
        ny: Float,
        w: Float,
        h: Float,
        meteringFactory: MeteringPointFactory? = null
    ) {
        cameraController.focusAt(nx, ny, w, h, meteringFactory)
    }

    fun capturePhoto() {
        if (_uiState.value.isCapturing) return
        viewModelScope.launch {
            val timerSec = _uiState.value.timerSetting.seconds
            if (timerSec > 0) {
                for (t in timerSec downTo 1) {
                    _uiState.update { it.copy(countdownRemaining = t) }
                    delay(1000)
                }
                _uiState.update { it.copy(countdownRemaining = null) }
            }

            _uiState.update { it.copy(isCapturing = true) }
            val result = cameraController.captureFullResBitmap()
            result.onSuccess { rawBmp ->
                val state = _uiState.value
                val exportRes = LutBitmapExporter.exportToGalleryAndShare(
                    context = getApplication(),
                    sourceBitmap = rawBmp,
                    lutData = state.activeLutData,
                    grade = state.gradeParams,
                    isOriginal = state.effectiveIsOriginal,
                    preset = SocialExportPreset.ORIGINAL_MAX,
                    activeAspectMode = state.aspectRatio,
                    format = state.exportFormat,
                    profileCode = if (state.effectiveIsOriginal) "ORI" else state.selectedProfile.code
                )
                val thumb = LutBitmapExporter.renderPreviewThumbnail(
                    source = rawBmp,
                    lutData = state.activeLutData,
                    grade = state.gradeParams,
                    isOriginal = state.effectiveIsOriginal,
                    maxDimension = 160
                )
                studioPreviewBase = createPreviewBase(rawBmp)
                _uiState.update {
                    it.copy(
                        isCapturing = false,
                        studioBitmap = rawBmp,
                        lastCapturedThumbnail = thumb,
                        lastExportOutcome = exportRes.getOrNull()
                    )
                }
                refreshStudioPreview()
                regenerateThumbnails(rawBmp, state.profiles)
                exportRes.onSuccess { out ->
                    showBanner("Saved ${out.width}×${out.height}px (${state.selectedProfile.code}) to Gallery")
                }.onFailure { err ->
                    showBanner("Captured in Studio, gallery save failed: ${err.message}")
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isCapturing = false) }
                showBanner("Capture failed: ${err.localizedMessage ?: "Camera error"}")
            }
        }
    }

    fun loadGalleryPhoto(uri: Uri) {
        viewModelScope.launch {
            PhotoLoader.loadFromUri(getApplication(), uri).onSuccess { bmp ->
                studioPreviewBase = createPreviewBase(bmp)
                _uiState.update {
                    it.copy(
                        appMode = AppMode.STUDIO,
                        studioBitmap = bmp,
                        studioPreviewBitmap = studioPreviewBase,
                        lastExportOutcome = null
                    )
                }
                refreshStudioPreview()
                regenerateThumbnails(bmp, _uiState.value.profiles)
                showBanner("Loaded ${bmp.width}×${bmp.height}px photo into Studio")
            }.onFailure { err ->
                showBanner("Could not open photo: ${err.localizedMessage}")
            }
        }
    }

    fun importLutOrXmp(uri: Uri) {
        viewModelScope.launch {
            repository.importProfileFromUri(uri).onSuccess { importedProfile ->
                val updatedList = repository.loadAllProfiles()
                val lutData = repository.getLutData(importedProfile)
                _uiState.update {
                    it.copy(
                        profiles = updatedList,
                        selectedProfile = importedProfile,
                        activeLutData = lutData,
                        isOriginalTone = false,
                        gradeParams = importedProfile.defaultGrade
                    )
                }
                refreshStudioPreview()
                _uiState.value.studioBitmap?.let { bmp ->
                    regenerateThumbnails(bmp, updatedList)
                }
                showBanner("Imported '${importedProfile.name}' (${importedProfile.sourceType.badgeLabel})")
            }.onFailure { err ->
                showBanner(err.message ?: "Failed to import LUT/XMP file")
            }
        }
    }

    fun deleteImportedProfile(profile: LutProfile) {
        viewModelScope.launch {
            repository.deleteImportedProfile(profile)
            val updatedList = repository.loadAllProfiles()
            val fallback = if (_uiState.value.selectedProfile.id == profile.id) {
                updatedList.getOrElse(1) { updatedList.first() }
            } else {
                _uiState.value.selectedProfile
            }
            val lutData = repository.getLutData(fallback)
            _uiState.update {
                it.copy(
                    profiles = updatedList,
                    selectedProfile = fallback,
                    activeLutData = lutData
                )
            }
            refreshStudioPreview()
            showBanner("Deleted '${profile.name}'")
        }
    }

    fun setShowExportSheet(show: Boolean) {
        _uiState.update { it.copy(showExportSheet = show, lastExportOutcome = if (show) null else it.lastExportOutcome) }
    }

    fun setShowLutVault(show: Boolean) {
        _uiState.update { it.copy(showLutVault = show) }
    }

    fun setExportPreset(preset: SocialExportPreset) {
        _uiState.update { it.copy(exportPreset = preset) }
        viewModelScope.launch { repository.saveExportConfig(preset, _uiState.value.exportFormat) }
    }

    fun setExportFormat(format: ExportFormat) {
        _uiState.update { it.copy(exportFormat = format) }
        viewModelScope.launch { repository.saveExportConfig(_uiState.value.exportPreset, format) }
    }

    fun runHighResExport(andShare: Boolean) {
        val state = _uiState.value
        val source = state.studioBitmap ?: run {
            showBanner("No photo loaded to export")
            return
        }
        if (state.isExporting) return

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val result = LutBitmapExporter.exportToGalleryAndShare(
                context = getApplication(),
                sourceBitmap = source,
                lutData = state.activeLutData,
                grade = state.gradeParams,
                isOriginal = state.effectiveIsOriginal,
                preset = state.exportPreset,
                activeAspectMode = state.aspectRatio,
                format = state.exportFormat,
                profileCode = if (state.effectiveIsOriginal) "ORI" else state.selectedProfile.code
            )
            result.onSuccess { outcome ->
                _uiState.update { it.copy(isExporting = false, lastExportOutcome = outcome) }
                if (andShare) {
                    launchShareIntent(outcome.shareUri, state.exportFormat.mimeType)
                } else {
                    showBanner("Exported ${outcome.width}×${outcome.height}px to Pictures/AlphaLens")
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isExporting = false) }
                showBanner("Export failed: ${err.localizedMessage}")
            }
        }
    }

    private fun createPreviewBase(source: Bitmap): Bitmap {
        val maxSide = 720
        val scale = min(maxSide.toFloat() / source.width, maxSide.toFloat() / source.height)
            .coerceAtMost(1f)
        if (scale >= 0.99f) return source
        return Bitmap.createScaledBitmap(
            source,
            (source.width * scale).roundToInt().coerceAtLeast(1),
            (source.height * scale).roundToInt().coerceAtLeast(1),
            true
        )
    }

    private fun refreshStudioPreview() {
        val base = studioPreviewBase ?: return
        if (base.isRecycled) return
        val state = _uiState.value
        if (state.appMode != AppMode.STUDIO && state.studioPreviewBitmap != null) return

        studioRenderJob?.cancel()
        studioRenderJob = viewModelScope.launch(Dispatchers.Default) {
            val graded = CpuLutProcessor.processBitmapParallel(
                source = base,
                lutData = state.activeLutData,
                grade = state.gradeParams,
                isOriginal = state.effectiveIsOriginal
            )
            _uiState.update { it.copy(studioPreviewBitmap = graded) }
        }
    }

    private fun launchShareIntent(uri: Uri, mimeType: String) {
        val ctx = getApplication<Application>()
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(shareIntent, "Share High-Res Photo").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(chooser)
    }

    private fun regenerateThumbnails(source: Bitmap?, profiles: List<LutProfile>) {
        if (source == null || source.isRecycled) return
        thumbnailJob?.cancel()
        thumbnailJob = viewModelScope.launch(Dispatchers.Default) {
            val items = profiles.map { p ->
                Triple(p.id, repository.getLutData(p), p.defaultGrade to p.isOriginalBypass)
            }
            val map = runCatching {
                LutBitmapExporter.renderPreviewThumbnailsBatch(
                    source = source,
                    items = items,
                    maxDimension = 112
                )
            }.getOrDefault(emptyMap())
            _uiState.update { it.copy(previewThumbnails = map) }
        }
    }

    private fun showBanner(message: String) {
        bannerJob?.cancel()
        _uiState.update { it.copy(statusBanner = message) }
        bannerJob = viewModelScope.launch {
            delay(3200)
            _uiState.update { it.copy(statusBanner = null) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        cameraController.unbind()
    }
}
