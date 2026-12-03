package com.example.domain.tools

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.data.local.AttachmentStorage
import com.example.data.model.AssistantToolId
import com.example.data.model.PendingConfirmationRequest
import com.example.data.model.ToolExecutionResult
import com.example.security.PermissionManager
import com.example.services.live.LiveAssistantForegroundService
import com.example.services.live.ScreenCaptureForegroundService
import com.example.services.overlay.FloatingAssistantOverlayService
import com.example.services.reminders.ReminderWorker
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ToolDescriptor(
  val id: AssistantToolId,
  val capability: String,
  val requiredPermission: String,
  val requiresConfirmation: Boolean,
)

/**
 * Global safety switch that immediately cancels/stops active assistant audio,
 * screen sharing, floating overlay, and pending confirmation queues.
 */
object GlobalStopController {
  private val _stopEpoch = MutableStateFlow(0L)
  val stopEpoch: StateFlow<Long> = _stopEpoch.asStateFlow()

  private val _lastStopNotice = MutableStateFlow<String?>(null)
  val lastStopNotice: StateFlow<String?> = _lastStopNotice.asStateFlow()

  fun triggerGlobalStopAll(context: Context): String {
    _stopEpoch.value = System.currentTimeMillis()
    runCatching { LiveAssistantForegroundService.stop(context) }
    runCatching { ScreenCaptureForegroundService.stop(context) }
    runCatching { FloatingAssistantOverlayService.stop(context) }
    runCatching { ReminderWorker.cancelScheduled(context) }
    val msg = "Global Stop All triggered: mic, screen share, overlay & pending tasks halted."
    _lastStopNotice.value = msg
    return msg
  }
}

/**
 * Universal Tool Access Gateway enforcing permission checks, input validation,
 * device capability availability, user confirmation for external actions, and structured errors.
 */
