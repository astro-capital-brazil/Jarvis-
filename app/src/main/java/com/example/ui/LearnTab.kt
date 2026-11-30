package com.example.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PresentToAll
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ExamResultItem
import com.example.model.PendingImageAttachment
import com.example.model.QuizQuestion
import com.example.model.QuizState
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun LearnTab(
    quizState: QuizState,
    examResults: List<ExamResultItem> = emptyList(),
    pendingImage: PendingImageAttachment?,
    isScreenSharing: Boolean = false,
    onStartScreenShare: () -> Unit = {},
    onStopScreenShare: () -> Unit = {},
    onAskAboutScreen: (String) -> Unit = {},
    onUploadPdf: () -> Unit = {},
    onOpenMyPdfs: () -> Unit = {},
    onSnapHandwrittenNote: () -> Unit = {},
    onSelectCourse: (String, Boolean) -> Unit,
    onChangeQuestionCount: (Int) -> Unit = {},
    onGenerateAiMockExam: (String, Int) -> Unit = { _, _ -> },
    onSelectAnswer: (Int, Int) -> Unit,
    onSubmitQuiz: () -> Unit,
    onLaunchPhotoPicker: () -> Unit,
    onLaunchCamera: () -> Unit,
    onSolveAttachedQuestion: () -> Unit,
    onClearAttachedImage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val courses = listOf("MEE 201", "MEE 202", "MEE 203", "MTH", "PHY 202", "CHM", "BIO", "GST")

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Teacher Mode Banner
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.School, contentDescription = null, tint = StarkGold)
                    Text(
                        text = "JARVIS SMART TEACHER",
                        style = MaterialTheme.typography.titleMedium,
                        color = StarkGold,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "MAU Yola 200L Mechanical Engineering & Unlimited Study Mode: Thermodynamics, Fluid Mechanics, Strength of Materials, Engineering Maths & any field. No jokes, step-by-step derivations.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onUploadPdf,
                        border = BorderStroke(1.dp, ArcCyan),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Upload PDF", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                    }
                    OutlinedButton(
                        onClick = onOpenMyPdfs,
                        border = BorderStroke(1.dp, StarkGold),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = StarkGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("My PDFs", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                    }
                    OutlinedButton(
                        onClick = onSnapHandwrittenNote,
                        border = BorderStroke(1.dp, EmeraldOnline),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Snap Note", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                    }
                }
            }
        }

        // Screen Share Card in Learn Tab
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (isScreenSharing) EmeraldOnline.copy(alpha = 0.12f) else HudSurfaceElevated
            ),
            border = BorderStroke(1.dp, if (isScreenSharing) EmeraldOnline else ArcCyan.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isScreenSharing) Icons.Filled.StopScreenShare else Icons.Filled.PresentToAll,
                            contentDescription = "Screen Share",
                            tint = if (isScreenSharing) EmeraldOnline else ArcCyan
                        )
                        Column {
                            Text(
                                text = if (isScreenSharing) "SCREEN SHARE ACTIVE" else "LIVE SCREEN STUDY HELP",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isScreenSharing) EmeraldOnline else ArcCyan
                            )
                            Text(
                                text = if (isScreenSharing) {
                                    "Open any PDF, past question, or page — Jarvis can read and solve it live."
                                } else {
                                    "Share your screen so Jarvis reads PDFs, equations, diagrams, or websites."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
                Button(
                    onClick = { if (isScreenSharing) onStopScreenShare() else onStartScreenShare() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isScreenSharing) AlertCrimson else ArcCyan,
                        contentColor = if (isScreenSharing) Color.White else ObsidianBlack
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("learn_screen_share_button")
                ) {
                    Icon(
                        imageVector = if (isScreenSharing) Icons.Filled.StopScreenShare else Icons.Filled.PresentToAll,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isScreenSharing) "Stop Sharing Screen" else "Share My Screen With Jarvis",
                        fontWeight = FontWeight.Bold
                    )
                }
                if (isScreenSharing) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onAskAboutScreen("Solve this question on my screen step by step") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Solve Screen Q", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                        }
                        OutlinedButton(
                            onClick = { onAskAboutScreen("Explain what is on my screen step by step with examples") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Explain Step-by-Step", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                        }
                    }
                }
            }
        }

        // Course Selector
        Text("SELECT COURSE / TOPIC", style = MaterialTheme.typography.labelMedium, color = ArcCyan)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            courses.forEach { course ->
                val selected = quizState.courseCode.equals(course, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) ArcCyan.copy(alpha = 0.2f) else HudSurfaceElevated)
                        .border(1.dp, if (selected) ArcCyan else HudSurfaceBorder, RoundedCornerShape(10.dp))
                        .clickable { onSelectCourse(course, quizState.isExamMode) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = course,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) ArcCyan else TextSecondary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        // Mode switch: Practice vs Exam Mode
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onSelectCourse(quizState.courseCode, false) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (!quizState.isExamMode) ArcCyan else HudSurfaceElevated,
                    contentColor = if (!quizState.isExamMode) ObsidianBlack else TextSecondary
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.AutoStories, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Practice Quiz", style = MaterialTheme.typography.labelSmall)
            }

            Button(
                onClick = { onSelectCourse(quizState.courseCode, true) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (quizState.isExamMode) AlertCrimson else HudSurfaceElevated,
                    contentColor = if (quizState.isExamMode) Color.White else TextSecondary
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Exam Mode (CBT)", style = MaterialTheme.typography.labelSmall)
            }
        }

        // CBT Question Count (10 / 20 / 30) + AI Mock Exam Generator
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(10, 20, 30).forEach { count ->
                val isSelected = quizState.questionCountTarget == count
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) StarkGold.copy(alpha = 0.22f) else HudSurfaceElevated)
                        .border(1.dp, if (isSelected) StarkGold else HudSurfaceBorder, RoundedCornerShape(10.dp))
                        .clickable { onChangeQuestionCount(count) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "$count Qs",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) StarkGold else TextSecondary,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
            OutlinedButton(
                onClick = { onGenerateAiMockExam(quizState.courseCode, quizState.questionCountTarget) },
                border = BorderStroke(1.dp, ArcCyan),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).testTag("ai_mock_exam_button")
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("AI Mock Exam", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
            }
        }

        // Exam Study Plan Card
        if (quizState.studyPlanText.isNotBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = ArcCyan.copy(alpha = 0.1f)),
                border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("7-DAY STUDY PLAN • ${quizState.courseCode}", style = MaterialTheme.typography.labelSmall, color = ArcCyan, fontWeight = FontWeight.Bold)
                    Text(quizState.studyPlanText, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }

        // Timer indicator if in Exam Mode
        if (quizState.isExamMode) {
            val mins = quizState.timeRemainingSeconds / 60
            val secs = quizState.timeRemainingSeconds % 60
            Card(
                colors = CardDefaults.cardColors(containerColor = AlertCrimson.copy(alpha = 0.15f)),
                border = BorderStroke(1.dp, AlertCrimson),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Timer, contentDescription = null, tint = AlertCrimson)
                        Text("EXAM TIMER RUNNING", style = MaterialTheme.typography.labelMedium, color = AlertCrimson)
                    }
                    Text(
                        text = String.format("%02d:%02d", mins, secs),
                        style = MaterialTheme.typography.titleMedium,
                        color = AlertCrimson,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Past Question OCR / Solver Card
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.4f)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.HelpOutline, contentDescription = null, tint = ArcCyan)
                    Text("PAST QUESTION OCR SOLVER", style = MaterialTheme.typography.titleSmall, color = ArcCyan)
                }
                Text(
                    text = "Snap or upload a physics problem, circuit diagram, or calculus question. Jarvis will read with OCR and solve step-by-step.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                if (pendingImage != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(ArcCyan.copy(alpha = 0.1f))
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Attached: ${pendingImage.label}", style = MaterialTheme.typography.bodySmall, color = ArcCyan)
                        OutlinedButton(onClick = onClearAttachedImage) {
                            Text("Remove", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Button(
                        onClick = onSolveAttachedQuestion,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("solve_past_question_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = ObsidianBlack),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Solve Step-by-Step with JARVIS", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onLaunchPhotoPicker,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Gallery", style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = onLaunchCamera,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Camera", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // 5 Quiz Questions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${quizState.courseCode} • ${quizState.topic}",
                style = MaterialTheme.typography.titleSmall,
                color = StarkGold
            )
            if (quizState.isSubmitted) {
                val passedScore = quizState.questions.isNotEmpty() && quizState.score * 2 >= quizState.questions.size
                Text(
                    text = "Score: ${quizState.score}/${quizState.questions.size}",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (passedScore) EmeraldOnline else AlertCrimson,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        quizState.questions.forEachIndexed { qIdx, question ->
            QuizQuestionCard(
                index = qIdx + 1,
                question = question,
                selectedIndex = quizState.selectedAnswers[qIdx],
                isSubmitted = quizState.isSubmitted,
                onSelectOption = { optIdx -> onSelectAnswer(qIdx, optIdx) }
            )
        }

        if (!quizState.isSubmitted && quizState.questions.isNotEmpty()) {
            Button(
                onClick = onSubmitQuiz,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("submit_quiz_button"),
                colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = ObsidianBlack),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = if (quizState.isExamMode) "SUBMIT EXAM" else "SUBMIT & CHECK ANSWERS",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall
                )
            }
        } else if (quizState.isSubmitted) {
            Button(
                onClick = { onSelectCourse(quizState.courseCode, quizState.isExamMode) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("RETRY QUIZ", fontWeight = FontWeight.Bold)
            }
        }

        if (examResults.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
                border = BorderStroke(1.dp, HudSurfaceBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = StarkGold, modifier = Modifier.size(16.dp))
                        Text("RECENT CBT & QUIZ SCORES", style = MaterialTheme.typography.labelMedium, color = StarkGold)
                    }
                    examResults.take(5).forEach { res ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${res.courseCode} • ${res.topic}", style = MaterialTheme.typography.bodySmall, color = Color.White, fontWeight = FontWeight.SemiBold)
                                Text("${res.dateLabel} • ${if (res.isExamMode) "CBT Exam" else "Practice"}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                            Text(
                                text = "${res.score}/${res.totalQuestions} (${res.percent}%)",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (res.percent >= 50) EmeraldOnline else AlertCrimson,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(40.dp))
    }
}

@Composable
private fun QuizQuestionCard(
    index: Int,
    question: QuizQuestion,
    selectedIndex: Int?,
    isSubmitted: Boolean,
    onSelectOption: (Int) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(
            1.dp,
            if (isSubmitted) {
                if (selectedIndex == question.correctIndex) EmeraldOnline.copy(alpha = 0.5f)
                else AlertCrimson.copy(alpha = 0.5f)
            } else HudSurfaceBorder
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Question $index",
                style = MaterialTheme.typography.labelSmall,
                color = ArcCyan,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = question.question,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White
            )

            // Options
            question.options.forEachIndexed { optIdx, optionText ->
                val isSelected = selectedIndex == optIdx
                val isCorrect = optIdx == question.correctIndex

                val (bgColor, borderColor, textColor) = when {
                    isSubmitted && isCorrect -> Triple(EmeraldOnline.copy(alpha = 0.18f), EmeraldOnline, EmeraldOnline)
                    isSubmitted && isSelected && !isCorrect -> Triple(AlertCrimson.copy(alpha = 0.18f), AlertCrimson, AlertCrimson)
                    isSelected -> Triple(ArcCyan.copy(alpha = 0.15f), ArcCyan, ArcCyan)
                    else -> Triple(ObsidianBlack.copy(alpha = 0.4f), HudSurfaceBorder, TextSecondary)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(bgColor)
                        .border(1.dp, borderColor, RoundedCornerShape(8.dp))
                        .clickable(enabled = !isSubmitted) { onSelectOption(optIdx) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    val prefix = when (optIdx) {
                        0 -> "A. "
                        1 -> "B. "
                        2 -> "C. "
                        else -> "D. "
                    }
                    Text(
                        text = "$prefix$optionText",
                        style = MaterialTheme.typography.bodySmall,
                        color = textColor,
                        fontWeight = if (isSelected || (isSubmitted && isCorrect)) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }

            if (isSubmitted) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ArcCyan.copy(alpha = 0.1f)),
                    border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.3f)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Jarvis Explanation:",
                            style = MaterialTheme.typography.labelSmall,
                            color = StarkGold,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = question.explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}
