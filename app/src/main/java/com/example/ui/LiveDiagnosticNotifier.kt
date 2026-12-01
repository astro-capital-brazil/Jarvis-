package com.example.ui

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.diagnostics.DiagLineStatus
import com.example.diagnostics.DiagLogLine
import com.example.diagnostics.JarvisStepCompatibilityProbe
import com.example.diagnostics.JarvisStepNotifier
import com.example.diagnostics.ModuleDiagSummary
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveDiagnosticNotifierBanner(
    modifier: Modifier = Modifier,
    onRescanClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val appContext = context.applicationContext ?: context
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val diagLines by JarvisStepNotifier.lines.collectAsStateWithLifecycle()
    var showSheet by remember { mutableStateOf(false) }
    var isScanning by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf(DiagFilter.ALL) }

    val passCount = remember(diagLines) { diagLines.count { it.status == DiagLineStatus.PASS } }
    val warnCount = remember(diagLines) { diagLines.count { it.status == DiagLineStatus.WARN } }
    val crashCount = remember(diagLines) { diagLines.count { it.status == DiagLineStatus.CRASH } }

    val moduleSummaries = remember(diagLines) { JarvisStepNotifier.moduleSummaries(diagLines) }
    val fbSummary = remember(moduleSummaries) { moduleSummaries.firstOrNull { it.module == "Firebase" } }
    val supaSummary = remember(moduleSummaries) { moduleSummaries.firstOrNull { it.module == "Supabase" } }
    val latestLine = diagLines.lastOrNull()

    val triggerScan: () -> Unit = {
        if (onRescanClick != null) {
            onRescanClick()
        } else if (!isScanning) {
            scope.launch {
                isScanning = true
                withContext(Dispatchers.Default) {
                    JarvisStepCompatibilityProbe.runFullDeviceAndFeatureScan(appContext)
                }
                JarvisStepNotifier.postSystemSummaryNotification(appContext)
                isScanning = false
            }
        }
    }

    val barBorderColor = when {
        crashCount > 0 -> AlertCrimson.copy(alpha = 0.78f)
        warnCount > 0 -> StarkGold.copy(alpha = 0.52f)
        else -> EmeraldOnline.copy(alpha = 0.45f)
    }

    Surface(
        onClick = { showSheet = true },
        color = HudSurface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, barBorderColor),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("diag_notifier_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Security,
                    contentDescription = "Live Diagnostic Notifier",
                    tint = if (crashCount > 0) AlertCrimson else ArcCyan,
                    modifier = Modifier.size(15.dp)
                )

                Text(
                    text = "$passCount OK • $warnCount WARN • $crashCount CRASH",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    fontWeight = FontWeight.Bold,
                    color = when {
                        crashCount > 0 -> AlertCrimson
                        warnCount > 0 -> StarkGold
                        else -> EmeraldOnline
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                ModuleStatusChip(prefix = "FB", summary = fbSummary)
                ModuleStatusChip(prefix = "SUPA", summary = supaSummary)

                Surface(
                    onClick = triggerScan,
                    color = ArcCyan.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("diag_rescan_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Re-scan diagnostics",
                            tint = ArcCyan,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (isScanning) "..." else "Scan",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = ArcCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Surface(
                    onClick = {
                        clipboard.setText(AnnotatedString(JarvisStepNotifier.formatFullReport()))
                        Toast.makeText(context, "Diagnostic log copied", Toast.LENGTH_SHORT).show()
                    },
                    color = StarkGold.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("diag_copy_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Copy diagnostics",
                            tint = StarkGold,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Copy",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = StarkGold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Surface(
                    onClick = { showSheet = true },
                    color = HudSurfaceElevated,
                    border = BorderStroke(1.dp, HudSurfaceBorder),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("diag_expand_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ExpandMore,
                        contentDescription = "Open full diagnostics",
                        tint = ArcCyan,
                        modifier = Modifier
                            .padding(3.dp)
                            .size(14.dp)
                    )
                }
            }

            if (latestLine != null) {
                val lineTint = when (latestLine.status) {
                    DiagLineStatus.PASS -> TextSecondary
                    DiagLineStatus.WARN -> StarkGold
                    DiagLineStatus.CRASH -> AlertCrimson
                }
                Text(
                    text = "[${latestLine.status.badge}] ${latestLine.module} • ${latestLine.step}: ${latestLine.detail}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = lineTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (showSheet) {
        val filteredLines = remember(diagLines, selectedFilter) {
            when (selectedFilter) {
                DiagFilter.ALL -> diagLines
                DiagFilter.CRASH -> diagLines.filter { it.status == DiagLineStatus.CRASH }
                DiagFilter.WARN -> diagLines.filter { it.status == DiagLineStatus.WARN }
                DiagFilter.PASS -> diagLines.filter { it.status == DiagLineStatus.PASS }
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = HudSurface,
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            text = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) • $passCount PASS • $warnCount WARN • $crashCount CRASH",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (crashCount > 0) AlertCrimson else EmeraldOnline
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = triggerScan,
                            border = BorderStroke(1.dp, ArcCyan),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Scan", tint = ArcCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Scan", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                        }
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(JarvisStepNotifier.formatFullReport()))
                                Toast.makeText(context, "Full report copied", Toast.LENGTH_SHORT).show()
                            },
                            border = BorderStroke(1.dp, StarkGold),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = StarkGold),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy", tint = StarkGold, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                        }
                    }
                }

                // Per-Module Breakdown Row (Firebase, Supabase, Voice, Autopilot, Hardware, etc.)
                if (moduleSummaries.isNotEmpty()) {
                    Text(
                        text = "MODULE STATUS BREAKDOWN",
                        style = MaterialTheme.typography.labelSmall,
                        color = StarkGold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        moduleSummaries.forEach { mod ->
                            ModuleBreakdownCard(mod)
                        }
                    }
                }

                // Filter Pills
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
                            border = BorderStroke(1.dp, if (active) accent else HudSurfaceBorder),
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

                if (filteredLines.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No ${selectedFilter.label.lowercase()} diagnostic lines.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                            .testTag("diag_lines_list"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filteredLines, key = { it.id }) { line ->
                            LiveDiagLogRow(line)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModuleStatusChip(prefix: String, summary: ModuleDiagSummary?) {
    val label = when {
        summary == null -> "$prefix: —"
        summary.crashCount > 0 -> "$prefix: CRASH"
        summary.warnCount > 0 -> "$prefix: WARN"
        else -> "$prefix: PASS"
    }
    val tint = when {
        summary == null -> TextMuted
        summary.crashCount > 0 -> AlertCrimson
        summary.warnCount > 0 -> StarkGold
        else -> EmeraldOnline
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tint.copy(alpha = 0.14f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = tint,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun ModuleBreakdownCard(mod: ModuleDiagSummary) {
    val accent = when {
        mod.crashCount > 0 -> AlertCrimson
        mod.warnCount > 0 -> StarkGold
        else -> EmeraldOnline
    }
    Surface(
        color = HudSurfaceElevated,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = mod.module,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "P:${mod.passCount} W:${mod.warnCount} C:${mod.crashCount}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun LiveDiagLogRow(line: DiagLogLine) {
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
