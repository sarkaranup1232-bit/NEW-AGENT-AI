package com.example.data.remote

import com.example.data.model.SearchResearchBundle
import com.example.data.model.SourceOriginType
import com.example.data.model.WebCitation
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

enum class SearchCategory(val label: String) {
  AI_MODE("AI Mode"),
  WEB("Web"),
  IMAGES("Images"),
  VIDEOS("Videos"),
  APPS("Apps"),
}

/**
 * Fetches real, non-fabricated web, Wikipedia, YouTube, Play Store, and Gemini-grounded
 * citations. Zero mock or fabricated entries are ever returned.
 */
class WebSearchRepository(
  private val geminiClient: GeminiApiClient,
  private val groqClient: GroqApiClient,
  private val okHttpClient: OkHttpClient = defaultSearchHttpClient(),
) {

  suspend fun search(
    query: String,
    category: SearchCategory,
    geminiApiKey: String,
    groqApiKey: String,
    geminiModelId: String = "gemini-2.5-flash",
  ): SearchResearchBundle =
    withContext(Dispatchers.IO) {
      val trimmedQuery = query.trim()
      if (trimmedQuery.isEmpty()) {
        return@withContext SearchResearchBundle(
          query = "",
          aiSummary = "",
          citations = emptyList(),
          usedGoogleGrounding = false,
          errorMessage = "Enter a search query.",
        )
      }

      coroutineScope {
        val wikiDeferred = async { fetchWikipediaCitations(trimmedQuery) }
        val ddgDeferred = async { fetchDuckDuckGoCitations(trimmedQuery) }
        val ytDeferred =
          async {
            if (category == SearchCategory.VIDEOS || isVideoIntent(trimmedQuery)) {
              fetchYouTubePublicResults(trimmedQuery)
            } else {
              emptyList()
            }
          }
        val playDeferred =
          async {
            if (category == SearchCategory.APPS || isAppIntent(trimmedQuery)) {
              fetchPlayStorePublicResults(trimmedQuery)
            } else {
              emptyList()
            }
          }
        val geminiDeferred =
          async {
            if (geminiApiKey.isNotBlank() && geminiModelId.isNotBlank()) {
              runCatching {
                geminiClient.generateContentOnce(
                  apiKey = geminiApiKey,
                  modelId = geminiModelId,
                  turns =
                    listOf(
                      ChatTurnInput(
                        role = "user",
                        text =
                          "Answer concisely and factually with structured highlights for this query: $trimmedQuery",
                      ),
                    ),
                  systemPrompt =
                    "You are MOUSOMI AI Search Mode. Summarize verified facts concisely, clearly distinguishing confirmed facts from uncertainty. Never invent URLs or sources.",
                  enableGoogleSearch = true,
                )
              }
            } else {
              null
            }
          }

        val wikiCitations = wikiDeferred.await()
        val ddgCitations = ddgDeferred.await()
        val ytCitations = ytDeferred.await()
        val playCitations = playDeferred.await()
        val geminiResult = geminiDeferred.await()

        val geminiSummary = geminiResult?.getOrNull()?.first.orEmpty().trim()
        val geminiCitations = geminiResult?.getOrNull()?.second.orEmpty()
        val geminiError = geminiResult?.exceptionOrNull()?.message

        val merged = linkedMapOf<String, WebCitation>()
        fun addAll(items: List<WebCitation>) {
          items.forEach { c ->
            val key = c.url.lowercase()
            if (!merged.containsKey(key)) {
              merged[key] = c
            } else {
              val prev = merged[key]!!
              merged[key] =
                prev.copy(
                  snippet = prev.snippet.ifBlank { c.snippet },
                  thumbnailUrl = prev.thumbnailUrl ?: c.thumbnailUrl,
                )
            }
          }
        }

        when (category) {
          SearchCategory.VIDEOS -> {
            addAll(ytCitations)
            addAll(geminiCitations)
            addAll(wikiCitations)
          }
          SearchCategory.APPS -> {
            addAll(playCitations)
            addAll(geminiCitations)
            addAll(ddgCitations)
          }
          SearchCategory.IMAGES -> {
            addAll(wikiCitations.filter { !it.thumbnailUrl.isNullOrBlank() })
            addAll(ytCitations)
            addAll(geminiCitations)
            addAll(ddgCitations)
          }
          else -> {
            addAll(geminiCitations)
            addAll(wikiCitations)
            addAll(ddgCitations)
            addAll(ytCitations)
            addAll(playCitations)
          }
        }

        val finalCitations = merged.values.toList()

        // Fallback AI synthesis with Groq using ONLY retrieved real snippets if Gemini unavailable
        var finalSummary = geminiSummary
        var providerUsed: String? = if (geminiSummary.isNotBlank()) "Gemini + Google Search" else null

        if (finalSummary.isBlank() && groqApiKey.isNotBlank() && finalCitations.isNotEmpty()) {
          val contextText =
            finalCitations.take(6).joinToString("\n") { c ->
              "- ${c.title} (${c.domain}): ${c.snippet.ifBlank { c.url }}"
            }
          val groqSummary =
            runCatching {
              groqClient.generateOnce(
                apiKey = groqApiKey,
                modelId = "llama-3.3-70b-versatile",
                turns =
                  listOf(
                    ChatTurnInput(
                      role = "user",
                      text = "Query: $trimmedQuery\n\nRetrieved sources:\n$contextText\n\nSummarize clearly using ONLY these retrieved sources.",
                    ),
                  ),
                systemPrompt = "Synthesize a concise factual summary strictly from the provided sources.",
              )
            }.getOrNull().orEmpty().trim()
          if (groqSummary.isNotBlank()) {
            finalSummary = groqSummary
            providerUsed = "Groq Llama 3.3 + Web Sources"
          }
        }

        val errorMsg =
          when {
            finalSummary.isNotBlank() || finalCitations.isNotEmpty() -> null
            geminiError != null -> geminiError
            else -> "No live search results could be retrieved. Check network connection or API key settings."
          }

        SearchResearchBundle(
          query = trimmedQuery,
          aiSummary = finalSummary,
          citations = finalCitations,
          usedGoogleGrounding = geminiCitations.isNotEmpty(),
          providerUsed = providerUsed,
          errorMessage = errorMsg,
        )
      }
    }

  private fun fetchWikipediaCitations(query: String): List<WebCitation> {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val url =
      "https://en.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=$encoded" +
        "&gsrlimit=5&prop=info|extracts|pageimages&inprop=url&exintro=1&explaintext=1" +
        "&exchars=220&pithumbsize=320&format=json"
    return runCatching {
      val req =
        Request.Builder()
          .url(url)
          .addHeader("User-Agent", "MousomiAI-Android/1.0")
          .get()
          .build()
      okHttpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return emptyList()
        val body = resp.body?.string().orEmpty()
        parseWikipediaResponse(body)
      }
    }.getOrDefault(emptyList())
  }

  private fun fetchDuckDuckGoCitations(query: String): List<WebCitation> {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val url = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
    return runCatching {
      val req =
        Request.Builder()
          .url(url)
          .addHeader("User-Agent", "MousomiAI-Android/1.0")
          .get()
          .build()
      okHttpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return emptyList()
        val body = resp.body?.string().orEmpty()
        parseDuckDuckGoResponse(body)
      }
    }.getOrDefault(emptyList())
  }

  private fun fetchYouTubePublicResults(query: String): List<WebCitation> {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val url = "https://www.youtube.com/results?search_query=$encoded"
    return runCatching {
      val req =
        Request.Builder()
          .url(url)
          .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
          .addHeader("Accept-Language", "en-US,en;q=0.9")
          .get()
          .build()
      okHttpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return emptyList()
        val html = resp.body?.string().orEmpty()
        parseYouTubeSearchHtml(html)
      }
    }.getOrDefault(emptyList())
  }

  private fun fetchPlayStorePublicResults(query: String): List<WebCitation> {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val url = "https://play.google.com/store/search?q=$encoded&c=apps"
    return runCatching {
      val req =
        Request.Builder()
          .url(url)
          .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
          .addHeader("Accept-Language", "en-US,en;q=0.9")
          .get()
          .build()
      okHttpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return emptyList()
        val html = resp.body?.string().orEmpty()
        parsePlayStoreHtml(html)
      }
    }.getOrDefault(emptyList())
  }

  companion object {
    fun defaultSearchHttpClient(): OkHttpClient =
      OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    fun parseWikipediaResponse(jsonBody: String): List<WebCitation> {
      if (jsonBody.isBlank()) return emptyList()
      val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return emptyList()
      val pages = root.optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
      val list = mutableListOf<Pair<Int, WebCitation>>()
      val keys = pages.keys()
      while (keys.hasNext()) {
        val key = keys.next()
        val page = pages.optJSONObject(key) ?: continue
        val title = page.optString("title").trim()
        val fullUrl = page.optString("fullurl").trim()
        if (title.isEmpty() || fullUrl.isEmpty()) continue
        val extract = page.optString("extract").trim()
        val thumb = page.optJSONObject("thumbnail")?.optString("source")?.ifBlank { null }
        val idx = page.optInt("index", 99)
        list.add(
          idx to
            WebCitation(
              title = title,
              url = fullUrl,
              domain = "en.wikipedia.org",
              snippet = extract,
              thumbnailUrl = thumb,
              faviconUrl = GeminiApiClient.faviconUrlForDomain("en.wikipedia.org"),
              sourceType = SourceOriginType.WIKIPEDIA,
            ),
        )
      }
      return list.sortedBy { it.first }.map { it.second }
    }

    fun parseDuckDuckGoResponse(jsonBody: String): List<WebCitation> {
      if (jsonBody.isBlank()) return emptyList()
      val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return emptyList()
      val results = mutableListOf<WebCitation>()

      val abstractUrl = root.optString("AbstractURL").trim()
      val abstractText = root.optString("AbstractText").trim()
      val heading = root.optString("Heading").trim()
      if (abstractUrl.isNotEmpty() && abstractText.isNotEmpty()) {
        val domain = GeminiApiClient.extractDisplayDomain(abstractUrl)
        results.add(
          WebCitation(
            title = heading.ifEmpty { domain },
            url = abstractUrl,
            domain = domain,
            snippet = abstractText,
            faviconUrl = GeminiApiClient.faviconUrlForDomain(domain),
            sourceType = SourceOriginType.WEB,
          ),
        )
      }

      val related = root.optJSONArray("RelatedTopics") ?: return results
      for (i in 0 until minOf(related.length(), 6)) {
        val obj = related.optJSONObject(i) ?: continue
        val firstUrl = obj.optString("FirstURL").trim()
        val text = obj.optString("Text").trim()
        if (firstUrl.isNotEmpty() && text.isNotEmpty()) {
          val domain = GeminiApiClient.extractDisplayDomain(firstUrl)
          val title = text.substringBefore(" - ").take(80).ifBlank { domain }
          results.add(
            WebCitation(
              title = title,
              url = firstUrl,
              domain = domain,
              snippet = text,
              faviconUrl = GeminiApiClient.faviconUrlForDomain(domain),
              sourceType = SourceOriginType.WEB,
            ),
          )
        }
      }
      return results
    }

    fun parseYouTubeSearchHtml(html: String): List<WebCitation> {
      if (html.isBlank()) return emptyList()
      // Extract genuine videoId + title pairs from YouTube response JSON
      val pattern =
        Regex("\"videoRenderer\":\\{\"videoId\":\"([A-Za-z0-9_-]{11})\".*?\"title\":\\{\"runs\":\\[\\{\"text\":\"(.*?)\"")
      val results = mutableListOf<WebCitation>()
      val seen = hashSetOf<String>()
      for (match in pattern.findAll(html)) {
        val videoId = match.groupValues[1]
        if (!seen.add(videoId)) continue
        val title = match.groupValues[2].replace("\\u0026", "&").replace("\\\"", "\"")
        results.add(
          WebCitation(
            title = title,
            url = "https://www.youtube.com/watch?v=$videoId",
            domain = "youtube.com",
            snippet = "YouTube Video",
            thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            faviconUrl = GeminiApiClient.faviconUrlForDomain("youtube.com"),
            sourceType = SourceOriginType.YOUTUBE,
            extraMeta = "YouTube",
          ),
        )
        if (results.size >= 5) break
      }
      return results
    }

    fun parsePlayStoreHtml(html: String): List<WebCitation> {
      if (html.isBlank()) return emptyList()
      val pkgRegex = Regex("/store/apps/details\\?id=([a-zA-Z0-9_\\.]+)")
      val seen = hashSetOf<String>()
      val results = mutableListOf<WebCitation>()
      for (match in pkgRegex.findAll(html)) {
        val pkg = match.groupValues[1]
        if (!seen.add(pkg) || pkg.startsWith("com.google.android.gms")) continue
        val cleanName =
          pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        results.add(
          WebCitation(
            title = "$cleanName ($pkg)",
            url = "https://play.google.com/store/apps/details?id=$pkg",
            domain = "play.google.com",
            snippet = "Android App on Google Play",
            faviconUrl = GeminiApiClient.faviconUrlForDomain("play.google.com"),
            sourceType = SourceOriginType.PLAY_STORE,
            extraMeta = pkg,
          ),
        )
        if (results.size >= 5) break
      }
      return results
    }

    private fun isVideoIntent(query: String): Boolean {
      val q = query.lowercase()
      return q.contains("youtube") || q.contains("video") || q.contains("watch") || q.contains("trailer")
    }

    private fun isAppIntent(query: String): Boolean {
      val q = query.lowercase()
      return q.contains("play store") || q.contains("android app") || q.contains("download app")
    }
  }
}
