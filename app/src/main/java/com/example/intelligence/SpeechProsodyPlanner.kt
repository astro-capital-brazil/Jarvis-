package com.example.intelligence

/**
 * Splits spoken JARVIS text into punctuation-aware prosodic segments so Android TextToSpeech
 * delivers expressive rising questions (?), crisp exclamations (!), calm sentence drops (.),
 * quoted vocal emphasis ("), anticipatory colons (:), natural comma pauses (,), and clean
 * labiodental consonant articulation (f / v transitions).
 */
object SpeechProsodyPlanner {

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
        Regex("\\bvs\\.?\\b", RegexOption.IGNORE_CASE) to "versus",
        Regex("\\be\\.g\\.\\b", RegexOption.IGNORE_CASE) to "for example,",
        Regex("\\bi\\.e\\.\\b", RegexOption.IGNORE_CASE) to "that is,"
    )

    /**
     * Improves diction clarity, particularly around clipped labiodental consonant transitions (f/v)
     * and crowded abbreviations, without altering ordinary words awkwardly.
     */
    fun applyLabiodentalAndDictionClarity(cleanText: String): String {
        var out = cleanText.trim()
        if (out.isBlank()) return ""
        for ((pattern, replacement) in LABIODENTAL_DICTION_REPLACEMENTS) {
            out = out.replace(pattern, replacement)
        }
        // Ensure a subtle articulatory breath around slashes between f/v or dense technical pairs
        out = out.replace(Regex("\\s*/\\s*"), ", or ")
        // Keep punctuation tight before symbols while preserving pause signals
        out = out.replace(Regex("\\s+([.,?!:])"), "$1")
        out = out.replace(Regex("\\s+"), " ")
        return out.trim()
    }

    /**
     * Converts sanitized reply text into ordered prosody segments keyed off '.', ',', '?', '"', ':', '!'.
     */
    fun planSegments(sanitizedText: String): List<SpeechSegment> {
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

            // Remove stray outer quotes while retaining expressive contour for quoted speech
            val spokenChunk = textChunk.replace("\"", "").trim()
            if (spokenChunk.isBlank()) return

            val baseSeg = when {
                punct == '?' -> SpeechSegment(
                    text = spokenChunk,
                    pitchMultiplier = if (quoted) 1.16f else 1.13f,
                    rateMultiplier = 0.98f,
                    pauseAfterMs = 280L,
                    contourLabel = "RISING_QUESTION"
                )
                punct == '!' -> SpeechSegment(
                    text = spokenChunk,
                    pitchMultiplier = if (quoted) 1.14f else 1.11f,
                    rateMultiplier = 1.05f,
                    pauseAfterMs = 260L,
                    contourLabel = "EMPHATIC_EXCLAMATION"
                )
                punct == ':' -> SpeechSegment(
                    text = spokenChunk,
                    pitchMultiplier = if (quoted) 1.07f else 1.04f,
                    rateMultiplier = 0.96f,
                    pauseAfterMs = 220L,
                    contourLabel = "ANTICIPATORY_COLON"
                )
                punct == ',' -> SpeechSegment(
                    text = spokenChunk,
                    pitchMultiplier = if (quoted) 1.07f else 1.02f,
                    rateMultiplier = 1.00f,
                    pauseAfterMs = 145L,
                    contourLabel = "CLAUSE_COMMA"
                )
                quoted -> SpeechSegment(
                    text = spokenChunk,
                    pitchMultiplier = 1.06f,
                    rateMultiplier = 0.95f,
                    pauseAfterMs = 150L,
                    contourLabel = "QUOTED_EMPHASIS"
                )
                punct == '.' -> SpeechSegment(
                    text = spokenChunk,
                    pitchMultiplier = 0.92f,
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

            // Slight diction boost on crisp labiodental starts ('f'/'v') for articulation clarity
            val hasCrispLabiodental = spokenChunk.contains('f', ignoreCase = true) ||
                spokenChunk.contains('v', ignoreCase = true)
            val adjustedRate = if (hasCrispLabiodental && baseSeg.rateMultiplier > 1.0f) {
                (baseSeg.rateMultiplier * 0.98f).coerceAtLeast(0.85f)
            } else {
                baseSeg.rateMultiplier
            }

            result.add(baseSeg.copy(rateMultiplier = adjustedRate))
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
                '.', ',', '?', ':', '!' -> {
                    // Don't split decimal numbers like 3.14 or times like 10:30
                    val prevIsDigit = idx > 0 && prepared[idx - 1].isDigit()
                    val nextIsDigit = idx + 1 < prepared.length && prepared[idx + 1].isDigit()
                    if ((ch == '.' || ch == ':' || ch == ',') && prevIsDigit && nextIsDigit) {
                        buffer.append(ch)
                    } else {
                        if (ch == '?' || ch == '!') buffer.append(ch)
                        flushSegment(punct = ch, quoted = insideQuotes)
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
