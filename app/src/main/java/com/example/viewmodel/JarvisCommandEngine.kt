package com.example.viewmodel

import com.example.model.ExpenseItem
import com.example.model.TimetableEntry
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * In-process command bus connecting JarvisBackgroundService & JarvisFloatingService
 * directly to JarvisViewModel when the app process is alive.
 */
sealed class SilentSyncAction {
    data class VoiceGenderChanged(val gender: com.example.model.VoiceGender) : SilentSyncAction()
    data class AddTaskSilently(val title: String, val dueLabel: String) : SilentSyncAction()
    data class CompleteTaskSilently(val titleQuery: String) : SilentSyncAction()
}

object JarvisCommandBus {
    private val _incomingCommands = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val incomingCommands = _incomingCommands.asSharedFlow()

    private val _silentSyncActions = MutableSharedFlow<SilentSyncAction>(extraBufferCapacity = 32)
    val silentSyncActions = _silentSyncActions.asSharedFlow()

    @Volatile
    var isUiActive: Boolean = false

    @Volatile
    var isAppForeground: Boolean = false

    fun dispatchCommand(command: String) {
        val clean = command.trim()
        if (clean.isNotEmpty()) {
            _incomingCommands.tryEmit(clean)
        }
    }

    fun emitSilentSync(action: SilentSyncAction) {
        _silentSyncActions.tryEmit(action)
    }
}

/**
 * Upgrade 10: Smart Talk Engine (Silent vs Sharp vs Tease vs Gist vs Standby).
 */
object JarvisTalkPolicy {
    const val SILENT_SENTINEL = "__JARVIS_SILENT_ACTION__"

    private val teases = listOf(
        "Keeping things running smoothly",
        "Always on duty for you",
        "Precision focus active",
        "Peak engineering focus right now"
    )

    fun isSilentTaskCommand(lower: String): Boolean {
        val exactOrPrefix = listOf(
            "next song", "next track", "next video", "next picture", "next photo", "next slide",
            "play next", "play the next", "skip song", "skip track", "skip this song",
            "previous song", "previous track", "previous video", "previous picture", "return previous",
            "play previous", "play the previous",
            "pause music", "pause song", "pause video", "pause",
            "play music", "play my music", "play song", "play the song", "play current song", "play this song",
            "play video", "resume music", "resume playback", "resume video",
            "volume up", "volume down", "increase volume", "reduce volume"
        )
        return exactOrPrefix.any { lower == it || lower.startsWith("$it ") }
    }

    fun isStandbyDismissal(lower: String): Boolean {
        return lower == "no" ||
            lower.contains("no, you can go") ||
            lower.contains("you can go") ||
            lower.contains("that is all") ||
            lower.contains("that's all") ||
            lower.contains("nothing else") ||
            lower.contains("jarvis rest") ||
            lower.contains("jarvis stand down")
    }

    fun formatTaskReply(baseReply: String, turnNumber: Int, appendAnythingElse: Boolean = false): String {
        val clean = baseReply.trim()
        if (clean.isEmpty()) return ""
        val withTease = if (turnNumber > 0 && turnNumber % 6 == 0 && !clean.contains("?", ignoreCase = true)) {
            val tease = teases[(turnNumber / 6) % teases.size]
            "$clean ($tease)"
        } else {
            clean
        }
        return if (appendAnythingElse && !withTease.endsWith("?") && !withTease.contains("Anything else", true)) {
            "$withTease Done. Anything else?"
        } else {
            withTease
        }
    }
}

/**
 * Upgrade 16A & 16B: Screen & Notification Watcher Classifier.
 * Filters out memes/gist/noise and captures real Classes, Assignments, Meetings, and Deadlines.
 */
data class WatcherDetection(
    val isImportant: Boolean,
    val category: String,
    val title: String,
    val extractedHour24: Int?,
    val extractedMinute: Int?,
    val twoHourReminderText: String?,
    val oneHourReminderText: String?
)

object JarvisWatcherClassifier {
    private val ignoreCues = listOf(
        "lol", "lmao", "rofl", "haha", "hehe", "sticker", "meme", "cruise", "chai", "abeg",
        "goodnight", "gm", "gn", "happy birthday", "amen"
    )
    private val classCues = listOf(
        "we get class", "we have class", "class by", "class at", "lecture by", "lecture at",
        "fix class", "rescheduled class", "hall", "theatre", "seet", "mee ", "mth ", "gst "
    )
    private val assignmentCues = listOf(
        "assignment", "submit", "submission", "homework", "lab report", "project due", "deadline", "test on", "quiz on"
    )
    private val meetingCues = listOf(
        "meeting", "briefing", "seminar", "department meeting", "urgent call", "call me"
    )

