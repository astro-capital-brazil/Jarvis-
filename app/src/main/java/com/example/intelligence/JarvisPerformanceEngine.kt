package com.example.intelligence

import android.util.Log
import com.example.model.JarvisMode
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "JarvisPerformance"

enum class ModelRouteTier {
    LOCAL_INSTANT,
    FAST_CLOUD,
    DEEP_REASONING
}

/**
 * Semantic Caching entry with timestamp and validity check.
 */
data class CacheEntry(
    val response: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val ttlMillis: Long = 300_000L // 5 minutes default TTL
) {
    fun isExpired(): Boolean = (System.currentTimeMillis() - timestampMillis) > ttlMillis
}

/**
 * Performance metrics tracker for TTFT, latency, and tool execution times.
 */
data class PerformanceMetricReport(
    val operationName: String,
    val timeToFirstTokenMs: Long,
    val totalDurationMs: Long,
    val success: Boolean,
    val source: String // "CACHE" | "LOCAL_OFFLINE" | "GEMINI_STREAM" | "SUPABASE"
)

data class ServiceCircuitState(
    val serviceId: String,
    val ewmaLatencyMs: Double = 0.0,
    val p95LatencyMs: Long = 0L,
    val consecutiveFailures: Int = 0,
    val consecutiveSlowCalls: Int = 0,
    val trippedUntilMillis: Long = 0L,
    val lastError: String? = null,
    val totalCalls: Int = 0,
    val failedCalls: Int = 0
) {
    fun isTripped(nowMillis: Long = System.currentTimeMillis()): Boolean =
        nowMillis < trippedUntilMillis

    fun isSlow(): Boolean = ewmaLatencyMs > 4000.0
}

/**
 * Capability 11 — Turbo Intelligence & Performance Optimisation Engine.
 * Combines Semantic Caching with telemetry, Request Coalescing/Deduplication,
 * Circuit Breaker + EWMA/p95 Slow-Service Failover, Parallel Task Execution,
 * Intelligent Model Routing, and Live Benchmarking.
 */
object JarvisPerformanceEngine {

    private val semanticCache = ConcurrentHashMap<String, CacheEntry>()
    private val metricsLog = mutableListOf<PerformanceMetricReport>()
    private val circuits = ConcurrentHashMap<String, ServiceCircuitState>()
    private val latencyWindow = ConcurrentHashMap<String, MutableList<Long>>()
    private val inFlightRequests = ConcurrentHashMap<String, Deferred<Any?>>()
    private val cacheHits = AtomicInteger(0)
    private val cacheMisses = AtomicInteger(0)

    private const val MAX_METRICS_HISTORY = 100
    private const val CIRCUIT_COOLDOWN_MS = 45_000L
    private const val SLOW_LATENCY_THRESHOLD_MS = 4500L

    /**
     * 4. Semantic Caching: retrieves cached response if valid and non-stale.
     */
    fun getCachedResponse(prompt: String): String? {
        val cleanKey = prompt.trim().lowercase(Locale.ROOT)
        val entry = semanticCache[cleanKey]
        if (entry == null) {
            cacheMisses.incrementAndGet()
            return null
        }
        if (entry.isExpired()) {
            semanticCache.remove(cleanKey)
            cacheMisses.incrementAndGet()
            return null
        }
        cacheHits.incrementAndGet()
        Log.d(TAG, "Semantic cache hit for: $cleanKey")
        return entry.response
    }

    /**
     * Caches reusable query result with TTL.
     */
    fun putCachedResponse(prompt: String, response: String, ttlMillis: Long = 300_000L) {
        val cleanKey = prompt.trim().lowercase(Locale.ROOT)
        if (cleanKey.isNotBlank() && response.isNotBlank() && response.length < 2500) {
            semanticCache[cleanKey] = CacheEntry(response = response, ttlMillis = ttlMillis)
        }
    }

    fun clearCache() {
        semanticCache.clear()
    }

    fun getCacheStatsSummary(): String {
        val hits = cacheHits.get()
        val misses = cacheMisses.get()
        val total = hits + misses
        val rate = if (total == 0) 0 else (hits * 100) / total
        return "Cache: ${semanticCache.size} entries • $hits hits / $misses misses ($rate% hit rate)"
    }

    /**
     * Invalidate caches whenever user data (tasks, notes, timetable, memories, PDFs) mutates.
     */
    fun invalidateUserDataCaches() {
        semanticCache.clear()
        Log.d(TAG, "Semantic cache invalidated due to user data update")
    }

