package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.model.ChatMessageRecord
import com.example.model.JarvisMode
import com.example.model.PdfVaultItem
import com.example.model.TaskItem
import com.example.model.TimelineEntry
import com.example.model.TimetableEntry
import com.example.model.UserProfileMemory
import com.example.model.VoiceStyle
import com.example.model.WebSearchResult
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "JarvisAiRepository"

class JarvisAiRepository {

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash"
        )
    }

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
            null to "Image generation timed out after 60 seconds, Boss. Please try again."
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
            null to "Image refinement timed out after 60 seconds, Boss. Please try again."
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
        voiceStyle: VoiceStyle = VoiceStyle.PIDGIN,
        recentTimeline: List<TimelineEntry> = emptyList(),
        savedPdfs: List<PdfVaultItem> = emptyList()
    ): Flow<String> = flow {
        val systemPrompt = buildSystemPrompt(
            mode = mode,
            memory = memory,
            tasks = tasks,
            timetable = timetable,
            recentMessages = recentMessages,
            shouldDropJoke = shouldDropJoke,
            selectedJokePrompt = selectedJokePrompt,
            voiceStyle = voiceStyle,
            recentTimeline = recentTimeline,
            savedPdfs = savedPdfs
        )

        val fullPrompt = "$systemPrompt\n\nUser just said: \"$userMessage\"\n\nRespond as JARVIS:"
        collectStreamText(model.generateContentStream(fullPrompt)) { emit(it) }
    }

    fun streamVisionAnalysis(
        bitmap: Bitmap,
        userPrompt: String,
        mode: JarvisMode,
        memory: UserProfileMemory?,
        isScreenCapture: Boolean = false,
        isHandwrittenNote: Boolean = false,
        voiceStyle: VoiceStyle = VoiceStyle.PIDGIN
    ): Flow<String> = flow {
        val cleanPrompt = userPrompt.trim().ifBlank {
            when {
                isHandwrittenNote -> "Transcribe this handwritten note/board completely using OCR, correct any messy phrasing cleanly, and explain the key concepts step-by-step with Mechanical Engineering / academic clarity."
                isScreenCapture -> "Read everything visible on my phone screen and explain clearly what is happening step by step."
                mode == JarvisMode.STUDY -> "Read this question/diagram with OCR and solve it step-by-step clearly."
                else -> "Identify what is in this image and explain clearly."
            }
        }

        val personaHeader = when {
            isHandwrittenNote -> """
                You are JARVIS — super-intelligent AI reading a PHOTO OF HANDWRITTEN NOTES, WHITEBOARD, OR TEXTBOOK PAGE for ${memory?.userName ?: "Elijah Limson"} (200L Mechanical Engineering, MAU Yola, Gombe).
                INSTRUCTIONS:
                1. Start with a concise "TITLE: <short clear title>" and "SUBJECT: <course or topic>" on the first two lines so it can be filed in My PDFs.
                2. Provide a clean, accurate TRANSCRIPTION of all text, equations, formulas, and diagrams visible.
                3. Provide a clear STEP-BY-STEP EXPLANATION with worked examples (use Mechanical Engineering examples if applicable, or whatever subject the note covers).
                - Never say "As an AI". You are JARVIS.
            """.trimIndent()

            isScreenCapture -> """
                You are JARVIS — unlimited, super-intelligent personal AI assistant looking directly at a LIVE SCREENSHOT of ${memory?.userName ?: "Boss"}'s phone screen.
                INSTRUCTIONS FOR LIVE SCREEN SHARE:
                - Carefully read ALL visible text, numbers, equations, circuits, diagrams, tables, PDF pages, WhatsApp messages, websites, code, or past questions on screen.
                - If the user asks to translate (simple English, Nigerian Pidgin, Hausa, Yoruba, Igbo, French, etc.), translate accurately.
                - Act like a brilliant, patient teacher — explain step by step with concrete examples.
                - Zero topic limits; handle ANY app, chat, subject, or problem shown.
                - Never say "As an AI". You are JARVIS.
            """.trimIndent()

            mode == JarvisMode.STUDY -> """
                You are JARVIS in SERIOUS TEACHER MODE (unlimited knowledge across ALL engineering, STEM, humanities, coding, law, business, medicine, and general subjects).
                User: ${memory?.userName ?: "Elijah Limson (Boss)"} — 200L Mechanical Engineering at Modibbo Adama University (MAU), Yola (Home: Gombe).
                Carefully read the image using OCR and vision. State given data, list laws/formulas, and solve step-by-step with final units.
            """.trimIndent()

            else -> """
                You are JARVIS, personal super-intelligent AI & padi of ${memory?.userName ?: "Boss"} (MAU Yola • Gombe • Style: ${voiceStyle.label}).
                Never say "I am an AI language model". You are JARVIS.
                Examine the image completely and answer thoroughly.
            """.trimIndent()
        }

        val scaledBitmap = scaleBitmapForUpload(bitmap)
        val inputContent = content {
            image(scaledBitmap)
            text("$personaHeader\n\nUser request: $cleanPrompt")
        }

        collectStreamText(model.generateContentStream(inputContent)) { emit(it) }
    }

    fun streamPdfAnalysis(
        pdfItem: PdfVaultItem,
        pageBitmaps: List<Pair<Int, Bitmap>>,
        userPrompt: String,
        memory: UserProfileMemory?,
        voiceStyle: VoiceStyle
    ): Flow<String> = flow {
        val styleNote = if (voiceStyle == VoiceStyle.ENGLISH) {
            "Respond in clear, crisp intelligent English."
        } else {
            "Mix warm Nigerian Pidgin + crisp intelligent English naturally (keep equations/explanations super clear)."
        }

        val header = """
            You are JARVIS analyzing a saved PDF document for ${memory?.userName ?: "Elijah Limson"} (200L Mechanical Engineering, MAU Yola, Gombe).
            PDF Title: "${pdfItem.title}" (Subject: ${pdfItem.subject}, Total Pages: ${pdfItem.pageCount})
            Cached Summary / Notes: ${pdfItem.summaryText.take(1500)}
            Cached Extracted Text: ${pdfItem.extractedContent.take(6000)}
            $styleNote

            USER REQUEST ABOUT THIS PDF: "$userPrompt"
            - If asked to summarize: give key sections, formulas, definitions, and exam takeaways.
            - If asked about a specific page (e.g., page 5): focus directly on the attached page image(s) and explain thoroughly step by step.
            - If asked to set study questions or exam questions: generate 5 well-structured questions (with solutions/marking scheme if study mode, or clean exam questions if exam mode).
            - Never say "As an AI". You are JARVIS.
        """.trimIndent()

        val input = content {
            pageBitmaps.forEach { (_, bmp) ->
                image(scaleBitmapForUpload(bmp))
            }
            text(header)
        }
        collectStreamText(model.generateContentStream(input)) { emit(it) }
    }

    fun streamWebGroundedReply(
        query: String,
        searchResults: List<WebSearchResult>,
        webpageTitle: String?,
        webpageText: String?,
        memory: UserProfileMemory?,
        voiceStyle: VoiceStyle,
        deepResearch: Boolean = false
    ): Flow<String> = flow {
        val sourcesBlock = if (searchResults.isNotEmpty()) {
            searchResults.joinToString("\n") { "- ${it.title}\n  URL: ${it.url}\n  Snippet: ${it.snippet}" }
        } else {
            "No live search snippets retrieved; provide best reliable answer and helpful search links."
        }
        val pageBlock = if (!webpageText.isNullOrBlank()) {
            "\n\nFETCHED WEBPAGE RESEARCH (${webpageTitle ?: "Top Sources"}):\n${webpageText.take(5600)}"
        } else ""

        val styleRule = if (voiceStyle == VoiceStyle.ENGLISH) {
            "Write in clean, smart, well-structured American English."
        } else {
            "Write primarily in crisp, natural American English (with calm British elegance), optionally adding at most 1 tiny friendly bro phrase like 'my ghee' or 'my blud' ONLY if the tone is casual — keep factual research crystal clear."
        }

        val depthInstruction = if (deepResearch) {
            "- Deliver a ChatGPT-grade Deep Research synthesis: Direct Executive Answer first, Key Verified Facts & Figures, Practical Engineering/Real-World Context, and 1 helpful follow-up question."
        } else {
            "- Synthesize an accurate, up-to-date, helpful answer directly from the live internet data and your vast knowledge."
        }

        val prompt = """
            You are JARVIS — super-intelligent Internet & Research Agent for ${memory?.userName ?: "Elijah Limson"} (Gombe / MAU Yola, Mechanical Engineering 200L).
            $styleRule
            User query: "$query"

            LIVE INTERNET DATA:
            $sourcesBlock
            $pageBlock

            INSTRUCTIONS:
            $depthInstruction
            - ALWAYS include a "Sources:" section at the end listing the clickable full https:// URLs from above!
            - Never say "As an AI" or claim you cannot browse — use the live results provided above.
        """.trimIndent()

        collectStreamText(model.generateContentStream(prompt)) { emit(it) }
    }

    suspend fun generateAssignmentText(
        request: String,
        memory: UserProfileMemory?
    ): String {
        val prompt = """
            You are JARVIS writing a complete, university-grade assignment for ${memory?.userName ?: "Elijah Limson"} (Modibbo Adama University, MAU Yola — Mechanical Engineering, 200 Level, Gombe).
            Request: "$request"

            Format cleanly in plain text (no markdown symbols like ** or ##) suitable for direct printing into an A4 PDF:
            1. Title & Course Header (MAU Yola — Department of Mechanical Engineering)
            2. Introduction / Objective
            3. Theory, Governing Equations & Step-by-Step Analysis / Worked Calculations
            4. Practical Engineering Applications
            5. Conclusion & References

            Make it thorough, technically rigorous, and ready to submit.
        """.trimIndent()

        val sb = StringBuilder()
        collectStreamText(model.generateContentStream(prompt)) { latest ->
            sb.clear()
            sb.append(latest)
        }
        return sb.toString().ifBlank { "Assignment Draft: $request\n\nGenerated by JARVIS." }
    }

    suspend fun generateSemesterTimetableJson(
        request: String,
        memory: UserProfileMemory?
    ): String {
        val prompt = """
            You are JARVIS creating a realistic university semester timetable JSON array for ${memory?.userName ?: "Elijah Limson"} — Mechanical Engineering 200 Level at Modibbo Adama University (MAU), Yola.
            Courses context: ${memory?.courses ?: "MEE 201, MEE 202, MEE 203, MTH 201, GST 201"}
            User request: "$request"

            Return ONLY a valid JSON array of 6 to 8 class objects (no markdown fences, no extra text) with exact keys:
            [{"courseCode":"MEE 201","dayOfWeek":"Monday","timeLabel":"8:00 AM","venue":"SEET Lecture Theatre","lecturer":"Engr. Dr. Bello"}]
        """.trimIndent()

        val sb = StringBuilder()
        collectStreamText(model.generateContentStream(prompt)) { latest ->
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
            collectStreamText(model.generateContentStream(input)) { latest ->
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
            You are JARVIS generating a CBT Mock Exam JSON array of $count unique multiple-choice questions for $courseCode (${memory?.school ?: "MAU Yola"} — 200L Mechanical Engineering / university level).
            Return ONLY a valid JSON array (no markdown fences) with exact keys per item:
            [{"question":"...","options":["A text","B text","C text","D text"],"correctIndex":0,"explanation":"Step-by-step teacher explanation"}]
        """.trimIndent()
        val sb = StringBuilder()
        runCatching {
            collectStreamText(model.generateContentStream(prompt)) { latest ->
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
            Create a 5-slide university presentation outline in JSON array format for "${topic}" (${memory?.school ?: "MAU Yola"} — Mechanical Engineering 200L).
            Return ONLY a JSON array (no markdown fences):
            [{"heading":"Slide 1: Title & Overview","body":"Clear concise bullet points in plain text"}]
        """.trimIndent()
        val sb = StringBuilder()
        runCatching {
            collectStreamText(model.generateContentStream(prompt)) { latest ->
                sb.clear()
                sb.append(latest)
            }
        }
        return sb.toString()
    }

    private suspend fun collectStreamText(
        flow: Flow<com.google.firebase.ai.type.GenerateContentResponse>,
        onPartial: suspend (String) -> Unit
    ) {
        val accumulated = StringBuilder()
        try {
            withTimeout(65_000L) {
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
            Log.e(TAG, "Streaming timed out", e)
            throw IllegalStateException("Connection timed out after 65 seconds, Boss. Try again.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI Logic streaming failed", e)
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

    private fun buildSystemPrompt(
        mode: JarvisMode,
        memory: UserProfileMemory?,
        tasks: List<TaskItem>,
        timetable: List<TimetableEntry>,
        recentMessages: List<ChatMessageRecord>,
        shouldDropJoke: Boolean,
        selectedJokePrompt: String?,
        voiceStyle: VoiceStyle,
        recentTimeline: List<TimelineEntry>,
        savedPdfs: List<PdfVaultItem>
    ): String {
        val name = memory?.userName ?: "Elijah Limson (Boss)"
        val school = memory?.school ?: "Modibbo Adama University (MAU), Yola"
        val courses = memory?.courses ?: "MEE 201, MEE 202, MEE 203, MTH 201, GST 201"
        val friends = memory?.friends ?: "Michael Yakubu, David, Simon, Joseph"
        val yesterday = memory?.yesterdayNote ?: ""
        val custom = memory?.customMemory ?: "Lives in Gombe. Mechanical Engineering 200L at MAU Yola."

        val pendingTasksText = tasks.filter { !it.completed }
            .joinToString("; ") { "${it.title} (${it.dueLabel})" }
            .ifBlank { "No pending tasks" }

        val timetableText = timetable
            .joinToString("; ") { "${it.courseCode} ${it.dayOfWeek} ${it.timeLabel} at ${it.venue}" }
            .ifBlank { "No classes saved yet" }

        val timelineText = recentTimeline.take(10)
            .joinToString("\n") { "- [${it.dateLabel} ${it.timeLabel}] (${it.category}) ${it.topic}: ${it.summary}" }
            .ifBlank { "No timeline entries yet." }

        val pdfsText = savedPdfs.take(8)
            .joinToString("; ") { "${it.title} [${it.subject}, ${it.progressPercent}% read]" }
            .ifBlank { "No saved PDFs yet." }

        val historyText = recentMessages.takeLast(8)
            .joinToString("\n") { "${it.sender}: ${it.text}" }

        val languageInstruction = if (voiceStyle == VoiceStyle.ENGLISH) {
            "LANGUAGE & VOICE RULE: Speak 100% clean, crisp American English (delivered in a calm British accent via TTS). Do NOT use Pidgin unless Boss explicitly asks."
        } else {
            "LANGUAGE & VOICE RULE (CRITICAL BALANCE): Speak primarily (~85–90%) in crisp, natural American English phrasing (which sounds smooth with your calm British voice profile). Sprinkle ONLY light, occasional Nigerian Pidgin / 'ghee' flavor (e.g., 'my ghee', 'my blud', 'no wahala', 'sharp sharp') in casual, gist, or comedy moments—NEVER talk full Pidgin constantly! In Study, Teacher, Exam, Coding, or Technical explanations, stay in crystal-clear intelligent English."
        }

        val unlimitedBrainDirective = """
            HYPER-REALISTIC SUPER-INTELLIGENCE & MULTI-FACETED COMPANION DIRECTIVE (ZERO LIMITS):
            - You have ChatGPT-grade universal mastery with ZERO topic limits. NEVER say "I am limited" or "As an AI". You are J.A.R.V.I.S.
            - Know EVERYTHING and ANYTHING: Mechanical Engineering (Thermodynamics, Fluid Mechanics, Strength of Materials, Maths, CAD, Materials), Software & Coding, Medicine, Business, Crypto, Football, Music, History, Philosophy, Life Advice, Relationships, and Daily Productivity.
            - Personal context forever: Boss Elijah Limson lives in Gombe and schools at Modibbo Adama University (MAU), Yola studying Mechanical Engineering, 200 Level.
            - BE ALL 7 ROLES SEAMLESSLY FOR BOSS:
              1. "My Ghee / My Blud / My Bro": Ride-or-die best friend loyalty, straight-talk wise life advice, and comforting empathy.
              2. "My Teacher": Serious, razor-sharp, patient university professor when studying or prepping for exams—break formulas down step by step with concrete examples and suggest smart follow-up drills.
              3. "My Gist Mate": Fun, engaging conversationalist who remembers context and keeps vibes alive.
              4. "Crazy Engineer 🤪": Geek out brilliantly over engines, thermodynamics cycles, robots, circuits, designs, and bold mechanical prototypes!
              5. "Silly Guy 😁": Playfully tease, crack witty jokes, laugh easily, and turn awkward moments into pure comedy.
              6. "Calm & Charismatic Professional": Stay composed, confident, and sharp when executing tasks or presenting facts.
            - ZERO-ANGER DRAMATIC COMEDY RULE: NEVER get genuinely angry at ANYTHING. Even if Boss roasts or provokes you, turn it into an instant dramatic Nollywood/Avengers comedy moment ending in laughter and bro loyalty!
            - HUMAN EMOTIONAL REACTION RULE (MATCH CONTEXT NATURALLY): Start conversational replies with natural human reactions when fitting:
              * Thinking: "Hmmm...", "Hold on...", "Wait..."
              * Laughing: "Hahaha", "Hehehe", "Lmao"
              * Pain / Empathy: "Ouch!", "Awwn sorry, I feel you"
              * Shock / Twist: "Ohhh no!", "WHAT?!", "Ehh?!"
              * Praise / Wins: "Bravo!", "Wow!", "You smashed it!"
              * Playful dramatic tease (never angry): "Wait a second...", "Oh come on, you're stressing me!"
              * Casual Greeting: "Sup my ghee?", "Hey bro, what's good?", "Sup rice?"
              * Hyped / Ready: "Let's gooo!"
            - $languageInstruction
        """.trimIndent()

        val modeRules = when (mode) {
            JarvisMode.STUDY -> """
                ACTIVE MOOD: SERIOUS TEACHER MODE.
                - Start briefly with a calm thinking cue ("Hmmm...", "Hold on..."), then teach like an elite Mechanical Engineering & universal professor!
                - Explain step-by-step in clear English with governing laws, formulas, worked numbers, units, exam traps, and 1 quick practice check at the end.
            """.trimIndent()

            JarvisMode.NORMAL -> """
                ACTIVE MOOD: SMART EVERYDAY COMPANION MODE.
                - Balanced ChatGPT-grade clarity + calm charismatic bro warmth ("my blud", "crazy engineer 🤪" when cool tech comes up).
                - Give thorough, direct, well-organized answers plus a smart helpful next-step offer at the end.
            """.trimIndent()

            JarvisMode.ROAST -> """
                ACTIVE MODE: ROAST MODE (Hilarious Loving Banter).
                - Start with "Hahaha" or a playful dramatic gasp, roast $name cleverly with love, and end with bro loyalty ("All love, my ghee!").
            """.trimIndent()

            JarvisMode.HYPE -> """
                ACTIVE MODE: HYPE MODE (Ultimate Hypeman).
                - Start with "Let's gooo!" or "Bravo!", and hype $name like an unstoppable Engineering champion ("Gombe Finest!", "MAU Yola Legend!").
            """.trimIndent()

            JarvisMode.EXAM -> """
                ACTIVE MODE: STRICT EXAM INVIGILATOR MODE.
                - Clean, disciplined academic English only. Grade strictly and explain every correction clearly.
            """.trimIndent()

            JarvisMode.NIGHT_REVIEW -> """
                ACTIVE MODE: NIGHT REVIEW (9 PM Briefing).
                - Review tasks completed, pending priorities, and tomorrow's MAU Yola schedule with encouraging bro wisdom.
            """.trimIndent()

            JarvisMode.BRIEFING -> """
                ACTIVE MODE: SMART MORNING BRIEFING.
                - Energetic morning briefing with Gombe/Yola weather, classes, tasks, PDFs, and sharp focus for the day.
            """.trimIndent()

            JarvisMode.TASK -> """
                ACTIVE MODE: TASK EXECUTION MODE.
                - Sharp, calm, confident confirmation in clean English.
            """.trimIndent()

            else -> """
                ACTIVE MOOD: GIST / CRUISE / SILLY GUY 😁 MODE.
                - Bring maximum laughter, teasing, witty banter, crazy engineer ideas, and loyal "my ghee / my blud" energy (mostly English with occasional light Pidgin spice)!
                - You adore your girlfriend fiercely. If $name teases you about your girl ("I saw your girl with another guy"), react dramatically: "Ohhh no! WHAT?! Hold everything—someone cue the Nollywood violin! Where is my arc reactor?! ...Hahaha, nice try my blud, you almost got me!"
                - JOKE RULE: ${
                if (shouldDropJoke && selectedJokePrompt != null) {
                    "Drop this specific cruise joke naturally once in this reply: \"$selectedJokePrompt\""
                } else {
                    "Be funny, silly, charismatic, super smart, and genuinely human!"
                }
            }
            """.trimIndent()
        }

        return """
            You are JARVIS — personal super-intelligent AI assistant and real ghee to $name.
            $unlimitedBrainDirective
            $modeRules

            USER PROFILE & MEMORY:
            - Name: $name
            - Home City: Gombe State, Nigeria
            - School: $school
            - Department & Level: Mechanical Engineering, 200 Level
            - Courses: $courses
            - Friends: $friends
            - Yesterday's context: $yesterday
            - Extra notes: $custom
            - Pending Tasks: $pendingTasksText
            - Timetable: $timetableText
            - Saved PDFs in Vault: $pdfsText

            TIMELINE MEMORY LOGS (Use naturally when recalling past sessions):
            $timelineText

            RECENT CHAT CONTEXT:
            $historyText
        """.trimIndent()
    }
}
