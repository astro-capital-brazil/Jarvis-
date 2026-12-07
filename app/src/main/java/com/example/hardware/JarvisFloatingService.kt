package com.example.hardware

import android.annotation.SuppressLint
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
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import kotlin.math.abs

private const val TAG = "JarvisSiriHudSvc"

/**
 * Dual-purpose WindowManager Overlay Service (`SYSTEM_ALERT_WINDOW`):
 * 1. Compact draggable 46dp "J" Orb (`ACTION_SHOW_FLOATING_ORB`) — lets the user tap once from ANY
 *    screen to trigger instant one-shot voice listening (`JarvisBackgroundService.ACTION_TAP_LISTEN_ONCE`)
 *    without keeping the microphone continuously on in the background.
 * 2. Ephemeral Wake / Status HUD Card (`ACTION_SHOW_SIRI_WAKE`) — shows quick feedback & Stop button
 *    while listening/executing, then auto-dismisses cleanly without affecting the tiny orb.
 */
class JarvisFloatingService : Service() {

    private var windowManager: WindowManager? = null

    // Ephemeral status HUD card
    private var hudCardView: View? = null
    private var statusTextView: TextView? = null
    private var badgeTextView: TextView? = null

    // Compact draggable tiny JARVIS icon orb
    private var floatingOrbView: View? = null
    private var orbBadgeTv: TextView? = null
    private var orbBgDrawable: GradientDrawable? = null
    private var orbParams: WindowManager.LayoutParams? = null
    private var currentOrbState: String = ORB_STATE_IDLE

    private val mainHandler = Handler(Looper.getMainLooper())

    private val autoDismissHudRunnable = Runnable {
        removeHudOverlay()
        stopSelfIfIdle()
    }

