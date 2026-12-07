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
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hardware.PermissionAuditEntry
import com.example.intelligence.GlobalHistoryEvent
import com.example.intelligence.HistoryDomain
import com.example.intelligence.SecurityAuditEntry
import com.example.intelligence.SecurityThreatFinding
import com.example.intelligence.SelfHealingDiagnostic
import com.example.intelligence.UrlSafetyAssessment
import com.example.model.EmergencyProfile
import com.example.model.PortalCredential
import com.example.model.ScamAlertItem
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.JarvisViewModel

private enum class SecuritySubTab(val label: String) {
    OVERVIEW("Threats & Protection"),
    PERMISSIONS("Apps & API Audits"),
    SELF_HEAL_SOS("Self-Heal & SOS"),
    BACKUP("Backup & Recovery"),
    HISTORY("History")
}

@Composable
fun SecurityFullScreen(
    viewModel: JarvisViewModel,
    auditLog: List<SecurityAuditEntry>,
    threatFindings: List<SecurityThreatFinding>,
    scamAlerts: List<ScamAlertItem>,
    revokedPermissions: List<PermissionAuditEntry>,
    permissionAudits: List<PermissionAuditEntry>,
    urlSafetyResult: UrlSafetyAssessment?,
    selfHealingDiagnostic: SelfHealingDiagnostic?,
    emergencyProfile: EmergencyProfile,
    portalCredentials: List<PortalCredential>,
    ecosystemBackupPreview: String?,
    globalHistory: List<GlobalHistoryEvent>,
    onBack: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var activeTab by remember { mutableStateOf(SecuritySubTab.OVERVIEW) }
    var urlInput by remember { mutableStateOf("https://") }
    var restoreInput by remember { mutableStateOf("") }
    var restoreMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .navigationBarsPadding()
            .testTag("security_fullscreen")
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
                            .testTag("security_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Chat", tint = TextPrimary)
                    }
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Security", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                }
                Text("Zero-Trust Active", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline, modifier = Modifier.padding(end = 8.dp))
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SecuritySubTab.entries.forEach { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = { activeTab = tab },
                    label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldOnline.copy(alpha = 0.2f),
                        selectedLabelColor = EmeraldOnline
                    ),
                    modifier = Modifier.testTag("security_tab_${tab.name.lowercase()}")
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (activeTab) {
                SecuritySubTab.OVERVIEW -> {
                    item {
                        SecurityCard(title = "URL & Phishing Link Shield") {
                            OutlinedTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it },
                                label = { Text("Check suspicious link or portal URL") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(onClick = {
                                val r = viewModel.checkUrlPhishingSafety(urlInput)
                                viewModel.logGlobalHistory(HistoryDomain.SECURITY, "URL Safety", "Scanned $urlInput -> ${r.riskLevel}", r.recommendation)
                            }) { Text("Inspect URL Safety") }
                            urlSafetyResult?.let { res ->
                                Text("Risk: ${res.riskLevel} • ${res.recommendation}", style = MaterialTheme.typography.bodySmall, color = if (res.riskLevel == "LOW") EmeraldOnline else AlertCrimson)
                            }
                        }
                    }
                    item {
                        SecurityCard(title = "Encryption & Credential Posture") {
                            Text("• Keystore / Vault: AES256-GCM EncryptedSharedPreferences (${portalCredentials.size} stored portal login(s))", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            Text("• Companion Protocol: HMAC-SHA256 replay-protected + AES-256-GCM envelope", style = MaterialTheme.typography.bodySmall, color = EmeraldOnline)
                            Text("• AI Inference Guardrail: Prompt-injection screening & API key redaction active", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                    if (scamAlerts.isNotEmpty()) {
                        item {
                            Text("Flagged Scam / Phishing Messages (${scamAlerts.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = AlertCrimson)
                        }
                        scamAlerts.take(10).forEach { alert ->
                            item {
                                Surface(color = HudSurface, border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.6f)), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("${alert.sourceApp} • ${alert.sender}", fontWeight = FontWeight.Bold, color = TextPrimary)
                                        Text(alert.reason, style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                                        Text(alert.snippet, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        SecurityCard(title = "Recent Zero-Trust Security Audit Events (${auditLog.size})") {
                            if (auditLog.isEmpty()) {
                                Text("Zero unauthorized instructions or secret leaks detected.", style = MaterialTheme.typography.bodySmall, color = EmeraldOnline)
                            } else {
                                auditLog.take(12).forEach { e ->
                                    Text("• [${e.severity}] ${e.category}: ${e.summary}", style = MaterialTheme.typography.bodySmall, color = if (e.allowed) TextSecondary else AlertCrimson)
                                }
                            }
                        }
                    }
                }

                SecuritySubTab.PERMISSIONS -> {
                    item {
                        SecurityCard(title = "Play-Compliant App & API Permission Verification") {
                            Button(
                                onClick = {
                                    viewModel.runSecurityAppAudit()
                                    viewModel.logGlobalHistory(HistoryDomain.SECURITY, "App Audit", "Audited installed app permissions", "")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black),
                                modifier = Modifier.testTag("security_run_app_audit_btn")
                            ) { Text("Audit Installed App Permissions") }
                            if (revokedPermissions.isNotEmpty()) {
                                Surface(color = AlertCrimson.copy(alpha = 0.14f), border = BorderStroke(1.dp, AlertCrimson), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Filled.Warning, contentDescription = null, tint = AlertCrimson, modifier = Modifier.size(18.dp))
                                        Text("Revoked Permissions (${revokedPermissions.size}): ${revokedPermissions.joinToString { it.label }}", style = MaterialTheme.typography.bodySmall, color = AlertCrimson)
                                    }
                                }
                            }
                            permissionAudits.take(12).forEach { perm ->
                                Text("• ${perm.label}: ${if (perm.isGranted) "GRANTED" else "NOT GRANTED"}", style = MaterialTheme.typography.bodySmall, color = if (perm.isGranted) EmeraldOnline else TextSecondary)
                            }
                        }
                    }
                    threatFindings.forEach { f ->
                        item(key = f.id) {
                            Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("[${f.severity}] ${f.subject}", fontWeight = FontWeight.Bold, color = StarkGold)
                                    Text(f.detail, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                    Text(f.recommendedAction, style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                                }
                            }
                        }
                    }
                }

                SecuritySubTab.SELF_HEAL_SOS -> {
                    item {
                        SecurityCard(title = "Self-Healing System Integrity & Recovery") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { viewModel.runSelfHealingScan() }) {
                                    Icon(Icons.Filled.HealthAndSafety, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Integrity Scan")
                                }
                                OutlinedButton(onClick = { viewModel.runSelfHealingRepair() }) { Text("Safe Auto-Repair") }
                            }
                            selfHealingDiagnostic?.let { diag ->
                                Text("Health Score: ${diag.healthScorePercent}% • Summary: ${diag.lastHealSummary}", style = MaterialTheme.typography.bodySmall, color = EmeraldOnline)
                                diag.detectedIssues.forEach { issue ->
                                    Text("• $issue", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                            }
                        }
                    }
                    item {
                        SecurityCard(title = "Emergency Medical Profile & Cancellable SOS") {
                            Text("Blood Group: ${emergencyProfile.bloodGroup} • Genotype: ${emergencyProfile.genotype}", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            Text("Contacts: ${emergencyProfile.emergencyContacts}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Text("Notes: ${emergencyProfile.medicalNotes}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { viewModel.triggerSosAlert() },
                                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson, contentColor = Color.White)
                                ) { Text("Start Cancellable SOS") }
                                OutlinedButton(onClick = { viewModel.cancelSosAlert() }) { Text("Cancel SOS") }
                            }
                        }
                    }
                }

                SecuritySubTab.BACKUP -> {
                    item {
                        SecurityCard(title = "Backup & Ecosystem Recovery") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { viewModel.exportEcosystemBackupSnapshot() },
                                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black),
                                    modifier = Modifier.testTag("security_export_backup_btn")
                                ) {
                                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Create Backup Snapshot")
                                }
                                if (!ecosystemBackupPreview.isNullOrBlank()) {
                                    OutlinedButton(onClick = { clipboard.setText(AnnotatedString(ecosystemBackupPreview)) }) { Text("Copy JSON") }
                                }
                            }
                            if (!ecosystemBackupPreview.isNullOrBlank()) {
                                Surface(color = HudSurfaceElevated, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text(ecosystemBackupPreview, style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = ArcCyan, modifier = Modifier.padding(10.dp))
                                }
                            }
                            OutlinedTextField(
                                value = restoreInput,
                                onValueChange = { restoreInput = it },
                                label = { Text("Paste JSON backup snapshot to restore settings") },
                                minLines = 3,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(onClick = {
                                val (_, msg) = viewModel.restoreEcosystemBackupSnapshot(restoreInput)
                                restoreMessage = msg
                            }) {
                                Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Verify & Restore")
                            }
                            restoreMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = StarkGold) }
                        }
                    }
                }

                SecuritySubTab.HISTORY -> {
                    item {
                        GlobalHistorySection(
                            events = globalHistory,
                            domainFilter = HistoryDomain.SECURITY,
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
private fun SecurityCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        color = HudSurface,
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextPrimary)
            content()
        }
    }
}
