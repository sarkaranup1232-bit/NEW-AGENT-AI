package com.example.security

import android.content.Context
import android.os.Build
import com.example.services.accessibility.AssistantAccessibilityService
import com.example.services.assistant.AssistantVoiceInteractionService
import com.example.services.assistant.AssistantVoiceInteractionSession
import com.example.services.audio.AudioSessionManager
import com.example.services.live.LiveAssistantForegroundService
import com.example.services.live.ScreenCaptureForegroundService
import com.example.services.overlay.FloatingAssistantOverlayService
import com.example.services.reminders.ReminderWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ServiceStatus(val label: String) {
  READY("Ready"),
  ENABLED("Enabled"),
  DISABLED("Disabled"),
  PERMISSION_REQUIRED("Permission Required"),
  NOT_IMPLEMENTED("Not Implemented"),
  UNSUPPORTED("Unsupported"),
}

enum class ServiceActionType {
  NONE,
  REQUEST_DEFAULT_ASSISTANT,
  START_OR_STOP_MIC_SERVICE,
  START_OR_STOP_SCREEN_SHARE,
  OPEN_ACCESSIBILITY_SETTINGS,
  START_OR_STOP_OVERLAY_OR_SETTINGS,
  SCHEDULE_OR_CANCEL_REMINDER,
  OPEN_PERMISSIONS_DASHBOARD,
}

data class ServiceComponentInfo(
  val id: String,
  val name: String,
  val purpose: String,
  val status: ServiceStatus,
  val permissionDependency: String,
  val availabilityNote: String,
  val actionLabel: String?,
  val actionType: ServiceActionType,
)

