package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val CyberDarkColorScheme = darkColorScheme(
    primary = CyberCyan,
    onPrimary = CyberObsidian,
    primaryContainer = Color(0xFF003B4A),
    onPrimaryContainer = CyberCyan,
    secondary = CyberEmerald,
    onSecondary = CyberObsidian,
    secondaryContainer = Color(0xFF003D22),
    onSecondaryContainer = CyberEmerald,
    tertiary = CyberViolet,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF281B59),
    onTertiaryContainer = Color(0xFFD9CCFF),
    background = CyberObsidian,
    onBackground = CyberTextPrimary,
    surface = CyberNavySurface,
    onSurface = CyberTextPrimary,
    surfaceVariant = CyberNavyElevated,
    onSurfaceVariant = CyberTextSecondary,
    surfaceContainerLowest = CyberObsidian,
    surfaceContainerLow = CyberNavySurface,
    surfaceContainer = CyberNavyElevated,
    surfaceContainerHigh = CyberNavyContainer,
    surfaceContainerHighest = Color(0xFF22355C),
    outline = CyberOutline,
    outlineVariant = CyberOutlineSubtle,
    error = CyberCrimson,
    onError = Color.White,
    errorContainer = Color(0xFF4C1120),
    onErrorContainer = Color(0xFFFFB3C0)
)

val CyberForgeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CyberForgeTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CyberDarkColorScheme,
        typography = CyberForgeTypography,
        shapes = CyberForgeShapes,
        content = content
    )
}
