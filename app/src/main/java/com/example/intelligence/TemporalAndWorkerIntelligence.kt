package com.example.intelligence

import android.content.Context
import android.content.SharedPreferences
import com.example.model.JarvisSettingsState
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

data class EpisodicSurfaceRecord(
    val id: String = UUID.randomUUID().toString(),
    val surface: String,
    val topic: String,
    val summary: String,
    val mediaLabel: String? = null,
    val timestampMillis: Long = System.currentTimeMillis()
) {
    fun formattedTimestamp(): String =
        SimpleDateFormat("MMM d, yyyy 'at' h:mm a", Locale.US).format(Date(timestampMillis))
}

/**
 * Large cross-surface temporal memory store linking Main Chat, Study with J, Background Voice,
 * and shared photos/media/PDFs with exact date & time stamps so tapping J anywhere recalls prior discussions.
 */
class TemporalSurfaceMemoryStore private constructor(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private var cachedRecords: MutableList<EpisodicSurfaceRecord> = loadRecords().toMutableList()

    @Synchronized
    fun recordDiscussion(
        surface: String,
        topic: String,
        summary: String,
        mediaLabel: String? = null,
        timestampMillis: Long = System.currentTimeMillis()
    ): EpisodicSurfaceRecord {
        val cleanTopic = topic.trim().take(120).ifBlank { "General Discussion" }
        val cleanSummary = summary.trim().take(360)
        val entry = EpisodicSurfaceRecord(
            surface = surface.trim().ifBlank { "Main JARVIS" },
            topic = cleanTopic,
            summary = cleanSummary,
            mediaLabel = mediaLabel?.trim()?.takeIf { it.isNotBlank() }?.take(120),
            timestampMillis = timestampMillis
        )
        cachedRecords.add(0, entry)
        if (cachedRecords.size > MAX_RECORDS) {
            cachedRecords = cachedRecords.take(MAX_RECORDS).toMutableList()
        }
        persistRecords(cachedRecords)
        return entry
    }

    @Synchronized
    fun getRecentRecords(limit: Int = 10): List<EpisodicSurfaceRecord> =
        cachedRecords.take(limit)

    @Synchronized
    fun recallMatching(
        query: String,
        surfaceFilter: String? = null,
        mediaOnly: Boolean = false,
        limit: Int = 5
    ): List<EpisodicSurfaceRecord> {
        val cleanQuery = query.lowercase(Locale.ROOT)
        val tokens = cleanQuery.split(Regex("[^a-z0-9]+"))
            .filter {
                it.length >= 3 && it !in setOf(
                    "what", "did", "when", "where", "talk", "talked", "discuss", "discussed",
                    "about", "have", "with", "that", "this", "from", "study", "chat", "remember",
                    "last", "time", "earlier", "before", "show", "tell", "photo", "image", "picture"
                )
            }
            .toSet()

        val basePool = cachedRecords.filter { rec ->
            val surfaceOk = surfaceFilter == null || rec.surface.contains(surfaceFilter, ignoreCase = true)
            val mediaOk = !mediaOnly || !rec.mediaLabel.isNullOrBlank()
            surfaceOk && mediaOk
        }
        if (tokens.isEmpty()) return basePool.take(limit)

        val scored = basePool.map { rec ->
            val blob = "${rec.topic} ${rec.summary} ${rec.mediaLabel.orEmpty()}".lowercase(Locale.ROOT)
            val hits = tokens.count { tok -> blob.contains(tok) }
            rec to hits
        }
        val matched = scored.filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<EpisodicSurfaceRecord, Int>> { it.second }.thenByDescending { it.first.timestampMillis })
            .map { it.first }
        return if (matched.isNotEmpty()) matched.take(limit) else basePool.take(limit)
    }

    fun buildCrossSurfaceRecallReply(rawQuery: String, preferredAddress: String = "Sir"): String? {
        val lower = rawQuery.lowercase(Locale.ROOT)
        val mentionsMedia = lower.contains("picture") || lower.contains("photo") ||
            lower.contains("image") || lower.contains("media") || lower.contains("pdf")
        val asksRecall = lower.contains("what did we discuss") ||
            lower.contains("what we discussed") ||
            lower.contains("when did we talk") ||
            lower.contains("when did we discuss") ||
            lower.contains("remind me what we talked") ||
            lower.contains("what did we do in study") ||
            lower.contains("what did i send") ||
            lower.contains("picture i sent") ||
            lower.contains("photo i sent") ||
            lower.contains("media i sent") ||
            (mentionsMedia && (lower.contains("send") || lower.contains("sent") || lower.contains("upload") || lower.contains("share"))) ||
            (lower.contains("remember") && (lower.contains("study") || lower.contains("learn") || lower.contains("chat") || lower.contains("picture") || lower.contains("photo") || lower.contains("when")))

        if (!asksRecall) return null

        val surfaceFilter = when {
            lower.contains("study") || lower.contains("learn") -> "Study"
            lower.contains("chat") -> "Main"
            lower.contains("voice") || lower.contains("background") -> "Background"
            else -> null
        }
        val mediaOnly = lower.contains("picture") || lower.contains("photo") || lower.contains("image") || lower.contains("media")
        val hits = recallMatching(rawQuery, surfaceFilter = surfaceFilter, mediaOnly = mediaOnly, limit = 5)
        if (hits.isEmpty()) {
            return "I checked our timeline across Chat, Study & Learn, Media, and Background Voice, $preferredAddress, and haven't logged a matching topic there yet."
        }
        return buildString {
            append("Here is what we covered, $preferredAddress:\n")
            hits.forEach { rec ->
                val mediaTag = rec.mediaLabel?.let { " [Media: $it]" }.orEmpty()
                append("• **${rec.formattedTimestamp()}** (${rec.surface}$mediaTag) — **${rec.topic}**: ${rec.summary.take(150)}\n")
            }
        }.trim()
    }

    @Synchronized
    fun clearForTests() {
        cachedRecords.clear()
        prefs.edit().clear().apply()
    }

    private fun persistRecords(list: List<EpisodicSurfaceRecord>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { rec ->
                arr.put(JSONObject().apply {
                    put("id", rec.id)
                    put("surface", rec.surface)
                    put("topic", rec.topic)
                    put("summary", rec.summary)
                    if (!rec.mediaLabel.isNullOrBlank()) put("mediaLabel", rec.mediaLabel)
                    put("timestampMillis", rec.timestampMillis)
                })
            }
            prefs.edit().putString(KEY_RECORDS, arr.toString()).apply()
        }
    }

    private fun loadRecords(): List<EpisodicSurfaceRecord> {
        val raw = prefs.getString(KEY_RECORDS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                EpisodicSurfaceRecord(
                    id = o.optString("id"),
                    surface = o.optString("surface", "Main JARVIS"),
                    topic = o.optString("topic"),
                    summary = o.optString("summary"),
                    mediaLabel = o.optString("mediaLabel").takeIf { it.isNotBlank() },
                    timestampMillis = o.optLong("timestampMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "jarvis_episodic_surface_memory"
        private const val KEY_RECORDS = "episodic_records_v1"
        private const val MAX_RECORDS = 250

        @Volatile
        private var instance: TemporalSurfaceMemoryStore? = null

        fun getInstance(context: Context): TemporalSurfaceMemoryStore =
            instance ?: synchronized(this) {
                instance ?: TemporalSurfaceMemoryStore(context.applicationContext).also { instance = it }
            }
    }
}

enum class PermissionProposalKind {
    WORKER_AI,
    SELF_UPGRADE,
    SANDBOX_CODE
}

data class PendingPermissionProposal(
    val id: String = UUID.randomUUID().toString(),
    val kind: PermissionProposalKind,
    val title: String,
    val workerName: String = "",
    val workerRole: String = "",
    val workerInstructions: String = "",
    val allowedTools: List<String> = listOf("RESEARCH", "MEMORY"),
    val targetComponent: String = "",
    val changeSummary: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

/**
 * Proactive friend/resource advisor checking device storage, low battery, charging completion,
 * and late-night rest gently with anti-spam cooldowns.
 */
object JarvisProactiveResourceAdvisor {
    private const val PREFS_NAME = "jarvis_proactive_resource_advisor"
    private const val COOLDOWN_MS = 2L * 60L * 60L * 1000L

    fun evaluateProactiveAdvice(
        context: Context,
        snapshot: ResourceSnapshot,
        settings: JarvisSettingsState,
        nowMillis: Long = System.currentTimeMillis(),
        respectCooldown: Boolean = true
    ): String? {
        val addr = settings.preferredAddress.trim().ifBlank { "Sir" }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        fun canFire(tag: String): Boolean {
            if (!respectCooldown) return true
            val last = prefs.getLong("last_$tag", 0L)
            return (nowMillis - last) >= COOLDOWN_MS
        }

        fun markFired(tag: String) {
            prefs.edit().putLong("last_$tag", nowMillis).apply()
        }

        if (snapshot.batteryPercent in 1..15 && !snapshot.isCharging && canFire("low_bat")) {
            markFired("low_bat")
            return "Hey $addr, heads up — your battery is down to ${snapshot.batteryPercent}%. Want me to switch on Battery Saver for you?"
        }

        if (snapshot.freeStorageMb in 1L..650L && canFire("low_disk")) {
            markFired("low_disk")
            return "Quick storage check, $addr: you're down to ${snapshot.freeStorageMb} MB of free space. Ask me to scan duplicate files so we can free room safely."
        }

        if (snapshot.isCharging && snapshot.batteryPercent >= 96 && canFire("full_charge")) {
            markFired("full_charge")
            return "Nice! Your battery is at ${snapshot.batteryPercent}% and charging, $addr — you can unplug soon to keep the battery healthy."
        }

        val hour = Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.HOUR_OF_DAY)
        if ((hour == 23 || hour in 0..3) && canFire("late_night")) {
            markFired("late_night")
            return "It's getting late, $addr. Don't forget to grab some rest when you wrap up — I'll keep watch in the background!"
        }

        return null
    }
}
