package com.example.intelligence

import java.util.UUID

/**
 * Converts user goals, compound commands, and indirect instructions into verifiable ordered plans.
 * Respects AutonomyLevel and blocks unsafe auto-execution of sensitive user actions.
 */
object PlanningAndDecisionEngine {

    fun buildPlan(
        analysis: NluAnalysis,
        autonomyLevel: AutonomyLevel,
        installedMusicApps: List<InstalledAppInfo> = emptyList(),
        hasActivePdfOrStudyTopic: Boolean = false
    ): ExecutionPlan? {
        val lower = analysis.normalizedText.lowercase()

        if (analysis.isStudyPrepGoal) {
            val steps = mutableListOf<PlanStep>()
            steps.add(
                PlanStep(
                    stepIndex = 1,
                    tool = ToolCategory.SYSTEM_SETTING,
                    actionName = "ENABLE_DND_OR_SILENT",
                    target = "Focus Audio (DND / Silent)",
                    rationale = "Minimize incoming call and notification interruptions while studying.",
                    lowRisk = true,
                    requiresConfirmation = autonomyLevel != AutonomyLevel.LEVEL_3_APPROVED
                )
            )
            steps.add(
                PlanStep(
                    stepIndex = 2,
                    tool = ToolCategory.SYSTEM_SETTING,
                    actionName = "LOWER_DISTRACTION_VOLUME",
                    target = "Media Volume 25%",
                    rationale = "Set balanced low background audio level without jarring alerts.",
                    lowRisk = true,
                    requiresConfirmation = autonomyLevel != AutonomyLevel.LEVEL_3_APPROVED
                )
            )
            steps.add(
                PlanStep(
                    stepIndex = 3,
                    tool = ToolCategory.SYSTEM_SETTING,
                    actionName = "REDUCE_SCREEN_GLARE",
                    target = "Comfort Brightness 55%",
                    rationale = "Reduce eye glare for extended study reading.",
                    lowRisk = true,
                    requiresConfirmation = autonomyLevel != AutonomyLevel.LEVEL_3_APPROVED
                )
            )
            steps.add(
                PlanStep(
                    stepIndex = 4,
                    tool = ToolCategory.STUDY_PDF,
                    actionName = "OPEN_STUDY_WORKSPACE",
                    target = if (hasActivePdfOrStudyTopic) "Recent Study PDF & Teacher Mode" else "Teacher / Study Mode",
                    rationale = "Surface your saved PDFs, timetable, and study quiz tools immediately.",
                    lowRisk = true,
                    requiresConfirmation = false
                )
            )
            val needsConfirm = autonomyLevel == AutonomyLevel.LEVEL_2_ASSISTED
            return ExecutionPlan(
                planId = UUID.randomUUID().toString(),
                goal = "Prepare your phone for distraction-free studying",
                originalCommand = analysis.originalText,
                steps = steps,
                requiresConfirmation = needsConfirm,
                confirmationPrompt = if (needsConfirm) {
                    "I prepared a 4-step Study Setup plan: (1) Enable DND/Silent focus, (2) Lower media volume to 25%, (3) Set screen brightness to 55%, and (4) Open Study workspace. Should I execute this now?"
                } else null
            )
        }

        // Indirect environmental complaint -> intelligent decision plan
        if (lower.contains("phone is too loud") || lower.contains("too noisy")) {
            val steps = listOf(
                PlanStep(
                    stepIndex = 1,
                    tool = ToolCategory.SYSTEM_SETTING,
                    actionName = "LOWER_DISTRACTION_VOLUME",
                    target = "Volume 25%",
                    rationale = "User indicated audio is too loud.",
                    lowRisk = true,
                    requiresConfirmation = autonomyLevel == AutonomyLevel.LEVEL_2_ASSISTED
                ),
                PlanStep(
                    stepIndex = 2,
                    tool = ToolCategory.SYSTEM_SETTING,
                    actionName = "SET_VIBRATE_OR_SILENT",
                    target = "Vibrate Ringer",
                    rationale = "Quiet ringtone alerts without missing urgent calls.",
                    lowRisk = true,
                    requiresConfirmation = autonomyLevel == AutonomyLevel.LEVEL_2_ASSISTED
                )
            )
            return ExecutionPlan(
                planId = UUID.randomUUID().toString(),
                goal = "Quiet noisy phone audio and ringer",
                originalCommand = analysis.originalText,
                steps = steps,
                requiresConfirmation = autonomyLevel == AutonomyLevel.LEVEL_2_ASSISTED,
                confirmationPrompt = if (autonomyLevel == AutonomyLevel.LEVEL_2_ASSISTED) {
                    "Lower volume to 25% and switch ringer to Vibrate?"
                } else null
            )
        }

        if (analysis.isCompound) {
            val steps = analysis.subCommands.mapIndexed { idx, sub ->
                val subLower = sub.lowercase()
                val tool = when {
                    ContextAndNluEngine.isPlayCurrentSongCommand(subLower) || subLower.startsWith("play ") ->
                        ToolCategory.MEDIA_CONTROL
                    subLower.startsWith("open ") || subLower.startsWith("launch ") ->
                        ToolCategory.DEVICE_APP_LAUNCH
                    else -> ToolCategory.SYSTEM_SETTING
                }
                val isSensitive = ContextAndNluEngine.analyze(sub).isSensitiveAction
                PlanStep(
                    stepIndex = idx + 1,
                    tool = tool,
                    actionName = sub,
                    target = sub,
                    rationale = "Step ${idx + 1} of user's ordered sequence",
                    lowRisk = !isSensitive,
                    requiresConfirmation = isSensitive
                )
            }
            val anySensitive = steps.any { it.requiresConfirmation }
            return ExecutionPlan(
                planId = UUID.randomUUID().toString(),
                goal = "Execute multi-step request in order (${steps.size} steps)",
                originalCommand = analysis.originalText,
                steps = steps,
                requiresConfirmation = anySensitive,
                confirmationPrompt = if (anySensitive) {
                    "This plan includes a sensitive action (${steps.filter { it.requiresConfirmation }.joinToString { it.target }}). Confirm before I proceed?"
                } else null
            )
        }

        return null
    }
}
