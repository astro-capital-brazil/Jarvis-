package com.example.intelligence

import android.content.Context
import com.example.data.JarvisVaultRepository
import com.example.data.SupabaseAiClient
import com.example.hardware.JarvisNotificationListenerService
import com.example.hardware.JarvisPermissionManager
import java.util.Locale

object NaturalResponseComposer {

    private val narrationPrefixes = listOf(
        Regex("^(?:opening|launching|scanning|checking|invoking|calling|clicking|searching)\\s+[^.]{1,60}(?:now|\\.{3})\\s*", RegexOption.IGNORE_CASE),
        Regex("^(?:sure!?|certainly!?|of course!?)\\s*(?:i(?:'d| would) be happy to help(?: with that)?[!.]?)\\s*", RegexOption.IGNORE_CASE)
    )

    fun polish(rawReply: String): String {
        var text = rawReply.trim()
        narrationPrefixes.forEach { regex ->
            text = text.replace(regex, "").trim()
        }
        return text
    }
}

object JarvisCorePluginFactory {

    fun registerDefaultPlugins(
        manager: JarvisPluginManager,
        context: Context?,
        devicePort: JarvisDevicePort,
        permissionManager: JarvisPermissionManager,
        vaultRepository: JarvisVaultRepository?,
        appRegistry: AndroidAppCapabilityRegistry?,
        googleServicesBridge: GoogleServicesBridge?,
        universalInteractionEngine: UniversalAppInteractionEngine?,
        fileEngine: DownloadAndFileEngine?,
        creativeEngine: CreativeStudioEngine?,
        researchEngine: ResearchAndKnowledgeEngine?,
        navigationEngine: NavigationLocationEngine?,
        supabaseAiClient: SupabaseAiClient?
    ) {
        manager.registerPlugin(
            EmailPlugin(
                permissionManager = permissionManager,
                appRegistry = appRegistry,
                googleServicesBridge = googleServicesBridge,
                devicePort = devicePort
            )
        )
        if (context != null) {
            manager.registerPlugin(
                MessagingPlugin(
                    context = context,
                    permissionManager = permissionManager,
                    appRegistry = appRegistry,
                    universalInteractionEngine = universalInteractionEngine
                )
            )
        }
        manager.registerPlugin(
            CalendarSchedulePlugin(
                permissionManager = permissionManager,
                googleServicesBridge = googleServicesBridge,
                vaultRepository = vaultRepository,
                devicePort = devicePort
            )
        )
        if (navigationEngine != null) {
            manager.registerPlugin(NavigationLocationPlugin(navigationEngine))
        }
        if (context != null && researchEngine != null && creativeEngine != null) {
            manager.registerPlugin(
                ResearchToDocumentPlugin(
                    context = context,
                    devicePort = devicePort,
                    researchEngine = researchEngine,
                    creativeEngine = creativeEngine,
                    fileEngine = fileEngine,
                    vaultRepository = vaultRepository,
                    supabaseAiClient = supabaseAiClient
                )
            )
        }
        if (context != null && fileEngine != null) {
            manager.registerPlugin(
                FilesAndDocumentsPlugin(
                    context = context,
                    fileEngine = fileEngine,
                    vaultRepository = vaultRepository,
                    googleServicesBridge = googleServicesBridge
                )
            )
        }
        if (appRegistry != null && universalInteractionEngine != null) {
            manager.registerPlugin(
                AppDiscoveryAndUsagePlugin(
                    appRegistry = appRegistry,
                    universalInteractionEngine = universalInteractionEngine
                )
            )
        }
    }
}

/**
 * Coordinates cross-domain multi-plugin workflows (Calendar->Navigation, Research->Document,
 * Notification/Email->Summarize->Reply, File->Summarize->Share) and automatic single-plugin
 * selection with transparent fallback across Method A / Method B / Method C.
 */
