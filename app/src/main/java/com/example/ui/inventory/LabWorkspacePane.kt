package com.example.ui.inventory

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.example.intelligence.AuthorizedLabScope
import com.example.intelligence.CodeLanguage
import com.example.intelligence.LabPrototypeItem
import com.example.intelligence.PrototypeKind
import com.example.intelligence.inventory.EthicalLabCategory
import com.example.intelligence.inventory.LabExperimentTool
import com.example.intelligence.inventory.LabToolCategory
import com.example.intelligence.inventory.SandboxId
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

enum class LabSubSection(val label: String) {
    AI_TOOLS("AI TOOLS (21)"),
    ETHICAL_HACKING("ETHICAL HACKING (A-D)"),
    PROTOTYPES("PROTOTYPES"),
    LAB_SANDBOX("LAB SANDBOX")
}

@Composable
fun LabWorkspacePane(
    viewModel: JarvisViewModel,
    subSection: LabSubSection,
    prototypes: List<LabPrototypeItem>,
    selectedLang: CodeLanguage,
    activeCodeContent: String,
    onEditPrototypeInCodeBase: (LabPrototypeItem) -> Unit,
    onSentPrototypeToTest: () -> Unit
) {
    var selectedToolCat by remember { mutableStateOf<LabToolCategory?>(null) }
    var activeTool by remember { mutableStateOf(LabExperimentTool.PASSWORD_STRENGTH) }
    var toolInputA by remember { mutableStateOf(LabExperimentTool.PASSWORD_STRENGTH.defaultInputA) }
    var toolInputB by remember { mutableStateOf(LabExperimentTool.PASSWORD_STRENGTH.defaultInputB) }
    var allowToolLiveNet by remember { mutableStateOf(false) }

    // Ethical Hacking Suite state
    var ethicalCat by remember { mutableStateOf(EthicalLabCategory.WEB_SECURITY) }
    var authTargetUrl by remember { mutableStateOf("https://example.com") }
    var authTicketRef by remember { mutableStateOf("LAB-TICKET-001") }
    var authConfirmed by remember { mutableStateOf(false) }
    var lanHostInput by remember { mutableStateOf("127.0.0.1") }
    var exportedReportPreview by remember { mutableStateOf("") }

    // Prototypes & Sim state (keeps compatibility with existing lab_proto_name_input / lab_create_proto_btn)
    var protoName by remember { mutableStateOf("") }
    var protoDesc by remember { mutableStateOf("") }
    var protoKind by remember { mutableStateOf(PrototypeKind.APP) }
    var labMathOrSqlInput by remember { mutableStateOf("101325 * (0.08 / 0.02)") }

    // Lab Sandbox policy state
    val labSandbox by viewModel.labSandboxStatusState.collectAsState()
    val experiments by viewModel.sandboxExperimentsState.collectAsState()
    val labToolResult by viewModel.labToolResultState.collectAsState()
    val ethicalResults by viewModel.ethicalSuiteResultsState.collectAsState()
    val checklist by viewModel.securityChecklistState.collectAsState()
    var allowlistCsvInput by remember(labSandbox.quota.networkAllowlist) {
        mutableStateOf(labSandbox.quota.networkAllowlist.joinToString(", "))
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
                LabSubSection.AI_TOOLS -> {
                    item {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = selectedToolCat == null, onClick = { selectedToolCat = null }, label = { Text("All (21)", style = MaterialTheme.typography.labelSmall) })
                            LabToolCategory.entries.forEach { c ->
                                FilterChip(selected = selectedToolCat == c, onClick = { selectedToolCat = c }, label = { Text(c.label, style = MaterialTheme.typography.labelSmall) })
                            }
                        }
                    }
                    item {
                        val visibleTools = remember(selectedToolCat) {
                            LabExperimentTool.entries.filter { selectedToolCat == null || it.category == selectedToolCat }
                        }
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            visibleTools.forEach { t ->
                                FilterChip(
                                    selected = activeTool == t,
                                    onClick = {
                                        activeTool = t
                                        toolInputA = t.defaultInputA
                                        toolInputB = t.defaultInputB
                                    },
                                    label = { Text("${t.toolNumber}. ${t.title}", style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("lab_21_tool_${t.toolNumber}")
                                )
                            }
                        }
                    }
                    item {
                        Surface(
                            color = HudSurface,
                            border = BorderStroke(1.dp, HudSurfaceBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("${activeTool.toolNumber}. ${activeTool.title}", fontWeight = FontWeight.Bold, color = ArcCyan)
                                Text(activeTool.description, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                OutlinedTextField(
                                    value = toolInputA,
                                    onValueChange = { toolInputA = it },
                                    label = { Text("Input A") },
                                    minLines = 2,
                                    maxLines = 5,
                                    modifier = Modifier.fillMaxWidth().testTag("lab_tool_input_a")
                                )
                                OutlinedTextField(
                                    value = toolInputB,
                                    onValueChange = { toolInputB = it },
                                    label = { Text("Input B (Optional Key / Text / Payload)") },
                                    singleLine = false,
                                    maxLines = 3,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                    Text("Allow Live Network (Requires Lab Sandbox Allowlist)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Switch(checked = allowToolLiveNet, onCheckedChange = { allowToolLiveNet = it })
                                }
                                Button(
                                    onClick = { viewModel.runLabExperimentTool(activeTool, toolInputA, toolInputB, allowToolLiveNet) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black),
                                    modifier = Modifier.fillMaxWidth().testTag("lab_tool_run_btn")
                                ) {
                                    Text("Execute inside LAB SANDBOX")
                                }
                            }
                        }
                    }
                    labToolResult?.let { res ->
                        item {
                            val badgeColor = when (res.status) {
                                "PASS" -> EmeraldOnline
                                "BLOCKED", "FAIL" -> AlertCrimson
                                else -> AmberWarning
                            }
                            Surface(
                                color = HudSurfaceElevated,
                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("lab_tool_result_card")
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                        Text(res.tool.title, fontWeight = FontWeight.Bold, color = TextPrimary)
                                        Text("${res.status} (${res.durationMs}ms)", style = MaterialTheme.typography.labelSmall, color = badgeColor, fontWeight = FontWeight.Bold)
                                    }
                                    Text(res.summary, style = MaterialTheme.typography.labelMedium, color = ArcCyan)
                                    Text(res.output, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = TextSecondary)
                                }
                            }
                        }
                    }
                }

                LabSubSection.ETHICAL_HACKING -> {
                    item {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            EthicalLabCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = ethicalCat == cat,
                                    onClick = { ethicalCat = cat },
                                    label = { Text(cat.label, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("ethical_cat_${cat.name.lowercase()}")
                                )
                            }
                        }
                    }
                    item {
                        Surface(
                            color = HudSurface,
                            border = BorderStroke(1.dp, HudSurfaceBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Defensive Authorized Security Suite (Non-Destructive)", fontWeight = FontWeight.Bold, color = StarkGold)
                                when (ethicalCat) {
                                    EthicalLabCategory.WEB_SECURITY -> {
                                        OutlinedTextField(value = authTargetUrl, onValueChange = { authTargetUrl = it }, label = { Text("Authorized Web Target URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                        OutlinedTextField(value = authTicketRef, onValueChange = { authTicketRef = it }, label = { Text("Written Scope Authorization Ref") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(checked = authConfirmed, onCheckedChange = { authConfirmed = it })
                                            Text("Confirm owned or explicitly authorized defensive inspection", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        }
                                        Button(
                                            onClick = {
                                                viewModel.runEthicalSuiteCategoryA(
                                                    AuthorizedLabScope(authTargetUrl, authTicketRef, authConfirmed),
                                                    activeCodeContent
                                                )
                                            },
                                            modifier = Modifier.fillMaxWidth().testTag("ethical_run_cat_a")
                                        ) { Text("Run 11 Defensive Web Security Checks") }
                                    }
                                    EthicalLabCategory.APP_SECURITY -> {
                                        Text("Audits active Code Base buffer, Android Manifest permissions, WebView settings, crypto hygiene, and secret safety.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                        Button(
                                            onClick = { viewModel.runEthicalSuiteCategoryB(activeCodeContent) },
                                            modifier = Modifier.fillMaxWidth().testTag("ethical_run_cat_b")
                                        ) { Text("Run 10 App Security Audits") }
                                    }
                                    EthicalLabCategory.NETWORK_DEVICE -> {
                                        OutlinedTextField(value = lanHostInput, onValueChange = { lanHostInput = it }, label = { Text("Authorized LAN / Loopback IP") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                        Button(
                                            onClick = { viewModel.runEthicalSuiteCategoryC(lanHostInput) },
                                            modifier = Modifier.fillMaxWidth().testTag("ethical_run_cat_c")
                                        ) { Text("Run 9 Network & Device Audits") }
                                    }
                                    EthicalLabCategory.SECURITY_MANAGEMENT -> {
                                        Text(viewModel.ethicalHackingSuiteEngine.calculateEvidenceBasedPosture(), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = ArcCyan)
                                        checklist.forEach { (title, checked) ->
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { viewModel.toggleSecurityChecklistItem(title) }) {
                                                Checkbox(checked = checked, onCheckedChange = { viewModel.toggleSecurityChecklistItem(title) })
                                                Text(title, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(onClick = { viewModel.saveSecurityBaseline("Manual Audit") }) { Text("Save Baseline") }
                                            Button(onClick = {
                                                exportedReportPreview = viewModel.ethicalHackingSuiteEngine.exportSecurityAuditReportMarkdown()
                                            }) { Text("Build Markdown Report") }
                                        }
                                        if (exportedReportPreview.isNotBlank()) {
                                            Text(exportedReportPreview, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = TextSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    ethicalResults.filter { it.category == ethicalCat }.take(15).forEach { r ->
                        item(key = r.id) {
                            val col = when (r.status) {
                                "PASS" -> EmeraldOnline
                                "WARN" -> AmberWarning
                                else -> AlertCrimson
                            }
                            Surface(color = HudSurfaceElevated, border = BorderStroke(1.dp, col.copy(alpha = 0.55f)), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                        Text(r.checkName, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1f))
                                        Text(r.status, style = MaterialTheme.typography.labelSmall, color = col, fontWeight = FontWeight.Bold)
                                    }
                                    Text(r.evidence, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    Text("Fix: ${r.remediation}", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                                }
                            }
                        }
                    }
                }

                LabSubSection.PROTOTYPES -> {
                    item {
                        Surface(
                            color = HudSurface,
                            border = BorderStroke(1.dp, HudSurfaceBorder),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Create Experimental Prototype / AI Assistant", fontWeight = FontWeight.Bold, color = TextPrimary)
                                Text("Experimental Lab builds are isolated and never appear in Verified Apps until Test QA passes.", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                OutlinedTextField(
                                    value = protoName,
                                    onValueChange = { protoName = it },
                                    label = { Text("Prototype / Assistant Name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("lab_proto_name_input")
                                )
                                OutlinedTextField(
                                    value = protoDesc,
                                    onValueChange = { protoDesc = it },
                                    label = { Text("Purpose / Role / Behavior") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PrototypeKind.entries.forEach { k ->
                                        FilterChip(selected = protoKind == k, onClick = { protoKind = k }, label = { Text(k.label, style = MaterialTheme.typography.labelSmall) })
                                    }
                                }
                                Button(
                                    onClick = {
                                        viewModel.createLabPrototype(
                                            name = protoName.ifBlank { "Lab Experiment" },
                                            description = protoDesc,
                                            kind = protoKind,
                                            language = selectedLang,
                                            sourceCode = activeCodeContent
                                        )
                                        protoName = ""
                                        protoDesc = ""
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black),
                                    modifier = Modifier.testTag("lab_create_proto_btn")
                                ) {
                                    Text("Save in Lab (Unverified Draft)")
                                }
                            }
                        }
                    }
                    item {
                        Surface(
                            color = HudSurface,
                            border = BorderStroke(1.dp, HudSurfaceBorder),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Simulation & Algorithm Runner", fontWeight = FontWeight.Bold, color = TextPrimary)
                                OutlinedTextField(
                                    value = labMathOrSqlInput,
                                    onValueChange = { labMathOrSqlInput = it },
                                    label = { Text("Formula / Expression / SQL") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { viewModel.runSimulationLabMath(labMathOrSqlInput) }) { Text("Eval Math") }
                                    OutlinedButton(onClick = { viewModel.runSimulationLabSql(labMathOrSqlInput) }) { Text("Run SQL") }
                                }
                            }
                        }
                    }
                    prototypes.forEach { proto ->
                        item(key = proto.id) {
                            Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                        Text("${proto.name} (${proto.kind.label})", fontWeight = FontWeight.Bold, color = TextPrimary)
                                        Text(proto.status.label, style = MaterialTheme.typography.labelSmall, color = StarkGold)
                                    }
                                    Text("File: ${proto.entryFilePath} • Lang: ${proto.primaryLanguage.displayName}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = {
                                            viewModel.runIsolatedTestOnPrototype(proto.id)
                                            onSentPrototypeToTest()
                                        }) { Text("Send to Isolated Test QA") }
                                        OutlinedButton(onClick = { onEditPrototypeInCodeBase(proto) }) { Text("Edit Code") }
                                    }
                                }
                            }
                        }
                    }
                }

                LabSubSection.LAB_SANDBOX -> {
                    item {
                        Surface(
                            color = HudSurface,
                            border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("lab_sandbox_panel")
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("PROTECTED LAB SANDBOX (Strictly Isolated)", fontWeight = FontWeight.Bold, color = ArcCyan)
                                Text("Root: ${labSandbox.rootPath}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                Text("Files: ${labSandbox.fileCount}/${labSandbox.quota.maxFileCount} • Used: ${labSandbox.usedBytes} B • Crashes Recovered: ${labSandbox.crashCount}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                Text("Recovery Status: ${labSandbox.lastRecoveryNote}", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)

                                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                    Text("Allowlist Network Access (Disabled by default)", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                    Switch(
                                        checked = labSandbox.quota.networkEnabled,
                                        onCheckedChange = { enabled ->
                                            viewModel.toggleSandboxNetworkPolicy(SandboxId.LAB_SANDBOX, enabled, allowlistCsvInput)
                                        }
                                    )
                                }
                                OutlinedTextField(
                                    value = allowlistCsvInput,
                                    onValueChange = { allowlistCsvInput = it },
                                    label = { Text("Lab Network Host Allowlist (comma-separated)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { viewModel.emergencyStopSandbox(SandboxId.LAB_SANDBOX) }) {
                                        Text("Emergency Stop", color = AlertCrimson)
                                    }
                                    Button(onClick = { viewModel.resetAndCleanSandbox(SandboxId.LAB_SANDBOX) }) {
                                        Text("Clean & Recover Lab")
                                    }
                                }
                            }
                        }
                    }
                    experiments.filter { it.sandboxId == SandboxId.LAB_SANDBOX }.take(12).forEach { exp ->
                        item(key = exp.id) {
                            Surface(color = HudSurfaceElevated, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
