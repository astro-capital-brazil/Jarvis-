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
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.TrendingUp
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.intelligence.FocusModeProfile
import com.example.intelligence.OpportunityStatus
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
fun UniverseOpportunitiesAndFuturePanel(
    state: AdvancedIntelligenceUiState,
    actions: AdvancedIntelligenceActions
) {
    var universeQuery by remember { mutableStateOf("") }
    var oppQuery by remember { mutableStateOf("mechanical engineering scholarship fellowship 2026") }
    var labSubject by remember { mutableStateOf("Thermodynamics Cycle") }
    var labQuestion by remember { mutableStateOf("eta = 1 - (290.0 / 650.0)") }
    var watchTitle by remember { mutableStateOf("") }
    var watchCond by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 1. Personal Knowledge Universe (#16)
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Explore, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(18.dp))
                    Text("PERSONAL KNOWLEDGE UNIVERSE", style = MaterialTheme.typography.titleSmall, color = ArcCyan, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(
                    value = universeQuery,
                    onValueChange = { universeQuery = it },
                    label = { Text("Semantic Query Across Notes, PDFs, Memories & Lab") },
                    singleLine = true,
                    colors = hudTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("universe_query_input")
                )
                Button(
                    onClick = { actions.onSearchUniverse(universeQuery.ifBlank { "engineering" }) },
                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("universe_search_btn")
                ) {
                    Text("Search Knowledge Graph", fontWeight = FontWeight.Bold)
                }
                val uRes = state.universeResult
                if (uRes != null) {
                    uRes.matchedNodes.take(4).forEach { node ->
                        Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text("[${node.provenance.label}] ${node.title} (${node.domain})", style = MaterialTheme.typography.labelSmall, color = StarkGold, fontWeight = FontWeight.Bold)
                                Text(node.content.take(150), style = MaterialTheme.typography.bodySmall, color = Color.White)
                            }
                        }
                    }
                    if (uRes.detectedKnowledgeGaps.isNotEmpty()) {
                        Text("Knowledge Gaps: ${uRes.detectedKnowledgeGaps.joinToString("; ")}", style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                    }
                }
            }
        }

        // 2. Opportunity Intelligence (#17)
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("VERIFIED OPPORTUNITY RADAR (${state.opportunities.size})", style = MaterialTheme.typography.titleSmall, color = EmeraldOnline, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = oppQuery,
                    onValueChange = { oppQuery = it },
                    label = { Text("Search Scholarships / Grants / Internships") },
                    singleLine = true,
                    colors = hudTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { actions.onDiscoverOpportunities(oppQuery) },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline, contentColor = ObsidianBlack),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("opp_discover_btn")
                ) {
                    Text("Discover Verified Opportunities", fontWeight = FontWeight.Bold)
                }
                state.opportunities.take(4).forEach { opp ->
                    Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("${opp.title} • ${opp.fitScorePercent}% Fit", style = MaterialTheme.typography.labelMedium, color = ArcCyan, fontWeight = FontWeight.Bold)
                            Text("${opp.category} • Due: ${opp.deadlineHint} • ${opp.status.label}", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                            if (!opp.credibilityWarning.isNullOrBlank()) {
                                Text("Warning: ${opp.credibilityWarning}", style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { actions.onUpdateOpportunityStatus(opp.id, OpportunityStatus.PREPARING_DRAFT) }) {
                                    Text("Draft Checklist", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                                }
                                OutlinedButton(onClick = { actions.onUpdateOpportunityStatus(opp.id, OpportunityStatus.DISMISSED) }) {
                                    Text("Dismiss", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Autonomous Learning & Experimentation Lab (#19)
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Science, contentDescription = null, tint = StarkGold, modifier = Modifier.size(16.dp))
                    Text("AUTONOMOUS LEARNING LAB (${state.learningInvestigations.size})", style = MaterialTheme.typography.titleSmall, color = StarkGold, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(value = labSubject, onValueChange = { labSubject = it }, label = { Text("Subject / Topic") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = labQuestion, onValueChange = { labQuestion = it }, label = { Text("Question or Hypothesis Expression") }, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = { actions.onRunLearningLab(labSubject, labQuestion) },
                    colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = ObsidianBlack),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("learning_lab_run_btn")
                ) {
                    Text("Investigate & Log Findings", fontWeight = FontWeight.Bold)
                }
                state.learningInvestigations.take(2).forEach { inv ->
                    Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(inv.teachBackSummary, style = MaterialTheme.typography.bodySmall, color = Color.White, modifier = Modifier.padding(8.dp))
                    }
                }
            }
        }

        // 4. Future Event Intelligence Watchlist (#14)
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, HudSurfaceBorder),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.TrendingUp, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(16.dp))
                    Text("FUTURE EVENT WATCHLIST (${state.futureWatches.size})", style = MaterialTheme.typography.titleSmall, color = ArcCyan, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(value = watchTitle, onValueChange = { watchTitle = it }, label = { Text("Event to Watch (e.g. MAU Portal Registration)") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = watchCond, onValueChange = { watchCond = it }, label = { Text("Condition / Keyword to Monitor") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedButton(
                    onClick = {
                        if (watchTitle.isNotBlank() && watchCond.isNotBlank()) {
                            actions.onAddFutureWatch(watchTitle, watchCond, "Ongoing")
                            watchTitle = ""
                            watchCond = ""
                        }
                    },
                    border = BorderStroke(1.dp, ArcCyan),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("future_watch_add_btn")
                ) {
                    Text("Add Monitored Future Watch", color = ArcCyan)
                }
                state.futureWatches.take(4).forEach { w ->
                    Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${w.title} • ${w.currentProbabilityPercent}% ±${w.uncertaintyMarginPercent}%", style = MaterialTheme.typography.labelMedium, color = StarkGold, fontWeight = FontWeight.Bold)
                                Text(w.conditionToWatch, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            IconButton(onClick = { actions.onRefreshFutureWatch(w.id) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Refresh event", tint = ArcCyan)
                            }
                            IconButton(onClick = { actions.onDeleteFutureWatch(w.id) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete watch", tint = TextMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FocusSecurityAndHealingPanel(
    state: AdvancedIntelligenceUiState,
    actions: AdvancedIntelligenceActions
) {
    var urlToCheck by remember { mutableStateOf("https://mau.edu.ng") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 1. Attention, Deep Work & Focus Protection (#9)
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.NotificationsOff, contentDescription = null, tint = StarkGold, modifier = Modifier.size(18.dp))
                    Text("ATTENTION & DEEP FOCUS SHIELD", style = MaterialTheme.typography.titleSmall, color = StarkGold, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "Active Profile: ${state.attentionFocus.profile.label} • Deferred Non-VIP Alerts: ${state.attentionFocus.suppressedCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmeraldOnline
                )
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FocusModeProfile.entries.forEach { profile ->
                        FilterChip(
                            selected = state.attentionFocus.profile == profile,
                            onClick = { actions.onSetFocusProfile(profile, 45) },
                            label = { Text(profile.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("focus_profile_${profile.name.lowercase()}")
                        )
                    }
                }
                OutlinedButton(
                    onClick = actions.onDrainFocusDigest,
                    border = BorderStroke(1.dp, ArcCyan),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("drain_focus_digest_btn")
                ) {
                    Text("Review & Clear Post-Focus Digest (${state.attentionFocus.suppressedCount})", color = ArcCyan)
                }
            }
        }

        // 2. Phishing & Malicious URL Inspector (#18)
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = AlertCrimson, modifier = Modifier.size(18.dp))
                    Text("PHISHING & LINK SAFETY GUARD", style = MaterialTheme.typography.titleSmall, color = AlertCrimson, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(
                    value = urlToCheck,
                    onValueChange = { urlToCheck = it },
                    label = { Text("Paste Suspicious Link or Domain to Audit") },
                    singleLine = true,
                    colors = hudTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("phishing_url_input")
                )
                Button(
                    onClick = { actions.onScanUrlSafety(urlToCheck) },
                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("phishing_scan_btn")
                ) {
                    Text("Inspect URL Safety", fontWeight = FontWeight.Bold)
                }
                val safety = state.urlSafetyResult
                if (safety != null) {
                    val col = when (safety.riskLevel) {
                        "HIGH" -> AlertCrimson
                        "MEDIUM" -> StarkGold
                        else -> EmeraldOnline
                    }
                    Surface(color = HudSurface, border = BorderStroke(1.dp, col), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Risk: ${safety.riskLevel} — ${safety.url}", style = MaterialTheme.typography.labelMedium, color = col, fontWeight = FontWeight.Bold)
                            if (safety.reasons.isNotEmpty()) {
                                Text(safety.reasons.joinToString("\n• ", prefix = "• "), style = MaterialTheme.typography.bodySmall, color = Color.White)
                            }
                            Text(safety.recommendation, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                }
            }
        }

        // 3. Self-Healing & Auto-Rollback Engine (#7)
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Healing, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(18.dp))
                    Text("SELF-HEALING & SAFE ROLLBACK", style = MaterialTheme.typography.titleSmall, color = EmeraldOnline, fontWeight = FontWeight.Bold)
                }
                val diag = state.selfHealingDiagnostic
                if (diag != null) {
                    Text("System Health: ${diag.healthScorePercent}% • Issues: ${diag.detectedIssues.size}", style = MaterialTheme.typography.labelMedium, color = ArcCyan, fontWeight = FontWeight.Bold)
                    if (diag.detectedIssues.isNotEmpty()) {
                        Text(diag.detectedIssues.joinToString("\n• ", prefix = "• "), style = MaterialTheme.typography.bodySmall, color = StarkGold)
                    }
                    Text("Last Repair: ${diag.lastHealSummary}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = actions.onRunSelfHealScan,
                        border = BorderStroke(1.dp, ArcCyan),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("self_heal_scan_btn")
                    ) {
                        Text("Diagnose", color = ArcCyan, style = MaterialTheme.typography.labelSmall)
                    }
                    Button(
                        onClick = actions.onRunSelfHealRepair,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline, contentColor = ObsidianBlack),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("self_heal_repair_btn")
                    ) {
                        Text("Snapshot & Repair", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
