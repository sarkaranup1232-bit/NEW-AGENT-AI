package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun HeroSection(
  reducedMotion: Boolean,
  compactMode: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val breatheScale: Float
  val orbitPhase: Float
  val floatY: Float
  val glowAlpha: Float
  val underlineShift: Float

  if (reducedMotion) {
    breatheScale = 1f
    orbitPhase = 0f
    floatY = 0f
    glowAlpha = 0.72f
    underlineShift = 0.5f
  } else {
    val infiniteTransition = rememberInfiniteTransition(label = "hero_animations")

    val animBreathe by
      infiniteTransition.animateFloat(
        initialValue = 0.975f,
        targetValue = 1.03f,
        animationSpec =
          infiniteRepeatable(
            animation = tween(durationMillis = 3000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
          ),
        label = "sparkle_breathe",
      )

    val animOrbit by
      infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec =
          infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
          ),
        label = "orbit_shimmer",
      )

    val animFloat by
      infiniteTransition.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec =
          infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
          ),
        label = "logo_float_y",
      )

    val animGlow by
      infiniteTransition.animateFloat(
        initialValue = 0.62f,
        targetValue = 0.90f,
        animationSpec =
          infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
          ),
        label = "halo_glow",
      )

    val animUnderline by
      infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec =
          infiniteRepeatable(
            animation = tween(durationMillis = 3400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
          ),
        label = "underline_sweep",
      )

    breatheScale = animBreathe
    orbitPhase = animOrbit
    floatY = animFloat
    glowAlpha = animGlow
    underlineShift = animUnderline
  }

  val logoSize = if (compactMode) 78.dp else 94.dp

  Box(
    modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
    ) {
      val logoDesc = stringResource(R.string.cd_mousomi_logo)
      MousomiSparkleLogo(
        breatheScale = breatheScale,
        orbitPhase = orbitPhase,
        glowAlpha = glowAlpha,
        modifier =
          Modifier.size(logoSize)
            .offset { IntOffset(0, (floatY * density).roundToInt()) }
            .semantics { contentDescription = logoDesc }
            .testTag("hero_sparkle_logo"),
      )

      Spacer(modifier = Modifier.height(if (compactMode) 8.dp else 12.dp))

      Text(
        text = stringResource(R.string.greeting_title),
        style =
          MaterialTheme.typography.displaySmall.copy(
            fontSize = if (compactMode) 26.sp else 29.sp,
            lineHeight = if (compactMode) 32.sp else 35.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
          ),
        color = TextPrimary,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag("hero_greeting"),
      )

      Spacer(modifier = Modifier.height(5.dp))

      Text(
        text = stringResource(R.string.greeting_subtitle),
        style =
          MaterialTheme.typography.bodyLarge.copy(
            fontSize = if (compactMode) 14.sp else 15.5.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.Normal,
          ),
        color = TextSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag("hero_subtitle"),
      )

      Spacer(modifier = Modifier.height(if (compactMode) 10.dp else 13.dp))

      // Subtle animated cyan-to-magenta underline
      Canvas(
        modifier = Modifier.width(108.dp).height(3.dp).testTag("hero_underline"),
      ) {
        val w = size.width
        val h = size.height
        val highlightCenter = w * (0.15f + 0.70f * underlineShift)
        drawRoundRect(
          brush =
            Brush.horizontalGradient(
              colors =
                listOf(
                  Color.Transparent,
                  NeonCyan.copy(alpha = 0.78f * glowAlpha),
                  ElectricBlue.copy(alpha = 0.85f),
                  RoyalViolet.copy(alpha = 0.85f),
                  NeonMagenta.copy(alpha = 0.78f * glowAlpha),
                  Color.Transparent,
                ),
            ),
          topLeft = Offset.Zero,
          size = Size(w, h),
          cornerRadius = CornerRadius(h / 2f, h / 2f),
        )
        drawRoundRect(
          brush =
            Brush.radialGradient(
              colors = listOf(Color.White.copy(alpha = 0.55f), Color.Transparent),
              center = Offset(highlightCenter, h / 2f),
              radius = w * 0.24f,
            ),
          topLeft = Offset.Zero,
          size = Size(w, h),
          cornerRadius = CornerRadius(h / 2f, h / 2f),
        )
      }
    }
  }
}

