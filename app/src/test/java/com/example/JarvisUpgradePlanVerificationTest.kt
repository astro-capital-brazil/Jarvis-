package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.DEFAULT_SUPABASE_STORAGE_BUCKET
import com.example.data.JarvisAiRepository
import com.example.data.JarvisFirestoreRepository
import com.example.data.JarvisMemoryManager
import com.example.data.JarvisPdfManager
import com.example.data.LearnV2Repository
import com.example.data.SupabaseRepository
import com.example.hardware.JarvisSpeechManager
import com.example.hardware.PhoneControlManager
import com.example.intelligence.AutonomousExecutionStage
import com.example.intelligence.AutonomousOutcomeStatus
import com.example.intelligence.CodeLanguage
import com.example.intelligence.ExecutionOperatingMode
import com.example.intelligence.JarvisInternalBrainManager
import com.example.intelligence.ManagementScreenIntelligenceEngine
import com.example.intelligence.inventory.LabChatCommandResult
import com.example.model.JarvisMemoryItem
import com.example.model.JarvisMode
import com.example.model.MemoryCategory
import com.example.model.MessageSender
import com.example.model.StudyMessage
import com.example.model.StudyPersona
import com.example.model.StudySession
import com.example.ui.DocumentPreviewDialog
import com.example.ui.JarvisFormattedContent
import com.example.ui.JarvisScreen
import com.example.ui.LearnStudyScreen
import com.example.ui.ZoomableImageViewerDialog
import com.example.ui.inventory.CodeBaseTopTab
import com.example.ui.inventory.CodeBaseWorkspacePane
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.JarvisTheme
import com.example.viewmodel.JarvisViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h840dp-xhdpi")
class JarvisUpgradePlanVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createOfflineViewModel(context: Context): Pair<JarvisViewModel, JarvisSpeechManager> {
        val speech = JarvisSpeechManager(context)
        val vm = JarvisViewModel(
            repository = JarvisFirestoreRepository(db = null),
            aiRepository = JarvisAiRepository(),
            phoneControlManager = PhoneControlManager(context),
            speechManager = speech,
            currentUserId = "upgrade_verify_user",
            userDisplayName = "Boss",
            appContext = context,
            isFirebaseOfflineMode = true
        )
        return vm to speech
    }

    @Test
    fun `internal brain manager toggles autonomous mode naturally and tracks pipeline outcomes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val brain = JarvisInternalBrainManager.getInstance(context)

        brain.setAutonomousMode(false, "Test reset")
        brain.syncRuntimeSnapshot(
            activeTasks = listOf("Finish MEE 201 assignment"),
            memoryCount = 12,
            connectedAiProviders = listOf("Gemini", "Supabase Edge")
        )

        val enableRes = brain.tryHandleBrainCommand("Hey Jarvis, activate autonomous mode")
        assertTrue(enableRes.handled)
        assertTrue(enableRes.stateChanged)
        assertTrue(brain.state.value.autonomousModeEnabled)
        assertEquals(ExecutionOperatingMode.AUTHORIZED_AUTONOMOUS, brain.state.value.operatingMode)
        assertEquals(listOf("Finish MEE 201 assignment"), brain.state.value.activeTasks)

        brain.recordPipelineOutcome(
            command = "Open secure camera",
            stage = AutonomousExecutionStage.AUTHORISE,
            status = AutonomousOutcomeStatus.BLOCKED_MISSING_PERMISSION,
            summary = "Camera permission not granted yet"
        )
        assertEquals(
            AutonomousOutcomeStatus.BLOCKED_MISSING_PERMISSION,
            brain.state.value.recentPipelineRecords.first().status
        )
        assertTrue(brain.state.value.blockedOperations.any { it.contains("Camera permission") })

        val blockedReport = brain.state.value.formatHumanReport("Boss")
        assertTrue(blockedReport.contains("Internal Brain Status, Boss"))
        assertTrue(blockedReport.contains("Blocked (Missing Permission)"))

        val disableRes = brain.tryHandleBrainCommand("Jarvis, turn off autonomous mode")
        assertTrue(disableRes.handled)
        assertTrue(disableRes.stateChanged)
        assertFalse(brain.state.value.autonomousModeEnabled)
        assertEquals(ExecutionOperatingMode.ACTIVE_FOREGROUND, brain.state.value.operatingMode)
    }

    @Test
    fun `memory manager merges remote memories safely and forgets requested items`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val memMgr = JarvisMemoryManager.getInstance(context)
        val supabaseRepo = SupabaseRepository(context)
        assertEquals("jarvis-vault", DEFAULT_SUPABASE_STORAGE_BUCKET)
        assertTrue(supabaseRepo.configState.value.isConnected)

        val remote = listOf(
            JarvisMemoryItem(
                id = "rem_study_pref",
                categoryId = MemoryCategory.USER_PREFERENCES.id,
                key = "preferred_note_style",
                content = "Prefers bulleted Thermodynamics summaries with SI units",
                source = "supabase_sync",
                updatedAtMillis = System.currentTimeMillis()
            ),
            JarvisMemoryItem(
                id = "rem_secret_blocked",
                categoryId = MemoryCategory.USER_PREFERENCES.id,
                key = "api_secret_token",
                content = "sk-should-never-be-saved-token",
                source = "supabase_sync",
                updatedAtMillis = System.currentTimeMillis()
            )
        )

        val merged = memMgr.mergeRemoteMemories(remote)
        assertTrue(merged >= 1)
        assertTrue(memMgr.memories.value.any { it.key == "preferred_note_style" })
        assertFalse(memMgr.memories.value.any { it.content.contains("sk-should-never-be-saved") })

        val forgotten = memMgr.forgetMatchingMemories("Thermodynamics")
        assertTrue(forgotten.any { it.key == "preferred_note_style" })
        assertFalse(memMgr.memories.value.any { it.key == "preferred_note_style" })
    }

    @Test
    fun `lab intelligence handles verification suite and uuid commands via conversation`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (vm, speech) = createOfflineViewModel(context)
        try {
            val uuidRes = vm.labIntelligenceEngine.tryHandleConversationalCommand("generate uuid")
            assertTrue(uuidRes is LabChatCommandResult.HandledReply)
            assertTrue((uuidRes as LabChatCommandResult.HandledReply).replyText.contains("LAB SANDBOX"))

            val selfDevRes = vm.labIntelligenceEngine.tryHandleConversationalCommand("run verification suite")
            assertTrue(selfDevRes is LabChatCommandResult.HandledReply)
            val reply = (selfDevRes as LabChatCommandResult.HandledReply).replyText
            assertTrue(reply.contains("Self-Development & Verification Report"))
            assertTrue(reply.contains("Verification Suite"))
        } finally {
            speech.release()
        }
    }

    @Test
    fun `management screen intelligence filters noise deduplicates and exports separated txt and pdf`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (vm, speech) = createOfflineViewModel(context)
        try {
            val mgmt = ManagementScreenIntelligenceEngine(context)
            assertFalse(mgmt.isMeaningfulCapture("Ok", "Some App"))
            assertFalse(mgmt.isMeaningfulCapture("Share my screen", "Jarvis HUD"))

            val prompt = "MEE 201 Assignment Question 1: Calculate the work done in an isothermal expansion at 300K. Deadline: Friday 5pm."
            assertTrue(mgmt.isMeaningfulCapture(prompt, "Chrome"))

            val created = vm.processAutomaticScreenCapture(
                visibleText = prompt,
                screenBitmap = null,
                sourceLabel = "Chrome"
            )
            assertNotNull(created)
            assertTrue(File(created!!.exportedTxtPath).exists())
            assertTrue(File(created.exportedPdfPath).exists())
            val txtContent = File(created.exportedTxtPath).readText()
            assertTrue(txtContent.contains("[SECTION 1: EXTRACTED QUESTIONS / ASSIGNMENT PROMPT]"))
            assertTrue(txtContent.contains("[SECTION 2: GENERATED ANSWER DRAFT"))

            val duplicate = vm.processAutomaticScreenCapture(
                visibleText = prompt,
                screenBitmap = null,
                sourceLabel = "Chrome"
            )
            assertEquals(null, duplicate)
        } finally {
            speech.release()
        }
    }

    @Test
    fun `persistent attachments drafts and edit-and-truncate work in both main chat and study repositories`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pdfMgr = JarvisPdfManager(context)
        val bmp = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        val savedImg = pdfMgr.saveAttachmentBitmap(bmp, "verify_att")
        assertTrue(savedImg.exists())
        assertTrue(savedImg.length() > 0L)

        // Main Chat Firestore offline edit + truncate
        val repo = JarvisFirestoreRepository(db = null)
        repo.addMessage(
            sender = MessageSender.USER,
            text = "Original question?",
            mode = JarvisMode.NORMAL,
            attachmentPath = savedImg.absolutePath,
            attachmentMimeType = "image/png",
            attachmentLabel = "Diagram"
        )
        repo.addMessage(MessageSender.JARVIS, "Old answer", JarvisMode.NORMAL)
        val initialMsgs = repo.observeMessages("upgrade_verify_user").first()
        val firstUserMsg = initialMsgs.first { it.sender == MessageSender.USER.name }
        assertEquals(savedImg.absolutePath, firstUserMsg.attachmentPath)

        val editResult = repo.updateAndTruncateAfterMessage(firstUserMsg.id, "Updated question line 1\nLine 2", JarvisMode.NORMAL)
        assertTrue(editResult.isSuccess)
        val afterMainMsgs = repo.observeMessages("upgrade_verify_user").first()
        assertEquals(1, afterMainMsgs.size)
        assertTrue(afterMainMsgs.first().isEdited)
        assertEquals("Updated question line 1\nLine 2", afterMainMsgs.first().text)

        // Study V2 repository edit + truncate + coordinator draft persistence
        val learnRepo = LearnV2Repository(context)
        val session = learnRepo.createNewStudySession(title = "Edit Test Session", persona = StudyPersona.JARVIS_2_1)
        val sMsgUser = StudyMessage(
            id = "u1",
            isFromUser = true,
            text = "Initial study query",
            attachmentPath = savedImg.absolutePath,
            attachmentMimeType = "image/png"
        )
        val sMsgBot = StudyMessage(id = "j1", isFromUser = false, text = "Stale study answer")
        learnRepo.upsertStudySession(session.copy(messages = listOf(sMsgUser, sMsgBot), awaitingUnderstandConfirm = true))

        val truncatedSession = learnRepo.editAndTruncateStudyMessage(session.id, "u1", "Refined multi-line\nstudy prompt")
        assertNotNull(truncatedSession)
        assertEquals(1, truncatedSession!!.messages.size)
        assertTrue(truncatedSession.messages.first().isEdited)
        assertEquals("Refined multi-line\nstudy prompt", truncatedSession.messages.first().text)
        assertFalse(truncatedSession.awaitingUnderstandConfirm)

        val (vm, speech) = createOfflineViewModel(context)
        try {
            vm.updateChatDraft("Line A\nLine B")
            assertEquals("Line A\nLine B", vm.chatDraftText.value)
            vm.learnCoordinator.updateStudyDraft("Study Paragraph 1\n\nStudy Paragraph 2")
            assertEquals("Study Paragraph 1\n\nStudy Paragraph 2", vm.studyDraftTextState.value)
        } finally {
            speech.release()
            savedImg.delete()
        }
    }

    @Test
    fun `ui supports multi-paragraph newline chat input and edit dialog`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (vm, speech) = createOfflineViewModel(context)
        try {
            composeRule.setContent {
                JarvisTheme {
                    JarvisScreen(viewModel = vm, onSignOut = {})
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("chat_text_input").performTextInput("First line\nSecond line")
            composeRule.waitForIdle()
            assertTrue(vm.chatDraftText.value.contains("\n"))

            composeRule.onNodeWithTag("send_message_button").performClick()
            composeRule.waitForIdle()
            composeRule.onAllNodesWithText("Edit").onFirst().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("chat_edit_message_input").assertIsDisplayed()
            composeRule.onNodeWithTag("chat_edit_resend_btn").assertIsDisplayed()
        } finally {
            speech.release()
        }
    }

    @Test
    fun `study screen supports multi-line draft and strictly 3 upload actions in plus popup`() {
        val demoSession = StudySession(
            id = "ui_test_study",
            title = "Physics Study",
            messages = listOf(
                StudyMessage(id = "u_study_1", isFromUser = true, text = "Explain Carnot cycle"),
                StudyMessage(id = "j_study_1", isFromUser = false, text = "**Carnot Efficiency**: eta = 1 - Tc/Th")
            )
        )
        composeRule.setContent {
            JarvisTheme {
                LearnStudyScreen(
                    session = demoSession,
                    allSessions = listOf(demoSession),
                    isThinking = false,
                    streamingReply = null,
                    draftText = "Paragraph 1\nParagraph 2",
                    onBack = {},
                    onNewChat = {},
                    onSelectSession = {},
                    onSwitchPersona = {},
                    onSendMessage = {},
                    onUploadPdf = {},
                    onUploadImage = {},
                    onSearchPdfHint = {},
                    onVoiceMicClick = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("learn_study_input_field").assertIsDisplayed()
        composeRule.onNodeWithTag("tiny_jarvis_orb_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("learn_study_attach_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("learn_study_upload_pdf_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("learn_study_upload_picture_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("learn_study_upload_files_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("learn_study_generate_image_btn").assertDoesNotExist()
    }

    @Test
    fun `selectable formatted content, zoomable media dialogs, and codebase editor render cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempTxt = File(context.cacheDir, "sample_note2.txt").apply {
            writeText("# Thermodynamics Note\nFirst law: **dU = dQ - dW**.")
        }
        val tempBmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val (vm, speech) = createOfflineViewModel(context)
        try {
            composeRule.setContent {
                JarvisTheme {
                    JarvisFormattedContent(
                        text = "Selectable **markdown** answer",
                        textColor = Color.White,
                        linkColor = ArcCyan
                    )
                    ZoomableImageViewerDialog(
                        imagePath = null,
                        bitmapOrNull = tempBmp,
                        caption = "Cycle Diagram",
                        onDismiss = {}
                    )
                    DocumentPreviewDialog(
                        filePath = tempTxt.absolutePath,
                        title = "sample_note2.txt",
                        onDismiss = {}
                    )
                    CodeBaseWorkspacePane(
                        viewModel = vm,
                        activeSubTab = CodeBaseTopTab.CODE_EDITOR,
                        onSelectSubTab = {},
                        selectedLang = CodeLanguage.PYTHON,
                        onSelectLang = {},
                        fileNameInput = "main.py",
                        onUpdateFileName = {},
                        codeEditorContent = "def hello():\n    print('Jarvis')\n",
                        onUpdateCodeContent = {},
                        codeExecutionResult = null,
                        onSentToLab = {},
                        onSentToTest = {}
                    )
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("zoomable_image_viewer_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("document_preview_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("codebase_editor_input").assertIsDisplayed()
        } finally {
            speech.release()
            tempTxt.delete()
        }
    }
}
