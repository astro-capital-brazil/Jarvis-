package com.example.intelligence

import android.content.Context
import android.net.Uri
import com.example.data.JarvisPdfManager
import com.example.data.JarvisVaultRepository
import com.example.data.JarvisWebAgent
import com.example.data.SupabaseAiClient
import java.io.File
import java.util.Locale

/**
 * Research, Knowledge Synthesis & Document Creation Plugin:
 * Method A: Live Web/Academic Search via JarvisWebAgent (Tavily/Serper/DDG/Wikipedia/OpenAlex)
 * Method C: Local ResearchAndKnowledgeEngine + CreativeStudioEngine export (PDF, Markdown, HTML, TXT) + FileProvider URI
 */
class ResearchToDocumentPlugin(
    private val context: Context,
    private val devicePort: JarvisDevicePort,
    private val researchEngine: ResearchAndKnowledgeEngine,
    private val creativeEngine: CreativeStudioEngine,
    private val fileEngine: DownloadAndFileEngine?,
    private val vaultRepository: JarvisVaultRepository?,
    private val supabaseAiClient: SupabaseAiClient? = null,
    private val webAgent: JarvisWebAgent = JarvisWebAgent(supabaseAiClient = supabaseAiClient)
) : JarvisPlugin {

    override val pluginId: String = "plugin_research_knowledge"
    override val displayName: String = "Research & Document Export"
    override val version: Int = 1
    override val domain: PluginDomain = PluginDomain.RESEARCH_KNOWLEDGE
    override val capabilityKeys: Set<String> = setOf("research.topic", "knowledge.lookup", "document.export")
    override val supportedMethods: Set<IntegrationMethod> = setOf(
        IntegrationMethod.DIRECT_API,
        IntegrationMethod.ANDROID_SYSTEM_CAPABILITY
    )

    override fun matchScore(request: PluginRequest): Int {
        val l = request.lowerText
        val hasResearch = l.startsWith("research ") || l.contains("research about ") ||
            l.contains("research on ") || l.startsWith("investigate ")
        val wantsDoc = l.contains("create a pdf") || l.contains("create pdf") ||
            l.contains("create a document") || l.contains("create document") ||
            l.contains("write a document") || l.contains("write a report") ||
            l.contains("create a report") || l.contains("create a markdown") ||
            l.contains("save as pdf") || l.contains("export pdf") ||
            l.contains("markdown") || l.contains("html") ||
            l.contains("document") || l.contains("report") || l.contains(" pdf")
        val wantsOfflineOrVault = l.contains("offline") || l.contains("knowledge vault") || l.contains("from my notes")
        val isAssignmentOrTimetable = l.contains("assignment") || l.contains("timetable")
        if (isAssignmentOrTimetable) return 0
        return when {
            hasResearch && wantsDoc -> 96
            hasResearch && wantsOfflineOrVault -> 84
            wantsDoc && (hasResearch || l.startsWith("create ") || l.startsWith("write ") || l.startsWith("export ")) &&
                !l.contains("birthday") && !l.contains("greeting") && !l.contains("logo") -> 84
            else -> 0
        }
    }

    override fun evaluateMethodCandidates(request: PluginRequest): List<IntegrationCandidate> {
        val online = devicePort.isNetworkConnected()
        val knowledgeCount = researchEngine.entries.value.size
        return listOf(
            IntegrationCandidate(
                method = IntegrationMethod.DIRECT_API,
                label = "Live Web & Academic Research APIs",
                isAvailable = online,
                missingRequirement = if (online) null else "Internet connection required for live web sources",
                reliabilityScore = if (online) 92 else 0
            ),
            IntegrationCandidate(
                method = IntegrationMethod.ANDROID_SYSTEM_CAPABILITY,
                label = "Local Knowledge Vault & Native Document Studio",
                isAvailable = true,
                reliabilityScore = if (knowledgeCount > 0) 88 else 76
            )
        )
    }

    override fun executeSync(request: PluginRequest): PluginExecutionOutcome =
        executeInternal(request, liveBundle = null, attemptedOnline = false)

    override suspend fun executeSuspend(request: PluginRequest): PluginExecutionOutcome {
        val online = devicePort.isNetworkConnected()
        val offlineForced = vaultRepository?.settings?.value?.offlineModeForced == true
        val topic = extractTopic(request.normalizedText)
        val shouldTryOnline = online && !offlineForced && topic.isNotBlank() &&
            !request.lowerText.contains("offline")
        val isAcademic = request.lowerText.contains("paper") || request.lowerText.contains("journal") ||
            request.lowerText.contains("engineering") || request.lowerText.contains("physics") ||
            request.lowerText.contains("science") || request.lowerText.contains("study")

        val bundle = if (shouldTryOnline && request.preferAsyncOnline) {
            runCatching { webAgent.researchTopic(topic, isAcademicFocus = isAcademic) }.getOrNull()
        } else {
            null
        }
        return executeInternal(request, liveBundle = bundle, attemptedOnline = shouldTryOnline && request.preferAsyncOnline)
    }

    private fun executeInternal(
        request: PluginRequest,
        liveBundle: com.example.model.ResearchBundle?,
        attemptedOnline: Boolean
    ): PluginExecutionOutcome {
        val candidates = evaluateMethodCandidates(request)
        val attempts = mutableListOf<PluginMethodAttempt>()
        val topic = extractTopic(request.normalizedText).ifBlank { "Research Brief" }
        val wantsDoc = request.lowerText.contains("pdf") || request.lowerText.contains("document") ||
            request.lowerText.contains("report") || request.lowerText.contains("markdown") ||
            request.lowerText.contains(".md") || request.lowerText.contains("html") ||
            request.sharedArtifacts["REQUIRE_DOCUMENT_EXPORT"] == "true"

        val format = detectExportFormat(request)

        // Ingest live research sources into ResearchAndKnowledgeEngine if available
        val liveFacts = mutableListOf<String>()
        val liveCitations = mutableListOf<KnowledgeCitation>()
        if (liveBundle != null) {
            val fetchedOk = liveBundle.fetchedSources.filter { it.fetchSucceeded && it.excerpt.isNotBlank() }
            if (fetchedOk.isNotEmpty()) {
                attempts.add(
                    PluginMethodAttempt(
                        IntegrationMethod.DIRECT_API,
                        "Live Web Research",
                        true,
                        "${fetchedOk.size} fetched source(s)"
                    )
                )
                fetchedOk.take(3).forEach { src ->
                    val tier = when {
                        src.authorityTier.contains("Academic", true) -> SourceAuthorityTier.PEER_REVIEWED_OR_SPEC
                        src.authorityTier.contains("Official", true) -> SourceAuthorityTier.TRUSTED_REFERENCE
                        else -> SourceAuthorityTier.WEB_ARTICLE
                    }
                    val citation = KnowledgeCitation(src.title, src.url, tier)
                    liveCitations.add(citation)
                    val snippet = src.excerpt.replace(Regex("\\s+"), " ").trim().take(420)
                    liveFacts.add("$snippet (${src.title} — ${src.url})")
                    researchEngine.ingestKnowledge(
                        domainSubject = topic.take(40),
                        topic = topic,
                        claimText = snippet,
                        classification = EpistemicClassification.FACT,
                        citations = listOf(citation),
                        tags = listOf("web_research")
                    )
                }
            } else if (liveBundle.searchResults.isNotEmpty()) {
                attempts.add(
                    PluginMethodAttempt(
                        IntegrationMethod.DIRECT_API,
                        "Live Search Index",
                        true,
                        "${liveBundle.searchResults.size} search result(s)"
                    )
                )
                liveBundle.searchResults.take(4).forEach { res ->
                    val citation = KnowledgeCitation(res.title, res.url, SourceAuthorityTier.WEB_ARTICLE)
                    liveCitations.add(citation)
                    val line = "${res.title}: ${res.snippet.take(240)} (${res.url})"
                    liveFacts.add(line)
                    researchEngine.ingestKnowledge(
                        domainSubject = topic.take(40),
                        topic = topic,
                        claimText = line,
                        classification = EpistemicClassification.FACT,
                        citations = listOf(citation),
                        tags = listOf("search_snippet")
                    )
                }
            } else {
                attempts.add(
                    PluginMethodAttempt(
                        IntegrationMethod.DIRECT_API,
                        "Live Web Research",
                        false,
                        liveBundle.searchErrors.firstOrNull() ?: "No reachable live sources"
                    )
                )
            }
        } else if (attemptedOnline) {
            attempts.add(PluginMethodAttempt(IntegrationMethod.DIRECT_API, "Live Web Research", false, "Network unavailable or timed out"))
        }

        // Method C fallback & consolidation from Local Knowledge Vault
        val localReport = researchEngine.buildStructuredComparisonReport(topic, "")
        val hasLocalFacts = localReport.verifiedFacts.isNotEmpty() || localReport.hypotheses.isNotEmpty()
        attempts.add(
            PluginMethodAttempt(
                IntegrationMethod.ANDROID_SYSTEM_CAPABILITY,
                "Knowledge Vault",
                hasLocalFacts || liveFacts.isNotEmpty(),
                "${localReport.verifiedFacts.size} fact(s), ${localReport.hypotheses.size} hypothesis(es)"
            )
        )

        val keyPoints = buildList {
            liveFacts.forEach { add(it) }
            if (isEmpty()) {
                localReport.verifiedFacts.take(5).forEach { f ->
                    val src = f.citations.firstOrNull()?.let { " (${it.sourceTitle})" }.orEmpty()
                    add("${f.claimText}$src")
                }
                localReport.hypotheses.take(3).forEach { h ->
                    add("Working hypothesis: ${h.claimText}")
                }
            }
        }

        val usedMethod = when {
            liveFacts.isNotEmpty() && wantsDoc -> IntegrationMethod.DIRECT_API
            liveFacts.isNotEmpty() -> IntegrationMethod.DIRECT_API
            keyPoints.isNotEmpty() -> IntegrationMethod.ANDROID_SYSTEM_CAPABILITY
            else -> null
        }

        if (!wantsDoc && keyPoints.isEmpty()) {
            val offlineNote = if (!devicePort.isNetworkConnected()) {
                "You're offline right now and I have no saved notes on \"$topic\" yet. Reconnect or save study material first so I can research it properly."
            } else {
                "I couldn't reach live sources for \"$topic\" and have no stored notes on it yet."
            }
            return PluginExecutionOutcome(
                handled = true,
                success = false,
                userReply = offlineNote,
                categoryTag = "Research",
                blockedReason = "No live or local sources available for $topic",
                trace = IntegrationExecutionTrace(pluginId, version, candidates, attempts, null, true)
            )
        }

        val organizedBody = buildString {
            append("Topic: $topic\n")
            append("Generated from: ")
            append(
                when {
                    liveCitations.isNotEmpty() -> "${liveCitations.size} verified source(s)"
                    hasLocalFacts -> "local JARVIS Knowledge Vault"
                    else -> "research outline (pending live web verification)"
                }
            )
            append("\n\n")
            if (keyPoints.isNotEmpty()) {
                append("Key Findings:\n")
                keyPoints.take(6).forEachIndexed { i, pt -> append("${i + 1}. $pt\n") }
            } else {
                append("Current Status:\n")
                append("• No external sources were reachable offline for \"$topic\". Open items below need online verification once connected.\n")
            }
            if (localReport.uncertainties.isNotEmpty()) {
                append("\nOpen Questions & Verification Needs:\n")
                localReport.uncertainties.take(3).forEach { u -> append("• ${u.claimText}\n") }
            }
            if (liveCitations.isNotEmpty()) {
                append("\nSources:\n")
                liveCitations.distinctBy { it.sourceUriOrId }.forEach { c ->
                    append("• ${c.sourceTitle}: ${c.sourceUriOrId}\n")
                }
            }
        }.trim()

        if (wantsDoc) {
            val subtitle = if (liveCitations.isNotEmpty()) {
                "Verified Research Brief (${liveCitations.size} source(s))"
            } else {
                "Offline Research Brief (Pending live web verification)"
            }
            val artifact = creativeEngine.exportWrittenWork(
                title = topic.take(64),
                subtitle = subtitle,
                contentBody = organizedBody,
                format = format
            )
            val shareUri = fileEngine?.getShareableFileUri(artifact.filePath)?.toString().orEmpty()
            vaultRepository?.addCreation(artifact.title, artifact.format.label, artifact.filePath)
            vaultRepository?.logTimeline("Research Document", "Research", "${artifact.title} -> ${artifact.filePath}")

            val reply = if (keyPoints.isNotEmpty()) {
                "I researched $topic and saved your ${artifact.format.label} document (${File(artifact.filePath).name}). Main finding: ${keyPoints.first().take(160)}"
            } else {
                "Saved a ${artifact.format.label} research brief for $topic (${File(artifact.filePath).name}). No live sources were reachable offline, so add internet access when you want verified web citations included."
            }

            return PluginExecutionOutcome(
                handled = true,
                success = true,
                userReply = reply,
                categoryTag = "Research & Document",
                artifacts = mapOf(
                    "RESEARCH_SUMMARY" to organizedBody,
                    "DOCUMENT_PATH" to artifact.filePath,
                    "DOCUMENT_TITLE" to artifact.title,
                    "FORMAT" to artifact.format.name,
                    "SHARE_URI" to shareUri,
                    "CITATIONS_COUNT" to liveCitations.size.toString()
                ),
                trace = IntegrationExecutionTrace(
                    pluginId,
                    version,
                    candidates,
                    attempts,
                    usedMethod ?: IntegrationMethod.ANDROID_SYSTEM_CAPABILITY,
                    fallbackTriggered = liveFacts.isEmpty()
                )
            )
        }

        val summaryReply = buildString {
            append("Here's what I found on $topic: ")
            append(keyPoints.take(2).joinToString(" ") { it.take(180) })
            if (liveCitations.isNotEmpty()) {
                append(" (Sources: ${liveCitations.distinctBy { it.sourceTitle }.take(2).joinToString { it.sourceTitle }})")
            }
        }.trim()

        return PluginExecutionOutcome(
            handled = true,
            success = true,
            userReply = summaryReply,
            categoryTag = "Research",
            artifacts = mapOf(
                "RESEARCH_SUMMARY" to organizedBody,
                "DOCUMENT_TITLE" to topic,
                "CITATIONS_COUNT" to liveCitations.size.toString()
            ),
            trace = IntegrationExecutionTrace(pluginId, version, candidates, attempts, usedMethod, liveFacts.isEmpty())
        )
    }

    private fun extractTopic(normalized: String): String {
        return normalized
            .replace(
                Regex("^(?:please\\s+|jarvis[,\\s]*)?(?:research(?:\\s+(?:about|on))?|investigate)\\s+", RegexOption.IGNORE_CASE),
                ""
            )
            .replace(
                Regex("\\s+(?:and\\s+(?:create|make|write|generate|save|export)\\s+(?:an?\\s+)?(?:pdf|document|report|summary|markdown|html|notes?).*)$", RegexOption.IGNORE_CASE),
                ""
            )
            .replace(
                Regex("^(?:create|make|write|generate)\\s+(?:an?\\s+)?(?:pdf|document|report|markdown|html)(?:\\s+(?:on|about|for))?\\s+", RegexOption.IGNORE_CASE),
                ""
            )
            .trim()
    }

    private fun detectExportFormat(request: PluginRequest): CreativeExportFormat {
        val hint = (request.sharedArtifacts["EXPORT_FORMAT"] ?: request.lowerText).lowercase(Locale.ROOT)
        return when {
            hint.contains("markdown") || hint.contains(".md") -> CreativeExportFormat.MARKDOWN
            hint.contains("html") || hint.contains("webpage") -> CreativeExportFormat.HTML
            hint.contains("txt") || hint.contains("plain text") -> CreativeExportFormat.TEXT
            else -> CreativeExportFormat.PDF
        }
    }
}

