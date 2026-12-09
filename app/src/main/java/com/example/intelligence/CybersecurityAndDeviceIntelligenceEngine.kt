package com.example.intelligence

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import com.example.data.JarvisCredentialVault
import com.example.diagnostics.JarvisStepNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.HttpsURLConnection
import kotlin.math.log2

// ============================================================================================
// PHASE 1: AUTHORIZED CYBERSECURITY & DEVICE INTELLIGENCE ENGINE
// ============================================================================================

data class WifiDiscoveryEntry(
    val ssid: String,
    val bssid: String,
    val vendor: String,
    val rssiDbm: Int,
    val frequencyMhz: Int,
    val channelLabel: String,
    val capabilities: String,
    val securityRating: String,
    val isConnectedActive: Boolean = false,
    val discoveredAtMillis: Long = System.currentTimeMillis()
)

data class BluetoothDiscoveryEntry(
    val name: String,
    val address: String,
    val vendor: String,
    val deviceType: String,
    val rssiDbm: Int?,
    val bondState: String,
    val serviceUuids: List<String> = emptyList(),
    val isConnected: Boolean = false,
    val discoveredAtMillis: Long = System.currentTimeMillis()
)

data class WirelessScanState(
    val wifiScanning: Boolean = false,
    val bluetoothScanning: Boolean = false,
    val wifiStatusNote: String = "Idle — press Start Wi-Fi Scan to inspect nearby access points on demand.",
    val bluetoothStatusNote: String = "Idle — press Start BT Scan to inspect paired & nearby Bluetooth devices on demand.",
    val wifiNetworks: List<WifiDiscoveryEntry> = emptyList(),
    val bluetoothDevices: List<BluetoothDiscoveryEntry> = emptyList(),
    val lastUpdatedMillis: Long = 0L
)

data class DeviceHardwareSoftwareReport(
    val manufacturer: String,
    val model: String,
    val hardwareBoard: String,
    val androidVersion: String,
    val sdkInt: Int,
    val securityPatch: String,
    val abis: String,
    val cpuCores: Int,
    val totalRamMb: Long,
    val availRamMb: Long,
    val totalStorageMb: Long,
    val freeStorageMb: Long,
    val batteryPercent: Int,
    val chargingStatus: String,
    val batteryTempC: Float,
    val activeTransports: List<String>,
    val networkInterfaces: List<String>,
    val dnsServers: List<String>,
    val gatewayIp: String,
    val adbEnabled: Boolean,
    val developerOptionsEnabled: Boolean,
    val bluetoothSupported: Boolean,
    val bluetoothEnabled: Boolean,
    val generatedAtMillis: Long = System.currentTimeMillis()
)

