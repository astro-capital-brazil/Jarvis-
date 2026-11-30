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
        if (action == Intent.ACTION_USER_PRESENT || action == Intent.ACTION_SCREEN_ON) {
            Log.d(TAG, "Device unlock event received: $action")
            try {
                val vault = JarvisVaultRepository(context.applicationContext)
                vault.markDeviceUnlockedNow()
                onDeviceUnlockedCallback?.invoke()
            } catch (e: Exception) {
                Log.w(TAG, "Unlock handler warning", e)
            }
        }
    }
}
