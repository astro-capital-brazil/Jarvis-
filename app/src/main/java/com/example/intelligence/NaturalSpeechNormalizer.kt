package com.example.intelligence

/**
 * Converts rich written display text (Markdown, math formulas, fractions, scientific units,
 * abbreviations, URLs, currencies, and symbols) into clean, natural spoken English for TTS.
 * Written UI text MUST remain untouched in chat/study screens; only spoken output uses this.
 */
object NaturalSpeechNormalizer {

    private val SMALL_NUM_WORDS = mapOf(
        0 to "zero", 1 to "one", 2 to "two", 3 to "three", 4 to "four",
        5 to "five", 6 to "six", 7 to "seven", 8 to "eight", 9 to "nine",
        10 to "ten", 11 to "eleven", 12 to "twelve", 13 to "thirteen",
        14 to "fourteen", 15 to "fifteen", 16 to "sixteen", 17 to "seventeen",
        18 to "eighteen", 19 to "nineteen", 20 to "twenty"
    )

    private val ORDINAL_DENOM_SINGULAR = mapOf(
        2 to "half", 3 to "third", 4 to "quarter", 5 to "fifth", 6 to "sixth",
        7 to "seventh", 8 to "eighth", 9 to "ninth", 10 to "tenth", 12 to "twelfth"
    )

    private val ORDINAL_DENOM_PLURAL = mapOf(
        2 to "halves", 3 to "thirds", 4 to "quarters", 5 to "fifths", 6 to "sixths",
        7 to "sevenths", 8 to "eighths", 9 to "ninths", 10 to "tenths", 12 to "twelfths"
    )

    private val SUPERSCRIPT_DIGITS = mapOf(
        '⁰' to '0', '¹' to '1', '²' to '2', '³' to '3', '⁴' to '4',
        '⁵' to '5', '⁶' to '6', '⁷' to '7', '⁸' to '8', '⁹' to '9',
        '⁻' to '-', '⁺' to '+'
    )

