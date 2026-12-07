package com.example.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.JarvisApplication
import com.example.firebase.authStateFlow
import com.example.firebase.onGoogleSignInClicked
import com.example.model.JarvisSettingsState
import com.example.model.VoiceGender
import com.example.model.VoiceSpeed
import com.example.model.VoiceStyle
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextSecondary
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.flowOf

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
    onSelectPersona: (com.example.model.VoicePersona) -> Unit = {},
    onToggleHandsFree: (Boolean) -> Unit,
    onUpdateGreeting: (enabled: Boolean, hour: Int, minute: Int) -> Unit,
    onToggleAmbientAlerts: (Boolean) -> Unit = {},
    onToggleAmbientStorageAlerts: (Boolean) -> Unit = {},
    onToggleCrossDeviceRelay: (Boolean) -> Unit = {},
    onAuthSuccess: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }
    var isSigningIn by remember { mutableStateOf(false) }
    var authFeedback by remember { mutableStateOf<String?>(null) }

    val firebaseAuth = remember(context) {
        if (JarvisApplication.tryEnsureFirebase(context)) {
            runCatching { Firebase.auth }.getOrNull()
        } else {
            null
        }
    }
    val liveFirebaseUser by (firebaseAuth?.authStateFlow() ?: flowOf(null))
        .collectAsStateWithLifecycle(initialValue = firebaseAuth?.currentUser)

    val activeFirebaseEmail = liveFirebaseUser?.email?.takeIf { it.isNotBlank() }
        ?: loggedInEmail?.takeIf { it.isNotBlank() && liveFirebaseUser != null }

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
                    text = "JARVIS SETTINGS & ACCOUNT",
                    style = MaterialTheme.typography.titleMedium,
                    color = ArcCyan,
                    fontWeight = FontWeight.Bold
                )

                // Section 1: Firebase & Gmail Account Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(HudSurfaceElevated)
                        .border(
                            1.dp,
                            if (!activeFirebaseEmail.isNullOrBlank()) EmeraldOnline.copy(alpha = 0.55f) else StarkGold.copy(alpha = 0.5f),
                            RoundedCornerShape(12.dp)
                        )
                        .padding(12.dp)
                        .testTag("settings_account_card"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("GMAIL / FIREBASE ACCOUNT", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                        Text(
                            text = if (!activeFirebaseEmail.isNullOrBlank()) "ONLINE SYNC" else "LOCAL ONLY",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (!activeFirebaseEmail.isNullOrBlank()) EmeraldOnline else StarkGold
                        )
                    }
                    Text(
                        text = activeFirebaseEmail ?: "Not signed in with Gmail (Local Mode)",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (!activeFirebaseEmail.isNullOrBlank()) EmeraldOnline else Color.White,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("settings_account_email")
                    )

                    if (!authFeedback.isNullOrBlank()) {
                        Text(
                            text = authFeedback ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (authFeedback?.contains("Signed in", ignoreCase = true) == true) EmeraldOnline else AlertCrimson,
                            modifier = Modifier.testTag("settings_auth_feedback")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (credentialManager == null) {
                                    authFeedback = "Google Credential Manager unavailable on this device."
                                    return@Button
                                }
                                authFeedback = null
                                isSigningIn = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isSigningIn = false
                                        authFeedback = "Signed in with Gmail cleanly."
                                        onAuthSuccess()
                                        onDismiss()
                                    },
                                    onAuthError = { msg ->
                                        isSigningIn = false
                                        authFeedback = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = {
                                        isSigningIn = false
                                        authFeedback = "Sign-in cancelled. Run Diagnostics if the picker closes unexpectedly."
                                    }
                                )
                            },
                            enabled = !isSigningIn,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ArcCyan,
                                contentColor = ObsidianBlack
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_google_signin_btn")
                        ) {
                            if (isSigningIn) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = ObsidianBlack,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.VerifiedUser,
                                    contentDescription = "Sign in with Gmail",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (!activeFirebaseEmail.isNullOrBlank()) "Switch Gmail" else "Sign in with Gmail",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }

                        if (!activeFirebaseEmail.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = {
                                    onSignOut()
                                    onDismiss()
                                },
                                border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("settings_signout_btn")
                            ) {
                                Text(
                                    text = "Sign Out",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AlertCrimson,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onOpenDiagnostics()
                                },
                                border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.65f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("settings_run_diagnostics_btn")
                            ) {
                                Icon(Icons.Filled.Build, contentDescription = "Diagnostics", tint = StarkGold, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Diag", style = MaterialTheme.typography.labelSmall, color = StarkGold, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Section 2: Voice & Speech Preferences
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(HudSurfaceElevated)
                        .border(1.dp, HudSurfaceBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("VOICE & SPEECH", style = MaterialTheme.typography.labelSmall, color = ArcCyan, fontWeight = FontWeight.Bold)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Base Mode (${voiceGender.displayLabel})", style = MaterialTheme.typography.bodySmall, color = Color.White)
                        Button(
                            onClick = onToggleGender,
                            colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = ObsidianBlack),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Switch", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }

                    Text("VOICE PERSONA (${com.example.model.VoicePersona.entries.size} VOICES)", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.example.model.VoicePersona.entries.forEach { persona ->
                            val selected = settings.voicePersona == persona
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) ArcCyan.copy(alpha = 0.18f) else HudSurface)
                                    .border(1.dp, if (selected) ArcCyan else HudSurfaceBorder, RoundedCornerShape(10.dp))
                                    .clickable { onSelectPersona(persona) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("voice_persona_${persona.name}"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = persona.displayLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) ArcCyan else Color.White,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                                Text(
                                    text = if (selected) "ACTIVE" else persona.baseGender.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) EmeraldOnline else TextSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Text("VOICE SPEED", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VoiceSpeed.values().forEach { speed ->
                            val selected = settings.voiceSpeed == speed
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) ArcCyan.copy(alpha = 0.2f) else HudSurface)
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

                    Text("SPEECH STYLE", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VoiceStyle.values().forEach { style ->
                            val selected = settings.voiceStyle == style
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) StarkGold.copy(alpha = 0.2f) else HudSurface)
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
                }

                // Section 3: Morning Briefing
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(HudSurfaceElevated)
                        .border(1.dp, HudSurfaceBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("MORNING BRIEFING", style = MaterialTheme.typography.labelSmall, color = StarkGold, fontWeight = FontWeight.Bold)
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

                    if (settings.morningGreetingEnabled) {
                        Text("EARLIEST UNLOCK GREETING TIME", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(5, 6, 7, 8).forEach { hr ->
                                val selected = settings.greetingStartHour == hr
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) StarkGold.copy(alpha = 0.22f) else HudSurface)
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
                }

                // Section 4: Ambient & Background Environment Control
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(HudSurfaceElevated)
                        .border(1.dp, HudSurfaceBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("AMBIENT & CROSS-DEVICE CONTROL", style = MaterialTheme.typography.labelSmall, color = ArcCyan, fontWeight = FontWeight.Bold)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ambient Awareness Alerts", style = MaterialTheme.typography.bodySmall, color = Color.White)
                            Text("Network drops, battery alerts, download completions", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        Switch(
                            checked = settings.ambientAlertsEnabled,
                            onCheckedChange = onToggleAmbientAlerts,
                            modifier = Modifier.testTag("ambient_alerts_switch"),
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = ArcCyan)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Low Storage Warning", style = MaterialTheme.typography.bodySmall, color = Color.White)
                            Text("Proactive alert when internal storage < 1 GB", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        Switch(
                            checked = settings.ambientStorageAlertsEnabled,
                            onCheckedChange = onToggleAmbientStorageAlerts,
                            modifier = Modifier.testTag("ambient_storage_switch"),
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = StarkGold)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Cross-Device Cloud Relay", style = MaterialTheme.typography.bodySmall, color = Color.White)
                            Text("Sync commands & telemetry to Supabase relay", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        Switch(
                            checked = settings.crossDeviceRelayEnabled,
                            onCheckedChange = onToggleCrossDeviceRelay,
                            modifier = Modifier.testTag("cross_device_relay_switch"),
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = EmeraldOnline)
                        )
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
