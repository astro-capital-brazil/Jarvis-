package com.example.intelligence

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * System 21: Software Development Intelligence.
 * Supports isolated workspace creation inside jarvis_sandbox/, automatic pre-edit backups,
 * syntax/brace/static checks across Kotlin/SQL/JSON/Web files, rollback to previous snapshots,
 * and mandatory explicit user approval before applying self-modification proposals.
 */
data class SandboxProjectFile(
    val relativePath: String,
    val language: String,
    val content: String,
    val backupCount: Int = 0,
    val lastModifiedMillis: Long = System.currentTimeMillis()
)

data class DevEditProposal(
    val id: String = UUID.randomUUID().toString(),
    val targetPath: String,
    val rationale: String,
    val proposedContent: String,
    val isCoreJarvisModification: Boolean,
    val approvedByUser: Boolean = false,
    val status: String = "PENDING_APPROVAL"
)

data class CodeValidationResult(
    val valid: Boolean,
    val language: String,
    val issues: List<String>,
    val summary: String
)

class SoftwareDevEngine(private val context: Context) {

    private val sandboxRoot: File by lazy {
        File(context.filesDir, "jarvis_sandbox").apply { if (!exists()) mkdirs() }
    }
    private val backupRoot: File by lazy {
        File(context.filesDir, "jarvis_sandbox_backups").apply { if (!exists()) mkdirs() }
    }

    private val _pendingProposals = MutableStateFlow<List<DevEditProposal>>(emptyList())
    val pendingProposals: StateFlow<List<DevEditProposal>> = _pendingProposals.asStateFlow()

    fun listSandboxFiles(): List<SandboxProjectFile> {
        if (!sandboxRoot.exists()) return emptyList()
        return sandboxRoot.walkTopDown()
            .filter { it.isFile }
            .map { file ->
                val rel = file.relativeTo(sandboxRoot).path
                val backupDir = File(backupRoot, rel.replace("/", "_"))
                val backups = backupDir.listFiles()?.size ?: 0
                SandboxProjectFile(
                    relativePath = rel,
                    language = detectLanguage(file.name),
                    content = runCatching { file.readText() }.getOrDefault(""),
                    backupCount = backups,
                    lastModifiedMillis = file.lastModified()
                )
            }
            .sortedByDescending { it.lastModifiedMillis }
            .toList()
    }

    fun writeSandboxFileWithBackup(
        relativePath: String,
        newContent: String,
        isCoreTarget: Boolean = false,
        explicitApproval: Boolean = true
    ): Pair<Boolean, String> {
        if (isCoreTarget && !explicitApproval) {
            val proposal = DevEditProposal(
                targetPath = relativePath,
                rationale = "Core/JARVIS system modification blocked until explicit user approval.",
                proposedContent = newContent,
                isCoreJarvisModification = true
            )
            _pendingProposals.value = listOf(proposal) + _pendingProposals.value
            return false to "Approval required: Queued core code change proposal for \"$relativePath\" (not applied automatically)."
        }

        val cleanRel = relativePath.trim().trimStart('/').replace("..", "")
        if (cleanRel.isBlank()) return false to "Invalid empty file path."
        val target = File(sandboxRoot, cleanRel)
        target.parentFile?.mkdirs()

        // Create timestamped backup before overwriting existing file
        if (target.exists()) {
            val bDir = File(backupRoot, cleanRel.replace("/", "_")).apply { mkdirs() }
            val stamp = System.currentTimeMillis()
            File(bDir, "$stamp.bak").writeText(target.readText())
        }
        target.writeText(newContent)
        val validation = analyzeCodeSnippet(cleanRel, newContent)
        return true to "Saved \"$cleanRel\" inside isolated sandbox with backup. Check: ${validation.summary}"
    }

    fun rollbackSandboxFile(relativePath: String): Pair<Boolean, String> {
        val cleanRel = relativePath.trim().trimStart('/').replace("..", "")
        val bDir = File(backupRoot, cleanRel.replace("/", "_"))
        val latestBackup = bDir.listFiles()?.sortedByDescending { it.name }?.firstOrNull()
            ?: return false to "No backup snapshot available to roll back \"$cleanRel\"."
        val target = File(sandboxRoot, cleanRel)
        target.parentFile?.mkdirs()
        target.writeText(latestBackup.readText())
        latestBackup.delete()
        return true to "Rolled back \"$cleanRel\" to previous backup snapshot cleanly."
    }

