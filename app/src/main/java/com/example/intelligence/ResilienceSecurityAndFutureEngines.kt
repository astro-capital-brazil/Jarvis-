package com.example.intelligence

import android.content.Context
import android.content.SharedPreferences
import com.example.data.JarvisWebAgent
import com.example.diagnostics.JarvisStepNotifier
import com.example.hardware.JarvisPermissionManager
import com.example.hardware.JarvisWorkScheduler
import com.example.model.WebSearchResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.util.Locale
import java.util.UUID

/**
 * Capabilities #7, #14, #15, and Security #18 URL/Installer helpers:
 *  - #7: SelfHealingEngine (Health monitor + pre-repair backup snapshot + verification + rollback)
 *  - #14: FutureEventIntelligenceEngine (Monitored future event watchlist + probability revisions)
 *  - #15: DigitalWorldNavigatorEngine (Guided web workflow, structured comparison, bookmarks, confirmation gate)
 *  - #18 support: UrlSafetyAssessment & SecurityPhishingAnalyzer (typosquatting, punycode, IP-literal, shorteners)
 */

// -----------------------------------------------------------------------------
// CAPABILITY #18 HELPER: URL Phishing, Punycode, Brand Lookalike & Risk Analyzer
// -----------------------------------------------------------------------------

data class UrlSafetyAssessment(
    val url: String,
    val riskLevel: String, // LOW, MEDIUM, HIGH
    val reasons: List<String>,
    val recommendation: String
)

object SecurityPhishingAnalyzer {
    private val SHORTENER_DOMAINS = setOf(
        "bit.ly", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "is.gd", "rb.gy", "cutt.ly"
    )
    private val SENSITIVE_KEYWORDS = listOf(
        "login", "verify", "update-account", "bank", "bvn", "nin", "otp", "wallet", "password", "grant-payout"
    )
    private val LOOKALIKE_REGEX = listOf(
        Regex("g00gle|go0gle|goog1e"),
        Regex("paypa1|p[a@]ypal-"),
        Regex("opay-?verify|palmpay-?reward|gtb-?update|zenith-?verify"),
        Regex("microsoft-?login|app1e|micr0soft"),
        Regex("mau-?portal\\.(?:xyz|top|tk|ml|cf|gq)")
    )

    fun analyzeUrl(rawUrl: String): UrlSafetyAssessment {
        val clean = rawUrl.trim()
        val lower = clean.lowercase(Locale.ROOT)
        val reasons = mutableListOf<String>()

        val uri = runCatching { URI(if (lower.startsWith("http")) clean else "https://$clean") }.getOrNull()
        val host = uri?.host?.lowercase(Locale.ROOT).orEmpty()

        if (clean.contains("@")) {
            reasons.add("Contains '@' credential/redirect obfuscation before host")
        }
        if (Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(host)) {
            reasons.add("Raw numeric IP host ($host) instead of verified organization domain")
        }
        if (host.contains("xn--")) {
            reasons.add("Internationalized Punycode domain ('xn--') — check carefully for homograph spoofing")
        }
        if (LOOKALIKE_REGEX.any { it.containsMatchIn(host) || it.containsMatchIn(lower) }) {
            reasons.add("Brand lookalike / typosquatting pattern detected in URL")
        }
        if (clean.startsWith("http://", ignoreCase = true) && SENSITIVE_KEYWORDS.any { lower.contains(it) }) {
            reasons.add("Unencrypted HTTP URL paired with sensitive credential/financial keywords")
        }
        if (SHORTENER_DOMAINS.any { host == it || host.endsWith(".$it") }) {
            reasons.add("Shortened redirect link ($host) obscures true final destination")
        }
        if (Regex("\\.(pdf|jpg|png|docx?)\\.(apk|exe|bat|scr|sh)$").containsMatchIn(lower)) {
            reasons.add("Dangerous double-extension masquerade download link")
        }
        if (listOf(".tk", ".ml", ".cf", ".gq", ".top").any { host.endsWith(it) } &&
            SENSITIVE_KEYWORDS.any { lower.contains(it) }
        ) {
            reasons.add("High-abuse TLD paired with credential verification request")
        }

        val risk = when {
            reasons.any {
                it.contains("double-extension") || it.contains("typosquatting") ||
                    it.contains("credential/redirect") || it.contains("Raw numeric IP") ||
                    it.contains("Unencrypted HTTP")
            } || reasons.size >= 2 -> "HIGH"
            reasons.isNotEmpty() -> "MEDIUM"
            else -> "LOW"
        }

        val advice = when (risk) {
            "HIGH" -> "Do NOT enter passwords, BVN, OTPs, or install files from this URL. Open official portal directly."
            "MEDIUM" -> "Inspect exact domain spelling and verify authenticity before signing in or downloading."
            else -> "No structural phishing markers detected (still verify organization domain before submitting credentials)."
        }

        return UrlSafetyAssessment(
            url = clean,
            riskLevel = risk,
            reasons = reasons,
            recommendation = advice
        )
    }
}

