package com.example.intelligence

import com.example.hardware.JarvisBackgroundService
import com.example.hardware.JarvisNotificationListenerService
import com.example.hardware.JarvisPermissionManager
import com.example.hardware.JarvisAccessibilityService
import java.util.Locale

data class TwinSystemItem(
    val name: String,
    val status: String,
    val detail: String,
    val ok: Boolean
)

data class DigitalTwinSnapshot(
    val generatedAtMillis: Long = System.currentTimeMillis(),
    val deviceBatteryPercent: Int,
    val isNetworkConnected: Boolean,
    val activeForegroundApp: String,
    val backgroundServiceActive: Boolean,
    val accessibilityActive: Boolean,
    val notificationListenerActive: Boolean,
    val screenPerception: ScreenPerceptionStatus,
    val audioPerceptionState: PerceptionSessionState,
    val autonomyLevel: AutonomyLevel,
    val installedAppsCount: Int,
    val brainHealthList: List<BrainHealthStatus>,
    val turboCircuitStates: List<ServiceCircuitState>,
    val activeMissions: List<MissionRecord>,
    val coreAbilitiesCoverage: Map<CoreCognitiveAbility, Int>,
    val recentDecisionTraces: List<CognitiveTraceRecord>,
    val permissionStatuses: List<TwinSystemItem>,
    val realLimitations: List<String>
)

/**
 * Capability 8 & System #2: Live Digital Twin of JARVIS.
 * Reflects strictly verified live capabilities, AI brains, circuits, permissions, active missions,
 * 6 Core Cognitive Abilities, and honest unconfigured/failed limitations—never fabricated states.
 */
object DigitalTwinEngine {

    fun captureSnapshot(
        permissionManager: JarvisPermissionManager,
        batteryPercent: Int,
        isNetworkConnected: Boolean,
        activeForegroundApp: String,
        installedAppsCount: Int,
        autonomyLevel: AutonomyLevel,
        screenStatus: ScreenPerceptionStatus,
        audioState: PerceptionSessionState,
        brainHealthList: List<BrainHealthStatus>,
        missions: List<MissionRecord>,
        cognitiveCoordinator: CognitiveLoopCoordinator,
        companionWebhookConfigured: Boolean,
        supabaseConfigured: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): DigitalTwinSnapshot {
        val bgRunning = JarvisBackgroundService.isServiceRunning
        val accActive = JarvisAccessibilityService.activeInstance != null || permissionManager.isAccessibilityServiceEnabled()
        val notifActive = JarvisNotificationListenerService.activeInstance != null || permissionManager.isNotificationListenerEnabled()

        val perms = listOf(
            TwinSystemItem("Microphone", if (permissionManager.isMicGranted()) "GRANTED" else "DENIED", "Needed for tap-to-talk & audio capture", permissionManager.isMicGranted()),
            TwinSystemItem("Camera", if (permissionManager.isCameraGranted()) "GRANTED" else "DENIED", "Needed for Live Vision & QR", permissionManager.isCameraGranted()),
            TwinSystemItem("Overlay HUD", if (permissionManager.isOverlayGranted()) "GRANTED" else "OFF", "Needed for floating Jarvis orb", permissionManager.isOverlayGranted()),
            TwinSystemItem("Notifications Listener", if (notifActive) "ACTIVE" else "OFF", "Needed for WhatsApp/Gmail triage", notifActive),
            TwinSystemItem("Accessibility Control", if (accActive) "ACTIVE" else "OFF", "Needed for cross-app UI automation", accActive),
            TwinSystemItem("Write Secure Settings", if (permissionManager.isWriteSecureSettingsGranted()) "GRANTED" else "NOT_GRANTED", "Needed for direct Data/Silent system toggles without panels", permissionManager.isWriteSecureSettingsGranted())
        )

        val limitations = mutableListOf<String>()
        if (!isNetworkConnected) {
            limitations.add("Network offline: cloud brains & web search paused (offline math/device/PDF tools active).")
        }
        if (!supabaseConfigured) {
            limitations.add("Supabase URL/Key not configured: remote vault & 5-brain Edge Function inactive.")
        } else if (brainHealthList.any { it.state == BrainAvailabilityState.STANDBY_FALLBACK && it.detail.contains("404") }) {
            limitations.add("Supabase Edge Function 'jarvis-brain' returned HTTP 404 (not deployed to live project yet); Gemini & WebAgent fallbacks active.")
        }
        if (!accActive) {
            limitations.add("Accessibility Service disabled: assisted tapping & cross-app automation use Intent panels instead.")
        }
        if (!notifActive) {
            limitations.add("Notification Access disabled: live WhatsApp/Gmail proactive triage awaits permission.")
        }
        if (!companionWebhookConfigured) {
            limitations.add("Companion PC/IoT Webhook URL not configured yet in Digital Twin settings.")
        }
        val circuits = JarvisPerformanceEngine.getCircuitSnapshot()
        circuits.filter { it.isTripped(nowMillis) }.forEach { c ->
            limitations.add("Turbo Circuit OPEN for ${c.serviceId} (cooldown active after ${c.failedCalls} failure(s)).")
        }

        return DigitalTwinSnapshot(
            generatedAtMillis = nowMillis,
            deviceBatteryPercent = batteryPercent,
            isNetworkConnected = isNetworkConnected,
            activeForegroundApp = activeForegroundApp,
            backgroundServiceActive = bgRunning,
            accessibilityActive = accActive,
            notificationListenerActive = notifActive,
            screenPerception = screenStatus,
            audioPerceptionState = audioState,
            autonomyLevel = autonomyLevel,
            installedAppsCount = installedAppsCount,
            brainHealthList = brainHealthList,
            turboCircuitStates = circuits,
            activeMissions = missions.filterNot { it.isTerminal() },
            coreAbilitiesCoverage = cognitiveCoordinator.getCoverageReport(),
            recentDecisionTraces = cognitiveCoordinator.traces.value.take(6),
            permissionStatuses = perms,
            realLimitations = limitations
        )
    }

