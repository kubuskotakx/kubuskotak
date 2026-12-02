package com.example.lut

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.ColorGradeParams
import com.example.model.LutProfile
import com.example.model.LutSourceType
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.UUID
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.roundToInt

data class ImportedLutResult(
    val profile: LutProfile,
    val lutData: LutData
)

/**
 * Parses and normalizes external color grading files:
 * - Adobe/DaVinci Resolve .cube (3D LUT & 1D LUT)
 * - Autodesk/Sony .3dl (3D LUT)
 * - Adobe Lightroom / Camera Raw .xmp preset profiles
 */
object LutImporter {

    fun importFromUri(context: Context, uri: Uri, lutsDir: File): Result<ImportedLutResult> {
        return runCatching {
            val fileName = resolveFileName(context, uri) ?: "Custom_Profile.cube"
            val ext = fileName.substringAfterLast('.', "").lowercase()
            val rawText = context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream)).readText()
            } ?: error("Cannot read selected file.")

            val baseTitle = fileName.substringBeforeLast('.').ifBlank { "Imported Look" }
            val (lutData, sourceType, gradeParams, parsedTitle) = when (ext) {
                "cube" -> {
                    val parsed = parseCube(rawText, baseTitle)
                    Quad(parsed.lutData, LutSourceType.IMPORTED_CUBE, ColorGradeParams.DEFAULT, parsed.title)
                }
                "3dl" -> {
                    val lut = parse3dl(rawText)
                    Quad(lut, LutSourceType.IMPORTED_3DL, ColorGradeParams.DEFAULT, baseTitle)
                }
                "xmp" -> {
                    val xmp = parseLightroomXmp(rawText, baseTitle)
                    Quad(xmp.lutData, LutSourceType.IMPORTED_XMP, xmp.gradeParams, xmp.title)
                }
                else -> {
                    // Attempt auto-detection by content
                    when {
                        rawText.contains("x:xmpmeta", ignoreCase = true) ||
                            rawText.contains("crs:", ignoreCase = true) -> {
                            val xmp = parseLightroomXmp(rawText, baseTitle)
                            Quad(xmp.lutData, LutSourceType.IMPORTED_XMP, xmp.gradeParams, xmp.title)
                        }
                        rawText.contains("LUT_3D_SIZE") || rawText.contains("LUT_1D_SIZE") -> {
                            val parsed = parseCube(rawText, baseTitle)
                            Quad(parsed.lutData, LutSourceType.IMPORTED_CUBE, ColorGradeParams.DEFAULT, parsed.title)
                        }
                        else -> error("Unsupported format '.$ext'. Use .cube, .3dl, or Lightroom .xmp")
                    }
                }
            }

            // Normalize to GPU-safe 33x33x33 for universal hardware support
            val normalizedLut = if (lutData.size > LutData.GPU_LUT_SIZE) {
                lutData.resample(LutData.GPU_LUT_SIZE)
            } else {
                lutData
            }

            if (!lutsDir.exists()) lutsDir.mkdirs()
            val id = "imp_${UUID.randomUUID().toString().take(8)}"
            val outFile = File(lutsDir, "$id.cube")
            outFile.writeText(normalizedLut.serializeToCubeString(parsedTitle))

            val badge = when (sourceType) {
                LutSourceType.IMPORTED_XMP -> "LR"
                LutSourceType.IMPORTED_3DL -> "3DL"
                else -> "LUT"
            }

            val profile = LutProfile(
                id = id,
                name = parsedTitle.take(22),
                code = badge,
                sourceType = sourceType,
                description = "Imported ${sourceType.badgeLabel} (${normalizedLut.size}³)",
                accentHex = when (sourceType) {
                    LutSourceType.IMPORTED_XMP -> 0xFF38BDF8
                    LutSourceType.IMPORTED_3DL -> 0xFFA855F7
                    else -> 0xFFFF6B00
                },
                filePath = outFile.absolutePath,
                defaultGrade = gradeParams
            )
            ImportedLutResult(profile, normalizedLut)
        }
    }

    fun loadCubeFile(file: File): LutData? {
        if (!file.exists()) return null
        return runCatching {
            parseCube(file.readText(), file.nameWithoutExtension).lutData
        }.getOrNull()
    }

    private data class Quad(
        val lutData: LutData,
        val sourceType: LutSourceType,
        val gradeParams: ColorGradeParams,
        val title: String
    )

    private data class ParsedCube(
        val title: String,
        val lutData: LutData
    )

    private fun parseCube(content: String, fallbackTitle: String): ParsedCube {
        var title = fallbackTitle
        var size3d = -1
        var size1d = -1
        var domainMin = floatArrayOf(0f, 0f, 0f)
        var domainMax = floatArrayOf(1f, 1f, 1f)
        val entries = ArrayList<Float>(33 * 33 * 33 * 3)

        content.lineSequence().forEach { rawLine ->
            val line = rawLine.substringBefore('#').trim()
            if (line.isEmpty()) return@forEach

            when {
                line.startsWith("TITLE", ignoreCase = true) -> {
                    val extracted = line.substringAfter(' ').trim().trim('"')
                    if (extracted.isNotBlank()) title = extracted
                }
                line.startsWith("LUT_3D_SIZE", ignoreCase = true) -> {
                    size3d = line.split(Regex("\\s+")).getOrNull(1)?.toIntOrNull() ?: -1
                }
                line.startsWith("LUT_1D_SIZE", ignoreCase = true) -> {
                    size1d = line.split(Regex("\\s+")).getOrNull(1)?.toIntOrNull() ?: -1
                }
                line.startsWith("DOMAIN_MIN", ignoreCase = true) -> {
                    val parts = line.split(Regex("[\\s,]+"))
                    if (parts.size >= 4) {
                        domainMin = floatArrayOf(
                            parts[1].toFloatOrNull() ?: 0f,
                            parts[2].toFloatOrNull() ?: 0f,
                            parts[3].toFloatOrNull() ?: 0f
                        )
                    }
                }
                line.startsWith("DOMAIN_MAX", ignoreCase = true) -> {
                    val parts = line.split(Regex("[\\s,]+"))
                    if (parts.size >= 4) {
                        domainMax = floatArrayOf(
                            parts[1].toFloatOrNull() ?: 1f,
                            parts[2].toFloatOrNull() ?: 1f,
                            parts[3].toFloatOrNull() ?: 1f
                        )
                    }
                }
                line.startsWith("LUT_3D_INPUT_RANGE", ignoreCase = true) ||
                    line.startsWith("LUT_1D_INPUT_RANGE", ignoreCase = true) -> {
                    // Ignored metadata
                }
                else -> {
                    val parts = line.split(Regex("[\\s,]+"))
                    if (parts.size >= 3) {
                        val r = parts[0].toFloatOrNull()
                        val g = parts[1].toFloatOrNull()
                        val b = parts[2].toFloatOrNull()
                        if (r != null && g != null && b != null) {
                            val nr = normalizeDomain(r, domainMin[0], domainMax[0])
                            val ng = normalizeDomain(g, domainMin[1], domainMax[1])
                            val nb = normalizeDomain(b, domainMin[2], domainMax[2])
                            entries.add(nr)
                            entries.add(ng)
                            entries.add(nb)
                        }
                    }
                }
            }
        }

        if (size3d > 0) {
            val expected = size3d * size3d * size3d * 3
            require(entries.size >= expected) {
                "Invalid .cube 3D LUT: expected ${size3d}³ entries, found ${entries.size / 3}"
            }
            val data = FloatArray(expected) { idx -> entries[idx] }
            return ParsedCube(title, LutData(size3d, data))
        }

        if (size1d > 0) {
            val expected = size1d * 3
            require(entries.size >= expected) {
                "Invalid .cube 1D LUT: expected $size1d entries, found ${entries.size / 3}"
            }
            return ParsedCube(title, expand1dTo3d(entries, size1d))
        }

        // Infer cube size if header omitted LUT_3D_SIZE
        val count = entries.size / 3
        val inferred = cbrt(count.toDouble()).roundToInt()
        require(inferred >= 2 && inferred * inferred * inferred == count) {
            "Could not detect LUT_3D_SIZE in .cube file"
        }
        return ParsedCube(title, LutData(inferred, entries.toFloatArray()))
    }

    private fun expand1dTo3d(entries1d: List<Float>, size1d: Int): LutData {
        val target = LutData.GPU_LUT_SIZE
        val out = FloatArray(target * target * target * 3)
        fun sample1d(v: Float, channel: Int): Float {
            val pos = v.coerceIn(0f, 1f) * (size1d - 1)
            val i0 = pos.toInt().coerceIn(0, size1d - 1)
            val i1 = (i0 + 1).coerceIn(0, size1d - 1)
            val frac = pos - i0
            val c0 = entries1d[i0 * 3 + channel]
            val c1 = entries1d[i1 * 3 + channel]
            return (c0 + (c1 - c0) * frac).coerceIn(0f, 1f)
        }
        val denom = (target - 1).toFloat()
        var ptr = 0
        for (b in 0 until target) {
            val bVal = sample1d(b / denom, 2)
            for (g in 0 until target) {
                val gVal = sample1d(g / denom, 1)
                for (r in 0 until target) {
                    out[ptr++] = sample1d(r / denom, 0)
                    out[ptr++] = gVal
                    out[ptr++] = bVal
                }
            }
        }
        return LutData(target, out)
    }

    private fun parse3dl(content: String): LutData {
        val rawTriplets = ArrayList<FloatArray>()
        var maxVal = 0f

        content.lineSequence().forEach { rawLine ->
            val line = rawLine.substringBefore('#').trim()
            if (line.isEmpty()) return@forEach
            val parts = line.split(Regex("\\s+")).mapNotNull { it.toFloatOrNull() }
            if (parts.size == 3) {
                parts.forEach { if (it > maxVal) maxVal = it }
                rawTriplets.add(floatArrayOf(parts[0], parts[1], parts[2]))
            }
        }

        val count = rawTriplets.size
        val size = cbrt(count.toDouble()).roundToInt()
        require(size >= 2 && size * size * size == count) {
            "Invalid .3dl file: expected cubic grid of RGB values, found $count"
        }

        val divisor = when {
            maxVal <= 1.05f -> 1f
            maxVal <= 1024f -> 1023f
            maxVal <= 4096f -> 4095f
            maxVal <= 16384f -> 16383f
            else -> 65535f
        }

        // Convert .3dl (R outer, G middle, B inner) -> .cube (B outer, G middle, R inner)
        val out = FloatArray(count * 3)
        for (r in 0 until size) {
            for (g in 0 until size) {
                for (b in 0 until size) {
                    val srcIdx = (r * size + g) * size + b
                    val dstIdx = ((b * size + g) * size + r) * 3
                    val t = rawTriplets[srcIdx]
                    out[dstIdx] = (t[0] / divisor).coerceIn(0f, 1f)
                    out[dstIdx + 1] = (t[1] / divisor).coerceIn(0f, 1f)
                    out[dstIdx + 2] = (t[2] / divisor).coerceIn(0f, 1f)
                }
            }
        }
        return LutData(size, out)
    }

    private data class ParsedXmp(
        val title: String,
        val lutData: LutData,
        val gradeParams: ColorGradeParams
    )

    private fun parseLightroomXmp(xml: String, fallbackTitle: String): ParsedXmp {
        fun attrFloat(name: String): Float? {
            val regex = Regex("""crs:$name\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
            val m1 = regex.find(xml)?.groupValues?.getOrNull(1)?.toFloatOrNull()
            if (m1 != null) return m1
            val tagRegex = Regex("""<crs:$name>([^<]+)</crs:$name>""", RegexOption.IGNORE_CASE)
            return tagRegex.find(xml)?.groupValues?.getOrNull(1)?.trim()?.toFloatOrNull()
        }

        fun attrString(name: String): String? {
            val regex = Regex("""crs:$name\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
            return regex.find(xml)?.groupValues?.getOrNull(1)
        }

        val nameMatch = Regex("""<crs:Name>[\s\S]*?<rdf:li[^>]*>([^<]+)</rdf:li>""", RegexOption.IGNORE_CASE)
            .find(xml)?.groupValues?.getOrNull(1)?.trim()
        val title = nameMatch?.takeIf { it.isNotBlank() } ?: fallbackTitle

        val exposure = (attrFloat("Exposure2012") ?: attrFloat("Exposure") ?: 0f).coerceIn(-2f, 2f)
        val contrast = ((attrFloat("Contrast2012") ?: attrFloat("Contrast") ?: 0f) / 100f).coerceIn(-1f, 1f)
        val highlights = ((attrFloat("Highlights2012") ?: 0f) / 100f).coerceIn(-1f, 1f)
        val shadows = ((attrFloat("Shadows2012") ?: 0f) / 100f).coerceIn(-1f, 1f)
        val saturation = ((attrFloat("Saturation") ?: 0f) / 100f).coerceIn(-1f, 1f)
        val vibrance = ((attrFloat("Vibrance") ?: 0f) / 100f).coerceIn(-1f, 1f)
        val tempRaw = attrFloat("IncrementalTemperature") ?: attrFloat("Temperature")
        val temperature = when {
            tempRaw == null -> 0f
            tempRaw in -100f..100f -> (tempRaw / 100f).coerceIn(-1f, 1f)
            else -> ((tempRaw - 5500f) / 4500f).coerceIn(-1f, 1f)
        }
        val tintRaw = attrFloat("IncrementalTint") ?: attrFloat("Tint") ?: 0f
        val tint = (tintRaw / 100f).coerceIn(-1f, 1f)
        val blacks = ((attrFloat("Blacks2012") ?: 0f) / 100f).coerceIn(-1f, 1f)
        val fade = if (blacks > 0f) (blacks * 0.45f).coerceIn(0f, 1f) else 0f
        val vignetteAmount = ((attrFloat("PostCropVignetteAmount") ?: 0f) / -100f).coerceIn(0f, 1f)

        val convertToGray = attrString("ConvertToGrayscale")?.equals("True", ignoreCase = true) == true

        // Split Toning / Color Grading hues & saturations
        val shHue = attrFloat("SplitToningShadowHue") ?: attrFloat("ColorGradeShadowHue") ?: 0f
        val shSat = ((attrFloat("SplitToningShadowSaturation") ?: attrFloat("ColorGradeShadowSat") ?: 0f) / 100f).coerceIn(0f, 1f)
        val hiHue = attrFloat("SplitToningHighlightHue") ?: attrFloat("ColorGradeHighlightHue") ?: 0f
        val hiSat = ((attrFloat("SplitToningHighlightSaturation") ?: attrFloat("ColorGradeHighlightSat") ?: 0f) / 100f).coerceIn(0f, 1f)

        // Tone curve points if present
        val curvePoints = parseToneCurve(xml, "ToneCurvePV2012")

        // Bake Tone Curve + Split Toning + Grayscale into 33^3 3D LUT
        val size = LutData.GPU_LUT_SIZE
        val data = FloatArray(size * size * size * 3)
        val denom = (size - 1).toFloat()
        val shRgb = hueToRgb(shHue)
        val hiRgb = hueToRgb(hiHue)

        var ptr = 0
        for (bi in 0 until size) {
            val b0 = bi / denom
            for (gi in 0 until size) {
                val g0 = gi / denom
                for (ri in 0 until size) {
                    val r0 = ri / denom
                    var rr = evalCurve(curvePoints, r0)
                    var gg = evalCurve(curvePoints, g0)
                    var bb = evalCurve(curvePoints, b0)

                    if (convertToGray) {
                        val l = 0.299f * rr + 0.587f * gg + 0.114f * bb
                        rr = l; gg = l; bb = l
                    }

                    val lum = 0.2126f * rr + 0.7152f * gg + 0.0722f * bb
                    val shW = (1f - lum).pow(1.6f) * shSat * 0.28f
                    val hiW = lum.pow(1.5f) * hiSat * 0.28f

                    rr = (rr + (shRgb[0] - 0.5f) * shW + (hiRgb[0] - 0.5f) * hiW).coerceIn(0f, 1f)
                    gg = (gg + (shRgb[1] - 0.5f) * shW + (hiRgb[1] - 0.5f) * hiW).coerceIn(0f, 1f)
                    bb = (bb + (shRgb[2] - 0.5f) * shW + (hiRgb[2] - 0.5f) * hiW).coerceIn(0f, 1f)

                    data[ptr++] = rr
                    data[ptr++] = gg
                    data[ptr++] = bb
                }
            }
        }

        val gradeParams = ColorGradeParams(
            exposure = exposure,
            contrast = contrast,
            highlights = highlights,
            shadows = shadows,
            temperature = temperature,
            tint = tint,
            saturation = saturation,
            vibrance = vibrance,
            fade = fade,
            vignette = vignetteAmount,
            lutIntensity = 1.0f
        )

        return ParsedXmp(title, LutData(size, data), gradeParams)
    }

    private fun parseToneCurve(xml: String, tagName: String): List<Pair<Float, Float>> {
        val blockRegex = Regex("""<crs:$tagName>([\s\S]*?)</crs:$tagName>""", RegexOption.IGNORE_CASE)
        val block = blockRegex.find(xml)?.groupValues?.getOrNull(1) ?: return emptyList()
        val liRegex = Regex("""<rdf:li>(\d+)\s*,\s*(\d+)</rdf:li>""")
        val points = liRegex.findAll(block).mapNotNull { m ->
            val x = m.groupValues[1].toFloatOrNull()?.div(255f)
            val y = m.groupValues[2].toFloatOrNull()?.div(255f)
            if (x != null && y != null) x to y else null
        }.sortedBy { it.first }.toList()
        return points
    }

    private fun evalCurve(points: List<Pair<Float, Float>>, x: Float): Float {
        if (points.size < 2) return x
        if (x <= points.first().first) return points.first().second
        if (x >= points.last().first) return points.last().second
        for (i in 0 until points.size - 1) {
            val (x0, y0) = points[i]
            val (x1, y1) = points[i + 1]
            if (x in x0..x1) {
                val span = (x1 - x0).coerceAtLeast(1e-5f)
                val t = (x - x0) / span
                return (y0 + (y1 - y0) * t).coerceIn(0f, 1f)
            }
        }
        return x
    }

    private fun hueToRgb(hueDeg: Float): FloatArray {
        val h = ((hueDeg % 360f) + 360f) % 360f / 60f
        val x = 1f - kotlin.math.abs(h % 2f - 1f)
        return when (h.toInt()) {
            0 -> floatArrayOf(1f, x, 0f)
            1 -> floatArrayOf(x, 1f, 0f)
            2 -> floatArrayOf(0f, 1f, x)
            3 -> floatArrayOf(0f, x, 1f)
            4 -> floatArrayOf(x, 0f, 1f)
            else -> floatArrayOf(1f, 0f, x)
        }
    }

    private fun normalizeDomain(value: Float, min: Float, max: Float): Float {
        val span = (max - min).takeIf { kotlin.math.abs(it) > 1e-5f } ?: 1f
        return ((value - min) / span).coerceIn(0f, 1f)
    }

    private fun resolveFileName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull() ?: uri.lastPathSegment
    }
}
