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
 * Self-Evaluation & Execution History Monitor.
 * Tracks every real action, verifies outcomes, runs safe alternatives on failure,
 * powers "Do that again" and "Why didn't that work?", and reports honest diagnostics.
 */
class ExecutionMonitor(
    context: Context,
    private val learningEngine: AdaptiveLearningEngine
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "jarvis_execution_monitor_store"
        private const val KEY_RECORDS = "execution_records_json"
        private const val MAX_RECORDS = 50
    }

    private val _records = MutableStateFlow(loadRecords())
    val records: StateFlow<List<ExecutionRecord>> = _records.asStateFlow()

    fun executeWithVerification(
        originalCommand: String,
        intent: String,
        toolName: String,
        target: String,
        parameters: Map<String, String> = emptyMap(),
        primary: () -> ActionExecutionResult,
        safeFallback: (() -> ActionExecutionResult)? = null
    ): ActionExecutionResult {
        val primaryResult = runCatching { primary() }.getOrElse { err ->
            ActionExecutionResult(
                success = false,
                toolName = toolName,
                target = target,
                methodUsed = "primary",
                userMessage = "Could not complete $toolName for \"$target\": ${err.localizedMessage ?: "system error"}.",
                failureReason = err.localizedMessage ?: err.javaClass.simpleName,
                rootCause = FailureRootCause.UNKNOWN
            )
        }

        val finalResult = if (!primaryResult.success && safeFallback != null) {
            val fallbackRes = runCatching { safeFallback() }.getOrNull()
            if (fallbackRes != null && fallbackRes.success) {
                fallbackRes.copy(
                    alternativeAttempted = fallbackRes.methodUsed,
                    alternativeSucceeded = true,
                    userMessage = "${fallbackRes.userMessage} (Used fallback because ${primaryResult.failureReason ?: "primary method failed"}.)"
                )
            } else {
                primaryResult.copy(
                    alternativeAttempted = fallbackRes?.methodUsed ?: primaryResult.alternativeAttempted,
                    alternativeSucceeded = false,
                    recoverySuggestion = fallbackRes?.recoverySuggestion ?: primaryResult.recoverySuggestion
                )
            }
        } else {
            primaryResult
        }

        recordExternalResult(
            originalCommand = originalCommand,
            intent = intent,
            parameters = parameters,
            result = finalResult
        )
        return finalResult
    }

    fun recordExternalResult(
        originalCommand: String,
        intent: String,
        parameters: Map<String, String> = emptyMap(),
        result: ActionExecutionResult
    ) {
        val rec = ExecutionRecord(
            id = UUID.randomUUID().toString(),
            originalCommand = originalCommand.trim().take(200),
            intent = intent,
            toolName = result.toolName,
            target = result.target,
            parameters = parameters,
            success = result.success,
            methodUsed = result.methodUsed,
            failureReason = result.failureReason,
            rootCause = result.rootCause,
            alternativeTried = result.alternativeAttempted,
            userMessage = result.userMessage,
            timestampMillis = result.timestampMillis
        )
        val updated = (listOf(rec) + _records.value).take(MAX_RECORDS)
        _records.value = updated
        persistRecords(updated)

        learningEngine.recordOutcome(
            command = originalCommand,
            intent = intent,
            target = result.target,
            packageLaunched = result.packageLaunched,
            methodUsed = result.methodUsed,
            success = result.success,
            failureRootCause = result.rootCause
        )
    }

    fun getLastRecord(): ExecutionRecord? = _records.value.firstOrNull()

    fun getLastRepeatableRecord(): ExecutionRecord? =
        _records.value.firstOrNull { rec ->
            rec.intent !in setOf("EXPLAIN_FAILURE", "REPEAT_LAST", "RUN_DIAGNOSTICS")
        }

    fun getLastFailedRecord(): ExecutionRecord? =
        _records.value.firstOrNull { !it.success }

    fun explainLastFailure(): String {
        val lastAny = getLastRecord()
        val lastFail = getLastFailedRecord()
            ?: return if (lastAny != null) {
                "Your most recent action (\"${lastAny.originalCommand}\" via ${lastAny.methodUsed}) actually succeeded: ${lastAny.userMessage}"
            } else {
                "I have no failed action recorded yet. Run a command or system check first, and if anything fails I will tell you the exact reason."
            }

        return buildString {
            append("Here is why \"${lastFail.originalCommand}\" failed:\n")
            append("• Tool & Target: ${lastFail.toolName} (${lastFail.target.ifBlank { "default" }})\n")
            append("• Root Cause [${lastFail.rootCause.name}]: ${lastFail.failureReason ?: lastFail.userMessage}\n")
            if (!lastFail.alternativeTried.isNullOrBlank()) {
                append("• Alternative Attempted: ${lastFail.alternativeTried}\n")
            }
            val tip = when (lastFail.rootCause) {
                FailureRootCause.NOT_INSTALLED -> "No matching app package was found on this device. Install it or choose an installed alternative."
                FailureRootCause.PERMISSION_DENIED -> "Android requires the missing permission to be granted in Settings."
                FailureRootCause.NO_ACTIVE_MEDIA_SESSION -> "Open a music/media player or start a track first so the system media session is active."
                FailureRootCause.ACTIVITY_NOT_FOUND -> "Android could not resolve an interactive Activity for that intent."
                FailureRootCause.AMBIGUOUS_TARGET -> "Multiple candidate apps or contacts matched — pick the exact one."
                else -> "Check the diagnostic status or retry with an explicit app/setting name."
            }
            append("• Next Step: $tip")
        }.trim()
    }

    fun buildDiagnosticSummary(): String {
        val all = _records.value
        if (all.isEmpty()) return "No tool executions recorded yet."
        val ok = all.count { it.success }
        val fail = all.size - ok
        val lastFail = getLastFailedRecord()
        return if (lastFail != null) {
            "History: $ok passed, $fail failed. Last failure: \"${lastFail.originalCommand}\" (${lastFail.rootCause.name}: ${lastFail.failureReason ?: "failed"})."
        } else {
            "History: $ok/$ok recent executions succeeded with zero failures."
        }
    }

    private fun persistRecords(list: List<ExecutionRecord>) {
        val arr = JSONArray()
        list.forEach { rec ->
            arr.put(JSONObject().apply {
                put("id", rec.id)
                put("originalCommand", rec.originalCommand)
                put("intent", rec.intent)
                put("toolName", rec.toolName)
                put("target", rec.target)
                put("parameters", JSONObject().apply {
                    rec.parameters.forEach { (k, v) -> put(k, v) }
                })
                put("success", rec.success)
                put("methodUsed", rec.methodUsed)
                if (rec.failureReason != null) put("failureReason", rec.failureReason)
                put("rootCause", rec.rootCause.name)
                if (rec.alternativeTried != null) put("alternativeTried", rec.alternativeTried)
                put("userMessage", rec.userMessage)
                put("timestampMillis", rec.timestampMillis)
            })
        }
        prefs.edit().putString(KEY_RECORDS, arr.toString()).apply()
    }

    private fun loadRecords(): List<ExecutionRecord> {
        val raw = prefs.getString(KEY_RECORDS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                val paramObj = obj.optJSONObject("parameters")
                val params = mutableMapOf<String, String>()
                paramObj?.keys()?.forEach { k -> params[k] = paramObj.optString(k) }
                ExecutionRecord(
                    id = obj.optString("id"),
                    originalCommand = obj.optString("originalCommand"),
                    intent = obj.optString("intent"),
                    toolName = obj.optString("toolName"),
                    target = obj.optString("target"),
                    parameters = params,
                    success = obj.optBoolean("success", false),
                    methodUsed = obj.optString("methodUsed"),
                    failureReason = obj.optString("failureReason").takeIf { it.isNotBlank() },
                    rootCause = runCatching {
                        FailureRootCause.valueOf(obj.optString("rootCause", "NONE"))
                    }.getOrDefault(FailureRootCause.NONE),
                    alternativeTried = obj.optString("alternativeTried").takeIf { it.isNotBlank() },
                    userMessage = obj.optString("userMessage"),
                    timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }
}
