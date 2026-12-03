package com.example.services.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * User-activated AccessibilityService scaffold for MOUSOMI AI.
 * Strictly respects privacy: does NOT inspect or collect unrelated window content.
 */
class AssistantAccessibilityService : AccessibilityService() {

  override fun onServiceConnected() {
    super.onServiceConnected()
    _isConnected.value = true
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    // Intentionally a no-op until user-authorized assistant actions are implemented in a later phase.
  }

  override fun onInterrupt() {
    // No active actions to interrupt.
  }

  override fun onUnbind(intent: android.content.Intent?): Boolean {
    _isConnected.value = false
    return super.onUnbind(intent)
  }

  override fun onDestroy() {
    _isConnected.value = false
    super.onDestroy()
  }

  companion object {
    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
  }
}
