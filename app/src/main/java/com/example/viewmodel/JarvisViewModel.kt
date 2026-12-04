package com.example.viewmodel

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.IncomingShareContent
import com.example.data.JarvisAiRepository
import com.example.data.JarvisCredentialVault
import com.example.data.JarvisFirestoreRepository
import com.example.data.JarvisMemoryManager
import com.example.data.JarvisPdfManager
import com.example.data.JarvisPdfTextExtractor
import com.example.data.JarvisMathEngine
import com.example.model.JarvisMemoryItem
import com.example.model.MemoryCategory
import com.example.data.JarvisQuizBank
import com.example.data.JarvisVaultRepository
import com.example.data.JarvisWebAgent
import com.example.data.SupabaseRepository
import com.example.diagnostics.JarvisStepNotifier
import com.example.hardware.JarvisAccessibilityService
import com.example.hardware.JarvisBackgroundService
import com.example.hardware.JarvisCallScreeningService
import com.example.hardware.JarvisDiagnostics
import com.example.hardware.JarvisFloatingService
import com.example.hardware.JarvisNotificationListenerService
import com.example.hardware.JarvisPermissionManager
import com.example.hardware.JarvisScreenShareManager
import com.example.hardware.JarvisSpeechManager
import com.example.hardware.JarvisUnlockReceiver
import com.example.hardware.PhoneControlManager
import com.example.intelligence.AdaptiveLearningEngine
import com.example.intelligence.AutonomyLevel
import com.example.intelligence.AutopilotProposal
import com.example.intelligence.ExecutionMonitor
import com.example.intelligence.IntelligenceOrchestrator
import com.example.intelligence.OrchestratorOutcome
import com.example.intelligence.PendingActionConfirmation
import com.example.intelligence.SelfDiagnosticEngine
import com.example.model.BluetoothDeviceInfo
import com.example.model.CallButlerLog
import com.example.model.ChatMessageRecord
import com.example.model.CreationItem
import com.example.model.DeviceControlsState
import com.example.model.DiagnosticReport
import com.example.model.DraftReplyState
import com.example.model.EmergencyProfile
import com.example.model.ExamResultItem
import com.example.model.ExpenseItem
import com.example.model.FavouriteMediaItem
import com.example.model.FetchedSourceContent
import com.example.model.HealthSleepLog
import com.example.model.InboxNotification
import com.example.model.JarvisMode
import com.example.model.JarvisSettingsState
import com.example.model.MessageSender
import com.example.model.NoteItem
import com.example.model.PdfVaultItem
import com.example.model.PendingImageAttachment
import com.example.model.PortalCredential
import com.example.model.QuizQuestion
import com.example.model.QuizState
import com.example.model.ResearchBundle
import com.example.model.SavedImageItem
import com.example.model.ScamAlertItem
import com.example.model.SupabaseConfig
import com.example.model.SystemConsciousnessState
import com.example.model.TaskItem
import com.example.model.TimelineEntry
import com.example.model.TimetableEntry
import com.example.model.UiState
import com.example.model.UserProfileMemory
import com.example.model.VoiceGender
import com.example.model.VoicePersona
import com.example.model.VoiceSpeed
import com.example.model.VoiceStyle
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.random.Random

private const val TAG = "JarvisVM"
private const val STOP_TIMEOUT_MS = 5000L

