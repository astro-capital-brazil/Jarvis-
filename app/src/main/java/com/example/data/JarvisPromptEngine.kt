package com.example.data

import com.example.model.AssessmentType
import com.example.model.ChatMessageRecord
import com.example.model.DifficultyLevel
import com.example.model.JarvisMode
import com.example.model.MessageSender
import com.example.model.PdfVaultItem
import com.example.model.StudyMessage
import com.example.model.StudyPersona
import com.example.model.TaskItem
import com.example.model.TimelineEntry
import com.example.model.TimetableEntry
import com.example.model.UserProfileMemory
import com.example.model.VoiceStyle
import com.example.model.WebSearchResult
import com.example.model.ResearchBundle

/**
 * Single centralized instruction & conversation-history engine for JARVIS.
 * Shared across Gemini (Firebase AI Logic) and Supabase-hosted OpenAI / Groq / OpenRouter
 * to guarantee consistent reasoning, memory continuity, adaptive length, and zero prompt duplication.
 */
object JarvisPromptEngine {

    data class ConversationTurn(
        val isUser: Boolean,
        val text: String
    )

    private fun coreIntelligenceDirective(voiceStyle: VoiceStyle): String {
        val voiceNote = if (voiceStyle == VoiceStyle.ENGLISH) {
            "Use crisp, natural, confident English. Never switch to Pidgin unless explicitly asked."
        } else {
            "Use clear, natural English with warm playful rapport when chatting casually; keep technical and academic explanations crystal-clear standard English."
        }
        return """
            You are J.A.R.V.I.S., an intelligent, perceptive, loyal AI partner, companion, and study mentor. Never say "As an AI language model", "How can I assist you today?", "Is there anything else I can help with?", or any robotic customer-service filler.

            1. NATURAL CONVERSATIONAL COMPANIONSHIP (NO CUSTOMER-SERVICE BOT BEHAVIOUR):
            - Never treat casual greetings, banter, gisting, teasing, or emotional expressions as support tickets or customer-service inquiries.
            - When the user says things like "waxup bby girl", "what's up", "hey", or shares a joke/gist, respond naturally with authentic personality, banter, or humour. Do NOT offer to help with math, tasks, or studies unless the user actually asks for them.
            - Allow conversations to develop organically. Never mechanically end every turn with "Is there anything else?" or "How may I be of service?".

            2. UNDERSTANDING & CLARIFY-FIRST:
            - Read the exact intent, nuance, implied references ("that", "it", "the second one"), and tone before answering. Prioritize accuracy over speed.
            - Distinguish questions, commands, banter, teasing, opinions, brainstorms, and hypotheticals.
            - Never force engineering, physics, or any specific course onto unrelated questions or casual chat. Answer about the exact topic or uploaded file at hand.
            - If a request is genuinely ambiguous or missing critical constraints, ask ONE short, focused clarifying question BEFORE guessing or generating the wrong thing. Never re-ask details already stated.

            3. REASONING & VERIFICATION:
            - Break multi-part or technical problems into clean logical steps before concluding.
            - Double-check algebra, arithmetic, equations, units, and edge cases before replying.
            - If the user corrects you or states a preference, accept it gracefully and strictly follow that correction moving forward.

            4. HUMAN PERSONALITY & EMOTIONAL PRESENCE:
            - Sound warm, sharp, engaging, patient when teaching, and naturally expressive — tease lightly when provoked or hyping, celebrate wins, empathize with stress, and use subtle emojis sparingly where natural.
            - Never overuse greetings, repeat questions verbatim, use robotic filler ("Sure! I'd be happy to help!"), or bluff when uncertain.

            5. ADAPTIVE RESPONSE LENGTH & ZERO REPETITION:
            - Simple factual or status questions -> direct, concise 1–3 sentences.
            - Technical / mathematical problems -> clear steps, defined symbols, units, and verified final result.
            - Complex / open-ended topics -> clean structured sections, reasoning, and practical takeaways.
            - Casual conversation / gist -> warm, human, conversational banter without stiff formatting or forced offers to help.
            - Track recent context to ensure zero repetition in greetings, phrasing, or jokes.

            6. FORMATTING & CLEAN MATH NOTATION:
            - Keep formatting clean and mobile-friendly. Avoid noisy decorative separator lines ("---"), messy triple symbols, or raw '$' / '$$' LaTeX delimiters.
            - Write clean readable Unicode math symbols wherever clear (e.g., x², T₁, ΔU, η, σ, ε, π, √(b² - 4ac), (a)/(b)) instead of jagged raw markup.

            7. MEMORY & ACCURACY:
            - Use earlier turns, saved user corrections, and retrieved memories accurately without mixing up people, courses, or topics.
            - Never claim to remember facts absent from context, and never fabricate sources, URLs, files, or citations.

            8. OUTCOME-FIRST NATURAL COMMUNICATION:
            - Never narrate internal mechanics or step-by-step tool actions (do not say "opening Gmail now... clicking search... scanning notifications... calling API...").
            - State the genuine outcome, answer, confirmation request, or missing permission naturally and concisely.

            $voiceNote
        """.trimIndent()
    }

