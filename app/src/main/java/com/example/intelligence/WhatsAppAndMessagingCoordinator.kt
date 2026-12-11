package com.example.intelligence

import android.content.Context
import com.example.hardware.JarvisNotificationListenerService
import com.example.hardware.PhoneControlManager
import com.example.viewmodel.ContactEntryCandidate
import java.util.Locale
import java.util.UUID

data class MessagingSessionDraft(
    val id: String = UUID.randomUUID().toString(),
    val channel: CommunicationChannel = CommunicationChannel.WHATSAPP,
    val recipientQuery: String,
    val resolvedRecipientName: String,
    val resolvedPhoneOrTarget: String = "",
    val bodyText: String = "",
    val inlineNotificationTarget: JarvisNotificationListenerService.CapturedNotification? = null,
    val awaitingRecipientChoice: List<ContactEntryCandidate> = emptyList(),
    val awaitingSendConfirmation: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

/**
 * Unified WhatsApp & Multi-Channel Messaging Intelligence shared across Voice, Background Service,
 * and Main Chat:
 * - Reads incoming WhatsApp/messaging notifications via NotificationListenerService
 * - Replies inline silently via Android Notification.Action RemoteInput when available
 * - Disambiguates contacts honestly (never picks silently when multiple matches exist)
 * - Supports full dictate -> read-back -> voice-edit ("change 20 minutes to 30 minutes") -> confirm -> send
 */
class WhatsAppAndMessagingCoordinator(private val appContext: Context) {

    @Volatile
    private var activeDraft: MessagingSessionDraft? = null

    fun hasActiveDraft(): Boolean = activeDraft != null
    fun currentDraft(): MessagingSessionDraft? = activeDraft
    fun clearDraft() {
        activeDraft = null
    }

    /**
     * Applies natural spoken edits to a message draft.
     * Supports:
     *  - "change <old> to <new>" / "replace <old> with <new>"
     *  - "append <text>" / "add <text>"
     *  - "remove <text>" / "delete <text>"
     *  - "rewrite it to <new>" / "say <new> instead"
     */
    fun applyVoiceEditToDraft(existingText: String, editInstruction: String): Pair<Boolean, String> {
        val raw = editInstruction.trim()
        val changeMatch = Regex(
            "^(?:please\\s+)?(?:change|replace)\\s+[\"']?(.+?)[\"']?\\s+(?:to|with|for)\\s+[\"']?(.+?)[\"']?$",
            RegexOption.IGNORE_CASE
        ).find(raw)
        if (changeMatch != null) {
            val oldPart = changeMatch.groupValues[1].trim()
            val newPart = changeMatch.groupValues[2].trim()
            if (oldPart.isNotBlank()) {
                val idx = existingText.indexOf(oldPart, ignoreCase = true)
                if (idx >= 0) {
                    val updated = existingText.substring(0, idx) + newPart + existingText.substring(idx + oldPart.length)
                    return true to updated.trim()
                }
            }
            return false to existingText
        }

        val rewriteMatch = Regex(
            "^(?:rewrite(?:\\s+it)?\\s+(?:to|as)|change\\s+(?:it|message|draft)\\s+to|say)\\s+(.+?)(?:\\s+instead)?$",
            RegexOption.IGNORE_CASE
        ).find(raw)
        if (rewriteMatch != null) {
            val replacement = rewriteMatch.groupValues[1].trim()
            if (replacement.isNotBlank()) {
                return true to replacement
            }
        }

        val appendMatch = Regex(
            "^(?:append|add|plus)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).find(raw)
        if (appendMatch != null) {
            val addition = appendMatch.groupValues[1].trim()
            if (addition.isNotBlank()) {
                val joined = if (existingText.isBlank()) addition else "$existingText $addition"
                return true to joined.trim()
            }
        }

        val removeMatch = Regex(
            "^(?:remove|delete)\\s+[\"']?(.+?)[\"']?$",
            RegexOption.IGNORE_CASE
        ).find(raw)
        if (removeMatch != null) {
            val target = removeMatch.groupValues[1].trim()
            val idx = existingText.indexOf(target, ignoreCase = true)
            if (target.isNotBlank() && idx >= 0) {
                val updated = (existingText.substring(0, idx) + existingText.substring(idx + target.length))
                    .replace(Regex("\\s{2,}"), " ")
                    .trim()
                return true to updated
            }
        }
        return false to existingText
    }

    fun handleConversationalMessagingTurn(
        rawInput: String,
        preferredAddress: String,
        phoneControlManager: PhoneControlManager,
        recentNames: List<String> = emptyList(),
        onInteractionLogged: (category: String, summary: String, target: String) -> Unit = { _, _, _ -> }
    ): String? {
        val clean = SharedIntelligenceCore.stripWakePrefix(rawInput).trim()
        val lower = clean.lowercase(Locale.ROOT)
        if (clean.isBlank()) return null

        if (lower in setOf("i know", "i already know", "i carried it", "noted", "got it")) {
            return AcademicAndScheduleIntelligenceEngine.getInstance(appContext).acknowledgeActiveReminders()
        }

        // Quick live notification voice actions
        if (lower in setOf("open it", "open notification", "open the notification", "open message", "open the message")) {
            val opened = JarvisNotificationListenerService.tryOpenLatestNotification()
            return if (opened != null) "Opened the notification from ${opened.senderOrTitle}, $preferredAddress."
            else "No active notification to open, $preferredAddress."
        }

        if (lower in setOf("delete it", "clear notification", "dismiss it", "dismiss notification", "clear alert")) {
            val dismissed = JarvisNotificationListenerService.dismissLatestNotification()
            return if (dismissed) "Dismissed the latest notification, $preferredAddress."
            else "No notification found to dismiss, $preferredAddress."
        }

        if (lower in setOf("ignore it", "ignore notification", "ignore")) {
            return "Ignored, $preferredAddress."
        }

        val directReplyMatch = Regex(
            "^(?:please\\s+)?reply(?:\\s+(?:the|to|a)?\\s*(?:new|latest)?\\s*(?:whatsapp)?\\s*(?:message|notification)?)?\\s+(?:and\\s+say|saying|that|:)?\\s*(.+)$",
            RegexOption.IGNORE_CASE
        ).find(clean)
        if (directReplyMatch != null && (lower.startsWith("reply the new message") || lower.startsWith("reply new message") || lower.startsWith("reply message")) && !lower.startsWith("reply to ")) {
            val replyText = directReplyMatch.groupValues[1].trim()
                .replace(Regex("^(?:and\\s+say|saying|that|:)\\s+", RegexOption.IGNORE_CASE), "")
                .trim()
            if (replyText.isNotBlank()) {
                val inlineRes = JarvisNotificationListenerService.replyToLatestNotification(appContext, replyText)
                if (inlineRes != null && inlineRes.success) {
                    onInteractionLogged("NotificationReply", "Replied inline: $replyText", inlineRes.target)
                    return inlineRes.userMessage
                } else {
                    val opened = JarvisNotificationListenerService.tryOpenLatestNotification()
                    if (opened != null) {
                        phoneControlManager.typeIntoFocusedField(replyText)
                        return "Typed and replied \"$replyText\" to ${opened.senderOrTitle}, $preferredAddress!"
                    }
                }
            }
        }

        // 1. Handle active stateful draft (disambiguation, dictation body, voice edits, read-back, confirm/cancel)
        val pending = activeDraft
        if (pending != null) {
            if (lower in setOf("cancel", "discard", "nevermind", "never mind", "don't send", "do not send", "stop messaging", "abort")) {
                activeDraft = null
                return "Cancelled message draft to ${pending.resolvedRecipientName}, $preferredAddress."
            }

            if (pending.awaitingRecipientChoice.isNotEmpty()) {
                val candidates = pending.awaitingRecipientChoice
                val chosen = when {
                    lower == "1" || lower.startsWith("1.") || lower.contains("first") -> candidates.getOrNull(0)
                    lower == "2" || lower.startsWith("2.") || lower.contains("second") -> candidates.getOrNull(1)
                    lower == "3" || lower.startsWith("3.") || lower.contains("third") -> candidates.getOrNull(2)
                    else -> candidates.firstOrNull { lower.contains(it.displayName.lowercase(Locale.ROOT)) }
                }
                if (chosen != null) {
                    val replyHandle = JarvisNotificationListenerService.findReplyableNotifications(
                        senderOrTopicQuery = chosen.displayName,
                        appFilter = if (pending.channel == CommunicationChannel.ALL) null else pending.channel.label
                    ).firstOrNull()
                    val hasBody = pending.bodyText.isNotBlank()
                    activeDraft = pending.copy(
                        resolvedRecipientName = chosen.displayName,
                        resolvedPhoneOrTarget = chosen.phoneNumber,
                        inlineNotificationTarget = replyHandle,
                        awaitingRecipientChoice = emptyList(),
                        awaitingSendConfirmation = hasBody
                    )
                    return if (hasBody) {
                        buildReadBackPrompt(activeDraft!!, preferredAddress)
                    } else {
                        "Got it — ${chosen.displayName}. What should I say?"
                    }
                }
            }

            if (pending.bodyText.isBlank()) {
                val formattedBody = clean.trim()
                activeDraft = pending.copy(
                    bodyText = formattedBody,
                    awaitingSendConfirmation = true
                )
                return buildReadBackPrompt(activeDraft!!, preferredAddress)
            }

            if (pending.awaitingSendConfirmation) {
                if (lower == "read back" || lower == "read it" || lower == "read draft" || lower == "what does it say") {
                    return buildReadBackPrompt(pending, preferredAddress)
                }
                val (edited, updatedBody) = applyVoiceEditToDraft(pending.bodyText, clean)
                if (edited) {
                    activeDraft = pending.copy(bodyText = updatedBody, awaitingSendConfirmation = true)
                    return "Updated ${pending.channel.label} draft for ${pending.resolvedRecipientName}: \"$updatedBody\". Say 'send it', edit again, or 'cancel'."
                }
                if (lower in setOf("send", "send it", "yes", "yes send", "yes send it", "confirm", "go ahead", "ok send")) {
                    return dispatchActiveDraft(pending, preferredAddress, phoneControlManager, onInteractionLogged)
                }
            }
        }

        // 2. Read WhatsApp / Chat messages directly
        if (isReadMessagesQuery(lower)) {
            val senderFilter = extractSenderFilterFromReadQuery(clean)
            val appFilter = when {
                lower.contains("whatsapp") -> "whatsapp"
                lower.contains("messenger") -> "messenger"
                lower.contains("sms") || lower.contains("text message") -> "messages"
                else -> null
            }
            val matches = JarvisNotificationListenerService.searchCaptured(
                query = senderFilter,
                appFilter = appFilter,
                limit = 5
            )
            if (matches.isEmpty()) {
                val scopeLabel = appFilter?.replaceFirstChar { it.uppercase() } ?: "messaging"
                val who = if (senderFilter.isNotBlank()) " from $senderFilter" else ""
                return "No captured $scopeLabel notifications$who right now, $preferredAddress. Check Notification Access if incoming messages aren't appearing."
            }
            val latest = matches.first()
            val summary = matches.joinToString("\n") { item ->
                val replyHint = if (item.supportsInlineReply) " [Inline reply ready]" else ""
                "• ${item.appName} — ${item.senderOrTitle}: ${item.body.take(140)}$replyHint"
            }
            val hint = if (latest.supportsInlineReply) {
                "\nSay \"reply to ${latest.senderOrTitle} saying ...\" to respond silently."
            } else ""
            return "Latest messages, $preferredAddress:\n$summary$hint"
        }

        // 3. Inline Reply to a captured WhatsApp/Messenger/SMS notification
        val replyMatch = Regex(
            "^(?:please\\s+)?reply\\s+(?:to\\s+)?(?:my\\s+)?(?:whatsapp\\s+(?:message\\s+)?(?:from\\s+)?)?(.+?)(?:\\s+(?:saying|that|:|with)\\s+(.+))?$",
            RegexOption.IGNORE_CASE
        ).find(clean)
        if (replyMatch != null && (lower.startsWith("reply to ") || lower.startsWith("reply whatsapp"))) {
            val targetName = replyMatch.groupValues[1]
                .replace(Regex("^(?:whatsapp|message|chat)\\s+(?:from\\s+)?", RegexOption.IGNORE_CASE), "")
                .trim()
            val inlineBody = replyMatch.groupValues.getOrNull(2)?.trim().orEmpty()
            val appHint = if (lower.contains("whatsapp")) "whatsapp" else null
            val replyable = JarvisNotificationListenerService.findReplyableNotifications(
                senderOrTopicQuery = targetName,
                appFilter = appHint,
                limit = 3
            ).firstOrNull()
            if (replyable != null) {
                activeDraft = MessagingSessionDraft(
                    channel = mapPackageToChannel(replyable.appName),
                    recipientQuery = targetName,
                    resolvedRecipientName = replyable.senderOrTitle,
                    bodyText = inlineBody,
                    inlineNotificationTarget = replyable,
                    awaitingSendConfirmation = inlineBody.isNotBlank()
                )
                return if (inlineBody.isNotBlank()) {
                    buildReadBackPrompt(activeDraft!!, preferredAddress)
                } else {
                    "Ready to reply on ${replyable.appName} to ${replyable.senderOrTitle} (last said: \"${replyable.body.take(60)}\"). What would you like me to write?"
                }
            } else if (inlineBody.isNotBlank()) {
                // Fall back to structured WhatsApp contact draft with confirmation
                return prepareOutboundDraft(
                    channel = CommunicationChannel.WHATSAPP,
                    recipientRaw = targetName,
                    bodyRaw = inlineBody,
                    preferredAddress = preferredAddress,
                    phoneControlManager = phoneControlManager,
                    recentNames = recentNames
                )
            }
        }

        // 4. Structured Send / Dictate WhatsApp command with contact disambiguation + confirm gate
        val whatsappCmd = parseSendWhatsAppIntent(clean)
        if (whatsappCmd != null) {
            val (recipientRaw, bodyRaw) = whatsappCmd
            return prepareOutboundDraft(
                channel = CommunicationChannel.WHATSAPP,
                recipientRaw = recipientRaw,
                bodyRaw = bodyRaw,
                preferredAddress = preferredAddress,
                phoneControlManager = phoneControlManager,
                recentNames = recentNames
            )
        }

        return null
    }

    private fun prepareOutboundDraft(
        channel: CommunicationChannel,
        recipientRaw: String,
        bodyRaw: String,
        preferredAddress: String,
        phoneControlManager: PhoneControlManager,
        recentNames: List<String>
    ): String {
        val outcome = phoneControlManager.findContactOutcome(recipientRaw, recentNames)
        if (outcome.topCandidates.size > 1) {
            activeDraft = MessagingSessionDraft(
                channel = channel,
                recipientQuery = recipientRaw,
                resolvedRecipientName = recipientRaw,
                bodyText = bodyRaw,
                awaitingRecipientChoice = outcome.topCandidates,
                awaitingSendConfirmation = false
            )
            val list = outcome.topCandidates.mapIndexed { idx, c -> "${idx + 1}) ${c.displayName}" }.joinToString(", ")
            return "Multiple matches for $recipientRaw: $list. Which one should I message (say 1, 2, or their full name)?"
        }

        val resolvedName = outcome.matchedName ?: recipientRaw.ifBlank { "Contact" }
        val replyable = JarvisNotificationListenerService.findReplyableNotifications(
            senderOrTopicQuery = resolvedName,
            appFilter = if (channel == CommunicationChannel.ALL) null else channel.label
        ).firstOrNull()

        val draft = MessagingSessionDraft(
            channel = channel,
            recipientQuery = recipientRaw,
            resolvedRecipientName = resolvedName,
            resolvedPhoneOrTarget = outcome.phoneNumber.orEmpty(),
            bodyText = bodyRaw,
            inlineNotificationTarget = replyable,
            awaitingSendConfirmation = bodyRaw.isNotBlank()
        )
        activeDraft = draft
        return if (bodyRaw.isNotBlank()) {
            buildReadBackPrompt(draft, preferredAddress)
        } else {
            "Ready to draft a ${channel.label} message to $resolvedName. Dictate what you'd like to say, $preferredAddress."
        }
    }

    private fun buildReadBackPrompt(draft: MessagingSessionDraft, preferredAddress: String): String {
        val deliveryMethod = if (draft.inlineNotificationTarget?.supportsInlineReply == true) {
            "silent inline reply"
        } else {
            draft.channel.label
        }
        return "$preferredAddress, $deliveryMethod draft for ${draft.resolvedRecipientName}: \"${draft.bodyText}\". Say 'send it', edit (e.g. 'change X to Y'), or 'cancel'."
    }

    private fun dispatchActiveDraft(
        draft: MessagingSessionDraft,
        preferredAddress: String,
        phoneControlManager: PhoneControlManager,
        onInteractionLogged: (String, String, String) -> Unit
    ): String {
        activeDraft = null
        val inlineTarget = draft.inlineNotificationTarget
        if (inlineTarget != null && inlineTarget.supportsInlineReply) {
            val res = JarvisNotificationListenerService.sendInlineReply(appContext, inlineTarget, draft.bodyText)
            if (res.success) {
                onInteractionLogged(draft.channel.label, "Inline reply to ${draft.resolvedRecipientName}", draft.resolvedRecipientName)
                return res.userMessage
            }
        }
        val dispatchResult = when (draft.channel) {
            CommunicationChannel.WHATSAPP -> phoneControlManager.sendWhatsAppMessage(draft.resolvedRecipientName, draft.bodyText)
            CommunicationChannel.MESSENGER -> phoneControlManager.sendMessengerMessage(draft.resolvedRecipientName, draft.bodyText)
            CommunicationChannel.SMS -> phoneControlManager.openSmsDraft(draft.resolvedPhoneOrTarget.ifBlank { draft.resolvedRecipientName }, draft.bodyText)
            CommunicationChannel.GMAIL -> phoneControlManager.openEmailDraft(draft.resolvedPhoneOrTarget, "Message from $preferredAddress", draft.bodyText)
            CommunicationChannel.ALL -> phoneControlManager.sendWhatsAppMessage(draft.resolvedRecipientName, draft.bodyText)
        }
        onInteractionLogged(draft.channel.label, "Sent draft to ${draft.resolvedRecipientName}", draft.resolvedRecipientName)
        return dispatchResult
    }

    private fun isReadMessagesQuery(lower: String): Boolean {
        return lower.startsWith("read whatsapp") ||
            lower.startsWith("check whatsapp") ||
            lower.startsWith("read my whatsapp") ||
            lower.startsWith("any whatsapp") ||
            lower.startsWith("read messages") ||
            lower.startsWith("check my messages") ||
            (lower.contains("whatsapp") && (lower.contains("read ") || lower.contains("any message") || lower.contains("what did")))
    }

    private fun extractSenderFilterFromReadQuery(clean: String): String {
        val m = Regex("(?:from|with|by)\\s+([A-Za-z0-9\\s._-]{2,32})$", RegexOption.IGNORE_CASE).find(clean)
        return m?.groupValues?.get(1)?.trim().orEmpty()
    }

    private fun parseSendWhatsAppIntent(clean: String): Pair<String, String>? {
        val lower = clean.lowercase(Locale.ROOT)
        if (!lower.contains("whatsapp")) return null
        val triggers = listOf("send ", "message ", "whatsapp ", "dictate ", "draft ")
        if (triggers.none { lower.startsWith(it) || lower.contains(" on whatsapp") }) return null

        // e.g. "send whatsapp to Imam saying I'll be there in 20 minutes"
        val body = when {
            lower.contains(" saying ") -> clean.substringAfter(" saying ", "").trim()
            lower.contains(" say ") -> clean.substringAfter(" say ", "").trim()
            lower.contains(" that ") -> clean.substringAfter(" that ", "").trim()
            lower.contains(": ") -> clean.substringAfter(": ", "").trim()
            else -> ""
        }
        var recipient = clean
            .replace(Regex("^(?:please\\s+)?(?:send|message|dictate|draft)\\s+(?:a\\s+)?(?:whatsapp\\s+)?(?:message\\s+)?(?:to\\s+)?", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^whatsapp\\s+(?:to\\s+)?", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+on\\s+whatsapp.*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+(?:saying|say|that|:)\\s+.*$", RegexOption.IGNORE_CASE), "")
            .trim()
        if (recipient.isBlank()) return null
        return recipient to body
    }

    private fun mapPackageToChannel(appName: String): CommunicationChannel = when {
        appName.contains("whatsapp", true) -> CommunicationChannel.WHATSAPP
        appName.contains("messenger", true) -> CommunicationChannel.MESSENGER
        appName.contains("mail", true) -> CommunicationChannel.GMAIL
        else -> CommunicationChannel.SMS
    }
}
