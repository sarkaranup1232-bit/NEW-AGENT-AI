package com.example.services.assistant

import android.service.voice.VoiceInteractionService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * System VoiceInteractionService entrypoint for Default Assistant integration.
 * Remains passive until the user sets MOUSOMI AI as the Default Assistant in Android Settings.
 */
class AssistantVoiceInteractionService : VoiceInteractionService() {

  override fun onReady() {
    super.onReady()
    _isServiceReady.value = true
  }

  override fun onShutdown() {
    _isServiceReady.value = false
    super.onShutdown()
  }

  companion object {
    private val _isServiceReady = MutableStateFlow(false)
    val isServiceReady: StateFlow<Boolean> = _isServiceReady.asStateFlow()
  }
}
