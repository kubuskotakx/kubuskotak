package com.example.lut

import com.example.model.ColorGradeParams
import com.example.model.LutProfile
import com.example.model.LutSourceType
import kotlin.math.pow

/**
 * Generates authentic Sony Creative Look & Pro Cinema 3D LUTs mathematically at 33x33x33.
 */
object BuiltinLutGenerator {

    fun getBuiltinProfiles(): List<LutProfile> = listOf(
        LutProfile(
            id = "builtin_ori",
            name = "Original",
            code = "ORI",
            sourceType = LutSourceType.ORIGINAL,
            description = "Pure ungraded native sensor tone",
            accentHex = 0xFFF8FAFC,
            isOriginalBypass = true
        ),
        LutProfile(
            id = "builtin_st",
            name = "Sony ST",
            code = "ST",
            sourceType = LutSourceType.SONY_CREATIVE_LOOK,
            description = "Standard Sony Alpha balanced contrast & clean whites",
            accentHex = 0xFFFF6B00
        ),
        LutProfile(
            id = "builtin_pt",
            name = "Sony PT",
            code = "PT",
            sourceType = LutSourceType.SONY_CREATIVE_LOOK,
            description = "Portrait look with creamy skin tones & gentle rolloff",
            accentHex = 0xFFF59E0B
        ),
        LutProfile(
            id = "builtin_vv",
            name = "Sony VV",
            code = "VV",
            sourceType = LutSourceType.SONY_CREATIVE_LOOK,
            description = "Vivid high-impact color tuned for Instagram feeds",
            accentHex = 0xFF38BDF8
        ),
        LutProfile(
            id = "builtin_fl",
            name = "Sony FL",
            code = "FL",
            sourceType = LutSourceType.SONY_CREATIVE_LOOK,
            description = "Film look with deep contrast, rich cyan sky & matte blacks",
            accentHex = 0xFF10B981
        ),
        LutProfile(
            id = "builtin_in",
            name = "Sony IN",
            code = "IN",
            sourceType = LutSourceType.SONY_CREATIVE_LOOK,
            description = "Instant analog print warmth with soft lifted shadows",
            accentHex = 0xFFFB7185
        ),
        LutProfile(
            id = "builtin_slog3",
            name = "S-Cine709",
            code = "SC",
            sourceType = LutSourceType.BUILTIN_FILM,
            description = "Cinema S-Cinetone inspired skin & teal-amber separation",
            accentHex = 0xFF06B6D4
        ),
        LutProfile(
            id = "builtin_portra",
            name = "Portra 400",
            code = "P4",
            sourceType = LutSourceType.BUILTIN_FILM,
            description = "Warm golden-hour editorial film emulation",
            accentHex = 0xFFFBBF24
        ),
        LutProfile(
            id = "builtin_tokyo",
            name = "Tokyo Neon",
            code = "TN",
            sourceType = LutSourceType.BUILTIN_FILM,
            description = "Cool midnight shadows & crisp neon highlight pop",
            accentHex = 0xFFA855F7
        ),
        LutProfile(
            id = "builtin_bw",
            name = "Alpha BW",
            code = "BW",
            sourceType = LutSourceType.SONY_CREATIVE_LOOK,
            description = "Acros-style high-contrast monochrome silver gelatin",
            accentHex = 0xFF94A3B8
        )
    )

    fun generateLutForId(id: String): LutData {
        val size = LutData.GPU_LUT_SIZE
        if (id == "builtin_ori") return LutData.identity(size)

        val out = FloatArray(size * size * size * 3)
        val denom = (size - 1).toFloat()
        var ptr = 0
        for (bi in 0 until size) {
            val b0 = bi / denom
            for (gi in 0 until size) {
                val g0 = gi / denom
                for (ri in 0 until size) {
                    val r0 = ri / denom
                    val mapped = transformRgb(id, r0, g0, b0)
                    out[ptr++] = mapped[0].coerceIn(0f, 1f)
                    out[ptr++] = mapped[1].coerceIn(0f, 1f)
                    out[ptr++] = mapped[2].coerceIn(0f, 1f)
                }
            }
        }
        return LutData(size, out)
    }

