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
}
