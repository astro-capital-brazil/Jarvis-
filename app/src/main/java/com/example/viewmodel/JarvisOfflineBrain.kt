package com.example.viewmodel

import com.example.hardware.JarvisAccessibilityService
import com.example.model.JarvisMode
import com.example.model.TaskItem
import com.example.model.TimetableEntry
import com.example.model.UserProfileMemory
import com.example.model.VoiceStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Instant Offline Brain used seamlessly by both JarvisViewModel and JarvisBackgroundService
 * whenever the phone is offline, Offline Mode is forced, or cloud AI times out.
 */
object JarvisOfflineBrain {

    fun buildReply(
        userText: String,
        mode: JarvisMode = JarvisMode.NORMAL,
        memory: UserProfileMemory? = null,
        tasks: List<TaskItem> = emptyList(),
        timetable: List<TimetableEntry> = emptyList(),
        weatherSummary: String = "Gombe 32°C • Yola 34°C",
        voiceStyle: VoiceStyle = VoiceStyle.PIDGIN,
        visibleScreenText: String = JarvisAccessibilityService.activeInstance?.readVisibleScreenText().orEmpty(),
        batteryPercent: Int = 100
    ): String {
        val lower = userText.lowercase().trim()
        val userName = memory?.userName ?: "Boss Elijah"
        val school = memory?.school ?: "Modibbo Adama University (MAU), Yola"
        val voicePidgin = voiceStyle != VoiceStyle.ENGLISH

        // 1. Provocation Comedy First
        JarvisPersonalityEngine.handleProvocation(userText)?.let { return it }

        // 2. Screen inspection offline
        val isScreenQuery = lower.contains("my screen") || lower.contains("on screen") ||
            lower.contains("this screen") || lower.contains("what is here") ||
            lower.contains("what do you understand") || lower.contains("wetin dey screen")
        if (isScreenQuery) {
            if (visibleScreenText.isNotBlank()) {
                val lines = visibleScreenText.lines().map { it.trim() }.filter { it.isNotBlank() }
                val preview = lines.take(6).joinToString("\n• ")
                return if (voicePidgin) {
                    "Boss (Offline Screen Read), I see dis on your screen right now:\n• $preview\n\nTell me which line or question make I break down step-by-step!"
                } else {
                    "Boss (Offline Screen Read), here is what I see on your screen right now:\n• $preview\n\nLet me know which question or line you want me to solve or summarize."
                }
            } else {
                return if (voicePidgin) {
                    "Boss, I dey ready read your screen even offline! Enable Accessibility Deep Control once inside Controls or tap Share Screen, or paste the text directly and I go break am down."
                } else {
                    "Boss, enable Accessibility Deep Control once (or tap Share Screen) so I can inspect live screen text anytime — or type the question directly here."
                }
            }
        }

        // 3. Offline Time / Date / Status
        if (lower.contains("what time") || lower.contains("current time") || lower == "time") {
            val nowTime = SimpleDateFormat("h:mm a", Locale.US).format(Date())
            val nowDate = SimpleDateFormat("EEEE, dd MMM yyyy", Locale.US).format(Date())
            return "Na $nowTime now, Boss — $nowDate."
        }
        if (lower.contains("what day") || lower.contains("today's date") || lower == "date") {
            val nowDate = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.US).format(Date())
            return "Today is $nowDate, Boss."
        }
        if (lower.contains("phone status") || lower.contains("autopilot status") || lower.contains("battery status")) {
            return "Offline System Check, Boss: Battery is $batteryPercent%, ${tasks.count { !it.completed }} pending tasks, ${timetable.size} saved classes. Weather cache: $weatherSummary."
        }

        // 4. Mechanical Engineering 200L Core Offline Knowledge
        if (lower.contains("thermodynamic") || lower.contains("first law") || lower.contains("second law") || lower.contains("carnot") || lower.contains("entropy")) {
            return if (voicePidgin) {
                "Thermodynamics Offline Study Sheet ($school):\n\n" +
                    "1. First Law: Q - W = ΔU (Energy conserved; Ideal gas ΔU = m * Cv * ΔT).\n" +
                    "2. Second Law & Carnot Efficiency: η_max = 1 - (T_cold / T_hot) with T in Kelvin (K = °C + 273.15).\n" +
                    "3. Entropy Change: ΔS = ∫ dQ_rev / T >= 0 for adiabatic processes.\n\n" +
                    "Drop any numbers, Boss — I go calculate the exact value offline!"
            } else {
                "Thermodynamics Reference ($school — Offline Mode):\n\n" +
                    "1. First Law of Thermodynamics: Q - W = ΔU, where ΔU = m·Cv·ΔT for an ideal gas.\n" +
                    "2. Second Law & Carnot Efficiency: η_max = 1 - (T_C / T_H) using absolute Kelvin temperatures.\n" +
                    "3. Entropy: ΔS = ∫ dQ_rev / T.\n\n" +
                    "Share the given values and I can solve a complete numerical problem right away!"
            }
        }

