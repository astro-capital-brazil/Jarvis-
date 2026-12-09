package com.example.intelligence

import android.content.Context
import com.example.data.JarvisMemoryManager
import com.example.data.JarvisWebAgent
import com.example.model.JarvisMemoryItem
import com.example.model.NoteItem
import com.example.model.PdfVaultItem
import com.example.model.UserProfileMemory
import com.example.model.WebSearchResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.sqrt

/**
 * Capabilities #16, #17, and #19:
 *  - #16: Personal Knowledge Universe (Unified graph over Notes, PDFs, Memories, Research, Projects)
 *  - #17: Opportunity Intelligence (Verified search + profile matching + credibility + draft checklist)
 *  - #19: Autonomous Learning & Experimentation Lab (Hypotheses, Failed Attempts log, Teach-Back notes)
 */

// -----------------------------------------------------------------------------
// CAPABILITY #16: Personal Knowledge Universe
// -----------------------------------------------------------------------------

enum class KnowledgeProvenance(val label: String) {
    USER_NOTE("User Note"),
    DOCUMENT_PDF("Uploaded PDF"),
    REMEMBERED_MEMORY("Long-Term Memory"),
    VERIFIED_EXTERNAL_SOURCE("Verified Web/Academic Source"),
    UNVERIFIED_HYPOTHESIS("Experimental / Unverified Note")
}

data class UniverseNode(
    val id: String,
    val title: String,
    val content: String,
    val domain: String,
    val tags: List<String>,
    val provenance: KnowledgeProvenance,
    val citationUrl: String? = null,
    val masteryPercent: Int = 50,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val linkedNodeIds: List<String> = emptyList()
)

data class KnowledgeUniverseQueryResult(
    val query: String,
    val matchedNodes: List<UniverseNode>,
    val relatedConceptLinks: List<String>,
    val detectedKnowledgeGaps: List<String>
)

class PersonalKnowledgeUniverse {

    fun buildUnifiedGraph(
        notes: List<NoteItem>,
        pdfs: List<PdfVaultItem>,
        memories: List<JarvisMemoryItem>,
        knowledgeEntries: List<KnowledgeEntry>,
        experimentalFindings: List<LabInvestigation> = emptyList()
    ): List<UniverseNode> {
        val rawNodes = mutableListOf<UniverseNode>()

        notes.forEach { n ->
            val tags = extractConceptTags("${n.title} ${n.courseCode} ${n.content}")
            rawNodes.add(
                UniverseNode(
                    id = "note_${n.id}",
                    title = n.title.ifBlank { "Untitled Note" },
                    content = n.content,
                    domain = n.courseCode.ifBlank { "Notes" },
                    tags = tags,
                    provenance = KnowledgeProvenance.USER_NOTE,
                    masteryPercent = 65
                )
            )
        }

        pdfs.forEach { p ->
            val snippet = (p.summaryText + " " + p.extractedContent.take(600)).trim()
            val tags = extractConceptTags("${p.title} ${p.subject} $snippet")
            rawNodes.add(
                UniverseNode(
                    id = "pdf_${p.id}",
                    title = p.title,
                    content = snippet,
                    domain = p.subject.ifBlank { "PDF Document" },
                    tags = tags,
                    provenance = KnowledgeProvenance.DOCUMENT_PDF,
                    masteryPercent = p.progressPercent.coerceIn(0, 100),
                    updatedAtMillis = p.createdAtMillis
                )
            )
        }

        memories.forEach { m ->
            val tags = extractConceptTags("${m.key} ${m.content} ${m.category.displayName}")
            rawNodes.add(
                UniverseNode(
                    id = "mem_${m.id}",
                    title = m.key,
                    content = m.content,
                    domain = m.category.displayName,
                    tags = tags,
                    provenance = KnowledgeProvenance.REMEMBERED_MEMORY,
                    masteryPercent = 70,
                    updatedAtMillis = m.updatedAtMillis
                )
            )
        }

        knowledgeEntries.forEach { k ->
            val tags = extractConceptTags("${k.topic} ${k.domainSubject} ${k.claimText}")
            val hasCite = k.citations.isNotEmpty()
            val prov = if (k.classification == EpistemicClassification.FACT && hasCite) {
                KnowledgeProvenance.VERIFIED_EXTERNAL_SOURCE
            } else {
                KnowledgeProvenance.UNVERIFIED_HYPOTHESIS
            }
            rawNodes.add(
                UniverseNode(
                    id = "know_${k.id}",
                    title = k.topic,
                    content = k.claimText,
                    domain = k.domainSubject,
                    tags = tags,
                    provenance = prov,
                    citationUrl = k.citations.firstOrNull()?.sourceUriOrId,
                    masteryPercent = k.confidencePercent,
                    updatedAtMillis = k.createdAtMillis
                )
            )
        }

        experimentalFindings.forEach { lab ->
            val tags = extractConceptTags("${lab.subject} ${lab.question} ${lab.confirmedFindings.joinToString()}")
            rawNodes.add(
                UniverseNode(
                    id = "lab_${lab.id}",
                    title = "Lab: ${lab.subject}",
                    content = lab.teachBackSummary.ifBlank { lab.question },
                    domain = "Learning Lab",
                    tags = tags,
                    provenance = KnowledgeProvenance.UNVERIFIED_HYPOTHESIS,
                    masteryPercent = if (lab.confirmedFindings.isNotEmpty()) 78 else 40,
                    updatedAtMillis = lab.updatedAtMillis
                )
            )
        }

        // Link nodes sharing meaningful concept tags
        return rawNodes.map { node ->
            val tagSet = node.tags.toSet()
            val linked = rawNodes.filter { other ->
                other.id != node.id && other.tags.any { it in tagSet }
            }.take(6).map { it.id }
            node.copy(linkedNodeIds = linked)
        }
    }

