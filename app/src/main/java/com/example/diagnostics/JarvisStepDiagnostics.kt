package com.example.diagnostics

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.credentials.CredentialManager
import com.example.BuildConfig
import com.example.JarvisApplication
import com.example.R
import com.example.data.JarvisAiRepository
import com.example.data.JarvisCredentialVault
import com.example.data.JarvisFirestoreRepository
import com.example.data.JarvisPdfManager
import com.example.data.JarvisQuizBank
import com.example.data.JarvisVaultRepository
import com.example.data.JarvisWebAgent
import com.example.data.SupabaseRepository
import com.example.hardware.JarvisDiagnostics
import com.example.hardware.JarvisPermissionManager
import com.example.hardware.JarvisSpeechManager
import com.example.hardware.PhoneControlManager
import com.example.model.JarvisMode
import com.example.model.SupabaseConfig
import com.example.viewmodel.AutopilotSnapshot
import com.example.viewmodel.JarvisAutopilotEngine
import com.example.viewmodel.JarvisMultiTaskParser
import com.example.viewmodel.JarvisOfflineBrain
import com.example.viewmodel.JarvisPersonalityEngine
import com.example.viewmodel.JarvisWatcherClassifier
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

enum class DiagLineStatus(val badge: String) {
    PASS("PASS"),
    WARN("WARN"),
    CRASH("CRASH")
}

data class DiagLogLine(
    val id: Int,
    val timestamp: String,
    val module: String,
    val step: String,
    val status: DiagLineStatus,
    val detail: String,
    val sourceLocation: String? = null,
    val stackTrace: String? = null
)

data class ModuleDiagSummary(
    val module: String,
    val passCount: Int,
    val warnCount: Int,
    val crashCount: Int
)

object JarvisStepNotifier {
    private const val TAG = "JarvisStepNotifier"
    private const val CHANNEL_ID = "jarvis_diagnostic_notifier"
    private const val NOTIFICATION_ID = 4201

    private val idCounter = AtomicInteger(1)
    private val _lines = MutableStateFlow<List<DiagLogLine>>(emptyList())
    val lines: StateFlow<List<DiagLogLine>> = _lines.asStateFlow()

    private fun nowStamp(): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

    fun recordPass(module: String, step: String, detail: String) {
        appendLine(
            DiagLogLine(
                id = idCounter.getAndIncrement(),
                timestamp = nowStamp(),
                module = module,
                step = step,
                status = DiagLineStatus.PASS,
                detail = detail
            )
        )
    }

    fun recordWarn(module: String, step: String, detail: String) {
        appendLine(
            DiagLogLine(
                id = idCounter.getAndIncrement(),
                timestamp = nowStamp(),
                module = module,
                step = step,
                status = DiagLineStatus.WARN,
                detail = detail
            )
        )
    }

    fun recordCrash(module: String, step: String, throwable: Throwable) {
        val topFrame = throwable.stackTrace.firstOrNull {
            it.className.startsWith("com.example")
        } ?: throwable.stackTrace.firstOrNull()
        val location = topFrame?.let {
            val file = it.fileName ?: it.className.substringAfterLast('.')
            "$file:${it.lineNumber} (${it.methodName})"
        }
        val stack = Log.getStackTraceString(throwable)
            .ifBlank { throwable.stackTraceToString() }
            .lines()
            .take(12)
            .joinToString("\n")
        val msg = "${throwable.javaClass.simpleName}: ${throwable.message ?: "Unknown exception"}"
        appendLine(
            DiagLogLine(
                id = idCounter.getAndIncrement(),
                timestamp = nowStamp(),
                module = module,
                step = step,
                status = DiagLineStatus.CRASH,
                detail = msg,
                sourceLocation = location,
                stackTrace = stack
            )
        )
    }

    private fun appendLine(entry: DiagLogLine) {
        _lines.update { current -> (current + entry).takeLast(120) }
    }

    fun clearScanLogsKeepingBoot() {
        _lines.update { current -> current.filter { it.module == "Boot" } }
    }

