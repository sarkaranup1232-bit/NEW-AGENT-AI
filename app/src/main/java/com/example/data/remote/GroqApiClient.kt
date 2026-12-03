package com.example.data.remote

import android.util.Base64
import com.example.data.model.AiProvider
import com.example.data.model.ConnectionTestResult
import java.io.IOException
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

class GroqApiClient(
  private val baseUrl: String = DEFAULT_BASE_URL,
  private val okHttpClient: OkHttpClient = defaultOkHttpClient(),
) {

  suspend fun testConnection(apiKey: String): ConnectionTestResult =
    withContext(Dispatchers.IO) {
      val trimmed = apiKey.trim()
      if (trimmed.isEmpty()) {
        return@withContext ConnectionTestResult(
          provider = AiProvider.GROQ,
          success = false,
          statusText = "Groq API key is empty",
          latencyMs = 0L,
        )
      }

      val start = System.currentTimeMillis()
      val request =
        Request.Builder()
          .url("${baseUrl.trimEnd('/')}/openai/v1/models")
          .addHeader("Authorization", "Bearer $trimmed")
          .get()
          .build()

      runCatching {
        okHttpClient.newCall(request).execute().use { response ->
          val latency = System.currentTimeMillis() - start
          val body = response.body?.string().orEmpty()
          if (response.isSuccessful) {
            val modelsCount =
              runCatching { JSONObject(body).optJSONArray("data")?.length() ?: 0 }.getOrDefault(0)
            ConnectionTestResult(
              provider = AiProvider.GROQ,
              success = true,
              statusText = "Connected • $modelsCount Groq models active",
              latencyMs = latency,
              availableModelsCount = modelsCount,
            )
          } else {
            ConnectionTestResult(
              provider = AiProvider.GROQ,
              success = false,
              statusText = parseGroqErrorMessage(body, response.code),
              latencyMs = latency,
            )
          }
        }
      }.getOrElse { error ->
        val latency = System.currentTimeMillis() - start
        ConnectionTestResult(
          provider = AiProvider.GROQ,
          success = false,
          statusText = error.message ?: "Network error connecting to Groq",
          latencyMs = latency,
        )
      }
    }

  fun streamChat(
    apiKey: String,
    modelId: String,
    turns: List<ChatTurnInput>,
    systemPrompt: String,
  ): Flow<AiStreamEvent> =
    flow {
      val trimmed = apiKey.trim()
      if (trimmed.isEmpty()) {
        throw IllegalStateException("Groq API key is not configured. Add it in MOUSOMI AI Settings.")
      }

      val hasImages = turns.any { it.jpegImages.isNotEmpty() }
      val effectiveModel =
        if (hasImages && !modelId.contains("vision", ignoreCase = true) && !modelId.contains("llama-4", ignoreCase = true)) {
          VISION_FALLBACK_MODEL
        } else {
          modelId
        }

      val payload = buildChatPayload(effectiveModel, turns, systemPrompt, stream = true)
      val request =
        Request.Builder()
          .url("${baseUrl.trimEnd('/')}/openai/v1/chat/completions")
          .addHeader("Authorization", "Bearer $trimmed")
          .addHeader("Accept", "text/event-stream")
          .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
          .build()

      okHttpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          val errBody = response.body?.string().orEmpty()
          throw IOException(parseGroqErrorMessage(errBody, response.code))
        }
        val source = response.body?.source() ?: throw IOException("Empty response stream from Groq")
        while (currentCoroutineContext().isActive && !source.exhausted()) {
          val line = source.readUtf8Line() ?: break
          if (!line.startsWith("data:")) continue
          val payloadStr = line.removePrefix("data:").trim()
          if (payloadStr == "[DONE]") break
          if (payloadStr.isEmpty()) continue

          val json = runCatching { JSONObject(payloadStr) }.getOrNull() ?: continue
          val choices = json.optJSONArray("choices") ?: continue
          if (choices.length() == 0) continue
          val delta = choices.optJSONObject(0)?.optJSONObject("delta")?.optString("content").orEmpty()
          if (delta.isNotEmpty()) {
            emit(AiStreamEvent(textDelta = delta, isDone = false))
          }
        }
        emit(AiStreamEvent(textDelta = "", isDone = true))
      }
    }.flowOn(Dispatchers.IO)

  suspend fun generateOnce(
    apiKey: String,
    modelId: String,
    turns: List<ChatTurnInput>,
    systemPrompt: String,
  ): String =
    withContext(Dispatchers.IO) {
      val trimmed = apiKey.trim()
      if (trimmed.isEmpty()) {
        throw IllegalStateException("Groq API key is not configured.")
      }
      val hasImages = turns.any { it.jpegImages.isNotEmpty() }
      val effectiveModel =
        if (hasImages && !modelId.contains("llama-4", ignoreCase = true) && !modelId.contains("vision", ignoreCase = true)) {
          VISION_FALLBACK_MODEL
        } else {
          modelId
        }
      val payload = buildChatPayload(effectiveModel, turns, systemPrompt, stream = false)
      val request =
        Request.Builder()
          .url("${baseUrl.trimEnd('/')}/openai/v1/chat/completions")
          .addHeader("Authorization", "Bearer $trimmed")
          .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
          .build()

      okHttpClient.newCall(request).execute().use { response ->
        val body = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          throw IOException(parseGroqErrorMessage(body, response.code))
        }
        val json = JSONObject(body)
        val choices = json.optJSONArray("choices") ?: return@use ""
        if (choices.length() == 0) return@use ""
        choices.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty()
      }
    }

  private fun buildChatPayload(
    modelId: String,
    turns: List<ChatTurnInput>,
    systemPrompt: String,
    stream: Boolean,
  ): JSONObject {
    val messages = JSONArray()
    if (systemPrompt.isNotBlank()) {
      messages.put(
        JSONObject()
          .put("role", "system")
          .put("content", systemPrompt),
      )
    }

    turns.forEach { turn ->
      val role = if (turn.role == "model" || turn.role == "assistant") "assistant" else "user"
      if (turn.jpegImages.isEmpty()) {
        messages.put(
          JSONObject()
            .put("role", role)
            .put("content", turn.text),
        )
      } else {
        val contentArr = JSONArray()
        if (turn.text.isNotBlank()) {
          contentArr.put(
            JSONObject()
              .put("type", "text")
              .put("text", turn.text),
          )
        }
        turn.jpegImages.forEach { bytes ->
          val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
          contentArr.put(
            JSONObject()
              .put("type", "image_url")
              .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64")),
          )
        }
        messages.put(
          JSONObject()
            .put("role", role)
            .put("content", contentArr),
        )
      }
    }

    return JSONObject()
      .put("model", modelId)
      .put("messages", messages)
      .put("temperature", 0.6)
      .put("max_tokens", 2048)
      .put("stream", stream)
  }

  private fun parseGroqErrorMessage(body: String, code: Int): String {
    val apiMsg =
      runCatching {
        JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
      }.getOrDefault("")
    return if (apiMsg.isNotBlank()) "Groq HTTP $code: $apiMsg" else "Groq API returned HTTP $code"
  }

  companion object {
    const val DEFAULT_BASE_URL = "https://api.groq.com"
    const val VISION_FALLBACK_MODEL = "meta-llama/llama-4-scout-17b-16e-instruct"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    fun defaultOkHttpClient(): OkHttpClient =
      OkHttpClient.Builder()
        .connectTimeout(18, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
  }
}
