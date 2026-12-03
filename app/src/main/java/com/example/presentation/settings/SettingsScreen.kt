package com.example.presentation.settings

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ScreenShare
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MiscellaneousServices
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SettingsSuggest
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.BuildConfig
import com.example.data.model.AiModelOption
import com.example.data.model.ConnectionTestResult
import com.example.presentation.home.ModelUnavailableConfirmationDialog
import com.example.security.PermissionGrantStatus
import com.example.security.PermissionManager
import com.example.security.RuntimePermissionType
import com.example.security.ServiceStatus
import com.example.security.ServiceStatusManager
import com.example.ui.components.MousomiSparkleLogo
import com.example.ui.state.SettingsViewModel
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
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  permissionManager: PermissionManager,
  serviceStatusManager: ServiceStatusManager,
  onOpenPermissionManager: () -> Unit,
  onOpenServiceManagement: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  settingsViewModel: SettingsViewModel = viewModel(),
) {
  BackHandler(onBack = onBack)

  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val permSnapshot by permissionManager.snapshot.collectAsStateWithLifecycle()
  val services by serviceStatusManager.services.collectAsStateWithLifecycle()
  val uiState by settingsViewModel.uiState.collectAsStateWithLifecycle()

  var showGeminiSecret by remember { mutableStateOf(false) }
  var showGroqSecret by remember { mutableStateOf(false) }

  LaunchedEffect(uiState.notice) {
    if (uiState.notice != null) {
      delay(3500)
      settingsViewModel.clearNotice()
    }
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        permissionManager.refresh(context as? Activity)
        serviceStatusManager.refresh()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    permissionManager.refresh(context as? Activity)
    serviceStatusManager.refresh()
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val assistantRoleLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
    ) {
      permissionManager.refresh(context as? Activity)
      serviceStatusManager.refresh()
    }

  val overlayLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
    ) {
      permissionManager.refresh(context as? Activity)
      serviceStatusManager.refresh()
    }

  val grantedRequiredCount =
    permSnapshot.runtimePermissions.count {
      it.type.isRequired &&
        (it.status == PermissionGrantStatus.GRANTED ||
          it.status == PermissionGrantStatus.NOT_REQUIRED_ON_API)
    }
  val totalRequiredCount = permSnapshot.runtimePermissions.count { it.type.isRequired }
  val activeOrReadyServices =
    services.count { it.status == ServiceStatus.ENABLED || it.status == ServiceStatus.READY }

  val totalRamMb = remember(context) { queryTotalRamMb(context) }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(AmoledBackground)
        .windowInsetsPadding(WindowInsets.statusBars)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .imePadding()
        .testTag("settings_screen"),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().widthIn(max = 600.dp),
    ) {
      // Header Bar
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onBack,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("settings_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back to Home",
            tint = TextPrimary,
          )
        }
        Spacer(modifier = Modifier.width(6.dp))
        MousomiSparkleLogo(
          breatheScale = 1f,
          orbitPhase = 0f,
          modifier = Modifier.size(30.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column {
          Text(
            text = "MOUSOMI AI Settings",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = TextPrimary,
          )
          Text(
            text = "API Keys, Models, Permissions & Services",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
        }
      }

      uiState.notice?.let { msg ->
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = SurfaceElevated,
          border = BorderStroke(0.9.dp, NeonCyan.copy(alpha = 0.6f)),
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
          Text(
            text = msg,
            style = MaterialTheme.typography.labelMedium,
            color = NeonCyan,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
          )
        }
      }

      Column(
        modifier =
          Modifier.weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // A. AI Configuration (Real Keystore-encrypted Gemini & Groq Keys + Connection Test)
        SettingsSectionCard(
          title = "AI Configuration",
          subtitle = "Android Keystore-encrypted API keys & live connection verification",
          borderColors = listOf(ElectricBlue, RoyalViolet),
        ) {
          ApiKeyConfigBlock(
            title = "Gemini API Key",
            helperText =
              if (uiState.config.hasGeminiKey && !uiState.config.geminiKeyFromUserOverride) {
                "Active default key configured (${uiState.config.maskedGeminiKey}). Enter a custom key to override."
              } else {
                "Stored encrypted on-device (${uiState.config.maskedGeminiKey})"
              },
            isConfigured = uiState.config.hasGeminiKey,
            draftValue = uiState.geminiKeyDraft,
            showSecret = showGeminiSecret,
            isTesting = uiState.isTestingGemini,
            testResult = uiState.config.geminiTestResult,
            onToggleVisibility = { showGeminiSecret = !showGeminiSecret },
            onDraftChange = settingsViewModel::updateGeminiKeyDraft,
            onSave = settingsViewModel::saveGeminiKey,
            onClear = settingsViewModel::clearGeminiKey,
            onTest = settingsViewModel::testGeminiConnection,
            fieldTestTag = "settings_gemini_key_input",
            saveButtonTag = "settings_save_gemini_button",
            testButtonTag = "settings_test_gemini_button",
          )

          ApiKeyConfigBlock(
            title = "Groq API Key",
            helperText = "Stored encrypted on-device (${uiState.config.maskedGroqKey})",
            isConfigured = uiState.config.hasGroqKey,
            draftValue = uiState.groqKeyDraft,
            showSecret = showGroqSecret,
            isTesting = uiState.isTestingGroq,
            testResult = uiState.config.groqTestResult,
            onToggleVisibility = { showGroqSecret = !showGroqSecret },
            onDraftChange = settingsViewModel::updateGroqKeyDraft,
            onSave = settingsViewModel::saveGroqKey,
            onClear = settingsViewModel::clearGroqKey,
            onTest = settingsViewModel::testGroqConnection,
            fieldTestTag = "settings_groq_key_input",
            saveButtonTag = "settings_save_groq_button",
            testButtonTag = "settings_test_groq_button",
          )

          // Default Model Picker
          Column(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceElevated.copy(alpha = 0.68f))
                .padding(12.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = NeonMagenta,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Default AI Model",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              AiModelOption.entries.forEach { model ->
                val selected = uiState.config.selectedModel == model
                Surface(
                  shape = RoundedCornerShape(50),
                  color = if (selected) ElectricBlue.copy(alpha = 0.24f) else SurfaceDark,
                  border =
                    BorderStroke(
                      0.9.dp,
                      if (selected) NeonCyan else Color.White.copy(alpha = 0.14f),
                    ),
                  modifier =
                    Modifier.clip(RoundedCornerShape(50))
                      .clickable { settingsViewModel.selectDefaultModel(model) }
                      .testTag("settings_model_${model.name.lowercase()}"),
                ) {
                  Text(
                    text = model.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) NeonCyan else TextSecondary,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                  )
                }
              }
            }
          }

          // Google Search Grounding toggle
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceElevated.copy(alpha = 0.68f))
                .clickable {
                  settingsViewModel.setSearchGrounding(!uiState.config.searchGroundingEnabled)
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(
                imageVector = Icons.Outlined.TravelExplore,
                contentDescription = null,
                tint = NeonCyan,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text(
                  text = "Google Search Grounding",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = TextPrimary,
                )
                Text(
                  text = "Attach live Google Search citations to Gemini replies",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                )
              }
            }
            Switch(
              checked = uiState.config.searchGroundingEnabled,
              onCheckedChange = settingsViewModel::setSearchGrounding,
              colors =
                SwitchDefaults.colors(
                  checkedThumbColor = AmoledBackground,
                  checkedTrackColor = NeonCyan,
                  uncheckedThumbColor = TextSecondary,
                  uncheckedTrackColor = SurfaceDark,
                ),
              modifier = Modifier.testTag("settings_grounding_switch"),
            )
          }
        }

        // A2. Live Model Verification & API Quota Dashboard
        VerifiedModelsAndQuotaCard(
          activeGeminiModelId = uiState.config.effectiveGeminiModelId(),
          verifiedModels = uiState.verifiedModels,
          verificationState = uiState.modelVerificationState,
          isVerifyingModels = uiState.isVerifyingModels,
          quota = uiState.quotaSnapshot,
          onVerifyModels = settingsViewModel::verifyGeminiModels,
          onSelectVerifiedModel = settingsViewModel::selectVerifiedGeminiModel,
          onUpdateDailyBudget = settingsViewModel::setDailyTokenBudget,
          onResetDailyUsage = settingsViewModel::resetDailyQuotaCounters,
        )

        // A3. Slot 1 Brain, Controlled Memory, Agents & Global Stop
        Slot1MemoryAndAgentsCard(
          memoryEnabled = uiState.config.memoryEnabled,
          agentAutomationEnabled = uiState.config.agentAutomationEnabled,
          memoryDraft = uiState.memoryDraft,
          memories = uiState.memories,
          taskPlans = uiState.taskPlans,
          activityLogs = uiState.activityLogs,
          agentClusters = uiState.agentClusters,
          totalRegisteredAgents = uiState.totalRegisteredAgents,
          onToggleMemoryEnabled = settingsViewModel::setMemoryEnabled,
          onToggleAgentAutomation = settingsViewModel::setAgentAutomationEnabled,
          onMemoryDraftChange = settingsViewModel::updateMemoryDraft,
          onAddMemory = settingsViewModel::addManualMemory,
          onToggleMemoryItem = settingsViewModel::toggleMemoryEntry,
          onDeleteMemoryItem = settingsViewModel::deleteMemoryEntry,
          onClearAllMemories = settingsViewModel::clearAllMemories,
          onPauseTask = settingsViewModel::pauseTaskPlan,
          onResumeTask = settingsViewModel::resumeTaskPlan,
          onCancelTask = settingsViewModel::cancelTaskPlan,
          onGlobalStopAll = settingsViewModel::triggerGlobalStopAll,
        )

        // B. Permissions & Services
        SettingsSectionCard(
          title = "Permissions & Services",
          subtitle = "Live Android system permission & component status",
          borderColors = listOf(NeonCyan, NeonMagenta),
        ) {
          SettingsActionRow(
            icon = Icons.Outlined.Security,
            iconTint = NeonCyan,
            title = "Permission Dashboard",
            subtitle = "Manage Runtime, Overlay, Accessibility, MediaProjection & Assistant Role",
            statusLabel = "$grantedRequiredCount/$totalRequiredCount Ready",
            statusColor = if (grantedRequiredCount == totalRequiredCount) NeonCyan else GoldAccent,
            onClick = onOpenPermissionManager,
            testTag = "settings_permission_dashboard",
          )
          SettingsActionRow(
            icon = Icons.Outlined.MiscellaneousServices,
            iconTint = NeonPurple,
            title = "Service Management",
            subtitle = "Inspect & control all 8 assistant, foreground, worker & audio services",
            statusLabel = "$activeOrReadyServices/${services.size} Ready",
            statusColor = ElectricBlue,
            onClick = onOpenServiceManagement,
            testTag = "settings_service_management",
          )
          SettingsActionRow(
            icon = Icons.Outlined.SettingsSuggest,
            iconTint = ElectricBlue,
            title = "Default Assistant Setup",
            subtitle =
              permSnapshot.special.defaultAssistantEligibilityNote.ifBlank {
                "RoleManager.ROLE_ASSISTANT status & request"
              },
            statusLabel = if (permSnapshot.special.isDefaultAssistantHeld) "Default" else "Not Set",
            statusColor = if (permSnapshot.special.isDefaultAssistantHeld) NeonCyan else TextMuted,
            onClick = {
              val intent =
                permissionManager.createDefaultAssistantRoleIntent()
                  ?: permissionManager.createDefaultAssistantFallbackSettingsIntent()
              runCatching { assistantRoleLauncher.launch(intent) }
                .onFailure { onOpenPermissionManager() }
            },
            testTag = "settings_default_assistant",
          )
          SettingsActionRow(
            icon = Icons.Outlined.SettingsSuggest,
            iconTint = GoldAccent,
            title = "Battery Optimization Status",
            subtitle = "System battery policy for background & overlay stability",
            statusLabel =
              if (permSnapshot.special.isBatteryOptimizationIgnored) "Unrestricted" else "Optimized",
            statusColor =
              if (permSnapshot.special.isBatteryOptimizationIgnored) NeonCyan else GoldAccent,
            onClick = {
              runCatching {
                overlayLauncher.launch(permissionManager.createBatteryOptimizationSettingsIntent())
              }.onFailure { onOpenPermissionManager() }
            },
            testTag = "settings_battery_optimization",
          )
          SettingsActionRow(
            icon = Icons.AutoMirrored.Outlined.ScreenShare,
            iconTint = NeonMagenta,
            title = "Screen Sharing Configuration",
            subtitle = "MediaProjection explicit per-session consent",
            statusLabel = if (permSnapshot.special.isScreenShareActive) "Active" else "Idle",
            statusColor = if (permSnapshot.special.isScreenShareActive) NeonCyan else TextSecondary,
            onClick = onOpenPermissionManager,
            testTag = "settings_screen_share",
          )
          SettingsActionRow(
            icon = Icons.Outlined.Layers,
            iconTint = GoldAccent,
            title = "Floating Window Configuration",
            subtitle = "SYSTEM_ALERT_WINDOW overlay bubble settings",
            statusLabel = if (permSnapshot.special.canDrawOverlays) "Allowed" else "Off",
            statusColor = if (permSnapshot.special.canDrawOverlays) NeonCyan else TextMuted,
            onClick = {
              runCatching {
                overlayLauncher.launch(permissionManager.createOverlaySettingsIntent())
              }.onFailure { onOpenPermissionManager() }
            },
            testTag = "settings_floating_window",
          )
          val micStatus = permSnapshot.statusOf(RuntimePermissionType.RECORD_AUDIO)
          SettingsActionRow(
            icon = Icons.Outlined.Mic,
            iconTint = NeonCyan,
            title = "Voice Recognition Configuration",
            subtitle = "Microphone access & audio routing status",
            statusLabel = micStatus.label,
            statusColor =
              if (micStatus == PermissionGrantStatus.GRANTED) NeonCyan else GoldAccent,
            onClick = onOpenPermissionManager,
            testTag = "settings_voice_config",
          )
        }

        // C. Privacy & Disclosures
        SettingsSectionCard(
          title = "Privacy & Disclosures",
          subtitle = "Transparent on-device permissions & storage policies",
          borderColors = listOf(RoyalViolet, NeonPurple),
        ) {
          PrivacyDisclosureRow(
            icon = Icons.Outlined.Lock,
            title = "Encrypted Credentials & Local Room History",
            body = "API keys are encrypted with Android Keystore AES-GCM before local storage. Chat history stays locally in your device Room database.",
          )
          PrivacyDisclosureRow(
            icon = Icons.AutoMirrored.Outlined.ScreenShare,
            title = "Screen Capture Consent",
            body = "MediaProjection never starts automatically. Android shows a system consent prompt for every screen share session.",
          )
          PrivacyDisclosureRow(
            icon = Icons.Outlined.Mic,
            title = "Microphone Access",
            body = "Audio is only accessed when you explicitly initiate microphone input or start a Live Assistant session.",
          )
          PrivacyDisclosureRow(
            icon = Icons.Rounded.AccessibilityNew,
            title = "Accessibility Disclosure",
            body = "AssistantAccessibilityService is strictly optional, user-enabled in system settings, and never collects unrelated screen content.",
          )
        }

        // D. App Information
        SettingsSectionCard(
          title = "App Information",
          subtitle = "Build and device compatibility details",
          borderColors = listOf(ElectricBlue, NeonCyan),
        ) {
          InfoKeyValueRow("App Version", BuildConfig.VERSION_NAME)
          InfoKeyValueRow("Package ID", context.packageName)
          InfoKeyValueRow(
            "Android OS",
            "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
          )
          InfoKeyValueRow(
            "Device Compatibility",
            "${Build.MANUFACTURER} ${Build.MODEL} • ${totalRamMb} MB RAM",
          )
        }

        Spacer(modifier = Modifier.height(14.dp))
      }
    }
  }

  uiState.modelAvailabilityAlert?.let { alert ->
    ModelUnavailableConfirmationDialog(
      alert = alert,
      onConfirmModel = settingsViewModel::selectVerifiedGeminiModel,
      onDismiss = settingsViewModel::dismissModelAvailabilityAlert,
    )
  }
}

