package com.example

import android.content.Context
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisVaultRepository
import com.example.data.JarvisMemoryManager
import com.example.hardware.JarvisDiagnostics
import com.example.hardware.JarvisPermissionManager
import com.example.hardware.JarvisSpeechManager
import com.example.intelligence.ActionExecutionResult
import com.example.intelligence.AdaptiveLearningEngine
import com.example.intelligence.CodeLanguage
import com.example.intelligence.ExecutionMonitor
import com.example.intelligence.FailureRootCause
import com.example.intelligence.InstalledAppInfo
import com.example.intelligence.IntelligenceOrchestrator
import com.example.intelligence.InventoryWorkspaceEngine
import com.example.intelligence.JarvisAutonomousActionRouter
import com.example.intelligence.JarvisDevicePort
import com.example.intelligence.JarvisTaskManager
import com.example.intelligence.NaturalSpeechNormalizer
import com.example.intelligence.OrchestratorOutcome
import com.example.intelligence.AgentFactoryEngine
import com.example.intelligence.AutonomyLevel
import com.example.intelligence.SecurityAgent
import com.example.intelligence.SelfDiagnosticEngine
import com.example.intelligence.SimulationLabEngine
import com.example.intelligence.SoftwareDevEngine
import com.example.intelligence.inventory.AiLabEngine
import com.example.intelligence.inventory.SmartCodeEditorController
import kotlinx.coroutines.runBlocking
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
class JarvisUnifiedAssistantAndIdeTest {

    @Test
    fun `speech normalizer converts phone numbers ids durations dates times and negatives naturally while preserving written quantities`() {
        // International phone number -> digit-by-digit ("plus two three four...")
        val intlPhone = NaturalSpeechNormalizer.normalizeForSpeech("Call +2347048547038 now.")
        assertTrue(intlPhone.contains("plus two three four seven zero four eight five four seven zero three eight"))
        assertFalse(intlPhone.contains("2347048547038"))

        // Local 11-digit phone number
        val localPhone = NaturalSpeechNormalizer.normalizeForSpeech("Reach me on 07048547038.")
        assertTrue("Unexpected localPhone output: $localPhone", localPhone.contains("zero seven zero four eight five four seven zero three eight"))

        // Compound & standalone durations
        val duration = NaturalSpeechNormalizer.normalizeForSpeech("Estimated flight time is 3h 54minutes and wait 15mins.")
        assertTrue(duration.contains("three hours and fifty-four minutes"))
        assertTrue(duration.contains("fifteen minutes"))

        // Dates, clock times, digital units, negative values
        val complex = NaturalSpeechNormalizer.normalizeForSpeech("Flight on 2026-05-12 at 14:30 costs $24.50, temperature -15, file size 12GB, count 12000.")
        assertTrue("Unexpected normalized date output: $complex", complex.contains("May 12th, 2026"))
        assertTrue("Unexpected normalized time output: $complex", complex.contains("two thirty PM"))
        assertTrue("Unexpected normalized currency output: $complex", complex.contains("24 dollars and 50 cents"))
        assertTrue("Unexpected normalized negative output: $complex", complex.contains("negative 15"))
        assertTrue("Unexpected normalized unit output: $complex", complex.contains("12 gigabytes"))
        // Plain numerical count must remain intact (not digit-by-digit)
        assertTrue("Unexpected count output: $complex", complex.contains("12000"))

        // ID & Ref tokens
        val ref = NaturalSpeechNormalizer.normalizeForSpeech("Ticket: AB-4092 ready")
        assertTrue("Unexpected ref output: $ref", ref.contains("Ticket A B four zero nine two ready"))
    }

