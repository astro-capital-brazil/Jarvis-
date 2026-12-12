package com.example.intelligence

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * System 12: Download & File Intelligence (Google Play Policy Compliant).
 * Indexes permitted app-vault directories (jarvis_pdfs, jarvis_creations, exports),
 * queries Android DownloadManager & scoped MediaStore.Downloads without broad storage permissions,
 * detects duplicate files via hash/signature, inspects file metadata, tracks storage usage,
 * and enforces explicit user approval before moving, renaming, or cleaning up files.
 */
data class IndexedFileRecord(
    val id: String,
    val name: String,
    val pathOrUri: String,
    val sourceScope: String, // VAULT_PDF, VAULT_CREATION, EXPORT, DOWNLOAD_MANAGER, MEDIASTORE_DOWNLOADS
    val mimeType: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val contentHash: String? = null,
    val suggestedFolder: String = "General"
)

data class DuplicateFileGroup(
    val signature: String,
    val reason: String,
    val files: List<IndexedFileRecord>,
    val reclaimableBytes: Long
)

data class FileOrganizationProposal(
    val id: String = UUID.randomUUID().toString(),
    val actionType: String, // MOVE, ORGANIZE_DUPLICATES, CLEANUP
    val targetFile: IndexedFileRecord,
    val proposedDestination: String,
    val rationale: String,
    val requiresUserApproval: Boolean = true,
    val status: String = "PENDING_APPROVAL"
)

data class StorageHealthSummary(
    val totalBytes: Long,
    val freeBytes: Long,
    val usedBytes: Long,
    val jarvisVaultBytes: Long,
    val indexedFileCount: Int,
    val duplicateGroupCount: Int
) {
    val freeMb: Long get() = freeBytes / (1024L * 1024L)
    val jarvisMb: Double get() = jarvisVaultBytes / (1024.0 * 1024.0)
}

class DownloadAndFileEngine(private val context: Context) {

    private val safPrefs by lazy {
        context.getSharedPreferences("jarvis_saf_tree_uris", Context.MODE_PRIVATE)
    }

    private var lastScanIds: Set<String> = emptySet()

