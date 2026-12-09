package com.example.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.StudyBrainProvider
import com.example.data.SupabaseAiClient
import com.example.model.PendingImageAttachment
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
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LearnStudyScreen(
    session: StudySession?,
    allSessions: List<StudySession>,
    isThinking: Boolean,
    streamingReply: String?,
    orchestratorStatusText: String? = null,
    pendingStudyImage: PendingImageAttachment? = null,
    replyTarget: StudyMessage? = null,
    isVoiceListening: Boolean = false,
    partialTranscript: String = "",
    onBack: () -> Unit,
    onNewChat: () -> Unit,
    onSelectSession: (String) -> Unit,
    onSwitchPersona: (StudyPersona) -> Unit,
    onSendMessage: (String) -> Unit,
    onUploadPdf: (Uri) -> Unit,
    onUploadImage: (Uri) -> Unit,
    onClearPendingImage: () -> Unit = {},
    onReplyMessage: (StudyMessage) -> Unit = {},
    onClearReply: () -> Unit = {},
    onSpeakText: (String) -> Unit = {},
    onSaveNote: (String) -> Unit = {},
    onSearchPdfHint: (String) -> Unit,
    onVoiceMicClick: () -> Unit,
    activeBrainLabel: String = "Supabase (Groq/OR/OpenAI)",
    selectedProvider: StudyBrainProvider = StudyBrainProvider.AUTO,
    onSelectProvider: (StudyBrainProvider) -> Unit = {},
    edgeFunctionSlug: String = SupabaseAiClient.DEFAULT_EDGE_FUNCTION,
    onUpdateEdgeSlug: (String) -> Unit = {},
    draftText: String = "",
    onDraftChange: (String) -> Unit = {},
    onEditMessage: (String, String) -> Unit = { _, _ -> },
    onGenerateImage: (String) -> Unit = {},
    onRefineImage: (String, String?) -> Unit = { _, _ -> },
    onSaveImageToGallery: (String) -> Unit = {},
    onShareFile: (String, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val clipboard = LocalClipboardManager.current
    val inputFocusRequester = remember { FocusRequester() }
    var inputState by remember(draftText) { mutableStateOf(draftText) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showAttachDialog by remember { mutableStateOf(false) }
    var showSearchPdfDialog by remember { mutableStateOf(false) }
    var previewImagePair by remember { mutableStateOf<Pair<String, String>?>(null) }
    var previewDocPair by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var editingMessageTarget by remember { mutableStateOf<StudyMessage?>(null) }
    var editDraftText by remember { mutableStateOf("") }
    var studyRefinePath by remember { mutableStateOf<String?>(null) }
    var studyRefinePrompt by remember { mutableStateOf("") }
    var showStudyImageGenDialog by remember { mutableStateOf(false) }
    var studyImagePromptInput by remember { mutableStateOf("") }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onUploadPdf(uri)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onUploadImage(uri)
        }
    }

    val activePersona = session?.persona ?: StudyPersona.JARVIS_2_1
    val messages = session?.messages.orEmpty()
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, streamingReply, isThinking) {
        val total = messages.size + (if (!streamingReply.isNullOrBlank()) 1 else 0) + (if (isThinking) 1 else 0)
        if (total > 0) {
            listState.animateScrollToItem((total - 1).coerceAtLeast(0))
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .navigationBarsPadding()
            .imePadding()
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
                    Text(
                        text = "Welcome.",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "What can I help you study with today?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(
                            "Explain this chapter step-by-step",
                            "Create practice quiz questions",
                            "Summarize key study points",
                            "Attach handout PDF"
                        ).forEach { prompt ->
                            Surface(
                                color = HudSurface,
                                border = BorderStroke(1.dp, HudSurfaceBorder),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (prompt.contains("Attach")) showAttachDialog = true
                                        else onSendMessage(prompt)
                                    }
                            ) {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                                )
                            }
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
                        StudyChatBubble(
                            msg = msg,
                            onCopy = { txt -> clipboard.setText(AnnotatedString(txt)) },
                            onReply = { onReplyMessage(msg) },
                            onEdit = {
                                editingMessageTarget = msg
                                editDraftText = msg.text
                            },
                            onSaveNote = onSaveNote,
                            onSpeak = onSpeakText,
                            onOpenImagePreview = { path, label -> previewImagePair = path to label },
                            onOpenDocPreview = { path, label, fallback -> previewDocPair = Triple(path, label, fallback) },
                            onRefineImage = { path ->
                                studyRefinePath = path
                                studyRefinePrompt = ""
                            },
                            onSaveToGallery = onSaveImageToGallery,
                            onShareFile = onShareFile
                        )
                    }

                    if (!streamingReply.isNullOrBlank()) {
                        item {
                            StudyChatBubble(
                                msg = StudyMessage(
                                    id = "streaming",
                                    isFromUser = false,
                                    text = streamingReply
                                ),
                                isStreaming = true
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
                                    text = orchestratorStatusText?.takeIf { it.isNotBlank() } ?: "J is thinking...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isVoiceListening) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(HudSurface)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Mic, contentDescription = null, tint = StarkGold, modifier = Modifier.size(16.dp))
                Text(
                    text = if (partialTranscript.isNotBlank()) partialTranscript else "Listening for your study question...",
                    style = MaterialTheme.typography.labelMedium,
                    color = StarkGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (replyTarget != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(HudSurface)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(HudSurfaceElevated)
                    .border(1.dp, StarkGold.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null, tint = StarkGold, modifier = Modifier.size(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (replyTarget.isFromUser) "Replying to yourself" else "Replying to J",
                        style = MaterialTheme.typography.labelSmall,
                        color = StarkGold,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = replyTarget.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onClearReply, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Cancel reply", tint = TextMuted, modifier = Modifier.size(16.dp))
                }
            }
        }

        if (pendingStudyImage != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(HudSurface)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(HudSurfaceElevated)
                    .border(1.dp, ArcCyan.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    bitmap = pendingStudyImage.bitmap.asImageBitmap(),
                    contentDescription = "Staged study image",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${pendingStudyImage.label} ready",
                        style = MaterialTheme.typography.labelMedium,
                        color = ArcCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Type what you want J to do with this photo, then tap Send",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onClearPendingImage, modifier = Modifier.testTag("learn_study_clear_image_btn")) {
                    Icon(Icons.Filled.Close, contentDescription = "Remove staged image", tint = TextMuted)
                }
            }
        }

        // Bottom Bar: [+] [Message JARVIS...] [Mic] [Send]
        val canSend = inputState.isNotBlank() || pendingStudyImage != null
        val triggerSend: () -> Unit = {
            val toSend = inputState.trim()
            if (toSend.isNotBlank() || pendingStudyImage != null) {
                inputState = ""
                onDraftChange("")
                onSendMessage(toSend)
                runCatching { inputFocusRequester.requestFocus() }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(HudSurface)
                .border(BorderStroke(1.dp, HudSurfaceBorder))
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            IconButton(
                onClick = { showAttachDialog = true },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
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
                onValueChange = {
                    inputState = it
                    onDraftChange(it)
                },
                placeholder = {
                    Text(
                        text = if (activePersona == StudyPersona.JARVIS_2_1 && session?.awaitingUnderstandConfirm == true) {
                            "Say 'Yes' to advance, or ask..."
                        } else "Message JARVIS...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        maxLines = 1
                    )
                },
                singleLine = false,
                keyboardOptions = KeyboardOptions.Default,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(inputFocusRequester)
                    .testTag("learn_study_input_field"),
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ArcCyan,
                    unfocusedBorderColor = HudSurfaceBorder,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = ArcCyan,
                    focusedContainerColor = HudSurfaceElevated,
                    unfocusedContainerColor = HudSurfaceElevated
                ),
                minLines = 1,
                maxLines = 6
            )

            Spacer(modifier = Modifier.width(6.dp))

            Surface(
                onClick = onVoiceMicClick,
                shape = CircleShape,
                color = if (isVoiceListening) StarkGold else ArcCyan.copy(alpha = 0.22f),
                border = BorderStroke(1.5.dp, if (isVoiceListening) StarkGold else ArcCyan),
                modifier = Modifier
                    .size(44.dp)
                    .testTag("tiny_jarvis_orb_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isVoiceListening) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = "Listening...",
                            tint = ObsidianBlack,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Text(
                            text = "J",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            color = ArcCyan
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            IconButton(
                onClick = onVoiceMicClick,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (isVoiceListening) StarkGold.copy(alpha = 0.25f) else HudSurfaceElevated)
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
                onClick = triggerSend,
                enabled = canSend,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (canSend) ArcCyan else HudSurfaceElevated)
                    .testTag("learn_study_send_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send",
                    tint = if (canSend) ObsidianBlack else TextMuted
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
                                imagePickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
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
                            Text("Search by course code, document title, or topic", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(HudSurfaceElevated)
                            .clickable {
                                showAttachDialog = false
                                showStudyImageGenDialog = true
                            }
                            .padding(14.dp)
                            .testTag("learn_study_generate_image_btn"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = StarkGold)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Generate AI Diagram / Image", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("Create illustrations, schematics, or study visuals", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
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

    if (previewImagePair != null) {
        val (imgPath, caption) = previewImagePair!!
        ZoomableImageViewerDialog(
            imagePath = imgPath,
            caption = caption,
            onDismiss = { previewImagePair = null },
            onSaveToGallery = { onSaveImageToGallery(imgPath) },
            onShare = { onShareFile(imgPath, "image/png") },
            onRefine = {
                studyRefinePath = imgPath
                studyRefinePrompt = ""
            }
        )
    }

    if (previewDocPair != null) {
        val (docPath, docTitle, fallback) = previewDocPair!!
        DocumentPreviewDialog(
            filePath = docPath,
            title = docTitle,
            fallbackText = fallback,
            onDismiss = { previewDocPair = null },
            onShare = { onShareFile(docPath, "application/pdf") }
        )
    }

    if (editingMessageTarget != null) {
        val target = editingMessageTarget!!
        BackHandler { editingMessageTarget = null }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable { editingMessageTarget = null }
                .padding(18.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = HudSurface,
                border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .clickable(enabled = false) {}
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Edit Study Message", color = ArcCyan, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = editDraftText,
                        onValueChange = { editDraftText = it },
                        placeholder = { Text("Update question and regenerate", color = TextMuted) },
                        singleLine = false,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ArcCyan,
                            unfocusedBorderColor = HudSurfaceBorder,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 84.dp, max = 160.dp)
                            .testTag("study_edit_message_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { editingMessageTarget = null }) {
                            Text("Cancel", color = TextSecondary)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val updated = editDraftText.trim()
                                if (updated.isNotBlank()) {
                                    editingMessageTarget = null
                                    onEditMessage(target.id, updated)
                                }
                            },
                            enabled = editDraftText.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                            modifier = Modifier.testTag("study_edit_resend_btn")
                        ) {
                            Text("Save & Resend", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (studyRefinePath != null) {
        val targetPath = studyRefinePath!!
        AlertDialog(
            onDismissRequest = { studyRefinePath = null },
            containerColor = HudSurface,
            title = { Text("Refine Study Visual", color = StarkGold, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = studyRefinePrompt,
                    onValueChange = { studyRefinePrompt = it },
                    label = { Text("Describe visual changes") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StarkGold,
                        unfocusedBorderColor = HudSurfaceBorder,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val instr = studyRefinePrompt.trim()
                        if (instr.isNotBlank()) {
                            studyRefinePath = null
                            onRefineImage(instr, targetPath)
                        }
                    },
                    enabled = studyRefinePrompt.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack)
                ) {
                    Text("Refine", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { studyRefinePath = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    if (showStudyImageGenDialog) {
        BackHandler { showStudyImageGenDialog = false }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable { showStudyImageGenDialog = false }
                .padding(18.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = HudSurface,
                border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .clickable(enabled = false) {}
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Generate Study Diagram / Image", color = ArcCyan, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = studyImagePromptInput,
                        onValueChange = { studyImagePromptInput = it },
                        placeholder = { Text("e.g. Labeled Carnot heat engine cycle diagram", color = TextMuted) },
                        singleLine = false,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ArcCyan,
                            unfocusedBorderColor = HudSurfaceBorder,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 84.dp, max = 160.dp)
                            .testTag("study_image_gen_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showStudyImageGenDialog = false }) {
                            Text("Cancel", color = TextSecondary)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val prompt = studyImagePromptInput.trim()
                                if (prompt.isNotBlank()) {
                                    showStudyImageGenDialog = false
                                    studyImagePromptInput = ""
                                    onGenerateImage(prompt)
                                }
                            },
                            enabled = studyImagePromptInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                            modifier = Modifier.testTag("study_image_gen_confirm_btn")
                        ) {
                            Text("Generate", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun StudyChatBubble(
    msg: StudyMessage,
    isStreaming: Boolean = false,
    onCopy: (String) -> Unit = {},
    onReply: () -> Unit = {},
    onEdit: () -> Unit = {},
    onSaveNote: (String) -> Unit = {},
    onSpeak: (String) -> Unit = {},
    onOpenImagePreview: (String, String) -> Unit = { _, _ -> },
    onOpenDocPreview: (String, String, String) -> Unit = { _, _, _ -> },
    onRefineImage: (String) -> Unit = {},
    onSaveToGallery: (String) -> Unit = {},
    onShareFile: (String, String) -> Unit = { _, _ -> }
) {
    val isUser = msg.isFromUser
    val studioImagePath = remember(msg.text, msg.attachmentPath) {
        Regex("\\[STUDIO_IMG:([^\\]]+)\\]").find(msg.text)?.groupValues?.getOrNull(1)?.trim()
            ?: msg.attachmentPath?.takeIf { msg.attachmentMimeType?.startsWith("image/") == true || it.endsWith(".png", true) || it.endsWith(".jpg", true) }
    }
    val docAttachmentPath = remember(msg.attachmentPath, msg.attachmentMimeType) {
        msg.attachmentPath?.takeIf {
            msg.attachmentMimeType == "application/pdf" || it.endsWith(".pdf", true) || it.endsWith(".txt", true)
        }
    }
    val displayText = remember(msg.text) {
        msg.text.replace(Regex("\\n?\\[STUDIO_IMG:[^\\]]+\\]"), "").trim()
    }
    val previewBitmap = remember(studioImagePath) {
        if (studioImagePath.isNullOrBlank()) null
        else runCatching {
            val f = File(studioImagePath)
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
        }.getOrNull()
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 325.dp)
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
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!msg.attachmentLabel.isNullOrBlank()) {
                val isClickableDoc = !docAttachmentPath.isNullOrBlank()
                Surface(
                    color = if (isUser) ObsidianBlack.copy(alpha = 0.14f) else StarkGold.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.clickable(enabled = isClickableDoc || !studioImagePath.isNullOrBlank()) {
                        if (!docAttachmentPath.isNullOrBlank()) {
                            onOpenDocPreview(docAttachmentPath, msg.attachmentLabel, displayText)
                        } else if (!studioImagePath.isNullOrBlank()) {
                            onOpenImagePreview(studioImagePath, msg.attachmentLabel)
                        }
                    }
                ) {
                    Text(
                        text = if (isClickableDoc) "📄 ${msg.attachmentLabel} (Tap to preview)" else "📎 ${msg.attachmentLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUser) ObsidianBlack else StarkGold,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (displayText.isNotBlank()) {
                JarvisFormattedContent(
                    text = displayText,
                    textColor = if (isUser) ObsidianBlack else Color.White,
                    linkColor = if (isUser) ObsidianBlack else ArcCyan,
                    isUserBubble = isUser
                )
            }

            if (previewBitmap != null && !studioImagePath.isNullOrBlank()) {
                Image(
                    bitmap = previewBitmap,
                    contentDescription = msg.attachmentLabel ?: "Study Visual",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, HudSurfaceBorder, RoundedCornerShape(12.dp))
                        .clickable { onOpenImagePreview(studioImagePath, msg.attachmentLabel ?: "Study Visual") }
                )
                if (!isUser) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StudyActionChip("Save", Icons.Filled.Download, EmeraldOnline) { onSaveToGallery(studioImagePath) }
                        StudyActionChip("Refine", Icons.Filled.AutoAwesome, StarkGold) { onRefineImage(studioImagePath) }
                        StudyActionChip("Share", Icons.Filled.Share, ArcCyan) { onShareFile(studioImagePath, "image/png") }
                    }
                }
            }

            if (isUser && !isStreaming) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (msg.isEdited) {
                        Text(
                            text = "Edited",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = ObsidianBlack.copy(alpha = 0.7f),
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(ObsidianBlack.copy(alpha = 0.14f))
                            .clickable(onClick = onEdit)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("study_edit_msg_btn_${msg.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit Study Message", tint = ObsidianBlack, modifier = Modifier.size(12.dp))
                        Text("Edit", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = ObsidianBlack, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (!isUser && !isStreaming && displayText.length > 4) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudyActionChip("Copy", Icons.Filled.ContentCopy, TextSecondary) { onCopy(displayText) }
                    StudyActionChip("Reply", Icons.AutoMirrored.Filled.Reply, StarkGold) { onReply() }
                    StudyActionChip("Save Note", Icons.Filled.NoteAdd, EmeraldOnline) { onSaveNote(displayText) }
                    StudyActionChip("Read Aloud", Icons.Filled.VolumeUp, ArcCyan) { onSpeak(displayText) }
                }
            }
        }
    }
}

@Composable
private fun StudyActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(13.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = color)
    }
}
