package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisAiRepository
import com.example.data.JarvisFirestoreRepository
import com.example.hardware.JarvisSpeechManager
import com.example.hardware.PhoneControlManager
import com.example.intelligence.AuthorizedLabScope
import com.example.intelligence.CapabilityRegistryEngine
import com.example.intelligence.CodeLanguage
import com.example.intelligence.CybersecurityDashboardCoordinator
import com.example.intelligence.GlobalHistoryStore
import com.example.intelligence.SecurityAgent
import com.example.intelligence.SimulationLabEngine
import com.example.intelligence.SoftwareDevEngine
import com.example.intelligence.inventory.AiLabEngine
import com.example.intelligence.inventory.AiLabToolKind
import com.example.intelligence.inventory.AutonomousSelfDevCoordinator
import com.example.intelligence.inventory.CodeAnalysisAndFormattingTools
import com.example.intelligence.inventory.CodeSyntaxVisualTransformation
import com.example.intelligence.inventory.DiagnosticSeverity
import com.example.intelligence.inventory.EditorSettings
import com.example.intelligence.inventory.EthicalHackingSuiteEngine
import com.example.intelligence.inventory.ExperimentFailureCause
import com.example.intelligence.inventory.LabChatCommandResult
import com.example.intelligence.inventory.LabExperimentTool
import com.example.intelligence.inventory.LabExperimentationToolsEngine
import com.example.intelligence.inventory.LabIntelligenceEngine
import com.example.intelligence.inventory.LanguageIntelligenceRegistry
import com.example.intelligence.inventory.SandboxId
import com.example.intelligence.inventory.SandboxProtectionEngine
import com.example.intelligence.inventory.SelectionActionKind
import com.example.intelligence.inventory.SelfDevPhase
import com.example.intelligence.inventory.SmartCodeEditorController
import com.example.intelligence.inventory.TestSuiteCategory
import com.example.intelligence.inventory.TestSuiteRunnerEngine
import com.example.ui.InventoryFullScreen
import com.example.ui.theme.JarvisTheme
import com.example.viewmodel.JarvisViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h840dp-xhdpi")
class JarvisInventoryUpgradeVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createOfflineViewModel(context: Context): Pair<JarvisViewModel, JarvisSpeechManager> {
        val speech = JarvisSpeechManager(context)
        val vm = JarvisViewModel(
            repository = JarvisFirestoreRepository(db = null),
            aiRepository = JarvisAiRepository(),
            phoneControlManager = PhoneControlManager(context),
            speechManager = speech,
            currentUserId = "inventory_verify_boss",
            userDisplayName = "Inventory Boss",
            appContext = context,
            isFirebaseOfflineMode = true
        )
        return vm to speech
    }

    @Test
    fun `universal smart code editor supports auto closing smart enter skip over syntax and diagnostics across 16 languages`() {
        val settings = EditorSettings()

        // Verify all 16 languages are registered with distinct profiles
        assertEquals(16, CodeLanguage.entries.size)
        CodeLanguage.entries.forEach { lang ->
            val profile = LanguageIntelligenceRegistry.profileFor(lang)
            assertTrue("Keywords missing for ${lang.name}", profile.keywords.isNotEmpty() || lang == CodeLanguage.JSON)
            assertEquals(lang, LanguageIntelligenceRegistry.detectLanguageFromFileName("sample.${lang.extension}"))
        }

        // 1. Auto-closing bracket `(` -> `()` with cursor inside
        val bracketAfter = SmartCodeEditorController.processTextChange(
            previous = TextFieldValue("print", TextRange(5)),
            incoming = TextFieldValue("print(", TextRange(6)),
            language = CodeLanguage.PYTHON,
            settings = settings
        )
        assertEquals("print()", bracketAfter.text)
        assertEquals(TextRange(6), bracketAfter.selection)

        // 2. Skip-over duplicate closing char `)` when cursor sits right before `)`
        val skipAfter = SmartCodeEditorController.processTextChange(
            previous = bracketAfter,
            incoming = TextFieldValue("print())", TextRange(7)),
            language = CodeLanguage.PYTHON,
            settings = settings
        )
        assertEquals("print()", skipAfter.text)
        assertEquals(TextRange(7), skipAfter.selection)

        // 3. Smart backspace deletes empty bracket pair `(|)` -> `|`
        val afterDeleteOpen = SmartCodeEditorController.processTextChange(
            previous = TextFieldValue("()", TextRange(1)),
            incoming = TextFieldValue(")", TextRange(0)),
            language = CodeLanguage.KOTLIN,
            settings = settings
        )
        assertEquals("", afterDeleteOpen.text)

        // 4. HTML tag auto-closing `<h1>` -> `<h1>|</h1>` with cursor strictly between tags
        val htmlTagAfter = SmartCodeEditorController.processTextChange(
            previous = TextFieldValue("<h1", TextRange(3)),
            incoming = TextFieldValue("<h1>", TextRange(4)),
            language = CodeLanguage.HTML,
            settings = settings
        )
        assertEquals("<h1></h1>", htmlTagAfter.text)
        assertEquals(TextRange(4), htmlTagAfter.selection)

        // Void HTML tag `<img>` must NOT emit </img>
        val voidImgAfter = SmartCodeEditorController.processTextChange(
            previous = TextFieldValue("<img", TextRange(4)),
            incoming = TextFieldValue("<img>", TextRange(5)),
            language = CodeLanguage.HTML,
            settings = settings
        )
        assertEquals("<img>", voidImgAfter.text)

        // 5. Smart Enter block expansion `<div>|</div>` & Python `def run():`
        val htmlEnter = SmartCodeEditorController.processTextChange(
            previous = TextFieldValue("<div></div>", TextRange(5)),
            incoming = TextFieldValue("<div>\n</div>", TextRange(6)),
            language = CodeLanguage.HTML,
            settings = settings
        )
        assertEquals("<div>\n    \n</div>", htmlEnter.text)
        assertEquals(TextRange(10), htmlEnter.selection)

        val pyEnter = SmartCodeEditorController.processTextChange(
            previous = TextFieldValue("def run():", TextRange(10)),
            incoming = TextFieldValue("def run():\n", TextRange(11)),
            language = CodeLanguage.PYTHON,
            settings = settings
        )
        assertEquals("def run():\n    ", pyEnter.text)

        // 6. Contextual next-line suggestions after `<h1>` and autocomplete
        val nextSuggestions = SmartCodeEditorController.getNextLineSuggestions("<h1>Title</h1>", 14, CodeLanguage.HTML)
        assertTrue(nextSuggestions.any { it.contains("<p>") || it.contains("<h2>") })

        val autoComp = SmartCodeEditorController.getAutocompleteSuggestions("de", 2, CodeLanguage.PYTHON)
        assertTrue(autoComp.any { it.startsWith("def") })

        // 7. Syntax Highlighting must preserve strict 1:1 OffsetMapping.Identity for Android IME compatibility
        val sampleKt = "fun main() {\n    val x = \"hello\"\n    // comment\n    return\n}"
        val transformed = CodeSyntaxVisualTransformation(CodeLanguage.KOTLIN).filter(
            androidx.compose.ui.text.AnnotatedString(sampleKt)
        )
        assertEquals(OffsetMapping.Identity, transformed.offsetMapping)
        assertEquals(sampleKt, transformed.text.text)
        assertTrue(transformed.text.spanStyles.isNotEmpty())

        // 8. Formatter, Symbols, Foldable blocks, Bracket matching & Diagnostics
        val unclosedDiagnostics = CodeAnalysisAndFormattingTools.inspectDiagnostics(
            CodeLanguage.JSON, "{\"ok\": true"
        )
        assertTrue(unclosedDiagnostics.any { it.severity == DiagnosticSeverity.ERROR })

        val symbols = CodeAnalysisAndFormattingTools.extractSymbols(
            CodeLanguage.KOTLIN,
            "class Demo {\n    fun compute() {\n        val a = 1\n    }\n}"
        )
        assertTrue(symbols.any { it.name == "Demo" })
        assertTrue(symbols.any { it.name == "compute" })

        val formattedJson = CodeAnalysisAndFormattingTools.formatCode(CodeLanguage.JSON, "{\"b\":2,\"a\":1}")
        assertTrue(formattedJson.contains("\n"))
        assertTrue(CodeAnalysisAndFormattingTools.findFoldableBlocks(sampleKt).isNotEmpty())
        assertEquals(sampleKt.lastIndex, CodeAnalysisAndFormattingTools.findMatchingBracketOffset(sampleKt, 11))
    }

    @Test
    fun `ai lab supports all 17 tools selection actions and verified support references`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val softwareDev = SoftwareDevEngine(context)
        val secAgent = SecurityAgent(context)
        val aiLab = AiLabEngine(softwareDev, secAgent, aiRepository = null)

        val riskyJs = """
            function renderUser(input) {
                const sql = "SELECT * FROM users WHERE name = " + input;
                document.getElementById("out").innerHTML = input;
                return eval(input);
            }
        """.trimIndent()

        // Verify all 17 AI Lab tool kinds produce real structured results
        AiLabToolKind.entries.forEach { tool ->
            val res = aiLab.runAiLabTool(
                tool = tool,
                fileName = "user_view.js",
                language = CodeLanguage.JAVASCRIPT,
                code = riskyJs,
                secondaryCodeOrTarget = "Kotlin",
                promptOrInstruction = "Audit and optimize",
                allowOnlineAi = false
            )
            assertEquals(tool, res.tool)
            assertTrue("Empty details for ${tool.name}", res.details.isNotBlank())
            assertTrue("Expected offline/static provenance for ${tool.name}", res.provenanceTag.isNotBlank())
        }

        // Bug Detector & Fixer specific checks
        val bugs = aiLab.runAiLabTool(AiLabToolKind.BUG_DETECTION, "user_view.js", CodeLanguage.JAVASCRIPT, riskyJs)
        assertTrue(bugs.diagnosticCount >= 2)
        assertTrue(bugs.details.contains("eval") || bugs.details.contains("innerHTML") || bugs.details.contains("SQL"))

        // Code Translator Python -> Kotlin
        val translated = aiLab.runAiLabTool(
            AiLabToolKind.TRANSLATOR,
            "calc.py",
            CodeLanguage.PYTHON,
            "def add_nums(a, b):\n    return a + b",
            secondaryCodeOrTarget = "Kotlin"
        )
        assertTrue((translated.proposedReplacementCode ?: translated.details).contains("fun add_nums"))

        // Contextual selection actions (9 actions)
        SelectionActionKind.entries.forEach { selAction ->
            val res = aiLab.runContextualSelectionAction(
                action = selAction,
                fileName = "user_view.js",
                language = CodeLanguage.JAVASCRIPT,
                selectedSnippet = "eval(input);",
                fullCode = riskyJs
            )
            assertTrue(res.details.isNotBlank())
        }

        // Support differentiates Verified Reference from AI/Static Guidance
        val doc = aiLab.querySupportDocumentation(CodeLanguage.HTML, "tag closing", "<h1>Hi</h1>")
        assertTrue(doc.contains("[Verified Reference"))
        assertTrue(doc.contains("[AI/Static Guidance]"))
    }

    @Test
    fun `dual sandbox enforces isolation protected zone block emergency stop and crash snapshot recovery`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sandbox = SandboxProtectionEngine(context, SecurityAgent(context))

        // Separate directories and prefs
        assertNotEquals(sandbox.rootDir(SandboxId.LAB_SANDBOX).canonicalPath, sandbox.rootDir(SandboxId.TEST_SANDBOX).canonicalPath)

        // Path traversal jail enforcement
        val (escapedFile, errMsg) = sandbox.resolveJailedFile(SandboxId.LAB_SANDBOX, "../../AndroidManifest.xml")
        assertEquals(null, escapedFile)
        assertNotNull(errMsg)

        // Protected zone check
        assertTrue(sandbox.isProtectedTargetPath("AndroidManifest.xml"))
        assertTrue(sandbox.isProtectedTargetPath("app/build.gradle.kts"))
        assertTrue(sandbox.isProtectedTargetPath("debug.keystore"))
        assertFalse(sandbox.isProtectedTargetPath("workspace_note.txt"))

        // Write clean file before crash experiment
        val (okWrite, _) = sandbox.writeSandboxFile(SandboxId.LAB_SANDBOX, "baseline.txt", "clean-state-v1")
        assertTrue(okWrite)

        // Crash containment + Snapshot recovery
        val crashOutcome = sandbox.runIsolatedExperiment<String>(
            sandboxId = SandboxId.LAB_SANDBOX,
            title = "Crashing Experiment",
            category = "FAULT_TEST",
            inputSummary = "modify file then throw",
            restoreSnapshotOnFailure = true
        ) {
            sandbox.writeSandboxFile(SandboxId.LAB_SANDBOX, "baseline.txt", "corrupted-state")
            throw IllegalStateException("Simulated experiment crash!")
        }
        assertFalse(crashOutcome.success)
        assertEquals(ExperimentFailureCause.RUNTIME_EXCEPTION, crashOutcome.failureCause)
        assertTrue(crashOutcome.rollbackClean)
        val restoredContent = File(sandbox.rootDir(SandboxId.LAB_SANDBOX), "baseline.txt").readText()
        assertEquals("clean-state-v1", restoredContent)

        // Timeout isolation
        sandbox.updateQuota(SandboxId.TEST_SANDBOX) { it.copy(maxExecutionTimeMs = 40L) }
        val timeoutOutcome = sandbox.runIsolatedExperiment<String>(
            sandboxId = SandboxId.TEST_SANDBOX,
            title = "Slow Run",
            category = "TIMEOUT_TEST",
            inputSummary = "delay 250ms"
        ) {
            delay(250L)
            "never-reached"
        }
        assertFalse(timeoutOutcome.success)
        assertEquals(ExperimentFailureCause.TIMEOUT, timeoutOutcome.failureCause)
        assertTrue(timeoutOutcome.rollbackClean)
        sandbox.updateQuota(SandboxId.TEST_SANDBOX) { it.copy(maxExecutionTimeMs = 3000L) }

        // Network disabled by default & SSRF loopback blocked
        val (netOk, _) = sandbox.validateNetworkPermission(SandboxId.LAB_SANDBOX, "https://api.github.com")
        assertFalse(netOk)

        // Emergency stop quarantine blocks execution cleanly until cleared
        sandbox.triggerEmergencyStop(SandboxId.LAB_SANDBOX)
        val blockedOutcome = sandbox.runIsolatedExperiment(
            sandboxId = SandboxId.LAB_SANDBOX,
            title = "Blocked After Emergency Stop",
            category = "SAFETY",
            inputSummary = "none"
        ) { "should-not-run" }
        assertEquals("BLOCKED", blockedOutcome.status)
        sandbox.clearEmergencyStop(SandboxId.LAB_SANDBOX)
    }

    @Test
    fun `lab experimentation 21 tools and ethical hacking suite A B C D execute honestly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val secAgent = SecurityAgent(context)
        val sandbox = SandboxProtectionEngine(context, secAgent)
        val simLab = SimulationLabEngine(context)
        val labTools = LabExperimentationToolsEngine(
            context = context,
            sandboxProtection = sandbox,
            simulationLabEngine = simLab,
            securityAgent = secAgent
        )
        val cyber = CybersecurityDashboardCoordinator(context, GlobalHistoryStore(context))
        val suite = EthicalHackingSuiteEngine(context, sandbox, cyber, secAgent)

        // Evidence posture BEFORE running must report NOT TESTED rather than a fake score
        assertTrue(suite.calculateEvidenceBasedPosture().contains("NOT TESTED"))

        // Run local Lab tools (Password, Hash, Base64, JWT, Regex, JSON, SQLite DB, UUID, Timestamp, Config)
        assertEquals(21, LabExperimentTool.entries.size)
        val hashRes = labTools.runTool(LabExperimentTool.HASH_GENERATOR, "jarvis", "", false)
        assertEquals("PASS", hashRes.status)
        assertTrue(hashRes.output.contains("SHA-256"))

        val jwtRes = labTools.runTool(LabExperimentTool.JWT_DECODER, LabExperimentTool.JWT_DECODER.defaultInputA, "", false)
        assertEquals("PASS", jwtRes.status)
        assertTrue(jwtRes.output.contains("Header JSON") || jwtRes.output.contains("alg"))

        val dbRes = labTools.runTool(LabExperimentTool.DATABASE_QUERY_TESTER, LabExperimentTool.DATABASE_QUERY_TESTER.defaultInputA, "", false)
        assertEquals("PASS", dbRes.status)

        // Network-gated REST API / Webhook tools report BLOCKED or NOT TESTED when allowLiveNetwork = false
        val restRes = labTools.runTool(LabExperimentTool.REST_API_TESTER, "https://httpbin.org/get", "GET", allowLiveNetwork = false)
        assertTrue(restRes.status in setOf("BLOCKED", "NOT TESTED"))

        // Ethical Hacking Category A without scope confirmation -> honest BLOCKED on network probes + PASS/WARN on SQLi static check
        val catA = suite.runCategoryAWebSecurity(
            AuthorizedLabScope("https://example.com", "", false),
            workspaceCodeSample = "val q = \"SELECT * FROM users WHERE id = \" + userInput;"
        )
        assertTrue(catA.any { it.checkName.contains("Scope") && it.status == "BLOCKED" })
        assertTrue(catA.any { it.checkName.contains("SQLi") && it.status == "WARN" })

        // Ethical Hacking Category B detects hardcoded secrets & unsafe WebView flags
        val catB = suite.runCategoryBAppSecurity(
            "const api_key = \"sk-test-secret-1234567890abcdefghij\"; webSettings.setAllowFileAccess(true);"
        )
        assertEquals(10, catB.size)
        assertTrue(catB.any { it.checkName.contains("Secret") && it.status == "FAIL" })
        assertTrue(catB.any { it.checkName.contains("WebView") && it.status == "FAIL" })

        // Ethical Hacking Category C non-LAN host blocked; local posture runs cleanly
        val catC = suite.runCategoryCNetworkDevice("8.8.8.8")
        assertEquals(9, catC.size)
        assertTrue(catC.any { it.checkName.contains("Port Probe") && it.status == "BLOCKED" })

        // Category D evidence-based posture & markdown export
        val postureAfter = suite.calculateEvidenceBasedPosture()
        assertFalse(postureAfter.contains("0 checks run yet"))
        assertNotNull(suite.saveCurrentBaselineSnapshot("Verify Baseline"))
        assertTrue(suite.exportSecurityAuditReportMarkdown().contains("# JARVIS Ethical Hacking"))
    }

    @Test
    fun `test section executes all 6 suites in TEST SANDBOX without touching LAB SANDBOX`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val secAgent = SecurityAgent(context)
        val sandbox = SandboxProtectionEngine(context, secAgent)
        val simLab = SimulationLabEngine(context)
        val testRunner = TestSuiteRunnerEngine(sandbox, simLab, secAgent)

        sandbox.writeSandboxFile(SandboxId.LAB_SANDBOX, "lab_sentinel.txt", "do_not_touch")

        TestSuiteCategory.entries.forEach { cat ->
            val report = testRunner.runSuite(
                category = cat,
                fileName = "widget_app.html",
                language = CodeLanguage.HTML,
                code = "<!DOCTYPE html><html><body><h1>Widget</h1><script>const x = 1;</script></body></html>"
            )
            assertEquals(cat, report.category)
            assertTrue(report.cases.isNotEmpty())
            assertTrue(report.rollbackClean)
        }

        // Regression test catches injected vulnerability against stored baseline
        val regReport = testRunner.runSuite(
            category = TestSuiteCategory.REGRESSION,
            fileName = "widget_app.html",
            language = CodeLanguage.HTML,
            code = "<script>eval(userInput);</script>"
        )
        assertEquals("FAIL", regReport.overallStatus)

        // LAB_SANDBOX remains strictly untouched after running all Test Sandbox suites
        assertEquals("do_not_touch", File(sandbox.rootDir(SandboxId.LAB_SANDBOX), "lab_sentinel.txt").readText())
    }

    @Test
    fun `autonomous self dev coordinator live project map approval gate and conversational routing work`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (vm, speech) = createOfflineViewModel(context)
        try {
            val coordinator = vm.autonomousSelfDevCoordinator
            val workspaceEngine = vm.inventoryWorkspaceEngine
            val labIntelligence = vm.labIntelligenceEngine

            // Live Project Map populates real Android & workspace nodes
            val nodes = coordinator.refreshLiveProjectMap(workspaceEngine)
            assertTrue(nodes.any { it.layer.contains("Protection Zone", ignoreCase = true) })
            assertTrue(nodes.any { it.name.contains("SANDBOX", ignoreCase = true) })

            // 5-stage proposal workflow requires explicit approval & blocks protected files
            val protectedProp = coordinator.createAndVerifySelfDevProposal(
                goal = "Attempt manifest edit",
                targetFile = "AndroidManifest.xml",
                language = CodeLanguage.XML,
                currentContent = "<manifest/>",
                proposedContent = "<manifest package='test'/>"
            )
            val (protApplied, _) = coordinator.approveAndApplyWorkspaceProposal(protectedProp.id, userApproved = true)
            assertFalse("Protected Zone target must never auto-apply", protApplied)

            val validProp = coordinator.createAndVerifySelfDevProposal(
                goal = "Add footer heading",
                targetFile = "demo_page.html",
                language = CodeLanguage.HTML,
                currentContent = "<html><body><h1>A</h1></body></html>",
                proposedContent = "<html><body><h1>A</h1><footer>OK</footer></body></html>"
            )
            assertEquals(SelfDevPhase.DEPLOYING, validProp.phase)
            assertTrue(validProp.diffPreview.isNotEmpty())
            val (appliedOk, _) = coordinator.approveAndApplyWorkspaceProposal(validProp.id, userApproved = true)
            assertTrue(appliedOk)
            val (rolledOk, _) = coordinator.rollbackWorkspaceProposal(validProp.id)
            assertTrue(rolledOk)

            // Conversational Intelligence Core commands
            val hashCmd = labIntelligence.tryHandleConversationalCommand("hash jarvis")
            assertTrue(hashCmd is LabChatCommandResult.HandledReply && hashCmd.replyText.contains("SHA-256"))

            val uuidCmd = labIntelligence.tryHandleConversationalCommand("generate uuid")
            assertTrue(uuidCmd is LabChatCommandResult.HandledReply && uuidCmd.replyText.contains("-"))

            val openTestCmd = labIntelligence.tryHandleConversationalCommand("open test sandbox")
            assertTrue(openTestCmd is LabChatCommandResult.HandledReply && openTestCmd.shouldOpenInventoryTab == "TEST")

            val normalChat = labIntelligence.tryHandleConversationalCommand("how are you today?")
            assertEquals(LabChatCommandResult.NotInventoryCommand, normalChat)
        } finally {
            speech.release()
        }
    }

    @Test
    fun `inventory full screen ui exposes all 4 upgraded sections and strict code base floating support visibility`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (vm, speech) = createOfflineViewModel(context)
        try {
            composeRule.setContent {
                JarvisTheme {
                    InventoryFullScreen(
                        viewModel = vm,
                        prototypes = vm.inventoryPrototypesState.value,
                        verifiedApps = vm.verifiedAppsState.value,
                        autonomousPipeline = vm.autonomousPipelineState.value,
                        codeExecutionResult = vm.codeExecutionResultState.value,
                        globalHistory = vm.globalHistoryState.value,
                        onBack = {}
                    )
                }
            }
            composeRule.waitForIdle()

            // Verify 4 top Inventory sections + Floating Support strictly in CODE BASE
            composeRule.onNodeWithTag("inventory_fullscreen").assertIsDisplayed()
            composeRule.onNodeWithTag("codebase_floating_support_btn").assertIsDisplayed()

            // Open GPT menu drawer in Inventory to access subtabs
            composeRule.onNodeWithTag("inventory_gpt_menu_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("codebase_subtab_code_editor").assertIsDisplayed()
            composeRule.onNodeWithTag("codebase_subtab_preview").assertIsDisplayed()
            composeRule.onNodeWithTag("codebase_subtab_ai_lab").assertIsDisplayed()
            composeRule.onNodeWithTag("codebase_subtab_support").assertIsDisplayed()

            // Switch to AI LAB subtab
            composeRule.onNodeWithTag("codebase_subtab_ai_lab").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("CODE BASE AI LAB (10 Core + 7 Control Tools)").assertIsDisplayed()

            // Switch to LAB -> Floating Support disappears; subtabs for 21 tools, Ethical Hacking, Lab Sandbox exist
            composeRule.onNodeWithTag("inventory_gpt_menu_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("inventory_tab_lab").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("codebase_floating_support_btn").assertDoesNotExist()

            composeRule.onNodeWithTag("inventory_gpt_menu_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("lab_subtab_ai_tools").assertIsDisplayed()
            composeRule.onNodeWithTag("lab_subtab_ethical_hacking").assertIsDisplayed()
            composeRule.onNodeWithTag("lab_subtab_lab_sandbox").assertIsDisplayed()

            composeRule.onNodeWithTag("lab_subtab_ai_tools").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("All (21)").assertIsDisplayed()
            composeRule.onNodeWithTag("lab_21_tool_1").assertIsDisplayed()

            // Switch to TEST -> Test Suites & Separate Test Sandbox visible, Floating Support hidden
            composeRule.onNodeWithTag("inventory_gpt_menu_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("inventory_tab_test").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("codebase_floating_support_btn").assertDoesNotExist()

            composeRule.onNodeWithTag("inventory_gpt_menu_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("test_subtab_test_suites").assertIsDisplayed()
            composeRule.onNodeWithTag("test_subtab_test_sandbox").assertIsDisplayed()
            composeRule.onNodeWithTag("test_subtab_test_suites").performClick()
            composeRule.waitForIdle()

            // Switch to APPS -> Verified Apps, Live Project Map, Self-Dev visible
            composeRule.onNodeWithTag("inventory_gpt_menu_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("inventory_tab_apps").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("codebase_floating_support_btn").assertDoesNotExist()

            composeRule.onNodeWithTag("inventory_gpt_menu_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("apps_subtab_verified_apps").assertIsDisplayed()
            composeRule.onNodeWithTag("apps_subtab_project_map").assertIsDisplayed()
            composeRule.onNodeWithTag("apps_subtab_self_dev").assertIsDisplayed()
        } finally {
            speech.release()
        }
    }
}
