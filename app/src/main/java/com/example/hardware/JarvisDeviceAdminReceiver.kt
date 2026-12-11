package com.example.hardware

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import com.example.data.JarvisVaultRepository
import com.example.intelligence.GlobalHistoryStore
import com.example.intelligence.HistoryDomain
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "JarvisDeviceAdmin"
private const val ADMIN_PREFS = "jarvis_device_admin_telemetry"
private const val KEY_FAILED_ATTEMPTS = "failed_login_attempts"
private const val KEY_LAST_FAILED_TIME = "last_failed_login_millis"
private const val KEY_ADMIN_STATUS_NOTE = "last_admin_status_note"

/**
 * Android Device Administrator Receiver for J.A.R.V.I.S.
 * Handles system security callbacks (activation, failed/succeeded unlock attempts, lock policy events)
 * and persists telemetry so Jarvis can warn or assist the user naturally.
 */
class JarvisDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Log.i(TAG, "JARVIS Device Admin enabled")
        val prefs = context.applicationContext.getSharedPreferences(ADMIN_PREFS, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_ADMIN_STATUS_NOTE, "Device Administrator active").apply()
        runCatching {
            val vault = JarvisVaultRepository.getInstance(context.applicationContext)
            vault.logTimeline(
                topic = "Device Admin Activated",
                category = "Security",
                summary = "JARVIS granted Android Device Administration privileges."
            )
            GlobalHistoryStore(context.applicationContext).record(
                domain = HistoryDomain.SECURITY,
                category = "Device Admin",
                title = "Device Admin Activated",
                detail = "Device Administrator permission enabled by user"
            )
            Unit
        }
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Log.w(TAG, "JARVIS Device Admin disabled")
        val prefs = context.applicationContext.getSharedPreferences(ADMIN_PREFS, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_ADMIN_STATUS_NOTE, "Device Administrator disabled").apply()
        runCatching {
            JarvisVaultRepository.getInstance(context.applicationContext).logTimeline(
                topic = "Device Admin Disabled",
                category = "Security",
                summary = "JARVIS Device Administration privileges were revoked."
            )
        }
    }

    override fun onPasswordFailed(context: Context, intent: Intent) {
        super.onPasswordFailed(context, intent)
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(ADMIN_PREFS, Context.MODE_PRIVATE)
        val updatedCount = prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
        val now = System.currentTimeMillis()
        prefs.edit()
            .putInt(KEY_FAILED_ATTEMPTS, updatedCount)
            .putLong(KEY_LAST_FAILED_TIME, now)
            .apply()

        val stamp = SimpleDateFormat("MMM d, h:mm a", Locale.US).format(Date(now))
        Log.w(TAG, "Failed device unlock attempt #$updatedCount at $stamp")
        runCatching {
            val vault = JarvisVaultRepository.getInstance(appCtx)
            vault.logTimeline(
                topic = "Failed Unlock Alert",
                category = "Security",
                summary = "Failed unlock attempt #$updatedCount recorded on $stamp."
            )
            vault.logGeneralInteraction("Security", "Failed unlock attempt #$updatedCount at $stamp", "", "DeviceAdmin")
            if (updatedCount >= 2 && JarvisBackgroundService.isServiceRunning) {
                val speakIntent = Intent(appCtx, JarvisBackgroundService::class.java).apply {
                    action = JarvisBackgroundService.ACTION_SPEAK_ALERT
                    putExtra(
                        JarvisBackgroundService.EXTRA_SPEAK_TEXT,
                        "${vault.getPreferredAddress()}, security heads up: $updatedCount failed device unlock attempts detected."
                    )
                }
                appCtx.startService(speakIntent)
            }
        }
    }

    override fun onPasswordSucceeded(context: Context, intent: Intent) {
        super.onPasswordSucceeded(context, intent)
        val prefs = context.applicationContext.getSharedPreferences(ADMIN_PREFS, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_FAILED_ATTEMPTS, 0).apply()
    }
}

/**
 * Safe controller wrapping Android DevicePolicyManager for Jarvis security & lock commands.
 * Checks isDeviceAdminActive() before every privileged call and never crashes if not yet granted.
 */
class JarvisDeviceAdminController(private val context: Context) {

    private val appContext = context.applicationContext
    private val dpm: DevicePolicyManager? =
        appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
    private val prefs = appContext.getSharedPreferences(ADMIN_PREFS, Context.MODE_PRIVATE)

    val adminComponent: ComponentName = ComponentName(appContext, JarvisDeviceAdminReceiver::class.java)

    fun isDeviceAdminActive(): Boolean {
        return runCatching { dpm?.isAdminActive(adminComponent) == true }.getOrDefault(false)
    }

