package com.example.intelligence

import com.example.data.EdgeDiagnosticResult
import com.example.data.JarvisMathEngine
import com.example.data.JarvisMemoryManager
import com.example.model.ChatMessageRecord
import com.example.model.JarvisMemoryItem
import com.example.model.JarvisMode
import com.example.model.MessageSender
import com.example.model.PdfVaultItem
import com.example.model.StudyMessage
import com.example.model.UserProfileMemory
import java.util.Locale

enum class IntelligenceSurface(val label: String) {
    MAIN_CHAT("Main JARVIS"),
    STUDY_TUTOR("Study with J"),
    OFFLINE_BRAIN("Offline Brain"),
    BACKGROUND_VOICE("Background Voice")
}

enum class JarvisIntentKind {
    GREETING,
    CASUAL_CHAT,
    CORRECTION,
    FOLLOW_UP_REFERENCE,
    MEMORY_QUERY,
    MATH_OR_LOGIC,
    ACADEMIC_STUDY,
    DEVICE_COMMAND,
    RESEARCH_WEB,
    DIAGNOSTICS_OR_CAPABILITIES,
    AMBIGUOUS_OR_INCOMPLETE
}

data class SharedConversationTurn(
    val isUser: Boolean,
    val text: String
)

data class ResolvedCoreference(
    val originalPrompt: String,
    val resolvedTopic: String,
    val referencedItemText: String? = null,
    val ordinalIndex: Int? = null,
    val wantsSimpler: Boolean = false,
    val wantsExample: Boolean = false,
    val wantsContinuation: Boolean = false,
    val wantsEarlierRecap: Boolean = false
)

data class SharedCapabilitySnapshot(
    val isOnline: Boolean,
    val offlineForced: Boolean,
    val loadedPdfCount: Int,
    val supabaseConfigured: Boolean,
    val lastEdgeDiagnostic: EdgeDiagnosticResult?,
    val localProviderName: String,
    val hasOnDeviceNeuralModel: Boolean
) {
    fun toPromptLine(): String {
        val netLabel = when {
            offlineForced -> "OFFLINE FORCED (Mobile/Cloud AI paused; local math, PDFs, memory, Study 1.0/2.1 & device tools active)"
            !isOnline -> "DISCONNECTED (No network; local reasoning, PDFs, math & memory active — never claim live web search succeeded)"
            else -> {
                val edgeNote = lastEdgeDiagnostic?.let {
                    if (it.call1Ok && it.call2Ok) "Supabase /${it.endpointSlug} (${it.call1Provider}) + Gemini"
                    else if (it.call1Ok) "Supabase /${it.endpointSlug} + Gemini failover"
                    else "Gemini active"
                } ?: "Supabase Edge + Gemini active"
                "ONLINE ($edgeNote)"
            }
        }
        return "Runtime State: $netLabel | Local Engine: $localProviderName | Saved PDFs: $loadedPdfCount"
    }
}

data class SharedTurnAnalysis(
    val surface: IntelligenceSurface,
    val rawInput: String,
    val normalizedInput: String,
    val intentKind: JarvisIntentKind,
    val suggestedMode: JarvisMode,
    val isGreeting: Boolean,
    val isCasualTurn: Boolean,
    val isCorrection: Boolean,
    val correctionDetail: String? = null,
    val coreference: ResolvedCoreference? = null,
    val clarificationQuestion: String? = null,
    val relevantMemories: List<JarvisMemoryItem> = emptyList(),
    val compressedSessionSummary: String = "",
    val capabilitySnapshot: SharedCapabilitySnapshot,
    val promptAddendum: String = ""
)

/**
 * Unified intent understanding, coreference resolution, session-isolated context building,
 * and shared capability awareness across Main JARVIS, Offline Brain, and Study with J.
 */
object SharedIntelligenceCore {

    private val WAKE_PREFIX_REGEX = Regex(
        "^(?:hey\\s+|hi\\s+|hello\\s+|yo\\s+|ok\\s+|okay\\s+)?(?:jarvis|j\\.a\\.r\\.v\\.i\\.s\\.?)[,!:\\s]*",
        RegexOption.IGNORE_CASE
    )

