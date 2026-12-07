package com.example.intelligence

import com.example.data.JarvisMathEngine
import com.example.viewmodel.JarvisResearchClassifier
import java.util.Locale

/**
 * Unified 8-Helper-Agent Routing & Collaboration Engine coordinated by IntelligenceOrchestrator.
 * Selects the optimal combination of the 5 specialized brains + 8 helper roles for ANY user interaction
 * (chat, study, math, engineering, research, coding, vision, planning, device actions, diagnostics).
 */
object HelperAgentsEngine {

    val SYSTEM_CHANGELOG = listOf(
        SystemVersionChangelogEntry(
            versionCode = "JARVIS-v5.0-MultiBrain",
            component = "Central Orchestrator (5 Brains + 8 Agents)",
            changeSummary = "Unified Groq, OpenRouter, Tavily, Serper, Cohere, and Gemini Vision/Failover behind IntelligenceOrchestrator.",
            compatibilityNote = "Compatible with existing Study Mode (v1/v2.1), Voice, Autopilot, Firebase Firestore, and Supabase Vault.",
            rollbackPoint = "Single-brain Study/Gemini fallback preserved automatically on 404/network failure."
        ),
        SystemVersionChangelogEntry(
            versionCode = "JARVIS-v4.2-StudyAndVoice",
            component = "Study V2 + Tap-to-Wake Orb",
            changeSummary = "Added bit-by-bit Socratic Study 2.1, strict grading, and low-latency tap-once listening.",
            compatibilityNote = "Preserved all Learn routes, PDF extractor, and Android 14/16 foreground policies.",
            rollbackPoint = "Baseline prior to Multi-Brain upgrade"
        )
    )

    fun classifyAndRoute(
        rawInput: String,
        hasAttachedImage: Boolean = false,
        isScreenSharingActive: Boolean = false,
        inStudyMode: Boolean = false
    ): OrchestrationDispatchPlan {
        val clean = rawInput.trim()
        val lower = clean.lowercase(Locale.ROOT)

        val isBrainInventory = isBrainAvailabilityQuery(lower)
        val isToolsInventory = isToolsCapabilityQuery(lower)
        val isDiagnostics = isSystemDiagnosticsQuery(lower)
        val isRememberProject = isRememberProjectCommand(lower)

        val isCoding = isCodingOrDebuggingTask(lower)
        val mathCheck = if (!hasAttachedImage) JarvisMathEngine.evaluateQuery(clean) else null
        val isDataOrMath = mathCheck != null || isDataAnalysisTask(lower)
        val isDeepEngineeringOrReasoning = isComplexReasoningOrEngineering(lower) || isDataOrMath || isCoding
        val isPlanning = isPlanningAndExecutionTask(lower)
        val isResearch = !hasAttachedImage && (
            JarvisResearchClassifier.needsOnlineResearch(clean) ||
                (inStudyMode && JarvisResearchClassifier.needsStudyResearch(clean))
            )

        val helperAgents = mutableListOf<HelperAgentType>()
        helperAgents.add(HelperAgentType.SECURITY)

        if (hasAttachedImage || (isScreenSharingActive && lower.contains("screen"))) {
            helperAgents.add(HelperAgentType.VISION)
        }
        if (isDiagnostics || isBrainInventory || isToolsInventory) {
            helperAgents.add(HelperAgentType.SYSTEM)
        }
        if (isResearch) {
            helperAgents.add(HelperAgentType.RESEARCH)
        }
        if (isCoding) {
            helperAgents.add(HelperAgentType.CODING)
        }
        if (isDataOrMath) {
            helperAgents.add(HelperAgentType.DATA)
        }
        if (isPlanning || isRememberProject) {
            helperAgents.add(HelperAgentType.PLANNING)
        }
        if (isDeepEngineeringOrReasoning || inStudyMode || helperAgents.size == 1) {
            helperAgents.add(HelperAgentType.REASONING)
        }

        val primaryBrain = when {
            hasAttachedImage -> BrainId.GEMINI_VISION
            isResearch -> BrainId.TAVILY
            isCoding || isDataOrMath || isPlanning || isDeepEngineeringOrReasoning || (inStudyMode && clean.length > 55) ->
                BrainId.OPENROUTER
            else -> BrainId.GROQ
        }

        val verifiedCalcContext = if (mathCheck != null) {
            buildString {
                append("[VERIFIED DATA AGENT COMPUTATION]\n")
                append("Title: ${mathCheck.title}\n")
                append("Formula: ${mathCheck.formulaUsed}\n")
                append("Inputs: ${mathCheck.inputSummary}\n")
                append("Steps:\n")
                mathCheck.stepByStepExplanation.forEach { append("- $it\n") }
                append("Verified Final Answer: ${mathCheck.outputValue}")
            }
        } else ""

        val statusBanner = when {
            hasAttachedImage -> "Vision Agent analyzing image..."
            isDiagnostics || isBrainInventory -> "System Agent running live brain & hardware checks..."
            isResearch -> "Research Agent querying Tavily, Serper & Cohere..."
            isCoding -> "Coding Agent analyzing with OpenRouter..."
            isDataOrMath -> "Data Agent verifying math & reasoning..."
            isPlanning -> "Planning Agent structuring workflow..."
            primaryBrain == BrainId.OPENROUTER -> "Reasoning Agent thinking deeply..."
            else -> "JARVIS thinking..."
        }

        return OrchestrationDispatchPlan(
            primaryBrain = primaryBrain,
            helperAgents = helperAgents.distinct(),
            statusBannerText = statusBanner,
            shouldUseWebResearch = isResearch,
            isDeepResearch = isResearch && (lower.contains("research") || lower.contains("latest") || lower.contains("compare") || lower.contains("deep")),
            isCodingTask = isCoding,
            isDataOrMathTask = isDataOrMath,
            isPlanningGoal = isPlanning,
            isSystemDiagnosticsQuery = isDiagnostics,
            isBrainInventoryQuery = isBrainInventory,
            isToolsInventoryQuery = isToolsInventory,
            isVisionTask = hasAttachedImage,
            isRememberProjectRequest = isRememberProject,
            verifiedCalculationContext = verifiedCalcContext
        )
    }

