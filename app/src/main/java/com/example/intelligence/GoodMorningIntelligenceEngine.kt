package com.example.intelligence

import com.example.model.JarvisSettingsState
import com.example.model.PdfVaultItem
import com.example.model.TaskItem
import com.example.model.TimetableEntry
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Shared Good Morning Intelligence Engine:
 * - Strictly triggers ONLY after configured morning start hour/minute (default 6:00 AM)
 *   upon genuine first device unlock (`ACTION_USER_PRESENT`), never before 6:00 AM and never repeatedly.
 * - Composes a factual briefing using actual date/time, available weather, today's schedule/tasks/PDFs,
 *   battery level & charging state, omitting unconfigured sections cleanly without inventing details.
 */
object GoodMorningIntelligenceEngine {

    fun canTriggerMorningBriefing(
        nowMillis: Long,
        settings: JarvisSettingsState,
        isScreenUnlockedInteractive: Boolean = true
    ): Boolean {
        if (!settings.morningGreetingEnabled) return false
        if (!isScreenUnlockedInteractive) return false
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val afterStartTime = (hour > settings.greetingStartHour) ||
            (hour == settings.greetingStartHour && minute >= settings.greetingStartMinute)
        if (!afterStartTime) return false

        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
        return settings.lastMorningGreetingDate != todayStr
    }

    fun buildMorningBriefingText(
        preferredAddress: String,
        weatherSummary: String?,
        timetable: List<TimetableEntry>,
        tasks: List<TaskItem>,
        pdfs: List<PdfVaultItem>,
        batteryPercent: Int,
        isCharging: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val addr = preferredAddress.trim().ifBlank { "Sir" }
        val nowDate = Date(nowMillis)
        val dayName = SimpleDateFormat("EEEE", Locale.US).format(nowDate)
        val dateLabel = SimpleDateFormat("MMMM d", Locale.US).format(nowDate)
        val timeLabel = SimpleDateFormat("h:mm a", Locale.US).format(nowDate)

        val parts = mutableListOf<String>()
        parts += "Good morning, $addr. Today is $dayName, $dateLabel, and it's $timeLabel."

        val cleanWeather = weatherSummary?.trim().orEmpty()
        if (cleanWeather.isNotBlank() &&
            !cleanWeather.contains("unavailable", ignoreCase = true) &&
            !cleanWeather.contains("sync location", ignoreCase = true)
        ) {
            parts += "Weather check: $cleanWeather."
        }

        val todayClasses = timetable.filter { it.dayOfWeek.equals(dayName, ignoreCase = true) }
        if (todayClasses.isNotEmpty()) {
            val preview = todayClasses.take(3).joinToString("; ") { "${it.courseCode} at ${it.timeLabel}" }
            parts += "You have ${todayClasses.size} scheduled ${if (todayClasses.size == 1) "session" else "sessions"} today: $preview."
        }

        val pendingTasks = tasks.filter { !it.completed }
        if (pendingTasks.isNotEmpty()) {
            val topTask = pendingTasks.first().title
            parts += "Pending tasks: ${pendingTasks.size} open, starting with \"$topTask\"."
        }

        val duePdfs = pdfs.count { it.reminderTimeMillis != null && !it.reminderFired }
        if (duePdfs > 0) {
            parts += "You also have $duePdfs study reading ${if (duePdfs == 1) "reminder" else "reminders"} queued."
        }

        val batPct = batteryPercent.coerceIn(0, 100)
        val chargeNote = when {
            isCharging -> "Battery is at $batPct percent and charging."
            batPct <= 25 -> "Battery is at $batPct percent — consider plugging in soon."
            else -> "Battery stands at $batPct percent."
        }
        parts += chargeNote

        return parts.joinToString(" ")
    }
}
