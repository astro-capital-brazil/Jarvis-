package com.example.intelligence

import java.util.UUID

/**
 * The specialized AI Brains managed by JARVIS's Central Intelligence Orchestrator.
 * Secrets for the 5 external brains reside exclusively in Supabase Edge Function secrets.
 */
enum class BrainId(
    val displayName: String,
    val specialty: String,
    val secretEnvName: String
) {
    GROQ(
        displayName = "Groq",
        specialty = "Fast conversational responses, classification & low-latency Q&A",
        secretEnvName = "GROQ_API_KEY"
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        specialty = "Deep reasoning, math, engineering, coding, architecture & planning",
        secretEnvName = "OPENROUTER_API_KEY"
    ),
    TAVILY(
        displayName = "Tavily",
        specialty = "Web research, source discovery & URL content extraction",
        secretEnvName = "TAVILY_API_KEY"
    ),
    SERPER(
        displayName = "Serper",
        specialty = "Google web search, current news & factual lookup",
        secretEnvName = "SERPER_API_KEY"
    ),
    COHERE(
        displayName = "Cohere",
        specialty = "Semantic understanding, memory retrieval & passage reranking",
        secretEnvName = "COHERE_API_KEY"
    ),
    GEMINI_VISION(
        displayName = "Gemini Multimodal",
        specialty = "Vision/camera/screen analysis, image generation & resilient cloud failover",
        secretEnvName = "FIREBASE_AI_LOGIC"
    )
}

/**
 * The 8 specialized helper agents (coordinated internal roles, not disconnected chatbots).
 */
enum class HelperAgentType(
    val label: String,
    val primaryBrain: BrainId,
    val secondaryBrain: BrainId?
) {
    RESEARCH("Research Agent", BrainId.TAVILY, BrainId.SERPER),
    REASONING("Reasoning Agent", BrainId.OPENROUTER, BrainId.GROQ),
    CODING("Coding Agent", BrainId.OPENROUTER, BrainId.GROQ),
    PLANNING("Planning Agent", BrainId.OPENROUTER, BrainId.GROQ),
    DATA("Data Agent", BrainId.OPENROUTER, BrainId.GROQ),
    SYSTEM("System Agent", BrainId.GROQ, BrainId.COHERE),
    VISION("Vision Agent", BrainId.GEMINI_VISION, null),
    SECURITY("Security Agent", BrainId.GROQ, BrainId.COHERE)
}

enum class BrainAvailabilityState {
    ONLINE,
    DEGRADED,
    STANDBY_FALLBACK,
    UNAVAILABLE
}

data class BrainHealthStatus(
    val brain: BrainId,
    val state: BrainAvailabilityState,
    val detail: String,
    val latencyMs: Long = 0L,
    val endpointSlug: String? = null,
    val checkedAtMillis: Long = System.currentTimeMillis()
)

enum class AgentTaskLifecycleState {
    PENDING,
    PLANNING,
    RUNNING,
    WAITING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class AgentTaskLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val agent: HelperAgentType,
    val brain: BrainId?,
    val message: String,
    val success: Boolean = true,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class AgentTaskRecord(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val goal: String,
    val state: AgentTaskLifecycleState = AgentTaskLifecycleState.PENDING,
    val assignedAgents: List<HelperAgentType> = emptyList(),
    val brainsUsed: List<BrainId> = emptyList(),
    val progressPercent: Int = 0,
    val resultSummary: String = "",
    val errorNote: String = "",
    val logs: List<AgentTaskLogEntry> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class SecurityAuditEntry(
    val id: String = UUID.randomUUID().toString(),
    val category: String,
    val severity: String, // "INFO" | "WARN" | "BLOCKED"
    val summary: String,
    val allowed: Boolean,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class SystemVersionChangelogEntry(
    val versionCode: String,
    val component: String,
    val changeSummary: String,
    val compatibilityNote: String,
    val rollbackPoint: String,
    val requiresApprovalForUpdate: Boolean = false
)

data class OrchestrationDispatchPlan(
    val primaryBrain: BrainId,
    val helperAgents: List<HelperAgentType>,
    val statusBannerText: String,
    val shouldUseWebResearch: Boolean = false,
    val isDeepResearch: Boolean = false,
    val isCodingTask: Boolean = false,
    val isDataOrMathTask: Boolean = false,
    val isPlanningGoal: Boolean = false,
    val isSystemDiagnosticsQuery: Boolean = false,
    val isBrainInventoryQuery: Boolean = false,
    val isToolsInventoryQuery: Boolean = false,
    val isVisionTask: Boolean = false,
    val isRememberProjectRequest: Boolean = false,
    val verifiedCalculationContext: String = ""
)