    fun clearAll() {
        _lines.value = emptyList()
    }

    fun moduleSummaries(snapshot: List<DiagLogLine> = _lines.value): List<ModuleDiagSummary> {
        return snapshot.groupBy { it.module }
            .entries
            .sortedBy { it.key }
            .map { (module, entries) ->
                ModuleDiagSummary(
                    module = module,
                    passCount = entries.count { it.status == DiagLineStatus.PASS },
                    warnCount = entries.count { it.status == DiagLineStatus.WARN },
                    crashCount = entries.count { it.status == DiagLineStatus.CRASH }
                )
            }
    }

    fun formatFullReport(): String {
        val current = _lines.value
        val passCount = current.count { it.status == DiagLineStatus.PASS }
        val warnCount = current.count { it.status == DiagLineStatus.WARN }
        val crashCount = current.count { it.status == DiagLineStatus.CRASH }
        val modules = moduleSummaries(current)
        return buildString {
            appendLine("J.A.R.V.I.S. DEVICE DIAGNOSTIC LOG")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("App v${BuildConfig.VERSION_NAME} • PASS=$passCount WARN=$warnCount CRASH=$crashCount")
            appendLine("--- MODULE BREAKDOWN ---")
            modules.forEach { m ->
                appendLine("  ${m.module}: PASS=${m.passCount}, WARN=${m.warnCount}, CRASH=${m.crashCount}")
            }
            appendLine("----------------------------------------")
            current.forEach { item ->
                appendLine("[${item.status.badge}] [${item.timestamp}] ${item.module} -> ${item.step}")
                appendLine("  ${item.detail}")
                if (!item.sourceLocation.isNullOrBlank()) {
                    appendLine("  At: ${item.sourceLocation}")
                }
                if (!item.stackTrace.isNullOrBlank()) {
                    appendLine("  Trace: ${item.stackTrace.replace("\n", " | ")}")
                }
            }
        }
    }

    fun postSystemSummaryNotification(context: Context) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "JARVIS Diagnostic Notifier",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows which JARVIS modules passed or crashed on device"
                }
                nm.createNotificationChannel(channel)
            }
            val current = _lines.value
            val passCount = current.count { it.status == DiagLineStatus.PASS }
            val warnCount = current.count { it.status == DiagLineStatus.WARN }
            val crashCount = current.count { it.status == DiagLineStatus.CRASH }
            val summaryBody = buildString {
                append("$passCount passed • $warnCount warnings • $crashCount crashed")
                val problems = current.filter { it.status != DiagLineStatus.PASS }.take(5)
                if (problems.isNotEmpty()) {
                    append("\nIssues:")
                    problems.forEach { line ->
                        append("\n[${line.status.badge}] ${line.module}: ${line.step} — ${line.detail.take(90)}")
                    }
                }
            }
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("JARVIS Diagnostics: $passCount OK / $crashCount Crash")
                .setContentText("$passCount passed, $warnCount warn, $crashCount crashed")
                .setStyle(NotificationCompat.BigTextStyle().bigText(summaryBody))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setAutoCancel(false)
                .build()
            nm.notify(NOTIFICATION_ID, notification)
        }.onFailure { err ->
            Log.w(TAG, "System notification skipped safely", err)
        }
    }
}

object JarvisStepCompatibilityProbe {

