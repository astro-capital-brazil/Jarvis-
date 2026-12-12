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

        // 2. Detect Assignment & Auto-Solve (strict: requires course code + explicit date + explicit time)
        val assignmentEvent = engine.detectAcademicOrScheduleEvent(
            "Assignment PHY 104: What is thermodynamics? Submit on Monday by 4pm",
            "Prof Adeleke"
        )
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

        // 4. Freshly saved events stay quiet during the initial breathing-room window, then fire countdown reminders
        engine.clearAllEvents()
        val nowMs = System.currentTimeMillis()
        val targetMs = nowMs + 26 * 3_600_000L
        val eventWithTarget = testEvent.copy(
            id = "phy101_countdown",
            targetTimeMillis = targetMs,
            createdAtMillis = nowMs
        )
        engine.saveAcademicScheduleEvent(eventWithTarget)
        assertEquals(0, engine.evaluateDueReminders(nowMillis = nowMs, preferredAddr = "Sir").size)

        val twoHoursLaterMs = nowMs + 2 * 3_600_000L
        val reminders = engine.evaluateDueReminders(nowMillis = twoHoursLaterMs, preferredAddr = "Sir")
        assertTrue(reminders.isNotEmpty())
        val spoken = reminders.first().spokenText
        assertTrue(spoken.contains("PHY 101"))
        assertTrue(
            spoken.contains("hours", ignoreCase = true) ||
                spoken.contains("left", ignoreCase = true) ||
                spoken.contains("starts", ignoreCase = true)
        )

        // 5. User says "I know" or "I carried it" -> silences further reminders
        val ack = engine.acknowledgeActiveReminders()
        assertTrue(ack.contains("stay quiet", ignoreCase = true) || ack.contains("keep quiet", ignoreCase = true))
        val nextReminders = engine.evaluateDueReminders(nowMillis = twoHoursLaterMs + 3_600_000L, preferredAddr = "Sir")
        assertEquals(0, nextReminders.size)
    }

    @Test
    fun `strict academic detection rejects incomplete messages and stays quiet while studying`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = AcademicAndScheduleIntelligenceEngine.getInstance(context)
        engine.clearAllEvents()

        // Missing explicit time -> MUST NOT save
        assertNull(engine.detectAcademicOrScheduleEvent("MEE 201 test tomorrow", "WhatsApp"))
        // Missing course code and time -> MUST NOT save
        assertNull(engine.detectAcademicOrScheduleEvent("test today", "WhatsApp"))
        // Casual study question -> MUST NOT save
        assertNull(engine.detectAcademicOrScheduleEvent("What is thermodynamics?", "WhatsApp"))

        // Complete details (course code + date + time) -> MUST save cleanly & deduplicate
        val validTest = engine.detectAcademicOrScheduleEvent("There is a PHY 101 test tomorrow at 10am", "Class Rep")
        assertNotNull(validTest)
        engine.saveAcademicScheduleEvent(validTest!!)
        engine.saveAcademicScheduleEvent(validTest.copy(id = "dup_id"))
        assertEquals(1, engine.events.value.size)

        // Studying the PDF/topic keeps reminders quiet right away (cool-off)
        val futureTarget = System.currentTimeMillis() + 24 * 3_600_000L
        engine.saveAcademicScheduleEvent(validTest.copy(targetTimeMillis = futureTarget))
        engine.markTopicRecentlyViewedOrStudied("PHY 101")
        val quietReminders = engine.evaluateDueReminders(nowMillis = System.currentTimeMillis(), preferredAddr = "Boss")
        assertEquals(0, quietReminders.size)
    }

    @Test
    fun `system ui tasks and notifications are purged while manual tasks remain`() {
        val repo = JarvisFirestoreRepository(db = null)
        kotlinx.coroutines.runBlocking {
            repo.addTask("System UI notification check", "Today")
            repo.addTask("Jarvis Watcher auto sample", "Today")
            repo.addTask("Buy lab coat", "Today")

            repo.purgeNotificationsAndSystemUiTasks()

            val remainingTasks = repo.observeTasks("test_user").first()
            assertEquals(1, remainingTasks.size)
            assertEquals("Buy lab coat", remainingTasks.first().title)
            val remainingNotifs = repo.observeNotifications("test_user").first()
            assertEquals(0, remainingNotifs.size)
        }
    }

    @Test
    fun `natural filler stripping and silent media routing work for spoken commands`() {
        assertEquals(
            "open my WhatsApp now",
            com.example.intelligence.ContextAndNluEngine.normalizeNaturalText("okay just open my WhatsApp now")
        )
        assertTrue(com.example.viewmodel.JarvisTalkPolicy.isSilentTaskCommand("play the next song"))
        assertTrue(com.example.viewmodel.JarvisTalkPolicy.isSilentTaskCommand("play my music"))
        assertTrue(com.example.viewmodel.JarvisTalkPolicy.isSilentTaskCommand("play next"))
    }

    @Test
    fun `schedule inbox pane hides simulate notification button`() {
        composeRule.setContent {
            JarvisTheme {
                com.example.ui.ScheduleInboxPane(
                    tasks = emptyList(),
                    timetable = emptyList(),
                    notifications = emptyList(),
                    draftReply = null,
                    onToggleTask = {},
                    onAddTask = { _, _ -> },
                    onDeleteTask = {},
                    onAddTimetable = { _, _, _, _, _ -> },
                    onDeleteTimetable = {},
                    onSimulateNotification = {},
                    onSelectNotificationReply = {},
                    onUpdateDraftText = {},
                    onSendDraftReply = {}
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(
            0,
            composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("simulate_notification_button"))
                .fetchSemanticsNodes().size
        )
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
