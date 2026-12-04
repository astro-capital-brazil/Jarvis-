package com.example.intelligence

import com.example.data.JarvisMemoryManager
import com.example.hardware.JarvisBackgroundService
import com.example.hardware.JarvisPermissionManager
import com.example.hardware.JarvisSpeechManager
import com.example.model.DiagnosticCheckItem
import com.google.firebase.FirebaseApp

/**
 * Self-Diagnostic Engine evaluating live truth across AI backend, device capabilities,
 * discovered apps, memory store, AutonomyLevel, background service, and ExecutionMonitor failures.
 */
object SelfDiagnosticEngine {

    fun buildIntelligenceChecks(
        devicePort: JarvisDevicePort,
        executionMonitor: ExecutionMonitor,
        learningEngine: AdaptiveLearningEngine,
        memoryManager: JarvisMemoryManager,
        speechManager: JarvisSpeechManager,
        permissionManager: JarvisPermissionManager,
        autonomyLevel: AutonomyLevel,
        autopilotEnabled: Boolean,
        isOnline: Boolean
    ): List<DiagnosticCheckItem> {
        val checks = mutableListOf<DiagnosticCheckItem>()

        // 1. Device App Discovery Capability (Music + Messaging + Launcher count)
        val allApps = runCatching { devicePort.discoverInstalledApps() }.getOrDefault(emptyList())
        val musicApps = runCatching { devicePort.discoverMusicPlayerApps() }.getOrDefault(emptyList())
        val messagingApps = runCatching { devicePort.discoverMessagingApps() }.getOrDefault(emptyList())
        val whatsappReady = messagingApps.any {
            it.packageName.contains("whatsapp", ignoreCase = true) || it.label.contains("whatsapp", ignoreCase = true)
        }
        checks.add(
            DiagnosticCheckItem(
                name = "App Discovery & Capability Registry",
                category = "Intelligence",
                passed = allApps.isNotEmpty() || musicApps.isNotEmpty(),
                detail = "Discovered ${allApps.size} launcher apps • Music players: ${
                    if (musicApps.isEmpty()) "None detected" else musicApps.joinToString { it.label }
                } • WhatsApp: ${if (whatsappReady) "Installed" else "Not installed"}.",
                actionHint = ""
            )
        )

        // 2. Persistent Structured Memory & Adaptive Learning
        val memCount = memoryManager.memories.value.size
        val learnedSummary = learningEngine.buildAdaptiveContextSummary().ifBlank { "Listening for usage preferences" }
        checks.add(
            DiagnosticCheckItem(
                name = "Structured Memory & Adaptive Learning",
                category = "Intelligence",
                passed = memCount > 0,
                detail = "$memCount long-term memories active • $learnedSummary"
            )
        )

        // 3. Autonomous Intelligence Level & Policy Guard
        checks.add(
            DiagnosticCheckItem(
                name = "Autonomy Engine (${autonomyLevel.label})",
                category = "Autopilot",
                passed = true,
                detail = "${if (autopilotEnabled) "Armed" else "Paused"} • ${autonomyLevel.description}"
            )
        )

        // 4. Execution Monitor & Failure Verification History
        val lastFail = executionMonitor.getLastFailedRecord()
        val execSummary = executionMonitor.buildDiagnosticSummary()
        checks.add(
            DiagnosticCheckItem(
                name = "Execution Verification & Self-Evaluation",
                category = "Intelligence",
                passed = lastFail == null,
                detail = execSummary
            )
        )

        // 5. Speech Prosody & Foreground Awareness
        val accOk = permissionManager.isAccessibilityServiceEnabled()
        val bgRunning = JarvisBackgroundService.isServiceRunning
        checks.add(
            DiagnosticCheckItem(
                name = "Foreground App Context & Expressive Speech",
                category = "Intelligence",
                passed = speechManager.isTtsReady() || accOk || bgRunning,
                detail = "Foreground: ${devicePort.getActiveForegroundAppLabel()} • Prosody TTS: ${
                    if (speechManager.isTtsReady()) "Active" else "Initializing"
                } • Online: ${if (isOnline) "Connected" else "Offline Mode"} • Accessibility: ${
                    if (accOk) "Granted" else "Not granted"
                }."
            )
        )

        return checks
    }

    fun formatConversationalReport(checks: List<DiagnosticCheckItem>): String {
        val passed = checks.count { it.passed }
        return buildString {
            append("**JARVIS Self-Diagnostic Check** ($passed/${checks.size} passing)\n")
            checks.forEach { item ->
                val badge = if (item.passed) "PASS" else "ATTENTION"
                append("• **${item.name}** [$badge]: ${item.detail}\n")
            }
        }.trim()
    }
}
