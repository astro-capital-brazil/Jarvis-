package com.example.ui

import android.annotation.SuppressLint
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.viewinterop.AndroidView
import com.example.intelligence.AutonomousDevStage
import com.example.intelligence.CodeLanguage
import com.example.intelligence.HistoryDomain
import com.example.intelligence.PrototypeKind
import com.example.intelligence.PrototypeLifecycleStatus
import com.example.intelligence.VerifiedAppRecord
import com.example.ui.theme.AlertCrimson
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
import com.example.viewmodel.JarvisViewModel

enum class InventoryCategoryTab(val label: String) {
    CODE_BASE("CODE BASE"),
    LAB("LAB"),
    TEST("TEST"),
    APPS("APPS")
}

private enum class CodeBaseTopTab(val label: String) {
    CODE_EDITOR("CODE EDITOR"),
    PREVIEW("PREVIEW"),
    SUPPORT("SUPPORT")
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InventoryFullScreen(
    viewModel: JarvisViewModel,
    prototypes: List<com.example.intelligence.LabPrototypeItem>,
    verifiedApps: List<VerifiedAppRecord>,
    autonomousPipeline: com.example.intelligence.AutonomousDevPipelineState,
    codeExecutionResult: com.example.intelligence.CodeExecutionResult?,
    globalHistory: List<com.example.intelligence.GlobalHistoryEvent>,
    onBack: () -> Unit
) {
    var activeCategory by remember { mutableStateOf(InventoryCategoryTab.CODE_BASE) }
    var codeBaseTab by remember { mutableStateOf(CodeBaseTopTab.CODE_EDITOR) }
    var showHistorySheet by remember { mutableStateOf(false) }

    // CODE BASE state
    var selectedLang by remember { mutableStateOf(CodeLanguage.HTML) }
    var fileNameInput by remember { mutableStateOf("app_preview.html") }
    var codeEditorContent by remember { mutableStateOf(CodeLanguage.HTML.starterSnippet) }
    var supportQuestion by remember { mutableStateOf("") }
    var supportReply by remember { mutableStateOf("") }
    var showFloatingSupportDialog by remember { mutableStateOf(false) }

    // LAB & AUTONOMOUS DEV state
    var protoName by remember { mutableStateOf("") }
    var protoDesc by remember { mutableStateOf("") }
    var protoKind by remember { mutableStateOf(PrototypeKind.APP) }
    var autoGoalInput by remember { mutableStateOf("") }
    var labMathOrSqlInput by remember { mutableStateOf("101325 * (0.08 / 0.02)") }

    // APPS workspace modal state
    var openedVerifiedApp by remember { mutableStateOf<VerifiedAppRecord?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .navigationBarsPadding()
            .testTag("inventory_fullscreen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("inventory_back_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Chat", tint = TextPrimary)
                        }
                        Icon(Icons.Filled.Code, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Inventory", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                    TextButton(onClick = { showHistorySheet = !showHistorySheet }) {
                        Text(if (showHistorySheet) "Workspace" else "History", color = StarkGold)
                    }
                }
            }