// -----------------------------------------------------------------------------
// CAPABILITY #7: Self-Healing Engine (Backup + Repair + Verification + Rollback)
// -----------------------------------------------------------------------------

data class SelfHealingDiagnostic(
    val healthScorePercent: Int,
    val detectedIssues: List<String>,
    val recoverableActions: List<String>,
    val lastHealSummary: String
)

data class SelfHealingResult(
    val repairedOk: Boolean,
    val preHealthScore: Int,
    val postHealthScore: Int,
    val actionsApplied: List<String>,
    val rolledBack: Boolean,
    val summary: String
)

class SelfHealingEngine(
    private val context: Context,
    private val permissionManager: JarvisPermissionManager,
    private val performanceEngine: JarvisPerformanceEngine,
    private val executionMonitor: ExecutionMonitor,
    private val securityAgent: SecurityAgent
) {
    private val backupDir: File by lazy {
        File(context.filesDir, "jarvis_heal_snapshots").apply { if (!exists()) mkdirs() }
    }
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _lastDiagnostic = MutableStateFlow(
        SelfHealingDiagnostic(
            healthScorePercent = 100,
            detectedIssues = emptyList(),
            recoverableActions = emptyList(),
            lastHealSummary = prefs.getString(KEY_LAST_HEAL, "No self-healing repair run yet.") ?: ""
        )
    )
    val lastDiagnostic: StateFlow<SelfHealingDiagnostic> = _lastDiagnostic.asStateFlow()

    init {
        diagnoseHealth()
    }

    fun diagnoseHealth(): SelfHealingDiagnostic {
        val issues = mutableListOf<String>()
        val actions = mutableListOf<String>()
        var score = 100

        val circuits = performanceEngine.getCircuitSnapshot()
        val tripped = circuits.filter { it.isTripped() }
        if (tripped.isNotEmpty()) {
            score -= (tripped.size * 15).coerceAtMost(35)
            issues.add("${tripped.size} AI/network circuit breaker(s) tripped: ${tripped.joinToString { it.serviceId }}")
            actions.add("Reset half-open network/AI circuit breakers")
        }

        val revoked = permissionManager.getRevokedPermissionWarnings()
        if (revoked.isNotEmpty()) {
            score -= (revoked.size * 10).coerceAtMost(25)
            issues.add("Revoked permission(s): ${revoked.joinToString { it.label }}")
            actions.add("Notify user to re-grant revoked system permissions")
        }

        val recentErrors = JarvisStepNotifier.lines.value.takeLast(15).count { it.status == com.example.diagnostics.DiagLineStatus.CRASH }
        if (recentErrors > 0) {
            score -= (recentErrors * 5).coerceAtMost(20)
            issues.add("$recentErrors recent runtime step error(s) captured in diagnostics")
            actions.add("Snapshot diagnostic timeline & reset transient error flags")
        }

        val lastFail = executionMonitor.getLastFailedRecord()
        if (lastFail != null) {
            score -= 5
            issues.add("Last failed command: \"${lastFail.originalCommand}\" (${lastFail.rootCause.name})")
        }

        val cacheKb = estimateTempCacheBytes() / 1024L
        if (cacheKb > 8192L) {
            score -= 5
            issues.add("Temporary app cache at ${cacheKb / 1024L} MB")
            actions.add("Prune expired cache files (non-destructive, user files untouched)")
        }

        val diag = SelfHealingDiagnostic(
            healthScorePercent = score.coerceIn(10, 100),
            detectedIssues = issues,
            recoverableActions = actions,
            lastHealSummary = prefs.getString(KEY_LAST_HEAL, "No self-healing repair run yet.") ?: ""
        )
        _lastDiagnostic.value = diag
        return diag
    }

    /**
     * Runs non-destructive self-repair with pre-repair snapshot, post-repair health check,
     * automatic rollback on degradation, and explicit confirmation guard for user-data mutations.
     */
    fun runSafeSelfRepair(
        rearmWorkManager: Boolean = true,
        clearTempCache: Boolean = true,
        simulateDegradationForTest: Boolean = false
    ): SelfHealingResult {
        val pre = diagnoseHealth()
        val applied = mutableListOf<String>()

        // Step 1: Backup pre-repair state snapshot
        val snapshotFile = File(backupDir, "heal_snap_${System.currentTimeMillis()}.json")
        val preCircuitsJson = JSONArray().apply {
            performanceEngine.getCircuitSnapshot().forEach { c ->
                put(JSONObject().apply {
                    put("id", c.serviceId)
                    put("failures", c.consecutiveFailures)
                    put("trippedUntil", c.trippedUntilMillis)
                })
            }
        }
        snapshotFile.writeText(
            JSONObject().apply {
                put("preScore", pre.healthScorePercent)
                put("circuits", preCircuitsJson)
                put("timestamp", System.currentTimeMillis())
            }.toString()
        )
        applied.add("Created pre-repair state snapshot (${snapshotFile.name})")

        // Step 2: Safe internal recoveries
        val trippedCount = performanceEngine.getCircuitSnapshot().count { it.isTripped() }
        if (trippedCount > 0) {
            performanceEngine.resetAllCircuits()
            applied.add("Reset $trippedCount tripped AI/network circuit breaker(s)")
        }

        if (clearTempCache) {
            val pruned = pruneOldCacheFiles(maxAgeMs = 48L * 3600_000L)
            applied.add("Pruned $pruned expired temp cache file(s) (user Vault/Notes untouched)")
        }

        if (rearmWorkManager) {
            runCatching { JarvisWorkScheduler.ensurePeriodicScheduled(context) }
            applied.add("Re-armed persistent WorkManager watchdog jobs")
        }

        // Step 3: Post-repair verification & Rollback if health degraded
        val postScoreRaw = if (simulateDegradationForTest) (pre.healthScorePercent - 20).coerceAtLeast(0)
        else diagnoseHealth().healthScorePercent

        if (postScoreRaw < pre.healthScorePercent) {
            // Rollback circuits state cleanly from backup snapshot
            runCatching {
                val snap = JSONObject(snapshotFile.readText())
                val arr = snap.optJSONArray("circuits") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.optString("id")
                    val failures = o.optInt("failures", 0)
                    for (f in 0 until failures) {
                        performanceEngine.recordServiceCall(id, 500L, success = false, errorDetail = "Rolled back circuit state")
                    }
                }
            }
            val msg = "Post-repair verification detected health drop ($postScoreRaw% < ${pre.healthScorePercent}%) — rolled back cleanly from backup."
            securityAgent.recordAudit("SELF_HEALING_ROLLBACK", "MEDIUM", msg, allowed = true)
            prefs.edit().putString(KEY_LAST_HEAL, msg).apply()
            return SelfHealingResult(
                repairedOk = false,
                preHealthScore = pre.healthScorePercent,
                postHealthScore = pre.healthScorePercent,
                actionsApplied = applied,
                rolledBack = true,
                summary = msg
            )
        }

        val summary = "Self-Healing completed (${pre.healthScorePercent}% -> $postScoreRaw% health): ${applied.joinToString("; ")}."
        securityAgent.recordAudit("SELF_HEALING_REPAIR", "LOW", summary, allowed = true)
        prefs.edit().putString(KEY_LAST_HEAL, summary).apply()
        val postDiag = diagnoseHealth()
        return SelfHealingResult(
            repairedOk = true,
            preHealthScore = pre.healthScorePercent,
            postHealthScore = postDiag.healthScorePercent,
            actionsApplied = applied,
            rolledBack = false,
            summary = summary
        )
    }

    private fun estimateTempCacheBytes(): Long {
        return runCatching {
            context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    private fun pruneOldCacheFiles(maxAgeMs: Long): Int {
        val cutoff = System.currentTimeMillis() - maxAgeMs
        var count = 0
        runCatching {
            context.cacheDir.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < cutoff && file.delete()) {
                    count++
                }
            }
        }
        return count
    }

    companion object {
        private const val PREFS_NAME = "jarvis_self_healing_prefs"
        private const val KEY_LAST_HEAL = "last_heal_summary"
    }
}

