package com.example.intelligence

import android.content.Intent
import android.net.Uri
import com.example.model.InboxNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class MessageCategory(val label: String) {
    URGENT("Urgent"),
    ACADEMIC("Academic"),
    FINANCE("Finance"),
    PERSONAL("Personal"),
    GENERAL("General")
}

enum class CommunicationChannel(val label: String) {
    WHATSAPP("WhatsApp"),
    GMAIL("Gmail"),
    MESSENGER("Messenger"),
    SMS("Messages"),
    ALL("All Channels")
}

data class CommunicationThreadSummary(
    val notificationId: String,
    val appName: String,
    val sender: String,
    val snippet: String,
    val category: MessageCategory,
    val priorityScore: Int,
    val unansweredMinutes: Long,
    val suggestedReply: String
)

data class EmailDraftSpec(
    val recipientEmail: String,
    val subject: String,
    val body: String,
    val languageLabel: String = "English",
    val requiresConfirmation: Boolean = true
)

/**
 * Capability 10: Communication Intelligence Engine.
 * Organizes incoming messages/emails by urgency and domain, identifies unanswered important
 * threads, generates context-aware multilingual draft replies, and keeps outbound sending
 * gated behind explicit user confirmation.
 */
class CommunicationIntelligenceEngine {

    private val _triagedThreads = MutableStateFlow<List<CommunicationThreadSummary>>(emptyList())
    val triagedThreads: StateFlow<List<CommunicationThreadSummary>> = _triagedThreads.asStateFlow()

