package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.model.JarvisSettingsState
import com.example.model.VoiceGender
import com.example.model.VoiceSpeed
import com.example.model.VoiceStyle
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextSecondary

@Composable
fun VoiceAndGreetingSettingsDialog(
    settings: JarvisSettingsState,
    voiceGender: VoiceGender,
    isMuted: Boolean,
    loggedInEmail: String? = null,
    onDismiss: () -> Unit,
    onToggleGender: () -> Unit,
    onToggleMute: () -> Unit,
    onSelectSpeed: (VoiceSpeed) -> Unit,
    onSelectStyle: (VoiceStyle) -> Unit,
    onToggleHandsFree: (Boolean) -> Unit,
    onUpdateGreeting: (enabled: Boolean, hour: Int, minute: Int) -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurface),
            border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.65f)),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "VOICE & ACCOUNT SETTINGS",
                    style = MaterialTheme.typography.titleMedium,
                    color = ArcCyan,
                    fontWeight = FontWeight.Bold
                )

                // Logged-In Account Row
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(HudSurfaceElevated)
                        .border(1.dp, HudSurfaceBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp)
                        .testTag("settings_account_card")
                ) {
                    Text("ACCOUNT", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                    Text(
                        text = loggedInEmail?.takeIf { it.isNotBlank() } ?: "Offline Local Mode (Phone Storage)",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (!loggedInEmail.isNullOrBlank()) EmeraldOnline else Color.White,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("settings_account_email")
                    )
                }

                // Voice Gender
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Voice Persona (${voiceGender.displayLabel})", style = MaterialTheme.typography.bodySmall, color = Color.White)
                    Button(
                        onClick = onToggleGender,
                        colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = ObsidianBlack),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Switch", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }

                // Voice Speed
                Text("VOICE SPEED", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoiceSpeed.values().forEach { speed ->
                        val selected = settings.voiceSpeed == speed
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) ArcCyan.copy(alpha = 0.2f) else HudSurfaceElevated)
                                .border(1.dp, if (selected) ArcCyan else HudSurfaceBorder, RoundedCornerShape(10.dp))
                                .clickable { onSelectSpeed(speed) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = speed.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) ArcCyan else TextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                // Voice Style
                Text("SPEECH STYLE", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoiceStyle.values().forEach { style ->
                        val selected = settings.voiceStyle == style
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) StarkGold.copy(alpha = 0.2f) else HudSurfaceElevated)
                                .border(1.dp, if (selected) StarkGold else HudSurfaceBorder, RoundedCornerShape(10.dp))
                                .clickable { onSelectStyle(style) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = style.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) StarkGold else TextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                // Mute Voice Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Jarvis Voice Output", style = MaterialTheme.typography.bodySmall, color = Color.White)
                        Text(if (isMuted) "Muted" else "Active (Speaking)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    Switch(
                        checked = !isMuted,
                        onCheckedChange = { onToggleMute() },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = EmeraldOnline)
                    )
                }

                // Hands-Free Continuous Mode
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Hands-Free Continuous Voice", style = MaterialTheme.typography.bodySmall, color = Color.White)
                        Text("Listen -> Speak -> Auto-Relisten until 'Jarvis stop'", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    Switch(
                        checked = settings.handsFreeModeEnabled,
                        onCheckedChange = onToggleHandsFree,
                        modifier = Modifier.testTag("hands_free_switch"),
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = ArcCyan)
                    )
                }

                // Smart Unlock Morning Greeting
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Smart Unlock Morning Greeting", style = MaterialTheme.typography.bodySmall, color = Color.White)
                        Text("Greets ONCE on first phone unlock from ${settings.greetingStartHour}:00 AM", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    Switch(
                        checked = settings.morningGreetingEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateGreeting(enabled, settings.greetingStartHour, settings.greetingStartMinute)
                        },
                        modifier = Modifier.testTag("morning_greeting_switch"),
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = StarkGold)
                    )
                }

                // Greeting Start Hour Choices
                if (settings.morningGreetingEnabled) {
                    Text("EARLIEST UNLOCK GREETING TIME", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5, 6, 7, 8).forEach { hr ->
                            val selected = settings.greetingStartHour == hr
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) StarkGold.copy(alpha = 0.22f) else HudSurfaceElevated)
                                    .border(1.dp, if (selected) StarkGold else HudSurfaceBorder, RoundedCornerShape(8.dp))
                                    .clickable { onUpdateGreeting(true, hr, 0) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${hr}am",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) StarkGold else TextSecondary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Done", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