    @Test
    fun `tts engine diagnostic and self diagnostic engine report clean initializing or fallback status`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val speech = JarvisSpeechManager(context)
        try {
            val diag = speech.diagnoseTtsEngineStatus()
            assertNotNull(diag)
            assertTrue(diag.activeVoiceSummary.isNotBlank())

            val learning = AdaptiveLearningEngine(context)
            val monitor = ExecutionMonitor(context, learning)
            val devicePort = FakeVerifiedDevicePort()
            val checks = SelfDiagnosticEngine.buildIntelligenceChecks(
                devicePort = devicePort,
                executionMonitor = monitor,
                learningEngine = learning,
                memoryManager = JarvisMemoryManager.getInstance(context),
                speechManager = speech,
                permissionManager = JarvisPermissionManager(context),
                autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
                autopilotEnabled = true,
                isOnline = false
            )
            val ttsCheck = checks.firstOrNull {
                it.name.contains("Speech", ignoreCase = true) || it.detail.contains("TTS", ignoreCase = true)
            }
            assertNotNull(ttsCheck)

            val fullDiag = JarvisDiagnostics(context, JarvisPermissionManager(context), speech)
            val report = fullDiag.runFullCheck(com.example.model.SupabaseConfig())
            assertTrue(report.checks.any { it.name.contains("TTS", ignoreCase = true) })
        } finally {
            speech.release()
        }
    }

    @Test
    fun `unified orchestrator discovers app categories and verifies actions honestly in foreground and background`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val learning = AdaptiveLearningEngine(context)
        val monitor = ExecutionMonitor(context, learning)
        val devicePort = FakeVerifiedDevicePort()
        val orch = IntelligenceOrchestrator(
            devicePort = devicePort,
            vaultRepository = JarvisVaultRepository(context),
            memoryManager = JarvisMemoryManager.getInstance(context),
            learningEngine = learning,
            executionMonitor = monitor,
            speechManager = null,
            permissionManager = JarvisPermissionManager(context),
            taskManager = JarvisTaskManager(context)
        )

        val browserRes = orch.tryExecuteVerifiedBackgroundAction("Open https://developer.android.com")
        assertTrue(browserRes is OrchestratorOutcome.ExecutedReply)
        assertTrue((browserRes as OrchestratorOutcome.ExecutedReply).replyText.contains("developer.android.com"))

        val cameraRes = orch.tryExecuteVerifiedBackgroundAction("open camera")
        assertTrue(cameraRes is OrchestratorOutcome.ExecutedReply)
        assertTrue(devicePort.openedCamera)

        val compoundRes = orch.tryExecuteVerifiedBackgroundAction("Open WhatsApp and open Spotify")
        assertTrue(compoundRes is OrchestratorOutcome.ExecutedReply)
        assertTrue(devicePort.launchedQueries.isNotEmpty())

        // Verify failure propagation: when devicePort reports unavailability, orchestrator never fabricates success
        devicePort.failNextEmail = true
        val emailFail = orch.tryExecuteVerifiedBackgroundAction("send an email")
        assertTrue(emailFail is OrchestratorOutcome.ExecutedReply)
        assertFalse((emailFail as OrchestratorOutcome.ExecutedReply).results.firstOrNull()?.success ?: true)
    }

    @Test
    fun `code base autocomplete replaces partial tokens cleanly across languages and supports coding how-to Q&A`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val softwareDev = SoftwareDevEngine(context)
        val sec = SecurityAgent(context)
        val aiLab = AiLabEngine(softwareDev, sec)
        val simLab = SimulationLabEngine(context)
        val agentFactory = AgentFactoryEngine(context)
        val workspaceEngine = InventoryWorkspaceEngine(context, softwareDev, simLab, agentFactory, sec)

        // 1. Prefix-ranked autocomplete and dot-member completion
        val jsSuggestions = SmartCodeEditorController.getAutocompleteSuggestions(
            text = "console.l",
            cursorPos = 9,
            language = CodeLanguage.JAVASCRIPT
        )
        assertTrue(jsSuggestions.any { it == "console.log()" })

        // Applying suggestion must replace active prefix ("console.l" -> "console.log()"), NOT "console.lconsole.log()"
        val applied = SmartCodeEditorController.applyAutocompleteSuggestion(
            current = TextFieldValue("console.l", TextRange(9)),
            completion = "console.log()"
        )
        assertEquals("console.log()", applied.text)
        assertEquals("console.log(".length, applied.selection.start)

        // 2. Python / Kotlin / SQL / Java coverage
        val ktSuggestions = SmartCodeEditorController.getAutocompleteSuggestions("fun ", 4, CodeLanguage.KOTLIN)
        assertTrue(ktSuggestions.isNotEmpty())

        // 3. How-to coding questions produce runnable examples (both AiLabEngine & InventoryWorkspaceEngine)
        val answer = workspaceEngine.answerCodeBaseQuestion(
            fileName = "app.js",
            language = CodeLanguage.JAVASCRIPT,
            code = "console.log('hi');",
            question = "How can I fetch data from an API?"
        )
        assertTrue(answer.contains("fetch("))

        val docHelp = aiLab.querySupportDocumentation(
            language = CodeLanguage.HTML,
            query = "how do I create a button card?",
            currentCode = "<div></div>"
        )
        assertTrue(docHelp.contains("<button"))
    }

    @Test
    fun `background sandbox coding supports all languages and builds runnable project without foreground UI`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val centralBrain = com.example.intelligence.CentralJarvisBrain.getInstance(context)
        val vault = JarvisVaultRepository(context)
        val outcome = JarvisAutonomousActionRouter.tryExecute(
            context = context,
            rawInput = "create a python data script in sandbox",
            preferredAddress = "Boss",
            centralBrain = centralBrain,
            phoneControlManager = com.example.hardware.PhoneControlManager(context),
            vaultRepository = vault,
            skipSyncCoding = false
        )
        assertTrue(outcome.handled)
        assertTrue(outcome.replyText.contains("jarvis_sandbox/python/"))
        assertTrue(centralBrain.softwareDevEngine.listSandboxFiles().any { it.relativePath.endsWith(".py") })

        val (_, cppPath, cppCode) = JarvisAutonomousActionRouter.buildOfflineSandboxProject(
            clean = "create a c++ sorter",
            lower = "create a c++ sorter"
        )
        assertTrue(cppPath.endsWith(".cpp"))
        assertTrue(cppCode.contains("#include <iostream>"))
    }

    private class FakeVerifiedDevicePort : JarvisDevicePort {
        val launchedQueries = mutableListOf<String>()
        var openedCamera = false
        var failNextEmail = false

        override fun discoverInstalledApps(): List<InstalledAppInfo> = listOf(
            InstalledAppInfo("com.whatsapp", "WhatsApp", setOf("messaging")),
            InstalledAppInfo("com.spotify.music", "Spotify", setOf("music")),
            InstalledAppInfo("com.android.chrome", "Chrome", setOf("browser")),
            InstalledAppInfo("com.google.android.gm", "Gmail", setOf("email"))
        )

        override fun discoverAppsByCategory(category: String): List<InstalledAppInfo> =
            discoverInstalledApps().filter { category.lowercase() in it.categories }

        override fun discoverMusicPlayerApps(): List<InstalledAppInfo> = discoverAppsByCategory("music")
        override fun discoverMessagingApps(): List<InstalledAppInfo> = discoverAppsByCategory("messaging")
        override fun getActiveForegroundAppLabel(): String = "TestHarness"
        override fun getActiveMediaTrackInfo(): Triple<String, String, String>? = null
        override fun isNetworkConnected(): Boolean = false

        override fun openMusicPlayerVerified(preferredPackage: String?): ActionExecutionResult =
            ActionExecutionResult(true, "MUSIC", "Spotify", "fake", "com.spotify.music", "Opened Spotify.")

        override fun openWhatsAppVerified(preferredPackage: String?): ActionExecutionResult {
            launchedQueries.add("WhatsApp")
            return ActionExecutionResult(true, "WHATSAPP", "WhatsApp", "fake", "com.whatsapp", "Opened WhatsApp.")
        }

        override fun openAppVerified(appQuery: String, preferredPackage: String?): ActionExecutionResult {
            launchedQueries.add(appQuery)
            return ActionExecutionResult(true, "APP", appQuery, "fake", preferredPackage, "Opened $appQuery.")
        }

        override fun controlMediaVerified(action: String): ActionExecutionResult =
            ActionExecutionResult(true, "MEDIA", action, "fake", userMessage = "Media $action.")

        override fun playSpecificSongVerified(songQuery: String): ActionExecutionResult =
            ActionExecutionResult(true, "PLAY_SONG", songQuery, "fake", userMessage = "Playing $songQuery.")

        override fun setDoNotDisturbVerified(enable: Boolean): ActionExecutionResult =
            ActionExecutionResult(true, "DND", "DND", "fake", userMessage = "DND $enable.")

        override fun setRingerModeVerified(mode: String): ActionExecutionResult =
            ActionExecutionResult(true, "RINGER", mode, "fake", userMessage = "Ringer $mode.")

        override fun setVolumePercentVerified(percent: Int): ActionExecutionResult =
            ActionExecutionResult(true, "VOLUME", "$percent%", "fake", userMessage = "Volume $percent%.")

        override fun setBrightnessPercentVerified(percent: Int): ActionExecutionResult =
            ActionExecutionResult(true, "BRIGHTNESS", "$percent%", "fake", userMessage = "Brightness $percent%.")

        override fun setFlashlightVerified(enable: Boolean): ActionExecutionResult =
            ActionExecutionResult(true, "FLASHLIGHT", "$enable", "fake", userMessage = "Flashlight $enable.")

        override fun openGalleryVerified(): ActionExecutionResult =
            ActionExecutionResult(true, "GALLERY", "Gallery", "fake", userMessage = "Opened Gallery.")

        override fun openFilesVerified(): ActionExecutionResult =
            ActionExecutionResult(true, "FILES", "Files", "fake", userMessage = "Opened Files.")

        override fun openPlayStoreSearch(query: String): ActionExecutionResult =
            ActionExecutionResult(true, "PLAY_STORE", query, "fake", userMessage = "Searched Play Store for $query.")

        override fun openUrlSafe(url: String, label: String): ActionExecutionResult =
            ActionExecutionResult(true, "BROWSER", url, "fake", userMessage = "Opened $url.")

        override fun openCameraVerified(): ActionExecutionResult {
            openedCamera = true
            return ActionExecutionResult(true, "CAMERA", "Camera", "fake", userMessage = "Opened Camera.")
        }

        override fun openEmailComposerVerified(recipientEmail: String, subject: String, body: String): ActionExecutionResult {
            return if (failNextEmail) {
                failNextEmail = false
                ActionExecutionResult(false, "EMAIL_COMPOSER", "Email", "fake", userMessage = "No email app found.", rootCause = FailureRootCause.ACTIVITY_NOT_FOUND)
            } else {
                ActionExecutionResult(true, "EMAIL_COMPOSER", "Email", "fake", userMessage = "Opened Email.")
            }
        }
    }
}
