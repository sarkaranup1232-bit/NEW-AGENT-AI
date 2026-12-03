package com.example

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.example.security.PermissionGrantStatus
import com.example.security.PermissionManager
import com.example.security.RuntimePermissionType
import com.example.security.ServiceStatus
import com.example.security.ServiceStatusManager
import com.example.services.accessibility.AssistantAccessibilityService
import com.example.services.audio.AudioRoute
import com.example.services.audio.AudioSessionManager
import com.example.services.live.LiveAssistantForegroundService
import com.example.services.live.ScreenCaptureForegroundService
import com.example.services.notifications.NotificationChannels
import com.example.services.overlay.FloatingAssistantOverlayService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-420dpi")
class PermissionAndServiceTest {

  private lateinit var app: Application
  private var originalSdkInt: Int = Build.VERSION.SDK_INT

  @Before
  fun setUp() {
    app = ApplicationProvider.getApplicationContext()
    originalSdkInt = Build.VERSION.SDK_INT
    ShadowSettings.setCanDrawOverlays(false)
    Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "")
  }

  @After
  fun tearDown() {
    ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", originalSdkInt)
    ShadowSettings.setCanDrawOverlays(false)
    Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "")
  }

  @Test
  fun runtimePermissions_grantDenialAndPermanentDenialFlow() {
    val manager = PermissionManager(app)
    val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()

    manager.refresh(activity)
    assertEquals(PermissionGrantStatus.DENIED, manager.snapshot.value.statusOf(RuntimePermissionType.RECORD_AUDIO))
    assertEquals(PermissionGrantStatus.DENIED, manager.snapshot.value.statusOf(RuntimePermissionType.CAMERA))

    // Simulate permanent denial after request with rationale false
    manager.markRequested(Manifest.permission.RECORD_AUDIO, activity)
    assertEquals(
      PermissionGrantStatus.PERMANENTLY_DENIED,
      manager.snapshot.value.statusOf(RuntimePermissionType.RECORD_AUDIO),
    )

    // Simulate granting permissions later from Settings or retry
    Shadows.shadowOf(app).grantPermissions(
      Manifest.permission.RECORD_AUDIO,
      Manifest.permission.CAMERA,
    )
    manager.refresh(activity)

    assertEquals(PermissionGrantStatus.GRANTED, manager.snapshot.value.statusOf(RuntimePermissionType.RECORD_AUDIO))
    assertEquals(PermissionGrantStatus.GRANTED, manager.snapshot.value.statusOf(RuntimePermissionType.CAMERA))
  }

  @Test
  fun optionalPermissions_requireFeatureOptInToggleStateTracking() {
    val manager = PermissionManager(app)
    val initial = manager.snapshot.value

    assertFalse(initial.contactsFeatureEnabled)
    assertFalse(initial.calendarFeatureEnabled)
    assertFalse(initial.bluetoothFeatureEnabled)

    manager.setFeatureOptIn(RuntimePermissionType.READ_CONTACTS, true)
    manager.setFeatureOptIn(RuntimePermissionType.READ_CALENDAR, true)
    manager.setFeatureOptIn(RuntimePermissionType.BLUETOOTH_CONNECT, true)

    val updated = manager.snapshot.value
    assertTrue(updated.contactsFeatureEnabled)
    assertTrue(updated.calendarFeatureEnabled)
    assertTrue(updated.bluetoothFeatureEnabled)
    assertTrue(
      updated.runtimePermissions.first { it.type == RuntimePermissionType.READ_CONTACTS }.featureOptInEnabled,
    )
  }

  @Test
  fun android12VsAndroid13Plus_notificationAndBluetoothCompatibility() {
    val manager = PermissionManager(app)

    // Android 12 (API 31): POST_NOTIFICATIONS runtime dialog not required; BLUETOOTH_CONNECT is S+
    ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", Build.VERSION_CODES.S)
    manager.refresh()
    val api31Notif = manager.snapshot.value.statusOf(RuntimePermissionType.POST_NOTIFICATIONS)
    assertEquals(PermissionGrantStatus.NOT_REQUIRED_ON_API, api31Notif)
    assertEquals(PermissionGrantStatus.DENIED, manager.snapshot.value.statusOf(RuntimePermissionType.BLUETOOTH_CONNECT))

    // Android 13 (API 33): POST_NOTIFICATIONS is runtime-gated
    ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", Build.VERSION_CODES.TIRAMISU)
    manager.refresh()
    assertEquals(PermissionGrantStatus.DENIED, manager.snapshot.value.statusOf(RuntimePermissionType.POST_NOTIFICATIONS))

    Shadows.shadowOf(app).grantPermissions(
      Manifest.permission.POST_NOTIFICATIONS,
      Manifest.permission.BLUETOOTH_CONNECT,
    )
    manager.refresh()
    assertEquals(PermissionGrantStatus.GRANTED, manager.snapshot.value.statusOf(RuntimePermissionType.POST_NOTIFICATIONS))
    assertEquals(PermissionGrantStatus.GRANTED, manager.snapshot.value.statusOf(RuntimePermissionType.BLUETOOTH_CONNECT))
  }

  @Test
  fun specialPermissions_overlayDefaultAssistantAccessibilityAndMediaProjection() {
    val manager = PermissionManager(app)

    // Overlay settings intent and live state check
    val overlayIntent = manager.createOverlaySettingsIntent()
    assertEquals(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, overlayIntent.action)
    assertEquals("package:${app.packageName}", overlayIntent.dataString)
    assertFalse(manager.checkOverlayPermission())

    ShadowSettings.setCanDrawOverlays(true)
    manager.refresh()
    assertTrue(manager.snapshot.value.special.canDrawOverlays)

    // Default Assistant defaults to not held cleanly
    assertFalse(manager.snapshot.value.special.isDefaultAssistantHeld)
    val fallbackIntent = manager.createDefaultAssistantFallbackSettingsIntent()
    assertEquals(Settings.ACTION_VOICE_INPUT_SETTINGS, fallbackIntent.action)

    // Accessibility starts disabled cleanly and reflects real Settings.Secure component state
    assertFalse(manager.snapshot.value.special.isAccessibilityEnabled)
    val a11yIntent = manager.createAccessibilitySettingsIntent()
    assertEquals(Settings.ACTION_ACCESSIBILITY_SETTINGS, a11yIntent.action)

    val a11yComponent = ComponentName(app, AssistantAccessibilityService::class.java).flattenToString()
    Settings.Secure.putString(
      app.contentResolver,
      Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
      a11yComponent,
    )
    manager.refresh()
    assertTrue(manager.snapshot.value.special.isAccessibilityEnabled)

    // MediaProjection consent intent creation (never auto-started)
    val projectionIntent: Intent? = manager.createMediaProjectionConsentIntent()
    assertNotNull(projectionIntent)
    assertFalse(manager.snapshot.value.special.isScreenShareActive)
  }

  @Test
  fun serviceStatusManager_andForegroundServiceLifecycles_reportTruthfulStatuses() {
    val permissionManager = PermissionManager(app)
    val audioManager = AudioSessionManager(app)
    val serviceManager = ServiceStatusManager(app, permissionManager, audioManager)

    val initial = serviceManager.services.value
    assertEquals(8, initial.size)

    fun statusOf(id: String): ServiceStatus = initial.first { it.id == id }.status

    assertEquals(ServiceStatus.DISABLED, statusOf("accessibility_service"))
    assertEquals(ServiceStatus.PERMISSION_REQUIRED, statusOf("live_assistant_fgs"))
    assertEquals(ServiceStatus.PERMISSION_REQUIRED, statusOf("floating_overlay_service"))
    assertEquals(ServiceStatus.PERMISSION_REQUIRED, statusOf("audio_session_manager"))
    assertEquals(ServiceStatus.READY, statusOf("reminder_worker"))

    // Attempting ScreenCaptureForegroundService without RESULT_OK must not enter running state
    val deniedProjectionIntent =
      Intent(app, ScreenCaptureForegroundService::class.java).apply {
        action = ScreenCaptureForegroundService.ACTION_START
        putExtra(ScreenCaptureForegroundService.EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
      }
    Robolectric.buildService(ScreenCaptureForegroundService::class.java, deniedProjectionIntent)
      .create()
      .startCommand(0, 1)
    assertFalse(ScreenCaptureForegroundService.isRunning.value)

    // Grant runtime + overlay permissions and check READY status updates
    Shadows.shadowOf(app).grantPermissions(
      Manifest.permission.RECORD_AUDIO,
      Manifest.permission.POST_NOTIFICATIONS,
    )
    ShadowSettings.setCanDrawOverlays(true)
    serviceManager.refresh()

    val ready = serviceManager.services.value
    assertEquals(ServiceStatus.READY, ready.first { it.id == "live_assistant_fgs" }.status)
    assertEquals(ServiceStatus.READY, ready.first { it.id == "screen_capture_fgs" }.status)
    assertEquals(ServiceStatus.READY, ready.first { it.id == "floating_overlay_service" }.status)
    assertEquals(ServiceStatus.READY, ready.first { it.id == "audio_session_manager" }.status)

    // Start & stop LiveAssistantForegroundService -> transitions ENABLED -> READY
    val micStartIntent =
      Intent(app, LiveAssistantForegroundService::class.java).apply {
        action = LiveAssistantForegroundService.ACTION_START
      }
    val micServiceController =
      Robolectric.buildService(LiveAssistantForegroundService::class.java, micStartIntent)
        .create()
        .startCommand(0, 1)
    serviceManager.refresh()
    assertTrue(LiveAssistantForegroundService.isRunning.value)
    assertEquals(
      ServiceStatus.ENABLED,
      serviceManager.services.value.first { it.id == "live_assistant_fgs" }.status,
    )

    val micStopIntent =
      Intent(app, LiveAssistantForegroundService::class.java).apply {
        action = LiveAssistantForegroundService.ACTION_STOP
      }
    Robolectric.buildService(LiveAssistantForegroundService::class.java, micStopIntent)
      .create()
      .startCommand(0, 2)
    micServiceController.destroy()
    serviceManager.refresh()
    assertFalse(LiveAssistantForegroundService.isRunning.value)
    assertEquals(
      ServiceStatus.READY,
      serviceManager.services.value.first { it.id == "live_assistant_fgs" }.status,
    )

    // Start & stop FloatingAssistantOverlayService -> transitions ENABLED -> READY
    val overlayStartIntent =
      Intent(app, FloatingAssistantOverlayService::class.java).apply {
        action = FloatingAssistantOverlayService.ACTION_START
      }
    val overlayController =
      Robolectric.buildService(FloatingAssistantOverlayService::class.java, overlayStartIntent)
        .create()
        .startCommand(0, 1)
    serviceManager.refresh()
    assertTrue(FloatingAssistantOverlayService.isRunning.value)
    assertEquals(
      ServiceStatus.ENABLED,
      serviceManager.services.value.first { it.id == "floating_overlay_service" }.status,
    )
    overlayController.destroy()
    serviceManager.refresh()
    assertFalse(FloatingAssistantOverlayService.isRunning.value)

    // Audio route toggle
    assertEquals(AudioRoute.SPEAKER, audioManager.currentRoute.value)
    assertEquals(AudioRoute.EARPIECE_OR_DEFAULT, audioManager.toggleSpeakerRoute())
    assertEquals(AudioRoute.SPEAKER, audioManager.toggleSpeakerRoute())
  }

  @Test
  fun notificationChannels_createAllRequiredForegroundAndReminderChannels() {
    NotificationChannels.ensureChannelsCreated(app)
    val nm = app.getSystemService(NotificationManager::class.java)
    val ids = nm.notificationChannels.map { it.id }.toSet()

    assertTrue(ids.contains(NotificationChannels.CHANNEL_LIVE_ASSISTANT))
    assertTrue(ids.contains(NotificationChannels.CHANNEL_SCREEN_CAPTURE))
    assertTrue(ids.contains(NotificationChannels.CHANNEL_OVERLAY))
    assertTrue(ids.contains(NotificationChannels.CHANNEL_REMINDERS))
  }
}
