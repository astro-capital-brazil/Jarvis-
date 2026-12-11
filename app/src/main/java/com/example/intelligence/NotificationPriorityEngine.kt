package com.example.intelligence

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.example.model.JarvisSettingsState
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

enum class NotificationPriorityTier {
    CRITICAL,
    HIGH,
    NORMAL,
    LOW,
    SILENT
}

data class NotificationClassificationResult(
    val tier: NotificationPriorityTier,
    val shouldNotifyUser: Boolean,
    val shouldSpeakAloud: Boolean,
    val suppressReason: String? = null,
    val dedupKey: String = "",
    val naturalAnnouncement: String = "",
    val redactedForLockScreen: Boolean = false
)

/**
 * Shared 5-tier notification intelligence filter & natural announcer:
 * - Suppresses noisy ongoing services, media playback transport controls, and charger/battery chatter.
 * - Deduplicates repeated rapid alerts with a configurable cooldown window.
 * - Respects Android Do Not Disturb, Quiet Hours, and locked-screen privacy settings.
 * - Produces crisp, human-sounding speech phrasing using the user's preferred address.
 */
object NotificationPriorityEngine {

    private const val DEFAULT_COOLDOWN_MS = 20_000L
    private val recentSignatures = ConcurrentHashMap<String, Long>()
    private val announcementCursor = AtomicInteger(0)

    fun clearDedupHistoryForTests() {
        recentSignatures.clear()
        announcementCursor.set(0)
    }

