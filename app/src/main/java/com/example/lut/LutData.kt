package com.example.lut

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Represents a 3D Color Lookup Table of dimension [size] x [size] x [size].
 * Data layout matches Adobe .cube standard: R varies fastest, then G, then B.
 * index(r, g, b) = (b * size * size + g * size + r) * 3
 */
class LutData(
    val size: Int,
    val rgbData: FloatArray
) {
    init {
        require(size in 2..65) { "Unsupported LUT size: $size" }
        require(rgbData.size == size * size * size * 3) {
            "Expected ${size * size * size * 3} floats, got ${rgbData.size}"
        }
    }

    fun sampleTrilinear(r: Float, g: Float, b: Float): FloatArray {
        val maxIdx = (size - 1).toFloat()
        val rf = r.coerceIn(0f, 1f) * maxIdx
        val gf = g.coerceIn(0f, 1f) * maxIdx
        val bf = b.coerceIn(0f, 1f) * maxIdx

        val r0 = floor(rf).toInt().coerceIn(0, size - 1)
        val g0 = floor(gf).toInt().coerceIn(0, size - 1)
        val b0 = floor(bf).toInt().coerceIn(0, size - 1)

        val r1 = ceil(rf).toInt().coerceIn(0, size - 1)
        val g1 = ceil(gf).toInt().coerceIn(0, size - 1)
        val b1 = ceil(bf).toInt().coerceIn(0, size - 1)

        val dr = rf - r0
        val dg = gf - g0
        val db = bf - b0

        val out = FloatArray(3)
        for (c in 0 until 3) {
            val c000 = getChannel(r0, g0, b0, c)
            val c100 = getChannel(r1, g0, b0, c)
            val c010 = getChannel(r0, g1, b0, c)
            val c110 = getChannel(r1, g1, b0, c)
            val c001 = getChannel(r0, g0, b1, c)
            val c101 = getChannel(r1, g0, b1, c)
            val c011 = getChannel(r0, g1, b1, c)
            val c111 = getChannel(r1, g1, b1, c)

            val c00 = c000 + (c100 - c000) * dr
            val c10 = c010 + (c110 - c010) * dr
            val c01 = c001 + (c101 - c001) * dr
            val c11 = c011 + (c111 - c011) * dr

            val c0 = c00 + (c10 - c00) * dg
            val c1 = c01 + (c11 - c01) * dg

            out[c] = (c0 + (c1 - c0) * db).coerceIn(0f, 1f)
        }
        return out
    }

    private fun getChannel(r: Int, g: Int, b: Int, c: Int): Float {
        val idx = ((b * size + g) * size + r) * 3 + c
        return rgbData[idx]
    }

    fun resample(targetSize: Int): LutData {
        if (size == targetSize) return this
        val out = FloatArray(targetSize * targetSize * targetSize * 3)
        val denom = (targetSize - 1).toFloat()
        var ptr = 0
        for (b in 0 until targetSize) {
            val bf = b / denom
            for (g in 0 until targetSize) {
                val gf = g / denom
                for (r in 0 until targetSize) {
                    val rf = r / denom
                    val s = sampleTrilinear(rf, gf, bf)
                    out[ptr++] = s[0]
                    out[ptr++] = s[1]
                    out[ptr++] = s[2]
                }
            }
        }
        return LutData(targetSize, out)
    }

    /**
     * Converts the 3D LUT into a 2D tiled RGBA8 Bitmap of width = size*size, height = size.
     * Tile x = b * size + r, y = g.
     */
    fun toTiledRgbaBitmap(): Bitmap {
        val width = size * size
        val height = size
        val pixels = IntArray(width * height)
        for (b in 0 until size) {
            for (g in 0 until size) {
                for (r in 0 until size) {
                    val srcIdx = ((b * size + g) * size + r) * 3
                    val rr = (rgbData[srcIdx].coerceIn(0f, 1f) * 255f).roundToInt()
                    val gg = (rgbData[srcIdx + 1].coerceIn(0f, 1f) * 255f).roundToInt()
                    val bb = (rgbData[srcIdx + 2].coerceIn(0f, 1f) * 255f).roundToInt()
                    val x = b * size + r
                    val y = g
                    pixels[y * width + x] = Color.argb(255, rr, gg, bb)
                }
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    fun serializeToCubeString(title: String): String {
        val sb = StringBuilder(size * size * size * 24)
        sb.append("TITLE \"").append(title.replace("\"", "'")).append("\"\n")
        sb.append("LUT_3D_SIZE ").append(size).append("\n")
        sb.append("DOMAIN_MIN 0.0 0.0 0.0\n")
        sb.append("DOMAIN_MAX 1.0 1.0 1.0\n")
        var ptr = 0
        while (ptr < rgbData.size) {
            sb.append(String.format(java.util.Locale.US, "%.6f %.6f %.6f\n",
                rgbData[ptr], rgbData[ptr + 1], rgbData[ptr + 2]))
            ptr += 3
        }
        return sb.toString()
    }

    companion object {
        const val GPU_LUT_SIZE = 33

        fun identity(size: Int = GPU_LUT_SIZE): LutData {
            val out = FloatArray(size * size * size * 3)
            val denom = (size - 1).toFloat()
            var ptr = 0
            for (b in 0 until size) {
                for (g in 0 until size) {
                    for (r in 0 until size) {
                        out[ptr++] = r / denom
                        out[ptr++] = g / denom
                        out[ptr++] = b / denom
                    }
                }
            }
            return LutData(size, out)
        }
    }
}
