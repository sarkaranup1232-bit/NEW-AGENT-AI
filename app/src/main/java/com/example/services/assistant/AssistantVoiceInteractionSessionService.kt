package com.example.services.assistant

import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

/**
 * Creates VoiceInteractionSession instances when Android invokes the system assistant gesture.
 */
class AssistantVoiceInteractionSessionService : VoiceInteractionSessionService() {
  override fun onNewSession(args: Bundle?): VoiceInteractionSession {
    return AssistantVoiceInteractionSession(this)
  }
}