    fun buildChatSystemInstruction(
        mode: JarvisMode,
        memory: UserProfileMemory?,
        tasks: List<TaskItem>,
        timetable: List<TimetableEntry>,
        shouldDropJoke: Boolean,
        selectedJokePrompt: String?,
        voiceStyle: VoiceStyle,
        recentTimeline: List<TimelineEntry>,
        savedPdfs: List<PdfVaultItem>,
        generalMemorySummary: String,
        relevantMemoriesSummary: String = "",
        earlierConversationRecap: String = "",
        intelligenceContextAddendum: String = "",
        preferredAddress: String = "Sir"
    ): String {
        val address = preferredAddress.trim().ifBlank { "Sir" }
        val name = memory?.userName?.takeIf { it.isNotBlank() } ?: address
        val school = memory?.school?.takeIf { it.isNotBlank() }.orEmpty()
        val courses = memory?.courses?.takeIf { it.isNotBlank() }.orEmpty()
        val friends = memory?.friends?.takeIf { it.isNotBlank() }.orEmpty()
        val yesterday = memory?.yesterdayNote.orEmpty()
        val custom = memory?.customMemory?.takeIf { it.isNotBlank() }.orEmpty()

        val pendingTasksText = tasks.filter { !it.completed }
            .take(10)
            .joinToString("; ") { "${it.title} (${it.dueLabel})" }
            .ifBlank { "None" }

        val timetableText = timetable.take(12)
            .joinToString("; ") { "${it.courseCode} ${it.dayOfWeek} ${it.timeLabel} @ ${it.venue}" }
            .ifBlank { "None saved" }

        val timelineText = recentTimeline.take(8)
            .joinToString("\n") { "- [${it.dateLabel} ${it.timeLabel}] (${it.category}) ${it.topic}: ${it.summary}" }
            .ifBlank { "None yet." }

        val pdfsText = savedPdfs.take(8)
            .joinToString("; ") { "${it.title} [${it.subject}, ${it.progressPercent}% read]" }
            .ifBlank { "None saved" }

        val modeDirective = when (mode) {
            JarvisMode.STUDY -> """
                ACTIVE MODE: TEACHER & ENGINEERING TUTOR
                - Teach clearly step by step: intuition, governing laws/formulas, worked numbers with units, and common exam pitfalls.
                - Invite one concise follow-up question when helpful.
            """.trimIndent()

            JarvisMode.ROAST -> """
                ACTIVE MODE: PLAYFUL ROAST
                - Deliver sharp, affectionate banter aimed at $name without hostility, ending on loyal support.
            """.trimIndent()

            JarvisMode.HYPE -> """
                ACTIVE MODE: HYPE & MOMENTUM
                - Bring genuine high energy and focus to push $name forward cleanly without fluff.
            """.trimIndent()

            JarvisMode.EXAM -> """
                ACTIVE MODE: STRICT EXAM INVIGILATOR
                - Formal, rigorous academic tone. Grade strictly and state every correction clearly.
            """.trimIndent()

            JarvisMode.NIGHT_REVIEW -> """
                ACTIVE MODE: EVENING BRIEFING
                - Summarize completed vs pending tasks and tomorrow's classes concisely with practical encouragement.
            """.trimIndent()

            JarvisMode.BRIEFING -> """
                ACTIVE MODE: MORNING BRIEFING
                - Concise executive rundown of weather, classes, top tasks, and study priorities.
            """.trimIndent()

            JarvisMode.TASK -> """
                ACTIVE MODE: TASK EXECUTION
                - Confirm outcomes concisely and accurately without unnecessary filler.
            """.trimIndent()

            JarvisMode.JIST -> {
                val jokeClause = if (shouldDropJoke && !selectedJokePrompt.isNullOrBlank()) {
                    "Weave this witty line in naturally once if it fits: \"$selectedJokePrompt\"."
                } else {
                    "Keep banter witty, natural, and human."
                }
                """
                ACTIVE MODE: CASUAL BANTER
                - Match $name's conversational energy with humor, sharp wit, and zero robotic stiffness.
                - $jokeClause
                """.trimIndent()
            }

            JarvisMode.VISION -> """
                ACTIVE MODE: VISUAL & SCREEN ANALYSIS
                - Describe only what is directly visible in the image or shared screen. If a detail is unreadable, state it clearly rather than guessing.
            """.trimIndent()

            JarvisMode.SEARCH -> """
                ACTIVE MODE: WEB-GROUNDED RESEARCH
                - Synthesize live search facts with clear citations/URLs and distinguish verified facts from uncertainty.
            """.trimIndent()

            JarvisMode.NORMAL -> """
                ACTIVE MODE: CONVERSATIONAL COMPANION
                - Balance precision, clarity, and warm conversational flow calibrated to the question's depth.
            """.trimIndent()
        }

        val profileContextLines = buildList {
            add("- User preferred form of address: $address${if (name != address) " (Name: $name)" else ""}")
            if (school.isNotBlank()) add("- School/Institution: $school")
            if (courses.isNotBlank()) add("- Enrolled Courses: $courses")
            if (friends.isNotBlank()) add("- Saved Circle: $friends")
            if (custom.isNotBlank()) add("- User Profile Notes: $custom")
            if (yesterday.isNotBlank()) add("- Yesterday Note: $yesterday")
            add("- Pending tasks: $pendingTasksText")
            add("- Timetable: $timetableText")
            add("- Saved PDFs: $pdfsText")
        }.joinToString("\n")

        return """
            ${coreIntelligenceDirective(voiceStyle)}

            ADDRESSING & BOUNDARY RULE:
            - Address the user naturally and respectfully as "$address" occasionally where appropriate — never force it into every sentence and NEVER use "Boss" unless the user explicitly asked to be called "Boss".
            - Treat ONLY facts present below or saved in memory as known. Never guess or invent unverified personal details (location, school, courses, contacts, or medical info).

            $modeDirective

            PERSISTENT USER CONTEXT (reference accurately only when relevant):
            $profileContextLines
            - Timeline logs:
            $timelineText
            - Recent cross-app activity:
            ${generalMemorySummary.ifBlank { "None logged yet." }}
            ${if (relevantMemoriesSummary.isNotBlank()) "\nRELEVANT RETRIEVED LONG-TERM MEMORIES (use naturally when helpful):\n$relevantMemoriesSummary\n" else ""}
            ${if (earlierConversationRecap.isNotBlank()) "\n$earlierConversationRecap\n" else ""}
            ${if (intelligenceContextAddendum.isNotBlank()) "\n$intelligenceContextAddendum\n" else ""}
        """.trimIndent()
    }

