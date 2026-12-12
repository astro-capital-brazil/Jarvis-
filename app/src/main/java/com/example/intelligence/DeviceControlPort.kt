package com.example.intelligence

/**
 * Capability-checked interface over real Android hardware, package discovery, media, and settings APIs.
 * Implemented directly by PhoneControlManager with zero fabricated hardware outcomes.
 */
interface JarvisDevicePort {
    fun discoverInstalledApps(): List<InstalledAppInfo>
    fun discoverMusicPlayerApps(): List<InstalledAppInfo>
    fun discoverMessagingApps(): List<InstalledAppInfo>
    fun getActiveForegroundAppLabel(): String
    fun getActiveMediaTrackInfo(): Triple<String, String, String>?
    fun isNetworkConnected(): Boolean
    fun isNetworkMetered(): Boolean = false
    fun discoverAppsByCategory(category: String): List<InstalledAppInfo> = emptyList()
    fun openMusicPlayerVerified(preferredPackage: String? = null): ActionExecutionResult
    fun openWhatsAppVerified(preferredPackage: String? = null): ActionExecutionResult
    fun openAppVerified(appQuery: String, preferredPackage: String? = null): ActionExecutionResult
    fun controlMediaVerified(action: String): ActionExecutionResult
    fun playSpecificSongVerified(songQuery: String): ActionExecutionResult
    fun setDoNotDisturbVerified(enable: Boolean): ActionExecutionResult
    fun setRingerModeVerified(mode: String): ActionExecutionResult
    fun setVolumePercentVerified(percent: Int): ActionExecutionResult
    fun setBrightnessPercentVerified(percent: Int): ActionExecutionResult
    fun setFlashlightVerified(enable: Boolean): ActionExecutionResult
    fun openGalleryVerified(): ActionExecutionResult
    fun openFilesVerified(): ActionExecutionResult
    fun openPlayStoreSearch(query: String): ActionExecutionResult
    fun openUrlSafe(url: String, label: String): ActionExecutionResult

    fun openBrowserVerified(url: String? = null): ActionExecutionResult =
        openUrlSafe(url ?: "https://www.google.com", "Browser")

    fun openEmailComposerVerified(
        recipientEmail: String = "",
        subject: String = "",
        body: String = ""
    ): ActionExecutionResult = ActionExecutionResult(
        success = false,
        toolName = "EMAIL_COMPOSER",
        target = recipientEmail.ifBlank { "Email" },
        methodUsed = "default_stub",
        userMessage = "Email composer requires PhoneControlManager.",
        rootCause = FailureRootCause.ACTIVITY_NOT_FOUND
    )

    fun openSmsComposerVerified(
        recipientOrNumber: String = "",
        body: String = ""
    ): ActionExecutionResult = ActionExecutionResult(
        success = false,
        toolName = "SMS_COMPOSER",
        target = recipientOrNumber.ifBlank { "Messages" },
        methodUsed = "default_stub",
        userMessage = "SMS composer requires PhoneControlManager.",
        rootCause = FailureRootCause.ACTIVITY_NOT_FOUND
    )

    fun dialOrCallVerified(recipientOrNumber: String): ActionExecutionResult = ActionExecutionResult(
        success = false,
        toolName = "PHONE_CALL",
        target = recipientOrNumber,
        methodUsed = "default_stub",
        userMessage = "Phone dialer requires PhoneControlManager.",
        rootCause = FailureRootCause.PERMISSION_DENIED
    )

    fun openCameraVerified(): ActionExecutionResult = ActionExecutionResult(
        success = false,
        toolName = "CAMERA_LAUNCH",
        target = "Camera",
        methodUsed = "default_stub",
        userMessage = "Camera launch requires PhoneControlManager.",
        rootCause = FailureRootCause.ACTIVITY_NOT_FOUND
    )

    fun createCalendarEventVerified(
        title: String,
        beginTimeMillis: Long = System.currentTimeMillis() + 3_600_000L
    ): ActionExecutionResult = ActionExecutionResult(
        success = false,
        toolName = "CALENDAR_INSERT",
        target = title,
        methodUsed = "default_stub",
        userMessage = "Calendar event creation requires PhoneControlManager.",
        rootCause = FailureRootCause.ACTIVITY_NOT_FOUND
    )

    fun setAlarmVerified(
        hour24: Int,
        minute: Int,
        label: String = "J.A.R.V.I.S. Alarm"
    ): ActionExecutionResult = ActionExecutionResult(
        success = false,
        toolName = "CLOCK_ALARM",
        target = "$hour24:$minute",
        methodUsed = "default_stub",
        userMessage = "Alarm setup requires PhoneControlManager.",
        rootCause = FailureRootCause.ACTIVITY_NOT_FOUND
    )

    fun setTimerVerified(
        seconds: Int,
        label: String = "J.A.R.V.I.S. Timer"
    ): ActionExecutionResult = ActionExecutionResult(
        success = false,
        toolName = "CLOCK_TIMER",
        target = "${seconds}s",
        methodUsed = "default_stub",
        userMessage = "Timer setup requires PhoneControlManager.",
        rootCause = FailureRootCause.ACTIVITY_NOT_FOUND
    )

    fun inspectBluetoothDevicesDetailed(): List<com.example.model.BluetoothDeviceInfo> = emptyList()
    fun pairBluetoothDeviceVerified(nameOrAddress: String): ActionExecutionResult = ActionExecutionResult(
        success = false,
        toolName = "BLUETOOTH_PAIR",
        target = nameOrAddress,
        methodUsed = "default_stub",
        userMessage = "Bluetooth pairing requires hardware PhoneControlManager."
    )
    fun connectBluetoothAudioVerified(nameOrAddress: String): ActionExecutionResult = ActionExecutionResult(
        success = false,
        toolName = "BLUETOOTH_CONNECT",
        target = nameOrAddress,
        methodUsed = "default_stub",
        userMessage = "Bluetooth connection requires hardware PhoneControlManager."
    )
    fun disconnectBluetoothAudioVerified(nameOrAddress: String): ActionExecutionResult = ActionExecutionResult(
        success = false,
        toolName = "BLUETOOTH_DISCONNECT",
        target = nameOrAddress,
        methodUsed = "default_stub",
        userMessage = "Bluetooth disconnect requires hardware PhoneControlManager."
    )
    fun diagnoseBluetoothStatus(): String = "Bluetooth hardware port unavailable."
    fun shareFilesViaBluetoothOrNearbyVerified(filePaths: List<String>, channel: String = "bluetooth"): ActionExecutionResult = ActionExecutionResult(
        success = false,
        toolName = "FILE_SHARE",
        target = channel,
        methodUsed = "default_stub",
        userMessage = "File sharing requires Android Context."
    )

    fun getRecentAppUsageSummary(hoursBack: Int = 24): ActionExecutionResult = ActionExecutionResult(
        success = false,
        toolName = "USAGE_STATS",
        target = "${hoursBack}h",
        methodUsed = "default_stub",
        userMessage = "UsageStats requires PhoneControlManager."
    )
}
