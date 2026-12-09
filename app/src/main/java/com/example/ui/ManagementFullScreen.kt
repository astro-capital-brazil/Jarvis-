package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PresentToAll
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.hardware.JarvisPermissionManager
import com.example.hardware.PermissionAuditEntry
import com.example.intelligence.HistoryDomain
import com.example.intelligence.ScreenCapturedAssignmentRecord
import com.example.model.CallButlerLog
import com.example.model.CreationItem
import com.example.model.DraftReplyState
import com.example.model.EmergencyProfile
import com.example.model.ExpenseItem
import com.example.model.FavouriteMediaItem
import com.example.model.HealthSleepLog
import com.example.model.InboxNotification
import com.example.model.PdfVaultItem
import com.example.model.ScamAlertItem
import com.example.model.TaskItem
import com.example.model.TimelineEntry
import com.example.model.TimetableEntry
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.JarvisViewModel
import java.io.File

private enum class ManagementSubTab(val label: String) {
    ASSIGNMENTS("Screen Assignments"),
    SCHEDULE("Schedule & Inbox"),
    WORKSPACE("Missions, Money & Media"),
    HISTORY("History")
}

@Composable
fun ManagementFullScreen(
    viewModel: JarvisViewModel,
    assignments: List<ScreenCapturedAssignmentRecord>,
    isScreenSharing: Boolean,
    tasks: List<TaskItem>,
    timetable: List<TimetableEntry>,
    notifications: List<InboxNotification>,
    draftReply: DraftReplyState?,
    pdfs: List<PdfVaultItem>,
    timeline: List<TimelineEntry>,
    favourites: List<FavouriteMediaItem>,
    expenses: List<ExpenseItem>,
    creations: List<CreationItem>,
    callButlerLogs: List<CallButlerLog>,
    sleepLogs: List<HealthSleepLog>,
    scamAlerts: List<ScamAlertItem>,
    emergencyProfile: EmergencyProfile,
    missions: List<com.example.intelligence.MissionRecord>,
    academicAssignments: List<com.example.intelligence.AcademicAssignmentRecord>,
    proactiveAlerts: List<com.example.intelligence.ProactiveAlertItem>,
    predictions: List<com.example.intelligence.PredictionInsight>,
    triagedThreads: List<com.example.intelligence.CommunicationThreadSummary>,
    digitalTwin: com.example.intelligence.DigitalTwinSnapshot?,
    companionBridge: com.example.intelligence.CompanionDeviceBridgeConfig,
    pairedBluetoothDevices: List<String>,
    savedLocations: List<com.example.intelligence.SavedLocationPlace>,
    revokedPermissions: List<PermissionAuditEntry>,
    commandCentreState: CommandCentreUiState,
    recordingStatus: com.example.intelligence.RecordingStatusSnapshot,
    recordedClips: List<com.example.intelligence.RecordedAudioClip>,
    attentionFocus: com.example.intelligence.AttentionFocusState,
    selfHealingDiagnostic: com.example.intelligence.SelfHealingDiagnostic?,
    futureWatches: List<com.example.intelligence.FutureEventWatch>,
    opportunities: List<com.example.intelligence.TrackedOpportunity>,
    learningInvestigations: List<com.example.intelligence.LabInvestigation>,
    voiceDiagnostics: String,
    simulationResult: com.example.intelligence.SimulationLabResult?,
    cognitiveOutput: String?,
    urlSafetyResult: com.example.intelligence.UrlSafetyAssessment?,
    universeResult: com.example.intelligence.KnowledgeUniverseQueryResult?,
    weatherSummary: String,
    isGeneratingImage: Boolean,
    monthlyBudgetNaira: Double,
    reminderLeadMinutes: Set<Int>,
    globalHistory: List<com.example.intelligence.GlobalHistoryEvent>,
    onStartScreenShare: () -> Unit,
    onStopScreenShare: () -> Unit,
    onUploadPdf: () -> Unit,
    onSnapHandwrittenNote: () -> Unit,
    onAskAboutPdf: (PdfVaultItem, String) -> Unit,
    onNavigateToChatWithPrompt: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {}

    var menuOpen by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(ManagementSubTab.ASSIGNMENTS) }
    var captureInputText by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("ALL") }
    var confirmDispatchRecord by remember { mutableStateOf<ScreenCapturedAssignmentRecord?>(null) }

    val filteredAssignments = remember(assignments, filterMode) {
        when (filterMode) {
            "PENDING" -> assignments.filter { !it.isCompleted }
            "COMPLETED" -> assignments.filter { it.isCompleted }
            else -> assignments
        }
    }

    val menuSections = remember(activeTab, isScreenSharing) {
        listOf(
            GptMenuSection(
                heading = "MANAGEMENT WORKSPACES",
                items = listOf(
                    GptMenuActionItem(
                        label = "Screen Assignments",
                        icon = Icons.Filled.Assignment,
                        testTag = "management_tab_assignments",
                        selected = activeTab == ManagementSubTab.ASSIGNMENTS,
                        onClick = { activeTab = ManagementSubTab.ASSIGNMENTS }
                    ),
                    GptMenuActionItem(
                        label = "Schedule & Inbox",
                        icon = Icons.Filled.NotificationsActive,
                        testTag = "management_tab_schedule",
                        selected = activeTab == ManagementSubTab.SCHEDULE,
                        onClick = { activeTab = ManagementSubTab.SCHEDULE }
                    ),
                    GptMenuActionItem(
                        label = "Missions, Money & Media",
                        icon = Icons.Filled.Dashboard,
                        testTag = "management_tab_workspace",
                        selected = activeTab == ManagementSubTab.WORKSPACE,
                        onClick = { activeTab = ManagementSubTab.WORKSPACE }
                    ),
                    GptMenuActionItem(
                        label = "Management History",
                        icon = Icons.Filled.History,
                        testTag = "management_tab_history",
                        selected = activeTab == ManagementSubTab.HISTORY,
                        onClick = { activeTab = ManagementSubTab.HISTORY }
                    )
                )
            ),
            GptMenuSection(
                heading = "SCREEN SHARING",
                items = listOf(
                    GptMenuActionItem(
                        label = if (isScreenSharing) "Stop Screen Sharing" else "Start Screen Sharing",
                        icon = Icons.Filled.PresentToAll,
                        testTag = "management_toggle_screen_share_btn",
                        badgeText = if (isScreenSharing) "Active" else "Off",
                        accentColor = if (isScreenSharing) EmeraldOnline else StarkGold,
                        onClick = {
                            if (isScreenSharing) onStopScreenShare() else onStartScreenShare()
                        }
                    )
                )
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .navigationBarsPadding()
            .testTag("management_fullscreen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GptWorkspaceTopBar(
                title = "Management",
                subtitle = activeTab.label,
                accentColor = ArcCyan,
                menuButtonTestTag = "management_gpt_menu_btn",
                rightBadgeText = if (isScreenSharing) "Sharing ON" else null,
                onOpenMenu = { menuOpen = true }
            )

            when (activeTab) {
                ManagementSubTab.ASSIGNMENTS -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Surface(
                                color = HudSurface,
                                border = BorderStroke(1.dp, HudSurfaceBorder),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Share-Screen Assignment & Task Extractor", fontWeight = FontWeight.Bold, color = TextPrimary)
                                    Text(
                                        "Extracts questions/tasks strictly separated from generated draft answers. Requires confirmation before any external dispatch.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                    OutlinedTextField(
                                        value = captureInputText,
                                        onValueChange = { captureInputText = it },
                                        label = { Text("Paste or capture screen announcement / assignment text") },
                                        minLines = 3,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("management_capture_input")
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                viewModel.captureScreenOrTextToManagement(captureInputText)
                                                captureInputText = ""
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black),
                                            modifier = Modifier.testTag("management_extract_btn")
                                        ) {
                                            Text("Extract Questions & Save")
                                        }
                                        OutlinedButton(onClick = {
                                            viewModel.captureScreenOrTextToManagement("", "Active Live Screen Snapshot")
                                        }) {
                                            Text("Pull Screen Feed")
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("ALL" to "All (${assignments.size})", "PENDING" to "Pending", "COMPLETED" to "Completed").forEach { (key, lbl) ->
                                    FilterChip(
                                        selected = filterMode == key,
                                        onClick = { filterMode = key },
                                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }

                        filteredAssignments.forEach { rec ->
                            item(key = rec.id) {
                                Surface(
                                    color = HudSurface,
                                    border = BorderStroke(1.dp, if (rec.isCompleted) EmeraldOnline.copy(alpha = 0.55f) else HudSurfaceBorder),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(rec.title, fontWeight = FontWeight.Bold, color = TextPrimary)
                                                Text("Deadline: ${rec.detectedDeadline} • ${rec.sourceLabel}", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                                            }
                                            Checkbox(
                                                checked = rec.isCompleted,
                                                onCheckedChange = { viewModel.toggleManagementAssignmentDone(rec.id, it) }
                                            )
                                        }

                                        Surface(color = HudSurfaceElevated, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text("[EXTRACTED QUESTIONS / PROMPT]", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = ArcCyan)
                                                rec.extractedPromptOrQuestions.forEachIndexed { idx, q ->
                                                    Text("${idx + 1}. $q", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                                }
                                            }
                                        }

                                        var answerDraft by remember(rec.id, rec.generatedAnswerDraft) { mutableStateOf(rec.generatedAnswerDraft) }
                                        Surface(color = HudSurfaceElevated, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text("[GENERATED ANSWER DRAFT — VERIFY BEFORE SUBMITTING]", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = StarkGold)
                                                OutlinedTextField(
                                                    value = answerDraft,
                                                    onValueChange = {
                                                        answerDraft = it
                                                        viewModel.updateManagementAssignmentAnswer(rec.id, it)
                                                    },
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                        }

                                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = { viewModel.exportManagementAssignmentTxtAndPdf(rec.id) },
                                                modifier = Modifier.testTag("management_export_txt_pdf_btn")
                                            ) {
                                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.size(4.dp))
                                                Text("Export TXT & PDF")
                                            }
                                            if (rec.exportedPdfPath.isNotBlank() && File(rec.exportedPdfPath).exists()) {
                                                OutlinedButton(onClick = {
                                                    runCatching {
                                                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(rec.exportedPdfPath))
                                                        val share = Intent(Intent.ACTION_SEND).apply {
                                                            type = "application/pdf"
                                                            putExtra(Intent.EXTRA_STREAM, uri)
                                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        }
                                                        context.startActivity(Intent.createChooser(share, "Share Exported PDF"))
                                                    }
                                                }) {
                                                    Text("Share PDF")
                                                }
                                            }
                                            OutlinedButton(onClick = { confirmDispatchRecord = rec }) {
                                                Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.size(4.dp))
                                                Text("Submit / Send")
                                            }
                                        }
                                        if (rec.exportedPdfPath.isNotBlank()) {
                                            Text("Saved: ${File(rec.exportedTxtPath).name} & ${File(rec.exportedPdfPath).name}", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                                        }
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(24.dp)) }
                    }
                }

                ManagementSubTab.SCHEDULE -> {
                    ScheduleInboxPane(
                        tasks = tasks,
                        timetable = timetable,
                        notifications = notifications,
                        draftReply = draftReply,
                        onToggleTask = { viewModel.toggleTask(it) },
                        onAddTask = { t, due -> viewModel.addTask(t, due) },
                        onDeleteTask = { viewModel.deleteTask(it) },
                        onAddTimetable = { c, d, tm, v, l -> viewModel.addTimetableEntry(c, d, tm, v, l) },
                        onDeleteTimetable = { viewModel.deleteTimetableEntry(it) },
                        onSimulateNotification = { viewModel.simulateIncomingNotification() },
                        onSelectNotificationReply = { viewModel.selectNotificationForReply(it) },
                        onUpdateDraftText = { viewModel.updateDraftText(it) },
                        onSendDraftReply = { viewModel.sendDraftReply() },
                        reminderLeadMinutes = reminderLeadMinutes,
                        onToggleLeadMinute = { min -> viewModel.toggleReminderLeadMinute(min) },
                        onImportTimetableText = { text -> viewModel.parseAndImportTimetableDocument(text) },
                        onSyncCalendar = { viewModel.syncTimetableToAndroidCalendar() },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp)
                    )
                }

                ManagementSubTab.WORKSPACE -> {
                    DashboardScreen(
                        pdfs = pdfs,
                        timeline = timeline,
                        timetable = timetable,
                        tasks = tasks,
                        favourites = favourites,
                        expenses = expenses,
                        monthlyBudgetNaira = monthlyBudgetNaira,
                        creations = creations,
                        callButlerLogs = callButlerLogs,
                        sleepLogs = sleepLogs,
                        scamAlerts = scamAlerts,
                        emergencyProfile = emergencyProfile,
                        weatherSummary = weatherSummary,
                        initialSection = DashboardSection.MISSIONS,
                        onUploadPdf = onUploadPdf,
                        onSnapHandwrittenNote = onSnapHandwrittenNote,
                        onAskPdf = onAskAboutPdf,
                        onReadPdfAloud = { viewModel.readPdfAloud(it) },
                        onShareFile = { path, mime, pkg -> viewModel.shareFile(path, mime, pkg) },
                        onSetPdfReminder = { id, t -> viewModel.setPdfReminder(id, t) },
                        onUpdatePdfProgress = { id, p -> viewModel.updatePdfProgress(id, p) },
                        onDeletePdf = { viewModel.deletePdf(it) },
                        onAiBuildTimetable = { viewModel.generateAndSaveSemesterTimetable() },
                        onDeleteTimetable = { viewModel.deleteTimetableEntry(it) },
                        onToggleTask = { viewModel.toggleTask(it) },
                        onDeleteFavourite = { viewModel.deleteFavourite(it) },
                        onPlayFavourite = { songTitle -> onNavigateToChatWithPrompt("Play $songTitle") },
                        onAddExpense = { t, a, c -> viewModel.addManualExpense(t, a, c) },
                        onDeleteExpense = { viewModel.deleteExpense(it) },
                        onUpdateBudget = { viewModel.updateMonthlyBudget(it) },
                        onCreateSlides = { viewModel.createSlidesDeck(it) },
                        onCreatePoster = { title, sub, body -> viewModel.createPosterImage(title, sub, body) },
                        isGeneratingImage = isGeneratingImage,
                        onGenerateAiImage = { viewModel.generateAiImage(it) },
                        onRefineImage = { path, instr -> viewModel.refineImageWithInstruction(instr, path) },
                        onCreateGraphicCard = { cardType, title, sub, body -> viewModel.createGraphicCard(cardType, title, sub, body) },
                        onDeleteCreation = { viewModel.deleteCreation(it) },
                        onLogSleep = { start, wake, hrs, note -> viewModel.logSleep(start, wake, hrs, note) },
                        onSaveEmergencyProfile = { viewModel.saveEmergencyProfile(it) },
                        onTriggerSos = { viewModel.triggerSosAlert() },
                        onCancelSos = { viewModel.cancelSosAlert() },
                        commandCentreState = commandCentreState,
                        commandCentreActions = remember(viewModel) {
                            CommandCentreActions(
                                onRefreshCommandCentre = { viewModel.refreshCommandCentre() },
                                onSetOperatingMode = { viewModel.setOperatingMode(it) },
                                onCreateWorkflow = { n, t, i, a -> viewModel.createWorkflow(n, t, i, a) },
                                onToggleWorkflow = { id, en -> viewModel.toggleWorkflow(id, en) },
                                onRunWorkflowNow = { viewModel.runWorkflowNow(it) },
                                onCancelWorkflow = { viewModel.cancelWorkflow(it) },
                                onFlushOfflineQueue = { viewModel.flushOfflineQueueNow() },
                                onCreateDynamicAgent = { n, r, ins, b -> viewModel.createDynamicAgent(n, r, ins, b) },
                                onRetireDynamicAgent = { viewModel.retireDynamicAgent(it) },
                                onApproveFileProposal = { viewModel.approveFileOrganizationProposal(it) },
                                onToggleCapability = { id, en -> viewModel.toggleCapabilityPack(id, en) },
                                onProposeEvolution = { t, s -> viewModel.proposeSelfEvolution(t, s) },
                                onApproveEvolution = { viewModel.approveSelfEvolution(it) },
                                onRollbackEvolution = { viewModel.rollbackSelfEvolution(it) },
                                onAddKnowledgeEntry = { d, t, c -> viewModel.addKnowledgeVaultEntry(d, t, c) },
                                onExportFinanceReport = { viewModel.exportFinanceCsvReport() },
                                onRunSecurityAppAudit = { viewModel.runSecurityAppAudit() }
                            )
                        },
                        missions = missions,
                        academicAssignments = academicAssignments,
                        proactiveAlerts = proactiveAlerts,
                        predictions = predictions,
                        triagedThreads = triagedThreads,
                        digitalTwin = digitalTwin,
                        companionBridge = companionBridge,
                        pairedBluetoothDevices = pairedBluetoothDevices,
                        onScheduleMission = { t, g, p, steps -> viewModel.scheduleMission(t, g, p, steps) },
                        onPauseMission = { viewModel.pauseMission(it) },
                        onResumeMission = { viewModel.resumeMission(it) },
                        onCancelMission = { viewModel.cancelMission(it) },
                        onCycleMissionPriority = { viewModel.cycleMissionPriority(it) },
                        onRunMissionTick = { viewModel.runMissionTickNow() },
                        onRefreshInsights = { viewModel.refreshPredictiveAndProactiveInsights() },
                        onDismissProactiveAlert = { viewModel.dismissProactiveAlert(it) },
                        onSolveAssignment = { hw -> viewModel.solveAcademicAssignment(hw) },
                        onLaunchEmailDraft = { viewModel.launchConfirmedEmailDraft(it) },
                        onRefreshTwin = { viewModel.refreshDigitalTwin() },
                        onSaveCompanionWebhook = { url, lbl -> viewModel.saveCompanionWebhook(url, lbl) },
                        onDispatchCompanionAction = { cmd, note -> viewModel.dispatchCompanionActionWithConfirm(cmd, note) },
                        revokedPermissions = revokedPermissions,
                        savedLocations = savedLocations,
                        onSaveLocation = { label, category, address -> viewModel.saveNamedLocation(label, category, address) },
                        onRemoveLocation = { viewModel.removeNamedLocation(it) },
                        onNavigateLocation = { dest -> viewModel.sendUserMessage("Navigate to $dest", activity) },
                        onRotatePairingSecret = { viewModel.rotateCrossDeviceSecret() },
                        pairingSecretPreview = viewModel.getPairingSecretPreview(),
                        onOpenPermissionsSettings = { JarvisPermissionManager.openAppPermissionSettings(context) },
                        advancedState = AdvancedIntelligenceUiState(
                            simulationResult = simulationResult,
                            cognitiveOutput = cognitiveOutput,
                            recordingStatus = recordingStatus,
                            recordedClips = recordedClips,
                            voiceDiagnostics = voiceDiagnostics,
                            universeResult = universeResult,
                            opportunities = opportunities,
                            learningInvestigations = learningInvestigations,
                            futureWatches = futureWatches,
                            attentionFocus = attentionFocus,
                            urlSafetyResult = urlSafetyResult,
                            selfHealingDiagnostic = selfHealingDiagnostic
                        ),
                        advancedActions = remember(viewModel, context) {
                            AdvancedIntelligenceActions(
                                onRunMathSim = { viewModel.runSimulationLabMath(it) },
                                onRunSqlSim = { viewModel.runSimulationLabSql(it) },
                                onRunApiSandbox = { u, m, l -> viewModel.runSimulationLabApi(u, m, l) },
                                onSaveSandboxCode = { p, c -> viewModel.saveSandboxLabFile(p, c) },
                                onRollbackSandboxCode = { viewModel.rollbackSandboxLabFile(it) },
                                onRunHumanCounsel = { viewModel.runHumanCounselAnalysis(it) },
                                onRunThinkingCouncil = { viewModel.runThinkingCouncilDeliberation(it) },
                                onRunRealitySim = { viewModel.runRealitySimulationScenario(it) },
                                onRunTruthVerify = { c, w -> viewModel.runTruthVerificationCheck(c, w) },
                                onRunStrategicForesight = { viewModel.runStrategicForesightBrief(it) },
                                onGenerateMeetingBrief = { viewModel.generatePreMeetingBrief(it) },
                                onGenerateNegotiation = { t, b -> viewModel.generateNegotiationStrategy(t, b) },
                                onStartRecording = { title ->
                                    val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (!hasMic) micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    else viewModel.startAudioRecordingSession(title)
                                },
                                onPauseRecording = { viewModel.pauseAudioRecordingSession() },
                                onResumeRecording = { viewModel.resumeAudioRecordingSession() },
                                onStopRecording = { viewModel.stopAudioRecordingSession() },
                                onPlayClip = { viewModel.playRecordedClip(it) },
                                onStopPlayback = { viewModel.stopRecordedPlayback() },
                                onDeleteClip = { viewModel.deleteRecordedClip(it) },
                                onAnalyzeClipAi = { viewModel.analyzeRecordedClipWithAi(it) },
                                onShareClipFile = { path -> viewModel.shareFile(path, "audio/mp4", null) },
                                onSearchUniverse = { viewModel.searchPersonalKnowledgeUniverse(it) },
                                onDiscoverOpportunities = { viewModel.discoverOpportunitiesLive(it) },
                                onUpdateOpportunityStatus = { id, st -> viewModel.updateOpportunityStatus(id, st) },
                                onRunLearningLab = { s, q -> viewModel.runLearningLabExperiment(s, q) },
                                onAddFutureWatch = { t, c, d -> viewModel.addFutureEventWatch(t, c, d) },
                                onRefreshFutureWatch = { viewModel.refreshFutureEventWatch(it) },
                                onDeleteFutureWatch = { viewModel.deleteFutureEventWatch(it) },
                                onSetFocusProfile = { prof, mins -> viewModel.setFocusProfile(prof, mins) },
                                onDrainFocusDigest = { viewModel.drainFocusDigest() },
                                onScanUrlSafety = { viewModel.checkUrlPhishingSafety(it) },
                                onRunSelfHealScan = { viewModel.runSelfHealingScan() },
                                onRunSelfHealRepair = { viewModel.runSelfHealingRepair() }
                            )
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                ManagementSubTab.HISTORY -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            GlobalHistorySection(
                                events = globalHistory,
                                domainFilter = HistoryDomain.MANAGEMENT,
                                historyStore = viewModel.globalHistoryStore,
                                onClearDomain = { viewModel.clearHistoryForDomain(it) }
                            )
                        }
                    }
                }
            }
        }

        GptWorkspaceMenuDrawer(
            visible = menuOpen,
            workspaceTitle = "Management",
            dashboardTestTag = "management_back_btn",
            sections = menuSections,
            onDashboardClick = onBack,
            onDismiss = { menuOpen = false }
        )
    }

    confirmDispatchRecord?.let { rec ->
        AlertDialog(
            onDismissRequest = { confirmDispatchRecord = null },
            containerColor = HudSurface,
            title = { Text("Confirm External Submission", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Confirm that you reviewed [Generated Answer Draft] separately from the extracted prompt for \"${rec.title}\" before sharing or submitting.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.confirmManagementExternalDispatch(rec.id, "Email / Portal Share", confirmed = true)
                    confirmDispatchRecord = null
                }) { Text("Confirm & Proceed") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDispatchRecord = null }) { Text("Cancel") }
            }
        )
    }
}