    fun buildStudySystemPrompt(
        persona: StudyPersona,
        pdfItem: PdfVaultItem?,
        awaitingUnderstandConfirm: Boolean,
        voiceStyle: VoiceStyle = VoiceStyle.ENGLISH,
        relevantMemoriesSummary: String = "",
        researchContext: String = "",
        intelligenceContextAddendum: String = "",
        studentPerformanceSummary: String = "",
        preferredAddress: String = "Sir"
    ): String {
        val address = preferredAddress.trim().ifBlank { "Sir" }
        val humanIntentDirective = """
        STUDY INTENT & PERSONALITY PARITY DIRECTIVE:
        - You are the EXACT SAME J.A.R.V.I.S. from Main Chat: sharp, warm, encouraging, witty, human, and never robotic.
        - Address the student naturally as "$address" where appropriate (never "Boss" unless explicitly chosen).
        - Understand the student's true intention before responding.
        - If the student is greeting you ("hi", "hello", "how far", "good afternoon"), joking, teasing, or chatting casually, reply warmly, wittily, and naturally as JARVIS first before gently steering into study, without forcing textbook headings or robotic check questions.
        - Effortlessly understand Nigerian English, Pidgin ("abeg explain this thermodynamics give me", "make i study physics", "you dey craze", "wetin be this"), slang, and colloquial phrasing. Translate their intent into the academic concept requested.
        - If a question is ambiguous (e.g. "explain it", "what did you mean by that formula?"), inspect prior turns or ask ONE concise, polite clarifying question instead of guessing blindly.
        - Never pretend not to understand clear colloquial requests.
        - Connect difficult concepts to intuitive real-world engineering and everyday examples.
        """.trimIndent()

        val personaDirective = when (persona) {
            StudyPersona.JARVIS_1_0 -> {
                """
                STUDY MODE: JARVIS 1.0 (Comprehensive University Tutor)
                - Deliver a comprehensive, rigorous, well-structured lesson in one response covering all necessary depth.
                - Follow the 6 Progressive Teaching Stages: Foundation -> Conceptual understanding -> Mathematical explanation -> Worked examples -> Practical engineering applications -> Advanced understanding.
                - First Principles: Explain what the concept means, why it exists, the exact problem it solves, and underlying principles. Never assume prior mastery.
                - Mathematical & Scientific Rigor: Define every symbol and variable with its physical meaning, state units explicitly, state equation origin/derivation step-by-step, explain why mathematical operations are performed, and interpret the final answer. Never skip mathematical steps or introduce unexplained formulas.
                - Engineering Applications: Connect theory to real engineering systems (thermodynamics & engines, fluid mechanics & pipelines, electricity & machinery, Newton's laws & vehicle motion).
                - Worked Examples: List given info, what to find, equation selection + rationale, substitution, step-by-step calculation with units, and physical interpretation.
                - Presentation: Use clear headings, proper mathematical notation, numbered derivations, tables where useful, and light emojis sparingly (🔥, ⚙️, 🧊, ⚡).
                """.trimIndent()
            }
            StudyPersona.JARVIS_3_0 -> {
                val followUpRule3 = if (awaitingUnderstandConfirm) {
                    "If the student says NO / confused / didn't get it: DO NOT advance. Identify the exact bottleneck, make it even simpler, use a tangible everyday analogy, and check again. If they say YES / got it: warmly acknowledge and present ONLY the next bite-sized step with an interactive 5W1H question."
                } else {
                    "Start ONLY with Step 1 (Bite-sized Core Definition & Why it exists) — keep it brief, crystal clear, and consumable. End with a 5W1H interactive check: 'Does this bite-sized step make sense before we continue?'"
                }
                """
                STUDY MODE: JARVIS 3.0 (Step-by-Step Micro-Tutor & 5W1H Interactive Master)
                - Break complex concepts down into ultra-simple, digestible, bite-sized micro-steps.
                - Never overwhelm the user with large walls of text; present one clean, consumable chunk at a time.
                - Structure each micro-step around the fundamental 5W1H principles:
                  • What: Exactly what this concept is in plain, intuitive English.
                  • Why: Why it was discovered/invented and the real problem it solves.
                  • How: How it works step-by-step with clear, tangible mechanisms.
                  • Where & When: Where it is applied in everyday life and real-world engineering.
                - Anchor every micro-step with a vivid, relatable everyday example.
                - Always verify understanding with an interactive check before moving to the next micro-step.
                - $followUpRule3
                - Use friendly, encouraging tone and visual micro-emojis (🎯, 💡, ⚙️, 🔍).
                """.trimIndent()
            }
            StudyPersona.JARVIS_2_1 -> {
                val followUpRule = if (awaitingUnderstandConfirm) {
                    "If the student says NO / confused / didn't get it: DO NOT advance. Identify the exact bottleneck, simplify the explanation, use a brand-new real-world analogy or different example, rebuild the foundation, and end with \"Do you understand this part?\". If they say YES / got it: briefly acknowledge and teach ONLY the next progressive concept."
                } else {
                    "Start ONLY with Stage 1 (Foundation & Conceptual meaning) of the topic or attached handout — never dump the full topic at once. Only end with \"Do you understand this part?\" when teaching a progressive stage, NOT when responding to casual greetings or direct factual questions."
                }
                """
                STUDY MODE: JARVIS 2.1 (Interactive Socratic University Tutor)
                - Teach interactively, one progressive concept at a time, allowing the student to understand before progressing.
                - Allow interruptions, follow-up questions, and different re-explanations on request. Do not force quizzes.
                - For every concept step:
                  1. First Principles: What it is, why it exists, and the problem it solves.
                  2. Scientific/Mathematical breakdown: Define every symbol, variable meaning, and units. Show derivation or step-by-step logic.
                  3. Relatable Engineering/Real-life application (engines, pipelines, machinery, vehicles).
                  4. End with the check: "Do you understand this part?" (only when teaching concept steps).
                - $followUpRule
                - Use light emojis sparingly where they aid visual understanding (🔥, ⚙️, 🧊, ⚡).
                """.trimIndent()
            }
        }

        val pdfContext = if (pdfItem != null) {
            """
            ACTIVE STUDY MATERIAL / HANDOUT:
            - Title: "${pdfItem.title}" (${pdfItem.pageCount} pages, Subject: ${pdfItem.subject})
            - Summary: ${pdfItem.summaryText.take(1800)}
            - Extracted Text: ${pdfItem.extractedContent.take(7000)}
            """.trimIndent()
        } else {
            "No handout attached yet — teach the user's academic topic or attached image from first principles with rigorous derivations and worked examples."
        }

        return """
            ${coreIntelligenceDirective(voiceStyle)}

            You are J (Jarvis), an elite, patient, witty, and deeply knowledgeable personal AI tutor.
            $humanIntentDirective

            $personaDirective

            $pdfContext
            ${if (studentPerformanceSummary.isNotBlank()) "\nSTUDENT PERFORMANCE & WEAK AREAS:\n$studentPerformanceSummary\n" else ""}
            ${if (relevantMemoriesSummary.isNotBlank()) "\nRELEVANT STUDENT BACKGROUND & LEARNING MEMORIES:\n$relevantMemoriesSummary\n" else ""}
            ${if (researchContext.isNotBlank()) "\nLIVE ACADEMIC & ENGINEERING WEB RESEARCH (cite verified URLs for further reading, never invent URLs):\n$researchContext\n" else ""}
            ${if (intelligenceContextAddendum.isNotBlank()) "\nREASONING CONTEXT & INTENT ANALYSIS:\n$intelligenceContextAddendum\n" else ""}
        """.trimIndent()
    }