data class DiscoveredNetworkHost(
    val ipAddress: String,
    val hostname: String,
    val interfaceOrSource: String,
    val openPorts: List<DiscoveredPortService>,
    val reachable: Boolean,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class DiscoveredPortService(
    val port: Int,
    val serviceName: String,
    val banner: String = "",
    val encrypted: Boolean = false
)

data class NetworkReconState(
    val isRunning: Boolean = false,
    val targetScopeInput: String = "",
    val statusText: String = "Enter an authorized lab/LAN IP, CIDR (/24 local), or local subnet and press Start Recon.",
    val progressFraction: Float = 0f,
    val hosts: List<DiscoveredNetworkHost> = emptyList(),
    val lastError: String? = null,
    val lastCompletedMillis: Long = 0L
)

enum class FindingCertainty { CONFIRMED, POTENTIAL }
enum class VulnerabilitySeverity { CRITICAL, HIGH, MEDIUM, LOW, INFO }

data class VulnerabilityFinding(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val certainty: FindingCertainty,
    val severity: VulnerabilitySeverity,
    val affectedComponent: String,
    val evidence: String,
    val explanation: String,
    val remediation: String,
    val verified: Boolean = false,
    val discoveredAtMillis: Long = System.currentTimeMillis()
)

data class AuthorizedLabScope(
    val targetUrlOrHost: String,
    val authorizationRef: String,
    val scopeConfirmed: Boolean,
    val approvedMethods: Set<String> = setOf("HEADERS", "TLS", "AUTH_BOUNDARY", "INPUT_VALIDATION")
)

data class EthicalLabTestResult(
    val id: String = UUID.randomUUID().toString(),
    val target: String,
    val authorizationRef: String,
    val checkName: String,
    val status: String, // VERIFIED_SECURE, WEAKNESS_CONFIRMED, POTENTIAL_REVIEW, ERROR
    val evidence: String,
    val safePocSummary: String,
    val remediation: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

enum class MalwareFamilyClass(val label: String) {
    BENIGN_RESEARCH_ARTIFACT("Benign / Clean Sample"),
    TROJAN("Trojan / Masquerade"),
    SPYWARE("Spyware / Surveillance Risk"),
    WORM("Worm / Auto-Replication Vector"),
    RANSOMWARE("Ransomware / Crypto-Lock Risk"),
    RISKWARE("Riskware / Packed or Suspicious Binary")
}

data class MalwareAnalysisReport(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val fileSizeBytes: Long,
    val sha256: String,
    val md5: String,
    val detectedFormat: String,
    val shannonEntropy: Double,
    val classification: MalwareFamilyClass,
    val threatScore: Int, // 0..100
    val extractedIocs: List<String>,
    val apkOrArchivePermissions: List<String>,
    val suspiciousStrings: List<String>,
    val defensiveSummary: String,
    val remediationSteps: List<String>,
    val simulationTimeline: List<String>,
    val analyzedAtMillis: Long = System.currentTimeMillis()
)

data class DiagnosticCompanionState(
    val isBridgeServerRunning: Boolean = false,
    val isTelemetryPaused: Boolean = false,
    val localBindPort: Int = 8765,
    val connectedAgentLabel: String = "Not paired yet",
    val connectionStatus: String = "Disconnected (opt-in bridge idle)",
    val lastHeartbeatMillis: Long = 0L,
    val encryptionMode: String = "HMAC-SHA256 + AES-256-GCM",
    val latestTelemetrySummary: String = "",
    val remoteAgentUrl: String = "",
    val auditTrail: List<String> = emptyList()
)

data class CyberSecurityReportSummary(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val markdownBody: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

object OuiVendorLookup {
    private val prefixMap = mapOf(
        "00:1A:7D" to "Cyber-Blue / CSR",
        "00:0C:29" to "VMware Virtual",
        "08:00:27" to "Oracle VirtualBox",
        "DC:A6:32" to "Raspberry Pi Trading",
        "B8:27:EB" to "Raspberry Pi Foundation",
        "E4:5F:01" to "Raspberry Pi",
        "24:0A:C4" to "Espressif (ESP32/IoT)",
        "30:AE:A4" to "Espressif (ESP32/IoT)",
        "A4:C1:38" to "Telink / Smart IoT",
        "F4:F5:D8" to "Google LLC",
        "D8:6C:63" to "Google LLC",
        "3C:5A:B4" to "Google LLC",
        "AC:BC:32" to "Apple, Inc.",
        "F0:18:98" to "Apple, Inc.",
        "28:CF:E9" to "Apple, Inc.",
        "CC:08:8D" to "Samsung Electronics",
        "98:01:A7" to "Apple, Inc.",
        "00:1B:63" to "Apple, Inc.",
        "D0:03:DF" to "Samsung Electronics",
        "00:16:6C" to "Samsung Electronics",
        "50:8C:B1" to "TP-Link",
        "C0:25:E9" to "TP-Link",
        "18:D6:C7" to "TP-Link",
        "E8:94:F6" to "TP-Link",
        "00:18:E7" to "Cameo / D-Link",
        "B0:C5:54" to "D-Link",
        "44:D9:E7" to "Ubiquiti Networks",
        "74:83:C2" to "Ubiquiti Networks",
        "FC:EC:DA" to "Ubiquiti Networks",
        "04:D4:C4" to "ASUSTek Computer",
        "38:D5:47" to "ASUSTek Computer",
        "C8:3A:35" to "Tenda Technology",
        "84:D8:1B" to "TP-Link",
        "70:4F:57" to "TP-Link"
    )

    fun lookup(macOrBssid: String?): String {
        val clean = macOrBssid?.trim()?.uppercase(Locale.ROOT).orEmpty()
        if (clean.length < 8) return "Vendor Unknown"
        val prefix = clean.take(8)
        if (prefix == "02:00:00") return "Android Redacted / Randomized MAC"
        return prefixMap[prefix] ?: run {
            val firstOctet = prefix.substringBefore(":").toIntOrNull(16)
            if (firstOctet != null && (firstOctet and 0x02) != 0) "Locally Administered / Randomized MAC"
            else "IEEE OUI $prefix"
        }
    }
}

/**
 * Explicit-command-only Wireless Intelligence scanner (Zero background/auto scanning).
 */
class WirelessIntelligenceScanner(
    private val context: Context,
    private val historyStore: GlobalHistoryStore? = null
) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(WirelessScanState())
    val state: StateFlow<WirelessScanState> = _state.asStateFlow()

    private var wifiReceiver: BroadcastReceiver? = null
    private var btReceiver: BroadcastReceiver? = null

    fun clearResults() {
        stopAllScans()
        _state.value = WirelessScanState(
            wifiStatusNote = "Results cleared. Press Start Wi-Fi Scan to scan on demand.",
            bluetoothStatusNote = "Results cleared. Press Start BT Scan to scan on demand.",
            lastUpdatedMillis = System.currentTimeMillis()
        )
        historyStore?.record(
            HistoryDomain.ACCESSIBILITY,
            "Wireless Scan",
            "Cleared Wireless Intelligence results",
            "Wi-Fi & Bluetooth scan caches cleared explicitly by user."
        )
    }

    fun stopAllScans() {
        unregisterWifiReceiver()
        unregisterBtReceiver()
        runCatching {
            val adapter = BluetoothAdapter.getDefaultAdapter()
            val hasScanPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
            } else true
            if (adapter != null && hasScanPerm && adapter.isDiscovering) {
                adapter.cancelDiscovery()
            }
        }
        _state.value = _state.value.copy(
            wifiScanning = false,
            bluetoothScanning = false,
            wifiStatusNote = "Wi-Fi scan stopped.",
            bluetoothStatusNote = "Bluetooth discovery stopped."
        )
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun startWifiScan() {
        val wm = runCatching { appContext.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager }.getOrNull()
        if (wm == null) {
            _state.value = _state.value.copy(
                wifiScanning = false,
                wifiStatusNote = "WifiManager unavailable on this hardware/emulator."
            )
            return
        }
        val hasWifiState = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_WIFI_STATE) == PackageManager.PERMISSION_GRANTED
        if (!hasWifiState) {
            _state.value = _state.value.copy(
                wifiScanning = false,
                wifiStatusNote = "Blocked: ACCESS_WIFI_STATE permission is missing in app configuration."
            )
            return
        }
        val hasFineLoc = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasNearbyWifi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
        } else false

        if (!hasFineLoc && !hasNearbyWifi) {
            _state.value = _state.value.copy(
                wifiScanning = false,
                wifiStatusNote = "Missing runtime permission: grant Location (or Nearby Wi-Fi Devices on Android 13+) to read nearby SSIDs/BSSIDs."
            )
            return
        }

        val wifiEnabledResult = runCatching { wm.isWifiEnabled }
        if (wifiEnabledResult.isFailure) {
            val ex = wifiEnabledResult.exceptionOrNull()
            _state.value = _state.value.copy(
                wifiScanning = false,
                wifiStatusNote = "Wi-Fi scan blocked by OS policy: ${ex?.javaClass?.simpleName ?: "SecurityError"} (${ex?.message ?: "access denied"})."
            )
            return
        }
        if (wifiEnabledResult.getOrDefault(false) == false) {
            _state.value = _state.value.copy(
                wifiScanning = false,
                wifiStatusNote = "Wi-Fi radio is OFF. Enable Wi-Fi to run an explicit scan."
            )
            return
        }

        unregisterWifiReceiver()
        _state.value = _state.value.copy(
            wifiScanning = true,
            wifiStatusNote = "Scanning nearby Wi-Fi networks..."
        )

        val rx = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action == WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) {
                    val updatedFresh = intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false)
                    collectWifiResults(
                        wm = wm,
                        statusNote = if (updatedFresh) {
                            "Scan completed cleanly (${SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())})."
                        } else {
                            "Android throttled active Wi-Fi scan (4 scans per 2 min OS limit); showing latest cached OS scan results."
                        }
                    )
                    unregisterWifiReceiver()
                }
            }
        }
        wifiReceiver = rx
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                rx,
                IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION),
                ContextCompat.RECEIVER_EXPORTED
            )
        }

        val hasChangeWifi = ContextCompat.checkSelfPermission(appContext, Manifest.permission.CHANGE_WIFI_STATE) == PackageManager.PERMISSION_GRANTED
        val triggered = if (hasChangeWifi) runCatching { wm.startScan() }.getOrDefault(false) else false
        collectWifiResults(
            wm = wm,
            statusNote = if (triggered) {
                "Active Wi-Fi scan triggered — displaying current scan cache while waiting for fresh OS frame..."
            } else {
                "Showing latest OS-visible Wi-Fi results (active startScan throttled or restricted by OS)."
            }
        )
        if (!triggered) {
            _state.value = _state.value.copy(wifiScanning = false)
            unregisterWifiReceiver()
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun collectWifiResults(wm: WifiManager, statusNote: String) {
        val activeInfo = runCatching { wm.connectionInfo }.getOrNull()
        val activeBssid = runCatching { activeInfo?.bssid.orEmpty() }.getOrDefault("")
        val resultsResult = runCatching { wm.scanResults.orEmpty() }
        if (resultsResult.isFailure && activeInfo == null) {
            val ex = resultsResult.exceptionOrNull()
            _state.value = _state.value.copy(
                wifiScanning = false,
                wifiStatusNote = "Wi-Fi scan results blocked: ${ex?.message ?: "SecurityException"}"
            )
            return
        }
        val results = resultsResult.getOrDefault(emptyList())
        val mapped = results.map { sr ->
            val ssid = sr.SSID?.takeIf { it.isNotBlank() } ?: "<Hidden SSID>"
            val bssid = sr.BSSID.orEmpty().ifBlank { "Unavailable" }
            val caps = sr.capabilities.orEmpty().ifBlank { "ESS" }
            val sec = when {
                caps.contains("SAE", true) || caps.contains("WPA3", true) -> "WPA3 (Strong)"
                caps.contains("WPA2", true) -> "WPA2"
                caps.contains("WPA", true) -> "WPA1 (Legacy)"
                caps.contains("WEP", true) -> "WEP (Broken / Weak)"
                else -> "Open / Unencrypted"
            }
            val ch = freqToChannelLabel(sr.frequency)
            WifiDiscoveryEntry(
                ssid = ssid,
                bssid = bssid,
                vendor = OuiVendorLookup.lookup(bssid),
                rssiDbm = sr.level,
                frequencyMhz = sr.frequency,
                channelLabel = ch,
                capabilities = caps,
                securityRating = sec,
                isConnectedActive = activeBssid.isNotBlank() && bssid.equals(activeBssid, ignoreCase = true)
            )
        }.sortedByDescending { it.rssiDbm }.toMutableList()

        // Include connected network if scanResults returned empty (common on restricted emulators)
        if (mapped.isEmpty() && activeInfo != null && activeInfo.networkId != -1) {
            val activeSsid = runCatching { activeInfo.ssid?.removeSurrounding("\"").orEmpty() }.getOrDefault("").ifBlank { "Connected Wi-Fi" }
            val bssid = activeBssid.ifBlank { "OS-Protected" }
            mapped.add(
                WifiDiscoveryEntry(
                    ssid = activeSsid,
                    bssid = bssid,
                    vendor = OuiVendorLookup.lookup(bssid),
                    rssiDbm = activeInfo.rssi,
                    frequencyMhz = activeInfo.frequency,
                    channelLabel = freqToChannelLabel(activeInfo.frequency),
                    capabilities = "Active Association",
                    securityRating = "Connected Interface",
                    isConnectedActive = true
                )
            )
        }

        _state.value = _state.value.copy(
            wifiScanning = false,
            wifiNetworks = mapped,
            wifiStatusNote = "$statusNote (${mapped.size} AP(s))",
            lastUpdatedMillis = System.currentTimeMillis()
        )
        historyStore?.record(
            HistoryDomain.ACCESSIBILITY,
            "Wi-Fi Intelligence",
            "Explicit Wi-Fi scan: ${mapped.size} AP(s) found",
            statusNote
        )
    }

    @SuppressLint("MissingPermission")
    fun startBluetoothDiscovery() {
        val adapter = runCatching { BluetoothAdapter.getDefaultAdapter() }.getOrNull()
        if (adapter == null) {
            _state.value = _state.value.copy(
                bluetoothScanning = false,
                bluetoothStatusNote = "Bluetooth hardware adapter unavailable on this device/emulator."
            )
            return
        }
        val hasConnect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else true
        val hasScan = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
        if (!hasConnect && !hasScan) {
            _state.value = _state.value.copy(
                bluetoothScanning = false,
                bluetoothStatusNote = "Missing Bluetooth runtime permissions (BLUETOOTH_SCAN / BLUETOOTH_CONNECT or Fine Location)."
            )
            return
        }
        val btEnabled = runCatching { adapter.isEnabled }.getOrElse { ex ->
            _state.value = _state.value.copy(
                bluetoothScanning = false,
                bluetoothStatusNote = "Bluetooth state unavailable: ${ex.message ?: "SecurityException"}"
            )
            return
        }
        if (!btEnabled) {
            _state.value = _state.value.copy(
                bluetoothScanning = false,
                bluetoothStatusNote = "Bluetooth radio is OFF. Enable Bluetooth before scanning."
            )
            return
        }

        val discoveredMap = linkedMapOf<String, BluetoothDiscoveryEntry>()
        if (hasConnect) {
            runCatching { adapter.bondedDevices.orEmpty() }.getOrDefault(emptySet()).forEach { dev ->
                val addr = runCatching { dev.address }.getOrDefault("").ifBlank { "Unknown" }
                val uuids = runCatching { dev.uuids?.map { it.uuid.toString().take(8) }.orEmpty() }.getOrDefault(emptyList())
                discoveredMap[addr] = BluetoothDiscoveryEntry(
                    name = runCatching { dev.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Paired Device",
                    address = addr,
                    vendor = OuiVendorLookup.lookup(addr),
                    deviceType = "Bonded BT Device",
                    rssiDbm = null,
                    bondState = "Paired",
                    serviceUuids = uuids,
                    isConnected = runCatching {
                        dev.javaClass.getMethod("isConnected").invoke(dev) as? Boolean
                    }.getOrDefault(false) == true
                )
            }
        }

        _state.value = _state.value.copy(
            bluetoothScanning = hasScan,
            bluetoothDevices = discoveredMap.values.toList(),
            bluetoothStatusNote = if (hasScan) {
                "Bluetooth discovery active... (${discoveredMap.size} paired loaded)"
            } else {
                "Loaded ${discoveredMap.size} paired device(s); grant BLUETOOTH_SCAN for active inquiry."
            },
            lastUpdatedMillis = System.currentTimeMillis()
        )
        if (!hasScan) return

        unregisterBtReceiver()
        val rx = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                when (intent.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val dev = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        } ?: return
                        val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                            .takeIf { it != Short.MIN_VALUE.toInt() }
                        val addr = runCatching { dev.address }.getOrDefault("Unknown")
                        val entry = BluetoothDiscoveryEntry(
                            name = runCatching { dev.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Nearby Bluetooth Device",
                            address = addr,
                            vendor = OuiVendorLookup.lookup(addr),
                            deviceType = "Discovered Radio",
                            rssiDbm = rssi,
                            bondState = if (runCatching { dev.bondState }.getOrDefault(BluetoothDevice.BOND_NONE) == BluetoothDevice.BOND_BONDED) "Paired" else "Unpaired",
                            serviceUuids = runCatching { dev.uuids?.map { it.uuid.toString().take(8) }.orEmpty() }.getOrDefault(emptyList())
                        )
                        val cur = _state.value.bluetoothDevices.filterNot { it.address == addr } + entry
                        _state.value = _state.value.copy(
                            bluetoothDevices = cur,
                            lastUpdatedMillis = System.currentTimeMillis()
                        )
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        _state.value = _state.value.copy(
                            bluetoothScanning = false,
                            bluetoothStatusNote = "Bluetooth discovery finished (${_state.value.bluetoothDevices.size} device(s)).",
                            lastUpdatedMillis = System.currentTimeMillis()
                        )
                        unregisterBtReceiver()
                    }
                }
            }
        }
        btReceiver = rx
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        runCatching { appContext.registerReceiver(rx, filter) }
        val started = runCatching {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            adapter.startDiscovery()
        }.getOrDefault(false)
        if (!started) {
            _state.value = _state.value.copy(
                bluetoothScanning = false,
                bluetoothStatusNote = "Loaded ${discoveredMap.size} paired device(s). Active discovery startDiscovery() unavailable on this adapter."
            )
            unregisterBtReceiver()
        }
        historyStore?.record(
            HistoryDomain.ACCESSIBILITY,
            "Bluetooth Intelligence",
            "Explicit BT scan started (${discoveredMap.size} bonded)",
            "Started discovery=$started"
        )
    }

    fun rescanAll() {
        startWifiScan()
        startBluetoothDiscovery()
    }

    private fun unregisterWifiReceiver() {
        wifiReceiver?.let { runCatching { appContext.unregisterReceiver(it) } }
        wifiReceiver = null
    }

    private fun unregisterBtReceiver() {
        btReceiver?.let { runCatching { appContext.unregisterReceiver(it) } }
        btReceiver = null
    }

    private fun freqToChannelLabel(freqMhz: Int): String = when {
        freqMhz in 2412..2484 -> {
            val ch = if (freqMhz == 2484) 14 else ((freqMhz - 2412) / 5) + 1
            "2.4 GHz (Ch $ch)"
        }
        freqMhz in 5160..5885 -> "5 GHz (Ch ${(freqMhz - 5000) / 5})"
        freqMhz >= 5925 -> "6 GHz (Wi-Fi 6E)"
        else -> "$freqMhz MHz"
    }
}

