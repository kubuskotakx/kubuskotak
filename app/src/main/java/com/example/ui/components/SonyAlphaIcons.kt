package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.GridOverlayMode
import com.example.ui.theme.AlphaAmber
import com.example.ui.theme.AlphaOrange
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.HudWhite
import com.example.ui.theme.ObsidianBlack

/**
 * Custom Sony Alpha inspired 'α' optical emblem drawn cleanly with Canvas paths.
 */
@Composable
fun SonyAlphaMark(
    modifier: Modifier = Modifier,
    color: Color = AlphaOrange,
    size: Dp = 20.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Alpha camera mark" }
    ) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(
            width = w * 0.13f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        // Stylized lowercase Alpha 'α' loop
        val path = Path().apply {
            moveTo(w * 0.84f, h * 0.24f)
            cubicTo(
                w * 0.68f, h * 0.62f,
                w * 0.52f, h * 0.80f,
                w * 0.34f, h * 0.80f
            )
            cubicTo(
                w * 0.16f, h * 0.80f,
                w * 0.10f, h * 0.64f,
                w * 0.14f, h * 0.46f
            )
            cubicTo(
                w * 0.18f, h * 0.26f,
                w * 0.34f, h * 0.18f,
                w * 0.50f, h * 0.28f
            )
            cubicTo(
                w * 0.64f, h * 0.38f,
                w * 0.70f, h * 0.72f,
                w * 0.88f, h * 0.78f
            )
        }
        drawPath(path = path, color = color, style = stroke)
    }
}

/**
 * Sony-style Creative Look HUD pill (e.g. "α-CL FL" or "ORI").
 */
@Composable
fun SonyCreativeLookBadge(
    code: String,
    isOriginal: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.62f))
            .border(
                width = 1.dp,
                color = if (isOriginal) HudWhite.copy(alpha = 0.45f) else AlphaOrange,
                shape = RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = if (isOriginal) "Original sensor tone active" else "Creative Look $code active"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (isOriginal) HudWhite else AlphaOrange)
        )
        Text(
            text = if (isOriginal) "ORI" else "CL:$code",
            style = MaterialTheme.typography.labelMedium,
            color = HudWhite,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * Custom Sony-style 3D LUT Cube icon.
 */
@Composable
fun SonyLutCubeIcon(
    modifier: Modifier = Modifier,
    tint: Color = HudWhite,
    size: Dp = 20.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "3D LUT Profile" }
    ) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val hex = Path().apply {
            moveTo(w * 0.50f, h * 0.09f)
            lineTo(w * 0.86f, h * 0.29f)
            lineTo(w * 0.86f, h * 0.71f)
            lineTo(w * 0.50f, h * 0.91f)
            lineTo(w * 0.14f, h * 0.71f)
            lineTo(w * 0.14f, h * 0.29f)
            close()
        }
        drawPath(hex, color = tint, style = stroke)
        drawLine(tint, Offset(w * 0.50f, h * 0.50f), Offset(w * 0.50f, h * 0.91f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.50f, h * 0.50f), Offset(w * 0.14f, h * 0.29f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.50f, h * 0.50f), Offset(w * 0.86f, h * 0.29f), strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
}

/**
 * Viewfinder framing brackets, optional Rule-of-Thirds / Golden Ratio grid,
 * and animated Sony AF-C green/orange focus reticle on tap.
 */
