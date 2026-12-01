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
            id = "offline_boss",
            userId = "offline_boss",
            userName = "Elijah Limson (Boss)"
        )
    )
    private val offlineTasksFlow = MutableStateFlow(
        listOf(
            TaskItem(id = "off_t1", userId = "offline_boss", title = "Review MEE 201 Thermodynamics First Law", dueLabel = "Today 4:00 PM", completed = false),
            TaskItem(id = "off_t2", userId = "offline_boss", title = "Solve MEE 202 Fluid Mechanics assignment", dueLabel = "Today 7:00 PM", completed = false),
            TaskItem(id = "off_t3", userId = "offline_boss", title = "Link up with Michael Yakubu & Simon", dueLabel = "Evening", completed = false)
        )
    )
    private val offlineTimetableFlow = MutableStateFlow(
        listOf(
            TimetableEntry(id = "off_tt1", userId = "offline_boss", courseCode = "MEE 201", dayOfWeek = "Monday", timeLabel = "8:00 AM", venue = "SEET Lecture Theatre", lecturer = "Engr. Dr. Bello"),
            TimetableEntry(id = "off_tt2", userId = "offline_boss", courseCode = "MEE 202", dayOfWeek = "Tuesday", timeLabel = "10:00 AM", venue = "Mech Eng Drawing Studio", lecturer = "Engr. Musa")
        )
    )
    private val offlineMessagesFlow = MutableStateFlow(
        listOf(
            ChatMessageRecord(
                id = "off_m1",
                userId = "offline_boss",
                sender = MessageSender.JARVIS.name,
                text = "JARVIS online in Offline Fallback Mode, Boss. System navigation, voice commands, flashlight/Wi-Fi/Bluetooth controls, timetable, CBT mock exams, notes, and offline AI chat are all ready.",
                mood = JarvisMode.JIST.name,
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
        )
    )
    private val offlineNotificationsFlow = MutableStateFlow(
        listOf(
            InboxNotification(id = "off_n1", userId = "offline_boss", appName = "Phone", senderName = "Michael Yakubu", body = "Missed call at 7:40 AM", unread = true),
            InboxNotification(id = "off_n2", userId = "offline_boss", appName = "WhatsApp", senderName = "David", body = "Hey, have you finished the Kirchhoff loop assignment yet?", unread = true)
        )
    )
    private val offlineNotesFlow = MutableStateFlow<List<NoteItem>>(emptyList())
    private val offlineImagesFlow = MutableStateFlow<List<SavedImageItem>>(emptyList())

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
        if (db == null) offlineNotificationsFlow else flow {
            require(userId.isNotBlank()) { "User ID cannot be blank" }
            val path = "users/$userId/notifications"
            emitAll(
                db.collection("users").document(userId).collection("notifications")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            InboxNotification::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                    .catch { error ->
                        handleFlowError(error, userId, path)
                        throw error
                    }
            )
        }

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
                val oldSchool = doc.getString("school").orEmpty()
                val oldCourses = doc.getString("courses").orEmpty()
                val oldCustom = doc.getString("customMemory").orEmpty()
                if (oldSchool.contains("Zaria", ignoreCase = true) ||
                    oldSchool.contains("Ahmadu Bello", ignoreCase = true) ||
                    oldCourses.contains("PHY 202, EEE 204", ignoreCase = true)
                ) {
                    val migratedCustom = if (oldCustom.contains("Gombe", ignoreCase = true)) {
                        oldCustom
                    } else {
                        "Lives in Gombe. Mechanical Engineering 200L student at MAU, Yola. Loves Nigerian Pidgin + sharp English vibes."
                    }
                    userRef.update(
                        mapOf(
                            "school" to "Modibbo Adama University (MAU), Yola",
                            "courses" to "MEE 201, MEE 202, MEE 203, MTH 201, GST 201",
                            "yesterdayNote" to "Mechanical Engineering 200L at MAU Yola — Thermodynamics & Fluid Mechanics.",
                            "customMemory" to migratedCustom.take(1000),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                return Result.success(false)
            }

            val cleanName = defaultName?.trim()?.takeIf { it.isNotEmpty() }?.take(60) ?: "Elijah Limson (Boss)"
            val profilePayload = mapOf(
                "userId" to uid,
                "userName" to cleanName,
                "school" to "Modibbo Adama University (MAU), Yola",
                "courses" to "MEE 201, MEE 202, MEE 203, MTH 201, GST 201",
                "friends" to "Michael Yakubu, David, Simon, Joseph",
                "yesterdayNote" to "Studied Mechanical Engineering 200L (Thermodynamics & Fluid Mechanics) for MAU Yola.",
                "customMemory" to "Lives in Gombe. Mechanical Engineering 200 Level student at MAU, Yola. Loves Nigerian Pidgin + sharp English vibes.",
                "voiceGender" to VoiceGender.MALE.name,
                "jokesUsedToday" to emptyList<String>(),
                "lastJokeDate" to todayDateKey(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            userRef.set(profilePayload).await()

            val batch = db.batch()
            val tt1 = userRef.collection("timetable").document()
            batch.set(
                tt1,
                mapOf(
                    "userId" to uid,
                    "courseCode" to "MEE 201",
                    "dayOfWeek" to "Monday",
                    "timeLabel" to "8:00 AM",
                    "venue" to "SEET Lecture Theatre",
                    "lecturer" to "Engr. Dr. Bello",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val tt2 = userRef.collection("timetable").document()
            batch.set(
                tt2,
                mapOf(
                    "userId" to uid,
                    "courseCode" to "MEE 202",
                    "dayOfWeek" to "Tuesday",
                    "timeLabel" to "10:00 AM",
                    "venue" to "Mech Eng Drawing Studio",
                    "lecturer" to "Engr. Musa",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            listOf(
                "Review MEE 201 Thermodynamics First Law" to "Today 4:00 PM",
                "Solve MEE 202 Fluid Mechanics assignment" to "Today 7:00 PM",
                "Link up with Michael Yakubu & Simon" to "Evening"
            ).forEach { (title, due) ->
                val tRef = userRef.collection("tasks").document()
                batch.set(
                    tRef,
                    mapOf(
                        "userId" to uid,
                        "title" to title,
                        "dueLabel" to due,
                        "completed" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            listOf(
                Triple("Phone", "Michael Yakubu", "Missed call at 7:40 AM"),
                Triple("WhatsApp", "Michael Yakubu", "Hey Boss, how's your morning going?"),
                Triple("WhatsApp", "David", "Have you finished the Kirchhoff loop assignment?"),
                Triple("WhatsApp", "Joseph", "We're already seated in the front row at LT 4")
            ).forEach { (app, sender, body) ->
                val nRef = userRef.collection("notifications").document()
                batch.set(
                    nRef,
                    mapOf(
                        "userId" to uid,
                        "appName" to app,
                        "senderName" to sender,
                        "body" to body,
                        "unread" to true,
                        "replySent" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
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
                    userName = userName.trim().ifBlank { "Boss" }.take(60),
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
                    "userName" to userName.trim().ifBlank { "Boss" }.take(60),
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
        hasImage: Boolean = false
    ): Result<Unit> {
        val cleanText = text.trim().take(4000)
        if (cleanText.isEmpty()) return Result.failure(IllegalArgumentException("Message text cannot be empty."))
        val firestoreMood = if (mode == JarvisMode.SEARCH) JarvisMode.STUDY.name else mode.name
        if (db == null) {
            val msg = ChatMessageRecord(
                id = "off_${UUID.randomUUID()}",
                userId = "offline_boss",
                sender = sender.name,
                text = cleanText,
                mood = firestoreMood,
                hasImage = hasImage,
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
                    "hasImage" to hasImage,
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

    suspend fun addNotification(appName: String, senderName: String, body: String): Result<Unit> {
        if (db == null) {
            val notif = InboxNotification(
                id = "off_${UUID.randomUUID()}",
                userId = "offline_boss",
                appName = appName.trim().ifBlank { "WhatsApp" }.take(40),
                senderName = senderName.trim().ifBlank { "Unknown" }.take(80),
                body = body.trim().ifBlank { "New message" }.take(500),
                unread = true,
                replySent = ""
            )
            offlineNotificationsFlow.update { listOf(notif) + it }
            return Result.success(Unit)
        }
        var path = "users/unauthenticated/notifications"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("notifications").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "appName" to appName.trim().ifBlank { "WhatsApp" }.take(40),
                    "senderName" to senderName.trim().ifBlank { "Unknown" }.take(80),
                    "body" to body.trim().ifBlank { "New message" }.take(500),
                    "unread" to true,
                    "replySent" to "",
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
