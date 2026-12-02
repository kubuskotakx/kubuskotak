package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

private val AlphaDarkColorScheme = darkColorScheme(
    primary = AlphaOrange,
    onPrimary = ObsidianBlack,
    primaryContainer = CameraSurfaceElevated,
    onPrimaryContainer = AlphaOrangeLight,
    secondary = OpticalCyan,
    onSecondary = ObsidianBlack,
    secondaryContainer = CameraSurface,
    onSecondaryContainer = HudWhite,
    tertiary = AlphaAmber,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = HudWhite,
    surface = CameraChassis,
    onSurface = HudWhite,
    surfaceVariant = CameraSurface,
    onSurfaceVariant = HudSilver,
    outline = CameraBorder,
    error = AlertRed,
    onError = HudWhite
)

private val AlphaShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AlphaLensTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AlphaDarkColorScheme,
        typography = AlphaTypography,
        shapes = AlphaShapes,
        content = content
    )
}
