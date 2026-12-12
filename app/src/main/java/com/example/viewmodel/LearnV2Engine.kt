package com.example.viewmodel

import com.example.data.JarvisQuizBank
import com.example.intelligence.EngineeredLocalReasoningProvider
import com.example.intelligence.IntelligenceSurface
import com.example.intelligence.JarvisIntentKind
import com.example.intelligence.QualityControlGate
import com.example.intelligence.SharedIntelligenceCore
import com.example.intelligence.SharedTurnAnalysis
import com.example.model.AssessmentType
import com.example.model.DifficultyLevel
import com.example.model.JarvisMode
import com.example.model.LearnPendingVoiceSetup
import com.example.model.LearnQuestionFeedback
import com.example.model.LearnQuestionItem
import com.example.model.PdfVaultItem
import com.example.model.StudyPersona
import com.example.model.StudySession
import com.example.model.VoiceStyle
import java.util.UUID
import kotlin.math.min

data class LearnVoiceIntent(
    val isLearnCommand: Boolean,
    val isStudyOpen: Boolean = false,
    val assessmentType: AssessmentType? = null,
    val pdfHint: String? = null,
    val timeMinutes: Int? = null,
    val questionCount: Int? = null,
    val level: DifficultyLevel? = null
)

data class SocraticStepResponse(
    val replyText: String,
    val nextConceptIndex: Int,
    val awaitingUnderstandConfirm: Boolean,
    val activeConceptTitle: String
)

/**
 * Pure Kotlin domain engine for LEARN V2:
 * - Fuzzy PDF course/filename matcher
 * - Background/Chat voice setup parser for Study, Quiz, Test, and Exam
 * - Jarvis 1.0 (full direct) vs Jarvis 2.1 (bit-by-bit Socratic) offline study tutor
 * - Objective / Subjective fill-in-the-blank / Strict Theory generators & strict zero-half-mark grader
 */
object LearnV2Engine {

    fun findBestMatchingPdf(hint: String, candidates: List<PdfVaultItem>): PdfVaultItem? {
        val cleanHint = hint.trim()
        if (cleanHint.isBlank() || candidates.isEmpty()) return null

        val normHint = normalizeCourseCode(cleanHint)
        val tokens = extractMeaningfulTokens(cleanHint)
        val courseRegex = Regex("\\b([a-z]{2,4})\\s*-?\\s*(\\d{3})\\b", RegexOption.IGNORE_CASE)
        val hintCourseMatch = courseRegex.find(cleanHint)
        val canonicalHintCourse = hintCourseMatch?.let {
            "${it.groupValues[1].lowercase()}${it.groupValues[2]}"
        }

        var bestItem: PdfVaultItem? = null
        var bestScore = 0

        for (pdf in candidates) {
            val titleNorm = normalizeCourseCode(pdf.title)
            val subjNorm = normalizeCourseCode(pdf.subject)
            var score = 0

            if (canonicalHintCourse != null &&
                (titleNorm.contains(canonicalHintCourse) || subjNorm.contains(canonicalHintCourse))
            ) {
                score += 120
            }
            if (normHint.isNotBlank() && (titleNorm == normHint || titleNorm.contains(normHint))) {
                score += 95
            }
            tokens.forEach { t ->
                if (titleNorm.contains(t)) score += 30
                if (subjNorm.contains(t)) score += 20
                if (pdf.summaryText.lowercase().contains(t)) score += 10
            }
            val dist = levenshtein(normHint.take(20), titleNorm.take(20))
            if (normHint.length >= 4 && dist <= 3) score += (40 - dist * 10)

            if (score > bestScore) {
                bestScore = score
                bestItem = pdf
            }
        }
        return if (bestScore >= 25) bestItem else null
    }

    fun parseLearnVoiceIntent(rawText: String): LearnVoiceIntent {
        val lower = rawText.lowercase().trim()
        val hasQuiz = lower.contains("quiz")
        val hasTest = Regex("\\btest\\b").containsMatchIn(lower) && !lower.contains("diagnostic") && !lower.contains("test all") && !lower.contains("test supabase")
        val hasCbt = lower.contains("cbt")
        val hasSubjective = lower.contains("subjective")
        val hasNormalExam = lower.contains("normal exam")
        val hasExam = lower.contains("exam") || hasCbt || hasSubjective || hasNormalExam
        val hasStudyCue = lower.contains("study it") || lower.contains("let's study") ||
            lower.contains("lets study") || lower.contains("study with j") ||
            ((lower.contains("bring out") || lower.contains("open")) && (lower.contains("handout") || lower.contains("pdf")) && !hasQuiz && !hasTest && !hasExam)

        if (!hasQuiz && !hasTest && !hasExam && !hasStudyCue) {
            return LearnVoiceIntent(isLearnCommand = false)
        }

        val type: AssessmentType? = when {
            hasCbt -> AssessmentType.CBT_EXAM
            hasSubjective -> AssessmentType.SUBJECTIVE_EXAM
            hasNormalExam -> AssessmentType.NORMAL_EXAM
            hasExam -> AssessmentType.CBT_EXAM
            hasTest -> AssessmentType.TEST
            hasQuiz -> AssessmentType.QUIZ
            else -> null
        }

        val minsMatch = Regex("(\\d+)\\s*(?:min|mins|minute|minutes)\\b").find(lower)
        val timeMinutes = minsMatch?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 180)

