package com.example.ui

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PresentToAll
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.ChatMessageRecord
import com.example.model.JarvisMode
import com.example.model.MessageSender
import com.example.model.UiState
import com.example.model.VoiceGender
import com.example.ui.theme.AlertCrimson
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
import com.example.viewmodel.JarvisResearchClassifier
import com.example.viewmodel.JarvisViewModel

enum class JarvisDestination {
    CHAT,
    SETTINGS,
    LEARN,
    INVENTORY,
    MANAGEMENT,
    ACCESSIBILITY,
    SECURITY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JarvisScreen(
    viewModel: JarvisViewModel,
    onSignOut: () -> Unit,
    onAuthSuccess: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val clipboard = LocalClipboardManager.current

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val timetableState by viewModel.timetableState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val notesState by viewModel.notesState.collectAsStateWithLifecycle()
    val imagesState by viewModel.imagesState.collectAsStateWithLifecycle()
    val supabaseConfig by viewModel.supabaseConfig.collectAsStateWithLifecycle()
    val pdfs by viewModel.pdfsState.collectAsStateWithLifecycle()
    val timeline by viewModel.timelineState.collectAsStateWithLifecycle()
    val favourites by viewModel.favouritesState.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val gombeYolaWeather by viewModel.gombeYolaWeather.collectAsStateWithLifecycle()
    val uiLayoutConfig by viewModel.uiLayoutConfig.collectAsStateWithLifecycle()

    val deviceControls by viewModel.deviceControls.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val activeMode by viewModel.activeMode.collectAsStateWithLifecycle()
    val isMuted by viewModel.isMuted.collectAsStateWithLifecycle()
    val draftReply by viewModel.draftReply.collectAsStateWithLifecycle()
    val pendingImage by viewModel.pendingImage.collectAsStateWithLifecycle()
    val replyingToMessage by viewModel.replyingToMessage.collectAsStateWithLifecycle()
    val pimmmmBanner by viewModel.pimmmmBanner.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()
    val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
    val orchestratorStatusText by viewModel.orchestratorStatusText.collectAsStateWithLifecycle()
    val briefingText by viewModel.briefingText.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val isAlwaysListening by viewModel.isAlwaysListening.collectAsStateWithLifecycle()
    val isScreenSharing by viewModel.isScreenSharing.collectAsStateWithLifecycle()
    val showOneTimePermPrompt by viewModel.showOneTimePermPrompt.collectAsStateWithLifecycle()
    val expenses by viewModel.expensesState.collectAsStateWithLifecycle()
    val creations by viewModel.creationsState.collectAsStateWithLifecycle()
    val callButlerLogs by viewModel.callButlerLogsState.collectAsStateWithLifecycle()
    val sleepLogs by viewModel.sleepLogsState.collectAsStateWithLifecycle()
    val scamAlerts by viewModel.scamAlertsState.collectAsStateWithLifecycle()
    val emergencyProfile by viewModel.emergencyProfileState.collectAsStateWithLifecycle()
    val portalCredentials by viewModel.portalCredentialsState.collectAsStateWithLifecycle()
    val diagnosticReport by viewModel.diagnosticReport.collectAsStateWithLifecycle()
    val activeWebPortalUrl by viewModel.activeWebPortalUrl.collectAsStateWithLifecycle()
    val isVoiceReadingActive by viewModel.isVoiceReadingActive.collectAsStateWithLifecycle()
    val systemConsciousness by viewModel.systemConsciousness.collectAsStateWithLifecycle()
    val autopilotLogs by viewModel.autopilotLogs.collectAsStateWithLifecycle()
    val isGeneratingImage by viewModel.isGeneratingImage.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val pendingConfirmationQueue by viewModel.pendingConfirmationQueueState.collectAsStateWithLifecycle()
    val pendingContactCandidates by viewModel.pendingContactCandidatesState.collectAsStateWithLifecycle()
    val savedLocations by viewModel.savedLocationsState.collectAsStateWithLifecycle()
    val revokedPermissions by viewModel.revokedPermissionsState.collectAsStateWithLifecycle()
    val pendingAutopilotProposal by viewModel.pendingAutopilotProposal.collectAsStateWithLifecycle()

    val screenPerceptionStatus by viewModel.screenPerceptionStatus.collectAsStateWithLifecycle()
    val audioPerceptionState by viewModel.audioPerceptionState.collectAsStateWithLifecycle()
    val missions by viewModel.missionsState.collectAsStateWithLifecycle()
    val academicAssignments by viewModel.academicAssignmentsState.collectAsStateWithLifecycle()
    val proactiveAlerts by viewModel.proactiveAlertsState.collectAsStateWithLifecycle()
    val predictions by viewModel.predictionsState.collectAsStateWithLifecycle()
    val triagedThreads by viewModel.triagedThreadsState.collectAsStateWithLifecycle()
    val digitalTwin by viewModel.digitalTwinState.collectAsStateWithLifecycle()
    val companionBridge by viewModel.companionBridgeState.collectAsStateWithLifecycle()
    val pairedBluetoothDevices by viewModel.pairedBluetoothNamesState.collectAsStateWithLifecycle()
    val commandCentreState by viewModel.commandCentreState.collectAsStateWithLifecycle()

    val learnRoute by viewModel.learnRouteState.collectAsStateWithLifecycle()
    val activeStudySession by viewModel.activeStudySessionState.collectAsStateWithLifecycle()
    val allStudySessions by viewModel.studySessionsState.collectAsStateWithLifecycle()
    val isStudyThinking by viewModel.isStudyThinkingState.collectAsStateWithLifecycle()
    val studyStreamingReply by viewModel.studyStreamingReplyState.collectAsStateWithLifecycle()
    val studyOrchestratorStatus by viewModel.studyOrchestratorStatusState.collectAsStateWithLifecycle()
    val pendingStudyImage by viewModel.pendingStudyImageState.collectAsStateWithLifecycle()
    val replyingToStudyMessage by viewModel.replyingToStudyMessageState.collectAsStateWithLifecycle()
    val studyDraftText by viewModel.studyDraftTextState.collectAsStateWithLifecycle()
    val learnAssessmentState by viewModel.learnAssessmentState.collectAsStateWithLifecycle()
    val learnHistory by viewModel.learnHistoryState.collectAsStateWithLifecycle()
    val selectedHistoryRecord by viewModel.selectedHistoryRecordState.collectAsStateWithLifecycle()
    val navigateToLearnSignal by viewModel.navigateToLearnSignal.collectAsStateWithLifecycle()
    val activeStudyBrainLabel by viewModel.activeStudyBrainLabel.collectAsStateWithLifecycle()

    val recordingStatus by viewModel.recordingStatusState.collectAsStateWithLifecycle()
    val recordedClips by viewModel.recordedClipsState.collectAsStateWithLifecycle()
    val eyesAndEarsStatus by viewModel.eyesAndEarsState.collectAsStateWithLifecycle()
    val attentionFocus by viewModel.attentionFocusState.collectAsStateWithLifecycle()
    val selfHealingDiagnostic by viewModel.selfHealingState.collectAsStateWithLifecycle()
    val futureWatches by viewModel.futureWatchesState.collectAsStateWithLifecycle()
    val opportunities by viewModel.opportunitiesState.collectAsStateWithLifecycle()
    val learningInvestigations by viewModel.learningLabState.collectAsStateWithLifecycle()
    val webComparisonBasket by viewModel.webComparisonState.collectAsStateWithLifecycle()
    val voiceDiagnostics by viewModel.voiceDiagnosticsState.collectAsStateWithLifecycle()
    val simulationResult by viewModel.simulationLabResultState.collectAsStateWithLifecycle()
    val cognitiveOutput by viewModel.cognitiveWorkspaceOutput.collectAsStateWithLifecycle()
    val urlSafetyResult by viewModel.urlSafetyResultState.collectAsStateWithLifecycle()
    val universeResult by viewModel.universeSearchResultState.collectAsStateWithLifecycle()

    // Phase 1 & Phase 2 Redesigned States
    val globalHistory by viewModel.globalHistoryState.collectAsStateWithLifecycle()
    val wirelessScanState by viewModel.wirelessScanState.collectAsStateWithLifecycle()
    val cyberDeviceReport by viewModel.cyberDeviceReportState.collectAsStateWithLifecycle()
    val networkReconState by viewModel.networkReconState.collectAsStateWithLifecycle()
    val cyberVulnerabilities by viewModel.cyberVulnerabilitiesState.collectAsStateWithLifecycle()
    val ethicalLabResults by viewModel.ethicalLabResultsState.collectAsStateWithLifecycle()
    val malwareReports by viewModel.malwareReportsState.collectAsStateWithLifecycle()
    val diagnosticCompanionState by viewModel.diagnosticCompanionState.collectAsStateWithLifecycle()
    val cyberReports by viewModel.cyberReportsState.collectAsStateWithLifecycle()
    val inventoryPrototypes by viewModel.inventoryPrototypesState.collectAsStateWithLifecycle()
    val verifiedApps by viewModel.verifiedAppsState.collectAsStateWithLifecycle()
    val autonomousPipeline by viewModel.autonomousPipelineState.collectAsStateWithLifecycle()
    val codeExecutionResult by viewModel.codeExecutionResultState.collectAsStateWithLifecycle()
    val managementAssignments by viewModel.managementAssignmentsState.collectAsStateWithLifecycle()
    val ecosystemBackupPreview by viewModel.ecosystemBackupPreview.collectAsStateWithLifecycle()
    val requestedInventoryDestination by viewModel.requestedInventoryDestination.collectAsStateWithLifecycle()

    val onRequestBatteryOptimization: () -> Unit = {
        viewModel.permissionManager.markBatteryAsked()
        if (!viewModel.permissionManager.isBatteryOptimizationIgnored()) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            }
        }
    }

    val onRequestOverlayPermission: () -> Unit = {
        viewModel.permissionManager.markOverlayAsked()
        if (!viewModel.permissionManager.isOverlayGranted()) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                context.startActivity(intent)
            } catch (_: Exception) {
                runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS)) }
            }
        }
    }

    val profile = (profileState as? UiState.Success)?.data
    val tasks = (tasksState as? UiState.Success)?.data.orEmpty()
    val timetable = (timetableState as? UiState.Success)?.data.orEmpty()
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
    val notes = (notesState as? UiState.Success)?.data.orEmpty()
    val images = (imagesState as? UiState.Success)?.data.orEmpty()
    val voiceGender = VoiceGender.fromRaw(profile?.voiceGender)

    var selectedDestination by remember { mutableStateOf(JarvisDestination.CHAT) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var showMemoryDialog by remember { mutableStateOf(false) }
    var showVoiceSettingsDialog by remember { mutableStateOf(false) }
    var showBriefingExpanded by remember { mutableStateOf(true) }
    var showCameraVisionModal by remember { mutableStateOf(false) }
    val inputText by viewModel.chatDraftText.collectAsStateWithLifecycle()
    var chatPreviewImage by remember { mutableStateOf<Pair<String, String>?>(null) }
    var chatPreviewDoc by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var chatEditingMessage by remember { mutableStateOf<ChatMessageRecord?>(null) }
    var chatEditDraftText by remember { mutableStateOf("") }
    var chatRefineImagePath by remember { mutableStateOf<String?>(null) }
    var chatRefinePrompt by remember { mutableStateOf("") }
    var showImageGenDialog by remember { mutableStateOf(false) }
    var imgSubject by remember { mutableStateOf("") }
    var imgStyle by remember { mutableStateOf("Photorealistic") }
    var imgMood by remember { mutableStateOf("") }
    var selectedStudyProvider by remember { mutableStateOf(viewModel.getSelectedStudyProvider()) }
    var studyEdgeFunctionSlug by remember { mutableStateOf(viewModel.getStudyEdgeFunctionSlug()) }

    LaunchedEffect(navigateToLearnSignal) {
        if (navigateToLearnSignal > 0) {
            selectedDestination = JarvisDestination.LEARN
        }
    }

    LaunchedEffect(requestedInventoryDestination) {
        if (requestedInventoryDestination != null) {
            selectedDestination = JarvisDestination.INVENTORY
        }
    }

    LaunchedEffect(selectedDestination, learnRoute) {
        viewModel.setStudyModeActive(
            selectedDestination == JarvisDestination.LEARN &&
                learnRoute == com.example.model.LearnRoute.STUDY
        )
    }

    BackHandler(enabled = selectedDestination != JarvisDestination.CHAT) {
        selectedDestination = JarvisDestination.CHAT
    }

    val roleRequestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshSpecialPermissions()
    }

    val multiplePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        viewModel.markOneTimePermissionsAsked()
        viewModel.refreshSpecialPermissions()
    }

    LaunchedEffect(showOneTimePermPrompt) {
        if (showOneTimePermPrompt) {
            val missingOnce = viewModel.permissionManager.getUnaskedRuntimePermissions()
            viewModel.markOneTimePermissionsAsked()
            if (missingOnce.isNotEmpty()) {
                multiplePermissionsLauncher.launch(missingOnce)
            }
        }
    }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onScreenSharePermissionResult(result.resultCode, result.data)
    }

    val startScreenShareFlow: () -> Unit = {
        runCatching {
            val intent = com.example.hardware.JarvisScreenShareManager.createCaptureIntent(context)
            screenCaptureLauncher.launch(intent)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val bmp = decodeUriToBitmap(context, uri)
            if (bmp != null) {
                viewModel.attachImage(bmp, "Selected Image")
            }
        }
    }

    val memoryPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val bmp = decodeUriToBitmap(context, uri)
            if (bmp != null) {
                viewModel.saveBitmapToMemory("Saved Photo", bmp)
            }
        }
    }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.uploadPdfUri(uri)
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.analyzeAudioUri(uri)
            selectedDestination = JarvisDestination.CHAT
        }
    }

    val snapNoteCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            viewModel.snapHandwrittenNote(bitmap)
            selectedDestination = JarvisDestination.CHAT
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            when (selectedDestination) {
                JarvisDestination.CHAT -> {
                    ChatTopBar(
                        activeMode = activeMode,
                        isOnline = systemConsciousness.isOnline && !settings.offlineModeForced,
                        isListening = isListening,
                        isSpeaking = isSpeaking,
                        isThinking = isThinking,
                        isMuted = isMuted,
                        isScreenSharing = isScreenSharing,
                        showOverflowMenu = showOverflowMenu,
                        onToggleMute = { viewModel.toggleMute() },
                        onToggleMenu = { showOverflowMenu = it },
                        onSelectDestination = { dest ->
                            showOverflowMenu = false
                            selectedDestination = dest
                        }
                    )

                    // Diagnostic banner is managed internally and in Settings -> System Diagnostics

                    // Active recording banner if recording is active
                    AnimatedVisibility(visible = recordingStatus.state != com.example.intelligence.RecordingSessionState.IDLE) {
                        val isPausedRec = recordingStatus.state == com.example.intelligence.RecordingSessionState.PAUSED
                        val mins = recordingStatus.elapsedSeconds / 60L
                        val secs = recordingStatus.elapsedSeconds % 60L
                        val timerFmt = String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
                        Surface(
                            color = if (isPausedRec) StarkGold.copy(alpha = 0.14f) else AlertCrimson.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, if (isPausedRec) StarkGold else AlertCrimson),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag("active_recording_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Filled.Mic, contentDescription = "Active Recording", tint = if (isPausedRec) StarkGold else AlertCrimson, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "${if (isPausedRec) "REC PAUSED" else "RECORDING"} • $timerFmt • ${recordingStatus.activeClipTitle}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(
                                        onClick = { if (isPausedRec) viewModel.resumeAudioRecordingSession() else viewModel.pauseAudioRecordingSession() },
                                        modifier = Modifier.testTag("banner_record_pause_btn")
                                    ) {
                                        Text(if (isPausedRec) "Resume" else "Pause", color = StarkGold, style = MaterialTheme.typography.labelSmall)
                                    }
                                    TextButton(
                                        onClick = { viewModel.stopAudioRecordingSession() },
                                        modifier = Modifier.testTag("banner_record_stop_btn")
                                    ) {
                                        Text("Stop", color = AlertCrimson, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // Slim live screen sharing control bar ONLY while sharing is active
                    AnimatedVisibility(visible = isScreenSharing) {
                        val isPaused = screenPerceptionStatus.state == com.example.intelligence.PerceptionSessionState.PAUSED
                        Surface(
                            color = EmeraldOnline.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag("chat_screen_share_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Filled.StopScreenShare, contentDescription = "Live Screen", tint = EmeraldOnline, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "LIVE SCREEN ${screenPerceptionStatus.state.name} (${screenPerceptionStatus.snapshotCount}f)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldOnline,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextButton(
                                        onClick = { if (isPaused) viewModel.resumeScreenPerception() else viewModel.pauseScreenPerception() },
                                        modifier = Modifier.testTag("perception_pause_resume_btn")
                                    ) {
                                        Text(if (isPaused) "Resume" else "Pause", color = StarkGold, style = MaterialTheme.typography.labelSmall)
                                    }
                                    TextButton(
                                        onClick = { viewModel.stopScreenSharing() },
                                        modifier = Modifier.testTag("perception_stop_btn")
                                    ) {
                                        Text("Stop", color = AlertCrimson, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    if (audioPerceptionState != com.example.intelligence.PerceptionSessionState.OFF) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Audio Perception: ${audioPerceptionState.name}", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = if (audioPerceptionState == com.example.intelligence.PerceptionSessionState.PAUSED) "Resume" else "Pause",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ArcCyan,
                                    modifier = Modifier.clickable {
                                        if (audioPerceptionState == com.example.intelligence.PerceptionSessionState.PAUSED) viewModel.resumeAudioPerception() else viewModel.pauseAudioPerception()
                                    }
                                )
                                Text(
                                    text = "Stop",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AlertCrimson,
                                    modifier = Modifier.clickable { viewModel.stopAudioPerception() }
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .imePadding(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .widthIn(max = 760.dp)
                        ) {
                            AnimatedVisibility(visible = isVoiceReadingActive) {
                                Surface(
                                    color = EmeraldOnline.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, EmeraldOnline),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(16.dp))
                                            Text("PODCAST READER ACTIVE", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline, fontWeight = FontWeight.Bold)
                                        }
                                        TextButton(onClick = { viewModel.stopVoiceReader() }) {
                                            Text("Stop", color = AlertCrimson, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = pimmmmBanner != null) {
                                Surface(
                                    color = StarkGold.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, StarkGold),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                            Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = StarkGold, modifier = Modifier.size(16.dp))
                                            Text(pimmmmBanner.orEmpty(), style = MaterialTheme.typography.bodySmall, color = StarkGold)
                                        }
                                        IconButton(onClick = { viewModel.dismissPimmmm() }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Dismiss", tint = StarkGold)
                                        }
                                    }
                                }
                            }

                            val activeProposal = pendingAutopilotProposal
                            val activeConfirm = pendingConfirmation
                            AnimatedVisibility(visible = activeConfirm != null || activeProposal != null) {
                                Surface(
                                    color = HudSurfaceElevated,
                                    border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.7f)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp)
                                        .testTag("autonomy_confirmation_banner")
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(activeConfirm?.title ?: activeProposal?.title.orEmpty(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = ArcCyan)
                                            if (pendingConfirmationQueue.size > 1) {
                                                Text("${pendingConfirmationQueue.size} pending", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                                            }
                                        }
                                        Text(activeConfirm?.prompt ?: activeProposal?.summary.orEmpty(), style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    if (activeConfirm != null) viewModel.approvePendingConfirmation()
                                                    else viewModel.approveAutopilotProposal()
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black),
                                                modifier = Modifier.testTag("autonomy_approve_btn")
                                            ) {
                                                Text("Approve", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    if (activeConfirm != null) viewModel.dismissPendingConfirmation()
                                                    else viewModel.dismissAutopilotProposal()
                                                },
                                                border = BorderStroke(1.dp, AlertCrimson),
                                                modifier = Modifier.testTag("autonomy_dismiss_btn")
                                            ) {
                                                Text("Dismiss", style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                                            }
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = errorBanner != null) {
                                Surface(
                                    color = AlertCrimson.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, AlertCrimson),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp)
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(errorBanner.orEmpty(), style = MaterialTheme.typography.bodySmall, color = AlertCrimson, modifier = Modifier.weight(1f))
                                        IconButton(onClick = { viewModel.dismissError() }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Dismiss error", tint = AlertCrimson)
                                        }
                                    }
                                }
                            }

                            val listState = rememberLazyListState()
                            LaunchedEffect(messages.size, streamingReply, isThinking) {
                                val target = messages.size + (if (streamingReply != null) 1 else 0)
                                if (target > 0) {
                                    listState.animateScrollToItem((target - 1).coerceAtLeast(0))
                                }
                            }

                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (briefingText != null) {
                                    item(key = "morning_briefing_card") {
                                        Surface(
                                            color = HudSurfaceElevated,
                                            border = BorderStroke(1.dp, HudSurfaceBorder),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Icon(Icons.Filled.WbSunny, contentDescription = null, tint = StarkGold, modifier = Modifier.size(16.dp))
                                                        Text("Morning Briefing", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = StarkGold)
                                                    }
                                                    TextButton(onClick = { showBriefingExpanded = !showBriefingExpanded }) {
                                                        Text(if (showBriefingExpanded) "Hide" else "Show", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                                                    }
                                                }
                                                AnimatedVisibility(visible = showBriefingExpanded) {
                                                    Text(briefingText.orEmpty(), style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                                }
                                            }
                                        }
                                    }
                                }

                                if (messages.isEmpty() && streamingReply == null) {
                                    item {
                                        CleanChatHeroEmptyState(
                                            onSelectPrompt = { prompt -> viewModel.sendUserMessage(prompt, activity) }
                                        )
                                    }
                                }

                                items(messages, key = { it.id }) { msg ->
                                    ChatBubble(
                                        message = msg,
                                        onOpenUrl = { url -> viewModel.openExternalUrl(url) },
                                        onCopyText = { txt -> clipboard.setText(AnnotatedString(txt)) },
                                        onReply = { viewModel.setReplyTarget(msg) },
                                        onEdit = { cleanTxt ->
                                            chatEditingMessage = msg
                                            chatEditDraftText = cleanTxt
                                        },
                                        onSpeakAloud = { txt -> viewModel.speakMessageAloud(txt) },
                                        onSaveAsNote = { txt -> viewModel.saveMessageAsNote(txt) },
                                        onExportPdf = { txt -> viewModel.exportMessageAsPdf(txt) },
                                        onOpenImagePreview = { path, label -> chatPreviewImage = path to label },
                                        onOpenDocPreview = { path, label, fallback -> chatPreviewDoc = Triple(path, label, fallback) },
                                        onRefineImage = { imgPath ->
                                            chatRefineImagePath = imgPath
                                            chatRefinePrompt = ""
                                        },
                                        onShareImage = { imgPath -> viewModel.shareFile(imgPath, "image/png", null) },
                                        onSaveToGallery = { imgPath -> viewModel.saveImageFileToGallery(imgPath) }
                                    )
                                }

                                if (streamingReply != null) {
                                    item(key = "streaming_jarvis") {
                                        ChatBubble(
                                            message = ChatMessageRecord(
                                                id = "streaming",
                                                sender = MessageSender.JARVIS.name,
                                                text = streamingReply.orEmpty().ifBlank { "..." },
                                                mood = activeMode.name
                                            ),
                                            isStreaming = true,
                                            onOpenUrl = { url -> viewModel.openExternalUrl(url) }
                                        )
                                    }
                                }
                            }

                            if (draftReply != null) {
                                Surface(
                                    color = HudSurfaceElevated,
                                    border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.6f)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp)
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Draft to ${draftReply?.senderName}:", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                                            Text(draftReply?.draftText.orEmpty(), style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                        }
                                        TextButton(onClick = { viewModel.sendDraftReply() }) {
                                            Text("Send", color = EmeraldOnline, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            if (pendingImage != null) {
                                val attachment = pendingImage!!
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(HudSurfaceElevated)
                                        .border(1.dp, ArcCyan.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Image(
                                        bitmap = attachment.bitmap.asImageBitmap(),
                                        contentDescription = "Attached image",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(attachment.label, style = MaterialTheme.typography.labelMedium, color = ArcCyan)
                                        Text("Ready to ask about this image", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                    IconButton(onClick = { viewModel.clearAttachedImage() }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Remove image", tint = TextMuted)
                                    }
                                }
                            }

                            if (isGeneratingImage) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = StarkGold, modifier = Modifier.size(16.dp))
                                    Text("Generating AI artwork...", style = MaterialTheme.typography.labelSmall, color = StarkGold, modifier = Modifier.weight(1f))
                                }
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                    color = StarkGold,
                                    trackColor = HudSurfaceElevated
                                )
                            } else if (isThinking && streamingReply == null) {
                                if (!orchestratorStatusText.isNullOrBlank()) {
                                    Text(
                                        text = orchestratorStatusText.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ArcCyan,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                                    )
                                }
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                    color = ArcCyan,
                                    trackColor = HudSurfaceElevated
                                )
                            }

                            if (isListening) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (partialTranscript.isNotBlank()) partialTranscript else "Listening...",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = StarkGold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(AlertCrimson.copy(alpha = 0.2f))
                                            .border(1.dp, AlertCrimson, RoundedCornerShape(8.dp))
                                            .clickable { viewModel.stopVoiceListening() }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                            .testTag("hud_stop_listening_btn")
                                    ) {
                                        Text("Stop Listening", color = AlertCrimson, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            if (replyingToMessage != null) {
                                val replyTarget = replyingToMessage!!
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(HudSurfaceElevated)
                                        .border(1.dp, ArcCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(16.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Replying to ${if (MessageSender.fromRaw(replyTarget.sender) == MessageSender.USER) "yourself" else "J.A.R.V.I.S."}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ArcCyan,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = replyTarget.text.replace(Regex("\\s+"), " "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { viewModel.clearReplyTarget() }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Filled.Close, contentDescription = "Cancel reply", tint = TextMuted, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }

                            AnimatedVisibility(visible = pendingContactCandidates.isNotEmpty()) {
                                Surface(
                                    color = HudSurfaceElevated,
                                    border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp)
                                        .testTag("contact_candidates_container")
                                ) {
                                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("SELECT CONTACT (${pendingContactCandidates.size})", style = MaterialTheme.typography.labelSmall, color = StarkGold, fontWeight = FontWeight.Bold)
                                            TextButton(onClick = { viewModel.clearContactCandidates() }) {
                                                Text("Dismiss", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            pendingContactCandidates.forEachIndexed { idx, candidate ->
                                                FilterChip(
                                                    selected = false,
                                                    onClick = { viewModel.selectContactCandidate(candidate) },
                                                    label = {
                                                        val detail = candidate.phoneNumber.ifBlank { candidate.emailAddress }
                                                        Text(if (detail.isNotBlank()) "${candidate.displayName} ($detail)" else candidate.displayName, style = MaterialTheme.typography.labelSmall)
                                                    },
                                                    modifier = Modifier.testTag("contact_candidate_chip_$idx")
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            BottomComposerBar(
                                inputText = inputText,
                                onInputChange = { viewModel.updateChatDraft(it) },
                                isListening = isListening,
                                onOpenAttachments = { showAttachmentSheet = true },
                                onSend = {
                                    val toSend = inputText.trim()
                                    viewModel.updateChatDraft("")
                                    if (JarvisResearchClassifier.isBareImageGenRequest(toSend)) {
                                        showImageGenDialog = true
                                    } else {
                                        viewModel.sendUserMessage(toSend, activity)
                                    }
                                },
                                onMicClick = {
                                    if (isListening) {
                                        viewModel.stopVoiceListening()
                                    } else {
                                        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                        viewModel.startVoiceListening(
                                            hasPermission = hasPerm,
                                            onNeedPermission = {
                                                multiplePermissionsLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                            }
                                        )
                                    }
                                }
                            )
                        }
                    }
                }

                JarvisDestination.SETTINGS -> {
                    SettingsFullScreen(
                        viewModel = viewModel,
                        settings = settings,
                        voiceGender = voiceGender,
                        isMuted = isMuted,
                        activeMode = activeMode,
                        loggedInEmail = viewModel.loggedInEmail,
                        profile = profile,
                        notes = notes,
                        images = images,
                        supabaseConfig = supabaseConfig,
                        commandCentreState = commandCentreState,
                        selectedStudyProvider = selectedStudyProvider,
                        studyEdgeSlug = studyEdgeFunctionSlug,
                        globalHistory = globalHistory,
                        onBack = { selectedDestination = JarvisDestination.CHAT },
                        onSignOut = onSignOut,
                        onGoogleSignIn = { showVoiceSettingsDialog = true },
                        onOpenMemoryEditor = { showMemoryDialog = true },
                        onUploadMemoryPhoto = {
                            memoryPhotoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onRunDiagnostics = { viewModel.runDiagnostics() },
                        onSelectStudyProvider = {
                            selectedStudyProvider = it
                            viewModel.selectStudyProvider(it)
                        },
                        onUpdateStudyEdgeSlug = {
                            studyEdgeFunctionSlug = it
                            viewModel.setStudyEdgeFunctionSlug(it)
                        }
                    )
                }

                JarvisDestination.LEARN -> {
                    LearnTab(
                        learnRoute = learnRoute,
                        activeStudySession = activeStudySession,
                        allStudySessions = allStudySessions,
                        isStudyThinking = isStudyThinking,
                        studyStreamingReply = studyStreamingReply,
                        studyOrchestratorStatus = studyOrchestratorStatus,
                        pendingStudyImage = pendingStudyImage,
                        replyingToStudyMessage = replyingToStudyMessage,
                        isVoiceListening = isListening,
                        partialTranscript = partialTranscript,
                        assessmentState = learnAssessmentState,
                        allVaultPdfs = pdfs,
                        learnHistory = learnHistory,
                        selectedHistoryRecord = selectedHistoryRecord,
                        onOpenRoute = { viewModel.learnCoordinator.openRoute(it) },
                        onNavigateBack = { viewModel.learnCoordinator.navigateBack() },
                        onNewStudyChat = { viewModel.learnCoordinator.createNewStudySession() },
                        onSelectStudySession = { viewModel.learnCoordinator.selectStudySession(it) },
                        onSwitchStudyPersona = { viewModel.learnCoordinator.switchStudyPersona(it) },
                        onSendStudyMessage = { viewModel.learnCoordinator.sendStudyMessage(it) },
                        onUploadStudyPdf = { viewModel.learnCoordinator.uploadPdfToStudy(it) },
                        onUploadStudyImage = { viewModel.learnCoordinator.attachStudyImage(it) },
                        onClearPendingStudyImage = { viewModel.learnCoordinator.clearPendingStudyImage() },
                        onReplyStudyMessage = { viewModel.learnCoordinator.setStudyReplyTarget(it) },
                        onClearStudyReply = { viewModel.learnCoordinator.clearStudyReplyTarget() },
                        onSpeakStudyText = { viewModel.speakMessageAloud(it) },
                        onSaveStudyNote = { viewModel.saveMessageAsNote(it) },
                        onSearchStudyPdfHint = { viewModel.learnCoordinator.searchAndLoadPdfForStudy(it) },
                        onVoiceMicClick = {
                            if (isListening) {
                                viewModel.stopVoiceListening()
                            } else {
                                val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                viewModel.startVoiceListeningForStudy(hasPermission = hasPerm, onNeedPermission = {
                                    multiplePermissionsLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                })
                            }
                        },
                        onUploadAssessmentPdf = { viewModel.learnCoordinator.uploadPdfToAssessment(it) },
                        onSearchAssessmentPdfHint = { viewModel.learnCoordinator.searchAndLoadPdfForAssessment(it) },
                        onSelectVaultPdfForAssessment = { viewModel.learnCoordinator.selectVaultPdfForAssessment(it) },
                        onChangeAssessmentTimeMinutes = { viewModel.learnCoordinator.setAssessmentTimeMinutes(it) },
                        onChangeAssessmentQuestionCount = { viewModel.learnCoordinator.setAssessmentQuestionCount(it) },
                        onChangeAssessmentLevel = { viewModel.learnCoordinator.setAssessmentLevel(it) },
                        onStartAssessment = { viewModel.learnCoordinator.startAssessment() },
                        onSelectObjectiveAnswer = { q, opt -> viewModel.learnCoordinator.selectObjectiveAnswer(q, opt) },
                        onUpdateTextAnswer = { q, txt -> viewModel.learnCoordinator.updateTextAnswer(q, txt) },
                        onSubmitAssessment = { viewModel.learnCoordinator.submitAssessment() },
                        onSelectHistoryItem = { viewModel.learnCoordinator.selectHistoryRecord(it) },
                        onExitLearn = { selectedDestination = JarvisDestination.CHAT },
                        activeStudyBrainLabel = activeStudyBrainLabel,
                        selectedStudyProvider = selectedStudyProvider,
                        onSelectStudyProvider = {
                            selectedStudyProvider = it
                            viewModel.selectStudyProvider(it)
                        },
                        studyEdgeFunctionSlug = studyEdgeFunctionSlug,
                        onUpdateStudyEdgeSlug = {
                            studyEdgeFunctionSlug = it
                            viewModel.setStudyEdgeFunctionSlug(it)
                        },
                        studyDraftText = studyDraftText,
                        onUpdateStudyDraft = { viewModel.learnCoordinator.updateStudyDraft(it) },
                        onEditStudyMessage = { id, edited -> viewModel.learnCoordinator.editAndResendStudyMessage(id, edited) },
                        onGenerateStudyImage = { prompt -> viewModel.learnCoordinator.generateStudyAiImage(prompt) },
                        onRefineStudyImage = { instr, path -> viewModel.learnCoordinator.refineStudyImage(instr, path) },
                        onSaveStudyImageToGallery = { path -> viewModel.saveImageFileToGallery(path) },
                        onShareStudyFile = { path, mime -> viewModel.shareFile(path, mime, null) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }

                JarvisDestination.INVENTORY -> {
                    InventoryFullScreen(
                        viewModel = viewModel,
                        prototypes = inventoryPrototypes,
                        verifiedApps = verifiedApps,
                        autonomousPipeline = autonomousPipeline,
                        codeExecutionResult = codeExecutionResult,
                        globalHistory = globalHistory,
                        onBack = { selectedDestination = JarvisDestination.CHAT }
                    )
                }

                JarvisDestination.MANAGEMENT -> {
                    ManagementFullScreen(
                        viewModel = viewModel,
                        assignments = managementAssignments,
                        isScreenSharing = isScreenSharing,
                        tasks = tasks,
                        timetable = timetable,
                        notifications = notifications,
                        draftReply = draftReply,
                        pdfs = pdfs,
                        timeline = timeline,
                        favourites = favourites,
                        expenses = expenses,
                        creations = creations,
                        callButlerLogs = callButlerLogs,
                        sleepLogs = sleepLogs,
                        scamAlerts = scamAlerts,
                        emergencyProfile = emergencyProfile,
                        missions = missions,
                        academicAssignments = academicAssignments,
                        proactiveAlerts = proactiveAlerts,
                        predictions = predictions,
                        triagedThreads = triagedThreads,
                        digitalTwin = digitalTwin,
                        companionBridge = companionBridge,
                        pairedBluetoothDevices = pairedBluetoothDevices,
                        savedLocations = savedLocations,
                        revokedPermissions = revokedPermissions,
                        commandCentreState = commandCentreState,
                        recordingStatus = recordingStatus,
                        recordedClips = recordedClips,
                        attentionFocus = attentionFocus,
                        selfHealingDiagnostic = selfHealingDiagnostic,
                        futureWatches = futureWatches,
                        opportunities = opportunities,
                        learningInvestigations = learningInvestigations,
                        voiceDiagnostics = voiceDiagnostics,
                        simulationResult = simulationResult,
                        cognitiveOutput = cognitiveOutput,
                        urlSafetyResult = urlSafetyResult,
                        universeResult = universeResult,
                        weatherSummary = gombeYolaWeather,
                        isGeneratingImage = isGeneratingImage,
                        monthlyBudgetNaira = settings.monthlyBudgetNaira,
                        reminderLeadMinutes = settings.reminderLeadMinutes,
                        globalHistory = globalHistory,
                        onStartScreenShare = startScreenShareFlow,
                        onStopScreenShare = { viewModel.stopScreenSharing() },
                        onUploadPdf = { runCatching { pdfPickerLauncher.launch(arrayOf("application/pdf")) } },
                        onSnapHandwrittenNote = { showCameraVisionModal = true },
                        onAskAboutPdf = { pdf, prompt ->
                            viewModel.askAboutPdf(pdf, prompt)
                            selectedDestination = JarvisDestination.CHAT
                        },
                        onNavigateToChatWithPrompt = { prompt ->
                            selectedDestination = JarvisDestination.CHAT
                            viewModel.sendUserMessage(prompt, activity)
                        },
                        onBack = { selectedDestination = JarvisDestination.CHAT }
                    )
                }

                JarvisDestination.ACCESSIBILITY -> {
                    AccessibilityFullScreen(
                        viewModel = viewModel,
                        wirelessState = wirelessScanState,
                        deviceReport = cyberDeviceReport,
                        reconState = networkReconState,
                        vulnerabilities = cyberVulnerabilities,
                        ethicalLabResults = ethicalLabResults,
                        malwareReports = malwareReports,
                        companionState = diagnosticCompanionState,
                        cyberReports = cyberReports,
                        deviceControls = deviceControls,
                        systemConsciousness = systemConsciousness,
                        autopilotLogs = autopilotLogs,
                        isAlwaysListening = isAlwaysListening,
                        globalHistory = globalHistory,
                        onRequestBatteryOpt = onRequestBatteryOptimization,
                        onRequestOverlayPerm = onRequestOverlayPermission,
                        onBack = { selectedDestination = JarvisDestination.CHAT }
                    )
                }

                JarvisDestination.SECURITY -> {
                    SecurityFullScreen(
                        viewModel = viewModel,
                        auditLog = viewModel.securityAgent.auditLog.collectAsStateWithLifecycle().value,
                        threatFindings = emptyList(),
                        scamAlerts = scamAlerts,
                        revokedPermissions = revokedPermissions,
                        permissionAudits = remember(revokedPermissions) { viewModel.permissionManager.syncAndDetectRevokedPermissions() },
                        urlSafetyResult = urlSafetyResult,
                        selfHealingDiagnostic = selfHealingDiagnostic,
                        emergencyProfile = emergencyProfile,
                        portalCredentials = portalCredentials,
                        ecosystemBackupPreview = ecosystemBackupPreview,
                        globalHistory = globalHistory,
                        onBack = { selectedDestination = JarvisDestination.CHAT }
                    )
                }
            }
        }

        if (chatEditingMessage != null) {
            val target = chatEditingMessage!!
            BackHandler { chatEditingMessage = null }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable { chatEditingMessage = null }
                    .padding(18.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = HudSurface,
                    border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .clickable(enabled = false) {}
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "Edit Message & Resend",
                            color = ArcCyan,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = chatEditDraftText,
                            onValueChange = { chatEditDraftText = it },
                            placeholder = { Text("Edit your message", color = TextMuted) },
                            singleLine = false,
                            colors = hudTextFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 84.dp, max = 160.dp)
                                .testTag("chat_edit_message_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { chatEditingMessage = null }) {
                                Text("Cancel", color = TextSecondary)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val updated = chatEditDraftText.trim()
                                    if (updated.isNotBlank()) {
                                        chatEditingMessage = null
                                        viewModel.editAndResendMessage(target.id, updated, activity)
                                    }
                                },
                                enabled = chatEditDraftText.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                                modifier = Modifier.testTag("chat_edit_resend_btn")
                            ) {
                                Text("Save & Resend", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAttachmentSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachmentSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = HudSurface,
            contentColor = TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Attach & Tools", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                AttachmentActionTile(
                    icon = Icons.Filled.PhotoLibrary,
                    title = "Photo Library",
                    subtitle = "Analyze image or circuit",
                    tag = "pick_photo_button"
                ) {
                    showAttachmentSheet = false
                    photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                AttachmentActionTile(
                    icon = Icons.Filled.CameraAlt,
                    title = "Camera Vision & Live Eyes",
                    subtitle = "Capture photo or live scene Q&A",
                    tag = "camera_photo_button"
                ) {
                    showAttachmentSheet = false
                    showCameraVisionModal = true
                }
                AttachmentActionTile(
                    icon = Icons.Filled.AudioFile,
                    title = "Audio Recording",
                    subtitle = "Transcribe and summarize audio file",
                    tag = "pick_audio_button"
                ) {
                    showAttachmentSheet = false
                    runCatching { audioPickerLauncher.launch(arrayOf("audio/*")) }
                }
                AttachmentActionTile(
                    icon = Icons.Filled.UploadFile,
                    title = "Upload Document (PDF)",
                    subtitle = "Index into PDF study & assignment vault",
                    tag = "chat_upload_pdf_button"
                ) {
                    showAttachmentSheet = false
                    runCatching { pdfPickerLauncher.launch(arrayOf("application/pdf")) }
                }
                AttachmentActionTile(
                    icon = Icons.Filled.CameraAlt,
                    title = "Snap Handwritten Note",
                    subtitle = "Digitize notes via Camera",
                    tag = "chat_snap_note_button"
                ) {
                    showAttachmentSheet = false
                    runCatching { snapNoteCameraLauncher.launch(null) }
                }
                AttachmentActionTile(
                    icon = Icons.Filled.PresentToAll,
                    title = if (isScreenSharing) "Stop Screen Share" else "Share Screen With Jarvis",
                    subtitle = "Let Jarvis inspect screen content live",
                    tag = "sheet_screen_share_btn"
                ) {
                    showAttachmentSheet = false
                    if (isScreenSharing) viewModel.stopScreenSharing() else startScreenShareFlow()
                }
                AttachmentActionTile(
                    icon = Icons.Filled.AutoAwesome,
                    title = "Generate AI Image",
                    subtitle = "Create custom artwork or diagram",
                    tag = "sheet_image_studio_btn"
                ) {
                    showAttachmentSheet = false
                    showImageGenDialog = true
                }
                AttachmentActionTile(
                    icon = Icons.Filled.Build,
                    title = "System Diagnostics & Morning Briefing",
                    subtitle = "Inspect device health or hear morning brief",
                    tag = "sheet_diag_btn"
                ) {
                    showAttachmentSheet = false
                    viewModel.runDiagnostics()
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (showMemoryDialog) {
        MemoryDialog(
            profile = profile,
            onDismiss = { showMemoryDialog = false },
            onSave = { name, school, courses, friends, yesterday, custom ->
                viewModel.saveMemoryProfile(name, school, courses, friends, yesterday, custom)
            }
        )
    }

    if (showVoiceSettingsDialog) {
        VoiceAndGreetingSettingsDialog(
            settings = settings,
            voiceGender = voiceGender,
            isMuted = isMuted,
            loggedInEmail = viewModel.loggedInEmail,
            onDismiss = { showVoiceSettingsDialog = false },
            onToggleGender = { viewModel.toggleVoiceGender() },
            onSelectPersona = { viewModel.selectVoicePersona(it) },
            onToggleMute = { viewModel.toggleMute() },
            onSelectSpeed = { viewModel.updateVoiceSpeed(it) },
            onSelectStyle = { viewModel.updateVoiceStyle(it) },
            onToggleHandsFree = { viewModel.toggleHandsFreeMode(it) },
            onUpdateGreeting = { enabled, hour, minute ->
                viewModel.updateMorningGreetingSettings(enabled, hour, minute)
            },
            onToggleAmbientAlerts = { viewModel.toggleAmbientAlerts(it) },
            onToggleAmbientStorageAlerts = { viewModel.toggleAmbientStorageAlerts(it) },
            onToggleCrossDeviceRelay = { viewModel.toggleCrossDeviceRelay(it) },
            onAuthSuccess = onAuthSuccess,
            onSignOut = onSignOut,
            onOpenDiagnostics = {
                showVoiceSettingsDialog = false
                viewModel.runDiagnostics()
            }
        )
    }

    if (diagnosticReport != null) {
        DiagnosticDialog(
            report = diagnosticReport!!,
            onDismiss = { viewModel.dismissDiagnostics() },
            onRefresh = { viewModel.runDiagnostics() },
            onFixAction = { actionHint ->
                when (actionHint) {
                    "Grant Permissions" -> {
                        multiplePermissionsLauncher.launch(viewModel.permissionManager.getUnaskedRuntimePermissions().ifEmpty {
                            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                        })
                    }
                    "Open Play Store: Speech Services" -> viewModel.launchApp("play store")
                    "Enable Always Listening" -> {
                        viewModel.toggleAlwaysListening(true)
                        viewModel.runDiagnostics()
                    }
                    "Disable Battery Opt" -> onRequestBatteryOptimization()
                    "Allow Overlay" -> onRequestOverlayPermission()
                    "Enable Notif Access" -> runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                    "Enable Accessibility" -> runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    "Set Call Screening" -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val rm = context.getSystemService(RoleManager::class.java)
                            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                                roleRequestLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
                            }
                        }
                    }
                    "View ADB Command" -> {
                        viewModel.dismissDiagnostics()
                        selectedDestination = JarvisDestination.ACCESSIBILITY
                    }
                    "Grant Camera" -> multiplePermissionsLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                    "Sign in with Google" -> {
                        viewModel.dismissDiagnostics()
                        showVoiceSettingsDialog = true
                    }
                    "Copy APK SHA-1" -> {
                        val sha1 = viewModel.getRuntimeApkSha1()
                        if (!sha1.isNullOrBlank()) {
                            clipboard.setText(AnnotatedString(sha1))
                        }
                    }
                    "Copy App Check Token" -> {
                        val token = com.example.firebase.getAppCheckDebugSecret(context)
                        if (!token.isNullOrBlank()) {
                            clipboard.setText(AnnotatedString(token))
                        }
                    }
                }
            }
        )
    }

    if (activeWebPortalUrl != null) {
        WebPortalDialog(
            initialUrl = activeWebPortalUrl!!,
            savedCredentials = portalCredentials,
            urlSafety = urlSafetyResult,
            comparisonCount = webComparisonBasket.size,
            onAnalyzeUrlSafety = { viewModel.checkUrlPhishingSafety(it) },
            onSaveBookmark = { title, url -> viewModel.saveWebBookmarkItem(title, url) },
            onAddToComparison = { title, url, summary -> viewModel.addWebPageToComparison(title, url, summary) },
            onBuildComparisonTable = { viewModel.generateWebComparisonTable() },
            onDismiss = { viewModel.closeWebPortal() },
            onSaveCredential = { label, url, user, pass -> viewModel.savePortalCredential(label, url, user, pass) },
            onDeleteCredential = { id -> viewModel.deletePortalCredential(id) },
            onSummarizePageText = { title, pageText ->
                viewModel.summarizeWebPortalPage(title, pageText)
                selectedDestination = JarvisDestination.CHAT
            }
        )
    }

    if (showCameraVisionModal) {
        val hasMicPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        CameraVisionDialog(
            hasCameraPermission = viewModel.permissionManager.isCameraGranted(),
            hasMicPermission = hasMicPerm,
            eyesAndEarsStatus = eyesAndEarsStatus,
            onRequestCameraPermission = { multiplePermissionsLauncher.launch(arrayOf(Manifest.permission.CAMERA)) },
            onRequestMicPermission = { multiplePermissionsLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO)) },
            onToggleLiveVision = { active -> viewModel.setCameraLiveVisionActive(active) },
            onAnalyzeLiveFrame = { bmp -> viewModel.processLiveCameraBitmapFrame(bmp) },
            onMeasureAmbientSound = { viewModel.measureAmbientRoomSound() },
            onDismiss = { showCameraVisionModal = false },
            onCaptured = { bitmap, asHandwrittenNote ->
                showCameraVisionModal = false
                if (asHandwrittenNote) viewModel.snapHandwrittenNote(bitmap)
                else viewModel.attachImage(bitmap, "CameraX Vision")
                selectedDestination = JarvisDestination.CHAT
            }
        )
    }

    if (chatRefineImagePath != null) {
        val targetPath = chatRefineImagePath!!
        AlertDialog(
            onDismissRequest = { chatRefineImagePath = null },
            containerColor = HudSurface,
            title = { Text("Refine Image with JARVIS", color = StarkGold) },
            text = {
                OutlinedTextField(
                    value = chatRefinePrompt,
                    onValueChange = { chatRefinePrompt = it },
                    label = { Text("Describe edits") },
                    colors = hudTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val instr = chatRefinePrompt.trim()
                        if (instr.isNotBlank()) {
                            viewModel.refineImageWithInstruction(instr, targetPath)
                            chatRefineImagePath = null
                        }
                    },
                    enabled = chatRefinePrompt.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack)
                ) {
                    Text("Refine", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { chatRefineImagePath = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    if (showImageGenDialog) {
        val styleOptions = listOf("Photorealistic", "Cyberpunk", "Anime", "Blueprint", "Watercolor", "3D Render", "Minimalist Logo")
        AlertDialog(
            onDismissRequest = { showImageGenDialog = false },
            containerColor = HudSurface,
            title = { Text("AI Image Studio", color = ArcCyan, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = imgSubject,
                        onValueChange = { imgSubject = it },
                        label = { Text("Subject (e.g. futuristic Lagos skyline)") },
                        colors = hudTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        styleOptions.forEach { st ->
                            val selected = imgStyle == st
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) ArcCyan.copy(alpha = 0.22f) else HudSurfaceElevated)
                                    .border(1.dp, if (selected) ArcCyan else HudSurfaceBorder, RoundedCornerShape(50))
                                    .clickable { imgStyle = st }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(st, style = MaterialTheme.typography.labelSmall, color = if (selected) ArcCyan else TextSecondary)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = imgMood,
                        onValueChange = { imgMood = it },
                        label = { Text("Colors / mood / lighting (optional)") },
                        colors = hudTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val subject = imgSubject.trim()
                        if (subject.isNotBlank()) {
                            val moodPart = imgMood.trim().takeIf { it.isNotBlank() }?.let { ", $it lighting and colors" }.orEmpty()
                            val builtPrompt = "Generate image of $subject in $imgStyle style$moodPart"
                            showImageGenDialog = false
                            imgSubject = ""
                            imgMood = ""
                            viewModel.generateAiImage(builtPrompt)
                        }
                    },
                    enabled = imgSubject.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack)
                ) {
                    Text("Create Image", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showImageGenDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    if (chatPreviewImage != null) {
        val (imgPath, caption) = chatPreviewImage!!
        ZoomableImageViewerDialog(
            imagePath = imgPath,
            caption = caption,
            onDismiss = { chatPreviewImage = null },
            onSaveToGallery = { viewModel.saveImageFileToGallery(imgPath) },
            onShare = { viewModel.shareFile(imgPath, "image/png", null) },
            onRefine = {
                chatRefineImagePath = imgPath
                chatRefinePrompt = ""
            }
        )
    }

    if (chatPreviewDoc != null) {
        val (docPath, docTitle, fallback) = chatPreviewDoc!!
        DocumentPreviewDialog(
            filePath = docPath,
            title = docTitle,
            fallbackText = fallback,
            onDismiss = { chatPreviewDoc = null },
            onShare = { viewModel.shareFile(docPath, "application/pdf", null) },
            onAskAboutDocument = {
                viewModel.updateChatDraft("Summarize and explain key points from $docTitle")
            }
        )
    }
}

@Composable
private fun ChatTopBar(
    activeMode: JarvisMode,
    isOnline: Boolean,
    isListening: Boolean,
    isSpeaking: Boolean,
    isThinking: Boolean,
    isMuted: Boolean,
    isScreenSharing: Boolean,
    showOverflowMenu: Boolean,
    onToggleMute: () -> Unit,
    onToggleMenu: (Boolean) -> Unit,
    onSelectDestination: (JarvisDestination) -> Unit
) {
    Surface(
        color = ObsidianBlack,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Left: Hamburger menu icon (☰) matching reference image
                Box {
                    IconButton(
                        onClick = { onToggleMenu(true) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("main_hamburger_menu_btn")
                    ) {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Filled.Menu,
                            contentDescription = "Open Navigation Menu",
                            tint = TextPrimary
                        )
                    }

                    // Exact menu destinations
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { onToggleMenu(false) },
                        modifier = Modifier
                            .background(HudSurfaceElevated)
                            .border(1.dp, HudSurfaceBorder, RoundedCornerShape(8.dp))
                    ) {
                        DropdownMenuItem(
                            text = { Text("SETTINGS", color = TextPrimary, fontWeight = FontWeight.Medium) },
                            leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null, tint = TextSecondary) },
                            onClick = { onSelectDestination(JarvisDestination.SETTINGS) },
                            modifier = Modifier.testTag("menu_item_settings")
                        )
                        DropdownMenuItem(
                            text = { Text("STUDY / LEARN", color = TextPrimary, fontWeight = FontWeight.Medium) },
                            leadingIcon = { Icon(Icons.Filled.School, contentDescription = null, tint = StarkGold) },
                            onClick = { onSelectDestination(JarvisDestination.LEARN) },
                            modifier = Modifier.testTag("menu_item_study_learn")
                        )
                        DropdownMenuItem(
                            text = { Text("INVENTORY", color = TextPrimary, fontWeight = FontWeight.Medium) },
                            leadingIcon = { Icon(Icons.Filled.Code, contentDescription = null, tint = ArcCyan) },
                            onClick = { onSelectDestination(JarvisDestination.INVENTORY) },
                            modifier = Modifier.testTag("menu_item_inventory")
                        )
                        DropdownMenuItem(
                            text = { Text("MANAGEMENT", color = TextPrimary, fontWeight = FontWeight.Medium) },
                            leadingIcon = { Icon(Icons.Filled.Assignment, contentDescription = null, tint = ArcCyan) },
                            onClick = { onSelectDestination(JarvisDestination.MANAGEMENT) },
                            modifier = Modifier.testTag("menu_item_management")
                        )
                        DropdownMenuItem(
                            text = { Text("ACCESSIBILITY", color = TextPrimary, fontWeight = FontWeight.Medium) },
                            leadingIcon = { Icon(Icons.Filled.AccessibilityNew, contentDescription = null, tint = StarkGold) },
                            onClick = { onSelectDestination(JarvisDestination.ACCESSIBILITY) },
                            modifier = Modifier.testTag("menu_item_accessibility")
                        )
                        DropdownMenuItem(
                            text = { Text("SECURITY", color = TextPrimary, fontWeight = FontWeight.Medium) },
                            leadingIcon = { Icon(Icons.Filled.Shield, contentDescription = null, tint = EmeraldOnline) },
                            onClick = { onSelectDestination(JarvisDestination.SECURITY) },
                            modifier = Modifier.testTag("menu_item_security")
                        )
                    }
                }

                // Top Right: Pill dropdown button (like "ChatGPT v" in reference image)
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .clickable { onToggleMenu(true) }
                        .testTag("chatgpt_style_pill_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Jarvis ∨",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            HorizontalDivider(color = HudSurfaceBorder, thickness = 0.75.dp)
        }
    }
}

@Composable
private fun CleanChatHeroEmptyState(onSelectPrompt: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Welcome.",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
        Text(
            text = "What can I help you with today?",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(
                "Make a recipe",
                "Generate image",
                "Generate text",
                "Generate code"
            ).forEach { prompt ->
                Surface(
                    color = HudSurface,
                    border = BorderStroke(1.dp, HudSurfaceBorder),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectPrompt(prompt) }
                ) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AttachmentActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = HudSurfaceElevated,
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = title, tint = ArcCyan, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessageRecord,
    isStreaming: Boolean = false,
    onOpenUrl: (String) -> Unit = {},
    onCopyText: (String) -> Unit = {},
    onReply: () -> Unit = {},
    onEdit: (String) -> Unit = {},
    onSpeakAloud: (String) -> Unit = {},
    onSaveAsNote: (String) -> Unit = {},
    onExportPdf: (String) -> Unit = {},
    onOpenImagePreview: (String, String) -> Unit = { _, _ -> },
    onOpenDocPreview: (String, String, String) -> Unit = { _, _, _ -> },
    onRefineImage: (String) -> Unit = {},
    onShareImage: (String) -> Unit = {},
    onSaveToGallery: (String) -> Unit = {}
) {
    val isUser = MessageSender.fromRaw(message.sender) == MessageSender.USER
    val mode = JarvisMode.fromRaw(message.mood)

    val studioImagePath = remember(message.text) {
        Regex("\\[STUDIO_IMG:([^\\]]+)\\]").find(message.text)?.groupValues?.getOrNull(1)?.trim()
    }
    val attachedMediaMeta = remember(message.text, message.attachmentPath, message.attachmentMimeType, message.attachmentLabel) {
        val match = Regex("\\[ATTACH_MEDIA:([^|\\]]*)\\|([^|\\]]*)\\|([^\\]]+)\\]").find(message.text)
        if (match != null) {
            Triple(match.groupValues[1].trim(), match.groupValues[2].trim(), match.groupValues[3].trim())
        } else if (message.attachmentPath.isNotBlank()) {
            Triple(message.attachmentMimeType, message.attachmentLabel, message.attachmentPath)
        } else null
    }
    val displayText = remember(message.text) {
        message.text
            .replace(Regex("\\n?\\[STUDIO_IMG:[^\\]]+\\]"), "")
            .replace(Regex("\\n?\\[ATTACH_MEDIA:[^\\]]+\\]"), "")
            .trim()
    }
    val studioBitmap = remember(studioImagePath) {
        if (studioImagePath.isNullOrBlank()) null
        else runCatching {
            val f = java.io.File(studioImagePath)
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
        }.getOrNull()
    }
    val attachedImgBitmap = remember(attachedMediaMeta) {
        val meta = attachedMediaMeta ?: return@remember null
        if (!meta.first.startsWith("image/", ignoreCase = true) && !meta.third.endsWith(".png", true) && !meta.third.endsWith(".jpg", true)) {
            return@remember null
        }
        runCatching {
            val f = java.io.File(meta.third)
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
        }.getOrNull()
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!isUser) {
            Image(
                painter = painterResource(id = R.drawable.img_jarvis_core),
                contentDescription = "Jarvis Avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .padding(end = 10.dp, top = 4.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .border(1.dp, ArcCyan.copy(alpha = 0.5f), CircleShape)
            )
        }

        Column(
            modifier = Modifier
                .widthIn(max = if (isUser) 320.dp else 640.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = if (isUser) 18.dp else 6.dp,
                        topEnd = if (isUser) 6.dp else 18.dp,
                        bottomStart = 18.dp,
                        bottomEnd = 18.dp
                    )
                )
                .background(if (isUser) HudSurfaceElevated else HudSurface)
                .border(
                    1.dp,
                    if (isUser) HudSurfaceBorder else HudSurfaceBorder.copy(alpha = 0.65f),
                    RoundedCornerShape(
                        topStart = if (isUser) 18.dp else 6.dp,
                        topEnd = if (isUser) 6.dp else 18.dp,
                        bottomStart = 18.dp,
                        bottomEnd = 18.dp
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!isUser) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (isStreaming) "J.A.R.V.I.S. • thinking" else "J.A.R.V.I.S.",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ArcCyan
                    )
                }
            }
            if (attachedImgBitmap != null && attachedMediaMeta != null) {
                Image(
                    bitmap = attachedImgBitmap,
                    contentDescription = attachedMediaMeta.second.ifBlank { "Attached Photo" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, HudSurfaceBorder, RoundedCornerShape(12.dp))
                        .clickable {
                            onOpenImagePreview(
                                attachedMediaMeta.third,
                                attachedMediaMeta.second.ifBlank { "Attached Image" }
                            )
                        }
                )
            } else if (attachedMediaMeta != null && (attachedMediaMeta.first == "application/pdf" || attachedMediaMeta.third.endsWith(".pdf", true))) {
                val docLabel = attachedMediaMeta.second.ifBlank { java.io.File(attachedMediaMeta.third).name }
                Surface(
                    color = StarkGold.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenDocPreview(attachedMediaMeta.third, docLabel, displayText) }
                        .testTag("chat_pdf_preview_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = docLabel, tint = StarkGold, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Open $docLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = StarkGold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            if (displayText.isNotBlank()) {
                JarvisFormattedContent(
                    text = displayText,
                    textColor = TextPrimary,
                    linkColor = ArcCyan,
                    isUserBubble = isUser,
                    onOpenUrl = onOpenUrl
                )
            }
            if (studioBitmap != null && !studioImagePath.isNullOrBlank()) {
                Image(
                    bitmap = studioBitmap,
                    contentDescription = "Generated Visual",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, HudSurfaceBorder, RoundedCornerShape(12.dp))
                        .clickable { onOpenImagePreview(studioImagePath, "JARVIS Generated Visual") }
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BubbleToolPill("Save Gallery", Icons.Filled.Download, EmeraldOnline) { onSaveToGallery(studioImagePath) }
                    BubbleToolPill("Refine Image", Icons.Filled.AutoAwesome, StarkGold) { onRefineImage(studioImagePath) }
                    BubbleToolPill("Share PNG", Icons.Filled.Share, ArcCyan) { onShareImage(studioImagePath) }
                }
            }
            if (isUser && !isStreaming && displayText.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (message.isEdited) {
                        Text(
                            text = "Edited",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = TextMuted,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }
                    BubbleToolPill("Edit", Icons.Filled.Edit, ArcCyan) { onEdit(displayText) }
                }
            }
            if (!isUser && !isStreaming && displayText.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BubbleToolPill("Copy", Icons.Filled.ContentCopy, TextSecondary) { onCopyText(displayText) }
                    BubbleToolPill("Reply", Icons.AutoMirrored.Filled.Reply, ArcCyan, onReply)
                    BubbleToolPill("Speak", Icons.Filled.VolumeUp, ArcCyan) { onSpeakAloud(displayText) }
                    BubbleToolPill("Save Note", Icons.Filled.NoteAdd, EmeraldOnline) { onSaveAsNote(displayText) }
                    BubbleToolPill("PDF", Icons.Filled.PictureAsPdf, StarkGold) { onExportPdf(displayText) }
                }
            }
        }
    }
}

@Composable
private fun BubbleToolPill(
    label: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.08f))
            .border(1.dp, color.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(13.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = color)
    }
}

@Composable
private fun BottomComposerBar(
    inputText: String,
    onInputChange: (String) -> Unit,
    isListening: Boolean,
    onOpenAttachments: () -> Unit,
    onSend: () -> Unit,
    onMicClick: () -> Unit
) {
    val inputFocusRequester = remember { FocusRequester() }
    Surface(
        color = HudSurface,
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = onOpenAttachments,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("chat_attach_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Attachments and Tools",
                    tint = TextSecondary
                )
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = onInputChange,
                placeholder = { Text("Ask me anything...", color = TextMuted) },
                singleLine = false,
                minLines = 1,
                maxLines = 6,
                keyboardOptions = KeyboardOptions.Default,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(min = 96.dp)
                    .focusRequester(inputFocusRequester)
                    .testTag("chat_text_input"),
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = HudSurfaceElevated,
                    unfocusedContainerColor = HudSurfaceElevated,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = ArcCyan,
                    focusedPlaceholderColor = TextMuted,
                    unfocusedPlaceholderColor = TextMuted
                )
            )

            IconButton(
                onClick = onMicClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(if (isListening) StarkGold.copy(alpha = 0.22f) else Color.Transparent)
                    .testTag("hey_jarvis_mic_button")
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                    contentDescription = if (isListening) "Stop voice input" else "Voice input",
                    tint = if (isListening) StarkGold else TextSecondary
                )
            }

            IconButton(
                onClick = {
                    onSend()
                    runCatching { inputFocusRequester.requestFocus() }
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(ArcCyan)
                    .testTag("send_message_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send",
                    tint = ObsidianBlack
                )
            }
        }
    }
}

private fun decodeUriToBitmap(context: android.content.Context, uri: Uri): Bitmap? {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.isMutableRequired = true
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
    } catch (_: Exception) {
        null
    }
}
