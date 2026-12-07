package com.example.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hardware.PermissionAuditEntry
import com.example.intelligence.AcademicAssignmentRecord
import com.example.intelligence.CommunicationThreadSummary
import com.example.intelligence.CompanionDeviceBridgeConfig
import com.example.intelligence.SavedLocationPlace
import com.example.intelligence.SavedPlaceCategory
import com.example.intelligence.CoreCognitiveAbility
import com.example.intelligence.DigitalTwinSnapshot
import com.example.intelligence.EmailDraftSpec
import com.example.intelligence.JarvisPerformanceEngine
import com.example.intelligence.MissionPriority
import com.example.intelligence.MissionRecord
import com.example.intelligence.PredictionInsight
import com.example.intelligence.ProactiveAlertItem
import com.example.model.CallButlerLog
import com.example.model.CreationItem
import com.example.model.EmergencyProfile
import com.example.model.ExpenseItem
import com.example.model.FavouriteMediaItem
import com.example.model.HealthSleepLog
import com.example.model.PdfVaultItem
import com.example.model.ScamAlertItem
import com.example.model.TaskItem
import com.example.model.TimelineEntry
import com.example.model.TimetableEntry
import com.example.viewmodel.JarvisMoneyParser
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DashboardSection(val label: String, val icon: ImageVector) {
    PDFS("My PDFs", Icons.Filled.PictureAsPdf),
    MISSIONS("Missions", Icons.Filled.Flag),
    TWIN("Twin", Icons.Filled.Memory),
    TIMELINE("Timeline", Icons.Filled.History),
    TIMETABLE("Timetable", Icons.Filled.CalendarMonth),
    REMINDERS("Reminders", Icons.Filled.Alarm),
    FAVOURITES("Favourites", Icons.Filled.Favorite),
    MONEY("Money", Icons.Filled.AccountBalanceWallet),
    STUDIO("Studio", Icons.Filled.Brush),
    GUARD("Guard & SOS", Icons.Filled.Shield),
    LABS("Labs & AI", Icons.Filled.AutoAwesome),
    COMMAND_CENTRE("Command", Icons.Filled.Tune)
}