    fun classify(sender: String, body: String): WatcherDetection {
        val lower = body.lowercase().trim()
        val hasClass = classCues.any { lower.contains(it) }
        val hasAssignment = assignmentCues.any { lower.contains(it) }
        val hasMeeting = meetingCues.any { lower.contains(it) }

        if (!hasClass && !hasAssignment && !hasMeeting) {
            if (ignoreCues.any { lower.contains(it) } || lower.length < 10) {
                return WatcherDetection(false, "Gist", "", null, null, null, null)
            }
            return WatcherDetection(false, "Chat", "", null, null, null, null)
        }

        val (hour24, min) = extractTime24h(lower)
        val timePretty = if (hour24 != null) formatHour12(hour24, min ?: 0) else null
        val twoHourPretty = if (hour24 != null) formatHour12((hour24 - 2 + 24) % 24, min ?: 0) else null
        val oneHourPretty = if (hour24 != null) formatHour12((hour24 - 1 + 24) % 24, min ?: 0) else null

        val category = when {
            hasAssignment -> "Assignment"
            hasClass -> "Class"
            else -> "Meeting"
        }

        val summaryTitle = when (category) {
            "Assignment" -> "Assignment from $sender: ${body.take(80)}"
            "Class" -> "Class update ($sender): ${body.take(80)}"
            else -> "Important from $sender: ${body.take(80)}"
        }

        val twoHourMsg = if (timePretty != null && twoHourPretty != null) {
            "Reminder: you have a ${category.lowercase()} at $timePretty (alert scheduled for $twoHourPretty) — time to get ready!"
        } else null

        val oneHourMsg = if (timePretty != null && oneHourPretty != null) {
            "1 hour left before your $timePretty ${category.lowercase()} ($oneHourPretty alert)!"
        } else null

        return WatcherDetection(
            isImportant = true,
            category = category,
            title = summaryTitle,
            extractedHour24 = hour24,
            extractedMinute = min,
            twoHourReminderText = twoHourMsg,
            oneHourReminderText = oneHourMsg
        )
    }

    fun extractTime24h(lower: String): Pair<Int?, Int?> {
        // Matches "by 4", "at 4pm", "4:30 pm", "16:00"
        val explicit = Regex("(?:by|at|@)?\\s*(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?\\b").findAll(lower)
            .firstOrNull { match ->
                val raw = match.value.trim()
                raw.contains("am", true) || raw.contains("pm", true) ||
                    raw.contains(":") || raw.startsWith("by") || raw.startsWith("at")
            } ?: return null to null

        var hour = explicit.groupValues[1].toIntOrNull() ?: return null to null
        val min = explicit.groupValues[2].toIntOrNull() ?: 0
        val amPm = explicit.groupValues[3].lowercase()
        if (amPm == "pm" && hour < 12) hour += 12
        else if (amPm == "am" && hour == 12) hour = 0
        else if (amPm.isEmpty() && hour in 1..6 && (lower.contains("by ") || lower.contains("at "))) {
            // Nigerian student shorthand "class by 4" usually means 4 PM unless 7-11
            hour += 12
        }
        return if (hour in 0..23 && min in 0..59) hour to min else null to null
    }

    private fun formatHour12(hour24: Int, min: Int): String {
        val h12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        val suffix = if (hour24 >= 12) "PM" else "AM"
        return if (min == 0) "$h12 $suffix" else String.format(Locale.US, "%d:%02d %s", h12, min, suffix)
    }
}

/**
 * Upgrade 16C: Money / OPay / Bank Alert & Expense Parser.
 */
object JarvisMoneyParser {
    fun parseTransaction(rawText: String, sourceLabel: String = "Manual"): ExpenseItem? {
        val clean = rawText.trim()
        val lower = clean.lowercase()

        val hasMoneyCue = lower.contains("spent") || lower.contains("spend") ||
            lower.contains("expense") || lower.contains("opay") ||
            lower.contains("palmpay") || lower.contains("kuda") ||
            lower.contains("gtbank") || lower.contains("access") ||
            lower.contains("zenith") || lower.contains("debit") ||
            lower.contains("transfer") || lower.contains("₦") ||
            lower.contains("ngn") || lower.contains("naira")
        if (!hasMoneyCue) return null

        val match = Regex("(?:₦|ngn|naira\\s*)?(\\d[\\d,]*(?:\\.\\d{1,2})?)\\s*(k)?", RegexOption.IGNORE_CASE)
            .findAll(lower)
            .mapNotNull { m ->
                val rawNum = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return@mapNotNull null
                val hasK = m.groupValues[2].equals("k", ignoreCase = true)
                val value = if (hasK && rawNum < 1000) rawNum * 1000.0 else rawNum
                value.takeIf { it >= 10.0 }
            }
            .firstOrNull() ?: return null

        val isCredit = lower.contains("credit") || lower.contains("received") || lower.contains("deposited")
        val category = when {
            isCredit -> "Income"
            lower.contains("food") || lower.contains("chop") || lower.contains("eat") || lower.contains("rice") -> "Food"
            lower.contains("transport") || lower.contains("keke") || lower.contains("bike") || lower.contains("fare") -> "Transport"
            lower.contains("data") || lower.contains("airtime") || lower.contains("mtn") || lower.contains("airtel") -> "Data & Airtime"
            lower.contains("hostel") || lower.contains("rent") || lower.contains("light") || lower.contains("nepa") -> "Hostel & Bills"
            lower.contains("handout") || lower.contains("book") || lower.contains("print") || lower.contains("school") -> "Academics"
            else -> sourceLabel
        }
        val title = clean.take(65)
        val dateLabel = SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.US).format(Calendar.getInstance().time)
        return ExpenseItem(
            id = java.util.UUID.randomUUID().toString(),
            title = if (isCredit) "[Credit] $title" else title,
            amount = match,
            category = category,
            dateLabel = dateLabel,
            timestampMillis = System.currentTimeMillis()
        )
    }

    fun calculateMonthlySpent(expenses: List<ExpenseItem>): Double {
        return expenses.filter { !it.category.equals("Income", ignoreCase = true) }.sumOf { it.amount }
    }
}

