package com.example.intelligence

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import com.example.hardware.JarvisBackgroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * System 20: Resource Intelligence & API Cost Metering.
 * Tracks device CPU/memory pressure, storage, battery/charging/saver, network traffic,
 * AI model invocation counts & estimated token cost, and recommends optimal model routing
 * without silently deleting user data or killing user processes.
 */
data class ResourceSnapshot(
    val usedRamMb: Long,
    val totalRamMb: Long,
    val freeStorageMb: Long,
    val totalStorageMb: Long,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val networkRxKb: Long,
    val networkTxKb: Long,
    val isOnline: Boolean,
    val totalAiCalls: Int,
    val estimatedTokensTotal: Long,
    val estimatedCostUsd: Double,
    val recommendedTier: String,
    val recommendationReason: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class AiUsageMeterEntry(
    val modelOrBrain: String,
    val callCount: Int,
    val estimatedTokens: Long,
    val estimatedCostUsd: Double
)

class ResourceIntelligenceEngine(private val context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _usageLedger = MutableStateFlow(loadUsage())
    val usageLedger: StateFlow<List<AiUsageMeterEntry>> = _usageLedger.asStateFlow()

    private val _latestSnapshot = MutableStateFlow<ResourceSnapshot?>(null)
    val latestSnapshot: StateFlow<ResourceSnapshot?> = _latestSnapshot.asStateFlow()

    fun recordAiCall(modelOrBrain: String, inputChars: Int, outputChars: Int) {
        val estTokens = ((inputChars + outputChars) / 4L).coerceAtLeast(25L)
        val unitCostPer1k = when {
            modelOrBrain.contains("openrouter", true) -> 0.0025
            modelOrBrain.contains("groq", true) -> 0.0004
            modelOrBrain.contains("cohere", true) -> 0.0005
            modelOrBrain.contains("tavily", true) || modelOrBrain.contains("serper", true) -> 0.0010
            modelOrBrain.contains("local", true) || modelOrBrain.contains("offline", true) -> 0.0
            else -> 0.0008
        }
        val addedCost = (estTokens / 1000.0) * unitCostPer1k

        val current = _usageLedger.value.toMutableList()
        val idx = current.indexOfFirst { it.modelOrBrain.equals(modelOrBrain, ignoreCase = true) }
        if (idx >= 0) {
            val prev = current[idx]
            current[idx] = prev.copy(
                callCount = prev.callCount + 1,
                estimatedTokens = prev.estimatedTokens + estTokens,
                estimatedCostUsd = prev.estimatedCostUsd + addedCost
            )
        } else {
            current.add(AiUsageMeterEntry(modelOrBrain, 1, estTokens, addedCost))
        }
        _usageLedger.value = current
        persistUsage(current)
    }

    fun sampleResources(isOnline: Boolean): ResourceSnapshot {
        val am = runCatching { context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager }.getOrNull()
        val memInfo = ActivityManager.MemoryInfo()
        runCatching { am?.getMemoryInfo(memInfo) }
        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(
            Runtime.getRuntime().maxMemory() / (1024L * 1024L)
        )
        val availRamMb = memInfo.availMem / (1024L * 1024L)
        val usedRamMb = if (memInfo.totalMem > 0L) (totalRamMb - availRamMb).coerceAtLeast(0L) else {
            (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024L * 1024L)
        }

        val dataDir = runCatching { Environment.getDataDirectory() }.getOrElse { context.filesDir }
        val stat = StatFs(dataDir.path)
        val totalStorageMb = stat.totalBytes / (1024L * 1024L)
        val freeStorageMb = stat.availableBytes / (1024L * 1024L)

        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val batteryPct = if (level >= 0) ((level * 100) / scale).coerceIn(0, 100) else 80
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val rxKb = TrafficStats.getTotalRxBytes().coerceAtLeast(0L) / 1024L
        val txKb = TrafficStats.getTotalTxBytes().coerceAtLeast(0L) / 1024L

        val calls = _usageLedger.value.sumOf { it.callCount }
        val tokens = _usageLedger.value.sumOf { it.estimatedTokens }
        val cost = _usageLedger.value.sumOf { it.estimatedCostUsd }

        val (tier, reason) = decideOptimalRoute(
            isOnline = isOnline,
            batteryPct = batteryPct,
            isCharging = isCharging,
            lowMemory = memInfo.lowMemory,
            freeStorageMb = freeStorageMb
        )
        val snap = ResourceSnapshot(
            usedRamMb = usedRamMb,
            totalRamMb = totalRamMb,
            freeStorageMb = freeStorageMb,
            totalStorageMb = totalStorageMb,
            batteryPercent = batteryPct,
            isCharging = isCharging,
            networkRxKb = rxKb,
            networkTxKb = txKb,
            isOnline = isOnline,
            totalAiCalls = calls,
            estimatedTokensTotal = tokens,
            estimatedCostUsd = cost,
            recommendedTier = tier,
            recommendationReason = reason
        )
        _latestSnapshot.value = snap
        return snap
    }

    fun decideOptimalRoute(
        isOnline: Boolean,
        batteryPct: Int,
        isCharging: Boolean,
        lowMemory: Boolean,
        freeStorageMb: Long
    ): Pair<String, String> {
        return when {
            !isOnline -> "LOCAL_OFFLINE" to "Device offline — routing to offline brain & queued sync."
            batteryPct <= 15 && !isCharging -> "GROQ_LITE_SAVER" to "Battery critical ($batteryPct%) — conserving power with fast lightweight model."
            lowMemory -> "EDGE_STREAM_LIGHT" to "RAM pressure detected — using minimal-overhead cloud inference."
            freeStorageMb < 500L -> "LOW_DISK_CONSERVE" to "Storage tight (${freeStorageMb} MB free) — skipping heavy local cache writes."
            else -> "MULTI_BRAIN_AUTO" to "Resources healthy (Battery $batteryPct%, ${freeStorageMb} MB free) — full multi-brain routing available."
        }
    }

    companion object {
        private const val PREFS_NAME = "jarvis_resource_meter_store"
        private const val KEY_USAGE = "ai_usage_ledger_json"
    }

    private fun persistUsage(list: List<AiUsageMeterEntry>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { e ->
                arr.put(JSONObject().apply {
                    put("modelOrBrain", e.modelOrBrain)
                    put("callCount", e.callCount)
                    put("estimatedTokens", e.estimatedTokens)
                    put("estimatedCostUsd", e.estimatedCostUsd)
                })
            }
            prefs.edit().putString(KEY_USAGE, arr.toString()).apply()
        }
    }

    private fun loadUsage(): List<AiUsageMeterEntry> {
        val raw = prefs.getString(KEY_USAGE, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                AiUsageMeterEntry(
                    modelOrBrain = o.optString("modelOrBrain"),
                    callCount = o.optInt("callCount", 0),
                    estimatedTokens = o.optLong("estimatedTokens", 0L),
                    estimatedCostUsd = o.optDouble("estimatedCostUsd", 0.0)
                )
            }
        }.getOrDefault(emptyList())
    }
}

