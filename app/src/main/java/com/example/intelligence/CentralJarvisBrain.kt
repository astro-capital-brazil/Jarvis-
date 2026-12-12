package com.example.intelligence

import android.content.Context
import com.example.data.JarvisMathEngine
import com.example.data.JarvisMemoryManager
import com.example.data.JarvisVaultRepository
import com.example.model.ChatMessageRecord
import com.example.model.JarvisMemoryItem
import com.example.model.JarvisMode
import com.example.model.MemoryCategory
import com.example.model.MessageSender
import com.example.model.PdfVaultItem
import com.example.model.StudyMessage
import com.example.model.TaskItem
import com.example.model.TimetableEntry
import com.example.model.UserProfileMemory
import java.util.Locale

/**
 * Unified Brain Context passed into single reasoning and execution pipeline.
 */
data class UnifiedBrainContext(
    val surface: IntelligenceSurface,
    val rawInput: String,
    val preferredAddress: String,
    val relevantMemories: List<JarvisMemoryItem>,
    val userProfile: UserProfileMemory,
    val activeTasks: List<TaskItem>,
    val timetable: List<TimetableEntry>,
    val pdfs: List<PdfVaultItem>,
    val analysis: SharedTurnAnalysis,
    val adaptation: InteractionAdaptation,
    val isOnline: Boolean,
    val offlineForced: Boolean,
    val supabaseConfigured: Boolean,
    val combinedPromptAddendum: String,
    val knowledgeAddendum: String = ""
)

/**
 * Outcome of a local turn processed by Central Jarvis Brain.
 */
data class CentralBrainReply(
    val replyText: String,
    val outcomeStatus: String = "SUCCESS",
    val suggestedMode: JarvisMode = JarvisMode.NORMAL,
    val vocalDeliveryMode: SpeechProsodyPlanner.VocalDeliveryMode = SpeechProsodyPlanner.VocalDeliveryMode.BALANCED,
    val actionPlanned: String? = null,
    val followUpSuggestions: List<String> = emptyList(),
    val turnSuccess: Boolean = true
)

data class BrainstormIdeaResult(
    val topic: String,
    val domain: String,
    val verifiedGrounds: List<KnowledgeEntry>,
    val hypotheses: List<String>,
    val criticalConsiderations: List<String>,
    val knowledgeGaps: List<String>,
    val nextVerificationSteps: List<String>
) {
    fun formatMarkdown(preferredAddress: String = "Sir"): String = buildString {
        append("**Ideas & Knowledge Synthesis ($domain): $topic**\n\n")
        if (verifiedGrounds.isNotEmpty()) {
            append("**1. Verified Grounding (${verifiedGrounds.size} stored source(s))**\n")
            verifiedGrounds.take(4).forEach { entry ->
                val src = entry.citations.firstOrNull()?.sourceTitle ?: "Working Note"
                append("• [Verified] ${entry.claimText.take(180)} (Source: $src)\n")
            }
            append("\n")
        }
        append("**2. Candidate Ideas & Hypotheses**\n")
        hypotheses.forEachIndexed { idx, h ->
            append("${idx + 1}. [Hypothesis] $h\n")
        }
        append("\n**3. Critical Perspectives & Trade-offs**\n")
        criticalConsiderations.forEach { append("• $it\n") }
        append("\n**4. Uncertainties & Knowledge Gaps**\n")
        knowledgeGaps.forEach { append("• [Open Question] $it\n") }
        append("\n**5. Practical Next Step ($preferredAddress)**\n")
        nextVerificationSteps.forEach { append("• $it\n") }
    }.trim()
}

data class CrossDomainConnection(
    val topicA: String,
    val topicB: String,
    val sharedPrinciples: List<String>,
    val contrasts: List<String>,
    val combinedOpportunity: String
)

/**
 * Ideas & Knowledge Intelligence Engine embedded directly in CentralJarvisBrain.
 */
