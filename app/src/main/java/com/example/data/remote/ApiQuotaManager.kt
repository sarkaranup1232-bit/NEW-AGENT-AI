package com.example.data.remote

import com.example.data.local.QuotaUsageDailyEntity
import com.example.data.local.Slot1Dao
import com.example.data.model.QuotaSnapshot
import com.example.data.model.QuotaStatus
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

class QuotaExhaustedException(message: String) : IOException(message)

class RateLimitRetryException(
  val retryAfterMs: Long?,
  val httpCode: Int,
  message: String,
) : IOException(message)

private data class CachedTextResponse(
  val value: String,
  val tokensEstimated: Long,
  val expiresAtMillis: Long,
)

private data class UsageSample(
  val timestampMillis: Long,
  val tokens: Long,
)

/**
 * Centralized API Quota & Resource Manager for MOUSOMI AI Slot 1.
 * Prevents 429 overload via request queueing, throttling, RPM/TPM/RPD tracking,
 * TTL response caching, duplicate suppression, bounded exponential backoff, and cancellation.
 * Never auto-enables paid billing or logs sensitive API keys.
 */
class ApiQuotaManager(
  private val slot1Dao: Slot1Dao? = null,
  private val minRequestSpacingMs: Long = 350L,
  private val maxConcurrentRequests: Int = 2,
  private val maxRetries: Int = 2,
  private val cacheTtlMs: Long = 120_000L,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val queueSemaphore = Semaphore(maxConcurrentRequests)
  private val rateMutex = Mutex()

  private val minuteSamples = ArrayDeque<UsageSample>()
  private var lastDispatchTimestampMs: Long = 0L

  private val responseCache = ConcurrentHashMap<String, CachedTextResponse>()
  private val inFlightTextRequests = ConcurrentHashMap<String, CompletableDeferred<Result<String>>>()

  private val _snapshot = MutableStateFlow(QuotaSnapshot())
  val snapshot: StateFlow<QuotaSnapshot> = _snapshot.asStateFlow()

  private val dateFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
  @Volatile private var activeDateKey: String = currentDateKey()

  init {
    scope.launch {
      loadTodayUsageFromDb()
    }
  }

  fun setDailyTokenBudget(budgetTokens: Long) {
    val safeBudget = budgetTokens.coerceIn(10_000L, 50_000_000L)
    _snapshot.update { cur ->
      val exhausted = cur.dailyTokensUsed >= safeBudget
      cur.copy(
        dailyTokenBudget = safeBudget,
        status = if (exhausted) QuotaStatus.EXHAUSTED else QuotaStatus.HEALTHY,
        exhaustionReason =
          if (exhausted) "Daily token budget (${safeBudget} tokens) reached." else null,
      )
    }
  }

  fun resetDailyCounters() {
    val key = currentDateKey()
    activeDateKey = key
    responseCache.clear()
    _snapshot.update {
      it.copy(
        rpmUsed = 0,
        tpmUsed = 0L,
        rpdUsed = 0,
        dailyTokensUsed = 0L,
        cacheHits = 0,
        cacheMisses = 0,
        retryCount = 0,
        throttledRequests = 0,
        status = QuotaStatus.HEALTHY,
        exhaustionReason = null,
      )
    }
    scope.launch {
      runCatching {
        slot1Dao?.upsertDailyUsage(QuotaUsageDailyEntity(dateKey = key))
      }
    }
  }

  fun clearCache() {
    responseCache.clear()
  }

  /**
   * Executes a single text request through caching, duplicate suppression, queueing,
   * rate throttling, and bounded backoff retries.
   */
  suspend fun executeCachedTextRequest(
    cacheKey: String,
    estimatedInputTokens: Int,
    bypassCache: Boolean = false,
    block: suspend () -> String,
  ): String {
    rolloverDayIfNeeded()
    val now = System.currentTimeMillis()
    if (!bypassCache && cacheKey.isNotBlank()) {
      val cached = responseCache[cacheKey]
      if (cached != null && cached.expiresAtMillis > now) {
        _snapshot.update { it.copy(cacheHits = it.cacheHits + 1) }
        persistDailyUsageAsync()
        return cached.value
      }
    }

    // Coalesce identical in-flight requests so duplicate taps don't double-spend quota
    if (cacheKey.isNotBlank()) {
      val existing = inFlightTextRequests[cacheKey]
      if (existing != null) {
        return existing.await().getOrThrow()
      }
      val newDeferred = CompletableDeferred<Result<String>>()
      val raced = inFlightTextRequests.putIfAbsent(cacheKey, newDeferred)
      if (raced != null) {
        return raced.await().getOrThrow()
      }
      return try {
        val result = executeQueuedWithRetry(estimatedInputTokens, block)
        if (!bypassCache && result.isNotBlank()) {
          val estOut = estimateTokens(result).toLong()
          responseCache[cacheKey] =
            CachedTextResponse(
              value = result,
              tokensEstimated = estOut,
              expiresAtMillis = System.currentTimeMillis() + cacheTtlMs,
            )
        }
        newDeferred.complete(Result.success(result))
        result
      } catch (ce: CancellationException) {
        newDeferred.cancel(ce)
        throw ce
      } catch (t: Throwable) {
        newDeferred.complete(Result.failure(t))
        throw t
      } finally {
        inFlightTextRequests.remove(cacheKey, newDeferred)
      }
    }

    return executeQueuedWithRetry(estimatedInputTokens, block)
  }

  /**
   * Acquires a throttled execution slot for streaming or custom calls, enforcing daily budget
   * and recording actual/estimated token usage afterward.
   */
  suspend fun <T> withThrottledSlot(
    estimatedInputTokens: Int,
    block: suspend () -> T,
  ): T {
    rolloverDayIfNeeded()
    return executeQueuedWithRetry(estimatedInputTokens, block)
  }

  fun recordActualTokens(tokens: Long) {
    if (tokens <= 0L) return
    scope.launch {
      rateMutex.withLock {
        val now = System.currentTimeMillis()
        minuteSamples.addLast(UsageSample(now, tokens))
        pruneMinuteWindowLocked(now)
        val snap = _snapshot.value
        val newDailyTokens = snap.dailyTokensUsed + tokens
        val exhausted = newDailyTokens >= snap.dailyTokenBudget
        _snapshot.update {
          it.copy(
            tpmUsed = minuteSamples.sumOf { s -> s.tokens },
            dailyTokensUsed = newDailyTokens,
            status = if (exhausted) QuotaStatus.EXHAUSTED else it.status,
            exhaustionReason =
              if (exhausted) "Daily token budget (${snap.dailyTokenBudget}) reached." else it.exhaustionReason,
          )
        }
      }
      persistDailyUsageAsync()
    }
  }

  private suspend fun <T> executeQueuedWithRetry(
    estimatedInputTokens: Int,
    block: suspend () -> T,
  ): T {
    checkBudgetBeforeDispatch()
    _snapshot.update { it.copy(cacheMisses = it.cacheMisses + 1) }

    return queueSemaphore.withPermit {
      _snapshot.update { it.copy(activeInFlightCount = it.activeInFlightCount + 1) }
      try {
        var attempt = 0
        while (true) {
          enforceThrottleLocked(estimatedInputTokens)
          try {
            val result = block()
            val outTokens =
              if (result is String) estimateTokens(result).toLong() else 120L
            recordRequestCompletion(estimatedInputTokens.toLong() + outTokens, isError = false)
            return@withPermit result
          } catch (ce: CancellationException) {
            throw ce
          } catch (quotaErr: QuotaExhaustedException) {
            markQuotaExhausted(quotaErr.message ?: "API quota exhausted")
            recordRequestCompletion(estimatedInputTokens.toLong(), isError = true)
            throw quotaErr
          } catch (retryErr: RateLimitRetryException) {
            if (attempt >= maxRetries) {
              markQuotaExhausted(retryErr.message ?: "Rate limit exceeded (HTTP ${retryErr.httpCode})")
              recordRequestCompletion(estimatedInputTokens.toLong(), isError = true)
              throw QuotaExhaustedException(
                retryErr.message ?: "Rate limit exceeded after $maxRetries retries.",
              )
            }
            attempt++
            val backoffMs =
              retryErr.retryAfterMs?.coerceIn(500L, 12_000L)
                ?: (900L shl (attempt - 1)).coerceAtMost(8_000L)
            _snapshot.update {
              it.copy(
                retryCount = it.retryCount + 1,
                status = QuotaStatus.THROTTLED,
              )
            }
            delay(backoffMs)
          } catch (ioErr: IOException) {
            val classified = classifyHttpMessage(ioErr.message.orEmpty())
            if (classified == ClassifiedError.QUOTA_EXHAUSTED) {
              markQuotaExhausted(ioErr.message ?: "Gemini quota exhausted")
              recordRequestCompletion(estimatedInputTokens.toLong(), isError = true)
              throw QuotaExhaustedException(ioErr.message ?: "Gemini quota exhausted")
            }
            if (classified == ClassifiedError.TRANSIENT && attempt < maxRetries) {
              attempt++
              _snapshot.update {
                it.copy(
                  retryCount = it.retryCount + 1,
                  status = QuotaStatus.THROTTLED,
                )
              }
              delay((800L shl (attempt - 1)).coerceAtMost(6_000L))
            } else {
              recordRequestCompletion(estimatedInputTokens.toLong(), isError = true)
              throw ioErr
            }
          }
        }
        throw IllegalStateException("Unreachable retry loop exit")
      } finally {
        _snapshot.update {
          it.copy(activeInFlightCount = (it.activeInFlightCount - 1).coerceAtLeast(0))
        }
      }
    }
  }

  private fun checkBudgetBeforeDispatch() {
    val cur = _snapshot.value
    if (cur.dailyTokensUsed >= cur.dailyTokenBudget) {
      throw QuotaExhaustedException(
        "Daily token budget (${cur.dailyTokenBudget}) reached. Increase budget or reset usage in Settings.",
      )
    }
    if (cur.rpdUsed >= cur.rpdLimit) {
      throw QuotaExhaustedException(
        "Daily request cap (${cur.rpdLimit} RPD) reached for safety.",
      )
    }
  }

  private suspend fun enforceThrottleLocked(estimatedTokens: Int) {
    var waitNeededMs = 0L
    rateMutex.withLock {
      val now = System.currentTimeMillis()
      pruneMinuteWindowLocked(now)

      val sinceLast = now - lastDispatchTimestampMs
      if (sinceLast < minRequestSpacingMs) {
        waitNeededMs = maxOf(waitNeededMs, minRequestSpacingMs - sinceLast)
      }

      val cur = _snapshot.value
      val currentTpm = minuteSamples.sumOf { it.tokens }
      if (minuteSamples.size >= cur.rpmLimit || currentTpm + estimatedTokens > cur.tpmLimit) {
        val oldest = minuteSamples.peekFirst()?.timestampMillis ?: now
        val windowResetWait = ((oldest + 60_000L) - now).coerceIn(400L, 10_000L)
        waitNeededMs = maxOf(waitNeededMs, windowResetWait)
        _snapshot.update {
          it.copy(
            throttledRequests = it.throttledRequests + 1,
            status = QuotaStatus.THROTTLED,
          )
        }
      }
      lastDispatchTimestampMs = now + waitNeededMs
    }
    if (waitNeededMs > 0L) {
      delay(waitNeededMs)
    }
  }

  private suspend fun recordRequestCompletion(tokens: Long, isError: Boolean) {
    rateMutex.withLock {
      val now = System.currentTimeMillis()
      minuteSamples.addLast(UsageSample(now, tokens))
      pruneMinuteWindowLocked(now)
      val rpmNow = minuteSamples.size
      val tpmNow = minuteSamples.sumOf { it.tokens }
      _snapshot.update { cur ->
        val nextDaily = cur.dailyTokensUsed + tokens
        val exhausted = nextDaily >= cur.dailyTokenBudget || cur.status == QuotaStatus.EXHAUSTED
        cur.copy(
          rpmUsed = rpmNow,
          tpmUsed = tpmNow,
          rpdUsed = cur.rpdUsed + 1,
          dailyTokensUsed = nextDaily,
          status =
            when {
              exhausted -> QuotaStatus.EXHAUSTED
              isError -> cur.status
              else -> QuotaStatus.HEALTHY
            },
        )
      }
    }
    persistDailyUsageAsync(isError = isError)
  }

  private fun markQuotaExhausted(reason: String) {
    _snapshot.update {
      it.copy(
        status = QuotaStatus.EXHAUSTED,
        exhaustionReason = reason,
        lastRateLimitResetAtMillis = System.currentTimeMillis() + 60_000L,
      )
    }
  }

  private fun pruneMinuteWindowLocked(now: Long) {
    val cutoff = now - 60_000L
    while (minuteSamples.isNotEmpty() && (minuteSamples.peekFirst()?.timestampMillis ?: 0L) < cutoff) {
      minuteSamples.removeFirst()
    }
  }

  private fun rolloverDayIfNeeded() {
    val today = currentDateKey()
    if (today != activeDateKey) {
      activeDateKey = today
      _snapshot.update {
        it.copy(
          rpdUsed = 0,
          dailyTokensUsed = 0L,
          cacheHits = 0,
          cacheMisses = 0,
          status = QuotaStatus.HEALTHY,
          exhaustionReason = null,
        )
      }
    }
  }

  private suspend fun loadTodayUsageFromDb() {
    val today = currentDateKey()
    val saved = runCatching { slot1Dao?.getDailyUsage(today) }.getOrNull() ?: return
    _snapshot.update {
      it.copy(
        rpdUsed = saved.requestCount,
        dailyTokensUsed = saved.tokensUsed,
        cacheHits = saved.cacheHits,
      )
    }
  }

  private fun persistDailyUsageAsync(isError: Boolean = false) {
    val dao = slot1Dao ?: return
    val snap = _snapshot.value
    val key = activeDateKey
    scope.launch {
      runCatching {
        val existingErr = dao.getDailyUsage(key)?.errorCount ?: 0
        dao.upsertDailyUsage(
          QuotaUsageDailyEntity(
            dateKey = key,
            requestCount = snap.rpdUsed,
            tokensUsed = snap.dailyTokensUsed,
            cacheHits = snap.cacheHits,
            errorCount = if (isError) existingErr + 1 else existingErr,
            updatedAt = System.currentTimeMillis(),
          ),
        )
      }
    }
  }

  private fun currentDateKey(): String = dateFormatter.format(Date())

  private enum class ClassifiedError { QUOTA_EXHAUSTED, TRANSIENT, TERMINAL }

  private fun classifyHttpMessage(msg: String): ClassifiedError {
    val lower = msg.lowercase()
    return when {
      lower.contains("quota") ||
        lower.contains("resource_exhausted") ||
        lower.contains("billing") ||
        lower.contains("exceeded your current quota") -> ClassifiedError.QUOTA_EXHAUSTED
      lower.contains("429") ||
        lower.contains("503") ||
        lower.contains("500") ||
        lower.contains("timeout") -> ClassifiedError.TRANSIENT
      else -> ClassifiedError.TERMINAL
    }
  }

  companion object {
    fun estimateTokens(text: String): Int {
      if (text.isBlank()) return 0
      return ((text.length / 4) + 1).coerceAtLeast(1)
    }

    fun parseRetryAfterMillis(retryAfterHeader: String?): Long? {
      val trimmed = retryAfterHeader?.trim() ?: return null
      val secs = trimmed.toLongOrNull() ?: return null
      return secs * 1000L
    }
  }
}
