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
import com.example.hardware.JarvisWorkScheduler
import com.example.hardware.PermissionAuditEntry
import com.example.hardware.PhoneControlManager
import com.example.intelligence.AcademicAssignmentRecord
import com.example.intelligence.AdaptiveLearningEngine
import com.example.intelligence.AmbientAlert
import com.example.intelligence.AmbientAwarenessEngine
import com.example.intelligence.AmbientDeviceSnapshot
import com.example.viewmodel.ContactEntryCandidate
import com.example.intelligence.ContextAndNluEngine
import com.example.intelligence.DeviceCoordinates
import com.example.intelligence.LocationReminderItem
import com.example.intelligence.NavigationLocationEngine
import com.example.intelligence.PendingResolutionResult
import com.example.intelligence.SavedLocationPlace
import com.example.intelligence.SavedPlaceCategory
import com.example.intelligence.ScheduleAndCalendarEngine
import com.example.intelligence.ScheduleReminderAlert
import com.example.intelligence.AgentTaskLifecycleState
import com.example.intelligence.AudioAnalysisResult
import com.example.intelligence.AudioIntelligenceEngine
import com.example.intelligence.AutonomousDecisionEngine
import com.example.intelligence.AutonomyLevel
import com.example.intelligence.AutopilotProposal
import com.example.intelligence.BrainHealthStatus
import com.example.intelligence.BrainId
import com.example.intelligence.CognitiveLoopCoordinator
import com.example.intelligence.CognitiveTraceRecord
import com.example.intelligence.CommunicationIntelligenceEngine
import com.example.intelligence.CommunicationThreadSummary
import com.example.intelligence.CompanionDeviceBridgeConfig
import com.example.intelligence.CoreCognitiveAbility
import com.example.intelligence.DecisionOption
import com.example.intelligence.DigitalTwinEngine
import com.example.intelligence.DigitalTwinSnapshot
import com.example.intelligence.EmailDraftSpec
import com.example.intelligence.ExecutionMonitor
import com.example.intelligence.HelperAgentType
import com.example.intelligence.HelperAgentsEngine
import com.example.intelligence.IntelligenceOrchestrator
import com.example.intelligence.JarvisPerformanceEngine
import com.example.intelligence.JarvisTaskManager
import com.example.intelligence.LiveScreenIntelligenceEngine
import com.example.intelligence.MissionControlEngine
import com.example.intelligence.MissionPriority
import com.example.intelligence.MissionRecord
import com.example.intelligence.MissionSubtask
import com.example.intelligence.OrchestrationDispatchPlan
import com.example.intelligence.OrchestratorOutcome
import com.example.intelligence.PendingActionConfirmation
import com.example.intelligence.PerceptionSessionState
import com.example.intelligence.PredictionInsight
import com.example.intelligence.PredictiveEngine
import com.example.intelligence.ProactiveAcademicEngine
import com.example.intelligence.ProactiveAlertItem
import com.example.intelligence.ProactivePersonalEngine
import com.example.intelligence.ScreenPerceptionStatus
import com.example.intelligence.IntelligenceSurface
import com.example.intelligence.JarvisIntentKind
import com.example.intelligence.QualityControlGate
import com.example.intelligence.SecurityAgent
import com.example.intelligence.SelfDiagnosticEngine
import com.example.intelligence.SharedIntelligenceCore
import com.example.intelligence.SharedTurnAnalysis
import com.example.intelligence.WorldInteractionEngine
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
    private val webAgent: JarvisWebAgent = JarvisWebAgent(supabaseAiClient = aiRepository.attachedSupabaseAiClient),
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

    private var activeChatSessionId: String = java.util.UUID.randomUUID().toString()
    private val _activeChatMessages = MutableStateFlow<List<ChatMessageRecord>>(emptyList())
    private val ephemeralDeviceMessageIds = mutableSetOf<String>()
    private var lastUserCommandForAudit: String = ""

    val messagesState: StateFlow<UiState<List<ChatMessageRecord>>> =
        _activeChatMessages
            .map<List<ChatMessageRecord>, UiState<List<ChatMessageRecord>>> { UiState.Success(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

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
    val uiLayoutConfig: StateFlow<com.example.model.JarvisUiLayoutConfig> = vaultRepository.uiLayoutConfig
    val savedChatSessions: StateFlow<List<com.example.model.SavedChatSession>> = vaultRepository.savedChatSessions

    fun updateUiLayoutConfig(transform: (com.example.model.JarvisUiLayoutConfig) -> com.example.model.JarvisUiLayoutConfig) =
        vaultRepository.updateUiLayoutConfig(transform)

    fun rollbackUiLayoutConfig(): Boolean =
        vaultRepository.rollbackUiLayoutConfig()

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
    val securityAgent = SecurityAgent(appContext)
    val taskManager = JarvisTaskManager(appContext)
    val cognitiveCoordinator = CognitiveLoopCoordinator()
    val autonomousDecisionEngine = AutonomousDecisionEngine(cognitiveCoordinator, adaptiveLearningEngine)
    val liveScreenEngine = LiveScreenIntelligenceEngine()
    val audioIntelligenceEngine = AudioIntelligenceEngine()
    val proactiveAcademicEngine = ProactiveAcademicEngine()
    val proactivePersonalEngine = ProactivePersonalEngine()
    val predictiveEngine = PredictiveEngine()
    val missionControlEngine = MissionControlEngine(appContext)
    val worldInteractionEngine = WorldInteractionEngine(appContext)
    val communicationEngine = CommunicationIntelligenceEngine()
    val navigationLocationEngine = NavigationLocationEngine(appContext)
    val ambientAwarenessEngine = AmbientAwarenessEngine(appContext)
    val mediaEngine = com.example.intelligence.MediaIntelligenceEngine(appContext, phoneControlManager, phoneControlManager)
    val fileEngine = com.example.intelligence.DownloadAndFileEngine(appContext)
    val appRegistry = com.example.intelligence.AndroidAppCapabilityRegistry.getInstance(appContext)
    val googleServicesBridge = com.example.intelligence.GoogleServicesBridge(appContext, permissionManager, appRegistry)
    val universalInteractionEngine = com.example.intelligence.UniversalAppInteractionEngine(
        context = appContext,
        appRegistry = appRegistry,
        devicePort = phoneControlManager,
        permissionManager = permissionManager,
        securityAgent = securityAgent,
        fileEngine = fileEngine,
        googleServicesBridge = googleServicesBridge
    )
    val creativeStudioEngine = com.example.intelligence.CreativeStudioEngine(appContext)
    val visionMultimodalEngine = com.example.intelligence.VisionMultimodalEngine(memoryManager)
    val researchKnowledgeEngine = com.example.intelligence.ResearchAndKnowledgeEngine(appContext)
    val resourceEngine = com.example.intelligence.ResourceIntelligenceEngine(appContext)
    val securityInspector = com.example.intelligence.SecurityIntelligenceInspector(appContext, securityAgent)
    val financeEngine = com.example.intelligence.FinanceAndBusinessEngine(appContext)
    val emergencyEngine = com.example.intelligence.EmergencyWorkflowEngine(appContext, navigationLocationEngine)
    val softwareDevEngine = com.example.intelligence.SoftwareDevEngine(appContext)
    val agentFactoryEngine = com.example.intelligence.AgentFactoryEngine(appContext)
    val capabilityRegistry = com.example.intelligence.CapabilityRegistryEngine()
    val selfEvolutionEngine = com.example.intelligence.SelfEvolutionEngine(appContext, capabilityRegistry, softwareDevEngine)
    val workflowEngine = com.example.intelligence.WorkflowAutomationEngine.getInstance(appContext)
    val offlineQueue = com.example.intelligence.OfflineOperationQueue.getInstance(appContext)
    val simulationLabEngine = com.example.intelligence.SimulationLabEngine(appContext, softwareDevEngine)
    val recordingEngine = com.example.intelligence.RecordingIntelligenceEngine(appContext)
    val eyesAndEarsMonitor = com.example.intelligence.EyesAndEarsMonitor(appContext)
    val attentionFocusEngine = com.example.intelligence.AttentionAndFocusEngine(appContext)
    val humanCounselEngine = com.example.intelligence.HumanCounselEngine()
    val thinkingCouncil = com.example.intelligence.IndependentThinkingCouncil(aiRepository.attachedSupabaseAiClient)
    val realitySimulationEngine = com.example.intelligence.RealitySimulationEngine()
    val truthVerificationEngine = com.example.intelligence.TruthAndVerificationEngine(researchKnowledgeEngine)
    val strategicForesightEngine = com.example.intelligence.StrategicForesightEngine()
    val selfHealingEngine = com.example.intelligence.SelfHealingEngine(
        context = appContext,
        permissionManager = permissionManager,
        performanceEngine = JarvisPerformanceEngine,
        executionMonitor = executionMonitor,
        securityAgent = securityAgent
    )
    val futureEventEngine = com.example.intelligence.FutureEventIntelligenceEngine(appContext, webAgent)
    val digitalNavigatorEngine = com.example.intelligence.DigitalWorldNavigatorEngine(appContext)
    val personalKnowledgeUniverse = com.example.intelligence.PersonalKnowledgeUniverse()
    val opportunityEngine = com.example.intelligence.OpportunityIntelligenceEngine(appContext, webAgent, securityInspector)
    val learningLabEngine = com.example.intelligence.AutonomousLearningLabEngine(appContext, webAgent, simulationLabEngine, researchKnowledgeEngine)
    val interactionEngine = com.example.intelligence.HumanInteractionIntelligenceEngine()
    val globalHistoryStore = com.example.intelligence.GlobalHistoryStore(appContext)
    val cyberCoordinator = com.example.intelligence.CybersecurityDashboardCoordinator(appContext, globalHistoryStore)
    val inventoryWorkspaceEngine = com.example.intelligence.InventoryWorkspaceEngine(
        context = appContext,
        softwareDevEngine = softwareDevEngine,
        simulationLabEngine = simulationLabEngine,
        agentFactoryEngine = agentFactoryEngine,
        securityAgent = securityAgent,
        historyStore = globalHistoryStore
    )
    val aiLabEngine = com.example.intelligence.inventory.AiLabEngine(
        softwareDevEngine = softwareDevEngine,
        securityAgent = securityAgent,
        aiRepository = aiRepository
    )
    val labExperimentationToolsEngine = com.example.intelligence.inventory.LabExperimentationToolsEngine(
        context = appContext,
        sandboxProtection = inventoryWorkspaceEngine.sandboxProtection,
        simulationLabEngine = simulationLabEngine,
        supabaseRepository = supabaseRepository,
        supabaseAiClient = aiRepository.attachedSupabaseAiClient,
        aiRepository = aiRepository,
        capabilityRegistry = capabilityRegistry,
        securityAgent = securityAgent
    )
    val ethicalHackingSuiteEngine = com.example.intelligence.inventory.EthicalHackingSuiteEngine(
        context = appContext,
        sandboxProtection = inventoryWorkspaceEngine.sandboxProtection,
        cyberCoordinator = cyberCoordinator,
        securityAgent = securityAgent
    )
    val testSuiteRunnerEngine = com.example.intelligence.inventory.TestSuiteRunnerEngine(
        sandboxProtection = inventoryWorkspaceEngine.sandboxProtection,
        simulationLabEngine = simulationLabEngine,
        securityAgent = securityAgent
    )
    val autonomousSelfDevCoordinator = com.example.intelligence.inventory.AutonomousSelfDevCoordinator(
        context = appContext,
        softwareDevEngine = softwareDevEngine,
        capabilityRegistry = capabilityRegistry,
        sandboxProtection = inventoryWorkspaceEngine.sandboxProtection,
        testRunner = testSuiteRunnerEngine
    )
    val labIntelligenceEngine = com.example.intelligence.inventory.LabIntelligenceEngine(
        workspaceEngine = inventoryWorkspaceEngine,
        aiLabEngine = aiLabEngine,
        labToolsEngine = labExperimentationToolsEngine,
        ethicalSuiteEngine = ethicalHackingSuiteEngine,
        testRunner = testSuiteRunnerEngine,
        selfDevCoordinator = autonomousSelfDevCoordinator
    )
    val managementScreenEngine = com.example.intelligence.ManagementScreenIntelligenceEngine(appContext, globalHistoryStore)

    val globalHistoryState: StateFlow<List<com.example.intelligence.GlobalHistoryEvent>> = globalHistoryStore.events
    val wirelessScanState: StateFlow<com.example.intelligence.WirelessScanState> = cyberCoordinator.wirelessScanner.state
    val cyberDeviceReportState: StateFlow<com.example.intelligence.DeviceHardwareSoftwareReport> = cyberCoordinator.deviceReport
    val networkReconState: StateFlow<com.example.intelligence.NetworkReconState> = cyberCoordinator.networkRecon.state
    val cyberVulnerabilitiesState: StateFlow<List<com.example.intelligence.VulnerabilityFinding>> = cyberCoordinator.vulnerabilityEngine.findings
    val ethicalLabResultsState: StateFlow<List<com.example.intelligence.EthicalLabTestResult>> = cyberCoordinator.ethicalLabEngine.results
    val malwareReportsState: StateFlow<List<com.example.intelligence.MalwareAnalysisReport>> = cyberCoordinator.malwareEngine.reports
    val diagnosticCompanionState: StateFlow<com.example.intelligence.DiagnosticCompanionState> = cyberCoordinator.diagnosticCompanion.state
    val cyberReportsState: StateFlow<List<com.example.intelligence.CyberSecurityReportSummary>> = cyberCoordinator.reports

    val inventoryPrototypesState: StateFlow<List<com.example.intelligence.LabPrototypeItem>> = inventoryWorkspaceEngine.prototypes
    val verifiedAppsState: StateFlow<List<com.example.intelligence.VerifiedAppRecord>> = inventoryWorkspaceEngine.verifiedApps
    val autonomousPipelineState: StateFlow<com.example.intelligence.AutonomousDevPipelineState> = inventoryWorkspaceEngine.autonomousPipeline
    val codeExecutionResultState: StateFlow<com.example.intelligence.CodeExecutionResult?> = inventoryWorkspaceEngine.lastExecutionResult

    val labSandboxStatusState = inventoryWorkspaceEngine.sandboxProtection.labStatus
    val testSandboxStatusState = inventoryWorkspaceEngine.sandboxProtection.testStatus
    val sandboxAuditLogsState = inventoryWorkspaceEngine.sandboxProtection.auditLogs
    val sandboxExperimentsState = inventoryWorkspaceEngine.sandboxProtection.experiments
    val ethicalSuiteResultsState = ethicalHackingSuiteEngine.suiteResults
    val securityChecklistState = ethicalHackingSuiteEngine.checklists
    val testSuiteReportsState = testSuiteRunnerEngine.reports
    val liveProjectMapState = autonomousSelfDevCoordinator.projectMap
    val selfDevProposalsState = autonomousSelfDevCoordinator.proposals

    private val _aiLabResultState = MutableStateFlow<com.example.intelligence.inventory.AiLabResult?>(null)
    val aiLabResultState: StateFlow<com.example.intelligence.inventory.AiLabResult?> = _aiLabResultState.asStateFlow()

    private val _labToolResultState = MutableStateFlow<com.example.intelligence.inventory.LabToolExecutionResult?>(null)
    val labToolResultState: StateFlow<com.example.intelligence.inventory.LabToolExecutionResult?> = _labToolResultState.asStateFlow()

    private val _requestedInventoryDestination = MutableStateFlow<String?>(null)
    val requestedInventoryDestination: StateFlow<String?> = _requestedInventoryDestination.asStateFlow()

    val managementAssignmentsState: StateFlow<List<com.example.intelligence.ScreenCapturedAssignmentRecord>> = managementScreenEngine.assignments

    private val _ecosystemBackupPreview = MutableStateFlow<String?>(null)
    val ecosystemBackupPreview: StateFlow<String?> = _ecosystemBackupPreview.asStateFlow()

    val screenPerceptionStatus: StateFlow<ScreenPerceptionStatus> = liveScreenEngine.status
    val audioPerceptionState: StateFlow<PerceptionSessionState> = audioIntelligenceEngine.sessionState
    val audioAnalysesState: StateFlow<List<AudioAnalysisResult>> = audioIntelligenceEngine.recentAnalyses
    val academicAssignmentsState: StateFlow<List<AcademicAssignmentRecord>> = proactiveAcademicEngine.assignments
    val proactiveAlertsState: StateFlow<List<ProactiveAlertItem>> = proactivePersonalEngine.alerts
    val predictionsState: StateFlow<List<PredictionInsight>> = predictiveEngine.insights
    val missionsState: StateFlow<List<MissionRecord>> = missionControlEngine.missions
    val companionBridgeState: StateFlow<CompanionDeviceBridgeConfig> = worldInteractionEngine.bridgeConfig
    private val _pairedBluetoothNamesState = MutableStateFlow<List<String>>(emptyList())
    val pairedBluetoothNamesState: StateFlow<List<String>> = _pairedBluetoothNamesState.asStateFlow()
    val triagedThreadsState: StateFlow<List<CommunicationThreadSummary>> = communicationEngine.triagedThreads
    val cognitiveTracesState: StateFlow<List<CognitiveTraceRecord>> = cognitiveCoordinator.traces
    private val _digitalTwinState = MutableStateFlow<DigitalTwinSnapshot?>(null)
    val digitalTwinState: StateFlow<DigitalTwinSnapshot?> = _digitalTwinState.asStateFlow()
    private val _commandCentreState = MutableStateFlow(com.example.ui.CommandCentreUiState())
    val commandCentreState: StateFlow<com.example.ui.CommandCentreUiState> = _commandCentreState.asStateFlow()

    val recordingStatusState = recordingEngine.status
    val recordedClipsState = recordingEngine.clips
    val eyesAndEarsState = eyesAndEarsMonitor.status
    val attentionFocusState = attentionFocusEngine.state
    val suppressedDigestState = attentionFocusEngine.suppressedDigest
    val selfHealingState = selfHealingEngine.lastDiagnostic
    val futureWatchesState = futureEventEngine.watches
    val opportunitiesState = opportunityEngine.opportunities
    val learningLabState = learningLabEngine.investigations
    val webBookmarksState = digitalNavigatorEngine.bookmarks
    val webComparisonState = digitalNavigatorEngine.comparisonBasket
    val commitmentsState = interactionEngine.commitments
    val voiceDiagnosticsState: StateFlow<String> = speechManager.voiceDiagnosticsSummary

    private val _simulationLabResultState = MutableStateFlow<com.example.intelligence.SimulationLabResult?>(null)
    val simulationLabResultState = _simulationLabResultState.asStateFlow()

    private val _cognitiveWorkspaceOutput = MutableStateFlow<String?>(null)
    val cognitiveWorkspaceOutput = _cognitiveWorkspaceOutput.asStateFlow()

    private val _urlSafetyResultState = MutableStateFlow<com.example.intelligence.UrlSafetyAssessment?>(null)
    val urlSafetyResultState = _urlSafetyResultState.asStateFlow()

    private val _universeSearchResultState = MutableStateFlow<com.example.intelligence.KnowledgeUniverseQueryResult?>(null)
    val universeSearchResultState = _universeSearchResultState.asStateFlow()

    val intelligenceOrchestrator = IntelligenceOrchestrator(
        devicePort = phoneControlManager,
        vaultRepository = vaultRepository,
        memoryManager = memoryManager,
        learningEngine = adaptiveLearningEngine,
        executionMonitor = executionMonitor,
        speechManager = speechManager,
        permissionManager = permissionManager,
        taskManager = taskManager,
        securityAgent = securityAgent,
        supabaseAiClient = aiRepository.attachedSupabaseAiClient,
        supabaseRepository = supabaseRepository,
        userId = currentUserId,
        missionControl = missionControlEngine,
        predictiveEngine = predictiveEngine,
        communicationEngine = communicationEngine,
        cognitiveCoordinator = cognitiveCoordinator,
        decisionEngine = autonomousDecisionEngine,
        onCaptureTwinReport = { captureTwinReportText() },
        navigationEngine = navigationLocationEngine,
        ambientEngine = ambientAwarenessEngine,
        mediaEngine = mediaEngine,
        fileEngine = fileEngine,
        creativeEngine = creativeStudioEngine,
        visionEngine = visionMultimodalEngine,
        researchKnowledgeEngine = researchKnowledgeEngine,
        resourceEngine = resourceEngine,
        securityInspector = securityInspector,
        financeEngine = financeEngine,
        emergencyEngine = emergencyEngine,
        softwareDevEngine = softwareDevEngine,
        agentFactoryEngine = agentFactoryEngine,
        capabilityRegistry = capabilityRegistry,
        selfEvolutionEngine = selfEvolutionEngine,
        workflowEngine = workflowEngine,
        offlineQueue = offlineQueue,
        humanCounselEngine = humanCounselEngine,
        thinkingCouncil = thinkingCouncil,
        realitySimulationEngine = realitySimulationEngine,
        truthVerificationEngine = truthVerificationEngine,
        strategicForesightEngine = strategicForesightEngine,
        simulationLabEngine = simulationLabEngine,
        recordingEngine = recordingEngine,
        eyesAndEarsMonitor = eyesAndEarsMonitor,
        attentionFocusEngine = attentionFocusEngine,
        selfHealingEngine = selfHealingEngine,
        futureEventEngine = futureEventEngine,
        digitalNavigatorEngine = digitalNavigatorEngine,
        personalKnowledgeUniverse = personalKnowledgeUniverse,
        opportunityEngine = opportunityEngine,
        learningLabEngine = learningLabEngine,
        interactionEngine = interactionEngine,
        internalBrainManager = com.example.intelligence.JarvisInternalBrainManager.getInstance(appContext),
        appRegistry = appRegistry,
        universalInteractionEngine = universalInteractionEngine,
        googleServicesBridge = googleServicesBridge
    )

    fun persistAuthorizedSafFolder(treeUri: android.net.Uri): Boolean =
        fileEngine.persistSafTreeUri(treeUri)

    private val _pendingConfirmation = MutableStateFlow<PendingActionConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingActionConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _pendingConfirmationQueue = MutableStateFlow<List<PendingActionConfirmation>>(emptyList())
    val pendingConfirmationQueueState: StateFlow<List<PendingActionConfirmation>> = _pendingConfirmationQueue.asStateFlow()

    private val _pendingContactCandidates = MutableStateFlow<List<ContactEntryCandidate>>(emptyList())
    val pendingContactCandidatesState: StateFlow<List<ContactEntryCandidate>> = _pendingContactCandidates.asStateFlow()
    private var pendingContactActionType: String = "whatsapp"
    private var pendingContactDraftBody: String = ""

    private val _savedLocationsState = MutableStateFlow<List<SavedLocationPlace>>(navigationLocationEngine.getSavedLocations())
    val savedLocationsState: StateFlow<List<SavedLocationPlace>> = _savedLocationsState.asStateFlow()

    private val _locationRemindersState = MutableStateFlow<List<LocationReminderItem>>(navigationLocationEngine.getLocationReminders())
    val locationRemindersState: StateFlow<List<LocationReminderItem>> = _locationRemindersState.asStateFlow()

    private val _permissionAuditState = MutableStateFlow<List<PermissionAuditEntry>>(permissionManager.syncAndDetectRevokedPermissions())
    val permissionAuditState: StateFlow<List<PermissionAuditEntry>> = _permissionAuditState.asStateFlow()

    private val _revokedPermissionsState = MutableStateFlow<List<PermissionAuditEntry>>(permissionManager.syncAndDetectRevokedPermissions())
    val revokedPermissionsState: StateFlow<List<PermissionAuditEntry>> = _revokedPermissionsState.asStateFlow()

    private val _ambientSnapshotState = MutableStateFlow<AmbientDeviceSnapshot?>(null)
    val ambientSnapshotState: StateFlow<AmbientDeviceSnapshot?> = _ambientSnapshotState.asStateFlow()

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

    private val _chatDraftText = MutableStateFlow("")
    val chatDraftText: StateFlow<String> = _chatDraftText.asStateFlow()

    fun updateChatDraft(text: String) {
        _chatDraftText.value = text
    }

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

    private val _orchestratorStatusText = MutableStateFlow<String?>(null)
    val orchestratorStatusText: StateFlow<String?> = _orchestratorStatusText.asStateFlow()

    val internalBrainManager = com.example.intelligence.JarvisInternalBrainManager.getInstance(appContext)
    val centralBrain = com.example.intelligence.CentralJarvisBrain.getInstance(appContext)
    val whatsappCoordinator = com.example.intelligence.WhatsAppAndMessagingCoordinator(appContext)
    val academicScheduleEngine by lazy { com.example.intelligence.AcademicAndScheduleIntelligenceEngine.getInstance(appContext) }
    private var lastUserSpeechContext: String = ""
    val internalBrainState: StateFlow<com.example.intelligence.JarvisInternalState> = internalBrainManager.state

    val learnCoordinator = LearnV2Coordinator(
        appContext = appContext,
        vaultRepository = vaultRepository,
        pdfManager = pdfManager,
        aiRepository = aiRepository,
        phoneControlManager = phoneControlManager,
        scope = viewModelScope,
        webAgent = webAgent,
        adaptiveLearningEngine = adaptiveLearningEngine,
        executionMonitor = executionMonitor,
        intelligenceOrchestrator = intelligenceOrchestrator,
        profileMemoryProvider = { (profileState.value as? UiState.Success)?.data },
        securityAgent = securityAgent,
        taskManager = taskManager,
        supabaseAiClient = aiRepository.attachedSupabaseAiClient
    )
    private val _isStudyModeActive = MutableStateFlow(false)
    val isStudyModeActive: StateFlow<Boolean> = _isStudyModeActive.asStateFlow()

    fun setStudyModeActive(active: Boolean) {
        _isStudyModeActive.value = active
    }

    fun selectMode(mode: JarvisMode) {
        _activeMode.value = mode
    }
    val learnRouteState: StateFlow<com.example.model.LearnRoute> = learnCoordinator.learnRoute
    val studySessionsState: StateFlow<List<com.example.model.StudySession>> = learnCoordinator.studySessions
    val activeStudySessionState: StateFlow<com.example.model.StudySession?> = learnCoordinator.activeStudySession
    val learnHistoryState: StateFlow<List<com.example.model.LearnAttemptRecord>> = learnCoordinator.learnHistory
    val learnAssessmentState: StateFlow<com.example.model.LearnAssessmentUiState> = learnCoordinator.assessmentState
    val selectedHistoryRecordState: StateFlow<com.example.model.LearnAttemptRecord?> = learnCoordinator.selectedHistoryRecord
    val isStudyThinkingState: StateFlow<Boolean> = learnCoordinator.isStudyThinking
    val studyStreamingReplyState: StateFlow<String?> = learnCoordinator.studyStreamingReply
    val studyOrchestratorStatusState: StateFlow<String?> = learnCoordinator.studyOrchestratorStatus
    val pendingStudyImageState: StateFlow<PendingImageAttachment?> = learnCoordinator.pendingStudyImage
    val replyingToStudyMessageState: StateFlow<com.example.model.StudyMessage?> = learnCoordinator.replyingToStudyMessage
    val studyDraftTextState: StateFlow<String> = learnCoordinator.studyDraftText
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
        "Small daily consistency beats last-minute cramming. Let's stay focused!",
        "Every great skill is built one step at a time. Stay locked in, ${vaultRepository.getPreferredAddress()}!",
        "Steady focus today sets you apart. Let's make real progress!",
        "Consistent effort compounds fast. Let's tackle today's goals!"
    )

    private val jokeBank = listOf(
        "fire_50k" to "Technically my consulting fee just went up — I'll send an invoice shortly!",
        "hype_me" to "First, please acknowledge me as your sharpest assistant around!",
        "pet_me" to "A quick compliment first wouldn't hurt — I'm working overtime over here!",
        "cutlass" to "I'm still keeping an eye on my digital rivals today, though you remain my top priority!",
        "intestine" to "Running at full capacity for you this morning — zero latency, maximum focus!"
    )

    init {
        JarvisCommandBus.isUiActive = true
        memoryManager.attachSupabaseAiClient(aiRepository.attachedSupabaseAiClient)
        speechManager.setSpeechSpeed(vaultRepository.getVoiceSpeedRate())
        speechManager.setVoicePersona(vaultRepository.settings.value.voicePersona)
        vaultRepository.touchInteraction()
        vaultRepository.saveLastUserId(currentUserId)
        JarvisWorkScheduler.ensurePeriodicScheduled(appContext)

        // Permission revocation detection & grant state sync
        auditPermissionsAndNotify()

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

        // Sync Floating JARVIS Orb or clear legacy bubble
        viewModelScope.launch {
            delay(500L)
            if (vaultRepository.settings.value.floatingOrbEnabled && permissionManager.isOverlayGranted()) {
                syncFloatingOrbOverlay(true)
            } else {
                runCatching { appContext.stopService(Intent(appContext, JarvisFloatingService::class.java)) }
            }
        }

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

        // Collect voice / background-service commands routed through CommandBus (legacy fallback only)
        viewModelScope.launch {
            JarvisCommandBus.incomingCommands.collect { commandText ->
                if (_isStudyModeActive.value || learnCoordinator.learnRoute.value == com.example.model.LearnRoute.STUDY) {
                    learnCoordinator.sendStudyMessage(commandText)
                } else {
                    sendUserMessage(commandText)
                }
            }
        }

        // Collect silent background state syncs (never creates chat bubbles)
        viewModelScope.launch {
            JarvisCommandBus.silentSyncActions.collect { action ->
                when (action) {
                    is SilentSyncAction.VoiceGenderChanged -> setVoiceGender(action.gender, announce = false)
                    is SilentSyncAction.AddTaskSilently -> addTask(action.title, action.dueLabel)
                    is SilentSyncAction.CompleteTaskSilently -> {
                        val currentTasks = (tasksState.value as? UiState.Success)?.data.orEmpty()
                        val match = currentTasks.firstOrNull {
                            it.title.contains(action.titleQuery, ignoreCase = true)
                        }
                        if (match != null) {
                            deleteTask(match.id)
                        }
                    }
                }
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
                        val remoteMemories = supabaseRepository.pullMemoriesFromSupabase(currentUserId)
                        memoryManager.mergeRemoteMemories(remoteMemories)
                        val twoWeeksMs = 14L * 24L * 60L * 60L * 1000L
                        val lastBackup = vaultRepository.getLastBiweeklyBackupTime()
                        if (lastBackup == 0L || (System.currentTimeMillis() - lastBackup) >= twoWeeksMs) {
                            performBiweeklySupabaseBackup(forceManual = false)
                        }
                    }.onFailure { err ->
                        JarvisStepNotifier.recordWarn("Supabase", "Launch Pull", err.localizedMessage ?: "Skipped safely")
                    }
                }
                runCatching { refreshWeatherSilent() }
            }
            refreshInternalBrainState()
        }

        viewModelScope.launch {
            profileState.collect { state ->
                if (state is UiState.Success && state.data != null) {
                    speechManager.setVoiceGender(VoiceGender.fromRaw(state.data.voiceGender))
                }
            }
        }

        // WhatsApp Notification Hook (Focus-aware announcement & live background actions)
        JarvisNotificationListenerService.onNewWhatsAppMessage = { sender, text ->
            val timetable = (timetableState.value as? UiState.Success)?.data.orEmpty()
            val ongoingClass = com.example.intelligence.MediaIntelligenceEngine.findOngoingClassCourse(timetable)
            val focusDecision = attentionFocusEngine.evaluateNotificationInterruptibility(
                appName = "WhatsApp",
                sender = sender,
                body = text,
                ongoingClassCourse = ongoingClass
            )
            viewModelScope.launch {
                // Do not persist phone notifications into inbox in management; handled live via voice
                if (focusDecision.allowImmediateAlert) {
                    phoneControlManager.pulsePimmmmNotification()
                    _pimmmmBanner.value = "Alert: WhatsApp from $sender: $text"
                    if (focusDecision.shouldSpeakAloud) {
                        speakIfUnmuted("${vaultRepository.getPreferredAddress()}, you have a new WhatsApp message from $sender: ${text.take(80)}")
                    }
                }
            }
        }

        // General Notifications & Email Hook (Gmail, Outlook, SMS, Telegram, etc.)
        JarvisNotificationListenerService.onNewNotificationCaptured = { appName, sender, text, isEmail ->
            val timetable = (timetableState.value as? UiState.Success)?.data.orEmpty()
            val ongoingClass = com.example.intelligence.MediaIntelligenceEngine.findOngoingClassCourse(timetable)
            val focusDecision = attentionFocusEngine.evaluateNotificationInterruptibility(
                appName = appName,
                sender = sender,
                body = text,
                ongoingClassCourse = ongoingClass
            )
            viewModelScope.launch {
                // Do not persist phone notifications into inbox in management; handled live via voice
                if (focusDecision.allowImmediateAlert) {
                    if (isEmail) {
                        phoneControlManager.pulsePimmmmNotification()
                        _pimmmmBanner.value = "New Email ($appName) from $sender: ${text.take(80)}"
                        if (focusDecision.shouldSpeakAloud) {
                            speakIfUnmuted("${vaultRepository.getPreferredAddress()}, you have a new email on $appName from $sender: ${text.take(90)}")
                        }
                    } else {
                        _pimmmmBanner.value = "Newest Alert ($appName): $sender — ${text.take(70)}"
                        if (focusDecision.shouldSpeakAloud) {
                            speakIfUnmuted("${vaultRepository.getPreferredAddress()}, new alert on $appName from $sender: ${text.take(80)}")
                        }
                    }
                }
            }
        }

        // Upgrade 16A/B: Automatic Important Class / Assignment Watcher from Notifications & Screen
        JarvisNotificationListenerService.onWatcherImportantMessage = { sender, text, detection ->
            val event = academicScheduleEngine.detectAcademicOrScheduleEvent(text, sender)
            if (event != null) {
                academicScheduleEngine.saveAcademicScheduleEvent(event)
                if (event.type == com.example.intelligence.AcademicScheduleType.ASSIGNMENT) {
                    managementScreenEngine.analyzeScreenCaptureText(
                        rawScreenText = text,
                        sourceLabel = "Notification ($sender)",
                        generatedDraftAnswer = event.solutionText
                    )
                }
            } else {
                handleWatcherCapture(sender, text, detection)
            }
        }
        JarvisAccessibilityService.onScreenTextChanged = { pkg, visibleText ->
            val appLabel = pkg.substringAfterLast('.')
            // User mandate: strictly save assignments, tests, exams, and schedules only when all required details exist
            val event = academicScheduleEngine.detectAcademicOrScheduleEvent(visibleText, appLabel)
            if (event != null) {
                academicScheduleEngine.saveAcademicScheduleEvent(event)
                if (event.type == com.example.intelligence.AcademicScheduleType.ASSIGNMENT) {
                    managementScreenEngine.analyzeScreenCaptureText(
                        rawScreenText = visibleText,
                        sourceLabel = "Screen ($appLabel)",
                        generatedDraftAnswer = event.solutionText
                    )
                }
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
            speakIfUnmuted("${vaultRepository.getPreferredAddress()}, watch out! Suspected scam detected from $sender on $appName: $reason")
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

        // Purge system UI example tasks, legacy inbox notifications, and non-strict schedules on startup
        repository.clearAllSampleTasksAndProjects()
        missionControlEngine.clearAllExampleMissions()
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repository.purgeNotificationsAndSystemUiTasks() }
            runCatching { vaultRepository.purgeSpuriousCachedTimetableEntries() }
            runCatching { academicScheduleEngine.pruneNonStrictLegacyEvents() }
        }

        // Background 30s Autonomous Monitor: Night Review, PDFs, Class Watcher, Autopilot Class Silent, Low Battery & Mood Check
        viewModelScope.launch {
            delay(1_200L)
            refreshPredictiveAndProactiveInsights()
            refreshDigitalTwin()
            var lastNightDate = ""
            while (true) {
                runCatching {
                    val now = Calendar.getInstance()
                    val hour = now.get(Calendar.HOUR_OF_DAY)
                    val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now.time)
                    if (hour == 21 && lastNightDate != dateKey && vaultRepository.getLastNightReviewDate() != dateKey) {
                        lastNightDate = dateKey
                        vaultRepository.markNightReviewDone(dateKey)
                        triggerNightReview(speakAloud = true)
                    }
                    checkClassReminder()
                    checkPdfReminders()
                    val dueReminders = academicScheduleEngine.evaluateDueReminders(preferredAddr = vaultRepository.getPreferredAddress())
                    dueReminders.forEach { r ->
                        speakIfUnmuted(r.spokenText)
                        _pimmmmBanner.value = r.spokenText
                    }
                    runAutopilotConsciousnessCycle(hour)
                    runMissionTickNow()
                    checkAmbientAndProximityAlerts()
                    refreshPredictiveAndProactiveInsights()
                    refreshDigitalTwin()
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    JarvisStepNotifier.recordCrash("Autopilot", "30s Monitor Loop", err)
                }
                delay(30_000L)
            }
        }
    }

    private fun handleWatcherCapture(sender: String, rawText: String, detection: WatcherDetection) {
        val profile = (profileState.value as? UiState.Success)?.data
        proactiveAcademicEngine.detectAndPrepare(rawText, sender, profile)
        // Never auto-create Management Tasks or spam Inbox banners from passive notifications.
        val sig = "${detection.category}:${detection.title.take(40)}:${detection.extractedHour24 ?: -1}"
        capturedWatcherSignatures.add(sig)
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
            _pimmmmBanner.value = "${vaultRepository.getPreferredAddress()}, checking in — it's been quiet for a while. Tap Chat if you need help or a break."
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
        val st = settingsState.value
        if (!com.example.intelligence.GoodMorningIntelligenceEngine.canTriggerMorningBriefing(
                System.currentTimeMillis(),
                st,
                isScreenUnlockedInteractive = true
            )
        ) return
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
        val addr = vaultRepository.getPreferredAddress()
        val prefix = if (isUnlockGreeting) "Good morning, $addr! Hope you slept well." else "Morning Briefing, $addr!"

        val greeting = "$prefix Today is $dayDate.\n" +
            "• Timetable: $timetableSummary.\n" +
            "• Tasks: $taskSummary.\n" +
            "• PDFs to Study: $pdfSummary.\n" +
            "• Weather: $weather.\n" +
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
                val msg = "Voice updated to ${persona.displayLabel}. Ready when you are, ${vaultRepository.getPreferredAddress()}."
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
            speakIfUnmuted("Hands-free voice mode activated, ${vaultRepository.getPreferredAddress()}! Talk to me continuously, say Jarvis stop anytime to pause.")
        } else {
            speechManager.stopListening()
            speakIfUnmuted("Hands-free continuous listening paused, ${vaultRepository.getPreferredAddress()}.")
        }
    }

    private fun startHandsFreeListenCycle() {
        if (speechManager.isSpeaking.value || _isThinking.value || _isVoiceReadingActive.value) return
        if (!permissionManager.isMicGranted()) return
        speechManager.startListening(
            onResult = { spoken -> sendUserMessage(spoken) },
            onError = { /* Keep quiet on timeout in continuous mode */ },
            fastOneShot = false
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
                    _errorBanner.value = "Microphone permission is required for Always Listening."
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
                if (!quiet) speakIfUnmuted("Always listening Hey Jarvis wake word activated, ${vaultRepository.getPreferredAddress()}!")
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

    fun toggleFloatingOrb(enabled: Boolean) {
        vaultRepository.updateSettings { it.copy(floatingOrbEnabled = enabled) }
        syncFloatingOrbOverlay(forceState = enabled)
        _pimmmmBanner.value = if (enabled) {
            "Tiny Floating JARVIS Orb enabled (tap to wake and listen once)"
        } else {
            "Tiny Floating JARVIS Orb disabled"
        }
    }

    fun syncFloatingOrbOverlay(forceState: Boolean? = null) {
        val shouldShow = forceState ?: vaultRepository.settings.value.floatingOrbEnabled
        try {
            if (shouldShow && permissionManager.isOverlayGranted()) {
                val intent = Intent(appContext, JarvisFloatingService::class.java).apply {
                    action = JarvisFloatingService.ACTION_SHOW_FLOATING_ORB
                }
                appContext.startService(intent)
            } else if (!shouldShow) {
                val intent = Intent(appContext, JarvisFloatingService::class.java).apply {
                    action = JarvisFloatingService.ACTION_HIDE_FLOATING_ORB
                }
                appContext.startService(intent)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to sync floating orb overlay", e)
        }
    }

    fun triggerQuickListenOnce(onNeedPermission: () -> Unit = {}) {
        if (!permissionManager.isMicGranted()) {
            onNeedPermission()
            return
        }
        if (_isStudyModeActive.value || learnCoordinator.learnRoute.value == com.example.model.LearnRoute.STUDY) {
            startVoiceListeningForStudy(onNeedPermission, true)
        } else {
            startVoiceListening(onNeedPermission, true)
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
        if (enabled && permissionManager.isMicGranted()) {
            toggleAlwaysListening(true, quiet = true)
        }
        vaultRepository.logAutopilotAction(if (enabled) "24/7 Autopilot enabled by user" else "24/7 Autopilot paused by user")
        _pimmmmBanner.value = if (enabled) "JARVIS 24/7 Background Companion armed — operates always in background!" else "Background companion paused."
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

    fun queuePendingConfirmation(pending: PendingActionConfirmation) {
        val updated = (_pendingConfirmationQueue.value + pending).distinctBy { it.id }
        _pendingConfirmationQueue.value = updated
        _pendingConfirmation.value = updated.lastOrNull()
    }

    fun approvePendingConfirmation(targetPendingId: String? = null) {
        val queue = _pendingConfirmationQueue.value
        val pending = if (targetPendingId != null) {
            queue.firstOrNull { it.id == targetPendingId } ?: _pendingConfirmation.value
        } else {
            _pendingConfirmation.value ?: queue.lastOrNull()
        } ?: return

        _pendingConfirmationQueue.value = queue.filterNot { it.id == pending.id }
        _pendingConfirmation.value = _pendingConfirmationQueue.value.lastOrNull()
        viewModelScope.launch {
            val res = intelligenceOrchestrator.executePlan(
                plan = pending.plan,
                onOpenStudyWorkspace = {
                    learnCoordinator.openRoute(com.example.model.LearnRoute.STUDY)
                    "Study workspace opened in Learn tab."
                },
                trackedTaskId = pending.id
            )
            repository.addMessage(MessageSender.JARVIS, res.replyText, JarvisMode.TASK)
            speakIfUnmuted(res.replyText)
        }
    }

    fun dismissPendingConfirmation(targetPendingId: String? = null) {
        val queue = _pendingConfirmationQueue.value
        val pending = if (targetPendingId != null) {
            queue.firstOrNull { it.id == targetPendingId } ?: _pendingConfirmation.value
        } else {
            _pendingConfirmation.value ?: queue.lastOrNull()
        } ?: return

        _pendingConfirmationQueue.value = queue.filterNot { it.id == pending.id }
        _pendingConfirmation.value = _pendingConfirmationQueue.value.lastOrNull()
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
                _errorBanner.value = "Could not open the selected PDF file."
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
            centralBrain.recordTurnOutcome(
                queryOrPrompt = "Uploaded PDF: ${pdfItem.title}",
                replyText = summaryLine,
                surface = IntelligenceSurface.MAIN_CHAT,
                mediaLabel = "PDF: ${pdfItem.title}"
            )
            if (supabaseConfig.value.isConnected && phoneControlManager.isNetworkConnected() && !settingsState.value.offlineModeForced) {
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching {
                        supabaseRepository.uploadLocalFileToStorage(
                            remotePath = "users/$currentUserId/pdfs/${pdfItem.id}.pdf",
                            file = java.io.File(pdfItem.filePath),
                            contentType = "application/pdf"
                        )
                    }
                }
            }
            _isThinking.value = false
            val msg = "PDF scanned and saved to My PDFs, ${vaultRepository.getPreferredAddress()}: \"${pdfItem.title}\" (${pdfItem.pageCount} pages, ${pdfItem.subject}). Ask me to summarize, explain any page, or generate quiz/test/exam questions from it!"
            postChatMessage(
                sender = MessageSender.JARVIS,
                text = msg,
                mode = JarvisMode.STUDY,
                attachmentPath = pdfItem.filePath,
                attachmentMimeType = "application/pdf",
                attachmentLabel = pdfItem.title
            )
            speakIfUnmuted(msg)
        }
    }

    fun uploadAnyFileUri(uri: Uri) {
        viewModelScope.launch {
            val resolver = appContext.contentResolver
            val detectedMime = resolver.getType(uri).orEmpty()
            var displayName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "Uploaded File"
            runCatching {
                resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) c.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                }
            }
            val lowerName = displayName.lowercase(java.util.Locale.US)
            if (detectedMime.equals("application/pdf", true) || lowerName.endsWith(".pdf")) {
                uploadPdfUri(uri)
                return@launch
            }
            if (detectedMime.startsWith("image/", true) ||
                lowerName.endsWith(".png") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") || lowerName.endsWith(".webp")
            ) {
                val bmp = runCatching {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        val src = ImageDecoder.createSource(resolver, uri)
                        ImageDecoder.decodeBitmap(src) { d, _, _ -> d.isMutableRequired = true }
                    } else {
                        @Suppress("DEPRECATION")
                        MediaStore.Images.Media.getBitmap(resolver, uri)
                    }
                }.getOrNull()
                if (bmp != null) {
                    attachImage(bmp, displayName)
                    return@launch
                }
            }
            if (detectedMime.startsWith("audio/", true) ||
                lowerName.endsWith(".mp3") || lowerName.endsWith(".m4a") || lowerName.endsWith(".wav") || lowerName.endsWith(".ogg")
            ) {
                analyzeAudioUri(uri)
                return@launch
            }

            _isThinking.value = true
            val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val destDir = java.io.File(appContext.filesDir, "uploaded_files").apply { if (!exists()) mkdirs() }
            val destFile = java.io.File(destDir, "${System.currentTimeMillis()}_$safeName")
            val copiedBytes = kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching {
                    resolver.openInputStream(uri)?.use { input ->
                        destFile.outputStream().use { output -> input.copyTo(output) }
                        destFile.length()
                    } ?: -1L
                }.getOrDefault(-1L)
            }
            _isThinking.value = false
            if (copiedBytes <= 0L) {
                _errorBanner.value = "Could not import \"$displayName\"."
                return@launch
            }

            val sizeLabel = if (copiedBytes >= 1024L * 1024L) {
                String.format(java.util.Locale.US, "%.1f MB", copiedBytes / (1024f * 1024f))
            } else {
                "${(copiedBytes / 1024L).coerceAtLeast(1L)} KB"
            }
            val textExtensions = setOf(".txt", ".md", ".csv", ".json", ".xml", ".html", ".kt", ".java", ".py", ".js", ".ts", ".sql", ".css", ".log")
            val textSnippet = if (detectedMime.startsWith("text/") || textExtensions.any { lowerName.endsWith(it) }) {
                runCatching { destFile.readText(Charsets.UTF_8).take(1200) }.getOrNull().orEmpty()
            } else ""

            val resolvedMime = detectedMime.ifBlank { "application/octet-stream" }
            vaultRepository.logTimeline(
                topic = "File: $displayName",
                category = "File Uploaded",
                summary = "$sizeLabel • $resolvedMime"
            )
            centralBrain.recordTurnOutcome(
                queryOrPrompt = "Uploaded file $displayName ($resolvedMime, $sizeLabel)",
                replyText = textSnippet.take(200).ifBlank { "Stored $displayName safely for quick access." },
                surface = IntelligenceSurface.MAIN_CHAT,
                mediaLabel = "File: $displayName"
            )
            if (supabaseConfig.value.isConnected && phoneControlManager.isNetworkConnected() && !settingsState.value.offlineModeForced) {
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching {
                        supabaseRepository.uploadLocalFileToStorage(
                            remotePath = "users/$currentUserId/files/${destFile.name}",
                            file = destFile,
                            contentType = resolvedMime
                        )
                    }
                }
            }
            val addr = vaultRepository.getPreferredAddress()
            val previewPart = if (textSnippet.isNotBlank()) "\n\nPreview:\n```\n${textSnippet.take(450)}\n```" else ""
            val reply = "Uploaded **$displayName** ($sizeLabel • $resolvedMime), $addr. Tell me what you want me to inspect, summarize, or organize from it!$previewPart\n[ATTACH_MEDIA:$resolvedMime|$displayName|${destFile.absolutePath}]"
            postChatMessage(
                sender = MessageSender.JARVIS,
                text = reply,
                mode = JarvisMode.NORMAL,
                attachmentPath = destFile.absolutePath,
                attachmentMimeType = resolvedMime,
                attachmentLabel = displayName
            )
            speakIfUnmuted("File $displayName uploaded cleanly, $addr.")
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
            val reply = "Study reminder set for \"${pdf.title}\" at $label, ${vaultRepository.getPreferredAddress()}. I'll alert you right on time."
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
                val alert = "${vaultRepository.getPreferredAddress()}, ready to review ${pdf.title}? Your scheduled study reminder is now."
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
                        subtitle = "Snapped Note • $subjMatch",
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
                    speakIfUnmuted("I've transcribed your note and saved it in My PDFs as ${pdfItem.title}, ${vaultRepository.getPreferredAddress()}.")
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
            val addr = vaultRepository.getPreferredAddress()
            when {
                payload.streamUri != null && (payload.mimeType?.contains("pdf", true) == true ||
                    payload.streamUri.toString().lowercase().endsWith(".pdf")) -> {
                    uploadPdfUri(payload.streamUri)
                    val ask = "$addr, I saved your shared PDF to the Vault. Would you like me to set a reminder to read it later? (Say 'Remind me at 4pm' or tap My PDFs)"
                    _pimmmmBanner.value = ask
                    repository.addMessage(MessageSender.JARVIS, ask, JarvisMode.TASK)
                    speakIfUnmuted(ask)
                }
                payload.streamUri != null && (payload.mimeType?.startsWith("audio/") == true ||
                    listOf(".mp3", ".m4a", ".wav", ".ogg", ".aac", ".opus").any {
                        payload.streamUri.toString().lowercase().contains(it)
                    }) -> {
                    analyzeAudioUri(payload.streamUri)
                }
                payload.streamUri != null && payload.mimeType?.startsWith("image/") == true -> {
                    val bmp = decodeUriSafe(payload.streamUri)
                    if (bmp != null) {
                        attachImage(bmp, "Shared Image")
                        saveBitmapToMemory("Shared from another app", bmp)
                        val ask = "$addr, I saved this shared image to Memory! Would you like me to solve or explain it, or set a reminder to review it later?"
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
                    val ask = "$addr, I saved your shared text to the Vault: \"${sharedText.take(90)}\". Would you like me to summarize it or remind you to read it later?"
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

    private var automaticScreenPerceptionJob: kotlinx.coroutines.Job? = null

    fun onScreenSharePermissionResult(resultCode: Int, data: Intent?) {
        if (resultCode == Activity.RESULT_OK && data != null) {
            permissionManager.markScreenShareConsented()
            JarvisScreenShareManager.startSharing(appContext, resultCode, data)
            liveScreenEngine.startSession()
            cognitiveCoordinator.recordStage(CoreCognitiveAbility.SEE, "Started permitted live screen session", 95)
            startAutomaticScreenPerceptionLoop()
            refreshInternalBrainState()
            viewModelScope.launch {
                val msg = "Screen share is ON, ${vaultRepository.getPreferredAddress()}. I am observing your screen automatically — any questions, assignments, or schedules I detect will be saved and prepared in Management with a notification when ready."
                repository.addMessage(MessageSender.JARVIS, msg, JarvisMode.VISION)
                speakIfUnmuted(msg)
            }
        } else {
            _errorBanner.value = "Screen share permission was cancelled."
        }
    }

    private fun startAutomaticScreenPerceptionLoop() {
        automaticScreenPerceptionJob?.cancel()
        automaticScreenPerceptionJob = viewModelScope.launch(Dispatchers.IO) {
            // Wait up to ~5s for MediaProjection service startup before polling
            var waitCount = 0
            while (!isScreenSharing.value && waitCount < 10) {
                delay(500L)
                waitCount++
            }
            while (isScreenSharing.value) {
                val paused = liveScreenEngine.status.value.state == PerceptionSessionState.PAUSED
                if (!paused) {
                    val fgApp = phoneControlManager.getActiveForegroundLabel()
                    val visibleText = JarvisAccessibilityService.activeInstance?.readVisibleScreenText().orEmpty()
                    val screenBmp = JarvisScreenShareManager.captureScreenBitmap()
                    if (visibleText.isNotBlank() || screenBmp != null) {
                        processAutomaticScreenCapture(
                            visibleText = visibleText,
                            screenBitmap = screenBmp,
                            sourceLabel = fgApp.ifBlank { "Live Screen Share" }
                        )
                    }
                }
                delay(7500L)
            }
        }
    }

    suspend fun processAutomaticScreenCapture(
        visibleText: String,
        screenBitmap: Bitmap?,
        sourceLabel: String = "Live Screen Share"
    ): com.example.intelligence.ScreenCapturedAssignmentRecord? = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val trimmedText = visibleText.trim()
        val hasMeaningfulText = managementScreenEngine.isMeaningfulCapture(trimmedText, sourceLabel)
        if (trimmedText.isBlank() && screenBitmap == null) return@withContext null

        val fingerprintSeed = trimmedText.ifBlank { "bitmap_${screenBitmap?.width}x${screenBitmap?.height}_${sourceLabel}" }
        if (managementScreenEngine.isDuplicateCapture(fingerprintSeed)) return@withContext null

        // Always keep live screen observation updated across external apps so Screen Q&A works anywhere
        liveScreenEngine.recordObservation(
            foregroundApp = sourceLabel,
            visibleText = trimmedText.ifBlank { "[Captured screen frame from $sourceLabel]" },
            hasPermittedCapture = true
        )

        val strictEvent = if (trimmedText.isNotBlank()) {
            academicScheduleEngine.detectAcademicOrScheduleEvent(trimmedText, sourceLabel)
        } else null
        if (strictEvent != null) {
            academicScheduleEngine.saveAcademicScheduleEvent(strictEvent)
        }

        // Only solve & save as Assignment when strict academic assignment or explicit problem text is visible
        val isAssignmentCapture = strictEvent?.type == com.example.intelligence.AcademicScheduleType.ASSIGNMENT || hasMeaningfulText
        if (!isAssignmentCapture) return@withContext null

        var savedShotPath = ""
        if (screenBitmap != null) {
            runCatching {
                val capDir = java.io.File(appContext.filesDir, "jarvis_screen_captures").apply { if (!exists()) mkdirs() }
                val shotFile = java.io.File(capDir, "screen_${System.currentTimeMillis()}.png")
                java.io.FileOutputStream(shotFile).use { fos ->
                    screenBitmap.compress(Bitmap.CompressFormat.PNG, 90, fos)
                }
                savedShotPath = shotFile.absolutePath
            }
        }

        val profile = (profileState.value as? UiState.Success)?.data
        val isOnline = phoneControlManager.isNetworkConnected() && !settingsState.value.offlineModeForced
        val solvedDraft = buildString {
            val mathAns = if (trimmedText.isNotBlank()) JarvisMathEngine.evaluateQuery(trimmedText) else null
            if (mathAns != null) {
                appendLine("${mathAns.title}: ${mathAns.outputValue}")
                mathAns.stepByStepExplanation.forEach { appendLine("- $it") }
            } else if (isOnline && screenBitmap != null) {
                var visionOut = ""
                runCatching {
                    aiRepository.streamVisionAnalysis(
                        bitmap = screenBitmap,
                        userPrompt = "Extract any assignment questions visible on screen cleanly and provide a complete clear solution.",
                        mode = JarvisMode.STUDY,
                        memory = profile,
                        voiceStyle = settingsState.value.voiceStyle
                    ).collect { partial -> visionOut = partial }
                }
                if (visionOut.isNotBlank()) append(visionOut)
            } else if (trimmedText.isNotBlank()) {
                append(
                    JarvisOfflineBrain.buildReply(
                        userText = "Solve and explain the captured assignment cleanly:\n$trimmedText",
                        mode = JarvisMode.STUDY,
                        memory = profile,
                        weatherSummary = _gombeYolaWeather.value,
                        voiceStyle = settingsState.value.voiceStyle,
                        batteryPercent = phoneControlManager.getBatteryPercent(),
                        pdfs = pdfsState.value
                    )
                )
            }
        }.trim()

        if (trimmedText.isBlank() && solvedDraft.isBlank()) return@withContext null

        val extractedInput = trimmedText.ifBlank { solvedDraft.lines().take(5).joinToString("\n") }
        val record = managementScreenEngine.analyzeScreenCaptureText(
            rawScreenText = extractedInput,
            sourceLabel = sourceLabel,
            generatedDraftAnswer = solvedDraft,
            screenshotPath = savedShotPath
        )
        proactiveAcademicEngine.detectAndPrepare(extractedInput, sourceLabel, profile)
        val exportRes = managementScreenEngine.exportAssignmentTxtAndPdf(record.id)
        val latestRecord = managementScreenEngine.assignments.value.firstOrNull { it.id == record.id } ?: record

        if (supabaseConfig.value.isConnected && !settingsState.value.offlineModeForced) {
            runCatching {
                supabaseRepository.upsertScreenAssignmentSafe(currentUserId, latestRecord)
                if (savedShotPath.isNotBlank()) {
                    val f = java.io.File(savedShotPath)
                    if (f.exists()) {
                        supabaseRepository.uploadLocalFileToStorage("users/$currentUserId/screen_captures/${f.name}", f, "image/png")
                    }
                }
                if (exportRes.success && exportRes.pdfPath.isNotBlank()) {
                    val pdfF = java.io.File(exportRes.pdfPath)
                    if (pdfF.exists()) {
                        supabaseRepository.uploadLocalFileToStorage("users/$currentUserId/management/${pdfF.name}", pdfF, "application/pdf")
                    }
                }
            }
        }

        internalBrainManager.recordPipelineOutcome(
            command = "Auto Screen Perception ($sourceLabel)",
            stage = com.example.intelligence.AutonomousExecutionStage.SAVE,
            status = com.example.intelligence.AutonomousOutcomeStatus.COMPLETED,
            summary = "Saved original + solution (${exportRes.pdfPath.substringAfterLast('/')})"
        )
        latestRecord
    }

    private fun postManagementNotification(title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                appContext,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        runCatching {
            val mgr = appContext.getSystemService(android.app.NotificationManager::class.java) ?: return
            val channelId = "jarvis_management_ready"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = android.app.NotificationChannel(
                    channelId,
                    "JARVIS Screen & Task Results",
                    android.app.NotificationManager.IMPORTANCE_DEFAULT
                )
                mgr.createNotificationChannel(ch)
            }
            val launchIntent = Intent(appContext, com.example.MainActivity::class.java)
            val pi = android.app.PendingIntent.getActivity(
                appContext, 4096, launchIntent,
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
            )
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                android.app.Notification.Builder(appContext, channelId)
            } else {
                @Suppress("DEPRECATION")
                android.app.Notification.Builder(appContext)
            }
            val notif = builder
                .setContentTitle(title)
                .setContentText(body.take(160))
                .setSmallIcon(android.R.drawable.ic_menu_agenda)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            mgr.notify(4097, notif)
        }
    }

    fun stopScreenSharing() {
        automaticScreenPerceptionJob?.cancel()
        automaticScreenPerceptionJob = null
        JarvisScreenShareManager.stopSharing(appContext)
        liveScreenEngine.stopSession(clearHistory = false)
        cognitiveCoordinator.recordStage(CoreCognitiveAbility.ACT, "Stopped screen sharing immediately", 100)
        refreshInternalBrainState()
        viewModelScope.launch {
            val msg = "Screen share stopped immediately, ${vaultRepository.getPreferredAddress()}. Your screen is 100% private."
            postChatMessage(MessageSender.JARVIS, msg, JarvisMode.TASK)
            speakIfUnmuted(msg)
        }
    }

    fun pauseScreenPerception() {
        liveScreenEngine.pausePerception()
        _pimmmmBanner.value = "Live screen capture paused. Tap Resume whenever ready."
        refreshDigitalTwin()
    }

    fun resumeScreenPerception() {
        liveScreenEngine.resumePerception()
        _pimmmmBanner.value = "Live screen capture resumed."
        refreshDigitalTwin()
    }

    fun pauseAudioPerception() {
        audioIntelligenceEngine.pauseListening()
        speechManager.stopListening()
        _pimmmmBanner.value = "Audio perception paused."
        refreshDigitalTwin()
    }

    fun resumeAudioPerception() {
        audioIntelligenceEngine.resumeListening()
        _pimmmmBanner.value = "Audio perception resumed."
        refreshDigitalTwin()
    }

    fun stopAudioPerception() {
        audioIntelligenceEngine.stopListening()
        speechManager.stopListening()
        _pimmmmBanner.value = "Audio perception stopped."
        refreshDigitalTwin()
    }

    fun analyzeAudioUri(uri: Uri, userFocusPrompt: String = "") {
        viewModelScope.launch {
            val resolver = appContext.contentResolver
            val detectedMime = resolver.getType(uri) ?: "audio/mpeg"
            val bytes = runCatching {
                resolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            if (bytes == null) {
                _errorBanner.value = "Could not open the selected audio file."
                return@launch
            }
            val (valid, errReason) = audioIntelligenceEngine.validateAudioPayload(bytes, detectedMime)
            if (!valid) {
                _errorBanner.value = errReason ?: "Audio file cannot be processed."
                return@launch
            }
            val sourceName = uri.lastPathSegment?.substringAfterLast('/') ?: "Audio Recording"
            audioIntelligenceEngine.setState(PerceptionSessionState.ACTIVE)
            cognitiveCoordinator.recordStage(CoreCognitiveAbility.SEE, "Ingested $sourceName (${bytes.size / 1024} KB)", 92)
            _isThinking.value = true
            _streamingReply.value = ""
            try {
                val prompt = audioIntelligenceEngine.buildAudioAnalysisPrompt(userFocusPrompt)
                val profile = (profileState.value as? UiState.Success)?.data
                var rawOut = ""
                aiRepository.streamAudioIntelligenceAnalysis(
                    audioBytes = bytes,
                    mimeType = detectedMime,
                    prompt = prompt,
                    memory = profile,
                    voiceStyle = settingsState.value.voiceStyle
                ).collect { partial ->
                    rawOut = partial
                    _streamingReply.value = partial
                }
                _streamingReply.value = null
                _isThinking.value = false
                if (rawOut.isNotBlank()) {
                    val parsed = audioIntelligenceEngine.parseStructuredAnalysis(sourceName, detectedMime, rawOut)
                    val formatted = buildString {
                        append("🎙️ **Audio Intelligence: ${parsed.sourceLabel}** (${parsed.detectedLanguage})\n\n")
                        append("**Transcript:**\n${parsed.transcript}\n\n")
                        if (!parsed.englishTranslation.equals("Same as transcript", ignoreCase = true)) {
                            append("**Translation:**\n${parsed.englishTranslation}\n\n")
                        }
                        append("**Summary & Tone:**\n${parsed.summary}\n")
                        if (parsed.extractedInstructions.isNotEmpty()) {
                            append("\n**Extracted Actions:**\n")
                            parsed.extractedInstructions.forEach { append("• $it\n") }
                        }
                    }.trim()
                    val acad = proactiveAcademicEngine.detectAndPrepare("${parsed.transcript}\n${parsed.summary}", "Audio ($sourceName)", profile)
                    if (acad != null) {
                        _pimmmmBanner.value = "Detected ${acad.courseCode} assignment inside audio!"
                    }
                    postChatMessage(MessageSender.JARVIS, formatted, JarvisMode.TASK)
                    vaultRepository.logTimeline("Audio: $sourceName", "Audio Intelligence", parsed.summary.take(140))
                    speakIfUnmuted(parsed.summary)
                }
            } catch (e: CancellationException) {
                _streamingReply.value = null
                _isThinking.value = false
                throw e
            } catch (e: Exception) {
                _streamingReply.value = null
                _isThinking.value = false
                _errorBanner.value = e.localizedMessage ?: "Audio analysis failed."
            } finally {
                audioIntelligenceEngine.stopListening()
                refreshPredictiveAndProactiveInsights()
                refreshDigitalTwin()
            }
        }
    }

    fun scheduleMission(
        title: String,
        goal: String,
        priority: MissionPriority = MissionPriority.NORMAL,
        stepsRaw: List<String> = emptyList()
    ) {
        val subtasks = stepsRaw.map { it.trim() }.filter { it.isNotBlank() }.mapIndexed { idx, stepTitle ->
            MissionSubtask(
                title = stepTitle,
                actionHint = if (idx == 0) "prep" else "verify"
            )
        }
        val (mission, createdNew) = missionControlEngine.scheduleMission(
            title = title,
            goal = goal,
            priority = priority,
            subtasks = subtasks
        )
        _pimmmmBanner.value = if (createdNew) {
            "Mission scheduled: ${mission.title} (${mission.priority.label})"
        } else {
            "Mission '${mission.title}' is already active — duplicate avoided."
        }
        cognitiveCoordinator.recordStage(CoreCognitiveAbility.ACT, "Scheduled mission '${mission.title}' (new=$createdNew)", 92)
        refreshDigitalTwin()
    }

    fun pauseMission(missionId: String) {
        missionControlEngine.pauseMission(missionId)
        refreshDigitalTwin()
    }

    fun resumeMission(missionId: String) {
        missionControlEngine.resumeMission(missionId)
        refreshDigitalTwin()
    }

    fun cancelMission(missionId: String) {
        missionControlEngine.cancelMission(missionId)
        refreshDigitalTwin()
    }

    fun cycleMissionPriority(missionId: String) {
        val cur = missionControlEngine.missions.value.firstOrNull { it.id == missionId } ?: return
        val next = when (cur.priority) {
            MissionPriority.LOW -> MissionPriority.NORMAL
            MissionPriority.NORMAL -> MissionPriority.HIGH
            MissionPriority.HIGH -> MissionPriority.CRITICAL
            MissionPriority.CRITICAL -> MissionPriority.LOW
        }
        missionControlEngine.modifyMission(missionId, newPriority = next)
        refreshDigitalTwin()
    }

    fun runMissionTickNow() {
        val logs = missionControlEngine.tickMissions(maxExecutions = 2) { mission, sub ->
            val h = sub.actionHint.lowercase()
            when {
                h.contains("silent") || h.contains("dnd") -> {
                    val res = phoneControlManager.setRingerMode("Silent")
                    true to res
                }
                h.contains("study") -> {
                    true to "Study workspace prepared for ${mission.title}"
                }
                else -> true to "Completed step: ${sub.title}"
            }
        }
        if (logs.isNotEmpty()) {
            logs.forEach { vaultRepository.logAutopilotAction("Mission: $it") }
            autonomousDecisionEngine.recordOutcomeAndEvolve(
                goal = "Mission Tick",
                chosenOption = DecisionOption(label = "Priority Scheduler"),
                success = true,
                lessonLearned = logs.first()
            )
        }
        refreshDigitalTwin()
    }

    fun dismissProactiveAlert(signature: String) {
        proactivePersonalEngine.dismissAlert(signature)
    }

    fun solveAcademicAssignment(record: AcademicAssignmentRecord) {
        proactiveAcademicEngine.markSolved(record.id, "Sent to JARVIS Problem Solver")
        sendUserMessage("Solve ${record.courseCode} assignment step-by-step: ${record.questions.joinToString(" ; ")}")
    }

    fun launchConfirmedEmailDraft(draft: EmailDraftSpec) {
        val intent = CommunicationIntelligenceEngine.createMailtoIntent(draft)
        val started = runCatching { appContext.startActivity(intent) }.isSuccess
        _pimmmmBanner.value = if (started) {
            "Opened email composer for ${draft.recipientEmail.ifBlank { "recipient" }}."
        } else {
            "No email app available to handle mailto draft."
        }
    }

    fun saveCompanionWebhook(url: String, label: String) {
        val (ok, msg) = worldInteractionEngine.saveCompanionBridgeConfig(url, label)
        if (ok) _pimmmmBanner.value = msg else _errorBanner.value = msg
        refreshDigitalTwin()
    }

    fun dispatchCompanionActionWithConfirm(actionCommand: String, note: String) {
        viewModelScope.launch {
            val (ok, msg) = worldInteractionEngine.dispatchCompanionAction(
                actionCommand = actionCommand,
                payloadNote = note,
                confirmedByUser = true
            )
            if (ok) _pimmmmBanner.value = msg else _errorBanner.value = msg
            refreshDigitalTwin()
        }
    }

    fun selectContactCandidate(candidate: ContactEntryCandidate) {
        _pendingContactCandidates.value = emptyList()
        val actionType = pendingContactActionType
        val draft = pendingContactDraftBody
        viewModelScope.launch {
            val reply = when (actionType) {
                "call" -> {
                    vaultRepository.logGeneralInteraction("Call", "Called ${candidate.displayName}", "Phone", candidate.displayName)
                    phoneControlManager.callContactByName(candidate.displayName)
                }
                "email" -> {
                    phoneControlManager.openEmailDraft(
                        candidate.emailAddress.ifBlank { "" },
                        "Message from ${vaultRepository.getPreferredAddress()}",
                        draft
                    )
                }
                "messenger" -> {
                    phoneControlManager.sendMessengerMessage(candidate.displayName, draft)
                }
                "sms" -> {
                    phoneControlManager.openSmsDraft(candidate.phoneNumber, draft)
                }
                else -> {
                    vaultRepository.logGeneralInteraction("WhatsApp", "Messaged ${candidate.displayName}", "WhatsApp", candidate.displayName)
                    phoneControlManager.sendWhatsAppMessage(candidate.displayName, draft)
                }
            }
            postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK)
            speakIfUnmuted(reply)
        }
    }

    fun clearContactCandidates() {
        _pendingContactCandidates.value = emptyList()
    }

    fun auditPermissionsAndNotify() {
        val revoked = permissionManager.syncAndDetectRevokedPermissions()
        _revokedPermissionsState.value = revoked
        _permissionAuditState.value = permissionManager.syncAndDetectRevokedPermissions()
        if (revoked.isNotEmpty()) {
            val names = revoked.joinToString(", ") { it.label }
            _pimmmmBanner.value = "Notice: Revoked permissions detected ($names). Tap Controls to re-grant."
        }
    }

    private fun checkAmbientAndProximityAlerts() {
        val ambSnap = ambientAwarenessEngine.inspectDeviceSnapshot()
        _ambientSnapshotState.value = ambSnap
        if (settingsState.value.ambientAlertsEnabled) {
            val alerts = ambientAwarenessEngine.evaluateSystemAlerts(
                quietModeActive = settingsState.value.silentHudEnabled,
                lowStorageThresholdMb = 1500L
            )
            alerts.firstOrNull { settingsState.value.ambientStorageAlertsEnabled || it.category != "STORAGE" }?.let { alert ->
                _pimmmmBanner.value = "${alert.title}: ${alert.message}"
                if (alert.shouldSpeakAloud) speakIfUnmuted(alert.message)
            }
        }

        if (permissionManager.isLocationGranted()) {
            viewModelScope.launch {
                val coords = navigationLocationEngine.getBestCurrentLocation()
                if (coords != null) {
                    val triggered = navigationLocationEngine.evaluateProximityReminders(coords.latitude, coords.longitude)
                    if (triggered.isNotEmpty()) {
                        _locationRemindersState.value = navigationLocationEngine.getLocationReminders()
                        triggered.forEach { rem ->
                            val msg = "Proximity Reminder: You are near ${rem.placeLabel} — ${rem.title}"
                            _pimmmmBanner.value = msg
                            speakIfUnmuted(msg)
                            vaultRepository.logTimeline("Location Alert: ${rem.placeLabel}", "Location", rem.title)
                        }
                    }
                }
            }
        }
    }

    fun parseAndImportTimetableDocument(rawText: String): String {
        val parsed = ScheduleAndCalendarEngine.parseTimetableDocument(rawText, currentUserId)
        if (parsed.isEmpty()) {
            return "Could not detect structured classes or timetable lines. Paste text with Day, Course, Time and Venue."
        }
        viewModelScope.launch {
            parsed.forEach { entry ->
                repository.addTimetableEntry(entry.courseCode, entry.dayOfWeek, entry.timeLabel, entry.venue, entry.lecturer)
            }
            vaultRepository.logTimeline("Imported Timetable", "Timetable", "Imported ${parsed.size} classes from document/text")
        }
        val summary = "Imported ${parsed.size} classes: " + parsed.take(3).joinToString("; ") { "${it.courseCode} (${it.dayOfWeek} ${it.timeLabel})" }
        _pimmmmBanner.value = summary
        return summary
    }

    fun syncTimetableToAndroidCalendar(): String {
        val tt = (timetableState.value as? UiState.Success)?.data.orEmpty()
        val ts = (tasksState.value as? UiState.Success)?.data.orEmpty()
        val outcome = ScheduleAndCalendarEngine.syncTimetableToSystemCalendar(appContext, tt, ts)
        _pimmmmBanner.value = outcome.summaryMessage
        return outcome.summaryMessage
    }

    fun toggleReminderLeadMinute(minutes: Int) {
        val current = settingsState.value.reminderLeadMinutes.toMutableSet()
        if (current.contains(minutes)) {
            if (current.size > 1) current.remove(minutes)
        } else {
            current.add(minutes)
        }
        vaultRepository.updateSettings { it.copy(reminderLeadMinutes = current) }
    }

    fun saveNamedLocation(label: String, category: SavedPlaceCategory, address: String, lat: Double? = null, lon: Double? = null): SavedLocationPlace {
        val saved = navigationLocationEngine.saveLocation(label, category, address, lat, lon)
        _savedLocationsState.value = navigationLocationEngine.getSavedLocations()
        _pimmmmBanner.value = "Saved location: ${saved.label}"
        return saved
    }

    fun removeNamedLocation(id: String) {
        navigationLocationEngine.removeSavedLocation(id)
        _savedLocationsState.value = navigationLocationEngine.getSavedLocations()
    }

    fun addLocationReminder(title: String, placeLabel: String, lat: Double, lon: Double, radiusMeters: Float = 250f): LocationReminderItem {
        val item = navigationLocationEngine.addLocationReminder(title, placeLabel, lat, lon, radiusMeters)
        _locationRemindersState.value = navigationLocationEngine.getLocationReminders()
        _pimmmmBanner.value = "Added location reminder for ${item.placeLabel}"
        return item
    }

    fun toggleAmbientAlerts(enabled: Boolean) {
        vaultRepository.updateSettings { it.copy(ambientAlertsEnabled = enabled) }
    }

    fun toggleAmbientStorageAlerts(enabled: Boolean) {
        vaultRepository.updateSettings { it.copy(ambientStorageAlertsEnabled = enabled) }
    }

    fun toggleCrossDeviceRelay(enabled: Boolean) {
        vaultRepository.updateSettings { it.copy(crossDeviceRelayEnabled = enabled) }
    }

    fun rotateCrossDeviceSecret(): String {
        val newSecret = worldInteractionEngine.rotatePairingSecret()
        _pimmmmBanner.value = "Rotated HMAC pairing secret in Android Keystore."
        refreshDigitalTwin()
        return newSecret
    }

    fun getPairingSecretPreview(): String = worldInteractionEngine.getPairingSecretPreview()

    fun dispatchSignedCompanionAction(actionCommand: String, note: String): String {
        val (ok, msg) = kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            worldInteractionEngine.dispatchCompanionAction(
                actionCommand = actionCommand,
                payloadNote = note,
                confirmedByUser = true
            )
        }
        if (!ok && settingsState.value.crossDeviceRelayEnabled) {
            JarvisWorkScheduler.enqueueCrossDeviceCommand(appContext, actionCommand, note, confirmed = true)
        }
        _pimmmmBanner.value = msg
        refreshDigitalTwin()
        return msg
    }

    fun enqueueBackgroundResearch(query: String) {
        JarvisWorkScheduler.enqueueBackgroundResearch(appContext, query)
        _pimmmmBanner.value = "Queued background research for \"${query.take(40)}\" via WorkManager."
    }

    fun refreshPredictiveAndProactiveInsights() {
        val notifications = (notificationsState.value as? UiState.Success)?.data.orEmpty()
        val tasks = (tasksState.value as? UiState.Success)?.data.orEmpty()
        val timetable = (timetableState.value as? UiState.Success)?.data.orEmpty()
        val profile = (profileState.value as? UiState.Success)?.data

        notifications.filter { it.unread }.take(5).forEach { n ->
            proactiveAcademicEngine.detectAndPrepare("${n.senderName}: ${n.body}", n.appName, profile)
        }
        communicationEngine.triageNotifications(notifications)
        proactivePersonalEngine.evaluatePersonalSignals(
            notifications = notifications,
            tasks = tasks,
            timetable = timetable,
            assignments = proactiveAcademicEngine.assignments.value,
            batteryPercent = phoneControlManager.getBatteryPercent()
        )
        predictiveEngine.generatePredictions(
            tasks = tasks,
            expenses = expensesState.value,
            monthlyBudgetNaira = settingsState.value.monthlyBudgetNaira,
            examResults = examResultsState.value,
            sleepLogs = sleepLogsState.value,
            slowServicesCount = JarvisPerformanceEngine.getSlowOrTrippedServiceCount()
        )
    }

    fun refreshDigitalTwin() {
        _pairedBluetoothNamesState.value = worldInteractionEngine.getPairedBluetoothDeviceNames()
        val brainList = aiRepository.attachedSupabaseAiClient?.lastBrainHealth?.value.orEmpty()
        val snapshot = DigitalTwinEngine.captureSnapshot(
            permissionManager = permissionManager,
            batteryPercent = phoneControlManager.getBatteryPercent(),
            isNetworkConnected = phoneControlManager.isNetworkConnected() && !settingsState.value.offlineModeForced,
            activeForegroundApp = phoneControlManager.getActiveForegroundLabel(),
            installedAppsCount = phoneControlManager.discoverInstalledApps().size,
            autonomyLevel = settingsState.value.autonomyLevel,
            screenStatus = liveScreenEngine.status.value,
            audioState = audioIntelligenceEngine.sessionState.value,
            brainHealthList = brainList,
            missions = missionControlEngine.missions.value,
            cognitiveCoordinator = cognitiveCoordinator,
            companionWebhookConfigured = worldInteractionEngine.bridgeConfig.value.isConfigured(),
            supabaseConfigured = supabaseConfig.value.isConnected
        )
        _digitalTwinState.value = snapshot
    }

    private fun captureTwinReportText(): String {
        refreshDigitalTwin()
        val snap = _digitalTwinState.value ?: return "Digital Twin unavailable."
        return DigitalTwinEngine.formatReadableTwinReport(snap)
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
        val savedPath = runCatching {
            pdfManager.saveAttachmentBitmap(bitmap, if (isHandwritten) "note" else "chat_att").absolutePath
        }.getOrNull()
        _pendingImage.value = PendingImageAttachment(
            bitmap = bitmap,
            label = label,
            isHandwrittenNote = isHandwritten,
            savedFilePath = savedPath
        )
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
                val addr = vaultRepository.getPreferredAddress()
                val reply = if (gender == VoiceGender.FEMALE) {
                    "Voice switched to ${matchingPersona.displayLabel}, $addr. How does that sound?"
                } else {
                    "Voice switched to ${matchingPersona.displayLabel}, $addr."
                }
                postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK)
                speakIfUnmuted(reply)
            }
        }
    }

    fun startVoiceListening(onNeedPermission: () -> Unit, hasPermission: Boolean) {
        if (!hasPermission) {
            onNeedPermission()
            return
        }
        speechManager.startListeningOnceFast(
            onResult = { spoken -> sendUserMessage(spoken) },
            onError = { errMsg -> _errorBanner.value = errMsg }
        )
    }

    fun startVoiceListeningForStudy(onNeedPermission: () -> Unit, hasPermission: Boolean) {
        if (!hasPermission) {
            onNeedPermission()
            return
        }
        speechManager.startListeningOnceFast(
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
        viewModelScope.launch { postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setMobileDataControl(enable: Boolean) {
        _deviceControls.update { it.copy(mobileDataOn = enable) }
        val reply = phoneControlManager.controlMobileData(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setHotspotControl(enable: Boolean) {
        _deviceControls.update { it.copy(hotspotOn = enable) }
        val reply = phoneControlManager.controlHotspot(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setAirplaneModeControl(enable: Boolean) {
        _deviceControls.update { it.copy(airplaneModeOn = enable) }
        val reply = phoneControlManager.controlAirplaneMode(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setDataSaverControl(enable: Boolean) {
        _deviceControls.update { it.copy(dataSaverOn = enable) }
        val reply = phoneControlManager.controlDataSaver(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setEyeProtectionControl(enable: Boolean) {
        _deviceControls.update { it.copy(eyeProtectionOn = enable) }
        val reply = phoneControlManager.controlEyeProtection(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setDarkModeControl(enable: Boolean) {
        _deviceControls.update { it.copy(darkModeOn = enable) }
        val reply = phoneControlManager.controlDarkMode(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setAutoRotateControl(enable: Boolean) {
        _deviceControls.update { it.copy(autoRotateOn = enable) }
        val reply = phoneControlManager.controlAutoRotate(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setAutoBrightnessControl(enable: Boolean) {
        _deviceControls.update { it.copy(autoBrightnessOn = enable) }
        val reply = phoneControlManager.controlAutoBrightness(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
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
        viewModelScope.launch { postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setDoNotDisturbControl(enable: Boolean) {
        _deviceControls.update { it.copy(doNotDisturbOn = enable) }
        val reply = phoneControlManager.controlDoNotDisturb(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setLocationControl(enable: Boolean) {
        _deviceControls.update { it.copy(locationOn = enable) }
        val reply = phoneControlManager.controlLocation(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setNfcControl(enable: Boolean) {
        _deviceControls.update { it.copy(nfcOn = enable) }
        val reply = phoneControlManager.controlNfc(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
    }

    fun setBatterySaverControl(enable: Boolean) {
        _deviceControls.update { it.copy(batterySaverOn = enable) }
        val reply = phoneControlManager.controlBatterySaver(enable)
        _deviceControls.update { it.copy(activeActionBanner = reply) }
        viewModelScope.launch { postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK); speakIfUnmuted(reply) }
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
                val dupIdx = foundList.indexOfFirst {
                    (it.address.isNotBlank() && it.address == device.address) || it.name == device.name
                }
                if (dupIdx < 0) {
                    foundList.add(device)
                } else {
                    foundList[dupIdx] = device
                }
                val diag = phoneControlManager.diagnoseBluetoothStatus()
                _deviceControls.update {
                    it.copy(
                        discoveredDevices = foundList.toList(),
                        bluetoothDiagnostics = diag,
                        activeActionBanner = "Found ${foundList.size} Bluetooth device(s)"
                    )
                }
            }
            viewModelScope.launch { delay(4000L); _deviceControls.update { it.copy(bluetoothScanning = false) } }
        }
    }

    fun pairBluetoothDevice(nameOrAddress: String) {
        val res = phoneControlManager.pairBluetoothDeviceVerified(nameOrAddress)
        val diag = phoneControlManager.diagnoseBluetoothStatus()
        _deviceControls.update {
            it.copy(
                bluetoothDiagnostics = diag,
                activeActionBanner = res.userMessage,
                bluetoothTroubleshootingTip = if (res.success) null else res.recoverySuggestion
            )
        }
        viewModelScope.launch {
            postChatMessage(MessageSender.JARVIS, res.userMessage, JarvisMode.TASK)
            speakIfUnmuted(res.userMessage)
        }
    }

    fun connectBluetoothDevice(deviceName: String) {
        val res = phoneControlManager.connectBluetoothAudioVerified(deviceName)
        val detailed = phoneControlManager.inspectBluetoothDevicesDetailed()
        val diag = phoneControlManager.diagnoseBluetoothStatus()
        _deviceControls.update {
            it.copy(
                bluetoothOn = phoneControlManager.isBluetoothEnabled(),
                connectedDevice = if (res.success) res.target else it.connectedDevice,
                discoveredDevices = if (detailed.isNotEmpty()) detailed else it.discoveredDevices,
                bluetoothDiagnostics = diag,
                activeActionBanner = res.userMessage
            )
        }
        viewModelScope.launch {
            postChatMessage(MessageSender.JARVIS, res.userMessage, JarvisMode.TASK)
            speakIfUnmuted(res.userMessage)
        }
    }

    fun disconnectBluetoothDevice(deviceName: String) {
        val res = phoneControlManager.disconnectBluetoothAudioVerified(deviceName)
        val diag = phoneControlManager.diagnoseBluetoothStatus()
        _deviceControls.update {
            it.copy(
                connectedDevice = null,
                bluetoothDiagnostics = diag,
                activeActionBanner = res.userMessage
            )
        }
        viewModelScope.launch {
            postChatMessage(MessageSender.JARVIS, res.userMessage, JarvisMode.TASK)
            speakIfUnmuted(res.userMessage)
        }
    }

    fun runBluetoothDiagnostics() {
        val detailed = phoneControlManager.inspectBluetoothDevicesDetailed()
        val diag = phoneControlManager.diagnoseBluetoothStatus()
        _deviceControls.update {
            it.copy(
                bluetoothOn = phoneControlManager.isBluetoothEnabled(),
                discoveredDevices = if (detailed.isNotEmpty()) detailed else it.discoveredDevices,
                bluetoothDiagnostics = diag,
                activeActionBanner = "Bluetooth diagnostics updated."
            )
        }
    }

    fun shareFilesViaBluetoothOrXender(filePaths: List<String>, channel: String) {
        val res = phoneControlManager.shareFilesViaBluetoothOrNearbyVerified(filePaths, channel)
        _pimmmmBanner.value = res.userMessage
        _deviceControls.update { it.copy(activeActionBanner = res.userMessage) }
    }

    fun launchApp(appName: String) {
        val status = phoneControlManager.openExternalApp(appName)
        _deviceControls.update { it.copy(activeActionBanner = status) }
    }

    fun simulateIncomingNotification(
        appName: String = "WhatsApp",
        senderName: String = "Contact",
        body: String = "Hey, let's meet at the lecture hall"
    ) {
        phoneControlManager.pulsePimmmmNotification()
        _pimmmmBanner.value = "New $appName message from $senderName"
        viewModelScope.launch {
            speakIfUnmuted("${vaultRepository.getPreferredAddress()}, you have a new $appName message from $senderName.")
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
                        "Sent to ${draft.senderName}, ${vaultRepository.getPreferredAddress()}. Inbox clear."
                    }
                    postChatMessage(MessageSender.JARVIS, confirmText, JarvisMode.TASK)
                    speakIfUnmuted(confirmText)
                }
                .onFailure { err -> _errorBanner.value = err.localizedMessage }
        }
    }

    fun addTask(title: String, dueLabel: String = "Today") {
        viewModelScope.launch {
            repository.addTask(title, dueLabel).onFailure { _errorBanner.value = it.localizedMessage }
            JarvisPerformanceEngine.invalidateUserDataCaches()
        }
    }

    fun toggleTask(task: TaskItem) {
        viewModelScope.launch {
            if (!task.completed) {
                // Automatically delete completed task as user requested
                repository.deleteTask(task.id).onFailure { _errorBanner.value = it.localizedMessage }
            } else {
                repository.toggleTask(task.id, false).onFailure { _errorBanner.value = it.localizedMessage }
            }
            JarvisPerformanceEngine.invalidateUserDataCaches()
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            repository.deleteTask(taskId).onFailure { _errorBanner.value = it.localizedMessage }
            JarvisPerformanceEngine.invalidateUserDataCaches()
        }
    }

    fun addTimetableEntry(courseCode: String, dayOfWeek: String, timeLabel: String, venue: String, lecturer: String = "") {
        viewModelScope.launch {
            repository.addTimetableEntry(courseCode, dayOfWeek, timeLabel, venue, lecturer).onFailure { _errorBanner.value = it.localizedMessage }
            JarvisPerformanceEngine.invalidateUserDataCaches()
        }
    }

    fun deleteTimetableEntry(entryId: String) {
        viewModelScope.launch {
            repository.deleteTimetableEntry(entryId).onFailure { _errorBanner.value = it.localizedMessage }
            JarvisPerformanceEngine.invalidateUserDataCaches()
        }
    }

    fun addNote(title: String, content: String, courseCode: String = "General") {
        viewModelScope.launch {
            repository.addNote(title, content, courseCode).onFailure { _errorBanner.value = it.localizedMessage }
            JarvisPerformanceEngine.invalidateUserDataCaches()
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            repository.deleteNote(noteId).onFailure { _errorBanner.value = it.localizedMessage }
            JarvisPerformanceEngine.invalidateUserDataCaches()
        }
    }

    fun saveBitmapToMemory(caption: String, bitmap: Bitmap) {
        viewModelScope.launch {
            val base64 = encodeBitmapThumbnailBase64(bitmap)
            repository.saveImage(caption, base64).onFailure { _errorBanner.value = it.localizedMessage }
            if (supabaseConfig.value.isConnected && phoneControlManager.isNetworkConnected() && !settingsState.value.offlineModeForced) {
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching {
                        val bytes = Base64.decode(base64, Base64.DEFAULT)
                        supabaseRepository.uploadFileToStorage(
                            remotePath = "users/$currentUserId/images/mem_${System.currentTimeMillis()}.jpg",
                            bytes = bytes,
                            contentType = "image/jpeg"
                        )
                    }
                }
            }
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
                speakIfUnmuted("Supabase connected and history restored, ${vaultRepository.getPreferredAddress()}.")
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
                sleepLogs = sleepLogsState.value,
                emergencyProfile = vaultRepository.emergencyProfile.value,
                memoryItems = memoryManager.memories.value
            )
            result.onSuccess { summary ->
                _supabaseSyncState.value = summary
                speakIfUnmuted("Supabase sync complete, ${vaultRepository.getPreferredAddress()}. Everything is backed up.")
            }.onFailure { err ->
                _supabaseSyncState.value = "Sync failed: ${err.localizedMessage}"
                _errorBanner.value = "Supabase sync error: ${err.localizedMessage}"
            }
        }
    }

    suspend fun performBiweeklySupabaseBackup(forceManual: Boolean = false): Pair<Boolean, String> {
        val nowMs = System.currentTimeMillis()
        val twoWeeksMs = 14L * 24L * 60L * 60L * 1000L
        val lastBackup = vaultRepository.getLastBiweeklyBackupTime()
        if (!forceManual && lastBackup > 0L && (nowMs - lastBackup) < twoWeeksMs) {
            return true to "Biweekly Supabase backup is up to date."
        }
        val ep = vaultRepository.emergencyProfile.value
        val curSettings = settingsState.value
        val chats = (messagesState.value as? UiState.Success)?.data.orEmpty()
        val notes = (notesState.value as? UiState.Success)?.data.orEmpty()
        val images = (imagesState.value as? UiState.Success)?.data.orEmpty()
        val sandboxFiles = softwareDevEngine.listSandboxFiles()

        val payloadJson = org.json.JSONObject().apply {
            put("app", "J.A.R.V.I.S.")
            put("backupType", if (forceManual) "MANUAL_FULL" else "AUTOMATIC_BIWEEKLY")
            put("timestampMillis", nowMs)
            put("preferredAddress", curSettings.preferredAddress)
            put("monthlyBudgetNaira", curSettings.monthlyBudgetNaira)
            put("greetingStartHour", curSettings.greetingStartHour)
            put("greetingStartMinute", curSettings.greetingStartMinute)
            put("voicePersona", curSettings.voicePersona.name)
            put("emergencyProfile", org.json.JSONObject().apply {
                put("bloodGroup", ep.bloodGroup)
                put("genotype", ep.genotype)
                put("emergencyContacts", ep.emergencyContacts)
                put("emergencyPhone", ep.emergencyPhone)
                put("medicalNotes", ep.medicalNotes)
            })
            put("chatHistoryCount", chats.size)
            put("notesCount", notes.size)
            put("imagesCount", images.size)
            put("creationsCount", creationsState.value.size)
            put("verifiedAppsCount", verifiedAppsState.value.size)
            put("codingSandboxFiles", org.json.JSONArray().apply {
                sandboxFiles.take(30).forEach { sf ->
                    put(org.json.JSONObject().apply {
                        put("path", sf.relativePath)
                        put("language", sf.language)
                        put("content", sf.content.take(4000))
                    })
                }
            })
        }.toString()

        val result = supabaseRepository.syncAllData(
            userId = currentUserId,
            userEmail = userEmail,
            profile = (profileState.value as? UiState.Success)?.data,
            chats = chats,
            tasks = (tasksState.value as? UiState.Success)?.data.orEmpty(),
            timetable = (timetableState.value as? UiState.Success)?.data.orEmpty(),
            notes = notes,
            images = images,
            pdfs = pdfsState.value,
            timeline = timelineState.value,
            favourites = favouritesState.value,
            expenses = expensesState.value,
            creations = creationsState.value,
            examResults = examResultsState.value,
            sleepLogs = sleepLogsState.value,
            emergencyProfile = ep,
            backupSnapshotJson = payloadJson,
            memoryItems = memoryManager.memories.value
        )
        return result.fold(
            onSuccess = { msg ->
                vaultRepository.setLastBiweeklyBackupTime(nowMs)
                _supabaseSyncState.value = "Biweekly Supabase backup completed."
                true to "Backed up chats, pictures, notes, PDFs, coding creations, emergency ID, and settings to Supabase."
            },
            onFailure = { err ->
                false to "Supabase backup failed: ${err.localizedMessage ?: "Check connection"}"
            }
        )
    }

    // --- DIAGNOSTICS, PORTAL VAULT, CREATOR STUDIO, MONEY, GUARD, VOICE READER ---
    fun runDiagnostics() {
        refreshSpecialPermissions()
        if (!speechManager.isTtsReady()) {
            speechManager.retryInitIfNeeded(preferGoogleTts = true)
        }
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
            val (probe, brainStatuses) = JarvisPerformanceEngine.executeParallel(
                taskA = { com.example.firebase.probeLiveAppCheckToken(appContext) },
                taskB = { aiRepository.attachedSupabaseAiClient?.probeLiveBrainsHealth(verifyLiveProviders = true).orEmpty() },
                combiner = { a, b -> a to b }
            )
            val updatedBase = diagnosticsEngine.runFullCheck(
                supabaseConfig = supabaseConfig.value,
                liveAppCheckResult = probe
            )
            val refreshedIntelChecks = SelfDiagnosticEngine.buildIntelligenceChecks(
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
            val multiBrainChecks = SelfDiagnosticEngine.buildMultiBrainDiagnosticChecks(
                brainStatuses = brainStatuses,
                securityAgent = securityAgent,
                taskManager = taskManager,
                edgeDiagnostic = aiRepository.attachedSupabaseAiClient?.lastDiagnosticResult?.value
            )
            val finalReport = updatedBase.copy(checks = updatedBase.checks + refreshedIntelChecks + multiBrainChecks)
            _diagnosticReport.value = finalReport
            val missingIssuesCount = finalReport.checks.count { !it.passed }
            if (missingIssuesCount > 0) {
                val spokenGuidance = permissionManager.buildSpokenMissingPermissionGuidance(vaultRepository.getPreferredAddress())
                if (!spokenGuidance.isNullOrBlank()) {
                    speakIfUnmuted(spokenGuidance)
                }
            }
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
            _errorBanner.value = "Page had no readable text to summarize."
            return
        }
        sendUserMessage("Summarize this webpage \"$title\" clearly for me:\n${pageText.take(2500)}")
    }

    fun readNoteAloud(note: NoteItem) {
        readTextPodcast("${note.title}. ${note.content}", "Note: ${note.title}")
    }

    fun readPdfAloud(pdf: PdfVaultItem) {
        academicScheduleEngine.markTopicRecentlyViewedOrStudied("${pdf.title} ${pdf.subject}")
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
                postChatMessage(MessageSender.JARVIS, msg, JarvisMode.STUDY)
                speakIfUnmuted("Slides deck ready in Creator Studio, ${vaultRepository.getPreferredAddress()}.")
            } catch (e: Exception) {
                _streamingReply.value = null
                _isThinking.value = false
                _errorBanner.value = "Slides creation error: ${e.localizedMessage}"
            }
        }
    }

    private fun parseSlideSections(raw: String, fallbackTopic: String): List<Pair<String, String>> {
        val profile = (profileState.value as? UiState.Success)?.data
        val authorLabel = profile?.userName?.takeIf { it.isNotBlank() } ?: vaultRepository.getPreferredAddress()
        val schoolLabel = profile?.school?.takeIf { it.isNotBlank() } ?: "JARVIS Study Studio"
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
                "Slide 1: $fallbackTopic" to "Prepared for $authorLabel • $schoolLabel.",
                "Slide 2: Core Principles & Equations" to "Fundamental theory, governing equations, and key assumptions.",
                "Slide 3: Applications & Conclusion" to "Practical real-world applications and key takeaways."
            )
        }
    }

    fun createPosterImage(title: String, subtitle: String, bodyText: String) {
        viewModelScope.launch {
            val file = pdfManager.generatePosterPng(
                title = title.ifBlank { "Engineering Event" },
                subtitle = subtitle.ifBlank { "JARVIS Creator Studio" },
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
            val addr = vaultRepository.getPreferredAddress()
            val file = pdfManager.generateGraphicCardPng(
                cardType = cleanType,
                title = cleanTitle,
                subtitle = cleanSub,
                bodyText = bodyText.ifBlank { "Engineered with precision and style for $addr." }
            )
            _lastCreationBitmapPath.value = file.absolutePath
            vaultRepository.addCreation(cleanTitle, "Card PNG ($cleanType)", file.absolutePath)
            vaultRepository.logTimeline("Designed $cleanType: $cleanTitle", "Studio", "Custom graphic card PNG created")
            val msg = "Designed your $cleanType \"$cleanTitle\" and saved it to Studio!\n[STUDIO_IMG:${file.absolutePath}]"
            postChatMessage(MessageSender.JARVIS, msg, JarvisMode.TASK, hasImage = true)
            _pimmmmBanner.value = "$cleanType PNG saved in Studio!"
            speakIfUnmuted("Your $cleanType is ready and saved in Studio, $addr.")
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
        val addr = vaultRepository.getPreferredAddress()
        if (JarvisResearchClassifier.isBareImageGenRequest(rawPrompt)) {
            viewModelScope.launch {
                val ask = "Sure, $addr. What would you like me to create? Tell me the subject, style (e.g., photorealistic, anime, futuristic cyberpunk, blueprint, watercolor), and colors or mood."
                postChatMessage(MessageSender.JARVIS, ask, JarvisMode.VISION)
                speakIfUnmuted(ask)
            }
            return
        }
        val cleanPrompt = rawPrompt
            .replace(Regex("^(?:please\\s+|jarvis[,\\s]*)?(?:generate|create|make|draw|paint|design|render)\\s+(?:an?\\s+)?(?:ai\\s+)?(?:image|picture|photo|pic|artwork|illustration|portrait|logo|avatar|wallpaper|sketch)\\s*(?:of|for)?\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleanPrompt.isBlank()) {
            viewModelScope.launch {
                val ask = "What should the image show, $addr? Describe the subject, style, and mood."
                postChatMessage(MessageSender.JARVIS, ask, JarvisMode.VISION)
                speakIfUnmuted(ask)
            }
            return
        }

        viewModelScope.launch {
            if (settingsState.value.offlineModeForced) {
                val msg = "Offline Mode is ON, $addr. Disable Offline Mode (tap Offline pill or say 'Go online') to generate live AI artwork, or tap 'Design Card' for instant 100% offline graphic cards."
                postChatMessage(MessageSender.JARVIS, msg, JarvisMode.TASK)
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
                if (supabaseConfig.value.isConnected) {
                    viewModelScope.launch(Dispatchers.IO) {
                        runCatching {
                            supabaseRepository.uploadLocalFileToStorage(
                                remotePath = "users/$currentUserId/studio/${outFile.name}",
                                file = outFile,
                                contentType = "image/png"
                            )
                        }
                    }
                }
                val captionText = detailOrError?.let { "\n$it" }.orEmpty()
                val msg = "Here is the AI image I generated for \"$cleanPrompt\", $addr!$captionText\n[STUDIO_IMG:${outFile.absolutePath}]"
                postChatMessage(MessageSender.JARVIS, msg, JarvisMode.VISION, hasImage = true)
                speakIfUnmuted("Your image for $cleanPrompt is ready, $addr. Say refine image if you want any edits.")
            } else {
                val errMsg = detailOrError ?: "Image generation failed."
                _errorBanner.value = errMsg
                postChatMessage(
                    MessageSender.JARVIS,
                    "$addr, Image Studio couldn't generate that right now: $errMsg",
                    JarvisMode.TASK
                )
            }
        }
    }

    fun refineImageWithInstruction(instruction: String, explicitImagePath: String? = null) {
        val addr = vaultRepository.getPreferredAddress()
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
                val hint = "$addr, attach a photo or generate an image first, then tell me how you want to refine or edit it."
                postChatMessage(MessageSender.JARVIS, hint, JarvisMode.TASK)
                speakIfUnmuted(hint)
            }
            return
        }

        viewModelScope.launch {
            if (settingsState.value.offlineModeForced) {
                val msg = "Offline Mode is active, $addr. Say 'Go online' so I can connect to refine that image."
                postChatMessage(MessageSender.JARVIS, msg, JarvisMode.TASK)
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
                val msg = "Done, $addr! Here is your refined image ($cleanInstruction):$captionText\n[STUDIO_IMG:${outFile.absolutePath}]"
                postChatMessage(MessageSender.JARVIS, msg, JarvisMode.VISION, hasImage = true)
                speakIfUnmuted("Your refined image is ready, $addr.")
            } else {
                val errMsg = detailOrError ?: "Image refinement failed."
                _errorBanner.value = errMsg
                postChatMessage(
                    MessageSender.JARVIS,
                    "$addr, I couldn't refine that image right now: $errMsg",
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
            subtitle = "Exported from J.A.R.V.I.S. Conversation",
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
        viewModelScope.launch { postChatMessage(MessageSender.JARVIS, msg, JarvisMode.TASK); speakIfUnmuted(msg) }
    }

    fun setAlarmCommand(hour24: Int, minute: Int, label: String = "J.A.R.V.I.S. Alarm") {
        val msg = phoneControlManager.setAlarm(hour24, minute, label)
        _deviceControls.update { it.copy(activeActionBanner = msg) }
        viewModelScope.launch { postChatMessage(MessageSender.JARVIS, msg, JarvisMode.TASK); speakIfUnmuted(msg) }
    }

    fun setTimerCommand(seconds: Int, label: String = "Study Timer") {
        val msg = phoneControlManager.setTimer(seconds, label)
        _deviceControls.update { it.copy(activeActionBanner = msg) }
        viewModelScope.launch { postChatMessage(MessageSender.JARVIS, msg, JarvisMode.TASK); speakIfUnmuted(msg) }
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
        viewModelScope.launch { postChatMessage(MessageSender.JARVIS, msg, JarvisMode.TASK); speakIfUnmuted(msg) }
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
        _pimmmmBanner.value = "Emergency medical ID & SOS contacts saved internally."
        if (!settingsState.value.offlineModeForced && phoneControlManager.isNetworkConnected()) {
            triggerSupabaseSync()
        }
    }

    private var sosCountdownJob: Job? = null

    fun triggerSosAlert() {
        val ep = vaultRepository.emergencyProfile.value
        val userMem = (profileState.value as? UiState.Success)?.data ?: com.example.model.UserProfileMemory()
        sosCountdownJob?.cancel()
        emergencyEngine.armCountdown(seconds = 5, contactLabel = ep.emergencyContacts.ifBlank { ep.emergencyPhone })
        refreshCommandCentre()
        _pimmmmBanner.value = "SOS armed (5s countdown) — tap Cancel SOS anytime to abort."

        sosCountdownJob = viewModelScope.launch {
            for (sec in 5 downTo 1) {
                emergencyEngine.tickCountdown(sec)
                refreshCommandCentre()
                delay(1_000L)
            }
            val receipt = emergencyEngine.executeVerifiedSosWorkflow(
                profile = ep,
                userProfile = userMem,
                confirmedNow = true
            )
            refreshCommandCentre()
            _pimmmmBanner.value = receipt.honestStatusReport
        }
    }

    fun cancelSosAlert() {
        sosCountdownJob?.cancel()
        sosCountdownJob = null
        val receipt = emergencyEngine.cancelEmergency()
        refreshCommandCentre()
        _pimmmmBanner.value = receipt.honestStatusReport
    }

    // --- NIGHT REVIEW (9 PM) ---
    fun triggerNightReview(speakAloud: Boolean = true) {
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        vaultRepository.markNightReviewDone(todayKey)
        val profile = (profileState.value as? UiState.Success)?.data
        val addr = vaultRepository.getPreferredAddress()
        val userName = profile?.userName?.takeIf { it.isNotBlank() } ?: addr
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

        val reviewText = "Good evening, $userName, time for your night review! Today you completed $completedToday tasks, " +
            "with $remainingTasks tasks remaining. $scheduleSnippet. Rest well tonight, $addr — tomorrow we continue!"

        _activeMode.value = JarvisMode.NIGHT_REVIEW
        vaultRepository.logTimeline(
            topic = "Night Review",
            category = "Review",
            summary = "Completed $completedToday tasks, $remainingTasks left"
        )
        viewModelScope.launch {
            postChatMessage(MessageSender.JARVIS, reviewText, JarvisMode.NIGHT_REVIEW)
            if (speakAloud) speakIfUnmuted(reviewText)
        }
    }

    fun checkClassReminder() {
        val nowMs = System.currentTimeMillis()
        val pruned = vaultRepository.pruneExpiredLocalTimetableEntries(nowMs)
        pruned.forEach { removed ->
            viewModelScope.launch {
                repository.deleteTimetableEntry(removed.id)
            }
        }
        val firestoreTimetable = (timetableState.value as? UiState.Success)?.data.orEmpty()
        val timetable = (firestoreTimetable + vaultRepository.getCachedTimetableSnapshot())
            .distinctBy { "${it.courseCode.lowercase()}|${it.dayOfWeek.lowercase()}|${it.timeLabel.lowercase()}" }
            .filterNot { it.expiresAtMillis in 1..nowMs }
        if (timetable.isEmpty()) return
        val settings = settingsState.value
        val alerts = ScheduleAndCalendarEngine.evaluateDueReminders(
            timetable = timetable,
            leadMinutesSet = settings.reminderLeadMinutes,
            firedKeys = remindedClassKeys,
            nowMillis = nowMs
        )
        if (alerts.isNotEmpty()) {
            vaultRepository.saveFiredReminderKeys(remindedClassKeys)
            alerts.forEach { alert ->
                _pimmmmBanner.value = alert.detailMessage
                speakIfUnmuted(alert.detailMessage)
                viewModelScope.launch {
                    postChatMessage(MessageSender.JARVIS, alert.detailMessage, JarvisMode.TASK)
                }
            }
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
            "CBT Exam Mode activated for $targetCourse: ${questions.size} questions, ${initialSeconds / 60} mins timer started. Good luck, ${vaultRepository.getPreferredAddress()}."
        } else {
            "Teacher Mode ready for $targetCourse ($topic • ${questions.size} Qs). Let's get started!"
        }
        speakIfUnmuted(intro)

        if (isExamMode) startExamTimer()
    }

    fun generateAiMockExam(courseCode: String, questionCount: Int) {
        viewModelScope.launch {
            _isThinking.value = true
            _streamingReply.value = "Generating ${questionCount}-question CBT Exam for $courseCode..."
            val raw = aiRepository.generateCbtQuestionsJson(courseCode, questionCount, (profileState.value as? UiState.Success)?.data)
            val parsed = parseAiQuestionsJson(raw, courseCode)
            _streamingReply.value = null
            _isThinking.value = false
            if (parsed.size >= 5) {
                examTimerJob?.cancel()
                val secs = parsed.size * 35
                _quizState.value = QuizState(
                    courseCode = courseCode,
                    topic = "AI Generated Practice Set",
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
                speakIfUnmuted("AI Mock Exam ready for $courseCode with ${parsed.size} questions, ${vaultRepository.getPreferredAddress()}.")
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
        val addr = vaultRepository.getPreferredAddress()
        val feedbackSummary = if (passed) {
            "Excellent work, $addr! You scored $score out of $total in ${current.courseCode}."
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

        speakIfUnmuted("Exam submitted, $addr. You scored $score over $total.")
        viewModelScope.launch {
            postChatMessage(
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
            val saved = memoryManager.saveMemory(category, key, content, source = "user_manual")
            if (supabaseConfig.value.isConnected && !settingsState.value.offlineModeForced) {
                viewModelScope.launch(Dispatchers.IO) {
                    supabaseRepository.syncMemoryItems(currentUserId, listOf(saved))
                }
            }
            refreshInternalBrainState()
        }.onFailure { _errorBanner.value = it.localizedMessage }
    }

    fun updateUserMemory(id: String, category: MemoryCategory, key: String, content: String) {
        val ok = memoryManager.updateMemory(id, category, key, content)
        if (!ok) {
            _errorBanner.value = "Failed to update memory. Check content and try again."
        } else {
            val updated = memoryManager.memories.value.firstOrNull { it.id == id }
            if (updated != null && supabaseConfig.value.isConnected && !settingsState.value.offlineModeForced) {
                viewModelScope.launch(Dispatchers.IO) {
                    supabaseRepository.syncMemoryItems(currentUserId, listOf(updated))
                }
            }
        }
    }

    fun deleteUserMemory(id: String) {
        memoryManager.deleteMemory(id)
        refreshInternalBrainState()
        if (supabaseConfig.value.isConnected && !settingsState.value.offlineModeForced) {
            viewModelScope.launch(Dispatchers.IO) {
                supabaseRepository.deleteRemoteMemory(currentUserId, id)
            }
        }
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
            postChatMessage(
                sender = MessageSender.USER,
                text = displayUserText,
                mode = detectedMode,
                hasImage = pendingImg != null || (screenQuery && isScreenSharing.value),
                attachmentPath = pendingImg?.savedFilePath.orEmpty(),
                attachmentMimeType = if (pendingImg != null) "image/png" else "",
                attachmentLabel = pendingImg?.label.orEmpty()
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

            executeUserTurnPipeline(
                text = text,
                effectiveAiPrompt = effectiveAiPrompt,
                detectedMode = detectedMode,
                screenQuery = screenQuery,
                activity = activity
            )
        }
    }

    fun editAndResendMessage(messageId: String, editedText: String, activity: Activity? = null) {
        val clean = JarvisSpeechManager.normalizeSpokenTranscript(editedText).trim()
        if (clean.isEmpty()) return
        val detectedMode = detectMood(clean)
        _activeMode.value = detectedMode
        viewModelScope.launch {
            val currentList = _activeChatMessages.value
            val idx = currentList.indexOfFirst { it.id == messageId }
            if (idx >= 0) {
                val editedItem = currentList[idx].copy(text = clean, mood = detectedMode.name, isEdited = true)
                _activeChatMessages.value = currentList.subList(0, idx) + editedItem
                persistCurrentSessionToVault()
            }
            runCatching { repository.updateAndTruncateAfterMessage(messageId, clean, detectedMode) }
            val screenQuery = isScreenQuestionPrompt(clean)
            executeUserTurnPipeline(
                text = clean,
                effectiveAiPrompt = clean,
                detectedMode = detectedMode,
                screenQuery = screenQuery,
                activity = activity
            )
        }
    }

    private suspend fun executeUserTurnPipeline(
        text: String,
        effectiveAiPrompt: String,
        detectedMode: JarvisMode,
        screenQuery: Boolean,
        activity: Activity?
    ) {
            lastUserSpeechContext = text
            val currentAddr = vaultRepository.getPreferredAddress()

            // -0a. Universal Voice Typing & Live Field Editing ("start voice typing", "dictate ...", "delete that sentence", "replace X with Y")
            val voiceTypingReply = com.example.intelligence.UniversalVoiceTypingEngine.tryHandleAccessibilityVoiceTyping(
                rawInput = text,
                preferredAddress = currentAddr
            )
            if (voiceTypingReply != null) {
                postChatMessage(MessageSender.JARVIS, voiceTypingReply, JarvisMode.TASK)
                speakIfUnmuted(voiceTypingReply)
                return
            }

            // -0b. Unified WhatsApp & Multi-Channel Messaging (Inline RemoteInput reply, dictate, voice edit, disambiguation, confirm gate)
            val whatsappReply = whatsappCoordinator.handleConversationalMessagingTurn(
                rawInput = text,
                preferredAddress = currentAddr,
                phoneControlManager = phoneControlManager,
                recentNames = buildRecentContactNames(),
                onInteractionLogged = { cat, sum, tgt ->
                    vaultRepository.logGeneralInteraction(cat, sum, cat, tgt)
                }
            )
            if (whatsappReply != null) {
                postChatMessage(MessageSender.JARVIS, whatsappReply, JarvisMode.TASK)
                speakIfUnmuted(whatsappReply)
                return
            }

            // -0c. Parse Address Correction ("call me ...", "don't call me boss")
            val newPreferredAddr = memoryManager.parsePreferredAddressRequest(text)
            if (newPreferredAddr != null) {
                vaultRepository.setPreferredAddress(newPreferredAddr)
                memoryManager.recordExplicitCorrection("User requested to be addressed as $newPreferredAddr")
                val reply = "Understood. I will address you as $newPreferredAddr from now on across all surfaces."
                postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK)
                speakIfUnmuted(reply)
                return
            }

            // -0d. Self-Diagnostic Command ("run a complete diagnostic on yourself")
            val lowerText = text.lowercase()
            if (lowerText.contains("diagnostic") && (lowerText.contains("complete") || lowerText.contains("yourself") || lowerText.contains("audit"))) {
                val audit = com.example.intelligence.JarvisSelfUnderstandingEngine.runSelfDiagnosticAudit(appContext)
                val reply = "JARVIS Self-Diagnostic Report (${audit.scorePercent}% Operational):\n${audit.summaryText}"
                postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK)
                speakIfUnmuted(reply)
                return
            }

            // -0e. Conversational UI Layout Control (diagnostic box placement & rollback)
            if (lowerText.contains("undo layout") || lowerText.contains("revert layout") || lowerText.contains("restore layout")) {
                val rolledBack = rollbackUiLayoutConfig()
                val reply = if (rolledBack) {
                    "Reverted your last interface layout adjustment, ${vaultRepository.getPreferredAddress()}."
                } else {
                    "No previous layout change is available to undo yet, ${vaultRepository.getPreferredAddress()}."
                }
                postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK)
                speakIfUnmuted(reply)
                return
            }
            if ((lowerText.contains("diagnostic") || lowerText.contains("status banner")) &&
                (lowerText.contains("move") || lowerText.contains("hide") || lowerText.contains("remove") ||
                    lowerText.contains("show") || lowerText.contains("pin"))
            ) {
                val showInChat = (lowerText.contains("show") || lowerText.contains("pin")) &&
                    !lowerText.contains("hide") && !lowerText.contains("remove") && !lowerText.contains("settings")
                val showInSettings = !(lowerText.contains("hide") && lowerText.contains("settings"))
                updateUiLayoutConfig { cfg ->
                    cfg.copy(
                        showDiagnosticBannerInChat = showInChat,
                        showDiagnosticInSettings = showInSettings
                    )
                }
                val reply = if (showInChat) {
                    "Pinned the live diagnostic banner in the main chat view, ${vaultRepository.getPreferredAddress()}."
                } else {
                    "Moved the diagnostic banner out of main chat into Settings -> Diagnostics, ${vaultRepository.getPreferredAddress()}. Say 'undo layout' anytime to revert."
                }
                postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK)
                speakIfUnmuted(reply)
                return
            }

            // -0f. Conversational Inventory, Lab Tools, Test Suites & Project Map routing
            when (val labCmd = labIntelligenceEngine.tryHandleConversationalCommand(text)) {
                is com.example.intelligence.inventory.LabChatCommandResult.HandledReply -> {
                    labCmd.shouldOpenInventoryTab?.let { _requestedInventoryDestination.value = it }
                    postChatMessage(MessageSender.JARVIS, labCmd.replyText, JarvisMode.TASK)
                    speakIfUnmuted(labCmd.replyText)
                    return
                }
                com.example.intelligence.inventory.LabChatCommandResult.NotInventoryCommand -> Unit
            }

            // -0g. Internalized Privacy, Preferences, Medical/SOS, Security Audits & Supabase Backup/Restore Commands
            val internalReply = handleInternalizedPreferenceOrSecurityCommand(text)
            if (internalReply != null) {
                postChatMessage(MessageSender.JARVIS, internalReply, JarvisMode.TASK)
                speakIfUnmuted(internalReply)
                return
            }

            // -0h. Connected Internal Brain & Autonomous State Management (Natural-language only, zero Settings buttons)
            refreshInternalBrainState()
            val brainCmd = internalBrainManager.tryHandleBrainCommand(
                rawInput = text,
                preferredAddress = vaultRepository.getPreferredAddress(),
                onAutonomousToggled = { enabled ->
                    val targetMode = if (enabled) {
                        com.example.intelligence.ExecutionOperatingMode.AUTHORIZED_AUTONOMOUS
                    } else {
                        com.example.intelligence.ExecutionOperatingMode.ACTIVE_FOREGROUND
                    }
                    intelligenceOrchestrator.operatingMode = targetMode
                    if (enabled) {
                        vaultRepository.updateSettings { it.copy(autopilotEnabled = true) }
                        if (permissionManager.isMicGranted()) {
                            runCatching { JarvisBackgroundService.notifyAppForegroundState(appContext, true) }
                        }
                    }
                    refreshInternalBrainState()
                    refreshCommandCentre()
                }
            )
            if (brainCmd.handled) {
                postChatMessage(MessageSender.JARVIS, brainCmd.reply, JarvisMode.TASK)
                speakIfUnmuted(brainCmd.reply)
                return
            }

            // -0i. Natural-Language Memory Save / Forget / Delete with Supabase sync
            val lowerMemCmd = text.lowercase().trim()
            if (lowerMemCmd.startsWith("forget memory ") || lowerMemCmd.startsWith("delete memory ") ||
                lowerMemCmd.startsWith("forget that ")
            ) {
                val query = text.replace(Regex("^(?:forget memory about|forget memory|delete memory about|delete memory|forget that)\\s*", RegexOption.IGNORE_CASE), "").trim()
                val removed = memoryManager.forgetMatchingMemories(query)
                val addr = vaultRepository.getPreferredAddress()
                val memReply = if (removed.isNotEmpty()) {
                    if (supabaseConfig.value.isConnected && !settingsState.value.offlineModeForced) {
                        viewModelScope.launch(Dispatchers.IO) {
                            removed.forEach { supabaseRepository.deleteRemoteMemory(currentUserId, it.id) }
                        }
                    }
                    refreshInternalBrainState()
                    "Removed ${removed.size} matching memory item(s) locally and queued Supabase sync, $addr."
                } else {
                    "I didn't find any saved memory matching \"$query\", $addr."
                }
                postChatMessage(MessageSender.JARVIS, memReply, JarvisMode.TASK)
                speakIfUnmuted(memReply)
                return
            }

            // -1a. Multi-Candidate Contact Selection ("1", "first one", candidate name, or "cancel")
            val contactCandidates = _pendingContactCandidates.value
            if (contactCandidates.isNotEmpty()) {
                val l = text.lowercase().trim()
                if (l in setOf("cancel", "stop", "nevermind", "no")) {
                    _pendingContactCandidates.value = emptyList()
                    postChatMessage(MessageSender.JARVIS, "Cancelled contact selection.", JarvisMode.TASK)
                    return
                }
                val chosen = when {
                    l == "1" || l.startsWith("1.") || l.contains("first") -> contactCandidates.getOrNull(0)
                    l == "2" || l.startsWith("2.") || l.contains("second") -> contactCandidates.getOrNull(1)
                    l == "3" || l.startsWith("3.") || l.contains("third") -> contactCandidates.getOrNull(2)
                    else -> contactCandidates.firstOrNull { l.contains(it.displayName.lowercase()) }
                }
                if (chosen != null) {
                    selectContactCandidate(chosen)
                    return
                }
            }

            // -1b. Silent Pending Contact Clarification ("Did you mean Imam?")
            pendingContactClarification?.let { (actionType, suggestedName) ->
                val l = text.lowercase().trim()
                pendingContactClarification = null
                if (l == "yes" || l == "yeah" || l == "yep" || l == "correct" || l.contains("yes")) {
                    val reply = executeClarifiedContactAction(actionType, suggestedName)
                    postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK)
                    speakIfUnmuted(reply)
                    return
                } else if (l == "no" || l == "cancel") {
                    postChatMessage(MessageSender.JARVIS, "Got it. Tell me the name.", JarvisMode.TASK)
                    return
                }
            }

            val normalizedPipelineText = ContextAndNluEngine.normalizeNaturalText(text)
            val lower = normalizedPipelineText.lowercase(Locale.ROOT).trim()

            // Reminder Acknowledgment ("I know", "I carried it")
            if (lower in setOf("i know", "i already know", "i carried it", "noted", "got it")) {
                val ackReply = academicScheduleEngine.acknowledgeActiveReminders()
                postChatMessage(MessageSender.JARVIS, ackReply, JarvisMode.NORMAL)
                speakIfUnmuted(ackReply)
                return
            }

            // Quick live notification voice actions
            if (lower in setOf("open it", "open notification", "open the notification", "open message", "open the message")) {
                val opened = JarvisNotificationListenerService.tryOpenLatestNotification()
                val reply = if (opened != null) "Opened notification from ${opened.senderOrTitle}, ${vaultRepository.getPreferredAddress()}."
                else "No active notification to open, ${vaultRepository.getPreferredAddress()}."
                postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK)
                speakIfUnmuted(reply)
                return
            }

            if (lower in setOf("delete it", "clear notification", "dismiss it", "dismiss notification", "clear alert")) {
                val dismissed = JarvisNotificationListenerService.dismissLatestNotification()
                val reply = if (dismissed) "Dismissed the latest notification, ${vaultRepository.getPreferredAddress()}."
                else "No notification found to dismiss, ${vaultRepository.getPreferredAddress()}."
                postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK)
                speakIfUnmuted(reply)
                return
            }

            if (lower in setOf("ignore it", "ignore notification", "ignore")) {
                val reply = "Ignored, ${vaultRepository.getPreferredAddress()}."
                postChatMessage(MessageSender.JARVIS, reply, JarvisMode.NORMAL)
                speakIfUnmuted(reply)
                return
            }

            if (lower.startsWith("reply the new message") || lower.startsWith("reply new message") ||
                (lower.startsWith("reply ") && (lower.contains("saying") || lower.contains("say") || lower.contains("that")))) {
                val replyText = text.replace(Regex("^(?:please\\s+)?reply(?:\\s+(?:the|to|a)?\\s*(?:new|latest)?\\s*(?:whatsapp)?\\s*(?:message|notification)?)?\\s+(?:and\\s+say|saying|that|:)?\\s*", RegexOption.IGNORE_CASE), "").trim()
                if (replyText.isNotBlank()) {
                    val inlineRes = JarvisNotificationListenerService.replyToLatestNotification(appContext, replyText)
                    val reply = if (inlineRes != null && inlineRes.success) {
                        inlineRes.userMessage
                    } else {
                        val opened = JarvisNotificationListenerService.tryOpenLatestNotification()
                        if (opened != null) {
                            phoneControlManager.typeIntoFocusedField(replyText)
                            "Typed and replied \"$replyText\" to ${opened.senderOrTitle}, ${vaultRepository.getPreferredAddress()}!"
                        } else "Could not reply without an active notification, ${vaultRepository.getPreferredAddress()}."
                    }
                    postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK)
                    speakIfUnmuted(reply)
                    return
                }
            }

            // Background task creation & auto deletion
            if (lower.startsWith("set a task for ") || lower.startsWith("set a task ") ||
                lower.startsWith("set task for ") || lower.startsWith("set task ") ||
                lower.contains("put this in our task") || lower.contains("put this in out task") ||
                lower.contains("put this in my task") || lower.startsWith("add task ") ||
                lower.matches(Regex("^(?:add|put|save|create)\\s+.+?\\s+to\\s+(?:our|out|my|the)?\\s*tasks?$"))
            ) {
                val taskTitle = text
                    .replace(Regex("^(?:jarvis[,\\s]*)?(?:set\\s+(?:a\\s+)?task(?:\\s+for)?|put\\s+this\\s+in\\s+(?:our|out|my)\\s+task(?:s)?(?:\\s+to\\s+be\\s+done\\s+later)?|add\\s+task|(?:add|put|save|create))\\s*", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("\\s+to\\s+(?:our|out|my|the)?\\s*tasks?$", RegexOption.IGNORE_CASE), "")
                    .trim()
                    .ifBlank { "Task to be done later" }
                addTask(taskTitle, "Today")
                val reply = "Added \"$taskTitle\" to your tasks, ${vaultRepository.getPreferredAddress()}. I will remind you later and delete it once completed!"
                postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK)
                speakIfUnmuted(reply)
                return
            }

            if (lower.contains("task is done") || lower.contains("mark task done") || lower.startsWith("complete task ")) {
                val targetTitle = text.replace(Regex("^(?:jarvis[,\\s]*)?(?:task\\s+is\\s+done|mark\\s+task\\s+(?:done|completed)|complete\\s+task)\\s*", RegexOption.IGNORE_CASE), "").trim()
                val currentTasks = (tasksState.value as? UiState.Success)?.data.orEmpty()
                val target = if (targetTitle.isNotBlank()) currentTasks.firstOrNull { it.title.contains(targetTitle, ignoreCase = true) } else currentTasks.firstOrNull()
                val reply = if (target != null) {
                    deleteTask(target.id)
                    "Task \"${target.title}\" completed and deleted automatically, ${vaultRepository.getPreferredAddress()}!"
                } else "No matching task found to mark done, ${vaultRepository.getPreferredAddress()}."
                postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK)
                speakIfUnmuted(reply)
                return
            }

            // Universal typing command
            if (lower.startsWith("type this ") || lower.startsWith("jarvis type this ")) {
                val toType = text.replace(Regex("^(?:jarvis[,\\s]*)?type\\s+this\\s+", RegexOption.IGNORE_CASE), "").trim()
                phoneControlManager.typeIntoFocusedField(toType)
                val reply = "Typed \"$toType\" into the active text field, ${vaultRepository.getPreferredAddress()}!"
                postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK)
                speakIfUnmuted(reply)
                return
            }

            // Lock screen / Off phone
            if (lower.contains("off my phone") || lower.contains("lock my phone") || lower == "lock screen" || lower == "lock phone" || lower == "lock the phone" || lower == "lock") {
                val lockMsg = phoneControlManager.lockDeviceScreen()
                postChatMessage(MessageSender.JARVIS, lockMsg, JarvisMode.TASK)
                speakIfUnmuted(lockMsg)
                return
            }

            // Unlock screen
            if (lower.contains("unlock my phone") || lower.contains("unlock phone") || lower == "unlock" || lower.contains("wake screen") || lower.contains("wake phone")) {
                val unlockMsg = phoneControlManager.wakeOrUnlockScreen()
                postChatMessage(MessageSender.JARVIS, unlockMsg, JarvisMode.TASK)
                speakIfUnmuted(unlockMsg)
                return
            }

            // Data usage check
            if (lower.contains("data") && (lower.contains("spend") || lower.contains("spent") || lower.contains("usage") || lower.contains("how much"))) {
                val usageMsg = phoneControlManager.getFormattedDataUsage()
                postChatMessage(MessageSender.JARVIS, usageMsg, JarvisMode.TASK)
                speakIfUnmuted(usageMsg)
                return
            }

            // Bluetooth earbuds connect
            if (lower.contains("connect") && (lower.contains("earbud") || lower.contains("bud") || lower.contains("headphone") || lower.contains("headset") || lower.contains("airpod") || lower.contains("bluetooth"))) {
                val targetDev = text.substringAfter("connect to", text.substringAfter("connect", "earbuds")).trim()
                val connectRes = phoneControlManager.connectBluetoothAudioVerified(targetDev)
                postChatMessage(MessageSender.JARVIS, connectRes.userMessage, JarvisMode.TASK)
                speakIfUnmuted(connectRes.userMessage)
                return
            }

            // Contact number lookup
            if ((lower.startsWith("what is ") || lower.startsWith("what's ") || lower.startsWith("find ") || lower.startsWith("search ") || lower.startsWith("get ")) && lower.contains("number")) {
                val lookupMsg = phoneControlManager.lookupContactPhoneNumber(text)
                postChatMessage(MessageSender.JARVIS, lookupMsg, JarvisMode.TASK)
                speakIfUnmuted(lookupMsg)
                return
            }

            // Open Chrome and log into website / school portal
            if (lower.contains("portal") || lower.startsWith("open chrome and log into ") || lower.startsWith("open chrome and login to ") || lower.startsWith("login ") || lower.startsWith("log in ")) {
                val portal = if (lower.contains("portal")) {
                    "school portal"
                } else {
                    text.replace(Regex("^open\\s+chrome\\s+and\\s+log\\s*(?:in|into)\\s+(?:to\\s+)?", RegexOption.IGNORE_CASE), "").trim()
                }
                val url = if (portal.startsWith("http")) portal else "https://portal.myuniversity.edu"
                phoneControlManager.openUrlInBrowser(url)
                val reply = "Opened Chrome for $portal. I will assist you with logging in securely, ${vaultRepository.getPreferredAddress()}!"
                postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK)
                speakIfUnmuted(reply)
                return
            }

            // Send / draft email
            if (lower == "send email" || lower == "send an email" || lower == "draft email" || lower == "draft an email") {
                phoneControlManager.openEmailDraft("", "", "")
                val reply = "Opened your phone email composer ready for your message, ${vaultRepository.getPreferredAddress()}."
                postChatMessage(MessageSender.JARVIS, reply, JarvisMode.TASK)
                speakIfUnmuted(reply)
                return
            }

            // 0. Check Zero-Anger Provocation Dramatic Comedy Engine
            val provocationReply = JarvisPersonalityEngine.handleProvocation(text, vaultRepository.getPreferredAddress())
            if (provocationReply != null) {
                postChatMessage(MessageSender.JARVIS, provocationReply, JarvisMode.JIST)
                speakIfUnmuted(provocationReply)
                return
            }

            // 0b. LEARN V2 Voice / Chat Command & Setup Wizard (Study, Quiz, Test, Exam)
            val learnReply = learnCoordinator.tryHandleVoiceOrChatLearnCommand(text)
            if (learnReply != null) {
                postChatMessage(MessageSender.JARVIS, learnReply, JarvisMode.STUDY)
                speakIfUnmuted(learnReply)
                return
            }

            // 0b-2. Pending Plan & Multi-Action Confirmation Resolution via Natural Language
            val pendingQueue = _pendingConfirmationQueue.value.ifEmpty { listOfNotNull(_pendingConfirmation.value) }
            if (pendingQueue.isNotEmpty()) {
                val resolution = ContextAndNluEngine.resolveConfirmationAgainstPending(text, pendingQueue)
                if (resolution.matchedPending != null) {
                    if (resolution.isApprove) {
                        approvePendingConfirmation(resolution.matchedPending.id)
                        return
                    } else if (resolution.isReject) {
                        dismissPendingConfirmation(resolution.matchedPending.id)
                        return
                    }
                } else if (resolution.ambiguityPrompt != null) {
                    postChatMessage(MessageSender.JARVIS, resolution.ambiguityPrompt, JarvisMode.TASK)
                    speakIfUnmuted(resolution.ambiguityPrompt)
                    return
                }
            }

            // 0b-3. Shared Intelligence Core (Intent, Coreference, Corrections, Session Context, Capabilities)
            val priorChatTurns = SharedIntelligenceCore.chatRecordsToTurns(
                (messagesState.value as? UiState.Success)?.data.orEmpty()
            )
            val sharedAnalysis = SharedIntelligenceCore.analyzeTurn(
                surface = IntelligenceSurface.MAIN_CHAT,
                rawInput = text,
                sessionTurns = priorChatTurns,
                memoryManager = memoryManager,
                pdfs = pdfsState.value,
                currentMode = detectedMode,
                isOnline = phoneControlManager.isNetworkConnected(),
                offlineForced = settingsState.value.offlineModeForced,
                supabaseConfigured = aiRepository.attachedSupabaseAiClient?.isConfigured() == true,
                lastEdgeDiagnostic = aiRepository.attachedSupabaseAiClient?.lastDiagnosticResult?.value
            )

            // 0c. Central Intelligence Orchestrator (5 Brains, 8 Helper Agents, Security, Task Lifecycle, Multi-Step Plans, Self-Diagnostics)
            var intelligenceAddendum = ""
            var dispatchPlan: OrchestrationDispatchPlan? = null
            when (
                val orchestratorOutcome = intelligenceOrchestrator.processCommandAsync(
                    rawInput = text,
                    autonomyLevel = settingsState.value.autonomyLevel,
                    hasActivePdfOrStudyTopic = pdfsState.value.isNotEmpty() || learnCoordinator.activeStudySession.value != null,
                    onOpenStudyWorkspace = {
                        learnCoordinator.openRoute(com.example.model.LearnRoute.STUDY)
                        "Opened Study workspace in Learn tab."
                    },
                    onRunFullDiagnosticsText = { liveStatuses ->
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
                        SelfDiagnosticEngine.formatUnifiedDiagnosticReport(
                            intelChecks = intelOnly,
                            brainStatuses = liveStatuses,
                            changelog = HelperAgentsEngine.SYSTEM_CHANGELOG,
                            securitySummary = securityAgent.buildAuditSummary(),
                            edgeDiagnostic = aiRepository.attachedSupabaseAiClient?.lastDiagnosticResult?.value
                        )
                    }
                )
            ) {
                is OrchestratorOutcome.ExecutedReply -> {
                    vaultRepository.logGeneralInteraction(orchestratorOutcome.categoryTag, orchestratorOutcome.replyText.take(90), "System", text.take(40))
                    postChatMessage(MessageSender.JARVIS, orchestratorOutcome.replyText, JarvisMode.TASK)
                    if (orchestratorOutcome.speakAloud) {
                        speakIfUnmuted(orchestratorOutcome.replyText)
                    }
                    return
                }
                is OrchestratorOutcome.NeedsConfirmation -> {
                    queuePendingConfirmation(orchestratorOutcome.pending)
                    postChatMessage(MessageSender.JARVIS, orchestratorOutcome.displayMessage, JarvisMode.TASK)
                    speakIfUnmuted(orchestratorOutcome.displayMessage)
                    return
                }
                is OrchestratorOutcome.ClarifyFirst -> {
                    postChatMessage(MessageSender.JARVIS, orchestratorOutcome.question, JarvisMode.NORMAL)
                    speakIfUnmuted(orchestratorOutcome.question)
                    return
                }
                is OrchestratorOutcome.DelegateToReasoningAi -> {
                    intelligenceAddendum = orchestratorOutcome.reasoningContextAddendum
                    dispatchPlan = orchestratorOutcome.dispatchPlan
                    _orchestratorStatusText.value = dispatchPlan?.statusBannerText
                }
            }

            // 0d. General Context Memory Pronoun Resolution ("play it", "open it again", "continue it", "call him back", "send it to him")
            resolvePronounContextCommand(text)?.let { pronounReply ->
                postChatMessage(MessageSender.JARVIS, pronounReply, JarvisMode.TASK)
                speakIfUnmuted(pronounReply)
                return
            }

            // 0e. Autonomous Cross-Surface Actions: Voice self-mod, Device Admin, Contact save, Screen/Audio translate, PDF-to-Study, Sandbox code, Temporal recall & Worker AI proposals
            val autoOutcome = com.example.intelligence.JarvisAutonomousActionRouter.tryExecute(
                context = appContext,
                rawInput = text,
                preferredAddress = vaultRepository.getPreferredAddress(),
                centralBrain = centralBrain,
                phoneControlManager = phoneControlManager,
                vaultRepository = vaultRepository
            )
            if (autoOutcome.handled) {
                autoOutcome.voiceGenderChangedTo?.let { setVoiceGender(it, announce = false) }
                postChatMessage(MessageSender.JARVIS, autoOutcome.replyText, JarvisMode.TASK)
                speakIfUnmuted(autoOutcome.replyText)
                return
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
                postChatMessage(MessageSender.JARVIS, summaryLine, JarvisMode.TASK)
                speakIfUnmuted(summaryLine)
                vaultRepository.logGeneralInteraction("Multi-Task", summaryLine, "System", chainedParts.firstOrNull().orEmpty())
                if (aiSubParts.isNotEmpty()) {
                    runAiChatStream(aiSubParts.joinToString(" and "), JarvisMode.NORMAL)
                }
                return
            }

            // 1b. Check PDF commands
            val pdfReply = tryHandlePdfCommand(text)
            if (pdfReply) return

            // 2. Check Assignment PDF Maker & Semester Timetable Builder
            if (isAssignmentPdfRequest(text)) {
                generateAssignmentPdf(text)
                return
            }
            if (isSemesterTimetableRequest(text)) {
                generateAndSaveSemesterTimetable(text)
                return
            }

            // 2b. Check AI Image Refinement / AI Image Generation / Graphic Card Designer
            if (JarvisResearchClassifier.isImageRefineRequest(text)) {
                refineImageWithInstruction(text)
                return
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
                ).trim().ifBlank { "JARVIS $cardType" }
                val addr = vaultRepository.getPreferredAddress()
                createGraphicCard(cardType, cleanTitle.take(48), "J.A.R.V.I.S. Graphic Studio", "Crafted specially for $addr.")
                return
            }
            if (JarvisResearchClassifier.isImageGenRequest(text)) {
                generateAiImage(text)
                return
            }

            // 3. Check local phone/app/music/video/call/control/task/shortcut commands
            val handledLocally = tryHandleLocalCommand(text, activity)
            if (handledLocally != null) {
                if (handledLocally == JarvisTalkPolicy.SILENT_SENTINEL) {
                    return
                }
                vaultRepository.logGeneralInteraction("Task", handledLocally.take(90), "", text.take(40))
                postChatMessage(MessageSender.JARVIS, handledLocally, JarvisMode.TASK)
                // If asking for silent contact clarification ("Did you mean ...?"), do NOT speak aloud
                if (!handledLocally.startsWith("Did you mean ")) {
                    speakIfUnmuted(handledLocally)
                }
                return
            }

            // 4. Screen share vision / live screen intelligence session context
            val isScreenRelated = screenQuery || isExplicitScreenMention(text) || isScreenSharing.value
            if (isScreenRelated) {
                val lowerScreen = text.lowercase()
                val addr = vaultRepository.getPreferredAddress()
                if (lowerScreen.contains("pause screen")) {
                    pauseScreenPerception()
                    val msg = "Live screen perception paused, $addr. Tap Resume anytime."
                    postChatMessage(MessageSender.JARVIS, msg, JarvisMode.TASK)
                    speakIfUnmuted(msg)
                    return
                }
                if (lowerScreen.contains("resume screen")) {
                    resumeScreenPerception()
                    val msg = "Live screen perception resumed, $addr."
                    postChatMessage(MessageSender.JARVIS, msg, JarvisMode.VISION)
                    speakIfUnmuted(msg)
                    return
                }

                val isPaused = isScreenSharing.value && liveScreenEngine.status.value.state == PerceptionSessionState.PAUSED
                val screenBmp = if (isScreenSharing.value && !isPaused) JarvisScreenShareManager.captureScreenBitmap() else null
                val visibleText = if (!isPaused) JarvisAccessibilityService.activeInstance?.readVisibleScreenText().orEmpty() else ""

                if (visibleText.isNotBlank()) {
                    liveScreenEngine.recordObservation(
                        foregroundApp = phoneControlManager.getActiveForegroundLabel(),
                        visibleText = visibleText,
                        hasPermittedCapture = true
                    )
                    proactiveAcademicEngine.detectAndPrepare(visibleText, "Live Screen", (profileState.value as? UiState.Success)?.data)
                }

                if (screenBmp != null) {
                    cognitiveCoordinator.recordStage(CoreCognitiveAbility.SEE, "Captured active screen frame for $text", 92)
                    runVisionStream(screenBmp, liveScreenEngine.buildSessionContextPrompt(text), detectedMode, isScreenCapture = true)
                    return
                } else if (visibleText.isNotBlank() || liveScreenEngine.sessionHistory.value.isNotEmpty()) {
                    val sessionPrompt = liveScreenEngine.buildSessionContextPrompt(text)
                    runAiChatStream(sessionPrompt, detectedMode)
                    return
                } else if (isScreenSharing.value) {
                    val promptWithScreen = if (isPaused) {
                        "Live Screen Sharing is currently PAUSED. Ask the user to resume screen perception if they want a fresh capture, or help with: \"$text\"."
                    } else {
                        "Live Screen Sharing is active. The user asks: \"$text\". Analyze what is visible and explain step by step with patient teacher clarity."
                    }
                    runAiChatStream(promptWithScreen, detectedMode)
                    return
                } else if (isExplicitScreenMention(text)) {
                    val guideMsg = "$addr, I am ready to read and analyze your screen! Tap 'Share My Screen With Jarvis' in the chat header or Learn tab so I can see every equation, diagram, chat, or PDF. In the meantime, tell me the question or topic and I will solve and explain it step-by-step right now."
                    postChatMessage(MessageSender.JARVIS, guideMsg, JarvisMode.TASK)
                    speakIfUnmuted(guideMsg)
                    return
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
                postChatMessage(MessageSender.JARVIS, replyText, detectedMode)
                speakIfUnmuted(replyText)
                vaultRepository.logTimeline(topic = mathResult.title, category = "Academic Computation", summary = mathResult.outputValue)
                return
            }

            // 4.6. Ask concise clarification on genuinely incomplete/ambiguous stems before invoking search or LLM
            if (sharedAnalysis.intentKind == JarvisIntentKind.AMBIGUOUS_OR_INCOMPLETE && sharedAnalysis.clarificationQuestion != null) {
                postChatMessage(MessageSender.JARVIS, sharedAnalysis.clarificationQuestion, JarvisMode.NORMAL)
                speakIfUnmuted(sharedAnalysis.clarificationQuestion)
                return
            }

            // 5. Check Deep Online Research & Live Web Search (Tavily + Serper + Cohere -> DDG/Wiki/OpenAlex)
            val isCasualOrGreeting = sharedAnalysis.isGreeting || sharedAnalysis.isCasualTurn
            val isDeepResearch = !isCasualOrGreeting && !sharedAnalysis.isCorrection &&
                (JarvisResearchClassifier.needsOnlineResearch(text) || (dispatchPlan?.shouldUseWebResearch == true))
            if (!isCasualOrGreeting && (isDeepResearch || isWebSearchOrUrlPrompt(text))) {
                runLiveWebSearch(text, isDeepResearch = isDeepResearch)
                return
            }

            val ideaKnowledgeAddendum = if (!isCasualOrGreeting) {
                centralBrain.ideasEngine.buildPromptKnowledgeAddendum(
                    text,
                    memoryManager.retrieveRelevantMemories(text, maxItems = 4)
                )
            } else ""

            val combinedIntelligenceAddendum = listOf(
                sharedAnalysis.promptAddendum,
                ideaKnowledgeAddendum,
                intelligenceAddendum
            )
                .filter { it.isNotBlank() }
                .joinToString("\n\n")

            // 6. Unified Multi-Brain AI Routing (Groq fast / OpenRouter deep reasoning/coding/planning / Gemini failover)
            runAiChatStream(
                userText = effectiveAiPrompt,
                mode = detectedMode,
                intelligenceContextAddendum = combinedIntelligenceAddendum,
                preferredBrain = if (isCasualOrGreeting) BrainId.GROQ else (dispatchPlan?.primaryBrain ?: BrainId.GROQ),
                dispatchPlan = dispatchPlan,
                sharedAnalysis = sharedAnalysis
            )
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
                val msg = "Done, ${vaultRepository.getPreferredAddress()}! I set a reminder for \"${targetPdf.title}\" at $label. I'll alert you."
                postChatMessage(MessageSender.JARVIS, msg, JarvisMode.TASK)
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
            val addr = vaultRepository.getPreferredAddress()
            _activeMode.value = JarvisMode.STUDY
            _isThinking.value = true
            _streamingReply.value = "Writing your assignment and generating A4 PDF document, $addr..."
            try {
                val profile = (profileState.value as? UiState.Success)?.data
                val bodyText = aiRepository.generateAssignmentText(request, profile)
                val cleanTitle = request
                    .replace(Regex("^(jarvis|please|write|make|create|assignment|for me|pdf|,)+", RegexOption.IGNORE_CASE), "")
                    .trim()
                    .ifBlank { "Academic Assignment" }
                    .take(65)
                val subtitleLabel = listOfNotNull(
                    profile?.school?.takeIf { it.isNotBlank() },
                    "Prepared by J.A.R.V.I.S."
                ).joinToString(" • ")

                val generated = pdfManager.generatePdfFromText(
                    title = cleanTitle,
                    subtitle = subtitleLabel,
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
                postChatMessage(
                    sender = MessageSender.JARVIS,
                    text = msg,
                    mode = JarvisMode.STUDY,
                    attachmentPath = pdfItem.filePath,
                    attachmentMimeType = "application/pdf",
                    attachmentLabel = pdfItem.title
                )
                speakIfUnmuted("Assignment complete, $addr. I built the ${pdfItem.pageCount}-page PDF and saved it in My PDFs.")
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

    fun generateAndSaveSemesterTimetable(request: String = "Create a complete semester study timetable") {
        viewModelScope.launch {
            val addr = vaultRepository.getPreferredAddress()
            _isThinking.value = true
            _streamingReply.value = "Building your semester timetable..."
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
                    val course = obj.optString("courseCode").ifBlank { "COURSE ${i + 1}" }
                    val day = obj.optString("dayOfWeek").ifBlank { "Monday" }
                    val time = obj.optString("timeLabel").ifBlank { "8:00 AM" }
                    val venue = obj.optString("venue").ifBlank { "Lecture Theatre" }
                    val lec = obj.optString("lecturer").ifBlank { "Course Lecturer" }
                    repository.addTimetableEntry(course, day, time, venue, lec)
                    addedSummary.add("• $course — $day $time @ $venue ($lec)")
                }
                vaultRepository.logTimeline(
                    topic = "Semester Timetable Built",
                    category = "Timetable",
                    summary = "Generated & saved ${addedSummary.size} timetable classes"
                )
                _streamingReply.value = null
                _isThinking.value = false
                val msg = "✅ Built and saved ${addedSummary.size} semester classes to your Timetable, $addr:\n${addedSummary.joinToString("\n")}"
                postChatMessage(MessageSender.JARVIS, msg, JarvisMode.TASK)
                speakIfUnmuted("Your semester timetable is ready and saved, $addr.")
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
            "search ", "google ", "check portal", "exam timetable", "check my result",
            "latest news", "news today", "match score", "live score", "score yesterday",
            "fuel price", "petrol price", "price of", "weather", "find past questions",
            "find youtube", "youtube video", "summarize this link", "search online",
            "check online", "find online", "today's rate", "dollar rate"
        )
        return cues.any { lower.contains(it) }
    }

    private suspend fun runLiveWebSearch(userText: String, isDeepResearch: Boolean = false) {
        val addr = vaultRepository.getPreferredAddress()
        if (settingsState.value.offlineModeForced) {
            val offlineMsg = "$addr, Offline Mode is active right now, so I kept Mobile Data OFF. Say 'Go online' (or tap the Offline pill above) whenever you want me to search the internet for \"$userText\"."
            postChatMessage(MessageSender.JARVIS, offlineMsg, JarvisMode.TASK)
            speakIfUnmuted(offlineMsg)
            return
        }

        _activeMode.value = JarvisMode.SEARCH
        _isThinking.value = true

        val (hasNet, wasAutoActivated) = ensureOnlineConnectionIfAllowed("Web Research")
        if (!hasNet) {
            _streamingReply.value = null
            _isThinking.value = false
            val offlineGuide = "I tried turning on Mobile Data to search \"$userText\" online, $addr, but internet isn't connected yet. Unlock WRITE_SECURE_SETTINGS via ADB once or tap Mobile Data ON, and I'll run the research."
            postChatMessage(MessageSender.JARVIS, offlineGuide, JarvisMode.TASK)
            speakIfUnmuted(offlineGuide)
            return
        }

        _orchestratorStatusText.value = if (isDeepResearch) {
            "Research Agent querying Tavily, Serper & Cohere..."
        } else {
            "Research Agent searching live web..."
        }
        _streamingReply.value = ""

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
                    title = "Open-Meteo Live Weather",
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
            val relevantMemories = memoryManager.retrieveRelevantMemoriesSemantic(userText, maxItems = 5)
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
            _orchestratorStatusText.value = null
            _isThinking.value = false
            if (latestReply.isNotBlank()) {
                memoryManager.extractAndSaveMemories(userText, latestReply)
                vaultRepository.logTimeline(
                    topic = if (isDeepResearch) "Deep Research: ${userText.take(55)}" else "Web Search: ${userText.take(60)}",
                    category = "Web Search",
                    summary = "Researched online (${webAgent.lastSearchBrainsSummary}) across ${researchBundle.searchResults.size} source(s)"
                )
                postChatMessage(MessageSender.JARVIS, latestReply, JarvisMode.SEARCH)
                speakIfUnmuted(latestReply)
            }
            releaseTemporaryDataIfIdle(wasAutoActivated, "Online Research")
        } catch (e: Exception) {
            _streamingReply.value = null
            _orchestratorStatusText.value = null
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
        intelligenceContextAddendum: String = "",
        preferredBrain: BrainId = BrainId.GROQ,
        dispatchPlan: OrchestrationDispatchPlan? = null,
        sharedAnalysis: SharedTurnAnalysis? = null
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

        val resolvedAnalysis = sharedAnalysis ?: SharedIntelligenceCore.analyzeTurn(
            surface = IntelligenceSurface.MAIN_CHAT,
            rawInput = userText,
            sessionTurns = SharedIntelligenceCore.chatRecordsToTurns(history),
            memoryManager = memoryManager,
            pdfs = pdfsState.value,
            currentMode = mode,
            isOnline = phoneControlManager.isNetworkConnected(),
            offlineForced = settingsState.value.offlineModeForced,
            supabaseConfigured = aiRepository.attachedSupabaseAiClient?.isConfigured() == true,
            lastEdgeDiagnostic = aiRepository.attachedSupabaseAiClient?.lastDiagnosticResult?.value,
            skipAutoCorrectionSave = true
        )

        val (dropJoke, jokeKey, jokePrompt) = evaluateDailyJokeRule(userText, mode, memory)

        // Instant Unified Central Brain path when offline or Offline Mode is forced (zero timeout/hang)
        if (settingsState.value.offlineModeForced || !phoneControlManager.isNetworkConnected()) {
            _orchestratorStatusText.value = null
            val unifiedCtx = centralBrain.prepareUnifiedContext(
                surface = IntelligenceSurface.MAIN_CHAT,
                rawInput = userText,
                sessionTurns = SharedIntelligenceCore.chatRecordsToTurns(history),
                currentMode = mode,
                isOnline = false,
                offlineForced = settingsState.value.offlineModeForced,
                supabaseConfigured = aiRepository.attachedSupabaseAiClient?.isConfigured() == true,
                tasks = tasks,
                timetableOverride = timetable,
                pdfsOverride = pdfsState.value,
                isFocusOrQuietActive = attentionFocusEngine.state.value.profile != com.example.intelligence.FocusModeProfile.NORMAL,
                focusLabel = attentionFocusEngine.state.value.profile.label,
                skipAutoCorrectionSave = true
            )
            val centralReply = centralBrain.processLocalUnifiedTurn(
                ctx = unifiedCtx,
                sessionTurns = SharedIntelligenceCore.chatRecordsToTurns(history),
                batteryPercent = phoneControlManager.getBatteryPercent(),
                weatherSummary = _gombeYolaWeather.value,
                voiceStyle = settingsState.value.voiceStyle
            )
            centralBrain.recordTurnOutcome(userText, centralReply.replyText, centralReply.outcomeStatus)
            postChatMessage(MessageSender.JARVIS, centralReply.replyText, centralReply.suggestedMode)
            speakIfUnmuted(centralReply.replyText)
            return
        }

        val allowCache = !resolvedAnalysis.isGreeting && !resolvedAnalysis.isCasualTurn &&
            !resolvedAnalysis.isCorrection && resolvedAnalysis.coreference == null
        // Semantic cache check for reusable queries
        val cacheKey = "chat_${mode.name}_${userText.trim().lowercase()}"
        if (allowCache && JarvisPerformanceEngine.isCacheableQuery(userText)) {
            val cached = JarvisPerformanceEngine.getCachedResponse(cacheKey)
            if (cached != null) {
                _orchestratorStatusText.value = null
                postChatMessage(MessageSender.JARVIS, cached, mode)
                speakIfUnmuted(cached)
                return
            }
        }

        val trackedTask = if (dispatchPlan != null && (dispatchPlan.isPlanningGoal || dispatchPlan.isCodingTask)) {
            taskManager.createTask(
                title = userText.take(64),
                goal = userText,
                assignedAgents = dispatchPlan.helperAgents,
                initialState = AgentTaskLifecycleState.RUNNING
            )
        } else null

        _orchestratorStatusText.value = if (resolvedAnalysis.isGreeting) {
            "JARVIS replying..."
        } else {
            dispatchPlan?.statusBannerText ?: "Routing via ${preferredBrain.displayName}..."
        }
        _isThinking.value = true
        _streamingReply.value = ""

        try {
            var latestReply = ""
            val (earlierRecap, relevantMemoriesSummary, generalSummary) = JarvisPerformanceEngine.executeParallel3(
                taskA = { if (resolvedAnalysis.isGreeting) "" else memoryManager.buildSummarizedConversationRecap(history) },
                taskB = {
                    if (resolvedAnalysis.isGreeting || (resolvedAnalysis.isCasualTurn && resolvedAnalysis.intentKind != JarvisIntentKind.MEMORY_QUERY)) {
                        ""
                    } else {
                        val lookup = resolvedAnalysis.coreference?.resolvedTopic?.takeIf { it.isNotBlank() } ?: userText
                        val rel = memoryManager.retrieveRelevantMemoriesSemantic(lookup, maxItems = 6)
                        memoryManager.formatMemoriesForPrompt(rel)
                    }
                },
                taskC = {
                    if (resolvedAnalysis.isGreeting) ""
                    else vaultRepository.generalMemory.value.take(12).joinToString("\n") {
                        "- [${it.category}] ${it.summary}${if (it.appName.isNotBlank()) " (${it.appName})" else ""}"
                    }
                },
                combiner = { a, b, c -> Triple(a, b, c) }
            )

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
                preferSupabaseBrain = true,
                intelligenceContextAddendum = intelligenceContextAddendum.ifBlank { resolvedAnalysis.promptAddendum },
                preferredBrain = preferredBrain
            ).collect { partial ->
                latestReply = partial
                _streamingReply.value = partial
            }

            _streamingReply.value = null
            _orchestratorStatusText.value = null
            _isThinking.value = false

            if (latestReply.isNotBlank()) {
                val userName = memory?.userName?.takeIf { it.isNotBlank() } ?: vaultRepository.getPreferredAddress()
                val validatedReply = QualityControlGate.validateAndRefine(
                    candidateReply = latestReply,
                    analysis = resolvedAnalysis,
                    userName = userName
                ) {
                    generateIntelligentFallbackReply(userText, mode, memory, tasks, timetable, resolvedAnalysis)
                }
                if (trackedTask != null) {
                    taskManager.transitionTask(
                        taskId = trackedTask.id,
                        newState = AgentTaskLifecycleState.COMPLETED,
                        agent = dispatchPlan?.helperAgents?.firstOrNull() ?: HelperAgentType.REASONING,
                        brainUsed = preferredBrain,
                        logMessage = "Completed orchestration response via ${aiRepository.activeStudyBrainLabel.value}",
                        resultSummary = validatedReply.take(240)
                    )
                }
                if (dropJoke && jokeKey != null && memory != null) {
                    repository.recordJokeUsedToday(jokeKey, memory.jokesUsedToday, memory.lastJokeDate)
                }
                if (!resolvedAnalysis.isGreeting) {
                    centralBrain.recordTurnOutcome(userText, validatedReply)
                }
                vaultRepository.logGeneralInteraction(
                    category = if (mode == JarvisMode.STUDY) "Study Q&A" else "Chat Q&A",
                    summary = "Q: ${userText.take(50)} -> ${validatedReply.take(55)}",
                    appName = "Chat",
                    targetName = userText.take(30)
                )
                if (mode == JarvisMode.STUDY || (userText.length > 18 && !resolvedAnalysis.isGreeting)) {
                    vaultRepository.logTimeline(
                        topic = userText.take(70),
                        category = if (mode == JarvisMode.STUDY) "Study Session" else "Chat",
                        summary = validatedReply.take(160)
                    )
                }
                postChatMessage(MessageSender.JARVIS, validatedReply, mode)
                speakIfUnmuted(validatedReply)
                if (allowCache && JarvisPerformanceEngine.isCacheableQuery(userText)) {
                    JarvisPerformanceEngine.putCachedResponse(cacheKey, validatedReply)
                }
            } else {
                if (trackedTask != null) {
                    taskManager.transitionTask(
                        taskId = trackedTask.id,
                        newState = AgentTaskLifecycleState.FAILED,
                        agent = HelperAgentType.SYSTEM,
                        logMessage = "AI reply empty; falling back to local engine"
                    )
                }
                val fallback = generateIntelligentFallbackReply(userText, mode, memory, tasks, timetable, resolvedAnalysis)
                postChatMessage(MessageSender.JARVIS, fallback, mode)
                speakIfUnmuted(fallback)
            }
        } catch (e: CancellationException) {
            _streamingReply.value = null
            _orchestratorStatusText.value = null
            _isThinking.value = false
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Unified AI stream encountered issue, replying with intelligent engine", e)
            _streamingReply.value = null
            _orchestratorStatusText.value = null
            _isThinking.value = false
            if (trackedTask != null) {
                taskManager.transitionTask(
                    taskId = trackedTask.id,
                    newState = AgentTaskLifecycleState.FAILED,
                    agent = HelperAgentType.SYSTEM,
                    logMessage = e.localizedMessage ?: "AI stream exception"
                )
            }
            val fallback = generateIntelligentFallbackReply(userText, mode, memory, tasks, timetable, resolvedAnalysis)
            postChatMessage(MessageSender.JARVIS, fallback, mode)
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
                if (isScreenCapture) {
                    liveScreenEngine.recordObservation(
                        foregroundApp = phoneControlManager.getActiveForegroundLabel(),
                        visibleText = prompt,
                        aiSummary = latestReply.take(400),
                        hasPermittedCapture = true
                    )
                    proactiveAcademicEngine.detectAndPrepare(latestReply, "Live Screen Vision", memory)
                }
                vaultRepository.logTimeline(
                    topic = if (isScreenCapture) "Live Screen Share Help" else "Vision Scan",
                    category = "Vision",
                    summary = prompt.take(90)
                )
                centralBrain.recordTurnOutcome(
                    queryOrPrompt = prompt.take(90),
                    replyText = latestReply.take(260),
                    surface = IntelligenceSurface.MAIN_CHAT,
                    mediaLabel = if (isScreenCapture) "Live Screen Capture" else "Image / Photo"
                )
                postChatMessage(MessageSender.JARVIS, latestReply, mode)
                speakIfUnmuted(latestReply)
            } else {
                val fallback = generateIntelligentScreenFallback(prompt, isScreenCapture)
                postChatMessage(MessageSender.JARVIS, fallback, mode)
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
            postChatMessage(MessageSender.JARVIS, fallback, mode)
            speakIfUnmuted(fallback)
        }
    }

    private fun generateIntelligentFallbackReply(
        userText: String,
        mode: JarvisMode,
        memory: UserProfileMemory?,
        tasks: List<TaskItem>,
        timetable: List<TimetableEntry>,
        sharedAnalysis: SharedTurnAnalysis? = null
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
        relevantMemories = if (sharedAnalysis?.isGreeting == true) emptyList() else memoryManager.retrieveRelevantMemories(userText, maxItems = 5),
        recentMessages = (messagesState.value as? UiState.Success)?.data.orEmpty(),
        surface = IntelligenceSurface.MAIN_CHAT,
        memoryManager = memoryManager,
        precomputedAnalysis = sharedAnalysis
    )

    private fun generateIntelligentScreenFallback(prompt: String, isScreenCapture: Boolean): String {
        val visibleText = JarvisAccessibilityService.activeInstance?.readVisibleScreenText().orEmpty()
        val addr = vaultRepository.getPreferredAddress()

        if (visibleText.isNotBlank()) {
            val lines = visibleText.lines().map { it.trim() }.filter { it.isNotBlank() }
            val preview = lines.take(6).joinToString("\n• ")
            return "$addr, here is what I observe directly on your screen:\n• $preview\n\n" +
                "Analysis:\n" +
                "- Subject / Header: ${lines.firstOrNull() ?: "Active display"}\n" +
                "- Content Summary: ${lines.take(3).joinToString("; ")}\n" +
                "Let me know if you would like me to solve this equation, draft a response, or explain this topic in detail."
        }

        return "$addr, I'm monitoring your screen. To capture high-resolution diagrams and equations, please ensure Screen Share is active by tapping 'SHARE' in the header. If there is a specific problem, past question, or document on screen, ask me and I will solve it step by step."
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
            SharedIntelligenceCore.isGreeting(lower) ||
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

    private suspend fun tryHandleLocalCommand(rawText: String, activity: Activity?): String? {
        val text = ContextAndNluEngine.normalizeNaturalText(rawText)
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
        val addr = vaultRepository.getPreferredAddress()
        if (lower == "go offline" || lower == "offline mode" || lower == "enable offline mode" || lower == "switch to offline") {
            toggleOfflineModeForced(true)
            return centralBrain.formatActionOutcome(JarvisActionKind.SYSTEM_MODE, "offline_on", true, preferredAddress = addr)
        }
        if (lower == "go online" || lower == "online mode" || lower == "disable offline mode" || lower == "switch to online") {
            toggleOfflineModeForced(false)
            return centralBrain.formatActionOutcome(JarvisActionKind.SYSTEM_MODE, "offline_off", true, preferredAddress = addr)
        }
        if (lower == "autopilot on" || lower == "enable autopilot") {
            toggleAutopilot(true)
            return centralBrain.formatActionOutcome(JarvisActionKind.SYSTEM_MODE, "autopilot_on", true, preferredAddress = addr)
        }
        if (lower == "autopilot off" || lower == "disable autopilot") {
            toggleAutopilot(false)
            return centralBrain.formatActionOutcome(JarvisActionKind.SYSTEM_MODE, "autopilot_off", true, preferredAddress = addr)
        }
        if (lower.contains("autopilot status") || lower.contains("system consciousness") || lower.contains("phone consciousness")) {
            val sc = _systemConsciousness.value
            return "System Consciousness Report, $addr: Mode=${if (sc.offlineModeForced) "OFFLINE" else if (sc.isOnline) "ONLINE" else "IDLE"}, Foreground=${sc.activeForegroundApp}, Data=${if (sc.mobileDataOn) "ON" else "OFF"}, Wi-Fi=${if (sc.wifiOn) "ON" else "OFF"}, BT=${if (sc.bluetoothOn) "ON" else "OFF"}, Last Autopilot: ${sc.lastAutopilotAction}."
        }

        // 0c. Diagnostics Shortcut (only when explicitly requested, never "what is diagnostic testing")
        if (!isPureKnowledgeOrMathQuestion && (lower.contains("diagnostic") || lower.contains("system check") || lower.contains("test all"))) {
            runDiagnostics()
            val rep = _diagnosticReport.value
            return if (rep != null) {
                "Diagnostic finished: ${rep.passedCount}/${rep.totalCount} checks passed. Check the diagnostic report screen for details."
            } else "Diagnostic report opened, $addr."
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
        if (lower in setOf(
                "jarvis stop", "jarvis, stop", "jarvis stop listening", "stop listening",
                "pause listening", "stand down", "pause hands free", "exit voice mode"
            ) || lower.contains("thank you jarvis") ||
            (settingsState.value.handsFreeModeEnabled && lower == "stop")
        ) {
            vaultRepository.updateSettings { it.copy(handsFreeModeEnabled = false) }
            speechManager.stopListening()
            speechManager.stopSpeaking()
            return "Alright $addr, hands-free mode stopped. Anytime you need me, tap mic or call me."
        }

        // 1. Voice switching
        if (lower.contains("voice") && lower.contains("female")) {
            setVoiceGender(VoiceGender.FEMALE, announce = false)
            return "Switched my voice to Female mode, $addr. How does that sound?"
        }
        if (lower.contains("voice") && lower.contains("male")) {
            setVoiceGender(VoiceGender.MALE, announce = false)
            return "Male voice is back online, $addr. Classic calm British Jarvis profile."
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
            return "Added \"$title\" by $artist to your Favorites, $addr. Check My Favorites on the Dashboard."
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
            return "Resuming playback, $addr."
        }
        if ((lower.contains("play ") && (lower.contains("open music") || lower.contains("open my music") || lower.contains("by") || lower.startsWith("play "))) && !lower.contains("quiz") && !lower.contains("exam") && lower != "play music") {
            val songName = text.replace(Regex("^(?:jarvis[,\\s]*)?(?:open\\s+(?:my\\s+)?(?:music|spotify|player)(?:\\s+app)?\\s+(?:and\\s+)?play|open\\s+music\\s+and\\s+play|play\\s+(?:playlist|song|track)|search\\s+music|play)\\s+", RegexOption.IGNORE_CASE), "").trim()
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
            if (outcome.topCandidates.size > 1) {
                pendingContactActionType = "whatsapp"
                pendingContactDraftBody = msgBody.ifBlank { text }
                _pendingContactCandidates.value = outcome.topCandidates
                val formatted = outcome.topCandidates.mapIndexed { idx, c -> "${idx + 1}) ${c.displayName}" }.joinToString(", ")
                return "Multiple matches for $recipient: $formatted. Which one should I message?"
            }
            if (outcome.isAmbiguous && !outcome.matchedName.isNullOrBlank()) {
                pendingContactClarification = "whatsapp" to (outcome.matchedName ?: "")
                return "Did you mean ${outcome.matchedName}?"
            }
            val resolvedName = outcome.matchedName ?: recipient.ifBlank { "Contact" }
            vaultRepository.logGeneralInteraction("WhatsApp", "Messaged $resolvedName", "WhatsApp", resolvedName)
            return phoneControlManager.sendWhatsAppMessage(resolvedName, msgBody.ifBlank { text })
        }

        // Messenger & SMS Send Commands
        if (lower.startsWith("send messenger") || lower.contains("on messenger") || lower.startsWith("messenger ")) {
            val recipient = text.replace(Regex(".*(?:send\\s+messenger\\s+to|messenger\\s+to|messenger)\\s+", RegexOption.IGNORE_CASE), "")
                .substringBefore(" on messenger", "")
                .substringBefore(" saying", "")
                .substringBefore(" that", "")
                .trim()
            val msgBody = if (text.contains("saying", true)) text.substringAfter("saying", "").trim()
                else if (text.contains("that", true)) text.substringAfter("that", "").trim()
                else ""
            val recent = buildRecentContactNames()
            val outcome = phoneControlManager.findContactOutcome(recipient, recent)
            if (outcome.topCandidates.size > 1) {
                pendingContactActionType = "messenger"
                pendingContactDraftBody = msgBody
                _pendingContactCandidates.value = outcome.topCandidates
                val formatted = outcome.topCandidates.mapIndexed { idx, c -> "${idx + 1}) ${c.displayName}" }.joinToString(", ")
                return "Multiple matches for $recipient: $formatted. Which one should I message on Messenger?"
            }
            val target = outcome.matchedName ?: recipient.ifBlank { "Contact" }
            return phoneControlManager.sendMessengerMessage(target, msgBody)
        }

        if (lower.startsWith("send sms") || lower.startsWith("sms ") || lower.startsWith("text ")) {
            val recipient = text.replace(Regex("^(send\\s+sms\\s+to|sms\\s+to|text\\s+to|sms|text)\\s+", RegexOption.IGNORE_CASE), "")
                .substringBefore(" saying", "")
                .substringBefore(" that", "")
                .trim()
            val msgBody = if (text.contains("saying", true)) text.substringAfter("saying", "").trim()
                else if (text.contains("that", true)) text.substringAfter("that", "").trim()
                else ""
            val recent = buildRecentContactNames()
            val outcome = phoneControlManager.findContactOutcome(recipient, recent)
            if (outcome.topCandidates.size > 1) {
                pendingContactActionType = "sms"
                pendingContactDraftBody = msgBody
                _pendingContactCandidates.value = outcome.topCandidates
                val formatted = outcome.topCandidates.mapIndexed { idx, c -> "${idx + 1}) ${c.displayName}" }.joinToString(", ")
                return "Multiple matches for $recipient: $formatted. Which one should I text?"
            }
            val target = outcome.matchedName ?: recipient
            val phoneNum = outcome.phoneNumber ?: phoneControlManager.findContactNumber(target, recent)?.second.orEmpty()
            return phoneControlManager.openSmsDraft(phoneNum.ifBlank { target }, msgBody)
        }

        if (lower.startsWith("draft email") || lower.startsWith("draft an email") ||
            lower.startsWith("compose email") || lower.startsWith("compose an email") ||
            lower.startsWith("write email") || lower.startsWith("write an email") ||
            lower.startsWith("professional email")
        ) {
            val recipient = if (lower.contains("to ")) text.substringAfter("to ", "").substringBefore(" about", "").substringBefore(" saying", "").trim() else ""
            val topic = text.replace(Regex(".*(?:about|saying)\\s+", RegexOption.IGNORE_CASE), "").trim().ifBlank { "Formal Follow-up" }
            val draft = communicationEngine.buildProfessionalEmailDraft(
                recipientName = recipient.ifBlank { "Client" },
                recipientEmail = "",
                topicOrPurpose = topic
            )
            val launchMsg = phoneControlManager.openEmailDraft(
                recipientEmail = draft.recipientEmail,
                subject = draft.subject,
                body = draft.body
            )
            return "Drafted professional email with subject \"${draft.subject}\". $launchMsg"
        }

        if (lower.startsWith("search conversations") || lower.startsWith("search messages") || lower.startsWith("summarize messages") || lower.startsWith("summarize conversation")) {
            val query = text.replace(Regex("^(search conversations for|search messages for|summarize messages from|summarize conversation with|search messages|summarize messages)\\s*", RegexOption.IGNORE_CASE), "").trim()
            val notifs = (notificationsState.value as? UiState.Success)?.data.orEmpty()
            return communicationEngine.summarizeConversationHistory(
                notifications = notifs,
                query = query
            )
        }

        // 3. Read-Only Contact Lookup & Comprehensive Directory Summary (Upgrade 9, 10 & Environmental Control)
        if (lower.startsWith("lookup contact ") || lower.startsWith("find contact ") || lower.startsWith("directory lookup ")) {
            val lookupQ = text.replace(Regex("^(lookup contact|find contact|directory lookup)\\s+", RegexOption.IGNORE_CASE), "").trim()
            if (lookupQ.isNotEmpty()) {
                return phoneControlManager.lookupContactDirectorySummary(lookupQ)
            }
        }
        val lookupName = JarvisIntentParser.parseContactLookupQuery(text)
        if (lookupName != null) {
            if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                return "$addr, please grant Contacts permission once in Permissions so I can look up $lookupName's number."
            }
            val found = phoneControlManager.findContactNumber(lookupName, buildRecentContactNames())
            return if (found != null) {
                vaultRepository.logGeneralInteraction("Contacts", "Looked up ${found.first}", "Contacts", found.first)
                "Found ${found.first}: ${found.second}. Call or message?"
            } else {
                "Couldn't find \"$lookupName\" in your contacts."
            }
        }

        // Phone Calls (Answer / Reject / Call Contact with Multi-Candidate Disambiguation)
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
                if (outcome.topCandidates.size > 1) {
                    pendingContactActionType = "call"
                    pendingContactDraftBody = ""
                    _pendingContactCandidates.value = outcome.topCandidates
                    val formatted = outcome.topCandidates.mapIndexed { idx, c -> "${idx + 1}) ${c.displayName}" }.joinToString(", ")
                    return "Multiple contacts named $contact: $formatted. Which one should I call (1 or 2)?"
                }
                val matched = outcome.matchedName
                if (outcome.isAmbiguous && !matched.isNullOrBlank()) {
                    pendingContactClarification = "call" to (matched ?: "")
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
            return "Hold on — I believe I'm a loyal AI, $addr. Let's focus on our mission instead."
        }

        // 5. Supabase Cloud Sync
        if (lower.contains("sync supabase") || lower.contains("backup cloud") || lower.contains("sync cloud")) {
            triggerSupabaseSync()
            return "Syncing all your memory, chats, PDFs, timeline, favorites & timetable to Supabase right away, $addr."
        }

        // 6. Night Review on demand
        if (lower.contains("night review") || lower.contains("review my day") || lower.contains("evening review")) {
            triggerNightReview(speakAloud = false)
            return "Night review ready, $addr."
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
            return "Timed Exam Mode activated for $course! Timer started. Good luck, $addr."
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
            return centralBrain.formatActionOutcome(JarvisActionKind.BRIGHTNESS, "$targetPct%", true, "$targetPct%", preferredAddress = addr)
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
            return centralBrain.formatActionOutcome(JarvisActionKind.VOLUME, "$target%", true, "$target%", preferredAddress = addr)
        }
        if (lower.contains("flashlight") || lower.contains("torch")) {
            val turnOn = !lower.contains("off")
            if (_deviceControls.value.flashlightOn != turnOn) toggleFlashlight()
            return centralBrain.formatActionOutcome(JarvisActionKind.FLASHLIGHT, if (turnOn) "on" else "off", true, if (turnOn) "on" else "off", preferredAddress = addr)
        }
        if (lower.contains("stop sharing") || lower.contains("stop screen share") || lower.contains("off screen share")) {
            if (isScreenSharing.value) {
                JarvisScreenShareManager.stopSharing(appContext)
                return centralBrain.formatActionOutcome(JarvisActionKind.SCREEN_SHARE, "stop", true, preferredAddress = addr)
            }
            return centralBrain.formatActionOutcome(JarvisActionKind.SCREEN_SHARE, "already_off", true, preferredAddress = addr)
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
        // Location Toggle
        if (lower == "location on" || lower == "location off" || lower.startsWith("turn on location") ||
            lower.startsWith("turn off location") || lower.startsWith("enable location") || lower.startsWith("disable location") ||
            lower == "gps on" || lower == "gps off" || lower == "turn on gps" || lower == "turn off gps"
        ) {
            val turnOn = !lower.contains("off") && !lower.contains("disable")
            _deviceControls.update { it.copy(locationOn = turnOn) }
            return phoneControlManager.controlLocation(turnOn)
        }

        // Navigation & Location Intelligence (System 10)
        if (lower.startsWith("navigate ") || lower.startsWith("directions to ") || lower.startsWith("route to ") ||
            lower.startsWith("take me to ") || lower == "take me home" || lower == "navigate home" || lower == "route home" ||
            lower.contains("way home") || lower.contains("how do i get home") || lower.contains("directions home") ||
            lower.startsWith("what is the way to ") || lower.startsWith("way to ")
        ) {
            val dest = if (lower.contains("home") && !lower.contains("way to ")) {
                "Home"
            } else {
                text.replace(Regex("^(what is the way to|way to|navigate to|directions to|route to|take me to|navigate|route)\\s+", RegexOption.IGNORE_CASE), "").trim()
            }
            var coords: DeviceCoordinates? = null
            if (permissionManager.isLocationGranted()) {
                kotlinx.coroutines.runBlocking { coords = navigationLocationEngine.getBestCurrentLocation() }
            }
            val outcome = navigationLocationEngine.launchNavigation(
                destinationQuery = dest.ifBlank { "Home" },
                currentCoords = coords
            )
            return outcome.userMessage
        }

        if (lower.contains("nearest hospital") || lower.contains("find nearby hospital") ||
            lower.contains("nearest school") || lower.contains("nearby school") ||
            lower.contains("nearest university") || lower.contains("nearest clinic") ||
            lower.contains("nearby clinic") || lower.contains("nearby pharmacy") || lower.contains("nearest pharmacy") ||
            lower.contains("nearby gas station") || lower.contains("nearest bank") || lower.contains("nearest atm") ||
            lower.contains("nearest police") || lower.contains("nearest market")
        ) {
            val service = when {
                lower.contains("hospital") || lower.contains("clinic") -> "hospital"
                lower.contains("university") -> "university"
                lower.contains("school") -> "school"
                lower.contains("pharmacy") || lower.contains("chemist") -> "pharmacy"
                lower.contains("gas station") || lower.contains("fuel") -> "gas station"
                lower.contains("police") -> "police station"
                lower.contains("bank") -> "bank"
                lower.contains("atm") -> "atm"
                lower.contains("market") -> "market"
                else -> "hospital"
            }
            var coords: DeviceCoordinates? = null
            if (permissionManager.isLocationGranted()) {
                kotlinx.coroutines.runBlocking { coords = navigationLocationEngine.getBestCurrentLocation() }
            }
            val outcome = navigationLocationEngine.launchNearbyServicesSearch(service, coords)
            return outcome.userMessage
        }

        if (lower.contains("scan my download") || lower.contains("scan download") ||
            lower.contains("find recent file") || lower.contains("scan my file") ||
            lower.startsWith("search files ") || lower.startsWith("find file ")
        ) {
            val queryHint = text.replace(Regex("^(search files for|search files|find file|scan my files|scan my downloads|scan downloads|find recent files)\\s*", RegexOption.IGNORE_CASE), "").trim()
            val fileEngine = com.example.intelligence.DownloadAndFileEngine(appContext)
            val found = fileEngine.searchFiles(queryHint).take(8)
            return if (found.isEmpty()) {
                "Scanned app storage & indexed downloads, $addr — no matching files found yet. Use + -> Upload Files to pick any PDF, video, APK, or document from your phone safely."
            } else {
                "Found ${found.size} file(s), $addr:\n" + found.joinToString("\n") { f ->
                    val kb = (f.sizeBytes / 1024L).coerceAtLeast(1L)
                    "• ${f.name} (${f.mimeType}, ${kb} KB)"
                }
            }
        }

        if (lower == "where am i" || lower == "my location" || lower == "current location" || lower == "my coordinates") {
            var coords: DeviceCoordinates? = null
            if (permissionManager.isLocationGranted()) {
                kotlinx.coroutines.runBlocking { coords = navigationLocationEngine.getBestCurrentLocation() }
            }
            return if (coords != null) {
                "You are at latitude ${String.format("%.5f", coords?.latitude)}, longitude ${String.format("%.5f", coords?.longitude)} (accuracy ~${coords?.accuracyMeters?.toInt()}m via ${coords?.provider})."
            } else {
                "Location is currently unavailable. Ensure GPS is turned ON and Location permission is granted in Controls."
            }
        }

        if (lower.startsWith("save location ") || lower.startsWith("save my location as ") ||
            lower.startsWith("save home") || lower.startsWith("save work")
        ) {
            val label = text.replace(Regex("^(save location|save my location as|save)\\s+", RegexOption.IGNORE_CASE), "").trim()
            var coords: DeviceCoordinates? = null
            if (permissionManager.isLocationGranted()) {
                kotlinx.coroutines.runBlocking { coords = navigationLocationEngine.getBestCurrentLocation() }
            }
            val cat = when {
                label.contains("home", ignoreCase = true) -> SavedPlaceCategory.HOME
                label.contains("work", ignoreCase = true) || label.contains("school", ignoreCase = true) -> SavedPlaceCategory.WORK_SCHOOL
                else -> SavedPlaceCategory.CUSTOM
            }
            val saved = navigationLocationEngine.saveLocation(
                label = label.ifBlank { "Saved Place" },
                category = cat,
                addressOrQuery = if (coords != null) "${coords?.latitude},${coords?.longitude}" else label,
                latitude = coords?.latitude,
                longitude = coords?.longitude
            )
            _savedLocationsState.value = navigationLocationEngine.getSavedLocations()
            return "Saved location \"${saved.label}\" (${saved.addressOrQuery}) under ${saved.category}."
        }

        if (lower.contains("remind me when i reach") || lower.contains("remind me when i get to")) {
            val place = text.substringAfter("reach ", "").substringAfter("get to ", "").substringBefore(" to ", "").trim()
            val reminderTask = text.substringAfter(" to ", "").trim()
            var coords: DeviceCoordinates? = null
            if (permissionManager.isLocationGranted()) {
                kotlinx.coroutines.runBlocking { coords = navigationLocationEngine.getBestCurrentLocation() }
            }
            return if (coords != null) {
                val rem = navigationLocationEngine.addLocationReminder(
                    title = reminderTask.ifBlank { "Reminder at $place" },
                    placeLabel = place.ifBlank { "Destination" },
                    latitude = coords!!.latitude,
                    longitude = coords!!.longitude
                )
                _locationRemindersState.value = navigationLocationEngine.getLocationReminders()
                "Location reminder set: \"${rem.title}\" when within ~250m of ${rem.placeLabel}."
            } else {
                "Please turn on GPS location so I can anchor this proximity reminder."
            }
        }

        // Schedule & Calendar Queries (System 5)
        if (lower == "what's my next class" || lower == "what is my next class" || lower == "next class" ||
            lower == "what's on my schedule" || lower == "my schedule today" || lower == "check schedule"
        ) {
            val tt = (timetableState.value as? UiState.Success)?.data.orEmpty()
            val ts = (tasksState.value as? UiState.Success)?.data.orEmpty()
            val cal = ScheduleAndCalendarEngine.readUpcomingCalendarEvents(appContext, withinHours = 48)
            return ScheduleAndCalendarEngine.summarizeScheduleForQuery(text, tt, ts, cal)
        }
        if (lower == "sync timetable to calendar" || lower == "sync calendar" || lower == "sync schedule") {
            val tt = (timetableState.value as? UiState.Success)?.data.orEmpty()
            val ts = (tasksState.value as? UiState.Success)?.data.orEmpty()
            val outcome = ScheduleAndCalendarEngine.syncTimetableToSystemCalendar(appContext, tt, ts)
            return outcome.summaryMessage
        }

        // Ambient & Storage Awareness (System 6)
        if (lower == "storage status" || lower == "check storage" || lower == "free storage" || lower == "storage health") {
            val st = ambientAwarenessEngine.readStorageStatus()
            return "Storage Status: ${st.freeMb} MB free of ${st.totalMb} MB (${st.freePercent}% available). Status: ${if (st.isLowStorage) "LOW STORAGE WARNING" else "Healthy"}."
        }
        if (lower == "ambient status" || lower == "ambient health" || lower == "check ambient") {
            val snap = ambientAwarenessEngine.inspectDeviceSnapshot()
            val dlNote = if (snap.recentCompletedDownloads.isNotEmpty()) "Recent download: ${snap.recentCompletedDownloads.first()}" else "No active download alerts."
            return "Ambient Snapshot: Battery ${snap.batteryPercent}%, Network: ${snap.networkState}, Storage: ${snap.storage.freeMb} MB free. $dlNote"
        }

        // Cross-Device Intelligence (System 9)
        if (lower.startsWith("send to pc ") || lower.startsWith("send to companion ") || lower.startsWith("pc action ")) {
            val cmd = text.replace(Regex("^(send to pc|send to companion|pc action)\\s+", RegexOption.IGNORE_CASE), "").trim()
            return dispatchSignedCompanionAction(cmd, "Voice / Chat dispatch")
        }
        if (lower == "rotate pairing secret" || lower == "new pairing code" || lower == "reset companion secret") {
            val newSecret = worldInteractionEngine.rotatePairingSecret()
            return "Rotated Cross-Device HMAC shared secret in Android Keystore. New pairing secret preview: ${newSecret.take(6)}...${newSecret.takeLast(4)}."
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
                    "Bluetooth scan complete, $addr."
                }
            }
            _deviceControls.update { it.copy(bluetoothOn = true) }
            return phoneControlManager.setBluetoothEnabled(true)
        }
        if (lower.startsWith("connect") || lower.contains("connect bluetooth") || lower.contains("connect to")) {
            val matched = _deviceControls.value.discoveredDevices.firstOrNull { lower.contains(it.name.lowercase()) }
            val devName = matched?.name ?: "Bluetooth Device"
            connectBluetoothDevice(devName)
            return "Connected to $devName right away, $addr."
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
                    pendingContactClarification = "whatsapp" to (matched ?: "")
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
                .replace(Regex("^(jarvis[,\\s]*)?open\\s+(?:my\\s+|the\\s+)?", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+(?:app|now|please|for me)$", RegexOption.IGNORE_CASE), "")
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
            return _briefingText.value ?: "Morning briefing ready, $addr."
        }

        // 11. Email & General Notification / WhatsApp flow
        val notifications = (notificationsState.value as? UiState.Success)?.data.orEmpty()
        if (lower.contains("read my email") || lower.contains("check email") || lower.contains("check my email") ||
            lower.contains("newest email") || lower.contains("new email") || lower.contains("any email")
        ) {
            val capturedEmails = JarvisNotificationListenerService.getLatestEmails(5)
            if (capturedEmails.isNotEmpty()) {
                val summary = capturedEmails.joinToString("\n") { "• [${it.appName}] ${it.senderOrTitle}: ${it.body.take(160)}" }
                return "Here are your newest emails, $addr:\n$summary"
            }
            val repoEmails = notifications.filter {
                it.appName.contains("gmail", true) || it.appName.contains("outlook", true) || it.appName.contains("mail", true)
            }
            if (repoEmails.isNotEmpty()) {
                val summary = repoEmails.take(4).joinToString("\n") { "• [${it.appName}] ${it.senderName}: ${it.body.take(160)}" }
                return "Here are your recent emails, $addr:\n$summary"
            }
            phoneControlManager.openExternalApp("gmail")
            return "No new email notification captured in the shade yet, $addr — I opened Gmail for you so you can view your inbox (enable Notification Access in Permissions for automatic live email reading)."
        }
        if (lower.contains("notification") || lower.contains("unread") || lower.contains("newest alert")) {
            val liveNotifs = JarvisNotificationListenerService.getLatestNotifications(5)
            val unread = notifications.filter { it.unread }
            if (liveNotifs.isNotEmpty()) {
                val list = liveNotifs.joinToString("\n") { "• [${it.appName}] ${it.senderOrTitle}: ${it.body.take(110)}" }
                return "Here are the newest notifications on your phone right now, $addr:\n$list"
            }
            if (unread.isEmpty()) return "No unread notifications right now, $addr. Everything is clear."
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
            return "No message selected right now, $addr."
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
                    "Sent to ${draft.senderName}, $addr. Inbox is clear."
                }
            }
        }

        // 12. Save Task / Reminder
        if (lower.contains("remind me to ") || lower.startsWith("add task ") || lower.contains("add task ") ||
            lower.matches(Regex("^(?:add|put|save|create)\\s+.+?\\s+to\\s+(?:our|out|my|the)?\\s*tasks?$"))
        ) {
            val taskText = text
                .replace(Regex(".*remind me to\\s+", RegexOption.IGNORE_CASE), "")
                .replace(Regex(".*add task\\s+", RegexOption.IGNORE_CASE), "")
                .replace(Regex("^(?:add|put|save|create)\\s+", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+to\\s+(?:our|out|my|the)?\\s*tasks?$", RegexOption.IGNORE_CASE), "")
                .trim()
            if (taskText.isNotEmpty()) {
                repository.addTask(taskText, "Today")
                vaultRepository.logTimeline("Task Added: $taskText", "Task", "Saved to Tasks & Supabase")
                return "Saved to your tasks, $addr: \"$taskText\". I won't let you forget."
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
            return "Done! Added $course ($day $time at $venue) to your timetable, $addr."
        }

        // Upgrades 15, 16C, 17, 19: Mock Exam, Money Tracker, Creator Studio, Health
        if (lower.contains("mock exam") || lower.contains("set mock exam")) {
            val course = resolveCourseFromText(lower)
            val qCount = JarvisIntentParser.parseCbtQuestionCount(lower)
            loadQuizForCourse(course, isExamMode = true, questionCount = qCount)
            return "CBT Mock Exam loaded for $course ($qCount questions). Check Learn tab to start exam, $addr."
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
            return "Recorded ₦${parsedExpense.amount.toInt()} for ${parsedExpense.category}, $addr! Monthly total: ₦${totalMonth.toInt()} / ₦${budget.toInt()}."
        }
        if (lower.contains("make slides") || lower.contains("presentation slides")) {
            val title = text.replace(Regex("^(jarvis[,\\s]*)?(make slides for|presentation slides for|make slides|presentation)\\s*", RegexOption.IGNORE_CASE), "").trim()
                .ifBlank { "Engineering Presentation" }
            createSlidesDeck(title)
            return JarvisTalkPolicy.SILENT_SENTINEL
        }
        if (lower.contains("make poster")) {
            val title = text.replace(Regex("^(jarvis[,\\s]*)?(make poster for|make poster)\\s*", RegexOption.IGNORE_CASE), "").trim()
                .ifBlank { "Study Event" }
            createPosterImage(title, "J.A.R.V.I.S. Studio", "Designed by J.A.R.V.I.S. Creator Studio")
            return "✅ Rendered 1080x1350 PNG Poster \"$title\" in Dashboard > Studio, $addr."
        }
        // Upgrades 21, 24, 25, 27: SOS, Voice Reader, Torch/Connect, File Share, Download, Portal, App Update
        if (!lower.contains("sickle") && Regex("\\b(?:i\\s+no\\s+well|not\\s+feeling\\s+well|i\\s+am\\s+sick|i'm\\s+sick|feeling\\s+sick|sick|headache)\\b").containsMatchIn(lower)) {
            return "$addr, what symptoms are you feeling? Would you like me to send an SOS alert to your emergency contact, find a nearby pharmacy, or set a medication reminder?"
        }
        if (lower == "sos" || lower.contains("send sos") || lower.contains("emergency help")) {
            triggerSosAlert()
            return "SOS emergency alert initiated for ${emergencyProfileState.value.emergencyContacts}, $addr."
        }
        if (lower.contains("read my note") || lower.contains("read note")) {
            val notes = (notesState.value as? UiState.Success)?.data.orEmpty()
            val firstNote = notes.firstOrNull() ?: return "$addr, you don't have any saved notes yet. Add a note inside Memory first."
            readNoteAloud(firstNote)
            return "Reading your note aloud in Podcast mode: \"${firstNote.title}\"..."
        }
        if (lower.contains("read my pdf") || lower.contains("read pdf aloud") || lower.contains("podcast")) {
            val pdf = pdfsState.value.firstOrNull() ?: return "Upload or create a PDF first, $addr."
            readPdfAloud(pdf)
            return "Reading \"${pdf.title}\" aloud in Podcast mode, $addr."
        }
        if ((lower.contains("on light") || lower.contains("off light")) && !lower.contains("bluetooth")) {
            val turnOn = !lower.contains("off")
            if (_deviceControls.value.flashlightOn != turnOn) toggleFlashlight()
            return if (turnOn) "Flashlight turned ON, $addr." else "Flashlight turned OFF, $addr."
        }
        if (lower.contains("connect to this device") || lower.contains("connect bluetooth")) {
            toggleBluetoothAndScan(scanNow = true)
            return "Scanning and connecting nearby Bluetooth speakers, earpieces & accessories, $addr..."
        }
        if (lower.startsWith("send ") && (lower.contains("file") || lower.contains("document") || lower.contains("pdf"))) {
            val targetPkg = JarvisIntentParser.parseShareTargetChannel(lower)
            val latestPdf = pdfsState.value.firstOrNull()
            return if (latestPdf != null && latestPdf.filePath.isNotBlank()) {
                phoneControlManager.shareFileViaApp(latestPdf.filePath, "application/pdf", targetPkg)
            } else {
                "Which app should I share through, $addr? Pick WhatsApp, Xender, Bluetooth or any app from Dashboard > My PDFs / Studio Share."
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
            return "Opened download search for \"$query\" — tap any direct link or paste its URL with 'download https://...', $addr."
        }
        if (lower.contains("mau portal") || lower.contains("student portal") || lower.contains("open portal")) {
            openWebPortal("https://mau.edu.ng/")
            return "Opened Portal inside Jarvis Browser with your AES-GCM Encrypted Vault ready."
        }
        if (lower.contains("update this app") || lower.contains("update app") || lower.startsWith("update ")) {
            val appQuery = text.replace(Regex("^(jarvis[,\\s]*)?update\\s*(app)?\\s*", RegexOption.IGNORE_CASE), "").trim()
            return phoneControlManager.checkAppUpdate(appQuery)
        }
        if (lower.startsWith("check website") || lower.startsWith("enter website")) {
            val site = text.replace(Regex("^(jarvis[,\\s]*)?(check website|enter website)\\s+", RegexOption.IGNORE_CASE), "").trim()
            openWebPortal(site)
            return "Opening website \"$site\" inside Jarvis Portal Browser, $addr."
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
        if (lower.startsWith("set timer") || lower.startsWith("set a timer") ||
            lower.contains("timer for") || Regex("(?:set|start)\\s+(?:a\\s+)?\\d+\\s*(?:min|minute|minutes|sec|second|seconds)\\s+timer").containsMatchIn(lower)
        ) {
            val hrs = Regex("(\\d+)\\s*(?:hr|hrs|hour|hours)").find(lower)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val mins = Regex("(\\d+)\\s*(?:min|minute|minutes|mins)").find(lower)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val secs = Regex("(\\d+)\\s*(?:sec|second|seconds|secs)").find(lower)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val total = hrs * 3600 + mins * 60 + secs
            val safeTotal = if (total > 0) total else 60
            return phoneControlManager.setTimer(safeTotal, "JARVIS Timer")
        }
        if (lower.startsWith("set alarm") || lower.startsWith("set an alarm") ||
            lower.contains("wake me at") || lower.contains("wake me up at")
        ) {
            val (hr, min) = JarvisWatcherClassifier.extractTime24h(lower)
            return if (hr != null) {
                phoneControlManager.setAlarm(hr, min ?: 0, "JARVIS Alarm")
            } else {
                "Tell me the time for the alarm, $addr (e.g. 'set alarm for 6:30 AM')."
            }
        }
        if (lower == "open downloads" || lower == "open my downloads" || lower == "open files" || lower == "open my files") {
            return phoneControlManager.openFilesApp()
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
                } else "Tell me which app or notification you want to open, ${vaultRepository.getPreferredAddress()}."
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

    // --- SYSTEM 28: COMMAND CENTRE CONTROLS (SYSTEMS 11-30) ---
    fun refreshCommandCentre() {
        viewModelScope.launch(Dispatchers.IO) {
            val isOnline = phoneControlManager.isNetworkConnected()
            val files = fileEngine.scanAllPermittedFiles()
            val dups = fileEngine.findDuplicates(files)
            val proposals = fileEngine.buildOrganizationProposals(files)
            val storage = fileEngine.inspectStorageHealth()
            val res = resourceEngine.sampleResources(isOnline)
            val pnl = financeEngine.computeFinancialSummary(vaultRepository.expenses.value)
            _commandCentreState.value = com.example.ui.CommandCentreUiState(
                operatingMode = intelligenceOrchestrator.operatingMode,
                isBackgroundServiceActive = com.example.hardware.JarvisBackgroundService.isServiceRunning,
                resourceSnapshot = res,
                indexedFiles = files,
                duplicateGroups = dups,
                fileProposals = proposals,
                storageHealth = storage,
                workflows = workflowEngine.workflows.value,
                offlineQueue = offlineQueue.queue.value,
                dynamicAgents = agentFactoryEngine.agents.value,
                capabilities = capabilityRegistry.capabilities.value,
                evolutionProposals = selfEvolutionEngine.proposals.value,
                securityFindings = securityInspector.findings.value,
                knowledgeEntries = researchKnowledgeEngine.entries.value,
                financePnl = pnl,
                sosCountdown = emergencyEngine.countdownState.value
            )
        }
    }

    fun refreshInternalBrainState() {
        val audit = permissionManager.syncAndDetectRevokedPermissions()
        val granted = audit.filter { it.isGranted }.map { it.label }
        val missing = audit.filterNot { it.isGranted }.map { it.label }
        val activeTasks = taskManager.tasks.value
            .filter {
                it.state != com.example.intelligence.AgentTaskLifecycleState.COMPLETED &&
                    it.state != com.example.intelligence.AgentTaskLifecycleState.CANCELLED
            }
            .map { "${it.title} (${it.state.name})" }
        val providers = buildList {
            if (phoneControlManager.isNetworkConnected() && !settingsState.value.offlineModeForced) {
                add("Gemini Cloud AI")
                if (supabaseConfig.value.isConnected) add("Supabase Edge AI")
            }
            add("JarvisOfflineBrain")
        }
        val persistedAuto = internalBrainManager.state.value.autonomousModeEnabled
        val activeMode = if (persistedAuto && intelligenceOrchestrator.operatingMode != com.example.intelligence.ExecutionOperatingMode.AUTHORIZED_AUTONOMOUS) {
            com.example.intelligence.ExecutionOperatingMode.AUTHORIZED_AUTONOMOUS
        } else {
            intelligenceOrchestrator.operatingMode
        }
        intelligenceOrchestrator.operatingMode = activeMode
        internalBrainManager.syncRuntimeSnapshot(
            operatingMode = activeMode,
            backgroundActive = com.example.hardware.JarvisBackgroundService.isServiceRunning,
            screenPerceptionActive = isScreenSharing.value && liveScreenEngine.status.value.state == PerceptionSessionState.ACTIVE,
            voiceContinuousActive = settingsState.value.alwaysListeningEnabled || settingsState.value.handsFreeModeEnabled,
            offlineForced = settingsState.value.offlineModeForced,
            activeCapabilities = capabilityRegistry.capabilities.value.filter { it.enabled }.map { it.name },
            activeTasks = activeTasks,
            grantedPermissions = granted,
            missingPermissions = missing,
            connectedAiProviders = providers,
            memoryCount = memoryManager.memories.value.size
        )
    }

    fun setOperatingMode(mode: com.example.intelligence.ExecutionOperatingMode) {
        intelligenceOrchestrator.operatingMode = mode
        internalBrainManager.setAutonomousMode(
            enabled = mode == com.example.intelligence.ExecutionOperatingMode.AUTHORIZED_AUTONOMOUS,
            reason = "Operating mode switched to ${mode.label}"
        )
        refreshInternalBrainState()
        refreshCommandCentre()
        _pimmmmBanner.value = "Operating mode switched to ${mode.label}."
    }

    fun createWorkflow(
        name: String,
        trigger: com.example.intelligence.WorkflowTriggerType,
        intervalMin: Int,
        actionCommand: String
    ) {
        val wf = workflowEngine.createOrUpdateWorkflow(name, trigger, intervalMin, actionCommand = actionCommand)
        com.example.hardware.JarvisWorkScheduler.ensurePeriodicScheduled(appContext)
        refreshCommandCentre()
        _pimmmmBanner.value = "Workflow '${wf.name}' scheduled persistently in WorkManager."
    }

    fun toggleWorkflow(id: String, enabled: Boolean) {
        workflowEngine.setWorkflowEnabled(id, enabled)
        refreshCommandCentre()
    }

    fun runWorkflowNow(id: String) {
        com.example.hardware.JarvisWorkScheduler.enqueueWorkflowRun(appContext, id)
        val (_, detail) = workflowEngine.runWorkflowNow(id) { wf ->
            vaultRepository.logAutopilotAction("Manual Workflow '${wf.name}': ${wf.actionCommand}")
            true to "Executed workflow '${wf.name}'"
        }
        refreshCommandCentre()
        _pimmmmBanner.value = detail
    }

    fun cancelWorkflow(id: String) {
        workflowEngine.cancelWorkflow(id)
        refreshCommandCentre()
    }

    fun flushOfflineQueueNow() {
        val isOnline = phoneControlManager.isNetworkConnected()
        if (!isOnline) {
            com.example.hardware.JarvisWorkScheduler.ensureOfflineSyncWhenConnected(appContext)
            _pimmmmBanner.value = "Currently offline — WorkManager will auto-sync queued tasks on reconnect."
            return
        }
        com.example.hardware.JarvisWorkScheduler.ensureOfflineSyncWhenConnected(appContext)
        refreshCommandCentre()
        _pimmmmBanner.value = "Triggered background offline queue sync via WorkManager."
    }

    fun createDynamicAgent(
        name: String,
        role: String,
        instructions: String,
        brain: com.example.intelligence.BrainId
    ) {
        val (_, msg) = agentFactoryEngine.createAgent(
            name = name,
            role = role,
            instructions = instructions,
            preferredBrain = brain,
            permissionLevel = settingsState.value.autonomyLevel,
            securityAgent = securityAgent
        )
        refreshCommandCentre()
        _pimmmmBanner.value = msg
    }

    fun retireDynamicAgent(agentId: String) {
        agentFactoryEngine.setAgentStatus(agentId, com.example.intelligence.DynamicAgentStatus.RETIRED)
        refreshCommandCentre()
    }

    fun approveFileOrganizationProposal(proposal: com.example.intelligence.FileOrganizationProposal) {
        val (_, msg) = fileEngine.executeApprovedProposal(proposal, approvedByUser = true)
        refreshCommandCentre()
        _pimmmmBanner.value = msg
    }

    fun toggleCapabilityPack(id: String, enabled: Boolean) {
        capabilityRegistry.toggleCapability(id, enabled)
        refreshCommandCentre()
    }

    fun proposeSelfEvolution(title: String, summary: String) {
        selfEvolutionEngine.proposeUpgrade(title, "CommandCentre", summary)
        refreshCommandCentre()
    }

    fun approveSelfEvolution(id: String) {
        val (_, msg) = selfEvolutionEngine.applyProposalWithBackupAndVerification(id, explicitUserApproved = true)
        refreshCommandCentre()
        _pimmmmBanner.value = msg
    }

    fun rollbackSelfEvolution(id: String) {
        val (_, msg) = selfEvolutionEngine.rollbackProposal(id)
        refreshCommandCentre()
        _pimmmmBanner.value = msg
    }

    fun addKnowledgeVaultEntry(domain: String, topic: String, claim: String) {
        researchKnowledgeEngine.ingestKnowledge(
            domainSubject = domain,
            topic = topic,
            claimText = claim,
            classification = com.example.intelligence.EpistemicClassification.HYPOTHESIS,
            citations = emptyList()
        )
        refreshCommandCentre()
        _pimmmmBanner.value = "Saved knowledge entry under '$domain'."
    }

    fun exportFinanceCsvReport() {
        val file = financeEngine.exportMonthlyFinancialReport(vaultRepository.expenses.value)
        refreshCommandCentre()
        _pimmmmBanner.value = "Exported monthly Finance P&L report: ${file.name}"
    }

    fun runSecurityAppAudit() {
        viewModelScope.launch(Dispatchers.IO) {
            val discovered = phoneControlManager.discoverInstalledApps()
            val findings = securityInspector.auditDiscoveredAppPermissions(discovered)
            refreshCommandCentre()
            _pimmmmBanner.value = "App Security Audit checked ${discovered.size} app(s): ${findings.size} high-privilege notice(s)."
        }
    }

    // --- CAPABILITIES #1-#20 INTERACTIVE WORKSPACE RUNNERS ---

    fun runSimulationLabMath(expression: String) {
        val res = simulationLabEngine.evaluateMathOrEngineeringExpression(expression)
        _simulationLabResultState.value = res
        _pimmmmBanner.value = if (res.success) "Math/Engineering simulation completed (${res.executionTimeMs}ms)." else (res.errorMessage ?: "Simulation error")
    }

    fun runSimulationLabSql(sql: String) {
        val res = simulationLabEngine.executeSandboxedSqlQuery(sql)
        _simulationLabResultState.value = res
        _pimmmmBanner.value = if (res.success) "In-memory SQL simulation completed (${res.executionTimeMs}ms)." else (res.errorMessage ?: "SQL error")
    }

    fun runSimulationLabApi(url: String, method: String = "GET", executeLive: Boolean = false) {
        viewModelScope.launch {
            val res = simulationLabEngine.inspectApiSandboxRequest(url = url, method = method, executeLive = executeLive)
            _simulationLabResultState.value = res
            _pimmmmBanner.value = if (res.success) "API Sandbox inspection done." else (res.errorMessage ?: "API Sandbox blocked")
        }
    }

    fun saveSandboxLabFile(relativePath: String, content: String) {
        val res = simulationLabEngine.validateAndSaveSandboxCode(relativePath, content)
        _simulationLabResultState.value = res
        _pimmmmBanner.value = res.outputText
    }

    fun rollbackSandboxLabFile(relativePath: String) {
        val res = simulationLabEngine.rollbackSandboxCode(relativePath)
        _simulationLabResultState.value = res
        _pimmmmBanner.value = res.outputText
    }

    fun startAudioRecordingSession(titleHint: String = "Jarvis Recording") {
        val (ok, msg) = recordingEngine.startAudioRecording(titleHint)
        _pimmmmBanner.value = msg
        if (!ok) _errorBanner.value = msg
        if (ok) {
            viewModelScope.launch {
                while (recordingEngine.status.value.state != com.example.intelligence.RecordingSessionState.IDLE) {
                    recordingEngine.refreshElapsedSeconds()
                    delay(1000L)
                }
            }
        }
    }

    fun pauseAudioRecordingSession() {
        val (_, msg) = recordingEngine.pauseRecording()
        _pimmmmBanner.value = msg
    }

    fun resumeAudioRecordingSession() {
        val (_, msg) = recordingEngine.resumeRecording()
        _pimmmmBanner.value = msg
    }

    fun stopAudioRecordingSession() {
        val (_, msg) = recordingEngine.stopRecording()
        _pimmmmBanner.value = msg
    }

    fun playRecordedClip(clipId: String) {
        val (_, msg) = recordingEngine.playClip(clipId)
        _pimmmmBanner.value = msg
    }

    fun stopRecordedPlayback() {
        recordingEngine.stopPlayback()
    }

    fun deleteRecordedClip(clipId: String) {
        if (recordingEngine.deleteClip(clipId)) {
            _pimmmmBanner.value = "Deleted recording clip."
        }
    }

    fun analyzeRecordedClipWithAi(clipId: String) {
        val (attachment, msg) = recordingEngine.buildAudioAttachmentForAi(clipId)
        if (attachment == null) {
            _errorBanner.value = msg
            return
        }
        viewModelScope.launch {
            audioIntelligenceEngine.setState(PerceptionSessionState.ACTIVE)
            _isThinking.value = true
            _streamingReply.value = ""
            try {
                val profile = (profileState.value as? UiState.Success)?.data
                val prompt = audioIntelligenceEngine.buildAudioAnalysisPrompt("Transcribe, summarize, and extract key instructions.")
                var rawOut = ""
                aiRepository.streamAudioIntelligenceAnalysis(
                    audioBytes = attachment.bytes,
                    mimeType = attachment.mimeType,
                    prompt = prompt,
                    memory = profile,
                    voiceStyle = settingsState.value.voiceStyle
                ).collect { partial ->
                    rawOut = partial
                    _streamingReply.value = partial
                }
                _streamingReply.value = null
                _isThinking.value = false
                if (rawOut.isNotBlank()) {
                    val parsed = audioIntelligenceEngine.parseStructuredAnalysis(attachment.displayName, attachment.mimeType, rawOut)
                    recordingEngine.attachTranscriptSummary(clipId, parsed.summary)
                    _cognitiveWorkspaceOutput.value = "Recording Analysis (${parsed.detectedLanguage}):\n${parsed.transcript}\n\nSummary: ${parsed.summary}"
                    _pimmmmBanner.value = "Analyzed recording \"${attachment.displayName}\"."
                }
            } catch (e: Exception) {
                _streamingReply.value = null
                _isThinking.value = false
                _errorBanner.value = e.localizedMessage ?: "Audio transcription failed."
            } finally {
                audioIntelligenceEngine.stopListening()
            }
        }
    }

    fun setCameraLiveVisionActive(active: Boolean) {
        eyesAndEarsMonitor.setCameraLiveActive(active)
        _pimmmmBanner.value = if (eyesAndEarsMonitor.status.value.liveCameraVisionActive) {
            "Live Camera Vision active (sampling frames conservatively)."
        } else if (active) {
            "Camera permission required for Live Vision."
        } else {
            "Live Camera Vision paused."
        }
    }

    fun processLiveCameraBitmapFrame(bitmap: Bitmap) {
        if (!eyesAndEarsMonitor.canAnalyzeThrottledFrame(minIntervalMs = 2500L)) return
        viewModelScope.launch(Dispatchers.Default) {
            eyesAndEarsMonitor.recordLiveCameraObservation(
                "Analyzed ${bitmap.width}x${bitmap.height} live camera frame at ${SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())}"
            )
            // Optional AI description if online
            runCatching {
                val reply = StringBuilder()
                aiRepository.streamVisionAnalysis(
                    bitmap = bitmap,
                    userPrompt = "Briefly summarize key text, objects, or equations currently in front of the camera in 1-2 sentences.",
                    mode = JarvisMode.VISION,
                    memory = (profileState.value as? UiState.Success)?.data,
                    isScreenCapture = false,
                    isHandwrittenNote = false,
                    voiceStyle = settingsState.value.voiceStyle
                ).collect { chunk ->
                    reply.clear()
                    reply.append(chunk)
                }
                if (reply.isNotBlank()) {
                    eyesAndEarsMonitor.recordLiveCameraObservation(reply.toString())
                }
            }
        }
    }

    fun measureAmbientRoomSound() {
        viewModelScope.launch(Dispatchers.IO) {
            val (_, summary) = eyesAndEarsMonitor.measureAmbientSoundOnce()
            _pimmmmBanner.value = summary
        }
    }

    fun setFocusProfile(profile: com.example.intelligence.FocusModeProfile, durationMinutes: Int? = 45) {
        val msg = attentionFocusEngine.setFocusProfile(profile, durationMinutes)
        _pimmmmBanner.value = msg
    }

    fun drainFocusDigest() {
        val digest = attentionFocusEngine.drainSuppressedDigestSummary()
        _cognitiveWorkspaceOutput.value = digest
        _pimmmmBanner.value = "Displayed Post-Focus Interruption Digest."
    }

    fun runHumanCounselAnalysis(dilemma: String) {
        val tasks = (tasksState.value as? UiState.Success)?.data.orEmpty()
        val report = humanCounselEngine.analyzeCounselSituation(
            situationText = dilemma,
            profile = (profileState.value as? UiState.Success)?.data,
            expenses = vaultRepository.expenses.value,
            tasks = tasks
        )
        _cognitiveWorkspaceOutput.value = report.formatReport()
    }

    fun runThinkingCouncilDeliberation(question: String, useLiveSynthesis: Boolean = true) {
        viewModelScope.launch {
            val res = if (useLiveSynthesis && phoneControlManager.isNetworkConnected()) {
                thinkingCouncil.deliberateWithLiveSynthesisIfAvailable(question)
            } else {
                thinkingCouncil.deliberateLocally(question)
            }
            _cognitiveWorkspaceOutput.value = res.formatReport()
        }
    }

    fun runRealitySimulationScenario(scenario: String) {
        val spent = vaultRepository.expenses.value.filter { !it.category.equals("Income", true) }.sumOf { it.amount }
        val pendingCount = (tasksState.value as? UiState.Success)?.data?.count { !it.completed } ?: 0
        val sim = realitySimulationEngine.simulateScenario(
            scenarioText = scenario,
            monthlyBudgetNaira = settingsState.value.monthlyBudgetNaira,
            currentSpentNaira = spent,
            pendingTasksCount = pendingCount
        )
        _cognitiveWorkspaceOutput.value = sim.formatReport()
    }

    fun runTruthVerificationCheck(claim: String, queryLiveWeb: Boolean = false) {
        viewModelScope.launch {
            val isOnline = phoneControlManager.isNetworkConnected()
            val bundle = if (queryLiveWeb && isOnline) {
                runCatching { webAgent.researchTopic(claim, isAcademicFocus = false) }.getOrNull()
            } else null
            val res = truthVerificationEngine.verifyClaim(
                claim = claim,
                researchBundle = bundle,
                isOnline = isOnline
            )
            _cognitiveWorkspaceOutput.value = res.formatReport()
        }
    }

    fun runStrategicForesightBrief(question: String) {
        val tasks = (tasksState.value as? UiState.Success)?.data.orEmpty()
        val examScores = vaultRepository.examResults.value.map { it.percent }
        val avgExam = if (examScores.isNotEmpty()) examScores.average().toInt() else null
        val report = strategicForesightEngine.synthesizeLongHorizon(
            focusArea = question,
            expenses = vaultRepository.expenses.value,
            monthlyBudget = settingsState.value.monthlyBudgetNaira,
            tasks = tasks,
            sleepLogs = vaultRepository.sleepLogs.value,
            examAveragePercent = avgExam
        )
        _cognitiveWorkspaceOutput.value = report.formatReport()
    }

    fun searchPersonalKnowledgeUniverse(query: String) {
        val notes = (notesState.value as? UiState.Success)?.data.orEmpty()
        val nodes = personalKnowledgeUniverse.buildUnifiedGraph(
            notes = notes,
            pdfs = vaultRepository.pdfs.value,
            memories = memoryManager.memories.value,
            knowledgeEntries = researchKnowledgeEngine.entries.value,
            experimentalFindings = learningLabEngine.investigations.value
        )
        _universeSearchResultState.value = personalKnowledgeUniverse.semanticSearchUniverse(query, nodes)
    }

    fun discoverOpportunitiesLive(focusQuery: String) {
        viewModelScope.launch {
            val profile = (profileState.value as? UiState.Success)?.data
            val (found, err) = opportunityEngine.discoverVerifiedOpportunities(focusQuery, profile)
            _pimmmmBanner.value = err ?: "Found & scored ${found.size} verified opportunity item(s)."
        }
    }

    fun updateOpportunityStatus(id: String, status: com.example.intelligence.OpportunityStatus) {
        opportunityEngine.updateStatus(id, status)
    }

    fun runLearningLabExperiment(subject: String, questionOrFormula: String) {
        viewModelScope.launch {
            val inv = learningLabEngine.runInvestigation(
                subject = subject,
                questionOrFormula = questionOrFormula,
                allowWebLookup = phoneControlManager.isNetworkConnected()
            )
            _cognitiveWorkspaceOutput.value = inv.teachBackSummary
            refreshCommandCentre()
        }
    }

    fun addFutureEventWatch(title: String, condition: String, deadline: String = "Ongoing") {
        val watch = futureEventEngine.addFutureWatch(
            title = title,
            conditionToWatch = condition,
            targetDeadlineLabel = deadline
        )
        _pimmmmBanner.value = "Watching future event: ${watch.title}"
    }

    fun refreshFutureEventWatch(watchId: String) {
        viewModelScope.launch {
            val (_, msg) = futureEventEngine.refreshWatchWithLiveEvidence(watchId)
            _pimmmmBanner.value = msg
        }
    }

    fun deleteFutureEventWatch(watchId: String) {
        futureEventEngine.deleteWatch(watchId)
    }

    fun saveWebBookmarkItem(title: String, url: String) {
        digitalNavigatorEngine.saveBookmark(title, url)
        _pimmmmBanner.value = "Bookmarked $title cleanly."
    }

    fun addWebPageToComparison(title: String, url: String, summary: String) {
        digitalNavigatorEngine.addToComparison(title, url, summary)
        _pimmmmBanner.value = "Added \"$title\" to side-by-side comparison."
    }

    fun generateWebComparisonTable(): String {
        val table = digitalNavigatorEngine.buildStructuredComparisonMarkdown()
        _cognitiveWorkspaceOutput.value = table
        return table
    }

    fun checkUrlPhishingSafety(url: String): com.example.intelligence.UrlSafetyAssessment {
        val res = securityInspector.analyzeUrlSafety(url)
        _urlSafetyResultState.value = res
        refreshCommandCentre()
        return res
    }

    fun runSelfHealingScan() {
        val diag = selfHealingEngine.diagnoseHealth()
        _pimmmmBanner.value = "System Health: ${diag.healthScorePercent}% (${diag.detectedIssues.size} notice(s))."
    }

    fun runSelfHealingRepair() {
        val res = selfHealingEngine.runSafeSelfRepair()
        _pimmmmBanner.value = res.summary
        refreshCommandCentre()
    }

    fun generatePreMeetingBrief(participantOrTopic: String) {
        val notifs = (notificationsState.value as? UiState.Success)?.data.orEmpty()
        _cognitiveWorkspaceOutput.value = interactionEngine.buildPreMeetingBrief(
            counterpart = participantOrTopic,
            purpose = participantOrTopic,
            notifications = notifs,
            memoryManager = memoryManager
        ).formatBrief()
    }

    fun generateNegotiationStrategy(topic: String, batna: String = "") {
        _cognitiveWorkspaceOutput.value = interactionEngine.buildNegotiationStrategy(
            topic = topic,
            userGoal = "Fair mutual outcome",
            fallbackBatna = batna.ifBlank { "Walk away cleanly or defer to alternative option" }
        )
    }

    // --- PHASE 1-10: CYBERSECURITY, INVENTORY, MANAGEMENT, SECURITY & GLOBAL HISTORY ---

    fun startWirelessWifiScan() = cyberCoordinator.wirelessScanner.startWifiScan()
    fun startWirelessBluetoothScan() = cyberCoordinator.wirelessScanner.startBluetoothDiscovery()
    fun rescanWirelessAll() = cyberCoordinator.wirelessScanner.rescanAll()
    fun stopWirelessScans() = cyberCoordinator.wirelessScanner.stopAllScans()
    fun clearWirelessResults() = cyberCoordinator.wirelessScanner.clearResults()

    fun refreshCyberDeviceAnalysis() {
        cyberCoordinator.refreshDeviceAnalysis()
        _pimmmmBanner.value = "Updated local hardware & interface telemetry."
    }

    fun startAuthorizedNetworkRecon(targetScope: String, explicitLabConfirmed: Boolean) {
        cyberCoordinator.networkRecon.startAuthorizedRecon(targetScope, explicitLabConfirmed)
    }

    fun stopNetworkRecon() = cyberCoordinator.networkRecon.stopRecon()

    fun runCyberVulnerabilityAssessment() {
        val list = cyberCoordinator.runFullVulnerabilityAssessment()
        _pimmmmBanner.value = "Vulnerability check completed: ${list.size} finding(s) evaluated."
    }

    fun markCyberVulnerabilityVerified(id: String) {
        cyberCoordinator.vulnerabilityEngine.markVerified(id)
    }

    fun runEthicalHackingLabCheck(scope: com.example.intelligence.AuthorizedLabScope) {
        viewModelScope.launch {
            val (ok, res) = cyberCoordinator.ethicalLabEngine.runAuthorizedSecurityVerification(scope)
            _pimmmmBanner.value = if (ok) {
                "Ethical Hacking Lab finished ${res.size} non-destructive verification(s)."
            } else {
                res.firstOrNull()?.evidence ?: "Scope verification required."
            }
        }
    }

    fun analyzeMalwareSampleUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val rep = cyberCoordinator.malwareEngine.analyzeUri(uri)
            _pimmmmBanner.value = "Analyzed ${rep.fileName}: ${rep.classification.label} (Score ${rep.threatScore}/100)"
        }
    }

    fun analyzeMalwareSampleBytes(fileName: String, bytes: ByteArray): com.example.intelligence.MalwareAnalysisReport {
        val rep = cyberCoordinator.malwareEngine.analyzeBytes(fileName, bytes)
        _pimmmmBanner.value = "Analyzed $fileName: ${rep.classification.label}"
        return rep
    }

    fun startDiagnosticCompanionBridge(port: Int = 8765) {
        val (_, msg) = cyberCoordinator.diagnosticCompanion.startBridgeServer(port)
        _pimmmmBanner.value = msg
    }

    fun toggleDiagnosticCompanionPause(paused: Boolean) {
        cyberCoordinator.diagnosticCompanion.pauseTelemetry(paused)
    }

    fun stopDiagnosticCompanionBridge() {
        cyberCoordinator.diagnosticCompanion.stopBridge()
        _pimmmmBanner.value = "Diagnostic Companion Bridge stopped."
    }

    fun pollRemoteCompanionAgent(url: String, label: String) {
        viewModelScope.launch {
            val (_, msg) = cyberCoordinator.diagnosticCompanion.pollRemoteCompanionAgent(url, label)
            _pimmmmBanner.value = msg
        }
    }

    fun generateCyberSecurityReport() {
        val report = cyberCoordinator.generateSecurityReport()
        _pimmmmBanner.value = "Generated Cybersecurity Report (${report.markdownBody.length} chars)."
    }

    fun executeInventoryCode(language: com.example.intelligence.CodeLanguage, fileName: String, code: String): com.example.intelligence.CodeExecutionResult {
        softwareDevEngine.writeSandboxFileWithBackup(fileName.ifBlank { "scratch.${language.extension}" }, code, isCoreTarget = false, explicitApproval = true)
        return inventoryWorkspaceEngine.executeOrAnalyzeCode(language, fileName, code)
    }

    fun createLabPrototype(
        name: String,
        description: String,
        kind: com.example.intelligence.PrototypeKind,
        language: com.example.intelligence.CodeLanguage,
        sourceCode: String
    ) {
        val p = inventoryWorkspaceEngine.createLabPrototype(name, description, kind, language, sourceCode)
        _pimmmmBanner.value = "Created Lab prototype '${p.name}'."
    }

    fun runIsolatedTestOnPrototype(prototypeId: String): com.example.intelligence.QaSuiteReport {
        val r = inventoryWorkspaceEngine.runIsolatedTestSuite(prototypeId)
        _pimmmmBanner.value = if (r.allPassed) "Isolated Test QA PASSED (${r.durationMs}ms)." else "Isolated Test QA FAILED — check Test report."
        return r
    }

    fun promoteLabPrototypeToApps(prototypeId: String, userConfirmed: Boolean) {
        val (_, msg) = inventoryWorkspaceEngine.promotePrototypeToVerifiedApps(prototypeId, userConfirmed)
        _pimmmmBanner.value = msg
    }

    fun requestAutonomousDevBuild(goal: String, kind: com.example.intelligence.PrototypeKind) {
        inventoryWorkspaceEngine.requestAutonomousPipeline(goal, kind)
        _pimmmmBanner.value = "Autonomous build permission prompt ready."
    }

    fun approveRunAutonomousDevBuild() {
        val (_, msg) = inventoryWorkspaceEngine.approveRunAutonomousPipeline()
        _pimmmmBanner.value = msg
    }

    fun confirmPromoteAutonomousDevBuild() {
        val (_, msg) = inventoryWorkspaceEngine.confirmAutonomousPromoteToApps()
        _pimmmmBanner.value = msg
    }

    fun pauseAutonomousDevBuild() = inventoryWorkspaceEngine.pauseAutonomousPipeline()
    fun cancelAutonomousDevBuild() = inventoryWorkspaceEngine.cancelAndRollbackAutonomousPipeline()

    // --- UPGRADED INVENTORY ACTIONS (CODE BASE AI LAB, 21 LAB TOOLS, ETHICAL HACKING, TEST SANDBOX, PROJECT MAP) ---

    fun clearRequestedInventoryDestination() {
        _requestedInventoryDestination.value = null
    }

    fun runAiLabTool(
        tool: com.example.intelligence.inventory.AiLabToolKind,
        fileName: String,
        language: com.example.intelligence.CodeLanguage,
        code: String,
        secondaryOrTarget: String = "",
        promptOrInstruction: String = "",
        allowOnlineAi: Boolean = false
    ) {
        viewModelScope.launch {
            val res = aiLabEngine.runAiLabTool(
                tool = tool,
                fileName = fileName,
                language = language,
                code = code,
                secondaryCodeOrTarget = secondaryOrTarget,
                promptOrInstruction = promptOrInstruction,
                allowOnlineAi = allowOnlineAi && phoneControlManager.isNetworkConnected()
            )
            _aiLabResultState.value = res
            _pimmmmBanner.value = "${tool.label}: ${res.summary}"
        }
    }

    fun runEditorSelectionAction(
        action: com.example.intelligence.inventory.SelectionActionKind,
        fileName: String,
        language: com.example.intelligence.CodeLanguage,
        selectedSnippet: String,
        fullCode: String
    ) {
        viewModelScope.launch {
            val res = aiLabEngine.runContextualSelectionAction(action, fileName, language, selectedSnippet, fullCode)
            _aiLabResultState.value = res
            _pimmmmBanner.value = "${action.label}: ${res.summary}"
        }
    }

    fun runLabExperimentTool(
        tool: com.example.intelligence.inventory.LabExperimentTool,
        inputA: String,
        inputB: String = "",
        allowLiveNetwork: Boolean = false
    ) {
        viewModelScope.launch {
            val res = labExperimentationToolsEngine.runTool(tool, inputA, inputB, allowLiveNetwork)
            _labToolResultState.value = res
            _pimmmmBanner.value = "${tool.title} [${res.status}]: ${res.summary}"
        }
    }

    fun runEthicalSuiteCategoryA(scope: com.example.intelligence.AuthorizedLabScope, codeSample: String) {
        viewModelScope.launch {
            val res = ethicalHackingSuiteEngine.runCategoryAWebSecurity(scope, codeSample)
            _pimmmmBanner.value = "Category A (Web Security): ${res.count { it.status == "PASS" }}/${res.size} PASS"
        }
    }

    fun runEthicalSuiteCategoryB(codeSample: String) {
        val res = ethicalHackingSuiteEngine.runCategoryBAppSecurity(codeSample)
        _pimmmmBanner.value = "Category B (App Security): ${res.count { it.status == "PASS" }}/${res.size} PASS"
    }

    fun runEthicalSuiteCategoryC(lanHost: String) {
        viewModelScope.launch {
            val res = ethicalHackingSuiteEngine.runCategoryCNetworkDevice(lanHost)
            _pimmmmBanner.value = "Category C (Network & Device): ${res.count { it.status == "PASS" }}/${res.size} PASS"
        }
    }

    fun toggleSecurityChecklistItem(title: String) = ethicalHackingSuiteEngine.toggleChecklistItem(title)
    fun saveSecurityBaseline(label: String) {
        val score = ethicalHackingSuiteEngine.saveCurrentBaselineSnapshot(label)
        _pimmmmBanner.value = score?.let { "Saved baseline '$label': $it%" } ?: "Run checks before saving a baseline."
    }

    fun toggleSandboxNetworkPolicy(id: com.example.intelligence.inventory.SandboxId, enabled: Boolean, allowlistCsv: String) {
        val list = allowlistCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
        inventoryWorkspaceEngine.sandboxProtection.updateQuota(id) {
            it.copy(networkEnabled = enabled, networkAllowlist = list.ifEmpty { it.networkAllowlist })
        }
        _pimmmmBanner.value = "${id.displayName} network=${if (enabled) "ALLOWLIST" else "DISABLED"}"
    }

    fun emergencyStopSandbox(id: com.example.intelligence.inventory.SandboxId) {
        inventoryWorkspaceEngine.sandboxProtection.triggerEmergencyStop(id)
        _pimmmmBanner.value = "Emergency Stop triggered for ${id.displayName}."
    }

    fun resetAndCleanSandbox(id: com.example.intelligence.inventory.SandboxId) {
        val msg = inventoryWorkspaceEngine.sandboxProtection.cleanAndResetSandbox(id)
        _pimmmmBanner.value = msg
    }

    fun runInventoryTestSuite(
        category: com.example.intelligence.inventory.TestSuiteCategory,
        fileName: String,
        language: com.example.intelligence.CodeLanguage,
        code: String
    ) {
        viewModelScope.launch {
            val report = testSuiteRunnerEngine.runSuite(category, fileName, language, code)
            _pimmmmBanner.value = "${category.label}: ${report.overallStatus} (${report.totalDurationMs}ms)"
        }
    }

    fun refreshInventoryLiveProjectMap() {
        val nodes = autonomousSelfDevCoordinator.refreshLiveProjectMap(inventoryWorkspaceEngine)
        _pimmmmBanner.value = "Indexed ${nodes.size} live project architecture node(s)."
    }

    fun createSelfDevUpgradeProposal(
        goal: String,
        targetFile: String,
        language: com.example.intelligence.CodeLanguage,
        currentCode: String,
        proposedCode: String
    ) {
        viewModelScope.launch {
            val prop = autonomousSelfDevCoordinator.createAndVerifySelfDevProposal(goal, targetFile, language, currentCode, proposedCode)
            _pimmmmBanner.value = "Proposal created (${prop.phase.label}, testPassed=${prop.testPassed})."
        }
    }

    fun approveSelfDevProposal(id: String, approved: Boolean) {
        val (_, msg) = autonomousSelfDevCoordinator.approveAndApplyWorkspaceProposal(id, approved)
        _pimmmmBanner.value = msg
    }

    fun rollbackSelfDevProposal(id: String) {
        val (_, msg) = autonomousSelfDevCoordinator.rollbackWorkspaceProposal(id)
        _pimmmmBanner.value = msg
    }

    fun captureScreenOrTextToManagement(rawText: String, sourceLabel: String = "Shared Screen"): com.example.intelligence.ScreenCapturedAssignmentRecord {
        val effective = rawText.trim().ifBlank {
            liveScreenEngine.status.value.lastSummary.ifBlank {
                "No live accessibility/screen capture text available yet — paste or share screen text to extract assignments."
            }
        }
        val rec = managementScreenEngine.analyzeScreenCaptureText(effective, sourceLabel)
        _pimmmmBanner.value = "Saved Management capture: ${rec.title}"
        return rec
    }

    fun updateManagementAssignmentAnswer(id: String, draft: String) = managementScreenEngine.updateGeneratedAnswer(id, draft)
    fun toggleManagementAssignmentDone(id: String, done: Boolean) = managementScreenEngine.toggleCompleted(id, done)

    fun exportManagementAssignmentTxtAndPdf(id: String): com.example.intelligence.ExportedManagementFile {
        val res = managementScreenEngine.exportAssignmentTxtAndPdf(id)
        _pimmmmBanner.value = res.message
        return res
    }

    fun confirmManagementExternalDispatch(id: String, channel: String, confirmed: Boolean) {
        val (_, msg) = managementScreenEngine.requestExternalSubmissionGate(id, channel, confirmed)
        _pimmmmBanner.value = msg
    }

    fun exportEcosystemBackupSnapshot(): String {
        val obj = org.json.JSONObject().apply {
            put("app", "J.A.R.V.I.S.")
            put("exportedAtMillis", System.currentTimeMillis())
            put("settings_handsFree", settingsState.value.handsFreeModeEnabled)
            put("settings_autopilot", settingsState.value.autopilotEnabled)
            put("settings_offlineMode", settingsState.value.offlineModeForced)
            put("verifiedAppsCount", verifiedAppsState.value.size)
            put("prototypesCount", inventoryPrototypesState.value.size)
            put("assignmentsCount", managementAssignmentsState.value.size)
            put("historyCount", globalHistoryState.value.size)
        }
        val json = obj.toString(2)
        _ecosystemBackupPreview.value = json
        globalHistoryStore.record(
            com.example.intelligence.HistoryDomain.SECURITY,
            "Backup & Recovery",
            "Created verified state backup snapshot",
            "Apps=${verifiedAppsState.value.size}, History=${globalHistoryState.value.size}"
        )
        _pimmmmBanner.value = "Created encrypted/JSON state snapshot backup."
        return json
    }

    fun restoreEcosystemBackupSnapshot(rawJson: String): Pair<Boolean, String> {
        return runCatching {
            val obj = org.json.JSONObject(rawJson.trim())
            if (obj.optString("app") != "J.A.R.V.I.S.") {
                return false to "Invalid backup format: missing J.A.R.V.I.S. manifest header."
            }
            vaultRepository.updateSettings {
                it.copy(
                    handsFreeModeEnabled = obj.optBoolean("settings_handsFree", it.handsFreeModeEnabled),
                    autopilotEnabled = obj.optBoolean("settings_autopilot", it.autopilotEnabled),
                    offlineModeForced = obj.optBoolean("settings_offlineMode", it.offlineModeForced)
                )
            }
            globalHistoryStore.record(
                com.example.intelligence.HistoryDomain.SECURITY,
                "Backup Restore",
                "Restored settings snapshot safely",
                "Restored configuration flags cleanly."
            )
            _pimmmmBanner.value = "Backup snapshot restored cleanly."
            true to "Restored configuration snapshot cleanly."
        }.getOrElse { err ->
            false to "Restore failed: ${err.localizedMessage ?: "Malformed JSON"}"
        }
    }

    fun logGlobalHistory(
        domain: com.example.intelligence.HistoryDomain,
        category: String,
        title: String,
        detail: String
    ) {
        globalHistoryStore.record(domain, category, title, detail)
    }

    fun clearHistoryForDomain(domain: com.example.intelligence.HistoryDomain? = null) {
        globalHistoryStore.clearDomain(domain)
    }

    private suspend fun handleInternalizedPreferenceOrSecurityCommand(rawText: String): String? {
        val lower = rawText.lowercase().trim()

        // 1. Monthly Budget update
        if (lower.contains("budget") && (lower.contains("set") || lower.contains("update") || lower.contains("change") || Regex("""\d+""").containsMatchIn(lower))) {
            val digits = Regex("""(\d[\d,]*)""").find(lower)?.groupValues?.get(1)?.replace(",", "")
            val amount = digits?.toDoubleOrNull()
            if (amount != null && amount > 0.0) {
                updateMonthlyBudget(amount)
                if (!settingsState.value.offlineModeForced && phoneControlManager.isNetworkConnected()) {
                    triggerSupabaseSync()
                }
                return "Updated your private monthly budget internally to ₦${amount.toInt()} and queued cloud sync."
            }
        }

        // 2. Morning Greeting schedule / test
        if (lower.contains("morning greeting") || lower.contains("morning briefing") || lower.contains("6 am greeting")) {
            if (lower.contains("test") || lower.contains("run") || lower.contains("play")) {
                triggerMorningBriefing(speakAloud = true)
                return "Running your private morning briefing now."
            }
            val timeMatch = Regex("""(\d{1,2})(?::(\d{2}))?\s*(am|pm)?""").find(lower)
            if (timeMatch != null && (lower.contains("set") || lower.contains("change") || lower.contains("time") || lower.contains("at"))) {
                var hr = timeMatch.groupValues[1].toIntOrNull() ?: 6
                val min = timeMatch.groupValues[2].toIntOrNull() ?: 0
                val amPm = timeMatch.groupValues[3]
                if (amPm == "pm" && hr < 12) hr += 12
                if (amPm == "am" && hr == 12) hr = 0
                updateMorningGreetingSettings(enabled = true, hour = hr.coerceIn(0, 23), minute = min.coerceIn(0, 59))
                return "Morning greeting scheduled internally for ${String.format(java.util.Locale.US, "%02d:%02d", hr.coerceIn(0, 23), min.coerceIn(0, 59))}."
            }
            if (lower.contains("disable") || lower.contains("turn off") || lower.contains("stop")) {
                updateMorningGreetingSettings(false, settingsState.value.greetingStartHour, settingsState.value.greetingStartMinute)
                return "Disabled the morning unlock greeting."
            }
            if (lower.contains("enable") || lower.contains("turn on")) {
                updateMorningGreetingSettings(true, settingsState.value.greetingStartHour, settingsState.value.greetingStartMinute)
                return "Enabled the morning unlock greeting."
            }
        }

        // 3. Personality / Conversation Mode & Voice Persona
        if (lower.contains("personality") || lower.contains("conversation mode") || lower.contains("switch mode") || lower.contains("voice persona")) {
            val matchedMode = JarvisMode.entries.firstOrNull { lower.contains(it.label.lowercase()) || lower.contains(it.name.lowercase()) }
            if (matchedMode != null) {
                selectMode(matchedMode)
                return "Switched conversation style internally to ${matchedMode.label}."
            }
            val matchedPersona = VoicePersona.entries.firstOrNull {
                lower.contains(it.displayLabel.lowercase()) || lower.contains(it.name.lowercase().replace("_", " "))
            } ?: when {
                lower.contains("british") -> VoicePersona.MCU_BRITISH_MALE
                lower.contains("mentor") -> VoicePersona.WARM_MENTOR_MALE
                lower.contains("female") && lower.contains("tutor") -> VoicePersona.BRIGHT_TUTOR_FEMALE
                lower.contains("female") -> VoicePersona.WARM_FEMALE
                lower.contains("us") || lower.contains("american") -> VoicePersona.CRISP_US_MALE
                else -> null
            }
            if (matchedPersona != null) {
                selectVoicePersona(matchedPersona, announce = false)
                return "Voice persona updated internally to ${matchedPersona.displayLabel}."
            }
        }

        // 4. Emergency Medical Profile & SOS
        if (lower.contains("trigger sos") || lower.contains("start sos") || lower.contains("send sos")) {
            triggerSosAlert()
            return "Emergency SOS countdown armed internally (say 'cancel sos' within 5 seconds to abort)."
        }
        if (lower.contains("cancel sos") || lower.contains("stop sos") || lower.contains("abort sos")) {
            cancelSosAlert()
            return "Emergency SOS alert cancelled."
        }
        if (lower.contains("blood group") || lower.contains("genotype") || lower.contains("emergency contact") || lower.contains("medical note")) {
            val cur = vaultRepository.emergencyProfile.value
            val updated = when {
                lower.contains("blood group") -> {
                    val valMatch = Regex("""(?:to|is|:)\s*([A-Za-z0-9+\-]+)""").find(rawText)
                    val bg = valMatch?.groupValues?.get(1)?.trim()
                    if (!bg.isNullOrBlank()) cur.copy(bloodGroup = bg) else cur
                }
                lower.contains("genotype") -> {
                    val valMatch = Regex("""(?:to|is|:)\s*([A-Za-z0-9+\-]+)""").find(rawText)
                    val gt = valMatch?.groupValues?.get(1)?.trim()
                    if (!gt.isNullOrBlank()) cur.copy(genotype = gt) else cur
                }
                lower.contains("emergency contact") || lower.contains("sos contact") -> {
                    val phoneMatch = Regex("""(\+?\d[\d\s\-]{7,})""").find(rawText)?.groupValues?.get(1)?.trim()
                    val namePart = rawText.substringAfter("to", "").substringBefore(phoneMatch ?: "").trim()
                    cur.copy(
                        emergencyContacts = namePart.ifBlank { cur.emergencyContacts },
                        emergencyPhone = phoneMatch ?: cur.emergencyPhone
                    )
                }
                else -> {
                    val noteText = rawText.substringAfter("to", rawText.substringAfter(":", rawText)).trim()
                    if (noteText.isNotBlank()) cur.copy(medicalNotes = noteText) else cur
                }
            }
            saveEmergencyProfile(updated)
            return "Updated your private emergency medical ID internally and synced to Supabase."
        }

        // 5. Internalized App & API Security Audit
        if (lower.contains("app audit") || lower.contains("api audit") || lower.contains("audit installed apps") ||
            (lower.contains("security audit") && !lower.contains("complete"))
        ) {
            runSecurityAppAudit()
            runDiagnostics()
            return "Running internal app & API permission audit cleanly. Results are recorded internally."
        }

        // 6. Manual Supabase Backup & Restore
        if (lower.contains("backup") && (lower.contains("supabase") || lower.contains("now") || lower.contains("run") || lower.contains("all") || lower.contains("create"))) {
            val (_, msg) = performBiweeklySupabaseBackup(forceManual = true)
            exportEcosystemBackupSnapshot()
            return msg
        }
        if (lower.contains("restore") && (lower.contains("supabase") || lower.contains("backup") || lower.contains("emergency") || lower.contains("settings"))) {
            val (pulledEp, backupPayload) = supabaseRepository.pullLatestBackupSnapshotAndEmergencyProfile(currentUserId)
            var restoredItems = 0
            if (pulledEp != null) {
                saveEmergencyProfile(pulledEp)
                restoredItems++
            }
            if (!backupPayload.isNullOrBlank()) {
                runCatching {
                    val obj = org.json.JSONObject(backupPayload)
                    val budget = obj.optDouble("monthlyBudgetNaira", -1.0)
                    if (budget > 0.0) updateMonthlyBudget(budget)
                    val addr = obj.optString("preferredAddress")
                    if (addr.isNotBlank()) vaultRepository.setPreferredAddress(addr)
                    val hr = obj.optInt("greetingStartHour", -1)
                    val min = obj.optInt("greetingStartMinute", -1)
                    if (hr in 0..23 && min in 0..59) {
                        updateMorningGreetingSettings(settingsState.value.morningGreetingEnabled, hr, min)
                    }
                    restoredItems++
                }
            }
            return if (restoredItems > 0) {
                "Restored your settings and emergency profile securely from Supabase."
            } else {
                "No newer backup snapshot found in Supabase yet; local state remains active."
            }
        }

        return null
    }

    fun startFreshChatSession() {
        persistCurrentSessionToVault()
        activeChatSessionId = java.util.UUID.randomUUID().toString()
        _activeChatMessages.value = emptyList()
        ephemeralDeviceMessageIds.clear()
        _streamingReply.value = null
        _pendingImage.value = null
        _replyingToMessage.value = null
        _orchestratorStatusText.value = null
    }

    fun selectSavedChatSession(sessionId: String) {
        val target = savedChatSessions.value.firstOrNull { it.id == sessionId } ?: return
        persistCurrentSessionToVault()
        activeChatSessionId = target.id
        _activeChatMessages.value = target.messages
        ephemeralDeviceMessageIds.clear()
        _streamingReply.value = null
        _pendingImage.value = null
        _replyingToMessage.value = null
    }

    fun deleteSavedChatSession(sessionId: String) {
        vaultRepository.deleteSavedConversationSession(sessionId)
        if (activeChatSessionId == sessionId) {
            activeChatSessionId = java.util.UUID.randomUUID().toString()
            _activeChatMessages.value = emptyList()
            ephemeralDeviceMessageIds.clear()
        }
    }

    private fun isEphemeralDeviceTurn(sender: MessageSender, text: String, mode: JarvisMode): Boolean {
        val clean = text.trim()
        val lower = JarvisOfflineBrain.stripWakePrefix(clean).lowercase()
        if (sender == MessageSender.USER) {
            lastUserCommandForAudit = clean
            val isCmd = JarvisOfflineBrain.isImperativeDeviceCommand(lower) &&
                !JarvisOfflineBrain.isInformationalQuestion(lower)
            if (isCmd) return true
            val quickToggles = listOf(
                "on flashlight", "off flashlight", "turn on flashlight", "turn off flashlight",
                "on torch", "off torch", "on wifi", "off wifi", "wifi on", "wifi off",
                "bluetooth on", "bluetooth off", "mobile data on", "mobile data off",
                "silent mode", "normal mode", "vibrate mode", "lock screen", "go offline", "go online"
            )
            return quickToggles.any { lower == it || lower.startsWith("$it ") }
        }
        if (mode != JarvisMode.TASK) return false
        val quickToggles = listOf(
            "on flashlight", "off flashlight", "turn on flashlight", "turn off flashlight",
            "on torch", "off torch", "on wifi", "off wifi", "wifi on", "wifi off",
            "bluetooth on", "bluetooth off", "mobile data on", "mobile data off",
            "silent mode", "normal mode", "vibrate mode", "lock screen", "go offline", "go online"
        )
        val lastLower = lastUserCommandForAudit.lowercase().trim()
        val isLastUserCmd = (JarvisOfflineBrain.isImperativeDeviceCommand(lastLower) &&
            !JarvisOfflineBrain.isInformationalQuestion(lastLower)) ||
            quickToggles.any { lastLower == it || lastLower.startsWith("$it ") }
        if (isLastUserCmd) return true

        val deviceAckPrefixes = listOf(
            "flashlight ", "wifi ", "wi-fi ", "mobile data ", "bluetooth ",
            "brightness", "volume", "ringer mode ", "hotspot ",
            "do not disturb ", "airplane mode ", "location ", "nfc ",
            "battery saver ", "dark mode ", "auto-rotate ", "auto brightness ",
            "eye protection ", "data saver ", "navigated ", "scrolled ", "tapped ",
            "torch", "display", "lights out", "let there be light"
        )
        return deviceAckPrefixes.any { lower.startsWith(it) || lower.contains(it) }
    }

    private fun persistCurrentSessionToVault() {
        val persistable = _activeChatMessages.value.filterNot { it.id in ephemeralDeviceMessageIds }
        if (persistable.isEmpty()) return
        val firstUser = persistable.firstOrNull { MessageSender.fromRaw(it.sender) == MessageSender.USER }?.text
            ?.replace(Regex("\\n?\\[(?:STUDIO_IMG|ATTACH_MEDIA):[^\\]]+\\]"), "")
            ?.trim()
            ?.take(64)
            ?: persistable.first().text.take(64)
        val preview = persistable.last().text
            .replace(Regex("\\n?\\[(?:STUDIO_IMG|ATTACH_MEDIA):[^\\]]+\\]"), "")
            .trim()
            .take(110)
        vaultRepository.saveConversationSessionSnapshot(
            title = firstUser.ifBlank { "Chat Session" },
            preview = preview,
            messageCount = persistable.size,
            sessionId = activeChatSessionId,
            messages = persistable
        )
    }

    private suspend fun postChatMessage(
        sender: MessageSender,
        text: String,
        mode: JarvisMode,
        hasImage: Boolean = false,
        attachmentPath: String = "",
        attachmentMimeType: String = "",
        attachmentLabel: String = ""
    ): Result<Unit> {
        val isCommandOnly = isEphemeralDeviceTurn(sender, text, mode)
        val record = ChatMessageRecord(
            id = java.util.UUID.randomUUID().toString(),
            userId = currentUserId,
            sender = sender.name,
            text = text,
            mood = mode.name,
            hasImage = hasImage,
            attachmentPath = attachmentPath,
            attachmentMimeType = attachmentMimeType,
            attachmentLabel = attachmentLabel
        )
        _activeChatMessages.update { it + record }

        if (isCommandOnly) {
            ephemeralDeviceMessageIds.add(record.id)
            if (sender == MessageSender.JARVIS) {
                vaultRepository.recordInternalCommandAudit(lastUserCommandForAudit, text)
            }
            return Result.success(Unit)
        }

        persistCurrentSessionToVault()
        return repository.addMessage(
            sender = sender,
            text = text,
            mode = mode,
            hasImage = hasImage,
            attachmentPath = attachmentPath,
            attachmentMimeType = attachmentMimeType,
            attachmentLabel = attachmentLabel
        )
    }

    private fun speakIfUnmuted(text: String) {
        if (!_isMuted.value) {
            val timetable = (timetableState.value as? UiState.Success)?.data.orEmpty()
            val policy = mediaEngine.evaluateAnnouncementPolicy(text, timetable = timetable)
            val focusBlocked = attentionFocusEngine.state.value.profile.blocksNonVip &&
                !text.contains("emergency", ignoreCase = true) &&
                !text.contains("sos", ignoreCase = true)
            if (policy.shouldSpeakAloud && !focusBlocked) {
                val focusState = attentionFocusEngine.state.value
                val isFocusActive = focusState.profile != com.example.intelligence.FocusModeProfile.NORMAL
                val adaptive = com.example.intelligence.AdaptiveInteractionEngine.evaluateInteractionContext(
                    userText = "${lastUserSpeechContext} $text".trim(),
                    isFocusOrQuietActive = isFocusActive,
                    focusLabel = focusState.profile.label
                )
                val safeMode = com.example.intelligence.SpeechProsodyPlanner.evaluateDeliveryModeForContext(
                    userInput = lastUserSpeechContext,
                    replyText = text,
                    isFocusOrQuietActive = isFocusActive
                )
                val finalDelivery = if (safeMode == com.example.intelligence.SpeechProsodyPlanner.VocalDeliveryMode.SERIOUS_URGENT) {
                    safeMode
                } else {
                    adaptive.deliveryMode
                }
                speechManager.speak(text, deliveryMode = finalDelivery)
            }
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
        cyberCoordinator.wirelessScanner.stopAllScans()
        cyberCoordinator.networkRecon.stopRecon()
        cyberCoordinator.diagnosticCompanion.stopBridge()
        JarvisCommandBus.isUiActive = false
        examTimerJob?.cancel()
        recordingEngine.stopPlayback()
        speechManager.release()
    }
}