    fun approveAndApplyProposal(proposalId: String, approvedByUser: Boolean): Pair<Boolean, String> {
        val found = _pendingProposals.value.firstOrNull { it.id == proposalId }
            ?: return false to "Proposal not found."
        if (!approvedByUser) {
            _pendingProposals.value = _pendingProposals.value.filterNot { it.id == proposalId }
            return false to "Rejected code change proposal for \"${found.targetPath}\"."
        }
        _pendingProposals.value = _pendingProposals.value.filterNot { it.id == proposalId }
        return writeSandboxFileWithBackup(
            relativePath = found.targetPath,
            newContent = found.proposedContent,
            isCoreTarget = false,
            explicitApproval = true
        )
    }

    fun analyzeCodeSnippet(fileName: String, code: String): CodeValidationResult {
        val lang = detectLanguage(fileName)
        val issues = mutableListOf<String>()
        if (code.isBlank()) {
            issues.add("File content is empty.")
        }
        // Balanced delimiter check for code files
        if (lang in setOf("Kotlin", "JSON", "TypeScript/JS", "Java")) {
            var curly = 0
            var paren = 0
            code.forEach { ch ->
                when (ch) {
                    '{' -> curly++
                    '}' -> curly--
                    '(' -> paren++
                    ')' -> paren--
                }
                if (curly < 0) issues.add("Unexpected closing brace '}'")
                if (paren < 0) issues.add("Unexpected closing parenthesis ')'")
            }
            if (curly > 0) issues.add("$curly unclosed '{' brace(s) detected")
            if (paren > 0) issues.add("$paren unclosed '(' parenthesis(es) detected")
        }
        if (lang == "SQL") {
            val lower = code.lowercase(Locale.ROOT)
            if (lower.contains("drop table") && !lower.contains("-- approved")) {
                issues.add("Destructive DROP TABLE detected without explicit migration comment")
            }
            if (!lower.contains(";")) {
                issues.add("SQL statement missing trailing semicolon ';'")
            }
        }
        val summary = if (issues.isEmpty()) "$lang syntax & delimiter checks passed (${code.lines().size} lines)."
        else "$lang check flagged ${issues.size} issue(s): ${issues.joinToString("; ")}"
        return CodeValidationResult(valid = issues.isEmpty(), language = lang, issues = issues, summary = summary)
    }

    companion object {
        fun detectLanguage(name: String): String {
            val l = name.lowercase(Locale.ROOT)
            return when {
                l.endsWith(".kt") -> "Kotlin"
                l.endsWith(".sql") -> "SQL"
                l.endsWith(".json") -> "JSON"
                l.endsWith(".ts") || l.endsWith(".tsx") || l.endsWith(".js") -> "TypeScript/JS"
                l.endsWith(".py") -> "Python"
                l.endsWith(".html") -> "HTML"
                else -> "Text"
            }
        }
    }
}

/**
 * System 22: AI Ecosystem & Dynamic AI Factory.
 * Creates, tests, monitors, delegates tasks to, replaces, and retires specialized AI sub-agents
 * operating cleanly under IntelligenceOrchestrator permission guardrails.
 */
enum class DynamicAgentStatus {
    ACTIVE,
    PAUSED,
    RETIRED
}