    fun getPersistedSafTreeUris(): List<Uri> {
        val stored = safPrefs.getStringSet(KEY_SAF_TREES, emptySet()).orEmpty()
        return stored.mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }
    }

    fun persistSafTreeUri(treeUri: Uri): Boolean {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
        val current = safPrefs.getStringSet(KEY_SAF_TREES, emptySet()).orEmpty().toMutableSet()
        current.add(treeUri.toString())
        safPrefs.edit().putStringSet(KEY_SAF_TREES, current).apply()
        return true
    }

    fun removeSafTreeUri(treeUri: Uri) {
        val current = safPrefs.getStringSet(KEY_SAF_TREES, emptySet()).orEmpty().toMutableSet()
        current.remove(treeUri.toString())
        safPrefs.edit().putStringSet(KEY_SAF_TREES, current).apply()
        runCatching {
            context.contentResolver.releasePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
    }

    fun listSafDirectory(treeUri: Uri): List<IndexedFileRecord> {
        val out = mutableListOf<IndexedFileRecord>()
        runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val proj = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            )
            context.contentResolver.query(childrenUri, proj, null, null, null)?.use { c ->
                val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                while (c.moveToNext() && out.size < 120) {
                    val childId = if (idIdx >= 0) c.getString(idIdx).orEmpty() else continue
                    val name = if (nameIdx >= 0) c.getString(nameIdx).orEmpty().ifBlank { childId } else childId
                    val mime = if (mimeIdx >= 0) c.getString(mimeIdx).orEmpty().ifBlank { inferMimeType(name) } else inferMimeType(name)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val size = if (sizeIdx >= 0) c.getLong(sizeIdx).coerceAtLeast(0L) else 0L
                    val mod = if (modIdx >= 0) c.getLong(modIdx).coerceAtLeast(0L) else 0L
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    out.add(
                        IndexedFileRecord(
                            id = "saf:$docUri",
                            name = name,
                            pathOrUri = docUri.toString(),
                            sourceScope = "SAF_AUTHORIZED_TREE",
                            mimeType = mime,
                            sizeBytes = size,
                            lastModifiedMillis = mod,
                            suggestedFolder = categorizeFileName(name)
                        )
                    )
                }
            }
        }
        return out
    }

    fun readSafDocumentText(documentUri: Uri, maxChars: Int = 8000): String? {
        return runCatching {
            context.contentResolver.openInputStream(documentUri)?.bufferedReader()?.use { reader ->
                val text = reader.readText()
                if (text.length > maxChars) text.take(maxChars) else text
            }
        }.getOrNull()
    }

    fun createSafDocument(
        treeUri: Uri,
        mimeType: String,
        displayName: String,
        textContent: String? = null
    ): Uri? {
        return runCatching {
            val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            val createdUri = DocumentsContract.createDocument(context.contentResolver, parentDocUri, mimeType, displayName)
                ?: return null
            if (!textContent.isNullOrEmpty()) {
                context.contentResolver.openOutputStream(createdUri)?.use { out ->
                    out.write(textContent.toByteArray(Charsets.UTF_8))
                }
            }
            createdUri
        }.getOrNull()
    }

    fun copyDocumentToSafTree(
        sourceUri: Uri,
        targetTreeUri: Uri,
        displayName: String,
        mimeType: String = inferMimeType(displayName)
    ): Uri? {
        val created = createSafDocument(targetTreeUri, mimeType, displayName, null) ?: return null
        val copied = runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                context.contentResolver.openOutputStream(created)?.use { output ->
                    input.copyTo(output)
                }
            }
            true
        }.getOrDefault(false)
        return if (copied) created else null
    }

    fun renameSafDocument(
        documentUri: Uri,
        newDisplayName: String,
        approvedByUser: Boolean
    ): Pair<Boolean, Uri?> {
        if (!approvedByUser || newDisplayName.isBlank()) return false to null
        return runCatching {
            val renamed = DocumentsContract.renameDocument(context.contentResolver, documentUri, newDisplayName.trim())
            (renamed != null) to renamed
        }.getOrDefault(false to null)
    }

    fun deleteSafDocument(documentUri: Uri, approvedByUser: Boolean): Boolean {
        if (!approvedByUser) return false
        return runCatching {
            DocumentsContract.deleteDocument(context.contentResolver, documentUri)
        }.getOrDefault(false)
    }

    fun getShareableFileUri(pathOrUri: String): Uri? {
        if (pathOrUri.startsWith("content://", ignoreCase = true)) {
            return runCatching { Uri.parse(pathOrUri) }.getOrNull()
        }
        val file = File(pathOrUri)
        if (!file.exists()) return null
        val authority = "${context.packageName}.fileprovider"
        return try {
            FileProvider.getUriForFile(context, authority, file)
        } catch (_: IllegalArgumentException) {
            // In multi-suite Robolectric runs, FileProvider's static sCache can retain a previous Application's filesDir.
            runCatching {
                val field = FileProvider::class.java.getDeclaredField("sCache")
                field.isAccessible = true
                @Suppress("UNCHECKED_CAST")
                val cache = field.get(null) as? MutableMap<String, *>
                cache?.remove(authority)
                FileProvider.getUriForFile(context, authority, file)
            }.getOrNull()
        } catch (_: Throwable) {
            null
        }
    }

    fun scanAllPermittedFiles(): List<IndexedFileRecord> {
        val records = mutableListOf<IndexedFileRecord>()
        scanLocalDirectory(File(context.filesDir, "jarvis_pdfs"), "VAULT_PDF", records)
        scanLocalDirectory(File(context.filesDir, "jarvis_creations"), "VAULT_CREATION", records)
        scanLocalDirectory(File(context.filesDir, "jarvis_exports"), "EXPORT", records)
        scanLocalDirectory(File(context.filesDir, "jarvis_sandbox"), "SANDBOX", records)
        getPersistedSafTreeUris().forEach { treeUri ->
            records.addAll(listSafDirectory(treeUri))
        }
        scanMediaStoreDownloads(records)
        scanDownloadManagerEntries(records)
        return records.sortedByDescending { it.lastModifiedMillis }
    }

    /**
     * Detects newly appeared downloads/files since the previous background scan.
     */
    fun scanNewDownloadsDelta(): List<IndexedFileRecord> {
        val all = scanAllPermittedFiles()
        val currentIds = all.map { it.id }.toSet()
        val newOnes = if (lastScanIds.isEmpty()) emptyList() else all.filter { it.id !in lastScanIds }
        lastScanIds = currentIds
        return newOnes
    }

    fun searchFiles(query: String, scopeFilter: String? = null): List<IndexedFileRecord> {
        val q = query.trim().lowercase(Locale.ROOT)
        val all = scanAllPermittedFiles()
        return all.filter { rec ->
            (scopeFilter == null || rec.sourceScope.equals(scopeFilter, ignoreCase = true)) &&
                (q.isBlank() ||
                    rec.name.lowercase(Locale.ROOT).contains(q) ||
                    rec.suggestedFolder.lowercase(Locale.ROOT).contains(q) ||
                    rec.mimeType.lowercase(Locale.ROOT).contains(q))
        }
    }

    fun findDuplicates(files: List<IndexedFileRecord> = scanAllPermittedFiles()): List<DuplicateFileGroup> {
        val groups = mutableListOf<DuplicateFileGroup>()
        val hashGroups = files.filter { !it.contentHash.isNullOrBlank() && it.sizeBytes > 0L }
            .groupBy { it.contentHash!! }
            .filter { it.value.size > 1 }
        hashGroups.forEach { (hash, items) ->
            val sorted = items.sortedByDescending { it.lastModifiedMillis }
            val reclaimable = sorted.drop(1).sumOf { it.sizeBytes }
            groups.add(
                DuplicateFileGroup(
                    signature = hash,
                    reason = "Identical SHA-256 content hash (${sorted.size} copies)",
                    files = sorted,
                    reclaimableBytes = reclaimable
                )
            )
        }

        val hashedIds = hashGroups.values.flatten().map { it.id }.toSet()
        files.filter { it.id !in hashedIds && it.sizeBytes > 0L }
            .groupBy { "${normalizeNameForDupCheck(it.name)}|${it.sizeBytes}" }
            .filter { it.value.size > 1 }
            .forEach { (sig, items) ->
                val sorted = items.sortedByDescending { it.lastModifiedMillis }
                groups.add(
                    DuplicateFileGroup(
                        signature = sig,
                        reason = "Matching normalized name & exact byte size (${sorted.size} copies)",
                        files = sorted,
                        reclaimableBytes = sorted.drop(1).sumOf { it.sizeBytes }
                    )
                )
            }
        return groups
    }

    fun buildOrganizationProposals(files: List<IndexedFileRecord> = scanAllPermittedFiles()): List<FileOrganizationProposal> {
        val proposals = mutableListOf<FileOrganizationProposal>()
        findDuplicates(files).forEach { dup ->
            dup.files.drop(1).forEach { extraCopy ->
                proposals.add(
                    FileOrganizationProposal(
                        actionType = "CLEANUP",
                        targetFile = extraCopy,
                        proposedDestination = "Remove duplicate copy (keep newest: ${dup.files.first().name})",
                        rationale = "${dup.reason} — frees ${formatBytes(extraCopy.sizeBytes)}",
                        requiresUserApproval = true
                    )
                )
            }
        }
        files.filter { it.sourceScope == "VAULT_CREATION" || it.sourceScope == "EXPORT" }.take(8).forEach { file ->
            val targetSubdir = file.suggestedFolder
            if (!file.pathOrUri.contains("/$targetSubdir/")) {
                proposals.add(
                    FileOrganizationProposal(
                        actionType = "MOVE",
                        targetFile = file,
                        proposedDestination = "organized/$targetSubdir/${file.name}",
                        rationale = "Organize by detected type/topic ($targetSubdir)",
                        requiresUserApproval = true
                    )
                )
            }
        }
        return proposals
    }

    /**
     * Executes an organization or cleanup proposal ONLY when explicitly approved by the user
     * and ONLY on app-owned vault files (never mutating external system files silently).
     */
    fun executeApprovedProposal(
        proposal: FileOrganizationProposal,
        approvedByUser: Boolean
    ): Pair<Boolean, String> {
        if (!approvedByUser) {
            return false to "Refused: Explicit user confirmation is required before moving or deleting \"${proposal.targetFile.name}\"."
        }
        val sourceFile = File(proposal.targetFile.pathOrUri)
        if (!sourceFile.exists() || !isInsideAppFiles(sourceFile)) {
            return false to "Cannot modify external/MediaStore file \"${proposal.targetFile.name}\" directly; open system Files app for external cleanup."
        }
        return when (proposal.actionType) {
            "CLEANUP" -> {
                val deleted = runCatching { sourceFile.delete() }.getOrDefault(false)
                if (deleted) {
                    true to "Removed approved duplicate \"${sourceFile.name}\"."
                } else {
                    false to "Failed to remove \"${sourceFile.name}\"."
                }
            }
            "MOVE" -> {
                val destRoot = File(context.filesDir, "jarvis_organized/${proposal.targetFile.suggestedFolder}").apply {
                    if (!exists()) mkdirs()
                }
                val dest = File(destRoot, sourceFile.name)
                if (dest.exists()) {
                    return false to "Target \"${dest.name}\" already exists; skipped overwrite cleanly."
                }
                val moved = runCatching {
                    sourceFile.copyTo(dest, overwrite = false)
                    sourceFile.delete()
                }.getOrDefault(false)
                if (moved) true to "Organized \"${sourceFile.name}\" into ${destRoot.name}/." else false to "Move failed cleanly."
            }
            else -> false to "Unknown file proposal action ${proposal.actionType}."
        }
    }

    fun inspectFileMetadata(record: IndexedFileRecord): String {
        val dateStr = SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.US).format(Date(record.lastModifiedMillis.coerceAtLeast(0L)))
        val hashLine = record.contentHash?.let { "\n• SHA-256: ${it.take(24)}..." }.orEmpty()
        return buildString {
            append("**File Metadata: ${record.name}**\n")
            append("• Scope: ${record.sourceScope}\n")
            append("• Size: ${formatBytes(record.sizeBytes)} (${record.sizeBytes} bytes)\n")
            append("• MIME / Type: ${record.mimeType}\n")
            append("• Modified: $dateStr\n")
            append("• Suggested Category: ${record.suggestedFolder}\n")
            append("• Location: ${record.pathOrUri}$hashLine")
        }
    }

    fun inspectStorageHealth(): StorageHealthSummary {
        val dataDir = runCatching { Environment.getDataDirectory() }.getOrElse { context.filesDir }
        val stat = StatFs(dataDir.path)
        val total = stat.totalBytes
        val free = stat.availableBytes
        val files = scanAllPermittedFiles()
        val vaultSize = files.filter { !it.sourceScope.contains("MEDIASTORE") && !it.sourceScope.contains("DOWNLOAD_MANAGER") }
            .sumOf { it.sizeBytes }
        val dups = findDuplicates(files)
        return StorageHealthSummary(
            totalBytes = total,
            freeBytes = free,
            usedBytes = (total - free).coerceAtLeast(0L),
            jarvisVaultBytes = vaultSize,
            indexedFileCount = files.size,
            duplicateGroupCount = dups.size
        )
    }

    private fun scanLocalDirectory(dir: File, scope: String, out: MutableList<IndexedFileRecord>) {
        if (!dir.exists() || !dir.isDirectory) return
        dir.listFiles()?.forEach { file ->
            if (file.isDirectory) {
                scanLocalDirectory(file, scope, out)
            } else if (file.isFile) {
                val hash = if (file.length() <= 15_000_000L) sha256OfFile(file) else null
                out.add(
                    IndexedFileRecord(
                        id = file.absolutePath,
                        name = file.name,
                        pathOrUri = file.absolutePath,
                        sourceScope = scope,
                        mimeType = inferMimeType(file.name),
                        sizeBytes = file.length(),
                        lastModifiedMillis = file.lastModified(),
                        contentHash = hash,
                        suggestedFolder = categorizeFileName(file.name)
                    )
                )
            }
        }
    }

    private fun scanMediaStoreDownloads(out: MutableList<IndexedFileRecord>) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        runCatching {
            val uri = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val proj = arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.MIME_TYPE,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_MODIFIED
            )
            context.contentResolver.query(uri, proj, null, null, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")?.use { c ->
                val idCol = c.getColumnIndex(MediaStore.MediaColumns._ID)
                val nameCol = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeCol = c.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val sizeCol = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val modCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                var count = 0
                while (c.moveToNext() && count < 60) {
                    count++
                    val id = if (idCol >= 0) c.getLong(idCol) else continue
                    val name = if (nameCol >= 0) c.getString(nameCol).orEmpty() else "download_$id"
                    val mime = if (mimeCol >= 0) c.getString(mimeCol).orEmpty().ifBlank { inferMimeType(name) } else inferMimeType(name)
                    val size = if (sizeCol >= 0) c.getLong(sizeCol) else 0L
                    val mod = if (modCol >= 0) c.getLong(modCol) * 1000L else 0L
                    val contentUri = android.content.ContentUris.withAppendedId(uri, id).toString()
                    out.add(
                        IndexedFileRecord(
                            id = "ms:$id",
                            name = name,
                            pathOrUri = contentUri,
                            sourceScope = "MEDIASTORE_DOWNLOADS",
                            mimeType = mime,
                            sizeBytes = size,
                            lastModifiedMillis = mod,
                            suggestedFolder = categorizeFileName(name)
                        )
                    )
                }
            }
        }
    }

    private fun scanDownloadManagerEntries(out: MutableList<IndexedFileRecord>) {
        runCatching {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return
            val existingNames = out.map { it.name.lowercase(Locale.ROOT) }.toSet()
            dm.query(DownloadManager.Query())?.use { c ->
                val idCol = c.getColumnIndex(DownloadManager.COLUMN_ID)
                val titleCol = c.getColumnIndex(DownloadManager.COLUMN_TITLE)
                val sizeCol = c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                val modCol = c.getColumnIndex(DownloadManager.COLUMN_LAST_MODIFIED_TIMESTAMP)
                val mimeCol = c.getColumnIndex(DownloadManager.COLUMN_MEDIA_TYPE)
                val uriCol = c.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
                var count = 0
                while (c.moveToNext() && count < 40) {
                    count++
                    val title = if (titleCol >= 0) c.getString(titleCol).orEmpty() else continue
                    if (title.isBlank() || title.lowercase(Locale.ROOT) in existingNames) continue
                    val dmId = if (idCol >= 0) c.getLong(idCol) else count.toLong()
                    out.add(
                        IndexedFileRecord(
                            id = "dm:$dmId",
                            name = title,
                            pathOrUri = if (uriCol >= 0) c.getString(uriCol).orEmpty() else "download://$dmId",
                            sourceScope = "DOWNLOAD_MANAGER",
                            mimeType = if (mimeCol >= 0) c.getString(mimeCol).orEmpty().ifBlank { inferMimeType(title) } else inferMimeType(title),
                            sizeBytes = if (sizeCol >= 0) c.getLong(sizeCol).coerceAtLeast(0L) else 0L,
                            lastModifiedMillis = if (modCol >= 0) c.getLong(modCol) else 0L,
                            suggestedFolder = categorizeFileName(title)
                        )
                    )
                }
            }
        }
    }

    private fun isInsideAppFiles(file: File): Boolean {
        val rootPath = runCatching { context.filesDir.canonicalPath }.getOrDefault(context.filesDir.absolutePath)
        val filePath = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        return filePath.startsWith(rootPath)
    }

    private fun sha256OfFile(file: File): String? {
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(8192)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    md.update(buf, 0, read)
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    companion object {
        fun categorizeFileName(name: String): String {
            val lower = name.lowercase(Locale.ROOT)
            return when {
                lower.endsWith(".pdf") || lower.endsWith(".docx") || lower.endsWith(".md") || lower.endsWith(".txt") -> "Documents"
                lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp") -> "Images_Design"
                lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".wav") || lower.endsWith(".mp4") -> "Media"
                lower.endsWith(".apk") || lower.endsWith(".zip") || lower.endsWith(".exe") -> "Installers_Archives"
                lower.endsWith(".kt") || lower.endsWith(".py") || lower.endsWith(".ts") || lower.endsWith(".json") || lower.endsWith(".sql") -> "Code_Config"
                else -> "General"
            }
        }

        fun inferMimeType(name: String): String {
            val lower = name.lowercase(Locale.ROOT)
            return when {
                lower.endsWith(".pdf") -> "application/pdf"
                lower.endsWith(".png") -> "image/png"
                lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
                lower.endsWith(".md") -> "text/markdown"
                lower.endsWith(".html") -> "text/html"
                lower.endsWith(".txt") -> "text/plain"
                lower.endsWith(".json") -> "application/json"
                lower.endsWith(".apk") -> "application/vnd.android.package-archive"
                else -> "application/octet-stream"
            }
        }

        fun normalizeNameForDupCheck(name: String): String {
            return name.lowercase(Locale.ROOT)
                .replace(Regex("\\(\\d+\\)"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        fun formatBytes(bytes: Long): String {
            return when {
                bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
                bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
                bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
                else -> "$bytes B"
            }
        }

        private const val KEY_SAF_TREES = "persisted_tree_uris"
    }
}
