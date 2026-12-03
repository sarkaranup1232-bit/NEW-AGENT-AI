package com.example.security

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.services.accessibility.AssistantAccessibilityService
import com.example.services.live.ScreenCaptureForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PermissionGrantStatus(val label: String) {
  GRANTED("Granted"),
  DENIED("Not Granted"),
  PERMANENTLY_DENIED("Open Settings"),
  NOT_REQUIRED_ON_API("Granted on OS"),
  UNAVAILABLE("Unavailable"),
}

enum class RuntimePermissionType(
  val manifestPermission: String,
  val title: String,
  val explanation: String,
  val whyNeeded: String,
  val isRequired: Boolean,
  val minRuntimeApi: Int = Build.VERSION_CODES.M,
) {
  RECORD_AUDIO(
    manifestPermission = Manifest.permission.RECORD_AUDIO,
    title = "Microphone (RECORD_AUDIO)",
    explanation = "Allows MOUSOMI AI to capture voice input when you tap the mic or Live Orb.",
    whyNeeded = "Required for voice queries, Live microphone foreground sessions, and speech input.",
    isRequired = true,
  ),
  CAMERA(
    manifestPermission = Manifest.permission.CAMERA,
    title = "Camera (CAMERA)",
    explanation = "Enables capturing photos directly for visual questions.",
    whyNeeded = "Optional — only needed when taking live photos inside the app.",
    isRequired = false,
  ),
  POST_NOTIFICATIONS(
    manifestPermission = Manifest.permission.POST_NOTIFICATIONS,
    title = "Notifications (POST_NOTIFICATIONS)",
    explanation = "Shows foreground service indicators and scheduled reminder alerts.",
    whyNeeded = "Required on Android 13+ so active microphone/screen-share indicators are visible.",
    isRequired = true,
    minRuntimeApi = Build.VERSION_CODES.TIRAMISU,
  ),
  READ_CONTACTS(
    manifestPermission = Manifest.permission.READ_CONTACTS,
    title = "Contacts (READ_CONTACTS)",
    explanation = "Helps resolve contact names when contact features are explicitly enabled.",
    whyNeeded = "Optional — never requested unless you enable Contact-assisted features.",
    isRequired = false,
  ),
  READ_CALENDAR(
    manifestPermission = Manifest.permission.READ_CALENDAR,
    title = "Calendar (READ_CALENDAR)",
    explanation = "Allows reading upcoming calendar events when calendar features are enabled.",
    whyNeeded = "Optional — never requested unless you enable Calendar-assisted features.",
    isRequired = false,
  ),
  BLUETOOTH_CONNECT(
    manifestPermission = Manifest.permission.BLUETOOTH_CONNECT,
    title = "Bluetooth Audio (BLUETOOTH_CONNECT)",
    explanation = "Detects paired Bluetooth headsets for Live Assistant audio routing.",
    whyNeeded = "Optional on Android 12+ — required only when routing audio to Bluetooth headsets.",
    isRequired = false,
    minRuntimeApi = Build.VERSION_CODES.S,
  ),
}

data class RuntimePermissionItem(
  val type: RuntimePermissionType,
  val status: PermissionGrantStatus,
  val featureOptInEnabled: Boolean = true,
)

data class SpecialPermissionSnapshot(
  val canDrawOverlays: Boolean = false,
  val isDefaultAssistantAvailable: Boolean = false,
  val isDefaultAssistantHeld: Boolean = false,
  val defaultAssistantEligibilityNote: String = "",
  val isAccessibilityEnabled: Boolean = false,
  val isScreenShareActive: Boolean = false,
  val isBatteryOptimizationIgnored: Boolean = false,
  val internetDeclared: Boolean = true,
  val networkStateDeclared: Boolean = true,
)

data class PermissionSnapshot(
  val runtimePermissions: List<RuntimePermissionItem> = emptyList(),
  val special: SpecialPermissionSnapshot = SpecialPermissionSnapshot(),
  val contactsFeatureEnabled: Boolean = false,
  val calendarFeatureEnabled: Boolean = false,
  val bluetoothFeatureEnabled: Boolean = false,
  val lastActionMessage: String? = null,
) {
  fun statusOf(type: RuntimePermissionType): PermissionGrantStatus {
    return runtimePermissions.firstOrNull { it.type == type }?.status
      ?: PermissionGrantStatus.DENIED
  }
}

