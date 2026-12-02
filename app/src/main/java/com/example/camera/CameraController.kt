package com.example.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.model.FlashSetting
import com.example.model.LensStop
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.roundToInt

data class CameraHardwareState(
    val isBound: Boolean = false,
    val hasError: String? = null,
    val lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    val minZoomRatio: Float = 1f,
    val maxZoomRatio: Float = 4f,
    val currentZoomRatio: Float = 1f,
    val lensStops: List<LensStop> = listOf(
        LensStop("1x", "24mm", 1f)
    ),
    val activeFocalDescription: String = "24mm • F1.8",
    val sensorIsoEstimate: String = "AUTO",
    val shutterEstimate: String = "1/120"
)

class CameraController(private val context: Context) {

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var preview: Preview? = null

    private val _state = MutableStateFlow(CameraHardwareState())
    val state: StateFlow<CameraHardwareState> = _state.asStateFlow()

    @OptIn(ExperimentalCamera2Interop::class)
    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        surfaceProvider: Preview.SurfaceProvider,
        lensFacing: Int,
        flashSetting: FlashSetting
    ) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching {
                val provider = future.get()
                cameraProvider = provider
                provider.unbindAll()

                val selector = CameraSelector.Builder()
                    .requireLensFacing(lensFacing)
                    .build()

                if (!provider.hasCamera(selector)) {
                    _state.value = _state.value.copy(
                        isBound = false,
                        hasError = "No camera lens detected on this device."
                    )
                    return@addListener
                }

                val newPreview = Preview.Builder()
                    .build()
                    .apply { setSurfaceProvider(surfaceProvider) }

                val newCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setFlashMode(flashSetting.toCameraXFlashMode())
                    .build()

                val boundCamera = provider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    newPreview,
                    newCapture
                )

                preview = newPreview
                imageCapture = newCapture
                camera = boundCamera

                val zoomState = boundCamera.cameraInfo.zoomState.value
                val minZ = zoomState?.minZoomRatio ?: 1f
                val maxZ = zoomState?.maxZoomRatio ?: 1f
                val curZ = zoomState?.zoomRatio ?: 1f

                val c2Info = runCatching { Camera2CameraInfo.from(boundCamera.cameraInfo) }.getOrNull()
                val focalLengths = c2Info?.getCameraCharacteristic(
                    CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS
                )
                val apertures = c2Info?.getCameraCharacteristic(
                    CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES
                )
                val baseAperture = apertures?.firstOrNull()?.let { "F${String.format(java.util.Locale.US, "%.1f", it)}" } ?: "F1.8"
                val stops = buildNativeLensStops(minZ, maxZ, lensFacing)

                _state.value = CameraHardwareState(
                    isBound = true,
                    hasError = null,
                    lensFacing = lensFacing,
                    minZoomRatio = minZ,
                    maxZoomRatio = maxZ,
                    currentZoomRatio = curZ,
                    lensStops = stops,
                    activeFocalDescription = "${formatEquivalentMm(curZ)} • $baseAperture",
                    sensorIsoEstimate = if (focalLengths != null && focalLengths.isNotEmpty()) "MULTI-AF" else "AUTO",
                    shutterEstimate = "1/125"
                )

                boundCamera.cameraInfo.zoomState.observe(lifecycleOwner) { zs ->
                    if (zs != null) {
                        _state.value = _state.value.copy(
                            minZoomRatio = zs.minZoomRatio,
                            maxZoomRatio = zs.maxZoomRatio,
                            currentZoomRatio = zs.zoomRatio,
                            activeFocalDescription = "${formatEquivalentMm(zs.zoomRatio)} • $baseAperture"
                        )
                    }
                }
            }.onFailure { err ->
                Log.e("AlphaLensCam", "Camera bind failed", err)
                _state.value = _state.value.copy(
                    isBound = false,
                    hasError = err.localizedMessage ?: "Camera unavailable"
                )
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun setZoomRatio(ratio: Float) {
        val cam = camera ?: return
        val zs = cam.cameraInfo.zoomState.value ?: return
        val clamped = ratio.coerceIn(zs.minZoomRatio, zs.maxZoomRatio)
        cam.cameraControl.setZoomRatio(clamped)
    }

    fun updateFlashMode(flashSetting: FlashSetting) {
        imageCapture?.flashMode = flashSetting.toCameraXFlashMode()
    }

    fun focusAt(
        normalizedX: Float,
        normalizedY: Float,
        viewWidth: Float,
        viewHeight: Float,
        meteringFactory: androidx.camera.core.MeteringPointFactory? = null
    ) {
        val cam = camera ?: return
        if (viewWidth <= 0f || viewHeight <= 0f) return
        val factory = meteringFactory ?: SurfaceOrientedMeteringPointFactory(viewWidth, viewHeight)
        val point = factory.createPoint(normalizedX * viewWidth, normalizedY * viewHeight)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        cam.cameraControl.startFocusAndMetering(action)
    }

    suspend fun captureFullResBitmap(mirrorFront: Boolean = true): Result<Bitmap> =
        suspendCancellableCoroutine { cont ->
            val capture = imageCapture
            if (capture == null) {
                cont.resume(Result.failure(IllegalStateException("Camera not ready")))
                return@suspendCancellableCoroutine
            }

            capture.takePicture(
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        val bmpResult = runCatching {
                            val decoded = imageProxyToBitmap(image)
                            val rot = image.imageInfo.rotationDegrees
                            val isFront = _state.value.lensFacing == CameraSelector.LENS_FACING_FRONT && mirrorFront
                            transformCapturedBitmap(decoded, rot, isFront)
                        }
                        image.close()
                        if (cont.isActive) cont.resume(bmpResult)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        if (cont.isActive) cont.resume(Result.failure(exception))
                    }
                }
            )
        }

    fun unbind() {
        cameraProvider?.unbindAll()
        camera = null
    }

    private fun imageProxyToBitmap(image: ImageProxy): Bitmap {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: error("Failed to decode captured frame")
    }

    private fun transformCapturedBitmap(source: Bitmap, rotationDegrees: Int, mirrorHorizontal: Boolean): Bitmap {
        if (rotationDegrees == 0 && !mirrorHorizontal) return source
        val matrix = Matrix().apply {
            if (rotationDegrees != 0) postRotate(rotationDegrees.toFloat())
            if (mirrorHorizontal) postScale(-1f, 1f)
        }
        val out = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (out !== source) source.recycle()
        return out
    }

    private fun buildNativeLensStops(minZoom: Float, maxZoom: Float, lensFacing: Int): List<LensStop> {
        if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
            return buildList {
                if (minZoom <= 0.85f) {
                    val r = (minZoom * 10f).roundToInt() / 10f
                    add(LensStop("${r}x", formatEquivalentMm(r), minZoom, isUltraWide = true))
                }
                add(LensStop("1x", "24mm", 1f.coerceIn(minZoom, maxZoom)))
            }
        }

        val stops = mutableListOf<LensStop>()
        if (minZoom <= 0.85f) {
            val uw = if (minZoom <= 0.55f) 0.5f else 0.6f
            val actual = uw.coerceAtLeast(minZoom)
            val label = if (actual <= 0.55f) "0.5x" else "0.6x"
            stops.add(LensStop(label, formatEquivalentMm(actual), actual, isUltraWide = true))
        }
        stops.add(LensStop("1x", "24mm", 1f.coerceIn(minZoom, maxZoom)))
        if (maxZoom >= 2.0f) {
            stops.add(LensStop("2x", "48mm", 2f, isTelephoto = true))
        }
        if (maxZoom >= 3.0f) {
            stops.add(LensStop("3x", "72mm", 3f, isTelephoto = true))
        }
        if (maxZoom >= 5.0f) {
            stops.add(LensStop("5x", "120mm", 5f, isTelephoto = true))
        }
        return stops
    }

    private fun formatEquivalentMm(zoomRatio: Float): String {
        val mm = (24f * zoomRatio).roundToInt().coerceAtLeast(10)
        return "${mm}mm"
    }

    private fun FlashSetting.toCameraXFlashMode(): Int = when (this) {
        FlashSetting.OFF -> ImageCapture.FLASH_MODE_OFF
        FlashSetting.AUTO -> ImageCapture.FLASH_MODE_AUTO
        FlashSetting.ON -> ImageCapture.FLASH_MODE_ON
    }
}