@Composable
fun SonyViewfinderOverlay(
    gridMode: GridOverlayMode,
    focusNormalized: Offset?,
    focusEventKey: Int,
    modifier: Modifier = Modifier
) {
    val reticleScale = remember { Animatable(1.35f) }
    val reticleAlpha = remember { Animatable(0f) }

    LaunchedEffect(focusEventKey) {
        if (focusNormalized != null) {
            reticleAlpha.snapTo(1f)
            reticleScale.snapTo(1.35f)
            reticleScale.animateTo(1.0f, spring(stiffness = Spring.StiffnessMedium))
            kotlinx.coroutines.delay(1400)
            reticleAlpha.animateTo(0f)
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Composition Grid Lines
        val gridColor = Color.White.copy(alpha = 0.22f)
        val strokePx = 1.dp.toPx()
        when (gridMode) {
            GridOverlayMode.NONE -> Unit
            GridOverlayMode.RULE_OF_THIRDS -> {
                drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), strokePx)
                drawLine(gridColor, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), strokePx)
                drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), strokePx)
                drawLine(gridColor, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), strokePx)
            }
            GridOverlayMode.GOLDEN_RATIO -> {
                val g1 = 0.382f
                val g2 = 0.618f
                drawLine(gridColor, Offset(w * g1, 0f), Offset(w * g1, h), strokePx)
                drawLine(gridColor, Offset(w * g2, 0f), Offset(w * g2, h), strokePx)
                drawLine(gridColor, Offset(0f, h * g1), Offset(w, h * g1), strokePx)
                drawLine(gridColor, Offset(0f, h * g2), Offset(w, h * g2), strokePx)
            }
            GridOverlayMode.CROSSHAIR -> {
                val cx = w / 2f
                val cy = h / 2f
                val arm = 18.dp.toPx()
                drawLine(HudWhite.copy(alpha = 0.5f), Offset(cx - arm, cy), Offset(cx + arm, cy), strokePx * 1.4f)
                drawLine(HudWhite.copy(alpha = 0.5f), Offset(cx, cy - arm), Offset(cx, cy + arm), strokePx * 1.4f)
                drawCircle(HudWhite.copy(alpha = 0.3f), radius = 28.dp.toPx(), center = Offset(cx, cy), style = Stroke(strokePx))
            }
        }

        // Sony Mirrorless Corner Viewfinder Brackets
        val inset = 14.dp.toPx()
        val bracketLen = 16.dp.toPx()
        val bracketColor = HudWhite.copy(alpha = 0.55f)
        val bStroke = 1.5.dp.toPx()

        // Top-Left
        drawLine(bracketColor, Offset(inset, inset), Offset(inset + bracketLen, inset), bStroke)
        drawLine(bracketColor, Offset(inset, inset), Offset(inset, inset + bracketLen), bStroke)
        // Top-Right
        drawLine(bracketColor, Offset(w - inset - bracketLen, inset), Offset(w - inset, inset), bStroke)
        drawLine(bracketColor, Offset(w - inset, inset), Offset(w - inset, inset + bracketLen), bStroke)
        // Bottom-Left
        drawLine(bracketColor, Offset(inset, h - inset), Offset(inset + bracketLen, h - inset), bStroke)
        drawLine(bracketColor, Offset(inset, h - inset - bracketLen), Offset(inset, h - inset), bStroke)
        // Bottom-Right
        drawLine(bracketColor, Offset(w - inset - bracketLen, h - inset), Offset(w - inset, h - inset), bStroke)
        drawLine(bracketColor, Offset(w - inset, h - inset - bracketLen), Offset(w - inset, h - inset), bStroke)

        // Tap-to-Focus AF-C Reticle
        if (focusNormalized != null && reticleAlpha.value > 0.01f) {
            val fx = focusNormalized.x * w
            val fy = focusNormalized.y * h
            val boxHalf = 28.dp.toPx() * reticleScale.value
            val cColor = FocusGreen.copy(alpha = reticleAlpha.value)
            val tick = 9.dp.toPx()
            val rStroke = 2.dp.toPx()

            drawRoundRect(
                color = cColor.copy(alpha = reticleAlpha.value * 0.25f),
                topLeft = Offset(fx - boxHalf, fy - boxHalf),
                size = Size(boxHalf * 2, boxHalf * 2),
                cornerRadius = CornerRadius(4.dp.toPx()),
                style = Stroke(1.dp.toPx())
            )
            // Corner ticks
            drawLine(cColor, Offset(fx - boxHalf, fy - boxHalf), Offset(fx - boxHalf + tick, fy - boxHalf), rStroke)
            drawLine(cColor, Offset(fx - boxHalf, fy - boxHalf), Offset(fx - boxHalf, fy - boxHalf + tick), rStroke)
            drawLine(cColor, Offset(fx + boxHalf - tick, fy - boxHalf), Offset(fx + boxHalf, fy - boxHalf), rStroke)
            drawLine(cColor, Offset(fx + boxHalf, fy - boxHalf), Offset(fx + boxHalf, fy - boxHalf + tick), rStroke)
            drawLine(cColor, Offset(fx - boxHalf, fy + boxHalf), Offset(fx - boxHalf + tick, fy + boxHalf), rStroke)
            drawLine(cColor, Offset(fx - boxHalf, fy + boxHalf - tick), Offset(fx - boxHalf, fy + boxHalf), rStroke)
            drawLine(cColor, Offset(fx + boxHalf - tick, fy + boxHalf), Offset(fx + boxHalf, fy + boxHalf), rStroke)
            drawLine(cColor, Offset(fx + boxHalf, fy + boxHalf - tick), Offset(fx + boxHalf, fy + boxHalf), rStroke)
            // Center AF dot
            drawCircle(AlphaAmber.copy(alpha = reticleAlpha.value), radius = 2.5.dp.toPx(), center = Offset(fx, fy))
        }
    }
}

/**
 * Tactile Sony-inspired physical shutter button with outer milled ring & alpha orange indicator.
 */
@Composable
fun SonyShutterButton(
    isOriginalTone: Boolean,
    isCapturing: Boolean,
    countdownRemaining: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed || isCapturing) 0.90f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "shutterScale"
    )

    Box(
        modifier = modifier
            .size(78.dp)
            .minimumInteractiveComponentSize()
            .scale(scale)
            .clip(CircleShape)
            .border(
                width = 3.dp,
                color = if (isOriginalTone) HudWhite else AlphaOrange,
                shape = CircleShape
            )
            .padding(6.dp)
            .clip(CircleShape)
            .background(if (isCapturing) AlphaOrange.copy(alpha = 0.85f) else HudWhite)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = !isCapturing,
                onClick = onClick
            )
            .testTag("shutter_button")
            .semantics { contentDescription = "Capture high resolution photo" },
        contentAlignment = Alignment.Center
    ) {
        if (countdownRemaining != null && countdownRemaining > 0) {
            Text(
                text = "$countdownRemaining",
                color = ObsidianBlack,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
        } else {
            // Subtle inner shutter core ring
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .border(
                        width = 1.5.dp,
                        color = ObsidianBlack.copy(alpha = 0.16f),
                        shape = CircleShape
                    )
            )
        }
    }
}