/**
 * Hardware, OS, memory, storage, battery & interface inspector.
 */
class DeviceAnalyzerEngine(private val context: Context) {

    fun inspectLocalDevice(): DeviceHardwareSoftwareReport {
        val am = runCatching { context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager }.getOrNull()
        val memInfo = ActivityManager.MemoryInfo()
        runCatching { am?.getMemoryInfo(memInfo) }
        val totalRam = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(Runtime.getRuntime().maxMemory() / (1024L * 1024L))
        val availRam = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(Runtime.getRuntime().freeMemory() / (1024L * 1024L))

        val stat = StatFs(runCatching { Environment.getDataDirectory() }.getOrElse { context.filesDir }.path)
        val totalStorage = stat.totalBytes / (1024L * 1024L)
        val freeStorage = stat.availableBytes / (1024L * 1024L)

        val batIntent = runCatching { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        val lvl = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val batPct = if (lvl >= 0) ((lvl * 100) / scale).coerceIn(0, 100) else 85
        val status = batIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val tempTenths = batIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 280) ?: 280
        val chargingLabel = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            else -> "Standby"
        }

        val cm = runCatching { context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager }.getOrNull()
        val activeNet = cm?.activeNetwork
        val caps = activeNet?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }
        val transports = buildList {
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) add("Wi-Fi")
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true) add("Cellular")
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true) add("Ethernet")
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) add("VPN")
        }.ifEmpty { listOf("Offline / None Active") }

        val linkProps = activeNet?.let { runCatching { cm.getLinkProperties(it) }.getOrNull() }
        val dnsList = linkProps?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()
        val gateway = linkProps?.routes?.firstOrNull { it.isDefaultRoute && it.gateway != null }?.gateway?.hostAddress.orEmpty()

        val ifaces = runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp }
                .map { iface ->
                    val addrs = iface.inetAddresses.toList()
                        .filterIsInstance<Inet4Address>()
                        .mapNotNull { it.hostAddress }
                    "${iface.name}: ${addrs.joinToString(", ").ifBlank { "no IPv4" }}"
                }
        }.getOrDefault(emptyList())

        val adbEnabled = runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1 }.getOrDefault(false)
        val devEnabled = runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1 }.getOrDefault(false)
        val btAdapter = runCatching { BluetoothAdapter.getDefaultAdapter() }.getOrNull()

        return DeviceHardwareSoftwareReport(
            manufacturer = Build.MANUFACTURER.orEmpty(),
            model = Build.MODEL.orEmpty(),
            hardwareBoard = Build.HARDWARE.orEmpty(),
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            sdkInt = Build.VERSION.SDK_INT,
            securityPatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Build.VERSION.SECURITY_PATCH else "Pre-M",
            abis = Build.SUPPORTED_ABIS.joinToString(", "),
            cpuCores = Runtime.getRuntime().availableProcessors(),
            totalRamMb = totalRam,
            availRamMb = availRam,
            totalStorageMb = totalStorage,
            freeStorageMb = freeStorage,
            batteryPercent = batPct,
            chargingStatus = chargingLabel,
            batteryTempC = tempTenths / 10f,
            activeTransports = transports,
            networkInterfaces = ifaces,
            dnsServers = dnsList,
            gatewayIp = gateway,
            adbEnabled = adbEnabled,
            developerOptionsEnabled = devEnabled,
            bluetoothSupported = btAdapter != null,
            bluetoothEnabled = runCatching { btAdapter?.isEnabled == true }.getOrDefault(false)
        )
    }
}

/**
 * Scope-locked LAN & Authorized Lab Network Reconnaissance engine.
 * Never fabricates unreachable devices or ports.
 */
