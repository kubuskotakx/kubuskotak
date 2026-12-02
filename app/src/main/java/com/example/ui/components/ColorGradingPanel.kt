package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ColorGradeParams
import com.example.model.GradeParameterKey
import com.example.ui.theme.AlphaOrange
import com.example.ui.theme.CameraBorder
import com.example.ui.theme.CameraChassis
import com.example.ui.theme.CameraSurface
import com.example.ui.theme.CameraSurfaceElevated
import com.example.ui.theme.HudSilver
import com.example.ui.theme.HudWhite
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Direct color editing deck for real-time Exposure, Contrast, Highlights, Shadows,
 * White Balance (Temp/Tint), Vibrance, Saturation, Fade, Vignette, and LUT Mix.
 */
@Composable
fun ColorGradingPanel(
    grade: ColorGradeParams,
    isOriginalBypass: Boolean,
    onUpdateGrade: (ColorGradeParams) -> Unit,
    onToggleOriginal: (Boolean) -> Unit,
    onResetAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeParam by remember { mutableStateOf(GradeParameterKey.EXPOSURE) }

    val currentValue = remember(grade, activeParam) {
        grade.valueOf(activeParam)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(CameraChassis.copy(alpha = 0.94f))
            .border(
                width = 1.dp,
                color = CameraBorder,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
            )
            .padding(top = 10.dp, bottom = 8.dp)
    ) {
        // Header: ORI vs GRADE quick switch + Active Parameter readout + Reset
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // ORI / EDIT Toggle Pill
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(CameraSurface)
                    .border(1.dp, CameraBorder, RoundedCornerShape(10.dp))
                    .padding(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ToneToggleChip(
                    label = "ORI",
                    selected = isOriginalBypass,
                    onClick = { onToggleOriginal(true) },
                    modifier = Modifier.testTag("panel_ori_button")
                )
                ToneToggleChip(
                    label = "GRADE",
                    selected = !isOriginalBypass,
                    onClick = { onToggleOriginal(false) },
                    modifier = Modifier.testTag("panel_grade_button")
                )
            }

            // Live Value Readout
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = activeParam.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = HudSilver
                )
                Text(
                    text = formatParamValue(activeParam, currentValue),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    ),
                    color = if (isOriginalBypass) HudSilver else AlphaOrange
                )
            }

            // Reset button
            IconButton(
                onClick = onResetAll,
                modifier = Modifier.testTag("reset_color_grade_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Reset color adjustments",
                    tint = if (grade.isNeutral() && grade.lutIntensity == 1f) HudSilver.copy(alpha = 0.4f) else HudWhite
                )
            }
        }

        // Precision Slider
        Slider(
            value = currentValue,
            onValueChange = { newVal ->
                if (isOriginalBypass) onToggleOriginal(false)
                onUpdateGrade(grade.withUpdated(activeParam, newVal))
            },
            valueRange = activeParam.min..activeParam.max,
            colors = SliderDefaults.colors(
                thumbColor = AlphaOrange,
                activeTrackColor = AlphaOrange,
                inactiveTrackColor = CameraBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("grade_slider_${activeParam.name.lowercase()}")
        )

        Spacer(Modifier.height(4.dp))

        // Parameter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(GradeParameterKey.entries) { param ->
                val valForParam = grade.valueOf(param)
                val isModified = when (param) {
                    GradeParameterKey.LUT_INTENSITY -> abs(valForParam - 1f) > 0.02f
                    else -> abs(valForParam) > 0.02f
                }
                val isSelected = param == activeParam

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            when {
                                isSelected -> AlphaOrange.copy(alpha = 0.18f)
                                isModified -> CameraSurfaceElevated
                                else -> CameraSurface
                            }
                        )
                        .border(
                            width = 1.dp,
                            color = when {
                                isSelected -> AlphaOrange
                                isModified -> AlphaOrange.copy(alpha = 0.45f)
                                else -> CameraBorder
                            },
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { activeParam = param }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("grade_chip_${param.name.lowercase()}")
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = param.label,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isSelected) AlphaOrange else HudWhite
                        )
                        if (isModified) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = formatParamValue(param, valForParam),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = AlphaOrange
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToneToggleChip(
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
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            ),
            color = if (selected) Color.Black else HudSilver
        )
    }
}

private fun ColorGradeParams.valueOf(key: GradeParameterKey): Float = when (key) {
    GradeParameterKey.LUT_INTENSITY -> lutIntensity
    GradeParameterKey.EXPOSURE -> exposure
    GradeParameterKey.CONTRAST -> contrast
    GradeParameterKey.HIGHLIGHTS -> highlights
    GradeParameterKey.SHADOWS -> shadows
    GradeParameterKey.TEMPERATURE -> temperature
    GradeParameterKey.TINT -> tint
    GradeParameterKey.VIBRANCE -> vibrance
    GradeParameterKey.SATURATION -> saturation
    GradeParameterKey.FADE -> fade
    GradeParameterKey.VIGNETTE -> vignette
}

private fun ColorGradeParams.withUpdated(key: GradeParameterKey, v: Float): ColorGradeParams = when (key) {
    GradeParameterKey.LUT_INTENSITY -> copy(lutIntensity = v)
    GradeParameterKey.EXPOSURE -> copy(exposure = v)
    GradeParameterKey.CONTRAST -> copy(contrast = v)
    GradeParameterKey.HIGHLIGHTS -> copy(highlights = v)
    GradeParameterKey.SHADOWS -> copy(shadows = v)
    GradeParameterKey.TEMPERATURE -> copy(temperature = v)
    GradeParameterKey.TINT -> copy(tint = v)
    GradeParameterKey.VIBRANCE -> copy(vibrance = v)
    GradeParameterKey.SATURATION -> copy(saturation = v)
    GradeParameterKey.FADE -> copy(fade = v)
    GradeParameterKey.VIGNETTE -> copy(vignette = v)
}

private fun formatParamValue(key: GradeParameterKey, value: Float): String = when (key) {
    GradeParameterKey.LUT_INTENSITY -> "${(value * 100).roundToInt()}%"
    GradeParameterKey.EXPOSURE -> {
        val sign = if (value >= 0f) "+" else ""
        "$sign${String.format(java.util.Locale.US, "%.2f", value)} EV"
    }
    else -> {
        val scaled = (value * 100).roundToInt()
        val sign = if (scaled > 0) "+" else ""
        "$sign$scaled"
    }
}
