package com.example.ui.inventory

import android.annotation.SuppressLint
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.intelligence.CodeExecutionResult
import com.example.intelligence.CodeLanguage
import com.example.intelligence.PrototypeKind
import com.example.intelligence.inventory.AiLabToolKind
import com.example.intelligence.inventory.CodeAnalysisAndFormattingTools
import com.example.intelligence.inventory.CodeSyntaxVisualTransformation
import com.example.intelligence.inventory.DiagnosticSeverity
import com.example.intelligence.inventory.EditorSettings
import com.example.intelligence.inventory.LanguageIntelligenceRegistry
import com.example.intelligence.inventory.SelectionActionKind
import com.example.intelligence.inventory.SmartCodeEditorController
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AmberWarning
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
import kotlinx.coroutines.delay

enum class CodeBaseTopTab(val label: String) {
    CODE_EDITOR("CODE EDITOR"),
    PREVIEW("PREVIEW"),
    AI_LAB("AI LAB"),
    SUPPORT("SUPPORT")
}

private data class EditorBufferTab(
    val fileName: String,
    val language: CodeLanguage,
    val value: TextFieldValue
)

fun languageAccentColor(lang: CodeLanguage): Color = when (lang) {
    CodeLanguage.HTML -> Color(0xFFE44D26)
    CodeLanguage.CSS -> Color(0xFF264DE4)
    CodeLanguage.JAVASCRIPT -> Color(0xFFF7DF1E)
    CodeLanguage.TYPESCRIPT -> Color(0xFF3178C6)
    CodeLanguage.PYTHON -> Color(0xFF3776AB)
    CodeLanguage.C -> Color(0xFF5C6BC0)
    CodeLanguage.CPP -> Color(0xFF00599C)
    CodeLanguage.JAVA -> Color(0xFFED8B00)
    CodeLanguage.KOTLIN -> Color(0xFF7F52FF)
    CodeLanguage.SQL -> Color(0xFF00BCEB)
    CodeLanguage.XML -> Color(0xFFFF6600)
    CodeLanguage.JSON -> Color(0xFFF1C40F)
    CodeLanguage.PHP -> Color(0xFF777BB4)
    CodeLanguage.MARKDOWN -> Color(0xFF42A5F5)
    CodeLanguage.YAML -> Color(0xFFEF5350)
    CodeLanguage.BASH -> Color(0xFF4EAA25)
    else -> ArcCyan
}

