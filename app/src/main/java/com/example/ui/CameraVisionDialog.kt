package com.example.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.intelligence.EyesAndEarsStatus
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextSecondary
import java.util.concurrent.Executors

@Composable
fun CameraVisionDialog(
    hasCameraPermission: Boolean,
    hasMicPermission: Boolean = false,
    eyesAndEarsStatus: EyesAndEarsStatus = EyesAndEarsStatus(),
    onRequestCameraPermission: () -> Unit,
    onRequestMicPermission: () -> Unit = {},
    onToggleLiveVision: (Boolean) -> Unit = {},
    onAnalyzeLiveFrame: (Bitmap) -> Unit = {},
    onMeasureAmbientSound: () -> Unit = {},
    onDismiss: () -> Unit,
    onCaptured: (bitmap: Bitmap, asHandwrittenNote: Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var captureError by remember { mutableStateOf<String?>(null) }
    var isCapturing by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurface),
            border = BorderStroke(1.dp, ArcCyan),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "JARVIS LIVE CAMERAX VISION",
                        style = MaterialTheme.typography.titleSmall,
                        color = ArcCyan,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Camera", tint = Color.White)
                    }
                }

                if (!hasCameraPermission) {
                    Text(
                        text = "Camera permission is needed to snap notes, diagrams, and problems live.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Button(
                        onClick = onRequestCameraPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = ObsidianBlack),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Grant Camera Permission", fontWeight = FontWeight.Bold)
                    }
                } else {
                    var boundProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
                    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
                    DisposableEffect(Unit) {
                        onDispose {
                            onToggleLiveVision(false)
                            runCatching { boundProvider?.unbindAll() }
                            runCatching { analysisExecutor.shutdown() }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = eyesAndEarsStatus.liveCameraVisionActive,
                            onClick = { onToggleLiveVision(!eyesAndEarsStatus.liveCameraVisionActive) },
                            leadingIcon = { Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = {
                                Text(
                                    text = if (eyesAndEarsStatus.liveCameraVisionActive) "Live Sight ON (${eyesAndEarsStatus.liveFramesAnalyzed})" else "Live Sight Loop",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.testTag("camera_live_sight_toggle")
                        )
                        OutlinedButton(
                            onClick = {
                                if (hasMicPermission) onMeasureAmbientSound() else onRequestMicPermission()
                            },
                            border = BorderStroke(1.dp, StarkGold),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("camera_ambient_sound_btn")
                        ) {
                            Icon(Icons.Filled.GraphicEq, contentDescription = "Measure room sound", tint = StarkGold, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (hasMicPermission) "Check Sound" else "Allow Mic", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                        }
                    }

                    Surface(
                        color = ObsidianBlack.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, HudSurfaceBorder),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Ambient Sound: ${eyesAndEarsStatus.lastSoundSampleSummary}", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                            if (eyesAndEarsStatus.lastCameraSummary.isNotBlank()) {
                                Text("Live Sight: ${eyesAndEarsStatus.lastCameraSummary}", style = MaterialTheme.typography.bodySmall, color = EmeraldOnline)
                            }
                        }
                    }

                    AndroidView(
                        factory = { ctx ->
                            val previewView = PreviewView(ctx)
                            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                            cameraProviderFuture.addListener({
                                runCatching {
                                    val cameraProvider = cameraProviderFuture.get()
                                    boundProvider = cameraProvider
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    val capture = ImageCapture.Builder()
                                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                        .build()
                                    val analysis = ImageAnalysis.Builder()
                                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                                        .build().also { ia ->
                                            ia.setAnalyzer(analysisExecutor) { proxy ->
                                                runCatching {
                                                    val bmp = rgbaProxyToScaledBitmap(proxy)
                                                    if (bmp != null) onAnalyzeLiveFrame(bmp)
                                                }
                                                proxy.close()
                                            }
                                        }
                                    imageCapture = capture
                                    cameraProvider.unbindAll()
                                    cameraProvider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        capture,
                                        analysis
                                    )
                                }.onFailure { err ->
                                    captureError = "Camera preview error: ${err.localizedMessage}"
                                }
                            }, ContextCompat.getMainExecutor(ctx))
                            previewView
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(290.dp)
                            .testTag("camerax_preview_view")
                    )

                    if (!captureError.isNullOrBlank()) {
                        Text(captureError!!, style = MaterialTheme.typography.bodySmall, color = AlertCrimson)
                    }

                    fun takeSnapshot(asNote: Boolean) {
                        val cap = imageCapture ?: return
                        if (isCapturing) return
                        isCapturing = true
                        cap.takePicture(
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageCapturedCallback() {
                                override fun onCaptureSuccess(image: ImageProxy) {
                                    isCapturing = false
                                    val bmp = imageProxyToBitmap(image)
                                    image.close()
                                    if (bmp != null) {
                                        onCaptured(bmp, asNote)
                                    } else {
                                        captureError = "Failed decoding photo frame."
                                    }
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    isCapturing = false
                                    Log.e("CameraVisionDialog", "Capture failed", exception)
                                    captureError = "Capture error: ${exception.localizedMessage}"
                                }
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { takeSnapshot(asNote = false) },
                            enabled = !isCapturing,
                            colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Snap & Ask", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = { takeSnapshot(asNote = true) },
                            enabled = !isCapturing,
                            border = BorderStroke(1.dp, EmeraldOnline),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Filled.Description, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Note -> PDF", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                        }
                    }
                }
            }
        }
    }
}

private fun imageProxyToBitmap(image: ImageProxy): Bitmap? {
    return runCatching {
        val buffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val rotation = image.imageInfo.rotationDegrees
        if (rotation != 0) {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        } else {
            raw
        }
    }.getOrNull()
}

private fun rgbaProxyToScaledBitmap(image: ImageProxy): Bitmap? {
    return runCatching {
        val plane = image.planes.firstOrNull() ?: return null
        val bmp = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
        plane.buffer.rewind()
        bmp.copyPixelsFromBuffer(plane.buffer)
        Bitmap.createScaledBitmap(bmp, 480, (480f * bmp.height / bmp.width.coerceAtLeast(1)).toInt().coerceAtLeast(1), true)
    }.getOrNull()
}
