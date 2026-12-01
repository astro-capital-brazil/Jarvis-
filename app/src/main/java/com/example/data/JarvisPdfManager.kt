package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private const val TAG = "JarvisPdfManager"

data class ImportedPdfResult(
    val id: String,
    val title: String,
    val filePath: String,
    val pageCount: Int
)

class JarvisPdfManager(private val context: Context) {

    private val pdfDir: File by lazy {
        File(context.filesDir, "jarvis_pdfs").apply { if (!exists()) mkdirs() }
    }

    fun importPdfFromUri(uri: Uri): ImportedPdfResult? {
        return try {
            val rawName = queryDisplayName(uri) ?: "Document_${System.currentTimeMillis()}.pdf"
            val cleanTitle = rawName.removeSuffix(".pdf").removeSuffix(".PDF").take(90)
            val id = UUID.randomUUID().toString()
            val outFile = File(pdfDir, "$id.pdf")

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return null

            val pages = countPdfPages(outFile)
            ImportedPdfResult(
                id = id,
                title = cleanTitle,
                filePath = outFile.absolutePath,
                pageCount = pages.coerceAtLeast(1)
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to import PDF from uri", e)
            null
        }
    }

    fun countPdfPages(file: File): Int {
        if (!file.exists()) return 1
        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    renderer.pageCount.coerceAtLeast(1)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "PdfRenderer count failed", e)
            1
        }
    }

    fun renderPdfPagesToBitmaps(
        filePath: String,
        targetPageOneIndexed: Int? = null,
        maxPages: Int = 4
    ): List<Pair<Int, Bitmap>> {
        val file = File(filePath)
        if (!file.exists()) return emptyList()
        val result = mutableListOf<Pair<Int, Bitmap>>()
        try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val total = renderer.pageCount
                    if (total <= 0) return emptyList()

                    val indices = if (targetPageOneIndexed != null) {
                        val idx = (targetPageOneIndexed - 1).coerceIn(0, total - 1)
                        listOf(idx)
                    } else {
                        (0 until minOf(total, maxPages)).toList()
                    }

                    for (idx in indices) {
                        renderer.openPage(idx).use { page ->
                            val scale = 2
                            val width = (page.width * scale).coerceIn(600, 1400)
                            val height = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * width)
                                .toInt()
                                .coerceIn(800, 1900)
                            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            val canvas = Canvas(bitmap)
                            canvas.drawColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            result.add((idx + 1) to bitmap)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to render PDF pages", e)
        }
        return result
    }

    /**
     * Renders evenly distributed pages across the entire PDF (start, middle, end)
     * so Quiz, CBT Exam, Subjective Exam, Test, and Study cover the whole handout.
     */
    fun renderDistributedPdfPages(
        filePath: String,
        maxPages: Int = 6
    ): List<Pair<Int, Bitmap>> {
        val file = File(filePath)
        if (!file.exists()) return emptyList()
        val result = mutableListOf<Pair<Int, Bitmap>>()
        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val total = renderer.pageCount
                    if (total <= 0) return emptyList()
                    val desired = maxPages.coerceIn(1, total)
                    val indices = if (total <= desired) {
                        (0 until total).toList()
                    } else {
                        (0 until desired).map { step ->
                            ((step.toFloat() / (desired - 1).coerceAtLeast(1)) * (total - 1)).toInt().coerceIn(0, total - 1)
                        }.distinct()
                    }
                    for (idx in indices) {
                        renderer.openPage(idx).use { page ->
                            val width = (page.width * 2).coerceIn(600, 1300)
                            val height = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * width)
                                .toInt()
                                .coerceIn(800, 1750)
                            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            Canvas(bitmap).drawColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            result.add((idx + 1) to bitmap)
                        }
                    }
                }
            }
        }
        return result
    }

    /**
     * Searches user-accessible MediaStore Downloads for PDF files matching a fuzzy hint
     * without requiring broad legacy storage permissions (Play Policy compliant).
     */
    fun findDeviceDownloadPdfByHint(hint: String): ImportedPdfResult? {
        if (hint.isBlank()) return null
        val normHint = hint.lowercase().replace(Regex("[^a-z0-9]"), "")
        val hintTokens = hint.lowercase().split(Regex("\\s+")).filter { it.length >= 2 }
        return runCatching {
            val collection = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI
            } else {
                android.provider.MediaStore.Files.getContentUri("external")
            }
            val proj = arrayOf(
                android.provider.MediaStore.MediaColumns._ID,
                android.provider.MediaStore.MediaColumns.DISPLAY_NAME,
                android.provider.MediaStore.MediaColumns.MIME_TYPE
            )
            var bestUri: Uri? = null
            var bestScore = 0
            context.contentResolver.query(collection, proj, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(android.provider.MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndex(android.provider.MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(android.provider.MediaStore.MediaColumns.MIME_TYPE)
                while (cursor.moveToNext()) {
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                    val isPdf = name.endsWith(".pdf", true) || mime.contains("pdf", true)
                    if (!isPdf || idCol < 0) continue
                    val normName = name.lowercase().replace(Regex("[^a-z0-9]"), "")
                    var score = 0
                    if (normHint.isNotBlank() && normName.contains(normHint)) score += 100
                    hintTokens.forEach { t -> if (normName.contains(t)) score += 30 }
                    if (score > bestScore) {
                        bestScore = score
                        bestUri = android.content.ContentUris.withAppendedId(collection, cursor.getLong(idCol))
                    }
                }
            }
            if (bestScore >= 30 && bestUri != null) importPdfFromUri(bestUri!!) else null
        }.getOrNull()
    }

    /**
     * Generates a real, clean multi-page PDF document using Android's native PdfDocument API.
     */
    fun generatePdfFromText(
        title: String,
        subtitle: String,
        bodyText: String
    ): ImportedPdfResult {
        val id = UUID.randomUUID().toString()
        val outFile = File(pdfDir, "$id.pdf")
        val pageWidth = 595 // A4 width in pt
        val pageHeight = 842 // A4 height in pt
        val margin = 42f
        val contentWidth = (pageWidth - margin * 2).toInt()

        val document = PdfDocument()
        var pageNumber = 1

        val titlePaint = TextPaint().apply {
            color = Color.parseColor("#0B2545")
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = TextPaint().apply {
            color = Color.parseColor("#475569")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
            isAntiAlias = true
        }
        val bodyPaint = TextPaint().apply {
            color = Color.parseColor("#111827")
            textSize = 11.5f
            isAntiAlias = true
        }
        val dividerPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }
        val footerPaint = TextPaint().apply {
            color = Color.parseColor("#64748B")
            textSize = 9f
            isAntiAlias = true
        }

        val cleanBody = bodyText
            .replace(Regex("[*#`>]"), "")
            .trim()
            .ifBlank { "No content available." }

        val fullLayout = StaticLayout.Builder
            .obtain(cleanBody, 0, cleanBody.length, bodyPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(4f, 1.15f)
            .build()

        var currentLine = 0
        val totalLines = fullLayout.lineCount

        while (currentLine < totalLines) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            var yCursor = margin
            if (pageNumber == 1) {
                val titleLayout = StaticLayout.Builder
                    .obtain(title, 0, title.length, titlePaint, contentWidth)
                    .build()
                canvas.save()
                canvas.translate(margin, yCursor)
                titleLayout.draw(canvas)
                canvas.restore()
                yCursor += titleLayout.height + 6f

                val subLayout = StaticLayout.Builder
                    .obtain(subtitle, 0, subtitle.length, subtitlePaint, contentWidth)
                    .build()
                canvas.save()
                canvas.translate(margin, yCursor)
                subLayout.draw(canvas)
                canvas.restore()
                yCursor += subLayout.height + 8f

                canvas.drawLine(margin, yCursor, pageWidth - margin, yCursor, dividerPaint)
                yCursor += 14f
            }

            val bottomLimit = pageHeight - margin - 24f
            while (currentLine < totalLines) {
                val lineTop = fullLayout.getLineTop(currentLine)
                val lineBottom = fullLayout.getLineBottom(currentLine)
                val lineHeight = lineBottom - lineTop
                if (yCursor + lineHeight > bottomLimit) {
                    break
                }
                val start = fullLayout.getLineStart(currentLine)
                val end = fullLayout.getLineEnd(currentLine)
                val lineStr = cleanBody.substring(start, end).trimEnd('\n', '\r')
                val baseline = yCursor - fullLayout.getLineAscent(currentLine)
                canvas.drawText(lineStr, margin, baseline, bodyPaint)
                yCursor += lineHeight + 2f
                currentLine++
            }

            canvas.drawText(
                "Generated by J.A.R.V.I.S. • MAU Yola • Page $pageNumber",
                margin,
                pageHeight - 20f,
                footerPaint
            )
            document.finishPage(page)
            pageNumber++
        }

        FileOutputStream(outFile).use { fos ->
            document.writeTo(fos)
        }
        document.close()

        return ImportedPdfResult(
            id = id,
            title = title.take(90),
            filePath = outFile.absolutePath,
            pageCount = (pageNumber - 1).coerceAtLeast(1)
        )
    }

    private val creationsDir: File by lazy {
        File(context.filesDir, "jarvis_creations").apply { if (!exists()) mkdirs() }
    }

    /**
     * Upgrade 17: Builds a real multi-slide landscape Presentation Deck PDF saved in jarvis_creations/.
     */
    fun generateSlidesDeckPdf(
        title: String,
        slideSections: List<Pair<String, String>>
    ): ImportedPdfResult {
        val id = UUID.randomUUID().toString()
        val outFile = File(creationsDir, "slides_$id.pdf")
        val slideWidth = 842
        val slideHeight = 595
        val document = PdfDocument()

        val bgPaint = Paint().apply { color = Color.parseColor("#0A101D") }
        val accentBarPaint = Paint().apply { color = Color.parseColor("#00E5FF") }
        val goldPaint = TextPaint().apply {
            color = Color.parseColor("#FFD166")
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val slideTitlePaint = TextPaint().apply {
            color = Color.WHITE
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = TextPaint().apply {
            color = Color.parseColor("#E2E8F0")
            textSize = 15f
            isAntiAlias = true
        }
        val footerPaint = TextPaint().apply {
            color = Color.parseColor("#94A3B8")
            textSize = 10f
            isAntiAlias = true
        }

        val slides = if (slideSections.isEmpty()) {
            listOf(title to "Prepared for Mechanical Engineering 200L • Modibbo Adama University (MAU), Yola.")
        } else {
            slideSections
        }

        slides.forEachIndexed { idx, (slideHeading, slideBody) ->
            val pageInfo = PdfDocument.PageInfo.Builder(slideWidth, slideHeight, idx + 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawRect(0f, 0f, slideWidth.toFloat(), slideHeight.toFloat(), bgPaint)
            canvas.drawRect(0f, 0f, slideWidth.toFloat(), 10f, accentBarPaint)

            val contentWidth = slideWidth - 96
            canvas.drawText(title.take(56), 48f, 52f, goldPaint)

            val headingLayout = StaticLayout.Builder
                .obtain(slideHeading, 0, slideHeading.length, slideTitlePaint, contentWidth)
                .build()
            canvas.save()
            canvas.translate(48f, 78f)
            headingLayout.draw(canvas)
            canvas.restore()

            val cleanBody = slideBody.replace(Regex("[*#`>]"), "").trim()
            val bodyLayout = StaticLayout.Builder
                .obtain(cleanBody, 0, cleanBody.length, bodyPaint, contentWidth)
                .setLineSpacing(6f, 1.2f)
                .build()
            canvas.save()
            canvas.translate(48f, 98f + headingLayout.height)
            bodyLayout.draw(canvas)
            canvas.restore()

            canvas.drawText(
                "J.A.R.V.I.S. Creator Studio • Slide ${idx + 1} of ${slides.size}",
                48f,
                slideHeight - 24f,
                footerPaint
            )
            document.finishPage(page)
        }

        FileOutputStream(outFile).use { document.writeTo(it) }
        document.close()

        return ImportedPdfResult(
            id = id,
            title = title.take(90),
            filePath = outFile.absolutePath,
            pageCount = slides.size
        )
    }

    /**
     * Upgrade 17: Renders a crisp PNG Poster graphic saved in jarvis_creations/.
     */
    fun generatePosterPng(
        title: String,
        subtitle: String,
        bodyText: String
    ): File {
        val id = UUID.randomUUID().toString()
        val outFile = File(creationsDir, "poster_$id.png")
        val width = 1080
        val height = 1350
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        canvas.drawColor(Color.parseColor("#090F1C"))
        val borderPaint = Paint().apply {
            color = Color.parseColor("#00E5FF")
            style = Paint.Style.STROKE
            strokeWidth = 10f
        }
        canvas.drawRect(36f, 36f, width - 36f, height - 36f, borderPaint)

        val badgePaint = Paint().apply { color = Color.parseColor("#FFD166") }
        canvas.drawRect(72f, 84f, 440f, 134f, badgePaint)

        val tagPaint = TextPaint().apply {
            color = Color.parseColor("#090F1C")
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        canvas.drawText("J.A.R.V.I.S. STUDIO", 92f, 118f, tagPaint)

        val titlePaint = TextPaint().apply {
            color = Color.WHITE
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val titleLayout = StaticLayout.Builder
            .obtain(title, 0, title.length, titlePaint, width - 160)
            .build()
        canvas.save()
        canvas.translate(80f, 180f)
        titleLayout.draw(canvas)
        canvas.restore()

        val subPaint = TextPaint().apply {
            color = Color.parseColor("#00E5FF")
            textSize = 30f
            isAntiAlias = true
        }
        val subLayout = StaticLayout.Builder
            .obtain(subtitle, 0, subtitle.length, subPaint, width - 160)
            .build()
        canvas.save()
        canvas.translate(80f, 200f + titleLayout.height)
        subLayout.draw(canvas)
        canvas.restore()

        val bodyPaint = TextPaint().apply {
            color = Color.parseColor("#E2E8F0")
            textSize = 28f
            isAntiAlias = true
        }
        val cleanBody = bodyText.replace(Regex("[*#`>]"), "").trim()
        val bodyLayout = StaticLayout.Builder
            .obtain(cleanBody, 0, cleanBody.length, bodyPaint, width - 160)
            .setLineSpacing(10f, 1.2f)
            .build()
        canvas.save()
        canvas.translate(80f, 240f + titleLayout.height + subLayout.height)
        bodyLayout.draw(canvas)
        canvas.restore()

        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        return outFile
    }

    /**
     * Saves any AI-generated or AI-refined Bitmap into jarvis_creations/ for inline chat rendering,
     * Creator Studio display, and easy sharing.
     */
    fun saveBitmapToCreationPng(bitmap: Bitmap, prefix: String = "jarvis_art"): File {
        val id = UUID.randomUUID().toString().take(8)
        val outFile = File(creationsDir, "${prefix}_$id.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        return outFile
    }

    /**
     * Generates a styled graphic design card PNG (Greeting/Birthday Card, Engineering Blueprint Card,
     * Study Flashcard, Quote Card, or Event Flyer) saved in jarvis_creations/.
     */
    fun generateGraphicCardPng(
        cardType: String,
        title: String,
        subtitle: String,
        bodyText: String,
        accentHex: String = "#00E5FF"
    ): File {
        val id = UUID.randomUUID().toString().take(8)
        val outFile = File(creationsDir, "card_$id.png")
        val width = 1080
        val height = 1350
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val typeLower = cardType.lowercase()
        val bgHex = when {
            typeLower.contains("birthday") || typeLower.contains("greeting") -> "#1B102E"
            typeLower.contains("blueprint") || typeLower.contains("engineer") -> "#061A3A"
            typeLower.contains("flash") || typeLower.contains("study") -> "#0B1F1C"
            else -> "#0C1222"
        }
        val primaryAccent = when {
            typeLower.contains("birthday") || typeLower.contains("greeting") -> "#FF6B9D"
            typeLower.contains("blueprint") || typeLower.contains("engineer") -> "#38BDF8"
            typeLower.contains("flash") || typeLower.contains("study") -> "#34D399"
            else -> accentHex
        }
        val secondaryAccent = "#FFD166"

        canvas.drawColor(Color.parseColor(bgHex))

        // Decorative engineering/geometric grid for visual depth
        val gridPaint = Paint().apply {
            color = Color.argb(26, 255, 255, 255)
            strokeWidth = 2f
        }
        var gx = 0f
        while (gx <= width) {
            canvas.drawLine(gx, 0f, gx, height.toFloat(), gridPaint)
            gx += 90f
        }
        var gy = 0f
        while (gy <= height) {
            canvas.drawLine(0f, gy, width.toFloat(), gy, gridPaint)
            gy += 90f
        }

        val borderPaint = Paint().apply {
            color = Color.parseColor(primaryAccent)
            style = Paint.Style.STROKE
            strokeWidth = 10f
            isAntiAlias = true
        }
        canvas.drawRoundRect(40f, 40f, width - 40f, height - 40f, 36f, 36f, borderPaint)

        val innerBorderPaint = Paint().apply {
            color = Color.argb(90, 255, 209, 102)
            style = Paint.Style.STROKE
            strokeWidth = 3f
            isAntiAlias = true
        }
        canvas.drawRoundRect(62f, 62f, width - 62f, height - 62f, 24f, 24f, innerBorderPaint)

        // Header pill badge
        val badgePaint = Paint().apply {
            color = Color.parseColor(primaryAccent)
            isAntiAlias = true
        }
        canvas.drawRoundRect(92f, 100f, 540f, 160f, 20f, 20f, badgePaint)
        val badgeTextPaint = TextPaint().apply {
            color = Color.parseColor("#090F1C")
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        canvas.drawText(cardType.uppercase().take(24), 118f, 139f, badgeTextPaint)

        // Title
        val titlePaint = TextPaint().apply {
            color = Color.WHITE
            textSize = 58f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val safeTitle = title.ifBlank { "J.A.R.V.I.S. Design Card" }
        val titleLayout = StaticLayout.Builder
            .obtain(safeTitle, 0, safeTitle.length, titlePaint, width - 200)
            .build()
        canvas.save()
        canvas.translate(100f, 210f)
        titleLayout.draw(canvas)
        canvas.restore()

        // Subtitle
        val subPaint = TextPaint().apply {
            color = Color.parseColor(secondaryAccent)
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val safeSub = subtitle.ifBlank { "Crafted by J.A.R.V.I.S. Studio" }
        val subLayout = StaticLayout.Builder
            .obtain(safeSub, 0, safeSub.length, subPaint, width - 200)
            .build()
        canvas.save()
        canvas.translate(100f, 232f + titleLayout.height)
        subLayout.draw(canvas)
        canvas.restore()

        val dividerY = 260f + titleLayout.height + subLayout.height
        val divPaint = Paint().apply {
            color = Color.parseColor(primaryAccent)
            strokeWidth = 4f
        }
        canvas.drawLine(100f, dividerY, width - 100f, dividerY, divPaint)

        // Body
        val bodyPaint = TextPaint().apply {
            color = Color.parseColor("#F1F5F9")
            textSize = 31f
            isAntiAlias = true
        }
        val cleanBody = bodyText.replace(Regex("[*#`>]"), "").trim()
            .ifBlank { "Designed with precision for Boss Elijah Limson • MAU Yola." }
        val bodyLayout = StaticLayout.Builder
            .obtain(cleanBody, 0, cleanBody.length, bodyPaint, width - 200)
            .setLineSpacing(14f, 1.25f)
            .build()
        canvas.save()
        canvas.translate(100f, dividerY + 34f)
        bodyLayout.draw(canvas)
        canvas.restore()

        // Footer watermark
        val footerPaint = TextPaint().apply {
            color = Color.parseColor("#94A3B8")
            textSize = 22f
            isAntiAlias = true
        }
        canvas.drawText(
            "J.A.R.V.I.S. STUDIO • MAU YOLA • GOMBE",
            100f,
            height - 96f,
            footerPaint
        )

        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        return outFile
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
    }
}
