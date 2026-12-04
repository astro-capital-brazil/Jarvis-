package com.example.viewmodel

import com.example.intelligence.AutonomyLevel
import com.example.intelligence.AutopilotProposal
import com.example.model.TimetableEntry
import java.util.UUID

data class AutopilotSnapshot(
    val nowMillis: Long,
    val batteryPercent: Int,
    val isScreenInteractive: Boolean,
    val isDeviceLocked: Boolean,
    val activePackageName: String,
    val networkConnected: Boolean,
    val mobileDataEnabled: Boolean,
    val wifiEnabled: Boolean,
    val wifiConnected: Boolean,
    val bluetoothEnabled: Boolean,
    val bluetoothDeviceConnected: Boolean,
    val torchOn: Boolean,
    val hotspotOn: Boolean,
    val bytesDeltaSinceLastCheck: Long,
    val tempOnlineDataActive: Boolean,
    val tempDataIdleSeconds: Long,
    val idleDurationSeconds: Long,
    val autopilotEnabled: Boolean,
    val autonomyLevel: AutonomyLevel = AutonomyLevel.LEVEL_3_APPROVED,
    val autoOffIdleDataEnabled: Boolean,
    val autoOffUnusedRadiosEnabled: Boolean,
    val classSilentEnabled: Boolean,
    val lastAutoSilentCourse: String?,
    val timetableEntries: List<TimetableEntry>
)

data class AutopilotDecision(
    val turnOffMobileData: Boolean = false,
    val turnOffWifi: Boolean = false,
    val turnOffBluetooth: Boolean = false,
    val turnOffTorch: Boolean = false,
    val turnOffHotspot: Boolean = false,
    val desiredRingerMode: String? = null,
    val newActiveSilentCourse: String? = null,
    val lowBatteryWarning: String? = null,
    val actionLogs: List<String> = emptyList(),
    val suggestedActions: List<String> = emptyList(),
    val proposal: AutopilotProposal? = null,
    val autonomyLevelUsed: AutonomyLevel = AutonomyLevel.LEVEL_3_APPROVED
)

object JarvisAutopilotEngine {

