package com.example.hardware

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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

    // Ephemeral status HUD card with animated Arc Reactor
    private var hudCardView: View? = null
    private var statusTextView: TextView? = null
    private var badgeTextView: TextView? = null
    private var arcReactorView: ArcReactorCanvasView? = null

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

        const val ACTION_UPDATE_HUD_RMS = "com.example.action.UPDATE_HUD_RMS"
        const val EXTRA_RMS_LEVEL = "extra_rms_level"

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
            ACTION_UPDATE_HUD_RMS -> {
                val rms = intent.getFloatExtra(EXTRA_RMS_LEVEL, 0f)
                arcReactorView?.setLiveRms(rms)
                return if (isFloatingOrbVisible) START_STICKY else START_NOT_STICKY
            }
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
        val orbSizePx = (44 * density).toInt()

        val orbBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#EB091220"))
            setStroke((1.8f * density).toInt(), Color.parseColor("#00E5FF"))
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
            elevation = 8 * density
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
            x = screenW - orbSizePx - (12 * density).toInt()
            y = (200 * density).toInt()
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
        orbBgDrawable?.setStroke((1.8f * density).toInt(), strokeColor)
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
            val topRadius = 24f * density
            val rootCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(
                    (18 * density).toInt(),
                    (16 * density).toInt(),
                    (18 * density).toInt(),
                    0
                )
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadii = floatArrayOf(
                        topRadius, topRadius,
                        topRadius, topRadius,
                        0f, 0f,
                        0f, 0f
                    )
                    setColor(Color.parseColor("#F511141B"))
                    setStroke((1.2f * density).toInt(), Color.parseColor("#33FFFFFF"))
                }
            }

            val innerRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            // Animated concentric Arc Reactor Canvas View
            val reactorSizePx = (44 * density).toInt()
            val reactor = ArcReactorCanvasView(this).apply {
                layoutParams = LinearLayout.LayoutParams(reactorSizePx, reactorSizePx).apply {
                    setMargins(0, 0, (12 * density).toInt(), 0)
                }
                setHudMode(badge)
            }
            innerRow.addView(reactor)
            arcReactorView = reactor

            val textColumn = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val headerRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val titleTv = TextView(this).apply {
                text = "J.A.R.V.I.S."
                textSize = 12f
                setTextColor(Color.parseColor("#FFD166"))
                paint.isFakeBoldText = true
            }

            val badgeTv = TextView(this).apply {
                text = "  •  $badge"
                textSize = 11f
                setTextColor(Color.parseColor("#00E5FF"))
            }

            val stopBtn = TextView(this).apply {
                text = "Stop"
                textSize = 11f
                paint.isFakeBoldText = true
                setTextColor(Color.parseColor("#FF5C7C"))
                setPadding((8 * density).toInt(), (3 * density).toInt(), (8 * density).toInt(), (3 * density).toInt())
                background = GradientDrawable().apply {
                    cornerRadius = 8 * density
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

            val displayStatus = statusText.ifBlank { "Hi, how can I help?" }
            val bodyTv = TextView(this).apply {
                text = displayStatus
                textSize = 14f
                setTextColor(Color.WHITE)
                maxLines = 3
                setPadding(0, (4 * density).toInt(), 0, 0)
            }

            textColumn.addView(headerRow)
            textColumn.addView(bodyTv)
            innerRow.addView(textColumn)
            rootCard.addView(innerRow)

            // Bottom multi-color glowing edge bar (Google Assistant style bottom lightbar)
            val glowingBar = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (5 * density).toInt()
                ).apply {
                    setMargins(0, (14 * density).toInt(), 0, 0)
                }
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(
                        Color.parseColor("#4285F4"), // Google Blue
                        Color.parseColor("#EA4335"), // Google Red
                        Color.parseColor("#FBBC05"), // Google Yellow
                        Color.parseColor("#34A853")  // Google Green
                    )
                )
            }
            rootCard.addView(glowingBar)

            val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                windowType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                y = 0
            }

            badgeTextView = badgeTv
            statusTextView = bodyTv
            hudCardView = rootCard

            runCatching {
                windowManager?.addView(rootCard, params)
                isWakeHudVisible = true
            }.onFailure {
                Log.e(TAG, "Failed adding Siri Wake HUD window", it)
                hudCardView = null
                arcReactorView?.stopAnimation()
                arcReactorView = null
                isWakeHudVisible = false
                stopSelfIfIdle()
                return
            }
        } else {
            badgeTextView?.text = "  •  $badge"
            statusTextView?.text = statusText
            arcReactorView?.setHudMode(badge)
        }

        mainHandler.postDelayed(autoDismissHudRunnable, autoHideMs.coerceIn(2000L, 20_000L))
    }

    private fun removeHudOverlay() {
        isWakeHudVisible = false
        arcReactorView?.stopAnimation()
        arcReactorView = null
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

    override fun onTaskRemoved(rootIntent: Intent?) {
        val prefs = getSharedPreferences("jarvis_vault_store", MODE_PRIVATE)
        val orbEnabled = prefs.getBoolean("setting_floating_orb_enabled", true)
        if (orbEnabled && Settings.canDrawOverlays(this)) {
            scheduleFloatingOrbRestart()
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun scheduleFloatingOrbRestart() {
        runCatching {
            val restartIntent = Intent(applicationContext, JarvisBootReceiver::class.java).apply {
                action = JarvisBackgroundService.ACTION_RESTART_BACKGROUND_SERVICE
            }
            val flags = android.app.PendingIntent.FLAG_ONE_SHOT or android.app.PendingIntent.FLAG_IMMUTABLE
            val pendingIntent = android.app.PendingIntent.getBroadcast(applicationContext, 9924, restartIntent, flags)
            val alarmManager = getSystemService(ALARM_SERVICE) as? android.app.AlarmManager ?: return
            val triggerAt = android.os.SystemClock.elapsedRealtime() + 650L
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pendingIntent)
            } else {
                alarmManager.set(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pendingIntent)
            }
        }.onFailure { err ->
            Log.w(TAG, "Floating orb watchdog restart scheduling skipped: ${err.message}")
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        removeHudOverlay()
        removeOrbOverlay()
        super.onDestroy()
    }
}

/**
 * Animated Arc Reactor Canvas View:
 * Features concentric counter-rotating Cyan (#00E5FF) and Gold (#FFD166) rings,
 * with a dynamic pulsing center core responding to live voice RMS input.
 */
class ArcReactorCanvasView(context: android.content.Context) : View(context) {
    private val density = resources.displayMetrics.density

    private val cyanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00E5FF")
        style = Paint.Style.STROKE
        strokeWidth = 2.4f * density
    }

    private val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFD166")
        style = Paint.Style.STROKE
        strokeWidth = 2.0f * density
    }

    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8000E5FF")
        style = Paint.Style.FILL
    }

    private val coreGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#3300E5FF")
        style = Paint.Style.FILL
    }

    private var outerAngle = 0f
    private var middleAngle = 0f
    private var innerAngle = 0f
    private var liveRms = 0f
    private var smoothedRms = 0f
    private var hudMode = "LISTENING"
    private var animator: ValueAnimator? = null

    init {
        startAnimation()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startAnimation()
    }

    override fun onDetachedFromWindow() {
        stopAnimation()
        super.onDetachedFromWindow()
    }

    private fun startAnimation() {
        if (animator?.isRunning == true) return
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1000L
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                val speed = when (hudMode) {
                    "THINKING" -> 3.2f
                    "SPEAKING" -> 2.4f
                    else -> 1.8f
                }
                outerAngle = (outerAngle + (1.5f * speed)) % 360f
                middleAngle = (middleAngle - (2.2f * speed)) % 360f
                innerAngle = (innerAngle + (3.0f * speed)) % 360f
                smoothedRms += (liveRms - smoothedRms) * 0.25f
                invalidate()
            }
            start()
        }
    }

    fun stopAnimation() {
        animator?.cancel()
        animator = null
    }

    fun setLiveRms(rms: Float) {
        liveRms = rms.coerceIn(0f, 1f)
    }

    fun setHudMode(mode: String) {
        hudMode = mode.uppercase()
        when (hudMode) {
            "THINKING" -> {
                cyanPaint.color = Color.parseColor("#10B981")
                corePaint.color = Color.parseColor("#8010B981")
            }
            "SPEAKING" -> {
                cyanPaint.color = Color.parseColor("#00E5FF")
                goldPaint.color = Color.parseColor("#FFD166")
                corePaint.color = Color.parseColor("#A0FFD166")
            }
            else -> {
                cyanPaint.color = Color.parseColor("#00E5FF")
                goldPaint.color = Color.parseColor("#FFD166")
                corePaint.color = Color.parseColor("#8000E5FF")
            }
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val maxR = minOf(cx, cy) - (4f * density)
        if (maxR <= 0) return

        // 1. Center pulsing core reacting to voice RMS
        val baseCoreR = maxR * 0.26f
        val dynamicCoreR = baseCoreR + (smoothedRms * maxR * 0.22f)
        canvas.drawCircle(cx, cy, dynamicCoreR * 1.4f, coreGlowPaint)
        canvas.drawCircle(cx, cy, dynamicCoreR, corePaint)

        // 2. Inner segmented Cyan ring (rotating clockwise)
        canvas.save()
        canvas.rotate(innerAngle, cx, cy)
        val innerR = maxR * 0.52f
        for (i in 0 until 4) {
            val startA = i * 90f + 10f
            canvas.drawArc(
                cx - innerR, cy - innerR, cx + innerR, cy + innerR,
                startA, 65f, false, cyanPaint
            )
        }
        canvas.restore()

        // 3. Middle Gold notched ring (rotating counter-clockwise)
        canvas.save()
        canvas.rotate(middleAngle, cx, cy)
        val midR = maxR * 0.74f
        for (i in 0 until 3) {
            val startA = i * 120f + 15f
            canvas.drawArc(
                cx - midR, cy - midR, cx + midR, cy + midR,
                startA, 90f, false, goldPaint
            )
        }
        canvas.restore()

        // 4. Outer thin segmented ring
        canvas.save()
        canvas.rotate(outerAngle, cx, cy)
        val outR = maxR * 0.95f
        for (i in 0 until 6) {
            val startA = i * 60f + 5f
            canvas.drawArc(
                cx - outR, cy - outR, cx + outR, cy + outR,
                startA, 48f, false, cyanPaint
            )
        }
        canvas.restore()
    }
}