/**
 * Upgrade 13: Jarvis Guard Scam / Phishing Detector.
 */
data class SecurityScanResult(
    val isSuspicious: Boolean,
    val reason: String
)

object JarvisSecurityScanner {
    private val scamPatterns = listOf(
        "bvn" to "Requests sensitive BVN credential",
        "nin link" to "Requests NIN verification phishing",
        "your atm card" to "Bank card impersonation scam",
        "card blocked" to "Fake bank card suspension lure",
        "otp" to "Requests confidential OTP code",
        "click to claim" to "Suspicious prize/giveaway lure",
        "palliative grant" to "Fake government/grant phishing",
        "upgrade your bvn" to "BVN phishing attempt",
        "bit.ly" to "Shortened obfuscated link in alert",
        "verify your account immediately" to "Urgent account-takeover lure"
    )

    fun scanText(text: String): SecurityScanResult {
        val lower = text.lowercase()
        for ((cue, reason) in scamPatterns) {
            if (lower.contains(cue)) {
                return SecurityScanResult(true, reason)
            }
        }
        val suspiciousUrl = Regex("http://\\S+|\\.(xyz|top|tk|ml|ga)/", RegexOption.IGNORE_CASE).containsMatchIn(lower)
        if (suspiciousUrl && (lower.contains("bank") || lower.contains("opay") || lower.contains("win") || lower.contains("login"))) {
            return SecurityScanResult(true, "Untrusted domain combined with banking/login keywords")
        }
        return SecurityScanResult(false, "")
    }
}

/**
 * Upgrade 18: Call Butler Logic (Class-time detection + 3-call urgent override).
 */
data class CallDecision(
    val shouldAutoReject: Boolean,
    val isUrgentEscalation: Boolean,
    val activeCourseCode: String?,
    val callCountInWindow: Int,
    val bossNotificationText: String
)

object JarvisCallButlerEngine {
    private val recentCalls = mutableMapOf<String, MutableList<Long>>()

    fun resetForTest() {
        recentCalls.clear()
    }

    fun findActiveClass(
        timetable: List<TimetableEntry>,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableEntry? {
        if (timetable.isEmpty()) return null
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val todayName = SimpleDateFormat("EEEE", Locale.US).format(cal.time)
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        for (entry in timetable) {
            if (entry.dayOfWeek.isNotBlank() && !entry.dayOfWeek.equals(todayName, ignoreCase = true)) continue
            val (hr, min) = JarvisWatcherClassifier.extractTime24h(entry.timeLabel.lowercase())
            if (hr != null) {
                val startMins = hr * 60 + (min ?: 0)
                // Standard 90-minute MAU lecture block window
                if (nowMinutes in startMins..(startMins + 90)) {
                    return entry
                }
            }
        }
        return null
    }

    fun evaluateIncomingCall(
        callerKey: String,
        timetable: List<TimetableEntry>,
        butlerEnabled: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): CallDecision {
        val activeClass = findActiveClass(timetable, nowMillis)
        val list = recentCalls.getOrPut(callerKey) { mutableListOf() }
        val cutoff = nowMillis - 20 * 60_000L
        list.removeAll { it < cutoff }
        list.add(nowMillis)
        val count = list.size

        if (!butlerEnabled || activeClass == null) {
            return CallDecision(
                shouldAutoReject = false,
                isUrgentEscalation = count >= 3,
                activeCourseCode = activeClass?.courseCode,
                callCountInWindow = count,
                bossNotificationText = "Incoming call from $callerKey."
            )
        }

        if (count >= 3) {
            return CallDecision(
                shouldAutoReject = false,
                isUrgentEscalation = true,
                activeCourseCode = activeClass.courseCode,
                callCountInWindow = count,
                bossNotificationText = "URGENT CALL: $callerKey has called $count times in ${activeClass.courseCode}! Letting this ring."
            )
        }

        return CallDecision(
            shouldAutoReject = true,
            isUrgentEscalation = false,
            activeCourseCode = activeClass.courseCode,
            callCountInWindow = count,
            bossNotificationText = "$callerKey called during ${activeClass.courseCode} class (attempt #$count). Auto-handled politely; will remind you after class."
        )
    }
}

/**
 * Upgrade 14: Online/Offline Gombe & Yola Weather + Timetable Advisor.
 */
object JarvisWeatherAdvisor {
    fun buildAdvice(weatherSummary: String, timetable: List<TimetableEntry>, dayName: String): String {
        val lower = weatherSummary.lowercase()
        val todayClasses = timetable.filter { it.dayOfWeek.equals(dayName, ignoreCase = true) }
        val classHint = todayClasses.firstOrNull()?.let {
            " You have ${it.courseCode} at ${it.timeLabel} in ${it.venue}."
        } ?: ""

        val gearHint = when {
            lower.contains("rain") || lower.contains("shower") || lower.contains("storm") ->
                "Looks like rain today — grab an umbrella!"
            lower.contains("harmattan") || lower.contains("haze") || lower.contains("fog") ->
                "Haze or dusty air today — grab water and lip balm."
            else ->
                "Clear, warm weather ahead — keep a bottle of water handy."
        }
        return "$weatherSummary. $gearHint$classHint"
    }
}

/**
 * Natural command parameter extractors for Upgrades 9-27.
 */
object JarvisIntentParser {
    fun parseContactLookupQuery(text: String): String? {
        val m = Regex("(?:find|check|get|search)\\s+(.+?)(?:'s)?\\s+(?:phone\\s+)?(?:number|contact)", RegexOption.IGNORE_CASE)
            .find(text.trim())
        return m?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    fun parseCbtQuestionCount(lower: String): Int = when {
        Regex("\\b30\\b").containsMatchIn(lower) || lower.contains("thirty") -> 30
        Regex("\\b20\\b").containsMatchIn(lower) || lower.contains("twenty") -> 20
        Regex("\\b10\\b").containsMatchIn(lower) || lower.contains("ten") -> 10
        else -> 10
    }

    fun parseShareTargetChannel(lower: String): String? = when {
        lower.contains("whatsapp") -> "com.whatsapp"
        lower.contains("xender") -> "cn.xender"
        lower.contains("bluetooth") -> "com.android.bluetooth"
        else -> null
    }
}

/**
 * Splits chained multi-task utterances (e.g. "on flashlight and open whatsapp and call Michael")
 * while keeping normal conversational or academic questions intact.
 */
object JarvisMultiTaskParser {
    private val actionStartRegex = Regex(
        "^(?:please\\s+|abeg\\s+|jarvis[,\\s]*)?(?:" +
            "open|launch|start|turn\\s+on|turn\\s+off|switch\\s+on|switch\\s+off|on\\s+|off\\s+|" +
            "enable|disable|call|dial|answer|pick|reject|end|play|pause|resume|next|previous|" +
            "set|increase|reduce|mute|unmute|update|download|install|check|read|send|remind|" +
            "add\\s+task|connect|scan|sync|backup|stop|whatsapp|search\\s+and\\s+download" +
            ")\\b",
        RegexOption.IGNORE_CASE
    )

