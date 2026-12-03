package com.example.viewmodel

import com.example.data.JarvisMathEngine
import com.example.hardware.JarvisAccessibilityService
import com.example.model.ChatMessageRecord
import com.example.model.JarvisMemoryItem
import com.example.model.JarvisMode
import com.example.model.MessageSender
import com.example.model.PdfVaultItem
import com.example.model.TaskItem
import com.example.model.TimetableEntry
import com.example.model.UserProfileMemory
import com.example.model.VoiceStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Multi-domain Intelligent Offline Brain used seamlessly by both JarvisViewModel and JarvisBackgroundService
 * whenever the device is offline, Offline Mode is active, or cloud AI is unavailable.
 */
object JarvisOfflineBrain {

    fun buildReply(
        userText: String,
        mode: JarvisMode = JarvisMode.NORMAL,
        memory: UserProfileMemory? = null,
        tasks: List<TaskItem> = emptyList(),
        timetable: List<TimetableEntry> = emptyList(),
        weatherSummary: String = "Gombe 32°C • Yola 34°C",
        voiceStyle: VoiceStyle = VoiceStyle.ENGLISH,
        visibleScreenText: String = JarvisAccessibilityService.activeInstance?.readVisibleScreenText().orEmpty(),
        batteryPercent: Int = 100,
        pdfs: List<PdfVaultItem> = emptyList(),
        relevantMemories: List<JarvisMemoryItem> = emptyList(),
        recentMessages: List<ChatMessageRecord> = emptyList()
    ): String {
        val raw = userText.trim()
        val lower = raw.lowercase()
        val userName = memory?.userName ?: "Boss Elijah"
        val school = memory?.school ?: "Modibbo Adama University (MAU), Yola"
        val isCasualMix = voiceStyle == VoiceStyle.PIDGIN

        // 1. Provocation Comedy First
        JarvisPersonalityEngine.handleProvocation(raw)?.let { return it }

        // 2. Screen inspection offline
        val isScreenQuery = lower.contains("my screen") || lower.contains("on screen") ||
            lower.contains("this screen") || lower.contains("what is on screen") ||
            lower.contains("what is on my screen")
        if (isScreenQuery) {
            return if (visibleScreenText.isNotBlank()) {
                val lines = visibleScreenText.lines().map { it.trim() }.filter { it.isNotBlank() }
                val preview = lines.take(6).joinToString("\n• ")
                "Boss (Offline Screen Read), here is what I see on your screen right now:\n• $preview\n\nLet me know which question or line you want me to solve or explain!"
            } else {
                "Boss, enable Accessibility Deep Control once (or tap Share Screen) so I can inspect live screen text anytime — or type/paste the question here."
            }
        }

        // 3. Uploaded PDF Q&A / Summary / Page Lookup
        searchUploadedPdfs(raw, lower, pdfs)?.let { return it }

        // 4. Persistent Memory & Short-Term Context Recall
        recallMemoryOrRecentContext(lower, memory, relevantMemories, recentMessages)?.let { return it }

        // 5. Direct Arithmetic, Unit Conversions, & Math/Engineering Computation
        evaluateArithmeticExpression(raw)?.let { calcReply -> return calcReply }
        evaluateUnitConversion(lower)?.let { convReply -> return convReply }
        JarvisMathEngine.evaluateQuery(raw)?.let { mathResult ->
            return buildString {
                append("${mathResult.title}\n")
                append("Formula: ${mathResult.formulaUsed}\n")
                append("Inputs: ${mathResult.inputSummary}\n\n")
                mathResult.stepByStepExplanation.forEach { append("• $it\n") }
                append("\nFinal Result: ${mathResult.outputValue}")
            }
        }

        // 6. Offline Time / Date / Status / Timetable / Tasks / Weather
        if (lower.contains("what time") || lower.contains("current time") || lower == "time") {
            val nowTime = SimpleDateFormat("h:mm a", Locale.US).format(Date())
            val nowDate = SimpleDateFormat("EEEE, dd MMM yyyy", Locale.US).format(Date())
            return "It's $nowTime right now, Boss — $nowDate."
        }
        if (lower.contains("what day") || lower.contains("today's date") || lower == "date") {
            val nowDate = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.US).format(Date())
            return "Today is $nowDate, Boss."
        }
        if (lower.contains("phone status") || lower.contains("autopilot status") || lower.contains("battery status")) {
            return "System Check, Boss: Battery is $batteryPercent%, ${tasks.count { !it.completed }} pending tasks, ${timetable.size} saved classes, ${pdfs.size} PDFs in vault. Weather cache: $weatherSummary."
        }
        if (lower.contains("class") || lower.contains("timetable") || lower.contains("lecture") || lower.contains("schedule")) {
            val todayName = SimpleDateFormat("EEEE", Locale.US).format(Date())
            val todayClasses = timetable.filter { it.dayOfWeek.equals(todayName, ignoreCase = true) }
            return if (todayClasses.isNotEmpty()) {
                val list = todayClasses.joinToString("\n• ") { "${it.courseCode} at ${it.timeLabel} (${it.venue})" }
                "Boss, here is your timetable for today ($todayName):\n• $list"
            } else if (timetable.isNotEmpty()) {
                val all = timetable.take(4).joinToString("\n• ") { "${it.courseCode} (${it.dayOfWeek} ${it.timeLabel} @ ${it.venue})" }
                "No classes today ($todayName). Next saved classes:\n• $all"
            } else {
                "No classes saved on your timetable yet, Boss. Add courses or ask me to build your timetable anytime!"
            }
        }
        if (lower.contains("task") || lower.contains("todo") || lower.contains("pending")) {
            val pending = tasks.filter { !it.completed }
            return if (pending.isNotEmpty()) {
                "Boss, you have ${pending.size} pending task(s):\n• " + pending.take(5).joinToString("\n• ") { "${it.title} (${it.dueLabel})" }
            } else {
                "All clear, Boss! Zero pending tasks on your list."
            }
        }
        if (lower.contains("weather") || lower.contains("rain") || lower.contains("temperature")) {
            val todayName = SimpleDateFormat("EEEE", Locale.US).format(Date())
            return JarvisWeatherAdvisor.buildAdvice(weatherSummary, timetable, todayName)
        }

