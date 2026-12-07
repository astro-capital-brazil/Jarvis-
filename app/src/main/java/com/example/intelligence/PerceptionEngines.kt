package com.example.intelligence

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

/**
 * Capability 1: Live Screen Intelligence.
 * Maintains bounded session context during permitted screen sharing, extracts visible entities,
 * deadlines, URLs, and instructions, and enforces explicit Pause / Resume / Stop controls so
 * JARVIS never captures silently while paused or unpermitted.
 */
data class ScreenContextSnapshot(
    val id: String = UUID.randomUUID().toString(),
    val foregroundApp: String,
    val visibleText: String,
    val summary: String,
    val extractedInstructions: List<String> = emptyList(),
    val extractedEntities: List<String> = emptyList(),
    val academicDetected: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis()
)

enum class PerceptionSessionState {
    OFF,
    ACTIVE,
    PAUSED
}

data class ScreenPerceptionStatus(
    val state: PerceptionSessionState = PerceptionSessionState.OFF,
    val snapshotCount: Int = 0,
    val lastForegroundApp: String = "",
    val lastCapturedAtMillis: Long = 0L,
    val lastSummary: String = ""
)

class LiveScreenIntelligenceEngine {

    private val _status = MutableStateFlow(ScreenPerceptionStatus())
    val status: StateFlow<ScreenPerceptionStatus> = _status.asStateFlow()

    private val _sessionHistory = MutableStateFlow<List<ScreenContextSnapshot>>(emptyList())
    val sessionHistory: StateFlow<List<ScreenContextSnapshot>> = _sessionHistory.asStateFlow()

    fun startSession() {
        _status.value = _status.value.copy(state = PerceptionSessionState.ACTIVE)
    }

    fun pausePerception() {
        if (_status.value.state == PerceptionSessionState.ACTIVE) {
            _status.value = _status.value.copy(state = PerceptionSessionState.PAUSED)
        }
    }

    fun resumePerception() {
        if (_status.value.state == PerceptionSessionState.PAUSED) {
            _status.value = _status.value.copy(state = PerceptionSessionState.ACTIVE)
        }
    }

    fun stopSession(clearHistory: Boolean = false) {
        _status.value = ScreenPerceptionStatus(state = PerceptionSessionState.OFF)
        if (clearHistory) {
            _sessionHistory.value = emptyList()
        }
    }

    fun canObserveScreen(isMediaProjectionActive: Boolean, isAccessibilityActive: Boolean): Boolean {
        val current = _status.value.state
        if (current == PerceptionSessionState.PAUSED) return false
        if (current == PerceptionSessionState.OFF && !isMediaProjectionActive && !isAccessibilityActive) return false
        return isMediaProjectionActive || isAccessibilityActive
    }

    /**
     * Ingests permitted visible screen text / frame summary into rolling session memory.
     * Returns null immediately if perception is paused or screen capture isn't permitted.
     */
    fun recordObservation(
        foregroundApp: String,
        visibleText: String,
        aiSummary: String? = null,
        hasPermittedCapture: Boolean = true
    ): ScreenContextSnapshot? {
        if (!hasPermittedCapture) return null
        if (_status.value.state == PerceptionSessionState.PAUSED) return null
        val cleanText = visibleText.trim()
        val cleanAi = aiSummary?.trim().orEmpty()
        if (cleanText.isBlank() && cleanAi.isBlank()) return null

        val sourceText = if (cleanAi.isNotBlank()) "$cleanAi\n$cleanText".trim() else cleanText
        val instructions = extractActionableInstructions(sourceText)
        val entities = extractKeyEntities(sourceText)
        val isAcademic = looksLikeAcademicContent(sourceText)
        val summaryLine = cleanAi.ifBlank {
            sourceText.replace(Regex("\\s+"), " ").take(220)
        }

        val snap = ScreenContextSnapshot(
            foregroundApp = foregroundApp.ifBlank { "Device Screen" },
            visibleText = cleanText.take(2800),
            summary = summaryLine,
            extractedInstructions = instructions,
            extractedEntities = entities,
            academicDetected = isAcademic
        )

        val updated = (_sessionHistory.value + snap).takeLast(MAX_SESSION_SNAPSHOTS)
        _sessionHistory.value = updated
        _status.value = _status.value.copy(
            state = PerceptionSessionState.ACTIVE,
            snapshotCount = updated.size,
            lastForegroundApp = snap.foregroundApp,
            lastCapturedAtMillis = snap.timestampMillis,
            lastSummary = snap.summary
        )
        return snap
    }

