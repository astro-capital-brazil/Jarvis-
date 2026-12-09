package com.example.ui.inventory

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.intelligence.CodeLanguage
import com.example.intelligence.VerifiedAppRecord
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.JarvisViewModel

enum class AppsSubSection(val label: String) {
    VERIFIED_APPS("VERIFIED APPS"),
    PROJECT_MAP("LIVE PROJECT MAP"),
    SELF_DEV("SELF-DEV & VERSIONS")
}

@Composable
fun AppsAndMapWorkspacePane(
    viewModel: JarvisViewModel,
    subSection: AppsSubSection,
    verifiedApps: List<VerifiedAppRecord>,
    activeFileName: String,
    activeLanguage: CodeLanguage,
    activeCodeContent: String,
    onOpenVerifiedApp: (VerifiedAppRecord) -> Unit,
    onOpenSourceInEditor: (VerifiedAppRecord) -> Unit
) {
    val projectMap by viewModel.liveProjectMapState.collectAsState()
    val proposals by viewModel.selfDevProposalsState.collectAsState()

    var goalInput by remember { mutableStateOf("Improve responsive layout & error checks") }
    var candidateCode by remember(activeCodeContent) { mutableStateOf(activeCodeContent) }

    LaunchedEffect(subSection) {
        if (subSection == AppsSubSection.PROJECT_MAP && projectMap.isEmpty()) {
            viewModel.refreshInventoryLiveProjectMap()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (subSection) {
                AppsSubSection.VERIFIED_APPS -> {
                    if (verifiedApps.isEmpty()) {
                        item {
                            Surface(
                                color = HudSurface,
                                border = BorderStroke(1.dp, HudSurfaceBorder),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.Apps, contentDescription = null, tint = TextMuted)
                                    Text("No Verified Apps Registered Yet", fontWeight = FontWeight.Bold, color = TextPrimary)
                                    Text(
                                        "Build a prototype in Lab, run Isolated QA inside Test until all checks pass, then register it here cleanly.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    } else {
                        verifiedApps.forEach { app ->
                            item(key = app.id) {
                                Surface(
                                    color = HudSurface,
                                    border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.55f)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Filled.Verified, contentDescription = "Verified App", tint = EmeraldOnline, modifier = Modifier.size(18.dp))
                                                Text(app.name, fontWeight = FontWeight.Bold, color = TextPrimary)
                                            }
                                            Text("v${app.versionHistory.firstOrNull() ?: "1.0.0"}", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                                        }
                                        Text(app.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                        Text(app.architectureSummary, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(onClick = { onOpenVerifiedApp(app) }) { Text("Open & Run") }
                                            OutlinedButton(onClick = { onOpenSourceInEditor(app) }) { Text("Source") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AppsSubSection.PROJECT_MAP -> {
                    item {
                        Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                    Text("JARVIS Live Project Map (${projectMap.size} Nodes)", fontWeight = FontWeight.Bold, color = ArcCyan)
                                    Button(onClick = { viewModel.refreshInventoryLiveProjectMap() }, modifier = Modifier.testTag("refresh_project_map_btn")) {
                                        Text("Refresh")
                                    }
                                }
                                Text("Reads real registered services, capability packs, sandbox states, Code Base files, and Verified Apps.", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                        }
                    }
                    projectMap.forEach { node ->
                        item {
                            Surface(color = HudSurfaceElevated, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                        Text("${node.name} [${node.layer}]", fontWeight = FontWeight.SemiBold, color = TextPrimary, style = MaterialTheme.typography.labelMedium)
                                        Text(node.status, style = MaterialTheme.typography.labelSmall, color = StarkGold)
                                    }
                                    Text(node.detail, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                }
                            }
                        }
                    }
                }

                AppsSubSection.SELF_DEV -> {
                    item {
                        Surface(color = HudSurface, border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f)), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Controlled Self-Development & Version Control", fontWeight = FontWeight.Bold, color = StarkGold)
                                Text(
                                    "Workflow: UNDERSTANDING -> SUGGESTING -> EXPERIMENTING (LAB SANDBOX) -> MODIFYING (TEST SANDBOX) -> DEPLOYING (Approval Gate). Signed APK source cannot hot-swap without Gradle rebuild + user install.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberWarning
                                )
                                OutlinedTextField(
                                    value = goalInput,
                                    onValueChange = { goalInput = it },
                                    label = { Text("Modification Goal for $activeFileName") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = candidateCode,
                                    onValueChange = { candidateCode = it },
                                    label = { Text("Proposed Candidate Code") },
                                    minLines = 4,
                                    maxLines = 8,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        viewModel.createSelfDevUpgradeProposal(goalInput, activeFileName, activeLanguage, activeCodeContent, candidateCode)
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("selfdev_create_proposal_btn")
                                ) { Text("Stage, Diff & Verify in Sandboxes") }
                            }
                        }
                    }
                    proposals.forEach { prop ->
                        item(key = prop.id) {
                            Surface(color = HudSurfaceElevated, border = BorderStroke(1.dp, if (prop.testPassed) EmeraldOnline else AmberWarning), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${prop.goal} (${prop.phase.label})", fontWeight = FontWeight.Bold, color = TextPrimary)
                                    Text("Target: ${prop.targetFile} • TestPassed=${prop.testPassed} • Approved=${prop.userApproved} • RolledBack=${prop.rolledBack}", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                                    if (prop.diffPreview.isNotEmpty()) {
                                        Text(prop.diffPreview.take(8).joinToString("\n"), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = TextSecondary)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            enabled = prop.testPassed && !prop.userApproved,
                                            onClick = { viewModel.approveSelfDevProposal(prop.id, approved = true) },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline, contentColor = Color.Black)
                                        ) { Text("Approve & Apply") }
                                        OutlinedButton(onClick = { viewModel.rollbackSelfDevProposal(prop.id) }) { Text("Rollback") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