class IdeasAndKnowledgeEngine(
    private val context: Context,
    private val researchEngine: ResearchAndKnowledgeEngine = ResearchAndKnowledgeEngine(context),
    private val memoryManager: JarvisMemoryManager = JarvisMemoryManager.getInstance(context)
) {
    fun isIdeaOrKnowledgeSynthesisRequest(rawInput: String): Boolean {
        val lower = SharedIntelligenceCore.stripWakePrefix(rawInput).lowercase(Locale.ROOT).trim()
        if (lower.isBlank()) return false
        return lower.startsWith("brainstorm ") ||
            lower.startsWith("give me ideas") ||
            lower.startsWith("generate ideas") ||
            lower.contains("brainstorm ideas") ||
            lower.contains("connect these ideas") ||
            lower.contains("knowledge gap") ||
            lower.contains("test this hypothesis") ||
            lower.contains("critical analysis of ") ||
            lower.contains("pros and cons of ") ||
            lower.contains("what ideas do you have")
    }

    fun brainstormAndAnalyze(
        rawQuery: String,
        domainHint: String = "Multi-Domain Thinking",
        recentTopics: List<String> = emptyList()
    ): BrainstormIdeaResult {
        val topic = extractCleanTopic(rawQuery)
        val relatedKnowledge = researchEngine.searchKnowledge(topic).take(6)
        val verifiedFacts = relatedKnowledge.filter { it.classification == EpistemicClassification.FACT }
        val storedHypotheses = relatedKnowledge.filter { it.classification == EpistemicClassification.HYPOTHESIS }
        val storedGaps = relatedKnowledge.filter { it.classification == EpistemicClassification.UNCERTAINTY }
        val relatedMemories = memoryManager.retrieveRelevantMemories(topic, maxItems = 4)

        val inferredDomain = when {
            domainHint != "Multi-Domain Thinking" -> domainHint
            relatedKnowledge.isNotEmpty() -> relatedKnowledge.first().domainSubject
            Regex("\\b(code|app|api|android|python|kotlin|security|database)\\b", RegexOption.IGNORE_CASE).containsMatchIn(topic) -> "Software & Engineering"
            Regex("\\b(thermo|fluid|stress|strain|circuit|math|physics|exam|course)\\b", RegexOption.IGNORE_CASE).containsMatchIn(topic) -> "Engineering & Science"
            Regex("\\b(business|startup|product|budget|market|finance)\\b", RegexOption.IGNORE_CASE).containsMatchIn(topic) -> "Strategy & Ventures"
            else -> "Ideas & Knowledge"
        }

        val hypotheses = mutableListOf<String>()
        storedHypotheses.take(2).forEach { hypotheses.add(it.claimText.take(180)) }

        hypotheses.add("Core Problem-First Approach: Define the smallest concrete failure or bottleneck in \"$topic\", then design one measurable test before scaling complexity.")
        if (relatedMemories.isNotEmpty()) {
            val memFocus = relatedMemories.first()
            hypotheses.add("Personal Context Alignment: Connect \"$topic\" directly with your active focus (${memFocus.key}: ${memFocus.content.take(90)}) so effort stays compounding.")
        }
        if (recentTopics.isNotEmpty()) {
            hypotheses.add("Cross-Pollination Angle: Combine mechanisms from \"${recentTopics.last().take(60)}\" with \"$topic\" to test unconventional efficiency gains.")
        }
        hypotheses.add("Minimal Prototype Path: Build an isolated, reversible test or checklist for \"$topic\" inside LAB/TEST before committing external resources.")

        val criticalConsiderations = listOf(
            "Verify key assumptions against primary evidence rather than intuition alone.",
            "Identify single points of failure, hidden costs, and maintenance burden before committing.",
            "Compare reversible fast experiments vs hard-to-reverse architectural bets."
        )

        val gaps = mutableListOf<String>()
        storedGaps.take(3).forEach { gaps.add(it.claimText.take(180)) }
        if (verifiedFacts.isEmpty()) {
            gaps.add("No primary cited documents stored locally for \"$topic\" yet — attach a PDF, cite an official spec, or run verified online research.")
        } else {
            gaps.add("Check whether conditions in the stored sources still hold under your target constraints.")
        }

        val nextSteps = listOf(
            "Pick one hypothesis above and state the clearest pass/fail check.",
            "Ask me to save the chosen insight as a Working Hypothesis or Verified Note once tested."
        )

        researchEngine.ingestKnowledge(
            domainSubject = inferredDomain,
            topic = topic.take(90),
            claimText = "Brainstorm session initiated on \"$topic\": ${hypotheses.first()}",
            classification = EpistemicClassification.HYPOTHESIS,
            citations = emptyList(),
            tags = listOf("brainstorm", inferredDomain.lowercase(Locale.ROOT)),
            confidencePercent = 55
        )

        return BrainstormIdeaResult(
            topic = topic,
            domain = inferredDomain,
            verifiedGrounds = verifiedFacts,
            hypotheses = hypotheses.distinct(),
            criticalConsiderations = criticalConsiderations,
            knowledgeGaps = gaps.distinct(),
            nextVerificationSteps = nextSteps
        )
    }

    fun connectCrossDomainConcepts(conceptA: String, conceptB: String): CrossDomainConnection {
        val aMatches = researchEngine.searchKnowledge(conceptA)
        val bMatches = researchEngine.searchKnowledge(conceptB)
        val principles = mutableListOf(
            "Boundary & Constraint Analysis: Both \"$conceptA\" and \"$conceptB\" behave predictably when inputs, conservation/state limits, and feedback loops are explicit.",
            "Decomposition & Interface Clarity: Breaking each into measurable modules reveals where tools or models transfer cleanly."
        )
        if (aMatches.isNotEmpty() || bMatches.isNotEmpty()) {
            principles.add("Vault Knowledge Overlap: ${aMatches.size} entry/entries for $conceptA and ${bMatches.size} entry/entries for $conceptB available for synthesis.")
        }
        val contrasts = listOf(
            "Validation Standard: Check whether \"$conceptA\" requires deterministic math/code verification while \"$conceptB\" relies on empirical/statistical trade-offs.",
            "Failure Mode: Distinguish silent logic drift from hard constraint violations."
        )
        val combined = "Synthesis Hypothesis: Apply structured evaluation from $conceptA to guide rapid iteration and verification in $conceptB."
        return CrossDomainConnection(
            topicA = conceptA.trim(),
            topicB = conceptB.trim(),
            sharedPrinciples = principles,
            contrasts = contrasts,
            combinedOpportunity = combined
        )
    }

    fun recordDiscussionInsight(
        domain: String,
        topic: String,
        insight: String,
        citationTitle: String? = null,
        citationUri: String? = null
    ): KnowledgeEntry {
        val citations = if (!citationTitle.isNullOrBlank()) {
            listOf(
                KnowledgeCitation(
                    sourceTitle = citationTitle,
                    sourceUriOrId = citationUri.orEmpty(),
                    authority = SourceAuthorityTier.PRIMARY_DOCUMENT
                )
            )
        } else {
            emptyList()
        }
        val cls = if (citations.isNotEmpty()) EpistemicClassification.FACT else EpistemicClassification.HYPOTHESIS
        return researchEngine.ingestKnowledge(
            domainSubject = domain.ifBlank { "Knowledge Synthesis" },
            topic = topic.ifBlank { "Discussion Insight" },
            claimText = insight,
            classification = cls,
            citations = citations,
            tags = listOf("central_brain", "discussion")
        )
    }

    fun buildPromptKnowledgeAddendum(query: String, memories: List<JarvisMemoryItem>): String {
        val matches = researchEngine.searchKnowledge(query).take(4)
        if (matches.isEmpty() && memories.isEmpty()) return ""
        return buildString {
            if (matches.isNotEmpty()) {
                append("[KNOWLEDGE & EPISTEMIC GROUNDING]\n")
                matches.forEach { m ->
                    val tag = m.classification.label.uppercase(Locale.ROOT)
                    val src = m.citations.firstOrNull()?.sourceTitle?.let { " (Source: $it)" } ?: " (Uncited working note)"
                    append("• [$tag] ${m.topic}: ${m.claimText.take(150)}$src\n")
                }
            }
        }.trim()
    }

    private fun extractCleanTopic(raw: String): String {
        return SharedIntelligenceCore.stripWakePrefix(raw)
            .replace(
                Regex("^(?:please\\s+)?(?:brainstorm(?:\\s+ideas)?|give\\s+me\\s+ideas|generate\\s+ideas|critical\\s+analysis|pros\\s+and\\s+cons|connect\\s+these\\s+ideas)\\s*(?:on|about|for|of)?\\s*", RegexOption.IGNORE_CASE),
                ""
            )
            .trim()
            .ifBlank { "General Innovation" }
    }
}

