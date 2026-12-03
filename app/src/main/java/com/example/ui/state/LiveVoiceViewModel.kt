package com.example.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AiModelOption
import com.example.data.model.AiProvider
import com.example.data.remote.ChatTurnInput
import com.example.data.repository.AssistantRepository
import com.example.domain.tools.GlobalStopController
import com.example.presentation.components.VoiceOrbState
import com.example.services.audio.AudioSessionManager
import com.example.services.audio.VoiceInputHelper
import com.example.services.live.LiveAssistantForegroundService
import com.example.services.live.ScreenCaptureForegroundService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LiveVoiceUiState(
  val orbState: VoiceOrbState = VoiceOrbState.DISCONNECTED,
  val isSessionActive: Boolean = false,
  val sessionSeconds: Int = 0,
  val rmsAmplitude: Float = 0f,
  val liveTranscript: String = "",
  val lastAssistantReply: String = "",
  val errorMessage: String? = null,
  val selectedModel: AiModelOption = AiModelOption.GEMINI_LIVE_API,
  val activeModelLabel: String = AiModelOption.GEMINI_LIVE_API.displayName,
  val hasAiKeyConfigured: Boolean = false,
)

/**
 * Live Assistant ViewModel for speech recognition, Slot 1 AI turns, and shared screen context.
 * Text-to-Speech (TTS) is intentionally excluded in this phase.
 */
class LiveVoiceViewModel(application: Application) : AndroidViewModel(application) {
  private val appContext = application.applicationContext
  private val repository = AssistantRepository.getInstance(appContext)
  private val audioSessionManager = AudioSessionManager(appContext)

  private val _uiState = MutableStateFlow(LiveVoiceUiState())
  val uiState: StateFlow<LiveVoiceUiState> = _uiState.asStateFlow()

  private var voiceHelper: VoiceInputHelper? = null
  private var timerJob: Job? = null
  private var replyJob: Job? = null
  private val historyTurns = mutableListOf<ChatTurnInput>()

  init {
    viewModelScope.launch {
      repository.configStore.snapshot.collect { cfg ->
        val hasKey =
          when (cfg.selectedModel.provider) {
            AiProvider.GEMINI -> cfg.hasGeminiKey
            AiProvider.GROQ -> cfg.hasGroqKey
          }
        val activeLabel =
          if (cfg.selectedModel.provider == AiProvider.GEMINI && cfg.verifiedGeminiModelIdOverride != null) {
            cfg.verifiedGeminiModelIdOverride
          } else {
            cfg.selectedModel.displayName
          }
        _uiState.update {
          it.copy(
            selectedModel = cfg.selectedModel,
            activeModelLabel = activeLabel,
            hasAiKeyConfigured = hasKey,
          )
        }
      }
    }

    viewModelScope.launch {
      GlobalStopController.stopEpoch.drop(1).collect {
        stopSession()
      }
    }
  }

  fun startOrResumeSession() {
    if (!_uiState.value.hasAiKeyConfigured) {
      _uiState.update {
        it.copy(
          orbState = VoiceOrbState.DISCONNECTED,
          errorMessage = "Configure a Gemini or Groq API key in Settings before starting Live Mode.",
        )
      }
      return
    }

    audioSessionManager.requestVoiceFocus()
    runCatching { LiveAssistantForegroundService.start(appContext) }
    startTimerIfNeeded()

    _uiState.update {
      it.copy(
        isSessionActive = true,
        errorMessage = null,
        orbState = VoiceOrbState.LISTENING,
      )
    }
    startListeningTurn()
  }

  fun pauseOrMute() {
    voiceHelper?.stop()
    _uiState.update {
      it.copy(
        orbState = VoiceOrbState.MUTED,
        rmsAmplitude = 0f,
      )
    }
  }

  fun toggleMute() {
    if (_uiState.value.orbState == VoiceOrbState.MUTED) {
      startOrResumeSession()
    } else {
      pauseOrMute()
    }
  }

  fun stopSession() {
    timerJob?.cancel()
    replyJob?.cancel()
    voiceHelper?.stop()
    runCatching { LiveAssistantForegroundService.stop(appContext) }
    audioSessionManager.abandonVoiceFocus()
    _uiState.update {
      it.copy(
        isSessionActive = false,
        orbState = VoiceOrbState.DISCONNECTED,
        rmsAmplitude = 0f,
        sessionSeconds = 0,
      )
    }
  }