class ServiceStatusManager(
  private val context: Context,
  private val permissionManager: PermissionManager,
  private val audioSessionManager: AudioSessionManager,
) {
  private val _services = MutableStateFlow<List<ServiceComponentInfo>>(emptyList())
  val services: StateFlow<List<ServiceComponentInfo>> = _services.asStateFlow()

  init {
    refresh()
    ReminderWorker.syncPendingWorkAsync(context) { refresh() }
  }

  fun refresh() {
    permissionManager.refresh()
    val perms = permissionManager.snapshot.value

    val micGranted =
      perms.statusOf(RuntimePermissionType.RECORD_AUDIO) == PermissionGrantStatus.GRANTED
    val notifOk =
      perms.statusOf(RuntimePermissionType.POST_NOTIFICATIONS).let {
        it == PermissionGrantStatus.GRANTED || it == PermissionGrantStatus.NOT_REQUIRED_ON_API
      }
    val overlayGranted = perms.special.canDrawOverlays
    val assistantAvailable = perms.special.isDefaultAssistantAvailable
    val assistantHeld = perms.special.isDefaultAssistantHeld
    val accessibilityEnabled =
      perms.special.isAccessibilityEnabled || AssistantAccessibilityService.isConnected.value
    val micServiceRunning = LiveAssistantForegroundService.isRunning.value
    val screenShareRunning = ScreenCaptureForegroundService.isRunning.value
    val overlayRunning = FloatingAssistantOverlayService.isRunning.value
    val reminderPending = ReminderWorker.hasPendingWork(context)

    val list =
      listOf(
        // 1. AssistantVoiceInteractionService
        ServiceComponentInfo(
          id = "voice_interaction_service",
          name = "AssistantVoiceInteractionService",
          purpose = "System voice interaction host when MOUSOMI AI is set as the device Default Assistant.",
          status =
            when {
              !assistantAvailable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                ServiceStatus.UNSUPPORTED
              assistantHeld && AssistantVoiceInteractionService.isServiceReady.value ->
                ServiceStatus.ENABLED
              assistantHeld -> ServiceStatus.READY
              else -> ServiceStatus.DISABLED
            },
          permissionDependency = "BIND_VOICE_INTERACTION + Default Assistant Role",
          availabilityNote = perms.special.defaultAssistantEligibilityNote,
          actionLabel = if (assistantHeld) null else "Set Default",
          actionType =
            if (assistantHeld) ServiceActionType.NONE
            else ServiceActionType.REQUEST_DEFAULT_ASSISTANT,
        ),
        // 2. AssistantVoiceInteractionSessionService
        ServiceComponentInfo(
          id = "voice_interaction_session_service",
          name = "AssistantVoiceInteractionSessionService",
          purpose = "Renders MOUSOMI AI's compact Gemini-style assistant overlay sheet over the current screen.",
          status =
            when {
              !assistantAvailable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                ServiceStatus.UNSUPPORTED
              AssistantVoiceInteractionSession.isSessionActive.value -> ServiceStatus.ENABLED
              assistantHeld -> ServiceStatus.READY
              else -> ServiceStatus.DISABLED
            },
          permissionDependency = "Default Assistant Role (BIND_VOICE_INTERACTION)",
          availabilityNote =
            if (assistantHeld) "Ready to render compact assistant overlay when triggered."
            else "Requires Default Assistant role activation.",
          actionLabel = if (assistantHeld) null else "Request Role",
          actionType =
            if (assistantHeld) ServiceActionType.NONE
            else ServiceActionType.REQUEST_DEFAULT_ASSISTANT,
        ),
        // 3. LiveAssistantForegroundService
        ServiceComponentInfo(
          id = "live_assistant_fgs",
          name = "LiveAssistantForegroundService",
          purpose = "Dedicated microphone foreground service (foregroundServiceType=\"microphone\").",
          status =
            when {
              micServiceRunning -> ServiceStatus.ENABLED
              !micGranted || !notifOk -> ServiceStatus.PERMISSION_REQUIRED
              else -> ServiceStatus.READY
            },
          permissionDependency =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              "RECORD_AUDIO + POST_NOTIFICATIONS + FOREGROUND_SERVICE_MICROPHONE"
            } else {
              "RECORD_AUDIO + FOREGROUND_SERVICE_MICROPHONE"
            },
          availabilityNote =
            when {
              micServiceRunning -> "Foreground microphone session active."
              !micGranted -> "Microphone permission required before starting."
              !notifOk -> "Notification permission required on Android 13+."
              else -> "Ready for user-started Live Voice input (TTS excluded in current phase)."
            },
          actionLabel =
            when {
              micServiceRunning -> "Stop Service"
              !micGranted || !notifOk -> "Grant Permissions"
              else -> "Start Test"
            },
          actionType =
            if (!micGranted || !notifOk) ServiceActionType.OPEN_PERMISSIONS_DASHBOARD
            else ServiceActionType.START_OR_STOP_MIC_SERVICE,
        ),
        // 4. ScreenCaptureForegroundService
        ServiceComponentInfo(
          id = "screen_capture_fgs",
          name = "ScreenCaptureForegroundService",
          purpose = "Dedicated MediaProjection foreground service (foregroundServiceType=\"mediaProjection\").",
          status =
            when {
              screenShareRunning -> ServiceStatus.ENABLED
              !notifOk -> ServiceStatus.PERMISSION_REQUIRED
              else -> ServiceStatus.READY
            },
          permissionDependency = "Per-session MediaProjection system consent + FOREGROUND_SERVICE_MEDIA_PROJECTION",
          availabilityNote =
            if (screenShareRunning) {
              "User-approved screen projection session active (frames & region crop available)."
            } else {
              "Idle. Starts only on explicit 'Share screen with Mousomi Live' consent."
            },
          actionLabel =
            when {
              screenShareRunning -> "Stop Share"
              !notifOk -> "Grant Notifications"
              else -> "Start Share"
            },
          actionType =
            if (!notifOk) ServiceActionType.OPEN_PERMISSIONS_DASHBOARD
            else ServiceActionType.START_OR_STOP_SCREEN_SHARE,
        ),
        // 5. AssistantAccessibilityService
        ServiceComponentInfo(
          id = "accessibility_service",
          name = "AssistantAccessibilityService",
          purpose = "Optional user-activated assistant helper; strictly no background screen harvesting.",
          status = if (accessibilityEnabled) ServiceStatus.ENABLED else ServiceStatus.DISABLED,
          permissionDependency = "User manual activation in Android Accessibility Settings",
          availabilityNote =
            if (accessibilityEnabled) {
              "Connected & enabled by user."
            } else {
              "Disabled. Must be manually enabled by user in system Accessibility Settings."
            },
          actionLabel = "Accessibility Settings",
          actionType = ServiceActionType.OPEN_ACCESSIBILITY_SETTINGS,
        ),
        // 6. FloatingAssistantOverlayService
        ServiceComponentInfo(
          id = "floating_overlay_service",
          name = "FloatingAssistantOverlayService",
          purpose = "Floating bubble that expands into MOUSOMI AI's compact assistant overlay over other apps.",
          status =
            when {
              overlayRunning -> ServiceStatus.ENABLED
              !overlayGranted -> ServiceStatus.PERMISSION_REQUIRED
              else -> ServiceStatus.READY
            },
          permissionDependency = "SYSTEM_ALERT_WINDOW + FOREGROUND_SERVICE_SPECIAL_USE",
          availabilityNote =
            when {
              overlayRunning -> "Floating assistant overlay active over apps."
              !overlayGranted -> "Overlay permission (Display over other apps) required."
              else -> "Overlay permission granted; tap Show Bubble to launch compact assistant overlay."
            },
          actionLabel =
            when {
              overlayRunning -> "Stop Overlay"
              !overlayGranted -> "Overlay Settings"
              else -> "Show Bubble"
            },
          actionType = ServiceActionType.START_OR_STOP_OVERLAY_OR_SETTINGS,
        ),
        // 7. ReminderWorker
        ServiceComponentInfo(
          id = "reminder_worker",
          name = "ReminderWorker",
          purpose = "WorkManager background worker for deferrable reminder tasks (never used for live voice).",
          status = if (reminderPending) ServiceStatus.ENABLED else ServiceStatus.READY,
          permissionDependency =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              "WorkManager + optional POST_NOTIFICATIONS"
            } else {
              "WorkManager (no runtime permission required)"
            },
          availabilityNote =
            if (reminderPending) {
              "Deferrable reminder check currently enqueued in WorkManager."
            } else {
              "WorkManager scheduler ready for Slot 1 reminders."
            },
          actionLabel = if (reminderPending) "Cancel Job" else "Queue Check",
          actionType = ServiceActionType.SCHEDULE_OR_CANCEL_REMINDER,
        ),
        // 8. AudioSessionManager
        ServiceComponentInfo(
          id = "audio_session_manager",
          name = "AudioSessionManager",
          purpose = "Audio focus and speaker/Bluetooth output routing controller.",
          status =
            if (micGranted) ServiceStatus.READY else ServiceStatus.PERMISSION_REQUIRED,
          permissionDependency = "RECORD_AUDIO (optional BLUETOOTH_CONNECT on Android 12+)",
          availabilityNote =
            if (micGranted) {
              val btText =
                if (audioSessionManager.isBluetoothRoutingAvailable()) "Bluetooth audio detected"
                else "Speaker/Earpiece routing ready"
              "$btText. Audio focus & mic session controller ready."
            } else {
              "Microphone permission required before starting voice audio sessions."
            },
          actionLabel = if (micGranted) null else "Grant Microphone",
          actionType =
            if (micGranted) ServiceActionType.NONE
            else ServiceActionType.OPEN_PERMISSIONS_DASHBOARD,
        ),
      )

    _services.value = list
  }
}