/**
 * Unified Central Intelligence Brain of JARVIS.
 */
class CentralJarvisBrain private constructor(val context: Context) {

    val memoryManager: JarvisMemoryManager = JarvisMemoryManager.getInstance(context)
    val ideasEngine: IdeasAndKnowledgeEngine = IdeasAndKnowledgeEngine(context, memoryManager = memoryManager)
    val vaultRepository: JarvisVaultRepository = JarvisVaultRepository.getInstance(context)
    val internalBrainManager: JarvisInternalBrainManager = JarvisInternalBrainManager.getInstance(context)
    val taskManager: JarvisTaskManager = JarvisTaskManager(context)
    val temporalMemoryStore: TemporalSurfaceMemoryStore = TemporalSurfaceMemoryStore.getInstance(context)
    val capabilityRegistry: CapabilityRegistryEngine = CapabilityRegistryEngine()
    val softwareDevEngine: SoftwareDevEngine = SoftwareDevEngine(context)
    val agentFactoryEngine: AgentFactoryEngine = AgentFactoryEngine(context)
    val selfEvolutionEngine: SelfEvolutionEngine = SelfEvolutionEngine(context, capabilityRegistry, softwareDevEngine)
    val securityAgent: SecurityAgent = SecurityAgent(context)

    @Volatile
    private var cachedPreferredAddress: String? = null

    @Volatile
    private var pendingProposal: PendingPermissionProposal? = null

    fun getPendingProposal(): PendingPermissionProposal? = pendingProposal

    fun clearPendingProposal() {
        pendingProposal = null
    }

