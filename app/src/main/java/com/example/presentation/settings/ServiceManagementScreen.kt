package com.example.presentation.settings

import android.app.Activity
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.security.PermissionManager
import com.example.security.ServiceActionType
import com.example.security.ServiceComponentInfo
import com.example.security.ServiceStatus
import com.example.security.ServiceStatusManager
import com.example.services.live.LiveAssistantForegroundService
import com.example.services.live.ScreenCaptureForegroundService
import com.example.services.overlay.FloatingAssistantOverlayService
import com.example.services.reminders.ReminderWorker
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
fun ServiceManagementScreen(
  permissionManager: PermissionManager,
  serviceStatusManager: ServiceStatusManager,
  onOpenPermissionManager: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val context = LocalContext.current
  val activity = context as? Activity
  val lifecycleOwner = LocalLifecycleOwner.current
  val services by serviceStatusManager.services.collectAsStateWithLifecycle()

  var noticeMessage by remember { mutableStateOf<String?>(null) }

  fun refreshServices() {
    permissionManager.refresh(activity)
    serviceStatusManager.refresh()
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        refreshServices()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    refreshServices()
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val settingsLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
    ) {
      refreshServices()
    }

  val mediaProjectionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
      if (result.resultCode == Activity.RESULT_OK && result.data != null) {
        ScreenCaptureForegroundService.start(context, result.resultCode, result.data!!)
        noticeMessage = "ScreenCaptureForegroundService started"
      } else {
        noticeMessage = "Screen capture consent cancelled"
      }
      refreshServices()
    }

  fun handleServiceAction(service: ServiceComponentInfo) {
    when (service.actionType) {
      ServiceActionType.NONE -> Unit
      ServiceActionType.OPEN_PERMISSIONS_DASHBOARD -> onOpenPermissionManager()
      ServiceActionType.REQUEST_DEFAULT_ASSISTANT -> {
        val intent =
          permissionManager.createDefaultAssistantRoleIntent()
            ?: permissionManager.createDefaultAssistantFallbackSettingsIntent()
        runCatching { settingsLauncher.launch(intent) }
          .onFailure { onOpenPermissionManager() }
      }
      ServiceActionType.START_OR_STOP_MIC_SERVICE -> {
        if (LiveAssistantForegroundService.isRunning.value) {
          LiveAssistantForegroundService.stop(context)
          noticeMessage = "LiveAssistantForegroundService stopped"
        } else {
          LiveAssistantForegroundService.start(context)
          noticeMessage = "LiveAssistantForegroundService started"
        }
        refreshServices()
      }
      ServiceActionType.START_OR_STOP_SCREEN_SHARE -> {
        if (ScreenCaptureForegroundService.isRunning.value) {
          ScreenCaptureForegroundService.stop(context)
          noticeMessage = "ScreenCaptureForegroundService stopped"
          refreshServices()
        } else {
          val intent = permissionManager.createMediaProjectionConsentIntent()
          if (intent != null) {
            mediaProjectionLauncher.launch(intent)
          } else {
            noticeMessage = "MediaProjection unavailable"
          }
        }
      }
      ServiceActionType.OPEN_ACCESSIBILITY_SETTINGS -> {
        runCatching {
          settingsLauncher.launch(permissionManager.createAccessibilitySettingsIntent())
        }
      }
      ServiceActionType.START_OR_STOP_OVERLAY_OR_SETTINGS -> {
        when {
          FloatingAssistantOverlayService.isRunning.value -> {
            FloatingAssistantOverlayService.stop(context)
            noticeMessage = "FloatingAssistantOverlayService stopped"
            refreshServices()
          }
          permissionManager.checkOverlayPermission() -> {
            FloatingAssistantOverlayService.start(context)
            noticeMessage = "FloatingAssistantOverlayService started"
            refreshServices()
          }
          else -> {
            runCatching {
              settingsLauncher.launch(permissionManager.createOverlaySettingsIntent())
            }
          }
        }
      }
      ServiceActionType.SCHEDULE_OR_CANCEL_REMINDER -> {
        if (ReminderWorker.hasPendingWork(context)) {
          ReminderWorker.cancelScheduled(context)
          noticeMessage = "Cancelled scheduled ReminderWorker check"
        } else {
          ReminderWorker.scheduleSampleCheck(context)
          noticeMessage = "Queued deferrable ReminderWorker task via WorkManager"
        }
        refreshServices()
      }
    }
  }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(AmoledBackground)
        .windowInsetsPadding(WindowInsets.statusBars)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .testTag("service_management_screen"),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(modifier = Modifier.fillMaxSize().widthIn(max = 600.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onBack,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("service_back_button"),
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
              text = "Service Management",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              color = TextPrimary,
            )
            Text(
              text = "Truthful status of all 8 background & system services",
              style = MaterialTheme.typography.labelSmall,
              color = NeonCyan,
            )
          }
        }

        IconButton(
          onClick = { refreshServices() },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("service_refresh_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = "Refresh services",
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
        noticeMessage?.let { msg ->
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = SurfaceElevated,
            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = msg,
              style = MaterialTheme.typography.bodySmall,
              color = TextPrimary,
              modifier = Modifier.padding(12.dp),
            )
          }
        }

        services.forEach { service ->
          ServiceRowCard(
            service = service,
            onActionClick = { handleServiceAction(service) },
          )
        }

        Spacer(modifier = Modifier.height(14.dp))
      }
    }
  }
}

