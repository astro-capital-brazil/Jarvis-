package com.example.intelligence

/**
 * Capability #13: Punctuation-aware & context-aware prosody planner for Android TextToSpeech.
 *
 * Modulates pitch, rate, clause pausing, articulation diction, and delivery mode
 * (Warm Counsel, Playful Wit, Urgent Alert, Focused Study, Normal) using real Android
 * TextToSpeech parameters (`setPitch`, `setSpeechRate`, `playSilentUtterance`).
 *
 * Honest Engine Note: Android's native `TextToSpeech` API does NOT reliably render
 * third-party SSML emotion tags across OEM voices; therefore we modulate real Android
 * segment-by-segment acoustic timing and pitch contours rather than injecting fake SSML tags.
 */
object SpeechProsodyPlanner {

    enum class VocalDeliveryMode(
        val label: String,
        val pitchFactor: Float,
        val rateFactor: Float,
        val pauseMultiplier: Float
    ) {
        BALANCED("Calm British Clarity", 1.00f, 1.00f, 1.0f),
        WARM_COUNSEL("Warm Measured Counsel", 0.96f, 0.93f, 1.18f),
        FOCUSED_BRIEF("Crisp Executive Brief", 0.99f, 1.04f, 0.85f),
        SERIOUS_URGENT("Serious / Urgent Alert", 0.95f, 1.01f, 1.12f),
        PLAYFUL_WIT("Light Witty Cadence", 1.03f, 1.03f, 0.95f)
    }

    data class SpeechSegment(
        val text: String,
        val pitchMultiplier: Float = 1.0f,
        val rateMultiplier: Float = 1.0f,
        val pauseAfterMs: Long = 0L,
        val contourLabel: String = "NEUTRAL"
    )

    private val LABIODENTAL_DICTION_REPLACEMENTS = listOf(
        Regex("\\bDND\\b") to "Do Not Disturb",
        Regex("\\bUI\\b") to "U I",
        Regex("\\bAI\\b") to "A I",
        Regex("\\bPDF\\b") to "P D F",
        Regex("\\bAPI\\b") to "A P I",
        Regex("\\bAPK\\b") to "A P K",
        Regex("\\bSQL\\b") to "S Q L",
        Regex("\\bHTML\\b") to "H T M L",
        Regex("\\bHTTPS\\b") to "H T T P S",
        Regex("\\bHTTP\\b") to "H T T P",
        Regex("\\bWi-?Fi\\b", RegexOption.IGNORE_CASE) to "Wi Fi",
        Regex("\\bUSB\\b") to "U S B",
        Regex("\\bVPN\\b") to "V P N",
        Regex("\\bGPS\\b") to "G P S",
        Regex("\\bRAM\\b") to "ram",
        Regex("\\bCPU\\b") to "C P U",
        Regex("\\bTTS\\b") to "T T S",
        Regex("\\bBT\\b") to "Bluetooth",
        Regex("\\bETA\\b") to "estimated time of arrival",
        Regex("\\bvs\\.?\\b", RegexOption.IGNORE_CASE) to "versus",
        Regex("\\be\\.g\\.\\b", RegexOption.IGNORE_CASE) to "for example,",
        Regex("\\bi\\.e\\.\\b", RegexOption.IGNORE_CASE) to "that is,"
    )

    fun applyLabiodentalAndDictionClarity(cleanText: String): String {
        var out = cleanText.trim()
        if (out.isBlank()) return ""
        // Strip any stray SSML tags so TTS never speaks raw XML brackets literally
        out = out.replace(Regex("</?(?:speak|prosody|break|emphasis|say-as)[^>]*>", RegexOption.IGNORE_CASE), " ")
        for ((pattern, replacement) in LABIODENTAL_DICTION_REPLACEMENTS) {
            out = out.replace(pattern, replacement)
        }
        out = out.replace(Regex("\\s*[—–]\\s*"), ", ")
        out = out.replace(Regex("\\s*/\\s*"), ", or ")
        out = out.replace(Regex("\\s+([.,?!:])"), "$1")
        out = out.replace(Regex("\\s+"), " ")
        return out.trim()
    }

    /**
     * Context-aware vocal delivery selector.
     * Strictly disables playful wit or lightness during urgent, security, emergency, or distressed contexts.
     */
    fun evaluateDeliveryModeForContext(
        userInput: String,
        replyText: String,
        isFocusOrQuietActive: Boolean = false
    ): VocalDeliveryMode {
        val combinedLower = "$userInput $replyText".lowercase()
        val seriousTriggers = listOf(
            "warning", "security alert", "blocked", "sos", "emergency", "critical",
            "failed", "error", "crash", "phishing", "scam", "malware", "breach",
            "hospital", "injured", "lost", "stressed", "overwhelmed", "anxious"
        )
        if (seriousTriggers.any { combinedLower.contains(it) }) {
            return VocalDeliveryMode.SERIOUS_URGENT
        }
        if (isFocusOrQuietActive) {
            return VocalDeliveryMode.FOCUSED_BRIEF
        }
        val warmTriggers = listOf(
            "consider the downside", "verified facts", "sorry to hear",
            "take a breather", "next practical step", "encourag", "you've got this"
        )
        if (warmTriggers.any { combinedLower.contains(it) }) {
            return VocalDeliveryMode.WARM_COUNSEL
        }
        val playfulTriggers = listOf(
            "hahaha", "well played", "bravo", "arc reactor", "loyal ai", "invoice shortly",
            "ohh my gosh", "nooo way", "hmmm", "woow", "wow", "uhhhh"
        )
        if (playfulTriggers.any { combinedLower.contains(it) }) {
            return VocalDeliveryMode.PLAYFUL_WIT
        }
        return if (replyText.length < 95 && !replyText.contains("?")) {
            VocalDeliveryMode.FOCUSED_BRIEF
        } else {
            VocalDeliveryMode.BALANCED
        }
    }

