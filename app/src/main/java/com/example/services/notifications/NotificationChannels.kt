package com.example.services.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

object NotificationChannels {
  const val CHANNEL_LIVE_ASSISTANT = "mousomi_live_assistant"
  const val CHANNEL_SCREEN_CAPTURE = "mousomi_screen_capture"
  const val CHANNEL_OVERLAY = "mousomi_floating_overlay"
  const val CHANNEL_REMINDERS = "mousomi_reminders"

  const val NOTIFICATION_ID_LIVE_ASSISTANT = 1001
  const val NOTIFICATION_ID_SCREEN_CAPTURE = 1002
  const val NOTIFICATION_ID_OVERLAY = 1003

  fun ensureChannelsCreated(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(NotificationManager::class.java) ?: return

    val channels =
      listOf(
        NotificationChannel(
          CHANNEL_LIVE_ASSISTANT,
          "Live Assistant Audio",
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = "Shown only while the Live Assistant microphone service is running."
          setShowBadge(false)
        },
        NotificationChannel(
          CHANNEL_SCREEN_CAPTURE,
          "Screen Capture Session",
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = "Shown only while user-approved screen sharing is active."
          setShowBadge(false)
        },
        NotificationChannel(
          CHANNEL_OVERLAY,
          "Floating Assistant Controls",
          NotificationManager.IMPORTANCE_MIN,
        ).apply {
          description = "Shown only when the floating assistant bubble is enabled."
          setShowBadge(false)
        },
        NotificationChannel(
          CHANNEL_REMINDERS,
          "Scheduled Reminders",
          NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
          description = "Notifications for scheduled assistant reminders."
        },
      )

    manager.createNotificationChannels(channels)
  }

  fun buildServiceNotification(
    context: Context,
    channelId: String,
    title: String,
    contentText: String,
    stopIntent: Intent,
  ): Notification {
    ensureChannelsCreated(context)

    val launchIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val contentPendingIntent =
      PendingIntent.getActivity(
        context,
        channelId.hashCode(),
        launchIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val stopPendingIntent =
      PendingIntent.getService(
        context,
        channelId.hashCode() + 1,
        stopIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    return NotificationCompat.Builder(context, channelId)
      .setSmallIcon(R.drawable.ic_stat_mousomi)
      .setContentTitle(title)
      .setContentText(contentText)
      .setContentIntent(contentPendingIntent)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .addAction(0, "Stop", stopPendingIntent)
      .build()
  }
}
