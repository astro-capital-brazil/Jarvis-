package com.example.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.tasks.await

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

@Volatile
private var appCheckInstalled: Boolean = false

@Volatile
private var activeProviderMode: String = "unconfigured"

@Synchronized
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

        // Avoid re-installing / overwriting an existing provider (especially Intent debug provider)
        if (appCheckInstalled && !hasIntentDebugToken) {
            return true
        }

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
                activeProviderMode = "debug_intent"
                appCheckInstalled = true
                Log.d(TAG, "DebugAppCheckProviderFactory installed via Intent extra.")
                true
            }

            // 2. Real device / APK installation: use reCAPTCHA Enterprise with project site key
            !siteKey.isNullOrBlank() -> {
                appCheck.installAppCheckProviderFactory(RecaptchaAppCheckProviderFactory.getInstance(siteKey))
                activeProviderMode = "recaptcha_enterprise"
                appCheckInstalled = true
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed with site key.")
                true
            }

            // 3. Debug build fallback if siteKey is missing
            BuildConfig.DEBUG -> {
                appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
                activeProviderMode = "debug_fallback"
                appCheckInstalled = true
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

fun isAppCheckConfigured(): Boolean = appCheckInstalled

fun getAppCheckProviderMode(): String = activeProviderMode

data class AppCheckLiveProbeResult(
    val ok: Boolean,
    val providerMode: String,
    val message: String
)

suspend fun probeLiveAppCheckToken(context: Context): AppCheckLiveProbeResult {
    return try {
        if (!configureAppCheck(context, null)) {
            return AppCheckLiveProbeResult(
                ok = false,
                providerMode = activeProviderMode,
                message = "App Check provider not configured."
            )
        }
        val tokenResult = FirebaseAppCheck.getInstance().getAppCheckToken(false).await()
        val rawToken = tokenResult.token
        if (rawToken.isNotBlank()) {
            AppCheckLiveProbeResult(
                ok = true,
                providerMode = activeProviderMode,
                message = "Valid token obtained ($activeProviderMode, ${rawToken.length} chars)."
            )
        } else {
            AppCheckLiveProbeResult(
                ok = false,
                providerMode = activeProviderMode,
                message = "Empty App Check token returned ($activeProviderMode)."
            )
        }
    } catch (e: Throwable) {
        val msg = e.localizedMessage ?: e.javaClass.simpleName
        val hint = if (msg.contains("403", true) || msg.contains("attestation", true) || msg.contains("recaptcha", true) || msg.contains("App Check", true)) {
            " Ensure reCAPTCHA Enterprise / Debug secret is registered for SHA-1 ${com.example.hardware.JarvisDiagnostics.EXPECTED_FIREBASE_SHA1} in Firebase Console > App Check."
        } else ""
        AppCheckLiveProbeResult(
            ok = false,
            providerMode = activeProviderMode,
            message = "Token error ($activeProviderMode): $msg.$hint"
        )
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
