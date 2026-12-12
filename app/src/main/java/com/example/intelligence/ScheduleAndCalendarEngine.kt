package com.example.intelligence

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.model.TaskItem
import com.example.model.TimetableEntry
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

private const val TAG = "ScheduleCalendarEngine"

data class CalendarEventSummary(
    val id: Long,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val location: String,
    val description: String
) {
    fun formattedStart(): String =
        SimpleDateFormat("EEE, MMM d • h:mm a", Locale.getDefault()).format(startMillis)
}

data class ScheduleReminderAlert(
    val uniqueKey: String,
    val title: String,
    val leadMinutes: Int,
    val detailMessage: String,
    val location: String = ""
)

data class CalendarSyncOutcome(
    val syncedCount: Int,
    val usedDirectCalendarApi: Boolean,
    val launchedInsertFallback: Boolean = false,
    val summaryMessage: String
)

data class SchedulePruneResult(
    val activeEntries: List<TimetableEntry>,
    val removedEntries: List<TimetableEntry>
)

/**
 * System 5: Generic Timetable Document Parser, Android CalendarContract Sync,
 * Recurring Schedule Querying, and Configurable Multi-Offset Reminder Engine (60/30/15/10/5m).
 * Contains zero hardcoded personal courses, names, or routines.
 */
object ScheduleAndCalendarEngine {

    private val DAY_ALIASES = mapOf(
        "monday" to "Monday", "mon" to "Monday",
        "tuesday" to "Tuesday", "tue" to "Tuesday", "tues" to "Tuesday",
        "wednesday" to "Wednesday", "wed" to "Wednesday",
        "thursday" to "Thursday", "thu" to "Thursday", "thur" to "Thursday", "thurs" to "Thursday",
        "friday" to "Friday", "fri" to "Friday",
        "saturday" to "Saturday", "sat" to "Saturday",
        "sunday" to "Sunday", "sun" to "Sunday"
    )

    private val DAY_REGEX = Regex(
        "\\b(monday|mon|tuesday|tues|tue|wednesday|wed|thursday|thurs|thur|thu|friday|fri|saturday|sat|sunday|sun)\\b",
        RegexOption.IGNORE_CASE
    )

    private val TIME_RANGE_REGEX = Regex(
        "\\b(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?\\s*[-–to]+\\s*\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?)\\b",
        RegexOption.IGNORE_CASE
    )

    private val SINGLE_TIME_REGEX = Regex(
        "\\b(\\d{1,2}:\\d{2}\\s*(?:am|pm)?|\\d{1,2}\\s*(?:am|pm))\\b",
        RegexOption.IGNORE_CASE
    )