    fun classifyAndEvaluate(
        packageName: String,
        appName: String,
        title: String,
        body: String,
        category: String?,
        isOngoing: Boolean,
        isCall: Boolean,
        isMissedCall: Boolean,
        isEmail: Boolean,
        isUrgentWatcher: Boolean,
        isScam: Boolean,
        settings: JarvisSettingsState,
        isDeviceLocked: Boolean = false,
        dndFilter: Int = NotificationManager.INTERRUPTION_FILTER_ALL,
        nowMillis: Long = System.currentTimeMillis(),
        recordDedup: Boolean = true
    ): NotificationClassificationResult {
        val pkgLower = packageName.lowercase()
        val titleLower = title.lowercase()
        val bodyLower = body.lowercase()
        val combined = "$titleLower $bodyLower"

        // 1. Suppress noisy system/media/charger/ongoing background chatter
        if (isSystemNoisePackage(pkgLower)) {
            return NotificationClassificationResult(
                tier = NotificationPriorityTier.SILENT,
                shouldNotifyUser = false,
                shouldSpeakAloud = false,
                suppressReason = "System internal package"
            )
        }

        if (settings.suppressMediaPlaybackSpam && isMediaTransportNotification(category, combined)) {
            return NotificationClassificationResult(
                tier = NotificationPriorityTier.SILENT,
                shouldNotifyUser = false,
                shouldSpeakAloud = false,
                suppressReason = "Media playback control suppressed"
            )
        }

        if (settings.suppressChargerSpam && isChargerOrBatteryChatter(pkgLower, combined)) {
            return NotificationClassificationResult(
                tier = NotificationPriorityTier.SILENT,
                shouldNotifyUser = false,
                shouldSpeakAloud = false,
                suppressReason = "Repetitive charger/battery chatter suppressed"
            )
        }

        if (isOngoing && !isCall) {
            return NotificationClassificationResult(
                tier = NotificationPriorityTier.SILENT,
                shouldNotifyUser = false,
                shouldSpeakAloud = false,
                suppressReason = "Ongoing background notification"
            )
        }

        // 2. Deduplicate bursts within cooldown window
        val signature = "${pkgLower}|${titleLower.take(60)}|${bodyLower.take(90)}".hashCode().toString()
        val prevTime = recentSignatures[signature]
        if (prevTime != null && (nowMillis - prevTime) < DEFAULT_COOLDOWN_MS) {
            return NotificationClassificationResult(
                tier = NotificationPriorityTier.SILENT,
                shouldNotifyUser = false,
                shouldSpeakAloud = false,
                suppressReason = "Duplicate notification within cooldown window",
                dedupKey = signature
            )
        }
        if (recordDedup) {
            recentSignatures[signature] = nowMillis
            if (recentSignatures.size > 160) {
                val cutoff = nowMillis - (DEFAULT_COOLDOWN_MS * 3)
                recentSignatures.entries.removeIf { it.value < cutoff }
            }
        }

        // 3. Classify into 5 clear priority tiers across ALL device apps
        val isFinanceOrPayment = combined.contains("debit") || combined.contains("credit alert") ||
            combined.contains("transfer") || combined.contains("payment") || combined.contains("₦") ||
            combined.contains("transaction") || pkgLower.contains("opay") || pkgLower.contains("palmpay") ||
            pkgLower.contains("kuda") || pkgLower.contains("bank")
        val isPromoOrTrivialSocial = category == Notification.CATEGORY_PROMO ||
            category == Notification.CATEGORY_RECOMMENDATION ||
            combined.contains("sale") || combined.contains("promo") ||
            combined.contains("newsletter") || combined.contains("discount") ||
            combined.contains("unsubscribe") || combined.contains("liked your") ||
            combined.contains("started following") || combined.contains("suggested for you") ||
            Regex("\\b\\d+%\\s*(?:downloaded|uploaded|complete)").containsMatchIn(combined)

        val tier = when {
            isScam || isCall || isMissedCall ||
                category == Notification.CATEGORY_ALARM ||
                category == Notification.CATEGORY_CALL ||
                combined.contains("otp") || combined.contains("verification code") ||
                combined.contains("security alert") || combined.contains("unauthorized") ->
                NotificationPriorityTier.CRITICAL

            isUrgentWatcher || isEmail || isFinanceOrPayment ||
                category == Notification.CATEGORY_MESSAGE ||
                category == Notification.CATEGORY_EMAIL ||
                category == Notification.CATEGORY_REMINDER ||
                category == Notification.CATEGORY_EVENT ||
                pkgLower.contains("whatsapp") || pkgLower.contains("telegram") ||
                pkgLower.contains("orca") || pkgLower.contains("messaging") ||
                pkgLower.contains("sms") || pkgLower.contains("dialer") ||
                combined.contains("urgent") || combined.contains("deadline") ||
                combined.contains("reminder") || combined.contains("assignment") ->
                NotificationPriorityTier.HIGH

            isPromoOrTrivialSocial ->
                NotificationPriorityTier.LOW

            else -> NotificationPriorityTier.NORMAL
        }

        val inQuietHours = isWithinQuietHours(settings, nowMillis)
        val inDnd = dndFilter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            dndFilter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        val privacyRedacted = isDeviceLocked && !settings.announceNotificationsWhenLocked

        // silentHudEnabled suppresses passive wake-beep/mic chimes — NEVER mute real incoming notifications
        val allowSpeech = when {
            inDnd && tier != NotificationPriorityTier.CRITICAL -> false
            inQuietHours && tier != NotificationPriorityTier.CRITICAL -> false
            tier == NotificationPriorityTier.LOW || tier == NotificationPriorityTier.SILENT -> false
            else -> true
        }

        val announcement = formatNaturalAnnouncement(
            appName = appName,
            sender = title,
            body = body,
            isCall = isCall,
            isMissedCall = isMissedCall,
            isEmail = isEmail,
            isScam = isScam,
            preferredAddress = settings.preferredAddress,
            isDeviceLocked = isDeviceLocked,
            allowBodyWhenLocked = settings.announceNotificationsWhenLocked
        )

        return NotificationClassificationResult(
            tier = tier,
            shouldNotifyUser = tier != NotificationPriorityTier.SILENT,
            shouldSpeakAloud = allowSpeech,
            suppressReason = when {
                inDnd && !allowSpeech -> "Do Not Disturb active"
                inQuietHours && !allowSpeech -> "Quiet hours active"
                else -> null
            },
            dedupKey = signature,
            naturalAnnouncement = announcement,
            redactedForLockScreen = privacyRedacted
        )
    }

