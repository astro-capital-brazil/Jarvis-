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
            Triple("mic", "Microphone", isMicGranted()) to "Voice commands & speech recognition",
            Triple("camera", "Camera", isCameraGranted()) to "Live camera vision & flashlight control",
            Triple("contacts", "Contacts", isContactsGranted()) to "Contact lookup, email & messaging drafts",
            Triple("location", "Foreground Location", isLocationGranted()) to "Nearby services, route ETA & location reminders",
            Triple("calendar", "Calendar", isCalendarGranted()) to "Two-way schedule sync & event reminders",
            Triple("notifications", "Post Notifications", isNotificationsGranted()) to "Proactive schedule, ambient & background alerts",
            Triple("overlay", "Floating Overlay", isOverlayGranted()) to "Quick wake orb across apps",
            Triple("notification_listener", "Notification Access", isNotificationListenerEnabled()) to "WhatsApp/Gmail/Messenger/SMS awareness",
            Triple("accessibility", "Accessibility Control", isAccessibilityServiceEnabled()) to "Assisted UI automation"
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
}
