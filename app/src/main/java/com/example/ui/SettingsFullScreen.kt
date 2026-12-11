package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hardware.JarvisDeviceAdminController
import com.example.hardware.JarvisPermissionManager
import com.example.data.StudyBrainProvider
import com.example.model.JarvisMode
import com.example.model.JarvisSettingsState
import com.example.model.NoteItem
import com.example.model.SavedImageItem
import com.example.model.SupabaseConfig
import com.example.model.UserProfileMemory
import com.example.model.VoiceGender
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.JarvisViewModel

private enum class SettingsSubSection(val label: String, val testTag: String) {
    BASIC("Basic Settings", "settings_tab_general"),
    SYSTEM("Internal Brain Health", "settings_tab_system")
}

@Composable
fun SettingsFullScreen(
    viewModel: JarvisViewModel,
    settings: JarvisSettingsState,
    voiceGender: VoiceGender,
    isMuted: Boolean,
    activeMode: JarvisMode,
    loggedInEmail: String?,
    profile: UserProfileMemory?,
    notes: List<NoteItem>,
    images: List<SavedImageItem>,
    supabaseConfig: SupabaseConfig,
    commandCentreState: CommandCentreUiState,
    selectedStudyProvider: StudyBrainProvider,
    studyEdgeSlug: String,
    globalHistory: List<com.example.intelligence.GlobalHistoryEvent>,
    onBack: () -> Unit,
    onSignOut: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onOpenMemoryEditor: () -> Unit,
    onUploadMemoryPhoto: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onSelectStudyProvider: (StudyBrainProvider) -> Unit,
    onUpdateStudyEdgeSlug: (String) -> Unit
) {
    val context = LocalContext.current
    val permManager = remember(context) { JarvisPermissionManager(context) }
    val adminController = remember(context) { JarvisDeviceAdminController(context) }
    val isDeviceAdminActive = adminController.isDeviceAdminActive()
    var section by remember { mutableStateOf(SettingsSubSection.BASIC) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .navigationBarsPadding()
            .testTag("settings_fullscreen")
    ) {
        // Clean Minimal Header
        Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_back_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Chat",
                            tint = TextPrimary
                        )
                    }
                    Icon(
                        Icons.Filled.Settings,
                        contentDescription = null,
                        tint = ArcCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        "Settings",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (settings.autopilotEnabled) "24/7 Background ON" else "Background Standby",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (settings.autopilotEnabled) EmeraldOnline else StarkGold,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
            }
        }

        // Section Tabs (Basic vs Internal Brain Health)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SettingsSubSection.entries.forEach { tab ->
                FilterChip(
                    selected = section == tab,
                    onClick = { section = tab },
                    label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ArcCyan.copy(alpha = 0.2f),
                        selectedLabelColor = ArcCyan
                    ),
                    modifier = Modifier.testTag(tab.testTag)
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (section) {
                SettingsSubSection.BASIC -> {
                    // 0. Live Diagnosis Box (Restored right inside main Settings view)
                    item {
                        LiveDiagnosticNotifierBanner(
                            modifier = Modifier.fillMaxWidth(),
                            onRescanClick = { onRunDiagnostics() }
                        )
                    }

                    // 1. Device Administration & System Security Privileges
                    item {
                        SettingsSectionCard(
                            title = "Device Administrator & System Privileges",
                            testTag = "settings_device_admin_card"
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Security,
                                            contentDescription = "Device Admin Status",
                                            tint = if (isDeviceAdminActive) EmeraldOnline else StarkGold,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (isDeviceAdminActive) "Device Admin: ACTIVE" else "Device Admin: Not Granted",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isDeviceAdminActive) EmeraldOnline else StarkGold
                                        )
                                    }
                                    Text(
                                        text = if (isDeviceAdminActive) {
                                            "Jarvis can lock your screen instantly, watch failed unlocks, and manage camera privacy."
                                        } else {
                                            "Grant in Phone Settings so Jarvis can lock your screen, monitor failed unlock attempts, and manage privacy policies."
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }
                                OutlinedButton(
                                    onClick = { permManager.openPermissionSettingById("device_admin") },
                                    border = BorderStroke(1.dp, if (isDeviceAdminActive) EmeraldOnline else ArcCyan),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("settings_device_admin_btn")
                                ) {
                                    Text(
                                        text = if (isDeviceAdminActive) "Manage" else "Grant",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isDeviceAdminActive) EmeraldOnline else ArcCyan
                                    )
                                }
                            }
                        }
                    }

                    // 2. Jarvis 24/7 Background Always Active
                    item {
                        SettingsSectionCard(title = "Jarvis 24/7 Background Companion") {
                            SettingsSwitchRow(
                                title = "Always Run in Background",
                                subtitle = "Jarvis runs in the background always — no need to open the app to access features, tasks, or voice",
                                checked = settings.autopilotEnabled,
                                onCheckedChange = {
                                    viewModel.toggleAutopilot(it)
                                    viewModel.toggleAlwaysListening(it)
                                }
                            )
                            HorizontalDivider(color = HudSurfaceBorder)
                            SettingsSwitchRow(
                                title = "Always Listening ('Hey Jarvis')",
                                subtitle = "Wake and execute phone actions or voice queries directly from the background",
                                checked = settings.alwaysListeningEnabled,
                                onCheckedChange = { viewModel.toggleAlwaysListening(it) }
                            )
                            SettingsSwitchRow(
                                title = "Hands-Free Voice Relisten",
                                subtitle = "Relisten automatically after Jarvis speaks for seamless ongoing voice gist",
                                checked = settings.handsFreeModeEnabled,
                                onCheckedChange = { viewModel.toggleHandsFreeMode(it) }
                            )
                            SettingsSwitchRow(
                                title = "Siri-Style Wake Glow HUD",
                                subtitle = "Light wave pulse appears only when Jarvis is actively speaking or listening",
                                checked = settings.siriWakeOverlayEnabled,
                                onCheckedChange = { viewModel.toggleSiriWakeOverlay(it) }
                            )
                            SettingsSwitchRow(
                                title = "Persistent J Icon (Floating Overlay)",
                                subtitle = "Floating J icon stays on screen 24/7 even when the app is closed or cleared — tap to speak, type, or command Jarvis anytime",
                                checked = settings.floatingOrbEnabled,
                                onCheckedChange = { viewModel.toggleFloatingOrb(it) },
                                testTag = "settings_floating_j_icon_switch"
                            )
                        }
                    }

                    // 3. Audio & Spoken Responses
                    item {
                        SettingsSectionCard(title = "Audio & Voice Output") {
                            SettingsSwitchRow(
                                title = "Mute Spoken Replies",
                                subtitle = "Keep responses visual only (speech synthesizer muted)",
                                checked = isMuted,
                                onCheckedChange = { viewModel.toggleMute() }
                            )
                            SettingsSwitchRow(
                                title = "Silent Wake HUD",
                                subtitle = "Glow visual indicator without audio chime",
                                checked = settings.silentHudEnabled,
                                onCheckedChange = { viewModel.toggleSilentHud(it) }
                            )
                        }
                    }

                    // 4. Connectivity & Local AI
                    item {
                        SettingsSectionCard(title = "Connectivity & Offline Core") {
                            SettingsSwitchRow(
                                title = "Forced Offline Mode",
                                subtitle = "Keep queries strictly on device-local AI core, PDFs, and internal memories without internet",
                                checked = settings.offlineModeForced,
                                onCheckedChange = { viewModel.toggleOfflineModeForced(it) }
                            )
                        }
                    }

                    // 4. Autonomous Central Brain Card (Explaining where all buttons moved)
                    item {
                        Surface(
                            color = HudSurface,
                            border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Psychology,
                                        contentDescription = null,
                                        tint = ArcCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        "Jarvis Central Brain (Autonomous)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                }
                                Text(
                                    text = "All unnecessary buttons have been relocated into Jarvis's internal software. Your personal profile, budget, 6:00 AM morning greeting briefing, diagnostic self-repair, capability packs, and 2-week Supabase backups run automatically.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Text(
                                    text = "💡 Tip: You can gist with Jarvis naturally or say 'update my budget', 'change my name to Commander', or 'run backup' in chat or via background voice anytime to adjust anything.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ArcCyan
                                )
                            }
                        }
                    }
                }

                SettingsSubSection.SYSTEM -> {
                    item {
                        LiveDiagnosticNotifierBanner(
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        SettingsSectionCard(title = "Autonomous Diagnostics & Health") {
                            Text(
                                text = "Jarvis runs background health checks on permissions, storage, audio hardware, and telemetry automatically.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                text = "System integrity and background sync are managed internally with zero manual button clutter.",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldOnline
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(28.dp)) }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    testTag: String? = null,
    content: @Composable () -> Unit
) {
    Surface(
        color = HudSurface,
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .let { if (testTag != null) it.testTag(testTag) else it }
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextPrimary)
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (testTag != null) it.testTag(testTag) else it },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
