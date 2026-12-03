package com.example.ui.navigation

import android.app.Activity
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.presentation.components.CompactAssistantOverlaySheet
import com.example.presentation.components.NeonEdgeBorder
import com.example.presentation.components.ScreenRegionSelectorOverlay
import com.example.presentation.home.ChatbotHomeScreen
import com.example.presentation.home.NewsPreviewScreen
import com.example.presentation.lens.LensScreen
import com.example.presentation.live.LiveAssistantScreen
import com.example.presentation.search.SearchResearchScreen
import com.example.presentation.settings.PermissionManagerScreen
import com.example.presentation.settings.ServiceManagementScreen
import com.example.presentation.settings.SettingsScreen
import com.example.security.PermissionManager
import com.example.security.ServiceStatusManager
import com.example.services.audio.AudioSessionManager
import com.example.services.live.ScreenCaptureForegroundService
import com.example.services.notifications.NotificationChannels
import com.example.ui.components.MousomiDrawerContent
import com.example.ui.state.HomeViewModel
import kotlinx.coroutines.launch

object MousomiRoutes {
  const val HOME = "home"
  const val SEARCH = "search_research"
  const val SEARCH_WITH_ARG = "search_research?query={query}"
  const val LENS = "visual_lens"
  const val LIVE_ASSISTANT = "live_assistant"
  const val SETTINGS = "settings"
  const val PERMISSION_MANAGER = "permission_manager"
  const val SERVICE_MANAGEMENT = "service_management"
  const val NEWS_PREVIEW = "news_preview"

  fun searchRoute(query: String = ""): String {
    return if (query.isBlank()) SEARCH else "$SEARCH?query=${Uri.encode(query)}"
  }
}

