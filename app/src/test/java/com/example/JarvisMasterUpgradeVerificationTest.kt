package com.example

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisAiRepository
import com.example.data.JarvisFirestoreRepository
import com.example.hardware.JarvisAccessibilityService
import com.example.hardware.JarvisNotificationListenerService
import com.example.hardware.JarvisSpeechManager
import com.example.hardware.PhoneControlManager
import com.example.intelligence.AuthorizedLabScope
import com.example.intelligence.CapabilityRegistryEngine
import com.example.intelligence.CentralJarvisBrain
import com.example.intelligence.CodeLanguage
import com.example.intelligence.CybersecurityDashboardCoordinator
import com.example.intelligence.EpistemicClassification
import com.example.intelligence.GlobalHistoryStore
import com.example.intelligence.IntelligenceSurface
import com.example.intelligence.InventoryWorkspaceEngine
import com.example.intelligence.SecurityAgent
import com.example.intelligence.SimulationLabEngine
import com.example.intelligence.SoftwareDevEngine
import com.example.intelligence.SpeechProsodyPlanner
import com.example.intelligence.UniversalVoiceTypingEngine
import com.example.intelligence.VoiceTypingAction
import com.example.intelligence.WhatsAppAndMessagingCoordinator
import com.example.intelligence.inventory.AutonomousSelfDevCoordinator
import com.example.intelligence.inventory.EthicalHackingSuiteEngine
import com.example.intelligence.inventory.LabExperimentTool
import com.example.intelligence.inventory.LabExperimentationToolsEngine
import com.example.intelligence.inventory.SandboxId
import com.example.intelligence.inventory.TestSuiteCategory
import com.example.intelligence.inventory.TestSuiteRunnerEngine
import com.example.model.MemoryCategory
import com.example.viewmodel.JarvisViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisMasterUpgradeVerificationTest {

    @After
    fun tearDown() {
        UniversalVoiceTypingEngine.stopSession()
        JarvisAccessibilityService.activeInstance = null
    }

    @Test
    fun `central jarvis brain unifies memory preferred address and ideas across chat study and background`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val central = CentralJarvisBrain.getInstance(context)

        // 1. Seed a personal memory on CentralBrain & verify Background + Study + Chat see it identically
        central.memoryManager.saveMemory(
            category = MemoryCategory.EDUCATION_LEARNING,
            key = "Target Exam",
            content = "MEE 201 Thermodynamics midterm is next Tuesday"
        )

        val studyCtx = central.prepareUnifiedContext(
            surface = IntelligenceSurface.STUDY_TUTOR,
            rawInput = "Call me Commander and brainstorm study plan for MEE 201 Thermodynamics",
            sessionTurns = emptyList(),
            isOnline = false,
            offlineForced = true
        )
        assertEquals("Commander", studyCtx.preferredAddress)

        // Confirm Background surface picks up same updated preferredAddress & memory
        val bgCtx = central.prepareUnifiedContext(
            surface = IntelligenceSurface.BACKGROUND_VOICE,
            rawInput = "Brainstorm ideas for thermodynamics revision",
            sessionTurns = emptyList(),
            isOnline = false,
            offlineForced = true
        )
        assertEquals("Commander", bgCtx.preferredAddress)
        assertTrue(bgCtx.relevantMemories.any { it.content.contains("Thermodynamics", ignoreCase = true) })

        val reply = central.processLocalUnifiedTurn(
            ctx = bgCtx,
            sessionTurns = emptyList(),
            batteryPercent = 82
        )
        assertTrue(reply.replyText.contains("Candidate Ideas & Hypotheses", ignoreCase = true))
        assertTrue(reply.replyText.contains("Knowledge Gaps", ignoreCase = true))

        // Verify forget memory removes matching entry cleanly across central brain
        val forgetCtx = central.prepareUnifiedContext(
            surface = IntelligenceSurface.MAIN_CHAT,
            rawInput = "forget Target Exam",
            sessionTurns = emptyList(),
            isOnline = false
        )
        val forgetReply = central.processLocalUnifiedTurn(
            ctx = forgetCtx,
            sessionTurns = emptyList(),
            batteryPercent = 82
        )
        assertTrue(forgetReply.replyText.contains("removed", ignoreCase = true))
    }

    @Test
    fun `ideas and knowledge engine distinguishes verified facts from working hypotheses`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val central = CentralJarvisBrain.getInstance(context)

        val verified = central.ideasEngine.recordDiscussionInsight(
            domain = "Fluid Mechanics",
            topic = "Bernoulli Steady Flow",
            insight = "Bernoulli's equation assumes steady, incompressible, inviscid flow along a streamline.",
            citationTitle = "MEE 203 Textbook",
            citationUri = "pdf://mee203"
        )
        assertEquals(EpistemicClassification.FACT, verified.classification)

        val brainstorm = central.ideasEngine.brainstormAndAnalyze("Bernoulli Steady Flow optimization")
        assertTrue(brainstorm.hypotheses.isNotEmpty())
        assertTrue(brainstorm.criticalConsiderations.isNotEmpty())

        val cross = central.ideasEngine.connectCrossDomainConcepts("Thermodynamics", "Software Architecture")
        assertTrue(cross.sharedPrinciples.size >= 2)
        assertTrue(cross.contrasts.isNotEmpty())
    }

    @Test
    fun `speech prosody planner enforces serious urgent mode without wit and clarifies technical acronyms`() {
        val urgentMode = SpeechProsodyPlanner.evaluateDeliveryModeForContext(
            userInput = "Security alert phishing warning detected",
            replyText = "Hahaha well played — warning blocked!",
            isFocusOrQuietActive = false
        )
        assertEquals(SpeechProsodyPlanner.VocalDeliveryMode.SERIOUS_URGENT, urgentMode)

        val focusMode = SpeechProsodyPlanner.evaluateDeliveryModeForContext(
            userInput = "Quick status check",
            replyText = "Well played, battery is full.",
            isFocusOrQuietActive = true
        )
        assertEquals(SpeechProsodyPlanner.VocalDeliveryMode.FOCUSED_BRIEF, focusMode)

        val diction = SpeechProsodyPlanner.applyLabiodentalAndDictionClarity("Check Wi-Fi, HTTPS, GPS and TTS status")
        assertTrue(diction.contains("Wi Fi"))
        assertTrue(diction.contains("H T T P S"))
        assertTrue(diction.contains("G P S"))
        assertTrue(diction.contains("T T S"))
    }

    @Test
    fun `whatsapp coordinator supports reading inline reply matching draft edit and cancel`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val phoneControl = PhoneControlManager(context)
        val coordinator = WhatsAppAndMessagingCoordinator(context)

        val remoteInput = RemoteInput.Builder("key_text_reply").setLabel("Reply").build()
        val pi = PendingIntent.getBroadcast(
            context,
            404,
            Intent("com.example.TEST_WHATSAPP_REPLY"),
            PendingIntent.FLAG_IMMUTABLE
        )

        JarvisNotificationListenerService.recordNotification(
            JarvisNotificationListenerService.CapturedNotification(
                appPackage = "com.whatsapp",
                appName = "WhatsApp",
                senderOrTitle = "Imam",
                body = "Are you coming for the MEE 201 lab?",
                isEmail = false,
                timestampMillis = System.currentTimeMillis(),
                replyActionIntent = pi,
                replyRemoteInputs = listOf(remoteInput),
                replyActionLabel = "Reply"
            )
        )

        val replyable = JarvisNotificationListenerService.findReplyableNotifications("Imam", "whatsapp")
        assertTrue(replyable.isNotEmpty())
        assertTrue(replyable.first().supportsInlineReply)

        val readOut = coordinator.handleConversationalMessagingTurn(
            rawInput = "read whatsapp from Imam",
            preferredAddress = "Boss",
            phoneControlManager = phoneControl
        )
        assertNotNull(readOut)
        assertTrue(readOut!!.contains("Imam"))
        assertTrue(readOut.contains("MEE 201 lab"))

        val draftOut = coordinator.handleConversationalMessagingTurn(
            rawInput = "reply to Imam saying I'll be there in 20 minutes",
            preferredAddress = "Boss",
            phoneControlManager = phoneControl
        )
        assertNotNull(draftOut)
        assertTrue(coordinator.hasActiveDraft())
        assertTrue(draftOut!!.contains("20 minutes"))

        val editedOut = coordinator.handleConversationalMessagingTurn(
            rawInput = "change 20 minutes to 30 minutes",
            preferredAddress = "Boss",
            phoneControlManager = phoneControl
        )
        assertNotNull(editedOut)
        assertTrue(editedOut!!.contains("30 minutes"))
        assertEquals("I'll be there in 30 minutes", coordinator.currentDraft()?.bodyText)

        val cancelledOut = coordinator.handleConversationalMessagingTurn(
            rawInput = "cancel",
            preferredAddress = "Boss",
            phoneControlManager = phoneControl
        )
        assertNotNull(cancelledOut)
        assertFalse(coordinator.hasActiveDraft())
    }

    @Test
    fun `universal voice typing formats punctuation deletes last word or sentence and reports missing accessibility honestly`() {
        val formatted = UniversalVoiceTypingEngine.formatDictatedSegment(
            "hello world comma how are you question mark new paragraph next sentence period"
        )
        assertTrue(formatted.startsWith("Hello world,"))
        assertTrue(formatted.contains("?"))
        assertTrue(formatted.contains("\n\nNext sentence."))

        val afterDictate = UniversalVoiceTypingEngine.applyVoiceTypingOperation(
            existingText = "",
            rawInput = "dictate first sentence period second sentence period"
        )
        assertEquals(VoiceTypingAction.APPEND_DICTATION, afterDictate.action)
        assertEquals("First sentence. Second sentence.", afterDictate.updatedText)

        val afterDeleteSentence = UniversalVoiceTypingEngine.applyVoiceTypingOperation(
            existingText = afterDictate.updatedText,
            rawInput = "delete that sentence"
        )
        assertEquals(VoiceTypingAction.DELETE_LAST_SENTENCE, afterDeleteSentence.action)
        assertEquals("First sentence.", afterDeleteSentence.updatedText)

        val afterReplace = UniversalVoiceTypingEngine.applyVoiceTypingOperation(
            existingText = "Meet at 20 minutes",
            rawInput = "replace 20 minutes with 30 minutes"
        )
        assertEquals(VoiceTypingAction.REPLACE_SEGMENT, afterReplace.action)
        assertEquals("Meet at 30 minutes", afterReplace.updatedText)

        // Honest reporting when Accessibility service is NOT enabled
        JarvisAccessibilityService.activeInstance = null
        val honestResponse = UniversalVoiceTypingEngine.tryHandleAccessibilityVoiceTyping(
            rawInput = "dictate hello there",
            preferredAddress = "Sir"
        )
        assertNotNull(honestResponse)
        assertTrue(honestResponse!!.contains("Accessibility", ignoreCase = true))
    }

    @Test
    fun `lab tools test suites and ethical hacking enforce sandbox isolation and honest scope gates`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val securityAgent = SecurityAgent(context)
        val softwareDev = SoftwareDevEngine(context)
        val simLab = SimulationLabEngine(context, softwareDev)
        val capRegistry = CapabilityRegistryEngine()
        val history = GlobalHistoryStore(context)
        val workspace = InventoryWorkspaceEngine(
            context = context,
            softwareDevEngine = softwareDev,
            simulationLabEngine = simLab,
            agentFactoryEngine = com.example.intelligence.AgentFactoryEngine(context),
            securityAgent = securityAgent,
            historyStore = history
        )
        val labTools = LabExperimentationToolsEngine(
            context = context,
            sandboxProtection = workspace.sandboxProtection,
            simulationLabEngine = simLab,
            securityAgent = securityAgent
        )
        val testRunner = TestSuiteRunnerEngine(workspace.sandboxProtection, simLab, securityAgent)
        val cyber = CybersecurityDashboardCoordinator(context, history)
        val ethicalSuite = EthicalHackingSuiteEngine(context, workspace.sandboxProtection, cyber, securityAgent)
        val selfDev = AutonomousSelfDevCoordinator(context, softwareDev, capRegistry, workspace.sandboxProtection, testRunner)

        // Sandbox path traversal out into Protected Zone / project files is blocked
        val traversalBlocked = workspace.sandboxProtection.writeSandboxFile(
            SandboxId.LAB_SANDBOX,
            "../AndroidManifest.xml",
            "attempt"
        )
        assertFalse(traversalBlocked.first)

        val hashRes = labTools.runTool(LabExperimentTool.HASH_GENERATOR, "jarvis")
        assertEquals("PASS", hashRes.status)
        assertTrue(hashRes.output.contains("SHA-256"))

        val unitRes = testRunner.runSuite(
            category = TestSuiteCategory.UNIT,
            fileName = "Sample.kt",
            language = CodeLanguage.KOTLIN,
            code = "fun greet(): String = \"Hello Jarvis\""
        )
        assertEquals("PASS", unitRes.overallStatus)

        val blockedScope = ethicalSuite.runCategoryAWebSecurity(
            scope = AuthorizedLabScope(targetUrlOrHost = "", authorizationRef = "", scopeConfirmed = false),
            workspaceCodeSample = ""
        )
        assertEquals("BLOCKED", blockedScope.first().status)

        val map = selfDev.refreshLiveProjectMap(workspace)
        assertTrue(map.isNotEmpty())
    }

    @Test
    fun `viewmodel shares unified central brain and whatsapp coordinator cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val speech = JarvisSpeechManager(context)
        val vm = JarvisViewModel(
            repository = JarvisFirestoreRepository(db = null),
            aiRepository = JarvisAiRepository(),
            phoneControlManager = PhoneControlManager(context),
            speechManager = speech,
            currentUserId = "master_upgrade_test",
            userDisplayName = "Commander",
            appContext = context,
            isFirebaseOfflineMode = true
        )
        try {
            assertTrue(vm.centralBrain === vm.learnCoordinator.centralBrain)
            assertFalse(vm.whatsappCoordinator.hasActiveDraft())
        } finally {
            speech.release()
        }
    }
}
