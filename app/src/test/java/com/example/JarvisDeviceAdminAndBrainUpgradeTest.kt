package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisAiRepository
import com.example.data.JarvisFirestoreRepository
import com.example.data.JarvisMemoryManager
import com.example.data.JarvisVaultRepository
import com.example.data.LearnV2Repository
import com.example.data.StudyBrainProvider
import com.example.hardware.JarvisDeviceAdminController
import com.example.hardware.JarvisDeviceAdminReceiver
import com.example.hardware.JarvisPermissionManager
import com.example.hardware.JarvisSpeechManager
import com.example.hardware.PhoneControlManager
import com.example.intelligence.CentralJarvisBrain
import com.example.intelligence.IntelligenceSurface
import com.example.intelligence.JarvisAutonomousActionRouter
import com.example.intelligence.JarvisProactiveResourceAdvisor
import com.example.intelligence.NotificationPriorityEngine
import com.example.intelligence.NotificationPriorityTier
import com.example.intelligence.ResourceSnapshot
import com.example.intelligence.SpeechProsodyPlanner
import com.example.intelligence.TemporalSurfaceMemoryStore
import com.example.model.JarvisMode
import com.example.model.JarvisSettingsState
import com.example.model.PdfVaultItem
import com.example.model.SupabaseConfig
import com.example.model.VoiceGender
import com.example.model.VoicePersona
import com.example.ui.CommandCentreUiState
import com.example.ui.SettingsFullScreen
import com.example.ui.theme.JarvisTheme
import com.example.viewmodel.JarvisPersonalityEngine
import com.example.viewmodel.JarvisViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisDeviceAdminAndBrainUpgradeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `device admin receiver is registered and controller guards privileges safely`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val controller = JarvisDeviceAdminController(context)
        val receiverInfo = context.packageManager.getReceiverInfo(controller.adminComponent, 0)
        assertEquals(JarvisDeviceAdminReceiver::class.java.name, receiverInfo.name)

        // Safe guard when Device Admin is not active yet in Robolectric
        assertFalse(controller.isDeviceAdminActive())
        assertFalse(controller.lockScreenViaAdmin())
        val (camOk, camMsg) = controller.setCameraDisabled(true, "Commander")
        assertFalse(camOk)
        assertTrue(camMsg.contains("Device Admin", ignoreCase = true))

        // Verify failed password tracking and reset via receiver lifecycle
        val receiver = JarvisDeviceAdminReceiver()
        receiver.onPasswordFailed(context, Intent())
        receiver.onPasswordFailed(context, Intent())
        assertEquals(2, controller.getFailedUnlockCount())
        receiver.onPasswordSucceeded(context, Intent())
        assertEquals(0, controller.getFailedUnlockCount())

        val summary = controller.getSecurityPolicySummary("Commander")
        assertTrue(summary.contains("Device Administration", ignoreCase = true))
        assertTrue(summary.contains("INACTIVE", ignoreCase = true))
    }

    @Test
    fun `notification engine varies announcements naturally and filters noise`() {
        NotificationPriorityEngine.clearDedupHistoryForTests()
        val settings = JarvisSettingsState(preferredAddress = "Commander")

        val msg1 = NotificationPriorityEngine.formatNaturalAnnouncement(
            appName = "WhatsApp",
            sender = "Michael",
            body = "Are we still studying tonight?",
            preferredAddress = "Commander",
            variantIndex = 0
        )
        val msg2 = NotificationPriorityEngine.formatNaturalAnnouncement(
            appName = "WhatsApp",
            sender = "Michael",
            body = "Are we still studying tonight?",
            preferredAddress = "Commander",
            variantIndex = 1
        )
        val msg3 = NotificationPriorityEngine.formatNaturalAnnouncement(
            appName = "WhatsApp",
            sender = "Michael",
            body = "Are we still studying tonight?",
            preferredAddress = "Commander",
            variantIndex = 2
        )
        assertNotEquals(msg1, msg2)
        assertNotEquals(msg2, msg3)

        // Incoming call = CRITICAL & spoken aloud
        val callEval = NotificationPriorityEngine.classifyAndEvaluate(
            packageName = "com.android.dialer",
            appName = "Phone",
            title = "Mom",
            body = "Incoming call",
            category = android.app.Notification.CATEGORY_CALL,
            isOngoing = true,
            isCall = true,
            isMissedCall = false,
            isEmail = false,
            isUrgentWatcher = false,
            isScam = false,
            settings = settings
        )
        assertEquals(NotificationPriorityTier.CRITICAL, callEval.tier)
        assertTrue(callEval.shouldSpeakAloud)

        // Promo chatter = LOW & not spoken aloud
        val promoEval = NotificationPriorityEngine.classifyAndEvaluate(
            packageName = "com.shop.promo",
            appName = "ShopDeal",
            title = "Flash Sale 50% OFF",
            body = "Unsubscribe from newsletter anytime",
            category = android.app.Notification.CATEGORY_PROMO,
            isOngoing = false,
            isCall = false,
            isMissedCall = false,
            isEmail = false,
            isUrgentWatcher = false,
            isScam = false,
            settings = settings
        )
        assertEquals(NotificationPriorityTier.LOW, promoEval.tier)
        assertFalse(promoEval.shouldSpeakAloud)
    }

    @Test
    fun `cross surface temporal memory recalls study media and personal memories with date and time`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val central = CentralJarvisBrain.getInstance(context)
        val store = TemporalSurfaceMemoryStore.getInstance(context)
        store.clearForTests()

        central.recordTurnOutcome(
            queryOrPrompt = "Explain Gauss Divergence Theorem in Vector Calculus",
            replyText = "The surface integral of flux equals the triple volume integral of divergence.",
            surface = IntelligenceSurface.STUDY_TUTOR,
            mediaLabel = "PDF: MTH302 Notes"
        )
        central.recordTurnOutcome(
            queryOrPrompt = "Solve this circuit diagram image",
            replyText = "Using Kirchhoff's voltage law, the loop current is 2.4 Amps.",
            surface = IntelligenceSurface.MAIN_CHAT,
            mediaLabel = "Circuit Photo"
        )

        val studyRecall = store.buildCrossSurfaceRecallReply("What did we discuss in Study about Divergence Theorem?", "Commander")
        assertNotNull(studyRecall)
        assertTrue(studyRecall!!.contains("Study with J", ignoreCase = true))
        assertTrue(studyRecall.contains("MTH302 Notes"))

        val photoRecall = store.buildCrossSurfaceRecallReply("What picture did I send earlier?", "Commander")
        assertNotNull(photoRecall)
        assertTrue(photoRecall!!.contains("Circuit Photo"))

        // Personal profile extraction for best friend & phone number
        val memoryManager = JarvisMemoryManager.getInstance(context)
        memoryManager.extractAndSaveMemories("My best friend is Daniel and my birthday is May 12", "Saved!")
        assertTrue(
            memoryManager.memories.value.any {
                it.content.contains("Daniel", ignoreCase = true) ||
                    it.key.contains("Friend", ignoreCase = true) ||
                    it.key.contains("Birthday", ignoreCase = true)
            }
        )
    }

    @Test
    fun `permission first worker sub ai proposal asks approval before creation and creates on confirmation`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val central = CentralJarvisBrain.getInstance(context)
        central.clearPendingProposal()
        val beforeCount = central.agentFactoryEngine.agents.value.size

        val proposal = central.handleSelfArchitectureOrWorkerProposal(
            "Create a worker sub AI to organize my exam notes and flashcards",
            "Commander"
        )
        assertNotNull(proposal)
        assertTrue(proposal!!.contains("Yes, create it", ignoreCase = true))
        assertEquals(beforeCount, central.agentFactoryEngine.agents.value.size)

        val confirmed = central.tryResolvePendingProposal("Yes, create it", "Commander")
        assertNotNull(confirmed)
        assertTrue(confirmed!!.contains("ready", ignoreCase = true) || confirmed.contains("Active", ignoreCase = true))
        assertTrue(central.agentFactoryEngine.agents.value.size > beforeCount)
    }

    @Test
    fun `autonomous action router executes voice change sandbox website and silent pdf workflow`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vault = JarvisVaultRepository.getInstance(context)
        val central = CentralJarvisBrain.getInstance(context)
        val phoneControl = PhoneControlManager(context)
        central.clearPendingProposal()

        // 1. Voice persona self-modification
        val voiceOut = JarvisAutonomousActionRouter.tryExecute(
            context = context,
            rawInput = "Jarvis change your voice to female",
            preferredAddress = "Commander",
            centralBrain = central,
            phoneControlManager = phoneControl,
            vaultRepository = vault
        )
        assertTrue(voiceOut.handled)
        assertEquals(VoiceGender.FEMALE, voiceOut.voiceGenderChangedTo)
        assertEquals(VoicePersona.WARM_FEMALE, vault.settings.value.voicePersona)

        // 2. Sandbox coding in background
        val codeOut = JarvisAutonomousActionRouter.tryExecute(
            context = context,
            rawInput = "Create a responsive portfolio website in HTML for me in the background",
            preferredAddress = "Commander",
            centralBrain = central,
            phoneControlManager = phoneControl,
            vaultRepository = vault
        )
        assertTrue(codeOut.handled)
        assertTrue(codeOut.replyText.contains("portfolio", ignoreCase = true) || codeOut.replyText.contains("jarvis_sandbox", ignoreCase = true))
        assertNotNull(codeOut.postNotificationTitle)

        // 3. Background PDF find/summarize -> silent Study upload
        vault.upsertPdf(
            PdfVaultItem(
                id = "test_bio_pdf",
                title = "Cell Biology Lecture 1",
                subject = "Biology",
                extractedContent = "Mitochondria generate ATP through oxidative phosphorylation and chemiosmosis.",
                pageCount = 12
            )
        )
        val pdfOut = JarvisAutonomousActionRouter.tryExecute(
            context = context,
            rawInput = "Find my Biology PDF, summarize it and upload it to Study with J in the background",
            preferredAddress = "Commander",
            centralBrain = central,
            phoneControlManager = phoneControl,
            vaultRepository = vault
        )
        assertTrue(pdfOut.handled)
        assertTrue(pdfOut.replyText.contains("Study with J", ignoreCase = true))
        val studyMsgs = LearnV2Repository(context).studySessions.value.flatMap { it.messages }
        assertTrue(studyMsgs.any { it.text.contains("Cell Biology Lecture 1") })

        // 4. Screen translation disclosure when Accessibility isn't bound in Robolectric
        val translateOut = JarvisAutonomousActionRouter.tryExecute(
            context = context,
            rawInput = "Translate what is on my screen to French",
            preferredAddress = "Commander",
            centralBrain = central,
            phoneControlManager = phoneControl,
            vaultRepository = vault
        )
        assertTrue(translateOut.handled)
        assertTrue(translateOut.replyText.contains("Accessibility", ignoreCase = true) || translateOut.replyText.contains("French", ignoreCase = true))
    }

    @Test
    fun `proactive resource advisor personality teasing jokes and speech prosody expressions work properly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = JarvisSettingsState(preferredAddress = "Commander")

        val lowBatAdvice = JarvisProactiveResourceAdvisor.evaluateProactiveAdvice(
            context = context,
            snapshot = ResourceSnapshot(
                usedRamMb = 1200L,
                totalRamMb = 4096L,
                freeStorageMb = 4096L,
                totalStorageMb = 64000L,
                batteryPercent = 12,
                isCharging = false,
                networkRxKb = 100L,
                networkTxKb = 50L,
                isOnline = true,
                totalAiCalls = 1,
                estimatedTokensTotal = 200L,
                estimatedCostUsd = 0.0,
                recommendedTier = "BALANCED",
                recommendationReason = "Normal"
            ),
            settings = settings,
            nowMillis = System.currentTimeMillis(),
            respectCooldown = false
        )
        assertNotNull(lowBatAdvice)
        assertTrue(lowBatAdvice!!.contains("12%"))

        val lateCal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 45) }
        val sleepAdvice = JarvisProactiveResourceAdvisor.evaluateProactiveAdvice(
            context = context,
            snapshot = ResourceSnapshot(
                usedRamMb = 1200L,
                totalRamMb = 4096L,
                freeStorageMb = 4096L,
                totalStorageMb = 64000L,
                batteryPercent = 70,
                isCharging = false,
                networkRxKb = 100L,
                networkTxKb = 50L,
                isOnline = true,
                totalAiCalls = 1,
                estimatedTokensTotal = 200L,
                estimatedCostUsd = 0.0,
                recommendedTier = "BALANCED",
                recommendationReason = "Normal"
            ),
            settings = settings,
            nowMillis = lateCal.timeInMillis,
            respectCooldown = false
        )
        assertNotNull(sleepAdvice)
        assertTrue(sleepAdvice!!.contains("rest", ignoreCase = true))

        val jokeReply = JarvisPersonalityEngine.handleProvocation("Don't tell me this thing fails again haha", "Commander")
        assertNotNull(jokeReply)
        assertTrue(jokeReply!!.contains("Nooo", ignoreCase = true) || jokeReply.contains("circuits", ignoreCase = true))

        val prosodySegments = SpeechProsodyPlanner.planSegments(
            "Hmmmm! Bravoooo Commander, you crushed it!",
            SpeechProsodyPlanner.VocalDeliveryMode.PLAYFUL_WIT
        )
        assertTrue(prosodySegments.isNotEmpty())
        assertTrue(prosodySegments.any { it.contourLabel == "EMPHATIC_EXCLAMATION" && it.pauseAfterMs > 250L })

        val spokenMissing = JarvisPermissionManager(context).buildSpokenMissingPermissionGuidance("Commander")
        assertTrue(spokenMissing == null || spokenMissing.isNotBlank())
    }

    @Test
    fun `settings screen restores diagnosis box and device admin card directly on basic view`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val speech = JarvisSpeechManager(context)
        val vm = JarvisViewModel(
            repository = JarvisFirestoreRepository(db = null),
            aiRepository = JarvisAiRepository(),
            phoneControlManager = PhoneControlManager(context),
            speechManager = speech,
            currentUserId = "test_diag_settings",
            userDisplayName = "Commander",
            appContext = context,
            isFirebaseOfflineMode = true
        )

        try {
            composeRule.setContent {
                JarvisTheme {
                    SettingsFullScreen(
                        viewModel = vm,
                        settings = JarvisSettingsState(
                            autopilotEnabled = true,
                            alwaysListeningEnabled = true,
                            handsFreeModeEnabled = true
                        ),
                        voiceGender = VoiceGender.MALE,
                        isMuted = false,
                        activeMode = JarvisMode.NORMAL,
                        loggedInEmail = "test@example.com",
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

            // Verify Diagnosis Box AND Device Admin card appear directly on opening Settings (BASIC tab)
            composeRule.onNodeWithTag("settings_fullscreen").assertIsDisplayed()
            composeRule.onNodeWithTag("diag_notifier_bar").assertIsDisplayed()
            composeRule.onNodeWithTag("settings_device_admin_card").assertIsDisplayed()
            composeRule.onNodeWithTag("settings_device_admin_btn").assertIsDisplayed()
        } finally {
            speech.release()
        }
    }
}
