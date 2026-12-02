package com.example.lut

import android.graphics.Bitmap
import android.graphics.Color
import com.example.model.ColorGradeParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure-Kotlin multi-core CPU implementation of the AlphaLens 3D LUT + Color Grading pipeline.
 * Matches the GLSL shader math without creating any EGL contexts.
 */
object CpuLutProcessor {

    suspend fun processBitmapParallel(
        source: Bitmap,
        lutData: LutData,
        grade: ColorGradeParams,
        isOriginal: Boolean
    ): Bitmap = coroutineScope {
        val w = source.width
        val h = source.height
        val srcPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)

        if (isOriginal) {
            return@coroutineScope Bitmap.createBitmap(srcPixels, w, h, Bitmap.Config.ARGB_8888)
        }

        val dstPixels = IntArray(w * h)
        val chunks = 4.coerceAtMost(h)
        val rowsPerChunk = (h + chunks - 1) / chunks

        (0 until chunks).map { chunkIdx ->
            async(Dispatchers.Default) {
                val startY = chunkIdx * rowsPerChunk
                val endY = min(startY + rowsPerChunk, h)
                processRows(srcPixels, dstPixels, w, h, startY, endY, lutData, grade)
            }
        }.awaitAll()

        Bitmap.createBitmap(dstPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    fun processBitmapSync(
        source: Bitmap,
        lutData: LutData,
        grade: ColorGradeParams,
        isOriginal: Boolean
    ): Bitmap {
        val w = source.width
        val h = source.height
        val srcPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)
        if (isOriginal) {
            return Bitmap.createBitmap(srcPixels, w, h, Bitmap.Config.ARGB_8888)
        }
        val dstPixels = IntArray(w * h)
        processRows(srcPixels, dstPixels, w, h, 0, h, lutData, grade)
        return Bitmap.createBitmap(dstPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun processRows(
        src: IntArray,
        dst: IntArray,
        width: Int,
        height: Int,
        startY: Int,
        endY: Int,
        lutData: LutData,
        grade: ColorGradeParams
    ) {
        val expMul = 2.0f.pow(grade.exposure)
        val tempOffsetR = grade.temperature * 0.12f + grade.tint * 0.06f
        val tintOffsetG = -grade.tint * 0.09f
        val tempOffsetB = -grade.temperature * 0.12f + grade.tint * 0.06f
        val contrastFactor = 1.0f + grade.contrast * 0.65f
        val lutMix = grade.lutIntensity.coerceIn(0f, 1f)
        val fadeLift = grade.fade * 0.14f
        val hasFade = grade.fade > 0.001f
        val hasVig = grade.vignette > 0.001f
        val vigScale = 0.7f + grade.vignette * 1.4f
        val vigStrength = grade.vignette * 0.85f

        val lutSize = lutData.size
        val maxIdx = (lutSize - 1).toFloat()
        val lutArr = lutData.rgbData
        val invW = 1f / width.coerceAtLeast(1)
        val invH = 1f / height.coerceAtLeast(1)

        for (y in startY until endY) {
            val ny = y * invH - 0.5f
            val rowOffset = y * width
            for (x in 0 until width) {
                val px = src[rowOffset + x]
                var r = ((px ushr 16) and 0xFF) / 255f
                var g = ((px ushr 8) and 0xFF) / 255f
                var b = (px and 0xFF) / 255f

                // 1. Exposure
                r *= expMul
                g *= expMul
                b *= expMul

                // 2. White Balance
                r = (r + tempOffsetR).coerceIn(0f, 1f)
                g = (g + tintOffsetG).coerceIn(0f, 1f)
                b = (b + tempOffsetB).coerceIn(0f, 1f)

                // 3. Shadows & Highlights
                if (grade.shadows != 0f || grade.highlights != 0f) {
                    val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val shMask = (1f - lum) * (1f - lum)
                    val hiMask = lum * lum
                    val delta = grade.shadows * shMask * 0.35f + grade.highlights * hiMask * 0.35f
                    r = (r + delta).coerceIn(0f, 1f)
                    g = (g + delta).coerceIn(0f, 1f)
                    b = (b + delta).coerceIn(0f, 1f)
                }

                // 4. Contrast
                if (grade.contrast != 0f) {
                    r = ((r - 0.5f) * contrastFactor + 0.5f).coerceIn(0f, 1f)
                    g = ((g - 0.5f) * contrastFactor + 0.5f).coerceIn(0f, 1f)
                    b = ((b - 0.5f) * contrastFactor + 0.5f).coerceIn(0f, 1f)
                }

                // 5. Vibrance & Saturation
                if (grade.vibrance != 0f || grade.saturation != 0f) {
                    val lum2 = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val maxC = max(r, max(g, b))
                    val minC = min(r, min(g, b))
                    val vibFactor = 1f + grade.vibrance * (1f - (maxC - minC)) * 0.9f
                    r = lum2 + (r - lum2) * vibFactor
                    g = lum2 + (g - lum2) * vibFactor
                    b = lum2 + (b - lum2) * vibFactor

                    val satFactor = 1f + grade.saturation
                    r = (lum2 + (r - lum2) * satFactor).coerceIn(0f, 1f)
                    g = (lum2 + (g - lum2) * satFactor).coerceIn(0f, 1f)
                    b = (lum2 + (b - lum2) * satFactor).coerceIn(0f, 1f)
                }

                // 6. Trilinear 3D LUT Lookup + Intensity
                if (lutMix > 0.001f) {
                    val rf = r * maxIdx
                    val gf = g * maxIdx
                    val bf = b * maxIdx

                    val r0 = floor(rf).toInt().coerceIn(0, lutSize - 1)
                    val g0 = floor(gf).toInt().coerceIn(0, lutSize - 1)
                    val b0 = floor(bf).toInt().coerceIn(0, lutSize - 1)
                    val r1 = ceil(rf).toInt().coerceIn(0, lutSize - 1)
                    val g1 = ceil(gf).toInt().coerceIn(0, lutSize - 1)
                    val b1 = ceil(bf).toInt().coerceIn(0, lutSize - 1)

                    val dr = rf - r0
                    val dg = gf - g0
                    val db = bf - b0

                    val lr = trilinear(lutArr, lutSize, r0, g0, b0, r1, g1, b1, dr, dg, db, 0)
                    val lg = trilinear(lutArr, lutSize, r0, g0, b0, r1, g1, b1, dr, dg, db, 1)
                    val lb = trilinear(lutArr, lutSize, r0, g0, b0, r1, g1, b1, dr, dg, db, 2)

                    r += (lr - r) * lutMix
                    g += (lg - g) * lutMix
                    b += (lb - b) * lutMix
                }

                // 7. Film Matte Fade
                if (hasFade) {
                    r = fadeLift + r * (1f - fadeLift)
                    g = fadeLift + g * (1f - fadeLift)
                    b = fadeLift + b * (1f - fadeLift)
                }

                // 8. Vignette
                if (hasVig) {
                    val nx = x * invW - 0.5f
                    val distSq = nx * nx + ny * ny
                    val edge = distSq * vigScale
                    // smoothstep(0.65, 0.12, edge)
                    val t = ((0.65f - edge) / (0.65f - 0.12f)).coerceIn(0f, 1f)
                    val vig = t * t * (3f - 2f * t)
                    val factor = 1f + (vig - 1f) * vigStrength
                    r *= factor
                    g *= factor
                    b *= factor
                }

                val ri = (r.coerceIn(0f, 1f) * 255f).roundToInt()
                val gi = (g.coerceIn(0f, 1f) * 255f).roundToInt()
                val bi = (b.coerceIn(0f, 1f) * 255f).roundToInt()
                dst[rowOffset + x] = Color.argb(255, ri, gi, bi)
            }
        }
    }

    private fun trilinear(
        data: FloatArray,
        size: Int,
        r0: Int, g0: Int, b0: Int,
        r1: Int, g1: Int, b1: Int,
        dr: Float, dg: Float, db: Float,
        c: Int
    ): Float {
        val c000 = data[((b0 * size + g0) * size + r0) * 3 + c]
        val c100 = data[((b0 * size + g0) * size + r1) * 3 + c]
        val c010 = data[((b0 * size + g1) * size + r0) * 3 + c]
        val c110 = data[((b0 * size + g1) * size + r1) * 3 + c]
        val c001 = data[((b1 * size + g0) * size + r0) * 3 + c]
        val c101 = data[((b1 * size + g0) * size + r1) * 3 + c]
        val c011 = data[((b1 * size + g1) * size + r0) * 3 + c]
        val c111 = data[((b1 * size + g1) * size + r1) * 3 + c]

        val c00 = c000 + (c100 - c000) * dr
        val c10 = c010 + (c110 - c010) * dr
        val c01 = c001 + (c101 - c001) * dr
        val c11 = c011 + (c111 - c011) * dr

        val c0 = c00 + (c10 - c00) * dg
        val c1 = c01 + (c11 - c01) * dg
        return c0 + (c1 - c0) * db
    }
}
