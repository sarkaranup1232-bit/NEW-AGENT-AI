package com.example.services.overlay

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainActivity
import com.example.data.local.TaskPlanEntity
import com.example.data.repository.AssistantRepository
import com.example.domain.tools.GlobalStopController
import com.example.presentation.components.CompactAssistantOverlaySheet
import com.example.services.live.ScreenCaptureForegroundService
import com.example.services.notifications.NotificationChannels
import com.example.ui.theme.MousomiAiTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Interactive Floating Assistant Overlay Service supporting:
 * - Minimized floating bubble shortcut (`✦`) over other apps
 * - Expandable Compact Gemini-style Assistant bottom sheet without leaving the active app
 * Only runs when SYSTEM_ALERT_WINDOW is granted and explicitly started by the user.
 */
class FloatingAssistantOverlayService : Service() {

  private var windowManager: WindowManager? = null
  private var bubbleView: View? = null
  private var sheetView: ComposeView? = null
  private var overlayOwner: ComposeOverlayOwner? = null

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val repository by lazy { AssistantRepository.getInstance(applicationContext) }
  private var activeJob: Job? = null

  private var isSheetShown by mutableStateOf(false)
  private var isSheetExpanded by mutableStateOf(false)
  private var promptText by mutableStateOf("")
  private var replyText by mutableStateOf("")
  private var isSending by mutableStateOf(false)
  private var latestTaskPlan by mutableStateOf<TaskPlanEntity?>(null)

  override fun onCreate() {
    super.onCreate()
    serviceScope.launch {
      repository.mainBrain.observeTaskPlans().collect { plans ->
        latestTaskPlan = plans.firstOrNull()
      }
    }
    serviceScope.launch {
      GlobalStopController.stopEpoch.drop(1).collect {
        activeJob?.cancel()
        isSending = false
      }
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP || !Settings.canDrawOverlays(this)) {
      stopSelfSafely()
      return START_NOT_STICKY
    }

    val stopIntent =
      Intent(this, FloatingAssistantOverlayService::class.java).apply { action = ACTION_STOP }
    val notification =
      NotificationChannels.buildServiceNotification(
        context = this,
        channelId = NotificationChannels.CHANNEL_OVERLAY,
        title = "MOUSOMI Floating Assistant",
        contentText = "Tap bubble to ask MOUSOMI AI over any app, or Stop to dismiss.",
        stopIntent = stopIntent,
      )

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      startForeground(
        NotificationChannels.NOTIFICATION_ID_OVERLAY,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
      )
    } else {
      startForeground(NotificationChannels.NOTIFICATION_ID_OVERLAY, notification)
    }

    windowManager = getSystemService(WindowManager::class.java)
    when (intent?.action) {
      ACTION_EXPAND_SHEET -> showExpandedSheet()
      ACTION_MINIMIZE_BUBBLE -> showFloatingBubble()
      else -> {
        if (!isSheetShown) {
          showFloatingBubble()
        }
      }
    }