@Composable
private fun ServiceRowCard(
  service: ServiceComponentInfo,
  onActionClick: () -> Unit,
) {
  val statusColor =
    when (service.status) {
      ServiceStatus.ENABLED -> NeonCyan
      ServiceStatus.READY -> ElectricBlue
      ServiceStatus.PERMISSION_REQUIRED -> GoldAccent
      ServiceStatus.DISABLED -> TextSecondary
      ServiceStatus.NOT_IMPLEMENTED -> NeonPurple
      ServiceStatus.UNSUPPORTED -> TextMuted
    }

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = SurfaceDark.copy(alpha = 0.95f),
    border = BorderStroke(1.1.dp, statusColor.copy(alpha = 0.55f)),
    modifier = Modifier.fillMaxWidth().testTag("service_card_${service.id}"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = service.name,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = TextPrimary,
          modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
          modifier =
            Modifier.clip(RoundedCornerShape(50))
              .background(statusColor.copy(alpha = 0.16f))
              .border(0.8.dp, statusColor.copy(alpha = 0.55f), RoundedCornerShape(50))
              .padding(horizontal = 9.dp, vertical = 3.dp),
        ) {
          Text(
            text = service.status.label,
            style = MaterialTheme.typography.labelSmall,
            color = statusColor,
          )
        }
      }

      Text(text = service.purpose, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
      Text(
        text = "Dependency: ${service.permissionDependency}",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
      )
      Text(
        text = "Availability: ${service.availabilityNote}",
        style = MaterialTheme.typography.bodySmall,
        color = TextMuted,
      )

      service.actionLabel?.let { actionText ->
        Spacer(modifier = Modifier.height(4.dp))
        Button(
          onClick = onActionClick,
          shape = RoundedCornerShape(50),
          colors =
            ButtonDefaults.buttonColors(
              containerColor =
                if (service.status == ServiceStatus.ENABLED) SurfaceElevated else RoyalViolet,
              contentColor = TextPrimary,
            ),
          border = BorderStroke(1.dp, Brush.horizontalGradient(listOf(NeonCyan, NeonMagenta))),
          modifier = Modifier.fillMaxWidth().height(42.dp).testTag("service_action_${service.id}"),
        ) {
          Text(text = actionText, style = MaterialTheme.typography.labelLarge)
        }
      }
    }
  }
}