            if (showHistorySheet) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        GlobalHistorySection(
                            events = globalHistory,
                            domainFilter = HistoryDomain.INVENTORY,
                            historyStore = viewModel.globalHistoryStore,
                            onClearDomain = { viewModel.clearHistoryForDomain(it) }
                        )
                    }
                }
            } else {
                // 4 Main Inventory Categories: CODE BASE | LAB | TEST | APPS
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InventoryCategoryTab.entries.forEach { cat ->
                        FilterChip(
                            selected = activeCategory == cat,
                            onClick = { activeCategory = cat },
                            label = { Text(cat.label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ArcCyan.copy(alpha = 0.22f),
                                selectedLabelColor = ArcCyan
                            ),
                            modifier = Modifier.testTag("inventory_tab_${cat.name.lowercase()}")
                        )
                    }
                }

                when (activeCategory) {
                    InventoryCategoryTab.CODE_BASE -> {
                        // Top-level tabs inside CODE BASE: CODE EDITOR | PREVIEW | SUPPORT
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CodeBaseTopTab.entries.forEach { sub ->
                                FilterChip(
                                    selected = codeBaseTab == sub,
                                    onClick = { codeBaseTab = sub },
                                    label = { Text(sub.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = StarkGold.copy(alpha = 0.2f),
                                        selectedLabelColor = StarkGold
                                    ),
                                    modifier = Modifier.testTag("codebase_subtab_${sub.name.lowercase()}")
                                )
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 760.dp)
                                .align(Alignment.CenterHorizontally)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            when (codeBaseTab) {
                                CodeBaseTopTab.CODE_EDITOR -> {
                                    item {
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            CodeLanguage.entries.forEach { lang ->
                                                FilterChip(
                                                    selected = selectedLang == lang,
                                                    onClick = {
                                                        selectedLang = lang
                                                        fileNameInput = "workspace_${lang.name.lowercase()}.${lang.extension}"
                                                        codeEditorContent = lang.starterSnippet
                                                    },
                                                    label = { Text(lang.displayName, style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }
                                    }
                                    item {
                                        OutlinedTextField(
                                            value = fileNameInput,
                                            onValueChange = { fileNameInput = it },
                                            label = { Text("Workspace File Name") },
                                            singleLine = true,
                                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ArcCyan, unfocusedBorderColor = HudSurfaceBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    item {
                                        OutlinedTextField(
                                            value = codeEditorContent,
                                            onValueChange = { codeEditorContent = it },
                                            label = { Text("${selectedLang.displayName} Code Editor") },
                                            minLines = 10,
                                            maxLines = 18,
                                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedContainerColor = HudSurfaceElevated,
                                                unfocusedContainerColor = HudSurface,
                                                focusedBorderColor = ArcCyan,
                                                unfocusedBorderColor = HudSurfaceBorder,
                                                focusedTextColor = TextPrimary,
                                                unfocusedTextColor = TextPrimary
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("codebase_editor_input")
                                        )
                                    }
                                    item {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    viewModel.executeInventoryCode(selectedLang, fileNameInput, codeEditorContent)
                                                    codeBaseTab = CodeBaseTopTab.PREVIEW
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black),
                                                modifier = Modifier.testTag("codebase_run_btn")
                                            ) {
                                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.size(4.dp))
                                                Text("Run & Preview")
                                            }
                                            OutlinedButton(onClick = {
                                                viewModel.saveSandboxLabFile(fileNameInput, codeEditorContent)
                                            }) {
                                                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.size(4.dp))
                                                Text("Save")
                                            }
                                            OutlinedButton(onClick = {
                                                viewModel.rollbackSandboxLabFile(fileNameInput)
                                            }) {
                                                Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.size(4.dp))
                                                Text("Rollback")
                                            }
                                        }
                                    }
                                    item {
                                        OutlinedButton(
                                            onClick = {
                                                viewModel.createLabPrototype(
                                                    name = fileNameInput.substringBeforeLast(".").ifBlank { "Lab Build" },
                                                    description = "Promoted from Code Base (${selectedLang.displayName})",
                                                    kind = PrototypeKind.APP,
                                                    language = selectedLang,
                                                    sourceCode = codeEditorContent
                                                )
                                                activeCategory = InventoryCategoryTab.LAB
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Send Snapshot to Lab Prototypes")
                                        }
                                    }
                                }

                                CodeBaseTopTab.PREVIEW -> {
                                    item {
                                        Surface(
                                            color = HudSurface,
                                            border = BorderStroke(1.dp, HudSurfaceBorder),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text("Runtime & Visual Preview", fontWeight = FontWeight.Bold, color = TextPrimary)
                                                    Button(onClick = { viewModel.executeInventoryCode(selectedLang, fileNameInput, codeEditorContent) }) {
                                                        Text("Refresh")
                                                    }
                                                }
                                                val htmlPayload = codeExecutionResult?.htmlPreviewPayload
                                                    ?: if (selectedLang == CodeLanguage.HTML) codeEditorContent else null
                                                if (htmlPayload != null) {
                                                    AndroidView(
                                                        factory = { ctx ->
                                                            WebView(ctx).apply {
                                                                settings.javaScriptEnabled = true
                                                                settings.allowFileAccess = false
                                                                settings.allowContentAccess = false
                                                                loadDataWithBaseURL(null, htmlPayload, "text/html", "utf-8", null)
                                                            }
                                                        },
                                                        update = { wv ->
                                                            wv.loadDataWithBaseURL(null, htmlPayload, "text/html", "utf-8", null)
                                                        },
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(240.dp)
                                                    )
                                                }
                                                Text(
                                                    text = codeExecutionResult?.outputText ?: "Tap 'Run & Preview' to execute or analyze $fileNameInput.",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                                    color = if (codeExecutionResult?.syntaxValid == false) AlertCrimson else EmeraldOnline
                                                )
                                            }
                                        }
                                    }
                                }

                                CodeBaseTopTab.SUPPORT -> {
                                    item {
                                        Surface(
                                            color = HudSurface,
                                            border = BorderStroke(1.dp, HudSurfaceBorder),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text("Code Base Context Support", fontWeight = FontWeight.Bold, color = TextPrimary)
                                                Text(
                                                    "Ask about syntax checks, structure, or security on \"$fileNameInput\". You can also tap the floating Code Base support button.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary
                                                )
                                                OutlinedTextField(
                                                    value = supportQuestion,
                                                    onValueChange = { supportQuestion = it },
                                                    placeholder = { Text("Check errors or explain $fileNameInput...") },
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                                Button(onClick = {
                                                    supportReply = viewModel.inventoryWorkspaceEngine.answerCodeBaseQuestion(
                                                        fileNameInput, selectedLang, codeEditorContent, supportQuestion
                                                    )
                                                }) {
                                                    Text("Ask Code Support")
                                                }
                                                if (supportReply.isNotBlank()) {
                                                    Text(supportReply, style = MaterialTheme.typography.bodySmall, color = ArcCyan)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            item { Spacer(Modifier.height(72.dp)) }
                        }
                    }

                    InventoryCategoryTab.LAB -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 760.dp)
                                .align(Alignment.CenterHorizontally)
                                .padding(horizontal = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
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
                                                FilterChip(
                                                    selected = protoKind == k,
                                                    onClick = { protoKind = k },
                                                    label = { Text(k.label, style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                viewModel.createLabPrototype(
                                                    name = protoName.ifBlank { "Lab Experiment" },
                                                    description = protoDesc,
                                                    kind = protoKind,
                                                    language = selectedLang,
                                                    sourceCode = codeEditorContent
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
                                            Button(onClick = { viewModel.runSimulationLabMath(labMathOrSqlInput) }) {
                                                Text("Eval Math")
                                            }
                                            OutlinedButton(onClick = { viewModel.runSimulationLabSql(labMathOrSqlInput) }) {
                                                Text("Run SQL")
                                            }
                                        }
                                    }
                                }
                            }
                            prototypes.forEach { proto ->
                                item(key = proto.id) {
                                    Surface(
                                        color = HudSurface,
                                        border = BorderStroke(1.dp, HudSurfaceBorder),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("${proto.name} (${proto.kind.label})", fontWeight = FontWeight.Bold, color = TextPrimary)
                                                Text(proto.status.label, style = MaterialTheme.typography.labelSmall, color = StarkGold)
                                            }
                                            Text("File: ${proto.entryFilePath} • Lang: ${proto.primaryLanguage.displayName}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(onClick = {
                                                    viewModel.runIsolatedTestOnPrototype(proto.id)
                                                    activeCategory = InventoryCategoryTab.TEST
                                                }) {
                                                    Text("Send to Isolated Test QA")
                                                }
                                                OutlinedButton(onClick = {
                                                    fileNameInput = proto.entryFilePath
                                                    selectedLang = proto.primaryLanguage
                                                    codeEditorContent = proto.sourceCode
                                                    activeCategory = InventoryCategoryTab.CODE_BASE
                                                }) {
                                                    Text("Edit Code")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            item { Spacer(Modifier.height(24.dp)) }
                        }
                    }

                    InventoryCategoryTab.TEST -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 760.dp)
                                .align(Alignment.CenterHorizontally)
                                .padding(horizontal = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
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
                                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(onClick = {
                                                viewModel.requestAutonomousDevBuild(autoGoalInput.ifBlank { "Engineering Calculator Widget" }, protoKind)
                                            }) {
                                                Text("Request Build")
                                            }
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
                            item {
                                Surface(
                                    color = HudSurfaceElevated,
                                    border = BorderStroke(1.dp, HudSurfaceBorder),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Isolated QA Sandbox Guarantee: Uses separate jarvis_qa_sandbox/ storage and isolated preferences with automatic rollback. Unverified Lab items cannot enter Verified Apps until Functional, Integration, Performance, and Security tests all pass.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        modifier = Modifier.padding(12.dp)
                                    )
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
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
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
                                                        activeCategory = InventoryCategoryTab.APPS
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black),
                                                    modifier = Modifier.testTag("promote_app_btn")
                                                ) { Text("Register in Apps") }
                                            }
                                        }
                                    }
                                }
                            }
                            item { Spacer(Modifier.height(24.dp)) }
                        }
                    }

                    InventoryCategoryTab.APPS -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 760.dp)
                                .align(Alignment.CenterHorizontally)
                                .padding(horizontal = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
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
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Icon(Icons.Filled.Verified, contentDescription = "Verified App", tint = EmeraldOnline, modifier = Modifier.size(18.dp))
                                                        Text(app.name, fontWeight = FontWeight.Bold, color = TextPrimary)
                                                    }
                                                    Text("v${app.versionHistory.firstOrNull() ?: "1.0.0"}", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                                                }
                                                Text(app.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                                Text(app.architectureSummary, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(onClick = { openedVerifiedApp = app }) { Text("Open & Run") }
                                                    OutlinedButton(onClick = {
                                                        fileNameInput = app.entryFilePath
                                                        selectedLang = app.primaryLanguage
                                                        codeEditorContent = app.sourceCode
                                                        activeCategory = InventoryCategoryTab.CODE_BASE
                                                        codeBaseTab = CodeBaseTopTab.CODE_EDITOR
                                                    }) { Text("Source") }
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
            }
        }

        // STRICT VISIBILITY RULE: Floating Support Icon appears ONLY inside CODE BASE category (and never anywhere else)
        if (!showHistorySheet && activeCategory == InventoryCategoryTab.CODE_BASE) {
            FloatingActionButton(
                onClick = { showFloatingSupportDialog = true },
                containerColor = ArcCyan,
                contentColor = Color.Black,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(18.dp)
                    .testTag("codebase_floating_support_btn")
            ) {
                Icon(Icons.Filled.SupportAgent, contentDescription = "Code Base Support")
            }
        }

        if (showFloatingSupportDialog && activeCategory == InventoryCategoryTab.CODE_BASE) {
            BackHandler { showFloatingSupportDialog = false }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable { showFloatingSupportDialog = false }
                    .padding(18.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = HudSurface,
                    border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .clickable(enabled = false) {}
                        .testTag("codebase_support_dialog")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Code Base Support • $fileNameInput",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = supportQuestion,
                            onValueChange = { supportQuestion = it },
                            label = { Text("Ask about this code or error") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("codebase_support_popup_input")
                        )
                        if (supportReply.isNotBlank()) {
                            Surface(color = HudSurfaceElevated, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = supportReply,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ArcCyan,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { showFloatingSupportDialog = false }) {
                                Text("Close")
                            }
                            Spacer(Modifier.size(8.dp))
                            Button(
                                onClick = {
                                    supportReply = viewModel.inventoryWorkspaceEngine.answerCodeBaseQuestion(
                                        fileNameInput, selectedLang, codeEditorContent, supportQuestion
                                    )
                                },
                                modifier = Modifier.testTag("codebase_support_popup_submit")
                            ) { Text("Inspect") }
                        }
                    }
                }
            }
        }
    }

    openedVerifiedApp?.let { app ->
        AlertDialog(
            onDismissRequest = { openedVerifiedApp = null },
            containerColor = HudSurface,
            title = { Text("${app.name} (v${app.versionHistory.firstOrNull() ?: "1.0.0"})", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Architecture: ${app.architectureSummary}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text("Config: ${app.configurationSummary}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text("QA Evidence: ${app.qaReportSummary}", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                    Text("Versions: ${app.versionHistory.joinToString(" -> ")}", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                }
            },
            confirmButton = {
                Button(onClick = {
                    fileNameInput = app.entryFilePath
                    selectedLang = app.primaryLanguage
                    codeEditorContent = app.sourceCode
                    viewModel.executeInventoryCode(app.primaryLanguage, app.entryFilePath, app.sourceCode)
                    openedVerifiedApp = null
                    activeCategory = InventoryCategoryTab.CODE_BASE
                    codeBaseTab = CodeBaseTopTab.PREVIEW
                }) { Text("Launch in Preview") }
            },
            dismissButton = {
                TextButton(onClick = { openedVerifiedApp = null }) { Text("Close") }
            }
        )
    }
}