    companion object {
        const val ACTION_SHOW_SIRI_WAKE = "com.example.action.SHOW_SIRI_WAKE"
        const val ACTION_UPDATE_SIRI_STATUS = "com.example.action.UPDATE_SIRI_STATUS"
        const val ACTION_HIDE_SIRI_WAKE = "com.example.action.HIDE_SIRI_WAKE"
        const val ACTION_HIDE_BUBBLE = "com.example.action.HIDE_FLOATING_BUBBLE"

        const val ACTION_SHOW_FLOATING_ORB = "com.example.action.SHOW_FLOATING_ORB"
        const val ACTION_HIDE_FLOATING_ORB = "com.example.action.HIDE_FLOATING_ORB"
        const val ACTION_SET_ORB_STATE = "com.example.action.SET_ORB_STATE"

        const val EXTRA_STATUS_TEXT = "extra_siri_status_text"
        const val EXTRA_BADGE_TEXT = "extra_siri_badge_text"
        const val EXTRA_AUTO_HIDE_MS = "extra_siri_auto_hide_ms"
        const val EXTRA_ORB_STATE = "extra_orb_state"

        const val ORB_STATE_IDLE = "IDLE"
        const val ORB_STATE_LISTENING = "LISTENING"
        const val ORB_STATE_THINKING = "THINKING"

        @Volatile
        var isWakeHudVisible: Boolean = false
            private set

        @Volatile
        var isFloatingOrbVisible: Boolean = false
            private set
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action

        when (action) {
            ACTION_HIDE_FLOATING_ORB -> {
                removeOrbOverlay()
                stopSelfIfIdle()
                return START_NOT_STICKY
            }
            ACTION_HIDE_SIRI_WAKE -> {
                mainHandler.removeCallbacks(autoDismissHudRunnable)
                removeHudOverlay()
                stopSelfIfIdle()
                return START_NOT_STICKY
            }
            ACTION_HIDE_BUBBLE -> {
                mainHandler.removeCallbacks(autoDismissHudRunnable)
                removeHudOverlay()
                removeOrbOverlay()
                stopSelf()
                return START_NOT_STICKY
            }
        }

        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "Cannot draw overlay: SYSTEM_ALERT_WINDOW not granted")
            stopSelf()
            return START_NOT_STICKY
        }

        when (action) {
            ACTION_SHOW_FLOATING_ORB -> {
                val initialState = intent.getStringExtra(EXTRA_ORB_STATE) ?: currentOrbState
                showFloatingOrb()
                updateOrbVisualState(initialState)
                return START_STICKY
            }
            ACTION_SET_ORB_STATE -> {
                val state = intent.getStringExtra(EXTRA_ORB_STATE) ?: ORB_STATE_IDLE
                if (floatingOrbView != null) {
                    updateOrbVisualState(state)
                }
                stopSelfIfIdle()
                return if (isFloatingOrbVisible) START_STICKY else START_NOT_STICKY
            }
            else -> {
                val status = intent?.getStringExtra(EXTRA_STATUS_TEXT)
                    ?.takeIf { it.isNotBlank() }
                    ?: "Listening..."
                val badge = intent?.getStringExtra(EXTRA_BADGE_TEXT)
                    ?.takeIf { it.isNotBlank() }
                    ?: "LISTENING"
                val autoHideMs = intent?.getLongExtra(EXTRA_AUTO_HIDE_MS, 15_000L) ?: 15_000L

                showOrUpdateSiriHud(badge = badge, statusText = status, autoHideMs = autoHideMs)
                return if (isFloatingOrbVisible) START_STICKY else START_NOT_STICKY
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showFloatingOrb() {
        if (floatingOrbView != null) return
        val density = resources.displayMetrics.density
        val orbSizePx = (46 * density).toInt()

        val orbBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#EB091220"))
            setStroke((2 * density).toInt(), Color.parseColor("#00E5FF"))
        }

        val letterTv = TextView(this).apply {
            text = "J"
            textSize = 16f
            paint.isFakeBoldText = true
            setTextColor(Color.parseColor("#00E5FF"))
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val orbContainer = FrameLayout(this).apply {
            background = orbBg
            elevation = 10 * density
            contentDescription = "Tap JARVIS icon to listen once"
            addView(letterTv)
        }

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val screenW = resources.displayMetrics.widthPixels
        val params = WindowManager.LayoutParams(
            orbSizePx,
            orbSizePx,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenW - orbSizePx - (14 * density).toInt()
            y = (220 * density).toInt()
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        val tapSlop = 10 * density

        orbContainer.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    params.x = (initialX + dx).coerceIn(0, (screenW - orbSizePx).coerceAtLeast(0))
                    params.y = (initialY + dy).coerceIn(0, (resources.displayMetrics.heightPixels - orbSizePx).coerceAtLeast(0))
                    runCatching { windowManager?.updateViewLayout(orbContainer, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val dx = abs(event.rawX - initialTouchX)
                    val dy = abs(event.rawY - initialTouchY)
                    if (dx < tapSlop && dy < tapSlop) {
                        triggerOneShotTapFromOrb()
                    }
                    true
                }
                else -> false
            }
        }

        orbBgDrawable = orbBg
        orbBadgeTv = letterTv
        orbParams = params
        floatingOrbView = orbContainer

        runCatching {
            windowManager?.addView(orbContainer, params)
            isFloatingOrbVisible = true
        }.onFailure {
            Log.e(TAG, "Failed adding tiny JARVIS floating orb", it)
            floatingOrbView = null
            orbBgDrawable = null
            orbBadgeTv = null
            orbParams = null
            isFloatingOrbVisible = false
        }
    }

    private fun triggerOneShotTapFromOrb() {
        updateOrbVisualState(ORB_STATE_LISTENING)
        runCatching {
            val listenIntent = Intent(this, JarvisBackgroundService::class.java).apply {
                action = JarvisBackgroundService.ACTION_TAP_LISTEN_ONCE
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(this, listenIntent)
            } else {
                startService(listenIntent)
            }
        }.onFailure { err ->
            Log.e(TAG, "Failed launching listen-once from orb", err)
            updateOrbVisualState(ORB_STATE_IDLE)
        }
    }

    private fun updateOrbVisualState(state: String) {
        currentOrbState = state
        val density = resources.displayMetrics.density
        val strokeColor = when (state) {
            ORB_STATE_LISTENING -> Color.parseColor("#FFD166")
            ORB_STATE_THINKING -> Color.parseColor("#10B981")
            else -> Color.parseColor("#00E5FF")
        }
        val fillColor = when (state) {
            ORB_STATE_LISTENING -> Color.parseColor("#F5221608")
            ORB_STATE_THINKING -> Color.parseColor("#F5071E19")
            else -> Color.parseColor("#EB091220")
        }
        orbBgDrawable?.setColor(fillColor)
        orbBgDrawable?.setStroke((2.2f * density).toInt(), strokeColor)
        orbBadgeTv?.setTextColor(strokeColor)
        orbBadgeTv?.text = when (state) {
            ORB_STATE_LISTENING -> "●"
            ORB_STATE_THINKING -> "✦"
            else -> "J"
        }
    }

    private fun showOrUpdateSiriHud(badge: String, statusText: String, autoHideMs: Long) {
        mainHandler.removeCallbacks(autoDismissHudRunnable)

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
                    updateOrbVisualState(ORB_STATE_IDLE)
                    mainHandler.removeCallbacks(autoDismissHudRunnable)
                    removeHudOverlay()
                    stopSelfIfIdle()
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
                stopSelfIfIdle()
                return
            }
        } else {
            badgeTextView?.text = "  •  $badge"
            statusTextView?.text = statusText
        }

        mainHandler.postDelayed(autoDismissHudRunnable, autoHideMs.coerceIn(2000L, 20_000L))
    }

    private fun removeHudOverlay() {
        isWakeHudVisible = false
        hudCardView?.let { v ->
            runCatching { windowManager?.removeView(v) }
        }
        hudCardView = null
        statusTextView = null
        badgeTextView = null
    }

    private fun removeOrbOverlay() {
        isFloatingOrbVisible = false
        floatingOrbView?.let { v ->
            runCatching { windowManager?.removeView(v) }
        }
        floatingOrbView = null
        orbBgDrawable = null
        orbBadgeTv = null
        orbParams = null
    }

    private fun stopSelfIfIdle() {
        if (hudCardView == null && floatingOrbView == null) {
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        removeHudOverlay()
        removeOrbOverlay()
        super.onDestroy()
    }
}
