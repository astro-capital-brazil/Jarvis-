package com.example.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.StudyBrainProvider
import com.example.data.SupabaseAiClient
import com.example.model.StudyMessage
import com.example.model.StudyPersona
import com.example.model.StudySession
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LearnStudyScreen(
    session: StudySession?,
    allSessions: List<StudySession>,
    isThinking: Boolean,
    streamingReply: String?,
    onBack: () -> Unit,
    onNewChat: () -> Unit,
    onSelectSession: (String) -> Unit,
    onSwitchPersona: (StudyPersona) -> Unit,
    onSendMessage: (String) -> Unit,
    onUploadPdf: (Uri) -> Unit,
    onUploadImage: (Uri) -> Unit,
    onSearchPdfHint: (String) -> Unit,
    onVoiceMicClick: () -> Unit,
    activeBrainLabel: String = "Supabase (Groq/OR/OpenAI)",
    selectedProvider: StudyBrainProvider = StudyBrainProvider.AUTO,
    onSelectProvider: (StudyBrainProvider) -> Unit = {},
    edgeFunctionSlug: String = SupabaseAiClient.DEFAULT_EDGE_FUNCTION,
    onUpdateEdgeSlug: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    var inputState by remember { mutableStateOf("") }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showAttachDialog by remember { mutableStateOf(false) }
    var showSearchPdfDialog by remember { mutableStateOf(false) }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onUploadPdf(uri)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            onUploadImage(uri)
        }
    }

    val activePersona = session?.persona ?: StudyPersona.JARVIS_2_1
    val messages = session?.messages.orEmpty()
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, streamingReply) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        // Top bar: Menu (left) + Title "Study with J" + New Chat (right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(HudSurface)
                .border(BorderStroke(1.dp, HudSurfaceBorder))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("learn_study_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }

                IconButton(
                    onClick = { showHistoryDialog = true },
                    modifier = Modifier.testTag("learn_study_menu_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Menu,
                        contentDescription = "Study History Menu",
                        tint = ArcCyan
                    )
                }

                Column(modifier = Modifier.padding(start = 4.dp)) {
                    Text(
                        text = "Study with J",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = session?.pdfTitle ?: session?.title ?: "Interactive Socratic Study",
                        style = MaterialTheme.typography.labelSmall,
                        color = StarkGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 160.dp)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                // Persona Toggle Pill: Jarvis 1.0 vs Jarvis 2.1
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(HudSurfaceElevated)
                        .border(1.dp, HudSurfaceBorder, RoundedCornerShape(12.dp))
                        .padding(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (activePersona == StudyPersona.JARVIS_1_0) ArcCyan else Color.Transparent)
                            .clickable { onSwitchPersona(StudyPersona.JARVIS_1_0) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("learn_study_v1_btn")
                    ) {
                        Text(
                            text = "1.0",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (activePersona == StudyPersona.JARVIS_1_0) ObsidianBlack else TextSecondary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (activePersona == StudyPersona.JARVIS_2_1) StarkGold else Color.Transparent)
                            .clickable { onSwitchPersona(StudyPersona.JARVIS_2_1) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("learn_study_v2_btn")
                    ) {
                        Text(
                            text = "2.1",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (activePersona == StudyPersona.JARVIS_2_1) ObsidianBlack else TextSecondary
                        )
                    }
                }

                IconButton(
                    onClick = onNewChat,
                    modifier = Modifier.testTag("learn_study_new_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "New Chat",
                        tint = ArcCyan
                    )
                }
            }
        }

        // Active Handout / PDF indicator
        if (session?.pdfTitle != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(HudSurfaceElevated)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = null,
                        tint = StarkGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Studying: ${session.pdfTitle}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "Tap + to change",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.clickable { showAttachDialog = true }
                )
            }
        }

        // Middle: Clean ChatGPT-style conversation list
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (messages.isEmpty() && streamingReply.isNullOrBlank()) {
                // Empty state greeting
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(HudSurfaceElevated)
                            .border(1.dp, ArcCyan, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.School,
                            contentDescription = null,
                            tint = ArcCyan,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Study with J",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (activePersona == StudyPersona.JARVIS_2_1) {
                            "Jarvis 2.1 teaches bit-by-bit like teaching a child.\nEveryday examples + \"Do you understand this part?\""
                        } else {
                            "Jarvis 1.0 delivers complete, clear explanations in one response."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(HudSurfaceElevated)
                                .border(1.dp, ArcCyan.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                                .clickable { showAttachDialog = true }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text("+ Attach Handout", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(HudSurfaceElevated)
                                .border(1.dp, StarkGold.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                                .clickable { showSearchPdfDialog = true }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text("🔍 Find PDF", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        StudyChatBubble(msg = msg)
                    }

                    if (!streamingReply.isNullOrBlank()) {
                        item {
                            StudyChatBubble(
                                msg = StudyMessage(
                                    id = "streaming",
                                    isFromUser = false,
                                    text = streamingReply
                                )
                            )
                        }
                    }

                    if (isThinking && streamingReply.isNullOrBlank()) {
                        item {
                            Row(
                                modifier = Modifier
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(HudSurfaceElevated)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = ArcCyan,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "J is thinking...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Bar: [+] [Type a message...] [Mic] [Send]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(HudSurface)
                .border(BorderStroke(1.dp, HudSurfaceBorder))
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { showAttachDialog = true },
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(HudSurfaceElevated)
                    .testTag("learn_study_attach_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Attach PDF or Photo",
                    tint = ArcCyan
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            OutlinedTextField(
                value = inputState,
                onValueChange = { inputState = it },
                placeholder = {
                    Text(
                        text = if (activePersona == StudyPersona.JARVIS_2_1 && session?.awaitingUnderstandConfirm == true) {
                            "Say 'Yes' to advance, or ask..."
                        } else "Type a message...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        maxLines = 1
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("learn_study_input_field"),
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ArcCyan,
                    unfocusedBorderColor = HudSurfaceBorder,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = HudSurfaceElevated,
                    unfocusedContainerColor = HudSurfaceElevated
                ),
                maxLines = 3
            )

            Spacer(modifier = Modifier.width(6.dp))

            IconButton(
                onClick = onVoiceMicClick,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(HudSurfaceElevated)
                    .testTag("learn_study_mic_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Mic,
                    contentDescription = "Voice Input",
                    tint = StarkGold
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            IconButton(
                onClick = {
                    val toSend = inputState.trim()
                    if (toSend.isNotBlank()) {
                        inputState = ""
                        onSendMessage(toSend)
                    }
                },
                enabled = inputState.isNotBlank(),
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (inputState.isNotBlank()) ArcCyan else HudSurfaceElevated)
                    .testTag("learn_study_send_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send",
                    tint = if (inputState.isNotBlank()) ObsidianBlack else TextMuted
                )
            }
        }
    }

    // Attach Dialog: Upload PDF or Photo or Search
    if (showAttachDialog) {
        Dialog(onDismissRequest = { showAttachDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = HudSurface),
                border = BorderStroke(1.dp, ArcCyan),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(0.92f)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "ATTACH TO STUDY",
                        style = MaterialTheme.typography.titleMedium,
                        color = ArcCyan,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(HudSurfaceElevated)
                            .clickable {
                                showAttachDialog = false
                                pdfPickerLauncher.launch(arrayOf("application/pdf"))
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = StarkGold)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Upload Handout (PDF)", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("Picks from phone storage or downloads", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(HudSurfaceElevated)
                            .clickable {
                                showAttachDialog = false
                                imagePickerLauncher.launch("image/*")
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, tint = ArcCyan)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Upload Study Photo / Diagram", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("Snaps or picks textbook diagrams & notes", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(HudSurfaceElevated)
                            .clickable {
                                showAttachDialog = false
                                showSearchPdfDialog = true
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = EmeraldOnline)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Ask J to Find Saved PDF", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("Type course code e.g. PHY 202 or MEE 201", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Divider(color = HudSurfaceBorder)

                    // Study Brain Engine Selector (Supabase OpenAI / Groq / OpenRouter)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "STUDY BRAIN ENGINE",
                            style = MaterialTheme.typography.labelMedium,
                            color = StarkGold,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Active: $activeBrainLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldOnline
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                StudyBrainProvider.AUTO to "Auto",
                                StudyBrainProvider.GROQ to "Groq",
                                StudyBrainProvider.OPENROUTER to "OpenRouter",
                                StudyBrainProvider.OPENAI to "OpenAI"
                            ).forEach { (provider, label) ->
                                val active = selectedProvider == provider
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (active) ArcCyan else HudSurfaceElevated)
                                        .border(1.dp, if (active) ArcCyan else HudSurfaceBorder, RoundedCornerShape(8.dp))
                                        .clickable { onSelectProvider(provider) }
                                        .padding(vertical = 8.dp)
                                        .testTag("study_brain_${provider.id}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) ObsidianBlack else TextSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        var slugDraft by remember(edgeFunctionSlug) { mutableStateOf(edgeFunctionSlug) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = slugDraft,
                                onValueChange = { slugDraft = it },
                                label = { Text("Supabase Function Slug", style = MaterialTheme.typography.labelSmall) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ArcCyan,
                                    unfocusedBorderColor = HudSurfaceBorder,
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                )
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(StarkGold)
                                    .clickable {
                                        if (slugDraft.isNotBlank()) onUpdateEdgeSlug(slugDraft.trim())
                                    }
                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                            ) {
                                Text("Save", color = ObsidianBlack, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    // Search PDF dialog
    if (showSearchPdfDialog) {
        var query by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { showSearchPdfDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = HudSurface),
                border = BorderStroke(1.dp, StarkGold),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(0.92f)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "FIND HANDOUT ON PHONE",
                        style = MaterialTheme.typography.titleMedium,
                        color = StarkGold,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("e.g. PHY 202, Thermodynamics, MEE 201", color = TextMuted) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = StarkGold,
                            unfocusedBorderColor = HudSurfaceBorder,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(StarkGold)
                                .clickable {
                                    if (query.isNotBlank()) {
                                        showSearchPdfDialog = false
                                        onSearchPdfHint(query.trim())
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text("Find Handout", color = ObsidianBlack, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // History Menu Modal: Unlimited saved sessions
    if (showHistoryDialog) {
        Dialog(onDismissRequest = { showHistoryDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = HudSurface),
                border = BorderStroke(1.dp, ArcCyan),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth(0.96f)
                    .fillMaxHeight(0.78f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.History, contentDescription = null, tint = ArcCyan)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "STUDY HISTORY",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        IconButton(onClick = { showHistoryDialog = false }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextSecondary)
                        }
                    }

                    Text(
                        text = "Unlimited saved topics. Tap any old study to continue where you stopped.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Divider(color = HudSurfaceBorder)
                    Spacer(modifier = Modifier.height(8.dp))

                    if (allSessions.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("No saved study sessions yet.", color = TextSecondary)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(allSessions, key = { it.id }) { item ->
                                val isSelected = item.id == session?.id
                                val dateStr = SimpleDateFormat("MMM dd, h:mm a", Locale.US)
                                    .format(Date(item.updatedAtMillis))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isSelected) ArcCyan.copy(alpha = 0.20f) else HudSurfaceElevated)
                                        .border(
                                            1.dp,
                                            if (isSelected) ArcCyan else HudSurfaceBorder,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable {
                                            showHistoryDialog = false
                                            onSelectSession(item.id)
                                        }
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSelected) ArcCyan else Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${item.messages.size} messages • ${item.persona.label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                        Text(
                                            text = dateStr,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ArcCyan)
                            .clickable {
                                showHistoryDialog = false
                                onNewChat()
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+ Start Fresh Study",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = ObsidianBlack
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudyChatBubble(msg: StudyMessage) {
    val isUser = msg.isFromUser
    val uriHandler = LocalUriHandler.current
    val annotatedBody = remember(msg.text, isUser) {
        val urlRegex = Regex("https?://[^\\s)\\]>]+")
        buildAnnotatedString {
            var lastIndex = 0
            for (match in urlRegex.findAll(msg.text)) {
                if (match.range.first > lastIndex) {
                    append(msg.text.substring(lastIndex, match.range.first))
                }
                val url = match.value.trimEnd('.', ',', ';')
                withLink(
                    LinkAnnotation.Url(
                        url = url,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = if (isUser) ObsidianBlack else ArcCyan,
                                textDecoration = TextDecoration.Underline,
                                fontWeight = FontWeight.Medium
                            )
                        ),
                        linkInteractionListener = {
                            runCatching { uriHandler.openUri(url) }
                        }
                    )
                ) {
                    append(url)
                }
                lastIndex = match.range.first + url.length
            }
            if (lastIndex < msg.text.length) {
                append(msg.text.substring(lastIndex))
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isUser) 16.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 16.dp
                    )
                )
                .background(if (isUser) ArcCyan else HudSurfaceElevated)
                .border(
                    1.dp,
                    if (isUser) ArcCyan else HudSurfaceBorder,
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isUser) 16.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 16.dp
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (!msg.attachmentLabel.isNullOrBlank()) {
                Text(
                    text = "📎 ${msg.attachmentLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isUser) ObsidianBlack.copy(alpha = 0.8f) else StarkGold,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
            }

            Text(
                text = annotatedBody,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isUser) ObsidianBlack else Color.White,
                lineHeight = 20.sp
            )
        }
    }
}