    fun prepareUnifiedContext(
        surface: IntelligenceSurface,
        rawInput: String,
        sessionTurns: List<Any> = emptyList(),
        currentMode: JarvisMode = JarvisMode.NORMAL,
        isOnline: Boolean = true,
        offlineForced: Boolean = false,
        supabaseConfigured: Boolean = false,
        attachedPdf: PdfVaultItem? = null,
        tasks: List<TaskItem>? = null,
        timetableOverride: List<TimetableEntry>? = null,
        pdfsOverride: List<PdfVaultItem>? = null,
        isFocusOrQuietActive: Boolean = false,
        focusLabel: String? = null,
        skipAutoCorrectionSave: Boolean = false
    ): UnifiedBrainContext {
        detectAndCachePreferredAddress(rawInput)
        val resolvedAddress = getPreferredAddress()

        val typedTurns: List<SharedConversationTurn> = sessionTurns.mapNotNull { item ->
            when (item) {
                is SharedConversationTurn -> item
                is ChatMessageRecord -> SharedConversationTurn(isUser = item.sender == MessageSender.USER.name, text = item.text)
                is StudyMessage -> SharedConversationTurn(isUser = item.isFromUser, text = item.text)
                else -> null
            }
        }

        val effectiveAttachedPdf = attachedPdf ?: pdfsOverride?.firstOrNull()

        val analysis = SharedIntelligenceCore.analyzeTurn(
            surface = surface,
            rawInput = rawInput,
            sessionTurns = typedTurns,
            memoryManager = memoryManager,
            attachedPdf = effectiveAttachedPdf,
            pdfs = pdfsOverride.orEmpty(),
            currentMode = currentMode,
            isOnline = isOnline,
            offlineForced = offlineForced,
            supabaseConfigured = supabaseConfigured,
            skipAutoCorrectionSave = skipAutoCorrectionSave
        )

        val adaptation = AdaptiveInteractionEngine.evaluateInteractionContext(
            userText = rawInput,
            isFocusOrQuietActive = isFocusOrQuietActive,
            focusLabel = focusLabel,
            recentMessages = emptyList()
        )

        val memories = memoryManager.retrieveRelevantMemories(rawInput, maxItems = 6)
        val profile = UserProfileMemory(userName = resolvedAddress)
        val activeTasks = tasks ?: taskManager.getIncompleteTasks().map {
            TaskItem(id = it.id, title = it.title, completed = false)
        }
        val timetable = timetableOverride ?: vaultRepository.getCachedTimetableSnapshot()
        val pdfs = pdfsOverride ?: vaultRepository.pdfs.value

        val knowledgeAddendum = ideasEngine.buildPromptKnowledgeAddendum(rawInput, memories)
        val memoryPromptSummary = memoryManager.formatMemoriesForPrompt(memories)
        val recentTemporal = temporalMemoryStore.recallMatching(rawInput, limit = 4)
        val temporalPromptBlock = if (recentTemporal.isNotEmpty()) {
            "[CROSS-SURFACE TIMELINE MEMORY (Chat, Study, Voice, Media)]:\n" +
                recentTemporal.joinToString("\n") {
                    val mTag = it.mediaLabel?.let { m -> " [Media: $m]" }.orEmpty()
                    "- ${it.formattedTimestamp()} (${it.surface}$mTag): ${it.topic} -> ${it.summary.take(120)}"
                }
        } else ""

        val combinedAddendum = buildString {
            if (analysis.promptAddendum.isNotBlank()) append(analysis.promptAddendum).append("\n\n")
            if (adaptation.promptDirective.isNotBlank()) append(adaptation.promptDirective).append("\n\n")
            if (knowledgeAddendum.isNotBlank()) append(knowledgeAddendum).append("\n\n")
            if (memoryPromptSummary.isNotBlank()) append(memoryPromptSummary).append("\n\n")
            if (temporalPromptBlock.isNotBlank()) append(temporalPromptBlock).append("\n\n")
        }.trim()

        return UnifiedBrainContext(
            surface = surface,
            rawInput = rawInput,
            preferredAddress = resolvedAddress,
            relevantMemories = memories,
            userProfile = profile,
            activeTasks = activeTasks,
            timetable = timetable,
            pdfs = pdfs,
            analysis = analysis,
            adaptation = adaptation,
            isOnline = isOnline,
            offlineForced = offlineForced,
            supabaseConfigured = supabaseConfigured,
            combinedPromptAddendum = combinedAddendum,
            knowledgeAddendum = knowledgeAddendum
        )
    }

