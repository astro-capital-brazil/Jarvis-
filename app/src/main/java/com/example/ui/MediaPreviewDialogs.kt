package com.example.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * Full-screen interactive pinch-to-zoom and pan image viewer dialog for attachments and generated artwork.
 */
@Composable
fun ZoomableImageViewerDialog(
    imagePath: String?,
    bitmapOrNull: Bitmap? = null,
    caption: String = "Image Preview",
    onDismiss: () -> Unit,
    onSaveToGallery: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onRefine: (() -> Unit)? = null
) {
    val loadedBitmap = remember(imagePath, bitmapOrNull) {
        bitmapOrNull ?: imagePath?.takeIf { it.isNotBlank() }?.let { path ->
            runCatching {
                val f = File(path)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
            }.getOrNull()
        }
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("zoomable_image_viewer_dialog")
        ) {
            if (loadedBitmap != null) {
                Image(
                    bitmap = loadedBitmap.asImageBitmap(),
                    contentDescription = caption,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.2f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.5f
                                    }
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 5f)
                                scale = nextScale
                                offset = if (nextScale <= 1.02f) {
                                    Offset.Zero
                                } else {
                                    val maxOffset = 900f * (nextScale - 1f)
                                    Offset(
                                        x = (offset.x + pan.x).coerceIn(-maxOffset, maxOffset),
                                        y = (offset.y + pan.y).coerceIn(-maxOffset, maxOffset)
                                    )
                                }
                            }
                        }
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                )
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Image file unavailable",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = imagePath.orEmpty().ifBlank { "No path specified" },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }

            // Top overlay bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Pinch or double-tap to zoom • ${((scale * 10f).roundToInt() / 10f)}x",
                        style = MaterialTheme.typography.labelSmall,
                        color = ArcCyan
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(HudSurface.copy(alpha = 0.8f))
                        .testTag("zoomable_image_close_btn")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close Image Viewer", tint = Color.White)
                }
            }

            // Bottom action controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (scale > 1.05f) {
                    OutlinedButton(
                        onClick = {
                            scale = 1f
                            offset = Offset.Zero
                        },
                        border = BorderStroke(1.dp, HudSurfaceBorder)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Reset Zoom", tint = TextPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Reset", color = TextPrimary, style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (onSaveToGallery != null) {
                    Button(
                        onClick = onSaveToGallery,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline, contentColor = ObsidianBlack),
                        modifier = Modifier.testTag("zoomable_image_save_btn")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Save", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
                if (onRefine != null) {
                    Button(
                        onClick = {
                            onDismiss()
                            onRefine()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = ObsidianBlack),
                        modifier = Modifier.testTag("zoomable_image_refine_btn")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Refine", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
                if (onShare != null) {
                    OutlinedButton(
                        onClick = onShare,
                        border = BorderStroke(1.dp, ArcCyan),
                        modifier = Modifier.testTag("zoomable_image_share_btn")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Share", color = ArcCyan, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Full-screen in-app PDF & Document Preview dialog with page-by-page PdfRenderer rendering and text fallback.
 */
@Composable
fun DocumentPreviewDialog(
    filePath: String?,
    title: String = "Document Preview",
    fallbackText: String = "",
    onDismiss: () -> Unit,
    onShare: (() -> Unit)? = null,
    onAskAboutDocument: (() -> Unit)? = null
) {
    var pageCount by remember(filePath) { mutableIntStateOf(0) }
    var currentPageIndex by remember(filePath) { mutableIntStateOf(0) }
    var currentPageBitmap by remember(filePath) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(filePath) { mutableStateOf(true) }
    var textFallbackContent by remember(filePath) { mutableStateOf<String?>(null) }
    var zoomScale by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(filePath, currentPageIndex) {
        isLoading = true
        val path = filePath?.trim().orEmpty()
        val file = if (path.isNotBlank()) File(path) else null
        if (file == null || !file.exists()) {
            textFallbackContent = fallbackText.ifBlank { "Document file not found locally ($path)." }
            pageCount = 0
            currentPageBitmap = null
            isLoading = false
            return@LaunchedEffect
        }

        if (!path.endsWith(".pdf", ignoreCase = true)) {
            val txt = withContext(Dispatchers.IO) {
                runCatching { file.readText() }.getOrDefault(fallbackText)
            }
            textFallbackContent = txt.ifBlank { fallbackText.ifBlank { "Empty document." } }
            pageCount = 0
            currentPageBitmap = null
            isLoading = false
            return@LaunchedEffect
        }

        val rendered = withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val total = renderer.pageCount
                        if (total <= 0) return@use Pair(0, null)
                        val clamped = currentPageIndex.coerceIn(0, total - 1)
                        renderer.openPage(clamped).use { page ->
                            val targetW = (page.width * 2).coerceIn(720, 1600)
                            val targetH = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetW).toInt()
                                .coerceIn(480, 2400)
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            val canvas = android.graphics.Canvas(bmp)
                            canvas.drawColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            Pair(total, bmp)
                        }
                    }
                }
            }.getOrNull()
        }

        if (rendered != null && rendered.second != null) {
            pageCount = rendered.first
            currentPageBitmap = rendered.second
            textFallbackContent = null
        } else {
            pageCount = 0
            currentPageBitmap = null
            textFallbackContent = fallbackText.ifBlank { "Unable to render PDF pages visually. File path: $path" }
        }
        isLoading = false
    }

    DisposableEffect(Unit) {
        onDispose {
            currentPageBitmap = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack)
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("document_preview_dialog")
        ) {
            // Header
            Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = StarkGold, modifier = Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sub = if (pageCount > 0) "Page ${currentPageIndex + 1} of $pageCount" else "Document View"
                        Text(text = sub, style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                    }
                    if (onAskAboutDocument != null) {
                        IconButton(
                            onClick = {
                                onDismiss()
                                onAskAboutDocument()
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.QuestionAnswer, contentDescription = "Ask JARVIS about document", tint = ArcCyan)
                        }
                    }
                    if (onShare != null) {
                        IconButton(
                            onClick = onShare,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "Share Document", tint = EmeraldOnline)
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("document_preview_close_btn")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Document Viewer", tint = TextPrimary)
                    }
                }
            }

            // Document Canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color(0xFF0E1218))
            ) {
                when {
                    isLoading -> {
                        CircularProgressIndicator(
                            color = ArcCyan,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    currentPageBitmap != null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Image(
                                bitmap = currentPageBitmap!!.asImageBitmap(),
                                contentDescription = "$title page ${currentPageIndex + 1}",
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, HudSurfaceBorder, RoundedCornerShape(8.dp))
                                    .pointerInput(Unit) {
                                        detectTransformGestures { _, _, zoom, _ ->
                                            zoomScale = (zoomScale * zoom).coerceIn(1f, 3.5f)
                                        }
                                    }
                                    .graphicsLayer(
                                        scaleX = zoomScale,
                                        scaleY = zoomScale
                                    )
                            )
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp)
                        ) {
                            Surface(
                                color = HudSurfaceElevated,
                                border = BorderStroke(1.dp, HudSurfaceBorder),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                JarvisFormattedContent(
                                    text = textFallbackContent.orEmpty(),
                                    textColor = TextPrimary,
                                    linkColor = ArcCyan,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Page Controls when PDF has multiple pages
            if (pageCount > 1) {
                Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { if (currentPageIndex > 0) currentPageIndex-- },
                            enabled = currentPageIndex > 0,
                            border = BorderStroke(1.dp, HudSurfaceBorder)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous Page", tint = TextPrimary)
                            Text("Prev", color = TextPrimary)
                        }
                        Text(
                            text = "Page ${currentPageIndex + 1} / $pageCount",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedButton(
                            onClick = { if (currentPageIndex < pageCount - 1) currentPageIndex++ },
                            enabled = currentPageIndex < pageCount - 1,
                            border = BorderStroke(1.dp, HudSurfaceBorder)
                        ) {
                            Text("Next", color = TextPrimary)
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next Page", tint = TextPrimary)
                        }
                    }
                }
            }
        }
    }
}
