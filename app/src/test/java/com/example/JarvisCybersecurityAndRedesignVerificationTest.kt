package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisAiRepository
import com.example.data.JarvisFirestoreRepository
import com.example.hardware.JarvisSpeechManager
import com.example.hardware.PhoneControlManager
import com.example.intelligence.AgentFactoryEngine
import com.example.intelligence.AutonomousDevStage
import com.example.intelligence.CodeLanguage
import com.example.intelligence.DeviceAnalyzerEngine
import com.example.intelligence.DiagnosticCompanionEngine
import com.example.intelligence.FindingCertainty
import com.example.intelligence.GlobalHistoryStore
import com.example.intelligence.HistoryDomain
import com.example.intelligence.InventoryWorkspaceEngine
import com.example.intelligence.MalwareFamilyClass
import com.example.intelligence.MalwareResearchEngine
import com.example.intelligence.ManagementScreenIntelligenceEngine
import com.example.intelligence.NetworkReconEngine
import com.example.intelligence.PrototypeKind
import com.example.intelligence.SecurityAgent
import com.example.intelligence.SimulationLabEngine
import com.example.intelligence.SoftwareDevEngine
import com.example.intelligence.VulnerabilityAssessmentEngine
import com.example.intelligence.WirelessIntelligenceScanner
import com.example.ui.JarvisScreen
import com.example.ui.theme.JarvisTheme
import com.example.viewmodel.JarvisViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h840dp-xhdpi")
class JarvisCybersecurityAndRedesignVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createOfflineViewModel(context: Context): Pair<JarvisViewModel, JarvisSpeechManager> {
        val speech = JarvisSpeechManager(context)
        val vm = JarvisViewModel(
            repository = JarvisFirestoreRepository(db = null),
            aiRepository = JarvisAiRepository(),
            phoneControlManager = PhoneControlManager(context),
            speechManager = speech,
            currentUserId = "verify_boss",
            userDisplayName = "Verify Boss",
            appContext = context,
            isFirebaseOfflineMode = true
        )
        return vm to speech
    }

    @Test
    fun `chatgpt dark redesign opens on clean chat with exact 6 menu destinations in order`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (vm, speech) = createOfflineViewModel(context)
        try {
            composeRule.setContent {
                JarvisTheme {
                    JarvisScreen(viewModel = vm, onSignOut = {})
                }
            }
            composeRule.waitForIdle()

            // Default home = Clean Chat Screen
            composeRule.onNodeWithTag("chat_text_input").assertIsDisplayed()
            composeRule.onNodeWithTag("chat_attach_btn").assertIsDisplayed()
            composeRule.onNodeWithTag("hey_jarvis_mic_button").assertIsDisplayed()
            composeRule.onNodeWithTag("send_message_button").assertIsDisplayed()

            // Floating support icon must NOT appear in Chat
            composeRule.onNodeWithTag("codebase_floating_support_btn").assertDoesNotExist()

            // Open hamburger menu and verify exact 6 destinations
            composeRule.onNodeWithTag("main_hamburger_menu_btn").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("menu_item_settings").assertIsDisplayed()
            composeRule.onNodeWithTag("menu_item_study_learn").assertIsDisplayed()
            composeRule.onNodeWithTag("menu_item_inventory").assertIsDisplayed()
            composeRule.onNodeWithTag("menu_item_management").assertIsDisplayed()
            composeRule.onNodeWithTag("menu_item_accessibility").assertIsDisplayed()
            composeRule.onNodeWithTag("menu_item_security").assertIsDisplayed()

            // Verify bounds ordering top-to-bottom matches exact order:
            // SETTINGS -> STUDY / LEARN -> INVENTORY -> MANAGEMENT -> ACCESSIBILITY -> SECURITY
            val ySettings = composeRule.onNodeWithTag("menu_item_settings").fetchSemanticsNode().boundsInRoot.top
            val yLearn = composeRule.onNodeWithTag("menu_item_study_learn").fetchSemanticsNode().boundsInRoot.top
            val yInventory = composeRule.onNodeWithTag("menu_item_inventory").fetchSemanticsNode().boundsInRoot.top
            val yManagement = composeRule.onNodeWithTag("menu_item_management").fetchSemanticsNode().boundsInRoot.top
            val yAccessibility = composeRule.onNodeWithTag("menu_item_accessibility").fetchSemanticsNode().boundsInRoot.top
            val ySecurity = composeRule.onNodeWithTag("menu_item_security").fetchSemanticsNode().boundsInRoot.top

            assertTrue(ySettings < yLearn)
            assertTrue(yLearn < yInventory)
            assertTrue(yInventory < yManagement)
            assertTrue(yManagement < yAccessibility)
            assertTrue(yAccessibility < ySecurity)

            // Navigate to SETTINGS and back to Chat cleanly
            composeRule.onNodeWithTag("menu_item_settings").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("settings_fullscreen").assertIsDisplayed()
            composeRule.onNodeWithTag("codebase_floating_support_btn").assertDoesNotExist()

            composeRule.onNodeWithTag("settings_back_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("chat_text_input").assertIsDisplayed()
        } finally {
            speech.release()
        }
    }

    @Test
    fun `floating codebase support icon is strictly mounted only inside Inventory Code Base`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (vm, speech) = createOfflineViewModel(context)
        try {
            composeRule.setContent {
                JarvisTheme {
                    JarvisScreen(viewModel = vm, onSignOut = {})
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("main_hamburger_menu_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("menu_item_inventory").performClick()
            composeRule.waitForIdle()

            // Default Inventory tab = CODE BASE -> floating support icon IS displayed
            composeRule.onNodeWithTag("inventory_fullscreen").assertIsDisplayed()
            composeRule.onNodeWithTag("codebase_floating_support_btn").assertIsDisplayed()

            // Tapping it opens popup Code Base Support Dialog
            composeRule.onNodeWithTag("codebase_floating_support_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("codebase_support_dialog").assertIsDisplayed()
            composeRule.onNodeWithText("Close").performClick()
            composeRule.waitForIdle()

            // Switch to LAB -> support icon MUST completely unmount
            composeRule.onNodeWithTag("inventory_gpt_menu_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("inventory_tab_lab").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("codebase_floating_support_btn").assertDoesNotExist()

            // Switch to TEST -> support icon MUST completely unmount
            composeRule.onNodeWithTag("inventory_gpt_menu_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("inventory_tab_test").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("codebase_floating_support_btn").assertDoesNotExist()

            // Switch to APPS -> support icon MUST completely unmount
            composeRule.onNodeWithTag("inventory_gpt_menu_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("inventory_tab_apps").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("codebase_floating_support_btn").assertDoesNotExist()

            // Switch to ACCESSIBILITY -> still unmounted
            composeRule.onNodeWithTag("inventory_gpt_menu_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("inventory_back_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("main_hamburger_menu_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("menu_item_accessibility").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("accessibility_fullscreen").assertIsDisplayed()
            composeRule.onNodeWithTag("codebase_floating_support_btn").assertDoesNotExist()
        } finally {
            speech.release()
        }
    }

    @Test
    fun `inventory test qa isolation blocks unverified apps and allows verified promotion after confirmation`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val history = GlobalHistoryStore(context)
        val security = SecurityAgent(context)
        val simLab = SimulationLabEngine(context)
        val devEngine = SoftwareDevEngine(context)
        val agentFactory = AgentFactoryEngine(context)
        val inventory = InventoryWorkspaceEngine(context, devEngine, simLab, agentFactory, security, history)

        val broken = inventory.createLabPrototype(
            name = "UnverifiedBroken",
            kind = PrototypeKind.APP,
            language = CodeLanguage.PYTHON,
            description = "Syntax broken test",
            sourceCode = "print('unclosed"
        )
        val (blockedOk, blockedMsg) = inventory.promotePrototypeToVerifiedApps(broken.id, userConfirmed = true)
        assertFalse(blockedOk)
        assertTrue(blockedMsg.contains("QA"))

        val failedQa = inventory.runIsolatedTestSuite(broken.id)
        assertFalse(failedQa.allPassed)
        val (blockedAfterFail, _) = inventory.promotePrototypeToVerifiedApps(broken.id, userConfirmed = true)
        assertFalse(blockedAfterFail)

        val valid = inventory.createLabPrototype(
            name = "BeamSolverWidget",
            kind = PrototypeKind.APP,
            language = CodeLanguage.HTML,
            description = "Valid HTML interactive app",
            sourceCode = CodeLanguage.HTML.starterSnippet
        )
        val passedQa = inventory.runIsolatedTestSuite(valid.id)
        assertTrue(passedQa.allPassed)
        assertTrue(passedQa.rollbackClean)

        // Requires explicit user confirmation
        val (noConfirmOk, _) = inventory.promotePrototypeToVerifiedApps(valid.id, userConfirmed = false)
        assertFalse(noConfirmOk)

        val (promotedOk, _) = inventory.promotePrototypeToVerifiedApps(valid.id, userConfirmed = true)
        assertTrue(promotedOk)
        assertTrue(inventory.verifiedApps.value.any { it.name == "BeamSolverWidget" })

        // Autonomous pipeline requires explicit approval at each gate and rolls back cleanly on cancel
        val reqState = inventory.requestAutonomousPipeline("Campus Calculator", PrototypeKind.APP)
        assertEquals(AutonomousDevStage.AWAITING_RUN_APPROVAL, reqState.stage)
        val (runOk, _) = inventory.approveRunAutonomousPipeline()
        assertTrue(runOk)
        assertEquals(AutonomousDevStage.AWAITING_PROMOTE_APPROVAL, inventory.autonomousPipeline.value.stage)
        inventory.cancelAndRollbackAutonomousPipeline()
        assertEquals(AutonomousDevStage.CANCELLED, inventory.autonomousPipeline.value.stage)
    }

    @Test
    fun `phase 1 cybersecurity suite enforces idle start scope lock crypto and malware forensics`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val history = GlobalHistoryStore(context)
        history.clearDomain(null)

        // 1. Wireless scanner strictly starts idle with zero auto-scans
        val wireless = WirelessIntelligenceScanner(context, history)
        assertFalse(wireless.state.value.wifiScanning)
        assertFalse(wireless.state.value.bluetoothScanning)
        assertTrue(wireless.state.value.wifiNetworks.isEmpty())
        assertTrue(wireless.state.value.bluetoothDevices.isEmpty())
        wireless.clearResults()

        // 2. Scope-locked Network Recon blocks unconfirmed public IPs
        val recon = NetworkReconEngine(context, history)
        val (publicAllowed, scopeMsg) = recon.isAuthorizedScopeTarget("8.8.8.8")
        assertFalse(publicAllowed)
        assertTrue(scopeMsg.isNotBlank())
        val (lanAllowed, _) = recon.isAuthorizedScopeTarget("192.168.1.10")
        assertTrue(lanAllowed)

        recon.startAuthorizedRecon("8.8.8.8", explicitLabAuthorization = false)
        assertTrue(recon.state.value.lastError?.contains("Scope lock", ignoreCase = true) == true)

        // 3. Device analyzer + Vulnerability engine separate CONFIRMED vs POTENTIAL
        val analyzer = DeviceAnalyzerEngine(context)
        val deviceReport = analyzer.inspectLocalDevice()
        assertTrue(deviceReport.manufacturer.isNotBlank())
        assertTrue(deviceReport.model.isNotBlank())
        assertTrue(deviceReport.androidVersion.isNotBlank())

        val vulnEngine = VulnerabilityAssessmentEngine(context, history)
        val vulns = vulnEngine.assessEnvironment(
            deviceReport = deviceReport.copy(adbEnabled = true),
            wifiNetworks = emptyList(),
            reconHosts = recon.state.value.hosts
        )
        assertTrue(vulns.isNotEmpty())
        assertTrue(vulns.all { it.certainty == FindingCertainty.CONFIRMED || it.certainty == FindingCertainty.POTENTIAL })
        assertTrue(vulns.all { it.remediation.isNotBlank() && it.evidence.isNotBlank() })

        // 4. Malware engine computes real SHA-256, MD5, entropy, magic bytes, IoCs
        val malwareEngine = MalwareResearchEngine(context, history)
        val trojanSample = (
            "#!/bin/sh\n" +
                "http://evil-c2.example.invalid/dropper\n" +
                "su -c 'chmod 777 /data/local/tmp/payload'\n" +
                "DexClassLoader android.permission.BIND_ACCESSIBILITY_SERVICE"
            ).toByteArray()
        val mReport = malwareEngine.analyzeBytes("urgent_invoice.pdf.apk", trojanSample)
        assertEquals(64, mReport.sha256.length)
        assertEquals(32, mReport.md5.length)
        assertTrue(mReport.shannonEntropy > 2.0)
        assertEquals(MalwareFamilyClass.TROJAN, mReport.classification)
        assertTrue(mReport.suspiciousStrings.isNotEmpty())
        assertTrue(mReport.extractedIocs.any { it.contains("evil-c2.example.invalid") })

        // 5. Companion Agent AES-256-GCM encryption/decryption round-trip
        val companion = DiagnosticCompanionEngine(context, analyzer, history)
        val envelope = companion.encryptDiagnosticPayloadAesGcm("""{"cpu":"ok","temp":41}""")
        assertFalse(envelope.contains("temp"))
        assertTrue(envelope.contains("AES-256-GCM"))
        assertEquals("""{"cpu":"ok","temp":41}""", companion.decryptDiagnosticPayloadAesGcm(envelope))
    }

    @Test
    fun `management extractor separates questions from draft answers and writes real txt and pdf`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val history = GlobalHistoryStore(context)
        val mgmt = ManagementScreenIntelligenceEngine(context, history)

        val record = mgmt.analyzeScreenCaptureText(
            rawScreenText = """
                MEE 204 Thermodynamics Assignment
                Deadline: Friday 5:00 PM
                1. Derive the first law equation for a closed adiabatic system?
                2. Calculate the work done when 2kg of air expands isothermally from 100kPa to 50kPa.
            """.trimIndent(),
            sourceLabel = "Shared PDF Screen"
        )
        assertTrue(record.extractedPromptOrQuestions.size >= 2)
        assertFalse(record.isCompleted)
        assertTrue(record.generatedAnswerDraft.contains("Draft Outline"))
        assertNotEquals(record.extractedPromptOrQuestions.joinToString(), record.generatedAnswerDraft)

        mgmt.toggleCompleted(record.id, true)
        assertTrue(mgmt.assignments.value.first { it.id == record.id }.isCompleted)

        val exported = mgmt.exportAssignmentTxtAndPdf(record.id)
        assertTrue(exported.success)
        val txtFile = File(exported.txtPath)
        val pdfFile = File(exported.pdfPath)
        assertTrue(txtFile.exists())
        assertTrue(pdfFile.exists())
        assertTrue(txtFile.readText().contains("[SECTION 1: EXTRACTED QUESTIONS / ASSIGNMENT PROMPT]"))
        assertTrue(pdfFile.readBytes().copyOfRange(0, 4).decodeToString() == "%PDF")
    }

    @Test
    fun `global history persists across reloads filters by domain and exports markdown`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store1 = GlobalHistoryStore(context)
        store1.clearDomain(null)

        store1.record(HistoryDomain.SECURITY, "Audit", "Zero-trust check completed", "0 leaks")
        store1.record(HistoryDomain.INVENTORY, "QA Sandbox", "Promoted BeamSolver", "100% pass")

        val store2 = GlobalHistoryStore(context)
        assertEquals(2, store2.events.value.size)

        val secOnly = store2.searchAndFilter(domain = HistoryDomain.SECURITY, query = "BeamSolver")
        assertTrue(secOnly.isEmpty())

        val invMatch = store2.searchAndFilter(domain = HistoryDomain.INVENTORY, query = "BeamSolver")
        assertEquals(1, invMatch.size)

        val md = store2.exportAsMarkdown(domain = HistoryDomain.INVENTORY)
        assertTrue(md.contains("Promoted BeamSolver"))

        store2.clearDomain(HistoryDomain.INVENTORY)
        assertEquals(1, store2.events.value.size)
        assertEquals(HistoryDomain.SECURITY, store2.events.value.first().domain)
    }
}