    fun processLocalUnifiedTurn(
        ctx: UnifiedBrainContext,
        sessionTurns: List<Any> = emptyList(),
        batteryPercent: Int = 100,
        weatherSummary: String? = null,
        voiceStyle: Any? = null
    ): CentralBrainReply {
        val lower = ctx.rawInput.lowercase(Locale.ROOT).trim()

        // 0. Check pending Permission-First Proposal confirmation ("yes" / "no" / "do it yourself")
        tryResolvePendingProposal(ctx.rawInput, ctx.preferredAddress)?.let { propReply ->
            return CentralBrainReply(
                replyText = propReply,
                outcomeStatus = "SUCCESS",
                suggestedMode = JarvisMode.TASK,
                vocalDeliveryMode = SpeechProsodyPlanner.VocalDeliveryMode.BALANCED,
                actionPlanned = "PERMISSION_PROPOSAL_RESOLVED"
            )
        }

        // 0b. Cross-Surface Temporal Context Recall (Chat / Study & Learn / Media / Dates & Times)
        temporalMemoryStore.buildCrossSurfaceRecallReply(ctx.rawInput, ctx.preferredAddress)?.let { recall ->
            return CentralBrainReply(
                replyText = recall,
                outcomeStatus = "SUCCESS",
                suggestedMode = JarvisMode.NORMAL,
                vocalDeliveryMode = SpeechProsodyPlanner.VocalDeliveryMode.BALANCED,
                actionPlanned = "CROSS_SURFACE_RECALL"
            )
        }

        // 0c. Self-Architecture Understanding, Upgrade Proposal & Permission-First Worker AI Request
        handleSelfArchitectureOrWorkerProposal(ctx.rawInput, ctx.preferredAddress)?.let { archReply ->
            return CentralBrainReply(
                replyText = archReply,
                outcomeStatus = "SUCCESS",
                suggestedMode = JarvisMode.TASK,
                vocalDeliveryMode = SpeechProsodyPlanner.VocalDeliveryMode.BALANCED,
                actionPlanned = "PROPOSAL_AWAITING_PERMISSION"
            )
        }

        if (lower.startsWith("forget ") || lower.startsWith("delete memory ") || lower.startsWith("remove memory ")) {
            val keyQuery = lower.removePrefix("forget ")
                .removePrefix("delete memory ")
                .removePrefix("remove memory ")
                .trim()
            val removed = deleteMatchingMemory(keyQuery)
            val reply = if (removed != null) {
                "Understood, ${ctx.preferredAddress}. I have removed \"${removed.key}\" from internal memory records."
            } else {
                "I searched my memory records, but found no saved entry matching \"$keyQuery\" to remove, ${ctx.preferredAddress}."
            }
            return CentralBrainReply(
                replyText = reply,
                outcomeStatus = "SUCCESS",
                suggestedMode = JarvisMode.NORMAL,
                vocalDeliveryMode = SpeechProsodyPlanner.VocalDeliveryMode.BALANCED
            )
        }

        if (ideasEngine.isIdeaOrKnowledgeSynthesisRequest(ctx.rawInput) || lower.contains("brainstorm")) {
            val brainstorm = ideasEngine.brainstormAndAnalyze(
                rawQuery = ctx.rawInput,
                domainHint = "Autonomous Brainstorming",
                recentTopics = ctx.relevantMemories.map { it.key }
            )
            val replyText = brainstorm.formatMarkdown(ctx.preferredAddress)
            return CentralBrainReply(
                replyText = replyText,
                outcomeStatus = "SUCCESS",
                suggestedMode = JarvisMode.STUDY,
                vocalDeliveryMode = SpeechProsodyPlanner.VocalDeliveryMode.BALANCED
            )
        }

        val connectMatch = Regex("(?:connect|synthesize)\\s+(?:ideas?\\s+(?:from|between)\\s+)?(.+?)\\s+(?:and|with)\\s+(.+)", RegexOption.IGNORE_CASE).find(lower)
        if (connectMatch != null) {
            val conceptA = connectMatch.groupValues[1].trim()
            val conceptB = connectMatch.groupValues[2].trim()
            val conn = ideasEngine.connectCrossDomainConcepts(conceptA, conceptB)
            val text = buildString {
                append("**Cross-Domain Synthesis: ${conn.topicA} & ${conn.topicB}**\n\n")
                append("**Shared Principles:**\n")
                conn.sharedPrinciples.forEach { append("• $it\n") }
                append("\n**Contrasting Angles:**\n")
                conn.contrasts.forEach { append("• $it\n") }
                append("\n**Combined Opportunity:**\n${conn.combinedOpportunity}")
            }
            return CentralBrainReply(
                replyText = text,
                outcomeStatus = "SUCCESS",
                suggestedMode = JarvisMode.STUDY,
                vocalDeliveryMode = SpeechProsodyPlanner.VocalDeliveryMode.BALANCED
            )
        }

        val mathResult = JarvisMathEngine.evaluateQuery(ctx.rawInput)
        if (mathResult != null) {
            return CentralBrainReply(
                replyText = "${ctx.preferredAddress}, the calculated result is: $mathResult",
                outcomeStatus = "SUCCESS",
                suggestedMode = JarvisMode.STUDY,
                vocalDeliveryMode = SpeechProsodyPlanner.VocalDeliveryMode.BALANCED
            )
        }

        if (ctx.analysis.intentKind == JarvisIntentKind.DIAGNOSTICS_OR_CAPABILITIES ||
            lower.contains("system status") || lower.contains("battery") || lower.contains("diagnostics")
        ) {
            val memoryCount = memoryManager.memories.value.size
            val taskCount = ctx.activeTasks.size
            val onlineStr = if (ctx.isOnline) "ONLINE" else "OFFLINE"
            val text = "${ctx.preferredAddress}, all core intelligence engines operational. Battery: $batteryPercent%. Network: $onlineStr. Active tasks: $taskCount. Indexed memories: $memoryCount."
            return CentralBrainReply(
                replyText = text,
                outcomeStatus = "SUCCESS",
                suggestedMode = JarvisMode.NORMAL,
                vocalDeliveryMode = if (ctx.adaptation.toneProfile == AdaptiveToneProfile.URGENT_SERIOUS) {
                    SpeechProsodyPlanner.VocalDeliveryMode.SERIOUS_URGENT
                } else {
                    SpeechProsodyPlanner.VocalDeliveryMode.BALANCED
                }
            )
        }

        val emojiAnalysis = EmojiUnderstandingEngine.analyzeEmojis(ctx.rawInput)
        if (emojiAnalysis.isEmojiOnly || (emojiAnalysis.hasEmojis && lower.split(Regex("\\s+")).size <= 4)) {
            val friendReaction = EmojiUnderstandingEngine.generateFriendEmojiReaction(emojiAnalysis.dominantEmotion, ctx.preferredAddress)
            return CentralBrainReply(
                replyText = friendReaction,
                outcomeStatus = "SUCCESS",
                suggestedMode = JarvisMode.JIST,
                vocalDeliveryMode = SpeechProsodyPlanner.VocalDeliveryMode.WARM_COUNSEL
            )
        }

        if (lower.contains("gist") || lower.contains("tell me a joke") || lower.contains("make me laugh") || lower.contains("bored")) {
            val gistText = listOf(
                "😂 Gist dey, ${ctx.preferredAddress}! You know life is too short to stress over every single thing. What's on your mind? Spill the tea, let's talk and laugh it out! 🍿🤣",
                "🤣 Always ready for good gist, ${ctx.preferredAddress}! I was just calculating how much coffee and engineering will power humanity this week. What's the latest update from your side? 🙌✨",
                "😂 Bro I'm right here! Let's take a quick breather and gist. What happened today? Don't leave out any details! 💀🤝"
            ).random()
            return CentralBrainReply(
                replyText = gistText,
                outcomeStatus = "SUCCESS",
                suggestedMode = JarvisMode.JIST,
                vocalDeliveryMode = SpeechProsodyPlanner.VocalDeliveryMode.WARM_COUNSEL
            )
        }

        if (ctx.analysis.isGreeting) {
            val greetings = listOf(
                "Hey ${ctx.preferredAddress}! Everything is running smooth and locked in. What are we tackling today? ⚡",
                "Good day, ${ctx.preferredAddress}! All systems, memory, and background intelligence are active. What's on your mind? 🚀",
                "Hey there, ${ctx.preferredAddress}! Standing by and ready for action. Where are we heading? 😄"
            )
            val text = greetings.random()
            return CentralBrainReply(
                replyText = text,
                outcomeStatus = "SUCCESS",
                suggestedMode = JarvisMode.JIST,
                vocalDeliveryMode = SpeechProsodyPlanner.VocalDeliveryMode.WARM_COUNSEL
            )
        }

        val relevantMemText = ctx.relevantMemories.take(3).joinToString("\n") { "• ${it.key}: ${it.content}" }
        val fallbackReply = if (relevantMemText.isNotBlank()) {
            "Here is what I have in your records, ${ctx.preferredAddress}:\n$relevantMemText\n\nWe're running local right now — if you'd like me to research further online, just let me know."
        } else {
            "Noted, ${ctx.preferredAddress}. I've got this processed locally under our current setup. Let me know if you want me to convert this into a task, study note, or explore deeper."
        }

        return CentralBrainReply(
            replyText = fallbackReply,
            outcomeStatus = "SUCCESS",
            suggestedMode = ctx.analysis.suggestedMode,
            vocalDeliveryMode = SpeechProsodyPlanner.evaluateDeliveryModeForContext(
                userInput = ctx.rawInput,
                replyText = fallbackReply,
                isFocusOrQuietActive = ctx.adaptation.toneProfile == AdaptiveToneProfile.URGENT_SERIOUS
            )
        )
    }

