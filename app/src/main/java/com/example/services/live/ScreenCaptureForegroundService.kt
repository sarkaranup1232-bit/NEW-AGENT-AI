package com.example.services.live

import android.app.Activity
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.data.local.AttachmentStorage
import com.example.services.notifications.NotificationChannels
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Dedicated MediaProjection foreground service for user-approved screen sharing.
 * Captures bounded screen frames via VirtualDisplay + ImageReader only after explicit
 * user consent, with pause/resume/stop controls.
 */
class ScreenCaptureForegroundService : Service() {

  private var mediaProjection: MediaProjection? = null
  private var virtualDisplay: VirtualDisplay? = null
  private var imageReader: ImageReader? = null
  private var captureThread: HandlerThread? = null
  private var captureHandler: Handler? = null
  private var lastFrameTimestampMs = 0L

  private val projectionCallback =
    object : MediaProjection.Callback() {
      override fun onStop() {
        stopSelfSafely()
      }
    }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP, null -> {
        stopSelfSafely()
        return START_NOT_STICKY
      }
      ACTION_PAUSE -> {
        _isPaused.value = true
        updateForegroundNotification(paused = true)
        return START_NOT_STICKY
      }
      ACTION_RESUME -> {
        _isPaused.value = false
        updateForegroundNotification(paused = false)
        return START_NOT_STICKY
      }
    }

    val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
    val resultData: Intent? =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
      } else {
        @Suppress("DEPRECATION")
        intent.getParcelableExtra(EXTRA_RESULT_DATA)
      }

    if (resultCode != Activity.RESULT_OK || resultData == null) {
      stopSelfSafely()
      return START_NOT_STICKY
    }

    startForegroundWithNotification(paused = false)

    val projectionManager = getSystemService(MediaProjectionManager::class.java)
    mediaProjection =
      runCatching { projectionManager?.getMediaProjection(resultCode, resultData) }.getOrNull()

    if (mediaProjection == null) {
      stopSelfSafely()
      return START_NOT_STICKY
    }

    mediaProjection?.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))
    setupVirtualDisplayFrameCapture()
    _isPaused.value = false
    _isRunning.value = true
    return START_NOT_STICKY
  }

  private fun startForegroundWithNotification(paused: Boolean) {
    val notification = buildNotification(paused)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        NotificationChannels.NOTIFICATION_ID_SCREEN_CAPTURE,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
      )
    } else {
      startForeground(NotificationChannels.NOTIFICATION_ID_SCREEN_CAPTURE, notification)
    }
  }

  private fun updateForegroundNotification(paused: Boolean) {
    val nm = getSystemService(android.app.NotificationManager::class.java)
    nm?.notify(NotificationChannels.NOTIFICATION_ID_SCREEN_CAPTURE, buildNotification(paused))
  }

  private fun buildNotification(paused: Boolean) =
    NotificationChannels.buildServiceNotification(
      context = this,
      channelId = NotificationChannels.CHANNEL_SCREEN_CAPTURE,
      title = if (paused) "MOUSOMI Screen Share Paused" else "MOUSOMI Screen Share Active",
      contentText =
        if (paused) "Screen frame updates paused. Tap Stop to end anytime."
        else "Screen frames ready for Live Assistant. Tap Stop to end anytime.",
      stopIntent =
        Intent(this, ScreenCaptureForegroundService::class.java).apply { action = ACTION_STOP },
    )

  private fun setupVirtualDisplayFrameCapture() {
    runCatching {
      val metrics = resources.displayMetrics
      val densityDpi = metrics.densityDpi.coerceAtLeast(160)
      val rawW = metrics.widthPixels.coerceAtLeast(360)
      val rawH = metrics.heightPixels.coerceAtLeast(640)
      val scale = minOf(1f, MAX_CAPTURE_WIDTH.toFloat() / rawW.toFloat())
      val width = (rawW * scale).toInt().coerceAtLeast(240)
      val height = (rawH * scale).toInt().coerceAtLeast(320)

      val thread = HandlerThread("mousomi-screen-capture").apply { start() }
      captureThread = thread
      val handler = Handler(thread.looper)
      captureHandler = handler

      val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
      imageReader = reader
      reader.setOnImageAvailableListener({ ir ->
        val image = runCatching { ir.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
        try {
          if (_isPaused.value) return@setOnImageAvailableListener
          val now = System.currentTimeMillis()
          if (now - lastFrameTimestampMs < FRAME_INTERVAL_MS) return@setOnImageAvailableListener
          lastFrameTimestampMs = now

          val plane = image.planes.firstOrNull() ?: return@setOnImageAvailableListener
          val rowStride = plane.rowStride
          val pixelStride = plane.pixelStride
          val rowPadding = rowStride - pixelStride * width
          val bitmapWidth = width + rowPadding / pixelStride
          val rawBitmap = Bitmap.createBitmap(bitmapWidth, height, Bitmap.Config.ARGB_8888)
          rawBitmap.copyPixelsFromBuffer(plane.buffer)
          val cropped =
            if (bitmapWidth != width) {
              Bitmap.createBitmap(rawBitmap, 0, 0, width, height).also { rawBitmap.recycle() }
            } else {
              rawBitmap
            }
          _latestFrameJpeg.value = AttachmentStorage.compressBitmap(cropped)
        } finally {
          image.close()
        }
      }, handler)

      virtualDisplay =
        mediaProjection?.createVirtualDisplay(
          "mousomi-live-projection",
          width,
          height,
          densityDpi,
          DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
          reader.surface,
          null,
          handler,
        )
    }
  }

  private fun releaseResources() {
    runCatching { virtualDisplay?.release() }
    virtualDisplay = null
    runCatching { imageReader?.close() }
    imageReader = null
    runCatching { captureThread?.quitSafely() }
    captureThread = null
    captureHandler = null
    runCatching {
      mediaProjection?.unregisterCallback(projectionCallback)
      mediaProjection?.stop()
    }
    mediaProjection = null
    _isRunning.value = false
    _isPaused.value = false
    _latestFrameJpeg.value = null
  }

  private fun stopSelfSafely() {
    releaseResources()
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  override fun onDestroy() {
    releaseResources()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  companion object {
    const val ACTION_START = "com.example.services.live.ACTION_START_PROJECTION"
    const val ACTION_STOP = "com.example.services.live.ACTION_STOP_PROJECTION"
    const val ACTION_PAUSE = "com.example.services.live.ACTION_PAUSE_PROJECTION"
    const val ACTION_RESUME = "com.example.services.live.ACTION_RESUME_PROJECTION"
    const val EXTRA_RESULT_CODE = "extra_result_code"
    const val EXTRA_RESULT_DATA = "extra_result_data"

    private const val MAX_CAPTURE_WIDTH = 720
    private const val FRAME_INTERVAL_MS = 1200L

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _latestFrameJpeg = MutableStateFlow<ByteArray?>(null)
    val latestFrameJpeg: StateFlow<ByteArray?> = _latestFrameJpeg.asStateFlow()

    fun start(context: Context, resultCode: Int, data: Intent) {
      val intent =
        Intent(context, ScreenCaptureForegroundService::class.java).apply {
          action = ACTION_START
          putExtra(EXTRA_RESULT_CODE, resultCode)
          putExtra(EXTRA_RESULT_DATA, data)
        }
      ContextCompat.startForegroundService(context, intent)
    }

    fun togglePause(context: Context) {
      if (!_isRunning.value) return
      val action = if (_isPaused.value) ACTION_RESUME else ACTION_PAUSE
      context.startService(Intent(context, ScreenCaptureForegroundService::class.java).apply { this.action = action })
    }

    fun stop(context: Context) {
      if (!_isRunning.value) return
      val intent =
        Intent(context, ScreenCaptureForegroundService::class.java).apply {
          action = ACTION_STOP
        }
      context.startService(intent)
    }
  }
}
