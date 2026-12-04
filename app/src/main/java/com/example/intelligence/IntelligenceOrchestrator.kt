package com.example.intelligence

import com.example.data.JarvisMemoryManager
import com.example.data.JarvisVaultRepository
import com.example.hardware.JarvisNotificationListenerService
import com.example.hardware.JarvisPermissionManager
import com.example.hardware.JarvisSpeechManager
import java.util.UUID

/**
 * Central Intelligence Orchestration System uniting NLU, Context Memory, Planning,
 * Capability Verification, Verified Device Control, Adaptive Learning, and ExecutionMonitor.
 */
class IntelligenceOrchestrator(
    private val devicePort: JarvisDevicePort,
    private val vaultRepository: JarvisVaultRepository,
    private val memoryManager: JarvisMemoryManager,
    private val learningEngine: AdaptiveLearningEngine,
    private val executionMonitor: ExecutionMonitor,
    private val speechManager: JarvisSpeechManager,
    private val permissionManager: JarvisPermissionManager
) {
    private var lastRepeatableAction: (() -> ActionExecutionResult)? = null

    fun processCommand(
        rawInput: String,
        autonomyLevel: AutonomyLevel,
        hasActivePdfOrStudyTopic: Boolean,
        onOpenStudyWorkspace: () -> String,
        onRunFullDiagnosticsText: () -> String
    ): OrchestratorOutcome {
        val lastAny = executionMonitor.getLastRecord()
        val lastFail = executionMonitor.getLastFailedRecord()
        val foregroundLabel = devicePort.getActiveForegroundAppLabel()

        val analysis = ContextAndNluEngine.analyze(
            rawInput = rawInput,
            lastRecord = lastAny,
            lastFailedRecord = lastFail,
            activeForegroundApp = foregroundLabel
        )

        // 1. Prompt-injection / malicious instruction guard
        analysis.promptInjectionWarning?.let { warning ->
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

        // 6. Self-Diagnostic Request
        if (analysis.isDiagnosticInquiry) {
            val reportText = onRunFullDiagnosticsText()
            return OrchestratorOutcome.ExecutedReply(
                replyText = reportText,
                speakAloud = true,
                categoryTag = "Diagnostics"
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
            if (plan.requiresConfirmation && !plan.confirmationPrompt.isNullOrBlank()) {
                val pending = PendingActionConfirmation(
                    id = plan.planId,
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
                return OrchestratorOutcome.ExecutedReply(
                    replyText = suggestion,
                    plan = plan,
                    speakAloud = true,
                    categoryTag = "Autonomy L1"
                )
            }
            return executePlan(plan, onOpenStudyWorkspace)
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

        // 9. Otherwise delegate to AI Reasoning + Memory + Adaptive Context
        return OrchestratorOutcome.DelegateToReasoningAi(
            analysis = analysis,
            reasoningContextAddendum = buildAgenticContextAddendum(analysis)
        )
    }

    fun executePlan(
        plan: ExecutionPlan,
        onOpenStudyWorkspace: () -> String
    ): OrchestratorOutcome.ExecutedReply {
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
                        else -> dispatchSingleAtomicCommand(step.actionName, onOpenStudyWorkspace)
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
            // Ask only if multiple non-learned options exist and the prompt is explicitly choosing, or use best candidate cleanly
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
                        appQuery.contains("files", true) -> devicePort.openFilesVerified()
                        appQuery.contains("music", true) -> devicePort.openMusicPlayerVerified(learningEngine.getPreferredAppForCategory("music"))
                        appQuery.contains("whatsapp", true) -> devicePort.openWhatsAppVerified(learningEngine.getPreferredAppForCategory("messaging"))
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

    private fun dispatchSingleAtomicCommand(
        cmd: String,
        onOpenStudyWorkspace: () -> String
    ): ActionExecutionResult {
        val lower = ContextAndNluEngine.normalizeNaturalText(cmd).lowercase()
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
            lower.contains("files") ->
                devicePort.openFilesVerified()
            lower.contains("do not disturb") || lower.contains("dnd") ->
                devicePort.setDoNotDisturbVerified(!lower.contains("off"))
            lower.contains("silent") ->
                devicePort.setRingerModeVerified("Silent")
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

    fun buildAgenticContextAddendum(analysis: NluAnalysis): String {
        val adaptive = learningEngine.buildAdaptiveContextSummary()
        val lastFail = executionMonitor.getLastFailedRecord()
        val musicApps = runCatching { devicePort.discoverMusicPlayerApps() }.getOrDefault(emptyList())
        val messagingApps = runCatching { devicePort.discoverMessagingApps() }.getOrDefault(emptyList())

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
            if (adaptive.isNotBlank()) {
                append("• Adaptive Patterns:\n$adaptive\n")
            }
            if (lastFail != null) {
                append("• Last Recorded Failure: \"${lastFail.originalCommand}\" -> ${lastFail.rootCause.name}: ${lastFail.failureReason ?: "failed"}\n")
            }
            append("• Reasoning Rule: Think step-by-step internally, avoid unfounded assumptions, ask 1 crisp clarifying question if critical details are ambiguous, and never claim a hardware/app action succeeded unless actually executed.")
        }.trim()
    }
}