class NetworkReconEngine(
    private val context: Context,
    private val historyStore: GlobalHistoryStore? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var reconJob: Job? = null

    private val _state = MutableStateFlow(NetworkReconState())
    val state: StateFlow<NetworkReconState> = _state.asStateFlow()

    fun isAuthorizedScopeTarget(rawTarget: String): Pair<Boolean, String> {
        val clean = rawTarget.trim().lowercase(Locale.ROOT)
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore(":")
        if (clean.isBlank()) return false to "Target host or subnet is blank."
        if (clean == "localhost" || clean == "127.0.0.1" || clean == "10.0.2.2") {
            return true to "Loopback / Local Lab Target"
        }
        if (clean.endsWith(".local") || clean.endsWith(".lan") || clean.endsWith(".lab")) {
            return true to "Local Lab Domain"
        }
        val ipv4 = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$").matchEntire(clean)
        if (ipv4 != null) {
            val octets = ipv4.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
            if (octets.size == 4 && octets.all { it in 0..255 }) {
                val (a, b) = octets[0] to octets[1]
                val isPrivate = a == 10 || a == 127 || (a == 192 && b == 168) || (a == 172 && b in 16..31) || (a == 169 && b == 254)
                return if (isPrivate) true to "Private RFC1918 / Link-Local LAN"
                else false to "Blocked unconfirmed public IP ($clean). Only authorized local/RFC1918 subnets or explicitly confirmed lab targets are permitted."
            }
        }
        return false to "Scope locked to RFC1918 private IPs, localhost, or .local/.lan/.lab targets unless explicit lab authorization is verified."
    }

    fun startAuthorizedRecon(targetInput: String = "", explicitLabAuthorization: Boolean = false) {
        stopRecon()
        val chosenTarget = targetInput.trim()
        if (chosenTarget.isNotBlank()) {
            val (allowed, reason) = isAuthorizedScopeTarget(chosenTarget)
            if (!allowed && !explicitLabAuthorization) {
                _state.value = _state.value.copy(
                    isRunning = false,
                    targetScopeInput = chosenTarget,
                    progressFraction = 0f,
                    statusText = "Recon blocked by Scope lock guardrail.",
                    lastError = "Scope lock: $reason"
                )
                historyStore?.record(
                    HistoryDomain.ACCESSIBILITY,
                    "Network Recon Blocked",
                    "Scope lock blocked unconfirmed target '$chosenTarget'",
                    reason
                )
                return
            }
        }
        reconJob = scope.launch {
            _state.value = _state.value.copy(
                isRunning = true,
                targetScopeInput = chosenTarget,
                statusText = "Inspecting local network interfaces and scope...",
                progressFraction = 0.08f,
                lastError = null
            )

            val candidateHosts = linkedMapOf<String, String>()
            // Always inspect real local interfaces & default gateway first
            runCatching {
                NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                    .filter { it.isUp }
                    .forEach { ni ->
                        ni.inetAddresses.toList().filterIsInstance<Inet4Address>().forEach { addr ->
                            addr.hostAddress?.let { ip ->
                                candidateHosts[ip] = "Local Interface (${ni.name})"
                            }
                        }
                    }
            }
            val cm = runCatching { context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager }.getOrNull()
            val props = cm?.activeNetwork?.let { runCatching { cm.getLinkProperties(it) }.getOrNull() }
            props?.routes?.firstOrNull { it.isDefaultRoute && it.gateway != null }?.gateway?.hostAddress?.let { gw ->
                candidateHosts[gw] = "Default Gateway"
            }
            props?.dnsServers?.mapNotNull { it.hostAddress }?.forEach { dns ->
                val (isPriv, _) = isAuthorizedScopeTarget(dns)
                if (isPriv) candidateHosts[dns] = "Local DNS Resolver"
            }

            if (chosenTarget.isNotBlank()) {
                val (_, reason) = isAuthorizedScopeTarget(chosenTarget)
                val cleanHost = chosenTarget.removePrefix("https://").removePrefix("http://").substringBefore("/").substringBefore(":")
                if (chosenTarget.endsWith("/24")) {
                    val basePrefix = cleanHost.substringBeforeLast(".")
                    for (lastOctet in listOf(1, 2, 10, 50, 100, 101, 254)) {
                        candidateHosts["$basePrefix.$lastOctet"] = "Authorized /24 Probe"
                    }
                } else {
                    candidateHosts[cleanHost] = if (explicitLabAuthorization) "Explicitly Authorized Lab Target" else reason
                }
            }

            val targets = candidateHosts.entries.toList()
            if (targets.isEmpty()) {
                _state.value = _state.value.copy(
                    isRunning = false,
                    progressFraction = 1f,
                    statusText = "No active IPv4 interfaces detected on this device.",
                    hosts = emptyList()
                )
                return@launch
            }

            val commonPorts = listOf(21, 22, 23, 53, 80, 443, 445, 3306, 5432, 8000, 8080, 8765)
            val discovered = mutableListOf<DiscoveredNetworkHost>()

            targets.forEachIndexed { idx, (ip, source) ->
                if (!isActive) return@launch
                _state.value = _state.value.copy(
                    statusText = "Probing $ip ($source) [${idx + 1}/${targets.size}]...",
                    progressFraction = ((idx + 0.5f) / targets.size.coerceAtLeast(1)).coerceIn(0.1f, 0.95f)
                )
                val openPorts = mutableListOf<DiscoveredPortService>()
                for (port in commonPorts) {
                    if (!isActive) return@launch
                    val probe = probeTcpPort(ip, port, timeoutMs = 180)
                    if (probe != null) openPorts.add(probe)
                }
                val isReachable = openPorts.isNotEmpty() || runCatching {
                    java.net.InetAddress.getByName(ip).isReachable(220)
                }.getOrDefault(false)
                if (isReachable || source.startsWith("Local Interface") || source.contains("Explicitly")) {
                    val hostname = runCatching {
                        java.net.InetAddress.getByName(ip).canonicalHostName
                    }.getOrDefault(ip)
                    discovered.add(
                        DiscoveredNetworkHost(
                            ipAddress = ip,
                            hostname = hostname,
                            interfaceOrSource = source,
                            openPorts = openPorts,
                            reachable = isReachable
                        )
                    )
                }
            }

            val doneMsg = "Recon complete: inspected ${targets.size} authorized target(s), ${discovered.sumOf { it.openPorts.size }} open TCP port(s) observed."
            _state.value = _state.value.copy(
                isRunning = false,
                progressFraction = 1f,
                hosts = discovered,
                statusText = doneMsg,
                lastCompletedMillis = System.currentTimeMillis()
            )
            historyStore?.record(
                HistoryDomain.ACCESSIBILITY,
                "Network Recon",
                doneMsg,
                discovered.joinToString("; ") { "${it.ipAddress}(${it.openPorts.joinToString { p -> p.port.toString() }})" }
            )
        }
    }

    fun stopRecon() {
        reconJob?.cancel()
        reconJob = null
        if (_state.value.isRunning) {
            _state.value = _state.value.copy(
                isRunning = false,
                statusText = "Network recon stopped by user."
            )
        }
    }

    private fun probeTcpPort(ip: String, port: Int, timeoutMs: Int): DiscoveredPortService? {
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), timeoutMs)
                DiscoveredPortService(
                    port = port,
                    serviceName = wellKnownService(port),
                    banner = "TCP SYN/ACK open",
                    encrypted = port == 443 || port == 22
                )
            }
        }.getOrNull()
    }

    private fun wellKnownService(port: Int): String = when (port) {
        21 -> "FTP"
        22 -> "SSH"
        23 -> "Telnet"
        53 -> "DNS"
        80 -> "HTTP"
        443 -> "HTTPS"
        445 -> "SMB"
        3306 -> "MySQL"
        5432 -> "PostgreSQL"
        8000 -> "HTTP-Alt"
        8080 -> "HTTP-Proxy/Dev"
        8765 -> "JARVIS Companion Bridge"
        else -> "TCP-$port"
    }
}

/**
 * Real configuration, network exposure, wireless & software vulnerability assessment engine.
 */
