package com.example

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisMemoryManager
import com.example.data.JarvisVaultRepository
import com.example.hardware.JarvisPermissionManager
import com.example.hardware.JarvisSpeechManager
import com.example.hardware.PhoneControlManager
import com.example.intelligence.ActionExecutionResult
import com.example.intelligence.AdaptiveLearningEngine
import com.example.intelligence.AutonomyLevel
import com.example.intelligence.ContextAndNluEngine
import com.example.intelligence.ExecutionMonitor
import com.example.intelligence.FailureRootCause
import com.example.intelligence.InstalledAppInfo
import com.example.intelligence.IntelligenceOrchestrator
import com.example.intelligence.JarvisDevicePort
import com.example.intelligence.OrchestratorOutcome
import com.example.intelligence.PlanningAndDecisionEngine
import com.example.intelligence.SelfDiagnosticEngine
import com.example.intelligence.SpeechProsodyPlanner
import com.example.intelligence.ToolCategory
import com.example.model.DeviceControlsState
import com.example.model.MemoryCategory
import com.example.model.TimetableEntry
import com.example.ui.ControlsPane
import com.example.ui.theme.JarvisTheme
import com.example.viewmodel.AutopilotSnapshot
import com.example.viewmodel.JarvisAutopilotEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisUltimateIntelligenceTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var vaultRepo: JarvisVaultRepository
    private lateinit var memoryManager: JarvisMemoryManager
    private lateinit var learningEngine: AdaptiveLearningEngine
    private lateinit var executionMonitor: ExecutionMonitor
    private lateinit var speechManager: JarvisSpeechManager
    private lateinit var permissionManager: JarvisPermissionManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("jarvis_adaptive_learning_store", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("jarvis_execution_monitor_store", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("jarvis_vault_store", Context.MODE_PRIVATE).edit().clear().commit()

        vaultRepo = JarvisVaultRepository(context)
        memoryManager = JarvisMemoryManager.getInstance(context)
        learningEngine = AdaptiveLearningEngine(context)
        executionMonitor = ExecutionMonitor(context, learningEngine)
        speechManager = JarvisSpeechManager(context)
        permissionManager = JarvisPermissionManager(context)
    }

    private fun createOrchestrator(devicePort: JarvisDevicePort): IntelligenceOrchestrator {
        return IntelligenceOrchestrator(
            devicePort = devicePort,
            vaultRepository = vaultRepo,
            memoryManager = memoryManager,
            learningEngine = learningEngine,
            executionMonitor = executionMonitor,
            speechManager = speechManager,
            permissionManager = permissionManager
        )
    }

    // =========================================================================
    // TEST 1: "Open my music player" — Real PackageManager discovery + launch
    // =========================================================================
    @Test
    fun test1_openMyMusicPlayerDiscoversInstalledMusicAppAndLearnsPreference() {
        val spm = shadowOf(context.packageManager)

        val pkgInfo = PackageInfo().apply { packageName = "com.spotify.music" }
        spm.installPackage(pkgInfo)

        val musicIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_MUSIC) }
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }

        val resolveInfo = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = "com.spotify.music"
                name = "com.spotify.music.MainActivity"
            }
            nonLocalizedLabel = "Spotify"
        }
        spm.addResolveInfoForIntent(musicIntent, resolveInfo)
        spm.addResolveInfoForIntent(launcherIntent, resolveInfo)

        val phoneControl = PhoneControlManager(context)
        val discovered = phoneControl.discoverMusicPlayerApps()
        assertTrue(discovered.any { it.packageName == "com.spotify.music" })

        val orchestrator = createOrchestrator(phoneControl)
        val outcome = orchestrator.processCommand(
            rawInput = "Open my music player",
            autonomyLevel = AutonomyLevel.LEVEL_3_APPROVED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study workspace opened." },
            onRunFullDiagnosticsText = { "Diagnostics ok." }
        )

        assertTrue(outcome is OrchestratorOutcome.ExecutedReply)
        val reply = outcome as OrchestratorOutcome.ExecutedReply
        assertTrue(reply.results.first().success)
        assertEquals("com.spotify.music", reply.results.first().packageLaunched)
        assertTrue(reply.replyText.contains("Spotify", ignoreCase = true))
        assertEquals("com.spotify.music", learningEngine.getPreferredAppForCategory("music"))
    }

    // =========================================================================
    // TEST 2: "Open WhatsApp" — Honest failure when uninstalled + success when installed
    // =========================================================================
    @Test
    fun test2_openWhatsAppReportsHonestFailureIfMissingAndSucceedsIfInstalled() {
        val fakeDevice = FakeDevicePort(whatsAppInstalled = false, musicInstalled = true)
        val orchestrator = createOrchestrator(fakeDevice)

        val missingOutcome = orchestrator.processCommand(
            rawInput = "Open WhatsApp",
            autonomyLevel = AutonomyLevel.LEVEL_3_APPROVED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study ready." },
            onRunFullDiagnosticsText = { "OK" }
        ) as OrchestratorOutcome.ExecutedReply

        assertFalse(missingOutcome.results.first().success)
        assertEquals(FailureRootCause.NOT_INSTALLED, missingOutcome.results.first().rootCause)
        assertTrue(missingOutcome.replyText.contains("not installed", ignoreCase = true))

        // Now mark WhatsApp installed -> succeeds truthfully
        fakeDevice.whatsAppInstalled = true
        val installedOutcome = orchestrator.processCommand(
            rawInput = "Open WhatsApp",
            autonomyLevel = AutonomyLevel.LEVEL_3_APPROVED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study ready." },
            onRunFullDiagnosticsText = { "OK" }
        ) as OrchestratorOutcome.ExecutedReply

        assertTrue(installedOutcome.results.first().success)
        assertEquals("com.whatsapp", installedOutcome.results.first().packageLaunched)
        assertEquals(listOf("OPEN_WHATSAPP:com.whatsapp"), fakeDevice.callLog.takeLast(1))
    }

    // =========================================================================
    // TEST 3: "Play the current song" — Routes strictly to media control, never searches "current song" app
    // =========================================================================
    @Test
    fun test3_playCurrentSongRoutesToMediaControlNeverSearchesAppName() {
        val fakeDevice = FakeDevicePort(whatsAppInstalled = true, musicInstalled = true)
        val orchestrator = createOrchestrator(fakeDevice)

        val outcome = orchestrator.processCommand(
            rawInput = "Play the current song",
            autonomyLevel = AutonomyLevel.LEVEL_3_APPROVED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study ready." },
            onRunFullDiagnosticsText = { "OK" }
        ) as OrchestratorOutcome.ExecutedReply

        assertTrue(outcome.results.first().success)
        assertEquals("MEDIA_CONTROL", outcome.results.first().toolName)
        assertEquals(listOf("MEDIA:play"), fakeDevice.callLog)
        assertFalse(fakeDevice.callLog.any { it.contains("current song", ignoreCase = true) })
    }

    // =========================================================================
    // TEST 4: "Open WhatsApp and then open my music player" — Ordered compound execution
    // =========================================================================
    @Test
    fun test4_compoundCommandExecutesWhatsAppThenMusicPlayerInOrder() {
        val fakeDevice = FakeDevicePort(whatsAppInstalled = true, musicInstalled = true)
        val orchestrator = createOrchestrator(fakeDevice)

        val outcome = orchestrator.processCommand(
            rawInput = "Open WhatsApp and then open my music player",
            autonomyLevel = AutonomyLevel.LEVEL_3_APPROVED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study ready." },
            onRunFullDiagnosticsText = { "OK" }
        ) as OrchestratorOutcome.ExecutedReply

        assertNotNull(outcome.plan)
        assertEquals(2, outcome.plan!!.steps.size)
        assertEquals(listOf("OPEN_WHATSAPP:com.whatsapp", "OPEN_MUSIC:com.spotify.music"), fakeDevice.callLog)
        assertTrue(outcome.results.all { it.success })
        assertTrue(outcome.replyText.contains("Completed 2/2"))
    }

    // =========================================================================
    // TEST 5: "Do that again" — Replays previous repeatable execution
    // =========================================================================
    @Test
    fun test5_doThatAgainReplaysPreviousActionViaExecutionMonitor() {
        val fakeDevice = FakeDevicePort(whatsAppInstalled = true, musicInstalled = true)
        val orchestrator = createOrchestrator(fakeDevice)

        orchestrator.processCommand(
            rawInput = "Open my music player",
            autonomyLevel = AutonomyLevel.LEVEL_3_APPROVED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study ready." },
            onRunFullDiagnosticsText = { "OK" }
        )
        assertEquals(1, fakeDevice.callLog.size)

        val repeatOutcome = orchestrator.processCommand(
            rawInput = "Do that again",
            autonomyLevel = AutonomyLevel.LEVEL_3_APPROVED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study ready." },
            onRunFullDiagnosticsText = { "OK" }
        ) as OrchestratorOutcome.ExecutedReply

        assertEquals(2, fakeDevice.callLog.size)
        assertEquals(listOf("OPEN_MUSIC:com.spotify.music", "OPEN_MUSIC:com.spotify.music"), fakeDevice.callLog)
        assertTrue(repeatOutcome.replyText.contains("Repeating", ignoreCase = true))
    }

    // =========================================================================
    // TEST 6: "Why didn't that work?" — Explains root cause + next step from ExecutionMonitor
    // =========================================================================
    @Test
    fun test6_whyDidntThatWorkExplainsRealRootCauseAndNextStep() {
        val fakeDevice = FakeDevicePort(whatsAppInstalled = false, musicInstalled = false)
        val orchestrator = createOrchestrator(fakeDevice)

        orchestrator.processCommand(
            rawInput = "Open WhatsApp",
            autonomyLevel = AutonomyLevel.LEVEL_3_APPROVED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study ready." },
            onRunFullDiagnosticsText = { "OK" }
        )

        val explainOutcome = orchestrator.processCommand(
            rawInput = "Why didn't that work?",
            autonomyLevel = AutonomyLevel.LEVEL_3_APPROVED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study ready." },
            onRunFullDiagnosticsText = { "OK" }
        ) as OrchestratorOutcome.ExecutedReply

        assertTrue(explainOutcome.replyText.contains("NOT_INSTALLED"))
        assertTrue(explainOutcome.replyText.contains("WhatsApp", ignoreCase = true))
        assertTrue(explainOutcome.replyText.contains("Next Step:", ignoreCase = true))
    }

    // =========================================================================
    // TEST 7: Autopilot respects AutonomyLevel 1, 2, 3 & blocks unsafe auto-actions
    // =========================================================================
    @Test
    fun test7_autopilotRespectsAutonomyLevels123AndGuardsSensitiveActions() {
        val cal = Calendar.getInstance()
        val dayName = java.text.SimpleDateFormat("EEEE", java.util.Locale.US).format(cal.time)
        val activeHour = cal.get(Calendar.HOUR_OF_DAY)
        val activeCourse = TimetableEntry(
            id = "tt_1",
            courseCode = "CSC 301",
            dayOfWeek = dayName,
            timeLabel = String.format(java.util.Locale.US, "%02d:00", activeHour),
            venue = "LT1"
        )

        fun buildSnapshot(level: AutonomyLevel) = AutopilotSnapshot(
            nowMillis = System.currentTimeMillis(),
            batteryPercent = 72,
            isScreenInteractive = false,
            isDeviceLocked = true,
            activePackageName = "com.example",
            networkConnected = true,
            mobileDataEnabled = true,
            wifiEnabled = false,
            wifiConnected = false,
            bluetoothEnabled = false,
            bluetoothDeviceConnected = false,
            torchOn = false,
            hotspotOn = false,
            bytesDeltaSinceLastCheck = 512L,
            tempOnlineDataActive = true,
            tempDataIdleSeconds = 60L,
            idleDurationSeconds = 120L,
            autopilotEnabled = true,
            autonomyLevel = level,
            autoOffIdleDataEnabled = true,
            autoOffUnusedRadiosEnabled = true,
            classSilentEnabled = true,
            lastAutoSilentCourse = null,
            timetableEntries = listOf(activeCourse)
        )

        // Level 1: Suggestion only (zero execution flags, non-empty suggestions)
        val d1 = JarvisAutopilotEngine.evaluate(buildSnapshot(AutonomyLevel.LEVEL_1_SUGGESTION))
        assertFalse(d1.turnOffMobileData)
        assertNull(d1.desiredRingerMode)
        assertNull(d1.proposal)
        assertTrue(d1.suggestedActions.isNotEmpty())

        // Level 2: Assisted (prepares confirmation proposal, zero direct execution flags)
        val d2 = JarvisAutopilotEngine.evaluate(buildSnapshot(AutonomyLevel.LEVEL_2_ASSISTED))
        assertFalse(d2.turnOffMobileData)
        assertNull(d2.desiredRingerMode)
        val proposal = d2.proposal
        assertNotNull(proposal)
        assertTrue(proposal!!.requiresConfirmation)
        assertTrue(proposal.turnOffMobileData)

        // Level 3: Approved low-risk auto execution
        val d3 = JarvisAutopilotEngine.evaluate(buildSnapshot(AutonomyLevel.LEVEL_3_APPROVED))
        assertTrue(d3.turnOffMobileData)
        assertEquals("Silent", d3.desiredRingerMode)
        assertNull(d3.proposal)

        // Sensitive actions ("send whatsapp message ... and open my music player") still require confirmation even in Level 3
        val sensitiveAnalysis = ContextAndNluEngine.analyze("Send a WhatsApp message to David and then open my music player")
        val sensitivePlan = PlanningAndDecisionEngine.buildPlan(sensitiveAnalysis, AutonomyLevel.LEVEL_3_APPROVED)
        assertNotNull(sensitivePlan)
        assertTrue(sensitivePlan!!.requiresConfirmation)
    }

    // =========================================================================
    // TEST 8: Memory recall & adaptive persistence + privacy filtering
    // =========================================================================
    @Test
    fun test8_memoryRecallAdaptivePersistenceAndPrivacyFilter() {
        vaultRepo.updateSettings { it.copy(autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED) }
        val reloadedVault = JarvisVaultRepository(context)
        assertEquals(AutonomyLevel.LEVEL_2_ASSISTED, reloadedVault.settings.value.autonomyLevel)

        learningEngine.setPreferredAppForCategory("music", "com.audiomack")
        learningEngine.recordUserCorrection("Keep answers concise for physics.")
        val reloadedLearning = AdaptiveLearningEngine(context)
        assertEquals("com.audiomack", reloadedLearning.getPreferredAppForCategory("music"))
        assertTrue(reloadedLearning.getStyleCorrections().any { it.contains("concise", ignoreCase = true) })

        val saved = memoryManager.saveMemory(MemoryCategory.USER_PREFERENCES, "study_style", "Prefers evening Pomodoro study sessions")
        assertTrue(saved.content.contains("Pomodoro"))

        var blockedSecret = false
        try {
            memoryManager.saveMemory(MemoryCategory.TECHNICAL_CONFIG, "api_key", "my password is secret123")
        } catch (_: IllegalArgumentException) {
            blockedSecret = true
        }
        assertTrue(blockedSecret)
    }

    // =========================================================================
    // TEST 9: Multi-step Planning ("Prepare my phone for studying") across Level 2 & Level 3
    // =========================================================================
    @Test
    fun test9_multiStepPlanningExecutesStudyPreparationGoal() {
        val fakeDevice = FakeDevicePort(whatsAppInstalled = true, musicInstalled = true)
        val orchestrator = createOrchestrator(fakeDevice)

        // Level 2 -> asks confirmation first with 4 structured steps
        val l2Outcome = orchestrator.processCommand(
            rawInput = "Prepare my phone for studying",
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            hasActivePdfOrStudyTopic = true,
            onOpenStudyWorkspace = { "Study workspace active" },
            onRunFullDiagnosticsText = { "OK" }
        )
        assertTrue(l2Outcome is OrchestratorOutcome.NeedsConfirmation)
        val confirm = l2Outcome as OrchestratorOutcome.NeedsConfirmation
        assertEquals(4, confirm.pending.plan.steps.size)

        // Level 3 -> executes all 4 steps and opens study workspace
        var studyOpened = false
        val l3Outcome = orchestrator.processCommand(
            rawInput = "make i study", // Nigerian English indirect instruction normalization
            autonomyLevel = AutonomyLevel.LEVEL_3_APPROVED,
            hasActivePdfOrStudyTopic = true,
            onOpenStudyWorkspace = {
                studyOpened = true
                "Opened Study Mode with recent PDF"
            },
            onRunFullDiagnosticsText = { "OK" }
        ) as OrchestratorOutcome.ExecutedReply

        assertTrue(studyOpened)
        assertEquals(4, l3Outcome.results.size)
        assertTrue(l3Outcome.results.all { it.success })
        assertTrue(fakeDevice.callLog.contains("DND:true"))
        assertTrue(fakeDevice.callLog.contains("VOL:25"))
        assertTrue(fakeDevice.callLog.contains("BRIGHT:55"))
    }

    // =========================================================================
    // TEST 10: Failure Recovery & Fallback Verification
    // =========================================================================
    @Test
    fun test10_executionMonitorRunsSafeFallbackAndRecordsRecovery() {
        val result = executionMonitor.executeWithVerification(
            originalCommand = "Open my preferred music player",
            intent = "OPEN_MUSIC_PLAYER",
            toolName = "DEVICE_APP_LAUNCH",
            target = "Music Player",
            primary = {
                ActionExecutionResult(
                    success = false,
                    toolName = "DEVICE_APP_LAUNCH",
                    target = "Spotify",
                    methodUsed = "primary_package",
                    userMessage = "Spotify not found",
                    failureReason = "Package com.spotify.music not installed",
                    rootCause = FailureRootCause.NOT_INSTALLED
                )
            },
            safeFallback = {
                ActionExecutionResult(
                    success = true,
                    toolName = "DEVICE_APP_LAUNCH",
                    target = "Audiomack",
                    methodUsed = "music_discovery_fallback",
                    packageLaunched = "com.audiomack",
                    userMessage = "Opened Audiomack"
                )
            }
        )

        assertTrue(result.success)
        assertTrue(result.alternativeSucceeded)
        assertEquals("music_discovery_fallback", result.alternativeAttempted)
        assertTrue(result.userMessage.contains("Used fallback"))
        assertEquals("com.audiomack", learningEngine.getPreferredAppForCategory("music"))
    }

    // =========================================================================
    // EXTRA VERIFICATION: Expressive TTS Prosody + Self-Diagnostics + UI Autonomy Chips
    // =========================================================================
    @Test
    fun expressiveSpeechProsodyModelsPunctuationContoursAndDictionClarity() {
        val segments = SpeechProsodyPlanner.planSegments(
            "Warning: \"Focus mode\" is active, Sir! Shall I enable DND? Yes, right now."
        )
        assertTrue(segments.any { it.contourLabel == "ANTICIPATORY_COLON" && it.pauseAfterMs >= 200L })
        assertTrue(segments.any { it.contourLabel == "QUOTED_EMPHASIS" && it.pitchMultiplier > 1.0f })
        assertTrue(segments.any { it.contourLabel == "EMPHATIC_EXCLAMATION" && it.pitchMultiplier > 1.08f })
        val questionSeg = segments.first { it.contourLabel == "RISING_QUESTION" }
        val fallingSeg = segments.first { it.contourLabel == "FALLING_STATEMENT" }
        assertTrue(questionSeg.pitchMultiplier > fallingSeg.pitchMultiplier)
        assertTrue(segments.any { it.text.contains("Do Not Disturb") })
    }

    @Test
    fun selfDiagnosticEngineAndAutonomyLevelChipsWorkEndToEnd() {
        val fakeDevice = FakeDevicePort(whatsAppInstalled = true, musicInstalled = true)
        val checks = SelfDiagnosticEngine.buildIntelligenceChecks(
            devicePort = fakeDevice,
            executionMonitor = executionMonitor,
            learningEngine = learningEngine,
            memoryManager = memoryManager,
            speechManager = speechManager,
            permissionManager = permissionManager,
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            autopilotEnabled = true,
            isOnline = true
        )
        assertEquals(6, checks.size)
        assertTrue(checks.first { it.name.contains("App Discovery") }.passed)
        assertTrue(checks.any { it.name.contains("Speed") })
        assertTrue(SelfDiagnosticEngine.formatConversationalReport(checks).contains("JARVIS Self-Diagnostic Check"))

        var pickedLevel: AutonomyLevel? = null
        composeRule.setContent {
            JarvisTheme {
                ControlsPane(
                    state = DeviceControlsState(),
                    autonomyLevel = AutonomyLevel.LEVEL_3_APPROVED,
                    onSelectAutonomyLevel = { pickedLevel = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("autonomy_level_chip_LEVEL_2_ASSISTED")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(AutonomyLevel.LEVEL_2_ASSISTED, pickedLevel)
    }

    private class FakeDevicePort(
        var whatsAppInstalled: Boolean,
        var musicInstalled: Boolean
    ) : JarvisDevicePort {
        val callLog = mutableListOf<String>()

        override fun discoverInstalledApps(): List<InstalledAppInfo> = buildList {
            if (whatsAppInstalled) add(InstalledAppInfo("com.whatsapp", "WhatsApp", setOf(ToolCategory.DEVICE_APP_LAUNCH.name)))
            if (musicInstalled) add(InstalledAppInfo("com.spotify.music", "Spotify", setOf("music")))
        }

        override fun discoverMusicPlayerApps(): List<InstalledAppInfo> =
            if (musicInstalled) listOf(InstalledAppInfo("com.spotify.music", "Spotify", setOf("music"))) else emptyList()

        override fun discoverMessagingApps(): List<InstalledAppInfo> =
            if (whatsAppInstalled) listOf(InstalledAppInfo("com.whatsapp", "WhatsApp", setOf("messaging"))) else emptyList()

        override fun openMusicPlayerVerified(preferredPackage: String?): ActionExecutionResult {
            return if (musicInstalled) {
                val pkg = preferredPackage ?: "com.spotify.music"
                callLog.add("OPEN_MUSIC:$pkg")
                ActionExecutionResult(true, "DEVICE_APP_LAUNCH", "Music Player", "package_launch", pkg, "Opened Spotify ($pkg)")
            } else {
                ActionExecutionResult(
                    success = false,
                    toolName = "DEVICE_APP_LAUNCH",
                    target = "Music Player",
                    methodUsed = "music_discovery",
                    userMessage = "No music player is installed.",
                    failureReason = "No music app found",
                    rootCause = FailureRootCause.NOT_INSTALLED
                )
            }
        }

        override fun openWhatsAppVerified(preferredPackage: String?): ActionExecutionResult {
            return if (whatsAppInstalled) {
                callLog.add("OPEN_WHATSAPP:com.whatsapp")
                ActionExecutionResult(true, "DEVICE_APP_LAUNCH", "WhatsApp", "package_launch", "com.whatsapp", "Opened WhatsApp.")
            } else {
                ActionExecutionResult(
                    success = false,
                    toolName = "DEVICE_APP_LAUNCH",
                    target = "WhatsApp",
                    methodUsed = "whatsapp_lookup",
                    userMessage = "WhatsApp is not installed on this device.",
                    failureReason = "Neither com.whatsapp nor com.whatsapp.w4b is installed.",
                    rootCause = FailureRootCause.NOT_INSTALLED
                )
            }
        }

        override fun openAppVerified(appQuery: String, preferredPackage: String?): ActionExecutionResult {
            callLog.add("OPEN_APP:$appQuery")
            return ActionExecutionResult(true, "DEVICE_APP_LAUNCH", appQuery, "query", preferredPackage, "Opened $appQuery")
        }

        override fun openGalleryVerified(): ActionExecutionResult =
            ActionExecutionResult(true, "DEVICE_APP_LAUNCH", "Gallery", "gallery_intent", userMessage = "Opened Gallery")

        override fun openFilesVerified(): ActionExecutionResult =
            ActionExecutionResult(true, "DEVICE_APP_LAUNCH", "Files", "files_intent", userMessage = "Opened Files")

        override fun controlMediaVerified(action: String): ActionExecutionResult {
            callLog.add("MEDIA:$action")
            return ActionExecutionResult(true, "MEDIA_CONTROL", "current_song", "media_session", userMessage = "Resumed the current song.")
        }

        override fun setDoNotDisturbVerified(enable: Boolean): ActionExecutionResult {
            callLog.add("DND:$enable")
            return ActionExecutionResult(true, "SYSTEM_SETTING", "DND", "notification_policy", userMessage = "Do Not Disturb enabled")
        }

        override fun setRingerModeVerified(mode: String): ActionExecutionResult {
            callLog.add("RINGER:$mode")
            return ActionExecutionResult(true, "SYSTEM_SETTING", "Ringer", "audio_manager", userMessage = "Ringer set to $mode")
        }

        override fun setVolumePercentVerified(percent: Int): ActionExecutionResult {
            callLog.add("VOL:$percent")
            return ActionExecutionResult(true, "SYSTEM_SETTING", "Volume", "audio_manager", userMessage = "Volume set to $percent%")
        }

        override fun setBrightnessPercentVerified(percent: Int): ActionExecutionResult {
            callLog.add("BRIGHT:$percent")
            return ActionExecutionResult(true, "SYSTEM_SETTING", "Brightness", "settings_system", userMessage = "Brightness set to $percent%")
        }

        override fun setFlashlightVerified(enable: Boolean): ActionExecutionResult {
            callLog.add("TORCH:$enable")
            return ActionExecutionResult(true, "SYSTEM_SETTING", "Flashlight", "camera2_torch", userMessage = "Torch $enable")
        }

        override fun getActiveForegroundAppLabel(): String = "JARVIS"

        override fun getActiveMediaTrackInfo(): Triple<String, String, String>? =
            Triple("Mock Track", "Artist", "Spotify")

        override fun isNetworkConnected(): Boolean = true

        override fun playSpecificSongVerified(songQuery: String): ActionExecutionResult {
            callLog.add("PLAY_SONG:$songQuery")
            return ActionExecutionResult(true, "MEDIA_CONTROL", songQuery, "media_search", userMessage = "Playing $songQuery")
        }

        override fun openPlayStoreSearch(query: String): ActionExecutionResult {
            callLog.add("PLAY_STORE:$query")
            return ActionExecutionResult(true, "DEVICE_APP_LAUNCH", query, "play_store", userMessage = "Opened Play Store for $query")
        }

        override fun openUrlSafe(url: String, label: String): ActionExecutionResult {
            callLog.add("OPEN_URL:$url")
            return ActionExecutionResult(true, "WEB_RESEARCH", label, "browser_intent", userMessage = "Opened $label")
        }
    }

    @Test
    fun testPerformanceEngineSemanticCachingParallelExecutionAndRouting() = kotlinx.coroutines.test.runTest {
        val prompt = "What is the speed of light in vacuum?"
        val expected = "Approximately 299,792,458 meters per second."

        // 1. Semantic Cache Put & Get
        com.example.intelligence.JarvisPerformanceEngine.clearCache()
        assertNull(com.example.intelligence.JarvisPerformanceEngine.getCachedResponse(prompt))

        com.example.intelligence.JarvisPerformanceEngine.putCachedResponse(prompt, expected)
        assertEquals(expected, com.example.intelligence.JarvisPerformanceEngine.getCachedResponse(prompt))

        // 2. Intelligent Model Routing
        assertTrue(com.example.intelligence.JarvisPerformanceEngine.shouldRouteToLocalBrain("25 * 4 + 12"))
        assertTrue(com.example.intelligence.JarvisPerformanceEngine.shouldRouteToLocalBrain("hello"))
        assertTrue(com.example.intelligence.JarvisPerformanceEngine.shouldRouteToLocalBrain("what is my battery level"))
        assertFalse(com.example.intelligence.JarvisPerformanceEngine.shouldRouteToLocalBrain("explain quantum electrodynamics in detail"))

        // 3. Parallel Processing
        val parallelResult = com.example.intelligence.JarvisPerformanceEngine.executeParallel(
            taskA = { "Task A result" },
            taskB = { 42 },
            combiner = { a, b -> "$a - $b" }
        )
        assertEquals("Task A result - 42", parallelResult)

        // 4. Performance Monitoring
        com.example.intelligence.JarvisPerformanceEngine.recordMetric(
            com.example.intelligence.PerformanceMetricReport(
                operationName = "test_op",
                timeToFirstTokenMs = 15L,
                totalDurationMs = 120L,
                success = true,
                source = "CACHE"
            )
        )
        val summary = com.example.intelligence.JarvisPerformanceEngine.getPerformanceSummary()
        assertTrue(summary.contains("test_op") || summary.contains("1 operations"))
    }

    @Test
    fun testListenOnceDefaultAndFloatingOrbSettings() {
        val defaultSettings = com.example.model.JarvisSettingsState()
        // Jarvis must NOT be always listening in background by default
        assertFalse(defaultSettings.alwaysListeningEnabled)
        // Tiny floating orb is enabled by default to wake on tap
        assertTrue(defaultSettings.floatingOrbEnabled)

        val repo = com.example.data.JarvisVaultRepository(context)
        repo.updateSettings { it.copy(floatingOrbEnabled = true, alwaysListeningEnabled = false) }
        val loaded = repo.settings.value
        assertTrue(loaded.floatingOrbEnabled)
        assertFalse(loaded.alwaysListeningEnabled)
    }

    @Test
    fun testFastOneShotListeningThresholdsAndFloatingServiceIntents() {
        assertEquals("com.example.action.SHOW_FLOATING_ORB", com.example.hardware.JarvisFloatingService.ACTION_SHOW_FLOATING_ORB)
        assertEquals("com.example.action.HIDE_FLOATING_ORB", com.example.hardware.JarvisFloatingService.ACTION_HIDE_FLOATING_ORB)
        assertEquals("com.example.action.TAP_LISTEN_ONCE", com.example.hardware.JarvisBackgroundService.ACTION_TAP_LISTEN_ONCE)
    }

    @Test
    fun testModelRouteTiersAndCacheInvalidation() {
        val greetingTier = com.example.intelligence.JarvisPerformanceEngine.classifyQueryComplexity("Good morning Jarvis")
        assertEquals(com.example.intelligence.ModelRouteTier.FAST_CLOUD, greetingTier)

        val deepTier = com.example.intelligence.JarvisPerformanceEngine.classifyQueryComplexity(
            "Write a complex python script with step-by-step mathematical proof of Navier-Stokes existence and uniqueness"
        )
        assertEquals(com.example.intelligence.ModelRouteTier.DEEP_REASONING, deepTier)

        assertFalse(com.example.intelligence.JarvisPerformanceEngine.isCacheableQuery("what time is it right now?"))
        assertFalse(com.example.intelligence.JarvisPerformanceEngine.isCacheableQuery("turn on my flashlight"))
        assertTrue(com.example.intelligence.JarvisPerformanceEngine.isCacheableQuery("what is Newton's second law of motion?"))

        com.example.intelligence.JarvisPerformanceEngine.putCachedResponse("newton_law", "F = ma")
        assertEquals("F = ma", com.example.intelligence.JarvisPerformanceEngine.getCachedResponse("newton_law"))
        com.example.intelligence.JarvisPerformanceEngine.invalidateUserDataCaches()
        assertNull(com.example.intelligence.JarvisPerformanceEngine.getCachedResponse("newton_law"))
    }

    @Test
    fun testStudyModeIntelligenceIntentAndCoachTakeaway() {
        val normalizedPidgin = com.example.intelligence.ContextAndNluEngine.normalizeNaturalText("abeg wetin be thermodynamics")
        assertTrue(normalizedPidgin.contains("wetin be thermodynamics", ignoreCase = true))

        val wittyComeback = com.example.viewmodel.JarvisPersonalityEngine.handleProvocation("you are stupid and useless")
        assertNotNull(wittyComeback)
        assertTrue(wittyComeback?.isNotEmpty() == true)

        val feedbacks = listOf(
            com.example.model.LearnQuestionFeedback(
                questionIndex = 1,
                prompt = "What is entropy?",
                userAnswer = "Heat",
                correctAnswer = "Measure of disorder",
                earnedMark = 0,
                isCorrect = false,
                explanation = "Entropy measures unavailable energy and disorder in a closed thermodynamic system."
            )
        )
        val coachSummary = com.example.viewmodel.LearnV2Engine.buildAssessmentCoachSummary(
            type = com.example.model.AssessmentType.QUIZ,
            score = 0,
            totalMarks = 1,
            feedbacks = feedbacks,
            pdfTitle = "Thermodynamics"
        )
        assertTrue(coachSummary.contains("0/1"))
        assertTrue(coachSummary.contains("entropy", ignoreCase = true))
    }
}