/**
 * Unified Files, Downloads & PDF Discovery + Summarization Plugin:
 * Method A: Future Workspace Drive Adapter (drive.readonly when authorized)
 * Method C: DownloadAndFileEngine (jarvis_pdfs, jarvis_creations, exports, SAF trees, MediaStore.Downloads, DownloadManager) + JarvisPdfManager
 */
class FilesAndDocumentsPlugin(
    private val context: Context,
    private val fileEngine: DownloadAndFileEngine,
    private val vaultRepository: JarvisVaultRepository?,
    private val googleServicesBridge: GoogleServicesBridge?
) : JarvisPlugin {

    override val pluginId: String = "plugin_files_documents"
    override val displayName: String = "Files & PDF Intelligence"
    override val version: Int = 1
    override val domain: PluginDomain = PluginDomain.FILES_DOCUMENTS
    override val capabilityKeys: Set<String> = setOf("files.find", "files.read_summarize", "files.share")
    override val supportedMethods: Set<IntegrationMethod> = setOf(
        IntegrationMethod.DIRECT_API,
        IntegrationMethod.ANDROID_SYSTEM_CAPABILITY
    )

    override fun matchScore(request: PluginRequest): Int {
        val l = request.lowerText
        val hasFileWord = l.contains("pdf") || l.contains("file") || l.contains("document") || l.contains("download")
        if (!hasFileWord) return 0
        if (l.contains("generate assignment") || l.contains("create a pdf") || l.contains("create pdf") ||
            l.contains("research ") || l.contains("authorized folder") || l.contains("saf folder")
        ) {
            return 0
        }
        val wantsFindOrSummarizeOrShare = l.contains("find") || l.contains("latest") || l.contains("newest") ||
            l.contains("summarize") || l.contains("summary") || l.contains("read ") || l.contains("share ")
        return if (wantsFindOrSummarizeOrShare) 89 else 0
    }

    override fun evaluateMethodCandidates(request: PluginRequest): List<IntegrationCandidate> {
        val driveAuth = googleServicesBridge?.workspaceAdapter?.isAuthorizedFor("drive.readonly") == true
        val localCount = fileEngine.scanAllPermittedFiles().size + (vaultRepository?.pdfs?.value?.size ?: 0)
        return listOf(
            IntegrationCandidate(
                method = IntegrationMethod.DIRECT_API,
                label = "Google Drive Cloud API",
                isAvailable = driveAuth,
                missingRequirement = if (driveAuth) null else "Requires Google Drive OAuth scope",
                reliabilityScore = if (driveAuth) 95 else 0
            ),
            IntegrationCandidate(
                method = IntegrationMethod.ANDROID_SYSTEM_CAPABILITY,
                label = "Scoped Files, PDF Vault & SAF",
                isAvailable = true,
                reliabilityScore = if (localCount > 0) 92 else 75
            )
        )
    }

    override fun executeSync(request: PluginRequest): PluginExecutionOutcome {
        val candidates = evaluateMethodCandidates(request)
        val attempts = mutableListOf<PluginMethodAttempt>()
        val queryHint = extractFileQuery(request.normalizedText)
        val pdfOnly = request.lowerText.contains("pdf")

        // 1. Check indexed Vault PDFs + scanned files
        val vaultPdfs = vaultRepository?.pdfs?.value.orEmpty()
        val scanned = fileEngine.scanAllPermittedFiles()

        val matchedPdfVault = if (queryHint.isNotBlank()) {
            vaultPdfs.firstOrNull {
                it.title.contains(queryHint, ignoreCase = true) || it.subject.contains(queryHint, ignoreCase = true)
            }
        } else {
            vaultPdfs.firstOrNull()
        }

        val matchedScanned = scanned.filter { rec ->
            val typeOk = !pdfOnly || rec.name.endsWith(".pdf", true) || rec.mimeType.contains("pdf", true)
            val queryOk = queryHint.isBlank() || rec.name.contains(queryHint, ignoreCase = true) ||
                rec.suggestedFolder.contains(queryHint, ignoreCase = true)
            typeOk && queryOk
        }.firstOrNull()

        if (matchedPdfVault == null && matchedScanned == null) {
            attempts.add(PluginMethodAttempt(IntegrationMethod.ANDROID_SYSTEM_CAPABILITY, "File & PDF Index", false, "No matching file found"))
            val msg = if (queryHint.isNotBlank()) {
                "I couldn't find any file matching \"$queryHint\" in your vault, downloads, or authorized folders."
            } else {
                "No PDFs or documents were found in your vault, downloads, or authorized folders yet."
            }
            return PluginExecutionOutcome(
                handled = true,
                success = false,
                userReply = msg,
                categoryTag = "Files",
                blockedReason = "No matching file",
                trace = IntegrationExecutionTrace(pluginId, version, candidates, attempts, null, false)
            )
        }

        val fileName = matchedScanned?.name ?: "${matchedPdfVault!!.title}.pdf"
        val pathOrUri = matchedScanned?.pathOrUri ?: matchedPdfVault!!.filePath
        val shareUri = fileEngine.getShareableFileUri(pathOrUri)?.toString().orEmpty()

        // Extract readable text carefully from permitted local file, Vault summary, or SAF URI
        val extractedText = resolveReadableText(pathOrUri, matchedPdfVault)
        val wantsSummarize = request.lowerText.contains("summar") || request.lowerText.contains("read ") || request.lowerText.contains("what is in")
        val wantsShare = request.lowerText.contains("share")

        attempts.add(PluginMethodAttempt(IntegrationMethod.ANDROID_SYSTEM_CAPABILITY, "Scoped File Reader", true, fileName))

        val reply = when {
            wantsSummarize && extractedText.isNotBlank() -> {
                val preview = summarizeDocumentText(extractedText)
                "Found $fileName. Here's a quick summary: $preview"
            }
            wantsSummarize -> {
                "Found $fileName, but it doesn't contain readable text I can access directly (it may be scanned or external — authorize it via Document Picker if stored outside Downloads)."
            }
            wantsShare && shareUri.isNotBlank() -> {
                "Found $fileName and prepared it for sharing ($shareUri)."
            }
            extractedText.isNotBlank() -> {
                "Found $fileName (${DownloadAndFileEngine.formatBytes(matchedScanned?.sizeBytes ?: File(pathOrUri).length())}). Preview: ${extractedText.take(150).replace("\n", " ")}"
            }
            else -> {
                "Found $fileName in ${matchedScanned?.sourceScope ?: "PDF Vault"}."
            }
        }

        return PluginExecutionOutcome(
            handled = true,
            success = true,
            userReply = reply,
            categoryTag = "Files",
            artifacts = mapOf(
                "FILE_NAME" to fileName,
                "FILE_PATH" to pathOrUri,
                "SHARE_URI" to shareUri,
                "FILE_SUMMARY" to extractedText.take(600)
            ),
            trace = IntegrationExecutionTrace(pluginId, version, candidates, attempts, IntegrationMethod.ANDROID_SYSTEM_CAPABILITY, false)
        )
    }

    private fun resolveReadableText(
        pathOrUri: String,
        vaultItem: com.example.model.PdfVaultItem?
    ): String {
        if (pathOrUri.startsWith("content://", ignoreCase = true)) {
            val safText = fileEngine.readSafDocumentText(Uri.parse(pathOrUri), maxChars = 4000)
            if (!safText.isNullOrBlank() && !safText.startsWith("%PDF-")) return safText
        }
        val file = File(pathOrUri)
        if (file.exists() && file.isFile) {
            if (file.name.endsWith(".pdf", true)) {
                val extracted = JarvisPdfManager(context).extractFullPdfContent(file.absolutePath, maxChars = 4000)
                if (extracted.isNotBlank()) return extracted
            } else if (file.name.endsWith(".txt", true) || file.name.endsWith(".md", true) || file.name.endsWith(".html", true)) {
                return runCatching { file.readText().take(4000) }.getOrDefault("")
            }
        }
        return vaultItem?.extractedContent?.takeIf { it.isNotBlank() }
            ?: vaultItem?.summaryText?.takeIf { it.isNotBlank() }
            ?: ""
    }

    private fun extractFileQuery(normalized: String): String {
        val m = Regex("(?:named|called|matching|about|for)\\s+\"?([A-Za-z0-9 ._\\-]{2,45})\"?", RegexOption.IGNORE_CASE).find(normalized)
        val raw = m?.groupValues?.getOrNull(1).orEmpty()
        return raw.replace(Regex("\\s+(?:and\\s+(?:summar|read|share|open).*)$", RegexOption.IGNORE_CASE), "").trim()
    }

    private fun summarizeDocumentText(text: String): String {
        val clean = text.replace(Regex("\\[Page \\d+\\]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (clean.length <= 260) clean else clean.take(260).trimEnd() + "..."
    }
}

/**
 * Thin Plugin wrapper registering App Discovery & Usage Analytics inside JarvisPluginManager
 * while delegating directly to UniversalAppInteractionEngine & AndroidAppCapabilityRegistry (zero duplication).
 */
class AppDiscoveryAndUsagePlugin(
    private val appRegistry: AndroidAppCapabilityRegistry,
    private val universalInteractionEngine: UniversalAppInteractionEngine
) : JarvisPlugin {

    override val pluginId: String = "plugin_app_discovery_usage"
    override val displayName: String = "Dynamic App Discovery & Usage"
    override val version: Int = 1
    override val domain: PluginDomain = PluginDomain.APP_DISCOVERY
    override val capabilityKeys: Set<String> = setOf("apps.discover", "apps.usage_stats", "apps.cross_search")
    override val supportedMethods: Set<IntegrationMethod> = setOf(
        IntegrationMethod.ANDROID_APP_INTERACTION,
        IntegrationMethod.ANDROID_SYSTEM_CAPABILITY
    )

    override fun matchScore(request: PluginRequest): Int {
        val l = request.lowerText
        return if (l.contains("what apps") || l.contains("which apps") || l.contains("installed apps") ||
            l.contains("list my apps") || l.contains("app usage") || l.contains("screen time") ||
            l.contains("scan my apps") || l.contains("refresh app registry")
        ) 85 else 0
    }

    override fun evaluateMethodCandidates(request: PluginRequest): List<IntegrationCandidate> {
        val count = appRegistry.getCurrentProfiles(ensureLoaded = false).size
        return listOf(
            IntegrationCandidate(
                method = IntegrationMethod.ANDROID_SYSTEM_CAPABILITY,
                label = "PackageManager Capability Registry",
                isAvailable = true,
                reliabilityScore = if (count > 0) 96 else 80
            )
        )
    }

    override fun executeSync(request: PluginRequest): PluginExecutionOutcome {
        val outcome = universalInteractionEngine.tryHandleCommand(request.rawInput)
        if (outcome is OrchestratorOutcome.ExecutedReply) {
            val ok = outcome.results.all { it.success }
            return PluginExecutionOutcome(
                handled = true,
                success = ok,
                userReply = outcome.replyText,
                actionResults = outcome.results,
                categoryTag = outcome.categoryTag
            )
        }
        return PluginExecutionOutcome(handled = false, success = false, userReply = "")
    }
}