    /**
     * Verifies if a query is safe for semantic caching.
     * Rejects time-sensitive queries, device control actions, and relative/deictic pronouns.
     */
    fun isCacheableQuery(prompt: String, mode: JarvisMode = JarvisMode.NORMAL): Boolean {
        if (mode == JarvisMode.TASK) return false
        val lower = prompt.lowercase(Locale.ROOT).trim()
        if (lower.length < 4 || lower.length > 300) return false

        val timeSensitive = listOf(
            "time", "date", "today", "now", "tomorrow", "yesterday", "weather", "battery",
            "news", "headline", "traffic", "notification", "email", "unread", "schedule",
            "timetable", "task", "todo", "current", "latest"
        )
        if (timeSensitive.any { lower.contains(it) }) return false

        val deviceActions = listOf(
            "turn on", "turn off", "open", "launch", "call", "play", "pause", "volume",
            "flashlight", "torch", "bluetooth", "wifi", "set alarm", "set timer", "screenshot",
            "lock", "navigate", "scroll", "tap", "type", "download", "install"
        )
        if (deviceActions.any { lower.contains(it) }) return false

        val deictic = listOf(
            " it", " that", " this", " they", " them", " again", " why did that", "do that"
        )
        if (deictic.any { lower.contains(it) }) return false

        return true
    }

    /**
     * Circuit breaker + EWMA & p95 latency tracking for AI brains & network endpoints.
     */
    @Synchronized
    fun recordServiceCall(
        serviceId: String,
        latencyMs: Long,
        success: Boolean,
        errorDetail: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): ServiceCircuitState {
        val key = serviceId.trim().uppercase(Locale.ROOT)
        val prev = circuits[key] ?: ServiceCircuitState(serviceId = key)
        val safeLatency = latencyMs.coerceAtLeast(0L)

        val window = latencyWindow.getOrPut(key) { mutableListOf() }
        window.add(safeLatency)
        if (window.size > 25) window.removeAt(0)
        val sorted = window.sorted()
        val p95Index = ((sorted.size * 0.95).toInt() - 1).coerceIn(0, (sorted.size - 1).coerceAtLeast(0))
        val p95 = sorted.getOrElse(p95Index) { safeLatency }

        val nextEwma = if (prev.totalCalls == 0) {
            safeLatency.toDouble()
        } else {
            (0.35 * safeLatency) + (0.65 * prev.ewmaLatencyMs)
        }

        val nextFailures = if (success) 0 else prev.consecutiveFailures + 1
        val nextSlow = if (safeLatency >= SLOW_LATENCY_THRESHOLD_MS) prev.consecutiveSlowCalls + 1 else 0
        val shouldTrip = nextFailures >= 2 || nextSlow >= 3
        val nextTrippedUntil = when {
            shouldTrip -> nowMillis + CIRCUIT_COOLDOWN_MS
            success && prev.isTripped(nowMillis) -> 0L
            else -> prev.trippedUntilMillis
        }

        val updated = prev.copy(
            ewmaLatencyMs = nextEwma,
            p95LatencyMs = p95,
            consecutiveFailures = nextFailures,
            consecutiveSlowCalls = nextSlow,
            trippedUntilMillis = nextTrippedUntil,
            lastError = if (success) null else (errorDetail ?: prev.lastError),
            totalCalls = prev.totalCalls + 1,
            failedCalls = prev.failedCalls + if (success) 0 else 1
        )
        circuits[key] = updated
        return updated
    }

    fun isServiceTripped(serviceId: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val state = circuits[serviceId.trim().uppercase(Locale.ROOT)] ?: return false
        return state.isTripped(nowMillis)
    }

    fun resetCircuit(serviceId: String) {
        val key = serviceId.trim().uppercase(Locale.ROOT)
        circuits[key]?.let {
            circuits[key] = it.copy(consecutiveFailures = 0, consecutiveSlowCalls = 0, trippedUntilMillis = 0L)
        }
    }

    fun resetAllCircuits() {
        circuits.clear()
        latencyWindow.clear()
    }

    fun getCircuitSnapshot(): List<ServiceCircuitState> =
        circuits.values.sortedBy { it.serviceId }

    fun getSlowOrTrippedServiceCount(nowMillis: Long = System.currentTimeMillis()): Int =
        circuits.values.count { it.isTripped(nowMillis) || it.isSlow() }

    /**
     * Request Coalescing: deduplicates concurrent identical network/AI work under the same key.
     */
    @Suppress("UNCHECKED_CAST")
    suspend fun <T> coalesceInFlight(
        requestKey: String,
        block: suspend () -> T
    ): T = coroutineScope {
        val existing = inFlightRequests[requestKey]
        if (existing != null) {
            return@coroutineScope existing.await() as T
        }
        val created = async { block() }
        val prev = inFlightRequests.putIfAbsent(requestKey, created)
        if (prev != null) {
            created.cancel()
            return@coroutineScope prev.await() as T
        }
        try {
            return@coroutineScope created.await()
        } finally {
            inFlightRequests.remove(requestKey, created)
        }
    }

    /**
     * Measures elapsed wall-clock latency for a suspending operation and logs a metric.
     */
    suspend fun <T> benchmarkOperation(
        operationName: String,
        source: String = "BENCHMARK",
        block: suspend () -> T
    ): Pair<T, Long> {
        val start = System.currentTimeMillis()
        var ok = true
        return try {
            val res = block()
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            res to elapsed
        } catch (t: Throwable) {
            ok = false
            throw t
        } finally {
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            recordMetric(
                PerformanceMetricReport(
                    operationName = operationName,
                    timeToFirstTokenMs = elapsed,
                    totalDurationMs = elapsed,
                    success = ok,
                    source = source
                )
            )
        }
    }