@Composable
fun MousomiSparkleLogo(
  breatheScale: Float,
  orbitPhase: Float,
  glowAlpha: Float = 0.85f,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier.fillMaxSize()) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val minDim = size.minDimension

    // Restrained soft ambient glow behind the sparkle emblem
    drawCircle(
      brush =
        Brush.radialGradient(
          colors =
            listOf(
              ElectricBlue.copy(alpha = 0.22f * glowAlpha),
              RoyalViolet.copy(alpha = 0.12f * glowAlpha),
              Color.Transparent,
            ),
          center = Offset(cx, cy),
          radius = minDim * 0.52f,
        ),
      center = Offset(cx, cy),
      radius = minDim * 0.52f,
    )

    val phaseRad = orbitPhase * (PI / 180.0)
    val tiltOscillation = (sin(phaseRad) * 4.0).toFloat()

    // Outer tilted orbital ring
    rotate(degrees = -22f + tiltOscillation, pivot = Offset(cx, cy)) {
      drawOval(
        brush =
          Brush.linearGradient(
            colors =
              listOf(
                NeonCyan.copy(alpha = 0.85f),
                ElectricBlue,
                RoyalViolet,
                NeonMagenta.copy(alpha = 0.82f),
              ),
            start = Offset(cx - minDim * 0.44f, cy),
            end = Offset(cx + minDim * 0.44f, cy),
          ),
        topLeft = Offset(cx - minDim * 0.44f, cy - minDim * 0.15f),
        size = Size(minDim * 0.88f, minDim * 0.30f),
        style = Stroke(width = 1.4.dp.toPx()),
      )
    }

    // Inner secondary orbital ring
    rotate(degrees = -12f - (tiltOscillation * 0.6f), pivot = Offset(cx, cy)) {
      drawOval(
        brush =
          Brush.linearGradient(
            colors =
              listOf(
                ElectricBlue.copy(alpha = 0.45f),
                NeonCyan.copy(alpha = 0.65f),
                NeonPurple.copy(alpha = 0.50f),
              ),
          ),
        topLeft = Offset(cx - minDim * 0.35f, cy - minDim * 0.11f),
        size = Size(minDim * 0.70f, minDim * 0.22f),
        style = Stroke(width = 0.95.dp.toPx()),
      )
    }

    // 3 lightweight orbiting sparkle specks
    val particleSpecs =
      listOf(
        Triple(0.0, 0.41f, NeonCyan),
        Triple(2.1, 0.38f, NeonMagenta),
        Triple(4.2, 0.42f, GoldAccent),
      )
    particleSpecs.forEach { (angleOffset, orbitFactor, color) ->
      val a = phaseRad + angleOffset
      val px = cx + (minDim * orbitFactor * cos(a)).toFloat()
      val py = cy + (minDim * orbitFactor * 0.40f * sin(a)).toFloat()
      drawCircle(
        color = color.copy(alpha = 0.85f * glowAlpha),
        radius = 1.45.dp.toPx(),
        center = Offset(px, py),
      )
    }

    // Precision 4-point MOUSOMI AI sparkle emblem
    val starRotation = (sin(phaseRad * 0.5) * 2.5).toFloat()
    rotate(degrees = starRotation, pivot = Offset(cx, cy)) {
      val r = minDim * 0.34f * breatheScale
      val inner = r * 0.23f
      val starPath =
        Path().apply {
          moveTo(cx, cy - r)
          quadraticTo(cx + inner * 0.24f, cy - inner * 0.24f, cx + r, cy)
          quadraticTo(cx + inner * 0.24f, cy + inner * 0.24f, cx, cy + r)
          quadraticTo(cx - inner * 0.24f, cy + inner * 0.24f, cx - r, cy)
          quadraticTo(cx - inner * 0.24f, cy - inner * 0.24f, cx, cy - r)
          close()
        }

      drawPath(
        path = starPath,
        brush =
          Brush.linearGradient(
            colors = listOf(Color.White, NeonCyan, ElectricBlue, NeonPurple, NeonMagenta),
            start = Offset(cx - r * 0.65f, cy - r * 0.65f),
            end = Offset(cx + r * 0.65f, cy + r * 0.65f),
          ),
      )

      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.90f), Color.Transparent),
            center = Offset(cx - r * 0.05f, cy - r * 0.05f),
            radius = r * 0.32f,
          ),
        center = Offset(cx - r * 0.05f, cy - r * 0.05f),
        radius = r * 0.32f,
      )
    }
  }
}
