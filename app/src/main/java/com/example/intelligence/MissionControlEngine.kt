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

enum class MissionPriority(val weight: Int, val label: String) {
    CRITICAL(4, "Critical"),
    HIGH(3, "High"),
    NORMAL(2, "Normal"),
    LOW(1, "Low")
}

enum class MissionStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    DELAYED,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class MissionSubtask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val actionHint: String,
    val dependsOnIds: List<String> = emptyList(),
    val completed: Boolean = false,
    val failed: Boolean = false,
    val note: String = ""
)

data class MissionRecord(
    val id: String = UUID.randomUUID().toString(),
    val dedupKey: String,
    val title: String,
    val goal: String,
    val priority: MissionPriority = MissionPriority.NORMAL,
    val status: MissionStatus = MissionStatus.QUEUED,
    val subtasks: List<MissionSubtask>,
    val scheduledAtMillis: Long = System.currentTimeMillis(),
    val deadlineAtMillis: Long? = null,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val progressPercent: Int = 0,
    val stallDetectedReason: String? = null,
    val retryCount: Int = 0,
    val maxRetries: Int = 2
) {
    fun isTerminal(): Boolean =
        status == MissionStatus.COMPLETED || status == MissionStatus.FAILED || status == MissionStatus.CANCELLED
}

/**
 * Capability 7 & System #1: Persistent Mission Control System.
 * Manages simultaneous multi-step background missions with priority scheduling,
 * dependency gates between subtasks, duplicate mission prevention via normalized dedup keys,
 * stall/delay detection, and Pause / Resume / Cancel / Modify controls.
 */
