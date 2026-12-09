package com.example.intelligence

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Part 3 — Unified 6 Core Abilities powering every JARVIS interaction:
 * THINK -> SEE -> UNDERSTAND -> DECIDE -> ACT -> EVOLVE.
 */
enum class CoreCognitiveAbility(
    val label: String,
    val roleDescription: String
) {
    THINK("THINK", "Multi-brain reasoning, causal synthesis, and math verification"),
    SEE("SEE", "Permitted screen, camera, PDF, and audio perception"),
    UNDERSTAND("UNDERSTAND", "Intent, emotion, cultural/dialect nuance, and memory retrieval"),
    DECIDE("DECIDE", "Trade-off evaluation, risk scoring, uncertainty & approval gating"),
    ACT("ACT", "Verified Android device/web/mission/world execution"),
    EVOLVE("EVOLVE", "Outcome feedback, adaptive habit learning, and failure avoidance")
}

data class DecisionOption(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val advantages: List<String> = emptyList(),
    val disadvantages: List<String> = emptyList(),
    val estimatedConfidencePercent: Int = 75,
    val riskTier: String = "LOW", // "LOW" | "MEDIUM" | "HIGH"
    val reversible: Boolean = true
) {
    fun score(): Int {
        val riskPenalty = when (riskTier.uppercase()) {
            "HIGH" -> 35
            "MEDIUM" -> 12
            else -> 0
        }
        val reversibilityBonus = if (reversible) 10 else -15
        val utilityDelta = (advantages.size * 6) - (disadvantages.size * 5)
        return (estimatedConfidencePercent + reversibilityBonus + utilityDelta - riskPenalty)
            .coerceIn(0, 100)
    }
}

data class DecisionEvaluation(
    val goal: String,
    val selectedOption: DecisionOption,
    val alternatives: List<DecisionOption>,
    val requiresConfirmation: Boolean,
    val confirmationReason: String?,
    val uncertaintyNote: String,
    val rationale: String
)

data class CognitiveTraceRecord(
    val id: String = UUID.randomUUID().toString(),
    val ability: CoreCognitiveAbility,
    val summary: String,
    val confidencePercent: Int,
    val uncertaintyNote: String = "",
    val durationMs: Long = 0L,
    val timestampMillis: Long = System.currentTimeMillis()
)

class CognitiveLoopCoordinator {

    private val _traces = MutableStateFlow<List<CognitiveTraceRecord>>(emptyList())
    val traces: StateFlow<List<CognitiveTraceRecord>> = _traces.asStateFlow()

    fun recordStage(
        ability: CoreCognitiveAbility,
        summary: String,
        confidencePercent: Int = 85,
        uncertaintyNote: String = "",
        durationMs: Long = 0L
    ): CognitiveTraceRecord {
        val rec = CognitiveTraceRecord(
            ability = ability,
            summary = summary.trim().take(240),
            confidencePercent = confidencePercent.coerceIn(0, 100),
            uncertaintyNote = uncertaintyNote.trim().take(180),
            durationMs = durationMs.coerceAtLeast(0L)
        )
        _traces.value = (listOf(rec) + _traces.value).take(MAX_TRACES)
        return rec
    }

    fun getCoverageReport(): Map<CoreCognitiveAbility, Int> {
        val list = _traces.value
        return CoreCognitiveAbility.entries.associateWith { ability ->
            list.count { it.ability == ability }
        }
    }

    fun formatCompactStatus(): String {
        val coverage = getCoverageReport()
        return CoreCognitiveAbility.entries.joinToString(" • ") { ability ->
            "${ability.label}:${coverage[ability] ?: 0}"
        }
    }

    companion object {
        private const val MAX_TRACES = 36
    }
}

/**
 * Capability 12 & System #5: Cognitive Performance & Autonomous Decision Engine.
 * Evaluates competing options, compares trade-offs, assesses risk & reversibility,
 * requires explicit confirmation for sensitive/irreversible operations, and feeds outcomes
 * back into AdaptiveLearningEngine (EVOLVE).
 */
