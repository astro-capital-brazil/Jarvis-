package com.example

import android.app.Application
import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp

private const val TAG = "JarvisApp"
private const val CRASH_PREFS = "jarvis_crash_store"
private const val KEY_LAST_CRASH = "last_uncaught_crash"

class JarvisApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        installCrashRecorder(this)
        tryEnsureFirebase(this)
    }

    companion object {
        @Volatile
        var isFirebaseInitialized: Boolean = false
            private set

        @Volatile
        var firebaseInitError: String? = null
            private set

        fun tryEnsureFirebase(context: Context): Boolean {
            return try {
                val appContext = context.applicationContext ?: context
                val existing = FirebaseApp.getApps(appContext)
                val app = if (existing.isEmpty()) {
                    FirebaseApp.initializeApp(appContext)
                } else {
                    existing.firstOrNull()
                }
                val ready = app != null && FirebaseApp.getApps(appContext).isNotEmpty()
                isFirebaseInitialized = ready
                if (!ready) {
                    firebaseInitError = "Default FirebaseApp is not initialized (missing google-services config on device)."
                    Log.w(TAG, firebaseInitError!!)
                } else {
                    firebaseInitError = null
                }
                ready
            } catch (t: Throwable) {
                isFirebaseInitialized = false
                firebaseInitError = t.localizedMessage ?: t.javaClass.simpleName
                Log.e(TAG, "FirebaseApp.initializeApp(this) failed safely; offline fallback ready", t)
                false
            }
        }

        fun consumeLastCrashReport(context: Context): String? {
            return runCatching {
                val prefs = context.applicationContext.getSharedPreferences(CRASH_PREFS, Context.MODE_PRIVATE)
                val report = prefs.getString(KEY_LAST_CRASH, null)?.takeIf { it.isNotBlank() }
                if (report != null) {
                    prefs.edit().remove(KEY_LAST_CRASH).apply()
                }
                report
            }.getOrNull()
        }

        private fun installCrashRecorder(context: Context) {
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    val summary = buildString {
                        append(throwable.javaClass.simpleName)
                        append(": ")
                        append(throwable.message ?: "Unknown crash")
                        val topFrame = throwable.stackTrace.firstOrNull {
                            it.className.startsWith("com.example")
                        } ?: throwable.stackTrace.firstOrNull()
                        if (topFrame != null) {
                            append(" @ ")
                            append(topFrame.className.substringAfterLast('.'))
                            append(":")
                            append(topFrame.lineNumber)
                        }
                    }
                    context.applicationContext
                        .getSharedPreferences(CRASH_PREFS, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_LAST_CRASH, summary)
                        .commit()
                }
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }
}
