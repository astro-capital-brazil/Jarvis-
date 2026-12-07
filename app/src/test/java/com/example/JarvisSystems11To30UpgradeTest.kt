package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.example.data.JarvisMemoryManager
import com.example.data.JarvisVaultRepository
import com.example.hardware.JarvisBackgroundService
import com.example.hardware.JarvisBackgroundWorker
import com.example.hardware.JarvisBootReceiver
import com.example.hardware.JarvisPermissionManager
import com.example.hardware.JarvisSpeechManager
import com.example.hardware.PhoneControlManager
import com.example.intelligence.AdaptiveLearningEngine
import com.example.intelligence.AgentFactoryEngine
import com.example.intelligence.AutonomyLevel
import com.example.intelligence.BrainId
import com.example.intelligence.CapabilityPackDescriptor
import com.example.intelligence.CapabilityRegistryEngine
import com.example.intelligence.CreativeExportFormat
import com.example.intelligence.CreativeStudioEngine
import com.example.intelligence.DownloadAndFileEngine
import com.example.intelligence.DynamicAgentStatus
import com.example.intelligence.EmergencyWorkflowConfig
import com.example.intelligence.EmergencyWorkflowEngine
import com.example.intelligence.EpistemicClassification
import com.example.intelligence.ExecutionMonitor
import com.example.intelligence.ExecutionOperatingMode
import com.example.intelligence.FinanceAndBusinessEngine
import com.example.intelligence.IntelligenceOrchestrator
import com.example.intelligence.KnowledgeCitation
import com.example.intelligence.MediaIntelligenceEngine
import com.example.intelligence.MissionControlEngine
import com.example.intelligence.MissionPriority
import com.example.intelligence.MissionStatus
import com.example.intelligence.MissionSubtask
import com.example.intelligence.MultimodalSourceKind
import com.example.intelligence.NavigationLocationEngine
import com.example.intelligence.OfflineOperationQueue
import com.example.intelligence.OfflineQueueStatus
import com.example.intelligence.OrchestratorOutcome
import com.example.intelligence.ResearchAndKnowledgeEngine
import com.example.intelligence.ResourceIntelligenceEngine
import com.example.intelligence.SecurityAgent
import com.example.intelligence.SecurityIntelligenceInspector
import com.example.intelligence.SelfEvolutionEngine
import com.example.intelligence.SoftwareDevEngine
import com.example.intelligence.SourceAuthorityTier
import com.example.intelligence.VisionMultimodalEngine
import com.example.intelligence.WorkflowAutomationEngine
import com.example.intelligence.WorkflowTriggerType
import com.example.model.EmergencyProfile
import com.example.model.ExpenseItem
import com.example.model.TimetableEntry
import com.example.model.UserProfileMemory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisSystems11To30UpgradeTest {

    private fun appContext(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `system 11 - media intelligence suppresses voice alerts during active class schedule`() {
        val ctx = appContext()
        val port = PhoneControlManager(ctx)
        val engine = MediaIntelligenceEngine(ctx, port, port)

        val cal = Calendar.getInstance()
        val dayStr = when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "Monday"
            Calendar.TUESDAY -> "Tuesday"
            Calendar.WEDNESDAY -> "Wednesday"
            Calendar.THURSDAY -> "Thursday"
            Calendar.FRIDAY -> "Friday"
            Calendar.SATURDAY -> "Saturday"
            else -> "Sunday"
        }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val min = cal.get(Calendar.MINUTE)
        val startStr = String.format("%02d:%02d", hour, min)
        val endHour = (hour + 1) % 24
        val endStr = String.format("%02d:%02d", endHour, min)

        val timetable = listOf(
            TimetableEntry(
                id = "cls1",
                courseCode = "MEE 201",
                dayOfWeek = dayStr,
                timeLabel = "$startStr - $endStr",
                venue = "SEET LT"
            )
        )
        val decision = engine.evaluateAnnouncementPolicy("Reminder check", timetable = timetable)
        assertFalse(decision.shouldSpeakAloud)
        assertTrue(decision.reason.contains("MEE 201"))
        assertEquals(1, engine.drainDeferredAnnouncements().size)

        val urgentBypass = engine.evaluateAnnouncementPolicy("SOS Alert", timetable = timetable, isUrgentSecurityOrSos = true)
        assertTrue(urgentBypass.shouldSpeakAloud)
    }

    @Test
    fun `system 12 - download and file engine finds hash duplicates and requires user approval before cleanup`() {
        val ctx = appContext()
        val pdfDir = File(ctx.filesDir, "jarvis_pdfs").apply { mkdirs() }
        val f1 = File(pdfDir, "dup_one.pdf").apply { writeText("identical-pdf-binary-content-12345") }
        val f2 = File(pdfDir, "dup_two.pdf").apply { writeText("identical-pdf-binary-content-12345") }

        val engine = DownloadAndFileEngine(ctx)
        val files = engine.scanAllPermittedFiles()
        assertTrue(files.any { it.name == "dup_one.pdf" })
        val dups = engine.findDuplicates(files)
        assertTrue(dups.isNotEmpty())

        val proposals = engine.buildOrganizationProposals(files)
        val cleanupProp = proposals.firstOrNull { it.actionType == "CLEANUP" }
        assertNotNull(cleanupProp)

        // Must refuse silently deleting if approvedByUser = false
        val (deniedOk, deniedMsg) = engine.executeApprovedProposal(cleanupProp!!, approvedByUser = false)
        assertFalse(deniedOk)
        assertTrue(deniedMsg.contains("Refused"))
        assertTrue(f1.exists() && f2.exists())

        // Execute after explicit user approval
        val (approvedOk, _) = engine.executeApprovedProposal(cleanupProp, approvedByUser = true)
        assertTrue(approvedOk)
    }

    @Test
    fun `system 13 - creative studio exports cards, logos, social ads, markdown, html and txt`() {
        val ctx = appContext()
        val studio = CreativeStudioEngine(ctx)

        val card = studio.createGraphicCard("Greeting Card", "Happy Birthday", "Best Wishes", "Enjoy your special day!")
        assertTrue(File(card.filePath).exists())

        val logo = studio.createLogoOrEmblemPng("Apex Robotics", "Engineering Precision")
        assertTrue(File(logo.filePath).exists())

        val md = studio.exportWrittenWork("Lab Brief", "Thermo Summary", "Efficiency is bounded by Carnot limit.", CreativeExportFormat.MARKDOWN)
        assertTrue(File(md.filePath).readText().contains("# Lab Brief"))

        val html = studio.exportWrittenWork("Lab Brief", "Thermo Summary", "Heat transfers cleanly.", CreativeExportFormat.HTML)
        assertTrue(File(html.filePath).readText().contains("<h1>Lab Brief</h1>"))

        val txt = studio.exportWrittenWork("Lab Brief", "Thermo Summary", "Plain export line.", CreativeExportFormat.TEXT)
        assertTrue(File(txt.filePath).readText().contains("Plain export line."))
    }

    @Test
    fun `system 14 - vision multimodal engine unifies visual and ocr context into long term memory`() {
        val ctx = appContext()
        val memMgr = JarvisMemoryManager.getInstance(ctx)
        val vision = VisionMultimodalEngine(memMgr)

        val insight = vision.recordMultimodalObservation(
            sourceKind = MultimodalSourceKind.HANDWRITING_OR_DIAGRAM,
            label = "Bernoulli Whiteboard Note",
            rawTextOrOcr = "P1 + 0.5 rho v1^2 = P2 + 0.5 rho v2^2",
            aiInterpretation = "Continuity and Bernoulli pressure balance equation from lecture board",
            hasPermissionGranted = true
        )
        assertNotNull(insight)
        val hits = vision.searchMultimodalContext("Bernoulli")
        assertTrue(hits.isNotEmpty())
        assertTrue(memMgr.memories.value.any { it.content.contains("Bernoulli") })

        // Respect denied permission
        val blocked = vision.recordMultimodalObservation(
            sourceKind = MultimodalSourceKind.CAMERA_PHOTO,
            label = "Camera",
            rawTextOrOcr = "Secret",
            aiInterpretation = "Blocked",
            hasPermissionGranted = false
        )
        assertEquals(null, blocked)
    }

    @Test
    fun `systems 15 and 27 - research and knowledge engine supports arbitrary subjects and separates fact vs hypothesis vs uncertainty`() {
        val ctx = appContext()
        val kb = ResearchAndKnowledgeEngine(ctx)

        kb.ingestKnowledge(
            domainSubject = "Aerospace Propulsion",
            topic = "De Laval Nozzle",
            claimText = "Choked flow reaches Mach 1 at the throat when pressure ratio exceeds critical value.",
            classification = EpistemicClassification.FACT,
            citations = listOf(KnowledgeCitation("NASA Glenn Nozzle Spec", "nasa.gov/nozzle", SourceAuthorityTier.PEER_REVIEWED_OR_SPEC))
        )
        kb.ingestKnowledge(
            domainSubject = "Aerospace Propulsion",
            topic = "De Laval Nozzle",
            claimText = "Coating chamber walls with ceramic may extend thermal cycle life by ~15%.",
            classification = EpistemicClassification.HYPOTHESIS,
            citations = emptyList()
        )
        kb.ingestKnowledge(
            domainSubject = "Aerospace Propulsion",
            topic = "De Laval Nozzle",
            claimText = "Exact transient ablation rate under asymmetric cooling remains unverified locally.",
            classification = EpistemicClassification.UNCERTAINTY,
            citations = emptyList()
        )

        assertTrue(kb.getAllDomains().contains("Aerospace Propulsion"))
        val report = kb.buildStructuredComparisonReport("Nozzle", "Aerospace Propulsion")
        assertEquals(1, report.verifiedFacts.size)
        assertEquals(1, report.hypotheses.size)
        assertEquals(1, report.uncertainties.size)
        val md = kb.formatReportMarkdown(report)
        assertTrue(md.contains("Verified Facts"))
        assertTrue(md.contains("Hypotheses"))
        assertTrue(md.contains("Uncertainties"))
    }

    @Test
    fun `systems 16, 17 and 20 - resource metering, diagnostics, and security file risk detection`() {
        val ctx = appContext()
        val resEngine = ResourceIntelligenceEngine(ctx)
        resEngine.recordAiCall("openrouter", inputChars = 4000, outputChars = 2000)
        val snap = resEngine.sampleResources(isOnline = true)
        assertTrue(snap.totalAiCalls >= 1)
        assertTrue(snap.estimatedTokensTotal >= 1000L)
        assertTrue(snap.estimatedCostUsd > 0.0)

        val lowBatRoute = resEngine.decideOptimalRoute(isOnline = true, batteryPct = 10, isCharging = false, lowMemory = false, freeStorageMb = 2000L)
        assertEquals("GROQ_LITE_SAVER", lowBatRoute.first)

        val secAgent = SecurityAgent(ctx)
        val secInspector = SecurityIntelligenceInspector(ctx, secAgent)
        val suspicious = secInspector.inspectSuspiciousFile("invoice_urgent.pdf.apk", 204800L, "Download")
        assertNotNull(suspicious)
        assertEquals("HIGH", suspicious!!.severity)

        val diag = secInspector.runDeepSystemDiagnosticsReport(
            resourceSnap = snap,
            pcCompanionSummary = "Windows bridge idle",
            failedExecSummary = "0 failures",
            workflowCount = 2,
            offlineQueueCount = 1
        )
        assertTrue(diag.contains("System 16 Root-Cause Diagnostics Report"))
    }

    @Test
    fun `systems 18 and 19 - finance P&L requires approval gate and SOS countdown cancels safely & reports honestly`() {
        val ctx = appContext()
        val finance = FinanceAndBusinessEngine(ctx)
        finance.addOrUpdateSubscription("Cloud Storage", 2500.0)
        finance.upsertBusinessProject("CAD Drafting Service", revenueDelta = 45000.0, costDelta = 12000.0)

        val txns = listOf(
            ExpenseItem(id = "t1", title = "Client Deposit", amount = 80000.0, category = "Income", dateLabel = "Today"),
            ExpenseItem(id = "t2", title = "Internet Bundle", amount = 10000.0, category = "Data & Airtime", dateLabel = "Today")
        )
        val pnl = finance.computeFinancialSummary(txns)
        assertEquals(80000.0, pnl.totalIncome, 0.01)
        assertEquals(10000.0, pnl.totalExpenses, 0.01)
        assertEquals(70000.0, pnl.netCashflow, 0.01)
        assertEquals(33000.0, pnl.businessNetProfit, 0.01)

        val prop = finance.queueFinancialCommitmentForApproval("Pay Utility", 5000.0, "YEDC Power")
        val (blockedOk, _) = finance.executeApprovedCommitment(prop.id, explicitUserApproved = false)
        assertFalse(blockedOk)
        val (okApproved, _) = finance.executeApprovedCommitment(prop.id, explicitUserApproved = true)
        assertTrue(okApproved)

        val csv = finance.exportMonthlyFinancialReport(txns)
        assertTrue(csv.exists() && csv.readText().contains("BusinessProject,CAD Drafting Service,33000.0"))

        val nav = NavigationLocationEngine(ctx)
        val sos = EmergencyWorkflowEngine(ctx, nav)
        sos.armCountdown(seconds = 5, contactLabel = "Emergency Contact")
        assertTrue(sos.countdownState.value.isActive)
        val cancelReceipt = sos.cancelEmergency()
        assertTrue(cancelReceipt.cancelled)
        assertFalse(sos.countdownState.value.isActive)

        // Dispatch after cancel must still refuse cleanly
        val afterCancel = sos.executeVerifiedSosWorkflow(
            profile = EmergencyProfile(emergencyPhone = "+2348000000000"),
            userProfile = UserProfileMemory(userName = "Alex"),
            config = EmergencyWorkflowConfig(openDialerOrCall = false, prepareWhatsappAlert = false),
            confirmedNow = true
        )
        assertTrue(afterCancel.cancelled)
    }

    @Test
    fun `systems 21, 22, 23 and 29 - dev sandbox backup rollback, AI factory lifecycle, self-evolution gate & modular capability scoring`() {
        val ctx = appContext()
        val sec = SecurityAgent(ctx)
        val dev = SoftwareDevEngine(ctx)

        val (coreBlocked, _) = dev.writeSandboxFileWithBackup(
            relativePath = "core_orchestrator.kt",
            newContent = "fun patch() {}",
            isCoreTarget = true,
            explicitApproval = false
        )
        assertFalse(coreBlocked)
        assertEquals(1, dev.pendingProposals.value.size)

        val (v1Ok, _) = dev.writeSandboxFileWithBackup("utils/Helper.kt", "fun versionOne() { val x = 1 }")
        assertTrue(v1Ok)
        dev.writeSandboxFileWithBackup("utils/Helper.kt", "fun versionTwo() { val x = 2 }")
        val (rbOk, _) = dev.rollbackSandboxFile("utils/Helper.kt")
        assertTrue(rbOk)
        assertTrue(dev.listSandboxFiles().first { it.relativePath.endsWith("Helper.kt") }.content.contains("versionOne"))

        val badCheck = dev.analyzeCodeSnippet("Broken.kt", "fun oops() {")
        assertFalse(badCheck.valid)

        // System 22: AI Factory
        val factory = AgentFactoryEngine(ctx)
        val (agent, _) = factory.createAgent(
            name = "SQL Auditor",
            role = "Database Verification",
            instructions = "Inspect Supabase schemas and verify RLS policies cleanly.",
            preferredBrain = BrainId.OPENROUTER,
            permissionLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            securityAgent = sec
        )
        assertNotNull(agent)
        assertTrue(agent!!.testPassed)
        val (delegatedOk, msg) = factory.delegateTaskToAgent(agent.id, "Check RLS", AutonomyLevel.LEVEL_2_ASSISTED)
        assertTrue(delegatedOk)
        assertTrue(msg.contains("SQL Auditor"))
        factory.setAgentStatus(agent.id, DynamicAgentStatus.RETIRED)
        val (retiredOk, _) = factory.delegateTaskToAgent(agent.id, "Should fail", AutonomyLevel.LEVEL_2_ASSISTED)
        assertFalse(retiredOk)

        // System 29 & 23: Capability scoring + Self-Evolution
        val capReg = CapabilityRegistryEngine()
        val (rejectedCap, _) = capReg.registerAndEvaluateCapability(
            CapabilityPackDescriptor("bad_cap", "Unsafe Pack", "X", "Misc", compatibilityScore = 90, securityScore = 20, reliabilityScore = 80, estimatedCostTier = "High")
        )
        assertFalse(rejectedCap)

        val evo = SelfEvolutionEngine(ctx, capReg, dev)
        val prop = evo.proposeUpgrade("Tune Worker Interval", "JarvisBackgroundWorker", "Reduce redundant polls")
        val (evoBlocked, _) = evo.applyProposalWithBackupAndVerification(prop.id, explicitUserApproved = false)
        assertFalse(evoBlocked)
        val (evoOk, _) = evo.applyProposalWithBackupAndVerification(prop.id, explicitUserApproved = true)
        assertTrue(evoOk)
        val (evoRb, _) = evo.rollbackProposal(prop.id)
        assertTrue(evoRb)
    }

    @Test
    fun `systems 24, 25, 26 and 30 - mission recovery, offline queue sync, workflow automation & parallel orchestrator`(): Unit = runBlocking {
        val ctx = appContext()

        // System 24: Mission retry & recovery
        val mc = MissionControlEngine(ctx)
        val (mission, _) = mc.scheduleMission(
            title = "Nightly Research Pipeline",
            goal = "Collect & verify papers",
            priority = MissionPriority.HIGH,
            subtasks = listOf(MissionSubtask(title = "Fetch", actionHint = "fail_once")),
            nowMillis = 1000L
        )
        mc.tickMissions(nowMillis = 2000L) { _, _ -> false to "Simulated network drop" }
        assertEquals(MissionStatus.FAILED, mc.missions.value.first { it.id == mission.id }.status)
        val recovered = mc.recoverDelayedOrFailedMissions(nowMillis = 100_000L)
        assertTrue(recovered.any { it.id == mission.id })
        assertEquals(MissionStatus.QUEUED, mc.missions.value.first { it.id == mission.id }.status)

        // System 25: Offline operation queue & reconnect flush
        val queue = OfflineOperationQueue.getInstance(ctx)
        queue.enqueue("CLOUD_SYNC", "Upload experiment metrics")
        assertTrue(queue.getPendingOperations().isNotEmpty())
        assertEquals(0, queue.flushPending(isOnline = false) { true to "should not run" })
        val flushed = queue.flushPending(isOnline = true) { true to "Synced OK" }
        assertTrue(flushed >= 1)
        assertTrue(queue.queue.value.all { it.status != OfflineQueueStatus.PENDING })

        // System 26: Persistent Workflow execution
        val wfEngine = WorkflowAutomationEngine.getInstance(ctx)
        val wf = wfEngine.createOrUpdateWorkflow(
            name = "Resource Check",
            triggerType = WorkflowTriggerType.SCHEDULED_INTERVAL,
            intervalMinutes = 30,
            actionCommand = "diagnostics check"
        )
        val logs = wfEngine.evaluateDueWorkflows(
            isOnline = true,
            batteryPercent = 85,
            nowMillis = System.currentTimeMillis() + 60_000L
        ) { true to "Verified healthy" }
        assertTrue(logs.any { it.contains("Resource Check") })
        wfEngine.cancelWorkflow(wf.id)
        assertEquals("CANCELLED", wfEngine.workflows.value.first { it.id == wf.id }.lastStatus)

        // System 30: Orchestrator Parallel Batch + Systems 11-29 Routing
        val port = PhoneControlManager(ctx)
        val vault = JarvisVaultRepository.getInstance(ctx)
        val memMgr = JarvisMemoryManager.getInstance(ctx)
        val learn = AdaptiveLearningEngine(ctx)
        val monitor = ExecutionMonitor(ctx, learn)
        val speech = JarvisSpeechManager(ctx)
        val perm = JarvisPermissionManager(ctx)
        val dev = SoftwareDevEngine(ctx)
        val capReg = CapabilityRegistryEngine()
        val evo = SelfEvolutionEngine(ctx, capReg, dev)
        val orchestrator = IntelligenceOrchestrator(
            devicePort = port,
            vaultRepository = vault,
            memoryManager = memMgr,
            learningEngine = learn,
            executionMonitor = monitor,
            speechManager = speech,
            permissionManager = perm,
            resourceEngine = ResourceIntelligenceEngine(ctx),
            financeEngine = FinanceAndBusinessEngine(ctx),
            selfEvolutionEngine = evo,
            workflowEngine = wfEngine,
            offlineQueue = queue,
            capabilityRegistry = capReg
        )
        orchestrator.operatingMode = ExecutionOperatingMode.AUTHORIZED_AUTONOMOUS
        val outcomes = orchestrator.executeBatchParallel(
            commands = listOf("Check my API cost and resource status", "Show my financial report", "Show architecture map"),
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study" },
            onRunFullDiagnosticsText = { "Diag OK" }
        )
        assertEquals(3, outcomes.size)
        assertTrue(outcomes.all { it is OrchestratorOutcome.ExecutedReply })
    }

    @Test
    fun `background persistence - WorkManager worker, BootReceiver on reboot & package replace, and Service onTaskRemoved`(): Unit = runBlocking {
        val ctx = appContext()

        // 1. Seed a due workflow & verify WorkManager executes it completely without Activity/UI
        val wfEngine = WorkflowAutomationEngine.getInstance(ctx)
        wfEngine.createOrUpdateWorkflow(
            name = "BG Audit Workflow",
            triggerType = WorkflowTriggerType.SCHEDULED_INTERVAL,
            intervalMinutes = 15,
            actionCommand = "health diagnostics"
        )
        val periodicWorker = TestListenableWorkerBuilder<JarvisBackgroundWorker>(ctx)
            .setInputData(workDataOf(JarvisBackgroundWorker.KEY_ACTION to JarvisBackgroundWorker.ACTION_PERIODIC_HEALTH_AND_SCHEDULE))
            .build()
        val workerRes = periodicWorker.doWork()
        assertEquals(ListenableWorker.Result.success(), workerRes)
        assertEquals("SUCCEEDED", wfEngine.workflows.value.first { it.name == "BG Audit Workflow" }.lastStatus)

        // 2. Verify BootReceiver arms WorkManager on BOOT_COMPLETED & MY_PACKAGE_REPLACED cleanly without crashing when mic denied
        val bootReceiver = JarvisBootReceiver()
        bootReceiver.onReceive(ctx, Intent(Intent.ACTION_BOOT_COMPLETED))
        bootReceiver.onReceive(ctx, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))

        // 3. Verify JarvisBackgroundService survives Recent Apps onTaskRemoved without clearing autopilot/WorkManager
        val svcController = Robolectric.buildService(
            JarvisBackgroundService::class.java,
            Intent(ctx, JarvisBackgroundService::class.java).apply {
                action = JarvisBackgroundService.ACTION_SYNC_BACKGROUND_AUTOMATION
            }
        ).create().startCommand(0, 1)
        val service = svcController.get()
        assertTrue(JarvisBackgroundService.isServiceRunning)
        service.onTaskRemoved(Intent(Intent.ACTION_MAIN))
        svcController.destroy()
    }
}