    fun semanticSearchUniverse(
        query: String,
        nodes: List<UniverseNode>,
        limit: Int = 6
    ): KnowledgeUniverseQueryResult {
        val queryTokens = tokenizeForVector(query)
        if (nodes.isEmpty()) {
            return KnowledgeUniverseQueryResult(
                query = query,
                matchedNodes = emptyList(),
                relatedConceptLinks = emptyList(),
                detectedKnowledgeGaps = listOf("Knowledge Universe is currently empty — save notes, PDFs, or research entries first.")
            )
        }

        val scored = nodes.map { node ->
            val docTokens = tokenizeForVector("${node.title} ${node.domain} ${node.content} ${node.tags.joinToString(" ")}")
            val sim = cosineKeywordSimilarity(queryTokens, docTokens)
            val titleBoost = if (node.title.contains(query.trim(), ignoreCase = true)) 0.35 else 0.0
            node to (sim + titleBoost)
        }.filter { it.second > 0.05 }.sortedByDescending { it.second }.take(limit)

        val matched = scored.map { it.first }
        val nodeById = nodes.associateBy { it.id }
        val links = matched.flatMap { it.linkedNodeIds }
            .distinct()
            .filter { id -> matched.none { it.id == id } }
            .mapNotNull { nodeById[it] }
            .take(5)
            .map { "${it.title} (${it.provenance.label})" }

        val gaps = mutableListOf<String>()
        if (matched.isEmpty()) {
            gaps.add("No stored Notes, PDFs, or verified sources cover \"$query\". Consider running Online Research or Learning Lab.")
        } else {
            val unverifiedOnly = matched.all { it.provenance == KnowledgeProvenance.UNVERIFIED_HYPOTHESIS }
            if (unverifiedOnly) {
                gaps.add("Matching entries are experimental/unverified hypotheses only — verify against authoritative sources.")
            }
            val lowMasteryPdfs = matched.filter { it.provenance == KnowledgeProvenance.DOCUMENT_PDF && it.masteryPercent < 40 }
            if (lowMasteryPdfs.isNotEmpty()) {
                gaps.add("Low study mastery on PDF: ${lowMasteryPdfs.joinToString { "${it.title} (${it.masteryPercent}%)" }}.")
            }
        }

        return KnowledgeUniverseQueryResult(
            query = query,
            matchedNodes = matched,
            relatedConceptLinks = links,
            detectedKnowledgeGaps = gaps
        )
    }

