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
        fun clearBufferForTests() {
            recentBuffer.clear()
        }

        @Synchronized
        fun recordIncomingForTesting(
            appName: String,
            sender: String,
            body: String,
            key: String = "",
            contentIntent: android.app.PendingIntent? = null,
            replyActionIntent: android.app.PendingIntent? = null,
            replyRemoteInputs: List<android.app.RemoteInput> = emptyList(),
            isEmail: Boolean = false
        ) {
            val pkg = when {
                appName.contains("whatsapp", ignoreCase = true) -> "com.whatsapp"
                appName.contains("gmail", ignoreCase = true) -> "com.google.android.gm"
                else -> "com.example.${appName.lowercase().replace(Regex("[^a-z0-9]"), "")}"
            }
            recordNotification(
                CapturedNotification(
                    appPackage = pkg,
                    appName = appName,
                    senderOrTitle = sender,
                    body = body,
                    isEmail = isEmail || pkg.contains("gm"),
                    timestampMillis = System.currentTimeMillis(),
                    contentIntent = contentIntent,
                    notificationKey = key,
                    replyActionIntent = replyActionIntent,
                    replyRemoteInputs = replyRemoteInputs
                )
            )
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
                com.example.intelligence.NotificationPriorityEngine.recordUserAcknowledged(
                    packageName = target.appPackage,
                    senderOrTitle = target.senderOrTitle,
                    notificationKey = target.notificationKey
                )
                runCatching {
                    com.example.intelligence.BusyAndScheduleIntelligenceEngine
                        .getInstance(context.applicationContext)
                        .markNotificationSeenOrRemoved(key = target.notificationKey, senderOrTitle = target.senderOrTitle)
                }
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
                com.example.intelligence.NotificationPriorityEngine.recordUserAcknowledged(
                    packageName = candidate.appPackage,
                    senderOrTitle = candidate.senderOrTitle,
                    notificationKey = candidate.notificationKey
                )
                candidate
            }.getOrElse {
                runCatching { intent.send() }.map {
                    com.example.intelligence.NotificationPriorityEngine.recordUserAcknowledged(
                        packageName = candidate.appPackage,
                        senderOrTitle = candidate.senderOrTitle,
                        notificationKey = candidate.notificationKey
                    )
                    candidate
                }.getOrNull()
            }
        }

        @Synchronized
        fun dismissLatestNotification(hint: String? = null): Boolean {
            val query = hint?.trim()?.lowercase().orEmpty()
            val candidate = if (query.isNotBlank()) {
                recentBuffer.firstOrNull {
                    it.appName.lowercase().contains(query) ||
                        it.senderOrTitle.lowercase().contains(query) ||
                        it.body.lowercase().contains(query)
                }
            } else {
                recentBuffer.firstOrNull()
            } ?: recentBuffer.firstOrNull()

            if (candidate != null) {
                recentBuffer.remove(candidate)
                com.example.intelligence.NotificationPriorityEngine.recordUserAcknowledged(
                    packageName = candidate.appPackage,
                    senderOrTitle = candidate.senderOrTitle,
                    notificationKey = candidate.notificationKey
                )
                runCatching {
                    activeInstance?.cancelNotification(candidate.notificationKey)
                }
                return true
            }
            return false
        }

        @Synchronized
        fun replyToLatestNotification(context: Context, replyText: String): com.example.intelligence.ActionExecutionResult? {
            val candidate = recentBuffer.firstOrNull { it.supportsInlineReply } ?: recentBuffer.firstOrNull()
            if (candidate != null && candidate.supportsInlineReply) {
                return sendInlineReply(context, candidate, replyText)
            }
            return null
        }

        fun requestRebindSafely(context: Context) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                runCatching {
                    requestRebind(
                        ComponentName(context.applicationContext, JarvisNotificationListenerService::class.java)
                    )
                }.onFailure { err ->
                    Log.w(TAG, "requestRebind skipped safely: ${err.message}")
                }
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

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        if (sbn == null) return
        val key = sbn.key.orEmpty()
        val pkg = sbn.packageName.orEmpty()
        val title = sbn.notification?.extras?.getCharSequence("android.title")?.toString()?.trim()
        com.example.intelligence.NotificationPriorityEngine.recordUserAcknowledged(
            packageName = pkg,
            senderOrTitle = title.orEmpty(),
            notificationKey = key
        )
        runCatching {
            com.example.intelligence.BusyAndScheduleIntelligenceEngine
                .getInstance(applicationContext)
                .markNotificationSeenOrRemoved(key = key, senderOrTitle = title)
        }
    }

    fun getCurrentActiveNotificationKeys(): Set<String>? = runCatching {
        activeNotifications?.mapNotNull { it.key }?.toSet()
    }.getOrNull()

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        if (pkg == "com.android.systemui" || pkg == "android" || pkg == "com.android.providers.downloads") return

        val extras = sbn.notification.extras
        val title = extras.getCharSequence("android.title")?.toString()?.trim().orEmpty().ifBlank { "Notification" }
        var text = (extras.getCharSequence("android.bigText") ?: extras.getCharSequence("android.text"))
            ?.toString()?.trim().orEmpty()
        val combinedProbe = "${title.lowercase()} ${text.lowercase()}"
        val isCall = sbn.notification.category == Notification.CATEGORY_CALL ||
            pkg.contains("dialer", ignoreCase = true) ||
            pkg.contains("telecom", ignoreCase = true) ||
            pkg.contains("incallui", ignoreCase = true) ||
            combinedProbe.contains("incoming call") ||
            combinedProbe.contains("missed call")

        // Calls on Android are often marked ongoing while ringing; never drop calls!
        if (sbn.isOngoing && !isCall) return
        if (text.isBlank()) {
            if (isCall) text = "Incoming call" else return
        }

        val appLabel = resolveFriendlyAppName(pkg)
        val isEmail = isEmailPackage(pkg)

        val vault = runCatching { com.example.data.JarvisVaultRepository.getInstance(applicationContext) }.getOrNull()
        val settings = vault?.loadSettings() ?: com.example.model.JarvisSettingsState()

        val scamResult = JarvisSecurityScanner.scanText("$title $text")
        val watchedPreview = JarvisWatcherClassifier.classify("$appLabel • $title", text)

        val classification = com.example.intelligence.NotificationPriorityEngine.evaluateFromAndroidContext(
            context = this,
            packageName = pkg,
            appName = appLabel,
            title = title,
            body = text,
            category = sbn.notification.category,
            isOngoing = sbn.isOngoing,
            isEmail = isEmail,
            isUrgentWatcher = watchedPreview.isImportant,
            isScam = scamResult.isSuspicious,
            settings = settings,
            notificationKey = sbn.key.orEmpty()
        )

        if (!classification.shouldNotifyUser) {
            Log.d(TAG, "Notification suppressed by priority engine: ${classification.suppressReason}")
            return
        }

        val replyAction = sbn.notification.actions?.firstOrNull { act ->
            act.actionIntent != null && !act.remoteInputs.isNullOrEmpty()
        }

        if (replyAction != null) {
            runCatching {
                com.example.intelligence.AndroidAppCapabilityRegistry
                    .getInstance(applicationContext)
                    .markInlineReplyObserved(pkg)
            }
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

        runCatching {
            val busyEngine = com.example.intelligence.BusyAndScheduleIntelligenceEngine.getInstance(applicationContext)
            if (combinedProbe.contains("missed call")) {
                busyEngine.recordMissedOrDeclinedCall(
                    callerName = title,
                    phoneNumber = text,
                    timestampMillis = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
                )
            } else {
                busyEngine.recordIncomingNotification(
                    key = sbn.key.orEmpty(),
                    appName = appLabel,
                    senderOrTitle = title,
                    body = text,
                    tier = classification.tier.name,
                    timestampMillis = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
                )
            }
        }

        // 1. Upgrade 13: Jarvis Guard Scam & Phishing Detector
        if (scamResult.isSuspicious) {
            if (onScamDetected != null && com.example.viewmodel.JarvisCommandBus.isAppForeground) {
                onScamDetected?.invoke(appLabel, title, text, scamResult.reason)
            } else {
                vault?.addScamAlert(appLabel, title, text, scamResult.reason)
            }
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
                if (onMoneyTransactionDetected != null && com.example.viewmodel.JarvisCommandBus.isAppForeground) {
                    onMoneyTransactionDetected?.invoke(expense)
                } else {
                    vault?.addExpenseItem(expense)
                    vault?.logTimeline("Money Alert: ₦${expense.amount.toInt()}", "Money", expense.title)
                }
            }
        }

        // 3. WhatsApp + All-App Strict Academic Watcher & Live Announcements (NEVER saved to Inbox)
        if (com.example.viewmodel.JarvisCommandBus.isAppForeground) {
            if (pkg.contains("whatsapp", ignoreCase = true)) {
                onNewWhatsAppMessage?.invoke(title, text)
            } else {
                onNewNotificationCaptured?.invoke(appLabel, title, text, isEmail)
            }
            if (watchedPreview.isImportant) {
                onWatcherImportantMessage?.invoke("$appLabel ($title)", text, watchedPreview)
            }
        } else {
            val academicEngine = runCatching {
                com.example.intelligence.AcademicAndScheduleIntelligenceEngine.getInstance(applicationContext)
            }.getOrNull()
            val strictEvent = academicEngine?.detectAcademicOrScheduleEvent(text, "$appLabel • $title")
            if (strictEvent != null) {
                academicEngine.saveAcademicScheduleEvent(strictEvent)
            }

            // Route EVERY priority-approved notification to JarvisBackgroundService for voice + Siri HUD announcement!
            if (classification.shouldSpeakAloud) {
                val bgIntent = android.content.Intent(this, JarvisBackgroundService::class.java).apply {
                    action = JarvisBackgroundService.ACTION_ANNOUNCE_NOTIFICATION
                    putExtra(JarvisBackgroundService.EXTRA_NOTIF_ANNOUNCEMENT, classification.naturalAnnouncement)
                    putExtra(JarvisBackgroundService.EXTRA_NOTIF_SHOULD_SPEAK, classification.shouldSpeakAloud)
                    putExtra(JarvisBackgroundService.EXTRA_NOTIF_TIER, classification.tier.name)
                    putExtra(JarvisBackgroundService.EXTRA_NOTIF_APP, appLabel)
                    putExtra(JarvisBackgroundService.EXTRA_NOTIF_TITLE, title)
                    putExtra(JarvisBackgroundService.EXTRA_NOTIF_IS_MISSED_CALL, combinedProbe.contains("missed call"))
                }
                runCatching {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        androidx.core.content.ContextCompat.startForegroundService(this, bgIntent)
                    } else {
                        startService(bgIntent)
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Background notification announce skipped: ${err.message}")
                }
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
        pkg.contains("dialer") || pkg.contains("telecom") || pkg.contains("incallui") -> "Phone"
        pkg.contains("messaging") || pkg.contains("mms") || pkg.contains("sms") -> "Messages"
        pkg.contains("calendar") -> "Calendar"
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

    fun controlActiveMediaSession(action: String): Boolean {
        return try {
            val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return false
            val cn = ComponentName(this, JarvisNotificationListenerService::class.java)
            val controllers = msm.getActiveSessions(cn)
            val controller = controllers.firstOrNull() ?: return false
            val controls = controller.transportControls
            when (action.lowercase()) {
                "next" -> controls.skipToNext()
                "previous", "prev" -> controls.skipToPrevious()
                "pause" -> controls.pause()
                "play" -> controls.play()
                "stop" -> controls.stop()
                else -> return false
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Active MediaSession transport control failed", e)
            false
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
