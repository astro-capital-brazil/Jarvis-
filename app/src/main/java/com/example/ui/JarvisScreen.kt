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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PresentToAll
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.JarvisResearchClassifier
import com.example.viewmodel.JarvisViewModel

enum class MainNavTab(val label: String, val icon: ImageVector) {
    CHAT("CHAT", Icons.Filled.Chat),
    DASHBOARD("DASH", Icons.Filled.Dashboard),
    LEARN("LEARN", Icons.Filled.School),
    MEMORY("MEM", Icons.Filled.Psychology),
    CONTROLS("CTRL", Icons.Filled.Tune)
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

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val timetableState by viewModel.timetableState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val notesState by viewModel.notesState.collectAsStateWithLifecycle()
    val imagesState by viewModel.imagesState.collectAsStateWithLifecycle()
    val supabaseConfig by viewModel.supabaseConfig.collectAsStateWithLifecycle()
    val quizState by viewModel.quizState.collectAsStateWithLifecycle()
    val pdfs by viewModel.pdfsState.collectAsStateWithLifecycle()
    val timeline by viewModel.timelineState.collectAsStateWithLifecycle()
    val favourites by viewModel.favouritesState.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val gombeYolaWeather by viewModel.gombeYolaWeather.collectAsStateWithLifecycle()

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
    val briefingText by viewModel.briefingText.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.rmsLevel.collectAsStateWithLifecycle()
    val isAlwaysListening by viewModel.isAlwaysListening.collectAsStateWithLifecycle()
    val isScreenSharing by viewModel.isScreenSharing.collectAsStateWithLifecycle()
    val hasWriteSecureSettings by viewModel.hasWriteSecureSettings.collectAsStateWithLifecycle()
    val showOneTimePermPrompt by viewModel.showOneTimePermPrompt.collectAsStateWithLifecycle()
    val expenses by viewModel.expensesState.collectAsStateWithLifecycle()
    val creations by viewModel.creationsState.collectAsStateWithLifecycle()
    val examResults by viewModel.examResultsState.collectAsStateWithLifecycle()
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
    val persistentMemories by viewModel.persistentMemories.collectAsStateWithLifecycle()
    val isAutoMemoryEnabled by viewModel.isAutoMemoryEnabled.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val pendingAutopilotProposal by viewModel.pendingAutopilotProposal.collectAsStateWithLifecycle()

    val learnRoute by viewModel.learnRouteState.collectAsStateWithLifecycle()
    val activeStudySession by viewModel.activeStudySessionState.collectAsStateWithLifecycle()
    val allStudySessions by viewModel.studySessionsState.collectAsStateWithLifecycle()
    val isStudyThinking by viewModel.isStudyThinkingState.collectAsStateWithLifecycle()
    val studyStreamingReply by viewModel.studyStreamingReplyState.collectAsStateWithLifecycle()
    val pendingStudyImage by viewModel.pendingStudyImageState.collectAsStateWithLifecycle()
    val replyingToStudyMessage by viewModel.replyingToStudyMessageState.collectAsStateWithLifecycle()
    val learnAssessmentState by viewModel.learnAssessmentState.collectAsStateWithLifecycle()
    val learnHistory by viewModel.learnHistoryState.collectAsStateWithLifecycle()
    val selectedHistoryRecord by viewModel.selectedHistoryRecordState.collectAsStateWithLifecycle()
    val navigateToLearnSignal by viewModel.navigateToLearnSignal.collectAsStateWithLifecycle()
    val activeStudyBrainLabel by viewModel.activeStudyBrainLabel.collectAsStateWithLifecycle()

    val clipboard = LocalClipboardManager.current

