package com.example.hardware

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.JarvisVaultRepository

private const val TAG = "JarvisUnlockReceiver"

class JarvisUnlockReceiver : BroadcastReceiver() {

    companion object {
        var onDeviceUnlockedCallback: (() -> Unit)? = null
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_USER_PRESENT) {
            Log.d(TAG, "Device unlock event received: $action")
            try {
                val vault = JarvisVaultRepository.getInstance(context.applicationContext)
                val settings = vault.loadSettings()
                if (com.example.intelligence.GoodMorningIntelligenceEngine.canTriggerMorningBriefing(
                        System.currentTimeMillis(),
                        settings,
                        isScreenUnlockedInteractive = true
                    )
                ) {
                    vault.markDeviceUnlockedNow()
                    if (com.example.viewmodel.JarvisCommandBus.isUiActive && onDeviceUnlockedCallback != null) {
                        onDeviceUnlockedCallback?.invoke()
                    } else {
                        val bgIntent = Intent(context.applicationContext, JarvisBackgroundService::class.java).apply {
                            this.action = JarvisBackgroundService.ACTION_TRIGGER_MORNING_BRIEFING
                        }
                        runCatching {
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                androidx.core.content.ContextCompat.startForegroundService(context.applicationContext, bgIntent)
                            } else {
                                context.applicationContext.startService(bgIntent)
                            }
                        }.onFailure { err ->
                            Log.w(TAG, "Background morning briefing start skipped: ${err.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unlock handler warning", e)
            }
        }
    }
}