    /**
     * 10. Performance Monitoring: records operational latency metrics.
     */
    @Synchronized
    fun recordMetric(metric: PerformanceMetricReport) {
        metricsLog.add(0, metric)
        if (metricsLog.size > MAX_METRICS_HISTORY) {
            metricsLog.removeAt(metricsLog.size - 1)
        }
    }

    @Synchronized
    fun getRecentMetrics(limit: Int = 10): List<PerformanceMetricReport> =
        metricsLog.take(limit)

    @Synchronized
    fun clearMetrics() {
        metricsLog.clear()
    }

    @Synchronized
    fun getPerformanceSummary(): String {
        if (metricsLog.isEmpty()) return "No performance metrics recorded yet. ${getCacheStatsSummary()}"
        val avgDuration = metricsLog.map { it.totalDurationMs }.average()
        val avgTtft = metricsLog.map { it.timeToFirstTokenMs }.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average() ?: 0.0
        val successRate = (metricsLog.count { it.success }.toDouble() / metricsLog.size) * 100.0
        val latestOp = metricsLog.firstOrNull()?.operationName.orEmpty()
        return "Performance Summary: ${metricsLog.size} operations (latest: $latestOp) • Avg Latency: ${String.format(Locale.US, "%.1f", avgDuration)}ms • Avg TTFT: ${String.format(Locale.US, "%.1f", avgTtft)}ms • Success: ${String.format(Locale.US, "%.1f", successRate)}% • ${getCacheStatsSummary()}"
    }

    fun getTurboDiagnosticsReport(nowMillis: Long = System.currentTimeMillis()): String = buildString {
        append(getPerformanceSummary())
        val circuitList = getCircuitSnapshot()
        if (circuitList.isNotEmpty()) {
            append("\nCircuit Breakers (${circuitList.size} tracked):")
            circuitList.forEach { c ->
                val stateTag = when {
                    c.isTripped(nowMillis) -> "OPEN/COOLDOWN"
                    c.isSlow() -> "SLOW"
                    else -> "CLOSED"
                }
                append("\n• ${c.serviceId}: $stateTag (ewma=${c.ewmaLatencyMs.toInt()}ms, p95=${c.p95LatencyMs}ms, fails=${c.failedCalls}/${c.totalCalls})")
            }
        }
    }

    /**
     * 5. Parallel Processing: executes independent tasks concurrently.
     */
    suspend fun <A, B, R> executeParallel(
        taskA: suspend () -> A,
        taskB: suspend () -> B,
        combiner: (A, B) -> R
    ): R = coroutineScope {
        val deferredA: Deferred<A> = async { taskA() }
        val deferredB: Deferred<B> = async { taskB() }
        combiner(deferredA.await(), deferredB.await())
    }

    /**
     * Executes three independent tasks in parallel.
     */
    suspend fun <A, B, C, R> executeParallel3(
        taskA: suspend () -> A,
        taskB: suspend () -> B,
        taskC: suspend () -> C,
        combiner: (A, B, C) -> R
    ): R = coroutineScope {
        val defA = async { taskA() }
        val defB = async { taskB() }
        val defC = async { taskC() }
        combiner(defA.await(), defB.await(), defC.await())
    }

    /**
     * 6. Intelligent Model Routing: determines whether a request can be served instantly
     * via lightweight local brain vs. fast cloud tier vs. deep generative reasoning tier.
     */
    fun shouldRouteToLocalBrain(rawInput: String): Boolean {
        val lower = rawInput.lowercase(Locale.ROOT).trim()
        val isMath = (lower.contains("+") || lower.contains("-") || lower.contains("*") || lower.contains("/")) &&
            lower.any { it.isDigit() }
        val isSimpleGreeting = lower in setOf("hi", "hello", "hey", "sup", "how far", "gm", "good morning", "yo", "jarvis")
        val isDeviceInfo = lower.contains("battery") || lower.contains("ringer") || lower.contains("volume")
        return isMath || isSimpleGreeting || isDeviceInfo
    }

    /**
     * Classifies prompt to route to fastest capable engine tier.
     */
    fun classifyQueryComplexity(
        prompt: String,
        mode: JarvisMode = JarvisMode.NORMAL,
        hasMedia: Boolean = false
    ): ModelRouteTier {
        if (hasMedia) return ModelRouteTier.DEEP_REASONING
        if (shouldRouteToLocalBrain(prompt)) return ModelRouteTier.LOCAL_INSTANT

        val lower = prompt.lowercase(Locale.ROOT).trim()
        val isDeep = mode == JarvisMode.STUDY ||
            lower.contains("derive") || lower.contains("proof") || lower.contains("calculate") ||
            lower.contains("circuit") || lower.contains("thermodynamics") || lower.contains("code") ||
            lower.contains("program") || lower.contains("algorithm") || lower.contains("analysis") ||
            prompt.length > 180

        return if (isDeep) ModelRouteTier.DEEP_REASONING else ModelRouteTier.FAST_CLOUD
    }
}
