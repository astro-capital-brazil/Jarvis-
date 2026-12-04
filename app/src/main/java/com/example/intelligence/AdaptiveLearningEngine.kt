package com.example.intelligence

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent adaptive behavioral learning store.
 * Learns reliable app packages, repeated command patterns, preferred study methods,
 * failure avoidance rules, and user feedback adjustments locally across sessions.
 * Never fabricates or claims fake neural network retraining.
 */
class AdaptiveLearningEngine(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "jarvis_adaptive_learning_store"
        private const val KEY_FREQ_MAP = "command_frequency_json"
        private const val KEY_PREFERRED_APPS = "preferred_apps_by_category_json"
        private const val KEY_RELIABLE_METHODS = "reliable_methods_json"
        private const val KEY_FAILED_METHODS = "failed_methods_json"
        private const val KEY_STYLE_CORRECTIONS = "style_corrections_json"
    }

    fun recordOutcome(
        command: String,
        intent: String,
        target: String,
        packageLaunched: String?,
        methodUsed: String,
        success: Boolean,
        failureRootCause: FailureRootCause
    ) {
        incrementCommandFrequency(intent.ifBlank { command.lowercase().take(40) })

        if (success) {
            if (!packageLaunched.isNullOrBlank()) {
                val categoryKey = inferCategoryKey(intent, target, command)
                if (categoryKey != null) {
                    setPreferredAppForCategory(categoryKey, packageLaunched)
                }
            }
            if (methodUsed.isNotBlank()) {
                saveReliableMethod(intent.ifBlank { target }, methodUsed)
            }
        } else {
            if (methodUsed.isNotBlank() && failureRootCause != FailureRootCause.NONE) {
                incrementMethodFailure("${intent.ifBlank { target }}|$methodUsed|${failureRootCause.name}")
            }
        }
    }

    fun getPreferredAppForCategory(categoryKey: String): String? {
        val map = loadStringMap(KEY_PREFERRED_APPS)
        return map[categoryKey.lowercase()]?.takeIf { it.isNotBlank() }
    }

    fun setPreferredAppForCategory(categoryKey: String, packageName: String) {
        val map = loadStringMap(KEY_PREFERRED_APPS).toMutableMap()
        map[categoryKey.lowercase()] = packageName
        saveStringMap(KEY_PREFERRED_APPS, map)
    }

    fun getReliableMethod(key: String): String? =
        loadStringMap(KEY_RELIABLE_METHODS)[key.lowercase()]?.takeIf { it.isNotBlank() }

    fun shouldAvoidMethod(intent: String, target: String, method: String): Boolean {
        val map = loadIntMap(KEY_FAILED_METHODS)
        val count = map["${intent.ifBlank { target }}|$method|${FailureRootCause.NOT_INSTALLED.name}".lowercase()] ?: 0
        return count >= 2
    }

    fun recordUserCorrection(note: String) {
        val clean = note.trim().take(180)
        if (clean.isBlank()) return
        val current = getStyleCorrections().toMutableList()
        current.removeAll { it.equals(clean, ignoreCase = true) }
        current.add(0, clean)
        val arr = JSONArray()
        current.take(15).forEach { arr.put(it) }
        prefs.edit().putString(KEY_STYLE_CORRECTIONS, arr.toString()).apply()
    }

    fun getStyleCorrections(): List<String> {
        val raw = prefs.getString(KEY_STYLE_CORRECTIONS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    fun getTopCommandPatterns(limit: Int = 5): List<Pair<String, Int>> {
        return loadIntMap(KEY_FREQ_MAP)
            .entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key to it.value }
    }

    fun buildAdaptiveContextSummary(): String {
        val preferred = loadStringMap(KEY_PREFERRED_APPS)
        val top = getTopCommandPatterns(3)
        val corrections = getStyleCorrections().take(4)
        val parts = mutableListOf<String>()
        if (preferred.isNotEmpty()) {
            parts.add("Preferred Apps: " + preferred.entries.joinToString(", ") { "${it.key}=${it.value}" })
        }
        if (top.isNotEmpty()) {
            parts.add("Frequent Habits: " + top.joinToString(", ") { "${it.first}(${it.second}x)" })
        }
        if (corrections.isNotEmpty()) {
            parts.add("User Corrections/Preferences: " + corrections.joinToString(" | "))
        }
        return parts.joinToString("\n")
    }

    private fun inferCategoryKey(intent: String, target: String, command: String): String? {
        val joined = "$intent $target $command".lowercase()
        return when {
            joined.contains("music") || joined.contains("spotify") || joined.contains("audiomack") ||
                joined.contains("boomplay") || joined.contains("player") -> "music"
            joined.contains("whatsapp") || joined.contains("messaging") -> "messaging"
            joined.contains("gallery") || joined.contains("photo") -> "gallery"
            joined.contains("browser") || joined.contains("chrome") -> "browser"
            else -> null
        }
    }

    private fun incrementCommandFrequency(key: String) {
        val norm = key.lowercase().trim()
        if (norm.isBlank()) return
        val map = loadIntMap(KEY_FREQ_MAP).toMutableMap()
        map[norm] = (map[norm] ?: 0) + 1
        saveIntMap(KEY_FREQ_MAP, map)
    }

    private fun saveReliableMethod(key: String, method: String) {
        val map = loadStringMap(KEY_RELIABLE_METHODS).toMutableMap()
        map[key.lowercase()] = method
        saveStringMap(KEY_RELIABLE_METHODS, map)
    }

    private fun incrementMethodFailure(compoundKey: String) {
        val map = loadIntMap(KEY_FAILED_METHODS).toMutableMap()
        val k = compoundKey.lowercase()
        map[k] = (map[k] ?: 0) + 1
        saveIntMap(KEY_FAILED_METHODS, map)
    }

    private fun loadStringMap(prefKey: String): Map<String, String> {
        val raw = prefs.getString(prefKey, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val out = mutableMapOf<String, String>()
            obj.keys().forEach { k -> out[k] = obj.optString(k) }
            out
        }.getOrDefault(emptyMap())
    }

    private fun saveStringMap(prefKey: String, map: Map<String, String>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(prefKey, obj.toString()).apply()
    }

    private fun loadIntMap(prefKey: String): Map<String, Int> {
        val raw = prefs.getString(prefKey, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val out = mutableMapOf<String, Int>()
            obj.keys().forEach { k -> out[k] = obj.optInt(k, 0) }
            out
        }.getOrDefault(emptyMap())
    }

    private fun saveIntMap(prefKey: String, map: Map<String, Int>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(prefKey, obj.toString()).apply()
    }
}