class PermissionManager(private val context: Context) {

  private val requestedOnce = mutableSetOf<String>()
  private var contactsEnabled = false
  private var calendarEnabled = false
  private var bluetoothEnabled = false

  private val _snapshot = MutableStateFlow(PermissionSnapshot())
  val snapshot: StateFlow<PermissionSnapshot> = _snapshot.asStateFlow()

  init {
    refresh()
  }

  fun setFeatureOptIn(type: RuntimePermissionType, enabled: Boolean) {
    when (type) {
      RuntimePermissionType.READ_CONTACTS -> contactsEnabled = enabled
      RuntimePermissionType.READ_CALENDAR -> calendarEnabled = enabled
      RuntimePermissionType.BLUETOOTH_CONNECT -> bluetoothEnabled = enabled
      else -> Unit
    }
    refresh()
  }

  fun markRequested(permission: String, activity: Activity?) {
    requestedOnce.add(permission)
    refresh(activity)
  }

  fun setActionMessage(message: String?) {
    _snapshot.value = _snapshot.value.copy(lastActionMessage = message)
  }

  fun refresh(activity: Activity? = null) {
    val runtimeItems =
      RuntimePermissionType.entries.map { type ->
        val optIn =
          when (type) {
            RuntimePermissionType.READ_CONTACTS -> contactsEnabled
            RuntimePermissionType.READ_CALENDAR -> calendarEnabled
            RuntimePermissionType.BLUETOOTH_CONNECT -> bluetoothEnabled
            else -> true
          }
        RuntimePermissionItem(
          type = type,
          status = evaluateRuntimeStatus(type, activity),
          featureOptInEnabled = optIn,
        )
      }

    val assistantAvailable = isDefaultAssistantRoleAvailable()
    val assistantHeld = isDefaultAssistantRoleHeld()
    val special =
      SpecialPermissionSnapshot(
        canDrawOverlays = checkOverlayPermission(),
        isDefaultAssistantAvailable = assistantAvailable,
        isDefaultAssistantHeld = assistantHeld,
        defaultAssistantEligibilityNote = buildDefaultAssistantEligibilityNote(assistantAvailable, assistantHeld),
        isAccessibilityEnabled = isAccessibilityServiceEnabled(),
        isScreenShareActive = ScreenCaptureForegroundService.isRunning.value,
        isBatteryOptimizationIgnored = isIgnoringBatteryOptimizations(),
        internetDeclared = isManifestPermissionDeclared(Manifest.permission.INTERNET),
        networkStateDeclared = isManifestPermissionDeclared(Manifest.permission.ACCESS_NETWORK_STATE),
      )

    _snapshot.value =
      _snapshot.value.copy(
        runtimePermissions = runtimeItems,
        special = special,
        contactsFeatureEnabled = contactsEnabled,
        calendarFeatureEnabled = calendarEnabled,
        bluetoothFeatureEnabled = bluetoothEnabled,
      )
  }

  private fun evaluateRuntimeStatus(
    type: RuntimePermissionType,
    activity: Activity?,
  ): PermissionGrantStatus {
    if (Build.VERSION.SDK_INT < type.minRuntimeApi) {
      if (type == RuntimePermissionType.POST_NOTIFICATIONS) {
        return if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
          PermissionGrantStatus.NOT_REQUIRED_ON_API
        } else {
          PermissionGrantStatus.DENIED
        }
      }
      return PermissionGrantStatus.NOT_REQUIRED_ON_API
    }

    val granted =
      ContextCompat.checkSelfPermission(context, type.manifestPermission) ==
        PackageManager.PERMISSION_GRANTED
    if (granted) return PermissionGrantStatus.GRANTED

    if (
      activity != null &&
        requestedOnce.contains(type.manifestPermission) &&
        !ActivityCompat.shouldShowRequestPermissionRationale(activity, type.manifestPermission)
    ) {
      return PermissionGrantStatus.PERMANENTLY_DENIED
    }

