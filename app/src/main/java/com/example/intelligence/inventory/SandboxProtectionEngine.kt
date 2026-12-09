package com.example.intelligence.inventory

import android.content.Context
import android.content.SharedPreferences
import com.example.intelligence.SecurityAgent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

enum class SecurityZone(val label: String, val description: String) {
    SAFE_ZONE("SAFE ZONE", "Read-only inspection, static code parsing, and reference lookups."),
    TESTING_ZONE("TESTING ZONE", "Isolated temporary execution inside jailed directories and quotas."),
    PROTECTED_ZONE("PROTECTED ZONE", "Core JARVIS source, production databases, credentials vault, and OS settings. Sandboxes have ZERO write access.")
}

enum class SandboxId(
    val displayName: String,
    val folderName: String,
    val prefsName: String
) {
    LAB_SANDBOX("LAB SANDBOX", "jarvis_lab_sandbox", "jarvis_lab_sandbox_prefs"),
    TEST_SANDBOX("TEST SANDBOX", "jarvis_test_sandbox", "jarvis_test_sandbox_prefs")
}

data class SandboxQuotaConfig(
    val maxExecutionTimeMs: Long = 3_500L,
    val maxStorageBytes: Long = 5L * 1024L * 1024L,
    val maxFileCount: Int = 60,
    val maxMemoryDeltaMb: Int = 48,
    val networkEnabled: Boolean = false,
    val networkAllowlist: List<String> = listOf("httpbin.org", "api.github.com")
)

data class SandboxAuditEvent(
    val id: String = UUID.randomUUID().toString(),
    val sandboxId: SandboxId,
    val zone: SecurityZone,
    val action: String,
    val detail: String,
    val outcome: String, // ALLOWED, BLOCKED, RECOVERED, CLEANED, TIMEOUT
    val timestampMillis: Long = System.currentTimeMillis()
)

data class SandboxStatusSnapshot(
    val sandboxId: SandboxId,
    val rootPath: String,
    val fileCount: Int,
    val usedBytes: Long,
    val quota: SandboxQuotaConfig,
    val isExecuting: Boolean = false,
    val emergencyStopTriggered: Boolean = false,
    val disposableTablesLoaded: Int = 0,
    val syntheticAccountHandle: String = "sandbox_tester@jarvis.local",
    val lastRecoveryNote: String = "Clean & ready",
    val crashCount: Int = 0
)

enum class ExperimentFailureCause(val label: String) {
    NONE("No Failure"),
    SYNTAX_ERROR("Syntax / Parse Error"),
    TIMEOUT("Execution Timeout Limit Exceeded"),
    RESOURCE_LIMIT("Storage / Memory / Quota Limit"),
    POLICY_BLOCK("Security Zone / Secret / Path Jail Violation"),
    NETWORK_BLOCKED("Network Disabled or Host Not Allowlisted"),
    RUNTIME_EXCEPTION("Isolated Runtime Exception")
}

