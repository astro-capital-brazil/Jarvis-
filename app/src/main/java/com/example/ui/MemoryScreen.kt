package com.example.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.SupabaseRepository
import com.example.model.JarvisMemoryItem
import com.example.model.MemoryCategory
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MemoryScreen(
    profile: UserProfileMemory?,
    notes: List<NoteItem>,
    images: List<SavedImageItem>,
    supabaseConfig: SupabaseConfig,
    persistentMemories: List<JarvisMemoryItem> = emptyList(),
    isAutoMemoryEnabled: Boolean = true,
    onSaveMemory: (MemoryCategory, String, String) -> Unit = { _, _, _ -> },
    onUpdateMemory: (String, MemoryCategory, String, String) -> Unit = { _, _, _, _ -> },
    onDeleteMemory: (String) -> Unit = {},
    onClearAllMemories: () -> Unit = {},
    onResetMemoriesToDefault: () -> Unit = {},
    onToggleAutoMemory: (Boolean) -> Unit = {},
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
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryFilter by remember { mutableStateOf<MemoryCategory?>(null) }

    var showAddOrEditMemoryDialog by remember { mutableStateOf(false) }
    var memoryToEdit by remember { mutableStateOf<JarvisMemoryItem?>(null) }

    var memoryToDelete by remember { mutableStateOf<JarvisMemoryItem?>(null) }
    var showClearAllConfirmDialog by remember { mutableStateOf(false) }

    var showConnectDialog by remember { mutableStateOf(false) }
    var showSqlSchemaDialog by remember { mutableStateOf(false) }
    var showAddNoteDialog by remember { mutableStateOf(false) }

    val clipboardManager = LocalClipboardManager.current

    // Filter memories based on search query and category
    val displayedMemories = remember(persistentMemories, searchQuery, selectedCategoryFilter) {
        persistentMemories.filter { item ->
            val matchesCategory = selectedCategoryFilter == null || item.category == selectedCategoryFilter
            val matchesSearch = searchQuery.isBlank() ||
                item.key.contains(searchQuery, ignoreCase = true) ||
                item.content.contains(searchQuery, ignoreCase = true) ||
                item.category.displayName.contains(searchQuery, ignoreCase = true)
            matchesCategory && matchesSearch
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Title Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Psychology, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(24.dp))
                Column {
                    Text("JARVIS BRAIN & MEMORY", style = MaterialTheme.typography.titleMedium, color = ArcCyan, fontWeight = FontWeight.Bold)
                    Text("Persistent cross-conversation intelligence", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            }
        }

        // ==========================================
        // 1. Long-Term Memory Hub Card (PRIMARY)
        // ==========================================
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Header with Auto-collection toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("LONG-TERM MEMORY", style = MaterialTheme.typography.titleSmall, color = StarkGold, fontWeight = FontWeight.Bold)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(ArcCyan.copy(alpha = 0.15f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("${persistentMemories.size} Facts", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                            }
                        }
                        Text(
                            text = if (isAutoMemoryEnabled) "Auto-extracting insights from chats" else "Auto-extract paused (manual only)",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isAutoMemoryEnabled) EmeraldOnline else TextSecondary
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isAutoMemoryEnabled) "Auto" else "Off",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isAutoMemoryEnabled) EmeraldOnline else TextMuted
                        )
                        Switch(
                            checked = isAutoMemoryEnabled,
                            onCheckedChange = { onToggleAutoMemory(it) },
                            modifier = Modifier.testTag("auto_memory_toggle"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = EmeraldOnline,
                                checkedTrackColor = EmeraldOnline.copy(alpha = 0.3f),
                                uncheckedThumbColor = TextMuted,
                                uncheckedTrackColor = HudSurface
                            )
                        )
                    }
                }

                // Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search memories (e.g. Thermodynamics, Python, Michael)...", color = TextMuted, style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear search", tint = TextSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("memory_search_input"),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ArcCyan,
                        unfocusedBorderColor = HudSurfaceBorder,
                        focusedContainerColor = ObsidianBlack,
                        unfocusedContainerColor = ObsidianBlack
                    ),
                    singleLine = true
                )

                // Category Filter Chips (Horizontal Scroll)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedCategoryFilter == null,
                        onClick = { selectedCategoryFilter = null },
                        label = { Text("All (${persistentMemories.size})", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ArcCyan.copy(alpha = 0.25f),
                            selectedLabelColor = ArcCyan
                        )
                    )

                    MemoryCategory.entries.forEach { cat ->
                        val count = persistentMemories.count { it.category == cat }
                        FilterChip(
                            selected = selectedCategoryFilter == cat,
                            onClick = {
                                selectedCategoryFilter = if (selectedCategoryFilter == cat) null else cat
                            },
                            label = { Text("${cat.displayName} ($count)", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(getCategoryIcon(cat), contentDescription = null, modifier = Modifier.size(14.dp))
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = getCategoryColor(cat).copy(alpha = 0.25f),
                                selectedLabelColor = getCategoryColor(cat)
                            )
                        )
                    }
                }

                // Action Buttons: + Add Memory, Reset Defaults, Clear All
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            memoryToEdit = null
                            showAddOrEditMemoryDialog = true
                        },
                        modifier = Modifier.weight(1.3f).testTag("add_memory_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Memory", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onResetMemoriesToDefault,
                        modifier = Modifier.weight(1f).testTag("reset_memory_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset", style = MaterialTheme.typography.labelSmall)
                    }

                    OutlinedButton(
                        onClick = { showClearAllConfirmDialog = true },
                        modifier = Modifier.weight(1f).testTag("clear_memory_btn"),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                        border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear", style = MaterialTheme.typography.labelSmall)
                    }
                }

                // Memory Cards List
                if (displayedMemories.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianBlack, RoundedCornerShape(10.dp))
                            .border(1.dp, HudSurfaceBorder, RoundedCornerShape(10.dp))
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Psychology, contentDescription = null, tint = TextMuted, modifier = Modifier.size(32.dp))
                            Text(
                                text = if (searchQuery.isNotBlank() || selectedCategoryFilter != null) "No memories match current filter." else "No memories saved yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                text = "Tell JARVIS preferences or tap '+ Add Memory' above.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        displayedMemories.forEach { memoryItem ->
                            MemoryItemCard(
                                item = memoryItem,
                                onEdit = {
                                    memoryToEdit = memoryItem
                                    showAddOrEditMemoryDialog = true
                                },
                                onDelete = { memoryToDelete = memoryItem }
                            )
                        }
                    }
                }
            }
        }

        // ==========================================
        // 2. Supabase Cloud Sync Card
        // ==========================================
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
                            Text("Supabase Cloud Memory", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (supabaseConfig.isConnected) "Connected & Auto-Syncing" else "Not Connected (Local Device Fallback)",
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
                        Text("Connect Supabase", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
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

        // ==========================================
        // 3. User Profile Summary Card
        // ==========================================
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
                    Text("USER IDENTITY & PROFILE", style = MaterialTheme.typography.titleSmall, color = StarkGold, fontWeight = FontWeight.Bold)
                    TextButton(onClick = onOpenEditProfile) {
                        Text("Edit Profile", color = ArcCyan)
                    }
                }

                MemoryFactRow("Boss Name:", profile?.userName ?: "Elijah Limson")
                MemoryFactRow("University:", profile?.school ?: "Modibbo Adama University (MAU), Yola")
                MemoryFactRow("Courses & Level:", profile?.courses ?: "MEE 201, MEE 202, MEE 203, MTH 201, GST 201 (200L Mech Eng)")
                MemoryFactRow("Home City:", "Gombe (Weather & Local Context)")
                MemoryFactRow("Close Friends:", profile?.friends ?: "Michael Yakubu, David, Simon, Joseph")
                MemoryFactRow("Custom Style:", profile?.customMemory ?: "Gombe & MAU Yola Mech Eng 200L vibes • Multi-modal Super-Intelligence")
            }
        }

        // ==========================================
        // 4. Saved Notes & Formulas
        // ==========================================
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("SAVED NOTES & FORMULAS (${notes.size})", style = MaterialTheme.typography.labelMedium, color = ArcCyan, fontWeight = FontWeight.Bold)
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
                                Text(note.title, style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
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

        // ==========================================
        // 5. Saved Pictures & Diagrams
        // ==========================================
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("SAVED PICTURES & PAST QUESTIONS (${images.size})", style = MaterialTheme.typography.labelMedium, color = ArcCyan, fontWeight = FontWeight.Bold)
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
                    text = "No photos saved in memory yet. Upload circuit diagrams, physics past questions, or handouts to save them permanently.",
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
                            Text(img.caption, style = MaterialTheme.typography.titleSmall, color = ArcCyan, fontWeight = FontWeight.Bold)
                            Text("Saved to Memory & Vault", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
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

    // ==========================================
    // Dialogs: Add/Edit Memory, Delete, Clear All
    // ==========================================

    if (showAddOrEditMemoryDialog) {
        val isEditing = memoryToEdit != null
        var selectedCategory by remember { mutableStateOf(memoryToEdit?.category ?: MemoryCategory.PERSONAL_CONTEXT) }
        var keyInput by remember { mutableStateOf(memoryToEdit?.key.orEmpty()) }
        var contentInput by remember { mutableStateOf(memoryToEdit?.content.orEmpty()) }
        var errorMsg by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAddOrEditMemoryDialog = false },
            title = {
                Text(
                    text = if (isEditing) "Edit Memory" else "Add New Memory",
                    color = ArcCyan,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Category:", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MemoryCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.displayName, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = getCategoryColor(cat).copy(alpha = 0.25f),
                                    selectedLabelColor = getCategoryColor(cat)
                                )
                            )
                        }
                    }

                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        label = { Text("Topic / Key (e.g. Favorite Language)") },
                        modifier = Modifier.fillMaxWidth().testTag("memory_key_input"),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = contentInput,
                        onValueChange = { contentInput = it },
                        label = { Text("Memory Content / Details") },
                        modifier = Modifier.fillMaxWidth().testTag("memory_content_input"),
                        minLines = 3
                    )

                    if (!errorMsg.isNullOrBlank()) {
                        Text(errorMsg!!, color = AlertCrimson, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanKey = keyInput.trim()
                        val cleanContent = contentInput.trim()
                        if (cleanKey.isBlank() || cleanContent.isBlank()) {
                            errorMsg = "Key and content cannot be empty."
                            return@Button
                        }
                        if (isEditing && memoryToEdit != null) {
                            onUpdateMemory(memoryToEdit!!.id, selectedCategory, cleanKey, cleanContent)
                        } else {
                            onSaveMemory(selectedCategory, cleanKey, cleanContent)
                        }
                        showAddOrEditMemoryDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(if (isEditing) "Update" else "Save Memory", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddOrEditMemoryDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
            containerColor = HudSurface
        )
    }

    // Delete Memory Confirmation Dialog
    if (memoryToDelete != null) {
        AlertDialog(
            onDismissRequest = { memoryToDelete = null },
            title = { Text("Delete Memory?", color = AlertCrimson) },
            text = {
                Text(
                    "Are you sure you want JARVIS to forget: \"${memoryToDelete?.key}\"?",
                    color = Color.White
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        memoryToDelete?.id?.let { onDeleteMemory(it) }
                        memoryToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson, contentColor = Color.White)
                ) {
                    Text("Forget / Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { memoryToDelete = null }) {
                    Text("Keep", color = TextSecondary)
                }
            },
            containerColor = HudSurface
        )
    }

    // Clear All Confirmation Dialog
    if (showClearAllConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirmDialog = false },
            title = { Text("Clear All Memories?", color = AlertCrimson) },
            text = {
                Text(
                    "This will wipe all stored memories across preferences, projects, learning, and context. You can restore defaults at any time.",
                    color = Color.White
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllMemories()
                        showClearAllConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson, contentColor = Color.White)
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllConfirmDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
            containerColor = HudSurface
        )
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
                            onTestSupabaseConnection(inputUrl, inputKey) { _, msg ->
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

// ==========================================
// Helper UI Components
// ==========================================

@Composable
private fun MemoryItemCard(
    item: JarvisMemoryItem,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val categoryColor = getCategoryColor(item.category)
    val timeLabel = remember(item.updatedAtMillis) {
        val diffMinutes = (System.currentTimeMillis() - item.updatedAtMillis) / (60 * 1000)
        when {
            diffMinutes < 1 -> "just now"
            diffMinutes < 60 -> "${diffMinutes}m ago"
            diffMinutes < 1440 -> "${diffMinutes / 60}h ago"
            else -> SimpleDateFormat("MMM d", Locale.US).format(Date(item.updatedAtMillis))
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = ObsidianBlack),
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Category Chip Badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(categoryColor.copy(alpha = 0.15f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Icon(getCategoryIcon(item.category), contentDescription = null, tint = categoryColor, modifier = Modifier.size(12.dp))
                    Text(item.category.displayName, style = MaterialTheme.typography.labelSmall, color = categoryColor, fontWeight = FontWeight.Bold)
                }

                // Source Badge & Timestamp
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (item.isAutoCollected) "Auto-Learned" else "Manual",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.isAutoCollected) EmeraldOnline.copy(alpha = 0.8f) else StarkGold.copy(alpha = 0.8f)
                    )
                    Text("• $timeLabel", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
            }

            // Key / Headline
            Text(
                text = item.key,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )

            // Content
            Text(
                text = item.content,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            // Card Bottom Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit memory", tint = ArcCyan, modifier = Modifier.size(15.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete memory", tint = AlertCrimson.copy(alpha = 0.7f), modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

@Composable
private fun MemoryFactRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = ArcCyan)
        Text(value, style = MaterialTheme.typography.bodySmall, color = Color.White)
    }
}

private fun getCategoryColor(category: MemoryCategory): Color {
    return when (category) {
        MemoryCategory.USER_PREFERENCES -> StarkGold
        MemoryCategory.PERSONAL_CONTEXT -> ArcCyan
        MemoryCategory.EDUCATION_LEARNING -> EmeraldOnline
        MemoryCategory.PROJECTS -> Color(0xFF64B5F6) // Soft Blue
        MemoryCategory.RELATIONSHIPS -> Color(0xFFFF8A65) // Coral/Warm
        MemoryCategory.GOALS_PLANS -> Color(0xFFBA68C8) // Lavender/Purple
        MemoryCategory.TECHNICAL_CONFIG -> Color(0xFF4DD0E1) // Cyan/Teal
        MemoryCategory.ONGOING_TASKS -> Color(0xFFFFD54F) // Amber
    }
}

private fun getCategoryIcon(category: MemoryCategory): ImageVector {
    return when (category) {
        MemoryCategory.USER_PREFERENCES -> Icons.Filled.Tune
        MemoryCategory.PERSONAL_CONTEXT -> Icons.Filled.Person
        MemoryCategory.EDUCATION_LEARNING -> Icons.Filled.School
        MemoryCategory.PROJECTS -> Icons.Filled.Folder
        MemoryCategory.RELATIONSHIPS -> Icons.Filled.Group
        MemoryCategory.GOALS_PLANS -> Icons.Filled.Flag
        MemoryCategory.TECHNICAL_CONFIG -> Icons.Filled.Settings
        MemoryCategory.ONGOING_TASKS -> Icons.Filled.Assignment
    }
}
