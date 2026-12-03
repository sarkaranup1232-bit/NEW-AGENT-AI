package com.example.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun FloatingInputBar(
  promptText: String,
  isMicActive: Boolean,
  shimmerProgress: Float,
  reducedMotion: Boolean,
  onPromptChange: (String) -> Unit,
  onSubmitPrompt: () -> Unit,
  onAttachmentClick: () -> Unit,
  onMicClick: () -> Unit,
  onLiveOrbClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var isInputFocused by remember { mutableStateOf(false) }
  val isActive = isInputFocused || isMicActive || promptText.isNotEmpty()

  val focusBorderStrength by
    animateFloatAsState(
      targetValue = if (isActive) 0.92f else 0.52f,
      animationSpec = tween(durationMillis = 220),
      label = "input_focus_border",
    )

  val activePulseAlpha: Float =
    if (!reducedMotion && isActive) {
      val pulseTransition = rememberInfiniteTransition(label = "input_active_pulse")
      val pulse by
        pulseTransition.animateFloat(
          initialValue = 0.78f,
          targetValue = 1.0f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
              repeatMode = RepeatMode.Reverse,
            ),
          label = "input_pulse_val",
        )
      pulse
    } else {
      1f
    }

  Row(
    modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Sleek frosted glass input pill (height 54.dp matched to 54.dp VoiceOrb)
    Box(
      modifier =
        Modifier.weight(1f)
          .height(54.dp)
          .drawBehind {
            val radiusPx = size.height / 2f
            val sweepShift = shimmerProgress * size.width * 1.4f - size.width * 0.2f
            val alpha = focusBorderStrength * activePulseAlpha

            drawRoundRect(
              brush =
                Brush.linearGradient(
                  colors =
                    listOf(
                      NeonCyan.copy(alpha = alpha),
                      ElectricBlue.copy(alpha = alpha),
                      RoyalViolet.copy(alpha = alpha),
                      NeonPurple.copy(alpha = alpha),
                      NeonMagenta.copy(alpha = alpha * 0.85f),
                    ),
                  start = Offset(sweepShift - size.width * 0.45f, 0f),
                  end = Offset(sweepShift + size.width * 0.85f, size.height),
                ),
              cornerRadius = CornerRadius(radiusPx, radiusPx),
              style = Stroke(width = (if (isActive) 1.35.dp else 0.95.dp).toPx()),
            )
          }
          .clip(RoundedCornerShape(50))
          .background(SurfaceInput.copy(alpha = 0.93f)),
    ) {
      Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier.size(40.dp)
              .minimumInteractiveComponentSize()
              .clip(CircleShape)
              .background(SurfaceElevated.copy(alpha = 0.88f))
              .clickable(onClick = onAttachmentClick)
              .testTag("attachment_button"),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = stringResource(R.string.cd_add_attachment),
            tint = TextPrimary,
            modifier = Modifier.size(20.dp),
          )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Box(
          modifier = Modifier.weight(1f),
          contentAlignment = Alignment.CenterStart,
        ) {
          if (promptText.isEmpty()) {
            Text(
              text = stringResource(R.string.ask_mousomi_hint),
              style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
              color = TextMuted,
              maxLines = 1,
            )
          }
          BasicTextField(
            value = promptText,
            onValueChange = onPromptChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, color = TextPrimary),
            cursorBrush = SolidColor(NeonCyan),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSubmitPrompt() }),
            modifier =
              Modifier.fillMaxWidth()
                .onFocusChanged { focusState -> isInputFocused = focusState.isFocused }
                .testTag("ask_gemini_input"),
          )
        }

        AnimatedVisibility(visible = promptText.isNotBlank()) {
          IconButton(
            onClick = onSubmitPrompt,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("send_prompt_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Send,
              contentDescription = "Send prompt",
              tint = NeonCyan,
              modifier = Modifier.size(19.dp),
            )
          }
        }

        Box(
          modifier =
            Modifier.size(40.dp)
              .minimumInteractiveComponentSize()
              .clip(CircleShape)
              .background(
                if (isMicActive) NeonCyan.copy(alpha = 0.20f * activePulseAlpha)
                else Color.Transparent,
              )
              .then(
                if (isMicActive) {
                  Modifier.border(1.dp, NeonCyan.copy(alpha = 0.8f), CircleShape)
                } else {
                  Modifier
                },
              )
              .clickable(onClick = onMicClick)
              .testTag("mic_button"),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.Mic,
            contentDescription = stringResource(R.string.cd_voice_input),
            tint = if (isMicActive) NeonCyan else TextSecondary,
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }

    // Separate circular Live Orb launcher proportioned identically to the 54.dp input bar
    VoiceOrb(
      state = if (isMicActive) VoiceOrbState.LISTENING else VoiceOrbState.LISTENING,
      reducedMotion = reducedMotion,
      onClick = onLiveOrbClick,
      modifier = Modifier.size(54.dp).testTag("live_orb_button"),
    )
  }
}
