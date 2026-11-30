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
        runCatching {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        }.onFailure { err ->
            Log.e(TAG, "FirebaseApp.initializeApp failed safely on startup", err)
        }
    }

    companion object {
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
