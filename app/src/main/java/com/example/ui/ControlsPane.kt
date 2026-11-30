package com.example.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.DeviceControlsState
import com.example.model.SystemConsciousnessState
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurface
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
    onBrightnessChange: (Float) -> Unit,
    onVolumeChange: (Int) -> Unit,
    onToggleFlashlight: () -> Unit,
    onToggleWifi: (openPanel: Boolean) -> Unit,
    onToggleData: () -> Unit,
    onToggleBluetooth: (scanNow: Boolean) -> Unit,
    onConnectBluetooth: (String) -> Unit,
    onLaunchApp: (String) -> Unit,
    isAlwaysListening: Boolean,
    onToggleAlwaysListening: (Boolean) -> Unit,
    systemConsciousness: SystemConsciousnessState = SystemConsciousnessState(),
    siriWakeOverlayEnabled: Boolean = true,
    autopilotEnabled: Boolean = true,
    autoOffIdleDataEnabled: Boolean = true,
    autoOffUnusedRadiosEnabled: Boolean = true,
    offlineModeForced: Boolean = false,
    onToggleSiriWakeOverlay: (Boolean) -> Unit = {},
    onToggleAutopilot: (Boolean) -> Unit = {},
    onToggleAutoOffIdleData: (Boolean) -> Unit = {},
    onToggleAutoOffUnusedRadios: (Boolean) -> Unit = {},
    onToggleOfflineModeForced: (Boolean) -> Unit = {},
    onSystemNavigate: (String) -> Unit = {},
    onRequestBatteryOptimization: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onOpenControlCenter: () -> Unit,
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

        // Background Wake Word & Ephemeral Siri HUD Card (NO persistent floating icon)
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
                            text = if (isAlwaysListening) "Invisible 24/7 background ear active" else "Off — Tap switch to enable",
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
                                "No floating icon — appears briefly only when called"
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

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "SYSTEM CONTROLS",
            style = MaterialTheme.typography.titleSmall,
            color = ArcCyan
        )

        if (!state.activeActionBanner.isNullOrBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = ArcCyan.copy(alpha = 0.14f)),
                border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = state.activeActionBanner,
                    style = MaterialTheme.typography.labelMedium,
                    color = ArcCyan,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // Brightness Slider
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, HudSurfaceBorder),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BrightnessHigh,
                            contentDescription = "Brightness",
                            tint = StarkGold
                        )
                        Text("Brightness", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "${(state.brightness * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = StarkGold
                    )
                }
                Slider(
                    value = state.brightness,
                    onValueChange = onBrightnessChange,
                    valueRange = 0.05f..1.0f,
                    modifier = Modifier.testTag("brightness_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = StarkGold,
                        activeTrackColor = StarkGold
                    )
                )
            }
        }

        // Volume Slider
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, HudSurfaceBorder),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Volume",
                            tint = ArcCyan
                        )
                        Text("Media Volume", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "${state.mediaVolumePercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = ArcCyan
                    )
                }
                Slider(
                    value = state.mediaVolumePercent.toFloat(),
                    onValueChange = { onVolumeChange(it.toInt()) },
                    valueRange = 0f..100f,
                    modifier = Modifier.testTag("volume_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = ArcCyan,
                        activeTrackColor = ArcCyan
                    )
                )
            }
        }

        // Quick Toggles: Flashlight, WiFi, Data
        ControlToggleCard(
            icon = if (state.flashlightOn) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
            title = "Flashlight",
            subtitle = if (state.flashlightOn) "Torch active" else "Off",
            checked = state.flashlightOn,
            accentColor = StarkGold,
            onCheckedChange = { onToggleFlashlight() },
            tag = "flashlight_toggle"
        )

        ControlToggleCard(
            icon = Icons.Filled.Wifi,
            title = "Wi-Fi",
            subtitle = if (state.wifiOn) "Connected • MAU-Yola-5G" else "Disconnected",
            checked = state.wifiOn,
            accentColor = ArcCyan,
            onCheckedChange = { onToggleWifi(false) },
            trailingAction = {
                IconButton(
                    onClick = { onToggleWifi(true) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Open Android Wi-Fi Panel",
                        tint = TextSecondary
                    )
                }
            },
            tag = "wifi_toggle"
        )

        ControlToggleCard(
            icon = Icons.Filled.CellTower,
            title = "Mobile Data",
            subtitle = if (state.mobileDataOn) "4G LTE Active" else "Off",
            checked = state.mobileDataOn,
            accentColor = EmeraldOnline,
            onCheckedChange = { onToggleData() },
            tag = "data_toggle"
        )

        // Bluetooth + Radar Scan
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, if (state.bluetoothOn) ArcCyan.copy(alpha = 0.55f) else HudSurfaceBorder),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (state.bluetoothScanning) Icons.Filled.BluetoothSearching else Icons.Filled.Bluetooth,
                            contentDescription = "Bluetooth",
                            tint = if (state.bluetoothOn) ArcCyan else TextSecondary
                        )
                        Column {
                            Text("Bluetooth", style = MaterialTheme.typography.titleMedium)
                            val sub = when {
                                state.bluetoothScanning -> "Scanning nearby devices..."
                                state.connectedDevice != null -> "Connected: ${state.connectedDevice}"
                                state.bluetoothOn -> "Ready to pair"
                                else -> "Off"
                            }
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                    Switch(
                        checked = state.bluetoothOn,
                        onCheckedChange = { onToggleBluetooth(false) },
                        modifier = Modifier.testTag("bluetooth_toggle"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianBlack,
                            checkedTrackColor = ArcCyan
                        )
                    )
                }

                Button(
                    onClick = { onToggleBluetooth(true) },
                    enabled = !state.bluetoothScanning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("bluetooth_scan_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ArcCyan.copy(alpha = 0.16f),
                        contentColor = ArcCyan
                    )
                ) {
                    if (state.bluetoothScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = ArcCyan,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Scanning...")
                    } else {
                        Icon(
                            imageVector = Icons.Filled.BluetoothSearching,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        Text("Turn On & Scan Devices")
                    }
                }

                AnimatedVisibility(visible = state.discoveredDevices.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Nearby Devices (Tap to connect):",
                            style = MaterialTheme.typography.labelSmall,
                            color = StarkGold
                        )
                        state.discoveredDevices.forEach { device ->
                            val isConnected = state.connectedDevice == device.name
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isConnected) EmeraldOnline.copy(alpha = 0.15f) else HudSurface)
                                    .border(
                                        1.dp,
                                        if (isConnected) EmeraldOnline else HudSurfaceBorder,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { onConnectBluetooth(device.name) }
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = device.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = "${device.type} • ${device.signalStrength}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                Text(
                                    text = if (isConnected) "CONNECTED" else "CONNECT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isConnected) EmeraldOnline else ArcCyan
                                )
                            }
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
private fun ControlToggleCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    accentColor: androidx.compose.ui.graphics.Color,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
    trailingAction: @Composable (() -> Unit)? = null
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, if (checked) accentColor.copy(alpha = 0.5f) else HudSurfaceBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (checked) accentColor else TextSecondary
                )
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                trailingAction?.invoke()
                Switch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    modifier = Modifier.testTag(tag),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBlack,
                        checkedTrackColor = accentColor
                    )
                )
            }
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
