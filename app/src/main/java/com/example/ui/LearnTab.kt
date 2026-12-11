package com.example.ui

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.navigationBarsPadding
import com.example.data.StudyBrainProvider
import com.example.data.SupabaseAiClient
import com.example.model.DifficultyLevel
import com.example.model.LearnAssessmentUiState
import com.example.model.LearnAttemptRecord
import com.example.model.LearnRoute
import com.example.model.PdfVaultItem
import com.example.model.PendingImageAttachment
import com.example.model.StudyMessage
import com.example.model.StudyPersona
import com.example.model.StudySession
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextSecondary

@Composable
fun LearnTab(
    learnRoute: LearnRoute,
    activeStudySession: StudySession?,
    allStudySessions: List<StudySession>,
    isStudyThinking: Boolean,
    studyStreamingReply: String?,
    studyOrchestratorStatus: String? = null,
    pendingStudyImage: PendingImageAttachment? = null,
    replyingToStudyMessage: StudyMessage? = null,
    isVoiceListening: Boolean = false,
    partialTranscript: String = "",
    assessmentState: LearnAssessmentUiState,
    allVaultPdfs: List<PdfVaultItem>,
    learnHistory: List<LearnAttemptRecord>,
    selectedHistoryRecord: LearnAttemptRecord?,
    onOpenRoute: (LearnRoute) -> Unit,
    onNavigateBack: () -> Unit,
    onNewStudyChat: () -> Unit,
    onSelectStudySession: (String) -> Unit,
    onSwitchStudyPersona: (StudyPersona) -> Unit,
    onSendStudyMessage: (String) -> Unit,
    onUploadStudyPdf: (Uri) -> Unit,
    onUploadStudyImage: (Uri) -> Unit,
    onUploadStudyFiles: (Uri) -> Unit = {},
    onClearPendingStudyImage: () -> Unit = {},
    onReplyStudyMessage: (StudyMessage) -> Unit = {},
    onClearStudyReply: () -> Unit = {},
    onSpeakStudyText: (String) -> Unit = {},
    onSaveStudyNote: (String) -> Unit = {},
    onSearchStudyPdfHint: (String) -> Unit,
    onVoiceMicClick: () -> Unit,
    onUploadAssessmentPdf: (Uri) -> Unit,
    onSearchAssessmentPdfHint: (String) -> Unit,
    onSelectVaultPdfForAssessment: (PdfVaultItem) -> Unit,
    onChangeAssessmentTimeMinutes: (Int) -> Unit,
    onChangeAssessmentQuestionCount: (Int) -> Unit,
    onChangeAssessmentLevel: (DifficultyLevel) -> Unit,
    onStartAssessment: () -> Unit,
    onSelectObjectiveAnswer: (Int, Int) -> Unit,
    onUpdateTextAnswer: (Int, String) -> Unit,
    onSubmitAssessment: () -> Unit,
    onSelectHistoryItem: (LearnAttemptRecord?) -> Unit,
    onExitLearn: () -> Unit = {},
    activeStudyBrainLabel: String = "Supabase (Groq/OpenRouter/OpenAI)",
    selectedStudyProvider: StudyBrainProvider = StudyBrainProvider.AUTO,
    onSelectStudyProvider: (StudyBrainProvider) -> Unit = {},
    studyEdgeFunctionSlug: String = SupabaseAiClient.DEFAULT_EDGE_FUNCTION,
    onUpdateStudyEdgeSlug: (String) -> Unit = {},
    studyDraftText: String = "",
    onUpdateStudyDraft: (String) -> Unit = {},
    onEditStudyMessage: (String, String) -> Unit = { _, _ -> },
    onGenerateStudyImage: (String) -> Unit = {},
    onRefineStudyImage: (String, String?) -> Unit = { _, _ -> },
    onSaveStudyImageToGallery: (String) -> Unit = {},
    onShareStudyFile: (String, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    when (learnRoute) {
        LearnRoute.HOME -> {
            LearnHomeView(
                onOpenStudy = { onOpenRoute(LearnRoute.STUDY) },
                onOpenQuiz = { onOpenRoute(LearnRoute.QUIZ) },
                onOpenExam = { onOpenRoute(LearnRoute.EXAM_MENU) },
                onOpenTest = { onOpenRoute(LearnRoute.TEST) },
                onExitLearn = onExitLearn,
                modifier = modifier.navigationBarsPadding()
            )
        }

        LearnRoute.STUDY -> {
            LearnStudyScreen(
                session = activeStudySession,
                allSessions = allStudySessions,
                isThinking = isStudyThinking,
                streamingReply = studyStreamingReply,
                orchestratorStatusText = studyOrchestratorStatus,
                pendingStudyImage = pendingStudyImage,
                replyTarget = replyingToStudyMessage,
                isVoiceListening = isVoiceListening,
                partialTranscript = partialTranscript,
                onBack = onNavigateBack,
                onNewChat = onNewStudyChat,
                onSelectSession = onSelectStudySession,
                onSwitchPersona = onSwitchStudyPersona,
                onSendMessage = onSendStudyMessage,
                onUploadPdf = onUploadStudyPdf,
                onUploadImage = onUploadStudyImage,
                onUploadFiles = onUploadStudyFiles,
                onClearPendingImage = onClearPendingStudyImage,
                onReplyMessage = onReplyStudyMessage,
                onClearReply = onClearStudyReply,
                onSpeakText = onSpeakStudyText,
                onSaveNote = onSaveStudyNote,
                onSearchPdfHint = onSearchStudyPdfHint,
                onVoiceMicClick = onVoiceMicClick,
                activeBrainLabel = activeStudyBrainLabel,
                selectedProvider = selectedStudyProvider,
                onSelectProvider = onSelectStudyProvider,
                edgeFunctionSlug = studyEdgeFunctionSlug,
                onUpdateEdgeSlug = onUpdateStudyEdgeSlug,
                draftText = studyDraftText,
                onDraftChange = onUpdateStudyDraft,
                onEditMessage = onEditStudyMessage,
                onGenerateImage = onGenerateStudyImage,
                onRefineImage = onRefineStudyImage,
                onSaveImageToGallery = onSaveStudyImageToGallery,
                onShareFile = onShareStudyFile,
                modifier = modifier
            )
        }

        LearnRoute.QUIZ, LearnRoute.TEST, LearnRoute.CBT_EXAM, LearnRoute.SUBJECTIVE_EXAM, LearnRoute.NORMAL_EXAM -> {
            LearnAssessmentsScreen(
                state = assessmentState,
                allVaultPdfs = allVaultPdfs,
                historyList = learnHistory,
                selectedHistory = selectedHistoryRecord,
                onBack = onNavigateBack,
                onUploadPdf = onUploadAssessmentPdf,
                onSearchPdfHint = onSearchAssessmentPdfHint,
                onSelectVaultPdf = onSelectVaultPdfForAssessment,
                onChangeTimeMinutes = onChangeAssessmentTimeMinutes,
                onChangeQuestionCount = onChangeAssessmentQuestionCount,
                onChangeLevel = onChangeAssessmentLevel,
                onStart = onStartAssessment,
                onSelectObjective = onSelectObjectiveAnswer,
                onUpdateTextAnswer = onUpdateTextAnswer,
                onSubmit = onSubmitAssessment,
                onSelectHistoryItem = onSelectHistoryItem,
                modifier = modifier.navigationBarsPadding()
            )
        }

        LearnRoute.EXAM_MENU -> {
            LearnExamSubmenu(
                onSelectCbt = { onOpenRoute(LearnRoute.CBT_EXAM) },
                onSelectSubjective = { onOpenRoute(LearnRoute.SUBJECTIVE_EXAM) },
                onSelectNormal = { onOpenRoute(LearnRoute.NORMAL_EXAM) },
                onSelectHistory = { onOpenRoute(LearnRoute.HISTORY) },
                onBack = onNavigateBack,
                modifier = modifier.navigationBarsPadding()
            )
        }

        LearnRoute.HISTORY -> {
            LearnHistoryScreen(
                historyList = learnHistory,
                selectedRecord = selectedHistoryRecord,
                onSelectRecord = onSelectHistoryItem,
                onBack = onNavigateBack,
                modifier = modifier.navigationBarsPadding()
            )
        }
    }
}

/**
 * LEARN HOME - EXACTLY 4 LARGE CLEAN FULL-WIDTH BUTTONS:
 * 1. Study
 * 2. Quiz
 * 3. Exam
 * 4. Test
 * 16dp spacing, full-width, zero jamming or cut-off text on 360dp width screen.
 */
@Composable
private fun LearnHomeView(
    onOpenStudy: () -> Unit,
    onOpenQuiz: () -> Unit,
    onOpenExam: () -> Unit,
    onOpenTest: () -> Unit,
    onExitLearn: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onExitLearn,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("learn_exit_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Jarvis",
                        tint = ArcCyan
                    )
                }
                Text(
                    text = "LEARN",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = StarkGold
                )
            }
            Text(
                text = "Adaptive Tutor",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }

        // 1. Study Button
        LearnHomeMajorButton(
            title = "Study",
            subtitle = "ChatGPT-Style Interactive Tutor • Handouts, Photos & J 1.0 / 2.1",
            icon = Icons.Filled.School,
            accentColor = ArcCyan,
            testTag = "learn_btn_study",
            onClick = onOpenStudy
        )

        // 2. Quiz Button
        LearnHomeMajorButton(
            title = "Quiz",
            subtitle = "Objective Questions • Timed Practice from Any PDF Course",
            icon = Icons.Filled.Quiz,
            accentColor = StarkGold,
            testTag = "learn_btn_quiz",
            onClick = onOpenQuiz
        )

        // 3. Exam Button
        LearnHomeMajorButton(
            title = "Exam",
            subtitle = "CBT Exam • Subjective Exam • Normal Exam • Full History",
            icon = Icons.Filled.Assignment,
            accentColor = EmeraldOnline,
            testTag = "learn_btn_exam",
            onClick = onOpenExam
        )

        // 4. Test Button
        LearnHomeMajorButton(
            title = "Test",
            subtitle = "Theory Questions Only • Strict Zero-Half-Mark Grading",
            icon = Icons.Filled.Description,
            accentColor = Color(0xFFFF5C7C),
            testTag = "learn_btn_test",
            onClick = onOpenTest
        )
    }
}

@Composable
private fun LearnHomeMajorButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.85f)),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .background(accentColor.copy(alpha = 0.18f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    lineHeight = 18.sp
                )
            }
        }
    }
}
