package com.example.data.model

import kotlinx.coroutines.flow.Flow

/**
 * Clean abstraction for AI intelligence slots:
 * - Slot 1: Gemini Main Brain (implemented in this phase)
 * - Slot 2: Groq Ultra-Fast Slot (clean interface ready, not expanded here)
 * - Slot 3: Local AI On-Device Slot (clean interface ready, not expanded here)
 */
enum class AiSlotType(val label: String) {
  SLOT_1_GEMINI("Slot 1 • Gemini Main Brain"),
  SLOT_2_GROQ("Slot 2 • Groq Ready"),
  SLOT_3_LOCAL("Slot 3 • Local AI Ready"),
}

interface AiSlotProvider {
  val slotType: AiSlotType
  val isReady: Boolean
}

data class VerifiedGeminiModel(
  val modelId: String,
  val resourceName: String,
  val displayName: String,
  val description: String,
  val supportedMethods: List<String>,
  val inputTokenLimit: Int,
  val outputTokenLimit: Int,
  val supportsVision: Boolean,
  val supportsStreaming: Boolean,
  val supportsGenerateContent: Boolean,
  val isAvailableInProject: Boolean = true,
  val lastVerifiedAtMillis: Long = System.currentTimeMillis(),
)

enum class ModelVerificationState {
  UNVERIFIED,
  CHECKING,
  VERIFIED_AVAILABLE,
  UNAVAILABLE_NEEDS_CONFIRMATION,
  ERROR,
}

data class ModelAvailabilityCheck(
  val requestedModelId: String,
  val state: ModelVerificationState,
  val matchedModel: VerifiedGeminiModel? = null,
  val suggestedAlternatives: List<VerifiedGeminiModel> = emptyList(),
  val reason: String = "",
)

enum class QuotaStatus {
  HEALTHY,
  THROTTLED,
  EXHAUSTED,
}

data class QuotaSnapshot(
  val rpmUsed: Int = 0,
  val rpmLimit: Int = 15,
  val tpmUsed: Long = 0L,
  val tpmLimit: Long = 250_000L,
  val rpdUsed: Int = 0,
  val rpdLimit: Int = 1_500,
  val dailyTokensUsed: Long = 0L,
  val dailyTokenBudget: Long = 1_000_000L,
  val cacheHits: Int = 0,
  val cacheMisses: Int = 0,
  val retryCount: Int = 0,
  val throttledRequests: Int = 0,
  val activeInFlightCount: Int = 0,
  val status: QuotaStatus = QuotaStatus.HEALTHY,
  val exhaustionReason: String? = null,
  val lastRateLimitResetAtMillis: Long = 0L,
)

enum class DetectedLanguage(val code: String, val label: String) {
  ENGLISH("en", "English"),
  BENGALI("bn", "বাংলা (Bengali)"),
  MIXED_BENGALI_ENGLISH("bn-en", "Bengali + English"),
}

enum class TaskPlanStatus(val label: String) {
  PENDING("Pending"),
  RUNNING("Running"),
  PAUSED("Paused"),
  COMPLETED("Completed"),
  CANCELLED("Cancelled"),
  FAILED("Failed"),
  INTERRUPTED_RECOVERABLE("Interrupted (Recoverable)"),
}

enum class AssistantToolId(val displayName: String) {
  WEB_SEARCH("Web Research"),
  WEBSITE_INSPECT("Webpage / Doc Inspection"),
  IMAGE_ANALYZE("Image Understanding"),
  SCREEN_ANALYZE("Screen Context Analysis"),
  SCREEN_REGION_CAPTURE("Screen Region Selection"),
  CAMERA_CAPTURE("Camera Capture"),
  FILE_READ("Document & File Reader"),
  OPEN_APP("Open App"),
  SET_ALARM("Set Alarm / Timer"),
  SCHEDULE_REMINDER("Schedule Reminder"),
  CALENDAR_DRAFT("Create Calendar Event"),
  DRAFT_MESSAGE("Draft Message / Email"),
  CODING_HELPER("Coding & Diagnostics"),
  OPEN_SETTINGS("System Settings Navigation"),
}

data class PendingConfirmationRequest(
  val requestId: String,
  val toolId: AssistantToolId,
  val title: String,
  val detail: String,
  val requiresExternalApp: Boolean,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

data class ToolExecutionResult(
  val toolId: AssistantToolId,
  val success: Boolean,
  val summary: String,
  val details: String = "",
  val requiresConfirmation: PendingConfirmationRequest? = null,
  val citations: List<WebCitation> = emptyList(),
  val errorMessage: String? = null,
)