        if (lower.contains("fluid") || lower.contains("bernoulli") || lower.contains("continuity") || lower.contains("reynolds")) {
            return "Fluid Mechanics Offline Reference (MEE 202 • $school):\n\n" +
                "1. Continuity Equation: A1·v1 = A2·v2 = Q (Volumetric flow rate, m³/s).\n" +
                "2. Bernoulli Equation: P1 + ½ρv1² + ρgh1 = P2 + ½ρv2² + ρgh2 = Constant.\n" +
                "3. Reynolds Number: Re = (ρ·v·D) / μ (Laminar < 2000, Turbulent > 4000).\n" +
                "Give me diameter, velocity, or pressure values and we solve it step by step!"
        }

        if (lower.contains("stress") || lower.contains("strain") || lower.contains("strength of materials") || lower.contains("young")) {
            return "Strength of Materials Offline Reference (MEE 201 • $school):\n\n" +
                "1. Direct Stress: σ = F / A (Pa or N/m²).\n" +
                "2. Direct Strain: ε = ΔL / L (dimensionless).\n" +
                "3. Hooke's Law & Young's Modulus: E = σ / ε = (F·L)/(A·ΔL).\n" +
                "4. Factor of Safety: FOS = Ultimate (or Yield) Stress / Working Stress."
        }

        if (lower.contains("math") || lower.contains("mth 201") || lower.contains("calculus") || lower.contains("differential") || lower.contains("integral") || lower.contains("laplace")) {
            return "Engineering Maths Offline Sheet (MTH 201 • $school):\n\n" +
                "1. Second-Order Linear ODE: a·y'' + b·y' + c·y = f(x), Auxiliary Eq: a·m² + b·m + c = 0.\n" +
                "2. Laplace Transform: L{y'(t)} = s·Y(s) - y(0), L{y''(t)} = s²·Y(s) - s·y(0) - y'(0).\n" +
                "Send your specific equation and I'll walk through it!"
        }

        // 5. Timetable & Classes Offline
        if (lower.contains("class") || lower.contains("timetable") || lower.contains("lecture") || lower.contains("schedule")) {
            val todayName = SimpleDateFormat("EEEE", Locale.US).format(Date())
            val todayClasses = timetable.filter { it.dayOfWeek.equals(todayName, ignoreCase = true) }
            return if (todayClasses.isNotEmpty()) {
                val list = todayClasses.joinToString("\n• ") { "${it.courseCode} at ${it.timeLabel} (${it.venue})" }
                "Boss, today ($todayName) timetable:\n• $list"
            } else if (timetable.isNotEmpty()) {
                val all = timetable.take(4).joinToString("\n• ") { "${it.courseCode} (${it.dayOfWeek} ${it.timeLabel} @ ${it.venue})" }
                "No class today ($todayName). Next saved classes:\n• $all"
            } else {
                "No classes saved on your timetable yet, Boss. Add courses or build your timetable anytime!"
            }
        }

        // 6. Tasks Offline
        if (lower.contains("task") || lower.contains("todo") || lower.contains("pending")) {
            val pending = tasks.filter { !it.completed }
            return if (pending.isNotEmpty()) {
                "Boss, you have ${pending.size} pending task(s):\n• " + pending.take(5).joinToString("\n• ") { "${it.title} (${it.dueLabel})" }
            } else {
                "All clear, Boss! Zero pending tasks on your list."
            }
        }

        // 7. Weather Offline Cache
        if (lower.contains("weather") || lower.contains("rain") || lower.contains("temperature")) {
            val todayName = SimpleDateFormat("EEEE", Locale.US).format(Date())
            return JarvisWeatherAdvisor.buildAdvice(weatherSummary, timetable, todayName)
        }

        // 8. Gist / Greeting / Bro Vibes Offline
        if (lower == "hi" || lower == "hello" || lower == "hey" || lower == "waxup" ||
            lower.contains("how far") || lower.startsWith("sup") || lower.contains("my ghee") ||
            lower.contains("bro") || lower.contains("gist") || lower.contains("joke")
        ) {
            return if (voicePidgin) {
                "Sup rice? How far my ghee $userName! Even without data I dey locked in 100% with you! " +
                    "Ask me to run phone controls, call somebody, open apps, read your PDFs, quiz MEE 201/202, or just cruise & gist!"
            } else {
                "Sup my bro! $userName, I'm right here with you offline. We can run device navigation & controls, place calls, review your timetable/PDFs, practice CBT quizzes, or talk gist anytime!"
            }
        }

        // 9. Smart Offline Catch-All with Human Reaction
        val reaction = JarvisPersonalityEngine.pickHumanReaction(userText, mode)
        return if (voicePidgin) {
            "${reaction}Boss, we dey Offline Mode right now, so I answer with my onboard brain: " +
                "I catch \"$userText\". For deep live Google/web search, just tell me 'Search online for ...' and I go ON your Mobile Data sharp sharp! " +
                "Otherwise, you fit gist with me, study Mech Eng formulas, open apps, navigate phone ('go back', 'go home'), or run any offline task!"
        } else {
            "${reaction}Boss, I heard \"$userText\" in Offline Mode. All phone navigation, controls, calls, music, saved notes/PDFs, and core study formulas work right here without data. " +
                "Whenever you need live web research, say 'Search online for ...' and I'll handle turning Data ON automatically."
        }
    }
}
