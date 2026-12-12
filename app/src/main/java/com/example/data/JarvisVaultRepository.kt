package com.example.data

import android.content.Context
import com.example.model.CallButlerLog
import com.example.model.ChatMessageRecord
import com.example.model.CreationItem
import com.example.model.EmergencyProfile
import com.example.model.ExamResultItem
import com.example.model.ExpenseItem
import com.example.model.FavouriteMediaItem
import com.example.model.HealthSleepLog
import com.example.model.JarvisMode
import com.example.model.JarvisSettingsState
import com.example.model.MessageSender
import com.example.model.PdfVaultItem
import com.example.model.ScamAlertItem
import com.example.model.TimelineEntry
import com.example.model.VoicePersona
import com.example.model.VoiceSpeed
import com.example.model.VoiceStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class JarvisVaultRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("jarvis_vault_store", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_PDFS = "vault_pdfs_json"
        private const val KEY_TIMELINE = "vault_timeline_json"
        private const val KEY_FAVOURITES = "vault_favourites_json"
        private const val KEY_EXPENSES = "vault_expenses_json"
        private const val KEY_CREATIONS = "vault_creations_json"
        private const val KEY_EXAM_RESULTS = "vault_exam_results_json"
        private const val KEY_CALL_LOGS = "vault_call_butler_json"
        private const val KEY_SLEEP_LOGS = "vault_sleep_logs_json"
        private const val KEY_SCAM_ALERTS = "vault_scam_alerts_json"
        private const val KEY_EMERGENCY_PROFILE = "vault_emergency_profile_json"
        private const val KEY_MORNING_ENABLED = "setting_morning_enabled"
        private const val KEY_MORNING_HOUR = "setting_morning_hour"
        private const val KEY_MORNING_MIN = "setting_morning_min"
        private const val KEY_VOICE_SPEED = "setting_voice_speed"
        private const val KEY_VOICE_STYLE = "setting_voice_style"
        private const val KEY_VOICE_PERSONA = "setting_voice_persona"
        private const val KEY_HANDS_FREE = "setting_hands_free"
        private const val KEY_LAST_GREETED_DATE = "setting_last_greeted_date"
        private const val KEY_ALWAYS_LISTENING = "setting_always_listening"
        private const val KEY_FLOATING_ORB = "setting_floating_orb_enabled"
        private const val KEY_SIRI_WAKE_OVERLAY = "setting_siri_wake_overlay"
        private const val KEY_CALL_BUTLER = "setting_call_butler"
        private const val KEY_AUTOPILOT_SILENT = "setting_autopilot_class_silent"
        private const val KEY_AUTOPILOT_ENABLED = "setting_autopilot_enabled"
        private const val KEY_AUTO_OFF_IDLE_DATA = "setting_auto_off_idle_data"
        private const val KEY_AUTO_OFF_UNUSED_RADIOS = "setting_auto_off_unused_radios"
        private const val KEY_OFFLINE_MODE_FORCED = "setting_offline_mode_forced"
        private const val KEY_VOICE_LOCK_PHRASE = "setting_voice_lock_phrase"
        private const val KEY_MONTHLY_BUDGET = "setting_monthly_budget"
        private const val KEY_PENDING_UNLOCK_GREET = "pending_unlock_greet"
        private const val KEY_CACHED_WEATHER = "cached_gombe_yola_weather"
        private const val KEY_LAST_INTERACTION = "last_interaction_millis"
        private const val KEY_CACHED_TIMETABLE = "cached_timetable_snapshot_json"
        private const val KEY_AUTOPILOT_LOGS = "autopilot_logs_json"
        private const val KEY_MIGRATED_EN_V2 = "migrated_en_v2"
        private const val KEY_SILENT_HUD = "setting_silent_hud"
        private const val KEY_GENERAL_MEMORY = "vault_general_memory_json"
        private const val KEY_AUTONOMY_LEVEL = "setting_autonomy_level"
        private const val KEY_REMINDER_LEAD_MINUTES = "setting_reminder_lead_minutes"
        private const val KEY_AMBIENT_ALERTS = "setting_ambient_alerts"
        private const val KEY_AMBIENT_STORAGE = "setting_ambient_storage"
        private const val KEY_CROSS_DEVICE_RELAY = "setting_cross_device_relay"
        private const val KEY_FIRED_REMINDER_KEYS = "fired_schedule_reminder_keys"
        private const val KEY_LAST_USER_ID = "last_authenticated_user_id"
        private const val KEY_PREFERRED_ADDRESS = "setting_preferred_address"
        private const val KEY_LOW_BATTERY_THRESHOLD = "setting_low_battery_threshold"
        private const val KEY_QUIET_HOURS_ENABLED = "setting_quiet_hours_enabled"
        private const val KEY_QUIET_START_HOUR = "setting_quiet_start_hour"
        private const val KEY_QUIET_END_HOUR = "setting_quiet_end_hour"
        private const val KEY_ANNOUNCE_WHEN_LOCKED = "setting_announce_when_locked"
        private const val KEY_SUPPRESS_CHARGER_SPAM = "setting_suppress_charger_spam"
        private const val KEY_SUPPRESS_MEDIA_SPAM = "setting_suppress_media_spam"
        private const val KEY_UI_LAYOUT_CONFIG = "jarvis_ui_layout_config_json"
        private const val KEY_UI_LAYOUT_PREV_CONFIG = "jarvis_ui_layout_prev_config_json"
        private const val KEY_SAVED_CHAT_SESSIONS = "jarvis_saved_chat_sessions_json"
        private const val KEY_BATTERY_LOW_CYCLE_WARNED = "battery_low_cycle_warned"
        private const val KEY_LAST_BIWEEKLY_BACKUP = "last_biweekly_backup_millis"
        private const val KEY_LAST_NIGHT_REVIEW_DATE = "last_night_review_date"

        @Volatile
        private var instance: JarvisVaultRepository? = null

        fun getInstance(context: Context): JarvisVaultRepository =
            instance ?: synchronized(this) {
                instance ?: JarvisVaultRepository(context.applicationContext).also { instance = it }
            }
    }

    typealias GeneralInteractionRecord = com.example.model.GeneralInteractionRecord

    private val _pdfs = MutableStateFlow(loadPdfs())
    val pdfs: StateFlow<List<PdfVaultItem>> = _pdfs.asStateFlow()

    private val _timeline = MutableStateFlow(loadTimeline())
    val timeline: StateFlow<List<TimelineEntry>> = _timeline.asStateFlow()

    private val _favourites = MutableStateFlow(loadFavourites())
    val favourites: StateFlow<List<FavouriteMediaItem>> = _favourites.asStateFlow()

    private val _expenses = MutableStateFlow(loadExpenses())
    val expenses: StateFlow<List<ExpenseItem>> = _expenses.asStateFlow()

    private val _creations = MutableStateFlow(loadCreations())
    val creations: StateFlow<List<CreationItem>> = _creations.asStateFlow()

    private val _examResults = MutableStateFlow(loadExamResults())
    val examResults: StateFlow<List<ExamResultItem>> = _examResults.asStateFlow()

    private val _callButlerLogs = MutableStateFlow(loadCallButlerLogs())
    val callButlerLogs: StateFlow<List<CallButlerLog>> = _callButlerLogs.asStateFlow()

    private val _sleepLogs = MutableStateFlow(loadSleepLogs())
    val sleepLogs: StateFlow<List<HealthSleepLog>> = _sleepLogs.asStateFlow()

    private val _scamAlerts = MutableStateFlow(loadScamAlerts())
    val scamAlerts: StateFlow<List<ScamAlertItem>> = _scamAlerts.asStateFlow()

    private val _emergencyProfile = MutableStateFlow(loadEmergencyProfile())
    val emergencyProfile: StateFlow<EmergencyProfile> = _emergencyProfile.asStateFlow()

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<JarvisSettingsState> = _settings.asStateFlow()

    private val _autopilotLogs = MutableStateFlow(loadAutopilotLogs())
    val autopilotLogs: StateFlow<List<String>> = _autopilotLogs.asStateFlow()

    fun touchInteraction() {
        prefs.edit().putLong(KEY_LAST_INTERACTION, System.currentTimeMillis()).apply()
    }

    fun getLastInteractionMillis(): Long =
        prefs.getLong(KEY_LAST_INTERACTION, System.currentTimeMillis())

    private val _uiLayoutConfig = MutableStateFlow(loadUiLayoutConfig())
    val uiLayoutConfig: StateFlow<com.example.model.JarvisUiLayoutConfig> = _uiLayoutConfig.asStateFlow()

    private val _savedChatSessions = MutableStateFlow(loadSavedChatSessions())
    val savedChatSessions: StateFlow<List<com.example.model.SavedChatSession>> = _savedChatSessions.asStateFlow()

    fun getPreferredAddress(): String {
        val raw = prefs.getString(KEY_PREFERRED_ADDRESS, "Sir")?.trim().orEmpty()
        return raw.ifBlank { "Sir" }
    }

    fun setPreferredAddress(newAddress: String) {
        val clean = newAddress.trim().take(36).ifBlank { "Sir" }
        prefs.edit().putString(KEY_PREFERRED_ADDRESS, clean).apply()
        updateSettings { it.copy(preferredAddress = clean) }
    }

    fun wasLowBatteryWarnedThisCycle(): Boolean =
        prefs.getBoolean(KEY_BATTERY_LOW_CYCLE_WARNED, false)

    fun setLowBatteryWarnedThisCycle(warned: Boolean) {
        prefs.edit().putBoolean(KEY_BATTERY_LOW_CYCLE_WARNED, warned).apply()
    }

    fun getCachedWeather(): String =
        prefs.getString(KEY_CACHED_WEATHER, "Weather unavailable — sync location or ask online")
            ?: "Weather unavailable — sync location or ask online"

    fun saveCachedWeather(summary: String) {
        prefs.edit().putString(KEY_CACHED_WEATHER, summary).apply()
    }

    fun logAutopilotAction(actionText: String) {
        val stamp = SimpleDateFormat("h:mm a", Locale.US).format(Date())
        val line = "[$stamp] $actionText"
        val updated = (listOf(line) + _autopilotLogs.value).take(30)
        _autopilotLogs.value = updated
        val arr = JSONArray()
        updated.forEach { arr.put(it) }
        prefs.edit().putString(KEY_AUTOPILOT_LOGS, arr.toString()).apply()
    }

    private fun loadAutopilotLogs(): List<String> {
        val raw = prefs.getString(KEY_AUTOPILOT_LOGS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    fun saveTimetableSnapshot(entries: List<com.example.model.TimetableEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("userId", e.userId)
                put("courseCode", e.courseCode)
                put("dayOfWeek", e.dayOfWeek)
                put("timeLabel", e.timeLabel)
                put("venue", e.venue)
                put("lecturer", e.lecturer)
                put("expiresAtMillis", e.expiresAtMillis)
            })
        }
        prefs.edit().putString(KEY_CACHED_TIMETABLE, arr.toString()).apply()
    }

    fun getCachedTimetableSnapshot(): List<com.example.model.TimetableEntry> {
        val raw = prefs.getString(KEY_CACHED_TIMETABLE, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                com.example.model.TimetableEntry(
                    id = obj.optString("id"),
                    userId = obj.optString("userId"),
                    courseCode = obj.optString("courseCode"),
                    dayOfWeek = obj.optString("dayOfWeek"),
                    timeLabel = obj.optString("timeLabel"),
                    venue = obj.optString("venue"),
                    lecturer = obj.optString("lecturer"),
                    expiresAtMillis = obj.optLong("expiresAtMillis", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun loadTimetableSnapshot(): List<com.example.model.TimetableEntry> = getCachedTimetableSnapshot()

    fun upsertLocalTimetableEntries(newEntries: List<com.example.model.TimetableEntry>): List<com.example.model.TimetableEntry> {
        if (newEntries.isEmpty()) return emptyList()
        val existing = getCachedTimetableSnapshot().toMutableList()
        val existingKeys = existing.map {
            "${it.courseCode.lowercase().trim()}|${it.dayOfWeek.lowercase().trim()}|${it.timeLabel.lowercase().trim()}"
        }.toMutableSet()
        val added = mutableListOf<com.example.model.TimetableEntry>()
        newEntries.forEach { entry ->
            val key = "${entry.courseCode.lowercase().trim()}|${entry.dayOfWeek.lowercase().trim()}|${entry.timeLabel.lowercase().trim()}"
            if (existingKeys.add(key)) {
                existing.add(entry)
                added.add(entry)
            }
        }
        if (added.isNotEmpty()) {
            saveTimetableSnapshot(existing)
        }
        return added
    }

    fun pruneExpiredLocalTimetableEntries(nowMillis: Long = System.currentTimeMillis()): List<com.example.model.TimetableEntry> {
        val current = getCachedTimetableSnapshot()
        val result = com.example.intelligence.ScheduleAndCalendarEngine.pruneExpiredSchedules(current, nowMillis)
        if (result.removedEntries.isNotEmpty()) {
            saveTimetableSnapshot(result.activeEntries)
        }
        return result.removedEntries
    }

    fun purgeSpuriousCachedTimetableEntries() {
        val current = getCachedTimetableSnapshot()
        if (current.isEmpty()) return
        val filtered = current.filterNot {
            it.lecturer.equals("Screen Watcher", ignoreCase = true) ||
                it.lecturer.equals("Auto-Captured", ignoreCase = true) ||
                it.courseCode.equals("Captured Schedule", ignoreCase = true)
        }
        if (filtered.size != current.size) {
            saveTimetableSnapshot(filtered)
        }
    }

    fun getLastNightReviewDate(): String =
        prefs.getString(KEY_LAST_NIGHT_REVIEW_DATE, "").orEmpty()

    fun markNightReviewDone(dateStr: String) {
        prefs.edit().putString(KEY_LAST_NIGHT_REVIEW_DATE, dateStr).apply()
    }

    fun loadFiredReminderKeys(): Set<String> {
        val raw = prefs.getString(KEY_FIRED_REMINDER_KEYS, null) ?: return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }.toSet()
        }.getOrDefault(emptySet())
    }

    fun saveFiredReminderKeys(keys: Set<String>) {
        val arr = JSONArray()
        keys.toList().takeLast(200).forEach { arr.put(it) }
        prefs.edit().putString(KEY_FIRED_REMINDER_KEYS, arr.toString()).apply()
    }

    fun saveLastUserId(uid: String) {
        if (uid.isNotBlank()) prefs.edit().putString(KEY_LAST_USER_ID, uid).apply()
    }

    fun loadLastUserId(): String = prefs.getString(KEY_LAST_USER_ID, "").orEmpty()

    // --- PDF VAULT ---
    fun upsertPdf(item: PdfVaultItem) {
        val current = _pdfs.value.toMutableList()
        val idx = current.indexOfFirst { it.id == item.id }
        if (idx >= 0) {
            current[idx] = item
        } else {
            current.add(0, item)
        }
        _pdfs.value = current
        savePdfs(current)
    }

    fun updatePdfProgress(pdfId: String, progressPercent: Int) {
        val clamped = progressPercent.coerceIn(0, 100)
        val updated = _pdfs.value.map {
            if (it.id == pdfId) it.copy(progressPercent = clamped) else it
        }
        _pdfs.value = updated
        savePdfs(updated)
    }

    fun setPdfReminder(pdfId: String, triggerAtMillis: Long, label: String) {
        val updated = _pdfs.value.map {
            if (it.id == pdfId) {
                it.copy(
                    reminderTimeMillis = triggerAtMillis,
                    reminderLabel = label,
                    reminderFired = false
                )
            } else it
        }
        _pdfs.value = updated
        savePdfs(updated)
    }

    fun markPdfReminderFired(pdfId: String) {
        val updated = _pdfs.value.map {
            if (it.id == pdfId) it.copy(reminderFired = true) else it
        }
        _pdfs.value = updated
        savePdfs(updated)
    }

    fun deletePdf(pdfId: String) {
        val target = _pdfs.value.firstOrNull { it.id == pdfId }
        if (target != null && target.filePath.isNotBlank()) {
            runCatching { java.io.File(target.filePath).delete() }
        }
        val updated = _pdfs.value.filterNot { it.id == pdfId }
        _pdfs.value = updated
        savePdfs(updated)
    }

    fun findPdfByHint(hint: String?): PdfVaultItem? {
        val list = _pdfs.value
        if (list.isEmpty()) return null
        if (hint.isNullOrBlank()) return list.firstOrNull()
        val lower = hint.lowercase()
        return list.firstOrNull {
            lower.contains(it.title.lowercase()) ||
                lower.contains(it.subject.lowercase()) ||
                it.title.lowercase().split(" ", "_", "-").any { token ->
                    token.length >= 3 && lower.contains(token)
                }
        } ?: list.firstOrNull()
    }

    fun mergeRestoredPdfs(remotePdfs: List<PdfVaultItem>) {
        if (remotePdfs.isEmpty()) return
        val existingIds = _pdfs.value.map { it.id }.toSet()
        val combined = _pdfs.value.toMutableList()
        remotePdfs.forEach { remote ->
            if (remote.id !in existingIds) {
                combined.add(remote)
            }
        }
        val sorted = combined.sortedByDescending { it.createdAtMillis }
        _pdfs.value = sorted
        savePdfs(sorted)
    }

    // --- TIMELINE MEMORY ---
    fun logTimeline(
        topic: String,
        category: String,
        summary: String,
        struggleNote: String = "",
        passedNote: String = ""
    ) {
        val now = Date()
        val dateLabel = SimpleDateFormat("dd MMM yyyy", Locale.US).format(now)
        val timeLabel = SimpleDateFormat("h:mm a", Locale.US).format(now)
        val entry = TimelineEntry(
            id = UUID.randomUUID().toString(),
            topic = topic.take(100),
            category = category.take(40),
            summary = summary.take(300),
            struggleNote = struggleNote.take(180),
            passedNote = passedNote.take(180),
            dateLabel = dateLabel,
            timeLabel = timeLabel,
            timestampMillis = now.time
        )
        val updated = (listOf(entry) + _timeline.value).take(250)
        _timeline.value = updated
        saveTimeline(updated)
    }

    fun mergeRestoredTimeline(remoteEntries: List<TimelineEntry>) {
        if (remoteEntries.isEmpty()) return
        val existingIds = _timeline.value.map { it.id }.toSet()
        val combined = (_timeline.value + remoteEntries.filter { it.id !in existingIds })
            .sortedByDescending { it.timestampMillis }
            .take(250)
        _timeline.value = combined
        saveTimeline(combined)
    }

    // --- FAVOURITES ---
    fun addFavourite(title: String, artist: String = "Unknown Artist", sourceApp: String = "Music Player") {
        val cleanTitle = title.trim().ifBlank { "Favourite Track" }
        val exists = _favourites.value.any { it.title.equals(cleanTitle, ignoreCase = true) }
        if (exists) return
        val item = FavouriteMediaItem(
            id = UUID.randomUUID().toString(),
            title = cleanTitle.take(120),
            artist = artist.ifBlank { "Unknown Artist" }.take(100),
            sourceApp = sourceApp.take(60),
            createdAtMillis = System.currentTimeMillis()
        )
        val updated = listOf(item) + _favourites.value
        _favourites.value = updated
        saveFavourites(updated)
    }

    fun deleteFavourite(id: String) {
        val updated = _favourites.value.filterNot { it.id == id }
        _favourites.value = updated
        saveFavourites(updated)
    }

    fun mergeRestoredFavourites(remoteFavs: List<FavouriteMediaItem>) {
        if (remoteFavs.isEmpty()) return
        val existingTitles = _favourites.value.map { it.title.lowercase() }.toSet()
        val combined = (_favourites.value + remoteFavs.filter { it.title.lowercase() !in existingTitles })
            .sortedByDescending { it.createdAtMillis }
        _favourites.value = combined
        saveFavourites(combined)
    }

    // --- SETTINGS & UNLOCK GREETING ---
    fun updateSettings(transform: (JarvisSettingsState) -> JarvisSettingsState) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putBoolean(KEY_MORNING_ENABLED, next.morningGreetingEnabled)
            .putInt(KEY_MORNING_HOUR, next.greetingStartHour)
            .putInt(KEY_MORNING_MIN, next.greetingStartMinute)
            .putString(KEY_VOICE_SPEED, next.voiceSpeed.name)
            .putString(KEY_VOICE_STYLE, next.voiceStyle.name)
            .putString(KEY_VOICE_PERSONA, next.voicePersona.name)
            .putBoolean(KEY_HANDS_FREE, next.handsFreeModeEnabled)
            .putString(KEY_LAST_GREETED_DATE, next.lastMorningGreetingDate)
            .putBoolean(KEY_ALWAYS_LISTENING, next.alwaysListeningEnabled)
            .putBoolean(KEY_FLOATING_ORB, next.floatingOrbEnabled)
            .putBoolean(KEY_SIRI_WAKE_OVERLAY, next.siriWakeOverlayEnabled)
            .putBoolean(KEY_CALL_BUTLER, next.callButlerEnabled)
            .putBoolean(KEY_AUTOPILOT_SILENT, next.autopilotClassSilentEnabled)
            .putBoolean(KEY_AUTOPILOT_ENABLED, next.autopilotEnabled)
            .putString(KEY_AUTONOMY_LEVEL, next.autonomyLevel.name)
            .putBoolean(KEY_AUTO_OFF_IDLE_DATA, next.autoOffIdleDataEnabled)
            .putBoolean(KEY_AUTO_OFF_UNUSED_RADIOS, next.autoOffUnusedRadiosEnabled)
            .putBoolean(KEY_OFFLINE_MODE_FORCED, next.offlineModeForced)
            .putString(KEY_VOICE_LOCK_PHRASE, next.voiceLockPassphrase)
            .putFloat(KEY_MONTHLY_BUDGET, next.monthlyBudgetNaira.toFloat())
            .putString(KEY_REMINDER_LEAD_MINUTES, next.reminderLeadMinutes.sortedDescending().joinToString(","))
            .putBoolean(KEY_AMBIENT_ALERTS, next.ambientAlertsEnabled)
            .putBoolean(KEY_AMBIENT_STORAGE, next.ambientStorageAlertsEnabled)
            .putBoolean(KEY_CROSS_DEVICE_RELAY, next.crossDeviceRelayEnabled)
            .putString(KEY_PREFERRED_ADDRESS, next.preferredAddress.ifBlank { "Sir" })
            .putInt(KEY_LOW_BATTERY_THRESHOLD, next.lowBatteryThresholdPercent.coerceIn(5, 50))
            .putBoolean(KEY_QUIET_HOURS_ENABLED, next.quietHoursEnabled)
            .putInt(KEY_QUIET_START_HOUR, next.quietStartHour.coerceIn(0, 23))
            .putInt(KEY_QUIET_END_HOUR, next.quietEndHour.coerceIn(0, 23))
            .putBoolean(KEY_ANNOUNCE_WHEN_LOCKED, next.announceNotificationsWhenLocked)
            .putBoolean(KEY_SUPPRESS_CHARGER_SPAM, next.suppressChargerSpam)
            .putBoolean(KEY_SUPPRESS_MEDIA_SPAM, next.suppressMediaPlaybackSpam)
            .apply()
    }

    fun getVoiceSpeedRate(): Float = _settings.value.voiceSpeed.rate

    fun markDeviceUnlockedNow() {
        val now = Calendar.getInstance()
        val st = _settings.value
        if (!st.morningGreetingEnabled) return
        val afterStartTime = (now.get(Calendar.HOUR_OF_DAY) > st.greetingStartHour) ||
            (now.get(Calendar.HOUR_OF_DAY) == st.greetingStartHour && now.get(Calendar.MINUTE) >= st.greetingStartMinute)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now.time)
        if (afterStartTime && st.lastMorningGreetingDate != today) {
            prefs.edit().putBoolean(KEY_PENDING_UNLOCK_GREET, true).apply()
        }
    }

    fun shouldGreetOnUnlockNow(): Boolean {
        val now = Calendar.getInstance()
        val st = _settings.value
        if (!st.morningGreetingEnabled) return false
        val afterStartTime = (now.get(Calendar.HOUR_OF_DAY) > st.greetingStartHour) ||
            (now.get(Calendar.HOUR_OF_DAY) == st.greetingStartHour && now.get(Calendar.MINUTE) >= st.greetingStartMinute)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now.time)
        return afterStartTime && st.lastMorningGreetingDate != today
    }

    fun markGreetedToday() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        prefs.edit().putBoolean(KEY_PENDING_UNLOCK_GREET, false).apply()
        updateSettings { it.copy(lastMorningGreetingDate = today) }
    }

    private val _generalMemory = MutableStateFlow(loadGeneralMemory())
    val generalMemory: StateFlow<List<GeneralInteractionRecord>> = _generalMemory.asStateFlow()

    fun logGeneralInteraction(category: String, summary: String, appName: String = "", targetName: String = "") {
        val item = GeneralInteractionRecord(
            id = UUID.randomUUID().toString(),
            category = category,
            summary = summary.take(120),
            appName = appName,
            targetName = targetName,
            timestampMillis = System.currentTimeMillis()
        )
        val updated = (listOf(item) + _generalMemory.value).take(50)
        _generalMemory.value = updated
        val arr = JSONArray()
        updated.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("category", r.category)
                put("summary", r.summary)
                put("appName", r.appName)
                put("targetName", r.targetName)
                put("timestampMillis", r.timestampMillis)
            })
        }
        prefs.edit().putString(KEY_GENERAL_MEMORY, arr.toString()).apply()
    }

    private fun loadGeneralMemory(): List<GeneralInteractionRecord> {
        val raw = prefs.getString(KEY_GENERAL_MEMORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                GeneralInteractionRecord(
                    id = obj.optString("id"),
                    category = obj.optString("category"),
                    summary = obj.optString("summary"),
                    appName = obj.optString("appName"),
                    targetName = obj.optString("targetName"),
                    timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    fun resolveContextReference(phrase: String): Pair<String?, String?> {
        val lower = phrase.lowercase()
        val history = _generalMemory.value
        if (history.isEmpty()) return null to null
        val last = history.first()
        return when {
            lower.contains("it") || lower.contains("that") || lower.contains("continue") || lower.contains("play") -> {
                last.appName to last.targetName.ifBlank { last.summary }
            }
            lower.contains("him") || lower.contains("her") || lower.contains("back") || lower.contains("call") -> {
                null to last.targetName.ifBlank { last.summary }
            }
            else -> last.appName to last.targetName
        }
    }

    fun toggleSilentHud(enabled: Boolean) {
        updateSettings { it.copy(silentHudEnabled = enabled) }
        prefs.edit().putBoolean(KEY_SILENT_HUD, enabled).apply()
    }

    // --- JSON SERIALIZATION ---
    fun loadSettings(): JarvisSettingsState = JarvisSettingsState(
        morningGreetingEnabled = prefs.getBoolean(KEY_MORNING_ENABLED, true),
        greetingStartHour = prefs.getInt(KEY_MORNING_HOUR, 6),
        greetingStartMinute = prefs.getInt(KEY_MORNING_MIN, 0),
        voiceSpeed = VoiceSpeed.fromRaw(prefs.getString(KEY_VOICE_SPEED, VoiceSpeed.NORMAL.name)),
        voiceStyle = run {
            if (!prefs.getBoolean(KEY_MIGRATED_EN_V2, false)) {
                prefs.edit()
                    .putString(KEY_VOICE_STYLE, VoiceStyle.ENGLISH.name)
                    .putBoolean(KEY_MIGRATED_EN_V2, true)
                    .apply()
                VoiceStyle.ENGLISH
            } else {
                VoiceStyle.fromRaw(prefs.getString(KEY_VOICE_STYLE, VoiceStyle.ENGLISH.name))
            }
        },
        voicePersona = VoicePersona.fromRaw(prefs.getString(KEY_VOICE_PERSONA, VoicePersona.MCU_BRITISH_MALE.name)),
        handsFreeModeEnabled = prefs.getBoolean(KEY_HANDS_FREE, false),
        lastMorningGreetingDate = prefs.getString(KEY_LAST_GREETED_DATE, "") ?: "",
        alwaysListeningEnabled = prefs.getBoolean(KEY_ALWAYS_LISTENING, false),
        floatingOrbEnabled = prefs.getBoolean(KEY_FLOATING_ORB, true),
        siriWakeOverlayEnabled = prefs.getBoolean(KEY_SIRI_WAKE_OVERLAY, true),
        silentHudEnabled = prefs.getBoolean(KEY_SILENT_HUD, true),
        callButlerEnabled = prefs.getBoolean(KEY_CALL_BUTLER, true),
        autopilotClassSilentEnabled = prefs.getBoolean(KEY_AUTOPILOT_SILENT, true),
        autopilotEnabled = prefs.getBoolean(KEY_AUTOPILOT_ENABLED, true),
        autonomyLevel = com.example.intelligence.AutonomyLevel.fromRaw(prefs.getString(KEY_AUTONOMY_LEVEL, null)),
        autoOffIdleDataEnabled = prefs.getBoolean(KEY_AUTO_OFF_IDLE_DATA, true),
        autoOffUnusedRadiosEnabled = prefs.getBoolean(KEY_AUTO_OFF_UNUSED_RADIOS, true),
        offlineModeForced = prefs.getBoolean(KEY_OFFLINE_MODE_FORCED, false),
        voiceLockPassphrase = prefs.getString(KEY_VOICE_LOCK_PHRASE, "") ?: "",
        monthlyBudgetNaira = prefs.getFloat(KEY_MONTHLY_BUDGET, 45000f).toDouble(),
        reminderLeadMinutes = parseLeadMinutes(prefs.getString(KEY_REMINDER_LEAD_MINUTES, "60,30,15,10,5")),
        ambientAlertsEnabled = prefs.getBoolean(KEY_AMBIENT_ALERTS, true),
        ambientStorageAlertsEnabled = prefs.getBoolean(KEY_AMBIENT_STORAGE, true),
        crossDeviceRelayEnabled = prefs.getBoolean(KEY_CROSS_DEVICE_RELAY, false),
        preferredAddress = prefs.getString(KEY_PREFERRED_ADDRESS, "Sir")?.takeIf { it.isNotBlank() } ?: "Sir",
        lowBatteryThresholdPercent = prefs.getInt(KEY_LOW_BATTERY_THRESHOLD, 20).coerceIn(5, 50),
        quietHoursEnabled = prefs.getBoolean(KEY_QUIET_HOURS_ENABLED, false),
        quietStartHour = prefs.getInt(KEY_QUIET_START_HOUR, 23).coerceIn(0, 23),
        quietEndHour = prefs.getInt(KEY_QUIET_END_HOUR, 6).coerceIn(0, 23),
        announceNotificationsWhenLocked = prefs.getBoolean(KEY_ANNOUNCE_WHEN_LOCKED, false),
        suppressChargerSpam = prefs.getBoolean(KEY_SUPPRESS_CHARGER_SPAM, true),
        suppressMediaPlaybackSpam = prefs.getBoolean(KEY_SUPPRESS_MEDIA_SPAM, true)
    )

    private fun parseLeadMinutes(raw: String?): Set<Int> {
        val parsed = raw.orEmpty()
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..180 }
            .toSet()
        return parsed.ifEmpty { setOf(60, 30, 15, 10, 5) }
    }

    private fun savePdfs(list: List<PdfVaultItem>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("subject", item.subject)
                    put("filePath", item.filePath)
                    put("summaryText", item.summaryText)
                    put("extractedContent", item.extractedContent.take(15000))
                    put("pageCount", item.pageCount)
                    put("progressPercent", item.progressPercent)
                    if (item.reminderTimeMillis != null) put("reminderTimeMillis", item.reminderTimeMillis)
                    if (item.reminderLabel != null) put("reminderLabel", item.reminderLabel)
                    put("reminderFired", item.reminderFired)
                    put("isHandwrittenNote", item.isHandwrittenNote)
                    put("createdAtMillis", item.createdAtMillis)
                }
            )
        }
        prefs.edit().putString(KEY_PDFS, arr.toString()).apply()
    }

    private fun loadPdfs(): List<PdfVaultItem> {
        val raw = prefs.getString(KEY_PDFS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                PdfVaultItem(
                    id = obj.optString("id"),
                    title = obj.optString("title"),
                    subject = obj.optString("subject", "Mechanical Eng"),
                    filePath = obj.optString("filePath"),
                    summaryText = obj.optString("summaryText"),
                    extractedContent = obj.optString("extractedContent"),
                    pageCount = obj.optInt("pageCount", 1),
                    progressPercent = obj.optInt("progressPercent", 0),
                    reminderTimeMillis = if (obj.has("reminderTimeMillis")) obj.getLong("reminderTimeMillis") else null,
                    reminderLabel = obj.optString("reminderLabel").takeIf { it.isNotBlank() },
                    reminderFired = obj.optBoolean("reminderFired", false),
                    isHandwrittenNote = obj.optBoolean("isHandwrittenNote", false),
                    createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveTimeline(list: List<TimelineEntry>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("topic", item.topic)
                    put("category", item.category)
                    put("summary", item.summary)
                    put("struggleNote", item.struggleNote)
                    put("passedNote", item.passedNote)
                    put("dateLabel", item.dateLabel)
                    put("timeLabel", item.timeLabel)
                    put("timestampMillis", item.timestampMillis)
                }
            )
        }
        prefs.edit().putString(KEY_TIMELINE, arr.toString()).apply()
    }

    private fun loadTimeline(): List<TimelineEntry> {
        val raw = prefs.getString(KEY_TIMELINE, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                TimelineEntry(
                    id = obj.optString("id"),
                    topic = obj.optString("topic"),
                    category = obj.optString("category"),
                    summary = obj.optString("summary"),
                    struggleNote = obj.optString("struggleNote"),
                    passedNote = obj.optString("passedNote"),
                    dateLabel = obj.optString("dateLabel"),
                    timeLabel = obj.optString("timeLabel"),
                    timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveFavourites(list: List<FavouriteMediaItem>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("artist", item.artist)
                    put("sourceApp", item.sourceApp)
                    put("createdAtMillis", item.createdAtMillis)
                }
            )
        }
        prefs.edit().putString(KEY_FAVOURITES, arr.toString()).apply()
    }

    private fun loadFavourites(): List<FavouriteMediaItem> {
        val raw = prefs.getString(KEY_FAVOURITES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                FavouriteMediaItem(
                    id = obj.optString("id"),
                    title = obj.optString("title"),
                    artist = obj.optString("artist", "Unknown Artist"),
                    sourceApp = obj.optString("sourceApp", "Music Player"),
                    createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    fun addExpense(title: String, amount: Double, category: String = "Food") {
        val now = Date()
        val item = com.example.model.ExpenseItem(
            id = UUID.randomUUID().toString(),
            title = title.take(80),
            amount = amount,
            category = category.take(30),
            dateLabel = SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.US).format(now),
            timestampMillis = now.time
        )
        val updated = listOf(item) + _expenses.value
        _expenses.value = updated
        saveExpenses(updated)
    }

    private fun saveExpenses(list: List<com.example.model.ExpenseItem>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("amount", item.amount)
                    put("category", item.category)
                    put("dateLabel", item.dateLabel)
                    put("timestampMillis", item.timestampMillis)
                }
            )
        }
        prefs.edit().putString(KEY_EXPENSES, arr.toString()).apply()
    }

    private fun loadExpenses(): List<com.example.model.ExpenseItem> {
        val raw = prefs.getString(KEY_EXPENSES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                com.example.model.ExpenseItem(
                    id = obj.optString("id"),
                    title = obj.optString("title"),
                    amount = obj.optDouble("amount", 0.0),
                    category = obj.optString("category", "Food"),
                    dateLabel = obj.optString("dateLabel", ""),
                    timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    fun deleteExpense(id: String) {
        val updated = _expenses.value.filterNot { it.id == id }
        _expenses.value = updated
        saveExpenses(updated)
    }

    fun addExpenseItem(item: ExpenseItem) {
        val updated = listOf(item) + _expenses.value
        _expenses.value = updated
        saveExpenses(updated)
    }

    fun addCreation(title: String, type: String, contentOrPath: String) {
        val item = CreationItem(
            id = UUID.randomUUID().toString(),
            title = title.take(80),
            type = type.take(40),
            contentOrPath = contentOrPath,
            createdAtMillis = System.currentTimeMillis()
        )
        val updated = listOf(item) + _creations.value
        _creations.value = updated
        saveCreations(updated)
    }

    fun deleteCreation(id: String) {
        val target = _creations.value.firstOrNull { it.id == id }
        if (target != null && target.contentOrPath.startsWith("/")) {
            runCatching { java.io.File(target.contentOrPath).delete() }
        }
        val updated = _creations.value.filterNot { it.id == id }
        _creations.value = updated
        saveCreations(updated)
    }

    // --- EXAM RESULTS HISTORY ---
    fun addExamResult(courseCode: String, topic: String, score: Int, total: Int, isExamMode: Boolean) {
        val now = Date()
        val pct = if (total > 0) ((score.toFloat() / total) * 100f).toInt() else 0
        val item = ExamResultItem(
            id = UUID.randomUUID().toString(),
            courseCode = courseCode,
            topic = topic,
            score = score,
            totalQuestions = total,
            percent = pct,
            isExamMode = isExamMode,
            dateLabel = SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.US).format(now),
            timestampMillis = now.time
        )
        val updated = (listOf(item) + _examResults.value).take(60)
        _examResults.value = updated
        val arr = JSONArray()
        updated.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("courseCode", r.courseCode)
                put("topic", r.topic)
                put("score", r.score)
                put("totalQuestions", r.totalQuestions)
                put("percent", r.percent)
                put("isExamMode", r.isExamMode)
                put("dateLabel", r.dateLabel)
                put("timestampMillis", r.timestampMillis)
            })
        }
        prefs.edit().putString(KEY_EXAM_RESULTS, arr.toString()).apply()
    }

    private fun loadExamResults(): List<ExamResultItem> {
        val raw = prefs.getString(KEY_EXAM_RESULTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                ExamResultItem(
                    id = obj.optString("id"),
                    courseCode = obj.optString("courseCode"),
                    topic = obj.optString("topic"),
                    score = obj.optInt("score", 0),
                    totalQuestions = obj.optInt("totalQuestions", 10),
                    percent = obj.optInt("percent", 0),
                    isExamMode = obj.optBoolean("isExamMode", false),
                    dateLabel = obj.optString("dateLabel"),
                    timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    // --- CALL BUTLER LOGS ---
    fun addCallButlerLog(callerName: String, callCount: Int, actionTaken: String) {
        val item = CallButlerLog(
            id = UUID.randomUUID().toString(),
            callerName = callerName,
            callCount = callCount,
            timestampMillis = System.currentTimeMillis(),
            actionTaken = actionTaken
        )
        val updated = (listOf(item) + _callButlerLogs.value).take(50)
        _callButlerLogs.value = updated
        val arr = JSONArray()
        updated.forEach { c ->
            arr.put(JSONObject().apply {
                put("id", c.id)
                put("callerName", c.callerName)
                put("callCount", c.callCount)
                put("timestampMillis", c.timestampMillis)
                put("actionTaken", c.actionTaken)
            })
        }
        prefs.edit().putString(KEY_CALL_LOGS, arr.toString()).apply()
    }

    private fun loadCallButlerLogs(): List<CallButlerLog> {
        val raw = prefs.getString(KEY_CALL_LOGS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                CallButlerLog(
                    id = obj.optString("id"),
                    callerName = obj.optString("callerName"),
                    callCount = obj.optInt("callCount", 1),
                    timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
                    actionTaken = obj.optString("actionTaken")
                )
            }
        }.getOrDefault(emptyList())
    }

    // --- HEALTH & SLEEP LOGS ---
    fun addSleepLog(sleepStartLabel: String, wakeLabel: String, durationHours: Double, wellnessNote: String) {
        val now = Date()
        val item = HealthSleepLog(
            id = UUID.randomUUID().toString(),
            sleepStartLabel = sleepStartLabel,
            wakeLabel = wakeLabel,
            durationHours = durationHours,
            wellnessNote = wellnessNote,
            dateLabel = SimpleDateFormat("dd MMM yyyy", Locale.US).format(now),
            timestampMillis = now.time
        )
        val updated = (listOf(item) + _sleepLogs.value).take(30)
        _sleepLogs.value = updated
        val arr = JSONArray()
        updated.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("sleepStartLabel", s.sleepStartLabel)
                put("wakeLabel", s.wakeLabel)
                put("durationHours", s.durationHours)
                put("wellnessNote", s.wellnessNote)
                put("dateLabel", s.dateLabel)
                put("timestampMillis", s.timestampMillis)
            })
        }
        prefs.edit().putString(KEY_SLEEP_LOGS, arr.toString()).apply()
    }

    private fun loadSleepLogs(): List<HealthSleepLog> {
        val raw = prefs.getString(KEY_SLEEP_LOGS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                HealthSleepLog(
                    id = obj.optString("id"),
                    sleepStartLabel = obj.optString("sleepStartLabel"),
                    wakeLabel = obj.optString("wakeLabel"),
                    durationHours = obj.optDouble("durationHours", 7.0),
                    wellnessNote = obj.optString("wellnessNote", "Rested"),
                    dateLabel = obj.optString("dateLabel"),
                    timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    // --- SCAM ALERTS (JARVIS GUARD) ---
    fun addScamAlert(sourceApp: String, sender: String, snippet: String, reason: String) {
        val item = ScamAlertItem(
            id = UUID.randomUUID().toString(),
            sourceApp = sourceApp,
            sender = sender,
            snippet = snippet.take(180),
            reason = reason,
            timestampMillis = System.currentTimeMillis()
        )
        val updated = (listOf(item) + _scamAlerts.value).take(40)
        _scamAlerts.value = updated
        val arr = JSONArray()
        updated.forEach { a ->
            arr.put(JSONObject().apply {
                put("id", a.id)
                put("sourceApp", a.sourceApp)
                put("sender", a.sender)
                put("snippet", a.snippet)
                put("reason", a.reason)
                put("timestampMillis", a.timestampMillis)
            })
        }
        prefs.edit().putString(KEY_SCAM_ALERTS, arr.toString()).apply()
    }

    private fun loadScamAlerts(): List<ScamAlertItem> {
        val raw = prefs.getString(KEY_SCAM_ALERTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                ScamAlertItem(
                    id = obj.optString("id"),
                    sourceApp = obj.optString("sourceApp"),
                    sender = obj.optString("sender"),
                    snippet = obj.optString("snippet"),
                    reason = obj.optString("reason"),
                    timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    // --- EMERGENCY / MEDICAL PROFILE ---
    fun saveEmergencyProfile(profile: EmergencyProfile) {
        _emergencyProfile.value = profile
        val obj = JSONObject().apply {
            put("bloodGroup", profile.bloodGroup)
            put("genotype", profile.genotype)
            put("emergencyContacts", profile.emergencyContacts)
            put("emergencyPhone", profile.emergencyPhone)
            put("medicalNotes", profile.medicalNotes)
        }
        prefs.edit().putString(KEY_EMERGENCY_PROFILE, obj.toString()).apply()
    }

    private fun loadEmergencyProfile(): EmergencyProfile {
        val raw = prefs.getString(KEY_EMERGENCY_PROFILE, null) ?: return EmergencyProfile()
        return runCatching {
            val obj = JSONObject(raw)
            EmergencyProfile(
                bloodGroup = obj.optString("bloodGroup", ""),
                genotype = obj.optString("genotype", ""),
                emergencyContacts = obj.optString("emergencyContacts", ""),
                emergencyPhone = obj.optString("emergencyPhone", ""),
                medicalNotes = obj.optString("medicalNotes", "")
            )
        }.getOrDefault(EmergencyProfile())
    }

    // --- DYNAMIC UI LAYOUT CONFIG & ROLLBACK ---
    fun updateUiLayoutConfig(
        transform: (com.example.model.JarvisUiLayoutConfig) -> com.example.model.JarvisUiLayoutConfig
    ): com.example.model.JarvisUiLayoutConfig {
        val prev = _uiLayoutConfig.value
        val prevJson = encodeUiLayoutConfig(prev)
        val next = transform(prev).copy(updatedAtMillis = System.currentTimeMillis())
        _uiLayoutConfig.value = next
        prefs.edit()
            .putString(KEY_UI_LAYOUT_PREV_CONFIG, prevJson)
            .putString(KEY_UI_LAYOUT_CONFIG, encodeUiLayoutConfig(next))
            .apply()
        return next
    }

    fun rollbackUiLayoutConfig(): Boolean {
        val prevJson = prefs.getString(KEY_UI_LAYOUT_PREV_CONFIG, null) ?: return false
        val restored = decodeUiLayoutConfig(prevJson) ?: return false
        _uiLayoutConfig.value = restored
        prefs.edit().putString(KEY_UI_LAYOUT_CONFIG, prevJson).apply()
        return true
    }

    private fun encodeUiLayoutConfig(cfg: com.example.model.JarvisUiLayoutConfig): String =
        JSONObject().apply {
            put("showDiagnosticBannerInChat", cfg.showDiagnosticBannerInChat)
            put("showDiagnosticInSettings", cfg.showDiagnosticInSettings)
            put("hideModeBadgesInChat", cfg.hideModeBadgesInChat)
            put("floatingHudCompactMode", cfg.floatingHudCompactMode)
            put("updatedAtMillis", cfg.updatedAtMillis)
        }.toString()

    private fun decodeUiLayoutConfig(raw: String): com.example.model.JarvisUiLayoutConfig? =
        runCatching {
            val obj = JSONObject(raw)
            com.example.model.JarvisUiLayoutConfig(
                showDiagnosticBannerInChat = obj.optBoolean("showDiagnosticBannerInChat", false),
                showDiagnosticInSettings = obj.optBoolean("showDiagnosticInSettings", true),
                hideModeBadgesInChat = obj.optBoolean("hideModeBadgesInChat", true),
                floatingHudCompactMode = obj.optBoolean("floatingHudCompactMode", false),
                updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
            )
        }.getOrNull()

    private fun loadUiLayoutConfig(): com.example.model.JarvisUiLayoutConfig {
        val raw = prefs.getString(KEY_UI_LAYOUT_CONFIG, null) ?: return com.example.model.JarvisUiLayoutConfig()
        return decodeUiLayoutConfig(raw) ?: com.example.model.JarvisUiLayoutConfig()
    }

    // --- SAVED CONVERSATION SESSIONS (HISTORY SEPARATION) ---
    fun saveConversationSessionSnapshot(
        title: String,
        preview: String,
        messageCount: Int,
        sessionId: String = UUID.randomUUID().toString(),
        messages: List<ChatMessageRecord> = emptyList()
    ) {
        if (messageCount <= 0 || title.isBlank()) return
        val entry = com.example.model.SavedChatSession(
            id = sessionId,
            title = title.trim().take(72),
            preview = preview.trim().take(120),
            messageCount = messageCount,
            updatedAtMillis = System.currentTimeMillis(),
            messages = messages.takeLast(80)
        )
        val updated = (listOf(entry) + _savedChatSessions.value.filterNot { it.id == sessionId }).take(40)
        _savedChatSessions.value = updated
        persistSavedChatSessions(updated)
    }

    fun deleteSavedConversationSession(sessionId: String) {
        val updated = _savedChatSessions.value.filterNot { it.id == sessionId }
        _savedChatSessions.value = updated
        persistSavedChatSessions(updated)
    }

    fun recordInternalCommandAudit(command: String, response: String) {
        val cleanCmd = command.trim().take(120)
        val cleanResp = response.trim().take(180)
        if (cleanCmd.isBlank()) return
        logGeneralInteraction(
            category = "CommandAudit",
            summary = "$cleanCmd -> $cleanResp".take(160),
            appName = "Jarvis",
            targetName = cleanCmd.take(40)
        )
        logAutopilotAction("CMD: $cleanCmd | $cleanResp".take(160))
    }

    private fun persistSavedChatSessions(list: List<com.example.model.SavedChatSession>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("title", s.title)
                put("preview", s.preview)
                put("messageCount", s.messageCount)
                put("updatedAtMillis", s.updatedAtMillis)
                put("messages", JSONArray().apply {
                    s.messages.forEach { m ->
                        put(JSONObject().apply {
                            put("id", m.id)
                            put("userId", m.userId)
                            put("sender", m.sender)
                            put("text", m.text)
                            put("mood", m.mood)
                            put("hasImage", m.hasImage)
                            put("attachmentPath", m.attachmentPath)
                            put("attachmentMimeType", m.attachmentMimeType)
                            put("attachmentLabel", m.attachmentLabel)
                            put("isEdited", m.isEdited)
                        })
                    }
                })
            })
        }
        prefs.edit().putString(KEY_SAVED_CHAT_SESSIONS, arr.toString()).apply()
    }

    private fun loadSavedChatSessions(): List<com.example.model.SavedChatSession> {
        val raw = prefs.getString(KEY_SAVED_CHAT_SESSIONS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                val msgArr = obj.optJSONArray("messages")
                val decodedMsgs = if (msgArr != null) {
                    (0 until msgArr.length()).map { mIdx ->
                        val mo = msgArr.getJSONObject(mIdx)
                        ChatMessageRecord(
                            id = mo.optString("id", UUID.randomUUID().toString()),
                            userId = mo.optString("userId", ""),
                            sender = mo.optString("sender", MessageSender.JARVIS.name),
                            text = mo.optString("text", ""),
                            mood = mo.optString("mood", JarvisMode.JIST.name),
                            hasImage = mo.optBoolean("hasImage", false),
                            attachmentPath = mo.optString("attachmentPath", ""),
                            attachmentMimeType = mo.optString("attachmentMimeType", ""),
                            attachmentLabel = mo.optString("attachmentLabel", ""),
                            isEdited = mo.optBoolean("isEdited", false)
                        )
                    }
                } else emptyList()
                com.example.model.SavedChatSession(
                    id = obj.optString("id"),
                    title = obj.optString("title"),
                    preview = obj.optString("preview"),
                    messageCount = obj.optInt("messageCount", decodedMsgs.size),
                    updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis()),
                    messages = decodedMsgs
                )
            }.filter { it.title.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun saveCreations(list: List<CreationItem>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("type", item.type)
                    put("contentOrPath", item.contentOrPath)
                    put("createdAtMillis", item.createdAtMillis)
                }
            )
        }
        prefs.edit().putString(KEY_CREATIONS, arr.toString()).apply()
    }

    private fun loadCreations(): List<CreationItem> {
        val raw = prefs.getString(KEY_CREATIONS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                CreationItem(
                    id = obj.optString("id"),
                    title = obj.optString("title"),
                    type = obj.optString("type", "Slide / PDF"),
                    contentOrPath = obj.optString("contentOrPath", ""),
                    createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    fun getLastBiweeklyBackupTime(): Long = prefs.getLong(KEY_LAST_BIWEEKLY_BACKUP, 0L)

    fun setLastBiweeklyBackupTime(timeMillis: Long) {
        prefs.edit().putLong(KEY_LAST_BIWEEKLY_BACKUP, timeMillis).apply()
    }
}