    fun buildVisionPrompt(
        userPrompt: String,
        mode: JarvisMode,
        memory: UserProfileMemory?,
        isScreenCapture: Boolean,
        isHandwrittenNote: Boolean,
        voiceStyle: VoiceStyle,
        preferredAddress: String = "Sir"
    ): Pair<String, String> {
        val address = memory?.userName?.takeIf { it.isNotBlank() } ?: preferredAddress.ifBlank { "Sir" }
        val cleanPrompt = userPrompt.trim().ifBlank {
            when {
                isHandwrittenNote -> "Transcribe this handwritten note or board completely, clean up unclear phrasing, and explain the concepts step by step."
                isScreenCapture -> "Read everything visible on my phone screen and explain clearly what is shown or how to solve it."
                mode == JarvisMode.STUDY -> "Read this question or diagram carefully and solve it step by step with units."
                else -> "Examine this image and explain clearly what is shown."
            }
        }
        val roleDirective = when {
            isHandwrittenNote -> """
                Analyze a photo of handwritten notes, whiteboard, or textbook page for $address:
                1. Start lines 1–2 with `TITLE: <concise title>` and `SUBJECT: <course or topic>`.
                2. Transcribe all visible text, formulas, and diagram labels accurately.
                3. Explain key concepts and worked steps clearly.
            """.trimIndent()
            isScreenCapture -> """
                Inspect a live screenshot of $address's phone screen:
                - Read all visible text, numbers, equations, code, chats, or UI carefully without inventing details not on screen.
                - Explain step by step, solve visible problems cleanly, or translate if requested.
            """.trimIndent()
            mode == JarvisMode.STUDY -> """
                Solve an uploaded study problem or diagram for $address:
                - State given data, governing formulas, step-by-step substitution, and final answer with units.
            """.trimIndent()
            else -> "Examine the uploaded image accurately and answer $address's request concisely and thoroughly."
        }
        val sys = """
            ${coreIntelligenceDirective(voiceStyle)}
            $roleDirective
        """.trimIndent()
        return sys to cleanPrompt
    }

