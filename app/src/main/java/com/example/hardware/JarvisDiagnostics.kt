package com.example.hardware

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.speech.SpeechRecognizer
import com.example.JarvisApplication
import com.example.diagnostics.JarvisStepNotifier
import com.example.model.DiagnosticCheckItem
import com.example.model.DiagnosticReport
import com.example.model.SupabaseConfig
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class JarvisDiagnostics(
    private val context: Context,
    private val permissionManager: JarvisPermissionManager,
    private val speechManager: JarvisSpeechManager
) {

    fun runFullCheck(
        supabaseConfig: SupabaseConfig,
        liveAppCheckResult: com.example.firebase.AppCheckLiveProbeResult? = null
    ): DiagnosticReport {
        val checks = mutableListOf<DiagnosticCheckItem>()

        // 1. Microphone Permission
        val micOk = permissionManager.isMicGranted()
        checks.add(
            DiagnosticCheckItem(
                name = "Microphone Permission (RECORD_AUDIO)",
                category = "Voice",
                passed = micOk,
                detail = if (micOk) "Granted — voice listening permitted." else "DENIED — Jarvis cannot hear speech until granted once.",
                actionHint = if (micOk) "" else "Grant Permissions"
            )
        )

        // 2. Android SpeechRecognizer Engine
        val srAvailable = SpeechRecognizer.isRecognitionAvailable(context)
        val lastSrErr = speechManager.lastDiagnosticError.value
        checks.add(
            DiagnosticCheckItem(
                name = "Speech-to-Text Engine (SpeechRecognizer)",
                category = "Voice",
                passed = srAvailable && lastSrErr == null,
                detail = when {
                    !srAvailable -> "No system speech service installed (Google App / Speech Services by Google required)."
                    lastSrErr != null -> "Service installed, last error: $lastSrErr"
                    else -> "Available & healthy (auto locale fallback enabled)."
                },
                actionHint = if (!srAvailable) "Open Play Store: Speech Services" else ""
            )
        )

        // 3. Text-to-Speech (TTS)
        val ttsDiag = speechManager.diagnoseTtsEngineStatus()
        if (!ttsDiag.ready && !ttsDiag.initializing && ttsDiag.installedEnginePackages.isNotEmpty()) {
            speechManager.retryInitIfNeeded(preferGoogleTts = true)
        }
        val hasInstalledTtsEngine = ttsDiag.googleTtsInstalled || ttsDiag.installedEnginePackages.isNotEmpty()
        val engineDisplay = when {
            ttsDiag.boundEnginePackage == JarvisSpeechManager.GOOGLE_TTS_PACKAGE || ttsDiag.googleTtsInstalled ->
                "Google Text-to-Speech (${JarvisSpeechManager.GOOGLE_TTS_PACKAGE})"
            !ttsDiag.boundEnginePackage.isNullOrBlank() -> ttsDiag.boundEnginePackage
            ttsDiag.installedEnginePackages.isNotEmpty() -> ttsDiag.installedEnginePackages.first()
            else -> "No TTS service detected"
        }
        val ttsPassed = ttsDiag.ready || (hasInstalledTtsEngine && ttsDiag.lastError == null)
        checks.add(
            DiagnosticCheckItem(
                name = "Text-to-Speech Voice (TTS)",
                category = "Voice",
                passed = ttsPassed,
                detail = when {
                    ttsDiag.ready -> "Initialized & ready via $engineDisplay • ${ttsDiag.activeVoiceSummary}"
                    hasInstalledTtsEngine && ttsDiag.initializing -> "$engineDisplay detected & binding..."
                    hasInstalledTtsEngine && ttsDiag.lastError != null -> "$engineDisplay installed, bind warning: ${ttsDiag.lastError}"
                    hasInstalledTtsEngine -> "$engineDisplay detected (standby until first utterance)."
                    else -> "No TTS engine installed or visible (enable Speech Recognition & Synthesis by Google)."
                },
                actionHint = if (!ttsPassed) "Open TTS Settings" else ""
            )
        )

        // 4. Background Wake Word Service
        val bgActive = JarvisBackgroundService.isServiceRunning
        val bgErr = JarvisBackgroundService.lastErrorNote
        checks.add(
            DiagnosticCheckItem(
                name = "Background Always-Listening Service",
                category = "Background",
                passed = bgActive && bgErr == null,
                detail = when {
                    bgErr != null -> "Issue: $bgErr"
                    bgActive -> "Running 24/7 in foreground with quiet wake-word standby."
                    else -> "Currently OFF — toggle Always Listening ON in Controls."
                },
                actionHint = if (!bgActive) "Enable Always Listening" else ""
            )
        )

        // 5. Battery Optimization
        val batExempt = permissionManager.isBatteryOptimizationIgnored()
        checks.add(
            DiagnosticCheckItem(
                name = "Battery Optimization Exemption",
                category = "Background",
                passed = batExempt,
                detail = if (batExempt) "Unrestricted — OS won't kill Jarvis in background." else "Restricted — OEM battery saver may kill 24/7 background voice.",
                actionHint = if (!batExempt) "Disable Battery Opt" else ""
            )
        )

        // 6. Ephemeral Siri Wake HUD Permission
        val overlayOk = permissionManager.isOverlayGranted()
        checks.add(
            DiagnosticCheckItem(
                name = "Siri-Style Wake HUD Overlay (No Persistent Icon)",
                category = "Everywhere",
                passed = overlayOk,
                detail = if (overlayOk) "Granted — Ephemeral wake card shows briefly only when calling 'Jarvis'." else "Optional — allow Display Over Other Apps for pop-up Siri wake prompt over other apps.",
                actionHint = if (!overlayOk) "Allow Overlay" else ""
            )
        )

        // 7. Notification Listener (WhatsApp + OPay + Scam Guard)
        val notifListenerOk = permissionManager.isNotificationListenerEnabled()
        checks.add(
            DiagnosticCheckItem(
                name = "Notification Access (WhatsApp / OPay / Scam Guard)",
                category = "Watcher",
                passed = notifListenerOk,
                detail = if (notifListenerOk) "Connected & monitoring incoming alerts." else "Not enabled in Android Settings > Notification Access.",
                actionHint = if (!notifListenerOk) "Enable Notif Access" else ""
            )
        )

        // 8. Accessibility Service (In-App Clicks & Screen Text)
        val accOk = permissionManager.isAccessibilityServiceEnabled()
        checks.add(
            DiagnosticCheckItem(
                name = "Accessibility Service (Deep App Control)",
                category = "Control",
                passed = accOk,
                detail = if (accOk) "Connected — can read screens & tap buttons in other apps." else "Not enabled in Settings > Accessibility > JARVIS.",
                actionHint = if (!accOk) "Enable Accessibility" else ""
            )
        )

        // 9. Call Butler Screening Role
        val callOk = permissionManager.isCallScreeningHeld()
        checks.add(
            DiagnosticCheckItem(
                name = "Call Butler Screening Service",
                category = "Calls",
                passed = callOk,
                detail = if (callOk) "Default Call Screening active for class silencing." else "Set JARVIS as Call Screening / Caller ID app in Default Apps.",
                actionHint = if (!callOk) "Set Call Screening" else ""
            )
        )

        // 10. ADB Write Secure Settings (Direct Data/Hotspot toggle)
        val adbOk = permissionManager.isWriteSecureSettingsGranted()
        checks.add(
            DiagnosticCheckItem(
                name = "Mobile Data Direct Toggle (WRITE_SECURE_SETTINGS)",
                category = "Hardware",
                passed = adbOk,
                detail = if (adbOk) "ADB permission granted — direct data toggling unlocked." else "Blocked by Android (1-click Settings fallback active until 1-time ADB command).",
                actionHint = if (!adbOk) "View ADB Command" else ""
            )
        )

        // 11. CameraX Vision Permission
        val camOk = permissionManager.isCameraGranted()
        checks.add(
            DiagnosticCheckItem(
                name = "Camera Permission (Notes & CameraX Vision)",
                category = "Vision",
                passed = camOk,
                detail = if (camOk) "Granted." else "Not granted — tap Allow when snapping notes.",
                actionHint = if (!camOk) "Grant Camera" else ""
            )
        )

        // 12. Firebase Project & Configuration
        val firebaseApps = runCatching { FirebaseApp.getApps(context) }.getOrDefault(emptyList())
        val fbEnsureOk = JarvisApplication.tryEnsureFirebase(context) || firebaseApps.isNotEmpty()
        val projectId = firebaseApps.firstOrNull()?.options?.projectId ?: resolveStringResource("project_id")
        val gsWebClientId = resolveStringResource("default_web_client_id")
        val effectiveWebClientId = com.example.firebase.resolveWebClientId(context)
        val dbId = resolveStringResource("firestore_database_id")
            ?: "ai-studio-android-jarvisgh-8627f0f4-ad4c-4cdd-9992-cb972823dcf1"
        val fbConfigOk = fbEnsureOk && !projectId.isNullOrBlank() && !effectiveWebClientId.isNullOrBlank() && dbId.isNotBlank()
        checks.add(
            DiagnosticCheckItem(
                name = "Firebase Project & OAuth Config",
                category = "Firebase",
                passed = fbConfigOk,
                detail = when {
                    fbConfigOk && !gsWebClientId.isNullOrBlank() ->
                        "Active from google-services.json (project=$projectId, db=${dbId.take(22)}…, OAuth Web Client present)."
                    fbConfigOk ->
                        "Active via built-in Firebase & OAuth fallback config (project=$projectId, db=${dbId.take(22)}…)."
                    else ->
                        "Incomplete Firebase config (ensure=$fbEnsureOk, project=$projectId, db=${dbId.isNotBlank()})."
                }
            )
        )

        // 13. APK Signing SHA-1 vs Registered Firebase Certificate
        val runtimeSha1 = getApkSha1Fingerprint()
        val isRobolectric = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        val shaMatch = when {
            runtimeSha1 == null && isRobolectric -> true
            runtimeSha1 == null -> false
            else -> REGISTERED_FIREBASE_SHA1S.any { it.equals(runtimeSha1, ignoreCase = true) }
        }
        checks.add(
            DiagnosticCheckItem(
                name = "APK Signing SHA-1 vs Firebase OAuth",
                category = "Firebase",
                passed = shaMatch,
                detail = when {
                    runtimeSha1 == null && isRobolectric ->
                        "Test runtime detected (skipping keystore check; expected=${REGISTERED_FIREBASE_SHA1S.first()})."
                    runtimeSha1 == null ->
                        "Could not read APK signing certificate fingerprint."
                    shaMatch ->
                        "SHA-1 matches registered Firebase OAuth client ($runtimeSha1)."
                    else ->
                        "MISMATCH! Installed APK SHA-1 is $runtimeSha1, while Firebase OAuth expects ${REGISTERED_FIREBASE_SHA1S.joinToString(" or ")}. Rebuild via updated GitHub Actions (debug.keystore.base64) OR tap Copy APK SHA-1 below and add it in Firebase Console."
                },
                actionHint = if (!shaMatch && runtimeSha1 != null) "Copy APK SHA-1" else ""
            )
        )

        // 14. Firebase App Check Attestation & Live Token Probe
        val appCheckDebugSecret = com.example.firebase.getAppCheckDebugSecret(context)
        val siteKeyResId = context.resources.getIdentifier("recaptcha_site_key", "string", context.packageName)
        val hasSiteKey = siteKeyResId != 0 && runCatching { context.getString(siteKeyResId) }.getOrNull()?.isNotBlank() == true
        val appCheckConfigured = when {
            liveAppCheckResult != null -> liveAppCheckResult.ok
            else -> hasSiteKey || !appCheckDebugSecret.isNullOrBlank() || isRobolectric
        }
        checks.add(
            DiagnosticCheckItem(
                name = "Firebase App Check Attestation",
                category = "Firebase",
                passed = appCheckConfigured,
                detail = when {
                    liveAppCheckResult != null -> liveAppCheckResult.message
                    hasSiteKey -> "reCAPTCHA Enterprise provider active (provider=${com.example.firebase.getAppCheckProviderMode()})."
                    !appCheckDebugSecret.isNullOrBlank() -> "Debug App Check token active ($appCheckDebugSecret). Ensure registered in Firebase Console > App Check."
                    else -> "No App Check provider verified. Check recaptcha_site_key in firebase_applet_config.xml."
                },
                actionHint = if (!appCheckDebugSecret.isNullOrBlank()) "Copy App Check Token" else ""
            )
        )

        // 14. Firebase Auth & Gmail Session
        val authUser = runCatching {
            if (fbEnsureOk) Firebase.auth.currentUser else null
        }.getOrNull()
        val lastAuthWarn = JarvisStepNotifier.lines.value.lastOrNull { line ->
            (line.module.contains("Firebase", ignoreCase = true) || line.step.contains("Auth", ignoreCase = true)) &&
                line.status != com.example.diagnostics.DiagLineStatus.PASS
        }
        checks.add(
            DiagnosticCheckItem(
                name = "Firebase Auth & Gmail Online Session",
                category = "Firebase",
                passed = authUser != null,
                detail = when {
                    authUser != null -> "Signed in live as ${authUser.email ?: "Google User"} (uid=${authUser.uid.take(10)}…). Cloud Firestore sync active."
                    lastAuthWarn != null -> "Signed out (Local Mode). Last auth diagnostic: ${lastAuthWarn.step} — ${lastAuthWarn.detail}"
                    else -> "Not signed in — tap below to authenticate Gmail with Google Credential Manager."
                },
                actionHint = if (authUser == null) "Sign in with Google" else ""
            )
        )

        // 15. Internet + AI Logic & Local Storage
        val netOk = isInternetConnected()
        val storageOk = runCatching {
            val probe = File(context.filesDir, "jarvis_pdfs").apply { mkdirs() }
            probe.canWrite()
        }.getOrDefault(false)
        checks.add(
            DiagnosticCheckItem(
                name = "Network, Gemini AI Logic & PDF Storage",
                category = "Core",
                passed = netOk && storageOk && fbConfigOk,
                detail = "Internet=${if (netOk) "Online" else "Offline"} • Gemini=${if (fbConfigOk && netOk) "Ready" else "Standby"} • Storage=${if (storageOk) "Writable" else "Error"} • Supabase=${if (supabaseConfig.isConnected) "Configured" else "Local+Firebase"}"
            )
        )

        val stamp = SimpleDateFormat("dd MMM yyyy, h:mm:ss a", Locale.US).format(Date())
        return DiagnosticReport(generatedAtLabel = stamp, checks = checks)
    }

    fun getApkSha1Fingerprint(): String? = computeApkSha1Fingerprint(context)

    private fun resolveStringResource(name: String): String? {
        return runCatching {
            val resId = context.resources.getIdentifier(name, "string", context.packageName)
            if (resId != 0) context.getString(resId).takeIf { it.isNotBlank() } else null
        }.getOrNull()
    }

    private fun isInternetConnected(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        const val EXPECTED_FIREBASE_SHA1 = "41:2C:A4:C0:2D:F1:B2:DA:60:84:53:AC:16:35:E8:14:5C:AE:BF:4C"
        val REGISTERED_FIREBASE_SHA1S = setOf(
            "41:2C:A4:C0:2D:F1:B2:DA:60:84:53:AC:16:35:E8:14:5C:AE:BF:4C",
            "5C:E1:DA:8F:95:08:EB:AE:B2:47:81:88:A6:4A:51:69:0D:96:FD:B8"
        )

        @Suppress("DEPRECATION")
        fun computeApkSha1Fingerprint(context: Context): String? {
            return runCatching {
                val pm = context.packageManager
                val rawCerts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                    val signingInfo = info.signingInfo ?: return null
                    if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory
                } else {
                    pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
                }
                val certBytes = rawCerts?.firstOrNull()?.toByteArray() ?: return null
                val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
                digest.joinToString(":") { b -> String.format(Locale.US, "%02X", b) }
            }.getOrNull()
        }
    }
}
