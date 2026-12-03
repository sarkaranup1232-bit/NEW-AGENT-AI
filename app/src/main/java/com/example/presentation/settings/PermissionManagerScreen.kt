package com.example.presentation.settings

import android.app.Activity
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.security.PermissionGrantStatus
import com.example.security.PermissionManager
import com.example.security.RuntimePermissionItem
import com.example.security.RuntimePermissionType
import com.example.security.ServiceStatusManager
import com.example.services.live.ScreenCaptureForegroundService
import com.example.ui.theme.AmoledBackground
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun PermissionManagerScreen(
  permissionManager: PermissionManager,
  serviceStatusManager: ServiceStatusManager,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val context = LocalContext.current
  val activity = context as? Activity
  val lifecycleOwner = LocalLifecycleOwner.current
  val snapshot by permissionManager.snapshot.collectAsStateWithLifecycle()
  val isScreenShareActive by ScreenCaptureForegroundService.isRunning.collectAsStateWithLifecycle()

  var pendingPermissionType by remember { mutableStateOf<RuntimePermissionType?>(null) }

  fun refreshAll() {
    permissionManager.refresh(activity)
    serviceStatusManager.refresh()
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        refreshAll()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    refreshAll()
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val runtimeLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
      val type = pendingPermissionType
      if (type != null) {
        permissionManager.markRequested(type.manifestPermission, activity)
        permissionManager.setActionMessage(
          if (granted) "${type.title} granted"
          else "${type.title} denied — you can retry or open App Settings",
        )
      }
      pendingPermissionType = null
      refreshAll()
    }

  val settingsActivityLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
    ) {
      refreshAll()
    }

  val defaultAssistantLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
      refreshAll()
      val held = permissionManager.isDefaultAssistantRoleHeld()
      permissionManager.setActionMessage(
        if (held) "MOUSOMI AI confirmed as Default Assistant"
        else if (result.resultCode == Activity.RESULT_CANCELED) "Default Assistant role was not granted"
        else "Check Android Default Assistant status",
      )
    }

  val mediaProjectionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
      if (result.resultCode == Activity.RESULT_OK && result.data != null) {
        ScreenCaptureForegroundService.start(context, result.resultCode, result.data!!)
        permissionManager.setActionMessage("Screen capture consent granted — foreground service started")
      } else {
        permissionManager.setActionMessage("Screen capture consent declined")
      }
      refreshAll()
    }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(AmoledBackground)
        .windowInsetsPadding(WindowInsets.statusBars)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .testTag("permission_manager_screen"),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(modifier = Modifier.fillMaxSize().widthIn(max = 600.dp)) {
      // Top Bar
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onBack,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("permission_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Back",
              tint = TextPrimary,
            )
          }
          Spacer(modifier = Modifier.width(6.dp))
          Column {
            Text(
              text = "Permission Manager",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              color = TextPrimary,
            )
            Text(
              text = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
              style = MaterialTheme.typography.labelSmall,
              color = NeonCyan,
            )
          }
        }

        IconButton(
          onClick = { refreshAll() },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("permission_refresh_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = "Refresh permission status",
            tint = TextSecondary,
          )
        }
      }

      Column(
        modifier =
          Modifier.weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        snapshot.lastActionMessage?.let { msg ->
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = SurfaceElevated,
            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().testTag("permission_action_banner"),
          ) {
            Text(
              text = msg,
              style = MaterialTheme.typography.bodySmall,
              color = TextPrimary,
              modifier = Modifier.padding(12.dp),
            )
          }
        }

        SectionHeading("Runtime Permissions")

        snapshot.runtimePermissions.forEach { item ->
          RuntimePermissionCard(
            item = item,
            onToggleFeatureOptIn = { enabled ->
              permissionManager.setFeatureOptIn(item.type, enabled)
            },
            onRequestPermission = {
              pendingPermissionType = item.type
              runtimeLauncher.launch(item.type.manifestPermission)
            },
            onOpenAppSettings = {
              val intent =
                if (item.type == RuntimePermissionType.POST_NOTIFICATIONS) {
                  permissionManager.createNotificationSettingsIntent()
                } else {
                  permissionManager.createAppDetailsSettingsIntent()
                }
              runCatching { settingsActivityLauncher.launch(intent) }
            },
          )
        }

        SectionHeading("System & Special Flows")

        // Floating Window Permission (SYSTEM_ALERT_WINDOW)
        SpecialPermissionCard(
          name = "Floating Window (SYSTEM_ALERT_WINDOW)",
          isRequired = false,
          explanation = "Allows displaying the Floating Assistant Bubble and optional floating controls over other apps.",
          whyNeeded = "Only needed for the optional floating bubble. Ordinary Chatbot usage works without it.",
          statusLabel = if (snapshot.special.canDrawOverlays) "Granted" else "Not Granted",
          statusPositive = snapshot.special.canDrawOverlays,
          primaryActionLabel =
            if (snapshot.special.canDrawOverlays) "Manage Overlay Settings" else "Open Overlay Settings",
          onPrimaryAction = {
            runCatching {
              settingsActivityLauncher.launch(permissionManager.createOverlaySettingsIntent())
            }.onFailure {
              permissionManager.setActionMessage("Overlay settings unavailable on this device")
            }
          },
          testTag = "perm_card_overlay",
        )

        // Default Assistant Role (RoleManager.ROLE_ASSISTANT)
        SpecialPermissionCard(
          name = "Default Assistant (RoleManager.ROLE_ASSISTANT)",
          isRequired = false,
          explanation =
            snapshot.special.defaultAssistantEligibilityNote.ifBlank {
              "Registers MOUSOMI AI with Android's system assistant gesture and VoiceInteractionService."
            },
          whyNeeded = "Optional — renders MOUSOMI AI's compact assistant sheet without closing your current app.",
          statusLabel =
            when {
              snapshot.special.isDefaultAssistantHeld -> "Default Assistant"
              snapshot.special.isDefaultAssistantAvailable -> "Not Default"
              else -> "Unavailable"
            },
          statusPositive = snapshot.special.isDefaultAssistantHeld,
          primaryActionLabel =
            if (snapshot.special.isDefaultAssistantHeld) "Voice Input Settings"
            else "Set as Default Assistant",
          onPrimaryAction = {
            val roleIntent =
              if (!snapshot.special.isDefaultAssistantHeld) {
                permissionManager.createDefaultAssistantRoleIntent()
              } else {
                null
              }
            val targetIntent = roleIntent ?: permissionManager.createDefaultAssistantFallbackSettingsIntent()
            runCatching { defaultAssistantLauncher.launch(targetIntent) }
              .onFailure {
                runCatching {
                  settingsActivityLauncher.launch(
                    permissionManager.createDefaultAssistantFallbackSettingsIntent(),
                  )
                }
              }
          },
          testTag = "perm_card_default_assistant",
        )

        // Battery Optimization Guidance & System Settings Link
        SpecialPermissionCard(
          name = "Battery Optimization (Background Reliability)",
          isRequired = false,
          explanation =
            "Android checks whether MOUSOMI AI is unrestricted by Doze/battery optimization. OEMs never allow automatic bypass; you can review it in system settings.",
          whyNeeded = "Helps prevent Android or OEM battery savers from stopping active Floating Overlay or Live Voice sessions.",
          statusLabel =
            if (snapshot.special.isBatteryOptimizationIgnored) "Unrestricted" else "Battery Optimized",
          statusPositive = snapshot.special.isBatteryOptimizationIgnored,
          primaryActionLabel = "Open Battery Optimization Settings",
          onPrimaryAction = {
            runCatching {
              settingsActivityLauncher.launch(permissionManager.createBatteryOptimizationSettingsIntent())
            }.onFailure {
              runCatching {
                settingsActivityLauncher.launch(permissionManager.createAppDetailsSettingsIntent())
              }
            }
          },
          testTag = "perm_card_battery_optimization",
        )

        // Accessibility Service (AssistantAccessibilityService)
        SpecialPermissionCard(
          name = "Accessibility Service (AssistantAccessibilityService)",
          isRequired = false,
          explanation = "User-activated accessibility service scaffold. Strictly no background collection of unrelated screen content.",
          whyNeeded = "Optional — requires manual user activation in Android Accessibility Settings.",
          statusLabel = if (snapshot.special.isAccessibilityEnabled) "Enabled" else "Disabled",
          statusPositive = snapshot.special.isAccessibilityEnabled,
          primaryActionLabel = "Open Accessibility Settings",
          onPrimaryAction = {
            runCatching {
              settingsActivityLauncher.launch(permissionManager.createAccessibilitySettingsIntent())
            }
          },
          testTag = "perm_card_accessibility",
        )

        // MediaProjection Screen Capture
        SpecialPermissionCard(
          name = "Screen Capture (MediaProjection)",
          isRequired = false,
          explanation = "Grants single-session screen projection permission via Android's system consent dialog. Never starts automatically.",
          whyNeeded = "Required only when you tap 'Share screen with Mousomi Live'.",
          statusLabel = if (isScreenShareActive) "Active Session" else "Requires Consent",
          statusPositive = isScreenShareActive,
          primaryActionLabel =
            if (isScreenShareActive) "Stop Screen Share" else "Start Screen Share",
          onPrimaryAction = {
            if (isScreenShareActive) {
              ScreenCaptureForegroundService.stop(context)
              permissionManager.setActionMessage("Screen share foreground service stopped")
              refreshAll()
            } else {
              val intent = permissionManager.createMediaProjectionConsentIntent()
              if (intent != null) {
                mediaProjectionLauncher.launch(intent)
              } else {
                permissionManager.setActionMessage("MediaProjectionManager unavailable")
              }
            }
          },
          testTag = "perm_card_mediaprojection",
        )

        SectionHeading("Install-Time Manifest Permissions")

        Surface(
          shape = RoundedCornerShape(18.dp),
          color = SurfaceDark,
          border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth().testTag("perm_card_manifest_network"),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "INTERNET & ACCESS_NETWORK_STATE",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
              )
              StatusBadge(
                label =
                  if (snapshot.special.internetDeclared && snapshot.special.networkStateDeclared) "Declared"
                  else "Missing",
                positive = snapshot.special.internetDeclared && snapshot.special.networkStateDeclared,
              )
            }
            Text(
              text = "Install-time manifest permissions for future network & connectivity checks. Android grants these without runtime dialogs.",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
            )
          }
        }

        Spacer(modifier = Modifier.height(14.dp))
      }
    }
  }
}

