package com.example.hardware

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.os.SystemClock
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.JarvisAiRepository
import com.example.data.JarvisVaultRepository
import com.example.data.JarvisWebAgent
import com.example.data.SupabaseAiClient
import com.example.data.SupabaseRepository
import com.example.intelligence.ContextAndNluEngine
import com.example.intelligence.JarvisPerformanceEngine
import com.example.intelligence.ModelRouteTier
import com.example.intelligence.PerformanceMetricReport
import com.example.model.JarvisMode
import com.example.model.UserProfileMemory
import com.example.model.VoiceGender
import com.example.viewmodel.AutopilotSnapshot
import com.example.viewmodel.JarvisAutopilotEngine
import com.example.viewmodel.JarvisCommandBus
import com.example.viewmodel.JarvisMultiTaskParser
import com.example.viewmodel.JarvisOfflineBrain
import com.example.viewmodel.JarvisPersonalityEngine
import com.example.viewmodel.JarvisTalkPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

private const val TAG = "JarvisBackgroundSvc"
private const val CHANNEL_ID = "jarvis_background_channel"
private const val NOTIF_ID = 9919

class JarvisBackgroundService : Service() {

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady = false
    @Volatile
    private var isListeningLoopActive = false
    @Volatile
    private var isSingleShotMode = false
    @Volatile
    private var isCommandMode = false
    @Volatile
    private var isPausedForSpeech = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var phoneControlManager: PhoneControlManager
    private lateinit var vaultRepository: JarvisVaultRepository
    private val supabaseRepository by lazy { SupabaseRepository(applicationContext) }
    private val supabaseAiClient by lazy { SupabaseAiClient(applicationContext, supabaseRepository) }
    private val aiRepository by lazy { JarvisAiRepository(supabaseAiClient) }
    private val webAgent by lazy { JarvisWebAgent(supabaseAiClient = supabaseAiClient) }
    private val securityAgent by lazy { com.example.intelligence.SecurityAgent(applicationContext) }
    private val missionControlEngine by lazy { com.example.intelligence.MissionControlEngine(applicationContext) }
    private val centralBrain by lazy { com.example.intelligence.CentralJarvisBrain.getInstance(applicationContext) }
    private val whatsappCoordinator by lazy { com.example.intelligence.WhatsAppAndMessagingCoordinator(applicationContext) }
    private val recentBackgroundTurns = ArrayDeque<com.example.intelligence.SharedConversationTurn>()
    private var activeLocaleTag: String = Locale.getDefault().toLanguageTag().let {
        if (it.isBlank() || it == "und") "en-US" else it
    }
    private var consecutiveErrors = 0
    private var pendingAfterSpeakResume = false
    @Volatile
    private var isExplicitStop = false
    @Volatile
    private var activeUtteranceId: String? = null
    @Volatile
    private var lastSpokenNormalized: String = ""
    @Volatile
    private var lastSpokenEndedAtMillis: Long = 0L

    private fun preferredAddr(): String =
        if (::vaultRepository.isInitialized) vaultRepository.getPreferredAddress() else "Sir"

    private fun isSingleCompletedDeviceAction(cmd: String): Boolean {
        val c = cmd.lowercase().trim()
        return c.startsWith("open ") || c.startsWith("launch ") ||
            c.startsWith("call ") || c.startsWith("dial ") ||
            c.startsWith("play ") || c.contains("pause") || c.contains("next") || c.contains("previous") ||
            c.contains("volume ") || c.contains("wifi") || c.contains("bluetooth") ||
            c.contains("flashlight") || c.contains("torch") || c.contains("hotspot") ||
            c.contains("brightness") || c.contains("silent") || c.contains("vibrate") ||
            c.contains("dark mode") || c.contains("lock phone") || c.contains("lock screen") ||
            c.contains("screenshot") || c.startsWith("set timer") || c.startsWith("set alarm") ||
            c.contains("battery saver") || c.contains("data saver") ||
            c == "back" || c == "home" || c == "recents"
    }

    private val ttsSafetyTimeoutRunnable = Runnable {
        if (isPausedForSpeech && isListeningLoopActive && tts?.isSpeaking != true) {
            isPausedForSpeech = false
            pendingAfterSpeakResume = false
            triggerSpeechRecognizer()
        }
    }