    private fun extractConceptTags(text: String): List<String> {
        val stop = setOf("the", "and", "for", "with", "that", "this", "from", "into", "your", "have", "about", "what", "when", "where")
        return text.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in stop }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(8)
            .map { it.key }
    }

    private fun tokenizeForVector(text: String): List<String> {
        return text.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }
    }

    private fun cosineKeywordSimilarity(a: List<String>, b: List<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val fa = a.groupingBy { it }.eachCount()
        val fb = b.groupingBy { it }.eachCount()
        val dot = fa.keys.sumOf { k -> (fa[k] ?: 0) * (fb[k] ?: 0) }.toDouble()
        val magA = sqrt(fa.values.sumOf { it * it }.toDouble())
        val magB = sqrt(fb.values.sumOf { it * it }.toDouble())
        return if (magA == 0.0 || magB == 0.0) 0.0 else dot / (magA * magB)
    }
}

// -----------------------------------------------------------------------------
// CAPABILITY #17: Opportunity Intelligence
// -----------------------------------------------------------------------------

enum class OpportunityStatus(val label: String) {
    DISCOVERED("Discovered"),
    PREPARING_DRAFT("Drafting Checklist"),
    READY_FOR_USER_SUBMIT("Ready — User Review"),
    DISMISSED("Dismissed")
}

data class TrackedOpportunity(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val category: String, // Scholarship, Fellowship, Grant, Competition, Freelance/Internship
    val sourceUrl: String,
    val sourceDomain: String,
    val deadlineHint: String,
    val fitScorePercent: Int,
    val eligibilitySummary: String,
    val preparationChecklist: List<String>,
    val credibilityWarning: String? = null,
    val status: OpportunityStatus = OpportunityStatus.DISCOVERED,
    val discoveredAtMillis: Long = System.currentTimeMillis()
)

