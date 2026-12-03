package com.example.presentation.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ConversationEntity
import com.example.data.local.TaskPlanEntity
import com.example.data.model.ModelAvailabilityCheck
import com.example.data.model.PendingConfirmationRequest
import com.example.data.model.TaskPlanStatus
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Compact Recent Conversations section shown directly on the Home screen when saved threads exist,
 * plus Slot 1 active task controls and tool confirmation / unavailable-model confirmation dialogs.
 */
@Composable
fun HomeRecentConversationsSection(
  conversations: List<ConversationEntity>,
  onOpenConversation: (Long) -> Unit,
  onDeleteConversation: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (conversations.isEmpty()) return

  Column(
    modifier = modifier.fillMaxWidth().testTag("home_recent_conversations_section"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = stringResource(R.string.recent_conversations_title),
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        color = TextSecondary,
      )
      Text(
        text = "${conversations.size} saved",
        style = MaterialTheme.typography.labelSmall,
        color = NeonCyan,
      )
    }

    conversations.take(3).forEach { conv ->
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceDark.copy(alpha = 0.90f),
        border =
          BorderStroke(
            0.9.dp,
            Brush.horizontalGradient(listOf(ElectricBlue.copy(alpha = 0.45f), RoyalViolet.copy(alpha = 0.40f))),
          ),
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onOpenConversation(conv.id) }
            .testTag("home_recent_chat_${conv.id}"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Outlined.ChatBubbleOutline,
            contentDescription = null,
            tint = NeonCyan,
            modifier = Modifier.size(17.dp),
          )
          Spacer(modifier = Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = conv.title,
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
              color = TextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = conv.modelName,
              style = MaterialTheme.typography.labelSmall,
              color = TextMuted,
              maxLines = 1,
            )
          }
          IconButton(
            onClick = { onDeleteConversation(conv.id) },
            modifier = Modifier.size(34.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.DeleteOutline,
              contentDescription = "Delete conversation",
              tint = TextMuted,
              modifier = Modifier.size(17.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
fun HomeActiveTaskBanner(
  taskPlan: TaskPlanEntity,
  onPause: (Long) -> Unit,
  onResume: (Long) -> Unit,
  onCancel: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = SurfaceElevated.copy(alpha = 0.95f),
    border = BorderStroke(0.9.dp, NeonCyan.copy(alpha = 0.55f)),
    modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).testTag("home_active_task_banner"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Slot 1 Task • ${taskPlan.status} (${taskPlan.progressPercent}%)",
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
          color = NeonCyan,
        )
        Text(
          text = "${taskPlan.goal.take(42)} — ${taskPlan.summary}",
          style = MaterialTheme.typography.bodySmall,
          color = TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (taskPlan.status == TaskPlanStatus.PAUSED.name ||
        taskPlan.status == TaskPlanStatus.INTERRUPTED_RECOVERABLE.name
      ) {
        IconButton(onClick = { onResume(taskPlan.id) }, modifier = Modifier.size(32.dp)) {
          Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume task", tint = NeonCyan)
        }
      } else {
        IconButton(onClick = { onPause(taskPlan.id) }, modifier = Modifier.size(32.dp)) {
          Icon(Icons.Rounded.Pause, contentDescription = "Pause task", tint = GoldAccent)
        }
      }
      IconButton(onClick = { onCancel(taskPlan.id) }, modifier = Modifier.size(32.dp)) {
        Icon(Icons.Rounded.Close, contentDescription = "Cancel task", tint = NeonMagenta)
      }
    }
  }
}

@Composable
fun ToolActionConfirmationBanner(
  request: PendingConfirmationRequest,
  onApprove: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = SurfaceElevated,
    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.72f)),
    modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).testTag("home_tool_confirmation_banner"),
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Text(
        text = request.title,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = GoldAccent,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = request.detail,
        style = MaterialTheme.typography.bodySmall,
        color = TextPrimary,
      )
      Spacer(modifier = Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = onDismiss,
          shape = RoundedCornerShape(50),
          modifier = Modifier.weight(1f).height(38.dp),
        ) {
          Text("Decline", color = TextPrimary)
        }
        Button(
          onClick = onApprove,
          shape = RoundedCornerShape(50),
          colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
          modifier = Modifier.weight(1f).height(38.dp),
        ) {
          Text("Confirm Action", color = TextPrimary)
        }
      }
    }
  }
}

@Composable
fun ModelUnavailableConfirmationDialog(
  alert: ModelAvailabilityCheck,
  onConfirmModel: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = SurfaceDark,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = {
      Text(
        text = "Gemini Model Unavailable",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = alert.reason,
          style = MaterialTheme.typography.bodySmall,
          color = TextPrimary,
        )
        if (alert.suggestedAlternatives.isNotEmpty()) {
          Text(
            text = "Verified alternatives on your API project:",
            style = MaterialTheme.typography.labelMedium,
            color = NeonCyan,
          )
          alert.suggestedAlternatives.take(4).forEach { model ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = SurfaceElevated,
              border = BorderStroke(0.9.dp, NeonCyan.copy(alpha = 0.5f)),
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { onConfirmModel(model.modelId) }
                  .testTag("confirm_alt_model_${model.modelId}"),
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text(
                  text = "${model.displayName} (${model.modelId})",
                  style = MaterialTheme.typography.labelLarge,
                  color = TextPrimary,
                )
                Text(
                  text = "In: ${model.inputTokenLimit} • Out: ${model.outputTokenLimit} • Vision: ${if (model.supportsVision) "Yes" else "Text"}",
                  style = MaterialTheme.typography.labelSmall,
                  color = TextSecondary,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      val firstAlt = alert.suggestedAlternatives.firstOrNull()
      if (firstAlt != null) {
        TextButton(onClick = { onConfirmModel(firstAlt.modelId) }) {
          Text("Use ${firstAlt.displayName}", color = NeonCyan)
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Keep Current", color = TextSecondary)
      }
    },
  )
}
