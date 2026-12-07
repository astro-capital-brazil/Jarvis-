package com.example.intelligence

import com.example.data.JarvisMathEngine
import com.example.model.ExamResultItem
import com.example.model.ExpenseItem
import com.example.model.HealthSleepLog
import com.example.model.InboxNotification
import com.example.model.TaskItem
import com.example.model.TimetableEntry
import com.example.model.UserProfileMemory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

/**
 * Capability 3: Proactive Academic Intelligence.
 * Detects assignments/announcements from screen, audio, or notifications, extracts course code,
 * questions, and deadlines, verifies calculations using JarvisMathEngine, adapts explanations
 * to the user's academic level, saves without duplicates, and prepares a task/reminder.
 */
data class AcademicAssignmentRecord(
    val id: String = UUID.randomUUID().toString(),
    val signature: String,
    val courseCode: String,
    val title: String,
    val deadlineLabel: String,
    val questions: List<String>,
    val verifiedSolutionNotes: String,
    val academicLevelNote: String,
    val sourceChannel: String,
    val solved: Boolean = false,
    val detectedAtMillis: Long = System.currentTimeMillis()
)

class ProactiveAcademicEngine {

    private val _assignments = MutableStateFlow<List<AcademicAssignmentRecord>>(emptyList())
    val assignments: StateFlow<List<AcademicAssignmentRecord>> = _assignments.asStateFlow()

    fun detectAndPrepare(
        rawText: String,
        sourceChannel: String,
        userProfile: UserProfileMemory?
    ): AcademicAssignmentRecord? {
        val clean = rawText.trim()
        if (clean.length < 15) return null
        val lower = clean.lowercase(Locale.ROOT)
        val hasAcademicCue = lower.contains("assignment") ||
            lower.contains("homework") ||
            lower.contains("submit") ||
            lower.contains("test ") ||
            lower.contains("quiz") ||
            lower.contains("exam") ||
            lower.contains("deadline") ||
            lower.contains("solve ")
        val courseMatch = Regex("\\b([A-Z]{2,4}\\s?\\d{3})\\b").find(clean.uppercase(Locale.ROOT))
        if (!hasAcademicCue && courseMatch == null) return null

        val course = courseMatch?.groupValues?.get(1)?.replace(Regex("\\s+"), " ") ?: "MEE / Academic"
        val deadline = extractDeadlineLabel(clean)
        val questions = extractQuestions(clean)
        val sig = "${course.uppercase()}:${questions.firstOrNull().orEmpty().take(50).lowercase()}:$deadline"

        if (_assignments.value.any { it.signature == sig }) {
            return null // Duplicate prevented
        }

        val levelNote = userProfile?.let {
            "${it.school} • ${it.courses}".take(100)
        } ?: "200L Mechanical Engineering"

        val mathEvaluations = questions.mapNotNull { q ->
            JarvisMathEngine.evaluateQuery(q)?.let { res ->
                "${res.title}: ${res.formulaUsed} -> ${res.outputValue}"
            }
        }
        val solutionNotes = if (mathEvaluations.isNotEmpty()) {
            "Verified Engineering Calc:\n" + mathEvaluations.joinToString("\n")
        } else {
            "Captured for guided solving ($levelNote). Ask 'Solve $course assignment' for full worked solution."
        }

        val titleText = "$course Assignment (${questions.size} item${if (questions.size == 1) "" else "s"})"
        val record = AcademicAssignmentRecord(
            signature = sig,
            courseCode = course,
            title = titleText,
            deadlineLabel = deadline,
            questions = questions,
            verifiedSolutionNotes = solutionNotes,
            academicLevelNote = levelNote,
            sourceChannel = sourceChannel,
            solved = mathEvaluations.isNotEmpty()
        )
        _assignments.value = (listOf(record) + _assignments.value).take(25)
        return record
    }

    fun markSolved(id: String, solutionSummary: String) {
        _assignments.value = _assignments.value.map { item ->
            if (item.id == id) item.copy(solved = true, verifiedSolutionNotes = solutionSummary.take(1500))
            else item
        }
    }

