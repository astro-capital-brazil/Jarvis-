package com.example.hardware

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat

class JarvisBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val shouldCheckRestart = action == Intent.ACTION_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == JarvisBackgroundService.ACTION_RESTART_BACKGROUND_SERVICE

        if (!shouldCheckRestart) return

        val prefs = context.getSharedPreferences("jarvis_vault_store", Context.MODE_PRIVATE)
        val alwaysListen = prefs.getBoolean("setting_always_listening", false)
        val autopilotEnabled = prefs.getBoolean("setting_autopilot_enabled", true)

        // Always re-arm durable WorkManager schedules, app capability registry, offline sync queue, and notification listener
        runCatching {
            com.example.intelligence.AndroidAppCapabilityRegistry
                .getInstance(context.applicationContext ?: context)
                .refreshRegistry("boot:$action")
            JarvisWorkScheduler.ensurePeriodicScheduled(context)
            JarvisWorkScheduler.ensureOfflineSyncWhenConnected(context)
            JarvisNotificationListenerService.requestRebindSafely(context)
        }

        val floatingOrbEnabled = prefs.getBoolean("setting_floating_orb_enabled", true)
        if (floatingOrbEnabled && android.provider.Settings.canDrawOverlays(context)) {
            runCatching {
                context.startService(
                    Intent(context, JarvisFloatingService::class.java).apply {
                        this.action = JarvisFloatingService.ACTION_SHOW_FLOATING_ORB
                    }
                )
            }.onFailure { e ->
                Log.w("JarvisBootReceiver", "Floating orb restart skipped ($action): ${e.message}")
            }
        }

        if (alwaysListen || autopilotEnabled) {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val targetAction = if (alwaysListen && hasMic) {
                JarvisBackgroundService.ACTION_START_LISTENING
            } else {
                JarvisBackgroundService.ACTION_SYNC_BACKGROUND_AUTOMATION
            }
            val serviceIntent = Intent(context, JarvisBackgroundService::class.java).apply {
                this.action = targetAction
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
            }.onFailure { e ->
                Log.w("JarvisBootReceiver", "Android restricted background FGS start ($action); WorkManager fallback armed: ${e.message}")
            }
        }
    }
}