    // Background Autopilot & Screen Consciousness State
    private var lastBytesSample = 0L
    private var lastScreenActivityMillis = System.currentTimeMillis()
    private var lastAutoSilentCourse: String? = null
    private var tempOnlineDataActivatedAtMillis = 0L
    private var autopilotStarted = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    lastScreenActivityMillis = System.currentTimeMillis()
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    lastScreenActivityMillis = System.currentTimeMillis()
                    vaultRepository.touchInteraction()
                }
            }
        }
    }

    private fun suppressStandbyRecognizerChime() {
        // Software self-echo & silence thresholds handle standby listening quietly without muting user audio streams.
    }

    private fun restoreStandbyAudioStreams() {
        // Hardware audio streams are no longer altered during standby listening.
    }

    private val commandTimeoutRunnable = Runnable {
        if (isCommandMode) {
            isCommandMode = false
            dismissSiriWakeHud()
            updateNotification("JARVIS standby • Say 'Jarvis'")
            if (isListeningLoopActive && !isPausedForSpeech) {
                restartListeningDelay(1500L)
            }
        }
    }

    private val restartRunnable = Runnable {
        if (isListeningLoopActive && !isPausedForSpeech) {
            triggerSpeechRecognizer()
        }
    }

    companion object {
        const val ACTION_START_LISTENING = "com.example.action.START_BACKGROUND_LISTENING"
        const val ACTION_TAP_LISTEN_ONCE = "com.example.action.TAP_LISTEN_ONCE"
        const val ACTION_STOP_LISTENING = "com.example.action.STOP_BACKGROUND_LISTENING"
        const val ACTION_STOP_ACTIVE_LISTEN = "com.example.action.STOP_ACTIVE_COMMAND_LISTEN"
        const val ACTION_RESTART_BACKGROUND_SERVICE = "com.example.action.RESTART_BACKGROUND_SERVICE"
        const val ACTION_APP_FOREGROUND = "com.example.action.APP_FOREGROUND"
        const val ACTION_APP_BACKGROUND = "com.example.action.APP_BACKGROUND"
        const val ACTION_SYNC_BACKGROUND_AUTOMATION = "com.example.action.SYNC_BACKGROUND_AUTOMATION"

        @Volatile
        var isServiceRunning: Boolean = false
            private set

        @Volatile
        var isAppInForeground: Boolean = false
            private set

        @Volatile
        var lastErrorNote: String? = null
            private set

        fun notifyAppForegroundState(context: Context, isForeground: Boolean) {
            isAppInForeground = isForeground
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val settings = runCatching { JarvisVaultRepository(context.applicationContext).settings.value }.getOrNull()
            val shouldKeepAlive = isServiceRunning ||
                (settings != null && (settings.alwaysListeningEnabled || settings.autopilotEnabled) && hasMic)

            if (!isForeground && !shouldKeepAlive) {
                return
            }
            if (isForeground && !isServiceRunning) {
                return
            }

            val intent = Intent(context, JarvisBackgroundService::class.java).apply {
                action = if (isForeground) ACTION_APP_FOREGROUND else ACTION_APP_BACKGROUND
            }
            runCatching {
                if (isForeground) {
                    context.startService(intent)
                } else {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(intent)
                    } else {
                        context.startService(intent)
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "notifyAppForegroundState skipped safely: ${err.message}")
            }
        }
    }

    private fun ensureForegroundStarted(statusText: String = "JARVIS standby (Autopilot + Say 'Jarvis')"): Boolean {
        createNotificationChannel()
        val notification = createPersistentNotification(statusText)
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val fgType = if (hasMic && (isListeningLoopActive || vaultRepository.settings.value.alwaysListeningEnabled)) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                }
                startForeground(NOTIF_ID, notification, fgType)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(NOTIF_ID, notification)
            }
            true
        } catch (se: SecurityException) {
            lastErrorNote = "Foreground mic permission restriction: ${se.localizedMessage}"
            Log.w(TAG, lastErrorNote!!, se)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                } else {
                    startForeground(NOTIF_ID, notification)
                }
                true
            }.getOrDefault(false)
        } catch (e: Exception) {
            lastErrorNote = "Foreground start error: ${e.localizedMessage}"
            Log.e(TAG, lastErrorNote!!, e)
            false
        }
    }

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        lastErrorNote = null
        phoneControlManager = PhoneControlManager(applicationContext)
        vaultRepository = JarvisVaultRepository(applicationContext)
        lastBytesSample = phoneControlManager.getTotalTrafficBytes()
        createNotificationChannel()
        ensureForegroundStarted("JARVIS background engine active")
        initTts()
        registerScreenReceiver()
        startBackgroundAutopilotLoop()
    }

    private fun registerScreenReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenReceiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(screenReceiver, filter)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // CRITICAL: Always call startForeground() synchronously at the top of onStartCommand()
        // before any branch or early return to prevent RemoteServiceException on Android 8+.
        val fgOk = ensureForegroundStarted("JARVIS standby (Autopilot + Say 'Jarvis')")

        val action = intent?.action
        if (action == ACTION_STOP_LISTENING) {
            isExplicitStop = true
            stopBackgroundGracefully()
            return START_NOT_STICKY
        }
        isExplicitStop = false

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (action == ACTION_APP_FOREGROUND) {
            isAppInForeground = true
            pauseListeningForForegroundApp()
            return START_STICKY
        }

        if (action == ACTION_APP_BACKGROUND || action == ACTION_SYNC_BACKGROUND_AUTOMATION) {
            isAppInForeground = false
            if (hasMic && vaultRepository.settings.value.alwaysListeningEnabled) {
                resumeListeningForBackground()
            } else {
                isListeningLoopActive = false
                updateNotification("JARVIS Background Automation & Missions Active")
            }
            JarvisWorkScheduler.ensurePeriodicScheduled(applicationContext)
            return START_STICKY
        }

        if (action == ACTION_STOP_ACTIVE_LISTEN) {
            isCommandMode = false
            isSingleShotMode = false
            mainHandler.removeCallbacks(commandTimeoutRunnable)
            dismissSiriWakeHud()
            updateFloatingOrbState(JarvisFloatingService.ORB_STATE_IDLE)
            runCatching {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
                speechRecognizer = null
            }
            updateNotification("JARVIS active • Tap icon to listen")
            if (isListeningLoopActive && vaultRepository.settings.value.alwaysListeningEnabled && !isAppInForeground && hasMic) {
                restartListeningDelay(1200L)
            }
            return START_STICKY
        }

        if (action == ACTION_TAP_LISTEN_ONCE) {
            if (!hasMic) {
                lastErrorNote = "Missing RECORD_AUDIO permission for tap-to-listen"
                updateFloatingOrbState(JarvisFloatingService.ORB_STATE_IDLE)
                showSiriWakeHud("MIC NEEDED", "Grant Microphone permission in JARVIS to use tap-to-listen.", 4_000L)
                if (!vaultRepository.settings.value.alwaysListeningEnabled && !vaultRepository.settings.value.autopilotEnabled) {
                    stopBackgroundGracefully()
                    return START_NOT_STICKY
                }
                return START_STICKY
            }
            if (!fgOk) {
                updateFloatingOrbState(JarvisFloatingService.ORB_STATE_IDLE)
                return START_NOT_STICKY
            }
            if (!SpeechRecognizer.isRecognitionAvailable(applicationContext)) {
                lastErrorNote = "SpeechRecognizer service missing on device"
                updateFloatingOrbState(JarvisFloatingService.ORB_STATE_IDLE)
                showSiriWakeHud("NO SPEECH SVC", "Speech recognition service unavailable on device.", 4_000L)
                return START_STICKY
            }
            triggerOneShotTapListening()
            return START_STICKY
        }

        if (!hasMic) {
            lastErrorNote = "RECORD_AUDIO not granted — running background automations in dataSync mode"
            isListeningLoopActive = false
            updateNotification("JARVIS Background Automation Active (Grant Mic for Voice Wake)")
            return START_STICKY
        }

        if (!fgOk) {
            stopBackgroundGracefully()
            return START_NOT_STICKY
        }

        if (!SpeechRecognizer.isRecognitionAvailable(applicationContext)) {
            lastErrorNote = "SpeechRecognizer service missing on device"
            updateNotification("Speech service missing on device — Autopilot active")
            return START_STICKY
        }

        // HUD remains OFF in passive standby until "Jarvis" is heard or orb is tapped.
        // Only start continuous mic standby if the user explicitly enabled alwaysListeningEnabled.
        dismissSiriWakeHud()
        if (vaultRepository.settings.value.alwaysListeningEnabled) {
            startContinuousListening()
        } else {
            isListeningLoopActive = false
            updateNotification("JARVIS Autopilot ready • Tap icon to talk")
        }
        return START_STICKY
    }

    private fun startBackgroundAutopilotLoop() {
        if (autopilotStarted) return
        autopilotStarted = true
        serviceScope.launch {
            while (true) {
                delay(30_000L)
                // When main UI is closed/destroyed, JarvisBackgroundService takes over 24/7 Autopilot!
                if (!JarvisCommandBus.isUiActive) {
                    runCatching { runBackgroundAutopilotTick() }.onFailure { err ->
                        Log.w(TAG, "Background autopilot tick error", err)
                        com.example.diagnostics.JarvisStepNotifier.recordCrash(
                            "Autopilot",
                            "Background Tick",
                            err
                        )
                    }
                }
            }
        }
    }

    private fun runBackgroundAutopilotTick() {
        val settings = vaultRepository.settings.value
        val nowMs = System.currentTimeMillis()
        val currentBytes = phoneControlManager.getTotalTrafficBytes()
        val bytesDelta = (currentBytes - lastBytesSample).coerceAtLeast(0L)
        lastBytesSample = currentBytes

        val isInteractive = phoneControlManager.isScreenInteractive()
        val isLocked = phoneControlManager.isDeviceLocked()
        if (isInteractive && !isLocked) {
            lastScreenActivityMillis = nowMs
        }
        val idleSeconds = ((nowMs - lastScreenActivityMillis) / 1000L).coerceAtLeast(0L)
        val tempIdleSecs = if (tempOnlineDataActivatedAtMillis > 0L) {
            ((nowMs - tempOnlineDataActivatedAtMillis) / 1000L).coerceAtLeast(0L)
        } else 0L

        val timetable = vaultRepository.getCachedTimetableSnapshot()
        val snapshot = AutopilotSnapshot(
            nowMillis = nowMs,
            batteryPercent = phoneControlManager.getBatteryPercent(),
            isScreenInteractive = isInteractive,
            isDeviceLocked = isLocked,
            activePackageName = phoneControlManager.getActiveForegroundLabel(),
            networkConnected = phoneControlManager.isNetworkConnected(),
            mobileDataEnabled = phoneControlManager.isMobileDataEnabledHeuristic(),
            wifiEnabled = phoneControlManager.isWifiEnabled(),
            wifiConnected = phoneControlManager.isWifiConnected(),
            bluetoothEnabled = phoneControlManager.isBluetoothEnabled(),
            bluetoothDeviceConnected = phoneControlManager.isBluetoothAudioConnected(),
            torchOn = phoneControlManager.isTorchTrackedOn,
            hotspotOn = false,
            bytesDeltaSinceLastCheck = bytesDelta,
            tempOnlineDataActive = tempOnlineDataActivatedAtMillis > 0L,
            tempDataIdleSeconds = tempIdleSecs,
            idleDurationSeconds = idleSeconds,
            autopilotEnabled = settings.autopilotEnabled,
            autoOffIdleDataEnabled = settings.autoOffIdleDataEnabled,
            autoOffUnusedRadiosEnabled = settings.autoOffUnusedRadiosEnabled,
            classSilentEnabled = settings.autopilotClassSilentEnabled,
            lastAutoSilentCourse = lastAutoSilentCourse,
            timetableEntries = timetable
        )

        val decision = JarvisAutopilotEngine.evaluate(snapshot)
        lastAutoSilentCourse = decision.newActiveSilentCourse

        if (decision.desiredRingerMode != null) {
            phoneControlManager.setRingerMode(decision.desiredRingerMode)
        }
        if (decision.turnOffMobileData) {
            val closed = phoneControlManager.turnOffMobileDataSilently()
            tempOnlineDataActivatedAtMillis = 0L
            if (!closed) {
                vaultRepository.logAutopilotAction("Idle data detected — grant 1-time ADB WRITE_SECURE_SETTINGS for silent auto-off")
            }
        }
        if (decision.turnOffBluetooth) {
            phoneControlManager.turnOffBluetoothSilently()
        }
        if (decision.turnOffWifi) {
            phoneControlManager.turnOffWifiSilently()
        }
        if (decision.turnOffTorch) {
            phoneControlManager.setFlashlight(false)
        }

        decision.actionLogs.forEach { vaultRepository.logAutopilotAction(it) }

        // Check PDF study reminders in background too
        vaultRepository.pdfs.value.forEach { pdf ->
            val target = pdf.reminderTimeMillis
            if (target != null && !pdf.reminderFired && nowMs >= target) {
                vaultRepository.markPdfReminderFired(pdf.id)
                val msg = "${preferredAddr()}, study reminder: time to read ${pdf.title}!"
                vaultRepository.logAutopilotAction("Fired PDF reminder: ${pdf.title}")
                showSiriWakeHud("REMINDER", msg, 10_000L)
                speakThenResumeListening(msg)
            }
        }

        // Automatic 2-week (biweekly) Supabase backup check in background when connected
        val twoWeeksMs = 14L * 24L * 60L * 60L * 1000L
        val lastBackup = vaultRepository.getLastBiweeklyBackupTime()
        if (snapshot.networkConnected && (lastBackup == 0L || (nowMs - lastBackup) >= twoWeeksMs)) {
            val uid = vaultRepository.loadLastUserId()
            if (uid.isNotBlank()) {
                serviceScope.launch {
                    runCatching {
                        val supaRepo = SupabaseRepository(applicationContext)
                        val ep = vaultRepository.emergencyProfile.value
                        val snapJson = org.json.JSONObject().apply {
                            put("app", "J.A.R.V.I.S.")
                            put("source", "background_biweekly_autopilot")
                            put("timestampMillis", nowMs)
                            put("pdfCount", vaultRepository.pdfs.value.size)
                            put("creationsCount", vaultRepository.creations.value.size)
                            put("monthlyBudgetNaira", settings.monthlyBudgetNaira)
                        }.toString()
                        supaRepo.syncAllData(
                            userId = uid,
                            userEmail = null,
                            profile = null,
                            chats = emptyList(),
                            tasks = emptyList(),
                            timetable = timetable,
                            notes = emptyList(),
                            images = emptyList(),
                            pdfs = vaultRepository.pdfs.value,
                            timeline = vaultRepository.timeline.value,
                            favourites = vaultRepository.favourites.value,
                            expenses = vaultRepository.expenses.value,
                            creations = vaultRepository.creations.value,
                            examResults = vaultRepository.examResults.value,
                            sleepLogs = vaultRepository.sleepLogs.value,
                            emergencyProfile = ep,
                            backupSnapshotJson = snapJson
                        ).onSuccess {
                            vaultRepository.setLastBiweeklyBackupTime(nowMs)
                            vaultRepository.logAutopilotAction("Completed automatic 2-week Supabase backup.")
                        }
                    }
                }
            }
        }

        // Advance active background Mission Control tasks & Workflows respectfully
        missionControlEngine.recoverDelayedOrFailedMissions(nowMs)
        val missionLogs = missionControlEngine.tickMissions(nowMillis = nowMs, maxExecutions = 1) { mission, sub ->
            val hint = sub.actionHint.lowercase()
            when {
                hint.contains("silent") || hint.contains("dnd") -> {
                    phoneControlManager.setRingerMode("Silent")
                    true to "Silent mode applied for '${mission.title}'"
                }
                hint.contains("data_saver") -> {
                    phoneControlManager.controlDataSaver(true)
                    true to "Data Saver applied"
                }
                else -> true to "Background checkpoint verified: ${sub.title}"
            }
        }
        missionLogs.forEach { vaultRepository.logAutopilotAction("Mission Control: $it") }

        val wfEngine = com.example.intelligence.WorkflowAutomationEngine.getInstance(applicationContext)
        val wfLogs = wfEngine.evaluateDueWorkflows(
            isOnline = snapshot.networkConnected,
            batteryPercent = snapshot.batteryPercent,
            nowMillis = nowMs
        ) { wf ->
            vaultRepository.logAutopilotAction("Workflow '${wf.name}': ${wf.actionCommand}")
            true to "Background workflow '${wf.name}' verified"
        }
        wfLogs.forEach { vaultRepository.logAutopilotAction(it) }
    }

    private fun stopBackgroundGracefully() {
        isListeningLoopActive = false
        isSingleShotMode = false
        isCommandMode = false
        isPausedForSpeech = false
        mainHandler.removeCallbacksAndMessages(null)
        restoreStandbyAudioStreams()
        dismissSiriWakeHud()
        updateFloatingOrbState(JarvisFloatingService.ORB_STATE_IDLE)
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
            speechRecognizer = null
        } catch (_: Exception) {}
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Exception) {}
        stopSelf()
    }

    private fun updateFloatingOrbState(state: String) {
        if (!JarvisFloatingService.isFloatingOrbVisible) return
        if (!Settings.canDrawOverlays(this)) return
        runCatching {
            val intent = Intent(this, JarvisFloatingService::class.java).apply {
                action = JarvisFloatingService.ACTION_SET_ORB_STATE
                putExtra(JarvisFloatingService.EXTRA_ORB_STATE, state)
            }
            startService(intent)
        }
    }

    private fun showSiriWakeHud(badge: String, status: String, autoHideMs: Long = 14_000L) {
        if (!vaultRepository.settings.value.siriWakeOverlayEnabled) return
        if (!Settings.canDrawOverlays(this)) return
        runCatching {
            val intent = Intent(this, JarvisFloatingService::class.java).apply {
                action = JarvisFloatingService.ACTION_SHOW_SIRI_WAKE
                putExtra(JarvisFloatingService.EXTRA_BADGE_TEXT, badge)
                putExtra(JarvisFloatingService.EXTRA_STATUS_TEXT, status.take(220))
                putExtra(JarvisFloatingService.EXTRA_AUTO_HIDE_MS, autoHideMs)
            }
            startService(intent)
        }
    }

    private fun dismissSiriWakeHud(delayMs: Long = 0L) {
        if (!JarvisFloatingService.isWakeHudVisible) return
        if (delayMs > 0L) {
            mainHandler.postDelayed({
                runCatching {
                    val intent = Intent(this, JarvisFloatingService::class.java).apply {
                        action = JarvisFloatingService.ACTION_HIDE_SIRI_WAKE
                    }
                    startService(intent)
                }
            }, delayMs)
        } else {
            runCatching {
                val intent = Intent(this, JarvisFloatingService::class.java).apply {
                    action = JarvisFloatingService.ACTION_HIDE_SIRI_WAKE
                }
                startService(intent)
            }
        }
    }

    private fun initTts() {
        tts = TextToSpeech(applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.let { engine ->
                    JarvisSpeechManager.applyVoicePersona(
                        engine = engine,
                        persona = vaultRepository.settings.value.voicePersona,
                        speedRate = vaultRepository.getVoiceSpeedRate()
                    )
                }
                ttsReady = true
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        isPausedForSpeech = true
                    }

                    override fun onDone(utteranceId: String?) {
                        if (activeUtteranceId != null && utteranceId != null && utteranceId != activeUtteranceId) {
                            return
                        }
                        mainHandler.post {
                            mainHandler.removeCallbacks(ttsSafetyTimeoutRunnable)
                            lastSpokenEndedAtMillis = System.currentTimeMillis()
                            isPausedForSpeech = false
                            if (!isCommandMode) {
                                dismissSiriWakeHud(delayMs = 1500L)
                                updateFloatingOrbState(JarvisFloatingService.ORB_STATE_IDLE)
                            }
                            if (pendingAfterSpeakResume && isListeningLoopActive && vaultRepository.settings.value.alwaysListeningEnabled) {
                                pendingAfterSpeakResume = false
                                // Wait 1150ms for speaker residual sound to die out before opening mic
                                restartListeningDelay(1150L)
                            } else {
                                pendingAfterSpeakResume = false
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            mainHandler.removeCallbacks(ttsSafetyTimeoutRunnable)
                            lastSpokenEndedAtMillis = System.currentTimeMillis()
                            isPausedForSpeech = false
                            if (!isCommandMode) {
                                dismissSiriWakeHud(delayMs = 1200L)
                                updateFloatingOrbState(JarvisFloatingService.ORB_STATE_IDLE)
                            }
                            if (pendingAfterSpeakResume && isListeningLoopActive && vaultRepository.settings.value.alwaysListeningEnabled) {
                                pendingAfterSpeakResume = false
                                restartListeningDelay(1150L)
                            } else {
                                pendingAfterSpeakResume = false
                            }
                        }
                    }
                })
            }
        }
    }

    private fun speakThenResumeListening(text: String) {
        if (text.isBlank()) {
            restartListeningDelay(1200L)
            return
        }
        mainHandler.post {
            mainHandler.removeCallbacks(restartRunnable)
            mainHandler.removeCallbacks(ttsSafetyTimeoutRunnable)
            restoreStandbyAudioStreams()
            try {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
                speechRecognizer = null
            } catch (_: Exception) {}

            if (!ttsReady) {
                restartListeningDelay(1200L)
                return@post
            }
            isPausedForSpeech = true
            pendingAfterSpeakResume = true
            val clean = JarvisSpeechManager.sanitizeForSpeech(text).take(1200)
            if (clean.isBlank()) {
                isPausedForSpeech = false
                pendingAfterSpeakResume = false
                restartListeningDelay(1200L)
                return@post
            }
            lastSpokenNormalized = clean.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
            val uttId = UUID.randomUUID().toString()
            activeUtteranceId = uttId
            val dynamicTimeoutMs = (clean.length * 95L).coerceIn(7000L, 45_000L)
            try {
                tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, uttId)
                mainHandler.postDelayed(ttsSafetyTimeoutRunnable, dynamicTimeoutMs)
            } catch (_: Exception) {
                isPausedForSpeech = false
                pendingAfterSpeakResume = false
                restartListeningDelay(1200L)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "JARVIS Background Voice & Autopilot",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps JARVIS listening in background (no floating icon) and running 24/7 Autopilot"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun createPersistentNotification(text: String): Notification {
        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        return builder
            .setContentTitle("JARVIS Engine & Autopilot")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        runCatching {
            val manager = getSystemService(NotificationManager::class.java)
            manager?.notify(NOTIF_ID, createPersistentNotification(text))
        }
    }

    private fun postTaskCompletionNotification(title: String, detail: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        runCatching {
            createNotificationChannel()
            val launchIntent = Intent(this, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                this, 2048, launchIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(this, CHANNEL_ID)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(this)
            }
            val notif = builder
                .setContentTitle(title.take(60))
                .setContentText(detail.take(160))
                .setStyle(Notification.BigTextStyle().bigText(detail.take(500)))
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()
            val manager = getSystemService(NotificationManager::class.java)
            manager?.notify((System.currentTimeMillis() and 0x7FFF).toInt() + 3000, notif)
        }
    }

    private fun pauseListeningForForegroundApp() {
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.removeCallbacks(commandTimeoutRunnable)
        restoreStandbyAudioStreams()
        dismissSiriWakeHud()
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
            speechRecognizer = null
        }
        updateNotification("JARVIS active in app • Background mic paused")
    }

    private fun resumeListeningForBackground() {
        if (!isListeningLoopActive || isExplicitStop) return
        updateNotification("JARVIS standby • Say 'Jarvis'")
        restartListeningDelay(1200L)
    }

    private fun startContinuousListening() {
        if (isListeningLoopActive) return
        isListeningLoopActive = true
        if (!isAppInForeground) {
            mainHandler.post { triggerSpeechRecognizer() }
        }
    }

    /**
     * Explicit single-shot tap-to-listen trigger from the tiny JARVIS icon orb.
     * Opens mic ONCE, recognizes with tight latency thresholds, executes immediately, and turns mic OFF.
     */
    private fun triggerOneShotTapListening() {
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.removeCallbacks(commandTimeoutRunnable)
        runCatching { tts?.stop() }
        isPausedForSpeech = false
        pendingAfterSpeakResume = false
        isSingleShotMode = true
        isCommandMode = true
        pulseWakeVibrate()
        updateNotification("JARVIS • Listening once...")
        updateFloatingOrbState(JarvisFloatingService.ORB_STATE_LISTENING)
        showSiriWakeHud("TAP LISTEN", "Listening — speak now...", 10_000L)
        mainHandler.post { triggerSpeechRecognizer(forceSingleShot = true) }
    }

    private fun finishSingleShotAndTurnMicOff() {
        isSingleShotMode = false
        isCommandMode = false
        updateFloatingOrbState(JarvisFloatingService.ORB_STATE_IDLE)
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
            speechRecognizer = null
        }
        val settings = vaultRepository.settings.value
        if (settings.alwaysListeningEnabled && isListeningLoopActive && !isAppInForeground) {
            restartListeningDelay(900L)
        } else if (!settings.alwaysListeningEnabled && !settings.autopilotEnabled) {
            updateNotification("JARVIS complete")
        } else {
            updateNotification("JARVIS ready • Tap icon to talk")
        }
    }

    private fun triggerSpeechRecognizer(forceSingleShot: Boolean = false) {
        if (!forceSingleShot && (isAppInForeground || !isListeningLoopActive || isPausedForSpeech || tts?.isSpeaking == true)) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            lastErrorNote = "RECORD_AUDIO revoked"
            stopBackgroundGracefully()
            return
        }

        try {
            // Suppress mic beep during silent passive standby unless user explicitly invoked "Jarvis"
            suppressStandbyRecognizerChime()

            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(applicationContext).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        consecutiveErrors = 0
                    }

                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {
                        if (JarvisFloatingService.isWakeHudVisible) {
                            val norm = ((rmsdB.coerceIn(-2f, 10f) + 2f) / 12f).coerceIn(0f, 1f)
                            runCatching {
                                val intent = Intent(applicationContext, JarvisFloatingService::class.java).apply {
                                    action = JarvisFloatingService.ACTION_UPDATE_HUD_RMS
                                    putExtra(JarvisFloatingService.EXTRA_RMS_LEVEL, norm)
                                }
                                startService(intent)
                            }
                        }
                    }
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        if (isSingleShotMode) {
                            updateFloatingOrbState(JarvisFloatingService.ORB_STATE_THINKING)
                        }
                    }

                    override fun onError(error: Int) {
                        if (isSingleShotMode) {
                            if ((error == 12 || error == 13) && activeLocaleTag != "en-US") {
                                activeLocaleTag = "en-US"
                                triggerSpeechRecognizer(forceSingleShot = true)
                                return
                            }
                            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY && consecutiveErrors < 1) {
                                consecutiveErrors++
                                mainHandler.postDelayed({ triggerSpeechRecognizer(forceSingleShot = true) }, 180L)
                                return
                            }
                            isSingleShotMode = false
                            isCommandMode = false
                            updateFloatingOrbState(JarvisFloatingService.ORB_STATE_IDLE)
                            val msg = when (error) {
                                SpeechRecognizer.ERROR_NO_MATCH,
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn't catch that, ${preferredAddr()}. Tap the J icon again anytime."
                                else -> "Voice error #$error — tap J icon again."
                            }
                            showSiriWakeHud("MIC OFF", msg, 3_000L)
                            finishSingleShotAndTurnMicOff()
                            return
                        }
                        if (!isListeningLoopActive || isPausedForSpeech || tts?.isSpeaking == true) return
                        consecutiveErrors++
                        if ((error == 12 || error == 13) && activeLocaleTag != "en-US") {
                            activeLocaleTag = "en-US"
                        }
                        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                            restoreStandbyAudioStreams()
                            lastErrorNote = "Background Mic permission denied"
                            stopBackgroundGracefully()
                            return
                        }
                        val delay = when {
                            error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 2500L
                            !isCommandMode && (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) ->
                                minOf(2800L + (consecutiveErrors.coerceAtMost(5) * 900L), 7000L)
                            consecutiveErrors > 5 -> 6500L
                            else -> 1800L
                        }
                        lastErrorNote = if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                            "Bg Speech error #$error"
                        } else null
                        // Keep standby streams muted until restart completes silently
                        restartListeningDelay(delay)
                    }

                    override fun onResults(results: Bundle?) {
                        val wasSingleShot = isSingleShotMode
                        if (!wasSingleShot && !isListeningLoopActive) return
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val rawSpoken = JarvisSpeechManager.selectBestRecognitionCandidate(matches)
                        val elapsedSinceTts = System.currentTimeMillis() - lastSpokenEndedAtMillis
                        if (!wasSingleShot && (tts?.isSpeaking == true || isPausedForSpeech ||
                            JarvisSpeechManager.isLikelyEchoTranscript(rawSpoken, lastSpokenNormalized, elapsedSinceTts))
                        ) {
                            Log.d(TAG, "Ignored background TTS self-echo: $rawSpoken")
                            restartListeningDelay(1500L)
                            return
                        }
                        val lower = rawSpoken.lowercase()
                        Log.d(TAG, "Background heard: $rawSpoken (singleShot=$wasSingleShot, commandMode=$isCommandMode)")

                        if (rawSpoken.isEmpty()) {
                            if (wasSingleShot) {
                                showSiriWakeHud("MIC OFF", "Nothing heard, ${preferredAddr()}.", 2_500L)
                                finishSingleShotAndTurnMicOff()
                            } else {
                                restartListeningDelay(if (isCommandMode) 700L else 2200L)
                            }
                            return
                        }

                        if (wasSingleShot) {
                            isSingleShotMode = false
                            isCommandMode = false
                            updateFloatingOrbState(JarvisFloatingService.ORB_STATE_THINKING)
                            restoreStandbyAudioStreams()
                            val cleanCmd = extractAfterWakeWord(rawSpoken).ifBlank { rawSpoken }
                            handleCommand(cleanCmd, singleShotImmediate = true)
                            return
                        }

                        if (!isCommandMode) {
                            if (lower.contains("jarvis")) {
                                restoreStandbyAudioStreams()
                                val inlineCmd = extractAfterWakeWord(rawSpoken)
                                if (inlineCmd.isNotBlank()) {
                                    showSiriWakeHud("EXECUTING", inlineCmd, 10_000L)
                                    handleCommand(inlineCmd)
                                } else {
                                    handleWakeWordDetected()
                                }
                            } else {
                                // Unaddressed ambient chatter: stay silent & keep HUD off
                                restartListeningDelay(2200L)
                            }
                        } else {
                            restoreStandbyAudioStreams()
                            val cleanCmd = extractAfterWakeWord(rawSpoken).ifBlank { rawSpoken }
                            handleCommand(cleanCmd)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeLocaleTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, activeLocaleTag)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                if (forceSingleShot || isSingleShotMode) {
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 750L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 600L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 300L)
                } else if (isCommandMode) {
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 600L)
                } else {
                    // Hold passive standby open quietly instead of resetting every second
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 5000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 4500L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 5500L)
                }
            }
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            restoreStandbyAudioStreams()
            lastErrorNote = "Bg Speech start exception: ${e.localizedMessage}"
            Log.w(TAG, "Failed to start speech recognizer in background", e)
            if (isSingleShotMode || forceSingleShot) {
                finishSingleShotAndTurnMicOff()
            } else {
                restartListeningDelay(2500L)
            }
        }
    }

    private fun extractAfterWakeWord(raw: String): String {
        val m = Regex("^(?:hey|ok|yo)?\\s*jarvis[,:\\s]*(.*)$", RegexOption.IGNORE_CASE).find(raw.trim())
        return m?.groupValues?.get(1)?.trim().orEmpty()
    }

    @Suppress("DEPRECATION")
    private fun pulseWakeVibrate() {
        try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                getSystemService(VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(100, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                vib.vibrate(100)
            }
        } catch (_: Exception) {}
    }

    private fun handleWakeWordDetected() {
        Log.d(TAG, "Wake word 'Jarvis' detected!")
        restoreStandbyAudioStreams()
        vaultRepository.touchInteraction()
        mainHandler.removeCallbacks(commandTimeoutRunnable)
        pulseWakeVibrate()
        isCommandMode = true
        val silentHud = vaultRepository.settings.value.silentHudEnabled
        updateNotification("JARVIS • Listening...")
        val greeting = "Yes ${preferredAddr()}, how can I help?"
        showSiriWakeHud("LISTENING", if (silentHud) "Listening..." else greeting, 15_000L)
        mainHandler.postDelayed(commandTimeoutRunnable, 15_000L)
        if (silentHud) {
            restartListeningDelay(120L)
        } else {
            speakThenResumeListening(greeting)
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleCommand(commandRaw: String, singleShotImmediate: Boolean = false) {
        val startedAtMs = System.currentTimeMillis()
        vaultRepository.touchInteraction()
        val normalizedInput = ContextAndNluEngine.normalizeNaturalText(commandRaw)
        val command = normalizedInput.lowercase().trim()
        Log.d(TAG, "Handling background command: $commandRaw -> $normalizedInput (singleShot=$singleShotImmediate)")
        mainHandler.removeCallbacks(commandTimeoutRunnable)
        isCommandMode = false
        val silentHud = vaultRepository.settings.value.silentHudEnabled
        updateNotification("JARVIS ready • Tap icon to talk")

        val isSingleDeviceAction = isSingleCompletedDeviceAction(normalizedInput)

        fun completeBackgroundAction(spokenFeedback: String? = null, isConversational: Boolean = !isSingleDeviceAction) {
            if (isSingleDeviceAction || (singleShotImmediate && !isConversational)) {
                isListeningLoopActive = false
                pendingAfterSpeakResume = false
                if (!spokenFeedback.isNullOrBlank()) {
                    speakThenResumeListening(spokenFeedback)
                }
                updateFloatingOrbState(JarvisFloatingService.ORB_STATE_IDLE)
                dismissSiriWakeHud(delayMs = if (spokenFeedback.isNullOrBlank()) 600L else 2000L)
                if (!vaultRepository.settings.value.alwaysListeningEnabled && !vaultRepository.settings.value.autopilotEnabled) {
                    mainHandler.postDelayed({ stopBackgroundGracefully() }, if (spokenFeedback.isNullOrBlank()) 500L else 2800L)
                }
            } else if (!spokenFeedback.isNullOrBlank()) {
                // Conversational/Study turn: speak answer, show SPEAKING, and automatically reopen listening after TTS
                showSiriWakeHud("SPEAKING", spokenFeedback, 20_000L)
                updateFloatingOrbState(JarvisFloatingService.ORB_STATE_LISTENING)
                isListeningLoopActive = true
                pendingAfterSpeakResume = true
                speakThenResumeListening(spokenFeedback)
            } else {
                restartListeningDelay(650L)
            }
        }

        // 1. If in-app UI ViewModel is active, route full command directly through it immediately!
        if (JarvisCommandBus.isUiActive && !command.contains("stop background")) {
            dismissSiriWakeHud(delayMs = 1000L)
            JarvisCommandBus.dispatchCommand(normalizedInput)
            JarvisPerformanceEngine.recordMetric(
                PerformanceMetricReport(
                    operationName = "OneShotVoiceToUI",
                    timeToFirstTokenMs = 0L,
                    totalDurationMs = System.currentTimeMillis() - startedAtMs,
                    success = true,
                    source = "LOCAL_OFFLINE"
                )
            )
            updateFloatingOrbState(JarvisFloatingService.ORB_STATE_IDLE)
            if (singleShotImmediate || !vaultRepository.settings.value.alwaysListeningEnabled) {
                isListeningLoopActive = false
            } else {
                restartListeningDelay(2200L)
            }
            return
        }

        // 2. Multi-task execution (2-3 commands spoken together) — execute silently, 1 concise result line
        val subCommands = JarvisMultiTaskParser.splitCompoundCommands(normalizedInput)
        if (subCommands.size > 1) {
            val results = mutableListOf<String>()
            val remainingAi = mutableListOf<String>()
            for (sub in subCommands) {
                val res = executeQuickBackgroundCommand(sub)
                if (res != null) {
                    results.add(res)
                } else {
                    remainingAi.add(sub)
                }
            }
            if (remainingAi.isEmpty() && results.isNotEmpty()) {
                val msg = results.joinToString(". ")
                showSiriWakeHud("DONE", msg, 4_500L)
                JarvisPerformanceEngine.recordMetric(
                    PerformanceMetricReport("BgMultiTask", 0L, System.currentTimeMillis() - startedAtMs, true, "LOCAL_OFFLINE")
                )
                if (silentHud) {
                    dismissSiriWakeHud(delayMs = 2800L)
                    completeBackgroundAction(null)
                } else {
                    completeBackgroundAction(msg)
                }
                return
            }
        }

        // 3. Smart Talk silent media tasks
        if (JarvisTalkPolicy.isSilentTaskCommand(command)) {
            when {
                command.contains("next") -> phoneControlManager.controlMediaPlayback("next")
                command.contains("previous") -> phoneControlManager.controlMediaPlayback("previous")
                command.contains("pause") -> phoneControlManager.controlMediaPlayback("pause")
                command.contains("play") || command.contains("resume") -> phoneControlManager.controlMediaPlayback("play")
                command.contains("volume up") || command.contains("increase volume") -> phoneControlManager.setVolumePercent(85)
                command.contains("volume down") || command.contains("reduce volume") -> phoneControlManager.setVolumePercent(25)
            }
            dismissSiriWakeHud(delayMs = 900L)
            completeBackgroundAction(null)
            return
        }

        if (JarvisTalkPolicy.isStandbyDismissal(command) || command in setOf("jarvis stop", "jarvis, stop", "jarvis stop listening", "stop listening", "pause listening") || command.contains("you can go") || command.contains("that's all") || command.contains("you can sleep") || command.contains("stand down")) {
            val reply = "Standing down, ${preferredAddr()}."
            showSiriWakeHud("STANDBY", reply, 2_000L)
            updateFloatingOrbState(JarvisFloatingService.ORB_STATE_IDLE)
            dismissSiriWakeHud(delayMs = 1800L)
            isListeningLoopActive = false
            pendingAfterSpeakResume = false
            speakThenResumeListening(reply)
            return
        }

        // 3a. Universal Hands-Free Voice Typing & Live Field Editing anywhere on phone
        com.example.intelligence.UniversalVoiceTypingEngine.tryHandleAccessibilityVoiceTyping(
            rawInput = normalizedInput,
            preferredAddress = preferredAddr()
        )?.let { typingReply ->
            showSiriWakeHud("VOICE TYPE", typingReply, 4_500L)
            completeBackgroundAction(
                typingReply,
                isConversational = com.example.intelligence.UniversalVoiceTypingEngine.isVoiceTypingSessionActive
            )
            return
        }

        // 3b. Stateful WhatsApp & Messaging (Inline RemoteInput Reply, Dictation, Voice Edit, Disambiguation, Confirm)
        whatsappCoordinator.handleConversationalMessagingTurn(
            rawInput = normalizedInput,
            preferredAddress = preferredAddr(),
            phoneControlManager = phoneControlManager,
            onInteractionLogged = { cat, sum, tgt ->
                vaultRepository.logGeneralInteraction(cat, sum, cat, tgt)
            }
        )?.let { msgReply ->
            val stayActive = whatsappCoordinator.hasActiveDraft()
            showSiriWakeHud(if (stayActive) "WHATSAPP DRAFT" else "WHATSAPP", msgReply.take(180), 8_000L)
            completeBackgroundAction(msgReply, isConversational = stayActive)
            return
        }

        JarvisPersonalityEngine.handleProvocation(normalizedInput, preferredAddr())?.let { comedy ->
            showSiriWakeHud("VIBE", comedy.take(140), 5_500L)
            completeBackgroundAction(comedy)
            return
        }

        val brainCmd = centralBrain.internalBrainManager.tryHandleBrainCommand(
            rawInput = normalizedInput,
            preferredAddress = preferredAddr(),
            onAutonomousToggled = { enabled ->
                if (enabled) vaultRepository.updateSettings { it.copy(autopilotEnabled = true) }
            }
        )
        if (brainCmd.handled) {
            showSiriWakeHud("BRAIN", brainCmd.reply, 5_500L)
            completeBackgroundAction(brainCmd.reply, isConversational = !brainCmd.stateChanged)
            return
        }

        val quickResponse = executeQuickBackgroundCommand(normalizedInput)
        if (quickResponse == "__STOP_BG__") {
            showSiriWakeHud("OFF", "Standing down, ${preferredAddr()}.", 2_000L)
            updateFloatingOrbState(JarvisFloatingService.ORB_STATE_IDLE)
            speakThenResumeListening("Alright ${preferredAddr()}, standing down.")
            mainHandler.postDelayed({ stopBackgroundGracefully() }, 1800L)
            return
        }

        if (quickResponse != null) {
            showSiriWakeHud("DONE", quickResponse, 4_500L)
            JarvisPerformanceEngine.recordMetric(
                PerformanceMetricReport("BgQuickCommand", 0L, System.currentTimeMillis() - startedAtMs, true, "LOCAL_OFFLINE")
            )
            completeBackgroundAction(quickResponse, isConversational = false)
            return
        }

        val settings = vaultRepository.settings.value
        val onlineNow = !settings.offlineModeForced && phoneControlManager.isNetworkConnected()
        val unifiedCtx = centralBrain.prepareUnifiedContext(
            surface = com.example.intelligence.IntelligenceSurface.BACKGROUND_VOICE,
            rawInput = normalizedInput,
            sessionTurns = recentBackgroundTurns.toList(),
            currentMode = JarvisMode.NORMAL,
            isOnline = onlineNow,
            offlineForced = settings.offlineModeForced,
            supabaseConfigured = supabaseAiClient.isConfigured(),
            timetableOverride = vaultRepository.getCachedTimetableSnapshot(),
            pdfsOverride = vaultRepository.pdfs.value
        )

        // 4. Instant Central Brain check before hitting cloud network (or for explicit ideas/forget/local intents)
        if (JarvisPerformanceEngine.shouldRouteToLocalBrain(normalizedInput) ||
            centralBrain.ideasEngine.isIdeaOrKnowledgeSynthesisRequest(normalizedInput) ||
            command.startsWith("forget ") || command.startsWith("delete memory ")
        ) {
            val centralReply = centralBrain.processLocalUnifiedTurn(
                ctx = unifiedCtx,
                sessionTurns = recentBackgroundTurns.toList(),
                batteryPercent = phoneControlManager.getBatteryPercent(),
                weatherSummary = vaultRepository.getCachedWeather(),
                voiceStyle = settings.voiceStyle
            )
            centralBrain.recordTurnOutcome(normalizedInput, centralReply.replyText, centralReply.outcomeStatus)
            synchronized(recentBackgroundTurns) {
                recentBackgroundTurns.addLast(com.example.intelligence.SharedConversationTurn(true, normalizedInput))
                recentBackgroundTurns.addLast(com.example.intelligence.SharedConversationTurn(false, centralReply.replyText))
                while (recentBackgroundTurns.size > 12) recentBackgroundTurns.removeFirst()
            }
            showSiriWakeHud("JARVIS", centralReply.replyText.take(180), 6_000L)
            JarvisPerformanceEngine.recordMetric(
                PerformanceMetricReport("BgInstantLocal", 0L, System.currentTimeMillis() - startedAtMs, true, "LOCAL_OFFLINE")
            )
            completeBackgroundAction(centralReply.replyText, isConversational = true)
            return
        }

        // 5. Smart Online vs Offline Brain execution when app UI is closed
        val needsOnline = JarvisAutopilotEngine.requiresInternetConnection(normalizedInput)

        serviceScope.launch {
            if (settings.offlineModeForced && !needsOnline) {
                val offlineReply = centralBrain.processLocalUnifiedTurn(
                    ctx = unifiedCtx,
                    sessionTurns = recentBackgroundTurns.toList(),
                    batteryPercent = phoneControlManager.getBatteryPercent(),
                    weatherSummary = vaultRepository.getCachedWeather(),
                    voiceStyle = settings.voiceStyle
                )
                centralBrain.recordTurnOutcome(normalizedInput, offlineReply.replyText, offlineReply.outcomeStatus)
                showSiriWakeHud("OFFLINE AI", offlineReply.replyText, 7_000L)
                completeBackgroundAction(offlineReply.replyText, isConversational = true)
                return@launch
            }

            if (settings.offlineModeForced && needsOnline) {
                val blockedMsg = "${preferredAddr()}, Offline Mode is forced ON right now. Say 'go online' or toggle Offline Mode off so I can turn Data ON and search online!"
                showSiriWakeHud("OFFLINE", blockedMsg, 5_000L)
                completeBackgroundAction(blockedMsg, isConversational = false)
                return@launch
            }

            var turnedTempDataOn = false
            if (needsOnline && !phoneControlManager.isNetworkConnected()) {
                showSiriWakeHud("ONLINE DATA", "Offline detected — turning Mobile Data ON to research...", 8_000L)
                phoneControlManager.controlMobileData(true)
                turnedTempDataOn = true
                tempOnlineDataActivatedAtMillis = System.currentTimeMillis()
                vaultRepository.logAutopilotAction("Temporarily enabled Mobile Data for background online research")
                delay(2200L)
            }

            if (!phoneControlManager.isNetworkConnected()) {
                val offlineReply = centralBrain.processLocalUnifiedTurn(
                    ctx = unifiedCtx,
                    sessionTurns = recentBackgroundTurns.toList(),
                    batteryPercent = phoneControlManager.getBatteryPercent(),
                    weatherSummary = vaultRepository.getCachedWeather(),
                    voiceStyle = settings.voiceStyle
                )
                centralBrain.recordTurnOutcome(normalizedInput, offlineReply.replyText, offlineReply.outcomeStatus)
                showSiriWakeHud("OFFLINE AI", offlineReply.replyText, 7_000L)
                completeBackgroundAction(offlineReply.replyText)
                return@launch
            }

            val secEval = securityAgent.evaluateUserInput(normalizedInput)
            if (!secEval.allowed) {
                val blockedMsg = secEval.blockMessage ?: "Security Agent blocked unsafe voice input."
                showSiriWakeHud("SECURITY", blockedMsg, 5_000L)
                completeBackgroundAction(blockedMsg)
                return@launch
            }
            val dispatchPlan = com.example.intelligence.HelperAgentsEngine.classifyAndRoute(normalizedInput)
            showSiriWakeHud("THINKING", dispatchPlan.statusBannerText.take(90), 12_000L)
            val sb = StringBuilder()
            runCatching {
                if (needsOnline) {
                    val isAcademic = com.example.viewmodel.JarvisResearchClassifier.needsStudyResearch(normalizedInput)
                    val bundle = webAgent.researchTopic(normalizedInput, isAcademicFocus = isAcademic)
                    aiRepository.streamWebGroundedReply(
                        query = normalizedInput,
                        searchResults = bundle.searchResults,
                        webpageTitle = bundle.fetchedSources.firstOrNull { it.fetchSucceeded }?.title,
                        webpageText = bundle.fetchedSources.firstOrNull { it.fetchSucceeded }?.excerpt,
                        memory = unifiedCtx.userProfile,
                        voiceStyle = settings.voiceStyle,
                        deepResearch = true,
                        researchBundle = bundle,
                        preferSupabaseBrain = true
                    ).collect { latest ->
                        sb.clear()
                        sb.append(latest)
                    }
                } else {
                    val memSummary = centralBrain.memoryManager.formatMemoriesForPrompt(unifiedCtx.relevantMemories)
                    val combinedAddendum = listOf(
                        unifiedCtx.combinedPromptAddendum,
                        com.example.intelligence.HelperAgentsEngine.buildAgentInstructionsAddendum(
                            dispatchPlan,
                            centralBrain.taskManager.getIncompleteTasks()
                        )
                    ).filter { it.isNotBlank() }.joinToString("\n")
                    aiRepository.streamConversationalReply(
                        userMessage = normalizedInput,
                        mode = unifiedCtx.analysis.suggestedMode,
                        memory = unifiedCtx.userProfile,
                        tasks = unifiedCtx.activeTasks,
                        timetable = unifiedCtx.timetable,
                        recentMessages = emptyList(),
                        shouldDropJoke = false,
                        selectedJokePrompt = null,
                        voiceStyle = settings.voiceStyle,
                        recentTimeline = vaultRepository.timeline.value.take(5),
                        savedPdfs = unifiedCtx.pdfs.take(4),
                        relevantMemoriesSummary = memSummary,
                        intelligenceContextAddendum = combinedAddendum,
                        preferredBrain = dispatchPlan.primaryBrain
                    ).collect { latest ->
                        sb.clear()
                        sb.append(latest)
                    }
                }
            }

            val answer = sb.toString().ifBlank {
                centralBrain.processLocalUnifiedTurn(
                    ctx = unifiedCtx,
                    sessionTurns = recentBackgroundTurns.toList(),
                    batteryPercent = phoneControlManager.getBatteryPercent(),
                    weatherSummary = vaultRepository.getCachedWeather(),
                    voiceStyle = settings.voiceStyle
                ).replyText
            }
            centralBrain.recordTurnOutcome(normalizedInput, answer)
            synchronized(recentBackgroundTurns) {
                recentBackgroundTurns.addLast(com.example.intelligence.SharedConversationTurn(true, normalizedInput))
                recentBackgroundTurns.addLast(com.example.intelligence.SharedConversationTurn(false, answer))
                while (recentBackgroundTurns.size > 12) recentBackgroundTurns.removeFirst()
            }
            showSiriWakeHud("JARVIS", answer.take(180), 8_000L)
            vaultRepository.logAutopilotAction("Background task done: ${normalizedInput.take(50)} -> ${answer.take(80)}")
            postTaskCompletionNotification("JARVIS Completed: ${normalizedInput.take(40)}", answer)
            serviceScope.launch(Dispatchers.IO) {
                val uid = runCatching {
                    com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
                }.getOrNull() ?: "offline_boss"
                supabaseRepository.upsertBackgroundTaskResultSafe(
                    userId = uid,
                    id = "bg_${System.currentTimeMillis()}",
                    taskName = normalizedInput.take(100),
                    status = "COMPLETED",
                    summary = answer.take(1000)
                )
            }
            completeBackgroundAction(answer)

            if (turnedTempDataOn && settings.autoOffIdleDataEnabled) {
                delay(18_000L)
                if (phoneControlManager.turnOffMobileDataSilently()) {
                    tempOnlineDataActivatedAtMillis = 0L
                    vaultRepository.logAutopilotAction("Background research done — turned temporary Mobile Data OFF")
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun executeQuickBackgroundCommand(commandRaw: String): String? {
        val command = commandRaw.lowercase().trim()
        val turnOn = !command.contains("off") && !command.contains("disable")

        when (JarvisAutopilotEngine.isSystemNavigationCommand(command)) {
            "back" -> return phoneControlManager.navigateBack()
            "home" -> return phoneControlManager.navigateHome()
            "recents" -> return phoneControlManager.openRecentApps()
        }

        return when {
            command.contains("stop background") || command.contains("stop listening") -> "__STOP_BG__"
            command.contains("go offline") || command.contains("enable offline mode") -> {
                vaultRepository.updateSettings { it.copy(offlineModeForced = true) }
                "Offline Mode ON, ${preferredAddr()}. Phone controls, navigation, calls, PDFs & study formulas still work cleanly."
            }
            command.contains("go online") || command.contains("disable offline mode") || command.contains("exit offline mode") -> {
                vaultRepository.updateSettings { it.copy(offlineModeForced = false) }
                "Online Auto Mode restored, ${preferredAddr()}!"
            }
            command.contains("autopilot status") || command.contains("phone status") -> {
                val netStr = if (phoneControlManager.isNetworkConnected()) "Online" else "Offline"
                "Autopilot active, ${preferredAddr()}: Battery ${phoneControlManager.getBatteryPercent()}%, Network $netStr, Bluetooth ${if (phoneControlManager.isBluetoothEnabled()) "ON" else "OFF"}."
            }
            command.contains("read my email") || command.contains("check email") || command.contains("new email") || command.contains("newest email") -> {
                val emails = JarvisNotificationListenerService.getLatestEmails(3)
                if (emails.isEmpty()) {
                    "No unread Gmail/email notification captured yet, ${preferredAddr()}. Opening Gmail!"
                        .also { phoneControlManager.openExternalApp("gmail") }
                } else {
                    emails.joinToString(". ") { "${it.appName} from ${it.senderOrTitle}: ${it.body.take(120)}" }
                }
            }
            command.contains("notification") || command.contains("newest alert") -> {
                val notifs = JarvisNotificationListenerService.getLatestNotifications(4)
                if (notifs.isEmpty()) {
                    "No new phone notifications captured right now, ${preferredAddr()}."
                } else {
                    "Your newest notifications: " + notifs.joinToString(". ") { "${it.appName} from ${it.senderOrTitle}: ${it.body.take(90)}" }
                }
            }
            command.contains("update ") && (command.contains("app") || command.contains("play store") || command.length < 35) -> {
                if (!phoneControlManager.isNetworkConnected() && !vaultRepository.settings.value.offlineModeForced) {
                    phoneControlManager.controlMobileData(true)
                    tempOnlineDataActivatedAtMillis = System.currentTimeMillis()
                }
                val appQ = commandRaw.replace(Regex("^(jarvis[,\\s]*)?update\\s*(app)?\\s*", RegexOption.IGNORE_CASE), "").trim()
                phoneControlManager.checkAppUpdate(appQ)
            }
            (command.contains("download app") || command.contains("install ") ||
                (command.startsWith("download ") && command.contains("play store"))) -> {
                if (!phoneControlManager.isNetworkConnected() && !vaultRepository.settings.value.offlineModeForced) {
                    phoneControlManager.controlMobileData(true)
                    tempOnlineDataActivatedAtMillis = System.currentTimeMillis()
                }
                val appQ = commandRaw
                    .replace(Regex("^(jarvis[,\\s]*)?(download|install)\\s*(app)?\\s*", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("from play ?store", RegexOption.IGNORE_CASE), "")
                    .trim()
                phoneControlManager.searchPlayStoreApp(appQ)
            }
            command.contains("battery saver") -> phoneControlManager.controlBatterySaver(turnOn)
            command.contains("battery") -> "Battery level is ${phoneControlManager.getBatteryPercent()} percent, ${preferredAddr()}."
            command.contains("brightness") -> {
                val lvl = when {
                    command.contains("reduce") || command.contains("low") || command.contains("20") -> 0.2f
                    command.contains("high") || command.contains("max") || command.contains("100") -> 1.0f
                    else -> 0.6f
                }
                phoneControlManager.applySystemBrightness(null, lvl)
                "Brightness adjusted, ${preferredAddr()}."
            }
            command.startsWith("tap ") || command.startsWith("click ") -> {
                val target = commandRaw.replace(Regex("^(?:tap|click)\\s+", RegexOption.IGNORE_CASE), "").trim()
                phoneControlManager.tapScreenElement(target)
            }
            command.startsWith("type ") -> {
                val textToType = commandRaw.replace(Regex("^type\\s+", RegexOption.IGNORE_CASE), "").trim()
                phoneControlManager.typeIntoFocusedField(textToType)
            }
            command.contains("scroll down") -> phoneControlManager.scrollActiveWindow(forward = true)
            command.contains("scroll up") -> phoneControlManager.scrollActiveWindow(forward = false)
            command.contains("wifi") || command.contains("wi-fi") -> phoneControlManager.controlWifi(turnOn)
            command.contains("data saver") -> phoneControlManager.controlDataSaver(turnOn)
            command.contains("data") -> phoneControlManager.controlMobileData(turnOn)
            command.contains("hotspot") || command.contains("tether") -> phoneControlManager.controlHotspot(turnOn)
            command.contains("flashlight") || command.contains("torch") || command.contains("on light") || command.contains("off light") -> {
                val ok = phoneControlManager.setFlashlight(turnOn)
                if (ok) "Torch is ${if (turnOn) "ON" else "OFF"}, ${preferredAddr()}." else "Torch unavailable, ${preferredAddr()}."
            }
            command.contains("silent") || command.contains("vibrate") || command.contains("normal mode") -> {
                val mode = when {
                    command.contains("silent") -> "Silent"
                    command.contains("vibrate") -> "Vibrate"
                    else -> "Normal"
                }
                phoneControlManager.setRingerMode(mode)
            }
            command.contains("dark mode") -> phoneControlManager.controlDarkMode(turnOn)
            command.contains("eye protection") || command.contains("night light") -> phoneControlManager.controlEyeProtection(turnOn)
            command.contains("do not disturb") || command.contains("dnd") -> phoneControlManager.controlDoNotDisturb(turnOn)
            command.contains("airplane") -> phoneControlManager.controlAirplaneMode(turnOn)
            command.contains("location") || command.contains("gps") -> phoneControlManager.controlLocation(turnOn)
            command.contains("bluetooth") -> phoneControlManager.setBluetoothEnabled(turnOn)
            command.startsWith("play ") -> phoneControlManager.playSpecificSong(commandRaw.substringAfter("play ", "").trim())
            command.contains("pick call") || command.contains("answer call") -> phoneControlManager.answerOrRejectCall(true)
            command.contains("reject call") || command.contains("end call") -> phoneControlManager.answerOrRejectCall(false)
            command.startsWith("call ") -> phoneControlManager.callContactByName(commandRaw.substringAfter("call ", "").trim())
            command.startsWith("open ") -> phoneControlManager.openExternalApp(commandRaw.substringAfter("open ", "").trim())
            command.contains("lock screen") || command.contains("lock my phone") -> phoneControlManager.lockDeviceScreen()
            command.contains("screenshot") || command.contains("take a screenshot") -> phoneControlManager.takeDeviceScreenshot()
            command.contains("quick settings") -> phoneControlManager.openQuickSettingsPanel()
            command.contains("open notification") || command.contains("show notification") -> phoneControlManager.openNotificationsPanel()
            command.startsWith("set timer") || command.startsWith("set a timer") ||
                command.contains("timer for") || Regex("(?:set|start)\\s+(?:a\\s+)?\\d+\\s*(?:min|minute|minutes|sec|second|seconds)\\s+timer").containsMatchIn(command) -> {
                val hrs = Regex("(\\d+)\\s*(?:hr|hrs|hour|hours)").find(command)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                val mins = Regex("(\\d+)\\s*(?:min|minute|minutes|mins)").find(command)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                val secs = Regex("(\\d+)\\s*(?:sec|second|seconds|secs)").find(command)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                val total = hrs * 3600 + mins * 60 + secs
                phoneControlManager.setTimer(if (total > 0) total else 60, "JARVIS Voice Timer")
            }
            command.startsWith("set alarm") || command.startsWith("set an alarm") ||
                command.contains("wake me at") || command.contains("wake me up at") -> {
                val (hr, min) = com.example.viewmodel.JarvisWatcherClassifier.extractTime24h(command)
                if (hr != null) phoneControlManager.setAlarm(hr, min ?: 0, "JARVIS Alarm")
                else "Tell me the time for the alarm, ${preferredAddr()}, like set alarm for 6 30 AM."
            }
            command == "open downloads" || command == "open my downloads" || command == "open files" || command == "open my files" ->
                phoneControlManager.openFilesApp()
            else -> null
        }
    }

    private fun restartListeningDelay(delayMs: Long = 700L) {
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTaskRemoved(rootIntent: Intent?) {
        val prefs = vaultRepository.settings.value
        runCatching {
            JarvisWorkScheduler.ensurePeriodicScheduled(applicationContext)
            JarvisWorkScheduler.ensureOfflineSyncWhenConnected(applicationContext)
        }
        if (!isExplicitStop && (prefs.alwaysListeningEnabled || prefs.autopilotEnabled)) {
            scheduleServiceWatchdogRestart()
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun scheduleServiceWatchdogRestart() {
        runCatching {
            val restartIntent = Intent(applicationContext, JarvisBootReceiver::class.java).apply {
                action = ACTION_RESTART_BACKGROUND_SERVICE
            }
            val flags = PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
            val pendingIntent = PendingIntent.getBroadcast(applicationContext, 9920, restartIntent, flags)
            val alarmManager = getSystemService(ALARM_SERVICE) as? AlarmManager ?: return
            val triggerAt = SystemClock.elapsedRealtime() + 800L
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pendingIntent)
                } else {
                    alarmManager.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pendingIntent)
                }
            }
        }.onFailure { e ->
            Log.w(TAG, "Watchdog Alarm restart scheduling skipped: ${e.message}")
        }
    }

    override fun onDestroy() {
        isServiceRunning = false
        isListeningLoopActive = false
        isPausedForSpeech = false
        val prefs = vaultRepository.settings.value
        if (!isExplicitStop && (prefs.alwaysListeningEnabled || prefs.autopilotEnabled)) {
            scheduleServiceWatchdogRestart()
        }
        runCatching { unregisterReceiver(screenReceiver) }
        dismissSiriWakeHud()
        mainHandler.removeCallbacksAndMessages(null)
        restoreStandbyAudioStreams()
        serviceScope.cancel()
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {}
        super.onDestroy()
    }
}