    fun formatReadableTwinReport(snapshot: DigitalTwinSnapshot): String = buildString {
        append("**JARVIS Live Digital Twin**\n")
        append("• **Device & Runtime:** Battery ${snapshot.deviceBatteryPercent}% • Network ${if (snapshot.isNetworkConnected) "Online" else "Offline"} • Foreground App: ${snapshot.activeForegroundApp} • ${snapshot.installedAppsCount} apps indexed\n")
        append("• **Autonomy & Services:** ${snapshot.autonomyLevel.label} • BG Service=${if (snapshot.backgroundServiceActive) "ACTIVE" else "STANDBY"} • Accessibility=${if (snapshot.accessibilityActive) "ON" else "OFF"} • Notifications=${if (snapshot.notificationListenerActive) "ON" else "OFF"}\n")
        append("• **Live Perception:** Screen=${snapshot.screenPerception.state.name} (${snapshot.screenPerception.snapshotCount} frame(s)) • Audio=${snapshot.audioPerceptionState.name}\n")
        append("• **6 Core Abilities:** ${CoreCognitiveAbility.entries.joinToString(" | ") { "${it.label}:${snapshot.coreAbilitiesCoverage[it] ?: 0}" }}\n")
        append("• **Active Missions:** ${snapshot.activeMissions.size} active\n")
        if (snapshot.brainHealthList.isNotEmpty()) {
            val online = snapshot.brainHealthList.count { it.state == BrainAvailabilityState.ONLINE }
            append("• **AI Brains ($online/${snapshot.brainHealthList.size} Direct Online):** ${snapshot.brainHealthList.joinToString(", ") { "${it.brain.displayName}:${it.state.name}" }}\n")
        }
        if (snapshot.realLimitations.isNotEmpty()) {
            append("• **Honest Active Limitations (${snapshot.realLimitations.size}):**\n")
            snapshot.realLimitations.forEach { lim ->
                append("  - $lim\n")
            }
        } else {
            append("• **Health:** All verified local and cloud subsystems operational.")
        }
    }.trim()
}