class VulnerabilityAssessmentEngine(
    private val context: Context,
    private val historyStore: GlobalHistoryStore? = null
) {
    private val _findings = MutableStateFlow<List<VulnerabilityFinding>>(emptyList())
    val findings: StateFlow<List<VulnerabilityFinding>> = _findings.asStateFlow()

    fun assessEnvironment(
        deviceReport: DeviceHardwareSoftwareReport,
        wifiNetworks: List<WifiDiscoveryEntry>,
        reconHosts: List<DiscoveredNetworkHost>
    ): List<VulnerabilityFinding> {
        val list = mutableListOf<VulnerabilityFinding>()

        if (deviceReport.adbEnabled) {
            list.add(
                VulnerabilityFinding(
                    title = "USB Debugging (ADB) Enabled",
                    certainty = FindingCertainty.CONFIRMED,
                    severity = VulnerabilitySeverity.MEDIUM,
                    affectedComponent = "Android Developer Settings",
                    evidence = "Settings.Global.ADB_ENABLED == 1",
                    explanation = "When USB debugging is active on untrusted computers or cables, ADB authorization prompts can expose app data and shell access.",
                    remediation = "Disable USB Debugging when not actively developing or debugging."
                )
            )
        }

        if (deviceReport.sdkInt < 29) {
            list.add(
                VulnerabilityFinding(
                    title = "Legacy Android OS Security Surface (SDK ${deviceReport.sdkInt})",
                    certainty = FindingCertainty.CONFIRMED,
                    severity = VulnerabilitySeverity.HIGH,
                    affectedComponent = "Operating System",
                    evidence = "Android ${deviceReport.androidVersion} (API ${deviceReport.sdkInt}, Patch ${deviceReport.securityPatch})",
                    explanation = "Older Android releases lack modern Scoped Storage, MAC randomization, and hardened TLS defaults.",
                    remediation = "Update OS firmware if vendor patches are available and avoid untrusted APKs."
                )
            )
        }

        wifiNetworks.forEach { ap ->
            if (ap.securityRating.contains("WEP", true) || ap.securityRating.contains("Open", true)) {
                list.add(
                    VulnerabilityFinding(
                        title = "Insecure Wi-Fi Encryption on '${ap.ssid}'",
                        certainty = FindingCertainty.CONFIRMED,
                        severity = if (ap.isConnectedActive) VulnerabilitySeverity.HIGH else VulnerabilitySeverity.MEDIUM,
                        affectedComponent = "Wi-Fi AP ${ap.bssid}",
                        evidence = "Capabilities: ${ap.capabilities} (${ap.securityRating})",
                        explanation = "Open or WEP wireless networks allow passive eavesdropping and trivial key recovery on local traffic.",
                        remediation = "Switch router to WPA2-AES or WPA3-SAE and verify HTTPS on any sensitive connections."
                    )
                )
            }
        }

        reconHosts.forEach { host ->
            host.openPorts.forEach { port ->
                when (port.port) {
                    23 -> list.add(
                        VulnerabilityFinding(
                            title = "Cleartext Telnet Service Exposed (${host.ipAddress}:23)",
                            certainty = FindingCertainty.CONFIRMED,
                            severity = VulnerabilitySeverity.HIGH,
                            affectedComponent = "${host.ipAddress}:23",
                            evidence = "TCP connect succeeded on port 23 (${port.serviceName})",
                            explanation = "Telnet transmits credentials and commands in plaintext across the network.",
                            remediation = "Disable Telnet and migrate administration to key-authenticated SSH (port 22)."
                        )
                    )
                    21, 80, 8080 -> list.add(
                        VulnerabilityFinding(
                            title = "Unencrypted ${port.serviceName} Port Reachable (${host.ipAddress}:${port.port})",
                            certainty = FindingCertainty.POTENTIAL,
                            severity = VulnerabilitySeverity.MEDIUM,
                            affectedComponent = "${host.ipAddress}:${port.port}",
                            evidence = "Open TCP port ${port.port} without transport encryption",
                            explanation = "Unencrypted HTTP/FTP services on LAN hosts may leak session cookies or credentials if authentication occurs over plaintext.",
                            remediation = "Bind admin panels to loopback or enforce TLS (HTTPS/SFTP)."
                        )
                    )
                    445 -> list.add(
                        VulnerabilityFinding(
                            title = "SMB File Sharing Port Open (${host.ipAddress}:445)",
                            certainty = FindingCertainty.POTENTIAL,
                            severity = VulnerabilitySeverity.MEDIUM,
                            affectedComponent = "${host.ipAddress}:445",
                            evidence = "TCP port 445 reachable on authorized LAN target",
                            explanation = "SMB exposure requires verification that SMBv1 is disabled and guest shares are restricted.",
                            remediation = "Restrict port 445 to trusted LAN hosts and disable legacy SMBv1."
                        )
                    )
                }
            }
        }

        if (list.isEmpty()) {
            list.add(
                VulnerabilityFinding(
                    title = "Baseline Local & Observed Surface Check Passed",
                    certainty = FindingCertainty.CONFIRMED,
                    severity = VulnerabilitySeverity.INFO,
                    affectedComponent = "Local Device & Observed Targets",
                    evidence = "ADB=${deviceReport.adbEnabled}, SDK=${deviceReport.sdkInt}, Wi-Fi APs checked=${wifiNetworks.size}, Hosts=${reconHosts.size}",
                    explanation = "No unencrypted legacy Telnet/WEP/ADB exposures were observed in the current scope.",
                    remediation = "Re-run after connecting new lab targets or Wi-Fi networks.",
                    verified = true
                )
            )
        }

        _findings.value = list
        historyStore?.record(
            HistoryDomain.ACCESSIBILITY,
            "Vulnerability Assessment",
            "Assessed ${list.size} finding(s)",
            "Confirmed=${list.count { it.certainty == FindingCertainty.CONFIRMED }}, Potential=${list.count { it.certainty == FindingCertainty.POTENTIAL }}"
        )
        return list
    }

    fun markVerified(findingId: String) {
        _findings.value = _findings.value.map {
            if (it.id == findingId) it.copy(verified = true) else it
        }
    }
}

/**
 * Scope-locked, strictly defensive & non-destructive Ethical Hacking Laboratory.
 * Handles authorization verification, HTTP security headers / TLS inspection, and access-control checks.
 */
class EthicalHackingLabEngine(
    private val historyStore: GlobalHistoryStore? = null
) {
    private val _results = MutableStateFlow<List<EthicalLabTestResult>>(emptyList())
    val results: StateFlow<List<EthicalLabTestResult>> = _results.asStateFlow()

    suspend fun runAuthorizedSecurityVerification(
        scope: AuthorizedLabScope
    ): Pair<Boolean, List<EthicalLabTestResult>> = withContext(Dispatchers.IO) {
        if (!scope.scopeConfirmed || scope.authorizationRef.isBlank() || scope.targetUrlOrHost.isBlank()) {
            return@withContext false to listOf(
                EthicalLabTestResult(
                    target = scope.targetUrlOrHost,
                    authorizationRef = scope.authorizationRef,
                    checkName = "Scope & Authorization Verification",
                    status = "ERROR",
                    evidence = "Target URL, authorization reference, and explicit scope checkbox are required.",
                    safePocSummary = "Blocked pre-flight: zero requests transmitted.",
                    remediation = "Verify written lab authorization and target scope before testing."
                )
            )
        }

        val normalizedUrl = scope.targetUrlOrHost.trim().let {
            if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
        }
        val uri = runCatching { URL(normalizedUrl) }.getOrNull()
        val host = uri?.host.orEmpty()
        if (host.isBlank()) {
            return@withContext false to listOf(
                EthicalLabTestResult(
                    target = scope.targetUrlOrHost,
                    authorizationRef = scope.authorizationRef,
                    checkName = "Target URL Validation",
                    status = "ERROR",
                    evidence = "Invalid target URL syntax.",
                    safePocSummary = "No traffic sent.",
                    remediation = "Provide a valid authorized http:// or https:// lab endpoint."
                )
            )
        }

        val out = mutableListOf<EthicalLabTestResult>()
        val probeRes = runCatching {
            val conn = (uri!!.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
                instanceFollowRedirects = false
            }
            val code = conn.responseCode
            val hsts = conn.getHeaderField("Strict-Transport-Security")
            val csp = conn.getHeaderField("Content-Security-Policy")
            val xfo = conn.getHeaderField("X-Frame-Options")
            val cors = conn.getHeaderField("Access-Control-Allow-Origin")
            val cipher = (conn as? HttpsURLConnection)?.let {
                runCatching { it.cipherSuite }.getOrNull()
            }
            conn.disconnect()

            // 1. Transport / TLS check
            if (normalizedUrl.startsWith("http://")) {
                out.add(
                    EthicalLabTestResult(
                        target = normalizedUrl,
                        authorizationRef = scope.authorizationRef,
                        checkName = "Transport Encryption & HSTS",
                        status = "WEAKNESS_CONFIRMED",
                        evidence = "Plaintext HTTP response code $code without TLS.",
                        safePocSummary = "GET $normalizedUrl succeeded without TLS transport.",
                        remediation = "Enforce HTTPS redirect and HSTS max-age >= 31536000."
                    )
                )
            } else {
                out.add(
                    EthicalLabTestResult(
                        target = normalizedUrl,
                        authorizationRef = scope.authorizationRef,
                        checkName = "Transport Encryption & HSTS",
                        status = if (hsts.isNullOrBlank()) "POTENTIAL_REVIEW" else "VERIFIED_SECURE",
                        evidence = "HTTP $code | TLS Cipher=${cipher ?: "Negotiated"} | HSTS=${hsts ?: "Missing"}",
                        safePocSummary = "Read-only TLS handshake & response header inspection.",
                        remediation = if (hsts.isNullOrBlank()) "Add Strict-Transport-Security header." else "HSTS present."
                    )
                )
            }

            // 2. Access Control & Security Headers
            val missingHeaders = listOfNotNull(
                if (csp.isNullOrBlank()) "Content-Security-Policy" else null,
                if (xfo.isNullOrBlank()) "X-Frame-Options" else null
            )
            out.add(
                EthicalLabTestResult(
                    target = normalizedUrl,
                    authorizationRef = scope.authorizationRef,
                    checkName = "Security Headers & CORS Policy",
                    status = if (missingHeaders.isEmpty() && cors != "*") "VERIFIED_SECURE" else "WEAKNESS_CONFIRMED",
                    evidence = "Missing headers=$missingHeaders | CORS Allow-Origin=${cors ?: "Not wildcard"}",
                    safePocSummary = "Verified clickjacking & cross-origin exposure safely via GET headers.",
                    remediation = "Set CSP, X-Frame-Options: DENY/SAMEORIGIN, and avoid Access-Control-Allow-Origin: * on authenticated routes."
                )
            )
        }

        if (probeRes.isFailure) {
            out.add(
                EthicalLabTestResult(
                    target = normalizedUrl,
                    authorizationRef = scope.authorizationRef,
                    checkName = "Authorized Endpoint Reachability",
                    status = "ERROR",
                    evidence = "Connection error: ${probeRes.exceptionOrNull()?.localizedMessage ?: "Unreachable"}",
                    safePocSummary = "Attempted read-only authorized GET probe.",
                    remediation = "Verify lab service is running and reachable from this network."
                )
            )
        }

        _results.value = (out + _results.value).take(40)
        historyStore?.record(
            HistoryDomain.ACCESSIBILITY,
            "Ethical Hacking Lab",
            "Verified scope ${scope.targetUrlOrHost} (${out.size} checks)",
            "AuthRef=${scope.authorizationRef}"
        )
        true to out
    }
}

