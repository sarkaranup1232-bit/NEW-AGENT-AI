package com.example.data.model

enum class AiProvider(val displayName: String) {
  GEMINI("Google Gemini"),
  GROQ("Groq Cloud"),
}

enum class AiModelOption(
  val displayName: String,
  val tag: String,
  val provider: AiProvider,
  val apiModelId: String,
  val supportsVision: Boolean,
  val supportsGoogleSearch: Boolean,
) {
  GEMINI_LIVE_API(
    displayName = "Gemini Live API",
    tag = "Voice + Search",
    provider = AiProvider.GEMINI,
    apiModelId = "gemini-2.5-flash",
    supportsVision = true,
    supportsGoogleSearch = true,
  ),
  GEMINI_PRO(
    displayName = "Gemini Pro",
    tag = "Reasoning",
    provider = AiProvider.GEMINI,
    apiModelId = "gemini-2.5-pro",
    supportsVision = true,
    supportsGoogleSearch = true,
  ),
  GEMINI_FLASH(
    displayName = "Gemini Flash",
    tag = "Fast Multimodal",
    provider = AiProvider.GEMINI,
    apiModelId = "gemini-2.5-flash",
    supportsVision = true,
    supportsGoogleSearch = true,
  ),
  GEMINI_DEEP_RESEARCH(
    displayName = "Deep Research",
    tag = "Grounded Web",
    provider = AiProvider.GEMINI,
    apiModelId = "gemini-2.5-flash",
    supportsVision = true,
    supportsGoogleSearch = true,
  ),
  GROQ_LLAMA_70B(
    displayName = "Groq Llama 3.3 70B",
    tag = "Ultra-Fast",
    provider = AiProvider.GROQ,
    apiModelId = "llama-3.3-70b-versatile",
    supportsVision = false,
    supportsGoogleSearch = false,
  ),
  GROQ_LLAMA_4_VISION(
    displayName = "Groq Llama 4 Scout",
    tag = "Vision",
    provider = AiProvider.GROQ,
    apiModelId = "meta-llama/llama-4-scout-17b-16e-instruct",
    supportsVision = true,
    supportsGoogleSearch = false,
  );

  companion object {
    fun fromNameOrDefault(name: String?): AiModelOption {
      return entries.firstOrNull { it.name == name } ?: GEMINI_LIVE_API
    }
  }
}

enum class SourceOriginType(val badgeLabel: String) {
  GOOGLE_SEARCH("Google Search"),
  WIKIPEDIA("Wikipedia"),
  YOUTUBE("YouTube"),
  PLAY_STORE("Google Play"),
  WEB("Web"),
}

data class WebCitation(
  val title: String,
  val url: String,
  val domain: String,
  val snippet: String = "",
  val thumbnailUrl: String? = null,
  val faviconUrl: String? = null,
  val sourceType: SourceOriginType = SourceOriginType.WEB,
  val extraMeta: String? = null,
)

data class AttachmentItem(
  val id: String,
  val displayName: String,
  val mimeType: String,
  val localFilePath: String,
  val isImage: Boolean,
  val sizeBytes: Long = 0L,
)

data class SearchResearchBundle(
  val query: String,
  val aiSummary: String,
  val citations: List<WebCitation>,
  val usedGoogleGrounding: Boolean,
  val providerUsed: String? = null,
  val errorMessage: String? = null,
)

data class ConnectionTestResult(
  val provider: AiProvider,
  val success: Boolean,
  val statusText: String,
  val latencyMs: Long,
  val availableModelsCount: Int = 0,
  val testedAtMillis: Long = System.currentTimeMillis(),
)

enum class LensMode(val label: String) {
  SEARCH("Search"),
  TEXT("Text"),
  TRANSLATE("Translate"),
  IDENTIFY("Identify"),
}