    private val GREETING_SINGLE_WORDS = setOf(
        "hi", "hii", "hiii", "hello", "helo", "hey", "heyy", "heya", "yo", "hola", "greetings",
        "morning", "afternoon", "evening", "sup", "wassup", "whassup", "waxup", "howfa", "salut"
    )

    private val GREETING_VOCATIVES = setOf(
        "man", "dude", "bro", "brother", "boss", "chief", "sir", "mate", "buddy", "pal", "fam",
        "g", "gee", "ghee", "guy", "friend", "jarvis", "j", "ai", "assistant", "there", "my", "dear"
    )

    private val GREETING_MULTI_PHRASES = setOf(
        "good morning", "good afternoon", "good evening", "good day", "whats up", "what is up",
        "what up", "whats good", "what is good", "how far", "how are you", "how are u",
        "how you doing", "how u doing", "hows it going", "how is it going", "hows your day",
        "how is your day", "you good", "all good", "how things", "how body", "how you dey"
    )

    private val CASUAL_PHRASES = listOf(
        "gist", "let's gist", "lets gist", "gist me", "give me gist", "any gist",
        "cruise", "let's talk", "lets talk", "talk to me", "chat with me", "make we talk",
        "wetin dey", "wetin happen", "any update", "i'm bored", "im bored", "bored",
        "i'm tired", "im tired", "stressed", "hype me", "roast me", "tell me a joke",
        "tell a joke", "crack me up", "make me laugh", "joke", "thank you", "thanks",
        "thank u", "tnx", "appreciate", "well done", "nice one", "good job",
        "good night", "goodnight", "bye", "goodbye", "see you", "later",
        "lol", "lmao", "haha", "hehe", "cool", "alright", "okay", "ok", "awesome", "great"
    )

    private val AMBIGUOUS_STEMS = setOf(
        "explain", "solve", "calculate", "compute", "compare", "define", "analyze", "analyse",
        "help", "help me", "solve it", "explain it", "explain this", "do it", "check it",
        "what about that", "what is this", "calculate this", "answer it", "tell me about",
        "fix it", "why", "how"
    )

    fun stripWakePrefix(raw: String): String {
        val trimmed = raw.trim()
        val stripped = trimmed.replace(WAKE_PREFIX_REGEX, "").trim()
        return stripped.ifBlank { trimmed }
    }

