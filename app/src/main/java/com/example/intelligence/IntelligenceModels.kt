package com.example.intelligence

enum class AutonomyLevel(
    val level: Int,
    val label: String,
    val description: String
) {
    LEVEL_1_SUGGESTION(
        level = 1,
        label = "L1 Suggest",
        description = "Suggestion Mode — identifies opportunities and recommends actions without auto-executing."
    ),
    LEVEL_2_ASSISTED(
        level = 2,
        label = "L2 Assisted",
        description = "Assisted Mode — prepares actions and asks for confirmation before executing."
    ),
    LEVEL_3_APPROVED(
        level = 3,
        label = "L3 Approved",
        description = "Approved Autonomy — runs pre-authorized low-risk actions (class silent, idle radio cleanup); never auto-sends messages, deletes files, or spends money."
    );

    companion object {
        fun fromRaw(raw: String?): AutonomyLevel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LEVEL_3_APPROVED
    }
}

enum class ToolCategory {
    DEVICE_APP_LAUNCH,
    MEDIA_CONTROL,
    SYSTEM_SETTING,
    MEMORY_RETRIEVAL,
    WEB_RESEARCH,
    STUDY_PDF,
    AUTOPILOT,
    DIAGNOSTICS,
    REASONING_CHAT,
    MULTI_STEP_PLAN,
    SCHEDULING,
    COMMUNICATION,
    CONTACTS,
    NAVIGATION_LOCATION,
    CROSS_DEVICE,
    AMBIENT_MONITORING,
    PERMISSION_AUDIT
}

enum class FailureRootCause {
    NONE,
    NOT_INSTALLED,
    PERMISSION_DENIED,
    UNAVAILABLE_HARDWARE,
    ACTIVITY_NOT_FOUND,
    AMBIGUOUS_TARGET,
    NO_ACTIVE_MEDIA_SESSION,
    NETWORK_OFFLINE,
    USER_CANCELLED,
    UNKNOWN
}

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val categories: Set<String> = emptySet()
)

data class ActionExecutionResult(
    val success: Boolean,
    val toolName: String,
    val target: String,
    val methodUsed: String = "",
    val packageLaunched: String? = null,
    val userMessage: String,
    val failureReason: String? = null,
    val rootCause: FailureRootCause = FailureRootCause.NONE,
    val alternativeAttempted: String? = null,
    val alternativeSucceeded: Boolean = false,
    val recoverySuggestion: String? = null,
    val requiresClarification: Boolean = false,
    val clarificationOptions: List<String> = emptyList(),
    val timestampMillis: Long = System.currentTimeMillis()
)

data class ExecutionRecord(
    val id: String,
    val originalCommand: String,
    val intent: String,
    val toolName: String,
    val target: String,
    val parameters: Map<String, String> = emptyMap(),
    val success: Boolean,
    val methodUsed: String,
    val failureReason: String? = null,
    val rootCause: FailureRootCause = FailureRootCause.NONE,
    val alternativeTried: String? = null,
    val userMessage: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class PlanStep(
    val stepIndex: Int,
    val tool: ToolCategory,
    val actionName: String,
    val target: String,
    val rationale: String,
    val lowRisk: Boolean = true,
    val requiresConfirmation: Boolean = false,
    val status: String = "PENDING",
    val resultMessage: String = ""
)

data class ExecutionPlan(
    val planId: String,
    val goal: String,
    val originalCommand: String,
    val steps: List<PlanStep>,
    val requiresConfirmation: Boolean = false,
    val confirmationPrompt: String? = null
)

data class PendingActionConfirmation(
    val id: String,
    val title: String,
    val prompt: String,
    val plan: ExecutionPlan,
    val category: String = "GENERAL",
    val actionType: String = "",
    val recipientHint: String = "",
    val metadata: Map<String, String> = emptyMap(),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val expiresAtMillis: Long = createdAtMillis + 15 * 60_000L
)

data class PendingResolutionResult(
    val matchedPending: PendingActionConfirmation? = null,
    val isApprove: Boolean = false,
    val isReject: Boolean = false,
    val ambiguityPrompt: String? = null
)

data class AutopilotProposal(
    val id: String,
    val title: String,
    val summary: String,
    val actionsDescription: List<String>,
    val turnOffMobileData: Boolean = false,
    val turnOffWifi: Boolean = false,
    val turnOffBluetooth: Boolean = false,
    val turnOffTorch: Boolean = false,
    val turnOffHotspot: Boolean = false,
    val desiredRingerMode: String? = null,
    val newActiveSilentCourse: String? = null,
    val requiresConfirmation: Boolean = true
)

data class NluAnalysis(
    val originalText: String,
    val normalizedText: String,
    val intentType: String,
    val selectedTools: List<ToolCategory>,
    val extractedTargets: List<String> = emptyList(),
    val isCompound: Boolean = false,
    val subCommands: List<String> = emptyList(),
    val isAnaphoricRepeat: Boolean = false,
    val isFailureInquiry: Boolean = false,
    val isDiagnosticInquiry: Boolean = false,
    val isStudyPrepGoal: Boolean = false,
    val isSensitiveAction: Boolean = false,
    val ambiguityQuestion: String? = null,
    val contradictionNote: String? = null,
    val promptInjectionWarning: String? = null,
    val confidence: Float = 1.0f,
    val indirectIntentCategory: String? = null,
    val isConfirmationPhrase: Boolean = false,
    val isRejectionPhrase: Boolean = false,
    val confirmationTargetHint: String? = null,
    val languageHint: String = "en"
)

sealed interface OrchestratorOutcome {
    data class ExecutedReply(
        val replyText: String,
        val plan: ExecutionPlan? = null,
        val results: List<ActionExecutionResult> = emptyList(),
        val speakAloud: Boolean = true,
        val categoryTag: String = "Intelligence"
    ) : OrchestratorOutcome

    data class NeedsConfirmation(
        val pending: PendingActionConfirmation,
        val displayMessage: String
    ) : OrchestratorOutcome

    data class ClarifyFirst(
        val question: String,
        val options: List<String> = emptyList()
    ) : OrchestratorOutcome

    data class DelegateToReasoningAi(
        val analysis: NluAnalysis,
        val reasoningContextAddendum: String,
        val dispatchPlan: OrchestrationDispatchPlan? = null
    ) : OrchestratorOutcome
}
