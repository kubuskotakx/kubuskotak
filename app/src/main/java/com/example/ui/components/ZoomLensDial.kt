package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LensStop
import com.example.ui.theme.AlphaOrange
import com.example.ui.theme.CameraBorder
import com.example.ui.theme.CameraSurface
import com.example.ui.theme.HudSilver
import com.example.ui.theme.HudWhite
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Native hardware optical lens zoom selector (0.5x/0.6x Ultra-Wide, 1x Wide, 2x/3x/5x Telephoto)
 * plus expandable precision focal-length dial.
 */
@Composable
fun ZoomLensDial(
    lensStops: List<LensStop>,
    currentZoomRatio: Float,
    minZoomRatio: Float,
    maxZoomRatio: Float,
    onSelectZoomRatio: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var showFineDial by remember { mutableStateOf(false) }

    // Determine closest active stop for pill highlight
    val closestStop = remember(lensStops, currentZoomRatio) {
        lensStops.minByOrNull { abs(it.zoomRatio - currentZoomRatio) }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(
            visible = showFineDial && maxZoomRatio > minZoomRatio + 0.05f,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .border(1.dp, CameraBorder, RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val eqMm = (24f * currentZoomRatio).roundToInt().coerceAtLeast(10)
                Text(
                    text = "${eqMm}mm",
                    style = MaterialTheme.typography.labelMedium,
                    color = AlphaOrange
                )
                Slider(
                    value = currentZoomRatio.coerceIn(minZoomRatio, maxZoomRatio),
                    onValueChange = onSelectZoomRatio,
                    valueRange = minZoomRatio..maxZoomRatio.coerceAtLeast(minZoomRatio + 0.1f),
                    colors = SliderDefaults.colors(
                        thumbColor = AlphaOrange,
                        activeTrackColor = AlphaOrange,
                        inactiveTrackColor = HudSilver.copy(alpha = 0.3f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .testTag("optical_zoom_slider")
                )
                Text(
                    text = "${String.format(java.util.Locale.US, "%.1f", currentZoomRatio)}x",
                    style = MaterialTheme.typography.labelMedium,
                    color = HudWhite
                )
            }
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(Color.Black.copy(alpha = 0.58f))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                .pointerInput(minZoomRatio, maxZoomRatio, currentZoomRatio) {
                    detectHorizontalDragGestures { _, dragAmount ->
                        showFineDial = true
                        val span = (maxZoomRatio - minZoomRatio).coerceAtLeast(0.5f)
                        val delta = (dragAmount / 240f) * span
                        onSelectZoomRatio((currentZoomRatio + delta).coerceIn(minZoomRatio, maxZoomRatio))
                    }
                }
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            lensStops.forEach { stop ->
                val isActive = closestStop?.label == stop.label && abs(stop.zoomRatio - currentZoomRatio) < 0.35f
                val displayText = if (isActive && abs(stop.zoomRatio - currentZoomRatio) > 0.08f) {
                    "${String.format(java.util.Locale.US, "%.1f", currentZoomRatio)}x"
                } else {
                    stop.label
                }

                Box(
                    modifier = Modifier
                        .size(width = 44.dp, height = 32.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActive) AlphaOrange else CameraSurface.copy(alpha = 0.45f)
                        )
                        .clickable {
                            if (isActive) {
                                showFineDial = !showFineDial
                            } else {
                                onSelectZoomRatio(stop.zoomRatio)
                            }
                        }
                        .testTag("lens_stop_${stop.label}")
                        .semantics { contentDescription = "Optical lens ${stop.focalMm} (${stop.label})" },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = displayText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 11.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isActive) Color.Black else HudWhite
                    )
                }
            }
        }
    }
}
