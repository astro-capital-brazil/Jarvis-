package com.example.viewmodel

import com.example.model.TimetableEntry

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
    val actionLogs: List<String> = emptyList()
)

object JarvisAutopilotEngine {

    /**
     * Evaluates device consciousness state and returns deterministic autonomous actions.
     * Safe & non-disruptive: never cuts mobile data or radios while user is actively streaming/downloading or screen is unlocked & active.
     */
    fun evaluate(snapshot: AutopilotSnapshot): AutopilotDecision {
        if (!snapshot.autopilotEnabled) {
            return AutopilotDecision(newActiveSilentCourse = snapshot.lastAutoSilentCourse)
        }

        val logs = mutableListOf<String>()
        var turnOffData = false
        var turnOffWifi = false
        var turnOffBt = false
        var turnOffTorch = false
        var turnOffHotspot = false
        var desiredRinger: String? = null
        var nextSilentCourse = snapshot.lastAutoSilentCourse
        var batteryWarn: String? = null

        // 1. Class-Time Silent Autopilot
        if (snapshot.classSilentEnabled && snapshot.timetableEntries.isNotEmpty()) {
            val activeClass = JarvisCallButlerEngine.findActiveClass(snapshot.timetableEntries, snapshot.nowMillis)
            if (activeClass != null && snapshot.lastAutoSilentCourse != activeClass.courseCode) {
                desiredRinger = "Silent"
                nextSilentCourse = activeClass.courseCode
                logs.add("Class ${activeClass.courseCode} started — set ringer to Silent")
            } else if (activeClass == null && snapshot.lastAutoSilentCourse != null) {
                desiredRinger = "Normal"
                nextSilentCourse = null
                logs.add("Class ${snapshot.lastAutoSilentCourse} ended — restored Normal ringer")
            }
        }

        val noActiveStream = snapshot.bytesDeltaSinceLastCheck < 16_384L // < 16 KB over 30s check window
        val lockedOrAsleep = snapshot.isDeviceLocked || !snapshot.isScreenInteractive

        // 2. Unused / Temporary Mobile Data Auto-Off
        if (snapshot.autoOffIdleDataEnabled && snapshot.mobileDataEnabled) {
            if (snapshot.tempOnlineDataActive && snapshot.tempDataIdleSeconds >= 45L && noActiveStream) {
                turnOffData = true
                logs.add("Online research/task done & idle — auto-disabled temporary Mobile Data")
            } else if (lockedOrAsleep && snapshot.idleDurationSeconds >= 90L && noActiveStream) {
                turnOffData = true
                logs.add("Phone locked & idle (${snapshot.idleDurationSeconds}s) with no active traffic — Mobile Data OFF")
            }
        }

        // 3. Unused Radios & Torch Auto-Off
        if (snapshot.autoOffUnusedRadiosEnabled) {
            // Unused Bluetooth (no headphones/speaker/accessory connected for >= 3 mins)
            if (snapshot.bluetoothEnabled && !snapshot.bluetoothDeviceConnected && snapshot.idleDurationSeconds >= 180L) {
                turnOffBt = true
                logs.add("Bluetooth ON with no connected accessory for 3m — Bluetooth OFF")
            }

            // Disconnected Wi-Fi while screen locked >= 3 mins
            if (snapshot.wifiEnabled && !snapshot.wifiConnected && lockedOrAsleep && snapshot.idleDurationSeconds >= 180L) {
                turnOffWifi = true
                logs.add("Wi-Fi disconnected while locked for 3m — Wi-Fi OFF")
            }

            // Torch left ON while locked >= 90s
            if (snapshot.torchOn && lockedOrAsleep && snapshot.idleDurationSeconds >= 90L) {
                turnOffTorch = true
                logs.add("Flashlight left ON while locked — Torch OFF")
            }

            // Idle Hotspot while locked >= 5 mins with negligible traffic
            if (snapshot.hotspotOn && lockedOrAsleep && snapshot.idleDurationSeconds >= 300L && noActiveStream) {
                turnOffHotspot = true
                logs.add("Hotspot idle while locked — Hotspot OFF")
            }
        }

        // 4. Low Battery Guard
        if (snapshot.batteryPercent in 1..15) {
            batteryWarn = "Battery at ${snapshot.batteryPercent}% — Autopilot suggests Battery Saver."
        }

        return AutopilotDecision(
            turnOffMobileData = turnOffData,
            turnOffWifi = turnOffWifi,
            turnOffBluetooth = turnOffBt,
            turnOffTorch = turnOffTorch,
            turnOffHotspot = turnOffHotspot,
            desiredRingerMode = desiredRinger,
            newActiveSilentCourse = nextSilentCourse,
            lowBatteryWarning = batteryWarn,
            actionLogs = logs
        )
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
