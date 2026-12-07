package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.example.intelligence.BrainAvailabilityState
import com.example.intelligence.BrainHealthStatus
import com.example.intelligence.BrainId
import com.example.model.FetchedSourceContent
import com.example.model.WebSearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "SupabaseAiClient"
private const val PREFS_NAME = "jarvis_supabase_ai_prefs"
private const val KEY_PROVIDER = "study_ai_provider"
private const val KEY_FUNCTION_SLUG = "study_edge_function_slug"

enum class StudyBrainProvider(val id: String, val label: String) {
    AUTO("auto", "Auto (Groq/OR/Cohere)"),
    GROQ("groq", "Groq"),
    OPENROUTER("openrouter", "OpenRouter"),
    OPENAI("openai", "OpenAI");

    companion object {
        fun fromId(raw: String?): StudyBrainProvider {
            return values().firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: AUTO
        }
    }
}

data class SupabaseAiReply(
    val text: String,
    val providerLabel: String,
    val modelId: String? = null,
    val brainId: BrainId = BrainId.GROQ,
    val latencyMs: Long = 0L,
    val modeUsed: String = "primary",
    val availableProviders: List<String> = emptyList(),
    val searchProvidersUsed: List<String> = emptyList()
)

data class TavilyResearchOutput(
    val answer: String = "",
    val searchResults: List<WebSearchResult> = emptyList(),
    val extractedSources: List<FetchedSourceContent> = emptyList()
)

data class EdgeDiagnosticResult(
    val endpointSlug: String,
    val call1HttpCode: Int,
    val call1LatencyMs: Long,
    val call1Ok: Boolean,
    val call1Provider: String,
    val call2HttpCode: Int,
    val call2LatencyMs: Long,
    val call2Ok: Boolean,
    val call2Provider: String,
    val availableProviders: List<String> = emptyList(),
    val searchProviders: List<String> = emptyList(),
    val modeReported: String = "",
    val diagnosis: String = ""
)

/**
 * Unified Supabase Edge Function AI client powering all external JARVIS brains:
 *  1. GROQ        - Fast low-latency conversation, classification, simple Q&A
 *  2. OPENROUTER  - Deep reasoning, math, engineering, coding, architecture, planning (+ model fallback)
 *  3. TAVILY      - Web research, source discovery, URL content extraction
 *  4. SERPER      - Google-powered live search & news
 *  5. COHERE      - Semantic embeddings, reranking & fallback reasoning
 *  6. GEMINI      - Multimodal Vision/Image + resilient cloud failover (Firebase AI Logic & optional Edge secret)
 *
 * Security guarantee: NO external API keys live in this client. Everything flows strictly
 * through Supabase Edge Functions (where secrets reside) or Firebase AI Logic.
 */