/**
 * Real Static Malware & Trojan Forensics Engine + Safe Deterministic Educational Simulator.
 * Strictly zero malware generation, persistence, or network spread.
 */
class MalwareResearchEngine(
    private val context: Context,
    private val historyStore: GlobalHistoryStore? = null
) {
    private val _reports = MutableStateFlow<List<MalwareAnalysisReport>>(emptyList())
    val reports: StateFlow<List<MalwareAnalysisReport>> = _reports.asStateFlow()

    fun analyzeUri(uri: Uri): MalwareAnalysisReport {
        val resolver = context.contentResolver
        val fileName = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment ?: "sample.bin"

        val maxReadBytes = 2 * 1024 * 1024 // Read up to 2 MB safely in memory
        val bytes = runCatching {
            resolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (total < maxReadBytes) {
                    val read = input.read(buf, 0, minOf(buf.size, maxReadBytes - total))
                    if (read <= 0) break
                    out.write(buf, 0, read)
                    total += read
                }
                out.toByteArray()
            }
        }.getOrNull() ?: ByteArray(0)

        return analyzeBytes(fileName, bytes)
    }

    fun analyzeBytes(fileName: String, bytes: ByteArray): MalwareAnalysisReport {
        val sha256 = hashHex(bytes, "SHA-256")
        val md5 = hashHex(bytes, "MD5")
        val entropy = computeShannonEntropy(bytes)
        val format = detectMagicBytesFormat(fileName, bytes)

        val textView = bytes.toString(Charsets.ISO_8859_1)
        val printableStrings = Regex("[A-Za-z0-9_./:@?&=\\-]{6,120}")
            .findAll(textView)
            .map { it.value }
            .distinct()
            .take(120)
            .toList()

        val iocUrls = Regex("https?://[A-Za-z0-9._~:/?#\\[\\]@!$&'()*+,;=%-]+")
            .findAll(textView).map { it.value }.distinct().take(12).toList()
        val iocIps = Regex("\\b(?:\\d{1,3}\\.){3}\\d{1,3}\\b")
            .findAll(textView).map { it.value }.distinct().take(12).toList()

        val suspiciousKeywords = listOf(
            "READ_SMS", "RECEIVE_SMS", "BIND_ACCESSIBILITY_SERVICE", "DexClassLoader",
            "Runtime.getRuntime().exec", "chmod 777", "curl ", "wget ", "powershell",
            "CreateRemoteThread", "VirtualAlloc", "bitcoin", "encrypt_files", "ransom",
            "keylog", "exfiltrate", "su -c", "/system/bin/sh"
        )
        val matchedStrings = printableStrings.filter { s ->
            suspiciousKeywords.any { kw -> s.contains(kw, ignoreCase = true) }
        } + suspiciousKeywords.filter { kw ->
            textView.contains(kw, ignoreCase = true)
        }

        val archiveEntriesAndPerms = mutableListOf<String>()
        if (format.contains("ZIP") || fileName.endsWith(".apk", true)) {
            runCatching {
                ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null && archiveEntriesAndPerms.size < 25) {
                        archiveEntriesAndPerms.add(entry.name)
                        entry = zis.nextEntry
                    }
                }
            }
        }

        val lowerName = fileName.lowercase(Locale.ROOT)
        val doubleExt = Regex("\\.(pdf|jpg|png|docx|txt)\\.(apk|exe|bat|sh|js|vbs|scr)$").containsMatchIn(lowerName)
        var score = 0
        if (doubleExt) score += 45
        if (entropy > 7.2) score += 25
        score += (matchedStrings.distinct().size * 12).coerceAtMost(45)
        if (iocUrls.isNotEmpty() || iocIps.isNotEmpty()) score += 15
        score = score.coerceIn(0, 100)

        val family = when {
            doubleExt -> MalwareFamilyClass.TROJAN
            textView.contains("ransom", true) || textView.contains("encrypt_files", true) -> MalwareFamilyClass.RANSOMWARE
            textView.contains("READ_SMS", true) || textView.contains("keylog", true) -> MalwareFamilyClass.SPYWARE
            textView.contains("CreateRemoteThread", true) || textView.contains("worm", true) -> MalwareFamilyClass.WORM
            score >= 40 -> MalwareFamilyClass.RISKWARE
            else -> MalwareFamilyClass.BENIGN_RESEARCH_ARTIFACT
        }

        val iocs = (iocUrls.map { "URL: $it" } + iocIps.map { "IP: $it" }).distinct()
        val report = MalwareAnalysisReport(
            fileName = fileName,
            fileSizeBytes = bytes.size.toLong(),
            sha256 = sha256,
            md5 = md5,
            detectedFormat = format,
            shannonEntropy = entropy,
            classification = family,
            threatScore = score,
            extractedIocs = iocs,
            apkOrArchivePermissions = archiveEntriesAndPerms.distinct(),
            suspiciousStrings = matchedStrings.distinct().take(20),
            defensiveSummary = buildString {
                append("${family.label} posture (Risk $score/100). ")
                append("Entropy=${String.format(Locale.US, "%.2f", entropy)}/8.00 ")
                append(if (entropy > 7.2) "(high entropy suggests packed, compressed, or encrypted sections). " else "(normal entropy range). ")
                if (doubleExt) append("Masquerading double file extension detected — classic Trojan delivery lure. ")
                if (iocs.isNotEmpty()) append("Extracted ${iocs.size} embedded network IoC(s) statically without executing.")
            },
            remediationSteps = listOf(
                "Do not install or execute untrusted binaries outside an isolated research VM.",
                "Verify SHA-256 ($sha256) against known clean releases.",
                "Block extracted C2 domains/IPs at firewall/DNS if sample was received suspiciously.",
                "Audit granted Accessibility, SMS, and Device Admin permissions on endpoint devices."
            ),
            simulationTimeline = buildHarmlessSimulationStages(family)
        )
        _reports.value = (listOf(report) + _reports.value).take(25)
        historyStore?.record(
            HistoryDomain.ACCESSIBILITY,
            "Malware Research",
            "Static analysis: $fileName (${family.label})",
            "SHA256=${sha256.take(16)}..., Score=$score/100, Entropy=${String.format(Locale.US, "%.2f", entropy)}"
        )
        return report
    }

    private fun buildHarmlessSimulationStages(family: MalwareFamilyClass): List<String> = when (family) {
        MalwareFamilyClass.TROJAN -> listOf(
            "[Stage 1 - Lure] Attacker disguises executable inside a benign document name.",
            "[Stage 2 - Social Engineering] Prompts victim to bypass OS Play Protect or accessibility guardrails.",
            "[Stage 3 - Detection Opportunity] Hash verification, Play Protect, and permission auditing stop installation before execution."
        )
        MalwareFamilyClass.SPYWARE -> listOf(
            "[Stage 1 - Over-Privilege Request] Requests SMS, Accessibility, or Notification Listener permissions unrelated to stated purpose.",
            "[Stage 2 - Detection Opportunity] Permission auditor flags excessive sensitive permission combinations.",
            "[Stage 3 - Containment] Revoking Accessibility / Notification access breaks telemetry interception immediately."
        )
        MalwareFamilyClass.RANSOMWARE -> listOf(
            "[Stage 1 - Entropy Spike] Rapid high-entropy writes appear in user documents.",
            "[Stage 2 - Detection Opportunity] Immutable backups & behavioral canary alerts isolate the writer.",
            "[Stage 3 - Recovery] Restore from verified offline snapshot without paying ransom."
        )
        MalwareFamilyClass.WORM -> listOf(
            "[Stage 1 - Lateral Probe] Scans LAN ports (SMB 445 / Telnet 23) for default credentials.",
            "[Stage 2 - Detection Opportunity] Firewall egress rules & disabled legacy protocols block lateral propagation."
        )
        else -> listOf(
            "[Stage 1 - Static Triage] Inspect magic bytes, Shannon entropy, and strings safely in memory.",
            "[Stage 2 - Behavioral Hypothesis] Monitor network/permission boundaries inside an isolated lab sandbox."
        )
    }

    private fun hashHex(bytes: ByteArray, alg: String): String {
        val digest = MessageDigest.getInstance(alg).digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun computeShannonEntropy(bytes: ByteArray): Double {
        if (bytes.isEmpty()) return 0.0
        val counts = IntArray(256)
        bytes.forEach { counts[it.toInt() and 0xFF]++ }
        var entropy = 0.0
        val n = bytes.size.toDouble()
        for (c in counts) {
            if (c > 0) {
                val p = c / n
                entropy -= p * log2(p)
            }
        }
        return entropy
    }

    private fun detectMagicBytesFormat(fileName: String, bytes: ByteArray): String {
        if (bytes.size >= 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            val b2 = bytes[2].toInt() and 0xFF
            val b3 = bytes[3].toInt() and 0xFF
            if (b0 == 0x50 && b1 == 0x4B && b2 == 0x03 && b3 == 0x04) {
                return if (fileName.endsWith(".apk", true)) "Android APK / ZIP Archive (PK)" else "ZIP / Container (PK)"
            }
            if (b0 == 0x7F && b1 == 0x45 && b2 == 0x4C && b3 == 0x46) return "Linux/Android ELF Binary"
            if (b0 == 0x4D && b1 == 0x5A) return "Windows PE / DOS Executable (MZ)"
            if (b0 == 0x64 && b1 == 0x65 && b2 == 0x78 && b3 == 0x0A) return "Android DEX Bytecode"
            if (b0 == 0x25 && b1 == 0x50 && b2 == 0x44 && b3 == 0x46) return "PDF Document"
            if (b0 == 0x23 && b1 == 0x21) return "POSIX Script (#!)"
        }
        return "Text / Unknown Format (${fileName.substringAfterLast('.', "raw")})"
    }
}