@Composable
private fun RuntimePermissionCard(
  item: RuntimePermissionItem,
  onToggleFeatureOptIn: (Boolean) -> Unit,
  onRequestPermission: () -> Unit,
  onOpenAppSettings: () -> Unit,
) {
  val type = item.type
  val isOptionalToggleable =
    type == RuntimePermissionType.READ_CONTACTS ||
      type == RuntimePermissionType.READ_CALENDAR ||
      type == RuntimePermissionType.BLUETOOTH_CONNECT

  val isPositive =
    item.status == PermissionGrantStatus.GRANTED ||
      item.status == PermissionGrantStatus.NOT_REQUIRED_ON_API

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = SurfaceDark.copy(alpha = 0.95f),
    border =
      BorderStroke(
        1.1.dp,
        if (isPositive) NeonCyan.copy(alpha = 0.50f) else RoyalViolet.copy(alpha = 0.55f),
      ),
    modifier = Modifier.fillMaxWidth().testTag("perm_card_${type.name.lowercase()}"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = type.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = TextPrimary,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RequirementPill(isRequired = type.isRequired)
            StatusBadge(label = item.status.label, positive = isPositive)
          }
        }
      }

      Text(text = type.explanation, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
      Text(
        text = "Why MOUSOMI AI needs it: ${type.whyNeeded}",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
      )

      if (isOptionalToggleable) {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(SurfaceElevated.copy(alpha = 0.7f))
              .padding(horizontal = 12.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Enable optional feature integration",
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
          )
          Switch(
            checked = item.featureOptInEnabled,
            onCheckedChange = onToggleFeatureOptIn,
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = AmoledBackground,
                checkedTrackColor = NeonCyan,
              ),
            modifier = Modifier.testTag("perm_optin_${type.name.lowercase()}"),
          )
        }
      }

      if (!isPositive) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          val canRequest = !isOptionalToggleable || item.featureOptInEnabled
          if (item.status == PermissionGrantStatus.DENIED) {
            Button(
              onClick = onRequestPermission,
              enabled = canRequest,
              shape = RoundedCornerShape(50),
              colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
              modifier = Modifier.weight(1f).height(44.dp).testTag("perm_enable_${type.name.lowercase()}"),
            ) {
              Text(
                text = if (canRequest) "Enable" else "Enable Feature Toggle First",
                style = MaterialTheme.typography.labelMedium,
              )
            }
          }
          OutlinedButton(
            onClick = onOpenAppSettings,
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.65f)),
            modifier =
              Modifier.weight(1f).height(44.dp).testTag("perm_settings_${type.name.lowercase()}"),
          ) {
            Text(
              text = "Open Settings",
              style = MaterialTheme.typography.labelMedium,
              color = TextPrimary,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SpecialPermissionCard(
  name: String,
  isRequired: Boolean,
  explanation: String,
  whyNeeded: String,
  statusLabel: String,
  statusPositive: Boolean,
  primaryActionLabel: String,
  onPrimaryAction: () -> Unit,
  testTag: String,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = SurfaceDark.copy(alpha = 0.95f),
    border =
      BorderStroke(
        1.1.dp,
        if (statusPositive) NeonCyan.copy(alpha = 0.55f) else NeonMagenta.copy(alpha = 0.45f),
      ),
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        text = name,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        color = TextPrimary,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        RequirementPill(isRequired = isRequired)
        StatusBadge(label = statusLabel, positive = statusPositive)
      }
      Text(text = explanation, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
      Text(
        text = "Why MOUSOMI AI needs it: $whyNeeded",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
      )
      Button(
        onClick = onPrimaryAction,
        shape = RoundedCornerShape(50),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = if (statusPositive) SurfaceElevated else RoyalViolet,
            contentColor = TextPrimary,
          ),
        border = BorderStroke(1.dp, Brush.horizontalGradient(listOf(NeonCyan, NeonMagenta))),
        modifier = Modifier.fillMaxWidth().height(44.dp).testTag("${testTag}_action"),
      ) {
        Text(text = primaryActionLabel, style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

@Composable
private fun SectionHeading(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
    color = NeonCyan,
    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
  )
}

@Composable
private fun RequirementPill(isRequired: Boolean) {
  val color = if (isRequired) GoldAccent else TextSecondary
  Box(
    modifier =
      Modifier.clip(RoundedCornerShape(50))
        .background(color.copy(alpha = 0.14f))
        .border(0.8.dp, color.copy(alpha = 0.45f), RoundedCornerShape(50))
        .padding(horizontal = 8.dp, vertical = 2.dp),
  ) {
    Text(
      text = if (isRequired) "Required" else "Optional",
      style = MaterialTheme.typography.labelSmall,
      color = color,
    )
  }
}

@Composable
private fun StatusBadge(
  label: String,
  positive: Boolean,
) {
  val color = if (positive) NeonCyan else NeonMagenta
  Box(
    modifier =
      Modifier.clip(RoundedCornerShape(50))
        .background(color.copy(alpha = 0.15f))
        .border(0.8.dp, color.copy(alpha = 0.5f), RoundedCornerShape(50))
        .padding(horizontal = 8.dp, vertical = 2.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = color,
    )
  }
}
