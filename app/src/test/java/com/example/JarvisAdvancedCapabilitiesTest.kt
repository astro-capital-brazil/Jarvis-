package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.hardware.JarvisPermissionManager
import com.example.intelligence.AdaptiveLearningEngine
import com.example.intelligence.AlertUrgency
import com.example.intelligence.AudioIntelligenceEngine
import com.example.intelligence.AutonomousDecisionEngine
import com.example.intelligence.AutonomyLevel
import com.example.intelligence.BrainAvailabilityState
import com.example.intelligence.BrainHealthStatus
import com.example.intelligence.CognitiveLoopCoordinator
import com.example.intelligence.CommunicationIntelligenceEngine
import com.example.intelligence.CoreCognitiveAbility
import com.example.intelligence.DecisionOption
import com.example.intelligence.DigitalTwinEngine
import com.example.intelligence.BrainId
import com.example.intelligence.JarvisPerformanceEngine
import com.example.intelligence.LiveScreenIntelligenceEngine
import com.example.intelligence.MessageCategory
import com.example.intelligence.MissionControlEngine
import com.example.intelligence.MissionPriority
import com.example.intelligence.MissionStatus
import com.example.intelligence.MissionSubtask
import com.example.intelligence.PerceptionSessionState
import com.example.intelligence.PredictiveEngine
import com.example.intelligence.ProactiveAcademicEngine
import com.example.intelligence.ProactivePersonalEngine
import com.example.intelligence.SecurityAgent
import com.example.intelligence.TranslationIntelligenceEngine
import com.example.intelligence.WorldInteractionEngine
import com.example.model.ExamResultItem
import com.example.model.ExpenseItem
import com.example.model.HealthSleepLog
import com.example.model.InboxNotification
import com.example.model.TaskItem
import com.example.model.TimetableEntry
import com.example.model.UserProfileMemory
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisAdvancedCapabilitiesTest {

    @Test
    fun `live screen intelligence enforces pause resume stop and builds session continuity`() {
        val engine = LiveScreenIntelligenceEngine()
        assertFalse(engine.canObserveScreen(isMediaProjectionActive = false, isAccessibilityActive = false))

        engine.startSession()
        assertTrue(engine.canObserveScreen(isMediaProjectionActive = true, isAccessibilityActive = false))

        val snap = engine.recordObservation(
            foregroundApp = "WhatsApp",
            visibleText = "MEE 202 Assignment due Friday\nSolve the beam bending question\nhttps://mau.edu.ng",
            aiSummary = "Group chat shows MEE 202 deadline on Friday",
            hasPermittedCapture = true
        )
        assertNotNull(snap)
        assertTrue(snap!!.academicDetected)
        assertTrue(snap.extractedEntities.any { it.contains("MEE 202") })
        assertTrue(snap.extractedInstructions.isNotEmpty())

        engine.pausePerception()
        assertEquals(PerceptionSessionState.PAUSED, engine.status.value.state)
        assertFalse(engine.canObserveScreen(isMediaProjectionActive = true, isAccessibilityActive = true))
        assertNull(
            engine.recordObservation(
                foregroundApp = "Chrome",
                visibleText = "Should be ignored while paused",
                hasPermittedCapture = true
            )
        )

        engine.resumePerception()
        assertEquals(PerceptionSessionState.ACTIVE, engine.status.value.state)
        val prompt = engine.buildSessionContextPrompt("What deadline is shown?")
        assertTrue(prompt.contains("[LIVE SCREEN SESSION INTELLIGENCE]"))
        assertTrue(prompt.contains("WhatsApp"))

        engine.stopSession(clearHistory = true)
        assertEquals(PerceptionSessionState.OFF, engine.status.value.state)
        assertTrue(engine.sessionHistory.value.isEmpty())
    }

    @Test
    fun `audio intelligence validates limits paused state and parses structured output`() {
        val engine = AudioIntelligenceEngine()
        engine.setState(PerceptionSessionState.PAUSED)
        val pausedCheck = engine.validateAudioPayload(byteArrayOf(1, 2, 3), "audio/mpeg")
        assertFalse(pausedCheck.first)
        assertTrue(pausedCheck.second!!.contains("PAUSED"))

        engine.resumeListening()
        val oversizeCheck = engine.validateAudioPayload(ByteArray(21 * 1024 * 1024), "audio/mpeg")
        assertFalse(oversizeCheck.first)
        assertTrue(oversizeCheck.second!!.contains("20 MB"))

        val badMimeCheck = engine.validateAudioPayload(byteArrayOf(1, 2, 3), "application/pdf")
        assertFalse(badMimeCheck.first)

        val validCheck = engine.validateAudioPayload(byteArrayOf(1, 2, 3, 4), "audio/ogg")
        assertTrue(validCheck.first)

        val parsed = engine.parseStructuredAnalysis(
            sourceLabel = "voice_note.ogg",
            mimeType = "audio/ogg",
            rawModelOutput = """
                LANGUAGE: Nigerian Pidgin
                TRANSCRIPT: How far boss, abeg submit MEE 201 report tomorrow morning.
                TRANSLATION: Hello boss, please submit the MEE 201 report tomorrow morning.
                SUMMARY: Reminder from classmate about MEE 201 submission deadline.
                INSTRUCTIONS: Submit MEE 201 report tomorrow morning; Verify calculations
            """.trimIndent()
        )
        assertEquals("Nigerian Pidgin", parsed.detectedLanguage)
        assertTrue(parsed.transcript.contains("MEE 201"))
        assertTrue(parsed.englishTranslation.contains("tomorrow morning"))
        assertTrue(parsed.extractedInstructions.any { it.contains("MEE 201") })
    }

    @Test
    fun `translation intelligence detects dialects and preserves pidgin cultural meaning`() {
        assertEquals("Nigerian Pidgin", TranslationIntelligenceEngine.detectLanguageHeuristic("How far boss, abeg no wahala"))
        assertEquals("Hausa", TranslationIntelligenceEngine.detectLanguageHeuristic("Ina kwana abokina, nagode"))
        assertEquals("Yoruba", TranslationIntelligenceEngine.detectLanguageHeuristic("Bawo ni ore mi"))
        assertEquals("Igbo", TranslationIntelligenceEngine.detectLanguageHeuristic("Kedu nwanne, daalu"))
        assertEquals("French", TranslationIntelligenceEngine.detectLanguageHeuristic("Bonjour mon ami, merci"))
        assertEquals("Spanish", TranslationIntelligenceEngine.detectLanguageHeuristic("Hola amigo, gracias"))

        val plan = TranslationIntelligenceEngine.detectTranslationIntent(
            "translate to English: How far boss, abeg do am sharp sharp no wahala"
        )
        assertNotNull(plan)
        assertEquals("English", plan!!.targetLanguage)

        val offlineCultural = TranslationIntelligenceEngine.buildOfflineCulturalTranslation(plan)
        assertNotNull(offlineCultural)
        assertTrue(offlineCultural!!.contains("Cultural Nuance"))
        assertTrue(offlineCultural.contains("sharp sharp"))

        val prompt = TranslationIntelligenceEngine.buildTranslationPrompt(plan)
        assertTrue(prompt.contains("NOT rigid word-by-word"))
    }

    @Test
    fun `proactive academic engine extracts solves math and prevents duplicates`() {
        val engine = ProactiveAcademicEngine()
        val text = "MEE 202 Assignment due Friday\n1. Calculate force mass 10 kg acceleration 3 m/s^2\n2. Derive Bernoulli equation"
        val profile = UserProfileMemory(userName = "Boss", school = "MAU Yola", courses = "MEE 202, MTH 201")

        val first = engine.detectAndPrepare(text, "screen", profile)
        assertNotNull(first)
        assertEquals("MEE 202", first!!.courseCode)
        assertTrue(first.deadlineLabel.contains("Friday"))
        assertEquals(2, first.questions.size)

        val duplicate = engine.detectAndPrepare(text, "screen", profile)
        assertNull(duplicate)
        assertEquals(1, engine.assignments.value.size)

        engine.markSolved(first.id, "F = m * a = 30 N")
        assertTrue(engine.assignments.value.first().solved)
    }

    @Test
    fun `proactive personal engine surfaces urgent alerts and honors dismissal`() {
        val engine = ProactivePersonalEngine()
        val notifications = listOf(
            InboxNotification(
                id = "n1",
                appName = "WhatsApp",
                senderName = "Course Rep",
                body = "Urgent submit MEE 202 assignment before 4pm today",
                unread = true
            )
        )
        val tasks = listOf(
            TaskItem(id = "t1", title = "Submit lab report", dueLabel = "Today", completed = false)
        )
        val timetable = listOf(
            TimetableEntry(id = "tt1", courseCode = "MEE 201", dayOfWeek = "Monday", timeLabel = "08:00 AM", venue = "ETF Hall")
        )

        val alerts = engine.evaluatePersonalSignals(
            notifications = notifications,
            tasks = tasks,
            timetable = timetable,
            assignments = emptyList(),
            batteryPercent = 12
        )
        assertTrue(alerts.any { it.urgency == AlertUrgency.CRITICAL && it.title.contains("12%") })
        assertTrue(alerts.any { it.title.contains("Course Rep") })

        val toDismiss = alerts.first { it.title.contains("Course Rep") }
        engine.dismissAlert(toDismiss.signature)

        val afterDismiss = engine.evaluatePersonalSignals(
            notifications = notifications,
            tasks = tasks,
            timetable = timetable,
            assignments = emptyList(),
            batteryPercent = 12
        )
        assertFalse(afterDismiss.any { it.signature == toDismiss.signature })
    }

    @Test
    fun `predictive engine produces evidence backed insights with explicit uncertainty caveats`() {
        val engine = PredictiveEngine()
        val insights = engine.generatePredictions(
            tasks = (1..5).map { TaskItem(id = "t$it", title = "Task $it", completed = false) },
            expenses = listOf(ExpenseItem(id = "e1", title = "Textbooks", amount = 9200.0, category = "Academic", dateLabel = "Today")),
            monthlyBudgetNaira = 10000.0,
            examResults = listOf(ExamResultItem(id = "ex1", courseCode = "MEE 202", topic = "Bernoulli", score = 10, totalQuestions = 20, percent = 50, isExamMode = false, dateLabel = "Today")),
            sleepLogs = listOf(HealthSleepLog(id = "s1", sleepStartLabel = "11:30 PM", wakeLabel = "4:20 AM", durationHours = 4.8, dateLabel = "Today")),
            slowServicesCount = 2
        )

        assertEquals(5, insights.size)
        insights.forEach { insight ->
            assertTrue(insight.evidence.isNotEmpty())
            assertTrue(insight.uncertaintyCaveat.contains("Uncertainty:", ignoreCase = true))
            assertTrue(insight.recommendedPreventiveAction.isNotBlank())
        }
    }

    @Test
    fun `mission control handles dedup priority ordering dependency gates pause cancel and delay`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = MissionControlEngine(context)
        engine.getActiveMissions().forEach { engine.cancelMission(it.id, "test reset") }
        engine.clearFinishedMissions()

        val step1 = MissionSubtask(id = "sub_1", title = "Gather references", actionHint = "Search MEE notes")
        val step2 = MissionSubtask(
            id = "sub_2",
            title = "Compile summary",
            actionHint = "Synthesize notes",
            dependsOnIds = listOf("sub_1")
        )

        val (m1, created1) = engine.scheduleMission(
            title = "Prepare Fluid Mechanics Brief",
            goal = "Summarize Bernoulli applications",
            priority = MissionPriority.HIGH,
            subtasks = listOf(step1, step2),
            nowMillis = 10_000L
        )
        assertTrue(created1)

        val (dup, createdDup) = engine.scheduleMission(
            title = "Prepare Fluid Mechanics Brief",
            goal = "Summarize Bernoulli applications",
            priority = MissionPriority.HIGH,
            subtasks = listOf(step1, step2),
            nowMillis = 10_100L
        )
        assertFalse(createdDup)
        assertEquals(m1.id, dup.id)

        // Dependency gate: step1 must be picked before step2
        assertEquals("sub_1", engine.getRunnableNextSubtask(m1)?.id)

        val executedIds = mutableListOf<String>()
        engine.tickMissions(nowMillis = 10_200L, maxExecutions = 1) { _, sub ->
            executedIds.add(sub.id)
            true to "Done"
        }
        assertEquals(listOf("sub_1"), executedIds)

        // Pausing stops step2 from running
        engine.pauseMission(m1.id)
        engine.tickMissions(nowMillis = 10_300L, maxExecutions = 1) { _, sub ->
            executedIds.add(sub.id)
            true to "Should not run"
        }
        assertEquals(listOf("sub_1"), executedIds)

        // Resuming allows step2 to finish the mission
        engine.resumeMission(m1.id)
        engine.tickMissions(nowMillis = 10_400L, maxExecutions = 1) { _, sub ->
            executedIds.add(sub.id)
            true to "Completed brief"
        }
        assertEquals(listOf("sub_1", "sub_2"), executedIds)
        val finished = engine.missions.value.first { it.id == m1.id }
        assertEquals(MissionStatus.COMPLETED, finished.status)
        assertEquals(100, finished.progressPercent)

        // Deadline overrun marks mission DELAYED
        val (overdueMission, _) = engine.scheduleMission(
            title = "Late Check",
            goal = "Overdue test",
            priority = MissionPriority.LOW,
            subtasks = listOf(MissionSubtask(title = "Single step", actionHint = "Check")),
            deadlineAtMillis = 50_000L,
            nowMillis = 40_000L
        )
        engine.tickMissions(nowMillis = 60_000L, maxExecutions = 0) { _, _ -> true to "ok" }
        val delayedState = engine.missions.value.first { it.id == overdueMission.id }
        assertEquals(MissionStatus.DELAYED, delayedState.status)
        engine.cancelMission(overdueMission.id, "cleanup")
        engine.clearFinishedMissions()
    }

    @Test
    fun `digital twin reports verified runtime state and honest limitations without fabrication`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = JarvisPermissionManager(context)
        val coordinator = CognitiveLoopCoordinator().apply {
            recordStage(CoreCognitiveAbility.THINK, "Evaluated test query")
            recordStage(CoreCognitiveAbility.ACT, "Executed test check")
        }
        JarvisPerformanceEngine.resetAllCircuits()
        JarvisPerformanceEngine.recordServiceCall("OPENROUTER", 500L, success = false, errorDetail = "HTTP 503", nowMillis = 1000L)
        JarvisPerformanceEngine.recordServiceCall("OPENROUTER", 500L, success = false, errorDetail = "HTTP 503", nowMillis = 1100L)

        val snapshot = DigitalTwinEngine.captureSnapshot(
            permissionManager = pm,
            batteryPercent = 67,
            isNetworkConnected = true,
            activeForegroundApp = "com.example",
            installedAppsCount = 42,
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            screenStatus = com.example.intelligence.ScreenPerceptionStatus(state = PerceptionSessionState.PAUSED, snapshotCount = 2),
            audioState = PerceptionSessionState.OFF,
            brainHealthList = listOf(
                BrainHealthStatus(
                    brain = BrainId.GEMINI_VISION,
                    state = BrainAvailabilityState.ONLINE,
                    detail = "Active"
                )
            ),
            missions = emptyList(),
            cognitiveCoordinator = coordinator,
            companionWebhookConfigured = false,
            supabaseConfigured = false,
            nowMillis = 1200L
        )

        assertEquals(67, snapshot.deviceBatteryPercent)
        assertEquals(42, snapshot.installedAppsCount)
        assertTrue(snapshot.realLimitations.any { it.contains("Supabase URL/Key not configured") })
        assertTrue(snapshot.realLimitations.any { it.contains("Companion PC/IoT Webhook URL not configured") })
        assertTrue(snapshot.realLimitations.any { it.contains("OPENROUTER") })

        val report = DigitalTwinEngine.formatReadableTwinReport(snapshot)
        assertTrue(report.contains("JARVIS Live Digital Twin"))
        assertTrue(report.contains("Honest Active Limitations"))
        JarvisPerformanceEngine.resetAllCircuits()
    }

    @Test
    fun `world interaction validates companion bridge enforces confirmation and generates safe browser js`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val world = WorldInteractionEngine(context)

        val badUrl = world.saveCompanionBridgeConfig("ftp://invalid-endpoint")
        assertFalse(badUrl.first)

        val unconfirmed = world.dispatchCompanionAction("open_notes", "sync desktop", confirmedByUser = false)
        assertFalse(unconfirmed.first)
        assertTrue(unconfirmed.second.contains("Confirmation required"))

        world.saveCompanionBridgeConfig("", "PC Bridge")
        val missingUrl = world.dispatchCompanionAction("open_notes", "sync desktop", confirmedByUser = true)
        assertFalse(missingUrl.first)
        assertTrue(missingUrl.second.contains("not configured"))

        val validUrl = world.saveCompanionBridgeConfig("http://192.168.1.50:8787/jarvis", "Lab PC")
        assertTrue(validUrl.first)

        val inspectJs = WorldInteractionEngine.buildBrowserFormInspectionJs()
        assertTrue(inspectJs.contains("password"))
        assertTrue(inspectJs.contains("JSON.stringify"))

        val fillJs = WorldInteractionEngine.buildBrowserFormFillJs(mapOf("matric_no" to "MEE-23-001"))
        assertTrue(fillJs.contains("MEE-23-001"))
        assertFalse(fillJs.contains(".submit("))
    }

    @Test
    fun `communication intelligence triages messages and creates confirmed email drafts`() {
        val engine = CommunicationIntelligenceEngine()
        val now = 1_000_000L
        val msgs = listOf(
            InboxNotification(
                id = "m1",
                appName = "Gmail",
                senderName = "Dean Office",
                body = "General campus newsletter update",
                createdAt = com.google.firebase.Timestamp(java.util.Date(now - 120_000L)),
                unread = false
            ),
            InboxNotification(
                id = "m2",
                appName = "WhatsApp",
                senderName = "Tunde",
                body = "How far boss, urgent! MEE 201 assignment submit ASAP!",
                createdAt = com.google.firebase.Timestamp(java.util.Date(now - 600_000L)),
                unread = true
            )
        )

        val triaged = engine.triageNotifications(msgs, nowMillis = now)
        assertEquals(2, triaged.size)
        assertEquals("m2", triaged.first().notificationId)
        assertEquals(MessageCategory.URGENT, triaged.first().category)
        assertTrue(triaged.first().suggestedReply.contains("How far"))

        val draft = engine.buildEmailDraft(
            recipientEmail = "lecturer@mau.edu.ng",
            subject = "MEE 201 Submission",
            contextOrPrompt = "Attached is my solved thermodynamics lab report."
        )
        assertTrue(draft.requiresConfirmation)
        val mailIntent = CommunicationIntelligenceEngine.createMailtoIntent(draft)
        assertEquals(Intent.ACTION_SENDTO, mailIntent.action)
        assertTrue(mailIntent.dataString!!.startsWith("mailto:"))
    }

    @Test
    fun `turbo performance engine manages circuit breakers request coalescing and benchmarks`() = runTest {
        JarvisPerformanceEngine.resetAllCircuits()
        assertFalse(JarvisPerformanceEngine.isServiceTripped("TAVILY", nowMillis = 1000L))

        JarvisPerformanceEngine.recordServiceCall("TAVILY", 800L, success = false, errorDetail = "Timeout", nowMillis = 1000L)
        JarvisPerformanceEngine.recordServiceCall("TAVILY", 900L, success = false, errorDetail = "Timeout", nowMillis = 1100L)
        assertTrue(JarvisPerformanceEngine.isServiceTripped("TAVILY", nowMillis = 2000L))
        assertEquals(1, JarvisPerformanceEngine.getSlowOrTrippedServiceCount(nowMillis = 2000L))

        JarvisPerformanceEngine.resetCircuit("TAVILY")
        assertFalse(JarvisPerformanceEngine.isServiceTripped("TAVILY", nowMillis = 2000L))

        val executions = AtomicInteger(0)
        val results = (1..3).map {
            async {
                JarvisPerformanceEngine.coalesceInFlight("shared_query_key") {
                    delay(40L)
                    executions.incrementAndGet()
                    "shared_answer"
                }
            }
        }.awaitAll()
        assertEquals(listOf("shared_answer", "shared_answer", "shared_answer"), results)
        assertEquals(1, executions.get())

        val (value, elapsedMs) = JarvisPerformanceEngine.benchmarkOperation("sample_calc", "UNIT_TEST") {
            delay(15L)
            42
        }
        assertEquals(42, value)
        assertTrue(elapsedMs >= 1L)
        assertTrue(JarvisPerformanceEngine.getRecentMetrics(5).any { it.operationName == "sample_calc" })
        JarvisPerformanceEngine.resetAllCircuits()
        JarvisPerformanceEngine.clearMetrics()
    }

    @Test
    fun `autonomous decision engine compares options enforces risk gating and records 6 core abilities`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val coordinator = CognitiveLoopCoordinator()
        val learning = AdaptiveLearningEngine(context)
        val security = SecurityAgent(context)
        val engine = AutonomousDecisionEngine(coordinator, learning)

        coordinator.recordStage(CoreCognitiveAbility.THINK, "Decomposed task")
        coordinator.recordStage(CoreCognitiveAbility.SEE, "Read screen context")
        coordinator.recordStage(CoreCognitiveAbility.UNDERSTAND, "Identified user intent")

        val options = listOf(
            DecisionOption(
                id = "opt_direct_wipe",
                label = "Clear system storage",
                advantages = listOf("Frees space quickly"),
                disadvantages = listOf("Deletes files permanently"),
                estimatedConfidencePercent = 85,
                riskTier = "HIGH",
                reversible = false
            ),
            DecisionOption(
                id = "opt_safe_clean",
                label = "Suggest clearing temporary cache",
                advantages = listOf("Reversible", "Safe"),
                estimatedConfidencePercent = 90,
                riskTier = "LOW",
                reversible = true
            )
        )

        val evalLowRisk = engine.evaluateOptions(
            goal = "Free up temporary app cache",
            options = options,
            autonomyLevel = AutonomyLevel.LEVEL_3_APPROVED,
            securityAgent = security
        )
        assertEquals("opt_safe_clean", evalLowRisk.selectedOption.id)
        assertFalse(evalLowRisk.requiresConfirmation)

        val evalSuggestionMode = engine.evaluateOptions(
            goal = "Free up temporary app cache",
            options = options,
            autonomyLevel = AutonomyLevel.LEVEL_1_SUGGESTION,
            securityAgent = security
        )
        assertTrue(evalSuggestionMode.requiresConfirmation)

        coordinator.recordStage(CoreCognitiveAbility.ACT, "Executed safe recommendation")
        engine.recordOutcomeAndEvolve(
            goal = "Free up temporary app cache",
            chosenOption = evalLowRisk.selectedOption,
            success = true,
            lessonLearned = "Reversible cache guidance accepted cleanly"
        )

        val coverage = coordinator.getCoverageReport()
        CoreCognitiveAbility.entries.forEach { ability ->
            assertTrue("Expected coverage for ${ability.label}", (coverage[ability] ?: 0) >= 1)
        }
    }
}