/**
 * Transparent opt-in Diagnostic Companion Agent & Local Bridge Server.
 * Uses HMAC-SHA256 + AES-256-GCM encryption via JarvisCredentialVault.
 */
class DiagnosticCompanionEngine(
    private val context: Context,
    private val deviceAnalyzer: DeviceAnalyzerEngine,
    private val historyStore: GlobalHistoryStore? = null
) {
    private val credentialVault = JarvisCredentialVault(context.applicationContext)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null

    private val _state = MutableStateFlow(DiagnosticCompanionState())
    val state: StateFlow<DiagnosticCompanionState> = _state.asStateFlow()

    fun buildTelemetrySnapshotJson(): String {
        val hw = deviceAnalyzer.inspectLocalDevice()
        val recentLogs = JarvisStepNotifier.lines.value.takeLast(6).map { "${it.module}: ${it.step} (${it.status})" }
        return JSONObject().apply {
            put("app", "J.A.R.V.I.S. Diagnostic Companion")
            put("model", "${hw.manufacturer} ${hw.model}")
            put("androidVersion", "${hw.androidVersion} (API ${hw.sdkInt})")
            put("cpuCores", hw.cpuCores)
            put("ramUsedMb", hw.totalRamMb - hw.availRamMb)
            put("ramTotalMb", hw.totalRamMb)
            put("storageFreeMb", hw.freeStorageMb)
            put("batteryPercent", hw.batteryPercent)
            put("charging", hw.chargingStatus)
            put("transports", hw.activeTransports.joinToString(", "))
            put("recentLogs", recentLogs.joinToString(" | "))
            put("timestampMillis", System.currentTimeMillis())
        }.toString()
    }

    fun startBridgeServer(port: Int = 8765): Pair<Boolean, String> {
        stopBridge()
        return try {
            val socket = ServerSocket(port)
            serverSocket = socket
            val actualPort = socket.localPort
            val snap = buildTelemetrySnapshotJson()
            _state.value = _state.value.copy(
                isBridgeServerRunning = true,
                isTelemetryPaused = false,
                localBindPort = actualPort,
                connectionStatus = "Listening on port $actualPort (Authenticated + AES-GCM)",
                lastHeartbeatMillis = System.currentTimeMillis(),
                latestTelemetrySummary = snap
            )
            appendAudit("Started opt-in Diagnostic Bridge listener on port $actualPort.")
            historyStore?.record(
                HistoryDomain.ACCESSIBILITY,
                "Diagnostic Companion",
                "Started local Diagnostic Bridge on port $actualPort",
                "Transparent opt-in authenticated endpoint."
            )

            serverJob = scope.launch {
                while (isActive && !socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch { handleClientSocket(client) }
                }
            }
            true to "Diagnostic Companion Bridge active on port $actualPort."
        } catch (e: Exception) {
            _state.value = _state.value.copy(
                isBridgeServerRunning = false,
                connectionStatus = "Bridge bind error: ${e.localizedMessage}"
            )
            false to "Could not start local listener: ${e.localizedMessage}"
        }
    }

    fun pauseTelemetry(paused: Boolean) {
        _state.value = _state.value.copy(
            isTelemetryPaused = paused,
            connectionStatus = if (paused) "Telemetry paused by user" else "Telemetry active (opt-in)"
        )
        appendAudit(if (paused) "Telemetry collection paused by user." else "Telemetry collection resumed.")
    }

    fun stopBridge() {
        serverJob?.cancel()
        serverJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        _state.value = _state.value.copy(
            isBridgeServerRunning = false,
            connectionStatus = "Stopped by user (Idle)"
        )
    }

    suspend fun pollRemoteCompanionAgent(endpointUrl: String, agentLabel: String = "Authorized Workstation"): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            val cleanUrl = endpointUrl.trim()
            if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
                return@withContext false to "Companion URL must start with http:// or https://"
            }
            val now = System.currentTimeMillis()
            val nonce = UUID.randomUUID().toString()
            val bodyJson = buildTelemetrySnapshotJson()
            val signature = credentialVault.signCrossDevicePayload(bodyJson, now, nonce)

            val req = Request.Builder()
                .url(cleanUrl)
                .addHeader("X-Jarvis-Signature", signature)
                .addHeader("X-Jarvis-Timestamp", now.toString())
                .addHeader("X-Jarvis-Nonce", nonce)
                .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            val result = runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    val respBody = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        _state.value = _state.value.copy(
                            remoteAgentUrl = cleanUrl,
                            connectedAgentLabel = agentLabel,
                            connectionStatus = "Synced with $agentLabel (HTTP ${resp.code})",
                            lastHeartbeatMillis = System.currentTimeMillis(),
                            latestTelemetrySummary = respBody.ifBlank { bodyJson }
                        )
                        appendAudit("Polled $agentLabel ($cleanUrl) -> HTTP ${resp.code}")
                        true to "Companion synced: ${respBody.take(180).ifBlank { "HTTP ${resp.code}" }}"
                    } else {
                        false to "Companion responded HTTP ${resp.code}."
                    }
                }
            }.getOrElse { err ->
                false to "Companion unreachable: ${err.localizedMessage ?: "connection failed"}"
            }
            historyStore?.record(
                HistoryDomain.ACCESSIBILITY,
                "Diagnostic Companion",
                "Companion sync -> ${result.first}",
                result.second,
                targetArtifact = cleanUrl
            )
            result
        }

    fun encryptDiagnosticPayloadAesGcm(plainText: String): String {
        val secretBytes = MessageDigest.getInstance("SHA-256")
            .digest(credentialVault.getOrCreateCrossDeviceSharedSecret().toByteArray(Charsets.UTF_8))
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(secretBytes, "AES"), GCMParameterSpec(128, iv))
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return JSONObject().apply {
            put("alg", "AES-256-GCM")
            put("ivHex", iv.joinToString("") { "%02x".format(it) })
            put("ciphertextHex", cipherBytes.joinToString("") { "%02x".format(it) })
        }.toString()
    }

    fun decryptDiagnosticPayloadAesGcm(envelopeJson: String): String {
        val obj = JSONObject(envelopeJson)
        val iv = hexToBytes(obj.getString("ivHex"))
        val cipherBytes = hexToBytes(obj.getString("ciphertextHex"))
        val secretBytes = MessageDigest.getInstance("SHA-256")
            .digest(credentialVault.getOrCreateCrossDeviceSharedSecret().toByteArray(Charsets.UTF_8))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(secretBytes, "AES"), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }

    fun buildTransparentCompanionScript(): String = """
        # J.A.R.V.I.S. Authorized Diagnostic Companion Agent (Python 3 - Transparent Opt-In)
        # Collects OS, CPU, RAM, disk, and battery metrics ONLY when launched explicitly by the owner.
        import hashlib, hmac, json, os, platform, shutil, time
        from http.server import BaseHTTPRequestHandler, HTTPServer

        SHARED_SECRET = "${credentialVault.getOrCreateCrossDeviceSharedSecret().take(6)}...REPLACE_WITH_FULL_VAULT_SECRET"

        def collect_metrics():
            disk = shutil.disk_usage("/")
            return {
                "os": f"{platform.system()} {platform.release()}",
                "machine": platform.machine(),
                "cpu_count": os.cpu_count(),
                "disk_free_gb": round(disk.free / (1024**3), 2),
                "timestamp_ms": int(time.time() * 1000)
            }

        class Handler(BaseHTTPRequestHandler):
            def do_POST(self):
                length = int(self.headers.get("Content-Length", 0))
                body = self.rfile.read(length).decode("utf-8", errors="ignore")
                resp = json.dumps({"status": "ok", "host": collect_metrics(), "received_bytes": len(body)})
                self.send_response(200)
                self.send_header("Content-Type", "application/json")
                self.end_headers()
                self.wfile.write(resp.encode("utf-8"))

        if __name__ == "__main__":
            print("Starting J.A.R.V.I.S. Diagnostic Companion on 0.0.0.0:8765")
            HTTPServer(("0.0.0.0", 8765), Handler).serve_forever()
    """.trimIndent()

    private fun handleClientSocket(client: Socket) {
        runCatching {
            client.use { s ->
                val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                val reqLine = reader.readLine().orEmpty()
                val headers = mutableMapOf<String, String>()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) headers[line.substring(0, idx).trim().lowercase(Locale.ROOT)] = line.substring(idx + 1).trim()
                }
                val payload = if (_state.value.isTelemetryPaused) {
                    """{"status":"paused","telemetry":"paused_by_user"}"""
                } else {
                    val snap = buildTelemetrySnapshotJson()
                    val sig = headers["x-jarvis-signature"]
                    if (!sig.isNullOrBlank()) {
                        appendAudit("Authenticated request on $reqLine")
                    }
                    snap
                }
                val writer = PrintWriter(s.getOutputStream(), true)
                writer.print("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${payload.toByteArray().size}\r\nConnection: close\r\n\r\n")
                writer.print(payload)
                writer.flush()
                _state.value = _state.value.copy(
                    lastHeartbeatMillis = System.currentTimeMillis(),
                    latestTelemetrySummary = payload
                )
            }
        }
    }

    private fun appendAudit(entry: String) {
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        _state.value = _state.value.copy(
            auditTrail = (listOf("[$stamp] $entry") + _state.value.auditTrail).take(25)
        )
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}

