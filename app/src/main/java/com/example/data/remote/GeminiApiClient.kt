package com.example.data.remote

import android.util.Base64
import com.example.data.model.AiProvider
import com.example.data.model.ConnectionTestResult
import com.example.data.model.SourceOriginType
import com.example.data.model.WebCitation
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class AiStreamEvent(
  val textDelta: String = "",
  val citations: List<WebCitation> = emptyList(),
  val usedGoogleGrounding: Boolean = false,
  val isDone: Boolean = false,
)

data class ChatTurnInput(
  val role: String, // "user" or "model"
  val text: String,
  val jpegImages: List<ByteArray> = emptyList(),
)

class GeminiApiClient(
  private val baseUrl: String = DEFAULT_BASE_URL,
  private val okHttpClient: OkHttpClient = defaultOkHttpClient(),
) {

  suspend fun testConnection(apiKey: String): ConnectionTestResult =
    withContext(Dispatchers.IO) {
      val trimmed = apiKey.trim()
      if (trimmed.isEmpty()) {
        return@withContext ConnectionTestResult(
          provider = AiProvider.GEMINI,
          success = false,
          statusText = "Gemini API key is empty",
          latencyMs = 0L,
        )
      }

      val start = System.currentTimeMillis()
      val request =
        Request.Builder()
          .url("${baseUrl.trimEnd('/')}/v1beta/models?pageSize=20")
          .addHeader("x-goog-api-key", trimmed)
          .get()
          .build()

      runCatching {
        okHttpClient.newCall(request).execute().use { response ->
          val latency = System.currentTimeMillis() - start
          val body = response.body?.string().orEmpty()
          if (response.isSuccessful) {
            val modelsCount =
              runCatching { JSONObject(body).optJSONArray("models")?.length() ?: 0 }.getOrDefault(0)
            ConnectionTestResult(
              provider = AiProvider.GEMINI,
              success = true,
              statusText = "Connected • $modelsCount models available",
              latencyMs = latency,
              availableModelsCount = modelsCount,
            )
          } else {
            val detail = parseGeminiErrorMessage(body, response.code)
            ConnectionTestResult(
              provider = AiProvider.GEMINI,
              success = false,
              statusText = detail,
              latencyMs = latency,
            )
          }
        }
      }.getOrElse { error ->
        val latency = System.currentTimeMillis() - start
        ConnectionTestResult(
          provider = AiProvider.GEMINI,
          success = false,
          statusText = error.message ?: "Network error connecting to Gemini API",
          latencyMs = latency,
        )
      }
    }

  fun streamChat(
    apiKey: String,
    modelId: String,
    turns: List<ChatTurnInput>,
    systemPrompt: String,
    enableGoogleSearch: Boolean,
  ): Flow<AiStreamEvent> =
    flow {
      val trimmed = apiKey.trim()
      if (trimmed.isEmpty()) {
        throw IllegalStateException("Gemini API key is not configured. Add it in MOUSOMI AI Settings.")
      }

      val payload = buildGenerateContentPayload(turns, systemPrompt, enableGoogleSearch)
      val url = "${baseUrl.trimEnd('/')}/v1beta/models/$modelId:streamGenerateContent?alt=sse"
      val request =
        Request.Builder()
          .url(url)
          .addHeader("x-goog-api-key", trimmed)
          .addHeader("Accept", "text/event-stream")
          .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
          .build()

      okHttpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          val errBody = response.body?.string().orEmpty()
          throw buildHttpException(errBody, response.code, response.header("Retry-After"))
        }
        val source = response.body?.source() ?: throw IOException("Empty response stream from Gemini")
        val collectedCitations = linkedMapOf<String, WebCitation>()
        var groundingDetected = false

        while (currentCoroutineContext().isActive && !source.exhausted()) {
          val line = source.readUtf8Line() ?: break
          if (!line.startsWith("data:")) continue
          val jsonPart = line.removePrefix("data:").trim()
          if (jsonPart.isEmpty() || jsonPart == "[DONE]") continue

          val parsed = runCatching { JSONObject(jsonPart) }.getOrNull() ?: continue
          val delta = extractTextFromResponse(parsed)
          val chunkCitations = extractGroundingCitations(parsed)
          if (chunkCitations.isNotEmpty()) {
            groundingDetected = true
            chunkCitations.forEach { c -> collectedCitations[c.url] = c }
          }
          if (delta.isNotEmpty() || chunkCitations.isNotEmpty()) {
            emit(
              AiStreamEvent(
                textDelta = delta,
                citations = collectedCitations.values.toList(),
                usedGoogleGrounding = groundingDetected,
                isDone = false,
              ),
            )
          }
        }
        emit(
          AiStreamEvent(
            textDelta = "",
            citations = collectedCitations.values.toList(),
            usedGoogleGrounding = groundingDetected,
            isDone = true,
          ),
        )
      }
    }.flowOn(Dispatchers.IO)

  suspend fun generateContentOnce(
    apiKey: String,
    modelId: String,
    turns: List<ChatTurnInput>,
    systemPrompt: String,
    enableGoogleSearch: Boolean,
  ): Pair<String, List<WebCitation>> =
    withContext(Dispatchers.IO) {
      val trimmed = apiKey.trim()
      if (trimmed.isEmpty()) {
        throw IllegalStateException("Gemini API key is not configured. Add it in MOUSOMI AI Settings.")
      }
      val payload = buildGenerateContentPayload(turns, systemPrompt, enableGoogleSearch)
      val url = "${baseUrl.trimEnd('/')}/v1beta/models/$modelId:generateContent"
      val request =
        Request.Builder()
          .url(url)
          .addHeader("x-goog-api-key", trimmed)
          .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
          .build()

      okHttpClient.newCall(request).execute().use { response ->
        val body = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          throw buildHttpException(body, response.code, response.header("Retry-After"))
        }
        val json = JSONObject(body)
        val text = extractTextFromResponse(json)
        val citations = extractGroundingCitations(json)
        text to citations
      }
    }

  private fun buildGenerateContentPayload(
    turns: List<ChatTurnInput>,
    systemPrompt: String,
    enableGoogleSearch: Boolean,
  ): JSONObject {
    val contentsArray = JSONArray()
    turns.forEach { turn ->
      val parts = JSONArray()
      if (turn.text.isNotBlank()) {
        parts.put(JSONObject().put("text", turn.text))
      }
      turn.jpegImages.forEach { bytes ->
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        parts.put(
          JSONObject().put(
            "inline_data",
            JSONObject()
              .put("mime_type", "image/jpeg")
              .put("data", b64),
          ),
        )
      }
      if (parts.length() > 0) {
        contentsArray.put(
          JSONObject()
            .put("role", if (turn.role == "model") "model" else "user")
            .put("parts", parts),
        )
      }
    }

    return JSONObject().apply {
      put("contents", contentsArray)
      if (systemPrompt.isNotBlank()) {
        put(
          "system_instruction",
          JSONObject().put(
            "parts",
            JSONArray().put(JSONObject().put("text", systemPrompt)),
          ),
        )
      }
      if (enableGoogleSearch) {
        put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
      }
      put(
        "generationConfig",
        JSONObject()
          .put("temperature", 0.65)
          .put("maxOutputTokens", 2048),
      )
    }
  }

  private fun extractTextFromResponse(json: JSONObject): String {
    val candidates = json.optJSONArray("candidates") ?: return ""
    if (candidates.length() == 0) return ""
    val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return ""
    val parts = content.optJSONArray("parts") ?: return ""
    val sb = StringBuilder()
    for (i in 0 until parts.length()) {
      val text = parts.optJSONObject(i)?.optString("text").orEmpty()
      if (text.isNotEmpty()) sb.append(text)
    }
    return sb.toString()
  }

  private fun extractGroundingCitations(json: JSONObject): List<WebCitation> {
    val candidates = json.optJSONArray("candidates") ?: return emptyList()
    if (candidates.length() == 0) return emptyList()
    val grounding = candidates.optJSONObject(0)?.optJSONObject("groundingMetadata") ?: return emptyList()
    val chunks = grounding.optJSONArray("groundingChunks") ?: return emptyList()
    val results = mutableListOf<WebCitation>()
    for (i in 0 until chunks.length()) {
      val web = chunks.optJSONObject(i)?.optJSONObject("web") ?: continue
      val uri = web.optString("uri").trim()
      val rawTitle = web.optString("title").trim()
      if (uri.isEmpty()) continue
      val domain = extractDisplayDomain(uri, rawTitle)
      val title = rawTitle.ifEmpty { domain }
      results.add(
        WebCitation(
          title = title,
          url = uri,
          domain = domain,
          snippet = "",
          faviconUrl = faviconUrlForDomain(domain),
          sourceType = SourceOriginType.GOOGLE_SEARCH,
        ),
      )
    }
    return results
  }

  private fun buildHttpException(body: String, code: Int, retryAfterHeader: String?): IOException {
    val msg = parseGeminiErrorMessage(body, code)
    val lower = msg.lowercase()
    return when {
      lower.contains("quota") ||
        lower.contains("resource_exhausted") ||
        lower.contains("billing") -> QuotaExhaustedException(msg)
      code == 429 || code == 503 || code == 500 -> {
        val retryAfterMs = ApiQuotaManager.parseRetryAfterMillis(retryAfterHeader)
        RateLimitRetryException(retryAfterMs = retryAfterMs, httpCode = code, message = msg)
      }
      else -> IOException(msg)
    }
  }

  private fun parseGeminiErrorMessage(body: String, code: Int): String {
    val apiMsg =
      runCatching {
        JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
      }.getOrDefault("")
    return if (apiMsg.isNotBlank()) "Gemini HTTP $code: $apiMsg" else "Gemini API returned HTTP $code"
  }

  companion object {
    const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    fun defaultOkHttpClient(): OkHttpClient =
      OkHttpClient.Builder()
        .connectTimeout(18, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun extractDisplayDomain(url: String, fallbackTitle: String = ""): String {
      val host = runCatching { URI(url).host.orEmpty().removePrefix("www.") }.getOrDefault("")
      if (host.contains("vertexaisearch.cloud.google.com") && fallbackTitle.contains(".")) {
        return fallbackTitle.substringBefore(" ").removePrefix("www.")
      }
      return host.ifBlank { fallbackTitle.ifBlank { "web" } }
    }

    fun faviconUrlForDomain(domain: String): String? {
      val clean = domain.trim().removePrefix("www.")
      if (clean.isEmpty() || !clean.contains(".")) return null
      return "https://www.google.com/s2/favicons?domain=$clean&sz=64"
    }
  }
}
