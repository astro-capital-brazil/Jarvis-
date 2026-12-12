package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.ChatMessageRecord
import com.example.model.InboxNotification
import com.example.model.JarvisMode
import com.example.model.MessageSender
import com.example.model.NoteItem
import com.example.model.SavedImageItem
import com.example.model.TaskItem
import com.example.model.TimetableEntry
import com.example.model.UserProfileMemory
import com.example.model.VoiceGender
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class JarvisFirestoreRepository(private val db: FirebaseFirestore? = null) {

    constructor(context: Context) : this(
        runCatching {
            FirebaseFirestore.getInstance(
                context.applicationContext.getString(R.string.firestore_database_id)
            )
        }.getOrNull()
    )

    private val auth: FirebaseAuth? by lazy {
        if (db == null) null else runCatching { Firebase.auth }.getOrNull()
    }

    // Local Offline Fallback Stores used automatically whenever Firebase is unavailable or uninitialized
    private val offlineProfileFlow = MutableStateFlow<UserProfileMemory?>(
        UserProfileMemory(
            id = "offline_user",
            userId = "offline_user",
            userName = ""
        )
    )
    private val offlineTasksFlow = MutableStateFlow<List<TaskItem>>(emptyList())
    private val offlineTimetableFlow = MutableStateFlow<List<TimetableEntry>>(emptyList())
    private val offlineMessagesFlow = MutableStateFlow<List<ChatMessageRecord>>(emptyList())
    private val offlineNotificationsFlow = MutableStateFlow<List<InboxNotification>>(emptyList())
    private val offlineNotesFlow = MutableStateFlow<List<NoteItem>>(emptyList())
    private val offlineImagesFlow = MutableStateFlow<List<SavedImageItem>>(emptyList())

    fun clearAllSampleTasksAndProjects() {
        offlineTasksFlow.update { list ->
            list.filterNot { isSpuriousOrSystemTask(it.id, it.title, it.dueLabel) }
        }
        offlineNotificationsFlow.value = emptyList()
    }

    private fun isSpuriousOrSystemTask(id: String, title: String, dueLabel: String): Boolean {
        return id.startsWith("offline_task_init") ||
            id.startsWith("seed_") ||
            title.equals("Welcome to JARVIS", ignoreCase = true) ||
            title.contains("System UI", ignoreCase = true) ||
            title.contains("sample", ignoreCase = true) ||
            title.contains("example", ignoreCase = true) ||
            title.startsWith("Assignment from ", ignoreCase = true) ||
            title.startsWith("Class update (", ignoreCase = true) ||
            title.startsWith("Important from ", ignoreCase = true) ||
            dueLabel.contains("Jarvis Watcher", ignoreCase = true)
    }

    suspend fun purgeNotificationsAndSystemUiTasks() {
        clearAllSampleTasksAndProjects()
        val firestore = db ?: return
        val uid = auth?.currentUser?.uid?.takeIf { it.isNotBlank() } ?: return
        runCatching {
            // 1. Purge all legacy saved Inbox notifications so Inbox remains 0 permanently
            val notifCol = firestore.collection("users").document(uid).collection("notifications")
            while (true) {
                val snap = notifCol.limit(400).get().await()
                if (snap.isEmpty) break
                val batch = firestore.batch()
                snap.documents.forEach { batch.delete(it.reference) }
                batch.commit().await()
                if (snap.size() < 400) break
            }

            // 2. Purge legacy System UI / Jarvis Watcher / sample auto-created tasks while preserving manual user tasks
            val tasksSnap = firestore.collection("users").document(uid).collection("tasks").get().await()
            val badTasks = tasksSnap.documents.filter { doc ->
                val title = doc.getString("title").orEmpty()
                val due = doc.getString("dueLabel").orEmpty()
                isSpuriousOrSystemTask(doc.id, title, due)
            }
            badTasks.chunked(400).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }

            // 3. Purge spurious Screen Watcher / Auto-Captured timetable entries
            val ttSnap = firestore.collection("users").document(uid).collection("timetable").get().await()
            val badTt = ttSnap.documents.filter { doc ->
                val lecturer = doc.getString("lecturer").orEmpty()
                val course = doc.getString("courseCode").orEmpty()
                lecturer.equals("Screen Watcher", ignoreCase = true) ||
                    lecturer.equals("Auto-Captured", ignoreCase = true) ||
                    course.equals("Captured Schedule", ignoreCase = true)
            }
            badTt.chunked(400).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        }
    }

    private fun requireUserId(): String {
        return auth?.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun todayDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun observeProfileMemory(userId: String): Flow<UserProfileMemory?> =
        if (db == null) offlineProfileFlow else flow {
            require(userId.isNotBlank()) { "User ID cannot be blank" }
            val path = "users/$userId"
            emitAll(
                db.collection("users").document(userId)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObject(
                            UserProfileMemory::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null && auth?.currentUser?.uid == userId) {
                            handleFirestoreError(exceptionToLog, OperationType.GET, path)
                        }
                        throw error
                    }
            )
        }

    fun observeTasks(userId: String): Flow<List<TaskItem>> =
        if (db == null) offlineTasksFlow else flow {
            require(userId.isNotBlank()) { "User ID cannot be blank" }
            val path = "users/$userId/tasks"
            emitAll(
                db.collection("users").document(userId).collection("tasks")
                    .orderBy("createdAt", Query.Direction.ASCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            TaskItem::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                    .catch { error ->
                        handleFlowError(error, userId, path)
                        throw error
                    }
            )
        }

    fun observeTimetable(userId: String): Flow<List<TimetableEntry>> =
        if (db == null) offlineTimetableFlow else flow {
            require(userId.isNotBlank()) { "User ID cannot be blank" }
            val path = "users/$userId/timetable"
            emitAll(
                db.collection("users").document(userId).collection("timetable")
                    .orderBy("createdAt", Query.Direction.ASCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            TimetableEntry::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                    .catch { error ->
                        handleFlowError(error, userId, path)
                        throw error
                    }
            )
        }

    fun observeMessages(userId: String): Flow<List<ChatMessageRecord>> =
        if (db == null) offlineMessagesFlow else flow {
            require(userId.isNotBlank()) { "User ID cannot be blank" }
            val path = "users/$userId/messages"
            emitAll(
                db.collection("users").document(userId).collection("messages")
                    .orderBy("createdAt", Query.Direction.ASCENDING)
                    .limitToLast(60)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            ChatMessageRecord::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                    .catch { error ->
                        handleFlowError(error, userId, path)
                        throw error
                    }
            )
        }

    fun observeNotifications(userId: String): Flow<List<InboxNotification>> =
        flowOf(emptyList())

    fun observeNotes(userId: String): Flow<List<NoteItem>> =
        if (db == null) offlineNotesFlow else flow {
            require(userId.isNotBlank()) { "User ID cannot be blank" }
            val path = "users/$userId/notes"
            emitAll(
                db.collection("users").document(userId).collection("notes")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            NoteItem::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                    .catch { error ->
                        handleFlowError(error, userId, path)
                        throw error
                    }
            )
        }

    fun observeImages(userId: String): Flow<List<SavedImageItem>> =
        if (db == null) offlineImagesFlow else flow {
            require(userId.isNotBlank()) { "User ID cannot be blank" }
            val path = "users/$userId/images"
            emitAll(
                db.collection("users").document(userId).collection("images")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            SavedImageItem::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                    .catch { error ->
                        handleFlowError(error, userId, path)
                        throw error
                    }
            )
        }

    private fun handleFlowError(error: Throwable, expectedUid: String, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth?.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
    }

    suspend fun ensureSeededProfile(defaultName: String?): Result<Boolean> {
        if (db == null) {
            val cleanName = defaultName?.trim()?.takeIf { it.isNotEmpty() }?.take(60)
            if (cleanName != null) {
                offlineProfileFlow.update { current ->
                    (current ?: UserProfileMemory(id = "offline_boss", userId = "offline_boss"))
                        .copy(userName = cleanName)
                }
            }
            return Result.success(false)
        }
        val path = "users/${auth?.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            val doc = userRef.get().await()
            if (doc.exists()) {
                return Result.success(false)
            }

            val cleanName = defaultName?.trim()?.takeIf { it.isNotEmpty() }?.take(60) ?: ""
            val profilePayload = mapOf(
                "userId" to uid,
                "userName" to cleanName,
                "school" to "",
                "courses" to "",
                "friends" to "",
                "yesterdayNote" to "",
                "customMemory" to "",
                "voiceGender" to VoiceGender.MALE.name,
                "jokesUsedToday" to emptyList<String>(),
                "lastJokeDate" to todayDateKey(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            userRef.set(profilePayload).await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemoryProfile(
        userName: String,
        school: String,
        courses: String,
        friends: String,
        yesterdayNote: String,
        customMemory: String
    ): Result<Unit> {
        if (db == null) {
            offlineProfileFlow.update { current ->
                (current ?: UserProfileMemory(id = "offline_boss", userId = "offline_boss")).copy(
                    userName = userName.trim().ifBlank { "Sir" }.take(60),
                    school = school.trim().take(120),
                    courses = courses.trim().take(300),
                    friends = friends.trim().take(300),
                    yesterdayNote = yesterdayNote.trim().take(500),
                    customMemory = customMemory.trim().take(1000)
                )
            }
            return Result.success(Unit)
        }
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "userName" to userName.trim().ifBlank { "Sir" }.take(60),
                    "school" to school.trim().take(120),
                    "courses" to courses.trim().take(300),
                    "friends" to friends.trim().take(300),
                    "yesterdayNote" to yesterdayNote.trim().take(500),
                    "customMemory" to customMemory.trim().take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateVoiceGender(gender: VoiceGender): Result<Unit> {
        if (db == null) {
            offlineProfileFlow.update { current ->
                (current ?: UserProfileMemory(id = "offline_boss", userId = "offline_boss"))
                    .copy(voiceGender = gender.name)
            }
            return Result.success(Unit)
        }
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "voiceGender" to gender.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordJokeUsedToday(jokeKey: String, existingUsed: List<String>, lastDate: String): Result<Unit> {
        val today = todayDateKey()
        val updatedList = if (lastDate == today) {
            (existingUsed + jokeKey).distinct().take(15)
        } else {
            listOf(jokeKey)
        }
        if (db == null) {
            offlineProfileFlow.update { current ->
                (current ?: UserProfileMemory(id = "offline_boss", userId = "offline_boss"))
                    .copy(jokesUsedToday = updatedList, lastJokeDate = today)
            }
            return Result.success(Unit)
        }
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "jokesUsedToday" to updatedList,
                    "lastJokeDate" to today,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addTask(title: String, dueLabel: String = "Today"): Result<Unit> {
        val cleanTitle = title.trim().take(200)
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("Task title cannot be empty."))
        if (db == null) {
            val item = TaskItem(
                id = "off_${UUID.randomUUID()}",
                userId = "offline_boss",
                title = cleanTitle,
                dueLabel = dueLabel.trim().ifBlank { "Today" }.take(80),
                completed = false
            )
            offlineTasksFlow.update { it + item }
            return Result.success(Unit)
        }
        var path = "users/unauthenticated/tasks"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("tasks").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "dueLabel" to dueLabel.trim().ifBlank { "Today" }.take(80),
                    "completed" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleTask(taskId: String, completed: Boolean): Result<Unit> {
        if (db == null) {
            offlineTasksFlow.update { list ->
                list.map { if (it.id == taskId) it.copy(completed = completed) else it }
            }
            return Result.success(Unit)
        }
        var path = "users/unauthenticated/tasks/$taskId"
        return try {
            val uid = requireUserId()
            require(taskId.isNotBlank()) { "Task ID required" }
            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(taskId: String): Result<Unit> {
        if (db == null) {
            offlineTasksFlow.update { list -> list.filterNot { it.id == taskId } }
            return Result.success(Unit)
        }
        var path = "users/unauthenticated/tasks/$taskId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addTimetableEntry(
        courseCode: String,
        dayOfWeek: String,
        timeLabel: String,
        venue: String,
        lecturer: String = "Engr. / Prof."
    ): Result<Unit> {
        val cleanCourse = courseCode.trim().take(40)
        val cleanDay = dayOfWeek.trim().take(20)
        val cleanTime = timeLabel.trim().take(30)
        val cleanVenue = venue.trim().take(60)
        val cleanLecturer = lecturer.trim().ifBlank { "Engr. / Prof." }.take(80)
        if (cleanCourse.isEmpty() || cleanDay.isEmpty() || cleanTime.isEmpty() || cleanVenue.isEmpty()) {
            return Result.failure(IllegalArgumentException("All timetable fields are required."))
        }
        if (db == null) {
            val entry = TimetableEntry(
                id = "off_${UUID.randomUUID()}",
                userId = "offline_boss",
                courseCode = cleanCourse,
                dayOfWeek = cleanDay,
                timeLabel = cleanTime,
                venue = cleanVenue,
                lecturer = cleanLecturer
            )
            offlineTimetableFlow.update { it + entry }
            return Result.success(Unit)
        }
        var path = "users/unauthenticated/timetable"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("timetable").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "courseCode" to cleanCourse,
                    "dayOfWeek" to cleanDay,
                    "timeLabel" to cleanTime,
                    "venue" to cleanVenue,
                    "lecturer" to cleanLecturer,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTimetableEntry(entryId: String): Result<Unit> {
        if (db == null) {
            offlineTimetableFlow.update { list -> list.filterNot { it.id == entryId } }
            return Result.success(Unit)
        }
        var path = "users/unauthenticated/timetable/$entryId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("timetable").document(entryId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        sender: MessageSender,
        text: String,
        mode: JarvisMode,
        hasImage: Boolean = false,
        attachmentPath: String = "",
        attachmentMimeType: String = "",
        attachmentLabel: String = ""
    ): Result<Unit> {
        val cleanAttachPath = attachmentPath.trim()
        val cleanMime = attachmentMimeType.trim().ifBlank {
            if (cleanAttachPath.endsWith(".pdf", ignoreCase = true)) "application/pdf"
            else if (cleanAttachPath.isNotBlank()) "image/png" else ""
        }
        val cleanAttachLabel = attachmentLabel.replace("|", " ").replace("]", "").trim().take(60)
        val attachTag = if (cleanAttachPath.isNotBlank()) {
            "\n[ATTACH_MEDIA:${cleanMime}|${cleanAttachLabel}|${cleanAttachPath}]"
        } else ""
        val cleanText = (text.trim().take(3800) + attachTag).trim().take(4000)
        if (cleanText.isEmpty()) return Result.failure(IllegalArgumentException("Message text cannot be empty."))
        val firestoreMood = if (mode == JarvisMode.SEARCH) JarvisMode.STUDY.name else mode.name
        if (db == null) {
            val msg = ChatMessageRecord(
                id = "off_${UUID.randomUUID()}",
                userId = "offline_boss",
                sender = sender.name,
                text = text.trim().take(4000),
                mood = firestoreMood,
                hasImage = hasImage || cleanMime.startsWith("image/"),
                attachmentPath = cleanAttachPath,
                attachmentMimeType = cleanMime,
                attachmentLabel = cleanAttachLabel,
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
            offlineMessagesFlow.update { (it + msg).takeLast(60) }
            return Result.success(Unit)
        }
        var path = "users/unauthenticated/messages"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("messages").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "sender" to sender.name,
                    "text" to cleanText,
                    "mood" to firestoreMood,
                    "hasImage" to (hasImage || cleanMime.startsWith("image/")),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAndTruncateAfterMessage(
        messageId: String,
        editedText: String,
        mode: JarvisMode = JarvisMode.NORMAL
    ): Result<Unit> {
        val clean = editedText.trim().take(4000)
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Edited message cannot be empty."))
        if (db == null) {
            var found = false
            offlineMessagesFlow.update { list ->
                val idx = list.indexOfFirst { it.id == messageId }
                if (idx < 0) list
                else {
                    found = true
                    list.take(idx + 1).mapIndexed { i, item ->
                        if (i == idx) item.copy(text = clean, isEdited = true, updatedAt = Timestamp.now()) else item
                    }
                }
            }
            return if (found) Result.success(Unit) else Result.failure(NoSuchElementException("Message not found"))
        }
        var path = "users/unauthenticated/messages"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("messages")
            path = col.path
            val snap = col.orderBy("createdAt", Query.Direction.ASCENDING).get().await()
            val docs = snap.documents
            val idx = docs.indexOfFirst { it.id == messageId }
            if (idx < 0) return Result.failure(NoSuchElementException("Message not found"))
            val batch = db.batch()
            for (i in idx until docs.size) {
                batch.delete(docs[i].reference)
            }
            batch.commit().await()
            val targetDoc = docs[idx]
            val existingMood = targetDoc.getString("mood") ?: mode.name
            val existingHasImage = targetDoc.getBoolean("hasImage") ?: false
            val newRef = col.document()
            newRef.set(
                mapOf(
                    "userId" to uid,
                    "sender" to MessageSender.USER.name,
                    "text" to clean,
                    "mood" to existingMood,
                    "hasImage" to existingHasImage,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addNotification(appName: String, senderName: String, body: String): Result<Unit> {
        // Incoming notifications are announced live once and never saved in Inbox.
        return Result.success(Unit)
    }

    suspend fun markNotificationReplied(notifId: String, replyText: String): Result<Unit> {
        if (db == null) {
            offlineNotificationsFlow.update { list ->
                list.map {
                    if (it.id == notifId) it.copy(unread = false, replySent = replyText.trim().take(500))
                    else it
                }
            }
            return Result.success(Unit)
        }
        var path = "users/unauthenticated/notifications/$notifId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("notifications").document(notifId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "unread" to false,
                    "replySent" to replyText.trim().take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notifId: String): Result<Unit> {
        if (db == null) {
            offlineNotificationsFlow.update { list ->
                list.map { if (it.id == notifId) it.copy(unread = false) else it }
            }
            return Result.success(Unit)
        }
        var path = "users/unauthenticated/notifications/$notifId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("notifications").document(notifId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "unread" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addNote(title: String, content: String, courseCode: String = "General"): Result<Unit> {
        val cleanTitle = title.trim().take(120).ifBlank { "Untitled Note" }
        val cleanContent = content.trim().take(4000)
        val cleanCourse = courseCode.trim().take(40).ifBlank { "General" }
        if (db == null) {
            val note = NoteItem(
                id = "off_${UUID.randomUUID()}",
                userId = "offline_boss",
                title = cleanTitle,
                content = cleanContent,
                courseCode = cleanCourse
            )
            offlineNotesFlow.update { listOf(note) + it }
            return Result.success(Unit)
        }
        var path = "users/unauthenticated/notes"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("notes").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "content" to cleanContent,
                    "courseCode" to cleanCourse,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteNote(noteId: String): Result<Unit> {
        if (db == null) {
            offlineNotesFlow.update { list -> list.filterNot { it.id == noteId } }
            return Result.success(Unit)
        }
        var path = "users/unauthenticated/notes/$noteId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("notes").document(noteId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveImage(caption: String, base64: String): Result<Unit> {
        val cleanCaption = caption.trim().take(120).ifBlank { "Memory Image" }
        if (db == null) {
            val item = SavedImageItem(
                id = "off_${UUID.randomUUID()}",
                userId = "offline_boss",
                caption = cleanCaption,
                imageBase64 = base64
            )
            offlineImagesFlow.update { listOf(item) + it }
            return Result.success(Unit)
        }
        var path = "users/unauthenticated/images"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("images").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "caption" to cleanCaption,
                    "imageBase64" to base64,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteImage(imageId: String): Result<Unit> {
        if (db == null) {
            offlineImagesFlow.update { list -> list.filterNot { it.id == imageId } }
            return Result.success(Unit)
        }
        var path = "users/unauthenticated/images/$imageId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("images").document(imageId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
