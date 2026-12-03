package com.example.data.repository

import android.content.Context
import com.example.data.local.AssistantDao
import com.example.data.local.AttachmentStorage
import com.example.data.local.ConversationEntity
import com.example.data.local.JsonSerializers
import com.example.data.local.MessageEntity
import com.example.data.local.MousomiDatabase
import com.example.data.local.Slot1Dao
import com.example.data.model.AiModelOption
import com.example.data.model.AiProvider
import com.example.data.model.AttachmentItem
import com.example.data.model.ConnectionTestResult
import com.example.data.model.LensMode
import com.example.data.model.ModelAvailabilityCheck
import com.example.data.model.ModelVerificationState
import com.example.data.model.SearchResearchBundle
import com.example.data.model.WebCitation
import com.example.data.preferences.ApiConfigStore
import com.example.data.remote.ApiQuotaManager
import com.example.data.remote.CatalogSyncResult
import com.example.data.remote.ChatTurnInput
import com.example.data.remote.GeminiApiClient
import com.example.data.remote.GeminiModelCatalog
import com.example.data.remote.GroqApiClient
import com.example.data.remote.SearchCategory
import com.example.data.remote.WebSearchRepository
import com.example.domain.agents.AgentOrchestrator
import com.example.domain.brain.Slot1MainBrain
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class LensAnalysisResult(
  val answerText: String,
  val detectedSubjectQuery: String,
  val citations: List<WebCitation>,
  val providerUsed: String,
  val errorMessage: String? = null,
)

