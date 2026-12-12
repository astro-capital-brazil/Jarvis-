package com.example.intelligence

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.hardware.JarvisAccessibilityService
import com.example.hardware.JarvisNotificationListenerService
import com.example.hardware.JarvisPermissionManager
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID

private const val TAG = "UniversalInteraction"

/**
 * Result produced when evaluating whether an action should execute immediately or prepare a safe handoff.
 */
data class FinancialTransferDraft(
    val amountText: String,
    val recipientName: String,
    val requestedAppHint: String? = null,
    val selectedProfile: AppCapabilityProfile
)

/**
 * Shared Universal App Interaction & Execution Engine.
 * Routes cross-app intents, dynamic app capability queries, screen/notification interaction,
 * SAF/UsageStats queries, and safe financial/payment preparation through one shared intelligence layer.
 */
class UniversalAppInteractionEngine(
    private val context: Context,
    private val appRegistry: AndroidAppCapabilityRegistry,
    private val devicePort: JarvisDevicePort,
    private val permissionManager: JarvisPermissionManager,
    private val securityAgent: SecurityAgent? = null,
    private val fileEngine: DownloadAndFileEngine? = null,
    private val googleServicesBridge: GoogleServicesBridge? = null
) {

    fun tryHandleCommand(rawInput: String): OrchestratorOutcome? {
        val normalized = ContextAndNluEngine.normalizeNaturalText(rawInput)
        val lower = normalized.lowercase(Locale.ROOT)

        // 1. Dynamic App Capability & Inventory Discovery Queries
        if (isAppDiscoveryQuery(lower)) {
            val category = detectCategoryFromQuery(lower)
            val profiles = if (category != null) {
                appRegistry.findAppsByCategory(category)
            } else {
                appRegistry.getCurrentProfiles()
            }
            val reply = if (category == AppFunctionalCategory.FINANCE_PAYMENT && profiles.isEmpty()) {
                "I checked your installed applications dynamically and didn't find a banking or wallet app matching payment categories yet. Refresh the registry or tell me the exact banking app name."
            } else {
                appRegistry.formatRegistrySummary(category)
            }
            return OrchestratorOutcome.ExecutedReply(
                replyText = reply,
                speakAloud = true,
                categoryTag = "App Discovery"
            )
        }

        // 2. Refresh app registry on demand
        if (lower.contains("refresh app registry") || lower.contains("rescan installed apps") || lower.contains("scan my apps")) {
            val count = appRegistry.refreshRegistry("user_command").size
            return OrchestratorOutcome.ExecutedReply(
                replyText = "Refreshed JARVIS App Capability Registry dynamically: $count launchable/capable app(s) indexed.",
                speakAloud = true,
                categoryTag = "App Discovery"
            )
        }

        // 3. UsageStatsManager Screen-Time & App Usage Queries
        if (lower.contains("app usage") || lower.contains("screen time") ||
            lower.contains("most used app") || lower.contains("what apps did i use") ||
            lower.contains("recent apps usage")
        ) {
            val usageResult = devicePort.getRecentAppUsageSummary(hoursBack = 24)
            return OrchestratorOutcome.ExecutedReply(
                replyText = usageResult.userMessage,
                results = listOf(usageResult),
                speakAloud = true,
                categoryTag = "Usage Analytics"
            )
        }

        // 4. Google Account & Services Honest Status / Local Contacts & Calendar Bridge
        if (googleServicesBridge != null && isGoogleServicesQuery(lower)) {
            val report = when {
                lower.contains("calendar") && (lower.contains("today") || lower.contains("upcoming") || lower.contains("schedule") || lower.contains("events")) ->
                    googleServicesBridge.summarizeUpcomingLocalCalendarEvents()
                else ->
                    googleServicesBridge.buildHonestCapabilityReport()
            }
            return OrchestratorOutcome.ExecutedReply(
                replyText = report,
                speakAloud = true,
                categoryTag = "Google Services"
            )
        }

        // 5. Authorized SAF Folders & File Listing
        if (fileEngine != null && (lower.contains("authorized folder") || lower.contains("saf folder") ||
                lower.contains("persisted folder") || lower.contains("indexed files summary"))
        ) {
            val trees = fileEngine.getPersistedSafTreeUris()
            val files = fileEngine.scanAllPermittedFiles()
            val summary = buildString {
                append("**Storage Access Framework & Vault Summary**\n")
                append("• Authorized SAF Folder URIs: ${trees.size}\n")
                if (trees.isNotEmpty()) {
                    trees.take(5).forEach { uri -> append("  - $uri\n") }
                }
                append("• Total Permitted Indexed Files: ${files.size}\n")
                files.take(6).forEach { f ->
                    append("  - ${f.name} [${f.sourceScope}] (${DownloadAndFileEngine.formatBytes(f.sizeBytes)})\n")
                }
            }.trim()
            return OrchestratorOutcome.ExecutedReply(
                replyText = summary,
                speakAloud = true,
                categoryTag = "Files & SAF"
            )
        }

        // 6. Safe Financial / Payment Preparation (never auto-submits, never touches PIN/biometric)
        parseFinancialTransferIntent(normalized)?.let { outcome ->
            return outcome
        }

        // 7. Cross-app Search ("search youtube for ...", "search spotify for ...", "search <app> for ...")
        parseCrossAppSearchIntent(normalized)?.let { result ->
            return OrchestratorOutcome.ExecutedReply(
                replyText = result.userMessage,
                results = listOf(result),
                speakAloud = true,
                categoryTag = "Cross-App Control"
            )
        }

        // 8. Notification Inline Reply targeting a specific app or sender ("reply to WhatsApp message from Alex saying ...")
        parseTargetedNotificationReply(normalized)?.let { result ->
            return OrchestratorOutcome.ExecutedReply(
                replyText = result.userMessage,
                results = listOf(result),
                speakAloud = true,
                categoryTag = "Notification Reply"
            )
        }

        // 9. Explicit URL launch into preferred browser
        if (lower.startsWith("open ") && Regex("https?://\\S+", RegexOption.IGNORE_CASE).containsMatchIn(normalized)) {
            val url = Regex("https?://\\S+", RegexOption.IGNORE_CASE).find(normalized)?.value.orEmpty()
            val res = devicePort.openBrowserVerified(url)
            return OrchestratorOutcome.ExecutedReply(
                replyText = res.userMessage,
                results = listOf(res),
                speakAloud = true,
                categoryTag = "Browser"
            )
        }

        return null
    }

    /**
     * Executes an explicitly user-confirmed step prepared by [UniversalAppInteractionEngine].
     */
    fun executeConfirmedPlanStep(actionName: String): ActionExecutionResult? {
        if (!actionName.startsWith(PREFIX_FINANCIAL_PREPARE)) return null
        val parts = actionName.removePrefix(PREFIX_FINANCIAL_PREPARE).split("|")
        val pkg = parts.getOrNull(0).orEmpty().trim()
        val appLabel = parts.getOrNull(1).orEmpty().ifBlank { "Payment App" }
        val amount = parts.getOrNull(2).orEmpty().ifBlank { "requested amount" }
        val recipient = parts.getOrNull(3).orEmpty().ifBlank { "recipient" }

        securityAgent?.recordAudit(
            category = "FINANCIAL_HANDOFF",
            severity = "INFO",
            summary = "Confirmed Financial Handoff: $appLabel ($pkg) | Amount=$amount | Recipient=$recipient",
            allowed = true
        )

        val launchResult = if (pkg.isNotBlank()) {
            devicePort.openAppVerified(appLabel, pkg)
        } else {
            ActionExecutionResult(
                success = false,
                toolName = "FINANCIAL_PREPARE",
                target = appLabel,
                methodUsed = "registry_handoff",
                userMessage = "No target banking package selected to open.",
                rootCause = FailureRootCause.NOT_INSTALLED
            )
        }

        return if (launchResult.success) {
            launchResult.copy(
                toolName = "FINANCIAL_PREPARE",
                methodUsed = "confirmed_secure_handoff",
                userMessage = "Opened $appLabel for your $amount transfer to $recipient. Complete the final amount check and authorize manually with your PIN or biometrics — JARVIS never enters PINs or auto-submits financial transfers."
            )
        } else {
            launchResult
        }
    }

    private fun parseFinancialTransferIntent(normalized: String): OrchestratorOutcome? {
        val lower = normalized.lowercase(Locale.ROOT)
        val hasTransferVerb = Regex("\\b(?:send|transfer|pay|wire)\\b").containsMatchIn(lower)
        if (!hasTransferVerb) return null

        val financeApps = appRegistry.findAppsByCategory(AppFunctionalCategory.FINANCE_PAYMENT)
        val explicitlyMentionsMoney = Regex("(?:₦|ngn|naira|\\$|usd|gbp|eur|bank|opay|palmpay|kuda|moniepoint|gtbank|zenith|uba|access|paypal|venmo|cash ?app|money)").containsMatchIn(lower)
        val amountMatch = Regex("(?:₦|\\$|ngn|naira|usd)?\\s*(\\d[\\d,]*(?:\\.\\d{1,2})?)\\s*(?:ngn|naira|usd|dollars?)?", RegexOption.IGNORE_CASE).find(normalized)
        if (!explicitlyMentionsMoney && amountMatch == null) return null

        val amountStr = amountMatch?.value?.trim()?.takeIf { it.isNotBlank() } ?: ""
        val recipient = Regex("\\bto\\s+([A-Za-z][A-Za-z0-9 ._-]{1,40})", RegexOption.IGNORE_CASE)
            .find(normalized)?.groupValues?.getOrNull(1)
            ?.replace(Regex("\\s+(?:on|via|using|with|from)\\s+.*$", RegexOption.IGNORE_CASE), "")
            ?.trim()
            .orEmpty()

        val appHint = Regex("\\b(?:via|using|on|with)\\s+([A-Za-z0-9 ._]{2,30})", RegexOption.IGNORE_CASE)
            .find(normalized)?.groupValues?.getOrNull(1)?.trim()

        if (financeApps.isEmpty()) {
            return OrchestratorOutcome.ExecutedReply(
                replyText = "I detected a financial transfer request, but no banking or wallet app was discovered in your installed apps registry. Tell me the exact app name or install your banking app first.",
                speakAloud = true,
                categoryTag = "Financial Safety"
            )
        }

        val matchedApp = if (!appHint.isNullOrBlank()) {
            financeApps.firstOrNull {
                it.appName.contains(appHint, ignoreCase = true) ||
                    it.packageName.contains(appHint, ignoreCase = true)
            } ?: appRegistry.findBestAppForQuery(appHint)
        } else if (financeApps.size == 1) {
            financeApps.first()
        } else {
            financeApps.firstOrNull { lower.contains(it.appName.lowercase(Locale.ROOT)) }
        }

        if (amountStr.isBlank() || recipient.isBlank() || matchedApp == null) {
            val appOptions = financeApps.take(5).joinToString(", ") { it.appName }
            val clarifyQuestion = buildString {
                append("Before I prepare that transfer handoff, clarify the missing details: ")
                val missing = mutableListOf<String>()
                if (amountStr.isBlank()) missing.add("exact amount")
                if (recipient.isBlank()) missing.add("recipient name")
                if (matchedApp == null) missing.add("which app to open ($appOptions)")
                append(missing.joinToString(", "))
                append(". I will only open the app for you — you must enter your PIN/biometric yourself.")
            }
            return OrchestratorOutcome.ClarifyFirst(
                question = clarifyQuestion,
                options = financeApps.take(4).map { it.appName }
            )
        }

        val prompt = "Confirm opening ${matchedApp.appName} to prepare a transfer of $amountStr to $recipient. You will verify details and authenticate manually inside ${matchedApp.appName} (JARVIS never bypasses PIN or biometric security)."
        val safeActionToken = "$PREFIX_FINANCIAL_PREPARE${matchedApp.packageName}|${matchedApp.appName}|$amountStr|$recipient"
        val plan = ExecutionPlan(
            planId = UUID.randomUUID().toString(),
            goal = "Prepare $amountStr transfer to $recipient via ${matchedApp.appName}",
            originalCommand = normalized,
            steps = listOf(
                PlanStep(
                    stepIndex = 1,
                    tool = ToolCategory.SYSTEM_SETTING,
                    actionName = safeActionToken,
                    target = matchedApp.appName,
                    rationale = "User-confirmed secure handoff to banking/payment app (manual biometric/PIN required)",
                    lowRisk = false,
                    requiresConfirmation = true
                )
            ),
            requiresConfirmation = true,
            confirmationPrompt = prompt
        )
        return OrchestratorOutcome.NeedsConfirmation(
            pending = PendingActionConfirmation(
                id = plan.planId,
                title = "Payment Handoff: ${matchedApp.appName}",
                prompt = prompt,
                plan = plan
            ),
            displayMessage = prompt
        )
    }

    private fun parseCrossAppSearchIntent(normalized: String): ActionExecutionResult? {
        val match = Regex(
            "^search\\s+([A-Za-z0-9 ._]{2,30})\\s+(?:for|about)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).find(normalized.trim()) ?: return null

        val targetAppRaw = match.groupValues[1].trim()
        val query = match.groupValues[2].trim()
        if (targetAppRaw.equals("google", ignoreCase = true) || targetAppRaw.equals("web", ignoreCase = true)) {
            val encoded = URLEncoder.encode(query, "UTF-8")
            return devicePort.openBrowserVerified("https://www.google.com/search?q=$encoded")
        }
        if (targetAppRaw.contains("youtube", ignoreCase = true) && !targetAppRaw.contains("music", ignoreCase = true)) {
            val encoded = URLEncoder.encode(query, "UTF-8")
            return tryIntentOrFallbackLaunch(
                packageHint = "com.google.android.youtube",
                appLabel = "YouTube",
                primaryIntent = Intent(Intent.ACTION_SEARCH).apply {
                    setPackage("com.google.android.youtube")
                    putExtra("query", query)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                fallbackUrl = "https://www.youtube.com/results?search_query=$encoded",
                query = query
            )
        }
        if (targetAppRaw.contains("play store", ignoreCase = true)) {
            return devicePort.openPlayStoreSearch(query)
        }

        val profile = appRegistry.findBestAppForQuery(targetAppRaw)
            ?: return ActionExecutionResult(
                success = false,
                toolName = "UNIVERSAL_APP_SEARCH",
                target = "$targetAppRaw: $query",
                methodUsed = "registry_lookup",
                userMessage = "I couldn't find \"$targetAppRaw\" in your installed apps registry.",
                rootCause = FailureRootCause.NOT_INSTALLED
            )

        // 1. Prefer Android Intent ACTION_SEARCH targeted at discovered package
        val searchIntent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage(profile.packageName)
            putExtra("query", query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (startActivitySafe(searchIntent)) {
            return ActionExecutionResult(
                success = true,
                toolName = "UNIVERSAL_APP_SEARCH",
                target = "${profile.appName}: $query",
                methodUsed = AppInteractionMethod.INTENT_VIEW_SEARCH.name,
                packageLaunched = profile.packageName,
                userMessage = "Searching ${profile.appName} for \"$query\"."
            )
        }

        // 2. Fallback to launching the app + optional Accessibility input if enabled & screen is non-sensitive
        val launched = devicePort.openAppVerified(profile.appName, profile.packageName)
        if (launched.success) {
            val acc = JarvisAccessibilityService.activeInstance
            val (sensitive, _) = acc?.detectSensitiveAuthScreen() ?: (false to null)
            if (acc != null && !sensitive) {
                acc.scheduleInAppSequence(
                    textToInput = query,
                    inputHint = "search",
                    clickLabelsAfter = listOf("Search"),
                    delayMs = 1200L
                )
                return launched.copy(
                    methodUsed = AppInteractionMethod.ACCESSIBILITY_UI_CONTROL.name,
                    userMessage = "Opened ${profile.appName} and queued accessibility search input for \"$query\"."
                )
            }
            return launched.copy(
                methodUsed = AppInteractionMethod.DIRECT_LAUNCH.name,
                userMessage = "Opened ${profile.appName} for your \"$query\" search."
            )
        }
        return launched
    }

    private fun parseTargetedNotificationReply(normalized: String): ActionExecutionResult? {
        val match = Regex(
            "^reply\\s+(?:to\\s+)?(?:my\\s+|the\\s+)?(?:(whatsapp|telegram|messenger|instagram|messages|sms)\\s+)?(?:notification|message|chat)?(?:\\s+from\\s+([A-Za-z0-9 ._]{1,35}))?\\s+(?:saying|with|that|:)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).find(normalized.trim()) ?: return null

        val appFilter = match.groupValues[1].trim().takeIf { it.isNotBlank() }
        val senderHint = match.groupValues[2].trim()
        val replyBody = match.groupValues[3].trim()
        if (replyBody.isBlank()) return null

        val candidates = JarvisNotificationListenerService.findReplyableNotifications(
            senderOrTopicQuery = senderHint,
            appFilter = appFilter,
            limit = 3
        )
        val target = candidates.firstOrNull()
        if (target != null) {
            appRegistry.markInlineReplyObserved(target.appPackage)
            return JarvisNotificationListenerService.sendInlineReply(context, target, replyBody)
        }

        val fallbackSearch = JarvisNotificationListenerService.searchCaptured(
            query = senderHint,
            appFilter = appFilter,
            limit = 1
        ).firstOrNull()
        if (fallbackSearch != null) {
            val opened = JarvisNotificationListenerService.tryOpenLatestNotification(
                senderHint.ifBlank { appFilter }
            )
            if (opened != null) {
                return ActionExecutionResult(
                    success = true,
                    toolName = "NOTIFICATION_HANDOFF",
                    target = opened.senderOrTitle,
                    methodUsed = "notification_content_intent",
                    packageLaunched = opened.appPackage,
                    userMessage = "${opened.appName} didn't expose an inline RemoteInput reply handle for ${opened.senderOrTitle}, so I opened the thread for you."
                )
            }
        }
        return null
    }

    private fun tryIntentOrFallbackLaunch(
        packageHint: String,
        appLabel: String,
        primaryIntent: Intent,
        fallbackUrl: String,
        query: String
    ): ActionExecutionResult {
        if (startActivitySafe(primaryIntent)) {
            return ActionExecutionResult(
                success = true,
                toolName = "UNIVERSAL_APP_SEARCH",
                target = "$appLabel: $query",
                methodUsed = AppInteractionMethod.INTENT_VIEW_SEARCH.name,
                packageLaunched = packageHint,
                userMessage = "Searching $appLabel for \"$query\"."
            )
        }
        return devicePort.openBrowserVerified(fallbackUrl)
    }

    private fun startActivitySafe(intent: Intent): Boolean {
        return runCatching {
            val resolved = intent.resolveActivity(context.packageManager)
            if (resolved == null) return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.onFailure { err ->
            Log.w(TAG, "Intent start failed: ${err.message}")
        }.getOrDefault(false)
    }

    private fun isAppDiscoveryQuery(lower: String): Boolean {
        return lower.contains("what apps can you") ||
            lower.contains("which apps can you") ||
            lower.contains("installed apps") ||
            lower.contains("list my apps") ||
            lower.contains("what banking apps") ||
            lower.contains("discover apps") ||
            lower.contains("app capability registry")
    }

    private fun detectCategoryFromQuery(lower: String): AppFunctionalCategory? = when {
        lower.contains("bank") || lower.contains("payment") || lower.contains("finance") -> AppFunctionalCategory.FINANCE_PAYMENT
        lower.contains("music") || lower.contains("audio") -> AppFunctionalCategory.MEDIA_AUDIO
        lower.contains("messag") || lower.contains("chat") -> AppFunctionalCategory.MESSAGING
        lower.contains("email") || lower.contains("mail") -> AppFunctionalCategory.EMAIL
        lower.contains("browser") -> AppFunctionalCategory.BROWSER
        lower.contains("video") -> AppFunctionalCategory.MEDIA_VIDEO
        else -> null
    }

    private fun isGoogleServicesQuery(lower: String): Boolean {
        return lower.contains("google services") ||
            lower.contains("google account access") ||
            lower.contains("what google apps") ||
            lower.contains("drive access") ||
            lower.contains("gmail access") ||
            lower.contains("photos access") ||
            (lower.contains("calendar") && (lower.contains("upcoming") || lower.contains("today's events") || lower.contains("local calendar")))
    }

    companion object {
        const val PREFIX_FINANCIAL_PREPARE = "FINANCIAL_PREPARE|"
    }
}
