package com.example.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ActivityLogEntity
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.TaskPlanEntity
import com.example.data.model.AiModelOption
import com.example.data.model.AiProvider
import com.example.data.model.ModelAvailabilityCheck
import com.example.data.model.ModelVerificationState
import com.example.data.model.QuotaSnapshot
import com.example.data.model.VerifiedGeminiModel
import com.example.data.preferences.ApiConfigurationSnapshot
import com.example.data.repository.AssistantRepository
import com.example.domain.agents.AgentDomainCluster
import com.example.domain.tools.GlobalStopController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsAiUiState(
  val config: ApiConfigurationSnapshot = ApiConfigurationSnapshot(),
  val geminiKeyDraft: String = "",
  val groqKeyDraft: String = "",
  val memoryDraft: String = "",
  val isTestingGemini: Boolean = false,
  val isTestingGroq: Boolean = false,
  val isVerifyingModels: Boolean = false,
  val verifiedModels: List<VerifiedGeminiModel> = emptyList(),
  val modelVerificationState: ModelVerificationState = ModelVerificationState.UNVERIFIED,
  val modelAvailabilityAlert: ModelAvailabilityCheck? = null,
  val quotaSnapshot: QuotaSnapshot = QuotaSnapshot(),
  val memories: List<MemoryEntryEntity> = emptyList(),
  val activityLogs: List<ActivityLogEntity> = emptyList(),
  val taskPlans: List<TaskPlanEntity> = emptyList(),
  val agentClusters: List<AgentDomainCluster> = emptyList(),
  val totalRegisteredAgents: Int = 100,
  val notice: String? = null,
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = AssistantRepository.getInstance(application)

  private val _uiState =
    MutableStateFlow(
      SettingsAiUiState(
        config = repository.configStore.snapshot.value,
        geminiKeyDraft = repository.configStore.getUserSavedGeminiKey(),
        groqKeyDraft = repository.configStore.getUserSavedGroqKey(),
        agentClusters = repository.agentOrchestrator.getDomainClusters(),
        totalRegisteredAgents = repository.agentOrchestrator.registeredAgentCount(),
      ),
    )
  val uiState: StateFlow<SettingsAiUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      repository.configStore.snapshot.collect { snap ->
        _uiState.update { it.copy(config = snap) }
      }
    }
    viewModelScope.launch {
      repository.modelCatalog.verifiedModels.collect { list ->
        _uiState.update { it.copy(verifiedModels = list) }
      }
    }
    viewModelScope.launch {
      repository.modelCatalog.verificationState.collect { st ->
        _uiState.update { it.copy(modelVerificationState = st) }
      }
    }
    viewModelScope.launch {
      repository.modelAvailabilityAlert.collect { alert ->
        _uiState.update { it.copy(modelAvailabilityAlert = alert) }
      }
    }
    viewModelScope.launch {
      repository.quotaManager.snapshot.collect { q ->
        _uiState.update { it.copy(quotaSnapshot = q) }
      }
    }
    viewModelScope.launch {
      repository.mainBrain.observeMemories().collect { items ->
        _uiState.update { it.copy(memories = items) }
      }
    }
    viewModelScope.launch {
      repository.mainBrain.observeActivityLogs().collect { logs ->
        _uiState.update { it.copy(activityLogs = logs) }
      }
    }
    viewModelScope.launch {
      repository.mainBrain.observeTaskPlans().collect { plans ->
        _uiState.update { it.copy(taskPlans = plans) }
      }
    }
  }

  fun updateGeminiKeyDraft(value: String) {
    _uiState.update { it.copy(geminiKeyDraft = value) }
  }

  fun updateGroqKeyDraft(value: String) {
    _uiState.update { it.copy(groqKeyDraft = value) }
  }

  fun updateMemoryDraft(value: String) {
    _uiState.update { it.copy(memoryDraft = value) }
  }

  fun saveGeminiKey() {
    val key = _uiState.value.geminiKeyDraft.trim()
    repository.configStore.saveGeminiKey(key)
    _uiState.update {
      it.copy(
        geminiKeyDraft = key,
        notice = if (key.isEmpty()) "Custom Gemini key cleared" else "Gemini key encrypted & saved",
      )
    }
  }

  fun clearGeminiKey() {
    repository.configStore.saveGeminiKey("")
    _uiState.update {
      it.copy(
        geminiKeyDraft = "",
        notice = "Custom Gemini key removed",
      )
    }
  }

  fun saveGroqKey() {
    val key = _uiState.value.groqKeyDraft.trim()
    repository.configStore.saveGroqKey(key)
    _uiState.update {
      it.copy(
        groqKeyDraft = key,
        notice = if (key.isEmpty()) "Groq key cleared" else "Groq key encrypted & saved",
      )
    }
  }

  fun clearGroqKey() {
    repository.configStore.saveGroqKey("")
    _uiState.update {
      it.copy(
        groqKeyDraft = "",
        notice = "Groq key removed",
      )
    }
  }

  fun testGeminiConnection() {
    if (_uiState.value.isTestingGemini) return
    viewModelScope.launch {
      _uiState.update { it.copy(isTestingGemini = true) }
      val draft = _uiState.value.geminiKeyDraft.trim()
      if (draft.isNotEmpty()) {
        repository.configStore.saveGeminiKey(draft)
      }
      val result = repository.testProviderConnection(AiProvider.GEMINI, draft.ifEmpty { null })
      _uiState.update {
        it.copy(
          isTestingGemini = false,
          notice =
            if (result.success) "Gemini connected (${result.latencyMs}ms)"
            else result.statusText,
        )
      }
    }
  }

  fun verifyGeminiModels() {
    if (_uiState.value.isVerifyingModels) return
    viewModelScope.launch {
      _uiState.update { it.copy(isVerifyingModels = true) }
      val draft = _uiState.value.geminiKeyDraft.trim()
      val res = repository.verifyLiveGeminiModels(draft.ifEmpty { null })
      _uiState.update {
        it.copy(
          isVerifyingModels = false,
          notice =
            if (res.success) "Verified ${res.models.size} live Gemini models (${res.latencyMs}ms)"
            else (res.errorMessage ?: "Model verification failed"),
        )
      }
    }
  }

  fun selectVerifiedGeminiModel(modelId: String) {
    repository.configStore.selectVerifiedGeminiModelId(modelId)
    repository.dismissModelAvailabilityAlert()
    _uiState.update {
      it.copy(notice = "Active Gemini model verified & set to $modelId")
    }
  }

  fun dismissModelAvailabilityAlert() {
    repository.dismissModelAvailabilityAlert()
  }

  fun testGroqConnection() {
    if (_uiState.value.isTestingGroq) return
    viewModelScope.launch {
      _uiState.update { it.copy(isTestingGroq = true) }
      val draft = _uiState.value.groqKeyDraft.trim()
      if (draft.isNotEmpty()) {
        repository.configStore.saveGroqKey(draft)
      }
      val result = repository.testProviderConnection(AiProvider.GROQ, draft.ifEmpty { null })
      _uiState.update {
        it.copy(
          isTestingGroq = false,
          notice =
            if (result.success) "Groq connected (${result.latencyMs}ms)"
            else result.statusText,
        )
      }
    }
  }

  fun selectDefaultModel(model: AiModelOption) {
    repository.configStore.selectModel(model)
    val noticeMsg =
      if (model.provider == AiProvider.GEMINI) {
        val check = repository.checkActiveGeminiModelOrPrompt()
        if (check.reason.isNotBlank()) check.reason else "Default model set to ${model.displayName}"
      } else {
        "Default model set to ${model.displayName}"
      }
    _uiState.update { it.copy(notice = noticeMsg) }
  }

  fun setSearchGrounding(enabled: Boolean) {
    repository.configStore.setSearchGroundingEnabled(enabled)
  }

  fun setMemoryEnabled(enabled: Boolean) {
    repository.configStore.setMemoryEnabled(enabled)
    _uiState.update {
      it.copy(notice = if (enabled) "User-controlled memory enabled" else "Memory paused (not sent to AI)")
    }
  }

  fun setAgentAutomationEnabled(enabled: Boolean) {
    repository.configStore.setAgentAutomationEnabled(enabled)
    _uiState.update {
      it.copy(
        notice =
          if (enabled) "Agent orchestrator routing enabled"
          else "Single-agent reasoning mode active",
      )
    }
  }

  fun addManualMemory() {
    val content = _uiState.value.memoryDraft.trim()
    if (content.isEmpty()) return
    viewModelScope.launch {
      repository.mainBrain.addMemory(content, category = "User Preference")
      _uiState.update { it.copy(memoryDraft = "", notice = "Memory saved locally") }
    }
  }

  fun toggleMemoryEntry(id: Long, enabled: Boolean) {
    viewModelScope.launch { repository.mainBrain.setMemoryEntryEnabled(id, enabled) }
  }

  fun deleteMemoryEntry(id: Long) {
    viewModelScope.launch { repository.mainBrain.deleteMemory(id) }
  }

  fun clearAllMemories() {
    viewModelScope.launch {
      repository.mainBrain.clearAllMemories()
      _uiState.update { it.copy(notice = "All saved memories deleted") }
    }
  }

  fun setDailyTokenBudget(tokens: Long) {
    repository.configStore.setDailyTokenBudget(tokens)
    repository.quotaManager.setDailyTokenBudget(tokens)
    _uiState.update { it.copy(notice = "Daily token safety cap updated to $tokens") }
  }

  fun resetDailyQuotaCounters() {
    repository.quotaManager.resetDailyCounters()
    _uiState.update { it.copy(notice = "Daily API quota counters reset") }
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

  fun triggerGlobalStopAll() {
    val msg = GlobalStopController.triggerGlobalStopAll(getApplication())
    _uiState.update { it.copy(notice = msg) }
  }

  fun clearNotice() {
    _uiState.update { it.copy(notice = null) }
  }
}
