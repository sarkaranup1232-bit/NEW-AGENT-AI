package com.example.services.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AudioRoute {
  EARPIECE_OR_DEFAULT,
  SPEAKER,
  BLUETOOTH,
}

/**
 * Manages audio routing preferences and audio focus readiness for MOUSOMI AI.
 * Audio capture and remote Gemini Live streaming are reserved for the Data Integration phase.
 */
class AudioSessionManager(private val context: Context) {

  private val audioManager: AudioManager? =
    context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

  private val _currentRoute = MutableStateFlow(AudioRoute.SPEAKER)
  val currentRoute: StateFlow<AudioRoute> = _currentRoute.asStateFlow()

  private val _hasAudioFocus = MutableStateFlow(false)
  val hasAudioFocus: StateFlow<Boolean> = _hasAudioFocus.asStateFlow()

  private var focusRequest: AudioFocusRequest? = null

  fun isMicrophonePermitted(): Boolean {
    return ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
      PackageManager.PERMISSION_GRANTED
  }

  fun isBluetoothRoutingAvailable(): Boolean {
    val hasBtPerm =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
          PackageManager.PERMISSION_GRANTED
      } else {
        true
      }
    if (!hasBtPerm) return false
    val devices = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) ?: return false
    return devices.any {
      it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
          it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
    }
  }

  fun toggleSpeakerRoute(): AudioRoute {
    val next =
      if (_currentRoute.value == AudioRoute.SPEAKER) {
        AudioRoute.EARPIECE_OR_DEFAULT
      } else {
        AudioRoute.SPEAKER
      }
    _currentRoute.value = next
    applySpeakerState(next == AudioRoute.SPEAKER)
    return next
  }

  @Suppress("DEPRECATION")
  private fun applySpeakerState(speakerOn: Boolean) {
    runCatching {
      audioManager?.isSpeakerphoneOn = speakerOn
    }
  }

  fun requestVoiceFocus(): Boolean {
    val am = audioManager ?: return false
    val granted =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val req =
          AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
              AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
            )
            .build()
        focusRequest = req
        am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
      } else {
        @Suppress("DEPRECATION")
        am.requestAudioFocus(
          null,
          AudioManager.STREAM_VOICE_CALL,
          AudioManager.AUDIOFOCUS_GAIN_TRANSIENT,
        ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
      }
    _hasAudioFocus.value = granted
    return granted
  }

  fun abandonVoiceFocus() {
    val am = audioManager ?: return
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        focusRequest?.let { am.abandonAudioFocusRequest(it) }
      } else {
        @Suppress("DEPRECATION")
        am.abandonAudioFocus(null)
      }
    }
    focusRequest = null
    _hasAudioFocus.value = false
  }
}