    /**
     * Parses any user-uploaded timetable text/CSV/document lines into structured TimetableEntry items.
     * Supports formats like:
     * - "Monday | CS 301 | 9:00 AM - 11:00 AM | Hall A | Dr. Ada"
     * - "Tuesday 10:00 AM - 12:00 PM Physics Lab @ Room 204"
     * - "Friday: Team Standup 08:30 (Studio B)"
     */
    fun parseTimetableDocument(rawText: String, userId: String = ""): List<TimetableEntry> {
        val lines = rawText
            .replace("\r\n", "\n")
            .split("\n")
            .map { it.trim() }
            .filter { it.length >= 5 }

        val parsed = mutableListOf<TimetableEntry>()
        var activeDay = ""

        for (line in lines) {
            // Skip obvious table header lines
            if (line.lowercase().startsWith("day") && line.lowercase().contains("time")) continue

            val dayMatch = DAY_REGEX.find(line)
            if (dayMatch != null) {
                val canonical = DAY_ALIASES[dayMatch.groupValues[1].lowercase()] ?: dayMatch.groupValues[1]
                activeDay = canonical
                // If line only had the day heading (e.g. "Monday:" or "TUESDAY"), carry it to subsequent lines
                val remainder = line.replaceFirst(dayMatch.value, "").trim(' ', ':', '-', '|', ',')
                if (remainder.length < 3) continue
            }

            if (line.contains("|") || line.contains("\t") || line.count { it == ',' } >= 2) {
                val sep = when {
                    line.contains("|") -> "|"
                    line.contains("\t") -> "\t"
                    else -> ","
                }
                val cols = line.split(sep).map { it.trim() }.filter { it.isNotBlank() }
                if (cols.size >= 3) {
                    val colDay = cols.firstNotNullOfOrNull { c ->
                        DAY_REGEX.find(c)?.groupValues?.get(1)?.lowercase()?.let { DAY_ALIASES[it] }
                    } ?: activeDay.ifBlank { "Monday" }
                    val colTime = cols.firstOrNull { TIME_RANGE_REGEX.containsMatchIn(it) || SINGLE_TIME_REGEX.containsMatchIn(it) }
                        ?: "9:00 AM"
                    val nonDayTime = cols.filter { c ->
                        DAY_REGEX.find(c)?.value?.equals(c, ignoreCase = true) != true && c != colTime
                    }
                    val title = nonDayTime.getOrNull(0)?.take(60).orEmpty().ifBlank { "Scheduled Activity" }
                    val venue = nonDayTime.getOrNull(1)?.take(60).orEmpty().ifBlank { "TBA" }
                    val organizer = nonDayTime.getOrNull(2)?.take(60).orEmpty().ifBlank { "Scheduled" }
                    parsed.add(
                        TimetableEntry(
                            id = UUID.randomUUID().toString(),
                            userId = userId,
                            courseCode = title,
                            dayOfWeek = colDay,
                            timeLabel = normalizeTimeLabel(colTime),
                            venue = venue,
                            lecturer = organizer
                        )
                    )
                    continue
                }
            }

            val timeRangeMatch = TIME_RANGE_REGEX.find(line)
            val singleTimeMatch = SINGLE_TIME_REGEX.find(line)
            val timeRaw = timeRangeMatch?.value ?: singleTimeMatch?.value
            if (timeRaw != null && activeDay.isNotBlank()) {
                var working = line
                    .replace(DAY_REGEX, " ")
                    .replace(timeRaw, " ")
                    .trim(' ', ':', '-', '|', ',')

                var venue = "TBA"
                val atMatch = Regex("(?:@|\\bin\\b|\\bat\\b|\\broom\\b|\\bhall\\b|\\blab\\b)\\s*([^,;()]+)", RegexOption.IGNORE_CASE).find(working)
                if (atMatch != null) {
                    venue = atMatch.value.removePrefix("@").trim().take(48)
                    working = working.replace(atMatch.value, " ")
                } else {
                    val parenMatch = Regex("\\(([^)]+)\\)").find(working)
                    if (parenMatch != null) {
                        venue = parenMatch.groupValues[1].trim().take(48)
                        working = working.replace(parenMatch.value, " ")
                    }
                }

                var organizer = "Scheduled"
                val orgMatch = Regex("\\b(?:Dr\\.|Prof\\.|Mr\\.|Ms\\.|Mrs\\.|Engr\\.)\\s*[A-Za-z .'-]+", RegexOption.IGNORE_CASE).find(working)
                if (orgMatch != null) {
                    organizer = orgMatch.value.trim().take(48)
                    working = working.replace(orgMatch.value, " ")
                }

                val title = working.replace(Regex("\\s+"), " ").trim(' ', '-', ',', ':', '|').take(60)
                if (title.length >= 2) {
                    parsed.add(
                        TimetableEntry(
                            id = UUID.randomUUID().toString(),
                            userId = userId,
                            courseCode = title,
                            dayOfWeek = activeDay,
                            timeLabel = normalizeTimeLabel(timeRaw),
                            venue = venue,
                            lecturer = organizer
                        )
                    )
                }
            }
        }
        return parsed.distinctBy { "${it.dayOfWeek.lowercase()}|${it.timeLabel.lowercase()}|${it.courseCode.lowercase()}" }
    }

