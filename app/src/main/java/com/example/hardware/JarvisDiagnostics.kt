package com.example.hardware

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.speech.SpeechRecognizer
import com.example.model.DiagnosticCheckItem
import com.example.model.DiagnosticReport
import com.example.model.SupabaseConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class JarvisDiagnostics(
    private val context: Context,
    private val permissionManager: JarvisPermissionManager,
    private val speechManager: JarvisSpeechManager
) {
    fun runFullCheck(supabaseConfig: SupabaseConfig): DiagnosticReport {
        val checks = mutableListOf<DiagnosticCheckItem>()

        // 1. Microphone Permission
        val micOk = permissionManager.isMicGranted()
        checks.add(
            DiagnosticCheckItem(
                name = "Microphone Permission (RECORD_AUDIO)",
                category = "Voice",
                passed = micOk,
                detail = if (micOk) "Granted — voice listening permitted." else "DENIED — Jarvis cannot hear speech until granted once.",
                actionHint = if (micOk) "" else "Grant Permissions"
            )
        )

        // 2. Android SpeechRecognizer Engine
        val srAvailable = SpeechRecognizer.isRecognitionAvailable(context)
        val lastSrErr = speechManager.lastDiagnosticError.value
        checks.add(
            DiagnosticCheckItem(
                name = "Speech-to-Text Engine (SpeechRecognizer)",
                category = "Voice",
                passed = srAvailable && lastSrErr == null,
                detail = when {
                    !srAvailable -> "No system speech service installed (Google App / Speech Services by Google required)."
                    lastSrErr != null -> "Service installed, last error: $lastSrErr"
                    else -> "Available & healthy (auto locale fallback enabled)."
                },
                actionHint = if (!srAvailable) "Open Play Store: Speech Services" else ""
            )
        )

        // 3. Text-to-Speech (TTS)
        val ttsOk = speechManager.isTtsReady()
        checks.add(
            DiagnosticCheckItem(
                name = "Text-to-Speech Voice (TTS)",
                category = "Voice",
                passed = ttsOk,
                detail = if (ttsOk) "Initialized & ready to speak replies aloud." else "Not ready yet or TTS voice engine missing."
            )
        )

        // 4. Background Wake Word Service
        val bgActive = JarvisBackgroundService.isServiceRunning
        val bgErr = JarvisBackgroundService.lastErrorNote
        checks.add(
            DiagnosticCheckItem(
                name = "Background Always-Listening Service",
                category = "Background",
                passed = bgActive && bgErr == null,
                detail = when {
                    bgErr != null -> "Issue: $bgErr"
                    bgActive -> "Running in foreground with wake-word loop."
                    else -> "Currently OFF — toggle Always Listening ON in Controls."
                },
                actionHint = if (!bgActive) "Enable Always Listening" else ""
            )
        )

        // 5. Battery Optimization
        val batExempt = permissionManager.isBatteryOptimizationIgnored()
        checks.add(
            DiagnosticCheckItem(
                name = "Battery Optimization Exemption",
                category = "Background",
                passed = batExempt,
                detail = if (batExempt) "Unrestricted — OS won't kill Jarvis in background." else "Restricted — OEM battery saver may kill background voice.",
                actionHint = if (!batExempt) "Disable Battery Opt" else ""
            )
        )

        // 6. Ephemeral Siri Wake HUD Permission
        val overlayOk = permissionManager.isOverlayGranted()
        checks.add(
            DiagnosticCheckItem(
                name = "Siri-Style Wake HUD Overlay (No Persistent Icon)",
                category = "Everywhere",
                passed = overlayOk,
                detail = if (overlayOk) "Granted — Ephemeral wake card shows briefly only when calling 'Jarvis'." else "Optional — allow Display Over Other Apps for pop-up Siri wake prompt over other apps.",
                actionHint = if (!overlayOk) "Allow Overlay" else ""
            )
        )

        // 7. Notification Listener (WhatsApp + OPay + Scam Guard)
        val notifListenerOk = permissionManager.isNotificationListenerEnabled()
        checks.add(
            DiagnosticCheckItem(
                name = "Notification Access (WhatsApp / OPay / Scam Guard)",
                category = "Watcher",
                passed = notifListenerOk,
                detail = if (notifListenerOk) "Connected & monitoring incoming alerts." else "Not enabled in Android Settings > Notification Access.",
                actionHint = if (!notifListenerOk) "Enable Notif Access" else ""
            )
        )

        // 8. Accessibility Service (In-App Clicks & Screen Text)
        val accOk = permissionManager.isAccessibilityServiceEnabled()
        checks.add(
            DiagnosticCheckItem(
                name = "Accessibility Service (Deep App Control)",
                category = "Control",
                passed = accOk,
                detail = if (accOk) "Connected — can read screens & tap buttons in other apps." else "Not enabled in Settings > Accessibility > JARVIS.",
                actionHint = if (!accOk) "Enable Accessibility" else ""
            )
        )

        // 9. Call Butler Screening Role
        val callOk = permissionManager.isCallScreeningHeld()
        checks.add(
            DiagnosticCheckItem(
                name = "Call Butler Screening Service",
                category = "Calls",
                passed = callOk,
                detail = if (callOk) "Default Call Screening active for class silencing." else "Set JARVIS as Call Screening / Caller ID app in Default Apps.",
                actionHint = if (!callOk) "Set Call Screening" else ""
            )
        )

        // 10. ADB Write Secure Settings (Direct Data/Hotspot toggle)
        val adbOk = permissionManager.isWriteSecureSettingsGranted()
        checks.add(
            DiagnosticCheckItem(
                name = "Mobile Data Direct Toggle (WRITE_SECURE_SETTINGS)",
                category = "Hardware",
                passed = adbOk,
                detail = if (adbOk) "ADB permission granted — direct data toggling unlocked." else "Blocked by Android (1-click Settings fallback active until 1-time ADB command).",
                actionHint = if (!adbOk) "View ADB Command" else ""
            )
        )

        // 11. CameraX Vision Permission
        val camOk = permissionManager.isCameraGranted()
        checks.add(
            DiagnosticCheckItem(
                name = "Camera Permission (Notes & CameraX Vision)",
                category = "Vision",
                passed = camOk,
                detail = if (camOk) "Granted." else "Not granted — tap Allow when snapping notes.",
                actionHint = if (!camOk) "Grant Camera" else ""
            )
        )

        // 12. Internet + Local Storage
        val netOk = isInternetConnected()
        val storageOk = runCatching {
            val probe = File(context.filesDir, "jarvis_pdfs").apply { mkdirs() }
            probe.canWrite()
        }.getOrDefault(false)
        checks.add(
            DiagnosticCheckItem(
                name = "Network Connectivity & PDF/Creation Storage",
                category = "Core",
                passed = netOk && storageOk,
                detail = "Internet=${if (netOk) "Online" else "Offline"} • Storage=${if (storageOk) "Writable" else "Error"} • Supabase=${if (supabaseConfig.isConnected) "Configured" else "Local+Firebase"}"
            )
        )

        val stamp = SimpleDateFormat("dd MMM yyyy, h:mm:ss a", Locale.US).format(Date())
        return DiagnosticReport(generatedAtLabel = stamp, checks = checks)
    }

    private fun isInternetConnected(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }
}