    fun triageNotifications(
        notifications: List<InboxNotification>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<CommunicationThreadSummary> {
        val triaged = notifications.map { n ->
            val lower = "${n.senderName} ${n.body}".lowercase(Locale.ROOT)
            val category = when {
                listOf("urgent", "asap", "emergency", "call me now", "immediately").any { lower.contains(it) } -> MessageCategory.URGENT
                listOf("assignment", "exam", "test", "lecture", "class", "mee", "mth", "submit", "deadline").any { lower.contains(it) } -> MessageCategory.ACADEMIC
                listOf("debit", "credit", "bank", "transfer", "opay", "palmpay", "payment", "₦", "naira").any { lower.contains(it) } -> MessageCategory.FINANCE
                n.appName.contains("whatsapp", true) ||
                    n.appName.contains("messenger", true) ||
                    n.appName.contains("messages", true) ||
                    n.appName.contains("sms", true) -> MessageCategory.PERSONAL
                else -> MessageCategory.GENERAL
            }
            val receivedAtMs = n.createdAt?.toDate()?.time ?: nowMillis
            val unansweredMins = ((nowMillis - receivedAtMs).coerceAtLeast(0L)) / 60_000L
            val score = when (category) {
                MessageCategory.URGENT -> 95
                MessageCategory.ACADEMIC -> 82
                MessageCategory.FINANCE -> 76
                MessageCategory.PERSONAL -> 64
                MessageCategory.GENERAL -> 40
            } + if (n.unread) 10 else 0

            val detectedLang = TranslationIntelligenceEngine.detectLanguageHeuristic(n.body)
            val replyDraft = buildContextualReplyDraft(n.senderName, n.body, category, detectedLang)

            CommunicationThreadSummary(
                notificationId = n.id,
                appName = n.appName,
                sender = n.senderName,
                snippet = n.body.take(140),
                category = category,
                priorityScore = score.coerceAtMost(100),
                unansweredMinutes = unansweredMins,
                suggestedReply = replyDraft
            )
        }.sortedByDescending { it.priorityScore }

        _triagedThreads.value = triaged
        return triaged
    }

    fun buildEmailDraft(
        recipientEmail: String,
        subject: String,
        contextOrPrompt: String,
        languageHint: String = "English"
    ): EmailDraftSpec {
        val cleanSubj = subject.trim().ifBlank { "Follow-up from Boss" }
        val cleanBody = contextOrPrompt.trim().ifBlank {
            "Hello,\n\nI am writing to follow up on our recent update. Please let me know your availability.\n\nBest regards."
        }
        return EmailDraftSpec(
            recipientEmail = recipientEmail.trim(),
            subject = cleanSubj,
            body = cleanBody,
            languageLabel = languageHint,
            requiresConfirmation = true
        )
    }

    fun buildProfessionalEmailDraft(
        recipientName: String,
        recipientEmail: String,
        topicOrPurpose: String,
        senderName: String = "Regards"
    ): EmailDraftSpec {
        val cleanRecipient = recipientName.trim().ifBlank { "there" }
        val cleanTopic = topicOrPurpose.trim().ifBlank { "quick follow-up" }
        val subject = cleanTopic
            .replace(Regex("^(?:about|regarding|on|for)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
            .replaceFirstChar { it.uppercase() }
            .take(72)
        val body = buildString {
            appendLine("Dear $cleanRecipient,")
            appendLine()
            appendLine("I hope you are doing well. I am writing regarding $cleanTopic.")
            appendLine()
            appendLine("Please let me know a convenient time or any additional details needed.")
            appendLine()
            appendLine("Best regards,")
            append(senderName)
        }
        return EmailDraftSpec(
            recipientEmail = recipientEmail.trim(),
            subject = subject,
            body = body,
            languageLabel = "English",
            requiresConfirmation = true
        )
    }

    fun searchThreads(
        notifications: List<InboxNotification>,
        query: String,
        channelFilter: CommunicationChannel = CommunicationChannel.ALL,
        limit: Int = 8
    ): List<CommunicationThreadSummary> {
        val triaged = triageNotifications(notifications)
        val q = query.trim().lowercase(Locale.ROOT)
        return triaged.filter { item ->
            val channelOk = when (channelFilter) {
                CommunicationChannel.ALL -> true
                CommunicationChannel.WHATSAPP -> item.appName.contains("whatsapp", true)
                CommunicationChannel.GMAIL -> item.appName.contains("gmail", true) || item.appName.contains("outlook", true) || item.appName.contains("mail", true)
                CommunicationChannel.MESSENGER -> item.appName.contains("messenger", true)
                CommunicationChannel.SMS -> item.appName.contains("message", true) || item.appName.contains("sms", true)
            }
            val queryOk = q.isBlank() ||
                item.sender.lowercase(Locale.ROOT).contains(q) ||
                item.snippet.lowercase(Locale.ROOT).contains(q) ||
                item.appName.lowercase(Locale.ROOT).contains(q)
            channelOk && queryOk
        }.take(limit)
    }

    fun summarizeConversationHistory(
        notifications: List<InboxNotification>,
        query: String = "",
        channelFilter: CommunicationChannel = CommunicationChannel.ALL
    ): String {
        val matches = searchThreads(notifications, query, channelFilter, limit = 6)
        if (matches.isEmpty()) {
            val scopeLabel = if (channelFilter == CommunicationChannel.ALL) "WhatsApp, Gmail, Messenger, or SMS" else channelFilter.label
            val querySuffix = if (query.isNotBlank()) " matching \"$query\"" else ""
            return "No captured conversations found in $scopeLabel$querySuffix yet."
        }
        return buildString {
            appendLine("Conversation summary (${matches.size} found):")
            matches.forEachIndexed { idx, item ->
                appendLine("${idx + 1}. [${item.appName} • ${item.category.label}] ${item.sender}: ${item.snippet}")
            }
        }.trim()
    }

    private fun buildContextualReplyDraft(
        sender: String,
        body: String,
        category: MessageCategory,
        detectedLanguage: String
    ): String {
        val cleanSender = sender.ifBlank { "there" }
        if (detectedLanguage == "Nigerian Pidgin") {
            return "How far $cleanSender, I don see your message. Give me small time make I check am and reply you sharp sharp."
        }
        return when (category) {
            MessageCategory.URGENT -> "Hi $cleanSender, I saw your urgent message and I am attending to it right away."
            MessageCategory.ACADEMIC -> "Hello $cleanSender, thank you for the academic update. I have noted the details and deadline."
            MessageCategory.FINANCE -> "Received with thanks — noted the transaction update."
            else -> "Hi $cleanSender, got your message regarding \"${body.take(36)}\". I will get back to you shortly."
        }
    }

    companion object {
        fun createMailtoIntent(draft: EmailDraftSpec): Intent {
            val encodedSubj = Uri.encode(draft.subject)
            val encodedBody = Uri.encode(draft.body)
            val mailto = "mailto:${Uri.encode(draft.recipientEmail)}?subject=$encodedSubj&body=$encodedBody"
            return Intent(Intent.ACTION_SENDTO, Uri.parse(mailto)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        fun createSmsDraftIntent(phoneOrRecipient: String, body: String): Intent {
            return Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(phoneOrRecipient)}")).apply {
                putExtra("sms_body", body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        fun createMessengerShareIntent(body: String): Intent {
            return Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, body)
                setPackage("com.facebook.orca")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }
}
