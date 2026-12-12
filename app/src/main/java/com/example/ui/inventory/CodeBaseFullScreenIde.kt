package com.example.ui.inventory

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.intelligence.CodeLanguage
import com.example.intelligence.inventory.AiLabToolKind
import com.example.intelligence.inventory.CodeAnalysisAndFormattingTools
import com.example.intelligence.inventory.CodeSyntaxVisualTransformation
import com.example.intelligence.inventory.EditorSettings
import com.example.intelligence.inventory.SmartCodeEditorController
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.ChatGptAiSurface
import com.example.ui.theme.ChatGptBackground
import com.example.ui.theme.ChatGptComposerSurface
import com.example.ui.theme.ChatGptPopupSurface
import com.example.ui.theme.ChatGptSendBlue
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.JarvisViewModel

/**
 * Full-screen desktop-style coding IDE overlay opened on double-tap in Code Base.
 * Top bar contains ONLY ONE button (Save / Preview / Back). Preserves syntax coloring,
 * autocomplete & next-line suggestions, diagnostics, AI Coding Helper, and Coding Symbol Keyboard.
 */
@Composable
fun CodeBaseFullScreenIdeDialog(
    viewModel: JarvisViewModel,
    fileName: String,
    language: CodeLanguage,
    editorValue: TextFieldValue,
    settings: EditorSettings,
    onPushEdit: (TextFieldValue) -> Unit,
    onSave: () -> Unit,
    onPreview: () -> Unit,
    onExitFullScreen: () -> Unit
) {
    val langAccent = languageAccentColor(language)
    val aiLabResult by viewModel.aiLabResultState.collectAsState()
    var showTopMenu by remember { mutableStateOf(false) }
    var saveFeedbackText by remember { mutableStateOf<String?>(null) }
    var showAiHelper by remember { mutableStateOf(false) }
    var aiQuestion by remember { mutableStateOf("") }
    var aiHelperReply by remember { mutableStateOf("") }
    var aiHelperCodeSnippet by remember { mutableStateOf<String?>(null) }
    var awaitingAiHelperResponse by remember { mutableStateOf(false) }

    LaunchedEffect(aiLabResult, awaitingAiHelperResponse) {
        val res = aiLabResult ?: return@LaunchedEffect
        if (awaitingAiHelperResponse && res.tool == AiLabToolKind.EXPLAINER) {
            aiHelperReply = res.details.ifBlank { res.summary }
            aiHelperCodeSnippet = res.proposedReplacementCode ?: Regex("```[a-zA-Z0-9_+-]*\\s*\\n([\\s\\S]*?)```")
                .find(aiHelperReply)?.groupValues?.getOrNull(1)?.trim()
            awaitingAiHelperResponse = false
        }
    }

    val diagnostics = remember(editorValue.text, language) {
        CodeAnalysisAndFormattingTools.inspectDiagnostics(language, editorValue.text)
    }
    val nextChips = remember(editorValue.text, editorValue.selection, language) {
        if (settings.showNextLineSuggestions) {
            SmartCodeEditorController.getNextLineSuggestions(editorValue.text, editorValue.selection.start, language)
        } else emptyList()
    }
    val autoChips = remember(editorValue.text, editorValue.selection, language) {
        if (settings.showAutocomplete) {
            SmartCodeEditorController.getAutocompleteSuggestions(editorValue.text, editorValue.selection.start, language)
        } else emptyList()
    }

    val lines = remember(editorValue.text) { editorValue.text.lines() }
    val errorLines = remember(diagnostics) { diagnostics.map { it.line }.toSet() }
    val cursorLine = remember(editorValue.text, editorValue.selection) {
        editorValue.text.substring(0, editorValue.selection.start.coerceIn(0, editorValue.text.length)).count { it == '\n' } + 1
    }
    val visualTransformation = remember(language) { CodeSyntaxVisualTransformation(language) }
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

    fun insertSymbolAtCursor(token: String) {
        val start = editorValue.selection.min.coerceIn(0, editorValue.text.length)
        val end = editorValue.selection.max.coerceIn(0, editorValue.text.length)
        val actualInsert = if (token == "Tab") "    " else token
        val updated = StringBuilder(editorValue.text).replace(start, end, actualInsert).toString()
        val nextCursor = when (actualInsert) {
            "{}", "()", "[]", "\"\"", "''" -> start + 1
            else -> start + actualInsert.length
        }
        onPushEdit(TextFieldValue(updated, TextRange(nextCursor)))
    }

    Dialog(
        onDismissRequest = onExitFullScreen,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler { onExitFullScreen() }
        Surface(
            color = Color(0xFF0B0E14),
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
                .testTag("codebase_fullscreen_overlay")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Single-button Top Bar as requested: displays ONLY ONE menu button with Save / Preview / Back
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ChatGptAiSurface)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = fileName.ifBlank { "untitled.${language.extension}" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = saveFeedbackText ?: "${language.displayName} • Ln $cursorLine/${lines.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (saveFeedbackText != null) EmeraldOnline else TextSecondary
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showTopMenu = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("codebase_fullscreen_menu_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "IDE Menu (Save, Preview, Back)",
                                tint = Color.White
                            )
                        }

                        DropdownMenu(
                            expanded = showTopMenu,
                            onDismissRequest = { showTopMenu = false },
                            containerColor = ChatGptPopupSurface
                        ) {
                            DropdownMenuItem(
                                text = { Text("Save", color = Color.White, fontWeight = FontWeight.Medium) },
                                leadingIcon = { Icon(Icons.Filled.Save, contentDescription = null, tint = EmeraldOnline) },
                                onClick = {
                                    showTopMenu = false
                                    onSave()
                                    saveFeedbackText = "Saved $fileName"
                                },
                                modifier = Modifier.testTag("codebase_fullscreen_save_btn")
                            )
                            DropdownMenuItem(
                                text = { Text("Preview", color = Color.White, fontWeight = FontWeight.Medium) },
                                leadingIcon = { Icon(Icons.Filled.Visibility, contentDescription = null, tint = ChatGptSendBlue) },
                                onClick = {
                                    showTopMenu = false
                                    onPreview()
                                },
                                modifier = Modifier.testTag("codebase_fullscreen_preview_btn")
                            )
                            DropdownMenuItem(
                                text = { Text("Back", color = Color.White, fontWeight = FontWeight.Medium) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = StarkGold) },
                                onClick = {
                                    showTopMenu = false
                                    onExitFullScreen()
                                },
                                modifier = Modifier.testTag("codebase_fullscreen_back_btn")
                            )
                        }
                    }
                }

                // Suggestions, Diagnostics & AI Helper Toggle bar kept inside fullscreen IDE
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ChatGptBackground)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = if (showAiHelper) ChatGptSendBlue.copy(alpha = 0.25f) else ChatGptComposerSurface,
                        border = BorderStroke(1.dp, if (showAiHelper) ChatGptSendBlue else HudSurfaceBorder),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .clickable { showAiHelper = !showAiHelper }
                            .testTag("codebase_fullscreen_ai_help_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = ChatGptSendBlue, modifier = Modifier.size(14.dp))
                            Text("AI Code Helper", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (diagnostics.isNotEmpty()) {
                        Surface(
                            color = AlertCrimson.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, AlertCrimson),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "⚠ ${diagnostics.size} issue(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = AlertCrimson,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }

                    nextChips.take(4).forEach { snippet ->
                        Surface(
                            color = ArcCyan.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable {
                                val pos = editorValue.selection.start.coerceIn(0, editorValue.text.length)
                                val inserted = StringBuilder(editorValue.text).insert(pos, "\n$snippet").toString()
                                val cursorInsideTag = snippet.indexOf("</").takeIf { it > 0 }?.let { pos + 1 + it } ?: (pos + 1 + snippet.length)
                                onPushEdit(TextFieldValue(inserted, TextRange(cursorInsideTag)))
                            }
                        ) {
                            Text("↳ $snippet", style = MaterialTheme.typography.labelSmall, color = ArcCyan, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                        }
                    }

                    autoChips.take(10).forEach { comp ->
                        Surface(
                            color = ChatGptComposerSurface,
                            border = BorderStroke(1.dp, HudSurfaceBorder),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable {
                                onPushEdit(
                                    SmartCodeEditorController.applyAutocompleteSuggestion(
                                        current = editorValue,
                                        completion = comp
                                    )
                                )
                            }
                        ) {
                            Text(comp, style = MaterialTheme.typography.labelSmall, color = StarkGold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                        }
                    }
                }

                // Collapsible Inline AI Coding Helper inside the Fullscreen IDE
                AnimatedVisibility(visible = showAiHelper) {
                    Surface(
                        color = ChatGptComposerSurface,
                        border = BorderStroke(1.dp, ChatGptSendBlue.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Ask J How to Write ${language.displayName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                IconButton(onClick = { showAiHelper = false }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Filled.Close, contentDescription = "Close AI Helper", tint = TextSecondary, modifier = Modifier.size(16.dp))
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = aiQuestion,
                                    onValueChange = { aiQuestion = it },
                                    placeholder = { Text("e.g. How can I write a loop or function?", color = TextMuted) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("codebase_fullscreen_ai_input"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = ChatGptSendBlue,
                                        unfocusedBorderColor = HudSurfaceBorder,
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White
                                    )
                                )
                                Button(
                                    onClick = {
                                        val q = aiQuestion.trim().ifBlank { "Explain how to write this ${language.displayName} file cleanly" }
                                        val localGuide = viewModel.inventoryWorkspaceEngine.answerCodeBaseQuestion(
                                            fileName = fileName,
                                            language = language,
                                            code = editorValue.text,
                                            question = q
                                        )
                                        val refGuide = viewModel.aiLabEngine.querySupportDocumentation(language, q, editorValue.text)
                                        val combinedLocal = buildString {
                                            appendLine(localGuide)
                                            if (refGuide.isNotBlank()) {
                                                appendLine()
                                                append(refGuide.take(650))
                                            }
                                        }.trim()
                                        aiHelperReply = combinedLocal
                                        aiHelperCodeSnippet = Regex("```[a-zA-Z0-9_+-]*\\s*\\n([\\s\\S]*?)```")
                                            .find(combinedLocal)?.groupValues?.getOrNull(1)?.trim()
                                        awaitingAiHelperResponse = true
                                        viewModel.runAiLabTool(
                                            tool = AiLabToolKind.EXPLAINER,
                                            fileName = fileName,
                                            language = language,
                                            code = editorValue.text,
                                            promptOrInstruction = q,
                                            allowOnlineAi = true
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ChatGptSendBlue, contentColor = Color.White),
                                    modifier = Modifier.testTag("codebase_fullscreen_ai_ask_btn")
                                ) {
                                    Text(if (awaitingAiHelperResponse) "..." else "Ask")
                                }
                            }
                            if (aiHelperReply.isNotBlank()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 220.dp)
                                        .background(ChatGptBackground, RoundedCornerShape(8.dp))
                                        .verticalScroll(rememberScrollState())
                                        .padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = aiHelperReply,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (!aiHelperCodeSnippet.isNullOrBlank()) {
                                            Button(
                                                onClick = { insertSymbolAtCursor(aiHelperCodeSnippet.orEmpty()) },
                                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline, contentColor = Color.Black),
                                                modifier = Modifier.testTag("codebase_fullscreen_ai_insert_btn")
                                            ) {
                                                Text("Insert Solution")
                                            }
                                        }
                                        OutlinedButton(onClick = {
                                            insertSymbolAtCursor(language.starterSnippet)
                                        }) {
                                            Text("Insert Starter")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // True Full-Screen Code Canvas with Line Numbers + Colored Syntax Highlighting
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color(0xFF0D1017))
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                        .onSizeChanged { editorViewportHeightPx = it.height }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(editorScrollState)
                    ) {
                        if (settings.showLineNumbers) {
                            Column(
                                modifier = Modifier
                                    .width(40.dp)
                                    .padding(end = 6.dp)
                            ) {
                                lines.indices.forEach { idx ->
                                    val ln = idx + 1
                                    val isCur = ln == cursorLine
                                    val hasErr = errorLines.contains(ln)
                                    Text(
                                        text = if (hasErr) "!$ln" else "$ln",
                                        fontSize = (settings.fontSizeSp - 1).sp,
                                        fontFamily = FontFamily.Monospace,
                                        lineHeight = (settings.fontSizeSp + 7).sp,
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

                        BasicTextField(
                            value = editorValue,
                            onValueChange = { incoming ->
                                saveFeedbackText = null
                                val processed = SmartCodeEditorController.processTextChange(
                                    previous = editorValue,
                                    incoming = incoming,
                                    language = language,
                                    settings = settings
                                )
                                onPushEdit(processed)
                            },
                            onTextLayout = { textLayoutResult = it },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = settings.fontSizeSp.sp,
                                color = TextPrimary,
                                lineHeight = (settings.fontSizeSp + 7).sp
                            ),
                            cursorBrush = SolidColor(langAccent),
                            visualTransformation = visualTransformation,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(horizontal = 4.dp)
                                .testTag("codebase_fullscreen_editor_input")
                        )
                    }
                }

                // Coding Symbol Keyboard Bar (all coding symbols & indentation keys at one tap)
                CodingSymbolKeyboardBar(
                    onInsertSymbol = ::insertSymbolAtCursor
                )
            }
        }
    }
}

@Composable
fun CodingSymbolKeyboardBar(
    onInsertSymbol: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val codingSymbols = remember {
        listOf(
            "Tab", "{", "}", "(", ")", "[", "]", "<", ">",
            ";", ":", "=", "+", "-", "*", "/", "&", "|",
            "!", "?", "\"", "'", "_", "$", "#", "@", ".", ",",
            "=>", "->", "()" , "{}"
        )
    }

    Surface(
        color = ChatGptAiSurface,
        border = BorderStroke(1.dp, HudSurfaceBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("codebase_symbol_keyboard_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            codingSymbols.forEach { sym ->
                Surface(
                    color = ChatGptComposerSurface,
                    border = BorderStroke(1.dp, HudSurfaceBorder),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .clickable { onInsertSymbol(sym) }
                        .testTag("codebase_sym_key_${sym.replace(" ", "_")}")
                ) {
                    Text(
                        text = sym,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (sym == "Tab" || sym == "=>" || sym == "->") StarkGold else Color.White,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}