    fun buildAgentInstructionsAddendum(
        plan: OrchestrationDispatchPlan,
        incompleteTasks: List<AgentTaskRecord>
    ): String {
        val sb = StringBuilder()
        sb.append("[CENTRAL MULTI-BRAIN ORCHESTRATOR]\n")
        sb.append("• Primary Brain Selected: ${plan.primaryBrain.displayName} (${plan.primaryBrain.specialty})\n")
        sb.append("• Active Helper Agents: ${plan.helperAgents.joinToString(", ") { it.label }}\n")

        if (plan.isCodingTask) {
            sb.append("• CODING AGENT DIRECTIVE: Inspect any provided code/stacktrace carefully, diagnose the exact root cause, give safe verified fixes & test steps, and never fabricate file contents or behavior.\n")
        }
        if (plan.isDataOrMathTask) {
            sb.append("• DATA AGENT DIRECTIVE: Present clear formulas, units, assumptions, and double-check every arithmetic/statistical calculation before answering.\n")
        }
        if (plan.verifiedCalculationContext.isNotBlank()) {
            sb.append("${plan.verifiedCalculationContext}\n")
        }
        if (plan.isPlanningGoal) {
            sb.append("• PLANNING AGENT DIRECTIVE: Break the goal into ordered milestones, dependencies, priorities, verification checks, and concrete next steps.\n")
        }
        if (incompleteTasks.isNotEmpty()) {
            val activeSummary = incompleteTasks.take(3).joinToString("; ") { "${it.title} [${it.state.name} ${it.progressPercent}%]" }
            sb.append("• Tracked Incomplete Tasks: $activeSummary\n")
        }
        return sb.toString().trim()
    }

    fun formatToolsCapabilityReport(): String {
        return buildString {
            append("**JARVIS Capabilities & Active Agents (8 Helpers • 5 Brains + Multimodal Vision)**\n")
            append("• **Brains:** Groq (fast chat), OpenRouter (deep reasoning/coding/math), Tavily (deep web research), Serper (Google Search & News), Cohere (semantic memory & reranking), Gemini (Vision, screen & image creation).\n")
            append("• **8 Helper Agents:** Research, Reasoning, Coding, Planning, Data (verified engineering/math), System (diagnostics & changelog), Vision (strictly multimodal), and Security (injection & secret guard).\n")
            append("• **Device & Study Tools:** Android app launch, media playback, DND/volume/brightness, notifications/WhatsApp watcher, Study 1.0/2.1, PDFs, Quizzes/Exams, persistent Memory, and Autopilot.")
        }
    }

