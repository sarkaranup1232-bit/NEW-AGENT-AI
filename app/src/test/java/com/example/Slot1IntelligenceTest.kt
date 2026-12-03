package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.provider.Settings
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.MousomiDatabase
import com.example.data.model.AiModelOption
import com.example.data.model.AssistantToolId
import com.example.data.model.DetectedLanguage
import com.example.data.model.ModelVerificationState
import com.example.data.model.QuotaStatus
import com.example.data.model.TaskPlanStatus
import com.example.data.remote.ApiQuotaManager
import com.example.data.remote.GeminiModelCatalog
import com.example.data.remote.QuotaExhaustedException
import com.example.data.remote.RateLimitRetryException
import com.example.data.repository.AssistantRepository
import com.example.domain.agents.AgentOrchestrator
import com.example.domain.agents.AgentRegistry
import com.example.domain.brain.Slot1MainBrain
import com.example.domain.tools.GlobalStopController
import com.example.domain.tools.ToolGateway
import com.example.security.PermissionManager
import com.example.ui.state.LiveVoiceViewModel
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Slot1IntelligenceTest {

  private lateinit var app: Application
  private lateinit var server: MockWebServer
  private lateinit var db: MousomiDatabase

  @Before
  fun setUp() {
    app = ApplicationProvider.getApplicationContext()
    server = MockWebServer()
    server.start()
    db =
      Room.inMemoryDatabaseBuilder(app, MousomiDatabase::class.java)
        .allowMainThreadQueries()
        .build()
  }

  @After
  fun tearDown() {
    db.close()
    server.shutdown()
  }

  @Test
  fun geminiModelCatalog_verifiesAvailabilityWithoutSilentSwitching() = runBlocking {
    val modelsPayload =
      """
      {
        "models": [
          {
            "name": "models/gemini-2.5-flash",
            "displayName": "Gemini 2.5 Flash",
            "description": "Fast multimodal Gemini model",
            "inputTokenLimit": 1048576,
            "outputTokenLimit": 65536,
            "supportedGenerationMethods": ["generateContent", "streamGenerateContent"]
          },
          {
            "name": "models/text-embedding-004",
            "displayName": "Text Embedding",
            "description": "Embedding model",
            "inputTokenLimit": 2048,
            "outputTokenLimit": 1,
            "supportedGenerationMethods": ["embedContent"]
          }
        ]
      }
      """.trimIndent()
    server.enqueue(MockResponse().setResponseCode(200).setBody(modelsPayload))

    val catalog = GeminiModelCatalog(baseUrl = server.url("/").toString())
    val syncResult = catalog.fetchAndVerifyModels("AIzaValidKey")
    assertTrue(syncResult.success)
    assertEquals(1, syncResult.models.size)
    assertEquals("gemini-2.5-flash", syncResult.models.first().modelId)

    val ok = catalog.verifyModelAvailability("gemini-2.5-flash")
    assertEquals(ModelVerificationState.VERIFIED_AVAILABLE, ok.state)
    assertNotNull(ok.matchedModel)

    val unavailable = catalog.verifyModelAvailability("gemini-nonexistent-model")
    assertEquals(ModelVerificationState.UNAVAILABLE_NEEDS_CONFIRMATION, unavailable.state)
    assertTrue(unavailable.suggestedAlternatives.any { it.modelId == "gemini-2.5-flash" })
    assertTrue(unavailable.reason.contains("not found"))
  }

  @Test
  fun apiQuotaManager_cachesDeduplicatesRetriesAndEnforcesBudget() = runBlocking {
    val quota = ApiQuotaManager(slot1Dao = db.slot1Dao(), minRequestSpacingMs = 10L, maxRetries = 2)
    val calls = AtomicInteger(0)

    val concurrentResults =
      listOf(
        async {
          quota.executeCachedTextRequest(cacheKey = "same-key", estimatedInputTokens = 25) {
            delay(60L)
            calls.incrementAndGet()
            "Shared Reply"
          }
        },
        async {
          quota.executeCachedTextRequest(cacheKey = "same-key", estimatedInputTokens = 25) {
            calls.incrementAndGet()
            "Shared Reply"
          }
        },
      ).awaitAll()

    assertEquals(listOf("Shared Reply", "Shared Reply"), concurrentResults)
    assertEquals(1, calls.get())

    val cachedReply =
      quota.executeCachedTextRequest(cacheKey = "same-key", estimatedInputTokens = 25) {
        calls.incrementAndGet()
        "New Reply"
      }
    assertEquals("Shared Reply", cachedReply)
    assertEquals(1, calls.get())
    assertTrue(quota.snapshot.value.cacheHits >= 1)

    val retryCalls = AtomicInteger(0)
    var caughtExhausted = false
    try {
      quota.executeCachedTextRequest(cacheKey = "rate-limit-key", estimatedInputTokens = 20, bypassCache = true) {
        retryCalls.incrementAndGet()
        throw RateLimitRetryException(retryAfterMs = 50L, httpCode = 429, message = "HTTP 429 Too Many Requests")
      }
    } catch (_: QuotaExhaustedException) {
      caughtExhausted = true
    }
    assertTrue(caughtExhausted)
    assertEquals(3, retryCalls.get())
    assertEquals(QuotaStatus.EXHAUSTED, quota.snapshot.value.status)

    quota.resetDailyCounters()
    assertEquals(QuotaStatus.HEALTHY, quota.snapshot.value.status)
    assertEquals(0L, quota.snapshot.value.dailyTokensUsed)

    quota.setDailyTokenBudget(10_000L)
    quota.recordActualTokens(10_500L)
    delay(80L)
    var blockedByBudget = false
    try {
      quota.executeCachedTextRequest(cacheKey = "over-budget", estimatedInputTokens = 100, bypassCache = true) {
        "Should not run"
      }
    } catch (_: QuotaExhaustedException) {
      blockedByBudget = true
    }
    assertTrue(blockedByBudget)
  }

  @Test
  fun slot1MainBrain_detectsBengaliBanglishPlansPauseResumeAndCrashRecovery() = runBlocking {
    val brain = Slot1MainBrain(db.slot1Dao())

    assertEquals(DetectedLanguage.BENGALI, Slot1MainBrain.detectLanguage("আমাকে আজকের আবহাওয়া বলুন"))
    assertEquals(DetectedLanguage.MIXED_BENGALI_ENGLISH, Slot1MainBrain.detectLanguage("ami kotay eta korbo please help"))
    assertEquals(DetectedLanguage.ENGLISH, Slot1MainBrain.detectLanguage("Explain Kotlin coroutines cleanly"))

    val ambiguous = Slot1MainBrain.detectAmbiguity("koro", hasAttachments = false)
    assertTrue(ambiguous.isAmbiguous)
    assertNotNull(ambiguous.clarificationPrompt)

    val (planId, steps) = brain.createAndStoreTaskPlan("Research Kotlin architecture and then summarize build steps")
    assertTrue(steps.size >= 3)

    brain.pausePlan(planId)
    assertEquals(TaskPlanStatus.PAUSED.name, db.slot1Dao().getTaskPlan(planId)?.status)

    brain.resumePlan(planId)
    assertEquals(TaskPlanStatus.RUNNING.name, db.slot1Dao().getTaskPlan(planId)?.status)

    val recovered = brain.recoverInterruptedPlans()
    assertEquals(1, recovered)
    assertEquals(TaskPlanStatus.INTERRUPTED_RECOVERABLE.name, db.slot1Dao().getTaskPlan(planId)?.status)

    brain.cancelPlan(planId)
    assertEquals(TaskPlanStatus.CANCELLED.name, db.slot1Dao().getTaskPlan(planId)?.status)

    val memId = brain.addMemory("Always respond concisely in বাংলা", category = "Language")
    assertTrue(memId > 0)
    val enabledContext = brain.buildMemoryContext(memoryFeatureEnabled = true)
    assertTrue(enabledContext.contains("বাংলা"))

    brain.setMemoryEntryEnabled(memId, false)
    assertEquals("", brain.buildMemoryContext(memoryFeatureEnabled = true))

    brain.deleteMemory(memId)
    assertTrue(db.slot1Dao().observeMemories().first().isEmpty())

    brain.addMemory("Use Compose M3", category = "Coding")
    brain.clearAllMemories()
    assertTrue(db.slot1Dao().observeMemories().first().isEmpty())
  }

  @Test
  fun agentOrchestrator_indexes100RolesAndRoutesEfficiently() = runBlocking {
    val brain = Slot1MainBrain(db.slot1Dao())
    val orchestrator = AgentOrchestrator(registry = AgentRegistry(), brain = brain)

    assertEquals(100, orchestrator.registeredAgentCount())
    assertEquals(10, orchestrator.getDomainClusters().size)

    val summary =
      orchestrator.prepareOrchestration(
        prompt = "Research Kotlin Compose screen bugs",
        hasVisionInput = true,
        hasDocumentInput = false,
        automationEnabled = true,
      )
    assertTrue(summary.activeAgents.isNotEmpty())
    assertTrue(summary.verificationPassed)
    assertFalse(summary.conflictDetected)

    orchestrator.finalizePlan(summary.planId, success = true, summaryNote = "Verified answer ready")
    assertTrue(orchestrator.activeAgents.value.isEmpty())
  }

  @Test
  fun toolGateway_enforcesConfirmationsCropsRegionAndTriggersGlobalStop() {
    val permissionManager = PermissionManager(app)
    val gateway = ToolGateway(app, permissionManager)

    assertNotNull(permissionManager.createDefaultAssistantFallbackSettingsIntent())
    assertEquals(
      Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
      permissionManager.createBatteryOptimizationSettingsIntent().action,
    )

    val alarmRes = gateway.requestAlarm(hour = 7, minute = 30, label = "Morning standup")
    assertTrue(alarmRes.success)
    assertNotNull(gateway.pendingConfirmation.value)
    assertEquals(AssistantToolId.SET_ALARM, gateway.pendingConfirmation.value?.toolId)

    gateway.dismissPendingConfirmation()
    assertEquals(null, gateway.pendingConfirmation.value)

    val draftRes = gateway.requestDraftMessage(recipient = "", body = "Hello from Mousomi AI")
    assertTrue(draftRes.success)
    assertEquals(AssistantToolId.DRAFT_MESSAGE, gateway.pendingConfirmation.value?.toolId)
    gateway.dismissPendingConfirmation()

    val bmp =
      Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).apply {
        eraseColor(Color.BLUE)
      }
    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
    bmp.recycle()
    val cropped = ToolGateway.cropNormalizedRegion(out.toByteArray(), 0.2f, 0.2f, 0.8f, 0.8f)
    assertNotNull(cropped)
    assertTrue((cropped?.size ?: 0) > 0)

    val prevEpoch = GlobalStopController.stopEpoch.value
    val notice = GlobalStopController.triggerGlobalStopAll(app)
    assertTrue(GlobalStopController.stopEpoch.value >= prevEpoch)
    assertTrue(notice.contains("Global Stop All"))

    AssistantRepository.getInstance(app).configStore.selectModel(AiModelOption.GEMINI_LIVE_API)
    val liveVm = LiveVoiceViewModel(app)
    assertTrue(liveVm.uiState.value.activeModelLabel.isNotBlank())
  }
}