    fun evaluateFromAndroidContext(
        context: Context,
        packageName: String,
        appName: String,
        title: String,
        body: String,
        category: String?,
        isOngoing: Boolean,
        isEmail: Boolean,
        isUrgentWatcher: Boolean,
        isScam: Boolean,
        settings: JarvisSettingsState,
        nowMillis: Long = System.currentTimeMillis()
    ): NotificationClassificationResult {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val dnd = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && nm != null) {
            runCatching { nm.currentInterruptionFilter }.getOrDefault(NotificationManager.INTERRUPTION_FILTER_ALL)
        } else {
            NotificationManager.INTERRUPTION_FILTER_ALL
        }
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val locked = runCatching { km?.isKeyguardLocked == true }.getOrDefault(false)

        val lowerAll = "${title.lowercase()} ${body.lowercase()}"
        val isMissed = lowerAll.contains("missed call")
        val isCall = !isMissed && (
            category == Notification.CATEGORY_CALL ||
                packageName.lowercase().contains("dialer") ||
                packageName.lowercase().contains("telecom") ||
                lowerAll.contains("incoming call")
            )

        return classifyAndEvaluate(
            packageName = packageName,
            appName = appName,
            title = title,
            body = body,
            category = category,
            isOngoing = isOngoing,
            isCall = isCall,
            isMissedCall = isMissed,
            isEmail = isEmail,
            isUrgentWatcher = isUrgentWatcher,
            isScam = isScam,
            settings = settings,
            isDeviceLocked = locked,
            dndFilter = dnd,
            nowMillis = nowMillis
        )
    }

    fun isWithinQuietHours(settings: JarvisSettingsState, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!settings.quietHoursEnabled) return false
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val start = settings.quietStartHour.coerceIn(0, 23)
        val end = settings.quietEndHour.coerceIn(0, 23)
        return if (start == end) {
            false
        } else if (start < end) {
            hour in start until end
        } else {
            hour >= start || hour < end
        }
    }

    fun formatNaturalAnnouncement(
        appName: String,
        sender: String,
        body: String,
        isCall: Boolean = false,
        isMissedCall: Boolean = false,
        isEmail: Boolean = false,
        isScam: Boolean = false,
        preferredAddress: String = "Sir",
        isDeviceLocked: Boolean = false,
        allowBodyWhenLocked: Boolean = false,
        variantIndex: Int? = null
    ): String {
        val addr = preferredAddress.trim().ifBlank { "Sir" }
        val cleanSender = sender.trim().take(50)
        val cleanApp = appName.trim().ifBlank { "your device" }
        val cleanBody = body.trim().replace(Regex("\\s+"), " ").take(120)
        val pickIdx = (variantIndex ?: announcementCursor.getAndIncrement()) and 0x7FFFFFFF

        if (isDeviceLocked && !allowBodyWhenLocked) {
            return when {
                isMissedCall -> "$addr, you missed a call."
                isCall -> "$addr, you have an incoming call."
                isEmail -> "$addr, a new email just arrived."
                else -> "$addr, you have a new notification on $cleanApp."
            }
        }

        if (isScam) {
            return "$addr, heads up — $cleanApp flagged a suspicious message from $cleanSender."
        }
        if (isMissedCall) {
            val fromPart = if (cleanSender.isNotBlank() && !cleanSender.equals("Notification", true)) {
                " from $cleanSender"
            } else ""
            val templates = listOf(
                "$addr, you missed a call$fromPart.",
                "Quick heads up $addr, there was a missed call$fromPart.",
                "$addr, ${if (cleanSender.isNotBlank()) "$cleanSender tried reaching you — missed call." else "you have a missed call."}"
            )
            return templates[pickIdx % templates.size]
        }
        if (isCall) {
            val fromPart = if (cleanSender.isNotBlank() && !cleanSender.equals("Notification", true)) {
                " from $cleanSender"
            } else ""
            val templates = listOf(
                "$addr, incoming call$fromPart.",
                "$addr, your phone is ringing${if (cleanSender.isNotBlank()) " — $cleanSender is calling." else "."}",
                "Heads up $addr, call coming in$fromPart."
            )
            return templates[pickIdx % templates.size]
        }
        if (isEmail) {
            val subjectPart = if (cleanBody.isNotBlank()) ": $cleanBody" else ""
            val templates = listOf(
                "$addr, new email on $cleanApp from $cleanSender$subjectPart.",
                "$cleanSender just emailed you on $cleanApp, $addr$subjectPart.",
                "Inbox update, $addr — $cleanSender wrote via $cleanApp$subjectPart."
            )
            return templates[pickIdx % templates.size]
        }

        val hasRealSender = cleanSender.isNotBlank() && !cleanSender.equals("Notification", true)
        val bodySuffix = if (cleanBody.isNotBlank()) ": $cleanBody" else "."
        return if (hasRealSender) {
            val appLower = cleanApp.lowercase()
            val isMessaging = appLower.contains("whatsapp") || appLower.contains("telegram") ||
                appLower.contains("message") || appLower.contains("sms") || appLower.contains("messenger")
            val templates = if (isMessaging) {
                listOf(
                    "$addr, $cleanSender messaged you on $cleanApp$bodySuffix",
                    "$addr, new message from $cleanSender on $cleanApp$bodySuffix",
                    "$addr, $cleanSender just texted you on $cleanApp$bodySuffix",
                    "$addr, heads up — $cleanSender dropped a note on $cleanApp$bodySuffix",
                    "$addr, $cleanSender sent a message via $cleanApp$bodySuffix"
                )
            } else {
                listOf(
                    "$addr, $cleanSender sent you an update on $cleanApp$bodySuffix",
                    "$addr, new $cleanApp alert from $cleanSender$bodySuffix",
                    "Heads up $addr — $cleanApp shows a notice from $cleanSender$bodySuffix"
                )
            }
            templates[pickIdx % templates.size]
        } else {
            val templates = listOf(
                "$addr, you have a new $cleanApp update$bodySuffix",
                "Quick notification from $cleanApp, $addr$bodySuffix",
                "$cleanApp just sent an alert, $addr$bodySuffix"
            )
            templates[pickIdx % templates.size]
        }
    }

    private fun isSystemNoisePackage(pkgLower: String): Boolean {
        return pkgLower == "com.android.systemui" ||
            pkgLower == "android" ||
            pkgLower == "com.android.providers.downloads" ||
            pkgLower.contains("usb") && pkgLower.contains("system")
    }

    private fun isMediaTransportNotification(category: String?, combinedLower: String): Boolean {
        if (category == Notification.CATEGORY_TRANSPORT) return true
        return combinedLower.contains("now playing") && combinedLower.contains("pause") && combinedLower.length < 70
    }

    private fun isChargerOrBatteryChatter(pkgLower: String, combinedLower: String): Boolean {
        val isChargingPhrase = (combinedLower.contains("charging") && (combinedLower.contains("fast") || combinedLower.contains("usb") || combinedLower.contains("cable") || combinedLower.contains("until full") || combinedLower.contains("slowly"))) ||
            combinedLower.contains("usb connected") ||
            combinedLower.contains("usb debugging connected") ||
            combinedLower.contains("fully charged") ||
            combinedLower.contains("battery saver turned")
        val isSysPowerPkg = pkgLower.contains("systemui") || pkgLower.contains("power") || pkgLower.contains("battery") || pkgLower == "android"
        return isChargingPhrase && (isSysPowerPkg || combinedLower.length < 90)
    }
}