    fun formatActionOutcome(
        kind: com.example.viewmodel.JarvisActionKind,
        target: String = "",
        success: Boolean = true,
        detail: String? = null,
        preferredAddress: String = getPreferredAddress(),
        turnCount: Int = 0
    ): String {
        return com.example.viewmodel.JarvisPersonalityEngine.formatActionOutcome(
            kind = kind,
            target = target,
            success = success,
            detail = detail,
            preferredAddress = preferredAddress,
            turnCount = turnCount
        )
    }

    fun tryResolvePendingProposal(rawInput: String, preferredAddress: String = getPreferredAddress()): String? {
        val current = pendingProposal ?: return null
        val lower = SharedIntelligenceCore.stripWakePrefix(rawInput).lowercase(Locale.ROOT).trim()
        val approved = lower in setOf(
            "yes", "yeah", "yep", "ok", "okay", "sure", "go ahead", "do it",
            "do it yourself", "create it", "approve", "yes please", "proceed", "apply it"
        ) || lower.startsWith("yes,") || lower.startsWith("yes ") || lower.contains("go ahead") || lower.contains("do it yourself")

        val declined = lower in setOf(
            "no", "nope", "cancel", "stop", "don't", "do not", "i'll do it myself", "ill do it myself", "nevermind", "skip"
        ) || lower.startsWith("no,") || lower.startsWith("no ")

        if (!approved && !declined) return null
        pendingProposal = null

        if (declined) {
            return "Understood, $preferredAddress — I won't ${if (current.kind == PermissionProposalKind.WORKER_AI) "create that Worker Sub-AI" else "apply that upgrade"} automatically. Let me know whenever you want manual steps instead."
        }

        return when (current.kind) {
            PermissionProposalKind.WORKER_AI -> {
                val (created, msg) = agentFactoryEngine.createAgent(
                    name = current.workerName,
                    role = current.workerRole,
                    instructions = current.workerInstructions,
                    preferredBrain = BrainId.GROQ,
                    allowedTools = current.allowedTools,
                    memoryScope = "SCOPED_TASK",
                    permissionLevel = AutonomyLevel.LEVEL_2_ASSISTED,
                    securityAgent = securityAgent
                )
                if (created != null) {
                    "Permission granted, $preferredAddress! $msg It is now active and ready to assist automatically."
                } else {
                    "Permission noted, $preferredAddress, but Safety Guard flagged the worker config: $msg"
                }
            }
            PermissionProposalKind.SELF_UPGRADE, PermissionProposalKind.SANDBOX_CODE -> {
                val prop = selfEvolutionEngine.proposeUpgrade(
                    title = current.title,
                    targetComponent = current.targetComponent.ifBlank { "CentralJarvisBrain" },
                    changeSummary = current.changeSummary
                )
                val (_, applyMsg) = selfEvolutionEngine.applyProposalWithBackupAndVerification(
                    proposalId = prop.id,
                    explicitUserApproved = true
                )
                "Upgrade applied safely with backup verification, $preferredAddress: $applyMsg"
            }
        }
    }