    private fun extractDeadlineLabel(text: String): String {
        val m = Regex(
            "(?:due|submit(?:ted)?\\s+(?:on|by|before)|deadline[:\\s]*)\\s*([A-Za-z0-9,:\\s/\\-]{3,32})",
            RegexOption.IGNORE_CASE
        ).find(text)
        return m?.groupValues?.getOrNull(1)?.trim()?.take(36) ?: "Review Today"
    }

    private fun extractQuestions(text: String): List<String> {
        val lines = text.lines()
            .map { it.trim() }
            .filter { it.length >= 10 }
        val numbered = lines.filter {
            Regex("^(?:(?:q\\d+|question\\s*\\d+|solve|calculate|derive|find|explain)\\b|\\d+[.)]\\s+)", RegexOption.IGNORE_CASE)
                .containsMatchIn(it)
        }
        return (if (numbered.isNotEmpty()) numbered else lines).distinct().take(6)
    }
}

/**
 * Capability 5: Proactive Personal Intelligence.
 * Evaluates unanswered messages, urgent notifications, due tasks, and upcoming timetable
 * without spamming the user (deduplicates signatures and respects dismiss/cooldowns).
 */
enum class AlertUrgency {
    CRITICAL,
    HIGH,
    NORMAL
}

data class ProactiveAlertItem(
    val id: String = UUID.randomUUID().toString(),
    val signature: String,
    val title: String,
    val detail: String,
    val urgency: AlertUrgency,
    val suggestedAction: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

class ProactivePersonalEngine {

    private val _alerts = MutableStateFlow<List<ProactiveAlertItem>>(emptyList())
    val alerts: StateFlow<List<ProactiveAlertItem>> = _alerts.asStateFlow()

    private val suppressedSignatures = mutableSetOf<String>()

    fun evaluatePersonalSignals(
        notifications: List<InboxNotification>,
        tasks: List<TaskItem>,
        timetable: List<TimetableEntry>,
        assignments: List<AcademicAssignmentRecord>,
        batteryPercent: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ProactiveAlertItem> {
        val fresh = mutableListOf<ProactiveAlertItem>()

        // 1. Unanswered important messages (exclude already dismissed signatures)
        val unreadImportant = notifications.filter { it.unread }
            .sortedByDescending { scoreMessageUrgency(it) }
        unreadImportant.take(3).forEach { msg ->
            val urgentScore = scoreMessageUrgency(msg)
            if (urgentScore >= 1) {
                val sig = "msg:${msg.appName}:${msg.senderName}:${msg.body.take(30)}"
                if (sig !in suppressedSignatures) {
                    fresh.add(
                        ProactiveAlertItem(
                            signature = sig,
                            title = "Unanswered ${msg.appName}: ${msg.senderName}",
                            detail = msg.body.take(120),
                            urgency = if (urgentScore >= 3) AlertUrgency.HIGH else AlertUrgency.NORMAL,
                            suggestedAction = "Draft reply to ${msg.senderName}",
                            timestampMillis = nowMillis
                        )
                    )
                }
            }
        }

        // 2. Unsolved captured assignments with deadlines
        assignments.filter { !it.solved }.take(2).forEach { hw ->
            val sig = "hw:${hw.signature}"
            if (sig !in suppressedSignatures) {
                fresh.add(
                    ProactiveAlertItem(
                        signature = sig,
                        title = "Pending ${hw.courseCode} Assignment",
                        detail = "Deadline: ${hw.deadlineLabel} • ${hw.questions.firstOrNull()?.take(80) ?: hw.title}",
                        urgency = AlertUrgency.HIGH,
                        suggestedAction = "Solve ${hw.courseCode}",
                        timestampMillis = nowMillis
                    )
                )
            }
        }

        // 3. Open tasks due soon / exam cues
        val dueTasks = tasks.filter { !it.completed }.filter {
            val l = "${it.title} ${it.dueLabel}".lowercase(Locale.ROOT)
            l.contains("today") || l.contains("urgent") || l.contains("submit") || l.contains("exam") || l.contains("due")
        }
        dueTasks.take(2).forEach { t ->
            val sig = "task:${t.id}:${t.dueLabel}"
            if (sig !in suppressedSignatures) {
                fresh.add(
                    ProactiveAlertItem(
                        signature = sig,
                        title = "Deadline Reminder: ${t.title}",
                        detail = "Due: ${t.dueLabel}",
                        urgency = AlertUrgency.HIGH,
                        suggestedAction = "Review or Complete",
                        timestampMillis = nowMillis
                    )
                )
            }
        }

        // 4. Upcoming class when timetable is populated
        timetable.firstOrNull()?.let { cls ->
            val sig = "class:${cls.courseCode}:${cls.dayOfWeek}:${cls.timeLabel}"
            if (sig !in suppressedSignatures && fresh.size < 4) {
                fresh.add(
                    ProactiveAlertItem(
                        signature = sig,
                        title = "Class Focus: ${cls.courseCode} (${cls.dayOfWeek} ${cls.timeLabel})",
                        detail = "Venue: ${cls.venue.ifBlank { "MAU Campus" }} • Auto-Silent ready",
                        urgency = AlertUrgency.NORMAL,
                        suggestedAction = "Open Study Materials",
                        timestampMillis = nowMillis
                    )
                )
            }
        }

        // 5. Critical low battery alert
        if (batteryPercent <= 15) {
            val sig = "bat:$batteryPercent"
            if (sig !in suppressedSignatures) {
                fresh.add(
                    ProactiveAlertItem(
                        signature = sig,
                        title = "Low Power Warning ($batteryPercent%)",
                        detail = "Consider enabling Battery Saver or closing idle radios.",
                        urgency = AlertUrgency.CRITICAL,
                        suggestedAction = "Enable Battery Saver",
                        timestampMillis = nowMillis
                    )
                )
            }
        }

        val deduped = fresh.distinctBy { it.signature }.take(6)
        _alerts.value = deduped
        return deduped
    }

    fun dismissAlert(signature: String) {
        suppressedSignatures.add(signature)
        _alerts.value = _alerts.value.filterNot { it.signature == signature }
    }

    private fun scoreMessageUrgency(n: InboxNotification): Int {
        val lower = "${n.senderName} ${n.body}".lowercase(Locale.ROOT)
        var score = 1
        if (listOf("urgent", "asap", "call me", "deadline", "submit", "exam", "test", "class").any { lower.contains(it) }) {
            score += 2
        }
        if (n.appName.contains("gmail", true) || n.appName.contains("whatsapp", true)) {
            score += 1
        }
        return score
    }
}

/**
 * Capability 6 & System #3: Predictive Engine.
 * Analyzes real observed trends (study scores, budget burn rate, task overload, sleep recovery,
 * and network/brain health) to forecast likely outcomes and recommend preventive actions,
 * ALWAYS accompanied by evidence and explicit uncertainty caveats (never stated as guaranteed fact).
 */
data class PredictionInsight(
    val id: String = UUID.randomUUID().toString(),
    val domain: String,
    val forecastHeadline: String,
    val likelihoodPercent: Int,
    val evidence: List<String>,
    val uncertaintyCaveat: String,
    val recommendedPreventiveAction: String,
    val generatedAtMillis: Long = System.currentTimeMillis()
)

class PredictiveEngine {

    private val _insights = MutableStateFlow<List<PredictionInsight>>(emptyList())
    val insights: StateFlow<List<PredictionInsight>> = _insights.asStateFlow()

    fun generatePredictions(
        tasks: List<TaskItem>,
        expenses: List<ExpenseItem>,
        monthlyBudgetNaira: Double,
        examResults: List<ExamResultItem>,
        sleepLogs: List<HealthSleepLog>,
        slowServicesCount: Int = 0
    ): List<PredictionInsight> {
        val out = mutableListOf<PredictionInsight>()

        // 1. Academic performance / weak course trend
        if (examResults.isNotEmpty()) {
            val recent = examResults.take(5)
            val avg = recent.map { it.percent }.average()
            val weakest = recent.minByOrNull { it.percent }
            if (avg < 65.0 || (weakest != null && weakest.percent < 60)) {
                val targetCourse = weakest?.courseCode ?: "recent coursework"
                out.add(
                    PredictionInsight(
                        domain = "Academic Readiness",
                        forecastHeadline = "Likely score pressure in $targetCourse without targeted revision (est. ~${avg.toInt()}% trajectory).",
                        likelihoodPercent = 72,
                        evidence = listOf(
                            "${recent.size} recorded assessment(s), average ${avg.toInt()}%",
                            "Lowest score: ${weakest?.courseCode} (${weakest?.percent}%)"
                        ),
                        uncertaintyCaveat = "Uncertainty: Forecast assumes exam difficulty matches recent practice items and does not reflect unlogged offline studying.",
                        recommendedPreventiveAction = "Start a focused 20-minute Socratic Study + Theory CBT drill on $targetCourse."
                    )
                )
            }
        }

        // 2. Budget & Naira burn-rate prediction
        if (expenses.isNotEmpty() && monthlyBudgetNaira > 0) {
            val totalSpent = expenses.sumOf { it.amount }
            val ratio = totalSpent / monthlyBudgetNaira
            if (ratio >= 0.70) {
                val pct = (ratio * 100).toInt()
                out.add(
                    PredictionInsight(
                        domain = "Finance",
                        forecastHeadline = "Budget overrun risk: $pct% of monthly ₦${monthlyBudgetNaira.toInt()} budget is already used.",
                        likelihoodPercent = if (ratio >= 0.9) 85 else 68,
                        evidence = listOf(
                            "₦${totalSpent.toInt()} logged across ${expenses.size} transaction(s)",
                            "Top category: ${expenses.groupBy { it.category }.maxByOrNull { it.value.sumOf { e -> e.amount } }?.key ?: "General"}"
                        ),
                        uncertaintyCaveat = "Uncertainty: Assumes upcoming daily spending matches earlier logged days and excludes cash/untracked transfers.",
                        recommendedPreventiveAction = "Cap discretionary transfers this week or adjust monthly budget inside Dashboard > Money."
                    )
                )
            }
        }

        // 3. Task backlog / deadline slip risk
        val openTasks = tasks.filter { !it.completed }
        if (openTasks.size >= 4) {
            out.add(
                PredictionInsight(
                    domain = "Workload & Deadlines",
                    forecastHeadline = "Potential schedule bottleneck with ${openTasks.size} concurrent open tasks.",
                    likelihoodPercent = 65,
                    evidence = listOf(
                        "${openTasks.size} pending task(s) in queue",
                        "Examples: ${openTasks.take(2).joinToString { it.title }}"
                    ),
                    uncertaintyCaveat = "Uncertainty: Actual completion speed depends on task complexity and external class schedule changes.",
                    recommendedPreventiveAction = "Promote critical deadlines into Mission Control and defer low-priority items."
                )
            )
        }

        // 4. Sleep fatigue correlation
        val recentSleep = sleepLogs.take(3)
        if (recentSleep.isNotEmpty() && recentSleep.map { it.durationHours }.average() < 6.0) {
            val avgHrs = String.format(Locale.US, "%.1f", recentSleep.map { it.durationHours }.average())
            out.add(
                PredictionInsight(
                    domain = "Energy & Recovery",
                    forecastHeadline = "Reduced study retention likely after averaging ${avgHrs}h sleep across recent logs.",
                    likelihoodPercent = 64,
                    evidence = listOf("Last ${recentSleep.size} sleep log(s) averaged ${avgHrs}h"),
                    uncertaintyCaveat = "Uncertainty: Individual fatigue varies and short naps or unlogged rest days are not accounted for.",
                    recommendedPreventiveAction = "Schedule shorter active-recall blocks today and aim for 7+ hours rest tonight."
                )
            )
        }

        // 5. System latency / service degradation prediction
        if (slowServicesCount > 0) {
            out.add(
                PredictionInsight(
                    domain = "AI Routing Performance",
                    forecastHeadline = "$slowServicesCount cloud AI endpoint(s) currently degraded; failover likely for next complex query.",
                    likelihoodPercent = 80,
                    evidence = listOf("Circuit breaker detected slow/failing responses in recent probes"),
                    uncertaintyCaveat = "Uncertainty: Remote Edge Function availability can recover immediately once deployed or network stabilizes.",
                    recommendedPreventiveAction = "Turbo Engine auto-routes to Gemini / local math engine until cloud endpoints recover."
                )
            )
        }

        _insights.value = out
        return out
    }
}
