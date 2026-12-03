package com.example.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

fun configureAppCheck(context: Context, intent: Intent?): Boolean {
    return try {
        if (!com.example.JarvisApplication.tryEnsureFirebase(context)) {
            Log.w(TAG, "Firebase disabled - skipping App Check setup safely.")
            return false
        }
        val app = FirebaseApp.getApps(context).firstOrNull() ?: return false
        val persistenceKey = app.persistenceKey
        val prefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )

        val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
        val hasIntentDebugToken = !intentDebugToken.isNullOrEmpty()

        val resId = context.resources.getIdentifier(
            RECAPTCHA_SITE_KEY_RES,
            "string",
            context.packageName
        )
        val siteKey = if (resId != 0) {
            runCatching { context.getString(resId) }.getOrNull()?.trim()?.takeIf { it.isNotBlank() }
        } else null

        val appCheck = FirebaseAppCheck.getInstance()
        appCheck.setTokenAutoRefreshEnabled(true)

        when {
            // 1. Explicit debug token delivered via Intent (AI Studio browser emulator / test harness)
            hasIntentDebugToken -> {
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, intentDebugToken)
                    .commit()
                appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
                Log.d(TAG, "DebugAppCheckProviderFactory installed via Intent extra.")
                true
            }

            // 2. Real device / APK installation: use reCAPTCHA Enterprise with project site key
            !siteKey.isNullOrBlank() -> {
                appCheck.installAppCheckProviderFactory(RecaptchaAppCheckProviderFactory.getInstance(siteKey))
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed with site key.")
                true
            }

            // 3. Debug build fallback if siteKey is missing
            BuildConfig.DEBUG -> {
                appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
                Log.d(TAG, "DebugAppCheckProviderFactory installed as debug fallback.")
                true
            }

            else -> {
                Log.e(TAG, "No App Check provider could be initialized (missing siteKey & not debug).")
                false
            }
        }
    } catch (e: Throwable) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
        false
    }
}

/**
 * Returns the currently saved App Check debug secret (if generated or stored on this device).
 */
fun getAppCheckDebugSecret(context: Context): String? {
    return runCatching {
        val app = FirebaseApp.getApps(context).firstOrNull() ?: return null
        val persistenceKey = app.persistenceKey
        val prefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        prefs.getString(DEBUG_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
    }.getOrNull()
}