    val onRequestBatteryOptimization: () -> Unit = {
        viewModel.permissionManager.markBatteryAsked()
        if (!viewModel.permissionManager.isBatteryOptimizationIgnored()) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                context.startActivity(intent)
            }
        }
    }

    val onRequestOverlayPermission: () -> Unit = {
        viewModel.permissionManager.markOverlayAsked()
        if (!viewModel.permissionManager.isOverlayGranted()) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                context.startActivity(intent)
            } catch (e: Exception) {
                val intent = Intent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS)
                context.startActivity(intent)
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
    val unreadCount = notifications.count { it.unread }
    val voiceGender = VoiceGender.fromRaw(profile?.voiceGender)

    var showControlsSheet by remember { mutableStateOf(false) }
    var showControlCenterSheet by remember { mutableStateOf(false) }
    var showScheduleSheet by remember { mutableStateOf(false) }
    var showMemoryDialog by remember { mutableStateOf(false) }
    var showVoiceSettingsDialog by remember { mutableStateOf(false) }
    var showBriefingExpanded by remember { mutableStateOf(true) }
    var showPermissionsCard by remember { mutableStateOf(false) }
    var showCameraVisionModal by remember { mutableStateOf(false) }
    var inputText by remember { mutableStateOf("") }
    var selectedNavTab by remember { mutableStateOf(MainNavTab.CHAT) }
    var dashboardInitialSection by remember { mutableStateOf(DashboardSection.PDFS) }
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
            selectedNavTab = MainNavTab.LEARN
        }
    }

    val roleRequestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshSpecialPermissions()
    }

    BackHandler(enabled = selectedNavTab != MainNavTab.CHAT) {
        selectedNavTab = MainNavTab.CHAT
    }

    val multiplePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        viewModel.markOneTimePermissionsAsked()
        viewModel.refreshSpecialPermissions()
        showPermissionsCard = false
    }

    // One-time-only initial permission check on first launch ever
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

    val cameraPreviewLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            viewModel.attachImage(bitmap, "Camera Capture")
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

    val snapNoteCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            viewModel.snapHandwrittenNote(bitmap)
            selectedNavTab = MainNavTab.CHAT
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        val isExpandedLayout = maxWidth >= 840.dp

        Image(
            painter = painterResource(id = R.drawable.img_hud_banner),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.18f)
        )

        val isFullScreenLearn = selectedNavTab == MainNavTab.LEARN

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            if (!isFullScreenLearn) {
                ArcReactorHeader(
                    isListening = isListening,
                    isSpeaking = isSpeaking,
                    isThinking = isThinking,
                    rmsLevel = rmsLevel,
                    activeMode = activeMode,
                    voiceGender = voiceGender,
                    isMuted = isMuted,
                    unreadCount = unreadCount,
                    showSideToggleButtons = !isExpandedLayout,
                    onOpenControls = { selectedNavTab = MainNavTab.CONTROLS },
                    onOpenSchedule = { showScheduleSheet = true },
                    onOpenMemory = { selectedNavTab = MainNavTab.MEMORY },
                    onToggleVoiceGender = { viewModel.toggleVoiceGender() },
                    onToggleMute = { viewModel.toggleMute() },
                    onSignOut = onSignOut,
                    autopilotEnabled = settings.autopilotEnabled,
                    isOnline = systemConsciousness.isOnline && !settings.offlineModeForced
                )

                LiveDiagnosticNotifierBanner(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                )

                // Sleek HUD Main Navigation Tab Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(HudSurface.copy(alpha = 0.96f))
                        .border(BorderStroke(1.dp, HudSurfaceBorder), RoundedCornerShape(14.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MainNavTab.values().forEach { tab ->
                        val isSelected = selectedNavTab == tab
                        val tabColor = if (isSelected) StarkGold else TextSecondary
                        val tabBg = if (isSelected) ArcCyan.copy(alpha = 0.18f) else Color.Transparent
                        val tabBorder = if (isSelected) BorderStroke(1.dp, StarkGold.copy(alpha = 0.72f)) else null

                        Surface(
                            onClick = { selectedNavTab = tab },
                            color = tabBg,
                            border = tabBorder,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("nav_tab_${tab.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 2.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = tabColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = tabColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            when (selectedNavTab) {
                MainNavTab.DASHBOARD -> {
                    DashboardScreen(
                        pdfs = pdfs,
                        timeline = timeline,
                        timetable = timetable,
                        tasks = tasks,
                        favourites = favourites,
                        expenses = expenses,
                        monthlyBudgetNaira = settings.monthlyBudgetNaira,
                        creations = creations,
                        callButlerLogs = callButlerLogs,
                        sleepLogs = sleepLogs,
                        scamAlerts = scamAlerts,
                        emergencyProfile = emergencyProfile,
                        weatherSummary = gombeYolaWeather,
                        initialSection = dashboardInitialSection,
                        onUploadPdf = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                        onSnapHandwrittenNote = { showCameraVisionModal = true },
                        onAskPdf = { pdf, prompt ->
                            viewModel.askAboutPdf(pdf, prompt)
                            selectedNavTab = MainNavTab.CHAT
                        },
                        onReadPdfAloud = { pdf -> viewModel.readPdfAloud(pdf) },
                        onShareFile = { path, mime, pkg -> viewModel.shareFile(path, mime, pkg) },
                        onSetPdfReminder = { pdfId, timeExpr -> viewModel.setPdfReminder(pdfId, timeExpr) },
                        onUpdatePdfProgress = { pdfId, pct -> viewModel.updatePdfProgress(pdfId, pct) },
                        onDeletePdf = { pdfId -> viewModel.deletePdf(pdfId) },
                        onAiBuildTimetable = {
                            viewModel.generateAndSaveSemesterTimetable()
                            selectedNavTab = MainNavTab.CHAT
                        },
                        onDeleteTimetable = { viewModel.deleteTimetableEntry(it) },
                        onToggleTask = { viewModel.toggleTask(it) },
                        onDeleteFavourite = { viewModel.deleteFavourite(it) },
                        onPlayFavourite = { songTitle ->
                            selectedNavTab = MainNavTab.CHAT
                            viewModel.sendUserMessage("Play $songTitle", activity)
                        },
                        onAddExpense = { title, amt, cat -> viewModel.addManualExpense(title, amt, cat) },
                        onDeleteExpense = { id -> viewModel.deleteExpense(id) },
                        onUpdateBudget = { budget -> viewModel.updateMonthlyBudget(budget) },
                        onCreateSlides = { topic ->
                            viewModel.createSlidesDeck(topic)
                            selectedNavTab = MainNavTab.CHAT
                        },
                        onCreatePoster = { title, sub, body ->
                            viewModel.createPosterImage(title, sub, body)
                            selectedNavTab = MainNavTab.CHAT
                        },
                        isGeneratingImage = isGeneratingImage,
                        onGenerateAiImage = { prompt ->
                            viewModel.generateAiImage(prompt)
                            selectedNavTab = MainNavTab.CHAT
                        },
                        onRefineImage = { path, instr ->
                            viewModel.refineImageWithInstruction(instr, path)
                            selectedNavTab = MainNavTab.CHAT
                        },
                        onCreateGraphicCard = { cardType, title, sub, body ->
                            viewModel.createGraphicCard(cardType, title, sub, body)
                            selectedNavTab = MainNavTab.CHAT
                        },
                        onDeleteCreation = { id -> viewModel.deleteCreation(id) },
                        onLogSleep = { start, wake, hrs, note -> viewModel.logSleep(start, wake, hrs, note) },
                        onSaveEmergencyProfile = { ep -> viewModel.saveEmergencyProfile(ep) },
                        onTriggerSos = { viewModel.triggerSosAlert() },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    )
                }
                MainNavTab.LEARN -> {
                    LearnTab(
                        learnRoute = learnRoute,
                        activeStudySession = activeStudySession,
                        allStudySessions = allStudySessions,
                        isStudyThinking = isStudyThinking,
                        studyStreamingReply = studyStreamingReply,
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
                        onExitLearn = { selectedNavTab = MainNavTab.CHAT },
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
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
                MainNavTab.MEMORY -> {
                    MemoryScreen(
                        profile = profile,
                        notes = notes,
                        images = images,
                        supabaseConfig = supabaseConfig,
                        persistentMemories = persistentMemories,
                        isAutoMemoryEnabled = isAutoMemoryEnabled,
                        onSaveMemory = { cat, key, content -> viewModel.saveUserMemory(cat, key, content) },
                        onUpdateMemory = { id, cat, key, content -> viewModel.updateUserMemory(id, cat, key, content) },
                        onDeleteMemory = { id -> viewModel.deleteUserMemory(id) },
                        onClearAllMemories = { viewModel.clearAllUserMemories() },
                        onResetMemoriesToDefault = { viewModel.resetUserMemoriesToDefault() },
                        onToggleAutoMemory = { viewModel.setAutoMemoryEnabled(it) },
                        onSaveSupabaseConfig = { url, key -> viewModel.saveSupabaseCredentials(url, key) },
                        onTestSupabaseConnection = { url, key, cb -> viewModel.testSupabaseConnection(url, key, cb) },
                        onSyncNow = { viewModel.triggerSupabaseSync() },
                        onAddNote = { title, content, course -> viewModel.addNote(title, content, course) },
                        onDeleteNote = { viewModel.deleteNote(it) },
                        onDeleteImage = { viewModel.deleteSavedImage(it) },
                        onOpenEditProfile = { showMemoryDialog = true },
                        onUploadNewPhoto = {
                            memoryPhotoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onReadNoteAloud = { note -> viewModel.readNoteAloud(note) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    )
                }
                MainNavTab.CONTROLS -> {
                    ControlCenterScreen(
                        state = deviceControls,
                        hasWriteSecureSettings = hasWriteSecureSettings,
                        adbUnlockCommand = viewModel.getAdbUnlockCommand(),
                        onRefreshPermissions = { viewModel.refreshSpecialPermissions() },
                        onWifiToggle = { viewModel.setWifiControl(it) },
                        onMobileDataToggle = { viewModel.setMobileDataControl(it) },
                        onHotspotToggle = { viewModel.setHotspotControl(it) },
                        onAirplaneToggle = { viewModel.setAirplaneModeControl(it) },
                        onDataSaverToggle = { viewModel.setDataSaverControl(it) },
                        onBrightnessChange = { viewModel.setBrightness(it, activity) },
                        onEyeProtectionToggle = { viewModel.setEyeProtectionControl(it) },
                        onDarkModeToggle = { viewModel.setDarkModeControl(it) },
                        onAutoRotateToggle = { viewModel.setAutoRotateControl(it) },
                        onAutoBrightnessToggle = { viewModel.setAutoBrightnessControl(it) },
                        onMediaVolumeChange = { viewModel.setMediaVolumePercent(it) },
                        onRingVolumeChange = { viewModel.setRingVolumePercent(it) },
                        onAlarmVolumeChange = { viewModel.setAlarmVolumePercent(it) },
                        onRingerModeChange = { viewModel.setRingerModeControl(it) },
                        onDndToggle = { viewModel.setDoNotDisturbControl(it) },
                        onFlashlightToggle = { viewModel.toggleFlashlight() },
                        onBluetoothToggle = { viewModel.toggleBluetoothAndScan(it) },
                        onLocationToggle = { viewModel.setLocationControl(it) },
                        onNfcToggle = { viewModel.setNfcControl(it) },
                        onBatterySaverToggle = { viewModel.setBatterySaverControl(it) },
                        isAlwaysListening = isAlwaysListening,
                        onToggleAlwaysListening = { viewModel.toggleAlwaysListening(it) },
                        systemConsciousness = systemConsciousness,
                        autopilotLogs = autopilotLogs,
                        siriWakeOverlayEnabled = settings.siriWakeOverlayEnabled,
                        silentHudEnabled = settings.silentHudEnabled,
                        autopilotEnabled = settings.autopilotEnabled,
                        autoOffIdleDataEnabled = settings.autoOffIdleDataEnabled,
                        autoOffUnusedRadiosEnabled = settings.autoOffUnusedRadiosEnabled,
                        offlineModeForced = settings.offlineModeForced,
                        onToggleSiriWakeOverlay = { viewModel.toggleSiriWakeOverlay(it) },
                        onToggleSilentHud = { viewModel.toggleSilentHud(it) },
                        onToggleAutopilot = { viewModel.toggleAutopilot(it) },
                        autonomyLevel = settings.autonomyLevel,
                        onSelectAutonomyLevel = { viewModel.setAutonomyLevel(it) },
                        onToggleAutoOffIdleData = { viewModel.toggleAutoOffIdleData(it) },
                        onToggleAutoOffUnusedRadios = { viewModel.toggleAutoOffUnusedRadios(it) },
                        onToggleOfflineModeForced = { viewModel.toggleOfflineModeForced(it) },
                        onSystemNavigate = { viewModel.triggerSystemNavigation(it) },
                        onRunDiagnostics = { viewModel.runDiagnostics() },
                        onOpenCameraVision = { showCameraVisionModal = true },
                        onOpenWebPortal = { viewModel.openWebPortal("https://mau.edu.ng/") },
                        onSetScreenTimeout = { secs -> viewModel.setScreenTimeoutSeconds(secs) },
                        onSetTimerSeconds = { secs, lbl -> viewModel.setTimerCommand(secs, lbl) },
                        onSystemUiAction = { action -> viewModel.performSystemUiAction(action) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    )
                }
                MainNavTab.CHAT -> {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                if (isExpandedLayout) {
                    Surface(
                        color = HudSurface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, HudSurfaceBorder),
                        modifier = Modifier
                            .width(290.dp)
                            .fillMaxHeight()
                    ) {
                        ControlsPane(
                            state = deviceControls,
                            hasWriteSecureSettings = hasWriteSecureSettings,
                            onBrightnessChange = { viewModel.setBrightness(it, activity) },
                            onVolumeChange = { viewModel.setVolume(it) },
                            onToggleFlashlight = { viewModel.toggleFlashlight() },
                            onToggleWifi = { viewModel.setWifiControl(it) },
                            onToggleData = { viewModel.setMobileDataControl(!deviceControls.mobileDataOn) },
                            onToggleBluetooth = { viewModel.toggleBluetoothAndScan(it) },
                            onConnectBluetooth = { viewModel.connectBluetoothDevice(it) },
                            onLaunchApp = { viewModel.launchApp(it) },
                            isAlwaysListening = isAlwaysListening,
                            onToggleAlwaysListening = { viewModel.toggleAlwaysListening(it) },
                            systemConsciousness = systemConsciousness,
                            siriWakeOverlayEnabled = settings.siriWakeOverlayEnabled,
                            autopilotEnabled = settings.autopilotEnabled,
                            autoOffIdleDataEnabled = settings.autoOffIdleDataEnabled,
                            autoOffUnusedRadiosEnabled = settings.autoOffUnusedRadiosEnabled,
                            offlineModeForced = settings.offlineModeForced,
                            onToggleSiriWakeOverlay = { viewModel.toggleSiriWakeOverlay(it) },
                            onToggleAutopilot = { viewModel.toggleAutopilot(it) },
                            autonomyLevel = settings.autonomyLevel,
                            onSelectAutonomyLevel = { viewModel.setAutonomyLevel(it) },
                            onToggleAutoOffIdleData = { viewModel.toggleAutoOffIdleData(it) },
                            onToggleAutoOffUnusedRadios = { viewModel.toggleAutoOffUnusedRadios(it) },
                            onToggleOfflineModeForced = { viewModel.toggleOfflineModeForced(it) },
                            onSystemNavigate = { viewModel.triggerSystemNavigation(it) },
                            onRequestBatteryOptimization = onRequestBatteryOptimization,
                            onRequestOverlayPermission = onRequestOverlayPermission,
                            onOpenControlCenter = { showControlCenterSheet = true; showControlsSheet = false },
                            onRunDiagnostics = { viewModel.runDiagnostics() },
                            onOpenCameraVision = { showCameraVisionModal = true },
                            onOpenWebPortal = { viewModel.openWebPortal("https://mau.edu.ng/") }
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .imePadding(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 700.dp)
                    ) {
                        TelemetryStrip(
                            batteryPercent = deviceControls.batteryPercent,
                            ringerLabel = deviceControls.ringerLabel,
                            brightnessPercent = (deviceControls.brightness * 100).toInt(),
                            unreadCount = unreadCount,
                            isHandsFree = settings.handsFreeModeEnabled,
                            isOnline = systemConsciousness.isOnline,
                            offlineModeForced = settings.offlineModeForced,
                            onToggleOfflineMode = { viewModel.toggleOfflineModeForced(!settings.offlineModeForced) },
                            onMorningBriefingClick = {
                                showBriefingExpanded = true
                                viewModel.triggerMorningBriefing(speakAloud = true)
                            },
                            onInboxClick = {
                                if (!isExpandedLayout) showScheduleSheet = true
                            },
                            onPermissionsClick = { showPermissionsCard = !showPermissionsCard },
                            onDiagnosticsClick = { viewModel.runDiagnostics() },
                            onVoiceSettingsClick = { showVoiceSettingsDialog = true },
                            onToggleHandsFree = { viewModel.toggleHandsFreeMode(!settings.handsFreeModeEnabled) }
                        )

                        // Organized Chat Quick-Workspace Bar (Screen Share + PDFs + Notes)
                        Surface(
                            color = if (isScreenSharing) EmeraldOnline.copy(alpha = 0.14f) else HudSurface.copy(alpha = 0.90f),
                            border = BorderStroke(
                                1.dp,
                                if (isScreenSharing) EmeraldOnline else ArcCyan.copy(alpha = 0.40f)
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (isScreenSharing) viewModel.stopScreenSharing() else startScreenShareFlow()
                                        }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                        .testTag("chat_screen_share_button"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = if (isScreenSharing) Icons.Filled.StopScreenShare else Icons.Filled.PresentToAll,
                                            contentDescription = "Share Screen",
                                            tint = if (isScreenSharing) EmeraldOnline else ArcCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (isScreenSharing) {
                                                "JARVIS LIVE SCREEN ACTIVE — Ask 'Solve this'"
                                            } else {
                                                "Share Screen With Jarvis"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isScreenSharing) EmeraldOnline else ArcCyan,
                                            maxLines = 1
                                        )
                                    }
                                    Surface(
                                        color = if (isScreenSharing) AlertCrimson.copy(alpha = 0.16f) else StarkGold.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = if (isScreenSharing) "STOP" else "SHARE",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isScreenSharing) AlertCrimson else StarkGold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { runCatching { pdfPickerLauncher.launch(arrayOf("application/pdf")) } },
                                        border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.55f)),
                                        shape = RoundedCornerShape(9.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                            .testTag("chat_upload_pdf_button")
                                    ) {
                                        Icon(Icons.Filled.UploadFile, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Upload PDF", style = MaterialTheme.typography.labelSmall, color = ArcCyan, maxLines = 1, softWrap = false)
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            dashboardInitialSection = DashboardSection.PDFS
                                            selectedNavTab = MainNavTab.DASHBOARD
                                        },
                                        border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.55f)),
                                        shape = RoundedCornerShape(9.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                            .testTag("chat_my_pdfs_button")
                                    ) {
                                        Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = StarkGold, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("My PDFs (${pdfs.size})", style = MaterialTheme.typography.labelSmall, color = StarkGold, maxLines = 1, softWrap = false)
                                    }

                                    OutlinedButton(
                                        onClick = { runCatching { snapNoteCameraLauncher.launch(null) } },
                                        border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.55f)),
                                        shape = RoundedCornerShape(9.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                            .testTag("chat_snap_note_button")
                                    ) {
                                        Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Snap Note", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }

                        // Real Permissions Grant Card
                        AnimatedVisibility(visible = showPermissionsCard) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
                                border = BorderStroke(1.dp, StarkGold),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Filled.Security, contentDescription = null, tint = StarkGold)
                                        Text(
                                            text = "GRANT REAL PHONE PERMISSIONS",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = StarkGold
                                        )
                                    }
                                    Text(
                                        text = "To let Jarvis read your real missed calls, scan Bluetooth devices, capture WhatsApp notifications, and record voice, grant permissions below:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                val perms = mutableListOf(
                                                    Manifest.permission.RECORD_AUDIO,
                                                    Manifest.permission.READ_CALL_LOG,
                                                    Manifest.permission.READ_CONTACTS,
                                                    Manifest.permission.CALL_PHONE
                                                )
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                    perms.add(Manifest.permission.ANSWER_PHONE_CALLS)
                                                }
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                    perms.add(Manifest.permission.BLUETOOTH_SCAN)
                                                    perms.add(Manifest.permission.BLUETOOTH_CONNECT)
                                                } else {
                                                    perms.add(Manifest.permission.ACCESS_FINE_LOCATION)
                                                }
                                                multiplePermissionsLauncher.launch(perms.toTypedArray())
                                            },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = ObsidianBlack)
                                        ) {
                                            Text("Grant All Permissions", fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                try {
                                                    val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                                    context.startActivity(intent)
                                                } catch (_: Exception) {}
                                            },
                                            modifier = Modifier.weight(1f),
                                            border = BorderStroke(1.dp, ArcCyan)
                                        ) {
                                            Text("Enable Notif Access", color = ArcCyan)
                                        }
                                    }
                                }
                            }
                        }

                        // Podcast Voice Reader Banner
                        AnimatedVisibility(visible = isVoiceReadingActive) {
                            Surface(
                                color = EmeraldOnline.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, EmeraldOnline),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, tint = EmeraldOnline)
                                        Text("JARVIS PODCAST READER ACTIVE", style = MaterialTheme.typography.labelMedium, color = EmeraldOnline, fontWeight = FontWeight.Bold)
                                    }
                                    TextButton(onClick = { viewModel.stopVoiceReader() }) {
                                        Text("Stop Reading", color = AlertCrimson, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        // Pimmmm Banner
                        AnimatedVisibility(visible = pimmmmBanner != null) {
                            Surface(
                                color = StarkGold.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, StarkGold),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = StarkGold)
                                        Text(
                                            text = pimmmmBanner.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = StarkGold
                                        )
                                    }
                                    IconButton(onClick = { viewModel.dismissPimmmm() }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Dismiss", tint = StarkGold)
                                    }
                                }
                            }
                        }

                        // Autonomy Level 2 / Plan Confirmation Banner
                        val activeProposal = pendingAutopilotProposal
                        val activeConfirm = pendingConfirmation
                        AnimatedVisibility(visible = activeConfirm != null || activeProposal != null) {
                            Surface(
                                color = ArcCyan.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, ArcCyan),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                                    .testTag("autonomy_confirmation_banner")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = activeConfirm?.title ?: activeProposal?.title.orEmpty(),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = ArcCyan
                                    )
                                    Text(
                                        text = activeConfirm?.prompt ?: activeProposal?.summary.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                if (activeConfirm != null) viewModel.approvePendingConfirmation()
                                                else viewModel.approveAutopilotProposal()
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline, contentColor = ObsidianBlack),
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

                        // Error Banner
                        AnimatedVisibility(visible = errorBanner != null) {
                            Surface(
                                color = AlertCrimson.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, AlertCrimson),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = errorBanner.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AlertCrimson,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { viewModel.dismissError() }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Dismiss error", tint = AlertCrimson)
                                    }
                                }
                            }
                        }

                        // Morning Briefing Card
                        if (briefingText != null) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated.copy(alpha = 0.92f)),
                                border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.45f)),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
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
                                            Icon(
                                                imageVector = Icons.Filled.WbSunny,
                                                contentDescription = null,
                                                tint = StarkGold,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "MORNING BRIEFING",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = StarkGold
                                            )
                                        }
                                        TextButton(onClick = { showBriefingExpanded = !showBriefingExpanded }) {
                                            Text(
                                                text = if (showBriefingExpanded) "Hide" else "Show",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ArcCyan
                                            )
                                        }
                                    }
                                    AnimatedVisibility(visible = showBriefingExpanded) {
                                        Text(
                                            text = briefingText.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        // Chat Message Stream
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
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (messages.isEmpty() && streamingReply == null) {
                                item {
                                    QuickStartSuggestions(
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
                                    onSpeakAloud = { txt -> viewModel.speakMessageAloud(txt) },
                                    onSaveAsNote = { txt -> viewModel.saveMessageAsNote(txt) },
                                    onExportPdf = { txt -> viewModel.exportMessageAsPdf(txt) },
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

                        QuickActionChipsRow(
                            isScreenSharing = isScreenSharing,
                            onSelectPrompt = { prompt -> viewModel.sendUserMessage(prompt, activity) },
                            onOpenImageStudio = { showImageGenDialog = true }
                        )

                        if (draftReply != null && !isExpandedLayout) {
                            Surface(
                                color = ArcCyan.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, ArcCyan),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Draft to ${draftReply?.senderName}:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ArcCyan
                                        )
                                        Text(
                                            text = draftReply?.draftText.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall
                                        )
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
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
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
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = attachment.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ArcCyan
                                    )
                                    Text(
                                        text = "Ask 'Solve this circuit' or 'What is this?'",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                IconButton(onClick = { viewModel.clearAttachedImage() }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove", tint = TextMuted)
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
                                Text(
                                    text = "Synthesizing / Refining AI artwork...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StarkGold,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                color = StarkGold,
                                trackColor = HudSurfaceElevated
                            )
                        } else if (isThinking && streamingReply == null) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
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
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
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
                                        text = "Replying to ${if (MessageSender.fromRaw(replyTarget.sender) == MessageSender.USER) "yourself" else "JARVIS"}",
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
                                IconButton(
                                    onClick = { viewModel.clearReplyTarget() },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Cancel reply", tint = TextMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                        }

                        BottomCommandBar(
                            inputText = inputText,
                            onInputChange = { inputText = it },
                            isListening = isListening,
                            onSend = {
                                val toSend = inputText.trim()
                                inputText = ""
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
                                    val hasPerm = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    viewModel.startVoiceListening(
                                        hasPermission = hasPerm,
                                        onNeedPermission = {
                                            multiplePermissionsLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                        }
                                    )
                                }
                            },
                            onPickPhoto = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onTakePhoto = { showCameraVisionModal = true }
                        )
                    }
                }

                if (isExpandedLayout) {
                    Surface(
                        color = HudSurface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, HudSurfaceBorder),
                        modifier = Modifier
                            .width(320.dp)
                            .fillMaxHeight()
                    ) {
                        ScheduleInboxPane(
                            tasks = tasks,
                            timetable = timetable,
                            notifications = notifications,
                            draftReply = draftReply,
                            onToggleTask = { viewModel.toggleTask(it) },
                            onAddTask = { t, d -> viewModel.addTask(t, d) },
                            onDeleteTask = { viewModel.deleteTask(it) },
                            onAddTimetable = { c, d, tm, v, lec -> viewModel.addTimetableEntry(c, d, tm, v, lec) },
                            onDeleteTimetable = { viewModel.deleteTimetableEntry(it) },
                            onSimulateNotification = { viewModel.simulateIncomingNotification() },
                            onSelectNotificationReply = { viewModel.selectNotificationForReply(it) },
                            onUpdateDraftText = { viewModel.updateDraftText(it) },
                            onSendDraftReply = { viewModel.sendDraftReply() }
                        )
                    }
                }
            }
                }
            }
        }
    }

    if (showControlsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showControlsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = HudSurface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            ControlsPane(
                state = deviceControls,
                hasWriteSecureSettings = hasWriteSecureSettings,
                onBrightnessChange = { viewModel.setBrightness(it, activity) },
                onVolumeChange = { viewModel.setVolume(it) },
                onToggleFlashlight = { viewModel.toggleFlashlight() },
                onToggleWifi = { viewModel.setWifiControl(it) },
                onToggleData = { viewModel.setMobileDataControl(!deviceControls.mobileDataOn) },
                onToggleBluetooth = { viewModel.toggleBluetoothAndScan(it) },
                onConnectBluetooth = { viewModel.connectBluetoothDevice(it) },
                onLaunchApp = { viewModel.launchApp(it) },
                isAlwaysListening = isAlwaysListening,
                onToggleAlwaysListening = { viewModel.toggleAlwaysListening(it) },
                systemConsciousness = systemConsciousness,
                siriWakeOverlayEnabled = settings.siriWakeOverlayEnabled,
                autopilotEnabled = settings.autopilotEnabled,
                autoOffIdleDataEnabled = settings.autoOffIdleDataEnabled,
                autoOffUnusedRadiosEnabled = settings.autoOffUnusedRadiosEnabled,
                offlineModeForced = settings.offlineModeForced,
                onToggleSiriWakeOverlay = { viewModel.toggleSiriWakeOverlay(it) },
                onToggleAutopilot = { viewModel.toggleAutopilot(it) },
                autonomyLevel = settings.autonomyLevel,
                onSelectAutonomyLevel = { viewModel.setAutonomyLevel(it) },
                onToggleAutoOffIdleData = { viewModel.toggleAutoOffIdleData(it) },
                onToggleAutoOffUnusedRadios = { viewModel.toggleAutoOffUnusedRadios(it) },
                onToggleOfflineModeForced = { viewModel.toggleOfflineModeForced(it) },
                onSystemNavigate = { viewModel.triggerSystemNavigation(it) },
                onRequestBatteryOptimization = onRequestBatteryOptimization,
                onRequestOverlayPermission = onRequestOverlayPermission,
                onOpenControlCenter = { showControlCenterSheet = true; showControlsSheet = false },
                onRunDiagnostics = { viewModel.runDiagnostics(); showControlsSheet = false },
                onOpenCameraVision = { showCameraVisionModal = true; showControlsSheet = false },
                onOpenWebPortal = { viewModel.openWebPortal("https://mau.edu.ng/"); showControlsSheet = false },
                modifier = Modifier.navigationBarsPadding()
            )
        }
    }

    if (showControlCenterSheet) {
        ModalBottomSheet(
            onDismissRequest = { showControlCenterSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = HudSurface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            ControlCenterScreen(
                state = deviceControls,
                hasWriteSecureSettings = hasWriteSecureSettings,
                adbUnlockCommand = viewModel.getAdbUnlockCommand(),
                onRefreshPermissions = { viewModel.refreshSpecialPermissions() },
                onWifiToggle = { viewModel.setWifiControl(it) },
                onMobileDataToggle = { viewModel.setMobileDataControl(it) },
                onHotspotToggle = { viewModel.setHotspotControl(it) },
                onAirplaneToggle = { viewModel.setAirplaneModeControl(it) },
                onDataSaverToggle = { viewModel.setDataSaverControl(it) },
                onBrightnessChange = { viewModel.setBrightness(it, activity) },
                onEyeProtectionToggle = { viewModel.setEyeProtectionControl(it) },
                onDarkModeToggle = { viewModel.setDarkModeControl(it) },
                onAutoRotateToggle = { viewModel.setAutoRotateControl(it) },
                onAutoBrightnessToggle = { viewModel.setAutoBrightnessControl(it) },
                onMediaVolumeChange = { viewModel.setMediaVolumePercent(it) },
                onRingVolumeChange = { viewModel.setRingVolumePercent(it) },
                onAlarmVolumeChange = { viewModel.setAlarmVolumePercent(it) },
                onRingerModeChange = { viewModel.setRingerModeControl(it) },
                onDndToggle = { viewModel.setDoNotDisturbControl(it) },
                onFlashlightToggle = { viewModel.toggleFlashlight() },
                onBluetoothToggle = { viewModel.toggleBluetoothAndScan(it) },
                onLocationToggle = { viewModel.setLocationControl(it) },
                onNfcToggle = { viewModel.setNfcControl(it) },
                onBatterySaverToggle = { viewModel.setBatterySaverControl(it) },
                isAlwaysListening = isAlwaysListening,
                onToggleAlwaysListening = { viewModel.toggleAlwaysListening(it) },
                systemConsciousness = systemConsciousness,
                autopilotLogs = autopilotLogs,
                siriWakeOverlayEnabled = settings.siriWakeOverlayEnabled,
                silentHudEnabled = settings.silentHudEnabled,
                autopilotEnabled = settings.autopilotEnabled,
                autoOffIdleDataEnabled = settings.autoOffIdleDataEnabled,
                autoOffUnusedRadiosEnabled = settings.autoOffUnusedRadiosEnabled,
                offlineModeForced = settings.offlineModeForced,
                onToggleSiriWakeOverlay = { viewModel.toggleSiriWakeOverlay(it) },
                onToggleSilentHud = { viewModel.toggleSilentHud(it) },
                onToggleAutopilot = { viewModel.toggleAutopilot(it) },
                autonomyLevel = settings.autonomyLevel,
                onSelectAutonomyLevel = { viewModel.setAutonomyLevel(it) },
                onToggleAutoOffIdleData = { viewModel.toggleAutoOffIdleData(it) },
                onToggleAutoOffUnusedRadios = { viewModel.toggleAutoOffUnusedRadios(it) },
                onToggleOfflineModeForced = { viewModel.toggleOfflineModeForced(it) },
                onSystemNavigate = { viewModel.triggerSystemNavigation(it) },
                onRunDiagnostics = { viewModel.runDiagnostics(); showControlCenterSheet = false },
                onOpenCameraVision = { showCameraVisionModal = true; showControlCenterSheet = false },
                onOpenWebPortal = { viewModel.openWebPortal("https://mau.edu.ng/"); showControlCenterSheet = false },
                onSetScreenTimeout = { secs -> viewModel.setScreenTimeoutSeconds(secs) },
                onSetTimerSeconds = { secs, lbl -> viewModel.setTimerCommand(secs, lbl) },
                onSystemUiAction = { action -> viewModel.performSystemUiAction(action) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(600.dp)
                    .navigationBarsPadding()
            )
        }
    }

    if (showScheduleSheet) {
        ModalBottomSheet(
            onDismissRequest = { showScheduleSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = HudSurface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            ScheduleInboxPane(
                tasks = tasks,
                timetable = timetable,
                notifications = notifications,
                draftReply = draftReply,
                onToggleTask = { viewModel.toggleTask(it) },
                onAddTask = { t, d -> viewModel.addTask(t, d) },
                onDeleteTask = { viewModel.deleteTask(it) },
                onAddTimetable = { c, d, tm, v, lec -> viewModel.addTimetableEntry(c, d, tm, v, lec) },
                onDeleteTimetable = { viewModel.deleteTimetableEntry(it) },
                onSimulateNotification = { viewModel.simulateIncomingNotification() },
                onSelectNotificationReply = { viewModel.selectNotificationForReply(it) },
                onUpdateDraftText = { viewModel.updateDraftText(it) },
                onSendDraftReply = { viewModel.sendDraftReply() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(540.dp)
                    .navigationBarsPadding()
            )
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
                    "Open Play Store: Speech Services" -> {
                        viewModel.launchApp("play store")
                    }
                    "Enable Always Listening" -> {
                        viewModel.toggleAlwaysListening(true)
                        viewModel.runDiagnostics()
                    }
                    "Disable Battery Opt" -> onRequestBatteryOptimization()
                    "Allow Overlay" -> onRequestOverlayPermission()
                    "Enable Notif Access" -> {
                        runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                    }
                    "Enable Accessibility" -> {
                        runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    }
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
                        selectedNavTab = MainNavTab.CONTROLS
                    }
                    "Grant Camera" -> {
                        multiplePermissionsLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                    }
                    "Sign in with Google" -> {
                        viewModel.dismissDiagnostics()
                        showVoiceSettingsDialog = true
                    }
                    "Copy APK SHA-1" -> {
                        val sha1 = viewModel.getRuntimeApkSha1()
                        if (!sha1.isNullOrBlank()) {
                            val cb = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            cb?.setPrimaryClip(android.content.ClipData.newPlainText("JARVIS APK SHA-1", sha1))
                            android.widget.Toast.makeText(
                                context,
                                "Copied APK SHA-1: $sha1. Add it in Firebase Console or rebuild with debug.keystore.base64.",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                    "Copy App Check Token" -> {
                        val token = com.example.firebase.getAppCheckDebugSecret(context)
                        if (!token.isNullOrBlank()) {
                            val cb = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            cb?.setPrimaryClip(android.content.ClipData.newPlainText("JARVIS App Check Debug Secret", token))
                            android.widget.Toast.makeText(
                                context,
                                "Copied App Check Debug Token: $token. Add it in Firebase Console > App Check > Apps > Manage debug tokens.",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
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
            onDismiss = { viewModel.closeWebPortal() },
            onSaveCredential = { label, url, user, pass -> viewModel.savePortalCredential(label, url, user, pass) },
            onDeleteCredential = { id -> viewModel.deletePortalCredential(id) },
            onSummarizePageText = { title, pageText ->
                viewModel.summarizeWebPortalPage(title, pageText)
                selectedNavTab = MainNavTab.CHAT
            }
        )
    }

    if (showCameraVisionModal) {
        CameraVisionDialog(
            hasCameraPermission = viewModel.permissionManager.isCameraGranted(),
            onRequestCameraPermission = {
                multiplePermissionsLauncher.launch(arrayOf(Manifest.permission.CAMERA))
            },
            onDismiss = { showCameraVisionModal = false },
            onCaptured = { bitmap, asHandwrittenNote ->
                showCameraVisionModal = false
                if (asHandwrittenNote) {
                    viewModel.snapHandwrittenNote(bitmap)
                } else {
                    viewModel.attachImage(bitmap, "CameraX Vision")
                }
                selectedNavTab = MainNavTab.CHAT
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
                    label = { Text("Describe edits (e.g. Make background cyberpunk Yola sunset)") },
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
        val styleOptions = listOf(
            "Photorealistic",
            "Cyberpunk",
            "Anime",
            "Blueprint",
            "Watercolor",
            "3D Render",
            "Minimalist Logo"
        )
        AlertDialog(
            onDismissRequest = { showImageGenDialog = false },
            containerColor = HudSurface,
            title = {
                Text("AI Image Studio", color = ArcCyan, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Describe what you want JARVIS to create:",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = imgSubject,
                        onValueChange = { imgSubject = it },
                        label = { Text("Subject (e.g. futuristic Lagos skyline)") },
                        colors = hudTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Style",
                        style = MaterialTheme.typography.labelSmall,
                        color = StarkGold,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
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
                                Text(
                                    text = st,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) ArcCyan else TextSecondary
                                )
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
}

@Composable
private fun TelemetryStrip(
    batteryPercent: Int,
    ringerLabel: String,
    brightnessPercent: Int,
    unreadCount: Int,
    isHandsFree: Boolean,
    isOnline: Boolean,
    offlineModeForced: Boolean,
    onToggleOfflineMode: () -> Unit,
    onMorningBriefingClick: () -> Unit,
    onInboxClick: () -> Unit,
    onPermissionsClick: () -> Unit,
    onDiagnosticsClick: () -> Unit,
    onVoiceSettingsClick: () -> Unit,
    onToggleHandsFree: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TelemetryChip(
            text = when {
                offlineModeForced -> "OFFLINE MODE"
                isOnline -> "ONLINE"
                else -> "OFFLINE"
            },
            color = if (offlineModeForced || !isOnline) StarkGold else EmeraldOnline,
            icon = if (offlineModeForced || !isOnline) Icons.Filled.CloudOff else Icons.Filled.Wifi,
            onClick = onToggleOfflineMode
        )
        TelemetryChip(
            text = "$batteryPercent% • $ringerLabel",
            color = EmeraldOnline,
            icon = Icons.Filled.BatteryChargingFull
        )
        TelemetryChip(
            text = if (isHandsFree) "Hands-Free ON" else "Hands-Free",
            color = if (isHandsFree) EmeraldOnline else TextSecondary,
            icon = Icons.Filled.GraphicEq,
            onClick = onToggleHandsFree
        )
        TelemetryChip(
            text = "Settings & Gmail",
            color = ArcCyan,
            icon = Icons.Filled.Settings,
            onClick = onVoiceSettingsClick
        )
        TelemetryChip(
            text = "Briefing",
            color = StarkGold,
            icon = Icons.Filled.WbSunny,
            onClick = onMorningBriefingClick
        )
        TelemetryChip(
            text = "Permissions",
            color = StarkGold,
            icon = Icons.Filled.Security,
            onClick = onPermissionsClick
        )
        TelemetryChip(
            text = "Diagnostic",
            color = ArcCyan,
            icon = Icons.Filled.Build,
            onClick = onDiagnosticsClick
        )
        TelemetryChip(
            text = "Bright $brightnessPercent%",
            color = ArcCyan
        )
        if (unreadCount > 0) {
            TelemetryChip(
                text = "$unreadCount Unread",
                color = StarkGold,
                icon = Icons.Filled.NotificationsActive,
                onClick = onInboxClick
            )
        }
    }
}

@Composable
private fun TelemetryChip(
    text: String,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(50))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(13.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessageRecord,
    isStreaming: Boolean = false,
    onOpenUrl: (String) -> Unit = {},
    onCopyText: (String) -> Unit = {},
    onReply: () -> Unit = {},
    onSpeakAloud: (String) -> Unit = {},
    onSaveAsNote: (String) -> Unit = {},
    onExportPdf: (String) -> Unit = {},
    onRefineImage: (String) -> Unit = {},
    onShareImage: (String) -> Unit = {},
    onSaveToGallery: (String) -> Unit = {}
) {
    val isUser = MessageSender.fromRaw(message.sender) == MessageSender.USER
    val mode = JarvisMode.fromRaw(message.mood)

    val studioImagePath = remember(message.text) {
        Regex("\\[STUDIO_IMG:([^\\]]+)\\]").find(message.text)?.groupValues?.getOrNull(1)?.trim()
    }
    val displayText = remember(message.text) {
        message.text.replace(Regex("\\n?\\[STUDIO_IMG:[^\\]]+\\]"), "").trim()
    }
    val studioBitmap = remember(studioImagePath) {
        if (studioImagePath.isNullOrBlank()) null
        else runCatching {
            val f = java.io.File(studioImagePath)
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
                    .padding(end = 8.dp, top = 2.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .border(1.dp, ArcCyan.copy(alpha = 0.6f), CircleShape)
            )
        }

        Column(
            modifier = Modifier
                .widthIn(max = 340.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = if (isUser) 18.dp else 4.dp,
                        topEnd = if (isUser) 4.dp else 18.dp,
                        bottomStart = 18.dp,
                        bottomEnd = 18.dp
                    )
                )
                .background(
                    if (isUser) {
                        Brush.linearGradient(listOf(ArcCyan.copy(alpha = 0.24f), ArcCyan.copy(alpha = 0.14f)))
                    } else {
                        Brush.linearGradient(listOf(HudSurfaceElevated, HudSurface))
                    }
                )
                .border(
                    1.dp,
                    if (isUser) ArcCyan.copy(alpha = 0.5f) else HudSurfaceBorder,
                    RoundedCornerShape(
                        topStart = if (isUser) 18.dp else 4.dp,
                        topEnd = if (isUser) 4.dp else 18.dp,
                        bottomStart = 18.dp,
                        bottomEnd = 18.dp
                    )
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!isUser) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isStreaming) "JARVIS • STREAMING" else "JARVIS",
                        style = MaterialTheme.typography.labelSmall,
                        color = ArcCyan
                    )
                    Text(
                        text = "• ${mode.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (mode == JarvisMode.STUDY) StarkGold else TextMuted
                    )
                }
            }
            if (displayText.isNotBlank()) {
                JarvisFormattedContent(
                    text = displayText,
                    textColor = MaterialTheme.colorScheme.onSurface,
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
                        .border(1.dp, ArcCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BubbleToolPill(
                        label = "Save Gallery",
                        icon = Icons.Filled.Download,
                        color = EmeraldOnline,
                        onClick = { onSaveToGallery(studioImagePath) }
                    )
                    BubbleToolPill(
                        label = "Refine Image",
                        icon = Icons.Filled.AutoAwesome,
                        color = StarkGold,
                        onClick = { onRefineImage(studioImagePath) }
                    )
                    BubbleToolPill(
                        label = "Share PNG",
                        icon = Icons.Filled.Share,
                        color = ArcCyan,
                        onClick = { onShareImage(studioImagePath) }
                    )
                }
            }
            if (!isUser && !isStreaming && displayText.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BubbleToolPill(
                        label = "Copy",
                        icon = Icons.Filled.ContentCopy,
                        color = TextSecondary,
                        onClick = { onCopyText(displayText) }
                    )
                    BubbleToolPill(
                        label = "Reply",
                        icon = Icons.AutoMirrored.Filled.Reply,
                        color = ArcCyan,
                        onClick = onReply
                    )
                    BubbleToolPill(
                        label = "Speak",
                        icon = Icons.Filled.VolumeUp,
                        color = ArcCyan,
                        onClick = { onSpeakAloud(displayText) }
                    )
                    BubbleToolPill(
                        label = "Save Note",
                        icon = Icons.Filled.NoteAdd,
                        color = EmeraldOnline,
                        onClick = { onSaveAsNote(displayText) }
                    )
                    BubbleToolPill(
                        label = "PDF",
                        icon = Icons.Filled.PictureAsPdf,
                        color = StarkGold,
                        onClick = { onExportPdf(displayText) }
                    )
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
            .background(color.copy(alpha = 0.1f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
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
private fun QuickStartSuggestions(onSelectPrompt: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "TRY SAYING OR TAPPING:",
            style = MaterialTheme.typography.labelSmall,
            color = StarkGold
        )
        listOf(
            "Explain any PDF or topic step-by-step with clear examples",
            "Latest news today & live weather forecast",
            "Summarize my unread notifications or check messages",
            "Help me plan my tasks and study schedule for this week",
            "Hey Jarvis! What can you help me with today?"
        ).forEach { sample ->
            Surface(
                color = HudSurfaceElevated,
                border = BorderStroke(1.dp, HudSurfaceBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectPrompt(sample) }
            ) {
                Text(
                    text = "\"$sample\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = ArcCyan,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

@Composable
private fun QuickActionChipsRow(
    isScreenSharing: Boolean = false,
    onSelectPrompt: (String) -> Unit,
    onOpenImageStudio: () -> Unit = {}
) {
    val screenChips = if (isScreenSharing) {
        listOf(
            "What's on screen?" to "Jarvis, what do you understand here on my screen?",
            "Explain Step-by-Step" to "Explain this on my screen step by step with examples",
            "Solve Screen Q" to "Solve this question on my screen step by step",
            "Plain Summary" to "Simplify what is on my screen into clear, concise points",
            "Summarize Page" to "Summarize this page on my screen"
        )
    } else emptyList()

    val chips = screenChips + listOf(
        "Generate Image" to "__OPEN_IMAGE_STUDIO__",
        "Refine Image" to "Refine this image with dramatic sunset lighting and crisp details",
        "Design Card" to "Design a custom greeting card with golden futuristic theme",
        "Deep Research" to "Research latest developments in clean renewable energy and summarize",
        "Diagnostic" to "Run diagnostic check",
        "MAU Portal" to "Open MAU portal",
        "Weather" to "What is the weather in Gombe and Yola today?",
        "Make Assignment PDF" to "Write a detailed assignment report and export it as a PDF",
        "Make Slides" to "Create clean presentation slide notes on my topic",
        "Build Timetable" to "Help me organize a balanced weekly study timetable",
        "Play Current Song" to "Play the current song",
        "Next Song" to "Next song",
        "Open Gallery" to "Open my Gallery",
        "Hey Jarvis" to "Hey Jarvis, what's up?",
        "Hype Me" to "Jarvis, hype me up!",
        "Enable Data" to "Jarvis, turn on mobile data",
        "Night Review" to "Jarvis night review"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        chips.forEach { (label, prompt) ->
            val isScreenChip = isScreenSharing && screenChips.any { it.first == label }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (isScreenChip) EmeraldOnline.copy(alpha = 0.14f) else HudSurfaceElevated)
                    .border(1.dp, if (isScreenChip) EmeraldOnline else HudSurfaceBorder, RoundedCornerShape(50))
                    .clickable {
                        if (prompt == "__OPEN_IMAGE_STUDIO__") {
                            onOpenImageStudio()
                        } else {
                            onSelectPrompt(prompt)
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isScreenChip) EmeraldOnline else TextSecondary
                )
            }
        }
    }
}

@Composable
private fun BottomCommandBar(
    inputText: String,
    onInputChange: (String) -> Unit,
    isListening: Boolean,
    onSend: () -> Unit,
    onMicClick: () -> Unit,
    onPickPhoto: () -> Unit,
    onTakePhoto: () -> Unit
) {
    val inputFocusRequester = remember { FocusRequester() }
    Surface(
        color = HudSurface.copy(alpha = 0.98f),
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onPickPhoto,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("pick_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhotoLibrary,
                        contentDescription = "Upload photo",
                        tint = ArcCyan
                    )
                }

                IconButton(
                    onClick = onTakePhoto,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("camera_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = "Take photo",
                        tint = StarkGold
                    )
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    placeholder = { Text("Message JARVIS...", color = TextMuted) },
                    singleLine = false,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        onSend()
                        runCatching { inputFocusRequester.requestFocus() }
                    }),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(inputFocusRequester)
                        .testTag("chat_text_input"),
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = HudSurfaceElevated,
                        unfocusedContainerColor = HudSurfaceElevated,
                        focusedBorderColor = ArcCyan,
                        unfocusedBorderColor = HudSurfaceBorder,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = ArcCyan,
                        focusedPlaceholderColor = TextMuted,
                        unfocusedPlaceholderColor = TextMuted
                    )
                )

                IconButton(
                    onClick = {
                        onSend()
                        runCatching { inputFocusRequester.requestFocus() }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(ArcCyan.copy(alpha = 0.2f))
                        .testTag("send_message_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        tint = ArcCyan
                    )
                }
            }

            Surface(
                onClick = onMicClick,
                shape = RoundedCornerShape(16.dp),
                color = if (isListening) StarkGold else ArcCyan,
                contentColor = ObsidianBlack,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("hey_jarvis_mic_button")
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = "Mic"
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isListening) "Listening... Tap to Stop" else "Hey Jarvis",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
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