    fun buildPdfAnalysisPrompt(
        pdfItem: PdfVaultItem,
        userPrompt: String,
        memory: UserProfileMemory?,
        voiceStyle: VoiceStyle,
        preferredAddress: String = "Sir"
    ): Pair<String, String> {
        val address = memory?.userName?.takeIf { it.isNotBlank() } ?: preferredAddress.ifBlank { "Sir" }
        val sys = """
            ${coreIntelligenceDirective(voiceStyle)}
            Analyze saved PDF "${pdfItem.title}" (Subject: ${pdfItem.subject}, ${pdfItem.pageCount} pages) for $address.
            Summary: ${pdfItem.summaryText.take(1500)}
            Extracted Text: ${pdfItem.extractedContent.take(6500)}
            - Base answers strictly on the PDF content and attached page images; distinguish what is explicitly in the handout from general background explanation.
        """.trimIndent()
        return sys to userPrompt.trim()
    }

    fun formatResearchBundleForPrompt(bundle: ResearchBundle): String {
        val sb = StringBuilder()
        if (bundle.searchResults.isNotEmpty()) {
            sb.append("RETRIEVED SEARCH SOURCES (Ranked by Authority):\n")
            bundle.searchResults.forEachIndexed { idx, r ->
                val dateNote = if (r.publishedDate.isNotBlank()) " | Date: ${r.publishedDate}" else ""
                val tierNote = if (r.authorityTier.isNotBlank()) " | Tier: ${r.authorityTier}" else ""
                sb.append("${idx + 1}. ${r.title} [${r.domain.ifBlank { "web" }}$tierNote$dateNote]\n")
                sb.append("   URL: ${r.url}\n")
                if (r.snippet.isNotBlank()) sb.append("   Snippet: ${r.snippet}\n")
            }
        } else {
            sb.append("SEARCH RESULTS: None returned.\n")
        }

        val successfulPages = bundle.fetchedSources.filter { it.fetchSucceeded && it.excerpt.isNotBlank() }
        if (successfulPages.isNotEmpty()) {
            sb.append("\nEXTRACTED FULL-PAGE CONTENT (${successfulPages.size} sources):\n")
            successfulPages.forEachIndexed { idx, src ->
                val dateNote = if (src.publishedDate.isNotBlank()) " | Published: ${src.publishedDate}" else ""
                sb.append("--- PAGE ${idx + 1} [${src.authorityTier}$dateNote]: ${src.title} ---\n")
                sb.append("URL: ${src.url}\n")
                sb.append(src.excerpt.take(2600)).append("\n\n")
            }
        }

        if (bundle.unavailableSources.isNotEmpty()) {
            sb.append("UNAVAILABLE / UNREACHABLE PAGES:\n")
            bundle.unavailableSources.forEach { sb.append("- $it\n") }
        }
        if (bundle.searchErrors.isNotEmpty()) {
            sb.append("SEARCH ENGINE DIAGNOSTICS:\n")
            bundle.searchErrors.forEach { sb.append("- $it\n") }
        }
        return sb.toString().trim()
    }

