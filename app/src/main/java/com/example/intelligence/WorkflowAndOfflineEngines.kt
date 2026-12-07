package com.example.intelligence

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/**
 * System 26: Persistent Workflow Intelligence.
 * Reusable trigger -> condition -> action -> retry -> log -> verify automations
 * running reliably in WorkManager & ForegroundService even after UI closure / Recent Apps swipe.
 */
enum class WorkflowTriggerType(val label: String) {
    SCHEDULED_INTERVAL("Scheduled Interval"),
    ON_NETWORK_RESTORE("When Internet Restores"),
    ON_BATTERY_LOW("Low Battery Guard"),
    MANUAL_OR_VOICE("On Demand / Voice")
}

data class WorkflowDefinition(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val triggerType: WorkflowTriggerType,
    val intervalMinutes: Int = 60,
    val conditionSummary: String = "Always when active",
    val actionCommand: String,
    val maxRetries: Int = 2,
    val retryCount: Int = 0,
    val enabled: Boolean = true,
    val lastRunAtMillis: Long = 0L,
    val nextRunAtMillis: Long = System.currentTimeMillis(),
    val lastStatus: String = "IDLE", // IDLE, SUCCEEDED, RETRY_WAIT, FAILED, CANCELLED
    val lastRunLog: String = ""
)

