package com.example.intelligence

import java.util.Locale

enum class IntegrationMethod(val label: String) {
    DIRECT_API("Direct API Integration"),
    ANDROID_APP_INTERACTION("Android App Interaction"),
    ANDROID_SYSTEM_CAPABILITY("Android System & Device Capability")
}

enum class PluginDomain(val label: String) {
    EMAIL("Email & Inbox"),
    MESSAGING("Messaging"),
    FILES_DOCUMENTS("Files & Documents"),
    RESEARCH_KNOWLEDGE("Research & Knowledge"),
    CALENDAR_SCHEDULE("Calendar & Schedule"),
    NAVIGATION_LOCATION("Navigation & Location"),
    MEDIA_AUDIO("Media & Audio"),
    FINANCE_SAFE("Finance Safe-Handoff"),
    DEVICE_SYSTEM("Device & System"),
    APP_DISCOVERY("App Discovery")
}

enum class PluginHealthState(val label: String) {
    READY("Ready"),
    DEGRADED("Degraded"),
    BLOCKED_PERMISSION("Missing Permission"),
    BLOCKED_AUTH("Requires Authorisation"),
    DISABLED("Disabled")
}

data class IntegrationCandidate(
    val method: IntegrationMethod,
    val label: String,
    val isAvailable: Boolean,
    val missingRequirement: String? = null,
    val reliabilityScore: Int = 80
)

data class PluginMethodAttempt(
    val method: IntegrationMethod,
    val label: String,
    val succeeded: Boolean,
    val detail: String
)

data class IntegrationExecutionTrace(
    val pluginId: String,
    val pluginVersion: Int,
    val evaluatedMethods: List<IntegrationCandidate>,
    val attempts: List<PluginMethodAttempt>,
    val selectedMethod: IntegrationMethod?,
    val fallbackTriggered: Boolean,
    val troubleshootingHint: String? = null
)

data class PluginRequest(
    val rawInput: String,
    val normalizedText: String,
    val lowerText: String = normalizedText.lowercase(Locale.ROOT),
    val sharedArtifacts: Map<String, String> = emptyMap(),
    val preferAsyncOnline: Boolean = false,
    val autonomyLevel: AutonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED
)

data class PluginExecutionOutcome(
    val handled: Boolean,
    val success: Boolean,
    val userReply: String,
    val speakAloud: Boolean = true,
    val categoryTag: String = "Assistant",
    val artifacts: Map<String, String> = emptyMap(),
    val actionResults: List<ActionExecutionResult> = emptyList(),
    val needsConfirmation: PendingActionConfirmation? = null,
    val clarifyFirst: OrchestratorOutcome.ClarifyFirst? = null,
    val blockedReason: String? = null,
    val trace: IntegrationExecutionTrace? = null
) {
    fun toOrchestratorOutcome(): OrchestratorOutcome? {
        if (!handled) return null
        if (needsConfirmation != null) {
            return OrchestratorOutcome.NeedsConfirmation(
                pending = needsConfirmation,
                displayMessage = userReply.ifBlank { needsConfirmation.prompt }
            )
        }
        if (clarifyFirst != null) return clarifyFirst
        return OrchestratorOutcome.ExecutedReply(
            replyText = userReply,
            results = actionResults,
            speakAloud = speakAloud,
            categoryTag = categoryTag
        )
    }
}

interface JarvisPlugin {
    val pluginId: String
    val displayName: String
    val version: Int
    val domain: PluginDomain
    val capabilityKeys: Set<String>
    val supportedMethods: Set<IntegrationMethod>
    val requiredPermissions: List<String> get() = emptyList()

    fun matchScore(request: PluginRequest): Int

    fun evaluateMethodCandidates(request: PluginRequest): List<IntegrationCandidate>

    fun executeSync(request: PluginRequest): PluginExecutionOutcome

    suspend fun executeSuspend(request: PluginRequest): PluginExecutionOutcome = executeSync(request)
}

data class PluginRegistrationResult(
    val accepted: Boolean,
    val upgraded: Boolean = false,
    val conflictPluginId: String? = null,
    val reason: String
)

