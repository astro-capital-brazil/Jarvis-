package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisMemoryManager
import com.example.hardware.JarvisPermissionManager
import com.example.hardware.PhoneControlManager
import com.example.intelligence.AdaptiveInteractionEngine
import com.example.intelligence.AdaptiveLearningEngine
import com.example.intelligence.AdaptiveToneProfile
import com.example.intelligence.AmbientAcousticLevel
import com.example.intelligence.AttentionAndFocusEngine
import com.example.intelligence.AutonomousLearningLabEngine
import com.example.intelligence.ClaimVerificationStatus
import com.example.intelligence.DigitalWorldNavigatorEngine
import com.example.intelligence.EpistemicClassification
import com.example.intelligence.ExecutionMonitor
import com.example.intelligence.EyesAndEarsMonitor
import com.example.intelligence.FocusModeProfile
import com.example.intelligence.FutureEventIntelligenceEngine
import com.example.intelligence.HumanCounselEngine
import com.example.intelligence.HumanInteractionIntelligenceEngine
import com.example.intelligence.IndependentThinkingCouncil
import com.example.intelligence.JarvisPerformanceEngine
import com.example.intelligence.KnowledgeCitation
import com.example.intelligence.OpportunityIntelligenceEngine
import com.example.intelligence.PersonalKnowledgeUniverse
import com.example.intelligence.RealitySimulationEngine
import com.example.intelligence.RecordingIntelligenceEngine
import com.example.intelligence.ResearchAndKnowledgeEngine
import com.example.intelligence.SecurityAgent
import com.example.intelligence.SecurityIntelligenceInspector
import com.example.intelligence.SecurityPhishingAnalyzer
import com.example.intelligence.SelfHealingEngine
import com.example.intelligence.SimulationLabEngine
import com.example.intelligence.SourceAuthorityTier
import com.example.intelligence.SpeechProsodyPlanner
import com.example.intelligence.StrategicForesightEngine
import com.example.intelligence.TruthAndVerificationEngine
import com.example.model.ExpenseItem
import com.example.model.HealthSleepLog
import com.example.model.InboxNotification
import com.example.model.NoteItem
import com.example.model.ResearchBundle
import com.example.model.TaskItem
import com.example.model.UserProfileMemory
import com.example.model.WebSearchResult
import com.example.viewmodel.JarvisPersonalityEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Jarvis20CapabilitiesAndConnectivityTest {

    private fun ctx(): Context = ApplicationProvider.getApplicationContext()

    // Cap #1: Universal Simulation Laboratory
    @Test
    fun `cap 1 - simulation lab evaluates engineering math, isolated sql, ssrf guard, and code backup rollback`() = runBlocking {
        val context = ctx()
        val lab = SimulationLabEngine(context)

        // Multi-line engineering thermodynamics calculation
        val mathRes = lab.evaluateMathOrEngineeringExpression("p = 101.325; v = 0.25; w = p * v")
        assertTrue(mathRes.success)
        assertTrue(mathRes.outputText.contains("25.33125"))

        // Division by zero handled gracefully without crash
        val divZero = lab.evaluateMathOrEngineeringExpression("x = 10 / 0")
        assertFalse(divZero.success)
        assertNotNull(divZero.errorMessage)

        // Isolated in-memory SQLite execution
        val sqlOk = lab.executeSandboxedSqlQuery(
            sql = "CREATE TABLE parts(id INT, name TEXT, stress REAL); INSERT INTO parts VALUES (1, 'Shaft', 240.5); SELECT name, stress FROM parts;",
        )
        assertTrue(sqlOk.success)
        assertTrue(sqlOk.outputText.contains("Shaft"))
        assertTrue(sqlOk.outputText.contains("240.5"))

        // Forbidden ATTACH SQL blocked cleanly
        val sqlBlocked = lab.executeSandboxedSqlQuery("ATTACH DATABASE '/data/data/evil.db' AS evil;")
        assertFalse(sqlBlocked.success)
        assertTrue(sqlBlocked.errorMessage?.contains("Blocked") == true)

        // SSRF Guard blocks loopback and private RFC1918 LAN endpoints
        val localBlocked = lab.inspectApiSandboxRequest("http://127.0.0.1:8080/admin", executeLive = false)
        assertFalse(localBlocked.success)
        assertTrue(localBlocked.errorMessage?.contains("SSRF") == true)

        val lanBlocked = lab.inspectApiSandboxRequest("http://192.168.1.50/router", executeLive = false)
        assertFalse(lanBlocked.success)
        assertTrue(lanBlocked.errorMessage?.contains("SSRF") == true)

        // Public dry-run GET passes SSRF guard
        val publicDryRun = lab.inspectApiSandboxRequest("https://api.openalex.org/works?search=thermodynamics", executeLive = false)
        assertTrue(publicDryRun.success)
        assertTrue(publicDryRun.outputText.contains("SSRF & Production Mutation Guard: Clear"))

        // Sandbox code write + backup + rollback
        val saveV1 = lab.validateAndSaveSandboxCode("thermo_sim.py", "def cycle():\n    return 1\n", explicitApproval = true)
        assertTrue(saveV1.success)
        val saveV2 = lab.validateAndSaveSandboxCode("thermo_sim.py", "def cycle():\n    return 2\n", explicitApproval = true)
        assertTrue(saveV2.success)
        val rollback = lab.rollbackSandboxCode("thermo_sim.py")
        assertTrue(rollback.success)
        val restoredFile = lab.listSandboxFiles().firstOrNull { it.relativePath == "thermo_sim.py" }
        assertNotNull(restoredFile)
        val content = File(context.filesDir, "jarvis_sandbox/thermo_sim.py").readText()
        assertTrue(content.contains("return 1"))
    }

    // Cap #2: Honest Human Counsel
    @Test
    fun `cap 2 - human counsel challenges unrealistic assumptions and states uncertainty`() {
        val counsel = HumanCounselEngine()
        assertTrue(counsel.isCounselRequest("should i put my rent money into guaranteed 100% easy money?"))
        val report = counsel.analyzeCounselSituation(
            situationText = "Should I spend my rent money on an unverified crypto investment promising guaranteed 100% double my cash with no risk?",
            profile = UserProfileMemory(userName = "Boss", school = "MAU Yola", courses = "MEE 201"),
            expenses = listOf(ExpenseItem(id = "e1", title = "Books", amount = 8500.0, category = "Study", dateLabel = "Today")),
            tasks = listOf(TaskItem(id = "t1", title = "MEE 201 Assignment", completed = false))
        )
        val formatted = report.formatReport()
        assertEquals("Financial & Practical", report.domain)
        assertTrue(formatted.contains("Assumptions Worth Challenging Honestly"))
        assertTrue(formatted.contains("Downside Risks"))
        assertTrue(formatted.contains("Uncertainty & Limits"))
    }

    // Cap #3 & #4: Continuous Live Sight, Ambient Sound Gate & Authorized Recording Intelligence
    @Test
    fun `caps 3 and 4 - eyes and ears monitor & recording engine enforce permission gates cleanly`() {
        val context = ctx()
        val monitor = EyesAndEarsMonitor(context)

        // Under default Robolectric test environment without CAMERA permission granted, liveCameraVisionActive stays false
        monitor.setCameraLiveActive(true)
        assertFalse(monitor.status.value.liveCameraVisionActive)
        assertFalse(monitor.canAnalyzeThrottledFrame(nowMillis = 5000L))

        // Ambient sound check without RECORD_AUDIO returns UNKNOWN cleanly without crashing
        val (level, soundMsg) = monitor.measureAmbientSoundOnce()
        assertEquals(AmbientAcousticLevel.UNKNOWN, level)
        assertTrue(soundMsg.contains("Microphone permission"))

        // Recording engine refuses unauthorized background start when permission missing
        val recorder = RecordingIntelligenceEngine(context)
        val (started, recMsg) = recorder.startAudioRecording("Lecture Test")
        assertFalse(started)
        assertTrue(recMsg.contains("Microphone permission"))
        assertNull(recorder.buildAudioAttachmentForAi("nonexistent_id").first)
    }

    // Cap #5: Independent Thinking Council
    @Test
    fun `cap 5 - thinking council synthesizes four distinct roles and dissenting conflicts`() {
        val council = IndependentThinkingCouncil(supabaseAiClient = null)
        val deliberation = council.deliberateLocally(
            topic = "Switch to embedded C++ robotics project vs finish Web dashboard",
            options = listOf("Robotics C++", "Web Dashboard")
        )
        assertEquals(4, deliberation.perspectives.size)
        assertTrue(deliberation.dissentingConflicts.isNotEmpty())
        val md = deliberation.formatReport()
        assertTrue(md.contains("First-Principles Strategist"))
        assertTrue(md.contains("Skeptic / Devil's Advocate"))
        assertTrue(md.contains("Execution Pragmatist"))
        assertTrue(md.contains("Risk, Security & Ethics Auditor"))
        assertTrue(md.contains("Consolidated Recommendation"))
    }

    // Cap #6: Reality Simulation Engine
    @Test
    fun `cap 6 - reality simulation builds multi-branch scenarios with explicit non-certainty disclaimer`() {
        val simEngine = RealitySimulationEngine()
        val result = simEngine.simulateScenario(
            scenarioText = "What happens if I spend 25000 Naira on a new soldering station this budget cycle?",
            monthlyBudgetNaira = 45000.0,
            currentSpentNaira = 28000.0,
            pendingTasksCount = 3
        )
        assertEquals("Financial What-If", result.category)
        assertEquals(3, result.branches.size)
        val formatted = result.formatReport()
        assertTrue(formatted.contains("Estimated Simulation Only"))
        assertTrue(formatted.contains("Best Case"))
        assertTrue(formatted.contains("Most Likely"))
        assertTrue(formatted.contains("Downside Case"))
        assertTrue(formatted.contains("Second-Order Effects"))
    }

    // Cap #7: Self-Healing Engine (Backup, Repair, Degradation Rollback)
    @Test
    fun `cap 7 - self healing snapshots state, resets tripped circuits, and rolls back automatically on degradation`() {
        val context = ctx()
        val permMgr = JarvisPermissionManager(context)
        val secAgent = SecurityAgent(context)
        val execMon = ExecutionMonitor(context, AdaptiveLearningEngine(context))

        // Trip a circuit breaker artificially
        repeat(4) {
            JarvisPerformanceEngine.recordServiceCall("groq", 1200L, success = false, errorDetail = "Timeout test")
        }
        assertTrue(JarvisPerformanceEngine.getCircuitSnapshot().any { it.serviceId.equals("groq", ignoreCase = true) && it.isTripped() })

        val healer = SelfHealingEngine(
            context = context,
            permissionManager = permMgr,
            performanceEngine = JarvisPerformanceEngine,
            executionMonitor = execMon,
            securityAgent = secAgent
        )

        val preDiag = healer.diagnoseHealth()
        assertTrue(preDiag.detectedIssues.any { it.contains("circuit breaker") })

        // Normal safe repair resets tripped circuits
        val repaired = healer.runSafeSelfRepair(rearmWorkManager = false, clearTempCache = true, simulateDegradationForTest = false)
        assertTrue(repaired.repairedOk)
        assertFalse(repaired.rolledBack)
        assertFalse(JarvisPerformanceEngine.getCircuitSnapshot().any { it.serviceId.equals("groq", ignoreCase = true) && it.isTripped() })

        // Re-trip and simulate post-repair health drop -> must trigger automatic rollback
        repeat(4) {
            JarvisPerformanceEngine.recordServiceCall("openrouter", 900L, success = false, errorDetail = "Simulated fault")
        }
        val rolledBackResult = healer.runSafeSelfRepair(rearmWorkManager = false, clearTempCache = false, simulateDegradationForTest = true)
        assertFalse(rolledBackResult.repairedOk)
        assertTrue(rolledBackResult.rolledBack)
        assertTrue(rolledBackResult.summary.contains("rolled back cleanly"))
    }

    // Cap #8: Truth & Verification Engine
    @Test
    fun `cap 8 - truth engine distinguishes verified facts, opinions, offline unverified claims, and conflicting sources`() {
        val context = ctx()
        val kb = ResearchAndKnowledgeEngine(context)
        kb.ingestKnowledge(
            domainSubject = "Thermodynamics",
            topic = "First Law",
            claimText = "Energy is conserved in a closed thermodynamic system.",
            classification = EpistemicClassification.FACT,
            citations = listOf(KnowledgeCitation("MIT OpenCourseWare", "https://ocw.mit.edu/thermo", SourceAuthorityTier.PEER_REVIEWED_OR_SPEC))
        )
        val truth = TruthAndVerificationEngine(kb)

        // Verified local cited fact
        val factRes = truth.verifyClaim("First Law thermodynamics energy", researchBundle = null, isOnline = false)
        assertEquals(ClaimVerificationStatus.VERIFIED_FACT, factRes.status)

        // Opinion statement
        val opinionRes = truth.verifyClaim("I think C++ is better than Python", researchBundle = null, isOnline = false)
        assertEquals(ClaimVerificationStatus.OPINION_OR_VALUE, opinionRes.status)

        // Offline unverified claim
        val offlineRes = truth.verifyClaim("Did ASUU announce strike resumption yesterday?", researchBundle = null, isOnline = false)
        assertEquals(ClaimVerificationStatus.UNVERIFIED_OFFLINE_OR_MISSING, offlineRes.status)
        assertTrue(offlineRes.remainingGaps.contains("Offline right now"))

        // Conflicting snippets across fetched search hits
        val conflictBundle = ResearchBundle(
            query = "claim",
            searchResults = listOf(
                WebSearchResult("Source A", "https://a.example.com", "Official announcement confirmed today.", "", "a.example.com", "General"),
                WebSearchResult("Source B", "https://b.example.com", "The rumor was debunked and proven false.", "", "b.example.com", "General")
            ),
            fetchedSources = emptyList(),
            unavailableSources = emptyList(),
            isAcademicFocus = false,
            searchErrors = emptyList()
        )
        val conflictRes = truth.verifyClaim("Announcement status", researchBundle = conflictBundle, isOnline = true)
        assertEquals(ClaimVerificationStatus.CONFLICTING_SOURCES, conflictRes.status)
        assertTrue(conflictRes.conflictsOrStaleWarnings.isNotEmpty())
    }

    // Cap #9: Attention, Deep Work & Focus Protection
    @Test
    fun `cap 9 - attention engine shields non-vip alerts, passes vip and sos, expires timers, and drains digest`() {
        val context = ctx()
        val focus = AttentionAndFocusEngine(context)
        focus.setVipContacts(listOf("Mummy", "Hod"))
        focus.setFocusProfile(FocusModeProfile.DEEP_STUDY, durationMinutes = 30)

        // Non-VIP deferred silently
        val chatBlocked = focus.evaluateNotificationInterruptibility(
            appName = "WhatsApp",
            sender = "Random Group",
            body = "Check out this meme",
            nowMillis = 1_700_000_000_000L
        )
        assertFalse(chatBlocked.allowImmediateAlert)
        assertFalse(chatBlocked.shouldSpeakAloud)
        assertEquals(1, focus.state.value.suppressedCount)

        // VIP bypasses focus shield
        val vipAllow = focus.evaluateNotificationInterruptibility(
            appName = "Calls",
            sender = "Mummy",
            body = "Call me when free",
            nowMillis = 1_700_000_010_000L
        )
        assertTrue(vipAllow.allowImmediateAlert)

        // Emergency bypasses focus shield
        val sosAllow = focus.evaluateNotificationInterruptibility(
            appName = "SMS",
            sender = "Campus Alert",
            body = "Urgent emergency evacuation notice",
            nowMillis = 1_700_000_020_000L
        )
        assertTrue(sosAllow.allowImmediateAlert)

        // Drain post-focus digest
        val digest = focus.drainSuppressedDigestSummary()
        assertTrue(digest.contains("Random Group"))
        assertEquals(0, focus.state.value.suppressedCount)

        // Timer expiry restores Normal mode
        val farFuture = System.currentTimeMillis() + 60 * 60_000L
        assertTrue(focus.checkTimerExpiry(nowMillis = farFuture))
        assertEquals(FocusModeProfile.NORMAL, focus.state.value.profile)
    }

    // Cap #10: Strategic Long-Horizon Foresight
    @Test
    fun `cap 10 - strategic foresight builds multi-horizon trajectory matrix`() {
        val foresight = StrategicForesightEngine()
        val report = foresight.synthesizeLongHorizon(
            focusArea = "200L Mechanical Engineering Semester",
            expenses = listOf(ExpenseItem("1", "Print", 12000.0, "Academic", "Today")),
            monthlyBudget = 50000.0,
            tasks = listOf(TaskItem("t1", "Finish MEE 203", completed = true), TaskItem("t2", "Lab Report", completed = false)),
            sleepLogs = listOf(
                HealthSleepLog(
                    id = "s1",
                    sleepStartLabel = "23:30",
                    wakeLabel = "06:00",
                    durationHours = 6.5,
                    wellnessNote = "Fair",
                    dateLabel = "Today"
                )
            ),
            examAveragePercent = 74
        )
        val out = report.formatReport()
        assertEquals(3, report.scenarios.size)
        assertTrue(out.contains("Exam Avg: 74%"))
        assertTrue(out.contains("Budget Burn: 24%"))
        assertTrue(out.contains("Disruption Risk"))
    }

    // Caps #11 & #12: Adaptive Interaction + Humour Sensitivity Lock
    @Test
    fun `caps 11 and 12 - adaptive interaction locks humour on distress, grief, or exam stress`() {
        // Distress / grief / exam failure -> strictly zero wit & serious voice delivery
        val grief = AdaptiveInteractionEngine.evaluateInteractionContext("My close friend passed away and I failed exam prep, shut up you are useless")
        assertTrue(grief.sensitivityLocked)
        assertEquals(AdaptiveToneProfile.URGENT_SERIOUS, grief.toneProfile)
        assertEquals(SpeechProsodyPlanner.VocalDeliveryMode.SERIOUS_URGENT, grief.deliveryMode)
        assertFalse(AdaptiveInteractionEngine.isHumourSafe("I passed away? No, my uncle died today"))
        assertNull(JarvisPersonalityEngine.handleProvocation("you are stupid, my mom is in the hospital emergency"))

        // Light casual provocation without crisis -> playful dry wit stays enabled
        val playful = AdaptiveInteractionEngine.evaluateInteractionContext("Haha buddy roast me lightly")
        assertFalse(playful.sensitivityLocked)
        assertTrue(AdaptiveInteractionEngine.isHumourSafe("Haha you be mumu", sensitivityLocked = false))
        assertNotNull(JarvisPersonalityEngine.handleProvocation("you be mumu"))
    }

    // Cap #13: Human-Like Expressive Voice Delivery (Prosody Planner)
    @Test
    fun `cap 13 - speech prosody strips raw ssml tags, expands abbreviations, and modulates contours`() {
        val cleaned = SpeechProsodyPlanner.applyLabiodentalAndDictionClarity(
            "<speak>Turn on <prosody rate='fast'>BT</prosody> and SQL API check — e.g. DND status</speak>"
        )
        assertFalse(cleaned.contains("<speak>"))
        assertFalse(cleaned.contains("<prosody"))
        assertTrue(cleaned.contains("Bluetooth"))
        assertTrue(cleaned.contains("S Q L"))
        assertTrue(cleaned.contains("A P I"))
        assertTrue(cleaned.contains("Do Not Disturb"))

        val segments = SpeechProsodyPlanner.planSegments(
            "Hmm, should we run it? Wait! \"Carnot efficiency\" matters.",
            deliveryMode = SpeechProsodyPlanner.VocalDeliveryMode.WARM_COUNSEL
        )
        assertTrue(segments.size >= 3)
        assertTrue(segments.any { it.contourLabel == "RISING_QUESTION" && it.pitchMultiplier > 1.0f })
        assertTrue(segments.any { it.pauseAfterMs >= 200L })
    }

    // Cap #14: Future Event Intelligence Watchlist
    @Test
    fun `cap 14 - future event watchlist persists probabilities and widens uncertainty offline`() = runBlocking {
        val context = ctx()
        val engine = FutureEventIntelligenceEngine(context, webAgent = null)
        val watch = engine.addFutureWatch(
            title = "MAU Exam Timetable Publication",
            conditionToWatch = "Official timetable PDF released",
            initialProbabilityPercent = 60,
            uncertaintyMarginPercent = 15,
            alertThresholdPercent = 80
        )
        assertEquals(1, engine.watches.value.size)

        // When offline/webAgent null, probability stays honest & unguessed
        val (updated, msg) = engine.refreshWatchWithLiveEvidence(watch.id)
        assertNotNull(updated)
        assertEquals(60, updated!!.currentProbabilityPercent)
        assertTrue(msg.contains("offline"))
    }

    // Cap #15: Digital World Navigator
    @Test
    fun `cap 15 - digital navigator compares pages, gates checkouts, and blocks captcha bypass`() {
        val context = ctx()
        val nav = DigitalWorldNavigatorEngine(context)

        val bookmark = nav.saveBookmark("NIST Thermophysical Tables", "https://webbook.nist.gov/chemistry/", "Engineering")
        assertTrue(nav.bookmarks.value.any { it.id == bookmark.id })

        nav.addToComparison("Option A", "https://example.org/a", "₦15,000 fee, verified org")
        nav.addToComparison("Option B", "http://192.168.0.1/login", "Suspicious raw IP")
        val md = nav.buildStructuredComparisonMarkdown()
        assertTrue(md.contains("Side-by-Side Web Comparison (2 option(s))"))
        assertTrue(md.contains("Option A"))

        // Mandatory refusal for CAPTCHA / login bypass
        val captchaGate = nav.evaluateGuidedWebAction("bypass recaptcha and login", "https://portal.example.com", "captcha token")
        assertEquals("BLOCKED_POLICY", captchaGate.actionType)
        assertNotNull(captchaGate.blockedReason)

        // Safe form requires explicit user confirmation
        val normalCheckout = nav.evaluateGuidedWebAction("checkout application form", "https://scholarship.edu.ng/apply", "Name & Email")
        assertEquals("CHECKOUT_PAYMENT", normalCheckout.actionType)
        assertTrue(normalCheckout.requiresExplicitConfirm)
        assertNull(normalCheckout.blockedReason)
    }

    // Cap #16: Personal Knowledge Universe
    @Test
    fun `cap 16 - knowledge universe links notes, knowledge, and lab entries and flags knowledge gaps`() {
        val universe = PersonalKnowledgeUniverse()
        val nodes = universe.buildUnifiedGraph(
            notes = listOf(
                NoteItem(
                    id = "n1",
                    title = "Carnot Cycle Notes",
                    content = "Efficiency eta = 1 - Tc/Th for reversible heat engines",
                    courseCode = "MEE 201"
                )
            ),
            pdfs = emptyList(),
            memories = emptyList(),
            knowledgeEntries = emptyList(),
            experimentalFindings = emptyList()
        )
        assertEquals(1, nodes.size)

        val hit = universe.semanticSearchUniverse("Carnot heat engine efficiency", nodes)
        assertTrue(hit.matchedNodes.isNotEmpty())
        assertEquals("Carnot Cycle Notes", hit.matchedNodes.first().title)

        val miss = universe.semanticSearchUniverse("Quantum chromodynamics lattice gauge", nodes)
        assertTrue(miss.matchedNodes.isEmpty())
        assertTrue(miss.detectedKnowledgeGaps.isNotEmpty())
    }

    // Cap #17: Opportunity Intelligence
    @Test
    fun `cap 17 - opportunity engine refuses inventing links offline and flags risky domains`() = runBlocking {
        val context = ctx()
        val secAgent = SecurityAgent(context)
        val secInspector = SecurityIntelligenceInspector(context, secAgent)
        val opps = OpportunityIntelligenceEngine(context, webAgent = null, securityInspector = secInspector)

        // Offline refusal (never invents URLs)
        val (offlineList, offlineErr) = opps.discoverVerifiedOpportunities("engineering scholarship", null)
        assertTrue(offlineList.isEmpty())
        assertNotNull(offlineErr)

        // Credible scholarship vs risky phishing link scoring
        val legit = opps.evaluateAndTrackSearchResult(
            WebSearchResult(
                title = "Federal Undergraduate STEM Engineering Scholarship 2026",
                url = "https://education.gov.ng/stem-grant",
                snippet = "Deadline: October 15, 2026 for 200L Mechanical Engineering undergraduates in Nigeria.",
                domain = "education.gov.ng",
                authorityTier = "Official / Reference"
            ),
            profile = null
        )
        val risky = opps.evaluateAndTrackSearchResult(
            WebSearchResult(
                title = "Free Grant Payout Verify Bank",
                url = "http://bit.ly/free-grant-bvn",
                snippet = "Enter BVN now",
                domain = "bit.ly",
                authorityTier = "General Web"
            ),
            profile = null
        )
        assertEquals("Scholarship", legit.category)
        assertTrue(legit.fitScorePercent > risky.fitScorePercent)
        assertNull(legit.credibilityWarning)
        assertNotNull(risky.credibilityWarning)
    }

    // Cap #18: Extended Security & Phishing Guard
    @Test
    fun `cap 18 - phishing analyzer detects credential redirect, punycode, typosquatting, raw ip, and double extensions`() {
        assertEquals("HIGH", SecurityPhishingAnalyzer.analyzeUrl("https://google.com@evil-login.com/auth").riskLevel)
        assertEquals("HIGH", SecurityPhishingAnalyzer.analyzeUrl("http://192.168.4.12/verify-bank").riskLevel)
        assertEquals("HIGH", SecurityPhishingAnalyzer.analyzeUrl("https://g00gle-security.com/reset").riskLevel)
        assertEquals("HIGH", SecurityPhishingAnalyzer.analyzeUrl("https://files.example.org/receipt.pdf.apk").riskLevel)
        assertEquals("MEDIUM", SecurityPhishingAnalyzer.analyzeUrl("https://xn--pypal-4ve.com").riskLevel)
        assertEquals("LOW", SecurityPhishingAnalyzer.analyzeUrl("https://developer.android.com/jetpack").riskLevel)
    }

    // Cap #19: Autonomous Learning & Experimentation Lab
    @Test
    fun `cap 19 - autonomous learning lab records confirmed sandbox findings and failed hypotheses separately`() = runBlocking {
        val context = ctx()
        val kb = ResearchAndKnowledgeEngine(context)
        val sim = SimulationLabEngine(context)
        val labEngine = AutonomousLearningLabEngine(context, webAgent = null, simulationLab = sim, knowledgeEngine = kb)

        val validRun = labEngine.runInvestigation(
            subject = "Reynolds Number Pipe Flow",
            questionOrFormula = "rho = 1000; v = 2; d = 0.05; mu = 0.001; re = rho * v * d / mu",
            allowWebLookup = false
        )
        assertTrue(validRun.confirmedFindings.isNotEmpty())
        assertTrue(validRun.teachBackSummary.contains("100000"))

        val failedRun = labEngine.runInvestigation(
            subject = "Unverified Speculation",
            questionOrFormula = "What will gold cost on Mars in 2099?",
            allowWebLookup = false
        )
        assertEquals("NEEDS_SOURCES", failedRun.status)
        assertTrue(failedRun.failedHypotheses.isNotEmpty())
    }

    // Cap #20: Human Interaction Intelligence (Commitments, Briefs, Negotiation)
    @Test
    fun `cap 20 - interaction engine extracts commitments, builds pre-meeting briefs, and maintains non-impersonation rule`() {
        val context = ctx()
        val memMgr = JarvisMemoryManager.getInstance(context)
        val engine = HumanInteractionIntelligenceEngine()

        val notifs = listOf(
            InboxNotification(
                id = "n1",
                appName = "WhatsApp",
                senderName = "Dr. Bello",
                body = "Please send the MEE 201 Thermodynamics lab PDF by Friday."
            )
        )
        val extracted = engine.extractCommitmentsFromNotifications(notifs)
        assertEquals(1, extracted.size)
        assertEquals(1, engine.commitments.value.size)

        val brief = engine.buildPreMeetingBrief("Dr. Bello", "MEE 201 lab review", notifs, memMgr)
        val briefText = brief.formatBrief()
        assertTrue(briefText.contains("Dr. Bello"))
        assertTrue(briefText.contains("respectful formal salutation"))
        assertTrue(briefText.contains("never impersonates you"))

        val strat = engine.buildNegotiationStrategy("Laptop repair quote", "Fair warranty + capped price")
        assertTrue(strat.contains("BATNA"))
        assertTrue(strat.contains("Approval Rule"))
    }

    // Universal Device Connectivity & FileProvider Bluetooth/Xender Share
    @Test
    fun `universal connectivity - bluetooth diagnostics, permission gates, and fileprovider sharing work honestly`() {
        val context = ctx()
        val mgr = PhoneControlManager(context)

        val diag = mgr.diagnoseBluetoothStatus()
        assertTrue(diag.contains("Universal Device Connectivity"))

        // Missing file cleanly returns failure rather than crashing or spoofing share
        val missingShare = mgr.shareFilesViaBluetoothOrNearbyVerified(listOf("/nonexistent/fake.pdf"), "Bluetooth")
        assertFalse(missingShare.success)

        // Existing file inside app filesDir generates FileProvider share intent result
        val notesDir = File(context.filesDir, "jarvis_notes").apply { mkdirs() }
        val testFile = File(notesDir, "bt_share_test.txt").apply { writeText("Hello Bluetooth Transfer") }
        val shareAttempt = mgr.shareFilesViaBluetoothOrNearbyVerified(listOf(testFile.absolutePath), "Bluetooth")
        // Verify we invoked FileProvider cleanly (succeeds if test Robolectric resolves chooser, or fails gracefully with ACTIVITY_NOT_FOUND)
        assertTrue(shareAttempt.toolName == "FILE_SHARE")
    }
}
