package com.example

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.example.data.JarvisMemoryManager
import com.example.data.JarvisVaultRepository
import com.example.hardware.JarvisBackgroundWorker
import com.example.hardware.JarvisNotificationListenerService
import com.example.hardware.JarvisPermissionManager
import com.example.hardware.PhoneControlManager
import com.example.intelligence.AdaptiveLearningEngine
import com.example.intelligence.AndroidAppCapabilityRegistry
import com.example.intelligence.AutonomyLevel
import com.example.intelligence.CapabilityRegistryEngine
import com.example.intelligence.CreativeExportFormat
import com.example.intelligence.CreativeStudioEngine
import com.example.intelligence.DownloadAndFileEngine
import com.example.intelligence.EpistemicClassification
import com.example.intelligence.ExecutionMonitor
import com.example.intelligence.GoogleServicesBridge
import com.example.intelligence.GoogleWorkspaceApiAdapter
import com.example.intelligence.IntegrationCandidate
import com.example.intelligence.IntegrationMethod
import com.example.intelligence.IntelligenceOrchestrator
import com.example.intelligence.JarvisPlugin
import com.example.intelligence.JarvisPluginManager
import com.example.intelligence.KnowledgeCitation
import com.example.intelligence.LocalCalendarEventSummary
import com.example.intelligence.NavigationLocationEngine
import com.example.intelligence.OrchestratorOutcome
import com.example.intelligence.PluginDomain
import com.example.intelligence.PluginExecutionOutcome
import com.example.intelligence.PluginHealthState
import com.example.intelligence.PluginRequest
import com.example.intelligence.ResearchAndKnowledgeEngine
import com.example.intelligence.SecurityAgent
import com.example.intelligence.SourceAuthorityTier
import com.example.intelligence.UniversalAppInteractionEngine
import com.example.intelligence.WorkspaceDriveFileSummary
import com.example.intelligence.WorkspaceMessageSummary
import com.example.intelligence.WorkflowAutomationEngine
import com.example.intelligence.WorkflowTriggerType
import com.example.model.TimetableEntry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisUniversalPluginSystemTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        JarvisNotificationListenerService.clearBufferForTests()
    }

    private fun registerLauncherActivity(packageName: String, label: String, activityName: String = "$packageName.MainActivity") {
        val shadowPm = shadowOf(context.packageManager)
        val appInfo = ApplicationInfo().apply {
            this.packageName = packageName
            this.name = label
            this.nonLocalizedLabel = label
        }
        val pkgInfo = PackageInfo().apply {
            this.packageName = packageName
            this.versionName = "1.0"
            this.applicationInfo = appInfo
        }
        shadowPm.installPackage(pkgInfo)
        val comp = ComponentName(packageName, activityName)
        val actInfo = ActivityInfo().apply {
            this.packageName = packageName
            this.name = activityName
            this.applicationInfo = appInfo
            this.nonLocalizedLabel = label
            this.exported = true
        }
        shadowPm.addOrUpdateActivity(actInfo)
        shadowPm.addIntentFilterForActivity(
            comp,
            IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        )
        shadowPm.addResolveInfoForIntent(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            ResolveInfo().apply {
                activityInfo = actInfo
                nonLocalizedLabel = label
            }
        )
    }

    private fun buildTestOrchestrator(
        googleBridgeOverride: GoogleServicesBridge? = null,
        capabilityRegistry: CapabilityRegistryEngine = CapabilityRegistryEngine()
    ): IntelligenceOrchestrator {
        val port = PhoneControlManager(context)
        val vault = JarvisVaultRepository.getInstance(context)
        val mem = JarvisMemoryManager.getInstance(context)
        val learning = AdaptiveLearningEngine(context)
        val monitor = ExecutionMonitor(context, learning)
        val perms = JarvisPermissionManager(context)
        val sec = SecurityAgent(context)
        val fileEngine = DownloadAndFileEngine(context)
        val creativeEngine = CreativeStudioEngine(context)
        val researchEngine = ResearchAndKnowledgeEngine(context)
        val navEngine = NavigationLocationEngine(context)
        val registry = AndroidAppCapabilityRegistry.getInstance(context)
        val bridge = googleBridgeOverride ?: GoogleServicesBridge(context, perms, registry)
        val universal = UniversalAppInteractionEngine(
            context = context,
            appRegistry = registry,
            devicePort = port,
            permissionManager = perms,
            securityAgent = sec,
            fileEngine = fileEngine,
            googleServicesBridge = bridge
        )
        return IntelligenceOrchestrator(
            devicePort = port,
            vaultRepository = vault,
            memoryManager = mem,
            learningEngine = learning,
            executionMonitor = monitor,
            permissionManager = perms,
            securityAgent = sec,
            navigationEngine = navEngine,
            fileEngine = fileEngine,
            creativeEngine = creativeEngine,
            researchKnowledgeEngine = researchEngine,
            capabilityRegistry = capabilityRegistry,
            appRegistry = registry,
            universalInteractionEngine = universal,
            googleServicesBridge = bridge
        )
    }

    @Test
    fun `plugin manager handles registration conflict guard, version upgrade, and failure health diagnostics`() {
        val capRegistry = CapabilityRegistryEngine()
        val manager = JarvisPluginManager(SecurityAgent(context), capRegistry)

        fun makePlugin(id: String, ver: Int, cap: String, shouldSucceed: Boolean): JarvisPlugin = object : JarvisPlugin {
            override val pluginId = id
            override val displayName = "Weather Plugin"
            override val version = ver
            override val domain = PluginDomain.DEVICE_SYSTEM
            override val capabilityKeys = setOf(cap)
            override val supportedMethods = setOf(IntegrationMethod.DIRECT_API)
            override fun matchScore(request: PluginRequest) = if (request.lowerText.contains("custom weather")) 95 else 0
            override fun evaluateMethodCandidates(request: PluginRequest) = listOf(
                IntegrationCandidate(IntegrationMethod.DIRECT_API, "Custom Weather API", isAvailable = true)
            )
            override fun executeSync(request: PluginRequest) = PluginExecutionOutcome(
                handled = true,
                success = shouldSucceed,
                userReply = if (shouldSucceed) "Weather brief v$ver ready." else "Endpoint unreachable.",
                blockedReason = if (shouldSucceed) null else "Timeout"
            )
        }

        val v1 = makePlugin("plugin_custom_weather", 1, "custom.weather.read", shouldSucceed = true)
        val firstReg = manager.registerPlugin(v1)
        assertTrue(firstReg.accepted)
        assertFalse(firstReg.upgraded)

        // Different plugin claiming same capability key is rejected
        val conflicting = makePlugin("plugin_duplicate_weather", 1, "custom.weather.read", shouldSucceed = true)
        val conflictRes = manager.registerPlugin(conflicting)
        assertFalse(conflictRes.accepted)
        assertEquals("plugin_custom_weather", conflictRes.conflictPluginId)

        // Version 2 of same pluginId upgrades seamlessly and fails 3 times -> DEGRADED health state
        val v2Failing = makePlugin("plugin_custom_weather", 2, "custom.weather.read", shouldSucceed = false)
        val upgradeRes = manager.registerPlugin(v2Failing)
        assertTrue(upgradeRes.accepted)
        assertTrue(upgradeRes.upgraded)
        assertEquals(2, manager.findPluginById("plugin_custom_weather")?.version)

        repeat(3) {
            manager.executeBestPluginSync(PluginRequest("custom weather", "custom weather"))
        }
        val report = manager.inspectPluginHealth().first { it.pluginId == "plugin_custom_weather" }
        assertEquals(PluginHealthState.DEGRADED, report.healthState)
        assertEquals(3, report.consecutiveFailures)
        assertEquals("Timeout", report.lastError)

        // Disable plugin cleanly prevents automatic matching
        assertTrue(manager.setPluginEnabled("plugin_custom_weather", false))
        assertTrue(manager.selectCandidatePlugins(PluginRequest("custom weather", "custom weather")).isEmpty())
    }

    @Test
    fun `email plugin selects Method A when OAuth authorized and falls back cleanly to Method B notifications otherwise`() = runBlocking {
        // 1. Default unconfigured Workspace OAuth -> falls back to Method B captured Gmail notifications
        val orchestrator = buildTestOrchestrator()
        JarvisNotificationListenerService.recordIncomingForTesting(
            appName = "Gmail",
            sender = "Alex Rivera",
            body = "Friday design review moved to 10:30 AM in Studio B. Bring the prototype slides.",
            isEmail = true
        )

        val outcome = orchestrator.processCommandAsync(
            rawInput = "Find the last email from Alex and summarize it",
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study" },
            onRunFullDiagnosticsText = { "Diag" }
        )
        assertTrue(outcome is OrchestratorOutcome.ExecutedReply)
        val reply = (outcome as OrchestratorOutcome.ExecutedReply).replyText
        assertTrue("Expected Alex email summary, got: $reply", reply.contains("Alex", ignoreCase = true) && reply.contains("10:30 AM", ignoreCase = true))
        // Must not narrate internal mechanics
        assertFalse(reply.contains("RemoteInput", ignoreCase = true))
        assertFalse(reply.contains("opening gmail", ignoreCase = true))
        assertFalse(reply.contains("Method B", ignoreCase = true))

        // 2. When future Workspace OAuth adapter is authorized -> Method A takes priority seamlessly
        val perms = JarvisPermissionManager(context)
        val registry = AndroidAppCapabilityRegistry.getInstance(context)
        val authBridge = GoogleServicesBridge(
            context = context,
            permissionManager = perms,
            appRegistry = registry,
            workspaceAdapter = object : GoogleWorkspaceApiAdapter {
                override fun isAuthorizedFor(scope: String) = scope == "gmail.readonly"
                override suspend fun fetchRecentGmailMessages(query: String, limit: Int) = listOf(
                    WorkspaceMessageSummary(
                        sender = "Alex Rivera",
                        subject = "Lab Budget Approval",
                        snippet = "The grant request for solar inverters was approved this morning.",
                        receivedAtMillis = System.currentTimeMillis()
                    )
                )
                override suspend fun listDriveFiles(query: String, limit: Int) = emptyList<WorkspaceDriveFileSummary>()
                override suspend fun fetchCalendarEvents(limit: Int) = emptyList<LocalCalendarEventSummary>()
            }
        )
        val authOrch = buildTestOrchestrator(googleBridgeOverride = authBridge)
        val apiOutcome = authOrch.processCommandAsync(
            rawInput = "Find the last email from Alex and summarize it",
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study" },
            onRunFullDiagnosticsText = { "Diag" }
        ) as OrchestratorOutcome.ExecutedReply
        assertTrue(apiOutcome.replyText.contains("Lab Budget Approval", ignoreCase = true))
        assertTrue(apiOutcome.replyText.contains("solar inverters", ignoreCase = true))
    }

    @Test
    fun `multi-plugin research to PDF and Markdown creation produces real verifiable files with offline fallback`() = runBlocking {
        val orchestrator = buildTestOrchestrator()
        val researchEngine = orchestrator.researchKnowledgeEngine!!
        researchEngine.ingestKnowledge(
            domainSubject = "Renewable Energy",
            topic = "Solar Microgrids",
            claimText = "DC-coupled solar microgrids reduce inverter conversion losses by up to 12% in rural mini-grids.",
            classification = EpistemicClassification.FACT,
            citations = listOf(KnowledgeCitation("IEEE Microgrid Standard", "https://ieee.org/microgrids", SourceAuthorityTier.PEER_REVIEWED_OR_SPEC))
        )

        val pdfRes = orchestrator.resolvedCoordinator.tryCoordinateSync(
            "Research Solar Microgrids and create a PDF",
            AutonomyLevel.LEVEL_2_ASSISTED
        )
        assertTrue(pdfRes is OrchestratorOutcome.ExecutedReply)
        val pdfReply = (pdfRes as OrchestratorOutcome.ExecutedReply).replyText
        assertTrue("Expected Solar Microgrids in reply: $pdfReply", pdfReply.contains("Solar Microgrids", ignoreCase = true))

        val creations = orchestrator.creativeEngine!!.recentCreations.value
        assertTrue("Expected real created PDF on disk", creations.any {
            it.format == CreativeExportFormat.PDF && File(it.filePath).exists() && File(it.filePath).length() > 100L
        })

        // Also test FilesAndDocumentsPlugin discovering the created PDF and returning its summary
        val findFileOutcome = orchestrator.processCommand(
            rawInput = "Find my latest file and summarize it",
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study" },
            onRunFullDiagnosticsText = { "Diag" }
        ) as OrchestratorOutcome.ExecutedReply
        assertTrue(findFileOutcome.replyText.contains("Found ", ignoreCase = true))
    }

    @Test
    fun `multi-plugin message inspect and inline RemoteInput reply sends cleanly via Method B`() {
        val orchestrator = buildTestOrchestrator()
        val replyPending = PendingIntent.getBroadcast(
            context,
            99,
            Intent("com.example.ACTION_REPLY"),
            PendingIntent.FLAG_IMMUTABLE
        )
        val remoteInput = RemoteInput.Builder("key_text_reply").setLabel("Reply").build()
        JarvisNotificationListenerService.recordIncomingForTesting(
            appName = "WhatsApp",
            sender = "Sarah",
            body = "Are you still coming to the workshop?",
            replyActionIntent = replyPending,
            replyRemoteInputs = listOf(remoteInput)
        )

        val outcome = orchestrator.processCommand(
            rawInput = "Find my WhatsApp message from Sarah and reply saying On my way now",
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study" },
            onRunFullDiagnosticsText = { "Diag" }
        ) as OrchestratorOutcome.ExecutedReply

        assertTrue(outcome.results.any { it.success })
        assertTrue("Expected natural reply about Sarah + message, got: ${outcome.replyText}",
            outcome.replyText.contains("Sarah", ignoreCase = true) && outcome.replyText.contains("On my way now", ignoreCase = true))
        assertFalse(outcome.replyText.contains("RemoteInput", ignoreCase = true))
        assertFalse(outcome.replyText.contains("clicking", ignoreCase = true))
    }

    @Test
    fun `multi-plugin calendar to navigation coordinates event venue into Maps route and handles denied permission honestly`() {
        // 1. Register browser/maps viewer so launchNavigation succeeds cleanly in Robolectric
        val shadowPm = shadowOf(context.packageManager)
        val actInfo = ActivityInfo().apply {
            packageName = "com.android.chrome"
            name = "com.google.android.apps.chrome.Main"
            exported = true
        }
        shadowPm.installPackage(PackageInfo().apply {
            packageName = "com.android.chrome"
            applicationInfo = ApplicationInfo().apply { packageName = "com.android.chrome" }
        })
        shadowPm.addOrUpdateActivity(actInfo)
        shadowPm.addResolveInfoForIntent(
            Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/maps/dir/?api=1&destination=Senate+Building+MAU")),
            ResolveInfo().apply { activityInfo = actInfo }
        )

        val orchestrator = buildTestOrchestrator()
        val vault = JarvisVaultRepository.getInstance(context)
        // Ensure denied READ_CALENDAR + populated timetable tests graceful fallback & multi-plugin chain
        vault.saveTimetableSnapshot(
            listOf(
                TimetableEntry(
                    id = "tt_1",
                    courseCode = "MEE 201",
                    dayOfWeek = "Monday",
                    timeLabel = "8:00 AM",
                    venue = "Senate Building MAU"
                )
            )
        )

        val outcome = orchestrator.processCommand(
            rawInput = "Check my next calendar event and prepare navigation to it",
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study" },
            onRunFullDiagnosticsText = { "Diag" }
        ) as OrchestratorOutcome.ExecutedReply

        assertTrue(outcome.replyText.contains("MEE 201", ignoreCase = true))
        assertTrue(outcome.replyText.contains("Senate Building MAU", ignoreCase = true))
        assertTrue(outcome.results.any { it.toolName == "NAVIGATION_LOCATION" && it.success })

        // 2. When Calendar permission is denied and timetable is empty, respond honestly
        vault.saveTimetableSnapshot(emptyList())
        val deniedOutcome = orchestrator.processCommand(
            rawInput = "Check my next calendar event and prepare navigation to it",
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study" },
            onRunFullDiagnosticsText = { "Diag" }
        ) as OrchestratorOutcome.ExecutedReply
        assertTrue(deniedOutcome.replyText.contains("permission", ignoreCase = true))

        // 3. Verify sensitive financial transfer confirmation gate still triggers cleanly
        registerLauncherActivity("ng.com.opay.wallet", "OPay")
        AndroidAppCapabilityRegistry.getInstance(context).refreshRegistry("plugin_finance_gate")
        val financeGate = orchestrator.processCommand(
            rawInput = "Send 5000 via OPay to John",
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study" },
            onRunFullDiagnosticsText = { "Diag" }
        )
        assertTrue("Expected NeedsConfirmation gate for payment request, got $financeGate", financeGate is OrchestratorOutcome.NeedsConfirmation)
    }

    @Test
    fun `background worker executes workflow command headlessly via unified orchestrator without UI`() = runBlocking {
        registerLauncherActivity("com.whatsapp", "WhatsApp")
        val wfEngine = WorkflowAutomationEngine.getInstance(context)
        val research = ResearchAndKnowledgeEngine(context)
        research.ingestKnowledge(
            domainSubject = "Engineering",
            topic = "Carnot Efficiency",
            claimText = "Carnot efficiency depends strictly on reservoir absolute temperatures TH and TC.",
            classification = EpistemicClassification.FACT,
            citations = listOf(KnowledgeCitation("Thermodynamics Spec", "local://thermo", SourceAuthorityTier.TRUSTED_REFERENCE))
        )
        val wf = wfEngine.createOrUpdateWorkflow(
            name = "Background Brief Workflow",
            triggerType = WorkflowTriggerType.MANUAL_OR_VOICE,
            intervalMinutes = 60,
            actionCommand = "Research Carnot Efficiency and create a markdown report"
        )

        val worker = TestListenableWorkerBuilder<JarvisBackgroundWorker>(context)
            .setInputData(
                workDataOf(
                    JarvisBackgroundWorker.KEY_ACTION to JarvisBackgroundWorker.ACTION_WORKFLOW_EXECUTION,
                    JarvisBackgroundWorker.KEY_WORKFLOW_ID to wf.id
                )
            )
            .build()

        val result = worker.doWork()
        assertEquals(ListenableWorker.Result.success(), result)
        val updated = wfEngine.workflows.value.first { it.id == wf.id }
        assertEquals("SUCCEEDED", updated.lastStatus)
        assertTrue(updated.lastRunLog.contains("Carnot Efficiency", ignoreCase = true))
    }
}
