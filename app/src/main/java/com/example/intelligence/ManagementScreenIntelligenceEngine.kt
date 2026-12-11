package com.example.intelligence

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class ScreenCapturedAssignmentRecord(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val sourceLabel: String,
    val extractedPromptOrQuestions: List<String>,
    val generatedAnswerDraft: String,
    val detectedDeadline: String = "Unspecified",
    val isCompleted: Boolean = false,
    val exportedTxtPath: String = "",
    val exportedPdfPath: String = "",
    val screenshotPath: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class ExportedManagementFile(
    val success: Boolean,
    val txtPath: String,
    val pdfPath: String,
    val message: String
)

/**
 * Management Centre Share-Screen Assignment, Question, Deadline & Document Engine.
 * Strictly separates [Extracted Questions/Prompt] from [Generated Answer — Verify Before Submitting],
 * exports TXT & PDF files inside scoped app storage, and gates any external send/submit behind user confirmation.
 */
class ManagementScreenIntelligenceEngine(
    private val context: Context,
    private val historyStore: GlobalHistoryStore? = null
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val exportDir: File by lazy {
        File(context.filesDir, "jarvis_management_exports").apply { if (!exists()) mkdirs() }
    }

    private val _assignments = MutableStateFlow(loadAssignments())
    val assignments: StateFlow<List<ScreenCapturedAssignmentRecord>> = _assignments.asStateFlow()

    private val recentFingerprints = mutableSetOf<String>()

    fun isMeaningfulCapture(rawScreenText: String, sourceLabel: String = ""): Boolean {
        val trimmed = rawScreenText.trim()
        if (trimmed.length < 24) return false
        val lower = trimmed.lowercase(Locale.ROOT)
        // Ignore Jarvis's own status banners/navigation chrome unless it actually holds a question/task
        if (sourceLabel.contains("Jarvis", ignoreCase = true) && !lower.contains("assignment") && !lower.contains("question")) {
            return false
        }
        val noiseMarkers = listOf("share my screen", "screen share is on", "type message", "ask jarvis", "inventory ->")
        if (noiseMarkers.any { lower.startsWith(it) } && trimmed.lines().size <= 2) return false
        val academicOrWorkCues = listOf(
            "?", "assignment", "homework", "question", "solve", "calculate", "derive",
            "explain", "submit", "deadline", "due ", "exam", "quiz", "test", "lecture",
            "timetable", "meeting", "appointment", "task", "project", "chapter", "mee ", "mth ", "gst "
        )
        return academicOrWorkCues.any { lower.contains(it) }
    }

    fun isDuplicateCapture(rawScreenText: String): Boolean {
        val fp = rawScreenText.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim().take(180)
        if (fp.isBlank()) return true
        return synchronized(recentFingerprints) {
            if (recentFingerprints.contains(fp)) {
                true
            } else {
                if (recentFingerprints.size > 40) recentFingerprints.clear()
                recentFingerprints.add(fp)
                false
            }
        }
    }

    fun analyzeScreenCaptureText(
        rawScreenText: String,
        sourceLabel: String = "Screen Share Capture",
        generatedDraftAnswer: String = "",
        screenshotPath: String = ""
    ): ScreenCapturedAssignmentRecord {
        val clean = rawScreenText.trim()
        val lines = clean.lines().map { it.trim() }.filter { it.isNotBlank() }

        val questionLines = lines.filter { line ->
            line.contains("?") ||
                Regex("^(?:Q\\d+|Question\\s*\\d+|\\d+[.)]|Task\\s*\\d+)", RegexOption.IGNORE_CASE).containsMatchIn(line) ||
                listOf("assignment", "solve", "calculate", "explain", "define", "submit", "deadline", "test", "exam")
                    .any { kw -> line.contains(kw, ignoreCase = true) }
        }.distinct().take(15).ifEmpty { lines.take(8) }

        val deadlineMatch = Regex(
            "(?:deadline|due|submit\\s+by|before)\\s*[:\\-]?\\s*([^.\\n]{3,40})",
            RegexOption.IGNORE_CASE
        ).find(clean)?.groupValues?.get(1)?.trim() ?: "Check course portal"

        val title = lines.firstOrNull()?.take(60)?.ifBlank { "Captured Screen Work" } ?: "Captured Screen Work"
        val draftAnswer = generatedDraftAnswer.trim().ifBlank {
            buildStructuredDraftGuidance(questionLines)
        }

        val record = ScreenCapturedAssignmentRecord(
            title = title,
            sourceLabel = sourceLabel,
            extractedPromptOrQuestions = questionLines,
            generatedAnswerDraft = draftAnswer,
            detectedDeadline = deadlineMatch,
            isCompleted = generatedDraftAnswer.isNotBlank(),
            screenshotPath = screenshotPath
        )

        val updated = (listOf(record) + _assignments.value).take(50)
        _assignments.value = updated
        persistAssignments(updated)
        historyStore?.record(
            HistoryDomain.MANAGEMENT,
            "Screen Capture Extraction",
            "Extracted ${questionLines.size} item(s): $title",
            "Deadline=$deadlineMatch",
            targetArtifact = screenshotPath.ifBlank { sourceLabel }
        )
        return record
    }

    fun updateGeneratedAnswer(recordId: String, updatedAnswer: String) {
        val updated = _assignments.value.map {
            if (it.id == recordId) it.copy(generatedAnswerDraft = updatedAnswer) else it
        }
        _assignments.value = updated
        persistAssignments(updated)
    }

    fun toggleCompleted(recordId: String, completed: Boolean) {
        val target = _assignments.value.firstOrNull { it.id == recordId }
        val updated = _assignments.value.map {
            if (it.id == recordId) it.copy(isCompleted = completed) else it
        }
        _assignments.value = updated
        persistAssignments(updated)
        if (target != null) {
            historyStore?.record(
                HistoryDomain.MANAGEMENT,
                "Assignment Status",
                "${if (completed) "Completed" else "Reopened"}: ${target.title}",
                "Deadline=${target.detectedDeadline}"
            )
        }
    }

    fun exportAssignmentTxtAndPdf(recordId: String): ExportedManagementFile {
        val rec = _assignments.value.firstOrNull { it.id == recordId }
            ?: return ExportedManagementFile(false, "", "", "Assignment record not found.")

        val slug = rec.title.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").take(32).ifBlank { "assignment" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val txtFile = File(exportDir, "${slug}_${stamp}.txt")
        val pdfFile = File(exportDir, "${slug}_${stamp}.pdf")

        val separatedDocument = buildString {
            appendLine("====================================================")
            appendLine("J.A.R.V.I.S. MANAGEMENT DOCUMENT")
            appendLine("Title: ${rec.title}")
            appendLine("Source: ${rec.sourceLabel}")
            appendLine("Deadline: ${rec.detectedDeadline}")
            appendLine("Status: ${if (rec.isCompleted) "Completed" else "Pending"}")
            appendLine("====================================================")
            appendLine()
            appendLine("[SECTION 1: EXTRACTED QUESTIONS / ASSIGNMENT PROMPT]")
            rec.extractedPromptOrQuestions.forEachIndexed { idx, q ->
                appendLine("${idx + 1}. $q")
            }
            appendLine()
            appendLine("[SECTION 2: GENERATED ANSWER DRAFT — VERIFY BEFORE SUBMITTING]")
            appendLine(rec.generatedAnswerDraft)
        }

        return runCatching {
            txtFile.writeText(separatedDocument)
            writeTextPdfDocument(pdfFile, separatedDocument)

            val updated = _assignments.value.map {
                if (it.id == recordId) it.copy(exportedTxtPath = txtFile.absolutePath, exportedPdfPath = pdfFile.absolutePath)
                else it
            }
            _assignments.value = updated
            persistAssignments(updated)

            historyStore?.record(
                HistoryDomain.MANAGEMENT,
                "Document Export",
                "Exported TXT & PDF: ${rec.title}",
                "TXT=${txtFile.name}, PDF=${pdfFile.name}",
                targetArtifact = pdfFile.absolutePath
            )

            ExportedManagementFile(
                success = true,
                txtPath = txtFile.absolutePath,
                pdfPath = pdfFile.absolutePath,
                message = "Saved ${txtFile.name} and ${pdfFile.name} inside Management exports."
            )
        }.getOrElse { err ->
            ExportedManagementFile(false, "", "", "Export failed: ${err.localizedMessage}")
        }
    }

    fun requestExternalSubmissionGate(recordId: String, channelLabel: String, userConfirmed: Boolean): Pair<Boolean, String> {
        val rec = _assignments.value.firstOrNull { it.id == recordId }
            ?: return false to "Record not found."
        if (!userConfirmed) {
            return false to "Confirmation required before submitting or sending '${rec.title}' via $channelLabel. Review [Generated Answer Draft] carefully first."
        }
        historyStore?.record(
            HistoryDomain.MANAGEMENT,
            "Confirmed External Dispatch",
            "User confirmed dispatch for '${rec.title}' via $channelLabel",
            "Verified separation of Questions vs Draft Answer."
        )
        return true to "Confirmed for dispatch via $channelLabel — review final draft in your messaging/portal app."
    }

    private fun writeTextPdfDocument(destFile: File, textBody: String) {
        runCatching {
            val doc = PdfDocument()
            try {
                val pageWidth = 595
                val pageHeight = 842
                val margin = 40f
                val paint = Paint().apply {
                    color = Color.BLACK
                    textSize = 11f
                    isAntiAlias = true
                }
                val wrappedLines = mutableListOf<String>()
                textBody.lines().forEach { line ->
                    if (line.length <= 82) {
                        wrappedLines.add(line)
                    } else {
                        line.chunked(82).forEach { wrappedLines.add(it) }
                    }
                }
                var lineIndex = 0
                var pageNumber = 1
                while (lineIndex < wrappedLines.size) {
                    val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                    val page = doc.startPage(pageInfo)
                    val canvas = page.canvas
                    canvas.drawColor(Color.WHITE)
                    var y = 48f
                    while (lineIndex < wrappedLines.size && y < pageHeight - margin) {
                        canvas.drawText(wrappedLines[lineIndex], margin, y, paint)
                        y += 16f
                        lineIndex++
                    }
                    doc.finishPage(page)
                    pageNumber++
                }
                FileOutputStream(destFile).use { fos -> doc.writeTo(fos) }
            } finally {
                runCatching { doc.close() }
            }
        }

        if (!destFile.exists() || destFile.length() < 8L) {
            writeMinimalValidPdf(destFile, textBody)
        }
    }

    private fun writeMinimalValidPdf(destFile: File, textBody: String) {
        val sanitizedLines = textBody.lines()
            .flatMap { line -> if (line.length <= 86) listOf(line) else line.chunked(86) }
            .take(45)
            .map { line ->
                line.replace("\\", "\\\\")
                    .replace("(", "\\(")
                    .replace(")", "\\)")
                    .replace(Regex("[^\\x20-\\x7E]"), " ")
            }
        val streamContent = buildString {
            appendLine("BT")
            appendLine("/F1 10 Tf")
            appendLine("40 790 Td")
            appendLine("14 TL")
            sanitizedLines.forEachIndexed { idx, ln ->
                if (idx == 0) appendLine("($ln) Tj")
                else appendLine("T* ($ln) Tj")
            }
            appendLine("ET")
        }
        val streamBytes = streamContent.toByteArray(Charsets.US_ASCII)
        val header = "%PDF-1.4\n"
        val obj1 = "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n"
        val obj2 = "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n"
        val obj3 = "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 5 0 R /Resources << /Font << /F1 4 0 R >> >> >>\nendobj\n"
        val obj4 = "4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n"
        val obj5 = "5 0 obj\n<< /Length ${streamBytes.size} >>\nstream\n${streamContent}endstream\nendobj\n"

        val objects = listOf(obj1, obj2, obj3, obj4, obj5)
        val offsets = mutableListOf<Int>()
        val sb = StringBuilder(header)
        for (obj in objects) {
            offsets.add(sb.toString().toByteArray(Charsets.US_ASCII).size)
            sb.append(obj)
        }
        val xrefOffset = sb.toString().toByteArray(Charsets.US_ASCII).size
        sb.append("xref\n0 ${objects.size + 1}\n")
        sb.append("0000000000 65535 f \n")
        for (off in offsets) {
            sb.append(String.format(Locale.US, "%010d 00000 n \n", off))
        }
        sb.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\n")
        sb.append("startxref\n$xrefOffset\n%%EOF\n")
        destFile.writeBytes(sb.toString().toByteArray(Charsets.US_ASCII))
    }

    private fun buildStructuredDraftGuidance(questions: List<String>): String = buildString {
        appendLine("Draft Outline (Verify calculations & citations before submitting):")
        questions.forEachIndexed { idx, q ->
            appendLine("• Response ${idx + 1} for \"${q.take(64)}\": Ask Jarvis in Chat or Study with PDF context to expand full working.")
        }
    }.trim()

    private fun persistAssignments(list: List<ScreenCapturedAssignmentRecord>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { a ->
                arr.put(JSONObject().apply {
                    put("id", a.id)
                    put("title", a.title)
                    put("sourceLabel", a.sourceLabel)
                    put("questions", JSONArray(a.extractedPromptOrQuestions))
                    put("generatedAnswerDraft", a.generatedAnswerDraft)
                    put("detectedDeadline", a.detectedDeadline)
                    put("isCompleted", a.isCompleted)
                    put("exportedTxtPath", a.exportedTxtPath)
                    put("exportedPdfPath", a.exportedPdfPath)
                    put("screenshotPath", a.screenshotPath)
                    put("createdAtMillis", a.createdAtMillis)
                })
            }
            prefs.edit().putString(KEY_ASSIGNMENTS, arr.toString()).apply()
        }
    }

    private fun loadAssignments(): List<ScreenCapturedAssignmentRecord> {
        val raw = prefs.getString(KEY_ASSIGNMENTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val qArr = o.optJSONArray("questions") ?: JSONArray()
                val qs = (0 until qArr.length()).map { qArr.optString(it) }.filter { it.isNotBlank() }
                ScreenCapturedAssignmentRecord(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    sourceLabel = o.optString("sourceLabel"),
                    extractedPromptOrQuestions = qs,
                    generatedAnswerDraft = o.optString("generatedAnswerDraft"),
                    detectedDeadline = o.optString("detectedDeadline", "Unspecified"),
                    isCompleted = o.optBoolean("isCompleted", false),
                    exportedTxtPath = o.optString("exportedTxtPath"),
                    exportedPdfPath = o.optString("exportedPdfPath"),
                    screenshotPath = o.optString("screenshotPath"),
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "jarvis_management_screen_store"
        private const val KEY_ASSIGNMENTS = "captured_assignments_json"

        @Volatile
        private var instance: ManagementScreenIntelligenceEngine? = null

        fun getInstance(
            context: Context,
            historyStore: GlobalHistoryStore? = null
        ): ManagementScreenIntelligenceEngine =
            instance ?: synchronized(this) {
                instance ?: ManagementScreenIntelligenceEngine(
                    context = context.applicationContext ?: context,
                    historyStore = historyStore
                ).also { instance = it }
            }
    }
}
