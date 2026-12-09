package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.JarvisViewModel

private enum class SecuritySubTab(val label: String) {
    OVERVIEW("Threats & Protection"),
    PERMISSIONS("App & API Audit"),
    SELF_HEAL("System Integrity"),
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
    var menuOpen by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(SecuritySubTab.OVERVIEW) }
    var urlInput by remember { mutableStateOf("https://") }

    val menuSections = remember(activeTab) {
        listOf(
            GptMenuSection(
                heading = "ZERO-TRUST WORKSPACES",
                items = listOf(
                    GptMenuActionItem(
                        label = "Threats & Protection",
                        icon = Icons.Filled.Shield,
                        testTag = "security_tab_overview",
                        selected = activeTab == SecuritySubTab.OVERVIEW,
                        accentColor = EmeraldOnline,
                        onClick = { activeTab = SecuritySubTab.OVERVIEW }
                    ),
                    GptMenuActionItem(
                        label = "App & API Audit",
                        icon = Icons.Filled.Lock,
                        testTag = "security_tab_permissions",
                        selected = activeTab == SecuritySubTab.PERMISSIONS,
                        accentColor = EmeraldOnline,
                        onClick = { activeTab = SecuritySubTab.PERMISSIONS }
                    ),
                    GptMenuActionItem(
                        label = "System Integrity",
                        icon = Icons.Filled.HealthAndSafety,
                        testTag = "security_tab_self_heal",
                        selected = activeTab == SecuritySubTab.SELF_HEAL,
                        accentColor = EmeraldOnline,
                        onClick = { activeTab = SecuritySubTab.SELF_HEAL }
                    ),
                    GptMenuActionItem(
                        label = "Security History",
                        icon = Icons.Filled.History,
                        testTag = "security_tab_history",
                        selected = activeTab == SecuritySubTab.HISTORY,
                        accentColor = StarkGold,
                        onClick = { activeTab = SecuritySubTab.HISTORY }
                    )
                )
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .navigationBarsPadding()
            .testTag("security_fullscreen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GptWorkspaceTopBar(
                title = "Security",
                subtitle = activeTab.label,
                accentColor = EmeraldOnline,
                menuButtonTestTag = "security_gpt_menu_btn",
                rightBadgeText = "Zero-Trust Active",
                onOpenMenu = { menuOpen = true }
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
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
                                Text("• Cloud Backup: Automatic 14-day encrypted Supabase sync managed internally", style = MaterialTheme.typography.bodySmall, color = StarkGold)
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
                            SecurityCard(title = "App & API Permission Verification") {
                                Text(
                                    "Permission and API audits are monitored continuously and evaluated internally by JARVIS zero-trust guardrails.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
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

                    SecuritySubTab.SELF_HEAL -> {
                        item {
                            SecurityCard(title = "Self-Healing System Integrity & Health") {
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
                            SecurityCard(title = "Internal Diagnostics & Recovery Engine") {
                                Text(
                                    "Diagnostic logs, automated repairs, and security audits operate autonomously in background autopilot ticks. You can request a full security audit or restore snapshot at any time in chat.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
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

        GptWorkspaceMenuDrawer(
            visible = menuOpen,
            workspaceTitle = "Security",
            dashboardTestTag = "security_back_btn",
            sections = menuSections,
            onDashboardClick = onBack,
            onDismiss = { menuOpen = false }
        )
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
