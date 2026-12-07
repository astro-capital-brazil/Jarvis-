package com.example.intelligence

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class HistoryDomain(val label: String) {
    SETTINGS("Settings"),
    INVENTORY("Inventory"),
    MANAGEMENT("Management"),
    ACCESSIBILITY("Accessibility"),
    SECURITY("Security")
}

data class GlobalHistoryEvent(
    val id: String = UUID.randomUUID().toString(),
    val domain: HistoryDomain,
    val category: String,
    val title: String,
    val detail: String,
    val targetArtifact: String = "",
    val outcome: String = "COMPLETED",
    val timestampMillis: Long = System.currentTimeMillis()
) {
    fun formattedTimestamp(): String =
        SimpleDateFormat("MMM dd HH:mm:ss", Locale.US).format(Date(timestampMillis))
}

/**
 * Persistent searchable, filterable, exportable timeline across all redesigned JARVIS destinations:
 * Settings, Inventory, Management, Accessibility, and Security.
 */
class GlobalHistoryStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _events = MutableStateFlow(loadEvents())
    val events: StateFlow<List<GlobalHistoryEvent>> = _events.asStateFlow()

    fun record(
        domain: HistoryDomain,
        category: String,
        title: String,
        detail: String,
        targetArtifact: String = "",
        outcome: String = "COMPLETED"
    ): GlobalHistoryEvent {
        val entry = GlobalHistoryEvent(
            domain = domain,
            category = category.trim().ifBlank { domain.label },
            title = title.trim().take(120),
            detail = detail.trim().take(500),
            targetArtifact = targetArtifact.trim().take(160),
            outcome = outcome.trim().ifBlank { "COMPLETED" }
        )
        val updated = (listOf(entry) + _events.value).take(MAX_EVENTS)
        _events.value = updated
        persistEvents(updated)
        return entry
    }

    fun searchAndFilter(
        domain: HistoryDomain? = null,
        query: String = "",
        category: String? = null
    ): List<GlobalHistoryEvent> {
        val cleanQuery = query.trim().lowercase(Locale.ROOT)
        return _events.value.filter { item ->
            val domainMatch = domain == null || item.domain == domain
            val categoryMatch = category.isNullOrBlank() || item.category.equals(category, ignoreCase = true)
            val queryMatch = cleanQuery.isBlank() ||
                item.title.lowercase(Locale.ROOT).contains(cleanQuery) ||
                item.detail.lowercase(Locale.ROOT).contains(cleanQuery) ||
                item.category.lowercase(Locale.ROOT).contains(cleanQuery) ||
                item.targetArtifact.lowercase(Locale.ROOT).contains(cleanQuery) ||
                item.outcome.lowercase(Locale.ROOT).contains(cleanQuery)
            domainMatch && categoryMatch && queryMatch
        }
    }

    fun exportAsMarkdown(domain: HistoryDomain? = null, query: String = ""): String {
        val filtered = searchAndFilter(domain = domain, query = query)
        return buildString {
            appendLine("# J.A.R.V.I.S. ${domain?.label ?: "Global"} Activity History")
            appendLine("Generated: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
            appendLine("Total Records: ${filtered.size}")
            appendLine()
            if (filtered.isEmpty()) {
                appendLine("_No recorded events match this filter._")
            } else {
                filtered.forEach { ev ->
                    appendLine("- **[${ev.formattedTimestamp()}] [${ev.domain.label} / ${ev.category}] ${ev.title}** (${ev.outcome})")
                    if (ev.detail.isNotBlank()) appendLine("  - Detail: ${ev.detail}")
                    if (ev.targetArtifact.isNotBlank()) appendLine("  - Target: ${ev.targetArtifact}")
                }
            }
        }
    }

    fun clearDomain(domain: HistoryDomain? = null) {
        val updated = if (domain == null) emptyList() else _events.value.filterNot { it.domain == domain }
        _events.value = updated
        persistEvents(updated)
    }

    private fun persistEvents(list: List<GlobalHistoryEvent>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { ev ->
                arr.put(JSONObject().apply {
                    put("id", ev.id)
                    put("domain", ev.domain.name)
                    put("category", ev.category)
                    put("title", ev.title)
                    put("detail", ev.detail)
                    put("targetArtifact", ev.targetArtifact)
                    put("outcome", ev.outcome)
                    put("timestampMillis", ev.timestampMillis)
                })
            }
            prefs.edit().putString(KEY_HISTORY_JSON, arr.toString()).apply()
        }
    }

    private fun loadEvents(): List<GlobalHistoryEvent> {
        val raw = prefs.getString(KEY_HISTORY_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val dom = runCatching { HistoryDomain.valueOf(obj.optString("domain")) }.getOrNull()
                    ?: HistoryDomain.SETTINGS
                GlobalHistoryEvent(
                    id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                    domain = dom,
                    category = obj.optString("category", dom.label),
                    title = obj.optString("title"),
                    detail = obj.optString("detail"),
                    targetArtifact = obj.optString("targetArtifact"),
                    outcome = obj.optString("outcome", "COMPLETED"),
                    timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "jarvis_global_history_store"
        private const val KEY_HISTORY_JSON = "global_history_events_json"
        private const val MAX_EVENTS = 300
    }
}
