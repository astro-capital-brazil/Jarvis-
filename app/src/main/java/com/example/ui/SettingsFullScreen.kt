package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.StudyBrainProvider
import com.example.intelligence.AutonomyLevel
import com.example.intelligence.ExecutionOperatingMode
import com.example.intelligence.HistoryDomain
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

private enum class SettingsSubSection(val label: String) {
    GENERAL("General"),
    VOICE("Voice & HUD"),
    AUTONOMY("Autonomy & Modes"),
    SYSTEM("Diagnostics & Resources"),
    HISTORY("History")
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
    var section by remember { mutableStateOf(SettingsSubSection.GENERAL) }
    val uiLayoutConfig by viewModel.uiLayoutConfig.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .navigationBarsPadding()
            .testTag("settings_fullscreen")
    ) {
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
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Chat", tint = TextPrimary)
                    }
                    Icon(Icons.Filled.Settings, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                }
                Text(
                    text = "Private Session",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldOnline,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                    modifier = Modifier.testTag("settings_tab_${tab.name.lowercase()}")
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (section) {
                SettingsSubSection.GENERAL -> {
                    item {
                        SettingsSectionCard(title = "Privacy & Internal Preferences") {
                            Text(
                                text = "Personal identity, budget limits, preferences, morning greeting schedule, and cloud sync are securely managed internally inside Jarvis and backed up to Supabase automatically every 2 weeks.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                text = "Tell Jarvis in chat anytime to update your budget, schedule, voice persona, personality, or run an immediate backup.",
                                style = MaterialTheme.typography.labelSmall,
                                color = ArcCyan
                            )
                            HorizontalDivider(color = HudSurfaceBorder)
                            SettingsSwitchRow(
                                title = "Ambient & Proximity Alerts",
                                subtitle = "Notify softly when battery drops or storage runs low",
                                checked = settings.ambientAlertsEnabled,
                                onCheckedChange = {
                                    viewModel.toggleAmbientAlerts(it)
                                    viewModel.logGlobalHistory(HistoryDomain.SETTINGS, "Notifications", "Ambient alerts = $it", "")
                                }
                            )
                        }
                    }
                }

                SettingsSubSection.VOICE -> {
                    item {
                        SettingsSectionCard(title = "Audio Output & Hardware Controls") {
                            SettingsSwitchRow(
                                title = "Mute Spoken Output",
                                subtitle = "Keep replies silent visually",
                                checked = isMuted,
                                onCheckedChange = { viewModel.toggleMute() }
                            )
                            SettingsSwitchRow(
                                title = "Hands-Free Continuous Voice",
                                subtitle = "Relisten automatically after Jarvis finishes speaking",
                                checked = settings.handsFreeModeEnabled,
                                onCheckedChange = { viewModel.toggleHandsFreeMode(it) }
                            )
                            SettingsSwitchRow(
                                title = "Always Listening Background Wake Word",
                                subtitle = "Listen for 'Hey Jarvis' in foreground service",
                                checked = settings.alwaysListeningEnabled,
                                onCheckedChange = { viewModel.toggleAlwaysListening(it) }
                            )
                            SettingsSwitchRow(
                                title = "Siri-Style Ephemeral Wake HUD",
                                subtitle = "Pulse indicator only when waking on voice command",
                                checked = settings.siriWakeOverlayEnabled,
                                onCheckedChange = { viewModel.toggleSiriWakeOverlay(it) }
                            )
                            SettingsSwitchRow(
                                title = "Silent HUD (No Wake Beep)",
                                subtitle = "Visual glow without audio chime",
                                checked = settings.silentHudEnabled,
                                onCheckedChange = { viewModel.toggleSilentHud(it) }
                            )
                            SettingsSwitchRow(
                                title = "Smart Morning Unlock Greeting",
                                subtitle = "Briefing schedule & test managed internally via Jarvis",
                                checked = settings.morningGreetingEnabled,
                                onCheckedChange = {
                                    viewModel.updateMorningGreetingSettings(
                                        it,
                                        settings.greetingStartHour,
                                        settings.greetingStartMinute
                                    )
                                }
                            )
                        }
                    }
                }

                SettingsSubSection.AUTONOMY -> {
                    item {
                        SettingsSectionCard(title = "24/7 Autopilot, Operating Modes & Offline Safety") {
                            SettingsSwitchRow(
                                title = "Enable 24/7 Autopilot Consciousness",
                                subtitle = "Background monitoring & class-silent automation",
                                checked = settings.autopilotEnabled,
                                onCheckedChange = { viewModel.toggleAutopilot(it) }
                            )
                            SettingsSwitchRow(
                                title = "Forced Offline Mode",
                                subtitle = "Keep all queries strictly on local offline core & PDFs",
                                checked = settings.offlineModeForced,
                                onCheckedChange = { viewModel.toggleOfflineModeForced(it) }
                            )
                            Text("Autonomy Guardrail Level", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AutonomyLevel.entries.forEach { lvl ->
                                    FilterChip(
                                        selected = settings.autonomyLevel == lvl,
                                        onClick = { viewModel.setAutonomyLevel(lvl) },
                                        label = { Text(lvl.label) }
                                    )
                                }
                            }
                            Text("Execution Operating Mode", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ExecutionOperatingMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = commandCentreState.operatingMode == mode,
                                        onClick = { viewModel.setOperatingMode(mode) },
                                        label = { Text(mode.label) }
                                    )
                                }
                            }
                        }
                    }
                    item {
                        SettingsSectionCard(title = "Modular Capability Packs (${commandCentreState.capabilities.size})") {
                            commandCentreState.capabilities.forEach { cap ->
                                SettingsSwitchRow(
                                    title = "${cap.name} (${cap.compositeScore}/100)",
                                    subtitle = "${cap.systemRange} • ${cap.description}",
                                    checked = cap.enabled,
                                    onCheckedChange = { viewModel.toggleCapabilityPack(cap.id, it) }
                                )
                            }
                        }
                    }
                }

                SettingsSubSection.SYSTEM -> {
                    if (uiLayoutConfig.showDiagnosticInSettings) {
                        item {
                            LiveDiagnosticNotifierBanner(
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    item {
                        SettingsSectionCard(title = "Device Diagnostics & Compatibility Suite") {
                            Text(
                                text = "Run full hardware, storage, voice, and Android permission compatibility checks.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onRunDiagnostics, colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black)) {
                                    Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Run Full Diagnostics")
                                }
                                OutlinedButton(onClick = { viewModel.refreshCommandCentre() }) {
                                    Text("Refresh Telemetry")
                                }
                            }
                            HorizontalDivider(color = HudSurfaceBorder)
                            SettingsSwitchRow(
                                title = "Show Live Diagnostics in Settings",
                                subtitle = "Diagnostic pinning and layout rollback are controlled internally via Jarvis",
                                checked = uiLayoutConfig.showDiagnosticInSettings,
                                onCheckedChange = { enabled ->
                                    viewModel.updateUiLayoutConfig { it.copy(showDiagnosticInSettings = enabled) }
                                }
                            )
                        }
                    }
                    item {
                        val res = commandCentreState.resourceSnapshot
                        SettingsSectionCard(title = "Resource Utilization & Token Metering") {
                            if (res == null) {
                                Text("Tap Refresh Telemetry above to sample RAM, storage, battery, and token usage.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            } else {
                                Text("RAM: ${res.usedRamMb}/${res.totalRamMb} MB • Free Storage: ${res.freeStorageMb} MB", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                Text("Battery: ${res.batteryPercent}% • Route: ${res.recommendedTier}", style = MaterialTheme.typography.bodySmall, color = ArcCyan)
                                Text("Calls: ${res.totalAiCalls} • Est Tokens: ${res.estimatedTokensTotal} • Est Cost: $${String.format(java.util.Locale.US, "%.4f", res.estimatedCostUsd)}", style = MaterialTheme.typography.bodySmall, color = StarkGold)
                            }
                        }
                    }
                }

                SettingsSubSection.HISTORY -> {
                    item {
                        GlobalHistorySection(
                            events = globalHistory,
                            domainFilter = HistoryDomain.SETTINGS,
                            historyStore = viewModel.globalHistoryStore,
                            onClearDomain = { viewModel.clearHistoryForDomain(it) }
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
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
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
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
