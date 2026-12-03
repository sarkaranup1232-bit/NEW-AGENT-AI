package com.example.presentation.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ActivityLogEntity
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.TaskPlanEntity
import com.example.data.model.ModelVerificationState
import com.example.data.model.QuotaSnapshot
import com.example.data.model.QuotaStatus
import com.example.data.model.TaskPlanStatus
import com.example.data.model.VerifiedGeminiModel
import com.example.domain.agents.AgentDomainCluster
import com.example.ui.theme.AmoledBackground
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoogleGreen
import com.example.ui.theme.GoogleRed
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VerifiedModelsAndQuotaCard(
  activeGeminiModelId: String,
  verifiedModels: List<VerifiedGeminiModel>,
  verificationState: ModelVerificationState,
  isVerifyingModels: Boolean,
  quota: QuotaSnapshot,
  onVerifyModels: () -> Unit,
  onSelectVerifiedModel: (String) -> Unit,
  onUpdateDailyBudget: (Long) -> Unit,
  onResetDailyUsage: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(22.dp),
    color = SurfaceDark.copy(alpha = 0.94f),
    border =
      BorderStroke(
        1.1.dp,
        Brush.linearGradient(listOf(NeonCyan.copy(alpha = 0.6f), ElectricBlue.copy(alpha = 0.6f))),
      ),
    modifier = Modifier.fillMaxWidth().testTag("settings_models_quota_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Live Model Verification & Quota",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = TextPrimary,
          )
          Text(
            text = "Inspects /v1beta/models • Active: $activeGeminiModelId",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
          )
        }
        OutlinedButton(
          onClick = onVerifyModels,
          enabled = !isVerifyingModels,
          border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.65f)),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.testTag("settings_verify_models_button"),
        ) {
          if (isVerifyingModels) {
            CircularProgressIndicator(color = NeonCyan, strokeWidth = 2.dp, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(6.dp))
          } else {
            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
          }
          Text("Verify Models", color = NeonCyan, style = MaterialTheme.typography.labelMedium)
        }
      }

      if (verifiedModels.isNotEmpty()) {
        Text(
          text = "Verified Project Models (${verifiedModels.size})",
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
          color = NeonCyan,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          verifiedModels.take(8).forEach { model ->
            val selected = model.modelId.equals(activeGeminiModelId, ignoreCase = true)
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = if (selected) ElectricBlue.copy(alpha = 0.24f) else SurfaceElevated,
              border = BorderStroke(0.9.dp, if (selected) NeonCyan else Color.White.copy(alpha = 0.14f)),
              modifier =
                Modifier.clip(RoundedCornerShape(14.dp))
                  .clickable { onSelectVerifiedModel(model.modelId) }
                  .testTag("verified_model_chip_${model.modelId}"),
            ) {
              Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                Text(
                  text = model.displayName,
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                  color = if (selected) NeonCyan else TextPrimary,
                )
                Text(
                  text = "${model.modelId} • In:${model.inputTokenLimit / 1000}k",
                  style = MaterialTheme.typography.labelSmall,
                  color = TextSecondary,
                )
              }
            }
          }
        }
      } else {
        Text(
          text = "Status: ${verificationState.name} — tap Verify Models to check project availability and limits.",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
      }

      // API Quota & Usage Dashboard
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceElevated.copy(alpha = 0.78f))
            .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .padding(12.dp)
            .testTag("settings_quota_dashboard"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val quotaColor =
          when (quota.status) {
            QuotaStatus.HEALTHY -> GoogleGreen
            QuotaStatus.THROTTLED -> GoldAccent
            QuotaStatus.EXHAUSTED -> GoogleRed
          }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Speed, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "API Quota & Cache Dashboard",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              color = TextPrimary,
            )
          }
          Box(
            modifier =
              Modifier.clip(RoundedCornerShape(50))
                .background(quotaColor.copy(alpha = 0.16f))
                .border(0.8.dp, quotaColor.copy(alpha = 0.6f), RoundedCornerShape(50))
                .padding(horizontal = 8.dp, vertical = 2.dp),
          ) {
            Text(text = quota.status.name, style = MaterialTheme.typography.labelSmall, color = quotaColor)
          }
        }

        Text(
          text =
            "RPM: ${quota.rpmUsed}/${quota.rpmLimit} • TPM: ${quota.tpmUsed}/${quota.tpmLimit} • RPD: ${quota.rpdUsed}/${quota.rpdLimit}",
          style = MaterialTheme.typography.bodySmall,
          color = TextPrimary,
        )
        Text(
          text =
            "Daily Tokens: ${quota.dailyTokensUsed} / ${quota.dailyTokenBudget} • Cache Hits: ${quota.cacheHits} • Retries: ${quota.retryCount}",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
        quota.exhaustionReason?.let { reason ->
          Text(text = reason, style = MaterialTheme.typography.labelSmall, color = GoogleRed)
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          listOf(250_000L to "250K", 1_000_000L to "1M", 3_000_000L to "3M").forEach { (budget, label) ->
            val active = quota.dailyTokenBudget == budget
            Surface(
              shape = RoundedCornerShape(50),
              color = if (active) NeonCyan.copy(alpha = 0.18f) else SurfaceDark,
              border = BorderStroke(0.8.dp, if (active) NeonCyan else Color.White.copy(alpha = 0.16f)),
              modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onUpdateDailyBudget(budget) },
            ) {
              Text(
                text = "$label cap",
                style = MaterialTheme.typography.labelSmall,
                color = if (active) NeonCyan else TextSecondary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              )
            }
          }
          Spacer(modifier = Modifier.weight(1f))
          TextButton(
            onClick = onResetDailyUsage,
            modifier = Modifier.testTag("settings_reset_quota_button"),
          ) {
            Text("Reset", color = NeonMagenta, style = MaterialTheme.typography.labelMedium)
          }
        }
      }
    }
  }
}

