package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.UploadFile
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.model.DraftReplyState
import com.example.model.InboxNotification
import com.example.model.TaskItem
import com.example.model.TimetableEntry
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
fun ScheduleInboxPane(
    tasks: List<TaskItem>,
    timetable: List<TimetableEntry>,
    notifications: List<InboxNotification>,
    draftReply: DraftReplyState?,
    onToggleTask: (TaskItem) -> Unit,
    onAddTask: (title: String, due: String) -> Unit,
    onDeleteTask: (String) -> Unit,
    onAddTimetable: (course: String, day: String, time: String, venue: String, lecturer: String) -> Unit,
    onDeleteTimetable: (String) -> Unit,
    onSimulateNotification: () -> Unit,
    onSelectNotificationReply: (InboxNotification) -> Unit,
    onUpdateDraftText: (String) -> Unit,
    onSendDraftReply: () -> Unit,
    reminderLeadMinutes: Set<Int> = setOf(30, 15),
    onToggleLeadMinute: (Int) -> Unit = {},
    onImportTimetableText: (String) -> Unit = {},
    onSyncCalendar: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val unreadCount = notifications.count { it.unread }
    val tabs = listOf(
        "Tasks (${tasks.count { !it.completed }})",
        "Timetable",
        "Inbox ($unreadCount)"
    )

    Column(
        modifier = modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = HudSurfaceElevated,
            contentColor = ArcCyan,
            indicator = { tabPositions ->
                SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = StarkGold
                )
            },
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, HudSurfaceBorder, RoundedCornerShape(12.dp))
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (selectedTab) {
                0 -> TasksSection(
                    tasks = tasks,
                    onToggleTask = onToggleTask,
                    onAddTask = onAddTask,
                    onDeleteTask = onDeleteTask
                )
                1 -> TimetableSection(
                    entries = timetable,
                    onAddTimetable = onAddTimetable,
                    onDeleteTimetable = onDeleteTimetable,
                    reminderLeadMinutes = reminderLeadMinutes,
                    onToggleLeadMinute = onToggleLeadMinute,
                    onImportTimetableText = onImportTimetableText,
                    onSyncCalendar = onSyncCalendar
                )
                else -> InboxSection(
                    notifications = notifications,
                    draftReply = draftReply,
                    onSimulateNotification = onSimulateNotification,
                    onSelectReply = onSelectNotificationReply,
                    onUpdateDraftText = onUpdateDraftText,
                    onSendDraftReply = onSendDraftReply
                )
            }
        }
    }
}

