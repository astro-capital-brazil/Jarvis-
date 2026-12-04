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
}