    /**
     * Parses ad-hoc schedules, deadlines, meetings, or reminders spotted on Screen Share / notifications.
     * Assigns an automatic expiration timestamp (`expiresAtMillis`) so finished one-time schedules delete themselves cleanly.
     */
    fun parseScreenCapturedSchedules(
        rawText: String,
        userId: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): List<TimetableEntry> {
        val clean = rawText.trim()
        if (clean.length < 10) return emptyList()

        val docEntries = parseTimetableDocument(clean, userId).map { entry ->
            entry.copy(expiresAtMillis = computeExpiryTimestampMillis(entry.dayOfWeek, entry.timeLabel, nowMillis))
        }.toMutableList()

        val lines = clean.replace("\r\n", "\n").split("\n").map { it.trim() }.filter { it.length >= 10 }
        val scheduleCue = Regex(
            "\\b(class|lecture|meeting|seminar|exam|quiz|test|deadline|submit|submission|appointment|timetable)\\b",
            RegexOption.IGNORE_CASE
        )
        val strictCourseRegex = Regex("\\b[A-Za-z]{2,4}\\s*\\d{3}\\b")

        for (line in lines) {
            if (!scheduleCue.containsMatchIn(line)) continue
            val hasCourseOrMeeting = strictCourseRegex.containsMatchIn(line) ||
                line.contains("meeting", ignoreCase = true) ||
                line.contains("appointment", ignoreCase = true)
            if (!hasCourseOrMeeting) continue
            val timeRange = TIME_RANGE_REGEX.find(line)?.value
            val singleTime = SINGLE_TIME_REGEX.find(line)?.value
            val timeRaw = timeRange ?: singleTime ?: continue
            val hasExplicitDay = line.contains("tomorrow", ignoreCase = true) ||
                line.contains("today", ignoreCase = true) ||
                DAY_REGEX.containsMatchIn(line)
            if (!hasExplicitDay) continue

            val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
            val dayName = when {
                line.contains("tomorrow", ignoreCase = true) -> {
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                    SimpleDateFormat("EEEE", Locale.ENGLISH).format(cal.time)
                }
                DAY_REGEX.containsMatchIn(line) -> {
                    val m = DAY_REGEX.find(line)!!.groupValues[1].lowercase()
                    DAY_ALIASES[m] ?: SimpleDateFormat("EEEE", Locale.ENGLISH).format(cal.time)
                }
                else -> SimpleDateFormat("EEEE", Locale.ENGLISH).format(cal.time)
            }

            val title = line
                .replace(timeRaw, " ")
                .replace(Regex("\\b(today|tomorrow|at|by|on)\\b", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("\\s+"), " ")
                .trim(' ', '-', ':', '|', ',', '.')
                .take(60)
                .ifBlank { "Captured Schedule" }

            val normalizedTime = normalizeTimeLabel(timeRaw)
            val expiresAt = computeExpiryTimestampMillis(dayName, normalizedTime, nowMillis)
            docEntries.add(
                TimetableEntry(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    courseCode = title,
                    dayOfWeek = dayName,
                    timeLabel = normalizedTime,
                    venue = "Auto-Captured",
                    lecturer = "Screen Watcher",
                    expiresAtMillis = expiresAt
                )
            )
        }

        return docEntries.distinctBy {
            "${it.dayOfWeek.lowercase()}|${it.timeLabel.lowercase()}|${it.courseCode.lowercase()}"
        }
    }

    fun pruneExpiredSchedules(
        entries: List<TimetableEntry>,
        nowMillis: Long = System.currentTimeMillis()
    ): SchedulePruneResult {
        val active = mutableListOf<TimetableEntry>()
        val removed = mutableListOf<TimetableEntry>()
        for (entry in entries) {
            if (entry.expiresAtMillis > 0L && nowMillis > entry.expiresAtMillis) {
                removed.add(entry)
            } else {
                active.add(entry)
            }
        }
        return SchedulePruneResult(activeEntries = active, removedEntries = removed)
    }

    fun hasReadCalendarPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun hasWriteCalendarPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun readUpcomingCalendarEvents(context: Context, withinHours: Int = 72): List<CalendarEventSummary> {
        if (!hasReadCalendarPermission(context)) return emptyList()
        val now = System.currentTimeMillis()
        val end = now + withinHours.coerceIn(1, 336) * 3_600_000L
        val results = mutableListOf<CalendarEventSummary>()
        var cursor: android.database.Cursor? = null
        try {
            cursor = context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                arrayOf(
                    CalendarContract.Events._ID,
                    CalendarContract.Events.TITLE,
                    CalendarContract.Events.DTSTART,
                    CalendarContract.Events.DTEND,
                    CalendarContract.Events.EVENT_LOCATION,
                    CalendarContract.Events.DESCRIPTION
                ),
                "${CalendarContract.Events.DTSTART} >= ? AND ${CalendarContract.Events.DTSTART} <= ?",
                arrayOf(now.toString(), end.toString()),
                "${CalendarContract.Events.DTSTART} ASC"
            )
            while (cursor != null && cursor.moveToNext() && results.size < 25) {
                val id = cursor.getLong(0)
                val title = cursor.getString(1)?.trim().orEmpty()
                val dtStart = cursor.getLong(2)
                val dtEnd = cursor.getLong(3)
                val loc = cursor.getString(4)?.trim().orEmpty()
                val desc = cursor.getString(5)?.trim().orEmpty()
                if (title.isNotBlank()) {
                    results.add(CalendarEventSummary(id, title, dtStart, dtEnd, loc, desc))
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed reading CalendarContract events", e)
        } finally {
            cursor?.close()
        }
        return results
    }

    @SuppressLint("MissingPermission")
    fun syncTimetableToSystemCalendar(
        context: Context,
        entries: List<TimetableEntry>,
        tasks: List<TaskItem> = emptyList()
    ): CalendarSyncOutcome {
        if (entries.isEmpty() && tasks.none { !it.completed }) {
            return CalendarSyncOutcome(0, usedDirectCalendarApi = false, summaryMessage = "No timetable entries or open deadlines to sync yet.")
        }

        if (hasReadCalendarPermission(context) && hasWriteCalendarPermission(context)) {
            val calendarId = findPrimaryCalendarId(context)
            if (calendarId != null) {
                var inserted = 0
                entries.forEach { entry ->
                    val (startMs, endMs) = computeNextOccurrenceWindow(entry.dayOfWeek, entry.timeLabel)
                    val values = ContentValues().apply {
                        put(CalendarContract.Events.CALENDAR_ID, calendarId)
                        put(CalendarContract.Events.TITLE, entry.courseCode.ifBlank { "Scheduled Activity" })
                        put(CalendarContract.Events.EVENT_LOCATION, entry.venue)
                        put(CalendarContract.Events.DESCRIPTION, "Synced by JARVIS • ${entry.lecturer}")
                        put(CalendarContract.Events.DTSTART, startMs)
                        put(CalendarContract.Events.DTEND, endMs)
                        put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                        put(CalendarContract.Events.RRULE, buildWeeklyRRule(entry.dayOfWeek))
                    }
                    runCatching {
                        if (context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values) != null) {
                            inserted++
                        }
                    }
                }
                return CalendarSyncOutcome(
                    syncedCount = inserted,
                    usedDirectCalendarApi = true,
                    summaryMessage = if (inserted > 0) {
                        "Synced $inserted recurring timetable entries into your device Calendar."
                    } else {
                        "Calendar provider did not accept new entries on this device."
                    }
                )
            }
        }

        // Graceful fallback: open native Android Calendar insert intent for the first entry
        val firstEntry = entries.firstOrNull()
        val intent = if (firstEntry != null) {
            val (startMs, endMs) = computeNextOccurrenceWindow(firstEntry.dayOfWeek, firstEntry.timeLabel)
            buildCalendarInsertIntent(
                title = firstEntry.courseCode,
                location = firstEntry.venue,
                description = "Synced by JARVIS • ${firstEntry.dayOfWeek} ${firstEntry.timeLabel}",
                startMillis = startMs,
                endMillis = endMs
            )
        } else {
            val openTask = tasks.first { !it.completed }
            val startMs = System.currentTimeMillis() + 3_600_000L
            buildCalendarInsertIntent(
                title = openTask.title,
                location = "",
                description = "Due: ${openTask.dueLabel}",
                startMillis = startMs,
                endMillis = startMs + 3_600_000L
            )
        }
        val launched = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)

        return CalendarSyncOutcome(
            syncedCount = 0,
            usedDirectCalendarApi = false,
            launchedInsertFallback = launched,
            summaryMessage = if (launched) {
                "Calendar permission is not enabled for background write, so I opened your Calendar app with the event prefilled."
            } else {
                "Grant Calendar permission once so I can sync your timetable directly."
            }
        )
    }