    return PermissionGrantStatus.DENIED
  }

  fun checkOverlayPermission(): Boolean {
    return runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
  }

  fun isIgnoringBatteryOptimizations(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
    val pm = context.getSystemService(PowerManager::class.java) ?: return false
    return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)
  }

  fun isDefaultAssistantRoleAvailable(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    val roleManager = context.getSystemService(RoleManager::class.java) ?: return false
    return runCatching { roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT) }.getOrDefault(false)
  }

  fun isDefaultAssistantRoleHeld(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    val roleManager = context.getSystemService(RoleManager::class.java) ?: return false
    return runCatching { roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT) }.getOrDefault(false)
  }

  private fun buildDefaultAssistantEligibilityNote(
    available: Boolean,
    held: Boolean,
  ): String {
    val isSamsung = Build.MANUFACTURER.equals("samsung", ignoreCase = true)
    return when {
      held ->
        if (isSamsung) {
          "Confirmed Default Assistant. On Samsung One UI, use corner swipe / assist gesture; side-key long-press may require Samsung Advanced Features settings."
        } else {
          "Confirmed by Android RoleManager. Invoke via corner swipe or assistant gesture."
        }
      available ->
        if (isSamsung) {
          "Role available on Samsung device. Tap 'Set as Default Assistant' (note: Samsung One UI side button may require manual Samsung settings)."
        } else {
          "Role available. Tap 'Set as Default Assistant' and select MOUSOMI AI."
        }
      else ->
        "RoleManager.ROLE_ASSISTANT unavailable on this OS/profile. You can still use Default Digital Assistant settings or Floating Overlay."
    }
  }

  fun isAccessibilityServiceEnabled(): Boolean {
    if (AssistantAccessibilityService.isConnected.value) return true

    val expectedComponent = ComponentName(context, AssistantAccessibilityService::class.java)
    val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    val enabledFromManager =
      runCatching {
        am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
          ?.any { info ->
            val serviceInfo = info.resolveInfo?.serviceInfo
            serviceInfo != null &&
              serviceInfo.packageName == expectedComponent.packageName &&
              serviceInfo.name == expectedComponent.className
          } == true
      }.getOrDefault(false)
    if (enabledFromManager) return true

    val settingValue =
      runCatching {
        Settings.Secure.getString(
          context.contentResolver,
          Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        )
      }.getOrNull() ?: return false

    val flattened = expectedComponent.flattenToString()
    val shortFlattened = expectedComponent.flattenToShortString()
    return settingValue.split(':').any {
      it.equals(flattened, ignoreCase = true) || it.equals(shortFlattened, ignoreCase = true)
    }
  }

  private fun isManifestPermissionDeclared(permission: String): Boolean {
    return runCatching {
      @Suppress("DEPRECATION")
      val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
      info.requestedPermissions?.contains(permission) == true
    }.getOrDefault(false)
  }

  fun createOverlaySettingsIntent(): Intent {
    return Intent(
      Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
      Uri.parse("package:${context.packageName}"),
    )
  }

  fun createAppDetailsSettingsIntent(): Intent {
    return Intent(
      Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
      Uri.parse("package:${context.packageName}"),
    )
  }

  fun createAccessibilitySettingsIntent(): Intent {
    return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
  }

  fun createBatteryOptimizationSettingsIntent(): Intent {
    return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
  }

  fun createNotificationSettingsIntent(): Intent {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
      }
    } else {
      createAppDetailsSettingsIntent()
    }
  }

  fun createDefaultAssistantRoleIntent(): Intent? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
    val roleManager = context.getSystemService(RoleManager::class.java) ?: return null
    if (!roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) return null
    return roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)
  }

  fun createDefaultAssistantFallbackSettingsIntent(): Intent {
    return Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
  }

  fun createMediaProjectionConsentIntent(): Intent? {
    val manager = context.getSystemService(MediaProjectionManager::class.java) ?: return null
    return manager.createScreenCaptureIntent()
  }
}
