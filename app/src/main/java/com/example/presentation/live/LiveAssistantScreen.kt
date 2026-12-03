package com.example.presentation.live

import android.Manifest
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ScreenShare
import androidx.compose.material.icons.automirrored.rounded.StopScreenShare
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.presentation.components.ScreenRegionSelectorOverlay
import com.example.presentation.components.VoiceOrb
import com.example.presentation.components.VoiceOrbState
import com.example.security.PermissionGrantStatus
import com.example.security.PermissionManager
import com.example.security.RuntimePermissionType
import com.example.services.audio.AudioRoute
import com.example.services.audio.AudioSessionManager
import com.example.services.live.ScreenCaptureForegroundService
import com.example.ui.components.MousomiSparkleLogo
import com.example.ui.state.LiveVoiceViewModel
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
fun LiveAssistantScreen(
  permissionManager: PermissionManager,
  audioSessionManager: AudioSessionManager,
  reducedMotion: Boolean,
  onOpenPermissionManager: () -> Unit,
  onOpenSettings: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
  liveViewModel: LiveVoiceViewModel = viewModel(),
) {
  BackHandler {
    liveViewModel.stopSession()
    onClose()
  }

  val context = LocalContext.current
  val permissionSnapshot by permissionManager.snapshot.collectAsStateWithLifecycle()
  val isScreenShareActive by ScreenCaptureForegroundService.isRunning.collectAsStateWithLifecycle()
  val isScreenSharePaused by ScreenCaptureForegroundService.isPaused.collectAsStateWithLifecycle()
  val hasScreenFrame by ScreenCaptureForegroundService.latestFrameJpeg.collectAsStateWithLifecycle()
  val audioRoute by audioSessionManager.currentRoute.collectAsStateWithLifecycle()
  val liveState by liveViewModel.uiState.collectAsStateWithLifecycle()

  val micGranted =
    permissionSnapshot.statusOf(RuntimePermissionType.RECORD_AUDIO) == PermissionGrantStatus.GRANTED

  var liveBannerNotice by remember { mutableStateOf<String?>(null) }
  var showRegionSelector by remember { mutableStateOf(false) }

  LaunchedEffect(liveBannerNotice) {
    if (liveBannerNotice != null) {
      delay(3000)
      liveBannerNotice = null
    }
  }

  DisposableEffect(Unit) {
    permissionManager.refresh(context as? Activity)
    onDispose {
      liveViewModel.stopSession()
    }
  }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
      permissionManager.markRequested(Manifest.permission.RECORD_AUDIO, context as? Activity)
      if (granted) {
        liveViewModel.startOrResumeSession()
      } else {
        liveViewModel.pauseOrMute()
        liveBannerNotice = "Microphone denied — grant permission to start voice loop"
      }
    }

  val mediaProjectionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
      if (result.resultCode == Activity.RESULT_OK && result.data != null) {
        ScreenCaptureForegroundService.start(context, result.resultCode, result.data!!)
        permissionManager.refresh(context as? Activity)
        liveBannerNotice = "Screen share active — frames available to Live"
      } else {
        liveBannerNotice = "Screen share consent cancelled"
      }
    }

  fun toggleScreenShare() {
    if (isScreenShareActive) {
      ScreenCaptureForegroundService.stop(context)
      liveBannerNotice = "Screen share stopped"
    } else {
      val intent = permissionManager.createMediaProjectionConsentIntent()
      if (intent != null) {
        mediaProjectionLauncher.launch(intent)
      } else {
        liveBannerNotice = "MediaProjection unavailable on this device"
      }
    }
  }

  fun toggleMicOrSession() {
    if (!micGranted) {
      micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
      return
    }
    if (!liveState.isSessionActive || liveState.orbState == VoiceOrbState.DISCONNECTED) {
      liveViewModel.startOrResumeSession()
    } else {
      liveViewModel.toggleMute()
    }
  }

  val orbState = liveState.orbState
  val mins = liveState.sessionSeconds / 60
  val secs = liveState.sessionSeconds % 60
  val formattedTimer = "%02d:%02d".format(mins, secs)

  val statusBadgeText =
    when (orbState) {
      VoiceOrbState.LISTENING -> "Live Listening • $formattedTimer"
      VoiceOrbState.THINKING -> "Thinking • $formattedTimer"
      VoiceOrbState.SPEAKING -> "Reply Ready • $formattedTimer"
      VoiceOrbState.MUTED -> if (micGranted) "Mic Muted" else "Mic Permission Needed"
      VoiceOrbState.DISCONNECTED ->
        if (liveState.hasAiKeyConfigured) "Ready • Tap Orb to Start" else "API Key Required"
    }

  val statusDotColor by
    animateColorAsState(
      targetValue =
        when (orbState) {
          VoiceOrbState.LISTENING -> NeonCyan
          VoiceOrbState.THINKING -> GoldAccent
          VoiceOrbState.SPEAKING -> NeonMagenta
          VoiceOrbState.MUTED -> TextMuted
          VoiceOrbState.DISCONNECTED -> ElectricBlue
        },
      label = "live_status_color",
    )

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(Color(0xFF000000))
        .windowInsetsPadding(WindowInsets.statusBars)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .testTag("live_assistant_screen"),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .widthIn(max = 600.dp)
          .padding(horizontal = 16.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // TOP CONTROLS: Screen Share toggle | Session status | Speaker toggle
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Surface(
          shape = RoundedCornerShape(50),
          color = if (isScreenShareActive) NeonCyan.copy(alpha = 0.16f) else SurfaceDark,
          border =
            BorderStroke(
              1.dp,
              if (isScreenShareActive) NeonCyan else ElectricBlue.copy(alpha = 0.55f),
            ),
          modifier =
            Modifier.clip(RoundedCornerShape(50))
              .clickable { toggleScreenShare() }
              .minimumInteractiveComponentSize()
              .testTag("live_top_screen_share"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector =
                if (isScreenShareActive) {
                  Icons.AutoMirrored.Rounded.StopScreenShare
                } else {
                  Icons.AutoMirrored.Rounded.ScreenShare
                },
              contentDescription = "Screen Share",
              tint = if (isScreenShareActive) NeonCyan else TextPrimary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = if (isScreenShareActive) "Sharing" else "Share",
              style = MaterialTheme.typography.labelMedium,
              color = if (isScreenShareActive) NeonCyan else TextPrimary,
            )
          }
        }

        // Truthful Session Status pill
        Surface(
          shape = RoundedCornerShape(50),
          color = SurfaceDark.copy(alpha = 0.92f),
          border =
            BorderStroke(
              1.dp,
              Brush.horizontalGradient(listOf(ElectricBlue.copy(alpha = 0.6f), NeonPurple.copy(alpha = 0.6f))),
            ),
          modifier = Modifier.testTag("live_session_status"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier.size(8.dp).clip(CircleShape).background(statusDotColor),
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
              text = statusBadgeText,
              style = MaterialTheme.typography.labelSmall,
              color = TextPrimary,
              maxLines = 1,
            )
          }
        }

        val isSpeaker = audioRoute == AudioRoute.SPEAKER
        Surface(
          shape = CircleShape,
          color = SurfaceDark,
          border =
            BorderStroke(
              1.dp,
              if (isSpeaker) NeonCyan.copy(alpha = 0.7f) else TextMuted.copy(alpha = 0.45f),
            ),
          modifier =
            Modifier.size(44.dp)
              .clip(CircleShape)
              .clickable {
                val next = audioSessionManager.toggleSpeakerRoute()
                liveBannerNotice =
                  if (next == AudioRoute.SPEAKER) "Speaker output selected" else "Earpiece/Default output selected"
              }
              .testTag("live_speaker_toggle"),
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
              imageVector =
                if (isSpeaker) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
              contentDescription = "Toggle speaker output",
              tint = if (isSpeaker) NeonCyan else TextSecondary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.weight(0.45f))

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
      ) {
        MousomiSparkleLogo(
          breatheScale = 1f,
          orbitPhase = 0f,
          modifier = Modifier.size(32.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
          Text(
            text = "MOUSOMI Live",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = TextPrimary,
          )
          Text(
            text = "Voice & Screen Loop (${liveState.activeModelLabel})",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      // State indicator pills
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
      ) {
        VoiceOrbState.entries.forEach { stateOption ->
          val selected = orbState == stateOption
          Surface(
            shape = RoundedCornerShape(50),
            color = if (selected) RoyalViolet.copy(alpha = 0.28f) else SurfaceDark,
            border =
              BorderStroke(
                1.dp,
                if (selected) NeonCyan else Color.White.copy(alpha = 0.14f),
              ),
            modifier =
              Modifier.clip(RoundedCornerShape(50))
                .clickable {
                  if (stateOption == VoiceOrbState.LISTENING && !micGranted) {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                  } else {
                    liveViewModel.setOrbPreviewState(stateOption)
                  }
                }
                .testTag("live_state_${stateOption.name.lowercase()}"),
          ) {
            Text(
              text = stateOption.displayLabel,
              style = MaterialTheme.typography.labelSmall,
              color = if (selected) NeonCyan else TextSecondary,
              modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.weight(0.4f))

      // Central Voice Orb
      VoiceOrb(
        state = orbState,
        reducedMotion = reducedMotion,
        onClick = { toggleMicOrSession() },
        modifier = Modifier.size(196.dp).testTag("live_central_orb"),
      )

      Spacer(modifier = Modifier.height(14.dp))

      // Transcript / Spoken Reply / Helpful Status
      if (liveState.liveTranscript.isNotBlank() || liveState.lastAssistantReply.isNotBlank()) {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = SurfaceDark.copy(alpha = 0.88f),
          border = BorderStroke(0.85.dp, Color.White.copy(alpha = 0.10f)),
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            if (liveState.liveTranscript.isNotBlank()) {
              Text(
                text = "You: ${liveState.liveTranscript}",
                style = MaterialTheme.typography.labelMedium,
                color = NeonCyan,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (liveState.lastAssistantReply.isNotBlank()) {
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = liveState.lastAssistantReply,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      } else {
        Text(
          text =
            when (orbState) {
              VoiceOrbState.LISTENING -> "Speak naturally — I'm listening"
              VoiceOrbState.THINKING -> "Generating response…"
              VoiceOrbState.SPEAKING -> "Reply ready • TTS excluded in this phase"
              VoiceOrbState.MUTED ->
                if (micGranted) "Microphone paused — tap orb to resume" else "Grant microphone permission to talk"
              VoiceOrbState.DISCONNECTED ->
                if (liveState.hasAiKeyConfigured) "Tap the glowing orb to start MOUSOMI Live"
                else "Add a Gemini or Groq API key in Settings to connect"
            },
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(horizontal = 16.dp),
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Screen Share Controls Pill ("Share screen with Live" / Pause / Ask About Screen)
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = SurfaceDark.copy(alpha = 0.92f),
          border =
            BorderStroke(
              1.1.dp,
              Brush.horizontalGradient(listOf(NeonCyan.copy(alpha = 0.65f), NeonMagenta.copy(alpha = 0.65f))),
            ),
          modifier =
            Modifier.clip(RoundedCornerShape(18.dp))
              .clickable { toggleScreenShare() }
              .minimumInteractiveComponentSize()
              .testTag("share_screen_with_live_prompt"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector =
                if (isScreenShareActive) {
                  Icons.AutoMirrored.Rounded.StopScreenShare
                } else {
                  Icons.AutoMirrored.Rounded.ScreenShare
                },
              contentDescription = null,
              tint = NeonCyan,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text =
                if (isScreenShareActive) {
                  if (isScreenSharePaused) "Screen Paused • Stop" else "Sharing Screen • Stop"
                } else {
                  stringResource(R.string.live_share_screen_prompt)
                },
              style = MaterialTheme.typography.labelLarge,
              color = TextPrimary,
            )
          }
        }

        if (isScreenShareActive) {
          Surface(
            shape = CircleShape,
            color = SurfaceElevated,
            border = BorderStroke(0.9.dp, GoldAccent.copy(alpha = 0.6f)),
            modifier =
              Modifier.size(42.dp)
                .clip(CircleShape)
                .clickable { ScreenCaptureForegroundService.togglePause(context) }
                .testTag("live_pause_screen_share"),
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
              Icon(
                imageVector = if (isScreenSharePaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                contentDescription = if (isScreenSharePaused) "Resume screen share" else "Pause screen share",
                tint = GoldAccent,
                modifier = Modifier.size(20.dp),
              )
            }
          }

          if (hasScreenFrame != null && liveState.hasAiKeyConfigured) {
            Surface(
              shape = RoundedCornerShape(50),
              color = ElectricBlue.copy(alpha = 0.22f),
              border = BorderStroke(0.9.dp, NeonCyan.copy(alpha = 0.7f)),
              modifier =
                Modifier.clip(RoundedCornerShape(50))
                  .clickable { liveViewModel.askAboutSharedScreenNow() }
                  .testTag("live_ask_about_screen"),
            ) {
              Text(
                text = "Ask Screen",
                style = MaterialTheme.typography.labelMedium,
                color = NeonCyan,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              )
            }
            Surface(
              shape = RoundedCornerShape(50),
              color = SurfaceElevated,
              border = BorderStroke(0.9.dp, NeonMagenta.copy(alpha = 0.7f)),
              modifier =
                Modifier.clip(RoundedCornerShape(50))
                  .clickable { showRegionSelector = true }
                  .testTag("live_crop_screen_region"),
            ) {
              Icon(
                imageVector = Icons.Rounded.CropFree,
                contentDescription = "Select screen region",
                tint = NeonMagenta,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp).size(18.dp),
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.weight(0.45f))

      val activeNotice = liveState.errorMessage ?: liveBannerNotice
      AnimatedVisibility(
        visible = activeNotice != null,
        enter = fadeIn(),
        exit = fadeOut(),
      ) {
        activeNotice?.let { notice ->
          Surface(
            shape = RoundedCornerShape(50),
            color = SurfaceElevated,
            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.5f)),
            modifier =
              Modifier.padding(bottom = 8.dp)
                .clickable {
                  if (!liveState.hasAiKeyConfigured) onOpenSettings()
                  liveViewModel.clearError()
                  liveBannerNotice = null
                },
          ) {
            Text(
              text = notice,
              style = MaterialTheme.typography.labelMedium,
              color = TextPrimary,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
          }
        }
      }

      // BOTTOM CONTROL BAR
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(SurfaceDark.copy(alpha = 0.90f))
            .border(
              width = 1.1.dp,
              brush = Brush.horizontalGradient(listOf(ElectricBlue.copy(alpha = 0.65f), NeonMagenta.copy(alpha = 0.65f))),
              shape = RoundedCornerShape(32.dp),
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
      ) {
        LiveControlCircleButton(
          icon = Icons.Rounded.Add,
          contentDescription = "Permissions and setup",
          tint = TextPrimary,
          active = false,
          onClick = onOpenPermissionManager,
          testTag = "live_bottom_plus",
        )

        LiveControlCircleButton(
          icon =
            if (isScreenShareActive) {
              Icons.AutoMirrored.Rounded.StopScreenShare
            } else {
              Icons.AutoMirrored.Rounded.ScreenShare
            },
          contentDescription = "Toggle screen share",
          tint = if (isScreenShareActive) NeonCyan else TextPrimary,
          active = isScreenShareActive,
          onClick = { toggleScreenShare() },
          testTag = "live_bottom_screen_share",
        )

        VoiceOrb(
          state = orbState,
          reducedMotion = reducedMotion,
          onClick = { toggleMicOrSession() },
          modifier = Modifier.size(56.dp).testTag("live_bottom_orb"),
        )

        val isMuted = orbState == VoiceOrbState.MUTED || !micGranted
        LiveControlCircleButton(
          icon = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
          contentDescription = if (isMuted) "Unmute microphone" else "Mute microphone",
          tint = if (isMuted) NeonMagenta else NeonCyan,
          active = !isMuted,
          onClick = { toggleMicOrSession() },
          testTag = "live_bottom_mic",
        )

        LiveControlCircleButton(
          icon = Icons.Rounded.Close,
          contentDescription = "Close Live Assistant",
          tint = TextPrimary,
          active = false,
          onClick = {
            liveViewModel.stopSession()
            onClose()
          },
          testTag = "live_bottom_close",
        )
      }

      Spacer(modifier = Modifier.height(6.dp))
    }

    if (showRegionSelector) {
      ScreenRegionSelectorOverlay(
        frameJpegBytes = hasScreenFrame,
        onConfirmRegion = { croppedBytes, note ->
          showRegionSelector = false
          liveViewModel.askAboutCroppedScreenRegion(croppedBytes, note)
        },
        onCancel = { showRegionSelector = false },
      )
    }
  }
}

@Composable
private fun LiveControlCircleButton(
  icon: ImageVector,
  contentDescription: String,
  tint: Color,
  active: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  Box(
    modifier =
      Modifier.size(48.dp)
        .clip(CircleShape)
        .background(if (active) NeonCyan.copy(alpha = 0.16f) else SurfaceElevated)
        .border(
          width = 1.dp,
          color = if (active) NeonCyan.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.12f),
          shape = CircleShape,
        )
        .clickable(onClick = onClick)
        .testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint = tint,
      modifier = Modifier.size(22.dp),
    )
  }
}