    fun buildCalendarInsertIntent(
        title: String,
        location: String,
        description: String,
        startMillis: Long,
        endMillis: Long
    ): Intent {
        return Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.Events.EVENT_LOCATION, location)
            putExtra(CalendarContract.Events.DESCRIPTION, description)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Evaluates timetable entries against configured lead times (e.g. 60, 30, 15, 10, 5 minutes before)
     * and returns due alerts that haven't fired today for that specific offset.
     */
    fun evaluateDueReminders(
        timetable: List<TimetableEntry>,
        leadMinutesSet: Set<Int>,
        firedKeys: MutableSet<String>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ScheduleReminderAlert> {
        if (timetable.isEmpty() || leadMinutesSet.isEmpty()) return emptyList()
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val todayName = SimpleDateFormat("EEEE", Locale.ENGLISH).format(cal.time)
        val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(cal.time)
        val currentMinOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val alerts = mutableListOf<ScheduleReminderAlert>()

        for (entry in timetable) {
            if (entry.expiresAtMillis in 1..nowMillis) continue
            if (!entry.dayOfWeek.equals(todayName, ignoreCase = true)) continue
            val startMin = parseStartMinutesOfDay(entry.timeLabel) ?: continue
            val diff = startMin - currentMinOfDay
            if (diff < 0) continue

            val sortedOffsets = leadMinutesSet.sortedDescending()
            for (offset in sortedOffsets) {
                // Match inside a tight window [offset-2, offset] so periodic 1-2 min ticks never miss an offset
                if (diff in (offset - 2).coerceAtLeast(0)..offset) {
                    val key = "$dateStamp|${entry.id}|${entry.courseCode}|$offset"
                    if (firedKeys.add(key)) {
                        val timeText = if (diff <= 1) "right now" else "in $diff min"
                        val locSuffix = if (entry.venue.isNotBlank() && entry.venue != "TBA") " at ${entry.venue}" else ""
                        alerts.add(
                            ScheduleReminderAlert(
                                uniqueKey = key,
                                title = "${entry.courseCode} ($timeText)",
                                leadMinutes = offset,
                                detailMessage = "${entry.courseCode} starts $timeText (${entry.timeLabel})$locSuffix.",
                                location = entry.venue
                            )
                        )
                    }
                    break
                }
            }
        }
        return alerts
    }

    fun summarizeScheduleForQuery(
        query: String,
        timetable: List<TimetableEntry>,
        tasks: List<TaskItem>,
        calendarEvents: List<CalendarEventSummary> = emptyList(),
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val todayName = SimpleDateFormat("EEEE", Locale.ENGLISH).format(cal.time)
        val currentMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val lower = query.lowercase(Locale.ROOT)

        val dayEntries = timetable.filter { it.dayOfWeek.equals(todayName, ignoreCase = true) }
            .sortedBy { parseStartMinutesOfDay(it.timeLabel) ?: Int.MAX_VALUE }

        if (lower.contains("next")) {
            val nextEntry = dayEntries.firstOrNull { (parseStartMinutesOfDay(it.timeLabel) ?: -1) >= currentMin }
            if (nextEntry != null) {
                val loc = if (nextEntry.venue.isNotBlank() && nextEntry.venue != "TBA") " at ${nextEntry.venue}" else ""
                return "Your next scheduled session today ($todayName) is ${nextEntry.courseCode} at ${nextEntry.timeLabel}$loc."
            }
            val nextCal = calendarEvents.firstOrNull { it.startMillis >= nowMillis }
            if (nextCal != null) {
                return "Your next calendar event is ${nextCal.title} (${nextCal.formattedStart()})."
            }
        }

        val openTasks = tasks.filter { !it.completed }
        if (dayEntries.isEmpty() && openTasks.isEmpty() && calendarEvents.isEmpty()) {
            return "Your schedule and task list are currently clear for $todayName."
        }

        return buildString {
            appendLine("Schedule summary for $todayName:")
            if (dayEntries.isNotEmpty()) {
                dayEntries.forEach {
                    val loc = if (it.venue.isNotBlank() && it.venue != "TBA") " • ${it.venue}" else ""
                    appendLine("- ${it.timeLabel}: ${it.courseCode}$loc")
                }
            } else {
                appendLine("- No recurring timetable blocks today.")
            }
            if (calendarEvents.isNotEmpty()) {
                appendLine("Upcoming Calendar events:")
                calendarEvents.take(4).forEach { appendLine("- ${it.title} (${it.formattedStart()})") }
            }
            if (openTasks.isNotEmpty()) {
                appendLine("Pending tasks & deadlines (${openTasks.size}):")
                openTasks.take(5).forEach { appendLine("- ${it.title} (${it.dueLabel})") }
            }
        }.trim()
    }

    fun parseStartMinutesOfDay(timeLabel: String): Int? {
        val raw = timeLabel.split("-", "–", "to").firstOrNull()?.trim() ?: return null
        val formats = listOf("h:mm a", "h a", "HH:mm", "H:mm")
        for (fmt in formats) {
            runCatching {
                val sdf = SimpleDateFormat(fmt, Locale.ENGLISH).apply { isLenient = true }
                val date = sdf.parse(raw.uppercase(Locale.ENGLISH))
                if (date != null) {
                    val c = Calendar.getInstance().apply { time = date }
                    return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
                }
            }
        }
        return null
    }

    private fun computeExpiryTimestampMillis(
        dayOfWeek: String,
        timeLabel: String,
        nowMillis: Long
    ): Long {
        val (startMs, defaultEndMs) = computeNextOccurrenceWindow(dayOfWeek, timeLabel, nowMillis)
        val endPart = timeLabel.split("-", "–", "to").getOrNull(1)?.trim()
        val endMin = endPart?.let { parseStartMinutesOfDay(it) }
        val baseEndMs = if (endMin != null) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = startMs
                set(Calendar.HOUR_OF_DAY, endMin / 60)
                set(Calendar.MINUTE, endMin % 60)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (cal.timeInMillis <= startMs) cal.add(Calendar.DAY_OF_YEAR, 1)
            cal.timeInMillis
        } else {
            defaultEndMs
        }
        return baseEndMs + 5 * 60_000L
    }

