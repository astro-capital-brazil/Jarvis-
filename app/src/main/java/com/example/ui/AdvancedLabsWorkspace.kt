package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.intelligence.AttentionFocusState
import com.example.intelligence.FocusModeProfile
import com.example.intelligence.FutureEventWatch
import com.example.intelligence.KnowledgeUniverseQueryResult
import com.example.intelligence.LabInvestigation
import com.example.intelligence.OpportunityStatus
import com.example.intelligence.RecordedAudioClip
import com.example.intelligence.RecordingSessionState
import com.example.intelligence.RecordingStatusSnapshot
import com.example.intelligence.SelfHealingDiagnostic
import com.example.intelligence.SimulationLabResult
import com.example.intelligence.TrackedOpportunity
import com.example.intelligence.UrlSafetyAssessment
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

enum class AdvancedLabTab(val label: String) {
    SIM_LAB("Sim Lab"),
    COUNCIL("Counsel & Council"),
    RECORDER("Recorder & Voice"),
    UNIVERSE("Universe & Opps"),
    FOCUS_SECURITY("Focus & Heal")
}

data class AdvancedIntelligenceUiState(
    val simulationResult: SimulationLabResult? = null,
    val cognitiveOutput: String? = null,
    val recordingStatus: RecordingStatusSnapshot = RecordingStatusSnapshot(),
    val recordedClips: List<RecordedAudioClip> = emptyList(),
    val voiceDiagnostics: String = "",
    val universeResult: KnowledgeUniverseQueryResult? = null,
    val opportunities: List<TrackedOpportunity> = emptyList(),
    val learningInvestigations: List<LabInvestigation> = emptyList(),
    val futureWatches: List<FutureEventWatch> = emptyList(),
    val attentionFocus: AttentionFocusState = AttentionFocusState(),
    val urlSafetyResult: UrlSafetyAssessment? = null,
    val selfHealingDiagnostic: SelfHealingDiagnostic? = null
)

data class AdvancedIntelligenceActions(
    val onRunMathSim: (String) -> Unit = {},
    val onRunSqlSim: (String) -> Unit = {},
    val onRunApiSandbox: (String, String, Boolean) -> Unit = { _, _, _ -> },
    val onSaveSandboxCode: (String, String) -> Unit = { _, _ -> },
    val onRollbackSandboxCode: (String) -> Unit = {},
    val onRunHumanCounsel: (String) -> Unit = {},
    val onRunThinkingCouncil: (String) -> Unit = {},
    val onRunRealitySim: (String) -> Unit = {},
    val onRunTruthVerify: (String, Boolean) -> Unit = { _, _ -> },
    val onRunStrategicForesight: (String) -> Unit = {},
    val onGenerateMeetingBrief: (String) -> Unit = {},
    val onGenerateNegotiation: (String, String) -> Unit = { _, _ -> },
    val onStartRecording: (String) -> Unit = {},
    val onPauseRecording: () -> Unit = {},
    val onResumeRecording: () -> Unit = {},
    val onStopRecording: () -> Unit = {},
    val onPlayClip: (String) -> Unit = {},
    val onStopPlayback: () -> Unit = {},
    val onDeleteClip: (String) -> Unit = {},
    val onAnalyzeClipAi: (String) -> Unit = {},
    val onShareClipFile: (String) -> Unit = {},
    val onSearchUniverse: (String) -> Unit = {},
    val onDiscoverOpportunities: (String) -> Unit = {},
    val onUpdateOpportunityStatus: (String, OpportunityStatus) -> Unit = { _, _ -> },
    val onRunLearningLab: (String, String) -> Unit = { _, _ -> },
    val onAddFutureWatch: (String, String, String) -> Unit = { _, _, _ -> },
    val onRefreshFutureWatch: (String) -> Unit = {},
    val onDeleteFutureWatch: (String) -> Unit = {},
    val onSetFocusProfile: (FocusModeProfile, Int) -> Unit = { _, _ -> },
    val onDrainFocusDigest: () -> Unit = {},
    val onScanUrlSafety: (String) -> Unit = {},
    val onRunSelfHealScan: () -> Unit = {},
    val onRunSelfHealRepair: () -> Unit = {}
)

