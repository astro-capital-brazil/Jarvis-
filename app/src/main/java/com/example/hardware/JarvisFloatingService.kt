package com.example.hardware

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

private const val TAG = "JarvisSiriHudSvc"

/**
 * Ephemeral Siri-Style Wake HUD Overlay (`SYSTEM_ALERT_WINDOW`).
 * NEVER shows a persistent floating bubble/icon on screen.
 * Only appears momentarily when the user calls "Jarvis", displays status/prompt
 * ("Yes Boss, how can I help?"), and auto-dismisses cleanly when the task finishes.
 */
class JarvisFloatingService : Service() {

    private var windowManager: WindowManager? = null
    private var hudCardView: View? = null
    private var statusTextView: TextView? = null
    private var badgeTextView: TextView? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val autoDismissRunnable = Runnable {
        removeOverlay()
        stopSelf()
    }

    companion object {
        const val ACTION_SHOW_SIRI_WAKE = "com.example.action.SHOW_SIRI_WAKE"
        const val ACTION_UPDATE_SIRI_STATUS = "com.example.action.UPDATE_SIRI_STATUS"
        const val ACTION_HIDE_SIRI_WAKE = "com.example.action.HIDE_SIRI_WAKE"
        const val ACTION_HIDE_BUBBLE = "com.example.action.HIDE_FLOATING_BUBBLE"
        const val EXTRA_STATUS_TEXT = "extra_siri_status_text"
        const val EXTRA_BADGE_TEXT = "extra_siri_badge_text"
        const val EXTRA_AUTO_HIDE_MS = "extra_siri_auto_hide_ms"

        @Volatile
        var isWakeHudVisible: Boolean = false
            private set
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_HIDE_SIRI_WAKE || action == ACTION_HIDE_BUBBLE) {
            mainHandler.removeCallbacks(autoDismissRunnable)
            removeOverlay()
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "Cannot draw Siri Wake HUD: SYSTEM_ALERT_WINDOW not granted")
            stopSelf()
            return START_NOT_STICKY
        }

        val status = intent?.getStringExtra(EXTRA_STATUS_TEXT)
            ?.takeIf { it.isNotBlank() }
            ?: "Listening..."
        val badge = intent?.getStringExtra(EXTRA_BADGE_TEXT)
            ?.takeIf { it.isNotBlank() }
            ?: "LISTENING"
        val autoHideMs = intent?.getLongExtra(EXTRA_AUTO_HIDE_MS, 15_000L) ?: 15_000L

        showOrUpdateSiriHud(badge = badge, statusText = status, autoHideMs = autoHideMs)
        return START_NOT_STICKY
    }

    private fun showOrUpdateSiriHud(badge: String, statusText: String, autoHideMs: Long) {
        mainHandler.removeCallbacks(autoDismissRunnable)

        if (hudCardView == null) {
            val density = resources.displayMetrics.density
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(
                    (18 * density).toInt(),
                    (14 * density).toInt(),
                    (18 * density).toInt(),
                    (14 * density).toInt()
                )
                background = GradientDrawable().apply {
                    cornerRadius = 24 * density
                    setColor(Color.parseColor("#F408101E"))
                    setStroke((2 * density).toInt(), Color.parseColor("#00E5FF"))
                }
            }

            val headerRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val titleTv = TextView(this).apply {
                text = "J.A.R.V.I.S."
                textSize = 13f
                setTextColor(Color.parseColor("#FFD166"))
                paint.isFakeBoldText = true
            }

            val badgeTv = TextView(this).apply {
                text = "  •  $badge"
                textSize = 11f
                setTextColor(Color.parseColor("#00E5FF"))
            }

            val stopBtn = TextView(this).apply {
                text = "Stop Listening"
                textSize = 11f
                paint.isFakeBoldText = true
                setTextColor(Color.parseColor("#FF5C7C"))
                setPadding((10 * density).toInt(), (6 * density).toInt(), (10 * density).toInt(), (6 * density).toInt())
                background = GradientDrawable().apply {
                    cornerRadius = 12 * density
                    setColor(Color.parseColor("#33FF5C7C"))
                    setStroke((1 * density).toInt(), Color.parseColor("#FF5C7C"))
                }
                setOnClickListener {
                    runCatching {
                        val stopIntent = Intent(this@JarvisFloatingService, JarvisBackgroundService::class.java).apply {
                            action = JarvisBackgroundService.ACTION_STOP_ACTIVE_LISTEN
                        }
                        startService(stopIntent)
                    }
                    mainHandler.removeCallbacks(autoDismissRunnable)
                    removeOverlay()
                    stopSelf()
                }
            }

            val spacer = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
            }

            headerRow.addView(titleTv)
            headerRow.addView(badgeTv)
            headerRow.addView(spacer)
            headerRow.addView(stopBtn)

            val bodyTv = TextView(this).apply {
                text = statusText
                textSize = 15f
                setTextColor(Color.WHITE)
                setPadding(0, (8 * density).toInt(), 0, 0)
            }

            card.addView(headerRow)
            card.addView(bodyTv)

            val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val params = WindowManager.LayoutParams(
                (resources.displayMetrics.widthPixels * 0.90f).toInt(),
                WindowManager.LayoutParams.WRAP_CONTENT,
                windowType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                y = (56 * density).toInt()
            }

            badgeTextView = badgeTv
            statusTextView = bodyTv
            hudCardView = card

            runCatching {
                windowManager?.addView(card, params)
                isWakeHudVisible = true
            }.onFailure {
                Log.e(TAG, "Failed adding Siri Wake HUD window", it)
                hudCardView = null
                isWakeHudVisible = false
                stopSelf()
                return
            }
        } else {
            badgeTextView?.text = "  •  $badge"
            statusTextView?.text = statusText
        }

        mainHandler.postDelayed(autoDismissRunnable, autoHideMs.coerceIn(2500L, 25_000L))
    }

    private fun removeOverlay() {
        isWakeHudVisible = false
        hudCardView?.let { v ->
            runCatching { windowManager?.removeView(v) }
        }
        hudCardView = null
        statusTextView = null
        badgeTextView = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        removeOverlay()
        super.onDestroy()
    }
}
