package com.example.presentation.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AmoledBackground
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.TextMuted
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class VoiceOrbState(val displayLabel: String) {
  LISTENING("Listening"),
  THINKING("Thinking"),
  SPEAKING("Speaking"),
  MUTED("Muted"),
  DISCONNECTED("Disconnected"),
}

/**
 * Refined flagship concentric circular VoiceOrb used as the Home Live launcher
 * (proportioned to the floating input bar) and as the LiveAssistantScreen focal orb.
 */
@Composable
fun VoiceOrb(
  state: VoiceOrbState = VoiceOrbState.LISTENING,
  reducedMotion: Boolean = false,
  onClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val pressScale by
    animateFloatAsState(
      targetValue = if (isPressed && onClick != null) 0.92f else 1f,
      animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
      label = "voice_orb_press",
    )

  val speedMultiplier =
    when (state) {
      VoiceOrbState.SPEAKING -> 1.25f
      VoiceOrbState.THINKING -> 1.50f
      VoiceOrbState.LISTENING -> 1.0f
      VoiceOrbState.MUTED -> 0.40f
      VoiceOrbState.DISCONNECTED -> 0.30f
    }

  val ringRotation: Float
  val wavePulse: Float
  val breatheScale: Float

  if (reducedMotion || state == VoiceOrbState.DISCONNECTED) {
    ringRotation = if (state == VoiceOrbState.DISCONNECTED) 20f else 0f
    wavePulse = if (state == VoiceOrbState.MUTED || state == VoiceOrbState.DISCONNECTED) 0.15f else 0.55f
    breatheScale = 1f
  } else {
    val transition = rememberInfiniteTransition(label = "voice_orb_anim")
    val animRotation by
      transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec =
          infiniteRepeatable(
            animation = tween(durationMillis = 5600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
          ),
        label = "orb_rotation",
      )
    val animWave by
      transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec =
          infiniteRepeatable(
            animation = tween(durationMillis = 980, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
          ),
        label = "orb_wave",
      )
    val animBreathe by
      transition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.03f,
        animationSpec =
          infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
          ),
        label = "orb_breathe",
      )
    ringRotation = (animRotation * speedMultiplier) % 360f
    wavePulse = animWave
    breatheScale = if (state == VoiceOrbState.MUTED) 0.985f else animBreathe
  }

  val orbDesc = stringResource(R.string.cd_live_orb)

  val clickableModifier =
    if (onClick != null) {
      Modifier.minimumInteractiveComponentSize()
        .clip(CircleShape)
        .clickable(
          interactionSource = interactionSource,
          indication = ripple(bounded = false, color = NeonCyan),
          role = Role.Button,
          onClick = onClick,
        )
    } else {
      Modifier
    }

  Box(
    modifier =
      modifier
        .scale(pressScale * breatheScale)
        .then(clickableModifier)
        .semantics { contentDescription = orbDesc },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val cx = size.width / 2f
      val cy = size.height / 2f
      val radius = size.minDimension / 2f
      val strokeScale = (size.minDimension / 54.dp.toPx()).coerceIn(0.85f, 2.1f)

      val stateAlpha =
        when (state) {
          VoiceOrbState.DISCONNECTED -> 0.42f
          VoiceOrbState.MUTED -> 0.58f
          VoiceOrbState.LISTENING -> 0.92f
          VoiceOrbState.THINKING -> 0.95f
          VoiceOrbState.SPEAKING -> 1.0f
        }

      val primaryRingColors =
        when (state) {
          VoiceOrbState.THINKING ->
            listOf(GoldAccent, NeonPurple, NeonMagenta, NeonCyan, GoldAccent)
          VoiceOrbState.MUTED ->
            listOf(TextMuted, RoyalViolet.copy(alpha = 0.45f), ElectricBlue.copy(alpha = 0.45f), TextMuted)
          VoiceOrbState.DISCONNECTED ->
            listOf(TextMuted.copy(alpha = 0.55f), ElectricBlue.copy(alpha = 0.30f), TextMuted.copy(alpha = 0.55f))
          else ->
            listOf(NeonCyan, ElectricBlue, RoyalViolet, NeonPurple, NeonMagenta, NeonCyan)
        }

      // Controlled radial outer aura (no oversized washout)
      drawCircle(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                NeonCyan.copy(alpha = 0.26f * stateAlpha),
                ElectricBlue.copy(alpha = 0.16f * stateAlpha),
                NeonMagenta.copy(alpha = 0.12f * stateAlpha),
                Color.Transparent,
              ),
            center = Offset(cx, cy),
            radius = radius,
          ),
        center = Offset(cx, cy),
        radius = radius,
      )

      // Dark center disc
      drawCircle(
        color = AmoledBackground,
        radius = radius * 0.82f,
        center = Offset(cx, cy),
      )

      // Subtle inner glass gradient fill
      drawCircle(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                ElectricBlue.copy(alpha = 0.14f * stateAlpha),
                RoyalViolet.copy(alpha = 0.08f * stateAlpha),
                Color.Transparent,
              ),
            center = Offset(cx, cy),
            radius = radius * 0.80f,
          ),
        center = Offset(cx, cy),
        radius = radius * 0.80f,
      )

      // Outer gradient luminous rim
      rotate(degrees = ringRotation, pivot = Offset(cx, cy)) {
        drawCircle(
          brush = Brush.sweepGradient(colors = primaryRingColors, center = Offset(cx, cy)),
          radius = radius * 0.84f,
          center = Offset(cx, cy),
          style = Stroke(width = (2.1f * strokeScale).dp.toPx()),
        )
      }

      // Counter-rotating fine accent arc
      rotate(degrees = -ringRotation * 1.35f, pivot = Offset(cx, cy)) {
        drawCircle(
          brush =
            Brush.sweepGradient(
              colors =
                listOf(
                  NeonMagenta.copy(alpha = 0.62f * stateAlpha),
                  NeonCyan.copy(alpha = 0.72f * stateAlpha),
                  Color.Transparent,
                  NeonMagenta.copy(alpha = 0.62f * stateAlpha),
                ),
              center = Offset(cx, cy),
            ),
          radius = radius * 0.73f,
          center = Offset(cx, cy),
          style = Stroke(width = (0.95f * strokeScale).dp.toPx()),
        )
      }

      // Third subtle inner ring on the full-screen Live screen orb
      if (size.minDimension > 90.dp.toPx()) {
        rotate(degrees = ringRotation * 0.65f, pivot = Offset(cx, cy)) {
          drawCircle(
            brush =
              Brush.sweepGradient(
                colors =
                  listOf(
                    ElectricBlue.copy(alpha = 0.45f * stateAlpha),
                    Color.Transparent,
                    RoyalViolet.copy(alpha = 0.50f * stateAlpha),
                    Color.Transparent,
                  ),
                center = Offset(cx, cy),
              ),
            radius = radius * 0.60f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.15.dp.toPx()),
          )
        }
      }

      // 3 lightweight orbiting micro-particles
      if (!reducedMotion && state != VoiceOrbState.DISCONNECTED) {
        val orbitR = radius * 0.90f
        val particleColors = listOf(NeonCyan, ElectricBlue, NeonMagenta)
        particleColors.forEachIndexed { idx, pColor ->
          val angleRad = ((ringRotation + idx * 120f) * PI / 180.0)
          val px = cx + (orbitR * cos(angleRad)).toFloat()
          val py = cy + (orbitR * sin(angleRad)).toFloat()
          drawCircle(
            color = pColor.copy(alpha = 0.85f * stateAlpha),
            radius = (1.15f * strokeScale).dp.toPx(),
            center = Offset(px, py),
          )
        }
      }

      // Precision 5-bar waveform
      val barCount = 5
      val barWidth = (2.15f * strokeScale).dp.toPx()
      val barGap = (2.2f * strokeScale).dp.toPx()
      val totalWidth = barCount * barWidth + (barCount - 1) * barGap
      val startX = cx - totalWidth / 2f

      val baseHeights =
        when (state) {
          VoiceOrbState.DISCONNECTED -> listOf(0.11f, 0.15f, 0.13f, 0.15f, 0.11f)
          VoiceOrbState.MUTED -> listOf(0.12f, 0.17f, 0.12f, 0.17f, 0.12f)
          VoiceOrbState.THINKING -> listOf(0.18f, 0.26f, 0.34f, 0.26f, 0.18f)
          VoiceOrbState.SPEAKING -> listOf(0.20f, 0.38f, 0.34f, 0.44f, 0.22f)
          VoiceOrbState.LISTENING -> listOf(0.16f, 0.32f, 0.26f, 0.38f, 0.18f)
        }
      val amplitudeSwing =
        when (state) {
          VoiceOrbState.SPEAKING -> 0.15f
          VoiceOrbState.LISTENING -> 0.12f
          VoiceOrbState.THINKING -> 0.10f
          else -> 0f
        }
      val barColors =
        if (state == VoiceOrbState.MUTED || state == VoiceOrbState.DISCONNECTED) {
          listOf(TextMuted, TextMuted, TextMuted, TextMuted, TextMuted)
        } else {
          listOf(NeonCyan, ElectricBlue, Color.White, NeonPurple, NeonMagenta)
        }

      baseHeights.forEachIndexed { index, base ->
        val factor =
          if (index % 2 == 0) {
            base + (amplitudeSwing * wavePulse)
          } else {
            base + (amplitudeSwing * (1f - wavePulse))
          }
        val barH = size.height * factor
        val x = startX + index * (barWidth + barGap)
        drawRoundRect(
          color = barColors[index],
          topLeft = Offset(x, cy - barH / 2f),
          size = Size(barWidth, barH),
          cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
        )
      }
    }
  }
}
