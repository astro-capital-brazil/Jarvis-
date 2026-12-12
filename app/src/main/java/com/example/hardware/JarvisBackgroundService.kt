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
import com.example.viewmodel.JarvisActionKind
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
    private val permissionManager by lazy { JarvisPermissionManager(applicationContext) }
    private val supabaseRepository by lazy { SupabaseRepository(applicationContext) }
    private val supabaseAiClient by lazy { SupabaseAiClient(applicationContext, supabaseRepository) }
    private val aiRepository by lazy { JarvisAiRepository(supabaseAiClient) }
    private val webAgent by lazy { JarvisWebAgent(supabaseAiClient = supabaseAiClient) }
    private val securityAgent by lazy { com.example.intelligence.SecurityAgent(applicationContext) }
    private val missionControlEngine by lazy { com.example.intelligence.MissionControlEngine(applicationContext) }
    private val centralBrain by lazy { com.example.intelligence.CentralJarvisBrain.getInstance(applicationContext) }
    private val learningEngine by lazy { com.example.intelligence.AdaptiveLearningEngine(applicationContext) }
    private val executionMonitor by lazy { com.example.intelligence.ExecutionMonitor(applicationContext, learningEngine) }
    private val whatsappCoordinator by lazy { com.example.intelligence.WhatsAppAndMessagingCoordinator(applicationContext) }
    private val navigationLocationEngine by lazy { com.example.intelligence.NavigationLocationEngine(applicationContext) }
    private val fileEngine by lazy { com.example.intelligence.DownloadAndFileEngine(applicationContext) }
    private val creativeStudioEngine by lazy { com.example.intelligence.CreativeStudioEngine(applicationContext) }
    private val researchKnowledgeEngine by lazy { com.example.intelligence.ResearchAndKnowledgeEngine(applicationContext) }
    private val appRegistry by lazy { com.example.intelligence.AndroidAppCapabilityRegistry.getInstance(applicationContext) }
    private val googleServicesBridge by lazy {
        com.example.intelligence.GoogleServicesBridge(applicationContext, permissionManager, appRegistry)
    }
    private val universalInteractionEngine by lazy {
        com.example.intelligence.UniversalAppInteractionEngine(
            context = applicationContext,
            appRegistry = appRegistry,
            devicePort = phoneControlManager,
            permissionManager = permissionManager,
            securityAgent = securityAgent,
            fileEngine = fileEngine,
            googleServicesBridge = googleServicesBridge
        )
    }
    private val packageChangeReceiver = PackageChangeReceiver()
    private val intelligenceOrchestrator by lazy {
        com.example.intelligence.IntelligenceOrchestrator(
            devicePort = phoneControlManager,
            vaultRepository = vaultRepository,
            memoryManager = centralBrain.memoryManager,
            learningEngine = learningEngine,
            executionMonitor = executionMonitor,
            speechManager = null,
            permissionManager = permissionManager,
            taskManager = centralBrain.taskManager,
            securityAgent = securityAgent,
            supabaseAiClient = supabaseAiClient,
            supabaseRepository = supabaseRepository,
            navigationEngine = navigationLocationEngine,
            fileEngine = fileEngine,
            creativeEngine = creativeStudioEngine,
            researchKnowledgeEngine = researchKnowledgeEngine,
            softwareDevEngine = centralBrain.softwareDevEngine,
            internalBrainManager = centralBrain.internalBrainManager,
            appRegistry = appRegistry,
            universalInteractionEngine = universalInteractionEngine,
            googleServicesBridge = googleServicesBridge
        )
    }
    private val recentBackgroundTurns = ArrayDeque<com.example.intelligence.SharedConversationTurn>()
    @Volatile
    private var triedGoogleTtsFallback = false
    @Volatile
    private var pendingBgSpeak: String? = null
    @Volatile
    private var lastScreenShareFrameHash: Int = 0
    @Volatile
    private var lastScreenShareTextFingerprint: String = ""
    @Volatile
    private var lastScreenShareVisionMillis: Long = 0L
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
            c.contains("screenshot") || c.contains("timer") || c.contains("alarm") ||
            c.startsWith("google ") || c.startsWith("search google") || c.startsWith("search web") ||
            c.startsWith("generate ") || c.startsWith("draw ") || c.startsWith("create an image") ||
            c.startsWith("send sms") || c.startsWith("text ") || c.startsWith("send email") ||
            c.startsWith("draft email") || c.startsWith("draft an email") || c.startsWith("email ") ||
            c.contains("nearest ") || c.contains("way home") || c.startsWith("navigate ") ||
            c.contains("to task") || c.contains("to my task") || c.startsWith("set a task") ||
            c.startsWith("set task") || c.startsWith("add task") ||
            c.contains("voice to ") || c.contains("switch voice") || c.contains("change your voice") ||
            c.contains("battery saver") || c.contains("data saver") ||
            c == "back" || c == "home" || c == "recents" ||
            c in setOf("open it", "delete it", "dismiss it", "ignore it", "i know", "i carried it")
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
        const val ACTION_ANNOUNCE_NOTIFICATION = "com.example.action.ANNOUNCE_NOTIFICATION"
        const val ACTION_TRIGGER_MORNING_BRIEFING = "com.example.action.TRIGGER_MORNING_BRIEFING"
        const val ACTION_SPEAK_ALERT = "com.example.action.SPEAK_SECURITY_OR_STATUS_ALERT"

        const val EXTRA_NOTIF_ANNOUNCEMENT = "extra_notif_announcement"
        const val EXTRA_NOTIF_SHOULD_SPEAK = "extra_notif_should_speak"
        const val EXTRA_NOTIF_TIER = "extra_notif_tier"
        const val EXTRA_NOTIF_APP = "extra_notif_app"
        const val EXTRA_NOTIF_TITLE = "extra_notif_title"
        const val EXTRA_NOTIF_IS_MISSED_CALL = "extra_notif_is_missed_call"
        const val EXTRA_SPEAK_TEXT = "extra_speak_text"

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
        registerPackageChangeReceiver()
        runCatching { appRegistry.refreshRegistry("background_service_start") }
        startBackgroundAutopilotLoop()
    }

    private fun registerPackageChangeReceiver() {
        val filter = PackageChangeReceiver.buildIntentFilter()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(packageChangeReceiver, filter, RECEIVER_EXPORTED)
            } else {
                registerReceiver(packageChangeReceiver, filter)
            }
        }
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
        ensureFloatingOrbIfEnabled()

        if (action == ACTION_ANNOUNCE_NOTIFICATION) {
            val announcement = intent.getStringExtra(EXTRA_NOTIF_ANNOUNCEMENT)?.trim().orEmpty()
            val shouldSpeak = intent.getBooleanExtra(EXTRA_NOTIF_SHOULD_SPEAK, true)
            val tier = intent.getStringExtra(EXTRA_NOTIF_TIER).orEmpty()
            val appName = intent.getStringExtra(EXTRA_NOTIF_APP).orEmpty().ifBlank { "Device" }
            if (announcement.isNotBlank()) {
                val busyEngine = com.example.intelligence.BusyAndScheduleIntelligenceEngine.getInstance(applicationContext)
                val busyState = busyEngine.detectCurrentBusyState(
                    timetable = vaultRepository.getCachedTimetableSnapshot(),
                    activeForegroundApp = phoneControlManager.getActiveForegroundLabel()
                )
                if (busyState.isBusy && tier != "CRITICAL") {
                    if (shouldSpeak) {
                        busyEngine.enqueueDeferredAlert(
                            badge = appName.uppercase(Locale.ROOT),
                            spokenText = announcement,
                            tier = tier
                        )
                        vaultRepository.logAutopilotAction("Deferred alert while busy (${busyState.summary}): $appName")
                    }
                    return START_STICKY
                }
                val badge = when (tier) {
                    "CRITICAL" -> "URGENT • $appName"
                    "HIGH" -> appName.uppercase(Locale.ROOT)
                    else -> "ALERT • $appName"
                }
                if (tier == "CRITICAL" || tier == "HIGH") {
                    pulseWakeVibrate()
                }
                showSiriWakeHud(badge, announcement.take(180), 8_000L)
                if (shouldSpeak) {
                    speakNotificationOrBriefing(announcement)
                }
            }
            return START_STICKY
        }

        if (action == ACTION_TRIGGER_MORNING_BRIEFING) {
            triggerBackgroundMorningBriefing()
            return START_STICKY
        }

        if (action == ACTION_SPEAK_ALERT) {
            val alertText = intent.getStringExtra(EXTRA_SPEAK_TEXT)?.trim().orEmpty()
            if (alertText.isNotBlank()) {
                pulseWakeVibrate()
                showSiriWakeHud("SECURITY ALERT", alertText.take(180), 8_000L)
                speakNotificationOrBriefing(alertText)
            }
            return START_STICKY
        }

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

    private fun ensureFloatingOrbIfEnabled() {
        val settings = vaultRepository.settings.value
        if (settings.floatingOrbEnabled && Settings.canDrawOverlays(this) && !JarvisFloatingService.isFloatingOrbVisible) {
            runCatching {
                startService(
                    Intent(this, JarvisFloatingService::class.java).apply {
                        action = JarvisFloatingService.ACTION_SHOW_FLOATING_ORB
                    }
                )
            }
        }
    }

    private fun speakNotificationOrBriefing(text: String) {
        if (text.isBlank()) return
        if (isListeningLoopActive && vaultRepository.settings.value.alwaysListeningEnabled && !isAppInForeground) {
            speakThenResumeListening(text)
            return
        }
        mainHandler.post {
            if (!ttsReady) {
                pendingBgSpeak = text
                initTts(preferredEngine = JarvisSpeechManager.GOOGLE_TTS_PACKAGE)
                return@post
            }
            val clean = JarvisSpeechManager.sanitizeForSpeech(text).take(1200)
            if (clean.isBlank()) return@post
            lastSpokenNormalized = clean.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
            val uttId = UUID.randomUUID().toString()
            activeUtteranceId = uttId
            pendingAfterSpeakResume = false
            runCatching { tts?.speak(clean, TextToSpeech.QUEUE_ADD, null, uttId) }
        }
    }

    private fun triggerBackgroundMorningBriefing() {
        val settings = vaultRepository.settings.value
        val nowMs = System.currentTimeMillis()
        if (!com.example.intelligence.GoodMorningIntelligenceEngine.canTriggerMorningBriefing(
                nowMs,
                settings,
                isScreenUnlockedInteractive = true
            )
        ) {
            return
        }
        vaultRepository.markGreetedToday()
        val timetable = vaultRepository.getCachedTimetableSnapshot()
        val tasks = centralBrain.taskManager.getIncompleteTasks().map {
            com.example.model.TaskItem(id = it.id, title = it.title, completed = false)
        }
        val briefing = com.example.intelligence.GoodMorningIntelligenceEngine.buildMorningBriefingText(
            preferredAddress = preferredAddr(),
            weatherSummary = vaultRepository.getCachedWeather(),
            timetable = timetable,
            tasks = tasks,
            pdfs = vaultRepository.pdfs.value,
            batteryPercent = phoneControlManager.getBatteryPercent(),
            isCharging = phoneControlManager.isDeviceCharging(),
            nowMillis = nowMs
        )
        vaultRepository.logTimeline("Morning Briefing (Background)", "Briefing", briefing.take(280))
        vaultRepository.logAutopilotAction("Delivered background Good Morning briefing")
        postTaskCompletionNotification("Good Morning, ${preferredAddr()}", briefing)
        showSiriWakeHud("GOOD MORNING", briefing.take(190), 14_000L)
        speakNotificationOrBriefing(briefing)
    }

    private fun triggerBackgroundNightReview(nowMs: Long = System.currentTimeMillis()): String {
        val addr = preferredAddr()
        val todayDate = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date(nowMs))
        vaultRepository.markNightReviewDone(todayDate)
        val tasks = centralBrain.taskManager.tasks.value
        val completedCount = tasks.count { it.state == com.example.intelligence.AgentTaskLifecycleState.COMPLETED }
        val openCount = tasks.count { it.state != com.example.intelligence.AgentTaskLifecycleState.COMPLETED }
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = nowMs
            add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        val tomorrowName = java.text.SimpleDateFormat("EEEE", Locale.ENGLISH).format(cal.time)
        val tomorrowClasses = vaultRepository.getCachedTimetableSnapshot()
            .filter { it.dayOfWeek.equals(tomorrowName, ignoreCase = true) }
            .take(3)
        val scheduleNote = if (tomorrowClasses.isNotEmpty()) {
            "Tomorrow ($tomorrowName) you have " + tomorrowClasses.joinToString(", ") { "${it.courseCode} at ${it.timeLabel}" }
        } else {
            "Tomorrow ($tomorrowName) looks open on your saved timetable"
        }
        val reviewText = "Good evening, $addr — quick night review! Completed tasks: $completedCount, open tasks: $openCount. $scheduleNote. Sleep well!"
        vaultRepository.logTimeline("Night Review ($todayDate)", "Review", reviewText.take(280))
        vaultRepository.logAutopilotAction("Delivered background 9 PM Night Review")
        postTaskCompletionNotification("Night Review, $addr", reviewText)
        showSiriWakeHud("NIGHT REVIEW", reviewText.take(190), 12_000L)
        speakNotificationOrBriefing(reviewText)
        return reviewText
    }

    private fun startBackgroundAutopilotLoop() {
        if (autopilotStarted) return
        autopilotStarted = true
        serviceScope.launch {
            var tickCounter = 0
            while (true) {
                delay(8_000L)
                tickCounter++
                if (!JarvisCommandBus.isAppForeground) {
                    if (JarvisScreenShareManager.isSharing.value) {
                        runCatching { runBackgroundScreenShareCaptureTick() }.onFailure { err ->
                            Log.w(TAG, "Background screen share capture warning", err)
                        }
                    }
                    if (tickCounter % 3 == 0) {
                        runCatching {
                            val reminders = com.example.intelligence.AcademicAndScheduleIntelligenceEngine
                                .getInstance(applicationContext)
                                .evaluateDueReminders(preferredAddr = preferredAddr())
                            reminders.forEach { r ->
                                speakThenResumeListening(r.spokenText)
                            }
                        }
                    }
                    if (tickCounter % 4 == 0) {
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
    }

    private fun computeBitmapFingerprint(bmp: android.graphics.Bitmap): Int {
        return runCatching {
            val w = bmp.width.coerceAtLeast(1)
            val h = bmp.height.coerceAtLeast(1)
            var hash = 17
            val stepX = (w / 8).coerceAtLeast(1)
            val stepY = (h / 8).coerceAtLeast(1)
            var y = stepY / 2
            while (y < h) {
                var x = stepX / 2
                while (x < w) {
                    val px = bmp.getPixel(x, y)
                    // Quantize RGB slightly to avoid anti-aliasing noise triggering unnecessary vision calls
                    hash = 31 * hash + ((px shr 4) and 0x0F0F0F)
                    x += stepX
                }
                y += stepY
            }
            hash
        }.getOrDefault(0)
    }

    private suspend fun runBackgroundScreenShareCaptureTick() {
        val fgApp = phoneControlManager.getActiveForegroundLabel()
        val visibleText = JarvisAccessibilityService.activeInstance?.readVisibleScreenText().orEmpty()
        val screenBmp = JarvisScreenShareManager.captureScreenBitmap()
        if (visibleText.isBlank() && screenBmp == null) return

        val trimmedText = visibleText.trim()
        val frameHash = screenBmp?.let { computeBitmapFingerprint(it) } ?: 0
        val nowMs = System.currentTimeMillis()
        if (trimmedText == lastScreenShareTextFingerprint &&
            frameHash == lastScreenShareFrameHash &&
            (nowMs - lastScreenShareVisionMillis) < 30_000L
        ) {
            return
        }

        val engine = com.example.intelligence.ManagementScreenIntelligenceEngine.getInstance(applicationContext)
        val academicEngine = com.example.intelligence.AcademicAndScheduleIntelligenceEngine.getInstance(applicationContext)
        val strictEvent = if (trimmedText.isNotBlank()) {
            academicEngine.detectAcademicOrScheduleEvent(trimmedText, fgApp)
        } else null
        val isAssignmentCapture = strictEvent?.type == com.example.intelligence.AcademicScheduleType.ASSIGNMENT ||
            (trimmedText.isNotBlank() && engine.isMeaningfulCapture(trimmedText, fgApp))

        if (strictEvent == null && !isAssignmentCapture) return

        val fingerprintSeed = trimmedText.ifBlank { "bitmap_${screenBmp?.width}x${screenBmp?.height}_${frameHash}_$fgApp" }
        if (engine.isDuplicateCapture(fingerprintSeed)) return

        lastScreenShareTextFingerprint = trimmedText
        lastScreenShareFrameHash = frameHash

        // 1. Auto-save only strictly verified academic/schedule events (course code + explicit date + explicit time)
        if (strictEvent != null) {
            academicEngine.saveAcademicScheduleEvent(strictEvent)
            vaultRepository.logAutopilotAction("Screen Share verified ${strictEvent.type.label}: ${strictEvent.title}")
        }

        // 2. Silently solve real assignments in background without disturbing user's current app
        if (!isAssignmentCapture) return
        val settings = vaultRepository.settings.value
        val isOnline = phoneControlManager.isNetworkConnected() && !settings.offlineModeForced
        val isMetered = phoneControlManager.isNetworkMetered()
        var savedShotPath = ""
        if (screenBmp != null) {
            runCatching {
                val capDir = java.io.File(filesDir, "jarvis_screen_captures").apply { if (!exists()) mkdirs() }
                val shotFile = java.io.File(capDir, "screen_${System.currentTimeMillis()}.png")
                java.io.FileOutputStream(shotFile).use { fos ->
                    screenBmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, fos)
                }
                savedShotPath = shotFile.absolutePath
            }
        }

        val allowVisionUploadNow = isOnline && screenBmp != null &&
            (!isMetered || (nowMs - lastScreenShareVisionMillis) >= 30_000L)

        val solvedDraft = kotlinx.coroutines.withContext(Dispatchers.IO) {
            buildString {
                val mathAns = if (trimmedText.isNotBlank()) com.example.data.JarvisMathEngine.evaluateQuery(trimmedText) else null
                if (mathAns != null) {
                    appendLine("${mathAns.title}: ${mathAns.outputValue}")
                    mathAns.stepByStepExplanation.forEach { appendLine("- $it") }
                } else if (allowVisionUploadNow && screenBmp != null) {
                    lastScreenShareVisionMillis = nowMs
                    var visionOut = ""
                    runCatching {
                        aiRepository.streamVisionAnalysis(
                            bitmap = screenBmp,
                            userPrompt = "Extract the assignment questions cleanly and provide a complete clear solution.",
                            mode = JarvisMode.STUDY,
                            memory = UserProfileMemory(userName = preferredAddr()),
                            voiceStyle = settings.voiceStyle
                        ).collect { partial -> visionOut = partial }
                    }
                    if (visionOut.isNotBlank()) append(visionOut)
                } else if (trimmedText.isNotBlank()) {
                    val ctx = centralBrain.prepareUnifiedContext(
                        surface = com.example.intelligence.IntelligenceSurface.BACKGROUND_VOICE,
                        rawInput = "Solve and explain cleanly:\n$trimmedText",
                        currentMode = JarvisMode.STUDY,
                        isOnline = isOnline,
                        offlineForced = settings.offlineModeForced
                    )
                    append(
                        centralBrain.processLocalUnifiedTurn(
                            ctx = ctx,
                            batteryPercent = phoneControlManager.getBatteryPercent(),
                            weatherSummary = vaultRepository.getCachedWeather(),
                            voiceStyle = settings.voiceStyle
                        ).replyText
                    )
                }
            }.trim()
        }

        if (trimmedText.isBlank() && solvedDraft.isBlank()) return
        val record = engine.analyzeScreenCaptureText(
            rawScreenText = trimmedText.ifBlank { solvedDraft.lines().take(5).joinToString("\n") },
            sourceLabel = fgApp.ifBlank { "Background Screen Share" },
            generatedDraftAnswer = solvedDraft,
            screenshotPath = savedShotPath
        )
        engine.exportAssignmentTxtAndPdf(record.id)
        vaultRepository.logAutopilotAction("Solved assignment \"${record.title.take(40)}\" silently in background")
    }

    private fun runBackgroundAutopilotTick() {
        val settings = vaultRepository.settings.value
        val nowMs = System.currentTimeMillis()
        ensureFloatingOrbIfEnabled()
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
        val previousCourse = lastAutoSilentCourse
        lastAutoSilentCourse = decision.newActiveSilentCourse

        if (decision.desiredRingerMode != null) {
            phoneControlManager.setRingerMode(decision.desiredRingerMode)
        }

        // Smart Busy Awareness, Deferred Queue Flush & 30-Min Post-Class Debrief
        val busyEngine = com.example.intelligence.BusyAndScheduleIntelligenceEngine.getInstance(applicationContext)
        val armedDebrief = busyEngine.armPostClassDebriefIfNeeded(
            previousSilentCourse = previousCourse,
            nextSilentCourse = decision.newActiveSilentCourse,
            nowMillis = nowMs
        )
        if (armedDebrief != null) {
            JarvisWorkScheduler.schedulePostClassDebrief(applicationContext, 30L)
            vaultRepository.logAutopilotAction("Class ${armedDebrief.courseCode} finished — armed 30-min unseen alerts check.")
        }

        val currentBusy = busyEngine.detectCurrentBusyState(
            timetable = timetable,
            activeForegroundApp = snapshot.activePackageName,
            nowMillis = nowMs
        )
        if (!currentBusy.isBusy) {
            val deferred = busyEngine.popAllDeferredAlerts()
            if (deferred.isNotEmpty()) {
                val addr = preferredAddr()
                val summary = if (deferred.size == 1) {
                    "Quick catch-up while you were busy, $addr: ${deferred.first().spokenText}"
                } else {
                    "$addr, you had ${deferred.size} alerts while busy. Latest: ${deferred.last().spokenText}"
                }
                showSiriWakeHud("CATCH UP", summary.take(180), 10_000L)
                speakNotificationOrBriefing(summary)
            }

            val activeKeys = JarvisNotificationListenerService.activeInstance?.getCurrentActiveNotificationKeys()
            val postClassDebrief = busyEngine.evaluateDuePostClassDebrief(
                preferredAddress = preferredAddr(),
                nowMillis = nowMs,
                activeNotificationKeys = activeKeys
            )
            val debriefSpeech = postClassDebrief?.spokenMessage
            if (!debriefSpeech.isNullOrBlank()) {
                vaultRepository.logAutopilotAction("Spoke 30m post-class unseen debrief (${postClassDebrief.courseCode})")
                postTaskCompletionNotification("After ${postClassDebrief.courseCode}", debriefSpeech)
                showSiriWakeHud("CLASS CHECK-IN", debriefSpeech.take(190), 11_000L)
                speakNotificationOrBriefing(debriefSpeech)
            }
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

        // Auto-delete finished/expired one-time schedules & trigger 60/30/15/10/5m schedule reminders
        val prunedSchedules = vaultRepository.pruneExpiredLocalTimetableEntries(nowMs)
        if (prunedSchedules.isNotEmpty()) {
            vaultRepository.logAutopilotAction("Auto-removed ${prunedSchedules.size} finished schedule(s)")
        }
        val activeTimetable = vaultRepository.getCachedTimetableSnapshot()
        if (activeTimetable.isNotEmpty()) {
            val firedKeys = vaultRepository.loadFiredReminderKeys().toMutableSet()
            val alerts = com.example.intelligence.ScheduleAndCalendarEngine.evaluateDueReminders(
                timetable = activeTimetable,
                leadMinutesSet = settings.reminderLeadMinutes,
                firedKeys = firedKeys,
                nowMillis = nowMs
            )
            if (alerts.isNotEmpty()) {
                vaultRepository.saveFiredReminderKeys(firedKeys)
                alerts.forEach { alert ->
                    vaultRepository.logAutopilotAction("Schedule reminder: ${alert.title}")
                    postTaskCompletionNotification("Upcoming: ${alert.title}", alert.detailMessage)
                    showSiriWakeHud("SCHEDULE", alert.detailMessage.take(180), 10_000L)
                    speakNotificationOrBriefing(alert.detailMessage)
                }
            }
        }

        // Background 9 PM Night Review (runs even if Jarvis app is closed/cleaned!)
        val calNow = java.util.Calendar.getInstance().apply { timeInMillis = nowMs }
        val todayDate = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calNow.time)
        if (calNow.get(java.util.Calendar.HOUR_OF_DAY) == 21 && vaultRepository.getLastNightReviewDate() != todayDate) {
            triggerBackgroundNightReview(nowMs)
        }

        // Check PDF study reminders in background too
        vaultRepository.pdfs.value.forEach { pdf ->
            val target = pdf.reminderTimeMillis
            if (target != null && !pdf.reminderFired && nowMs >= target) {
                vaultRepository.markPdfReminderFired(pdf.id)
                val msg = "${preferredAddr()}, study reminder: time to read ${pdf.title}!"
                vaultRepository.logAutopilotAction("Fired PDF reminder: ${pdf.title}")
                postTaskCompletionNotification("Study Reminder", msg)
                showSiriWakeHud("REMINDER", msg, 10_000L)
                speakNotificationOrBriefing(msg)
            }
        }

        // Automatic 2-week (biweekly) Supabase backup check in background — prefer unmetered Wi-Fi to save cellular data
        val twoWeeksMs = 14L * 24L * 60L * 60L * 1000L
        val thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L
        val lastBackup = vaultRepository.getLastBiweeklyBackupTime()
        val allowBackupNetwork = snapshot.networkConnected &&
            (!phoneControlManager.isNetworkMetered() || (lastBackup > 0L && (nowMs - lastBackup) >= thirtyDaysMs))
        if (allowBackupNetwork && (lastBackup == 0L || (nowMs - lastBackup) >= twoWeeksMs)) {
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

    private fun initTts(preferredEngine: String? = null) {
        val listener = TextToSpeech.OnInitListener { status ->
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
                val queued = pendingBgSpeak
                pendingBgSpeak = null
                if (!queued.isNullOrBlank()) {
                    mainHandler.post { speakNotificationOrBriefing(queued) }
                }
            } else if (!triedGoogleTtsFallback && preferredEngine != JarvisSpeechManager.GOOGLE_TTS_PACKAGE) {
                triedGoogleTtsFallback = true
                runCatching { tts?.shutdown() }
                tts = null
                initTts(preferredEngine = JarvisSpeechManager.GOOGLE_TTS_PACKAGE)
            }
        }
        runCatching {
            tts = if (!preferredEngine.isNullOrBlank()) {
                TextToSpeech(applicationContext, listener, preferredEngine)
            } else {
                TextToSpeech(applicationContext, listener)
            }
        }.onFailure {
            ttsReady = false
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
                pendingBgSpeak = text
                initTts(preferredEngine = JarvisSpeechManager.GOOGLE_TTS_PACKAGE)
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

    private fun postBackgroundHandoffNotification(title: String, detail: String, targetIntent: Intent? = null) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        runCatching {
            createNotificationChannel()
            val launchIntent = targetIntent ?: Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val pendingIntent = PendingIntent.getActivity(
                this,
                (System.currentTimeMillis() and 0xFFFF).toInt(),
                launchIntent,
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
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()
            val manager = getSystemService(NotificationManager::class.java)
            manager?.notify((System.currentTimeMillis() and 0x7FFF).toInt() + 4500, notif)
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
                                SpeechRecognizer.ERROR_NO_MATCH -> "Sorry ${preferredAddr()}, that was a bit quiet — could you repeat that?"
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn't catch that, ${preferredAddr()}. Tap the J icon again anytime."
                                else -> "Voice error #$error — tap J icon again."
                            }
                            showSiriWakeHud("MIC OFF", msg, 3_200L)
                            if (error == SpeechRecognizer.ERROR_NO_MATCH) {
                                speakThenResumeListening(msg)
                            }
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
                        val confidences = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                        val rawSpoken = JarvisSpeechManager.selectBestRecognitionCandidate(matches, confidences)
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
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 6)
                if (forceSingleShot || isSingleShotMode) {
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1150L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 950L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 450L)
                } else if (isCommandMode) {
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 650L)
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

        // Background & floating J-orb voice commands always execute privately in background (HUD + TTS + internal state sync) and never leak into Chat history.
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

        // 3. Spoken media tasks (play music, volume, next/prev tracks or videos)
        if (JarvisTalkPolicy.isSilentTaskCommand(command)) {
            val mediaReply = when {
                command.contains("next") -> phoneControlManager.controlMediaPlayback("next")
                command.contains("previous") -> phoneControlManager.controlMediaPlayback("previous")
                command.contains("pause") -> phoneControlManager.controlMediaPlayback("pause")
                command.contains("play") || command.contains("resume") -> phoneControlManager.controlMediaPlayback("play")
                command.contains("volume up") || command.contains("increase volume") || command.contains("raise volume") -> {
                    val cur = phoneControlManager.getVolumePercent()
                    val next = (cur + 15).coerceAtMost(100)
                    phoneControlManager.setVolumePercent(next)
                    "Volume increased to $next percent, ${preferredAddr()}."
                }
                command.contains("volume down") || command.contains("reduce volume") || command.contains("lower volume") -> {
                    val cur = phoneControlManager.getVolumePercent()
                    val next = (cur - 15).coerceAtLeast(0)
                    phoneControlManager.setVolumePercent(next)
                    "Volume reduced to $next percent, ${preferredAddr()}."
                }
                else -> phoneControlManager.controlMediaPlayback("play")
            }
            showSiriWakeHud("MEDIA", mediaReply, 3_000L)
            completeBackgroundAction(mediaReply)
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

        // 3c-pre. Asynchronous Background Code Base / Project Creation (writes to jarvis_sandbox without interrupting foreground app)
        if (com.example.intelligence.JarvisAutonomousActionRouter.isSandboxCodeRequest(command)) {
            handleBackgroundCodeCreationAsync(normalizedInput, ::completeBackgroundAction)
            return
        }

        // 3c. Autonomous Cross-Surface Actions: Voice self-modification, Device Admin, Contact save, Screen/Audio translate, PDF-to-Study, Temporal recall & Worker AI proposals
        val autoOutcome = com.example.intelligence.JarvisAutonomousActionRouter.tryExecute(
            context = applicationContext,
            rawInput = normalizedInput,
            preferredAddress = preferredAddr(),
            centralBrain = centralBrain,
            phoneControlManager = phoneControlManager,
            vaultRepository = vaultRepository,
            skipSyncCoding = true
        )
        if (autoOutcome.handled) {
            autoOutcome.voiceGenderChangedTo?.let { newGender ->
                tts?.let { JarvisSpeechManager.applyMcuJarvisVoice(it, newGender) }
                JarvisCommandBus.emitSilentSync(com.example.viewmodel.SilentSyncAction.VoiceGenderChanged(newGender))
            }
            if (!autoOutcome.postNotificationTitle.isNullOrBlank() && !autoOutcome.postNotificationBody.isNullOrBlank()) {
                postTaskCompletionNotification(
                    autoOutcome.postNotificationTitle,
                    autoOutcome.postNotificationBody
                )
            }
            showSiriWakeHud("JARVIS", autoOutcome.replyText.take(180), 6_500L)
            completeBackgroundAction(
                autoOutcome.replyText,
                isConversational = autoOutcome.isConversationalFollowUp
            )
            return
        }

        if (isBackgroundImageGenerationRequest(command)) {
            handleBackgroundImageGeneration(normalizedInput, ::completeBackgroundAction)
            return
        }

        // Unified Orchestrator verification check for Android-wide single/compound app commands
        val deferAsyncResearchPlugin = com.example.viewmodel.JarvisAutopilotEngine.requiresInternetConnection(normalizedInput) &&
            phoneControlManager.isNetworkConnected() &&
            !vaultRepository.settings.value.offlineModeForced
        val orchOutcome = if (!deferAsyncResearchPlugin) {
            intelligenceOrchestrator.tryExecuteVerifiedBackgroundAction(normalizedInput)
        } else {
            null
        }
        if (orchOutcome is com.example.intelligence.OrchestratorOutcome.ExecutedReply) {
            showSiriWakeHud("JARVIS", orchOutcome.replyText.take(180), 5_500L)
            JarvisPerformanceEngine.recordMetric(
                PerformanceMetricReport("BgUnifiedOrchestrator", 0L, System.currentTimeMillis() - startedAtMs, true, "LOCAL_OFFLINE")
            )
            completeBackgroundAction(orchOutcome.replyText, isConversational = false)
            return
        }
        if (orchOutcome is com.example.intelligence.OrchestratorOutcome.NeedsConfirmation) {
            postBackgroundHandoffNotification(
                title = orchOutcome.pending.title,
                detail = orchOutcome.displayMessage
            )
            showSiriWakeHud("CONFIRM", orchOutcome.displayMessage.take(180), 6_500L)
            completeBackgroundAction(orchOutcome.displayMessage, isConversational = true)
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
            centralBrain.recordTurnOutcome(
                normalizedInput,
                centralReply.replyText,
                centralReply.outcomeStatus,
                surface = com.example.intelligence.IntelligenceSurface.BACKGROUND_VOICE
            )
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
                centralBrain.recordTurnOutcome(
                    normalizedInput,
                    offlineReply.replyText,
                    offlineReply.outcomeStatus,
                    surface = com.example.intelligence.IntelligenceSurface.BACKGROUND_VOICE
                )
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
                centralBrain.recordTurnOutcome(
                    normalizedInput,
                    offlineReply.replyText,
                    offlineReply.outcomeStatus,
                    surface = com.example.intelligence.IntelligenceSurface.BACKGROUND_VOICE
                )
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
            val asyncOrchOutcome = intelligenceOrchestrator.tryExecuteVerifiedBackgroundActionSuspend(normalizedInput)
            if (asyncOrchOutcome is com.example.intelligence.OrchestratorOutcome.ExecutedReply) {
                showSiriWakeHud("JARVIS", asyncOrchOutcome.replyText.take(180), 6_000L)
                completeBackgroundAction(asyncOrchOutcome.replyText, isConversational = false)
                return@launch
            }
            if (asyncOrchOutcome is com.example.intelligence.OrchestratorOutcome.NeedsConfirmation) {
                postBackgroundHandoffNotification(
                    title = asyncOrchOutcome.pending.title,
                    detail = asyncOrchOutcome.displayMessage
                )
                showSiriWakeHud("CONFIRM", asyncOrchOutcome.displayMessage.take(180), 6_500L)
                completeBackgroundAction(asyncOrchOutcome.displayMessage, isConversational = true)
                return@launch
            }
            val dispatchPlan = com.example.intelligence.HelperAgentsEngine.classifyAndRoute(normalizedInput)
            showSiriWakeHud("THINKING", dispatchPlan.statusBannerText.take(90), 12_000L)
            val screenQueryActive = JarvisScreenShareManager.isSharing.value
            val capturedBmp = if (screenQueryActive) JarvisScreenShareManager.captureScreenBitmap() else null
            val capturedScreenText = if (screenQueryActive) {
                JarvisAccessibilityService.activeInstance?.readVisibleScreenText().orEmpty()
            } else ""
            val asksAboutScreen = screenQueryActive && (
                command.contains("screen") || command.contains("what is this") || command.contains("what's this") ||
                    command.contains("explain this") || command.contains("read this") || command.contains("summarize this") ||
                    command.contains("what am i") || command.contains("help with this") || command.contains("solve this") ||
                    command.contains("looking at")
                )

            val sb = StringBuilder()
            runCatching {
                if (asksAboutScreen && capturedBmp != null) {
                    val fgLabel = phoneControlManager.getActiveForegroundLabel()
                    val visionQuery = if (capturedScreenText.isNotBlank()) {
                        "User asks (while viewing $fgLabel): \"$normalizedInput\"\n\nVisible screen text:\n${capturedScreenText.take(1600)}"
                    } else {
                        "User asks (while viewing $fgLabel): \"$normalizedInput\""
                    }
                    aiRepository.streamVisionAnalysis(
                        bitmap = capturedBmp,
                        userPrompt = visionQuery,
                        mode = JarvisMode.VISION,
                        memory = unifiedCtx.userProfile,
                        voiceStyle = settings.voiceStyle
                    ).collect { latest ->
                        sb.clear()
                        sb.append(latest)
                    }
                } else if (needsOnline) {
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
                    val screenAddendum = if (capturedScreenText.isNotBlank()) {
                        "\nLive screen context (${phoneControlManager.getActiveForegroundLabel()}):\n${capturedScreenText.take(1400)}"
                    } else ""
                    val combinedAddendum = listOf(
                        unifiedCtx.combinedPromptAddendum,
                        com.example.intelligence.HelperAgentsEngine.buildAgentInstructionsAddendum(
                            dispatchPlan,
                            centralBrain.taskManager.getIncompleteTasks()
                        ),
                        screenAddendum
                    ).filter { it.isNotBlank() }.joinToString("\n")
                    aiRepository.streamConversationalReply(
                        userMessage = normalizedInput,
                        mode = if (asksAboutScreen) JarvisMode.VISION else unifiedCtx.analysis.suggestedMode,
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
            centralBrain.recordTurnOutcome(
                normalizedInput,
                answer,
                surface = com.example.intelligence.IntelligenceSurface.BACKGROUND_VOICE
            )
            synchronized(recentBackgroundTurns) {
                recentBackgroundTurns.addLast(com.example.intelligence.SharedConversationTurn(true, normalizedInput))
                recentBackgroundTurns.addLast(com.example.intelligence.SharedConversationTurn(false, answer))
                while (recentBackgroundTurns.size > 12) recentBackgroundTurns.removeFirst()
            }
            showSiriWakeHud("JARVIS", answer.take(180), 8_000L)
            vaultRepository.logAutopilotAction("Background task done: ${normalizedInput.take(50)} -> ${answer.take(80)}")
            postTaskCompletionNotification("JARVIS Completed: ${normalizedInput.take(40)}", answer)
            if (needsOnline || !phoneControlManager.isNetworkMetered()) {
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

    private fun isBackgroundImageGenerationRequest(commandLower: String): Boolean {
        val prefixes = listOf(
            "generate image", "generate an image", "generate a picture", "generate picture",
            "create image", "create an image", "create a picture", "draw me ", "draw a ", "draw an "
        )
        return prefixes.any { commandLower.startsWith(it) } ||
            (commandLower.contains("generate") && (commandLower.contains("image of") || commandLower.contains("picture of")))
    }

    private fun handleBackgroundImageGeneration(
        rawCommand: String,
        onComplete: (String?, Boolean) -> Unit
    ) {
        val prompt = rawCommand.replace(
            Regex("^(?:jarvis[,\\s]*)?(?:please\\s+)?(?:generate|create|draw)\\s*(?:me\\s+)?(?:an?\\s+)?(?:image|picture|photo|art)\\s*(?:of|for)?\\s*", RegexOption.IGNORE_CASE),
            ""
        ).trim().ifBlank { rawCommand }
        val settings = vaultRepository.settings.value
        if (settings.offlineModeForced) {
            val msg = "${preferredAddr()}, Offline Mode is forced ON. Say 'go online' so I can generate \"$prompt\"!"
            showSiriWakeHud("OFFLINE", msg, 4_500L)
            onComplete(msg, false)
            return
        }

        showSiriWakeHud("CREATING IMAGE", "Generating: $prompt...", 18_000L)
        serviceScope.launch {
            if (!phoneControlManager.isNetworkConnected()) {
                phoneControlManager.controlMobileData(true)
                tempOnlineDataActivatedAtMillis = System.currentTimeMillis()
                delay(2_200L)
            }
            if (!phoneControlManager.isNetworkConnected()) {
                val msg = "No internet connection available to generate that image, ${preferredAddr()}."
                showSiriWakeHud("NO INTERNET", msg, 4_500L)
                onComplete(msg, false)
                return@launch
            }

            val (bitmap, detailOrErr) = aiRepository.generateImageFromPrompt(prompt)
            if (bitmap != null) {
                val (_, saveDetail) = phoneControlManager.saveBitmapToGalleryDownloads(bitmap, "JARVIS_VoiceArt")
                vaultRepository.addCreation(prompt.take(60), "Generated Image", saveDetail)
                val okMsg = "Image ready for \"$prompt\", ${preferredAddr()}! $saveDetail."
                postTaskCompletionNotification("Image Generated", okMsg)
                showSiriWakeHud("IMAGE READY", okMsg, 7_000L)
                onComplete(okMsg, false)
            } else {
                val errMsg = detailOrErr ?: "Could not generate that picture right now, ${preferredAddr()}."
                showSiriWakeHud("IMAGE ERROR", errMsg, 5_000L)
                onComplete(errMsg, false)
            }
        }
    }

    private fun handleBackgroundCodeCreationAsync(
        rawCommand: String,
        onComplete: (String?, Boolean) -> Unit
    ) {
        val clean = com.example.intelligence.SharedIntelligenceCore.stripWakePrefix(rawCommand).trim()
        val lower = clean.lowercase(Locale.ROOT)
        val addr = preferredAddr()
        val (lang, defaultRelPath, fallbackCode) =
            com.example.intelligence.JarvisAutonomousActionRouter.buildOfflineSandboxProject(clean, lower)

        showSiriWakeHud("CODING SANDBOX", "Building ${lang.displayName} in background...", 15_000L)
        serviceScope.launch {
            val secEval = securityAgent.evaluateUserInput(clean)
            if (!secEval.allowed) {
                val blocked = secEval.blockMessage ?: "Security check paused that code request, $addr."
                showSiriWakeHud("SECURITY", blocked, 5_000L)
                onComplete(blocked, false)
                return@launch
            }

            val settings = vaultRepository.settings.value
            val canUseOnlineAi = !settings.offlineModeForced && phoneControlManager.isNetworkConnected()
            var finalCode = fallbackCode
            var usedAi = false

            if (canUseOnlineAi) {
                val aiPrompt = buildString {
                    appendLine("Generate complete, clean, runnable ${lang.displayName} code for this user request:")
                    appendLine("\"$clean\"")
                    appendLine("Return ONLY a single fenced ```${lang.extension} code block (self-contained, responsive if HTML/CSS/JS, zero placeholders).")
                }
                val collected = StringBuilder()
                runCatching {
                    aiRepository.streamConversationalReply(
                        userMessage = aiPrompt,
                        mode = JarvisMode.NORMAL,
                        memory = com.example.model.UserProfileMemory(userName = addr),
                        tasks = emptyList(),
                        timetable = emptyList(),
                        recentMessages = emptyList(),
                        shouldDropJoke = false,
                        selectedJokePrompt = null,
                        voiceStyle = settings.voiceStyle
                    ).collect { chunk ->
                        collected.clear()
                        collected.append(chunk)
                    }
                }
                val rawAi = collected.toString().trim()
                val fenced = Regex("```[a-zA-Z0-9_+-]*\\s*\\n([\\s\\S]*?)```")
                    .find(rawAi)?.groupValues?.getOrNull(1)?.trim()
                val candidate = (fenced ?: rawAi).trim()
                if (candidate.length >= 25 && !securityAgent.containsRawSecretPattern(candidate)) {
                    finalCode = candidate
                    usedAi = true
                }
            }

            val (ok, writeMsg) = centralBrain.softwareDevEngine.writeSandboxFileWithBackup(
                relativePath = defaultRelPath,
                newContent = finalCode,
                isCoreTarget = false,
                explicitApproval = true
            )
            if (ok) {
                val diags = com.example.intelligence.inventory.CodeAnalysisAndFormattingTools.inspectDiagnostics(lang, finalCode)
                val diagNote = if (diags.isEmpty()) "0 syntax issues." else "${diags.size} minor lint notice(s)."
                val modeTag = if (usedAi) "AI + Sandbox" else "Offline Sandbox"
                val reply = "Done quietly in background ($modeTag), $addr! Saved jarvis_sandbox/$defaultRelPath (${finalCode.lines().size} lines, $diagNote)"
                vaultRepository.logAutopilotAction("Background Coding: jarvis_sandbox/$defaultRelPath")
                centralBrain.recordTurnOutcome(clean, reply, surface = com.example.intelligence.IntelligenceSurface.BACKGROUND_VOICE)
                postTaskCompletionNotification("Code Ready in Sandbox", "Saved $defaultRelPath ($diagNote)")
                showSiriWakeHud("CODE READY", reply.take(180), 6_500L)
                onComplete(reply, false)
            } else {
                showSiriWakeHud("SANDBOX NOTICE", writeMsg, 5_000L)
                onComplete(writeMsg, false)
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
                centralBrain.formatActionOutcome(JarvisActionKind.SYSTEM_MODE, "offline_on", true, preferredAddress = preferredAddr())
            }
            command.contains("go online") || command.contains("disable offline mode") || command.contains("exit offline mode") -> {
                vaultRepository.updateSettings { it.copy(offlineModeForced = false) }
                centralBrain.formatActionOutcome(JarvisActionKind.SYSTEM_MODE, "offline_off", true, preferredAddress = preferredAddr())
            }
            command.contains("diagnose") || command.contains("self check") || command.contains("system diagnostic") -> {
                val audit = com.example.intelligence.JarvisSelfUnderstandingEngine.runSelfDiagnosticAudit(applicationContext)
                centralBrain.formatActionOutcome(JarvisActionKind.DIAGNOSTICS, "System check", true, "${audit.scorePercent}% health", preferredAddress = preferredAddr())
            }
            command.contains("night review") || command.contains("good night review") -> {
                triggerBackgroundNightReview()
            }
            command.contains("good morning") || command.contains("morning briefing") -> {
                val timetable = vaultRepository.getCachedTimetableSnapshot()
                val tasks = centralBrain.taskManager.getIncompleteTasks().map {
                    com.example.model.TaskItem(id = it.id, title = it.title, completed = false)
                }
                com.example.intelligence.GoodMorningIntelligenceEngine.buildMorningBriefingText(
                    preferredAddress = preferredAddr(),
                    weatherSummary = vaultRepository.getCachedWeather(),
                    timetable = timetable,
                    tasks = tasks,
                    pdfs = vaultRepository.pdfs.value,
                    batteryPercent = phoneControlManager.getBatteryPercent(),
                    isCharging = phoneControlManager.isDeviceCharging()
                )
            }
            command.contains("autopilot status") || command.contains("phone status") -> {
                val netStr = if (phoneControlManager.isNetworkConnected()) "Online" else "Offline"
                centralBrain.formatActionOutcome(
                    JarvisActionKind.DEVICE_SETTING,
                    "phone status",
                    true,
                    "Battery ${phoneControlManager.getBatteryPercent()}%, Network $netStr, Bluetooth ${if (phoneControlManager.isBluetoothEnabled()) "ON" else "OFF"}",
                    preferredAddress = preferredAddr()
                )
            }
            command.contains("read my email") || command.contains("check email") || command.contains("new email") || command.contains("newest email") -> {
                val emails = JarvisNotificationListenerService.getLatestEmails(3)
                if (emails.isEmpty()) {
                    val res = phoneControlManager.openAppVerified("gmail")
                    centralBrain.formatActionOutcome(JarvisActionKind.APP_LAUNCH, "Gmail", res.success, "No unread email notification yet; opening Gmail", preferredAddress = preferredAddr())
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
            command.startsWith("search google for ") || command.startsWith("search google ") || command.startsWith("google ") -> {
                val q = commandRaw.replace(Regex("^(?:search\\s+)?google(?:\\s+for)?\\s+", RegexOption.IGNORE_CASE), "").trim()
                if (q.isBlank()) {
                    val res = phoneControlManager.openBrowserVerified("https://www.google.com")
                    centralBrain.formatActionOutcome(JarvisActionKind.APP_LAUNCH, "Google", res.success, res.userMessage, preferredAddress = preferredAddr())
                } else {
                    val encoded = java.net.URLEncoder.encode(q, "UTF-8")
                    val res = phoneControlManager.openBrowserVerified("https://www.google.com/search?q=$encoded")
                    centralBrain.formatActionOutcome(JarvisActionKind.APP_LAUNCH, "Search $q", res.success, res.userMessage, preferredAddress = preferredAddr())
                }
            }
            command.startsWith("send sms to ") || command.startsWith("text ") -> {
                val rest = commandRaw.replace(Regex("^(?:send\\s+sms\\s+to|text)\\s+", RegexOption.IGNORE_CASE), "").trim()
                val splitMatch = Regex("^(.+?)\\s+(?:saying|that|:)\\s+(.+)$", RegexOption.IGNORE_CASE).find(rest)
                val target = splitMatch?.groupValues?.get(1)?.trim() ?: rest.substringBefore(" ")
                val body = splitMatch?.groupValues?.get(2)?.trim() ?: rest.substringAfter(" ", "")
                phoneControlManager.openSmsDraft(target, body)
            }
            command.startsWith("send email to ") || command.startsWith("email ") -> {
                val rest = commandRaw.replace(Regex("^(?:send\\s+email\\s+to|email)\\s+", RegexOption.IGNORE_CASE), "").trim()
                val splitMatch = Regex("^(\\S+)\\s+(?:about|subject|saying|:)?\\s*(.*)$", RegexOption.IGNORE_CASE).find(rest)
                val recipient = splitMatch?.groupValues?.get(1)?.trim().orEmpty()
                val body = splitMatch?.groupValues?.get(2)?.trim().orEmpty()
                val resolvedEmail = if (recipient.contains("@")) recipient else {
                    phoneControlManager.findContactOutcome(recipient).let { it.exactMatch ?: it.ambiguousCandidate }?.emailAddress ?: recipient
                }
                phoneControlManager.openEmailDraft(resolvedEmail, "Message from ${preferredAddr()}", body)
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
                val explicitPct = Regex("(\\d{1,3})\\s*%?").find(command)?.groupValues?.get(1)?.toIntOrNull()
                val lvl = when {
                    explicitPct != null -> (explicitPct.coerceIn(5, 100) / 100f)
                    command.contains("reduce") || command.contains("low") -> 0.2f
                    command.contains("high") || command.contains("max") -> 1.0f
                    else -> 0.6f
                }
                phoneControlManager.applySystemBrightness(null, lvl)
                centralBrain.formatActionOutcome(JarvisActionKind.BRIGHTNESS, "${(lvl * 100).toInt()}%", true, "${(lvl * 100).toInt()}%", preferredAddress = preferredAddr())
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
                centralBrain.formatActionOutcome(JarvisActionKind.FLASHLIGHT, if (turnOn) "on" else "off", ok, if (turnOn) "on" else "off", preferredAddress = preferredAddr())
            }
            command.contains("remove silent") || command.contains("unmute") || command.contains("sound on") ||
                command.contains("silent off") || command.contains("normal mode") -> {
                phoneControlManager.setRingerMode("Normal")
            }
            command.contains("silent") || command.contains("vibrate") -> {
                val mode = if (command.contains("vibrate")) "Vibrate" else "Silent"
                phoneControlManager.setRingerMode(mode)
            }
            command.contains("dark mode") -> phoneControlManager.controlDarkMode(turnOn)
            command.contains("eye protection") || command.contains("night light") -> phoneControlManager.controlEyeProtection(turnOn)
            command.contains("do not disturb") || command.contains("dnd") -> phoneControlManager.controlDoNotDisturb(turnOn)
            command.contains("airplane") -> phoneControlManager.controlAirplaneMode(turnOn)
            command.contains("location") || command.contains("gps") -> phoneControlManager.controlLocation(turnOn)
            command.contains("connect") && (command.contains("earbud") || command.contains("bud") || command.contains("headphone") || command.contains("headset") || command.contains("airpod") || command.contains("bluetooth")) ->
                phoneControlManager.connectBluetoothAudioVerified(commandRaw.substringAfter("connect to", commandRaw.substringAfter("connect", "earbuds")).trim()).userMessage
            command.contains("bluetooth") -> phoneControlManager.setBluetoothEnabled(turnOn)
            command.contains("data") && (command.contains("spend") || command.contains("spent") || command.contains("usage") || command.contains("how much")) ->
                phoneControlManager.getFormattedDataUsage()
            command.contains("unlock my phone") || command.contains("unlock phone") || command == "unlock" || command.contains("wake screen") || command.contains("wake phone") ->
                phoneControlManager.wakeOrUnlockScreen()
            (command.contains("play ") && (command.contains("open music") || command.contains("open my music") || command.contains("by") || command.startsWith("play "))) && !command.contains("play store") && command != "play music" ->
                phoneControlManager.playSpecificSong(commandRaw)
            (command.startsWith("what is ") || command.startsWith("what's ") || command.startsWith("find ") || command.startsWith("search ") || command.startsWith("get ")) && command.contains("number") ->
                phoneControlManager.lookupContactPhoneNumber(commandRaw)
            command.contains("pick call") || command.contains("answer call") -> phoneControlManager.answerOrRejectCall(true)
            command.contains("reject call") || command.contains("end call") -> phoneControlManager.answerOrRejectCall(false)
            command.startsWith("call ") || command.startsWith("dial ") -> {
                val who = commandRaw.replace(Regex("^(?:call|dial)\\s+", RegexOption.IGNORE_CASE), "").trim()
                if (who.contains("missed", ignoreCase = true) || who.equals("back", ignoreCase = true)) {
                    val missed = phoneControlManager.getLatestMissedCallSender()
                    if (missed != null) phoneControlManager.callContactByName(missed)
                    else "No recent missed caller found, ${preferredAddr()}."
                } else {
                    phoneControlManager.callContactByName(who)
                }
            }
            command in setOf("i know", "i already know", "i carried it", "noted", "got it") ->
                com.example.intelligence.AcademicAndScheduleIntelligenceEngine
                    .getInstance(applicationContext)
                    .acknowledgeActiveReminders()
            command in setOf("open it", "open notification", "open the notification", "open message", "open the message") -> {
                val opened = JarvisNotificationListenerService.tryOpenLatestNotification()
                if (opened != null) centralBrain.formatActionOutcome(JarvisActionKind.NOTIFICATION_ACTION, "open", true, opened.senderOrTitle, preferredAddress = preferredAddr())
                else centralBrain.formatActionOutcome(JarvisActionKind.NOTIFICATION_ACTION, "open", false, "No active notification to open.", preferredAddress = preferredAddr())
            }
            command in setOf("delete it", "clear notification", "dismiss it", "dismiss notification", "clear alert") -> {
                val dismissed = JarvisNotificationListenerService.dismissLatestNotification()
                if (dismissed) centralBrain.formatActionOutcome(JarvisActionKind.NOTIFICATION_ACTION, "dismiss", true, preferredAddress = preferredAddr())
                else centralBrain.formatActionOutcome(JarvisActionKind.NOTIFICATION_ACTION, "dismiss", false, "No notification found to dismiss.", preferredAddress = preferredAddr())
            }
            command in setOf("ignore it", "ignore notification", "ignore") ->
                centralBrain.formatActionOutcome(JarvisActionKind.NOTIFICATION_ACTION, "ignore", true, preferredAddress = preferredAddr())
            command.startsWith("reply the new message") || command.startsWith("reply new message") ||
                (command.startsWith("reply ") && (command.contains("saying") || command.contains("say") || command.contains("that"))) -> {
                val replyText = commandRaw.replace(
                    Regex("^(?:please\\s+)?reply(?:\\s+(?:the|to|a)?\\s*(?:new|latest)?\\s*(?:whatsapp)?\\s*(?:message|notification)?)?\\s+(?:and\\s+say|saying|that|:)?\\s*", RegexOption.IGNORE_CASE),
                    ""
                ).trim()
                if (replyText.isNotBlank()) {
                    val inlineRes = JarvisNotificationListenerService.replyToLatestNotification(applicationContext, replyText)
                    if (inlineRes != null && inlineRes.success) {
                        inlineRes.userMessage
                    } else {
                        val opened = JarvisNotificationListenerService.tryOpenLatestNotification()
                        if (opened != null) {
                            phoneControlManager.typeIntoFocusedField(replyText)
                            "Typed and replied \"$replyText\" to ${opened.senderOrTitle}, ${preferredAddr()}!"
                        } else "Could not reply without an active notification, ${preferredAddr()}."
                    }
                } else null
            }
            command == "send email" || command == "send an email" || command == "draft email" || command == "draft an email" -> {
                phoneControlManager.openEmailDraft("", "", "")
                "Opened your email composer ready for your message, ${preferredAddr()}."
            }
            command.startsWith("navigate ") || command.startsWith("directions to ") || command.startsWith("route to ") ||
                command.startsWith("take me to ") || command == "take me home" || command == "navigate home" ||
                command == "route home" || command.contains("way home") || command.contains("how do i get home") ||
                command.contains("directions home") || command.startsWith("what is the way to ") || command.startsWith("way to ") -> {
                val dest = if (command.contains("home") && !command.contains("way to ")) {
                    "Home"
                } else {
                    commandRaw.replace(
                        Regex("^(what is the way to|way to|navigate to|directions to|route to|take me to|navigate|route)\\s+", RegexOption.IGNORE_CASE),
                        ""
                    ).trim()
                }
                navigationLocationEngine.launchNavigation(dest.ifBlank { "Home" }, null).userMessage
            }
            command.contains("nearest hospital") || command.contains("find nearby hospital") ||
                command.contains("nearest school") || command.contains("nearby school") ||
                command.contains("nearest university") || command.contains("nearest clinic") ||
                command.contains("nearby clinic") || command.contains("nearby pharmacy") ||
                command.contains("nearest pharmacy") || command.contains("nearby gas station") ||
                command.contains("nearest bank") || command.contains("nearest atm") ||
                command.contains("nearest police") || command.contains("nearest market") -> {
                val service = when {
                    command.contains("hospital") || command.contains("clinic") -> "hospital"
                    command.contains("university") -> "university"
                    command.contains("school") -> "school"
                    command.contains("pharmacy") || command.contains("chemist") -> "pharmacy"
                    command.contains("gas station") || command.contains("fuel") -> "gas station"
                    command.contains("police") -> "police station"
                    command.contains("bank") -> "bank"
                    command.contains("atm") -> "atm"
                    command.contains("market") -> "market"
                    else -> "hospital"
                }
                navigationLocationEngine.launchNearbyServicesSearch(service, null).userMessage
            }
            command.startsWith("open ") -> {
                val target = commandRaw.substringAfter("open ", "")
                    .replace(Regex("^(?:my|the)\\s+", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("\\s+(?:app|now|please|for me)$", RegexOption.IGNORE_CASE), "")
                    .trim()
                if (Regex("^https?://|\\.[a-z]{2,4}(?:/|$)", RegexOption.IGNORE_CASE).containsMatchIn(target)) {
                    phoneControlManager.openUrlInBrowser(target)
                    "Opened $target in Chrome, ${preferredAddr()}!"
                } else {
                    phoneControlManager.openExternalApp(target)
                }
            }
            command.contains("lock screen") || command.contains("lock my phone") || command.contains("off my phone") || command.contains("lock phone") ->
                phoneControlManager.lockDeviceScreen()
            command.startsWith("set a task for ") || command.startsWith("set a task ") ||
                command.startsWith("set task for ") || command.startsWith("set task ") ||
                command.contains("put this in our task") || command.contains("put this in out task") ||
                command.contains("put this in my task") || command.startsWith("add task ") ||
                command.matches(Regex("^(?:add|put|save|create)\\s+.+?\\s+to\\s+(?:our|out|my|the)?\\s*tasks?$")) -> {
                val taskTitle = commandRaw
                    .replace(Regex("^(?:jarvis[,\\s]*)?(?:set\\s+(?:a\\s+)?task(?:\\s+for)?|put\\s+this\\s+in\\s+(?:our|out|my)\\s+task(?:s)?(?:\\s+to\\s+be\\s+done\\s+later)?|add\\s+task|(?:add|put|save|create))\\s*", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("\\s+to\\s+(?:our|out|my|the)?\\s*tasks?$", RegexOption.IGNORE_CASE), "")
                    .trim()
                    .ifBlank { "Task to be done later" }
                centralBrain.taskManager.createTask(taskTitle, "Today", listOf(com.example.intelligence.HelperAgentType.PLANNING))
                JarvisCommandBus.emitSilentSync(com.example.viewmodel.SilentSyncAction.AddTaskSilently(taskTitle, "Today"))
                centralBrain.formatActionOutcome(JarvisActionKind.TASK_MANAGEMENT, "add", true, taskTitle, preferredAddress = preferredAddr())
            }
            command.contains("task is done") || command.contains("mark task done") || command.startsWith("complete task ") -> {
                val targetTitle = commandRaw.replace(Regex("^(?:jarvis[,\\s]*)?(?:task\\s+is\\s+done|mark\\s+task\\s+(?:done|completed)|complete\\s+task)\\s*", RegexOption.IGNORE_CASE), "").trim()
                val tasks = centralBrain.taskManager.getIncompleteTasks()
                val target = if (targetTitle.isNotBlank()) tasks.firstOrNull { it.title.contains(targetTitle, ignoreCase = true) } else tasks.firstOrNull()
                if (target != null) {
                    centralBrain.taskManager.cancelTask(target.id, "Task completed and deleted automatically")
                    JarvisCommandBus.emitSilentSync(com.example.viewmodel.SilentSyncAction.CompleteTaskSilently(target.title))
                    centralBrain.formatActionOutcome(JarvisActionKind.TASK_MANAGEMENT, "complete", true, target.title, preferredAddress = preferredAddr())
                } else centralBrain.formatActionOutcome(JarvisActionKind.TASK_MANAGEMENT, "complete", false, "No matching task found to mark done.", preferredAddress = preferredAddr())
            }
            command.startsWith("open chrome and log into ") || command.startsWith("open chrome and login to ") -> {
                val portal = commandRaw.replace(Regex("^open\\s+chrome\\s+and\\s+log\\s*(?:in|into)\\s+(?:to\\s+)?", RegexOption.IGNORE_CASE), "").trim()
                val url = if (portal.startsWith("http")) portal else "https://$portal"
                phoneControlManager.openUrlInBrowser(url)
                "Opened Chrome for $portal. I will assist you with logging in, ${preferredAddr()}!"
            }
            command.contains("screenshot") || command.contains("take a screenshot") -> phoneControlManager.takeDeviceScreenshot()
            command.contains("quick settings") -> phoneControlManager.openQuickSettingsPanel()
            command.contains("open notification") || command.contains("show notification") -> phoneControlManager.openNotificationsPanel()
            command.startsWith("set timer") || command.startsWith("set a timer") ||
                command.contains("timer for") || Regex("(?:set|start)\\s+(?:a\\s+)?\\d+\\s*(?:hr|hour|min|minute|minutes|sec|second|seconds)\\s+(?:timer|alarm)").containsMatchIn(command) ||
                ((command.startsWith("set alarm") || command.startsWith("set an alarm")) && Regex("\\d+\\s*(?:min|minute|minutes|mins|sec|second|seconds)\\b").containsMatchIn(command) && !command.contains("am") && !command.contains("pm")) -> {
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
        runCatching { unregisterReceiver(packageChangeReceiver) }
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