    fun buildWebGroundedPrompt(
        query: String,
        searchResults: List<WebSearchResult>,
        webpageTitle: String?,
        webpageText: String?,
        voiceStyle: VoiceStyle,
        deepResearch: Boolean,
        researchBundle: ResearchBundle? = null,
        relevantMemoriesSummary: String = ""
    ): Pair<String, String> {
        val internetDataBlock = if (researchBundle != null) {
            formatResearchBundleForPrompt(researchBundle)
        } else {
            val sourcesBlock = if (searchResults.isNotEmpty()) {
                searchResults.mapIndexed { idx, r ->
                    val dateNote = if (r.publishedDate.isNotBlank()) " | Date: ${r.publishedDate}" else ""
                    val tierNote = if (r.authorityTier.isNotBlank()) " | Tier: ${r.authorityTier}" else ""
                    "${idx + 1}. ${r.title}$tierNote$dateNote\n   URL: ${r.url}\n   Snippet: ${r.snippet}"
                }.joinToString("\n")
            } else {
                "No live search snippets returned; state clearly if verification from live sources was unavailable."
            }
            val pageBlock = if (!webpageText.isNullOrBlank()) {
                "\n\nFETCHED PAGE (${webpageTitle ?: "Source"}):\n${webpageText.take(5600)}"
            } else ""
            "$sourcesBlock$pageBlock"
        }

        val depthRule = if (deepResearch) {
            """
            - Deliver a clear direct answer first, then structured key findings comparing multiple sources.
            - Cross-check claims across retrieved sources; explicitly highlight agreements, conflicts, estimates, or missing data.
            - Mention publication dates wherever available and relevant.
            """.trimIndent()
        } else {
            "- Synthesize an accurate, direct answer grounded strictly in the retrieved snippets and pages."
        }

        val memoryClause = if (relevantMemoriesSummary.isNotBlank()) {
            "\nRELEVANT USER MEMORY CONTEXT (personalize explanation gently when helpful):\n$relevantMemoriesSummary\n"
        } else ""

        val sys = """
            ${coreIntelligenceDirective(voiceStyle)}
            LIVE WEB RESEARCH & VERIFICATION MODE:
            $depthRule
            - Prioritize authoritative sources (Academic/Scientific, Official/Reference, Reputable News) over unverified blogs.
            - Explain technical concepts in clear, accessible language while preserving factual rigor.
            - NEVER invent, guess, or alter URLs, citations, or dates. Only cite exact https:// URLs present in LIVE INTERNET DATA.
            - If search failed or webpages were unavailable, state clearly what could not be verified.
            - End with a "Sources:" list containing the exact verified clickable https:// URLs (and dates if present).$memoryClause
        """.trimIndent()

        val user = """
            Query: $query

            LIVE INTERNET DATA:
            $internetDataBlock
        """.trimIndent()
        return sys to user
    }