    private fun transformRgb(id: String, rIn: Float, gIn: Float, bIn: Float): FloatArray {
        return when (id) {
            "builtin_st" -> {
                // Clean S-curve + slight crispness
                val r = sCurve(rIn, 0.14f)
                val g = sCurve(gIn, 0.14f)
                val b = sCurve(bIn, 0.14f)
                adjustSaturation(r, g, b, 1.06f)
            }
            "builtin_pt" -> {
                // Soft highlight rolloff, warm skin midtones, gentle contrast
                val r = smoothRolloff(sCurve(rIn, 0.06f) * 1.02f)
                val g = smoothRolloff(sCurve(gIn, 0.06f) * 1.005f)
                val b = smoothRolloff(sCurve(bIn, 0.06f) * 0.965f)
                val sat = adjustSaturation(r, g, b, 0.95f)
                // Lift blacks subtly
                floatArrayOf(
                    0.018f + sat[0] * 0.982f,
                    0.015f + sat[1] * 0.985f,
                    0.020f + sat[2] * 0.980f
                )
            }
            "builtin_vv" -> {
                val r = sCurve(rIn, 0.22f)
                val g = sCurve(gIn, 0.22f)
                val b = sCurve(bIn, 0.22f)
                adjustSaturation(r, g, b, 1.24f)
            }
            "builtin_fl" -> {
                // Sony FL: deeper blacks, muted greens, rich cyan/teal blues, warm highlights
                val r = sCurve(rIn, 0.26f)
                val g = sCurve(gIn, 0.24f)
                val b = sCurve(bIn, 0.22f)
                val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                val shadowWeight = (1f - lum).pow(1.6f)
                val highWeight = lum.pow(1.5f)
                val rToned = (r + highWeight * 0.035f - shadowWeight * 0.025f).coerceIn(0f, 1f)
                val gToned = (g + shadowWeight * 0.012f).coerceIn(0f, 1f)
                val bToned = (b + shadowWeight * 0.032f - highWeight * 0.025f).coerceIn(0f, 1f)
                val sat = adjustSaturation(rToned, gToned, bToned, 0.90f)
                // Slight matte black floor
                floatArrayOf(
                    0.032f + sat[0] * 0.955f,
                    0.035f + sat[1] * 0.955f,
                    0.038f + sat[2] * 0.950f
                )
            }
            "builtin_in" -> {
                // Nostalgic analog print: faded matte blacks, warm midtones, teal shadows
                val r = sCurve(rIn, 0.12f)
                val g = sCurve(gIn, 0.10f)
                val b = sCurve(bIn, 0.08f)
                val sat = adjustSaturation(r, g, b, 0.84f)
                floatArrayOf(
                    0.055f + sat[0] * 0.92f,
                    0.048f + sat[1] * 0.90f,
                    0.036f + sat[2] * 0.84f
                )
            }
            "builtin_slog3" -> {
                // S-Cinetone inspired: silky highlight shoulder + teal-orange subtle balance
                val r = smoothRolloff(sCurve(rIn, 0.18f))
                val g = smoothRolloff(sCurve(gIn, 0.18f))
                val b = smoothRolloff(sCurve(bIn, 0.18f))
                val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                val sh = (1f - lum).pow(1.8f)
                val hi = lum.pow(1.4f)
                val rr = (r + hi * 0.04f - sh * 0.03f).coerceIn(0f, 1f)
                val gg = (g + hi * 0.01f + sh * 0.01f).coerceIn(0f, 1f)
                val bb = (b - hi * 0.03f + sh * 0.045f).coerceIn(0f, 1f)
                adjustSaturation(rr, gg, bb, 1.04f)
            }
            "builtin_portra" -> {
                // Portra 400: warm amber skin, open shadows, bright airy highlights
                val r = sCurve(rIn.pow(0.95f), 0.10f)
                val g = sCurve(gIn.pow(0.97f), 0.10f)
                val b = sCurve(bIn.pow(1.03f), 0.08f)
                val sat = adjustSaturation(r, g, b, 1.08f)
                floatArrayOf(
                    0.024f + sat[0] * 0.976f,
                    0.020f + sat[1] * 0.972f,
                    0.016f + sat[2] * 0.945f
                )
            }
            "builtin_tokyo" -> {
                // Cool cobalt shadows + vibrant magenta/cyan highlights
                val r = sCurve(rIn, 0.25f)
                val g = sCurve(gIn, 0.25f)
                val b = sCurve(bIn, 0.25f)
                val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                val sh = (1f - lum).pow(1.5f)
                val rr = (r - sh * 0.045f).coerceIn(0f, 1f)
                val gg = (g - sh * 0.015f).coerceIn(0f, 1f)
                val bb = (b + sh * 0.075f).coerceIn(0f, 1f)
                adjustSaturation(rr, gg, bb, 1.16f)
            }
            "builtin_bw" -> {
                // Red-filter-assisted Acros B&W contrast
                val mono = (0.34f * rIn + 0.54f * gIn + 0.12f * bIn).coerceIn(0f, 1f)
                val c = sCurve(mono, 0.34f)
                floatArrayOf(c, c, c)
            }
            else -> floatArrayOf(rIn, gIn, bIn)
        }
    }

    private fun sCurve(x: Float, amount: Float): Float {
        val clamped = x.coerceIn(0f, 1f)
        val smooth = clamped * clamped * (3f - 2f * clamped)
        return (clamped + (smooth - clamped) * amount * 1.8f).coerceIn(0f, 1f)
    }

    private fun smoothRolloff(x: Float): Float {
        val c = x.coerceIn(0f, 1.2f)
        return if (c > 0.75f) {
            val t = ((c - 0.75f) / 0.45f).coerceIn(0f, 1f)
            0.75f + (t - t * t * 0.35f) * 0.25f
        } else c
    }

    private fun adjustSaturation(r: Float, g: Float, b: Float, sat: Float): FloatArray {
        val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
        return floatArrayOf(
            (lum + (r - lum) * sat).coerceIn(0f, 1f),
            (lum + (g - lum) * sat).coerceIn(0f, 1f),
            (lum + (b - lum) * sat).coerceIn(0f, 1f)
        )
    }
}
