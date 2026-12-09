package com.example.hardware

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.model.ExpenseItem
import com.example.viewmodel.JarvisMoneyParser
import com.example.viewmodel.JarvisSecurityScanner
import com.example.viewmodel.JarvisWatcherClassifier
import com.example.viewmodel.WatcherDetection

private const val TAG = "JarvisNotifListener"

class JarvisNotificationListenerService : NotificationListenerService() {

    data class CapturedNotification(
        val appPackage: String,
        val appName: String,
        val senderOrTitle: String,
        val body: String,
        val isEmail: Boolean,
        val timestampMillis: Long,
        val contentIntent: android.app.PendingIntent? = null,
        val notificationKey: String = "",
        val replyActionIntent: android.app.PendingIntent? = null,
        val replyRemoteInputs: List<android.app.RemoteInput> = emptyList(),
        val replyActionLabel: String = ""
    ) {
        val supportsInlineReply: Boolean
            get() = replyActionIntent != null && replyRemoteInputs.isNotEmpty()
    }

    companion object {
        var activeInstance: JarvisNotificationListenerService? = null
        var onNewWhatsAppMessage: ((sender: String, text: String) -> Unit)? = null
        var onWatcherImportantMessage: ((sender: String, text: String, detection: WatcherDetection) -> Unit)? = null
        var onMoneyTransactionDetected: ((ExpenseItem) -> Unit)? = null
        var onScamDetected: ((appName: String, sender: String, text: String, reason: String) -> Unit)? = null
        var onNewNotificationCaptured: ((appName: String, sender: String, text: String, isEmail: Boolean) -> Unit)? = null

        private val recentBuffer = ArrayDeque<CapturedNotification>()

        @Synchronized
        fun recordNotification(item: CapturedNotification) {
            // Avoid exact duplicate spam back-to-back unless newer one carries RemoteInput reply capability
            val top = recentBuffer.firstOrNull()
            if (top != null && top.appPackage == item.appPackage &&
                top.senderOrTitle == item.senderOrTitle && top.body == item.body &&
                !item.supportsInlineReply
            ) {
                return
            }
            recentBuffer.addFirst(item)
            while (recentBuffer.size > 30) {
                recentBuffer.removeLast()
            }
        }

        @Synchronized
        fun getLatestNotifications(limit: Int = 6): List<CapturedNotification> =
            recentBuffer.take(limit)

        @Synchronized
        fun getLatestEmails(limit: Int = 5): List<CapturedNotification> =
            recentBuffer.filter { it.isEmail }.take(limit)

        @Synchronized
        fun searchCaptured(
            query: String = "",
            appFilter: String? = null,
            limit: Int = 8
        ): List<CapturedNotification> {
            val q = query.trim().lowercase()
            val f = appFilter?.trim()?.lowercase().orEmpty()
            return recentBuffer.filter { item ->
                val appOk = f.isBlank() || item.appName.lowercase().contains(f) || item.appPackage.lowercase().contains(f)
                val qOk = q.isBlank() ||
                    item.senderOrTitle.lowercase().contains(q) ||
                    item.body.lowercase().contains(q) ||
                    item.appName.lowercase().contains(q)
                appOk && qOk
            }.take(limit)
        }

        @Synchronized
        fun findReplyableNotifications(
            senderOrTopicQuery: String = "",
            appFilter: String? = null,
            limit: Int = 5
        ): List<CapturedNotification> {
            val q = senderOrTopicQuery.trim().lowercase()
            val f = appFilter?.trim()?.lowercase().orEmpty()
            return recentBuffer.filter { item ->
                val appOk = f.isBlank() || item.appName.lowercase().contains(f) || item.appPackage.lowercase().contains(f)
                val queryOk = q.isBlank() ||
                    item.senderOrTitle.lowercase().contains(q) ||
                    item.body.lowercase().contains(q)
                appOk && queryOk && item.supportsInlineReply
            }.take(limit)
        }

        fun sendInlineReply(
            context: Context,
            target: CapturedNotification,
            replyMessage: String
        ): com.example.intelligence.ActionExecutionResult {
            val cleanReply = replyMessage.trim()
            if (cleanReply.isBlank()) {
                return com.example.intelligence.ActionExecutionResult(
                    success = false,
                    toolName = "notification_inline_reply",
                    target = target.senderOrTitle,
                    userMessage = "Reply message was empty; nothing sent.",
                    failureReason = "Empty message body"
                )
            }
            val replyIntent = target.replyActionIntent
            val remoteInputs = target.replyRemoteInputs
            if (replyIntent == null || remoteInputs.isEmpty()) {
                return com.example.intelligence.ActionExecutionResult(
                    success = false,
                    toolName = "notification_inline_reply",
                    target = target.senderOrTitle,
                    userMessage = "No active Android inline-reply handle is available for ${target.senderOrTitle}.",
                    failureReason = "Notification action lacks RemoteInput",
                    rootCause = com.example.intelligence.FailureRootCause.ACTIVITY_NOT_FOUND
                )
            }
            return try {
                val fillIntent = android.content.Intent()
                val bundle = android.os.Bundle()
                remoteInputs.forEach { input ->
                    bundle.putCharSequence(input.resultKey, cleanReply)
                }
                android.app.RemoteInput.addResultsToIntent(remoteInputs.toTypedArray(), fillIntent, bundle)
                replyIntent.send(context.applicationContext, 0, fillIntent)
                com.example.intelligence.ActionExecutionResult(
                    success = true,
                    toolName = "notification_inline_reply",
                    target = target.senderOrTitle,
                    methodUsed = "Android RemoteInput (${target.appName})",
                    packageLaunched = target.appPackage,
                    userMessage = "Sent your ${target.appName} reply to ${target.senderOrTitle}: \"$cleanReply\""
                )
            } catch (e: Exception) {
                Log.w(TAG, "Inline RemoteInput reply failed for ${target.senderOrTitle}", e)
                com.example.intelligence.ActionExecutionResult(
                    success = false,
                    toolName = "notification_inline_reply",
                    target = target.senderOrTitle,
                    userMessage = "Could not send inline reply to ${target.senderOrTitle}: ${e.localizedMessage ?: "PendingIntent expired"}.",
                    failureReason = e.localizedMessage ?: "Inline reply send exception",
                    rootCause = com.example.intelligence.FailureRootCause.UNKNOWN
                )
            }
        }

        @Synchronized
        fun tryOpenLatestNotification(hint: String? = null): CapturedNotification? {
            val query = hint?.trim()?.lowercase().orEmpty()
            val candidate = if (query.isNotBlank()) {
                recentBuffer.firstOrNull {
                    it.contentIntent != null && (
                        it.appName.lowercase().contains(query) ||
                            it.senderOrTitle.lowercase().contains(query) ||
                            it.body.lowercase().contains(query)
                        )
                }
            } else {
                recentBuffer.firstOrNull { it.contentIntent != null }
            } ?: recentBuffer.firstOrNull { it.contentIntent != null }

            val intent = candidate?.contentIntent ?: return null
            return runCatching {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val opts = android.app.ActivityOptions.makeBasic()
                        .setPendingIntentCreatorBackgroundActivityStartMode(
                            android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                        )
                    intent.send(null, 0, null, null, null, null, opts.toBundle())
                } else {
                    intent.send()
                }
                candidate
            }.getOrElse {
                runCatching { intent.send() }.map { candidate }.getOrNull()
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeInstance = this
        Log.d(TAG, "Jarvis Notification Listener connected successfully.")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (activeInstance == this) {
            activeInstance = null
        }
        Log.d(TAG, "Jarvis Notification Listener disconnected.")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        if (sbn.isOngoing) return
        if (pkg == "com.android.systemui" || pkg == "android" || pkg == "com.android.providers.downloads") return

        val extras = sbn.notification.extras
        val title = extras.getCharSequence("android.title")?.toString()?.trim().orEmpty().ifBlank { "Notification" }
        val text = (extras.getCharSequence("android.bigText") ?: extras.getCharSequence("android.text"))
            ?.toString()?.trim().orEmpty()
        if (text.isBlank()) return

        val appLabel = resolveFriendlyAppName(pkg)
        val isEmail = isEmailPackage(pkg)

        val vault = runCatching { com.example.data.JarvisVaultRepository.getInstance(applicationContext) }.getOrNull()
        val settings = vault?.loadSettings() ?: com.example.model.JarvisSettingsState()

        val classification = com.example.intelligence.NotificationPriorityEngine.evaluateFromAndroidContext(
            context = this,
            packageName = pkg,
            appName = appLabel,
            title = title,
            body = text,
            category = sbn.notification.category,
            isOngoing = sbn.isOngoing,
            isEmail = isEmail,
            isUrgentWatcher = false,
            isScam = false,
            settings = settings
        )

        if (!classification.shouldNotifyUser) {
            Log.d(TAG, "Notification suppressed by priority engine: ${classification.suppressReason}")
            return
        }

        val replyAction = sbn.notification.actions?.firstOrNull { act ->
            act.actionIntent != null && !act.remoteInputs.isNullOrEmpty()
        }

        recordNotification(
            CapturedNotification(
                appPackage = pkg,
                appName = appLabel,
                senderOrTitle = title,
                body = text,
                isEmail = isEmail,
                timestampMillis = sbn.postTime,
                contentIntent = sbn.notification.contentIntent,
                notificationKey = sbn.key.orEmpty(),
                replyActionIntent = replyAction?.actionIntent,
                replyRemoteInputs = replyAction?.remoteInputs?.toList().orEmpty(),
                replyActionLabel = replyAction?.title?.toString().orEmpty()
            )
        )

        // 1. Upgrade 13: Jarvis Guard Scam & Phishing Detector
        val scamResult = JarvisSecurityScanner.scanText("$title $text")
        if (scamResult.isSuspicious) {
            onScamDetected?.invoke(appLabel, title, text, scamResult.reason)
        }

        // 2. Upgrade 16C: Automatic OPay / PalmPay / Bank Expense Tracker
        val isFinanceApp = pkg.contains("opay", true) || pkg.contains("palmpay", true) ||
            pkg.contains("kuda", true) || pkg.contains("gtbank", true) ||
            pkg.contains("zenith", true) || pkg.contains("access", true) ||
            pkg.contains("messaging", true) || pkg.contains("sms", true) ||
            text.contains("₦") || text.contains("NGN", ignoreCase = true)
        if (isFinanceApp) {
            val expense = JarvisMoneyParser.parseTransaction("$title: $text", sourceLabel = appLabel)
            if (expense != null) {
                onMoneyTransactionDetected?.invoke(expense)
            }
        }

        // 3. WhatsApp + Academic Watcher (Upgrades 7 & 16A)
        if (pkg.contains("whatsapp", ignoreCase = true)) {
            Log.d(TAG, "Captured WhatsApp message from $title: $text")
            onNewWhatsAppMessage?.invoke(title, text)

            val watched = JarvisWatcherClassifier.classify(title, text)
            if (watched.isImportant) {
                onWatcherImportantMessage?.invoke(title, text, watched)
            }
        } else {
            // 4. General newest notifications & Emails (Gmail, Outlook, Yahoo, SMS, Telegram, etc.)
            onNewNotificationCaptured?.invoke(appLabel, title, text, isEmail)
            val watched = JarvisWatcherClassifier.classify("$appLabel • $title", text)
            if (watched.isImportant) {
                onWatcherImportantMessage?.invoke("$appLabel ($title)", text, watched)
            }
        }
    }

    private fun isEmailPackage(pkg: String): Boolean {
        val p = pkg.lowercase()
        return p.contains("android.gm") || p.contains("gmail") || p.contains("outlook") ||
            p.contains("yahoo.mobile.client.android.mail") || p.contains("protonmail") ||
            p.contains("email") || p.endsWith(".mail")
    }

    private fun resolveFriendlyAppName(pkg: String): String = when {
        pkg.contains("android.gm") -> "Gmail"
        pkg.contains("outlook") -> "Outlook"
        pkg.contains("whatsapp") -> "WhatsApp"
        pkg == "com.facebook.orca" || pkg.contains("orca") -> "Messenger"
        pkg.contains("instagram") -> "Instagram"
        pkg.contains("telegram") -> "Telegram"
        pkg.contains("vending") -> "Play Store"
        pkg.contains("messaging") || pkg.contains("mms") -> "Messages"
        else -> pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }

    fun getActiveMediaTrack(): Triple<String, String, String>? {
        return try {
            val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return null
            val cn = ComponentName(this, JarvisNotificationListenerService::class.java)
            val controllers = msm.getActiveSessions(cn)
            for (controller in controllers) {
                val meta = controller.metadata ?: continue
                val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty().trim()
                if (title.isNotBlank()) {
                    val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
                        ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                        ?: "Unknown Artist"
                    val pkg = controller.packageName ?: "Music Player"
                    return Triple(title, artist, pkg)
                }
            }
            null
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read active media session", e)
            null
        }
    }

    fun tryActionActiveCall(accept: Boolean): Boolean {
        return try {
            val notifications = activeNotifications ?: return false
            for (sbn in notifications) {
                val notif = sbn.notification ?: continue
                val isCall = notif.category == Notification.CATEGORY_CALL ||
                    sbn.packageName.contains("dialer", ignoreCase = true) ||
                    sbn.packageName.contains("telecom", ignoreCase = true)
                if (!isCall) continue
                val actions = notif.actions ?: continue
                for (action in actions) {
                    val label = action.title?.toString()?.lowercase().orEmpty()
                    val matched = if (accept) {
                        label.contains("answer") || label.contains("accept") || label.contains("pick")
                    } else {
                        label.contains("decline") || label.contains("reject") || label.contains("end") || label.contains("hang")
                    }
                    if (matched && action.actionIntent != null) {
                        action.actionIntent.send()
                        return true
                    }
                }
            }
            false
        } catch (e: Exception) {
            Log.w(TAG, "Notification call action fallback failed", e)
            false
        }
    }
}
