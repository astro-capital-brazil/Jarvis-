package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SmartToy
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
import com.example.intelligence.BrainId
import com.example.intelligence.CapabilityPackDescriptor
import com.example.intelligence.DuplicateFileGroup
import com.example.intelligence.DynamicAgentSpec
import com.example.intelligence.DynamicAgentStatus
import com.example.intelligence.EmergencyCountdownState
import com.example.intelligence.EvolutionProposal
import com.example.intelligence.ExecutionOperatingMode
import com.example.intelligence.FileOrganizationProposal
import com.example.intelligence.FinancialPnLSummary
import com.example.intelligence.IndexedFileRecord
import com.example.intelligence.KnowledgeEntry
import com.example.intelligence.QueuedOfflineOperation
import com.example.intelligence.ResourceSnapshot
import com.example.intelligence.SecurityThreatFinding
import com.example.intelligence.StorageHealthSummary
import com.example.intelligence.WorkflowDefinition
import com.example.intelligence.WorkflowTriggerType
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
import java.util.Locale

data class CommandCentreUiState(
    val operatingMode: ExecutionOperatingMode = ExecutionOperatingMode.ACTIVE_FOREGROUND,
    val isBackgroundServiceActive: Boolean = false,
    val resourceSnapshot: ResourceSnapshot? = null,
    val indexedFiles: List<IndexedFileRecord> = emptyList(),
    val duplicateGroups: List<DuplicateFileGroup> = emptyList(),
    val fileProposals: List<FileOrganizationProposal> = emptyList(),
    val storageHealth: StorageHealthSummary? = null,
    val workflows: List<WorkflowDefinition> = emptyList(),
    val offlineQueue: List<QueuedOfflineOperation> = emptyList(),
    val dynamicAgents: List<DynamicAgentSpec> = emptyList(),
    val capabilities: List<CapabilityPackDescriptor> = emptyList(),
    val evolutionProposals: List<EvolutionProposal> = emptyList(),
    val securityFindings: List<SecurityThreatFinding> = emptyList(),
    val knowledgeEntries: List<KnowledgeEntry> = emptyList(),
    val financePnl: FinancialPnLSummary? = null,
    val sosCountdown: EmergencyCountdownState = EmergencyCountdownState()
)

data class CommandCentreActions(
    val onRefreshCommandCentre: () -> Unit = {},
    val onSetOperatingMode: (ExecutionOperatingMode) -> Unit = {},
    val onCreateWorkflow: (String, WorkflowTriggerType, Int, String) -> Unit = { _, _, _, _ -> },
    val onToggleWorkflow: (String, Boolean) -> Unit = { _, _ -> },
    val onRunWorkflowNow: (String) -> Unit = {},
    val onCancelWorkflow: (String) -> Unit = {},
    val onFlushOfflineQueue: () -> Unit = {},
    val onCreateDynamicAgent: (String, String, String, BrainId) -> Unit = { _, _, _, _ -> },
    val onRetireDynamicAgent: (String) -> Unit = {},
    val onApproveFileProposal: (FileOrganizationProposal) -> Unit = {},
    val onToggleCapability: (String, Boolean) -> Unit = { _, _ -> },
    val onProposeEvolution: (String, String) -> Unit = { _, _ -> },
    val onApproveEvolution: (String) -> Unit = {},
    val onRollbackEvolution: (String) -> Unit = {},
    val onAddKnowledgeEntry: (String, String, String) -> Unit = { _, _, _ -> },
    val onExportFinanceReport: () -> Unit = {},
    val onRunSecurityAppAudit: () -> Unit = {}
)