/**
 * Systems 16 & 17: Extended Security & System Diagnostics Inspector.
 * - System 16: Deep Android + Companion PC + Services + Storage + Repair recommendations
 * - System 17: Suspicious File/Extension Inspector, Play-compliant App Permission Audit,
 *   Login/Account Anomaly Recording, and Non-destructive Investigation Reports
 */
data class SecurityThreatFinding(
    val id: String = UUID.randomUUID().toString(),
    val category: String, // FILE_RISK, PERMISSION_AUDIT, LOGIN_ANOMALY, SCAM_PHISHING
    val severity: String, // LOW, MEDIUM, HIGH
    val subject: String,
    val detail: String,
    val recommendedAction: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

class SecurityIntelligenceInspector(
    private val context: Context,
    private val securityAgent: SecurityAgent
) {
    private val _findings = MutableStateFlow<List<SecurityThreatFinding>>(emptyList())
    val findings: StateFlow<List<SecurityThreatFinding>> = _findings.asStateFlow()

    fun inspectSuspiciousFile(fileName: String, sizeBytes: Long, sourceLabel: String): SecurityThreatFinding? {
        val lower = fileName.lowercase(Locale.ROOT)
        val hasDoubleExtension = Regex("\\.(pdf|jpg|png|docx|txt)\\.(apk|exe|bat|sh|scr|vbs|js)$").containsMatchIn(lower)
        val isExecutablePayload = listOf(".apk", ".exe", ".bat", ".cmd", ".scr", ".ps1", ".sh").any { lower.endsWith(it) }

        if (!hasDoubleExtension && !isExecutablePayload) return null

        val severity = if (hasDoubleExtension) "HIGH" else "MEDIUM"
        val finding = SecurityThreatFinding(
            category = "FILE_RISK",
            severity = severity,
            subject = fileName,
            detail = if (hasDoubleExtension) {
                "Masquerading double-extension file detected from $sourceLabel (${sizeBytes} bytes)."
            } else {
                "Executable/script file detected from $sourceLabel ($fileName). Verify sender authenticity before opening."
            },
            recommendedAction = "Keep unexecuted and confirm with user before removal."
        )
        addFinding(finding)
        securityAgent.recordAudit("FILE_INSPECTION", severity, "${finding.subject}: ${finding.detail}", allowed = true)
        return finding
    }

    fun analyzeUrlSafety(url: String): UrlSafetyAssessment {
        val assessment = SecurityPhishingAnalyzer.analyzeUrl(url)
        if (assessment.riskLevel != "LOW") {
            val finding = SecurityThreatFinding(
                category = "SCAM_PHISHING",
                severity = assessment.riskLevel,
                subject = url.take(100),
                detail = assessment.reasons.joinToString("; "),
                recommendedAction = assessment.recommendation
            )
            addFinding(finding)
            securityAgent.recordAudit(
                category = "URL_SAFETY_CHECK",
                severity = assessment.riskLevel,
                summary = "${url.take(80)} -> ${assessment.reasons.joinToString("; ")}",
                allowed = true
            )
        }
        return assessment
    }

    /**
     * Play-policy compliant: Inspects apps resolved through standard launcher intent queries (never QUERY_ALL_PACKAGES).
     */
    fun auditDiscoveredAppPermissions(discoveredPackages: List<InstalledAppInfo>): List<SecurityThreatFinding> {
        val pm = context.packageManager
        val riskyPerms = setOf(
            "android.permission.READ_SMS",
            "android.permission.RECEIVE_SMS",
            "android.permission.SYSTEM_ALERT_WINDOW",
            "android.permission.REQUEST_INSTALL_PACKAGES"
        )
        val found = mutableListOf<SecurityThreatFinding>()
        discoveredPackages.take(25).forEach { app ->
            if (app.packageName == context.packageName) return@forEach
            val pkgInfo = runCatching {
                pm.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
            }.getOrNull() ?: return@forEach
            val requested = pkgInfo.requestedPermissions?.toSet().orEmpty()
            val hits = requested.intersect(riskyPerms)
            if (hits.size >= 2) {
                val item = SecurityThreatFinding(
                    category = "PERMISSION_AUDIT",
                    severity = "MEDIUM",
                    subject = "${app.label} (${app.packageName})",
                    detail = "Requests multiple high-privilege permissions: ${hits.joinToString { it.substringAfterLast('.') }}.",
                    recommendedAction = "Review app permissions in Android Settings if unfamiliar."
                )
                found.add(item)
                addFinding(item)
            }
        }
        return found
    }

    fun recordLoginOrSessionAnomaly(accountHint: String, detail: String, severity: String = "HIGH"): SecurityThreatFinding {
        val finding = SecurityThreatFinding(
            category = "LOGIN_ANOMALY",
            severity = severity,
            subject = accountHint.ifBlank { "Account Session" },
            detail = securityAgent.redactSecrets(detail),
            recommendedAction = "Verify active sessions and rotate credentials via official provider if unrecognized."
        )
        addFinding(finding)
        securityAgent.recordAudit("LOGIN_ANOMALY", severity, "${finding.subject}: ${finding.detail}", allowed = true)
        return finding
    }

    fun runDeepSystemDiagnosticsReport(
        resourceSnap: ResourceSnapshot,
        pcCompanionSummary: String,
        failedExecSummary: String,
        workflowCount: Int,
        offlineQueueCount: Int
    ): String = buildString {
        val bgActive = JarvisBackgroundService.isServiceRunning
        append("**System 16 Root-Cause Diagnostics Report**\n")
        append("• Android Service: ${if (bgActive) "Running Persistent Foreground Engine" else "Standby (WorkManager Watchdog Armed)"}\n")
        append("• Device RAM: ${resourceSnap.usedRamMb}/${resourceSnap.totalRamMb} MB | Storage Free: ${resourceSnap.freeStorageMb} MB | Battery: ${resourceSnap.batteryPercent}%${if (resourceSnap.isCharging) " (Charging)" else ""}\n")
        append("• Companion / PC Status: $pcCompanionSummary\n")
        append("• Background Automations: $workflowCount workflow(s) configured | $offlineQueueCount queued offline op(s)\n")
        append("• Recent Execution / Root Cause Check: $failedExecSummary\n")
        append("• Security Posture: ${securityAgent.buildAuditSummary()}\n")
        val advice = buildList {
            if (resourceSnap.freeStorageMb < 1000L) add("Review large files/duplicates in Files tab (approval required before cleanup)")
            if (!resourceSnap.isOnline && offlineQueueCount > 0) add("Offline queue holds $offlineQueueCount task(s) — auto-sync will fire when internet returns")
            if (resourceSnap.batteryPercent <= 20 && !resourceSnap.isCharging) add("Low battery — routing shifted toward power-saving tier")
        }
        if (advice.isNotEmpty()) {
            append("• Recommended Fixes: ${advice.joinToString("; ")}")
        }
    }

    private fun addFinding(f: SecurityThreatFinding) {
        val updated = (listOf(f) + _findings.value.filterNot { it.subject == f.subject && it.category == f.category }).take(30)
        _findings.value = updated
    }
}