@Composable
fun LanguagePickerDialog(
    currentLang: CodeLanguage,
    onSelectLang: (CodeLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HudSurface,
        title = {
            Column {
                Text("Universal Code Languages", color = TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text("Select language to adapt editor theme and syntax intelligence", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
            }
        },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
            ) {
                items(CodeLanguage.entries) { lang ->
                    val isSelected = lang == currentLang
                    val langColor = languageAccentColor(lang)
                    Surface(
                        color = if (isSelected) langColor.copy(alpha = 0.22f) else HudSurfaceElevated,
                        border = BorderStroke(1.dp, if (isSelected) langColor else HudSurfaceBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectLang(lang)
                                onDismiss()
                            }
                            .testTag("lang_chip_${lang.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .background(langColor, RoundedCornerShape(2.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lang.displayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) langColor else TextPrimary
                                )
                                Text(
                                    text = ".${lang.extension}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", color = ArcCyan) }
        }
    )
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CodeBaseWorkspacePane(
    viewModel: JarvisViewModel,
    activeSubTab: CodeBaseTopTab,
    onSelectSubTab: (CodeBaseTopTab) -> Unit,
    selectedLang: CodeLanguage,
    onSelectLang: (CodeLanguage) -> Unit,
    fileNameInput: String,
    onUpdateFileName: (String) -> Unit,
    codeEditorContent: String,
    onUpdateCodeContent: (String) -> Unit,
    codeExecutionResult: CodeExecutionResult?,
    onSentToLab: () -> Unit,
    onSentToTest: () -> Unit,
    showLanguagePicker: Boolean = false,
    onDismissLanguagePicker: () -> Unit = {}
) {
    val aiLabResult by viewModel.aiLabResultState.collectAsState()
    val langAccent = languageAccentColor(selectedLang)

    var editorValue by remember { mutableStateOf(TextFieldValue(codeEditorContent)) }
    LaunchedEffect(codeEditorContent) {
        if (editorValue.text != codeEditorContent) {
            editorValue = TextFieldValue(codeEditorContent, selection = TextRange(codeEditorContent.length))
        }
    }

    var settings by remember { mutableStateOf(EditorSettings()) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showFindReplace by remember { mutableStateOf(false) }
    var showSymbolOutline by remember { mutableStateOf(false) }
    var showFileExplorer by remember { mutableStateOf(false) }
    var isFullScreenIde by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }

    // Undo / Redo Stacks
    val undoStack = remember { mutableStateListOf<TextFieldValue>() }
    val redoStack = remember { mutableStateListOf<TextFieldValue>() }

    // Multi-file tabs
    val openTabs = remember {
        mutableStateListOf(
            EditorBufferTab(fileNameInput, selectedLang, TextFieldValue(codeEditorContent))
        )
    }

    // Code folding collapsed block start lines
    var foldedBlockStarts by remember { mutableStateOf<Set<Int>>(emptySet()) }

    // AI Lab state
    var selectedAiTool by remember { mutableStateOf(AiLabToolKind.EXPLAINER) }
    var aiPromptOrTarget by remember { mutableStateOf("") }
    var allowOnlineAi by remember { mutableStateOf(false) }

    // Support state
    var supportQuestion by remember { mutableStateOf("") }
    var supportReply by remember { mutableStateOf("") }

    // Auto-save active buffer cleanly to sandbox after idle pause
    LaunchedEffect(editorValue.text, fileNameInput) {
        delay(1800L)
        if (fileNameInput.isNotBlank() && editorValue.text.isNotBlank()) {
            viewModel.softwareDevEngine.writeSandboxFileWithBackup(
                relativePath = fileNameInput,
                newContent = editorValue.text,
                isCoreTarget = false,
                explicitApproval = true
            )
        }
    }

    fun pushEdit(next: TextFieldValue) {
        if (next.text != editorValue.text) {
            undoStack.add(editorValue)
            if (undoStack.size > 40) undoStack.removeAt(0)
            redoStack.clear()
        }
        editorValue = next
        onUpdateCodeContent(next.text)
    }

    fun switchOrOpenTab(name: String, lang: CodeLanguage, body: String) {
        val existingIdx = openTabs.indexOfFirst { it.fileName == name }
        if (existingIdx >= 0) {
            val tab = openTabs[existingIdx]
            onUpdateFileName(tab.fileName)
            onSelectLang(tab.language)
            editorValue = tab.value
            onUpdateCodeContent(tab.value.text)
        } else {
            val tv = TextFieldValue(body, selection = TextRange(body.length.coerceAtMost(body.length)))
            openTabs.add(EditorBufferTab(name, lang, tv))
            onUpdateFileName(name)
            onSelectLang(lang)
            editorValue = tv
            onUpdateCodeContent(body)
        }
    }

    if (showLanguagePicker) {
        LanguagePickerDialog(
            currentLang = selectedLang,
            onSelectLang = { newLang ->
                onSelectLang(newLang)
                val nextName = "workspace_${newLang.name.lowercase()}.${newLang.extension}"
                switchOrOpenTab(nextName, newLang, newLang.starterSnippet)
                onDismissLanguagePicker()
            },
            onDismiss = onDismissLanguagePicker
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (activeSubTab) {
            CodeBaseTopTab.CODE_EDITOR -> {
                // TRUE FULL-SCREEN LIVE CODING ENVIRONMENT
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    // Multi-File Tab Strip + Explorer Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showFileExplorer = !showFileExplorer },
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("codebase_explorer_toggle")
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = "Files", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Files", style = MaterialTheme.typography.labelSmall)
                        }
                        openTabs.forEach { tab ->
                            val isCurrent = tab.fileName == fileNameInput
                            val tabAccent = languageAccentColor(tab.language)
                            Surface(
                                color = if (isCurrent) tabAccent.copy(alpha = 0.22f) else HudSurface,
                                border = BorderStroke(1.dp, if (isCurrent) tabAccent else HudSurfaceBorder),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable {
                                    switchOrOpenTab(tab.fileName, tab.language, tab.value.text)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        tab.fileName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isCurrent) tabAccent else TextPrimary,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                                    )
                                    if (openTabs.size > 1) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Close tab",
                                            tint = TextMuted,
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clickable {
                                                    openTabs.removeAll { it.fileName == tab.fileName }
                                                    if (isCurrent && openTabs.isNotEmpty()) {
                                                        val next = openTabs.first()
                                                        switchOrOpenTab(next.fileName, next.language, next.value.text)
                                                    }
                                                }
                                        )
                                    }
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                val n = openTabs.size + 1
                                val newName = "module_${n}.${selectedLang.extension}"
                                switchOrOpenTab(newName, selectedLang, selectedLang.starterSnippet)
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "New File Tab", tint = langAccent)
                        }
                    }

                    if (showFileExplorer) {
                        val sandboxFiles = remember(editorValue.text, fileNameInput) { viewModel.softwareDevEngine.listSandboxFiles() }
                        Surface(
                            color = HudSurfaceElevated,
                            border = BorderStroke(1.dp, HudSurfaceBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Sandbox Workspace Explorer (${sandboxFiles.size} file(s))", style = MaterialTheme.typography.labelMedium, color = StarkGold, fontWeight = FontWeight.Bold)
                                sandboxFiles.take(10).forEach { f ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                val detected = LanguageIntelligenceRegistry.detectLanguageFromFileName(f.relativePath)
                                                switchOrOpenTab(f.relativePath, detected, f.content)
                                                showFileExplorer = false
                                            }
                                            .padding(vertical = 3.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(f.relativePath, style = MaterialTheme.typography.bodySmall, color = ArcCyan)
                                        Text("${f.language} • ${f.backupCount} snap", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                    }
                                }
                            }
                        }
                    }

                    // Compact IDE Toolbar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OutlinedTextField(
                            value = fileNameInput,
                            onValueChange = { onUpdateFileName(it) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = langAccent,
                                unfocusedBorderColor = HudSurfaceBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        )
                        Surface(
                            color = langAccent.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, langAccent.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = selectedLang.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = langAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                if (undoStack.isNotEmpty()) {
                                    redoStack.add(editorValue)
                                    val prev = undoStack.removeAt(undoStack.lastIndex)
                                    editorValue = prev
                                    onUpdateCodeContent(prev.text)
                                }
                            },
                            enabled = undoStack.isNotEmpty(),
                            modifier = Modifier.size(34.dp)
                        ) { Icon(Icons.Filled.Undo, contentDescription = "Undo", tint = if (undoStack.isNotEmpty()) TextPrimary else TextMuted, modifier = Modifier.size(18.dp)) }
                        IconButton(
                            onClick = {
                                if (redoStack.isNotEmpty()) {
                                    undoStack.add(editorValue)
                                    val next = redoStack.removeAt(redoStack.lastIndex)
                                    editorValue = next
                                    onUpdateCodeContent(next.text)
                                }
                            },
                            enabled = redoStack.isNotEmpty(),
                            modifier = Modifier.size(34.dp)
                        ) { Icon(Icons.Filled.Redo, contentDescription = "Redo", tint = if (redoStack.isNotEmpty()) TextPrimary else TextMuted, modifier = Modifier.size(18.dp)) }
                        IconButton(
                            onClick = {
                                val fmt = CodeAnalysisAndFormattingTools.formatCode(selectedLang, editorValue.text, settings.tabSize)
                                pushEdit(TextFieldValue(fmt, TextRange(fmt.length)))
                            },
                            modifier = Modifier.size(34.dp)
                        ) { Icon(Icons.Filled.AutoFixHigh, contentDescription = "Format Code", tint = StarkGold, modifier = Modifier.size(18.dp)) }
                        IconButton(
                            onClick = { showFindReplace = !showFindReplace },
                            modifier = Modifier.size(34.dp)
                        ) { Icon(Icons.Filled.Search, contentDescription = "Find & Replace", tint = ArcCyan, modifier = Modifier.size(18.dp)) }
                        IconButton(
                            onClick = { showSettingsDialog = true },
                            modifier = Modifier.size(34.dp)
                        ) { Icon(Icons.Filled.Settings, contentDescription = "Editor Settings", tint = TextSecondary, modifier = Modifier.size(18.dp)) }
                    }

                    if (showFindReplace) {
                        Surface(
                            color = HudSurfaceElevated,
                            border = BorderStroke(1.dp, HudSurfaceBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = findQuery,
                                        onValueChange = { findQuery = it },
                                        label = { Text("Find") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = replaceQuery,
                                        onValueChange = { replaceQuery = it },
                                        label = { Text("Replace") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = {
                                        if (findQuery.isNotBlank()) {
                                            val idx = editorValue.text.indexOf(findQuery, startIndex = editorValue.selection.end.coerceAtMost(editorValue.text.length), ignoreCase = true)
                                                .takeIf { it >= 0 } ?: editorValue.text.indexOf(findQuery, ignoreCase = true)
                                            if (idx >= 0) {
                                                editorValue = editorValue.copy(selection = TextRange(idx, idx + findQuery.length))
                                            }
                                        }
                                    }) { Text("Find Next") }
                                    Button(onClick = {
                                        if (findQuery.isNotBlank()) {
                                            val replaced = editorValue.text.replace(findQuery, replaceQuery)
                                            pushEdit(TextFieldValue(replaced, TextRange(replaced.length)))
                                        }
                                    }) { Text("Replace All") }
                                }
                            }
                        }
                    }

                    // Compact Diagnostics & Autocomplete suggestions
                    val diagnostics = remember(editorValue.text, selectedLang) {
                        CodeAnalysisAndFormattingTools.inspectDiagnostics(selectedLang, editorValue.text)
                    }
                    val symbols = remember(editorValue.text, selectedLang) {
                        CodeAnalysisAndFormattingTools.extractSymbols(selectedLang, editorValue.text)
                    }
                    val nextChips = remember(editorValue.text, editorValue.selection, selectedLang) {
                        if (settings.showNextLineSuggestions) SmartCodeEditorController.getNextLineSuggestions(editorValue.text, editorValue.selection.start, selectedLang)
                        else emptyList()
                    }
                    val autoChips = remember(editorValue.text, editorValue.selection, selectedLang) {
                        if (settings.showAutocomplete) SmartCodeEditorController.getAutocompleteSuggestions(editorValue.text, editorValue.selection.start, selectedLang)
                        else emptyList()
                    }

                    if (nextChips.isNotEmpty() || autoChips.isNotEmpty() || diagnostics.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (diagnostics.isNotEmpty()) {
                                Surface(
                                    color = AlertCrimson.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, AlertCrimson),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        "⚠ ${diagnostics.size} issue(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AlertCrimson,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            nextChips.take(4).forEach { snippet ->
                                Surface(
                                    color = ArcCyan.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.clickable {
                                        val pos = editorValue.selection.start.coerceIn(0, editorValue.text.length)
                                        val inserted = StringBuilder(editorValue.text).insert(pos, "\n$snippet").toString()
                                        val cursorInsideTag = snippet.indexOf("</").takeIf { it > 0 }?.let { pos + 1 + it } ?: (pos + 1 + snippet.length)
                                        pushEdit(TextFieldValue(inserted, TextRange(cursorInsideTag)))
                                    }
                                ) {
                                    Text("↳ $snippet", style = MaterialTheme.typography.labelSmall, color = ArcCyan, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                                }
                            }
                            autoChips.take(10).forEach { comp ->
                                Surface(
                                    color = HudSurfaceElevated,
                                    border = BorderStroke(1.dp, HudSurfaceBorder),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.clickable {
                                        pushEdit(
                                            SmartCodeEditorController.applyAutocompleteSuggestion(
                                                current = editorValue,
                                                completion = comp
                                            )
                                        )
                                    }
                                ) {
                                    Text(comp, style = MaterialTheme.typography.labelSmall, color = StarkGold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                                }
                            }
                        }
                    }

                    // LIVE FULL-SCREEN CODE EDITOR CANVAS
                    val lines = remember(editorValue.text) { editorValue.text.lines() }
                    val errorLines = remember(diagnostics) { diagnostics.map { it.line }.toSet() }
                    val cursorLine = remember(editorValue.text, editorValue.selection) {
                        editorValue.text.substring(0, editorValue.selection.start.coerceIn(0, editorValue.text.length)).count { it == '\n' } + 1
                    }
                    val visualTransformation = remember(selectedLang) { CodeSyntaxVisualTransformation(selectedLang) }
                    val editorScrollState = rememberScrollState()
                    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
                    var editorViewportHeightPx by remember { mutableIntStateOf(0) }

                    LaunchedEffect(editorValue.selection, editorValue.text, textLayoutResult, editorViewportHeightPx) {
                        val layout = textLayoutResult ?: return@LaunchedEffect
                        if (editorViewportHeightPx <= 0) return@LaunchedEffect
                        val maxOffset = layout.layoutInput.text.length
                        val safeOffset = editorValue.selection.end.coerceIn(0, maxOffset)
                        val cursorRect = runCatching { layout.getCursorRect(safeOffset) }.getOrNull() ?: return@LaunchedEffect
                        val curScroll = editorScrollState.value
                        val pad = 48f
                        when {
                            cursorRect.bottom > curScroll + editorViewportHeightPx - pad -> {
                                val target = (cursorRect.bottom - editorViewportHeightPx + pad).toInt()
                                    .coerceIn(0, editorScrollState.maxValue)
                                editorScrollState.animateScrollTo(target)
                            }
                            cursorRect.top < curScroll + pad -> {
                                val target = (cursorRect.top - pad).toInt().coerceAtLeast(0)
                                editorScrollState.animateScrollTo(target)
                            }
                        }
                    }

                    Surface(
                        color = Color(0xFF0F1117),
                        border = BorderStroke(1.5.dp, langAccent.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                var lastTapUpMillis = 0L
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    val startPos = down.position
                                    var upTime = 0L
                                    var movedTooFar = false
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if ((change.position - startPos).getDistance() > 36f) {
                                            movedTooFar = true
                                        }
                                        if (change.changedToUp()) {
                                            upTime = System.currentTimeMillis()
                                            break
                                        }
                                    }
                                    if (!movedTooFar && upTime > 0L) {
                                        if (upTime - lastTapUpMillis in 1L..400L) {
                                            lastTapUpMillis = 0L
                                            isFullScreenIde = true
                                        } else {
                                            lastTapUpMillis = upTime
                                        }
                                    }
                                }
                            }
                            .testTag("codebase_editor_surface")
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(4.dp)
                                    .onSizeChanged { editorViewportHeightPx = it.height }
                            ) {
                                // Synchronized Gutter + Editor scroll container so active line numbers match cursor line
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .verticalScroll(editorScrollState)
                                ) {
                                    if (settings.showLineNumbers) {
                                        Column(
                                            modifier = Modifier
                                                .width(36.dp)
                                                .padding(end = 4.dp)
                                        ) {
                                            lines.indices.forEach { idx ->
                                                val ln = idx + 1
                                                val isCur = ln == cursorLine
                                                val hasErr = errorLines.contains(ln)
                                                Text(
                                                    text = if (hasErr) "!$ln" else "$ln",
                                                    fontSize = (settings.fontSizeSp - 1).sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    lineHeight = (settings.fontSizeSp + 6).sp,
                                                    color = when {
                                                        hasErr -> AlertCrimson
                                                        isCur -> langAccent
                                                        else -> TextMuted
                                                    },
                                                    fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal
                                                )
                                            }
                                        }
                                    }

                                    // Native IME Live Editor
                                    BasicTextField(
                                        value = editorValue,
                                        onValueChange = { incoming ->
                                            val processed = SmartCodeEditorController.processTextChange(
                                                previous = editorValue,
                                                incoming = incoming,
                                                language = selectedLang,
                                                settings = settings
                                            )
                                            pushEdit(processed)
                                        },
                                        onTextLayout = { textLayoutResult = it },
                                        textStyle = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = settings.fontSizeSp.sp,
                                            color = TextPrimary,
                                            lineHeight = (settings.fontSizeSp + 6).sp
                                        ),
                                        cursorBrush = SolidColor(langAccent),
                                        visualTransformation = visualTransformation,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp)
                                            .testTag("codebase_editor_input")
                                    )
                                }

                                // Minimap
                                if (settings.showMinimap) {
                                    Column(
                                        modifier = Modifier
                                            .width(16.dp)
                                            .fillMaxHeight()
                                            .background(ObsidianBlack.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                            .padding(2.dp),
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        lines.take(45).forEachIndexed { idx, lineText ->
                                            val ln = idx + 1
                                            val widthFrac = (lineText.trim().length.toFloat() / 60f).coerceIn(0.15f, 1f)
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(widthFrac)
                                                    .height(3.dp)
                                                    .background(
                                                        when {
                                                            errorLines.contains(ln) -> AlertCrimson
                                                            ln == cursorLine -> langAccent
                                                            else -> TextMuted.copy(alpha = 0.5f)
                                                        }
                                                    )
                                            )
                                        }
                                    }
                                }
                            }

                            // Editor Footer Info Line + Double-tap Full-Screen hint
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(HudSurfaceElevated)
                                    .clickable { isFullScreenIde = true }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .testTag("codebase_fullscreen_enter_hint"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Ln $cursorLine/${lines.size} • ${selectedLang.displayName}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text("Double-tap editor • Full Screen", style = MaterialTheme.typography.labelSmall, color = ArcCyan, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    CodingSymbolKeyboardBar(
                        onInsertSymbol = { token ->
                            val start = editorValue.selection.min.coerceIn(0, editorValue.text.length)
                            val end = editorValue.selection.max.coerceIn(0, editorValue.text.length)
                            val actualInsert = if (token == "Tab") "    " else token
                            val updated = StringBuilder(editorValue.text).replace(start, end, actualInsert).toString()
                            val nextCursor = when (actualInsert) {
                                "{}", "()", "[]", "\"\"", "''" -> start + 1
                                else -> start + actualInsert.length
                            }
                            pushEdit(TextFieldValue(updated, TextRange(nextCursor)))
                        }
                    )

                    // PRIMARY ACTIONS UNDERNEATH THE LIVE CODING INTERFACE:
                    // SAVE, RUN, PREVIEW, ROLLBACK
                    Surface(
                        color = HudSurfaceElevated,
                        border = BorderStroke(1.dp, HudSurfaceBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { viewModel.saveSandboxLabFile(fileNameInput, editorValue.text) },
                                    colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = Color.Black),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("codebase_save_btn")
                                ) {
                                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Save")
                                }
                                Button(
                                    onClick = {
                                        viewModel.executeInventoryCode(selectedLang, fileNameInput, editorValue.text)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = langAccent, contentColor = Color.Black),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("codebase_run_btn")
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Run")
                                }
                                Button(
                                    onClick = {
                                        viewModel.executeInventoryCode(selectedLang, fileNameInput, editorValue.text)
                                        onSelectSubTab(CodeBaseTopTab.PREVIEW)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("codebase_preview_btn")
                                ) {
                                    Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Preview")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.rollbackSandboxLabFile(fileNameInput) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("codebase_rollback_btn")
                                ) {
                                    Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Rollback")
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.runAiLabTool(AiLabToolKind.BUG_DETECTION, fileNameInput, selectedLang, editorValue.text)
                                        onSelectSubTab(CodeBaseTopTab.AI_LAB)
                                    },
                                    modifier = Modifier.testTag("codebase_ai_inspect_btn")
                                ) {
                                    Text("AI Inspect")
                                }
                                OutlinedButton(
                                    onClick = {
                                        viewModel.createLabPrototype(
                                            name = fileNameInput.substringBeforeLast(".").ifBlank { "Lab Build" },
                                            description = "Promoted from Code Base (${selectedLang.displayName})",
                                            kind = PrototypeKind.APP,
                                            language = selectedLang,
                                            sourceCode = editorValue.text
                                        )
                                        onSentToLab()
                                    }
                                ) {
                                    Text("Send to Lab")
                                }
                                OutlinedButton(
                                    onClick = {
                                        viewModel.runInventoryTestSuite(
                                            com.example.intelligence.inventory.TestSuiteCategory.FUNCTIONAL,
                                            fileNameInput,
                                            selectedLang,
                                            editorValue.text
                                        )
                                        onSentToTest()
                                    }
                                ) {
                                    Text("Test Sandbox")
                                }
                            }
                        }
                    }
                }
            }

            CodeBaseTopTab.PREVIEW -> {
                // GENUINE EDGE-TO-EDGE FULL-SCREEN INTERACTIVE PREVIEW (no workspace top bar or FAB overlay)
                Dialog(
                    onDismissRequest = { onSelectSubTab(CodeBaseTopTab.CODE_EDITOR) },
                    properties = DialogProperties(
                        usePlatformDefaultWidth = false,
                        decorFitsSystemWindows = false
                    )
                ) {
                    BackHandler { onSelectSubTab(CodeBaseTopTab.CODE_EDITOR) }
                    Surface(
                        color = ObsidianBlack,
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .imePadding()
                            .testTag("codebase_fullscreen_preview_dialog")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(ObsidianBlack)
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            // Preview Top Bar
                            Surface(
                                color = HudSurface,
                                border = BorderStroke(1.dp, HudSurfaceBorder),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        IconButton(
                                            onClick = { onSelectSubTab(CodeBaseTopTab.CODE_EDITOR) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("preview_back_to_editor_btn")
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Code Editor", tint = TextPrimary)
                                        }
                                        Column {
                                            Text("Full-Screen Live Preview", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextPrimary)
                                            Text("$fileNameInput • ${selectedLang.displayName}", style = MaterialTheme.typography.labelSmall, color = langAccent)
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(onClick = { onSelectSubTab(CodeBaseTopTab.CODE_EDITOR) }) {
                                            Text("Back")
                                        }
                                        Button(
                                            onClick = { viewModel.executeInventoryCode(selectedLang, fileNameInput, editorValue.text) },
                                            colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black)
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Refresh")
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            // Full-height interactive WebView or Runtime Monospace Console
                            val htmlPayload = codeExecutionResult?.htmlPreviewPayload
                                ?: if (selectedLang == CodeLanguage.HTML) editorValue.text else null

                            Surface(
                                color = HudSurfaceElevated,
                                border = BorderStroke(1.5.dp, langAccent.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            ) {
                                if (htmlPayload != null) {
                                    AndroidView(
                                        factory = { ctx ->
                                            WebView(ctx).apply {
                                                this.settings.javaScriptEnabled = true
                                                this.settings.allowFileAccess = false
                                                this.settings.allowContentAccess = false
                                                this.settings.domStorageEnabled = true
                                                loadDataWithBaseURL(null, htmlPayload, "text/html", "utf-8", null)
                                            }
                                        },
                                        update = { wv ->
                                            wv.loadDataWithBaseURL(null, htmlPayload, "text/html", "utf-8", null)
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(14.dp)
                                            .verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            color = ObsidianBlack,
                                            border = BorderStroke(1.dp, HudSurfaceBorder),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = if (codeExecutionResult?.syntaxValid != false) "● Execution Output" else "● Syntax / Diagnostic Notice",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (codeExecutionResult?.syntaxValid != false) EmeraldOnline else AlertCrimson,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "${codeExecutionResult?.executionTimeMs ?: 16} ms",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextMuted
                                                )
                                            }
                                        }
                                        Text(
                                            text = codeExecutionResult?.outputText ?: "Tap 'Refresh' or 'Run' to execute $fileNameInput.",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                            color = TextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            CodeBaseTopTab.AI_LAB -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 820.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Surface(
                            color = HudSurface,
                            border = BorderStroke(1.dp, HudSurfaceBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("CODE BASE AI LAB (10 Core + 7 Control Tools)", fontWeight = FontWeight.Bold, color = StarkGold)
                                Text("Analyzes your active Code Base buffer safely. Patches require explicit Apply.", style = MaterialTheme.typography.labelSmall, color = TextMuted)

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Enrich with Online AI Brain (when connected)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Switch(checked = allowOnlineAi, onCheckedChange = { allowOnlineAi = it })
                                }

                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AiLabToolKind.entries.forEach { tool ->
                                        FilterChip(
                                            selected = selectedAiTool == tool,
                                            onClick = { selectedAiTool = tool },
                                            label = { Text(tool.label, style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.testTag("ailab_tool_${tool.name.lowercase()}")
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = aiPromptOrTarget,
                                    onValueChange = { aiPromptOrTarget = it },
                                    label = { Text("Goal / Target Language / Optional Compare Text") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Button(
                                    onClick = {
                                        viewModel.runAiLabTool(
                                            tool = selectedAiTool,
                                            fileName = fileNameInput,
                                            language = selectedLang,
                                            code = editorValue.text,
                                            secondaryOrTarget = aiPromptOrTarget,
                                            promptOrInstruction = aiPromptOrTarget,
                                            allowOnlineAi = allowOnlineAi
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ailab_execute_btn")
                                ) {
                                    Text("Run ${selectedAiTool.label}")
                                }
                            }
                        }
                    }

                    aiLabResult?.let { res ->
                        item {
                            Surface(
                                color = HudSurfaceElevated,
                                border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ailab_result_card")
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(res.tool.label, fontWeight = FontWeight.Bold, color = TextPrimary)
                                        Text(res.provenanceTag, style = MaterialTheme.typography.labelSmall, color = StarkGold)
                                    }
                                    Text(res.summary, style = MaterialTheme.typography.bodySmall, color = EmeraldOnline)
                                    Text(res.details, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = TextSecondary)
                                    res.proposedReplacementCode?.let { patch ->
                                        Button(
                                            onClick = {
                                                pushEdit(TextFieldValue(patch, TextRange(patch.length)))
                                                onSelectSubTab(CodeBaseTopTab.CODE_EDITOR)
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline, contentColor = Color.Black),
                                            modifier = Modifier.testTag("ailab_apply_patch_btn")
                                        ) {
                                            Text("Apply Proposed Code to Editor")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            CodeBaseTopTab.SUPPORT -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 820.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Surface(
                            color = HudSurface,
                            border = BorderStroke(1.dp, HudSurfaceBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Code Base Reference & Context Support", fontWeight = FontWeight.Bold, color = TextPrimary)
                                Text(
                                    "Separates verified offline language/security references from AI/static guidance.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                OutlinedTextField(
                                    value = supportQuestion,
                                    onValueChange = { supportQuestion = it },
                                    placeholder = { Text("Ask about syntax, security, or ${selectedLang.displayName}...") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = {
                                        supportReply = viewModel.aiLabEngine.querySupportDocumentation(selectedLang, supportQuestion, editorValue.text)
                                    }) { Text("Search Docs & Inspect") }
                                    OutlinedButton(onClick = {
                                        supportReply = viewModel.inventoryWorkspaceEngine.answerCodeBaseQuestion(fileNameInput, selectedLang, editorValue.text, supportQuestion)
                                    }) { Text("Quick Check") }
                                }
                                if (supportReply.isNotBlank()) {
                                    Text(supportReply, style = MaterialTheme.typography.bodySmall, color = ArcCyan)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            containerColor = HudSurface,
            title = { Text("Universal Editor Settings", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Auto-Close Brackets & Quotes", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        Switch(checked = settings.autoCloseBracketsAndQuotes, onCheckedChange = { settings = settings.copy(autoCloseBracketsAndQuotes = it) })
                    }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Auto-Close HTML/XML Tags", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        Switch(checked = settings.autoCloseTags, onCheckedChange = { settings = settings.copy(autoCloseTags = it) })
                    }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Smart Enter Indentation", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        Switch(checked = settings.smartEnterIndentation, onCheckedChange = { settings = settings.copy(smartEnterIndentation = it) })
                    }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Line Numbers & Minimap", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        Switch(checked = settings.showMinimap, onCheckedChange = { settings = settings.copy(showMinimap = it, showLineNumbers = it) })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = settings.tabSize == 2, onClick = { settings = settings.copy(tabSize = 2) }, label = { Text("2 Spaces") })
                        FilterChip(selected = settings.tabSize == 4, onClick = { settings = settings.copy(tabSize = 4) }, label = { Text("4 Spaces") })
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettingsDialog = false }) { Text("Done", color = ArcCyan) }
            }
        )
    }

    if (isFullScreenIde) {
        CodeBaseFullScreenIdeDialog(
            viewModel = viewModel,
            fileName = fileNameInput,
            language = selectedLang,
            editorValue = editorValue,
            settings = settings,
            onPushEdit = ::pushEdit,
            onSave = {
                viewModel.saveSandboxLabFile(fileNameInput, editorValue.text)
            },
            onPreview = {
                viewModel.executeInventoryCode(selectedLang, fileNameInput, editorValue.text)
                isFullScreenIde = false
                onSelectSubTab(CodeBaseTopTab.PREVIEW)
            },
            onExitFullScreen = { isFullScreenIde = false }
        )
    }
}
