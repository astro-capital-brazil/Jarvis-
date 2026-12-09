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

/**
 * Unified Central Intelligence Brain of JARVIS.
 * Single source of truth coordinating memory, user preferred address, epistemic knowledge,
 * autonomous planning, and context across Main Chat, Study with J, Background Voice, and WorkManager.
 */
class CentralJarvisBrain private constructor(val context: Context) {

    val memoryManager: JarvisMemoryManager = JarvisMemoryManager.getInstance(context)
    val ideasEngine: IdeasAndKnowledgeEngine = IdeasAndKnowledgeEngine(context, memoryManager = memoryManager)
    val vaultRepository: JarvisVaultRepository = JarvisVaultRepository.getInstance(context)
    val internalBrainManager: JarvisInternalBrainManager = JarvisInternalBrainManager.getInstance(context)
    val taskManager: JarvisTaskManager = JarvisTaskManager(context)

    @Volatile
    private var cachedPreferredAddress: String? = null

    /**
     * Resolves and prepares unified intelligence context across any surface.
     */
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
        // 1. Detect dynamic address correction in user text (e.g. "Call me Commander", "My name is Boss")
        detectAndCachePreferredAddress(rawInput)

        val resolvedAddress = getPreferredAddress()

        // 2. Convert arbitrary session turns into unified SharedConversationTurns
        val typedTurns: List<SharedConversationTurn> = sessionTurns.mapNotNull { item ->
            when (item) {
                is SharedConversationTurn -> item
                is ChatMessageRecord -> SharedConversationTurn(isUser = item.sender == MessageSender.USER.name, text = item.text)
                is StudyMessage -> SharedConversationTurn(isUser = item.isFromUser, text = item.text)
                else -> null
            }
        }

        val effectiveAttachedPdf = attachedPdf ?: pdfsOverride?.firstOrNull()

        // 3. Shared turn analysis across surfaces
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

        // 4. Acoustic and tone adaptation
        val adaptation = AdaptiveInteractionEngine.evaluateInteractionContext(
            userText = rawInput,
            isFocusOrQuietActive = isFocusOrQuietActive,
            focusLabel = focusLabel,
            recentMessages = emptyList()
        )

        // 5. Memory retrieval
        val memories = memoryManager.retrieveRelevantMemories(rawInput, maxItems = 6)
        val profile = UserProfileMemory(userName = resolvedAddress)
        val activeTasks = tasks ?: taskManager.getIncompleteTasks().map {
            TaskItem(id = it.id, title = it.title, completed = false)
        }
        val timetable = timetableOverride ?: vaultRepository.getCachedTimetableSnapshot()
        val pdfs = pdfsOverride ?: vaultRepository.pdfs.value

        // 6. Build combined knowledge and guidance prompt addendum
        val knowledgeAddendum = ideasEngine.buildPromptKnowledgeAddendum(rawInput, memories)
        val memoryPromptSummary = memoryManager.formatMemoriesForPrompt(memories)

        val combinedAddendum = buildString {
            if (analysis.promptAddendum.isNotBlank()) append(analysis.promptAddendum).append("\n\n")
            if (adaptation.promptDirective.isNotBlank()) append(adaptation.promptDirective).append("\n\n")
            if (knowledgeAddendum.isNotBlank()) append(knowledgeAddendum).append("\n\n")
            if (memoryPromptSummary.isNotBlank()) append(memoryPromptSummary).append("\n\n")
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

    /**
     * Executes local unified turn reasoning when offline or when instant deterministic handling applies.
     */
    fun processLocalUnifiedTurn(
        ctx: UnifiedBrainContext,
        sessionTurns: List<Any> = emptyList(),
        batteryPercent: Int = 100,
        weatherSummary: String? = null,
        voiceStyle: Any? = null
    ): CentralBrainReply {
        val lower = ctx.rawInput.lowercase(Locale.ROOT).trim()

        // 1. Explicit Memory Forget / Deletion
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

        // 2. Structured Ideas & Knowledge Synthesis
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

        // 3. Cross-Domain Concept Synthesis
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

        // 4. Deterministic Math & Calculation
        val mathResult = JarvisMathEngine.evaluateQuery(ctx.rawInput)
        if (mathResult != null) {
            return CentralBrainReply(
                replyText = "${ctx.preferredAddress}, the calculated result is: $mathResult",
                outcomeStatus = "SUCCESS",
                suggestedMode = JarvisMode.STUDY,
                vocalDeliveryMode = SpeechProsodyPlanner.VocalDeliveryMode.BALANCED
            )
        }

        // 5. System Status, Diagnostics & Telemetry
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

        // 6. Emoji & Emotional Friend Gist Reaction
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

        // 7. Casual Gist & Humor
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

        // 8. Greetings & Rapport
        if (ctx.analysis.isGreeting) {
            val text = "Good day, ${ctx.preferredAddress}! 😊 Central intelligence, background services, and memory layers are fully synchronized. How may I be of service or what are we exploring today? 🚀"
            return CentralBrainReply(
                replyText = text,
                outcomeStatus = "SUCCESS",
                suggestedMode = JarvisMode.JIST,
                vocalDeliveryMode = SpeechProsodyPlanner.VocalDeliveryMode.WARM_COUNSEL
            )
        }

        // 7. General Contextual Synthesis from indexed memory and local resources
        val relevantMemText = ctx.relevantMemories.take(3).joinToString("\n") { "• ${it.key}: ${it.content}" }
        val fallbackReply = if (relevantMemText.isNotBlank()) {
            "Based on your stored context, ${ctx.preferredAddress}:\n$relevantMemText\n\nI am operating in offline deterministic mode. If you need deeper live research, enable internet connectivity and I will verify further."
        } else {
            "Acknowledged, ${ctx.preferredAddress}. I have processed your input locally under current system constraints. Let me know if you would like me to structure this into tasks, study notes, or schedule an online verification."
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

    /**
     * Unified outcome recorder across surfaces to reinforce memory, log progress, and record metrics.
     */
    fun recordTurnOutcome(
        queryOrPrompt: String,
        replyText: String,
        status: String = "SUCCESS",
        surface: IntelligenceSurface = IntelligenceSurface.MAIN_CHAT,
        userFeedback: String? = null
    ) {
        // Detect personal preferences or corrections from query
        detectAndCachePreferredAddress(queryOrPrompt)

        // Log significant turns to internal timeline
        if (queryOrPrompt.length > 8 && status == "SUCCESS") {
            vaultRepository.logTimeline(
                topic = queryOrPrompt.take(50),
                category = "Central Brain Turn",
                summary = replyText.take(240)
            )
        }
    }

    /**
     * Explicitly sets preferred address across all Jarvis surfaces.
     */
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

    /**
     * Gets current preferred address with tiered resolution:
     * 1. In-memory cache
     * 2. Saved memory item ("Preferred Address")
     * 3. Vault settings preferred address
     * 4. Fallback to "Sir"
     */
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
