package com.example.intelligence

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Helper Agent #4 Support: Persistent Multi-Agent Task & Project State Machine.
 * Tracks tasks through explicit lifecycle states:
 *   PENDING -> PLANNING -> RUNNING -> WAITING -> COMPLETED / FAILED / CANCELLED
 */
class JarvisTaskManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _tasks = MutableStateFlow(loadTasks())
    val tasks: StateFlow<List<AgentTaskRecord>> = _tasks.asStateFlow()

    fun createTask(
        title: String,
        goal: String,
        assignedAgents: List<HelperAgentType>,
        initialState: AgentTaskLifecycleState = AgentTaskLifecycleState.PLANNING
    ): AgentTaskRecord {
        val now = System.currentTimeMillis()
        val task = AgentTaskRecord(
            id = UUID.randomUUID().toString(),
            title = title.trim().take(120),
            goal = goal.trim().take(400),
            state = initialState,
            assignedAgents = assignedAgents,
            brainsUsed = assignedAgents.map { it.primaryBrain }.distinct(),
            progressPercent = if (initialState == AgentTaskLifecycleState.PLANNING) 15 else 0,
            logs = listOf(
                AgentTaskLogEntry(
                    agent = assignedAgents.firstOrNull() ?: HelperAgentType.PLANNING,
                    brain = assignedAgents.firstOrNull()?.primaryBrain,
                    message = "Task initialized in state ${initialState.name}: ${goal.take(100)}",
                    success = true,
                    timestampMillis = now
                )
            ),
            createdAtMillis = now,
            updatedAtMillis = now
        )
        upsert(task)
        return task
    }

    fun transitionTask(
        taskId: String,
        newState: AgentTaskLifecycleState,
        agent: HelperAgentType = HelperAgentType.PLANNING,
        brainUsed: BrainId? = null,
        logMessage: String,
        progressPercent: Int? = null,
        resultSummary: String? = null,
        errorNote: String? = null
    ): AgentTaskRecord? {
        val current = _tasks.value.firstOrNull { it.id == taskId } ?: return null
        val now = System.currentTimeMillis()
        val updatedProgress = progressPercent ?: when (newState) {
            AgentTaskLifecycleState.PENDING -> 5
            AgentTaskLifecycleState.PLANNING -> 20
            AgentTaskLifecycleState.RUNNING -> 55
            AgentTaskLifecycleState.WAITING -> 60
            AgentTaskLifecycleState.COMPLETED -> 100
            AgentTaskLifecycleState.FAILED, AgentTaskLifecycleState.CANCELLED -> current.progressPercent
        }
        val entry = AgentTaskLogEntry(
            agent = agent,
            brain = brainUsed,
            message = logMessage.take(300),
            success = newState != AgentTaskLifecycleState.FAILED,
            timestampMillis = now
        )
        val updated = current.copy(
            state = newState,
            brainsUsed = (current.brainsUsed + listOfNotNull(brainUsed)).distinct(),
            progressPercent = updatedProgress.coerceIn(0, 100),
            resultSummary = resultSummary ?: current.resultSummary,
            errorNote = errorNote ?: current.errorNote,
            logs = (current.logs + entry).takeLast(25),
            updatedAtMillis = now
        )
        upsert(updated)
        return updated
    }

    fun cancelTask(taskId: String, reason: String = "Cancelled by Boss"): AgentTaskRecord? {
        return transitionTask(
            taskId = taskId,
            newState = AgentTaskLifecycleState.CANCELLED,
            logMessage = reason,
            errorNote = reason
        )
    }

    fun getIncompleteTasks(): List<AgentTaskRecord> =
        _tasks.value.filter {
            it.state == AgentTaskLifecycleState.PENDING ||
                it.state == AgentTaskLifecycleState.PLANNING ||
                it.state == AgentTaskLifecycleState.RUNNING ||
                it.state == AgentTaskLifecycleState.WAITING
        }

    fun getLatestTask(): AgentTaskRecord? = _tasks.value.firstOrNull()

    private fun upsert(task: AgentTaskRecord) {
        val list = _tasks.value.toMutableList()
        val idx = list.indexOfFirst { it.id == task.id }
        if (idx >= 0) {
            list[idx] = task
        } else {
            list.add(0, task)
        }
        val capped = list.take(MAX_TASKS)
        _tasks.value = capped
        persistTasks(capped)
    }

    private fun persistTasks(list: List<AgentTaskRecord>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { t ->
                arr.put(JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("goal", t.goal)
                    put("state", t.state.name)
                    put("assignedAgents", JSONArray(t.assignedAgents.map { it.name }))
                    put("brainsUsed", JSONArray(t.brainsUsed.map { it.name }))
                    put("progressPercent", t.progressPercent)
                    put("resultSummary", t.resultSummary)
                    put("errorNote", t.errorNote)
                    put("createdAtMillis", t.createdAtMillis)
                    put("updatedAtMillis", t.updatedAtMillis)
                })
            }
            prefs.edit().putString(KEY_TASKS, arr.toString()).apply()
        }
    }

    private fun loadTasks(): List<AgentTaskRecord> {
        val raw = prefs.getString(KEY_TASKS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                val agentsArr = obj.optJSONArray("assignedAgents")
                val agents = if (agentsArr != null) {
                    (0 until agentsArr.length()).mapNotNull { j ->
                        runCatching { HelperAgentType.valueOf(agentsArr.getString(j)) }.getOrNull()
                    }
                } else emptyList()
                val brainsArr = obj.optJSONArray("brainsUsed")
                val brains = if (brainsArr != null) {
                    (0 until brainsArr.length()).mapNotNull { j ->
                        runCatching { BrainId.valueOf(brainsArr.getString(j)) }.getOrNull()
                    }
                } else emptyList()
                AgentTaskRecord(
                    id = obj.optString("id"),
                    title = obj.optString("title"),
                    goal = obj.optString("goal"),
                    state = runCatching {
                        AgentTaskLifecycleState.valueOf(obj.optString("state", "PENDING"))
                    }.getOrDefault(AgentTaskLifecycleState.PENDING),
                    assignedAgents = agents,
                    brainsUsed = brains,
                    progressPercent = obj.optInt("progressPercent", 0),
                    resultSummary = obj.optString("resultSummary"),
                    errorNote = obj.optString("errorNote"),
                    createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
                    updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "jarvis_agent_tasks_store"
        private const val KEY_TASKS = "agent_tasks_json"
        private const val MAX_TASKS = 40
    }
}
