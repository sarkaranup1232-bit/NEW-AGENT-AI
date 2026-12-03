package com.example.presentation.home

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ScreenShare
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.local.ConversationEntity
import com.example.data.local.TaskPlanEntity
import com.example.data.model.AiModelOption
import com.example.data.model.AttachmentItem
import com.example.data.model.ModelAvailabilityCheck
import com.example.data.model.PendingConfirmationRequest
import com.example.data.model.TaskPlanStatus
import com.example.presentation.components.FeatureCardsGrid
import com.example.presentation.components.FloatingInputBar
import com.example.security.PermissionManager
import com.example.services.audio.VoiceInputHelper
import com.example.services.live.ScreenCaptureForegroundService
import com.example.ui.components.HeroSection
import com.example.ui.components.MousomiTopBar
import com.example.ui.state.ChatMessageUi
import com.example.ui.state.FeatureCardType
import com.example.ui.state.HomeUiState
import com.example.ui.theme.AmbientNavy
import com.example.ui.theme.AmbientViolet
import com.example.ui.theme.AmoledBackground
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatbotHomeScreen(
  uiState: HomeUiState,
  messages: List<ChatMessageUi>,
  conversations: List<ConversationEntity> = emptyList(),
  activeTaskPlan: TaskPlanEntity? = null,
  pendingConfirmation: PendingConfirmationRequest? = null,
  modelAvailabilityAlert: ModelAvailabilityCheck? = null,
  effectiveReducedMotion: Boolean,
  permissionManager: PermissionManager,
  onOpenDrawer: () -> Unit,
  onToggleModelMenu: (Boolean) -> Unit,
  onSelectModel: (AiModelOption) -> Unit,
  onOpenSettings: () -> Unit,
  onSelectFeature: (FeatureCardType) -> Unit,
  onOpenSearchMode: (String) -> Unit,
  onOpenLensMode: () -> Unit,
  onOpenConversation: (Long) -> Unit = {},
  onDeleteConversation: (Long) -> Unit = {},
  onConfirmVerifiedModel: (String) -> Unit = {},
  onDismissModelAlert: () -> Unit = {},
  onPauseTaskPlan: (Long) -> Unit = {},
  onResumeTaskPlan: (Long) -> Unit = {},
  onCancelTaskPlan: (Long) -> Unit = {},
  onApproveToolConfirmation: () -> Unit = {},
  onDismissToolConfirmation: () -> Unit = {},
  onOpenCompactOverlay: () -> Unit = {},
  onOpenScreenRegionSelector: () -> Unit = {},
  onPromptChange: (String) -> Unit,
  onSubmitPrompt: (ByteArray?) -> Unit,
  onRetryLastTurn: () -> Unit,
  onNewChat: () -> Unit,
  onAddUris: (List<android.net.Uri>) -> Unit,
  onRemoveAttachment: (String) -> Unit,
  onToggleScreenFrameAttach: (Boolean) -> Unit,
  onOpenAttachmentSheet: () -> Unit,
  onDismissAttachmentSheet: () -> Unit,
  onSetMicActive: (Boolean) -> Unit,
  onShowFeedback: (String) -> Unit,
  onLaunchLiveOrb: () -> Unit,
  onClearFeedback: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val isScreenShareActive by ScreenCaptureForegroundService.isRunning.collectAsStateWithLifecycle()
  val latestScreenFrame by ScreenCaptureForegroundService.latestFrameJpeg.collectAsStateWithLifecycle()

  LaunchedEffect(uiState.uiFeedbackMessage) {
    if (uiState.uiFeedbackMessage != null) {
      delay(3200)
      onClearFeedback()
    }
  }

  // Zero-permission Photo Picker for Gallery images
  val photoPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 4),
    ) { uris ->
      if (uris.isNotEmpty()) {
        onAddUris(uris)
      }
    }

  val filePickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
      if (uris.isNotEmpty()) {
        onAddUris(uris)
      }
    }

  val mediaProjectionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
      if (result.resultCode == Activity.RESULT_OK && result.data != null) {
        ScreenCaptureForegroundService.start(context, result.resultCode, result.data!!)
        permissionManager.refresh(context as? Activity)
        onToggleScreenFrameAttach(true)
        onShowFeedback("Screen sharing started — screen frame attached")
      } else {
        onShowFeedback("Screen sharing permission cancelled")
      }
    }

  val voiceHelper =
    remember(context) {
      VoiceInputHelper(
        context = context,
        onReadyForSpeech = { onSetMicActive(true) },
        onPartialResult = { partial -> onPromptChange(partial) },
        onFinalResult = { text ->
          onSetMicActive(false)
          onPromptChange(text)
        },
        onError = { err ->
          onSetMicActive(false)
          onShowFeedback(err)
        },
      )
    }

  DisposableEffect(voiceHelper) {
    onDispose { voiceHelper.stop() }
  }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
      permissionManager.markRequested(Manifest.permission.RECORD_AUDIO, context as? Activity)
      if (granted) {
        voiceHelper.startListening()
      } else {
        onShowFeedback("Microphone permission is needed for voice input")
      }
    }

  fun toggleHomeMic() {
    if (voiceHelper.isListening() || uiState.isMicHighlighted) {
      voiceHelper.stop()
      onSetMicActive(false)
      return
    }
    val hasMic =
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    if (hasMic) {
      voiceHelper.startListening()
    } else {
      micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
  }

  var entranceVisible by remember { mutableStateOf(effectiveReducedMotion) }
  LaunchedEffect(Unit) {
    entranceVisible = true
  }

  val shimmerProgress: Float =
    if (effectiveReducedMotion) {
      0.35f
    } else {
      val shimmerTransition = rememberInfiniteTransition(label = "home_border_shimmer")
      val progress by
        shimmerTransition.animateFloat(
          initialValue = 0f,
          targetValue = 1f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = 6800, easing = LinearEasing),
              repeatMode = RepeatMode.Restart,
            ),
          label = "home_shimmer_progress",
        )
      progress
    }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(AmoledBackground)
        .drawBehind {
          drawCircle(
            brush =
              Brush.radialGradient(
                colors =
                  listOf(
                    AmbientNavy.copy(alpha = 0.85f),
                    ElectricBlue.copy(alpha = 0.07f),
                    Color.Transparent,
                  ),
                center = Offset(size.width * 0.18f, size.height * 0.22f),
                radius = size.maxDimension * 0.58f,
              ),
            center = Offset(size.width * 0.18f, size.height * 0.22f),
            radius = size.maxDimension * 0.58f,
          )
          drawCircle(
            brush =
              Brush.radialGradient(
                colors =
                  listOf(
                    AmbientViolet.copy(alpha = 0.88f),
                    RoyalViolet.copy(alpha = 0.08f),
                    Color.Transparent,
                  ),
                center = Offset(size.width * 0.86f, size.height * 0.30f),
                radius = size.maxDimension * 0.56f,
              ),
            center = Offset(size.width * 0.86f, size.height * 0.30f),
            radius = size.maxDimension * 0.56f,
          )
        }
        .windowInsetsPadding(WindowInsets.statusBars)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .imePadding(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().widthIn(max = 600.dp),
    ) {
      MousomiTopBar(
        selectedModel = uiState.selectedModel,
        selectedModelLabel = uiState.topBarModelLabel,
        isModelMenuExpanded = uiState.isModelMenuExpanded,
        onOpenMenu = onOpenDrawer,
        onToggleModelMenu = onToggleModelMenu,
        onSelectModel = onSelectModel,
        onOpenSettings = onOpenSettings,
      )

      if (messages.isEmpty()) {
        // Hero Greeting + 2x2 Feature Cards + Quick AI Search & Lens Pills
        BoxWithConstraints(
          modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
          val availableHeight = maxHeight
          val isCompactHeight = availableHeight < 520.dp

          Column(
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = availableHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            if (!isCompactHeight) {
              Spacer(modifier = Modifier.weight(0.26f))
            } else {
              Spacer(modifier = Modifier.height(6.dp))
            }

            AnimatedVisibility(
              visible = entranceVisible,
              enter = fadeIn(tween(320)) + slideInVertically(tween(320)) { -it / 12 },
            ) {
              HeroSection(
                reducedMotion = effectiveReducedMotion,
                compactMode = isCompactHeight,
              )
            }

            Spacer(modifier = Modifier.height(if (isCompactHeight) 14.dp else 24.dp))

            AnimatedVisibility(
              visible = entranceVisible,
              enter =
                fadeIn(tween(380, delayMillis = 45)) +
                  slideInVertically(tween(380, delayMillis = 45)) { it / 14 },
            ) {
              FeatureCardsGrid(
                selectedFeature = uiState.selectedFeature,
                shimmerProgress = shimmerProgress,
                onFeatureClick = { feature ->
                  if (feature == FeatureCardType.DEEP_RESEARCH && uiState.promptInput.isNotBlank()) {
                    onOpenSearchMode(uiState.promptInput)
                  } else {
                    onSelectFeature(feature)
                  }
                },
              )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Quick launch strip for AI Web Search & Visual Lens
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            ) {
              QuickModePill(
                label = "AI Web Search",
                icon = Icons.Outlined.TravelExplore,
                accent = NeonCyan,
                onClick = { onOpenSearchMode(uiState.promptInput.trim()) },
                testTag = "quick_ai_search_pill",
              )
              QuickModePill(
                label = "Visual Lens",
                icon = Icons.Outlined.CenterFocusStrong,
                accent = NeonMagenta,
                onClick = onOpenLensMode,
                testTag = "quick_visual_lens_pill",
              )
            }

            if (conversations.isNotEmpty()) {
              Spacer(modifier = Modifier.height(18.dp))
              HomeRecentConversationsSection(
                conversations = conversations,
                onOpenConversation = onOpenConversation,
                onDeleteConversation = onDeleteConversation,
              )
            }

            if (!isCompactHeight) {
              Spacer(modifier = Modifier.weight(0.74f))
            } else {
              Spacer(modifier = Modifier.height(10.dp))
            }
          }
        }
      } else {
        ConversationThread(
          messages = messages,
          isSending = uiState.isSending,
          onRetryLastTurn = onRetryLastTurn,
          onSearchQueryClick = onOpenSearchMode,
          onCopiedNotice = onShowFeedback,
          modifier = Modifier.weight(1f).fillMaxWidth(),
        )
      }

      if (activeTaskPlan != null &&
        activeTaskPlan.status != TaskPlanStatus.COMPLETED.name &&
        activeTaskPlan.status != TaskPlanStatus.CANCELLED.name
      ) {
        HomeActiveTaskBanner(
          taskPlan = activeTaskPlan,
          onPause = onPauseTaskPlan,
          onResume = onResumeTaskPlan,
          onCancel = onCancelTaskPlan,
        )
      }

      pendingConfirmation?.let { req ->
        ToolActionConfirmationBanner(
          request = req,
          onApprove = onApproveToolConfirmation,
          onDismiss = onDismissToolConfirmation,
        )
      }

      // Pending attachments / active screen-frame chips
      if (uiState.pendingAttachments.isNotEmpty() || uiState.includeActiveScreenFrame) {
        PendingAttachmentsStrip(
          attachments = uiState.pendingAttachments,
          includeScreenFrame = uiState.includeActiveScreenFrame && isScreenShareActive,
          onRemoveAttachment = onRemoveAttachment,
          onRemoveScreenFrame = { onToggleScreenFrameAttach(false) },
        )
      }

      AnimatedVisibility(
        visible = uiState.uiFeedbackMessage != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 16.dp),
      ) {
        uiState.uiFeedbackMessage?.let { msg ->
          Surface(
            shape = RoundedCornerShape(50),
            color = SurfaceElevated.copy(alpha = 0.96f),
            border =
              BorderStroke(
                0.9.dp,
                Brush.horizontalGradient(
                  listOf(NeonCyan.copy(alpha = 0.50f), RoyalViolet.copy(alpha = 0.50f)),
                ),
              ),
            modifier = Modifier.padding(bottom = 4.dp).testTag("ui_feedback_banner"),
          ) {
            Row(
              modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = msg,
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                modifier = Modifier.weight(1f, fill = false),
              )
              Spacer(modifier = Modifier.width(4.dp))
              IconButton(
                onClick = onClearFeedback,
                modifier = Modifier.size(28.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = "Dismiss notice",
                  tint = TextSecondary,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
        }
      }

      FloatingInputBar(
        promptText = uiState.promptInput,
        isMicActive = uiState.isMicHighlighted,
        shimmerProgress = shimmerProgress,
        reducedMotion = effectiveReducedMotion,
        onPromptChange = onPromptChange,
        onSubmitPrompt = {
          val frameBytes =
            if (uiState.includeActiveScreenFrame && isScreenShareActive) latestScreenFrame else null
          onSubmitPrompt(frameBytes)
        },
        onAttachmentClick = onOpenAttachmentSheet,
        onMicClick = { toggleHomeMic() },
        onLiveOrbClick = onLaunchLiveOrb,
        modifier = Modifier.padding(bottom = 4.dp),
      )
    }
  }

  if (uiState.isAttachmentSheetVisible) {
    ModalBottomSheet(
      onDismissRequest = onDismissAttachmentSheet,
      sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
      containerColor = SurfaceDark,
      contentColor = TextPrimary,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
      ) {
        Text(
          text = "Tools & Attachments",
          style = MaterialTheme.typography.titleLarge,
          color = TextPrimary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "Attach media, open Visual Lens, share your screen, or search the web",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
        Spacer(modifier = Modifier.height(16.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          AttachmentToolOption(
            label = "Camera",
            icon = Icons.Outlined.CameraAlt,
            tint = NeonCyan,
            onClick = {
              onDismissAttachmentSheet()
              onOpenLensMode()
            },
            modifier = Modifier.weight(1f),
          )
          AttachmentToolOption(
            label = "Gallery",
            icon = Icons.Outlined.PhotoLibrary,
            tint = ElectricBlue,
            onClick = {
              onDismissAttachmentSheet()
              photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
              )
            },
            modifier = Modifier.weight(1f),
          )
          AttachmentToolOption(
            label = "Files",
            icon = Icons.Outlined.AttachFile,
            tint = NeonPurple,
            onClick = {
              onDismissAttachmentSheet()
              filePickerLauncher.launch(arrayOf("*/*"))
            },
            modifier = Modifier.weight(1f),
          )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          AttachmentToolOption(
            label = if (isScreenShareActive) "Attach Screen" else "Screen Share",
            icon = Icons.AutoMirrored.Rounded.ScreenShare,
            tint = GoldAccent,
            onClick = {
              onDismissAttachmentSheet()
              if (isScreenShareActive) {
                onToggleScreenFrameAttach(true)
              } else {
                val intent = permissionManager.createMediaProjectionConsentIntent()
                if (intent != null) {
                  mediaProjectionLauncher.launch(intent)
                } else {
                  onShowFeedback("Screen capture unavailable on this device")
                }
              }
            },
            modifier = Modifier.weight(1f),
          )
          AttachmentToolOption(
            label = "AI Search",
            icon = Icons.Outlined.TravelExplore,
            tint = NeonCyan,
            onClick = {
              onDismissAttachmentSheet()
              onOpenSearchMode(uiState.promptInput.trim())
            },
            modifier = Modifier.weight(1f),
          )
          AttachmentToolOption(
            label = "New Chat",
            icon = Icons.Rounded.AddComment,
            tint = NeonMagenta,
            onClick = {
              onDismissAttachmentSheet()
              onNewChat()
            },
            modifier = Modifier.weight(1f),
          )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          AttachmentToolOption(
            label = "Compact UI",
            icon = Icons.Rounded.AutoAwesome,
            tint = NeonCyan,
            onClick = {
              onDismissAttachmentSheet()
              onOpenCompactOverlay()
            },
            modifier = Modifier.weight(1f),
          )
          AttachmentToolOption(
            label = "Crop Screen",
            icon = Icons.Rounded.CropFree,
            tint = NeonMagenta,
            onClick = {
              onDismissAttachmentSheet()
              onOpenScreenRegionSelector()
            },
            modifier = Modifier.weight(1f),
          )
        }

        Spacer(modifier = Modifier.height(24.dp))
      }
    }
  }

  modelAvailabilityAlert?.let { alert ->
    ModelUnavailableConfirmationDialog(
      alert = alert,
      onConfirmModel = onConfirmVerifiedModel,
      onDismiss = onDismissModelAlert,
    )
  }
}