    fun formatBrainStatusReport(
        statuses: List<BrainHealthStatus>,
        securityAuditSummary: String
    ): String {
        val online = statuses.count { it.state == BrainAvailabilityState.ONLINE }
        return buildString {
            append("**JARVIS Multi-Brain Live Availability ($online/${statuses.size} Direct Online)**\n")
            statuses.forEach { st ->
                val badge = when (st.state) {
                    BrainAvailabilityState.ONLINE -> "ONLINE"
                    BrainAvailabilityState.DEGRADED -> "DEGRADED"
                    BrainAvailabilityState.STANDBY_FALLBACK -> "FALLBACK READY"
                    BrainAvailabilityState.UNAVAILABLE -> "UNAVAILABLE"
                }
                val lat = if (st.latencyMs > 0L) " (${st.latencyMs}ms)" else ""
                append("• **${st.brain.displayName}** [$badge]$lat: ${st.detail}\n")
            }
            append("• **Security Agent**: $securityAuditSummary")
        }.trim()
    }

    private fun isSystemDiagnosticsQuery(lower: String): Boolean {
        if (lower.startsWith("what is ") || lower.startsWith("explain ")) return false
        return lower.contains("check all your systems") ||
            lower.contains("check your systems") ||
            lower.contains("check all systems") ||
            lower.contains("run your diagnostics") ||
            lower.contains("run diagnostics") ||
            lower.contains("system diagnostics") ||
            lower.contains("self-diagnostic") ||
            lower.contains("self diagnostic") ||
            lower.contains("system health") ||
            lower.contains("system status")
    }

    private fun isBrainAvailabilityQuery(lower: String): Boolean {
        return (lower.contains("which") || lower.contains("what") || lower.contains("check") || lower.contains("status")) &&
            (lower.contains("brains") || lower.contains("brain ") || lower.contains("groq") ||
                lower.contains("openrouter") || lower.contains("tavily") || lower.contains("serper") || lower.contains("cohere"))
    }

    private fun isToolsCapabilityQuery(lower: String): Boolean {
        return lower.contains("what tools can you use") ||
            lower.contains("what can you do") ||
            lower.contains("your capabilities") ||
            lower.contains("which agents") ||
            lower.contains("list your tools")
    }

    private fun isRememberProjectCommand(lower: String): Boolean {
        return lower.contains("remember my current project") ||
            lower.contains("remember this project") ||
            lower.contains("save my current project") ||
            lower.contains("track my project")
    }

    private fun isCodingOrDebuggingTask(lower: String): Boolean {
        val cues = listOf(
            "debug ", "fix bug", "stacktrace", "stack trace", "exception", "compile error",
            "refactor", "architecture", "kotlin", "python", "typescript", "javascript", "sql",
            "edge function", "code review", "unit test", "write a function", "write code",
            "implement ", "algorithm", "nullpointer", "crash", "gradle", "android app"
        )
        return cues.any { lower.contains(it) }
    }

    private fun isDataAnalysisTask(lower: String): Boolean {
        val cues = listOf(
            "calculate", "compute", "solve ", "equation", "formula", "integrate", "differentiate",
            "statistics", "mean", "median", "standard deviation", "spreadsheet", "csv",
            "budget", "expense summary", "compare ", "convert ", "efficiency", "stress",
            "strain", "reynolds", "bernoulli", "thermodynamic", "carnot", "heat transfer",
            "torque", "power", "pressure", "newton"
        )
        return cues.any { lower.contains(it) }
    }

    private fun isComplexReasoningOrEngineering(lower: String): Boolean {
        val cues = listOf(
            "complicated", "complex", "engineering problem", "first principles", "derive",
            "proof", "analyze", "analyse", "trade-off", "tradeoff", "compare possible",
            "why does", "step by step", "how does", "design a system", "critical thinking"
        )
        return cues.any { lower.contains(it) } || lower.length > 140
    }

    private fun isPlanningAndExecutionTask(lower: String): Boolean {
        return lower.contains("plan and execute") ||
            lower.contains("create a plan") ||
            lower.contains("make a plan") ||
            lower.contains("project plan") ||
            lower.contains("break this down into steps") ||
            lower.contains("roadmap") ||
            lower.contains("milestones")
    }
}