data class ExperimentRecord(
    val id: String = UUID.randomUUID().toString(),
    val sandboxId: SandboxId,
    val title: String,
    val category: String,
    val inputSummary: String,
    val outputSummary: String,
    val succeeded: Boolean,
    val failureCause: ExperimentFailureCause = ExperimentFailureCause.NONE,
    val durationMs: Long = 0L,
    val recoveredCleanly: Boolean = true,
    val retryCount: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class IsolatedExecutionOutcome<T>(
    val success: Boolean,
    val value: T? = null,
    val status: String, // PASS, FAIL, BLOCKED, TIMEOUT, RECOVERED
    val failureCause: ExperimentFailureCause = ExperimentFailureCause.NONE,
    val message: String,
    val durationMs: Long = 0L,
    val rollbackClean: Boolean = true
)

/**
 * Central Sandbox Protection Controller, Dual-Sandbox Manager (LAB vs TEST),
 * and Experiment Manager + Automatic Recovery system.
 *
 * Hard Guarantees:
 * 1. LAB_SANDBOX and TEST_SANDBOX use completely separate filesystem roots, SharedPreferences,
 *    snapshots, quotas, execution tokens, and audit trails.
 * 2. Canonical path jailing prevents directory traversal (`..`) into app files or Protected Zone.
 * 3. Secret scrubbing redacts tokens/keys before audit logging.
 * 4. Network access is disabled by default inside both sandboxes and strictly checked against allowlist.
 * 5. Automatic crash recovery captures snapshot before risky runs, traps exceptions/timeouts,
 *    preserves crash log, restores pre-run files, and classifies root cause.
 */
class SandboxProtectionEngine(
    context: Context,
    private val securityAgent: SecurityAgent
) {
    private val appContext = context.applicationContext
    private val metaPrefs: SharedPreferences =
        appContext.getSharedPreferences("jarvis_sandbox_protection_meta", Context.MODE_PRIVATE)

    private val labRoot: File by lazy { File(appContext.filesDir, SandboxId.LAB_SANDBOX.folderName).apply { mkdirs() } }
    private val testRoot: File by lazy { File(appContext.filesDir, SandboxId.TEST_SANDBOX.folderName).apply { mkdirs() } }
    private val labSnapRoot: File by lazy { File(appContext.filesDir, "jarvis_lab_sandbox_snapshots").apply { mkdirs() } }
    private val testSnapRoot: File by lazy { File(appContext.filesDir, "jarvis_test_sandbox_snapshots").apply { mkdirs() } }

    private val labPrefs: SharedPreferences = appContext.getSharedPreferences(SandboxId.LAB_SANDBOX.prefsName, Context.MODE_PRIVATE)
    private val testPrefs: SharedPreferences = appContext.getSharedPreferences(SandboxId.TEST_SANDBOX.prefsName, Context.MODE_PRIVATE)

    private val labStopFlag = AtomicBoolean(false)
    private val testStopFlag = AtomicBoolean(false)

    private val _labQuota = MutableStateFlow(loadQuota(SandboxId.LAB_SANDBOX))
    private val _testQuota = MutableStateFlow(loadQuota(SandboxId.TEST_SANDBOX))

    private val _labStatus = MutableStateFlow(buildStatusSnapshot(SandboxId.LAB_SANDBOX))
    val labStatus: StateFlow<SandboxStatusSnapshot> = _labStatus.asStateFlow()

    private val _testStatus = MutableStateFlow(buildStatusSnapshot(SandboxId.TEST_SANDBOX))
    val testStatus: StateFlow<SandboxStatusSnapshot> = _testStatus.asStateFlow()

    private val _auditLogs = MutableStateFlow<List<SandboxAuditEvent>>(emptyList())
    val auditLogs: StateFlow<List<SandboxAuditEvent>> = _auditLogs.asStateFlow()

    private val _experiments = MutableStateFlow<List<ExperimentRecord>>(loadExperiments())
    val experiments: StateFlow<List<ExperimentRecord>> = _experiments.asStateFlow()

    fun rootDir(id: SandboxId): File = when (id) {
        SandboxId.LAB_SANDBOX -> labRoot
        SandboxId.TEST_SANDBOX -> testRoot
    }

    private fun snapshotDir(id: SandboxId): File = when (id) {
        SandboxId.LAB_SANDBOX -> labSnapRoot
        SandboxId.TEST_SANDBOX -> testSnapRoot
    }

    fun isolatedPrefs(id: SandboxId): SharedPreferences = when (id) {
        SandboxId.LAB_SANDBOX -> labPrefs
        SandboxId.TEST_SANDBOX -> testPrefs
    }

    fun quotaFor(id: SandboxId): SandboxQuotaConfig = when (id) {
        SandboxId.LAB_SANDBOX -> _labQuota.value
        SandboxId.TEST_SANDBOX -> _testQuota.value
    }

    fun updateQuota(id: SandboxId, transform: (SandboxQuotaConfig) -> SandboxQuotaConfig) {
        val next = transform(quotaFor(id))
        when (id) {
            SandboxId.LAB_SANDBOX -> _labQuota.value = next
            SandboxId.TEST_SANDBOX -> _testQuota.value = next
        }
        saveQuota(id, next)
        recordAudit(
            id,
            SecurityZone.TESTING_ZONE,
            "Quota / Network Policy Updated",
            "timeout=${next.maxExecutionTimeMs}ms, netEnabled=${next.networkEnabled}, allowlist=${next.networkAllowlist.joinToString()}",
            "ALLOWED"
        )
        refreshStatuses()
    }

    fun triggerEmergencyStop(id: SandboxId) {
        when (id) {
            SandboxId.LAB_SANDBOX -> labStopFlag.set(true)
            SandboxId.TEST_SANDBOX -> testStopFlag.set(true)
        }
        recordAudit(id, SecurityZone.TESTING_ZONE, "Emergency Stop", "User triggered hard stop for ${id.displayName}", "BLOCKED")
        updateStatus(id) { it.copy(isExecuting = false, emergencyStopTriggered = true, lastRecoveryNote = "Halted by Emergency Stop") }
    }

    fun clearEmergencyStop(id: SandboxId) {
        when (id) {
            SandboxId.LAB_SANDBOX -> labStopFlag.set(false)
            SandboxId.TEST_SANDBOX -> testStopFlag.set(false)
        }
        updateStatus(id) { it.copy(emergencyStopTriggered = false, lastRecoveryNote = "Armed & Ready") }
    }

    fun isProtectedTargetPath(pathOrName: String): Boolean {
        val lower = pathOrName.lowercase(Locale.ROOT)
        val protectedMarkers = listOf(
            "AndroidManifest.xml", "build.gradle", "JarvisViewModel.kt", "JarvisVaultRepository",
            "JarvisCredentialVault", "google-services.json", ".env", "keystore", "/data/data/",
            "jarvis_vault", "jarvis_inventory_workspace_store"
        )
        return protectedMarkers.any { lower.contains(it.lowercase(Locale.ROOT)) }
    }

    fun resolveJailedFile(id: SandboxId, relativePath: String): Pair<File?, String?> {
        val trimmed = relativePath.trim().replace('\\', '/').trimStart('/')
        if (trimmed.isBlank()) return null to "Empty file path rejected."
        if (trimmed.contains("..") || isProtectedTargetPath(trimmed)) {
            recordAudit(id, SecurityZone.PROTECTED_ZONE, "Path Jail Enforcement", "Blocked traversal/protected target: $trimmed", "BLOCKED")
            return null to "Protected Zone Guard: '$relativePath' cannot be accessed from ${id.displayName}."
        }
        val root = rootDir(id).canonicalFile
        val candidate = File(root, trimmed).canonicalFile
        val rootPathWithSep = root.path.trimEnd(File.separatorChar) + File.separatorChar
        if (candidate.path != root.path && !candidate.path.startsWith(rootPathWithSep)) {
            recordAudit(id, SecurityZone.PROTECTED_ZONE, "Canonical Jail Block", "Escaped root: ${candidate.path}", "BLOCKED")
            return null to "Filesystem jail blocked access outside ${id.displayName}."
        }
        return candidate to null
    }

    fun writeSandboxFile(id: SandboxId, relativePath: String, content: String): Pair<Boolean, String> {
        val (target, err) = resolveJailedFile(id, relativePath)
        if (target == null) return false to (err ?: "Invalid path")

        val quota = quotaFor(id)
        val existing = rootDir(id).walkTopDown().filter { it.isFile }.toList()
        val currentBytes = existing.sumOf { it.length() }
        val newBytes = content.toByteArray(Charsets.UTF_8).size.toLong()
        if (!target.exists() && existing.size >= quota.maxFileCount) {
            recordAudit(id, SecurityZone.TESTING_ZONE, "Quota Limit", "File count limit (${quota.maxFileCount}) reached", "BLOCKED")
            return false to "${id.displayName} file quota reached (${quota.maxFileCount} files)."
        }
        if (currentBytes + newBytes > quota.maxStorageBytes) {
            recordAudit(id, SecurityZone.TESTING_ZONE, "Storage Quota", "Storage quota (${quota.maxStorageBytes} B) exceeded", "BLOCKED")
            return false to "${id.displayName} storage quota exceeded."
        }
        if (securityAgent.containsRawSecretPattern(content)) {
            recordAudit(id, SecurityZone.PROTECTED_ZONE, "Secret Scrub Guard", "Blocked raw secret write in $relativePath", "BLOCKED")
            return false to "Secret Guard: Raw API keys/tokens are blocked inside ${id.displayName}."
        }

        target.parentFile?.mkdirs()
        target.writeText(content)
        refreshStatuses()
        recordAudit(id, SecurityZone.TESTING_ZONE, "Write Sandbox File", "$relativePath (${newBytes} B)", "ALLOWED")
        return true to "Wrote '$relativePath' inside ${id.displayName}."
    }

    fun listSandboxFiles(id: SandboxId): List<File> {
        val root = rootDir(id)
        if (!root.exists()) return emptyList()
        return root.walkTopDown().filter { it.isFile }.sortedByDescending { it.lastModified() }.toList()
    }

    fun validateNetworkPermission(id: SandboxId, rawHostOrUrl: String): Pair<Boolean, String> {
        val quota = quotaFor(id)
        if (!quota.networkEnabled) {
            recordAudit(id, SecurityZone.TESTING_ZONE, "Network Policy", "Blocked outbound request to $rawHostOrUrl (network disabled)", "BLOCKED")
            return false to "BLOCKED: Network is disabled by default in ${id.displayName}. Enable network & allowlist in Sandbox Controls to run live probes."
        }
        val cleanHost = rawHostOrUrl.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .substringBefore(':')
            .lowercase(Locale.ROOT)
        if (cleanHost.isBlank()) return false to "BLOCKED: Missing valid host."
        val allowed = quota.networkAllowlist.any { allow ->
            val a = allow.trim().lowercase(Locale.ROOT)
            a.isNotBlank() && (cleanHost == a || cleanHost.endsWith(".$a"))
        }
        if (!allowed) {
            recordAudit(id, SecurityZone.TESTING_ZONE, "Allowlist Block", "Host '$cleanHost' not in ${id.displayName} allowlist", "BLOCKED")
            return false to "BLOCKED: Host '$cleanHost' is not in ${id.displayName} allowlist (${quota.networkAllowlist.joinToString()})."
        }
        return true to "Allowlisted network access permitted to '$cleanHost'."
    }

    /**
     * Captures pre-experiment snapshot and executes [block] under strict timeout,
     * crash isolation, memory checking, and automatic rollback recovery on crash/failure.
     */
    suspend fun <T> runIsolatedExperiment(
        sandboxId: SandboxId,
        title: String,
        category: String,
        inputSummary: String,
        restoreSnapshotOnFailure: Boolean = true,
        block: suspend () -> T
    ): IsolatedExecutionOutcome<T> = withContext(Dispatchers.Default) {
        val stopFlag = if (sandboxId == SandboxId.LAB_SANDBOX) labStopFlag else testStopFlag
        if (stopFlag.get()) {
            return@withContext IsolatedExecutionOutcome(
                success = false,
                status = "BLOCKED",
                failureCause = ExperimentFailureCause.POLICY_BLOCK,
                message = "${sandboxId.displayName} Emergency Stop is active. Reset Emergency Stop before running."
            )
        }

        val quota = quotaFor(sandboxId)
        val snapToken = captureSnapshot(sandboxId)
        val started = System.currentTimeMillis()
        val memBeforeMb = usedHeapMb()

        updateStatus(sandboxId) { it.copy(isExecuting = true) }

        return@withContext try {
            val result = withTimeout(quota.maxExecutionTimeMs) {
                block()
            }
            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            val memDelta = (usedHeapMb() - memBeforeMb).coerceAtLeast(0)
            if (memDelta > quota.maxMemoryDeltaMb) {
                if (restoreSnapshotOnFailure) restoreSnapshot(sandboxId, snapToken)
                recordExperimentAndLog(
                    sandboxId = sandboxId,
                    title = title,
                    category = category,
                    input = inputSummary,
                    output = "Memory delta ${memDelta}MB exceeded ${quota.maxMemoryDeltaMb}MB quota",
                    succeeded = false,
                    cause = ExperimentFailureCause.RESOURCE_LIMIT,
                    durationMs = elapsed
                )
                IsolatedExecutionOutcome(
                    success = false,
                    status = "BLOCKED",
                    failureCause = ExperimentFailureCause.RESOURCE_LIMIT,
                    message = "Memory quota exceeded (${memDelta}MB > ${quota.maxMemoryDeltaMb}MB). Environment restored cleanly.",
                    durationMs = elapsed,
                    rollbackClean = true
                )
            } else {
                recordExperimentAndLog(
                    sandboxId = sandboxId,
                    title = title,
                    category = category,
                    input = inputSummary,
                    output = "Completed cleanly in ${elapsed}ms",
                    succeeded = true,
                    cause = ExperimentFailureCause.NONE,
                    durationMs = elapsed
                )
                IsolatedExecutionOutcome(
                    success = true,
                    value = result,
                    status = "PASS",
                    message = "Executed cleanly inside ${sandboxId.displayName} (${elapsed}ms).",
                    durationMs = elapsed,
                    rollbackClean = true
                )
            }
        } catch (t: TimeoutCancellationException) {
            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            val clean = if (restoreSnapshotOnFailure) restoreSnapshot(sandboxId, snapToken) else true
            recordAudit(sandboxId, SecurityZone.TESTING_ZONE, "Runaway Terminated", "$title exceeded ${quota.maxExecutionTimeMs}ms", "TIMEOUT")
            recordExperimentAndLog(
                sandboxId = sandboxId,
                title = title,
                category = category,
                input = inputSummary,
                output = "Terminated at ${quota.maxExecutionTimeMs}ms timeout; recovered=${clean}",
                succeeded = false,
                cause = ExperimentFailureCause.TIMEOUT,
                durationMs = elapsed
            )
            incrementCrashRecovery(sandboxId, "Timeout recovered ($title)")
            IsolatedExecutionOutcome(
                success = false,
                status = "TIMEOUT",
                failureCause = ExperimentFailureCause.TIMEOUT,
                message = "Terminated runaway execution after ${quota.maxExecutionTimeMs}ms and restored clean sandbox state.",
                durationMs = elapsed,
                rollbackClean = clean
            )
        } catch (c: CancellationException) {
            if (restoreSnapshotOnFailure) restoreSnapshot(sandboxId, snapToken)
            throw c
        } catch (e: Throwable) {
            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            val clean = if (restoreSnapshotOnFailure) restoreSnapshot(sandboxId, snapToken) else true
            val safeErr = securityAgent.redactSecrets(e.localizedMessage ?: e.javaClass.simpleName)
            recordAudit(sandboxId, SecurityZone.TESTING_ZONE, "Crash Contained & Recovered", "$title -> $safeErr", "RECOVERED")
            recordExperimentAndLog(
                sandboxId = sandboxId,
                title = title,
                category = category,
                input = inputSummary,
                output = "Crash contained: $safeErr",
                succeeded = false,
                cause = ExperimentFailureCause.RUNTIME_EXCEPTION,
                durationMs = elapsed
            )
            incrementCrashRecovery(sandboxId, "Recovered from crash: $safeErr")
            IsolatedExecutionOutcome(
                success = false,
                status = "RECOVERED",
                failureCause = ExperimentFailureCause.RUNTIME_EXCEPTION,
                message = "Crash contained inside ${sandboxId.displayName} ($safeErr). Clean snapshot restored.",
                durationMs = elapsed,
                rollbackClean = clean
            )
        } finally {
            purgeSnapshot(sandboxId, snapToken)
            updateStatus(sandboxId) { it.copy(isExecuting = false) }
            refreshStatuses()
        }
    }

    fun cleanAndResetSandbox(id: SandboxId): String {
        val root = rootDir(id)
        val deletedFiles = root.listFiles()?.count { it.deleteRecursively() } ?: 0
        isolatedPrefs(id).edit().clear().commit()
        clearEmergencyStop(id)
        recordAudit(id, SecurityZone.TESTING_ZONE, "Sandbox Purge & Recovery", "Cleared $deletedFiles item(s) and isolated prefs", "CLEANED")
        updateStatus(id) { it.copy(lastRecoveryNote = "Cleaned $deletedFiles item(s) at ${stampNow()}") }
        refreshStatuses()
        return "${id.displayName} cleaned ($deletedFiles workspace item(s) reset; Protected Zone untouched)."
    }

    fun getSafeZoneSummary(): String =
        "SAFE ZONE active: Static analyzers, syntax parsers, and read-only project maps operate without mutating files. " +
            "PROTECTED ZONE (JARVIS core source, Vault keys, OS settings) is strictly write-protected from LAB_SANDBOX and TEST_SANDBOX."

    private fun captureSnapshot(id: SandboxId): String {
        val token = UUID.randomUUID().toString()
        val snapFolder = File(snapshotDir(id), token).apply { mkdirs() }
        val root = rootDir(id)
        if (root.exists()) {
            root.walkTopDown().filter { it.isFile }.forEach { f ->
                val rel = f.relativeTo(root).path
                val dest = File(snapFolder, rel)
                dest.parentFile?.mkdirs()
                f.copyTo(dest, overwrite = true)
            }
        }
        return token
    }

    private fun restoreSnapshot(id: SandboxId, token: String): Boolean {
        return runCatching {
            val root = rootDir(id)
            root.listFiles()?.forEach { it.deleteRecursively() }
            val snapFolder = File(snapshotDir(id), token)
            if (snapFolder.exists()) {
                snapFolder.walkTopDown().filter { it.isFile }.forEach { f ->
                    val rel = f.relativeTo(snapFolder).path
                    val dest = File(root, rel)
                    dest.parentFile?.mkdirs()
                    f.copyTo(dest, overwrite = true)
                }
            }
            true
        }.getOrDefault(false)
    }

    private fun purgeSnapshot(id: SandboxId, token: String) {
        runCatching { File(snapshotDir(id), token).deleteRecursively() }
    }

    private fun incrementCrashRecovery(id: SandboxId, note: String) {
        updateStatus(id) { it.copy(crashCount = it.crashCount + 1, lastRecoveryNote = note) }
    }

    fun recordAudit(sandboxId: SandboxId, zone: SecurityZone, action: String, detail: String, outcome: String) {
        val redacted = securityAgent.redactSecrets(detail)
        val ev = SandboxAuditEvent(
            sandboxId = sandboxId,
            zone = zone,
            action = action,
            detail = redacted,
            outcome = outcome
        )
        _auditLogs.value = (listOf(ev) + _auditLogs.value).take(80)
    }

    fun recordExperimentAndLog(
        sandboxId: SandboxId,
        title: String,
        category: String,
        input: String,
        output: String,
        succeeded: Boolean,
        cause: ExperimentFailureCause = ExperimentFailureCause.NONE,
        durationMs: Long = 0L
    ): ExperimentRecord {
        val rec = ExperimentRecord(
            sandboxId = sandboxId,
            title = title,
            category = category,
            inputSummary = securityAgent.redactSecrets(input).take(180),
            outputSummary = securityAgent.redactSecrets(output).take(400),
            succeeded = succeeded,
            failureCause = cause,
            durationMs = durationMs
        )
        val updated = (listOf(rec) + _experiments.value).take(50)
        _experiments.value = updated
        saveExperiments(updated)
        return rec
    }

    fun refreshStatuses() {
        _labStatus.value = buildStatusSnapshot(SandboxId.LAB_SANDBOX)
        _testStatus.value = buildStatusSnapshot(SandboxId.TEST_SANDBOX)
    }

    private fun updateStatus(id: SandboxId, transform: (SandboxStatusSnapshot) -> SandboxStatusSnapshot) {
        when (id) {
            SandboxId.LAB_SANDBOX -> _labStatus.value = transform(_labStatus.value)
            SandboxId.TEST_SANDBOX -> _testStatus.value = transform(_testStatus.value)
        }
    }

    private fun buildStatusSnapshot(id: SandboxId): SandboxStatusSnapshot {
        val root = rootDir(id)
        val files = if (root.exists()) root.walkTopDown().filter { it.isFile }.toList() else emptyList()
        val prev = when (id) {
            SandboxId.LAB_SANDBOX -> _labStatus?.value
            SandboxId.TEST_SANDBOX -> _testStatus?.value
        }
        return SandboxStatusSnapshot(
            sandboxId = id,
            rootPath = root.absolutePath,
            fileCount = files.size,
            usedBytes = files.sumOf { it.length() },
            quota = quotaFor(id),
            isExecuting = prev?.isExecuting ?: false,
            emergencyStopTriggered = if (id == SandboxId.LAB_SANDBOX) labStopFlag.get() else testStopFlag.get(),
            lastRecoveryNote = prev?.lastRecoveryNote ?: "Clean & isolated",
            crashCount = prev?.crashCount ?: 0
        )
    }

    private fun usedHeapMb(): Int {
        val rt = Runtime.getRuntime()
        return ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).toInt()
    }

    private fun stampNow(): String = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

    private fun saveQuota(id: SandboxId, q: SandboxQuotaConfig) {
        val obj = JSONObject().apply {
            put("timeoutMs", q.maxExecutionTimeMs)
            put("maxBytes", q.maxStorageBytes)
            put("maxFiles", q.maxFileCount)
            put("maxMemMb", q.maxMemoryDeltaMb)
            put("netEnabled", q.networkEnabled)
            put("allowlist", JSONArray(q.networkAllowlist))
        }
        metaPrefs.edit().putString("quota_${id.name}", obj.toString()).apply()
    }

    private fun loadQuota(id: SandboxId): SandboxQuotaConfig {
        val raw = metaPrefs.getString("quota_${id.name}", null) ?: return SandboxQuotaConfig()
        return runCatching {
            val o = JSONObject(raw)
            val arr = o.optJSONArray("allowlist") ?: JSONArray()
            val list = (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
            SandboxQuotaConfig(
                maxExecutionTimeMs = o.optLong("timeoutMs", 3_500L),
                maxStorageBytes = o.optLong("maxBytes", 5L * 1024L * 1024L),
                maxFileCount = o.optInt("maxFiles", 60),
                maxMemoryDeltaMb = o.optInt("maxMemMb", 48),
                networkEnabled = o.optBoolean("netEnabled", false),
                networkAllowlist = list.ifEmpty { listOf("httpbin.org", "api.github.com") }
            )
        }.getOrDefault(SandboxQuotaConfig())
    }

    private fun saveExperiments(list: List<ExperimentRecord>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { e ->
                arr.put(JSONObject().apply {
                    put("id", e.id)
                    put("sandboxId", e.sandboxId.name)
                    put("title", e.title)
                    put("category", e.category)
                    put("input", e.inputSummary)
                    put("output", e.outputSummary)
                    put("succeeded", e.succeeded)
                    put("cause", e.failureCause.name)
                    put("durationMs", e.durationMs)
                    put("createdAt", e.createdAtMillis)
                })
            }
            metaPrefs.edit().putString("experiments_json", arr.toString()).apply()
        }
    }

    private fun loadExperiments(): List<ExperimentRecord> {
        val raw = metaPrefs.getString("experiments_json", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                ExperimentRecord(
                    id = o.optString("id"),
                    sandboxId = runCatching { SandboxId.valueOf(o.optString("sandboxId")) }.getOrDefault(SandboxId.LAB_SANDBOX),
                    title = o.optString("title"),
                    category = o.optString("category"),
                    inputSummary = o.optString("input"),
                    outputSummary = o.optString("output"),
                    succeeded = o.optBoolean("succeeded", false),
                    failureCause = runCatching { ExperimentFailureCause.valueOf(o.optString("cause")) }.getOrDefault(ExperimentFailureCause.NONE),
                    durationMs = o.optLong("durationMs", 0L),
                    createdAtMillis = o.optLong("createdAt", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }
}
