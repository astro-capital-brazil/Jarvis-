package com.example.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import java.util.Locale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.AssessmentType
import com.example.model.DifficultyLevel
import com.example.model.LearnAssessmentUiState
import com.example.model.LearnAttemptRecord
import com.example.model.LearnQuestionFeedback
import com.example.model.PdfVaultItem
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

@Composable
fun LearnAssessmentsScreen(
    state: LearnAssessmentUiState,
    allVaultPdfs: List<PdfVaultItem>,
    historyList: List<LearnAttemptRecord>,
    selectedHistory: LearnAttemptRecord?,
    onBack: () -> Unit,
    onUploadPdf: (Uri) -> Unit,
    onSearchPdfHint: (String) -> Unit,
    onSelectVaultPdf: (PdfVaultItem) -> Unit,
    onChangeTimeMinutes: (Int) -> Unit,
    onChangeQuestionCount: (Int) -> Unit,
    onChangeLevel: (DifficultyLevel) -> Unit,
    onStart: () -> Unit,
    onSelectObjective: (Int, Int) -> Unit,
    onUpdateTextAnswer: (Int, String) -> Unit,
    onSubmit: () -> Unit,
    onSelectHistoryItem: (LearnAttemptRecord?) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) onUploadPdf(uri)
    }

    var showSearchPdfDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(HudSurface)
                .border(BorderStroke(1.dp, HudSurfaceBorder))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("learn_assessment_back_btn")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Column(modifier = Modifier.padding(start = 4.dp)) {
                    Text(
                        text = state.type.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = state.selectedPdfLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = StarkGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Live Countdown Timer Badge
            if (state.isActive && !state.isSubmitted) {
                val mins = state.timeRemainingSeconds / 60
                val secs = state.timeRemainingSeconds % 60
                val isUrgent = state.timeRemainingSeconds <= 60
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isUrgent) AlertCrimson.copy(alpha = 0.25f) else HudSurfaceElevated)
                        .border(1.dp, if (isUrgent) AlertCrimson else ArcCyan, RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Timer,
                        contentDescription = null,
                        tint = if (isUrgent) AlertCrimson else ArcCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = String.format(Locale.US, "%02d:%02d", mins, secs),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isUrgent) AlertCrimson else Color.White
                    )
                }
            }
        }

        when {
            // 1. Graded Feedback Screen (Review after submission)
            state.isSubmitted -> {
                AssessmentFeedbackView(
                    state = state,
                    onRetake = onStart,
                    onDone = onBack
                )
            }

            // 2. Active Test / Exam / Quiz Running
            state.isActive -> {
                AssessmentActiveRunnerView(
                    state = state,
                    onSelectObjective = onSelectObjective,
                    onUpdateTextAnswer = onUpdateTextAnswer,
                    onSubmit = onSubmit
                )
            }

            // 3. Setup Screen before starting
            else -> {
                AssessmentSetupView(
                    state = state,
                    allVaultPdfs = allVaultPdfs,
                    onPickPdfClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                    onOpenSearchClick = { showSearchPdfDialog = true },
                    onSelectVaultPdf = onSelectVaultPdf,
                    onChangeTimeMinutes = onChangeTimeMinutes,
                    onChangeQuestionCount = onChangeQuestionCount,
                    onChangeLevel = onChangeLevel,
                    onStart = onStart
                )
            }
        }
    }

    if (showSearchPdfDialog) {
        var query by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { showSearchPdfDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = HudSurface),
                border = BorderStroke(1.dp, StarkGold),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(0.92f)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("FIND HANDOUT ON PHONE", style = MaterialTheme.typography.titleMedium, color = StarkGold, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("e.g. PHY 202, Fluid, MEE 201", color = TextMuted) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = StarkGold,
                            unfocusedBorderColor = HudSurfaceBorder,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(StarkGold)
                                .clickable {
                                    if (query.isNotBlank()) {
                                        showSearchPdfDialog = false
                                        onSearchPdfHint(query.trim())
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text("Find & Load", color = ObsidianBlack, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssessmentSetupView(
    state: LearnAssessmentUiState,
    allVaultPdfs: List<PdfVaultItem>,
    onPickPdfClick: () -> Unit,
    onOpenSearchClick: () -> Unit,
    onSelectVaultPdf: (PdfVaultItem) -> Unit,
    onChangeTimeMinutes: (Int) -> Unit,
    onChangeQuestionCount: (Int) -> Unit,
    onChangeLevel: (DifficultyLevel) -> Unit,
    onStart: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // PDF Card
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, if (state.selectedPdf != null) ArcCyan else HudSurfaceBorder),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("SOURCE PDF HANDOUT", style = MaterialTheme.typography.labelSmall, color = StarkGold, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.selectedPdf?.title ?: "No PDF selected",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = state.selectedPdf?.let { "${it.pageCount} pages • ${it.subject}" } ?: "Tap Upload or Search to load a course",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onPickPdfClick,
                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("learn_setup_upload_pdf_btn")
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Upload PDF", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                    }

                    OutlinedButton(
                        onClick = onOpenSearchClick,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, StarkGold),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("learn_setup_search_pdf_btn")
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = StarkGold, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Find on Phone", color = StarkGold, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                    }
                }

                if (state.statusNote != null) {
                    Text(
                        text = state.statusNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldOnline
                    )
                }
            }
        }

        // Time Selection
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("DURATION (MINUTES)", style = MaterialTheme.typography.labelSmall, color = StarkGold, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15, 30).forEach { mins ->
                    val isSelected = state.timeMinutes == mins
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) ArcCyan else HudSurfaceElevated)
                            .border(1.dp, if (isSelected) ArcCyan else HudSurfaceBorder, RoundedCornerShape(10.dp))
                            .clickable { onChangeTimeMinutes(mins) }
                            .padding(vertical = 12.dp)
                            .testTag("learn_time_${mins}m"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${mins}m",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) ObsidianBlack else Color.White
                        )
                    }
                }
            }
        }

        // Question Count Selection
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("QUESTION COUNT", style = MaterialTheme.typography.labelSmall, color = StarkGold, fontWeight = FontWeight.Bold)
            val counts = if (state.type == AssessmentType.TEST || state.type == AssessmentType.NORMAL_EXAM) {
                listOf(3, 4, 6, 8)
            } else {
                listOf(5, 10, 15, 20)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                counts.forEach { q ->
                    val isSelected = state.questionCount == q
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) StarkGold else HudSurfaceElevated)
                            .border(1.dp, if (isSelected) StarkGold else HudSurfaceBorder, RoundedCornerShape(10.dp))
                            .clickable { onChangeQuestionCount(q) }
                            .padding(vertical = 12.dp)
                            .testTag("learn_qcount_$q"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$q Qs",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) ObsidianBlack else Color.White
                        )
                    }
                }
            }
        }

        // Difficulty Level Selection (for Quiz & Exam)
        if (state.type != AssessmentType.TEST) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("DIFFICULTY LEVEL", style = MaterialTheme.typography.labelSmall, color = StarkGold, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DifficultyLevel.values().forEach { lvl ->
                        val isSelected = state.level == lvl
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) EmeraldOnline else HudSurfaceElevated)
                                .border(1.dp, if (isSelected) EmeraldOnline else HudSurfaceBorder, RoundedCornerShape(10.dp))
                                .clickable { onChangeLevel(lvl) }
                                .padding(vertical = 12.dp)
                                .testTag("learn_level_${lvl.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = lvl.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) ObsidianBlack else Color.White
                            )
                        }
                    }
                }
            }
        }

        // Strict Marking Notice for Test & Normal Exam
        if (state.type == AssessmentType.TEST || state.type == AssessmentType.NORMAL_EXAM) {
            Card(
                colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
                border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("⚖️ STRICT MARKING NOTICE", color = AlertCrimson, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                    Text(
                        text = "Theory answers are marked strictly: NO half marks. Awarded 1 ONLY if comprehensive with all required points. Half-correct or vague answers earn 0.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // START BUTTON
        Button(
            onClick = onStart,
            enabled = !state.isGenerating,
            colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("learn_start_assessment_btn")
        ) {
            if (state.isGenerating) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = ObsidianBlack, strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Text("Preparing Questions...", fontWeight = FontWeight.Bold)
            } else {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("START ${state.type.label.uppercase()}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun AssessmentActiveRunnerView(
    state: LearnAssessmentUiState,
    onSelectObjective: (Int, Int) -> Unit,
    onUpdateTextAnswer: (Int, String) -> Unit,
    onSubmit: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            itemsIndexed(state.questions) { index, q ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
                    border = BorderStroke(1.dp, HudSurfaceBorder),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("learn_question_card_$index")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "QUESTION ${index + 1} OF ${state.questions.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StarkGold,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = q.pageCitation,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }

                        Text(
                            text = q.prompt,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )

                        // Objective Multiple Choice (Quiz & CBT)
                        if (q.options.isNotEmpty()) {
                            val selectedOpt = state.objectiveSelections[index]
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                q.options.forEachIndexed { optIdx, optText ->
                                    val isSelected = selectedOpt == optIdx
                                    val optLetter = ('A' + optIdx).toString()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isSelected) ArcCyan.copy(alpha = 0.20f) else HudSurface)
                                            .border(1.dp, if (isSelected) ArcCyan else HudSurfaceBorder, RoundedCornerShape(12.dp))
                                            .clickable { onSelectObjective(index, optIdx) }
                                            .padding(12.dp)
                                            .testTag("learn_opt_${index}_$optIdx"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(if (isSelected) ArcCyan else HudSurfaceBorder),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = optLetter,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) ObsidianBlack else Color.White
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(text = optText, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        } else {
                            // Subjective (Fill in blank) or Theory Multiline
                            val currentAns = state.textAnswers[index].orEmpty()
                            val isSingleLine = state.type == AssessmentType.SUBJECTIVE_EXAM
                            OutlinedTextField(
                                value = currentAns,
                                onValueChange = { onUpdateTextAnswer(index, it) },
                                placeholder = {
                                    Text(
                                        text = if (isSingleLine) "Type missing term..." else "Type detailed explanation, state laws, formulas & units...",
                                        color = TextMuted
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("learn_text_ans_$index"),
                                minLines = if (isSingleLine) 1 else 4,
                                maxLines = if (isSingleLine) 2 else 8,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ArcCyan,
                                    unfocusedBorderColor = HudSurfaceBorder,
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedContainerColor = HudSurface,
                                    unfocusedContainerColor = HudSurface
                                )
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // SUBMIT BUTTON
        Button(
            onClick = onSubmit,
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline, contentColor = ObsidianBlack),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("learn_submit_assessment_btn")
        ) {
            Text("SUBMIT FOR MARKING", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun AssessmentFeedbackView(
    state: LearnAssessmentUiState,
    onRetake: () -> Unit,
    onDone: () -> Unit
) {
    val total = state.totalMarks.coerceAtLeast(1)
    val score = state.score
    val pct = (score * 100) / total
    val passed = pct >= 50

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Result Summary Header
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, if (passed) EmeraldOnline else AlertCrimson),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("learn_score_card")
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = if (passed) "EXCELLENT WORK" else "NEEDS REVIEW",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (passed) EmeraldOnline else AlertCrimson,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Score: $score / $total ($pct%)",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = state.selectedPdfLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(if (passed) EmeraldOnline.copy(alpha = 0.2f) else AlertCrimson.copy(alpha = 0.2f))
                        .border(2.dp, if (passed) EmeraldOnline else AlertCrimson, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$pct%",
                        fontWeight = FontWeight.Bold,
                        color = if (passed) EmeraldOnline else AlertCrimson,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
        }

        if (!state.statusNote.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
                border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("learn_coach_summary_card")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = StarkGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "JARVIS COACH TAKEAWAY",
                            style = MaterialTheme.typography.labelSmall,
                            color = StarkGold,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = state.statusNote.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text("DETAILED FEEDBACK & CITATIONS", style = MaterialTheme.typography.labelSmall, color = StarkGold, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(state.feedbacks) { fb ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
                    border = BorderStroke(1.dp, if (fb.isCorrect) EmeraldOnline.copy(alpha = 0.5f) else AlertCrimson.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Q${fb.questionIndex}: ${if (fb.isCorrect) "✓ Correct (1 Mark)" else "✗ 0 Marks"}",
                                color = if (fb.isCorrect) EmeraldOnline else AlertCrimson,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                text = fb.pageCitation,
                                color = StarkGold,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }

                        Text(text = fb.prompt, color = Color.White, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)

                        Text(
                            text = "Your Answer: ${fb.userAnswer}",
                            color = if (fb.isCorrect) EmeraldOnline else AlertCrimson,
                            style = MaterialTheme.typography.bodySmall
                        )

                        if (!fb.isCorrect) {
                            Text(
                                text = "Model Solution: ${fb.correctAnswer}",
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (fb.mistakeNote.isNotBlank()) {
                                Text(
                                    text = "Mistake: ${fb.mistakeNote}",
                                    color = AlertCrimson,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            if (fb.nextTimeTip.isNotBlank()) {
                                Text(
                                    text = "Next Time Tip: ${fb.nextTimeTip}",
                                    color = StarkGold,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        } else {
                            Text(
                                text = "Explanation: ${fb.explanation}",
                                color = TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onRetake,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ArcCyan),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Text("Retake", color = ArcCyan, fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = onDone,
                colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Text("Done", fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Exam Menu Subscreen showing exactly 4 clean full-width buttons:
 * 1. CBT Exam
 * 2. Subjective Exam
 * 3. Normal Exam
 * 4. History
 */
@Composable
fun LearnExamSubmenu(
    onSelectCbt: () -> Unit,
    onSelectSubjective: () -> Unit,
    onSelectNormal: () -> Unit,
    onSelectHistory: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(
                text = "EXAM SUITE",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = StarkGold
            )
        }

        Text(
            text = "Select exam type. Strict marking and timed auto-submission active.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(4.dp))

        // 1. CBT Exam
        ExamSubmenuButton(
            title = "CBT Exam",
            subtitle = "Objective Questions + Exact PDF Citations",
            color = ArcCyan,
            tag = "learn_exam_cbt",
            onClick = onSelectCbt
        )

        // 2. Subjective Exam
        ExamSubmenuButton(
            title = "Subjective Exam",
            subtitle = "Fill-in-the-blank (____ is the...) + PDF Citations",
            color = StarkGold,
            tag = "learn_exam_subjective",
            onClick = onSelectSubjective
        )

        // 3. Normal Exam
        ExamSubmenuButton(
            title = "Normal Exam",
            subtitle = "Harder University Theory + Strict 0-Half-Marks + Timer",
            color = EmeraldOnline,
            tag = "learn_exam_normal",
            onClick = onSelectNormal
        )

        // 4. History
        ExamSubmenuButton(
            title = "History",
            subtitle = "Unlimited Past Tests, Quizzes & Exams with Full Review",
            color = Color.White,
            tag = "learn_exam_history",
            onClick = onSelectHistory
        )
    }
}

@Composable
private fun ExamSubmenuButton(
    title: String,
    subtitle: String,
    color: Color,
    tag: String,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, color.copy(alpha = 0.7f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}

/**
 * Full History Screen: Displays all past attempts (Quizzes, Tests, Exams)
 * Clickable to open complete feedback and citations.
 */
@Composable
fun LearnHistoryScreen(
    historyList: List<LearnAttemptRecord>,
    selectedRecord: LearnAttemptRecord?,
    onSelectRecord: (LearnAttemptRecord?) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        if (selectedRecord != null) onSelectRecord(null)
        else onBack()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(
                text = "ASSESSMENT HISTORY",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = ArcCyan
            )
        }

        Text(
            text = "Tap any attempt to review question-by-question solutions and citations.",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (historyList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text("No assessment history recorded yet.", color = TextSecondary)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(historyList, key = { it.id }) { item ->
                    val passed = item.percent >= 50
                    Card(
                        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
                        border = BorderStroke(1.dp, if (passed) EmeraldOnline.copy(alpha = 0.5f) else AlertCrimson.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectRecord(item) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${item.type.label} • ${item.pdfTitle}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.dateLabel} • ${item.score}/${item.totalMarks} Marks • ${item.difficulty.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (passed) EmeraldOnline.copy(alpha = 0.2f) else AlertCrimson.copy(alpha = 0.2f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "${item.percent}%",
                                    color = if (passed) EmeraldOnline else AlertCrimson,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Modal to review selected historical record in full
    if (selectedRecord != null) {
        Dialog(onDismissRequest = { onSelectRecord(null) }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = HudSurface),
                border = BorderStroke(1.dp, ArcCyan),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth(0.96f)
                    .fillMaxHeight(0.85f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${selectedRecord.type.label} Review",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "${selectedRecord.pdfTitle} • ${selectedRecord.score}/${selectedRecord.totalMarks} (${selectedRecord.percent}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = StarkGold
                            )
                        }
                        IconButton(onClick = { onSelectRecord(null) }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextSecondary)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Divider(color = HudSurfaceBorder)
                    Spacer(modifier = Modifier.height(8.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(selectedRecord.feedbacks) { fb ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
                                border = BorderStroke(1.dp, if (fb.isCorrect) EmeraldOnline.copy(alpha = 0.4f) else AlertCrimson.copy(alpha = 0.4f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Q${fb.questionIndex}: ${if (fb.isCorrect) "✓ Earned 1 Mark" else "✗ 0 Marks"}",
                                            color = if (fb.isCorrect) EmeraldOnline else AlertCrimson,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                        Text(text = fb.pageCitation, color = StarkGold, style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(text = fb.prompt, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                                    Text(text = "Your Answer: ${fb.userAnswer}", color = if (fb.isCorrect) EmeraldOnline else AlertCrimson, style = MaterialTheme.typography.bodySmall)
                                    if (!fb.isCorrect) {
                                        Text(text = "Model Solution: ${fb.correctAnswer}", color = Color.White, style = MaterialTheme.typography.bodySmall)
                                        if (fb.mistakeNote.isNotBlank()) Text(text = "Mistake: ${fb.mistakeNote}", color = AlertCrimson, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
