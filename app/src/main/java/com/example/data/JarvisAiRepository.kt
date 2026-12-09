package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.model.AssessmentType
import com.example.model.ChatMessageRecord
import com.example.model.DifficultyLevel
import com.example.model.JarvisMode
import com.example.model.LearnQuestionItem
import com.example.model.PdfVaultItem
import com.example.model.ResearchBundle
import com.example.model.StudyMessage
import com.example.model.StudyPersona
import com.example.model.TaskItem
import com.example.model.TimelineEntry
import com.example.model.TimetableEntry
import com.example.model.UserProfileMemory
import com.example.model.VoiceStyle
import com.example.model.WebSearchResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.example.intelligence.BrainId
import com.example.intelligence.JarvisPerformanceEngine
import com.example.intelligence.ModelRouteTier
import com.example.intelligence.PerformanceMetricReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "JarvisAiRepository"
private const val PRIMARY_GEMINI_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_GEMINI_MODEL = "gemini-3.5-flash-lite"
private const val FAST_TIMEOUT_MS = 12_000L
private const val DEEP_PRIMARY_TIMEOUT_MS = 18_000L
private const val FALLBACK_TIMEOUT_MS = 20_000L

class JarvisAiRepository(
    private val supabaseAiClient: SupabaseAiClient? = null
) {
    val attachedSupabaseAiClient: SupabaseAiClient?
        get() = supabaseAiClient

    private val primaryModel by lazy { buildPrimaryModel() }
    private val fallbackModel by lazy { buildFallbackModel() }

    private val _activeStudyBrainLabel = MutableStateFlow(
        if (supabaseAiClient?.isConfigured() == true) "Supabase (Groq/OR/OpenAI)" else "Gemini"
    )
    val activeStudyBrainLabel: StateFlow<String> = _activeStudyBrainLabel.asStateFlow()

    fun selectStudyProvider(provider: StudyBrainProvider) {
        supabaseAiClient?.setStudyProvider(provider)
    }

    fun getSelectedStudyProvider(): StudyBrainProvider =
        supabaseAiClient?.selectedProvider?.value ?: StudyBrainProvider.AUTO

    fun getStudyEdgeFunctionSlug(): String =
        supabaseAiClient?.edgeFunctionSlug?.value ?: SupabaseAiClient.DEFAULT_EDGE_FUNCTION

    fun setStudyEdgeFunctionSlug(slug: String) {
        supabaseAiClient?.setEdgeFunctionSlug(slug)
    }

    private fun buildPrimaryModel(systemInstructionText: String? = null): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = PRIMARY_GEMINI_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            systemInstruction = systemInstructionText?.let { text -> content { text(text) } }
        )

    private fun buildFallbackModel(systemInstructionText: String? = null): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = FALLBACK_GEMINI_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = systemInstructionText?.let { text -> content { text(text) } }
        )

    private fun buildImageModel(aspectRatio: AspectRatio? = null) = Firebase.ai.generativeModel(
        modelName = "gemini-nano-banana-2.1",
        generationConfig = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE, ResponseModality.TEXT)
            if (aspectRatio != null) {
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(aspectRatio)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        }
    )

    suspend fun generateImageFromPrompt(
        promptText: String,
        aspectRatio: AspectRatio? = null
    ): Pair<Bitmap?, String?> {
        return try {
            val imgModel = buildImageModel(aspectRatio)
            val response = withTimeout(60_000L) {
                imgModel.generateContent(promptText)
            }
            val parts = response.candidates.firstOrNull()?.content?.parts.orEmpty()
            val bitmap = parts.filterIsInstance<ImagePart>().firstOrNull()?.image
            val caption = response.text?.trim()?.takeIf { it.isNotBlank() }
            if (bitmap != null) {
                bitmap to caption
            } else {
                null to (caption ?: "No image was returned by Gemini image generation.")
            }
        } catch (e: TimeoutCancellationException) {
            null to "Image generation timed out after 60 seconds. Please try again."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini image generation failed", e)
            null to (e.localizedMessage ?: "Image generation failed (ensure Firebase Blaze plan & App Check are active).")
        }
    }

    suspend fun refineImageWithPrompt(
        inputBitmap: Bitmap,
        editInstruction: String,
        aspectRatio: AspectRatio? = null
    ): Pair<Bitmap?, String?> {
        return try {
            val imgModel = buildImageModel(aspectRatio)
            val scaled = scaleBitmapForUpload(inputBitmap)
            val response = withTimeout(60_000L) {
                imgModel.generateContent(
                    content {
                        image(scaled)
                        text(editInstruction)
                    }
                )
            }
            val parts = response.candidates.firstOrNull()?.content?.parts.orEmpty()
            val bitmap = parts.filterIsInstance<ImagePart>().firstOrNull()?.image
            val caption = response.text?.trim()?.takeIf { it.isNotBlank() }
            if (bitmap != null) {
                bitmap to caption
            } else {
                null to (caption ?: "No refined image was returned by the model.")
            }
        } catch (e: TimeoutCancellationException) {
            null to "Image refinement timed out after 60 seconds. Please try again."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini image refinement failed", e)
            null to (e.localizedMessage ?: "Image refinement failed.")
        }
    }

    fun streamConversationalReply(
        userMessage: String,
        mode: JarvisMode,
        memory: UserProfileMemory?,
        tasks: List<TaskItem>,
        timetable: List<TimetableEntry>,
        recentMessages: List<ChatMessageRecord>,
        shouldDropJoke: Boolean,
        selectedJokePrompt: String?,
        voiceStyle: VoiceStyle = VoiceStyle.ENGLISH,
        recentTimeline: List<TimelineEntry> = emptyList(),
        savedPdfs: List<PdfVaultItem> = emptyList(),
        generalMemorySummary: String = "",
        relevantMemoriesSummary: String = "",
        earlierConversationRecap: String = "",
        preferSupabaseBrain: Boolean = true,
        intelligenceContextAddendum: String = "",
        preferredBrain: BrainId = BrainId.GROQ,
        preferredAddress: String = "Sir"
    ): Flow<String> = flow {
        val systemInstruction = JarvisPromptEngine.buildChatSystemInstruction(
            mode = mode,
            memory = memory,
            tasks = tasks,
            timetable = timetable,
            shouldDropJoke = shouldDropJoke,
            selectedJokePrompt = selectedJokePrompt,
            voiceStyle = voiceStyle,
            recentTimeline = recentTimeline,
            savedPdfs = savedPdfs,
            generalMemorySummary = generalMemorySummary,
            relevantMemoriesSummary = relevantMemoriesSummary,
            earlierConversationRecap = earlierConversationRecap,
            intelligenceContextAddendum = intelligenceContextAddendum,
            preferredAddress = preferredAddress
        )

        val historyTurns = JarvisPromptEngine.buildChatHistoryTurns(recentMessages, userMessage)
        if (preferSupabaseBrain && preferredBrain != BrainId.GEMINI_VISION && supabaseAiClient?.isConfigured() == true) {
            val routingMode = if (preferredBrain == BrainId.OPENROUTER) "reasoning" else "chat"
            val targetBrain = if (preferredBrain == BrainId.OPENROUTER) BrainId.OPENROUTER else BrainId.GROQ
            val supaReply = runCatching {
                supabaseAiClient.requestBrainChat(
                    primaryBrain = targetBrain,
                    systemPrompt = systemInstruction,
                    history = historyTurns,
                    userMessage = userMessage,
                    mode = routingMode
                )
            }.getOrNull()
            if (supaReply != null && supaReply.text.isNotBlank()) {
                _activeStudyBrainLabel.value = supaReply.providerLabel
                emit(supaReply.text)
                return@flow
            }
        }

        val geminiHistory = toGeminiHistory(historyTurns)
        val routeTier = JarvisPerformanceEngine.classifyQueryComplexity(userMessage, mode = mode)
        val isFastTier = (routeTier == ModelRouteTier.FAST_CLOUD)

        streamWithRouting(
            operationName = "ChatStream_${if (isFastTier) "Fast" else "Deep"}",
            primaryFlowFactory = {
                buildPrimaryModel(systemInstruction).startChat(history = geminiHistory).sendMessageStream(userMessage)
            },
            fallbackFlowFactory = {
                buildFallbackModel(systemInstruction).startChat(history = geminiHistory).sendMessageStream(userMessage)
            },
            preferFallbackFirst = isFastTier,
            primaryTimeoutMs = if (isFastTier) FAST_TIMEOUT_MS else DEEP_PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = if (isFastTier) FAST_TIMEOUT_MS else FALLBACK_TIMEOUT_MS,
            onPartial = { emit(it) }
        )
    }

    fun streamVisionAnalysis(
        bitmap: Bitmap,
        userPrompt: String,
        mode: JarvisMode,
        memory: UserProfileMemory?,
        isScreenCapture: Boolean = false,
        isHandwrittenNote: Boolean = false,
        voiceStyle: VoiceStyle = VoiceStyle.ENGLISH
    ): Flow<String> = flow {
        val (systemInstruction, cleanPrompt) = JarvisPromptEngine.buildVisionPrompt(
            userPrompt = userPrompt,
            mode = mode,
            memory = memory,
            isScreenCapture = isScreenCapture,
            isHandwrittenNote = isHandwrittenNote,
            voiceStyle = voiceStyle
        )

        val scaledBitmap = scaleBitmapForUpload(bitmap)
        val inputContent = content {
            image(scaledBitmap)
            text(cleanPrompt)
        }

        streamWithFailover(
            primaryFlowFactory = { buildPrimaryModel(systemInstruction).generateContentStream(inputContent) },
            fallbackFlowFactory = { buildFallbackModel(systemInstruction).generateContentStream(inputContent) },
            onPartial = { emit(it) }
        )
    }

    fun streamPdfAnalysis(
        pdfItem: PdfVaultItem,
        pageBitmaps: List<Pair<Int, Bitmap>>,
        userPrompt: String,
        memory: UserProfileMemory?,
        voiceStyle: VoiceStyle
    ): Flow<String> = flow {
        val (systemInstruction, cleanPrompt) = JarvisPromptEngine.buildPdfAnalysisPrompt(
            pdfItem = pdfItem,
            userPrompt = userPrompt,
            memory = memory,
            voiceStyle = voiceStyle
        )

        val input = content {
            pageBitmaps.forEach { (_, bmp) ->
                image(scaleBitmapForUpload(bmp))
            }
            text(cleanPrompt)
        }
        streamWithFailover(
            primaryFlowFactory = { buildPrimaryModel(systemInstruction).generateContentStream(input) },
            fallbackFlowFactory = { buildFallbackModel(systemInstruction).generateContentStream(input) },
            onPartial = { emit(it) }
        )
    }

    fun streamAudioIntelligenceAnalysis(
        audioBytes: ByteArray,
        mimeType: String,
        prompt: String,
        memory: UserProfileMemory?,
        voiceStyle: VoiceStyle = VoiceStyle.ENGLISH
    ): Flow<String> = flow {
        val systemInstruction = JarvisPromptEngine.buildChatSystemInstruction(
            mode = JarvisMode.TASK,
            memory = memory,
            tasks = emptyList(),
            timetable = emptyList(),
            shouldDropJoke = false,
            selectedJokePrompt = null,
            voiceStyle = voiceStyle,
            recentTimeline = emptyList(),
            savedPdfs = emptyList(),
            generalMemorySummary = "",
            intelligenceContextAddendum = "Analyze the attached audio natively. Detect language/dialect, transcribe accurately, translate contextually if non-English, summarize tone & intent, and extract actionable instructions or academic tasks."
        )
        val inputContent = content {
            inlineData(audioBytes, mimeType)
            text(prompt)
        }
        streamWithRouting(
            operationName = "AudioIntelligenceStream",
            primaryFlowFactory = { buildPrimaryModel(systemInstruction).generateContentStream(inputContent) },
            fallbackFlowFactory = { buildFallbackModel(systemInstruction).generateContentStream(inputContent) },
            preferFallbackFirst = false,
            primaryTimeoutMs = 30_000L,
            fallbackTimeoutMs = 30_000L,
            onPartial = { emit(it) }
        )
    }

    fun streamScreenSessionReply(
        sessionContextPrompt: String,
        bitmap: Bitmap?,
        mode: JarvisMode,
        memory: UserProfileMemory?,
        voiceStyle: VoiceStyle = VoiceStyle.ENGLISH
    ): Flow<String> = flow {
        val (systemInstruction, cleanPrompt) = JarvisPromptEngine.buildVisionPrompt(
            userPrompt = sessionContextPrompt,
            mode = mode,
            memory = memory,
            isScreenCapture = true,
            isHandwrittenNote = false,
            voiceStyle = voiceStyle
        )
        val inputContent = content {
            if (bitmap != null) {
                image(scaleBitmapForUpload(bitmap))
            }
            text(cleanPrompt)
        }
        streamWithFailover(
            primaryFlowFactory = { buildPrimaryModel(systemInstruction).generateContentStream(inputContent) },
            fallbackFlowFactory = { buildFallbackModel(systemInstruction).generateContentStream(inputContent) },
            onPartial = { emit(it) }
        )
    }

    fun streamWebGroundedReply(
        query: String,
        searchResults: List<WebSearchResult>,
        webpageTitle: String?,
        webpageText: String?,
        memory: UserProfileMemory?,
        voiceStyle: VoiceStyle,
        deepResearch: Boolean = false,
        recentMessages: List<ChatMessageRecord> = emptyList(),
        relevantMemoriesSummary: String = "",
        researchBundle: ResearchBundle? = null,
        preferSupabaseBrain: Boolean = true
    ): Flow<String> = flow {
        val (systemInstruction, userPayload) = JarvisPromptEngine.buildWebGroundedPrompt(
            query = query,
            searchResults = searchResults,
            webpageTitle = webpageTitle,
            webpageText = webpageText,
            voiceStyle = voiceStyle,
            deepResearch = deepResearch,
            researchBundle = researchBundle,
            relevantMemoriesSummary = relevantMemoriesSummary
        )
        val historyTurns = JarvisPromptEngine.buildChatHistoryTurns(recentMessages, query)

        // Provider-independent execution: share research results (Tavily/Serper/Cohere), memories,
        // and history across Supabase-hosted OpenRouter/Groq/OpenAI and fall back seamlessly to Gemini.
        if (preferSupabaseBrain && supabaseAiClient?.isConfigured() == true) {
            val researchBrain = if (deepResearch) BrainId.OPENROUTER else BrainId.GROQ
            val supaReply = runCatching {
                supabaseAiClient.requestBrainChat(
                    primaryBrain = researchBrain,
                    systemPrompt = systemInstruction,
                    history = historyTurns,
                    userMessage = userPayload,
                    mode = "research"
                )
            }.getOrNull()
            if (supaReply != null && supaReply.text.isNotBlank()) {
                _activeStudyBrainLabel.value = supaReply.providerLabel
                emit(supaReply.text)
                return@flow
            }
        }

        val geminiHistory = toGeminiHistory(historyTurns)
        streamWithFailover(
            primaryFlowFactory = {
                val model = buildPrimaryModel(systemInstruction)
                if (geminiHistory.isNotEmpty()) {
                    model.startChat(history = geminiHistory).sendMessageStream(userPayload)
                } else {
                    model.generateContentStream(userPayload)
                }
            },
            fallbackFlowFactory = {
                val model = buildFallbackModel(systemInstruction)
                if (geminiHistory.isNotEmpty()) {
                    model.startChat(history = geminiHistory).sendMessageStream(userPayload)
                } else {
                    model.generateContentStream(userPayload)
                }
            },
            onPartial = { emit(it) }
        )
    }

    suspend fun generateAssignmentText(
        request: String,
        memory: UserProfileMemory?
    ): String {
        val studentName = memory?.userName?.takeIf { it.isNotBlank() } ?: "the student"
        val schoolContext = memory?.school?.takeIf { it.isNotBlank() } ?: "university level"
        val prompt = """
            You are JARVIS writing a complete, university-grade assignment for $studentName ($schoolContext).
            Request: "$request"

            Format cleanly in plain text (no markdown symbols like ** or ##) suitable for direct printing into an A4 PDF:
            1. Title & Course Header ($schoolContext)
            2. Introduction / Objective
            3. Theory, Governing Equations & Step-by-Step Analysis / Worked Calculations
            4. Practical Engineering Applications
            5. Conclusion & References

            Make it thorough, technically rigorous, and ready to submit.
        """.trimIndent()

        val sb = StringBuilder()
        streamWithFailover(
            primaryFlowFactory = { primaryModel.generateContentStream(prompt) },
            fallbackFlowFactory = { fallbackModel.generateContentStream(prompt) }
        ) { latest ->
            sb.clear()
            sb.append(latest)
        }
        return sb.toString().ifBlank { "Assignment Draft: $request\n\nGenerated by JARVIS." }
    }

    suspend fun generateSemesterTimetableJson(
        request: String,
        memory: UserProfileMemory?
    ): String {
        val studentName = memory?.userName?.takeIf { it.isNotBlank() } ?: "the user"
        val schoolContext = memory?.school?.takeIf { it.isNotBlank() } ?: "university"
        val coursesContext = memory?.courses?.takeIf { it.isNotBlank() } ?: "core enrolled courses"
        val prompt = """
            You are JARVIS creating a realistic semester timetable JSON array for $studentName ($schoolContext).
            Courses context: $coursesContext
            User request: "$request"

            Return ONLY a valid JSON array of 6 to 8 class objects (no markdown fences, no extra text) with exact keys:
            [{"courseCode":"COURSE 101","dayOfWeek":"Monday","timeLabel":"8:00 AM","venue":"Main Lecture Hall","lecturer":"Course Lecturer"}]
        """.trimIndent()

        val sb = StringBuilder()
        streamWithFailover(
            primaryFlowFactory = { primaryModel.generateContentStream(prompt) },
            fallbackFlowFactory = { fallbackModel.generateContentStream(prompt) }
        ) { latest ->
            sb.clear()
            sb.append(latest)
        }
        return sb.toString()
    }

    suspend fun extractPdfQuickSummary(
        title: String,
        pageBitmaps: List<Pair<Int, Bitmap>>
    ): String {
        if (pageBitmaps.isEmpty()) return "Saved PDF: $title"
        val input = content {
            pageBitmaps.take(2).forEach { (_, bmp) -> image(scaleBitmapForUpload(bmp)) }
            text(
                """
                Analyze this PDF ("$title"). Return a concise 3-line summary starting with:
                SUBJECT: <short subject code or topic>
                SUMMARY: <2-3 sentence summary of key topics and formulas covered>
                """.trimIndent()
            )
        }
        val sb = StringBuilder()
        runCatching {
            streamWithFailover(
                primaryFlowFactory = { primaryModel.generateContentStream(input) },
                fallbackFlowFactory = { fallbackModel.generateContentStream(input) }
            ) { latest ->
                sb.clear()
                sb.append(latest)
            }
        }
        return sb.toString().ifBlank { "Saved PDF document: $title" }
    }

    suspend fun generateCbtQuestionsJson(
        courseCode: String,
        questionCount: Int,
        memory: UserProfileMemory?
    ): String {
        val count = questionCount.coerceIn(5, 30)
        val prompt = """
            You are JARVIS generating a CBT Mock Exam JSON array of $count unique multiple-choice questions for $courseCode (${memory?.school?.takeIf { it.isNotBlank() } ?: "university level"}).
            Return ONLY a valid JSON array (no markdown fences) with exact keys per item:
            [{"question":"...","options":["A text","B text","C text","D text"],"correctIndex":0,"explanation":"Step-by-step teacher explanation"}]
        """.trimIndent()
        val sb = StringBuilder()
        runCatching {
            streamWithFailover(
                primaryFlowFactory = { primaryModel.generateContentStream(prompt) },
                fallbackFlowFactory = { fallbackModel.generateContentStream(prompt) }
            ) { latest ->
                sb.clear()
                sb.append(latest)
            }
        }
        return sb.toString()
    }

    suspend fun generateSlidesOutlineJson(
        topic: String,
        memory: UserProfileMemory?
    ): String {
        val prompt = """
            Create a 5-slide university presentation outline in JSON array format for "${topic}" (${memory?.school?.takeIf { it.isNotBlank() } ?: "academic & professional level"}).
            Return ONLY a JSON array (no markdown fences):
            [{"heading":"Slide 1: Title & Overview","body":"Clear concise bullet points in plain text"}]
        """.trimIndent()
        val sb = StringBuilder()
        runCatching {
            streamWithFailover(
                primaryFlowFactory = { primaryModel.generateContentStream(prompt) },
                fallbackFlowFactory = { fallbackModel.generateContentStream(prompt) }
            ) { latest ->
                sb.clear()
                sb.append(latest)
            }
        }
        return sb.toString()
    }

    /**
     * Study V2 tutor brain:
     * Uses Supabase-hosted OpenAI / Groq / OpenRouter as PRIMARY Study brain when no bitmap
     * attachment requires multimodal Vision, preserving Gemini (Firebase AI) for visual Study
     * photos/scanned page bitmaps and resilient fallback if Supabase Edge Functions are unavailable.
     */
    fun streamStudyV2Reply(
        userMessage: String,
        persona: StudyPersona,
        pdfItem: PdfVaultItem?,
        pageBitmaps: List<Pair<Int, Bitmap>>,
        history: List<StudyMessage>,
        attachedImage: Bitmap? = null,
        awaitingUnderstandConfirm: Boolean = false,
        relevantMemoriesSummary: String = "",
        researchContext: String = "",
        intelligenceContextAddendum: String = "",
        studentPerformanceSummary: String = "",
        preferredBrain: BrainId? = null,
        preferredAddress: String = "Sir"
    ): Flow<String> = flow {
        val systemInstruction = JarvisPromptEngine.buildStudySystemPrompt(
            persona = persona,
            pdfItem = pdfItem,
            awaitingUnderstandConfirm = awaitingUnderstandConfirm,
            voiceStyle = VoiceStyle.ENGLISH,
            relevantMemoriesSummary = relevantMemoriesSummary,
            researchContext = researchContext,
            intelligenceContextAddendum = intelligenceContextAddendum,
            studentPerformanceSummary = studentPerformanceSummary,
            preferredAddress = preferredAddress
        )
        val historyTurns = JarvisPromptEngine.buildStudyHistoryTurns(history, userMessage)

        // Primary Study Brain: Route through unified Supabase client (Groq fast / OpenRouter deep reasoning / OpenAI) when no visual bitmap requires Gemini Vision
        if (attachedImage == null && supabaseAiClient?.isConfigured() == true) {
            val explicitProvider = supabaseAiClient.selectedProvider.value
            val supaReply = runCatching {
                if (preferredBrain != null && explicitProvider == StudyBrainProvider.AUTO) {
                    val mapped = if (preferredBrain == BrainId.OPENROUTER) BrainId.OPENROUTER else BrainId.GROQ
                    supabaseAiClient.requestBrainChat(
                        primaryBrain = mapped,
                        systemPrompt = systemInstruction,
                        history = historyTurns,
                        userMessage = userMessage,
                        mode = if (mapped == BrainId.OPENROUTER) "reasoning" else "study"
                    )
                } else {
                    supabaseAiClient.requestStudyChatCompletion(
                        systemPrompt = systemInstruction,
                        history = historyTurns,
                        userMessage = userMessage,
                        mode = "study"
                    )
                }
            }.getOrNull()

            if (supaReply != null && supaReply.text.isNotBlank()) {
                _activeStudyBrainLabel.value = supaReply.providerLabel
                emit(supaReply.text)
                return@flow
            }
        }

        // Multimodal Study image/scanned pages OR resilient Gemini Study fallback
        _activeStudyBrainLabel.value = "Gemini (Study)"
        val geminiHistory = toGeminiHistory(historyTurns)
        val routeTier = JarvisPerformanceEngine.classifyQueryComplexity(
            userMessage,
            mode = JarvisMode.STUDY,
            hasMedia = attachedImage != null || pageBitmaps.isNotEmpty()
        )
        val isFastTier = (routeTier == ModelRouteTier.FAST_CLOUD)

        if (attachedImage == null && pageBitmaps.isEmpty()) {
            streamWithRouting(
                operationName = "StudyStream_${if (isFastTier) "Fast" else "Deep"}",
                primaryFlowFactory = { buildPrimaryModel(systemInstruction).startChat(history = geminiHistory).sendMessageStream(userMessage) },
                fallbackFlowFactory = { buildFallbackModel(systemInstruction).startChat(history = geminiHistory).sendMessageStream(userMessage) },
                preferFallbackFirst = isFastTier,
                primaryTimeoutMs = if (isFastTier) FAST_TIMEOUT_MS else DEEP_PRIMARY_TIMEOUT_MS,
                fallbackTimeoutMs = if (isFastTier) FAST_TIMEOUT_MS else FALLBACK_TIMEOUT_MS,
                onPartial = { emit(it) }
            )
        } else {
            val input = content {
                attachedImage?.let { image(scaleBitmapForUpload(it)) }
                pageBitmaps.take(5).forEach { (_, bmp) -> image(scaleBitmapForUpload(bmp)) }
                if (historyTurns.isNotEmpty()) {
                    val recap = historyTurns.takeLast(8).joinToString("\n") {
                        "${if (it.isUser) "Student" else "J"}: ${it.text}"
                    }
                    text("RECENT STUDY CHAT:\n$recap\n\nStudent: $userMessage")
                } else {
                    text(userMessage)
                }
            }
            streamWithRouting(
                operationName = "StudyVisionStream",
                primaryFlowFactory = { buildPrimaryModel(systemInstruction).generateContentStream(input) },
                fallbackFlowFactory = { buildFallbackModel(systemInstruction).generateContentStream(input) },
                preferFallbackFirst = false,
                primaryTimeoutMs = DEEP_PRIMARY_TIMEOUT_MS,
                fallbackTimeoutMs = FALLBACK_TIMEOUT_MS,
                onPartial = { emit(it) }
            )
        }
    }

    suspend fun generateAssessmentQuestionsJson(
        type: AssessmentType,
        pdfItem: PdfVaultItem?,
        pageBitmaps: List<Pair<Int, Bitmap>>,
        questionCount: Int,
        level: DifficultyLevel,
        studentWeakAreasSummary: String = "",
        relevantMemoriesSummary: String = ""
    ): String {
        val startedAtMs = System.currentTimeMillis()
        val prompt = JarvisPromptEngine.buildAssessmentGenerationPrompt(
            type = type,
            pdfItem = pdfItem,
            questionCount = questionCount,
            level = level,
            studentWeakAreasSummary = studentWeakAreasSummary,
            relevantMemoriesSummary = relevantMemoriesSummary
        )

        val client = supabaseAiClient
        if (pageBitmaps.isEmpty() && client != null && client.isConfigured()) {
            val supaReply = runCatching {
                client.requestStudyChatCompletion(
                    systemPrompt = "You are J, a rigorous university examiner. Output ONLY valid JSON arrays without markdown code fences.",
                    history = emptyList(),
                    userMessage = prompt,
                    mode = if (type == AssessmentType.QUIZ || type == AssessmentType.TEST) "study" else "exam"
                )
            }.getOrNull()
            if (supaReply != null && supaReply.text.contains("[")) {
                _activeStudyBrainLabel.value = supaReply.providerLabel
                return supaReply.text
            }
        }

        val input = content {
            pageBitmaps.take(6).forEach { (_, bmp) -> image(scaleBitmapForUpload(bmp)) }
            text(prompt)
        }
        val sb = StringBuilder()
        runCatching {
            streamWithFailover(
                primaryFlowFactory = { primaryModel.generateContentStream(input) },
                fallbackFlowFactory = { fallbackModel.generateContentStream(input) }
            ) { latest ->
                sb.clear()
                sb.append(latest)
            }
        }
        return sb.toString()
    }

    suspend fun gradeTheoryStrictBatchJson(
        type: AssessmentType,
        questions: List<LearnQuestionItem>,
        userAnswers: Map<Int, String>
    ): String {
        val qaBlock = questions.mapIndexed { idx, q ->
            "Q${idx + 1}: ${q.prompt}\nModel Answer: ${q.expectedAnswer}\nKey Points: ${q.keyPoints.joinToString(", ")}\nStudent Answer: ${userAnswers[idx].orEmpty().ifBlank { "(Blank)" }}"
        }.joinToString("\n\n")

        val prompt = """
            You are a STRICT university examiner grading a ${type.label}.
            STRICT MARKING RULE:
            - NO half marks (never 0.5). Only integer 1 (full mark) or 0.
            - Award 1 ONLY if the student answer is complete, accurate, and covers all core points.
            - If half-correct, vague, incomplete, or wrong -> award 0.
            - For each question explain clearly: full right explanation, exact mistake/missing points, and how to approach it next time.

            Return ONLY a valid JSON array matching question order (no markdown fences):
            [{"questionIndex":1,"earnedMark":0,"explanation":"...","mistakeNote":"...","nextTimeTip":"..."}]

            SUBMISSIONS:
            $qaBlock
        """.trimIndent()

        val client = supabaseAiClient
        if (client != null && client.isConfigured()) {
            val supaReply = runCatching {
                client.requestStudyChatCompletion(
                    systemPrompt = "You are a strict university theory examiner. Output ONLY valid JSON arrays.",
                    history = emptyList(),
                    userMessage = prompt,
                    mode = "exam"
                )
            }.getOrNull()
            if (supaReply != null && supaReply.text.contains("[")) {
                _activeStudyBrainLabel.value = supaReply.providerLabel
                return supaReply.text
            }
        }

        val sb = StringBuilder()
        runCatching {
            streamWithFailover(
                primaryFlowFactory = { primaryModel.generateContentStream(prompt) },
                fallbackFlowFactory = { fallbackModel.generateContentStream(prompt) }
            ) { latest ->
                sb.clear()
                sb.append(latest)
            }
        }
        return sb.toString()
    }

    private fun toGeminiHistory(turns: List<JarvisPromptEngine.ConversationTurn>): List<Content> {
        return turns.map { turn ->
            content(role = if (turn.isUser) "user" else "model") {
                text(turn.text)
            }
        }
    }

    private suspend fun streamWithFailover(
        primaryFlowFactory: () -> Flow<GenerateContentResponse>,
        fallbackFlowFactory: () -> Flow<GenerateContentResponse>,
        onPartial: suspend (String) -> Unit
    ) {
        streamWithRouting(
            operationName = "GeminiStream",
            primaryFlowFactory = primaryFlowFactory,
            fallbackFlowFactory = fallbackFlowFactory,
            preferFallbackFirst = false,
            primaryTimeoutMs = DEEP_PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = FALLBACK_TIMEOUT_MS,
            onPartial = onPartial
        )
    }

    private suspend fun streamWithRouting(
        operationName: String,
        primaryFlowFactory: () -> Flow<GenerateContentResponse>,
        fallbackFlowFactory: () -> Flow<GenerateContentResponse>,
        preferFallbackFirst: Boolean,
        primaryTimeoutMs: Long,
        fallbackTimeoutMs: Long,
        onPartial: suspend (String) -> Unit
    ) {
        val startedAtMs = System.currentTimeMillis()
        var firstTokenAtMs = 0L
        val wrappedOnPartial: suspend (String) -> Unit = { text ->
            if (firstTokenAtMs == 0L && text.isNotBlank()) {
                firstTokenAtMs = System.currentTimeMillis()
            }
            onPartial(text)
        }

        if (preferFallbackFirst) {
            try {
                collectStreamText(fallbackFlowFactory(), fallbackTimeoutMs, wrappedOnPartial)
                val dur = System.currentTimeMillis() - startedAtMs
                JarvisPerformanceEngine.recordServiceCall("gemini_fast", dur, success = true)
                JarvisPerformanceEngine.recordMetric(
                    PerformanceMetricReport(
                        operationName = operationName,
                        timeToFirstTokenMs = if (firstTokenAtMs > 0L) firstTokenAtMs - startedAtMs else 0L,
                        totalDurationMs = dur,
                        success = true,
                        source = "GEMINI_FAST"
                    )
                )
                return
            } catch (e: Exception) {
                JarvisPerformanceEngine.recordServiceCall("gemini_fast", System.currentTimeMillis() - startedAtMs, success = false)
                if (!isTransientFailoverError(e)) throw e
                Log.w(TAG, "Fast model failover to primary deep model", e)
            }
            collectStreamText(primaryFlowFactory(), primaryTimeoutMs, wrappedOnPartial)
            val dur2 = System.currentTimeMillis() - startedAtMs
            JarvisPerformanceEngine.recordServiceCall("gemini_deep", dur2, success = true)
            JarvisPerformanceEngine.recordMetric(
                PerformanceMetricReport(
                    operationName = operationName,
                    timeToFirstTokenMs = if (firstTokenAtMs > 0L) firstTokenAtMs - startedAtMs else 0L,
                    totalDurationMs = dur2,
                    success = true,
                    source = "GEMINI_FAILOVER_PRIMARY"
                )
            )
        } else {
            try {
                collectStreamText(primaryFlowFactory(), primaryTimeoutMs, wrappedOnPartial)
                val dur = System.currentTimeMillis() - startedAtMs
                JarvisPerformanceEngine.recordServiceCall("gemini_deep", dur, success = true)
                JarvisPerformanceEngine.recordMetric(
                    PerformanceMetricReport(
                        operationName = operationName,
                        timeToFirstTokenMs = if (firstTokenAtMs > 0L) firstTokenAtMs - startedAtMs else 0L,
                        totalDurationMs = dur,
                        success = true,
                        source = "GEMINI_DEEP"
                    )
                )
                return
            } catch (e: Exception) {
                JarvisPerformanceEngine.recordServiceCall("gemini_deep", System.currentTimeMillis() - startedAtMs, success = false)
                if (!isTransientFailoverError(e)) throw e
                Log.w(TAG, "Deep model failover to fast fallback model", e)
            }
            collectStreamText(fallbackFlowFactory(), fallbackTimeoutMs, wrappedOnPartial)
            val dur2 = System.currentTimeMillis() - startedAtMs
            JarvisPerformanceEngine.recordServiceCall("gemini_fast", dur2, success = true)
            JarvisPerformanceEngine.recordMetric(
                PerformanceMetricReport(
                    operationName = operationName,
                    timeToFirstTokenMs = if (firstTokenAtMs > 0L) firstTokenAtMs - startedAtMs else 0L,
                    totalDurationMs = dur2,
                    success = true,
                    source = "GEMINI_FAILOVER_FAST"
                )
            )
        }
    }

    private fun isTransientFailoverError(e: Throwable): Boolean {
        if (e is TimeoutCancellationException || e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        val msg = (e.message ?: e.localizedMessage ?: "").lowercase()
        if (msg.contains("app check") || msg.contains("400") || msg.contains("401") || msg.contains("403")) {
            return false
        }
        if (e is ServerException) {
            return msg.contains("429") || msg.contains("503") || msg.contains("504") ||
                msg.contains("unavailable") || msg.contains("resource exhausted") || msg.contains("deadline")
        }
        return msg.contains("429") || msg.contains("503") || msg.contains("504") ||
            msg.contains("quota") || msg.contains("timeout")
    }

    private suspend fun collectStreamText(
        flow: Flow<GenerateContentResponse>,
        timeoutMs: Long,
        onPartial: suspend (String) -> Unit
    ) {
        val accumulated = StringBuilder()
        try {
            withTimeout(timeoutMs) {
                flow.collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        onPartial(accumulated.toString())
                    }
                }
            }
            if (accumulated.isBlank()) {
                throw IllegalStateException("JARVIS received an empty response from Gemini.")
            }
        } catch (e: TimeoutCancellationException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI Logic streaming failed", e)
            val msg = (e.message ?: e.localizedMessage ?: "").lowercase()
            if (msg.contains("app check") || msg.contains("403") || msg.contains("token is invalid")) {
                throw IllegalStateException(
                    "Firebase App Check rejected this request (${e.localizedMessage ?: "403"}). Run Diagnostics to inspect your APK SHA-1 and App Check attestation token.",
                    e
                )
            }
            throw e
        }
    }

    private fun scaleBitmapForUpload(bitmap: Bitmap): Bitmap {
        val maxDim = 1280
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDim && height <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / width, maxDim.toFloat() / height)
        val targetW = (width * ratio).toInt().coerceAtLeast(1)
        val targetH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
