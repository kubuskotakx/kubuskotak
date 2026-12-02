package com.example.model

import androidx.compose.runtime.Immutable

@Immutable
data class ColorGradeParams(
    val exposure: Float = 0f,       // -2.0f .. +2.0f EV
    val contrast: Float = 0f,       // -1.0f .. +1.0f
    val highlights: Float = 0f,     // -1.0f .. +1.0f
    val shadows: Float = 0f,        // -1.0f .. +1.0f
    val temperature: Float = 0f,    // -1.0f (Cool) .. +1.0f (Warm)
    val tint: Float = 0f,           // -1.0f (Green) .. +1.0f (Magenta)
    val saturation: Float = 0f,     // -1.0f .. +1.0f
    val vibrance: Float = 0f,       // -1.0f .. +1.0f
    val fade: Float = 0f,           // 0.0f .. 1.0f
    val vignette: Float = 0f,       // 0.0f .. 1.0f
    val lutIntensity: Float = 1.0f  // 0.0f .. 1.0f
) {
    fun isNeutral(): Boolean {
        return exposure == 0f &&
            contrast == 0f &&
            highlights == 0f &&
            shadows == 0f &&
            temperature == 0f &&
            tint == 0f &&
            saturation == 0f &&
            vibrance == 0f &&
            fade == 0f &&
            vignette == 0f
    }

    companion object {
        val DEFAULT = ColorGradeParams()
    }
}

enum class LutSourceType(val badgeLabel: String) {
    ORIGINAL("ORI"),
    SONY_CREATIVE_LOOK("α-CL"),
    BUILTIN_FILM("FILM"),
    IMPORTED_CUBE("CUBE"),
    IMPORTED_3DL("3DL"),
    IMPORTED_XMP("XMP")
}

@Immutable
data class LutProfile(
    val id: String,
    val name: String,
    val code: String,
    val sourceType: LutSourceType,
    val description: String,
    val accentHex: Long,
    val filePath: String? = null,
    val defaultGrade: ColorGradeParams = ColorGradeParams.DEFAULT,
    val isOriginalBypass: Boolean = false
)

enum class AspectRatioMode(
    val label: String,
    val ratio: Float? // null means full sensor / original photo
) {
    FULL("FULL", null),
    RATIO_4_5("4:5", 4f / 5f),
    RATIO_3_4("3:4", 3f / 4f),
    RATIO_1_1("1:1", 1f),
    RATIO_9_16("9:16", 9f / 16f)
}

enum class GridOverlayMode(val label: String) {
    NONE("OFF"),
    RULE_OF_THIRDS("3×3"),
    GOLDEN_RATIO("PHI"),
    CROSSHAIR("CTR")
}

enum class FlashSetting(val label: String) {
    OFF("OFF"),
    AUTO("AUTO"),
    ON("ON")
}

enum class TimerSetting(val seconds: Int, val label: String) {
    OFF(0, "OFF"),
    THREE_SEC(3, "3S"),
    TEN_SEC(10, "10S")
}

enum class SocialExportPreset(
    val label: String,
    val platformHint: String,
    val targetWidth: Int?,
    val targetHeight: Int?
) {
    ORIGINAL_MAX("Original Full Res", "Native sensor / source max resolution", null, null),
    IG_FEED_4_5("IG Feed 4:5 Hi-Res", "2160 × 2700 px • Crisp IG Portrait", 2160, 2700),
    IG_SQUARE_1_1("IG Square 1:1", "2160 × 2160 px • Classic Feed", 2160, 2160),
    IG_STORY_9_16("IG Story / Reels 9:16", "2160 × 3840 px • 4K Vertical", 2160, 3840),
    ULTRA_HD_16_9("Cinema 16:9 UHD", "3840 × 2160 px • Landscape", 3840, 2160)
}

enum class ExportFormat(val label: String, val mimeType: String, val extension: String, val quality: Int) {
    JPEG_ULTRA("JPEG 100% Ultra", "image/jpeg", "jpg", 100),
    JPEG_SOCIAL("JPEG 95% Social", "image/jpeg", "jpg", 95),
    PNG_LOSSLESS("PNG Lossless", "image/png", "png", 100)
}

@Immutable
data class LensStop(
    val label: String,
    val focalMm: String,
    val zoomRatio: Float,
    val isUltraWide: Boolean = false,
    val isTelephoto: Boolean = false
)

enum class AppMode {
    CAMERA,
    STUDIO
}

enum class GradeParameterKey(
    val label: String,
    val min: Float,
    val max: Float,
    val unit: String = ""
) {
    LUT_INTENSITY("LUT Mix", 0f, 1f, "%"),
    EXPOSURE("Exposure", -2f, 2f, "EV"),
    CONTRAST("Contrast", -1f, 1f),
    HIGHLIGHTS("Highlights", -1f, 1f),
    SHADOWS("Shadows", -1f, 1f),
    TEMPERATURE("Temp", -1f, 1f),
    TINT("Tint", -1f, 1f),
    VIBRANCE("Vibrance", -1f, 1f),
    SATURATION("Saturation", -1f, 1f),
    FADE("Film Fade", 0f, 1f),
    VIGNETTE("Vignette", 0f, 1f)
}
