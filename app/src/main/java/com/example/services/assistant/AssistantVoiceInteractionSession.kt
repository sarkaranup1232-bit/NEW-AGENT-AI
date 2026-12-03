package com.example.services.assistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainActivity
import com.example.data.local.TaskPlanEntity
import com.example.data.repository.AssistantRepository
import com.example.domain.tools.GlobalStopController
import com.example.domain.tools.ToolGateway
import com.example.presentation.components.CompactAssistantOverlaySheet
import com.example.presentation.components.ScreenRegionSelectorOverlay
import com.example.security.PermissionManager
import com.example.services.live.ScreenCaptureForegroundService
import com.example.services.overlay.ComposeOverlayOwner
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
 * Renders MOUSOMI AI's compact Gemini-style assistant sheet directly inside Android's
 * system VoiceInteractionSession window so invoking Default Assistant overlays the user's
 * active app without closing or replacing it unless the user explicitly opens Full App.
 */
class AssistantVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {

  private val appContext = context.applicationContext
  private val repository by lazy { AssistantRepository.getInstance(appContext) }
  private val permissionManager by lazy { PermissionManager(appContext) }
  private val toolGateway by lazy { ToolGateway(appContext, permissionManager) }
  private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val overlayOwner = ComposeOverlayOwner()

  private var promptText by mutableStateOf("")
  private var replyText by mutableStateOf("")
  private var isSending by mutableStateOf(false)
  private var isExpanded by mutableStateOf(false)
  private var showRegionSelector by mutableStateOf(false)
  private var latestTaskPlan by mutableStateOf<TaskPlanEntity?>(null)
  private var activeJob: Job? = null

  override fun onCreate() {
    super.onCreate()
    overlayOwner.performCreate()

    sessionScope.launch {
      repository.mainBrain.observeTaskPlans().collect { plans ->
        latestTaskPlan = plans.firstOrNull()
      }
    }
    sessionScope.launch {
      GlobalStopController.stopEpoch.drop(1).collect {
        activeJob?.cancel()
        isSending = false
        toolGateway.dismissPendingConfirmation()
      }
    }
  }

  override fun onCreateContentView(): View {
    return ComposeView(context).apply {
      setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
      overlayOwner.attachToView(this)
      setContent {
        val isScreenShare by ScreenCaptureForegroundService.isRunning.collectAsStateWithLifecycle()
        val latestFrame by ScreenCaptureForegroundService.latestFrameJpeg.collectAsStateWithLifecycle()
        val activeAgents by repository.agentOrchestrator.activeAgents.collectAsStateWithLifecycle()
        val pendingConfirm by toolGateway.pendingConfirmation.collectAsStateWithLifecycle()

        MousomiAiTheme {
          if (showRegionSelector) {
            ScreenRegionSelectorOverlay(
              frameJpegBytes = latestFrame,
              onConfirmRegion = { croppedBytes, note ->
                showRegionSelector = false
                submitPrompt(note.ifBlank { "Analyze selected screen area" }, croppedBytes)
              },
              onCancel = { showRegionSelector = false },
            )
          } else {
            CompactAssistantOverlaySheet(
              promptText = promptText,
              replyText = replyText,
              isSending = isSending,
              isExpanded = isExpanded,
              isScreenShareActive = isScreenShare,
              hasScreenFrame = latestFrame != null,
              isMicActive = false,
              activeAgents = activeAgents,
              activeTaskPlan = latestTaskPlan,
              pendingConfirmation = pendingConfirm,
              onPromptChange = { promptText = it },
              onSubmitPrompt = {
                val frame = if (isScreenShare) latestFrame else null
                submitPrompt(promptText, frame)
              },
              onToggleExpand = { isExpanded = !isExpanded },
              onToggleScreenShare = {
                if (isScreenShare) {
                  ScreenCaptureForegroundService.stop(appContext)
                } else {
                  launchMainActivity(extraRoute = null, requestScreenShare = true)
                }
              },
              onSelectScreenRegion = { showRegionSelector = true },
              onMicClick = { launchMainActivity(extraRoute = "live_assistant", requestScreenShare = false) },
              onLiveClick = { launchMainActivity(extraRoute = "live_assistant", requestScreenShare = false) },
              onOpenFullApp = { launchMainActivity(extraRoute = "home", requestScreenShare = false) },
              onPauseTask = { id -> sessionScope.launch { repository.mainBrain.pausePlan(id) } },
              onResumeTask = { id -> sessionScope.launch { repository.mainBrain.resumePlan(id) } },
              onCancelTask = { id -> sessionScope.launch { repository.mainBrain.cancelPlan(id) } },
              onApproveConfirmation = {
                replyText = toolGateway.approveAndExecutePendingConfirmation().summary
              },
              onDismissConfirmation = { toolGateway.dismissPendingConfirmation() },
              onGlobalStop = { GlobalStopController.triggerGlobalStopAll(appContext) },
              onClose = { finish() },
            )
          }
        }
      }
    }
  }

  override fun onShow(args: Bundle?, showFlags: Int) {
    super.onShow(args, showFlags)
    _isSessionActive.value = true
    overlayOwner.performResume()
  }

  override fun onHide() {
    _isSessionActive.value = false
    overlayOwner.performPause()
    super.onHide()
  }

  override fun onDestroy() {
    _isSessionActive.value = false
    activeJob?.cancel()
    sessionScope.cancel()
    overlayOwner.performDestroy()
    super.onDestroy()
  }

  private fun submitPrompt(rawPrompt: String, screenFrameBytes: ByteArray?) {
    val clean = rawPrompt.trim()
    if (clean.isEmpty() && screenFrameBytes == null) return
    promptText = ""
    isSending = true
    isExpanded = true

    activeJob?.cancel()
    activeJob =
      sessionScope.launch {
        val result =
          repository.generateCompactAssistantReply(
            prompt = clean,
            screenFrameBytes = screenFrameBytes,
          )
        isSending = false
        replyText = result.getOrElse { err -> err.message ?: "Unable to complete request." }
      }
  }

  private fun launchMainActivity(extraRoute: String?, requestScreenShare: Boolean) {
    val launchIntent =
      Intent(context, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (!extraRoute.isNullOrBlank()) {
          putExtra(MainActivity.EXTRA_OPEN_ROUTE, extraRoute)
        }
        if (requestScreenShare) {
          putExtra(MainActivity.EXTRA_REQUEST_SCREEN_SHARE, true)
        }
      }
    runCatching { startAssistantActivity(launchIntent) }
      .onFailure { context.startActivity(launchIntent) }
    finish()
  }

  companion object {
    private val _isSessionActive = MutableStateFlow(false)
    val isSessionActive: StateFlow<Boolean> = _isSessionActive.asStateFlow()
  }
}
