package com.example.ui.state

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ConversationEntity
import com.example.data.local.JsonSerializers
import com.example.data.local.MessageEntity
import com.example.data.local.TaskPlanEntity
import com.example.data.local.TaskStepEntity
import com.example.data.model.AiModelOption
import com.example.data.model.AttachmentItem
import com.example.data.model.ModelAvailabilityCheck
import com.example.data.model.PendingConfirmationRequest
import com.example.data.model.VerifiedGeminiModel
import com.example.data.model.WebCitation
import com.example.data.repository.AssistantRepository
import com.example.domain.tools.GlobalStopController
import com.example.domain.tools.ToolGateway
import com.example.security.PermissionManager
import com.example.services.live.ScreenCaptureForegroundService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FeatureCardType(
  val titleLine1: String,
  val titleLine2: String,
  val promptPrefix: String,
  val modeInstruction: String,
) {
  CREATE_IMAGE(
    "Create",
    "Concept",
    "Design a detailed visual prompt and SVG concept for ",
    "Provide a vivid visual design breakdown and clean SVG or diagram if helpful.",
  ),
  DEEP_RESEARCH(
    "Deep",
    "Research",
    "Research in detail: ",
    "Use structured sections, verify facts via web grounding when enabled, and cite key takeaways.",
  ),
  LEARNING_MODE(
    "Learning",
    "Mode",
    "Teach me step by step: ",
    "Explain clearly with intuition first, numbered steps, and a short comprehension check.",
  ),
  WRITE_CODE(
    "Write",
    "Code",
    "Write clean code for ",
    "Write clean, production-grade code with brief edge-case notes.",
  ),
}

data class ChatMessageUi(
  val id: Long,
  val isUser: Boolean,
  val content: String,
  val attachments: List<AttachmentItem>,
  val citations: List<WebCitation>,
  val sourceSummaryLabel: String,
  val providerLabel: String,
  val isError: Boolean,
  val createdAt: Long,
)

