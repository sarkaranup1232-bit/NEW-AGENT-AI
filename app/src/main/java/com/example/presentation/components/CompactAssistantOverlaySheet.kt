package com.example.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ScreenShare
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.TaskPlanEntity
import com.example.data.model.PendingConfirmationRequest
import com.example.data.model.TaskPlanStatus
import com.example.ui.components.MousomiSparkleLogo
import com.example.ui.theme.AmbientNavy
import com.example.ui.theme.AmoledBackground
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Compact Gemini-style Assistant bottom sheet for Default Assistant overlay,
 * Floating Window expanded mode, and quick in-app assistant invocation.
 * Features a separate floating "Share screen with Mousomi Live" pill above the sheet,
 * compact <-> expanded modes, active Slot 1 task controls, confirmation gate, and Global Stop.
 */
@Composable
fun CompactAssistantOverlaySheet(
  promptText: String,
  replyText: String,
  isSending: Boolean,
  isExpanded: Boolean,
  isScreenShareActive: Boolean,
  hasScreenFrame: Boolean,
  isMicActive: Boolean,
  activeAgents: List<String>,
  activeTaskPlan: TaskPlanEntity?,
  pendingConfirmation: PendingConfirmationRequest?,
  onPromptChange: (String) -> Unit,
  onSubmitPrompt: () -> Unit,
  onToggleExpand: () -> Unit,
  onToggleScreenShare: () -> Unit,
  onSelectScreenRegion: () -> Unit,
  onMicClick: () -> Unit,
  onLiveClick: () -> Unit,
  onOpenFullApp: () -> Unit,
  onPauseTask: (Long) -> Unit,
  onResumeTask: (Long) -> Unit,
  onCancelTask: (Long) -> Unit,
  onApproveConfirmation: () -> Unit,
  onDismissConfirmation: () -> Unit,
  onGlobalStop: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showQuickMenu by remember { mutableStateOf(false) }

  Column(
    modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).testTag("compact_assistant_overlay"),
    horizontalAlignment = Alignment.Start,
  ) {
    // Floating "Share screen with Mousomi Live" pill directly above the sheet
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(start = 6.dp, bottom = 8.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(50),
        color = if (isScreenShareActive) NeonCyan.copy(alpha = 0.18f) else SurfaceElevated.copy(alpha = 0.96f),
        border =
          BorderStroke(
            1.dp,
            Brush.horizontalGradient(listOf(NeonCyan.copy(alpha = 0.72f), ElectricBlue.copy(alpha = 0.65f))),
          ),
        modifier =
          Modifier.clip(RoundedCornerShape(50))
            .clickable(onClick = onToggleScreenShare)
            .minimumInteractiveComponentSize()
            .testTag("compact_share_screen_pill"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector =
              if (isScreenShareActive) Icons.AutoMirrored.Rounded.StopScreenShare
              else Icons.AutoMirrored.Rounded.ScreenShare,
            contentDescription = null,
            tint = NeonCyan,
            modifier = Modifier.size(17.dp),
          )
          Spacer(modifier = Modifier.width(7.dp))
          Text(
            text =
              if (isScreenShareActive) "Sharing Screen • Tap to Stop"
              else stringResource(R.string.live_share_screen_prompt),
            style = MaterialTheme.typography.labelLarge,
            color = TextPrimary,
          )
        }
      }

      if (isScreenShareActive && hasScreenFrame) {
        Surface(
          shape = RoundedCornerShape(50),
          color = SurfaceElevated,
          border = BorderStroke(1.dp, NeonMagenta.copy(alpha = 0.65f)),
          modifier =
            Modifier.clip(RoundedCornerShape(50))
              .clickable(onClick = onSelectScreenRegion)
              .minimumInteractiveComponentSize()
              .testTag("compact_select_region_pill"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.CropFree,
              contentDescription = "Select screen region",
              tint = NeonMagenta,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Crop Region",
              style = MaterialTheme.typography.labelMedium,
              color = TextPrimary,
            )
          }
        }
      }
    }

    // Main Gemini-style AMOLED glowing sheet
    Surface(
      shape = RoundedCornerShape(26.dp),
      color = AmoledBackground.copy(alpha = 0.97f),
      border =
        BorderStroke(
          1.3.dp,
          Brush.linearGradient(
            listOf(NeonCyan, ElectricBlue, RoyalViolet, NeonPurple, NeonMagenta),
          ),
        ),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .background(
              Brush.verticalGradient(listOf(AmbientNavy.copy(alpha = 0.72f), AmoledBackground)),
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
      ) {
        // Header row: Sparkle logo + MOUSOMI AI + Slot 1 tag + Expand + Stop All + Close
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          MousomiSparkleLogo(
            breatheScale = 1f,
            orbitPhase = 0f,
            modifier = Modifier.size(28.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "MOUSOMI AI",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = TextPrimary,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Box(
            modifier =
              Modifier.clip(RoundedCornerShape(50))
                .background(ElectricBlue.copy(alpha = 0.16f))
                .border(0.8.dp, NeonCyan.copy(alpha = 0.55f), RoundedCornerShape(50))
                .padding(horizontal = 8.dp, vertical = 2.dp),
          ) {
            Text(
              text = "Slot 1",
              style = MaterialTheme.typography.labelSmall,
              color = NeonCyan,
            )
          }
          Spacer(modifier = Modifier.weight(1f))

          IconButton(
            onClick = onGlobalStop,
            modifier = Modifier.size(38.dp).testTag("compact_global_stop_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.StopCircle,
              contentDescription = "Global Stop All",
              tint = NeonMagenta,
              modifier = Modifier.size(20.dp),
            )
          }

          IconButton(
            onClick = onToggleExpand,
            modifier = Modifier.size(38.dp).testTag("compact_expand_toggle_button"),
          ) {
            Icon(
              imageVector =
                if (isExpanded) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
              contentDescription = if (isExpanded) "Minimize assistant" else "Expand assistant",
              tint = TextSecondary,
              modifier = Modifier.size(19.dp),
            )
          }

          IconButton(
            onClick = onClose,
            modifier = Modifier.size(38.dp).testTag("compact_close_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Dismiss assistant overlay",
              tint = TextPrimary,
              modifier = Modifier.size(20.dp),
            )
          }
        }

        // Pending ToolGateway confirmation banner (never silently auto-runs external app actions)
        pendingConfirmation?.let { req ->
          Spacer(modifier = Modifier.height(8.dp))
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = SurfaceElevated,
            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth().testTag("compact_tool_confirmation_card"),
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Text(
                text = req.title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = GoldAccent,
              )
              Text(
                text = req.detail,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = onDismissConfirmation,
                  shape = RoundedCornerShape(50),
                  modifier = Modifier.weight(1f).height(36.dp),
                ) {
                  Text("Cancel", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                }
                Button(
                  onClick = onApproveConfirmation,
                  shape = RoundedCornerShape(50),
                  colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                  modifier = Modifier.weight(1f).height(36.dp),
                ) {
                  Text("Confirm", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                }
              }
            }
          }
        }

        // Expandable details: Active agents, TaskPlan pause/resume/cancel, response area
        AnimatedVisibility(
          visible = isExpanded || isSending || replyText.isNotBlank() || activeTaskPlan != null,
          enter = expandVertically(),
          exit = shrinkVertically(),
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            if (activeAgents.isNotEmpty()) {
              Text(
                text = "Active Roles: ${activeAgents.joinToString(" • ")}",
                style = MaterialTheme.typography.labelSmall,
                color = NeonCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(modifier = Modifier.height(4.dp))
            }

            if (activeTaskPlan != null && activeTaskPlan.status != TaskPlanStatus.COMPLETED.name && activeTaskPlan.status != TaskPlanStatus.CANCELLED.name) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = SurfaceDark,
                border = BorderStroke(0.85.dp, RoyalViolet.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "${activeTaskPlan.status}: ${activeTaskPlan.goal.take(36)}",
                      style = MaterialTheme.typography.labelMedium,
                      color = TextPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = activeTaskPlan.summary,
                      style = MaterialTheme.typography.labelSmall,
                      color = TextSecondary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  if (activeTaskPlan.status == TaskPlanStatus.PAUSED.name ||
                    activeTaskPlan.status == TaskPlanStatus.INTERRUPTED_RECOVERABLE.name
                  ) {
                    IconButton(onClick = { onResumeTask(activeTaskPlan.id) }, modifier = Modifier.size(32.dp)) {
                      Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume task", tint = NeonCyan)
                    }
                  } else {
                    IconButton(onClick = { onPauseTask(activeTaskPlan.id) }, modifier = Modifier.size(32.dp)) {
                      Icon(Icons.Rounded.Pause, contentDescription = "Pause task", tint = GoldAccent)
                    }
                  }
                  IconButton(onClick = { onCancelTask(activeTaskPlan.id) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cancel task", tint = NeonMagenta)
                  }
                }
              }
            }

            if (isSending) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 8.dp),
              ) {
                CircularProgressIndicator(
                  color = NeonCyan,
                  strokeWidth = 2.dp,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "Slot 1 Brain thinking…",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                )
              }
            } else if (replyText.isNotBlank()) {
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = SurfaceDark.copy(alpha = 0.9f),
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.1f)),
                modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
              ) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                  Text(
                    text = replyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                  )
                }
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
              ) {
                TextButton(onClick = onOpenFullApp) {
                  Text("Open Full App", color = NeonCyan, style = MaterialTheme.typography.labelMedium)
                }
              }
            } else if (isExpanded) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "Ask in বাংলা or English, attach a screen crop, or open Full App.",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                  modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onOpenFullApp) {
                  Text("Full App", color = NeonCyan, style = MaterialTheme.typography.labelMedium)
                }
              }
            }
          }
        }

        AnimatedVisibility(visible = showQuickMenu) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(50),
              color = SurfaceElevated,
              border = BorderStroke(0.8.dp, NeonCyan.copy(alpha = 0.5f)),
              modifier =
                Modifier.weight(1f).clip(RoundedCornerShape(50)).clickable {
                  showQuickMenu = false
                  onToggleScreenShare()
                },
            ) {
              Text(
                text = if (isScreenShareActive) "Stop Screen" else "Share Screen",
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              )
            }
            Surface(
              shape = RoundedCornerShape(50),
              color = SurfaceElevated,
              border = BorderStroke(0.8.dp, NeonMagenta.copy(alpha = 0.5f)),
              modifier =
                Modifier.weight(1f).clip(RoundedCornerShape(50)).clickable {
                  showQuickMenu = false
                  onSelectScreenRegion()
                },
            ) {
              Text(
                text = "Region Crop",
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              )
            }
            Surface(
              shape = RoundedCornerShape(50),
              color = SurfaceElevated,
              border = BorderStroke(0.8.dp, ElectricBlue.copy(alpha = 0.5f)),
              modifier =
                Modifier.weight(1f).clip(RoundedCornerShape(50)).clickable {
                  showQuickMenu = false
                  onOpenFullApp()
                },
            ) {
              Text(
                text = "Open App",
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Rounded Input Bar ("+" | "Ask Mousomi..." | Mic | Live Waveform Sparkle)
        Surface(
          shape = RoundedCornerShape(50),
          color = SurfaceInput,
          border =
            BorderStroke(
              1.dp,
              Brush.horizontalGradient(listOf(NeonCyan.copy(alpha = 0.7f), NeonMagenta.copy(alpha = 0.7f))),
            ),
          modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = { showQuickMenu = !showQuickMenu },
              modifier = Modifier.size(40.dp).testTag("compact_plus_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Assistant quick tools",
                tint = TextPrimary,
                modifier = Modifier.size(20.dp),
              )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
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
                modifier = Modifier.fillMaxWidth().testTag("compact_prompt_input"),
              )
            }

            if (promptText.isNotBlank()) {
              IconButton(
                onClick = onSubmitPrompt,
                modifier = Modifier.size(40.dp).testTag("compact_send_button"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.Send,
                  contentDescription = "Send prompt",
                  tint = NeonCyan,
                  modifier = Modifier.size(19.dp),
                )
              }
            }

            IconButton(
              onClick = onMicClick,
              modifier =
                Modifier.size(40.dp)
                  .clip(CircleShape)
                  .background(if (isMicActive) NeonCyan.copy(alpha = 0.2f) else Color.Transparent)
                  .testTag("compact_mic_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = "Voice input",
                tint = if (isMicActive) NeonCyan else TextSecondary,
                modifier = Modifier.size(20.dp),
              )
            }

            Spacer(modifier = Modifier.width(4.dp))

            Box(
              modifier =
                Modifier.size(40.dp)
                  .clip(CircleShape)
                  .background(Brush.linearGradient(listOf(ElectricBlue.copy(alpha = 0.28f), RoyalViolet.copy(alpha = 0.35f))))
                  .border(1.dp, Brush.linearGradient(listOf(NeonCyan, NeonMagenta)), CircleShape)
                  .clickable(onClick = onLiveClick)
                  .testTag("compact_live_button"),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = "Open MOUSOMI Live",
                tint = NeonCyan,
                modifier = Modifier.size(19.dp),
              )
            }
          }
        }
      }
    }
  }
}