class AutonomousDecisionEngine(
    private val coordinator: CognitiveLoopCoordinator,
    private val learningEngine: AdaptiveLearningEngine? = null
) {

    fun evaluateOptions(
        goal: String,
        options: List<DecisionOption>,
        autonomyLevel: AutonomyLevel,
        securityAgent: SecurityAgent? = null
    ): DecisionEvaluation {
        require(options.isNotEmpty()) { "At least one DecisionOption is required." }

        val ranked = options.sortedByDescending { opt ->
            val failurePenalty = if (learningEngine?.shouldAvoidMethod(goal, opt.label, opt.id) == true) 25 else 0
            opt.score() - failurePenalty
        }
        val best = ranked.first()
        val alts = ranked.drop(1)

        val secCheck = securityAgent?.detectSensitiveActionReason(goal.lowercase())
        val isHighRisk = best.riskTier.equals("HIGH", ignoreCase = true) || !best.reversible || secCheck != null
        val requiresConfirm = when {
            isHighRisk -> true
            autonomyLevel == AutonomyLevel.LEVEL_1_SUGGESTION -> true
            autonomyLevel == AutonomyLevel.LEVEL_2_ASSISTED && !best.riskTier.equals("LOW", ignoreCase = true) -> true
            else -> false
        }

        val reason = when {
            secCheck != null -> "Security gate: $secCheck"
            best.riskTier.equals("HIGH", ignoreCase = true) -> "High-impact action requires explicit user confirmation"
            !best.reversible -> "Irreversible change requires explicit confirmation"
            requiresConfirm -> "Autonomy ${autonomyLevel.label} requests approval before acting"
            else -> null
        }

        val uncertainty = if (best.estimatedConfidencePercent < 75) {
            "Moderate confidence (${best.estimatedConfidencePercent}%) — assumptions depend on live device/network state."
        } else {
            "Confidence ${best.estimatedConfidencePercent}% across ${options.size} evaluated option(s)."
        }

        val rationale = buildString {
            append("Selected \"${best.label}\" (score ${best.score()}/100, risk=${best.riskTier}, reversible=${best.reversible}).")
            if (best.advantages.isNotEmpty()) {
                append(" Pros: ${best.advantages.joinToString("; ")}.")
            }
            if (best.disadvantages.isNotEmpty()) {
                append(" Trade-offs: ${best.disadvantages.joinToString("; ")}.")
            }
        }

        coordinator.recordStage(
            ability = CoreCognitiveAbility.DECIDE,
            summary = "Decided \"${best.label}\" for \"$goal\" (confirm=$requiresConfirm)",
            confidencePercent = best.estimatedConfidencePercent,
            uncertaintyNote = uncertainty
        )

        return DecisionEvaluation(
            goal = goal,
            selectedOption = best,
            alternatives = alts,
            requiresConfirmation = requiresConfirm,
            confirmationReason = reason,
            uncertaintyNote = uncertainty,
            rationale = rationale
        )
    }

    fun recordOutcomeAndEvolve(
        goal: String,
        chosenOption: DecisionOption,
        success: Boolean,
        lessonLearned: String
    ) {
        learningEngine?.recordOutcome(
            command = goal,
            intent = "DECISION_${chosenOption.label.take(24)}",
            target = chosenOption.label,
            packageLaunched = null,
            methodUsed = chosenOption.id,
            success = success,
            failureRootCause = if (success) FailureRootCause.NONE else FailureRootCause.UNKNOWN
        )
        if (lessonLearned.isNotBlank()) {
            learningEngine?.recordUserCorrection(
                if (success) "Verified effective: $lessonLearned" else "Avoid approach: $lessonLearned"
            )
        }
        coordinator.recordStage(
            ability = CoreCognitiveAbility.EVOLVE,
            summary = "${if (success) "Succeeded" else "Failed"} \"${chosenOption.label}\": ${lessonLearned.take(120)}",
            confidencePercent = if (success) 92 else 55
        )
    }
}
