package com.example.intelligence

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/**
 * Systems 15 & 27: Research & Knowledge Learning Intelligence.
 * - Dynamic subject/project taxonomy (supports ANY user-defined topic — never limited to preloaded courses)
 * - Ingests PDFs, web research, academic papers (OpenAlex), code snippets, and user study notes
 * - Separates Verified Facts (with Source Citations) vs Hypotheses vs Uncertainties explicitly
 * - Persists searchable structured knowledge items cleanly via SharedPreferences JSON vault
 */
enum class EpistemicClassification(val label: String) {
    FACT("Verified Fact"),
    HYPOTHESIS("Hypothesis / Interpretation"),
    UNCERTAINTY("Uncertainty / Open Question")
}

enum class SourceAuthorityTier(val label: String, val weight: Int) {
    PEER_REVIEWED_OR_SPEC("Peer-Reviewed / Official Spec", 95),
    PRIMARY_DOCUMENT("Primary Imported Document / PDF", 85),
    TRUSTED_REFERENCE("Academic / Engineering Reference", 75),
    WEB_ARTICLE("General Web Source", 55),
    UNVERIFIED("Unverified / Working Note", 30)
}

data class KnowledgeCitation(
    val sourceTitle: String,
    val sourceUriOrId: String,
    val authority: SourceAuthorityTier,
    val pageOrSection: String = ""
)

