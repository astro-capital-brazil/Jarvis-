package com.example.model

enum class LearnRoute {
    HOME,
    STUDY,
    QUIZ,
    TEST,
    EXAM_MENU,
    CBT_EXAM,
    SUBJECTIVE_EXAM,
    NORMAL_EXAM,
    HISTORY
}

enum class StudyPersona(val label: String) {
    JARVIS_1_0("Jarvis 1.0"),
    JARVIS_2_1("Jarvis 2.1"),
    JARVIS_3_0("Jarvis 3.0");

    companion object {
        fun fromRaw(raw: String?): StudyPersona =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true) } ?: JARVIS_1_0
    }
}

enum class AssessmentType(val label: String) {
    QUIZ("Quiz"),
    TEST("Test (Theory)"),
    CBT_EXAM("CBT Exam"),
    SUBJECTIVE_EXAM("Subjective Exam"),
    NORMAL_EXAM("Normal Exam");

    companion object {
        fun fromRaw(raw: String?): AssessmentType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: QUIZ
    }
}

enum class DifficultyLevel(val label: String) {
    EASY("Easy"),
    MEDIUM("Medium"),
    HARD("Hard");

    companion object {
        fun fromRaw(raw: String?): DifficultyLevel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEDIUM
    }
}

data class StudyMessage(
    val id: String,
    val isFromUser: Boolean,
    val text: String,
    val attachmentLabel: String? = null,
    val attachmentPath: String? = null,
    val attachmentMimeType: String? = null,
    val isEdited: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class StudySession(
    val id: String,
    val title: String,
    val pdfId: String? = null,
    val pdfTitle: String? = null,
    val persona: StudyPersona = StudyPersona.JARVIS_1_0,
    val messages: List<StudyMessage> = emptyList(),
    val currentConceptIndex: Int = 0,
    val awaitingUnderstandConfirm: Boolean = false,
    val activeConceptTitle: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class LearnQuestionItem(
    val id: String,
    val prompt: String,
    val options: List<String> = emptyList(),
    val correctIndex: Int = 0,
    val expectedAnswer: String = "",
    val keyPoints: List<String> = emptyList(),
    val explanation: String = "",
    val pageCitation: String = "Page 1"
)

data class LearnQuestionFeedback(
    val questionIndex: Int,
    val prompt: String,
    val userAnswer: String,
    val correctAnswer: String,
    val earnedMark: Int,
    val isCorrect: Boolean,
    val explanation: String,
    val mistakeNote: String = "",
    val nextTimeTip: String = "",
    val pageCitation: String = ""
)

data class LearnAttemptRecord(
    val id: String,
    val type: AssessmentType,
    val pdfTitle: String,
    val difficulty: DifficultyLevel,
    val score: Int,
    val totalMarks: Int,
    val percent: Int,
    val timeUsedSeconds: Int,
    val timestampMillis: Long = System.currentTimeMillis(),
    val dateLabel: String = "",
    val feedbacks: List<LearnQuestionFeedback> = emptyList()
)

data class LearnAssessmentUiState(
    val type: AssessmentType = AssessmentType.QUIZ,
    val selectedPdf: PdfVaultItem? = null,
    val selectedPdfLabel: String = "No PDF loaded yet",
    val timeMinutes: Int = 5,
    val questionCount: Int = 10,
    val level: DifficultyLevel = DifficultyLevel.MEDIUM,
    val isGenerating: Boolean = false,
    val isActive: Boolean = false,
    val isSubmitted: Boolean = false,
    val questions: List<LearnQuestionItem> = emptyList(),
    val objectiveSelections: Map<Int, Int> = emptyMap(),
    val textAnswers: Map<Int, String> = emptyMap(),
    val timeRemainingSeconds: Int = 300,
    val totalDurationSeconds: Int = 300,
    val feedbacks: List<LearnQuestionFeedback> = emptyList(),
    val score: Int = 0,
    val totalMarks: Int = 0,
    val statusNote: String? = null
)

data class LearnPendingVoiceSetup(
    val targetType: AssessmentType? = null,
    val isStudyTarget: Boolean = false,
    val pdfItem: PdfVaultItem? = null,
    val pdfHint: String? = null,
    val timeMinutes: Int? = null,
    val questionCount: Int? = null,
    val level: DifficultyLevel? = null,
    val awaitingField: String = ""
)
