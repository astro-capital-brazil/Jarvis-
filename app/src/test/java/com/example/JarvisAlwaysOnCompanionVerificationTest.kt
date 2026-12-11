package com.example

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisVaultRepository
import com.example.hardware.JarvisUnlockReceiver
import com.example.hardware.PhoneControlManager
import com.example.intelligence.CentralJarvisBrain
import com.example.intelligence.GoodMorningIntelligenceEngine
import com.example.intelligence.GlobalHistoryStore
import com.example.intelligence.IntelligenceSurface
import com.example.intelligence.ManagementScreenIntelligenceEngine
import com.example.intelligence.NotificationPriorityEngine
import com.example.intelligence.NotificationPriorityTier
import com.example.intelligence.ScheduleAndCalendarEngine
import com.example.model.JarvisSettingsState
import com.example.model.TimetableEntry
import com.example.viewmodel.JarvisCommandBus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisAlwaysOnCompanionVerificationTest {

    @Before
    fun setUp() {
        NotificationPriorityEngine.clearDedupHistoryForTests()
        JarvisUnlockReceiver.onDeviceUnlockedCallback = null
        JarvisCommandBus.isUiActive = false
    }

    @After
    fun tearDown() {
        NotificationPriorityEngine.clearDedupHistoryForTests()
        JarvisUnlockReceiver.onDeviceUnlockedCallback = null
        JarvisCommandBus.isUiActive = false
    }

    @Test
    fun `notification priority announces all important phone apps even when silentHudEnabled is true and suppresses spam`() {
        val settings = JarvisSettingsState(
            preferredAddress = "Chief",
            silentHudEnabled = true,
            suppressMediaPlaybackSpam = true,
            suppressChargerSpam = true,
            quietHoursEnabled = false
        )

        // 1. Ongoing incoming phone call must STILL be announced aloud (CRITICAL)
        val callResult = NotificationPriorityEngine.classifyAndEvaluate(
            packageName = "com.google.android.dialer",
            appName = "Phone",
            title = "Alex Mercer",
            body = "Incoming call",
            category = Notification.CATEGORY_CALL,
            isOngoing = true,
            isCall = true,
            isMissedCall = false,
            isEmail = false,
            isUrgentWatcher = false,
            isScam = false,
            settings = settings,
            nowMillis = 1_000_000L
        )
        assertEquals(NotificationPriorityTier.CRITICAL, callResult.tier)
        assertTrue(callResult.shouldSpeakAloud)
        assertTrue(callResult.naturalAnnouncement.contains("Alex Mercer"))

        // 2. Gmail email arrives -> HIGH + spoken aloud
        val emailResult = NotificationPriorityEngine.classifyAndEvaluate(
            packageName = "com.google.android.gm",
            appName = "Gmail",
            title = "Dr. Bello",
            body = "MEE 201 Lab Report submission deadline moved to Friday",
            category = Notification.CATEGORY_EMAIL,
            isOngoing = false,
            isCall = false,
            isMissedCall = false,
            isEmail = true,
            isUrgentWatcher = false,
            isScam = false,
            settings = settings,
            nowMillis = 2_000_000L
        )
        assertEquals(NotificationPriorityTier.HIGH, emailResult.tier)
        assertTrue(emailResult.shouldSpeakAloud)

        // 3. SMS / Bank transfer alert -> HIGH + spoken aloud
        val bankResult = NotificationPriorityEngine.classifyAndEvaluate(
            packageName = "com.opay.customer",
            appName = "OPay",
            title = "Debit Alert",
            body = "You transferred ₦5,000 to John Doe successfully.",
            category = Notification.CATEGORY_MESSAGE,
            isOngoing = false,
            isCall = false,
            isMissedCall = false,
            isEmail = false,
            isUrgentWatcher = false,
            isScam = false,
            settings = settings,
            nowMillis = 3_000_000L
        )
        assertEquals(NotificationPriorityTier.HIGH, bankResult.tier)
        assertTrue(bankResult.shouldSpeakAloud)

        // 4. WhatsApp direct message -> HIGH + spoken aloud
        val whatsappResult = NotificationPriorityEngine.classifyAndEvaluate(
            packageName = "com.whatsapp",
            appName = "WhatsApp",
            title = "Imam",
            body = "Where are you right now?",
            category = Notification.CATEGORY_MESSAGE,
            isOngoing = false,
            isCall = false,
            isMissedCall = false,
            isEmail = false,
            isUrgentWatcher = false,
            isScam = false,
            settings = settings,
            nowMillis = 4_000_000L
        )
        assertEquals(NotificationPriorityTier.HIGH, whatsappResult.tier)
        assertTrue(whatsappResult.shouldSpeakAloud)

        // 5. Low-priority promo / spam must NOT speak aloud
        val promoResult = NotificationPriorityEngine.classifyAndEvaluate(
            packageName = "com.jumia.android",
            appName = "Jumia",
            title = "Flash Sale Promo!",
            body = "50% discount newsletter today — click to unsubscribe",
            category = Notification.CATEGORY_PROMO,
            isOngoing = false,
            isCall = false,
            isMissedCall = false,
            isEmail = false,
            isUrgentWatcher = false,
            isScam = false,
            settings = settings,
            nowMillis = 5_000_000L
        )
        assertEquals(NotificationPriorityTier.LOW, promoResult.tier)
        assertFalse(promoResult.shouldSpeakAloud)

        // 6. Ongoing non-call background service & media transport controls are SILENT
        val ongoingDownload = NotificationPriorityEngine.classifyAndEvaluate(
            packageName = "com.example.updater",
            appName = "Updater",
            title = "Syncing files",
            body = "45% downloaded",
            category = Notification.CATEGORY_PROGRESS,
            isOngoing = true,
            isCall = false,
            isMissedCall = false,
            isEmail = false,
            isUrgentWatcher = false,
            isScam = false,
            settings = settings,
            nowMillis = 6_000_000L
        )
        assertEquals(NotificationPriorityTier.SILENT, ongoingDownload.tier)
        assertFalse(ongoingDownload.shouldSpeakAloud)

        // 7. Under Do Not Disturb, HIGH emails mute while CRITICAL calls still announce
        val dndEmail = NotificationPriorityEngine.classifyAndEvaluate(
            packageName = "com.google.android.gm",
            appName = "Gmail",
            title = "Department Notice",
            body = "New schedule attached",
            category = Notification.CATEGORY_EMAIL,
            isOngoing = false,
            isCall = false,
            isMissedCall = false,
            isEmail = true,
            isUrgentWatcher = false,
            isScam = false,
            settings = settings,
            dndFilter = NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            nowMillis = 7_000_000L
        )
        assertFalse(dndEmail.shouldSpeakAloud)
    }

    @Test
    fun `screen captured schedules fire 60 30 15 10 5 minute reminders and auto delete after expiry`() {
        // Anchor to Monday 08:00 AM
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 7) // Monday
            set(Calendar.HOUR_OF_DAY, 8)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val mondayMorningMs = cal.timeInMillis

        val captured = ScheduleAndCalendarEngine.parseScreenCapturedSchedules(
            rawText = "Monday 10:00 AM - 12:00 PM MEE 201 Thermodynamics Lecture @ Hall B",
            userId = "u_test",
            nowMillis = mondayMorningMs
        )
        assertTrue(captured.isNotEmpty())
        val autoEntry = captured.first()
        assertTrue("Expected positive expiry timestamp for screen-captured schedule", autoEntry.expiresAtMillis > mondayMorningMs)

        // Add one permanent manual weekly entry (expiresAtMillis == 0L)
        val permanentEntry = TimetableEntry(
            id = "perm_1",
            userId = "u_test",
            courseCode = "CS 301",
            dayOfWeek = "Monday",
            timeLabel = "2:00 PM - 4:00 PM",
            venue = "Room 101",
            lecturer = "Dr. Ada",
            expiresAtMillis = 0L
        )

        val allEntries = listOf(autoEntry, permanentEntry)
        val firedKeys = mutableSetOf<String>()
        val offsets = setOf(60, 30, 15, 10, 5)

        // Verify reminders fire at 60, 30, 15, 10, and 5 min before 10:00 AM
        val expectedMinutesBefore = listOf(60, 30, 15, 10, 5)
        expectedMinutesBefore.forEach { lead ->
            val checkCal = Calendar.getInstance().apply {
                timeInMillis = mondayMorningMs
                set(Calendar.HOUR_OF_DAY, if (lead == 60) 9 else 9)
                set(Calendar.MINUTE, if (lead == 60) 0 else 60 - lead)
            }
            val alerts = ScheduleAndCalendarEngine.evaluateDueReminders(
                timetable = allEntries,
                leadMinutesSet = offsets,
                firedKeys = firedKeys,
                nowMillis = checkCal.timeInMillis
            )
            assertEquals("Expected reminder at $lead min before 10:00 AM", 1, alerts.size)
            assertEquals(lead, alerts.first().leadMinutes)
        }

        // Advance past expiry (e.g., Monday 1:00 PM) and confirm auto-captured schedule is pruned while permanent stays
        val afterCompletionMs = autoEntry.expiresAtMillis + 60_000L
        val pruneResult = ScheduleAndCalendarEngine.pruneExpiredSchedules(allEntries, nowMillis = afterCompletionMs)
        assertEquals(1, pruneResult.removedEntries.size)
        assertEquals(autoEntry.id, pruneResult.removedEntries.first().id)
        assertEquals(1, pruneResult.activeEntries.size)
        assertEquals(permanentEntry.id, pruneResult.activeEntries.first().id)
    }

    @Test
    fun `vault repository persists captured schedules prunes expired ones and tracks night review`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vault = JarvisVaultRepository.getInstance(context)
        vault.saveTimetableSnapshot(emptyList())

        val pastAuto = TimetableEntry(
            id = "expired_1",
            courseCode = "Old Quiz",
            dayOfWeek = "Monday",
            timeLabel = "9:00 AM",
            expiresAtMillis = 1_000_000L
        )
        val futureAuto = TimetableEntry(
            id = "future_1",
            courseCode = "MEE 203 Review",
            dayOfWeek = "Wednesday",
            timeLabel = "4:00 PM",
            expiresAtMillis = 9_999_999_999_999L
        )
        vault.upsertLocalTimetableEntries(listOf(pastAuto, futureAuto))
        assertEquals(2, vault.getCachedTimetableSnapshot().size)

        val removed = vault.pruneExpiredLocalTimetableEntries(nowMillis = 2_000_000L)
        assertEquals(1, removed.size)
        assertEquals("expired_1", removed.first().id)
        assertEquals(listOf("future_1"), vault.getCachedTimetableSnapshot().map { it.id })

        vault.markNightReviewDone("2026-12-09")
        assertEquals("2026-12-09", vault.getLastNightReviewDate())
    }

    @Test
    fun `morning briefing respects 6am gate includes battery and unlock receiver handles inactive UI safely`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = JarvisSettingsState(
            preferredAddress = "Boss",
            morningGreetingEnabled = true,
            greetingStartHour = 6,
            greetingStartMinute = 0,
            lastMorningGreetingDate = ""
        )

        val calBefore6 = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 9)
            set(Calendar.HOUR_OF_DAY, 5)
            set(Calendar.MINUTE, 45)
        }
        assertFalse(
            GoodMorningIntelligenceEngine.canTriggerMorningBriefing(
                nowMillis = calBefore6.timeInMillis,
                settings = settings,
                isScreenUnlockedInteractive = true
            )
        )

        val calAfter6 = Calendar.getInstance().apply {
            timeInMillis = calBefore6.timeInMillis
            set(Calendar.HOUR_OF_DAY, 6)
            set(Calendar.MINUTE, 15)
        }
        assertTrue(
            GoodMorningIntelligenceEngine.canTriggerMorningBriefing(
                nowMillis = calAfter6.timeInMillis,
                settings = settings,
                isScreenUnlockedInteractive = true
            )
        )

        val phoneControl = PhoneControlManager(context)
        val briefing = GoodMorningIntelligenceEngine.buildMorningBriefingText(
            preferredAddress = "Boss",
            weatherSummary = "28°C Partly Cloudy",
            timetable = emptyList(),
            tasks = emptyList(),
            pdfs = emptyList(),
            batteryPercent = phoneControl.getBatteryPercent(),
            isCharging = phoneControl.isDeviceCharging(),
            nowMillis = calAfter6.timeInMillis
        )
        assertTrue(briefing.contains("Good morning, Boss"))
        assertTrue(briefing.contains("Battery"))

        // Receiver runs without throwing when app UI is inactive
        JarvisCommandBus.isUiActive = false
        JarvisUnlockReceiver().onReceive(context, Intent(Intent.ACTION_USER_PRESENT))

        // Unified address propagates cleanly across surfaces via CentralJarvisBrain
        val brain = CentralJarvisBrain.getInstance(context)
        val ctx = brain.prepareUnifiedContext(
            surface = IntelligenceSurface.BACKGROUND_VOICE,
            rawInput = "Call me Captain and check status",
            sessionTurns = emptyList(),
            isOnline = false
        )
        assertEquals("Captain", ctx.preferredAddress)
    }

    @Test
    fun `management screen engine filters casual noise captures assignments and exports separated txt and pdf`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val history = GlobalHistoryStore(context)
        val engine = ManagementScreenIntelligenceEngine.getInstance(context, history)

        assertFalse(engine.isMeaningfulCapture("Hey lol haha cool", "WhatsApp"))
        assertTrue(
            engine.isMeaningfulCapture(
                "MEE 201 Assignment 2\n1. State the First Law of Thermodynamics?\n2. Derive steady flow energy equation.",
                "Chrome"
            )
        )

        val rec = engine.analyzeScreenCaptureText(
            rawScreenText = "MEE 201 Assignment 2\n1. State the First Law of Thermodynamics?\nDeadline: Friday 5 PM",
            sourceLabel = "Chrome",
            generatedDraftAnswer = "1. Energy is conserved: dQ = dU + dW."
        )
        assertTrue(rec.extractedPromptOrQuestions.isNotEmpty())
        assertTrue(rec.detectedDeadline.contains("Friday", ignoreCase = true))

        val exported = engine.exportAssignmentTxtAndPdf(rec.id)
        assertTrue(exported.success)
        val txtFile = File(exported.txtPath)
        val pdfFile = File(exported.pdfPath)
        assertTrue(txtFile.exists())
        assertTrue(pdfFile.exists())
        val txtContent = txtFile.readText()
        assertTrue(txtContent.contains("[SECTION 1: EXTRACTED QUESTIONS / ASSIGNMENT PROMPT]"))
        assertTrue(txtContent.contains("[SECTION 2: GENERATED ANSWER DRAFT — VERIFY BEFORE SUBMITTING]"))
    }
}
