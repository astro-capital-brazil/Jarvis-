package com.example.ui

import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.diagnostics.DiagLineStatus
import com.example.diagnostics.DiagLogLine
import com.example.diagnostics.JarvisStepNotifier
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

enum class DiagFilter(val label: String) {
    ALL("All"),
    CRASH("Crashed"),
    WARN("Warnings"),
    PASS("Passed")
}

@Composable
fun JarvisHomeScreen(
    isListening: Boolean,
    isSpeaking: Boolean,
    rmsLevel: Float,
    partialTranscript: String,
    lastVoiceMessage: String?,
    diagLines: List<DiagLogLine>,
    isScanning: Boolean,
    onVoiceButtonClick: () -> Unit,
    onRescanClick: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var selectedFilter by remember { mutableStateOf(DiagFilter.ALL) }

    val passCount = remember(diagLines) { diagLines.count { it.status == DiagLineStatus.PASS } }
    val warnCount = remember(diagLines) { diagLines.count { it.status == DiagLineStatus.WARN } }
    val crashCount = remember(diagLines) { diagLines.count { it.status == DiagLineStatus.CRASH } }

    val filteredLines = remember(diagLines, selectedFilter) {
        when (selectedFilter) {
            DiagFilter.ALL -> diagLines
            DiagFilter.CRASH -> diagLines.filter { it.status == DiagLineStatus.CRASH }
            DiagFilter.WARN -> diagLines.filter { it.status == DiagLineStatus.WARN }
            DiagFilter.PASS -> diagLines.filter { it.status == DiagLineStatus.PASS }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(ObsidianBlack, Color(0xFF0A1424), ObsidianBlack)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.Center)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Status Header
            Surface(
                color = HudSurface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, HudSurfaceBorder),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "J.A.R.V.I.S.",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.4.sp
                            ),
                            color = ArcCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Step 1 Home • v${BuildConfig.VERSION_NAME} • Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(EmeraldOnline.copy(alpha = 0.14f))
                            .border(1.dp, EmeraldOnline.copy(alpha = 0.45f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = "Crash Guard Active",
                            tint = EmeraldOnline,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Crash Guard",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldOnline,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Orb + Voice Button Card (Step 1 Core Home)
            Surface(
                color = HudSurface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.38f)),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(136.dp)
                            .testTag("jarvis_home_orb"),
                        contentAlignment = Alignment.Center
                    ) {
                        ArcReactorOrb(
                            isListening = isListening,
                            isSpeaking = isSpeaking,
                            isThinking = false,
                            rmsLevel = rmsLevel,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    val statusLabel = when {
                        isListening -> "LISTENING..."
                        isSpeaking -> "SPEAKING..."
                        else -> "JARVIS HOME READY"
                    }
                    val statusColor = when {
                        isListening -> StarkGold
                        isSpeaking -> EmeraldOnline
                        else -> ArcCyan
                    }
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.titleSmall.copy(letterSpacing = 1.5.sp),
                        color = statusColor,
                        fontWeight = FontWeight.Bold
                    )

                    val transcriptDisplay = when {
                        partialTranscript.isNotBlank() -> partialTranscript
                        !lastVoiceMessage.isNullOrBlank() -> lastVoiceMessage
                        else -> null
                    }
                    AnimatedVisibility(visible = transcriptDisplay != null) {
                        if (transcriptDisplay != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(HudSurfaceElevated)
                                    .border(1.dp, HudSurfaceBorder, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = transcriptDisplay,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = onVoiceButtonClick,
                        shape = RoundedCornerShape(16.dp),
                        color = if (isListening) StarkGold else ArcCyan,
                        contentColor = ObsidianBlack,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("hey_jarvis_mic_button")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                                contentDescription = if (isListening) "Stop listening" else "Start voice command"
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isListening) "Listening... Tap to Stop" else "Hey Jarvis",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }

            // Live Diagnostic Notifier Panel (all successful + crashed lines)
            Surface(
                color = HudSurface.copy(alpha = 0.96f),
                border = BorderStroke(
                    1.dp,
                    if (crashCount > 0) AlertCrimson.copy(alpha = 0.65f) else HudSurfaceBorder
                ),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("diagnostic_notifier_panel")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "LIVE DIAGNOSTIC NOTIFIER",
                                style = MaterialTheme.typography.titleSmall,
                                color = ArcCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isScanning) {
                                    "Scanning features on Android ${Build.VERSION.RELEASE}..."
                                } else {
                                    "$passCount OK • $warnCount WARN • $crashCount CRASH"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    crashCount > 0 -> AlertCrimson
                                    warnCount > 0 -> StarkGold
                                    else -> EmeraldOnline
                                }
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = onRescanClick,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.7f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("diag_rescan_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Re-scan features",
                                    tint = ArcCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Scan", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                            }

                            OutlinedButton(
                                onClick = {
                                    val report = JarvisStepNotifier.formatFullReport()
                                    clipboard.setText(AnnotatedString(report))
                                    Toast.makeText(context, "Diagnostic log copied", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.7f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = StarkGold),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("diag_copy_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = "Copy all diagnostic lines",
                                    tint = StarkGold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Copy", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                            }
                        }
                    }

                    // Filter Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DiagFilter.values().forEach { filter ->
                            val active = selectedFilter == filter
                            val count = when (filter) {
                                DiagFilter.ALL -> diagLines.size
                                DiagFilter.CRASH -> crashCount
                                DiagFilter.WARN -> warnCount
                                DiagFilter.PASS -> passCount
                            }
                            val accent = when (filter) {
                                DiagFilter.ALL -> ArcCyan
                                DiagFilter.CRASH -> AlertCrimson
                                DiagFilter.WARN -> StarkGold
                                DiagFilter.PASS -> EmeraldOnline
                            }
                            Surface(
                                onClick = { selectedFilter = filter },
                                shape = RoundedCornerShape(50),
                                color = if (active) accent.copy(alpha = 0.2f) else HudSurfaceElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (active) accent else HudSurfaceBorder
                                ),
                                modifier = Modifier.testTag("diag_filter_${filter.name.lowercase()}")
                            ) {
                                Text(
                                    text = "${filter.label} ($count)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) accent else TextSecondary,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    // Live Feed of Success & Crashed Lines
                    if (filteredLines.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No ${selectedFilter.label.lowercase()} lines recorded.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .testTag("diag_lines_list"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filteredLines, key = { it.id }) { line ->
                                DiagLogRow(line)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagLogRow(line: DiagLogLine) {
    val accentColor = when (line.status) {
        DiagLineStatus.PASS -> EmeraldOnline
        DiagLineStatus.WARN -> StarkGold
        DiagLineStatus.CRASH -> AlertCrimson
    }
    val statusIcon = when (line.status) {
        DiagLineStatus.PASS -> Icons.Filled.CheckCircle
        DiagLineStatus.WARN -> Icons.Filled.WarningAmber
        DiagLineStatus.CRASH -> Icons.Filled.ErrorOutline
    }

    Surface(
        color = HudSurfaceElevated,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.42f)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = statusIcon,
                    contentDescription = line.status.badge,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${line.module} • ${line.step}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = line.status.badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = accentColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Text(
                text = line.detail,
                style = MaterialTheme.typography.bodySmall,
                color = if (line.status == DiagLineStatus.CRASH) Color(0xFFFFD6D6) else TextSecondary
            )

            if (!line.sourceLocation.isNullOrBlank()) {
                Text(
                    text = "At: ${line.sourceLocation}",
                    style = MaterialTheme.typography.labelSmall,
                    color = AlertCrimson
                )
            }

            if (!line.stackTrace.isNullOrBlank()) {
                Text(
                    text = line.stackTrace,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = TextMuted,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