data class HomeUiState(
  val selectedModel: AiModelOption = AiModelOption.GEMINI_LIVE_API,
  val verifiedGeminiModelIdOverride: String? = null,
  val isModelMenuExpanded: Boolean = false,
  val selectedFeature: FeatureCardType? = null,
  val promptInput: String = "",
  val pendingAttachments: List<AttachmentItem> = emptyList(),
  val includeActiveScreenFrame: Boolean = false,
  val activeConversationId: Long? = null,
  val isSending: Boolean = false,
  val isAttachmentSheetVisible: Boolean = false,
  val isMicHighlighted: Boolean = false,
  val isReducedMotionEnabled: Boolean = false,
  val hasGeminiKey: Boolean = false,
  val hasGroqKey: Boolean = false,
  val activeAgents: List<String> = emptyList(),
  val isCompactOverlayVisible: Boolean = false,
  val isCompactOverlayExpanded: Boolean = false,
  val compactPromptInput: String = "",
  val compactReplyText: String = "",
  val isCompactSending: Boolean = false,
  val isScreenRegionSelectorVisible: Boolean = false,
  val uiFeedbackMessage: String? = null,
) {
  val topBarModelLabel: String
    get() =
      if (selectedModel.provider == com.example.data.model.AiProvider.GEMINI &&
        !verifiedGeminiModelIdOverride.isNullOrBlank()
      ) {
        verifiedGeminiModelIdOverride
      } else {
        selectedModel.displayName
      }
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(application: Application) : AndroidViewModel(application) {

  val repository: AssistantRepository = AssistantRepository.getInstance(application)
  private val permissionManager = PermissionManager(application)
  val toolGateway = ToolGateway(application, permissionManager)

  private val _uiState = MutableStateFlow(HomeUiState())
  val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

  private val activeConversationIdFlow = MutableStateFlow<Long?>(null)
  private var activeSendJob: Job? = null
  private var compactSendJob: Job? = null

  val conversations: StateFlow<List<ConversationEntity>> =
    repository
      .observeConversations()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val activeMessages: StateFlow<List<ChatMessageUi>> =
    activeConversationIdFlow
      .flatMapLatest { convId ->
        if (convId == null) {
          flowOf(emptyList())
        } else {
          repository.observeMessages(convId).map { entities -> entities.map(::toUiMessage) }
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val taskPlans: StateFlow<List<TaskPlanEntity>> =
    repository.mainBrain
      .observeTaskPlans()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val latestPlanSteps: StateFlow<List<TaskStepEntity>> =
    taskPlans
      .flatMapLatest { plans ->
        val firstId = plans.firstOrNull()?.id
        if (firstId == null) flowOf(emptyList())
        else repository.mainBrain.observeTaskSteps(firstId)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val verifiedModels: StateFlow<List<VerifiedGeminiModel>> = repository.modelCatalog.verifiedModels
  val modelAvailabilityAlert: StateFlow<ModelAvailabilityCheck?> = repository.modelAvailabilityAlert
  val pendingConfirmation: StateFlow<PendingConfirmationRequest?> = toolGateway.pendingConfirmation

  init {
    viewModelScope.launch {
      val recovered = repository.recoverInterruptedTasksOnBoot()
      if (recovered > 0) {
        _uiState.update {
          it.copy(uiFeedbackMessage = "$recovered interrupted task(s) recovered & ready to resume")
        }
      }
    }

    viewModelScope.launch {
      repository.configStore.snapshot.collect { config ->
        _uiState.update {
          it.copy(
            selectedModel = config.selectedModel,
            verifiedGeminiModelIdOverride = config.verifiedGeminiModelIdOverride,
            isReducedMotionEnabled = config.isReducedMotion,
            hasGeminiKey = config.hasGeminiKey,
            hasGroqKey = config.hasGroqKey,
          )
        }
      }
    }

    viewModelScope.launch {
      repository.agentOrchestrator.activeAgents.collect { agents ->
        _uiState.update { it.copy(activeAgents = agents) }
      }
    }

    viewModelScope.launch {
      GlobalStopController.stopEpoch.drop(1).collect {
        activeSendJob?.cancel()
        compactSendJob?.cancel()
        toolGateway.dismissPendingConfirmation()
        repository.agentOrchestrator.clearActiveAgents()
        _uiState.update {
          it.copy(
            isSending = false,
            isCompactSending = false,
            isMicHighlighted = false,
            uiFeedbackMessage = GlobalStopController.lastStopNotice.value,
          )
        }
      }
    }
  }

  fun toggleModelMenu(expanded: Boolean) {
    _uiState.update { it.copy(isModelMenuExpanded = expanded) }
  }

  fun selectModel(model: AiModelOption) {
    repository.configStore.selectModel(model)
    _uiState.update {
      it.copy(
        selectedModel = model,
        verifiedGeminiModelIdOverride = null,
        isModelMenuExpanded = false,
        uiFeedbackMessage = "Switched to ${model.displayName}",
      )
    }
  }

  fun confirmVerifiedModelSwitch(modelId: String) {
    repository.configStore.selectVerifiedGeminiModelId(modelId)
    repository.dismissModelAvailabilityAlert()
    _uiState.update {
      it.copy(
        verifiedGeminiModelIdOverride = modelId,
        uiFeedbackMessage = "Confirmed verified Gemini model: $modelId",
      )
    }
  }

  fun dismissModelAvailabilityAlert() {
    repository.dismissModelAvailabilityAlert()
  }

  fun selectFeature(feature: FeatureCardType) {
    _uiState.update { current ->
      val isSame = current.selectedFeature == feature
      val nextFeature = if (isSame) null else feature
      val nextPrompt =
        if (!isSame && current.promptInput.isBlank()) {
          feature.promptPrefix
        } else if (isSame && current.promptInput == feature.promptPrefix) {
          ""
        } else {
          current.promptInput
        }
      current.copy(
        selectedFeature = nextFeature,
        promptInput = nextPrompt,
        uiFeedbackMessage =
          if (nextFeature != null) {
            "${feature.titleLine1} ${feature.titleLine2} mode active"
          } else {
            null
          },
      )
    }
  }

  fun updatePromptInput(value: String) {
    _uiState.update { it.copy(promptInput = value) }
  }

  fun openConversation(conversationId: Long) {
    activeConversationIdFlow.value = conversationId
    _uiState.update {
      it.copy(
        activeConversationId = conversationId,
        selectedFeature = null,
      )
    }
  }

  fun deleteConversation(conversationId: Long) {
    viewModelScope.launch {
      repository.deleteConversation(conversationId)
      if (activeConversationIdFlow.value == conversationId) {
        activeConversationIdFlow.value = null
        _uiState.update { it.copy(activeConversationId = null) }
      }
    }
  }

  fun addAttachmentsFromUris(uris: List<Uri>) {
    if (uris.isEmpty()) return
    viewModelScope.launch {
      val imported = uris.mapNotNull { repository.attachmentStorage.importUri(it) }
      if (imported.isEmpty()) {
        showFeedback("Could not read selected file or image.")
      } else {
        _uiState.update {
          it.copy(
            pendingAttachments = it.pendingAttachments + imported,
            isAttachmentSheetVisible = false,
            uiFeedbackMessage = "${imported.size} attachment(s) added",
          )
        }
      }
    }
  }

  fun removePendingAttachment(attachmentId: String) {
    _uiState.update { current ->
      current.copy(
        pendingAttachments = current.pendingAttachments.filterNot { it.id == attachmentId },
      )
    }
  }

  fun setIncludeActiveScreenFrame(include: Boolean) {
    _uiState.update {
      it.copy(
        includeActiveScreenFrame = include,
        isAttachmentSheetVisible = false,
        uiFeedbackMessage =
          if (include) "Current shared screen frame will be attached" else null,
      )
    }
  }

  fun submitPrompt(screenFrameBytes: ByteArray? = null) {
    val snapshot = _uiState.value
    val trimmed = snapshot.promptInput.trim()
    val attachments = snapshot.pendingAttachments
    if (trimmed.isEmpty() && attachments.isEmpty() && screenFrameBytes == null) return
    if (snapshot.isSending) return

    activeSendJob?.cancel()
    activeSendJob =
      viewModelScope.launch {
        _uiState.update {
          it.copy(
            promptInput = "",
            pendingAttachments = emptyList(),
            includeActiveScreenFrame = false,
            isSending = true,
          )
        }

        val convId =
          snapshot.activeConversationId
            ?: repository.createConversation(
              title = trimmed.take(48).ifBlank { "Visual Query" },
              model = snapshot.selectedModel,
            ).also { newId ->
              activeConversationIdFlow.value = newId
              _uiState.update { it.copy(activeConversationId = newId) }
            }

        val modeInstruction = snapshot.selectedFeature?.modeInstruction.orEmpty()
        repository.sendMessage(
          conversationId = convId,
          userPrompt = trimmed,
          attachments = attachments,
          model = snapshot.selectedModel,
          systemPromptExtra = modeInstruction,
          screenFrameBytes = screenFrameBytes,
        )

        _uiState.update { it.copy(isSending = false) }
      }
  }

  fun retryLastTurn() {
    val msgs = activeMessages.value
    val lastUser = msgs.lastOrNull { it.isUser } ?: return
    val convId = _uiState.value.activeConversationId ?: return
    if (_uiState.value.isSending) return

    viewModelScope.launch {
      _uiState.update { it.copy(isSending = true) }
      repository.sendMessage(
        conversationId = convId,
        userPrompt = lastUser.content,
        attachments = lastUser.attachments,
        model = _uiState.value.selectedModel,
        systemPromptExtra = _uiState.value.selectedFeature?.modeInstruction.orEmpty(),
      )
      _uiState.update { it.copy(isSending = false) }
    }
  }

  fun setCompactOverlayVisible(visible: Boolean, expanded: Boolean = false) {
    _uiState.update {
      it.copy(
        isCompactOverlayVisible = visible,
        isCompactOverlayExpanded = if (visible) expanded else false,
      )
    }
  }

  fun setCompactOverlayExpanded(expanded: Boolean) {
    _uiState.update { it.copy(isCompactOverlayExpanded = expanded) }
  }

  fun updateCompactPrompt(prompt: String) {
    _uiState.update { it.copy(compactPromptInput = prompt) }
  }

  fun submitCompactPrompt(screenFrameBytes: ByteArray? = null) {
    val snapshot = _uiState.value
    val prompt = snapshot.compactPromptInput.trim()
    val attachments = snapshot.pendingAttachments
    if (prompt.isEmpty() && attachments.isEmpty() && screenFrameBytes == null) return
    if (snapshot.isCompactSending) return

    compactSendJob?.cancel()
    compactSendJob =
      viewModelScope.launch {
        _uiState.update {
          it.copy(
            compactPromptInput = "",
            isCompactSending = true,
            isCompactOverlayExpanded = true,
            pendingAttachments = emptyList(),
          )
        }
        val frame =
          screenFrameBytes
            ?: if (ScreenCaptureForegroundService.isRunning.value && !ScreenCaptureForegroundService.isPaused.value) {
              ScreenCaptureForegroundService.latestFrameJpeg.value
            } else {
              null
            }
        val res =
          repository.generateCompactAssistantReply(
            prompt = prompt,
            screenFrameBytes = frame,
            attachments = attachments,
          )
        _uiState.update { state ->
          state.copy(
            isCompactSending = false,
            compactReplyText = res.getOrElse { err -> err.message ?: "Request failed." },
          )
        }
      }
  }

  fun setScreenRegionSelectorVisible(visible: Boolean) {
    _uiState.update { it.copy(isScreenRegionSelectorVisible = visible) }
  }

  fun analyzeCroppedScreenRegion(regionBytes: ByteArray, note: String = "") {
    _uiState.update {
      it.copy(
        isScreenRegionSelectorVisible = false,
        compactPromptInput = note.ifBlank { "Analyze selected screen region" },
      )
    }
    if (_uiState.value.isCompactOverlayVisible) {
      submitCompactPrompt(screenFrameBytes = regionBytes)
    } else {
      viewModelScope.launch {
        val saved = repository.attachmentStorage.saveJpegBytes(regionBytes, prefix = "region")
        if (saved != null) {
          _uiState.update {
            it.copy(
              pendingAttachments = it.pendingAttachments + saved,
              promptInput = note.ifBlank { "Explain this selected screen region" },
            )
          }
          submitPrompt()
        }
      }
    }
  }

  fun pauseTaskPlan(planId: Long) {
    viewModelScope.launch { repository.mainBrain.pausePlan(planId) }
  }

  fun resumeTaskPlan(planId: Long) {
    viewModelScope.launch { repository.mainBrain.resumePlan(planId) }
  }

  fun cancelTaskPlan(planId: Long) {
    viewModelScope.launch { repository.mainBrain.cancelPlan(planId) }
  }

  fun approvePendingToolConfirmation() {
    val result = toolGateway.approveAndExecutePendingConfirmation()
    showFeedback(result.summary)
  }

  fun dismissPendingToolConfirmation() {
    toolGateway.dismissPendingConfirmation()
    showFeedback("Action cancelled by user")
  }

  fun triggerGlobalStopAll() {
    val msg = GlobalStopController.triggerGlobalStopAll(getApplication())
    showFeedback(msg)
  }

  fun setAttachmentSheetVisible(visible: Boolean) {
    _uiState.update { it.copy(isAttachmentSheetVisible = visible) }
  }

  fun setMicActive(active: Boolean) {
    _uiState.update { it.copy(isMicHighlighted = active) }
  }

  fun setReducedMotion(enabled: Boolean) {
    repository.configStore.setReducedMotion(enabled)
    _uiState.update {
      it.copy(
        isReducedMotionEnabled = enabled,
        uiFeedbackMessage = if (enabled) "Reduced motion enabled" else "Full animations enabled",
      )
    }
  }

  fun showFeedback(message: String) {
    _uiState.update { it.copy(uiFeedbackMessage = message) }
  }

  fun clearFeedbackMessage() {
    _uiState.update { it.copy(uiFeedbackMessage = null) }
  }

  fun resetHomeSession() {
    activeSendJob?.cancel()
    activeConversationIdFlow.value = null
    _uiState.update {
      it.copy(
        activeConversationId = null,
        selectedFeature = null,
        promptInput = "",
        pendingAttachments = emptyList(),
        includeActiveScreenFrame = false,
        isSending = false,
        uiFeedbackMessage = "Started a new chat",
      )
    }
  }

  private fun toUiMessage(entity: MessageEntity): ChatMessageUi =
    ChatMessageUi(
      id = entity.id,
      isUser = entity.role == MessageEntity.ROLE_USER,
      content = entity.content,
      attachments = JsonSerializers.decodeAttachments(entity.attachmentsJson),
      citations = JsonSerializers.decodeCitations(entity.citationsJson),
      sourceSummaryLabel = entity.sourceSummaryLabel,
      providerLabel = entity.providerLabel,
      isError = entity.isError,
      createdAt = entity.createdAt,
    )
}