    fun buildActivateDeviceAdminIntent(explanation: String? = null): Intent {
        return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                explanation ?: "Allow JARVIS to lock your screen immediately, monitor failed unlock attempts, and manage privacy policies."
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openDeviceAdminActivation(): Boolean {
        return runCatching {
            appContext.startActivity(buildActivateDeviceAdminIntent())
            true
        }.getOrElse {
            runCatching {
                appContext.startActivity(
                    Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            }.getOrDefault(false)
        }
    }

    fun lockScreenViaAdmin(): Boolean {
        if (!isDeviceAdminActive()) return false
        return runCatching {
            dpm?.lockNow()
            true
        }.onFailure { err ->
            Log.w(TAG, "DeviceAdmin lockNow failed safely", err)
        }.getOrDefault(false)
    }

    fun isCameraDisabledByAdmin(): Boolean {
        if (!isDeviceAdminActive()) return false
        return runCatching { dpm?.getCameraDisabled(adminComponent) == true }.getOrDefault(false)
    }

    fun setCameraDisabled(disabled: Boolean, preferredAddress: String = "Sir"): Pair<Boolean, String> {
        if (!isDeviceAdminActive()) {
            openDeviceAdminActivation()
            return false to "$preferredAddress, Device Admin is not active yet — I opened Phone Settings so you can activate JARVIS Device Administration first."
        }
        return runCatching {
            dpm?.setCameraDisabled(adminComponent, disabled)
            val stateWord = if (disabled) "disabled for privacy" else "re-enabled"
            true to "Camera hardware is now $stateWord via Device Admin, $preferredAddress."
        }.getOrElse { err ->
            false to "Device Admin couldn't toggle camera policy on this ROM (${err.localizedMessage ?: "restricted"}), $preferredAddress."
        }
    }

    fun setMaximumTimeToLockMs(timeoutMs: Long, preferredAddress: String = "Sir"): Pair<Boolean, String> {
        if (!isDeviceAdminActive()) {
            openDeviceAdminActivation()
            return false to "$preferredAddress, enable JARVIS Device Admin in Phone Settings so I can control screen auto-lock timeout."
        }
        val boundedMs = timeoutMs.coerceIn(15_000L, 1_800_000L)
        return runCatching {
            dpm?.setMaximumTimeToLock(adminComponent, boundedMs)
            true to "Maximum screen auto-lock timeout enforced to ${boundedMs / 1000L} seconds, $preferredAddress."
        }.getOrElse { err ->
            false to "Could not set auto-lock timeout (${err.localizedMessage ?: "policy restriction"}), $preferredAddress."
        }
    }

    @Suppress("DEPRECATION")
    fun setMinimumPasswordLength(minLength: Int, preferredAddress: String = "Sir"): Pair<Boolean, String> {
        if (!isDeviceAdminActive()) {
            openDeviceAdminActivation()
            return false to "$preferredAddress, grant JARVIS Device Admin in Phone Settings before setting lock-screen password policies."
        }
        val len = minLength.coerceIn(4, 16)
        return runCatching {
            dpm?.setPasswordMinimumLength(adminComponent, len)
            true to "Device password policy minimum length set to $len characters, $preferredAddress."
        }.getOrElse { err ->
            false to "Could not enforce password minimum length (${err.localizedMessage ?: "policy restriction"}), $preferredAddress."
        }
    }

    fun getFailedUnlockCount(): Int = prefs.getInt(KEY_FAILED_ATTEMPTS, 0)

    fun getSecurityPolicySummary(preferredAddress: String = "Sir"): String {
        val active = isDeviceAdminActive()
        val camBlocked = isCameraDisabledByAdmin()
        val failed = getFailedUnlockCount()
        val maxLockSec = if (active) {
            runCatching { (dpm?.getMaximumTimeToLock(adminComponent) ?: 0L) / 1000L }.getOrDefault(0L)
        } else 0L

        return buildString {
            append("**Device Administration & Security Status ($preferredAddress)**\n")
            append("• **Device Admin Status:** ${if (active) "ACTIVE (System privileges granted)" else "INACTIVE (Grant in Phone Settings -> Device admin apps)"}\n")
            append("• **Camera Privacy Lock:** ${if (camBlocked) "LOCKED / DISABLED" else "Allowed"}\n")
            append("• **Failed Unlock Attempts Logged:** $failed\n")
            if (maxLockSec > 0L) {
                append("• **Max Auto-Lock Timeout:** ${maxLockSec}s\n")
            }
            append("• **Capabilities:** Instant screen lock (`lockNow`), camera privacy toggle, failed-login watch, and password policy guard.")
        }.trim()
    }
}