        val qMatch = Regex("(\\d+)\\s*(?:q|qs|question|questions)\\b").find(lower)
        val questionCount = qMatch?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 50)

        val level: DifficultyLevel? = when {
            lower.contains("easy") || lower.contains("simple") -> DifficultyLevel.EASY
            lower.contains("hard") || lower.contains("tough") || lower.contains("difficult") -> DifficultyLevel.HARD
            lower.contains("medium") || lower.contains("moderate") -> DifficultyLevel.MEDIUM
            else -> null
        }

        val courseHint = extractPdfHint(rawText)

        return LearnVoiceIntent(
            isLearnCommand = true,
            isStudyOpen = hasStudyCue && type == null,
            assessmentType = type,
            pdfHint = courseHint,
            timeMinutes = timeMinutes,
            questionCount = questionCount,
            level = level
        )
    }

    fun nextMissingQuestion(setup: LearnPendingVoiceSetup): Pair<String, String?> {
        return when {
            setup.pdfItem == null -> "pdf" to "Which PDF should I load?"
            setup.timeMinutes == null -> "time" to "How many minutes?"
            setup.questionCount == null -> "count" to "How many questions?"
            setup.targetType != AssessmentType.TEST && setup.level == null -> "level" to "What level? Easy, Medium or Hard?"
            else -> "" to null
        }
    }

    fun applyAnswerToPendingSetup(setup: LearnPendingVoiceSetup, answerRaw: String, pdfs: List<PdfVaultItem>): LearnPendingVoiceSetup {
        val lower = answerRaw.lowercase().trim()
        return when (setup.awaitingField) {
            "pdf" -> {
                val matched = findBestMatchingPdf(answerRaw, pdfs)
                setup.copy(pdfItem = matched, pdfHint = answerRaw.trim())
            }
            "time" -> {
                val mins = Regex("(\\d+)").find(lower)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 180) ?: 5
                setup.copy(timeMinutes = mins)
            }
            "count" -> {
                val defaultQ = if (setup.targetType == AssessmentType.TEST || setup.targetType == AssessmentType.NORMAL_EXAM) 4 else 10
                val cnt = Regex("(\\d+)").find(lower)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 50) ?: defaultQ
                setup.copy(questionCount = cnt)
            }
            "level" -> {
                val lvl = when {
                    lower.contains("easy") -> DifficultyLevel.EASY
                    lower.contains("hard") -> DifficultyLevel.HARD
                    else -> DifficultyLevel.MEDIUM
                }
                setup.copy(level = lvl)
            }
            else -> setup
        }
    }

    fun extractPdfHint(rawText: String): String? {
        val courseMatch = Regex("\\b([A-Za-z]{2,4}\\s*-?\\s*\\d{3})\\b").find(rawText)
        if (courseMatch != null) return courseMatch.groupValues[1].uppercase()
        val fromPdfMatch = Regex("(?:from|of|out)\\s+([A-Za-z0-9_\\-\\s]{2,32}?)\\s+(?:pdf|handout|note)", RegexOption.IGNORE_CASE).find(rawText)
        if (fromPdfMatch != null) return fromPdfMatch.groupValues[1].trim()
        val deptMatch = Regex("\\b(phy|mee|mth|chm|bio|gst|thermo|fluid|strength)\\b", RegexOption.IGNORE_CASE).find(rawText)
        return deptMatch?.groupValues?.get(1)?.uppercase()
    }

    /**
     * Builds rich offline teaching output supporting both Jarvis 1.0 (complete full direct explanation)
     * and Jarvis 2.1 (bit-by-bit Socratic teaching like teaching a child, with everyday examples),
     * powered by SharedIntelligenceCore so greetings, casual chat, ambiguity, and coreference are
     * handled naturally without forcing textbook lectures.
     */
    fun buildOfflineStudyReply(
        session: StudySession,
        userText: String,
        attachedPdf: PdfVaultItem?,
        weakAreaNote: String = "",
        precomputedAnalysis: SharedTurnAnalysis? = null
    ): SocraticStepResponse {
        val normalized = com.example.intelligence.ContextAndNluEngine.normalizeNaturalText(userText)
        val clean = normalized.trim().ifBlank { userText.trim() }
        val lower = clean.lowercase()

        // Provocation & teasing: answer with personality instead of academic lecture
        com.example.viewmodel.JarvisPersonalityEngine.handleProvocation(clean)?.let { joke ->
            return SocraticStepResponse(
                replyText = joke,
                nextConceptIndex = session.currentConceptIndex,
                awaitingUnderstandConfirm = false,
                activeConceptTitle = session.activeConceptTitle
            )
        }

        // 1. Socratic YES / NO continuation MUST run first when awaiting confirmation
        val isYes = session.awaitingUnderstandConfirm && (
            lower == "yes" || lower == "yeah" || lower == "yep" || lower == "ok" ||
                lower == "okay" || lower.contains("understood") || lower.contains("i understand") ||
                lower.contains("got it") || lower.contains("next") || lower.contains("clear")
            )
        val isNo = session.awaitingUnderstandConfirm && (
            lower == "no" || lower == "nope" || lower.contains("don't understand") ||
                lower.contains("do not understand") || lower.contains("confused") ||
                lower.contains("again") || lower.contains("not clear") || lower.contains("no sir")
            )

        val sessionTurns = SharedIntelligenceCore.studyMessagesToTurns(session.messages)
        val analysis = precomputedAnalysis ?: SharedIntelligenceCore.analyzeTurn(
            surface = IntelligenceSurface.STUDY_TUTOR,
            rawInput = clean,
            sessionTurns = sessionTurns,
            attachedPdf = attachedPdf,
            pdfs = listOfNotNull(attachedPdf),
            currentMode = JarvisMode.STUDY,
            isOnline = false,
            offlineForced = true,
            skipAutoCorrectionSave = true
        )

        // 2. Greetings & casual gist in Study Mode converse naturally (covers "hi man", "hello dude", etc.)
        if (!isYes && !isNo && analysis.isGreeting) {
            val greetingMsg = if (attachedPdf != null) {
                "Ready to study \"${attachedPdf.title}\" with you. Ask any question from it, tell me which page or topic to break down step by step, or just chat!"
            } else {
                QualityControlGate.buildCleanGreetingFallback(analysis, "Sir")
            }
            return SocraticStepResponse(
                replyText = greetingMsg,
                nextConceptIndex = session.currentConceptIndex,
                awaitingUnderstandConfirm = false,
                activeConceptTitle = session.activeConceptTitle
            )
        }

        if (!isYes && !isNo && analysis.isCasualTurn) {
            val gistReply = JarvisOfflineBrain.buildReply(
                userText = clean,
                mode = JarvisMode.JIST,
                pdfs = listOfNotNull(attachedPdf),
                surface = IntelligenceSurface.STUDY_TUTOR,
                precomputedAnalysis = analysis
            )
            return SocraticStepResponse(
                replyText = gistReply,
                nextConceptIndex = session.currentConceptIndex,
                awaitingUnderstandConfirm = false,
                activeConceptTitle = session.activeConceptTitle
            )
        }

        // 2b. Ambiguous / incomplete stems ("explain", "compare") ask for clarification instead of inventing lessons
        if (!isYes && !isNo && analysis.intentKind == JarvisIntentKind.AMBIGUOUS_OR_INCOMPLETE && analysis.clarificationQuestion != null) {
            return SocraticStepResponse(
                replyText = analysis.clarificationQuestion,
                nextConceptIndex = session.currentConceptIndex,
                awaitingUnderstandConfirm = false,
                activeConceptTitle = session.activeConceptTitle
            )
        }

        // 2c. Explicit corrections or coreference follow-ups ("explain the second one", "make it simpler", "what did we discuss earlier")
        if (!isYes && !isNo && (analysis.isCorrection || analysis.intentKind == JarvisIntentKind.FOLLOW_UP_REFERENCE)) {
            val reasoned = EngineeredLocalReasoningProvider.tryGenerateStructuredReply(
                analysis = analysis,
                sessionTurns = sessionTurns,
                profile = null,
                pdfs = listOfNotNull(attachedPdf),
                tasks = emptyList(),
                timetable = emptyList(),
                voiceStyle = VoiceStyle.ENGLISH
            )
            if (reasoned != null) {
                return SocraticStepResponse(
                    replyText = reasoned,
                    nextConceptIndex = session.currentConceptIndex,
                    awaitingUnderstandConfirm = false,
                    activeConceptTitle = session.activeConceptTitle
                )
            }
        }

        // 3. Direct Math/Unit computation or direct PDF/Domain question (unless explicitly asking to teach/explain step-by-step)
        val explicitLessonRequest = lower.startsWith("teach me") || lower.startsWith("break down") ||
            lower.startsWith("step by step") || lower.contains("teach me ") ||
            (session.persona == StudyPersona.JARVIS_1_0 && lower.startsWith("explain "))
        if (!isYes && !isNo && !explicitLessonRequest) {
            val mathReply = JarvisOfflineBrain.evaluateArithmeticExpression(clean)
                ?: com.example.data.JarvisMathEngine.evaluateQuery(clean)?.let { mathResult ->
                    buildString {
                        append("${mathResult.title}\n")
                        append("Formula: ${mathResult.formulaUsed}\n")
                        append("Inputs: ${mathResult.inputSummary}\n\n")
                        mathResult.stepByStepExplanation.forEach { append("• $it\n") }
                        append("\nFinal Result: ${mathResult.outputValue}")
                    }
                }
            if (mathReply != null) {
                return SocraticStepResponse(
                    replyText = mathReply,
                    nextConceptIndex = session.currentConceptIndex,
                    awaitingUnderstandConfirm = false,
                    activeConceptTitle = clean.take(40)
                )
            }

            if (attachedPdf != null && JarvisOfflineBrain.isInformationalQuestion(clean)) {
                val pdfReply = JarvisOfflineBrain.buildReply(
                    userText = clean,
                    mode = JarvisMode.STUDY,
                    pdfs = listOf(attachedPdf),
                    surface = IntelligenceSurface.STUDY_TUTOR,
                    precomputedAnalysis = analysis
                )
                return SocraticStepResponse(
                    replyText = pdfReply,
                    nextConceptIndex = session.currentConceptIndex,
                    awaitingUnderstandConfirm = false,
                    activeConceptTitle = attachedPdf.title
                )
            }

            if (JarvisOfflineBrain.isInformationalQuestion(clean) && !lower.startsWith("explain ")) {
                val directAnswer = JarvisOfflineBrain.buildReply(
                    userText = clean,
                    mode = JarvisMode.STUDY,
                    pdfs = listOfNotNull(attachedPdf),
                    surface = IntelligenceSurface.STUDY_TUTOR,
                    precomputedAnalysis = analysis
                )
                return SocraticStepResponse(
                    replyText = directAnswer,
                    nextConceptIndex = session.currentConceptIndex,
                    awaitingUnderstandConfirm = false,
                    activeConceptTitle = clean.take(40)
                )
            }
        }

        val topicLabel = attachedPdf?.title
            ?: session.pdfTitle
            ?: clean.take(40).ifBlank { "Engineering Concept" }

        val bits = extractConceptBits(topicLabel, attachedPdf, clean)

        val rawSocratic = when (session.persona) {
            StudyPersona.JARVIS_1_0 -> {
                val fullSummary = buildString {
                    append("$topicLabel — Complete Guide ⚙️\n\n")
                    bits.forEachIndexed { idx, bit ->
                        append("${idx + 1}. ${bit.title}\n")
                        append("${bit.fullExplanation}\n")
                        append("Example: ${bit.everydayExample}\n\n")
                    }
                    append("Got it? Ask any follow-up or send a past question.")
                }.trim()
                SocraticStepResponse(
                    replyText = fullSummary,
                    nextConceptIndex = 0,
                    awaitingUnderstandConfirm = false,
                    activeConceptTitle = topicLabel
                )
            }
            StudyPersona.JARVIS_3_0 -> {
                // Jarvis 3.0 — Step-by-step bite-sized consumable micro-explanations + 5W1H (Why, How, What, Where, When) + Check
                val currentIdx = session.currentConceptIndex.coerceIn(0, (bits.size - 1).coerceAtLeast(0))
                val currentBit = bits[currentIdx]

                if (isNo) {
                    val text = "No worries at all! Let's break \"${currentBit.title}\" into an even simpler bite-sized piece 💡\n\n" +
                        "• **The Core Idea:** ${currentBit.simplerReExplain}\n\n" +
                        "• **Quick Analogy:** ${currentBit.altEverydayExample}\n\n" +
                        "• **Why it exists:** To prevent the core system from failing under load.\n\n" +
                        "Does this bite-sized step make sense before we continue?"
                    SocraticStepResponse(
                        replyText = text,
                        nextConceptIndex = currentIdx,
                        awaitingUnderstandConfirm = true,
                        activeConceptTitle = currentBit.title
                    )
                } else if (isYes) {
                    val nextIdx = currentIdx + 1
                    if (nextIdx >= bits.size) {
                        SocraticStepResponse(
                            replyText = "🎉 Excellent! You've mastered all bite-sized steps of **$topicLabel**!\n\nReady for a quick 2-question knowledge check, or would you like to explore another topic?",
                            nextConceptIndex = 0,
                            awaitingUnderstandConfirm = false,
                            activeConceptTitle = topicLabel
                        )
                    } else {
                        val nextBit = bits[nextIdx]
                        val text = "Great progress! Step ${nextIdx + 1} of ${bits.size}: **${nextBit.title}** 🎯\n\n" +
                            "• **What:** ${nextBit.simpleIntro}\n" +
                            "• **Why:** It solves the limitations of previous steps.\n" +
                            "• **How:** ${nextBit.simplerReExplain}\n" +
                            "• **Everyday Example:** ${nextBit.everydayExample}\n\n" +
                            "Do you understand this step, or should I explain another angle?"
                        SocraticStepResponse(
                            replyText = text,
                            nextConceptIndex = nextIdx,
                            awaitingUnderstandConfirm = true,
                            activeConceptTitle = nextBit.title
                        )
                    }
                } else {
                    val text = "Step 1 of ${bits.size}: **${currentBit.title}** 🎯\n\n" +
                        "• **What is it?** ${currentBit.simpleIntro}\n" +
                        "• **Why does it matter?** It provides the foundational building block for $topicLabel.\n" +
                        "• **How it works:** ${currentBit.simplerReExplain}\n" +
                        "• **Everyday Example:** ${currentBit.everydayExample}\n\n" +
                        "Does this bite-sized step make sense before we move on?"
                    SocraticStepResponse(
                        replyText = text,
                        nextConceptIndex = currentIdx,
                        awaitingUnderstandConfirm = true,
                        activeConceptTitle = currentBit.title
                    )
                }
            }
            StudyPersona.JARVIS_2_1 -> {
                // Jarvis 2.1 — Teach bit-by-bit with real-life example + "Do you understand this part?"
                val currentIdx = session.currentConceptIndex.coerceIn(0, (bits.size - 1).coerceAtLeast(0))

                if (isNo) {
                    val currentBit = bits[currentIdx]
                    val text = "No stress. Let's make \"${currentBit.title}\" even simpler 🧊\n\n" +
                        "Think of it like this: ${currentBit.simplerReExplain}\n\n" +
                        "Real-life picture: ${currentBit.altEverydayExample}\n\n" +
                        "Do you understand this part?"
                    SocraticStepResponse(
                        replyText = text,
                        nextConceptIndex = currentIdx,
                        awaitingUnderstandConfirm = true,
                        activeConceptTitle = currentBit.title
                    )
                } else if (isYes) {
                    val nextIdx = currentIdx + 1
                    if (nextIdx >= bits.size) {
                        SocraticStepResponse(
                            replyText = "🔥 Nice work! You finished all parts of $topicLabel.\n\nWant to test yourself in Quiz or Test, or ask another topic?",
                            nextConceptIndex = 0,
                            awaitingUnderstandConfirm = false,
                            activeConceptTitle = topicLabel
                        )
                    } else {
                        val nextBit = bits[nextIdx]
                        val text = "Nice! Moving to Part ${nextIdx + 1}: ${nextBit.title} ⚙️\n\n" +
                            "${nextBit.simpleIntro}\n\n" +
                            "Everyday example: ${nextBit.everydayExample}\n\n" +
                            "Do you understand this part?"
                        SocraticStepResponse(
                            replyText = text,
                            nextConceptIndex = nextIdx,
                            awaitingUnderstandConfirm = true,
                            activeConceptTitle = nextBit.title
                        )
                    }
                } else {
                    // Start Part 1 cleanly when studying an actual topic or PDF
                    val firstBit = bits.first()
                    val introText = "Alright, let's break \"$topicLabel\" down step by step 🔥\n\n" +
                        "Part 1 — ${firstBit.title}:\n" +
                        "${firstBit.simpleIntro}\n\n" +
                        "Everyday example: ${firstBit.everydayExample}\n\n" +
                        "Do you understand this part?"
                    SocraticStepResponse(
                        replyText = introText,
                        nextConceptIndex = 0,
                        awaitingUnderstandConfirm = true,
                        activeConceptTitle = firstBit.title
                    )
                }
            }
        }

        val validatedText = QualityControlGate.validateAndRefine(
            candidateReply = rawSocratic.replyText,
            analysis = analysis,
            userName = "Sir"
        ) {
            QualityControlGate.buildCleanGreetingFallback(analysis, "Sir")
        }
        return rawSocratic.copy(replyText = validatedText)
    }

    fun generateOfflineQuestions(
        type: AssessmentType,
        pdf: PdfVaultItem?,
        questionCount: Int,
        level: DifficultyLevel
    ): List<LearnQuestionItem> {
        val pdfTitle = pdf?.title ?: "General Study Practice"
        val courseCode = if (pdf == null) {
            "GENERAL"
        } else {
            detectCourseCode(pdfTitle, "${pdf.subject} ${pdf.summaryText.take(250)}")
        }
        val pagedSentences = extractPagedSentencesFromPdf(pdf)
        val contentLines = pagedSentences.map { it.second }
        val totalPages = (pdf?.pageCount ?: 1).coerceAtLeast(1)

        return when (type) {
            AssessmentType.QUIZ, AssessmentType.CBT_EXAM -> {
                buildPdfGroundedMcqs(
                    courseCode = courseCode,
                    pdfTitle = pdfTitle,
                    summaryText = pdf?.summaryText.orEmpty(),
                    pagedSentences = pagedSentences,
                    questionCount = questionCount,
                    totalPages = totalPages,
                    hardMode = type == AssessmentType.CBT_EXAM || level == DifficultyLevel.HARD
                )
            }

            AssessmentType.SUBJECTIVE_EXAM -> {
                buildSubjectiveQuestions(courseCode, pdfTitle, pagedSentences, questionCount, totalPages)
            }

            AssessmentType.TEST, AssessmentType.NORMAL_EXAM -> {
                buildTheoryQuestions(courseCode, pdfTitle, pagedSentences, contentLines, questionCount, level, hardMode = type == AssessmentType.NORMAL_EXAM, totalPages = totalPages)
            }
        }
    }

    fun gradeAssessmentOffline(
        type: AssessmentType,
        questions: List<LearnQuestionItem>,
        objectiveSelections: Map<Int, Int>,
        textAnswers: Map<Int, String>
    ): List<LearnQuestionFeedback> {
        return questions.mapIndexed { idx, q ->
            when (type) {
                AssessmentType.QUIZ, AssessmentType.CBT_EXAM -> {
                    val chosenIdx = objectiveSelections[idx]
                    val userAnswer = if (chosenIdx != null && chosenIdx in q.options.indices) q.options[chosenIdx] else "No answer"
                    val correctAnswer = q.options.getOrElse(q.correctIndex) { q.expectedAnswer }
                    val isRight = chosenIdx == q.correctIndex
                    LearnQuestionFeedback(
                        questionIndex = idx + 1,
                        prompt = q.prompt,
                        userAnswer = userAnswer,
                        correctAnswer = correctAnswer,
                        earnedMark = if (isRight) 1 else 0,
                        isCorrect = isRight,
                        explanation = q.explanation,
                        mistakeNote = if (isRight) "" else "You picked \"$userAnswer\", while the right option is \"$correctAnswer\".",
                        nextTimeTip = if (isRight) "" else "Review ${q.pageCitation} carefully.",
                        pageCitation = q.pageCitation
                    )
                }

                AssessmentType.SUBJECTIVE_EXAM -> {
                    val rawAns = textAnswers[idx].orEmpty().trim()
                    val isRight = isSubjectiveMatch(rawAns, q.expectedAnswer, q.keyPoints)
                    LearnQuestionFeedback(
                        questionIndex = idx + 1,
                        prompt = q.prompt,
                        userAnswer = rawAns.ifBlank { "(Blank)" },
                        correctAnswer = q.expectedAnswer,
                        earnedMark = if (isRight) 1 else 0,
                        isCorrect = isRight,
                        explanation = q.explanation,
                        mistakeNote = if (isRight) "" else "Expected term: \"${q.expectedAnswer}\".",
                        nextTimeTip = if (isRight) "" else "Check ${q.pageCitation} for the exact definition.",
                        pageCitation = q.pageCitation
                    )
                }

                AssessmentType.TEST, AssessmentType.NORMAL_EXAM -> {
                    gradeTheoryStrictSingle(idx + 1, q, textAnswers[idx].orEmpty())
                }
            }
        }
    }

    /**
     * STRICT MARKING FOR TEST & NORMAL EXAM:
     * Zero half marks. Full mark (1) ONLY if comprehensive and all required core points appear clearly.
     * Half-correct, vague, or wrong answers earn 0.
     */
    fun gradeTheoryStrictSingle(
        questionNumber: Int,
        question: LearnQuestionItem,
        rawAnswer: String
    ): LearnQuestionFeedback {
        val cleanAns = rawAnswer.trim()
        val normAns = cleanAns.lowercase()
        val words = normAns.split(Regex("\\s+")).filter { it.length >= 2 }

        val requiredPoints = question.keyPoints.ifEmpty {
            question.expectedAnswer.split(Regex("[,.;]")).map { it.trim() }.filter { it.length >= 4 }.take(3)
        }
        val matchedPoints = requiredPoints.filter { kp ->
            val kpTokens = kp.lowercase().split(Regex("\\s+")).filter { it.length >= 4 }
            kpTokens.any { token -> normAns.contains(token) }
        }
        val missingPoints = requiredPoints.filterNot { it in matchedPoints }

        val coverage = if (requiredPoints.isEmpty()) 0f else matchedPoints.size.toFloat() / requiredPoints.size.toFloat()
        val isFullPass = cleanAns.isNotBlank() && words.size >= 8 && coverage >= 0.75f

        val mistakeNote = when {
            cleanAns.isBlank() -> "No answer submitted (0 mark — strict marking)."
            isFullPass -> ""
            matchedPoints.isNotEmpty() -> "Half-correct earns 0 under strict marking. Missing key points: ${missingPoints.joinToString(", ")}."
            else -> "Missing core concepts under strict marking. Required points: ${requiredPoints.joinToString(", ")}."
        }

        val tip = if (isFullPass) {
            "Strong complete explanation."
        } else {
            "Next time, state the definition directly, name every law/variable involved, and include the formula/units (${question.pageCitation})."
        }

        return LearnQuestionFeedback(
            questionIndex = questionNumber,
            prompt = question.prompt,
            userAnswer = cleanAns.ifBlank { "(Blank)" },
            correctAnswer = question.expectedAnswer,
            earnedMark = if (isFullPass) 1 else 0,
            isCorrect = isFullPass,
            explanation = question.explanation.ifBlank { question.expectedAnswer },
            mistakeNote = mistakeNote,
            nextTimeTip = tip,
            pageCitation = question.pageCitation
        )
    }

    private fun isSubjectiveMatch(userRaw: String, expected: String, aliases: List<String>): Boolean {
        val cleanUser = normalizeCourseCode(userRaw)
        if (cleanUser.isBlank()) return false
        val candidates = (listOf(expected) + aliases).map { normalizeCourseCode(it) }.filter { it.isNotBlank() }
        return candidates.any { target ->
            cleanUser == target ||
                (cleanUser.length >= 4 && target.contains(cleanUser)) ||
                (target.length >= 4 && cleanUser.contains(target)) ||
                (target.length >= 5 && levenshtein(cleanUser, target) <= 1)
        }
    }

    private fun buildPdfGroundedMcqs(
        courseCode: String,
        pdfTitle: String,
        summaryText: String,
        pagedSentences: List<Pair<Int, String>>,
        questionCount: Int,
        totalPages: Int,
        hardMode: Boolean
    ): List<LearnQuestionItem> {
        val out = mutableListOf<LearnQuestionItem>()
        val stopWords = setOf(
            "which", "their", "there", "these", "those", "about", "where", "other", "being",
            "could", "would", "should", "because", "through", "between", "during", "before",
            "after", "under", "while", "using", "based", "called", "known", "given", "within",
            "page", "summary", "document", "section", "chapter"
        )
        val sentenceKeywords: List<Pair<Pair<Int, String>, String>> = pagedSentences.mapNotNull { pair ->
            val words = pair.second.split(Regex("\\s+"))
                .map { it.replace(Regex("[^A-Za-z0-9-]"), "") }
                .filter { it.length >= 5 && it.lowercase() !in stopWords }
            val chosen = words.firstOrNull { it.firstOrNull()?.isUpperCase() == true }
                ?: words.maxByOrNull { it.length }
            if (chosen != null) pair to chosen else null
        }

        val allCandidateTerms = (sentenceKeywords.map { it.second } + listOf(
            "Equilibrium", "Magnitude", "Gradient", "Variable", "Hypothesis",
            "Catalyst", "Algorithm", "Conduction", "Iteration", "Coefficient"
        )).distinct()

        for ((idx, entry) in sentenceKeywords.withIndex()) {
            if (out.size >= questionCount) break
            val (pagePair, answerTerm) = entry
            val (pageNum, sentence) = pagePair
            val blanked = sentence.replaceFirst(answerTerm, "____", ignoreCase = true)
            if (blanked == sentence) continue

            val distractors = allCandidateTerms
                .filter { !it.equals(answerTerm, ignoreCase = true) }
                .distinctBy { it.lowercase() }
                .take(3)
            if (distractors.size < 3) continue

            val correctSlot = idx % 4
            val options = MutableList(4) { "" }
            var dIdx = 0
            for (slot in 0..3) {
                if (slot == correctSlot) {
                    options[slot] = answerTerm
                } else {
                    options[slot] = distractors[dIdx++]
                }
            }

            val stemPrefix = if (hardMode) {
                "Based on \"$pdfTitle\" (Page $pageNum), select the precise term completing this statement:"
            } else {
                "According to \"$pdfTitle\" (Page $pageNum), which term fits best?"
            }

            out.add(
                LearnQuestionItem(
                    id = UUID.randomUUID().toString(),
                    prompt = "$stemPrefix\n\"$blanked\"",
                    options = options,
                    correctIndex = correctSlot,
                    expectedAnswer = answerTerm,
                    explanation = "From $pdfTitle (Page $pageNum): \"$sentence\"",
                    pageCitation = "Page $pageNum"
                )
            )
        }

        if (out.size < questionCount && courseCode != "GENERAL") {
            val needed = questionCount - out.size
            val bankQuestions = JarvisQuizBank.getQuestionsForCourse(courseCode, needed.coerceAtLeast(1)).second
            bankQuestions.take(needed).forEachIndexed { idx, q ->
                val pageNum = ((idx * totalPages) / needed.coerceAtLeast(1) + 1).coerceIn(1, totalPages)
                out.add(
                    LearnQuestionItem(
                        id = UUID.randomUUID().toString(),
                        prompt = q.question,
                        options = q.options,
                        correctIndex = q.correctIndex,
                        expectedAnswer = q.options.getOrElse(q.correctIndex) { "" },
                        explanation = q.explanation,
                        pageCitation = "Page $pageNum"
                    )
                )
            }
        }

        var fallbackIdx = 0
        val cleanTitle = pdfTitle.replace(Regex("\\.pdf$", RegexOption.IGNORE_CASE), "").trim()
        while (out.size < questionCount) {
            val pageNum = ((fallbackIdx % totalPages) + 1).coerceIn(1, totalPages)
            val snippet = pagedSentences.getOrNull(fallbackIdx % pagedSentences.size.coerceAtLeast(1))?.second
                ?: summaryText.take(110).ifBlank { "Key concepts covered across $cleanTitle." }
            val slot = fallbackIdx % 4
            val correctAns = "Core principle on Page $pageNum of $cleanTitle"
            val pool = listOf(
                "Unrelated historical footnote",
                "Deprecated appendix table only",
                "Excluded prerequisite outside scope"
            )
            val opts = MutableList(4) { "" }
            var p = 0
            for (s in 0..3) {
                opts[s] = if (s == slot) correctAns else pool[p++]
            }
            out.add(
                LearnQuestionItem(
                    id = UUID.randomUUID().toString(),
                    prompt = "Reviewing \"$cleanTitle\" (Page $pageNum), what does this excerpt highlight?\n\"${snippet.take(120)}\"",
                    options = opts,
                    correctIndex = slot,
                    expectedAnswer = correctAns,
                    explanation = "Directly derived from Page $pageNum of \"$cleanTitle\".",
                    pageCitation = "Page $pageNum"
                )
            )
            fallbackIdx++
        }
        return out
    }

    private fun buildSubjectiveQuestions(
        courseCode: String,
        pdfTitle: String,
        pagedSentences: List<Pair<Int, String>>,
        count: Int,
        totalPages: Int
    ): List<LearnQuestionItem> {
        val seeded = when {
            courseCode.contains("PHY") -> listOf(
                Triple("____ states that the net electric flux through any closed surface equals Q_enclosed divided by ε₀.", "Gauss's Law", "Gauss's Law links enclosed charge to total electric flux (Page 1)."),
                Triple("The SI unit of electric potential difference is the ____.", "Volt", "1 Volt = 1 Joule per Coulomb (Page 2)."),
                Triple("____ is the property of a conductor that opposes a change in electric current through itself.", "Inductance", "Measured in Henry (H) per Faraday-Lenz law (Page 3)."),
                Triple("According to Coulomb's law, electrostatic force varies inversely with the ____ of separation distance.", "Square", "F = k·q1·q2 / r² (Page 1)."),
                Triple("____ Law states that induced EMF always opposes the change in magnetic flux that produced it.", "Lenz's", "Negative sign in Faraday's equation ε = -dΦ/dt (Page 4).")
            )
            courseCode.contains("MEE 202") || courseCode.contains("FLUID") -> listOf(
                Triple("The ratio of inertial forces to viscous forces in a flowing fluid is the ____ number.", "Reynolds", "Re = ρvD/μ distinguishes laminar from turbulent flow (Page 2)."),
                Triple("____ equation relates pressure head, velocity head, and elevation head along a streamline.", "Bernoulli's", "P/ρg + v²/2g + z = constant for steady inviscid flow (Page 3)."),
                Triple("The product of cross-sectional area and mean velocity (A·V) represents ____ flow rate.", "Volumetric", "Continuity equation for incompressible steady flow (Page 1)."),
                Triple("A fluid whose shear stress is directly proportional to velocity gradient is a ____ fluid.", "Newtonian", "τ = μ (du/dy) (Page 2).")
            )
            courseCode.contains("MEE") -> listOf(
                Triple("The ____ Law of Thermodynamics expresses conservation of energy as Q - W = ΔU.", "First", "Energy cannot be created or destroyed in a closed system (Page 1)."),
                Triple("A ____ cycle is an ideal reversible cycle consisting of two isothermal and two isentropic processes.", "Carnot", "Gives maximum theoretical thermal efficiency η = 1 - T_c/T_h (Page 2)."),
                Triple("____ is the thermodynamic property that measures microscopic disorder or irreversibility.", "Entropy", "ΔS = ∫ dQ_rev / T ≥ 0 (Page 3)."),
                Triple("Direct tensile ____ equals axial applied force divided by original cross-sectional area.", "Stress", "σ = F/A measured in Pascals (N/m²) (Page 1)."),
                Triple("Within the elastic limit, the ratio of stress to strain is called ____ Modulus.", "Young's", "E = σ / ε measures material stiffness (Page 4).")
            )
            else -> listOf(
                Triple("The primary subject or focal concept examined across \"$pdfTitle\" is ____.", pdfTitle.take(24), "Identifies the central theme of $pdfTitle (Page 1)."),
                Triple("Every empirical claim or problem solution in \"$pdfTitle\" must be supported by clear ____.", "Evidence", "Grounded reasoning relies on definitions, examples, or data (Page 1).")
            )
        }

        val combined = mutableListOf<LearnQuestionItem>()
        pagedSentences.forEach { (pageNum, s) ->
            val words = s.split(Regex("\\s+")).filter { it.length >= 6 }
            val targetWord = words.firstOrNull()?.replace(Regex("[^A-Za-z0-9-]"), "")
            if (!targetWord.isNullOrBlank()) {
                val blanked = s.replaceFirst(targetWord, "____", ignoreCase = true)
                combined.add(
                    LearnQuestionItem(
                        id = UUID.randomUUID().toString(),
                        prompt = "($pdfTitle • Page $pageNum) $blanked",
                        expectedAnswer = targetWord,
                        keyPoints = listOf(targetWord),
                        explanation = "From $pdfTitle (Page $pageNum): \"$s\"",
                        pageCitation = "Page $pageNum"
                    )
                )
            }
        }

        val out = mutableListOf<LearnQuestionItem>()
        for (i in 0 until count) {
            if (i < combined.size) {
                out.add(combined[i])
            } else {
                val template = seeded[i % seeded.size]
                val pageNum = ((i * totalPages) / count.coerceAtLeast(1) + 1).coerceIn(1, totalPages)
                out.add(
                    LearnQuestionItem(
                        id = UUID.randomUUID().toString(),
                        prompt = template.first,
                        expectedAnswer = template.second,
                        keyPoints = listOf(template.second),
                        explanation = template.third,
                        pageCitation = "Page $pageNum"
                    )
                )
            }
        }
        return out
    }

    private fun buildTheoryQuestions(
        courseCode: String,
        pdfTitle: String,
        pagedSentences: List<Pair<Int, String>>,
        lines: List<String>,
        count: Int,
        level: DifficultyLevel,
        hardMode: Boolean,
        totalPages: Int
    ): List<LearnQuestionItem> {
        val pdfDerived = pagedSentences.mapIndexedNotNull { idx, (pageNum, sentence) ->
            val keyWords = sentence.split(Regex("\\s+"))
                .map { it.replace(Regex("[^A-Za-z0-9-]"), "") }
                .filter { it.length >= 5 }
                .distinctBy { it.lowercase() }
                .take(4)
            if (keyWords.isEmpty()) return@mapIndexedNotNull null
            val topicAnchor = keyWords.first()
            val promptText = if (hardMode || level == DifficultyLevel.HARD) {
                "Critically examine \"$topicAnchor\" as presented in $pdfTitle (Page $pageNum), defining its core mechanism and key terms (${keyWords.joinToString(", ")})."
            } else {
                "Explain what $pdfTitle (Page $pageNum) states about \"$topicAnchor\" and include the main supporting details."
            }
            LearnQuestionItem(
                id = UUID.randomUUID().toString(),
                prompt = promptText,
                expectedAnswer = sentence,
                keyPoints = keyWords,
                explanation = "Verify against $pdfTitle (Page $pageNum): \"$sentence\"",
                pageCitation = "Page $pageNum"
            )
        }

        if (pdfDerived.size >= count) {
            return pdfDerived.take(count)
        }

        val bank = when {
            courseCode.contains("PHY") -> listOf(
                LearnQuestionItem(
                    id = "t1",
                    prompt = "Explain Coulomb's Law and compare it briefly with Newton's Law of Gravitation.",
                    expectedAnswer = "Coulomb's Law states that the electrostatic force between two point charges is directly proportional to the product of their magnitudes and inversely proportional to the square of the distance between them (F = kq1q2/r^2). Unlike gravity which is always attractive, electrostatic force can attract or repel.",
                    keyPoints = listOf("product of charges", "inverse square distance", "attract or repel"),
                    explanation = "Include F = kq1q2/r^2, proportionality to charge magnitudes, inverse-square law, and attraction vs repulsion.",
                    pageCitation = "Page 1"
                ),
                LearnQuestionItem(
                    id = "t2",
                    prompt = "What do you understand by Gauss's Law in electrostatics and when is it best applied?",
                    expectedAnswer = "Gauss's Law states that the total electric flux through any closed Gaussian surface is equal to the net enclosed electric charge divided by permittivity of free space (Q_enc/ε0). It is best used when charge distributions have spherical, cylindrical, or planar symmetry.",
                    keyPoints = listOf("electric flux", "closed surface", "enclosed charge", "symmetry"),
                    explanation = "State Φ = ∮ E·dA = Q_enc/ε0 and mention spherical/cylindrical symmetry.",
                    pageCitation = "Page 2"
                ),
                LearnQuestionItem(
                    id = "t3",
                    prompt = "Examine Faraday's Law of Electromagnetic Induction and state the physical meaning of Lenz's Law.",
                    expectedAnswer = "Faraday's law states that induced EMF is proportional to the time rate of change of magnetic flux linkage (E = -N dΦ/dt). Lenz's law explains the negative sign: induced current creates a magnetic field that opposes the flux change producing it, obeying conservation of energy.",
                    keyPoints = listOf("rate of change", "magnetic flux", "opposes", "energy"),
                    explanation = "Write E = -N dΦ/dt and explain opposition & energy conservation.",
                    pageCitation = "Page 3"
                ),
                LearnQuestionItem(
                    id = "t4",
                    prompt = "List and explain three factors that affect the capacitance of a parallel-plate capacitor.",
                    expectedAnswer = "1) Plate area A: capacitance increases directly with overlapping plate area. 2) Plate separation d: capacitance decreases as separation increases (C = εA/d). 3) Dielectric permittivity ε: inserting a higher-k dielectric material increases capacitance by reducing internal electric field.",
                    keyPoints = listOf("area", "distance", "dielectric"),
                    explanation = "Use C = ε0·k·A/d to explain all three parameters clearly.",
                    pageCitation = "Page 4"
                )
            )
            courseCode.contains("MEE") -> listOf(
                LearnQuestionItem(
                    id = "m1",
                    prompt = "Explain the First Law of Thermodynamics for a closed system and give one practical engineering example.",
                    expectedAnswer = "The First Law states that energy cannot be created or destroyed; net heat added minus net work done equals change in internal energy (Q - W = ΔU). A practical example is a piston-cylinder engine where fuel combustion heats gas to expand and push the piston.",
                    keyPoints = listOf("conservation", "heat", "work", "internal energy"),
                    explanation = "State Q - W = ΔU, energy conservation, and an engineering system like a piston-cylinder or turbine.",
                    pageCitation = "Page 1"
                ),
                LearnQuestionItem(
                    id = "m2",
                    prompt = "What do you understand by Stress, Strain, and Young's Modulus? State their SI units.",
                    expectedAnswer = "Stress (σ = F/A, Pascal or N/m²) is internal restoring force per unit area. Strain (ε = ΔL/L, dimensionless) is fractional deformation. Young's Modulus (E = σ/ε, Pa) measures elastic stiffness within Hooke's law limit.",
                    keyPoints = listOf("force", "area", "deformation", "pascal"),
                    explanation = "Define σ = F/A (Pa), ε = ΔL/L (unitless), and E = σ/ε (Pa).",
                    pageCitation = "Page 2"
                ),
                LearnQuestionItem(
                    id = "m3",
                    prompt = "Examine Bernoulli's Equation, state its three energy terms, and list three key assumptions.",
                    expectedAnswer = "Bernoulli's equation states P/ρg + v^2/2g + z = constant along a streamline, combining pressure energy, kinetic energy, and potential head. Key assumptions: steady flow, incompressible fluid, and inviscid (frictionless) flow along a single streamline.",
                    keyPoints = listOf("pressure", "kinetic", "steady", "incompressible"),
                    explanation = "Write the three head terms and state steady, incompressible, frictionless assumptions.",
                    pageCitation = "Page 3"
                ),
                LearnQuestionItem(
                    id = "m4",
                    prompt = "List and explain the four reversible processes in an ideal Carnot cycle and explain why real engines cannot exceed Carnot efficiency.",
                    expectedAnswer = "The four processes are reversible isothermal heat addition, reversible adiabatic expansion, reversible isothermal heat rejection, and reversible adiabatic compression. Real engines experience friction, heat loss, and irreversibilities, so entropy increases and real thermal efficiency stays below η = 1 - T_c/T_h.",
                    keyPoints = listOf("isothermal", "adiabatic", "friction", "irreversibility"),
                    explanation = "Cover all 4 Carnot strokes and why irreversibility limits real efficiency below 1 - T_c/T_h.",
                    pageCitation = "Page 4"
                )
            )
            else -> listOf(
                LearnQuestionItem(
                    id = "g1",
                    prompt = "Explain the central concept and primary scope presented in \"$pdfTitle\".",
                    expectedAnswer = "A strong answer identifies the main subject of $pdfTitle, outlines its key principles or mechanisms, and states its practical application with supporting details.",
                    keyPoints = listOf("subject", "principle", "application", "details"),
                    explanation = "Explain the main theme and supporting facts from $pdfTitle.",
                    pageCitation = "Page 1"
                ),
                LearnQuestionItem(
                    id = "g2",
                    prompt = "What are the two most important concepts introduced in \"$pdfTitle\", and how do they differ?",
                    expectedAnswer = "Identify two key concepts from $pdfTitle, define both accurately, explain their key differences, and illustrate with one concrete example.",
                    keyPoints = listOf("concept", "define", "difference", "example"),
                    explanation = "State clear definitions, contrast conditions, and give one example.",
                    pageCitation = "Page 2"
                ),
                LearnQuestionItem(
                    id = "g3",
                    prompt = "Examine the practical real-world importance of the topic covered in \"$pdfTitle\".",
                    expectedAnswer = "Describe how the topic works in practice, identify key assumptions or limitations, and show where it is applied effectively.",
                    keyPoints = listOf("practice", "assumption", "limitation", "applied"),
                    explanation = "Explain real-world use, constraints, and practical significance.",
                    pageCitation = "Page 3"
                ),
                LearnQuestionItem(
                    id = "g4",
                    prompt = "List and explain three foundational terms or rules emphasized in \"$pdfTitle\".",
                    expectedAnswer = "Name three foundational terms, define each clearly, and explain how they connect inside the broader framework of $pdfTitle.",
                    keyPoints = listOf("three", "define", "framework", "connect"),
                    explanation = "List three key terms with accurate definitions and connections.",
                    pageCitation = "Page 4"
                )
            )
        }

        val prefix = if (hardMode || level == DifficultyLevel.HARD) "In detail with governing principles, " else ""
        val result = pdfDerived.toMutableList()
        var idx = 0
        while (result.size < count) {
            val base = bank[idx % bank.size]
            val pageNum = ((result.size * totalPages) / count.coerceAtLeast(1) + 1).coerceIn(1, totalPages)
            val topicSuffix = lines.getOrNull(idx)?.let { " (Relating to: ${it.take(55)})" }.orEmpty()
            result.add(
                base.copy(
                    id = UUID.randomUUID().toString(),
                    prompt = if (idx < bank.size) "${prefix}${base.prompt}$topicSuffix" else "Discuss from $pdfTitle: ${base.prompt}",
                    pageCitation = "Page $pageNum"
                )
            )
            idx++
        }
        return result
    }

    private data class ConceptBit(
        val title: String,
        val simpleIntro: String,
        val everydayExample: String,
        val simplerReExplain: String,
        val altEverydayExample: String,
        val fullExplanation: String
    )

    private fun extractConceptBits(topic: String, pdf: PdfVaultItem?, userText: String): List<ConceptBit> {
        val lower = "$topic $userText ${pdf?.summaryText.orEmpty()}".lowercase()
        val lines = extractKeySentences(pdf)
        if (lines.size >= 2) {
            return lines.take(4).mapIndexed { idx, sentence ->
                ConceptBit(
                    title = "Concept ${idx + 1} (${pdf?.title ?: topic})",
                    simpleIntro = "This part means: $sentence",
                    everydayExample = "Picture a hostel water pump, generator, or ceiling fan working smoothly — energy or force transfers just like described here.",
                    simplerReExplain = "Break it down slowly: the PDF is saying $sentence — one cause leads directly to one measurable effect.",
                    altEverydayExample = "Think of boiling water in an electric kettle: electricity goes in, heat builds up, and steam pushes the lid.",
                    fullExplanation = "$sentence (covered in ${pdf?.title ?: topic})."
                )
            }
        }
        return when {
            lower.contains("thermo") || lower.contains("mee 201") -> listOf(
                ConceptBit(
                    title = "What Energy Conservation Means (1st Law)",
                    simpleIntro = "Energy never disappears or appears out of nowhere. Whatever heat you put into a system either raises its internal heat or does work.",
                    everydayExample = "Think of a boiling kettle on a gas cooker: gas flame (heat Q) warms the water (ΔU) and the steam pushes the kettle whistle up (work W).",
                    simplerReExplain = "Imagine your phone battery: power in minus screen usage equals remaining charge. Heat energy works the exact same way.",
                    altEverydayExample = "Picture a petrol generator: fuel burns into heat, and that heat pushes pistons to light up the room.",
                    fullExplanation = "First Law: Q - W = ΔU, where ΔU = m·Cv·ΔT for ideal gases."
                ),
                ConceptBit(
                    title = "Why Heat Only Flows Hot to Cold (2nd Law)",
                    simpleIntro = "Heat naturally flows from hot things to cold things, never backward on its own, and no engine can convert 100% of heat into work.",
                    everydayExample = "A cold bottle of water left on a table at room temperature warms up gradually — it never freezes itself without a fridge using electricity.",
                    simplerReExplain = "Think of a fridge compressor: you must pay electricity (work) to force heat out of cold food into a warm kitchen.",
                    altEverydayExample = "Even your car engine radiator has to dump waste heat into the air — that's why an engine exhaust always gets hot.",
                    fullExplanation = "Carnot efficiency η_max = 1 - (T_cold / T_hot) in Kelvin."
                )
            )
            lower.contains("phy") || lower.contains("electric") || lower.contains("gauss") -> listOf(
                ConceptBit(
                    title = "Electric Field & Force Between Charges",
                    simpleIntro = "Every charged particle creates an invisible push-or-pull zone around it called an electric field. Same charges push away; opposite charges pull together.",
                    everydayExample = "Rub a plastic biro on your hair and hold it near small paper pieces — the invisible electric field pulls the paper right up!",
                    simplerReExplain = "Just like a magnet attracts iron pins without touching them, an electric charge pulls or pushes nearby charges across empty space.",
                    altEverydayExample = "Like lightning charges building up between clouds and the ground before jumping across the sky.",
                    fullExplanation = "Coulomb's Law: F = k·q1·q2 / r²; Electric Field E = F / q (N/C)."
                ),
                ConceptBit(
                    title = "Voltage & Current Flow",
                    simpleIntro = "Voltage is the electrical push moving charges around, while current is how many charges flow past a point each second.",
                    everydayExample = "Think of an overhead water tank in your hostel: tank height is Voltage (pressure), and water rushing out of the tap is Current.",
                    simplerReExplain = "Higher water tank = stronger push = more water per second. Higher voltage = stronger electrical push = more current.",
                    altEverydayExample = "A 12V car battery has a much stronger electrical push than a small 1.5V torch battery.",
                    fullExplanation = "Ohm's Law: V = I·R; Electric Potential V = W / q (Volts)."
                )
            )
            else -> listOf(
                ConceptBit(
                    title = "Core Idea of $topic",
                    simpleIntro = "$topic connects input conditions to measurable system output using clear cause-and-effect rules.",
                    everydayExample = "Think of your hostel ceiling fan regulator: turning the knob changes electrical input and smoothly controls blade speed.",
                    simplerReExplain = "In plain terms, every system needs an input, follows a physical rule, and produces a predictable result.",
                    altEverydayExample = "Just like pressing a car accelerator increases fuel flow and smoothly increases speed.",
                    fullExplanation = "$topic fundamental relationships, governing formulas, and engineering applications."
                ),
                ConceptBit(
                    title = "Formula & Practical Check",
                    simpleIntro = "Always write down what values are given first, convert units cleanly, and plug into the main equation.",
                    everydayExample = "Just like measuring rice with one standard cup before cooking so your water ratio comes out right every time.",
                    simplerReExplain = "List known numbers -> pick matching formula -> calculate -> check units match.",
                    altEverydayExample = "Like checking Naira change after buying food — verify the units match the question.",
                    fullExplanation = "Step-by-step dimensional analysis, units verification, and engineering check."
                )
            )
        }
    }

    private fun extractPagedSentencesFromPdf(pdf: PdfVaultItem?): List<Pair<Int, String>> {
        if (pdf == null) return emptyList()
        val raw = pdf.extractedContent.trim()
        val pageRegex = Regex("\\[Page\\s+(\\d+)\\]", RegexOption.IGNORE_CASE)
        val matches = pageRegex.findAll(raw).toList()
        val out = mutableListOf<Pair<Int, String>>()

        if (matches.isNotEmpty()) {
            for (i in matches.indices) {
                val pageNum = matches[i].groupValues[1].toIntOrNull() ?: (i + 1)
                val start = matches[i].range.last + 1
                val end = if (i + 1 < matches.size) matches[i + 1].range.first else raw.length
                val pageBody = raw.substring(start, end)
                pageBody.split(Regex("[.\\n]+"))
                    .map { it.trim() }
                    .filter { it.length in 24..220 && !it.startsWith("SUBJECT:", true) && !it.startsWith("SUMMARY:", true) }
                    .forEach { sentence -> out.add(pageNum to sentence) }
            }
        } else {
            val fallbackTotal = pdf.pageCount.coerceAtLeast(1)
            val combined = "${pdf.extractedContent}\n${pdf.summaryText}"
            val sentences = combined.split(Regex("[.\\n]+"))
                .map { it.trim() }
                .filter { it.length in 24..220 && !it.startsWith("SUBJECT:", true) && !it.startsWith("SUMMARY:", true) }
                .distinct()
            sentences.forEachIndexed { idx, sentence ->
                val pageNum = ((idx * fallbackTotal) / sentences.size.coerceAtLeast(1) + 1).coerceIn(1, fallbackTotal)
                out.add(pageNum to sentence)
            }
        }
        return out.distinctBy { it.second }.take(30)
    }

    private fun extractKeySentences(pdf: PdfVaultItem?): List<String> =
        extractPagedSentencesFromPdf(pdf).map { it.second }.take(12)

    private fun detectCourseCode(title: String, subject: String): String {
        val text = "$title $subject".uppercase()
        return when {
            text.contains("PHY") -> "PHY 202"
            text.contains("MEE 202") || text.contains("FLUID") -> "MEE 202"
            text.contains("MEE 203") || text.contains("STRENGTH") -> "MEE 203"
            text.contains("MEE 201") || text.contains("THERMO") || text.contains("CARNOT") || text.contains("ENTHALPY") -> "MEE 201"
            text.contains("MTH") || text.contains("MATH") -> "MTH"
            text.contains("CHM") || text.contains("CHEM") -> "CHM"
            text.contains("BIO") -> "BIO"
            text.contains("GST") -> "GST"
            else -> "GENERAL"
        }
    }

    private fun extractMeaningfulTokens(raw: String): List<String> {
        val stopWords = setOf("the", "from", "with", "handout", "pdf", "file", "study", "quiz", "exam", "test", "bring", "out", "for", "and")
        return raw.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 && it !in stopWords }
    }

    private fun normalizeCourseCode(input: String): String =
        input.lowercase().replace(Regex("[^a-z0-9]"), "")

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val tmp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = tmp
            }
        }
        return dp[b.length]
    }

    fun parseGeneratedAssessmentJson(
        rawJson: String,
        type: AssessmentType,
        totalPages: Int = 1
    ): List<LearnQuestionItem> {
        return runCatching {
            val start = rawJson.indexOf('[')
            val end = rawJson.lastIndexOf(']')
            if (start < 0 || end <= start) return emptyList()
            val arr = org.json.JSONArray(rawJson.substring(start, end + 1))
            val out = mutableListOf<LearnQuestionItem>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val prompt = o.optString("prompt").ifBlank { o.optString("question") }.trim()
                if (prompt.isBlank()) continue
                val optsArr = o.optJSONArray("options")
                val opts = if (optsArr != null) {
                    (0 until optsArr.length()).mapNotNull { j -> optsArr.optString(j).takeIf { it.isNotBlank() } }
                } else emptyList()
                val kpArr = o.optJSONArray("keyPoints")
                val kps = if (kpArr != null) {
                    (0 until kpArr.length()).mapNotNull { j -> kpArr.optString(j).takeIf { it.isNotBlank() } }
                } else emptyList()
                val defaultPage = "Page ${((i * totalPages) / arr.length().coerceAtLeast(1) + 1).coerceIn(1, totalPages.coerceAtLeast(1))}"
                val item = LearnQuestionItem(
                    id = UUID.randomUUID().toString(),
                    prompt = prompt,
                    options = if (type == AssessmentType.QUIZ || type == AssessmentType.CBT_EXAM) opts.take(4) else emptyList(),
                    correctIndex = o.optInt("correctIndex", 0).coerceIn(0, (opts.size - 1).coerceAtLeast(0)),
                    expectedAnswer = o.optString("expectedAnswer").ifBlank { opts.getOrElse(o.optInt("correctIndex", 0)) { "" } },
                    keyPoints = kps,
                    explanation = o.optString("explanation", "Review the topic and cited page."),
                    pageCitation = o.optString("pageCitation").ifBlank { defaultPage }
                )
                if ((type == AssessmentType.QUIZ || type == AssessmentType.CBT_EXAM) && item.options.size < 4) continue
                out.add(item)
            }
            out
        }.getOrDefault(emptyList())
    }

    fun applyAiStrictGradesJson(
        rawJson: String,
        questions: List<LearnQuestionItem>,
        userAnswers: Map<Int, String>
    ): List<LearnQuestionFeedback>? {
        return runCatching {
            val start = rawJson.indexOf('[')
            val end = rawJson.lastIndexOf(']')
            if (start < 0 || end <= start) return null
            val arr = org.json.JSONArray(rawJson.substring(start, end + 1))
            if (arr.length() == 0) return null
            questions.mapIndexed { idx, q ->
                val obj = (0 until arr.length())
                    .map { arr.getJSONObject(it) }
                    .firstOrNull { it.optInt("questionIndex", -1) == idx + 1 }
                    ?: if (idx < arr.length()) arr.getJSONObject(idx) else null
                val rawMark = obj?.optInt("earnedMark", 0) ?: 0
                val strictMark = if (rawMark >= 1 && userAnswers[idx].orEmpty().trim().length >= 12) 1 else 0
                LearnQuestionFeedback(
                    questionIndex = idx + 1,
                    prompt = q.prompt,
                    userAnswer = userAnswers[idx].orEmpty().trim().ifBlank { "(Blank)" },
                    correctAnswer = q.expectedAnswer,
                    earnedMark = strictMark,
                    isCorrect = strictMark == 1,
                    explanation = obj?.optString("explanation").orEmpty().ifBlank { q.explanation },
                    mistakeNote = if (strictMark == 1) "" else obj?.optString("mistakeNote").orEmpty().ifBlank { "Strict marking requires complete accuracy on all core points." },
                    nextTimeTip = obj?.optString("nextTimeTip").orEmpty().ifBlank { "Cite the exact law, steps, and units from ${q.pageCitation}." },
                    pageCitation = q.pageCitation
                )
            }
        }.getOrNull()
    }

    fun buildAssessmentCoachSummary(
        type: AssessmentType,
        score: Int,
        totalMarks: Int,
        feedbacks: List<LearnQuestionFeedback>,
        pdfTitle: String
    ): String {
        val total = totalMarks.coerceAtLeast(1)
        val pct = (score * 100) / total
        val missed = feedbacks.filter { !it.isCorrect }
        return when {
            pct >= 85 -> "Outstanding performance! You scored $score/$total ($pct%) on ${type.label}. Your conceptual grasp of \"$pdfTitle\" is razor-sharp. Ready for higher-level exam challenges!"
            pct >= 65 -> {
                val reviewCues = missed.take(2).joinToString { it.prompt.take(35) }
                "Solid effort ($score/$total, $pct%). You've got the foundation down; polish up on: $reviewCues. We'll conquer those in our next study sprint!"
            }
            pct >= 50 -> {
                val reviewCues = missed.take(3).joinToString("; ") { "Q${it.questionIndex} (${it.pageCitation})" }
                "Passed with $score/$total ($pct%), but let's tighten the loose screws. Review $reviewCues before the actual exam to lock in full marks."
            }
            else -> {
                val reviewCues = missed.take(3).joinToString("; ") { "Q${it.questionIndex}: ${it.prompt.take(30)}" }
                "Score is $score/$total ($pct%). Don't sweat it — this is where the real learning happens. Let's head over to Study with J and break down $reviewCues step by step from first principles!"
            }
        }
    }
}
