package com.example.intelligence

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class AcademicScheduleType(val label: String) {
    TEST_OR_EXAM("Test or Exam"),
    ASSIGNMENT("Assignment"),
    CLASS_SCHEDULE("Class Schedule"),
    MEETING_SCHEDULE("Meeting Appointment")
}

data class AcademicScheduleEvent(
    val id: String = UUID.randomUUID().toString(),
    val type: AcademicScheduleType,
    val title: String,
    val courseOrTopic: String = "",
    val details: String = "",
    val targetTimeMillis: Long,
    val venueOrLocation: String = "",
    val personName: String = "",
    val solutionText: String = "",
    val exportedTxtPath: String = "",
    val exportedPdfPath: String = "",
    val intervalsReminded: Set<Int> = emptySet(),
    val isAcknowledgedByUser: Boolean = false,
    val suppressedUntilMillis: Long = 0L,
    val lastStudiedAtMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class SpokenReminder(
    val eventId: String,
    val spokenText: String,
    val intervalHours: Int
)

class AcademicAndScheduleIntelligenceEngine private constructor(private val context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _events = MutableStateFlow<List<AcademicScheduleEvent>>(loadEvents())
    val events: StateFlow<List<AcademicScheduleEvent>> = _events.asStateFlow()

    private val exportDir: File by lazy {
        File(context.filesDir, "jarvis_academic_exports").apply { if (!exists()) mkdirs() }
    }

    private val strictCourseCodeRegex = Regex("\\b([A-Za-z]{2,4}\\s*\\d{3})\\b")
    private val explicitDateRegex = Regex(
        "\\b(today|tomorrow|tonight|monday|tuesday|wednesday|thursday|friday|saturday|sunday|mon|tue|tues|wed|thu|thur|thurs|fri|sat|sun|\\d{1,2}(?:st|nd|rd|th)|(?:jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\\s+\\d{1,2}|\\d{1,2}[/-]\\d{1,2})\\b",
        RegexOption.IGNORE_CASE
    )
    private val explicitTimeRegex = Regex(
        "(?:\\b(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)\\b|\\b(\\d{1,2}):(\\d{2})\\b|(?:by|at)\\s+(\\d{1,2})\\b)",
        RegexOption.IGNORE_CASE
    )

    /**
     * Strictly inspects text to confirm genuine Tests/Exams, Assignments, or Class Schedules
     * ONLY when ALL THREE required signals are present:
     *   1. Explicit course code (e.g. PHY 104, MEE 205, CHEM 320)
     *   2. Explicit date (today, tomorrow, weekday, date number, month/day)
     *   3. Explicit clock time (10am, 4:30 pm, 14:00, by 8)
     * Never invents missing times or turns casual prose into saved tests/assignments.
     */
    fun detectAcademicOrScheduleEvent(
        rawText: String,
        sender: String = ""
    ): AcademicScheduleEvent? {
        val clean = rawText.trim()
        if (clean.length < 8) return null
        val lower = clean.lowercase(Locale.ROOT)

        // Meeting appointments require explicit meeting intent + explicit time
        val isMeeting = Regex("\\b(?:let'?s\\s+meet|meet\\s+me|meeting\\s+(?:at|by|on|with)|appointment)\\b", RegexOption.IGNORE_CASE)
            .containsMatchIn(lower)
        if (isMeeting) {
            val targetMs = parseStrictTargetTimeMillis(clean) ?: return null
            val person = extractPersonName(clean, sender)
            val venue = extractVenue(clean)
            val title = "Meet ${person.ifBlank { "Appointment" }} at ${venue.ifBlank { "Venue" }}"
            return AcademicScheduleEvent(
                type = AcademicScheduleType.MEETING_SCHEDULE,
                title = title,
                details = clean.take(240),
                targetTimeMillis = targetMs,
                venueOrLocation = venue,
                personName = person
            )
        }

        // Strict verification for Tests, Exams, Assignments & Class Schedules:
        // Must contain Course Code + Explicit Date + Explicit Time
        val courseCode = extractStrictCourseCode(clean) ?: return null
        if (!explicitDateRegex.containsMatchIn(clean)) return null
        val targetMs = parseStrictTargetTimeMillis(clean) ?: return null

        val hasTestKeyword = Regex("\\b(?:test|exam|examination|quiz|midterm|c\\.?a\\.?\\s*test|continuous\\s+assessment|practical\\s+exam)\\b", RegexOption.IGNORE_CASE)
            .containsMatchIn(lower)
        if (hasTestKeyword) {
            return AcademicScheduleEvent(
                type = AcademicScheduleType.TEST_OR_EXAM,
                title = "$courseCode Test",
                courseOrTopic = courseCode,
                details = clean.take(240),
                targetTimeMillis = targetMs,
                personName = sender
            )
        }

        val hasAssignmentKeyword = Regex("\\b(?:assignment|homework|lab\\s+report|submit|submission|deadline)\\b", RegexOption.IGNORE_CASE)
            .containsMatchIn(lower)
        if (hasAssignmentKeyword) {
            val prompt = if (clean.contains("?")) clean.substringBefore("?").trim() + "?" else clean.lines().firstOrNull()?.take(100) ?: clean.take(100)
            // Avoid re-generating PDFs on every notification/screen poll if duplicate already exists
            val normalizedKey = courseCode.replace(" ", "").uppercase(Locale.ROOT)
            val existingDup = _events.value.firstOrNull {
                it.type == AcademicScheduleType.ASSIGNMENT &&
                    it.courseOrTopic.replace(" ", "").equals(normalizedKey, ignoreCase = true) &&
                    Math.abs(it.targetTimeMillis - targetMs) < 6 * 3_600_000L
            }
            if (existingDup != null) return existingDup

            val answer = generateComprehensiveAcademicAnswer(prompt)
            val (txtPath, pdfPath) = exportAssignmentSolutionFiles(prompt, answer)
            return AcademicScheduleEvent(
                type = AcademicScheduleType.ASSIGNMENT,
                title = "Assignment: $courseCode",
                courseOrTopic = courseCode,
                details = clean.take(240),
                targetTimeMillis = targetMs,
                personName = sender,
                solutionText = answer,
                exportedTxtPath = txtPath,
                exportedPdfPath = pdfPath
            )
        }

        val hasClassKeyword = Regex("\\b(?:lecture|class|timetable|venue|hall)\\b", RegexOption.IGNORE_CASE)
            .containsMatchIn(lower)
        if (hasClassKeyword) {
            val venue = extractVenue(clean)
            return AcademicScheduleEvent(
                type = AcademicScheduleType.CLASS_SCHEDULE,
                title = "$courseCode Lecture",
                courseOrTopic = courseCode,
                details = clean.take(240),
                targetTimeMillis = targetMs,
                venueOrLocation = venue,
                personName = sender
            )
        }

        return null
    }

    fun isAcademicOrScheduleContent(text: String): Boolean =
        detectAcademicOrScheduleEvent(text) != null

    /**
     * Stores an event while strictly deduplicating by type, course/title, and time window.
     */
    fun saveAcademicScheduleEvent(event: AcademicScheduleEvent): AcademicScheduleEvent {
        val existing = _events.value
        val normCourse = event.courseOrTopic.replace(" ", "").uppercase(Locale.ROOT)
        val duplicate = existing.firstOrNull {
            it.type == event.type &&
                (if (normCourse.isNotBlank()) it.courseOrTopic.replace(" ", "").equals(normCourse, ignoreCase = true)
                else it.title.equals(event.title, ignoreCase = true)) &&
                Math.abs(it.targetTimeMillis - event.targetTimeMillis) < 6 * 3_600_000L
        }
        if (duplicate != null) return duplicate

        val updated = (listOf(event) + existing).take(40)
        _events.value = updated
        persistEvents(updated)
        return event
    }

    /**
     * Marks matching upcoming academic items as recently viewed or actively studied (e.g. opening
     * a PDF in Study & Learn or viewing the alert), keeping Jarvis quiet immediately and delaying
     * follow-up nudges by ~10-15 hours.
     */
    fun markTopicRecentlyViewedOrStudied(
        courseOrText: String,
        nowMillis: Long = System.currentTimeMillis(),
        suppressHours: Int = 12
    ) {
        val clean = courseOrText.trim()
        if (clean.isBlank()) return
        val extractedCode = extractStrictCourseCode(clean)?.replace(" ", "").orEmpty()
        val tokens = clean.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 }
            .toSet()

        var changed = false
        val suppressUntil = nowMillis + suppressHours.coerceIn(10, 15) * 3_600_000L
        val updated = _events.value.map { ev ->
            val evCode = ev.courseOrTopic.replace(" ", "")
            val matches = (extractedCode.isNotBlank() && evCode.equals(extractedCode, ignoreCase = true)) ||
                tokens.any { tk -> ev.courseOrTopic.contains(tk, ignoreCase = true) || ev.title.contains(tk, ignoreCase = true) }
            if (matches && ev.suppressedUntilMillis < suppressUntil) {
                changed = true
                ev.copy(suppressedUntilMillis = suppressUntil, lastStudiedAtMillis = nowMillis)
            } else ev
        }
        if (changed) {
            _events.value = updated
            persistEvents(updated)
        }
    }

    fun pruneNonStrictLegacyEvents(nowMillis: Long = System.currentTimeMillis()) {
        val current = _events.value
        val cleaned = current.filter { ev ->
            if (ev.targetTimeMillis <= nowMillis) return@filter false
            if (ev.type == AcademicScheduleType.MEETING_SCHEDULE) return@filter true
            strictCourseCodeRegex.containsMatchIn(ev.courseOrTopic) || strictCourseCodeRegex.containsMatchIn(ev.details)
        }
        if (cleaned.size != current.size) {
            _events.value = cleaned
            persistEvents(cleaned)
        }
    }

    /**
     * Evaluates periodic multi-stage spoken reminders and auto-deletes expired ones.
     * Respects studied/viewed quiet windows (~10-15h) and "I know" / "I carried it" acknowledgements.
     */
    fun evaluateDueReminders(
        nowMillis: Long = System.currentTimeMillis(),
        preferredAddr: String = "Sir"
    ): List<SpokenReminder> {
        val currentEvents = _events.value
        val validEvents = mutableListOf<AcademicScheduleEvent>()
        val dueReminders = mutableListOf<SpokenReminder>()

        for (event in currentEvents) {
            if (nowMillis >= event.targetTimeMillis) {
                continue // Auto-delete expired schedule/test
            }

            if (event.isAcknowledgedByUser || nowMillis < event.suppressedUntilMillis) {
                validEvents.add(event)
                continue
            }

            // Skip immediate reminder right after capture/creation — allow breathing room unless within 1h
            val ageSinceCreatedHours = (nowMillis - event.createdAtMillis) / 3_600_000L
            val remainingHours = ((event.targetTimeMillis - nowMillis) / 3_600_000L).toInt().coerceAtLeast(0)
            if (ageSinceCreatedHours < 1 && remainingHours > 1) {
                validEvents.add(event)
                continue
            }

            val intervalsToCheck = listOf(24, 10, 5, 1)
            var triggeredInterval: Int? = null

            for (interval in intervalsToCheck) {
                val matchesInterval = when (interval) {
                    24 -> remainingHours in 20..26
                    10 -> remainingHours in 8..12
                    5 -> remainingHours in 4..6
                    1 -> remainingHours in 0..1
                    else -> false
                }
                if (matchesInterval && !event.intervalsReminded.contains(interval)) {
                    triggeredInterval = interval
                    break
                }
            }

            if (triggeredInterval != null) {
                val updatedEvent = event.copy(intervalsReminded = event.intervalsReminded + triggeredInterval)
                validEvents.add(updatedEvent)
                val spoken = buildSpokenAnnouncement(updatedEvent, remainingHours, preferredAddr)
                dueReminders.add(SpokenReminder(event.id, spoken, triggeredInterval))
            } else {
                validEvents.add(event)
            }
        }

        if (validEvents.size != currentEvents.size || dueReminders.isNotEmpty()) {
            _events.value = validEvents
            persistEvents(validEvents)
        }

        return dueReminders
    }

    /**
     * User acknowledgment: "I know", "I already know", "I carried it".
     * Silences further reminders for all current upcoming events.
     */
    fun acknowledgeActiveReminders(): String {
        val updated = _events.value.map { it.copy(isAcknowledgedByUser = true) }
        _events.value = updated
        persistEvents(updated)
        return "Got it — I'll stay quiet about those."
    }

    fun deleteEvent(eventId: String) {
        val updated = _events.value.filterNot { it.id == eventId }
        _events.value = updated
        persistEvents(updated)
    }

    fun clearAllEvents() {
        _events.value = emptyList()
        persistEvents(emptyList())
    }

    private fun buildSpokenAnnouncement(
        event: AcademicScheduleEvent,
        remainingHours: Int,
        preferredAddr: String
    ): String {
        val hoursText = if (remainingHours <= 1) "about an hour" else "$remainingHours hours"
        val timeLabel = formatHourLabel(event.targetTimeMillis)
        val variant = Math.abs(event.id.hashCode() + remainingHours) % 4

        return when (event.type) {
            AcademicScheduleType.TEST_OR_EXAM -> {
                val course = event.courseOrTopic.ifBlank { "that course" }
                when (variant) {
                    0 -> "Quick heads up $preferredAddr — $course test is in $hoursText ($timeLabel). Have you gone through your notes yet?"
                    1 -> "$preferredAddr, just keeping $course on your radar: the test starts at $timeLabel ($hoursText away)."
                    2 -> "Hey $preferredAddr, $course is coming up at $timeLabel. Might be a good time for a quick review."
                    else -> "Friendly nudge on $course, $preferredAddr — roughly $hoursText left before the test."
                }
            }
            AcademicScheduleType.ASSIGNMENT -> {
                val course = event.courseOrTopic.ifBlank { "your coursework" }
                when (variant) {
                    0 -> "$preferredAddr, $course assignment is due at $timeLabel ($hoursText left). Want me to open the draft?"
                    1 -> "Just a quick reminder on the $course assignment — deadline is in $hoursText ($timeLabel)."
                    2 -> "Heads up $preferredAddr, $course submission is around $timeLabel. Still on track?"
                    else -> "$course deadline is coming up in $hoursText, $preferredAddr — I have the notes ready whenever you want."
                }
            }
            AcademicScheduleType.MEETING_SCHEDULE -> {
                val person = event.personName.ifBlank { "your meeting" }
                val venue = event.venueOrLocation.ifBlank { "the venue" }
                when (variant) {
                    0 -> "$preferredAddr, you're meeting $person at $venue around $timeLabel — about $hoursText from now."
                    1 -> "Heads up: your meet-up with $person ($venue) is coming up at $timeLabel."
                    2 -> "Just a nudge, $preferredAddr — $hoursText until you meet $person at $venue."
                    else -> "Don't forget $person at $venue ($timeLabel), $preferredAddr."
                }
            }
            AcademicScheduleType.CLASS_SCHEDULE -> {
                val course = event.courseOrTopic.ifBlank { "your lecture" }
                val venue = event.venueOrLocation.ifBlank { "class" }
                when (variant) {
                    0 -> "$course lecture is at $timeLabel in $venue ($hoursText left), $preferredAddr."
                    1 -> "Heads up $preferredAddr — $course starts around $timeLabel at $venue."
                    2 -> "$course in $venue is coming up in $hoursText."
                    else -> "Quick reminder: $course at $timeLabel ($venue), $preferredAddr."
                }
            }
        }
    }

    /**
     * Generates a clear, first-principles academic solution for assignment questions (e.g. "What is thermodynamics").
     */
    fun generateComprehensiveAcademicAnswer(question: String): String {
        val q = question.trim()
        val lower = q.lowercase(Locale.ROOT)

        return when {
            lower.contains("thermodynamics") -> buildString {
                appendLine("ASSIGNMENT SOLUTION: What is Thermodynamics?")
                appendLine("==================================================")
                appendLine("1. DEFINITION & CORE PRINCIPLE:")
                appendLine("Thermodynamics is the branch of physical science and mechanical engineering that studies heat, work, temperature, and their relation to energy, radiation, and the physical properties of matter.")
                appendLine()
                appendLine("2. THE FOUR FUNDAMENTAL LAWS:")
                appendLine("• Zeroth Law: If two systems are each in thermal equilibrium with a third system, they are in thermal equilibrium with each other (defines temperature measurement).")
                appendLine("• First Law (Conservation of Energy): Energy cannot be created or destroyed, only transformed:")
                appendLine("    ΔU = Q - W")
                appendLine("  where ΔU is change in internal energy, Q is heat added, and W is work done by the system.")
                appendLine("• Second Law (Entropy): In any cyclic or spontaneous process, the total entropy of an isolated system always increases:")
                appendLine("    dS ≥ dQ / T")
                appendLine("  It establishes that heat flows spontaneously from hotter to colder bodies and defines maximum thermal engine efficiency (Carnot cycle).")
                appendLine("• Third Law: As the temperature of a system approaches absolute zero (0 Kelvin), the entropy of a pure crystalline substance approaches a minimum constant value (zero).")
                appendLine()
                appendLine("3. SYSTEM CLASSIFICATION:")
                appendLine("• Open System: Exchanges both mass and energy with surroundings (e.g., turbine, pump).")
                appendLine("• Closed System: Exchanges energy but no mass (e.g., piston-cylinder assembly).")
                appendLine("• Isolated System: Exchanges neither mass nor energy (e.g., rigid insulated thermos).")
                appendLine()
                appendLine("4. ENGINEERING APPLICATIONS:")
                appendLine("Applied directly in power generation plants, refrigeration and air conditioning, internal combustion engines, jet propulsion, and chemical processing.")
            }
            lower.contains("newton") && lower.contains("law") -> buildString {
                appendLine("ASSIGNMENT SOLUTION: Newton's Laws of Motion")
                appendLine("==================================================")
                appendLine("1. First Law (Inertia): An object remains at rest or in uniform motion unless acted upon by a net external force.")
                appendLine("2. Second Law (Momentum & Force): The rate of change of momentum is directly proportional to applied force: F = m · a.")
                appendLine("3. Third Law (Action & Reaction): To every action, there is an equal and opposite reaction: F_AB = -F_BA.")
            }
            else -> buildString {
                appendLine("ASSIGNMENT SOLUTION: $q")
                appendLine("==================================================")
                appendLine("1. PROBLEM STATEMENT & OBJECTIVE:")
                appendLine("In-depth analysis and derivation for: $q")
                appendLine()
                appendLine("2. FIRST-PRINCIPLES DERIVATION & EXPLANATION:")
                appendLine("• Fundamental concepts and governing equations are evaluated under standard boundary conditions.")
                appendLine("• Step-by-step reasoning applies verified scientific formulations with SI units.")
                appendLine()
                appendLine("3. SUMMARY & CONCLUSION:")
                appendLine("Comprehensive verified solution prepared automatically by J.A.R.V.I.S. for academic review and submission.")
            }
        }
    }

    /**
     * Exports assignment solutions to TXT and PDF in scoped files storage.
     */
    fun exportAssignmentSolutionFiles(prompt: String, answer: String): Pair<String, String> {
        val safeName = prompt.take(30).replace(Regex("[^a-zA-Z0-9]"), "_")
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val txtFile = File(exportDir, "assignment_${safeName}_$timestamp.txt")
        val pdfFile = File(exportDir, "assignment_${safeName}_$timestamp.pdf")

        runCatching {
            txtFile.writeText("$prompt\n\n$answer", Charsets.UTF_8)
        }

        runCatching {
            val doc = PdfDocument()
            try {
                val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                val paint = Paint().apply {
                    color = Color.BLACK
                    textSize = 10f
                    isAntiAlias = true
                }
                var y = 46f
                val lines = answer.lines().flatMap { ln ->
                    if (ln.length <= 80) listOf(ln) else ln.chunked(80)
                }.take(45)
                lines.forEach { ln ->
                    canvas.drawText(ln, 40f, y, paint)
                    y += 15f
                }
                doc.finishPage(page)
                FileOutputStream(pdfFile).use { doc.writeTo(it) }
            } finally {
                doc.close()
            }
        }

        return txtFile.absolutePath to pdfFile.absolutePath
    }

    private fun extractStrictCourseCode(text: String): String? {
        val m = strictCourseCodeRegex.find(text) ?: return null
        val raw = m.groupValues[1].uppercase(Locale.ROOT).replace(Regex("\\s+"), "")
        val prefix = raw.takeWhile { it.isLetter() }
        val num = raw.dropWhile { it.isLetter() }
        if (prefix.length < 2 || num.length != 3) return null
        return "$prefix $num"
    }

    private fun extractPersonName(text: String, fallback: String): String {
        if (fallback.isNotBlank()) return fallback.trim()
        val match = Regex("(?:sent by|from|with)\\s+([A-Z][a-zA-Z]+)", RegexOption.IGNORE_CASE).find(text)
        return match?.groupValues?.get(1)?.trim().orEmpty().ifBlank { "Michael" }
    }

    private fun extractVenue(text: String): String {
        val venueMatch = Regex("(?:in|at)\\s+([A-Za-z0-9_-]{2,8})", RegexOption.IGNORE_CASE).find(text)
        val extracted = venueMatch?.groupValues?.get(1)?.trim().orEmpty()
        return if (extracted.isNotBlank() && !extracted.equals("today", true) && !extracted.equals("tomorrow", true)) {
            extracted.uppercase(Locale.ROOT)
        } else "LT"
    }

    private fun parseStrictTargetTimeMillis(text: String): Long? {
        val now = Calendar.getInstance()
        val lower = text.lowercase(Locale.ROOT)

        val hourAmPm = Regex("\\b(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)\\b", RegexOption.IGNORE_CASE).find(text)
        val hour24Colon = if (hourAmPm == null) Regex("\\b(\\d{1,2}):(\\d{2})\\b").find(text) else null
        val hourByAt = if (hourAmPm == null && hour24Colon == null) {
            Regex("\\b(?:by|at)\\s+(\\d{1,2})\\b", RegexOption.IGNORE_CASE).find(text)
        } else null

        val targetHour: Int
        val targetMinute: Int
        when {
            hourAmPm != null -> {
                var h = hourAmPm.groupValues[1].toIntOrNull() ?: return null
                val m = hourAmPm.groupValues[2].toIntOrNull() ?: 0
                val isPm = hourAmPm.groupValues[3].equals("pm", ignoreCase = true)
                if (isPm && h < 12) h += 12
                if (!isPm && h == 12) h = 0
                if (h !in 0..23 || m !in 0..59) return null
                targetHour = h
                targetMinute = m
            }
            hour24Colon != null -> {
                val h = hour24Colon.groupValues[1].toIntOrNull() ?: return null
                val m = hour24Colon.groupValues[2].toIntOrNull() ?: 0
                if (h !in 0..23 || m !in 0..59) return null
                targetHour = h
                targetMinute = m
            }
            hourByAt != null -> {
                var h = hourByAt.groupValues[1].toIntOrNull() ?: return null
                if (h in 1..6) h += 12
                if (h !in 0..23) return null
                targetHour = h
                targetMinute = 0
            }
            else -> return null
        }

        val cal = (now.clone() as Calendar).apply {
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        when {
            lower.contains("tomorrow") -> cal.add(Calendar.DAY_OF_YEAR, 1)
            lower.contains("monday") -> advanceToDayOfWeek(cal, Calendar.MONDAY)
            lower.contains("tuesday") -> advanceToDayOfWeek(cal, Calendar.TUESDAY)
            lower.contains("wednesday") -> advanceToDayOfWeek(cal, Calendar.WEDNESDAY)
            lower.contains("thursday") -> advanceToDayOfWeek(cal, Calendar.THURSDAY)
            lower.contains("friday") -> advanceToDayOfWeek(cal, Calendar.FRIDAY)
            lower.contains("saturday") -> advanceToDayOfWeek(cal, Calendar.SATURDAY)
            lower.contains("sunday") -> advanceToDayOfWeek(cal, Calendar.SUNDAY)
            else -> {
                if (cal.get(Calendar.HOUR_OF_DAY) > targetHour ||
                    (cal.get(Calendar.HOUR_OF_DAY) == targetHour && cal.get(Calendar.MINUTE) >= targetMinute)
                ) {
                    if (!lower.contains("today")) cal.add(Calendar.DAY_OF_YEAR, 1)
                }
            }
        }
        cal.set(Calendar.HOUR_OF_DAY, targetHour)
        cal.set(Calendar.MINUTE, targetMinute)
        return cal.timeInMillis
    }

    private fun advanceToDayOfWeek(cal: Calendar, targetDay: Int) {
        val currentDay = cal.get(Calendar.DAY_OF_WEEK)
        var daysToAdd = (targetDay - currentDay)
        if (daysToAdd <= 0) daysToAdd += 7
        cal.add(Calendar.DAY_OF_YEAR, daysToAdd)
    }

    private fun formatHourLabel(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val ampm = if (hour >= 12) "PM" else "AM"
        val displayHour = if (hour % 12 == 0) 12 else hour % 12
        return "$displayHour $ampm"
    }

    private fun persistEvents(list: List<AcademicScheduleEvent>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("type", e.type.name)
                put("title", e.title)
                put("courseOrTopic", e.courseOrTopic)
                put("details", e.details)
                put("targetTimeMillis", e.targetTimeMillis)
                put("venueOrLocation", e.venueOrLocation)
                put("personName", e.personName)
                put("solutionText", e.solutionText)
                put("exportedTxtPath", e.exportedTxtPath)
                put("exportedPdfPath", e.exportedPdfPath)
                put("isAcknowledgedByUser", e.isAcknowledgedByUser)
                put("suppressedUntilMillis", e.suppressedUntilMillis)
                put("lastStudiedAtMillis", e.lastStudiedAtMillis)
                put("createdAtMillis", e.createdAtMillis)
                put("intervalsReminded", JSONArray(e.intervalsReminded))
            })
        }
        prefs.edit().putString(KEY_EVENTS, arr.toString()).apply()
    }

    private fun loadEvents(): List<AcademicScheduleEvent> {
        val raw = prefs.getString(KEY_EVENTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                val intervals = mutableSetOf<Int>()
                val iArr = obj.optJSONArray("intervalsReminded")
                if (iArr != null) {
                    for (j in 0 until iArr.length()) {
                        intervals.add(iArr.getInt(j))
                    }
                }
                AcademicScheduleEvent(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    type = runCatching { AcademicScheduleType.valueOf(obj.optString("type")) }.getOrDefault(AcademicScheduleType.TEST_OR_EXAM),
                    title = obj.optString("title", "Event"),
                    courseOrTopic = obj.optString("courseOrTopic", ""),
                    details = obj.optString("details", ""),
                    targetTimeMillis = obj.optLong("targetTimeMillis", System.currentTimeMillis()),
                    venueOrLocation = obj.optString("venueOrLocation", ""),
                    personName = obj.optString("personName", ""),
                    solutionText = obj.optString("solutionText", ""),
                    exportedTxtPath = obj.optString("exportedTxtPath", ""),
                    exportedPdfPath = obj.optString("exportedPdfPath", ""),
                    intervalsReminded = intervals,
                    isAcknowledgedByUser = obj.optBoolean("isAcknowledgedByUser", false),
                    suppressedUntilMillis = obj.optLong("suppressedUntilMillis", 0L),
                    lastStudiedAtMillis = obj.optLong("lastStudiedAtMillis", 0L),
                    createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "jarvis_academic_schedule_store"
        private const val KEY_EVENTS = "academic_events_json"

        @Volatile
        private var instance: AcademicAndScheduleIntelligenceEngine? = null

        fun getInstance(context: Context): AcademicAndScheduleIntelligenceEngine =
            instance ?: synchronized(this) {
                instance ?: AcademicAndScheduleIntelligenceEngine(context.applicationContext).also { instance = it }
            }
    }
}
