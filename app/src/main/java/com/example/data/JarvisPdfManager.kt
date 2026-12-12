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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import java.util.zip.InflaterInputStream

private const val TAG = "JarvisPdfManager"

data class ImportedPdfResult(
    val id: String,
    val title: String,
    val filePath: String,
    val pageCount: Int
)

/**
 * Pure Kotlin PDF stream & text extractor (zero external binary dependency).
 * Extracts readable text per page from both uncompressed and /FlateDecode PDF content streams
 * so offline Study, Quiz, CBT Exam, Subjective, and Test engines strictly read real uploaded PDFs.
 */
object JarvisPdfTextExtractor {

    fun extractTextByPageFromBytes(pdfBytes: ByteArray, maxPages: Int = 30): Map<Int, String> {
        if (pdfBytes.isEmpty()) return emptyMap()
        val latin = String(pdfBytes, StandardCharsets.ISO_8859_1)

        // Decode all content streams in document order
        val streamTexts = mutableListOf<String>()
        val streamRegex = Regex("<<(.*?)>>\\s*stream\\r?\\n", setOf(RegexOption.DOT_MATCHES_ALL))
        var match = streamRegex.find(latin)
        while (match != null) {
            val dict = match.groupValues[1]
            val streamStart = match.range.last + 1
            val endIdx = latin.indexOf("endstream", streamStart)
            if (endIdx <= streamStart) break

            var streamEnd = endIdx
            if (streamEnd > streamStart && latin[streamEnd - 1] == '\n') streamEnd--
            if (streamEnd > streamStart && latin[streamEnd - 1] == '\r') streamEnd--

            val rawSlice = pdfBytes.copyOfRange(streamStart, streamEnd)
            val decodedBytes = if (dict.contains("/FlateDecode", ignoreCase = true) || dict.contains("/Fl")) {
                inflateSafely(rawSlice)
            } else {
                rawSlice
            }

            if (decodedBytes != null && decodedBytes.isNotEmpty()) {
                val streamAscii = String(decodedBytes, StandardCharsets.ISO_8859_1)
                if (streamAscii.contains("BT") && (streamAscii.contains("Tj") || streamAscii.contains("TJ"))) {
                    val extracted = parseTextOperators(streamAscii)
                    if (extracted.isNotBlank()) {
                        streamTexts.add(extracted)
                    }
                }
            }
            match = streamRegex.find(latin, endIdx + 9)
        }

        if (streamTexts.isEmpty()) return emptyMap()
        val result = linkedMapOf<Int, String>()
        streamTexts.take(maxPages).forEachIndexed { idx, txt ->
            val clean = txt.replace(Regex("[ \\t]+"), " ")
                .replace(Regex("\\n{3,}"), "\n\n")
                .trim()
            if (clean.length >= 12) {
                result[idx + 1] = clean
            }
        }
        return result
    }

    fun formatPagesAsTaggedContent(pages: Map<Int, String>, maxChars: Int = 16000): String {
        if (pages.isEmpty()) return ""
        val sb = StringBuilder()
        for ((pageNum, body) in pages.entries.sortedBy { it.key }) {
            val block = "[Page $pageNum]\n$body\n\n"
            if (sb.length + block.length > maxChars) {
                val remaining = (maxChars - sb.length).coerceAtLeast(0)
                if (remaining > 40) sb.append(block.take(remaining))
                break
            }
            sb.append(block)
        }
        return sb.toString().trim()
    }

    fun inferSubjectFromContent(title: String, extractedText: String): String {
        val sample = "$title ${extractedText.take(1500)}"
        val codeMatch = Regex("\\b([A-Za-z]{2,4}\\s?\\d{3})\\b").find(sample)
        if (codeMatch != null) return codeMatch.groupValues[1].uppercase().replace(Regex("\\s+"), " ")
        val lower = sample.lowercase()
        return when {
            lower.contains("thermodynamic") || lower.contains("carnot") || lower.contains("enthalpy") -> "Thermodynamics"
            lower.contains("fluid") || lower.contains("bernoulli") || lower.contains("viscosity") -> "Fluid Mechanics"
            lower.contains("calculus") || lower.contains("differential") || lower.contains("matrix") -> "Mathematics"
            lower.contains("algorithm") || lower.contains("database") || lower.contains("python") || lower.contains("java") -> "Computer Science"
            lower.contains("organic") || lower.contains("molecule") || lower.contains("stoichiometry") -> "Chemistry"
            lower.contains("cell") || lower.contains("dna") || lower.contains("photosynthesis") -> "Biology"
            lower.contains("electrostatic") || lower.contains("gauss") || lower.contains("quantum") -> "Physics"
            lower.contains("contract") || lower.contains("history") || lower.contains("economics") -> "General Studies"
            else -> title.replace(Regex("[_-]+"), " ").trim().take(28).ifBlank { "Uploaded Document" }
        }
    }

    private fun inflateSafely(compressed: ByteArray): ByteArray? {
        return runCatching {
            InflaterInputStream(ByteArrayInputStream(compressed)).use { inf ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var total = 0
                while (true) {
                    val read = inf.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > 2_000_000) break
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }
        }.getOrNull()
    }