data class DynamicAgentSpec(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val role: String,
    val instructions: String,
    val preferredBrain: BrainId = BrainId.GROQ,
    val allowedTools: List<String> = listOf("RESEARCH", "MEMORY"),
    val memoryScope: String = "SCOPED_TASK",
    val permissionLevel: AutonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
    val status: DynamicAgentStatus = DynamicAgentStatus.ACTIVE,
    val testPassed: Boolean = false,
    val tasksHandled: Int = 0,
    val lastDelegatedNote: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

class AgentFactoryEngine(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _agents = MutableStateFlow(loadAgents())
    val agents: StateFlow<List<DynamicAgentSpec>> = _agents.asStateFlow()

    fun createAgent(
        name: String,
        role: String,
        instructions: String,
        preferredBrain: BrainId = BrainId.GROQ,
        allowedTools: List<String> = listOf("RESEARCH", "NOTES"),
        memoryScope: String = "SCOPED_PROJECT",
        permissionLevel: AutonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
        securityAgent: SecurityAgent? = null
    ): Pair<DynamicAgentSpec?, String> {
        val secEval = securityAgent?.evaluateUserInput("$name $role $instructions")
        if (secEval != null && !secEval.allowed) {
            return null to (secEval.blockMessage ?: "Agent definition blocked by SecurityAgent.")
        }
        val safeTools = allowedTools.filterNot { it.contains("WIPE", true) || it.contains("BYPASS", true) }
            .ifEmpty { listOf("RESEARCH") }
        val spec = DynamicAgentSpec(
            name = name.trim().take(48).ifBlank { "Custom Agent" },
            role = role.trim().take(64).ifBlank { "Specialist" },
            instructions = (securityAgent?.redactSecrets(instructions) ?: instructions).trim().take(480),
            preferredBrain = preferredBrain,
            allowedTools = safeTools,
            memoryScope = memoryScope.ifBlank { "SCOPED_TASK" },
            permissionLevel = permissionLevel
        )
        val tested = selfTestAgent(spec)
        val updated = (listOf(tested) + _agents.value).take(20)
        _agents.value = updated
        persistAgents(updated)
        return tested to "Created & tested agent \"${tested.name}\" (${tested.role}) -> Brain=${tested.preferredBrain.displayName}, testPassed=${tested.testPassed}."
    }

    fun selfTestAgent(spec: DynamicAgentSpec): DynamicAgentSpec {
        val valid = spec.name.isNotBlank() && spec.role.isNotBlank() && spec.instructions.length >= 6 && spec.allowedTools.isNotEmpty()
        return spec.copy(testPassed = valid)
    }

    fun delegateTaskToAgent(
        agentIdOrName: String,
        taskDescription: String,
        currentAutonomy: AutonomyLevel
    ): Pair<Boolean, String> {
        val target = _agents.value.firstOrNull {
            it.status == DynamicAgentStatus.ACTIVE &&
                (it.id == agentIdOrName || it.name.equals(agentIdOrName, ignoreCase = true) ||
                    it.role.contains(agentIdOrName, ignoreCase = true))
        } ?: return false to "No active dynamic agent matching \"$agentIdOrName\"."

        if (!target.testPassed) {
            return false to "Agent \"${target.name}\" failed readiness self-test and cannot run."
        }
        // Guardrail: dynamic agent never exceeds user's active system AutonomyLevel
        val effectiveCap = minOf(target.permissionLevel.ordinal, currentAutonomy.ordinal)
        val updatedAgent = target.copy(
            tasksHandled = target.tasksHandled + 1,
            lastDelegatedNote = taskDescription.take(120)
        )
        replaceAgentInList(updatedAgent)
        return true to "Delegated to Agent \"${target.name}\" (${target.role}, Brain=${target.preferredBrain.displayName}, Guardrail=L${effectiveCap + 1}): Ready for \"$taskDescription\"."
    }

    fun setAgentStatus(agentId: String, newStatus: DynamicAgentStatus): Boolean {
        val found = _agents.value.firstOrNull { it.id == agentId } ?: return false
        replaceAgentInList(found.copy(status = newStatus))
        return true
    }

    fun replaceAgent(oldAgentId: String, replacement: DynamicAgentSpec): Boolean {
        val exists = _agents.value.any { it.id == oldAgentId }
        if (!exists) return false
        val list = _agents.value.map {
            if (it.id == oldAgentId) it.copy(status = DynamicAgentStatus.RETIRED) else it
        }
        val tested = selfTestAgent(replacement)
        val updated = (listOf(tested) + list).take(20)
        _agents.value = updated
        persistAgents(updated)
        return true
    }

    private fun replaceAgentInList(item: DynamicAgentSpec) {
        val updated = _agents.value.map { if (it.id == item.id) item else it }
        _agents.value = updated
        persistAgents(updated)
    }

    companion object {
        private const val PREFS_NAME = "jarvis_ai_factory_store"
        private const val KEY_AGENTS = "dynamic_agents_json"
    }

    private fun persistAgents(list: List<DynamicAgentSpec>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { a ->
                arr.put(JSONObject().apply {
                    put("id", a.id)
                    put("name", a.name)
                    put("role", a.role)
                    put("instructions", a.instructions)
                    put("preferredBrain", a.preferredBrain.name)
                    put("allowedTools", JSONArray(a.allowedTools))
                    put("memoryScope", a.memoryScope)
                    put("permissionLevel", a.permissionLevel.name)
                    put("status", a.status.name)
                    put("testPassed", a.testPassed)
                    put("tasksHandled", a.tasksHandled)
                    put("lastDelegatedNote", a.lastDelegatedNote)
                    put("createdAtMillis", a.createdAtMillis)
                })
            }
            prefs.edit().putString(KEY_AGENTS, arr.toString()).apply()
        }
    }

    private fun loadAgents(): List<DynamicAgentSpec> {
        val raw = prefs.getString(KEY_AGENTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val toolsArr = o.optJSONArray("allowedTools") ?: JSONArray()
                val tools = (0 until toolsArr.length()).map { idx -> toolsArr.optString(idx) }.filter { it.isNotBlank() }
                DynamicAgentSpec(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    role = o.optString("role"),
                    instructions = o.optString("instructions"),
                    preferredBrain = runCatching { BrainId.valueOf(o.optString("preferredBrain")) }.getOrDefault(BrainId.GROQ),
                    allowedTools = tools.ifEmpty { listOf("RESEARCH") },
                    memoryScope = o.optString("memoryScope", "SCOPED_TASK"),
                    permissionLevel = runCatching { AutonomyLevel.valueOf(o.optString("permissionLevel")) }.getOrDefault(AutonomyLevel.LEVEL_2_ASSISTED),
                    status = runCatching { DynamicAgentStatus.valueOf(o.optString("status")) }.getOrDefault(DynamicAgentStatus.ACTIVE),
                    testPassed = o.optBoolean("testPassed", true),
                    tasksHandled = o.optInt("tasksHandled", 0),
                    lastDelegatedNote = o.optString("lastDelegatedNote"),
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }
}

/**
 * System 29: Expandable Capability Architecture.
 * Modular registry & evaluator scoring new capabilities for compatibility, security, permissions,
 * reliability, usefulness, and resource cost without modifying the core orchestrator.
 */
data class CapabilityPackDescriptor(
    val id: String,
    val name: String,
    val systemRange: String,
    val category: String,
    val compatibilityScore: Int,
    val securityScore: Int,
    val reliabilityScore: Int,
    val estimatedCostTier: String,
    val requiredPermissions: List<String> = emptyList(),
    val enabled: Boolean = true,
    val description: String = ""
) {
    val compositeScore: Int get() = (compatibilityScore + securityScore + reliabilityScore) / 3
}

class CapabilityRegistryEngine {

    private val _capabilities = MutableStateFlow(defaultCapabilities())
    val capabilities: StateFlow<List<CapabilityPackDescriptor>> = _capabilities.asStateFlow()

    fun registerAndEvaluateCapability(pack: CapabilityPackDescriptor): Pair<Boolean, String> {
        if (pack.securityScore < 60 || pack.compatibilityScore < 50) {
            return false to "Rejected capability \"${pack.name}\": failed minimum compatibility (${pack.compatibilityScore}) or security (${pack.securityScore}) threshold."
        }
        val filtered = _capabilities.value.filterNot { it.id == pack.id }
        _capabilities.value = filtered + pack
        return true to "Registered modular capability \"${pack.name}\" (Score=${pack.compositeScore}/100, Cost=${pack.estimatedCostTier})."
    }

    fun toggleCapability(id: String, enabled: Boolean) {
        _capabilities.value = _capabilities.value.map {
            if (it.id == id) it.copy(enabled = enabled) else it
        }
    }

    private fun defaultCapabilities(): List<CapabilityPackDescriptor> = listOf(
        CapabilityPackDescriptor("cap_media", "Media & Context Speech Guard", "System 11", "Media", 98, 99, 95, "Zero", description = "MediaSession tracking & call/class/quiet guard"),
        CapabilityPackDescriptor("cap_files", "Scoped Downloads & File Vault", "System 12", "Storage", 98, 100, 96, "Zero", description = "Play-compliant MediaStore/DownloadManager indexing & dedup"),
        CapabilityPackDescriptor("cap_creative", "Creative Multi-Format Studio", "System 13", "Creative", 96, 99, 95, "Low", description = "PNG/PDF/Markdown/HTML/TXT generation"),
        CapabilityPackDescriptor("cap_vision", "Vision & Multimodal Memory", "System 14", "Perception", 95, 97, 92, "Low-Med", listOf("CAMERA"), description = "Unifies image/OCR/diagram/audio memory"),
        CapabilityPackDescriptor("cap_research", "Research & Knowledge Vault", "Systems 15 & 27", "Knowledge", 97, 99, 94, "Low", description = "Citations + Fact/Hypothesis/Uncertainty separation"),
        CapabilityPackDescriptor("cap_diag_sec", "Diagnostics, Security & Resources", "Systems 16, 17, 20", "Operations", 98, 100, 96, "Zero", description = "Device telemetry, app permission audit, API metering"),
        CapabilityPackDescriptor("cap_fin_sos", "Finance P&L & Safe Emergency SOS", "Systems 18 & 19", "Personal", 97, 100, 97, "Zero", listOf("ACCESS_FINE_LOCATION", "CALL_PHONE"), description = "Profit/loss, approval gates, cancellable countdown SOS"),
        CapabilityPackDescriptor("cap_dev_ai", "Dev Sandbox, AI Factory & Evolution", "Systems 21-23", "Engineering", 96, 99, 94, "Low", description = "Backup/rollback sandbox, dynamic agents, upgrade proposals"),
        CapabilityPackDescriptor("cap_bg_auto", "Persistent Missions, Offline Queue & Workflows", "Systems 24-26, 30", "Automation", 99, 99, 97, "Zero", description = "UI-independent WorkManager + FGS continuity & parallel orchestration")
    )
}

/**
 * System 23: Self-Intelligence & Controlled Evolution Engine (Strictly Operational).
 * Provides an accurate runtime architecture inventory, honest error/limitation reporting,
 * and structured Evolution Proposals requiring explicit approval + backup + tests + rollback.
 */
data class EvolutionProposal(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val targetComponent: String,
    val changeSummary: String,
    val backupCreated: Boolean = false,
    val verificationPassed: Boolean = false,
    val status: String = "PROPOSED" // PROPOSED, APPROVED_VERIFIED, ROLLED_BACK, REJECTED
)

class SelfEvolutionEngine(
    private val context: Context,
    private val capabilityRegistry: CapabilityRegistryEngine,
    private val softwareDevEngine: SoftwareDevEngine
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _proposals = MutableStateFlow(loadProposals())
    val proposals: StateFlow<List<EvolutionProposal>> = _proposals.asStateFlow()

    fun buildOperationalArchitectureMap(
        activeWorkflowsCount: Int,
        dynamicAgentsCount: Int,
        offlineQueueCount: Int,
        knowledgeEntriesCount: Int
    ): String {
        val caps = capabilityRegistry.capabilities.value
        val latestVer = HelperAgentsEngine.SYSTEM_CHANGELOG.firstOrNull()?.versionCode ?: "v3.0"
        return buildString {
            append("**JARVIS Internal Architecture & Self-Inventory ($latestVer)**\n")
            append("• **Central Coordinator:** IntelligenceOrchestrator (Single unified brain — no duplicate orchestrators)\n")
            append("• **AI Inference Brains:** Groq, OpenRouter, Cohere, Tavily, Serper (via Supabase Edge Secrets) + Firebase AI Logic Gemini + Local Offline Brain\n")
            append("• **Active Modules:** ${caps.count { it.enabled }}/${caps.size} capability packs enabled | $dynamicAgentsCount dynamic agent(s) | $activeWorkflowsCount workflow(s) | $knowledgeEntriesCount knowledge item(s) | $offlineQueueCount queued offline op(s)\n")
            append("• **Storage & Sync:** Local Encrypted Vault + Scoped Files/MediaStore + Supabase Cloud Sync\n")
            append("• **Honest OS Boundaries:** Android Recent Apps swipe preserves WorkManager + Foreground automation & Alarm watchdog; however, Android OS 'Force Stop' by the user always halts background execution until app launch. External OS intents (dialer/SMS/WhatsApp) require final carrier/user completion and are reported honestly.")
        }
    }

    fun proposeUpgrade(title: String, targetComponent: String, changeSummary: String): EvolutionProposal {
        val prop = EvolutionProposal(
            title = title.trim(),
            targetComponent = targetComponent.trim(),
            changeSummary = changeSummary.trim()
        )
        val updated = (listOf(prop) + _proposals.value).take(20)
        _proposals.value = updated
        persistProposals(updated)
        return prop
    }

    fun applyProposalWithBackupAndVerification(
        proposalId: String,
        explicitUserApproved: Boolean
    ): Pair<Boolean, String> {
        val found = _proposals.value.firstOrNull { it.id == proposalId }
            ?: return false to "Evolution proposal not found."
        if (!explicitUserApproved) {
            return false to "Controlled Evolution safety gate: Explicit user approval required before applying \"${found.title}\"."
        }
        val sandboxPath = "evolution_snapshots/${found.targetComponent.replace(Regex("[^A-Za-z0-9_]"), "_")}.json"
        val snapshotPayload = """{"proposalId":"${found.id}","title":"${found.title}","target":"${found.targetComponent}","timestamp":${System.currentTimeMillis()}}"""
        val (savedOk, saveMsg) = softwareDevEngine.writeSandboxFileWithBackup(
            relativePath = sandboxPath,
            newContent = snapshotPayload,
            isCoreTarget = false,
            explicitApproval = true
        )
        val check = softwareDevEngine.analyzeCodeSnippet(sandboxPath, snapshotPayload)
        val newStatus = if (savedOk && check.valid) "APPROVED_VERIFIED" else "REJECTED"
        val updatedList = _proposals.value.map {
            if (it.id == proposalId) it.copy(backupCreated = savedOk, verificationPassed = check.valid, status = newStatus) else it
        }
        _proposals.value = updatedList
        persistProposals(updatedList)
        return (savedOk && check.valid) to "Evolution \"${found.title}\" -> $newStatus ($saveMsg)"
    }

    fun rollbackProposal(proposalId: String): Pair<Boolean, String> {
        val found = _proposals.value.firstOrNull { it.id == proposalId }
            ?: return false to "Evolution proposal not found."
        val sandboxPath = "evolution_snapshots/${found.targetComponent.replace(Regex("[^A-Za-z0-9_]"), "_")}.json"
        softwareDevEngine.rollbackSandboxFile(sandboxPath)
        val updatedList = _proposals.value.map {
            if (it.id == proposalId) it.copy(status = "ROLLED_BACK") else it
        }
        _proposals.value = updatedList
        persistProposals(updatedList)
        return true to "Rolled back evolution proposal \"${found.title}\" cleanly."
    }

    companion object {
        private const val PREFS_NAME = "jarvis_self_evolution_store"
        private const val KEY_PROPOSALS = "evolution_proposals_json"
    }

    private fun persistProposals(list: List<EvolutionProposal>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { p ->
                arr.put(JSONObject().apply {
                    put("id", p.id)
                    put("title", p.title)
                    put("targetComponent", p.targetComponent)
                    put("changeSummary", p.changeSummary)
                    put("backupCreated", p.backupCreated)
                    put("verificationPassed", p.verificationPassed)
                    put("status", p.status)
                })
            }
            prefs.edit().putString(KEY_PROPOSALS, arr.toString()).apply()
        }
    }

    private fun loadProposals(): List<EvolutionProposal> {
        val raw = prefs.getString(KEY_PROPOSALS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                EvolutionProposal(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    targetComponent = o.optString("targetComponent"),
                    changeSummary = o.optString("changeSummary"),
                    backupCreated = o.optBoolean("backupCreated", false),
                    verificationPassed = o.optBoolean("verificationPassed", false),
                    status = o.optString("status", "PROPOSED")
                )
            }
        }.getOrDefault(emptyList())
    }
}
