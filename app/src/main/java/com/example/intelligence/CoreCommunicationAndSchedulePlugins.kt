package com.example.intelligence

import android.content.Context
import com.example.data.JarvisVaultRepository
import com.example.hardware.JarvisNotificationListenerService
import com.example.hardware.JarvisPermissionManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Unified Email Plugin:
 * Method A: Future Workspace OAuth Adapter (gmail.readonly when authorized)
 * Method B: Captured email notifications via JarvisNotificationListenerService + installed email client handoff
 * Method C: Notification Listener permission readiness check
 */
class EmailPlugin(
    private val permissionManager: JarvisPermissionManager,
    private val appRegistry: AndroidAppCapabilityRegistry?,
    private val googleServicesBridge: GoogleServicesBridge?,
    private val devicePort: JarvisDevicePort
) : JarvisPlugin {

    override val pluginId: String = "plugin_email_unified"
    override val displayName: String = "Unified Email & Inbox"
    override val version: Int = 1
    override val domain: PluginDomain = PluginDomain.EMAIL
    override val capabilityKeys: Set<String> = setOf("email.find", "email.summarize", "email.read")
    override val supportedMethods: Set<IntegrationMethod> = setOf(
        IntegrationMethod.DIRECT_API,
        IntegrationMethod.ANDROID_APP_INTERACTION,
        IntegrationMethod.ANDROID_SYSTEM_CAPABILITY
    )
    override val requiredPermissions: List<String> = listOf("Notification Access (or Gmail Workspace OAuth)")

    override fun matchScore(request: PluginRequest): Int {
        val l = request.lowerText
        if (l.contains("gmail access") || l.contains("google account access") || l.contains("google services")) return 0
        val mentionsEmail = l.contains("email") || l.contains("gmail") || l.contains("inbox") || l.contains("mail")
        if (!mentionsEmail) return 0
        val wantsReadOrFind = l.contains("find") || l.contains("last") || l.contains("latest") ||
            l.contains("check") || l.contains("read") || l.contains("summarize") ||
            l.contains("summary") || l.contains("unread") || l.contains("recent") ||
            l.contains("from ") || l.contains("about ") || l.contains("what ")
        val isPureCompose = (l.startsWith("send an email") || l.startsWith("send email") ||
            l.startsWith("compose email") || l.startsWith("compose an email") ||
            l.startsWith("write email") || l.startsWith("write an email")) && !wantsReadOrFind
        if (isPureCompose) return 0
        return if (wantsReadOrFind) 92 else 0
    }

    override fun evaluateMethodCandidates(request: PluginRequest): List<IntegrationCandidate> {
        val oauthReady = googleServicesBridge?.workspaceAdapter?.isAuthorizedFor("gmail.readonly") == true
        val listenerEnabled = permissionManager.isNotificationListenerEnabled()
        val hasEmailApp = (appRegistry?.findAppsByCategory(AppFunctionalCategory.EMAIL)?.isNotEmpty() == true) ||
            devicePort.discoverAppsByCategory("email").isNotEmpty()
        return listOf(
            IntegrationCandidate(
                method = IntegrationMethod.DIRECT_API,
                label = "Google Workspace Gmail API",
                isAvailable = oauthReady,
                missingRequirement = if (oauthReady) null else "Requires Gmail Workspace OAuth scope",
                reliabilityScore = if (oauthReady) 98 else 0
            ),
            IntegrationCandidate(
                method = IntegrationMethod.ANDROID_APP_INTERACTION,
                label = "Android Email Notifications & App Handoff",
                isAvailable = listenerEnabled || JarvisNotificationListenerService.getLatestEmails(1).isNotEmpty() || hasEmailApp,
                missingRequirement = if (listenerEnabled) null else "Enable Notification Access to read incoming emails without OAuth",
                reliabilityScore = if (listenerEnabled) 86 else 55
            )
        )
    }

    override fun executeSync(request: PluginRequest): PluginExecutionOutcome =
        executeInternal(request, apiMessages = emptyList(), triedApi = false)

    override suspend fun executeSuspend(request: PluginRequest): PluginExecutionOutcome {
        val query = extractEmailFilter(request.normalizedText)
        val adapter = googleServicesBridge?.workspaceAdapter
        val apiReady = adapter?.isAuthorizedFor("gmail.readonly") == true
        val apiMessages = if (apiReady && request.preferAsyncOnline) {
            runCatching { adapter.fetchRecentGmailMessages(query, limit = 5) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        return executeInternal(request, apiMessages = apiMessages, triedApi = apiReady)
    }

    private fun executeInternal(
        request: PluginRequest,
        apiMessages: List<WorkspaceMessageSummary>,
        triedApi: Boolean
    ): PluginExecutionOutcome {
        val candidates = evaluateMethodCandidates(request)
        val attempts = mutableListOf<PluginMethodAttempt>()
        val filterHint = extractEmailFilter(request.normalizedText)
        val listenerEnabled = permissionManager.isNotificationListenerEnabled()

        if (triedApi) {
            attempts.add(
                PluginMethodAttempt(
                    method = IntegrationMethod.DIRECT_API,
                    label = "Workspace Gmail API",
                    succeeded = apiMessages.isNotEmpty(),
                    detail = if (apiMessages.isNotEmpty()) "${apiMessages.size} message(s)" else "No API results"
                )
            )
            if (apiMessages.isNotEmpty()) {
                val top = apiMessages.first()
                val summary = if (request.lowerText.contains("summar") || apiMessages.size == 1) {
                    "Your latest matching email is from ${top.sender} (${top.subject}): ${top.snippet.take(240)}."
                } else {
                    "You have ${apiMessages.size} recent matching email(s). Latest from ${top.sender} (${top.subject}): ${top.snippet.take(180)}."
                }
                return PluginExecutionOutcome(
                    handled = true,
                    success = true,
                    userReply = summary,
                    categoryTag = "Email",
                    artifacts = mapOf(
                        "EMAIL_SENDER" to top.sender,
                        "EMAIL_SUBJECT" to top.subject,
                        "EMAIL_BODY" to top.snippet,
                        "SOURCE_APP" to "Gmail"
                    ),
                    trace = IntegrationExecutionTrace(
                        pluginId = pluginId,
                        pluginVersion = version,
                        evaluatedMethods = candidates,
                        attempts = attempts,
                        selectedMethod = IntegrationMethod.DIRECT_API,
                        fallbackTriggered = false
                    )
                )
            }
        } else {
            attempts.add(
                PluginMethodAttempt(
                    method = IntegrationMethod.DIRECT_API,
                    label = "Workspace Gmail API",
                    succeeded = false,
                    detail = "OAuth scope not granted"
                )
            )
        }

        // Method B fallback: captured email notifications
        val allRecentEmails = JarvisNotificationListenerService.getLatestEmails(limit = 12)
        val matched = if (filterHint.isNotBlank()) {
            allRecentEmails.filter { email ->
                email.senderOrTitle.contains(filterHint, ignoreCase = true) ||
                    email.body.contains(filterHint, ignoreCase = true)
            }
        } else {
            allRecentEmails
        }

        if (matched.isNotEmpty()) {
            attempts.add(
                PluginMethodAttempt(
                    method = IntegrationMethod.ANDROID_APP_INTERACTION,
                    label = "Captured Email Notifications",
                    succeeded = true,
                    detail = "${matched.size} email notification(s)"
                )
            )
            val top = matched.first()
            val bodySummary = summarizePlainSnippet(top.body)
            val reply = if (matched.size == 1 || filterHint.isNotBlank() || request.lowerText.contains("summar")) {
                val followUp = if (top.supportsInlineReply) " Would you like me to reply to it?" else ""
                "Your latest email from ${top.senderOrTitle} says: $bodySummary.$followUp"
            } else {
                val others = matched.drop(1).take(2).joinToString("; ") { "${it.senderOrTitle}: ${summarizePlainSnippet(it.body, 70)}" }
                "You have ${matched.size} recent email alerts. Latest from ${top.senderOrTitle}: $bodySummary." +
                    if (others.isNotBlank()) " Earlier: $others." else ""
            }
            return PluginExecutionOutcome(
                handled = true,
                success = true,
                userReply = reply.trim(),
                categoryTag = "Email",
                artifacts = mapOf(
                    "EMAIL_SENDER" to top.senderOrTitle,
                    "EMAIL_BODY" to top.body,
                    "SOURCE_APP" to top.appName,
                    "SUPPORTS_REPLY" to top.supportsInlineReply.toString()
                ),
                trace = IntegrationExecutionTrace(
                    pluginId = pluginId,
                    pluginVersion = version,
                    evaluatedMethods = candidates,
                    attempts = attempts,
                    selectedMethod = IntegrationMethod.ANDROID_APP_INTERACTION,
                    fallbackTriggered = true
                )
            )
        }

        attempts.add(
            PluginMethodAttempt(
                method = IntegrationMethod.ANDROID_APP_INTERACTION,
                label = "Captured Email Notifications",
                succeeded = false,
                detail = if (listenerEnabled) "No matching captured emails" else "Notification Access disabled"
            )
        )

        val emailClient = appRegistry?.findAppsByCategory(AppFunctionalCategory.EMAIL)?.firstOrNull()
        val hint = when {
            !listenerEnabled ->
                "Enable Notification Access in Settings so I can read incoming email alerts locally (full inbox history needs Gmail Workspace OAuth)."
            filterHint.isNotBlank() ->
                "No recent email alerts matched \"$filterHint\"."
            else ->
                "No incoming email notifications have arrived yet."
        }
        val extraOffer = if (emailClient != null) {
            " Let me know if you want me to open ${emailClient.appName} instead."
        } else {
            ""
        }

        return PluginExecutionOutcome(
            handled = true,
            success = false,
            userReply = "$hint$extraOffer",
            categoryTag = "Email",
            blockedReason = if (!listenerEnabled) "Notification Access permission disabled" else "No matching captured emails",
            trace = IntegrationExecutionTrace(
                pluginId = pluginId,
                pluginVersion = version,
                evaluatedMethods = candidates,
                attempts = attempts,
                selectedMethod = null,
                fallbackTriggered = true,
                troubleshootingHint = if (!listenerEnabled) {
                    "Grant Notification Access for JARVIS under Android Special App Access."
                } else {
                    "Only active incoming notifications can be inspected locally until Gmail OAuth is connected."
                }
            )
        )
    }

    private fun extractEmailFilter(text: String): String {
        val m = Regex("(?:from|about|regarding)\\s+([A-Za-z0-9@._ -]{2,40})", RegexOption.IGNORE_CASE).find(text)
        val raw = m?.groupValues?.getOrNull(1).orEmpty()
        return raw.replace(Regex("\\s+(?:(?:and|then)\\b.*|please|today|yesterday)$", RegexOption.IGNORE_CASE), "").trim()
    }

    private fun summarizePlainSnippet(body: String, maxChars: Int = 220): String {
        val clean = body.replace(Regex("\\s+"), " ").trim()
        return if (clean.length <= maxChars) clean else clean.take(maxChars).trimEnd() + "..."
    }
}

/**
 * Messaging Plugin strictly using Method B (Android App Interaction / RemoteInput / Intents)
 * + Method C (device notifications/contacts) — never using WhatsApp Business API.
 */
class MessagingPlugin(
    private val context: Context,
    private val permissionManager: JarvisPermissionManager,
    private val appRegistry: AndroidAppCapabilityRegistry?,
    private val universalInteractionEngine: UniversalAppInteractionEngine?
) : JarvisPlugin {

    override val pluginId: String = "plugin_messaging_unified"
    override val displayName: String = "Personal Messaging Interaction"
    override val version: Int = 1
    override val domain: PluginDomain = PluginDomain.MESSAGING
    override val capabilityKeys: Set<String> = setOf("messaging.read", "messaging.reply", "messaging.app_interaction")
    override val supportedMethods: Set<IntegrationMethod> = setOf(
        IntegrationMethod.ANDROID_APP_INTERACTION,
        IntegrationMethod.ANDROID_SYSTEM_CAPABILITY
    )
    override val requiredPermissions: List<String> = listOf("Notification Access")

    override fun matchScore(request: PluginRequest): Int {
        val l = request.lowerText
        val mentionsApp = l.contains("whatsapp") || l.contains("telegram") || l.contains("messenger") ||
            l.contains("instagram") || l.contains("message") || l.contains("chat")
        if (!mentionsApp) return 0
        val wantsReadOrSummaryOrTargetedReply = l.startsWith("reply ") ||
            ((l.contains("check") || l.contains("read") || l.contains("summarize") || l.contains("last") || l.contains("latest") || l.contains("unread")) &&
                (l.contains("message") || l.contains("whatsapp") || l.contains("telegram") || l.contains("notification")))
        return if (wantsReadOrSummaryOrTargetedReply) 88 else 0
    }

    override fun evaluateMethodCandidates(request: PluginRequest): List<IntegrationCandidate> {
        val listenerEnabled = permissionManager.isNotificationListenerEnabled()
        val msgApps = appRegistry?.findAppsByCategory(AppFunctionalCategory.MESSAGING).orEmpty()
        return listOf(
            IntegrationCandidate(
                method = IntegrationMethod.ANDROID_APP_INTERACTION,
                label = "Personal Messaging Notification & RemoteInput",
                isAvailable = listenerEnabled || JarvisNotificationListenerService.getLatestNotifications(1).isNotEmpty() || msgApps.isNotEmpty(),
                missingRequirement = if (listenerEnabled) null else "Enable Notification Access for instant inline reading and reply",
                reliabilityScore = if (listenerEnabled) 90 else 60
            )
        )
    }

    override fun executeSync(request: PluginRequest): PluginExecutionOutcome {
        val candidates = evaluateMethodCandidates(request)
        val attempts = mutableListOf<PluginMethodAttempt>()

        // Delegate targeted inline reply to existing UniversalAppInteractionEngine if applicable
        if (request.lowerText.startsWith("reply ")) {
            val existing = universalInteractionEngine?.tryHandleCommand(request.rawInput)
            if (existing is OrchestratorOutcome.ExecutedReply) {
                val res = existing.results.firstOrNull()
                val ok = res?.success != false
                attempts.add(PluginMethodAttempt(IntegrationMethod.ANDROID_APP_INTERACTION, "Notification RemoteInput", ok, existing.replyText))
                return PluginExecutionOutcome(
                    handled = true,
                    success = ok,
                    userReply = existing.replyText,
                    actionResults = existing.results,
                    categoryTag = "Messaging",
                    trace = IntegrationExecutionTrace(pluginId, version, candidates, attempts, IntegrationMethod.ANDROID_APP_INTERACTION, false)
                )
            }
        }

        val appFilter = when {
            request.lowerText.contains("whatsapp") -> "whatsapp"
            request.lowerText.contains("telegram") -> "telegram"
            request.lowerText.contains("messenger") -> "messenger"
            request.lowerText.contains("instagram") -> "instagram"
            else -> null
        }
        val senderHint = Regex("(?:from|by)\\s+([A-Za-z0-9 ._]{2,35})", RegexOption.IGNORE_CASE)
            .find(request.normalizedText)?.groupValues?.getOrNull(1)
            ?.replace(Regex("\\s+(?:(?:and|then)\\b.*|saying\\b.*)$", RegexOption.IGNORE_CASE), "")
            ?.trim()
            .orEmpty()

        val found = JarvisNotificationListenerService.searchCaptured(
            query = senderHint,
            appFilter = appFilter,
            limit = 6
        ).filterNot { it.isEmail }

        if (found.isNotEmpty()) {
            attempts.add(PluginMethodAttempt(IntegrationMethod.ANDROID_APP_INTERACTION, "Captured Messaging Feed", true, "${found.size} message(s)"))
            val top = found.first()
            val cleanBody = top.body.replace(Regex("\\s+"), " ").trim().take(220)
            val reply = if (found.size == 1 || senderHint.isNotBlank()) {
                val followUp = if (top.supportsInlineReply) " Want me to send a reply?" else ""
                "Latest ${top.appName} message from ${top.senderOrTitle}: \"$cleanBody\".$followUp"
            } else {
                val preview = found.take(3).joinToString("; ") { "${it.senderOrTitle}: \"${it.body.take(80)}\"" }
                "You have ${found.size} recent message notification(s): $preview."
            }
            return PluginExecutionOutcome(
                handled = true,
                success = true,
                userReply = reply,
                categoryTag = "Messaging",
                artifacts = mapOf(
                    "SENDER" to top.senderOrTitle,
                    "SOURCE_APP" to top.appName,
                    "MESSAGE_BODY" to top.body
                ),
                trace = IntegrationExecutionTrace(pluginId, version, candidates, attempts, IntegrationMethod.ANDROID_APP_INTERACTION, false)
            )
        }

        val listenerOk = permissionManager.isNotificationListenerEnabled()
        val msg = if (!listenerOk) {
            "Notification Access isn't enabled yet, so I can't read incoming WhatsApp or chat alerts until you turn it on in Settings."
        } else if (senderHint.isNotBlank()) {
            "I don't see any recent message notification from $senderHint right now."
        } else {
            "There are no recent message notifications waiting right now."
        }
        return PluginExecutionOutcome(
            handled = true,
            success = false,
            userReply = msg,
            categoryTag = "Messaging",
            blockedReason = if (!listenerOk) "Notification Access permission required" else "No matching messages",
            trace = IntegrationExecutionTrace(
                pluginId, version, candidates, attempts, null, false,
                troubleshootingHint = if (!listenerOk) "Enable Notification Listener Access for JARVIS." else null
            )
        )
    }
}

/**
 * Calendar & Schedule Plugin:
 * Method A: Future Workspace OAuth Adapter (calendar.readonly when authorized)
 * Method C: Android CalendarContract (READ_CALENDAR) + Local Timetable fallback
 * Method B: Installed Calendar App handoff
 */
class CalendarSchedulePlugin(
    private val permissionManager: JarvisPermissionManager,
    private val googleServicesBridge: GoogleServicesBridge?,
    private val vaultRepository: JarvisVaultRepository?,
    private val devicePort: JarvisDevicePort
) : JarvisPlugin {

    override val pluginId: String = "plugin_calendar_schedule"
    override val displayName: String = "Calendar & Schedule"
    override val version: Int = 1
    override val domain: PluginDomain = PluginDomain.CALENDAR_SCHEDULE
    override val capabilityKeys: Set<String> = setOf("calendar.read", "calendar.next_event")
    override val supportedMethods: Set<IntegrationMethod> = setOf(
        IntegrationMethod.DIRECT_API,
        IntegrationMethod.ANDROID_SYSTEM_CAPABILITY,
        IntegrationMethod.ANDROID_APP_INTERACTION
    )
    override val requiredPermissions: List<String> = listOf("READ_CALENDAR")

    override fun matchScore(request: PluginRequest): Int {
        val l = request.lowerText
        val mentionsCalendar = l.contains("calendar") || l.contains("next event") || l.contains("next meeting") || l.contains("upcoming event")
        if (!mentionsCalendar) return 0
        if (l.startsWith("add to calendar") || l.startsWith("schedule calendar") || l.startsWith("create calendar event")) return 0
        if (l.contains("google services") || l.contains("google account access")) return 0
        val asksSchedule = l.contains("next") || l.contains("today") || l.contains("upcoming") || l.contains("check") || l.contains("what")
        return if (asksSchedule) 90 else 0
    }

    override fun evaluateMethodCandidates(request: PluginRequest): List<IntegrationCandidate> {
        val oauthCal = googleServicesBridge?.workspaceAdapter?.isAuthorizedFor("calendar.readonly") == true
        val localCal = permissionManager.isCalendarGranted()
        return listOf(
            IntegrationCandidate(
                method = IntegrationMethod.DIRECT_API,
                label = "Google Calendar Cloud API",
                isAvailable = oauthCal,
                missingRequirement = if (oauthCal) null else "Requires Calendar Workspace OAuth scope",
                reliabilityScore = if (oauthCal) 96 else 0
            ),
            IntegrationCandidate(
                method = IntegrationMethod.ANDROID_SYSTEM_CAPABILITY,
                label = "Android CalendarContract Provider",
                isAvailable = localCal,
                missingRequirement = if (localCal) null else "Grant Calendar permission (READ_CALENDAR)",
                reliabilityScore = if (localCal) 92 else 0
            ),
            IntegrationCandidate(
                method = IntegrationMethod.ANDROID_SYSTEM_CAPABILITY,
                label = "JARVIS Local Timetable",
                isAvailable = true,
                reliabilityScore = 70
            )
        )
    }

    override fun executeSync(request: PluginRequest): PluginExecutionOutcome =
        executeInternal(request, apiEvents = emptyList(), triedApi = false)

    override suspend fun executeSuspend(request: PluginRequest): PluginExecutionOutcome {
        val adapter = googleServicesBridge?.workspaceAdapter
        val apiReady = adapter?.isAuthorizedFor("calendar.readonly") == true
        val apiEvents = if (apiReady && request.preferAsyncOnline) {
            runCatching { adapter.fetchCalendarEvents(limit = 6) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        return executeInternal(request, apiEvents = apiEvents, triedApi = apiReady)
    }

    private fun executeInternal(
        request: PluginRequest,
        apiEvents: List<LocalCalendarEventSummary>,
        triedApi: Boolean
    ): PluginExecutionOutcome {
        val candidates = evaluateMethodCandidates(request)
        val attempts = mutableListOf<PluginMethodAttempt>()
        val fmt = SimpleDateFormat("EEE, MMM d 'at' h:mm a", Locale.US)

        if (triedApi && apiEvents.isNotEmpty()) {
            val ev = apiEvents.first()
            val whenStr = fmt.format(Date(ev.startTimeMillis))
            val locNote = if (ev.location.isNotBlank()) " at ${ev.location}" else ""
            attempts.add(PluginMethodAttempt(IntegrationMethod.DIRECT_API, "Workspace Calendar API", true, ev.title))
            return PluginExecutionOutcome(
                handled = true,
                success = true,
                userReply = "Your next event is ${ev.title} on $whenStr$locNote.",
                categoryTag = "Calendar",
                artifacts = mapOf(
                    "EVENT_TITLE" to ev.title,
                    "EVENT_TIME" to whenStr,
                    "EVENT_LOCATION" to ev.location,
                    "EVENT_SOURCE" to "Workspace API"
                ),
                trace = IntegrationExecutionTrace(pluginId, version, candidates, attempts, IntegrationMethod.DIRECT_API, false)
            )
        }
        attempts.add(PluginMethodAttempt(IntegrationMethod.DIRECT_API, "Workspace Calendar API", false, "Not configured"))

        // Method C: Android CalendarContract
        val calGranted = permissionManager.isCalendarGranted()
        if (calGranted) {
            val localEvents = googleServicesBridge?.readUpcomingLocalCalendarEvents(limit = 6).orEmpty()
            if (localEvents.isNotEmpty()) {
                val ev = localEvents.first()
                val whenStr = fmt.format(Date(ev.startTimeMillis))
                val locNote = if (ev.location.isNotBlank()) " at ${ev.location}" else ""
                attempts.add(PluginMethodAttempt(IntegrationMethod.ANDROID_SYSTEM_CAPABILITY, "Android CalendarContract", true, ev.title))
                return PluginExecutionOutcome(
                    handled = true,
                    success = true,
                    userReply = "Your next calendar event is ${ev.title} on $whenStr$locNote.",
                    categoryTag = "Calendar",
                    artifacts = mapOf(
                        "EVENT_TITLE" to ev.title,
                        "EVENT_TIME" to whenStr,
                        "EVENT_LOCATION" to ev.location,
                        "EVENT_SOURCE" to "Device Calendar"
                    ),
                    trace = IntegrationExecutionTrace(pluginId, version, candidates, attempts, IntegrationMethod.ANDROID_SYSTEM_CAPABILITY, triedApi)
                )
            }
            attempts.add(PluginMethodAttempt(IntegrationMethod.ANDROID_SYSTEM_CAPABILITY, "Android CalendarContract", false, "No events in next 7 days"))
        } else {
            attempts.add(PluginMethodAttempt(IntegrationMethod.ANDROID_SYSTEM_CAPABILITY, "Android CalendarContract", false, "READ_CALENDAR not granted"))
        }

        // Local Timetable fallback when device calendar has no upcoming events or permission isn't granted yet
        val timetable = runCatching { vaultRepository?.loadTimetableSnapshot().orEmpty() }.getOrDefault(emptyList())
        if (timetable.isNotEmpty()) {
            val firstClass = timetable.first()
            val locNote = if (firstClass.venue.isNotBlank()) " at ${firstClass.venue}" else ""
            val permNote = if (!calGranted) " (device Calendar permission isn't granted yet, so this is from your saved timetable)" else ""
            attempts.add(PluginMethodAttempt(IntegrationMethod.ANDROID_SYSTEM_CAPABILITY, "Saved Timetable", true, firstClass.courseCode))
            return PluginExecutionOutcome(
                handled = true,
                success = true,
                userReply = "Next scheduled item: ${firstClass.courseCode} (${firstClass.dayOfWeek} ${firstClass.timeLabel})$locNote$permNote.",
                categoryTag = "Schedule",
                artifacts = mapOf(
                    "EVENT_TITLE" to firstClass.courseCode,
                    "EVENT_TIME" to "${firstClass.dayOfWeek} ${firstClass.timeLabel}",
                    "EVENT_LOCATION" to firstClass.venue,
                    "EVENT_SOURCE" to "Local Timetable"
                ),
                trace = IntegrationExecutionTrace(pluginId, version, candidates, attempts, IntegrationMethod.ANDROID_SYSTEM_CAPABILITY, true)
            )
        }

        val msg = if (!calGranted) {
            "I need Calendar permission to read your upcoming events. Grant Calendar access in Settings, or ask me to open your Calendar app."
        } else {
            "You have no upcoming calendar events scheduled over the next 7 days."
        }
        return PluginExecutionOutcome(
            handled = true,
            success = false,
            userReply = msg,
            categoryTag = "Calendar",
            blockedReason = if (!calGranted) "READ_CALENDAR permission required" else "No upcoming events",
            trace = IntegrationExecutionTrace(
                pluginId, version, candidates, attempts, null, true,
                troubleshootingHint = if (!calGranted) "Grant READ_CALENDAR runtime permission." else null
            )
        )
    }
}

/**
 * Navigation & Location Plugin wrapping NavigationLocationEngine across Maps Intent & Web Directions fallback.
 */
class NavigationLocationPlugin(
    private val navigationEngine: NavigationLocationEngine
) : JarvisPlugin {

    override val pluginId: String = "plugin_navigation_location"
    override val displayName: String = "Navigation & Routes"
    override val version: Int = 1
    override val domain: PluginDomain = PluginDomain.NAVIGATION_LOCATION
    override val capabilityKeys: Set<String> = setOf("navigation.route", "navigation.nearby")
    override val supportedMethods: Set<IntegrationMethod> = setOf(
        IntegrationMethod.ANDROID_APP_INTERACTION,
        IntegrationMethod.ANDROID_SYSTEM_CAPABILITY
    )
    override val requiredPermissions: List<String> = listOf("ACCESS_FINE_LOCATION (optional for ETA)")

    override fun matchScore(request: PluginRequest): Int {
        if (!request.sharedArtifacts["EVENT_LOCATION"].isNullOrBlank()) return 90
        val l = request.lowerText
        val isNav = l.startsWith("navigate to ") || l.startsWith("directions to ") ||
            l.startsWith("route to ") || l.startsWith("prepare navigation to ") ||
            l.startsWith("take me to ") || l == "take me home" || l == "navigate home"
        val isNearby = isNearbyPlaceQuery(l)
        return when {
            isNearby -> 92
            isNav -> 86
            else -> 0
        }
    }

    private fun isNearbyPlaceQuery(lower: String): Boolean {
        val hasProximityCue = lower.contains("nearest ") ||
            lower.contains("closest ") ||
            lower.contains("nearby ") ||
            lower.contains("near me") ||
            lower.contains("around me") ||
            lower.contains("close to me") ||
            lower.contains("close by")
        if (!hasProximityCue) return false
        val hasActionOrPlaceCue = lower.contains("find") || lower.contains("locate") ||
            lower.contains("search") || lower.contains("show") || lower.contains("where") ||
            lower.contains("open maps") || lower.contains("hospital") || lower.contains("clinic") ||
            lower.contains("pharmacy") || lower.contains("chemist") || lower.contains("bank") ||
            lower.contains("atm") || lower.contains("police") || lower.contains("school") ||
            lower.contains("university") || lower.contains("market") || lower.contains("gas station") ||
            lower.contains("petrol") || lower.contains("fuel") || lower.contains("restaurant") ||
            lower.contains("hotel") || lower.contains("mosque") || lower.contains("church") ||
            lower.contains("supermarket") || lower.contains("airport") || lower.contains("station")
        return hasActionOrPlaceCue
    }

    private fun extractNearbyPlaceType(rawText: String): String {
        val lower = rawText.lowercase()
        val known = listOf(
            "hospital" to "hospital",
            "clinic" to "hospital",
            "pharmacy" to "pharmacy",
            "chemist" to "pharmacy",
            "university" to "university",
            "school" to "school",
            "police" to "police station",
            "gas station" to "gas station",
            "petrol station" to "gas station",
            "filling station" to "gas station",
            "fuel" to "gas station",
            "bank" to "bank",
            "atm" to "atm",
            "supermarket" to "supermarket",
            "market" to "market",
            "restaurant" to "restaurant",
            "hotel" to "hotel",
            "mosque" to "mosque",
            "church" to "church",
            "airport" to "airport"
        )
        known.firstOrNull { (k, _) -> lower.contains(k) }?.let { return it.second }
        val extracted = rawText
            .replace(Regex("^(?:please\\s+)?(?:jarvis[,\\s]*)?(?:can\\s+you\\s+)?(?:find|locate|search|show|open\\s+maps\\s+(?:for|and\\s+find)|where\\s+is)\\s+(?:me\\s+)?(?:the\\s+)?(?:nearest|closest|nearby)\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+(?:near\\s+me|around\\s+me|nearby|close\\s+by|close\\s+to\\s+me|using\\s+my\\s+location).*$", RegexOption.IGNORE_CASE), "")
            .trim()
        return extracted.ifBlank { "hospital" }
    }

    override fun evaluateMethodCandidates(request: PluginRequest): List<IntegrationCandidate> {
        val hasLoc = navigationEngine.hasForegroundLocationPermission()
        return listOf(
            IntegrationCandidate(
                method = IntegrationMethod.ANDROID_APP_INTERACTION,
                label = "Google Maps & Web Directions Fallback",
                isAvailable = true,
                reliabilityScore = if (hasLoc) 94 else 82
            ),
            IntegrationCandidate(
                method = IntegrationMethod.ANDROID_SYSTEM_CAPABILITY,
                label = "GPS / Saved Locations",
                isAvailable = hasLoc || navigationEngine.getSavedLocations().isNotEmpty(),
                missingRequirement = if (hasLoc) null else "Location permission optional for live origin ETA",
                reliabilityScore = if (hasLoc) 90 else 65
            )
        )
    }

    override suspend fun executeSuspend(request: PluginRequest): PluginExecutionOutcome {
        val coords = if (navigationEngine.hasForegroundLocationPermission()) {
            runCatching { navigationEngine.getBestCurrentLocation() }.getOrNull()
                ?: navigationEngine.getLastKnownLocationSync()
        } else null
        return executeWithCoords(request, coords)
    }

    override fun executeSync(request: PluginRequest): PluginExecutionOutcome =
        executeWithCoords(request, navigationEngine.getLastKnownLocationSync())

    private fun executeWithCoords(request: PluginRequest, coords: DeviceCoordinates?): PluginExecutionOutcome {
        if (isNearbyPlaceQuery(request.lowerText)) {
            val serviceType = extractNearbyPlaceType(request.normalizedText)
            val res = navigationEngine.launchNearbyServicesSearch(serviceType, coords)
            val candidates = evaluateMethodCandidates(request)
            val attempts = listOf(
                PluginMethodAttempt(IntegrationMethod.ANDROID_APP_INTERACTION, "Maps Nearby Search", res.success, res.userMessage)
            )
            return PluginExecutionOutcome(
                handled = true,
                success = res.success,
                userReply = res.userMessage,
                actionResults = listOf(res),
                categoryTag = "Navigation",
                artifacts = mapOf("NEARBY_PLACE" to res.target),
                blockedReason = if (res.success) null else res.failureReason,
                trace = IntegrationExecutionTrace(pluginId, version, candidates, attempts, IntegrationMethod.ANDROID_APP_INTERACTION, false)
            )
        }

        val destination = request.sharedArtifacts["EVENT_LOCATION"]?.takeIf { it.isNotBlank() }
            ?: request.sharedArtifacts["TARGET_DESTINATION"]?.takeIf { it.isNotBlank() }
            ?: request.normalizedText
                .replace(Regex("^(?:prepare\\s+navigation\\s+to|navigate\\s+to|directions\\s+to|route\\s+to|take\\s+me\\s+to)\\s+", RegexOption.IGNORE_CASE), "")
                .trim()

        if (destination.isBlank()) {
            return PluginExecutionOutcome(
                handled = true,
                success = false,
                userReply = "Tell me the destination address or place you want directions to.",
                categoryTag = "Navigation",
                blockedReason = "Missing destination"
            )
        }

        val travelMode = when {
            request.lowerText.contains("walk") -> "walking"
            request.lowerText.contains("bike") || request.lowerText.contains("cycl") -> "bicycling"
            else -> "driving"
        }
        val res = navigationEngine.launchNavigation(destinationQuery = destination, currentCoords = coords, travelMode = travelMode)
        val candidates = evaluateMethodCandidates(request)
        val attempts = listOf(
            PluginMethodAttempt(IntegrationMethod.ANDROID_APP_INTERACTION, "Maps / Web Directions", res.success, res.userMessage)
        )
        return PluginExecutionOutcome(
            handled = true,
            success = res.success,
            userReply = res.userMessage,
            actionResults = listOf(res),
            categoryTag = "Navigation",
            artifacts = mapOf("DESTINATION" to res.target),
            blockedReason = if (res.success) null else res.failureReason,
            trace = IntegrationExecutionTrace(pluginId, version, candidates, attempts, IntegrationMethod.ANDROID_APP_INTERACTION, false)
        )
    }
}