@Composable
fun Slot1MemoryAndAgentsCard(
  memoryEnabled: Boolean,
  agentAutomationEnabled: Boolean,
  memoryDraft: String,
  memories: List<MemoryEntryEntity>,
  taskPlans: List<TaskPlanEntity>,
  activityLogs: List<ActivityLogEntity>,
  agentClusters: List<AgentDomainCluster>,
  totalRegisteredAgents: Int,
  onToggleMemoryEnabled: (Boolean) -> Unit,
  onToggleAgentAutomation: (Boolean) -> Unit,
  onMemoryDraftChange: (String) -> Unit,
  onAddMemory: () -> Unit,
  onToggleMemoryItem: (Long, Boolean) -> Unit,
  onDeleteMemoryItem: (Long) -> Unit,
  onClearAllMemories: () -> Unit,
  onPauseTask: (Long) -> Unit,
  onResumeTask: (Long) -> Unit,
  onCancelTask: (Long) -> Unit,
  onGlobalStopAll: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(22.dp),
    color = SurfaceDark.copy(alpha = 0.94f),
    border =
      BorderStroke(
        1.1.dp,
        Brush.linearGradient(listOf(RoyalViolet.copy(alpha = 0.6f), NeonMagenta.copy(alpha = 0.6f))),
      ),
    modifier = Modifier.fillMaxWidth().testTag("settings_slot1_memory_agents_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Slot 1 Brain, Memory & Orchestrator",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = TextPrimary,
          )
          Text(
            text = "$totalRegisteredAgents specialized capabilities across ${agentClusters.size} domain clusters",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
          )
        }
        Button(
          onClick = onGlobalStopAll,
          colors = ButtonDefaults.buttonColors(containerColor = GoogleRed.copy(alpha = 0.88f)),
          shape = RoundedCornerShape(50),
          modifier = Modifier.testTag("settings_global_stop_button"),
        ) {
          Icon(Icons.Rounded.StopCircle, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(5.dp))
          Text("Stop All", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
        }
      }

      // Memory feature toggle
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceElevated.copy(alpha = 0.7f))
            .clickable { onToggleMemoryEnabled(!memoryEnabled) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Icon(Icons.Outlined.Memory, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(20.dp))
          Spacer(modifier = Modifier.width(10.dp))
          Column {
            Text("Controlled Memory Context", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text("Inspect, toggle, or delete saved preferences", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
          }
        }
        Switch(
          checked = memoryEnabled,
          onCheckedChange = onToggleMemoryEnabled,
          colors = SwitchDefaults.colors(checkedThumbColor = AmoledBackground, checkedTrackColor = NeonCyan),
          modifier = Modifier.testTag("settings_memory_switch"),
        )
      }

      // Agent automation toggle
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceElevated.copy(alpha = 0.7f))
            .clickable { onToggleAgentAutomation(!agentAutomationEnabled) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Icon(Icons.Rounded.Hub, contentDescription = null, tint = NeonMagenta, modifier = Modifier.size(20.dp))
          Spacer(modifier = Modifier.width(10.dp))
          Column {
            Text("Multi-Agent Routing", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text("Coordinated specialist routing via Slot 1 Brain", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
          }
        }
        Switch(
          checked = agentAutomationEnabled,
          onCheckedChange = onToggleAgentAutomation,
          colors = SwitchDefaults.colors(checkedThumbColor = AmoledBackground, checkedTrackColor = NeonMagenta),
          modifier = Modifier.testTag("settings_agent_automation_switch"),
        )
      }

      // Manual Memory Input
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = memoryDraft,
          onValueChange = onMemoryDraftChange,
          singleLine = true,
          placeholder = { Text("Add preference (e.g., Reply in Bengali)", color = TextMuted) },
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = NeonCyan,
              unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
              focusedTextColor = TextPrimary,
              unfocusedTextColor = TextPrimary,
              focusedContainerColor = SurfaceInput,
              unfocusedContainerColor = SurfaceInput,
            ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).testTag("settings_add_memory_input"),
        )
        Button(
          onClick = onAddMemory,
          colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.testTag("settings_add_memory_button"),
        ) {
          Text("Add", color = TextPrimary)
        }
      }

      if (memories.isNotEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Saved Memories (${memories.size})", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
          TextButton(
            onClick = onClearAllMemories,
            modifier = Modifier.testTag("settings_clear_memories_button"),
          ) {
            Text("Clear All", color = NeonMagenta, style = MaterialTheme.typography.labelSmall)
          }
        }
        memories.take(5).forEach { mem ->
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceElevated.copy(alpha = 0.58f))
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("settings_memory_item_${mem.id}"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = if (mem.isEnabled) NeonCyan else TextMuted, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = mem.content,
              style = MaterialTheme.typography.bodySmall,
              color = if (mem.isEnabled) TextPrimary else TextMuted,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f).clickable { onToggleMemoryItem(mem.id, !mem.isEnabled) },
            )
            IconButton(onClick = { onDeleteMemoryItem(mem.id) }, modifier = Modifier.size(30.dp)) {
              Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete memory", tint = TextSecondary, modifier = Modifier.size(16.dp))
            }
          }
        }
      }

      if (taskPlans.isNotEmpty()) {
        Text("Recent Task Plans", style = MaterialTheme.typography.labelMedium, color = GoldAccent)
        taskPlans.take(3).forEach { plan ->
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceElevated.copy(alpha = 0.55f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${plan.goal.take(36)} • ${plan.status}",
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = plan.summary,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (plan.status == TaskPlanStatus.PAUSED.name || plan.status == TaskPlanStatus.INTERRUPTED_RECOVERABLE.name) {
              IconButton(onClick = { onResumeTask(plan.id) }, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume", tint = NeonCyan, modifier = Modifier.size(16.dp))
              }
            } else if (plan.status == TaskPlanStatus.RUNNING.name) {
              IconButton(onClick = { onPauseTask(plan.id) }, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.Pause, contentDescription = "Pause", tint = GoldAccent, modifier = Modifier.size(16.dp))
              }
            }
            if (plan.status != TaskPlanStatus.CANCELLED.name && plan.status != TaskPlanStatus.COMPLETED.name) {
              IconButton(onClick = { onCancelTask(plan.id) }, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = NeonMagenta, modifier = Modifier.size(16.dp))
              }
            }
          }
        }
      }

      if (activityLogs.isNotEmpty()) {
        Text("Transparent Activity Log", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        activityLogs.take(4).forEach { log ->
          Text(
            text = "[${log.status}] ${log.actor}: ${log.action} — ${log.detail}",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}