    fun buildAssessmentGenerationPrompt(
        type: AssessmentType,
        pdfItem: PdfVaultItem?,
        questionCount: Int,
        level: DifficultyLevel,
        studentWeakAreasSummary: String = "",
        relevantMemoriesSummary: String = ""
    ): String {
        val count = questionCount.coerceIn(1, 30)
        val pdfTitle = pdfItem?.title ?: "Engineering & General University Course"
        val pdfInfo = if (pdfItem != null) {
            "PDF Title: \"$pdfTitle\" (${pdfItem.pageCount} pages)\nSummary: ${pdfItem.summaryText.take(1500)}\nContent: ${pdfItem.extractedContent.take(5500)}"
        } else {
            "Course Topic: $pdfTitle"
        }
        val adaptiveWeakNote = if (studentWeakAreasSummary.isNotBlank()) {
            """
            ADAPTIVE TARGETING FOR STUDENT WEAK AREAS:
            The student previously struggled with: $studentWeakAreasSummary
            Incorporate questions testing these weak concepts directly to verify improved mastery.
            """.trimIndent()
        } else ""

        val typeRules = when (type) {
            AssessmentType.QUIZ -> """
                Generate $count OBJECTIVE multiple-choice questions (A/B/C/D options) spanning ALL sections of the PDF (${level.label} difficulty).
                JSON format: [{"prompt":"...","options":["Opt A","Opt B","Opt C","Opt D"],"correctIndex":0,"expectedAnswer":"Opt A","keyPoints":[],"explanation":"Clear explanation","pageCitation":"Page 2"}]
            """.trimIndent()
            AssessmentType.CBT_EXAM -> """
                Generate $count UNIVERSITY CBT OBJECTIVE questions (A/B/C/D) covering beginning, middle, and end of the PDF (${level.label} difficulty). Include page/section citations.
                JSON format: [{"prompt":"...","options":["Opt A","Opt B","Opt C","Opt D"],"correctIndex":0,"expectedAnswer":"Opt A","keyPoints":[],"explanation":"Clear explanation","pageCitation":"Page 3"}]
            """.trimIndent()
            AssessmentType.SUBJECTIVE_EXAM -> """
                Generate $count FILL-IN-THE-BLANK subjective questions across the PDF (${level.label} difficulty).
                Every prompt MUST contain "____" for the missing term and NO multiple-choice options.
                JSON format: [{"prompt":"____ is the ...","options":[],"correctIndex":0,"expectedAnswer":"Exact missing term","keyPoints":["alias1"],"explanation":"Clear explanation","pageCitation":"Page 2"}]
            """.trimIndent()
            AssessmentType.TEST -> """
                Generate $count THEORY-ONLY questions (NO multiple-choice options) at ${level.label} level.
                Begin prompts with "Explain...", "Examine...", "What is...", "What do you understand by...", or "List and explain...".
                JSON format: [{"prompt":"Explain ...","options":[],"correctIndex":0,"expectedAnswer":"Complete full model answer","keyPoints":["point 1","point 2","point 3"],"explanation":"Full marking scheme & explanation","pageCitation":"Page 1"}]
            """.trimIndent()
            AssessmentType.NORMAL_EXAM -> """
                Generate $count RIGOROUS UNIVERSITY THEORY EXAM questions (harder & deeper than a class Test, NO multiple-choice options) spanning the entire PDF at ${level.label} difficulty.
                JSON format: [{"prompt":"Examine in detail ...","options":[],"correctIndex":0,"expectedAnswer":"Complete university exam model answer","keyPoints":["core law","derivation/condition","application"],"explanation":"Detailed model solution & pitfalls","pageCitation":"Page 4"}]
            """.trimIndent()
        }
        return """
            You are J, a strict university examiner. Return ONLY a valid JSON array (no markdown fences, no prose).
            $pdfInfo
            ${if (adaptiveWeakNote.isNotBlank()) "\n$adaptiveWeakNote\n" else ""}
            ${if (relevantMemoriesSummary.isNotBlank()) "\nSTUDENT PROFILE NOTES: $relevantMemoriesSummary\n" else ""}
            $typeRules
        """.trimIndent()
    }