    fun normalizeForSpeech(raw: String, maxLength: Int = 3200): String {
        if (raw.isBlank()) return ""

        var text = raw
            .replace("\r\n", "\n")
            // Strip custom internal tags & emojis
            .replace(Regex("\\[STUDIO_IMG:[^\\]]+\\]"), " ")
            .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), " ")
            .replace(Regex("[\\u2600-\\u27BF\\uFE0F\\u200D]+"), " ")

        // Strip fenced code blocks into concise spoken summary if present
        text = text.replace(Regex("```[a-zA-Z0-9_-]*\\n([\\s\\S]*?)```")) { match ->
            val body = match.groupValues[1].trim()
            if (body.length > 160) ". Code snippet shown on screen. "
            else ". ${body.replace("\n", ", ")}. "
        }

        // Convert markdown links [label](url) -> label
        text = text.replace(Regex("\\[([^\\]]+)\\]\\((https?://[^)]+)\\)")) { m ->
            m.groupValues[1]
        }

        // Replace standalone URLs cleanly
        text = text.replace(Regex("https?://\\S+"), "link available on screen")

        // Normalize common abbreviations naturally
        text = text
            .replace(Regex("\\be\\.g\\.,?", RegexOption.IGNORE_CASE), "for example,")
            .replace(Regex("\\bi\\.e\\.,?", RegexOption.IGNORE_CASE), "that is,")
            .replace(Regex("\\betc\\.", RegexOption.IGNORE_CASE), "and so on")
            .replace(Regex("\\bvs\\.", RegexOption.IGNORE_CASE), "versus")
            .replace(Regex("\\bvs\\b", RegexOption.IGNORE_CASE), "versus")
            .replace(Regex("\\bapprox\\.", RegexOption.IGNORE_CASE), "approximately")
            .replace(Regex("\\bw/o\\b", RegexOption.IGNORE_CASE), "without")
            .replace(Regex("\\bw/\\b", RegexOption.IGNORE_CASE), "with")

        // Normalize currencies before generic numbers
        text = text
            .replace(Regex("₦\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)"), "$1 naira")
            .replace(Regex("\\$\\s*([0-9][0-9,]*)\\.(\\d{2})\\b")) { m ->
                val dollars = m.groupValues[1]
                val cents = m.groupValues[2].toIntOrNull() ?: 0
                if (cents == 0) "$dollars dollars" else "$dollars dollars and $cents cents"
            }
            .replace(Regex("\\$\\s*([0-9][0-9,]*)"), "$1 dollars")
            .replace(Regex("€\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)"), "$1 euros")
            .replace(Regex("£\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)"), "$1 pounds")

        // Normalize compound physical / engineering units BEFORE generic fractions
        text = text
            .replace(Regex("\\bm/s²|m/s\\^2|m s\\^-2\\b"), " meters per second squared ")
            .replace(Regex("\\bm/s\\b"), " meters per second ")
            .replace(Regex("\\bkm/h\\b", RegexOption.IGNORE_CASE), " kilometers per hour ")
            .replace(Regex("\\bmph\\b", RegexOption.IGNORE_CASE), " miles per hour ")
            .replace(Regex("\\bkg/m³|kg/m\\^3\\b"), " kilograms per cubic meter ")
            .replace(Regex("\\bkJ/kg\\s*[·*]\\s*K\\b", RegexOption.IGNORE_CASE), " kilojoules per kilogram kelvin ")
            .replace(Regex("\\bJ/kg\\s*[·*]\\s*K\\b", RegexOption.IGNORE_CASE), " joules per kilogram kelvin ")
            .replace(Regex("\\bN/m²|N/m\\^2\\b"), " newtons per square meter ")
            .replace(Regex("\\bdeg\\s*C\\b|°C", RegexOption.IGNORE_CASE), " degrees Celsius ")
            .replace(Regex("\\bdeg\\s*F\\b|°F", RegexOption.IGNORE_CASE), " degrees Fahrenheit ")
            .replace("°", " degrees ")
            .replace("kΩ", " kilohms ")
            .replace("MΩ", " megohms ")
            .replace("Ω", " ohms ")
            .replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*%", RegexOption.IGNORE_CASE), "$1 percent")
            .replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*GHz\\b", RegexOption.IGNORE_CASE), "$1 gigahertz")
            .replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*MHz\\b", RegexOption.IGNORE_CASE), "$1 megahertz")
            .replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*kHz\\b", RegexOption.IGNORE_CASE), "$1 kilohertz")
            .replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*Hz\\b", RegexOption.IGNORE_CASE), "$1 hertz")
            .replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*MPa\\b"), "$1 megapascals")
            .replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*kPa\\b"), "$1 kilopascals")
            .replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*kW\\b"), "$1 kilowatts")
            .replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*MW\\b"), "$1 megawatts")
            .replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*mA\\b"), "$1 milliamperes")

        // Special idiom 24/7
        text = text.replace(Regex("\\b24/7\\b"), "twenty-four seven")

        // Protect full dates like 12/05/2026 or 05/12 from fraction converter? Dates with 3 segments first:
        text = text.replace(Regex("\\b(\\d{1,2})/(\\d{1,2})/(\\d{2,4})\\b")) { m ->
            "${m.groupValues[1]} slash ${m.groupValues[2]} slash ${m.groupValues[3]}"
        }

        // Mixed fractions like "2 3/4" -> "2 and three quarters"
        text = text.replace(Regex("\\b(\\d+)\\s+(\\d{1,2})/(\\d{1,2})\\b")) { m ->
            val whole = m.groupValues[1]
            val num = m.groupValues[2].toIntOrNull()
            val den = m.groupValues[3].toIntOrNull()
            if (num != null && den != null && den > 0) {
                "$whole and ${speakFraction(num, den)}"
            } else m.value
        }

        // Simple fractions & ratios like "2/10", "2/10.", "3/4", "1/2"
        text = text.replace(Regex("(?<![\\w/]|\\d\\.)(\\d{1,4})/(\\d{1,4})(?![\\w/]|\\.\\d)")) { m ->
            val num = m.groupValues[1].toIntOrNull()
            val den = m.groupValues[2].toIntOrNull()
            if (num != null && den != null && den > 0) speakFraction(num, den) else m.value
        }

        // Variable / algebraic fractions like a/b or dv/dt
        text = text.replace(Regex("\\b([a-zA-Z]{1,4})/([a-zA-Z]{1,4})\\b")) { m ->
            "${m.groupValues[1]} over ${m.groupValues[2]}"
        }

        // Square roots √(expr) or √25
        text = text
            .replace(Regex("√\\(([^)]+)\\)"), " square root of $1 ")
            .replace(Regex("√([a-zA-Z0-9.]+)"), " square root of $1 ")
            .replace("√", " square root of ")

        // Unicode superscript powers like x², 10⁻³, cm³
        text = text.replace(Regex("([a-zA-Z0-9\\)])([⁰¹²³⁴⁵⁶⁷⁸⁹⁻⁺]+)")) { m ->
            val base = m.groupValues[1]
            val exp = m.groupValues[2].map { SUPERSCRIPT_DIGITS[it] ?: it }.joinToString("")
            when (exp) {
                "2" -> "$base squared"
                "3" -> "$base cubed"
                else -> "$base to the power of ${exp.replace("-", "negative ")}"
            }
        }

        // Caret powers like x^2, x^3, 10^-5, (x+1)^2
        text = text.replace(Regex("([a-zA-Z0-9\\)])\\^(-?\\d+|[a-zA-Z])")) { m ->
            val base = m.groupValues[1]
            val exp = m.groupValues[2]
            when (exp) {
                "2" -> "$base squared"
                "3" -> "$base cubed"
                else -> "$base to the power of ${exp.replace("-", "negative ")}"
            }
        }

        // Strip markdown bold/emphasis and stage directions (*chuckles softly*) BEFORE math * -> times
        text = text
            .replace(Regex("\\*\\*([^*\\n]+)\\*\\*"), "$1")
            .replace(Regex("__([^_\\n]+)__"), "$1")
            .replace(Regex("---+"), " ")
            .replace(Regex("\\*(?!\\s)[^*\\n]{1,45}(?<!\\s)\\*"), " ")

        // Greek letters & mathematical comparisons / arrows / operators
        text = text
            .replace("π", " pi ")
            .replace("Δ", " delta ")
            .replace("η", " eta ")
            .replace("σ", " sigma ")
            .replace("ε", " epsilon ")
            .replace("θ", " theta ")
            .replace("λ", " lambda ")
            .replace("μ", " mu ")
            .replace("ω", " omega ")
            .replace("→", " gives ")
            .replace("⇒", " implies ")
            .replace("≥", " is greater than or equal to ")
            .replace("≤", " is less than or equal to ")
            .replace("≠", " does not equal ")
            .replace("≈", " is approximately ")
            .replace("±", " plus or minus ")
            .replace("×", " times ")
            .replace("÷", " divided by ")
            .replace(Regex("(\\w)\\s+\\*\\s+(\\w)"), "$1 times $2")
            .replace(Regex("(\\d)\\s*\\*\\s*(\\d)"), "$1 times $2")
            .replace(Regex("\\s*=\\s*"), " equals ")
            .replace(Regex("\\s*\\+\\s*"), " plus ")
            .replace(Regex("(\\d|\\))\\s*-\\s*(\\d|\\()"), "$1 minus $2")
            .replace(Regex("\\s+&\\s+"), " and ")

        // Strip remaining markdown syntax cleanly
        text = text
            .replace("**", "")
            .replace("__", "")
            .replace(Regex("^\\s{0,3}#{1,6}\\s*", RegexOption.MULTILINE), "")
            .replace(Regex("^\\s*[-*•]\\s+", RegexOption.MULTILINE), "")
            .replace(Regex("^\\s*>\\s?", RegexOption.MULTILINE), "")
            .replace("|", ", ")
            .replace(Regex("[*_`~#>$]"), "")
            .replace("\n", ". ")
            .replace(Regex("\\.\\s*\\."), ".")
            .replace(Regex("\\s+"), " ")
            .trim()

        return if (text.length > maxLength) text.take(maxLength).trimEnd() else text
    }

    private fun speakFraction(numerator: Int, denominator: Int): String {
        val numWord = SMALL_NUM_WORDS[numerator] ?: numerator.toString()
        if (denominator == 2 && numerator == 1) return "one half"
        if (denominator == 4 && numerator == 1) return "one quarter"
        if (denominator == 4 && numerator == 3) return "three quarters"
        if (denominator == 3 && numerator in 1..2) {
            return if (numerator == 1) "one third" else "two thirds"
        }
        // Speak ratios/fractions like 2/10 explicitly and naturally as "two over ten"
        if (numerator in 0..20 && denominator in 2..20) {
            val denWord = SMALL_NUM_WORDS[denominator] ?: denominator.toString()
            return "$numWord over $denWord"
        }
        val ord = if (numerator == 1) ORDINAL_DENOM_SINGULAR[denominator] else ORDINAL_DENOM_PLURAL[denominator]
        return if (ord != null) "$numWord $ord" else "$numWord over $denominator"
    }
}