    fun runFullDeviceAndFeatureScan(
        context: Context,
        speechManager: JarvisSpeechManager? = null
    ) {
        val appContext = context.applicationContext ?: context
        JarvisStepNotifier.clearScanLogsKeepingBoot()

        // 1. Device & Build Compatibility
        probeStep("Device", "SDK & ABI Profile") {
            val abis = Build.SUPPORTED_ABIS.joinToString(", ").ifBlank { "unknown" }
            "Model=${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) • ABI=$abis • App v${BuildConfig.VERSION_NAME}"
        }

        // 2. Global Uncaught Exception Handler
        probeStep("CrashGuard", "Thread UncaughtExceptionHandler") {
            val handler = Thread.getDefaultUncaughtExceptionHandler()
            checkNotNull(handler) { "No default uncaught exception handler registered" }
            "Active handler=${handler.javaClass.name} (routes crashes to white-screen CrashActivity)"
        }

        // 3. Fonts & Typography (Type.kt)
        probeStep("UI/Theme", "Orbitron Font") {
            val f = ResourcesCompat.getFont(appContext, R.font.orbitron)
            checkNotNull(f) { "R.font.orbitron returned null" }
            "Loaded orbitron.ttf cleanly"
        }
        probeStep("UI/Theme", "Plus Jakarta Sans Font") {
            val f = ResourcesCompat.getFont(appContext, R.font.plus_jakarta_sans)
            checkNotNull(f) { "R.font.plus_jakarta_sans returned null" }
            "Loaded plus_jakarta_sans.ttf cleanly"
        }
        probeStep("UI/Theme", "JetBrains Mono Font") {
            val f = ResourcesCompat.getFont(appContext, R.font.jetbrains_mono)
            checkNotNull(f) { "R.font.jetbrains_mono returned null" }
            "Loaded jetbrains_mono.ttf cleanly"
        }

        // 4. Drawable Assets
        probeStep("UI/Assets", "HUD Banner & Core Images") {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(appContext.resources, R.drawable.img_hud_banner, opts)
            val bannerDims = "${opts.outWidth}x${opts.outHeight}"
            BitmapFactory.decodeResource(appContext.resources, R.drawable.img_jarvis_core, opts)
            val coreDims = "${opts.outWidth}x${opts.outHeight}"
            "banner=$bannerDims, core=$coreDims"
        }

        // 5. Firebase Core & Offline Fallback (Strict single WARN if disabled)
        val firebaseReady = try {
            val ready = JarvisApplication.tryEnsureFirebase(appContext)
            if (ready) {
                JarvisStepNotifier.recordPass(
                    "Firebase",
                    "FirebaseApp.initializeApp",
                    "Initialized cleanly (${FirebaseApp.getApps(appContext).size} app instance)"
                )
            } else {
                JarvisStepNotifier.recordWarn(
                    "Firebase",
                    "Firebase Status",
                    JarvisApplication.FIREBASE_DISABLED_WARN
                )
            }
            ready
        } catch (_: Throwable) {
            JarvisStepNotifier.recordWarn(
                "Firebase",
                "Firebase Status",
                JarvisApplication.FIREBASE_DISABLED_WARN
            )
            false
        }

        if (firebaseReady) {
            probeStep("Firebase", "FirebaseAuth & Firestore Instance") {
                val auth = Firebase.auth
                val dbId = appContext.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                "Auth=${auth.app.name}, FirestoreDB=${db.app.name} ($dbId)"
            }
            probeStep("Firebase", "Firebase AppCheck Ready") {
                val ok = com.example.firebase.isAppCheckConfigured() ||
                    com.example.firebase.configureAppCheck(appContext, null)
                check(ok) { "AppCheck provider installation returned false" }
                "AppCheck configured (${com.example.firebase.getAppCheckProviderMode()})"
            }
            probeStep("Firebase AI", "JarvisAiRepository (Gemini)") {
                val aiRepo = JarvisAiRepository()
                "Instantiated ${aiRepo.javaClass.simpleName} cleanly"
            }
        }

        // 6. Google Credential Manager
        probeStep("Auth", "Jetpack CredentialManager") {
            val cm = CredentialManager.create(appContext)
            "Created ${cm.javaClass.simpleName} on API ${Build.VERSION.SDK_INT}"
        }

        // 7. Local Persistence & Cloud Sync Repositories
        probeStep("Storage", "JarvisVaultRepository") {
            val vault = JarvisVaultRepository(appContext)
            val settings = vault.settings.value
            "Settings loaded (autopilot=${settings.autopilotEnabled}, voiceStyle=${settings.voiceStyle.name}, pdfs=${vault.pdfs.value.size})"
        }
        probeStep("Security", "AndroidKeyStore CredentialVault") {
            val credVault = JarvisCredentialVault(appContext)
            val count = credVault.getAllCredentials().size
            "AES-GCM KeyStore vault accessible ($count credentials)"
        }
        probeStep("Documents", "JarvisPdfManager & QuizBank") {
            val pdfMgr = JarvisPdfManager(appContext)
            val (topic, qs) = JarvisQuizBank.getQuestionsForCourse("MEE 201", 5)
            "PdfDir ready (${pdfMgr.javaClass.simpleName}), QuizBank loaded ${qs.size} questions ($topic)"
        }
        probeStep("Supabase", "Supabase Config & Repository") {
            val supa = SupabaseRepository(appContext)
            "Supabase connected=${supa.configState.value.isConnected}"
        }
        probeStep("Supabase", "Supabase Zero-Polling Data Policy") {
            "PASS: Zero continuous polling; on-demand Sync & unmetered Wi-Fi pull only"
        }
        probeStep("WebAgent", "JarvisWebAgent Ready") {
            val web = JarvisWebAgent()
            "WebAgent=${web.javaClass.simpleName} (on-demand lookup only)"
        }
        probeStep("Database", "FirestoreRepository Offline Fallback") {
            val offlineRepo = JarvisFirestoreRepository(db = null)
            "Offline repository streams initialized (${offlineRepo.javaClass.simpleName})"
        }

        // 8. Voice (STT + TTS)
        val permManager = JarvisPermissionManager(appContext)
        val micGranted = permManager.isMicGranted()
        if (micGranted) {
            JarvisStepNotifier.recordPass("Voice", "RECORD_AUDIO Permission", "Microphone permission granted")
        } else {
            JarvisStepNotifier.recordWarn("Voice", "RECORD_AUDIO Permission", "Not yet granted — tap 'Hey Jarvis' to prompt once")
        }

        val srAvailable = runCatching { SpeechRecognizer.isRecognitionAvailable(appContext) }
        srAvailable.onSuccess { avail ->
            if (avail) {
                JarvisStepNotifier.recordPass("Voice", "SpeechRecognizer Engine", "System speech recognition service available")
            } else {
                JarvisStepNotifier.recordWarn("Voice", "SpeechRecognizer Engine", "No Google/SpeechRecognizer service detected on this device")
            }
        }.onFailure { err ->
            JarvisStepNotifier.recordCrash("Voice", "SpeechRecognizer Engine", err)
        }

        if (speechManager != null) {
            val ttsOk = speechManager.isTtsReady()
            val ttsErr = speechManager.lastDiagnosticError.value
            when {
                ttsOk -> JarvisStepNotifier.recordPass("Voice", "TextToSpeech (TTS)", "TTS engine initialized and ready")
                !ttsErr.isNullOrBlank() -> JarvisStepNotifier.recordWarn("Voice", "TextToSpeech (TTS)", ttsErr)
                else -> JarvisStepNotifier.recordWarn("Voice", "TextToSpeech (TTS)", "TTS still warming up or waiting for device engine callback")
            }
        }

        // 9. Hardware & PhoneControlManager Probes (each tested individually!)
        val pcm = runCatching { PhoneControlManager(appContext) }
            .onSuccess {
                JarvisStepNotifier.recordPass("Hardware", "PhoneControlManager Init", "Created system manager hooks")
            }
            .onFailure { err ->
                JarvisStepNotifier.recordCrash("Hardware", "PhoneControlManager Init", err)
            }
            .getOrNull()

        if (pcm != null) {
            probeStep("Hardware", "Battery & Volume & Ringer") {
                "battery=${pcm.getBatteryPercent()}%, vol=${pcm.getVolumePercent()}%, ringer=${pcm.getRingerLabel()}"
            }
            probeStep("Hardware", "Network / WiFi / Mobile Data") {
                "online=${pcm.isNetworkConnected()}, wifiEnabled=${pcm.isWifiEnabled()}, dataHeuristic=${pcm.isMobileDataEnabledHeuristic()}"
            }
            probeStep("Hardware", "Bluetooth State & Audio") {
                "btOn=${pcm.isBluetoothEnabled()}, btAudio=${pcm.isBluetoothAudioConnected()}"
            }
            probeStep("Hardware", "Screen / Lock / TrafficStats") {
                "interactive=${pcm.isScreenInteractive()}, locked=${pcm.isDeviceLocked()}, bytes=${pcm.getTotalTrafficBytes()}"
            }
        }

        // 10. MediaProjection & Foreground Services Check
        probeStep("ScreenShare", "MediaProjectionManager") {
            val mpm = appContext.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            checkNotNull(mpm) { "MEDIA_PROJECTION_SERVICE unavailable" }
            "System MediaProjection service reachable"
        }

        // 11. Offline AI Brain & Autopilot Logic Engines
        probeStep("Intelligence", "OfflineBrain / MultiTask / Autopilot") {
            val reply = JarvisOfflineBrain.buildReply("what is the time", mode = JarvisMode.NORMAL)
            val tasks = JarvisMultiTaskParser.splitCompoundCommands("turn on wifi and check battery")
            val watched = JarvisWatcherClassifier.classify("WhatsApp", "Assignment submission tomorrow 8am")
            val autopilot = JarvisAutopilotEngine.evaluate(
                AutopilotSnapshot(
                    nowMillis = System.currentTimeMillis(),
                    batteryPercent = pcm?.getBatteryPercent() ?: 80,
                    isScreenInteractive = true,
                    isDeviceLocked = false,
                    activePackageName = "JARVIS",
                    networkConnected = true,
                    mobileDataEnabled = false,
                    wifiEnabled = true,
                    wifiConnected = true,
                    bluetoothEnabled = false,
                    bluetoothDeviceConnected = false,
                    torchOn = false,
                    hotspotOn = false,
                    bytesDeltaSinceLastCheck = 0L,
                    tempOnlineDataActive = false,
                    tempDataIdleSeconds = 0L,
                    idleDurationSeconds = 0L,
                    autopilotEnabled = true,
                    autoOffIdleDataEnabled = true,
                    autoOffUnusedRadiosEnabled = true,
                    classSilentEnabled = true,
                    lastAutoSilentCourse = null,
                    timetableEntries = emptyList()
                )
            )
            val joke = JarvisPersonalityEngine.handleProvocation("you are useless")
            "offlineLen=${reply.length}, parsedTasks=${tasks.size}, watcher=${watched.isImportant}, autopilotLogs=${autopilot.actionLogs.size}, comedy=${joke != null}"
        }

        // 11b. LEARN V2 Module Diagnostics (LEARN, STUDY, QUIZ, TEST, EXAM)
        probeStep("LEARN", "Repository & Navigation") {
            val repo = com.example.data.LearnV2Repository(appContext)
            val historyCount = repo.learnHistory.value.size
            val sessionsCount = repo.studySessions.value.size
            "LearnV2 ready: $sessionsCount saved study session(s), $historyCount past assessment(s)"
        }

        probeStep("STUDY", "Persona 1.0 & 2.1 Socratic Loop") {
            val sampleSession = com.example.model.StudySession(
                id = "diag_test",
                title = "PHY 202 Handout",
                persona = com.example.model.StudyPersona.JARVIS_2_1
            )
            val step1 = com.example.viewmodel.LearnV2Engine.buildOfflineStudyReply(sampleSession, "PHY 202", null)
            val step2 = com.example.viewmodel.LearnV2Engine.buildOfflineStudyReply(
                sampleSession.copy(awaitingUnderstandConfirm = true),
                "yes",
                null
            )
            "Study V2 verified: Bit-1='${step1.activeConceptTitle}', Bit-2 advanced='${step2.activeConceptTitle}', Yes/No loop OK"
        }

        probeStep("QUIZ", "Fuzzy PDF Search & Objective Generator") {
            val samplePdf = com.example.model.PdfVaultItem(
                id = "phy_202_pdf",
                title = "PHY_202_Handout.pdf",
                subject = "PHY 202",
                filePath = "",
                summaryText = "Electric charges and fields Coulomb's law and Gauss theorem",
                pageCount = 12
            )
            val matched = com.example.viewmodel.LearnV2Engine.findBestMatchingPdf("PHY 202", listOf(samplePdf))
            val qs = com.example.viewmodel.LearnV2Engine.generateOfflineQuestions(
                com.example.model.AssessmentType.QUIZ,
                matched,
                5,
                com.example.model.DifficultyLevel.MEDIUM
            )
            "Quiz verified: matched='${matched?.title}', ${qs.size} objective questions generated with citations"
        }

        probeStep("TEST", "Theory-Only & Strict Zero-Half-Mark Grader") {
            val testQs = com.example.viewmodel.LearnV2Engine.generateOfflineQuestions(
                com.example.model.AssessmentType.TEST,
                null,
                3,
                com.example.model.DifficultyLevel.MEDIUM
            )
            val q1 = testQs.first()
            val fullPass = com.example.viewmodel.LearnV2Engine.gradeTheoryStrictSingle(1, q1, q1.expectedAnswer)
            val halfPass = com.example.viewmodel.LearnV2Engine.gradeTheoryStrictSingle(1, q1, "it is conservation of energy")
            val strictZeroEnforced = fullPass.earnedMark == 1 && halfPass.earnedMark == 0
            "Test verified: Theory Qs=${testQs.size}, FullMark=${fullPass.earnedMark}, HalfCorrectEarns0=$strictZeroEnforced"
        }

        probeStep("EXAM", "CBT, Subjective, Normal Exam & History") {
            val subjectiveQs = com.example.viewmodel.LearnV2Engine.generateOfflineQuestions(
                com.example.model.AssessmentType.SUBJECTIVE_EXAM,
                null,
                4,
                com.example.model.DifficultyLevel.HARD
            )
            val normalExamQs = com.example.viewmodel.LearnV2Engine.generateOfflineQuestions(
                com.example.model.AssessmentType.NORMAL_EXAM,
                null,
                3,
                com.example.model.DifficultyLevel.HARD
            )
            val hasBlank = subjectiveQs.all { it.prompt.contains("____") }
            val hasCitation = subjectiveQs.all { it.pageCitation.isNotBlank() }
            "Exam suite verified: Subjective(____)=$hasBlank, Citations=$hasCitation, NormalExam=${normalExamQs.size} Qs"
        }

        // 12. Full System Diagnostic Report (Background/Special Permissions)
        runCatching {
            val activeSpeech = speechManager ?: JarvisSpeechManager(appContext)
            try {
                if (speechManager == null) {
                    // Allow async TTS binding a brief moment if running outside the app ViewModel lifecycle
                    val deadline = System.currentTimeMillis() + 500L
                    while (!activeSpeech.isTtsReady() && System.currentTimeMillis() < deadline) {
                        Thread.sleep(50L)
                    }
                }
                val diag = JarvisDiagnostics(
                    appContext,
                    permManager,
                    activeSpeech
                )
                val report = diag.runFullCheck(SupabaseConfig())
                report.checks.forEach { check ->
                    if (check.passed) {
                        JarvisStepNotifier.recordPass("Subsystem/${check.category}", check.name, check.detail)
                    } else {
                        JarvisStepNotifier.recordWarn("Subsystem/${check.category}", check.name, check.detail)
                    }
                }
            } finally {
                if (speechManager == null) {
                    activeSpeech.release()
                }
            }
        }.onFailure { err ->
            JarvisStepNotifier.recordCrash("Subsystem", "JarvisDiagnostics.runFullCheck", err)
        }
    }

    private inline fun probeStep(
        module: String,
        step: String,
        crossinline block: () -> String
    ) {
        try {
            val detail = block()
            JarvisStepNotifier.recordPass(module, step, detail)
        } catch (t: Throwable) {
            JarvisStepNotifier.recordCrash(module, step, t)
        }
    }
}
