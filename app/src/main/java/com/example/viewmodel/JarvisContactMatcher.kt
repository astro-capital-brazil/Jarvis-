package com.example.viewmodel

import kotlin.math.min

data class ContactEntryCandidate(
    val displayName: String,
    val phoneNumber: String
)

data class ContactMatchOutcome(
    val exactMatch: ContactEntryCandidate? = null,
    val ambiguousCandidate: ContactEntryCandidate? = null,
    val isAmbiguous: Boolean = false
) {
    val matchedName: String? get() = (exactMatch ?: ambiguousCandidate)?.displayName
    val matchedContact: String? get() = matchedName
    val phoneNumber: String? get() = (exactMatch ?: ambiguousCandidate)?.phoneNumber
}

/**
 * Fuzzy Nigerian/phonetic contact matcher that resolves STT errors such as
 * "a man" / "ehmam" -> "Imam", prioritizes recent contacts, and supports
 * single silent confirmation on low-confidence ambiguity.
 */
object JarvisContactMatcher {

    fun findBestMatch(
        rawQuery: String,
        contactNames: List<String>
    ): ContactMatchOutcome {
        val candidates = contactNames.map { ContactEntryCandidate(displayName = it, phoneNumber = "") }
        return resolveBestContact(rawQuery, candidates)
    }

    private val speechHomophoneAliases: Map<String, List<String>> = mapOf(
        "imam" to listOf("a man", "aman", "emam", "ehmam", "iman"),
        "muhammad" to listOf("mohammed", "muhammed", "mohamad", "muhamed"),
        "ibrahim" to listOf("ibraheem", "ebrahim"),
        "abubakar" to listOf("abuba", "abubakr", "abu"),
        "usman" to listOf("othman", "uzman"),
        "musa" to listOf("moosa", "musah"),
        "chidi" to listOf("cheedee", "chide"),
        "yusuf" to listOf("yousuf", "yusuph"),
        "isaac" to listOf("isak", "izaak"),
        "sadiq" to listOf("sadeeq", "sadik"),
        "zainab" to listOf("zeinab", "zaynab"),
        "fatima" to listOf("fateema", "fatimah")
    )

    fun resolveBestContact(
        rawQuery: String,
        contacts: List<ContactEntryCandidate>,
        recentNames: List<String> = emptyList()
    ): ContactMatchOutcome {
        val cleanQuery = rawQuery.trim()
        if (cleanQuery.isBlank() || contacts.isEmpty()) return ContactMatchOutcome()

        val normQuery = normalize(cleanQuery)
        val expandedQueries = buildExpandedVariants(normQuery)
        val recentNorms = recentNames.map { normalize(it) }.filter { it.isNotBlank() }

        var bestScore = Int.MIN_VALUE
        var bestCandidate: ContactEntryCandidate? = null
        var exactOrStrong = false

        for (candidate in contacts) {
            val normName = normalize(candidate.displayName)
            if (normName.isBlank()) continue
            val words = normName.split(" ").filter { it.isNotBlank() }

            var score = 0
            var strong = false

            if (normName == normQuery || words.any { it == normQuery }) {
                score = 100
                strong = true
            } else if (expandedQueries.any { eq -> normName == eq || words.any { it == eq } }) {
                score = 92
                strong = false
            } else if (normName.contains(normQuery) && normQuery.length >= 3) {
                score = 84
                strong = true
            } else if (expandedQueries.any { eq -> normName.contains(eq) && eq.length >= 3 }) {
                score = 80
                strong = false
            } else {
                val bestWordDistance = words.minOfOrNull { w ->
                    expandedQueries.minOfOrNull { eq -> levenshtein(eq, w) } ?: Int.MAX_VALUE
                } ?: levenshtein(normQuery, normName)

                val phoneticHit = words.any { w ->
                    val skelW = consonantSkeleton(w)
                    expandedQueries.any { eq ->
                        val skelQ = consonantSkeleton(eq)
                        skelW.isNotBlank() && (skelW == skelQ || levenshtein(skelW, skelQ) <= 1)
                    }
                }

                when {
                    bestWordDistance <= 1 && normQuery.length >= 3 -> {
                        score = 76
                        strong = false
                    }
                    phoneticHit && normQuery.length >= 3 -> {
                        score = 72
                        strong = false
                    }
                    bestWordDistance == 2 && normQuery.length >= 4 -> {
                        score = 62
                        strong = false
                    }
                }
            }

            if (score > 0 && recentNorms.any { r -> normName.contains(r) || r.contains(normName) }) {
                score += 12
            }

            if (score > bestScore) {
                bestScore = score
                bestCandidate = candidate
                exactOrStrong = strong
            }
        }

        if (bestCandidate == null || bestScore < 60) return ContactMatchOutcome()

        return if (exactOrStrong) {
            ContactMatchOutcome(exactMatch = bestCandidate)
        } else {
            ContactMatchOutcome(ambiguousCandidate = bestCandidate, isAmbiguous = true)
        }
    }

    private fun buildExpandedVariants(normQuery: String): List<String> {
        val list = mutableListOf(normQuery)
        val noSpaces = normQuery.replace(" ", "")
        if (noSpaces != normQuery) list.add(noSpaces)
        speechHomophoneAliases.forEach { (canonical, variants) ->
            if (normQuery == canonical || variants.any { it == normQuery || it == noSpaces || normQuery.contains(it) }) {
                list.add(canonical)
            }
        }
        return list.distinct()
    }

    fun normalize(input: String): String = input.lowercase()
        .replace(Regex("[^a-z0-9\\s]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun consonantSkeleton(word: String): String {
        val clean = word.lowercase().replace(Regex("[^a-z]"), "")
        if (clean.length <= 2) return clean
        val first = clean.first()
        val tail = clean.drop(1).replace(Regex("[aeiouhy]"), "")
        return (first + tail).replace(Regex("(.)\\1+"), "$1")
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }
}
