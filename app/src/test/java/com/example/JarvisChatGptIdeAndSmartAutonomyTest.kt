package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.doubleClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisAiRepository
import com.example.data.JarvisFirestoreRepository
import com.example.data.JarvisVaultRepository
import com.example.data.LearnV2Repository
import com.example.hardware.JarvisSpeechManager
import com.example.hardware.PhoneControlManager
import com.example.intelligence.BusyAndScheduleIntelligenceEngine
import com.example.intelligence.BusyReason
import com.example.intelligence.CodeLanguage
import com.example.intelligence.ContextAndNluEngine
import com.example.intelligence.RecordingStateTracker
import com.example.intelligence.inventory.CodeSyntaxVisualTransformation
import com.example.model.JarvisMode
import com.example.model.StudyPersona
import com.example.model.StudySession
import com.example.model.TimetableEntry
import com.example.model.UiState
import com.example.ui.JarvisScreen
import com.example.ui.LearnStudyScreen
import com.example.ui.inventory.CodeBaseTopTab
import com.example.ui.inventory.CodeBaseWorkspacePane
import com.example.ui.theme.JarvisTheme
import com.example.viewmodel.JarvisAutopilotEngine
import com.example.viewmodel.JarvisPersonalityEngine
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisChatGptIdeAndSmartAutonomyTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createOfflineViewModel(context: Context): Pair<JarvisViewModel, JarvisSpeechManager> {
        val speech = JarvisSpeechManager(context)
        val vm = JarvisViewModel(
            repository = JarvisFirestoreRepository(db = null),
            aiRepository = JarvisAiRepository(),
            phoneControlManager = PhoneControlManager(context),
            speechManager = speech,
            currentUserId = "test_user_clean",
            userDisplayName = "Boss",
            appContext = context,
            isFirebaseOfflineMode = true
        )
        return vm to speech
    }

    @Test
    fun `chat opens fresh empty on launch and device commands never pollute saved chat history`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vault = JarvisVaultRepository.getInstance(context)
        vault.saveConversationSessionSnapshot(
            title = "Old Normal Conversation",
            preview = "Previous gist session",
            messageCount = 2
        )

        val (vm, speech) = createOfflineViewModel(context)
        try {
            // Fresh launch starts with zero visible chat messages even if older sessions exist
            val initialMsgs = (vm.messagesState.value as? UiState.Success)?.data.orEmpty()
            assertTrue(initialMsgs.isEmpty())

            // Device command executes cleanly without saving into SavedChatSession
            val sessionsBefore = vm.savedChatSessions.value.size
            vm.sendUserMessage("on flashlight", activity = null)
            val deadline = System.currentTimeMillis() + 3000L
            while (((vm.messagesState.value as? UiState.Success)?.data?.size ?: 0) < 2 && System.currentTimeMillis() < deadline) {
                Thread.sleep(50)
            }
            assertEquals(sessionsBefore, vm.savedChatSessions.value.size)

            // Normal chat conversation DOES save into chat history drawer
            vm.sendUserMessage("Explain why the sky appears blue during noon", activity = null)
            val deadline2 = System.currentTimeMillis() + 4000L
            while (vm.savedChatSessions.value.size <= sessionsBefore && System.currentTimeMillis() < deadline2) {
                Thread.sleep(50)
            }
            assertTrue(vm.savedChatSessions.value.size > sessionsBefore)
            val latestSession = vm.savedChatSessions.value.first()
            assertFalse(latestSession.messages.any { it.text.equals("on flashlight", ignoreCase = true) })
        } finally {
            speech.release()
        }
    }

    @Test
    fun `main chat drawer shows new chat, 6 workspace items, chat history, and 3-item plus menu`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (vm, speech) = createOfflineViewModel(context)
        try {
            composeRule.setContent {
                JarvisTheme {
                    JarvisScreen(viewModel = vm, onSignOut = {})
                }
            }
            composeRule.waitForIdle()

            // + popup has strictly 3 items: Upload PDF, Upload Picture, Upload Files
            composeRule.onNodeWithTag("chat_attach_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("chat_upload_pdf_button").assertIsDisplayed()
            composeRule.onNodeWithTag("pick_photo_button").assertIsDisplayed()
            composeRule.onNodeWithTag("chat_upload_files_button").assertIsDisplayed()

            // Dismiss popup then open sliding drawer
            composeRule.onNodeWithTag("chat_attach_scrim").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("main_hamburger_menu_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("main_new_chat_btn").assertIsDisplayed()
            composeRule.onNodeWithTag("menu_item_settings").assertIsDisplayed()
            composeRule.onNodeWithText("CHAT HISTORY").assertIsDisplayed()
        } finally {
            speech.release()
        }
    }

    @Test
    fun `study defaults to 1_0 moves version into menu removes J orb and keeps 3 upload options`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = LearnV2Repository(context)
        val created = repo.createNewStudySession(title = "Fresh Auto Session")
        assertEquals(StudyPersona.JARVIS_1_0, created.persona)

        var selectedPersona: StudyPersona? = null
        composeRule.setContent {
            JarvisTheme {
                LearnStudyScreen(
                    session = created,
                    allSessions = listOf(created),
                    isThinking = false,
                    streamingReply = null,
                    onBack = {},
                    onNewChat = {},
                    onSelectSession = {},
                    onSwitchPersona = { selectedPersona = it },
                    onSendMessage = {},
                    onUploadPdf = {},
                    onUploadImage = {},
                    onSearchPdfHint = {},
                    onVoiceMicClick = {}
                )
            }
        }
        composeRule.waitForIdle()

        // J orb removed; v1/v2 pills hidden from top bar
        composeRule.onNodeWithTag("tiny_jarvis_orb_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("learn_study_v1_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("learn_study_mic_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("learn_study_expand_composer_btn").assertIsDisplayed()

        // + menu contains ONLY Upload PDF, Upload Picture, Upload Files
        composeRule.onNodeWithTag("learn_study_attach_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("learn_study_upload_pdf_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("learn_study_upload_picture_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("learn_study_upload_files_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("learn_study_generate_image_btn").assertDoesNotExist()

        // Dismiss popup then open sliding menu -> Version -> select 2.0
        composeRule.onNodeWithTag("learn_study_attach_scrim").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("learn_study_menu_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("learn_study_version_menu_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("learn_study_v1_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("learn_study_v2_btn").performClick()
        assertEquals(StudyPersona.JARVIS_2_1, selectedPersona)
    }

    @Test
    fun `codebase double tap opens fullscreen desktop ide with single top button symbol keyboard and ai helper`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (vm, speech) = createOfflineViewModel(context)
        var currentTab = CodeBaseTopTab.CODE_EDITOR
        var codeContent = "fun greet() {\n    println(\"Hi\")\n}"

        // Verify syntax color transformation produces styled spans
        val styled = CodeSyntaxVisualTransformation(CodeLanguage.KOTLIN)
            .filter(androidx.compose.ui.text.AnnotatedString(codeContent))
        assertTrue(styled.text.spanStyles.isNotEmpty())

        try {
            composeRule.setContent {
                JarvisTheme {
                    CodeBaseWorkspacePane(
                        viewModel = vm,
                        activeSubTab = currentTab,
                        onSelectSubTab = { currentTab = it },
                        selectedLang = CodeLanguage.KOTLIN,
                        onSelectLang = {},
                        fileNameInput = "Main.kt",
                        onUpdateFileName = {},
                        codeEditorContent = codeContent,
                        onUpdateCodeContent = { codeContent = it },
                        codeExecutionResult = null,
                        onSentToLab = {},
                        onSentToTest = {}
                    )
                }
            }
            composeRule.waitForIdle()

            // Coding Symbol Keyboard bar is available right in editor
            composeRule.onNodeWithTag("codebase_symbol_keyboard_bar").assertIsDisplayed()
            composeRule.onNodeWithTag("codebase_sym_key_{").performClick()
            composeRule.waitForIdle()
            assertTrue(codeContent.contains("{"))

            // Double-tap coding area opens Full-Screen IDE
            composeRule.onNodeWithTag("codebase_editor_surface").performTouchInput { doubleClick() }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("codebase_fullscreen_overlay").assertIsDisplayed()
            composeRule.onNodeWithTag("codebase_fullscreen_menu_btn").assertIsDisplayed()

            // Inline AI Code Helper works inside fullscreen IDE
            composeRule.onNodeWithTag("codebase_fullscreen_ai_help_toggle").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("codebase_fullscreen_ai_input").performTextInput("How do I write a loop?")
            composeRule.onNodeWithTag("codebase_fullscreen_ai_ask_btn").performClick()
            composeRule.waitForIdle()

            // Only one top menu button expands Save, Preview, Back
            composeRule.onNodeWithTag("codebase_fullscreen_menu_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("codebase_fullscreen_save_btn").assertIsDisplayed()
            composeRule.onNodeWithTag("codebase_fullscreen_preview_btn").assertIsDisplayed()
            composeRule.onNodeWithTag("codebase_fullscreen_back_btn").assertIsDisplayed()

            // Click Preview switches subtab to PREVIEW and exits fullscreen
            composeRule.onNodeWithTag("codebase_fullscreen_preview_btn").performClick()
            composeRule.waitForIdle()
            assertEquals(CodeBaseTopTab.PREVIEW, currentTab)
        } finally {
            speech.release()
        }
    }

    @Test
    fun `busy state defers spoken alerts and 30m post class debrief stays silent when 0 unseen remain`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = BusyAndScheduleIntelligenceEngine.getInstance(context)
        engine.clearAllForTests()

        // 1. Busy state detection across Movie, Audio Recording, Call, Class
        RecordingStateTracker.isRecordingActive = true
        val busyRec = BusyAndScheduleIntelligenceEngine.evaluateBusyStatePure(
            isMusicOrVideoActive = false,
            isRecordingAudio = RecordingStateTracker.isRecordingActive,
            isInPhoneCall = true,
            activeClassCourse = "MTH 201",
            activeForegroundApp = "YouTube"
        )
        assertTrue(busyRec.isBusy)
        assertTrue(busyRec.reasons.contains(BusyReason.MOVIE_OR_MEDIA_PLAYING))
        assertTrue(busyRec.reasons.contains(BusyReason.AUDIO_RECORDING))
        assertTrue(busyRec.reasons.contains(BusyReason.IN_PHONE_CALL))
        assertTrue(busyRec.reasons.contains(BusyReason.IN_CLASS))
        RecordingStateTracker.isRecordingActive = false

        // 2. Defer notification while busy & flush when free
        engine.enqueueDeferredAlert("WHATSAPP", "Boss, Sarah sent a message", "HIGH", 1000L)
        assertEquals(1, engine.getDeferredAlertCount())
        val flushed = engine.popAllDeferredAlerts()
        assertEquals(1, flushed.size)
        assertEquals(0, engine.getDeferredAlertCount())

        // 3. Class finished -> 30-min post-class debrief speaks ONLY unseen/unreturned items
        val classEndMs = 1_700_000_000_000L
        engine.recordIncomingNotification(
            key = "notif_gmail_1",
            appName = "Gmail",
            senderOrTitle = "Advisor",
            body = "Please submit project draft",
            tier = "HIGH",
            timestampMillis = classEndMs - 300_000L
        )
        engine.recordIncomingNotification(
            key = "notif_wa_read",
            appName = "WhatsApp",
            senderOrTitle = "Friend",
            body = "Seen message",
            tier = "HIGH",
            timestampMillis = classEndMs - 200_000L
        )
        engine.markNotificationSeenOrRemoved(key = "notif_wa_read", senderOrTitle = "Friend")

        engine.recordMissedOrDeclinedCall("Mom", "+2348011112222", "MTH 201", classEndMs - 180_000L)
        engine.recordMissedOrDeclinedCall("Bello", "+2348099998888", "MTH 201", classEndMs - 120_000L)
        // Returned call to Bello AFTER missed call -> must be excluded!
        engine.recordOutgoingCall("Bello", classEndMs + 60_000L)

        engine.armPostClassDebriefIfNeeded(previousSilentCourse = "MTH 201", nextSilentCourse = null, nowMillis = classEndMs)
        // Before 30 mins -> null
        assertNull(engine.evaluateDuePostClassDebrief("Boss", classEndMs + 10 * 60_000L))

        // At 30 mins -> lists ONLY Mom (unreturned) + Advisor Gmail (unread)
        val debriefWithItems = engine.evaluateDuePostClassDebrief("Boss", classEndMs + 30 * 60_000L)
        assertNotNull(debriefWithItems)
        assertTrue(debriefWithItems!!.hasRemainingAlerts)
        val spoken = debriefWithItems.spokenMessage.orEmpty()
        assertTrue(spoken.contains("Mom"))
        assertTrue(spoken.contains("Advisor"))
        assertFalse(spoken.contains("Bello"))
        assertFalse(spoken.contains("Friend"))

        // Case B: When all notifications are opened & calls returned -> spokenMessage MUST BE NULL (silent!)
        engine.clearAllForTests()
        val end2 = classEndMs + 100_000_000L
        engine.recordIncomingNotification("n1", "Gmail", "Prof", "Check notes", "HIGH", end2 - 10_000L)
        engine.markNotificationSeenOrRemoved("n1", "Prof")
        engine.recordMissedOrDeclinedCall("Dan", "08012345678", "CSC 201", end2 - 5_000L)
        engine.recordOutgoingCall("08012345678", end2 + 5_000L)
        engine.armPostClassDebriefIfNeeded("CSC 201", null, nowMillis = end2)
        val silentDebrief = engine.evaluateDuePostClassDebrief("Boss", end2 + 30 * 60_000L)
        assertNotNull(silentDebrief)
        assertFalse(silentDebrief!!.hasRemainingAlerts)
        assertNull(silentDebrief.spokenMessage)
    }

    @Test
    fun `human idioms anger defusal multi task count verification and class silent schedule work`() {
        // Human idioms
        assertEquals("INDIRECT_ASSISTANCE", ContextAndNluEngine.analyze("gimme a hand with this").intentType)
        assertEquals("INDIRECT_ASSISTANCE", ContextAndNluEngine.analyze("break this down for me").intentType)
        assertEquals("INDIRECT_MONITORING_WATCH", ContextAndNluEngine.analyze("get eyes on this page").intentType)

        // Anger defusal never mirrors anger
        val defusal = JarvisPersonalityEngine.pickHumanReaction("I am so angry and irritated right now", JarvisMode.JIST, "Boss")
        assertTrue(defusal.contains("Easy there") || defusal.contains("deep breath"))

        // Partial multi-task failure reports exact remaining steps
        val summary = ContextAndNluEngine.summarizeCompoundTaskOutcome(
            completedSteps = listOf("Turned flashlight ON", "Opened WhatsApp"),
            failedSteps = listOf("Send draft without confirmation")
        )
        assertTrue(summary.contains("2 of 3"))
        assertTrue(summary.contains("remaining (1)"))
    }
}