    private fun parseTextOperators(stream: String): String {
        val out = StringBuilder()
        var i = 0
        val n = stream.length
        while (i < n) {
            val ch = stream[i]
            when {
                ch == '(' -> {
                    val (decoded, nextIdx) = readLiteralString(stream, i)
                    if (decoded.isNotEmpty()) out.append(decoded)
                    i = nextIdx
                }
                ch == '<' && (i + 1 < n && stream[i + 1] != '<') -> {
                    val end = stream.indexOf('>', i + 1)
                    if (end > i) {
                        val hex = stream.substring(i + 1, end).replace(Regex("\\s"), "")
                        out.append(decodeHexString(hex))
                        i = end + 1
                    } else {
                        i++
                    }
                }
                stream.startsWith("TD", i) || stream.startsWith("Td", i) ||
                    stream.startsWith("T*", i) || stream.startsWith("ET", i) -> {
                    if (out.isNotEmpty() && out.last() != '\n') out.append('\n')
                    i += 2
                }
                stream.startsWith("TJ", i) || stream.startsWith("Tj", i) -> {
                    if (out.isNotEmpty() && !out.last().isWhitespace()) out.append(' ')
                    i += 2
                }
                else -> i++
            }
        }
        return out.toString()
            .replace(Regex(" +\\n"), "\n")
            .replace(Regex(" {2,}"), " ")
            .trim()
    }

    private fun readLiteralString(src: String, openParenIndex: Int): Pair<String, Int> {
        val sb = StringBuilder()
        var depth = 1
        var i = openParenIndex + 1
        val n = src.length
        while (i < n && depth > 0) {
            val c = src[i]
            if (c == '\\' && i + 1 < n) {
                val next = src[i + 1]
                when (next) {
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append(' '); i += 2 }
                    't' -> { sb.append(' '); i += 2 }
                    'b' -> { i += 2 }
                    'f' -> { sb.append('\n'); i += 2 }
                    '(', ')', '\\' -> { sb.append(next); i += 2 }
                    in '0'..'7' -> {
                        var octEnd = i + 1
                        while (octEnd < n && octEnd < i + 4 && src[octEnd] in '0'..'7') octEnd++
                        val code = src.substring(i + 1, octEnd).toIntOrNull(8) ?: 32
                        if (code in 32..126 || code in 160..255) sb.append(code.toChar())
                        i = octEnd
                    }
                    else -> { sb.append(next); i += 2 }
                }
            } else if (c == '(') {
                depth++
                sb.append(c)
                i++
            } else if (c == ')') {
                depth--
                if (depth > 0) sb.append(c)
                i++
            } else {
                if (c.code in 32..126 || c == '\n' || c.code >= 160) sb.append(c)
                i++
            }
        }
        return sb.toString() to i
    }

    private fun decodeHexString(hex: String): String {
        if (hex.length < 2) return ""
        val padded = if (hex.length % 2 != 0) "${hex}0" else hex
        val bytes = ByteArray(padded.length / 2) { idx ->
            padded.substring(idx * 2, idx * 2 + 2).toIntOrNull(16)?.toByte() ?: 32
        }
        return if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
        } else {
            buildString {
                bytes.forEach { b ->
                    val u = b.toInt() and 0xFF
                    if (u in 32..126 || u == 10 || u >= 160) append(u.toChar())
                }
            }
        }
    }
}

class JarvisPdfManager(private val context: Context) {

    private val pdfDir: File by lazy {
        File(context.filesDir, "jarvis_pdfs").apply { if (!exists()) mkdirs() }
    }

    private val attachmentsDir: File by lazy {
        File(context.filesDir, "jarvis_attachments").apply { if (!exists()) mkdirs() }
    }

    fun extractTextByPage(filePath: String, maxPages: Int = 30): Map<Int, String> {
        val file = File(filePath)
        if (!file.exists()) return emptyMap()
        return runCatching {
            JarvisPdfTextExtractor.extractTextByPageFromBytes(file.readBytes(), maxPages = maxPages)
        }.getOrDefault(emptyMap())
    }

