package com.example.hardware

import android.Manifest
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

data class PermissionAuditEntry(
    val id: String,
    val label: String,
    val isGranted: Boolean,
    val wasPreviouslyGranted: Boolean,
    val newlyRevoked: Boolean,
    val capabilityImpact: String
)

class JarvisPermissionManager(private val context: Context) {

    val appContext: Context
        get() = context.applicationContext ?: context

    private val prefs = context.getSharedPreferences("jarvis_permissions_once", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_ASKED_MIC = "asked_mic"
        private const val KEY_ASKED_NOTIFICATIONS = "asked_notifications"
        private const val KEY_ASKED_OVERLAY = "asked_overlay"
        private const val KEY_ASKED_BATTERY = "asked_battery"
        private const val KEY_ASKED_ALL_BANNER = "asked_all_banner"
        private const val KEY_ASKED_SCREEN_SHARE = "asked_screen_share"
        private const val KEY_ASKED_LOCATION = "asked_location"
        private const val KEY_ASKED_CALENDAR = "asked_calendar"
        private const val PREFIX_WAS_GRANTED = "was_granted_"

        fun openAppPermissionSettings(context: Context) {
            val intent = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = android.net.Uri.fromParts("package", context.packageName, null)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun isMicGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun isCameraGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    fun isContactsGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun isLocationGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun isCalendarGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun isNotificationsGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isOverlayGranted(): Boolean = Settings.canDrawOverlays(context)

    fun isBatteryOptimizationIgnored(): Boolean {
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.isIgnoringBatteryOptimizations(context.packageName)
        } catch (_: Exception) {
            true
        }
    }

    fun isNotificationListenerEnabled(): Boolean {
        return try {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            val cn = ComponentName(context, JarvisNotificationListenerService::class.java)
            flat.contains(cn.flattenToString()) || flat.contains(cn.flattenToShortString())
        } catch (_: Exception) {
            false
        }
    }

    fun isAccessibilityServiceEnabled(): Boolean {
        return try {
            if (JarvisAccessibilityService.activeInstance != null) return true
            val enabled = Settings.Secure.getInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1
            if (!enabled) return false
            val flat = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val cn = ComponentName(context, JarvisAccessibilityService::class.java)
            flat.contains(cn.flattenToString()) || flat.contains(cn.flattenToShortString())
        } catch (_: Exception) {
            false
        }
    }

    fun isDeviceAdminGranted(): Boolean =
        JarvisDeviceAdminController(context).isDeviceAdminActive()

    fun buildDeviceAdminActivationIntent(): android.content.Intent =
        JarvisDeviceAdminController(context).buildActivateDeviceAdminIntent()

    fun isCallScreeningHeld(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
                rm?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun isWriteSecureSettingsGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    fun isWriteSystemSettingsGranted(): Boolean =
        runCatching { Settings.System.canWrite(context) }.getOrDefault(false)

    fun isWriteContactsGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun isDndAccessGranted(): Boolean {
        return runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
            nm?.isNotificationPolicyAccessGranted == true
        }.getOrDefault(false)
    }

    fun isUsageStatsGranted(): Boolean {
        return runCatching {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? android.app.AppOpsManager
                ?: return false
            val uid = android.os.Process.myUid()
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, uid, context.packageName)
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, uid, context.packageName)
            }
            mode == android.app.AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)
    }

    fun isWifiScanPermitted(): Boolean {
        val hasWifiState = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_WIFI_STATE) == PackageManager.PERMISSION_GRANTED
        val hasLocation = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasNearby = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
        } else false
        return hasWifiState && (hasLocation || hasNearby)
    }

    fun isBluetoothGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            isLocationGranted()
        }
    }

    /**
     * Read-only lookup of user's active default dialer (e.g., Truecaller or OEM Phone).
     * JARVIS intentionally respects user default apps and never prompts to hijack them.
     */
    fun getDefaultDialerPackage(): String? {
        return runCatching {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as? android.telecom.TelecomManager
            tm?.defaultDialerPackage
        }.getOrNull()
    }

    fun hasAskedMicOnce(): Boolean = prefs.getBoolean(KEY_ASKED_MIC, false) || isMicGranted()
    fun markMicAsked() { prefs.edit().putBoolean(KEY_ASKED_MIC, true).apply() }

    fun hasAskedNotificationsOnce(): Boolean = prefs.getBoolean(KEY_ASKED_NOTIFICATIONS, false) || isNotificationsGranted()
    fun markNotificationsAsked() { prefs.edit().putBoolean(KEY_ASKED_NOTIFICATIONS, true).apply() }

    fun hasAskedOverlayOnce(): Boolean = prefs.getBoolean(KEY_ASKED_OVERLAY, false) || isOverlayGranted()
    fun markOverlayAsked() { prefs.edit().putBoolean(KEY_ASKED_OVERLAY, true).apply() }

    fun hasAskedBatteryOnce(): Boolean = prefs.getBoolean(KEY_ASKED_BATTERY, false) || isBatteryOptimizationIgnored()
    fun markBatteryAsked() { prefs.edit().putBoolean(KEY_ASKED_BATTERY, true).apply() }

    fun hasAskedLocationOnce(): Boolean = prefs.getBoolean(KEY_ASKED_LOCATION, false) || isLocationGranted()
    fun markLocationAsked() { prefs.edit().putBoolean(KEY_ASKED_LOCATION, true).apply() }

    fun hasAskedCalendarOnce(): Boolean = prefs.getBoolean(KEY_ASKED_CALENDAR, false) || isCalendarGranted()
    fun markCalendarAsked() { prefs.edit().putBoolean(KEY_ASKED_CALENDAR, true).apply() }

    fun hasConsentedScreenShareOnce(): Boolean = prefs.getBoolean(KEY_ASKED_SCREEN_SHARE, false)
    fun markScreenShareConsented() { prefs.edit().putBoolean(KEY_ASKED_SCREEN_SHARE, true).apply() }

    fun hasDismissedOneTimeBanner(): Boolean = prefs.getBoolean(KEY_ASKED_ALL_BANNER, false)
    fun markOneTimeBannerCompleted() { prefs.edit().putBoolean(KEY_ASKED_ALL_BANNER, true).apply() }

    /**
     * Audits every sensitive/control permission, persists newly granted states once,
     * and detects whenever a previously granted permission was revoked by Android or the user.
     */
    fun syncAndDetectRevokedPermissions(): List<PermissionAuditEntry> {
        val snapshotSpecs = listOf(
            Triple("mic", "Microphone", isMicGranted()) to "Voice commands, Floating J, and multi-turn voice",
            Triple("camera", "Camera", isCameraGranted()) to "Live camera vision & flashlight control",
            Triple("contacts", "Contacts", isContactsGranted()) to "Contact lookup, phone calls, email & messaging drafts",
            Triple("location", "Foreground Location", isLocationGranted()) to "Nearby services, route ETA, weather & Wi-Fi BSSID",
            Triple("wifi_nearby", "Wi-Fi & Nearby Devices", isWifiScanPermitted()) to "Authorized Wi-Fi & network intelligence scanning",
            Triple("bluetooth", "Bluetooth Scan & Connect", isBluetoothGranted()) to "Bluetooth device discovery & pairing metadata",
            Triple("calendar", "Calendar", isCalendarGranted()) to "Schedule sync, deadlines & morning briefing events",
            Triple("notifications", "Post Notifications", isNotificationsGranted()) to "Proactive schedule, background tasks & morning alerts",
            Triple("overlay", "Floating Overlay (Draw Over Apps)", isOverlayGranted()) to "Floating J orb & animated voice HUD across apps",
            Triple("battery_exempt", "Unrestricted Background Battery", isBatteryOptimizationIgnored()) to "Keep background services alive when closed",
            Triple("write_settings", "Modify System Settings", isWriteSystemSettingsGranted()) to "System-wide screen brightness adjustment",
            Triple("notification_listener", "Notification Access", isNotificationListenerEnabled()) to "Smart WhatsApp/Gmail/SMS priority announcements",
            Triple("accessibility", "Accessibility Control", isAccessibilityServiceEnabled()) to "Assisted cross-app navigation & screen reading",
            Triple("device_admin", "Device Administrator", isDeviceAdminGranted()) to "Instant lock screen, camera privacy lock & failed unlock security alerts",
            Triple("usage_access", "Usage Access", isUsageStatsGranted()) to "App usage / screen-time summaries & foreground app fallback",
            Triple("dnd_access", "Do Not Disturb Policy Access", isDndAccessGranted()) to "Automatic study/focus Do Not Disturb switching",
            Triple("write_contacts", "Write Contacts", isWriteContactsGranted()) to "Saving new spoken contacts directly to Android Contacts"
        )

        val editor = prefs.edit()
        val entries = mutableListOf<PermissionAuditEntry>()
        for ((spec, impact) in snapshotSpecs) {
            val (id, label, grantedNow) = spec
            val prefKey = "$PREFIX_WAS_GRANTED$id"
            val wasGranted = prefs.getBoolean(prefKey, false)
            val newlyRevoked = wasGranted && !grantedNow
            if (grantedNow) {
                editor.putBoolean(prefKey, true)
            } else if (newlyRevoked) {
                editor.putBoolean(prefKey, false)
            }
            entries.add(
                PermissionAuditEntry(
                    id = id,
                    label = label,
                    isGranted = grantedNow,
                    wasPreviouslyGranted = wasGranted,
                    newlyRevoked = newlyRevoked,
                    capabilityImpact = impact
                )
            )
        }
        editor.apply()
        return entries
    }

    fun getRevokedPermissionWarnings(): List<PermissionAuditEntry> =
        syncAndDetectRevokedPermissions().filter { it.newlyRevoked }

    /**
     * Collects only the runtime permissions that have NEVER been asked before and are not yet granted.
     */
    fun getUnaskedRuntimePermissions(): Array<String> {
        if (hasDismissedOneTimeBanner()) return emptyArray()
        val list = mutableListOf<String>()
        if (!isMicGranted() && !hasAskedMicOnce()) {
            list.add(Manifest.permission.RECORD_AUDIO)
        }
        if (!isCameraGranted()) {
            list.add(Manifest.permission.CAMERA)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isNotificationsGranted() && !hasAskedNotificationsOnce()) {
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            list.add(Manifest.permission.READ_CALL_LOG)
        }
        if (!isContactsGranted()) {
            list.add(Manifest.permission.READ_CONTACTS)
        }
        if (!isWriteContactsGranted()) {
            list.add(Manifest.permission.WRITE_CONTACTS)
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            list.add(Manifest.permission.CALL_PHONE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED
        ) {
            list.add(Manifest.permission.ANSWER_PHONE_CALLS)
        }
        if (!isLocationGranted() && !hasAskedLocationOnce()) {
            list.add(Manifest.permission.ACCESS_COARSE_LOCATION)
            list.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (!isCalendarGranted() && !hasAskedCalendarOnce()) {
            list.add(Manifest.permission.READ_CALENDAR)
            list.add(Manifest.permission.WRITE_CALENDAR)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                list.add(Manifest.permission.BLUETOOTH_SCAN)
            }
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                list.add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) != PackageManager.PERMISSION_GRANTED
        ) {
            list.add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }
        return list.distinct().toTypedArray()
    }

    fun markAllCoreAsked() {
        prefs.edit()
            .putBoolean(KEY_ASKED_MIC, true)
            .putBoolean(KEY_ASKED_NOTIFICATIONS, true)
            .putBoolean(KEY_ASKED_LOCATION, true)
            .putBoolean(KEY_ASKED_CALENDAR, true)
            .putBoolean(KEY_ASKED_ALL_BANNER, true)
            .apply()
    }

    fun openPermissionSettingById(id: String) {
        val intent = when (id) {
            "overlay" -> android.content.Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:${context.packageName}")
            )
            "battery_exempt" -> android.content.Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                android.net.Uri.parse("package:${context.packageName}")
            )
            "write_settings" -> android.content.Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                android.net.Uri.parse("package:${context.packageName}")
            )
            "notification_listener" -> android.content.Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            "accessibility" -> android.content.Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            "device_admin" -> buildDeviceAdminActivationIntent()
            "usage_access" -> android.content.Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            "dnd_access" -> android.content.Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            "autostart" -> {
                val oemIntent = getOemAutostartIntents().firstOrNull {
                    it.resolveActivity(context.packageManager) != null
                }
                oemIntent ?: android.content.Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", context.packageName, null)
                )
            }
            else -> android.content.Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.fromParts("package", context.packageName, null)
            )
        }.apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure { openAppPermissionSettings(context) }
    }

    fun getOemAutostartIntents(): List<android.content.Intent> {
        val candidates = listOf(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            ComponentName("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
            ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
            ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            ComponentName("com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"),
            ComponentName("com.transsion.phonemaster", "com.cyin.himgr.applicationmanager.view.AutoStartActivity"),
            ComponentName("com.asus.mobilemanager", "com.asus.mobilemanager.autostart.AutoStartActivity")
        )
        return candidates.map { cn ->
            android.content.Intent().apply {
                component = cn
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun getOemBackgroundGuidance(): String {
        val brand = Build.MANUFACTURER.orEmpty().lowercase()
        return when {
            brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") ->
                "MIUI/HyperOS: Enable Autostart and set Battery Saver to 'No restrictions' for JARVIS."
            brand.contains("samsung") ->
                "Samsung One UI: Set JARVIS Battery usage to 'Unrestricted' and exclude from Sleeping apps."
            brand.contains("oppo") || brand.contains("realme") || brand.contains("oneplus") ->
                "ColorOS/OxygenOS: Enable 'Allow background activity' and 'Auto-launch' in App Management."
            brand.contains("vivo") || brand.contains("iqoo") ->
                "Funtouch/OriginOS: Allow 'Background power consumption' and 'Autostart' in iManager."
            brand.contains("tecno") || brand.contains("infinix") || brand.contains("itel") ->
                "HiOS/XOS: Enable JARVIS under Phone Master -> Auto-start management & Battery optimization exclusion."
            brand.contains("huawei") || brand.contains("honor") ->
                "EMUI/MagicOS: Set App Launch to Manage Manually (Auto-launch + Secondary + Run in background)."
            else ->
                "Keep Battery Optimization set to 'Unrestricted' so JARVIS maintains background readiness."
        }
    }

    fun buildAndroidVersionCapabilityAudit(): String {
        return buildString {
            append("Android API ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE ?: "Unknown"}) • ${Build.MANUFACTURER} ${Build.MODEL}\n")
            append("• Usage Access: ${if (isUsageStatsGranted()) "GRANTED" else "NOT GRANTED"}\n")
            append("• DND Policy Access: ${if (isDndAccessGranted()) "GRANTED" else "NOT GRANTED"}\n")
            append("• Battery Unrestricted: ${if (isBatteryOptimizationIgnored()) "GRANTED" else "RESTRICTED"}\n")
            append("• Notification Listener: ${if (isNotificationListenerEnabled()) "ENABLED" else "OFF"}\n")
            append("• Accessibility Service: ${if (isAccessibilityServiceEnabled()) "ENABLED" else "OFF"}\n")
            append("• Device Admin: ${if (isDeviceAdminGranted()) "ACTIVE" else "INACTIVE"}\n")
            append("• Background Launch Rule: ${if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) "Android 14+ strict BAL limits apply (notifications/user tap handoff used when restricted)." else "Standard background restrictions apply."}\n")
            append("• OEM Tip: ${getOemBackgroundGuidance()}")
        }
    }

    /**
     * Talk-first diagnostic helper: summarizes critical missing permissions in friendly spoken language
     * so Jarvis can speak aloud before the user hunts through menus.
     */
    fun buildSpokenMissingPermissionGuidance(preferredAddress: String = "Sir"): String? {
        val missing = mutableListOf<String>()
        if (!isMicGranted()) missing.add("Microphone access so I can hear your voice")
        if (!isNotificationListenerEnabled()) missing.add("Notification access so I can announce calls and messages intelligently")
        if (!isOverlayGranted()) missing.add("Display over other apps so the floating J icon can stay ready")
        if (!isAccessibilityServiceEnabled()) missing.add("Accessibility control so I can read and translate screens hands-free")
        if (!isDeviceAdminGranted()) missing.add("Device Administrator privilege so I can lock your screen and guard security")
        if (missing.isEmpty()) return null
        val top = missing.take(3).joinToString("; ")
        return "Hey $preferredAddress, quick heads up — to work at full power I still need $top. You can tap Enable inside Settings anytime!"
    }
}