    fun handleSelfArchitectureOrWorkerProposal(
        rawInput: String,
        preferredAddress: String = getPreferredAddress()
    ): String? {
        val lower = SharedIntelligenceCore.stripWakePrefix(rawInput).lowercase(Locale.ROOT).trim()

        val asksSelfStructure = lower.contains("your structure") ||
            lower.contains("your coding") ||
            lower.contains("your code base") ||
            lower.contains("your codebase") ||
            lower.contains("how are you built") ||
            lower.contains("your architecture") ||
            lower.contains("understand yourself")

        val asksSelfUpgrade = lower.contains("upgrade yourself") ||
            lower.contains("update yourself") ||
            lower.contains("check for updates to your") ||
            lower.contains("improve yourself") ||
            lower.contains("evolve yourself") ||
            (lower.contains("research") && lower.contains("upgrade") && (lower.contains("yourself") || lower.contains("jarvis")))

        val asksCreateWorker = lower.contains("create a worker") ||
            lower.contains("create small ai") ||
            lower.contains("create another ai") ||
            lower.contains("create a sub ai") ||
            lower.contains("make a helper ai") ||
            lower.contains("spawn an agent") ||
            lower.contains("delegate to a small ai")

        if (asksCreateWorker) {
            val domain = when {
                lower.contains("call") -> "Calls & Contacts" to listOf("CONTACTS", "CALL_LOG")
                lower.contains("translat") -> "Live Translation" to listOf("TRANSLATE", "ACCESSIBILITY_READ")
                lower.contains("study") || lower.contains("math") -> "Study & Assignment Tutor" to listOf("PDF_SEARCH", "STUDY_NOTES")
                lower.contains("code") || lower.contains("web") -> "Sandbox Developer" to listOf("SANDBOX_CODE", "SYNTAX_CHECK")
                else -> "Background Task Specialist" to listOf("RESEARCH", "MEMORY")
            }
            val workerName = "${domain.first} Worker AI"
            pendingProposal = PendingPermissionProposal(
                kind = PermissionProposalKind.WORKER_AI,
                title = "Create $workerName",
                workerName = workerName,
                workerRole = "${domain.first} Specialist",
                workerInstructions = "Assist JARVIS strictly within ${domain.first} tasks under user-approved guardrails.",
                allowedTools = domain.second
            )
            return "I can spin up a lightweight **$workerName** to handle ${domain.first} tasks smoothly in the background, $preferredAddress.\n\n" +
                "**Should I create and activate $workerName for you?** Reply **\"Yes, create it\"** to authorize me, or **\"No\"** if you prefer I handle everything directly."
        }

        if (asksSelfUpgrade) {
            val audit = JarvisSelfUnderstandingEngine.runSelfDiagnosticAudit(context)
            val missingNote = audit.repairActionsSuggested.take(2).joinToString("; ")
                .ifBlank { "Memory indexing, Worker AI orchestration, and Sandbox tooling" }
            pendingProposal = PendingPermissionProposal(
                kind = PermissionProposalKind.SELF_UPGRADE,
                title = "Self-Evolution Tuning Snapshot",
                targetComponent = "CentralJarvisBrain_Routing",
                changeSummary = "Tune background routing, cross-surface memory cadence, and health recovery ($missingNote)."
            )
            return "I inspected my internal modules and diagnostic health (**${audit.scorePercent}%**), $preferredAddress.\n\n" +
                "**Available Upgrade Path:** Tune internal routing & sandbox evolution snapshot ($missingNote).\n" +
                "• **Option A (Do it yourself):** Review Diagnostics & Permissions in Settings -> Grant any pending permissions (e.g., Device Admin / Accessibility).\n" +
                "• **Option B (Let me apply safely):** Reply **\"Yes, upgrade yourself\"** and I will back up state, apply the verified evolution snapshot, and keep rollback ready."
        }

        if (asksSelfStructure) {
            val map = selfEvolutionEngine.buildOperationalArchitectureMap(
                activeWorkflowsCount = WorkflowAutomationEngine.getInstance(context).workflows.value.size,
                dynamicAgentsCount = agentFactoryEngine.agents.value.size,
                offlineQueueCount = OfflineOperationQueue.getInstance(context).getPendingOperations().size,
                knowledgeEntriesCount = ResearchAndKnowledgeEngine(context).entries.value.size
            )
            val workersSummary = agentFactoryEngine.agents.value
                .filter { it.status == DynamicAgentStatus.ACTIVE }
                .joinToString(", ") { it.name }
                .ifBlank { "None spun up yet (I ask permission first)" }
            return "$map\n• **Active Worker Sub-AIs:** $workersSummary\n• **Memory Layers:** Short-term coreference + Long-term Vault (`JarvisMemoryManager`) + Cross-Surface Timeline (`TemporalSurfaceMemoryStore`)."
        }

        return null
    }