    _isRunning.value = true
    return START_NOT_STICKY
  }

  private fun showFloatingBubble() {
    removeSheet()
    isSheetShown = false
    if (bubbleView != null) return
    val wm = windowManager ?: return

    val density = resources.displayMetrics.density
    val sizePx = (54 * density).toInt()

    val view =
      TextView(this).apply {
        text = "✦"
        textSize = 21f
        gravity = Gravity.CENTER
        contentDescription = "Open MOUSOMI AI Compact Sheet"
        setTextColor(Color.WHITE)
        background =
          GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xEE080D20.toInt())
            setStroke((2 * density).toInt(), 0xFF00D9FF.toInt())
          }
        setOnClickListener { showExpandedSheet() }
        setOnLongClickListener {
          stopSelfSafely()
          true
        }
      }

    val params =
      WindowManager.LayoutParams(
        sizePx,
        sizePx,
        overlayWindowType(),
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT,
      ).apply {
        gravity = Gravity.END or Gravity.CENTER_VERTICAL
        x = (14 * density).toInt()
      }

    runCatching {
      wm.addView(view, params)
      bubbleView = view
    }.onFailure {
      stopSelfSafely()
    }
  }

  private fun showExpandedSheet() {
    removeBubble()
    isSheetShown = true
    if (sheetView != null) return
    val wm = windowManager ?: return

    val owner = ComposeOverlayOwner().also { it.performResume() }
    overlayOwner = owner

    val compose =
      ComposeView(this).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        owner.attachToView(this)
        setContent {
          val isScreenShare by ScreenCaptureForegroundService.isRunning.collectAsStateWithLifecycle()
          val latestFrame by ScreenCaptureForegroundService.latestFrameJpeg.collectAsStateWithLifecycle()
          val activeAgents by repository.agentOrchestrator.activeAgents.collectAsStateWithLifecycle()

          MousomiAiTheme {
            CompactAssistantOverlaySheet(
              promptText = promptText,
              replyText = replyText,
              isSending = isSending,
              isExpanded = isSheetExpanded,
              isScreenShareActive = isScreenShare,
              hasScreenFrame = latestFrame != null,
              isMicActive = false,
              activeAgents = activeAgents,
              activeTaskPlan = latestTaskPlan,
              pendingConfirmation = null,
              onPromptChange = { promptText = it },
              onSubmitPrompt = {
                val frame = if (isScreenShare) latestFrame else null
                submitSheetPrompt(promptText, frame)
              },
              onToggleExpand = { isSheetExpanded = !isSheetExpanded },
              onToggleScreenShare = {
                if (isScreenShare) {
                  ScreenCaptureForegroundService.stop(applicationContext)
                } else {
                  openMainActivity(extraRoute = null, requestScreenShare = true)
                }
              },
              onSelectScreenRegion = { openMainActivity(extraRoute = "home", requestScreenShare = false, openRegion = true) },
              onMicClick = { openMainActivity(extraRoute = "live_assistant", requestScreenShare = false) },
              onLiveClick = { openMainActivity(extraRoute = "live_assistant", requestScreenShare = false) },
              onOpenFullApp = { openMainActivity(extraRoute = "home", requestScreenShare = false) },
              onPauseTask = { id -> serviceScope.launch { repository.mainBrain.pausePlan(id) } },
              onResumeTask = { id -> serviceScope.launch { repository.mainBrain.resumePlan(id) } },
              onCancelTask = { id -> serviceScope.launch { repository.mainBrain.cancelPlan(id) } },
              onApproveConfirmation = {},
              onDismissConfirmation = {},
              onGlobalStop = { GlobalStopController.triggerGlobalStopAll(applicationContext) },
              onClose = { showFloatingBubble() },
            )
          }
        }
      }

    // Allow keyboard input when compact sheet is open; minimize back to bubble restores unfocusable mode
    val params =
      WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        overlayWindowType(),
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
          WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
        PixelFormat.TRANSLUCENT,
      ).apply {
        gravity = Gravity.BOTTOM
        softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
      }

    runCatching {
      wm.addView(compose, params)
      sheetView = compose
    }.onFailure {
      owner.performDestroy()
      overlayOwner = null
      showFloatingBubble()
    }
  }

  private fun submitSheetPrompt(rawPrompt: String, frame: ByteArray?) {
    val clean = rawPrompt.trim()
    if (clean.isEmpty() && frame == null) return
    promptText = ""
    isSending = true
    isSheetExpanded = true

    activeJob?.cancel()
    activeJob =
      serviceScope.launch {
        val res =
          repository.generateCompactAssistantReply(
            prompt = clean,
            screenFrameBytes = frame,
          )
        isSending = false
        replyText = res.getOrElse { err -> err.message ?: "Request failed." }
      }
  }

  private fun openMainActivity(
    extraRoute: String?,
    requestScreenShare: Boolean,
    openRegion: Boolean = false,
  ) {
    showFloatingBubble()
    val intent =
      Intent(this, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (!extraRoute.isNullOrBlank()) putExtra(MainActivity.EXTRA_OPEN_ROUTE, extraRoute)
        if (requestScreenShare) putExtra(MainActivity.EXTRA_REQUEST_SCREEN_SHARE, true)
        if (openRegion) putExtra(MainActivity.EXTRA_LAUNCH_COMPACT_OVERLAY, true)
      }
    runCatching { startActivity(intent) }
  }

  private fun overlayWindowType(): Int {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
      @Suppress("DEPRECATION")
      WindowManager.LayoutParams.TYPE_PHONE
    }
  }

  private fun stopSelfSafely() {
    removeBubble()
    removeSheet()
    _isRunning.value = false
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  private fun removeBubble() {
    bubbleView?.let { v -> runCatching { windowManager?.removeView(v) } }
    bubbleView = null
  }

  private fun removeSheet() {
    sheetView?.let { v -> runCatching { windowManager?.removeView(v) } }
    sheetView = null
    overlayOwner?.performDestroy()
    overlayOwner = null
  }

  override fun onDestroy() {
    activeJob?.cancel()
    serviceScope.cancel()
    removeBubble()
    removeSheet()
    _isRunning.value = false
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  companion object {
    const val ACTION_START = "com.example.services.overlay.ACTION_START_OVERLAY"
    const val ACTION_EXPAND_SHEET = "com.example.services.overlay.ACTION_EXPAND_SHEET"
    const val ACTION_MINIMIZE_BUBBLE = "com.example.services.overlay.ACTION_MINIMIZE_BUBBLE"
    const val ACTION_STOP = "com.example.services.overlay.ACTION_STOP_OVERLAY"

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    fun start(context: Context, expanded: Boolean = false) {
      val intent =
        Intent(context, FloatingAssistantOverlayService::class.java).apply {
          action = if (expanded) ACTION_EXPAND_SHEET else ACTION_START
        }
      ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
      if (!_isRunning.value) return
      val intent = Intent(context, FloatingAssistantOverlayService::class.java).apply {
        action = ACTION_STOP
      }
      context.startService(intent)
    }
  }
}