class MissionControlEngine(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _missions = MutableStateFlow(loadMissions())
    val missions: StateFlow<List<MissionRecord>> = _missions.asStateFlow()

    /**
     * Schedules a mission unless an active mission with the same normalized signature already exists.
     * Returns (MissionRecord, createdNew = true/false).
     */
    @Synchronized
    fun scheduleMission(
        title: String,
        goal: String,
        priority: MissionPriority = MissionPriority.NORMAL,
        subtasks: List<MissionSubtask>,
        deadlineAtMillis: Long? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<MissionRecord, Boolean> {
        val cleanTitle = title.trim().ifBlank { goal.trim().take(48) }
        val cleanGoal = goal.trim().ifBlank { cleanTitle }
        val key = normalizeDedupKey(cleanTitle, cleanGoal)

        val existing = _missions.value.firstOrNull { !it.isTerminal() && it.dedupKey == key }
        if (existing != null) {
            return existing to false
        }

        val safeSubtasks = if (subtasks.isNotEmpty()) subtasks else listOf(
            MissionSubtask(title = cleanTitle, actionHint = cleanGoal)
        )
        val created = MissionRecord(
            dedupKey = key,
            title = cleanTitle.take(120),
            goal = cleanGoal.take(360),
            priority = priority,
            status = MissionStatus.QUEUED,
            subtasks = safeSubtasks,
            scheduledAtMillis = nowMillis,
            deadlineAtMillis = deadlineAtMillis,
            updatedAtMillis = nowMillis,
            progressPercent = 0
        )
        upsert(created)
        return created to true
    }

    /**
     * Returns the next runnable subtask whose dependencies are all completed.
     */
    fun getRunnableNextSubtask(mission: MissionRecord): MissionSubtask? {
        val completedIds = mission.subtasks.filter { it.completed }.map { it.id }.toSet()
        return mission.subtasks.firstOrNull { sub ->
            !sub.completed && !sub.failed && sub.dependsOnIds.all { it in completedIds }
        }
    }

    /**
     * Advances active queued/running missions by priority order while respecting Pause/Cancel states,
     * subtask dependency gates, and deadline/stall detection.
     */
    @Synchronized
    fun tickMissions(
        nowMillis: Long = System.currentTimeMillis(),
        maxExecutions: Int = 2,
        onExecuteSubtask: (MissionRecord, MissionSubtask) -> Pair<Boolean, String>
    ): List<String> {
        val logLines = mutableListOf<String>()
        val currentList = _missions.value.toMutableList()

        // 1. Detect stalled or overdue missions
        currentList.indices.forEach { idx ->
            val m = currentList[idx]
            if (!m.isTerminal() && m.status != MissionStatus.PAUSED) {
                val overdue = m.deadlineAtMillis != null && nowMillis > m.deadlineAtMillis
                val stalled = m.status == MissionStatus.RUNNING && (nowMillis - m.updatedAtMillis) > STALL_WINDOW_MS
                if (overdue && m.status != MissionStatus.DELAYED) {
                    val reason = "Passed target deadline"
                    currentList[idx] = m.copy(status = MissionStatus.DELAYED, stallDetectedReason = reason, updatedAtMillis = nowMillis)
                    logLines.add("Mission '${m.title}' marked DELAYED: $reason")
                } else if (stalled && m.status != MissionStatus.DELAYED) {
                    val reason = "Stalled >15m without step completion"
                    currentList[idx] = m.copy(status = MissionStatus.DELAYED, stallDetectedReason = reason, updatedAtMillis = nowMillis)
                    logLines.add("Mission '${m.title}' marked DELAYED: $reason")
                }
            }
        }
        saveList(currentList)

        // 2. Execute highest priority runnable subtasks
        val runnable = _missions.value
            .filter { it.status == MissionStatus.QUEUED || it.status == MissionStatus.RUNNING }
            .sortedWith(compareByDescending<MissionRecord> { it.priority.weight }.thenBy { it.scheduledAtMillis })

        var executedCount = 0
        for (mission in runnable) {
            if (executedCount >= maxExecutions) break
            val latest = _missions.value.firstOrNull { it.id == mission.id } ?: continue
            if (latest.status == MissionStatus.PAUSED || latest.isTerminal()) continue

            if (latest.subtasks.all { it.completed }) {
                upsert(latest.copy(status = MissionStatus.COMPLETED, progressPercent = 100, updatedAtMillis = nowMillis))
                logLines.add("Mission '${latest.title}' completed (100%).")
                continue
            }

            val nextStep = getRunnableNextSubtask(latest)
            if (nextStep == null) {
                val hasFailedDep = latest.subtasks.any { it.failed }
                if (hasFailedDep) {
                    upsert(
                        latest.copy(
                            status = MissionStatus.FAILED,
                            stallDetectedReason = "Blocked by failed prerequisite subtask",
                            updatedAtMillis = nowMillis
                        )
                    )
                    logLines.add("Mission '${latest.title}' failed: prerequisite subtask failed.")
                }
                continue
            }

            val (stepOk, stepNote) = runCatching { onExecuteSubtask(latest, nextStep) }
                .getOrElse { false to (it.localizedMessage ?: "execution error") }
            executedCount++

            val updatedSubs = latest.subtasks.map { sub ->
                if (sub.id == nextStep.id) {
                    sub.copy(completed = stepOk, failed = !stepOk, note = stepNote.take(180))
                } else sub
            }
            val doneCount = updatedSubs.count { it.completed }
            val pct = ((doneCount * 100) / updatedSubs.size.coerceAtLeast(1)).coerceIn(0, 100)
            val allDone = updatedSubs.all { it.completed }
            val nextStatus = when {
                allDone -> MissionStatus.COMPLETED
                !stepOk -> MissionStatus.FAILED
                else -> MissionStatus.RUNNING
            }
            val updatedMission = latest.copy(
                subtasks = updatedSubs,
                progressPercent = pct,
                status = nextStatus,
                stallDetectedReason = if (!stepOk) "Subtask '${nextStep.title}' failed: $stepNote" else null,
                updatedAtMillis = nowMillis
            )
            upsert(updatedMission)
            logLines.add("${latest.title} -> ${nextStep.title}: ${if (stepOk) "OK" else "FAILED"} ($pct%)")
        }
        return logLines
    }

    @Synchronized
    fun pauseMission(missionId: String): MissionRecord? {
        val current = _missions.value.firstOrNull { it.id == missionId } ?: return null
        if (current.isTerminal()) return current
        val updated = current.copy(status = MissionStatus.PAUSED, updatedAtMillis = System.currentTimeMillis())
        upsert(updated)
        return updated
    }

    @Synchronized
    fun resumeMission(missionId: String): MissionRecord? {
        val current = _missions.value.firstOrNull { it.id == missionId } ?: return null
        if (current.isTerminal()) return current
        val nextStatus = if (current.subtasks.any { it.completed }) MissionStatus.RUNNING else MissionStatus.QUEUED
        val updated = current.copy(status = nextStatus, stallDetectedReason = null, updatedAtMillis = System.currentTimeMillis())
        upsert(updated)
        return updated
    }

    @Synchronized
    fun cancelMission(missionId: String, reason: String = "Cancelled by user"): MissionRecord? {
        val current = _missions.value.firstOrNull { it.id == missionId } ?: return null
        val updated = current.copy(
            status = MissionStatus.CANCELLED,
            stallDetectedReason = reason.take(160),
            updatedAtMillis = System.currentTimeMillis()
        )
        upsert(updated)
        return updated
    }

    @Synchronized
    fun modifyMission(
        missionId: String,
        newPriority: MissionPriority? = null,
        newGoal: String? = null
    ): MissionRecord? {
        val current = _missions.value.firstOrNull { it.id == missionId } ?: return null
        val updated = current.copy(
            priority = newPriority ?: current.priority,
            goal = newGoal?.trim()?.take(360)?.ifBlank { current.goal } ?: current.goal,
            updatedAtMillis = System.currentTimeMillis()
        )
        upsert(updated)
        return updated
    }

    @Synchronized
    fun retryMission(missionId: String): MissionRecord? {
        val current = _missions.value.firstOrNull { it.id == missionId } ?: return null
        if (current.status != MissionStatus.FAILED && current.status != MissionStatus.DELAYED) return current
        val resetSubs = current.subtasks.map { if (it.failed) it.copy(failed = false, note = "Retrying") else it }
        val updated = current.copy(
            status = MissionStatus.QUEUED,
            subtasks = resetSubs,
            retryCount = current.retryCount + 1,
            stallDetectedReason = null,
            updatedAtMillis = System.currentTimeMillis()
        )
        upsert(updated)
        return updated
    }

    @Synchronized
    fun recoverDelayedOrFailedMissions(nowMillis: Long = System.currentTimeMillis()): List<MissionRecord> {
        val recovered = mutableListOf<MissionRecord>()
        _missions.value.forEach { m ->
            if ((m.status == MissionStatus.DELAYED || m.status == MissionStatus.FAILED) &&
                m.retryCount < m.maxRetries &&
                (nowMillis - m.updatedAtMillis) >= 60_000L
            ) {
                retryMission(m.id)?.let { recovered.add(it) }
            }
        }
        return recovered
    }

    @Synchronized
    fun clearFinishedMissions() {
        saveList(_missions.value.filterNot { it.isTerminal() })
    }

    fun getActiveMissions(): List<MissionRecord> =
        _missions.value.filterNot { it.isTerminal() }

    fun clearAllExampleMissions() {
        val filtered = _missions.value.filterNot {
            it.id.startsWith("seed_") ||
                it.title.contains("sample", ignoreCase = true) ||
                it.title.contains("example", ignoreCase = true)
        }
        saveList(filtered)
    }

    fun clearAllMissions() {
        saveList(emptyList())
    }

    fun buildStatusSummary(): String {
        val all = _missions.value
        if (all.isEmpty()) return "Mission Control: No missions scheduled yet."
        val active = getActiveMissions()
        return buildString {
            append("Mission Control: ${active.size} active, ${all.count { it.status == MissionStatus.COMPLETED }} completed.")
            active.take(4).forEach { m ->
                append("\n• [${m.priority.label}/${m.status.name}] ${m.title} (${m.progressPercent}%)")
                if (!m.stallDetectedReason.isNullOrBlank()) {
                    append(" — Note: ${m.stallDetectedReason}")
                }
            }
        }
    }

    private fun upsert(mission: MissionRecord) {
        val list = _missions.value.toMutableList()
        val idx = list.indexOfFirst { it.id == mission.id }
        if (idx >= 0) list[idx] = mission else list.add(0, mission)
        saveList(list.take(MAX_MISSIONS))
    }

    private fun saveList(list: List<MissionRecord>) {
        _missions.value = list
        runCatching {
            val arr = JSONArray()
            list.forEach { m ->
                arr.put(JSONObject().apply {
                    put("id", m.id)
                    put("dedupKey", m.dedupKey)
                    put("title", m.title)
                    put("goal", m.goal)
                    put("priority", m.priority.name)
                    put("status", m.status.name)
                    put("scheduledAtMillis", m.scheduledAtMillis)
                    if (m.deadlineAtMillis != null) put("deadlineAtMillis", m.deadlineAtMillis)
                    put("updatedAtMillis", m.updatedAtMillis)
                    put("progressPercent", m.progressPercent)
                    if (m.stallDetectedReason != null) put("stallDetectedReason", m.stallDetectedReason)
                    put("retryCount", m.retryCount)
                    put("maxRetries", m.maxRetries)
                    put("subtasks", JSONArray().apply {
                        m.subtasks.forEach { s ->
                            put(JSONObject().apply {
                                put("id", s.id)
                                put("title", s.title)
                                put("actionHint", s.actionHint)
                                put("dependsOnIds", JSONArray(s.dependsOnIds))
                                put("completed", s.completed)
                                put("failed", s.failed)
                                put("note", s.note)
                            })
                        }
                    })
                })
            }
            prefs.edit().putString(KEY_MISSIONS, arr.toString()).apply()
        }
    }

    private fun loadMissions(): List<MissionRecord> {
        val raw = prefs.getString(KEY_MISSIONS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                val subsArr = obj.optJSONArray("subtasks") ?: JSONArray()
                val subs = (0 until subsArr.length()).map { j ->
                    val so = subsArr.getJSONObject(j)
                    val depsArr = so.optJSONArray("dependsOnIds")
                    val deps = if (depsArr != null) {
                        (0 until depsArr.length()).mapNotNull { k -> depsArr.optString(k).takeIf { it.isNotBlank() } }
                    } else emptyList()
                    MissionSubtask(
                        id = so.optString("id"),
                        title = so.optString("title"),
                        actionHint = so.optString("actionHint"),
                        dependsOnIds = deps,
                        completed = so.optBoolean("completed", false),
                        failed = so.optBoolean("failed", false),
                        note = so.optString("note")
                    )
                }
                MissionRecord(
                    id = obj.optString("id"),
                    dedupKey = obj.optString("dedupKey"),
                    title = obj.optString("title"),
                    goal = obj.optString("goal"),
                    priority = runCatching { MissionPriority.valueOf(obj.optString("priority", "NORMAL")) }.getOrDefault(MissionPriority.NORMAL),
                    status = runCatching { MissionStatus.valueOf(obj.optString("status", "QUEUED")) }.getOrDefault(MissionStatus.QUEUED),
                    subtasks = subs,
                    scheduledAtMillis = obj.optLong("scheduledAtMillis", System.currentTimeMillis()),
                    deadlineAtMillis = if (obj.has("deadlineAtMillis")) obj.optLong("deadlineAtMillis") else null,
                    updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis()),
                    progressPercent = obj.optInt("progressPercent", 0),
                    stallDetectedReason = obj.optString("stallDetectedReason").takeIf { it.isNotBlank() },
                    retryCount = obj.optInt("retryCount", 0),
                    maxRetries = obj.optInt("maxRetries", 2)
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "jarvis_mission_control_store"
        private const val KEY_MISSIONS = "missions_json"
        private const val MAX_MISSIONS = 30
        const val STALL_WINDOW_MS = 15 * 60_000L

        fun normalizeDedupKey(title: String, goal: String): String {
            return "${title.lowercase(Locale.ROOT)}|${goal.lowercase(Locale.ROOT)}"
                .replace(Regex("[^a-z0-9|]+"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(120)
        }
    }
}