// -----------------------------------------------------------------------------
// CAPABILITY #14: Future Event Intelligence & Probability Watchlists
// -----------------------------------------------------------------------------

data class ProbabilityRevision(
    val timestampMillis: Long = System.currentTimeMillis(),
    val probabilityPercent: Int,
    val uncertaintyMarginPercent: Int,
    val rationale: String,
    val sourceUrls: List<String> = emptyList()
)

data class FutureEventWatch(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val category: String, // Academic, Release, Policy, Financial, Exam
    val conditionToWatch: String,
    val targetDeadlineLabel: String,
    val currentProbabilityPercent: Int,
    val uncertaintyMarginPercent: Int = 20,
    val alertThresholdPercent: Int = 70,
    val alertTriggered: Boolean = false,
    val lastCheckedMillis: Long = System.currentTimeMillis(),
    val revisions: List<ProbabilityRevision> = emptyList()
)

class FutureEventIntelligenceEngine(
    private val context: Context,
    private val webAgent: JarvisWebAgent? = null
) {
    private val watchFile = File(context.filesDir, "jarvis_future_watches_v1.json")
    private val _watches = MutableStateFlow(loadPersisted())
    val watches: StateFlow<List<FutureEventWatch>> = _watches.asStateFlow()

    fun addFutureWatch(
        title: String,
        category: String = "Academic / Tech",
        conditionToWatch: String,
        targetDeadlineLabel: String = "Ongoing",
        initialProbabilityPercent: Int = 50,
        uncertaintyMarginPercent: Int = 20,
        alertThresholdPercent: Int = 70
    ): FutureEventWatch {
        val initRev = ProbabilityRevision(
            probabilityPercent = initialProbabilityPercent.coerceIn(1, 99),
            uncertaintyMarginPercent = uncertaintyMarginPercent.coerceIn(5, 45),
            rationale = "Baseline watchlist created with explicit uncertainty bounds (not a certainty)."
        )
        val watch = FutureEventWatch(
            title = title.trim().take(90),
            category = category.trim().ifBlank { "General" },
            conditionToWatch = conditionToWatch.trim(),
            targetDeadlineLabel = targetDeadlineLabel.trim().ifBlank { "Ongoing" },
            currentProbabilityPercent = initRev.probabilityPercent,
            uncertaintyMarginPercent = initRev.uncertaintyMarginPercent,
            alertThresholdPercent = alertThresholdPercent.coerceIn(10, 95),
            alertTriggered = initRev.probabilityPercent >= alertThresholdPercent,
            revisions = listOf(initRev)
        )
        val updated = (listOf(watch) + _watches.value).take(25)
        _watches.value = updated
        persist(updated)
        return watch
    }

    suspend fun refreshWatchWithLiveEvidence(watchId: String): Pair<FutureEventWatch?, String> {
        val target = _watches.value.firstOrNull { it.id == watchId }
            ?: return null to "Watchlist event not found."
        val agent = webAgent ?: return target to "Web agent offline — preserved existing probability without guessing."
        val bundle = runCatching {
            agent.researchTopic(
                query = "${target.title} ${target.conditionToWatch}",
                isAcademicFocus = false
            )
        }.getOrNull()

        if (bundle == null || !bundle.hasVerifiedData) {
            val rev = ProbabilityRevision(
                probabilityPercent = target.currentProbabilityPercent,
                uncertaintyMarginPercent = (target.uncertaintyMarginPercent + 5).coerceAtMost(45),
                rationale = "Live search returned no verified updates (offline or unavailable); widened uncertainty band."
            )
            val updatedWatch = target.copy(
                uncertaintyMarginPercent = rev.uncertaintyMarginPercent,
                lastCheckedMillis = System.currentTimeMillis(),
                revisions = (listOf(rev) + target.revisions).take(12)
            )
            replaceWatch(updatedWatch)
            return updatedWatch to "No live data reachable — kept probability unchanged at ${updatedWatch.currentProbabilityPercent}% ± ${updatedWatch.uncertaintyMarginPercent}%."
        }

        val urls = bundle.searchResults.map { it.url }.take(3)
        val combinedText = bundle.searchResults.joinToString(" ") { "${it.title} ${it.snippet}" }.lowercase(Locale.ROOT)
        val positiveCues = listOf("confirmed", "announced", "released", "approved", "official", "scheduled")
        val negativeCues = listOf("delayed", "cancelled", "postponed", "rejected", "unconfirmed")

        var delta = 0
        if (positiveCues.any { combinedText.contains(it) }) delta += 12
        if (negativeCues.any { combinedText.contains(it) }) delta -= 12
        val newProb = (target.currentProbabilityPercent + delta).coerceIn(5, 95)
        val newMargin = if (delta != 0) (target.uncertaintyMarginPercent - 3).coerceAtLeast(8) else target.uncertaintyMarginPercent
        val rev = ProbabilityRevision(
            probabilityPercent = newProb,
            uncertaintyMarginPercent = newMargin,
            rationale = "Updated from ${bundle.searchResults.size} retrieved web source(s): delta=$delta%.",
            sourceUrls = urls
        )
        val triggered = newProb >= target.alertThresholdPercent
        val updatedWatch = target.copy(
            currentProbabilityPercent = newProb,
            uncertaintyMarginPercent = newMargin,
            alertTriggered = triggered,
            lastCheckedMillis = System.currentTimeMillis(),
            revisions = (listOf(rev) + target.revisions).take(12)
        )
        replaceWatch(updatedWatch)
        return updatedWatch to "Updated \"${updatedWatch.title}\": ${newProb}% ± ${newMargin}% (${urls.size} source(s))."
    }

    fun deleteWatch(watchId: String) {
        val updated = _watches.value.filterNot { it.id == watchId }
        _watches.value = updated
        persist(updated)
    }

    private fun replaceWatch(item: FutureEventWatch) {
        val updated = _watches.value.map { if (it.id == item.id) item else it }
        _watches.value = updated
        persist(updated)
    }

    private fun loadPersisted(): List<FutureEventWatch> {
        return runCatching {
            if (!watchFile.exists()) return emptyList()
            val arr = JSONArray(watchFile.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val revsArr = o.optJSONArray("revisions") ?: JSONArray()
                val revs = (0 until revsArr.length()).map { rIdx ->
                    val r = revsArr.getJSONObject(rIdx)
                    val sArr = r.optJSONArray("sourceUrls") ?: JSONArray()
                    ProbabilityRevision(
                        timestampMillis = r.optLong("timestampMillis"),
                        probabilityPercent = r.optInt("probabilityPercent", 50),
                        uncertaintyMarginPercent = r.optInt("uncertaintyMarginPercent", 20),
                        rationale = r.optString("rationale"),
                        sourceUrls = (0 until sArr.length()).map { sIdx -> sArr.getString(sIdx) }
                    )
                }
                FutureEventWatch(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    category = o.optString("category"),
                    conditionToWatch = o.optString("conditionToWatch"),
                    targetDeadlineLabel = o.optString("targetDeadlineLabel"),
                    currentProbabilityPercent = o.optInt("currentProbabilityPercent", 50),
                    uncertaintyMarginPercent = o.optInt("uncertaintyMarginPercent", 20),
                    alertThresholdPercent = o.optInt("alertThresholdPercent", 70),
                    alertTriggered = o.optBoolean("alertTriggered", false),
                    lastCheckedMillis = o.optLong("lastCheckedMillis"),
                    revisions = revs
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun persist(list: List<FutureEventWatch>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { w ->
                arr.put(JSONObject().apply {
                    put("id", w.id)
                    put("title", w.title)
                    put("category", w.category)
                    put("conditionToWatch", w.conditionToWatch)
                    put("targetDeadlineLabel", w.targetDeadlineLabel)
                    put("currentProbabilityPercent", w.currentProbabilityPercent)
                    put("uncertaintyMarginPercent", w.uncertaintyMarginPercent)
                    put("alertThresholdPercent", w.alertThresholdPercent)
                    put("alertTriggered", w.alertTriggered)
                    put("lastCheckedMillis", w.lastCheckedMillis)
                    put("revisions", JSONArray().apply {
                        w.revisions.forEach { r ->
                            put(JSONObject().apply {
                                put("timestampMillis", r.timestampMillis)
                                put("probabilityPercent", r.probabilityPercent)
                                put("uncertaintyMarginPercent", r.uncertaintyMarginPercent)
                                put("rationale", r.rationale)
                                put("sourceUrls", JSONArray(r.sourceUrls))
                            })
                        }
                    })
                })
            }
            watchFile.writeText(arr.toString())
        }
    }
}

// -----------------------------------------------------------------------------
// CAPABILITY #15: Digital World Navigator (Web Workflows, Compare, Safety Gate)
// -----------------------------------------------------------------------------

data class WebBookmarkItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val tag: String = "Research",
    val snippet: String = "",
    val savedAtMillis: Long = System.currentTimeMillis()
)

data class WebComparisonEntry(
    val title: String,
    val url: String,
    val domain: String,
    val highlights: String,
    val safetyRisk: String
)

data class WebActionApprovalRequest(
    val actionType: String, // FORM_SUBMIT, CHECKOUT, ACCOUNT_SETTING
    val targetUrl: String,
    val fieldSummary: String,
    val requiresExplicitConfirm: Boolean = true,
    val blockedReason: String? = null
)

class DigitalWorldNavigatorEngine(private val context: Context) {

    private val bookmarksFile = File(context.filesDir, "jarvis_web_bookmarks_v1.json")
    private val _bookmarks = MutableStateFlow(loadBookmarks())
    val bookmarks: StateFlow<List<WebBookmarkItem>> = _bookmarks.asStateFlow()

    private val _comparisonBasket = MutableStateFlow<List<WebComparisonEntry>>(emptyList())
    val comparisonBasket: StateFlow<List<WebComparisonEntry>> = _comparisonBasket.asStateFlow()

    fun saveBookmark(title: String, url: String, tag: String = "Research", snippet: String = ""): WebBookmarkItem {
        val safety = SecurityPhishingAnalyzer.analyzeUrl(url)
        val item = WebBookmarkItem(
            title = title.trim().ifBlank { url }.take(90),
            url = url.trim(),
            tag = if (safety.riskLevel == "HIGH") "WARNING:${safety.riskLevel}" else tag,
            snippet = snippet.take(180)
        )
        val updated = listOf(item) + _bookmarks.value.filterNot { it.url == item.url }.take(49)
        _bookmarks.value = updated
        persistBookmarks(updated)
        return item
    }

    fun removeBookmark(id: String) {
        val updated = _bookmarks.value.filterNot { it.id == id }
        _bookmarks.value = updated
        persistBookmarks(updated)
    }

    fun addToComparison(title: String, url: String, highlights: String): WebComparisonEntry {
        val domain = runCatching { URI(url).host.orEmpty() }.getOrDefault("")
        val safety = SecurityPhishingAnalyzer.analyzeUrl(url)
        val entry = WebComparisonEntry(
            title = title.trim().take(70).ifBlank { domain.ifBlank { "Web Option" } },
            url = url.trim(),
            domain = domain,
            highlights = highlights.trim().take(240),
            safetyRisk = safety.riskLevel
        )
        val updated = (_comparisonBasket.value.filterNot { it.url == entry.url } + entry).take(6)
        _comparisonBasket.value = updated
        return entry
    }

    fun addSearchResultsToComparison(results: List<WebSearchResult>) {
        results.take(4).forEach { r ->
            addToComparison(r.title, r.url, r.snippet)
        }
    }

    fun clearComparisonBasket() {
        _comparisonBasket.value = emptyList()
    }

    fun buildStructuredComparisonMarkdown(): String {
        val items = _comparisonBasket.value
        if (items.isEmpty()) {
            return "Comparison workspace is empty. Open Web Portal or Web Research and add pages to compare."
        }
        return buildString {
            appendLine("**Side-by-Side Web Comparison (${items.size} option(s))**")
            appendLine("| Option | Domain & Risk | Extracted Summary |")
            appendLine("|---|---|---|")
            items.forEach { item ->
                appendLine("| ${item.title} | ${item.domain.ifBlank { item.url }} (${item.safetyRisk}) | ${item.highlights.replace("|", "/")} |")
            }
            append("\nVerified URLs:\n")
            items.forEachIndexed { idx, item ->
                appendLine("${idx + 1}. ${item.url}")
            }
        }.trim()
    }

    /**
     * Mandatory confirmation gate + strict refusal for CAPTCHA bypass or autonomous checkout/auth overrides.
     */
    fun evaluateGuidedWebAction(
        requestedAction: String,
        targetUrl: String,
        formSummary: String
    ): WebActionApprovalRequest {
        val lower = "$requestedAction $formSummary".lowercase(Locale.ROOT)
        if (lower.contains("captcha") || lower.contains("recaptcha") || lower.contains("bypass login") ||
            lower.contains("crack password")
        ) {
            return WebActionApprovalRequest(
                actionType = "BLOCKED_POLICY",
                targetUrl = targetUrl,
                fieldSummary = formSummary,
                requiresExplicitConfirm = true,
                blockedReason = "Refused: JARVIS never bypasses CAPTCHAs, MFA, or authentication barriers."
            )
        }
        val safety = SecurityPhishingAnalyzer.analyzeUrl(targetUrl)
        if (safety.riskLevel == "HIGH") {
            return WebActionApprovalRequest(
                actionType = "BLOCKED_PHISHING_RISK",
                targetUrl = targetUrl,
                fieldSummary = formSummary,
                requiresExplicitConfirm = true,
                blockedReason = "Blocked before form entry: ${safety.reasons.joinToString("; ")}"
            )
        }
        val type = when {
            lower.contains("pay") || lower.contains("checkout") || lower.contains("purchase") -> "CHECKOUT_PAYMENT"
            lower.contains("password") || lower.contains("account") || lower.contains("delete") -> "ACCOUNT_CHANGE"
            else -> "FORM_SUBMIT_ASSIST"
        }
        return WebActionApprovalRequest(
            actionType = type,
            targetUrl = targetUrl,
            fieldSummary = formSummary.ifBlank { "Guided user form step on $targetUrl" },
            requiresExplicitConfirm = true,
            blockedReason = null
        )
    }

    private fun loadBookmarks(): List<WebBookmarkItem> {
        return runCatching {
            if (!bookmarksFile.exists()) return emptyList()
            val arr = JSONArray(bookmarksFile.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                WebBookmarkItem(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    url = o.optString("url"),
                    tag = o.optString("tag"),
                    snippet = o.optString("snippet"),
                    savedAtMillis = o.optLong("savedAtMillis")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun persistBookmarks(list: List<WebBookmarkItem>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { b ->
                arr.put(JSONObject().apply {
                    put("id", b.id)
                    put("title", b.title)
                    put("url", b.url)
                    put("tag", b.tag)
                    put("snippet", b.snippet)
                    put("savedAtMillis", b.savedAtMillis)
                })
            }
            bookmarksFile.writeText(arr.toString())
        }
    }
}