    fun inferDeliveryMode(sanitizedText: String): VocalDeliveryMode =
        evaluateDeliveryModeForContext(userInput = "", replyText = sanitizedText, isFocusOrQuietActive = false)

    fun planSegments(
        sanitizedText: String,
        deliveryMode: VocalDeliveryMode = inferDeliveryMode(sanitizedText)
    ): List<SpeechSegment> {
        val prepared = applyLabiodentalAndDictionClarity(sanitizedText)
        if (prepared.isBlank()) return emptyList()

        val result = mutableListOf<SpeechSegment>()
        var idx = 0
        val buffer = StringBuilder()
        var insideQuotes = false

        fun flushSegment(punct: Char?, quoted: Boolean) {
            val textChunk = buffer.toString().trim()
            buffer.clear()
            if (textChunk.isBlank()) return

            val spokenChunk = textChunk.replace("\"", "").trim()
            if (spokenChunk.isBlank()) return

            val baseSeg = when {
                punct == '?' -> SpeechSegment(
                    text = spokenChunk,
                    pitchMultiplier = if (quoted) 1.15f else 1.12f,
                    rateMultiplier = 0.98f,
                    pauseAfterMs = 280L,
                    contourLabel = "RISING_QUESTION"
                )
                punct == '!' -> SpeechSegment(
                    text = spokenChunk,
                    pitchMultiplier = if (quoted) 1.16f else 1.15f,
                    rateMultiplier = 1.04f,
                    pauseAfterMs = 250L,
                    contourLabel = "EMPHATIC_EXCLAMATION"
                )
                punct == ':' -> SpeechSegment(
                    text = spokenChunk,
                    pitchMultiplier = if (quoted) 1.06f else 1.03f,
                    rateMultiplier = 0.96f,
                    pauseAfterMs = 230L,
                    contourLabel = "ANTICIPATORY_COLON"
                )
                punct == ',' -> SpeechSegment(
                    text = spokenChunk,
                    pitchMultiplier = if (quoted) 1.06f else 1.02f,
                    rateMultiplier = 1.00f,
                    pauseAfterMs = 150L,
                    contourLabel = "CLAUSE_COMMA"
                )
                quoted -> SpeechSegment(
                    text = spokenChunk,
                    pitchMultiplier = 1.07f,
                    rateMultiplier = 0.95f,
                    pauseAfterMs = 150L,
                    contourLabel = "QUOTED_EMPHASIS"
                )
                punct == '.' -> SpeechSegment(
                    text = spokenChunk,
                    pitchMultiplier = 0.93f,
                    rateMultiplier = 0.97f,
                    pauseAfterMs = 290L,
                    contourLabel = "FALLING_STATEMENT"
                )
                else -> SpeechSegment(
                    text = spokenChunk,
                    pitchMultiplier = 1.00f,
                    rateMultiplier = 1.00f,
                    pauseAfterMs = 0L,
                    contourLabel = "NEUTRAL"
                )
            }

            // Natural expressive cues ("Hmmm,", "Uhhhh,", "Bravoooo", "Wow") get deliberate breathing & pitch
            val lowerSeg = spokenChunk.lowercase().trimEnd('!', '?', '.', ',', ':')
            val extraHesitationMs = if (
                lowerSeg in setOf(
                    "hmm", "hmmm", "hmmmm", "ah", "well", "right", "wait", "actually",
                    "bravo", "bravoooo", "good", "uhhh", "uhhhh", "wow", "woow", "whoa", "nooo"
                )
            ) 145L else 0L

            val hasCrispLabiodental = spokenChunk.contains('f', ignoreCase = true) ||
                spokenChunk.contains('v', ignoreCase = true)
            val rawRate = if (hasCrispLabiodental && baseSeg.rateMultiplier > 1.0f) {
                (baseSeg.rateMultiplier * 0.98f).coerceAtLeast(0.85f)
            } else {
                baseSeg.rateMultiplier
            }

            result.add(
                baseSeg.copy(
                    pitchMultiplier = (baseSeg.pitchMultiplier * deliveryMode.pitchFactor).coerceIn(0.75f, 1.35f),
                    rateMultiplier = (rawRate * deliveryMode.rateFactor).coerceIn(0.75f, 1.35f),
                    pauseAfterMs = ((baseSeg.pauseAfterMs * deliveryMode.pauseMultiplier).toLong() + extraHesitationMs)
                        .coerceIn(0L, 650L)
                )
            )
        }

        while (idx < prepared.length) {
            val ch = prepared[idx]
            when (ch) {
                '"' -> {
                    if (insideQuotes) {
                        flushSegment(punct = null, quoted = true)
                        insideQuotes = false
                    } else {
                        flushSegment(punct = null, quoted = false)
                        insideQuotes = true
                    }
                }
                '.', ',', '?', ':', '!', ';' -> {
                    val prevIsDigit = idx > 0 && prepared[idx - 1].isDigit()
                    val nextIsDigit = idx + 1 < prepared.length && prepared[idx + 1].isDigit()
                    if ((ch == '.' || ch == ':' || ch == ',') && prevIsDigit && nextIsDigit) {
                        buffer.append(ch)
                    } else {
                        if (ch == '?' || ch == '!') buffer.append(ch)
                        flushSegment(punct = if (ch == ';') ':' else ch, quoted = insideQuotes)
                    }
                }
                else -> buffer.append(ch)
            }
            idx++
        }
        if (buffer.isNotBlank()) {
            flushSegment(punct = null, quoted = insideQuotes)
        }
        return result
    }
}