class MultiPluginCoordinator(
    val pluginManager: JarvisPluginManager,
    private val context: Context?,
    private val securityAgent: SecurityAgent? = null
) {

    fun tryCoordinateSync(
        rawInput: String,
        autonomyLevel: AutonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED
    ): OrchestratorOutcome? {
        val request = buildRequest(rawInput, autonomyLevel, preferAsyncOnline = false)
        return executeWorkflowOrPluginSync(request)?.let { wrapOutcome(it) }
    }

    suspend fun tryCoordinateAsync(
        rawInput: String,
        autonomyLevel: AutonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED
    ): OrchestratorOutcome? {
        val request = buildRequest(rawInput, autonomyLevel, preferAsyncOnline = true)
        return executeWorkflowOrPluginAsync(request)?.let { wrapOutcome(it) }
    }

    private fun buildRequest(
        rawInput: String,
        autonomyLevel: AutonomyLevel,
        preferAsyncOnline: Boolean
    ): PluginRequest {
        val normalized = ContextAndNluEngine.normalizeNaturalText(rawInput)
        return PluginRequest(
            rawInput = rawInput,
            normalizedText = normalized,
            lowerText = normalized.lowercase(Locale.ROOT),
            preferAsyncOnline = preferAsyncOnline,
            autonomyLevel = autonomyLevel
        )
    }

    private fun wrapOutcome(outcome: PluginExecutionOutcome): OrchestratorOutcome? {
        val polished = NaturalResponseComposer.polish(outcome.userReply)
        return outcome.copy(userReply = polished).toOrchestratorOutcome()
    }

    private fun executeWorkflowOrPluginSync(request: PluginRequest): PluginExecutionOutcome? {
        val secEval = securityAgent?.evaluateUserInput(request.rawInput)
        if (secEval != null && !secEval.allowed) {
            return PluginExecutionOutcome(
                handled = true,
                success = false,
                userReply = secEval.blockMessage ?: "Blocked unsafe request.",
                categoryTag = "Security"
            )
        }

        if (isCalendarToNavigationChain(request.lowerText)) {
            return runCalendarToNavigationSync(request)
        }
        if (isMessageInspectAndReplyChain(request.lowerText)) {
            return runMessageInspectAndReply(request)
        }
        return pluginManager.executeBestPluginSync(request)
    }

    private suspend fun executeWorkflowOrPluginAsync(request: PluginRequest): PluginExecutionOutcome? {
        val secEval = securityAgent?.evaluateUserInput(request.rawInput)
        if (secEval != null && !secEval.allowed) {
            return PluginExecutionOutcome(
                handled = true,
                success = false,
                userReply = secEval.blockMessage ?: "Blocked unsafe request.",
                categoryTag = "Security"
            )
        }

        if (isCalendarToNavigationChain(request.lowerText)) {
            return runCalendarToNavigationAsync(request)
        }
        if (isMessageInspectAndReplyChain(request.lowerText)) {
            return runMessageInspectAndReply(request)
        }
        return pluginManager.executeBestPluginAsync(request)
    }

    private fun isCalendarToNavigationChain(lower: String): Boolean {
        val hasCalendarCue = lower.contains("calendar") || lower.contains("next event") ||
            lower.contains("next meeting") || lower.contains("next class")
        val hasNavCue = lower.contains("navigat") || lower.contains("direction") ||
            lower.contains("route") || lower.contains("take me there") || lower.contains("get there")
        return hasCalendarCue && hasNavCue
    }

    private fun runCalendarToNavigationSync(request: PluginRequest): PluginExecutionOutcome? {
        val calPlugin = pluginManager.findPluginForCapability("calendar.next_event") ?: return null
        val calOutcome = calPlugin.executeSync(request)
        pluginManager.recordRunOutcome(calPlugin.pluginId, calOutcome)
        return completeCalendarToNavigation(request, calOutcome)
    }

    private suspend fun runCalendarToNavigationAsync(request: PluginRequest): PluginExecutionOutcome? {
        val calPlugin = pluginManager.findPluginForCapability("calendar.next_event") ?: return null
        val calOutcome = calPlugin.executeSuspend(request)
        pluginManager.recordRunOutcome(calPlugin.pluginId, calOutcome)
        return completeCalendarToNavigation(request, calOutcome)
    }

    private fun completeCalendarToNavigation(
        request: PluginRequest,
        calOutcome: PluginExecutionOutcome
    ): PluginExecutionOutcome {
        if (!calOutcome.success) return calOutcome
        val title = calOutcome.artifacts["EVENT_TITLE"].orEmpty()
        val time = calOutcome.artifacts["EVENT_TIME"].orEmpty()
        val location = calOutcome.artifacts["EVENT_LOCATION"].orEmpty()

        if (location.isBlank()) {
            return PluginExecutionOutcome(
                handled = true,
                success = true,
                userReply = "Your next event is $title ($time), but it doesn't have a location saved. Tell me the address and I'll load the route.",
                categoryTag = "Calendar & Navigation",
                artifacts = calOutcome.artifacts
            )
        }

        val navPlugin = pluginManager.findPluginForCapability("navigation.route")
            ?: return PluginExecutionOutcome(
                handled = true,
                success = false,
                userReply = "Your next event is $title ($time) at $location, though navigation controls aren't ready right now.",
                categoryTag = "Calendar & Navigation",
                artifacts = calOutcome.artifacts
            )

        val navReq = request.copy(
            sharedArtifacts = request.sharedArtifacts + calOutcome.artifacts
        )
        val navOutcome = navPlugin.executeSync(navReq)
        pluginManager.recordRunOutcome(navPlugin.pluginId, navOutcome)

        val combinedReply = if (navOutcome.success) {
            "Your next event is $title ($time) at $location. I've loaded the route for you."
        } else {
            "Your next event is $title ($time) at $location, but I couldn't open Maps: ${navOutcome.userReply}"
        }
        return PluginExecutionOutcome(
            handled = true,
            success = navOutcome.success,
            userReply = combinedReply,
            categoryTag = "Calendar & Navigation",
            artifacts = calOutcome.artifacts + navOutcome.artifacts,
            actionResults = calOutcome.actionResults + navOutcome.actionResults,
            blockedReason = navOutcome.blockedReason
        )
    }

    private fun isMessageInspectAndReplyChain(lower: String): Boolean {
        val mentionsMsg = lower.contains("message") || lower.contains("whatsapp") ||
            lower.contains("telegram") || lower.contains("notification")
        val hasReplyBody = Regex("\\b(?:reply|respond)\\b.*\\b(?:saying|with|that|:)\\s+.+$", RegexOption.IGNORE_CASE)
            .containsMatchIn(lower)
        val hasFindCue = lower.contains("find") || lower.contains("check") || lower.contains("read")
        return mentionsMsg && hasReplyBody && hasFindCue
    }

    private fun runMessageInspectAndReply(request: PluginRequest): PluginExecutionOutcome? {
        val msgPlugin = pluginManager.findPluginForCapability("messaging.read") ?: return null
        val replyMatch = Regex("\\b(?:reply|respond)(?:\\s+to\\s+it)?\\s+(?:saying|with|that|:)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(request.normalizedText) ?: return null
        val replyText = replyMatch.groupValues[1].trim()
        if (replyText.isBlank()) return null

        val inspectOnly = request.normalizedText
            .replace(replyMatch.value, "")
            .replace(Regex("[,;\\s]+(?:and|then)$", RegexOption.IGNORE_CASE), "")
            .trim()
        val inspectOutcome = msgPlugin.executeSync(
            request.copy(
                rawInput = inspectOnly,
                normalizedText = inspectOnly,
                lowerText = inspectOnly.lowercase(Locale.ROOT)
            )
        )
        if (!inspectOutcome.success) return inspectOutcome

        val sender = inspectOutcome.artifacts["SENDER"].orEmpty()
        val app = inspectOutcome.artifacts["SOURCE_APP"].orEmpty()
        val ctx = context ?: return inspectOutcome

        val candidate = JarvisNotificationListenerService.findReplyableNotifications(
            senderOrTopicQuery = sender,
            appFilter = app.takeIf { it.isNotBlank() },
            limit = 1
        ).firstOrNull()

        return if (candidate != null) {
            val sendRes = JarvisNotificationListenerService.sendInlineReply(ctx, candidate, replyText)
            val reply = if (sendRes.success) {
                "Found the message from $sender on $app and sent your reply: \"$replyText\"."
            } else {
                "Found the message from $sender, but couldn't send the inline reply: ${sendRes.userMessage}"
            }
            PluginExecutionOutcome(
                handled = true,
                success = sendRes.success,
                userReply = reply,
                categoryTag = "Messaging",
                artifacts = inspectOutcome.artifacts,
                actionResults = listOf(sendRes),
                blockedReason = sendRes.failureReason
            )
        } else {
            val opened = JarvisNotificationListenerService.tryOpenLatestNotification(sender.ifBlank { app })
            val msg = if (opened != null) {
                "Found the message from $sender, though $app didn't support quick reply here—I opened the chat so you can send \"$replyText\"."
            } else {
                "Found the message from $sender, though I couldn't send a quick reply automatically. ${inspectOutcome.userReply}"
            }
            PluginExecutionOutcome(
                handled = true,
                success = opened != null,
                userReply = msg,
                categoryTag = "Messaging",
                artifacts = inspectOutcome.artifacts
            )
        }
    }

    fun buildInternalPluginReadinessSummary(): String {
        val reports = pluginManager.inspectPluginHealth()
        if (reports.isEmpty()) return ""
        return reports.joinToString("; ") { r ->
            val methods = if (r.availableMethods.isEmpty()) "none" else r.availableMethods.joinToString("/") { it.name }
            "${r.displayName} v${r.version} [${r.healthState.name}, methods=$methods]"
        }
    }
}