    fun buildSessionContextPrompt(userQuestion: String): String {
        val history = _sessionHistory.value
        val stateNote = when (_status.value.state) {
            PerceptionSessionState.ACTIVE -> "Live screen perception ACTIVE."
            PerceptionSessionState.PAUSED -> "Live screen perception PAUSED (using earlier captured session frames only)."
            PerceptionSessionState.OFF -> "Live screen sharing is OFF."
        }
        if (history.isEmpty()) {
            return "$stateNote User question: $userQuestion"
        }
        return buildString {
            append("[LIVE SCREEN SESSION INTELLIGENCE]\n")
            append("Status: $stateNote\n")
            history.takeLast(4).forEachIndexed { idx, s ->
                append("${idx + 1}. App=${s.foregroundApp}: ${s.summary.take(260)}")
                if (s.extractedInstructions.isNotEmpty()) {
                    append(" | Cues=${s.extractedInstructions.joinToString("; ")}")
                }
                if (s.extractedEntities.isNotEmpty()) {
                    append(" | Entities=${s.extractedEntities.joinToString(", ")}")
                }
                append("\n")
            }
            append("Answer clearly about what is on screen and maintain continuity for: \"$userQuestion\"")
        }.trim()
    }

    companion object {
        private const val MAX_SESSION_SNAPSHOTS = 12

        fun extractActionableInstructions(text: String): List<String> {
            if (text.isBlank()) return emptyList()
            val cues = listOf(
                "submit", "solve", "calculate", "derive", "due", "deadline", "upload",
                "register", "fill", "enter", "click", "reply", "assignment", "test", "quiz", "exam"
            )
            return text.lines()
                .map { it.trim() }
                .filter { line -> line.length in 8..180 && cues.any { line.lowercase(Locale.ROOT).contains(it) } }
                .distinct()
                .take(5)
        }

        fun extractKeyEntities(text: String): List<String> {
            val entities = linkedSetOf<String>()
            Regex("\\b[A-Z]{2,4}\\s?\\d{3}\\b").findAll(text).forEach { entities.add(it.value.uppercase()) }
            Regex("https?://[^\\s]+").findAll(text).forEach { entities.add(it.value.take(70)) }
            Regex("\\b(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday|tomorrow|today|\\d{1,2}:\\d{2}\\s?(?:am|pm)|\\d{1,2}\\s?(?:am|pm))\\b", RegexOption.IGNORE_CASE)
                .findAll(text)
                .forEach { entities.add(it.value) }
            Regex("₦\\s?[0-9,]+(?:\\.\\d{1,2})?").findAll(text).forEach { entities.add(it.value) }
            return entities.take(8)
        }

        fun looksLikeAcademicContent(text: String): Boolean {
            val lower = text.lowercase(Locale.ROOT)
            val cues = listOf(
                "assignment", "homework", "submit", "deadline", "quiz", "exam", "test ",
                "derive", "calculate", "theorem", "equation", "question 1", "q1", "lecture",
                "mee ", "mth ", "phy ", "chm ", "gst ", "thermodynamics", "fluid"
            )
            return cues.count { lower.contains(it) } >= 2 || Regex("\\b[A-Z]{2,4}\\s?\\d{3}\\b").containsMatchIn(text)
        }
    }
}

/**
 * Capability 2: Audio Intelligence Engine.
 * Handles permitted audio attachments / recorded voice notes (Play Policy compliant via
 * OpenDocument / user-triggered mic), enforces explicit Pause / Stop state and 20MB limit,
 * and records structured transcripts, translations, summaries, and extracted action items.
 */
data class AudioAnalysisResult(
    val id: String = UUID.randomUUID().toString(),
    val sourceLabel: String,
    val mimeType: String,
    val detectedLanguage: String,
    val transcript: String,
    val englishTranslation: String,
    val summary: String,
    val extractedInstructions: List<String> = emptyList(),
    val timestampMillis: Long = System.currentTimeMillis()
)

class AudioIntelligenceEngine {

    private val _sessionState = MutableStateFlow(PerceptionSessionState.OFF)
    val sessionState: StateFlow<PerceptionSessionState> = _sessionState.asStateFlow()

    private val _recentAnalyses = MutableStateFlow<List<AudioAnalysisResult>>(emptyList())
    val recentAnalyses: StateFlow<List<AudioAnalysisResult>> = _recentAnalyses.asStateFlow()

    fun setState(newState: PerceptionSessionState) {
        _sessionState.value = newState
    }

    fun pauseListening() {
        if (_sessionState.value == PerceptionSessionState.ACTIVE) {
            _sessionState.value = PerceptionSessionState.PAUSED
        }
    }

    fun resumeListening() {
        if (_sessionState.value == PerceptionSessionState.PAUSED) {
            _sessionState.value = PerceptionSessionState.ACTIVE
        }
    }

