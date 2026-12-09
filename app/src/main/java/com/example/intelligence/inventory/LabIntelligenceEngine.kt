package com.example.intelligence.inventory

import com.example.intelligence.CodeLanguage
import com.example.intelligence.InventoryWorkspaceEngine
import java.util.Locale

sealed class LabChatCommandResult {
    data class HandledReply(val replyText: String, val shouldOpenInventoryTab: String? = null) : LabChatCommandResult()
    object NotInventoryCommand : LabChatCommandResult()
}

/**
 * Connects Inventory, Code Base, AI Lab, Lab Tools, Ethical Hacking Lab, Test Suites,
 * Sandboxes, and Autonomous Self-Dev directly to Jarvis's conversational Intelligence Core.
 */
class LabIntelligenceEngine(
    private val workspaceEngine: InventoryWorkspaceEngine,
    private val aiLabEngine: AiLabEngine,
    private val labToolsEngine: LabExperimentationToolsEngine,
    private val ethicalSuiteEngine: EthicalHackingSuiteEngine,
    private val testRunner: TestSuiteRunnerEngine,
    private val selfDevCoordinator: AutonomousSelfDevCoordinator
) {
    suspend fun tryHandleConversationalCommand(rawInput: String): LabChatCommandResult {
        val lower = rawInput.trim().lowercase(Locale.ROOT)
        if (lower.isBlank()) return LabChatCommandResult.NotInventoryCommand

        // 1. Direct UUID generation
        if (lower.contains("generate uuid") || lower.contains("create uuid")) {
            val res = labToolsEngine.runTool(LabExperimentTool.UUID_GENERATOR, "3")
            return LabChatCommandResult.HandledReply("Generated inside LAB SANDBOX:\n${res.output}")
        }

        // 2. Direct Hash calculation ("hash hello world")
        val hashMatch = Regex("(?:sha256|hash)\\s+(.+)$", RegexOption.IGNORE_CASE).find(rawInput.trim())
        if (hashMatch != null) {
            val res = labToolsEngine.runTool(LabExperimentTool.HASH_GENERATOR, hashMatch.groupValues[1])
            return LabChatCommandResult.HandledReply("Crypto Hash (LAB SANDBOX):\n${res.output}")
        }

        // 3. Sandbox status / protection inspection
        if (lower.contains("sandbox status") || lower.contains("inventory status") || lower.contains("project map")) {
            val nodes = selfDevCoordinator.refreshLiveProjectMap(workspaceEngine)
            val lab = workspaceEngine.sandboxProtection.labStatus.value
            val test = workspaceEngine.sandboxProtection.testStatus.value
            val posture = ethicalSuiteEngine.calculateEvidenceBasedPosture()
            val text = buildString {
                appendLine("JARVIS Inventory & Dual-Sandbox Report:")
                appendLine("• LAB SANDBOX: ${lab.fileCount} file(s), net=${lab.quota.networkEnabled}, crashes=${lab.crashCount}")
                appendLine("• TEST SANDBOX: ${test.fileCount} file(s), net=${test.quota.networkEnabled}, crashes=${test.crashCount}")
                appendLine("• Live Project Map Nodes: ${nodes.size} | Prototypes: ${workspaceEngine.prototypes.value.size} | Verified Apps: ${workspaceEngine.verifiedApps.value.size}")
                appendLine(posture)
            }.trim()
            return LabChatCommandResult.HandledReply(text, shouldOpenInventoryTab = "APPS")
        }

        // 4. Natural-language Self-Development & Verification Pipeline
        if (lower.contains("self develop") || lower.contains("self-develop") ||
            lower.contains("inspect architecture") || lower.contains("improvement proposal") ||
            lower.contains("verify all suites") || lower.contains("run verification suite")
        ) {
            val nodes = selfDevCoordinator.refreshLiveProjectMap(workspaceEngine)
            val proto = workspaceEngine.prototypes.value.firstOrNull()
            val targetName = proto?.entryFilePath ?: "WorkspaceMain.kt"
            val targetLang = proto?.primaryLanguage ?: CodeLanguage.KOTLIN
            val targetCode = proto?.sourceCode?.ifBlank { targetLang.starterSnippet } ?: targetLang.starterSnippet
            val suite = testRunner.runSuite(
                TestSuiteCategory.FUNCTIONAL,
                targetName,
                targetLang,
                targetCode
            )
            val passedCount = suite.cases.count { it.status == "PASS" }
            val proposal = selfDevCoordinator.createAndVerifySelfDevProposal(
                goal = "Verified ${nodes.size} module nodes and ${suite.cases.size} functional checks cleanly in isolated sandbox.",
                targetFile = targetName,
                language = targetLang,
                currentContent = targetCode,
                proposedContent = targetCode
            )
            val reply = buildString {
                appendLine("Self-Development & Verification Report:")
                appendLine("• Live Project Map: ${nodes.size} mapped module(s)")
                appendLine("• Verification Suite (${suite.category.label}): ${suite.overallStatus} ($passedCount/${suite.cases.size} passed in ${suite.totalDurationMs}ms)")
                appendLine("• Safe Evolution Proposal Logged: [${proposal.phase.name}] ${proposal.targetFile} — ${proposal.goal}")
            }.trim()
            return LabChatCommandResult.HandledReply(reply, shouldOpenInventoryTab = "TEST")
        }

        // 5. Navigation triggers to Inventory sections
        return when {
            lower == "open code base" || lower == "open code editor" ->
                LabChatCommandResult.HandledReply("Opening Inventory -> CODE BASE Editor.", "CODE_BASE")
            lower == "open ai lab" ->
                LabChatCommandResult.HandledReply("Opening Inventory -> CODE BASE AI Lab.", "CODE_BASE")
            lower == "open lab" || lower == "open ethical hacking lab" ->
                LabChatCommandResult.HandledReply("Opening Inventory -> LAB Workspace.", "LAB")
            lower == "open test" || lower == "open test sandbox" ->
                LabChatCommandResult.HandledReply("Opening Inventory -> TEST Sandbox Suites.", "TEST")
            lower == "open verified apps" || lower == "open inventory apps" ->
                LabChatCommandResult.HandledReply("Opening Inventory -> APPS & Live Project Map.", "APPS")
            else -> LabChatCommandResult.NotInventoryCommand
        }
    }

    suspend fun runQuickDiagnosticsSummary(fileName: String, language: CodeLanguage, code: String): String {
        val aiRes = aiLabEngine.runAiLabTool(AiLabToolKind.VERIFICATION, fileName, language, code)
        val testRes = testRunner.runSuite(TestSuiteCategory.FUNCTIONAL, fileName, language, code)
        return "${aiRes.summary}\n${testRes.category.label}: ${testRes.overallStatus} (${testRes.totalDurationMs}ms)"
    }
}