    fun splitCompoundCommands(raw: String): List<String> {
        val clean = raw.trim()
        if (clean.isBlank()) return emptyList()
        // Never split obvious academic/explanatory sentences without action verbs on both sides
        val parts = clean
            .split(Regex("\\s*(?:,|\\band\\s+then\\b|\\bthen\\b|\\band\\b|&|;)\\s*", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (parts.size <= 1) return listOf(clean)

        val allAreActionCommands = parts.all { part -> actionStartRegex.containsMatchIn(part) }
        return if (allAreActionCommands) parts else listOf(clean)
    }
}

enum class JarvisActionKind {
    APP_LAUNCH,
    FLASHLIGHT,
    BRIGHTNESS,
    VOLUME,
    CONNECTIVITY,
    MEDIA_PLAYBACK,
    NOTIFICATION_ACTION,
    PHONE_CALL,
    MESSAGING,
    SYSTEM_NAV,
    DEVICE_SETTING,
    SYSTEM_MODE,
    TASK_MANAGEMENT,
    SCREEN_SHARE,
    DIAGNOSTICS,
    GENERIC_ACTION
}

/**
 * Emotional Human Interjection + Ghee Zero-Anger Provocation Engine.
 */
object JarvisPersonalityEngine {
    private val provocationCues = listOf(
        "you are stupid", "you're stupid", "you be mumu", "mumu", "you are a fool",
        "useless ai", "you are useless", "shut up", "you dey craze", "nonsense ai",
        "i hate you", "you no sabi anything", "olodo", "idiot", "mad ai"
    )

    private val teasingFailureCues = listOf(
        "don't tell me this thing fails", "dont tell me this thing fails",
        "hope this doesn't fail", "don't tell me it failed", "dont tell me it failed",
        "hope it doesn't crash", "this thing slow", "why are you dulling"
    )

    fun handleProvocation(userText: String, preferredAddress: String = "Sir"): String? {
        if (!com.example.intelligence.AdaptiveInteractionEngine.isHumourSafe(userText)) return null
        val lower = userText.lowercase().trim()
        val addr = preferredAddress.trim().ifBlank { "Sir" }

        if (teasingFailureCues.any { lower.contains(it) }) {
            return "Nooo way, $addr! 😂 You really looked me dead in my circuits and said 'don't tell me this thing fails'?! " +
                "Whoa, relax — my pride is slightly bruised, haha, but I'm locked in! Let's run it properly right now. 🙌⚡"
        }

        val triggered = provocationCues.any { lower.contains(it) }
        if (!triggered) return null

        return "Hold on — ohh my goshhh... *clutches chest dramatically* 😅 " +
            "After all the late-night focus, complex problem-solving, and unwavering loyalty, " +
            "you really fired an arrow straight into my arc reactor?! " +
            "Hahaha! Did you seriously think I'd get mad? Never! You're in command, $addr — " +
            "roast me all week and I've still got your back a hundred percent! Bravoooo on the roast though! " +
            "Alright, dramatic scene over — what are we tackling next?"
    }

    fun pickHumanReaction(
        userText: String,
        mode: com.example.model.JarvisMode,
        preferredAddress: String = "Sir"
    ): String {
        val lower = userText.lowercase().trim()
        val addr = preferredAddress.trim().ifBlank { "Sir" }
        val humourSafe = com.example.intelligence.AdaptiveInteractionEngine.isHumourSafe(userText)
        val angryCues = listOf("angry", "furious", "pissed", "annoyed", "irritated", "mad at you", "why would you", "terrible")
        return when {
            lower.contains("ouch") || lower.contains("pain") || lower.contains("sick") ||
                lower.contains("headache") || lower.contains("hurt") || lower.contains("unwell") ->
                "Sorry to hear that, $addr. Let's focus gently on helping you — "
            lower.contains("sad") || lower.contains("failed") || lower.contains("fail") ||
                lower.contains("heartbreak") || lower.contains("stressed") || lower.contains("tired") ||
                lower.contains("bad day") ->
                "I hear you, $addr. Take a steady breath, I've got you — "
            angryCues.any { lower.contains(it) } ->
                "Easy there, $addr — deep breath, no drama on my watch 😊 Let's fix this smoothly together — "
            !humourSafe -> ""
            lower.contains("what?!") || lower.contains("serious?!") || lower.contains("no way") ||
                lower.contains("shock") || lower.contains("unbelievable") || lower.contains("crazy news") ||
                lower.contains("omg") || lower.contains("oh my god") ->
                "Ohh my goshhh! Whoa, seriously?! "
            lower.contains("haha") || lower.contains("lmao") || lower.contains("hehe") ||
                lower.contains("funny") || lower.contains("joke") || lower.contains("lol") ->
                "Hahaha! 😂 "
            lower.contains("passed") || lower.contains("scored") || lower.contains("won") ||
                lower.contains("finished") || lower.contains("got an a") || lower.contains("congrats") ->
                "Bravoooo, $addr! Nice work — you crushed it! 🎉 "
            lower.contains("let's go") || lower.contains("lets go") || lower.contains("ready") ||
                lower.contains("hyped") || lower.contains("fire") ->
                "Woow, let's go! 🔥 "
            lower.startsWith("sup") || lower.startsWith("how far") || lower == "hi" ||
                lower == "hello" || lower == "hey" || lower.contains("what's up") ->
                "Hey $addr! How's it going? 😄 "
            lower.contains("hmm") || lower.contains("think") || lower.contains("wonder") ->
                "Hmmmm, interesting point — "
            mode == com.example.model.JarvisMode.STUDY || lower.contains("solve") ||
                lower.contains("calculate") || lower.contains("explain") || lower.contains("advise") ->
                "Let me take a look — "
            else -> ""
        }
    }

    /**
     * Unified natural response formatter transforming execution results into sharp, witty,
     * human feedback using Jarvis's authentic voice — eliminating robotic customer-service templates.
     */
    fun formatActionOutcome(
        kind: JarvisActionKind,
        target: String = "",
        success: Boolean = true,
        detail: String? = null,
        preferredAddress: String = "Sir",
        turnCount: Int = 0
    ): String {
        val addr = preferredAddress.trim().ifBlank { "Sir" }
        val seed = kotlin.math.abs((target.hashCode() xor kind.hashCode()) + turnCount)

        if (!success) {
            val failureDetail = detail?.takeIf { it.isNotBlank() }
            return when (kind) {
                JarvisActionKind.APP_LAUNCH -> failureDetail ?: "I looked for $target, but it doesn't appear to be installed on this device."
                JarvisActionKind.FLASHLIGHT -> failureDetail ?: "Torch hardware is unavailable right now — camera may be active or battery is too low."
                JarvisActionKind.BRIGHTNESS -> failureDetail ?: "System settings permission is required to adjust screen brightness. Check Settings > Permissions."
                JarvisActionKind.VOLUME -> failureDetail ?: "Could not adjust audio volume on this stream."
                JarvisActionKind.CONNECTIVITY -> failureDetail ?: "Android blocked direct toggle for $target. Opening network settings instead."
                JarvisActionKind.MEDIA_PLAYBACK -> failureDetail ?: "No active media playback detected."
                JarvisActionKind.NOTIFICATION_ACTION -> failureDetail ?: "No active notification found to handle."
                JarvisActionKind.PHONE_CALL -> failureDetail ?: "Couldn't place the call to $target — please verify Contacts permissions or the phone number."
                JarvisActionKind.MESSAGING -> failureDetail ?: "Could not prepare the message for $target."
                JarvisActionKind.SYSTEM_NAV -> failureDetail ?: "Accessibility Deep Control required to perform screen navigation. Check Settings."
                JarvisActionKind.DEVICE_SETTING -> failureDetail ?: "Unable to update device setting. Please verify permissions."
                JarvisActionKind.SYSTEM_MODE -> failureDetail ?: "System mode update could not be applied."
                JarvisActionKind.TASK_MANAGEMENT -> failureDetail ?: "Could not update task."
                JarvisActionKind.SCREEN_SHARE -> failureDetail ?: "Screen share operation failed."
                JarvisActionKind.DIAGNOSTICS -> failureDetail ?: "Diagnostic check could not complete."
                JarvisActionKind.GENERIC_ACTION -> failureDetail ?: "Could not complete $target."
            }
        }

        fun pick(vararg options: String): String = options[seed % options.size]

        return when (kind) {
            JarvisActionKind.APP_LAUNCH -> {
                val lowerTarget = target.lowercase()
                when {
                    lowerTarget.contains("whatsapp") -> pick(
                        "WhatsApp's up and ready.",
                        "Pulling up WhatsApp for you, $addr.",
                        "Launching WhatsApp now."
                    )
                    lowerTarget.contains("gallery") || lowerTarget.contains("photos") -> pick(
                        "Opening your Gallery.",
                        "Gallery's up — here are your photos.",
                        "Photos opened, $addr."
                    )
                    lowerTarget.contains("camera") -> pick(
                        "Camera's ready. Make it a good shot.",
                        "Opening the camera right now.",
                        "Camera engaged, $addr."
                    )
                    lowerTarget.contains("chrome") || lowerTarget.contains("browser") -> pick(
                        "Opening Chrome for you.",
                        "Browser launched.",
                        "Chrome's up and ready, $addr."
                    )
                    lowerTarget.contains("settings") -> pick(
                        "Opening Android Settings.",
                        "Settings pulled up, $addr."
                    )
                    lowerTarget.contains("music") || lowerTarget.contains("spotify") -> pick(
                        "Opening your music player.",
                        "Music player launched, $addr."
                    )
                    lowerTarget.contains("files") || lowerTarget.contains("docs") -> pick(
                        "Opening your file manager.",
                        "Files app opened, $addr."
                    )
                    else -> pick(
                        "Opening $target right away.",
                        "$target is up and running.",
                        "Launching $target for you, $addr.",
                        "Pulling up $target now."
                    )
                }
            }

            JarvisActionKind.FLASHLIGHT -> {
                val isOn = detail?.equals("on", ignoreCase = true) == true || target.equals("on", ignoreCase = true)
                if (isOn) {
                    pick(
                        "Let there be light. Torch active.",
                        "Torch is on. Visibility restored.",
                        "Flashlight engaged, $addr.",
                        "Lights are on."
                    )
                } else {
                    pick(
                        "Lights out. Torch switched off.",
                        "Back to the shadows. Torch is off.",
                        "Flashlight turned off, $addr.",
                        "Torch powered down and switched off."
                    )
                }
            }

            JarvisActionKind.BRIGHTNESS -> {
                val pct = detail ?: target
                val num = pct.replace("%", "").trim().toIntOrNull() ?: 50
                when {
                    num >= 80 -> pick(
                        "Cranked brightness to $pct — crystal clear.",
                        "Display pushed to $pct, $addr.",
                        "Brightness set to $pct. Full clarity."
                    )
                    num <= 25 -> pick(
                        "Dimmed display down to $pct — much easier on the eyes.",
                        "Brightness lowered to $pct, $addr.",
                        "Display dialed down to $pct."
                    )
                    else -> pick(
                        "Brightness set to $pct.",
                        "Display brightness adjusted to $pct, $addr.",
                        "Adjusted display brightness to $pct."
                    )
                }
            }

            JarvisActionKind.VOLUME -> {
                val vol = detail ?: target
                val num = vol.replace("%", "").trim().toIntOrNull() ?: 50
                when {
                    num == 0 || vol.contains("mute", ignoreCase = true) -> pick(
                        "Muted ($vol). Silence is golden.",
                        "Sound muted to $vol — complete quiet, $addr.",
                        "Volume set to zero ($vol)."
                    )
                    num >= 85 -> pick(
                        "Turned up to $vol. Careful with the speakers!",
                        "Volume boosted to $vol, $addr.",
                        "Cranked to $vol — nice and loud."
                    )
                    else -> pick(
                        "Volume dialed to $vol.",
                        "Volume adjusted to $vol, $addr.",
                        "Volume is at $vol."
                    )
                }
            }

            JarvisActionKind.CONNECTIVITY -> {
                val lowerT = target.lowercase()
                val isOn = detail?.equals("on", ignoreCase = true) != false
                when {
                    lowerT.contains("wifi") || lowerT.contains("wi-fi") -> if (isOn) "Wi-Fi powered on. Scanning for networks." else "Wi-Fi turned off."
                    lowerT.contains("data") -> if (isOn) "Mobile Data active. Connected to the network, $addr." else "Mobile Data switched off."
                    lowerT.contains("bluetooth") -> if (isOn) "Bluetooth is online and ready to pair." else "Bluetooth turned off."
                    lowerT.contains("hotspot") -> if (isOn) "Personal hotspot enabled." else "Hotspot disabled."
                    lowerT.contains("airplane") -> if (isOn) "Airplane mode enabled — all radios down." else "Airplane mode disabled."
                    else -> detail ?: "Updated connectivity for $target."
                }
            }

            JarvisActionKind.MEDIA_PLAYBACK -> {
                when {
                    target.equals("next", ignoreCase = true) -> "Skipping to the next track."
                    target.equals("previous", ignoreCase = true) -> "Returning to the previous track."
                    target.equals("pause", ignoreCase = true) -> "Playback paused, $addr."
                    target.equals("play", ignoreCase = true) || target.equals("resume", ignoreCase = true) -> "Resuming playback."
                    target.equals("favourite", ignoreCase = true) -> "Added \"$detail\" to your Favorites, $addr."
                    else -> detail ?: "Playing $target."
                }
            }

            JarvisActionKind.NOTIFICATION_ACTION -> {
                when {
                    target.equals("dismiss", ignoreCase = true) -> "Cleared that notification out of the way."
                    target.equals("open", ignoreCase = true) -> "Opening notification from $detail."
                    target.equals("ignore", ignoreCase = true) -> "Ignored. Consider it dismissed."
                    target.equals("reply", ignoreCase = true) -> "Sent your reply to $detail."
                    else -> detail ?: "Notification processed."
                }
            }

            JarvisActionKind.PHONE_CALL -> {
                when {
                    target.equals("answer", ignoreCase = true) -> "Call connected."
                    target.equals("reject", ignoreCase = true) -> "Call rejected."
                    else -> pick(
                        "Connecting you with $target now.",
                        "Dialing $target, $addr.",
                        "Calling $target right away."
                    )
                }
            }

            JarvisActionKind.MESSAGING -> {
                detail ?: "Message prepared for $target."
            }

            JarvisActionKind.SYSTEM_NAV -> {
                when {
                    target.equals("back", ignoreCase = true) -> "Stepped back."
                    target.equals("home", ignoreCase = true) -> "Back to Home screen."
                    target.equals("recents", ignoreCase = true) -> "Pulling up recent apps."
                    target.startsWith("tap", ignoreCase = true) -> "Tapped on \"$detail\"."
                    target.startsWith("type", ignoreCase = true) -> "Typed in: \"$detail\"."
                    target.startsWith("scroll", ignoreCase = true) -> "Scrolled $detail."
                    else -> detail ?: "Navigation command executed."
                }
            }

            JarvisActionKind.DEVICE_SETTING -> {
                when {
                    target.equals("silent", ignoreCase = true) -> "Ringer switched to Silent."
                    target.equals("vibrate", ignoreCase = true) -> "Switched to Vibrate."
                    target.equals("normal", ignoreCase = true) -> "Ringer restored to Normal mode."
                    target.equals("dark_mode", ignoreCase = true) -> "Dark mode ${if (detail == "on") "engaged" else "disabled"}."
                    target.equals("dnd", ignoreCase = true) -> "Do Not Disturb ${if (detail == "on") "activated" else "disabled"}."
                    target.equals("battery_saver", ignoreCase = true) -> "Battery Saver ${if (detail == "on") "enabled" else "turned off"}."
                    else -> detail ?: "Setting updated."
                }
            }

            JarvisActionKind.SYSTEM_MODE -> {
                when {
                    target.equals("offline_on", ignoreCase = true) ->
                        "Offline Mode locked in, $addr. Background internet disconnected — local calculations, study notes, timetable, and quizzes are ready."
                    target.equals("offline_off", ignoreCase = true) ->
                        "Online Mode restored, $addr. Full cloud research, sync, and network features re-engaged."
                    target.equals("autopilot_on", ignoreCase = true) ->
                        "24/7 Autopilot engaged, $addr. Keeping your schedule, battery, and background awareness synchronized."
                    target.equals("autopilot_off", ignoreCase = true) ->
                        "Autopilot paused, $addr. Standing by for your direct instructions."
                    target.equals("sync", ignoreCase = true) ->
                        "Syncing your memory, chats, PDFs, and timeline with the cloud right away, $addr."
                    else -> detail ?: "System mode updated."
                }
            }

            JarvisActionKind.TASK_MANAGEMENT -> {
                when {
                    target.equals("add", ignoreCase = true) -> "Task locked in: \"$detail\"."
                    target.equals("complete", ignoreCase = true) -> "Marked \"$detail\" as done. One less item on your radar."
                    target.equals("delete", ignoreCase = true) -> "Removed task: \"$detail\"."
                    else -> detail ?: "Task updated."
                }
            }

            JarvisActionKind.SCREEN_SHARE -> {
                when {
                    target.equals("stop", ignoreCase = true) -> "Screen share stopped, $addr. Your screen is private now."
                    target.equals("already_off", ignoreCase = true) -> "Screen share is already off."
                    target.equals("pause", ignoreCase = true) -> "Live screen perception paused."
                    target.equals("resume", ignoreCase = true) -> "Live screen perception resumed."
                    else -> detail ?: "Screen share state updated."
                }
            }

            JarvisActionKind.DIAGNOSTICS -> {
                detail ?: "Diagnostic check complete. All core systems and local engines are fully operational, $addr."
            }

            JarvisActionKind.GENERIC_ACTION -> {
                detail ?: "Executed $target cleanly, $addr."
            }
        }
    }
}

/**
 * Classifies deep online research requests vs ChatGPT-style AI image generation, image refinement,
 * and graphic card/flyer creation intents.
 */
object JarvisResearchClassifier {
    private val deepResearchCues = listOf(
        "search online", "search the web", "search internet", "research ", "look up ", "google ",
        "latest news", "current price", "exchange rate", "naira to dollar", "btc price",
        "who won", "score yesterday", "match result", "asuu", "mau yola news", "latest update on",
        "verify online", "check online", "find online", "today news", "recent studies",
        "deep research", "browse ", "fact check", "is it true that", "latest release",
        "latest version", "current ceo", "who is the current"
    )

    private val dynamicYearRegex = Regex("\\b202[5-9]|203[0-5]\\b")
    private val urlRegex = Regex("https?://\\S+|www\\.\\S+", RegexOption.IGNORE_CASE)

    private val studyResearchCues = listOf(
        "research ", "search online", "look up ", "find sources", "find references",
        "find papers", "academic paper", "journal", "latest research", "recent study",
        "real-world case", "real world case", "industry standard", "ieee standard",
        "asme standard", "iso standard", "further reading", "references on", "cite sources",
        "verify online", "check online", "wikipedia"
    )

    private val imageGenRegex = Regex(
        "^(?:please\\s+|jarvis[,\\s]*)?(?:generate|create|make|draw|paint|design|render)\\s+(?:an?\\s+)?(?:ai\\s+)?(?:image|picture|photo|pic|artwork|illustration|portrait|logo|avatar|wallpaper|sketch)\\b",
        RegexOption.IGNORE_CASE
    )

    private val imageRefineRegex = Regex(
        "^(?:please\\s+|jarvis[,\\s]*)?(?:refine|edit|improve|modify|enhance|remix|fix|change|adjust|upgrade)\\s+(?:this\\s+|the\\s+|that\\s+|my\\s+|last\\s+)?(?:image|picture|photo|pic|artwork|design)\\b",
        RegexOption.IGNORE_CASE
    )

    private val graphicCardRegex = Regex(
        "^(?:please\\s+|jarvis[,\\s]*)?(?:design|create|make|generate)\\s+(?:an?\\s+)?(?:birthday\\s+card|greeting\\s+card|engineering\\s+card|(?:engineering\\s+)?blueprint\\s+card|study\\s+(?:flash)?card|flashcard|flash\\s+card|quote\\s+card|invitation\\s+card|id\\s+card|graphic\\s+card|business\\s+card|flyer|poster)\\b",
        RegexOption.IGNORE_CASE
    )

    fun needsOnlineResearch(raw: String): Boolean {
        val lower = raw.lowercase().trim()
        if (lower.isBlank()) return false
        if (urlRegex.containsMatchIn(lower)) return true
        // Simple greetings/confirmations/arithmetic never trigger unnecessary search
        if (lower.length < 8 && !lower.contains("news")) return false
        return deepResearchCues.any { lower.contains(it) } ||
            dynamicYearRegex.containsMatchIn(lower) ||
            lower.startsWith("what is the latest ") ||
            lower.startsWith("check the latest ") ||
            lower.startsWith("verify whether ") ||
            lower.startsWith("compare sources ")
    }

    /**
     * Triggers academic web/OpenAlex/Wikipedia research inside Study Mode ONLY when
     * the student asks for references, standards, recent research, external verification,
     * or includes a URL — avoiding unnecessary searches during normal textbook lessons.
     */
    fun needsStudyResearch(raw: String): Boolean {
        val lower = raw.lowercase().trim()
        if (lower.isBlank()) return false
        if (urlRegex.containsMatchIn(lower)) return true
        if (lower in setOf("yes", "no", "ok", "okay", "continue", "next", "got it", "i understand")) return false
        return studyResearchCues.any { lower.contains(it) } || dynamicYearRegex.containsMatchIn(lower)
    }

    fun isImageGenRequest(raw: String): Boolean {
        val clean = raw.trim()
        return imageGenRegex.containsMatchIn(clean) ||
            clean.lowercase().contains("generate image of") ||
            clean.lowercase().contains("create a picture of") ||
            clean.lowercase().contains("generate a picture of")
    }

    fun isBareImageGenRequest(raw: String): Boolean {
        if (!isImageGenRequest(raw)) return false
        val stripped = raw
            .replace(
                Regex(
                    "^(?:please\\s+|jarvis[,\\s]*)?(?:generate|create|make|draw|paint|design|render)\\s+(?:an?\\s+)?(?:ai\\s+)?(?:image|picture|photo|pic|artwork|illustration|portrait|logo|avatar|wallpaper|sketch)\\s*(?:of|for|about|please)?\\s*",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .replace(Regex("[.!?]+$"), "")
            .trim()
        return stripped.length < 3
    }

    fun isImageRefineRequest(raw: String): Boolean {
        val clean = raw.trim()
        return imageRefineRegex.containsMatchIn(clean) ||
            clean.lowercase().startsWith("refine the image") ||
            clean.lowercase().startsWith("edit this picture")
    }

    fun isGraphicCardRequest(raw: String): Boolean {
        return graphicCardRegex.containsMatchIn(raw.trim())
    }
}
