package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.AirplanemodeActive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DataSaverOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NetworkCell
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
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
fun ControlCenterScreen(
    state: DeviceControlsState,
    hasWriteSecureSettings: Boolean = false,
    adbUnlockCommand: String = "",
    onRefreshPermissions: () -> Unit = {},
    onWifiToggle: (Boolean) -> Unit,
    onMobileDataToggle: (Boolean) -> Unit,
    onHotspotToggle: (Boolean) -> Unit,
    onAirplaneToggle: (Boolean) -> Unit,
    onDataSaverToggle: (Boolean) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onEyeProtectionToggle: (Boolean) -> Unit,
    onDarkModeToggle: (Boolean) -> Unit,
    onAutoRotateToggle: (Boolean) -> Unit,
    onAutoBrightnessToggle: (Boolean) -> Unit,
    onMediaVolumeChange: (Int) -> Unit,
    onRingVolumeChange: (Int) -> Unit,
    onAlarmVolumeChange: (Int) -> Unit,
    onRingerModeChange: (String) -> Unit,
    onDndToggle: (Boolean) -> Unit,
    onFlashlightToggle: () -> Unit,
    onBluetoothToggle: (Boolean) -> Unit,
    onLocationToggle: (Boolean) -> Unit,
    onNfcToggle: (Boolean) -> Unit,
    onBatterySaverToggle: (Boolean) -> Unit,
    isAlwaysListening: Boolean = false,
    onToggleAlwaysListening: (Boolean) -> Unit = {},
    systemConsciousness: SystemConsciousnessState = SystemConsciousnessState(),
    autopilotLogs: List<String> = emptyList(),
    siriWakeOverlayEnabled: Boolean = true,
    silentHudEnabled: Boolean = true,
    autopilotEnabled: Boolean = true,
    autoOffIdleDataEnabled: Boolean = true,
    autoOffUnusedRadiosEnabled: Boolean = true,
    offlineModeForced: Boolean = false,
    onToggleSiriWakeOverlay: (Boolean) -> Unit = {},
    onToggleSilentHud: (Boolean) -> Unit = {},
    onToggleAutopilot: (Boolean) -> Unit = {},
    onToggleAutoOffIdleData: (Boolean) -> Unit = {},
    onToggleAutoOffUnusedRadios: (Boolean) -> Unit = {},
    onToggleOfflineModeForced: (Boolean) -> Unit = {},
    onSystemNavigate: (String) -> Unit = {},
    onRunDiagnostics: () -> Unit = {},
    onOpenCameraVision: () -> Unit = {},
    onOpenWebPortal: () -> Unit = {},
    onSetScreenTimeout: (Int) -> Unit = {},
    onSetTimerSeconds: (Int, String) -> Unit = { _, _ -> },
    onSystemUiAction: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showUnlockDataDialog by remember { mutableStateOf(false) }
    var copiedNotice by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "JARVIS PHONE CONTROL CENTER",
            style = MaterialTheme.typography.titleMedium,
            color = StarkGold
        )
        Text(
            text = "Direct actions execute instantly. Settings-restricted actions automatically open the exact Android settings page with 1 tap!",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        // Unlock Data Control Card
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(
                1.dp,
                if (hasWriteSecureSettings) EmeraldOnline.copy(alpha = 0.7f) else StarkGold.copy(alpha = 0.7f)
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (hasWriteSecureSettings) Icons.Filled.CheckCircle else Icons.Filled.LockOpen,
                            contentDescription = "Unlock Data Control",
                            tint = if (hasWriteSecureSettings) EmeraldOnline else StarkGold
                        )
                        Column {
                            Text(
                                text = "Unlock Data Control",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (hasWriteSecureSettings) EmeraldOnline else StarkGold
                            )
                            Text(
                                text = if (hasWriteSecureSettings) {
                                    "UNLOCKED — Jarvis can toggle Mobile Data directly!"
                                } else {
                                    "Run 1 ADB command once from PC to toggle Data directly"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { showUnlockDataDialog = true },
                        border = BorderStroke(1.dp, if (hasWriteSecureSettings) EmeraldOnline else StarkGold),
                        modifier = Modifier.testTag("unlock_data_control_button")
                    ) {
                        Text(
                            text = if (hasWriteSecureSettings) "View" else "Setup Guide",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasWriteSecureSettings) EmeraldOnline else StarkGold
                        )
                    }
                }
            }
        }

        // JARVIS Background Voice, Siri Wake HUD, Consciousness & Autopilot Card
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("0. JARVIS CONSCIOUSNESS & 24/7 AUTOPILOT", style = MaterialTheme.typography.titleSmall, color = ArcCyan, fontWeight = FontWeight.Bold)
                val statusSummary = "State: ${if (offlineModeForced) "OFFLINE" else if (systemConsciousness.isOnline) "ONLINE" else "IDLE"} • App: ${systemConsciousness.activeForegroundApp} • ${
                    if (systemConsciousness.isDeviceLocked) "Locked" else "Active"
                } (${systemConsciousness.idleSeconds}s idle) • ${String.format(Locale.US, "%.1f", systemConsciousness.lastDataRateKbPerSec)} KB/s"
                Text(statusSummary, style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)

                ControlToggleRow(
                    icon = Icons.Filled.Mic,
                    title = "Always Listening ('Hey Jarvis')",
                    subtitle = if (isAlwaysListening) "Invisible 24/7 background ear active" else "Tap to start background wake word",
                    checked = isAlwaysListening,
                    onCheckedChange = onToggleAlwaysListening,
                    tag = "cc_always_listening_toggle"
                )
                ControlToggleRow(
                    icon = Icons.Filled.AutoAwesome,
                    title = "Siri-Style Wake HUD (No Floating Icon)",
                    subtitle = if (siriWakeOverlayEnabled) "Pops up briefly on 'Hey Jarvis', auto-hides cleanly" else "Voice-only response without screen HUD",
                    checked = siriWakeOverlayEnabled,
                    onCheckedChange = onToggleSiriWakeOverlay,
                    tag = "cc_siri_wake_toggle"
                )
                ControlToggleRow(
                    icon = Icons.Filled.VolumeUp,
                    title = "Silent HUD (No Beep/TTS on Wake)",
                    subtitle = if (silentHudEnabled) "Silent visual pulse only, mic releases immediately" else "Normal audio wake cues enabled",
                    checked = silentHudEnabled,
                    onCheckedChange = onToggleSilentHud,
                    tag = "cc_silent_hud_toggle"
                )
                ControlToggleRow(
                    icon = Icons.Filled.Psychology,
                    title = "24/7 Autonomous Autopilot",
                    subtitle = "Runs silently in background even when app UI closes",
                    checked = autopilotEnabled,
                    onCheckedChange = onToggleAutopilot,
                    tag = "cc_autopilot_toggle"
                )
                ControlToggleRow(
                    icon = Icons.Filled.NetworkCell,
                    title = "Auto-Off Idle Mobile Data",
                    subtitle = "Turns Data OFF when phone locked/idle or research finishes",
                    checked = autoOffIdleDataEnabled,
                    onCheckedChange = onToggleAutoOffIdleData,
                    tag = "cc_auto_off_data_toggle"
                )
                ControlToggleRow(
                    icon = Icons.Filled.Bluetooth,
                    title = "Auto-Off Unused BT / Wi-Fi / Torch",
                    subtitle = "Cuts disconnected BT/Wi-Fi, hotspot & locked flashlight",
                    checked = autoOffUnusedRadiosEnabled,
                    onCheckedChange = onToggleAutoOffUnusedRadios,
                    tag = "cc_auto_off_radios_toggle"
                )
                ControlToggleRow(
                    icon = Icons.Filled.CloudOff,
                    title = "Offline Mode (Zero Internet)",
                    subtitle = "System navigation, hardware, calls, music, PDFs & study",
                    checked = offlineModeForced,
                    onCheckedChange = onToggleOfflineModeForced,
                    tag = "cc_offline_mode_toggle"
                )

                if (autopilotLogs.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ObsidianBlack.copy(alpha = 0.6f))
                            .border(1.dp, HudSurfaceBorder, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text("Recent Autopilot Actions", style = MaterialTheme.typography.labelSmall, color = StarkGold, fontWeight = FontWeight.Bold)
                        autopilotLogs.take(3).forEach { logEntry ->
                            Text(logEntry, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onRunDiagnostics,
                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).testTag("cc_run_diagnostics_btn")
                    ) {
                        Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Diagnostic", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onOpenCameraVision,
                        border = BorderStroke(1.dp, StarkGold),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = StarkGold, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("CameraX", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                    }
                    OutlinedButton(
                        onClick = onOpenWebPortal,
                        border = BorderStroke(1.dp, EmeraldOnline),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Language, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Portal", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                    }
                }
            }
        }

        // 1. NETWORK
        ControlCategoryHeader("1. NETWORK CONTROLS")
        ControlToggleRow(
            icon = Icons.Filled.Wifi,
            title = "Wi-Fi Control",
            subtitle = "Direct toggle or Wi-Fi panel",
            checked = state.wifiOn,
            onCheckedChange = onWifiToggle,
            tag = "toggle_wifi"
        )
        ControlToggleRow(
            icon = Icons.Filled.NetworkCell,
            title = "Mobile Data",
            subtitle = if (hasWriteSecureSettings) "Direct toggle enabled (ADB)" else "1-click Data Usage settings",
            checked = state.mobileDataOn,
            onCheckedChange = onMobileDataToggle,
            tag = "toggle_mobile_data"
        )
        ControlToggleRow(
            icon = Icons.Filled.PhoneAndroid,
            title = "Hotspot / Tethering",
            subtitle = if (hasWriteSecureSettings) "Direct / Tether settings" else "1-click Hotspot settings",
            checked = state.hotspotOn,
            onCheckedChange = onHotspotToggle,
            tag = "toggle_hotspot"
        )
        ControlToggleRow(
            icon = Icons.Filled.AirplanemodeActive,
            title = "Airplane Mode",
            subtitle = if (hasWriteSecureSettings) "Direct toggle enabled" else "Opens Airplane mode settings",
            checked = state.airplaneModeOn,
            onCheckedChange = onAirplaneToggle,
            tag = "toggle_airplane"
        )
        ControlToggleRow(
            icon = Icons.Filled.DataSaverOff,
            title = "Data Saver",
            subtitle = "Opens Data Saver settings",
            checked = state.dataSaverOn,
            onCheckedChange = onDataSaverToggle,
            tag = "toggle_data_saver"
        )

        // 2. SCREEN & EYE
        ControlCategoryHeader("2. SCREEN & EYE PROTECTION")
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.BrightnessHigh, contentDescription = null, tint = StarkGold)
                        Text("Screen Brightness", style = MaterialTheme.typography.titleSmall)
                    }
                    Text("${(state.brightness * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = StarkGold)
                }
                Slider(
                    value = state.brightness,
                    onValueChange = onBrightnessChange,
                    valueRange = 0.05f..1.0f,
                    colors = SliderDefaults.colors(thumbColor = StarkGold, activeTrackColor = StarkGold),
                    modifier = Modifier.testTag("control_brightness_slider")
                )
            }
        }
        ControlToggleRow(
            icon = Icons.Filled.AutoAwesome,
            title = "Eye Protection / Night Light",
            subtitle = "Opens Display settings",
            checked = state.eyeProtectionOn,
            onCheckedChange = onEyeProtectionToggle,
            tag = "toggle_eye_protection"
        )
        ControlToggleRow(
            icon = Icons.Filled.NightsStay,
            title = "Dark Mode",
            subtitle = "System dark theme",
            checked = state.darkModeOn,
            onCheckedChange = onDarkModeToggle,
            tag = "toggle_dark_mode"
        )
        ControlToggleRow(
            icon = Icons.Filled.ScreenRotation,
            title = "Auto-Rotate",
            subtitle = "Screen rotation sensor",
            checked = state.autoRotateOn,
            onCheckedChange = onAutoRotateToggle,
            tag = "toggle_auto_rotate"
        )
        ControlToggleRow(
            icon = Icons.Filled.BrightnessHigh,
            title = "Auto-Brightness",
            subtitle = "Adaptive brightness sensor",
            checked = state.autoBrightnessOn,
            onCheckedChange = onAutoBrightnessToggle,
            tag = "toggle_auto_brightness"
        )

        // 3. SOUND & VIBE
        ControlCategoryHeader("3. SOUND & VIBE CONTROLS")
        VolumeSliderCard("Media Volume", state.mediaVolumePercent, onMediaVolumeChange, "media_vol_slider")
        VolumeSliderCard("Ring Volume", state.ringVolumePercent, onRingVolumeChange, "ring_vol_slider")
        VolumeSliderCard("Alarm Volume", state.alarmVolumePercent, onAlarmVolumeChange, "alarm_vol_slider")

        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, HudSurfaceBorder),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ringer Mode: ${state.ringerMode}", style = MaterialTheme.typography.titleSmall, color = ArcCyan)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = { onRingerModeChange("Normal") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text("Normal") }
                    androidx.compose.material3.OutlinedButton(
                        onClick = { onRingerModeChange("Vibrate") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text("Vibrate") }
                    androidx.compose.material3.OutlinedButton(
                        onClick = { onRingerModeChange("Silent") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text("Silent") }
                }
            }
        }
        ControlToggleRow(
            icon = Icons.Filled.Block,
            title = "Do Not Disturb",
            subtitle = "Opens DND policy settings",
            checked = state.doNotDisturbOn,
            onCheckedChange = onDndToggle,
            tag = "toggle_dnd"
        )

        // 4. OTHERS
        ControlCategoryHeader("4. OTHER HARDWARE & BATTERY")
        ControlToggleRow(
            icon = Icons.Filled.FlashlightOn,
            title = "Flashlight",
            subtitle = "Camera torch hardware",
            checked = state.flashlightOn,
            onCheckedChange = { onFlashlightToggle() },
            tag = "toggle_flashlight"
        )
        ControlToggleRow(
            icon = Icons.Filled.Bluetooth,
            title = "Bluetooth & Scan",
            subtitle = "Bluetooth adapter",
            checked = state.bluetoothOn,
            onCheckedChange = onBluetoothToggle,
            tag = "toggle_bluetooth"
        )
        ControlToggleRow(
            icon = Icons.Filled.GpsFixed,
            title = "Location / GPS",
            subtitle = "Opens Location settings",
            checked = state.locationOn,
            onCheckedChange = onLocationToggle,
            tag = "toggle_location"
        )
        ControlToggleRow(
            icon = Icons.Filled.Nfc,
            title = "NFC Control",
            subtitle = "Opens NFC settings",
            checked = state.nfcOn,
            onCheckedChange = onNfcToggle,
            tag = "toggle_nfc"
        )
        ControlToggleRow(
            icon = Icons.Filled.BatteryChargingFull,
            title = "Battery Saver",
            subtitle = "Opens Battery Saver settings",
            checked = state.batterySaverOn,
            onCheckedChange = onBatterySaverToggle,
            tag = "toggle_battery_saver"
        )

        // 5. QUICK SYSTEM ACTIONS, TIMEOUT & STUDY TIMERS
        ControlCategoryHeader("5. QUICK SYSTEM ACTIONS & TIMERS")
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
            border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Accessibility System Controls",
                    style = MaterialTheme.typography.titleSmall,
                    color = ArcCyan,
                    fontWeight = FontWeight.Bold
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onSystemUiAction("quick_settings") },
                        border = BorderStroke(1.dp, ArcCyan),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("cc_quick_settings_btn")
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = "Open Quick Settings", tint = ArcCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Quick Settings", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                    }
                    OutlinedButton(
                        onClick = { onSystemUiAction("notifications") },
                        border = BorderStroke(1.dp, EmeraldOnline),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("cc_notifications_btn")
                    ) {
                        Icon(Icons.Filled.Notifications, contentDescription = "Open Notifications", tint = EmeraldOnline, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Notifications", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onSystemUiAction("screenshot") },
                        border = BorderStroke(1.dp, StarkGold),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("cc_screenshot_btn")
                    ) {
                        Icon(Icons.Filled.Screenshot, contentDescription = "Take Screenshot", tint = StarkGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Screenshot", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                    }
                    OutlinedButton(
                        onClick = { onSystemUiAction("lock") },
                        border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("cc_lock_screen_btn")
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = "Lock Screen", tint = StarkGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Lock Screen", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onSystemNavigate("back") },
                        border = BorderStroke(1.dp, ArcCyan),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("cc_nav_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ArcCyan, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Back", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                    }
                    OutlinedButton(
                        onClick = { onSystemNavigate("home") },
                        border = BorderStroke(1.dp, EmeraldOnline),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("cc_nav_home_btn")
                    ) {
                        Icon(Icons.Filled.Home, contentDescription = "Home", tint = EmeraldOnline, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Home", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                    }
                    OutlinedButton(
                        onClick = { onSystemNavigate("recents") },
                        border = BorderStroke(1.dp, StarkGold),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("cc_nav_recents_btn")
                    ) {
                        Icon(Icons.Filled.ViewAgenda, contentDescription = "Recents", tint = StarkGold, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Recents", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                    }
                }

                Text(
                    text = "Screen Timeout Presets",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    fontWeight = FontWeight.SemiBold
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("30s" to 30, "1m" to 60, "5m" to 300, "10m" to 600).forEach { (lbl, secs) ->
                        OutlinedButton(
                            onClick = { onSetScreenTimeout(secs) },
                            border = BorderStroke(1.dp, HudSurfaceBorder),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("cc_timeout_$lbl")
                        ) {
                            Text(lbl, style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                        }
                    }
                }

                Text(
                    text = "Quick Study & Break Timers",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    fontWeight = FontWeight.SemiBold
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onSetTimerSeconds(25 * 60, "Pomodoro Study Session") },
                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("cc_timer_25m")
                    ) {
                        Icon(Icons.Filled.Timer, contentDescription = "Start 25m Pomodoro", modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("25m Study", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onSetTimerSeconds(5 * 60, "Quick Break") },
                        border = BorderStroke(1.dp, EmeraldOnline),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("cc_timer_5m")
                    ) {
                        Icon(Icons.Filled.Alarm, contentDescription = "Start 5m Break", tint = EmeraldOnline, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("5m Break", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(30.dp))
    }

    if (showUnlockDataDialog) {
        val cmd = adbUnlockCommand.ifBlank {
            "adb shell pm grant com.aistudio.jarvis.zrkqvx android.permission.WRITE_SECURE_SETTINGS"
        }
        AlertDialog(
            onDismissRequest = { showUnlockDataDialog = false },
            containerColor = HudSurface,
            title = {
                Text(
                    text = "Unlock Full Data & System Control",
                    style = MaterialTheme.typography.titleMedium,
                    color = StarkGold,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (hasWriteSecureSettings) {
                            "STATUS: UNLOCKED! Jarvis can turn Mobile Data ON/OFF directly without opening Settings."
                        } else {
                            "Android blocks normal apps from toggling Mobile Data directly. Run this ONE ADB command once from your PC so Jarvis gets full control forever:"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasWriteSecureSettings) EmeraldOnline else TextSecondary
                    )
                    Text(
                        text = "1. Enable Developer Options & USB Debugging on your phone.\n2. Connect phone to PC via USB cable.\n3. Run this single command in PC terminal:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = cmd,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = ArcCyan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(ObsidianBlack)
                            .border(1.dp, ArcCyan.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    )
                    AnimatedVisibility(visible = copiedNotice) {
                        Text(
                            text = "Copied command to clipboard!",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldOnline
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                clipboard.setText(AnnotatedString(cmd))
                                copiedNotice = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Copy", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onRefreshPermissions() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Check", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showUnlockDataDialog = false }) {
                    Text("Done", color = StarkGold)
                }
            }
        )
    }
}

@Composable
private fun ControlCategoryHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = ArcCyan,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun ControlToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, if (checked) EmeraldOnline.copy(alpha = 0.5f) else HudSurfaceBorder),
        shape = RoundedCornerShape(14.dp)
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
                    tint = if (checked) EmeraldOnline else TextSecondary
                )
                Column {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag(tag),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ObsidianBlack,
                    checkedTrackColor = EmeraldOnline,
                    uncheckedThumbColor = TextSecondary,
                    uncheckedTrackColor = ObsidianBlack
                )
            )
        }
    }
}

@Composable
private fun VolumeSliderCard(title: String, percent: Int, onChange: (Int) -> Unit, tag: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = HudSurfaceElevated),
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = ArcCyan)
                    Text(title, style = MaterialTheme.typography.titleSmall)
                }
                Text("$percent%", style = MaterialTheme.typography.labelMedium, color = ArcCyan)
            }
            Slider(
                value = percent.toFloat(),
                onValueChange = { onChange(it.toInt()) },
                valueRange = 0f..100f,
                colors = SliderDefaults.colors(thumbColor = ArcCyan, activeTrackColor = ArcCyan),
                modifier = Modifier.testTag(tag)
            )
        }
    }
}