    fun delegateIfMatchingWorkerExists(domainHint: String, taskSummary: String): String? {
        val activeWorker = agentFactoryEngine.agents.value.firstOrNull {
            it.status == DynamicAgentStatus.ACTIVE && it.testPassed &&
                (it.role.contains(domainHint, ignoreCase = true) || it.name.contains(domainHint, ignoreCase = true))
        } ?: return null
        val (ok, msg) = agentFactoryEngine.delegateTaskToAgent(
            agentIdOrName = activeWorker.id,
            taskDescription = taskSummary,
            currentAutonomy = AutonomyLevel.LEVEL_2_ASSISTED
        )
        return if (ok) msg else null
    }

    fun recordTurnOutcome(
        queryOrPrompt: String,
        replyText: String,
        status: String = "SUCCESS",
        surface: IntelligenceSurface = IntelligenceSurface.MAIN_CHAT,
        userFeedback: String? = null,
        mediaLabel: String? = null,
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        detectAndCachePreferredAddress(queryOrPrompt)
        if (queryOrPrompt.isNotBlank() && status == "SUCCESS") {
            temporalMemoryStore.recordDiscussion(
                surface = surface.label,
                topic = queryOrPrompt.take(90),
                summary = replyText.take(280),
                mediaLabel = mediaLabel,
                timestampMillis = timestampMillis
            )
        }
        if (queryOrPrompt.length > 8 && status == "SUCCESS") {
            vaultRepository.logTimeline(
                topic = queryOrPrompt.take(50),
                category = "${surface.label} Turn",
                summary = replyText.take(240)
            )
        }
    }

    fun setPreferredAddress(address: String) {
        val clean = address.trim()
        if (clean.isNotBlank()) {
            cachedPreferredAddress = clean
            memoryManager.saveMemory(
                category = MemoryCategory.PERSONAL_CONTEXT,
                key = "Preferred Address",
                content = "The user prefers to be addressed as $clean."
            )
            vaultRepository.setPreferredAddress(clean)
        }
    }

    fun getPreferredAddress(): String {
        cachedPreferredAddress?.let { if (it.isNotBlank()) return it }

        val memMatch = memoryManager.memories.value.firstOrNull {
            it.key.equals("Preferred Address", ignoreCase = true) ||
                it.key.equals("preferred_name", ignoreCase = true)
        }
        if (memMatch != null && memMatch.content.isNotBlank()) {
            val extracted = Regex("addressed as ([A-Za-z0-9_-]+)", RegexOption.IGNORE_CASE)
                .find(memMatch.content)?.groupValues?.getOrNull(1) ?: memMatch.content
            val clean = extracted.trim()
            cachedPreferredAddress = clean
            return clean
        }

        val vaultAddress = vaultRepository.settings.value.preferredAddress.trim()
        if (vaultAddress.isNotBlank() && !vaultAddress.equals("User", ignoreCase = true)) {
            cachedPreferredAddress = vaultAddress
            return vaultAddress
        }

        return "Sir"
    }

    private fun detectAndCachePreferredAddress(input: String) {
        val match = Regex("\\b(?:call me|my name is|address me as)\\s+([A-Za-z0-9_-]+)", RegexOption.IGNORE_CASE).find(input)
        if (match != null) {
            val name = match.groupValues[1].trim()
            if (name.isNotBlank()) {
                setPreferredAddress(name)
            }
        }
    }

    private fun deleteMatchingMemory(queryKey: String): JarvisMemoryItem? {
        val target = memoryManager.memories.value.firstOrNull {
            it.key.equals(queryKey, ignoreCase = true) ||
                it.key.contains(queryKey, ignoreCase = true) ||
                it.content.contains(queryKey, ignoreCase = true)
        } ?: return null

        memoryManager.deleteMemory(target.id)
        return target
    }

    companion object {
        @Volatile
        private var instance: CentralJarvisBrain? = null

        fun getInstance(context: Context): CentralJarvisBrain {
            return instance ?: synchronized(this) {
                instance ?: CentralJarvisBrain(context.applicationContext ?: context).also { instance = it }
            }
        }
    }
}
