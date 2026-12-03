package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.example.BuildConfig
import com.example.data.model.AiModelOption
import com.example.data.model.AiProvider
import com.example.data.model.ConnectionTestResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ApiConfigurationSnapshot(
  val hasGeminiKey: Boolean = false,
  val hasGroqKey: Boolean = false,
  val geminiKeyFromUserOverride: Boolean = false,
  val groqKeyFromUserOverride: Boolean = false,
  val maskedGeminiKey: String = "Not configured",
  val maskedGroqKey: String = "Not configured",
  val selectedModel: AiModelOption = AiModelOption.GEMINI_LIVE_API,
  val verifiedGeminiModelIdOverride: String? = null,
  val searchGroundingEnabled: Boolean = true,
  val memoryEnabled: Boolean = true,
  val agentAutomationEnabled: Boolean = true,
  val dailyTokenBudget: Long = 1_000_000L,
  val isReducedMotion: Boolean = false,
  val geminiTestResult: ConnectionTestResult? = null,
  val groqTestResult: ConnectionTestResult? = null,
) {
  fun effectiveGeminiModelId(): String {
    return verifiedGeminiModelIdOverride?.takeIf { it.isNotBlank() } ?: selectedModel.apiModelId
  }
}

class ApiConfigStore(context: Context) {
  private val appContext = context.applicationContext
  private val vault = ApiKeyVault(appContext)
  private val prefs: SharedPreferences =
    appContext.getSharedPreferences(PREFS_CONFIG, Context.MODE_PRIVATE)

  private val _snapshot = MutableStateFlow(buildSnapshot())
  val snapshot: StateFlow<ApiConfigurationSnapshot> = _snapshot.asStateFlow()

  fun getEffectiveGeminiKey(): String {
    val userKey = vault.readSecret(ApiKeyVault.KEY_GEMINI).trim()
    if (userKey.isNotEmpty()) return userKey
    return cleanBuildConfigKey(BuildConfig.GEMINI_API_KEY)
  }

  fun getEffectiveGroqKey(): String {
    return vault.readSecret(ApiKeyVault.KEY_GROQ).trim()
  }

  fun getUserSavedGeminiKey(): String = vault.readSecret(ApiKeyVault.KEY_GEMINI).trim()

  fun getUserSavedGroqKey(): String = vault.readSecret(ApiKeyVault.KEY_GROQ).trim()

  fun saveGeminiKey(key: String) {
    vault.saveSecret(ApiKeyVault.KEY_GEMINI, key)
    _snapshot.value = buildSnapshot(
      geminiTest = _snapshot.value.geminiTestResult,
      groqTest = _snapshot.value.groqTestResult,
    )
  }

  fun saveGroqKey(key: String) {
    vault.saveSecret(ApiKeyVault.KEY_GROQ, key)
    _snapshot.value = buildSnapshot(
      geminiTest = _snapshot.value.geminiTestResult,
      groqTest = _snapshot.value.groqTestResult,
    )
  }

  fun selectModel(model: AiModelOption) {
    prefs.edit()
      .putString(KEY_SELECTED_MODEL, model.name)
      .remove(KEY_VERIFIED_GEMINI_MODEL_ID)
      .apply()
    _snapshot.update { it.copy(selectedModel = model, verifiedGeminiModelIdOverride = null) }
  }

  fun selectVerifiedGeminiModelId(modelId: String) {
    val clean = modelId.removePrefix("models/").trim()
    prefs.edit().putString(KEY_VERIFIED_GEMINI_MODEL_ID, clean).apply()
    _snapshot.update { it.copy(verifiedGeminiModelIdOverride = clean) }
  }