class ToolGateway(
  private val context: Context,
  private val permissionManager: PermissionManager,
) {
  private val _pendingConfirmation = MutableStateFlow<PendingConfirmationRequest?>(null)
  val pendingConfirmation: StateFlow<PendingConfirmationRequest?> = _pendingConfirmation.asStateFlow()

  private var pendingActionRunner: (() -> ToolExecutionResult)? = null

  val toolRegistry: List<ToolDescriptor> =
    listOf(
      ToolDescriptor(AssistantToolId.WEB_SEARCH, "Live web & Wikipedia search", "INTERNET", false),
      ToolDescriptor(AssistantToolId.WEBSITE_INSPECT, "Inspect webpage or source snippet", "INTERNET", false),
      ToolDescriptor(AssistantToolId.IMAGE_ANALYZE, "Analyze attached or captured photo", "Zero-permission Photo Picker", false),
      ToolDescriptor(AssistantToolId.SCREEN_ANALYZE, "Understand shared screen frame", "MediaProjection consent", false),
      ToolDescriptor(AssistantToolId.SCREEN_REGION_CAPTURE, "Crop & analyze selected screen area", "MediaProjection consent", false),
      ToolDescriptor(AssistantToolId.CAMERA_CAPTURE, "Capture photo with Visual Lens", "CAMERA", false),
      ToolDescriptor(AssistantToolId.FILE_READ, "Inspect picked document/code file", "Document Picker", false),
      ToolDescriptor(AssistantToolId.OPEN_APP, "Launch installed app by name/package", "User Confirmation", true),
      ToolDescriptor(AssistantToolId.SET_ALARM, "Prepare Android Clock alarm", "User Confirmation", true),
      ToolDescriptor(AssistantToolId.SCHEDULE_REMINDER, "Schedule WorkManager reminder", "POST_NOTIFICATIONS", false),
      ToolDescriptor(AssistantToolId.CALENDAR_DRAFT, "Open prefilled Calendar event draft", "User Confirmation", true),
      ToolDescriptor(AssistantToolId.DRAFT_MESSAGE, "Open SMS/Email/Share sheet draft", "User Confirmation", true),
      ToolDescriptor(AssistantToolId.CODING_HELPER, "Analyze code, build logs & architecture", "None", false),
      ToolDescriptor(AssistantToolId.OPEN_SETTINGS, "Navigate to specific Android Settings screen", "None", false),
    )

  fun dismissPendingConfirmation() {
    _pendingConfirmation.value = null
    pendingActionRunner = null
  }

  fun approveAndExecutePendingConfirmation(): ToolExecutionResult {
    val runner = pendingActionRunner
    val current = _pendingConfirmation.value
    _pendingConfirmation.value = null
    pendingActionRunner = null
    if (runner == null || current == null) {
      return ToolExecutionResult(
        toolId = AssistantToolId.OPEN_SETTINGS,
        success = false,
        summary = "No pending confirmation action.",
        errorMessage = "Pending confirmation expired.",
      )
    }
    return runner.invoke()
  }

  fun requestOpenApp(appQueryOrPackage: String): ToolExecutionResult {
    val clean = appQueryOrPackage.trim()
    if (clean.isEmpty()) {
      return ToolExecutionResult(
        toolId = AssistantToolId.OPEN_APP,
        success = false,
        summary = "App name is empty.",
        errorMessage = "Specify the app name or package ID to open.",
      )
    }

    val resolvedPackage = resolveInstalledAppPackage(clean)
    if (resolvedPackage == null) {
      return ToolExecutionResult(
        toolId = AssistantToolId.OPEN_APP,
        success = false,
        summary = "App '$clean' not found or not visible on this device.",
        errorMessage = "No launchable activity found for '$clean'.",
      )
    }

    val req =
      PendingConfirmationRequest(
        requestId = UUID.randomUUID().toString(),
        toolId = AssistantToolId.OPEN_APP,
        title = "Open $clean?",
        detail = "Launch Android package '$resolvedPackage'.",
        requiresExternalApp = true,
      )
    pendingActionRunner = {
      val launchIntent = context.packageManager.getLaunchIntentForPackage(resolvedPackage)
      if (launchIntent == null) {
        ToolExecutionResult(AssistantToolId.OPEN_APP, false, "Unable to launch $resolvedPackage")
      } else {
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(launchIntent) }
          .map {
            ToolExecutionResult(AssistantToolId.OPEN_APP, true, "Opened $clean ($resolvedPackage)")
          }
          .getOrElse { err ->
            ToolExecutionResult(
              AssistantToolId.OPEN_APP,
              false,
              "Failed to open $clean",
              errorMessage = err.message,
            )
          }
      }
    }
    _pendingConfirmation.value = req
    return ToolExecutionResult(
      toolId = AssistantToolId.OPEN_APP,
      success = true,
      summary = "Awaiting user confirmation to open $clean",
      requiresConfirmation = req,
    )
  }

  fun requestAlarm(hour: Int, minute: Int, label: String): ToolExecutionResult {
    val safeHour = hour.coerceIn(0, 23)
    val safeMin = minute.coerceIn(0, 59)
    val req =
      PendingConfirmationRequest(
        requestId = UUID.randomUUID().toString(),
        toolId = AssistantToolId.SET_ALARM,
        title = "Set Alarm for %02d:%02d?".format(safeHour, safeMin),
        detail = label.ifBlank { "MOUSOMI AI Alarm" },
        requiresExternalApp = true,
      )
    pendingActionRunner = {
      val intent =
        Intent(AlarmClock.ACTION_SET_ALARM).apply {
          putExtra(AlarmClock.EXTRA_HOUR, safeHour)
          putExtra(AlarmClock.EXTRA_MINUTES, safeMin)
          putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "MOUSOMI AI Alarm" })
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      runCatching { context.startActivity(intent) }
        .map {
          ToolExecutionResult(
            AssistantToolId.SET_ALARM,
            true,
            "Opened Clock app to set %02d:%02d".format(safeHour, safeMin),
          )
        }
        .getOrElse { err ->
          ToolExecutionResult(
            AssistantToolId.SET_ALARM,
            false,
            "No compatible Clock app responded.",
            errorMessage = err.message,
          )
        }
    }
    _pendingConfirmation.value = req
    return ToolExecutionResult(
      toolId = AssistantToolId.SET_ALARM,
      success = true,
      summary = "Confirm alarm setup (%02d:%02d)".format(safeHour, safeMin),
      requiresConfirmation = req,
    )
  }

  fun requestCalendarDraft(title: String, description: String): ToolExecutionResult {
    val cleanTitle = title.trim().ifBlank { "MOUSOMI AI Event" }
    val req =
      PendingConfirmationRequest(
        requestId = UUID.randomUUID().toString(),
        toolId = AssistantToolId.CALENDAR_DRAFT,
        title = "Draft Calendar Event?",
        detail = "Title: $cleanTitle",
        requiresExternalApp = true,
      )
    pendingActionRunner = {
      val intent =
        Intent(Intent.ACTION_INSERT).apply {
          data = CalendarContract.Events.CONTENT_URI
          putExtra(CalendarContract.Events.TITLE, cleanTitle)
          putExtra(CalendarContract.Events.DESCRIPTION, description.trim())
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      runCatching { context.startActivity(intent) }
        .map {
          ToolExecutionResult(AssistantToolId.CALENDAR_DRAFT, true, "Opened Calendar draft for '$cleanTitle'")
        }
        .getOrElse { err ->
          ToolExecutionResult(
            AssistantToolId.CALENDAR_DRAFT,
            false,
            "No Calendar app available.",
            errorMessage = err.message,
          )
        }
    }
    _pendingConfirmation.value = req
    return ToolExecutionResult(
      toolId = AssistantToolId.CALENDAR_DRAFT,
      success = true,
      summary = "Confirm creating calendar event draft",
      requiresConfirmation = req,
    )
  }

  fun requestDraftMessage(recipient: String, body: String): ToolExecutionResult {
    val cleanBody = body.trim()
    if (cleanBody.isEmpty()) {
      return ToolExecutionResult(
        toolId = AssistantToolId.DRAFT_MESSAGE,
        success = false,
        summary = "Message body cannot be empty.",
        errorMessage = "Provide draft message text.",
      )
    }
    val req =
      PendingConfirmationRequest(
        requestId = UUID.randomUUID().toString(),
        toolId = AssistantToolId.DRAFT_MESSAGE,
        title = "Open Message Draft?",
        detail = "Prepares SMS/Share draft (never auto-sends without your tap). Preview: ${cleanBody.take(70)}",
        requiresExternalApp = true,
      )
    pendingActionRunner = {
      val intent =
        if (recipient.isNotBlank()) {
          Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(recipient.trim())}")).apply {
            putExtra("sms_body", cleanBody)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          }
        } else {
          Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, cleanBody)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          }.let { Intent.createChooser(it, "Send draft via").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        }
      runCatching { context.startActivity(intent) }
        .map { ToolExecutionResult(AssistantToolId.DRAFT_MESSAGE, true, "Opened message draft composer") }
        .getOrElse { err ->
          ToolExecutionResult(
            AssistantToolId.DRAFT_MESSAGE,
            false,
            "Unable to open messaging composer.",
            errorMessage = err.message,
          )
        }
    }
    _pendingConfirmation.value = req
    return ToolExecutionResult(
      toolId = AssistantToolId.DRAFT_MESSAGE,
      success = true,
      summary = "Confirm opening message draft",
      requiresConfirmation = req,
    )
  }

  fun scheduleReminder(): ToolExecutionResult {
    ReminderWorker.scheduleSampleCheck(context)
    return ToolExecutionResult(
      toolId = AssistantToolId.SCHEDULE_REMINDER,
      success = true,
      summary = "Scheduled deferrable reminder check via WorkManager.",
    )
  }

  fun openSystemSettings(section: String): ToolExecutionResult {
    val intent =
      when (section.lowercase()) {
        "battery" -> permissionManager.createBatteryOptimizationSettingsIntent()
        "overlay" -> permissionManager.createOverlaySettingsIntent()
        "accessibility" -> permissionManager.createAccessibilitySettingsIntent()
        "assistant" ->
          permissionManager.createDefaultAssistantRoleIntent()
            ?: permissionManager.createDefaultAssistantFallbackSettingsIntent()
        else -> Intent(Settings.ACTION_SETTINGS)
      }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

    return runCatching { context.startActivity(intent) }
      .map { ToolExecutionResult(AssistantToolId.OPEN_SETTINGS, true, "Opened Android Settings ($section)") }
      .getOrElse { err ->
        ToolExecutionResult(
          AssistantToolId.OPEN_SETTINGS,
          false,
          "Could not open settings screen.",
          errorMessage = err.message,
        )
      }
  }

  fun hasCameraPermission(): Boolean {
    return ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
      PackageManager.PERMISSION_GRANTED
  }

  fun resolveInstalledAppPackage(query: String): String? {
    val clean = query.trim()
    if (clean.contains(".") && context.packageManager.getLaunchIntentForPackage(clean) != null) {
      return clean
    }
    val lower = clean.lowercase()
    return KNOWN_PACKAGE_HINTS.entries.firstOrNull { (k, _) -> lower.contains(k) }?.value
      ?.takeIf { pkg -> context.packageManager.getLaunchIntentForPackage(pkg) != null }
  }

  companion object {
    private val KNOWN_PACKAGE_HINTS =
      mapOf(
        "chrome" to "com.android.chrome",
        "youtube" to "com.google.android.youtube",
        "maps" to "com.google.android.apps.maps",
        "gmail" to "com.google.android.gm",
        "calendar" to "com.google.android.calendar",
        "camera" to "com.android.camera",
        "settings" to "com.android.settings",
        "play store" to "com.android.vending",
      )

    /**
     * Crops a normalized screen selection rectangle (0f..1f) from a captured JPEG frame
     * for targeted region visual understanding.
     */
    fun cropNormalizedRegion(
      sourceJpegBytes: ByteArray,
      leftNorm: Float,
      topNorm: Float,
      rightNorm: Float,
      bottomNorm: Float,
    ): ByteArray? {
      val bmp = BitmapFactory.decodeByteArray(sourceJpegBytes, 0, sourceJpegBytes.size) ?: return null
      return try {
        val l = (minOf(leftNorm, rightNorm).coerceIn(0f, 0.95f) * bmp.width).toInt()
        val t = (minOf(topNorm, bottomNorm).coerceIn(0f, 0.95f) * bmp.height).toInt()
        val r = (maxOf(leftNorm, rightNorm).coerceIn(0.05f, 1f) * bmp.width).toInt()
        val b = (maxOf(topNorm, bottomNorm).coerceIn(0.05f, 1f) * bmp.height).toInt()
        val cropW = (r - l).coerceAtLeast(24).coerceAtMost(bmp.width - l)
        val cropH = (b - t).coerceAtLeast(24).coerceAtMost(bmp.height - t)
        val cropped = Bitmap.createBitmap(bmp, l, t, cropW, cropH)
        AttachmentStorage.compressBitmap(cropped)
      } finally {
        bmp.recycle()
      }
    }
  }
}
