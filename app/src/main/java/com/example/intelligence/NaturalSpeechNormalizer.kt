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

    private val TENS_WORDS = mapOf(
        20 to "twenty", 30 to "thirty", 40 to "forty", 50 to "fifty",
        60 to "sixty", 70 to "seventy", 80 to "eighty", 90 to "ninety"
    )

    private val DIGIT_WORDS = mapOf(
        '0' to "zero", '1' to "one", '2' to "two", '3' to "three", '4' to "four",
        '5' to "five", '6' to "six", '7' to "seven", '8' to "eight", '9' to "nine"
    )

    private val MONTH_NAMES = listOf(
        "", "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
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

        var text = stripEmojisAndMediaTags(raw.replace("\r\n", "\n"))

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

        // Normalize phone numbers & explicit IDs BEFORE + / - / # math normalization
        // 1) International phone numbers e.g. +2347048547038 or +234 704 854 7038 or +1 (800) 555-0199
        text = text.replace(Regex("(?<!\\w)\\+(\\d[\\d\\s()\\-]{6,19}\\d)(?!\\w)")) { m ->
            val digits = m.groupValues[1].filter { it.isDigit() }
            if (digits.length in 7..15) "plus ${speakDigits(digits)}" else m.value
        }
        // 2) Leading-zero or parenthesized grouped phone numbers e.g. 070 4854 7038, 0803-123-4567, (800) 555-0199
        text = text.replace(Regex("(?<![\\w.,₦$€£])(?:\\(?0\\d{1,4}\\)?(?:[\\s\\-]?\\d{2,5}){1,4}|\\(?\\d{3}\\)?[\\s\\-]\\d{3}[\\s\\-]\\d{4})(?![\\w])")) { m ->
            val digits = m.groupValues[0].filter { it.isDigit() }
            if (digits.length in 7..15) speakDigits(digits) else m.value
        }
        // 3) Unformatted continuous 7-15 digit phone numbers or numeric identifiers (e.g., 07048547038, 7048547038)
        val origTextForPhone = text
        text = text.replace(Regex("(?<![\\w.,₦$€£])(\\d{7,15})(?!\\w)")) { m ->
            val rawNum = m.groupValues[1]
            val after = origTextForPhone.substring(m.range.last + 1).trimStart().lowercase()
            val isQuantityUnit = after.startsWith("naira") || after.startsWith("dollar") ||
                after.startsWith("euro") || after.startsWith("pound") ||
                after.startsWith("byte") || after.startsWith("kb") ||
                after.startsWith("mb") || after.startsWith("gb") || after.startsWith("tb")
            if (isQuantityUnit && !rawNum.startsWith("0")) m.value else speakDigits(rawNum)
        }
        // 4) Explicit alphanumeric IDs, OTP codes, & telephone labels (ID: AB-4092, Ref #99102, OTP 482910)
        text = text.replace(Regex("\\b(ID|Ref|Reference|Order|Ticket|Booking|Tracking|Account|PIN|OTP|Code|Passcode|Tel|Phone)\\s*[:#-]?\\s*([A-Z0-9-]{4,})\\b", RegexOption.IGNORE_CASE)) { m ->
            val prefix = m.groupValues[1]
            val token = m.groupValues[2]
            if (token.any { it.isDigit() }) "$prefix ${speakTokenCharacters(token)}" else m.value
        }
        // 5) Hash numeric IDs (#849201)
        text = text.replace(Regex("(?<!\\w)#(\\d{4,})\\b")) { m ->
            "number ${speakDigits(m.groupValues[1])}"
        }

        // Normalize compound durations FIRST (e.g. "3h 54minutes", "2 hrs 15 mins 10 secs", "1h 5m")
        text = text.replace(
            Regex(
                "\\b(\\d{1,3})\\s*(?:h|hr|hrs|hour|hours)\\s*[,:\\s]*?(\\d{1,2})\\s*(?:m|min|mins|minute|minutes)(?:\\s*[,:\\s]*?(\\d{1,2})\\s*(?:s|sec|secs|second|seconds))?\\b",
                RegexOption.IGNORE_CASE
            )
        ) { m ->
            val hrs = m.groupValues[1].toIntOrNull()
            val mins = m.groupValues[2].toIntOrNull()
            val secs = m.groupValues[3].toIntOrNull()
            if (hrs == null || mins == null) {
                m.value
            } else {
                val hPart = "${intToSpokenWords(hrs)} ${if (hrs == 1) "hour" else "hours"}"
                val mPart = "${intToSpokenWords(mins)} ${if (mins == 1) "minute" else "minutes"}"
                if (secs != null) {
                    val sPart = "${intToSpokenWords(secs)} ${if (secs == 1) "second" else "seconds"}"
                    "$hPart, $mPart, and $sPart"
                } else {
                    "$hPart and $mPart"
                }
            }
        }
        // Standalone explicit duration forms ("45mins", "45 minutes", "2hrs", "1H", "3h", "30secs", "5m ago")
        text = text
            .replace(Regex("\\b(\\d{1,3})\\s*(?:h|hr|hrs|hour|hours)\\b", RegexOption.IGNORE_CASE)) { m ->
                val v = m.groupValues[1].toIntOrNull() ?: return@replace m.value
                "${intToSpokenWords(v)} ${if (v == 1) "hour" else "hours"}"
            }
            .replace(Regex("\\b(\\d{1,3})\\s*(?:min|mins|minute|minutes)\\b", RegexOption.IGNORE_CASE)) { m ->
                val v = m.groupValues[1].toIntOrNull() ?: return@replace m.value
                "${intToSpokenWords(v)} ${if (v == 1) "minute" else "minutes"}"
            }
            .replace(Regex("\\b(\\d{1,3})\\s*(?:sec|secs|second|seconds)\\b", RegexOption.IGNORE_CASE)) { m ->
                val v = m.groupValues[1].toIntOrNull() ?: return@replace m.value
                "${intToSpokenWords(v)} ${if (v == 1) "second" else "seconds"}"
            }
            .replace(Regex("\\b(\\d{1,3})\\s*d(?=\\s+(?:ago|left|remaining)\\b)", RegexOption.IGNORE_CASE)) { m ->
                val v = m.groupValues[1].toIntOrNull() ?: return@replace m.value
                "${intToSpokenWords(v)} ${if (v == 1) "day" else "days"}"
            }
            .replace(Regex("\\b(\\d{1,3})\\s*m(?=\\s+(?:ago|left|remaining)\\b)", RegexOption.IGNORE_CASE)) { m ->
                val v = m.groupValues[1].toIntOrNull() ?: return@replace m.value
                "${intToSpokenWords(v)} ${if (v == 1) "minute" else "minutes"}"
            }
            .replace(Regex("\\b(\\d{1,3})\\s*s(?=\\s+(?:ago|left|remaining)\\b)", RegexOption.IGNORE_CASE)) { m ->
                val v = m.groupValues[1].toIntOrNull() ?: return@replace m.value
                "${intToSpokenWords(v)} ${if (v == 1) "second" else "seconds"}"
            }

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

        // Normalize dates BEFORE fraction/minus converters
        // ISO date: 2026-05-12 -> May twelfth, 2026
        text = text.replace(Regex("\\b(19\\d{2}|20\\d{2})-(\\d{1,2})-(\\d{1,2})\\b")) { m ->
            val year = m.groupValues[1]
            val month = m.groupValues[2].toIntOrNull()
            val day = m.groupValues[3].toIntOrNull()
            if (month != null && month in 1..12 && day != null && day in 1..31) {
                "${MONTH_NAMES[month]} ${speakOrdinalDay(day)}, $year"
            } else m.value
        }
        // Slash dates: 12/05/2026 or 05/25/2026 -> natural spoken month & day
        text = text.replace(Regex("\\b(\\d{1,2})/(\\d{1,2})/(\\d{2,4})\\b")) { m ->
            val p1 = m.groupValues[1].toIntOrNull()
            val p2 = m.groupValues[2].toIntOrNull()
            val rawYear = m.groupValues[3]
            val year = if (rawYear.length == 2) "20$rawYear" else rawYear
            when {
                p1 != null && p2 != null && p1 > 12 && p1 <= 31 && p2 in 1..12 ->
                    "${speakOrdinalDay(p1)} of ${MONTH_NAMES[p2]}, $year"
                p1 != null && p2 != null && p1 in 1..12 && p2 > 12 && p2 <= 31 ->
                    "${MONTH_NAMES[p1]} ${speakOrdinalDay(p2)}, $year"
                p1 != null && p2 != null && p1 in 1..31 && p2 in 1..12 ->
                    "${speakOrdinalDay(p1)} of ${MONTH_NAMES[p2]}, $year"
                else -> "${m.groupValues[1]} ${m.groupValues[2]} $year"
            }
        }

        // Normalize clock times (14:30, 3:05 PM, 08:00 AM)
        text = text.replace(Regex("\\b([01]?\\d|2[0-3]):([0-5]\\d)(?:\\s*(AM|PM|a\\.m\\.|p\\.m\\.))?\\b", RegexOption.IGNORE_CASE)) { m ->
            val hourRaw = m.groupValues[1].toIntOrNull() ?: return@replace m.value
            val min = m.groupValues[2].toIntOrNull() ?: return@replace m.value
            val amPmRaw = m.groupValues[3].replace(".", "").uppercase()
            val (hour12, period) = when {
                amPmRaw.isNotBlank() -> {
                    val h = if (hourRaw == 0) 12 else if (hourRaw > 12) hourRaw - 12 else hourRaw
                    h to amPmRaw
                }
                hourRaw == 0 -> 12 to "AM"
                hourRaw == 12 -> 12 to "PM"
                hourRaw > 12 -> (hourRaw - 12) to "PM"
                else -> hourRaw to "AM"
            }
            val hourWord = intToSpokenWords(hour12)
            val minWord = when {
                min == 0 -> ""
                min < 10 -> " oh ${intToSpokenWords(min)}"
                else -> " ${intToSpokenWords(min)}"
            }
            "$hourWord$minWord $period".trim()
        }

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

        // Normalize compound physical / engineering / digital units BEFORE generic fractions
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
            .replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*km\\b", RegexOption.IGNORE_CASE), "$1 kilometers")
            .replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*kg\\b", RegexOption.IGNORE_CASE), "$1 kilograms")
            .replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*mg\\b", RegexOption.IGNORE_CASE), "$1 milligrams")
            .replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*ms\\b"), "$1 milliseconds")
            .replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*TB\\b"), "$1 terabytes")
            .replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*GB\\b"), "$1 gigabytes")
            .replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*MB\\b"), "$1 megabytes")
            .replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*KB\\b"), "$1 kilobytes")

        // Special idiom 24/7
        text = text.replace(Regex("\\b24/7\\b"), "twenty-four seven")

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
            .replace(Regex("(?<=^|[\\s(=,])-(\\d+(?:\\.\\d+)?)"), "negative $1")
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

    private fun stripEmojisAndMediaTags(input: String): String {
        val withoutTags = input.replace(Regex("\\[STUDIO_IMG:[^\\]]+\\]"), " ")
        val sb = StringBuilder(withoutTags.length)
        var i = 0
        while (i < withoutTags.length) {
            val ch = withoutTags[i]
            val code = ch.code
            when {
                Character.isHighSurrogate(ch) || Character.isLowSurrogate(ch) -> {
                    sb.append(' ')
                }
                code in 0x2600..0x27BF || code == 0xFE0F || code == 0x200D -> {
                    sb.append(' ')
                }
                else -> sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    private fun speakDigits(digits: String): String =
        digits.mapNotNull { ch -> DIGIT_WORDS[ch] }.joinToString(" ")

    private fun speakTokenCharacters(token: String): String {
        val out = mutableListOf<String>()
        for (ch in token) {
            when {
                ch.isDigit() -> DIGIT_WORDS[ch]?.let { out.add(it) }
                ch.isLetter() -> out.add(ch.uppercase())
            }
        }
        return out.joinToString(" ")
    }

    internal fun intToSpokenWords(n: Int): String {
        if (n < 0) return "negative ${intToSpokenWords(-n)}"
        if (n <= 20) return SMALL_NUM_WORDS[n] ?: n.toString()
        if (n < 100) {
            val tens = (n / 10) * 10
            val rem = n % 10
            val tensWord = TENS_WORDS[tens] ?: return n.toString()
            return if (rem == 0) tensWord else "$tensWord-${SMALL_NUM_WORDS[rem]}"
        }
        if (n < 1000) {
            val hundreds = n / 100
            val rem = n % 100
            val hWord = "${SMALL_NUM_WORDS[hundreds]} hundred"
            return if (rem == 0) hWord else "$hWord and ${intToSpokenWords(rem)}"
        }
        return n.toString()
    }

    private fun speakOrdinalDay(day: Int): String {
        val suffix = when {
            day in 11..13 -> "th"
            day % 10 == 1 -> "st"
            day % 10 == 2 -> "nd"
            day % 10 == 3 -> "rd"
            else -> "th"
        }
        return "$day$suffix"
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