@Composable
private fun ApiKeyConfigBlock(
  title: String,
  helperText: String,
  isConfigured: Boolean,
  draftValue: String,
  showSecret: Boolean,
  isTesting: Boolean,
  testResult: ConnectionTestResult?,
  onToggleVisibility: () -> Unit,
  onDraftChange: (String) -> Unit,
  onSave: () -> Unit,
  onClear: () -> Unit,
  onTest: () -> Unit,
  fieldTestTag: String,
  saveButtonTag: String,
  testButtonTag: String,
) {
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(SurfaceElevated.copy(alpha = 0.78f))
        .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
        .padding(12.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Outlined.Key,
          contentDescription = null,
          tint = NeonCyan,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = TextPrimary,
        )
      }

      val badgeColor =
        when {
          testResult?.success == true -> GoogleGreen
          isConfigured -> NeonCyan
          else -> GoldAccent
        }
      val badgeLabel =
        when {
          testResult?.success == true -> "Connected"
          isConfigured -> "Configured"
          else -> "Not Set"
        }

      Box(
        modifier =
          Modifier.clip(RoundedCornerShape(50))
            .background(badgeColor.copy(alpha = 0.16f))
            .border(0.8.dp, badgeColor.copy(alpha = 0.55f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 3.dp),
      ) {
        Text(
          text = badgeLabel,
          style = MaterialTheme.typography.labelSmall,
          color = badgeColor,
        )
      }
    }

    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = helperText,
      style = MaterialTheme.typography.bodySmall,
      color = TextSecondary,
    )

    Spacer(modifier = Modifier.height(8.dp))

    OutlinedTextField(
      value = draftValue,
      onValueChange = onDraftChange,
      singleLine = true,
      placeholder = { Text("Paste API key…", color = TextMuted) },
      visualTransformation =
        if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
      trailingIcon = {
        IconButton(onClick = onToggleVisibility) {
          Icon(
            imageVector = if (showSecret) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
            contentDescription = if (showSecret) "Hide API key" else "Show API key",
            tint = TextSecondary,
          )
        }
      },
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
      modifier = Modifier.fillMaxWidth().testTag(fieldTestTag),
    )

    Spacer(modifier = Modifier.height(8.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Button(
        onClick = onSave,
        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.testTag(saveButtonTag),
      ) {
        Text("Save", color = TextPrimary)
      }

      OutlinedButton(
        onClick = onTest,
        enabled = !isTesting,
        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.65f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.testTag(testButtonTag),
      ) {
        if (isTesting) {
          CircularProgressIndicator(
            color = NeonCyan,
            strokeWidth = 2.dp,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
        } else {
          Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = NeonCyan,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
        }
        Text("Test Key", color = NeonCyan)
      }

      if (draftValue.isNotBlank()) {
        TextButton(onClick = onClear) {
          Text("Clear", color = TextSecondary)
        }
      }
    }

    testResult?.let { res ->
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "${res.statusText} (${res.latencyMs}ms)",
        style = MaterialTheme.typography.labelSmall,
        color = if (res.success) GoogleGreen else GoogleRed,
      )
    }
  }
}

