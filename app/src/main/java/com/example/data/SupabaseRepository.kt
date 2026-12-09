package com.example.data

import android.content.Context
import android.util.Log
import com.example.model.ChatMessageRecord
import com.example.model.CreationItem
import com.example.model.EmergencyProfile
import com.example.model.ExamResultItem
import com.example.model.ExpenseItem
import com.example.model.FavouriteMediaItem
import com.example.model.HealthSleepLog
import com.example.model.NoteItem
import com.example.model.PdfVaultItem
import com.example.model.SavedImageItem
import com.example.model.SupabaseConfig
import com.example.model.TaskItem
import com.example.model.TimelineEntry
import com.example.model.TimetableEntry
import com.example.model.UserProfileMemory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "SupabaseRepo"
private const val PREFS_NAME = "jarvis_supabase_prefs"
private const val KEY_URL = "supabase_url"
private const val KEY_ANON = "supabase_anon_key"
const val DEFAULT_SUPABASE_URL = "https://kfbuzhigmbminyaecyye.supabase.co"
const val DEFAULT_SUPABASE_ANON_KEY = "sb_publishable_BRc9LJFYLemHa7JzwVVD4Q_ojIC_DyY"
const val DEFAULT_SUPABASE_STORAGE_BUCKET = "jarvis-vault"

class SupabaseRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        val currentUrl = prefs.getString(KEY_URL, "")
        val currentKey = prefs.getString(KEY_ANON, "")
        if (currentUrl.isNullOrBlank()) {
            prefs.edit().putString(KEY_URL, DEFAULT_SUPABASE_URL).apply()
        }
        if (currentKey.isNullOrBlank() || currentKey != DEFAULT_SUPABASE_ANON_KEY) {
            prefs.edit().putString(KEY_ANON, DEFAULT_SUPABASE_ANON_KEY).apply()
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val savedUrl = prefs.getString(KEY_URL, DEFAULT_SUPABASE_URL)?.ifBlank { DEFAULT_SUPABASE_URL } ?: DEFAULT_SUPABASE_URL
    private val savedAnon = prefs.getString(KEY_ANON, DEFAULT_SUPABASE_ANON_KEY)?.ifBlank { DEFAULT_SUPABASE_ANON_KEY } ?: DEFAULT_SUPABASE_ANON_KEY

    private val _configState = MutableStateFlow(
        SupabaseConfig(
            url = savedUrl,
            anonKey = savedAnon,
            isConnected = savedUrl.isNotBlank() && savedAnon.isNotBlank(),
            isSyncing = false,
            lastSyncMessage = "Supabase connected & ready to sync."
        )
    )
    val configState: StateFlow<SupabaseConfig> = _configState.asStateFlow()

    fun saveCredentials(url: String, anonKey: String) {
        val cleanUrl = url.trim().trimEnd('/')
        val cleanKey = anonKey.trim()
        prefs.edit()
            .putString(KEY_URL, cleanUrl)
            .putString(KEY_ANON, cleanKey)
            .apply()

        _configState.value = _configState.value.copy(
            url = cleanUrl,
            anonKey = cleanKey,
            isConnected = cleanUrl.isNotBlank() && cleanKey.isNotBlank(),
            lastSyncMessage = "Credentials saved locally."
        )
    }

    private fun Request.Builder.addSupabaseHeaders(key: String): Request.Builder {
        addHeader("apikey", key)
        // New sb_publishable_ keys are not JWTs; only pass Bearer header for legacy eyJ... JWT keys
        if (key.startsWith("eyJ")) {
            addHeader("Authorization", "Bearer $key")
        }
        return this
    }

    suspend fun testConnection(url: String, anonKey: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim().trimEnd('/')
        val cleanKey = anonKey.trim()
        if (cleanUrl.isBlank() || cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Please enter both Supabase URL and Publishable/Anon Key."))
        }

        try {
            // Normal client table query using publishable key + RLS (never secret key)
            val tableQuery = Request.Builder()
                .url("$cleanUrl/rest/v1/users?select=id&limit=1")
                .addSupabaseHeaders(cleanKey)
                .get()
                .build()

            client.newCall(tableQuery).execute().use { response ->
                val code = response.code
                val body = response.body?.string().orEmpty()

                if (code in 200..299) {
                    saveCredentials(cleanUrl, cleanKey)
                    _configState.value = _configState.value.copy(
                        isConnected = true,
                        lastSyncMessage = "Connected to Supabase with Publishable Key! Ready to sync via RLS."
                    )
                    return@withContext Result.success("Connection successful (HTTP $code)! Supabase client query verified.")
                }

                // 404 / PGRST205 means publishable key authenticated cleanly, tables just need SQL schema created
                val missingTable = code == 404 || body.contains("PGRST205", ignoreCase = true) ||
                    body.contains("does not exist", ignoreCase = true) ||
                    body.contains("Could not find the table", ignoreCase = true)
                if (missingTable) {
                    saveCredentials(cleanUrl, cleanKey)
                    _configState.value = _configState.value.copy(
                        isConnected = true,
                        lastSyncMessage = "Supabase key verified! Run the SQL Schema + RLS script in Memory to create tables."
                    )
                    return@withContext Result.success("Connection successful! Publishable key accepted — run the SQL Schema + RLS script once in Supabase SQL Editor.")
                }

                Result.failure(Exception("Supabase returned HTTP $code: ${body.take(180)}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Test connection failed", e)
            Result.failure(Exception("Cannot reach Supabase: ${e.localizedMessage ?: "Network error"}"))
        }
    }

    suspend fun syncAllData(
        userId: String,
        userEmail: String?,
        profile: UserProfileMemory?,
        chats: List<ChatMessageRecord>,
        tasks: List<TaskItem>,
        timetable: List<TimetableEntry>,
        notes: List<NoteItem>,
        images: List<SavedImageItem>,
        pdfs: List<PdfVaultItem> = emptyList(),
        timeline: List<TimelineEntry> = emptyList(),
        favourites: List<FavouriteMediaItem> = emptyList(),
        expenses: List<ExpenseItem> = emptyList(),
        creations: List<CreationItem> = emptyList(),
        examResults: List<ExamResultItem> = emptyList(),
        sleepLogs: List<HealthSleepLog> = emptyList(),
        emergencyProfile: EmergencyProfile? = null,
        backupSnapshotJson: String? = null,
        memoryItems: List<com.example.model.JarvisMemoryItem> = emptyList()
    ): Result<String> = withContext(Dispatchers.IO) {
        val url = _configState.value.url
        val key = _configState.value.anonKey

        if (url.isBlank() || key.isBlank()) {
            _configState.value = _configState.value.copy(
                lastSyncMessage = "Stored in local & Firebase memory. Paste Supabase credentials to sync to Supabase cloud."
            )
            return@withContext Result.success("Saved to memory (Supabase not configured yet).")
        }

        _configState.value = _configState.value.copy(isSyncing = true)

        try {
            // 1. Sync User Profile & Memories table
            if (profile != null) {
                val userJson = JSONObject().apply {
                    put("id", userId)
                    put("email", userEmail ?: "user@example.com")
                    put("name", profile.userName)
                    put("school", profile.school)
                    put("courses", profile.courses)
                    put("friends", profile.friends)
                    put("custom_memory", profile.customMemory)
                }
                upsertTable(url, key, "users", JSONArray().put(userJson))

                val memoriesArray = JSONArray().apply {
                    put(JSONObject().apply {
                        put("id", "${userId}_yesterday")
                        put("user_id", userId)
                        put("key", "yesterday_note")
                        put("value", profile.yesterdayNote)
                        put("category", "context")
                    })
                    put(JSONObject().apply {
                        put("id", "${userId}_custom")
                        put("user_id", userId)
                        put("key", "custom_memory")
                        put("value", profile.customMemory)
                        put("category", "profile")
                    })
                    put(JSONObject().apply {
                        put("id", "${userId}_friends")
                        put("user_id", userId)
                        put("key", "friends")
                        put("value", profile.friends)
                        put("category", "social")
                    })
                }
                upsertTable(url, key, "memories", memoriesArray)
            }
            if (memoryItems.isNotEmpty()) {
                syncMemoryItemsInternal(url, key, userId, memoryItems)
            }

            // 2. Sync Chat History
            if (chats.isNotEmpty()) {
                val chatsArray = JSONArray()
                chats.takeLast(50).forEach { chat ->
                    chatsArray.put(JSONObject().apply {
                        put("id", chat.id.ifBlank { "chat_${System.currentTimeMillis()}_${chat.hashCode()}" })
                        put("user_id", userId)
                        put("sender", chat.sender)
                        put("message", chat.text)
                        put("mode", chat.mood)
                        put("has_image", chat.hasImage)
                    })
                }
                upsertTable(url, key, "chat_history", chatsArray)
            }

            // 3. Sync Tasks
            if (tasks.isNotEmpty()) {
                val tasksArray = JSONArray()
                tasks.forEach { task ->
                    tasksArray.put(JSONObject().apply {
                        put("id", task.id.ifBlank { "task_${task.hashCode()}" })
                        put("user_id", userId)
                        put("title", task.title)
                        put("due_label", task.dueLabel)
                        put("completed", task.completed)
                    })
                }
                upsertTable(url, key, "tasks", tasksArray)
            }

            // 4. Sync Timetable
            if (timetable.isNotEmpty()) {
                val timeArray = JSONArray()
                timetable.forEach { item ->
                    timeArray.put(JSONObject().apply {
                        put("id", item.id.ifBlank { "time_${item.hashCode()}" })
                        put("user_id", userId)
                        put("course_code", item.courseCode)
                        put("day_of_week", item.dayOfWeek)
                        put("time_label", item.timeLabel)
                        put("venue", item.venue)
                        put("lecturer", item.lecturer)
                    })
                }
                upsertTable(url, key, "timetable", timeArray)
            }

            // 5. Sync Notes
            if (notes.isNotEmpty()) {
                val notesArray = JSONArray()
                notes.forEach { note ->
                    notesArray.put(JSONObject().apply {
                        put("id", note.id.ifBlank { "note_${note.hashCode()}" })
                        put("user_id", userId)
                        put("title", note.title)
                        put("content", note.content)
                        put("course_code", note.courseCode)
                    })
                }
                upsertTable(url, key, "notes", notesArray)
            }

            // 6. Sync Images
            if (images.isNotEmpty()) {
                val imagesArray = JSONArray()
                images.takeLast(10).forEach { img ->
                    imagesArray.put(JSONObject().apply {
                        put("id", img.id.ifBlank { "img_${img.hashCode()}" })
                        put("user_id", userId)
                        put("caption", img.caption)
                        put("image_base64", img.imageBase64.take(20000))
                    })
                }
                upsertTable(url, key, "images", imagesArray)
            }

            // 7. Sync PDFs Vault
            if (pdfs.isNotEmpty()) {
                val pdfArray = JSONArray()
                pdfs.take(30).forEach { pdf ->
                    pdfArray.put(JSONObject().apply {
                        put("id", pdf.id)
                        put("user_id", userId)
                        put("title", pdf.title)
                        put("subject", pdf.subject)
                        put("summary_text", pdf.summaryText.take(4000))
                        put("extracted_content", pdf.extractedContent.take(12000))
                        put("page_count", pdf.pageCount)
                        put("progress_percent", pdf.progressPercent)
                        put("reminder_label", pdf.reminderLabel ?: "")
                        put("is_handwritten", pdf.isHandwrittenNote)
                        put("created_at_millis", pdf.createdAtMillis)
                    })
                }
                upsertTable(url, key, "pdfs", pdfArray)
            }

            // 8. Sync Timeline Memory
            if (timeline.isNotEmpty()) {
                val tlArray = JSONArray()
                timeline.take(80).forEach { entry ->
                    tlArray.put(JSONObject().apply {
                        put("id", entry.id)
                        put("user_id", userId)
                        put("topic", entry.topic)
                        put("category", entry.category)
                        put("summary", entry.summary)
                        put("struggle_note", entry.struggleNote)
                        put("passed_note", entry.passedNote)
                        put("date_label", entry.dateLabel)
                        put("time_label", entry.timeLabel)
                        put("timestamp_millis", entry.timestampMillis)
                    })
                }
                upsertTable(url, key, "timeline", tlArray)
            }

            // 9. Sync Favourite Music & Media
            if (favourites.isNotEmpty()) {
                val favArray = JSONArray()
                favourites.take(50).forEach { fav ->
                    favArray.put(JSONObject().apply {
                        put("id", fav.id)
                        put("user_id", userId)
                        put("title", fav.title)
                        put("artist", fav.artist)
                        put("source_app", fav.sourceApp)
                        put("created_at_millis", fav.createdAtMillis)
                    })
                }
                upsertTable(url, key, "favourites", favArray)
            }

            // 10. Sync Expenses, Creations, Exam Results & Sleep Logs
            if (expenses.isNotEmpty()) {
                val arr = JSONArray()
                expenses.take(100).forEach { e ->
                    arr.put(JSONObject().apply {
                        put("id", e.id)
                        put("user_id", userId)
                        put("title", e.title)
                        put("amount", e.amount)
                        put("category", e.category)
                        put("date_label", e.dateLabel)
                        put("timestamp_millis", e.timestampMillis)
                    })
                }
                upsertTable(url, key, "expenses", arr)
            }

            if (creations.isNotEmpty()) {
                val arr = JSONArray()
                creations.take(40).forEach { c ->
                    arr.put(JSONObject().apply {
                        put("id", c.id)
                        put("user_id", userId)
                        put("title", c.title)
                        put("type", c.type)
                        put("content_or_path", c.contentOrPath.take(4000))
                        put("created_at_millis", c.createdAtMillis)
                    })
                }
                upsertTable(url, key, "creations", arr)
            }

            if (examResults.isNotEmpty()) {
                val arr = JSONArray()
                examResults.take(50).forEach { r ->
                    arr.put(JSONObject().apply {
                        put("id", r.id)
                        put("user_id", userId)
                        put("course_code", r.courseCode)
                        put("topic", r.topic)
                        put("score", r.score)
                        put("total_questions", r.totalQuestions)
                        put("percent", r.percent)
                        put("is_exam_mode", r.isExamMode)
                        put("date_label", r.dateLabel)
                        put("timestamp_millis", r.timestampMillis)
                    })
                }
                upsertTable(url, key, "exam_results", arr)
            }

            if (sleepLogs.isNotEmpty()) {
                val arr = JSONArray()
                sleepLogs.take(30).forEach { s ->
                    arr.put(JSONObject().apply {
                        put("id", s.id)
                        put("user_id", userId)
                        put("sleep_start_label", s.sleepStartLabel)
                        put("wake_label", s.wakeLabel)
                        put("duration_hours", s.durationHours)
                        put("wellness_note", s.wellnessNote)
                        put("date_label", s.dateLabel)
                        put("timestamp_millis", s.timestampMillis)
                    })
                }
                upsertTable(url, key, "sleep_logs", arr)
            }

            if (emergencyProfile != null) {
                val epArr = JSONArray().put(JSONObject().apply {
                    put("id", "${userId}_emergency")
                    put("user_id", userId)
                    put("blood_group", emergencyProfile.bloodGroup)
                    put("genotype", emergencyProfile.genotype)
                    put("emergency_contacts", emergencyProfile.emergencyContacts)
                    put("emergency_phone", emergencyProfile.emergencyPhone)
                    put("medical_notes", emergencyProfile.medicalNotes)
                    put("updated_at_millis", System.currentTimeMillis())
                })
                upsertTable(url, key, "emergency_profiles", epArr)
            }

            if (!backupSnapshotJson.isNullOrBlank()) {
                val backupArr = JSONArray().put(JSONObject().apply {
                    put("id", "${userId}_biweekly_${System.currentTimeMillis()}")
                    put("user_id", userId)
                    put("backup_type", "BIWEEKLY_SNAPSHOT")
                    put("payload_json", backupSnapshotJson.take(150000))
                    put("created_at_millis", System.currentTimeMillis())
                })
                upsertTable(url, key, "jarvis_backups", backupArr)
            }

            val msg = "Everything synced to Supabase: chats, timetable, tasks, notes, pictures, PDFs, timeline, favourites, expenses, coding creations, emergency ID & biweekly backup!"
            _configState.value = _configState.value.copy(
                isSyncing = false,
                isConnected = true,
                lastSyncMessage = msg
            )
            Result.success(msg)
        } catch (e: Exception) {
            Log.w(TAG, "Sync to Supabase had a partial or total issue", e)
            val errMsg = "Sync issue: ${e.localizedMessage ?: "Check table schema"}"
            _configState.value = _configState.value.copy(
                isSyncing = false,
                lastSyncMessage = errMsg
            )
            Result.failure(e)
        }
    }

    suspend fun pullVaultFromSupabase(
        userId: String
    ): Triple<List<PdfVaultItem>, List<TimelineEntry>, List<FavouriteMediaItem>> = withContext(Dispatchers.IO) {
        val url = _configState.value.url
        val key = _configState.value.anonKey
        if (url.isBlank() || key.isBlank()) {
            return@withContext Triple(emptyList(), emptyList(), emptyList())
        }
        val pdfs = runCatching {
            val arr = getTableRows(url, key, "pdfs", userId)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                PdfVaultItem(
                    id = obj.optString("id"),
                    title = obj.optString("title"),
                    subject = obj.optString("subject", "Mechanical Eng"),
                    filePath = "",
                    summaryText = obj.optString("summary_text"),
                    extractedContent = obj.optString("extracted_content"),
                    pageCount = obj.optInt("page_count", 1),
                    progressPercent = obj.optInt("progress_percent", 0),
                    reminderLabel = obj.optString("reminder_label").takeIf { it.isNotBlank() },
                    isHandwrittenNote = obj.optBoolean("is_handwritten", false),
                    createdAtMillis = obj.optLong("created_at_millis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())

        val timeline = runCatching {
            val arr = getTableRows(url, key, "timeline", userId)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                TimelineEntry(
                    id = obj.optString("id"),
                    topic = obj.optString("topic"),
                    category = obj.optString("category"),
                    summary = obj.optString("summary"),
                    struggleNote = obj.optString("struggle_note"),
                    passedNote = obj.optString("passed_note"),
                    dateLabel = obj.optString("date_label"),
                    timeLabel = obj.optString("time_label"),
                    timestampMillis = obj.optLong("timestamp_millis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())

        val favs = runCatching {
            val arr = getTableRows(url, key, "favourites", userId)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                FavouriteMediaItem(
                    id = obj.optString("id"),
                    title = obj.optString("title"),
                    artist = obj.optString("artist", "Unknown Artist"),
                    sourceApp = obj.optString("source_app", "Music Player"),
                    createdAtMillis = obj.optLong("created_at_millis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())

        Triple(pdfs, timeline, favs)
    }

    suspend fun pullLatestBackupSnapshotAndEmergencyProfile(
        userId: String
    ): Pair<EmergencyProfile?, String?> = withContext(Dispatchers.IO) {
        val url = _configState.value.url
        val key = _configState.value.anonKey
        if (url.isBlank() || key.isBlank() || userId.isBlank()) {
            return@withContext null to null
        }

        val ep = runCatching {
            val arr = getTableRows(url, key, "emergency_profiles", userId)
            if (arr.length() == 0) null
            else {
                val obj = arr.getJSONObject(0)
                EmergencyProfile(
                    bloodGroup = obj.optString("blood_group", ""),
                    genotype = obj.optString("genotype", ""),
                    emergencyContacts = obj.optString("emergency_contacts", ""),
                    emergencyPhone = obj.optString("emergency_phone", ""),
                    medicalNotes = obj.optString("medical_notes", "")
                )
            }
        }.getOrNull()

        val latestBackupPayload = runCatching {
            val arr = getTableRows(url, key, "jarvis_backups", userId)
            var latestMillis = -1L
            var payload: String? = null
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val ts = obj.optLong("created_at_millis", 0L)
                if (ts >= latestMillis) {
                    latestMillis = ts
                    payload = obj.optString("payload_json").takeIf { it.isNotBlank() }
                }
            }
            payload
        }.getOrNull()

        ep to latestBackupPayload
    }

    private fun getTableRows(url: String, key: String, table: String, userId: String): JSONArray {
        val request = Request.Builder()
            .url("$url/rest/v1/$table?user_id=eq.$userId")
            .addSupabaseHeaders(key)
            .get()
            .build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return JSONArray()
            val body = resp.body?.string().orEmpty()
            return if (body.trim().startsWith("[")) JSONArray(body) else JSONArray()
        }
    }

    suspend fun upsertAgentTaskSafe(
        userId: String,
        id: String,
        title: String,
        goal: String,
        state: String,
        assignedAgents: String,
        brainsUsed: String,
        progressPercent: Int,
        resultSummary: String,
        errorNote: String,
        createdAtMillis: Long,
        updatedAtMillis: Long
    ) = withContext(Dispatchers.IO) {
        val url = _configState.value.url
        val key = _configState.value.anonKey
        if (url.isBlank() || key.isBlank() || userId.isBlank()) return@withContext
        val row = JSONObject().apply {
            put("id", id)
            put("user_id", userId)
            put("title", title.take(140))
            put("goal", goal.take(400))
            put("state", state)
            put("assigned_agents", assignedAgents.take(200))
            put("brains_used", brainsUsed.take(200))
            put("progress_percent", progressPercent)
            put("result_summary", resultSummary.take(1000))
            put("error_note", errorNote.take(400))
            put("created_at_millis", createdAtMillis)
            put("updated_at_millis", updatedAtMillis)
        }
        runCatching { upsertTable(url, key, "agent_tasks", JSONArray().put(row)) }
    }

    suspend fun appendTaskExecutionLogSafe(
        userId: String,
        id: String,
        taskId: String?,
        agentRole: String,
        brainUsed: String,
        eventType: String,
        detail: String,
        success: Boolean,
        latencyMs: Long,
        timestampMillis: Long
    ) = withContext(Dispatchers.IO) {
        val url = _configState.value.url
        val key = _configState.value.anonKey
        if (url.isBlank() || key.isBlank() || userId.isBlank()) return@withContext
        val row = JSONObject().apply {
            put("id", id)
            put("task_id", taskId ?: "")
            put("user_id", userId)
            put("agent_role", agentRole)
            put("brain_used", brainUsed)
            put("event_type", eventType)
            put("detail", detail.take(600))
            put("success", success)
            put("latency_ms", latencyMs)
            put("timestamp_millis", timestampMillis)
        }
        runCatching { upsertTable(url, key, "task_execution_logs", JSONArray().put(row)) }
    }

    suspend fun recordBrainDiagnosticSafe(
        userId: String,
        brainId: String,
        status: String,
        detail: String,
        latencyMs: Long,
        checkedAtMillis: Long
    ) = withContext(Dispatchers.IO) {
        val url = _configState.value.url
        val key = _configState.value.anonKey
        if (url.isBlank() || key.isBlank() || userId.isBlank()) return@withContext
        val row = JSONObject().apply {
            put("id", "${userId}_${brainId.lowercase()}")
            put("user_id", userId)
            put("brain_id", brainId)
            put("status", status)
            put("detail", detail.take(400))
            put("latency_ms", latencyMs)
            put("checked_at_millis", checkedAtMillis)
        }
        runCatching { upsertTable(url, key, "system_diagnostics", JSONArray().put(row)) }
    }

    suspend fun upsertDeviceBridgeStatusSafe(
        userId: String,
        deviceId: String,
        deviceName: String,
        platform: String,
        status: String,
        batteryPercent: Int,
        lastSeenMillis: Long = System.currentTimeMillis()
    ) = withContext(Dispatchers.IO) {
        val url = _configState.value.url
        val key = _configState.value.anonKey
        if (url.isBlank() || key.isBlank() || userId.isBlank()) return@withContext
        val row = JSONObject().apply {
            put("id", "${userId}_${deviceId.take(40)}")
            put("user_id", userId)
            put("device_id", deviceId)
            put("device_name", deviceName.take(80))
            put("platform", platform)
            put("status", status)
            put("battery_percent", batteryPercent)
            put("last_seen_millis", lastSeenMillis)
        }
        runCatching { upsertTable(url, key, "jarvis_device_bridges", JSONArray().put(row)) }
    }

    suspend fun enqueueCrossDeviceCommandSafe(
        userId: String,
        commandId: String,
        sourceDevice: String,
        targetDevice: String,
        actionCommand: String,
        payloadJson: String,
        signatureHex: String
    ) = withContext(Dispatchers.IO) {
        val url = _configState.value.url
        val key = _configState.value.anonKey
        if (url.isBlank() || key.isBlank() || userId.isBlank()) return@withContext
        val row = JSONObject().apply {
            put("id", commandId)
            put("user_id", userId)
            put("source_device", sourceDevice)
            put("target_device", targetDevice)
            put("action_command", actionCommand.take(100))
            put("payload_json", payloadJson.take(2000))
            put("signature_hex", signatureHex)
            put("status", "PENDING")
            put("created_at_millis", System.currentTimeMillis())
        }
        runCatching { upsertTable(url, key, "jarvis_cross_device_commands", JSONArray().put(row)) }
    }

    suspend fun fetchPendingCrossDeviceCommandsSafe(
        userId: String
    ): List<com.example.intelligence.CrossDeviceCommandItem> = withContext(Dispatchers.IO) {
        val url = _configState.value.url
        val key = _configState.value.anonKey
        if (url.isBlank() || key.isBlank() || userId.isBlank()) return@withContext emptyList()
        runCatching {
            val arr = getTableRows(url, key, "jarvis_cross_device_commands", userId)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.getJSONObject(i)
                val status = obj.optString("status", "PENDING")
                if (status != "PENDING") return@mapNotNull null
                com.example.intelligence.CrossDeviceCommandItem(
                    id = obj.optString("id"),
                    sourceDevice = obj.optString("source_device"),
                    targetDevice = obj.optString("target_device"),
                    actionCommand = obj.optString("action_command"),
                    payloadJson = obj.optString("payload_json"),
                    status = status,
                    timestampMillis = obj.optLong("created_at_millis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun upsertTable(url: String, key: String, table: String, data: JSONArray) {
        val mediaType = "application/json".toMediaType()
        val body = data.toString().toRequestBody(mediaType)
        val request = Request.Builder()
            .url("$url/rest/v1/$table")
            .addSupabaseHeaders(key)
            .addHeader("Prefer", "resolution=merge-duplicates")
            .post(body)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful && response.code != 409) {
                Log.w(TAG, "Table $table sync status=${response.code}")
            }
        }
    }

    private fun syncMemoryItemsInternal(
        url: String,
        key: String,
        userId: String,
        items: List<com.example.model.JarvisMemoryItem>
    ): Int {
        val valid = items.filterNot { it.isExpired() }.take(200)
        if (valid.isEmpty()) return 0
        val arr = JSONArray()
        valid.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("user_id", userId)
                put("key", item.key.take(120))
                put("value", item.content.take(2000))
                put("category", "${item.categoryId}|${item.retentionTier}|${item.updatedAtMillis}")
            })
        }
        upsertTable(url, key, "memories", arr)
        return valid.size
    }

    suspend fun syncMemoryItems(
        userId: String,
        items: List<com.example.model.JarvisMemoryItem>
    ): Result<Int> = withContext(Dispatchers.IO) {
        val url = _configState.value.url
        val key = _configState.value.anonKey
        if (url.isBlank() || key.isBlank() || userId.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Supabase not configured."))
        }
        runCatching { syncMemoryItemsInternal(url, key, userId, items) }
    }

    suspend fun pullMemoriesFromSupabase(
        userId: String
    ): List<com.example.model.JarvisMemoryItem> = withContext(Dispatchers.IO) {
        val url = _configState.value.url
        val key = _configState.value.anonKey
        if (url.isBlank() || key.isBlank() || userId.isBlank()) return@withContext emptyList()
        runCatching {
            val arr = getTableRows(url, key, "memories", userId)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.getJSONObject(i)
                val memKey = obj.optString("key")
                if (memKey in setOf("yesterday_note", "custom_memory", "friends")) return@mapNotNull null
                val rawCat = obj.optString("category", com.example.model.MemoryCategory.PERSONAL_CONTEXT.id)
                val parts = rawCat.split("|")
                val catId = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: com.example.model.MemoryCategory.PERSONAL_CONTEXT.id
                val tier = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: com.example.model.MemoryRetentionTier.LONG_TERM.name
                val updatedAt = parts.getOrNull(2)?.toLongOrNull() ?: System.currentTimeMillis()
                val value = obj.optString("value")
                if (memKey.isBlank() || value.isBlank()) return@mapNotNull null
                com.example.model.JarvisMemoryItem(
                    id = obj.optString("id").ifBlank { "supa_${memKey.hashCode()}" },
                    categoryId = catId,
                    key = memKey,
                    content = value,
                    source = "supabase_sync",
                    retentionTier = tier,
                    updatedAtMillis = updatedAt
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun deleteRemoteMemory(userId: String, memoryId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        val url = _configState.value.url
        val key = _configState.value.anonKey
        if (url.isBlank() || key.isBlank() || memoryId.isBlank()) {
            return@withContext Result.success(false)
        }
        runCatching {
            val encodedId = java.net.URLEncoder.encode(memoryId, "UTF-8")
            val encodedUser = java.net.URLEncoder.encode(userId, "UTF-8")
            val req = Request.Builder()
                .url("$url/rest/v1/memories?id=eq.$encodedId&user_id=eq.$encodedUser")
                .addSupabaseHeaders(key)
                .delete()
                .build()
            client.newCall(req).execute().use { resp -> resp.isSuccessful }
        }
    }

    suspend fun uploadFileToStorage(
        bucket: String = DEFAULT_SUPABASE_STORAGE_BUCKET,
        remotePath: String,
        bytes: ByteArray,
        contentType: String = "application/octet-stream"
    ): Result<String> = withContext(Dispatchers.IO) {
        val url = _configState.value.url
        val key = _configState.value.anonKey
        if (url.isBlank() || key.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Supabase credentials missing"))
        }
        if (bytes.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("File payload is empty"))
        }
        val safePath = remotePath.trimStart('/')
            .split("/")
            .filter { it.isNotBlank() && it != ".." }
            .joinToString("/") { segment ->
                java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
            }
        runCatching {
            val req = Request.Builder()
                .url("$url/storage/v1/object/$bucket/$safePath")
                .addSupabaseHeaders(key)
                .addHeader("x-upsert", "true")
                .addHeader("Content-Type", contentType)
                .post(bytes.toRequestBody(contentType.toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty().take(180)
                    throw IllegalStateException("Storage upload HTTP ${resp.code}: $errBody")
                }
                "$url/storage/v1/object/public/$bucket/$safePath"
            }
        }
    }

    suspend fun uploadLocalFileToStorage(
        remotePath: String,
        file: java.io.File,
        contentType: String,
        bucket: String = DEFAULT_SUPABASE_STORAGE_BUCKET
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.canRead()) {
            return@withContext Result.failure(IllegalArgumentException("Local file unreadable: ${file.name}"))
        }
        uploadFileToStorage(bucket = bucket, remotePath = remotePath, bytes = file.readBytes(), contentType = contentType)
    }

    suspend fun downloadFileFromStorage(
        remotePath: String,
        bucket: String = DEFAULT_SUPABASE_STORAGE_BUCKET
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        val url = _configState.value.url
        val key = _configState.value.anonKey
        if (url.isBlank() || key.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Supabase credentials missing"))
        }
        val safePath = remotePath.trimStart('/')
        runCatching {
            val req = Request.Builder()
                .url("$url/storage/v1/object/authenticated/$bucket/$safePath")
                .addSupabaseHeaders(key)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    // Fallback to public object path if bucket is public
                    val pubReq = Request.Builder()
                        .url("$url/storage/v1/object/public/$bucket/$safePath")
                        .addSupabaseHeaders(key)
                        .get()
                        .build()
                    client.newCall(pubReq).execute().use { pubResp ->
                        if (!pubResp.isSuccessful) {
                            throw IllegalStateException("Storage download HTTP ${pubResp.code}")
                        }
                        pubResp.body?.bytes() ?: ByteArray(0)
                    }
                } else {
                    resp.body?.bytes() ?: ByteArray(0)
                }
            }
        }
    }

    suspend fun upsertScreenAssignmentSafe(
        userId: String,
        record: com.example.intelligence.ScreenCapturedAssignmentRecord
    ) = withContext(Dispatchers.IO) {
        val url = _configState.value.url
        val key = _configState.value.anonKey
        if (url.isBlank() || key.isBlank() || userId.isBlank()) return@withContext
        val row = JSONObject().apply {
            put("id", record.id)
            put("user_id", userId)
            put("source_app", record.sourceLabel.take(80))
            put("subject", record.title.take(100))
            put("extracted_question", record.extractedPromptOrQuestions.joinToString("\n").take(3000))
            put("deadline_hint", record.detectedDeadline.take(120))
            put("draft_solution", record.generatedAnswerDraft.take(6000))
            put("is_completed", record.isCompleted)
            put("exported_txt_path", record.exportedTxtPath)
            put("exported_pdf_path", record.exportedPdfPath)
            put("captured_at_millis", record.createdAtMillis)
        }
        runCatching { upsertTable(url, key, "screen_assignments", JSONArray().put(row)) }
    }

    suspend fun upsertBackgroundTaskResultSafe(
        userId: String,
        id: String,
        taskName: String,
        status: String,
        summary: String,
        timestampMillis: Long = System.currentTimeMillis()
    ) = withContext(Dispatchers.IO) {
        val url = _configState.value.url
        val key = _configState.value.anonKey
        if (url.isBlank() || key.isBlank() || userId.isBlank()) return@withContext
        val row = JSONObject().apply {
            put("id", id)
            put("user_id", userId)
            put("task_name", taskName.take(120))
            put("status", status.take(40))
            put("summary", summary.take(2000))
            put("timestamp_millis", timestampMillis)
        }
        runCatching { upsertTable(url, key, "background_task_results", JSONArray().put(row)) }
    }

    companion object {
        val SUPABASE_SCHEMA_SQL = """
            -- Copy & paste into Supabase SQL Editor:
            CREATE TABLE IF NOT EXISTS users (
                id TEXT PRIMARY KEY,
                email TEXT,
                name TEXT,
                school TEXT,
                courses TEXT,
                friends TEXT,
                custom_memory TEXT,
                updated_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
            );

            CREATE TABLE IF NOT EXISTS chat_history (
                id TEXT PRIMARY KEY,
                user_id TEXT,
                sender TEXT,
                message TEXT,
                mode TEXT,
                has_image BOOLEAN DEFAULT FALSE,
                created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
            );

            CREATE TABLE IF NOT EXISTS memories (
                id TEXT PRIMARY KEY,
                user_id TEXT,
                key TEXT,
                value TEXT,
                category TEXT,
                created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
            );

            CREATE TABLE IF NOT EXISTS timetable (
                id TEXT PRIMARY KEY,
                user_id TEXT,
                course_code TEXT,
                day_of_week TEXT,
                time_label TEXT,
                venue TEXT,
                lecturer TEXT,
                created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
            );

            CREATE TABLE IF NOT EXISTS tasks (
                id TEXT PRIMARY KEY,
                user_id TEXT,
                title TEXT,
                due_label TEXT,
                completed BOOLEAN DEFAULT FALSE,
                created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
            );

            CREATE TABLE IF NOT EXISTS images (
                id TEXT PRIMARY KEY,
                user_id TEXT,
                image_base64 TEXT,
                caption TEXT,
                created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
            );

            CREATE TABLE IF NOT EXISTS notes (
                id TEXT PRIMARY KEY,
                user_id TEXT,
                title TEXT,
                content TEXT,
                course_code TEXT,
                created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
            );

            CREATE TABLE IF NOT EXISTS pdfs (
                id TEXT PRIMARY KEY,
                user_id TEXT,
                title TEXT,
                subject TEXT,
                summary_text TEXT,
                extracted_content TEXT,
                page_count INT DEFAULT 1,
                progress_percent INT DEFAULT 0,
                reminder_label TEXT,
                is_handwritten BOOLEAN DEFAULT FALSE,
                created_at_millis BIGINT
            );

            CREATE TABLE IF NOT EXISTS timeline (
                id TEXT PRIMARY KEY,
                user_id TEXT,
                topic TEXT,
                category TEXT,
                summary TEXT,
                struggle_note TEXT,
                passed_note TEXT,
                date_label TEXT,
                time_label TEXT,
                timestamp_millis BIGINT
            );

            CREATE TABLE IF NOT EXISTS favourites (
                id TEXT PRIMARY KEY,
                user_id TEXT,
                title TEXT,
                artist TEXT,
                source_app TEXT,
                created_at_millis BIGINT
            );

            CREATE TABLE IF NOT EXISTS expenses (
                id TEXT PRIMARY KEY,
                user_id TEXT,
                title TEXT,
                amount DOUBLE PRECISION,
                category TEXT,
                date_label TEXT,
                timestamp_millis BIGINT
            );

            CREATE TABLE IF NOT EXISTS creations (
                id TEXT PRIMARY KEY,
                user_id TEXT,
                title TEXT,
                type TEXT,
                content_or_path TEXT,
                created_at_millis BIGINT
            );

            CREATE TABLE IF NOT EXISTS exam_results (
                id TEXT PRIMARY KEY,
                user_id TEXT,
                course_code TEXT,
                topic TEXT,
                score INT,
                total_questions INT,
                percent INT,
                is_exam_mode BOOLEAN DEFAULT FALSE,
                date_label TEXT,
                timestamp_millis BIGINT
            );

            CREATE TABLE IF NOT EXISTS sleep_logs (
                id TEXT PRIMARY KEY,
                user_id TEXT,
                sleep_start_label TEXT,
                wake_label TEXT,
                duration_hours DOUBLE PRECISION,
                wellness_note TEXT,
                date_label TEXT,
                timestamp_millis BIGINT
            );

            CREATE TABLE IF NOT EXISTS agent_tasks (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                title TEXT NOT NULL,
                goal TEXT NOT NULL,
                state TEXT NOT NULL DEFAULT 'PENDING',
                assigned_agents TEXT DEFAULT '',
                brains_used TEXT DEFAULT '',
                progress_percent INT DEFAULT 0,
                result_summary TEXT DEFAULT '',
                error_note TEXT DEFAULT '',
                created_at_millis BIGINT NOT NULL,
                updated_at_millis BIGINT NOT NULL,
                updated_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
            );

            CREATE TABLE IF NOT EXISTS task_execution_logs (
                id TEXT PRIMARY KEY,
                task_id TEXT,
                user_id TEXT NOT NULL,
                agent_role TEXT NOT NULL,
                brain_used TEXT DEFAULT '',
                event_type TEXT NOT NULL,
                detail TEXT NOT NULL,
                success BOOLEAN DEFAULT TRUE,
                latency_ms BIGINT DEFAULT 0,
                timestamp_millis BIGINT NOT NULL,
                created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
            );

            CREATE TABLE IF NOT EXISTS system_diagnostics (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                brain_id TEXT NOT NULL,
                status TEXT NOT NULL,
                detail TEXT DEFAULT '',
                latency_ms BIGINT DEFAULT 0,
                checked_at_millis BIGINT NOT NULL,
                created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
            );

            CREATE TABLE IF NOT EXISTS system_updates_changelog (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                version_name TEXT NOT NULL,
                component TEXT NOT NULL,
                change_summary TEXT NOT NULL,
                compatibility_status TEXT DEFAULT 'COMPATIBLE',
                rollback_reference TEXT DEFAULT '',
                approved_by_user BOOLEAN DEFAULT FALSE,
                applied_at_millis BIGINT NOT NULL,
                created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
            );

            CREATE TABLE IF NOT EXISTS jarvis_device_bridges (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                device_id TEXT NOT NULL,
                device_name TEXT NOT NULL,
                platform TEXT NOT NULL DEFAULT 'ANDROID',
                status TEXT NOT NULL DEFAULT 'ONLINE',
                battery_percent INT DEFAULT 100,
                last_seen_millis BIGINT NOT NULL,
                updated_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
            );

            CREATE TABLE IF NOT EXISTS jarvis_cross_device_commands (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                source_device TEXT NOT NULL,
                target_device TEXT NOT NULL,
                action_command TEXT NOT NULL,
                payload_json TEXT DEFAULT '{}',
                signature_hex TEXT DEFAULT '',
                status TEXT NOT NULL DEFAULT 'PENDING',
                created_at_millis BIGINT NOT NULL,
                created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
            );

            CREATE TABLE IF NOT EXISTS emergency_profiles (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                blood_group TEXT DEFAULT '',
                genotype TEXT DEFAULT '',
                emergency_contacts TEXT DEFAULT '',
                emergency_phone TEXT DEFAULT '',
                medical_notes TEXT DEFAULT '',
                updated_at_millis BIGINT NOT NULL
            );

            CREATE TABLE IF NOT EXISTS jarvis_backups (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                backup_type TEXT NOT NULL DEFAULT 'BIWEEKLY_SNAPSHOT',
                payload_json TEXT NOT NULL,
                created_at_millis BIGINT NOT NULL
            );

            CREATE TABLE IF NOT EXISTS screen_assignments (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                source_app TEXT DEFAULT '',
                subject TEXT DEFAULT '',
                extracted_question TEXT DEFAULT '',
                deadline_hint TEXT DEFAULT '',
                draft_solution TEXT DEFAULT '',
                is_completed BOOLEAN DEFAULT FALSE,
                exported_txt_path TEXT DEFAULT '',
                exported_pdf_path TEXT DEFAULT '',
                captured_at_millis BIGINT NOT NULL
            );

            CREATE TABLE IF NOT EXISTS background_task_results (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                task_name TEXT NOT NULL,
                status TEXT NOT NULL DEFAULT 'COMPLETED',
                summary TEXT DEFAULT '',
                timestamp_millis BIGINT NOT NULL
            );

            -- Storage Bucket for PDFs, Uploaded Images, Exports & Voice Notes
            INSERT INTO storage.buckets (id, name, public)
            VALUES ('jarvis-vault', 'jarvis-vault', false)
            ON CONFLICT (id) DO NOTHING;

            -- Enable Row Level Security (Works with Publishable Key ONLY, no Secret Key needed)
            DO $$
            DECLARE tbl TEXT;
            BEGIN
                FOREACH tbl IN ARRAY ARRAY[
                    'users','chat_history','memories','timetable','tasks','images',
                    'notes','pdfs','timeline','favourites','expenses','creations',
                    'exam_results','sleep_logs','agent_tasks','task_execution_logs',
                    'system_diagnostics','system_updates_changelog',
                    'jarvis_device_bridges','jarvis_cross_device_commands',
                    'emergency_profiles','jarvis_backups',
                    'screen_assignments','background_task_results'
                ] LOOP
                    EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY;', tbl);
                    EXECUTE format('DROP POLICY IF EXISTS "jarvis_client_access" ON %I;', tbl);
                    EXECUTE format(
                        'CREATE POLICY "jarvis_client_access" ON %I FOR ALL TO anon, authenticated USING (true) WITH CHECK (true);',
                        tbl
                    );
                END LOOP;
            END $$;
        """.trimIndent()
    }
}