class OpportunityIntelligenceEngine(
    private val context: Context,
    private val webAgent: JarvisWebAgent? = null,
    private val securityInspector: SecurityIntelligenceInspector? = null
) {
    private val stateFile = File(context.filesDir, "jarvis_opportunities_v1.json")
    private val _opportunities = MutableStateFlow(loadPersisted())
    val opportunities: StateFlow<List<TrackedOpportunity>> = _opportunities.asStateFlow()

    suspend fun discoverVerifiedOpportunities(
        focusQuery: String,
        profile: UserProfileMemory?
    ): Pair<List<TrackedOpportunity>, String?> {
        val cleanQuery = focusQuery.trim().ifBlank {
            "mechanical engineering undergraduate scholarships fellowships internships 2025 2026"
        }
        val agent = webAgent ?: return emptyList<TrackedOpportunity>() to
            "Web search service unavailable — cannot invent or guess opportunities offline."

        val bundle = agent.researchTopic(
            query = cleanQuery,
            isAcademicFocus = true
        )
        if (!bundle.hasVerifiedData) {
            return emptyList<TrackedOpportunity>() to
                (bundle.searchErrors.firstOrNull() ?: "No verified opportunities returned from web search (offline or rate-limited).")
        }

        val added = bundle.searchResults.map { res ->
            evaluateAndTrackSearchResult(res, profile)
        }
        return added to null
    }

    fun evaluateAndTrackSearchResult(
        result: WebSearchResult,
        profile: UserProfileMemory?
    ): TrackedOpportunity {
        val urlAssessment = securityInspector?.analyzeUrlSafety(result.url)
        val combined = "${result.title} ${result.snippet}".lowercase()
        val category = when {
            combined.contains("scholarship") || combined.contains("bursary") -> "Scholarship"
            combined.contains("grant") || combined.contains("funding") -> "Grant"
            combined.contains("fellowship") -> "Fellowship"
            combined.contains("competition") || combined.contains("hackathon") || combined.contains("challenge") -> "Competition"
            else -> "Internship / Career"
        }
        var fit = 55
        if (combined.contains("engineering") || combined.contains("mechanical") || combined.contains("stem")) fit += 18
        if (combined.contains("undergraduate") || combined.contains("200") || combined.contains("student")) fit += 12
        if (combined.contains("nigeria") || combined.contains("africa") || combined.contains("international")) fit += 10
        if (urlAssessment?.riskLevel == "HIGH") fit = (fit - 40).coerceAtLeast(10)

        val deadline = Regex("(?:deadline|closes|due)[:\\s]+([A-Za-z]+\\s+\\d{1,2}(?:,?\\s+20\\d{2})?|\\d{1,2}\\s+[A-Za-z]+\\s+20\\d{2})", RegexOption.IGNORE_CASE)
            .find(result.snippet)?.groupValues?.get(1)?.trim()
            ?: result.publishedDate.ifBlank { "Check official page deadline" }

        val checklist = listOf(
            "Verify exact eligibility & deadline directly on ${result.domain.ifBlank { result.url }}.",
            "Prepare updated CV/academic transcript (${profile?.school?.takeIf { it.isNotBlank() } ?: "Current Academic Profile"}).",
            "Draft statement of purpose tailored to $category criteria.",
            "Final Review: User manually verifies and submits application (no autonomous submission)."
        )

        val tracked = TrackedOpportunity(
            title = result.title.take(90),
            category = category,
            sourceUrl = result.url,
            sourceDomain = result.domain,
            deadlineHint = deadline,
            fitScorePercent = fit.coerceIn(0, 98),
            eligibilitySummary = result.snippet.take(220),
            preparationChecklist = checklist,
            credibilityWarning = if (urlAssessment != null && urlAssessment.riskLevel != "LOW") {
                "${urlAssessment.riskLevel}: ${urlAssessment.reasons.joinToString("; ")}"
            } else null
        )

        val current = _opportunities.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.sourceUrl == tracked.sourceUrl }
        if (existingIdx >= 0) current[existingIdx] = tracked else current.add(0, tracked)
        _opportunities.value = current.take(40)
        persist(_opportunities.value)
        return tracked
    }

    fun updateStatus(id: String, status: OpportunityStatus) {
        _opportunities.value = _opportunities.value.map {
            if (it.id == id) it.copy(status = status) else it
        }
        persist(_opportunities.value)
    }

    private fun loadPersisted(): List<TrackedOpportunity> {
        return runCatching {
            if (!stateFile.exists()) return emptyList()
            val arr = JSONArray(stateFile.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val cl = o.optJSONArray("checklist")?.let { cArr ->
                    (0 until cArr.length()).map { cIdx -> cArr.getString(cIdx) }
                }.orEmpty()
                TrackedOpportunity(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    category = o.optString("category"),
                    sourceUrl = o.optString("sourceUrl"),
                    sourceDomain = o.optString("sourceDomain"),
                    deadlineHint = o.optString("deadlineHint"),
                    fitScorePercent = o.optInt("fitScorePercent", 50),
                    eligibilitySummary = o.optString("eligibilitySummary"),
                    preparationChecklist = cl,
                    credibilityWarning = o.optString("credibilityWarning").takeIf { it.isNotBlank() },
                    status = runCatching { OpportunityStatus.valueOf(o.optString("status")) }.getOrDefault(OpportunityStatus.DISCOVERED),
                    discoveredAtMillis = o.optLong("discoveredAtMillis")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun persist(list: List<TrackedOpportunity>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("title", item.title)
                        put("category", item.category)
                        put("sourceUrl", item.sourceUrl)
                        put("sourceDomain", item.sourceDomain)
                        put("deadlineHint", item.deadlineHint)
                        put("fitScorePercent", item.fitScorePercent)
                        put("eligibilitySummary", item.eligibilitySummary)
                        put("checklist", JSONArray(item.preparationChecklist))
                        put("credibilityWarning", item.credibilityWarning ?: "")
                        put("status", item.status.name)
                        put("discoveredAtMillis", item.discoveredAtMillis)
                    }
                )
            }
            stateFile.writeText(arr.toString())
        }
    }
}