    private fun normalizeTimeLabel(raw: String): String {
        return raw.replace(Regex("\\s+"), " ")
            .replace("-", " - ")
            .replace(Regex("\\s+"), " ")
            .uppercase(Locale.ENGLISH)
            .trim()
    }

    private fun computeNextOccurrenceWindow(
        dayOfWeek: String,
        timeLabel: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<Long, Long> {
        val targetDay = when (dayOfWeek.lowercase().take(3)) {
            "sun" -> Calendar.SUNDAY
            "mon" -> Calendar.MONDAY
            "tue" -> Calendar.TUESDAY
            "wed" -> Calendar.WEDNESDAY
            "thu" -> Calendar.THURSDAY
            "fri" -> Calendar.FRIDAY
            "sat" -> Calendar.SATURDAY
            else -> Calendar.MONDAY
        }
        val startMin = parseStartMinutesOfDay(timeLabel) ?: (9 * 60)
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, startMin / 60)
            set(Calendar.MINUTE, startMin % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        var daysUntil = (targetDay - cal.get(Calendar.DAY_OF_WEEK) + 7) % 7
        // Allow same-day schedule if within 60 min after start (still ongoing), otherwise next week
        if (daysUntil == 0 && cal.timeInMillis + 60 * 60_000L < nowMillis) {
            daysUntil = 7
        }
        cal.add(Calendar.DAY_OF_YEAR, daysUntil)
        val start = cal.timeInMillis
        return start to (start + 60 * 60_000L)
    }

    private fun buildWeeklyRRule(dayOfWeek: String): String {
        val byDay = when (dayOfWeek.lowercase().take(3)) {
            "sun" -> "SU"
            "mon" -> "MO"
            "tue" -> "TU"
            "wed" -> "WE"
            "thu" -> "TH"
            "fri" -> "FR"
            "sat" -> "SA"
            else -> "MO"
        }
        return "FREQ=WEEKLY;BYDAY=$byDay"
    }

    @SuppressLint("MissingPermission")
    private fun findPrimaryCalendarId(context: Context): Long? {
        var cursor: android.database.Cursor? = null
        return try {
            cursor = context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL),
                "${CalendarContract.Calendars.VISIBLE} = 1",
                null,
                null
            )
            var fallbackId: Long? = null
            while (cursor != null && cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val level = cursor.getInt(1)
                if (level >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR) {
                    return id
                }
                if (fallbackId == null) fallbackId = id
            }
            fallbackId
        } catch (_: Exception) {
            null
        } finally {
            cursor?.close()
        }
    }
}
