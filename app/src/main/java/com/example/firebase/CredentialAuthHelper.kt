package com.example.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.JarvisApplication
import com.example.diagnostics.JarvisStepNotifier
import com.google.android.gms.common.api.ApiException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "Auth"
private const val AUTH_PREFS = "jarvis_auth_session_prefs"
private const val KEY_LAST_EMAIL = "last_signed_in_email"
private const val KEY_LAST_UID = "last_signed_in_uid"
private const val KEY_WAS_SIGNED_IN = "was_explicitly_signed_in"
const val DEFAULT_FALLBACK_WEB_CLIENT_ID = "197050621612-muje44ejf1s4svevndqp51gsffdge9m4.apps.googleusercontent.com"

/**
 * Safely resolves the OAuth Web Client ID for Google Sign-In.
 */
fun resolveWebClientId(context: Context): String? {
    val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    if (resId != 0) {
        val resolved = runCatching { context.getString(resId) }.getOrNull()
        if (!resolved.isNullOrBlank()) return resolved
    }
    return DEFAULT_FALLBACK_WEB_CLIENT_ID
}

/**
 * Unwraps ContextWrappers (such as Compose Dialog ContextThemeWrappers) to locate the host Activity.
 */
tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun getRememberedGoogleEmail(context: Context): String? {
    return context.applicationContext
        .getSharedPreferences(AUTH_PREFS, Context.MODE_PRIVATE)
        .getString(KEY_LAST_EMAIL, null)
        ?.takeIf { it.isNotBlank() }
}

fun getRememberedUserId(context: Context): String? {
    return context.applicationContext
        .getSharedPreferences(AUTH_PREFS, Context.MODE_PRIVATE)
        .getString(KEY_LAST_UID, null)
        ?.takeIf { it.isNotBlank() }
}

fun wasUserPreviouslySignedIn(context: Context): Boolean {
    val prefs = context.applicationContext.getSharedPreferences(AUTH_PREFS, Context.MODE_PRIVATE)
    return prefs.getBoolean(KEY_WAS_SIGNED_IN, false) ||
        !prefs.getString(KEY_LAST_EMAIL, null).isNullOrBlank()
}