  fun setSearchGroundingEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_SEARCH_GROUNDING, enabled).apply()
    _snapshot.update { it.copy(searchGroundingEnabled = enabled) }
  }

  fun setMemoryEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_MEMORY_ENABLED, enabled).apply()
    _snapshot.update { it.copy(memoryEnabled = enabled) }
  }

  fun setAgentAutomationEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_AGENT_AUTOMATION_ENABLED, enabled).apply()
    _snapshot.update { it.copy(agentAutomationEnabled = enabled) }
  }

  fun setDailyTokenBudget(budgetTokens: Long) {
    val safe = budgetTokens.coerceIn(10_000L, 50_000_000L)
    prefs.edit().putLong(KEY_DAILY_TOKEN_BUDGET, safe).apply()
    _snapshot.update { it.copy(dailyTokenBudget = safe) }
  }

  fun setReducedMotion(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_REDUCED_MOTION, enabled).apply()
    _snapshot.update { it.copy(isReducedMotion = enabled) }
  }

  fun recordConnectionTest(result: ConnectionTestResult) {
    _snapshot.update { current ->
      when (result.provider) {
        AiProvider.GEMINI -> current.copy(geminiTestResult = result)
        AiProvider.GROQ -> current.copy(groqTestResult = result)
      }
    }
  }

  private fun buildSnapshot(
    geminiTest: ConnectionTestResult? = null,
    groqTest: ConnectionTestResult? = null,
  ): ApiConfigurationSnapshot {
    val userGemini = vault.readSecret(ApiKeyVault.KEY_GEMINI).trim()
    val effectiveGemini = getEffectiveGeminiKey()
    val effectiveGroq = getEffectiveGroqKey()
    val model = AiModelOption.fromNameOrDefault(prefs.getString(KEY_SELECTED_MODEL, null))
    val verifiedId = prefs.getString(KEY_VERIFIED_GEMINI_MODEL_ID, null)?.takeIf { it.isNotBlank() }
    val grounding = prefs.getBoolean(KEY_SEARCH_GROUNDING, true)
    val memoryEnabled = prefs.getBoolean(KEY_MEMORY_ENABLED, true)
    val agentsEnabled = prefs.getBoolean(KEY_AGENT_AUTOMATION_ENABLED, true)
    val dailyBudget = prefs.getLong(KEY_DAILY_TOKEN_BUDGET, 1_000_000L)
    val reducedMotion = prefs.getBoolean(KEY_REDUCED_MOTION, false)

    return ApiConfigurationSnapshot(
      hasGeminiKey = effectiveGemini.isNotEmpty(),
      hasGroqKey = effectiveGroq.isNotEmpty(),
      geminiKeyFromUserOverride = userGemini.isNotEmpty(),
      groqKeyFromUserOverride = effectiveGroq.isNotEmpty(),
      maskedGeminiKey = maskApiKey(effectiveGemini),
      maskedGroqKey = maskApiKey(effectiveGroq),
      selectedModel = model,
      verifiedGeminiModelIdOverride = verifiedId,
      searchGroundingEnabled = grounding,
      memoryEnabled = memoryEnabled,
      agentAutomationEnabled = agentsEnabled,
      dailyTokenBudget = dailyBudget,
      isReducedMotion = reducedMotion,
      geminiTestResult = geminiTest,
      groqTestResult = groqTest,
    )
  }

  companion object {
    private const val PREFS_CONFIG = "mousomi_app_config"
    private const val KEY_SELECTED_MODEL = "selected_model"
    private const val KEY_VERIFIED_GEMINI_MODEL_ID = "verified_gemini_model_id"
    private const val KEY_SEARCH_GROUNDING = "search_grounding_enabled"
    private const val KEY_MEMORY_ENABLED = "memory_enabled"
    private const val KEY_AGENT_AUTOMATION_ENABLED = "agent_automation_enabled"
    private const val KEY_DAILY_TOKEN_BUDGET = "daily_token_budget"
    private const val KEY_REDUCED_MOTION = "reduced_motion_enabled"

    fun maskApiKey(key: String): String {
      val trimmed = key.trim()
      if (trimmed.isEmpty()) return "Not configured"
      if (trimmed.length <= 8) return "••••" + trimmed.takeLast(2)
      return "${trimmed.take(4)}••••••••${trimmed.takeLast(4)}"
    }

    private fun cleanBuildConfigKey(raw: String?): String {
      val trimmed = raw?.trim().orEmpty()
      if (trimmed.isEmpty() || trimmed == "MY_GEMINI_API_KEY" || trimmed == "null") return ""
      return trimmed
    }
  }
}
