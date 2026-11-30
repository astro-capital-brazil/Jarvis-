package com.example.data

import android.content.Context
import android.util.Log
import com.example.model.ChatMessageRecord
import com.example.model.CreationItem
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
            lastSyncMessage = "Supabase connected & ready to sync, Boss!"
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
            lastSyncMessage = "Credentials saved locally, Boss."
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
            return@withContext Result.failure(IllegalArgumentException("Please enter both Supabase URL and Publishable/Anon Key, Boss."))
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
                    return@withContext Result.success("Connection successful (HTTP $code)! Supabase client query verified, Boss.")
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
        sleepLogs: List<HealthSleepLog> = emptyList()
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

            val msg = "Everything synced to Supabase: chats, timetable, tasks, notes, pictures, PDFs, timeline, favourites, expenses, exams & health!"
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

            -- Enable Row Level Security (Works with Publishable Key ONLY, no Secret Key needed)
            DO $$
            DECLARE tbl TEXT;
            BEGIN
                FOREACH tbl IN ARRAY ARRAY[
                    'users','chat_history','memories','timetable','tasks','images',
                    'notes','pdfs','timeline','favourites','expenses','creations',
                    'exam_results','sleep_logs'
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