private fun saveSignedInHint(context: Context, email: String?, uid: String? = null) {
    context.applicationContext
        .getSharedPreferences(AUTH_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(KEY_WAS_SIGNED_IN, true)
        .apply {
            if (!email.isNullOrBlank()) putString(KEY_LAST_EMAIL, email)
            if (!uid.isNullOrBlank()) putString(KEY_LAST_UID, uid)
        }
        .commit()
}

private fun clearSignedInHint(context: Context) {
    context.applicationContext
        .getSharedPreferences(AUTH_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(KEY_WAS_SIGNED_IN, false)
        .remove(KEY_LAST_EMAIL)
        .remove(KEY_LAST_UID)
        .commit()
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

private fun safeFirebaseAuth(context: Context): FirebaseAuth? {
    if (!JarvisApplication.tryEnsureFirebase(context)) return null
    return runCatching { Firebase.auth }.getOrNull()
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    val firebaseAuth = safeFirebaseAuth(context)
    if (firebaseAuth == null) {
        onUnauthenticated()
        return
    }
    val existingUser = runCatching { firebaseAuth.currentUser }.getOrNull()
    if (existingUser != null) {
        saveSignedInHint(context, existingUser.email, existingUser.uid)
        JarvisStepNotifier.recordPass(
            "Firebase Auth",
            "Session Restored",
            "Signed in as ${existingUser.email ?: existingUser.uid}"
        )
        onAuthSuccess()
        return
    }
    val clientId = resolveWebClientId(context) ?: run {
        onUnauthenticated()
        return
    }

    val activityContext = context.findActivity() ?: context
    val wasSignedInBefore = context.applicationContext
        .getSharedPreferences(AUTH_PREFS, Context.MODE_PRIVATE)
        .getBoolean(KEY_WAS_SIGNED_IN, false)

    scope.launch {
        kotlinx.coroutines.delay(180L)
        val hydratedUser = runCatching { safeFirebaseAuth(context)?.currentUser }.getOrNull()
        if (hydratedUser != null) {
            saveSignedInHint(context, hydratedUser.email, hydratedUser.uid)
            JarvisStepNotifier.recordPass(
                "Firebase Auth",
                "Session Restored",
                "Signed in as ${hydratedUser.email ?: hydratedUser.uid}"
            )
            onAuthSuccess()
            return@launch
        }

        // Stage 1: Fast silent check for previously authorized Google account
        val primarySuccess = withTimeoutOrNull(3500L) {
            tryCredentialSignIn(
                context = activityContext,
                credentialManager = credentialManager,
                clientId = clientId,
                filterByAuthorized = true
            )
        } == true
        if (primarySuccess) {
            onAuthSuccess()
            return@launch
        }

        // Stage 2: If APK update/reinstall reset Credential Manager's authorized filter cache
        // and the user previously signed in, silently auto-select matching Google account
        if (wasSignedInBefore) {
            val fallbackSuccess = withTimeoutOrNull(4500L) {
                tryCredentialSignIn(
                    context = activityContext,
                    credentialManager = credentialManager,
                    clientId = clientId,
                    filterByAuthorized = false
                )
            } == true
            if (fallbackSuccess) {
                onAuthSuccess()
                return@launch
            }
        }

        onUnauthenticated()
    }
}

private suspend fun tryCredentialSignIn(
    context: Context,
    credentialManager: CredentialManager,
    clientId: String,
    filterByAuthorized: Boolean
): Boolean {
    val firebaseAuth = safeFirebaseAuth(context) ?: return false
    return try {
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(filterByAuthorized)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        val cred = credentialManager.getCredential(context, request).credential
        if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val idCred = GoogleIdTokenCredential.createFrom(cred.data)
            val result = firebaseAuth.signInWithCredential(
                GoogleAuthProvider.getCredential(idCred.idToken, null)
            ).await()
            val signedEmail = result.user?.email ?: idCred.id
            saveSignedInHint(context, signedEmail, result.user?.uid)
            JarvisStepNotifier.recordPass("Firebase Auth", "Auto Google Sign-In", "Signed in as $signedEmail")
            true
        } else {
            false
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Log.d(TAG, "Auto sign-in stage (authorizedOnly=$filterByAuthorized) skipped: ${e.message}")
        false
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val firebaseAuth = safeFirebaseAuth(context)
    if (firebaseAuth == null) {
        onAuthError("${JarvisApplication.FIREBASE_DISABLED_WARN}. Please continue in Offline Mode.")
        return
    }
    val clientId = resolveWebClientId(context) ?: DEFAULT_FALLBACK_WEB_CLIENT_ID

    scope.launch {
        val activityContext = context.findActivity() ?: context
        try {
            val primaryRequest = GetCredentialRequest.Builder()
                .addCredentialOption(GetSignInWithGoogleOption.Builder(serverClientId = clientId).build())
                .build()

            val cred = credentialManager.getCredential(activityContext, primaryRequest).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idCred = GoogleIdTokenCredential.createFrom(cred.data)
                val result = firebaseAuth.signInWithCredential(
                    GoogleAuthProvider.getCredential(idCred.idToken, null)
                ).await()
                val signedEmail = result.user?.email ?: idCred.id
                saveSignedInHint(context, signedEmail, result.user?.uid)
                JarvisStepNotifier.recordPass(
                    "Firebase Auth",
                    "Google Sign-In",
                    "Signed in as $signedEmail (uid=${result.user?.uid?.take(8)})"
                )
                onAuthSuccess()
                return@launch
            }
            val unexpectedMsg = "Unsupported Google credential type returned: ${cred.type}"
            JarvisStepNotifier.recordWarn("Firebase Auth", "Credential Type", unexpectedMsg)
            onAuthError(unexpectedMsg)
        } catch (e: GetCredentialCancellationException) {
            handleCredentialCancellation(context, e, onAuthError, onAuthCancelled)
        } catch (e: NoCredentialException) {
            // Single non-filtered GetGoogleIdOption fallback if SignInWithGoogle sheet finds no credential
            Log.w(TAG, "Primary SignInWithGoogle returned NoCredentialException; trying GetGoogleIdOption fallback", e)
            val fallbackResult = runCatching {
                val fallbackOpt = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(clientId)
                    .setAutoSelectEnabled(false)
                    .build()
                val fallbackReq = GetCredentialRequest.Builder()
                    .addCredentialOption(fallbackOpt)
                    .build()
                val fallbackCred = credentialManager.getCredential(activityContext, fallbackReq).credential
                if (fallbackCred is CustomCredential && fallbackCred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val idCred = GoogleIdTokenCredential.createFrom(fallbackCred.data)
                    val res = firebaseAuth.signInWithCredential(
                        GoogleAuthProvider.getCredential(idCred.idToken, null)
                    ).await()
                    val signedEmail = res.user?.email ?: idCred.id
                    saveSignedInHint(context, signedEmail, res.user?.uid)
                    JarvisStepNotifier.recordPass("Firebase Auth", "Google Sign-In", "Signed in as $signedEmail")
                    true
                } else {
                    false
                }
            }
            if (fallbackResult.getOrDefault(false)) {
                onAuthSuccess()
            } else {
                val err = fallbackResult.exceptionOrNull() ?: e
                if (err is GetCredentialCancellationException) {
                    handleCredentialCancellation(context, err, onAuthError, onAuthCancelled)
                } else {
                    val mapped = mapGoogleSignInFailure(err)
                    JarvisStepNotifier.recordWarn("Firebase Auth", "Sign-In Failed", mapped)
                    onAuthError(mapped)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.e(TAG, "Google Sign-In failed cleanly with real exception", e)
            val mapped = mapGoogleSignInFailure(e)
            JarvisStepNotifier.recordWarn("Firebase Auth", "Sign-In Failed", mapped)
            onAuthError(mapped)
        }
    }
}

private fun handleCredentialCancellation(
    context: Context,
    e: GetCredentialCancellationException,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit
) {
    Log.w(TAG, "Google Sign-In cancelled or rejected by Play Services: ${e.message}", e)
    val runtimeSha1 = com.example.hardware.JarvisDiagnostics.computeApkSha1Fingerprint(context)
    val matchesRegistered = runtimeSha1 != null &&
        com.example.hardware.JarvisDiagnostics.REGISTERED_FIREBASE_SHA1S.any { it.equals(runtimeSha1, ignoreCase = true) }
    if (runtimeSha1 != null && !matchesRegistered) {
        val shaErr = "Play Services cancelled sign-in because this APK's SHA-1 ($runtimeSha1) does not match Firebase (${com.example.hardware.JarvisDiagnostics.REGISTERED_FIREBASE_SHA1S.joinToString(" or ")}). Copy APK SHA-1 in Live Diagnostics to add it in Firebase Console, or rebuild with debug.keystore.base64."
        JarvisStepNotifier.recordWarn("Firebase Auth", "APK SHA-1 Mismatch", shaErr)
        onAuthError(shaErr)
    } else {
        JarvisStepNotifier.recordWarn(
            "Firebase Auth",
            "Sign-In Cancelled / OAuth",
            e.localizedMessage ?: "Account selection cancelled or APK SHA-1 does not match OAuth client"
        )
        onAuthCancelled()
    }
}

internal fun mapGoogleSignInFailure(err: Throwable): String {
    val apiEx = generateSequence(err) { it.cause }.filterIsInstance<ApiException>().firstOrNull()
    val fbAuthEx = generateSequence(err) { it.cause }.filterIsInstance<FirebaseAuthException>().firstOrNull()
    val fbNetEx = generateSequence(err) { it.cause }.filterIsInstance<FirebaseNetworkException>().firstOrNull()
    val credEx = generateSequence(err) { it.cause }.filterIsInstance<GetCredentialException>().firstOrNull()
    val rawMsg = (err.localizedMessage ?: err.message ?: err.javaClass.simpleName).trim()

    return when {
        fbNetEx != null ->
            "Network error reaching Firebase Auth. Enable Wi-Fi or Mobile Data and try again."
        apiEx != null -> when (apiEx.statusCode) {
            10, 12500 ->
                "Google OAuth SHA-1 / Web Client configuration mismatch (code ${apiEx.statusCode}). Open Diagnostics to verify this APK's SHA-1 fingerprint."
            7 -> "Network connection error during Google Sign-In (code 7). Check internet and retry."
            16 -> "Google Sign-In dialog interrupted (code 16). Retry or check APK SHA-1 in Diagnostics."
            else -> "Google Play Services error (${apiEx.statusCode}): $rawMsg"
        }
        fbAuthEx != null ->
            "Firebase Auth rejected sign-in (${fbAuthEx.errorCode}): ${fbAuthEx.localizedMessage ?: rawMsg}"
        rawMsg.contains("[10]") || rawMsg.contains("DEVELOPER_ERROR", ignoreCase = true) ||
            rawMsg.contains("SHA", ignoreCase = true) ->
            "APK signing certificate SHA-1 mismatch ($rawMsg). Check Diagnostics for the expected vs current APK SHA-1."
        credEx is NoCredentialException ->
            "No eligible Google account credential returned. Check Google Play Services / internet and try again."
        rawMsg.isNotBlank() -> "Google Sign-In failed: $rawMsg"
        else -> "Google Sign-In failed. Run Live Diagnostics to inspect Firebase & SHA-1 status."
    }
}

fun signOut(
    context: Context? = null,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    if (context != null) {
        clearSignedInHint(context)
    }
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                if (context != null) {
                    safeFirebaseAuth(context)?.let { auth -> runCatching { auth.signOut() } }
                } else {
                    runCatching { Firebase.auth.signOut() }
                }
                onSignOutComplete()
            }
        }
    }
}
