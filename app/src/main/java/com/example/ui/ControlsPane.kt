package com.example.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.DeviceControlsState
import com.example.model.SystemConsciousnessState
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun ControlsPane(
    state: DeviceControlsState,
    hasWriteSecureSettings: Boolean = false,
    onBrightnessChange: (Float) -> Unit = {},
    onVolumeChange: (Int) -> Unit = {},
    onToggleFlashlight: () -> Unit = {},
    onToggleWifi: (openPanel: Boolean) -> Unit = {},
    onToggleData: () -> Unit = {},
    onToggleBluetooth: (scanNow: Boolean) -> Unit = {},
    onPairBluetooth: (String) -> Unit = {},
    onConnectBluetooth: (String) -> Unit = {},
    onDisconnectBluetooth: (String) -> Unit = {},
    onDiagnoseBluetooth: () -> Unit = {},
    onLaunchApp: (String) -> Unit = {},
    isAlwaysListening: Boolean = false,
    onToggleAlwaysListening: (Boolean) -> Unit = {},
    systemConsciousness: SystemConsciousnessState = SystemConsciousnessState(),
    siriWakeOverlayEnabled: Boolean = true,
    floatingOrbEnabled: Boolean = true,
    autopilotEnabled: Boolean = true,
    autoOffIdleDataEnabled: Boolean = true,
    autoOffUnusedRadiosEnabled: Boolean = true,
    offlineModeForced: Boolean = false,
    onToggleSiriWakeOverlay: (Boolean) -> Unit = {},
    onToggleFloatingOrb: (Boolean) -> Unit = {},
    onToggleAutopilot: (Boolean) -> Unit = {},
    autonomyLevel: com.example.intelligence.AutonomyLevel = com.example.intelligence.AutonomyLevel.LEVEL_3_APPROVED,
    onSelectAutonomyLevel: (com.example.intelligence.AutonomyLevel) -> Unit = {},
    onToggleAutoOffIdleData: (Boolean) -> Unit = {},
    onToggleAutoOffUnusedRadios: (Boolean) -> Unit = {},
    onToggleOfflineModeForced: (Boolean) -> Unit = {},
    onSystemNavigate: (String) -> Unit = {},
    onRequestBatteryOptimization: () -> Unit = {},
    onRequestOverlayPermission: () -> Unit = {},
    onOpenControlCenter: () -> Unit = {},
    onRunDiagnostics: () -> Unit = {},
    onOpenCameraVision: () -> Unit = {},
    onOpenWebPortal: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Button(
            onClick = onOpenControlCenter,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("open_control_center_button"),
            colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = ObsidianBlack),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Open Full Control Center", style = MaterialTheme.typography.titleSmall)
        }

        OutlinedButton(
            onClick = onOpenControlCenter,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("controls_pane_unlock_data_btn"),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, if (hasWriteSecureSettings) EmeraldOnline else StarkGold)
        ) {
            Text(
                text = if (hasWriteSecureSettings) "Data Control: UNLOCKED (ADB)" else "Unlock Data Control (1 ADB Command)",
                style = MaterialTheme.typography.labelSmall,
                color = if (hasWriteSecureSettings) EmeraldOnline else StarkGold
            )
        }

        Text(
            text = "INVISIBLE WAKE WORD & SIRI HUD",
            style = MaterialTheme.typography.titleSmall,
            color = StarkGold
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, if (isAlwaysListening) StarkGold.copy(alpha = 0.6f) else HudSurfaceBorder),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Always Listening (Say 'Jarvis')", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (isAlwaysListening) "Silent standby — wakes only on 'Jarvis'" else "Off — Tap switch to enable",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isAlwaysListening) EmeraldOnline else TextSecondary
                        )
                    }
                    Switch(
                        checked = isAlwaysListening,
                        onCheckedChange = onToggleAlwaysListening,
                        modifier = Modifier.testTag("always_listening_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianBlack,
                            checkedTrackColor = StarkGold
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Siri-Style Wake HUD", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (siriWakeOverlayEnabled) {
                                "Off until called — appears only when 'Jarvis' is heard"
                            } else {
                                "Off — responds by voice only"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (siriWakeOverlayEnabled) EmeraldOnline else TextSecondary
                        )
                    }
                    Switch(
                        checked = siriWakeOverlayEnabled,
                        onCheckedChange = onToggleSiriWakeOverlay,
                        modifier = Modifier.testTag("siri_wake_overlay_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianBlack,
                            checkedTrackColor = ArcCyan
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Floating JARVIS Orb (Tap to Speak)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (floatingOrbEnabled) {
                                "Tiny screen orb active — tap to wake & listen once"
                            } else {
                                "Disabled"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (floatingOrbEnabled) ArcCyan else TextSecondary
                        )
                    }
                    Switch(
                        checked = floatingOrbEnabled,
                        onCheckedChange = onToggleFloatingOrb,
                        modifier = Modifier.testTag("floating_orb_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianBlack,
                            checkedTrackColor = ArcCyan
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onRequestBatteryOptimization,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Disable Battery Opt", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = onRequestOverlayPermission,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Allow Wake HUD", style = MaterialTheme.typography.labelSmall)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onRunDiagnostics,
                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan.copy(alpha = 0.2f), contentColor = ArcCyan),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).testTag("run_diagnostics_button")
                    ) {
                        Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Diagnostic", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = onOpenCameraVision,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("CameraX", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = onOpenWebPortal,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Portal", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        Text(
            text = "AUTOPILOT & CONSCIOUSNESS",
            style = MaterialTheme.typography.titleSmall,
            color = EmeraldOnline
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, if (autopilotEnabled) EmeraldOnline.copy(alpha = 0.55f) else HudSurfaceBorder),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val modeBadge = when {
                    offlineModeForced -> "OFFLINE MODE (FORCED)"
                    systemConsciousness.isOnline -> "ONLINE • AUTO DATA READY"
                    else -> "OFFLINE READY"
                }
                Text(
                    text = "$modeBadge • App: ${systemConsciousness.activeForegroundApp}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (offlineModeForced) StarkGold else EmeraldOnline
                )
                Text(
                    text = "Screen: ${if (systemConsciousness.isDeviceLocked) "Locked" else "Active"} (${systemConsciousness.idleSeconds}s idle) • Traffic: ${
                        String.format(Locale.US, "%.1f", systemConsciousness.lastDataRateKbPerSec)
                    } KB/s",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Text(
                    text = "Autopilot: ${systemConsciousness.lastAutopilotAction}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ArcCyan
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("24/7 Background Autopilot", style = MaterialTheme.typography.titleSmall)
                        Text("Runs & cleans idle radios even when closed", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Switch(
                        checked = autopilotEnabled,
                        onCheckedChange = onToggleAutopilot,
                        modifier = Modifier.testTag("autopilot_switch"),
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = EmeraldOnline)
                    )
                }

                Text(
                    text = "Autonomy Level: ${autonomyLevel.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = StarkGold,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = autonomyLevel.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    com.example.intelligence.AutonomyLevel.entries.forEach { level ->
                        val selected = autonomyLevel == level
                        OutlinedButton(
                            onClick = { onSelectAutonomyLevel(level) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (selected) EmeraldOnline else HudSurfaceBorder
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (selected) EmeraldOnline.copy(alpha = 0.2f) else ObsidianBlack.copy(alpha = 0.35f),
                                contentColor = if (selected) EmeraldOnline else TextSecondary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("autonomy_level_chip_${level.name}")
                        ) {
                            Text(
                                text = level.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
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
                        Text("Auto-Off Idle Mobile Data", style = MaterialTheme.typography.titleSmall)
                        Text("Cuts data when locked/idle or research finishes", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Switch(
                        checked = autoOffIdleDataEnabled,
                        onCheckedChange = onToggleAutoOffIdleData,
                        modifier = Modifier.testTag("auto_off_data_switch"),
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = ArcCyan)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Off Unused BT / Wi-Fi / Torch", style = MaterialTheme.typography.titleSmall)
                        Text("Turns off disconnected radios & locked flashlight", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Switch(
                        checked = autoOffUnusedRadiosEnabled,
                        onCheckedChange = onToggleAutoOffUnusedRadios,
                        modifier = Modifier.testTag("auto_off_radios_switch"),
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = ArcCyan)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Offline Mode (Zero Data)", style = MaterialTheme.typography.titleSmall)
                        Text("Navigation, controls, calls, music, PDFs & study", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Switch(
                        checked = offlineModeForced,
                        onCheckedChange = onToggleOfflineModeForced,
                        modifier = Modifier.testTag("offline_mode_switch"),
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = StarkGold)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSystemNavigate("back") },
                        modifier = Modifier.weight(1f).testTag("nav_back_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Back", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { onSystemNavigate("home") },
                        modifier = Modifier.weight(1f).testTag("nav_home_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.Home, contentDescription = "Home", modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Home", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { onSystemNavigate("recents") },
                        modifier = Modifier.weight(1f).testTag("nav_recents_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.ViewAgenda, contentDescription = "Recents", modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Recents", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Voice-controlled hardware reference (replaces redundant manual Wi-Fi/Flashlight/sliders)
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.testTag("voice_hardware_guide_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Mic, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(18.dp))
                    Text("VOICE HARDWARE CONTROL", style = MaterialTheme.typography.titleSmall, color = ArcCyan, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "Manual toggles removed to keep HUD clean. Just say or type commands for: Flashlight, Wi-Fi, Mobile Data, Bluetooth, Brightness, Volume, Ringer/DND, Dark Mode, or Location.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { onToggleBluetooth(true) },
                        modifier = Modifier.weight(1f).testTag("pane_bt_scan_btn")
                    ) {
                        Text(if (state.bluetoothScanning) "Scanning..." else "Scan BT", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                    }
                    OutlinedButton(
                        onClick = onDiagnoseBluetooth,
                        modifier = Modifier.weight(1f).testTag("pane_bt_diag_btn")
                    ) {
                        Text("BT Diag", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                    }
                }
                if (state.bluetoothDiagnostics.isNotBlank()) {
                    Text(state.bluetoothDiagnostics, style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                }
                state.discoveredDevices.take(3).forEach { dev ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${dev.name} (${dev.bondStateLabel})", style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { onConnectBluetooth(dev.name) }) {
                            Text(if (dev.isConnected) "Connected" else "Connect", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                        }
                    }
                }
            }
        }

        // Quick App Launchers
        Text(
            text = "QUICK APP LAUNCHERS",
            style = MaterialTheme.typography.titleSmall,
            color = StarkGold,
            modifier = Modifier.padding(top = 4.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppLaunchButton(
                label = "WhatsApp",
                icon = Icons.Filled.Chat,
                onClick = { onLaunchApp("WhatsApp") },
                modifier = Modifier.weight(1f)
            )
            AppLaunchButton(
                label = "Facebook",
                icon = Icons.Filled.Public,
                onClick = { onLaunchApp("Facebook") },
                modifier = Modifier.weight(1f)
            )
            AppLaunchButton(
                label = "Camera",
                icon = Icons.Filled.CameraAlt,
                onClick = { onLaunchApp("Camera") },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun AppLaunchButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, HudSurfaceBorder),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = ArcCyan)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(18.dp))
            Text(text = label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}