@Composable
fun MousomiApp(
  homeViewModel: HomeViewModel = viewModel(),
  initialCompactOverlay: Boolean = false,
  requestedExternalRoute: String? = null,
  onConsumedExternalLaunch: () -> Unit = {},
) {
  val uiState by homeViewModel.uiState.collectAsStateWithLifecycle()
  val conversations by homeViewModel.conversations.collectAsStateWithLifecycle()
  val activeMessages by homeViewModel.activeMessages.collectAsStateWithLifecycle()
  val taskPlans by homeViewModel.taskPlans.collectAsStateWithLifecycle()
  val pendingConfirmation by homeViewModel.pendingConfirmation.collectAsStateWithLifecycle()
  val modelAvailabilityAlert by homeViewModel.modelAvailabilityAlert.collectAsStateWithLifecycle()
  val isScreenShareActive by ScreenCaptureForegroundService.isRunning.collectAsStateWithLifecycle()
  val latestScreenFrame by ScreenCaptureForegroundService.latestFrameJpeg.collectAsStateWithLifecycle()

  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = navBackStackEntry?.destination?.route

  val context = LocalContext.current
  val appContext = context.applicationContext

  val permissionManager = remember(appContext) {
    NotificationChannels.ensureChannelsCreated(appContext)
    PermissionManager(appContext)
  }
  val audioSessionManager = remember(appContext) { AudioSessionManager(appContext) }
  val serviceStatusManager =
    remember(appContext, permissionManager, audioSessionManager) {
      ServiceStatusManager(appContext, permissionManager, audioSessionManager)
    }

  val mediaProjectionOverlayLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
      if (result.resultCode == Activity.RESULT_OK && result.data != null) {
        ScreenCaptureForegroundService.start(context, result.resultCode, result.data!!)
        permissionManager.refresh(context as? Activity)
        homeViewModel.showFeedback("Screen share active for MOUSOMI Live")
      } else {
        homeViewModel.showFeedback("Screen share permission cancelled")
      }
    }

  LaunchedEffect(initialCompactOverlay, requestedExternalRoute) {
    if (initialCompactOverlay) {
      homeViewModel.setCompactOverlayVisible(visible = true, expanded = false)
    }
    if (!requestedExternalRoute.isNullOrBlank()) {
      when (requestedExternalRoute) {
        MousomiRoutes.LIVE_ASSISTANT ->
          navController.navigate(MousomiRoutes.LIVE_ASSISTANT) { launchSingleTop = true }
        MousomiRoutes.SETTINGS ->
          navController.navigate(MousomiRoutes.SETTINGS) { launchSingleTop = true }
        MousomiRoutes.HOME ->
          navController.popBackStack(MousomiRoutes.HOME, inclusive = false)
      }
    }
    if (initialCompactOverlay || !requestedExternalRoute.isNullOrBlank()) {
      onConsumedExternalLaunch()
    }
  }

  val systemAnimatorDisabled =
    remember(context) {
      runCatching {
        Settings.Global.getFloat(
          context.contentResolver,
          Settings.Global.ANIMATOR_DURATION_SCALE,
          1f,
        ) == 0f
      }.getOrDefault(false)
    }
  val effectiveReducedMotion = uiState.isReducedMotionEnabled || systemAnimatorDisabled

  val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
  val scope = rememberCoroutineScope()

  ModalNavigationDrawer(
    drawerState = drawerState,
    gesturesEnabled = currentRoute == MousomiRoutes.HOME,
    drawerContent = {
      MousomiDrawerContent(
        currentRoute = currentRoute,
        conversations = conversations,
        activeConversationId = uiState.activeConversationId,
        isReducedMotion = uiState.isReducedMotionEnabled,
        onNavigateHome = {
          scope.launch { drawerState.close() }
          navController.popBackStack(MousomiRoutes.HOME, inclusive = false)
        },
        onNewSession = {
          scope.launch { drawerState.close() }
          homeViewModel.resetHomeSession()
          navController.popBackStack(MousomiRoutes.HOME, inclusive = false)
        },
        onSelectConversation = { convId ->
          scope.launch { drawerState.close() }
          homeViewModel.openConversation(convId)
          navController.popBackStack(MousomiRoutes.HOME, inclusive = false)
        },
        onDeleteConversation = homeViewModel::deleteConversation,
        onOpenSearch = {
          scope.launch { drawerState.close() }
          navController.navigate(MousomiRoutes.searchRoute()) { launchSingleTop = true }
        },
        onOpenLens = {
          scope.launch { drawerState.close() }
          navController.navigate(MousomiRoutes.LENS) { launchSingleTop = true }
        },
        onOpenLive = {
          scope.launch { drawerState.close() }
          navController.navigate(MousomiRoutes.LIVE_ASSISTANT) { launchSingleTop = true }
        },
        onOpenCompactOverlay = {
          scope.launch { drawerState.close() }
          homeViewModel.setCompactOverlayVisible(visible = true, expanded = false)
        },
        onGlobalStopAll = {
          scope.launch { drawerState.close() }
          homeViewModel.triggerGlobalStopAll()
        },
        onOpenSettings = {
          scope.launch { drawerState.close() }
          navController.navigate(MousomiRoutes.SETTINGS) { launchSingleTop = true }
        },
        onOpenPermissions = {
          scope.launch { drawerState.close() }
          navController.navigate(MousomiRoutes.PERMISSION_MANAGER) { launchSingleTop = true }
        },
        onOpenServices = {
          scope.launch { drawerState.close() }
          navController.navigate(MousomiRoutes.SERVICE_MANAGEMENT) { launchSingleTop = true }
        },
        onToggleReducedMotion = homeViewModel::setReducedMotion,
      )
    },
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      NavHost(
        navController = navController,
        startDestination = MousomiRoutes.HOME,
        modifier = Modifier.fillMaxSize(),
        enterTransition = {
          fadeIn(tween(240)) + slideInHorizontally(tween(260)) { it / 16 }
        },
        exitTransition = {
          fadeOut(tween(200)) + slideOutHorizontally(tween(220)) { -it / 16 }
        },
        popEnterTransition = {
          fadeIn(tween(240)) + slideInHorizontally(tween(260)) { -it / 16 }
        },
        popExitTransition = {
          fadeOut(tween(200)) + slideOutHorizontally(tween(220)) { it / 16 }
        },
      ) {
        composable(MousomiRoutes.HOME) {
          ChatbotHomeScreen(
            uiState = uiState,
            messages = activeMessages,
            conversations = conversations,
            activeTaskPlan = taskPlans.firstOrNull(),
            pendingConfirmation = pendingConfirmation,
            modelAvailabilityAlert = modelAvailabilityAlert,
            effectiveReducedMotion = effectiveReducedMotion,
            permissionManager = permissionManager,
            onOpenDrawer = { scope.launch { drawerState.open() } },
            onToggleModelMenu = homeViewModel::toggleModelMenu,
            onSelectModel = homeViewModel::selectModel,
            onOpenSettings = {
              navController.navigate(MousomiRoutes.SETTINGS) { launchSingleTop = true }
            },
            onSelectFeature = homeViewModel::selectFeature,
            onOpenSearchMode = { query ->
              navController.navigate(MousomiRoutes.searchRoute(query)) { launchSingleTop = true }
            },
            onOpenLensMode = {
              navController.navigate(MousomiRoutes.LENS) { launchSingleTop = true }
            },
            onOpenConversation = homeViewModel::openConversation,
            onDeleteConversation = homeViewModel::deleteConversation,
            onConfirmVerifiedModel = homeViewModel::confirmVerifiedModelSwitch,
            onDismissModelAlert = homeViewModel::dismissModelAvailabilityAlert,
            onPauseTaskPlan = homeViewModel::pauseTaskPlan,
            onResumeTaskPlan = homeViewModel::resumeTaskPlan,
            onCancelTaskPlan = homeViewModel::cancelTaskPlan,
            onApproveToolConfirmation = homeViewModel::approvePendingToolConfirmation,
            onDismissToolConfirmation = homeViewModel::dismissPendingToolConfirmation,
            onOpenCompactOverlay = {
              homeViewModel.setCompactOverlayVisible(visible = true, expanded = false)
            },
            onOpenScreenRegionSelector = {
              if (latestScreenFrame != null) {
                homeViewModel.setScreenRegionSelectorVisible(true)
              } else {
                homeViewModel.showFeedback("Start Screen Share first to crop a screen region")
              }
            },
            onPromptChange = homeViewModel::updatePromptInput,
            onSubmitPrompt = { screenBytes -> homeViewModel.submitPrompt(screenBytes) },
            onRetryLastTurn = homeViewModel::retryLastTurn,
            onNewChat = homeViewModel::resetHomeSession,
            onAddUris = homeViewModel::addAttachmentsFromUris,
            onRemoveAttachment = homeViewModel::removePendingAttachment,
            onToggleScreenFrameAttach = homeViewModel::setIncludeActiveScreenFrame,
            onOpenAttachmentSheet = { homeViewModel.setAttachmentSheetVisible(true) },
            onDismissAttachmentSheet = { homeViewModel.setAttachmentSheetVisible(false) },
            onSetMicActive = homeViewModel::setMicActive,
            onShowFeedback = homeViewModel::showFeedback,
            onLaunchLiveOrb = {
              navController.navigate(MousomiRoutes.LIVE_ASSISTANT) { launchSingleTop = true }
            },
            onClearFeedback = homeViewModel::clearFeedbackMessage,
          )
        }

        composable(
          route = MousomiRoutes.SEARCH_WITH_ARG,
          arguments =
            listOf(
              navArgument("query") {
                type = NavType.StringType
                defaultValue = ""
                nullable = true
              },
            ),
        ) { backStack ->
          val q = backStack.arguments?.getString("query").orEmpty()
          SearchResearchScreen(
            initialQuery = q,
            permissionManager = permissionManager,
            onOpenLens = {
              navController.navigate(MousomiRoutes.LENS) { launchSingleTop = true }
            },
            onBack = { navController.popBackStack() },
          )
        }

        composable(MousomiRoutes.LENS) {
          LensScreen(
            permissionManager = permissionManager,
            onOpenSearchWithQuery = { q ->
              navController.navigate(MousomiRoutes.searchRoute(q)) { launchSingleTop = true }
            },
            onBack = { navController.popBackStack() },
          )
        }

        composable(MousomiRoutes.LIVE_ASSISTANT) {
          LiveAssistantScreen(
            permissionManager = permissionManager,
            audioSessionManager = audioSessionManager,
            reducedMotion = effectiveReducedMotion,
            onOpenPermissionManager = {
              navController.navigate(MousomiRoutes.PERMISSION_MANAGER) { launchSingleTop = true }
            },
            onOpenSettings = {
              navController.navigate(MousomiRoutes.SETTINGS) { launchSingleTop = true }
            },
            onClose = { navController.popBackStack() },
          )
        }

        composable(MousomiRoutes.SETTINGS) {
          SettingsScreen(
            permissionManager = permissionManager,
            serviceStatusManager = serviceStatusManager,
            onOpenPermissionManager = {
              navController.navigate(MousomiRoutes.PERMISSION_MANAGER) { launchSingleTop = true }
            },
            onOpenServiceManagement = {
              navController.navigate(MousomiRoutes.SERVICE_MANAGEMENT) { launchSingleTop = true }
            },
            onBack = { navController.popBackStack() },
          )
        }

        composable(MousomiRoutes.PERMISSION_MANAGER) {
          PermissionManagerScreen(
            permissionManager = permissionManager,
            serviceStatusManager = serviceStatusManager,
            onBack = { navController.popBackStack() },
          )
        }

        composable(MousomiRoutes.SERVICE_MANAGEMENT) {
          ServiceManagementScreen(
            permissionManager = permissionManager,
            serviceStatusManager = serviceStatusManager,
            onOpenPermissionManager = {
              navController.navigate(MousomiRoutes.PERMISSION_MANAGER) { launchSingleTop = true }
            },
            onBack = { navController.popBackStack() },
          )
        }

        composable(MousomiRoutes.NEWS_PREVIEW) {
          NewsPreviewScreen(
            onBack = { navController.popBackStack() },
          )
        }
      }

      if (currentRoute == MousomiRoutes.HOME || currentRoute == MousomiRoutes.LIVE_ASSISTANT) {
        NeonEdgeBorder(
          reducedMotion = effectiveReducedMotion,
          intensityMultiplier = if (currentRoute == MousomiRoutes.LIVE_ASSISTANT) 1.05f else 1f,
        )
      }

      if (uiState.isCompactOverlayVisible && !uiState.isScreenRegionSelectorVisible) {
        BackHandler { homeViewModel.setCompactOverlayVisible(false) }
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(Color.Black.copy(alpha = 0.52f))
              .pointerInput(Unit) {
                detectTapGestures { homeViewModel.setCompactOverlayVisible(false) }
              }
              .windowInsetsPadding(WindowInsets.navigationBars)
              .imePadding(),
          contentAlignment = Alignment.BottomCenter,
        ) {
          Box(
            modifier = Modifier.pointerInput(Unit) { detectTapGestures {} },
          ) {
            CompactAssistantOverlaySheet(
              promptText = uiState.compactPromptInput,
              replyText = uiState.compactReplyText,
              isSending = uiState.isCompactSending,
              isExpanded = uiState.isCompactOverlayExpanded,
              isScreenShareActive = isScreenShareActive,
              hasScreenFrame = latestScreenFrame != null,
              isMicActive = uiState.isMicHighlighted,
              activeAgents = uiState.activeAgents,
              activeTaskPlan = taskPlans.firstOrNull(),
              pendingConfirmation = pendingConfirmation,
              onPromptChange = homeViewModel::updateCompactPrompt,
              onSubmitPrompt = { homeViewModel.submitCompactPrompt() },
              onToggleExpand = {
                homeViewModel.setCompactOverlayExpanded(!uiState.isCompactOverlayExpanded)
              },
              onToggleScreenShare = {
                if (isScreenShareActive) {
                  ScreenCaptureForegroundService.stop(context)
                } else {
                  val intent = permissionManager.createMediaProjectionConsentIntent()
                  if (intent != null) {
                    mediaProjectionOverlayLauncher.launch(intent)
                  }
                }
              },
              onSelectScreenRegion = {
                if (latestScreenFrame != null) {
                  homeViewModel.setScreenRegionSelectorVisible(true)
                } else {
                  homeViewModel.showFeedback("Start Screen Share first to crop a screen region")
                }
              },
              onMicClick = {
                homeViewModel.setCompactOverlayVisible(false)
                navController.navigate(MousomiRoutes.LIVE_ASSISTANT) { launchSingleTop = true }
              },
              onLiveClick = {
                homeViewModel.setCompactOverlayVisible(false)
                navController.navigate(MousomiRoutes.LIVE_ASSISTANT) { launchSingleTop = true }
              },
              onOpenFullApp = {
                homeViewModel.setCompactOverlayVisible(false)
                navController.popBackStack(MousomiRoutes.HOME, inclusive = false)
              },
              onPauseTask = homeViewModel::pauseTaskPlan,
              onResumeTask = homeViewModel::resumeTaskPlan,
              onCancelTask = homeViewModel::cancelTaskPlan,
              onApproveConfirmation = homeViewModel::approvePendingToolConfirmation,
              onDismissConfirmation = homeViewModel::dismissPendingToolConfirmation,
              onGlobalStop = homeViewModel::triggerGlobalStopAll,
              onClose = { homeViewModel.setCompactOverlayVisible(false) },
            )
          }
        }
      }

      if (uiState.isScreenRegionSelectorVisible) {
        BackHandler { homeViewModel.setScreenRegionSelectorVisible(false) }
        ScreenRegionSelectorOverlay(
          frameJpegBytes = latestScreenFrame,
          onConfirmRegion = { croppedBytes, note ->
            homeViewModel.analyzeCroppedScreenRegion(croppedBytes, note)
          },
          onCancel = { homeViewModel.setScreenRegionSelectorVisible(false) },
        )
      }
    }
  }
}