    fun stopListening() {
        _sessionState.value = PerceptionSessionState.OFF
    }

    fun validateAudioPayload(bytes: ByteArray, mimeType: String): Pair<Boolean, String?> {
        if (_sessionState.value == PerceptionSessionState.PAUSED) {
            return false to "Audio perception is currently PAUSED. Resume audio perception first."
        }
        if (bytes.isEmpty()) {
            return false to "Audio source appears empty."
        }
        if (bytes.size > MAX_INLINE_AUDIO_BYTES) {
            return false to "Audio file exceeds 20 MB inline limit (${bytes.size / (1024 * 1024)} MB). Trim or split the recording."
        }
        val cleanMime = mimeType.lowercase(Locale.ROOT)
        if (!cleanMime.startsWith("audio/") && !cleanMime.contains("ogg") && !cleanMime.contains("mp4")) {
            return false to "Unsupported audio MIME type: $mimeType"
        }
        return true to null
    }

    fun parseStructuredAnalysis(
        sourceLabel: String,
        mimeType: String,
        rawModelOutput: String
    ): AudioAnalysisResult {
        val language = extractSection(rawModelOutput, "LANGUAGE") ?: "English / Auto"
        val transcript = extractSection(rawModelOutput, "TRANSCRIPT") ?: rawModelOutput.take(1500)
        val translation = extractSection(rawModelOutput, "TRANSLATION") ?: transcript
        val summary = extractSection(rawModelOutput, "SUMMARY") ?: transcript.take(260)
        val actionsRaw = extractSection(rawModelOutput, "INSTRUCTIONS").orEmpty()
        val instructions = (actionsRaw.split(";", "\n", "|") + LiveScreenIntelligenceEngine.extractActionableInstructions(transcript))
            .map { it.trim().trimStart('-', '*', '•', ' ') }
            .filter { it.length >= 5 }
            .distinct()
            .take(6)

        val result = AudioAnalysisResult(
            sourceLabel = sourceLabel,
            mimeType = mimeType,
            detectedLanguage = language,
            transcript = transcript,
            englishTranslation = translation,
            summary = summary,
            extractedInstructions = instructions
        )
        _recentAnalyses.value = (listOf(result) + _recentAnalyses.value).take(15)
        return result
    }

    fun buildAudioAnalysisPrompt(userInstruction: String): String {
        val focus = userInstruction.ifBlank { "Transcribe, detect language, translate if non-English, summarize meaning, and extract tasks/deadlines." }
        return """
            Analyze the attached audio carefully and respond using these exact section headers:
            LANGUAGE: <primary language or dialect, e.g. English, Nigerian Pidgin, Hausa, Yoruba, Igbo, French>
            TRANSCRIPT: <faithful transcription of spoken audio>
            TRANSLATION: <natural contextual English meaning (preserves tone/slang), or 'Same as transcript' if already clear English>
            SUMMARY: <concise contextual explanation of tone, intent, and key points>
            INSTRUCTIONS: <semicolon-separated action items, questions, deadlines, or 'None'>
            
            User focus: $focus
        """.trimIndent()
    }

    private fun extractSection(text: String, key: String): String? {
        val pattern = Regex("(?im)^\\s*$key\\s*:\\s*(.+?)(?=^\\s*(?:LANGUAGE|TRANSCRIPT|TRANSLATION|SUMMARY|INSTRUCTIONS)\\s*:|\\z)", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.MULTILINE))
        return pattern.find(text)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    companion object {
        const val MAX_INLINE_AUDIO_BYTES = 20 * 1024 * 1024 // 20 MB Firebase AI inline limit
    }
}

/**
 * Capability 4: Advanced Translation Intelligence.
 * Detects translation requests, identifies languages/dialects (Nigerian Pidgin, Hausa, Yoruba, Igbo,
 * French, Spanish, Arabic, German, etc.), and builds prompts/local helpers preserving cultural context,
 * idioms, tone, and two-way multilingual reply generation rather than rigid word-by-word translation.
 */
data class TranslationRequestPlan(
    val sourceText: String,
    val targetLanguage: String,
    val includeCulturalNotes: Boolean = true,
    val draftReplyMode: Boolean = false
)

object TranslationIntelligenceEngine {

    private val SUPPORTED_TARGETS = listOf(
        "english", "nigerian pidgin", "pidgin", "hausa", "yoruba", "igbo", "french",
        "spanish", "arabic", "german", "portuguese", "chinese", "mandarin", "swahili", "fulfulde"
    )