@Composable
fun AdvancedIntelligenceWorkspace(
    state: AdvancedIntelligenceUiState,
    actions: AdvancedIntelligenceActions
) {
    var activeTab by remember { mutableStateOf(AdvancedLabTab.SIM_LAB) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AdvancedLabTab.entries.forEach { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = { activeTab = tab },
                    label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("adv_lab_tab_${tab.name.lowercase()}")
                )
            }
        }

        when (activeTab) {
            AdvancedLabTab.SIM_LAB -> SimulationLabPanel(state.simulationResult, actions)
            AdvancedLabTab.COUNCIL -> CognitiveCouncilAndForesightPanel(state.cognitiveOutput, actions)
            AdvancedLabTab.RECORDER -> RecorderAndVoicePanel(
                recordingStatus = state.recordingStatus,
                clips = state.recordedClips,
                voiceDiagnostics = state.voiceDiagnostics,
                actions = actions
            )
            AdvancedLabTab.UNIVERSE -> UniverseOpportunitiesAndFuturePanel(state, actions)
            AdvancedLabTab.FOCUS_SECURITY -> FocusSecurityAndHealingPanel(state, actions)
        }
    }
}

@Composable
private fun SimulationLabPanel(
    result: SimulationLabResult?,
    actions: AdvancedIntelligenceActions
) {
    var simMode by remember { mutableStateOf("MATH") }
    var exprInput by remember { mutableStateOf("P=101.325; V=0.25; n=2.5; T=310; PV_check=n*r_gas*T") }
    var sqlInput by remember { mutableStateOf("CREATE TABLE stress(id INTEGER, mpa REAL); INSERT INTO stress VALUES (1, 245.5), (2, 310.2); SELECT ROUND(AVG(mpa),2) AS avg_mpa FROM stress;") }
    var apiUrlInput by remember { mutableStateOf("https://httpbin.org/get") }
    var codePathInput by remember { mutableStateOf("thermal_notes.txt") }
    var codeBodyInput by remember { mutableStateOf("Q = m * c * delta_T // Verified energy balance") }

    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Science, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(18.dp))
                Text("UNIVERSAL SIMULATION LAB (SANDBOXED)", style = MaterialTheme.typography.titleSmall, color = ArcCyan, fontWeight = FontWeight.Bold)
            }
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("MATH" to "Math/Eng", "SQL" to "SQL (In-Memory)", "API" to "API Sandbox", "CODE" to "Code File").forEach { (id, lbl) ->
                    FilterChip(
                        selected = simMode == id,
                        onClick = { simMode = id },
                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("sim_mode_${id.lowercase()}")
                    )
                }
            }

            when (simMode) {
                "MATH" -> {
                    OutlinedTextField(
                        value = exprInput,
                        onValueChange = { exprInput = it },
                        label = { Text("Variables & Formulas (use ; or newline)") },
                        colors = hudTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("sim_math_input")
                    )
                    Button(
                        onClick = { actions.onRunMathSim(exprInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sim_math_run_btn")
                    ) {
                        Text("Run Formula Simulation", fontWeight = FontWeight.Bold)
                    }
                }
                "SQL" -> {
                    OutlinedTextField(
                        value = sqlInput,
                        onValueChange = { sqlInput = it },
                        label = { Text("In-Memory SQLite Query (ATTACH/External Blocked)") },
                        colors = hudTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("sim_sql_input")
                    )
                    Button(
                        onClick = { actions.onRunSqlSim(sqlInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sim_sql_run_btn")
                    ) {
                        Text("Execute Isolated SQL", fontWeight = FontWeight.Bold)
                    }
                }
                "API" -> {
                    OutlinedTextField(
                        value = apiUrlInput,
                        onValueChange = { apiUrlInput = it },
                        label = { Text("Target URL (SSRF / LAN Protected)") },
                        singleLine = true,
                        colors = hudTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("sim_api_url_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { actions.onRunApiSandbox(apiUrlInput, "GET", false) },
                            border = BorderStroke(1.dp, StarkGold),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("sim_api_dry_btn")
                        ) {
                            Text("Dry-Run Check", color = StarkGold, style = MaterialTheme.typography.labelSmall)
                        }
                        Button(
                            onClick = { actions.onRunApiSandbox(apiUrlInput, "GET", true) },
                            colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("sim_api_live_btn")
                        ) {
                            Text("Safe Live GET", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                "CODE" -> {
                    OutlinedTextField(
                        value = codePathInput,
                        onValueChange = { codePathInput = it },
                        label = { Text("Sandbox Relative File") },
                        singleLine = true,
                        colors = hudTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = codeBodyInput,
                        onValueChange = { codeBodyInput = it },
                        label = { Text("Source / Spec Content (Zero DCL)") },
                        colors = hudTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { actions.onSaveSandboxCode(codePathInput, codeBodyInput) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline, contentColor = ObsidianBlack),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("sim_code_save_btn")
                        ) {
                            Text("Backup & Save", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = { actions.onRollbackSandboxCode(codePathInput) },
                            border = BorderStroke(1.dp, AlertCrimson),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("sim_code_rollback_btn")
                        ) {
                            Text("Rollback", color = AlertCrimson, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            if (result != null) {
                Surface(
                    color = HudSurface,
                    border = BorderStroke(1.dp, if (result.success) EmeraldOnline else AlertCrimson),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().testTag("sim_result_box")
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${result.mode} • ${if (result.success) "OK" else "BLOCKED/ERROR"} (${result.executionTimeMs}ms)",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (result.success) EmeraldOnline else AlertCrimson,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = result.outputText.ifBlank { result.errorMessage ?: "" },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CognitiveCouncilAndForesightPanel(
    outputText: String?,
    actions: AdvancedIntelligenceActions
) {
    var topicInput by remember { mutableStateOf("") }
    var extraInput by remember { mutableStateOf("") }

    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Psychology, contentDescription = null, tint = StarkGold, modifier = Modifier.size(18.dp))
                Text("COUNSEL, COUNCIL, TRUTH & FORESIGHT", style = MaterialTheme.typography.titleSmall, color = StarkGold, fontWeight = FontWeight.Bold)
            }
            OutlinedTextField(
                value = topicInput,
                onValueChange = { topicInput = it },
                label = { Text("Question, Claim, Decision, or Person") },
                colors = hudTextFieldColors(),
                modifier = Modifier.fillMaxWidth().testTag("council_topic_input")
            )
            OutlinedTextField(
                value = extraInput,
                onValueChange = { extraInput = it },
                label = { Text("Optional Context / BATNA Fallback") },
                singleLine = true,
                colors = hudTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            val queryText = topicInput.ifBlank { "Should I take an engineering workshop overload this semester?" }
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { actions.onRunHumanCounsel(queryText) }, border = BorderStroke(1.dp, StarkGold), modifier = Modifier.testTag("btn_human_counsel")) {
                    Text("Honest Counsel", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                }
                OutlinedButton(onClick = { actions.onRunThinkingCouncil(queryText) }, border = BorderStroke(1.dp, ArcCyan), modifier = Modifier.testTag("btn_thinking_council")) {
                    Text("4-Role Council", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                }
                OutlinedButton(onClick = { actions.onRunRealitySim(queryText) }, border = BorderStroke(1.dp, EmeraldOnline), modifier = Modifier.testTag("btn_reality_sim")) {
                    Text("Reality Sim", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                }
                OutlinedButton(onClick = { actions.onRunTruthVerify(queryText, true) }, border = BorderStroke(1.dp, ArcCyan), modifier = Modifier.testTag("btn_truth_verify")) {
                    Text("Verify Claim", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                }
                OutlinedButton(onClick = { actions.onRunStrategicForesight(queryText) }, border = BorderStroke(1.dp, StarkGold), modifier = Modifier.testTag("btn_strategic_foresight")) {
                    Text("Foresight", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                }
                OutlinedButton(onClick = { actions.onGenerateMeetingBrief(queryText) }, border = BorderStroke(1.dp, EmeraldOnline), modifier = Modifier.testTag("btn_meeting_brief")) {
                    Text("Meeting Brief", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                }
                OutlinedButton(onClick = { actions.onGenerateNegotiation(queryText, extraInput) }, border = BorderStroke(1.dp, ArcCyan), modifier = Modifier.testTag("btn_negotiation")) {
                    Text("Negotiation", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                }
            }

            if (!outputText.isNullOrBlank()) {
                Surface(
                    color = HudSurface,
                    border = BorderStroke(1.dp, HudSurfaceBorder),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().testTag("cognitive_output_surface")
                ) {
                    Text(
                        text = outputText,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RecorderAndVoicePanel(
    recordingStatus: RecordingStatusSnapshot,
    clips: List<RecordedAudioClip>,
    voiceDiagnostics: String,
    actions: AdvancedIntelligenceActions
) {
    var clipTitle by remember { mutableStateOf("Lecture Note Recording") }

    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(18.dp))
                Text("EXPRESSIVE VOICE & RECORDING STUDIO", style = MaterialTheme.typography.titleSmall, color = ArcCyan, fontWeight = FontWeight.Bold)
            }
            if (voiceDiagnostics.isNotBlank()) {
                Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Voice Diagnostics: $voiceDiagnostics",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            OutlinedTextField(
                value = clipTitle,
                onValueChange = { clipTitle = it },
                label = { Text("Recording Title (Permission & Foreground Visible)") },
                singleLine = true,
                colors = hudTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Status: ${recordingStatus.state.name} (${recordingStatus.elapsedSeconds}s) — ${recordingStatus.statusNote}",
                style = MaterialTheme.typography.labelSmall,
                color = if (recordingStatus.state == RecordingSessionState.RECORDING) AlertCrimson else StarkGold
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (recordingStatus.state == RecordingSessionState.IDLE) {
                    Button(
                        onClick = { actions.onStartRecording(clipTitle) },
                        colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson, contentColor = Color.White),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("studio_record_start_btn")
                    ) {
                        Icon(Icons.Filled.Mic, contentDescription = "Start Recording", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Record Audio", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            if (recordingStatus.state == RecordingSessionState.PAUSED) actions.onResumeRecording() else actions.onPauseRecording()
                        },
                        border = BorderStroke(1.dp, StarkGold),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("studio_record_pause_btn")
                    ) {
                        Icon(
                            if (recordingStatus.state == RecordingSessionState.PAUSED) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = "Pause or Resume",
                            tint = StarkGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (recordingStatus.state == RecordingSessionState.PAUSED) "Resume" else "Pause", color = StarkGold, style = MaterialTheme.typography.labelSmall)
                    }
                    Button(
                        onClick = actions.onStopRecording,
                        colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson, contentColor = Color.White),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("studio_record_stop_btn")
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = "Stop Recording", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop & Save", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (clips.isEmpty()) {
                Text("No saved audio recordings yet.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
            } else {
                clips.take(6).forEach { clip ->
                    val isPlaying = recordingStatus.playingClipId == clip.id
                    Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${clip.title} (${clip.durationSeconds}s • ${clip.sizeBytes / 1024} KB)", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                            if (clip.transcriptSummary.isNotBlank()) {
                                Text("AI Notes: ${clip.transcriptSummary}", style = MaterialTheme.typography.bodySmall, color = EmeraldOnline)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(
                                    onClick = { if (isPlaying) actions.onStopPlayback() else actions.onPlayClip(clip.id) },
                                    border = BorderStroke(1.dp, ArcCyan)
                                ) {
                                    Text(if (isPlaying) "Stop Play" else "Play", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                                }
                                OutlinedButton(
                                    onClick = { actions.onAnalyzeClipAi(clip.id) },
                                    border = BorderStroke(1.dp, EmeraldOnline)
                                ) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = "Transcribe", tint = EmeraldOnline, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Transcribe", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                                }
                                IconButton(
                                    onClick = { actions.onShareClipFile(clip.filePath) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = "Share clip", tint = StarkGold)
                                }
                                IconButton(
                                    onClick = { actions.onDeleteClip(clip.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete clip", tint = AlertCrimson)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
