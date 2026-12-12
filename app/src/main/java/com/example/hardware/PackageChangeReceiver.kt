package com.example.hardware

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import com.example.data.JarvisVaultRepository
import com.example.intelligence.AndroidAppCapabilityRegistry

private const val TAG = "PackageChangeReceiver"

/**
 * Dynamically refreshes JARVIS's installed app capability registry whenever applications
 * are installed, updated, or removed on the device.
 */
class PackageChangeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in SUPPORTED_ACTIONS) return
        val pkg = intent.data?.schemeSpecificPart.orEmpty()
        val replacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
        Log.d(TAG, "Package event $action for $pkg (replacing=$replacing)")

        runCatching {
            val appCtx = context.applicationContext ?: context
            AndroidAppCapabilityRegistry.getInstance(appCtx).refreshRegistry("broadcast:$action:$pkg")
            if (pkg.isNotBlank() && pkg != appCtx.packageName) {
                val eventLabel = when (action) {
                    Intent.ACTION_PACKAGE_ADDED -> if (replacing) "Updated app" else "Installed app"
                    Intent.ACTION_PACKAGE_REMOVED -> if (replacing) "Replacing app" else "Removed app"
                    Intent.ACTION_PACKAGE_REPLACED -> "Updated app"
                    else -> "Changed app"
                }
                JarvisVaultRepository.getInstance(appCtx).logTimeline(
                    topic = "App Registry Updated",
                    category = "System",
                    summary = "$eventLabel: $pkg"
                )
            }
        }
    }

    companion object {
        val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_PACKAGE_ADDED,
            Intent.ACTION_PACKAGE_REMOVED,
            Intent.ACTION_PACKAGE_REPLACED
        )

        fun buildIntentFilter(): IntentFilter {
            return IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
        }
    }
}