@Composable
private fun SettingsSectionCard(
  title: String,
  subtitle: String,
  borderColors: List<Color>,
  content: @Composable () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(22.dp),
    color = SurfaceDark.copy(alpha = 0.94f),
    border = BorderStroke(1.1.dp, Brush.linearGradient(borderColors.map { it.copy(alpha = 0.6f) })),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = TextPrimary,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = TextMuted,
        )
      }
      content()
    }
  }
}

@Composable
private fun SettingsActionRow(
  icon: ImageVector,
  iconTint: Color,
  title: String,
  subtitle: String,
  statusLabel: String,
  statusColor: Color,
  onClick: () -> Unit,
  testTag: String,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(14.dp))
        .background(SurfaceElevated.copy(alpha = 0.72f))
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 11.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier =
        Modifier.size(36.dp)
          .clip(CircleShape)
          .background(iconTint.copy(alpha = 0.14f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = iconTint,
        modifier = Modifier.size(19.dp),
      )
    }

    Spacer(modifier = Modifier.width(12.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        color = TextPrimary,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
      )
    }

    Spacer(modifier = Modifier.width(8.dp))

    Box(
      modifier =
        Modifier.clip(RoundedCornerShape(50))
          .background(statusColor.copy(alpha = 0.15f))
          .border(0.8.dp, statusColor.copy(alpha = 0.5f), RoundedCornerShape(50))
          .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
      Text(
        text = statusLabel,
        style = MaterialTheme.typography.labelSmall,
        color = statusColor,
      )
    }

    Spacer(modifier = Modifier.width(4.dp))
    Icon(
      imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
      contentDescription = null,
      tint = TextMuted,
      modifier = Modifier.size(18.dp),
    )
  }
}

@Composable
private fun PrivacyDisclosureRow(
  icon: ImageVector,
  title: String,
  body: String,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(SurfaceElevated.copy(alpha = 0.50f))
        .padding(12.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = NeonCyan,
      modifier = Modifier.size(18.dp).padding(top = 2.dp),
    )
    Spacer(modifier = Modifier.width(10.dp))
    Column {
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = TextPrimary,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = body,
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
      )
    }
  }
}

@Composable
private fun InfoKeyValueRow(
  label: String,
  value: String,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(SurfaceElevated.copy(alpha = 0.55f))
        .padding(horizontal = 12.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
        imageVector = Icons.Outlined.Info,
        contentDescription = null,
        tint = TextMuted,
        modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(text = label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
    Spacer(modifier = Modifier.width(10.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
      color = TextPrimary,
    )
  }
}

private fun queryTotalRamMb(context: Context): Long {
  return runCatching {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(memInfo)
    memInfo.totalMem / (1024L * 1024L)
  }.getOrDefault(0L)
}
