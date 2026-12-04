package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.example.data.JarvisAiRepository
import com.example.data.JarvisMemoryManager
import com.example.data.JarvisPdfManager
import com.example.data.JarvisPromptEngine
import com.example.data.JarvisVaultRepository
import com.example.data.JarvisWebAgent
import com.example.data.LearnV2Repository
import com.example.hardware.PhoneControlManager
import com.example.model.AssessmentType
import com.example.model.DifficultyLevel
import com.example.model.LearnAssessmentUiState
import com.example.model.LearnAttemptRecord
import com.example.model.LearnPendingVoiceSetup
import com.example.model.LearnRoute
import com.example.model.PdfVaultItem
import com.example.model.PendingImageAttachment
import com.example.model.StudyMessage
import com.example.model.StudyPersona
import com.example.model.StudySession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class LearnV2Coordinator(
    private val appContext: Context,
    private val vaultRepository: JarvisVaultRepository,
    private val pdfManager: JarvisPdfManager,
    private val aiRepository: JarvisAiRepository,
    private val phoneControlManager: PhoneControlManager,
    private val scope: CoroutineScope,
    private val webAgent: JarvisWebAgent = JarvisWebAgent()
) {
    val repository = LearnV2Repository(appContext)
    val memoryManager: JarvisMemoryManager = JarvisMemoryManager.getInstance(appContext)

    private val _learnRoute = MutableStateFlow(LearnRoute.HOME)
    val learnRoute: StateFlow<LearnRoute> = _learnRoute.asStateFlow()

    val studySessions: StateFlow<List<StudySession>> = repository.studySessions
    val activeStudySessionId: StateFlow<String?> = repository.activeStudySessionId
    val learnHistory: StateFlow<List<LearnAttemptRecord>> = repository.learnHistory

    val activeStudySession: StateFlow<StudySession?> = combine(
        repository.studySessions,
        repository.activeStudySessionId
    ) { list, activeId ->
        list.firstOrNull { it.id == activeId } ?: list.firstOrNull()
    }.stateIn(scope, SharingStarted.Eagerly, repository.studySessions.value.firstOrNull())

    private val _assessmentState = MutableStateFlow(LearnAssessmentUiState())
    val assessmentState: StateFlow<LearnAssessmentUiState> = _assessmentState.asStateFlow()

    private val _selectedHistoryRecord = MutableStateFlow<LearnAttemptRecord?>(null)
    val selectedHistoryRecord: StateFlow<LearnAttemptRecord?> = _selectedHistoryRecord.asStateFlow()

    private val _isStudyThinking = MutableStateFlow(false)
    val isStudyThinking: StateFlow<Boolean> = _isStudyThinking.asStateFlow()

    private val _studyStreamingReply = MutableStateFlow<String?>(null)
    val studyStreamingReply: StateFlow<String?> = _studyStreamingReply.asStateFlow()

    private val _navigateToLearnSignal = MutableStateFlow(0)
    val navigateToLearnSignal: StateFlow<Int> = _navigateToLearnSignal.asStateFlow()

    private val _pendingStudyImage = MutableStateFlow<PendingImageAttachment?>(null)
    val pendingStudyImage: StateFlow<PendingImageAttachment?> = _pendingStudyImage.asStateFlow()

    private val _replyingToStudyMessage = MutableStateFlow<StudyMessage?>(null)
    val replyingToStudyMessage: StateFlow<StudyMessage?> = _replyingToStudyMessage.asStateFlow()

    private var pendingVoiceSetup: LearnPendingVoiceSetup? = null
    private var timerJob: Job? = null

    fun hasPendingVoiceSetup(): Boolean = pendingVoiceSetup != null

    fun openRoute(route: LearnRoute) {
        if (route == LearnRoute.HOME || route == LearnRoute.EXAM_MENU || route == LearnRoute.HISTORY) {
            timerJob?.cancel()
            _assessmentState.update { it.copy(isActive = false, statusNote = null) }
        }
        val mappedType = routeToAssessmentType(route)
        if (mappedType != null) {
            val defaultCount = if (mappedType == AssessmentType.TEST || mappedType == AssessmentType.NORMAL_EXAM) 4 else 10
            _assessmentState.update { cur ->
                if (cur.type == mappedType && (cur.isActive || cur.isSubmitted)) {
                    cur
                } else {
                    LearnAssessmentUiState(
                        type = mappedType,
                        selectedPdf = cur.selectedPdf ?: vaultRepository.pdfs.value.firstOrNull(),
                        selectedPdfLabel = cur.selectedPdf?.title
                            ?: vaultRepository.pdfs.value.firstOrNull()?.title
                            ?: "No PDF loaded yet",
                        timeMinutes = cur.timeMinutes.coerceAtLeast(1),
                        questionCount = defaultCount,
                        level = cur.level
                    )
                }
            }
        }
        _learnRoute.value = route
    }

    fun navigateBack(): Boolean {
        return when (_learnRoute.value) {
            LearnRoute.HOME -> false
            LearnRoute.CBT_EXAM, LearnRoute.SUBJECTIVE_EXAM, LearnRoute.NORMAL_EXAM, LearnRoute.HISTORY -> {
                if (_selectedHistoryRecord.value != null) {
                    _selectedHistoryRecord.value = null
                } else {
                    openRoute(LearnRoute.EXAM_MENU)
                }
                true
            }
            LearnRoute.STUDY, LearnRoute.QUIZ, LearnRoute.TEST, LearnRoute.EXAM_MENU -> {
                openRoute(LearnRoute.HOME)
                true
            }
        }
    }

    fun createNewStudySession(persona: StudyPersona = StudyPersona.JARVIS_2_1): StudySession {
        val created = repository.createNewStudySession(
            title = "New Study",
            pdfId = null,
            pdfTitle = null,
            persona = persona
        )
        _learnRoute.value = LearnRoute.STUDY
        return created
    }

    fun selectStudySession(sessionId: String) {
        repository.setActiveStudySession(sessionId)
        _learnRoute.value = LearnRoute.STUDY
    }

    fun switchStudyPersona(persona: StudyPersona) {
        val cur = activeStudySession.value ?: repository.createNewStudySession(persona = persona)
        repository.upsertStudySession(cur.copy(persona = persona))
    }

    fun uploadPdfToStudy(uri: Uri) {
        _pendingStudyImage.value = null
        _replyingToStudyMessage.value = null
        scope.launch {
            _isStudyThinking.value = true
            val pdf = importPdfUriIntoVault(uri)
            _isStudyThinking.value = false
            if (pdf == null) {
                val cur = ensureActiveStudySession()
                appendStudyAssistantMessage(cur, "Couldn't read that PDF file. Try another one.")
                return@launch
            }
            attachPdfToStudySession(pdf)
        }
    }

    fun uploadPdfToAssessment(uri: Uri) {
        scope.launch {
            _assessmentState.update { it.copy(isGenerating = true, statusNote = "Loading PDF...") }
            val pdf = importPdfUriIntoVault(uri)
            if (pdf != null) {
                _assessmentState.update {
                    it.copy(
                        selectedPdf = pdf,
                        selectedPdfLabel = pdf.title,
                        isGenerating = false,
                        statusNote = "Got it. ${pdf.title} is here."
                    )
                }
            } else {
                _assessmentState.update {
                    it.copy(isGenerating = false, statusNote = "Couldn't open that PDF.")
                }
            }
        }
    }

    fun searchAndLoadPdfForStudy(query: String) {
        scope.launch {
            val pdf = resolveOrScanPdfByHint(query)
            if (pdf != null) {
                attachPdfToStudySession(pdf)
            } else {
                val cur = ensureActiveStudySession()
                appendStudyAssistantMessage(cur, "Couldn't find \"$query\" in saved handouts or Downloads. Tap + to pick it.")
            }
        }
    }

    fun searchAndLoadPdfForAssessment(query: String) {
        scope.launch {
            val pdf = resolveOrScanPdfByHint(query)
            if (pdf != null) {
                _assessmentState.update {
                    it.copy(
                        selectedPdf = pdf,
                        selectedPdfLabel = pdf.title,
                        statusNote = "Got it. ${pdf.title} is here."
                    )
                }
            } else {
                _assessmentState.update {
                    it.copy(statusNote = "Couldn't find \"$query\". Tap Upload PDF to pick it.")
                }
            }
        }
    }

    fun selectVaultPdfForAssessment(pdf: PdfVaultItem) {
        _assessmentState.update {
            it.copy(
                selectedPdf = pdf,
                selectedPdfLabel = pdf.title,
                statusNote = "Got it. ${pdf.title} is here."
            )
        }
    }

    fun attachStudyImage(uri: Uri) {
        val bmp = runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                android.graphics.BitmapFactory.decodeStream(stream)
            }
        }.getOrNull() ?: return
        _pendingStudyImage.value = PendingImageAttachment(
            bitmap = bmp,
            label = "Study Photo",
            isHandwrittenNote = false
        )
    }

    fun clearPendingStudyImage() {
        _pendingStudyImage.value = null
    }

    fun setStudyReplyTarget(msg: StudyMessage) {
        _replyingToStudyMessage.value = msg
    }

    fun clearStudyReplyTarget() {
        _replyingToStudyMessage.value = null
    }

    fun sendStudyMessage(
        rawText: String,
        attachedBitmap: Bitmap? = null,
        attachmentLabel: String? = null
    ) {
        val staged = if (attachedBitmap == null) _pendingStudyImage.value else null
        val effectiveBitmap = attachedBitmap ?: staged?.bitmap
        val effectiveLabel = attachmentLabel ?: staged?.label
        val replyTarget = _replyingToStudyMessage.value
        val text = rawText.trim().ifBlank { if (effectiveBitmap != null) "Please explain this study image clearly." else "" }
        if (text.isBlank() && effectiveBitmap == null) return

        _pendingStudyImage.value = null
        _replyingToStudyMessage.value = null

        val displayMsg = if (replyTarget != null) {
            "↩ Replying to: \"${replyTarget.text.take(72)}\"\n$text"
        } else {
            text
        }
        val promptForAi = if (replyTarget != null) {
            "Replying to earlier point: \"${replyTarget.text.take(200)}\"\n\nStudent message: $text"
        } else {
            text
        }

        scope.launch {
            vaultRepository.logGeneralInteraction("Study", "Study: ${text.take(70)}", "Learn", text.take(40))
            var session = ensureActiveStudySession()
            val isCasualTurn = JarvisOfflineBrain.isGreeting(text) || JarvisOfflineBrain.isGistOrCasualChat(text)
            val updatedTitle = if ((session.title == "New Study" || session.title == "Study Session") && !isCasualTurn) {
                session.pdfTitle ?: text.take(40)
            } else {
                session.title
            }
            val userMsg = StudyMessage(
                id = UUID.randomUUID().toString(),
                isFromUser = true,
                text = displayMsg,
                attachmentLabel = effectiveLabel
            )
            session = session.copy(
                title = updatedTitle,
                messages = session.messages + userMsg
            )
            repository.upsertStudySession(session)

            val attachedPdf = session.pdfId?.let { id -> vaultRepository.pdfs.value.firstOrNull { it.id == id } }
                ?: resolveOrScanPdfByHint(text).also { found ->
                    if (found != null) {
                        session = session.copy(pdfId = found.id, pdfTitle = found.title)
                        repository.upsertStudySession(session)
                    }
                }

            val isOnline = !vaultRepository.settings.value.offlineModeForced && phoneControlManager.isNetworkConnected()
            if (isOnline) {
                _isStudyThinking.value = true
                val shouldResearch = JarvisResearchClassifier.needsStudyResearch(text) ||
                    JarvisResearchClassifier.needsOnlineResearch(text)
                _studyStreamingReply.value = if (shouldResearch) {
                    "Researching academic & engineering references..."
                } else {
                    ""
                }
                val pageBitmaps = attachedPdf?.filePath?.takeIf { it.isNotBlank() }?.let { path ->
                    pdfManager.renderDistributedPdfPages(path, maxPages = 4)
                }.orEmpty()
                val relevantMemories = memoryManager.retrieveRelevantMemories(text, maxItems = 4)
                val relevantMemoriesFormatted = memoryManager.formatMemoriesForPrompt(relevantMemories)
                val researchContext = if (shouldResearch) {
                    runCatching {
                        val bundle = webAgent.researchTopic(text, isAcademicFocus = true)
                        if (bundle.hasVerifiedData || bundle.unavailableSources.isNotEmpty() || bundle.searchErrors.isNotEmpty()) {
                            JarvisPromptEngine.formatResearchBundleForPrompt(bundle)
                        } else {
                            ""
                        }
                    }.getOrDefault("")
                } else {
                    ""
                }
                val sb = StringBuilder()
                runCatching {
                    aiRepository.streamStudyV2Reply(
                        userMessage = promptForAi,
                        persona = session.persona,
                        pdfItem = attachedPdf,
                        pageBitmaps = pageBitmaps,
                        history = session.messages,
                        attachedImage = effectiveBitmap,
                        awaitingUnderstandConfirm = session.awaitingUnderstandConfirm,
                        relevantMemoriesSummary = relevantMemoriesFormatted,
                        researchContext = researchContext
                    ).collect { partial ->
                        sb.clear()
                        sb.append(partial)
                        _studyStreamingReply.value = partial
                    }
                }
                _studyStreamingReply.value = null
                _isStudyThinking.value = false
                val aiText = sb.toString().trim()
                if (aiText.isNotBlank()) {
                    memoryManager.extractAndSaveMemories(text, aiText)
                    val lower = text.lowercase()
                    val advancedIdx = if (session.awaitingUnderstandConfirm &&
                        (lower == "yes" || lower.contains("understand") || lower.contains("got it") || lower == "ok")
                    ) session.currentConceptIndex + 1 else session.currentConceptIndex
                    val jMsg = StudyMessage(id = UUID.randomUUID().toString(), isFromUser = false, text = aiText)
                    repository.upsertStudySession(
                        session.copy(
                            messages = session.messages + jMsg,
                            currentConceptIndex = advancedIdx,
                            awaitingUnderstandConfirm = aiText.contains("Do you understand this part?", ignoreCase = true)
                        )
                    )
                    return@launch
                }
            }

            // Clean offline teacher (supports Jarvis 1.0 full direct & Jarvis 2.1 bit-by-bit Socratic YES/NO)
            val socratic = LearnV2Engine.buildOfflineStudyReply(session, text, attachedPdf)
            val jMsg = StudyMessage(id = UUID.randomUUID().toString(), isFromUser = false, text = socratic.replyText)
            repository.upsertStudySession(
                session.copy(
                    messages = session.messages + jMsg,
                    currentConceptIndex = socratic.nextConceptIndex,
                    awaitingUnderstandConfirm = socratic.awaitingUnderstandConfirm,
                    activeConceptTitle = socratic.activeConceptTitle
                )
            )
        }
    }

    fun setAssessmentTimeMinutes(minutes: Int) {
        _assessmentState.update {
            it.copy(
                timeMinutes = minutes.coerceIn(1, 180),
                timeRemainingSeconds = minutes.coerceIn(1, 180) * 60,
                totalDurationSeconds = minutes.coerceIn(1, 180) * 60
            )
        }
    }

    fun setAssessmentQuestionCount(count: Int) {
        _assessmentState.update { it.copy(questionCount = count.coerceIn(1, 50)) }
    }

    fun setAssessmentLevel(level: DifficultyLevel) {
        _assessmentState.update { it.copy(level = level) }
    }

    fun startAssessment() {
        val current = _assessmentState.value
        timerJob?.cancel()
        scope.launch {
            _assessmentState.update {
                it.copy(
                    isGenerating = true,
                    isSubmitted = false,
                    feedbacks = emptyList(),
                    score = 0,
                    statusNote = "Preparing ${current.type.label}..."
                )
            }
            var pdf = current.selectedPdf ?: vaultRepository.pdfs.value.firstOrNull()
            if (pdf != null && !pdf.extractedContent.contains("[Page ") && pdf.filePath.isNotBlank()) {
                val scannedText = pdfManager.extractFullPdfContent(pdf.filePath)
                if (scannedText.isNotBlank()) {
                    val inferredSubject = com.example.data.JarvisPdfTextExtractor.inferSubjectFromContent(pdf.title, scannedText)
                    pdf = pdf.copy(
                        extractedContent = scannedText,
                        subject = if (pdf.subject.isBlank() || pdf.subject == "Uploaded PDF") inferredSubject else pdf.subject
                    )
                    vaultRepository.upsertPdf(pdf)
                }
            }
            val qCount = current.questionCount.coerceIn(1, 30)
            val totalSecs = current.timeMinutes.coerceIn(1, 180) * 60
            val isOnline = !vaultRepository.settings.value.offlineModeForced && phoneControlManager.isNetworkConnected()

            val aiQuestions = if (isOnline) {
                val pages = pdf?.filePath?.takeIf { it.isNotBlank() }?.let { path ->
                    pdfManager.renderDistributedPdfPages(path, maxPages = 6)
                }.orEmpty()
                val rawJson = runCatching {
                    aiRepository.generateAssessmentQuestionsJson(
                        type = current.type,
                        pdfItem = pdf,
                        pageBitmaps = pages,
                        questionCount = qCount,
                        level = current.level
                    )
                }.getOrDefault("")
                LearnV2Engine.parseGeneratedAssessmentJson(rawJson, current.type, pdf?.pageCount ?: 1)
            } else emptyList()

            val finalQuestions = if (aiQuestions.size >= minOf(qCount, 2)) {
                aiQuestions.take(qCount)
            } else {
                LearnV2Engine.generateOfflineQuestions(current.type, pdf, qCount, current.level)
            }

            _assessmentState.update {
                it.copy(
                    selectedPdf = pdf,
                    selectedPdfLabel = pdf?.title ?: "General University Course",
                    isGenerating = false,
                    isActive = true,
                    isSubmitted = false,
                    questions = finalQuestions,
                    objectiveSelections = emptyMap(),
                    textAnswers = emptyMap(),
                    timeRemainingSeconds = totalSecs,
                    totalDurationSeconds = totalSecs,
                    totalMarks = finalQuestions.size,
                    statusNote = null
                )
            }
            vaultRepository.logGeneralInteraction(
                category = current.type.label,
                summary = "Started ${current.type.label} (${pdf?.title ?: "Course"}, ${finalQuestions.size} Qs)",
                appName = "Learn",
                targetName = pdf?.title ?: current.type.label
            )
            startCountdownTimer()
        }
    }

    fun selectObjectiveAnswer(questionIndex: Int, optionIndex: Int) {
        _assessmentState.update { state ->
            if (state.isSubmitted) state
            else state.copy(objectiveSelections = state.objectiveSelections + (questionIndex to optionIndex))
        }
    }

    fun updateTextAnswer(questionIndex: Int, text: String) {
        _assessmentState.update { state ->
            if (state.isSubmitted) state
            else state.copy(textAnswers = state.textAnswers + (questionIndex to text))
        }
    }

    fun submitAssessment() {
        val current = _assessmentState.value
        if (!current.isActive || current.isSubmitted) return
        timerJob?.cancel()

        scope.launch {
            _assessmentState.update { it.copy(isGenerating = true, statusNote = "Marking strictly...") }
            val usedSecs = (current.totalDurationSeconds - current.timeRemainingSeconds).coerceAtLeast(0)
            val isTheory = current.type == AssessmentType.TEST || current.type == AssessmentType.NORMAL_EXAM
            val isOnline = !vaultRepository.settings.value.offlineModeForced && phoneControlManager.isNetworkConnected()

            val aiFeedbacks = if (isTheory && isOnline) {
                val raw = runCatching {
                    aiRepository.gradeTheoryStrictBatchJson(current.type, current.questions, current.textAnswers)
                }.getOrDefault("")
                LearnV2Engine.applyAiStrictGradesJson(raw, current.questions, current.textAnswers)
            } else null

            val feedbacks = aiFeedbacks ?: LearnV2Engine.gradeAssessmentOffline(
                type = current.type,
                questions = current.questions,
                objectiveSelections = current.objectiveSelections,
                textAnswers = current.textAnswers
            )

            val score = feedbacks.sumOf { it.earnedMark }
            val total = feedbacks.size.coerceAtLeast(1)
            val pct = (score * 100) / total
            val dateLabel = SimpleDateFormat("MMM dd, h:mm a", Locale.US).format(Date())
            val record = LearnAttemptRecord(
                id = UUID.randomUUID().toString(),
                type = current.type,
                pdfTitle = current.selectedPdfLabel,
                difficulty = current.level,
                score = score,
                totalMarks = feedbacks.size,
                percent = pct,
                timeUsedSeconds = usedSecs,
                dateLabel = dateLabel,
                feedbacks = feedbacks
            )
            repository.appendAttemptRecord(record)
            vaultRepository.addExamResult(
                courseCode = current.selectedPdfLabel.take(18),
                topic = current.type.label,
                score = score,
                total = feedbacks.size,
                isExamMode = current.type != AssessmentType.QUIZ
            )
            vaultRepository.logGeneralInteraction(
                category = current.type.label,
                summary = "Finished ${current.type.label}: $score/${feedbacks.size} ($pct%)",
                appName = "Learn",
                targetName = current.selectedPdfLabel
            )

            _assessmentState.update {
                it.copy(
                    isGenerating = false,
                    isActive = false,
                    isSubmitted = true,
                    feedbacks = feedbacks,
                    score = score,
                    totalMarks = feedbacks.size,
                    statusNote = null
                )
            }
        }
    }

    fun selectHistoryRecord(record: LearnAttemptRecord?) {
        _selectedHistoryRecord.value = record
    }

    suspend fun tryHandleVoiceOrChatLearnCommand(rawText: String): String? {
        val pending = pendingVoiceSetup
        if (pending != null) {
            val lower = rawText.lowercase().trim()
            if (lower == "cancel" || lower == "stop" || lower == "nevermind") {
                pendingVoiceSetup = null
                return "Got it. Cancelled setup."
            }
            var updated = LearnV2Engine.applyAnswerToPendingSetup(pending, rawText, vaultRepository.pdfs.value)
            if (updated.pdfItem == null && pending.awaitingField == "pdf") {
                resolveOrScanPdfByHint(rawText)?.let { found ->
                    updated = updated.copy(pdfItem = found, pdfHint = found.title)
                }
            }
            return advanceVoiceSetupWizard(updated)
        }

        val parsed = LearnV2Engine.parseLearnVoiceIntent(rawText)
        if (!parsed.isLearnCommand) return null

        val matchedPdf = parsed.pdfHint?.let { resolveOrScanPdfByHint(it) }
            ?: resolveOrScanPdfByHint(rawText)

        if (parsed.isStudyOpen) {
            openRoute(LearnRoute.STUDY)
            _navigateToLearnSignal.update { it + 1 }
            return if (matchedPdf != null) {
                attachPdfToStudySession(matchedPdf)
                "Got it. ${matchedPdf.title} is here. Let's start."
            } else {
                createNewStudySession()
                "Study with J is open. Tap + to pick your PDF."
            }
        }

        val targetType = parsed.assessmentType ?: AssessmentType.QUIZ
        val initialSetup = LearnPendingVoiceSetup(
            targetType = targetType,
            pdfItem = matchedPdf,
            pdfHint = parsed.pdfHint,
            timeMinutes = parsed.timeMinutes,
            questionCount = parsed.questionCount,
            level = parsed.level
        )
        return advanceVoiceSetupWizard(initialSetup)
    }

    private fun advanceVoiceSetupWizard(setup: LearnPendingVoiceSetup): String {
        val targetType = setup.targetType ?: AssessmentType.QUIZ
        val route = assessmentTypeToRoute(targetType)
        openRoute(route)
        _navigateToLearnSignal.update { it + 1 }
        _assessmentState.update { cur ->
            cur.copy(
                type = targetType,
                selectedPdf = setup.pdfItem ?: cur.selectedPdf,
                selectedPdfLabel = setup.pdfItem?.title ?: cur.selectedPdfLabel,
                timeMinutes = setup.timeMinutes ?: cur.timeMinutes,
                timeRemainingSeconds = (setup.timeMinutes ?: cur.timeMinutes) * 60,
                totalDurationSeconds = (setup.timeMinutes ?: cur.timeMinutes) * 60,
                questionCount = setup.questionCount ?: cur.questionCount,
                level = setup.level ?: cur.level
            )
        }

        val (missingField, prompt) = LearnV2Engine.nextMissingQuestion(setup)
        if (prompt != null) {
            pendingVoiceSetup = setup.copy(awaitingField = missingField)
            return prompt
        }

        pendingVoiceSetup = null
        return "Done. ${targetType.label} ready. Press START."
    }

    private fun startCountdownTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (_assessmentState.value.isActive &&
                !_assessmentState.value.isSubmitted &&
                _assessmentState.value.timeRemainingSeconds > 0
            ) {
                delay(1000L)
                _assessmentState.update {
                    it.copy(timeRemainingSeconds = (it.timeRemainingSeconds - 1).coerceAtLeast(0))
                }
            }
            if (_assessmentState.value.isActive &&
                !_assessmentState.value.isSubmitted &&
                _assessmentState.value.timeRemainingSeconds == 0
            ) {
                submitAssessment()
            }
        }
    }

    private fun ensureActiveStudySession(): StudySession {
        return activeStudySession.value ?: repository.createNewStudySession()
    }

    private fun attachPdfToStudySession(pdf: PdfVaultItem) {
        _pendingStudyImage.value = null
        _replyingToStudyMessage.value = null
        val existing = activeStudySession.value
        val target = if (existing == null || (existing.pdfId != null && existing.pdfId != pdf.id && existing.messages.isNotEmpty())) {
            repository.createNewStudySession(
                title = pdf.title,
                pdfId = pdf.id,
                pdfTitle = pdf.title,
                persona = existing?.persona ?: StudyPersona.JARVIS_2_1
            )
        } else {
            val updated = existing.copy(
                title = if (existing.title == "New Study") pdf.title else existing.title,
                pdfId = pdf.id,
                pdfTitle = pdf.title
            )
            repository.upsertStudySession(updated)
            updated
        }
        appendStudyAssistantMessage(target, "Got it. ${pdf.title} is here. Let's start.")
        _learnRoute.value = LearnRoute.STUDY
    }

    private fun appendStudyAssistantMessage(session: StudySession, text: String) {
        val msg = StudyMessage(
            id = UUID.randomUUID().toString(),
            isFromUser = false,
            text = text
        )
        repository.upsertStudySession(session.copy(messages = session.messages + msg))
    }

    private suspend fun importPdfUriIntoVault(uri: Uri): PdfVaultItem? {
        val imported = pdfManager.importPdfFromUri(uri) ?: return null
        val fullText = pdfManager.extractFullPdfContent(imported.filePath)
        val inferredSubject = com.example.data.JarvisPdfTextExtractor.inferSubjectFromContent(imported.title, fullText)
        val pageBitmaps = if (fullText.length < 100 ||
            (!vaultRepository.settings.value.offlineModeForced && phoneControlManager.isNetworkConnected())
        ) {
            pdfManager.renderDistributedPdfPages(imported.filePath, maxPages = 3)
        } else {
            emptyList()
        }
        val meta = runCatching {
            if (pageBitmaps.isNotEmpty() && !vaultRepository.settings.value.offlineModeForced && phoneControlManager.isNetworkConnected()) {
                aiRepository.extractPdfQuickSummary(imported.title, pageBitmaps)
            } else ""
        }.getOrDefault("")
        val subject = Regex("SUBJECT:\\s*(.+)", RegexOption.IGNORE_CASE).find(meta)?.groupValues?.get(1)?.trim()
            ?: inferredSubject
        val cleanPreview = fullText.replace(Regex("\\[Page \\d+]"), "").trim().take(360)
        val summary = Regex("SUMMARY:\\s*(.+)", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(meta)?.groupValues?.get(1)?.trim()
            ?: if (cleanPreview.isNotBlank()) cleanPreview else "Uploaded PDF: ${imported.title} (${imported.pageCount} pages)"
        val item = PdfVaultItem(
            id = imported.id,
            title = imported.title,
            subject = subject.take(40),
            filePath = imported.filePath,
            summaryText = summary,
            extractedContent = fullText.ifBlank { summary },
            pageCount = imported.pageCount,
            progressPercent = 10
        )
        vaultRepository.upsertPdf(item)
        return item
    }

    private fun resolveOrScanPdfByHint(hint: String): PdfVaultItem? {
        if (hint.isBlank()) return null
        LearnV2Engine.findBestMatchingPdf(hint, vaultRepository.pdfs.value)?.let { return it }
        val diskMatch = pdfManager.findDeviceDownloadPdfByHint(hint) ?: return null
        val fullText = pdfManager.extractFullPdfContent(diskMatch.filePath)
        val inferredSubject = com.example.data.JarvisPdfTextExtractor.inferSubjectFromContent(diskMatch.title, fullText)
        val cleanPreview = fullText.replace(Regex("\\[Page \\d+]"), "").trim().take(320)
        val item = PdfVaultItem(
            id = diskMatch.id,
            title = diskMatch.title,
            subject = inferredSubject.take(36),
            filePath = diskMatch.filePath,
            summaryText = cleanPreview.ifBlank { "Loaded from device storage: ${diskMatch.title} (${diskMatch.pageCount} pages)" },
            extractedContent = fullText.ifBlank { "${diskMatch.title} (${diskMatch.pageCount} pages)" },
            pageCount = diskMatch.pageCount,
            progressPercent = 10
        )
        vaultRepository.upsertPdf(item)
        return item
    }

    private fun routeToAssessmentType(route: LearnRoute): AssessmentType? = when (route) {
        LearnRoute.QUIZ -> AssessmentType.QUIZ
        LearnRoute.TEST -> AssessmentType.TEST
        LearnRoute.CBT_EXAM -> AssessmentType.CBT_EXAM
        LearnRoute.SUBJECTIVE_EXAM -> AssessmentType.SUBJECTIVE_EXAM
        LearnRoute.NORMAL_EXAM -> AssessmentType.NORMAL_EXAM
        else -> null
    }

    private fun assessmentTypeToRoute(type: AssessmentType): LearnRoute = when (type) {
        AssessmentType.QUIZ -> LearnRoute.QUIZ
        AssessmentType.TEST -> LearnRoute.TEST
        AssessmentType.CBT_EXAM -> LearnRoute.CBT_EXAM
        AssessmentType.SUBJECTIVE_EXAM -> LearnRoute.SUBJECTIVE_EXAM
        AssessmentType.NORMAL_EXAM -> LearnRoute.NORMAL_EXAM
    }
}
