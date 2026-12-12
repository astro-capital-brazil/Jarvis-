package com.example.viewmodel

import com.example.data.JarvisMathEngine
import com.example.data.JarvisMemoryManager
import com.example.hardware.JarvisAccessibilityService
import com.example.intelligence.EngineeredLocalReasoningProvider
import com.example.intelligence.IntelligenceSurface
import com.example.intelligence.JarvisIntentKind
import com.example.intelligence.QualityControlGate
import com.example.intelligence.SharedIntelligenceCore
import com.example.intelligence.SharedTurnAnalysis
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
        weatherSummary: String = "Weather unavailable",
        voiceStyle: VoiceStyle = VoiceStyle.ENGLISH,
        visibleScreenText: String = JarvisAccessibilityService.activeInstance?.readVisibleScreenText().orEmpty(),
        batteryPercent: Int = 100,
        pdfs: List<PdfVaultItem> = emptyList(),
        relevantMemories: List<JarvisMemoryItem> = emptyList(),
        recentMessages: List<ChatMessageRecord> = emptyList(),
        surface: IntelligenceSurface = IntelligenceSurface.OFFLINE_BRAIN,
        memoryManager: JarvisMemoryManager? = null,
        precomputedAnalysis: SharedTurnAnalysis? = null,
        preferredAddress: String = "Sir"
    ): String {
        val raw = userText.trim()
        val lower = stripWakePrefix(raw).lowercase().trim()
        val cleanAddr = preferredAddress.trim().ifBlank { "Sir" }
        val userName = memory?.userName?.takeIf { it.isNotBlank() } ?: cleanAddr
        val school = memory?.school?.takeIf { it.isNotBlank() }.orEmpty()
        val isCasualMix = voiceStyle == VoiceStyle.PIDGIN

        if (raw.isBlank()) {
            return "I'm listening, $userName. Ask me anything or drop a command."
        }

        val sessionTurns = SharedIntelligenceCore.chatRecordsToTurns(recentMessages)
        val analysis = precomputedAnalysis ?: SharedIntelligenceCore.analyzeTurn(
            surface = surface,
            rawInput = raw,
            sessionTurns = sessionTurns,
            memoryManager = memoryManager,
            pdfs = pdfs,
            currentMode = mode,
            isOnline = false,
            offlineForced = true,
            skipAutoCorrectionSave = (memoryManager == null)
        )

        val candidate = buildRawOfflineCandidate(
            raw = raw,
            lower = lower,
            userName = userName,
            school = school,
            isCasualMix = isCasualMix,
            mode = mode,
            memory = memory,
            tasks = tasks,
            timetable = timetable,
            weatherSummary = weatherSummary,
            voiceStyle = voiceStyle,
            visibleScreenText = visibleScreenText,
            batteryPercent = batteryPercent,
            pdfs = pdfs,
            relevantMemories = relevantMemories,
            recentMessages = recentMessages,
            sessionTurns = sessionTurns,
            analysis = analysis
        )

        return QualityControlGate.validateAndRefine(
            candidateReply = candidate,
            analysis = analysis,
            userName = userName
        ) {
            QualityControlGate.buildCleanGreetingFallback(analysis, userName)
        }
    }

    private fun buildRawOfflineCandidate(
        raw: String,
        lower: String,
        userName: String,
        school: String,
        isCasualMix: Boolean,
        mode: JarvisMode,
        memory: UserProfileMemory?,
        tasks: List<TaskItem>,
        timetable: List<TimetableEntry>,
        weatherSummary: String,
        voiceStyle: VoiceStyle,
        visibleScreenText: String,
        batteryPercent: Int,
        pdfs: List<PdfVaultItem>,
        relevantMemories: List<JarvisMemoryItem>,
        recentMessages: List<ChatMessageRecord>,
        sessionTurns: List<com.example.intelligence.SharedConversationTurn>,
        analysis: SharedTurnAnalysis
    ): String {
        // 1. Provocation Comedy First
        JarvisPersonalityEngine.handleProvocation(raw)?.let { return it }

        // 2. Conversational Greeting First (supports "hi man", "hello dude", "yo chief", etc.)
        if (analysis.isGreeting) {
            return buildGreetingReply(raw, userName, isCasualMix, pdfs.size, batteryPercent)
        }

        // 2b. Corrections & Ambiguity Clarifications handled consistently across surfaces
        if (analysis.intentKind == JarvisIntentKind.AMBIGUOUS_OR_INCOMPLETE && analysis.clarificationQuestion != null) {
            return analysis.clarificationQuestion
        }
        if (analysis.isCorrection) {
            EngineeredLocalReasoningProvider.tryGenerateStructuredReply(
                analysis = analysis,
                sessionTurns = sessionTurns,
                profile = memory,
                pdfs = pdfs,
                tasks = tasks,
                timetable = timetable,
                voiceStyle = voiceStyle
            )?.let { return it }
        }

        // 3. Screen inspection offline
        val isScreenQuery = lower.contains("my screen") || lower.contains("on screen") ||
            lower.contains("this screen") || lower.contains("what is on screen") ||
            lower.contains("what is on my screen")
        if (isScreenQuery) {
            return if (visibleScreenText.isNotBlank()) {
                val lines = visibleScreenText.lines().map { it.trim() }.filter { it.isNotBlank() }
                val preview = lines.take(6).joinToString("\n• ")
                "$userName (Offline Screen Read), here is what I see on your screen right now:\n• $preview\n\nLet me know which question or line you want me to solve or explain!"
            } else {
                "$userName, enable Accessibility Deep Control once (or tap Share Screen) so I can inspect live screen text anytime — or type/paste the question here."
            }
        }

        // 4. Uploaded PDF Q&A / Summary / Page Lookup
        searchUploadedPdfs(raw, lower, pdfs, userName)?.let { return it }

        // 4b. Session-scoped "what did we discuss earlier" recap before generic memory fallback
        if (analysis.coreference?.wantsEarlierRecap == true) {
            EngineeredLocalReasoningProvider.tryGenerateStructuredReply(
                analysis = analysis,
                sessionTurns = sessionTurns,
                profile = memory,
                pdfs = pdfs,
                tasks = tasks,
                timetable = timetable,
                voiceStyle = voiceStyle
            )?.let { return it }
        }

        // 5. Persistent Memory & Short-Term Context Recall
        recallMemoryOrRecentContext(lower, memory, relevantMemories, recentMessages)?.let { return it }

        // 6. Direct Arithmetic, Unit Conversions, & Math/Engineering Computation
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

        // 7. Offline Time / Date / Status / Timetable / Tasks / Weather
        if (lower.contains("what time") || lower.contains("current time") || lower == "time") {
            val nowTime = SimpleDateFormat("h:mm a", Locale.US).format(Date())
            val nowDate = SimpleDateFormat("EEEE, dd MMM yyyy", Locale.US).format(Date())
            return "It's $nowTime right now, $userName — $nowDate."
        }
        if (lower.contains("what day") || lower.contains("today's date") || lower == "date") {
            val nowDate = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.US).format(Date())
            return "Today is $nowDate, $userName."
        }
        if (lower.contains("phone status") || lower.contains("autopilot status") || lower.contains("battery status")) {
            return "System Check, $userName: Battery is $batteryPercent%, ${tasks.count { !it.completed }} pending tasks, ${timetable.size} saved classes, ${pdfs.size} PDFs in vault. Weather cache: $weatherSummary."
        }
        if (Regex("\\b(my\\s+class|classes|timetable|lecture|my\\s+schedule)\\b").containsMatchIn(lower) && !isKnowledgeQuestionAboutTopic(lower)) {
            val todayName = SimpleDateFormat("EEEE", Locale.US).format(Date())
            val todayClasses = timetable.filter { it.dayOfWeek.equals(todayName, ignoreCase = true) }
            return if (todayClasses.isNotEmpty()) {
                val list = todayClasses.joinToString("\n• ") { "${it.courseCode} at ${it.timeLabel} (${it.venue})" }
                "$userName, here is your timetable for today ($todayName):\n• $list"
            } else if (timetable.isNotEmpty()) {
                val all = timetable.take(4).joinToString("\n• ") { "${it.courseCode} (${it.dayOfWeek} ${it.timeLabel} @ ${it.venue})" }
                "No classes today ($todayName). Next saved classes:\n• $all"
            } else {
                "No classes saved on your timetable yet, $userName. Add courses or ask me to build your timetable anytime!"
            }
        }
        if ((lower.contains("my task") || lower.contains("todo") || lower.contains("pending task") || lower == "tasks") && !isKnowledgeQuestionAboutTopic(lower)) {
            val pending = tasks.filter { !it.completed }
            return if (pending.isNotEmpty()) {
                "$userName, you have ${pending.size} pending task(s):\n• " + pending.take(5).joinToString("\n• ") { "${it.title} (${it.dueLabel})" }
            } else {
                "All clear, $userName! Zero pending tasks on your list."
            }
        }
        if ((lower.contains("weather") || lower.contains("rain") || lower.contains("temperature today")) &&
            !lower.contains("thermal") && !lower.contains("convert")
        ) {
            val todayName = SimpleDateFormat("EEEE", Locale.US).format(Date())
            return JarvisWeatherAdvisor.buildAdvice(weatherSummary, timetable, todayName)
        }

        // 8. Multi-Domain Knowledge Router (Understands Intent First — Never Forces Unrelated Physics!)
        routeMultiDomainKnowledge(lower, school, userName)?.let { return it }

        // 8b. Shared Coreference Follow-Ups, Structured Comparisons, Study/Project Planning & Honest Capability Limits
        if (analysis.intentKind == JarvisIntentKind.FOLLOW_UP_REFERENCE ||
            analysis.intentKind == JarvisIntentKind.RESEARCH_WEB ||
            analysis.intentKind == JarvisIntentKind.DIAGNOSTICS_OR_CAPABILITIES ||
            lower.startsWith("compare ") || lower.contains(" vs ") || lower.contains("difference between ") ||
            lower.startsWith("create a study plan") || lower.startsWith("plan ")
        ) {
            EngineeredLocalReasoningProvider.tryGenerateStructuredReply(
                analysis = analysis,
                sessionTurns = sessionTurns,
                profile = memory,
                pdfs = pdfs,
                tasks = tasks,
                timetable = timetable,
                voiceStyle = voiceStyle
            )?.let { return it }
        }

        // 9. Gist, Casual Chat, Encouragement & Humor Engine
        if (isGistOrCasualChat(raw, mode)) {
            return buildGistReply(raw, lower, mode, userName, school, weatherSummary, isCasualMix, recentMessages)
        }

        // 10. Ambiguity Check: Only for contentless pronoun-only stems ("solve it", "explain this")
        if (isAmbiguousPrompt(lower)) {
            return "$userName, could you clarify what you'd like me to solve, summarize, or look up? Mention the topic, expression, or PDF name and I'll handle it right away."
        }

        // 11. Question-Aware Honest Offline Answer vs Concise Offline Fallback
        if (isInformationalQuestion(raw)) {
            val cleanTopic = raw.replace("?", "").trim()
            return "You asked: \"$cleanTopic\".\n\n" +
                "I'm currently running in Offline Brain mode, so live web research and full cloud AI synthesis need an active online session (Offline Mode OFF).\n\n" +
                "If this question comes from one of your ${pdfs.size} uploaded PDF(s), include the PDF name or keyword (e.g. \"from <course> pdf\"), or go online for a complete live answer."
        }

        val reaction = JarvisPersonalityEngine.pickHumanReaction(raw, mode)
        val recentHint = recentMessages.lastOrNull { it.sender == MessageSender.JARVIS.name }
            ?.text?.lineSequence()?.firstOrNull()?.take(70)
        val contextNote = if (!recentHint.isNullOrBlank() && (lower.contains("continue") || lower.contains("more"))) {
            "\nLast topic: \"$recentHint...\""
        } else ""
        return "${reaction}Got you, $userName — I heard \"$raw\". " +
            "Offline Mode is active right now, so tell me if you want to gist, calculate something, check a saved PDF, manage tasks/controls, or turn Offline Mode OFF for full cloud AI.$contextNote"
    }

    internal fun stripWakePrefix(raw: String): String =
        SharedIntelligenceCore.stripWakePrefix(raw)

    internal fun isGreeting(raw: String): Boolean =
        SharedIntelligenceCore.isGreeting(raw)

    internal fun isGistOrCasualChat(raw: String, mode: JarvisMode = JarvisMode.NORMAL): Boolean =
        SharedIntelligenceCore.isCasualChat(raw, mode)

    internal fun isInformationalQuestion(raw: String): Boolean =
        SharedIntelligenceCore.isInformationalQuestion(raw)

    internal fun isImperativeDeviceCommand(lower: String): Boolean {
        return Regex(
            "^(?:please\\s+|abeg\\s+|jarvis[,\\s]*)?(?:turn\\s+on|turn\\s+off|switch\\s+on|switch\\s+off|on\\s+|off\\s+|" +
                "enable|disable|set\\s+(?:volume|brightness|alarm|timer|screen\\s+timeout)|" +
                "increase|reduce|mute|unmute|open|launch|call|dial|answer|pick|reject|end|play|pause|resume|next|previous|" +
                "lock\\s+screen|take\\s+a\\s+screenshot|screenshot\\b|connect\\s+bluetooth|connect\\s+to|sync\\s+|remind\\s+me|" +
                "add\\s+task|go\\s+online|go\\s+offline)\\b"
        ).containsMatchIn(lower.trim()) ||
            lower.contains("my notification") || lower.contains("unread notification") ||
            lower.contains("read my email") || lower.contains("check my email") || lower.contains("check email") ||
            lower.contains("turn on my") || lower.contains("turn off my")
    }

    internal fun buildGreetingReply(
        raw: String,
        userName: String,
        isCasualMix: Boolean,
        pdfCount: Int,
        batteryPercent: Int
    ): String {
        val lower = raw.lowercase()
        val timeGreeting = when {
            lower.contains("morning") -> "Good morning"
            lower.contains("afternoon") -> "Good afternoon"
            lower.contains("evening") -> "Good evening"
            lower.contains("how far") || lower.contains("waxup") || lower.contains("wassup") -> "How far"
            else -> "Hey"
        }
        val pool = if (lower.contains("waxup") || lower.contains("how far") || isCasualMix) {
            listOf(
                "How far $userName! Everything locked in and running smooth. What's on your mind today? ⚡",
                "Hey $userName! Right here and ready. What are we getting into? 🚀",
                "Oya $userName, talk to me! How's your day moving? 😄"
            )
        } else {
            listOf(
                "Hey $userName! All systems active and locked in. What are we tackling today? ⚡",
                "Good to have you here, $userName. What's on your mind? 🚀",
                "Hey there, $userName! Standing by and ready for whatever's next. What's up? 😄"
            )
        }
        return pool[kotlin.math.abs(raw.hashCode()) % pool.size]
    }

    private fun buildGistReply(
        raw: String,
        lower: String,
        mode: JarvisMode,
        userName: String,
        school: String,
        weatherSummary: String,
        isCasualMix: Boolean,
        recentMessages: List<ChatMessageRecord>
    ): String {
        return when {
            lower.contains("roast") || mode == JarvisMode.ROAST ->
                "Alright $userName, quick friendly roast: you keep ten open tabs running in your head at once, run purely on ambition, and still expect effortless 10/10 execution! 😂 Now serious talk — what are we conquering next?"
            lower.contains("hype") || mode == JarvisMode.HYPE ->
                "Listen up $userName! Nobody matches your consistency when you lock in. Whatever goal is in front of us today, it's already handled — tell me the target! 🔥"
            lower.contains("joke") || lower.contains("crack me") || lower.contains("make me laugh") ->
                "Why did the programmer quit his job? Because he didn't get arrays! 😄 Want another one or just gist?"
            lower.contains("thank") || lower.contains("tnx") || lower.contains("appreciate") || lower.contains("you try") || lower.contains("nice one") ->
                "Always got your back, $userName! Anytime — what's next on the radar?"
            lower.contains("good night") || lower.contains("goodnight") ->
                "Rest well, $userName! Recharge properly tonight — tomorrow we go again at full power."
            lower.contains("tired") || lower.contains("stressed") ->
                "I feel you, $userName. Engineering life plus daily hustle isn't beans — grab some water, drop the workload for 10 minutes, and gist with me or let me take notes/tasks off your hands."
            lower.contains("bored") || lower.contains("gist") || lower.contains("talk to me") || lower.contains("chat with me") || lower.contains("make we talk") || lower.contains("cruise") -> {
                val schoolPart = if (school.isNotBlank()) " at $school" else ""
                val banterPool = if (isCasualMix) {
                    listOf(
                        "Oya gist me $userName! How side dey today — day calm or hustle plenty? Weather note: $weatherSummary.",
                        "I dey ready for gist, $userName! Tell me wetin sup today or pick a topic: daily life, tech, football, or quick brain teaser!"
                    )
                } else {
                    listOf(
                        "I'm right here, $userName! What's on your mind today — updates$schoolPart, tech/AI, football, or a project idea? Weather: $weatherSummary.",
                        "Let's chat! Tell me how your day is going, $userName — any interesting moment or idea on your mind?"
                    )
                }
                banterPool[kotlin.math.abs(raw.hashCode() + recentMessages.size) % banterPool.size]
            }
            lower.contains("lol") || lower.contains("lmao") || lower.contains("haha") || lower.contains("hehe") ->
                "Hahaha 😂 glad that landed, $userName! What's on your mind next?"
            lower.contains("ok") || lower == "cool" || lower == "alright" || lower == "awesome" || lower == "great" ->
                "Solid, $userName. Whenever you're ready — question, task, or gist — just say the word."
            else ->
                "I'm all ears, $userName! Tell me what's happening — whether it's casual gist, a question you want explained, or something from your PDFs."
        }
    }

    private fun isKnowledgeQuestionAboutTopic(lower: String): Boolean {
        return lower.startsWith("what is ") || lower.startsWith("define ") ||
            lower.startsWith("explain ") || lower.startsWith("how does ") ||
            lower.contains("class of ") || lower.contains("classification")
    }

    internal fun hasKnowledgeKeyword(lower: String): Boolean {
        val keywords = listOf(
            "algorithm", "big o", "time complexity", "binary search", "linked list", "recursion", "kotlin", "python",
            "java", "database", "sql", "rest api", "http", "oop", "inheritance", "polymorphism", "wifi", "bluetooth",
            "gps", "internet", "operating system", "chemistry", "molarity", "mole", "stoichiometry", "acid", "base",
            "titration", "redox", "periodic table", "avogadro", "biology", "cell", "mitochondria", "photosynthesis",
            "osmosis", "diffusion", "dna", "rna", "mitosis", "meiosis", "enzyme", "genetics", "ohm", "voltage",
            "current", "resistance", "kirchhoff", "coulomb", "gauss", "faraday", "capacitance", "newton", "kinematic",
            "velocity", "acceleration", "momentum", "kinetic energy", "potential energy", "optics", "calculus",
            "differential", "integral", "laplace", "matrix", "determinant", "trigonometry", "derivative",
            "eigenvalue", "mth 201", "thermodynamic", "first law", "second law", "carnot", "enthalpy", "entropy",
            "mee 201", "fluid mechanic", "bernoulli", "continuity equation", "reynolds", "viscosity", "mee 202",
            "strength of material", "young's modulus", "young modulus", "hooke", "tensile stress", "direct strain",
            "mee 203", "bending moment", "probability", "mean", "median", "standard deviation", "variance",
            "quadratic", "who are you", "what can you do", "what is jarvis"
        )
        return keywords.any { lower.contains(it) }
    }

    private fun searchUploadedPdfs(
        raw: String,
        lower: String,
        pdfs: List<PdfVaultItem>,
        userName: String = "Sir"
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
            return "You have ${pdfs.size} saved PDF(s) in your vault, $userName:\n• $list"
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
            "I found \"${matchedPdf.title}\" (${matchedPdf.pageCount} pages), $userName, but it appears to be an image-only scan without embedded text. Ask me while online with Gemini Vision to read every page!"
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
            lower.contains("who am i") || lower.contains("what is my name") || lower.contains("what are my courses") ||
            lower.contains("my goal") || lower.contains("my project") || lower.contains("you recall") ||
            lower.contains("my school") || lower.contains("who are my friends")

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
            if (profile.friends.isNotBlank()) parts.add("• Circle: ${profile.friends}")
            if (profile.yesterdayNote.isNotBlank()) parts.add("• Recent Note: ${profile.yesterdayNote}")
        }
        val lastUserTopic = recentMessages.asReversed().firstOrNull {
            it.sender == MessageSender.USER.name && it.text.length > 8 && !it.text.lowercase().contains("remember")
        }?.text
        if (!lastUserTopic.isNullOrBlank()) {
            parts.add("• Earlier in this chat: \"${lastUserTopic.take(90)}\"")
        }

        return if (parts.isNotEmpty()) {
            "Here is what I have stored in memory:\n${parts.joinToString("\n")}"
        } else {
            "I don't have a saved memory matching that yet — tell me what you'd like me to remember and I'll store it."
        }
    }

    private fun routeMultiDomainKnowledge(lower: String, school: String, userName: String): String? {
        return when {
            // Identity & Assistant Capabilities
            listOf("who are you", "what are you", "what is jarvis", "who made you", "what can you do").any { lower.contains(it) } -> {
                val ctx = if (school.isNotBlank()) " ($school)" else ""
                "I'm J.A.R.V.I.S., your personal AI assistant and study partner, $userName$ctx.\n" +
                    "• Online: Full cloud AI reasoning, deep multi-source internet research, cloud sync, and vision.\n" +
                    "• Offline: Step-by-step calculations, unit conversions, uploaded PDF Q&A, quizzes/CBT/tests, timetable & tasks, phone controls, and casual conversation!"
            }

            // Networking, Connectivity & Everyday Tech Questions
            (lower.contains("wifi") || lower.contains("wi-fi")) && isKnowledgeQuestionAboutTopic(lower) ->
                "How Wi-Fi Works:\n• Wi-Fi transmits data using radio waves (mainly 2.4 GHz for wider range and 5 GHz for faster speeds).\n• Your router converts internet packets from fiber/cellular lines into IEEE 802.11 radio signals picked up by your phone's Wi-Fi antenna."
            lower.contains("bluetooth") && isKnowledgeQuestionAboutTopic(lower) ->
                "How Bluetooth Works:\n• Bluetooth is a short-range wireless standard (~2.4 GHz ISM band) using frequency-hopping spread spectrum.\n• It pairs devices cleanly at low power for audio, file transfers, and accessories within ~10 meters."
            (lower.contains("gps") || lower.contains("location")) && isKnowledgeQuestionAboutTopic(lower) ->
                "How GPS Works:\n• Your phone receives timing signals from at least 4 satellites orbiting Earth.\n• Using trilateration (measuring signal travel time × speed of light), it computes latitude, longitude, and altitude."
            lower.contains("operating system") || lower.contains("how does android work") ->
                "Operating System (OS) Role:\n• Manages CPU scheduling, RAM allocation, storage, hardware drivers, and app sandboxing.\n• Android runs an optimized Linux kernel underneath ART (Android Runtime) and Jetpack app layers."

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
                    lower.contains("rest api") || lower.contains("http") ->
                        "HTTP & REST API Basics:\n• GET retrieves data, POST creates resources, PUT/PATCH updates, DELETE removes.\n• Common status codes: 200 OK, 201 Created, 400 Bad Request, 401 Unauthorized, 404 Not Found, 500 Server Error."
                    else ->
                        "Software & Computing Reference:\n• Clean modular functions separate UI, state, and data layers.\n• State your exact language or bug (Kotlin, Python, SQL, HTTP) and I'll walk through the solution step by step."
                }
            }

            // Statistics & Probability
            listOf("standard deviation", "variance", "probability", "quadratic formula", "mean median").any { lower.contains(it) } ->
                "Statistics & Algebra Reference:\n• Mean: x̄ = (Σx) / n • Median: middle sorted value\n• Sample Variance: s² = Σ(x - x̄)² / (n - 1); Std Dev: s = √s²\n• Probability: P(A∪B) = P(A) + P(B) - P(A∩B)\n• Quadratic Formula: x = (-b ± √(b² - 4ac)) / (2a)"

            // Chemistry
            listOf("chemistry", "molarity", "mole", "stoichiometry", "acid", "base", "ph ", "titration", "redox", "oxidation", "reduction", "periodic table", "avogadro").any { lower.contains(it) } ->
                "Chemistry Quick Reference:\n• Moles: n = mass (g) / Molar Mass (g/mol)\n• Molarity: M = moles of solute / Volume (L); Dilution: M₁V₁ = M₂V₂\n• pH = -log₁₀[H⁺] (pH + pOH = 14 at 25°C)\n• Ideal Gas: PV = nRT (R = 8.314 J/mol·K)\n• OIL RIG: Oxidation Is Loss, Reduction Is Gain of electrons."

            // Biology
            listOf("biology", "cell", "mitochondria", "photosynthesis", "osmosis", "diffusion", "dna", "rna", "mitosis", "meiosis", "enzyme", "genetics", "sickle").any { lower.contains(it) } ->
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

    private fun isAmbiguousPrompt(lower: String): Boolean {
        val ambiguousStems = setOf(
            "solve it", "explain it", "explain this", "help me", "do it", "check it",
            "what about that", "what is this", "calculate this", "answer it", "help", "why", "why?"
        )
        return lower.trim() in ambiguousStems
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
        return "Result for $candidate = **$formatted**"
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

