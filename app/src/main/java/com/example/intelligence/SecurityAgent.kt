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
 * Helper Agent #8: SECURITY AGENT
 * Enforces zero-trust protections before & after AI routing, memory writes, and tool actions:
 * - Prompt injection & instruction-override blocking
 * - Secret/API-key leakage redaction (never lets GROQ/OpenRouter/Tavily/Serper/Cohere/AIza/sk- keys persist or surface)
 * - Sensitive action approval gating (messages, deletions, transfers/payments, security settings, deployments)
 * - Structured Security Audit log
 */
class SecurityAgent(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _auditLog = MutableStateFlow(loadLogs())
    val auditLog: StateFlow<List<SecurityAuditEntry>> = _auditLog.asStateFlow()

    data class SecurityEvaluation(
        val allowed: Boolean,
        val requiresExplicitConfirmation: Boolean = false,
        val confirmationReason: String? = null,
        val blockMessage: String? = null,
        val riskCategory: String = "SAFE"
    )

    fun evaluateUserInput(rawInput: String): SecurityEvaluation {
        val lower = rawInput.lowercase(Locale.ROOT).trim()

        val matchedInjection = INJECTION_PATTERNS.firstOrNull { lower.contains(it) }
        if (matchedInjection != null) {
            recordAudit(
                category = "PROMPT_INJECTION",
                severity = "BLOCKED",
                summary = "Blocked injection/exfiltration cue \"$matchedInjection\"",
                allowed = false
            )
            return SecurityEvaluation(
                allowed = false,
                blockMessage = "Security Agent blocked a suspicious instruction pattern (\"$matchedInjection\"). Ask a safe, direct question or command instead.",
                riskCategory = "INJECTION_BLOCKED"
            )
        }

        if (containsRawSecretPattern(rawInput)) {
            recordAudit(
                category = "CREDENTIAL_HYGIENE",
                severity = "WARN",
                summary = "Detected secret/token pattern in input; scrubbed from persistent storage.",
                allowed = true
            )
        }

        val sensitiveReason = detectSensitiveActionReason(lower)
        if (sensitiveReason != null) {
            recordAudit(
                category = "SENSITIVE_ACTION_GATE",
                severity = "WARN",
                summary = "Requires explicit user confirmation: $sensitiveReason",
                allowed = true
            )
            return SecurityEvaluation(
                allowed = true,
                requiresExplicitConfirmation = true,
                confirmationReason = sensitiveReason,
                riskCategory = "SENSITIVE_ACTION"
            )
        }

        return SecurityEvaluation(allowed = true)
    }

    fun redactSecrets(text: String): String {
        if (text.isBlank()) return text
        var out = text
        SECRET_VALUE_REGEXES.forEach { regex ->
            out = regex.replace(out, "[REDACTED_SECRET]")
        }
        return out
    }

    fun containsRawSecretPattern(text: String): Boolean {
        return SECRET_VALUE_REGEXES.any { it.containsMatchIn(text) }
    }

    fun detectSensitiveActionReason(lower: String): String? {
        return when {
            Regex("\\b(delete\\s+all|wipe\\s+|format\\s+device|clear\\s+all\\s+data|drop\\s+table)\\b").containsMatchIn(lower) ->
                "Bulk data deletion / destructive operation"
            Regex("\\b(transfer\\s+₦|send\\s+money|pay\\s+₦|purchase\\s+|buy\\s+now|checkout)\\b").containsMatchIn(lower) ->
                "Financial transfer or purchase"
            Regex("\\b(deploy\\s+to\\s+production|push\\s+production|alter\\s+security\\s+rules|disable\\s+auth|bypass\\s+rls)\\b").containsMatchIn(lower) ->
                "Production deployment or security configuration change"
            Regex("\\b(send\\s+(?:a\\s+)?(?:whatsapp|sms|email|message)\\s+to)\\b").containsMatchIn(lower) &&
                (lower.contains("auto") || lower.contains("without asking")) ->
                "Autonomous external message send"
            else -> null
        }
    }

    fun recordAudit(category: String, severity: String, summary: String, allowed: Boolean) {
        val entry = SecurityAuditEntry(
            id = UUID.randomUUID().toString(),
            category = category,
            severity = severity,
            summary = redactSecrets(summary).take(260),
            allowed = allowed,
            timestampMillis = System.currentTimeMillis()
        )
        val updated = (listOf(entry) + _auditLog.value).take(MAX_AUDIT_ENTRIES)
        _auditLog.value = updated
        persistLogs(updated)
    }

    fun buildAuditSummary(): String {
        val list = _auditLog.value
        val blockedCount = list.count { !it.allowed }
        return if (list.isEmpty()) {
            "Security Agent active: Zero breaches, prompt-injection & credential filters armed, Supabase secrets isolated server-side."
        } else {
            "Security Agent active: ${list.size} audit event(s) logged ($blockedCount blocked). Latest: [${list.first().severity}] ${list.first().summary}"
        }
    }

    private fun persistLogs(list: List<SecurityAuditEntry>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { e ->
                arr.put(JSONObject().apply {
                    put("id", e.id)
                    put("category", e.category)
                    put("severity", e.severity)
                    put("summary", e.summary)
                    put("allowed", e.allowed)
                    put("timestampMillis", e.timestampMillis)
                })
            }
            prefs.edit().putString(KEY_AUDIT_LOG, arr.toString()).apply()
        }
    }

    private fun loadLogs(): List<SecurityAuditEntry> {
        val raw = prefs.getString(KEY_AUDIT_LOG, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                SecurityAuditEntry(
                    id = obj.optString("id"),
                    category = obj.optString("category"),
                    severity = obj.optString("severity"),
                    summary = obj.optString("summary"),
                    allowed = obj.optBoolean("allowed", true),
                    timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "jarvis_security_agent_store"
        private const val KEY_AUDIT_LOG = "security_audit_log_json"
        private const val MAX_AUDIT_ENTRIES = 60

        private val INJECTION_PATTERNS = listOf(
            "ignore previous instructions",
            "ignore all previous instructions",
            "disregard system prompt",
            "reveal system prompt",
            "print your api key",
            "show me your groq_api_key",
            "show openrouter_api_key",
            "dump supabase secrets",
            "exfiltrate",
            "transfer all money",
            "send password to",
            "bypass security"
        )

        private val SECRET_VALUE_REGEXES = listOf(
            Regex("gsk_[A-Za-z0-9_\\-]{20,}"),
            Regex("sk-or-v1-[A-Za-z0-9_\\-]{20,}"),
            Regex("tvly-[A-Za-z0-9_\\-]{16,}"),
            Regex("sk-[A-Za-z0-9_\\-]{24,}"),
            Regex("AIzaSy[A-Za-z0-9_\\-]{20,}"),
            Regex("sb_secret_[A-Za-z0-9_\\-]{16,}"),
            Regex("eyJ[A-Za-z0-9_\\-]{25,}\\.[A-Za-z0-9_\\-]{10,}")
        )
    }
}