@Composable
private fun QuickModePill(
  label: String,
  icon: ImageVector,
  accent: Color,
  onClick: () -> Unit,
  testTag: String,
) {
  Surface(
    shape = RoundedCornerShape(50),
    color = SurfaceDark.copy(alpha = 0.90f),
    border = BorderStroke(0.85.dp, accent.copy(alpha = 0.42f)),
    modifier =
      Modifier.minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(50))
        .clickable(onClick = onClick)
        .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = accent,
        modifier = Modifier.size(17.dp),
      )
      Spacer(modifier = Modifier.width(7.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = TextPrimary,
      )
    }
  }
}

@Composable
private fun PendingAttachmentsStrip(
  attachments: List<AttachmentItem>,
  includeScreenFrame: Boolean,
  onRemoveAttachment: (String) -> Unit,
  onRemoveScreenFrame: () -> Unit,
) {
  LazyRow(
    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
    contentPadding = PaddingValues(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (includeScreenFrame) {
      item(key = "screen_frame_chip") {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = SurfaceElevated,
          border = BorderStroke(0.9.dp, GoldAccent.copy(alpha = 0.7f)),
        ) {
          Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ScreenShare,
              contentDescription = null,
              tint = GoldAccent,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Screen Frame", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
            IconButton(onClick = onRemoveScreenFrame, modifier = Modifier.size(24.dp)) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remove screen frame",
                tint = TextSecondary,
                modifier = Modifier.size(14.dp),
              )
            }
          }
        }
      }
    }

    items(items = attachments, key = { it.id }) { att ->
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = SurfaceElevated,
        border = BorderStroke(0.85.dp, NeonCyan.copy(alpha = 0.45f)),
      ) {
        Row(
          modifier = Modifier.padding(start = 6.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (att.isImage) {
            AsyncImage(
              model = File(att.localFilePath),
              contentDescription = att.displayName,
              contentScale = ContentScale.Crop,
              modifier = Modifier.size(28.dp).clip(RoundedCornerShape(6.dp)),
            )
          } else {
            Box(
              modifier = Modifier.size(26.dp).clip(CircleShape).background(SurfaceDark),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Outlined.AttachFile,
                contentDescription = null,
                tint = NeonCyan,
                modifier = Modifier.size(14.dp),
              )
            }
          }
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = att.displayName.take(16),
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
          )
          IconButton(onClick = { onRemoveAttachment(att.id) }, modifier = Modifier.size(24.dp)) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Remove attachment",
              tint = TextSecondary,
              modifier = Modifier.size(14.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun AttachmentToolOption(
  label: String,
  icon: ImageVector,
  tint: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(16.dp))
        .background(SurfaceElevated)
        .border(
          width = 0.85.dp,
          brush = Brush.linearGradient(listOf(tint.copy(alpha = 0.50f), RoyalViolet.copy(alpha = 0.35f))),
          shape = RoundedCornerShape(16.dp),
        )
        .clickable(onClick = onClick)
        .padding(vertical = 14.dp, horizontal = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = tint,
      modifier = Modifier.size(23.dp),
    )
    Spacer(modifier = Modifier.height(7.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = TextPrimary,
      maxLines = 1,
    )
  }
}
