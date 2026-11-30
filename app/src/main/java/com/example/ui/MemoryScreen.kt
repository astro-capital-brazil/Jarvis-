package com.example.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.SupabaseRepository
import com.example.model.NoteItem
import com.example.model.SavedImageItem
import com.example.model.SupabaseConfig
import com.example.model.UserProfileMemory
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

@Composable
fun MemoryScreen(
    profile: UserProfileMemory?,
    notes: List<NoteItem>,
    images: List<SavedImageItem>,
    supabaseConfig: SupabaseConfig,
    onSaveSupabaseConfig: (String, String) -> Unit,
    onTestSupabaseConnection: (String, String, (Boolean, String) -> Unit) -> Unit,
    onSyncNow: () -> Unit,
    onAddNote: (String, String, String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onDeleteImage: (String) -> Unit,
    onOpenEditProfile: () -> Unit,
    onUploadNewPhoto: () -> Unit,
    onReadNoteAloud: (NoteItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showConnectDialog by remember { mutableStateOf(false) }
    var showSqlSchemaDialog by remember { mutableStateOf(false) }
    var showAddNoteDialog by remember { mutableStateOf(false) }

    val clipboardManager = LocalClipboardManager.current

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Title
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Psychology, contentDescription = null, tint = ArcCyan)
                Text("JARVIS BRAIN & MEMORY", style = MaterialTheme.typography.titleMedium, color = ArcCyan)
            }
        }

        // 1. Supabase Cloud Sync Card
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, if (supabaseConfig.isConnected) EmeraldOnline.copy(alpha = 0.6f) else HudSurfaceBorder),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = if (supabaseConfig.isConnected) Icons.Filled.CloudDone else Icons.Filled.CloudSync,
                            contentDescription = null,
                            tint = if (supabaseConfig.isConnected) EmeraldOnline else StarkGold
                        )
                        Column {
                            Text("Supabase Cloud Memory", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (supabaseConfig.isConnected) "Connected & Auto-Syncing" else "Not Connected (Local Fallback)",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (supabaseConfig.isConnected) EmeraldOnline else TextSecondary
                            )
                        }
                    }
                }

                if (!supabaseConfig.lastSyncMessage.isNullOrBlank()) {
                    Text(
                        text = supabaseConfig.lastSyncMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = ArcCyan
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showConnectDialog = true },
                        modifier = Modifier.weight(1f).testTag("connect_supabase_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = ObsidianBlack),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Connect Supabase", style = MaterialTheme.typography.labelSmall)
                    }

                    OutlinedButton(
                        onClick = onSyncNow,
                        modifier = Modifier.weight(1f).testTag("sync_supabase_now_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sync All", style = MaterialTheme.typography.labelSmall)
                    }
                }

                TextButton(
                    onClick = { showSqlSchemaDialog = true },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("View Supabase SQL Schema (Tables)", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                }
            }
        }

        // 2. What Jarvis Remembers Card
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, HudSurfaceBorder),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("WHAT JARVIS REMEMBERS", style = MaterialTheme.typography.titleSmall, color = StarkGold)
                    TextButton(onClick = onOpenEditProfile) {
                        Text("Edit", color = ArcCyan)
                    }
                }

                MemoryFactRow("Boss Name:", profile?.userName ?: "Elijah Limson")
                MemoryFactRow("University:", profile?.school ?: "Modibbo Adama University (MAU), Yola")
                MemoryFactRow("Courses & Level:", profile?.courses ?: "MEE 201, MEE 202, MEE 203, MTH 201, GST 201 (200L Mech Eng)")
                MemoryFactRow("Home City:", "Gombe (Weather & Local Context)")
                MemoryFactRow("Close Friends:", profile?.friends ?: "Michael Yakubu, David, Simon, Joseph")
                MemoryFactRow("Jarvis Girlfriend Lore:", "Loves his babe die! Threatens with his cutlass if someone teases him!")
                MemoryFactRow("Custom Style:", profile?.customMemory ?: "Gombe & MAU Yola Mech Eng 200L vibes • Unlimited Super-Intelligence across ALL domains")
            }
        }

        // 3. Saved Notes
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("SAVED NOTES & FORMULAS (${notes.size})", style = MaterialTheme.typography.labelMedium, color = ArcCyan)
            OutlinedButton(
                onClick = { showAddNoteDialog = true },
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Note", style = MaterialTheme.typography.labelSmall)
            }
        }

        if (notes.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
                border = BorderStroke(1.dp, HudSurfaceBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "No notes saved yet. Tell Jarvis 'Add note Kirchhoff loop formula' or tap Add Note above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            notes.forEach { note ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
                    border = BorderStroke(1.dp, HudSurfaceBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(note.title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Text("• ${note.courseCode}", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                            }
                            Text(note.content, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onReadNoteAloud(note) }) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Listen to note", tint = ArcCyan, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteNote(note.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete note", tint = AlertCrimson.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // 4. Saved Pictures Gallery
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("SAVED PICTURES & PAST QUESTIONS (${images.size})", style = MaterialTheme.typography.labelMedium, color = ArcCyan)
            OutlinedButton(
                onClick = onUploadNewPhoto,
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Upload Photo", style = MaterialTheme.typography.labelSmall)
            }
        }

        if (images.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
                border = BorderStroke(1.dp, HudSurfaceBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "No photos saved in memory yet. Upload circuit diagrams, physics past questions, or pictures to save them permanently.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            images.forEach { img ->
                val decodedBitmap = remember(img.imageBase64) {
                    runCatching {
                        if (img.imageBase64.isNotBlank()) {
                            val bytes = Base64.decode(img.imageBase64, Base64.DEFAULT)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        } else null
                    }.getOrNull()
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
                    border = BorderStroke(1.dp, HudSurfaceBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (decodedBitmap != null) {
                            Image(
                                bitmap = decodedBitmap.asImageBitmap(),
                                contentDescription = img.caption,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, ArcCyan.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(img.caption, style = MaterialTheme.typography.titleSmall, color = ArcCyan)
                            Text("Saved to Memory & Supabase", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        IconButton(onClick = { onDeleteImage(img.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete picture", tint = AlertCrimson.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(40.dp))
    }

    // Connect Supabase Dialog
    if (showConnectDialog) {
        var inputUrl by remember { mutableStateOf(supabaseConfig.url) }
        var inputKey by remember { mutableStateOf(supabaseConfig.anonKey) }
        var testResult by remember { mutableStateOf<String?>(null) }
        var isTesting by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showConnectDialog = false },
            title = { Text("Connect Supabase Cloud", color = ArcCyan) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Paste your Supabase Project URL and Publishable / Anon Key (works with RLS — no secret key needed).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = inputUrl,
                        onValueChange = { inputUrl = it },
                        label = { Text("Supabase URL (https://xyz.supabase.co)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = inputKey,
                        onValueChange = { inputKey = it },
                        label = { Text("Supabase Publishable / Anon Key (sb_publishable_...)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (testResult != null) {
                        Text(
                            text = testResult!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (testResult!!.contains("success", true)) EmeraldOnline else AlertCrimson
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            isTesting = true
                            onTestSupabaseConnection(inputUrl, inputKey) { success, msg ->
                                isTesting = false
                                testResult = msg
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isTesting) "Testing Connection..." else "Test Connection")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveSupabaseConfig(inputUrl, inputKey)
                        showConnectDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = ObsidianBlack)
                ) {
                    Text("Save & Connect")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConnectDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
            containerColor = HudSurface
        )
    }

    // Supabase SQL Schema Dialog
    if (showSqlSchemaDialog) {
        AlertDialog(
            onDismissRequest = { showSqlSchemaDialog = false },
            title = { Text("Supabase SQL Schema", color = StarkGold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Run this SQL script in your Supabase SQL Editor to create all tables & RLS policies for your Publishable key:",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .background(ObsidianBlack)
                            .border(1.dp, HudSurfaceBorder)
                            .padding(8.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = SupabaseRepository.SUPABASE_SCHEMA_SQL,
                            style = MaterialTheme.typography.bodySmall,
                            color = ArcCyan
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(SupabaseRepository.SUPABASE_SCHEMA_SQL))
                        showSqlSchemaDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack)
                ) {
                    Text("Copy SQL to Clipboard")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSqlSchemaDialog = false }) {
                    Text("Close", color = TextSecondary)
                }
            },
            containerColor = HudSurface
        )
    }

    // Add Note Dialog
    if (showAddNoteDialog) {
        var noteTitle by remember { mutableStateOf("") }
        var noteContent by remember { mutableStateOf("") }
        var noteCourse by remember { mutableStateOf("MEE 201") }

        AlertDialog(
            onDismissRequest = { showAddNoteDialog = false },
            title = { Text("Add Note / Formula", color = ArcCyan) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = noteTitle,
                        onValueChange = { noteTitle = it },
                        label = { Text("Title (e.g. First Law of Thermodynamics)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteCourse,
                        onValueChange = { noteCourse = it },
                        label = { Text("Course (e.g. MEE 201, MEE 202, MTH 201)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteContent,
                        onValueChange = { noteContent = it },
                        label = { Text("Content / Formula") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (noteTitle.isNotBlank()) {
                            onAddNote(noteTitle, noteContent, noteCourse)
                            showAddNoteDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = ObsidianBlack)
                ) {
                    Text("Save Note")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddNoteDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
            containerColor = HudSurface
        )
    }
}

@Composable
private fun MemoryFactRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = ArcCyan)
        Text(value, style = MaterialTheme.typography.bodySmall, color = Color.White)
    }
}
