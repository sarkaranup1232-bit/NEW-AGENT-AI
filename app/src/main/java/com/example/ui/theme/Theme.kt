package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MousomiDarkColorScheme =
  darkColorScheme(
    primary = NeonCyan,
    onPrimary = AmoledBackground,
    primaryContainer = SurfaceElevated,
    onPrimaryContainer = TextPrimary,
    secondary = RoyalViolet,
    onSecondary = TextPrimary,
    secondaryContainer = SurfaceDark,
    onSecondaryContainer = TextSecondary,
    tertiary = NeonMagenta,
    onTertiary = TextPrimary,
    background = AmoledBackground,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
    outlineVariant = DividerSubtle,
  )

val MousomiShapes =
  Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
  )

@Composable
fun MousomiAiTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = MousomiDarkColorScheme,
    typography = MousomiTypography,
    shapes = MousomiShapes,
    content = content,
  )
}