/**
 * System 28: Unified Command Centre UI inside Dashboard.
 * Provides live observability and safe pause/resume/cancel/approval controls across:
 * Operating Modes, Resources & API Costs, Workflows & Offline Queue, AI Factory Agents,
 * Files & Duplicates, Finance P&L, Knowledge Vault, Security Findings, and Evolution Proposals.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommandCentreSection(
    state: CommandCentreUiState,
    actions: CommandCentreActions
) {
    var wfName by remember { mutableStateOf("") }
    var wfAction by remember { mutableStateOf("") }
    var agentName by remember { mutableStateOf("") }
    var agentRole by remember { mutableStateOf("") }
    var agentInstr by remember { mutableStateOf("") }
    var knowledgeDomain by remember { mutableStateOf("") }
    var knowledgeClaim by remember { mutableStateOf("") }

    // 1. Execution Mode & Live System Telemetry (Systems 20, 28, 30)
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Memory, contentDescription = "Command centre", tint = ArcCyan)
                    Text(
                        "JARVIS COMMAND CENTRE",
                        style = MaterialTheme.typography.titleSmall,
                        color = ArcCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = actions.onRefreshCommandCentre,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("refresh_command_centre_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh telemetry", tint = ArcCyan)
                }
            }

            Text(
                "Background Continuity: ${if (state.isBackgroundServiceActive) "Foreground Service + WorkManager Active" else "WorkManager Watchdog Armed (UI-Independent)"}",
                style = MaterialTheme.typography.labelSmall,
                color = if (state.isBackgroundServiceActive) EmeraldOnline else StarkGold
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ExecutionOperatingMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.operatingMode == mode,
                        onClick = { actions.onSetOperatingMode(mode) },
                        label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("mode_chip_${mode.name.lowercase()}")
                    )
                }
            }

            state.resourceSnapshot?.let { res ->
                Text(
                    "RAM: ${res.usedRamMb}/${res.totalRamMb} MB • Free Disk: ${res.freeStorageMb} MB • Battery: ${res.batteryPercent}%${if (res.isCharging) " ⚡" else ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
                Text(
                    "AI Meter: ${res.totalAiCalls} call(s) • ~${res.estimatedTokensTotal} tokens • Est. Cost $${String.format(Locale.US, "%.4f", res.estimatedCostUsd)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = StarkGold
                )
                Text(
                    "Routing: ${res.recommendedTier} — ${res.recommendationReason}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
    }

    // 2. Workflows & Offline Sync Queue (Systems 25 & 26)
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.CloudSync, contentDescription = "Workflows and offline queue", tint = EmeraldOnline)
                    Text(
                        "WORKFLOWS (${state.workflows.size}) & OFFLINE QUEUE (${state.offlineQueue.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldOnline,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (state.offlineQueue.isNotEmpty()) {
                    OutlinedButton(
                        onClick = actions.onFlushOfflineQueue,
                        border = BorderStroke(1.dp, ArcCyan),
                        modifier = Modifier.testTag("flush_offline_queue_button")
                    ) {
                        Text("Sync Now", color = ArcCyan, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = wfName,
                    onValueChange = { wfName = it },
                    label = { Text("Workflow Name") },
                    singleLine = true,
                    colors = hudTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = wfAction,
                    onValueChange = { wfAction = it },
                    label = { Text("Action (e.g. Health Check)") },
                    singleLine = true,
                    colors = hudTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
            }
            Button(
                onClick = {
                    if (wfName.isNotBlank() && wfAction.isNotBlank()) {
                        actions.onCreateWorkflow(wfName.trim(), WorkflowTriggerType.SCHEDULED_INTERVAL, 60, wfAction.trim())
                        wfName = ""
                        wfAction = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                modifier = Modifier.fillMaxWidth().testTag("create_workflow_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text(" Schedule Persistent Background Workflow", fontWeight = FontWeight.Bold)
            }

            state.workflows.take(4).forEach { wf ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = HudSurface),
                    border = BorderStroke(1.dp, HudSurfaceBorder),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(wf.name, style = MaterialTheme.typography.bodySmall, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("${wf.triggerType.label} • ${wf.lastStatus}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        Row {
                            IconButton(
                                onClick = { actions.onRunWorkflowNow(wf.id) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Run workflow", tint = EmeraldOnline)
                            }
                            IconButton(
                                onClick = { actions.onToggleWorkflow(wf.id, !wf.enabled) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    if (wf.enabled) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = "Pause or resume workflow",
                                    tint = StarkGold
                                )
                            }
                            IconButton(
                                onClick = { actions.onCancelWorkflow(wf.id) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Cancel workflow", tint = AlertCrimson)
                            }
                        }
                    }
                }
            }
        }
    }

    // 3. AI Factory: Dynamic Agents (System 22)
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.SmartToy, contentDescription = "Dynamic AI Factory", tint = StarkGold)
                Text(
                    "DYNAMIC AI FACTORY (${state.dynamicAgents.count { it.status == DynamicAgentStatus.ACTIVE }} Active)",
                    style = MaterialTheme.typography.labelMedium,
                    color = StarkGold,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = agentName,
                    onValueChange = { agentName = it },
                    label = { Text("Agent Name") },
                    singleLine = true,
                    colors = hudTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = agentRole,
                    onValueChange = { agentRole = it },
                    label = { Text("Role") },
                    singleLine = true,
                    colors = hudTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = agentInstr,
                onValueChange = { agentInstr = it },
                label = { Text("Instructions & Guardrails") },
                singleLine = true,
                colors = hudTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = {
                    if (agentName.isNotBlank() && agentInstr.isNotBlank()) {
                        actions.onCreateDynamicAgent(agentName.trim(), agentRole.ifBlank { "Analyst" }, agentInstr.trim(), BrainId.GROQ)
                        agentName = ""
                        agentRole = ""
                        agentInstr = ""
                    }
                },
                border = BorderStroke(1.dp, StarkGold),
                modifier = Modifier.fillMaxWidth().testTag("create_dynamic_agent_button")
            ) {
                Text("Create & Self-Test Agent", color = StarkGold, fontWeight = FontWeight.Bold)
            }
            state.dynamicAgents.take(4).forEach { agent ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "• ${agent.name} (${agent.role}) [${agent.status.name}]",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (agent.status == DynamicAgentStatus.ACTIVE) Color.White else TextMuted,
                        modifier = Modifier.weight(1f)
                    )
                    if (agent.status != DynamicAgentStatus.RETIRED) {
                        OutlinedButton(onClick = { actions.onRetireDynamicAgent(agent.id) }) {
                            Text("Retire", style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                        }
                    }
                }
            }
        }
    }

    // 4. Downloads, Files & Duplicates (System 12) + Knowledge Vault (Systems 15/27)
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.FolderOpen, contentDescription = "Files and knowledge", tint = ArcCyan)
                Text(
                    "FILES (${state.indexedFiles.size}) • DUPLICATES (${state.duplicateGroups.size}) • KNOWLEDGE (${state.knowledgeEntries.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = ArcCyan,
                    fontWeight = FontWeight.Bold
                )
            }
            state.fileProposals.take(3).forEach { prop ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${prop.actionType}: ${prop.targetFile.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { actions.onApproveFileProposal(prop) },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline, contentColor = ObsidianBlack),
                        modifier = Modifier.testTag("approve_file_proposal_button")
                    ) {
                        Text("Approve", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = knowledgeDomain,
                    onValueChange = { knowledgeDomain = it },
                    label = { Text("Any Subject/Project") },
                    singleLine = true,
                    colors = hudTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = knowledgeClaim,
                    onValueChange = { knowledgeClaim = it },
                    label = { Text("Note or Verified Claim") },
                    singleLine = true,
                    colors = hudTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedButton(
                onClick = {
                    if (knowledgeDomain.isNotBlank() && knowledgeClaim.isNotBlank()) {
                        actions.onAddKnowledgeEntry(knowledgeDomain.trim(), "User Note", knowledgeClaim.trim())
                        knowledgeClaim = ""
                    }
                },
                border = BorderStroke(1.dp, ArcCyan),
                modifier = Modifier.fillMaxWidth().testTag("save_knowledge_entry_button")
            ) {
                Text("Save to Knowledge Vault", color = ArcCyan)
            }
        }
    }

    // 5. Security Audit, Finance P&L Export, Capabilities & Evolution (Systems 17, 18, 23, 29)
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Security, contentDescription = "Security and capabilities", tint = EmeraldOnline)
                Text(
                    "FINANCE P&L, SECURITY (${state.securityFindings.size}) & CAPABILITY MODULES",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldOnline,
                    fontWeight = FontWeight.Bold
                )
            }
            state.financePnl?.let { pnl ->
                Text(
                    "Income ₦${pnl.totalIncome.toInt()} | Spent ₦${pnl.totalExpenses.toInt()} | Net ₦${pnl.netCashflow.toInt()} | Biz Profit ₦${pnl.businessNetProfit.toInt()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = actions.onExportFinanceReport,
                    border = BorderStroke(1.dp, EmeraldOnline),
                    modifier = Modifier.weight(1f).testTag("export_finance_pnl_button")
                ) {
                    Text("Export Finance CSV", color = EmeraldOnline, style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = actions.onRunSecurityAppAudit,
                    border = BorderStroke(1.dp, StarkGold),
                    modifier = Modifier.weight(1f).testTag("run_security_app_audit_button")
                ) {
                    Text("Run App Sec Audit", color = StarkGold, style = MaterialTheme.typography.labelSmall)
                }
            }

            state.capabilities.take(5).forEach { cap ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${cap.name} (${cap.systemRange})", style = MaterialTheme.typography.bodySmall, color = Color.White)
                        Text("Score ${cap.compositeScore}/100 • Cost: ${cap.estimatedCostTier}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    Switch(
                        checked = cap.enabled,
                        onCheckedChange = { actions.onToggleCapability(cap.id, it) }
                    )
                }
            }

            if (state.evolutionProposals.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = "Evolution", tint = StarkGold)
                    Text("SELF-EVOLUTION PROPOSALS", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                }
                state.evolutionProposals.take(3).forEach { prop ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${prop.title} [${prop.status}]",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        if (prop.status == "PROPOSED") {
                            Button(onClick = { actions.onApproveEvolution(prop.id) }) {
                                Text("Approve", style = MaterialTheme.typography.labelSmall)
                            }
                        } else if (prop.status == "APPROVED_VERIFIED") {
                            OutlinedButton(onClick = { actions.onRollbackEvolution(prop.id) }) {
                                Text("Rollback", style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                            }
                        }
                    }
                }
            }
        }
    }
}
