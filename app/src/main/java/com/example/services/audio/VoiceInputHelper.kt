package com.example.services.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

class VoiceInputHelper(
  private val context: Context,
  private val onReadyForSpeech: () -> Unit = {},
  private val onRmsChanged: (Float) -> Unit = {},
  private val onPartialResult: (String) -> Unit = {},
  private val onFinalResult: (String) -> Unit,
  private val onError: (String) -> Unit,
) {
  private var recognizer: SpeechRecognizer? = null
  private var isActive = false

  fun startListening(locale: Locale = Locale.getDefault()): Boolean {
    if (!SpeechRecognizer.isRecognitionAvailable(context)) {
      onError("On-device/system speech recognition is unavailable on this device.")
      return false
    }
    stop()
    return runCatching {
      val sr = SpeechRecognizer.createSpeechRecognizer(context)
      sr.setRecognitionListener(
        object : RecognitionListener {
          override fun onReadyForSpeech(params: Bundle?) {
            isActive = true
            onReadyForSpeech()
          }

          override fun onBeginningOfSpeech() {}

          override fun onRmsChanged(rmsdB: Float) {
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            onRmsChanged(normalized)
          }

          override fun onBufferReceived(buffer: ByteArray?) {}

          override fun onEndOfSpeech() {
            isActive = false
          }

          override fun onError(error: Int) {
            isActive = false
            onError(mapSpeechError(error))
          }

          override fun onResults(results: Bundle?) {
            isActive = false
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = matches?.firstOrNull()?.trim().orEmpty()
            if (text.isNotEmpty()) {
              onFinalResult(text)
            } else {
              onError("No speech recognized. Please try again.")
            }
          }

          override fun onPartialResults(partialResults: Bundle?) {
            val partial =
              partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (partial.isNotEmpty()) {
              onPartialResult(partial)
            }
          }

          override fun onEvent(eventType: Int, params: Bundle?) {}
        },
      )

      val intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
          putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
          putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
          putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
          putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
      recognizer = sr
      sr.startListening(intent)
      true
    }.getOrElse { err ->
      onError(err.message ?: "Failed to start SpeechRecognizer.")
      false
    }
  }

  fun stop() {
    isActive = false
    runCatching {
      recognizer?.stopListening()
      recognizer?.cancel()
      recognizer?.destroy()
    }
    recognizer = null
  }

  fun isListening(): Boolean = isActive

  companion object {
    fun mapSpeechError(errorCode: Int): String =
      when (errorCode) {
        SpeechRecognizer.ERROR_AUDIO -> "Microphone audio recording error."
        SpeechRecognizer.ERROR_CLIENT -> "Speech recognizer stopped."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
          "Network error during speech recognition."
        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Speak clearly and try again."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy."
        SpeechRecognizer.ERROR_SERVER -> "Speech recognition service error."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
        else -> "Speech recognition error ($errorCode)."
      }
  }
}
