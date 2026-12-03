package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.ui.navigation.MousomiApp
import com.example.ui.theme.MousomiAiTheme

class MainActivity : ComponentActivity() {

  private var launchCompactAssist by mutableStateOf(false)
  private var requestedRoute by mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    parseLaunchIntent(intent)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    setContent {
      MousomiAiTheme {
        MousomiApp(
          initialCompactOverlay = launchCompactAssist,
          requestedExternalRoute = requestedRoute,
          onConsumedExternalLaunch = {
            launchCompactAssist = false
            requestedRoute = null
          },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    parseLaunchIntent(intent)
  }

  private fun parseLaunchIntent(intent: Intent?) {
    if (intent == null) return
    val isAssist = intent.action == Intent.ACTION_ASSIST
    val compactExtra = intent.getBooleanExtra(EXTRA_LAUNCH_COMPACT_OVERLAY, false)
    if (isAssist || compactExtra) {
      launchCompactAssist = true
    }
    intent.getStringExtra(EXTRA_OPEN_ROUTE)?.let { route ->
      requestedRoute = route
    }
  }

  companion object {
    const val EXTRA_LAUNCH_COMPACT_OVERLAY = "extra_launch_compact_overlay"
    const val EXTRA_OPEN_ROUTE = "extra_open_route"
    const val EXTRA_REQUEST_SCREEN_SHARE = "extra_request_screen_share"
  }
}
