package com.example.presentation.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.RoyalViolet
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Refined, thin animated perimeter lighting overlay.
 * Pure hairline gradient frame with restrained soft outer halo and smooth corner-to-corner shimmer,
 * avoiding oversized neon glow or heavy GPU passes.
 */
@Composable
fun NeonEdgeBorder(
  reducedMotion: Boolean,
  intensityMultiplier: Float = 1f,
  modifier: Modifier = Modifier,
) {
  val lightRotation: Float
  val breatheAlpha: Float

  if (reducedMotion) {
    lightRotation = 0f
    breatheAlpha = 0.65f * intensityMultiplier
  } else {
    val transition = rememberInfiniteTransition(label = "neon_edge_border")
    val animRotation by
      transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec =
          infiniteRepeatable(
            animation = tween(durationMillis = 14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
          ),
        label = "edge_rotation",
      )
    val animBreathe by
      transition.animateFloat(
        initialValue = 0.50f,
        targetValue = 0.80f,
        animationSpec =
          infiniteRepeatable(
            animation = tween(durationMillis = 3800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
          ),
        label = "edge_breathe",
      )
    lightRotation = animRotation
    breatheAlpha = (animBreathe * intensityMultiplier).coerceIn(0.2f, 0.9f)
  }

  Canvas(
    modifier = modifier.fillMaxSize().testTag("animated_edge_ring"),
  ) {
    val inset = 1.5.dp.toPx()
    val cornerRadiusPx = 26.dp.toPx()
    val rectTopLeft = Offset(inset, inset)
    val rectSize = Size(size.width - inset * 2f, size.height - inset * 2f)
    val corner = CornerRadius(cornerRadiusPx, cornerRadiusPx)

    // Subtle soft diffusion halo
    drawRoundRect(
      brush =
        Brush.horizontalGradient(
          0.0f to NeonCyan.copy(alpha = 0.12f * breatheAlpha),
          0.28f to ElectricBlue.copy(alpha = 0.10f * breatheAlpha),
          0.72f to RoyalViolet.copy(alpha = 0.11f * breatheAlpha),
          1.0f to NeonMagenta.copy(alpha = 0.12f * breatheAlpha),
        ),
      topLeft = rectTopLeft,
      size = rectSize,
      cornerRadius = corner,
      style = Stroke(width = 3.0.dp.toPx()),
    )

    // Thin, crisp flagship hairline border
    drawRoundRect(
      brush =
        Brush.horizontalGradient(
          0.0f to NeonCyan.copy(alpha = 0.56f * breatheAlpha),
          0.26f to ElectricBlue.copy(alpha = 0.48f * breatheAlpha),
          0.52f to RoyalViolet.copy(alpha = 0.44f * breatheAlpha),
          0.78f to NeonPurple.copy(alpha = 0.50f * breatheAlpha),
          1.0f to NeonMagenta.copy(alpha = 0.54f * breatheAlpha),
          startX = 0f,
          endX = size.width,
        ),
      topLeft = rectTopLeft,
      size = rectSize,
      cornerRadius = corner,
      style = Stroke(width = 1.05.dp.toPx()),
    )

    // Controlled traveling specular highlight
    if (!reducedMotion) {
      val rad = lightRotation * (PI / 180.0)
      val sx = size.width * 0.5f + (size.width * 0.50f * cos(rad)).toFloat()
      val sy = size.height * 0.5f + (size.height * 0.50f * sin(rad)).toFloat()
      drawRoundRect(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                Color.White.copy(alpha = 0.34f * intensityMultiplier.coerceAtMost(1f)),
                NeonCyan.copy(alpha = 0.24f),
                NeonMagenta.copy(alpha = 0.14f),
                Color.Transparent,
              ),
            center = Offset(sx, sy),
            radius = size.minDimension * 0.36f,
          ),
        topLeft = rectTopLeft,
        size = rectSize,
        cornerRadius = corner,
        style = Stroke(width = 1.35.dp.toPx()),
      )
    }
  }
}