data class KnowledgeEntry(
    val id: String = UUID.randomUUID().toString(),
    val domainSubject: String,
    val topic: String,
    val claimText: String,
    val classification: EpistemicClassification,
    val citations: List<KnowledgeCitation> = emptyList(),
    val tags: List<String> = emptyList(),
    val confidencePercent: Int = 80,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class ResearchComparisonReport(
    val query: String,
    val domainSubject: String,
    val verifiedFacts: List<KnowledgeEntry>,
    val hypotheses: List<KnowledgeEntry>,
    val uncertainties: List<KnowledgeEntry>,
    val sourceComparisonNotes: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

class ResearchAndKnowledgeEngine(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _entries = MutableStateFlow(loadEntries())
    val entries: StateFlow<List<KnowledgeEntry>> = _entries.asStateFlow()

    fun getAllDomains(): List<String> =
        _entries.value.map { it.domainSubject }.filter { it.isNotBlank() }.distinct().sorted()

    fun ingestKnowledge(
        domainSubject: String,
        topic: String,
        claimText: String,
        classification: EpistemicClassification,
        citations: List<KnowledgeCitation>,
        tags: List<String> = emptyList(),
        confidencePercent: Int = if (classification == EpistemicClassification.FACT) 90 else 65
    ): KnowledgeEntry {
        val cleanDomain = domainSubject.trim().ifBlank { "General Knowledge" }
        val cleanClaim = claimText.trim()
        // Refuse silently promoting un-cited empirical claims to 100% Verified Fact without source transparency
        val adjustedConfidence = if (classification == EpistemicClassification.FACT && citations.isEmpty()) {
            confidencePercent.coerceAtMost(60)
        } else {
            confidencePercent.coerceIn(10, 99)
        }

        val entry = KnowledgeEntry(
            domainSubject = cleanDomain,
            topic = topic.trim().ifBlank { cleanDomain },
            claimText = cleanClaim.take(1800),
            classification = classification,
            citations = citations,
            tags = tags.distinct().take(8),
            confidencePercent = adjustedConfidence
        )
        val updated = (listOf(entry) + _entries.value).take(MAX_ENTRIES)
        _entries.value = updated
        persistEntries(updated)
        return entry
    }

    fun ingestDocumentText(
        domainSubject: String,
        documentTitle: String,
        sourceId: String,
        extractedBody: String,
        authority: SourceAuthorityTier = SourceAuthorityTier.PRIMARY_DOCUMENT
    ): List<KnowledgeEntry> {
        if (extractedBody.isBlank()) return emptyList()
        val citation = KnowledgeCitation(
            sourceTitle = documentTitle,
            sourceUriOrId = sourceId,
            authority = authority
        )
        val paragraphs = extractedBody.split(Regex("\\n{2,}|(?<=\\.)\\s+(?=[A-Z])"))
            .map { it.trim() }
            .filter { it.length >= 28 }
            .take(8)

        val added = mutableListOf<KnowledgeEntry>()
        paragraphs.forEach { para ->
            val lower = para.lowercase(Locale.ROOT)
            val cls = when {
                lower.contains("may ") || lower.contains("might ") || lower.contains("suggests") ||
                    lower.contains("hypothesis") || lower.contains("proposed") -> EpistemicClassification.HYPOTHESIS
                lower.contains("unknown") || lower.contains("unclear") || lower.contains("limitation") ||
                    lower.contains("not yet verified") -> EpistemicClassification.UNCERTAINTY
                else -> EpistemicClassification.FACT
            }
            added.add(
                ingestKnowledge(
                    domainSubject = domainSubject,
                    topic = documentTitle,
                    claimText = para.take(500),
                    classification = cls,
                    citations = listOf(citation)
                )
            )
        }
        return added
    }

    fun searchKnowledge(query: String, domainFilter: String? = null): List<KnowledgeEntry> {
        val stop = setOf("is", "in", "on", "to", "of", "it", "at", "or", "an", "as", "be", "by", "my", "we", "are", "was", "for", "and", "the", "than", "that", "this", "with", "from")
        val tokens = query.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9_+]+"))
            .filter { it.length >= 2 && it !in stop }
        return _entries.value.filter { item ->
            (domainFilter.isNullOrBlank() || item.domainSubject.equals(domainFilter, ignoreCase = true)) &&
                (tokens.isEmpty() || tokens.any { t ->
                    item.topic.lowercase(Locale.ROOT).contains(t) ||
                        item.claimText.lowercase(Locale.ROOT).contains(t) ||
                        item.domainSubject.lowercase(Locale.ROOT).contains(t) ||
                        item.tags.any { it.lowercase(Locale.ROOT).contains(t) }
                })
        }.sortedByDescending { entry ->
            val topWeight = entry.citations.maxOfOrNull { it.authority.weight } ?: 0
            (if (entry.classification == EpistemicClassification.FACT) 100 else 40) + topWeight
        }
    }

    fun buildStructuredComparisonReport(
        query: String,
        domainSubject: String,
        candidateMatches: List<KnowledgeEntry> = searchKnowledge(query, domainSubject.takeIf { it.isNotBlank() })
    ): ResearchComparisonReport {
        val facts = candidateMatches.filter { it.classification == EpistemicClassification.FACT }
        val hyps = candidateMatches.filter { it.classification == EpistemicClassification.HYPOTHESIS }
        val uncs = candidateMatches.filter { it.classification == EpistemicClassification.UNCERTAINTY }.toMutableList()
        if (facts.isEmpty() && uncs.isEmpty()) {
            uncs.add(
                KnowledgeEntry(
                    domainSubject = domainSubject.ifBlank { "Research" },
                    topic = query,
                    claimText = "No peer-reviewed or primary citations stored locally for \"$query\" yet — requires live source verification.",
                    classification = EpistemicClassification.UNCERTAINTY,
                    confidencePercent = 40
                )
            )
        }

        val authorities = candidateMatches.flatMap { it.citations }.distinctBy { it.sourceTitle }
        val compNotes = if (authorities.isEmpty()) {
            "No external citations attached yet; clearly separated verified gaps from speculation."
        } else {
            val ranked = authorities.sortedByDescending { it.authority.weight }
            "Compared ${ranked.size} source(s): Top authority \"${ranked.first().sourceTitle}\" (${ranked.first().authority.label})."
        }
        return ResearchComparisonReport(
            query = query,
            domainSubject = domainSubject.ifBlank { "Multi-Domain Research" },
            verifiedFacts = facts,
            hypotheses = hyps,
            uncertainties = uncs,
            sourceComparisonNotes = compNotes
        )
    }

    fun formatReportMarkdown(report: ResearchComparisonReport): String = buildString {
        append("**Research Brief (${report.domainSubject}): ${report.query}**\n")
        append("${report.sourceComparisonNotes}\n\n")
        append("**1. Verified Facts (${report.verifiedFacts.size})**\n")
        if (report.verifiedFacts.isEmpty()) {
            append("• None verified locally with strong citations.\n")
        } else {
            report.verifiedFacts.take(5).forEach { f ->
                val cite = f.citations.firstOrNull()?.let { " [Source: ${it.sourceTitle}]" } ?: " [Uncited Note]"
                append("• ${f.claimText.take(220)}$cite\n")
            }
        }
        append("\n**2. Hypotheses & Working Interpretations (${report.hypotheses.size})**\n")
        if (report.hypotheses.isEmpty()) append("• None recorded.\n")
        else report.hypotheses.take(4).forEach { h -> append("• ${h.claimText.take(200)} (Conf: ${h.confidencePercent}%)\n") }

        append("\n**3. Uncertainties & Open Questions (${report.uncertainties.size})**\n")
        report.uncertainties.take(4).forEach { u -> append("• ${u.claimText.take(200)}\n") }
    }.trim()

    private fun persistEntries(list: List<KnowledgeEntry>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { e ->
                arr.put(JSONObject().apply {
                    put("id", e.id)
                    put("domainSubject", e.domainSubject)
                    put("topic", e.topic)
                    put("claimText", e.claimText)
                    put("classification", e.classification.name)
                    put("confidencePercent", e.confidencePercent)
                    put("createdAtMillis", e.createdAtMillis)
                    put("tags", JSONArray(e.tags))
                    put("citations", JSONArray().apply {
                        e.citations.forEach { c ->
                            put(JSONObject().apply {
                                put("sourceTitle", c.sourceTitle)
                                put("sourceUriOrId", c.sourceUriOrId)
                                put("authority", c.authority.name)
                                put("pageOrSection", c.pageOrSection)
                            })
                        }
                    })
                })
            }
            prefs.edit().putString(KEY_KNOWLEDGE_ENTRIES, arr.toString()).apply()
        }
    }

    private fun loadEntries(): List<KnowledgeEntry> {
        val raw = prefs.getString(KEY_KNOWLEDGE_ENTRIES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val citesArr = o.optJSONArray("citations") ?: JSONArray()
                val citations = (0 until citesArr.length()).map { cIdx ->
                    val co = citesArr.getJSONObject(cIdx)
                    KnowledgeCitation(
                        sourceTitle = co.optString("sourceTitle"),
                        sourceUriOrId = co.optString("sourceUriOrId"),
                        authority = runCatching { SourceAuthorityTier.valueOf(co.optString("authority")) }
                            .getOrDefault(SourceAuthorityTier.WEB_ARTICLE),
                        pageOrSection = co.optString("pageOrSection")
                    )
                }
                val tagsArr = o.optJSONArray("tags") ?: JSONArray()
                val tags = (0 until tagsArr.length()).map { tIdx -> tagsArr.optString(tIdx) }.filter { it.isNotBlank() }
                KnowledgeEntry(
                    id = o.optString("id"),
                    domainSubject = o.optString("domainSubject"),
                    topic = o.optString("topic"),
                    claimText = o.optString("claimText"),
                    classification = runCatching { EpistemicClassification.valueOf(o.optString("classification")) }
                        .getOrDefault(EpistemicClassification.HYPOTHESIS),
                    citations = citations,
                    tags = tags,
                    confidencePercent = o.optInt("confidencePercent", 75),
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "jarvis_knowledge_vault_store"
        private const val KEY_KNOWLEDGE_ENTRIES = "knowledge_entries_json"
        private const val MAX_ENTRIES = 180
    }
}
