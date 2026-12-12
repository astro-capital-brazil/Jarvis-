package com.example.hardware

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.ComponentActivity

/**
 * Lightweight translucent Activity invoked by voice ("Jarvis unlock my phone")
 * to wake the screen and ask Android KeyguardManager to dismiss the lock screen.
 * On swipe/unsecured lock screens, this unlocks immediately; on PIN/biometric-secured
 * devices, it wakes the screen and surfaces the system unlock prompt cleanly.
 */
class JarvisUnlockActivity : ComponentActivity() {

    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )

        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km == null || !km.isKeyguardLocked) {
            finishSafely()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                km.requestDismissKeyguard(
                    this,
                    object : KeyguardManager.KeyguardDismissCallback() {
                        override fun onDismissSucceeded() {
                            finishSafely()
                        }

                        override fun onDismissCancelled() {
                            finishSafely()
                        }

                        override fun onDismissError() {
                            finishSafely()
                        }
                    }
                )
            }.onFailure {
                finishSafely()
            }
            // Failsafe cleanup if OS holds dialog longer than 15 seconds
            handler.postDelayed({ if (!isFinishing) finishSafely() }, 15_000L)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD)
            handler.postDelayed({ finishSafely() }, 400L)
        }
    }

    private fun finishSafely() {
        handler.removeCallbacksAndMessages(null)
        if (!isFinishing && !isDestroyed) {
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
