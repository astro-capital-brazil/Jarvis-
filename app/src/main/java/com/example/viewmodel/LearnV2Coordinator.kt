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
import com.example.data.JarvisMathEngine
import com.example.data.SupabaseAiClient
import com.example.intelligence.AdaptiveLearningEngine
import com.example.intelligence.AgentTaskLifecycleState
import com.example.intelligence.AutonomyLevel
import com.example.intelligence.BrainId
import com.example.intelligence.ContextAndNluEngine
import com.example.intelligence.ExecutionMonitor
import com.example.intelligence.HelperAgentType
import com.example.intelligence.HelperAgentsEngine
import com.example.intelligence.IntelligenceOrchestrator
import com.example.intelligence.IntelligenceSurface
import com.example.intelligence.JarvisIntentKind
import com.example.intelligence.JarvisPerformanceEngine
import com.example.intelligence.JarvisTaskManager
import com.example.intelligence.PerformanceMetricReport
import com.example.intelligence.QualityControlGate
import com.example.intelligence.SecurityAgent
import com.example.intelligence.SharedIntelligenceCore
import com.example.intelligence.ToolCategory
import com.example.intelligence.OrchestratorOutcome
import com.example.model.JarvisMode
import com.example.model.MemoryCategory
import com.example.model.UserProfileMemory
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
    private val webAgent: JarvisWebAgent = JarvisWebAgent(),
    val adaptiveLearningEngine: AdaptiveLearningEngine? = null,
    val executionMonitor: ExecutionMonitor? = null,
    val intelligenceOrchestrator: IntelligenceOrchestrator? = null,
    val profileMemoryProvider: () -> UserProfileMemory? = { null },
    private val securityAgent: SecurityAgent? = null,
    private val taskManager: JarvisTaskManager? = null,
    private val supabaseAiClient: SupabaseAiClient? = null
) {
    val repository = LearnV2Repository(appContext)
    val memoryManager: JarvisMemoryManager = JarvisMemoryManager.getInstance(appContext).also {
        it.attachSupabaseAiClient(supabaseAiClient)
    }
    val internalBrainManager = com.example.intelligence.JarvisInternalBrainManager.getInstance(appContext)
    val centralBrain = com.example.intelligence.CentralJarvisBrain.getInstance(appContext)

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

    private val _studyOrchestratorStatus = MutableStateFlow<String?>(null)
    val studyOrchestratorStatus: StateFlow<String?> = _studyOrchestratorStatus.asStateFlow()

    private val _navigateToLearnSignal = MutableStateFlow(0)
    val navigateToLearnSignal: StateFlow<Int> = _navigateToLearnSignal.asStateFlow()

    private val _pendingStudyImage = MutableStateFlow<PendingImageAttachment?>(null)
    val pendingStudyImage: StateFlow<PendingImageAttachment?> = _pendingStudyImage.asStateFlow()

    private val _replyingToStudyMessage = MutableStateFlow<StudyMessage?>(null)
    val replyingToStudyMessage: StateFlow<StudyMessage?> = _replyingToStudyMessage.asStateFlow()

    private val _studyDraftText = MutableStateFlow("")
    val studyDraftText: StateFlow<String> = _studyDraftText.asStateFlow()

    private val _lastStudyImagePath = MutableStateFlow<String?>(null)
    val lastStudyImagePath: StateFlow<String?> = _lastStudyImagePath.asStateFlow()

    fun updateStudyDraft(text: String) {
        _studyDraftText.value = text
    }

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

    fun createNewStudySession(persona: StudyPersona = StudyPersona.JARVIS_1_0): StudySession {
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

    fun uploadAnyFileToStudy(uri: Uri) {
        val resolver = appContext.contentResolver
        val rawMime = runCatching { resolver.getType(uri) }.getOrNull().orEmpty().lowercase(Locale.US)
        var displayName = "study_file"
        runCatching {
            resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = cursor.getString(idx)?.takeIf { it.isNotBlank() } ?: displayName
                }
            }
        }
        val lowerName = displayName.lowercase(Locale.US)
        when {
            rawMime == "application/pdf" || lowerName.endsWith(".pdf") -> uploadPdfToStudy(uri)
            rawMime.startsWith("image/") || lowerName.endsWith(".png") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") || lowerName.endsWith(".webp") -> attachStudyImage(uri)
            else -> {
                _pendingStudyImage.value = null
                _replyingToStudyMessage.value = null
                scope.launch {
                    val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "study_file.bin" }
                    val dir = java.io.File(appContext.filesDir, "study_files").apply { mkdirs() }
                    val outFile = java.io.File(dir, "${System.currentTimeMillis()}_$safeName")
                    val copied = runCatching {
                        resolver.openInputStream(uri)?.use { input ->
                            outFile.outputStream().use { output -> input.copyTo(output) }
                        }
                        outFile.exists() && outFile.length() > 0L
                    }.getOrDefault(false)
                    val cur = ensureActiveStudySession()
                    if (!copied) {
                        appendStudyAssistantMessage(cur, "Couldn't read **$displayName**. Try selecting another file.")
                        return@launch
                    }
                    val textSnippet = if (rawMime.startsWith("text/") || lowerName.endsWith(".txt") || lowerName.endsWith(".md") || lowerName.endsWith(".csv") || lowerName.endsWith(".json") || lowerName.endsWith(".kt") || lowerName.endsWith(".py") || lowerName.endsWith(".java") || lowerName.endsWith(".html")) {
                        runCatching { outFile.readText().trim().take(700) }.getOrNull().orEmpty()
                    } else ""
                    val previewNote = if (textSnippet.isNotBlank()) {
                        "Loaded **$displayName** (${rawMime.ifBlank { "file" }}). Ask any question about it!\n\nPreview:\n$textSnippet"
                    } else {
                        "Loaded **$displayName** (${outFile.length() / 1024} KB). Tell me how you'd like to analyze or study it."
                    }
                    appendStudyAssistantMessage(
                        session = cur,
                        text = previewNote,
                        attachmentLabel = displayName,
                        attachmentPath = outFile.absolutePath,
                        attachmentMimeType = rawMime.ifBlank { "application/octet-stream" }
                    )
                    _learnRoute.value = LearnRoute.STUDY
                }
            }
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
        runCatching {
            com.example.intelligence.AcademicAndScheduleIntelligenceEngine.getInstance(appContext)
                .markTopicRecentlyViewedOrStudied("${pdf.title} ${pdf.subject}")
        }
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
        val savedPath = runCatching {
            pdfManager.saveAttachmentBitmap(bmp, "study_att").absolutePath
        }.getOrNull()
        _pendingStudyImage.value = PendingImageAttachment(
            bitmap = bmp,
            label = "Study Photo",
            isHandwrittenNote = false,
            savedFilePath = savedPath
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
            val startedAtMs = System.currentTimeMillis()
            vaultRepository.logGeneralInteraction("Study", "Study: ${text.take(70)}", "Learn", text.take(40))
            var session = ensureActiveStudySession()

            // 0. Zero-Trust Security Agent Gate (prompt injection & secret hygiene)
            val secEval = securityAgent?.evaluateUserInput(text)
            if (secEval != null && !secEval.allowed) {
                val blocked = StudyMessage(
                    id = UUID.randomUUID().toString(),
                    isFromUser = false,
                    text = secEval.blockMessage ?: "Blocked unsafe study instruction."
                )
                repository.upsertStudySession(
                    session.copy(messages = session.messages + StudyMessage(id = UUID.randomUUID().toString(), isFromUser = true, text = displayMsg) + blocked)
                )
                return@launch
            }

            // 1. Natural Language & Colloquial Intent Normalization
            val normalizedText = ContextAndNluEngine.normalizeNaturalText(text)
            val cleanInput = normalizedText.trim().ifBlank { text }
            val dispatchPlan = HelperAgentsEngine.classifyAndRoute(
                rawInput = cleanInput,
                hasAttachedImage = effectiveBitmap != null,
                inStudyMode = true
            )

            // 1b. Connected Internal Brain & Autonomous State Management (shared across Study & Main Chat)
            val brainCmd = internalBrainManager.tryHandleBrainCommand(
                rawInput = text,
                preferredAddress = vaultRepository.getPreferredAddress(),
                onAutonomousToggled = { enabled ->
                    intelligenceOrchestrator?.operatingMode = if (enabled) {
                        com.example.intelligence.ExecutionOperatingMode.AUTHORIZED_AUTONOMOUS
                    } else {
                        com.example.intelligence.ExecutionOperatingMode.ACTIVE_FOREGROUND
                    }
                    if (enabled) {
                        vaultRepository.updateSettings { it.copy(autopilotEnabled = true) }
                    }
                }
            )
            if (brainCmd.handled) {
                val brainMsg = StudyMessage(id = UUID.randomUUID().toString(), isFromUser = false, text = brainCmd.reply)
                repository.upsertStudySession(
                    session.copy(messages = session.messages + StudyMessage(id = UUID.randomUUID().toString(), isFromUser = true, text = displayMsg) + brainMsg)
                )
                return@launch
            }

            // 2. Personality, Wit & Provocation Guard (JARVIS remains witty in Study Mode!)
            com.example.viewmodel.JarvisPersonalityEngine.handleProvocation(cleanInput)?.let { jokeReply ->
                val jokeMsg = StudyMessage(id = UUID.randomUUID().toString(), isFromUser = false, text = jokeReply)
                repository.upsertStudySession(session.copy(messages = session.messages + StudyMessage(id = UUID.randomUUID().toString(), isFromUser = true, text = displayMsg) + jokeMsg))
                JarvisPerformanceEngine.recordMetric(
                    PerformanceMetricReport("StudyProvocation", 0L, System.currentTimeMillis() - startedAtMs, true, "LOCAL_OFFLINE")
                )
                return@launch
            }

            // 3. System / Diagnostics / Device Actions right from Study Mode (100% shared brain!)
            val analysis = ContextAndNluEngine.analyze(
                rawInput = cleanInput,
                activeForegroundApp = phoneControlManager.getActiveForegroundLabel()
            )
            val pluginMatchesHighConfidence = intelligenceOrchestrator?.resolvedPluginManager
                ?.selectCandidatePlugins(
                    com.example.intelligence.PluginRequest(
                        rawInput = cleanInput,
                        normalizedText = analysis.normalizedText
                    ),
                    minScore = 84
                )?.isNotEmpty() == true
            val shouldInterceptDirect = intelligenceOrchestrator != null && effectiveBitmap == null && (
                analysis.selectedTools.contains(ToolCategory.DEVICE_APP_LAUNCH) ||
                    dispatchPlan.isBrainInventoryQuery ||
                    dispatchPlan.isToolsInventoryQuery ||
                    dispatchPlan.isSystemDiagnosticsQuery ||
                    dispatchPlan.isRememberProjectRequest ||
                    pluginMatchesHighConfidence
                )
            if (shouldInterceptDirect && intelligenceOrchestrator != null) {
                _studyOrchestratorStatus.value = dispatchPlan.statusBannerText
                val orchestratorResult = intelligenceOrchestrator.processCommandAsync(
                    rawInput = cleanInput,
                    autonomyLevel = AutonomyLevel.LEVEL_3_APPROVED,
                    hasActivePdfOrStudyTopic = session.pdfId != null,
                    onOpenStudyWorkspace = { "Study Workspace" },
                    onRunFullDiagnosticsText = { liveStatuses ->
                        com.example.intelligence.SelfDiagnosticEngine.formatUnifiedDiagnosticReport(
                            intelChecks = com.example.intelligence.SelfDiagnosticEngine.buildIntelligenceChecks(
                                devicePort = phoneControlManager,
                                executionMonitor = executionMonitor ?: ExecutionMonitor(appContext, adaptiveLearningEngine ?: AdaptiveLearningEngine(appContext)),
                                learningEngine = adaptiveLearningEngine ?: AdaptiveLearningEngine(appContext),
                                memoryManager = memoryManager,
                                speechManager = com.example.hardware.JarvisSpeechManager(appContext),
                                permissionManager = com.example.hardware.JarvisPermissionManager(appContext),
                                autonomyLevel = AutonomyLevel.LEVEL_3_APPROVED,
                                autopilotEnabled = vaultRepository.settings.value.autopilotEnabled,
                                isOnline = phoneControlManager.isNetworkConnected()
                            ),
                            brainStatuses = liveStatuses,
                            changelog = HelperAgentsEngine.SYSTEM_CHANGELOG,
                            securitySummary = securityAgent?.buildAuditSummary().orEmpty(),
                            edgeDiagnostic = supabaseAiClient?.lastDiagnosticResult?.value
                        )
                    }
                )
                _studyOrchestratorStatus.value = null
                if (orchestratorResult is OrchestratorOutcome.ExecutedReply) {
                    val execMsg = StudyMessage(id = UUID.randomUUID().toString(), isFromUser = false, text = orchestratorResult.replyText)
                    repository.upsertStudySession(session.copy(messages = session.messages + StudyMessage(id = UUID.randomUUID().toString(), isFromUser = true, text = displayMsg) + execMsg))
                    JarvisPerformanceEngine.recordMetric(
                        PerformanceMetricReport("StudyOrchestratorAction", 0L, System.currentTimeMillis() - startedAtMs, true, "ORCHESTRATOR")
                    )
                    return@launch
                }
            }

            val priorTurns = SharedIntelligenceCore.studyMessagesToTurns(session.messages)
            val preOnline = !vaultRepository.settings.value.offlineModeForced && phoneControlManager.isNetworkConnected()
            val earlyPdf = session.pdfId?.let { id -> vaultRepository.pdfs.value.firstOrNull { it.id == id } }
            val sharedAnalysis = SharedIntelligenceCore.analyzeTurn(
                surface = IntelligenceSurface.STUDY_TUTOR,
                rawInput = cleanInput,
                sessionTurns = priorTurns,
                memoryManager = memoryManager,
                attachedPdf = earlyPdf,
                pdfs = vaultRepository.pdfs.value,
                currentMode = JarvisMode.STUDY,
                isOnline = preOnline,
                offlineForced = vaultRepository.settings.value.offlineModeForced,
                supabaseConfigured = supabaseAiClient?.isConfigured() == true,
                lastEdgeDiagnostic = supabaseAiClient?.lastDiagnosticResult?.value
            )

            val isCasualTurn = sharedAnalysis.isGreeting || sharedAnalysis.isCasualTurn
            val updatedTitle = if ((session.title == "New Study" || session.title == "Study Session") && !isCasualTurn) {
                session.pdfTitle ?: cleanInput.take(40)
            } else {
                session.title
            }
            val userMsg = StudyMessage(
                id = UUID.randomUUID().toString(),
                isFromUser = true,
                text = displayMsg,
                attachmentLabel = effectiveLabel,
                attachmentPath = staged?.savedFilePath,
                attachmentMimeType = if (staged?.savedFilePath != null) "image/png" else null
            )
            session = session.copy(
                title = updatedTitle,
                messages = session.messages + userMsg
            )
            repository.upsertStudySession(session)

            if (effectiveBitmap == null && JarvisResearchClassifier.isImageRefineRequest(cleanInput)) {
                refineStudyImage(cleanInput)
                return@launch
            }
            if (effectiveBitmap == null && JarvisResearchClassifier.isImageGenRequest(cleanInput)) {
                generateStudyAiImage(cleanInput)
                return@launch
            }

            val attachedPdf = earlyPdf
                ?: resolveOrScanPdfByHint(cleanInput).also { found ->
                    if (found != null) {
                        session = session.copy(pdfId = found.id, pdfTitle = found.title)
                        repository.upsertStudySession(session)
                    }
                }

            // 3b. Ask concise clarification on genuinely incomplete/ambiguous stems (when not answering a Socratic confirmation)
            if (effectiveBitmap == null &&
                !session.awaitingUnderstandConfirm &&
                sharedAnalysis.intentKind == JarvisIntentKind.AMBIGUOUS_OR_INCOMPLETE &&
                sharedAnalysis.clarificationQuestion != null
            ) {
                val clarifyMsg = StudyMessage(
                    id = UUID.randomUUID().toString(),
                    isFromUser = false,
                    text = sharedAnalysis.clarificationQuestion
                )
                repository.upsertStudySession(session.copy(messages = session.messages + clarifyMsg, awaitingUnderstandConfirm = false))
                return@launch
            }

            // 4. Semantic Caching for general stateless study queries in Jarvis 1.0 mode
            if (effectiveBitmap == null && !isCasualTurn && sharedAnalysis.coreference == null &&
                session.persona == StudyPersona.JARVIS_1_0 && JarvisPerformanceEngine.isCacheableQuery(cleanInput)
            ) {
                val cached = JarvisPerformanceEngine.getCachedResponse(cleanInput)
                if (!cached.isNullOrBlank()) {
                    val jMsg = StudyMessage(id = UUID.randomUUID().toString(), isFromUser = false, text = cached)
                    repository.upsertStudySession(session.copy(messages = session.messages + jMsg))
                    JarvisPerformanceEngine.recordMetric(
                        PerformanceMetricReport("StudyCacheHit", 0L, System.currentTimeMillis() - startedAtMs, true, "CACHE")
                    )
                    return@launch
                }
            }

            // 5. Gather Student Past Weak Areas & Adaptive Learning Context
            val lowScoreAttempts = learnHistory.value.filter { it.percent < 65 }.take(4)
            val weakAreasSummary = if (lowScoreAttempts.isNotEmpty()) {
                "Recent Student Weak Areas: " + lowScoreAttempts.joinToString("; ") { "${it.pdfTitle} (${it.percent}%)" }
            } else ""
            val adaptiveContext = adaptiveLearningEngine?.buildAdaptiveContextSummary().orEmpty()
            val studentPerfCombined = listOf(weakAreasSummary, adaptiveContext).filter { it.isNotBlank() }.joinToString(" • ")

            val unifiedBrainContext = centralBrain.prepareUnifiedContext(
                surface = IntelligenceSurface.STUDY_TUTOR,
                rawInput = cleanInput,
                sessionTurns = priorTurns,
                currentMode = JarvisMode.STUDY,
                isOnline = preOnline,
                offlineForced = vaultRepository.settings.value.offlineModeForced,
                supabaseConfigured = supabaseAiClient?.isConfigured() == true,
                attachedPdf = earlyPdf,
                pdfsOverride = vaultRepository.pdfs.value,
                skipAutoCorrectionSave = true
            )

            val isOnline = !vaultRepository.settings.value.offlineModeForced && phoneControlManager.isNetworkConnected()
            if (isOnline) {
                _isStudyThinking.value = true
                val shouldResearch = !isCasualTurn && !sharedAnalysis.isCorrection && (
                    dispatchPlan.shouldUseWebResearch ||
                        JarvisResearchClassifier.needsStudyResearch(cleanInput) ||
                        JarvisResearchClassifier.needsOnlineResearch(cleanInput)
                    )
                _studyOrchestratorStatus.value = if (sharedAnalysis.isGreeting) "JARVIS replying..." else dispatchPlan.statusBannerText
                _studyStreamingReply.value = ""

                // 6. Parallel Pre-Fetching via JarvisPerformanceEngine (PDF bitmaps + Cohere semantic memory + Tavily/Serper research)
                val (pageBitmaps, relevantMemoriesFormatted, researchContext) = JarvisPerformanceEngine.executeParallel3(
                    taskA = {
                        attachedPdf?.filePath?.takeIf { it.isNotBlank() }?.let { path ->
                            pdfManager.renderDistributedPdfPages(path, maxPages = 4)
                        }.orEmpty()
                    },
                    taskB = {
                        if (isCasualTurn) ""
                        else {
                            val relevantMemories = memoryManager.retrieveRelevantMemoriesSemantic(cleanInput, maxItems = 4)
                            memoryManager.formatMemoriesForPrompt(relevantMemories)
                        }
                    },
                    taskC = {
                        if (shouldResearch) {
                            runCatching {
                                val bundle = webAgent.researchTopic(cleanInput, isAcademicFocus = true)
                                if (bundle.hasVerifiedData || bundle.unavailableSources.isNotEmpty() || bundle.searchErrors.isNotEmpty()) {
                                    JarvisPromptEngine.formatResearchBundleForPrompt(bundle)
                                } else ""
                            }.getOrDefault("")
                        } else ""
                    },
                    combiner = { a, b, c -> Triple(a, b, c) }
                )

                val incompleteTasks = taskManager?.getIncompleteTasks().orEmpty()
                val agentAddendum = HelperAgentsEngine.buildAgentInstructionsAddendum(dispatchPlan, incompleteTasks)
                val intelligenceAddendum = buildString {
                    append(sharedAnalysis.promptAddendum)
                    if (unifiedBrainContext.knowledgeAddendum.isNotBlank()) {
                        append("\n").append(unifiedBrainContext.knowledgeAddendum)
                    }
                    if (agentAddendum.isNotBlank()) append("\n").append(agentAddendum)
                    analysis.ambiguityQuestion?.let { append("\nClarification Note: $it") }
                }.trim()
                val trackedTask = if (!isCasualTurn && (dispatchPlan.isPlanningGoal || dispatchPlan.isCodingTask || dispatchPlan.shouldUseWebResearch)) {
                    taskManager?.createTask(
                        title = "Study: ${cleanInput.take(56)}",
                        goal = cleanInput,
                        assignedAgents = dispatchPlan.helperAgents,
                        initialState = AgentTaskLifecycleState.RUNNING
                    )
                } else null

                val sb = StringBuilder()

                val preferredAddr = vaultRepository.getPreferredAddress()
                memoryManager.parsePreferredAddressRequest(cleanInput)?.let { newAddr ->
                    vaultRepository.setPreferredAddress(newAddr)
                }
                val liveAddress = vaultRepository.getPreferredAddress()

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
                        researchContext = researchContext,
                        intelligenceContextAddendum = intelligenceAddendum,
                        studentPerformanceSummary = studentPerfCombined,
                        preferredBrain = dispatchPlan.primaryBrain,
                        preferredAddress = liveAddress
                    ).collect { partial ->
                        sb.clear()
                        sb.append(partial)
                        _studyStreamingReply.value = partial
                    }
                }
                _studyStreamingReply.value = null
                _studyOrchestratorStatus.value = null
                _isStudyThinking.value = false
                val rawAiText = sb.toString().trim()
                val aiText = if (rawAiText.isNotBlank()) {
                    QualityControlGate.validateAndRefine(
                        candidateReply = rawAiText,
                        analysis = sharedAnalysis,
                        userName = profileMemoryProvider()?.userName?.takeIf { it.isNotBlank() } ?: liveAddress
                    ) {
                        LearnV2Engine.buildOfflineStudyReply(
                            session = session,
                            userText = cleanInput,
                            attachedPdf = attachedPdf,
                            weakAreaNote = weakAreasSummary,
                            precomputedAnalysis = sharedAnalysis
                        ).replyText
                    }
                } else ""

                if (aiText.isNotBlank()) {
                    if (trackedTask != null) {
                        taskManager?.transitionTask(
                            taskId = trackedTask.id,
                            newState = AgentTaskLifecycleState.COMPLETED,
                            agent = dispatchPlan.helperAgents.firstOrNull() ?: HelperAgentType.REASONING,
                            brainUsed = dispatchPlan.primaryBrain,
                            logMessage = "Completed Study orchestration reply",
                            resultSummary = aiText.take(240)
                        )
                    }
                    val studyMediaLabel = attachedPdf?.title ?: if (effectiveBitmap != null) "Study Image" else null
                    centralBrain.recordTurnOutcome(
                        cleanInput,
                        aiText,
                        surface = IntelligenceSurface.STUDY_TUTOR,
                        mediaLabel = studyMediaLabel
                    )
                    if (effectiveBitmap == null && !isCasualTurn && sharedAnalysis.coreference == null &&
                        session.persona == StudyPersona.JARVIS_1_0 && JarvisPerformanceEngine.isCacheableQuery(cleanInput)
                    ) {
                        JarvisPerformanceEngine.putCachedResponse(cleanInput, aiText)
                    }
                    val lower = cleanInput.lowercase()
                    val advancedIdx = if (session.awaitingUnderstandConfirm &&
                        (lower == "yes" || lower.contains("understand") || lower.contains("got it") || lower == "ok")
                    ) session.currentConceptIndex + 1 else session.currentConceptIndex
                    val jMsg = StudyMessage(id = UUID.randomUUID().toString(), isFromUser = false, text = aiText)
                    repository.upsertStudySession(
                        session.copy(
                            messages = session.messages + jMsg,
                            currentConceptIndex = advancedIdx,
                            awaitingUnderstandConfirm = !isCasualTurn && aiText.contains("Do you understand this part?", ignoreCase = true)
                        )
                    )
                    return@launch
                } else if (trackedTask != null) {
                    taskManager?.transitionTask(
                        taskId = trackedTask.id,
                        newState = AgentTaskLifecycleState.FAILED,
                        agent = HelperAgentType.SYSTEM,
                        logMessage = "Online study stream empty; falling back to offline Study engine"
                    )
                }
            }

            // Clean offline teacher or structured Ideas & Knowledge brainstorm powered by CentralJarvisBrain
            if (centralBrain.ideasEngine.isIdeaOrKnowledgeSynthesisRequest(cleanInput)) {
                val ideaReply = centralBrain.processLocalUnifiedTurn(
                    ctx = unifiedBrainContext,
                    sessionTurns = priorTurns,
                    batteryPercent = phoneControlManager.getBatteryPercent(),
                    weatherSummary = vaultRepository.getCachedWeather()
                )
                val studyMediaLabel = attachedPdf?.title ?: if (effectiveBitmap != null) "Study Image" else null
                centralBrain.recordTurnOutcome(
                    cleanInput,
                    ideaReply.replyText,
                    surface = IntelligenceSurface.STUDY_TUTOR,
                    mediaLabel = studyMediaLabel
                )
                val jMsg = StudyMessage(id = UUID.randomUUID().toString(), isFromUser = false, text = ideaReply.replyText)
                repository.upsertStudySession(session.copy(messages = session.messages + jMsg))
                return@launch
            }

            val socratic = LearnV2Engine.buildOfflineStudyReply(
                session = session,
                userText = cleanInput,
                attachedPdf = attachedPdf,
                weakAreaNote = weakAreasSummary,
                precomputedAnalysis = sharedAnalysis
            )
            centralBrain.recordTurnOutcome(
                cleanInput,
                socratic.replyText,
                surface = IntelligenceSurface.STUDY_TUTOR,
                mediaLabel = attachedPdf?.title
            )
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

    fun editAndResendStudyMessage(messageId: String, editedText: String) {
        val clean = editedText.trim()
        if (clean.isEmpty()) return
        val session = activeStudySession.value ?: return
        val editedSession = repository.editAndTruncateStudyMessage(session.id, messageId, clean) ?: return
        scope.launch {
            if (JarvisResearchClassifier.isImageRefineRequest(clean)) {
                refineStudyImage(clean)
                return@launch
            }
            if (JarvisResearchClassifier.isImageGenRequest(clean)) {
                generateStudyAiImage(clean)
                return@launch
            }
            val earlyPdf = editedSession.pdfId?.let { id -> vaultRepository.pdfs.value.firstOrNull { it.id == id } }
            val preOnline = !vaultRepository.settings.value.offlineModeForced && phoneControlManager.isNetworkConnected()
            val priorTurns = SharedIntelligenceCore.studyMessagesToTurns(editedSession.messages.dropLast(1))
            val sharedAnalysis = SharedIntelligenceCore.analyzeTurn(
                surface = IntelligenceSurface.STUDY_TUTOR,
                rawInput = clean,
                sessionTurns = priorTurns,
                memoryManager = memoryManager,
                attachedPdf = earlyPdf,
                pdfs = vaultRepository.pdfs.value,
                currentMode = JarvisMode.STUDY,
                isOnline = preOnline,
                offlineForced = vaultRepository.settings.value.offlineModeForced,
                supabaseConfigured = supabaseAiClient?.isConfigured() == true,
                lastEdgeDiagnostic = supabaseAiClient?.lastDiagnosticResult?.value
            )
            if (preOnline) {
                _isStudyThinking.value = true
                _studyOrchestratorStatus.value = "Regenerating updated study question..."
                _studyStreamingReply.value = ""
                val sb = StringBuilder()
                val liveAddress = vaultRepository.getPreferredAddress()
                runCatching {
                    val pages = earlyPdf?.filePath?.takeIf { it.isNotBlank() }?.let { path ->
                        pdfManager.renderDistributedPdfPages(path, maxPages = 4)
                    }.orEmpty()
                    aiRepository.streamStudyV2Reply(
                        userMessage = clean,
                        persona = editedSession.persona,
                        pdfItem = earlyPdf,
                        pageBitmaps = pages,
                        history = editedSession.messages.dropLast(1),
                        attachedImage = null,
                        awaitingUnderstandConfirm = false,
                        relevantMemoriesSummary = "",
                        researchContext = "",
                        intelligenceContextAddendum = sharedAnalysis.promptAddendum,
                        studentPerformanceSummary = "",
                        preferredBrain = BrainId.OPENROUTER,
                        preferredAddress = liveAddress
                    ).collect { partial ->
                        sb.clear()
                        sb.append(partial)
                        _studyStreamingReply.value = partial
                    }
                }
                _studyStreamingReply.value = null
                _studyOrchestratorStatus.value = null
                _isStudyThinking.value = false
                val aiText = sb.toString().trim()
                if (aiText.isNotBlank()) {
                    val latest = activeStudySession.value ?: editedSession
                    val replyMsg = StudyMessage(id = UUID.randomUUID().toString(), isFromUser = false, text = aiText)
                    repository.upsertStudySession(latest.copy(messages = latest.messages + replyMsg))
                    return@launch
                }
            }
            val latest = activeStudySession.value ?: editedSession
            val socratic = LearnV2Engine.buildOfflineStudyReply(
                session = latest,
                userText = clean,
                attachedPdf = earlyPdf,
                precomputedAnalysis = sharedAnalysis
            )
            val fallbackMsg = StudyMessage(id = UUID.randomUUID().toString(), isFromUser = false, text = socratic.replyText)
            repository.upsertStudySession(latest.copy(messages = latest.messages + fallbackMsg))
        }
    }

    fun generateStudyAiImage(rawPrompt: String) {
        val addr = vaultRepository.getPreferredAddress()
        val cleanPrompt = rawPrompt
            .replace(Regex("^(?:please\\s+|jarvis[,\\s]*)?(?:generate|create|make|draw|paint|design|render)\\s+(?:an?\\s+)?(?:ai\\s+)?(?:image|picture|photo|pic|artwork|illustration|diagram|portrait|logo|sketch)\\s*(?:of|for)?\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
        val session = ensureActiveStudySession()
        if (cleanPrompt.length < 3) {
            appendStudyAssistantMessage(session, "Tell me what diagram or study image you want me to generate, $addr (for example: \"Generate image of a labeled Carnot heat engine diagram\").")
            return
        }
        scope.launch {
            if (vaultRepository.settings.value.offlineModeForced || !phoneControlManager.isNetworkConnected()) {
                appendStudyAssistantMessage(session, "Connect to the internet (and disable Offline Mode) to generate live AI study diagrams/images, $addr.")
                return@launch
            }
            _isStudyThinking.value = true
            _studyOrchestratorStatus.value = "Generating study visual..."
            _studyStreamingReply.value = "Creating study diagram for \"$cleanPrompt\"..."
            val (bmp, detailOrError) = aiRepository.generateImageFromPrompt(cleanPrompt)
            _studyStreamingReply.value = null
            _studyOrchestratorStatus.value = null
            _isStudyThinking.value = false
            val latest = activeStudySession.value ?: session
            if (bmp != null) {
                val outFile = pdfManager.saveBitmapToCreationPng(bmp, "study_art")
                _lastStudyImagePath.value = outFile.absolutePath
                vaultRepository.addCreation(cleanPrompt.take(55), "Study AI Diagram", outFile.absolutePath)
                runCatching {
                    val sbRepo = com.example.data.SupabaseRepository(appContext)
                    if (sbRepo.configState.value.isConnected) {
                        sbRepo.uploadLocalFileToStorage("users/study/studio/${outFile.name}", outFile, "image/png")
                    }
                }
                val caption = detailOrError?.let { "\n$it" }.orEmpty()
                val msg = StudyMessage(
                    id = UUID.randomUUID().toString(),
                    isFromUser = false,
                    text = "Here is the study visual for \"$cleanPrompt\", $addr!$caption\n[STUDIO_IMG:${outFile.absolutePath}]",
                    attachmentLabel = cleanPrompt.take(40),
                    attachmentPath = outFile.absolutePath,
                    attachmentMimeType = "image/png"
                )
                repository.upsertStudySession(latest.copy(messages = latest.messages + msg))
            } else {
                appendStudyAssistantMessage(latest, "Couldn't generate that study image right now: ${detailOrError ?: "Service unavailable."}")
            }
        }
    }

    fun refineStudyImage(instruction: String, explicitImagePath: String? = null) {
        val addr = vaultRepository.getPreferredAddress()
        val cleanInstr = instruction.trim().ifBlank { "Improve clarity, contrast, labels, and diagram quality." }
        val bmp = when {
            !explicitImagePath.isNullOrBlank() -> runCatching { android.graphics.BitmapFactory.decodeFile(explicitImagePath) }.getOrNull()
            _pendingStudyImage.value?.bitmap != null -> _pendingStudyImage.value?.bitmap
            !_lastStudyImagePath.value.isNullOrBlank() -> runCatching { android.graphics.BitmapFactory.decodeFile(_lastStudyImagePath.value) }.getOrNull()
            else -> null
        }
        val session = ensureActiveStudySession()
        if (bmp == null) {
            appendStudyAssistantMessage(session, "Attach or generate a study image first, then tell me how to refine it, $addr.")
            return
        }
        scope.launch {
            if (vaultRepository.settings.value.offlineModeForced || !phoneControlManager.isNetworkConnected()) {
                appendStudyAssistantMessage(session, "Please go online to refine that study image, $addr.")
                return@launch
            }
            _isStudyThinking.value = true
            _studyOrchestratorStatus.value = "Refining study image..."
            _studyStreamingReply.value = "Refining study visual ($cleanInstr)..."
            val (refined, detail) = aiRepository.refineImageWithPrompt(bmp, cleanInstr)
            _studyStreamingReply.value = null
            _studyOrchestratorStatus.value = null
            _isStudyThinking.value = false
            val latest = activeStudySession.value ?: session
            if (refined != null) {
                val outFile = pdfManager.saveBitmapToCreationPng(refined, "study_refined")
                _lastStudyImagePath.value = outFile.absolutePath
                vaultRepository.addCreation("Study Refined: ${cleanInstr.take(45)}", "Refined Study PNG", outFile.absolutePath)
                val msg = StudyMessage(
                    id = UUID.randomUUID().toString(),
                    isFromUser = false,
                    text = "Done, $addr! Refined study visual ($cleanInstr):${detail?.let { "\n$it" }.orEmpty()}\n[STUDIO_IMG:${outFile.absolutePath}]",
                    attachmentLabel = "Refined Visual",
                    attachmentPath = outFile.absolutePath,
                    attachmentMimeType = "image/png"
                )
                repository.upsertStudySession(latest.copy(messages = latest.messages + msg))
            } else {
                appendStudyAssistantMessage(latest, "Couldn't refine that study image: ${detail ?: "Service unavailable."}")
            }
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

            val weakAreas = learnHistory.value.filter { it.percent < 65 }.take(3).map { it.pdfTitle }.joinToString(", ")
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
                        level = current.level,
                        studentWeakAreasSummary = weakAreas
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

            val coachSummary = LearnV2Engine.buildAssessmentCoachSummary(
                type = current.type,
                score = score,
                totalMarks = feedbacks.size,
                feedbacks = feedbacks,
                pdfTitle = current.selectedPdfLabel
            )

            // If user struggled, save weak topic note so future study/assessments adapt
            if (pct < 65) {
                val missedDetails = feedbacks.filter { !it.isCorrect }.take(3).joinToString("; ") { "Q${it.questionIndex}: ${it.prompt.take(30)}" }
                memoryManager.saveMemory(
                    MemoryCategory.EDUCATION_LEARNING,
                    "AssessmentWeak_${current.type.name}_${current.selectedPdfLabel.take(16)}",
                    "Struggled on $missedDetails (${current.selectedPdfLabel})"
                )
                adaptiveLearningEngine?.recordUserCorrection("Weak on $missedDetails for ${current.selectedPdfLabel}")
            }
            JarvisPerformanceEngine.invalidateUserDataCaches()

            _assessmentState.update {
                it.copy(
                    isGenerating = false,
                    isActive = false,
                    isSubmitted = true,
                    feedbacks = feedbacks,
                    score = score,
                    totalMarks = feedbacks.size,
                    statusNote = coachSummary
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
        runCatching {
            com.example.intelligence.AcademicAndScheduleIntelligenceEngine.getInstance(appContext)
                .markTopicRecentlyViewedOrStudied("${pdf.title} ${pdf.subject}")
        }
        _pendingStudyImage.value = null
        _replyingToStudyMessage.value = null
        val existing = activeStudySession.value
        val target = if (existing == null || (existing.pdfId != null && existing.pdfId != pdf.id && existing.messages.isNotEmpty())) {
            repository.createNewStudySession(
                title = pdf.title,
                pdfId = pdf.id,
                pdfTitle = pdf.title,
                persona = existing?.persona ?: StudyPersona.JARVIS_1_0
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
        appendStudyAssistantMessage(
            session = target,
            text = "Got it. ${pdf.title} is here. Let's start.",
            attachmentLabel = pdf.title,
            attachmentPath = pdf.filePath,
            attachmentMimeType = "application/pdf"
        )
        _learnRoute.value = LearnRoute.STUDY
    }

    private fun appendStudyAssistantMessage(
        session: StudySession,
        text: String,
        attachmentLabel: String? = null,
        attachmentPath: String? = null,
        attachmentMimeType: String? = null
    ) {
        val msg = StudyMessage(
            id = UUID.randomUUID().toString(),
            isFromUser = false,
            text = text,
            attachmentLabel = attachmentLabel,
            attachmentPath = attachmentPath,
            attachmentMimeType = attachmentMimeType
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
