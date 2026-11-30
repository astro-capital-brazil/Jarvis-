package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.model.UserProfileMemory
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextSecondary

@Composable
fun MemoryDialog(
    profile: UserProfileMemory?,
    onDismiss: () -> Unit,
    onSave: (
        userName: String,
        school: String,
        courses: String,
        friends: String,
        yesterdayNote: String,
        customMemory: String
    ) -> Unit
) {
    var userName by remember(profile) { mutableStateOf(profile?.userName ?: "Elijah Limson (Boss)") }
    var school by remember(profile) { mutableStateOf(profile?.school ?: "Modibbo Adama University (MAU), Yola") }
    var courses by remember(profile) { mutableStateOf(profile?.courses ?: "MEE 201, MEE 202, MEE 203, MTH 201, GST 201") }
    var friends by remember(profile) { mutableStateOf(profile?.friends ?: "Michael Yakubu, David, Simon, Joseph") }
    var yesterdayNote by remember(profile) { mutableStateOf(profile?.yesterdayNote ?: "") }
    var customMemory by remember(profile) { mutableStateOf(profile?.customMemory ?: "Lives in Gombe • Mechanical Engineering 200 Level") }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurface),
            border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "JARVIS MEMORY CORE",
                    style = MaterialTheme.typography.headlineSmall,
                    color = ArcCyan
                )
                Text(
                    text = "Jarvis remembers your details across sessions and injects them into every conversation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                MemoryField("Your Name / Alias", userName) { userName = it }
                MemoryField("School / Institution", school) { school = it }
                MemoryField("Courses", courses) { courses = it }
                MemoryField("Friends (Padi List)", friends) { friends = it }
                MemoryField("What You Told Me Yesterday", yesterdayNote, maxLines = 3) { yesterdayNote = it }
                MemoryField("Extra Personal Memory", customMemory, maxLines = 3) { customMemory = it }

                if (!profile?.jokesUsedToday.isNullOrEmpty()) {
                    Text(
                        text = "Jokes told today (${profile?.jokesUsedToday?.size ?: 0} — won't repeat today): ${profile?.jokesUsedToday?.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = StarkGold
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HudSurfaceBorder)
                    ) {
                        Text("Close", color = TextSecondary)
                    }
                    Button(
                        onClick = {
                            onSave(userName, school, courses, friends, yesterdayNote, customMemory)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_memory_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack)
                    ) {
                        Text("Save Memory", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryField(
    label: String,
    value: String,
    maxLines: Int = 1,
    onValueChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = StarkGold)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            maxLines = maxLines,
            modifier = Modifier.fillMaxWidth(),
            colors = hudTextFieldColors()
        )
    }
}