// -----------------------------------------------------------------------------
// CAPABILITY #19: Autonomous Learning & Experimentation Lab
// -----------------------------------------------------------------------------

data class LabHypothesisAttempt(
    val hypothesis: String,
    val methodUsed: String,
    val outcomeObserved: String,
    val confirmed: Boolean
)

data class LabInvestigation(
    val id: String = UUID.randomUUID().toString(),
    val subject: String,
    val question: String,
    val sourcesConsulted: List<String> = emptyList(),
    val attempts: List<LabHypothesisAttempt> = emptyList(),
    val confirmedFindings: List<String> = emptyList(),
    val failedHypotheses: List<String> = emptyList(),
    val teachBackSummary: String = "",
    val status: String = "COMPLETED",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

class AutonomousLearningLabEngine(
    private val context: Context,
    private val webAgent: JarvisWebAgent? = null,
    private val simulationLab: SimulationLabEngine? = null,
    private val knowledgeEngine: ResearchAndKnowledgeEngine? = null
) {
    private val labFile = File(context.filesDir, "jarvis_learning_lab_v1.json")
    private val _investigations = MutableStateFlow(loadPersisted())
    val investigations: StateFlow<List<LabInvestigation>> = _investigations.asStateFlow()

    /**
     * Runs a structured self-directed investigation pipeline safely in foreground or background WorkManager:
     * 1) Gather verified external/local sources
     * 2) Formulate & test quantitative or logical hypotheses in sandboxed Simulation Lab
     * 3) Preserve BOTH confirmed findings AND failed hypotheses transparently
     * 4) Build teach-back explanation without contaminating verified Facts with raw speculation.
     */
    suspend fun runInvestigation(
        subject: String,
        questionOrFormula: String,
        allowWebLookup: Boolean = true
    ): LabInvestigation {
        val cleanSubject = subject.trim().ifBlank { "Engineering & Science Study" }
        val sources = mutableListOf<String>()
        val attempts = mutableListOf<LabHypothesisAttempt>()
        val confirmed = mutableListOf<String>()
        val failed = mutableListOf<String>()

        val agent = webAgent
        if (allowWebLookup && agent != null) {
            val bundle = runCatching {
                agent.researchTopic(cleanSubject, isAcademicFocus = false)
            }.getOrNull()
            bundle?.searchResults?.forEach { hit ->
                sources.add("${hit.title} (${hit.url})")
            }
        }

        // Local Knowledge Vault cross-check
        knowledgeEngine?.searchKnowledge(cleanSubject)?.take(2)?.forEach { k ->
            sources.add("[Vault: ${k.classification.label}] ${k.topic}")
        }

        // Safe Simulation Lab verification step only if an explicit formula/operator/assignment is present
        val lab = simulationLab ?: SimulationLabEngine(context)
        val exprMatch = Regex("([a-zA-Z0-9_]+\\s*=\\s*[^\\n]+|[0-9.+()\\s]*[+\\-*/^][0-9.+\\-*/^()\\s]+)").find(questionOrFormula)
        if (exprMatch != null) {
            val eval = lab.evaluateMathOrEngineeringExpression(exprMatch.value.trim())
            attempts.add(
                LabHypothesisAttempt(
                    hypothesis = "Quantitative evaluation of '${exprMatch.value.trim()}'",
                    methodUsed = "Sandboxed Simulation Lab Expression Engine",
                    outcomeObserved = if (eval.success) eval.outputText else (eval.errorMessage ?: "Evaluation failed"),
                    confirmed = eval.success
                )
            )
            if (eval.success) {
                confirmed.add("Computed reproducibly in sandbox: ${eval.outputText}")
            } else {
                failed.add("Expression check '${exprMatch.value.trim()}' failed cleanly: ${eval.errorMessage}")
            }
        }

        if (sources.isEmpty() && confirmed.isEmpty()) {
            val hyp = "Assumed '$cleanSubject' parameters can be resolved without external source fetch."
            attempts.add(
                LabHypothesisAttempt(
                    hypothesis = hyp,
                    methodUsed = "Source Verification Check",
                    outcomeObserved = "Failed: No offline/online citations matched; flagged for external study.",
                    confirmed = false
                )
            )
            failed.add(hyp)
        } else if (sources.isNotEmpty() && confirmed.isEmpty()) {
            confirmed.add("Collected ${sources.size} source reference(s) for structured synthesis.")
        }

        val teachBack = buildString {
            append("Teach-Back Summary for $cleanSubject:\n")
            append("• Question Investigated: $questionOrFormula\n")
            if (confirmed.isNotEmpty()) append("• Confirmed Findings: ${confirmed.joinToString("; ")}\n")
            if (failed.isNotEmpty()) append("• Refuted / Failed Hypotheses Logged: ${failed.joinToString("; ")}\n")
            append("• Sources (${sources.size}): ${if (sources.isEmpty()) "None offline — queued for online verification" else sources.joinToString(", ")}\n")
            append("• Epistemic Note: Experimental lab notes are kept separate from verified established facts.")
        }.trim()

        val record = LabInvestigation(
            subject = cleanSubject,
            question = questionOrFormula,
            sourcesConsulted = sources,
            attempts = attempts,
            confirmedFindings = confirmed,
            failedHypotheses = failed,
            teachBackSummary = teachBack,
            status = if (sources.isEmpty() && confirmed.isEmpty()) "NEEDS_SOURCES" else "COMPLETED"
        )

        val updated = listOf(record) + _investigations.value.take(29)
        _investigations.value = updated
        persist(updated)

        // Log into Research Vault strictly as HYPOTHESIS / UNCERTAINTY unless sources verify FACT
        knowledgeEngine?.ingestKnowledge(
            domainSubject = cleanSubject,
            topic = "Lab Investigation: ${cleanSubject.take(40)}",
            claimText = teachBack.take(300),
            classification = if (sources.isNotEmpty() && confirmed.isNotEmpty()) {
                EpistemicClassification.HYPOTHESIS
            } else {
                EpistemicClassification.UNCERTAINTY
            },
            citations = emptyList()
        )

        return record
    }

    private fun loadPersisted(): List<LabInvestigation> {
        return runCatching {
            if (!labFile.exists()) return emptyList()
            val arr = JSONArray(labFile.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val srcs = o.optJSONArray("sources")?.let { s -> (0 until s.length()).map { idx -> s.getString(idx) } }.orEmpty()
                val conf = o.optJSONArray("confirmed")?.let { c -> (0 until c.length()).map { idx -> c.getString(idx) } }.orEmpty()
                val fail = o.optJSONArray("failed")?.let { f -> (0 until f.length()).map { idx -> f.getString(idx) } }.orEmpty()
                LabInvestigation(
                    id = o.optString("id"),
                    subject = o.optString("subject"),
                    question = o.optString("question"),
                    sourcesConsulted = srcs,
                    confirmedFindings = conf,
                    failedHypotheses = fail,
                    teachBackSummary = o.optString("teachBackSummary"),
                    status = o.optString("status", "COMPLETED"),
                    updatedAtMillis = o.optLong("updatedAtMillis")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun persist(list: List<LabInvestigation>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("subject", item.subject)
                        put("question", item.question)
                        put("sources", JSONArray(item.sourcesConsulted))
                        put("confirmed", JSONArray(item.confirmedFindings))
                        put("failed", JSONArray(item.failedHypotheses))
                        put("teachBackSummary", item.teachBackSummary)
                        put("status", item.status)
                        put("updatedAtMillis", item.updatedAtMillis)
                    }
                )
            }
            labFile.writeText(arr.toString())
        }
    }
}