class WorkflowAutomationEngine(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _workflows = MutableStateFlow(loadWorkflows())
    val workflows: StateFlow<List<WorkflowDefinition>> = _workflows.asStateFlow()

    @Synchronized
    fun createOrUpdateWorkflow(
        name: String,
        triggerType: WorkflowTriggerType,
        intervalMinutes: Int = 60,
        conditionSummary: String = "Always when active",
        actionCommand: String
    ): WorkflowDefinition {
        val cleanName = name.trim().ifBlank { "Automation" }
        val existing = _workflows.value.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
        val item = if (existing != null) {
            existing.copy(
                triggerType = triggerType,
                intervalMinutes = intervalMinutes.coerceIn(5, 1440),
                conditionSummary = conditionSummary,
                actionCommand = actionCommand.trim(),
                enabled = true,
                lastStatus = "IDLE"
            )
        } else {
            WorkflowDefinition(
                name = cleanName,
                triggerType = triggerType,
                intervalMinutes = intervalMinutes.coerceIn(5, 1440),
                conditionSummary = conditionSummary,
                actionCommand = actionCommand.trim(),
                nextRunAtMillis = System.currentTimeMillis()
            )
        }
        val updated = listOf(item) + _workflows.value.filterNot { it.id == item.id }
        saveList(updated.take(25))
        return item
    }

    @Synchronized
    fun setWorkflowEnabled(id: String, enabled: Boolean) {
        saveList(
            _workflows.value.map {
                if (it.id == id) it.copy(enabled = enabled, lastStatus = if (enabled) "IDLE" else "PAUSED") else it
            }
        )
    }

    @Synchronized
    fun cancelWorkflow(id: String) {
        saveList(
            _workflows.value.map {
                if (it.id == id) it.copy(enabled = false, lastStatus = "CANCELLED", lastRunLog = "Cancelled by user") else it
            }
        )
    }

    @Synchronized
    fun evaluateDueWorkflows(
        isOnline: Boolean,
        batteryPercent: Int,
        nowMillis: Long = System.currentTimeMillis(),
        onExecuteAction: (WorkflowDefinition) -> Pair<Boolean, String>
    ): List<String> {
        val logs = mutableListOf<String>()
        val updatedList = _workflows.value.map { wf ->
            if (!wf.enabled || wf.lastStatus == "CANCELLED") return@map wf

            val triggerMatched = when (wf.triggerType) {
                WorkflowTriggerType.SCHEDULED_INTERVAL -> nowMillis >= wf.nextRunAtMillis
                WorkflowTriggerType.ON_NETWORK_RESTORE -> isOnline && (nowMillis - wf.lastRunAtMillis) > 15 * 60_000L
                WorkflowTriggerType.ON_BATTERY_LOW -> batteryPercent <= 20 && (nowMillis - wf.lastRunAtMillis) > 30 * 60_000L
                WorkflowTriggerType.MANUAL_OR_VOICE -> false
            }
            if (!triggerMatched) return@map wf

            val (ok, detail) = runCatching { onExecuteAction(wf) }
                .getOrElse { false to (it.localizedMessage ?: "workflow execution error") }

            if (ok) {
                val nextAt = nowMillis + wf.intervalMinutes * 60_000L
                logs.add("Workflow '${wf.name}' verified OK: $detail")
                wf.copy(
                    retryCount = 0,
                    lastRunAtMillis = nowMillis,
                    nextRunAtMillis = nextAt,
                    lastStatus = "SUCCEEDED",
                    lastRunLog = detail.take(200)
                )
            } else {
                val newRetries = wf.retryCount + 1
                val exhausted = newRetries > wf.maxRetries
                val nextAt = if (exhausted) nowMillis + wf.intervalMinutes * 60_000L else nowMillis + 120_000L
                logs.add("Workflow '${wf.name}' ${if (exhausted) "FAILED" else "RETRY_WAIT ($newRetries/${wf.maxRetries})"}: $detail")
                wf.copy(
                    retryCount = if (exhausted) 0 else newRetries,
                    lastRunAtMillis = nowMillis,
                    nextRunAtMillis = nextAt,
                    lastStatus = if (exhausted) "FAILED" else "RETRY_WAIT",
                    lastRunLog = detail.take(200)
                )
            }
        }
        saveList(updatedList)
        return logs
    }

    @Synchronized
    fun runWorkflowNow(id: String, onExecuteAction: (WorkflowDefinition) -> Pair<Boolean, String>): Pair<Boolean, String> {
        val wf = _workflows.value.firstOrNull { it.id == id } ?: return false to "Workflow not found."
        val now = System.currentTimeMillis()
        val (ok, detail) = runCatching { onExecuteAction(wf) }.getOrElse { false to (it.localizedMessage ?: "error") }
        saveList(
            _workflows.value.map {
                if (it.id == id) {
                    it.copy(
                        lastRunAtMillis = now,
                        nextRunAtMillis = now + it.intervalMinutes * 60_000L,
                        lastStatus = if (ok) "SUCCEEDED" else "FAILED",
                        lastRunLog = detail.take(200)
                    )
                } else it
            }
        )
        return ok to detail
    }

    private fun saveList(list: List<WorkflowDefinition>) {
        _workflows.value = list
        runCatching {
            val arr = JSONArray()
            list.forEach { w ->
                arr.put(JSONObject().apply {
                    put("id", w.id)
                    put("name", w.name)
                    put("triggerType", w.triggerType.name)
                    put("intervalMinutes", w.intervalMinutes)
                    put("conditionSummary", w.conditionSummary)
                    put("actionCommand", w.actionCommand)
                    put("maxRetries", w.maxRetries)
                    put("retryCount", w.retryCount)
                    put("enabled", w.enabled)
                    put("lastRunAtMillis", w.lastRunAtMillis)
                    put("nextRunAtMillis", w.nextRunAtMillis)
                    put("lastStatus", w.lastStatus)
                    put("lastRunLog", w.lastRunLog)
                })
            }
            prefs.edit().putString(KEY_WORKFLOWS, arr.toString()).apply()
        }
    }

    private fun loadWorkflows(): List<WorkflowDefinition> {
        val raw = prefs.getString(KEY_WORKFLOWS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                WorkflowDefinition(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    triggerType = runCatching { WorkflowTriggerType.valueOf(o.optString("triggerType")) }
                        .getOrDefault(WorkflowTriggerType.SCHEDULED_INTERVAL),
                    intervalMinutes = o.optInt("intervalMinutes", 60),
                    conditionSummary = o.optString("conditionSummary"),
                    actionCommand = o.optString("actionCommand"),
                    maxRetries = o.optInt("maxRetries", 2),
                    retryCount = o.optInt("retryCount", 0),
                    enabled = o.optBoolean("enabled", true),
                    lastRunAtMillis = o.optLong("lastRunAtMillis", 0L),
                    nextRunAtMillis = o.optLong("nextRunAtMillis", 0L),
                    lastStatus = o.optString("lastStatus", "IDLE"),
                    lastRunLog = o.optString("lastRunLog")
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "jarvis_workflow_automation_store"
        private const val KEY_WORKFLOWS = "workflows_json"

        @Volatile
        private var instance: WorkflowAutomationEngine? = null

        fun getInstance(context: Context): WorkflowAutomationEngine {
            return instance ?: synchronized(this) {
                instance ?: WorkflowAutomationEngine(context.applicationContext).also { instance = it }
            }
        }
    }
}

/**
 * System 25: Offline Intelligence & Sync Queue.
 * Queues online-dependent requests persistently when offline, automatically flushes them
 * when network returns via WorkManager, and cleanly classifies offline vs online-only tasks.
 */
enum class OfflineQueueStatus {
    PENDING,
    SYNCED,
    FAILED
}

data class QueuedOfflineOperation(
    val id: String = UUID.randomUUID().toString(),
    val operationType: String, // RESEARCH, CROSS_DEVICE, CLOUD_SYNC, AI_PROMPT
    val payload: String,
    val retryCount: Int = 0,
    val maxRetries: Int = 3,
    val status: OfflineQueueStatus = OfflineQueueStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val lastAttemptNote: String = ""
)

class OfflineOperationQueue(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _queue = MutableStateFlow(loadQueue())
    val queue: StateFlow<List<QueuedOfflineOperation>> = _queue.asStateFlow()

    @Synchronized
    fun enqueue(operationType: String, payload: String): QueuedOfflineOperation {
        val cleanPayload = payload.trim()
        val dup = _queue.value.firstOrNull {
            it.status == OfflineQueueStatus.PENDING &&
                it.operationType == operationType &&
                it.payload.equals(cleanPayload, ignoreCase = true)
        }
        if (dup != null) return dup

        val op = QueuedOfflineOperation(
            operationType = operationType,
            payload = cleanPayload.take(1200)
        )
        saveQueue((listOf(op) + _queue.value).take(50))
        return op
    }

    fun getPendingOperations(): List<QueuedOfflineOperation> =
        _queue.value.filter { it.status == OfflineQueueStatus.PENDING }

    @Synchronized
    fun flushPending(
        isOnline: Boolean,
        onExecute: (QueuedOfflineOperation) -> Pair<Boolean, String>
    ): Int {
        if (!isOnline) return 0
        var syncedCount = 0
        val updated = _queue.value.map { op ->
            if (op.status != OfflineQueueStatus.PENDING) return@map op
            val (ok, note) = runCatching { onExecute(op) }.getOrElse { false to (it.localizedMessage ?: "sync error") }
            if (ok) {
                syncedCount++
                op.copy(status = OfflineQueueStatus.SYNCED, lastAttemptNote = note.take(180))
            } else {
                val tries = op.retryCount + 1
                op.copy(
                    retryCount = tries,
                    status = if (tries >= op.maxRetries) OfflineQueueStatus.FAILED else OfflineQueueStatus.PENDING,
                    lastAttemptNote = note.take(180)
                )
            }
        }
        saveQueue(updated)
        return syncedCount
    }

    @Synchronized
    fun clearSyncedAndFailed() {
        saveQueue(_queue.value.filter { it.status == OfflineQueueStatus.PENDING })
    }

    companion object {
        private const val PREFS_NAME = "jarvis_offline_queue_store"
        private const val KEY_QUEUE = "offline_ops_queue_json"

        @Volatile
        private var instance: OfflineOperationQueue? = null

        fun getInstance(context: Context): OfflineOperationQueue {
            return instance ?: synchronized(this) {
                instance ?: OfflineOperationQueue(context.applicationContext).also { instance = it }
            }
        }

        fun explainOfflineVsOnlineCapability(query: String): String {
            val l = query.lowercase(Locale.ROOT)
            return if (l.contains("live news") || l.contains("stock") || l.contains("weather today") ||
                l.contains("web search") || l.contains("generate image") || l.contains("latest")
            ) {
                "Online-Only Capability: \"$query\" requires active internet access to reach live search/APIs; queued cleanly for auto-sync on reconnection."
            } else {
                "Offline-Capable: Device controls, saved PDFs, Knowledge Vault, Mission Control, Finances, Timetable, and Local Brain work 100% without internet."
            }
        }
    }

    private fun saveQueue(list: List<QueuedOfflineOperation>) {
        _queue.value = list
        runCatching {
            val arr = JSONArray()
            list.forEach { op ->
                arr.put(JSONObject().apply {
                    put("id", op.id)
                    put("operationType", op.operationType)
                    put("payload", op.payload)
                    put("retryCount", op.retryCount)
                    put("maxRetries", op.maxRetries)
                    put("status", op.status.name)
                    put("createdAtMillis", op.createdAtMillis)
                    put("lastAttemptNote", op.lastAttemptNote)
                })
            }
            prefs.edit().putString(KEY_QUEUE, arr.toString()).apply()
        }
    }

    private fun loadQueue(): List<QueuedOfflineOperation> {
        val raw = prefs.getString(KEY_QUEUE, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                QueuedOfflineOperation(
                    id = o.optString("id"),
                    operationType = o.optString("operationType"),
                    payload = o.optString("payload"),
                    retryCount = o.optInt("retryCount", 0),
                    maxRetries = o.optInt("maxRetries", 3),
                    status = runCatching { OfflineQueueStatus.valueOf(o.optString("status")) }
                        .getOrDefault(OfflineQueueStatus.PENDING),
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                    lastAttemptNote = o.optString("lastAttemptNote")
                )
            }
        }.getOrDefault(emptyList())
    }
}
