package com.example

import com.example.data.JarvisQuizBank
import com.example.model.ExpenseItem
import com.example.model.TimetableEntry
import com.example.viewmodel.JarvisCallButlerEngine
import com.example.viewmodel.JarvisIntentParser
import com.example.viewmodel.JarvisMoneyParser
import com.example.viewmodel.JarvisSecurityScanner
import com.example.viewmodel.JarvisTalkPolicy
import com.example.viewmodel.JarvisWatcherClassifier
import com.example.viewmodel.JarvisWeatherAdvisor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class JarvisCoreLogicTest {

    @Before
    fun setUp() {
        JarvisCallButlerEngine.resetForTest()
    }

    @Test
    fun `smart talk policy keeps media tasks silent and recognizes standby`() {
        assertTrue(JarvisTalkPolicy.isSilentTaskCommand("next song"))
        assertTrue(JarvisTalkPolicy.isSilentTaskCommand("volume up"))
        assertFalse(JarvisTalkPolicy.isSilentTaskCommand("explain first law of thermodynamics"))
        assertTrue(JarvisTalkPolicy.isStandbyDismissal("no, you can go"))
        assertEquals("Done, Boss. Done. Anything else?", JarvisTalkPolicy.formatTaskReply("Done, Boss.", 1, appendAnythingElse = true))
    }

    @Test
    fun `watcher classifier ignores memes and captures class by 4 with 2h and 1h alerts`() {
        val meme = JarvisWatcherClassifier.classify("Class Group", "Hahaha lol sticker cruise chai!")
        assertFalse(meme.isImportant)

        val classMsg = JarvisWatcherClassifier.classify("Ghee", "We get class by 4 at SEET hall")
        assertTrue(classMsg.isImportant)
        assertEquals("Class", classMsg.category)
        assertEquals(16, classMsg.extractedHour24)
        assertTrue(classMsg.twoHourReminderText!!.contains("2 PM"))
        assertTrue(classMsg.oneHourReminderText!!.contains("3 PM"))

        val assignMsg = JarvisWatcherClassifier.classify("Rep", "MEE 202 assignment submission deadline Friday")
        assertTrue(assignMsg.isImportant)
        assertEquals("Assignment", assignMsg.category)
    }

    @Test
    fun `money parser handles naira k-shorthand and excludes income from spent`() {
        val opayDebit = JarvisMoneyParser.parseTransaction("OPay Debit Alert: Transfer of ₦4,500 for rice and stew", "OPay")
        assertNotNull(opayDebit)
        assertEquals(4500.0, opayDebit!!.amount, 0.01)
        assertEquals("Food", opayDebit.category)

        val kSpend = JarvisMoneyParser.parseTransaction("I spent 2.5k on transport keke to MAU", "Manual")
        assertNotNull(kSpend)
        assertEquals(2500.0, kSpend!!.amount, 0.01)
        assertEquals("Transport", kSpend.category)

        val income = ExpenseItem("i1", "Allowance Credit", 20000.0, "Income", "Today")
        assertEquals(7000.0, JarvisMoneyParser.calculateMonthlySpent(listOf(opayDebit, kSpend, income)), 0.01)
    }

    @Test
    fun `security scanner catches phishing and clears legitimate school messages`() {
        val scam = JarvisSecurityScanner.scanText("Urgent: verify your BVN and OTP at http://bank-ng.xyz/login now!")
        assertTrue(scam.isSuspicious)

        val safe = JarvisSecurityScanner.scanText("Dr. Bello: MEE 201 tutorial holds 2pm in Engineering Block B.")
        assertFalse(safe.isSuspicious)
    }

    @Test
    fun `call butler silences first two class calls and lets third urgent call through`() {
        val cal = Calendar.getInstance()
        val today = SimpleDateFormat("EEEE", Locale.US).format(cal.time)
        val timeStr = SimpleDateFormat("h:mm a", Locale.US).format(cal.time)

        val tt = listOf(TimetableEntry(courseCode = "MEE 201", dayOfWeek = today, timeLabel = timeStr, venue = "SEET"))

        val d1 = JarvisCallButlerEngine.evaluateIncomingCall("Ghee", tt, butlerEnabled = true, nowMillis = cal.timeInMillis)
        assertTrue(d1.shouldAutoReject)
        assertFalse(d1.isUrgentEscalation)
        assertEquals(1, d1.callCountInWindow)

        val d2 = JarvisCallButlerEngine.evaluateIncomingCall("Ghee", tt, butlerEnabled = true, nowMillis = cal.timeInMillis + 60_000)
        assertTrue(d2.shouldAutoReject)
        assertEquals(2, d2.callCountInWindow)

        val d3 = JarvisCallButlerEngine.evaluateIncomingCall("Ghee", tt, butlerEnabled = true, nowMillis = cal.timeInMillis + 120_000)
        assertFalse(d3.shouldAutoReject)
        assertTrue(d3.isUrgentEscalation)
        assertEquals(3, d3.callCountInWindow)
    }

    @Test
    fun `weather advisor combines forecast and today timetable`() {
        val tt = listOf(TimetableEntry(courseCode = "MEE 202", dayOfWeek = "Monday", timeLabel = "4:00 PM", venue = "LT 1"))
        val advice = JarvisWeatherAdvisor.buildAdvice("Yola: 27°C Rain showers", tt, "Monday")
        assertTrue(advice.contains("umbrella", ignoreCase = true))
        assertTrue(advice.contains("MEE 202"))
    }

    @Test
    fun `intent parser extracts contacts cbt counts and share channels`() {
        assertEquals("Charity", JarvisIntentParser.parseContactLookupQuery("Find Charity number"))
        assertNull(JarvisIntentParser.parseContactLookupQuery("Tell me a joke"))
        assertEquals(10, JarvisIntentParser.parseCbtQuestionCount("set mock exam for mee 201 10 questions"))
        assertEquals(20, JarvisIntentParser.parseCbtQuestionCount("20 question cbt"))
        assertEquals(30, JarvisIntentParser.parseCbtQuestionCount("thirty questions please"))
        assertEquals("com.whatsapp", JarvisIntentParser.parseShareTargetChannel("send file via whatsapp"))
        assertEquals("cn.xender", JarvisIntentParser.parseShareTargetChannel("send pdf using xender"))
    }

    @Test
    fun `quiz bank supports 10 20 and 30 questions plus 7 day study plan`() {
        val (_, q10) = JarvisQuizBank.getQuestionsForCourse("MEE 201", 10)
        val (_, q20) = JarvisQuizBank.getQuestionsForCourse("MEE 202", 20)
        val (_, q30) = JarvisQuizBank.getQuestionsForCourse("MEE 203", 30)

        assertEquals(10, q10.size)
        assertEquals(20, q20.size)
        assertEquals(30, q30.size)

        val plan = JarvisQuizBank.buildStudyPlan("MEE 201", 7)
        assertTrue(plan.contains("Chapters 1 & 2"))
        assertTrue(plan.contains("MEE 201"))
    }

    @Test
    fun `multi task parser splits chained commands without splitting study questions`() {
        val chained = com.example.viewmodel.JarvisMultiTaskParser.splitCompoundCommands(
            "turn on flashlight and open whatsapp and call Michael"
        )
        assertEquals(3, chained.size)
        assertEquals("turn on flashlight", chained[0])
        assertEquals("open whatsapp", chained[1])
        assertEquals("call Michael", chained[2])

        val studyQuestion = com.example.viewmodel.JarvisMultiTaskParser.splitCompoundCommands(
            "explain first and second law of thermodynamics"
        )
        assertEquals(1, studyQuestion.size)
    }

    @Test
    fun `personality engine handles provocation with zero anger and picks human reactions`() {
        val comedy = com.example.viewmodel.JarvisPersonalityEngine.handleProvocation("You are stupid and useless AI")
        assertNotNull(comedy)
        assertTrue(comedy!!.contains("Hold on") && comedy.contains("Hahaha"))

        assertNull(com.example.viewmodel.JarvisPersonalityEngine.handleProvocation("Explain Carnot cycle"))

        val casual = com.example.viewmodel.JarvisPersonalityEngine.pickHumanReaction(
            "sup bro",
            com.example.model.JarvisMode.JIST
        )
        assertTrue("Expected default address Sir, got: $casual", casual.contains("Hey Sir"))

        val customAddr = com.example.viewmodel.JarvisPersonalityEngine.pickHumanReaction(
            "sup bro",
            com.example.model.JarvisMode.JIST,
            preferredAddress = "Commander"
        )
        assertTrue("Expected custom address Commander, got: $customAddr", customAddr.contains("Hey Commander"))

        val study = com.example.viewmodel.JarvisPersonalityEngine.pickHumanReaction(
            "solve MEE 201 problem",
            com.example.model.JarvisMode.STUDY
        )
        assertTrue(study.contains("Let me take a look"))

        val pain = com.example.viewmodel.JarvisPersonalityEngine.pickHumanReaction(
            "I feel sick, my head hurts",
            com.example.model.JarvisMode.NORMAL
        )
        assertTrue(pain.contains("Sorry to hear that"))

        val praise = com.example.viewmodel.JarvisPersonalityEngine.pickHumanReaction(
            "I passed my Thermodynamics test!",
            com.example.model.JarvisMode.NORMAL
        )
        assertTrue(praise.contains("Nice work"))
    }

    @Test
    fun `speech sanitizer removes emojis urls stage directions and studio tags`() {
        val raw = "Sup my ghee 🤪😁! *chuckles softly* Check https://mau.edu.ng/news for **updates**.\n[STUDIO_IMG:/data/local/tmp/card.png]"
        val clean = com.example.hardware.JarvisSpeechManager.sanitizeForSpeech(raw)
        assertFalse(clean.contains("🤪"))
        assertFalse(clean.contains("😁"))
        assertFalse(clean.contains("chuckles"))
        assertFalse(clean.contains("https://"))
        assertFalse(clean.contains("STUDIO_IMG"))
        assertTrue(clean.contains("link available on screen"))
        assertTrue(clean.contains("updates"))
    }

    @Test
    fun `research classifier distinguishes online research image generation refinement and cards`() {
        assertTrue(com.example.viewmodel.JarvisResearchClassifier.needsOnlineResearch("Search online for latest thermodynamic turbine developments"))
        assertTrue(com.example.viewmodel.JarvisResearchClassifier.needsOnlineResearch("What is the latest BTC price today"))
        assertFalse(com.example.viewmodel.JarvisResearchClassifier.needsOnlineResearch("Turn on flashlight"))

        assertTrue(com.example.viewmodel.JarvisResearchClassifier.isImageGenRequest("Generate an AI image of a futuristic workshop"))
        assertFalse(com.example.viewmodel.JarvisResearchClassifier.isImageGenRequest("Explain entropy generation"))

        assertTrue(com.example.viewmodel.JarvisResearchClassifier.isImageRefineRequest("Refine this image with golden sunset lighting"))
        assertFalse(com.example.viewmodel.JarvisResearchClassifier.isImageRefineRequest("Refine my thermodynamics essay"))

        assertTrue(com.example.viewmodel.JarvisResearchClassifier.isGraphicCardRequest("Design a birthday card for Elijah"))
        assertTrue(com.example.viewmodel.JarvisResearchClassifier.isGraphicCardRequest("Create an engineering blueprint card for Carnot cycle"))
    }

    @Test
    fun `autopilot turns off idle locked data, unused bluetooth, wifi and torch without killing active traffic`() {
        val base = com.example.viewmodel.AutopilotSnapshot(
            nowMillis = System.currentTimeMillis(),
            batteryPercent = 80,
            isScreenInteractive = false,
            isDeviceLocked = true,
            activePackageName = "LockScreen",
            networkConnected = true,
            mobileDataEnabled = true,
            wifiEnabled = true,
            wifiConnected = false,
            bluetoothEnabled = true,
            bluetoothDeviceConnected = false,
            torchOn = true,
            hotspotOn = true,
            bytesDeltaSinceLastCheck = 512L,
            tempOnlineDataActive = false,
            tempDataIdleSeconds = 0L,
            idleDurationSeconds = 320L,
            autopilotEnabled = true,
            autoOffIdleDataEnabled = true,
            autoOffUnusedRadiosEnabled = true,
            classSilentEnabled = true,
            lastAutoSilentCourse = null,
            timetableEntries = emptyList()
        )
        val idleDecision = com.example.viewmodel.JarvisAutopilotEngine.evaluate(base)
        assertTrue(idleDecision.turnOffMobileData)
        assertTrue(idleDecision.turnOffWifi)
        assertTrue(idleDecision.turnOffBluetooth)
        assertTrue(idleDecision.turnOffTorch)
        assertTrue(idleDecision.turnOffHotspot)
        assertTrue(idleDecision.actionLogs.isNotEmpty())

        // Active download + connected Bluetooth audio -> must NOT shut off data or Bluetooth
        val activeDecision = com.example.viewmodel.JarvisAutopilotEngine.evaluate(
            base.copy(
                bytesDeltaSinceLastCheck = 500_000L,
                bluetoothDeviceConnected = true,
                wifiConnected = true
            )
        )
        assertFalse(activeDecision.turnOffMobileData)
        assertFalse(activeDecision.turnOffBluetooth)
        assertFalse(activeDecision.turnOffWifi)
        assertFalse(activeDecision.turnOffHotspot)
        assertTrue(activeDecision.turnOffTorch)
    }

    @Test
    fun `autopilot temp research data shutoff and offline navigation classification`() {
        val tempDone = com.example.viewmodel.JarvisAutopilotEngine.evaluate(
            com.example.viewmodel.AutopilotSnapshot(
                nowMillis = System.currentTimeMillis(),
                batteryPercent = 12,
                isScreenInteractive = true,
                isDeviceLocked = false,
                activePackageName = "JARVIS",
                networkConnected = true,
                mobileDataEnabled = true,
                wifiEnabled = false,
                wifiConnected = false,
                bluetoothEnabled = false,
                bluetoothDeviceConnected = false,
                torchOn = false,
                hotspotOn = false,
                bytesDeltaSinceLastCheck = 0L,
                tempOnlineDataActive = true,
                tempDataIdleSeconds = 60L,
                idleDurationSeconds = 0L,
                autopilotEnabled = true,
                autoOffIdleDataEnabled = true,
                autoOffUnusedRadiosEnabled = true,
                classSilentEnabled = false,
                lastAutoSilentCourse = null,
                timetableEntries = emptyList()
            )
        )
        assertTrue(tempDone.turnOffMobileData)
        assertNotNull(tempDone.lowBatteryWarning)

        assertEquals("back", com.example.viewmodel.JarvisAutopilotEngine.isSystemNavigationCommand("jarvis go back"))
        assertEquals("home", com.example.viewmodel.JarvisAutopilotEngine.isSystemNavigationCommand("go to home screen"))
        assertEquals("recents", com.example.viewmodel.JarvisAutopilotEngine.isSystemNavigationCommand("open recent apps"))
        assertNull(com.example.viewmodel.JarvisAutopilotEngine.isSystemNavigationCommand("explain bernoulli"))

        assertTrue(com.example.viewmodel.JarvisAutopilotEngine.requiresInternetConnection("search latest fuel price"))
        assertFalse(com.example.viewmodel.JarvisAutopilotEngine.requiresInternetConnection("turn on flashlight"))
    }

    @Test
    fun `offline brain answers mechanical engineering screen text and greetings offline`() {
        val thermo = com.example.viewmodel.JarvisOfflineBrain.buildReply("Explain Carnot cycle and first law")
        assertTrue(thermo.contains("Carnot") || thermo.contains("Q - W"))

        val screen = com.example.viewmodel.JarvisOfflineBrain.buildReply(
            userText = "what is on my screen",
            visibleScreenText = "MEE 201 Assignment 3\nCalculate thermal efficiency"
        )
        assertTrue(screen.contains("MEE 201 Assignment 3"))

        val sup = com.example.viewmodel.JarvisOfflineBrain.buildReply("sup my friend")
        assertTrue(sup.contains("Hey") && sup.contains("Offline Mode"))
    }
}
