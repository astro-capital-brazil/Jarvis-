package com.example.intelligence

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.data.JarvisMemoryManager
import com.example.data.JarvisPdfManager
import com.example.model.MemoryCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * System 13: Creative Intelligence.
 * Unifies Logos, Social Ads, Greeting/Birthday Cards, Presentations, Documents, Writing/Editing,
 * and Multi-format export (PNG, PDF, Markdown, HTML, TXT) using JarvisPdfManager + native Canvas.
 */
enum class CreativeExportFormat(val extension: String, val label: String) {
    PNG("png", "PNG Artwork"),
    PDF("pdf", "PDF Document / Slides"),
    MARKDOWN("md", "Markdown (.md)"),
    HTML("html", "Web Document (.html)"),
    TEXT("txt", "Plain Text (.txt)")
}

data class CreativeArtifactRecord(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val assetKind: String, // LOGO, SOCIAL_AD, CARD, POSTER, SLIDES, DOCUMENT, WRITING_EDIT
    val format: CreativeExportFormat,
    val filePath: String,
    val summary: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

class CreativeStudioEngine(private val context: Context) {

    private val pdfManager by lazy { JarvisPdfManager(context) }
    private val creationsDir: File by lazy {
        File(context.filesDir, "jarvis_creations").apply { if (!exists()) mkdirs() }
    }

    private val _recentCreations = MutableStateFlow<List<CreativeArtifactRecord>>(emptyList())
    val recentCreations: StateFlow<List<CreativeArtifactRecord>> = _recentCreations.asStateFlow()

    fun createGraphicCard(
        cardType: String,
        title: String,
        subtitle: String,
        bodyText: String,
        accentHex: String = "#00E5FF"
    ): CreativeArtifactRecord {
        val file = pdfManager.generateGraphicCardPng(cardType, title, subtitle, bodyText, accentHex)
        return recordCreation(
            title = title,
            assetKind = cardType.uppercase(),
            format = CreativeExportFormat.PNG,
            filePath = file.absolutePath,
            summary = "Graphic Card ($cardType): $title"
        )
    }

    fun createLogoOrEmblemPng(
        brandName: String,
        tagline: String,
        accentHex: String = "#00E5FF"
    ): CreativeArtifactRecord {
        val safeName = brandName.trim().ifBlank { "Brand" }
        val initials = safeName.split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(3)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "JV" }
        val outFile = File(creationsDir, "logo_${UUID.randomUUID().toString().take(8)}.png")
        val size = 1024
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#080E1C"))

        val ringPaint = Paint().apply {
            color = runCatching { Color.parseColor(accentHex) }.getOrDefault(Color.parseColor("#00E5FF"))
            style = Paint.Style.STROKE
            strokeWidth = 22f
            isAntiAlias = true
        }
        canvas.drawCircle(size / 2f, size / 2f - 40f, 290f, ringPaint)

        val corePaint = Paint().apply {
            color = Color.parseColor("#111B33")
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        canvas.drawCircle(size / 2f, size / 2f - 40f, 260f, corePaint)

        val emblemPaint = TextPaint().apply {
            color = ringPaint.color
            textSize = 180f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }
        canvas.drawText(initials, size / 2f, size / 2f + 22f, emblemPaint)

        val brandPaint = TextPaint().apply {
            color = Color.WHITE
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }
        canvas.drawText(safeName.take(26), size / 2f, 835f, brandPaint)

        val tagPaint = TextPaint().apply {
            color = Color.parseColor("#94A3B8")
            textSize = 30f
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }
        canvas.drawText(tagline.ifBlank { "Minimal Vector-Style Emblem" }.take(46), size / 2f, 892f, tagPaint)

        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        return recordCreation(
            title = "$safeName Logo",
            assetKind = "LOGO",
            format = CreativeExportFormat.PNG,
            filePath = outFile.absolutePath,
            summary = "Square 1024x1024 brand emblem for $safeName ($initials)"
        )
    }

    fun createSocialAdGraphicPng(
        headline: String,
        callToAction: String,
        bodyCopy: String
    ): CreativeArtifactRecord {
        val file = pdfManager.generatePosterPng(
            title = headline.ifBlank { "Launch Campaign" },
            subtitle = callToAction.ifBlank { "Discover More Today" },
            bodyText = bodyCopy.ifBlank { "Clean, high-contrast social media creative." }
        )
        return recordCreation(
            title = headline.ifBlank { "Social Ad" },
            assetKind = "SOCIAL_AD",
            format = CreativeExportFormat.PNG,
            filePath = file.absolutePath,
            summary = "Social ad visual (1080x1350 PNG) with CTA: ${callToAction.take(50)}"
        )
    }

    fun exportWrittenWork(
        title: String,
        subtitle: String,
        contentBody: String,
        format: CreativeExportFormat
    ): CreativeArtifactRecord {
        val safeTitle = title.trim().ifBlank { "JARVIS_Document" }
        val id = UUID.randomUUID().toString().take(8)
        return when (format) {
            CreativeExportFormat.PDF -> {
                val res = pdfManager.generatePdfFromText(safeTitle, subtitle, contentBody)
                recordCreation(
                    title = safeTitle,
                    assetKind = "DOCUMENT",
                    format = CreativeExportFormat.PDF,
                    filePath = res.filePath,
                    summary = "Exported ${res.pageCount}-page PDF (${safeTitle})"
                )
            }
            CreativeExportFormat.MARKDOWN -> {
                val outFile = File(creationsDir, "${sanitizeFileStem(safeTitle)}_$id.md")
                val md = "# $safeTitle\n\n_${subtitle}_\n\n$contentBody\n"
                outFile.writeText(md)
                recordCreation(
                    title = safeTitle,
                    assetKind = "DOCUMENT",
                    format = CreativeExportFormat.MARKDOWN,
                    filePath = outFile.absolutePath,
                    summary = "Exported Markdown (${md.length} chars)"
                )
            }
            CreativeExportFormat.HTML -> {
                val outFile = File(creationsDir, "${sanitizeFileStem(safeTitle)}_$id.html")
                val escapedTitle = escapeHtml(safeTitle)
                val escapedSub = escapeHtml(subtitle)
                val escapedBody = escapeHtml(contentBody).replace("\n", "<br/>\n")
                val html = """
                    <!DOCTYPE html>
                    <html lang="en">
                    <head><meta charset="utf-8"><title>$escapedTitle</title>
                    <style>body{font-family:sans-serif;max-width:760px;margin:40px auto;line-height:1.6;color:#0f172a;padding:0 16px;}h1{color:#0369a1;}blockquote{border-left:4px solid #38bdf8;padding-left:12px;color:#475569;}</style>
                    </head><body><h1>$escapedTitle</h1><p><em>$escapedSub</em></p><hr/><p>$escapedBody</p></body></html>
                """.trimIndent()
                outFile.writeText(html)
                recordCreation(
                    title = safeTitle,
                    assetKind = "DOCUMENT",
                    format = CreativeExportFormat.HTML,
                    filePath = outFile.absolutePath,
                    summary = "Exported styled HTML document"
                )
            }
            CreativeExportFormat.TEXT -> {
                val outFile = File(creationsDir, "${sanitizeFileStem(safeTitle)}_$id.txt")
                val txt = "$safeTitle\n$subtitle\n${"=".repeat(36)}\n\n$contentBody\n"
                outFile.writeText(txt)
                recordCreation(
                    title = safeTitle,
                    assetKind = "DOCUMENT",
                    format = CreativeExportFormat.TEXT,
                    filePath = outFile.absolutePath,
                    summary = "Exported UTF-8 plain text"
                )
            }
            CreativeExportFormat.PNG -> createSocialAdGraphicPng(safeTitle, subtitle, contentBody)
        }
    }

    fun exportPresentationSlides(
        title: String,
        sections: List<Pair<String, String>>
    ): CreativeArtifactRecord {
        val pdf = pdfManager.generateSlidesDeckPdf(title, sections)
        return recordCreation(
            title = title,
            assetKind = "SLIDES",
            format = CreativeExportFormat.PDF,
            filePath = pdf.filePath,
            summary = "Generated ${pdf.pageCount}-slide presentation deck"
        )
    }

    private fun recordCreation(
        title: String,
        assetKind: String,
        format: CreativeExportFormat,
        filePath: String,
        summary: String
    ): CreativeArtifactRecord {
        val item = CreativeArtifactRecord(
            title = title,
            assetKind = assetKind,
            format = format,
            filePath = filePath,
            summary = summary
        )
        _recentCreations.value = (listOf(item) + _recentCreations.value).take(25)
        return item
    }

    private fun sanitizeFileStem(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9_-]"), "_").take(32).ifBlank { "jarvis_doc" }

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}

/**
 * System 14: Vision & Multimodal Intelligence.
 * Unifies visual captures (camera, uploaded photos, screenshots, OCR, handwritten notes, diagrams,
 * PDF page extracts) and Audio analyses into unified MultimodalInsight memories so downstream
 * reasoning & study engines recall what JARVIS saw or heard across modalities.
 */
enum class MultimodalSourceKind {
    CAMERA_PHOTO,
    UPLOADED_IMAGE,
    SCREENSHOT,
    HANDWRITING_OR_DIAGRAM,
    PDF_DOCUMENT,
    AUDIO_RECORDING
}

data class MultimodalInsight(
    val id: String = UUID.randomUUID().toString(),
    val sourceKind: MultimodalSourceKind,
    val label: String,
    val extractedText: String,
    val structuredSummary: String,
    val detectedEntities: List<String> = emptyList(),
    val actionItems: List<String> = emptyList(),
    val timestampMillis: Long = System.currentTimeMillis()
)

class VisionMultimodalEngine(
    private val memoryManager: JarvisMemoryManager? = null
) {
    private val _insights = MutableStateFlow<List<MultimodalInsight>>(emptyList())
    val insights: StateFlow<List<MultimodalInsight>> = _insights.asStateFlow()

    fun buildUnifiedVisionPrompt(
        sourceKind: MultimodalSourceKind,
        userPrompt: String
    ): String {
        val guidance = when (sourceKind) {
            MultimodalSourceKind.HANDWRITING_OR_DIAGRAM ->
                "Read all handwritten text carefully, interpret diagrams/equations/labels step-by-step, and note illegible tokens honestly."
            MultimodalSourceKind.SCREENSHOT ->
                "Identify the app context, visible UI states, errors, URLs, schedules, or instructions on the screenshot."
            MultimodalSourceKind.PDF_DOCUMENT ->
                "Extract headings, definitions, equations, diagrams, and core takeaways while citing page numbers."
            MultimodalSourceKind.CAMERA_PHOTO ->
                "Identify objects, printed/handwritten text, labels, safety hazards, or technical components visible in the photo."
            else ->
                "Analyze visual details, OCR text, key entities, and actionable facts accurately."
        }
        return "$guidance\nUser instruction: ${userPrompt.ifBlank { "Summarize everything important you observe." }}"
    }

    fun recordMultimodalObservation(
        sourceKind: MultimodalSourceKind,
        label: String,
        rawTextOrOcr: String,
        aiInterpretation: String,
        hasPermissionGranted: Boolean = true,
        persistToMemory: Boolean = true
    ): MultimodalInsight? {
        if (!hasPermissionGranted) return null
        val combined = "$rawTextOrOcr\n$aiInterpretation".trim()
        if (combined.isBlank()) return null

        val entities = LiveScreenIntelligenceEngine.extractKeyEntities(combined)
        val actions = LiveScreenIntelligenceEngine.extractActionableInstructions(combined)
        val summary = aiInterpretation.ifBlank { rawTextOrOcr }.replace(Regex("\\s+"), " ").take(260)

        val insight = MultimodalInsight(
            sourceKind = sourceKind,
            label = label.ifBlank { sourceKind.name },
            extractedText = rawTextOrOcr.take(3000),
            structuredSummary = summary,
            detectedEntities = entities,
            actionItems = actions
        )
        _insights.value = (listOf(insight) + _insights.value).take(25)

        if (persistToMemory && memoryManager != null) {
            memoryManager.saveMemory(
                category = MemoryCategory.PERSONAL_CONTEXT,
                key = "Multimodal (${sourceKind.name}): ${insight.label.take(40)}",
                content = "${insight.structuredSummary} ${if (entities.isNotEmpty()) "[Entities: ${entities.joinToString(", ")}]" else ""}".trim(),
                source = "multimodal_vision"
            )
        }
        return insight
    }

    fun searchMultimodalContext(query: String): List<MultimodalInsight> {
        val tokens = query.lowercase().split(Regex("\\s+")).filter { it.length >= 2 }
        if (tokens.isEmpty()) return _insights.value.take(5)
        return _insights.value.filter { insight ->
            val hay = "${insight.label} ${insight.structuredSummary} ${insight.extractedText}".lowercase()
            tokens.any { hay.contains(it) }
        }.take(6)
    }
}
