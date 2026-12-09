package com.example.intelligence.inventory

import android.content.Context
import android.content.pm.PackageManager
import com.example.BuildConfig
import com.example.intelligence.CapabilityRegistryEngine
import com.example.intelligence.CodeLanguage
import com.example.intelligence.InventoryWorkspaceEngine
import com.example.intelligence.JarvisSelfUnderstandingEngine
import com.example.intelligence.SoftwareDevEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

enum class SelfDevPhase(val label: String) {
    UNDERSTANDING("1. Understanding Project & Impact"),
    SUGGESTING("2. Suggesting Concrete Upgrade"),
    EXPERIMENTING("3. Experimenting in LAB SANDBOX"),
    MODIFYING("4. Modifying Candidate in TEST SANDBOX"),
    DEPLOYING("5. Ready / Approval Gate & APK Boundaries")
}

data class LiveProjectMapNode(
    val name: String,
    val layer: String, // UI, ViewModel, Intelligence, Data, Hardware Service, Manifest Permission, Workspace
    val status: String,
    val detail: String
)

data class SelfDevProposalRecord(
    val id: String = UUID.randomUUID().toString(),
    val goal: String,
    val targetFile: String,
    val phase: SelfDevPhase,
    val baselineContent: String,
    val proposedContent: String,
    val diffPreview: List<String>,
    val testPassed: Boolean = false,
    val userApproved: Boolean = false,
    val rolledBack: Boolean = false,
    val honestyBoundaryNote: String = "Android Security Boundary: On-device changes execute inside isolated Inventory workspaces/Sandboxes. Compiled APK source files (.kt/Manifest) cannot hot-swap or re-sign themselves without Gradle build + user package install."
)

/**
 * Live Project Map, JARVIS Self-Understanding Graph, Versioned Self-Dev Workflow & Rollback Coordinator.
 */