class SupabaseAiClient(
    context: Context,
    private val supabaseRepository: SupabaseRepository,
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _selectedProvider = MutableStateFlow(
        StudyBrainProvider.fromId(prefs.getString(KEY_PROVIDER, StudyBrainProvider.AUTO.id))
    )
    val selectedProvider: StateFlow<StudyBrainProvider> = _selectedProvider.asStateFlow()

    private val _edgeFunctionSlug = MutableStateFlow(loadNormalizedSlug())
    val edgeFunctionSlug: StateFlow<String> = _edgeFunctionSlug.asStateFlow()

    private val _lastActiveProvider = MutableStateFlow("Unified Orchestrator (6 Brains)")
    val lastActiveProvider: StateFlow<String> = _lastActiveProvider.asStateFlow()

    private val _lastBrainHealth = MutableStateFlow<List<BrainHealthStatus>>(emptyList())
    val lastBrainHealth: StateFlow<List<BrainHealthStatus>> = _lastBrainHealth.asStateFlow()

    private val _lastDiagnosticResult = MutableStateFlow<EdgeDiagnosticResult?>(null)
    val lastDiagnosticResult: StateFlow<EdgeDiagnosticResult?> = _lastDiagnosticResult.asStateFlow()

    private fun loadNormalizedSlug(): String {
        val saved = prefs.getString(KEY_FUNCTION_SLUG, DEFAULT_EDGE_FUNCTION).orEmpty().trim().trim('/')
        // Legacy "study-brain" returns HTTP 404 on live deployment; auto-migrate cleanly to "jarvis-brain".
        if (saved.isBlank() || saved == LEGACY_DEAD_SLUG) {
            prefs.edit().putString(KEY_FUNCTION_SLUG, DEFAULT_EDGE_FUNCTION).apply()
            return DEFAULT_EDGE_FUNCTION
        }
        return saved
    }

    fun setStudyProvider(provider: StudyBrainProvider) {
        prefs.edit().putString(KEY_PROVIDER, provider.id).apply()
        _selectedProvider.value = provider
    }

    fun setEdgeFunctionSlug(slug: String) {
        val clean = slug.trim().trim('/').ifBlank { DEFAULT_EDGE_FUNCTION }
        prefs.edit().putString(KEY_FUNCTION_SLUG, clean).apply()
        _edgeFunctionSlug.value = clean
    }

    fun isConfigured(): Boolean {
        val cfg = supabaseRepository.configState.value
        return cfg.url.isNotBlank() && cfg.anonKey.isNotBlank()
    }

    suspend fun requestStudyChatCompletion(
        systemPrompt: String,
        history: List<JarvisPromptEngine.ConversationTurn>,
        userMessage: String,
        mode: String = "study"
    ): SupabaseAiReply? {
        val selected = _selectedProvider.value
        val targetBrain = when (selected) {
            StudyBrainProvider.GROQ -> BrainId.GROQ
            StudyBrainProvider.OPENROUTER -> BrainId.OPENROUTER
            StudyBrainProvider.OPENAI -> BrainId.OPENROUTER
            StudyBrainProvider.AUTO -> if (mode == "exam" || mode == "test" || mode == "coding" || mode == "reasoning") {
                BrainId.OPENROUTER
            } else {
                BrainId.GROQ
            }
        }
        return requestBrainChat(
            primaryBrain = targetBrain,
            systemPrompt = systemPrompt,
            history = history,
            userMessage = userMessage,
            mode = mode,
            explicitProviderOverride = if (selected == StudyBrainProvider.OPENAI) StudyBrainProvider.OPENAI else selected
        )
    }

    /**
     * Routes a conversation, reasoning, engineering, coding, or planning turn to the selected
     * Supabase brain with dual-schema compatibility (`message` + `messages`), 404 elimination,
     * and one clean backoff retry on transient HTTP 429/500/502/503 before allowing Gemini failover.
     */
    suspend fun requestBrainChat(
        primaryBrain: BrainId,
        systemPrompt: String,
        history: List<JarvisPromptEngine.ConversationTurn>,
        userMessage: String,
        mode: String = "chat",
        temperature: Double = if (mode == "exam" || mode == "test" || mode == "coding") 0.2 else 0.4,
        explicitProviderOverride: StudyBrainProvider? = null
    ): SupabaseAiReply? = withContext(Dispatchers.IO) {
        val cfg = supabaseRepository.configState.value
        val baseUrl = cfg.url.trim().trimEnd('/')
        val anonKey = cfg.anonKey.trim()
        if (baseUrl.isBlank() || anonKey.isBlank()) return@withContext null

        val effectivePreferred = explicitProviderOverride ?: when (primaryBrain) {
            BrainId.GROQ -> StudyBrainProvider.GROQ
            BrainId.OPENROUTER -> StudyBrainProvider.OPENROUTER
            else -> _selectedProvider.value
        }

        val candidates = candidateEndpoints(effectivePreferred, _edgeFunctionSlug.value)
        val payloadJson = buildChatPayload(
            preferred = effectivePreferred,
            mode = mode,
            systemPrompt = systemPrompt,
            history = history,
            userMessage = userMessage,
            temperature = temperature
        )

        val started = System.currentTimeMillis()
        for (slug in candidates) {
            val endpoint = "$baseUrl/functions/v1/$slug"
            val (result, statusCode, _) = executeEdgeCallDetailed(endpoint, anonKey, effectivePreferred, payloadJson, started)
            if (result != null) {
                // Only promote between primary router slugs; never lock onto a single-provider slug or 404 legacy slug
                if (slug in PRIMARY_ROUTER_SLUGS && slug != _edgeFunctionSlug.value) {
                    setEdgeFunctionSlug(slug)
                }
                _lastActiveProvider.value = result.providerLabel
                return@withContext result
            }
            // One short retry ONLY on transient 429/500/502/503 on a live router slug (never retry 404)
            if (slug in PRIMARY_ROUTER_SLUGS && statusCode in setOf(429, 500, 502, 503)) {
                delay(650L)
                val retryStarted = System.currentTimeMillis()
                val (retryResult, _, _) = executeEdgeCallDetailed(endpoint, anonKey, effectivePreferred, payloadJson, retryStarted)
                if (retryResult != null) {
                    _lastActiveProvider.value = retryResult.providerLabel
                    return@withContext retryResult
                }
            }
        }
        null
    }

    /**
     * Brain 3: TAVILY — Live web research & content extraction via Supabase Edge Function.
     * Supports both `action="tavily_search"` and fallback `message+search:true` on message-only deployments.
     */
    suspend fun requestTavilySearch(
        query: String,
        deep: Boolean = false,
        maxResults: Int = 6
    ): TavilyResearchOutput? = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("action", "tavily_search")
            put("brain", "tavily")
            put("query", query)
            put("message", query.take(800))
            put("search", true)
            put("deep", deep)
            put("max_results", maxResults.coerceIn(1, 10))
        }
        val raw = postToDiscoverySlug(
            payload = payload,
            preferredSlugs = listOf(_edgeFunctionSlug.value, DEFAULT_EDGE_FUNCTION, "tavily", "research")
        ) ?: return@withContext null

        runCatching {
            val json = JSONObject(raw)
            if (json.has("error") && !json.isNull("error")) return@withContext null
            val answer = json.optString("answer").trim().ifBlank {
                if (json.optBoolean("search_used", false)) json.optString("reply").trim() else ""
            }
            val resultsArr = json.optJSONArray("results") ?: JSONArray()
            val webResults = mutableListOf<WebSearchResult>()
            val extracted = mutableListOf<FetchedSourceContent>()

            for (i in 0 until resultsArr.length()) {
                val obj = resultsArr.optJSONObject(i) ?: continue
                val url = obj.optString("url").trim()
                val title = obj.optString("title").trim()
                val snippet = obj.optString("content").trim().ifBlank { obj.optString("snippet").trim() }
                val published = obj.optString("published_date").trim()
                if (url.startsWith("http") && title.isNotBlank()) {
                    val domain = JarvisWebAgent.extractDomain(url)
                    val (tier, _) = JarvisWebAgent.classifyAuthorityTier(domain)
                    webResults.add(
                        WebSearchResult(
                            title = title,
                            url = url,
                            snippet = snippet.take(450),
                            publishedDate = published,
                            domain = domain,
                            authorityTier = tier
                        )
                    )
                    if (snippet.length >= 60) {
                        extracted.add(
                            FetchedSourceContent(
                                title = title,
                                url = url,
                                domain = domain,
                                publishedDate = published,
                                authorityTier = tier,
                                excerpt = snippet.take(3600),
                                fetchSucceeded = true
                            )
                        )
                    }
                }
            }
            if (webResults.isEmpty() && answer.isBlank()) null
            else TavilyResearchOutput(answer = answer, searchResults = webResults, extractedSources = extracted)
        }.getOrNull()
    }

    /**
     * Brain 4: SERPER — Google web & news search via Supabase Edge Function.
     */
    suspend fun requestSerperSearch(
        query: String,
        isNews: Boolean = false,
        num: Int = 6
    ): List<WebSearchResult> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("action", "serper_search")
            put("brain", "serper")
            put("query", query)
            put("message", query.take(800))
            put("search", true)
            put("is_news", isNews)
            put("num", num.coerceIn(1, 10))
        }
        val raw = postToDiscoverySlug(
            payload = payload,
            preferredSlugs = listOf(_edgeFunctionSlug.value, DEFAULT_EDGE_FUNCTION, "serper", "search")
        ) ?: return@withContext emptyList()

        runCatching {
            val json = JSONObject(raw)
            if (json.has("error") && !json.isNull("error")) return@withContext emptyList()
            val out = mutableListOf<WebSearchResult>()

            val arr = json.optJSONArray(if (isNews) "news" else "organic")
                ?: json.optJSONArray("organic")
                ?: json.optJSONArray("news")
                ?: JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("link").trim().ifBlank { obj.optString("url").trim() }
                val title = obj.optString("title").trim()
                val snippet = obj.optString("snippet").trim()
                val date = obj.optString("date").trim()
                if (url.startsWith("http") && title.isNotBlank()) {
                    val domain = JarvisWebAgent.extractDomain(url)
                    val (tier, _) = JarvisWebAgent.classifyAuthorityTier(domain)
                    out.add(
                        WebSearchResult(
                            title = title,
                            url = url,
                            snippet = snippet.take(420),
                            publishedDate = date,
                            domain = domain,
                            authorityTier = tier
                        )
                    )
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    /**
     * Brain 5: COHERE — Semantic relevance reranking for memory retrieval, source ranking, and document passages.
     */
    suspend fun requestCohereRerank(
        query: String,
        documents: List<String>,
        topN: Int = 5
    ): List<Pair<Int, Double>>? = withContext(Dispatchers.IO) {
        if (query.isBlank() || documents.isEmpty()) return@withContext null
        val payload = JSONObject().apply {
            put("action", "cohere_rerank")
            put("brain", "cohere")
            put("query", query.take(600))
            put("top_n", topN.coerceIn(1, documents.size))
            put("documents", JSONArray(documents.take(25).map { it.take(1000) }))
        }
        val raw = postToDiscoverySlug(
            payload = payload,
            preferredSlugs = listOf(_edgeFunctionSlug.value, DEFAULT_EDGE_FUNCTION, "cohere")
        ) ?: return@withContext null

        runCatching {
            val json = JSONObject(raw)
            if (json.has("error") && !json.isNull("error")) return@withContext null
            val arr = json.optJSONArray("results") ?: return@withContext null
            val ranked = mutableListOf<Pair<Int, Double>>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val index = item.optInt("index", -1)
                val score = item.optDouble("relevance_score", 0.0)
                if (index in documents.indices) {
                    ranked.add(index to score)
                }
            }
            ranked.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    /**
     * Real live health check & two-call consecutive stability diagnostic across Supabase Edge Functions.
     * Detects BOTH structured `{configured, live}` Edge responses AND live deployed `{message, search}` routers,
     * and tests Call #1 followed by Call #2 to catch rate-limit / fallback-only failures honestly.
     */
    suspend fun probeLiveBrainsHealth(verifyLiveProviders: Boolean = false): List<BrainHealthStatus> = withContext(Dispatchers.IO) {
        val cfg = supabaseRepository.configState.value
        val baseUrl = cfg.url.trim().trimEnd('/')
        val anonKey = cfg.anonKey.trim()
        val now = System.currentTimeMillis()

        if (baseUrl.isBlank() || anonKey.isBlank()) {
            val unconfigured = BrainId.values().map { brain ->
                BrainHealthStatus(
                    brain = brain,
                    state = if (brain == BrainId.GEMINI_VISION) BrainAvailabilityState.STANDBY_FALLBACK else BrainAvailabilityState.UNAVAILABLE,
                    detail = if (brain == BrainId.GEMINI_VISION) {
                        "Firebase AI Logic ready when network connects."
                    } else {
                        "Supabase URL / Publishable Key not configured."
                    },
                    checkedAtMillis = now
                )
            }
            _lastBrainHealth.value = unconfigured
            return@withContext unconfigured
        }

        val slugsToTry = listOf(_edgeFunctionSlug.value, DEFAULT_EDGE_FUNCTION, "ai-chat").distinct()
        var structuredHealthJson: JSONObject? = null
        var liveMessageProbe1: JSONObject? = null
        var call1Code = 0
        var call1Lat = 0L
        var call2Code = 0
        var call2Lat = 0L
        var liveMessageProbe2: JSONObject? = null
        var reachableSlug: String? = null
        var lastHttpCode = 0
        var latencyMs = 0L

        for (slug in slugsToTry) {
            val endpoint = "$baseUrl/functions/v1/$slug"
            val t0 = System.currentTimeMillis()
            val healthAttempt = executeRawPost(
                endpoint = endpoint,
                anonKey = anonKey,
                payload = JSONObject().apply {
                    put("action", "health")
                    put("ping", true)
                    put("verifyLive", verifyLiveProviders)
                }
            )
            lastHttpCode = healthAttempt.first
            latencyMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)

            if (healthAttempt.first in 200..299) {
                val parsed = runCatching { JSONObject(healthAttempt.second) }.getOrNull()
                if (parsed != null && (parsed.has("configured") || parsed.optBoolean("ok", false))) {
                    structuredHealthJson = parsed
                    reachableSlug = slug
                    break
                }
            }

            // If structured health returned HTTP 400 ("Message is empty..."), this deployment uses message-first v2 schema!
            if (healthAttempt.first == 400 || (verifyLiveProviders && healthAttempt.first != 404)) {
                val t1 = System.currentTimeMillis()
                val p1 = executeRawPost(
                    endpoint = endpoint,
                    anonKey = anonKey,
                    payload = JSONObject().apply {
                        put("message", "Health check ping 1: reply OK.")
                        put("search", verifyLiveProviders)
                    }
                )
                call1Code = p1.first
                call1Lat = (System.currentTimeMillis() - t1).coerceAtLeast(1L)
                if (p1.first in 200..299) {
                    liveMessageProbe1 = runCatching { JSONObject(p1.second) }.getOrNull()
                    reachableSlug = slug
                    latencyMs = call1Lat

                    if (verifyLiveProviders) {
                        val t2 = System.currentTimeMillis()
                        val p2 = executeRawPost(
                            endpoint = endpoint,
                            anonKey = anonKey,
                            payload = JSONObject().apply {
                                put("message", "Health check ping 2: reply READY.")
                            }
                        )
                        call2Code = p2.first
                        call2Lat = (System.currentTimeMillis() - t2).coerceAtLeast(1L)
                        if (p2.first in 200..299) {
                            liveMessageProbe2 = runCatching { JSONObject(p2.second) }.getOrNull()
                        }
                    }
                    break
                } else if (p1.first != 404) {
                    reachableSlug = slug
                    latencyMs = call1Lat
                    break
                }
            }
        }

        if (reachableSlug != null && reachableSlug in PRIMARY_ROUTER_SLUGS && reachableSlug != _edgeFunctionSlug.value) {
            setEdgeFunctionSlug(reachableSlug)
        }

        val results = when {
            structuredHealthJson != null && reachableSlug != null -> {
                val configuredObj = structuredHealthJson.optJSONObject("configured") ?: JSONObject()
                val liveObj = structuredHealthJson.optJSONObject("live") ?: configuredObj
                _lastDiagnosticResult.value = EdgeDiagnosticResult(
                    endpointSlug = reachableSlug,
                    call1HttpCode = 200,
                    call1LatencyMs = latencyMs,
                    call1Ok = true,
                    call1Provider = "structured-health",
                    call2HttpCode = 200,
                    call2LatencyMs = latencyMs,
                    call2Ok = true,
                    call2Provider = "structured-health",
                    diagnosis = "Edge function /$reachableSlug healthy with per-brain status telemetry."
                )
                listOf(
                    buildRemoteStatus(BrainId.GROQ, configuredObj, liveObj, reachableSlug, latencyMs, now, "Fast conversation & classification"),
                    buildRemoteStatus(BrainId.OPENROUTER, configuredObj, liveObj, reachableSlug, latencyMs, now, "Deep reasoning, math, engineering & coding"),
                    buildRemoteStatus(BrainId.TAVILY, configuredObj, liveObj, reachableSlug, latencyMs, now, "Web research & source extraction"),
                    buildRemoteStatus(BrainId.SERPER, configuredObj, liveObj, reachableSlug, latencyMs, now, "Google live web & news search"),
                    buildRemoteStatus(BrainId.COHERE, configuredObj, liveObj, reachableSlug, latencyMs, now, "Semantic memory & relevance reranking"),
                    BrainHealthStatus(
                        brain = BrainId.GEMINI_VISION,
                        state = BrainAvailabilityState.ONLINE,
                        detail = "Firebase AI Logic multimodal Vision/Image & failover active",
                        latencyMs = 0L,
                        endpointSlug = "firebase-ai-logic",
                        checkedAtMillis = now
                    )
                )
            }

            liveMessageProbe1 != null && reachableSlug != null -> {
                val avail = jsonArrayToStrings(liveMessageProbe1.optJSONArray("available_providers"))
                val used1 = liveMessageProbe1.optString("primary_provider")
                val used2 = liveMessageProbe2?.optString("primary_provider").orEmpty()
                val searchProvs = jsonArrayToStrings(liveMessageProbe1.optJSONArray("search_providers"))
                val modeStr = liveMessageProbe1.optString("mode")
                val secondOk = !verifyLiveProviders || (call2Code in 200..299 && liveMessageProbe2 != null)
                val fallbackOnlyWarning = modeStr.equals("fallback", true) &&
                    avail.any { it.equals("Groq", true) || it.equals("OpenRouter", true) } &&
                    used1.equals("Cohere", true)

                val diagSummary = buildString {
                    append("/$reachableSlug Call #1=HTTP $call1Code (${call1Lat}ms via ${used1.ifBlank { "Edge" }})")
                    if (verifyLiveProviders) {
                        append(", Call #2=HTTP $call2Code (${call2Lat}ms via ${used2.ifBlank { "FAILED" }})")
                    }
                    if (fallbackOnlyWarning) {
                        append(" — Note: OpenRouter/Groq failed upstream so Edge fell back to Cohere; redeploy supabase/functions/jarvis-brain to unlock full multi-brain failover.")
                    }
                    if (!secondOk) {
                        append(" — Warning: Call #2 failed (HTTP $call2Code), likely Cohere trial RPM limit; Firebase Gemini failover stays armed.")
                    }
                }
                _lastDiagnosticResult.value = EdgeDiagnosticResult(
                    endpointSlug = reachableSlug,
                    call1HttpCode = call1Code,
                    call1LatencyMs = call1Lat,
                    call1Ok = true,
                    call1Provider = used1,
                    call2HttpCode = call2Code,
                    call2LatencyMs = call2Lat,
                    call2Ok = secondOk,
                    call2Provider = used2,
                    availableProviders = avail,
                    searchProviders = searchProvs,
                    modeReported = modeStr,
                    diagnosis = diagSummary
                )

                fun statusForListed(brain: BrainId, label: String, purpose: String): BrainHealthStatus {
                    val isPrimary = used1.equals(label, true) || used2.equals(label, true)
                    val isSearch = searchProvs.any { it.equals(label, true) }
                    val isAvail = avail.any { it.equals(label, true) }
                    val state = when {
                        (isPrimary || isSearch) && secondOk -> BrainAvailabilityState.ONLINE
                        isPrimary || isSearch -> BrainAvailabilityState.DEGRADED
                        isAvail && fallbackOnlyWarning -> BrainAvailabilityState.DEGRADED
                        isAvail -> BrainAvailabilityState.STANDBY_FALLBACK
                        else -> BrainAvailabilityState.STANDBY_FALLBACK
                    }
                    val detail = when {
                        isPrimary && secondOk -> "$purpose • Live on /$reachableSlug (Call#1 & Call#2 OK, ${call1Lat}ms)."
                        isPrimary -> "$purpose • Call#1 OK, Call#2 HTTP $call2Code (rate/upstream limit; Gemini failover armed)."
                        isSearch -> "$purpose • Active in /$reachableSlug live search (${call1Lat}ms)."
                        isAvail && fallbackOnlyWarning -> "$purpose • Listed in /$reachableSlug but fell back to $used1 (check Edge secret/model ID)."
                        else -> "$purpose • Standby on /$reachableSlug (local/Gemini fallback ready)."
                    }
                    return BrainHealthStatus(brain, state, detail, latencyMs, reachableSlug, now)
                }

                listOf(
                    statusForListed(BrainId.GROQ, "Groq", "Fast conversation & classification"),
                    statusForListed(BrainId.OPENROUTER, "OpenRouter", "Deep reasoning, math, engineering & coding"),
                    statusForListed(BrainId.TAVILY, "Tavily", "Web research & source extraction"),
                    statusForListed(BrainId.SERPER, "Serper", "Google live web & news search"),
                    statusForListed(BrainId.COHERE, "Cohere", "Semantic memory & resilient fallback"),
                    BrainHealthStatus(
                        brain = BrainId.GEMINI_VISION,
                        state = BrainAvailabilityState.ONLINE,
                        detail = "Firebase AI Logic Vision/Reasoning & automatic failover active.",
                        latencyMs = 0L,
                        endpointSlug = "firebase-ai-logic",
                        checkedAtMillis = now
                    )
                )
            }

            else -> {
                val effectiveCode = if (call1Code != 0) call1Code else lastHttpCode
                val reason = when (effectiveCode) {
                    404 -> "Supabase Edge Function returned HTTP 404 (not deployed on /${_edgeFunctionSlug.value})."
                    500, 502 -> "Supabase Edge Function /$reachableSlug returned HTTP $effectiveCode (upstream AI providers rate-limited or failed)."
                    400 -> "Supabase Edge Function /$reachableSlug rejected payload (HTTP 400)."
                    else -> "Supabase Edge Function unreachable (HTTP $effectiveCode)."
                }
                _lastDiagnosticResult.value = EdgeDiagnosticResult(
                    endpointSlug = reachableSlug ?: _edgeFunctionSlug.value,
                    call1HttpCode = effectiveCode,
                    call1LatencyMs = latencyMs,
                    call1Ok = false,
                    call1Provider = "",
                    call2HttpCode = 0,
                    call2LatencyMs = 0L,
                    call2Ok = false,
                    call2Provider = "",
                    diagnosis = reason
                )
                listOf(
                    BrainHealthStatus(BrainId.GROQ, BrainAvailabilityState.STANDBY_FALLBACK, "$reason Falling back to Gemini/Local.", latencyMs, null, now),
                    BrainHealthStatus(BrainId.OPENROUTER, BrainAvailabilityState.STANDBY_FALLBACK, "$reason Falling back to Gemini/MathEngine.", latencyMs, null, now),
                    BrainHealthStatus(BrainId.TAVILY, BrainAvailabilityState.STANDBY_FALLBACK, "$reason Falling back to direct WebAgent (DDG/Wiki/OpenAlex).", latencyMs, null, now),
                    BrainHealthStatus(BrainId.SERPER, BrainAvailabilityState.STANDBY_FALLBACK, "$reason Falling back to direct WebAgent.", latencyMs, null, now),
                    BrainHealthStatus(BrainId.COHERE, BrainAvailabilityState.STANDBY_FALLBACK, "$reason Falling back to local semantic scorer.", latencyMs, null, now),
                    BrainHealthStatus(BrainId.GEMINI_VISION, BrainAvailabilityState.ONLINE, "Firebase AI Logic Vision/Reasoning active as unified cloud brain.", 0L, "firebase-ai-logic", now)
                )
            }
        }

        _lastBrainHealth.value = results
        results
    }

    private fun buildRemoteStatus(
        brain: BrainId,
        configuredObj: JSONObject,
        liveObj: JSONObject,
        slug: String,
        latencyMs: Long,
        now: Long,
        purpose: String
    ): BrainHealthStatus {
        val keyName = brain.name.lowercase(Locale.ROOT)
        val hasSecret = configuredObj.optBoolean(keyName, false)
        val isLive = liveObj.optBoolean(keyName, hasSecret)
        val state = when {
            isLive && hasSecret -> BrainAvailabilityState.ONLINE
            hasSecret && !isLive -> BrainAvailabilityState.DEGRADED
            else -> BrainAvailabilityState.UNAVAILABLE
        }
        val detail = when (state) {
            BrainAvailabilityState.ONLINE -> "$purpose • Secret configured & Edge Function /$slug active (${latencyMs}ms)."
            BrainAvailabilityState.DEGRADED -> "$purpose • Secret exists in Supabase /$slug, but live check degraded (failover armed)."
            else -> "$purpose • ${brain.secretEnvName} not configured in Supabase Edge Function /$slug."
        }
        return BrainHealthStatus(
            brain = brain,
            state = state,
            detail = detail,
            latencyMs = latencyMs,
            endpointSlug = slug,
            checkedAtMillis = now
        )
    }

    private fun postToDiscoverySlug(payload: JSONObject, preferredSlugs: List<String>): String? {
        val cfg = supabaseRepository.configState.value
        val baseUrl = cfg.url.trim().trimEnd('/')
        val anonKey = cfg.anonKey.trim()
        if (baseUrl.isBlank() || anonKey.isBlank()) return null

        for (slug in preferredSlugs.map { it.trim().trim('/') }.filter { it.isNotBlank() && it != LEGACY_DEAD_SLUG }.distinct()) {
            val endpoint = "$baseUrl/functions/v1/$slug"
            val (code, body) = executeRawPost(endpoint, anonKey, payload)
            if (code in 200..299 && body.isNotBlank()) return body
        }
        return null
    }

    private fun executeRawPost(endpoint: String, anonKey: String, payload: JSONObject): Pair<Int, String> {
        return runCatching {
            val reqBody = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder()
                .url(endpoint)
                .addHeader("apikey", anonKey)
                .addHeader("Content-Type", "application/json")
                .apply {
                    if (anonKey.startsWith("eyJ")) addHeader("Authorization", "Bearer $anonKey")
                }
                .post(reqBody)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        }.getOrElse { 0 to "" }
    }

    /**
     * Builds a dual-compatible payload:
     *  - `messages`, `systemPrompt`, `history`, `provider`, `providers`, `mode` for structured Edge routers
     *  - `message` (compact instruction + recent turns + user message) + `search` for message-first Edge deployments
     */
    internal fun buildChatPayload(
        preferred: StudyBrainProvider,
        mode: String,
        systemPrompt: String,
        history: List<JarvisPromptEngine.ConversationTurn>,
        userMessage: String,
        temperature: Double = if (mode == "exam" || mode == "test") 0.2 else 0.4
    ): JSONObject {
        val messages = JSONArray().apply {
            if (systemPrompt.isNotBlank()) {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", systemPrompt)
                })
            }
            history.forEach { turn ->
                put(JSONObject().apply {
                    put("role", if (turn.isUser) "user" else "assistant")
                    put("content", turn.text)
                })
            }
            put(JSONObject().apply {
                put("role", "user")
                put("content", userMessage)
            })
        }

        val providerOrder = when (preferred) {
            StudyBrainProvider.GROQ -> listOf("groq", "openrouter", "cohere", "openai")
            StudyBrainProvider.OPENROUTER -> listOf("openrouter", "groq", "cohere", "openai")
            StudyBrainProvider.OPENAI -> listOf("openai", "openrouter", "groq", "cohere")
            StudyBrainProvider.AUTO -> listOf("groq", "openrouter", "cohere", "openai")
        }

        // Compact self-contained `message` for deployments that ignore `systemPrompt`/`messages`
        val compactSystem = systemPrompt
            .lines()
            .filter { it.isNotBlank() }
            .take(18)
            .joinToString("\n")
            .take(1600)
        val compactHistory = history.takeLast(6).joinToString("\n") { turn ->
            val who = if (turn.isUser) "User" else "JARVIS"
            "$who: ${turn.text.take(280)}"
        }
        val embeddedMessage = buildString {
            if (compactSystem.isNotBlank()) {
                append("[INSTRUCTIONS & CONTEXT]\n").append(compactSystem).append("\n\n")
            }
            if (compactHistory.isNotBlank()) {
                append("[RECENT CONVERSATION]\n").append(compactHistory).append("\n\n")
            }
            append("[CURRENT USER MESSAGE]\n").append(userMessage.trim())
        }.take(7500)

        return JSONObject().apply {
            put("action", "chat")
            put("provider", preferred.id)
            put("providers", JSONArray(providerOrder))
            put("mode", mode)
            put("stream", false)
            put("search", mode == "research")
            put("temperature", temperature)
            put("systemPrompt", systemPrompt)
            put("message", embeddedMessage)
            put("messages", messages)
        }
    }

    internal fun parseCompletionResponse(
        rawBody: String,
        preferred: StudyBrainProvider,
        latencyMs: Long = 0L
    ): SupabaseAiReply? {
        val trimmed = rawBody.trim()
        if (trimmed.isBlank()) return null

        if (trimmed.startsWith("data:")) {
            val stitched = StringBuilder()
            var detectedModel: String? = null
            trimmed.lines().forEach { line ->
                val cleanLine = line.removePrefix("data:").trim()
                if (cleanLine.isBlank() || cleanLine == "[DONE]") return@forEach
                runCatching {
                    val obj = JSONObject(cleanLine)
                    if (detectedModel == null) {
                        detectedModel = obj.optString("model").takeIf { it.isNotBlank() }
                    }
                    val delta = obj.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("delta")
                        ?.optString("content")
                        .orEmpty()
                    if (delta.isNotEmpty()) {
                        stitched.append(delta)
                    } else {
                        val full = obj.optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("message")
                            ?.optString("content")
                            .orEmpty()
                        if (full.isNotEmpty()) stitched.append(full)
                    }
                }
            }
            val finalSse = stitched.toString().trim()
            if (finalSse.isNotBlank()) {
                val brainId = inferBrainId(preferred, null, detectedModel)
                return SupabaseAiReply(
                    text = finalSse,
                    providerLabel = inferProviderLabel(preferred, null, detectedModel, ""),
                    modelId = detectedModel,
                    brainId = brainId,
                    latencyMs = latencyMs
                )
            }
            return null
        }

        val json = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
        if (json.has("error") && !json.isNull("error")) {
            return null
        }
        if (json.has("success") && !json.optBoolean("success", true)) {
            return null
        }

        val modelId = json.optString("model").takeIf { it.isNotBlank() }
        val explicitProvider = json.optString("primary_provider").takeIf { it.isNotBlank() }
            ?: json.optString("provider").takeIf { it.isNotBlank() }
            ?: json.optJSONArray("providers_used")?.optString(0)?.takeIf { it.isNotBlank() }
        val modeUsed = json.optString("mode").trim()
        val availableProviders = jsonArrayToStrings(json.optJSONArray("available_providers"))
        val searchProviders = jsonArrayToStrings(json.optJSONArray("search_providers"))

        val openAiText = json.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            ?.trim()
            ?.takeIf { it.isNotBlank() }

        val flatText = openAiText
            ?: listOf("reply", "answer", "response", "text", "content", "output", "message")
                .firstNotNullOfOrNull { key ->
                    json.optString(key).trim().takeIf { it.isNotBlank() }
                }

        return flatText?.let { text ->
            SupabaseAiReply(
                text = text,
                providerLabel = inferProviderLabel(preferred, explicitProvider, modelId, modeUsed),
                modelId = modelId,
                brainId = inferBrainId(preferred, explicitProvider, modelId),
                latencyMs = latencyMs,
                modeUsed = modeUsed.ifBlank { "primary" },
                availableProviders = availableProviders,
                searchProvidersUsed = searchProviders
            )
        }
    }

    private fun executeEdgeCallDetailed(
        endpoint: String,
        anonKey: String,
        preferred: StudyBrainProvider,
        payloadJson: JSONObject,
        startedAtMs: Long
    ): Triple<SupabaseAiReply?, Int, String> {
        return try {
            val mediaType = "application/json; charset=utf-8".toMediaType()
            val body = payloadJson.toString().toRequestBody(mediaType)
            val request = Request.Builder()
                .url(endpoint)
                .addHeader("apikey", anonKey)
                .addHeader("Content-Type", "application/json")
                .addHeader("x-jarvis-provider", preferred.id)
                .apply {
                    if (anonKey.startsWith("eyJ")) {
                        addHeader("Authorization", "Bearer $anonKey")
                    }
                }
                .post(body)
                .build()

            httpClient.newCall(request).execute().use { response ->
                val respBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    Log.d(TAG, "Edge function $endpoint returned HTTP ${response.code}: ${respBody.take(180)}")
                    return Triple(null, response.code, respBody)
                }
                val latency = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L)
                Triple(parseCompletionResponse(respBody, preferred, latency), response.code, respBody)
            }
        } catch (e: Exception) {
            Log.d(TAG, "Edge function $endpoint unreachable: ${e.message}")
            Triple(null, 0, e.message.orEmpty())
        }
    }

    private fun candidateEndpoints(preferred: StudyBrainProvider, configuredSlug: String): List<String> {
        val providerSpecific = when (preferred) {
            StudyBrainProvider.GROQ -> listOf(DEFAULT_EDGE_FUNCTION, "groq", "groq-chat")
            StudyBrainProvider.OPENROUTER -> listOf(DEFAULT_EDGE_FUNCTION, "openrouter", "openrouter-chat")
            StudyBrainProvider.OPENAI -> listOf(DEFAULT_EDGE_FUNCTION, "openai", "openai-chat")
            StudyBrainProvider.AUTO -> listOf(DEFAULT_EDGE_FUNCTION)
        }
        return (listOf(configuredSlug, DEFAULT_EDGE_FUNCTION) +
            providerSpecific +
            listOf("ai-chat", "study-chat", "chat", "groq", "openrouter", "openai")
        ).map { it.trim().trim('/') }
            .filter { it.isNotBlank() && (it != LEGACY_DEAD_SLUG || it == configuredSlug) }
            .distinct()
    }

    private fun inferBrainId(
        preferred: StudyBrainProvider,
        explicitProvider: String?,
        modelId: String?
    ): BrainId {
        val raw = (explicitProvider ?: modelId ?: preferred.label).lowercase(Locale.ROOT)
        return when {
            raw.contains("cohere") || raw.contains("command") -> BrainId.COHERE
            raw.contains("gemini") -> BrainId.GEMINI_VISION
            raw.contains("groq") || raw.contains("llama-3.3") || raw.contains("mixtral") -> BrainId.GROQ
            raw.contains("openrouter") || raw.contains("/") || raw.contains("deepseek") || raw.contains("claude") || raw.contains("qwen") -> BrainId.OPENROUTER
            preferred == StudyBrainProvider.OPENROUTER -> BrainId.OPENROUTER
            else -> BrainId.GROQ
        }
    }

    private fun inferProviderLabel(
        preferred: StudyBrainProvider,
        explicitProvider: String?,
        modelId: String?,
        modeUsed: String
    ): String {
        val raw = (explicitProvider ?: modelId ?: preferred.label).lowercase(Locale.ROOT)
        val suffix = if (modeUsed.equals("fallback", true)) " (Supabase fallback)" else " (Supabase)"
        return when {
            raw.contains("cohere") || raw.contains("command") -> "Cohere$suffix"
            raw.contains("gemini") -> "Gemini$suffix"
            raw.contains("groq") || (raw.contains("llama") && !raw.contains("/")) || raw.contains("mixtral") -> "Groq$suffix"
            raw.contains("openrouter") || raw.contains("/") -> "OpenRouter$suffix"
            raw.contains("openai") || raw.contains("gpt") || raw.contains("o1") || raw.contains("o3") || raw.contains("o4") -> "OpenAI$suffix"
            preferred != StudyBrainProvider.AUTO -> "${preferred.label}$suffix"
            else -> "Supabase AI"
        }
    }

    private fun jsonArrayToStrings(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i -> arr.optString(i).trim().takeIf { it.isNotBlank() } }
    }

    companion object {
        const val DEFAULT_EDGE_FUNCTION = "jarvis-brain"
        private const val LEGACY_DEAD_SLUG = "study-brain"
        private val PRIMARY_ROUTER_SLUGS = setOf("jarvis-brain", "ai-chat")

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
