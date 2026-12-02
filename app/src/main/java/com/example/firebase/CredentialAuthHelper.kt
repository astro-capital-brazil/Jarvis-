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
import androidx.credentials.exceptions.NoCredentialException
import com.example.JarvisApplication
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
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
 * Tries the generated R.string resource first; if omitted in headless CI builds,
 * gracefully falls back to DEFAULT_FALLBACK_WEB_CLIENT_ID.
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
            saveSignedInHint(context, result.user?.email ?: idCred.id, result.user?.uid)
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
    val clientId = resolveWebClientId(context) ?: run {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }

    scope.launch {
        try {
            val activityContext = context.findActivity()
                ?: throw IllegalStateException("Google Sign-In requires an active screen context.")

            val primaryRequest = GetCredentialRequest.Builder()
                .addCredentialOption(GetSignInWithGoogleOption.Builder(serverClientId = clientId).build())
                .build()

            val cred = try {
                credentialManager.getCredential(activityContext, primaryRequest).credential
            } catch (e: GetCredentialCancellationException) {
                throw e
            } catch (primaryErr: Throwable) {
                Log.w(TAG, "Primary GetSignInWithGoogleOption failed (${primaryErr.javaClass.simpleName}), trying GetGoogleIdOption picker")
                val fallbackOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(clientId)
                    .setAutoSelectEnabled(false)
                    .build()
                val fallbackRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(fallbackOption)
                    .build()
                credentialManager.getCredential(activityContext, fallbackRequest).credential
            }

            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idCred = GoogleIdTokenCredential.createFrom(cred.data)
                val result = firebaseAuth.signInWithCredential(
                    GoogleAuthProvider.getCredential(idCred.idToken, null)
                ).await()
                saveSignedInHint(context, result.user?.email ?: idCred.id, result.user?.uid)
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type received from Google.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: NoCredentialException) {
            Log.e(TAG, "No Google credential available on device", e)
            onAuthError("No Gmail account found on this device. Add a Gmail account in Phone Settings -> Accounts and try again.")
        } catch (e: Throwable) {
            Log.e(TAG, "Google Sign-In failed", e)
            onAuthError(
                e.localizedMessage
                    ?: "Google Sign-In unavailable right now. Ensure Play Services & internet are enabled and try again."
            )
        }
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
