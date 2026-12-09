package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.intelligence.AuthorizedLabScope
import com.example.intelligence.CyberSecurityReportSummary
import com.example.intelligence.DeviceHardwareSoftwareReport
import com.example.intelligence.DiagnosticCompanionState
import com.example.intelligence.EthicalLabTestResult
import com.example.intelligence.GlobalHistoryEvent
import com.example.intelligence.HistoryDomain
import com.example.intelligence.MalwareAnalysisReport
import com.example.intelligence.NetworkReconState
import com.example.intelligence.VulnerabilityFinding
import com.example.intelligence.VulnerabilitySeverity
import com.example.intelligence.WirelessScanState
import com.example.model.DeviceControlsState
import com.example.model.SystemConsciousnessState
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

private enum class AccessibilityCyberTab(val label: String) {
    WIRELESS("Wireless Scan"),
    DEVICE_RECON("Device & Recon"),
    VULN_ETHICAL("Vuln & Ethical Lab"),
    MALWARE("Malware Research"),
    COMPANION("Diagnostic Companion"),
    CONTROLS_REPORTS("Controls & Reports"),
    HISTORY("Scan History")
}

@Composable
fun AccessibilityFullScreen(
    viewModel: JarvisViewModel,
    wirelessState: WirelessScanState,
    deviceReport: DeviceHardwareSoftwareReport,
    reconState: NetworkReconState,
    vulnerabilities: List<VulnerabilityFinding>,
    ethicalLabResults: List<EthicalLabTestResult>,
    malwareReports: List<MalwareAnalysisReport>,
    companionState: DiagnosticCompanionState,
    cyberReports: List<CyberSecurityReportSummary>,
    deviceControls: DeviceControlsState,
    systemConsciousness: SystemConsciousnessState,
    autopilotLogs: List<String>,
    isAlwaysListening: Boolean,
    globalHistory: List<GlobalHistoryEvent>,
    onRequestBatteryOpt: () -> Unit,
    onRequestOverlayPerm: () -> Unit,
    onBack: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var menuOpen by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(AccessibilityCyberTab.WIRELESS) }

    var reconScopeInput by remember { mutableStateOf("192.168.1.1") }
    var explicitPublicAuth by remember { mutableStateOf(false) }

    var labTargetInput by remember { mutableStateOf("http://127.0.0.1:8765") }
    var labAuthRefInput by remember { mutableStateOf("LAB-AUTH-001") }
    var labScopeChecked by remember { mutableStateOf(false) }

    var companionUrlInput by remember { mutableStateOf("http://192.168.1.10:8765") }

    val malwareFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.analyzeMalwareSampleUri(uri)
        }
    }

    val menuSections = remember(activeTab) {
        listOf(
            GptMenuSection(
                heading = "CYBER LAB & ACCESSIBILITY",
                items = listOf(
                    GptMenuActionItem(
                        label = "Wireless Intelligence",
                        icon = Icons.Filled.Wifi,
                        testTag = "a11y_tab_wireless",
                        selected = activeTab == AccessibilityCyberTab.WIRELESS,
                        onClick = { activeTab = AccessibilityCyberTab.WIRELESS }
                    ),
                    GptMenuActionItem(
                        label = "Device & Recon",
                        icon = Icons.Filled.Lan,
                        testTag = "a11y_tab_device_recon",
                        selected = activeTab == AccessibilityCyberTab.DEVICE_RECON,
                        onClick = { activeTab = AccessibilityCyberTab.DEVICE_RECON }
                    ),
                    GptMenuActionItem(
                        label = "Vuln & Ethical Lab",
                        icon = Icons.Filled.Security,
                        testTag = "a11y_tab_vuln_ethical",
                        selected = activeTab == AccessibilityCyberTab.VULN_ETHICAL,
                        onClick = { activeTab = AccessibilityCyberTab.VULN_ETHICAL }
                    ),
                    GptMenuActionItem(
                        label = "Malware Forensics",
                        icon = Icons.Filled.BugReport,
                        testTag = "a11y_tab_malware",
                        selected = activeTab == AccessibilityCyberTab.MALWARE,
                        onClick = { activeTab = AccessibilityCyberTab.MALWARE }
                    ),
                    GptMenuActionItem(
                        label = "Diagnostic Companion",
                        icon = Icons.Filled.Computer,
                        testTag = "a11y_tab_companion",
                        selected = activeTab == AccessibilityCyberTab.COMPANION,
                        onClick = { activeTab = AccessibilityCyberTab.COMPANION }
                    ),
                    GptMenuActionItem(
                        label = "Controls & Reports",
                        icon = Icons.Filled.Radar,
                        testTag = "a11y_tab_controls_reports",
                        selected = activeTab == AccessibilityCyberTab.CONTROLS_REPORTS,
                        onClick = { activeTab = AccessibilityCyberTab.CONTROLS_REPORTS }
                    ),
                    GptMenuActionItem(
                        label = "Scan History",
                        icon = Icons.Filled.History,
                        testTag = "a11y_tab_history",
                        selected = activeTab == AccessibilityCyberTab.HISTORY,
                        onClick = { activeTab = AccessibilityCyberTab.HISTORY }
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
            .testTag("accessibility_fullscreen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GptWorkspaceTopBar(
                title = "Accessibility & Cyber Lab",
                subtitle = activeTab.label,
                accentColor = ArcCyan,
                menuButtonTestTag = "accessibility_gpt_menu_btn",
                rightBadgeText = "Scope-Locked",
                onOpenMenu = { menuOpen = true }
            )

            when (activeTab) {
                AccessibilityCyberTab.WIRELESS -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            CyberCard(title = "Wireless Intelligence (Explicit On-Demand Only)") {
                                Text(
                                    "Zero background scanning. Scans run strictly when you tap Start Scan or Rescan.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { viewModel.startWirelessWifiScan() },
                                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black),
                                        modifier = Modifier.testTag("cyber_wifi_start_btn")
                                    ) {
                                        Icon(Icons.Filled.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Start Wi-Fi Scan")
                                    }
                                    Button(
                                        onClick = { viewModel.startWirelessBluetoothScan() },
                                        modifier = Modifier.testTag("cyber_bt_start_btn")
                                    ) {
                                        Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Start BT Scan")
                                    }
                                    OutlinedButton(onClick = { viewModel.rescanWirelessAll() }, modifier = Modifier.testTag("cyber_wireless_rescan_btn")) {
                                        Text("Rescan")
                                    }
                                    OutlinedButton(onClick = { viewModel.stopWirelessScans() }, modifier = Modifier.testTag("cyber_wireless_stop_btn")) {
                                        Text("Stop")
                                    }
                                    OutlinedButton(onClick = { viewModel.clearWirelessResults() }, modifier = Modifier.testTag("cyber_wireless_clear_btn")) {
                                        Text("Clear", color = AlertCrimson)
                                    }
                                }
                                Text("Wi-Fi: ${wirelessState.wifiStatusNote}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                Text("BT: ${wirelessState.bluetoothStatusNote}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }

                        if (wirelessState.wifiNetworks.isNotEmpty()) {
                            item {
                                Text("Discovered Wi-Fi Networks (${wirelessState.wifiNetworks.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextPrimary)
                            }
                            wirelessState.wifiNetworks.forEach { ap ->
                                item {
                                    Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(ap.ssid, fontWeight = FontWeight.Bold, color = TextPrimary)
                                                Text("${ap.rssiDbm} dBm", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                                            }
                                            Text("BSSID: ${ap.bssid} • Vendor: ${ap.vendor}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                            Text("${ap.channelLabel} • Security: ${ap.securityRating}", style = MaterialTheme.typography.labelSmall, color = if (ap.securityRating.contains("WEP") || ap.securityRating.contains("Open")) AlertCrimson else EmeraldOnline)
                                        }
                                    }
                                }
                            }
                        }

                        if (wirelessState.bluetoothDevices.isNotEmpty()) {
                            item {
                                Text("Bluetooth Devices (${wirelessState.bluetoothDevices.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextPrimary)
                            }
                            wirelessState.bluetoothDevices.forEach { bt ->
                                item {
                                    Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(bt.name, fontWeight = FontWeight.Bold, color = TextPrimary)
                                                Text(bt.bondState, style = MaterialTheme.typography.labelSmall, color = StarkGold)
                                            }
                                            Text("MAC: ${bt.address} • Vendor: ${bt.vendor}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                            if (bt.serviceUuids.isNotEmpty()) {
                                                Text("UUIDs: ${bt.serviceUuids.joinToString()}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(24.dp)) }
                    }
                }

                AccessibilityCyberTab.DEVICE_RECON -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            CyberCard(title = "Device Identification & Hardware Analyzer") {
                                Text("Device: ${deviceReport.manufacturer} ${deviceReport.model} (${deviceReport.hardwareBoard})", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                Text("Android ${deviceReport.androidVersion} (API ${deviceReport.sdkInt}) • Security Patch: ${deviceReport.securityPatch}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                Text("CPU Cores: ${deviceReport.cpuCores} • ABIs: ${deviceReport.abis}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                Text("RAM Avail: ${deviceReport.availRamMb}/${deviceReport.totalRamMb} MB • Free Storage: ${deviceReport.freeStorageMb} MB", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                                Text("Battery: ${deviceReport.batteryPercent}% (${deviceReport.chargingStatus}, ${deviceReport.batteryTempC}°C) • Transports: ${deviceReport.activeTransports.joinToString()}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text("Gateway: ${deviceReport.gatewayIp.ifBlank { "None" }} • DNS: ${deviceReport.dnsServers.joinToString().ifBlank { "Default" }}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                Button(onClick = { viewModel.refreshCyberDeviceAnalysis() }) { Text("Refresh Local Inspection") }
                            }
                        }
                        item {
                            CyberCard(title = "Bluetooth Device Connectivity Controls") {
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { viewModel.startWirelessBluetoothScan() }) { Text("Scan Paired BT") }
                                    OutlinedButton(onClick = { viewModel.runBluetoothDiagnostics() }) { Text("BT Diagnostics") }
                                    OutlinedButton(onClick = { viewModel.toggleBluetoothAndScan(false) }) { Text("Toggle BT Radio") }
                                }
                                if (deviceControls.bluetoothDiagnostics.isNotBlank()) {
                                    Text(deviceControls.bluetoothDiagnostics, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                            }
                        }
                        item {
                            CyberCard(title = "Scope-Locked Network Reconnaissance (LAN / Authorized Lab)") {
                                OutlinedTextField(
                                    value = reconScopeInput,
                                    onValueChange = { reconScopeInput = it },
                                    label = { Text("Authorized IP or LAN /24 (e.g. 192.168.1.1 or 127.0.0.1)") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cyber_recon_input")
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = explicitPublicAuth, onCheckedChange = { explicitPublicAuth = it })
                                    Text("Confirm explicit written authorization if targeting non-LAN host", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                                if (reconState.isRunning) {
                                    LinearProgressIndicator(progress = { reconState.progressFraction }, modifier = Modifier.fillMaxWidth())
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { viewModel.startAuthorizedNetworkRecon(reconScopeInput, explicitPublicAuth) },
                                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black),
                                        modifier = Modifier.testTag("cyber_recon_start_btn")
                                    ) {
                                        Icon(Icons.Filled.Lan, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Start Recon")
                                    }
                                    OutlinedButton(onClick = { viewModel.stopNetworkRecon() }) { Text("Stop") }
                                }
                                Text(reconState.statusText, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                reconState.lastError?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = AlertCrimson)
                                }
                            }
                        }
                        reconState.hosts.forEach { host ->
                            item {
                                Surface(color = HudSurface, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("${host.ipAddress} (${host.hostname})", fontWeight = FontWeight.Bold, color = TextPrimary)
                                        Text("Source: ${host.interfaceOrSource} • Reachable: ${host.reachable}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                        Text(
                                            text = if (host.openPorts.isEmpty()) "No tested TCP ports open." else "Open Ports: ${host.openPorts.joinToString { "${it.port}/${it.serviceName}" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (host.openPorts.isEmpty()) TextSecondary else StarkGold
                                        )
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(24.dp)) }
                    }
                }

                AccessibilityCyberTab.VULN_ETHICAL -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            CyberCard(title = "Vulnerability Assessment (Confirmed vs Potential)") {
                                Button(
                                    onClick = { viewModel.runCyberVulnerabilityAssessment() },
                                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black),
                                    modifier = Modifier.testTag("cyber_run_vuln_btn")
                                ) {
                                    Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Run Assessment")
                                }
                            }
                        }
                        vulnerabilities.forEach { v ->
                            item(key = v.id) {
                                val sevColor = when (v.severity) {
                                    VulnerabilitySeverity.CRITICAL, VulnerabilitySeverity.HIGH -> AlertCrimson
                                    VulnerabilitySeverity.MEDIUM -> Color(0xFFF59E0B)
                                    else -> EmeraldOnline
                                }
                                Surface(color = HudSurface, border = BorderStroke(1.dp, sevColor.copy(alpha = 0.6f)), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(v.title, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1f))
                                            Text("${v.certainty.name} • ${v.severity.name}", style = MaterialTheme.typography.labelSmall, color = sevColor, fontWeight = FontWeight.Bold)
                                        }
                                        Text("Component: ${v.affectedComponent}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                        Text("Evidence: ${v.evidence}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                        Text("Remediation: ${v.remediation}", style = MaterialTheme.typography.bodySmall, color = ArcCyan)
                                        if (!v.verified) {
                                            OutlinedButton(onClick = { viewModel.markCyberVulnerabilityVerified(v.id) }) { Text("Mark Verified") }
                                        } else {
                                            Text("Verified Remediation Checked", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            CyberCard(title = "Authorized Ethical Hacking Lab (Scope-Locked & Non-Destructive)") {
                                Text(
                                    "Performs safe TLS/header/access-control boundary checks ONLY on explicitly confirmed authorized targets.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                                OutlinedTextField(value = labTargetInput, onValueChange = { labTargetInput = it }, label = { Text("Authorized Lab URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = labAuthRefInput, onValueChange = { labAuthRefInput = it }, label = { Text("Authorization Reference / Scope Ticket") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = labScopeChecked, onCheckedChange = { labScopeChecked = it })
                                    Text("Confirm written scope authorization for safe verification", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                                Button(onClick = {
                                    viewModel.runEthicalHackingLabCheck(
                                        AuthorizedLabScope(
                                            targetUrlOrHost = labTargetInput,
                                            authorizationRef = labAuthRefInput,
                                            scopeConfirmed = labScopeChecked
                                        )
                                    )
                                }) { Text("Run Authorized Lab Checks") }
                            }
                        }
                        ethicalLabResults.forEach { res ->
                            item(key = res.id) {
                                Surface(color = HudSurfaceElevated, border = BorderStroke(1.dp, HudSurfaceBorder), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text("${res.checkName} -> ${res.status}", fontWeight = FontWeight.Bold, color = StarkGold)
                                        Text("Target: ${res.target} (${res.authorizationRef})", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                        Text(res.evidence, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                        Text("Fix: ${res.remediation}", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(24.dp)) }
                    }
                }

                AccessibilityCyberTab.MALWARE -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            CyberCard(title = "Malware & Trojan Static Forensics Lab") {
                                Text(
                                    "Inspects files statically via Android Document Picker: SHA-256, MD5, Shannon entropy, magic bytes, IoCs, APK/ZIP entries, and harmless behavioral stage simulation.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { malwareFilePicker.launch(arrayOf("*/*")) },
                                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black),
                                        modifier = Modifier.testTag("malware_pick_file_btn")
                                    ) {
                                        Icon(Icons.Filled.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Select File / APK to Inspect")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val sample = "READ_SMS RECEIVE_SMS http://198.51.100.42/c2 DexClassLoader".toByteArray()
                                            viewModel.analyzeMalwareSampleBytes("invoice_2026.pdf.apk", sample)
                                        },
                                        modifier = Modifier.testTag("malware_sample_trojan_btn")
                                    ) { Text("Analyze Safe Demo Artifact") }
                                }
                            }
                        }
                        malwareReports.forEach { rep ->
                            item(key = rep.id) {
                                Surface(color = HudSurface, border = BorderStroke(1.dp, if (rep.threatScore >= 50) AlertCrimson else EmeraldOnline), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(rep.fileName, fontWeight = FontWeight.Bold, color = TextPrimary)
                                            Text("${rep.classification.label} (${rep.threatScore}/100)", style = MaterialTheme.typography.labelSmall, color = if (rep.threatScore >= 50) AlertCrimson else EmeraldOnline, fontWeight = FontWeight.Bold)
                                        }
                                        Text("Format: ${rep.detectedFormat} • Size: ${rep.fileSizeBytes} B • Entropy: ${String.format(java.util.Locale.US, "%.2f", rep.shannonEntropy)}/8.0", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                                        Text("SHA-256: ${rep.sha256}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = TextMuted)
                                        Text(rep.defensiveSummary, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                        if (rep.extractedIocs.isNotEmpty()) {
                                            Text("Extracted IoCs: ${rep.extractedIocs.joinToString()}", style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                                        }
                                        if (rep.simulationTimeline.isNotEmpty()) {
                                            Text("Educational Attack-Chain Defense Stages:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = ArcCyan)
                                            rep.simulationTimeline.forEach { st ->
                                                Text("• $st", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(24.dp)) }
                    }
                }

                AccessibilityCyberTab.COMPANION -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            CyberCard(title = "Transparent Opt-In Diagnostic Companion Agent") {
                                Text("Status: ${companionState.connectionStatus}", color = if (companionState.isBridgeServerRunning) EmeraldOnline else TextSecondary, fontWeight = FontWeight.SemiBold)
                                Text("Encryption: ${companionState.encryptionMode}", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { viewModel.startDiagnosticCompanionBridge(8765) },
                                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black),
                                        modifier = Modifier.testTag("companion_start_btn")
                                    ) {
                                        Icon(Icons.Filled.Computer, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Start Bridge :8765")
                                    }
                                    OutlinedButton(onClick = { viewModel.toggleDiagnosticCompanionPause(!companionState.isTelemetryPaused) }) {
                                        Text(if (companionState.isTelemetryPaused) "Resume Telemetry" else "Pause Telemetry")
                                    }
                                    OutlinedButton(onClick = { viewModel.stopDiagnosticCompanionBridge() }) {
                                        Text("Stop", color = AlertCrimson)
                                    }
                                }
                                OutlinedTextField(
                                    value = companionUrlInput,
                                    onValueChange = { companionUrlInput = it },
                                    label = { Text("Authorized Remote Companion URL") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { viewModel.pollRemoteCompanionAgent(companionUrlInput, "Workstation Agent") }) {
                                        Text("Sync Authorized Agent")
                                    }
                                    OutlinedButton(onClick = {
                                        clipboard.setText(AnnotatedString(viewModel.cyberCoordinator.diagnosticCompanion.buildTransparentCompanionScript()))
                                    }) {
                                        Text("Copy Python Agent Script")
                                    }
                                }
                                if (companionState.latestTelemetrySummary.isNotBlank()) {
                                    Surface(color = HudSurfaceElevated, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                        Text(companionState.latestTelemetrySummary, style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = ArcCyan, modifier = Modifier.padding(10.dp))
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(24.dp)) }
                    }
                }

                AccessibilityCyberTab.CONTROLS_REPORTS -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            CyberCard(title = "Generate & Export Cybersecurity Reports") {
                                Button(
                                    onClick = { viewModel.generateCyberSecurityReport() },
                                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = Color.Black),
                                    modifier = Modifier.testTag("cyber_generate_report_btn")
                                ) {
                                    Text("Compile Security Report")
                                }
                                cyberReports.firstOrNull()?.let { latest ->
                                    Surface(color = HudSurfaceElevated, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(latest.markdownBody.take(900), style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = TextPrimary)
                                            OutlinedButton(onClick = { clipboard.setText(AnnotatedString(latest.markdownBody)) }) {
                                                Text("Copy Full Report Markdown")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            CyberCard(title = "Android Accessibility Assist & System Quick Controls") {
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { viewModel.triggerSystemNavigation("back") }) { Text("Back") }
                                    Button(onClick = { viewModel.triggerSystemNavigation("home") }) { Text("Home") }
                                    Button(onClick = { viewModel.triggerSystemNavigation("recents") }) { Text("Recents") }
                                    OutlinedButton(onClick = onRequestOverlayPerm) { Text("Overlay Perm") }
                                    OutlinedButton(onClick = onRequestBatteryOpt) { Text("Battery Bypass") }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(24.dp)) }
                    }
                }

                AccessibilityCyberTab.HISTORY -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            GlobalHistorySection(
                                events = globalHistory,
                                domainFilter = HistoryDomain.ACCESSIBILITY,
                                historyStore = viewModel.globalHistoryStore,
                                onClearDomain = { viewModel.clearHistoryForDomain(it) }
                            )
                        }
                    }
                }
            }
        }

        GptWorkspaceMenuDrawer(
            visible = menuOpen,
            workspaceTitle = "Accessibility & Cyber Lab",
            dashboardTestTag = "accessibility_back_btn",
            sections = menuSections,
            onDashboardClick = onBack,
            onDismiss = { menuOpen = false }
        )
    }
}

@Composable
private fun CyberCard(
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