@Composable
fun DashboardScreen(
    pdfs: List<PdfVaultItem>,
    timeline: List<TimelineEntry>,
    timetable: List<TimetableEntry>,
    tasks: List<TaskItem>,
    favourites: List<FavouriteMediaItem>,
    expenses: List<ExpenseItem> = emptyList(),
    monthlyBudgetNaira: Double = 45000.0,
    creations: List<CreationItem> = emptyList(),
    callButlerLogs: List<CallButlerLog> = emptyList(),
    sleepLogs: List<HealthSleepLog> = emptyList(),
    scamAlerts: List<ScamAlertItem> = emptyList(),
    emergencyProfile: EmergencyProfile = EmergencyProfile(),
    weatherSummary: String,
    initialSection: DashboardSection = DashboardSection.PDFS,
    onUploadPdf: () -> Unit,
    onSnapHandwrittenNote: () -> Unit,
    onAskPdf: (PdfVaultItem, String) -> Unit,
    onReadPdfAloud: (PdfVaultItem) -> Unit = {},
    onShareFile: (String, String, String?) -> Unit = { _, _, _ -> },
    onSetPdfReminder: (String, String) -> Unit,
    onUpdatePdfProgress: (String, Int) -> Unit,
    onDeletePdf: (String) -> Unit,
    onAiBuildTimetable: () -> Unit,
    onDeleteTimetable: (String) -> Unit,
    onToggleTask: (TaskItem) -> Unit,
    onDeleteFavourite: (String) -> Unit,
    onPlayFavourite: (String) -> Unit,
    onAddExpense: (String, Double, String) -> Unit = { _, _, _ -> },
    onDeleteExpense: (String) -> Unit = {},
    onUpdateBudget: (Double) -> Unit = {},
    onCreateSlides: (String) -> Unit = {},
    onCreatePoster: (String, String, String) -> Unit = { _, _, _ -> },
    isGeneratingImage: Boolean = false,
    onGenerateAiImage: (String) -> Unit = {},
    onRefineImage: (String, String) -> Unit = { _, _ -> },
    onCreateGraphicCard: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onDeleteCreation: (String) -> Unit = {},
    onLogSleep: (String, String, Double, String) -> Unit = { _, _, _, _ -> },
    onSaveEmergencyProfile: (EmergencyProfile) -> Unit = {},
    onTriggerSos: () -> Unit = {},
    onCancelSos: () -> Unit = {},
    commandCentreState: CommandCentreUiState = CommandCentreUiState(),
    commandCentreActions: CommandCentreActions = CommandCentreActions(),
    missions: List<MissionRecord> = emptyList(),
    academicAssignments: List<AcademicAssignmentRecord> = emptyList(),
    proactiveAlerts: List<ProactiveAlertItem> = emptyList(),
    predictions: List<PredictionInsight> = emptyList(),
    triagedThreads: List<CommunicationThreadSummary> = emptyList(),
    digitalTwin: DigitalTwinSnapshot? = null,
    companionBridge: CompanionDeviceBridgeConfig = CompanionDeviceBridgeConfig(),
    pairedBluetoothDevices: List<String> = emptyList(),
    onScheduleMission: (String, String, MissionPriority, List<String>) -> Unit = { _, _, _, _ -> },
    onPauseMission: (String) -> Unit = {},
    onResumeMission: (String) -> Unit = {},
    onCancelMission: (String) -> Unit = {},
    onCycleMissionPriority: (String) -> Unit = {},
    onRunMissionTick: () -> Unit = {},
    onRefreshInsights: () -> Unit = {},
    onDismissProactiveAlert: (String) -> Unit = {},
    onSolveAssignment: (AcademicAssignmentRecord) -> Unit = {},
    onLaunchEmailDraft: (EmailDraftSpec) -> Unit = {},
    onRefreshTwin: () -> Unit = {},
    onSaveCompanionWebhook: (String, String) -> Unit = { _, _ -> },
    onDispatchCompanionAction: (String, String) -> Unit = { _, _ -> },
    revokedPermissions: List<PermissionAuditEntry> = emptyList(),
    savedLocations: List<SavedLocationPlace> = emptyList(),
    onSaveLocation: (String, SavedPlaceCategory, String) -> Unit = { _, _, _ -> },
    onRemoveLocation: (String) -> Unit = {},
    onNavigateLocation: (String) -> Unit = {},
    onRotatePairingSecret: () -> Unit = {},
    pairingSecretPreview: String = "",
    onOpenPermissionsSettings: () -> Unit = {},
    advancedState: AdvancedIntelligenceUiState = AdvancedIntelligenceUiState(),
    advancedActions: AdvancedIntelligenceActions = AdvancedIntelligenceActions(),
    modifier: Modifier = Modifier
) {
    var activeSection by remember(initialSection) { mutableStateOf(initialSection) }
    var pdfSearchQuery by remember { mutableStateOf("") }
    var reminderDialogPdf by remember { mutableStateOf<PdfVaultItem?>(null) }
    var reminderTimeInput by remember { mutableStateOf("4:00 PM") }
    var customPageDialogPdf by remember { mutableStateOf<PdfVaultItem?>(null) }
    var customPagePrompt by remember { mutableStateOf("Explain page 1") }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // MAU Yola / Gombe Header Card
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ELIJAH LIMSON • MECH ENG 200L",
                            style = MaterialTheme.typography.titleSmall,
                            color = ArcCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "MAU, Yola (Modibbo Adama Univ) • Gombe",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Surface(
                        color = StarkGold.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.WbSunny, contentDescription = null, tint = StarkGold, modifier = Modifier.size(14.dp))
                            Text(
                                text = weatherSummary.substringBefore("•").trim(),
                                style = MaterialTheme.typography.labelSmall,
                                color = StarkGold
                            )
                        }
                    }
                }

                // Quick Primary Action Row: Upload PDF + Snap Handwritten Note
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onUploadPdf,
                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dashboard_upload_pdf_button")
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Upload PDF / File", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onSnapHandwrittenNote,
                        border = BorderStroke(1.dp, StarkGold),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dashboard_snap_note_button")
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = StarkGold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Snap Note -> PDF", style = MaterialTheme.typography.labelMedium, color = StarkGold)
                    }
                }
            }
        }

        // Section Filter Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DashboardSection.values().forEach { section ->
                val selected = activeSection == section
                val countBadge = when (section) {
                    DashboardSection.PDFS -> pdfs.size
                    DashboardSection.MISSIONS -> missions.count { !it.isTerminal() } + academicAssignments.count { !it.solved }
                    DashboardSection.TWIN -> digitalTwin?.realLimitations?.size ?: 0
                    DashboardSection.TIMELINE -> timeline.size
                    DashboardSection.TIMETABLE -> timetable.size
                    DashboardSection.REMINDERS -> tasks.count { !it.completed } + pdfs.count { it.reminderTimeMillis != null && !it.reminderFired }
                    DashboardSection.FAVOURITES -> favourites.size
                    DashboardSection.MONEY -> expenses.size
                    DashboardSection.STUDIO -> creations.size
                    DashboardSection.GUARD -> callButlerLogs.size + scamAlerts.size
                    DashboardSection.LABS -> advancedState.recordedClips.size + advancedState.opportunities.size + advancedState.futureWatches.size
                    DashboardSection.COMMAND_CENTRE -> commandCentreState.workflows.count { it.enabled } + commandCentreState.offlineQueue.size
                }
                Surface(
                    onClick = { activeSection = section },
                    color = if (selected) ArcCyan.copy(alpha = 0.2f) else HudSurface,
                    border = BorderStroke(1.dp, if (selected) ArcCyan else HudSurfaceBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("dash_section_${section.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = section.icon,
                            contentDescription = section.label,
                            tint = if (selected) ArcCyan else TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${section.label} ($countBadge)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) ArcCyan else TextSecondary
                        )
                    }
                }
            }
        }

        // Active Dashboard Section Content
        when (activeSection) {
            DashboardSection.MISSIONS -> {
                MissionsAndProactiveSection(
                    missions = missions,
                    academicAssignments = academicAssignments,
                    proactiveAlerts = proactiveAlerts,
                    predictions = predictions,
                    triagedThreads = triagedThreads,
                    onScheduleMission = onScheduleMission,
                    onPauseMission = onPauseMission,
                    onResumeMission = onResumeMission,
                    onCancelMission = onCancelMission,
                    onCycleMissionPriority = onCycleMissionPriority,
                    onRunMissionTick = onRunMissionTick,
                    onRefreshInsights = onRefreshInsights,
                    onDismissProactiveAlert = onDismissProactiveAlert,
                    onSolveAssignment = onSolveAssignment,
                    onLaunchEmailDraft = onLaunchEmailDraft
                )
            }

            DashboardSection.TWIN -> {
                DigitalTwinAndWorldSection(
                    twin = digitalTwin,
                    companionBridge = companionBridge,
                    pairedBluetoothDevices = pairedBluetoothDevices,
                    onRefreshTwin = onRefreshTwin,
                    onSaveCompanionWebhook = onSaveCompanionWebhook,
                    onDispatchCompanionAction = onDispatchCompanionAction,
                    revokedPermissions = revokedPermissions,
                    savedLocations = savedLocations,
                    onSaveLocation = onSaveLocation,
                    onRemoveLocation = onRemoveLocation,
                    onNavigateLocation = onNavigateLocation,
                    onRotatePairingSecret = onRotatePairingSecret,
                    pairingSecretPreview = pairingSecretPreview,
                    onOpenPermissionsSettings = onOpenPermissionsSettings
                )
            }

            DashboardSection.PDFS -> {
                OutlinedTextField(
                    value = pdfSearchQuery,
                    onValueChange = { pdfSearchQuery = it },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = ArcCyan) },
                    placeholder = { Text("Search My PDFs by title or subject...") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = hudTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pdf_search_input")
                )

                val filtered = pdfs.filter {
                    pdfSearchQuery.isBlank() ||
                        it.title.contains(pdfSearchQuery, ignoreCase = true) ||
                        it.subject.contains(pdfSearchQuery, ignoreCase = true)
                }

                if (filtered.isEmpty()) {
                    EmptyDashboardCard(
                        icon = Icons.Filled.PictureAsPdf,
                        title = "No PDFs Saved Yet",
                        subtitle = "Tap 'Upload PDF / File', 'Snap Note -> PDF', or ask Jarvis 'write assignment for me, make PDF'."
                    )
                } else {
                    filtered.forEach { pdf ->
                        PdfVaultCard(
                            pdf = pdf,
                            onSummarize = { onAskPdf(pdf, "Summarize this PDF clearly with key Mech Eng formulas & takeaways") },
                            onReadAloud = { onReadPdfAloud(pdf) },
                            onSharePdf = {
                                if (pdf.filePath.isNotBlank()) {
                                    onShareFile(pdf.filePath, "application/pdf", null)
                                }
                            },
                            onQuestions = { onAskPdf(pdf, "Set 5 practice study questions with step-by-step solutions from this PDF") },
                            onExamQs = { onAskPdf(pdf, "Make 5 strict exam questions from this PDF") },
                            onAskCustom = {
                                customPageDialogPdf = pdf
                                customPagePrompt = "Explain page 1"
                            },
                            onRemindLater = {
                                reminderDialogPdf = pdf
                                reminderTimeInput = pdf.reminderLabel ?: "4:00 PM"
                            },
                            onBumpProgress = {
                                val next = if (pdf.progressPercent >= 100) 25 else (pdf.progressPercent + 25).coerceAtMost(100)
                                onUpdatePdfProgress(pdf.id, next)
                            },
                            onDelete = { onDeletePdf(pdf.id) }
                        )
                    }
                }
            }

            DashboardSection.TIMELINE -> {
                if (timeline.isEmpty()) {
                    EmptyDashboardCard(
                        icon = Icons.Filled.History,
                        title = "Timeline History Empty",
                        subtitle = "Every topic studied, PDF read, quiz score, search, and call gets logged here with Date & Time."
                    )
                } else {
                    val grouped = timeline.groupBy { it.dateLabel }
                    grouped.forEach { (dateLabel, entries) ->
                        Text(
                            text = dateLabel.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = StarkGold,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        entries.forEach { entry ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
                                border = BorderStroke(1.dp, HudSurfaceBorder),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = entry.category.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ArcCyan,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = entry.timeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted
                                        )
                                    }
                                    Text(
                                        text = entry.topic,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = entry.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                    if (entry.passedNote.isNotBlank()) {
                                        Text(entry.passedNote, style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                                    }
                                    if (entry.struggleNote.isNotBlank()) {
                                        Text(entry.struggleNote, style = MaterialTheme.typography.labelSmall, color = StarkGold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            DashboardSection.TIMETABLE -> {
                Button(
                    onClick = onAiBuildTimetable,
                    colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = ObsidianBlack),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("ai_build_timetable_button")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("AI Create 200L Mech Eng Semester Timetable", fontWeight = FontWeight.Bold)
                }

                if (timetable.isEmpty()) {
                    EmptyDashboardCard(
                        icon = Icons.Filled.CalendarMonth,
                        title = "No Timetable Classes",
                        subtitle = "Tap above to auto-build your MAU Yola semester timetable or say 'create timetable for me'."
                    )
                } else {
                    timetable.forEach { entry ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
                            border = BorderStroke(1.dp, HudSurfaceBorder),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${entry.courseCode} • ${entry.dayOfWeek}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = ArcCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${entry.timeLabel} @ ${entry.venue} (${entry.lecturer})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteTimetable(entry.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete class", tint = TextMuted)
                                }
                            }
                        }
                    }
                }
            }

            DashboardSection.REMINDERS -> {
                val scheduledPdfs = pdfs.filter { it.reminderTimeMillis != null }
                if (scheduledPdfs.isNotEmpty()) {
                    Text("PDF STUDY REMINDERS", style = MaterialTheme.typography.labelMedium, color = StarkGold)
                    scheduledPdfs.forEach { pdf ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
                            border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pdf.title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                    Text(
                                        text = "Remind at ${pdf.reminderLabel ?: "Scheduled"} • ${if (pdf.reminderFired) "Completed" else "Pending"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (pdf.reminderFired) EmeraldOnline else StarkGold
                                    )
                                }
                                TextButton(onClick = { onAskPdf(pdf, "Let's study this PDF step by step") }) {
                                    Text("Study Now", color = ArcCyan)
                                }
                            }
                        }
                    }
                }

                Text("TASKS & TO-DO REMINDERS", style = MaterialTheme.typography.labelMedium, color = ArcCyan)
                if (tasks.isEmpty()) {
                    EmptyDashboardCard(
                        icon = Icons.Filled.Alarm,
                        title = "No Reminders or Tasks",
                        subtitle = "Say 'Jarvis remind me to buy bread' or 'Take this PDF and remind me at 4pm'."
                    )
                } else {
                    tasks.forEach { task ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
                            border = BorderStroke(1.dp, HudSurfaceBorder),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = task.completed,
                                    onCheckedChange = { onToggleTask(task) },
                                    colors = CheckboxDefaults.colors(checkedColor = EmeraldOnline, uncheckedColor = ArcCyan)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (task.completed) TextMuted else Color.White
                                    )
                                    Text(task.dueLabel, style = MaterialTheme.typography.labelSmall, color = StarkGold)
                                }
                            }
                        }
                    }
                }
            }

            DashboardSection.FAVOURITES -> {
                if (favourites.isEmpty()) {
                    EmptyDashboardCard(
                        icon = Icons.Filled.Favorite,
                        title = "No Favourite Songs Yet",
                        subtitle = "Play music and say 'Jarvis add this song to favourite' — it saves right here!"
                    )
                } else {
                    favourites.forEach { fav ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
                            border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPlayFavourite(fav.title) }
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Favorite, contentDescription = null, tint = StarkGold)
                                    Column {
                                        Text(fav.title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                        Text("${fav.artist} • ${fav.sourceApp}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                }
                                IconButton(
                                    onClick = { onDeleteFavourite(fav.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove favourite", tint = TextMuted)
                                }
                            }
                        }
                    }
                }
            }

            DashboardSection.MONEY -> {
                MoneyTrackerSection(
                    expenses = expenses,
                    monthlyBudgetNaira = monthlyBudgetNaira,
                    onAddExpense = onAddExpense,
                    onDeleteExpense = onDeleteExpense,
                    onUpdateBudget = onUpdateBudget
                )
            }

            DashboardSection.STUDIO -> {
                CreatorStudioSection(
                    creations = creations,
                    isGeneratingImage = isGeneratingImage,
                    onGenerateAiImage = onGenerateAiImage,
                    onRefineImage = onRefineImage,
                    onCreateGraphicCard = onCreateGraphicCard,
                    onCreateSlides = onCreateSlides,
                    onCreatePoster = onCreatePoster,
                    onShareFile = onShareFile,
                    onDeleteCreation = onDeleteCreation
                )
            }

            DashboardSection.GUARD -> {
                GuardAndSosSection(
                    emergencyProfile = emergencyProfile,
                    sleepLogs = sleepLogs,
                    callButlerLogs = callButlerLogs,
                    scamAlerts = scamAlerts,
                    sosCountdown = commandCentreState.sosCountdown,
                    onSaveEmergencyProfile = onSaveEmergencyProfile,
                    onTriggerSos = onTriggerSos,
                    onCancelSos = onCancelSos,
                    onLogSleep = onLogSleep
                )
            }

            DashboardSection.LABS -> {
                AdvancedIntelligenceWorkspace(
                    state = advancedState,
                    actions = advancedActions
                )
            }

            DashboardSection.COMMAND_CENTRE -> {
                CommandCentreSection(
                    state = commandCentreState,
                    actions = commandCentreActions
                )
            }
        }

        Spacer(modifier = Modifier.height(36.dp))
    }

    // Set PDF Reminder Dialog
    if (reminderDialogPdf != null) {
        val target = reminderDialogPdf!!
        AlertDialog(
            onDismissRequest = { reminderDialogPdf = null },
            containerColor = HudSurface,
            title = { Text("Remind Me Later", color = StarkGold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("PDF: ${target.title}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    OutlinedTextField(
                        value = reminderTimeInput,
                        onValueChange = { reminderTimeInput = it },
                        label = { Text("Time (e.g. 4:00 PM or in 2 hours)") },
                        singleLine = true,
                        colors = hudTextFieldColors()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSetPdfReminder(target.id, reminderTimeInput)
                        reminderDialogPdf = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack)
                ) {
                    Text("Set Reminder", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { reminderDialogPdf = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    // Custom Ask/Page PDF Dialog
    if (customPageDialogPdf != null) {
        val target = customPageDialogPdf!!
        AlertDialog(
            onDismissRequest = { customPageDialogPdf = null },
            containerColor = HudSurface,
            title = { Text("Ask About ${target.title}", color = ArcCyan) },
            text = {
                OutlinedTextField(
                    value = customPagePrompt,
                    onValueChange = { customPagePrompt = it },
                    label = { Text("e.g. Explain page 5 of this PDF") },
                    colors = hudTextFieldColors()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAskPdf(target, customPagePrompt)
                        customPageDialogPdf = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack)
                ) {
                    Text("Ask Jarvis", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { customPageDialogPdf = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun PdfVaultCard(
    pdf: PdfVaultItem,
    onSummarize: () -> Unit,
    onReadAloud: () -> Unit,
    onSharePdf: () -> Unit,
    onQuestions: () -> Unit,
    onExamQs: () -> Unit,
    onAskCustom: () -> Unit,
    onRemindLater: () -> Unit,
    onBumpProgress: () -> Unit,
    onDelete: () -> Unit
) {
    val dateStr = remember(pdf.createdAtMillis) {
        SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(pdf.createdAtMillis))
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, if (pdf.isHandwrittenNote) StarkGold.copy(alpha = 0.55f) else HudSurfaceBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pdf.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${pdf.subject} • ${pdf.pageCount} page(s) • $dateStr",
                        style = MaterialTheme.typography.labelSmall,
                        color = ArcCyan
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete PDF", tint = AlertCrimson.copy(alpha = 0.8f))
                }
            }

            if (pdf.summaryText.isNotBlank()) {
                Text(
                    text = pdf.summaryText.take(150),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            // Progress Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onBumpProgress),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LinearProgressIndicator(
                    progress = { (pdf.progressPercent / 100f).coerceIn(0f, 1f) },
                    color = EmeraldOnline,
                    trackColor = HudSurface,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${pdf.progressPercent}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldOnline,
                    fontWeight = FontWeight.Bold
                )
            }

            if (!pdf.reminderLabel.isNullOrBlank()) {
                Text(
                    text = "⏰ Study Reminder: ${pdf.reminderLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = StarkGold
                )
            }

            // Action Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmallActionChip("Summarize", ArcCyan, onSummarize)
                SmallActionChip("Read Aloud", EmeraldOnline, onReadAloud)
                if (pdf.filePath.isNotBlank()) {
                    SmallActionChip("Share PDF", StarkGold, onSharePdf)
                }
                SmallActionChip("Ask Page", StarkGold, onAskCustom)
                SmallActionChip("Set Questions", EmeraldOnline, onQuestions)
                SmallActionChip("Exam Qs", AlertCrimson, onExamQs)
                SmallActionChip("Remind Later", StarkGold, onRemindLater)
            }
        }
    }
}

@Composable
private fun SmallActionChip(label: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun EmptyDashboardCard(icon: ImageVector, title: String, subtitle: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(32.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

@Composable
private fun MoneyTrackerSection(
    expenses: List<ExpenseItem>,
    monthlyBudgetNaira: Double,
    onAddExpense: (String, Double, String) -> Unit,
    onDeleteExpense: (String) -> Unit,
    onUpdateBudget: (Double) -> Unit
) {
    val monthlySpent = remember(expenses) { JarvisMoneyParser.calculateMonthlySpent(expenses) }
    var expenseTitle by remember { mutableStateOf("") }
    var expenseAmount by remember { mutableStateOf("") }
    var expenseCategory by remember { mutableStateOf("Food") }
    var budgetInput by remember(monthlyBudgetNaira) { mutableStateOf(monthlyBudgetNaira.toInt().toString()) }

    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("NAIRA MONEY & OPAY TRACKER", style = MaterialTheme.typography.titleSmall, color = EmeraldOnline, fontWeight = FontWeight.Bold)
            Text(
                text = "Spent this cycle: ₦${monthlySpent.toInt()} / ₦${monthlyBudgetNaira.toInt()}",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )
            LinearProgressIndicator(
                progress = { (monthlySpent / monthlyBudgetNaira.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f) },
                color = if (monthlySpent > monthlyBudgetNaira) AlertCrimson else EmeraldOnline,
                trackColor = HudSurface,
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = budgetInput,
                    onValueChange = { budgetInput = it },
                    label = { Text("Monthly Budget (₦)") },
                    singleLine = true,
                    colors = hudTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = { budgetInput.toDoubleOrNull()?.let { onUpdateBudget(it) } },
                    border = BorderStroke(1.dp, StarkGold)
                ) {
                    Text("Set", color = StarkGold)
                }
            }
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("LOG EXPENSE (OR AUTO-CAPTURED FROM OPAY/BANK)", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
            OutlinedTextField(value = expenseTitle, onValueChange = { expenseTitle = it }, label = { Text("Item (e.g. Rice & Stew, Bolt to MAU)") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = expenseAmount, onValueChange = { expenseAmount = it }, label = { Text("Amount (₦)") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.weight(1f))
                OutlinedTextField(value = expenseCategory, onValueChange = { expenseCategory = it }, label = { Text("Category") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.weight(1f))
            }
            Button(
                onClick = {
                    val amt = expenseAmount.toDoubleOrNull()
                    if (expenseTitle.isNotBlank() && amt != null && amt > 0.0) {
                        onAddExpense(expenseTitle.trim(), amt, expenseCategory.ifBlank { "General" })
                        expenseTitle = ""
                        expenseAmount = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Add Expense", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (expenses.isEmpty()) {
        EmptyDashboardCard(Icons.Filled.AccountBalanceWallet, "No Expenses Logged Yet", "OPay/PalmPay debit alerts get logged automatically when Notification Access is enabled.")
    } else {
        expenses.forEach { exp ->
            Card(colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated), border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(exp.title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                        Text("${exp.category} • ${exp.dateLabel}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("₦${exp.amount.toInt()}", style = MaterialTheme.typography.titleSmall, color = StarkGold, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { onDeleteExpense(exp.id) }) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete expense", tint = AlertCrimson.copy(alpha = 0.8f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreatorStudioSection(
    creations: List<CreationItem>,
    isGeneratingImage: Boolean,
    onGenerateAiImage: (String) -> Unit,
    onRefineImage: (String, String) -> Unit,
    onCreateGraphicCard: (String, String, String, String) -> Unit,
    onCreateSlides: (String) -> Unit,
    onCreatePoster: (String, String, String) -> Unit,
    onShareFile: (String, String, String?) -> Unit,
    onDeleteCreation: (String) -> Unit
) {
    var aiImagePrompt by remember { mutableStateOf("") }
    var selectedCardType by remember { mutableStateOf("Greeting Card") }
    var cardTitle by remember { mutableStateOf("") }
    var cardSubtitle by remember { mutableStateOf("") }
    var cardBody by remember { mutableStateOf("") }
    var slideTopic by remember { mutableStateOf("") }
    var posterTitle by remember { mutableStateOf("") }
    var posterBody by remember { mutableStateOf("") }
    var refineDialogItem by remember { mutableStateOf<CreationItem?>(null) }
    var refineInstruction by remember { mutableStateOf("") }

    // 1. Gemini AI Image Generator & Refiner
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.7f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Image, contentDescription = null, tint = ArcCyan)
                Text("AI ART & IMAGE GENERATOR (GEMINI)", style = MaterialTheme.typography.titleSmall, color = ArcCyan, fontWeight = FontWeight.Bold)
            }
            Text(
                text = "Generate illustrations, engineering concepts, logos, or portraits — then refine any generated PNG below!",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            OutlinedTextField(
                value = aiImagePrompt,
                onValueChange = { aiImagePrompt = it },
                label = { Text("Describe the image (e.g. Futuristic Iron Man CAD workshop in Yola)") },
                colors = hudTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_ai_image_input")
            )
            if (isGeneratingImage) {
                LinearProgressIndicator(
                    color = StarkGold,
                    trackColor = HudSurface,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Button(
                onClick = {
                    val prompt = aiImagePrompt.trim()
                    if (prompt.isNotBlank()) {
                        onGenerateAiImage(prompt)
                        aiImagePrompt = ""
                    }
                },
                enabled = !isGeneratingImage && aiImagePrompt.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("studio_generate_ai_image_btn")
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isGeneratingImage) "Generating AI Image..." else "Generate AI Image", fontWeight = FontWeight.Bold)
            }
        }
    }

    // 2. Graphic Card & Blueprint Designer
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Style, contentDescription = null, tint = EmeraldOnline)
                Text("GRAPHIC CARD & BLUEPRINT DESIGNER", style = MaterialTheme.typography.titleSmall, color = EmeraldOnline, fontWeight = FontWeight.Bold)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Greeting Card", "Birthday Card", "Engineering Blueprint", "Study Flashcard", "Quote Card").forEach { tpl ->
                    val active = selectedCardType == tpl
                    SmallActionChip(
                        label = tpl,
                        color = if (active) EmeraldOnline else TextSecondary
                    ) { selectedCardType = tpl }
                }
            }
            OutlinedTextField(
                value = cardTitle,
                onValueChange = { cardTitle = it },
                label = { Text("Card Headline (e.g. Happy Birthday Bro! / Carnot Cycle)") },
                singleLine = true,
                colors = hudTextFieldColors(),
                modifier = Modifier.fillMaxWidth().testTag("studio_card_title_input")
            )
            OutlinedTextField(
                value = cardSubtitle,
                onValueChange = { cardSubtitle = it },
                label = { Text("Subtitle / Course / Tagline") },
                singleLine = true,
                colors = hudTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = cardBody,
                onValueChange = { cardBody = it },
                label = { Text("Card Body / Formula / Message") },
                colors = hudTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    onCreateGraphicCard(
                        selectedCardType,
                        cardTitle.ifBlank { selectedCardType },
                        cardSubtitle.ifBlank { "Elijah Limson • JARVIS Studio" },
                        cardBody.ifBlank { "Crafted cleanly in JARVIS Creator Studio." }
                    )
                    cardTitle = ""
                    cardSubtitle = ""
                    cardBody = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline, contentColor = ObsidianBlack),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("studio_design_card_btn")
            ) {
                Text("Design $selectedCardType PNG", fontWeight = FontWeight.Bold)
            }
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated), border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.55f)), shape = RoundedCornerShape(14.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("PRESENTATION SLIDES DECK GENERATOR", style = MaterialTheme.typography.titleSmall, color = ArcCyan, fontWeight = FontWeight.Bold)
            OutlinedTextField(value = slideTopic, onValueChange = { slideTopic = it }, label = { Text("Topic (e.g. Rankine Cycle Steam Turbine)") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    onCreateSlides(slideTopic.ifBlank { "Mechanical Engineering 200L Presentation" })
                    slideTopic = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                modifier = Modifier.fillMaxWidth().testTag("studio_generate_slides_btn")
            ) {
                Text("Generate Landscape Slides PDF", fontWeight = FontWeight.Bold)
            }
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated), border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.55f)), shape = RoundedCornerShape(14.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("POSTER / FLYER DESIGNER (1080x1350 PNG)", style = MaterialTheme.typography.titleSmall, color = StarkGold, fontWeight = FontWeight.Bold)
            OutlinedTextField(value = posterTitle, onValueChange = { posterTitle = it }, label = { Text("Headline (e.g. MAU NIMechE Tech Week)") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = posterBody, onValueChange = { posterBody = it }, label = { Text("Event Details / Venue / Date") }, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
            OutlinedButton(
                onClick = {
                    onCreatePoster(posterTitle.ifBlank { "MAU Engineering Event" }, "Modibbo Adama University, Yola", posterBody.ifBlank { "Designed with J.A.R.V.I.S." })
                    posterTitle = ""
                    posterBody = ""
                },
                border = BorderStroke(1.dp, StarkGold),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Render Poster PNG", color = StarkGold, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (creations.isEmpty()) {
        EmptyDashboardCard(Icons.Filled.Brush, "No Creations Yet", "Generate AI Art, Graphic Cards, Slides, or Posters above, then refine or share to WhatsApp/Xender.")
    } else {
        creations.forEach { item ->
            val isPng = item.type.contains("PNG", true) || item.contentOrPath.endsWith(".png", ignoreCase = true)
            val mime = if (isPng) "image/png" else "application/pdf"
            val previewBitmap = remember(item.contentOrPath, isPng) {
                if (!isPng) null
                else runCatching {
                    val f = java.io.File(item.contentOrPath)
                    if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
                }.getOrNull()
            }
            Card(colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated), border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                            Text(item.type, style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                        }
                        IconButton(onClick = { onDeleteCreation(item.id) }) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete creation", tint = AlertCrimson.copy(alpha = 0.8f))
                        }
                    }
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, ArcCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isPng) {
                            SmallActionChip("Refine AI", StarkGold) {
                                refineDialogItem = item
                                refineInstruction = ""
                            }
                        }
                        SmallActionChip("Share Any", ArcCyan) { onShareFile(item.contentOrPath, mime, null) }
                        SmallActionChip("WhatsApp", EmeraldOnline) { onShareFile(item.contentOrPath, mime, "com.whatsapp") }
                        SmallActionChip("Xender", StarkGold) { onShareFile(item.contentOrPath, mime, "cn.xender") }
                    }
                }
            }
        }
    }

    if (refineDialogItem != null) {
        val target = refineDialogItem!!
        AlertDialog(
            onDismissRequest = { refineDialogItem = null },
            containerColor = HudSurface,
            title = { Text("Refine Image with AI", color = StarkGold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Source: ${target.title}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    OutlinedTextField(
                        value = refineInstruction,
                        onValueChange = { refineInstruction = it },
                        label = { Text("What should Jarvis change? (e.g. Add golden sunset glow)") },
                        colors = hudTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val instr = refineInstruction.trim()
                        if (instr.isNotBlank()) {
                            onRefineImage(target.contentOrPath, instr)
                            refineDialogItem = null
                        }
                    },
                    enabled = refineInstruction.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack)
                ) {
                    Text("Refine Now", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { refineDialogItem = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun GuardAndSosSection(
    emergencyProfile: EmergencyProfile,
    sleepLogs: List<HealthSleepLog>,
    callButlerLogs: List<CallButlerLog>,
    scamAlerts: List<ScamAlertItem>,
    sosCountdown: com.example.intelligence.EmergencyCountdownState = com.example.intelligence.EmergencyCountdownState(),
    onSaveEmergencyProfile: (EmergencyProfile) -> Unit,
    onTriggerSos: () -> Unit,
    onCancelSos: () -> Unit = {},
    onLogSleep: (String, String, Double, String) -> Unit
) {
    var bloodGroup by remember(emergencyProfile) { mutableStateOf(emergencyProfile.bloodGroup) }
    var genotype by remember(emergencyProfile) { mutableStateOf(emergencyProfile.genotype) }
    var contacts by remember(emergencyProfile) { mutableStateOf(emergencyProfile.emergencyContacts) }
    var phone by remember(emergencyProfile) { mutableStateOf(emergencyProfile.emergencyPhone) }
    var medNotes by remember(emergencyProfile) { mutableStateOf(emergencyProfile.medicalNotes) }
    var sleepHours by remember { mutableStateOf("7.0") }

    // SOS & Medical ID Card
    Card(colors = CardDefaults.cardColors(containerColor = AlertCrimson.copy(alpha = 0.1f)), border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.7f)), shape = RoundedCornerShape(14.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("MEDICAL ID & EMERGENCY SOS", style = MaterialTheme.typography.titleSmall, color = AlertCrimson, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = bloodGroup, onValueChange = { bloodGroup = it }, label = { Text("Blood Group") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.weight(1f))
                OutlinedTextField(value = genotype, onValueChange = { genotype = it }, label = { Text("Genotype") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = contacts, onValueChange = { contacts = it }, label = { Text("Emergency Contacts") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("SOS Phone / WhatsApp (+234...)") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = medNotes, onValueChange = { medNotes = it }, label = { Text("Medical Notes / Allergies") }, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
            if (sosCountdown.isActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "SOS firing in ${sosCountdown.secondsRemaining}s...",
                        color = AlertCrimson,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = onCancelSos,
                        colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = ObsidianBlack),
                        modifier = Modifier.testTag("cancel_sos_button")
                    ) {
                        Text("CANCEL SOS", fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onSaveEmergencyProfile(EmergencyProfile(bloodGroup, genotype, contacts, phone, medNotes)) },
                    border = BorderStroke(1.dp, ArcCyan),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save Medical ID", color = ArcCyan)
                }
                Button(
                    onClick = onTriggerSos,
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson, contentColor = Color.White),
                    modifier = Modifier.weight(1f).testTag("trigger_sos_button")
                ) {
                    Text("TRIGGER SOS", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // Sleep & Health Log
    Card(colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated), border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(14.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("HEALTH & SLEEP LOGS (${sleepLogs.size})", style = MaterialTheme.typography.labelMedium, color = EmeraldOnline)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = sleepHours, onValueChange = { sleepHours = it }, label = { Text("Hours Slept") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.weight(1f))
                Button(
                    onClick = {
                        val h = sleepHours.toDoubleOrNull() ?: 7.0
                        onLogSleep("11:00 PM", "6:00 AM", h, if (h < 6.0) "Short rest — hydrate today" else "Good recovery")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline, contentColor = ObsidianBlack)
                ) {
                    Text("Log Sleep", fontWeight = FontWeight.Bold)
                }
            }
            sleepLogs.take(3).forEach { log ->
                Text("• ${log.dateLabel}: ${log.durationHours}h (${log.wellnessNote})", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
    }

    // Call Butler Logs
    Card(colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated), border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(14.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("CALL BUTLER CLASS SHIELD LOGS (${callButlerLogs.size})", style = MaterialTheme.typography.labelMedium, color = StarkGold)
            if (callButlerLogs.isEmpty()) {
                Text("No calls intercepted during class yet.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            } else {
                callButlerLogs.take(5).forEach { log ->
                    Text("• ${log.callerName} (Call #${log.callCount}) — ${log.actionTaken}", style = MaterialTheme.typography.bodySmall, color = Color.White)
                }
            }
        }
    }

    // Scam Guard Alerts
    Card(colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated), border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(14.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("SCAM & PHISHING GUARD (${scamAlerts.size})", style = MaterialTheme.typography.labelMedium, color = AlertCrimson)
            if (scamAlerts.isEmpty()) {
                Text("All clear — no suspicious OTP/phishing links detected in notifications.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            } else {
                scamAlerts.take(5).forEach { alert ->
                    Text("⚠ ${alert.sourceApp} (${alert.sender}): ${alert.reason}", style = MaterialTheme.typography.bodySmall, color = AlertCrimson)
                }
            }
        }
    }
}

@Composable
private fun MissionsAndProactiveSection(
    missions: List<MissionRecord>,
    academicAssignments: List<AcademicAssignmentRecord>,
    proactiveAlerts: List<ProactiveAlertItem>,
    predictions: List<PredictionInsight>,
    triagedThreads: List<CommunicationThreadSummary>,
    onScheduleMission: (String, String, MissionPriority, List<String>) -> Unit,
    onPauseMission: (String) -> Unit,
    onResumeMission: (String) -> Unit,
    onCancelMission: (String) -> Unit,
    onCycleMissionPriority: (String) -> Unit,
    onRunMissionTick: () -> Unit,
    onRefreshInsights: () -> Unit,
    onDismissProactiveAlert: (String) -> Unit,
    onSolveAssignment: (AcademicAssignmentRecord) -> Unit,
    onLaunchEmailDraft: (EmailDraftSpec) -> Unit
) {
    var mTitle by remember { mutableStateOf("") }
    var mGoal by remember { mutableStateOf("") }
    var mSteps by remember { mutableStateOf("") }
    var mPriority by remember { mutableStateOf(MissionPriority.HIGH) }
    var emailTo by remember { mutableStateOf("") }
    var emailSubject by remember { mutableStateOf("") }
    var emailBody by remember { mutableStateOf("") }
    var pendingEmailConfirm by remember { mutableStateOf<EmailDraftSpec?>(null) }

    // 1. Mission Control Scheduler Card
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("MISSION CONTROL (${missions.count { !it.isTerminal() }} ACTIVE)", style = MaterialTheme.typography.titleSmall, color = ArcCyan, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onRunMissionTick, border = BorderStroke(1.dp, EmeraldOnline), modifier = Modifier.testTag("mission_run_tick_btn")) {
                        Text("Step Next", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                    }
                    OutlinedButton(onClick = onRefreshInsights, border = BorderStroke(1.dp, StarkGold), modifier = Modifier.testTag("refresh_insights_btn")) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh insights", tint = StarkGold, modifier = Modifier.size(14.dp))
                    }
                }
            }
            OutlinedTextField(value = mTitle, onValueChange = { mTitle = it }, label = { Text("Mission Title (e.g. MEE 201 Exam Prep)") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth().testTag("mission_title_input"))
            OutlinedTextField(value = mGoal, onValueChange = { mGoal = it }, label = { Text("Goal / Outcome") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth().testTag("mission_goal_input"))
            OutlinedTextField(value = mSteps, onValueChange = { mSteps = it }, label = { Text("Ordered Steps (comma-separated, optional)") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MissionPriority.values().forEach { p ->
                    val sel = mPriority == p
                    Surface(
                        onClick = { mPriority = p },
                        color = if (sel) ArcCyan.copy(alpha = 0.22f) else HudSurface,
                        border = BorderStroke(1.dp, if (sel) ArcCyan else HudSurfaceBorder),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = p.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (sel) ArcCyan else TextSecondary,
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                        )
                    }
                }
            }
            Button(
                onClick = {
                    val steps = mSteps.split(",").map { it.trim() }.filter { it.isNotBlank() }
                    onScheduleMission(mTitle, mGoal, mPriority, steps)
                    mTitle = ""; mGoal = ""; mSteps = ""
                },
                enabled = mTitle.isNotBlank() || mGoal.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                modifier = Modifier.fillMaxWidth().testTag("mission_schedule_btn")
            ) {
                Text("Schedule Mission", fontWeight = FontWeight.Bold)
            }

            if (missions.isEmpty()) {
                Text("No missions scheduled yet. Add one above or say 'Schedule mission study MEE 201'.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            } else {
                missions.take(6).forEach { m ->
                    Surface(
                        color = HudSurface,
                        border = BorderStroke(1.dp, if (m.status == com.example.intelligence.MissionStatus.DELAYED) AlertCrimson else HudSurfaceBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("${m.title} [${m.priority.label}]", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text("${m.status.name} • ${m.progressPercent}%", style = MaterialTheme.typography.labelSmall, color = if (m.status == com.example.intelligence.MissionStatus.COMPLETED) EmeraldOnline else StarkGold)
                            }
                            LinearProgressIndicator(progress = { m.progressPercent / 100f }, modifier = Modifier.fillMaxWidth(), color = ArcCyan, trackColor = HudSurfaceElevated)
                            if (!m.stallDetectedReason.isNullOrBlank()) {
                                Text("Note: ${m.stallDetectedReason}", style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                            }
                            if (!m.isTerminal()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (m.status == com.example.intelligence.MissionStatus.PAUSED) {
                                        OutlinedButton(onClick = { onResumeMission(m.id) }, border = BorderStroke(1.dp, EmeraldOnline)) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = "Resume", tint = EmeraldOnline, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Resume", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                                        }
                                    } else {
                                        OutlinedButton(onClick = { onPauseMission(m.id) }, border = BorderStroke(1.dp, StarkGold)) {
                                            Icon(Icons.Filled.Pause, contentDescription = "Pause", tint = StarkGold, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Pause", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                                        }
                                    }
                                    OutlinedButton(onClick = { onCycleMissionPriority(m.id) }, border = BorderStroke(1.dp, ArcCyan)) {
                                        Text("Priority", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                                    }
                                    OutlinedButton(onClick = { onCancelMission(m.id) }, border = BorderStroke(1.dp, AlertCrimson)) {
                                        Text("Cancel", style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 2. Predictive Engine Insights (Evidence + Explicit Uncertainty Caveat)
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.TrendingUp, contentDescription = null, tint = StarkGold, modifier = Modifier.size(18.dp))
                Text("PREDICTIVE INTELLIGENCE (${predictions.size})", style = MaterialTheme.typography.titleSmall, color = StarkGold, fontWeight = FontWeight.Bold)
            }
            if (predictions.isEmpty()) {
                Text("No risk spikes forecast from current exams, expenses, sleep logs, or task backlog.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            } else {
                predictions.forEach { p ->
                    Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("${p.domain} (${p.likelihoodPercent}% est.)", style = MaterialTheme.typography.labelMedium, color = StarkGold, fontWeight = FontWeight.Bold)
                            Text(p.forecastHeadline, style = MaterialTheme.typography.bodySmall, color = Color.White)
                            Text("Evidence: ${p.evidence.joinToString("; ")}", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                            Text(p.uncertaintyCaveat, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Text("Preventive Action: ${p.recommendedPreventiveAction}", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                        }
                    }
                }
            }
        }
    }

    // 3. Proactive Academic Assignments & Personal Alerts
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("PROACTIVE ACADEMIC & PERSONAL RADAR", style = MaterialTheme.typography.titleSmall, color = EmeraldOnline, fontWeight = FontWeight.Bold)
            academicAssignments.take(4).forEach { hw ->
                Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${hw.courseCode} • Due: ${hw.deadlineLabel}", style = MaterialTheme.typography.labelMedium, color = ArcCyan, fontWeight = FontWeight.Bold)
                        Text(hw.verifiedSolutionNotes, style = MaterialTheme.typography.bodySmall, color = Color.White)
                        if (!hw.solved) {
                            OutlinedButton(onClick = { onSolveAssignment(hw) }, border = BorderStroke(1.dp, EmeraldOnline)) {
                                Text("Solve with JARVIS", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                            }
                        }
                    }
                }
            }
            proactiveAlerts.take(4).forEach { al ->
                Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(al.title, style = MaterialTheme.typography.labelMedium, color = StarkGold, fontWeight = FontWeight.Bold)
                            Text("${al.detail} • Action: ${al.suggestedAction}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        TextButton(onClick = { onDismissProactiveAlert(al.signature) }) {
                            Text("Dismiss", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            if (academicAssignments.isEmpty() && proactiveAlerts.isEmpty()) {
                Text("All clear — JARVIS automatically captures deadlines & assignments from notifications, screen share, and audio.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
    }

    // 4. Communication Triage & Confirmed Outbound Email Composer
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Email, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(16.dp))
                Text("COMMUNICATION TRIAGE (${triagedThreads.size})", style = MaterialTheme.typography.titleSmall, color = ArcCyan, fontWeight = FontWeight.Bold)
            }
            triagedThreads.take(3).forEach { t ->
                Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("[${t.category.label}] ${t.sender} (${t.appName}) • ${t.unansweredMinutes}m ago", style = MaterialTheme.typography.labelSmall, color = StarkGold, fontWeight = FontWeight.Bold)
                        Text(t.snippet, style = MaterialTheme.typography.bodySmall, color = Color.White)
                        Text("Suggested Reply: ${t.suggestedReply}", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                    }
                }
            }
            OutlinedTextField(value = emailTo, onValueChange = { emailTo = it }, label = { Text("Email Recipient (optional)") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = emailSubject, onValueChange = { emailSubject = it }, label = { Text("Email Subject") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = emailBody, onValueChange = { emailBody = it }, label = { Text("Draft Body") }, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    pendingEmailConfirm = EmailDraftSpec(
                        recipientEmail = emailTo,
                        subject = emailSubject.ifBlank { "Update from Boss" },
                        body = emailBody.ifBlank { "Hello, following up respectfully." }
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                modifier = Modifier.fillMaxWidth().testTag("prepare_email_draft_btn")
            ) {
                Text("Review & Confirm Email Draft", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (pendingEmailConfirm != null) {
        val draft = pendingEmailConfirm!!
        AlertDialog(
            onDismissRequest = { pendingEmailConfirm = null },
            containerColor = HudSurface,
            title = { Text("Confirm Email Composer Launch", color = StarkGold) },
            text = {
                Text("To: ${draft.recipientEmail.ifBlank { "(choose in app)" }}\nSubject: ${draft.subject}\n\n${draft.body}", color = Color.White, style = MaterialTheme.typography.bodySmall)
            },
            confirmButton = {
                Button(onClick = { onLaunchEmailDraft(draft); pendingEmailConfirm = null }, colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack)) {
                    Text("Open Mail App", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingEmailConfirm = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun DigitalTwinAndWorldSection(
    twin: DigitalTwinSnapshot?,
    companionBridge: CompanionDeviceBridgeConfig,
    pairedBluetoothDevices: List<String>,
    onRefreshTwin: () -> Unit,
    onSaveCompanionWebhook: (String, String) -> Unit,
    onDispatchCompanionAction: (String, String) -> Unit,
    revokedPermissions: List<PermissionAuditEntry> = emptyList(),
    savedLocations: List<SavedLocationPlace> = emptyList(),
    onSaveLocation: (String, SavedPlaceCategory, String) -> Unit = { _, _, _ -> },
    onRemoveLocation: (String) -> Unit = {},
    onNavigateLocation: (String) -> Unit = {},
    onRotatePairingSecret: () -> Unit = {},
    pairingSecretPreview: String = "",
    onOpenPermissionsSettings: () -> Unit = {}
) {
    var webhookUrl by remember(companionBridge.webhookUrl) { mutableStateOf(companionBridge.webhookUrl) }
    var deviceLabel by remember(companionBridge.deviceLabel) { mutableStateOf(companionBridge.deviceLabel) }
    var bridgeCommand by remember { mutableStateOf("open_study_notes") }
    var pendingBridgeDispatch by remember { mutableStateOf(false) }

    // 1. Revoked Permissions Alert Card (if any detected)
    if (revokedPermissions.isNotEmpty()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = AlertCrimson.copy(alpha = 0.15f)),
            border = BorderStroke(1.dp, AlertCrimson),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = AlertCrimson, modifier = Modifier.size(18.dp))
                    Text(
                        text = "REVOKED PERMISSIONS DETECTED (${revokedPermissions.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = AlertCrimson,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Android or user revoked previously granted permissions. Features like SMS dispatch, Call Butler, or Location will be limited.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
                revokedPermissions.forEach { entry ->
                    Text(
                        text = "• ${entry.label}: ${entry.capabilityImpact}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AlertCrimson
                    )
                }
                Button(
                    onClick = onOpenPermissionsSettings,
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson, contentColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fix_permissions_btn")
                ) {
                    Text("Re-grant in Device Settings", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // 2. Jarvis Live Digital Twin Card
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("JARVIS LIVE DIGITAL TWIN", style = MaterialTheme.typography.titleSmall, color = ArcCyan, fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = onRefreshTwin, border = BorderStroke(1.dp, ArcCyan), modifier = Modifier.testTag("twin_refresh_btn")) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh Twin", tint = ArcCyan, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Sync", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                }
            }

            if (twin == null) {
                Text("Tap Sync to capture live verified runtime readiness.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            } else {
                Text(
                    text = "Battery ${twin.deviceBatteryPercent}% • ${if (twin.isNetworkConnected) "Online" else "Offline"} • App: ${twin.activeForegroundApp} • ${twin.installedAppsCount} apps",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
                Text(
                    text = "Screen=${twin.screenPerception.state.name} (${twin.screenPerception.snapshotCount} frames) • Audio=${twin.audioPerceptionState.name} • Missions=${twin.activeMissions.size} • Autonomy=${twin.autonomyLevel.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ArcCyan
                )
                Text(
                    text = "6 Core Abilities: " + CoreCognitiveAbility.entries.joinToString(" | ") { "${it.label}:${twin.coreAbilitiesCoverage[it] ?: 0}" },
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldOnline
                )
                twin.permissionStatuses.forEach { p ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(p.name, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(p.status, style = MaterialTheme.typography.labelSmall, color = if (p.ok) EmeraldOnline else StarkGold, fontWeight = FontWeight.Bold)
                    }
                }
                Text("Turbo Performance & Circuits:", style = MaterialTheme.typography.labelMedium, color = StarkGold, fontWeight = FontWeight.Bold)
                Text(JarvisPerformanceEngine.getTurboDiagnosticsReport(), style = MaterialTheme.typography.labelSmall, color = TextSecondary)

                if (twin.realLimitations.isNotEmpty()) {
                    Text("Honest Active Limitations (${twin.realLimitations.size}):", style = MaterialTheme.typography.labelMedium, color = AlertCrimson, fontWeight = FontWeight.Bold)
                    twin.realLimitations.forEach { lim ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = AlertCrimson, modifier = Modifier.size(14.dp))
                            Text(lim, style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                        }
                    }
                }
            }
        }
    }

    // 3. Saved Locations & Proximity Navigation Card
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.LocationOn, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(16.dp))
                Text("SAVED LOCATIONS & NEARBY INTELLIGENCE", style = MaterialTheme.typography.titleSmall, color = ArcCyan, fontWeight = FontWeight.Bold)
            }

            if (savedLocations.isEmpty()) {
                Text(
                    text = "No saved locations. Add Home, Campus/Work, or custom places below for rapid navigation & ETA.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            } else {
                savedLocations.forEach { place ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(HudSurface)
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${place.label} [${place.category}]", style = MaterialTheme.typography.labelMedium, color = StarkGold)
                            Text(place.addressOrQuery, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { onNavigateLocation(place.addressOrQuery) },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("nav_location_${place.id}")
                            ) {
                                Icon(Icons.Filled.Navigation, contentDescription = "Navigate", tint = ArcCyan)
                            }
                            IconButton(
                                onClick = { onRemoveLocation(place.id) },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("delete_location_${place.id}")
                            ) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete", tint = TextMuted)
                            }
                        }
                    }
                }
            }

            var newLabel by remember { mutableStateOf("") }
            var newAddress by remember { mutableStateOf("") }
            var newCategory by remember { mutableStateOf(SavedPlaceCategory.CUSTOM) }

            OutlinedTextField(
                value = newLabel,
                onValueChange = { newLabel = it },
                label = { Text("Place Name (e.g. Campus Library, Dorm, Mom)") },
                singleLine = true,
                colors = hudTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("new_loc_label_input")
            )
            OutlinedTextField(
                value = newAddress,
                onValueChange = { newAddress = it },
                label = { Text("Address or Lat,Lng (e.g. Faculty of Engineering)") },
                singleLine = true,
                colors = hudTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("new_loc_address_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SavedPlaceCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = newCategory == cat,
                        onClick = { newCategory = cat },
                        label = { Text(cat.name, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("loc_cat_chip_${cat.name}")
                    )
                }
            }
            Button(
                onClick = {
                    if (newLabel.isNotBlank() && newAddress.isNotBlank()) {
                        onSaveLocation(newLabel, newCategory, newAddress)
                        newLabel = ""
                        newAddress = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_location_btn")
            ) {
                Text("Save Place", fontWeight = FontWeight.SemiBold)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onNavigateLocation("hospital") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("find_hospital_btn"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Filled.LocalHospital, contentDescription = null, modifier = Modifier.size(14.dp), tint = AlertCrimson)
                    Spacer(Modifier.width(4.dp))
                    Text("Find Hospital", style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                }
                OutlinedButton(
                    onClick = { onNavigateLocation("pharmacy") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("find_pharmacy_btn"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Filled.LocalPharmacy, contentDescription = null, modifier = Modifier.size(14.dp), tint = EmeraldOnline)
                    Spacer(Modifier.width(4.dp))
                    Text("Find Pharmacy", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                }
            }
        }
    }

    // 4. World Interaction: Bluetooth Devices + HMAC-SHA256 Signed Companion PC/IoT Bridge
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Bluetooth, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(16.dp))
                Text("WORLD BRIDGE & COMPANION ENDPOINT", style = MaterialTheme.typography.titleSmall, color = StarkGold, fontWeight = FontWeight.Bold)
            }
            Text(
                text = if (pairedBluetoothDevices.isEmpty()) "Paired Bluetooth: None visible (or Bluetooth Connect permission needed)." else "Paired Bluetooth: ${pairedBluetoothDevices.joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            // HMAC Pairing Secret Preview and Rotation
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(HudSurface)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("HMAC-SHA256 PAIRING SECRET", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                    Text(
                        text = if (pairingSecretPreview.isNotBlank()) pairingSecretPreview else "(Keystore hardware-backed)",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                }
                OutlinedButton(
                    onClick = onRotatePairingSecret,
                    modifier = Modifier.testTag("rotate_secret_btn"),
                    border = BorderStroke(1.dp, StarkGold)
                ) {
                    Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(12.dp), tint = StarkGold)
                    Spacer(Modifier.width(4.dp))
                    Text("Rotate", color = StarkGold, style = MaterialTheme.typography.labelSmall)
                }
            }

            OutlinedTextField(value = deviceLabel, onValueChange = { deviceLabel = it }, label = { Text("Target Label (e.g. Lab PC)") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = webhookUrl, onValueChange = { webhookUrl = it }, label = { Text("Companion PC / IoT Webhook URL (http(s)://...)") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth().testTag("companion_webhook_input"))
            OutlinedTextField(value = bridgeCommand, onValueChange = { bridgeCommand = it }, label = { Text("Action Command") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
            if (companionBridge.lastDispatchStatus.isNotBlank()) {
                Text("Last Bridge Status: ${companionBridge.lastDispatchStatus}", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onSaveCompanionWebhook(webhookUrl, deviceLabel) },
                    border = BorderStroke(1.dp, ArcCyan),
                    modifier = Modifier.weight(1f).testTag("save_companion_webhook_btn")
                ) {
                    Text("Save Endpoint", color = ArcCyan)
                }
                Button(
                    onClick = { pendingBridgeDispatch = true },
                    enabled = webhookUrl.startsWith("http"),
                    colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = ObsidianBlack),
                    modifier = Modifier.weight(1f).testTag("dispatch_companion_btn")
                ) {
                    Text("Send Action", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (pendingBridgeDispatch) {
        AlertDialog(
            onDismissRequest = { pendingBridgeDispatch = false },
            containerColor = HudSurface,
            title = { Text("Confirm Signed Companion Dispatch", color = StarkGold) },
            text = { Text("Send HMAC-SHA256 signed action \"$bridgeCommand\" to $deviceLabel ($webhookUrl)?", color = Color.White, style = MaterialTheme.typography.bodySmall) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingBridgeDispatch = false
                        onDispatchCompanionAction(bridgeCommand, "Triggered from Digital Twin")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = ObsidianBlack)
                ) {
                    Text("Confirm Send", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingBridgeDispatch = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}
