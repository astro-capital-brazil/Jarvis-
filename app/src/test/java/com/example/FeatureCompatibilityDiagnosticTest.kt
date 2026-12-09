package com.example

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisAiRepository
import com.example.data.JarvisCredentialVault
import com.example.data.JarvisFirestoreRepository
import com.example.data.JarvisPdfManager
import com.example.data.JarvisQuizBank
import com.example.data.JarvisVaultRepository
import com.example.diagnostics.DiagLineStatus
import com.example.diagnostics.JarvisStepCompatibilityProbe
import com.example.diagnostics.JarvisStepNotifier
import com.example.hardware.JarvisAccessibilityService
import com.example.hardware.JarvisBackgroundService
import com.example.hardware.JarvisBootReceiver
import com.example.hardware.JarvisCallScreeningService
import com.example.hardware.JarvisNotificationListenerService
import com.example.hardware.JarvisScreenShareService
import com.example.hardware.JarvisSpeechManager
import com.example.hardware.JarvisUnlockReceiver
import com.example.hardware.PhoneControlManager
import com.example.model.JarvisMode
import com.example.model.JarvisSettingsState
import com.example.model.QuizState
import com.example.model.SupabaseConfig
import com.example.model.VoiceStyle
import com.example.ui.AuthScreen
import com.example.ui.JarvisScreen
import com.example.ui.LearnTab
import com.example.ui.LiveDiagnosticNotifierBanner
import com.example.ui.MemoryScreen
import com.example.ui.theme.JarvisTheme
import com.example.viewmodel.JarvisCallButlerEngine
import com.example.viewmodel.JarvisMoneyParser
import com.example.viewmodel.JarvisMultiTaskParser
import com.example.viewmodel.JarvisOfflineBrain
import com.example.viewmodel.JarvisPersonalityEngine
import com.example.viewmodel.JarvisSecurityScanner
import com.example.viewmodel.JarvisViewModel
import com.example.viewmodel.JarvisWeatherAdvisor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FeatureCompatibilityDiagnosticTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `full compatibility probe scans all subsystems and finishes with zero crashes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        JarvisStepNotifier.clearAll()
        JarvisStepCompatibilityProbe.runFullDeviceAndFeatureScan(context)

        val lines = JarvisStepNotifier.lines.value
        val crashes = lines.filter { it.status == DiagLineStatus.CRASH }
        val passes = lines.filter { it.status == DiagLineStatus.PASS }

        assertTrue("Expected at least 10 passing subsystem lines, got ${passes.size}", passes.size >= 10)
        assertTrue(
            "Unexpected crashes detected in feature scan:\n${crashes.joinToString("\n") { "${it.module}.${it.step}: ${it.detail} @ ${it.sourceLocation}" }}",
            crashes.isEmpty()
        )
        val report = JarvisStepNotifier.formatFullReport()
        println("=== MODULE DIAGNOSTIC REPORT ===\n$report")
        assertTrue(report.contains("PASS="))
        assertTrue(report.contains("CRASH=0"))

        val modules = JarvisStepNotifier.moduleSummaries(lines)
        val firebaseSummary = modules.firstOrNull { it.module == "Firebase" }
        val supabaseSummary = modules.firstOrNull { it.module == "Supabase" }
        assertNotNull("Firebase module summary missing", firebaseSummary)
        assertNotNull("Supabase module summary missing", supabaseSummary)
        assertEquals(0, firebaseSummary!!.crashCount)
        assertEquals(0, supabaseSummary!!.crashCount)
        assertTrue("Expected zero crashes across every module", modules.all { it.crashCount == 0 })
    }

    @Test
    fun `manifest sdk targets permissions and services satisfy Android 11 and targetSdk 33 compatibility`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager
        val appInfo = pm.getApplicationInfo(context.packageName, 0)

        assertEquals(24, appInfo.minSdkVersion)
        assertEquals(33, appInfo.targetSdkVersion)

        // Verify CrashActivity runs in isolated :crash process
        val crashActivityInfo = pm.getActivityInfo(ComponentName(context, CrashActivity::class.java), 0)
        assertTrue("CrashActivity must run in :crash process", crashActivityInfo.processName.endsWith(":crash"))

        // Verify all declared services/receivers exist cleanly in manifest
        val services = listOf(
            JarvisBackgroundService::class.java,
            JarvisScreenShareService::class.java,
            JarvisNotificationListenerService::class.java,
            JarvisAccessibilityService::class.java,
            JarvisCallScreeningService::class.java
        )
        services.forEach { svc ->
            val info = pm.getServiceInfo(ComponentName(context, svc), 0)
            assertNotNull("Service ${svc.simpleName} missing from manifest", info)
        }

        val receivers = listOf(
            JarvisBootReceiver::class.java,
            JarvisUnlockReceiver::class.java
        )
        receivers.forEach { rcv ->
            val info = pm.getReceiverInfo(ComponentName(context, rcv), PackageManager.GET_META_DATA)
            assertNotNull("Receiver ${rcv.simpleName} missing from manifest", info)
        }

        // Verify package version matches v2.0
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, 0)
        }
        assertEquals("2.0", pkgInfo.versionName)
    }

    @Test
    fun `all offline brain parsers security scanner and vault modules pass functional checks`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val vault = JarvisCredentialVault(context)
        val saved = vault.saveCredential("MAU Portal", "https://portal.mau.edu.ng", "u22me1001", "secret123")
        assertTrue(vault.getAllCredentials().any { it.id == saved.id })
        vault.deleteCredential(saved.id)

        val pdfMgr = JarvisPdfManager(context)
        assertNotNull(pdfMgr)
        val (_, qs) = JarvisQuizBank.getQuestionsForCourse("MEE 201", 5)
        assertEquals(5, qs.size)

        val split = JarvisMultiTaskParser.splitCompoundCommands("turn on wifi and check battery")
        assertEquals(2, split.size)

        val money = JarvisMoneyParser.parseTransaction("You sent NGN 5,000.00 to Musa for food", "OPay")
        assertNotNull(money)
        assertEquals(5000.0, money!!.amount, 0.01)

        val scam = JarvisSecurityScanner.scanText("URGENT: Your BVN is suspended, click bit.ly/verify-now to enter OTP")
        assertTrue(scam.isSuspicious)

        val weather = JarvisWeatherAdvisor.buildAdvice("Gombe 35C Clear", emptyList(), "Monday")
        assertTrue(weather.isNotBlank())

        val offline = JarvisOfflineBrain.buildReply("time", mode = JarvisMode.NORMAL)
        assertTrue(offline.isNotBlank())

        assertNotNull(JarvisPersonalityEngine.handleProvocation("you are useless"))
        assertTrue(JarvisCallButlerEngine.findActiveClass(emptyList(), System.currentTimeMillis()) == null)
    }

    @Test
    fun `secondary screens learn and memory render cleanly under JarvisTheme`() {
        composeRule.setContent {
            JarvisTheme {
                LearnTab(
                    learnRoute = com.example.model.LearnRoute.HOME,
                    activeStudySession = null,
                    allStudySessions = emptyList(),
                    isStudyThinking = false,
                    studyStreamingReply = null,
                    assessmentState = com.example.model.LearnAssessmentUiState(),
                    allVaultPdfs = emptyList(),
                    learnHistory = emptyList(),
                    selectedHistoryRecord = null,
                    onOpenRoute = {},
                    onNavigateBack = {},
                    onNewStudyChat = {},
                    onSelectStudySession = {},
                    onSwitchStudyPersona = {},
                    onSendStudyMessage = {},
                    onUploadStudyPdf = {},
                    onUploadStudyImage = {},
                    onSearchStudyPdfHint = {},
                    onVoiceMicClick = {},
                    onUploadAssessmentPdf = {},
                    onSearchAssessmentPdfHint = {},
                    onSelectVaultPdfForAssessment = {},
                    onChangeAssessmentTimeMinutes = {},
                    onChangeAssessmentQuestionCount = {},
                    onChangeAssessmentLevel = {},
                    onStartAssessment = {},
                    onSelectObjectiveAnswer = { _, _ -> },
                    onUpdateTextAnswer = { _, _ -> },
                    onSubmitAssessment = {},
                    onSelectHistoryItem = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Study").assertIsDisplayed()
        composeRule.onNodeWithText("Quiz").assertIsDisplayed()
        composeRule.onNodeWithText("Exam").assertIsDisplayed()
        composeRule.onNodeWithText("Test").assertIsDisplayed()
    }

    @Test
    fun `memory screen and auth offline fallback render cleanly`() {
        composeRule.setContent {
            JarvisTheme {
                MemoryScreen(
                    profile = null,
                    notes = emptyList(),
                    images = emptyList(),
                    supabaseConfig = SupabaseConfig(),
                    onSaveSupabaseConfig = { _, _ -> },
                    onTestSupabaseConnection = { _, _, _ -> },
                    onSyncNow = {},
                    onAddNote = { _, _, _ -> },
                    onDeleteNote = {},
                    onDeleteImage = {},
                    onOpenEditProfile = {},
                    onUploadNewPhoto = {}
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `offline viewmodel diagnostic check identifies any init issues safely`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val originalHandler = Thread.getDefaultUncaughtExceptionHandler()
        val capturedCrashes = mutableListOf<Throwable>()
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            capturedCrashes.add(throwable)
        }
        val speech = JarvisSpeechManager(context)
        val store = androidx.lifecycle.ViewModelStore()
        try {
            val factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                    return JarvisViewModel(
                        repository = JarvisFirestoreRepository(db = null),
                        aiRepository = JarvisAiRepository(),
                        phoneControlManager = PhoneControlManager(context),
                        speechManager = speech,
                        currentUserId = "offline_boss",
                        userDisplayName = "Boss Offline",
                        appContext = context,
                        isFirebaseOfflineMode = true
                    ) as T
                }
            }
            val vmResult = runCatching {
                androidx.lifecycle.ViewModelProvider(store, factory)[JarvisViewModel::class.java]
            }
            composeRule.waitForIdle()
            assertTrue(
                "JarvisViewModel sync init failed: ${vmResult.exceptionOrNull()?.stackTraceToString()}",
                vmResult.isSuccess
            )
            assertTrue(
                "JarvisViewModel background init crashed:\n${capturedCrashes.joinToString("\n---\n") { it.stackTraceToString() }}",
                capturedCrashes.isEmpty()
            )
        } finally {
            store.clear()
            speech.release()
            Thread.setDefaultUncaughtExceptionHandler(originalHandler)
        }
    }

    @Test
    fun `default voice style is pure English and offline responses avoid Pidgin`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = JarvisSettingsState()
        assertEquals(VoiceStyle.ENGLISH, settings.voiceStyle)

        val vault = JarvisVaultRepository(context)
        assertEquals(VoiceStyle.ENGLISH, vault.settings.value.voiceStyle)

        val samples = listOf(
            JarvisOfflineBrain.buildReply("time", mode = JarvisMode.NORMAL),
            JarvisOfflineBrain.buildReply("hello jarvis", mode = JarvisMode.JIST),
            JarvisOfflineBrain.buildReply("thermodynamics", mode = JarvisMode.STUDY),
            JarvisWeatherAdvisor.buildAdvice("Gombe 34C", emptyList(), "Monday"),
            JarvisPersonalityEngine.handleProvocation("you are useless").orEmpty()
        )
        val pidginMarkers = listOf("we dey", "sharp sharp", "wetin", "don do am", "abeg", "my ghee")
        samples.forEach { reply ->
            assertTrue("Expected non-blank English reply", reply.isNotBlank())
            pidginMarkers.forEach { marker ->
                assertFalse(
                    "Unexpected Pidgin marker '$marker' in: $reply",
                    reply.contains(marker, ignoreCase = true)
                )
            }
        }
    }

    @Test
    fun `unmetered wifi check returns false when offline or metered and notifier stays visible on AuthScreen`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pcm = PhoneControlManager(context)
        assertFalse(pcm.isUnmeteredWifiConnected())

        JarvisStepNotifier.clearAll()
        JarvisStepCompatibilityProbe.runFullDeviceAndFeatureScan(context)

        composeRule.setContent {
            JarvisTheme {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("diag_notifier_bar").assertIsDisplayed()
    }

    @Test
    fun `notifier stays visible across restored JarvisScreen tabs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pcm = PhoneControlManager(context)
        JarvisStepNotifier.clearAll()
        JarvisStepCompatibilityProbe.runFullDeviceAndFeatureScan(context)

        val speech = JarvisSpeechManager(context)
        val vm = JarvisViewModel(
            repository = JarvisFirestoreRepository(db = null),
            aiRepository = JarvisAiRepository(),
            phoneControlManager = pcm,
            speechManager = speech,
            currentUserId = "offline_boss",
            userDisplayName = "Boss Offline",
            appContext = context,
            isFirebaseOfflineMode = true
        )
        try {
            composeRule.setContent {
                JarvisTheme {
                    JarvisScreen(viewModel = vm, onSignOut = {})
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("main_hamburger_menu_btn").assertIsDisplayed()
            composeRule.onNodeWithTag("chat_text_input").assertIsDisplayed()

            // Navigate to Settings -> System Diagnostics where diagnostic notifier is housed cleanly
            composeRule.onNodeWithTag("main_hamburger_menu_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("menu_item_settings").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("settings_tab_system").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("diag_notifier_bar").assertIsDisplayed()
        } finally {
            speech.release()
        }
    }

    @Test
    fun `restored MainActivity creates and launches safely without crashes`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull(activity)
        controller.pause().stop().destroy()
    }
}