class AutonomousSelfDevCoordinator(
    private val context: Context,
    private val softwareDevEngine: SoftwareDevEngine,
    private val capabilityRegistry: CapabilityRegistryEngine,
    private val sandboxProtection: SandboxProtectionEngine,
    private val testRunner: TestSuiteRunnerEngine
) {
    private val _projectMap = MutableStateFlow<List<LiveProjectMapNode>>(emptyList())
    val projectMap: StateFlow<List<LiveProjectMapNode>> = _projectMap.asStateFlow()

    private val _proposals = MutableStateFlow<List<SelfDevProposalRecord>>(emptyList())
    val proposals: StateFlow<List<SelfDevProposalRecord>> = _proposals.asStateFlow()

    fun refreshLiveProjectMap(workspaceEngine: InventoryWorkspaceEngine): List<LiveProjectMapNode> {
        val nodes = mutableListOf<LiveProjectMapNode>()

        // 1. Live System Components & Permissions
        JarvisSelfUnderstandingEngine.inspectSystemArchitecture(context).forEach { comp ->
            nodes.add(
                LiveProjectMapNode(
                    name = comp.name,
                    layer = comp.category,
                    status = if (comp.isOperational) "OPERATIONAL" else "RESTRICTED",
                    detail = comp.operationalSummary
                )
            )
        }

        // 2. Registered Android Services & Permissions from PackageManager
        val pkgInfo = runCatching {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SERVICES or PackageManager.GET_PERMISSIONS
            )
        }.getOrNull()
        pkgInfo?.services?.forEach { svc ->
            nodes.add(
                LiveProjectMapNode(
                    name = svc.name.substringAfterLast('.'),
                    layer = "Android Service",
                    status = if (svc.enabled) "REGISTERED" else "DISABLED",
                    detail = "Process=${svc.processName} | Exported=${svc.exported}"
                )
            )
        }

        // 3. Modular Capability Packs
        capabilityRegistry.capabilities.value.forEach { cap ->
            nodes.add(
                LiveProjectMapNode(
                    name = cap.name,
                    layer = "Capability (${cap.systemRange})",
                    status = if (cap.enabled) "ACTIVE (${cap.compositeScore}/100)" else "DISABLED",
                    detail = cap.description
                )
            )
        }

        // 4. Live Inventory Workspace Files & Verified Apps
        softwareDevEngine.listSandboxFiles().forEach { f ->
            nodes.add(
                LiveProjectMapNode(
                    name = f.relativePath,
                    layer = "Code Base File",
                    status = "${f.language} (${f.backupCount} backups)",
                    detail = "${f.content.lines().size} lines • Protected Zone isolated"
                )
            )
        }
        workspaceEngine.verifiedApps.value.forEach { app ->
            nodes.add(
                LiveProjectMapNode(
                    name = "${app.name} (v${app.versionHistory.firstOrNull() ?: "1.0.0"})",
                    layer = "Verified App",
                    status = "REGISTERED",
                    detail = app.architectureSummary
                )
            )
        }

        // 5. Sandboxes Status
        val labSt = sandboxProtection.labStatus.value
        val testSt = sandboxProtection.testStatus.value
        nodes.add(LiveProjectMapNode("LAB SANDBOX", "Protection Zone", "ISOLATED", "${labSt.fileCount} files, net=${labSt.quota.networkEnabled}"))
        nodes.add(LiveProjectMapNode("TEST SANDBOX", "Protection Zone", "ISOLATED", "${testSt.fileCount} files, crashes=${testSt.crashCount}"))
        nodes.add(LiveProjectMapNode("App Build Metadata", "Runtime", "v${BuildConfig.VERSION_NAME}", "Package ${context.packageName} • SDK ${android.os.Build.VERSION.SDK_INT}"))

        _projectMap.value = nodes
        return nodes
    }

    suspend fun createAndVerifySelfDevProposal(
        goal: String,
        targetFile: String,
        language: CodeLanguage,
        currentContent: String,
        proposedContent: String
    ): SelfDevProposalRecord {
        // Stage 1 & 2: Understand & Suggest diff
        val diff = buildSimpleDiff(currentContent, proposedContent)

        // Stage 3: Experiment in LAB_SANDBOX
        sandboxProtection.writeSandboxFile(SandboxId.LAB_SANDBOX, "exp_$targetFile", proposedContent)

        // Stage 4: Test candidate in separate TEST_SANDBOX
        val testRep = testRunner.runSuite(TestSuiteCategory.FUNCTIONAL, targetFile, language, proposedContent)
        val passed = testRep.overallStatus == "PASS"

        val proposal = SelfDevProposalRecord(
            goal = goal.trim().ifBlank { "Improve $targetFile" },
            targetFile = targetFile,
            phase = if (passed) SelfDevPhase.DEPLOYING else SelfDevPhase.MODIFYING,
            baselineContent = currentContent,
            proposedContent = proposedContent,
            diffPreview = diff,
            testPassed = passed
        )
        _proposals.value = (listOf(proposal) + _proposals.value).take(25)
        return proposal
    }

    fun approveAndApplyWorkspaceProposal(proposalId: String, userApproved: Boolean): Pair<Boolean, String> {
        val prop = _proposals.value.firstOrNull { it.id == proposalId }
            ?: return false to "Proposal not found."
        if (!userApproved) return false to "Approval required before modifying '${prop.targetFile}'."
        if (!prop.testPassed) return false to "Blocked: Candidate failed TEST_SANDBOX verification."
        if (sandboxProtection.isProtectedTargetPath(prop.targetFile)) {
            return false to "PROTECTED ZONE BOUNDARY: Compiled JARVIS core files cannot self-modify APK bytecode at runtime. Use Gradle build pipeline to ship '${prop.targetFile}' changes."
        }
        if (prop.baselineContent.isNotEmpty() && softwareDevEngine.listSandboxFiles().none { it.relativePath == prop.targetFile }) {
            softwareDevEngine.writeSandboxFileWithBackup(
                relativePath = prop.targetFile,
                newContent = prop.baselineContent,
                isCoreTarget = false,
                explicitApproval = true
            )
        }
        val (ok, msg) = softwareDevEngine.writeSandboxFileWithBackup(
            relativePath = prop.targetFile,
            newContent = prop.proposedContent,
            isCoreTarget = false,
            explicitApproval = true
        )
        if (ok) {
            _proposals.value = _proposals.value.map {
                if (it.id == proposalId) it.copy(userApproved = true, phase = SelfDevPhase.DEPLOYING) else it
            }
        }
        return ok to msg
    }

    fun rollbackWorkspaceProposal(proposalId: String): Pair<Boolean, String> {
        val prop = _proposals.value.firstOrNull { it.id == proposalId }
            ?: return false to "Proposal not found."
        val (diskOk, diskMsg) = softwareDevEngine.rollbackSandboxFile(prop.targetFile)
        val finalResult = if (diskOk) {
            true to diskMsg
        } else {
            val (restoreOk, restoreMsg) = softwareDevEngine.writeSandboxFileWithBackup(
                relativePath = prop.targetFile,
                newContent = prop.baselineContent,
                isCoreTarget = false,
                explicitApproval = true
            )
            restoreOk to if (restoreOk) "Restored '${prop.targetFile}' cleanly to baseline snapshot." else restoreMsg
        }
        if (finalResult.first) {
            _proposals.value = _proposals.value.map {
                if (it.id == proposalId) it.copy(rolledBack = true) else it
            }
        }
        return finalResult
    }

    private fun buildSimpleDiff(before: String, after: String): List<String> {
        val a = before.lines()
        val b = after.lines()
        val diff = mutableListOf<String>()
        for (i in 0 until maxOf(a.size, b.size)) {
            val lA = a.getOrNull(i)
            val lB = b.getOrNull(i)
            if (lA != lB) {
                if (lA != null) diff.add("- L${i + 1}: $lA")
                if (lB != null) diff.add("+ L${i + 1}: $lB")
            }
        }
        return diff.take(80)
    }
}
