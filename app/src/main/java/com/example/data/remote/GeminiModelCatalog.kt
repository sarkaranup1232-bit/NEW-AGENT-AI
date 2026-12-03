package com.example.data.remote

import com.example.data.model.ModelAvailabilityCheck
import com.example.data.model.ModelVerificationState
import com.example.data.model.VerifiedGeminiModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class CatalogSyncResult(
  val success: Boolean,
  val models: List<VerifiedGeminiModel>,
  val latencyMs: Long,
  val errorMessage: String? = null,
)

/**
 * Fetches and verifies real Gemini models directly from `/v1beta/models`.
 * Enforces strict accuracy: never invents model names and never silently substitutes models.
 */
class GeminiModelCatalog(
  private val baseUrl: String = GeminiApiClient.DEFAULT_BASE_URL,
  private val okHttpClient: OkHttpClient = GeminiApiClient.defaultOkHttpClient(),
) {
  private val _verifiedModels = MutableStateFlow<List<VerifiedGeminiModel>>(emptyList())
  val verifiedModels: StateFlow<List<VerifiedGeminiModel>> = _verifiedModels.asStateFlow()

  private val _verificationState =
    MutableStateFlow(ModelVerificationState.UNVERIFIED)
  val verificationState: StateFlow<ModelVerificationState> = _verificationState.asStateFlow()

  private val _lastSyncError = MutableStateFlow<String?>(null)
  val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()

  suspend fun fetchAndVerifyModels(apiKey: String): CatalogSyncResult =
    withContext(Dispatchers.IO) {
      val trimmed = apiKey.trim()
      if (trimmed.isEmpty()) {
        _verificationState.value = ModelVerificationState.ERROR
        _lastSyncError.value = "Gemini API key is required to verify live models."
        return@withContext CatalogSyncResult(
          success = false,
          models = emptyList(),
          latencyMs = 0L,
          errorMessage = "Gemini API key is required to verify live models.",
        )
      }

      _verificationState.value = ModelVerificationState.CHECKING
      val start = System.currentTimeMillis()
      val request =
        Request.Builder()
          .url("${baseUrl.trimEnd('/')}/v1beta/models?pageSize=100")
          .addHeader("x-goog-api-key", trimmed)
          .get()
          .build()

      runCatching {
        okHttpClient.newCall(request).execute().use { response ->
          val latency = System.currentTimeMillis() - start
          val body = response.body?.string().orEmpty()
          if (!response.isSuccessful) {
            val detail =
              runCatching {
                JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
              }.getOrDefault("").ifBlank { "Gemini HTTP ${response.code}" }
            _verificationState.value = ModelVerificationState.ERROR
            _lastSyncError.value = detail
            return@withContext CatalogSyncResult(
              success = false,
              models = emptyList(),
              latencyMs = latency,
              errorMessage = detail,
            )
          }

          val parsed = parseModelsPayload(body)
          _verifiedModels.value = parsed
          _verificationState.value = ModelVerificationState.VERIFIED_AVAILABLE
          _lastSyncError.value = null
          CatalogSyncResult(
            success = true,
            models = parsed,
            latencyMs = latency,
          )
        }
      }.getOrElse { err ->
        val latency = System.currentTimeMillis() - start
        val msg = err.message ?: "Network error querying Gemini models"
        _verificationState.value = ModelVerificationState.ERROR
        _lastSyncError.value = msg
        CatalogSyncResult(
          success = false,
          models = emptyList(),
          latencyMs = latency,
          errorMessage = msg,
        )
      }
    }

  /**
   * Checks whether `requestedModelId` exists in the verified `/v1beta/models` response.
   * Never silently switches models: returns alternatives so the UI can explain and request user confirmation.
   */
  fun verifyModelAvailability(requestedModelId: String): ModelAvailabilityCheck {
    val list = _verifiedModels.value
    if (list.isEmpty()) {
      return ModelAvailabilityCheck(
        requestedModelId = requestedModelId,
        state = ModelVerificationState.UNVERIFIED,
        reason = "Live Gemini model catalog has not been fetched yet. Tap 'Verify Models' in Settings.",
      )
    }

    val cleanId = requestedModelId.removePrefix("models/").trim()
    val exactMatch = list.firstOrNull { it.modelId.equals(cleanId, ignoreCase = true) }
    if (exactMatch != null && exactMatch.supportsGenerateContent) {
      return ModelAvailabilityCheck(
        requestedModelId = cleanId,
        state = ModelVerificationState.VERIFIED_AVAILABLE,
        matchedModel = exactMatch,
        reason = "Verified available (${exactMatch.displayName}, in=${exactMatch.inputTokenLimit}, out=${exactMatch.outputTokenLimit}).",
      )
    }

    val suggestions = list.filter { it.supportsGenerateContent }.take(6)
    return ModelAvailabilityCheck(
      requestedModelId = cleanId,
      state = ModelVerificationState.UNAVAILABLE_NEEDS_CONFIRMATION,
      matchedModel = exactMatch,
      suggestedAlternatives = suggestions,
      reason =
        if (exactMatch == null) {
          "Model '$cleanId' was not found in your Gemini API project (/v1beta/models). Choose a verified model below before continuing."
        } else {
          "Model '$cleanId' does not support generateContent on this project. Confirm an alternative model below."
        },
    )
  }

  fun findVerifiedModel(modelId: String): VerifiedGeminiModel? {
    val cleanId = modelId.removePrefix("models/").trim()
    return _verifiedModels.value.firstOrNull { it.modelId.equals(cleanId, ignoreCase = true) }
  }

  companion object {
    fun parseModelsPayload(jsonBody: String): List<VerifiedGeminiModel> {
      if (jsonBody.isBlank()) return emptyList()
      val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return emptyList()
      val arr = root.optJSONArray("models") ?: return emptyList()
      val results = mutableListOf<VerifiedGeminiModel>()
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val resourceName = obj.optString("name").trim()
        if (resourceName.isEmpty()) continue
        val modelId = resourceName.removePrefix("models/")
        val displayName = obj.optString("displayName").trim().ifBlank { modelId }
        val description = obj.optString("description").trim()
        val inputLimit = obj.optInt("inputTokenLimit", 0)
        val outputLimit = obj.optInt("outputTokenLimit", 0)

        val methodsArr = obj.optJSONArray("supportedGenerationMethods")
        val methods = mutableListOf<String>()
        if (methodsArr != null) {
          for (m in 0 until methodsArr.length()) {
            methodsArr.optString(m)?.takeIf { it.isNotBlank() }?.let(methods::add)
          }
        }
        val supportsGen =
          methods.isEmpty() || methods.any { it.equals("generateContent", ignoreCase = true) }
        val supportsStream =
          methods.isEmpty() || methods.any { it.equals("streamGenerateContent", ignoreCase = true) }
        val descLower = description.lowercase()
        val idLower = modelId.lowercase()
        val supportsVision =
          idLower.contains("gemini") &&
            !idLower.contains("embedding") &&
            !descLower.contains("text-only")

        results.add(
          VerifiedGeminiModel(
            modelId = modelId,
            resourceName = resourceName,
            displayName = displayName,
            description = description,
            supportedMethods = methods,
            inputTokenLimit = inputLimit,
            outputTokenLimit = outputLimit,
            supportsVision = supportsVision,
            supportsStreaming = supportsStream,
            supportsGenerateContent = supportsGen,
            isAvailableInProject = true,
          ),
        )
      }
      return results.filter { it.supportsGenerateContent || it.supportedMethods.isEmpty() }
    }
  }
}
