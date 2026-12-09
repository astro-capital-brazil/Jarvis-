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
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.intelligence.AutonomousDevPipelineState
import com.example.intelligence.AutonomousDevStage
import com.example.intelligence.CodeLanguage
import com.example.intelligence.LabPrototypeItem
import com.example.intelligence.PrototypeKind
import com.example.intelligence.PrototypeLifecycleStatus
import com.example.intelligence.inventory.SandboxId
import com.example.intelligence.inventory.TestSuiteCategory
import com.example.ui.theme.AlertCrimson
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

enum class TestSubSection(val label: String) {
    TEST_SUITES("6 TEST SUITES"),
    PROTOTYPE_QA("PROTOTYPE QA & PIPELINE"),
    TEST_SANDBOX("TEST SANDBOX")
}

@Composable
fun TestWorkspacePane(
    viewModel: JarvisViewModel,
    subSection: TestSubSection,
    prototypes: List<LabPrototypeItem>,
    autonomousPipeline: AutonomousDevPipelineState,
    activeFileName: String,
    activeLanguage: CodeLanguage,
    activeCodeContent: String,
    onPromotedToApps: () -> Unit
) {
    var selectedSuite by remember { mutableStateOf(TestSuiteCategory.FUNCTIONAL) }
    var autoGoalInput by remember { mutableStateOf("") }
    var protoKind by remember { mutableStateOf(PrototypeKind.APP) }

    val testSandbox by viewModel.testSandboxStatusState.collectAsState()
    val suiteReports by viewModel.testSuiteReportsState.collectAsState()
    val experiments by viewModel.sandboxExperimentsState.collectAsState()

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
                TestSubSection.TEST_SUITES -> {
                    item {
                        Surface(
                            color = HudSurface,
                            border = BorderStroke(1.dp, HudSurfaceBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Isolated Test Runner (Independent TEST SANDBOX)", fontWeight = FontWeight.Bold, color = ArcCyan)
                                Text("Target: $activeFileName (${activeLanguage.displayName})", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TestSuiteCategory.entries.forEach { cat ->
                                        FilterChip(
                                            selected = selectedSuite == cat,
                                            onClick = { selectedSuite = cat },
                                            label = { Text(cat.label, style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.testTag("test_suite_chip_${cat.name.lowercase()}")
                                        )
                                    }
                                }
                                Text(selectedSuite.summary, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { viewModel.runInventoryTestSuite(selectedSuite, activeFileName, activeLanguage, activeCodeContent) },
                                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black),
                                        modifier = Modifier.testTag("test_suite_run_btn")
                                    ) { Text("Run ${selectedSuite.label}") }
                                    OutlinedButton(onClick = {
                                        TestSuiteCategory.entries.forEach { cat ->
                                            viewModel.runInventoryTestSuite(cat, activeFileName, activeLanguage, activeCodeContent)
                                        }
                                    }) { Text("Run All 6 Suites") }
                                }
                            }
                        }
                    }

                    suiteReports.take(12).forEach { rep ->
                        item(key = rep.id) {
                            val badge = when (rep.overallStatus) {
                                "PASS" -> EmeraldOnline
                                "FAIL" -> AlertCrimson
                                else -> AmberWarning
                            }
                            Surface(
                                color = HudSurfaceElevated,
                                border = BorderStroke(1.dp, badge.copy(alpha = 0.65f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("test_report_${rep.category.name.lowercase()}")
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                        Text("${rep.category.label} • ${rep.targetFile}", fontWeight = FontWeight.Bold, color = TextPrimary)
                                        Text("${rep.overallStatus} (${rep.totalDurationMs}ms)", style = MaterialTheme.typography.labelSmall, color = badge, fontWeight = FontWeight.Bold)
                                    }
                                    if (rep.regressionNote.isNotBlank()) {
                                        Text(rep.regressionNote, style = MaterialTheme.typography.labelSmall, color = StarkGold)
                                    }
                                    rep.cases.forEach { tc ->
                                        Text("• [${tc.status}] ${tc.name}: ${tc.detail}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = TextSecondary)
                                    }
                                }
                            }
                        }
                    }
                }

                TestSubSection.PROTOTYPE_QA -> {
                    item {
                        Surface(
                            color = HudSurface,
                            border = BorderStroke(1.dp, HudSurfaceBorder),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.Science, contentDescription = null, tint = StarkGold, modifier = Modifier.size(18.dp))
                                    Text("Autonomous Internal Dev Pipeline (Permission-Gated)", fontWeight = FontWeight.Bold, color = TextPrimary)
                                }
                                Text(autonomousPipeline.stage.label, style = MaterialTheme.typography.labelMedium, color = ArcCyan)
                                LinearProgressIndicator(progress = { autonomousPipeline.progressPercent / 100f }, modifier = Modifier.fillMaxWidth())
                                Text(autonomousPipeline.statusNote, style = MaterialTheme.typography.bodySmall, color = TextSecondary)

                                OutlinedTextField(
                                    value = autoGoalInput,
                                    onValueChange = { autoGoalInput = it },
                                    label = { Text("New App or Assistant Goal") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PrototypeKind.entries.forEach { k ->
                                        FilterChip(selected = protoKind == k, onClick = { protoKind = k }, label = { Text(k.label, style = MaterialTheme.typography.labelSmall) })
                                    }
                                }
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = {
                                        viewModel.requestAutonomousDevBuild(autoGoalInput.ifBlank { "Engineering Calculator Widget" }, protoKind)
                                    }) { Text("Request Build") }
                                    if (autonomousPipeline.stage == AutonomousDevStage.AWAITING_RUN_APPROVAL ||
                                        autonomousPipeline.stage == AutonomousDevStage.PAUSED
                                    ) {
                                        Button(
                                            onClick = { viewModel.approveRunAutonomousDevBuild() },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline, contentColor = Color.Black)
                                        ) { Text("Approve & Run QA") }
                                    }
                                    if (autonomousPipeline.stage == AutonomousDevStage.AWAITING_PROMOTE_APPROVAL) {
                                        Button(
                                            onClick = { viewModel.confirmPromoteAutonomousDevBuild() },
                                            colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black)
                                        ) { Text("Confirm Register to Apps") }
                                    }
                                    if (autonomousPipeline.stage != AutonomousDevStage.IDLE) {
                                        OutlinedButton(onClick = { viewModel.pauseAutonomousDevBuild() }) { Text("Pause") }
                                        OutlinedButton(onClick = { viewModel.cancelAutonomousDevBuild() }) { Text("Cancel & Rollback", color = AlertCrimson) }
                                    }
                                }
                            }
                        }
                    }

                    prototypes.forEach { proto ->
                        val qa = proto.latestQaReport
                        item(key = "qa_${proto.id}") {
                            Surface(
                                color = HudSurface,
                                border = BorderStroke(1.dp, if (qa?.allPassed == true) EmeraldOnline else HudSurfaceBorder),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                        Text(proto.name, fontWeight = FontWeight.Bold, color = TextPrimary)
                                        Text(
                                            text = when {
                                                qa == null -> "Not Tested"
                                                qa.allPassed -> "ALL 4 PASSED"
                                                else -> "FAILED QA"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = when {
                                                qa == null -> TextMuted
                                                qa.allPassed -> EmeraldOnline
                                                else -> AlertCrimson
                                            }
                                        )
                                    }
                                    qa?.details?.forEach { line ->
                                        Text("• $line", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { viewModel.runIsolatedTestOnPrototype(proto.id) },
                                            modifier = Modifier.testTag("test_run_qa_${proto.name}")
                                        ) { Text("Run Isolated QA") }
                                        Button(
                                            enabled = qa?.allPassed == true && proto.status != PrototypeLifecycleStatus.REGISTERED_APP,
                                            onClick = {
                                                viewModel.promoteLabPrototypeToApps(proto.id, userConfirmed = true)
                                                onPromotedToApps()
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black),
                                            modifier = Modifier.testTag("promote_app_btn")
                                        ) { Text("Register in Apps") }
                                    }
                                }
                            }
                        }
                    }
                }

                TestSubSection.TEST_SANDBOX -> {
                    item {
                        Surface(
                            color = HudSurface,
                            border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("test_sandbox_panel")
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("PROTECTED TEST SANDBOX (Independent Process Boundary)", fontWeight = FontWeight.Bold, color = StarkGold)
                                Text("Root: ${testSandbox.rootPath}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                Text("Files: ${testSandbox.fileCount}/${testSandbox.quota.maxFileCount} • Network=${testSandbox.quota.networkEnabled} • Crashes Recovered: ${testSandbox.crashCount}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                Text("Recovery Status: ${testSandbox.lastRecoveryNote}", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                                Text("Failures inside TEST SANDBOX cannot mutate LAB SANDBOX, CODE BASE, or PROTECTED ZONE.", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { viewModel.emergencyStopSandbox(SandboxId.TEST_SANDBOX) }) {
                                        Text("Emergency Stop", color = AlertCrimson)
                                    }
                                    Button(onClick = { viewModel.resetAndCleanSandbox(SandboxId.TEST_SANDBOX) }) {
                                        Text("Clean & Recover Test Sandbox")
                                    }
                                }
                            }
                        }
                    }
                    experiments.filter { it.sandboxId == SandboxId.TEST_SANDBOX }.take(12).forEach { exp ->
                        item(key = exp.id) {
                            Surface(color = HudSurfaceElevated, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("${exp.title} • ${if (exp.succeeded) "OK" else exp.failureCause.label} (${exp.durationMs}ms)", fontWeight = FontWeight.Bold, color = if (exp.succeeded) EmeraldOnline else AlertCrimson, style = MaterialTheme.typography.labelMedium)
                                    Text(exp.outputSummary, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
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
