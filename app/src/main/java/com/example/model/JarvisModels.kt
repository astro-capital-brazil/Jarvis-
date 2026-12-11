package com.example.model

import android.graphics.Bitmap
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class JarvisMode(val label: String) {
    NORMAL("Normal Mode"),
    JIST("Conversational"),
    STUDY("Teacher Mode"),
    ROAST("Roast Mode"),
    HYPE("Hype Mode"),
    EXAM("Exam Mode"),
    TASK("Task Mode"),
    BRIEFING("Morning Briefing"),
    NIGHT_REVIEW("Night Review"),
    VISION("Vision Scan"),
    SEARCH("Live Search");

    companion object {
        fun fromRaw(raw: String?): JarvisMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}

enum class MessageSender {
    USER,
    JARVIS;

    companion object {
        fun fromRaw(raw: String?): MessageSender =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: JARVIS
    }
}

enum class VoiceGender(val displayLabel: String) {
    MALE("Male • Deep Calm"),
    FEMALE("Female • Clear");

    companion object {
        fun fromRaw(raw: String?): VoiceGender =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MALE
    }
}

enum class VoicePersona(
    val displayLabel: String,
    val baseGender: VoiceGender,
    val pitch: Float,
    val rateMultiplier: Float,
    val preferredCountry: String
) {
    MCU_BRITISH_MALE("Jarvis • British", VoiceGender.MALE, 0.94f, 0.98f, "GB"),
    WARM_MENTOR_MALE("Atlas • Deep Warm", VoiceGender.MALE, 0.87f, 0.94f, "US"),
    CRISP_US_MALE("Orion • Natural Male", VoiceGender.MALE, 0.99f, 1.02f, "US"),
    WARM_FEMALE("Aria • Expressive Female", VoiceGender.FEMALE, 1.06f, 1.00f, "GB"),
    BRIGHT_TUTOR_FEMALE("Nova • Clear Tutor", VoiceGender.FEMALE, 1.13f, 1.03f, "US");

    companion object {
        fun fromRaw(raw: String?): VoicePersona =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MCU_BRITISH_MALE
    }
}

enum class VoiceSpeed(val rate: Float, val label: String) {
    SLOW(0.78f, "Slow"),
    NORMAL(1.0f, "Normal"),
    FAST(1.26f, "Fast");

    companion object {
        fun fromRaw(raw: String?): VoiceSpeed =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}

enum class VoiceStyle(val label: String) {
    ENGLISH("Pure English (Natural)"),
    PIDGIN("English + Light Vibe");

    companion object {
        fun fromRaw(raw: String?): VoiceStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ENGLISH
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfileMemory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val school: String = "",
    val courses: String = "",
    val friends: String = "",
    val yesterdayNote: String = "",
    val customMemory: String = "",
    val voiceGender: String = VoiceGender.MALE.name,
    val jokesUsedToday: List<String> = emptyList(),
    val lastJokeDate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TaskItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val dueLabel: String = "Today",
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TimetableEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val courseCode: String = "",
    val dayOfWeek: String = "",
    val timeLabel: String = "",
    val venue: String = "",
    val lecturer: String = "Engr. / Prof.",
    val expiresAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NoteItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val courseCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedImageItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val caption: String = "",
    val imageBase64: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class PdfVaultItem(
    val id: String,
    val title: String,
    val subject: String = "General Study",
    val filePath: String = "",
    val summaryText: String = "",
    val extractedContent: String = "",
    val pageCount: Int = 1,
    val progressPercent: Int = 0,
    val reminderTimeMillis: Long? = null,
    val reminderLabel: String? = null,
    val reminderFired: Boolean = false,
    val isHandwrittenNote: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class TimelineEntry(
    val id: String,
    val topic: String,
    val category: String,
    val summary: String,
    val struggleNote: String = "",
    val passedNote: String = "",
    val dateLabel: String,
    val timeLabel: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class FavouriteMediaItem(
    val id: String,
    val title: String,
    val artist: String = "Unknown Artist",
    val sourceApp: String = "Music Player",
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class ExpenseItem(
    val id: String,
    val title: String,
    val amount: Double,
    val category: String = "Food",
    val dateLabel: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class CreationItem(
    val id: String,
    val title: String,
    val type: String = "Slide / PDF",
    val contentOrPath: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class CallButlerLog(
    val id: String,
    val callerName: String,
    val callCount: Int,
    val timestampMillis: Long = System.currentTimeMillis(),
    val actionTaken: String = "Auto-rejected during class"
)

data class JarvisUiLayoutConfig(
    val showDiagnosticBannerInChat: Boolean = false,
    val showDiagnosticInSettings: Boolean = true,
    val hideModeBadgesInChat: Boolean = true,
    val floatingHudCompactMode: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class SavedChatSession(
    val id: String,
    val title: String,
    val preview: String,
    val messageCount: Int,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val messages: List<ChatMessageRecord> = emptyList()
)

data class JarvisSettingsState(
    val morningGreetingEnabled: Boolean = true,
    val greetingStartHour: Int = 6,
    val greetingStartMinute: Int = 0,
    val voiceSpeed: VoiceSpeed = VoiceSpeed.NORMAL,
    val voiceStyle: VoiceStyle = VoiceStyle.ENGLISH,
    val voicePersona: VoicePersona = VoicePersona.MCU_BRITISH_MALE,
    val handsFreeModeEnabled: Boolean = false,
    val lastMorningGreetingDate: String = "",
    val alwaysListeningEnabled: Boolean = false,
    val floatingOrbEnabled: Boolean = true,
    val siriWakeOverlayEnabled: Boolean = true,
    val silentHudEnabled: Boolean = true,
    val callButlerEnabled: Boolean = true,
    val autopilotClassSilentEnabled: Boolean = true,
    val autopilotEnabled: Boolean = true,
    val autonomyLevel: com.example.intelligence.AutonomyLevel = com.example.intelligence.AutonomyLevel.LEVEL_3_APPROVED,
    val autoOffIdleDataEnabled: Boolean = true,
    val autoOffUnusedRadiosEnabled: Boolean = true,
    val offlineModeForced: Boolean = false,
    val voiceLockPassphrase: String = "",
    val monthlyBudgetNaira: Double = 45000.0,
    val reminderLeadMinutes: Set<Int> = setOf(60, 30, 15, 10, 5),
    val ambientAlertsEnabled: Boolean = true,
    val ambientStorageAlertsEnabled: Boolean = true,
    val crossDeviceRelayEnabled: Boolean = false,
    val preferredAddress: String = "Sir",
    val lowBatteryThresholdPercent: Int = 20,
    val quietHoursEnabled: Boolean = false,
    val quietStartHour: Int = 23,
    val quietEndHour: Int = 6,
    val announceNotificationsWhenLocked: Boolean = false,
    val suppressChargerSpam: Boolean = true,
    val suppressMediaPlaybackSpam: Boolean = true
)

data class SystemConsciousnessState(
    val isOnline: Boolean = true,
    val offlineModeForced: Boolean = false,
    val isScreenInteractive: Boolean = true,
    val isDeviceLocked: Boolean = false,
    val idleSeconds: Long = 0L,
    val lastDataRateKbPerSec: Double = 0.0,
    val activeForegroundApp: String = "JARVIS",
    val mobileDataOn: Boolean = true,
    val wifiOn: Boolean = true,
    val bluetoothOn: Boolean = false,
    val bluetoothInUse: Boolean = false,
    val flashlightOn: Boolean = false,
    val autopilotActive: Boolean = true,
    val autonomyLevel: com.example.intelligence.AutonomyLevel = com.example.intelligence.AutonomyLevel.LEVEL_3_APPROVED,
    val tempDataManagedByJarvis: Boolean = false,
    val lastAutopilotAction: String = "System consciousness armed"
)

data class ExamResultItem(
    val id: String,
    val courseCode: String,
    val topic: String,
    val score: Int,
    val totalQuestions: Int,
    val percent: Int,
    val isExamMode: Boolean,
    val dateLabel: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class HealthSleepLog(
    val id: String,
    val sleepStartLabel: String,
    val wakeLabel: String,
    val durationHours: Double,
    val wellnessNote: String = "Rested",
    val dateLabel: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class EmergencyProfile(
    val bloodGroup: String = "",
    val genotype: String = "",
    val emergencyContacts: String = "",
    val emergencyPhone: String = "",
    val medicalNotes: String = ""
)

data class ScamAlertItem(
    val id: String,
    val sourceApp: String,
    val sender: String,
    val snippet: String,
    val reason: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class PortalCredential(
    val id: String,
    val label: String,
    val url: String,
    val username: String,
    val password: String
)

data class DiagnosticCheckItem(
    val name: String,
    val category: String,
    val passed: Boolean,
    val detail: String,
    val actionHint: String = ""
)

data class DiagnosticReport(
    val generatedAtLabel: String,
    val checks: List<DiagnosticCheckItem>
) {
    val passedCount: Int get() = checks.count { it.passed }
    val totalCount: Int get() = checks.size
}

data class WebSearchResult(
    val title: String,
    val url: String,
    val snippet: String,
    val publishedDate: String = "",
    val domain: String = "",
    val authorityTier: String = "General"
)

data class FetchedSourceContent(
    val title: String,
    val url: String,
    val domain: String,
    val publishedDate: String,
    val authorityTier: String,
    val excerpt: String,
    val fetchSucceeded: Boolean,
    val failureReason: String = ""
)

data class ResearchBundle(
    val query: String,
    val searchResults: List<WebSearchResult>,
    val fetchedSources: List<FetchedSourceContent>,
    val unavailableSources: List<String> = emptyList(),
    val isAcademicFocus: Boolean = false,
    val searchErrors: List<String> = emptyList()
) {
    val hasVerifiedData: Boolean
        get() = searchResults.isNotEmpty() || fetchedSources.any { it.fetchSucceeded }
}

data class QuizQuestion(
    val id: String = "",
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val courseCode: String = "Study"
)

data class QuizState(
    val courseCode: String = "Study",
    val topic: String = "Core Concepts",
    val questions: List<QuizQuestion> = emptyList(),
    val questionCountTarget: Int = 10,
    val selectedAnswers: Map<Int, Int> = emptyMap(),
    val isSubmitted: Boolean = false,
    val score: Int = 0,
    val isExamMode: Boolean = false,
    val timeRemainingSeconds: Int = 300,
    val isTimerActive: Boolean = false,
    val studyPlanText: String = ""
)

data class SupabaseConfig(
    val url: String = "",
    val anonKey: String = "",
    val isConnected: Boolean = false,
    val isSyncing: Boolean = false,
    val lastSyncMessage: String? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessageRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sender: String = MessageSender.JARVIS.name,
    val text: String = "",
    val mood: String = JarvisMode.JIST.name,
    val hasImage: Boolean = false,
    val attachmentPath: String = "",
    val attachmentMimeType: String = "",
    val attachmentLabel: String = "",
    val isEdited: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InboxNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val appName: String = "WhatsApp",
    val senderName: String = "",
    val body: String = "",
    val unread: Boolean = true,
    val replySent: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class BluetoothDeviceInfo(
    val name: String,
    val type: String,
    val signalStrength: String,
    val address: String = "",
    val bondStateLabel: String = "Unknown",
    val deviceClassLabel: String = "Bluetooth",
    val isConnected: Boolean = false,
    val batteryPercent: Int? = null
)

data class DeviceControlsState(
    val brightness: Float = 0.85f,
    val mediaVolumePercent: Int = 70,
    val ringVolumePercent: Int = 70,
    val alarmVolumePercent: Int = 80,
    val flashlightOn: Boolean = false,
    val wifiOn: Boolean = true,
    val mobileDataOn: Boolean = true,
    val hotspotOn: Boolean = false,
    val airplaneModeOn: Boolean = false,
    val dataSaverOn: Boolean = false,
    val eyeProtectionOn: Boolean = false,
    val darkModeOn: Boolean = true,
    val autoRotateOn: Boolean = true,
    val autoBrightnessOn: Boolean = false,
    val ringerMode: String = "Normal",
    val doNotDisturbOn: Boolean = false,
    val bluetoothOn: Boolean = false,
    val bluetoothScanning: Boolean = false,
    val discoveredDevices: List<BluetoothDeviceInfo> = emptyList(),
    val connectedDevice: String? = null,
    val bluetoothDiagnostics: String = "",
    val bluetoothTroubleshootingTip: String? = null,
    val locationOn: Boolean = true,
    val nfcOn: Boolean = false,
    val batterySaverOn: Boolean = false,
    val batteryPercent: Int = 100,
    val ringerLabel: String = "Normal",
    val activeActionBanner: String? = null
)

data class DraftReplyState(
    val notificationId: String,
    val senderName: String,
    val draftText: String
)

data class PendingImageAttachment(
    val bitmap: Bitmap,
    val label: String,
    val isHandwrittenNote: Boolean = false,
    val savedFilePath: String? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class GeneralInteractionRecord(
    val id: String = "",
    val category: String = "",
    val summary: String = "",
    val appName: String = "",
    val targetName: String = "",
    val timestampMillis: Long = System.currentTimeMillis()
)

enum class MemoryCategory(val id: String, val displayName: String, val iconName: String) {
    USER_PREFERENCES("user_preferences", "User Preferences", "Tune"),
    PERSONAL_CONTEXT("personal_context", "Personal Context", "Person"),
    EDUCATION_LEARNING("education_learning", "Education & Learning", "School"),
    PROJECTS("projects", "Projects", "Folder"),
    RELATIONSHIPS("relationships", "People & Relationships", "Group"),
    GOALS_PLANS("goals_plans", "Goals & Plans", "Flag"),
    TECHNICAL_CONFIG("technical_config", "Technical Configurations", "Settings"),
    ONGOING_TASKS("ongoing_tasks", "Ongoing Tasks", "Assignment");

    companion object {
        fun fromId(id: String?): MemoryCategory {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: PERSONAL_CONTEXT
        }
    }
}

enum class MemoryRetentionTier {
    TEMPORARY,
    LONG_TERM;

    companion object {
        fun fromRaw(raw: String?): MemoryRetentionTier =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LONG_TERM
    }
}

@Keep
@IgnoreExtraProperties
data class JarvisMemoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val categoryId: String = MemoryCategory.PERSONAL_CONTEXT.id,
    val key: String = "",
    val content: String = "",
    val confidence: Float = 1.0f,
    val source: String = "conversation",
    val isAutoCollected: Boolean = true,
    val retentionTier: String = MemoryRetentionTier.LONG_TERM.name,
    val expiresAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val category: MemoryCategory
        get() = MemoryCategory.fromId(categoryId)

    val tier: MemoryRetentionTier
        get() = MemoryRetentionTier.fromRaw(retentionTier)

    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return tier == MemoryRetentionTier.TEMPORARY && expiresAtMillis != null && nowMillis > expiresAtMillis
    }
}
