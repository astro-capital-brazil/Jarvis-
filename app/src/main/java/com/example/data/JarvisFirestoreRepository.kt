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
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class JarvisFirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun todayDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun observeProfileMemory(userId: String): Flow<UserProfileMemory?> = flow {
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
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeTasks(userId: String): Flow<List<TaskItem>> = flow {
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

    fun observeTimetable(userId: String): Flow<List<TimetableEntry>> = flow {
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

    fun observeMessages(userId: String): Flow<List<ChatMessageRecord>> = flow {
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

    fun observeNotifications(userId: String): Flow<List<InboxNotification>> = flow {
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

    fun observeNotes(userId: String): Flow<List<NoteItem>> = flow {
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

    fun observeImages(userId: String): Flow<List<SavedImageItem>> = flow {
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
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
    }

    suspend fun ensureSeededProfile(defaultName: String?): Result<Boolean> {
        val path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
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
                Triple("WhatsApp", "Michael Yakubu", "Waxup boss"),
                Triple("WhatsApp", "David", "Omo you don finish the Kirchhoff loop assignment?"),
                Triple("WhatsApp", "Joseph", "We dey LT 4 front row already o")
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
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val today = todayDateKey()
            val updatedList = if (lastDate == today) {
                (existingUsed + jokeKey).distinct().take(15)
            } else {
                listOf(jokeKey)
            }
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
        var path = "users/unauthenticated/tasks"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(200)
            require(cleanTitle.isNotEmpty()) { "Task title cannot be empty." }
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
        var path = "users/unauthenticated/timetable"
        return try {
            val uid = requireUserId()
            val cleanCourse = courseCode.trim().take(40)
            val cleanDay = dayOfWeek.trim().take(20)
            val cleanTime = timeLabel.trim().take(30)
            val cleanVenue = venue.trim().take(60)
            val cleanLecturer = lecturer.trim().ifBlank { "Engr. / Prof." }.take(80)
            require(cleanCourse.isNotEmpty() && cleanDay.isNotEmpty() && cleanTime.isNotEmpty() && cleanVenue.isNotEmpty()) {
                "All timetable fields are required."
            }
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
        var path = "users/unauthenticated/messages"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(4000)
            require(cleanText.isNotEmpty()) { "Message text cannot be empty." }
            val docRef = db.collection("users").document(uid).collection("messages").document()
            path = docRef.path
            val firestoreMood = if (mode == JarvisMode.SEARCH) JarvisMode.STUDY.name else mode.name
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
        var path = "users/unauthenticated/notes"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120).ifBlank { "Untitled Note" }
            val cleanContent = content.trim().take(4000)
            val cleanCourse = courseCode.trim().take(40).ifBlank { "General" }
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
        var path = "users/unauthenticated/images"
        return try {
            val uid = requireUserId()
            val cleanCaption = caption.trim().take(120).ifBlank { "Memory Image" }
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