        // 7. Multi-Domain Knowledge Router (Understands Intent First — Never Forces Unrelated Physics!)
        routeMultiDomainKnowledge(lower, school)?.let { return it }

        // 8. Conversational Greeting & Identity
        if (lower == "hi" || lower == "hello" || lower == "hey" || lower == "what's up" ||
            lower.contains("how are you") || lower.startsWith("sup") || lower.contains("good morning") ||
            lower.contains("good afternoon") || lower.contains("good evening")
        ) {
            return if (isCasualMix) {
                "Hey $userName, I'm sharp and ready in Offline Mode. Ask me any question, arithmetic, unit conversion, coding, uploaded PDF lookup, timetable, or device command."
            } else {
                "Hey $userName. Offline Mode is active — I can answer across Math, Science, Engineering, Coding, your uploaded PDFs, Memory, Timetable, and Device Controls."
            }
        }

        // 9. Ambiguity Check: Ask ONE concise clarifying question before guessing
        if (isAmbiguousPrompt(lower, recentMessages)) {
            return "Boss, could you clarify what you'd like me to solve, summarize, or look up? Mention the topic, expression, or PDF name and I'll handle it accurately."
        }

        // 10. Clean General Offline Fallback (Non-Domain-Biased)
        val reaction = JarvisPersonalityEngine.pickHumanReaction(raw, mode)
        val recentHint = recentMessages.lastOrNull { it.sender == MessageSender.JARVIS.name }
            ?.text?.lineSequence()?.firstOrNull()?.take(70)
        val contextNote = if (!recentHint.isNullOrBlank() && (lower.contains("continue") || lower.contains("more"))) {
            "\nLast context: \"$recentHint...\""
        } else ""
        return "${reaction}I'm currently in Offline Brain mode, so live web search and open-ended Gemini cloud synthesis need an active Google sign-in + internet connection.\n\n" +
            "Right now offline I can:\n" +
            "• Solve arithmetic, algebra, calculus, and unit conversions\n" +
            "• Answer questions directly from your ${pdfs.size} saved PDF(s) by page\n" +
            "• Cover CS/Coding, Physics, Chemistry, Biology, Math & Mechanical Engineering\n" +
            "• Manage phone controls, timetable, tasks, and persistent memory$contextNote"
    }

    private fun searchUploadedPdfs(
        raw: String,
        lower: String,
        pdfs: List<PdfVaultItem>
    ): String? {
        if (pdfs.isEmpty()) return null
        val stop = setOf(
            "what", "from", "this", "that", "with", "about", "explain", "summarize", "read",
            "page", "pdf", "handout", "document", "question", "tell", "please", "jarvis", "does", "have"
        )
        val queryTokens = lower.replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 3 && it !in stop }

        val explicitlyMentionsPdf = lower.contains("pdf") || lower.contains("handout") ||
            lower.contains("document") || lower.contains("page ") || lower.contains("summarize")

        val requestedPage = Regex("\\bpage\\s+(\\d+)\\b", RegexOption.IGNORE_CASE)
            .find(lower)?.groupValues?.get(1)?.toIntOrNull()

        val scoredPdfs = pdfs.map { pdf ->
            val haystack = "${pdf.title} ${pdf.subject} ${pdf.summaryText} ${pdf.extractedContent}".lowercase()
            var score = 0
            if (lower.contains(pdf.title.lowercase().replace(".pdf", "").trim())) score += 50
            queryTokens.forEach { t ->
                if (pdf.title.lowercase().contains(t)) score += 15
                if (pdf.subject.lowercase().contains(t)) score += 10
                if (haystack.contains(t)) score += 6
            }
            pdf to score
        }.sortedByDescending { it.second }

        val bestMatch = scoredPdfs.firstOrNull()
        val matchedPdf = when {
            bestMatch != null && bestMatch.second >= 12 -> bestMatch.first
            explicitlyMentionsPdf -> pdfs.first()
            else -> return null
        }

        if (lower.contains("list pdf") || lower.contains("my pdfs") || lower.contains("which pdf")) {
            val list = pdfs.take(6).joinToString("\n• ") { "${it.title} (${it.pageCount} pages, ${it.subject})" }
            return "You have ${pdfs.size} saved PDF(s) in your vault, Boss:\n• $list"
        }

        val pageBlocks = parsePdfPageBlocks(matchedPdf.extractedContent)
        if (requestedPage != null) {
            val exactPageText = pageBlocks[requestedPage]
            if (!exactPageText.isNullOrBlank()) {
                return "From \"${matchedPdf.title}\" (Page $requestedPage):\n\n${exactPageText.take(900)}"
            }
        }

        if (queryTokens.isNotEmpty() && pageBlocks.isNotEmpty()) {
            val rankedPages = pageBlocks.entries.map { (pageNum, body) ->
                val hits = queryTokens.count { tok -> body.lowercase().contains(tok) }
                Triple(pageNum, body, hits)
            }.filter { it.third > 0 }.sortedByDescending { it.third }

            if (rankedPages.isNotEmpty()) {
                val top = rankedPages.take(2).joinToString("\n\n") { (pageNum, body, _) ->
                    val bestSentence = body.split(Regex("[.\\n]+"))
                        .map { it.trim() }
                        .filter { it.length >= 16 }
                        .maxByOrNull { s -> queryTokens.count { s.lowercase().contains(it) } }
                        ?: body.take(280)
                    "[Page $pageNum] $bestSentence"
                }
                return "Answer grounded in \"${matchedPdf.title}\" (${matchedPdf.subject}):\n\n$top"
            }
        }

        val previewBody = matchedPdf.extractedContent.ifBlank { matchedPdf.summaryText }
        return if (previewBody.isNotBlank()) {
            "From \"${matchedPdf.title}\" (${matchedPdf.pageCount} pages • ${matchedPdf.subject}):\n\n${previewBody.take(750)}"
        } else {
            "I found \"${matchedPdf.title}\" (${matchedPdf.pageCount} pages), Boss, but it appears to be an image-only scan without embedded text. Ask me while online with Gemini Vision to read every page!"
        }
    }

    private fun parsePdfPageBlocks(extractedContent: String): Map<Int, String> {
        if (extractedContent.isBlank()) return emptyMap()
        val pageRegex = Regex("\\[Page\\s+(\\d+)\\]", RegexOption.IGNORE_CASE)
        val matches = pageRegex.findAll(extractedContent).toList()
        if (matches.isEmpty()) return mapOf(1 to extractedContent)
        val out = linkedMapOf<Int, String>()
        for (i in matches.indices) {
            val pNum = matches[i].groupValues[1].toIntOrNull() ?: (i + 1)
            val start = matches[i].range.last + 1
            val end = if (i + 1 < matches.size) matches[i + 1].range.first else extractedContent.length
            val body = extractedContent.substring(start, end).trim()
            if (body.isNotBlank()) out[pNum] = body
        }
        return out
    }

    private fun recallMemoryOrRecentContext(
        lower: String,
        profile: UserProfileMemory?,
        relevantMemories: List<JarvisMemoryItem>,
        recentMessages: List<ChatMessageRecord>
    ): String? {
        val isExplicitMemoryQuery = lower.contains("remember") || lower.contains("what did we") ||
            lower.contains("last time") || lower.contains("yesterday") || lower.contains("my profile") ||
            lower.contains("who am i") || lower.contains("what are my courses") || lower.contains("my goal") ||
            lower.contains("my project") || lower.contains("you recall")

        if (!isExplicitMemoryQuery) return null

        val parts = mutableListOf<String>()
        if (relevantMemories.isNotEmpty()) {
            relevantMemories.take(4).forEach { m ->
                parts.add("• [${m.category.displayName}] ${m.key}: ${m.content}")
            }
        }
        if (parts.isEmpty() && profile != null) {
            parts.add("• Name: ${profile.userName}")
            parts.add("• Institution: ${profile.school}")
            parts.add("• Courses: ${profile.courses}")
            if (profile.yesterdayNote.isNotBlank()) parts.add("• Recent Note: ${profile.yesterdayNote}")
        }
        val lastUserTopic = recentMessages.asReversed().firstOrNull {
            it.sender == MessageSender.USER.name && it.text.length > 8 && !it.text.lowercase().contains("remember")
        }?.text
        if (!lastUserTopic.isNullOrBlank()) {
            parts.add("• Earlier in this chat: \"${lastUserTopic.take(90)}\"")
        }

        return if (parts.isNotEmpty()) {
            "Here is what I have stored in memory, Boss:\n${parts.joinToString("\n")}"
        } else {
            "I don't have a saved memory matching that yet, Boss — tell me what you'd like me to remember and I'll store it."
        }
    }

    private fun routeMultiDomainKnowledge(lower: String, school: String): String? {
        return when {
            // Computer Science & Software Engineering
            listOf("algorithm", "big o", "time complexity", "binary search", "linked list", "recursion", "kotlin", "python", "java", "database", "sql", "rest api", "http", "oop", "inheritance", "polymorphism").any { lower.contains(it) } -> {
                when {
                    lower.contains("binary search") ->
                        "Binary Search (CS Reference):\n• Splits a sorted array in half each step.\n• Time Complexity: O(log n) worst/average, O(1) best.\n• Space Complexity: O(1) iterative, O(log n) recursive.\n• Key Requirement: Input must already be sorted."
                    lower.contains("big o") || lower.contains("time complexity") ->
                        "Big-O Complexity Guide:\n• O(1): Array index / HashMap lookup\n• O(log n): Binary search / balanced BST\n• O(n): Linear scan\n• O(n log n): MergeSort / TimSort\n• O(n²): Bubble / nested loop comparison"
                    lower.contains("sql") || lower.contains("database") ->
                        "Database & SQL Reference:\n• SELECT columns FROM table WHERE condition ORDER BY col;\n• ACID Properties: Atomicity, Consistency, Isolation, Durability.\n• Normalization (1NF -> 2NF -> 3NF) removes transitive redundancy."
                    lower.contains("oop") || lower.contains("inheritance") || lower.contains("polymorphism") ->
                        "Object-Oriented Programming (4 Pillars):\n1. Encapsulation — hiding internal state behind methods.\n2. Abstraction — exposing essential interfaces only.\n3. Inheritance — reusing and extending base classes.\n4. Polymorphism — same interface, different runtime behavior."
                    else ->
                        "Software & Computing Reference:\n• Clean modular functions separate UI, state, and data layers.\n• State your exact language or bug (Kotlin, Python, SQL, HTTP) and I'll walk through the solution step by step."
                }
            }

            // Chemistry
            listOf("chemistry", "molarity", "mole", "stoichiometry", "acid", "base", "ph ", "titration", "redox", "oxidation", "reduction", "periodic table", "avogadro").any { lower.contains(it) } ->
                "Chemistry Quick Reference:\n• Moles: n = mass (g) / Molar Mass (g/mol)\n• Molarity: M = moles of solute / Volume (L); Dilution: M₁V₁ = M₂V₂\n• pH = -log₁₀[H⁺] (pH + pOH = 14 at 25°C)\n• Ideal Gas: PV = nRT (R = 8.314 J/mol·K)\n• OIL RIG: Oxidation Is Loss, Reduction Is Gain of electrons."

            // Biology
            listOf("biology", "cell", "mitochondria", "photosynthesis", "osmosis", "diffusion", "dna", "rna", "mitosis", "meiosis", "enzyme", "genetics").any { lower.contains(it) } ->
                "Biology Quick Reference:\n• Cell Respiration: C₆H₁₂O₆ + 6O₂ -> 6CO₂ + 6H₂O + ATP (Mitochondria)\n• Photosynthesis: 6CO₂ + 6H₂O + Light -> C₆H₁₂O₆ + 6O₂ (Chloroplast)\n• Osmosis: Net water movement through a semi-permeable membrane from high water potential to low water potential.\n• Mitosis yields 2 identical diploid cells; Meiosis yields 4 haploid gametes."

            // Physics (Mechanics, Electricity, Magnetism, Optics)
            listOf("ohm", "voltage", "current", "resistance", "kirchhoff", "coulomb", "gauss", "faraday", "capacitance", "newton", "kinematic", "velocity", "acceleration", "momentum", "kinetic energy", "potential energy", "optics").any { lower.contains(it) } ->
                "Physics Quick Reference (PHY 202 • $school):\n• Ohm's Law: V = I·R; Electric Power: P = V·I = I²R\n• Coulomb's Law: F = k·q₁q₂ / r² (k ≈ 8.99×10⁹ N·m²/C²)\n• Kinematics: v = u + at, s = ut + ½at², v² = u² + 2as\n• Energy: KE = ½mv², PE = mgh, Momentum p = m·v\n• Give your exact numbers if you'd like me to compute the answer!"

            // Mathematics & Calculus
            listOf("calculus", "differential", "integral", "laplace", "matrix", "determinant", "trigonometry", "derivative", "eigenvalue", "mth 201").any { lower.contains(it) } ->
                "Mathematics Reference (MTH 201 • $school):\n• Power Rule: d/dx(xⁿ) = n·xⁿ⁻¹, ∫ xⁿ dx = xⁿ⁺¹/(n+1) + C (n ≠ -1)\n• Chain Rule: d/dx[f(g(x))] = f'(g(x))·g'(x)\n• Second-Order Linear ODE: a·y'' + b·y' + c·y = 0 (Aux: a·m² + b·m + c = 0)\n• Laplace: L{y'(t)} = sY(s) - y(0), L{y''(t)} = s²Y(s) - s·y(0) - y'(0)."

            // Mechanical Engineering: Thermodynamics / Fluids / Strength (ONLY when explicitly requested!)
            listOf("thermodynamic", "first law", "second law", "carnot", "enthalpy", "entropy", "mee 201").any { lower.contains(it) } ->
                "Thermodynamics Reference (MEE 201 • $school):\n• First Law (Closed System): Q - W = ΔU, ΔU = m·Cv·ΔT\n• Carnot Max Efficiency: η_max = 1 - (T_C / T_H) with T in Kelvin (K = °C + 273.15)\n• Entropy: ΔS = ∫ dQ_rev / T ≥ 0\n• Send specific values for T_H, T_C, Q, or W and I'll calculate it directly!"

            listOf("fluid mechanic", "bernoulli", "continuity equation", "reynolds", "viscosity", "mee 202").any { lower.contains(it) } ->
                "Fluid Mechanics Reference (MEE 202 • $school):\n• Continuity: A₁v₁ = A₂v₂ = Q (m³/s)\n• Bernoulli: P₁/ρg + v₁²/2g + z₁ = P₂/ρg + v₂²/2g + z₂\n• Reynolds Number: Re = ρ·v·D / μ (Laminar < 2300, Turbulent > 4000)"

            listOf("strength of material", "young's modulus", "young modulus", "hooke", "tensile stress", "direct strain", "mee 203", "bending moment").any { lower.contains(it) } ->
                "Strength of Materials Reference (MEE 203 • $school):\n• Direct Stress: σ = F / A (Pa = N/m²)\n• Direct Strain: ε = ΔL / L (dimensionless)\n• Young's Modulus: E = σ / ε = (F·L) / (A·ΔL)\n• Factor of Safety: FOS = Yield (or Ultimate) Stress / Working Stress"

            // Study Strategy / Exam Prep
            lower.contains("how to study") || lower.contains("study tip") || lower.contains("exam prep") || lower.contains("pass exam") ->
                "High-Retention Study Method:\n1. Scan active PDF pages or lecture notes first to map main headings.\n2. Use Active Recall (CBT / Quiz / Subjective fill-in) rather than passive rereading.\n3. Teach core laws out loud in simple words (Jarvis 2.1 Socratic style).\n4. Work timed past questions on weak areas before test day."

            else -> null
        }
    }

    private fun isAmbiguousPrompt(lower: String, recentMessages: List<ChatMessageRecord>): Boolean {
        val ambiguousStems = setOf(
            "solve it", "explain it", "explain this", "help me", "do it", "check it",
            "what about that", "what is this", "calculate this", "answer it", "help", "why"
        )
        if (lower in ambiguousStems) return true
        val tokens = lower.split(Regex("\\s+")).filter { it.isNotBlank() }
        return tokens.size <= 2 && recentMessages.isEmpty() && !Regex("\\d").containsMatchIn(lower)
    }

    /**
     * Exact recursive-descent arithmetic evaluator supporting +, -, *, /, ^, %, (), sqrt/sin/cos/tan/log/ln.
     */
    internal fun evaluateArithmeticExpression(raw: String): String? {
        val lower = raw.lowercase().trim()
        val hasMathCue = lower.startsWith("what is ") || lower.startsWith("calculate ") ||
            lower.startsWith("compute ") || lower.startsWith("evaluate ") ||
            lower.startsWith("solve ") || Regex("^[0-9.(sqrt|sin|cos|tan|log|ln)\\s+\\-*/^%]+=?$").matches(lower)
        if (!hasMathCue) return null

        val candidate = lower
            .replace(Regex("^(?:what is|calculate|compute|evaluate|solve)\\s+"), "")
            .replace("=", "")
            .replace("×", "*")
            .replace("÷", "/")
            .replace("?", "")
            .trim()

        if (!Regex("\\d").containsMatchIn(candidate)) return null
        if (!Regex("[+\\-*/^%()]|sqrt|sin|cos|tan|log|ln").containsMatchIn(candidate)) return null
        if (candidate.contains("x") || candidate.contains("y")) return null

        val value = runCatching { ArithmeticParser(candidate).parse() }.getOrNull() ?: return null
        if (value.isNaN() || value.isInfinite()) return null

        val formatted = if (kotlin.math.abs(value - value.toLong()) < 1e-9) {
            value.toLong().toString()
        } else {
            String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
        }
        return "Result for `$candidate` = **$formatted**"
    }

    private fun evaluateUnitConversion(lower: String): String? {
        // Temperature: e.g. "convert 100 C to K" or "37 c to f"
        val tempMatch = Regex("(-?\\d+(?:\\.\\d+)?)\\s*°?\\s*(c|celsius|f|fahrenheit|k|kelvin)\\s+(?:to|in)\\s+°?(c|celsius|f|fahrenheit|k|kelvin)\\b").find(lower)
        if (tempMatch != null) {
            val v = tempMatch.groupValues[1].toDoubleOrNull() ?: return null
            val from = tempMatch.groupValues[2].first()
            val to = tempMatch.groupValues[3].first()
            val celsius = when (from) {
                'c' -> v
                'f' -> (v - 32.0) * 5.0 / 9.0
                'k' -> v - 273.15
                else -> return null
            }
            val result = when (to) {
                'c' -> celsius
                'f' -> (celsius * 9.0 / 5.0) + 32.0
                'k' -> celsius + 273.15
                else -> return null
            }
            return String.format(Locale.US, "%.2f°%s = %.2f°%s", v, from.uppercaseChar(), result, to.uppercaseChar())
        }

        // Speed: km/h <-> m/s
        val speedMatch = Regex("(\\d+(?:\\.\\d+)?)\\s*(km/h|kmh|kph|m/s|mps)\\s+(?:to|in)\\s+(km/h|kmh|kph|m/s|mps)\\b").find(lower)
        if (speedMatch != null) {
            val v = speedMatch.groupValues[1].toDoubleOrNull() ?: return null
            val fromKmh = speedMatch.groupValues[2].startsWith("k")
            val toKmh = speedMatch.groupValues[3].startsWith("k")
            val mps = if (fromKmh) v / 3.6 else v
            val out = if (toKmh) mps * 3.6 else mps
            return String.format(Locale.US, "%.4g %s = %.4g %s", v, speedMatch.groupValues[2], out, speedMatch.groupValues[3])
        }

        // Pressure: kPa <-> bar <-> atm <-> Pa
        val pressMatch = Regex("(\\d+(?:\\.\\d+)?)\\s*(pa|kpa|bar|atm|mpa)\\s+(?:to|in)\\s+(pa|kpa|bar|atm|mpa)\\b").find(lower)
        if (pressMatch != null) {
            val v = pressMatch.groupValues[1].toDoubleOrNull() ?: return null
            fun factorToPa(u: String): Double = when (u) {
                "pa" -> 1.0
                "kpa" -> 1_000.0
                "mpa" -> 1_000_000.0
                "bar" -> 100_000.0
                "atm" -> 101_325.0
                else -> 1.0
            }
            val pa = v * factorToPa(pressMatch.groupValues[2])
            val out = pa / factorToPa(pressMatch.groupValues[3])
            return String.format(Locale.US, "%.4g %s = %.4g %s", v, pressMatch.groupValues[2], out, pressMatch.groupValues[3])
        }
        return null
    }

    private class ArithmeticParser(private val s: String) {
        private var pos = -1
        private var ch = 0

        private fun nextChar() {
            ch = if (++pos < s.length) s[pos].code else -1
        }

        private fun eat(charToEat: Int): Boolean {
            while (ch == ' '.code) nextChar()
            if (ch == charToEat) {
                nextChar()
                return true
            }
            return false
        }

        fun parse(): Double {
            nextChar()
            val x = parseExpression()
            while (ch == ' '.code) nextChar()
            if (pos < s.length) throw IllegalArgumentException("Unexpected char: ${ch.toChar()}")
            return x
        }

        private fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                when {
                    eat('+'.code) -> x += parseTerm()
                    eat('-'.code) -> x -= parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parsePower()
            while (true) {
                when {
                    eat('*'.code) -> x *= parsePower()
                    eat('/'.code) -> x /= parsePower()
                    eat('%'.code) -> x %= parsePower()
                    else -> return x
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseFactor()
            return if (eat('^'.code)) base.pow(parsePower()) else base
        }

        private fun parseFactor(): Double {
            if (eat('+'.code)) return parseFactor()
            if (eat('-'.code)) return -parseFactor()
            var x: Double
            val startPos = pos
            when {
                eat('('.code) -> {
                    x = parseExpression()
                    if (!eat(')'.code)) throw IllegalArgumentException("Missing ')'")
                }
                (ch in '0'.code..'9'.code) || ch == '.'.code -> {
                    while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                    x = s.substring(startPos, pos).toDouble()
                }
                ch in 'a'.code..'z'.code -> {
                    while (ch in 'a'.code..'z'.code) nextChar()
                    val func = s.substring(startPos, pos)
                    x = parseFactor()
                    x = when (func) {
                        "sqrt" -> sqrt(x)
                        "sin" -> sin(Math.toRadians(x))
                        "cos" -> cos(Math.toRadians(x))
                        "tan" -> tan(Math.toRadians(x))
                        "log" -> log10(x)
                        "ln" -> ln(x)
                        else -> throw IllegalArgumentException("Unknown function: $func")
                    }
                }
                else -> throw IllegalArgumentException("Unexpected char")
            }
            return x
        }
    }
}

