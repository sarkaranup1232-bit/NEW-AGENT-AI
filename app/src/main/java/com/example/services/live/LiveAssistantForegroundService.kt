package com.example.services.live

import android.Manifest
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.services.notifications.NotificationChannels
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Dedicated microphone foreground service for Live Assistant sessions.
 * Starts only on explicit user action after verifying RECORD_AUDIO permission.
 */
class LiveAssistantForegroundService : Service() {

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      stopSelfSafely()
      return START_NOT_STICKY
    }

    val hasMicPermission =
      ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    if (!hasMicPermission) {
      stopSelfSafely()
      return START_NOT_STICKY
    }

    val stopIntent =
      Intent(this, LiveAssistantForegroundService::class.java).apply { action = ACTION_STOP }
    val notification =
      NotificationChannels.buildServiceNotification(
        context = this,
        channelId = NotificationChannels.CHANNEL_LIVE_ASSISTANT,
        title = "MOUSOMI Live Microphone Ready",
        contentText = "Local audio session scaffold active (no remote streaming yet).",
        stopIntent = stopIntent,
      )

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      startForeground(
        NotificationChannels.NOTIFICATION_ID_LIVE_ASSISTANT,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
      )
    } else {
      startForeground(NotificationChannels.NOTIFICATION_ID_LIVE_ASSISTANT, notification)
    }

    _isRunning.value = true
    return START_NOT_STICKY
  }

  private fun stopSelfSafely() {
    _isRunning.value = false
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  override fun onDestroy() {
    _isRunning.value = false
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  companion object {
    const val ACTION_START = "com.example.services.live.ACTION_START_MIC"
    const val ACTION_STOP = "com.example.services.live.ACTION_STOP_MIC"

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    fun start(context: Context) {
      val intent = Intent(context, LiveAssistantForegroundService::class.java).apply {
        action = ACTION_START
      }
      ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
      val intent = Intent(context, LiveAssistantForegroundService::class.java).apply {
        action = ACTION_STOP
      }
      context.startService(intent)
    }
  }
}