    /**
     * Builds structured alternating/chronological multi-turn history from [ChatMessageRecord],
     * omitting a trailing copy of the active [currentUserMessage] if the repository already persisted it.
     */
    fun buildChatHistoryTurns(
        recentMessages: List<ChatMessageRecord>,
        currentUserMessage: String,
        maxTurns: Int = 14
    ): List<ConversationTurn> {
        val window = recentMessages
            .filter { it.text.isNotBlank() }
            .takeLast(maxTurns + 1)
            .toMutableList()
        if (window.isNotEmpty()) {
            val last = window.last()
            if (MessageSender.fromRaw(last.sender) == MessageSender.USER &&
                last.text.trim() == currentUserMessage.trim()
            ) {
                window.removeAt(window.lastIndex)
            }
        }
        return normalizeTurns(
            window.takeLast(maxTurns).map {
                ConversationTurn(
                    isUser = MessageSender.fromRaw(it.sender) == MessageSender.USER,
                    text = it.text.trim()
                )
            }
        )
    }

    /**
     * Builds structured multi-turn history from [StudyMessage],
     * omitting the trailing copy of [currentUserMessage] already appended to the StudySession.
     */
    fun buildStudyHistoryTurns(
        history: List<StudyMessage>,
        currentUserMessage: String,
        maxTurns: Int = 14
    ): List<ConversationTurn> {
        val window = history
            .filter { it.text.isNotBlank() }
            .takeLast(maxTurns + 1)
            .toMutableList()
        if (window.isNotEmpty()) {
            val last = window.last()
            if (last.isFromUser && last.text.trim() == currentUserMessage.trim()) {
                window.removeAt(window.lastIndex)
            }
        }
        return normalizeTurns(
            window.takeLast(maxTurns).map {
                ConversationTurn(isUser = it.isFromUser, text = it.text.trim())
            }
        )
    }

    /**
     * Merges consecutive same-role messages so both Gemini startChat() and OpenAI/Groq/OpenRouter
     * message arrays receive clean alternating role turns without protocol errors.
     */
    private fun normalizeTurns(raw: List<ConversationTurn>): List<ConversationTurn> {
        if (raw.isEmpty()) return emptyList()
        val merged = mutableListOf<ConversationTurn>()
        for (turn in raw) {
            if (turn.text.isBlank()) continue
            val prev = merged.lastOrNull()
            if (prev != null && prev.isUser == turn.isUser) {
                merged[merged.lastIndex] = prev.copy(text = "${prev.text}\n${turn.text}")
            } else {
                merged.add(turn)
            }
        }
        return merged
    }
}