class JarvisViewModel(
    private val repository: JarvisFirestoreRepository,
    private val aiRepository: JarvisAiRepository,
    private val phoneControlManager: PhoneControlManager,
    private val speechManager: JarvisSpeechManager,
    private val currentUserId: String,
    private val userDisplayName: String?,
    private val appContext: Context,
    private val userEmail: String? = null,
    private val supabaseRepository: SupabaseRepository = SupabaseRepository(appContext),
    private val vaultRepository: JarvisVaultRepository = JarvisVaultRepository(appContext),
    private val pdfManager: JarvisPdfManager = JarvisPdfManager(appContext),
    private val webAgent: JarvisWebAgent = JarvisWebAgent(),
    private val credentialVault: JarvisCredentialVault = JarvisCredentialVault(appContext),
    private val diagnosticsEngine: JarvisDiagnostics = JarvisDiagnostics(appContext, JarvisPermissionManager(appContext), speechManager),
    val memoryManager: JarvisMemoryManager = JarvisMemoryManager.getInstance(appContext),
    private val isFirebaseOfflineMode: Boolean = false
) : ViewModel() {

    val persistentMemories: StateFlow<List<JarvisMemoryItem>> = memoryManager.memories
    val isAutoMemoryEnabled: StateFlow<Boolean> = memoryManager.isAutoCollectionEnabled

    val profileState: StateFlow<UiState<UserProfileMemory?>> =
        repository.observeProfileMemory(currentUserId)
            .map<UserProfileMemory?, UiState<UserProfileMemory?>> { UiState.Success(it) }
            .catch { error -> emit(mapFlowError("profile", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val tasksState: StateFlow<UiState<List<TaskItem>>> =
        repository.observeTasks(currentUserId)
            .map<List<TaskItem>, UiState<List<TaskItem>>> { UiState.Success(it) }
            .catch { error -> emit(mapFlowError("tasks", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val timetableState: StateFlow<UiState<List<TimetableEntry>>> =
        repository.observeTimetable(currentUserId)
            .map<List<TimetableEntry>, UiState<List<TimetableEntry>>> { UiState.Success(it) }
            .catch { error -> emit(mapFlowError("timetable", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val messagesState: StateFlow<UiState<List<ChatMessageRecord>>> =
        repository.observeMessages(currentUserId)
            .map<List<ChatMessageRecord>, UiState<List<ChatMessageRecord>>> { UiState.Success(it) }
            .catch { error -> emit(mapFlowError("messages", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val notificationsState: StateFlow<UiState<List<InboxNotification>>> =
        repository.observeNotifications(currentUserId)
            .map<List<InboxNotification>, UiState<List<InboxNotification>>> { UiState.Success(it) }
            .catch { error -> emit(mapFlowError("notifications", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val notesState: StateFlow<UiState<List<NoteItem>>> =
        repository.observeNotes(currentUserId)
            .map<List<NoteItem>, UiState<List<NoteItem>>> { UiState.Success(it) }
            .catch { error -> emit(mapFlowError("notes", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val imagesState: StateFlow<UiState<List<SavedImageItem>>> =
        repository.observeImages(currentUserId)
            .map<List<SavedImageItem>, UiState<List<SavedImageItem>>> { UiState.Success(it) }
            .catch { error -> emit(mapFlowError("images", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val supabaseConfig: StateFlow<SupabaseConfig> = supabaseRepository.configState
    val pdfsState: StateFlow<List<PdfVaultItem>> = vaultRepository.pdfs
    val timelineState: StateFlow<List<TimelineEntry>> = vaultRepository.timeline
    val favouritesState: StateFlow<List<FavouriteMediaItem>> = vaultRepository.favourites
    val settingsState: StateFlow<JarvisSettingsState> = vaultRepository.settings
    val expensesState: StateFlow<List<ExpenseItem>> = vaultRepository.expenses
    val creationsState: StateFlow<List<CreationItem>> = vaultRepository.creations
    val examResultsState: StateFlow<List<ExamResultItem>> = vaultRepository.examResults
    val callButlerLogsState: StateFlow<List<CallButlerLog>> = vaultRepository.callButlerLogs
    val sleepLogsState: StateFlow<List<HealthSleepLog>> = vaultRepository.sleepLogs
    val scamAlertsState: StateFlow<List<ScamAlertItem>> = vaultRepository.scamAlerts
    val emergencyProfileState: StateFlow<EmergencyProfile> = vaultRepository.emergencyProfile

    private val _portalCredentials = MutableStateFlow(credentialVault.getAllCredentials())
    val portalCredentialsState: StateFlow<List<PortalCredential>> = _portalCredentials.asStateFlow()

    private val _diagnosticReport = MutableStateFlow<DiagnosticReport?>(null)
    val diagnosticReport: StateFlow<DiagnosticReport?> = _diagnosticReport.asStateFlow()

    private val _activeWebPortalUrl = MutableStateFlow<String?>(null)
    val activeWebPortalUrl: StateFlow<String?> = _activeWebPortalUrl.asStateFlow()

    private val _isVoiceReadingActive = MutableStateFlow(false)
    val isVoiceReadingActive: StateFlow<Boolean> = _isVoiceReadingActive.asStateFlow()

    private val _gombeYolaWeather = MutableStateFlow(vaultRepository.getCachedWeather())
    val gombeYolaWeather: StateFlow<String> = _gombeYolaWeather.asStateFlow()

    private val _supabaseSyncState = MutableStateFlow<String?>(null)
    val supabaseSyncState: StateFlow<String?> = _supabaseSyncState.asStateFlow()

    private val _quizState = MutableStateFlow(
        JarvisQuizBank.getQuestionsForCourse("MEE 201", 10).let { (topic, questions) ->
            QuizState(
                courseCode = "MEE 201",
                topic = topic,
                questions = questions,
                questionCountTarget = 10,
                studyPlanText = JarvisQuizBank.buildStudyPlan("MEE 201", 7)
            )
        }
    )
    val quizState: StateFlow<QuizState> = _quizState.asStateFlow()

    private var examTimerJob: Job? = null

    private val _deviceControls = MutableStateFlow(
        DeviceControlsState(
            mediaVolumePercent = phoneControlManager.getVolumePercent(),
            batteryPercent = phoneControlManager.getBatteryPercent(),
            ringerLabel = phoneControlManager.getRingerLabel(),
            bluetoothOn = phoneControlManager.isBluetoothEnabled()
        )
    )
    val deviceControls: StateFlow<DeviceControlsState> = _deviceControls.asStateFlow()

    private val _streamingReply = MutableStateFlow<String?>(null)
    val streamingReply: StateFlow<String?> = _streamingReply.asStateFlow()

    private val _activeMode = MutableStateFlow(JarvisMode.JIST)
    val activeMode: StateFlow<JarvisMode> = _activeMode.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isAlwaysListening = MutableStateFlow(vaultRepository.settings.value.alwaysListeningEnabled)
    val isAlwaysListening: StateFlow<Boolean> = _isAlwaysListening.asStateFlow()

    private val _systemConsciousness = MutableStateFlow(
        SystemConsciousnessState(
            isOnline = phoneControlManager.isNetworkConnected(),
            offlineModeForced = vaultRepository.settings.value.offlineModeForced,
            isScreenInteractive = phoneControlManager.isScreenInteractive(),
            isDeviceLocked = phoneControlManager.isDeviceLocked(),
            mobileDataOn = phoneControlManager.isMobileDataEnabledHeuristic(),
            wifiOn = phoneControlManager.isWifiEnabled(),
            bluetoothOn = phoneControlManager.isBluetoothEnabled(),
            bluetoothInUse = phoneControlManager.isBluetoothAudioConnected(),
            flashlightOn = phoneControlManager.isTorchTrackedOn,
            autopilotActive = vaultRepository.settings.value.autopilotEnabled,
            autonomyLevel = vaultRepository.settings.value.autonomyLevel
        )
    )
    val systemConsciousness: StateFlow<SystemConsciousnessState> = _systemConsciousness.asStateFlow()
    val autopilotLogs: StateFlow<List<String>> = vaultRepository.autopilotLogs

    val permissionManager = JarvisPermissionManager(appContext)
    val adaptiveLearningEngine = AdaptiveLearningEngine(appContext)
    val executionMonitor = ExecutionMonitor(appContext, adaptiveLearningEngine)
    val intelligenceOrchestrator = IntelligenceOrchestrator(
        devicePort = phoneControlManager,
        vaultRepository = vaultRepository,
        memoryManager = memoryManager,
        learningEngine = adaptiveLearningEngine,
        executionMonitor = executionMonitor,
        speechManager = speechManager,
        permissionManager = permissionManager
    )

    private val _pendingConfirmation = MutableStateFlow<PendingActionConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingActionConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _pendingAutopilotProposal = MutableStateFlow<AutopilotProposal?>(null)
    val pendingAutopilotProposal: StateFlow<AutopilotProposal?> = _pendingAutopilotProposal.asStateFlow()

    val isScreenSharing: StateFlow<Boolean> = JarvisScreenShareManager.isSharing

    private val _hasWriteSecureSettings = MutableStateFlow(phoneControlManager.hasWriteSecureSettings())
    val hasWriteSecureSettings: StateFlow<Boolean> = _hasWriteSecureSettings.asStateFlow()

    private val _showOneTimePermPrompt = MutableStateFlow(permissionManager.getUnaskedRuntimePermissions().isNotEmpty())
    val showOneTimePermPrompt: StateFlow<Boolean> = _showOneTimePermPrompt.asStateFlow()

    private val _draftReply = MutableStateFlow<DraftReplyState?>(null)
    val draftReply: StateFlow<DraftReplyState?> = _draftReply.asStateFlow()

    private val _pendingImage = MutableStateFlow<PendingImageAttachment?>(null)
    val pendingImage: StateFlow<PendingImageAttachment?> = _pendingImage.asStateFlow()

    private val _replyingToMessage = MutableStateFlow<ChatMessageRecord?>(null)
    val replyingToMessage: StateFlow<ChatMessageRecord?> = _replyingToMessage.asStateFlow()

    private val _pimmmmBanner = MutableStateFlow<String?>(null)
    val pimmmmBanner: StateFlow<String?> = _pimmmmBanner.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _isGeneratingImage = MutableStateFlow(false)
    val isGeneratingImage: StateFlow<Boolean> = _isGeneratingImage.asStateFlow()

    private val _lastCreationBitmapPath = MutableStateFlow<String?>(null)
    val lastCreationBitmapPath: StateFlow<String?> = _lastCreationBitmapPath.asStateFlow()

    private val _briefingText = MutableStateFlow<String?>(null)
    val briefingText: StateFlow<String?> = _briefingText.asStateFlow()

    val isSpeaking: StateFlow<Boolean> = speechManager.isSpeaking
    val isListening: StateFlow<Boolean> = speechManager.isListening
    val partialTranscript: StateFlow<String> = speechManager.partialTranscript
    val rmsLevel: StateFlow<Float> = speechManager.rmsLevel

    val loggedInEmail: String?
        get() = userEmail

    val learnCoordinator = LearnV2Coordinator(
        appContext = appContext,
        vaultRepository = vaultRepository,
        pdfManager = pdfManager,
        aiRepository = aiRepository,
        phoneControlManager = phoneControlManager,
        scope = viewModelScope
    )
    val learnRouteState: StateFlow<com.example.model.LearnRoute> = learnCoordinator.learnRoute
    val studySessionsState: StateFlow<List<com.example.model.StudySession>> = learnCoordinator.studySessions
    val activeStudySessionState: StateFlow<com.example.model.StudySession?> = learnCoordinator.activeStudySession
    val learnHistoryState: StateFlow<List<com.example.model.LearnAttemptRecord>> = learnCoordinator.learnHistory
    val learnAssessmentState: StateFlow<com.example.model.LearnAssessmentUiState> = learnCoordinator.assessmentState
    val selectedHistoryRecordState: StateFlow<com.example.model.LearnAttemptRecord?> = learnCoordinator.selectedHistoryRecord
    val isStudyThinkingState: StateFlow<Boolean> = learnCoordinator.isStudyThinking
    val studyStreamingReplyState: StateFlow<String?> = learnCoordinator.studyStreamingReply
    val pendingStudyImageState: StateFlow<PendingImageAttachment?> = learnCoordinator.pendingStudyImage
    val replyingToStudyMessageState: StateFlow<com.example.model.StudyMessage?> = learnCoordinator.replyingToStudyMessage
    val navigateToLearnSignal: StateFlow<Int> = learnCoordinator.navigateToLearnSignal
    val activeStudyBrainLabel: StateFlow<String> = aiRepository.activeStudyBrainLabel
    val generalMemoryState: StateFlow<List<com.example.model.GeneralInteractionRecord>> = vaultRepository.generalMemory

    fun selectStudyProvider(provider: com.example.data.StudyBrainProvider) {
        aiRepository.selectStudyProvider(provider)
    }

    fun getSelectedStudyProvider(): com.example.data.StudyBrainProvider =
        aiRepository.getSelectedStudyProvider()

    fun getStudyEdgeFunctionSlug(): String = aiRepository.getStudyEdgeFunctionSlug()

    fun setStudyEdgeFunctionSlug(slug: String) {
        aiRepository.setStudyEdgeFunctionSlug(slug)
    }

    private var pendingContactClarification: Pair<String, String>? = null // Pair(actionType: "whatsapp"|"call", suggestedName)

    private var activeFocusedNotifId: String? = null
    private var activePdfContextId: String? = null
    private var turnCounter = 0
    private var lastAutoSilentCourse: String? = null
    private var lowBatteryAlertedForCharge = false
    private var lastMoodCheckStamp = 0L
    private var lastBytesSample = phoneControlManager.getTotalTrafficBytes()
    private var lastScreenActiveMillis = System.currentTimeMillis()
    private var tempDataActivatedMillis = 0L
    private val capturedWatcherSignatures = mutableSetOf<String>()
    private val remindedClassKeys = mutableSetOf<String>()
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val motivations = listOf(
        "Small daily consistency beats last-minute cramming. You've got 200-Level Mechanical Engineering covered!",
        "Every great engineer builds mastery one calculation at a time. Stay locked in, Boss!",
        "From Gombe to MAU Yola, your focus today sets you apart. Let's make progress!",
        "Thermodynamics is no match for your focus, Boss. Let's crush today's goals!"
    )

    private val jokeBank = listOf(
        "fire_50k" to "Technically my consulting fee just went up to 50,000 Naira an hour — I'll send an invoice shortly!",
        "hype_me" to "First, please acknowledge me as the finest personal AI between Gombe and MAU Yola!",
        "pet_me" to "A quick compliment first wouldn't hurt — I'm working overtime over here!",
        "cutlass" to "I'm still keeping an eye on my digital rivals today, though you remain my top priority, Boss!",
        "intestine" to "Running at full capacity for you this morning, Boss — zero latency, maximum focus!"
    )

    init {
        JarvisCommandBus.isUiActive = true
        speechManager.setSpeechSpeed(vaultRepository.getVoiceSpeedRate())
        speechManager.setVoicePersona(vaultRepository.settings.value.voicePersona)
        vaultRepository.touchInteraction()

        // Automatic Online / Offline switching via live Android ConnectivityManager callback
        runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (cm != null) {
                val cb = object : ConnectivityManager.NetworkCallback() {
                    private fun syncNetwork() {
                        val online = phoneControlManager.isNetworkConnected()
                        _systemConsciousness.update {
                            it.copy(
                                isOnline = online,
                                wifiOn = phoneControlManager.isWifiEnabled(),
                                mobileDataOn = phoneControlManager.isMobileDataEnabledHeuristic()
                            )
                        }
                    }

                    override fun onAvailable(network: Network) = syncNetwork()
                    override fun onLost(network: Network) = syncNetwork()
                    override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = syncNetwork()
                }
                cm.registerDefaultNetworkCallback(cb)
                networkCallback = cb
            }
        }

        // Ensure no legacy persistent floating bubble exists on launch (ephemeral Siri Wake HUD only)
        runCatching { appContext.stopService(Intent(appContext, JarvisFloatingService::class.java)) }

        if (isFirebaseOfflineMode) {
            _pimmmmBanner.value = "Offline Fallback Mode Active — Firebase cloud unavailable; local AI, voice, system controls & notes are ready."
        }

        // Defer background wake service start briefly so Activity window reaches RESUMED state on Android 11
        viewModelScope.launch {
            delay(700L)
            if (vaultRepository.settings.value.alwaysListeningEnabled && permissionManager.isMicGranted()) {
                runCatching { toggleAlwaysListening(true, quiet = true) }
            }
        }

        // Collect voice / background-service commands routed through CommandBus
        viewModelScope.launch {
            JarvisCommandBus.incomingCommands.collect { commandText ->
                sendUserMessage(commandText)
            }
        }

        // Keep Call Screening Service & Background Autopilot synced with live timetable
        viewModelScope.launch {
            timetableState.collect { st ->
                if (st is UiState.Success) {
                    JarvisCallScreeningService.cachedTimetableSnapshot = st.data
                    vaultRepository.saveTimetableSnapshot(st.data)
                }
            }
        }

        // Continuous Hands-Free relisten loop when TTS finishes
        speechManager.onSpeechDoneCallback = {
            if (settingsState.value.handsFreeModeEnabled &&
                !_isMuted.value &&
                !_isThinking.value &&
                !_isVoiceReadingActive.value &&
                permissionManager.isMicGranted()
            ) {
                startHandsFreeListenCycle()
            }
        }

        // Device unlock hook for Smart Morning Greeting
        JarvisUnlockReceiver.onDeviceUnlockedCallback = {
            checkUnlockMorningGreeting()
        }

        viewModelScope.launch {
            repository.ensureSeededProfile(userDisplayName).onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "Failed to initialize profile."
            }
            val allowBackgroundFetch = phoneControlManager.isUnmeteredWifiConnected() &&
                !settingsState.value.offlineModeForced
            if (allowBackgroundFetch) {
                if (supabaseConfig.value.isConnected) {
                    runCatching {
                        val (remotePdfs, remoteTimeline, remoteFavs) = supabaseRepository.pullVaultFromSupabase(currentUserId)
                        vaultRepository.mergeRestoredPdfs(remotePdfs)
                        vaultRepository.mergeRestoredTimeline(remoteTimeline)
                        vaultRepository.mergeRestoredFavourites(remoteFavs)
                    }.onFailure { err ->
                        JarvisStepNotifier.recordWarn("Supabase", "Launch Pull", err.localizedMessage ?: "Skipped safely")
                    }
                }
                runCatching { refreshWeatherSilent() }
            }
        }

        viewModelScope.launch {
            profileState.collect { state ->
                if (state is UiState.Success && state.data != null) {
                    speechManager.setVoiceGender(VoiceGender.fromRaw(state.data.voiceGender))
                    checkUnlockMorningGreeting()
                }
            }
        }

        // WhatsApp Notification Hook
        JarvisNotificationListenerService.onNewWhatsAppMessage = { sender, text ->
            phoneControlManager.pulsePimmmmNotification()
            _pimmmmBanner.value = "Alert: WhatsApp from $sender: $text"
            viewModelScope.launch {
                repository.addNotification("WhatsApp", sender, text)
                speakIfUnmuted("Boss, you have a new WhatsApp message from $sender.")
            }
        }

        // General Notifications & Email Hook (Gmail, Outlook, SMS, Telegram, etc.)
        JarvisNotificationListenerService.onNewNotificationCaptured = { appName, sender, text, isEmail ->
            viewModelScope.launch {
                repository.addNotification(appName, sender, text)
                if (isEmail) {
                    phoneControlManager.pulsePimmmmNotification()
                    _pimmmmBanner.value = "New Email ($appName) from $sender: ${text.take(80)}"
                    speakIfUnmuted("Boss, you have a new email on $appName from $sender: ${text.take(90)}")
                } else {
                    _pimmmmBanner.value = "Newest Alert ($appName): $sender — ${text.take(70)}"
                }
            }
        }

        // Upgrade 16A/B: Automatic Important Class / Assignment Watcher from Notifications & Screen
        JarvisNotificationListenerService.onWatcherImportantMessage = { sender, text, detection ->
            handleWatcherCapture(sender, text, detection)
        }
        JarvisAccessibilityService.onScreenTextChanged = { pkg, visibleText ->
            val watched = JarvisWatcherClassifier.classify(pkg.substringAfterLast('.'), visibleText)
            if (watched.isImportant) {
                handleWatcherCapture(pkg.substringAfterLast('.'), visibleText, watched)
            }
        }

        // Upgrade 16C: Automatic OPay / PalmPay / Bank Expense Tracking
        JarvisNotificationListenerService.onMoneyTransactionDetected = { expense ->
            vaultRepository.addExpenseItem(expense)
            vaultRepository.logTimeline("Money Alert: ₦${expense.amount.toInt()}", "Money", expense.title)
            _pimmmmBanner.value = "Tracked ₦${expense.amount.toInt()} (${expense.category}) automatically!"
        }

        // Upgrade 13: Real-time Scam / Phishing Guard Alert
        JarvisNotificationListenerService.onScamDetected = { appName, sender, snippet, reason ->
            vaultRepository.addScamAlert(appName, sender, snippet, reason)
            val alertMsg = "SCAM ALERT ($appName): Message from $sender flagged — $reason!"
            _pimmmmBanner.value = alertMsg
            phoneControlManager.pulsePimmmmNotification()
            speakIfUnmuted("Boss, watch out! Suspected scam detected from $sender on $appName: $reason")
        }

        // Upgrade 18: Call Butler Status Callback
        JarvisCallScreeningService.onCallScreenedCallback = { caller, count, note, urgent ->
            _pimmmmBanner.value = note
            if (urgent) {
                phoneControlManager.pulsePimmmmNotification()
                speakIfUnmuted(note)
            }
            vaultRepository.logTimeline("Call Butler: $caller (#$count)", "Call Butler", note)
        }

        // Background 30s Autonomous Monitor: Night Review, PDFs, Class Watcher, Autopilot Class Silent, Low Battery & Mood Check
        viewModelScope.launch {
            var lastNightDate = ""
            while (true) {
                runCatching {
                    val now = Calendar.getInstance()
                    val hour = now.get(Calendar.HOUR_OF_DAY)
                    val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now.time)
                    if (hour == 21 && lastNightDate != dateKey) {
                        lastNightDate = dateKey
                        triggerNightReview(speakAloud = true)
                    }
                    checkClassReminder()
                    checkPdfReminders()
                    runAutopilotConsciousnessCycle(hour)
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    JarvisStepNotifier.recordCrash("Autopilot", "30s Monitor Loop", err)
                }
                delay(30_000L)
            }
        }
    }

    private fun handleWatcherCapture(sender: String, rawText: String, detection: WatcherDetection) {
        val sig = "${detection.category}:${detection.title.take(40)}:${detection.extractedHour24 ?: -1}"
        if (!capturedWatcherSignatures.add(sig)) return
        viewModelScope.launch {
            val dueStr = detection.twoHourReminderText ?: "Captured automatically by Jarvis Watcher"
            repository.addTask(detection.title, dueStr)
            vaultRepository.logTimeline(
                topic = "Watcher: ${detection.category}",
                category = "Watcher",
                summary = "${detection.title} • ${detection.twoHourReminderText ?: ""}"
            )
            val alert = if (detection.twoHourReminderText != null) {
                "Saved ${detection.category} from $sender! ${detection.twoHourReminderText}"
            } else {
                "Jarvis Watcher saved ${detection.category} from $sender to Tasks."
            }
            _pimmmmBanner.value = alert
        }
    }

    private fun runAutopilotConsciousnessCycle(hour24: Int) {
        val timetable = (timetableState.value as? UiState.Success)?.data
            ?.ifEmpty { vaultRepository.getCachedTimetableSnapshot() }
            ?: vaultRepository.getCachedTimetableSnapshot()
        val settings = settingsState.value
        val nowMs = System.currentTimeMillis()

        val interactive = phoneControlManager.isScreenInteractive()
        val locked = phoneControlManager.isDeviceLocked()
        if (interactive && !locked) {
            lastScreenActiveMillis = nowMs
        }
        val idleSecs = if (!locked && interactive) 0L else ((nowMs - lastScreenActiveMillis) / 1000L).coerceAtLeast(0L)

        val currentBytes = phoneControlManager.getTotalTrafficBytes()
        val bytesDelta = (currentBytes - lastBytesSample).coerceAtLeast(0L)
        lastBytesSample = currentBytes
        val kbPerSec = (bytesDelta / 30.0 / 1024.0)

        val tempIdleSecs = if (tempDataActivatedMillis > 0L) ((nowMs - tempDataActivatedMillis) / 1000L).coerceAtLeast(0L) else 0L
        val batteryPct = phoneControlManager.getBatteryPercent()
        val networkOn = phoneControlManager.isNetworkConnected()
        val mobileDataOn = phoneControlManager.isMobileDataEnabledHeuristic()
        val wifiEnabled = phoneControlManager.isWifiEnabled()
        val wifiConnected = phoneControlManager.isWifiConnected()
        val btOn = phoneControlManager.isBluetoothEnabled()
        val btInUse = phoneControlManager.isBluetoothAudioConnected()
        val torchOn = phoneControlManager.isTorchTrackedOn || _deviceControls.value.flashlightOn
        val hotspotOn = _deviceControls.value.hotspotOn

        val decision = JarvisAutopilotEngine.evaluate(
            AutopilotSnapshot(
                nowMillis = nowMs,
                batteryPercent = batteryPct,
                isScreenInteractive = interactive,
                isDeviceLocked = locked,
                activePackageName = phoneControlManager.getActiveForegroundLabel(),
                networkConnected = networkOn,
                mobileDataEnabled = mobileDataOn,
                wifiEnabled = wifiEnabled,
                wifiConnected = wifiConnected,
                bluetoothEnabled = btOn,
                bluetoothDeviceConnected = btInUse,
                torchOn = torchOn,
                hotspotOn = hotspotOn,
                bytesDeltaSinceLastCheck = bytesDelta,
                tempOnlineDataActive = tempDataActivatedMillis > 0L,
                tempDataIdleSeconds = tempIdleSecs,
                idleDurationSeconds = idleSecs,
                autopilotEnabled = settings.autopilotEnabled,
                autonomyLevel = settings.autonomyLevel,
                autoOffIdleDataEnabled = settings.autoOffIdleDataEnabled,
                autoOffUnusedRadiosEnabled = settings.autoOffUnusedRadiosEnabled,
                classSilentEnabled = settings.autopilotClassSilentEnabled,
                lastAutoSilentCourse = lastAutoSilentCourse,
                timetableEntries = timetable
            )
        )

        lastAutoSilentCourse = decision.newActiveSilentCourse
        if (decision.proposal != null) {
            _pendingAutopilotProposal.value = decision.proposal
            _pimmmmBanner.value = "Autopilot Proposal (${settings.autonomyLevel.label}): ${decision.proposal.summary}"
        }
        if (decision.desiredRingerMode != null) {
            phoneControlManager.setRingerMode(decision.desiredRingerMode)
            _deviceControls.update { it.copy(ringerMode = decision.desiredRingerMode, ringerLabel = decision.desiredRingerMode) }
        }

        if (decision.turnOffMobileData) {
            val ok = phoneControlManager.turnOffMobileDataSilently()
            tempDataActivatedMillis = 0L
            if (ok) {
                _deviceControls.update { it.copy(mobileDataOn = false) }
            } else {
                vaultRepository.logAutopilotAction("Idle Mobile Data detected — unlock WRITE_SECURE_SETTINGS via ADB for silent auto-off")
            }
        }
        if (decision.turnOffWifi) {
            if (phoneControlManager.turnOffWifiSilently()) {
                _deviceControls.update { it.copy(wifiOn = false) }
            }
        }
        if (decision.turnOffBluetooth) {
            if (phoneControlManager.turnOffBluetoothSilently()) {
                _deviceControls.update { it.copy(bluetoothOn = false) }
            }
        }
        if (decision.turnOffTorch) {
            phoneControlManager.setFlashlight(false)
            _deviceControls.update { it.copy(flashlightOn = false) }
        }
        if (decision.turnOffHotspot) {
            if (phoneControlManager.turnOffHotspotSilently()) {
                _deviceControls.update { it.copy(hotspotOn = false) }
            }
        }

        decision.actionLogs.forEach { logMsg ->
            vaultRepository.logAutopilotAction(logMsg)
            if (decision.proposal == null) {
                _pimmmmBanner.value = "Autopilot: $logMsg"
            }
        }

        if (decision.lowBatteryWarning != null && !lowBatteryAlertedForCharge) {
            lowBatteryAlertedForCharge = true
            _pimmmmBanner.value = decision.lowBatteryWarning
        } else if (batteryPct > 25) {
            lowBatteryAlertedForCharge = false
        }

        val quietMillis = nowMs - vaultRepository.getLastInteractionMillis()
        if (hour24 in 8..21 && quietMillis > 3 * 3_600_000L && (nowMs - lastMoodCheckStamp) > 4 * 3_600_000L) {
            lastMoodCheckStamp = nowMs
            _pimmmmBanner.value = "Boss, checking in — it's been quiet for a while. Tap Chat if you need help or a break."
        }

        _systemConsciousness.value = SystemConsciousnessState(
            isOnline = phoneControlManager.isNetworkConnected(),
            offlineModeForced = settings.offlineModeForced,
            isScreenInteractive = interactive,
            isDeviceLocked = locked,
            idleSeconds = idleSecs,
            lastDataRateKbPerSec = kbPerSec,
            activeForegroundApp = phoneControlManager.getActiveForegroundLabel(),
            mobileDataOn = if (decision.turnOffMobileData) false else phoneControlManager.isMobileDataEnabledHeuristic(),
            wifiOn = if (decision.turnOffWifi) false else phoneControlManager.isWifiEnabled(),
            bluetoothOn = if (decision.turnOffBluetooth) false else phoneControlManager.isBluetoothEnabled(),
            bluetoothInUse = btInUse,
            flashlightOn = phoneControlManager.isTorchTrackedOn,
            autopilotActive = settings.autopilotEnabled,
            autonomyLevel = settings.autonomyLevel,
            tempDataManagedByJarvis = tempDataActivatedMillis > 0L,
            lastAutopilotAction = decision.actionLogs.lastOrNull()
                ?: vaultRepository.autopilotLogs.value.firstOrNull()
                ?: if (settings.autopilotEnabled) "Monitoring screen, radios & idle traffic (${settings.autonomyLevel.label})" else "Autopilot paused"
        )
    }

    private suspend fun refreshWeatherSilent() {
        val live = webAgent.fetchGombeYolaWeather()
        _gombeYolaWeather.value = live
        vaultRepository.saveCachedWeather(live)
    }

    // --- SMART UNLOCK MORNING GREETING ---
    fun checkUnlockMorningGreeting() {
        if (!vaultRepository.shouldGreetOnUnlockNow()) return
        if (profileState.value !is UiState.Success) return
        vaultRepository.markGreetedToday()
        viewModelScope.launch {
            if (phoneControlManager.isUnmeteredWifiConnected() && !settingsState.value.offlineModeForced) {
                runCatching { refreshWeatherSilent() }
            }
            triggerMorningBriefing(speakAloud = true, isUnlockGreeting = true)
        }
    }

    fun triggerMorningBriefing(speakAloud: Boolean = true, isUnlockGreeting: Boolean = false) {
        refreshBatteryAndRinger()
        val tasks = (tasksState.value as? UiState.Success)?.data.orEmpty().filter { !it.completed }
        val timetable = (timetableState.value as? UiState.Success)?.data.orEmpty()
        val pdfs = pdfsState.value
        val now = Date()
        val dayDate = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.US).format(now)
        val todayName = SimpleDateFormat("EEEE", Locale.US).format(now)
        val todayClasses = timetable.filter { it.dayOfWeek.equals(todayName, ignoreCase = true) }

        val timetableSummary = if (todayClasses.isNotEmpty()) {
            todayClasses.joinToString(", ") { "${it.courseCode} at ${it.timeLabel} (${it.venue})" }
        } else if (timetable.isNotEmpty()) {
            "no class today ($todayName), next is ${timetable.first().courseCode} (${timetable.first().dayOfWeek} ${timetable.first().timeLabel})"
        } else {
            "no timetable saved yet"
        }

        val taskSummary = if (tasks.isEmpty()) {
            "no pending tasks"
        } else {
            "${tasks.size} pending tasks (${tasks.take(3).joinToString(", ") { it.title }})"
        }

        val pdfSummary = if (pdfs.isEmpty()) {
            "no pending PDFs"
        } else {
            "${pdfs.size} PDFs ready (${pdfs.take(2).joinToString(", ") { it.title }})"
        }

        val weather = _gombeYolaWeather.value
        val motivation = motivations.random()
        val prefix = if (isUnlockGreeting) "Good morning, Boss! Hope you slept well." else "Morning Briefing, Boss!"

        val greeting = "$prefix Today is $dayDate.\n" +
            "• Timetable: $timetableSummary.\n" +
            "• Tasks: $taskSummary.\n" +
            "• PDFs to Study: $pdfSummary.\n" +
            "• Weather (Gombe/Yola): $weather.\n" +
            "• Motivation: $motivation"

        _briefingText.value = greeting
        _activeMode.value = JarvisMode.BRIEFING
        vaultRepository.logTimeline(
            topic = "Morning Greeting ($todayName)",
            category = "Briefing",
            summary = "Briefed on timetable, ${tasks.size} tasks, ${pdfs.size} PDFs & $weather"
        )
        if (speakAloud) {
            speakIfUnmuted(greeting.replace("\n", " "))
        }
    }

    // --- VOICE, HANDS-FREE & GREETING SETTINGS ---
    fun updateVoiceSpeed(speed: VoiceSpeed) {
        vaultRepository.updateSettings { it.copy(voiceSpeed = speed) }
        speechManager.setSpeechSpeed(speed.rate)
    }

    fun updateVoiceStyle(style: VoiceStyle) {
        vaultRepository.updateSettings { it.copy(voiceStyle = style) }
    }

    fun selectVoicePersona(persona: VoicePersona, announce: Boolean = true) {
        vaultRepository.updateSettings { it.copy(voicePersona = persona) }
        speechManager.setVoicePersona(persona)
        viewModelScope.launch {
            repository.updateVoiceGender(persona.baseGender).onFailure {
                Log.w(TAG, "Voice gender Firestore sync skipped: ${it.localizedMessage}")
            }
            if (announce) {
                val msg = "Voice updated to ${persona.displayLabel}. Ready when you are, Boss."
                _pimmmmBanner.value = "Voice: ${persona.displayLabel}"
                speakIfUnmuted(msg)
            }
        }
    }

    fun updateMorningGreetingSettings(enabled: Boolean, hour: Int, minute: Int) {
        vaultRepository.updateSettings {
            it.copy(
                morningGreetingEnabled = enabled,
                greetingStartHour = hour.coerceIn(0, 23),
                greetingStartMinute = minute.coerceIn(0, 59)
            )
        }
    }

    fun toggleHandsFreeMode(enabled: Boolean) {
        vaultRepository.updateSettings { it.copy(handsFreeModeEnabled = enabled) }
        if (enabled) {
            speakIfUnmuted("Hands-free voice mode activated, Boss! Talk to me continuously, say Jarvis stop anytime to pause.")
        } else {
            speechManager.stopListening()
            speakIfUnmuted("Hands-free continuous listening paused, Boss.")
        }
    }

    private fun startHandsFreeListenCycle() {
        speechManager.startListening(
            onResult = { spoken -> sendUserMessage(spoken) },
            onError = { /* Keep quiet on timeout in continuous mode */ }
        )
    }

    fun toggleAlwaysListening(active: Boolean, quiet: Boolean = false) {
        _isAlwaysListening.value = active
        vaultRepository.updateSettings { it.copy(alwaysListeningEnabled = active) }
        try {
            if (active) {
                if (!permissionManager.isMicGranted()) {
                    _isAlwaysListening.value = false
                    vaultRepository.updateSettings { it.copy(alwaysListeningEnabled = false) }
                    _errorBanner.value = "Microphone permission is required for Always Listening, Boss."
                    return
                }
                val startIntent = Intent(appContext, JarvisBackgroundService::class.java).apply {
                    action = JarvisBackgroundService.ACTION_START_LISTENING
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appContext.startForegroundService(startIntent)
                } else {
                    appContext.startService(startIntent)
                }
                if (!quiet) speakIfUnmuted("Always listening Hey Jarvis wake word activated, Boss!")
            } else {
                appContext.stopService(Intent(appContext, JarvisBackgroundService::class.java))
                if (!quiet) speakIfUnmuted("Background wake word deactivated.")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to toggle background service", e)
            _isAlwaysListening.value = false
            vaultRepository.updateSettings { it.copy(alwaysListeningEnabled = false) }
            _errorBanner.value = "Failed to toggle background service: ${e.localizedMessage}"
        }
    }

    fun toggleSiriWakeOverlay(enabled: Boolean) {
        vaultRepository.updateSettings { it.copy(siriWakeOverlayEnabled = enabled) }
        if (!enabled) {
            runCatching { appContext.stopService(Intent(appContext, JarvisFloatingService::class.java)) }
        }
        _pimmmmBanner.value = if (enabled) {
            "Siri-Style Wake HUD enabled (no persistent icon — appears only when you say 'Jarvis')"
        } else {
            "Siri-Style Wake HUD disabled — voice replies still run in background."
        }
    }

    fun toggleSilentHud(enabled: Boolean) {
        vaultRepository.toggleSilentHud(enabled)
        _pimmmmBanner.value = if (enabled) {
            "Silent HUD enabled (No beep / TTS on wake — visual pulse only)"
        } else {
            "Silent HUD disabled"
        }
    }

    fun toggleAutopilot(enabled: Boolean) {
        vaultRepository.updateSettings { it.copy(autopilotEnabled = enabled) }
        _systemConsciousness.update { it.copy(autopilotActive = enabled) }
        vaultRepository.logAutopilotAction(if (enabled) "24/7 Autopilot enabled by user" else "24/7 Autopilot paused by user")
        _pimmmmBanner.value = if (enabled) "JARVIS 24/7 Autopilot & Consciousness armed!" else "Autopilot paused."
    }

    fun toggleAutoOffIdleData(enabled: Boolean) {
        vaultRepository.updateSettings { it.copy(autoOffIdleDataEnabled = enabled) }
        vaultRepository.logAutopilotAction(if (enabled) "Auto-Off Idle Mobile Data enabled" else "Auto-Off Idle Mobile Data disabled")
    }

    fun setAutonomyLevel(level: AutonomyLevel) {
        vaultRepository.updateSettings { it.copy(autonomyLevel = level) }
        if (level != AutonomyLevel.LEVEL_2_ASSISTED) {
            _pendingAutopilotProposal.value = null
        }
        _systemConsciousness.update { it.copy(autonomyLevel = level) }
        vaultRepository.logAutopilotAction("Autonomy updated to ${level.label}")
        _pimmmmBanner.value = "Autopilot set to ${level.label}: ${level.description}"
    }

    fun approvePendingConfirmation() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        viewModelScope.launch {
            val res = intelligenceOrchestrator.executePlan(pending.plan) {
                learnCoordinator.openRoute(com.example.model.LearnRoute.STUDY)
                "Study workspace opened in Learn tab."
            }
            repository.addMessage(MessageSender.JARVIS, res.replyText, JarvisMode.TASK)
            speakIfUnmuted(res.replyText)
        }
    }

    fun dismissPendingConfirmation() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        viewModelScope.launch {
            repository.addMessage(MessageSender.JARVIS, "Cancelled \"${pending.title}\".", JarvisMode.TASK)
        }
    }

    fun approveAutopilotProposal() {
        val prop = _pendingAutopilotProposal.value ?: return
        _pendingAutopilotProposal.value = null
        prop.desiredRingerMode?.let { mode ->
            phoneControlManager.setRingerMode(mode)
            _deviceControls.update { it.copy(ringerMode = mode, ringerLabel = mode) }
        }
        lastAutoSilentCourse = prop.newActiveSilentCourse
        if (prop.turnOffMobileData && phoneControlManager.turnOffMobileDataSilently()) {
            _deviceControls.update { it.copy(mobileDataOn = false) }
        }
        if (prop.turnOffWifi && phoneControlManager.turnOffWifiSilently()) {
            _deviceControls.update { it.copy(wifiOn = false) }
        }
        if (prop.turnOffBluetooth && phoneControlManager.turnOffBluetoothSilently()) {
            _deviceControls.update { it.copy(bluetoothOn = false) }
        }
        if (prop.turnOffTorch) {
            phoneControlManager.setFlashlight(false)
            _deviceControls.update { it.copy(flashlightOn = false) }
        }
        if (prop.turnOffHotspot && phoneControlManager.turnOffHotspotSilently()) {
            _deviceControls.update { it.copy(hotspotOn = false) }
        }
        vaultRepository.logAutopilotAction("Approved & executed (L2): ${prop.summary}")
        _pimmmmBanner.value = "Executed Autopilot proposal: ${prop.summary}"
    }

    fun dismissAutopilotProposal() {
        val prop = _pendingAutopilotProposal.value ?: return
        _pendingAutopilotProposal.value = null
        vaultRepository.logAutopilotAction("Declined (L2): ${prop.summary}")
        _pimmmmBanner.value = null
    }

    fun toggleAutoOffUnusedRadios(enabled: Boolean) {
        vaultRepository.updateSettings { it.copy(autoOffUnusedRadiosEnabled = enabled) }
        vaultRepository.logAutopilotAction(if (enabled) "Auto-Off Unused BT/Wi-Fi/Torch enabled" else "Auto-Off Unused Radios disabled")
    }

    fun toggleOfflineModeForced(forced: Boolean) {
        vaultRepository.updateSettings { it.copy(offlineModeForced = forced) }
        _systemConsciousness.update {
            it.copy(
                offlineModeForced = forced,
                isOnline = !forced && phoneControlManager.isNetworkConnected()
            )
        }
        vaultRepository.logAutopilotAction(if (forced) "Forced Offline Mode ON" else "Online / Auto Mode restored")
        _pimmmmBanner.value = if (forced) {
            "Offline Mode ON — all navigation, controls, music, calls, PDFs & study quizzes work without data!"
        } else {
            "Online/Auto Mode ON — Jarvis can auto-enable Data for search & deep research."
        }
    }

    fun triggerSystemNavigation(action: String) {
        val msg = when (action) {
            "back" -> phoneControlManager.navigateBack()
            "home" -> phoneControlManager.navigateHome()
            "recents" -> phoneControlManager.openRecentApps()
            else -> "Unknown navigation command."
        }
        _deviceControls.update { it.copy(activeActionBanner = msg) }
        _pimmmmBanner.value = msg
    }

    private suspend fun ensureOnlineConnectionIfAllowed(reason: String): Pair<Boolean, Boolean> {
        if (settingsState.value.offlineModeForced) return false to false
        if (phoneControlManager.isNetworkConnected()) return true to false
        _streamingReply.value = "Offline detected — turning Mobile Data ON for $reason..."
        val msg = phoneControlManager.controlMobileData(true)
        tempDataActivatedMillis = System.currentTimeMillis()
        _deviceControls.update { it.copy(mobileDataOn = true, activeActionBanner = msg) }
        vaultRepository.logAutopilotAction("Temporarily turned Data ON for $reason")
        repeat(6) {
            delay(450L)
            if (phoneControlManager.isNetworkConnected()) return true to true
        }
        return phoneControlManager.isNetworkConnected() to true
    }

    private fun releaseTemporaryDataIfIdle(wasAutoActivated: Boolean, reason: String) {
        if (!wasAutoActivated) return
        if (settingsState.value.autoOffIdleDataEnabled) {
            if (phoneControlManager.turnOffMobileDataSilently()) {
                tempDataActivatedMillis = 0L
                _deviceControls.update { it.copy(mobileDataOn = false) }
                vaultRepository.logAutopilotAction("$reason done — auto-disabled temporary Mobile Data")
            }
        }
    }

    // --- PDF VAULT & HANDWRITTEN NOTES ---
    fun uploadPdfUri(uri: Uri) {
        viewModelScope.launch {
            _isThinking.value = true
            val imported = pdfManager.importPdfFromUri(uri)
            if (imported == null) {
                _isThinking.value = false
                _errorBanner.value = "Could not open selected PDF file, Boss."
                return@launch
            }
            val extractedFull = pdfManager.extractFullPdfContent(imported.filePath)
            val inferredSubject = JarvisPdfTextExtractor.inferSubjectFromContent(imported.title, extractedFull)
            val needsVisionScan = phoneControlManager.isNetworkConnected() &&
                !settingsState.value.offlineModeForced &&
                extractedFull.length < 180
            val pageBitmaps = if (needsVisionScan) {
                pdfManager.renderPdfPagesToBitmaps(imported.filePath, maxPages = 2)
            } else emptyList()

            val quickMeta = if (pageBitmaps.isNotEmpty() || (phoneControlManager.isNetworkConnected() && !settingsState.value.offlineModeForced)) {
                runCatching { aiRepository.extractPdfQuickSummary(imported.title, pageBitmaps) }.getOrNull()
            } else null

            val subjectLine = quickMeta?.let {
                Regex("SUBJECT:\\s*(.+)", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1)?.trim()
            }?.takeIf { it.isNotBlank() } ?: inferredSubject

            val summaryLine = quickMeta?.let {
                Regex("SUMMARY:\\s*(.+)", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                    .find(it)?.groupValues?.get(1)?.trim()
            }?.takeIf { it.isNotBlank() }
                ?: extractedFull.take(480).ifBlank { "${imported.title} (${imported.pageCount} pages, $subjectLine)" }

            val pdfItem = PdfVaultItem(
                id = imported.id,
                title = imported.title,
                subject = subjectLine.take(40),
                filePath = imported.filePath,
                summaryText = summaryLine,
                extractedContent = extractedFull.ifBlank { summaryLine },
                pageCount = imported.pageCount,
                progressPercent = 10
            )
            vaultRepository.upsertPdf(pdfItem)
            activePdfContextId = pdfItem.id
            _pendingImage.value = null
            _replyingToMessage.value = null
            vaultRepository.logTimeline(
                topic = pdfItem.title,
                category = "PDF Uploaded",
                summary = "Scanned ${pdfItem.pageCount}-page PDF (${pdfItem.subject}, ${extractedFull.length} chars)"
            )
            _isThinking.value = false
            val msg = "PDF scanned and saved to My PDFs, Boss: \"${pdfItem.title}\" (${pdfItem.pageCount} pages, ${pdfItem.subject}). Ask me to summarize, explain any page, or generate quiz/test/exam questions from it!"
            repository.addMessage(MessageSender.JARVIS, msg, JarvisMode.STUDY)
            speakIfUnmuted(msg)
        }
    }

    fun askAboutPdf(pdf: PdfVaultItem, userPrompt: String) {
        activePdfContextId = pdf.id
        viewModelScope.launch {
            val workingPdf = if (!pdf.extractedContent.contains("[Page ", ignoreCase = true) && pdf.filePath.isNotBlank()) {
                val scanned = pdfManager.extractFullPdfContent(pdf.filePath)
                if (scanned.isNotBlank()) {
                    val upgraded = pdf.copy(
                        extractedContent = scanned,
                        subject = if (pdf.subject == "Mechanical Eng" || pdf.subject.isBlank()) {
                            JarvisPdfTextExtractor.inferSubjectFromContent(pdf.title, scanned)
                        } else pdf.subject
                    )
                    vaultRepository.upsertPdf(upgraded)
                    upgraded
                } else pdf
            } else pdf

            repository.addMessage(MessageSender.USER, "📄 [${workingPdf.title}] $userPrompt", JarvisMode.STUDY)
            val pageMatch = Regex("page\\s+(\\d+)", RegexOption.IGNORE_CASE).find(userPrompt)
            val targetPage = pageMatch?.groupValues?.get(1)?.toIntOrNull()
            val bitmaps = if (workingPdf.filePath.isNotBlank() &&
                phoneControlManager.isNetworkConnected() &&
                !settingsState.value.offlineModeForced
            ) {
                pdfManager.renderPdfPagesToBitmaps(workingPdf.filePath, targetPageOneIndexed = targetPage, maxPages = 3)
            } else emptyList()

            _isThinking.value = true
            _streamingReply.value = ""
            try {
                if (settingsState.value.offlineModeForced || !phoneControlManager.isNetworkConnected()) {
                    val history = (messagesState.value as? UiState.Success)?.data.orEmpty()
                    val offlinePdfReply = JarvisOfflineBrain.buildReply(
                        userText = "In PDF ${workingPdf.title}: $userPrompt",
                        mode = JarvisMode.STUDY,
                        memory = (profileState.value as? UiState.Success)?.data,
                        weatherSummary = _gombeYolaWeather.value,
                        voiceStyle = settingsState.value.voiceStyle,
                        batteryPercent = phoneControlManager.getBatteryPercent(),
                        pdfs = listOf(workingPdf) + pdfsState.value.filterNot { it.id == workingPdf.id },
                        relevantMemories = memoryManager.retrieveRelevantMemories(userPrompt, maxItems = 4),
                        recentMessages = history
                    )
                    _streamingReply.value = null
                    _isThinking.value = false
                    repository.addMessage(MessageSender.JARVIS, offlinePdfReply, JarvisMode.STUDY)
                    speakIfUnmuted(offlinePdfReply)
                    return@launch
                }

                var latest = ""
                aiRepository.streamPdfAnalysis(
                    pdfItem = workingPdf,
                    pageBitmaps = bitmaps,
                    userPrompt = userPrompt,
                    memory = (profileState.value as? UiState.Success)?.data,
                    voiceStyle = settingsState.value.voiceStyle
                ).collect { partial ->
                    latest = partial
                    _streamingReply.value = partial
                }
                _streamingReply.value = null
                _isThinking.value = false
                if (latest.isNotBlank()) {
                    val newProgress = (workingPdf.progressPercent + 20).coerceAtMost(100)
                    vaultRepository.updatePdfProgress(workingPdf.id, newProgress)
                    vaultRepository.logTimeline(
                        topic = workingPdf.title,
                        category = "PDF Study",
                        summary = "${userPrompt.take(70)} ($newProgress% progress)"
                    )
                    repository.addMessage(MessageSender.JARVIS, latest, JarvisMode.STUDY)
                    speakIfUnmuted(latest)
                }
            } catch (e: Exception) {
                _streamingReply.value = null
                _isThinking.value = false
                _errorBanner.value = e.localizedMessage ?: "PDF analysis failed."
            }
        }
    }

    fun setPdfReminder(pdfId: String, timeExpression: String) {
        val pdf = pdfsState.value.firstOrNull { it.id == pdfId } ?: return
        val (triggerMillis, label) = parseReminderTime(timeExpression)
        vaultRepository.setPdfReminder(pdfId, triggerMillis, label)
        vaultRepository.logTimeline(
            topic = "PDF Reminder: ${pdf.title}",
            category = "Reminder",
            summary = "Scheduled study reminder for $label"
        )
        viewModelScope.launch {
            val reply = "Study reminder set for \"${pdf.title}\" at $label, Boss! I'll alert you right on time."
            repository.addMessage(MessageSender.JARVIS, reply, JarvisMode.TASK)
            speakIfUnmuted(reply)
        }
    }

    fun updatePdfProgress(pdfId: String, progress: Int) {
        vaultRepository.updatePdfProgress(pdfId, progress)
    }

    fun deletePdf(pdfId: String) {
        vaultRepository.deletePdf(pdfId)
    }

    private fun checkPdfReminders() {
        val now = System.currentTimeMillis()
        pdfsState.value.forEach { pdf ->
            val target = pdf.reminderTimeMillis
            if (target != null && !pdf.reminderFired && now >= target) {
                vaultRepository.markPdfReminderFired(pdf.id)
                val alert = "Boss, ready to review ${pdf.title}? Your scheduled study reminder is now."
                _pimmmmBanner.value = alert
                phoneControlManager.pulsePimmmmNotification()
                speakIfUnmuted(alert)
                viewModelScope.launch {
                    repository.addMessage(MessageSender.JARVIS, alert, JarvisMode.TASK)
                }
            }
        }
    }

    private fun parseReminderTime(raw: String): Pair<Long, String> {
        val lower = raw.lowercase()
        val nowCal = Calendar.getInstance()

        // e.g. "in 2 hours" or "in 30 mins"
        val inMatch = Regex("in\\s+(\\d+)\\s*(min|minute|minutes|hr|hrs|hour|hours)").find(lower)
        if (inMatch != null) {
            val amount = inMatch.groupValues[1].toIntOrNull() ?: 30
            val unit = inMatch.groupValues[2]
            if (unit.startsWith("h")) {
                nowCal.add(Calendar.HOUR_OF_DAY, amount)
            } else {
                nowCal.add(Calendar.MINUTE, amount)
            }
            val label = SimpleDateFormat("h:mm a", Locale.US).format(nowCal.time)
            return nowCal.timeInMillis to label
        }

        // e.g. "4pm" or "4:30 pm" or "16:00"
        val timeMatch = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(lower)
        if (timeMatch != null) {
            var hour = timeMatch.groupValues[1].toIntOrNull() ?: 16
            val min = timeMatch.groupValues[2].toIntOrNull() ?: 0
            val amPm = timeMatch.groupValues[3]
            if (amPm == "pm" && hour < 12) hour += 12
            if (amPm == "am" && hour == 12) hour = 0
            val target = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                set(Calendar.MINUTE, min.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
            }
            if (target.timeInMillis <= System.currentTimeMillis() || lower.contains("tomorrow")) {
                target.add(Calendar.DAY_OF_MONTH, 1)
            }
            val label = SimpleDateFormat("EEE h:mm a", Locale.US).format(target.time)
            return target.timeInMillis to label
        }

        nowCal.add(Calendar.HOUR_OF_DAY, 2)
        val fallbackLabel = SimpleDateFormat("h:mm a", Locale.US).format(nowCal.time)
        return nowCal.timeInMillis to fallbackLabel
    }

    // --- CAMERA HANDWRITTEN NOTE READER -> AUTO PDF SAVE ---
    fun snapHandwrittenNote(bitmap: Bitmap) {
        viewModelScope.launch {
            _activeMode.value = JarvisMode.STUDY
            repository.addMessage(MessageSender.USER, "📝 [Snapped Handwritten Note] Read, explain step by step, and save to PDF Vault", JarvisMode.STUDY, hasImage = true)
            saveBitmapToMemory("Handwritten Note Capture", bitmap)
            _isThinking.value = true
            _streamingReply.value = ""

            try {
                var latest = ""
                aiRepository.streamVisionAnalysis(
                    bitmap = bitmap,
                    userPrompt = "Transcribe this handwritten note / board photo cleanly, explain every equation or point step by step, and output TITLE: & SUBJECT: lines at top.",
                    mode = JarvisMode.STUDY,
                    memory = (profileState.value as? UiState.Success)?.data,
                    isHandwrittenNote = true,
                    voiceStyle = settingsState.value.voiceStyle
                ).collect { partial ->
                    latest = partial
                    _streamingReply.value = partial
                }
                _streamingReply.value = null
                _isThinking.value = false

                if (latest.isNotBlank()) {
                    val titleMatch = Regex("TITLE:\\s*(.+)", RegexOption.IGNORE_CASE).find(latest)?.groupValues?.get(1)?.trim()
                        ?: "Handwritten Note ${SimpleDateFormat("MMM dd h:mma", Locale.US).format(Date())}"
                    val subjMatch = Regex("SUBJECT:\\s*(.+)", RegexOption.IGNORE_CASE).find(latest)?.groupValues?.get(1)?.trim()
                        ?: "Mechanical Eng"
                    val pdfResult = pdfManager.generatePdfFromText(
                        title = titleMatch,
                        subtitle = "Snapped Note • $subjMatch • MAU Yola",
                        bodyText = latest
                    )
                    val pdfItem = PdfVaultItem(
                        id = pdfResult.id,
                        title = pdfResult.title,
                        subject = subjMatch.take(40),
                        filePath = pdfResult.filePath,
                        summaryText = latest.take(350),
                        extractedContent = latest,
                        pageCount = pdfResult.pageCount,
                        progressPercent = 100,
                        isHandwrittenNote = true
                    )
                    vaultRepository.upsertPdf(pdfItem)
                    activePdfContextId = pdfItem.id
                    vaultRepository.logTimeline(
                        topic = pdfItem.title,
                        category = "Handwritten Note",
                        summary = "Transcribed & auto-saved to My PDFs (${pdfItem.pageCount}p)"
                    )
                    val fullMsg = "$latest\n\n✅ Auto-saved as PDF \"${pdfItem.title}\" inside My PDFs Vault!"
                    repository.addMessage(MessageSender.JARVIS, fullMsg, JarvisMode.STUDY)
                    speakIfUnmuted("I've transcribed your note and saved it in My PDFs as ${pdfItem.title}, Boss!")
                }
            } catch (e: Exception) {
                _streamingReply.value = null
                _isThinking.value = false
                _errorBanner.value = e.localizedMessage ?: "Handwritten note scan failed."
            }
        }
    }

    // --- INCOMING ANDROID SHARE TARGET ---
    fun handleIncomingShare(payload: IncomingShareContent) {
        viewModelScope.launch {
            when {
                payload.streamUri != null && (payload.mimeType?.contains("pdf", true) == true ||
                    payload.streamUri.toString().lowercase().endsWith(".pdf")) -> {
                    uploadPdfUri(payload.streamUri)
                    val ask = "Boss, I saved your shared PDF to the Vault. Would you like me to set a reminder to read it later? (Say 'Remind me at 4pm' or tap My PDFs)"
                    _pimmmmBanner.value = ask
                    repository.addMessage(MessageSender.JARVIS, ask, JarvisMode.TASK)
                    speakIfUnmuted(ask)
                }
                payload.streamUri != null && payload.mimeType?.startsWith("image/") == true -> {
                    val bmp = decodeUriSafe(payload.streamUri)
                    if (bmp != null) {
                        attachImage(bmp, "Shared Image")
                        saveBitmapToMemory("Shared from another app", bmp)
                        val ask = "Boss, I saved this shared image to Memory! Would you like me to solve or explain it, or set a reminder to review it later?"
                        _pimmmmBanner.value = ask
                        repository.addMessage(MessageSender.JARVIS, ask, JarvisMode.VISION)
                        speakIfUnmuted(ask)
                    }
                }
                !payload.text.isNullOrBlank() -> {
                    val sharedText = payload.text.trim()
                    repository.addNote(
                        title = "Shared: ${sharedText.take(36)}",
                        content = sharedText,
                        courseCode = "Shared Vault"
                    )
                    vaultRepository.logTimeline(
                        topic = "Shared Item Saved",
                        category = "Vault Share",
                        summary = sharedText.take(120)
                    )
                    val ask = "Boss, I saved your shared text to the Vault: \"${sharedText.take(90)}\". Would you like me to summarize it or remind you to read it later?"
                    _pimmmmBanner.value = ask
                    repository.addMessage(MessageSender.JARVIS, ask, JarvisMode.TASK)
                    speakIfUnmuted(ask)
                }
            }
        }
    }

    private fun decodeUriSafe(uri: Uri): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val src = ImageDecoder.createSource(appContext.contentResolver, uri)
            ImageDecoder.decodeBitmap(src) { decoder, _, _ -> decoder.isMutableRequired = true }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(appContext.contentResolver, uri)
        }
    }.getOrNull()

    // --- OTHER APPS & FAVOURITES ---
    fun deleteFavourite(id: String) {
        vaultRepository.deleteFavourite(id)
    }

    fun openExternalUrl(url: String) {
        phoneControlManager.openUrlInBrowser(url)
    }

    // --- CORE ACCESSORS & PERMISSIONS ---
    fun getAdbUnlockCommand(): String = phoneControlManager.getAdbUnlockCommand()

    fun refreshSpecialPermissions() {
        _hasWriteSecureSettings.value = phoneControlManager.hasWriteSecureSettings()
        refreshBatteryAndRinger()
    }

    fun markOneTimePermissionsAsked() {
        permissionManager.markAllCoreAsked()
        _showOneTimePermPrompt.value = false
    }

    fun onScreenSharePermissionResult(resultCode: Int, data: Intent?) {
        if (resultCode == Activity.RESULT_OK && data != null) {
            permissionManager.markScreenShareConsented()
            JarvisScreenShareManager.startSharing(appContext, resultCode, data)
            viewModelScope.launch {
                val msg = "Screen share is ON, Boss! I can see your screen now. Ask me 'What do you understand here?' or 'Solve this question'."
                repository.addMessage(MessageSender.JARVIS, msg, JarvisMode.VISION)
                speakIfUnmuted(msg)
            }
        } else {
            _errorBanner.value = "Screen share permission was cancelled, Boss."
        }
    }

    fun stopScreenSharing() {
        JarvisScreenShareManager.stopSharing(appContext)
        viewModelScope.launch {
            val msg = "Screen share stopped immediately, Boss. Your screen is 100% private!"
            repository.addMessage(MessageSender.JARVIS, msg, JarvisMode.TASK)
            speakIfUnmuted(msg)
        }
    }

    private fun <T> mapFlowError(label: String, error: Throwable): UiState<T> {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, "Error observing $label", root)
        return UiState.Error(root.message ?: "Failed to load $label")
    }

    fun reportStartupCrashBanner(message: String) { _errorBanner.value = message }
    fun dismissError() { _errorBanner.value = null }
    fun dismissPimmmm() { _pimmmmBanner.value = null }

    fun toggleMute() {
        val next = !_isMuted.value
        _isMuted.value = next
        if (next) speechManager.stopSpeaking()
    }

    fun attachImage(bitmap: Bitmap, label: String, isHandwritten: Boolean = false) {
        activePdfContextId = null
        _pendingImage.value = PendingImageAttachment(bitmap, label, isHandwritten)
    }

    fun clearAttachedImage() { _pendingImage.value = null }

    fun setReplyTarget(message: ChatMessageRecord) {
        _replyingToMessage.value = message
    }

    fun clearReplyTarget() {
        _replyingToMessage.value = null
    }

    fun toggleVoiceGender() {
        val currentPersona = settingsState.value.voicePersona
        val nextPersona = if (currentPersona.baseGender == VoiceGender.MALE) {
            VoicePersona.WARM_FEMALE
        } else {
            VoicePersona.MCU_BRITISH_MALE
        }
        selectVoicePersona(nextPersona, announce = true)
    }

    private fun setVoiceGender(gender: VoiceGender, announce: Boolean) {
        val matchingPersona = if (gender == VoiceGender.FEMALE) {
            VoicePersona.WARM_FEMALE
        } else {
            VoicePersona.MCU_BRITISH_MALE
        }
        vaultRepository.updateSettings { it.copy(voicePersona = matchingPersona) }
        speechManager.setVoicePersona(matchingPersona)
        viewModelScope.launch {
            repository.updateVoiceGender(gender).onFailure { _errorBanner.value = it.localizedMessage }
            if (announce) {
                val reply = if (gender == VoiceGender.FEMALE) {
                    "Voice switched to ${matchingPersona.displayLabel}, Boss. How does that sound?"
                } else {
                    "Voice switched to ${matchingPersona.displayLabel}, Boss."
                }
                repository.addMessage(MessageSender.JARVIS, reply, JarvisMode.TASK)
                speakIfUnmuted(reply)
            }
        }
    }

    fun startVoiceListening(onNeedPermission: () -> Unit, hasPermission: Boolean) {
        if (!hasPermission) {
            onNeedPermission()
            return
        }
        speechManager.startListening(
            onResult = { spoken -> sendUserMessage(spoken) },
            onError = { errMsg -> _errorBanner.value = errMsg }
        )
    }

    fun startVoiceListeningForStudy(onNeedPermission: () -> Unit, hasPermission: Boolean) {
        if (!hasPermission) {
            onNeedPermission()
            return
        }
        speechManager.startListening(
            onResult = { spoken ->
                if (spoken.isNotBlank()) {
                    learnCoordinator.sendStudyMessage(spoken)
                }
            },
            onError = { errMsg -> _errorBanner.value = errMsg }
        )
    }

    fun stopVoiceListening() { speechManager.stopListening() }

    fun refreshBatteryAndRinger() {
        _deviceControls.update {
            it.copy(
                batteryPercent = phoneControlManager.getBatteryPercent(),
                ringerLabel = phoneControlManager.getRingerLabel(),
                mediaVolumePercent = phoneControlManager.getVolumePercent(),
                bluetoothOn = phoneControlManager.isBluetoothEnabled()
            )
        }
    }

    fun setBrightness(level: Float, activity: Activity?) {
        val clamped = level.coerceIn(0.05f, 1.0f)
        _deviceControls.update { it.copy(brightness = clamped) }
        phoneControlManager.applySystemBrightness(activity, clamped)
    }

    fun setVolume(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        _deviceControls.update { it.copy(mediaVolumePercent = clamped) }
        phoneControlManager.setVolumePercent(clamped)
    }

    fun toggleFlashlight() {
        val target = !_deviceControls.value.flashlightOn
        val hwOk = phoneControlManager.setFlashlight(target)
        _deviceControls.update {
            it.copy(
                flashlightOn = target,
                activeActionBanner = if (hwOk) "Flashlight ${if (target) "ON" else "OFF"}"
                else "Flashlight ${if (target) "ON" else "OFF"} (Unavailable on this device)"
            )
        }
    }

    fun setWifiControl(enable: Boolean) {
        _deviceControls.update { it.copy(wifiOn = enable) }
        val reply = phoneControlManager.controlWifi(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setMobileDataControl(enable: Boolean) {
        _deviceControls.update { it.copy(mobileDataOn = enable) }
        val reply = phoneControlManager.controlMobileData(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setHotspotControl(enable: Boolean) {
        _deviceControls.update { it.copy(hotspotOn = enable) }
        val reply = phoneControlManager.controlHotspot(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setAirplaneModeControl(enable: Boolean) {
        _deviceControls.update { it.copy(airplaneModeOn = enable) }
        val reply = phoneControlManager.controlAirplaneMode(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setDataSaverControl(enable: Boolean) {
        _deviceControls.update { it.copy(dataSaverOn = enable) }
        val reply = phoneControlManager.controlDataSaver(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setEyeProtectionControl(enable: Boolean) {
        _deviceControls.update { it.copy(eyeProtectionOn = enable) }
        val reply = phoneControlManager.controlEyeProtection(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setDarkModeControl(enable: Boolean) {
        _deviceControls.update { it.copy(darkModeOn = enable) }
        val reply = phoneControlManager.controlDarkMode(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setAutoRotateControl(enable: Boolean) {
        _deviceControls.update { it.copy(autoRotateOn = enable) }
        val reply = phoneControlManager.controlAutoRotate(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setAutoBrightnessControl(enable: Boolean) {
        _deviceControls.update { it.copy(autoBrightnessOn = enable) }
        val reply = phoneControlManager.controlAutoBrightness(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setMediaVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        _deviceControls.update { it.copy(mediaVolumePercent = clamped) }
        phoneControlManager.setStreamVolumePercent(android.media.AudioManager.STREAM_MUSIC, clamped)
    }

    fun setRingVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        _deviceControls.update { it.copy(ringVolumePercent = clamped) }
        phoneControlManager.setStreamVolumePercent(android.media.AudioManager.STREAM_RING, clamped)
    }

    fun setAlarmVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        _deviceControls.update { it.copy(alarmVolumePercent = clamped) }
        phoneControlManager.setStreamVolumePercent(android.media.AudioManager.STREAM_ALARM, clamped)
    }

    fun setRingerModeControl(mode: String) {
        _deviceControls.update { it.copy(ringerMode = mode, ringerLabel = mode) }
        val reply = phoneControlManager.setRingerMode(mode)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setDoNotDisturbControl(enable: Boolean) {
        _deviceControls.update { it.copy(doNotDisturbOn = enable) }
        val reply = phoneControlManager.controlDoNotDisturb(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setLocationControl(enable: Boolean) {
        _deviceControls.update { it.copy(locationOn = enable) }
        val reply = phoneControlManager.controlLocation(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setNfcControl(enable: Boolean) {
        _deviceControls.update { it.copy(nfcOn = enable) }
        val reply = phoneControlManager.controlNfc(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setBatterySaverControl(enable: Boolean) {
        _deviceControls.update { it.copy(batterySaverOn = enable) }
        val reply = phoneControlManager.controlBatterySaver(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun toggleBluetoothAndScan(scanNow: Boolean = false) {
        val nextBt = if (scanNow) true else !_deviceControls.value.bluetoothOn
        if (!nextBt) {
            val res = phoneControlManager.setBluetoothEnabled(false)
            _deviceControls.update {
                it.copy(bluetoothOn = false, bluetoothScanning = false, discoveredDevices = emptyList(), connectedDevice = null, activeActionBanner = res)
            }
            return
        }
        val enableRes = phoneControlManager.setBluetoothEnabled(true)
        _deviceControls.update {
            it.copy(
                bluetoothOn = true,
                bluetoothScanning = scanNow,
                discoveredDevices = if (scanNow) emptyList() else it.discoveredDevices,
                activeActionBanner = if (scanNow) "Scanning real Bluetooth devices..." else enableRes
            )
        }
        if (scanNow) {
            val foundList = mutableListOf<BluetoothDeviceInfo>()
            phoneControlManager.scanRealBluetoothDevices { device ->
                if (foundList.none { it.name == device.name }) {
                    foundList.add(device)
                    _deviceControls.update {
                        it.copy(discoveredDevices = foundList.toList(), activeActionBanner = "Found ${foundList.size} Bluetooth devices")
                    }
                }
            }
            viewModelScope.launch { delay(4000L); _deviceControls.update { it.copy(bluetoothScanning = false) } }
        }
    }

    fun connectBluetoothDevice(deviceName: String) {
        _deviceControls.update {
            it.copy(bluetoothOn = true, connectedDevice = deviceName, activeActionBanner = "Connected to $deviceName")
        }
        val msg = "Connected to $deviceName right away, Boss!"
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, msg, JarvisMode.TASK); speakIfUnmuted(msg) }
    }

    fun launchApp(appName: String) {
        val status = phoneControlManager.openExternalApp(appName)
        _deviceControls.update { it.copy(activeActionBanner = status) }
    }

    fun simulateIncomingNotification(
        appName: String = "WhatsApp",
        senderName: String = "Michael Yakubu",
        body: String = "Hey Boss, let's meet at SEET Hall"
    ) {
        phoneControlManager.pulsePimmmmNotification()
        _pimmmmBanner.value = "New $appName message from $senderName"
        viewModelScope.launch {
            repository.addNotification(appName, senderName, body).onFailure { _errorBanner.value = it.localizedMessage }
            speakIfUnmuted("Boss, you have a new $appName message from $senderName.")
        }
    }

    fun updateDraftText(newText: String) { _draftReply.update { it?.copy(draftText = newText) } }

    fun selectNotificationForReply(notification: InboxNotification) {
        activeFocusedNotifId = notification.id
        _draftReply.value = DraftReplyState(notification.id, notification.senderName, "")
    }

    fun sendDraftReply() {
        val draft = _draftReply.value ?: return
        if (draft.draftText.isBlank()) return
        viewModelScope.launch {
            repository.markNotificationReplied(draft.notificationId, draft.draftText)
                .onSuccess {
                    _draftReply.value = null
                    val remaining = (notificationsState.value as? UiState.Success)?.data
                        ?.filter { it.unread && it.id != draft.notificationId && it.appName.equals("WhatsApp", true) }
                        .orEmpty()
                    val confirmText = if (remaining.isNotEmpty()) {
                        "Sent to ${draft.senderName}. You still have ${remaining.size} unread messages from ${remaining.joinToString(" and ") { it.senderName }}."
                    } else {
                        "Sent to ${draft.senderName}, Boss. Inbox clear!"
                    }
                    repository.addMessage(MessageSender.JARVIS, confirmText, JarvisMode.TASK)
                    speakIfUnmuted(confirmText)
                }
                .onFailure { err -> _errorBanner.value = err.localizedMessage }
        }
    }

    fun addTask(title: String, dueLabel: String = "Today") {
        viewModelScope.launch { repository.addTask(title, dueLabel).onFailure { _errorBanner.value = it.localizedMessage } }
    }

    fun toggleTask(task: TaskItem) {
        viewModelScope.launch { repository.toggleTask(task.id, !task.completed).onFailure { _errorBanner.value = it.localizedMessage } }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch { repository.deleteTask(taskId).onFailure { _errorBanner.value = it.localizedMessage } }
    }

    fun addTimetableEntry(courseCode: String, dayOfWeek: String, timeLabel: String, venue: String, lecturer: String = "") {
        viewModelScope.launch {
            repository.addTimetableEntry(courseCode, dayOfWeek, timeLabel, venue, lecturer).onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun deleteTimetableEntry(entryId: String) {
        viewModelScope.launch { repository.deleteTimetableEntry(entryId).onFailure { _errorBanner.value = it.localizedMessage } }
    }

    fun addNote(title: String, content: String, courseCode: String = "General") {
        viewModelScope.launch { repository.addNote(title, content, courseCode).onFailure { _errorBanner.value = it.localizedMessage } }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch { repository.deleteNote(noteId).onFailure { _errorBanner.value = it.localizedMessage } }
    }

    fun saveBitmapToMemory(caption: String, bitmap: Bitmap) {
        viewModelScope.launch {
            val base64 = encodeBitmapThumbnailBase64(bitmap)
            repository.saveImage(caption, base64).onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun deleteSavedImage(imageId: String) {
        viewModelScope.launch { repository.deleteImage(imageId).onFailure { _errorBanner.value = it.localizedMessage } }
    }

    private fun encodeBitmapThumbnailBase64(bitmap: Bitmap): String {
        val maxDim = 480
        val ratio = minOf(1f, maxDim.toFloat() / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1))
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        val resized = if (ratio < 1f) Bitmap.createScaledBitmap(bitmap, targetW, targetH, true) else bitmap
        val stream = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, 70, stream)
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }

    // --- SUPABASE SYNC ---
    fun saveSupabaseCredentials(url: String, anonKey: String) {
        supabaseRepository.saveCredentials(url, anonKey)
        _supabaseSyncState.value = "Supabase configuration updated."
    }

    fun testSupabaseConnection(url: String, anonKey: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val result = supabaseRepository.testConnection(url, anonKey)
            result.onSuccess { msg ->
                _supabaseSyncState.value = "Supabase Connected: $msg"
                val (remotePdfs, remoteTimeline, remoteFavs) = supabaseRepository.pullVaultFromSupabase(currentUserId)
                vaultRepository.mergeRestoredPdfs(remotePdfs)
                vaultRepository.mergeRestoredTimeline(remoteTimeline)
                vaultRepository.mergeRestoredFavourites(remoteFavs)
                speakIfUnmuted("Supabase connected and history restored, Boss!")
                onResult(true, msg)
            }.onFailure { err ->
                val errMsg = err.localizedMessage ?: "Connection failed"
                _supabaseSyncState.value = "Supabase Error: $errMsg"
                onResult(false, errMsg)
            }
        }
    }

    fun triggerSupabaseSync() {
        viewModelScope.launch {
            _supabaseSyncState.value = "Syncing all data with Supabase..."
            val result = supabaseRepository.syncAllData(
                userId = currentUserId,
                userEmail = userEmail,
                profile = (profileState.value as? UiState.Success)?.data,
                chats = (messagesState.value as? UiState.Success)?.data.orEmpty(),
                tasks = (tasksState.value as? UiState.Success)?.data.orEmpty(),
                timetable = (timetableState.value as? UiState.Success)?.data.orEmpty(),
                notes = (notesState.value as? UiState.Success)?.data.orEmpty(),
                images = (imagesState.value as? UiState.Success)?.data.orEmpty(),
                pdfs = pdfsState.value,
                timeline = timelineState.value,
                favourites = favouritesState.value,
                expenses = expensesState.value,
                creations = creationsState.value,
                examResults = examResultsState.value,
                sleepLogs = sleepLogsState.value
            )
            result.onSuccess { summary ->
                _supabaseSyncState.value = summary
                speakIfUnmuted("Supabase sync complete Boss! Everything backed up.")
            }.onFailure { err ->
                _supabaseSyncState.value = "Sync failed: ${err.localizedMessage}"
                _errorBanner.value = "Supabase sync error: ${err.localizedMessage}"
            }
        }
    }

    // --- DIAGNOSTICS, PORTAL VAULT, CREATOR STUDIO, MONEY, GUARD, VOICE READER ---
    fun runDiagnostics() {
        refreshSpecialPermissions()
        val base = diagnosticsEngine.runFullCheck(supabaseConfig.value)
        val intelChecks = SelfDiagnosticEngine.buildIntelligenceChecks(
            devicePort = phoneControlManager,
            executionMonitor = executionMonitor,
            learningEngine = adaptiveLearningEngine,
            memoryManager = memoryManager,
            speechManager = speechManager,
            permissionManager = permissionManager,
            autonomyLevel = settingsState.value.autonomyLevel,
            autopilotEnabled = settingsState.value.autopilotEnabled,
            isOnline = !settingsState.value.offlineModeForced && phoneControlManager.isNetworkConnected()
        )
        _diagnosticReport.value = base.copy(checks = base.checks + intelChecks)
        viewModelScope.launch {
            val probe = withContext(Dispatchers.IO) {
                com.example.firebase.probeLiveAppCheckToken(appContext)
            }
            val updatedBase = diagnosticsEngine.runFullCheck(
                supabaseConfig = supabaseConfig.value,
                liveAppCheckResult = probe
            )
            _diagnosticReport.value = updatedBase.copy(checks = updatedBase.checks + intelChecks)
        }
    }

    fun getRuntimeApkSha1(): String? = diagnosticsEngine.getApkSha1Fingerprint()

    fun dismissDiagnostics() {
        _diagnosticReport.value = null
    }

    fun openWebPortal(url: String) {
        _activeWebPortalUrl.value = url
    }

    fun closeWebPortal() {
        _activeWebPortalUrl.value = null
    }

    fun savePortalCredential(label: String, url: String, username: String, password: String) {
        credentialVault.saveCredential(label, url, username, password)
        _portalCredentials.value = credentialVault.getAllCredentials()
    }

    fun deletePortalCredential(id: String) {
        credentialVault.deleteCredential(id)
        _portalCredentials.value = credentialVault.getAllCredentials()
    }

    fun summarizeWebPortalPage(title: String, pageText: String) {
        closeWebPortal()
        if (pageText.isBlank()) {
            _errorBanner.value = "Page had no readable text to summarize, Boss."
            return
        }
        sendUserMessage("Summarize this webpage \"$title\" clearly for me:\n${pageText.take(2500)}")
    }

    fun readNoteAloud(note: NoteItem) {
        readTextPodcast("${note.title}. ${note.content}", "Note: ${note.title}")
    }

    fun readPdfAloud(pdf: PdfVaultItem) {
        val text = pdf.extractedContent.ifBlank { pdf.summaryText }
        readTextPodcast("${pdf.title}. $text", "PDF: ${pdf.title}")
    }

    private fun readTextPodcast(fullText: String, label: String) {
        val chunks = fullText.chunked(2400)
        if (chunks.isEmpty()) return
        _isVoiceReadingActive.value = true
        _pimmmmBanner.value = "Voice Reader Podcast playing: $label"
        fun speakIndex(idx: Int) {
            if (idx >= chunks.size || !_isVoiceReadingActive.value) {
                _isVoiceReadingActive.value = false
                return
            }
            speechManager.speak(chunks[idx]) {
                if (_isVoiceReadingActive.value) {
                    speakIndex(idx + 1)
                }
            }
        }
        speakIndex(0)
    }

    fun stopVoiceReader() {
        _isVoiceReadingActive.value = false
        speechManager.stopSpeaking()
    }

    fun addManualExpense(title: String, amount: Double, category: String) {
        vaultRepository.addExpense(title, amount, category)
        vaultRepository.logTimeline("Expense: ₦${amount.toInt()} ($category)", "Money", title)
    }

    fun deleteExpense(id: String) {
        vaultRepository.deleteExpense(id)
    }

    fun updateMonthlyBudget(budgetNaira: Double) {
        vaultRepository.updateSettings { it.copy(monthlyBudgetNaira = budgetNaira.coerceAtLeast(1000.0)) }
    }

    fun deleteCreation(id: String) {
        vaultRepository.deleteCreation(id)
    }

    fun createSlidesDeck(topicInput: String) {
        val topic = topicInput.trim().ifBlank { "Mechanical Engineering 200L Presentation" }
        viewModelScope.launch {
            _isThinking.value = true
            _streamingReply.value = "Designing landscape presentation slides for \"$topic\"..."
            try {
                val raw = aiRepository.generateSlidesOutlineJson(topic, (profileState.value as? UiState.Success)?.data)
                val sections = parseSlideSections(raw, topic)
                val pdfRes = pdfManager.generateSlidesDeckPdf(topic, sections)
                vaultRepository.addCreation(pdfRes.title, "Slides PDF (${pdfRes.pageCount}p)", pdfRes.filePath)
                vaultRepository.logTimeline("Created Slides: ${pdfRes.title}", "Studio", "${pdfRes.pageCount} landscape slides generated")
                _streamingReply.value = null
                _isThinking.value = false
                val msg = "✅ Created ${pdfRes.pageCount}-slide Presentation PDF \"${pdfRes.title}\" inside Studio! You can share it straight to WhatsApp/Xender."
                repository.addMessage(MessageSender.JARVIS, msg, JarvisMode.STUDY)
                speakIfUnmuted("Slides deck ready in Creator Studio, Boss!")
            } catch (e: Exception) {
                _streamingReply.value = null
                _isThinking.value = false
                _errorBanner.value = "Slides creation error: ${e.localizedMessage}"
            }
        }
    }

    private fun parseSlideSections(raw: String, fallbackTopic: String): List<Pair<String, String>> {
        return runCatching {
            val start = raw.indexOf('[')
            val end = raw.lastIndexOf(']')
            if (start >= 0 && end > start) {
                val arr = JSONArray(raw.substring(start, end + 1))
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    o.optString("heading", "Slide ${i + 1}") to o.optString("body", "")
                }
            } else emptyList()
        }.getOrDefault(emptyList()).ifEmpty {
            listOf(
                "Slide 1: $fallbackTopic" to "Prepared by Elijah Limson • MAU Yola Mechanical Engineering 200L.",
                "Slide 2: Core Principles & Equations" to "Fundamental engineering theory, governing equations, and assumptions.",
                "Slide 3: Applications & Conclusion" to "Practical Mechanical Engineering applications across Nigeria & industry."
            )
        }
    }

    fun createPosterImage(title: String, subtitle: String, bodyText: String) {
        viewModelScope.launch {
            val file = pdfManager.generatePosterPng(
                title = title.ifBlank { "MAU Engineering Event" },
                subtitle = subtitle.ifBlank { "Mechanical Engineering 200L • Yola" },
                bodyText = bodyText.ifBlank { "Created with J.A.R.V.I.S. Studio" }
            )
            _lastCreationBitmapPath.value = file.absolutePath
            vaultRepository.addCreation(title.ifBlank { "Jarvis Poster" }, "Poster PNG", file.absolutePath)
            vaultRepository.logTimeline("Poster Graphic: $title", "Studio", "1080x1350 PNG rendered")
            _pimmmmBanner.value = "Poster PNG created & saved in Dashboard > Studio!"
        }
    }

    fun createGraphicCard(cardType: String, title: String, subtitle: String, bodyText: String) {
        viewModelScope.launch {
            val cleanType = cardType.ifBlank { "Greeting Card" }
            val cleanTitle = title.ifBlank { "J.A.R.V.I.S. Design Card" }
            val cleanSub = subtitle.ifBlank { "Crafted by J.A.R.V.I.S. Studio" }
            val file = pdfManager.generateGraphicCardPng(
                cardType = cleanType,
                title = cleanTitle,
                subtitle = cleanSub,
                bodyText = bodyText.ifBlank { "Engineered with precision and style for Elijah Limson." }
            )
            _lastCreationBitmapPath.value = file.absolutePath
            vaultRepository.addCreation(cleanTitle, "Card PNG ($cleanType)", file.absolutePath)
            vaultRepository.logTimeline("Designed $cleanType: $cleanTitle", "Studio", "Custom graphic card PNG created")
            val msg = "Designed your $cleanType \"$cleanTitle\" and saved it to Studio!\n[STUDIO_IMG:${file.absolutePath}]"
            repository.addMessage(MessageSender.JARVIS, msg, JarvisMode.TASK, hasImage = true)
            _pimmmmBanner.value = "$cleanType PNG saved in Studio!"
            speakIfUnmuted("Your $cleanType is ready and saved in Studio, Boss!")
        }
    }

    fun saveImageFileToGallery(imagePath: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val bmp = runCatching { BitmapFactory.decodeFile(imagePath) }.getOrNull()
            if (bmp == null) {
                _errorBanner.value = "Could not load image file for saving."
                return@launch
            }
            val (ok, detail) = phoneControlManager.saveBitmapToGalleryDownloads(bmp, "JARVIS_Art")
            if (ok) {
                _pimmmmBanner.value = detail
            } else {
                _errorBanner.value = detail
            }
        }
    }

    fun generateAiImage(rawPrompt: String) {
        if (JarvisResearchClassifier.isBareImageGenRequest(rawPrompt)) {
            viewModelScope.launch {
                val ask = "Sure, Boss! What would you like me to create? Tell me the subject, style (e.g., photorealistic, anime, futuristic cyberpunk, blueprint, watercolor), and colors or mood."
                repository.addMessage(MessageSender.JARVIS, ask, JarvisMode.VISION)
                speakIfUnmuted(ask)
            }
            return
        }
        val cleanPrompt = rawPrompt
            .replace(Regex("^(?:please\\s+|jarvis[,\\s]*)?(?:generate|create|make|draw|paint|design|render)\\s+(?:an?\\s+)?(?:ai\\s+)?(?:image|picture|photo|pic|artwork|illustration|portrait|logo|avatar|wallpaper|sketch)\\s*(?:of|for)?\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleanPrompt.isBlank()) {
            viewModelScope.launch {
                val ask = "What should the image show, Boss? Describe the subject, style, and mood."
                repository.addMessage(MessageSender.JARVIS, ask, JarvisMode.VISION)
                speakIfUnmuted(ask)
            }
            return
        }

        viewModelScope.launch {
            if (settingsState.value.offlineModeForced) {
                val msg = "Offline Mode is ON, Boss! Disable Offline Mode (tap Offline pill or say 'Go online') to generate live AI artwork, or tap 'Design Card' for instant 100% offline graphic cards."
                repository.addMessage(MessageSender.JARVIS, msg, JarvisMode.TASK)
                speakIfUnmuted(msg)
                return@launch
            }
            _activeMode.value = JarvisMode.VISION
            _isThinking.value = true
            _isGeneratingImage.value = true
            val (_, autoData) = ensureOnlineConnectionIfAllowed("AI Image Studio")
            _streamingReply.value = "Synthesizing high-res AI image for \"$cleanPrompt\" (usually 20–50 seconds)..."
            val (bitmap, detailOrError) = aiRepository.generateImageFromPrompt(cleanPrompt)
            _streamingReply.value = null
            _isThinking.value = false
            _isGeneratingImage.value = false
            releaseTemporaryDataIfIdle(autoData, "AI Image Studio")

            if (bitmap != null) {
                val outFile = pdfManager.saveBitmapToCreationPng(bitmap, "ai_art")
                _lastCreationBitmapPath.value = outFile.absolutePath
                vaultRepository.addCreation(cleanPrompt.take(55), "AI Image PNG", outFile.absolutePath)
                vaultRepository.logTimeline("AI Image: ${cleanPrompt.take(50)}", "Studio", "Generated via Gemini Image Studio")
                val captionText = detailOrError?.let { "\n$it" }.orEmpty()
                val msg = "Here is the AI image I generated for \"$cleanPrompt\", Boss!$captionText\n[STUDIO_IMG:${outFile.absolutePath}]"
                repository.addMessage(MessageSender.JARVIS, msg, JarvisMode.VISION, hasImage = true)
                speakIfUnmuted("Your image for $cleanPrompt is ready, Boss! Say refine image if you want any edits.")
            } else {
                val errMsg = detailOrError ?: "Image generation failed."
                _errorBanner.value = errMsg
                repository.addMessage(
                    MessageSender.JARVIS,
                    "Boss, Image Studio couldn't generate that right now: $errMsg",
                    JarvisMode.TASK
                )
            }
        }
    }

    fun refineImageWithInstruction(instruction: String, explicitImagePath: String? = null) {
        val cleanInstruction = instruction.trim().ifBlank { "Enhance colors, sharpness, lighting, and visual polish." }
        val pendingBmp = _pendingImage.value?.bitmap
        val resolvedBmp = when {
            !explicitImagePath.isNullOrBlank() -> runCatching { BitmapFactory.decodeFile(explicitImagePath) }.getOrNull()
            pendingBmp != null -> {
                _pendingImage.value = null
                pendingBmp
            }
            !_lastCreationBitmapPath.value.isNullOrBlank() ->
                runCatching { BitmapFactory.decodeFile(_lastCreationBitmapPath.value) }.getOrNull()
            else -> null
        }

        if (resolvedBmp == null) {
            viewModelScope.launch {
                val hint = "Boss, attach a photo or generate an image first, then tell me how you want to refine or edit it!"
                repository.addMessage(MessageSender.JARVIS, hint, JarvisMode.TASK)
                speakIfUnmuted(hint)
            }
            return
        }

        viewModelScope.launch {
            if (settingsState.value.offlineModeForced) {
                val msg = "Offline Mode is active, Boss. Say 'Go online' so I can connect to refine that image."
                repository.addMessage(MessageSender.JARVIS, msg, JarvisMode.TASK)
                speakIfUnmuted(msg)
                return@launch
            }
            _activeMode.value = JarvisMode.VISION
            _isThinking.value = true
            _isGeneratingImage.value = true
            val (_, autoData) = ensureOnlineConnectionIfAllowed("AI Image Refinement")
            _streamingReply.value = "Refining image with instruction: \"$cleanInstruction\"..."
            val (refinedBmp, detailOrError) = aiRepository.refineImageWithPrompt(resolvedBmp, cleanInstruction)
            _streamingReply.value = null
            _isThinking.value = false
            _isGeneratingImage.value = false
            releaseTemporaryDataIfIdle(autoData, "Image Refinement")

            if (refinedBmp != null) {
                val outFile = pdfManager.saveBitmapToCreationPng(refinedBmp, "ai_refined")
                _lastCreationBitmapPath.value = outFile.absolutePath
                vaultRepository.addCreation("Refined: ${cleanInstruction.take(45)}", "Refined AI PNG", outFile.absolutePath)
                vaultRepository.logTimeline("Refined Image", "Studio", cleanInstruction.take(70))
                val captionText = detailOrError?.let { "\n$it" }.orEmpty()
                val msg = "Done, Boss! Here is your refined image ($cleanInstruction):$captionText\n[STUDIO_IMG:${outFile.absolutePath}]"
                repository.addMessage(MessageSender.JARVIS, msg, JarvisMode.VISION, hasImage = true)
                speakIfUnmuted("Your refined image is ready, Boss!")
            } else {
                val errMsg = detailOrError ?: "Image refinement failed."
                _errorBanner.value = errMsg
                repository.addMessage(
                    MessageSender.JARVIS,
                    "Boss, I couldn't refine that image right now: $errMsg",
                    JarvisMode.TASK
                )
            }
        }
    }

    fun speakMessageAloud(rawText: String) {
        val clean = rawText.replace(Regex("\\[STUDIO_IMG:[^\\]]+\\]"), "").trim()
        if (clean.isNotBlank()) {
            speechManager.speak(clean)
        }
    }

    fun saveMessageAsNote(rawText: String) {
        val clean = rawText.replace(Regex("\\[STUDIO_IMG:[^\\]]+\\]"), "").trim()
        if (clean.isBlank()) return
        val title = clean.lines().firstOrNull()?.take(48)?.ifBlank { "JARVIS Insight" } ?: "JARVIS Insight"
        addNote(title = title, content = clean, courseCode = "JARVIS Brain")
        _pimmmmBanner.value = "Saved reply to Memory > Notes!"
    }

    fun exportMessageAsPdf(rawText: String) {
        val clean = rawText.replace(Regex("\\[STUDIO_IMG:[^\\]]+\\]"), "").trim()
        if (clean.isBlank()) return
        val title = clean.lines().firstOrNull()?.take(55)?.ifBlank { "JARVIS Export" } ?: "JARVIS Export"
        val res = pdfManager.generatePdfFromText(
            title = title,
            subtitle = "Exported from J.A.R.V.I.S. Conversation • MAU Yola",
            bodyText = clean
        )
        vaultRepository.upsertPdf(
            PdfVaultItem(
                id = res.id,
                title = res.title,
                subject = "Chat Export",
                filePath = res.filePath,
                summaryText = clean.take(350),
                extractedContent = clean,
                pageCount = res.pageCount,
                progressPercent = 100
            )
        )
        _pimmmmBanner.value = "Exported reply as PDF \"${res.title}\" inside Dashboard > My PDFs!"
    }

    fun setScreenTimeoutSeconds(seconds: Int) {
        val msg = phoneControlManager.setScreenTimeoutSeconds(seconds)
        _deviceControls.update { it.copy(activeActionBanner = msg) }
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, msg, JarvisMode.TASK); speakIfUnmuted(msg) }
    }

    fun setAlarmCommand(hour24: Int, minute: Int, label: String = "J.A.R.V.I.S. Alarm") {
        val msg = phoneControlManager.setAlarm(hour24, minute, label)
        _deviceControls.update { it.copy(activeActionBanner = msg) }
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, msg, JarvisMode.TASK); speakIfUnmuted(msg) }
    }

    fun setTimerCommand(seconds: Int, label: String = "Study Timer") {
        val msg = phoneControlManager.setTimer(seconds, label)
        _deviceControls.update { it.copy(activeActionBanner = msg) }
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, msg, JarvisMode.TASK); speakIfUnmuted(msg) }
    }

    fun performSystemUiAction(action: String) {
        val msg = when (action) {
            "lock" -> phoneControlManager.lockDeviceScreen()
            "screenshot" -> phoneControlManager.takeDeviceScreenshot()
            "quick_settings" -> phoneControlManager.openQuickSettingsPanel()
            "notifications" -> phoneControlManager.openNotificationsPanel()
            else -> "Unknown system UI action."
        }
        _deviceControls.update { it.copy(activeActionBanner = msg) }
        viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, msg, JarvisMode.TASK); speakIfUnmuted(msg) }
    }

    fun shareFile(filePath: String, mimeType: String, targetPackage: String? = null) {
        val status = phoneControlManager.shareFileViaApp(filePath, mimeType, targetPackage)
        _pimmmmBanner.value = status
    }

    fun logSleep(sleepStart: String, wakeLabel: String, hours: Double, wellnessNote: String) {
        vaultRepository.addSleepLog(sleepStart, wakeLabel, hours, wellnessNote)
        vaultRepository.logTimeline("Sleep: ${hours}h ($sleepStart-$wakeLabel)", "Wellness", wellnessNote)
    }

    fun saveEmergencyProfile(profile: EmergencyProfile) {
        vaultRepository.saveEmergencyProfile(profile)
        _pimmmmBanner.value = "Emergency medical ID & SOS contacts saved!"
    }

    fun triggerSosAlert() {
        val ep = vaultRepository.emergencyProfile.value
        val sosText = "SOS URGENT FROM ELIJAH LIMSON (MAU Yola / Gombe): I need urgent help. Blood Group: ${ep.bloodGroup}, Genotype: ${ep.genotype}. Notes: ${ep.medicalNotes}."
        if (ep.emergencyPhone.isNotBlank()) {
            phoneControlManager.sendWhatsAppMessage(ep.emergencyPhone, sosText)
            phoneControlManager.callContactByName(ep.emergencyPhone)
        } else {
            phoneControlManager.sendWhatsAppMessage(ep.emergencyContacts.substringBefore(',').trim(), sosText)
        }
        _pimmmmBanner.value = "SOS Alert triggered for ${ep.emergencyContacts}!"
    }

    // --- NIGHT REVIEW (9 PM) ---
    fun triggerNightReview(speakAloud: Boolean = true) {
        val profile = (profileState.value as? UiState.Success)?.data
        val userName = profile?.userName ?: "Elijah Limson"
        val tasks = (tasksState.value as? UiState.Success)?.data.orEmpty()
        val completedToday = tasks.count { it.completed }
        val remainingTasks = tasks.count { !it.completed }
        val timetable = (timetableState.value as? UiState.Success)?.data.orEmpty()

        val tomorrowClasses = timetable.take(2)
        val scheduleSnippet = if (tomorrowClasses.isNotEmpty()) {
            "Tomorrow you have ${tomorrowClasses.joinToString(" and ") { "${it.courseCode} at ${it.venue} at ${it.timeLabel}" }}"
        } else {
            "No classes scheduled for tomorrow on your timetable"
        }

        val reviewText = "Good evening Boss $userName, time for your night review! Today you completed $completedToday tasks, " +
            "with $remainingTasks tasks remaining. $scheduleSnippet. Rest well tonight, Boss — tomorrow we continue!"

        _activeMode.value = JarvisMode.NIGHT_REVIEW
        vaultRepository.logTimeline(
            topic = "Night Review",
            category = "Review",
            summary = "Completed $completedToday tasks, $remainingTasks left"
        )
        viewModelScope.launch {
            repository.addMessage(MessageSender.JARVIS, reviewText, JarvisMode.NIGHT_REVIEW)
            if (speakAloud) speakIfUnmuted(reviewText)
        }
    }

    fun checkClassReminder() {
        val timetable = (timetableState.value as? UiState.Success)?.data.orEmpty()
        if (timetable.isEmpty()) return
        val now = Calendar.getInstance()
        val todayName = SimpleDateFormat("EEEE", Locale.US).format(now.time)
        val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now.time)
        for (entry in timetable) {
            if (!entry.dayOfWeek.equals(todayName, ignoreCase = true) && entry.dayOfWeek.isNotBlank()) continue
            val key = "${todayDate}_${entry.id}_${entry.courseCode}"
            if (key in remindedClassKeys) continue
            try {
                val parsed = SimpleDateFormat("h:mm a", Locale.US).parse(entry.timeLabel) ?: continue
                val classCal = Calendar.getInstance().apply {
                    time = parsed
                    set(Calendar.YEAR, now.get(Calendar.YEAR))
                    set(Calendar.MONTH, now.get(Calendar.MONTH))
                    set(Calendar.DAY_OF_MONTH, now.get(Calendar.DAY_OF_MONTH))
                }
                val diffMins = ((classCal.timeInMillis - now.timeInMillis) / 60_000L).toInt()
                if (diffMins in 1..30) {
                    remindedClassKeys.add(key)
                    val lecturerMention = if (entry.lecturer.isNotBlank()) " with ${entry.lecturer}" else ""
                    val alert = "Boss, you have ${entry.courseCode} in $diffMins minutes at ${entry.venue}$lecturerMention! Time to head over."
                    speakIfUnmuted(alert)
                    viewModelScope.launch { repository.addMessage(MessageSender.JARVIS, alert, JarvisMode.TASK) }
                    break
                }
            } catch (_: Exception) {}
        }
    }

    // --- LEARN MODE / QUIZZES & TIMED CBT EXAMS (10 / 20 / 30 Qs) ---
    fun loadQuizForCourse(courseCode: String, isExamMode: Boolean, questionCount: Int = _quizState.value.questionCountTarget) {
        examTimerJob?.cancel()
        val count = questionCount.coerceIn(5, 30)
        val targetCourse = courseCode.uppercase().trim().ifBlank { "MEE 201" }
        val (topic, questions) = JarvisQuizBank.getQuestionsForCourse(targetCourse, count)
        val initialSeconds = if (isExamMode) count * 35 else count * 30
        _quizState.value = QuizState(
            courseCode = targetCourse,
            topic = topic,
            questions = questions,
            questionCountTarget = count,
            selectedAnswers = emptyMap(),
            isSubmitted = false,
            score = 0,
            isExamMode = isExamMode,
            timeRemainingSeconds = initialSeconds,
            isTimerActive = isExamMode,
            studyPlanText = JarvisQuizBank.buildStudyPlan(targetCourse, 7)
        )
        _activeMode.value = if (isExamMode) JarvisMode.EXAM else JarvisMode.STUDY

        val intro = if (isExamMode) {
            "CBT Exam Mode activated for $targetCourse: ${questions.size} questions, ${initialSeconds / 60} mins timer started. Good luck Boss!"
        } else {
            "Teacher Mode ready for $targetCourse ($topic • ${questions.size} Qs). Let's smash it!"
        }
        speakIfUnmuted(intro)

        if (isExamMode) startExamTimer()
    }

    fun generateAiMockExam(courseCode: String, questionCount: Int) {
        viewModelScope.launch {
            _isThinking.value = true
            _streamingReply.value = "Generating ${questionCount}-question MAU CBT Exam for $courseCode..."
            val raw = aiRepository.generateCbtQuestionsJson(courseCode, questionCount, (profileState.value as? UiState.Success)?.data)
            val parsed = parseAiQuestionsJson(raw, courseCode)
            _streamingReply.value = null
            _isThinking.value = false
            if (parsed.size >= 5) {
                examTimerJob?.cancel()
                val secs = parsed.size * 35
                _quizState.value = QuizState(
                    courseCode = courseCode,
                    topic = "AI Generated MAU Past Set",
                    questions = parsed,
                    questionCountTarget = questionCount,
                    selectedAnswers = emptyMap(),
                    isSubmitted = false,
                    score = 0,
                    isExamMode = true,
                    timeRemainingSeconds = secs,
                    isTimerActive = true,
                    studyPlanText = JarvisQuizBank.buildStudyPlan(courseCode, 7)
                )
                startExamTimer()
                speakIfUnmuted("AI Mock Exam ready for $courseCode with ${parsed.size} questions, Boss!")
            } else {
                loadQuizForCourse(courseCode, isExamMode = true, questionCount = questionCount)
            }
        }
    }

    private fun parseAiQuestionsJson(raw: String, courseCode: String): List<QuizQuestion> {
        return runCatching {
            val start = raw.indexOf('[')
            val end = raw.lastIndexOf(']')
            if (start < 0 || end <= start) return emptyList()
            val arr = JSONArray(raw.substring(start, end + 1))
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val optsArr = o.optJSONArray("options") ?: return@mapNotNull null
                val opts = (0 until optsArr.length()).map { j -> optsArr.optString(j) }
                if (opts.size < 4) return@mapNotNull null
                QuizQuestion(
                    id = "ai_${i}_${System.currentTimeMillis()}",
                    question = o.optString("question"),
                    options = opts.take(4),
                    correctIndex = o.optInt("correctIndex", 0).coerceIn(0, 3),
                    explanation = o.optString("explanation", "Review formula & units."),
                    courseCode = courseCode
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun startExamTimer() {
        examTimerJob?.cancel()
        examTimerJob = viewModelScope.launch {
            while (_quizState.value.timeRemainingSeconds > 0 && !_quizState.value.isSubmitted) {
                delay(1000L)
                _quizState.update { state ->
                    state.copy(timeRemainingSeconds = (state.timeRemainingSeconds - 1).coerceAtLeast(0))
                }
            }
            if (!_quizState.value.isSubmitted) submitQuiz()
        }
    }

    fun selectQuizAnswer(questionIndex: Int, selectedOptionIndex: Int) {
        val current = _quizState.value
        if (current.isSubmitted) return
        val updatedAnswers = current.selectedAnswers.toMutableMap().apply { put(questionIndex, selectedOptionIndex) }
        _quizState.value = current.copy(selectedAnswers = updatedAnswers)
    }

    fun submitQuiz() {
        examTimerJob?.cancel()
        val current = _quizState.value
        if (current.isSubmitted) return

        var score = 0
        val missedTopics = mutableListOf<String>()
        current.questions.forEachIndexed { index, q ->
            if (current.selectedAnswers[index] == q.correctIndex) {
                score++
            } else {
                missedTopics.add("Q${index + 1}")
            }
        }
        val total = current.questions.size
        val passed = total > 0 && score * 2 >= total
        val feedbackSummary = if (passed) {
            "Excellent work Boss! You scored $score out of $total in ${current.courseCode}. Solid Mech Eng grasp!"
        } else {
            "You scored $score out of $total in ${current.courseCode}. Check step-by-step explanations below for missed questions (${missedTopics.take(6).joinToString(", ")})."
        }

        _quizState.value = current.copy(isSubmitted = true, score = score, isTimerActive = false)
        vaultRepository.addExamResult(current.courseCode, current.topic, score, total, current.isExamMode)
        vaultRepository.logTimeline(
            topic = "${current.courseCode} ${if (current.isExamMode) "CBT Exam" else "Quiz"}",
            category = "Quiz",
            summary = "Scored $score/$total on ${current.topic}",
            struggleNote = if (!passed) "Needs review: ${missedTopics.take(8).joinToString(", ")}" else "",
            passedNote = if (passed) "Passed strongly ($score/$total)" else ""
        )

        speakIfUnmuted("Exam submitted, Boss! You scored $score over $total.")
        viewModelScope.launch {
            repository.addMessage(
                MessageSender.JARVIS,
                "📊 ${current.courseCode} Result: $score/$total\n$feedbackSummary",
                if (current.isExamMode) JarvisMode.EXAM else JarvisMode.STUDY
            )
        }
    }

    fun solveAttachedPastQuestion() {
        _activeMode.value = JarvisMode.STUDY
        sendUserMessage("Explain and solve this past examination question with OCR step-by-step, stating all laws/formulas and final units.")
    }

    fun saveMemoryProfile(
        userName: String,
        school: String,
        courses: String,
        friends: String,
        yesterdayNote: String,
        customMemory: String
    ) {
        viewModelScope.launch {
            repository.updateMemoryProfile(
                userName = userName,
                school = school,
                courses = courses,
                friends = friends,
                yesterdayNote = yesterdayNote,
                customMemory = customMemory
            ).onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun saveUserMemory(category: MemoryCategory, key: String, content: String) {
        runCatching {
            memoryManager.saveMemory(category, key, content, source = "user_manual")
        }.onFailure { _errorBanner.value = it.localizedMessage }
    }

    fun updateUserMemory(id: String, category: MemoryCategory, key: String, content: String) {
        val ok = memoryManager.updateMemory(id, category, key, content)
        if (!ok) {
            _errorBanner.value = "Failed to update memory. Check content and try again."
        }
    }

    fun deleteUserMemory(id: String) {
        memoryManager.deleteMemory(id)
    }

    fun clearAllUserMemories() {
        memoryManager.clearAllMemories()
    }

    fun resetUserMemoriesToDefault() {
        memoryManager.resetToDefaults()
    }

    fun setAutoMemoryEnabled(enabled: Boolean) {
        memoryManager.setAutoCollectionEnabled(enabled)
    }

    // --- UNIFIED CHAT & VOICE MESSAGE DISPATCHER ---
    fun sendUserMessage(rawInput: String, activity: Activity? = null) {
        vaultRepository.touchInteraction()
        val pendingImg = _pendingImage.value
        val normalized = JarvisSpeechManager.normalizeSpokenTranscript(rawInput)
        if (pendingImg == null && normalized.isNotBlank() &&
            (speechManager.isSpeaking.value && speechManager.isRecentTtsEcho(normalized))
        ) {
            return
        }
        val text = normalized.ifBlank {
            if (pendingImg != null) "What is this? Identify or solve it." else ""
        }
        if (text.isEmpty() && pendingImg == null) return

        val screenQuery = pendingImg == null && isScreenQuestionPrompt(text)
        val detectedMode = when {
            pendingImg != null -> if (isStudyPrompt(text)) JarvisMode.STUDY else JarvisMode.VISION
            screenQuery && isScreenSharing.value -> if (isStudyPrompt(text)) JarvisMode.STUDY else JarvisMode.VISION
            else -> detectMood(text)
        }
        _activeMode.value = detectedMode
        vaultRepository.logGeneralInteraction(
            category = "Mode",
            summary = "Inferred ${detectedMode.name} mode silently",
            appName = "Jarvis",
            targetName = detectedMode.name
        )

        val replyTarget = _replyingToMessage.value
        val displayUserText = buildString {
            if (replyTarget != null) {
                append("↪ Replying to \"${replyTarget.text.replace(Regex("\\s+"), " ").take(90)}\"\n")
            }
            when {
                pendingImg != null -> append("📷 [${pendingImg.label}] $text")
                screenQuery && isScreenSharing.value -> append("🖥️ [Live Screen] $text")
                else -> append(text)
            }
        }
        val effectiveAiPrompt = if (replyTarget != null) {
            "Context — user is specifically replying to this earlier message:\n\"${replyTarget.text.take(450)}\"\n\nUser reply: $text"
        } else {
            text
        }
        _replyingToMessage.value = null

        viewModelScope.launch {
            repository.addMessage(
                sender = MessageSender.USER,
                text = displayUserText,
                mode = detectedMode,
                hasImage = pendingImg != null || (screenQuery && isScreenSharing.value)
            ).onFailure { _errorBanner.value = it.localizedMessage }

            if (pendingImg != null) {
                if (JarvisResearchClassifier.isImageRefineRequest(text)) {
                    refineImageWithInstruction(text)
                    return@launch
                }
                _pendingImage.value = null
                if (pendingImg.isHandwrittenNote) {
                    snapHandwrittenNote(pendingImg.bitmap)
                } else {
                    saveBitmapToMemory("${pendingImg.label}: ${text.take(40)}", pendingImg.bitmap)
                    runVisionStream(pendingImg.bitmap, text, detectedMode, isScreenCapture = false)
                }
                return@launch
            }

            // -1. Silent Pending Contact Clarification ("Did you mean Imam?")
            pendingContactClarification?.let { (actionType, suggestedName) ->
                val l = text.lowercase().trim()
                pendingContactClarification = null
                if (l == "yes" || l == "yeah" || l == "yep" || l == "correct" || l.contains("yes")) {
                    val reply = executeClarifiedContactAction(actionType, suggestedName)
                    repository.addMessage(MessageSender.JARVIS, reply, JarvisMode.TASK)
                    speakIfUnmuted(reply)
                    return@launch
                } else if (l == "no" || l == "cancel") {
                    repository.addMessage(MessageSender.JARVIS, "Got it. Tell me the name.", JarvisMode.TASK)
                    return@launch
                }
            }

            // 0. Check Zero-Anger Provocation Dramatic Comedy Engine
            val provocationReply = JarvisPersonalityEngine.handleProvocation(text)
            if (provocationReply != null) {
                repository.addMessage(MessageSender.JARVIS, provocationReply, JarvisMode.JIST)
                speakIfUnmuted(provocationReply)
                return@launch
            }

            // 0b. LEARN V2 Voice / Chat Command & Setup Wizard (Study, Quiz, Test, Exam)
            val learnReply = learnCoordinator.tryHandleVoiceOrChatLearnCommand(text)
            if (learnReply != null) {
                repository.addMessage(MessageSender.JARVIS, learnReply, JarvisMode.STUDY)
                speakIfUnmuted(learnReply)
                return@launch
            }

            // 0b-2. Pending Plan / Autonomy Level 2 Confirmation via chat or voice ("yes", "confirm", "cancel")
            _pendingConfirmation.value?.let { pending ->
                val l = text.lowercase().trim()
                when {
                    l in setOf("yes", "yeah", "yep", "confirm", "proceed", "do it", "approve", "go ahead") -> {
                        approvePendingConfirmation()
                        return@launch
                    }
                    l in setOf("no", "cancel", "stop", "decline", "nevermind") -> {
                        dismissPendingConfirmation()
                        return@launch
                    }
                }
            }

            // 0c. Central Intelligence Orchestrator (NLU, Multi-Step Plans, Verified App/Media Control, Repeat, Failure Root Cause, Self-Diagnostics)
            var intelligenceAddendum = ""
            when (
                val orchestratorOutcome = intelligenceOrchestrator.processCommand(
                    rawInput = text,
                    autonomyLevel = settingsState.value.autonomyLevel,
                    hasActivePdfOrStudyTopic = pdfsState.value.isNotEmpty() || learnCoordinator.activeStudySession.value != null,
                    onOpenStudyWorkspace = {
                        learnCoordinator.openRoute(com.example.model.LearnRoute.STUDY)
                        "Opened Study workspace in Learn tab."
                    },
                    onRunFullDiagnosticsText = {
                        runDiagnostics()
                        val intelOnly = SelfDiagnosticEngine.buildIntelligenceChecks(
                            devicePort = phoneControlManager,
                            executionMonitor = executionMonitor,
                            learningEngine = adaptiveLearningEngine,
                            memoryManager = memoryManager,
                            speechManager = speechManager,
                            permissionManager = permissionManager,
                            autonomyLevel = settingsState.value.autonomyLevel,
                            autopilotEnabled = settingsState.value.autopilotEnabled,
                            isOnline = !settingsState.value.offlineModeForced && phoneControlManager.isNetworkConnected()
                        )
                        SelfDiagnosticEngine.formatConversationalReport(intelOnly)
                    }
                )
            ) {
                is OrchestratorOutcome.ExecutedReply -> {
                    vaultRepository.logGeneralInteraction(orchestratorOutcome.categoryTag, orchestratorOutcome.replyText.take(90), "System", text.take(40))
                    repository.addMessage(MessageSender.JARVIS, orchestratorOutcome.replyText, JarvisMode.TASK)
                    if (orchestratorOutcome.speakAloud) {
                        speakIfUnmuted(orchestratorOutcome.replyText)
                    }
                    return@launch
                }
                is OrchestratorOutcome.NeedsConfirmation -> {
                    _pendingConfirmation.value = orchestratorOutcome.pending
                    repository.addMessage(MessageSender.JARVIS, orchestratorOutcome.displayMessage, JarvisMode.TASK)
                    speakIfUnmuted(orchestratorOutcome.displayMessage)
                    return@launch
                }
                is OrchestratorOutcome.ClarifyFirst -> {
                    repository.addMessage(MessageSender.JARVIS, orchestratorOutcome.question, JarvisMode.NORMAL)
                    speakIfUnmuted(orchestratorOutcome.question)
                    return@launch
                }
                is OrchestratorOutcome.DelegateToReasoningAi -> {
                    intelligenceAddendum = orchestratorOutcome.reasoningContextAddendum
                }
            }

            // 0d. General Context Memory Pronoun Resolution ("play it", "open it again", "continue it", "call him back", "send it to him")
            resolvePronounContextCommand(text)?.let { pronounReply ->
                repository.addMessage(MessageSender.JARVIS, pronounReply, JarvisMode.TASK)
                speakIfUnmuted(pronounReply)
                return@launch
            }

            // 1. Check Multi-Task Chained Commands — execute silently, reply with ONE short result line
            val chainedParts = JarvisMultiTaskParser.splitCompoundCommands(text)
            if (chainedParts.size > 1) {
                val results = chainedParts.mapNotNull { part ->
                    val handled = tryHandleLocalCommand(part, activity)
                    if (handled != null && handled != JarvisTalkPolicy.SILENT_SENTINEL) {
                        handled
                    } else null
                }
                val aiSubParts = chainedParts.filter { sub ->
                    val l = sub.lowercase()
                    l.startsWith("check ") && !l.contains("notification") && !l.contains("email") && !l.contains("website")
                }
                val summaryLine = when {
                    results.isNotEmpty() -> results.joinToString(". ")
                    aiSubParts.isEmpty() -> "Done."
                    else -> "On it."
                }
                repository.addMessage(MessageSender.JARVIS, summaryLine, JarvisMode.TASK)
                speakIfUnmuted(summaryLine)
                vaultRepository.logGeneralInteraction("Multi-Task", summaryLine, "System", chainedParts.firstOrNull().orEmpty())
                if (aiSubParts.isNotEmpty()) {
                    runAiChatStream(aiSubParts.joinToString(" and "), JarvisMode.NORMAL)
                }
                return@launch
            }

            // 1b. Check PDF commands
            val pdfReply = tryHandlePdfCommand(text)
            if (pdfReply) return@launch

            // 2. Check Assignment PDF Maker & Semester Timetable Builder
            if (isAssignmentPdfRequest(text)) {
                generateAssignmentPdf(text)
                return@launch
            }
            if (isSemesterTimetableRequest(text)) {
                generateAndSaveSemesterTimetable(text)
                return@launch
            }

            // 2b. Check AI Image Refinement / AI Image Generation / Graphic Card Designer
            if (JarvisResearchClassifier.isImageRefineRequest(text)) {
                refineImageWithInstruction(text)
                return@launch
            }
            if (JarvisResearchClassifier.isGraphicCardRequest(text)) {
                val lower = text.lowercase()
                val cardType = when {
                    lower.contains("birthday") -> "Birthday Card"
                    lower.contains("greeting") -> "Greeting Card"
                    lower.contains("blueprint") || lower.contains("engineering") -> "Engineering Blueprint"
                    lower.contains("flash") -> "Study Flashcard"
                    lower.contains("quote") -> "Quote Card"
                    else -> "Design Card"
                }
                val cleanTitle = text.replace(
                    Regex("^(?:please\\s+|jarvis[,\\s]*)?(?:design|create|make|generate)\\s+(?:an?\\s+)?(?:birthday\\s+card|greeting\\s+card|engineering\\s+card|blueprint\\s+card|flashcard|flash\\s+card|quote\\s+card|invitation\\s+card|graphic\\s+card|business\\s+card|flyer|poster)\\s*(?:for|about|on)?\\s*", RegexOption.IGNORE_CASE),
                    ""
                ).trim().ifBlank { "MAU Yola $cardType" }
                createGraphicCard(cardType, cleanTitle.take(48), "J.A.R.V.I.S. Graphic Studio", "Crafted specially for Boss Elijah Limson • Gombe / MAU Yola.")
                return@launch
            }
            if (JarvisResearchClassifier.isImageGenRequest(text)) {
                generateAiImage(text)
                return@launch
            }

            // 3. Check local phone/app/music/video/call/control/task/shortcut commands
            val handledLocally = tryHandleLocalCommand(text, activity)
            if (handledLocally != null) {
                if (handledLocally == JarvisTalkPolicy.SILENT_SENTINEL) {
                    return@launch
                }
                vaultRepository.logGeneralInteraction("Task", handledLocally.take(90), "", text.take(40))
                repository.addMessage(MessageSender.JARVIS, handledLocally, JarvisMode.TASK)
                // If asking for silent contact clarification ("Did you mean ...?"), do NOT speak aloud
                if (!handledLocally.startsWith("Did you mean ")) {
                    speakIfUnmuted(handledLocally)
                }
                return@launch
            }

            // 4. Screen share vision / screen context
            val isScreenRelated = screenQuery || isExplicitScreenMention(text) || isScreenSharing.value
            if (isScreenRelated) {
                val screenBmp = if (isScreenSharing.value) JarvisScreenShareManager.captureScreenBitmap() else null
                val visibleText = JarvisAccessibilityService.activeInstance?.readVisibleScreenText().orEmpty()

                if (screenBmp != null) {
                    runVisionStream(screenBmp, text, detectedMode, isScreenCapture = true)
                    return@launch
                } else if (visibleText.isNotBlank()) {
                    val promptWithScreen = "LIVE SCREEN CONTENT (Read from user's screen):\n$visibleText\n\nUser Question/Request about screen: $text"
                    runAiChatStream(promptWithScreen, detectedMode)
                    return@launch
                } else if (isScreenSharing.value) {
                    val promptWithScreen = "Live Screen Sharing is active. The user asks: \"$text\". Analyze what is visible and explain step by step with patient teacher clarity."
                    runAiChatStream(promptWithScreen, detectedMode)
                    return@launch
                } else if (isExplicitScreenMention(text)) {
                    val guideMsg = "Boss, I am ready to read and analyze your screen! Tap 'Share My Screen With Jarvis' in the chat header or Learn tab so I can see every equation, diagram, WhatsApp chat, or PDF. In the meantime, tell me the question or topic and I will solve and explain it step-by-step right now!"
                    repository.addMessage(MessageSender.JARVIS, guideMsg, JarvisMode.TASK)
                    speakIfUnmuted(guideMsg)
                    return@launch
                }
            }

            // 4.5. Check Reliable Mathematical, Scientific & Engineering Computation Engine
            val mathResult = JarvisMathEngine.evaluateQuery(text)
            if (mathResult != null) {
                val sb = StringBuilder()
                sb.append("📊 **${mathResult.title}**\n")
                sb.append("Formula: `${mathResult.formulaUsed}`\n")
                sb.append("Inputs: ${mathResult.inputSummary}\n\n")
                sb.append("Step-by-Step Derivation & Analysis:\n")
                mathResult.stepByStepExplanation.forEach { sb.append("- $it\n") }
                sb.append("\nFinal Computed Result: **${mathResult.outputValue}**")

                val replyText = sb.toString()
                repository.addMessage(MessageSender.JARVIS, replyText, detectedMode)
                speakIfUnmuted(replyText)
                vaultRepository.logTimeline(topic = mathResult.title, category = "Academic Computation", summary = mathResult.outputValue)
                return@launch
            }

            // 5. Check Deep Online Research & Live Web Search (auto-checks/turns on Data if offline!)
            val isDeepResearch = JarvisResearchClassifier.needsOnlineResearch(text)
            if (isDeepResearch || isWebSearchOrUrlPrompt(text)) {
                runLiveWebSearch(text, isDeepResearch = isDeepResearch)
                return@launch
            }

            // 6. Standard Unlimited Super-Intelligence Gemini Brain + Timeline Memory
            runAiChatStream(effectiveAiPrompt, detectedMode, intelligenceAddendum)
        }
    }

    private suspend fun tryHandlePdfCommand(text: String): Boolean {
        val lower = text.lowercase()
        val hasPdfCue = lower.contains("pdf") || lower.contains("handout") || lower.contains("that file") ||
            (lower.contains("page ") && activePdfContextId != null)
        if (!hasPdfCue) return false

        // Reminder on a PDF: "take this pdf and remind me to study it later by 4pm"
        if (lower.contains("remind me") && (lower.contains("pdf") || lower.contains("this") || lower.contains("study"))) {
            val targetPdf = vaultRepository.findPdfByHint(text)
                ?: pdfsState.value.firstOrNull { it.id == activePdfContextId }
                ?: pdfsState.value.firstOrNull()
            if (targetPdf != null) {
                val (triggerMillis, label) = parseReminderTime(text)
                vaultRepository.setPdfReminder(targetPdf.id, triggerMillis, label)
                val msg = "Done, Boss! I set a reminder for \"${targetPdf.title}\" at $label. I'll alert you!"
                repository.addMessage(MessageSender.JARVIS, msg, JarvisMode.TASK)
                speakIfUnmuted(msg)
                return true
            }
        }

        // Summarize / Explain Page / Set Questions / Exam Questions from PDF
        if (lower.contains("summarize") || lower.contains("explain") || lower.contains("question") ||
            lower.contains("exam") || lower.contains("quiz") || lower.contains("read")
        ) {
            val targetPdf = pdfsState.value.firstOrNull { it.id == activePdfContextId }
                ?: vaultRepository.findPdfByHint(text)
            if (targetPdf != null) {
                askAboutPdf(targetPdf, text)
                return true
            }
        }
        return false
    }

    private fun isAssignmentPdfRequest(text: String): Boolean {
        val lower = text.lowercase()
        return (lower.contains("assignment") && (lower.contains("pdf") || lower.contains("write"))) ||
            lower.contains("make pdf") || lower.contains("create pdf") || lower.contains("generate pdf")
    }

    private fun generateAssignmentPdf(request: String) {
        viewModelScope.launch {
            _activeMode.value = JarvisMode.STUDY
            _isThinking.value = true
            _streamingReply.value = "Writing your assignment and generating A4 PDF document, Boss..."
            try {
                val profile = (profileState.value as? UiState.Success)?.data
                val bodyText = aiRepository.generateAssignmentText(request, profile)
                val cleanTitle = request
                    .replace(Regex("^(jarvis|please|write|make|create|assignment|for me|pdf|,)+", RegexOption.IGNORE_CASE), "")
                    .trim()
                    .ifBlank { "MEE 200L Assignment" }
                    .take(65)

                val generated = pdfManager.generatePdfFromText(
                    title = cleanTitle,
                    subtitle = "MAU Yola • Mechanical Engineering 200L • Prepared by J.A.R.V.I.S.",
                    bodyText = bodyText
                )
                val pdfItem = PdfVaultItem(
                    id = generated.id,
                    title = generated.title,
                    subject = "Assignment PDF",
                    filePath = generated.filePath,
                    summaryText = bodyText.take(400),
                    extractedContent = bodyText,
                    pageCount = generated.pageCount,
                    progressPercent = 100
                )
                vaultRepository.upsertPdf(pdfItem)
                activePdfContextId = pdfItem.id
                vaultRepository.logTimeline(
                    topic = pdfItem.title,
                    category = "Assignment PDF",
                    summary = "Wrote & built ${pdfItem.pageCount}-page assignment PDF"
                )
                _streamingReply.value = null
                _isThinking.value = false
                val msg = "✅ Complete ${pdfItem.pageCount}-page PDF Assignment created & saved in My PDFs as \"${pdfItem.title}\"!\n\nPreview:\n${bodyText.take(900)}..."
                repository.addMessage(MessageSender.JARVIS, msg, JarvisMode.STUDY)
                speakIfUnmuted("Assignment complete, Boss! I built the ${pdfItem.pageCount}-page PDF and saved it in My PDFs!")
            } catch (e: Exception) {
                _streamingReply.value = null
                _isThinking.value = false
                _errorBanner.value = "Failed to build assignment PDF: ${e.localizedMessage}"
            }
        }
    }

    private fun isSemesterTimetableRequest(text: String): Boolean {
        val lower = text.lowercase()
        return (lower.contains("create timetable") || lower.contains("build timetable") ||
            lower.contains("make timetable") || lower.contains("semester timetable")) &&
            (lower.contains("for me") || lower.contains("semester") || lower.contains("mech"))
    }

    fun generateAndSaveSemesterTimetable(request: String = "Create a complete 200L Mechanical Engineering semester timetable for MAU Yola") {
        viewModelScope.launch {
            _isThinking.value = true
            _streamingReply.value = "Building your MAU Yola 200L Mechanical Engineering timetable..."
            try {
                val profile = (profileState.value as? UiState.Success)?.data
                val rawJson = aiRepository.generateSemesterTimetableJson(request, profile)
                val startIdx = rawJson.indexOf('[')
                val endIdx = rawJson.lastIndexOf(']')
                if (startIdx < 0 || endIdx <= startIdx) {
                    throw IllegalStateException("Could not parse generated timetable format.")
                }
                val arr = JSONArray(rawJson.substring(startIdx, endIdx + 1))
                val addedSummary = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val course = obj.optString("courseCode").ifBlank { "MEE 20${i + 1}" }
                    val day = obj.optString("dayOfWeek").ifBlank { "Monday" }
                    val time = obj.optString("timeLabel").ifBlank { "8:00 AM" }
                    val venue = obj.optString("venue").ifBlank { "SEET Lecture Theatre" }
                    val lec = obj.optString("lecturer").ifBlank { "Engr. MAU" }
                    repository.addTimetableEntry(course, day, time, venue, lec)
                    addedSummary.add("• $course — $day $time @ $venue ($lec)")
                }
                vaultRepository.logTimeline(
                    topic = "Semester Timetable Built",
                    category = "Timetable",
                    summary = "Generated & saved ${addedSummary.size} Mechanical Engineering classes"
                )
                _streamingReply.value = null
                _isThinking.value = false
                val msg = "✅ Built and saved ${addedSummary.size} semester classes to your Timetable, Boss:\n${addedSummary.joinToString("\n")}"
                repository.addMessage(MessageSender.JARVIS, msg, JarvisMode.TASK)
                speakIfUnmuted("Your Mechanical Engineering semester timetable is ready and saved, Boss!")
            } catch (e: Exception) {
                _streamingReply.value = null
                _isThinking.value = false
                _errorBanner.value = "Timetable builder error: ${e.localizedMessage}"
            }
        }
    }

    private fun isWebSearchOrUrlPrompt(text: String): Boolean {
        val lower = text.lowercase()
        val hasUrl = Regex("https?://\\S+|www\\.\\S+").containsMatchIn(lower)
        if (hasUrl) return true
        val cues = listOf(
            "search ", "google ", "check mau", "exam timetable", "check my result",
            "latest news", "news for nigeria", "match score", "live score", "score yesterday",
            "man u", "fuel price", "petrol price", "price of", "weather", "find past questions",
            "find youtube", "youtube video", "summarize this link", "search online",
            "check online", "find online", "today's rate", "dollar rate"
        )
        return cues.any { lower.contains(it) }
    }

    private suspend fun runLiveWebSearch(userText: String, isDeepResearch: Boolean = false) {
        if (settingsState.value.offlineModeForced) {
            val offlineMsg = "Boss, Offline Mode is active right now, so I kept Mobile Data OFF. Say 'Go online' (or tap the Offline pill above) whenever you want me to search the internet for \"$userText\"."
            repository.addMessage(MessageSender.JARVIS, offlineMsg, JarvisMode.TASK)
            speakIfUnmuted(offlineMsg)
            return
        }

        _activeMode.value = JarvisMode.SEARCH
        _isThinking.value = true

        val (hasNet, wasAutoActivated) = ensureOnlineConnectionIfAllowed("Web Research")
        if (!hasNet) {
            _streamingReply.value = null
            _isThinking.value = false
            val offlineGuide = "I tried turning on Mobile Data to search \"$userText\" online, Boss, but internet isn't connected yet. Unlock WRITE_SECURE_SETTINGS via ADB once or tap Mobile Data ON, and I'll run the research!"
            repository.addMessage(MessageSender.JARVIS, offlineGuide, JarvisMode.TASK)
            speakIfUnmuted(offlineGuide)
            return
        }

        _streamingReply.value = if (isDeepResearch) {
            "Running deep multi-source internet research..."
        } else {
            "Searching live internet..."
        }

        try {
            val lower = userText.lowercase()
            val urlMatch = Regex("(https?://\\S+|www\\.\\S+)").find(userText)?.value
            val isAcademicQuery = JarvisResearchClassifier.needsStudyResearch(userText) ||
                listOf("physics", "thermodynamics", "mechanics", "engineering", "algorithm", "study", "paper", "journal", "equation", "formula", "theory", "science")
                    .any { lower.contains(it) }

            var pageTitle: String? = null
            var pageText = ""

            val researchBundle: ResearchBundle = if (lower.contains("weather")) {
                val weatherNow = webAgent.fetchGombeYolaWeather()
                _gombeYolaWeather.value = weatherNow
                vaultRepository.saveCachedWeather(weatherNow)
                val weatherResult = com.example.model.WebSearchResult(
                    title = "Open-Meteo Live Weather (Gombe & Yola)",
                    url = "https://open-meteo.com/",
                    snippet = weatherNow,
                    domain = "open-meteo.com",
                    authorityTier = "Official / Reference"
                )
                val baseBundle = webAgent.researchTopic(userText, isAcademicFocus = false)
                baseBundle.copy(
                    searchResults = listOf(weatherResult) + baseBundle.searchResults
                )
            } else if (urlMatch != null) {
                val directPage = webAgent.fetchWebpageDetails(urlMatch)
                pageTitle = directPage.title
                pageText = directPage.excerpt
                val baseBundle = webAgent.researchTopic(userText, isAcademicFocus = isAcademicQuery)
                baseBundle.copy(
                    fetchedSources = (listOf(directPage) + baseBundle.fetchedSources).distinctBy { it.url },
                    unavailableSources = if (!directPage.fetchSucceeded) {
                        (listOf("${directPage.url} (${directPage.failureReason})") + baseBundle.unavailableSources).distinct()
                    } else {
                        baseBundle.unavailableSources
                    }
                )
            } else {
                webAgent.researchTopic(userText, isAcademicFocus = isAcademicQuery)
            }

            val history = (messagesState.value as? UiState.Success)?.data.orEmpty()
            val relevantMemories = memoryManager.retrieveRelevantMemories(userText, maxItems = 5)
            val relevantMemoriesSummary = memoryManager.formatMemoriesForPrompt(relevantMemories)

            var latestReply = ""
            aiRepository.streamWebGroundedReply(
                query = userText,
                searchResults = researchBundle.searchResults,
                webpageTitle = pageTitle?.ifBlank { null },
                webpageText = pageText.ifBlank { null },
                memory = (profileState.value as? UiState.Success)?.data,
                voiceStyle = settingsState.value.voiceStyle,
                deepResearch = isDeepResearch || researchBundle.fetchedSources.any { it.fetchSucceeded },
                recentMessages = history,
                relevantMemoriesSummary = relevantMemoriesSummary,
                researchBundle = researchBundle,
                preferSupabaseBrain = true
            ).collect { partial ->
                latestReply = partial
                _streamingReply.value = partial
            }

            _streamingReply.value = null
            _isThinking.value = false
            if (latestReply.isNotBlank()) {
                memoryManager.extractAndSaveMemories(userText, latestReply)
                vaultRepository.logTimeline(
                    topic = if (isDeepResearch) "Deep Research: ${userText.take(55)}" else "Web Search: ${userText.take(60)}",
                    category = "Web Search",
                    summary = "Researched online across ${researchBundle.searchResults.size} ranked source(s)"
                )
                repository.addMessage(MessageSender.JARVIS, latestReply, JarvisMode.SEARCH)
                speakIfUnmuted(latestReply)
            }
            releaseTemporaryDataIfIdle(wasAutoActivated, "Online Research")
        } catch (e: Exception) {
            _streamingReply.value = null
            _isThinking.value = false
            releaseTemporaryDataIfIdle(wasAutoActivated, "Online Research")
            _errorBanner.value = "Internet research couldn't complete (check Mobile Data/Wi-Fi): ${e.localizedMessage}"
        }
    }

    private fun isExplicitScreenMention(text: String): Boolean {
        val lower = text.lowercase()
        return lower.contains("my screen") || lower.contains("on screen") ||
            lower.contains("this screen") || lower.contains("this page") ||
            lower.contains("wetin dey screen") || lower.contains("read screen") ||
            lower.contains("what is on my screen") || lower.contains("whats on my screen") ||
            lower.contains("what's on my screen") || lower.contains("see my screen")
    }

    private fun isScreenQuestionPrompt(text: String): Boolean {
        val lower = text.lowercase().trim()
        if (isExplicitScreenMention(lower)) return true
        // Never hijack academic theory questions ("What do you understand by Gauss's Law?")
        if (lower.contains("what do you understand by")) return false

        val explicitScreenCues = listOf(
            "understand here", "tell me what is here", "what is on my screen",
            "whats on my screen", "what do you see", "look at my screen"
        )
        if (explicitScreenCues.any { lower.contains(it) }) return true

        val shortDeicticCues = listOf(
            "what do you understand", "explain this", "solve this", "translate this",
            "summarize this", "what is this", "help me with this", "read this",
            "wetin be this", "break this down", "solve this question", "look at this", "what is here"
        )
        val wordCount = lower.split(Regex("\\s+")).filter { it.isNotBlank() }.size
        return isScreenSharing.value && wordCount <= 6 && shortDeicticCues.any { lower.contains(it) }
    }

    private suspend fun runAiChatStream(
        userText: String,
        mode: JarvisMode,
        intelligenceContextAddendum: String = ""
    ) {
        val baseMemory = (profileState.value as? UiState.Success)?.data
        val notes = (notesState.value as? UiState.Success)?.data.orEmpty()
        val notesSnippet = if (notes.isNotEmpty()) {
            " | Saved Notes: " + notes.take(5).joinToString("; ") { "${it.title} (${it.courseCode}): ${it.content.take(80)}" }
        } else ""
        val memory = baseMemory?.copy(customMemory = baseMemory.customMemory + notesSnippet)
        val tasks = (tasksState.value as? UiState.Success)?.data.orEmpty()
        val timetable = (timetableState.value as? UiState.Success)?.data.orEmpty()
        val history = (messagesState.value as? UiState.Success)?.data.orEmpty()

        val (dropJoke, jokeKey, jokePrompt) = evaluateDailyJokeRule(userText, mode, memory)

        // Instant Offline Brain path when offline or Offline Mode is forced (zero timeout/hang)
        if (settingsState.value.offlineModeForced || !phoneControlManager.isNetworkConnected()) {
            val offlineReply = JarvisOfflineBrain.buildReply(
                userText = userText,
                mode = mode,
                memory = memory,
                tasks = tasks,
                timetable = timetable,
                weatherSummary = _gombeYolaWeather.value,
                voiceStyle = settingsState.value.voiceStyle,
                batteryPercent = phoneControlManager.getBatteryPercent(),
                pdfs = pdfsState.value,
                relevantMemories = memoryManager.retrieveRelevantMemories(userText, maxItems = 5),
                recentMessages = history
            )
            repository.addMessage(MessageSender.JARVIS, offlineReply, mode)
            speakIfUnmuted(offlineReply)
            return
        }

        _isThinking.value = true
        _streamingReply.value = ""

        try {
            var latestReply = ""
            val generalSummary = vaultRepository.generalMemory.value.take(12).joinToString("\n") {
                "- [${it.category}] ${it.summary}${if (it.appName.isNotBlank()) " (${it.appName})" else ""}"
            }
            val relevantMemories = memoryManager.retrieveRelevantMemories(userText, maxItems = 6)
            val relevantMemoriesSummary = memoryManager.formatMemoriesForPrompt(relevantMemories)
            val earlierRecap = memoryManager.buildSummarizedConversationRecap(history)

            aiRepository.streamConversationalReply(
                userMessage = userText,
                mode = mode,
                memory = memory,
                tasks = tasks,
                timetable = timetable,
                recentMessages = history,
                shouldDropJoke = dropJoke,
                selectedJokePrompt = jokePrompt,
                voiceStyle = settingsState.value.voiceStyle,
                recentTimeline = timelineState.value,
                savedPdfs = pdfsState.value,
                generalMemorySummary = generalSummary,
                relevantMemoriesSummary = relevantMemoriesSummary,
                earlierConversationRecap = earlierRecap,
                intelligenceContextAddendum = intelligenceContextAddendum
            ).collect { partial ->
                latestReply = partial
                _streamingReply.value = partial
            }

            _streamingReply.value = null
            _isThinking.value = false

            if (latestReply.isNotBlank()) {
                if (dropJoke && jokeKey != null && memory != null) {
                    repository.recordJokeUsedToday(jokeKey, memory.jokesUsedToday, memory.lastJokeDate)
                }
                memoryManager.extractAndSaveMemories(userText, latestReply)
                vaultRepository.logGeneralInteraction(
                    category = if (mode == JarvisMode.STUDY) "Study Q&A" else "Chat Q&A",
                    summary = "Q: ${userText.take(50)} -> ${latestReply.take(55)}",
                    appName = "Chat",
                    targetName = userText.take(30)
                )
                if (mode == JarvisMode.STUDY || userText.length > 18) {
                    vaultRepository.logTimeline(
                        topic = userText.take(70),
                        category = if (mode == JarvisMode.STUDY) "Study Session" else "Chat",
                        summary = latestReply.take(160)
                    )
                }
                repository.addMessage(MessageSender.JARVIS, latestReply, mode)
                speakIfUnmuted(latestReply)
            } else {
                val fallback = generateIntelligentFallbackReply(userText, mode, memory, tasks, timetable)
                repository.addMessage(MessageSender.JARVIS, fallback, mode)
                speakIfUnmuted(fallback)
            }
        } catch (e: CancellationException) {
            _streamingReply.value = null
            _isThinking.value = false
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini AI stream encountered issue, replying with intelligent engine", e)
            _streamingReply.value = null
            _isThinking.value = false
            val fallback = generateIntelligentFallbackReply(userText, mode, memory, tasks, timetable)
            repository.addMessage(MessageSender.JARVIS, fallback, mode)
            speakIfUnmuted(fallback)
        }
    }

    private suspend fun runVisionStream(
        bitmap: Bitmap,
        prompt: String,
        mode: JarvisMode,
        isScreenCapture: Boolean = false
    ) {
        val memory = (profileState.value as? UiState.Success)?.data
        _isThinking.value = true
        _streamingReply.value = ""

        try {
            var latestReply = ""
            aiRepository.streamVisionAnalysis(
                bitmap = bitmap,
                userPrompt = prompt,
                mode = mode,
                memory = memory,
                isScreenCapture = isScreenCapture,
                voiceStyle = settingsState.value.voiceStyle
            ).collect { partial ->
                latestReply = partial
                _streamingReply.value = partial
            }
            _streamingReply.value = null
            _isThinking.value = false

            if (latestReply.isNotBlank()) {
                vaultRepository.logTimeline(
                    topic = if (isScreenCapture) "Live Screen Share Help" else "Vision Scan",
                    category = "Vision",
                    summary = prompt.take(90)
                )
                repository.addMessage(MessageSender.JARVIS, latestReply, mode)
                speakIfUnmuted(latestReply)
            } else {
                val fallback = generateIntelligentScreenFallback(prompt, isScreenCapture)
                repository.addMessage(MessageSender.JARVIS, fallback, mode)
                speakIfUnmuted(fallback)
            }
        } catch (e: CancellationException) {
            _streamingReply.value = null
            _isThinking.value = false
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Vision stream failed, falling back to screen analysis", e)
            _streamingReply.value = null
            _isThinking.value = false
            val fallback = generateIntelligentScreenFallback(prompt, isScreenCapture)
            repository.addMessage(MessageSender.JARVIS, fallback, mode)
            speakIfUnmuted(fallback)
        }
    }

    private fun generateIntelligentFallbackReply(
        userText: String,
        mode: JarvisMode,
        memory: UserProfileMemory?,
        tasks: List<TaskItem>,
        timetable: List<TimetableEntry>
    ): String = JarvisOfflineBrain.buildReply(
        userText = userText,
        mode = mode,
        memory = memory,
        tasks = tasks,
        timetable = timetable,
        weatherSummary = _gombeYolaWeather.value,
        voiceStyle = settingsState.value.voiceStyle,
        batteryPercent = phoneControlManager.getBatteryPercent(),
        pdfs = pdfsState.value,
        relevantMemories = memoryManager.retrieveRelevantMemories(userText, maxItems = 5),
        recentMessages = (messagesState.value as? UiState.Success)?.data.orEmpty()
    )

    private fun generateIntelligentScreenFallback(prompt: String, isScreenCapture: Boolean): String {
        val visibleText = JarvisAccessibilityService.activeInstance?.readVisibleScreenText().orEmpty()

        if (visibleText.isNotBlank()) {
            val lines = visibleText.lines().map { it.trim() }.filter { it.isNotBlank() }
            val preview = lines.take(6).joinToString("\n• ")
            return "Boss, here is what I observe directly on your screen:\n• $preview\n\n" +
                "Analysis:\n" +
                "- Subject / Header: ${lines.firstOrNull() ?: "Active display"}\n" +
                "- Content Summary: ${lines.take(3).joinToString("; ")}\n" +
                "Let me know if you would like me to solve this equation, draft a response, or explain this topic in detail."
        }

        return "Boss, I'm monitoring your screen! To capture high-resolution diagrams and equations, please ensure Screen Share is active by tapping 'SHARE' in the header. If there is a specific problem, past question, or document on screen, ask me and I will solve it step by step!"
    }

    private fun evaluateDailyJokeRule(
        userText: String,
        mode: JarvisMode,
        memory: UserProfileMemory?
    ): Triple<Boolean, String?, String?> {
        if (mode == JarvisMode.STUDY || mode == JarvisMode.BRIEFING) {
            return Triple(false, null, null)
        }
        val lower = userText.lowercase()
        if (lower.contains("girl") && (lower.contains("other") || lower.contains("another") || lower.contains("saw"))) {
            return Triple(true, "cutlass", "Excuse me, what was that? Let's keep my virtual relationship out of today's briefing, please.")
        }
        turnCounter++
        val hit = (turnCounter % 10 == 0) || Random.nextInt(10) == 0
        if (!hit) return Triple(false, null, null)

        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val usedToday = if (memory?.lastJokeDate == today) memory.jokesUsedToday else emptyList()
        val available = jokeBank.filterNot { it.first in usedToday }
        if (available.isEmpty()) return Triple(false, null, null)

        val chosen = available.random()
        return Triple(true, chosen.first, chosen.second)
    }

    private fun detectMood(text: String): JarvisMode {
        val lower = text.lowercase().trim()
        val isPureQuestion = JarvisOfflineBrain.isInformationalQuestion(lower) &&
            !JarvisOfflineBrain.isImperativeDeviceCommand(lower)
        return when {
            lower.contains("roast me") || lower.contains("roast") -> JarvisMode.ROAST
            lower.contains("hype me") || lower.contains("hype") -> JarvisMode.HYPE
            lower.contains("exam mode") -> JarvisMode.EXAM
            lower.contains("night review") || lower.contains("review my day") -> JarvisMode.NIGHT_REVIEW
            lower.contains("briefing") -> JarvisMode.BRIEFING
            isStudyPrompt(lower) -> JarvisMode.STUDY
            JarvisOfflineBrain.isGistOrCasualChat(lower, JarvisMode.NORMAL) ||
                lower.contains("waxup") || lower.contains("sup") || lower.contains("how far") ||
                lower.contains("my ghee") || lower.contains("buddy") || lower.contains("girl") -> JarvisMode.JIST
            !isPureQuestion && (
                lower.contains("brightness") || lower.contains("volume") || lower.contains("bluetooth") ||
                    lower.contains("flashlight") || lower.contains("torch") || lower.contains("wifi") ||
                    lower.contains("turn on") || lower.contains("turn off") || lower.contains("open ") ||
                    lower.contains("remind me") || lower.startsWith("add task")
                ) -> JarvisMode.TASK
            else -> JarvisMode.NORMAL
        }
    }

    private fun isStudyPrompt(text: String): Boolean {
        val lower = text.lowercase()
        val keywords = listOf(
            "explain", "solve", "assignment", "mee 201", "mee 202", "mee 203", "mth 201",
            "phy 202", "exam", "thermodynamics", "fluid mechanics", "bernoulli", "kirchhoff",
            "theorem", "integral", "equation", "calculus", "stress", "strain", "calculate",
            "teach me", "quiz me", "past question"
        )
        return keywords.any { lower.contains(it) }
    }

    private suspend fun tryHandleLocalCommand(text: String, activity: Activity?): String? {
        val lower = JarvisOfflineBrain.stripWakePrefix(text).lowercase().trim()
        // Never hijack informational/academic questions ("what is wifi", "calculate volume", "how does gps work", "sickle cell")
        // unless the user explicitly issued an imperative hardware/personal-inbox command.
        val isPureKnowledgeOrMathQuestion =
            (JarvisOfflineBrain.isInformationalQuestion(lower) && !JarvisOfflineBrain.isImperativeDeviceCommand(lower)) ||
                JarvisMathEngine.evaluateQuery(text) != null ||
                JarvisOfflineBrain.evaluateArithmeticExpression(text) != null

        // 0a. System Navigation & Deep In-App Accessibility Actions (works offline & hands-free)
        JarvisAutopilotEngine.isSystemNavigationCommand(lower)?.let { navAction ->
            return when (navAction) {
                "back" -> phoneControlManager.navigateBack()
                "home" -> phoneControlManager.navigateHome()
                "recents" -> phoneControlManager.openRecentApps()
                else -> null
            }
        }
        if (lower.startsWith("tap ") || lower.startsWith("click ")) {
            val targetLabel = text.replace(Regex("^(tap|click)\\s+(on\\s+)?", RegexOption.IGNORE_CASE), "").trim()
            if (targetLabel.isNotEmpty()) {
                return phoneControlManager.tapScreenElement(targetLabel)
            }
        }
        if (lower.startsWith("type ") && !lower.startsWith("type am ")) {
            val payload = text.substringAfter(" ", "").trim()
            if (payload.isNotEmpty()) {
                return phoneControlManager.typeIntoFocusedField(payload)
            }
        }
        if (lower.contains("scroll down")) {
            return phoneControlManager.scrollActiveWindow(forward = true)
        }
        if (lower.contains("scroll up")) {
            return phoneControlManager.scrollActiveWindow(forward = false)
        }

        // 0b. Online / Offline Mode & Autopilot Voice Commands
        if (lower == "go offline" || lower == "offline mode" || lower == "enable offline mode" || lower == "switch to offline") {
            toggleOfflineModeForced(true)
            return "Offline Mode activated, Boss! I turned off background internet dependency — system navigation, controls, calls, music, PDFs & study quizzes are 100% ready offline."
        }
        if (lower == "go online" || lower == "online mode" || lower == "disable offline mode" || lower == "switch to online") {
            toggleOfflineModeForced(false)
            return "Online Mode activated, Boss! Tell me what to search or research and I'll handle Mobile Data automatically."
        }
        if (lower == "autopilot on" || lower == "enable autopilot") {
            toggleAutopilot(true)
            return "24/7 Autopilot & System Consciousness is active, Boss!"
        }
        if (lower == "autopilot off" || lower == "disable autopilot") {
            toggleAutopilot(false)
            return "24/7 Autopilot paused, Boss."
        }
        if (lower.contains("autopilot status") || lower.contains("system consciousness") || lower.contains("phone consciousness")) {
            val sc = _systemConsciousness.value
            return "System Consciousness Report, Boss: Mode=${if (sc.offlineModeForced) "OFFLINE" else if (sc.isOnline) "ONLINE" else "IDLE"}, Foreground=${sc.activeForegroundApp}, Data=${if (sc.mobileDataOn) "ON" else "OFF"}, Wi-Fi=${if (sc.wifiOn) "ON" else "OFF"}, BT=${if (sc.bluetoothOn) "ON" else "OFF"}, Last Autopilot: ${sc.lastAutopilotAction}."
        }

        // 0c. Diagnostics Shortcut (only when explicitly requested, never "what is diagnostic testing")
        if (!isPureKnowledgeOrMathQuestion && (lower.contains("diagnostic") || lower.contains("system check") || lower.contains("test all"))) {
            runDiagnostics()
            val rep = _diagnosticReport.value
            return if (rep != null) {
                "Diagnostic finished: ${rep.passedCount}/${rep.totalCount} checks passed. Check the diagnostic report screen for details."
            } else "Diagnostic report opened, Boss."
        }

        // Bail early from device hardware toggles/shortcuts if user asked an informational question or math problem
        if (isPureKnowledgeOrMathQuestion) {
            // Still allow explicit personal inbox / time queries ("what are my notifications", "read my email")
            if (lower.contains("read my email") || lower.contains("check my email") || lower.contains("check email") ||
                lower.contains("my notification") || lower.contains("unread notification") ||
                lower.contains("wetin e talk") || lower.contains("what did he say") || lower.contains("what did she say")
            ) {
                // Allow fallthrough to section 11 below
            } else {
                return null
            }
        }

        // 0b. Upgrade 10 Smart Talk Standby Dismissal
        if (JarvisTalkPolicy.isStandbyDismissal(lower)) {
            speechManager.stopListening()
            return "Okay."
        }

        // 0c. Hands-Free Stop Command
        if (lower == "jarvis stop" || lower == "jarvis, stop" || lower.contains("thank you jarvis") ||
            (settingsState.value.handsFreeModeEnabled && (lower == "stop" || lower == "stop listening"))
        ) {
            vaultRepository.updateSettings { it.copy(handsFreeModeEnabled = false) }
            speechManager.stopListening()
            speechManager.stopSpeaking()
            return "Alright Boss, hands-free mode stopped. Anytime you need me, tap mic or call me!"
        }

        // 1. Voice switching
        if (lower.contains("voice") && lower.contains("female")) {
            setVoiceGender(VoiceGender.FEMALE, announce = false)
            return "Switched my voice to Female mode, Boss. How does that sound?"
        }
        if (lower.contains("voice") && lower.contains("male")) {
            setVoiceGender(VoiceGender.MALE, announce = false)
            return "Male voice is back online, Boss. Classic calm British Jarvis profile."
        }

        // 2. Music / Video / Favourites Control (Upgrade 10: Silent Media Actions)
        if (lower.contains("add this song to fav") || lower.contains("add this to my fav") ||
            lower.contains("save this song") || lower.contains("favourite this song")
        ) {
            val activeTrack = phoneControlManager.getCurrentMediaTrack()
            val (title, artist, src) = if (activeTrack != null) {
                activeTrack
            } else {
                val parsed = text.replace(Regex(".*(?:song|track|add)\\s+", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("to (?:my )?favou?rites?", RegexOption.IGNORE_CASE), "")
                    .trim()
                    .ifBlank { "Now Playing Track (${SimpleDateFormat("h:mma", Locale.US).format(Date())})" }
                Triple(parsed, "Active Player", "Music App")
            }
            vaultRepository.addFavourite(title, artist, src)
            vaultRepository.logTimeline("Favourited: $title", "Music", "Saved to My Favourites ($artist)")
            return "Added \"$title\" by $artist to your Favorites, Boss! Check My Favorites on the Dashboard."
        }
        if (JarvisTalkPolicy.isSilentTaskCommand(lower)) {
            when {
                lower.contains("next") -> phoneControlManager.controlMediaPlayback("next")
                lower.contains("previous") || lower.contains("return previous") -> phoneControlManager.controlMediaPlayback("previous")
                lower.contains("pause") -> phoneControlManager.controlMediaPlayback("pause")
                lower.contains("play") || lower.contains("resume") -> phoneControlManager.controlMediaPlayback("play")
                lower.contains("volume up") || lower.contains("increase volume") -> setVolume((_deviceControls.value.mediaVolumePercent + 15).coerceAtMost(100))
                lower.contains("volume down") || lower.contains("reduce volume") -> setVolume((_deviceControls.value.mediaVolumePercent - 15).coerceAtLeast(0))
            }
            return JarvisTalkPolicy.SILENT_SENTINEL
        }
        if (lower.matches(Regex("^(?:play|resume)\\s+(?:the\\s+)?(?:current|this|my)\\s+(?:song|track|music)$")) ||
            lower == "play music" || lower == "resume music" || lower == "resume playback"
        ) {
            phoneControlManager.controlMediaPlayback("play")
            return "Resuming playback, Boss."
        }
        if (lower.startsWith("play ") && !lower.contains("quiz") && !lower.contains("exam")) {
            val songName = text.substringAfter("play ", "").trim()
            if (songName.isNotEmpty()) {
                vaultRepository.logTimeline("Played Media: $songName", "Music", "Requested track search/play")
                vaultRepository.logGeneralInteraction("Music", "Played $songName", "Music", songName)
                return phoneControlManager.playSpecificSong(songName)
            }
        }

        // Deep App Control & Send / Reply (Upgrades 9 & 11)
        if (lower.contains("open gallery") || lower.contains("find photo") || lower.contains("open photos")) {
            return phoneControlManager.openGalleryApp()
        }
        if (lower.contains("open file") || lower.contains("find pdf") || lower.contains("open docs") || lower.contains("open files")) {
            return phoneControlManager.openFilesApp()
        }
        if (lower.contains("open music") || lower.contains("open spotify") || lower.contains("open player")) {
            return phoneControlManager.openMusicApp()
        }
        if (lower.startsWith("send ") && lower.contains("whatsapp")) {
            val recipient = text.replace(Regex(".*send\\s+", RegexOption.IGNORE_CASE), "").substringBefore(" on whatsapp", "").trim()
            val msgBody = text.replace(Regex(".*say\\s+", RegexOption.IGNORE_CASE), "").trim()
            val recent = buildRecentContactNames()
            val outcome = phoneControlManager.findContactOutcome(recipient, recent)
            val resolvedName = outcome.matchedName ?: recipient.ifBlank { "Contact" }
            vaultRepository.logGeneralInteraction("WhatsApp", "Messaged $resolvedName", "WhatsApp", resolvedName)
            return phoneControlManager.sendWhatsAppMessage(resolvedName, msgBody.ifBlank { text })
        }

        // 3. Read-Only Contact Lookup (Upgrade 9 & 10)
        val lookupName = JarvisIntentParser.parseContactLookupQuery(text)
        if (lookupName != null) {
            if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                return "Boss, please grant Contacts permission once in Permissions so I can look up $lookupName's number."
            }
            val found = phoneControlManager.findContactNumber(lookupName, buildRecentContactNames())
            return if (found != null) {
                vaultRepository.logGeneralInteraction("Contacts", "Looked up ${found.first}", "Contacts", found.first)
                "Found ${found.first}: ${found.second}. Call or message?"
            } else {
                "Couldn't find \"$lookupName\" in your contacts."
            }
        }

        // Phone Calls (Answer / Reject / Call Contact)
        if (lower.contains("pick this call") || lower.contains("pick call") || lower.contains("answer call") ||
            lower.contains("answer this call")
        ) {
            return phoneControlManager.answerOrRejectCall(accept = true)
        }
        if (lower.contains("reject call") || lower.contains("reject this call") || lower.contains("end call") ||
            lower.contains("cut the call")
        ) {
            return phoneControlManager.answerOrRejectCall(accept = false)
        }
        if (lower.startsWith("call ") && !lower.contains("me ")) {
            val contact = text.substringAfter("call ", "").trim()
            if (contact.isNotEmpty()) {
                val outcome = phoneControlManager.findContactOutcome(contact, buildRecentContactNames())
                val matched = outcome.matchedName
                if (outcome.isAmbiguous && !matched.isNullOrBlank()) {
                    pendingContactClarification = "call" to matched
                    return "Did you mean $matched?"
                }
                val finalTarget = matched ?: contact
                vaultRepository.logTimeline("Called $finalTarget", "Call", "Initiated contact call via Jarvis")
                vaultRepository.logGeneralInteraction("Call", "Called $finalTarget", "Phone", finalTarget)
                return phoneControlManager.callContactByName(finalTarget)
            }
        }

        // 4. Tease reaction
        if (lower.contains("girl") && (lower.contains("another") || lower.contains("other") || lower.contains("saw"))) {
            return "Hold on — I believe I'm a loyal AI, Boss! Let's focus on our mission instead."
        }

        // 5. Supabase Cloud Sync
        if (lower.contains("sync supabase") || lower.contains("backup cloud") || lower.contains("sync cloud")) {
            triggerSupabaseSync()
            return "Syncing all your memory, chats, PDFs, timeline, favorites & timetable to Supabase right away, Boss!"
        }

        // 6. Night Review on demand
        if (lower.contains("night review") || lower.contains("review my day") || lower.contains("evening review")) {
            triggerNightReview(speakAloud = false)
            return "Night review ready, Boss!"
        }

        // 7. Quiz & Learn Shortcuts (Mech Eng + All Courses)
        if (lower.contains("quiz me") || lower.contains("start quiz") || lower.contains("teach me")) {
            val course = resolveCourseFromText(lower)
            loadQuizForCourse(course, isExamMode = false)
            return "Teacher Mode activated for $course! Check the Learn tab to solve the quiz questions step by step."
        }
        if (lower.contains("exam mode")) {
            val course = resolveCourseFromText(lower)
            loadQuizForCourse(course, isExamMode = true)
            return "Timed Exam Mode activated for $course! Timer started. Good luck, Boss."
        }

        // 8. Hardware Controls (Brightness, Volume, Flashlight, Connectivity)
        if (lower.contains("brightness")) {
            val pctMatch = Regex("(\\d{1,3})\\s*%?").find(lower)
            val targetPct = when {
                pctMatch != null -> pctMatch.groupValues[1].toInt().coerceIn(5, 100)
                lower.contains("reduce") || lower.contains("down") || lower.contains("dim") -> 20
                lower.contains("increase") || lower.contains("up") || lower.contains("full") -> 90
                else -> 50
            }
            setBrightness(targetPct / 100f, activity)
            return "Brightness set to $targetPct%, Boss."
        }
        if (lower.contains("volume")) {
            val pctMatch = Regex("(\\d{1,3})\\s*%?").find(lower)
            val current = _deviceControls.value.mediaVolumePercent
            val target = when {
                pctMatch != null -> pctMatch.groupValues[1].toInt().coerceIn(0, 100)
                lower.contains("increase") || lower.contains("up") -> (current + 20).coerceAtMost(100)
                lower.contains("reduce") || lower.contains("down") -> (current - 20).coerceAtLeast(0)
                lower.contains("mute") -> 0
                else -> 70
            }
            setVolume(target)
            return "Volume is now at $target%, Boss."
        }
        if (lower.contains("flashlight") || lower.contains("torch")) {
            val turnOn = !lower.contains("off")
            if (_deviceControls.value.flashlightOn != turnOn) toggleFlashlight()
            return if (turnOn) "Flashlight is now ON, Boss." else "Flashlight turned OFF."
        }
        if (lower.contains("stop sharing") || lower.contains("stop screen share") || lower.contains("off screen share")) {
            if (isScreenSharing.value) {
                JarvisScreenShareManager.stopSharing(appContext)
                return "Screen share stopped immediately, Boss. Your screen is private now."
            }
            return "Screen share is already off, Boss."
        }
        if (lower.contains("wifi") || lower.contains("wi-fi")) {
            val turnOn = !lower.contains("off")
            _deviceControls.update { it.copy(wifiOn = turnOn) }
            return phoneControlManager.controlWifi(turnOn)
        }
        if (lower.contains("hotspot") || lower.contains("tether")) {
            val turnOn = !lower.contains("off")
            _deviceControls.update { it.copy(hotspotOn = turnOn) }
            return phoneControlManager.controlHotspot(turnOn)
        }
        if (lower.contains("eye protection") || lower.contains("night light") || lower.contains("eye dey pain")) {
            val turnOn = !lower.contains("off")
            _deviceControls.update { it.copy(eyeProtectionOn = turnOn) }
            return phoneControlManager.controlEyeProtection(turnOn)
        }
        if (lower.contains("data saver")) {
            val turnOn = !lower.contains("off")
            _deviceControls.update { it.copy(dataSaverOn = turnOn) }
            return phoneControlManager.controlDataSaver(turnOn)
        }
        if (lower.contains("silent") || lower.contains("vibrate") || lower.contains("normal mode")) {
            val mode = when {
                lower.contains("silent") -> "Silent"
                lower.contains("vibrate") -> "Vibrate"
                else -> "Normal"
            }
            _deviceControls.update { it.copy(ringerMode = mode, ringerLabel = mode) }
            return phoneControlManager.setRingerMode(mode)
        }
        if (lower.contains("dark mode")) {
            val turnOn = !lower.contains("off")
            _deviceControls.update { it.copy(darkModeOn = turnOn) }
            return phoneControlManager.controlDarkMode(turnOn)
        }
        if (lower.contains("do not disturb") || lower.contains("dnd")) {
            val turnOn = !lower.contains("off")
            _deviceControls.update { it.copy(doNotDisturbOn = turnOn) }
            return phoneControlManager.controlDoNotDisturb(turnOn)
        }
        if (lower.contains("airplane mode")) {
            val turnOn = !lower.contains("off")
            _deviceControls.update { it.copy(airplaneModeOn = turnOn) }
            return phoneControlManager.controlAirplaneMode(turnOn)
        }
        if (lower.contains("location") || lower.contains("gps")) {
            val turnOn = !lower.contains("off")
            _deviceControls.update { it.copy(locationOn = turnOn) }
            return phoneControlManager.controlLocation(turnOn)
        }
        if (lower.contains("nfc")) {
            val turnOn = !lower.contains("off")
            _deviceControls.update { it.copy(nfcOn = turnOn) }
            return phoneControlManager.controlNfc(turnOn)
        }
        if (lower.contains("battery saver")) {
            val turnOn = !lower.contains("off")
            _deviceControls.update { it.copy(batterySaverOn = turnOn) }
            return phoneControlManager.controlBatterySaver(turnOn)
        }
        if (Regex("\\b(on|off|turn on|turn off|enable|disable)\\s+(my\\s+)?(mobile\\s+)?data\\b").containsMatchIn(lower) ||
            lower.contains("mobile data on") || lower.contains("mobile data off")
        ) {
            val turnOn = !lower.contains("off") && !lower.contains("disable")
            _deviceControls.update { it.copy(mobileDataOn = turnOn) }
            return phoneControlManager.controlMobileData(turnOn)
        }
        if (lower.contains("bluetooth")) {
            if (lower.contains("off") || lower.contains("disable")) {
                _deviceControls.update { it.copy(bluetoothOn = false, bluetoothScanning = false) }
                return phoneControlManager.setBluetoothEnabled(false)
            }
            if (lower.contains("scan")) {
                toggleBluetoothAndScan(scanNow = true)
                delay(2000L)
                val found = _deviceControls.value.discoveredDevices
                return if (found.isNotEmpty()) {
                    "Bluetooth is ON and scan is complete! Found ${found.size} devices: ${found.joinToString(", ") { it.name }}."
                } else {
                    "Bluetooth scan complete, Boss."
                }
            }
            _deviceControls.update { it.copy(bluetoothOn = true) }
            return phoneControlManager.setBluetoothEnabled(true)
        }
        if (lower.startsWith("connect") || lower.contains("connect bluetooth") || lower.contains("connect to")) {
            val matched = _deviceControls.value.discoveredDevices.firstOrNull { lower.contains(it.name.lowercase()) }
            val devName = matched?.name ?: "Bluetooth Device"
            connectBluetoothDevice(devName)
            return "Connected to $devName right away, Boss!"
        }

        // 8b. Open WhatsApp / Contact Message with fuzzy Nigerian name matching + silent clarification
        val openMsgMatch = Regex("^(?:jarvis[,\\s]*)?open\\s+(.+?)\\s+(?:message|messages|chat|whatsapp)$", RegexOption.IGNORE_CASE).find(text.trim())
        if (openMsgMatch != null) {
            val rawName = openMsgMatch.groupValues[1].trim()
            val recentNames = buildRecentContactNames()
            val outcome = phoneControlManager.findContactOutcome(rawName, recentNames)
            val matched = outcome.matchedName
            return when {
                outcome.isAmbiguous && !matched.isNullOrBlank() -> {
                    pendingContactClarification = "whatsapp" to matched
                    "Did you mean $matched?"
                }
                !matched.isNullOrBlank() -> {
                    vaultRepository.logGeneralInteraction("WhatsApp", "Opened $matched chat", "WhatsApp", matched)
                    phoneControlManager.sendWhatsAppMessage(matched, "")
                    "Got it. Opening $matched's chat."
                }
                else -> "Couldn't find \"$rawName\" in contacts or recent chats."
            }
        }

        // 9. Open External Apps (Gallery, WhatsApp, YouTube, Camera, Spotify, TikTok, ANY installed app)
        if (lower.startsWith("open ") || lower.contains("open my gallery") || lower.contains("open gallery") ||
            lower.contains("open whatsapp") || lower.contains("open youtube") || lower.contains("open camera") ||
            lower.contains("open spotify") || lower.contains("open tiktok")
        ) {
            val appTarget = text
                .replace(Regex("^(jarvis[,\\s]*)?open\\s+(my\\s+)?", RegexOption.IGNORE_CASE), "")
                .trim()
                .ifBlank { "App" }
            vaultRepository.logGeneralInteraction("App", "Opened $appTarget", appTarget, appTarget)
            val result = phoneControlManager.openExternalApp(appTarget)
            _deviceControls.update { it.copy(activeActionBanner = result) }
            return result
        }

        // 10. Morning briefing on demand
        if (lower.contains("morning briefing") || lower.contains("brief me")) {
            triggerMorningBriefing(speakAloud = false, isUnlockGreeting = false)
            return _briefingText.value ?: "Morning briefing ready, Boss!"
        }

        // 11. Email & General Notification / WhatsApp flow
        val notifications = (notificationsState.value as? UiState.Success)?.data.orEmpty()
        if (lower.contains("read my email") || lower.contains("check email") || lower.contains("check my email") ||
            lower.contains("newest email") || lower.contains("new email") || lower.contains("any email")
        ) {
            val capturedEmails = JarvisNotificationListenerService.getLatestEmails(5)
            if (capturedEmails.isNotEmpty()) {
                val summary = capturedEmails.joinToString("\n") { "• [${it.appName}] ${it.senderOrTitle}: ${it.body.take(160)}" }
                return "Wait... Hold on! Here are your newest emails, Boss:\n$summary"
            }
            val repoEmails = notifications.filter {
                it.appName.contains("gmail", true) || it.appName.contains("outlook", true) || it.appName.contains("mail", true)
            }
            if (repoEmails.isNotEmpty()) {
                val summary = repoEmails.take(4).joinToString("\n") { "• [${it.appName}] ${it.senderName}: ${it.body.take(160)}" }
                return "Here are your recent emails, Boss:\n$summary"
            }
            phoneControlManager.openExternalApp("gmail")
            return "No new Gmail/email notification captured in shade yet, Boss — I opened Gmail for you so you see your full inbox (enable Notification Access in Permissions for automatic live email reading!)."
        }
        if (lower.contains("notification") || lower.contains("unread") || lower.contains("newest alert")) {
            val liveNotifs = JarvisNotificationListenerService.getLatestNotifications(5)
            val unread = notifications.filter { it.unread }
            if (liveNotifs.isNotEmpty()) {
                val list = liveNotifs.joinToString("\n") { "• [${it.appName}] ${it.senderOrTitle}: ${it.body.take(110)}" }
                return "Here are the newest notifications on your phone right now, Boss:\n$list"
            }
            if (unread.isEmpty()) return "No unread notifications right now, Boss. Everything is clear!"
            val first = unread.firstOrNull { it.appName.equals("WhatsApp", true) } ?: unread.first()
            activeFocusedNotifId = first.id
            return "You have a ${first.appName} message from ${first.senderName}: ${first.body.take(120)}"
        }
        if (lower.contains("wetin e talk") || lower.contains("what did he say") || lower.contains("what did she say") || lower.contains("read the message")) {
            val target = notifications.firstOrNull { it.id == activeFocusedNotifId }
                ?: notifications.firstOrNull { it.unread && it.appName.equals("WhatsApp", true) }
                ?: notifications.firstOrNull { it.unread }
            if (target != null) {
                activeFocusedNotifId = target.id
                return "They wrote: '${target.body}'. Would you like me to draft a reply for ${target.senderName}?"
            }
            return "No message selected right now, Boss."
        }
        if (lower.startsWith("type am ") || lower.startsWith("reply ") || lower.startsWith("draft ")) {
            val draftBody = text.replace(Regex("^(type am|reply|draft)\\s+", RegexOption.IGNORE_CASE), "").trim()
            val target = notifications.firstOrNull { it.id == activeFocusedNotifId }
                ?: notifications.firstOrNull { it.unread && it.appName.equals("WhatsApp", true) }
                ?: notifications.firstOrNull()
            if (target != null && draftBody.isNotEmpty()) {
                activeFocusedNotifId = target.id
                _draftReply.value = DraftReplyState(target.id, target.senderName, draftBody)
                return "Drafted your reply for ${target.senderName}: \"$draftBody\". Say 'Send it' whenever you're ready!"
            }
        }
        if (lower == "send am" || lower.startsWith("send am") || lower == "send it") {
            val draft = _draftReply.value
            if (draft != null && draft.draftText.isNotBlank()) {
                repository.markNotificationReplied(draft.notificationId, draft.draftText)
                _draftReply.value = null
                val remaining = notifications.filter {
                    it.unread && it.id != draft.notificationId && it.appName.equals("WhatsApp", true)
                }
                return if (remaining.isNotEmpty()) {
                    "Sent! You still have ${remaining.size} unread messages from ${remaining.joinToString(" and ") { it.senderName }}."
                } else {
                    "Sent to ${draft.senderName}, Boss! Inbox is clear."
                }
            }
        }

        // 12. Save Task / Reminder
        if (lower.contains("remind me to ") || lower.startsWith("add task ") || lower.contains("add task ")) {
            val taskText = text
                .replace(Regex(".*remind me to\\s+", RegexOption.IGNORE_CASE), "")
                .replace(Regex(".*add task\\s+", RegexOption.IGNORE_CASE), "")
                .trim()
            if (taskText.isNotEmpty()) {
                repository.addTask(taskText, "Today")
                vaultRepository.logTimeline("Task Added: $taskText", "Task", "Saved to Tasks & Supabase")
                return "Saved to your tasks, Boss: \"$taskText\". I won't let you forget!"
            }
        }

        // 13. Quick Timetable Entry e.g. "MEE 201 Monday 8am SEET Dr Bello"
        val timetableRegex = Regex(
            "^([A-Za-z]{2,4}\\s?\\d{3})\\s+(Monday|Tuesday|Wednesday|Thursday|Friday|Saturday)\\s+([0-9:]+\\s?(?:am|pm|AM|PM)?)\\s+([^,]+)(?:,\\s*(.+))?$",
            RegexOption.IGNORE_CASE
        )
        val ttMatch = timetableRegex.find(text.trim())
        if (ttMatch != null) {
            val course = ttMatch.groupValues[1].uppercase()
            val day = ttMatch.groupValues[2].replaceFirstChar { it.uppercase() }
            val time = ttMatch.groupValues[3].uppercase()
            val venue = ttMatch.groupValues[4].trim()
            val lecturer = ttMatch.groupValues.getOrNull(5)?.trim().orEmpty()
            repository.addTimetableEntry(course, day, time, venue, lecturer)
            return "Done! Added $course ($day $time at $venue) to your timetable, Boss."
        }

        // Upgrades 15, 16C, 17, 19: Mock Exam, Money Tracker, Creator Studio, Health
        if (lower.contains("mock exam") || lower.contains("set mock exam")) {
            val course = resolveCourseFromText(lower)
            val qCount = JarvisIntentParser.parseCbtQuestionCount(lower)
            loadQuizForCourse(course, isExamMode = true, questionCount = qCount)
            return "CBT Mock Exam loaded for $course ($qCount questions). Check Learn tab to start exam, Boss!"
        }
        if (lower.contains("weather") && (lower.contains("offline") || lower.contains("advice") || lower.contains("today"))) {
            val todayName = SimpleDateFormat("EEEE", Locale.US).format(Date())
            val timetable = (timetableState.value as? UiState.Success)?.data.orEmpty()
            return JarvisWeatherAdvisor.buildAdvice(_gombeYolaWeather.value, timetable, todayName)
        }
        val parsedExpense = JarvisMoneyParser.parseTransaction(text, "Manual")
        if (parsedExpense != null && (lower.contains("spend") || lower.contains("spent") || lower.contains("expense") || lower.contains("opay") || lower.contains("naira"))) {
            vaultRepository.addExpenseItem(parsedExpense)
            vaultRepository.logTimeline("Expense: ₦${parsedExpense.amount.toInt()} (${parsedExpense.category})", "Money", parsedExpense.title)
            val totalMonth = JarvisMoneyParser.calculateMonthlySpent(expensesState.value)
            val budget = settingsState.value.monthlyBudgetNaira
            return "Recorded ₦${parsedExpense.amount.toInt()} for ${parsedExpense.category}, Boss! Monthly total: ₦${totalMonth.toInt()} / ₦${budget.toInt()}."
        }
        if (lower.contains("make slides") || lower.contains("presentation slides")) {
            val title = text.replace(Regex("^(jarvis[,\\s]*)?(make slides for|presentation slides for|make slides|presentation)\\s*", RegexOption.IGNORE_CASE), "").trim()
                .ifBlank { "Mechanical Engineering Presentation" }
            createSlidesDeck(title)
            return JarvisTalkPolicy.SILENT_SENTINEL
        }
        if (lower.contains("make poster")) {
            val title = text.replace(Regex("^(jarvis[,\\s]*)?(make poster for|make poster)\\s*", RegexOption.IGNORE_CASE), "").trim()
                .ifBlank { "MAU Engineering Event" }
            createPosterImage(title, "Modibbo Adama University, Yola", "Designed by J.A.R.V.I.S. Creator Studio")
            return "✅ Rendered 1080x1350 PNG Poster \"$title\" in Dashboard > Studio, Boss!"
        }
        // Upgrades 21, 24, 25, 27: SOS, Voice Reader, Torch/Connect, File Share, Download, Portal, App Update
        if (!lower.contains("sickle") && Regex("\\b(?:i\\s+no\\s+well|not\\s+feeling\\s+well|i\\s+am\\s+sick|i'm\\s+sick|feeling\\s+sick|sick|headache)\\b").containsMatchIn(lower)) {
            return "Boss, what symptoms are you feeling? Would you like me to send an SOS alert to your emergency contact, find the nearest pharmacy in Yola, or set a medication reminder?"
        }
        if (lower == "sos" || lower.contains("send sos") || lower.contains("emergency help")) {
            triggerSosAlert()
            return "SOS emergency alert initiated for ${emergencyProfileState.value.emergencyContacts}, Boss!"
        }
        if (lower.contains("read my note") || lower.contains("read note")) {
            val notes = (notesState.value as? UiState.Success)?.data.orEmpty()
            val firstNote = notes.firstOrNull() ?: return "Boss, you don't have any saved notes yet. Add a note inside Memory first!"
            readNoteAloud(firstNote)
            return "Reading your note aloud in Podcast mode: \"${firstNote.title}\"..."
        }
        if (lower.contains("read my pdf") || lower.contains("read pdf aloud") || lower.contains("podcast")) {
            val pdf = pdfsState.value.firstOrNull() ?: return "Upload or create a PDF first, Boss!"
            readPdfAloud(pdf)
            return "Reading \"${pdf.title}\" aloud in Podcast mode, Boss!"
        }
        if ((lower.contains("on light") || lower.contains("off light")) && !lower.contains("bluetooth")) {
            val turnOn = !lower.contains("off")
            if (_deviceControls.value.flashlightOn != turnOn) toggleFlashlight()
            return if (turnOn) "Flashlight turned ON, Boss!" else "Flashlight turned OFF, Boss."
        }
        if (lower.contains("connect to this device") || lower.contains("connect bluetooth")) {
            toggleBluetoothAndScan(scanNow = true)
            return "Scanning and connecting nearby Bluetooth speakers, earpieces & accessories, Boss..."
        }
        if (lower.startsWith("send ") && (lower.contains("file") || lower.contains("document") || lower.contains("pdf"))) {
            val targetPkg = JarvisIntentParser.parseShareTargetChannel(lower)
            val latestPdf = pdfsState.value.firstOrNull()
            return if (latestPdf != null && latestPdf.filePath.isNotBlank()) {
                phoneControlManager.shareFileViaApp(latestPdf.filePath, "application/pdf", targetPkg)
            } else {
                "Which app should I share through, Boss? Pick WhatsApp, Xender, Bluetooth or any app from Dashboard > My PDFs / Studio Share."
            }
        }
        if (lower.contains("download app") || lower.startsWith("install ") ||
            (lower.startsWith("download ") && lower.contains("play store"))
        ) {
            val appQuery = text
                .replace(Regex("^(jarvis[,\\s]*)?(download|install)\\s*(app)?\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("from play ?store", RegexOption.IGNORE_CASE), "")
                .trim()
            return phoneControlManager.searchPlayStoreApp(appQuery)
        }
        if (lower.startsWith("download ") || lower.startsWith("search and download")) {
            val query = text.replace(Regex("^(jarvis[,\\s]*)?(search and download|download)\\s+", RegexOption.IGNORE_CASE), "").trim()
            if (query.startsWith("http://") || query.startsWith("https://")) {
                return phoneControlManager.downloadFileFromUrl(query)
            }
            val url = "https://www.google.com/search?q=" + java.net.URLEncoder.encode(query, "UTF-8")
            phoneControlManager.openUrlInBrowser(url)
            return "Opened download search for \"$query\" — tap any direct link or paste its URL with 'download https://...', Boss!"
        }
        if (lower.contains("mau portal") || lower.contains("student portal") || lower.contains("open portal")) {
            openWebPortal("https://mau.edu.ng/")
            return "Opened MAU Portal inside Jarvis Browser with your AES-GCM Encrypted Vault ready!"
        }
        if (lower.contains("update this app") || lower.contains("update app") || lower.startsWith("update ")) {
            val appQuery = text.replace(Regex("^(jarvis[,\\s]*)?update\\s*(app)?\\s*", RegexOption.IGNORE_CASE), "").trim()
            return phoneControlManager.checkAppUpdate(appQuery)
        }
        if (lower.startsWith("check website") || lower.startsWith("enter website")) {
            val site = text.replace(Regex("^(jarvis[,\\s]*)?(check website|enter website)\\s+", RegexOption.IGNORE_CASE), "").trim()
            openWebPortal(site)
            return "Opening website \"$site\" inside Jarvis Portal Browser, Boss!"
        }
        if (lower.contains("lock screen") || lower.contains("lock my phone")) {
            return phoneControlManager.lockDeviceScreen()
        }
        if (lower.contains("screenshot") || lower.contains("take a screenshot")) {
            return phoneControlManager.takeDeviceScreenshot()
        }
        if (lower.contains("quick settings")) {
            return phoneControlManager.openQuickSettingsPanel()
        }
        if (lower.contains("open notification") || lower.contains("show notification")) {
            return phoneControlManager.openNotificationsPanel()
        }
        if (lower.contains("screen timeout")) {
            val mins = Regex("(\\d+)\\s*min").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            val secs = Regex("(\\d+)\\s*sec").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            val targetSecs = (mins ?: 0) * 60 + (secs ?: if (mins == null) 60 else 0)
            return phoneControlManager.setScreenTimeoutSeconds(targetSecs)
        }
        if (lower.startsWith("set timer") || lower.contains("timer for")) {
            val mins = Regex("(\\d+)\\s*min").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            val secs = Regex("(\\d+)\\s*sec").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            val total = (mins ?: 0) * 60 + (secs ?: if (mins == null) 60 else 0)
            return phoneControlManager.setTimer(total, "JARVIS Timer")
        }
        if (lower.startsWith("set alarm") || lower.contains("wake me at")) {
            val (hr, min) = JarvisWatcherClassifier.extractTime24h(lower)
            return if (hr != null) {
                phoneControlManager.setAlarm(hr, min ?: 0, "JARVIS Alarm")
            } else {
                "Tell me the time for the alarm, Boss (e.g. 'set alarm for 6:30 AM')."
            }
        }

        // Note: Final Year Project Ideas, Chapters 1-5 & SIWES Logbook intentionally fall through to Gemini Super-Intelligence Brain!
        return null
    }

    private fun buildRecentContactNames(): List<String> {
        val memContacts = vaultRepository.generalMemory.value
            .filter { it.category in setOf("Call", "WhatsApp", "Contacts") && it.targetName.isNotBlank() }
            .map { it.targetName }
        val notifContacts = (notificationsState.value as? UiState.Success)?.data
            ?.mapNotNull { it.senderName.takeIf { s -> s.isNotBlank() } }
            .orEmpty()
        return (memContacts + notifContacts).distinct().take(20)
    }

    private fun executeClarifiedContactAction(actionType: String, targetName: String): String {
        vaultRepository.logGeneralInteraction(
            category = if (actionType == "call") "Call" else "WhatsApp",
            summary = "${if (actionType == "call") "Called" else "Opened"} $targetName",
            appName = if (actionType == "call") "Phone" else "WhatsApp",
            targetName = targetName
        )
        return if (actionType == "call") {
            phoneControlManager.callContactByName(targetName)
        } else {
            phoneControlManager.sendWhatsAppMessage(targetName, "")
            "Got it. Opening $targetName's chat."
        }
    }

    private fun resolvePronounContextCommand(rawText: String): String? {
        val lower = rawText.lowercase().trim()
        val history = vaultRepository.generalMemory.value
        val hasPronoun = lower == "play it" || lower == "open it" || lower == "open it again" ||
            lower == "continue it" || lower == "call him back" || lower == "call her back" ||
            lower == "send it to him" || lower == "send it to her"
        if (!hasPronoun) return null
        if (lower == "open it" || lower == "open it again") {
            val openedNotif = JarvisNotificationListenerService.tryOpenLatestNotification(null)
            if (openedNotif != null) {
                return "Opened ${openedNotif.appName} notification from ${openedNotif.senderOrTitle}."
            }
        }
        if (history.isEmpty()) return "Nothing recent in memory yet. Tell me what to open or play."

        return when {
            lower == "play it" -> {
                val song = history.firstOrNull { it.category == "Music" }?.targetName
                if (!song.isNullOrBlank()) {
                    phoneControlManager.playSpecificSong(song)
                } else {
                    phoneControlManager.controlMediaPlayback("play")
                    "On it. Playing media."
                }
            }
            lower == "open it" || lower == "open it again" -> {
                val app = history.firstOrNull { it.appName.isNotBlank() }
                if (app != null && app.appName != "Learn" && app.appName != "Chat" && app.appName != "Jarvis") {
                    phoneControlManager.openExternalApp(app.appName)
                } else if (learnHistoryState.value.isNotEmpty() || studySessionsState.value.isNotEmpty()) {
                    learnCoordinator.openRoute(com.example.model.LearnRoute.STUDY)
                    "Done. Reopened Study."
                } else "Tell me which app or notification you want to open, Boss."
            }
            lower == "continue it" -> {
                val lastStudy = studySessionsState.value.firstOrNull()
                if (lastStudy != null) {
                    learnCoordinator.selectStudySession(lastStudy.id)
                    "Got it. Continuing ${lastStudy.title}."
                } else {
                    val lastItem = history.first()
                    if (lastItem.appName.isNotBlank()) phoneControlManager.openExternalApp(lastItem.appName)
                    else "On it."
                }
            }
            lower == "call him back" || lower == "call her back" -> {
                val lastPerson = history.firstOrNull { it.category == "Call" || it.category == "WhatsApp" }?.targetName
                if (!lastPerson.isNullOrBlank()) phoneControlManager.callContactByName(lastPerson)
                else "Who should I call?"
            }
            lower == "send it to him" || lower == "send it to her" -> {
                val lastContact = history.firstOrNull { it.category == "WhatsApp" || it.category == "Call" }?.targetName
                val lastAsset = history.firstOrNull { it.category.contains("PDF", true) || it.category == "Study" }?.targetName
                if (!lastContact.isNullOrBlank()) {
                    phoneControlManager.sendWhatsAppMessage(lastContact, lastAsset ?: "Sending this from Jarvis")
                    "Sent to $lastContact."
                } else "Who should I send it to?"
            }
            else -> null
        }
    }

    private fun resolveCourseFromText(lower: String): String = when {
        lower.contains("mee 202") || lower.contains("fluid") -> "MEE 202"
        lower.contains("mee 203") || lower.contains("strength") -> "MEE 203"
        lower.contains("mee 201") || lower.contains("thermo") -> "MEE 201"
        lower.contains("mth") || lower.contains("math") || lower.contains("calc") -> "MTH"
        lower.contains("phy") -> "PHY 202"
        lower.contains("chm") || lower.contains("chem") -> "CHM"
        lower.contains("bio") -> "BIO"
        lower.contains("gst") -> "GST"
        else -> "GENERAL"
    }

    private fun speakIfUnmuted(text: String) {
        if (!_isMuted.value) {
            speechManager.speak(text)
        }
    }

    override fun onCleared() {
        super.onCleared()
        networkCallback?.let { cb ->
            runCatching {
                val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(cb)
            }
        }
        JarvisCommandBus.isUiActive = false
        examTimerJob?.cancel()
        speechManager.release()
    }
}
