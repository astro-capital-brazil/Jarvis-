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

class JarvisPermissionManager(private val context: Context) {

    private val prefs = context.getSharedPreferences("jarvis_permissions_once", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_ASKED_MIC = "asked_mic"
        private const val KEY_ASKED_NOTIFICATIONS = "asked_notifications"
        private const val KEY_ASKED_OVERLAY = "asked_overlay"
        private const val KEY_ASKED_BATTERY = "asked_battery"
        private const val KEY_ASKED_ALL_BANNER = "asked_all_banner"
        private const val KEY_ASKED_SCREEN_SHARE = "asked_screen_share"
    }

    fun isMicGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun isCameraGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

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

    fun hasConsentedScreenShareOnce(): Boolean = prefs.getBoolean(KEY_ASKED_SCREEN_SHARE, false)
    fun markScreenShareConsented() { prefs.edit().putBoolean(KEY_ASKED_SCREEN_SHARE, true).apply() }

    fun hasDismissedOneTimeBanner(): Boolean = prefs.getBoolean(KEY_ASKED_ALL_BANNER, false)
    fun markOneTimeBannerCompleted() { prefs.edit().putBoolean(KEY_ASKED_ALL_BANNER, true).apply() }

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
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                list.add(Manifest.permission.BLUETOOTH_SCAN)
            }
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                list.add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        } else {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                list.add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }
        return list.toTypedArray()
    }

    fun markAllCoreAsked() {
        prefs.edit()
            .putBoolean(KEY_ASKED_MIC, true)
            .putBoolean(KEY_ASKED_NOTIFICATIONS, true)
            .putBoolean(KEY_ASKED_ALL_BANNER, true)
            .apply()
    }
}
