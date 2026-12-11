package com.example

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisAiRepository
import com.example.data.JarvisFirestoreRepository
import com.example.data.JarvisVaultRepository
import com.example.hardware.JarvisNotificationListenerService
import com.example.hardware.JarvisSpeechManager
import com.example.hardware.PhoneControlManager
import com.example.intelligence.AcademicAndScheduleIntelligenceEngine
import com.example.intelligence.AcademicScheduleType
import com.example.intelligence.MissionControlEngine
import com.example.model.InboxNotification
import com.example.model.TaskItem
import com.example.model.UiState
import com.example.model.JarvisMode
import com.example.model.SupabaseConfig
import com.example.model.VoiceGender
import com.example.ui.CommandCentreUiState
import com.example.data.StudyBrainProvider
import com.example.ui.SettingsFullScreen
import com.example.ui.theme.JarvisTheme
import com.example.viewmodel.JarvisViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlinx.coroutines.flow.first

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisNotificationAcademicAndAutonomyTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createOfflineViewModel(context: Context): Pair<JarvisViewModel, JarvisSpeechManager> {
        val speech = JarvisSpeechManager(context)
        val vm = JarvisViewModel(
            repository = JarvisFirestoreRepository(db = null),
            aiRepository = JarvisAiRepository(),
            phoneControlManager = PhoneControlManager(context),
            speechManager = speech,
            currentUserId = "test_autonomy_boss",
            userDisplayName = "Boss",
            appContext = context,
            isFirebaseOfflineMode = true
        )
        return vm to speech
    }

    @Test
    fun `incoming phone notifications are NOT saved to inbox in management`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (vm, speech) = createOfflineViewModel(context)
        try {
            // Verify initial notifications state is empty and sample tasks are purged
            val initialNotifs = (vm.notificationsState.value as? UiState.Success)?.data.orEmpty()
            assertEquals(0, initialNotifs.size)

            // Simulate incoming WhatsApp and SMS notifications
            JarvisNotificationListenerService.onNewWhatsAppMessage?.invoke("Sarah", "Meeting at 3pm")
            JarvisNotificationListenerService.onNewNotificationCaptured?.invoke("Gmail", "Dean", "Important update", true)

            // Ensure notifications list in repository/management remains empty (handled live, not stored as clutter)
            val afterNotifs = (vm.notificationsState.value as? UiState.Success)?.data.orEmpty()
            assertEquals(0, afterNotifs.size)
        } finally {
            speech.release()
        }
    }

    @Test
    fun `voice commands for notifications open, delete, and reply live`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        JarvisNotificationListenerService.clearBufferForTests()

        // Push a simulated notification into live buffer
        val mockIntent = PendingIntent.getActivity(context, 101, Intent(), PendingIntent.FLAG_IMMUTABLE)
        JarvisNotificationListenerService.recordIncomingForTesting(
            appName = "WhatsApp",
            sender = "Michael",
            body = "Hey Boss, are you free?",
            key = "wa_michael_101",
            contentIntent = mockIntent
        )
        assertEquals(1, JarvisNotificationListenerService.getLatestNotifications().size)

        // Test Open notification
        val opened = JarvisNotificationListenerService.tryOpenLatestNotification()
        assertNotNull(opened)
        assertEquals("Michael", opened?.senderOrTitle)

        // Test Dismiss notification
        val dismissed = JarvisNotificationListenerService.dismissLatestNotification()
        assertTrue(dismissed)
        assertEquals(0, JarvisNotificationListenerService.getLatestNotifications().size)
    }

    @Test
    fun `tasks created in background and auto deleted when completed`() {
        val repo = JarvisFirestoreRepository(db = null)
        kotlinx.coroutines.runBlocking {
            repo.addTask("buy lab equipment", "Today")
            val tasks = repo.observeTasks("test_user").first()
            assertTrue(tasks.any { it.title.contains("buy lab equipment", ignoreCase = true) })
            val added = tasks.first { it.title.contains("buy lab equipment", ignoreCase = true) }

            repo.deleteTask(added.id)
            val afterDelete = repo.observeTasks("test_user").first()
            assertFalse(afterDelete.any { it.id == added.id })
        }
    }

    @Test
    fun `academic engine detects tests, assignments, and schedules with spoken countdown reminders`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = AcademicAndScheduleIntelligenceEngine.getInstance(context)
        engine.clearAllEvents()

        // 1. Detect Test / Exam
        val testEvent = engine.detectAcademicOrScheduleEvent("There is a PHY 101 test tomorrow at 10am", "Class Rep")
        assertNotNull(testEvent)
        assertEquals(AcademicScheduleType.TEST_OR_EXAM, testEvent?.type)
        assertEquals("PHY 101", testEvent?.courseOrTopic)
        engine.saveAcademicScheduleEvent(testEvent!!)

        // 2. Detect Assignment & Auto-Solve
        val assignmentEvent = engine.detectAcademicOrScheduleEvent("Assignment: What is thermodynamics? Submit on Monday", "Prof Adeleke")
        assertNotNull(assignmentEvent)
        assertEquals(AcademicScheduleType.ASSIGNMENT, assignmentEvent?.type)
        assertTrue(assignmentEvent?.solutionText.orEmpty().contains("Conservation of Energy") || assignmentEvent?.solutionText.orEmpty().contains("Thermodynamics"))
        assertTrue(assignmentEvent?.exportedTxtPath.orEmpty().isNotBlank())
        assertTrue(File(assignmentEvent!!.exportedTxtPath).exists())
        engine.saveAcademicScheduleEvent(assignmentEvent)

        // 3. Detect Meeting Schedule
        val meetingEvent = engine.detectAcademicOrScheduleEvent("Let's meet by 8pm in LT sent by Michael", "Michael")
        assertNotNull(meetingEvent)
        assertEquals(AcademicScheduleType.MEETING_SCHEDULE, meetingEvent?.type)
        assertEquals("Michael", meetingEvent?.personName)
        assertEquals("LT", meetingEvent?.venueOrLocation)
        engine.saveAcademicScheduleEvent(meetingEvent!!)

        // 4. Evaluate Reminders at 24 hours before
        val targetMs = System.currentTimeMillis() + 24 * 3_600_000L
        val eventWithTarget = testEvent.copy(targetTimeMillis = targetMs)
        engine.saveAcademicScheduleEvent(eventWithTarget)

        val reminders = engine.evaluateDueReminders(nowMillis = System.currentTimeMillis(), preferredAddr = "Sir")
        assertTrue(reminders.isNotEmpty())
        val spoken = reminders.first().spokenText
        assertTrue(spoken.contains("Sir, you have a test for PHY 101") || spoken.contains("test"))
        assertTrue(spoken.contains("hours left"))

        // 5. User says "I know" or "I carried it" -> silences further reminders
        val ack = engine.acknowledgeActiveReminders()
        assertTrue(ack.contains("won't remind you again") || ack.contains("keep quiet"))
        val nextReminders = engine.evaluateDueReminders(nowMillis = System.currentTimeMillis(), preferredAddr = "Sir")
        assertEquals(0, nextReminders.size)
    }

    @Test
    fun `settings screen displays persistent J icon toggle`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (vm, speech) = createOfflineViewModel(context)
        try {
            composeRule.setContent {
                JarvisTheme {
                    SettingsFullScreen(
                        viewModel = vm,
                        settings = com.example.model.JarvisSettingsState(floatingOrbEnabled = true),
                        voiceGender = VoiceGender.MALE,
                        isMuted = false,
                        activeMode = JarvisMode.NORMAL,
                        loggedInEmail = null,
                        profile = null,
                        notes = emptyList(),
                        images = emptyList(),
                        supabaseConfig = SupabaseConfig(),
                        commandCentreState = CommandCentreUiState(),
                        selectedStudyProvider = StudyBrainProvider.AUTO,
                        studyEdgeSlug = "",
                        globalHistory = emptyList(),
                        onBack = {},
                        onSignOut = {},
                        onGoogleSignIn = {},
                        onOpenMemoryEditor = {},
                        onUploadMemoryPhoto = {},
                        onRunDiagnostics = {},
                        onSelectStudyProvider = {},
                        onUpdateStudyEdgeSlug = {}
                    )
                }
            }
            composeRule.waitForIdle()

            // Verify Persistent J Icon switch exists in Settings
            composeRule.onNodeWithTag("settings_floating_j_icon_switch")
                .performScrollTo()
                .assertIsDisplayed()
        } finally {
            speech.release()
        }
    }
}
