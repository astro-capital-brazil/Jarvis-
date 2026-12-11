package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.util.Log
import com.example.diagnostics.JarvisStepNotifier
import com.google.firebase.FirebaseApp
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

private const val TAG = "JarvisApp"
private const val CRASH_PREFS = "jarvis_crash_store"
private const val KEY_LAST_CRASH = "last_uncaught_crash"

class JarvisApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        if (isCrashProcess(this)) {
            return
        }
        installCrashHandler(this)
        JarvisStepNotifier.recordPass(
            "Boot",
            "Thread.setDefaultUncaughtExceptionHandler",
            "White-screen CrashActivity handler armed in :crash process"
        )
        val firebaseOk = tryEnsureFirebase(this)
        if (firebaseOk) {
            JarvisStepNotifier.recordPass(
                "Firebase",
                "FirebaseApp.initializeApp(this)",
                "Initialized cleanly from google-services.json"
            )
        } else {
            JarvisStepNotifier.recordWarn(
                "Firebase",
                "Firebase Status",
                "Firebase disabled - using local mode"
            )
        }
        runCatching {
            com.example.hardware.JarvisWorkScheduler.ensurePeriodicScheduled(this)
            com.example.hardware.JarvisWorkScheduler.ensureOfflineSyncWhenConnected(this)
            com.example.hardware.JarvisNotificationListenerService.requestRebindSafely(this)
            val vault = com.example.data.JarvisVaultRepository.getInstance(this)
            val settings = vault.loadSettings()
            if (settings.autopilotEnabled || settings.alwaysListeningEnabled) {
                val bgIntent = Intent(this, com.example.hardware.JarvisBackgroundService::class.java).apply {
                    action = com.example.hardware.JarvisBackgroundService.ACTION_SYNC_BACKGROUND_AUTOMATION
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(bgIntent)
                } else {
                    startService(bgIntent)
                }
            }
            if (settings.floatingOrbEnabled && android.provider.Settings.canDrawOverlays(this)) {
                val orbIntent = Intent(this, com.example.hardware.JarvisFloatingService::class.java).apply {
                    action = com.example.hardware.JarvisFloatingService.ACTION_SHOW_FLOATING_ORB
                }
                startService(orbIntent)
            }
        }
    }

    companion object {
        const val FIREBASE_DISABLED_WARN = "Firebase disabled - using local mode"

        @Volatile
        var isFirebaseInitialized: Boolean = false
            private set

        @Volatile
        var firebaseInitError: String? = null
            private set

        private val isHandlingCrash = AtomicBoolean(false)

        fun tryEnsureFirebase(context: Context): Boolean {
            return try {
                val appContext = context.applicationContext ?: context
                val existing = FirebaseApp.getApps(appContext)
                if (existing.isNotEmpty()) {
                    isFirebaseInitialized = true
                    firebaseInitError = null
                    return true
                }
                val options = runCatching {
                    com.google.firebase.FirebaseOptions.fromResource(appContext)
                }.getOrNull() ?: com.google.firebase.FirebaseOptions.Builder()
                    .setProjectId("gen-lang-client-0719298172")
                    .setApplicationId("1:197050621612:android:bf81ef7249779cf2480909")
                    .setApiKey("AIzaSyBr2DJxhO1v00dxqOvpnWzbuL8k7MRFmTo")
                    .setStorageBucket("gen-lang-client-0719298172.firebaseapp.com")
                    .build()

                val app = FirebaseApp.initializeApp(appContext, options)
                val ready = app != null && FirebaseApp.getApps(appContext).isNotEmpty()
                isFirebaseInitialized = ready
                if (!ready) {
                    firebaseInitError = FIREBASE_DISABLED_WARN
                    Log.w(TAG, FIREBASE_DISABLED_WARN)
                } else {
                    firebaseInitError = null
                }
                ready
            } catch (t: Throwable) {
                isFirebaseInitialized = false
                firebaseInitError = FIREBASE_DISABLED_WARN
                Log.w(TAG, "$FIREBASE_DISABLED_WARN (${t.localizedMessage ?: t.javaClass.simpleName})")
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

        fun installCrashHandler(context: Context) {
            val appContext = context.applicationContext ?: context
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                val launched = handleUncaughtCrash(
                    context = appContext,
                    thread = thread,
                    throwable = throwable,
                    terminateProcess = true
                )
                if (!launched) {
                    previousHandler?.uncaughtException(thread, throwable)
                }
            }
        }

        internal fun handleUncaughtCrash(
            context: Context,
            thread: Thread,
            throwable: Throwable,
            terminateProcess: Boolean
        ): Boolean {
            if (!isHandlingCrash.compareAndSet(false, true)) {
                return false
            }
            return try {
                val errorMessage = buildErrorMessage(thread, throwable)
                val stackTrace = Log.getStackTraceString(throwable)
                    .ifBlank { throwable.stackTraceToString() }

                runCatching {
                    Log.e(TAG, "Uncaught exception on ${thread.name}: $errorMessage\n$stackTrace")
                    context.applicationContext
                        .getSharedPreferences(CRASH_PREFS, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_LAST_CRASH, errorMessage)
                        .commit()
                }

                val crashIntent = Intent(context, CrashActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TASK or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION
                    )
                    putExtra(CrashActivity.EXTRA_ERROR_MESSAGE, errorMessage)
                    putExtra(CrashActivity.EXTRA_STACK_TRACE, stackTrace)
                }
                context.startActivity(crashIntent)

                if (terminateProcess) {
                    Process.killProcess(Process.myPid())
                    exitProcess(10)
                }
                true
            } catch (handlerError: Throwable) {
                Log.e(TAG, "Failed to launch CrashActivity", handlerError)
                false
            } finally {
                if (!terminateProcess) {
                    isHandlingCrash.set(false)
                }
            }
        }

        private fun buildErrorMessage(thread: Thread, throwable: Throwable): String {
            val detail = throwable.message?.takeIf { it.isNotBlank() } ?: "No error message"
            return "${throwable.javaClass.name}: $detail (Thread: ${thread.name})"
        }

        private fun isCrashProcess(context: Context): Boolean {
            val processName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching { getProcessName() }.getOrNull()
            } else {
                runCatching {
                    File("/proc/self/cmdline").readText().trim { it <= ' ' || it == '\u0000' }
                }.getOrNull()
            }
            return processName?.endsWith(":crash") == true
        }
    }
}