@Composable
private fun TasksSection(
    tasks: List<TaskItem>,
    onToggleTask: (TaskItem) -> Unit,
    onAddTask: (String, String) -> Unit,
    onDeleteTask: (String) -> Unit
) {
    var newTitle by remember { mutableStateOf("") }
    var newDue by remember { mutableStateOf("Today") }

    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("ADD REMINDER / TASK", style = MaterialTheme.typography.labelSmall, color = StarkGold)
            OutlinedTextField(
                value = newTitle,
                onValueChange = { newTitle = it },
                placeholder = { Text("e.g. Submit PHY 202 assignment") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_task_input"),
                colors = hudTextFieldColors()
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newDue,
                    onValueChange = { newDue = it },
                    placeholder = { Text("When") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = hudTextFieldColors()
                )
                Button(
                    onClick = {
                        if (newTitle.isNotBlank()) {
                            onAddTask(newTitle, newDue)
                            newTitle = ""
                        }
                    },
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("add_task_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add Task")
                    Text("Save")
                }
            }
        }
    }

    if (tasks.isEmpty()) {
        Text(
            text = "No tasks yet. Say 'Jarvis remind me to...' or add one above.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            modifier = Modifier.padding(vertical = 8.dp)
        )
    } else {
        tasks.forEach { task ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (task.completed) HudSurface else HudSurfaceElevated
                ),
                border = BorderStroke(1.dp, HudSurfaceBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onToggleTask(task) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (task.completed) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                            contentDescription = "Toggle task",
                            tint = if (task.completed) EmeraldOnline else StarkGold
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            color = if (task.completed) TextMuted else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = task.dueLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = ArcCyan
                        )
                    }
                    IconButton(
                        onClick = { onDeleteTask(task.id) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete task",
                            tint = TextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimetableSection(
    entries: List<TimetableEntry>,
    onAddTimetable: (String, String, String, String, String) -> Unit,
    onDeleteTimetable: (String) -> Unit,
    reminderLeadMinutes: Set<Int> = setOf(30, 15),
    onToggleLeadMinute: (Int) -> Unit = {},
    onImportTimetableText: (String) -> Unit = {},
    onSyncCalendar: () -> Unit = {}
) {
    var course by remember { mutableStateOf("") }
    var day by remember { mutableStateOf("Monday") }
    var time by remember { mutableStateOf("10:00 AM") }
    var venue by remember { mutableStateOf("LT 4") }
    var lecturer by remember { mutableStateOf("") }
    var showImportBox by remember { mutableStateOf(false) }
    var importDocumentText by remember { mutableStateOf("") }

    // Automation Card: Import Text/CSV & Calendar Sync & Configurable Lead Times
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "TIMETABLE AUTOMATION & CALENDAR",
                style = MaterialTheme.typography.labelSmall,
                color = ArcCyan
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showImportBox = !showImportBox },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_timetable_text_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (showImportBox) "Close" else "Import TXT/CSV",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }

                OutlinedButton(
                    onClick = onSyncCalendar,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sync_to_calendar_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Sync Calendar",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }

            if (showImportBox) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Paste syllabus, schedule CSV, or raw timetable text below. Jarvis will intelligently parse course, day, time, and venue.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = importDocumentText,
                        onValueChange = { importDocumentText = it },
                        placeholder = { Text("e.g. MTH 201: Mondays 09:00 AM at Hall B with Prof Adams...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                            .testTag("import_timetable_input"),
                        colors = hudTextFieldColors()
                    )
                    Button(
                        onClick = {
                            if (importDocumentText.isNotBlank()) {
                                onImportTimetableText(importDocumentText)
                                importDocumentText = ""
                                showImportBox = false
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("parse_save_timetable_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Parse & Save Schedule", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Text(
                text = "Reminder Lead Times (Alert offsets):",
                style = MaterialTheme.typography.labelSmall,
                color = StarkGold,
                modifier = Modifier.padding(top = 4.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(60, 30, 15, 10, 5).forEach { min ->
                    val isSelected = reminderLeadMinutes.contains(min)
                    FilterChip(
                        selected = isSelected,
                        onClick = { onToggleLeadMinute(min) },
                        label = { Text("${min}m") },
                        modifier = Modifier.testTag("lead_time_chip_$min"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StarkGold.copy(alpha = 0.25f),
                            selectedLabelColor = StarkGold
                        )
                    )
                }
            }
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("ADD CLASS MANUALLY", style = MaterialTheme.typography.labelSmall, color = StarkGold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = course,
                    onValueChange = { course = it },
                    placeholder = { Text("PHY 202") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = hudTextFieldColors()
                )
                OutlinedTextField(
                    value = day,
                    onValueChange = { day = it },
                    placeholder = { Text("Monday") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = hudTextFieldColors()
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = time,
                    onValueChange = { time = it },
                    placeholder = { Text("10:00 AM") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = hudTextFieldColors()
                )
                OutlinedTextField(
                    value = venue,
                    onValueChange = { venue = it },
                    placeholder = { Text("LT 4") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = hudTextFieldColors()
                )
            }
            OutlinedTextField(
                value = lecturer,
                onValueChange = { lecturer = it },
                placeholder = { Text("Lecturer (e.g. Dr Okoro)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = hudTextFieldColors()
            )
            Button(
                onClick = {
                    if (course.isNotBlank() && day.isNotBlank() && time.isNotBlank() && venue.isNotBlank()) {
                        onAddTimetable(course, day, time, venue, lecturer)
                        course = ""
                        lecturer = ""
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("add_timetable_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = ObsidianBlack)
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text("Add Class", fontWeight = FontWeight.Bold)
            }
        }
    }

    entries.forEach { entry ->
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, HudSurfaceBorder),
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Schedule, contentDescription = null, tint = ArcCyan)
                    Column {
                        Text(
                            text = "${entry.courseCode} • ${entry.venue}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${entry.dayOfWeek} at ${entry.timeLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = StarkGold
                        )
                        if (entry.lecturer.isNotBlank()) {
                            Text(
                                text = "Lecturer: ${entry.lecturer}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { onDeleteTimetable(entry.id) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove class", tint = TextMuted)
                }
            }
        }
    }
}

@Composable
private fun InboxSection(
    notifications: List<InboxNotification>,
    draftReply: DraftReplyState?,
    onSimulateNotification: () -> Unit,
    onSelectReply: (InboxNotification) -> Unit,
    onUpdateDraftText: (String) -> Unit,
    onSendDraftReply: () -> Unit
) {
    Button(
        onClick = onSimulateNotification,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("simulate_notification_button"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = StarkGold.copy(alpha = 0.2f),
            contentColor = StarkGold
        )
    ) {
        Icon(
            imageVector = Icons.Filled.NotificationsActive,
            contentDescription = null,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text("Simulate Incoming WhatsApp Alert")
    }

    if (draftReply != null) {
        Card(
            colors = CardDefaults.cardColors(containerColor = ArcCyan.copy(alpha = 0.12f)),
            border = BorderStroke(1.dp, ArcCyan),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "WHATSAPP DRAFT REPLY -> ${draftReply.senderName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ArcCyan
                )
                OutlinedTextField(
                    value = draftReply.draftText,
                    onValueChange = onUpdateDraftText,
                    placeholder = { Text("Type reply or say 'Reply ...'") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("whatsapp_draft_input"),
                    colors = hudTextFieldColors()
                )
                Button(
                    onClick = onSendDraftReply,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("send_draft_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline, contentColor = ObsidianBlack)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text("Send", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (notifications.isEmpty()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, HudSurfaceBorder),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("inbox_clean_state_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Live Notification Voice Control Active",
                    style = MaterialTheme.typography.titleSmall,
                    color = ArcCyan,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Phone notifications are announced live and kept out of your inbox clutter. You can tell Jarvis anywhere to 'open it', 'delete it', 'reply the new message and say...', or 'ignore it'.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
    }

    notifications.forEach { notif ->
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (notif.unread) HudSurfaceElevated else HudSurface
            ),
            border = BorderStroke(
                1.dp,
                if (notif.unread) StarkGold.copy(alpha = 0.55f) else HudSurfaceBorder
            ),
            shape = RoundedCornerShape(14.dp)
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
                    Text(
                        text = "${notif.appName} • ${notif.senderName}",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (notif.unread) StarkGold else TextSecondary
                    )
                    if (notif.unread) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(StarkGold.copy(alpha = 0.2f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("UNREAD", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                        }
                    }
                }
                Text(
                    text = notif.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (notif.replySent.isNotBlank()) {
                    Text(
                        text = "You replied: \"${notif.replySent}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldOnline
                    )
                }
                if (notif.appName.equals("WhatsApp", true)) {
                    Button(
                        onClick = { onSelectReply(notif) },
                        modifier = Modifier.height(40.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ArcCyan.copy(alpha = 0.16f),
                            contentColor = ArcCyan
                        )
                    ) {
                        Text("Draft Reply", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun hudTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ArcCyan,
    unfocusedBorderColor = HudSurfaceBorder,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    cursorColor = ArcCyan,
    focusedPlaceholderColor = TextMuted,
    unfocusedPlaceholderColor = TextMuted
)