  fun askAboutSharedScreenNow() {
    val frame = ScreenCaptureForegroundService.latestFrameJpeg.value
    if (frame == null) {
      _uiState.update {
        it.copy(errorMessage = "No active screen frame captured yet. Ensure Screen Share is active and not paused.")
      }
      return
    }
    processUserUtterance(
      userText = "Look at my current screen and briefly explain what is shown or how to help.",
      explicitScreenFrame = frame,
    )
  }

  fun askAboutCroppedScreenRegion(regionJpegBytes: ByteArray, note: String = "") {
    val prompt =
      note.trim().ifBlank { "Inspect only this selected screen region and explain or solve what is shown." }
    processUserUtterance(
      userText = prompt,
      explicitScreenFrame = regionJpegBytes,
    )
  }

  fun submitTextTurnToLive(prompt: String) {
    val trimmed = prompt.trim()
    if (trimmed.isEmpty()) return
    processUserUtterance(trimmed)
  }

  fun setOrbPreviewState(state: VoiceOrbState) {
    when (state) {
      VoiceOrbState.DISCONNECTED -> stopSession()
      VoiceOrbState.MUTED -> pauseOrMute()
      VoiceOrbState.LISTENING -> startOrResumeSession()
      else -> _uiState.update { it.copy(orbState = state) }
    }
  }

  fun clearError() {
    _uiState.update { it.copy(errorMessage = null) }
  }

  private fun startListeningTurn() {
    val helper =
      VoiceInputHelper(
        context = appContext,
        onReadyForSpeech = {
          _uiState.update { it.copy(orbState = VoiceOrbState.LISTENING, errorMessage = null) }
        },
        onRmsChanged = { level ->
          _uiState.update { it.copy(rmsAmplitude = level) }
        },
        onPartialResult = { partial ->
          _uiState.update { it.copy(liveTranscript = partial) }
        },
        onFinalResult = { text ->
          processUserUtterance(text)
        },
        onError = { msg ->
          _uiState.update {
            it.copy(
              orbState = if (it.isSessionActive) VoiceOrbState.MUTED else VoiceOrbState.DISCONNECTED,
              rmsAmplitude = 0f,
              errorMessage = msg,
            )
          }
        },
      )
    voiceHelper?.stop()
    voiceHelper = helper
    helper.startListening()
  }

  private fun processUserUtterance(
    userText: String,
    explicitScreenFrame: ByteArray? = null,
  ) {
    voiceHelper?.stop()
    replyJob?.cancel()
    replyJob =
      viewModelScope.launch {
        _uiState.update {
          it.copy(
            isSessionActive = true,
            orbState = VoiceOrbState.THINKING,
            liveTranscript = userText,
            rmsAmplitude = 0f,
            errorMessage = null,
          )
        }

        val frame =
          explicitScreenFrame
            ?: if (ScreenCaptureForegroundService.isRunning.value && !ScreenCaptureForegroundService.isPaused.value) {
              ScreenCaptureForegroundService.latestFrameJpeg.value
            } else {
              null
            }

        val replyResult =
          repository.generateLiveVoiceReply(
            spokenPrompt = userText,
            model = _uiState.value.selectedModel,
            screenFrameBytes = frame,
            historyTurns = historyTurns,
          )

        replyResult
          .onSuccess { reply ->
            historyTurns.add(ChatTurnInput(role = "user", text = userText))
            historyTurns.add(ChatTurnInput(role = "model", text = reply))
            _uiState.update {
              it.copy(
                lastAssistantReply = reply,
                orbState = VoiceOrbState.SPEAKING,
              )
            }
          }
          .onFailure { err ->
            _uiState.update {
              it.copy(
                orbState = VoiceOrbState.MUTED,
                errorMessage = err.message ?: "Live assistant request failed.",
              )
            }
          }
      }
  }

  private fun startTimerIfNeeded() {
    if (timerJob?.isActive == true) return
    timerJob =
      viewModelScope.launch {
        while (true) {
          delay(1000L)
          _uiState.update { it.copy(sessionSeconds = it.sessionSeconds + 1) }
        }
      }
  }

  override fun onCleared() {
    stopSession()
    super.onCleared()
  }
}
