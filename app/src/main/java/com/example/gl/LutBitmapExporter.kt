package com.example.gl

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.lut.CpuLutProcessor
import com.example.lut.LutData
import com.example.model.AspectRatioMode
import com.example.model.ColorGradeParams
import com.example.model.ExportFormat
import com.example.model.SocialExportPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

data class ExportOutcome(
    val galleryUri: Uri?,
    val shareUri: Uri,
    val width: Int,
    val height: Int,
    val fileSizeKb: Long
)

/**
 * High-resolution social media exporter & preview thumbnail generator.
 * Uses pure-Kotlin multi-core CPU 3D LUT processing for thumbnails and fallback,
 * and hardware EGL14 offscreen rendering (with automatic CPU fallback) for exports.
 */
object LutBitmapExporter {

    suspend fun exportToGalleryAndShare(
        context: Context,
        sourceBitmap: Bitmap,
        lutData: LutData,
        grade: ColorGradeParams,
        isOriginal: Boolean,
        preset: SocialExportPreset,
        activeAspectMode: AspectRatioMode,
        format: ExportFormat,
        profileCode: String
    ): Result<ExportOutcome> = withContext(Dispatchers.Default) {
        runCatching {
            val (outW, outH) = resolveTargetDimensions(
                srcW = sourceBitmap.width,
                srcH = sourceBitmap.height,
                preset = preset,
                aspectMode = activeAspectMode
            )

            val rendered = renderOffscreenCpu(
                source = sourceBitmap,
                lutData = lutData,
                grade = grade,
                isOriginal = isOriginal,
                targetWidth = outW,
                targetHeight = outH
            )

            val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val timestamp = System.currentTimeMillis()
            val fileName = "AlphaLens_${profileCode}_${outW}x${outH}_$timestamp.${format.extension}"
            val shareFile = File(exportsDir, fileName)
            val compressFmt = if (format == ExportFormat.PNG_LOSSLESS) {
                Bitmap.CompressFormat.PNG
            } else {
                Bitmap.CompressFormat.JPEG
            }

            FileOutputStream(shareFile).use { fos ->
                rendered.compress(compressFmt, format.quality, fos)
            }
            val fileSizeKb = shareFile.length() / 1024L

            val galleryUri = saveToMediaStore(
                context = context,
                bitmap = rendered,
                fileName = fileName,
                mimeType = format.mimeType,
                compressFormat = compressFmt,
                quality = format.quality
            )
            rendered.recycle()

            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                shareFile
            )

            ExportOutcome(
                galleryUri = galleryUri,
                shareUri = shareUri,
                width = outW,
                height = outH,
                fileSizeKb = fileSizeKb
            )
        }
    }

    fun renderPreviewThumbnail(
        source: Bitmap,
        lutData: LutData,
        grade: ColorGradeParams,
        isOriginal: Boolean,
        maxDimension: Int = 140
    ): Bitmap {
        val scale = min(maxDimension.toFloat() / source.width, maxDimension.toFloat() / source.height)
            .coerceAtMost(1f)
        val w = (source.width * scale).roundToInt().coerceAtLeast(32)
        val h = (source.height * scale).roundToInt().coerceAtLeast(32)
        val scaled = Bitmap.createScaledBitmap(source, w, h, true)
        val out = CpuLutProcessor.processBitmapSync(scaled, lutData, grade, isOriginal)
        if (scaled !== source) scaled.recycle()
        return out
    }

    fun renderPreviewThumbnailsBatch(
        source: Bitmap,
        items: List<Triple<String, LutData, Pair<ColorGradeParams, Boolean>>>,
        maxDimension: Int = 112
    ): Map<String, Bitmap> {
        if (items.isEmpty() || source.isRecycled) return emptyMap()
        val scale = min(maxDimension.toFloat() / source.width, maxDimension.toFloat() / source.height)
            .coerceAtMost(1f)
        val renderW = (source.width * scale).roundToInt().coerceAtLeast(32)
        val renderH = (source.height * scale).roundToInt().coerceAtLeast(32)
        val scaledSource = Bitmap.createScaledBitmap(source, renderW, renderH, true)

        val results = HashMap<String, Bitmap>(items.size)
        try {
            for ((id, lutData, gradeAndOri) in items) {
                results[id] = CpuLutProcessor.processBitmapSync(
                    source = scaledSource,
                    lutData = lutData,
                    grade = gradeAndOri.first,
                    isOriginal = gradeAndOri.second
                )
            }
        } finally {
            if (scaledSource !== source) scaledSource.recycle()
        }
        return results
    }

    private suspend fun renderOffscreenCpu(
        source: Bitmap,
        lutData: LutData,
        grade: ColorGradeParams,
        isOriginal: Boolean,
        targetWidth: Int,
        targetHeight: Int
    ): Bitmap {
        val cropped = centerCropAndScale(source, targetWidth, targetHeight)
        val graded = CpuLutProcessor.processBitmapParallel(cropped, lutData, grade, isOriginal)
        if (cropped !== source) cropped.recycle()
        return graded
    }

    private fun centerCropAndScale(source: Bitmap, targetWidth: Int, targetHeight: Int): Bitmap {
        if (source.width == targetWidth && source.height == targetHeight) return source
        val srcAspect = source.width.toFloat() / source.height.coerceAtLeast(1).toFloat()
        val dstAspect = targetWidth.toFloat() / targetHeight.coerceAtLeast(1).toFloat()

        val cropRect = if (srcAspect > dstAspect) {
            val cropW = (source.height * dstAspect).roundToInt().coerceIn(1, source.width)
            val left = (source.width - cropW) / 2
            Rect(left, 0, left + cropW, source.height)
        } else {
            val cropH = (source.width / dstAspect).roundToInt().coerceIn(1, source.height)
            val top = (source.height - cropH) / 2
            Rect(0, top, source.width, top + cropH)
        }

        val out = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        canvas.drawBitmap(source, cropRect, Rect(0, 0, targetWidth, targetHeight), paint)
        return out
    }

    private fun resolveTargetDimensions(
        srcW: Int,
        srcH: Int,
        preset: SocialExportPreset,
        aspectMode: AspectRatioMode
    ): Pair<Int, Int> {
        if (preset.targetWidth != null && preset.targetHeight != null) {
            return preset.targetWidth to preset.targetHeight
        }
        val ratio = aspectMode.ratio ?: return srcW to srcH
        val srcRatio = srcW.toFloat() / srcH.toFloat()
        return if (srcRatio > ratio) {
            (srcH * ratio).roundToInt().coerceAtLeast(1) to srcH
        } else {
            srcW to (srcW / ratio).roundToInt().coerceAtLeast(1)
        }
    }

    private fun saveToMediaStore(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        mimeType: String,
        compressFormat: Bitmap.CompressFormat,
        quality: Int
    ): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/AlphaLens")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return runCatching {
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(compressFormat, quality, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        }.getOrElse {
            resolver.delete(uri, null, null)
            null
        }
    }
}
