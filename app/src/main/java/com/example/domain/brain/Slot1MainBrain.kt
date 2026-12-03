package com.example.domain.brain

import com.example.data.local.ActivityLogEntity
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.Slot1Dao
import com.example.data.local.TaskPlanEntity
import com.example.data.local.TaskStepEntity
import com.example.data.model.DetectedLanguage
import com.example.data.model.TaskPlanStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

data class PlannedSubtask(
  val title: String,
  val agentRole: String,
  val toolId: String,
  val dependsOnIndex: Int = -1,
)

data class AmbiguityAnalysis(
  val isAmbiguous: Boolean,
  val clarificationPrompt: String? = null,
)

/**
 * Slot 1 Main Intelligence Coordinator:
 * - Bilingual Bengali + English understanding & response guidance
 * - Complex request decomposition into crash-safe multi-step TaskPlans (Room persisted)
 * - Pause / Resume / Cancel & startup crash recovery
 * - Ambiguity detection and user-controlled Memory storage/deletion
 */
class Slot1MainBrain(
  private val slot1Dao: Slot1Dao,
) {
  fun observeTaskPlans(): Flow<List<TaskPlanEntity>> = slot1Dao.observeTaskPlans()

  fun observeTaskSteps(planId: Long): Flow<List<TaskStepEntity>> = slot1Dao.observeStepsForPlan(planId)

  fun observeMemories(): Flow<List<MemoryEntryEntity>> = slot1Dao.observeMemories()

  fun observeActivityLogs(): Flow<List<ActivityLogEntity>> = slot1Dao.observeActivityLogs()

  suspend fun recoverInterruptedPlans(): Int =
    withContext(Dispatchers.IO) {
      val running = slot1Dao.getInProgressTaskPlans()
      val now = System.currentTimeMillis()
      running.forEach { plan ->
        slot1Dao.updateTaskPlanStatus(
          planId = plan.id,
          status = TaskPlanStatus.INTERRUPTED_RECOVERABLE.name,
          progressPercent = plan.progressPercent,
          summary = "Interrupted when app closed — tap Resume to continue.",
          updatedAt = now,
        )
        slot1Dao.insertActivityLog(
          ActivityLogEntity(
            actor = "Slot 1 Brain",
            action = "Crash Recovery",
            detail = "Marked '${plan.goal.take(40)}' as Interrupted (Recoverable)",
            status = "RECOVERABLE",
            createdAt = now,
          ),
        )
      }
      running.size
    }

  suspend fun createAndStoreTaskPlan(userGoal: String): Pair<Long, List<TaskStepEntity>> =
    withContext(Dispatchers.IO) {
      val lang = detectLanguage(userGoal)
      val subtasks = decomposeGoal(userGoal)
      val now = System.currentTimeMillis()
      val planId =
        slot1Dao.insertTaskPlan(
          TaskPlanEntity(
            goal = userGoal.trim(),
            detectedLanguage = lang.code,
            status = TaskPlanStatus.RUNNING.name,
            progressPercent = 0,
            summary = "Planned ${subtasks.size} coordinated steps",
            createdAt = now,
            updatedAt = now,
          ),
        )
      val storedSteps =
        subtasks.mapIndexed { idx, sub ->
          val step =
            TaskStepEntity(
              planId = planId,
              stepIndex = idx,
              title = sub.title,
              agentRole = sub.agentRole,
              toolId = sub.toolId,
              status = TaskPlanStatus.PENDING.name,
              dependsOnIndex = sub.dependsOnIndex,
            )
          val id = slot1Dao.insertTaskStep(step)
          step.copy(id = id)
        }
      slot1Dao.insertActivityLog(
        ActivityLogEntity(
          actor = "Slot 1 Planner",
          action = "Task Planned",
          detail = "${subtasks.size} steps for '${userGoal.take(45)}'",
          status = "RUNNING",
          createdAt = now,
        ),
      )
      planId to storedSteps
    }

  suspend fun updatePlanProgress(
    planId: Long,
    status: TaskPlanStatus,
    progressPercent: Int,
    summary: String,
  ) = withContext(Dispatchers.IO) {
    slot1Dao.updateTaskPlanStatus(
      planId = planId,
      status = status.name,
      progressPercent = progressPercent.coerceIn(0, 100),
      summary = summary,
      updatedAt = System.currentTimeMillis(),
    )
  }

  suspend fun updateStepStatus(stepId: Long, status: TaskPlanStatus, outputSummary: String) =
    withContext(Dispatchers.IO) {
      slot1Dao.updateTaskStep(stepId, status.name, outputSummary)
    }

  suspend fun pausePlan(planId: Long) =
    withContext(Dispatchers.IO) {
      val plan = slot1Dao.getTaskPlan(planId) ?: return@withContext
      slot1Dao.updateTaskPlanStatus(
        planId = planId,
        status = TaskPlanStatus.PAUSED.name,
        progressPercent = plan.progressPercent,
        summary = "Paused by user",
        updatedAt = System.currentTimeMillis(),
      )
      logActivity("User Control", "Pause Task", "Paused '${plan.goal.take(40)}'", "PAUSED")
    }

  suspend fun resumePlan(planId: Long) =
    withContext(Dispatchers.IO) {
      val plan = slot1Dao.getTaskPlan(planId) ?: return@withContext
      slot1Dao.updateTaskPlanStatus(
        planId = planId,
        status = TaskPlanStatus.RUNNING.name,
        progressPercent = plan.progressPercent,
        summary = "Resumed by user",
        updatedAt = System.currentTimeMillis(),
      )
      logActivity("User Control", "Resume Task", "Resumed '${plan.goal.take(40)}'", "RUNNING")
    }

  suspend fun cancelPlan(planId: Long) =
    withContext(Dispatchers.IO) {
      val plan = slot1Dao.getTaskPlan(planId) ?: return@withContext
      slot1Dao.updateTaskPlanStatus(
        planId = planId,
        status = TaskPlanStatus.CANCELLED.name,
        progressPercent = plan.progressPercent,
        summary = "Cancelled by user",
        updatedAt = System.currentTimeMillis(),
      )
      logActivity("User Control", "Cancel Task", "Cancelled '${plan.goal.take(40)}'", "CANCELLED")
    }

  suspend fun addMemory(content: String, category: String = "Preference"): Long =
    withContext(Dispatchers.IO) {
      val clean = content.trim()
      if (clean.isEmpty()) return@withContext -1L
      val lang = detectLanguage(clean).code
      val id =
        slot1Dao.insertMemory(
          MemoryEntryEntity(
            category = category,
            content = clean,
            language = lang,
            isEnabled = true,
            createdAt = System.currentTimeMillis(),
          ),
        )
      logActivity("Memory", "Saved Entry", clean.take(48), "OK")
      id
    }

  suspend fun setMemoryEntryEnabled(id: Long, enabled: Boolean) =
    withContext(Dispatchers.IO) {
      slot1Dao.setMemoryEnabled(id, enabled)
    }

  suspend fun deleteMemory(id: Long) =
    withContext(Dispatchers.IO) {
      slot1Dao.deleteMemory(id)
      logActivity("Memory", "Deleted Entry", "Removed memory #$id", "OK")
    }

  suspend fun clearAllMemories() =
    withContext(Dispatchers.IO) {
      slot1Dao.clearAllMemories()
      logActivity("Memory", "Cleared All", "All stored user memories deleted", "OK")
    }

  suspend fun buildMemoryContext(memoryFeatureEnabled: Boolean): String {
    if (!memoryFeatureEnabled) return ""
    val items = slot1Dao.getActiveMemoriesOnce(limit = 12)
    if (items.isEmpty()) return ""
    return buildString {
      append("User-approved memory context (respect privacy, never invent extra facts):\n")
      items.forEach { m -> append("- [${m.category}] ${m.content}\n") }
    }.trim()
  }

  suspend fun buildSlot1SystemPrompt(
    userPrompt: String,
    modeInstruction: String,
    memoryFeatureEnabled: Boolean,
  ): String {
    val lang = detectLanguage(userPrompt)
    val memoryBlock = buildMemoryContext(memoryFeatureEnabled)
    val langDirective =
      when (lang) {
        DetectedLanguage.BENGALI ->
          "The user wrote in Bengali (বাংলা). Respond naturally in clear, polite Bengali (using natural terms for technical concepts where appropriate)."
        DetectedLanguage.MIXED_BENGALI_ENGLISH ->
          "The user blended Bengali and English (Banglish/mixed). Reply cleanly in natural Bengali + English matching their style."
        DetectedLanguage.ENGLISH ->
          "Respond in clear, concise, helpful English."
      }

    return buildString {
      append("You are MOUSOMI AI (Slot 1 Main Intelligence). ")
      append("Analyze carefully, synthesize verified facts accurately, distinguish confirmed results from uncertainty, and never fabricate links, sources, app permissions, or completed actions.\n")
      append("Language guidance: $langDirective\n")
      if (modeInstruction.isNotBlank()) {
        append("Active mode instruction: $modeInstruction\n")
      }
      if (memoryBlock.isNotBlank()) {
        append(memoryBlock).append("\n")
      }
    }.trim()
  }

  suspend fun logActivity(actor: String, action: String, detail: String, status: String) {
    runCatching {
      slot1Dao.insertActivityLog(
        ActivityLogEntity(
          actor = actor,
          action = action,
          detail = detail,
          status = status,
          createdAt = System.currentTimeMillis(),
        ),
      )
    }
  }

  companion object {
    private val BENGALI_CHAR_REGEX = Regex("[\\u0980-\\u09FF]")
    private val BANGLISH_WORDS =
      setOf(
        "ami", "tumi", "apni", "kemon", "kothay", "korbo", "koro", "dao", "amake",
        "bujhiye", "bolo", "ki", "keno", "bangla", "bhalo", "ache", "hobe", "ekhon",
      )

    fun detectLanguage(text: String): DetectedLanguage {
      if (text.isBlank()) return DetectedLanguage.ENGLISH
      val hasBengaliScript = BENGALI_CHAR_REGEX.containsMatchIn(text)
      val hasLatin = text.any { it in 'a'..'z' || it in 'A'..'Z' }
      if (hasBengaliScript && hasLatin) return DetectedLanguage.MIXED_BENGALI_ENGLISH
      if (hasBengaliScript) return DetectedLanguage.BENGALI

      val tokens = text.lowercase().split(Regex("\\s+|[^a-z]+")).filter { it.isNotBlank() }
      val banglishMatches = tokens.count { it in BANGLISH_WORDS }
      if (banglishMatches >= 2) return DetectedLanguage.MIXED_BENGALI_ENGLISH
      return DetectedLanguage.ENGLISH
    }

    fun detectAmbiguity(prompt: String, hasAttachments: Boolean): AmbiguityAnalysis {
      val trimmed = prompt.trim()
      if (trimmed.isEmpty() && !hasAttachments) {
        return AmbiguityAnalysis(
          isAmbiguous = true,
          clarificationPrompt = "Please share what you'd like help with, or attach an image/document.",
        )
      }
      val lower = trimmed.lowercase()
      val vagueTriggers =
        setOf("do it", "fix it", "check this", "help", "something", "koro", "eta dekho")
      if (!hasAttachments && trimmed.length < 12 && lower in vagueTriggers) {
        val lang = detectLanguage(trimmed)
        val promptMsg =
          if (lang == DetectedLanguage.ENGLISH) {
            "Could you clarify which app, topic, file, or screen content you want me to work on?"
          } else {
            "আপনি কোন বিষয়, অ্যাপ, ফাইল বা স্ক্রিন অংশ নিয়ে কাজ করতে চান একটু পরিষ্কার করে বলবেন কি?"
          }
        return AmbiguityAnalysis(isAmbiguous = true, clarificationPrompt = promptMsg)
      }
      return AmbiguityAnalysis(isAmbiguous = false)
    }

    fun isComplexTask(prompt: String): Boolean {
      val lower = prompt.lowercase()
      val markers = listOf(" and then ", " step by step", " plan ", " research and ", " build ", " compare ", " summarize and ")
      return prompt.length > 90 || markers.any { lower.contains(it) }
    }

    fun decomposeGoal(goal: String): List<PlannedSubtask> {
      val lower = goal.lowercase()
      val steps = mutableListOf<PlannedSubtask>()
      steps.add(
        PlannedSubtask(
          title = "Analyze intent, language & constraints",
          agentRole = "Reasoning Strategist",
          toolId = "",
          dependsOnIndex = -1,
        ),
      )
      if (lower.contains("research") || lower.contains("search") || lower.contains("news") || lower.contains("find") || lower.contains("খোঁজ")) {
        steps.add(
          PlannedSubtask(
            title = "Gather verified web & source citations",
            agentRole = "Research Analyst",
            toolId = "WEB_SEARCH",
            dependsOnIndex = 0,
          ),
        )
      }
      if (lower.contains("code") || lower.contains("kotlin") || lower.contains("bug") || lower.contains("gradle") || lower.contains("build")) {
        steps.add(
          PlannedSubtask(
            title = "Inspect architecture & coding constraints",
            agentRole = "Kotlin / Android Architect",
            toolId = "CODING_HELPER",
            dependsOnIndex = 0,
          ),
        )
      }
      steps.add(
        PlannedSubtask(
          title = "Synthesize & verify final response",
          agentRole = "Quality Verifier",
          toolId = "",
          dependsOnIndex = steps.lastIndex,
        ),
      )
      return steps
    }
  }
}
