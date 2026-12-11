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
object JarvisCommandBus {
    private val _incomingCommands = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val incomingCommands = _incomingCommands.asSharedFlow()

    @Volatile
    var isUiActive: Boolean = false

    fun dispatchCommand(command: String) {
        val clean = command.trim()
        if (clean.isNotEmpty()) {
            _incomingCommands.tryEmit(clean)
        }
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
            "previous song", "previous track", "previous video", "previous picture", "return previous",
            "pause music", "pause song", "pause video", "pause",
            "play music", "play video", "resume music", "resume video",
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