    private val PIDGIN_GLOSS = mapOf(
        "how far" to "How are you doing? (Casual warm Nigerian greeting)",
        "abeg" to "Please / I earnestly ask",
        "no wahala" to "No problem / Everything is fine",
        "wahala" to "Trouble / Stress / Complication",
        "wetin" to "What / What is",
        "shey" to "Is it true / Right? (confirming question tag)",
        "omo" to "Whoa / Man / Expression of surprise or emphasis",
        "e choke" to "That's intense / Overwhelming / Impressive",
        "dey" to "Am / Is / Are / Currently happening",
        "sharp sharp" to "Quickly / Without delay"
    )

    fun detectTranslationIntent(rawInput: String): TranslationRequestPlan? {
        val clean = rawInput.trim()
        val lower = clean.lowercase(Locale.ROOT)
        val hasTranslateCue = lower.startsWith("translate ") ||
            lower.contains("translate this") ||
            lower.contains("translate to ") ||
            lower.contains("translate into ") ||
            lower.contains("what does this mean in ") ||
            lower.contains("say this in ") ||
            lower.contains("reply in ")
        if (!hasTranslateCue) return null

        val target = SUPPORTED_TARGETS.firstOrNull { lang ->
            Regex("\\b(?:to|into|in)\\s+$lang\\b").containsMatchIn(lower)
        }?.replaceFirstChar { it.uppercase() } ?: "English"

        val body = clean
            .replace(Regex("^(?:jarvis[,\\s]*)?(?:please\\s+)?(?:translate|say\\s+this|reply)\\s+(?:this\\s+)?(?:to|into|in)?\\s*[A-Za-z ]*[:\\-]?\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { clean }

        return TranslationRequestPlan(
            sourceText = body,
            targetLanguage = target,
            includeCulturalNotes = true,
            draftReplyMode = lower.contains("reply in ")
        )
    }

    fun detectLanguageHeuristic(text: String): String {
        val lower = text.lowercase(Locale.ROOT)
        if (PIDGIN_GLOSS.keys.count { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(lower) } >= 1) {
            return "Nigerian Pidgin"
        }
        val hausaCues = listOf("ina kwana", "yaya dai", "nagode", "lafiya", "sannu", "barka", "don allah")
        if (hausaCues.any { lower.contains(it) }) return "Hausa"
        val yorubaCues = listOf("bawo ni", "e kaaro", "ese", "pele", "daadaa", "se alafia")
        if (yorubaCues.any { lower.contains(it) }) return "Yoruba"
        val igboCues = listOf("kedu", "ndewo", "daalu", "biko", "imela")
        if (igboCues.any { lower.contains(it) }) return "Igbo"
        val frenchCues = listOf("bonjour", "merci", "comment ça va", "s'il vous plaît", "je suis")
        if (frenchCues.any { lower.contains(it) }) return "French"
        val spanishCues = listOf("hola", "gracias", "buenos días", "cómo estás", "por favor")
        if (spanishCues.any { lower.contains(it) }) return "Spanish"
        return "English / Auto-detect"
    }

    fun buildOfflineCulturalTranslation(plan: TranslationRequestPlan): String? {
        val lower = plan.sourceText.lowercase(Locale.ROOT)
        val matchedIdioms = PIDGIN_GLOSS.entries.filter { (k, _) ->
            Regex("\\b${Regex.escape(k)}\\b").containsMatchIn(lower)
        }
        if (matchedIdioms.isEmpty() || !plan.targetLanguage.equals("English", ignoreCase = true)) {
            return null
        }
        return buildString {
            append("**Contextual Translation -> ${plan.targetLanguage}**\n")
            append("• **Detected Source:** ${detectLanguageHeuristic(plan.sourceText)}\n")
            append("• **Expressions & Cultural Nuance:**\n")
            matchedIdioms.forEach { (phrase, meaning) ->
                append("  - \"$phrase\": $meaning\n")
            }
            append("• **Natural Meaning:** A warm, conversational statement conveying the above expressions in context.")
        }.trim()
    }

    fun buildTranslationPrompt(plan: TranslationRequestPlan): String {
        val detected = detectLanguageHeuristic(plan.sourceText)
        return """
            Perform contextual cultural translation (NOT rigid word-by-word literal translation).
            Detected source cue: $detected
            Target language: ${plan.targetLanguage}
            Mode: ${if (plan.draftReplyMode) "Two-way multilingual reply draft" else "Contextual explanation + translation"}
            
            Provide:
            1. Source language/dialect identified
            2. Natural translation preserving tone, emotion, and formality
            3. Idiom / slang / cultural nuance notes (if any)
            4. Optional natural bilingual reply suggestion if conversational
            
            Text:
            "${plan.sourceText}"
        """.trimIndent()
    }
}