    /**
     * Evaluates device consciousness state and returns autonomy-gated actions:
     * - LEVEL_1_SUGGESTION: identifies opportunities and suggests without executing.
     * - LEVEL_2_ASSISTED: prepares actionable proposal and waits for user confirmation.
     * - LEVEL_3_APPROVED: executes low-risk approved actions only (never auto-sends messages,
     *   deletes files, spends money, or shares private data).
     */
    fun evaluate(snapshot: AutopilotSnapshot): AutopilotDecision {
        if (!snapshot.autopilotEnabled) {
            return AutopilotDecision(
                newActiveSilentCourse = snapshot.lastAutoSilentCourse,
                autonomyLevelUsed = snapshot.autonomyLevel
            )
        }

        val logs = mutableListOf<String>()
        val suggestions = mutableListOf<String>()
        var turnOffData = false
        var turnOffWifi = false
        var turnOffBt = false
        var turnOffTorch = false
        var turnOffHotspot = false
        var desiredRinger: String? = null
        var nextSilentCourse = snapshot.lastAutoSilentCourse
        var batteryWarn: String? = null

        // 1. Class-Time Silent Opportunity
        if (snapshot.classSilentEnabled && snapshot.timetableEntries.isNotEmpty()) {
            val activeClass = JarvisCallButlerEngine.findActiveClass(snapshot.timetableEntries, snapshot.nowMillis)
            if (activeClass != null && snapshot.lastAutoSilentCourse != activeClass.courseCode) {
                desiredRinger = "Silent"
                nextSilentCourse = activeClass.courseCode
                val msg = "Class ${activeClass.courseCode} started — switch ringer to Silent"
                suggestions.add(msg)
                logs.add(msg)
            } else if (activeClass == null && snapshot.lastAutoSilentCourse != null) {
                desiredRinger = "Normal"
                nextSilentCourse = null
                val msg = "Class ${snapshot.lastAutoSilentCourse} ended — restore Normal ringer"
                suggestions.add(msg)
                logs.add(msg)
            }
        }

        val noActiveStream = snapshot.bytesDeltaSinceLastCheck < 16_384L // < 16 KB over 30s check window
        val lockedOrAsleep = snapshot.isDeviceLocked || !snapshot.isScreenInteractive

        // 2. Unused / Temporary Mobile Data Auto-Off Opportunity
        if (snapshot.autoOffIdleDataEnabled && snapshot.mobileDataEnabled) {
            if (snapshot.tempOnlineDataActive && snapshot.tempDataIdleSeconds >= 45L && noActiveStream) {
                turnOffData = true
                val msg = "Online research/task idle — turn off temporary Mobile Data"
                suggestions.add(msg)
                logs.add(msg)
            } else if (lockedOrAsleep && snapshot.idleDurationSeconds >= 90L && noActiveStream) {
                turnOffData = true
                val msg = "Phone locked & idle (${snapshot.idleDurationSeconds}s) — turn off idle Mobile Data"
                suggestions.add(msg)
                logs.add(msg)
            }
        }

        // 3. Unused Radios & Torch Auto-Off Opportunities
        if (snapshot.autoOffUnusedRadiosEnabled) {
            if (snapshot.bluetoothEnabled && !snapshot.bluetoothDeviceConnected && snapshot.idleDurationSeconds >= 180L) {
                turnOffBt = true
                val msg = "Bluetooth idle with no accessory — turn Bluetooth OFF"
                suggestions.add(msg)
                logs.add(msg)
            }
            if (snapshot.wifiEnabled && !snapshot.wifiConnected && lockedOrAsleep && snapshot.idleDurationSeconds >= 180L) {
                turnOffWifi = true
                val msg = "Wi-Fi disconnected while locked — turn Wi-Fi OFF"
                suggestions.add(msg)
                logs.add(msg)
            }
            if (snapshot.torchOn && lockedOrAsleep && snapshot.idleDurationSeconds >= 90L) {
                turnOffTorch = true
                val msg = "Flashlight left ON while locked — turn Torch OFF"
                suggestions.add(msg)
                logs.add(msg)
            }
            if (snapshot.hotspotOn && lockedOrAsleep && snapshot.idleDurationSeconds >= 300L && noActiveStream) {
                turnOffHotspot = true
                val msg = "Hotspot idle while locked — turn Hotspot OFF"
                suggestions.add(msg)
                logs.add(msg)
            }
        }

        // 4. Low Battery Guard
        if (snapshot.batteryPercent in 1..15) {
            batteryWarn = "Battery at ${snapshot.batteryPercent}% — Autopilot suggests Battery Saver."
        }

        return when (snapshot.autonomyLevel) {
            AutonomyLevel.LEVEL_1_SUGGESTION -> AutopilotDecision(
                turnOffMobileData = false,
                turnOffWifi = false,
                turnOffBluetooth = false,
                turnOffTorch = false,
                turnOffHotspot = false,
                desiredRingerMode = null,
                newActiveSilentCourse = snapshot.lastAutoSilentCourse,
                lowBatteryWarning = batteryWarn,
                actionLogs = suggestions.map { "Suggested (L1): $it" },
                suggestedActions = suggestions,
                proposal = null,
                autonomyLevelUsed = snapshot.autonomyLevel
            )
            AutonomyLevel.LEVEL_2_ASSISTED -> {
                val hasPending = turnOffData || turnOffWifi || turnOffBt || turnOffTorch || turnOffHotspot || desiredRinger != null
                val proposal = if (hasPending) {
                    AutopilotProposal(
                        id = UUID.randomUUID().toString(),
                        title = "Autopilot Ready (L2 Assisted)",
                        summary = suggestions.joinToString("; "),
                        actionsDescription = suggestions,
                        turnOffMobileData = turnOffData,
                        turnOffWifi = turnOffWifi,
                        turnOffBluetooth = turnOffBt,
                        turnOffTorch = turnOffTorch,
                        turnOffHotspot = turnOffHotspot,
                        desiredRingerMode = desiredRinger,
                        newActiveSilentCourse = nextSilentCourse,
                        requiresConfirmation = true
                    )
                } else null
                AutopilotDecision(
                    turnOffMobileData = false,
                    turnOffWifi = false,
                    turnOffBluetooth = false,
                    turnOffTorch = false,
                    turnOffHotspot = false,
                    desiredRingerMode = null,
                    newActiveSilentCourse = snapshot.lastAutoSilentCourse,
                    lowBatteryWarning = batteryWarn,
                    actionLogs = if (hasPending) listOf("Prepared proposal for approval (L2): ${suggestions.first()}") else emptyList(),
                    suggestedActions = suggestions,
                    proposal = proposal,
                    autonomyLevelUsed = snapshot.autonomyLevel
                )
            }
            AutonomyLevel.LEVEL_3_APPROVED -> AutopilotDecision(
                turnOffMobileData = turnOffData,
                turnOffWifi = turnOffWifi,
                turnOffBluetooth = turnOffBt,
                turnOffTorch = turnOffTorch,
                turnOffHotspot = turnOffHotspot,
                desiredRingerMode = desiredRinger,
                newActiveSilentCourse = nextSilentCourse,
                lowBatteryWarning = batteryWarn,
                actionLogs = logs,
                suggestedActions = suggestions,
                proposal = null,
                autonomyLevelUsed = snapshot.autonomyLevel
            )
        }
    }

    /**
     * Classifies whether a user utterance explicitly needs live internet (search/research/downloads/image-gen/sync).
     */
    fun requiresInternetConnection(rawInput: String): Boolean {
        val lower = rawInput.lowercase().trim()
        if (lower.isBlank()) return false
        if (JarvisResearchClassifier.needsOnlineResearch(rawInput)) return true
        if (JarvisResearchClassifier.isImageGenRequest(rawInput)) return true
        if (JarvisResearchClassifier.isImageRefineRequest(rawInput)) return true

        val webCues = listOf(
            "http://", "https://", "www.",
            "search ", "google ", "research ",
            "download app", "install ", "update app", "update this app",
            "latest news", "current price", "exchange rate", "dollar rate", "btc",
            "sync supabase", "backup cloud", "sync cloud"
        )
        return webCues.any { lower.contains(it) }
    }

    fun isSystemNavigationCommand(lower: String): String? {
        val clean = lower.trim().removePrefix("jarvis").trim(',', ' ')
        return when {
            clean == "back" || clean == "go back" || clean == "navigate back" || clean == "return back" -> "back"
            clean == "home" || clean == "go home" || clean == "home screen" || clean == "go to home screen" || clean == "minimize app" -> "home"
            clean == "recents" || clean == "recent apps" || clean == "open recent apps" || clean == "show recent apps" || clean == "switch app" -> "recents"
            else -> null
        }
    }
}