data class PluginHealthReport(
    val pluginId: String,
    val displayName: String,
    val version: Int,
    val domain: PluginDomain,
    val enabled: Boolean,
    val healthState: PluginHealthState,
    val availableMethods: List<IntegrationMethod>,
    val missingRequirements: List<String>,
    val successCount: Int,
    val failureCount: Int,
    val consecutiveFailures: Int,
    val lastError: String?,
    val troubleshootingHint: String?
)

/**
 * Internal Plugin Registry, Health Monitor, Conflict Guard & Integration Method Selector.
 * Strictly internal to JARVIS (no user-facing plugin menus or clutter).
 */
class JarvisPluginManager(
    private val securityAgent: SecurityAgent? = null,
    private val capabilityRegistry: CapabilityRegistryEngine? = null
) {
    private data class RegisteredPluginEntry(
        val plugin: JarvisPlugin,
        val enabled: Boolean = true,
        val successCount: Int = 0,
        val failureCount: Int = 0,
        val consecutiveFailures: Int = 0,
        val lastError: String? = null,
        val lastTroubleshootingHint: String? = null,
        val registeredAtMillis: Long = System.currentTimeMillis()
    )

    private val entries = LinkedHashMap<String, RegisteredPluginEntry>()
    private val capabilityOwners = LinkedHashMap<String, String>()

    @Synchronized
    fun registerPlugin(
        plugin: JarvisPlugin,
        allowUpgradeIfNewerVersion: Boolean = true
    ): PluginRegistrationResult {
        if (plugin.pluginId.isBlank() || plugin.capabilityKeys.isEmpty()) {
            return PluginRegistrationResult(
                accepted = false,
                reason = "Rejected invalid plugin descriptor: empty ID or capability keys."
            )
        }

        val existing = entries[plugin.pluginId]
        if (existing != null) {
            if (!allowUpgradeIfNewerVersion || plugin.version <= existing.plugin.version) {
                return PluginRegistrationResult(
                    accepted = false,
                    conflictPluginId = plugin.pluginId,
                    reason = "Plugin \"${plugin.pluginId}\" v${existing.plugin.version} already registered (incoming v${plugin.version})."
                )
            }
        }

        // Prevent duplicate capability ownership by a different plugin
        for (cap in plugin.capabilityKeys) {
            val ownerId = capabilityOwners[cap]
            if (ownerId != null && ownerId != plugin.pluginId) {
                return PluginRegistrationResult(
                    accepted = false,
                    conflictPluginId = ownerId,
                    reason = "Capability conflict on \"$cap\": already owned by \"$ownerId\"."
                )
            }
        }

        val secOk = securityAgent?.evaluateUserInput("${plugin.pluginId} ${plugin.displayName}")?.allowed ?: true
        if (!secOk) {
            return PluginRegistrationResult(
                accepted = false,
                reason = "Plugin \"${plugin.pluginId}\" rejected by SecurityAgent."
            )
        }

        // Release old capability keys if upgrading existing plugin ID
        if (existing != null) {
            existing.plugin.capabilityKeys.forEach { oldCap ->
                if (capabilityOwners[oldCap] == plugin.pluginId) {
                    capabilityOwners.remove(oldCap)
                }
            }
        }
        plugin.capabilityKeys.forEach { cap ->
            capabilityOwners[cap] = plugin.pluginId
        }

        val preservedEnabled = existing?.enabled ?: true
        entries[plugin.pluginId] = RegisteredPluginEntry(
            plugin = plugin,
            enabled = preservedEnabled,
            successCount = existing?.successCount ?: 0,
            failureCount = existing?.failureCount ?: 0
        )

        syncToCapabilityRegistry(entries[plugin.pluginId]!!)

        val isUpgrade = existing != null
        return PluginRegistrationResult(
            accepted = true,
            upgraded = isUpgrade,
            reason = if (isUpgrade) {
                "Upgraded ${plugin.displayName} to v${plugin.version}."
            } else {
                "Registered ${plugin.displayName} v${plugin.version}."
            }
        )
    }

    @Synchronized
    fun upgradeOrReplacePlugin(plugin: JarvisPlugin): PluginRegistrationResult {
        val existing = entries[plugin.pluginId]
        if (existing != null && plugin.version <= existing.plugin.version) {
            for (cap in plugin.capabilityKeys) {
                val ownerId = capabilityOwners[cap]
                if (ownerId != null && ownerId != plugin.pluginId) {
                    return PluginRegistrationResult(
                        accepted = false,
                        conflictPluginId = ownerId,
                        reason = "Capability conflict on \"$cap\": owned by \"$ownerId\"."
                    )
                }
            }
            existing.plugin.capabilityKeys.forEach { cap ->
                if (capabilityOwners[cap] == plugin.pluginId) capabilityOwners.remove(cap)
            }
            plugin.capabilityKeys.forEach { cap -> capabilityOwners[cap] = plugin.pluginId }
            entries[plugin.pluginId] = existing.copy(plugin = plugin, consecutiveFailures = 0, lastError = null)
            syncToCapabilityRegistry(entries[plugin.pluginId]!!)
            return PluginRegistrationResult(
                accepted = true,
                upgraded = true,
                reason = "Replaced ${plugin.displayName} (v${plugin.version})."
            )
        }
        return registerPlugin(plugin, allowUpgradeIfNewerVersion = true)
    }

    @Synchronized
    fun setPluginEnabled(pluginId: String, enabled: Boolean): Boolean {
        val current = entries[pluginId] ?: return false
        val updated = current.copy(enabled = enabled)
        entries[pluginId] = updated
        capabilityRegistry?.toggleCapability("plugin_$pluginId", enabled)
        return true
    }

    @Synchronized
    fun unregisterPlugin(pluginId: String): Boolean {
        val removed = entries.remove(pluginId) ?: return false
        removed.plugin.capabilityKeys.forEach { cap ->
            if (capabilityOwners[cap] == pluginId) capabilityOwners.remove(cap)
        }
        capabilityRegistry?.toggleCapability("plugin_$pluginId", false)
        return true
    }

    @Synchronized
    fun getRegisteredPlugins(): List<JarvisPlugin> = entries.values.map { it.plugin }

    @Synchronized
    fun findPluginById(pluginId: String): JarvisPlugin? = entries[pluginId]?.plugin

    @Synchronized
    fun findPluginForCapability(capabilityKey: String): JarvisPlugin? {
        val owner = capabilityOwners[capabilityKey] ?: return null
        val entry = entries[owner] ?: return null
        return if (entry.enabled) entry.plugin else null
    }

    @Synchronized
    fun recordRunOutcome(pluginId: String, outcome: PluginExecutionOutcome) {
        val current = entries[pluginId] ?: return
        val updated = if (outcome.success || outcome.needsConfirmation != null || outcome.clarifyFirst != null) {
            current.copy(
                successCount = current.successCount + 1,
                consecutiveFailures = 0,
                lastError = null,
                lastTroubleshootingHint = null
            )
        } else {
            current.copy(
                failureCount = current.failureCount + 1,
                consecutiveFailures = current.consecutiveFailures + 1,
                lastError = outcome.blockedReason ?: outcome.userReply.take(140),
                lastTroubleshootingHint = outcome.trace?.troubleshootingHint
            )
        }
        entries[pluginId] = updated
        syncToCapabilityRegistry(updated)
    }

    fun inspectPluginHealth(
        probeRequest: PluginRequest = PluginRequest("health check", "health check")
    ): List<PluginHealthReport> {
        val snapshot = synchronized(this) { entries.values.toList() }
        return snapshot.map { entry ->
            val candidates = runCatching { entry.plugin.evaluateMethodCandidates(probeRequest) }.getOrDefault(emptyList())
            val availableMethods = candidates.filter { it.isAvailable }.map { it.method }.distinct()
            val missing = candidates.filter { !it.isAvailable && !it.missingRequirement.isNullOrBlank() }
                .mapNotNull { it.missingRequirement }
                .distinct()

            val healthState = when {
                !entry.enabled -> PluginHealthState.DISABLED
                entry.consecutiveFailures >= 3 -> PluginHealthState.DEGRADED
                availableMethods.isEmpty() && missing.any { it.contains("oauth", ignoreCase = true) } ->
                    PluginHealthState.BLOCKED_AUTH
                availableMethods.isEmpty() && missing.isNotEmpty() ->
                    PluginHealthState.BLOCKED_PERMISSION
                else -> PluginHealthState.READY
            }

            PluginHealthReport(
                pluginId = entry.plugin.pluginId,
                displayName = entry.plugin.displayName,
                version = entry.plugin.version,
                domain = entry.plugin.domain,
                enabled = entry.enabled,
                healthState = healthState,
                availableMethods = availableMethods,
                missingRequirements = missing,
                successCount = entry.successCount,
                failureCount = entry.failureCount,
                consecutiveFailures = entry.consecutiveFailures,
                lastError = entry.lastError,
                troubleshootingHint = entry.lastTroubleshootingHint ?: missing.firstOrNull()
            )
        }
    }

    fun selectCandidatePlugins(request: PluginRequest, minScore: Int = 55): List<Pair<JarvisPlugin, Int>> {
        val enabledPlugins = synchronized(this) {
            entries.values.filter { it.enabled }.map { it.plugin }
        }
        return enabledPlugins.mapNotNull { plugin ->
            val score = runCatching { plugin.matchScore(request) }.getOrDefault(0)
            if (score >= minScore) plugin to score else null
        }.sortedByDescending { it.second }
    }

    fun executeBestPluginSync(request: PluginRequest, minScore: Int = 55): PluginExecutionOutcome? {
        val candidates = selectCandidatePlugins(request, minScore)
        if (candidates.isEmpty()) return null
        var lastOutcome: PluginExecutionOutcome? = null
        for ((plugin, _) in candidates.take(2)) {
            val outcome = runCatching { plugin.executeSync(request) }.getOrElse { err ->
                PluginExecutionOutcome(
                    handled = false,
                    success = false,
                    userReply = err.localizedMessage ?: "Plugin execution error.",
                    blockedReason = err.javaClass.simpleName
                )
            }
            if (outcome.handled) {
                recordRunOutcome(plugin.pluginId, outcome)
                if (outcome.success || outcome.needsConfirmation != null || outcome.clarifyFirst != null) {
                    return outcome
                }
                if (lastOutcome == null) lastOutcome = outcome
            }
        }
        return lastOutcome
    }

    suspend fun executeBestPluginAsync(request: PluginRequest, minScore: Int = 55): PluginExecutionOutcome? {
        val candidates = selectCandidatePlugins(request, minScore)
        if (candidates.isEmpty()) return null
        var lastOutcome: PluginExecutionOutcome? = null
        for ((plugin, _) in candidates.take(2)) {
            val outcome = runCatching { plugin.executeSuspend(request) }.getOrElse { err ->
                PluginExecutionOutcome(
                    handled = false,
                    success = false,
                    userReply = err.localizedMessage ?: "Plugin execution error.",
                    blockedReason = err.javaClass.simpleName
                )
            }
            if (outcome.handled) {
                recordRunOutcome(plugin.pluginId, outcome)
                if (outcome.success || outcome.needsConfirmation != null || outcome.clarifyFirst != null) {
                    return outcome
                }
                if (lastOutcome == null) lastOutcome = outcome
            }
        }
        return lastOutcome
    }

    private fun syncToCapabilityRegistry(entry: RegisteredPluginEntry) {
        val reg = capabilityRegistry ?: return
        val plugin = entry.plugin
        val reliability = (95 - entry.consecutiveFailures * 12).coerceIn(50, 99)
        reg.registerAndEvaluateCapability(
            CapabilityPackDescriptor(
                id = "plugin_${plugin.pluginId}",
                name = "${plugin.displayName} v${plugin.version}",
                systemRange = "Internal Plugin (${plugin.domain.label})",
                category = plugin.domain.label,
                compatibilityScore = 96,
                securityScore = 98,
                reliabilityScore = reliability,
                estimatedCostTier = if (IntegrationMethod.DIRECT_API in plugin.supportedMethods) "Low" else "Zero",
                requiredPermissions = plugin.requiredPermissions,
                enabled = entry.enabled,
                description = plugin.capabilityKeys.joinToString(", ")
            )
        )
    }
}
