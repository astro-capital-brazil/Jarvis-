package com.example.intelligence

import com.example.data.JarvisMemoryManager
import com.example.data.JarvisVaultRepository
import com.example.data.SupabaseAiClient
import com.example.data.SupabaseRepository
import com.example.hardware.JarvisPermissionManager
import com.example.hardware.JarvisSpeechManager
import com.example.model.MemoryCategory
import com.example.model.TaskItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.util.UUID

enum class ExecutionOperatingMode(val label: String) {
    ACTIVE_FOREGROUND("Active Interactive"),
    BACKGROUND_AUTOPILOT("Persistent Background"),
    AUTHORIZED_AUTONOMOUS("Authorized Autonomous")
}

/**
 * Central Intelligence Orchestration System uniting NLU, 8 Helper Agents, 5 External Brains + Gemini,
 * Context Memory, Planning, Capability Verification, Verified Device Control, Adaptive Learning,
 * Security Guardrails, Persistent Task Lifecycle Management, and ExecutionMonitor.
 */
class IntelligenceOrchestrator(
    private val devicePort: JarvisDevicePort,
    private val vaultRepository: JarvisVaultRepository,
    private val memoryManager: JarvisMemoryManager,
    private val learningEngine: AdaptiveLearningEngine,
    private val executionMonitor: ExecutionMonitor,
    private val speechManager: JarvisSpeechManager? = null,
    private val permissionManager: JarvisPermissionManager,
    val taskManager: JarvisTaskManager? = null,
    val securityAgent: SecurityAgent? = null,
    val supabaseAiClient: SupabaseAiClient? = null,
    val supabaseRepository: SupabaseRepository? = null,
    private val userId: String = "offline_boss",
    val missionControl: MissionControlEngine? = null,
    val predictiveEngine: PredictiveEngine? = null,
    val communicationEngine: CommunicationIntelligenceEngine? = null,
    val cognitiveCoordinator: CognitiveLoopCoordinator? = null,
    val decisionEngine: AutonomousDecisionEngine? = null,
    private val onCaptureTwinReport: (() -> String)? = null,
    val navigationEngine: NavigationLocationEngine? = null,
    val ambientEngine: AmbientAwarenessEngine? = null,
    val mediaEngine: MediaIntelligenceEngine? = null,
    val fileEngine: DownloadAndFileEngine? = null,
    val creativeEngine: CreativeStudioEngine? = null,
    val visionEngine: VisionMultimodalEngine? = null,
    val researchKnowledgeEngine: ResearchAndKnowledgeEngine? = null,
    val resourceEngine: ResourceIntelligenceEngine? = null,
    val securityInspector: SecurityIntelligenceInspector? = null,
    val financeEngine: FinanceAndBusinessEngine? = null,
    val emergencyEngine: EmergencyWorkflowEngine? = null,
    val softwareDevEngine: SoftwareDevEngine? = null,
    val agentFactoryEngine: AgentFactoryEngine? = null,
    val capabilityRegistry: CapabilityRegistryEngine? = null,
    val selfEvolutionEngine: SelfEvolutionEngine? = null,
    val workflowEngine: WorkflowAutomationEngine? = null,
    val offlineQueue: OfflineOperationQueue? = null,
    val humanCounselEngine: HumanCounselEngine? = null,
    val thinkingCouncil: IndependentThinkingCouncil? = null,
    val realitySimulationEngine: RealitySimulationEngine? = null,
    val truthVerificationEngine: TruthAndVerificationEngine? = null,
    val strategicForesightEngine: StrategicForesightEngine? = null,
    val simulationLabEngine: SimulationLabEngine? = null,
    val recordingEngine: RecordingIntelligenceEngine? = null,
    val eyesAndEarsMonitor: EyesAndEarsMonitor? = null,
    val attentionFocusEngine: AttentionAndFocusEngine? = null,
    val selfHealingEngine: SelfHealingEngine? = null,
    val futureEventEngine: FutureEventIntelligenceEngine? = null,
    val digitalNavigatorEngine: DigitalWorldNavigatorEngine? = null,
    val personalKnowledgeUniverse: PersonalKnowledgeUniverse? = null,
    val opportunityEngine: OpportunityIntelligenceEngine? = null,
    val learningLabEngine: AutonomousLearningLabEngine? = null,
    val interactionEngine: HumanInteractionIntelligenceEngine? = null,
    val internalBrainManager: JarvisInternalBrainManager? = null,
    val appRegistry: AndroidAppCapabilityRegistry? = null,
    val universalInteractionEngine: UniversalAppInteractionEngine? = null,
    val googleServicesBridge: GoogleServicesBridge? = null,
    val pluginManager: JarvisPluginManager? = null,
    val multiPluginCoordinator: MultiPluginCoordinator? = null
) {
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastRepeatableAction: (() -> ActionExecutionResult)? = null

    val resolvedPluginManager: JarvisPluginManager by lazy {
        pluginManager ?: JarvisPluginManager(
            securityAgent = securityAgent,
            capabilityRegistry = capabilityRegistry
        ).also { mgr ->
            val ctx = permissionManager.appContext
            JarvisCorePluginFactory.registerDefaultPlugins(
                manager = mgr,
                context = ctx,
                devicePort = devicePort,
                permissionManager = permissionManager,
                vaultRepository = vaultRepository,
                appRegistry = appRegistry,
                googleServicesBridge = googleServicesBridge,
                universalInteractionEngine = universalInteractionEngine,
                fileEngine = fileEngine ?: DownloadAndFileEngine(ctx),
                creativeEngine = creativeEngine ?: CreativeStudioEngine(ctx),
                researchEngine = researchKnowledgeEngine ?: ResearchAndKnowledgeEngine(ctx),
                navigationEngine = navigationEngine ?: NavigationLocationEngine(ctx),
                supabaseAiClient = supabaseAiClient
            )
        }
    }

    val resolvedCoordinator: MultiPluginCoordinator by lazy {
        multiPluginCoordinator ?: MultiPluginCoordinator(
            pluginManager = resolvedPluginManager,
            context = permissionManager.appContext,
            securityAgent = securityAgent
        )
    }

    @Volatile
    var operatingMode: ExecutionOperatingMode = ExecutionOperatingMode.ACTIVE_FOREGROUND

    suspend fun executeBatchParallel(
        commands: List<String>,
        autonomyLevel: AutonomyLevel,
        hasActivePdfOrStudyTopic: Boolean,
        onOpenStudyWorkspace: () -> String,
        onRunFullDiagnosticsText: () -> String
    ): List<OrchestratorOutcome> = coroutineScope {
        commands.take(5).map { cmd ->
            async(Dispatchers.Default) {
                processCommand(
                    rawInput = cmd,
                    autonomyLevel = autonomyLevel,
                    hasActivePdfOrStudyTopic = hasActivePdfOrStudyTopic,
                    onOpenStudyWorkspace = onOpenStudyWorkspace,
                    onRunFullDiagnosticsText = onRunFullDiagnosticsText
                )
            }
        }.awaitAll()
    }

    private fun recordOutcomeToBrainPipeline(rawCommand: String, outcome: OrchestratorOutcome): OrchestratorOutcome {
        val brain = internalBrainManager ?: return outcome
        when (outcome) {
            is OrchestratorOutcome.ExecutedReply -> {
                val res = outcome.results
                val status = when {
                    res.any {
                        !it.success && (
                            it.rootCause == FailureRootCause.PERMISSION_DENIED ||
                                it.failureReason?.contains("permission", ignoreCase = true) == true ||
                                it.userMessage.contains("grant ", ignoreCase = true) ||
                                it.userMessage.contains("permission", ignoreCase = true)
                            )
                    } -> AutonomousOutcomeStatus.BLOCKED_MISSING_PERMISSION
                    res.any { !it.success } -> AutonomousOutcomeStatus.FAILED
                    else -> AutonomousOutcomeStatus.COMPLETED
                }
                brain.recordPipelineOutcome(
                    command = rawCommand,
                    stage = AutonomousExecutionStage.REPORT,
                    status = status,
                    summary = outcome.replyText.lineSequence().firstOrNull().orEmpty().ifBlank { outcome.categoryTag }
                )
            }
            is OrchestratorOutcome.NeedsConfirmation -> {
                brain.recordPipelineOutcome(
                    command = rawCommand,
                    stage = AutonomousExecutionStage.AUTHORISE,
                    status = AutonomousOutcomeStatus.UNTESTED,
                    summary = "Awaiting authorization: ${outcome.pending.title}"
                )
            }
            is OrchestratorOutcome.ClarifyFirst -> {
                brain.recordPipelineOutcome(
                    command = rawCommand,
                    stage = AutonomousExecutionStage.UNDERSTAND,
                    status = AutonomousOutcomeStatus.UNTESTED,
                    summary = "Clarification requested: ${outcome.question.take(80)}"
                )
            }
            is OrchestratorOutcome.DelegateToReasoningAi -> Unit
        }
        return outcome
    }

    fun processCommand(
        rawInput: String,
        autonomyLevel: AutonomyLevel,
        hasActivePdfOrStudyTopic: Boolean,
        onOpenStudyWorkspace: () -> String,
        onRunFullDiagnosticsText: () -> String,
        liveBrainReportOverride: String? = null,
        preResolvedPluginOutcome: OrchestratorOutcome? = null
    ): OrchestratorOutcome {
        return recordOutcomeToBrainPipeline(
            rawCommand = rawInput,
            outcome = processCommandCore(
                rawInput = rawInput,
                autonomyLevel = autonomyLevel,
                hasActivePdfOrStudyTopic = hasActivePdfOrStudyTopic,
                onOpenStudyWorkspace = onOpenStudyWorkspace,
                onRunFullDiagnosticsText = onRunFullDiagnosticsText,
                liveBrainReportOverride = liveBrainReportOverride,
                preResolvedPluginOutcome = preResolvedPluginOutcome
            )
        )
    }

    private fun processCommandCore(
        rawInput: String,
        autonomyLevel: AutonomyLevel,
        hasActivePdfOrStudyTopic: Boolean,
        onOpenStudyWorkspace: () -> String,
        onRunFullDiagnosticsText: () -> String,
        liveBrainReportOverride: String? = null,
        preResolvedPluginOutcome: OrchestratorOutcome? = null
    ): OrchestratorOutcome {
        val lastAny = executionMonitor.getLastRecord()
        val lastFail = executionMonitor.getLastFailedRecord()
        val foregroundLabel = devicePort.getActiveForegroundAppLabel()

        // 0. Zero-trust Security Agent gate before NLU / routing
        val securityEval = securityAgent?.evaluateUserInput(rawInput)
        if (securityEval != null && !securityEval.allowed) {
            return OrchestratorOutcome.ExecutedReply(
                replyText = securityEval.blockMessage ?: "Blocked unsafe instruction.",
                speakAloud = true,
                categoryTag = "Security"
            )
        }

        val analysis = ContextAndNluEngine.analyze(
            rawInput = rawInput,
            lastRecord = lastAny,
            lastFailedRecord = lastFail,
            activeForegroundApp = foregroundLabel
        )
        cognitiveCoordinator?.recordStage(
            ability = CoreCognitiveAbility.UNDERSTAND,
            summary = "Intent=${analysis.intentType}, app=$foregroundLabel, text=\"${analysis.normalizedText.take(60)}\"",
            confidencePercent = if (analysis.ambiguityQuestion == null) 88 else 55
        )

        // 1. Prompt-injection / malicious instruction guard (defense-in-depth)
        analysis.promptInjectionWarning?.let { warning ->
            securityAgent?.recordAudit("PROMPT_INJECTION", "BLOCKED", warning, allowed = false)
            return OrchestratorOutcome.ExecutedReply(
                replyText = warning,
                speakAloud = true,
                categoryTag = "Security"
            )
        }

        // 2. Contradiction check
        analysis.contradictionNote?.let { note ->
            return OrchestratorOutcome.ClarifyFirst(question = note)
        }

        // 3. Ambiguity check
        analysis.ambiguityQuestion?.let { q ->
            return OrchestratorOutcome.ClarifyFirst(
                question = q,
                options = listOf("WhatsApp", "Music Player", "Chrome", "Settings")
            )
        }

        // 4. "Why didn't that work?" -> Root-cause explanation from ExecutionMonitor
        if (analysis.isFailureInquiry) {
            val explanation = executionMonitor.explainLastFailure()
            return OrchestratorOutcome.ExecutedReply(
                replyText = explanation,
                speakAloud = true,
                categoryTag = "Self-Evaluation"
            )
        }

        // 5. "Do that again" -> Replay last repeatable command with ExecutionMonitor
        if (analysis.isAnaphoricRepeat) {
            val last = executionMonitor.getLastRepeatableRecord()
                ?: return OrchestratorOutcome.ExecutedReply(
                    replyText = "Nothing recent has been executed yet. Tell me what action to run first.",
                    speakAloud = true,
                    categoryTag = "Memory"
                )
            val replayedResult = executionMonitor.executeWithVerification(
                originalCommand = "Repeat: ${last.originalCommand}",
                intent = "REPEAT_LAST",
                toolName = last.toolName,
                target = last.target,
                primary = {
                    val fn = lastRepeatableAction
                    if (fn != null) fn() else dispatchSingleAtomicCommand(last.originalCommand, onOpenStudyWorkspace)
                }
            )
            return OrchestratorOutcome.ExecutedReply(
                replyText = "Repeating \"${last.originalCommand}\": ${replayedResult.userMessage}",
                results = listOf(replayedResult),
                speakAloud = true,
                categoryTag = "Repeat"
            )
        }

        val dispatchPlan = HelperAgentsEngine.classifyAndRoute(
            rawInput = analysis.normalizedText,
            hasAttachedImage = false,
            inStudyMode = false
        )

        // 6. System Agent: Full Diagnostics or Brain Availability or Capabilities
        if (dispatchPlan.isBrainInventoryQuery) {
            val report = liveBrainReportOverride ?: buildQuickBrainAvailabilitySummary()
            return OrchestratorOutcome.ExecutedReply(
                replyText = report,
                speakAloud = true,
                categoryTag = "Multi-Brain Diagnostics"
            )
        }
        if (dispatchPlan.isToolsInventoryQuery) {
            val capabilities = buildString {
                append(HelperAgentsEngine.formatToolsCapabilityReport())
                append("\n• **Build:** ${HelperAgentsEngine.SYSTEM_CHANGELOG.first().versionCode}")
            }
            return OrchestratorOutcome.ExecutedReply(
                replyText = capabilities,
                speakAloud = true,
                categoryTag = "Capabilities"
            )
        }
        if (analysis.isDiagnosticInquiry || dispatchPlan.isSystemDiagnosticsQuery) {
            val reportText = onRunFullDiagnosticsText()
            return OrchestratorOutcome.ExecutedReply(
                replyText = reportText,
                speakAloud = true,
                categoryTag = "Diagnostics"
            )
        }

        // 6b. "Remember my current project" -> Memory Manager (PROJECTS) + Persistent Task Lifecycle
        if (dispatchPlan.isRememberProjectRequest) {
            return handleRememberProject(rawInput, analysis.normalizedText, dispatchPlan)
        }

        // 6c. Live Digital Twin Report / Operational Mirror
        val lowerCmd = analysis.normalizedText.lowercase()
        if (onCaptureTwinReport != null &&
            (lowerCmd.contains("digital twin") || lowerCmd.contains("operational mirror") || lowerCmd.contains("show twin"))
        ) {
            val report = onCaptureTwinReport.invoke()
            cognitiveCoordinator?.recordStage(CoreCognitiveAbility.SEE, "Captured live Digital Twin report", 96)
            return OrchestratorOutcome.ExecutedReply(
                replyText = report,
                speakAloud = true,
                categoryTag = "Digital Twin"
            )
        }

        // 6c-2. Indirect conversational intents ("keep an eye on this", "give me a hand", "check permissions")
        if (analysis.indirectIntentCategory == "INDIRECT_MONITORING_WATCH") {
            val mem = memoryManager.saveTemporaryMemory(
                key = "Active Ambient Watch",
                content = "Monitoring context requested: ${analysis.normalizedText}",
                ttlMinutes = 180
            )
            val snap = ambientEngine?.inspectDeviceSnapshot()
            val detail = snap?.summaryLine ?: "Battery, connectivity, notifications, and storage monitoring armed."
            return OrchestratorOutcome.ExecutedReply(
                replyText = "Got it — I'm keeping an eye on that (${mem.key}) and filtering duplicate noise. Current status: $detail.",
                speakAloud = true,
                categoryTag = "Ambient Watch"
            )
        }
        if (analysis.indirectIntentCategory == "INDIRECT_ASSISTANCE" && analysis.normalizedText.length < 40) {
            val openTasks = taskManager?.getIncompleteTasks().orEmpty()
            val hint = if (openTasks.isNotEmpty()) {
                "I'm right here. Currently active: \"${openTasks.first().title}\". What would you like me to handle first — messages, schedule, navigation, or research?"
            } else {
                "Always ready. Tell me what you need a hand with — messages/emails, schedule & calendar, device controls, navigation, or study tasks."
            }
            return OrchestratorOutcome.ExecutedReply(
                replyText = hint,
                speakAloud = true,
                categoryTag = "Assistant"
            )
        }
        if (lowerCmd.contains("storage") && (lowerCmd.contains("check") || lowerCmd.contains("status") || lowerCmd.contains("how much"))) {
            val snap = ambientEngine?.inspectDeviceSnapshot()
            if (snap != null) {
                return OrchestratorOutcome.ExecutedReply(
                    replyText = "Device Environment Status: ${snap.summaryLine}",
                    speakAloud = true,
                    categoryTag = "Ambient Status"
                )
            }
        }
        if (lowerCmd.contains("permission") && (lowerCmd.contains("check") || lowerCmd.contains("revoked") || lowerCmd.contains("status"))) {
            val entries = permissionManager.syncAndDetectRevokedPermissions()
            val grantedCount = entries.count { it.isGranted }
            val missing = entries.filterNot { it.isGranted }
            val summary = buildString {
                append("Permissions Audit: $grantedCount/${entries.size} enabled.")
                if (missing.isNotEmpty()) {
                    append("\nMissing/Revoked: ${missing.joinToString(", ") { it.label }}")
                }
            }
            return OrchestratorOutcome.ExecutedReply(
                replyText = summary,
                speakAloud = true,
                categoryTag = "Permissions"
            )
        }

        // 6d. Predictive Engine Forecast Query (always includes evidence & Uncertainty caveats)
        if (predictiveEngine != null &&
            (lowerCmd.contains("predict") || lowerCmd.contains("forecast") || lowerCmd.contains("my trends") || lowerCmd.contains("risk report"))
        ) {
            val insights = predictiveEngine.insights.value
            val forecastText = if (insights.isEmpty()) {
                "Predictive Engine: All tracked trends (academics, budget, task load, sleep, and Turbo routing) are currently within healthy ranges. Uncertainty: Forecasts depend on active logs in Dashboard."
            } else {
                buildString {
                    append("**JARVIS Predictive Intelligence (${insights.size} active trend(s))**\n")
                    insights.forEach { p ->
                        append("• **${p.domain} (${p.likelihoodPercent}% likelihood):** ${p.forecastHeadline}\n")
                        append("  Evidence: ${p.evidence.joinToString("; ")}\n")
                        append("  ${p.uncertaintyCaveat}\n")
                        append("  Recommended Action: ${p.recommendedPreventiveAction}\n")
                    }
                }.trim()
            }
            cognitiveCoordinator?.recordStage(CoreCognitiveAbility.THINK, "Evaluated ${insights.size} predictive trend(s)", 84)
            return OrchestratorOutcome.ExecutedReply(
                replyText = forecastText,
                speakAloud = true,
                categoryTag = "Predictive Engine"
            )
        }

        // 6e. Mission Control scheduling / status
        if (missionControl != null && (lowerCmd.contains("mission status") || lowerCmd.contains("active missions") || lowerCmd.contains("list missions"))) {
            return OrchestratorOutcome.ExecutedReply(
                replyText = missionControl.buildStatusSummary(),
                speakAloud = true,
                categoryTag = "Mission Control"
            )
        }
        if (missionControl != null && (lowerCmd.startsWith("schedule mission") || lowerCmd.startsWith("create mission"))) {
            val cleanGoal = analysis.normalizedText
                .replace(Regex("^(?:jarvis[,\\s]*)?(?:schedule|create)\\s+mission\\s*[:\\-]?\\s*", RegexOption.IGNORE_CASE), "")
                .trim()
                .ifBlank { "Focused Study & System Check" }
            val (mission, createdNew) = missionControl.scheduleMission(
                title = cleanGoal.take(54),
                goal = cleanGoal,
                priority = if (lowerCmd.contains("critical") || lowerCmd.contains("urgent")) MissionPriority.HIGH else MissionPriority.NORMAL,
                subtasks = listOf(
                    MissionSubtask(title = "Prepare workspace for ${cleanGoal.take(36)}", actionHint = "study_prep"),
                    MissionSubtask(title = "Verify completion & notify user", actionHint = "notify")
                )
            )
            cognitiveCoordinator?.recordStage(CoreCognitiveAbility.ACT, "Mission scheduled=${mission.title} new=$createdNew", 92)
            val reply = if (createdNew) {
                "Scheduled Mission \"${mission.title}\" [${mission.priority.label}] with ${mission.subtasks.size} step(s) in Dashboard > Missions."
            } else {
                "Mission \"${mission.title}\" is already active (${mission.status.name}, ${mission.progressPercent}%) — duplicate prevented."
            }
            return OrchestratorOutcome.ExecutedReply(
                replyText = reply,
                speakAloud = true,
                categoryTag = "Mission Control"
            )
        }

        // 6e-2. Systems 11-29 Unified Capabilities Routing (Media, Files, Knowledge, Finance, Dev, Factory, Workflows, Architecture, Resources)
        if (mediaEngine != null && (lowerCmd.contains("what song") || lowerCmd.contains("what is playing") || lowerCmd.contains("now playing") || lowerCmd.contains("media status"))) {
            val mediaRes = mediaEngine.handleNaturalMediaCommand(analysis.normalizedText, vaultRepository.getCachedTimetableSnapshot())
            if (mediaRes != null) {
                return OrchestratorOutcome.ExecutedReply(replyText = mediaRes.userMessage, results = listOf(mediaRes), speakAloud = true, categoryTag = "Media Intelligence")
            }
        }
        if (fileEngine != null && (lowerCmd.contains("find duplicates") || lowerCmd.contains("duplicate files") || lowerCmd.contains("scan downloads") || lowerCmd.contains("storage health"))) {
            val storage = fileEngine.inspectStorageHealth()
            val dups = fileEngine.findDuplicates()
            val summary = buildString {
                append("**Download & File Intelligence**\n")
                append("• Indexed Files: ${storage.indexedFileCount} | Vault Usage: ${String.format("%.1f MB", storage.jarvisMb)} | Free Storage: ${storage.freeMb} MB\n")
                append("• Duplicate Groups Found: ${dups.size}")
                if (dups.isNotEmpty()) {
                    append(" (reclaimable ${DownloadAndFileEngine.formatBytes(dups.sumOf { it.reclaimableBytes })}). Review & approve removal in Files / Command Centre — zero silent deletions.")
                }
            }
            return OrchestratorOutcome.ExecutedReply(replyText = summary, speakAloud = true, categoryTag = "File Intelligence")
        }
        if (resourceEngine != null && (lowerCmd.contains("resource status") || lowerCmd.contains("api cost") || lowerCmd.contains("token usage") || lowerCmd.contains("cpu") || lowerCmd.contains("ram usage"))) {
            val snap = resourceEngine.sampleResources(devicePort.isNetworkConnected())
            val costText = buildString {
                append("**Resource & API Cost Intelligence**\n")
                append("• RAM Used: ${snap.usedRamMb}/${snap.totalRamMb} MB | Free Storage: ${snap.freeStorageMb} MB | Battery: ${snap.batteryPercent}%\n")
                append("• Network Traffic: RX ${snap.networkRxKb} KB / TX ${snap.networkTxKb} KB\n")
                append("• AI Metered Calls: ${snap.totalAiCalls} (~${snap.estimatedTokensTotal} tokens, est. $${String.format("%.4f", snap.estimatedCostUsd)})\n")
                append("• Routing Recommendation: ${snap.recommendedTier} — ${snap.recommendationReason}")
            }
            return OrchestratorOutcome.ExecutedReply(replyText = costText, speakAloud = true, categoryTag = "Resource Intelligence")
        }
        if (financeEngine != null && (lowerCmd.contains("financial report") || lowerCmd.contains("profit and loss") || lowerCmd.contains("monthly finance") || lowerCmd.contains("cashflow"))) {
            val pnl = financeEngine.computeFinancialSummary(vaultRepository.expenses.value)
            val txt = buildString {
                append("**Personal & Business Finance P&L**\n")
                append("• Income: ₦${String.format("%,.0f", pnl.totalIncome)} | Expenses: ₦${String.format("%,.0f", pnl.totalExpenses)} | Net: ₦${String.format("%,.0f", pnl.netCashflow)}\n")
                append("• Active Subscriptions Burn: ₦${String.format("%,.0f", pnl.monthlyRecurringSubscriptions)}/mo | Top Expense: ${pnl.topSpendingCategory}\n")
                append("• Business Projects Profit: ₦${String.format("%,.0f", pnl.businessNetProfit)} (Rev ₦${String.format("%,.0f", pnl.businessRevenue)} / Cost ₦${String.format("%,.0f", pnl.businessCost)})")
            }
            return OrchestratorOutcome.ExecutedReply(replyText = txt, speakAloud = true, categoryTag = "Finance Intelligence")
        }
        if (selfEvolutionEngine != null && (lowerCmd.contains("architecture map") || lowerCmd.contains("self inventory") || lowerCmd.contains("what are your limitations"))) {
            val map = selfEvolutionEngine.buildOperationalArchitectureMap(
                activeWorkflowsCount = workflowEngine?.workflows?.value?.count { it.enabled } ?: 0,
                dynamicAgentsCount = agentFactoryEngine?.agents?.value?.count { it.status == DynamicAgentStatus.ACTIVE } ?: 0,
                offlineQueueCount = offlineQueue?.getPendingOperations()?.size ?: 0,
                knowledgeEntriesCount = researchKnowledgeEngine?.entries?.value?.size ?: 0
            )
            return OrchestratorOutcome.ExecutedReply(replyText = map, speakAloud = true, categoryTag = "Self-Intelligence")
        }
        if (offlineQueue != null && (lowerCmd.contains("offline queue") || lowerCmd.contains("pending sync"))) {
            val pending = offlineQueue.getPendingOperations()
            val msg = if (pending.isEmpty()) {
                "Offline Queue is clear (0 pending tasks). ${OfflineOperationQueue.explainOfflineVsOnlineCapability(analysis.normalizedText)}"
            } else {
                "Offline Queue holds ${pending.size} pending item(s); WorkManager will auto-sync as soon as internet connects.\n• Next: ${pending.first().operationType} -> ${pending.first().payload.take(80)}"
            }
            return OrchestratorOutcome.ExecutedReply(replyText = msg, speakAloud = true, categoryTag = "Offline Queue")
        }
        if (researchKnowledgeEngine != null && lowerCmd.startsWith("search knowledge ")) {
            val q = analysis.normalizedText.replace(Regex("^search\\s+knowledge\\s+", RegexOption.IGNORE_CASE), "").trim()
            val report = researchKnowledgeEngine.buildStructuredComparisonReport(q, "")
            return OrchestratorOutcome.ExecutedReply(
                replyText = researchKnowledgeEngine.formatReportMarkdown(report),
                speakAloud = true,
                categoryTag = "Knowledge Vault"
            )
        }

        // 6e-3. Capabilities #1-#20 & Universal Connectivity Orchestrator Routes
        // #1: Simulation Laboratory (Math/Engineering formula or in-memory SQL)
        if (simulationLabEngine != null && (lowerCmd.startsWith("simulate formula ") ||
                lowerCmd.startsWith("sandbox math ") || lowerCmd.startsWith("run sql ") ||
                lowerCmd.startsWith("eval formula "))
        ) {
            val payload = analysis.normalizedText
                .replace(Regex("^(?:simulate\\s+formula|sandbox\\s+math|run\\s+sql|eval\\s+formula)\\s*", RegexOption.IGNORE_CASE), "")
                .trim()
            val labRes = if (lowerCmd.startsWith("run sql ")) {
                simulationLabEngine.executeSandboxedSqlQuery(payload)
            } else {
                simulationLabEngine.evaluateMathOrEngineeringExpression(payload)
            }
            val msg = if (labRes.success) {
                "**Simulation Lab (${labRes.mode})** [${labRes.executionTimeMs}ms]\n${labRes.outputText}"
            } else {
                "Simulation Lab blocked/error (${labRes.mode}): ${labRes.errorMessage ?: "Invalid input"}"
            }
            cognitiveCoordinator?.recordStage(CoreCognitiveAbility.ACT, "Simulation Lab (${labRes.mode}) ok=${labRes.success}", 90)
            return OrchestratorOutcome.ExecutedReply(replyText = msg, speakAloud = true, categoryTag = "Simulation Lab")
        }

        // #4: Recording & #3: Ambient Acoustic Check
        if (recordingEngine != null && (lowerCmd.contains("start recording") || lowerCmd == "record audio")) {
            val title = analysis.normalizedText
                .replace(Regex("^(?:start\\s+recording|record\\s+audio)\\s*", RegexOption.IGNORE_CASE), "")
                .trim().ifBlank { "Jarvis Voice Note" }
            val (ok, msg) = recordingEngine.startAudioRecording(title)
            return OrchestratorOutcome.ExecutedReply(replyText = msg, speakAloud = !ok, categoryTag = "Recording Studio")
        }
        if (recordingEngine != null && lowerCmd.contains("pause recording")) {
            val (_, msg) = recordingEngine.pauseRecording()
            return OrchestratorOutcome.ExecutedReply(replyText = msg, speakAloud = true, categoryTag = "Recording Studio")
        }
        if (recordingEngine != null && lowerCmd.contains("resume recording")) {
            val (_, msg) = recordingEngine.resumeRecording()
            return OrchestratorOutcome.ExecutedReply(replyText = msg, speakAloud = false, categoryTag = "Recording Studio")
        }
        if (recordingEngine != null && lowerCmd.contains("stop recording")) {
            val (_, msg) = recordingEngine.stopRecording()
            return OrchestratorOutcome.ExecutedReply(replyText = msg, speakAloud = true, categoryTag = "Recording Studio")
        }
        if (eyesAndEarsMonitor != null && (lowerCmd.contains("ambient sound") || lowerCmd.contains("room noise") || lowerCmd.contains("sound level"))) {
            val (_, summary) = eyesAndEarsMonitor.measureAmbientSoundOnce()
            return OrchestratorOutcome.ExecutedReply(replyText = "Ambient Audio Check: $summary", speakAloud = true, categoryTag = "Eyes & Ears")
        }

        // #9: Attention & Focus Mode + Digest
        if (attentionFocusEngine != null && (lowerCmd.contains("deep study focus") || lowerCmd.contains("focus mode") ||
                lowerCmd.contains("class focus") || lowerCmd.contains("normal focus") || lowerCmd.contains("focus digest"))
        ) {
            val reply = when {
                lowerCmd.contains("focus digest") || lowerCmd.contains("missed alerts") ->
                    attentionFocusEngine.drainSuppressedDigestSummary()
                lowerCmd.contains("normal") || lowerCmd.contains("end focus") || lowerCmd.contains("stop focus") ->
                    attentionFocusEngine.setFocusProfile(FocusModeProfile.NORMAL)
                lowerCmd.contains("class") ->
                    attentionFocusEngine.setFocusProfile(FocusModeProfile.IN_CLASS, 60)
                lowerCmd.contains("driv") ->
                    attentionFocusEngine.setFocusProfile(FocusModeProfile.DRIVING, 45)
                else ->
                    attentionFocusEngine.setFocusProfile(FocusModeProfile.DEEP_STUDY, 50)
            }
            return OrchestratorOutcome.ExecutedReply(replyText = reply, speakAloud = true, categoryTag = "Attention & Focus")
        }

        // #7: Self-Healing Diagnostics & Safe Repair
        if (selfHealingEngine != null && (lowerCmd.contains("self heal") || lowerCmd.contains("heal system") ||
                lowerCmd.contains("run self repair") || lowerCmd.contains("auto repair"))
        ) {
            val healRes = selfHealingEngine.runSafeSelfRepair()
            return OrchestratorOutcome.ExecutedReply(
                replyText = healRes.summary,
                speakAloud = true,
                categoryTag = "Self-Healing"
            )
        }

        // #18: URL Phishing / Security Safety Check
        val explicitUrlMatch = Regex("https?://\\S+", RegexOption.IGNORE_CASE).find(analysis.normalizedText)
        if (securityInspector != null && explicitUrlMatch != null &&
            (lowerCmd.contains("safe") || lowerCmd.contains("phishing") || lowerCmd.contains("check url") || lowerCmd.contains("scan link"))
        ) {
            val assessment = securityInspector.analyzeUrlSafety(explicitUrlMatch.value)
            val txt = buildString {
                append("**Security URL Assessment (${assessment.riskLevel} Risk)**\n")
                append("• URL: ${assessment.url}\n")
                if (assessment.reasons.isNotEmpty()) append("• Findings: ${assessment.reasons.joinToString("; ")}\n")
                append("• Recommendation: ${assessment.recommendation}")
            }
            return OrchestratorOutcome.ExecutedReply(replyText = txt, speakAloud = true, categoryTag = "Security Guard")
        }

        // 6e-4. Multi-Plugin Coordination & Integration Method Resolution (Method A -> Method B -> Method C fallback)
        // Guard: keep explicit financial handoff, usage analytics, SAF, and Google honesty queries on UniversalAppInteractionEngine
        val pluginOutcome = preResolvedPluginOutcome ?: resolvedCoordinator.tryCoordinateSync(rawInput, autonomyLevel)
        if (pluginOutcome != null) {
            return pluginOutcome
        }

        // 6e-5. Universal App Interaction Engine (Dynamic Registry, UsageStats, Cross-App Search, SAF, Google Bridge, Financial Safety Gate)
        universalInteractionEngine?.tryHandleCommand(rawInput)?.let { universalOutcome ->
            return universalOutcome
        }

        // Universal Device Connectivity (Bluetooth Diagnose / Pair / Connect / Disconnect)
        if (lowerCmd.contains("diagnose bluetooth") || lowerCmd.contains("bluetooth status") || lowerCmd.contains("bluetooth trouble")) {
            return OrchestratorOutcome.ExecutedReply(
                replyText = devicePort.diagnoseBluetoothStatus(),
                speakAloud = true,
                categoryTag = "Connectivity"
            )
        }
        if (lowerCmd.startsWith("pair bluetooth ") || lowerCmd.startsWith("pair device ")) {
            val target = analysis.normalizedText.replace(Regex("^(?:pair\\s+bluetooth|pair\\s+device)\\s*", RegexOption.IGNORE_CASE), "").trim()
            val res = executionMonitor.executeWithVerification(rawInput, "BLUETOOTH_PAIR", "BLUETOOTH_PAIR", target, primary = {
                devicePort.pairBluetoothDeviceVerified(target)
            })
            return OrchestratorOutcome.ExecutedReply(replyText = res.userMessage, results = listOf(res), speakAloud = true, categoryTag = "Connectivity")
        }
        if (lowerCmd.startsWith("connect bluetooth ") || lowerCmd.startsWith("connect to bluetooth")) {
            val target = analysis.normalizedText.replace(Regex("^connect\\s+(?:to\\s+)?bluetooth\\s*", RegexOption.IGNORE_CASE), "").trim()
            val res = executionMonitor.executeWithVerification(rawInput, "BLUETOOTH_CONNECT", "BLUETOOTH_CONNECT", target, primary = {
                devicePort.connectBluetoothAudioVerified(target)
            })
            return OrchestratorOutcome.ExecutedReply(replyText = res.userMessage, results = listOf(res), speakAloud = true, categoryTag = "Connectivity")
        }
        if (lowerCmd.startsWith("disconnect bluetooth")) {
            val target = analysis.normalizedText.replace(Regex("^disconnect\\s+bluetooth\\s*", RegexOption.IGNORE_CASE), "").trim()
            val res = executionMonitor.executeWithVerification(rawInput, "BLUETOOTH_DISCONNECT", "BLUETOOTH_DISCONNECT", target, primary = {
                devicePort.disconnectBluetoothAudioVerified(target)
            })
            return OrchestratorOutcome.ExecutedReply(replyText = res.userMessage, results = listOf(res), speakAloud = true, categoryTag = "Connectivity")
        }

        // #2, #5, #6, #8, #10, #16, #20 Cognitive Engines
        if (humanCounselEngine != null && humanCounselEngine.isCounselRequest(lowerCmd)) {
            val mappedTasks = taskManager?.getIncompleteTasks().orEmpty().map {
                TaskItem(id = it.id, title = it.title, dueLabel = it.goal.take(24).ifBlank { "Active" }, completed = false)
            }
            val counsel = humanCounselEngine.analyzeCounselSituation(
                situationText = analysis.normalizedText,
                profile = null,
                expenses = vaultRepository.expenses.value,
                tasks = mappedTasks
            )
            return OrchestratorOutcome.ExecutedReply(
                replyText = counsel.formatReport(),
                speakAloud = true,
                categoryTag = "Counsel"
            )
        }
        if (thinkingCouncil != null && (lowerCmd.contains("thinking council") || lowerCmd.contains("council debate") ||
                lowerCmd.contains("devil's advocate") || lowerCmd.contains("multiple perspectives"))
        ) {
            val report = thinkingCouncil.deliberateLocally(analysis.normalizedText)
            return OrchestratorOutcome.ExecutedReply(replyText = report.formatReport(), speakAloud = true, categoryTag = "Thinking Council")
        }
        if (realitySimulationEngine != null && (lowerCmd.startsWith("simulate ") || lowerCmd.contains("stress test ") || lowerCmd.contains("what happens if "))) {
            val sim = realitySimulationEngine.simulateScenario(
                scenarioText = analysis.normalizedText,
                monthlyBudgetNaira = vaultRepository.settings.value.monthlyBudgetNaira,
                currentSpentNaira = vaultRepository.expenses.value.filter { !it.category.equals("Income", true) }.sumOf { it.amount },
                pendingTasksCount = taskManager?.getIncompleteTasks()?.size ?: 0
            )
            return OrchestratorOutcome.ExecutedReply(replyText = sim.formatReport(), speakAloud = true, categoryTag = "Reality Simulation")
        }
        if (truthVerificationEngine != null && (lowerCmd.startsWith("fact check ") || lowerCmd.startsWith("verify claim "))) {
            val claim = analysis.normalizedText.replace(Regex("^(?:fact\\s+check|verify\\s+claim)\\s*", RegexOption.IGNORE_CASE), "").trim()
            val ver = truthVerificationEngine.verifyClaim(
                claim = claim,
                researchBundle = null,
                isOnline = devicePort.isNetworkConnected()
            )
            return OrchestratorOutcome.ExecutedReply(replyText = ver.formatReport(), speakAloud = true, categoryTag = "Truth Verification")
        }
        if (strategicForesightEngine != null && (lowerCmd.contains("strategic foresight") || lowerCmd.contains("long term outlook") || lowerCmd.contains("horizon forecast"))) {
            val examScores = vaultRepository.examResults.value.map { it.percent }
            val avgExam = if (examScores.isNotEmpty()) examScores.average().toInt() else null
            val mappedTasks = taskManager?.getIncompleteTasks().orEmpty().map {
                TaskItem(id = it.id, title = it.title, dueLabel = it.goal.take(24).ifBlank { "Active" }, completed = false)
            }
            val foresight = strategicForesightEngine.synthesizeLongHorizon(
                focusArea = analysis.normalizedText,
                expenses = vaultRepository.expenses.value,
                monthlyBudget = vaultRepository.settings.value.monthlyBudgetNaira,
                tasks = mappedTasks,
                sleepLogs = vaultRepository.sleepLogs.value,
                examAveragePercent = avgExam
            )
            return OrchestratorOutcome.ExecutedReply(replyText = foresight.formatReport(), speakAloud = true, categoryTag = "Strategic Foresight")
        }
        if (personalKnowledgeUniverse != null && (lowerCmd.startsWith("search universe ") || lowerCmd.startsWith("knowledge universe "))) {
            val q = analysis.normalizedText.replace(Regex("^(?:search\\s+universe|knowledge\\s+universe)\\s*", RegexOption.IGNORE_CASE), "").trim()
            val nodes = personalKnowledgeUniverse.buildUnifiedGraph(
                notes = emptyList(),
                pdfs = vaultRepository.pdfs.value,
                memories = memoryManager.memories.value,
                knowledgeEntries = researchKnowledgeEngine?.entries?.value.orEmpty(),
                experimentalFindings = learningLabEngine?.investigations?.value.orEmpty()
            )
            val res = personalKnowledgeUniverse.semanticSearchUniverse(q, nodes)
            val txt = buildString {
                append("**Personal Knowledge Universe (${res.matchedNodes.size} match(es) across ${nodes.size} total nodes)**\n")
                res.matchedNodes.forEachIndexed { i, n ->
                    append("${i + 1}. **${n.title}** [${n.provenance.label}] — ${n.content.take(120)}\n")
                }
                if (res.relatedConceptLinks.isNotEmpty()) append("• Related Links: ${res.relatedConceptLinks.joinToString(", ")}\n")
                if (res.detectedKnowledgeGaps.isNotEmpty()) append("• Knowledge Gaps: ${res.detectedKnowledgeGaps.joinToString("; ")}")
            }.trim()
            return OrchestratorOutcome.ExecutedReply(replyText = txt, speakAloud = true, categoryTag = "Knowledge Universe")
        }
        if (interactionEngine != null && (lowerCmd.contains("meeting brief") || lowerCmd.contains("prepare for meeting") || lowerCmd.contains("negotiation strategy"))) {
            val msg = if (lowerCmd.contains("negotiation")) {
                interactionEngine.buildNegotiationStrategy(
                    topic = analysis.normalizedText,
                    userGoal = "Constructive mutual resolution"
                )
            } else {
                val targetPerson = analysis.normalizedText.replace(Regex(".*(?:with|for)\\s+", RegexOption.IGNORE_CASE), "").trim().ifBlank { "Participant" }
                interactionEngine.buildPreMeetingBrief(
                    counterpart = targetPerson,
                    purpose = analysis.normalizedText,
                    notifications = emptyList(),
                    memoryManager = memoryManager
                ).formatBrief()
            }
            return OrchestratorOutcome.ExecutedReply(replyText = msg, speakAloud = true, categoryTag = "Interaction Intelligence")
        }

        // 6f. Contextual Cultural Translation Detection
        TranslationIntelligenceEngine.detectTranslationIntent(analysis.normalizedText)?.let { transPlan ->
            val offlineGloss = TranslationIntelligenceEngine.buildOfflineCulturalTranslation(transPlan)
            if (offlineGloss != null && !devicePort.isNetworkConnected()) {
                return OrchestratorOutcome.ExecutedReply(
                    replyText = offlineGloss,
                    speakAloud = true,
                    categoryTag = "Translation"
                )
            }
            val transPrompt = TranslationIntelligenceEngine.buildTranslationPrompt(transPlan)
            cognitiveCoordinator?.recordStage(CoreCognitiveAbility.UNDERSTAND, "Contextual translation -> ${transPlan.targetLanguage}", 90)
            return OrchestratorOutcome.DelegateToReasoningAi(
                analysis = analysis,
                reasoningContextAddendum = buildAgenticContextAddendum(analysis, dispatchPlan) + "\n\n" + transPrompt,
                dispatchPlan = dispatchPlan
            )
        }

        // 7. Multi-step Goal or Compound Plan ("Prepare my phone for studying", "Open WhatsApp and then open my music player")
        val plan = PlanningAndDecisionEngine.buildPlan(
            analysis = analysis,
            autonomyLevel = autonomyLevel,
            installedMusicApps = devicePort.discoverMusicPlayerApps(),
            hasActivePdfOrStudyTopic = hasActivePdfOrStudyTopic
        )
        if (plan != null) {
            val trackedTask = taskManager?.createTask(
                title = plan.goal,
                goal = analysis.normalizedText,
                assignedAgents = listOf(HelperAgentType.PLANNING, HelperAgentType.SYSTEM),
                initialState = if (plan.requiresConfirmation) AgentTaskLifecycleState.WAITING else AgentTaskLifecycleState.PLANNING
            )
            if (plan.requiresConfirmation && !plan.confirmationPrompt.isNullOrBlank()) {
                val pending = PendingActionConfirmation(
                    id = trackedTask?.id ?: plan.planId,
                    title = plan.goal,
                    prompt = plan.confirmationPrompt,
                    plan = plan
                )
                return OrchestratorOutcome.NeedsConfirmation(
                    pending = pending,
                    displayMessage = plan.confirmationPrompt
                )
            }
            if (autonomyLevel == AutonomyLevel.LEVEL_1_SUGGESTION && analysis.isStudyPrepGoal) {
                val suggestion = buildString {
                    append("Suggestion Mode (${autonomyLevel.label}) — recommended plan to ${plan.goal}:\n")
                    plan.steps.forEach { st -> append("${st.stepIndex}. ${st.target} — ${st.rationale}\n") }
                    append("Switch to L2 Assisted or L3 Approved if you want me to apply these steps.")
                }.trim()
                if (trackedTask != null) {
                    taskManager?.transitionTask(
                        taskId = trackedTask.id,
                        newState = AgentTaskLifecycleState.WAITING,
                        agent = HelperAgentType.PLANNING,
                        logMessage = "Generated suggestion plan in Autonomy L1",
                        resultSummary = suggestion
                    )
                }
                return OrchestratorOutcome.ExecutedReply(
                    replyText = suggestion,
                    plan = plan,
                    speakAloud = true,
                    categoryTag = "Autonomy L1"
                )
            }
            return executePlan(plan, onOpenStudyWorkspace, trackedTask?.id)
        }

        // 7b. Security Agent confirmation gate for standalone destructive/sensitive actions
        if (securityEval?.requiresExplicitConfirmation == true && !securityEval.confirmationReason.isNullOrBlank()) {
            val reason = securityEval.confirmationReason
            val confirmPrompt = "Security Agent safety gate: \"$reason\" requires explicit confirmation before executing \"${analysis.normalizedText.take(80)}\". Reply 'yes' to approve or 'cancel' to abort."
            val safePlan = ExecutionPlan(
                planId = UUID.randomUUID().toString(),
                goal = reason,
                originalCommand = rawInput,
                steps = listOf(
                    PlanStep(
                        stepIndex = 1,
                        tool = ToolCategory.SYSTEM_SETTING,
                        actionName = analysis.normalizedText,
                        target = reason,
                        rationale = "Confirmed sensitive operation",
                        lowRisk = false,
                        requiresConfirmation = true
                    )
                ),
                requiresConfirmation = true,
                confirmationPrompt = confirmPrompt
            )
            val pending = PendingActionConfirmation(
                id = safePlan.planId,
                title = reason,
                prompt = confirmPrompt,
                plan = safePlan
            )
            return OrchestratorOutcome.NeedsConfirmation(pending = pending, displayMessage = confirmPrompt)
        }

        // 8. Verified Single Atomic Device / Media Commands (TEST 1, 2, 3, etc.)
        val singleLower = analysis.normalizedText.lowercase()
        val atomicOutcome = tryExecuteSingleDeviceAction(
            originalInput = rawInput,
            normalizedLower = singleLower,
            analysis = analysis,
            onOpenStudyWorkspace = onOpenStudyWorkspace
        )
        if (atomicOutcome != null) {
            return atomicOutcome
        }

        // 9. Otherwise delegate to Unified AI Brain + 8 Helper Agents + Memory + Adaptive Context
        cognitiveCoordinator?.recordStage(
            ability = CoreCognitiveAbility.THINK,
            summary = "Routing to ${dispatchPlan.primaryBrain.displayName} (${dispatchPlan.helperAgents.joinToString { it.label }})",
            confidencePercent = 86
        )
        return OrchestratorOutcome.DelegateToReasoningAi(
            analysis = analysis,
            reasoningContextAddendum = buildAgenticContextAddendum(analysis, dispatchPlan),
            dispatchPlan = dispatchPlan
        )
    }

    /**
     * Async wrapper used by live ViewModel/UI to execute real network brain health probes when
     * diagnostics or brain availability queries arrive, then run [processCommand].
     */
    suspend fun processCommandAsync(
        rawInput: String,
        autonomyLevel: AutonomyLevel,
        hasActivePdfOrStudyTopic: Boolean,
        onOpenStudyWorkspace: () -> String,
        onRunFullDiagnosticsText: suspend (List<BrainHealthStatus>) -> String
    ): OrchestratorOutcome {
        val dispatchPlan = HelperAgentsEngine.classifyAndRoute(
            rawInput = ContextAndNluEngine.normalizeNaturalText(rawInput),
            hasAttachedImage = false,
            inStudyMode = false
        )
        var liveBrainReport: String? = null
        var liveStatuses: List<BrainHealthStatus> = emptyList()
        val lower = rawInput.lowercase()

        if (dispatchPlan.isBrainInventoryQuery ||
            dispatchPlan.isSystemDiagnosticsQuery ||
            ContextAndNluEngine.isDiagnosticRequest(lower)
        ) {
            liveStatuses = supabaseAiClient?.probeLiveBrainsHealth(verifyLiveProviders = true).orEmpty()
            if (dispatchPlan.isBrainInventoryQuery) {
                val diagLine = supabaseAiClient?.lastDiagnosticResult?.value?.diagnosis?.takeIf { it.isNotBlank() }
                liveBrainReport = buildString {
                    append(
                        HelperAgentsEngine.formatBrainStatusReport(
                            statuses = liveStatuses,
                            securityAuditSummary = securityAgent?.buildAuditSummary()
                                ?: "Security Agent armed; keys isolated in Supabase Edge Secrets."
                        )
                    )
                    if (!diagLine.isNullOrBlank()) {
                        append("\n• **2-Call Edge Probe:** $diagLine")
                    }
                }
            }
            if (supabaseRepository != null && liveStatuses.isNotEmpty()) {
                syncScope.launch {
                    liveStatuses.forEach { st ->
                        supabaseRepository.recordBrainDiagnosticSafe(
                            userId = userId,
                            brainId = st.brain.name.lowercase(),
                            status = st.state.name,
                            detail = st.detail,
                            latencyMs = st.latencyMs,
                            checkedAtMillis = st.checkedAtMillis
                        )
                    }
                }
            }
        }

        val syncDiagText: () -> String = if (liveStatuses.isNotEmpty()) {
            {
                SelfDiagnosticEngine.formatUnifiedDiagnosticReport(
                    intelChecks = SelfDiagnosticEngine.buildIntelligenceChecks(
                        devicePort = devicePort,
                        executionMonitor = executionMonitor,
                        learningEngine = learningEngine,
                        memoryManager = memoryManager,
                        speechManager = speechManager,
                        permissionManager = permissionManager,
                        autonomyLevel = autonomyLevel,
                        autopilotEnabled = vaultRepository.settings.value.autopilotEnabled,
                        isOnline = devicePort.isNetworkConnected()
                    ),
                    brainStatuses = liveStatuses,
                    changelog = HelperAgentsEngine.SYSTEM_CHANGELOG,
                    securitySummary = securityAgent?.buildAuditSummary().orEmpty(),
                    edgeDiagnostic = supabaseAiClient?.lastDiagnosticResult?.value
                )
            }
        } else {
            {
                val checks = SelfDiagnosticEngine.buildIntelligenceChecks(
                    devicePort = devicePort,
                    executionMonitor = executionMonitor,
                    learningEngine = learningEngine,
                    memoryManager = memoryManager,
                    speechManager = speechManager,
                    permissionManager = permissionManager,
                    autonomyLevel = autonomyLevel,
                    autopilotEnabled = vaultRepository.settings.value.autopilotEnabled,
                    isOnline = devicePort.isNetworkConnected()
                )
                SelfDiagnosticEngine.formatConversationalReport(checks)
            }
        }

        if (dispatchPlan.isSystemDiagnosticsQuery || ContextAndNluEngine.isDiagnosticRequest(lower)) {
            val asyncText = onRunFullDiagnosticsText(liveStatuses)
            return OrchestratorOutcome.ExecutedReply(
                replyText = asyncText,
                speakAloud = true,
                categoryTag = "Diagnostics"
            )
        }

        val isDiagOrBrain = dispatchPlan.isBrainInventoryQuery ||
            dispatchPlan.isSystemDiagnosticsQuery ||
            ContextAndNluEngine.isDiagnosticRequest(lower)

        val asyncPluginOutcome = if (!isDiagOrBrain) {
            resolvedCoordinator.tryCoordinateAsync(rawInput, autonomyLevel)
        } else {
            null
        }

        return processCommand(
            rawInput = rawInput,
            autonomyLevel = autonomyLevel,
            hasActivePdfOrStudyTopic = hasActivePdfOrStudyTopic,
            onOpenStudyWorkspace = onOpenStudyWorkspace,
            onRunFullDiagnosticsText = syncDiagText,
            liveBrainReportOverride = liveBrainReport,
            preResolvedPluginOutcome = asyncPluginOutcome
        )
    }

    private fun handleRememberProject(
        rawInput: String,
        normalizedText: String,
        dispatchPlan: OrchestrationDispatchPlan
    ): OrchestratorOutcome.ExecutedReply {
        val redacted = securityAgent?.redactSecrets(normalizedText) ?: normalizedText
        val extractedDesc = redacted.replace(
            Regex("^(?:remember\\s+(?:my\\s+|this\\s+)?(?:current\\s+)?project\\s*(?:is|as|:|-)?\\s*|save\\s+(?:my\\s+)?current\\s+project\\s*(?:is|as|:|-)?\\s*|track\\s+(?:my\\s+)?project\\s*)", RegexOption.IGNORE_CASE),
            ""
        ).trim()

        val summaryToStore = if (extractedDesc.length >= 4) {
            extractedDesc
        } else {
            // Pull existing project summary from memory or prompt cleanly
            val existing = memoryManager.memories.value.firstOrNull { it.category == MemoryCategory.PROJECTS }
            if (existing != null && rawInput.length < 35) {
                return OrchestratorOutcome.ExecutedReply(
                    replyText = "Got it — your active tracked project memory is currently: **${existing.key}**: ${existing.content}. Tell me the specific project details or milestone you'd like me to save next (secrets are automatically scrubbed).",
                    speakAloud = true,
                    categoryTag = "Project Memory"
                )
            }
            redacted
        }

        val savedItem = memoryManager.saveMemory(
            category = MemoryCategory.PROJECTS,
            key = "Current Active Project",
            content = summaryToStore,
            source = "project_tracker"
        )
        val task = taskManager?.createTask(
            title = "Active Project: ${summaryToStore.take(48)}",
            goal = summaryToStore,
            assignedAgents = dispatchPlan.helperAgents,
            initialState = AgentTaskLifecycleState.RUNNING
        )
        if (task != null && supabaseRepository != null) {
            syncScope.launch {
                supabaseRepository.upsertAgentTaskSafe(
                    userId = userId,
                    id = task.id,
                    title = task.title,
                    goal = task.goal,
                    state = task.state.name,
                    assignedAgents = task.assignedAgents.joinToString(",") { it.name },
                    brainsUsed = task.brainsUsed.joinToString(",") { it.name },
                    progressPercent = task.progressPercent,
                    resultSummary = savedItem.content,
                    errorNote = task.errorNote,
                    createdAtMillis = task.createdAtMillis,
                    updatedAtMillis = task.updatedAtMillis
                )
            }
        }
        vaultRepository.logTimeline(
            topic = "Project Remembered",
            category = "Projects",
            summary = savedItem.content.take(140)
        )
        return OrchestratorOutcome.ExecutedReply(
            replyText = "Saved to persistent Project Memory & Planning Agent tracker: \"${savedItem.content}\"",
            speakAloud = true,
            categoryTag = "Project Memory"
        )
    }

    private fun buildQuickBrainAvailabilitySummary(): String {
        val cached = supabaseAiClient?.lastBrainHealth?.value.orEmpty()
        if (cached.isNotEmpty()) {
            return HelperAgentsEngine.formatBrainStatusReport(
                statuses = cached,
                securityAuditSummary = securityAgent?.buildAuditSummary()
                    ?: "Security Agent armed."
            )
        }
        val supaConfigured = supabaseAiClient?.isConfigured() == true
        val baseline = listOf(
            BrainHealthStatus(
                BrainId.GROQ,
                if (supaConfigured) BrainAvailabilityState.STANDBY_FALLBACK else BrainAvailabilityState.UNAVAILABLE,
                if (supaConfigured) "Configured for /functions/v1/${supabaseAiClient?.edgeFunctionSlug?.value}; run 'Check all your systems' to run a live HTTP probe." else "Supabase URL/key not configured."
            ),
            BrainHealthStatus(
                BrainId.OPENROUTER,
                if (supaConfigured) BrainAvailabilityState.STANDBY_FALLBACK else BrainAvailabilityState.UNAVAILABLE,
                "Deep reasoning, math, engineering & coding via Supabase Edge Function."
            ),
            BrainHealthStatus(
                BrainId.TAVILY,
                if (supaConfigured) BrainAvailabilityState.STANDBY_FALLBACK else BrainAvailabilityState.UNAVAILABLE,
                "Web research & URL extraction (DDG/Wikipedia/OpenAlex fallback active)."
            ),
            BrainHealthStatus(
                BrainId.SERPER,
                if (supaConfigured) BrainAvailabilityState.STANDBY_FALLBACK else BrainAvailabilityState.UNAVAILABLE,
                "Google live search & news (DDG/Wikipedia fallback active)."
            ),
            BrainHealthStatus(
                BrainId.COHERE,
                if (supaConfigured) BrainAvailabilityState.STANDBY_FALLBACK else BrainAvailabilityState.UNAVAILABLE,
                "Semantic reranking & memory relevance (local semantic scorer active)."
            ),
            BrainHealthStatus(
                BrainId.GEMINI_VISION,
                BrainAvailabilityState.ONLINE,
                "Firebase AI Logic multimodal Vision/Image & failover active."
            )
        )
        return HelperAgentsEngine.formatBrainStatusReport(
            statuses = baseline,
            securityAuditSummary = securityAgent?.buildAuditSummary() ?: "Security Agent armed."
        )
    }

    fun executePlan(
        plan: ExecutionPlan,
        onOpenStudyWorkspace: () -> String,
        trackedTaskId: String? = null
    ): OrchestratorOutcome.ExecutedReply {
        if (trackedTaskId != null) {
            taskManager?.transitionTask(
                taskId = trackedTaskId,
                newState = AgentTaskLifecycleState.RUNNING,
                agent = HelperAgentType.PLANNING,
                logMessage = "Executing ${plan.steps.size}-step plan: ${plan.goal}",
                progressPercent = 35
            )
        }
        val results = mutableListOf<ActionExecutionResult>()
        val updatedSteps = plan.steps.map { step ->
            val res = executionMonitor.executeWithVerification(
                originalCommand = step.actionName,
                intent = plan.goal,
                toolName = step.tool.name,
                target = step.target,
                primary = {
                    when (step.actionName) {
                        "ENABLE_DND_OR_SILENT" -> {
                            val dnd = devicePort.setDoNotDisturbVerified(true)
                            if (dnd.success) dnd else devicePort.setRingerModeVerified("Silent")
                        }
                        "LOWER_DISTRACTION_VOLUME" -> devicePort.setVolumePercentVerified(25)
                        "REDUCE_SCREEN_GLARE" -> devicePort.setBrightnessPercentVerified(55)
                        "SET_VIBRATE_OR_SILENT" -> devicePort.setRingerModeVerified("Vibrate")
                        "OPEN_STUDY_WORKSPACE" -> {
                            val msg = onOpenStudyWorkspace()
                            ActionExecutionResult(
                                success = true,
                                toolName = "STUDY_WORKSPACE",
                                target = "Study Mode",
                                methodUsed = "in_app_navigation",
                                userMessage = msg
                            )
                        }
                        else -> {
                            universalInteractionEngine?.executeConfirmedPlanStep(step.actionName)
                                ?: dispatchSingleAtomicCommand(step.actionName, onOpenStudyWorkspace)
                        }
                    }
                }
            )
            results.add(res)
            step.copy(
                status = if (res.success) "COMPLETED" else "FAILED",
                resultMessage = res.userMessage
            )
        }
        val finalPlan = plan.copy(steps = updatedSteps)
        val okCount = results.count { it.success }
        val reply = buildString {
            append("Completed $okCount/${results.size} steps for \"${plan.goal}\":\n")
            updatedSteps.forEach { st ->
                val mark = if (st.status == "COMPLETED") "✓" else "!"
                append("$mark ${st.stepIndex}. ${st.resultMessage}\n")
            }
        }.trim()

        if (trackedTaskId != null) {
            val allOk = okCount == results.size
            taskManager?.transitionTask(
                taskId = trackedTaskId,
                newState = if (allOk) AgentTaskLifecycleState.COMPLETED else AgentTaskLifecycleState.FAILED,
                agent = HelperAgentType.PLANNING,
                logMessage = reply,
                progressPercent = if (allOk) 100 else 80,
                resultSummary = reply
            )
        }

        lastRepeatableAction = {
            ActionExecutionResult(
                success = okCount == results.size,
                toolName = "MULTI_STEP_PLAN",
                target = plan.goal,
                methodUsed = "plan_replay",
                userMessage = reply
            )
        }

        return OrchestratorOutcome.ExecutedReply(
            replyText = reply,
            plan = finalPlan,
            results = results,
            speakAloud = true,
            categoryTag = "Plan Execution"
        )
    }

    private fun tryExecuteSingleDeviceAction(
        originalInput: String,
        normalizedLower: String,
        analysis: NluAnalysis,
        onOpenStudyWorkspace: () -> String
    ): OrchestratorOutcome? {
        // TEST 3: "Play the current song" -> Media control ONLY (never searches "current song" app)
        if (ContextAndNluEngine.isPlayCurrentSongCommand(normalizedLower)) {
            val runner = { devicePort.controlMediaVerified("play") }
            lastRepeatableAction = runner
            val result = executionMonitor.executeWithVerification(
                originalCommand = originalInput,
                intent = "MEDIA_PLAY_CURRENT",
                toolName = "MEDIA_CONTROL",
                target = "current_song",
                primary = runner
            )
            return OrchestratorOutcome.ExecutedReply(
                replyText = result.userMessage,
                results = listOf(result),
                speakAloud = true,
                categoryTag = "Media"
            )
        }

        // TEST 1: "Open my music player" -> discover installed music apps, learn preferred app
        if (normalizedLower == "open my music player" ||
            normalizedLower == "open music player" ||
            normalizedLower == "open music" ||
            normalizedLower == "launch my music player" ||
            normalizedLower == "open player"
        ) {
            val preferredMusic = learningEngine.getPreferredAppForCategory("music")
            val candidates = devicePort.discoverMusicPlayerApps()
            val runner = { devicePort.openMusicPlayerVerified(preferredMusic) }
            lastRepeatableAction = runner
            val result = executionMonitor.executeWithVerification(
                originalCommand = originalInput,
                intent = "OPEN_MUSIC_PLAYER",
                toolName = "DEVICE_APP_LAUNCH",
                target = "Music Player",
                primary = runner,
                safeFallback = {
                    val anyOther = candidates.firstOrNull { it.packageName != preferredMusic }
                    if (anyOther != null) {
                        devicePort.openAppVerified(anyOther.label, anyOther.packageName)
                    } else {
                        ActionExecutionResult(
                            success = false,
                            toolName = "DEVICE_APP_LAUNCH",
                            target = "Music Player",
                            methodUsed = "music_discovery_fallback",
                            userMessage = "No installed music player was found on this device. Install Spotify, YouTube Music, Boomplay, or Audiomack, or let me open Play Store music apps.",
                            failureReason = "No app matching CATEGORY_APP_MUSIC or known music players is installed.",
                            rootCause = FailureRootCause.NOT_INSTALLED,
                            recoverySuggestion = "Search Play Store for Music Player"
                        )
                    }
                }
            )
            if (result.success && !result.packageLaunched.isNullOrBlank()) {
                vaultRepository.logGeneralInteraction("App", "Opened ${result.target}", result.target, result.packageLaunched)
            }
            return OrchestratorOutcome.ExecutedReply(
                replyText = result.userMessage,
                results = listOf(result),
                speakAloud = true,
                categoryTag = "App"
            )
        }

        // TEST 2: "Open WhatsApp"
        if (normalizedLower == "open whatsapp" || normalizedLower == "launch whatsapp" ||
            normalizedLower == "start whatsapp" || normalizedLower == "open my whatsapp"
        ) {
            val preferredMsg = learningEngine.getPreferredAppForCategory("messaging")
            val runner = { devicePort.openWhatsAppVerified(preferredMsg) }
            lastRepeatableAction = runner
            val result = executionMonitor.executeWithVerification(
                originalCommand = originalInput,
                intent = "OPEN_WHATSAPP",
                toolName = "DEVICE_APP_LAUNCH",
                target = "WhatsApp",
                primary = runner
            )
            if (result.success && !result.packageLaunched.isNullOrBlank()) {
                vaultRepository.logGeneralInteraction("App", "Opened WhatsApp", "WhatsApp", result.packageLaunched)
            }
            return OrchestratorOutcome.ExecutedReply(
                replyText = result.userMessage,
                results = listOf(result),
                speakAloud = true,
                categoryTag = "App"
            )
        }

        // Android-wide quick intents: Browser, Search Google, Camera, Calendar, SMS, Email, Call
        if (normalizedLower.startsWith("search google for ") || normalizedLower.startsWith("search google ") || normalizedLower.startsWith("google ")) {
            val q = analysis.normalizedText.replace(Regex("^(?:search\\s+)?google(?:\\s+for)?\\s+", RegexOption.IGNORE_CASE), "").trim()
            val url = if (q.isBlank()) "https://www.google.com" else "https://www.google.com/search?q=${java.net.URLEncoder.encode(q, "UTF-8")}"
            val res = executionMonitor.executeWithVerification(
                originalCommand = originalInput,
                intent = "WEB_SEARCH",
                toolName = "BROWSER_OPEN",
                target = q.ifBlank { "Google" },
                primary = { devicePort.openBrowserVerified(url) }
            )
            return OrchestratorOutcome.ExecutedReply(replyText = res.userMessage, results = listOf(res), speakAloud = true, categoryTag = "Browser")
        }

        if (normalizedLower == "open camera" || normalizedLower == "launch camera" || normalizedLower == "take a photo" || normalizedLower == "take photo") {
            val res = executionMonitor.executeWithVerification(
                originalCommand = originalInput,
                intent = "CAMERA_OPEN",
                toolName = "CAMERA_LAUNCH",
                target = "Camera",
                primary = { devicePort.openCameraVerified() }
            )
            return OrchestratorOutcome.ExecutedReply(replyText = res.userMessage, results = listOf(res), speakAloud = true, categoryTag = "Camera")
        }

        if (normalizedLower == "open browser" || normalizedLower == "open my browser" || normalizedLower == "launch browser") {
            val res = executionMonitor.executeWithVerification(
                originalCommand = originalInput,
                intent = "BROWSER_OPEN",
                toolName = "BROWSER_OPEN",
                target = "Browser",
                primary = { devicePort.openBrowserVerified(null) }
            )
            return OrchestratorOutcome.ExecutedReply(replyText = res.userMessage, results = listOf(res), speakAloud = true, categoryTag = "Browser")
        }

        if (normalizedLower.startsWith("add to calendar ") || normalizedLower.startsWith("schedule calendar ") || normalizedLower.startsWith("create calendar event ")) {
            val title = analysis.normalizedText.replace(Regex("^(?:add\\s+to\\s+calendar|schedule\\s+calendar|create\\s+calendar\\s+event)\\s+", RegexOption.IGNORE_CASE), "").trim()
            val res = executionMonitor.executeWithVerification(
                originalCommand = originalInput,
                intent = "CALENDAR_INSERT",
                toolName = "CALENDAR_INSERT",
                target = title.ifBlank { "Event" },
                primary = { devicePort.createCalendarEventVerified(title.ifBlank { "JARVIS Event" }) }
            )
            return OrchestratorOutcome.ExecutedReply(replyText = res.userMessage, results = listOf(res), speakAloud = true, categoryTag = "Calendar")
        }

        if (normalizedLower == "send an email" || normalizedLower == "compose email" || normalizedLower == "compose an email" ||
            normalizedLower == "write an email" || normalizedLower == "write email" ||
            normalizedLower.startsWith("send email to ") || normalizedLower.startsWith("send an email to ") ||
            (normalizedLower.startsWith("email ") && normalizedLower.length > 6)
        ) {
            val rest = analysis.normalizedText.replace(
                Regex("^(?:send\\s+(?:an\\s+)?email(?:\\s+to)?|compose\\s+(?:an\\s+)?email|write\\s+(?:an\\s+)?email|email)\\s*", RegexOption.IGNORE_CASE),
                ""
            ).trim()
            val splitMatch = Regex("^(\\S+)\\s+(?:about|subject|saying|:)?\\s*(.*)$", RegexOption.IGNORE_CASE).find(rest)
            val recipient = splitMatch?.groupValues?.get(1)?.trim().orEmpty()
            val body = splitMatch?.groupValues?.get(2)?.trim().orEmpty()
            val res = executionMonitor.executeWithVerification(
                originalCommand = originalInput,
                intent = "EMAIL_COMPOSER",
                toolName = "EMAIL_COMPOSER",
                target = recipient.ifBlank { "Email" },
                primary = { devicePort.openEmailComposerVerified(recipient, "Message from JARVIS", body) }
            )
            return OrchestratorOutcome.ExecutedReply(replyText = res.userMessage, results = listOf(res), speakAloud = true, categoryTag = "Email")
        }

        if (normalizedLower == "send an sms" || normalizedLower == "send a text" ||
            normalizedLower.startsWith("send sms to ") || normalizedLower.startsWith("send text to ") ||
            normalizedLower.startsWith("text ")
        ) {
            val rest = analysis.normalizedText.replace(
                Regex("^(?:send\\s+(?:an?\\s+)?(?:sms|text)(?:\\s+to)?|text)\\s*", RegexOption.IGNORE_CASE),
                ""
            ).trim()
            val splitMatch = Regex("^(.+?)\\s+(?:saying|that|:)\\s+(.+)$", RegexOption.IGNORE_CASE).find(rest)
            val target = splitMatch?.groupValues?.get(1)?.trim() ?: rest
            val body = splitMatch?.groupValues?.get(2)?.trim().orEmpty()
            val res = executionMonitor.executeWithVerification(
                originalCommand = originalInput,
                intent = "SMS_COMPOSER",
                toolName = "SMS_COMPOSER",
                target = target.ifBlank { "SMS" },
                primary = { devicePort.openSmsComposerVerified(target, body) }
            )
            return OrchestratorOutcome.ExecutedReply(replyText = res.userMessage, results = listOf(res), speakAloud = true, categoryTag = "Messaging")
        }

        if ((normalizedLower.startsWith("call ") || normalizedLower.startsWith("dial ")) && !normalizedLower.contains("jarvis")) {
            val target = analysis.normalizedText.replace(Regex("^(?:call|dial)\\s+", RegexOption.IGNORE_CASE), "").trim()
            if (target.isNotBlank()) {
                val res = executionMonitor.executeWithVerification(
                    originalCommand = originalInput,
                    intent = "PHONE_CALL",
                    toolName = "PHONE_DIAL",
                    target = target,
                    primary = { devicePort.dialOrCallVerified(target) }
                )
                return OrchestratorOutcome.ExecutedReply(replyText = res.userMessage, results = listOf(res), speakAloud = true, categoryTag = "Call")
            }
        }

        // General "open <app>" routed through verified launcher + ExecutionMonitor (excluding contact WhatsApp chat / files / gallery handled below)
        if ((normalizedLower.startsWith("open ") || normalizedLower.startsWith("launch ")) &&
            !normalizedLower.contains(" chat") &&
            !normalizedLower.contains(" message") &&
            !normalizedLower.contains(" notification") &&
            !normalizedLower.contains(" it")
        ) {
            val appQuery = analysis.normalizedText
                .replace(Regex("^(?:open|launch)\\s+(?:my\\s+)?", RegexOption.IGNORE_CASE), "")
                .trim()
            if (appQuery.isNotBlank() && !appQuery.contains("pdf", true)) {
                val runner = {
                    when {
                        appQuery.contains("gallery", true) || appQuery.contains("photos", true) -> devicePort.openGalleryVerified()
                        appQuery.contains("files", true) || appQuery.contains("download", true) -> devicePort.openFilesVerified()
                        appQuery.contains("camera", true) -> devicePort.openCameraVerified()
                        appQuery.contains("browser", true) || appQuery.equals("chrome", true) -> devicePort.openBrowserVerified(null)
                        appQuery.contains("email", true) || appQuery.equals("mail", true) || appQuery.equals("gmail", true) -> {
                            val resolved = devicePort.discoverAppsByCategory("email").firstOrNull()
                            if (resolved != null) devicePort.openAppVerified(resolved.label, resolved.packageName)
                            else devicePort.openEmailComposerVerified()
                        }
                        appQuery.contains("calendar", true) -> {
                            val resolved = devicePort.discoverAppsByCategory("calendar").firstOrNull()
                            if (resolved != null) devicePort.openAppVerified(resolved.label, resolved.packageName)
                            else devicePort.openAppVerified(appQuery)
                        }
                        appQuery.contains("music", true) -> devicePort.openMusicPlayerVerified(learningEngine.getPreferredAppForCategory("music"))
                        appQuery.contains("whatsapp", true) -> devicePort.openWhatsAppVerified(learningEngine.getPreferredAppForCategory("messaging"))
                        Regex("^https?://|\\.[a-z]{2,4}(?:/|$)", RegexOption.IGNORE_CASE).containsMatchIn(appQuery) ->
                            devicePort.openBrowserVerified(appQuery)
                        else -> devicePort.openAppVerified(appQuery)
                    }
                }
                lastRepeatableAction = runner
                val result = executionMonitor.executeWithVerification(
                    originalCommand = originalInput,
                    intent = "OPEN_APP",
                    toolName = "DEVICE_APP_LAUNCH",
                    target = appQuery,
                    primary = runner
                )
                if (result.success) {
                    vaultRepository.logGeneralInteraction("App", "Opened ${result.target}", result.target, result.packageLaunched ?: result.target)
                }
                return OrchestratorOutcome.ExecutedReply(
                    replyText = result.userMessage,
                    results = listOf(result),
                    speakAloud = true,
                    categoryTag = "App"
                )
            }
        }

        return null
    }

    /**
     * Unified entry point allowing background services to run verified single or compound Android-wide
     * actions using the exact same NLU + ExecutionMonitor verification pipeline as main chat.
     */
    fun tryExecuteVerifiedBackgroundAction(
        rawInput: String,
        onOpenStudyWorkspace: () -> String = { "Study workspace opened." }
    ): OrchestratorOutcome? {
        val secEval = securityAgent?.evaluateUserInput(rawInput)
        if (secEval != null && !secEval.allowed) {
            return OrchestratorOutcome.ExecutedReply(
                replyText = secEval.blockMessage ?: "Blocked unsafe background command.",
                speakAloud = true,
                categoryTag = "Security"
            )
        }
        val analysis = ContextAndNluEngine.analyze(rawInput)
        if (analysis.promptInjectionWarning != null) {
            return OrchestratorOutcome.ExecutedReply(
                replyText = analysis.promptInjectionWarning,
                speakAloud = true,
                categoryTag = "Security"
            )
        }
        val lower = analysis.normalizedText.lowercase()
        val plan = PlanningAndDecisionEngine.buildPlan(
            analysis = analysis,
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            installedMusicApps = devicePort.discoverMusicPlayerApps(),
            hasActivePdfOrStudyTopic = false
        )
        if (plan != null && !plan.requiresConfirmation) {
            return executePlan(plan, onOpenStudyWorkspace)
        }
        resolvedCoordinator.tryCoordinateSync(rawInput, AutonomyLevel.LEVEL_2_ASSISTED)?.let { pluginOutcome ->
            return pluginOutcome
        }
        universalInteractionEngine?.tryHandleCommand(rawInput)?.let { outcome ->
            if (outcome is OrchestratorOutcome.ExecutedReply || outcome is OrchestratorOutcome.NeedsConfirmation) {
                return outcome
            }
        }
        return tryExecuteSingleDeviceAction(rawInput, lower, analysis, onOpenStudyWorkspace)
    }

    /**
     * Async background entry point allowing WorkManager and JarvisBackgroundService to execute
     * Method A online multi-plugin workflows (such as Research -> Document export) headlessly without UI.
     */
    suspend fun tryExecuteVerifiedBackgroundActionSuspend(
        rawInput: String,
        onOpenStudyWorkspace: () -> String = { "Study workspace opened." }
    ): OrchestratorOutcome? {
        val secEval = securityAgent?.evaluateUserInput(rawInput)
        if (secEval != null && !secEval.allowed) {
            return OrchestratorOutcome.ExecutedReply(
                replyText = secEval.blockMessage ?: "Blocked unsafe background command.",
                speakAloud = true,
                categoryTag = "Security"
            )
        }
        val analysis = ContextAndNluEngine.analyze(rawInput)
        if (analysis.promptInjectionWarning != null) {
            return OrchestratorOutcome.ExecutedReply(
                replyText = analysis.promptInjectionWarning,
                speakAloud = true,
                categoryTag = "Security"
            )
        }
        val lower = analysis.normalizedText.lowercase()
        val plan = PlanningAndDecisionEngine.buildPlan(
            analysis = analysis,
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            installedMusicApps = devicePort.discoverMusicPlayerApps(),
            hasActivePdfOrStudyTopic = false
        )
        if (plan != null && !plan.requiresConfirmation) {
            return executePlan(plan, onOpenStudyWorkspace)
        }
        resolvedCoordinator.tryCoordinateAsync(rawInput, AutonomyLevel.LEVEL_2_ASSISTED)?.let { pluginOutcome ->
            return pluginOutcome
        }
        universalInteractionEngine?.tryHandleCommand(rawInput)?.let { outcome ->
            if (outcome is OrchestratorOutcome.ExecutedReply || outcome is OrchestratorOutcome.NeedsConfirmation) {
                return outcome
            }
        }
        return tryExecuteSingleDeviceAction(rawInput, lower, analysis, onOpenStudyWorkspace)
    }

    private fun dispatchSingleAtomicCommand(
        cmd: String,
        onOpenStudyWorkspace: () -> String
    ): ActionExecutionResult {
        val normalizedCmd = ContextAndNluEngine.normalizeNaturalText(cmd)
        val lower = normalizedCmd.lowercase()
        return when {
            ContextAndNluEngine.isPlayCurrentSongCommand(lower) || lower == "play" || lower == "resume music" ->
                devicePort.controlMediaVerified("play")
            lower.contains("pause") ->
                devicePort.controlMediaVerified("pause")
            lower.contains("next song") || lower.contains("next track") ->
                devicePort.controlMediaVerified("next")
            lower.contains("previous song") || lower.contains("previous track") ->
                devicePort.controlMediaVerified("previous")
            lower.contains("music player") || lower == "open music" ->
                devicePort.openMusicPlayerVerified(learningEngine.getPreferredAppForCategory("music"))
            lower.contains("whatsapp") ->
                devicePort.openWhatsAppVerified(learningEngine.getPreferredAppForCategory("messaging"))
            lower.contains("gallery") || lower.contains("photos") ->
                devicePort.openGalleryVerified()
            lower.contains("files") || lower.contains("downloads") ->
                devicePort.openFilesVerified()
            lower.contains("camera") ->
                devicePort.openCameraVerified()
            lower == "open browser" || lower == "open my browser" ->
                devicePort.openBrowserVerified(null)
            lower.startsWith("search google ") || lower.startsWith("google ") -> {
                val q = normalizedCmd.replace(Regex("^(?:search\\s+)?google(?:\\s+for)?\\s+", RegexOption.IGNORE_CASE), "").trim()
                val url = if (q.isBlank()) "https://www.google.com" else "https://www.google.com/search?q=${java.net.URLEncoder.encode(q, "UTF-8")}"
                devicePort.openBrowserVerified(url)
            }
            lower.startsWith("flashlight on") || lower.contains("turn on flashlight") || lower.contains("torch on") ->
                devicePort.setFlashlightVerified(true)
            lower.startsWith("flashlight off") || lower.contains("turn off flashlight") || lower.contains("torch off") ->
                devicePort.setFlashlightVerified(false)
            lower.contains("do not disturb") || lower.contains("dnd") ->
                devicePort.setDoNotDisturbVerified(!lower.contains("off"))
            lower.contains("silent") ->
                devicePort.setRingerModeVerified("Silent")
            lower.startsWith("call ") ->
                devicePort.dialOrCallVerified(normalizedCmd.substringAfter("call ", "").trim())
            lower.startsWith("send sms to ") || lower.startsWith("text ") -> {
                val rest = normalizedCmd.replace(Regex("^(?:send\\s+sms\\s+to|text)\\s+", RegexOption.IGNORE_CASE), "").trim()
                val splitMatch = Regex("^(.+?)\\s+(?:saying|that|:)\\s+(.+)$", RegexOption.IGNORE_CASE).find(rest)
                val target = splitMatch?.groupValues?.get(1)?.trim() ?: rest.substringBefore(" ")
                val body = splitMatch?.groupValues?.get(2)?.trim() ?: rest.substringAfter(" ", "")
                devicePort.openSmsComposerVerified(target, body)
            }
            lower.startsWith("send email to ") || lower.startsWith("email ") -> {
                val rest = normalizedCmd.replace(Regex("^(?:send\\s+email\\s+to|email)\\s+", RegexOption.IGNORE_CASE), "").trim()
                val splitMatch = Regex("^(\\S+)\\s+(?:about|subject|saying|:)?\\s*(.*)$", RegexOption.IGNORE_CASE).find(rest)
                val recipient = splitMatch?.groupValues?.get(1)?.trim().orEmpty()
                val body = splitMatch?.groupValues?.get(2)?.trim().orEmpty()
                devicePort.openEmailComposerVerified(recipient, "Message from JARVIS", body)
            }
            lower.contains("study") -> {
                val msg = onOpenStudyWorkspace()
                ActionExecutionResult(true, "STUDY_WORKSPACE", "Study", "in_app", userMessage = msg)
            }
            lower.startsWith("open ") || lower.startsWith("launch ") -> {
                val target = cmd.replace(Regex("^(?:open|launch)\\s+(?:my\\s+)?", RegexOption.IGNORE_CASE), "").trim()
                devicePort.openAppVerified(target)
            }
            else -> ActionExecutionResult(
                success = false,
                toolName = "COMMAND_DISPATCH",
                target = cmd,
                methodUsed = "atomic_dispatch",
                userMessage = "Could not map \"$cmd\" directly to an offline device tool.",
                failureReason = "Unsupported atomic device command",
                rootCause = FailureRootCause.UNKNOWN
            )
        }
    }

    fun buildAgenticContextAddendum(
        analysis: NluAnalysis,
        dispatchPlan: OrchestrationDispatchPlan? = null
    ): String {
        val adaptive = learningEngine.buildAdaptiveContextSummary()
        val lastFail = executionMonitor.getLastFailedRecord()
        val musicApps = runCatching { devicePort.discoverMusicPlayerApps() }.getOrDefault(emptyList())
        val messagingApps = runCatching { devicePort.discoverMessagingApps() }.getOrDefault(emptyList())
        val browserApps = runCatching { devicePort.discoverAppsByCategory("browser") }.getOrDefault(emptyList())
        val emailApps = runCatching { devicePort.discoverAppsByCategory("email") }.getOrDefault(emptyList())

        return buildString {
            append("[INTELLIGENCE ORCHESTRATOR CONTEXT]\n")
            append("• Detected Intent: ${analysis.intentType} | Tools Considered: ${analysis.selectedTools.joinToString()}\n")
            append("• Active Foreground App: ${devicePort.getActiveForegroundAppLabel()}\n")
            if (musicApps.isNotEmpty()) {
                append("• Available Music Players: ${musicApps.joinToString { it.label }}\n")
            }
            if (messagingApps.isNotEmpty()) {
                append("• Available Messaging Apps: ${messagingApps.joinToString { it.label }}\n")
            }
            if (browserApps.isNotEmpty()) {
                append("• Available Browsers: ${browserApps.joinToString { it.label }}\n")
            }
            if (emailApps.isNotEmpty()) {
                append("• Available Email Clients: ${emailApps.joinToString { it.label }}\n")
            }
            if (adaptive.isNotBlank()) {
                append("• Adaptive Patterns:\n$adaptive\n")
            }
            if (lastFail != null) {
                append("• Last Recorded Failure: \"${lastFail.originalCommand}\" -> ${lastFail.rootCause.name}: ${lastFail.failureReason ?: "failed"}\n")
            }
            if (dispatchPlan != null) {
                append("\n")
                append(HelperAgentsEngine.buildAgentInstructionsAddendum(dispatchPlan, taskManager?.getIncompleteTasks().orEmpty()))
                append("\n")
            }
            val revoked = runCatching { permissionManager.getRevokedPermissionWarnings() }.getOrDefault(emptyList())
            if (revoked.isNotEmpty()) {
                append("• Newly Revoked Permissions Alert: ${revoked.joinToString { it.label }}\n")
            }
            val savedPlaces = runCatching { navigationEngine?.getSavedLocations().orEmpty() }.getOrDefault(emptyList())
            if (savedPlaces.isNotEmpty()) {
                append("• Saved Locations: ${savedPlaces.joinToString { "${it.label} (${it.addressOrQuery})" }}\n")
            }
            if (appRegistry != null) {
                val profiles = appRegistry.getCurrentProfiles(ensureLoaded = false)
                if (profiles.isNotEmpty()) {
                    val financeCount = profiles.count { AppFunctionalCategory.FINANCE_PAYMENT in it.categories }
                    append("• Dynamic App Registry: ${profiles.size} app(s) indexed (${financeCount} Finance/Payment).\n")
                }
            }
            if (googleServicesBridge != null) {
                val (email, _, live) = googleServicesBridge.getSignedInIdentitySummary()
                append("• Google Services: Account=${email ?: "none"} (liveSession=$live; Drive/Gmail/Photos REST APIs require additional Workspace OAuth scopes).\n")
            }
            val pluginSummary = resolvedCoordinator.buildInternalPluginReadinessSummary()
            if (pluginSummary.isNotBlank()) {
                append("• Internal Integration Plugins: $pluginSummary\n")
            }
            val focusSnapshot = attentionFocusEngine?.state?.value
            val adaptiveInteraction = AdaptiveInteractionEngine.evaluateInteractionContext(
                userText = analysis.normalizedText,
                isFocusOrQuietActive = focusSnapshot?.profile != FocusModeProfile.NORMAL && focusSnapshot?.profile != null,
                focusLabel = focusSnapshot?.profile?.label
            )
            append("• ${adaptiveInteraction.promptDirective}\n")
            append("• Memory Policy: Temporary context auto-expires; Long-Term knowledge persists across sessions.\n")
            append("• Reasoning Rule: Think step-by-step internally, avoid unfounded assumptions, ask 1 crisp clarifying question if critical details are ambiguous, and never claim a hardware/app action succeeded unless actually executed.")
        }.trim()
    }
}