class AssistantRepository(
  private val dao: AssistantDao,
  val slot1Dao: Slot1Dao,
  val configStore: ApiConfigStore,
  val attachmentStorage: AttachmentStorage,
  private val geminiClient: GeminiApiClient = GeminiApiClient(),
  private val groqClient: GroqApiClient = GroqApiClient(),
  private val searchRepository: WebSearchRepository = WebSearchRepository(geminiClient, groqClient),
  val quotaManager: ApiQuotaManager = ApiQuotaManager(slot1Dao),
  val modelCatalog: GeminiModelCatalog = GeminiModelCatalog(),
) {
  val mainBrain: Slot1MainBrain = Slot1MainBrain(slot1Dao)
  val agentOrchestrator: AgentOrchestrator = AgentOrchestrator(brain = mainBrain)

  private val _modelAvailabilityAlert = MutableStateFlow<ModelAvailabilityCheck?>(null)
  val modelAvailabilityAlert: StateFlow<ModelAvailabilityCheck?> = _modelAvailabilityAlert.asStateFlow()

  init {
    quotaManager.setDailyTokenBudget(configStore.snapshot.value.dailyTokenBudget)
  }

  fun dismissModelAvailabilityAlert() {
    _modelAvailabilityAlert.value = null
  }

  suspend fun recoverInterruptedTasksOnBoot(): Int = mainBrain.recoverInterruptedPlans()

  fun observeConversations(): Flow<List<ConversationEntity>> = dao.observeConversations()

  fun observeMessages(conversationId: Long): Flow<List<MessageEntity>> =
    dao.observeMessages(conversationId)

  suspend fun createConversation(title: String, model: AiModelOption): Long =
    withContext(Dispatchers.IO) {
      val now = System.currentTimeMillis()
      dao.insertConversation(
        ConversationEntity(
          title = title.ifBlank { "New Chat" },
          modelName = model.name,
          createdAt = now,
          updatedAt = now,
        ),
      )
    }

  suspend fun deleteConversation(conversationId: Long) =
    withContext(Dispatchers.IO) {
      dao.deleteConversation(conversationId)
    }

  suspend fun verifyLiveGeminiModels(keyOverride: String? = null): CatalogSyncResult {
    val key = keyOverride?.trim().orEmpty().ifEmpty { configStore.getEffectiveGeminiKey() }
    val sync = modelCatalog.fetchAndVerifyModels(key)
    if (sync.success) {
      val activeId = configStore.snapshot.value.effectiveGeminiModelId()
      val check = modelCatalog.verifyModelAvailability(activeId)
      _modelAvailabilityAlert.value =
        if (check.state == ModelVerificationState.UNAVAILABLE_NEEDS_CONFIRMATION) check else null
      mainBrain.logActivity(
        actor = "ModelCatalog",
        action = "Verified /v1beta/models",
        detail = "${sync.models.size} models fetched (${sync.latencyMs}ms)",
        status = "OK",
      )
    }
    return sync
  }

  fun checkActiveGeminiModelOrPrompt(): ModelAvailabilityCheck {
    val activeId = configStore.snapshot.value.effectiveGeminiModelId()
    val check = modelCatalog.verifyModelAvailability(activeId)
    if (check.state == ModelVerificationState.UNAVAILABLE_NEEDS_CONFIRMATION) {
      _modelAvailabilityAlert.value = check
    }
    return check
  }

  suspend fun testProviderConnection(provider: AiProvider, keyOverride: String? = null): ConnectionTestResult {
    val result =
      when (provider) {
        AiProvider.GEMINI -> {
          val key = keyOverride?.trim().orEmpty().ifEmpty { configStore.getEffectiveGeminiKey() }
          val conn = geminiClient.testConnection(key)
          if (conn.success) {
            modelCatalog.fetchAndVerifyModels(key)
          }
          conn
        }
        AiProvider.GROQ -> {
          val key = keyOverride?.trim().orEmpty().ifEmpty { configStore.getEffectiveGroqKey() }
          groqClient.testConnection(key)
        }
      }
    configStore.recordConnectionTest(result)
    return result
  }

  suspend fun sendMessage(
    conversationId: Long,
    userPrompt: String,
    attachments: List<AttachmentItem>,
    model: AiModelOption,
    systemPromptExtra: String = "",
    screenFrameBytes: ByteArray? = null,
  ): Long =
    withContext(Dispatchers.IO) {
      val effectiveAttachments =
        if (screenFrameBytes != null) {
          val savedFrame = attachmentStorage.saveJpegBytes(screenFrameBytes, prefix = "screen")
          if (savedFrame != null) attachments + savedFrame else attachments
        } else {
          attachments
        }

      val now = System.currentTimeMillis()
      val existingMessages = dao.getMessagesOnce(conversationId)
      if (existingMessages.isEmpty()) {
        val title = userPrompt.trim().take(48).ifBlank { "Visual Query" }
        dao.updateConversationMeta(conversationId, title, now, model.name)
      } else {
        dao.touchConversation(conversationId, now)
      }

      dao.insertMessage(
        MessageEntity(
          conversationId = conversationId,
          role = MessageEntity.ROLE_USER,
          content = userPrompt,
          attachmentsJson = JsonSerializers.encodeAttachments(effectiveAttachments),
          createdAt = now,
        ),
      )

      val cfg = configStore.snapshot.value
      val effectiveGeminiId = cfg.effectiveGeminiModelId()
      val displayProviderLabel =
        if (model.provider == AiProvider.GEMINI && cfg.verifiedGeminiModelIdOverride != null) {
          cfg.verifiedGeminiModelIdOverride
        } else {
          model.displayName
        }

      val assistantMsgId =
        dao.insertMessage(
          MessageEntity(
            conversationId = conversationId,
            role = MessageEntity.ROLE_ASSISTANT,
            content = "",
            providerLabel = displayProviderLabel,
            createdAt = now + 1,
          ),
        )

      // Ambiguity check when prompt is too vague without attachments
      val ambiguity = Slot1MainBrain.detectAmbiguity(userPrompt, effectiveAttachments.isNotEmpty())
      if (ambiguity.isAmbiguous && ambiguity.clarificationPrompt != null) {
        dao.updateMessageResponse(
          messageId = assistantMsgId,
          content = ambiguity.clarificationPrompt,
          citationsJson = "[]",
          sourceSummaryLabel = "Clarification",
          providerLabel = "Slot 1 Brain",
          isError = false,
        )
        return@withContext assistantMsgId
      }

      // Strict Model Check: never silently switch if verified catalog shows model unavailable
      if (model.provider == AiProvider.GEMINI) {
        val check = checkActiveGeminiModelOrPrompt()
        if (check.state == ModelVerificationState.UNAVAILABLE_NEEDS_CONFIRMATION) {
          dao.updateMessageResponse(
            messageId = assistantMsgId,
            content = "${check.reason}\nOpen Settings -> AI Configuration to confirm a verified model.",
            citationsJson = "[]",
            sourceSummaryLabel = "Model Verification Needed",
            providerLabel = effectiveGeminiId,
            isError = true,
          )
          return@withContext assistantMsgId
        }
      }

      val hasVision = effectiveAttachments.any { it.isImage }
      val hasDocs = effectiveAttachments.any { !it.isImage }
      val orchestration =
        agentOrchestrator.prepareOrchestration(
          prompt = userPrompt,
          hasVisionInput = hasVision,
          hasDocumentInput = hasDocs,
          automationEnabled = cfg.agentAutomationEnabled,
        )

      val turns = buildTurnsForModel(existingMessages, userPrompt, effectiveAttachments)
      val systemPrompt =
        mainBrain.buildSlot1SystemPrompt(
          userPrompt = userPrompt,
          modeInstruction = systemPromptExtra,
          memoryFeatureEnabled = cfg.memoryEnabled,
        )

      val textBuffer = StringBuilder()
      var citations: List<WebCitation> = emptyList()
      var usedGrounding = false
      var lastDbUpdate = 0L
      val estInputTokens = ApiQuotaManager.estimateTokens(systemPrompt + turns.sumOf { it.text.length }.toString())

      runCatching {
        quotaManager.withThrottledSlot(estimatedInputTokens = estInputTokens) {
          val streamFlow =
            when (model.provider) {
              AiProvider.GEMINI -> {
                val key = configStore.getEffectiveGeminiKey()
                val useSearch =
                  model.supportsGoogleSearch && cfg.searchGroundingEnabled
                geminiClient.streamChat(
                  apiKey = key,
                  modelId = effectiveGeminiId,
                  turns = turns,
                  systemPrompt = systemPrompt,
                  enableGoogleSearch = useSearch,
                )
              }
              AiProvider.GROQ -> {
                val key = configStore.getEffectiveGroqKey()
                groqClient.streamChat(
                  apiKey = key,
                  modelId = model.apiModelId,
                  turns = turns,
                  systemPrompt = systemPrompt,
                )
              }
            }

          streamFlow.collect { chunk ->
            if (chunk.textDelta.isNotEmpty()) {
              textBuffer.append(chunk.textDelta)
            }
            if (chunk.citations.isNotEmpty()) {
              citations = chunk.citations
            }
            if (chunk.usedGoogleGrounding) {
              usedGrounding = true
            }

            val elapsed = System.currentTimeMillis() - lastDbUpdate
            if (chunk.isDone || elapsed >= 85L) {
              lastDbUpdate = System.currentTimeMillis()
              val label = buildSourceLabel(displayProviderLabel, usedGrounding, citations.size)
              dao.updateMessageResponse(
                messageId = assistantMsgId,
                content = textBuffer.toString(),
                citationsJson = JsonSerializers.encodeCitations(citations),
                sourceSummaryLabel = label,
                providerLabel = displayProviderLabel,
                isError = false,
              )
            }
          }
        }

        val finalContent = textBuffer.toString().ifBlank { "No text response returned by $displayProviderLabel." }
        quotaManager.recordActualTokens(ApiQuotaManager.estimateTokens(finalContent).toLong())
        dao.updateMessageResponse(
          messageId = assistantMsgId,
          content = finalContent,
          citationsJson = JsonSerializers.encodeCitations(citations),
          sourceSummaryLabel = buildSourceLabel(displayProviderLabel, usedGrounding, citations.size),
          providerLabel = displayProviderLabel,
          isError = false,
        )
        agentOrchestrator.finalizePlan(
          planId = orchestration.planId,
          success = true,
          summaryNote = finalContent.take(120),
        )
      }.onFailure { err ->
        val errText = err.message ?: "Unable to reach $displayProviderLabel."
        dao.updateMessageResponse(
          messageId = assistantMsgId,
          content = errText,
          citationsJson = "[]",
          sourceSummaryLabel = "Error",
          providerLabel = displayProviderLabel,
          isError = true,
        )
        agentOrchestrator.finalizePlan(
          planId = orchestration.planId,
          success = false,
          summaryNote = errText,
        )
      }

      assistantMsgId
    }

  suspend fun generateCompactAssistantReply(
    prompt: String,
    screenFrameBytes: ByteArray?,
    attachments: List<AttachmentItem> = emptyList(),
  ): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val cfg = configStore.snapshot.value
        val modelId = cfg.effectiveGeminiModelId()
        if (cfg.selectedModel.provider == AiProvider.GEMINI) {
          val check = checkActiveGeminiModelOrPrompt()
          if (check.state == ModelVerificationState.UNAVAILABLE_NEEDS_CONFIRMATION) {
            throw IllegalStateException(check.reason)
          }
        }

        val ambiguity = Slot1MainBrain.detectAmbiguity(prompt, screenFrameBytes != null || attachments.isNotEmpty())
        if (ambiguity.isAmbiguous && ambiguity.clarificationPrompt != null) {
          return@runCatching ambiguity.clarificationPrompt
        }

        val images = mutableListOf<ByteArray>()
        if (screenFrameBytes != null) {
          images.add(AttachmentStorage.downscaleJpegBytes(screenFrameBytes))
        }
        attachments.filter { it.isImage }.forEach { att ->
          attachmentStorage.readAttachmentBytes(att)?.let { images.add(it) }
        }

        val sysPrompt =
          mainBrain.buildSlot1SystemPrompt(
            userPrompt = prompt,
            modeInstruction = "Be concise, mobile-friendly, and structured for a compact overlay assistant.",
            memoryFeatureEnabled = cfg.memoryEnabled,
          )
        val turnText =
          buildString {
            if (screenFrameBytes != null) append("[Shared screen context attached]\n")
            attachments.filterNot { it.isImage }.forEach { att ->
              val preview = attachmentStorage.readTextPreview(att)
              if (preview != null) append("[File: ${att.displayName}]\n$preview\n")
            }
            append(prompt.ifBlank { "Analyze the attached visual context." })
          }

        val cacheKey =
          if (images.isEmpty()) "compact:$modelId:${prompt.trim().lowercase()}" else ""
        quotaManager.executeCachedTextRequest(
          cacheKey = cacheKey,
          estimatedInputTokens = ApiQuotaManager.estimateTokens(sysPrompt + turnText),
        ) {
          when (cfg.selectedModel.provider) {
            AiProvider.GEMINI -> {
              val key = configStore.getEffectiveGeminiKey()
              val (reply, _) =
                geminiClient.generateContentOnce(
                  apiKey = key,
                  modelId = modelId,
                  turns = listOf(ChatTurnInput(role = "user", text = turnText, jpegImages = images)),
                  systemPrompt = sysPrompt,
                  enableGoogleSearch = cfg.searchGroundingEnabled && images.isEmpty(),
                )
              reply.trim().ifBlank { "No response returned by Gemini." }
            }
            AiProvider.GROQ -> {
              val key = configStore.getEffectiveGroqKey()
              groqClient.generateOnce(
                apiKey = key,
                modelId = cfg.selectedModel.apiModelId,
                turns = listOf(ChatTurnInput(role = "user", text = turnText, jpegImages = images)),
                systemPrompt = sysPrompt,
              ).trim().ifBlank { "No response returned by Groq." }
            }
          }
        }
      }
    }

  suspend fun generateLiveVoiceReply(
    spokenPrompt: String,
    model: AiModelOption,
    screenFrameBytes: ByteArray?,
    historyTurns: List<ChatTurnInput>,
  ): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val cfg = configStore.snapshot.value
        val modelId = cfg.effectiveGeminiModelId()
        if (model.provider == AiProvider.GEMINI) {
          val check = checkActiveGeminiModelOrPrompt()
          if (check.state == ModelVerificationState.UNAVAILABLE_NEEDS_CONFIRMATION) {
            throw IllegalStateException(check.reason)
          }
        }

        val currentTurn =
          ChatTurnInput(
            role = "user",
            text =
              if (screenFrameBytes != null) {
                "[Shared screen frame attached] $spokenPrompt"
              } else {
                spokenPrompt
              },
            jpegImages =
              if (screenFrameBytes != null) listOf(AttachmentStorage.downscaleJpegBytes(screenFrameBytes))
              else emptyList(),
          )
        val allTurns = historyTurns.takeLast(6) + currentTurn
        val voiceSystemPrompt =
          mainBrain.buildSlot1SystemPrompt(
            userPrompt = spokenPrompt,
            modeInstruction = "MOUSOMI Live mode. Reply concisely in 1 to 3 clear sentences without clutter.",
            memoryFeatureEnabled = cfg.memoryEnabled,
          )

        quotaManager.withThrottledSlot(estimatedInputTokens = ApiQuotaManager.estimateTokens(spokenPrompt + voiceSystemPrompt)) {
          when (model.provider) {
            AiProvider.GEMINI -> {
              val key = configStore.getEffectiveGeminiKey()
              val (reply, _) =
                geminiClient.generateContentOnce(
                  apiKey = key,
                  modelId = modelId,
                  turns = allTurns,
                  systemPrompt = voiceSystemPrompt,
                  enableGoogleSearch = cfg.searchGroundingEnabled && screenFrameBytes == null,
                )
              reply.trim().ifBlank { "I didn't receive a reply." }
            }
            AiProvider.GROQ -> {
              val key = configStore.getEffectiveGroqKey()
              groqClient.generateOnce(
                apiKey = key,
                modelId = model.apiModelId,
                turns = allTurns,
                systemPrompt = voiceSystemPrompt,
              ).trim().ifBlank { "I didn't receive a reply." }
            }
          }
        }
      }
    }

  suspend fun runSearchResearch(
    query: String,
    category: SearchCategory,
  ): SearchResearchBundle {
    val cfg = configStore.snapshot.value
    val modelId = cfg.effectiveGeminiModelId()
    val est = ApiQuotaManager.estimateTokens(query)
    return quotaManager.withThrottledSlot(estimatedInputTokens = est) {
      searchRepository.search(
        query = query,
        category = category,
        geminiApiKey = configStore.getEffectiveGeminiKey(),
        groqApiKey = configStore.getEffectiveGroqKey(),
        geminiModelId = modelId,
      )
    }
  }

  suspend fun analyzeVisualWithLens(
    rawJpegBytes: ByteArray,
    mode: LensMode,
    userQuestion: String = "",
  ): LensAnalysisResult =
    withContext(Dispatchers.IO) {
      val scaledJpeg = AttachmentStorage.downscaleJpegBytes(rawJpegBytes)
      val cfg = configStore.snapshot.value
      val geminiKey = configStore.getEffectiveGeminiKey()
      val groqKey = configStore.getEffectiveGroqKey()
      val geminiModelId = cfg.effectiveGeminiModelId()

      val instruction =
        when (mode) {
          LensMode.SEARCH ->
            "Identify the main object, product, landmark, plant, or topic in this image. First line: SEARCH_QUERY: <short 2-5 word web search query>. Then provide a concise factual description."
          LensMode.TEXT ->
            "Extract all visible text accurately from this image verbatim. On the first line write SEARCH_QUERY: <short topic or first key phrase>. Then output the extracted text cleanly."
          LensMode.TRANSLATE ->
            "Detect any visible text in this image, translate it cleanly into English or Bengali as helpful. First line: SEARCH_QUERY: <short topic>. Then list Original Text and Translation."
          LensMode.IDENTIFY ->
            "Identify the specific species, brand, model, dish, or landmark shown. First line: SEARCH_QUERY: <exact name>. Then give helpful details."
        }
      val finalUserText =
        if (userQuestion.isNotBlank()) "$instruction\nUser note: $userQuestion" else instruction

      val turn = ChatTurnInput(role = "user", text = finalUserText, jpegImages = listOf(scaledJpeg))

      val aiResponse: Pair<String, String> =
        when {
          geminiKey.isNotBlank() -> {
            val check = checkActiveGeminiModelOrPrompt()
            if (check.state == ModelVerificationState.UNAVAILABLE_NEEDS_CONFIRMATION) {
              return@withContext LensAnalysisResult(
                answerText = "",
                detectedSubjectQuery = "",
                citations = emptyList(),
                providerUsed = geminiModelId,
                errorMessage = check.reason,
              )
            }
            val res =
              runCatching {
                quotaManager.withThrottledSlot(estimatedInputTokens = 320) {
                  geminiClient.generateContentOnce(
                    apiKey = geminiKey,
                    modelId = geminiModelId,
                    turns = listOf(turn),
                    systemPrompt = "You are MOUSOMI Visual Lens. Be concise and accurate.",
                    enableGoogleSearch = false,
                  ).first
                }
              }
            if (res.isFailure) {
              return@withContext LensAnalysisResult(
                answerText = "",
                detectedSubjectQuery = "",
                citations = emptyList(),
                providerUsed = "Gemini Vision ($geminiModelId)",
                errorMessage = res.exceptionOrNull()?.message ?: "Gemini Vision analysis failed",
              )
            }
            res.getOrThrow() to "Gemini Vision ($geminiModelId)"
          }
          groqKey.isNotBlank() -> {
            val res =
              runCatching {
                groqClient.generateOnce(
                  apiKey = groqKey,
                  modelId = GroqApiClient.VISION_FALLBACK_MODEL,
                  turns = listOf(turn),
                  systemPrompt = "You are MOUSOMI Visual Lens. Be concise and accurate.",
                )
              }
            if (res.isFailure) {
              return@withContext LensAnalysisResult(
                answerText = "",
                detectedSubjectQuery = "",
                citations = emptyList(),
                providerUsed = "Groq Llama 4 Vision",
                errorMessage = res.exceptionOrNull()?.message ?: "Groq Vision analysis failed",
              )
            }
            res.getOrThrow() to "Groq Llama 4 Vision"
          }
          else -> {
            return@withContext LensAnalysisResult(
              answerText = "",
              detectedSubjectQuery = "",
              citations = emptyList(),
              providerUsed = "Unconfigured",
              errorMessage = "Configure a Gemini or Groq API key in Settings to analyze images.",
            )
          }
        }

      val rawText = aiResponse.first
      val lines = rawText.lines()
      val queryLine = lines.firstOrNull { it.startsWith("SEARCH_QUERY:", ignoreCase = true) }
      val detectedQuery =
        queryLine?.substringAfter(":")?.trim().orEmpty()
          .ifBlank { lines.firstOrNull { it.isNotBlank() }?.take(60).orEmpty() }
      val displayAnswer =
        lines.filterNot { it.startsWith("SEARCH_QUERY:", ignoreCase = true) }
          .joinToString("\n")
          .trim()

      val webCitations =
        if (detectedQuery.isNotBlank()) {
          searchRepository.search(
            query = detectedQuery,
            category = SearchCategory.WEB,
            geminiApiKey = "",
            groqApiKey = "",
            geminiModelId = geminiModelId,
          ).citations
        } else {
          emptyList()
        }

      LensAnalysisResult(
        answerText = displayAnswer.ifBlank { rawText },
        detectedSubjectQuery = detectedQuery,
        citations = webCitations,
        providerUsed = aiResponse.second,
      )
    }

  private fun buildTurnsForModel(
    history: List<MessageEntity>,
    currentPrompt: String,
    currentAttachments: List<AttachmentItem>,
  ): List<ChatTurnInput> {
    val turns = mutableListOf<ChatTurnInput>()
    history.filter { !it.isError && it.content.isNotBlank() }.takeLast(10).forEach { msg ->
      val role = if (msg.role == MessageEntity.ROLE_USER) "user" else "model"
      turns.add(ChatTurnInput(role = role, text = msg.content))
    }

    val imageBytesList = mutableListOf<ByteArray>()
    val textAttachmentsContext = StringBuilder()
    currentAttachments.forEach { item ->
      if (item.isImage) {
        val bytes = attachmentStorage.readAttachmentBytes(item)
        if (bytes != null) imageBytesList.add(bytes)
      } else {
        val preview = attachmentStorage.readTextPreview(item)
        if (preview != null) {
          textAttachmentsContext.append("\n\n[File: ${item.displayName}]\n$preview")
        } else {
          val fileExists = File(item.localFilePath).exists()
          textAttachmentsContext.append("\n[Attached binary file: ${item.displayName}, type=${item.mimeType}, available=$fileExists]")
        }
      }
    }

    val combinedPrompt =
      (currentPrompt + textAttachmentsContext.toString()).trim()
        .ifBlank { "Please analyze the attached image(s)." }
    turns.add(ChatTurnInput(role = "user", text = combinedPrompt, jpegImages = imageBytesList))
    return turns
  }

  private fun buildSourceLabel(providerLabel: String, usedGrounding: Boolean, citationCount: Int): String {
    return when {
      usedGrounding && citationCount > 0 -> "Google Search • $citationCount sites"
      usedGrounding -> "Google Search"
      else -> providerLabel
    }
  }

  companion object {
    @Volatile
    private var sharedInstance: AssistantRepository? = null

    fun getInstance(context: Context): AssistantRepository {
      return sharedInstance ?: synchronized(this) {
        sharedInstance ?: run {
          val app = context.applicationContext
          val db = MousomiDatabase.getInstance(app)
          AssistantRepository(
            dao = db.assistantDao(),
            slot1Dao = db.slot1Dao(),
            configStore = ApiConfigStore(app),
            attachmentStorage = AttachmentStorage(app),
          ).also { sharedInstance = it }
        }
      }
    }
  }
}