    fun isGreeting(raw: String): Boolean {
        val cleaned = stripWakePrefix(raw)
            .lowercase(Locale.ROOT)
            .replace("'", "")
            .replace(Regex("[!.,?\\-]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isBlank()) return false
        if (cleaned in GREETING_SINGLE_WORDS || cleaned in GREETING_MULTI_PHRASES) return true

        val words = cleaned.split(" ").filter { it.isNotBlank() }
        if (words.size in 1..4) {
            val nonVocatives = words.filterNot { it in GREETING_VOCATIVES }
            val nonVocativeJoined = nonVocatives.joinToString(" ")
            if (nonVocativeJoined in GREETING_SINGLE_WORDS || nonVocativeJoined in GREETING_MULTI_PHRASES) {
                return true
            }
            if (words.first() in GREETING_SINGLE_WORDS &&
                words.drop(1).all { it in GREETING_VOCATIVES || it in setOf("up", "there") }
            ) {
                return true
            }
        }
        return false
    }

    fun isCasualChat(raw: String, mode: JarvisMode = JarvisMode.NORMAL): Boolean {
        if (isGreeting(raw)) return false
        val emojiAnalysis = EmojiUnderstandingEngine.analyzeEmojis(raw)
        if (emojiAnalysis.isEmojiOnly) return true
        val cleaned = stripWakePrefix(raw)
            .lowercase(Locale.ROOT)
            .replace(Regex("[!.,?]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isBlank()) return false
        if (isInformationalQuestion(raw) && hasAcademicOrTechnicalKeyword(cleaned)) return false
        if (mode == JarvisMode.JIST && !isInformationalQuestion(raw)) return true
        return CASUAL_PHRASES.any { cue ->
            cleaned == cue || Regex("\\b${Regex.escape(cue)}\\b").containsMatchIn(cleaned)
        }
    }

    fun isExplicitCorrection(raw: String): Boolean {
        val lower = stripWakePrefix(raw).lowercase(Locale.ROOT).trim()
        return lower.startsWith("no, ") ||
            lower.startsWith("nope,") ||
            lower.contains("i meant ") ||
            lower.contains("not that") ||
            lower.contains("that's wrong") ||
            lower.contains("thats wrong") ||
            lower.contains("you misunderstood") ||
            lower.contains("you got it wrong") ||
            lower.startsWith("actually, ") ||
            lower.startsWith("actually use ") ||
            lower.startsWith("correction:") ||
            lower.contains("don't call me") ||
            lower.contains("dont call me") ||
            lower.contains("stop calling me") ||
            lower.contains("never call me") ||
            lower.contains("call me ") ||
            lower.contains("address me as ")
    }

    fun isInformationalQuestion(raw: String): Boolean {
        val clean = stripWakePrefix(raw).lowercase(Locale.ROOT).trim()
        if (clean.isBlank() || isGreeting(raw)) return false
        if (clean.endsWith("?")) return true
        return Regex(
            "^(?:what(?:'s|\\s+is|\\s+are|\\s+was|\\s+were|\\s+does|\\s+do|\\s+did|\\s+causes|\\s+happens)?|" +
                "who(?:'s|\\s+is|\\s+are|\\s+was|\\s+were|\\s+invented|\\s+discovered|\\s+created)?|" +
                "where(?:\\s+is|\\s+are|\\s+can|\\s+do)?|" +
                "when(?:\\s+did|\\s+was|\\s+is|\\s+do)?|" +
                "why(?:\\s+is|\\s+are|\\s+does|\\s+do|\\s+did|\\s+would)?|" +
                "how(?:\\s+does|\\s+do|\\s+did|\\s+is|\\s+are|\\s+can|\\s+to|\\s+many|\\s+much|\\s+long)?|" +
                "which(?:\\s+is|\\s+are|\\s+one)?|" +
                "define|explain|describe|compare|contrast|differentiate|calculate|compute|solve|derive|prove|" +
                "teach\\s+me|break\\s+down|state\\s+the|difference\\s+between|meaning\\s+of|formula\\s+for|tell\\s+me\\s+about)\\b"
        ).containsMatchIn(clean)
    }

    fun hasAcademicOrTechnicalKeyword(lower: String): Boolean {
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
            "quadratic", "kelvin", "celsius", "fahrenheit"
        )
        return keywords.any { lower.contains(it) }
    }

    fun resolveCoreference(
        rawInput: String,
        sessionTurns: List<SharedConversationTurn>,
        attachedPdfTitle: String? = null
    ): ResolvedCoreference? {
        val clean = stripWakePrefix(rawInput).trim()
        val lower = clean.lowercase(Locale.ROOT)
        val lastAssistant = sessionTurns.lastOrNull { !it.isUser }?.text.orEmpty()
        val lastUserTopic = sessionTurns.asReversed()
            .firstOrNull { it.isUser && it.text.trim() != rawInput.trim() && !isGreeting(it.text) && it.text.length > 6 }
            ?.text.orEmpty()

        val wantsEarlierRecap = lower.contains("what did we discuss") || lower.contains("what we discussed") ||
            lower.contains("earlier topic") || lower.contains("recap our") || lower.contains("remind me what we talked")

        val ordinalIdx = when {
            Regex("\\b(?:first|1st|number\\s*1|option\\s*1|part\\s*1|point\\s*1)\\b").containsMatchIn(lower) -> 0
            Regex("\\b(?:second|2nd|number\\s*2|option\\s*2|part\\s*2|point\\s*2)\\b").containsMatchIn(lower) -> 1
            Regex("\\b(?:third|3rd|number\\s*3|option\\s*3|part\\s*3|point\\s*3)\\b").containsMatchIn(lower) -> 2
            Regex("\\b(?:fourth|4th|number\\s*4|option\\s*4|part\\s*4|point\\s*4)\\b").containsMatchIn(lower) -> 3
            else -> null
        }

        val wantsSimpler = lower.contains("simpler") || lower.contains("simple terms") ||
            lower.contains("break it down") || lower.contains("like a beginner") || lower.contains("easier")
        val wantsExample = lower.contains("example") || lower.contains("analogy") || lower.contains("real life")
        val wantsContinue = lower in setOf("continue", "go on", "more", "next", "keep going", "tell me more") ||
            lower.startsWith("continue ") || lower.contains("continue explaining")

        val hasDeictic = Regex("\\b(it|that|this|those|one)\\b").containsMatchIn(lower) &&
            (lower.split(Regex("\\s+")).size <= 10)

        if (!wantsEarlierRecap && ordinalIdx == null && !wantsSimpler && !wantsExample && !wantsContinue && !hasDeictic) {
            return null
        }

        val extractedListItems = extractEnumeratedItems(lastAssistant)
        val referencedItem = ordinalIdx?.let { idx -> extractedListItems.getOrNull(idx) }

        val resolvedTopic = referencedItem
            ?: lastUserTopic.takeIf { it.isNotBlank() }
            ?: attachedPdfTitle?.takeIf { it.isNotBlank() }
            ?: lastAssistant.lines().firstOrNull { it.isNotBlank() }?.take(90)
            ?: ""

        if (resolvedTopic.isBlank() && !wantsEarlierRecap) return null

        return ResolvedCoreference(
            originalPrompt = clean,
            resolvedTopic = resolvedTopic,
            referencedItemText = referencedItem,
            ordinalIndex = ordinalIdx,
            wantsSimpler = wantsSimpler,
            wantsExample = wantsExample,
            wantsContinuation = wantsContinue,
            wantsEarlierRecap = wantsEarlierRecap
        )
    }

    internal fun extractEnumeratedItems(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val numberedRegex = Regex("^\\s*(?:\\d+[.)]|Part\\s+\\d+\\s*[—:\\-]|Step\\s+\\d+\\s*[—:\\-]|[•\\-*])\\s*(.+)$", RegexOption.IGNORE_CASE)
        return text.lines()
            .mapNotNull { line ->
                numberedRegex.find(line.trim())?.groupValues?.getOrNull(1)?.trim()
            }
            .filter { it.length >= 6 }
    }

    fun compressOlderTurns(sessionTurns: List<SharedConversationTurn>, recentWindow: Int = 6): String {
        val clean = sessionTurns.filter { it.text.isNotBlank() }
        if (clean.size <= recentWindow) return ""
        val older = clean.dropLast(recentWindow).takeLast(10)
        if (older.isEmpty()) return ""
        return buildString {
            append("SESSION SUMMARY (older turns in this session):\n")
            older.chunked(2).forEach { pair ->
                val u = pair.firstOrNull { it.isUser }?.text?.take(70)
                val a = pair.firstOrNull { !it.isUser }?.text?.take(85)
                if (!u.isNullOrBlank()) {
                    append("- User: \"$u\" -> J: \"${a.orEmpty()}\"\n")
                }
            }
        }.trim()
    }

    fun analyzeTurn(
        surface: IntelligenceSurface,
        rawInput: String,
        sessionTurns: List<SharedConversationTurn>,
        memoryManager: JarvisMemoryManager? = null,
        attachedPdf: PdfVaultItem? = null,
        pdfs: List<PdfVaultItem> = emptyList(),
        currentMode: JarvisMode = JarvisMode.NORMAL,
        isOnline: Boolean = true,
        offlineForced: Boolean = false,
        supabaseConfigured: Boolean = false,
        lastEdgeDiagnostic: EdgeDiagnosticResult? = null,
        localProviderName: String = "EngineeredLocalReasoningProvider (Deterministic Math, PDF-BM25, Coreference & Memory)",
        hasOnDeviceNeuralModel: Boolean = false,
        skipAutoCorrectionSave: Boolean = false
    ): SharedTurnAnalysis {
        val stripped = stripWakePrefix(rawInput)
        val greeting = isGreeting(stripped) || isGreeting(rawInput)
        val normalized = if (greeting) {
            stripped.trim()
        } else {
            ContextAndNluEngine.normalizeNaturalText(stripped).ifBlank { stripped }.trim()
        }
        val lower = normalized.lowercase(Locale.ROOT)
        val capability = SharedCapabilitySnapshot(
            isOnline = isOnline && !offlineForced,
            offlineForced = offlineForced,
            loadedPdfCount = pdfs.size,
            supabaseConfigured = supabaseConfigured,
            lastEdgeDiagnostic = lastEdgeDiagnostic,
            localProviderName = localProviderName,
            hasOnDeviceNeuralModel = hasOnDeviceNeuralModel
        )

        val casual = !greeting && isCasualChat(normalized, currentMode)
        val correction = isExplicitCorrection(normalized)
        if (correction && !skipAutoCorrectionSave) {
            memoryManager?.recordExplicitCorrection(normalized)
        }

        val dispatch = HelperAgentsEngine.classifyAndRoute(
            rawInput = normalized,
            hasAttachedImage = false,
            inStudyMode = surface == IntelligenceSurface.STUDY_TUTOR
        )

        val coref = if (!greeting && !casual) {
            resolveCoreference(normalized, sessionTurns, attachedPdf?.title)
        } else null

        val hasMath = JarvisMathEngine.evaluateQuery(normalized) != null ||
            Regex("^[0-9.(sqrt|sin|cos|tan|log|ln)\\s+\\-*/^%]+=?$").matches(lower) ||
            Regex("(?:what is|calculate|compute|solve)\\s+.*\\d").containsMatchIn(lower)

        val isMemoryQuery = lower.contains("remember") || lower.contains("who am i") ||
            lower.contains("my courses") || lower.contains("my profile") || lower.contains("my project") ||
            (coref?.wantsEarlierRecap == true)

        val intentKind = when {
            greeting -> JarvisIntentKind.GREETING
            correction -> JarvisIntentKind.CORRECTION
            casual -> JarvisIntentKind.CASUAL_CHAT
            dispatch.isSystemDiagnosticsQuery || dispatch.isBrainInventoryQuery || dispatch.isToolsInventoryQuery ->
                JarvisIntentKind.DIAGNOSTICS_OR_CAPABILITIES
            isMemoryQuery -> JarvisIntentKind.MEMORY_QUERY
            coref != null && (coref.referencedItemText != null || coref.wantsSimpler || coref.wantsExample || coref.wantsContinuation || lower.split(Regex("\\s+")).size <= 5) ->
                JarvisIntentKind.FOLLOW_UP_REFERENCE
            lower in AMBIGUOUS_STEMS && coref == null && attachedPdf == null ->
                JarvisIntentKind.AMBIGUOUS_OR_INCOMPLETE
            hasMath -> JarvisIntentKind.MATH_OR_LOGIC
            dispatch.shouldUseWebResearch ||
                com.example.viewmodel.JarvisResearchClassifier.needsOnlineResearch(normalized) ||
                lower.startsWith("search ") || lower.startsWith("look up ") || lower.startsWith("google ") ||
                (lower.contains("latest ") && (lower.contains("news") || lower.contains("score") || lower.contains("price"))) ->
                JarvisIntentKind.RESEARCH_WEB
            surface == IntelligenceSurface.STUDY_TUTOR || hasAcademicOrTechnicalKeyword(lower) || attachedPdf != null ->
                JarvisIntentKind.ACADEMIC_STUDY
            else -> JarvisIntentKind.ACADEMIC_STUDY
        }

        val clarification = if (intentKind == JarvisIntentKind.AMBIGUOUS_OR_INCOMPLETE) {
            when {
                lower.startsWith("compare") -> "What two things would you like me to compare?"
                lower.startsWith("calculate") || lower.startsWith("solve") ->
                    "Could you clarify the exact equation, values, or problem statement you'd like me to solve?"
                else -> "Could you clarify what topic, problem, or item you want me to explain or help with?"
            }
        } else null

        // Suppress unrelated personal memory injection on pure greetings or light banter
        val relevantMemories = if (greeting || (casual && !isMemoryQuery)) {
            emptyList()
        } else {
            val lookupQuery = coref?.resolvedTopic?.takeIf { it.isNotBlank() } ?: normalized
            memoryManager?.retrieveRelevantMemories(lookupQuery, maxItems = 5).orEmpty()
        }

        val compressedSummary = if (greeting) "" else compressOlderTurns(sessionTurns)

        val suggestedMode = when (intentKind) {
            JarvisIntentKind.GREETING, JarvisIntentKind.CASUAL_CHAT -> JarvisMode.JIST
            JarvisIntentKind.RESEARCH_WEB -> JarvisMode.SEARCH
            JarvisIntentKind.MATH_OR_LOGIC, JarvisIntentKind.ACADEMIC_STUDY ->
                if (surface == IntelligenceSurface.STUDY_TUTOR || currentMode == JarvisMode.STUDY) JarvisMode.STUDY else JarvisMode.NORMAL
            else -> currentMode
        }

        val addendum = buildString {
            append("[SHARED INTELLIGENCE CORE — ${surface.label}]\n")
            append("• Detected Intent: $intentKind\n")
            append("• ${capability.toPromptLine()}\n")
            if (greeting) {
                append("• DIRECTIVE: Respond with a warm, concise human greeting matching the user's vibe. Do NOT launch into any lecture, quiz check, or unrelated bio dump.\n")
            } else if (casual) {
                append("• DIRECTIVE: Casual banter/rapport turn. Reply warmly and concisely; do NOT force academic headings or quiz checks.\n")
            }
            if (correction) {
                append("• CORRECTION RECORDED: User corrected or refined a constraint (\"$normalized\"). Acknowledge briefly and apply immediately.\n")
            }
            if (coref != null) {
                append("• COREFERENCE RESOLVED: User reference maps to \"${coref.resolvedTopic.take(180)}\"")
                coref.referencedItemText?.let { append(" | Exact item #${(coref.ordinalIndex ?: 0) + 1}: \"$it\"") }
                append("\n")
            }
            if (compressedSummary.isNotBlank()) {
                append(compressedSummary).append("\n")
            }
            if (relevantMemories.isNotEmpty() && surface == IntelligenceSurface.MAIN_CHAT) {
                // Preferences/corrections carry high salience
                val corrections = relevantMemories.filter { it.key.contains("Correction", true) || it.key.contains("Preference", true) }
                if (corrections.isNotEmpty()) {
                    append("• ACTIVE USER PREFERENCES/CORRECTIONS: ${corrections.joinToString("; ") { it.content }}\n")
                }
            }
        }.trim()

        return SharedTurnAnalysis(
            surface = surface,
            rawInput = rawInput,
            normalizedInput = normalized,
            intentKind = intentKind,
            suggestedMode = suggestedMode,
            isGreeting = greeting,
            isCasualTurn = casual,
            isCorrection = correction,
            correctionDetail = if (correction) normalized else null,
            coreference = coref,
            clarificationQuestion = clarification,
            relevantMemories = relevantMemories,
            compressedSessionSummary = compressedSummary,
            capabilitySnapshot = capability,
            promptAddendum = addendum
        )
    }

    fun chatRecordsToTurns(records: List<ChatMessageRecord>): List<SharedConversationTurn> =
        records.filter { it.text.isNotBlank() }.map {
            SharedConversationTurn(
                isUser = MessageSender.fromRaw(it.sender) == MessageSender.USER,
                text = it.text.trim()
            )
        }

    fun studyMessagesToTurns(records: List<StudyMessage>): List<SharedConversationTurn> =
        records.filter { it.text.isNotBlank() }.map {
            SharedConversationTurn(isUser = it.isFromUser, text = it.text.trim())
        }
}