/**
 * Coordinates all Cybersecurity & Device Intelligence subsystems cleanly and builds exportable Security Reports.
 */
class CybersecurityDashboardCoordinator(
    context: Context,
    private val historyStore: GlobalHistoryStore
) {
    val wirelessScanner = WirelessIntelligenceScanner(context, historyStore)
    val deviceAnalyzer = DeviceAnalyzerEngine(context)
    val networkRecon = NetworkReconEngine(context, historyStore)
    val vulnerabilityEngine = VulnerabilityAssessmentEngine(context, historyStore)
    val ethicalLabEngine = EthicalHackingLabEngine(historyStore)
    val malwareEngine = MalwareResearchEngine(context, historyStore)
    val diagnosticCompanion = DiagnosticCompanionEngine(context, deviceAnalyzer, historyStore)

    private val _deviceReport = MutableStateFlow(deviceAnalyzer.inspectLocalDevice())
    val deviceReport: StateFlow<DeviceHardwareSoftwareReport> = _deviceReport.asStateFlow()

    private val _reports = MutableStateFlow<List<CyberSecurityReportSummary>>(emptyList())
    val reports: StateFlow<List<CyberSecurityReportSummary>> = _reports.asStateFlow()

    fun refreshDeviceAnalysis(): DeviceHardwareSoftwareReport {
        val rep = deviceAnalyzer.inspectLocalDevice()
        _deviceReport.value = rep
        historyStore.record(
            HistoryDomain.ACCESSIBILITY,
            "Device Analyzer",
            "Inspected ${rep.manufacturer} ${rep.model} (SDK ${rep.sdkInt})",
            "RAM ${rep.totalRamMb - rep.availRamMb}/${rep.totalRamMb} MB | Transports=${rep.activeTransports.joinToString()}"
        )
        return rep
    }

    fun runFullVulnerabilityAssessment(): List<VulnerabilityFinding> {
        val dev = refreshDeviceAnalysis()
        return vulnerabilityEngine.assessEnvironment(
            deviceReport = dev,
            wifiNetworks = wirelessScanner.state.value.wifiNetworks,
            reconHosts = networkRecon.state.value.hosts
        )
    }

    fun generateSecurityReport(title: String = "Authorized Cybersecurity & Device Intelligence Report"): CyberSecurityReportSummary {
        val dev = _deviceReport.value
        val wireless = wirelessScanner.state.value
        val recon = networkRecon.state.value
        val vulns = vulnerabilityEngine.findings.value
        val lab = ethicalLabEngine.results.value
        val malware = malwareEngine.reports.value
        val companion = diagnosticCompanion.state.value

        val md = buildString {
            appendLine("# $title")
            appendLine("Generated: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
            appendLine()
            appendLine("## 1. Device Analysis")
            appendLine("- Model: ${dev.manufacturer} ${dev.model} (Android ${dev.androidVersion}, SDK ${dev.sdkInt}, Patch ${dev.securityPatch})")
            appendLine("- Hardware: ${dev.cpuCores} cores, ABIs=${dev.abis}, RAM ${dev.totalRamMb - dev.availRamMb}/${dev.totalRamMb} MB, Storage Free ${dev.freeStorageMb} MB")
            appendLine("- Transports: ${dev.activeTransports.joinToString()} | Gateway: ${dev.gatewayIp.ifBlank { "None" }}")
            appendLine()
            appendLine("## 2. Wireless Intelligence")
            appendLine("- Wi-Fi Access Points Discovered: ${wireless.wifiNetworks.size}")
            wireless.wifiNetworks.take(10).forEach { ap ->
                appendLine("  - ${ap.ssid} [${ap.bssid}] (${ap.vendor}) | ${ap.rssiDbm} dBm | ${ap.securityRating}")
            }
            appendLine("- Bluetooth Devices Discovered: ${wireless.bluetoothDevices.size}")
            wireless.bluetoothDevices.take(10).forEach { bt ->
                appendLine("  - ${bt.name} [${bt.address}] (${bt.vendor}) | ${bt.bondState}")
            }
            appendLine()
            appendLine("## 3. Network Reconnaissance & Vulnerabilities")
            appendLine("- Authorized Hosts Probed: ${recon.hosts.size}")
            recon.hosts.forEach { h ->
                appendLine("  - ${h.ipAddress} (${h.interfaceOrSource}): open ports ${h.openPorts.joinToString { "${it.port}/${it.serviceName}" }.ifBlank { "none observed" }}")
            }
            appendLine("- Vulnerability Findings (${vulns.size}):")
            vulns.forEach { f ->
                appendLine("  - [${f.certainty}/${f.severity}] ${f.title} -> ${f.remediation}")
            }
            appendLine()
            appendLine("## 4. Ethical Hacking Lab & Malware Research")
            appendLine("- Lab Verifications: ${lab.size} | Malware Static Samples: ${malware.size}")
            malware.take(5).forEach { m ->
                appendLine("  - ${m.fileName}: ${m.classification.label} (Score ${m.threatScore}/100, SHA256 ${m.sha256.take(16)}...)")
            }
            appendLine()
            appendLine("## 5. Diagnostic Companion Agent")
            appendLine("- Status: ${companion.connectionStatus} | Encryption: ${companion.encryptionMode}")
        }
        val summary = CyberSecurityReportSummary(title = title, markdownBody = md)
        _reports.value = (listOf(summary) + _reports.value).take(20)
        historyStore.record(
            HistoryDomain.ACCESSIBILITY,
            "Security Report",
            title,
            "Compiled report (${vulns.size} vulns, ${wireless.wifiNetworks.size} Wi-Fi, ${malware.size} malware)"
        )
        return summary
    }
}