    fun extractFullPdfContent(filePath: String, maxChars: Int = 16000): String {
        val pages = extractTextByPage(filePath, maxPages = 30)
        return JarvisPdfTextExtractor.formatPagesAsTaggedContent(pages, maxChars = maxChars)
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

        val nativeResult = runCatching {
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
                var drewOnPage = false
                while (currentLine < totalLines) {
                    val lineTop = fullLayout.getLineTop(currentLine)
                    val lineBottom = fullLayout.getLineBottom(currentLine)
                    val lineHeight = (lineBottom - lineTop).coerceAtLeast(14)
                    if (drewOnPage && yCursor + lineHeight > bottomLimit) {
                        break
                    }
                    val start = fullLayout.getLineStart(currentLine)
                    val end = fullLayout.getLineEnd(currentLine)
                    val lineStr = cleanBody.substring(start, end).trimEnd('\n', '\r')
                    val baseline = yCursor - fullLayout.getLineAscent(currentLine)
                    canvas.drawText(lineStr, margin, baseline, bodyPaint)
                    yCursor += lineHeight + 2f
                    currentLine++
                    drewOnPage = true
                }

                canvas.drawText(
                    "Generated by J.A.R.V.I.S. • Page $pageNumber",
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
            if (outFile.exists() && outFile.length() > 150L) {
                (pageNumber - 1).coerceAtLeast(1)
            } else {
                0
            }
        }.getOrDefault(0)

        val finalPages = if (nativeResult > 0) {
            nativeResult
        } else {
            writeFallbackPdfDocument(outFile, title, subtitle, cleanBody)
        }

        return ImportedPdfResult(
            id = id,
            title = title.take(90),
            filePath = outFile.absolutePath,
            pageCount = finalPages.coerceAtLeast(1)
        )
    }

    private fun writeFallbackPdfDocument(
        outFile: File,
        title: String,
        subtitle: String,
        bodyText: String
    ): Int {
        fun escPdf(s: String): String = buildString {
            s.forEach { ch ->
                when (ch) {
                    '\\' -> append("\\\\")
                    '(' -> append("\\(")
                    ')' -> append("\\)")
                    in ' '..'~' -> append(ch)
                    else -> append(' ')
                }
            }
        }

        val allLines = mutableListOf<String>()
        allLines.add(title.take(80))
        if (subtitle.isNotBlank()) allLines.add(subtitle.take(88))
        allLines.add("-".repeat(48))
        bodyText.lines().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                allLines.add(" ")
            } else {
                var remaining = trimmed
                while (remaining.length > 82) {
                    val splitAt = remaining.lastIndexOf(' ', 82).let { if (it > 20) it else 82 }
                    allLines.add(remaining.substring(0, splitAt).trim())
                    remaining = remaining.substring(splitAt).trimStart()
                }
                if (remaining.isNotEmpty()) allLines.add(remaining)
            }
        }

        val linesPerPage = 42
        val pageChunks = allLines.chunked(linesPerPage).ifEmpty { listOf(listOf(title)) }
        val streamContents = pageChunks.mapIndexed { pageIdx, lines ->
            buildString {
                append("BT\n/F1 11 Tf\n48 790 Td\n16 TL\n")
                lines.forEach { ln ->
                    append("(${escPdf(ln)}) Tj T*\n")
                }
                append("(Generated by J.A.R.V.I.S. Page ${pageIdx + 1}) Tj\nET\n")
            }
        }

        val pageCount = streamContents.size
        // Object numbers: 1=Catalog, 2=Pages, 3=Font, then pairs (PageObj, ContentObj)
        val objects = mutableListOf<String>()
        val pageObjIds = (0 until pageCount).map { 4 + it * 2 }
        objects.add("<< /Type /Catalog /Pages 2 0 R >>")
        objects.add("<< /Type /Pages /Kids [${pageObjIds.joinToString(" ") { "$it 0 R" }}] /Count $pageCount >>")
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")
        streamContents.forEachIndexed { idx, stream ->
            val contentObjId = 4 + idx * 2 + 1
            objects.add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 3 0 R >> >> /Contents $contentObjId 0 R >>")
            val streamBytes = stream.toByteArray(StandardCharsets.ISO_8859_1)
            objects.add("<< /Length ${streamBytes.size} >>\nstream\n$stream\nendstream")
        }

        val out = ByteArrayOutputStream()
        out.write("%PDF-1.4\n".toByteArray(StandardCharsets.ISO_8859_1))
        val offsets = mutableListOf<Int>()
        objects.forEachIndexed { idx, objBody ->
            offsets.add(out.size())
            out.write("${idx + 1} 0 obj\n$objBody\nendobj\n".toByteArray(StandardCharsets.ISO_8859_1))
        }
        val xrefStart = out.size()
        val xrefHeader = "xref\n0 ${objects.size + 1}\n0000000000 65535 f \n"
        out.write(xrefHeader.toByteArray(StandardCharsets.ISO_8859_1))
        offsets.forEach { off ->
            out.write(String.format(Locale.US, "%010d 00000 n \n", off).toByteArray(StandardCharsets.ISO_8859_1))
        }
        val trailer = "trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefStart\n%%EOF\n"
        out.write(trailer.toByteArray(StandardCharsets.ISO_8859_1))
        outFile.parentFile?.mkdirs()
        outFile.writeBytes(out.toByteArray())
        return pageCount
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
     * Persists a user-attached image or note snapshot inside app filesDir/jarvis_attachments
     * so chat & Study attachment thumbnails remain viewable and zoomable across app restarts.
     */
    fun saveAttachmentBitmap(bitmap: Bitmap, prefix: String = "att"): File {
        val id = UUID.randomUUID().toString().take(10)
        val outFile = File(attachmentsDir, "${prefix}_$id.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 92, fos)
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
            .ifBlank { "Designed with precision in J.A.R.V.I.S. Studio." }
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
