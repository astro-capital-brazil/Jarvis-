package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisCredentialVault
import com.example.data.JarvisMemoryManager
import com.example.hardware.JarvisPermissionManager
import com.example.hardware.JarvisWorkScheduler
import com.example.intelligence.AmbientAwarenessEngine
import com.example.intelligence.CommunicationIntelligenceEngine
import com.example.intelligence.ContextAndNluEngine
import com.example.intelligence.ExecutionPlan
import com.example.intelligence.NavigationLocationEngine
import com.example.intelligence.PendingActionConfirmation
import com.example.intelligence.ResolvedDestination
import com.example.intelligence.ScheduleAndCalendarEngine
import com.example.intelligence.SavedPlaceCategory
import com.example.intelligence.WorldInteractionEngine
import com.example.model.InboxNotification
import com.example.model.MemoryCategory
import com.example.model.TimetableEntry
import com.example.viewmodel.ContactEntryCandidate
import com.example.viewmodel.JarvisContactMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisEnvironmentControlUpgradeTest {

    @Test
    fun `system 1 - natural language intelligence resolves indirect idioms and pending actions`() {
        val analysis = ContextAndNluEngine.analyze("give me a hand with this task, buddy")
        assertNotNull(analysis)
        assertTrue(analysis.originalText.contains("give me a hand"))

        val plan = ExecutionPlan(planId = "p1", goal = "WhatsApp", originalCommand = "send whatsapp", steps = emptyList())
        val pending = PendingActionConfirmation(
            id = "act_1",
            title = "Send WhatsApp to Elijah",
            prompt = "Send WhatsApp message to Elijah: Hello Boss",
            plan = plan
        )
        val resolution = ContextAndNluEngine.resolveConfirmationAgainstPending("yes do it", listOf(pending))
        assertTrue(resolution.isApprove)
        assertEquals("act_1", resolution.matchedPending?.id)
    }

    @Test
    fun `system 2 - memory manager handles temporary TTL expiry and long term retention`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val memoryManager = JarvisMemoryManager.getInstance(context)

        val tempItem = memoryManager.saveTemporaryMemory(
            key = "Temp Check",
            content = "Remind user about lab coat today",
            ttlMinutes = 5
        )
        val longItem = memoryManager.saveMemory(
            category = MemoryCategory.USER_PREFERENCES,
            key = "Concise Answer Rule",
            content = "Keep responses direct"
        )
        assertNotNull(tempItem)
        assertNotNull(longItem)

        val activeTemp = memoryManager.getActiveTemporaryMemories(nowMillis = System.currentTimeMillis())
        assertTrue(activeTemp.any { it.key == "Temp Check" })

        val expiredRemoved = memoryManager.pruneExpiredMemories(nowMillis = System.currentTimeMillis() + 60 * 60_000L)
        assertTrue(expiredRemoved >= 1)
        assertTrue(memoryManager.getLongTermMemories().any { it.key == "Concise Answer Rule" })
    }

    @Test
    fun `system 3 - communication intelligence drafts professional email and searches threads`() {
        val engine = CommunicationIntelligenceEngine()
        val draft = engine.buildProfessionalEmailDraft("Dr Okoro", "okoro@uni.edu.ng", "MTH 201 Midterm results inquiry")
        assertEquals("okoro@uni.edu.ng", draft.recipientEmail)
        assertTrue(draft.subject.contains("MTH 201"))
        assertTrue(draft.body.contains("Dear Dr Okoro"))

        val notif = InboxNotification(
            id = "notif_1",
            appName = "WhatsApp",
            senderName = "Prof Adams",
            body = "Urgent: submit assignment MEE 202 before Friday",
            unread = true
        )
        val summary = engine.summarizeConversationHistory(listOf(notif), "Adams")
        assertTrue(summary.contains("Prof Adams"))
        assertTrue(summary.contains("MEE 202"))
    }

    @Test
    fun `system 4 - contact intelligence resolves speech homophones and multiple candidates`() {
        val directory = listOf(
            ContactEntryCandidate("Imam Bello", "+2348011111111", "imam@example.com"),
            ContactEntryCandidate("David Okafor", "+2348022222222", "david.o@example.com"),
            ContactEntryCandidate("David Musa", "+2348033333333", "david.m@example.com")
        )
        val phonetic = JarvisContactMatcher.resolveBestContact("a man", directory)
        assertEquals("Imam Bello", phonetic.matchedName)

        val ambiguous = JarvisContactMatcher.resolveBestContact("David", directory)
        assertTrue(ambiguous.isAmbiguous)
        assertTrue(ambiguous.topCandidates.size >= 2)
    }

    @Test
    fun `system 5 - schedule and calendar engine parses timetable text and evaluates lead times`() {
        val raw = "Monday | PHY 202 | 10:00 AM | LT 4 | Dr Okoro\nWednesday | MTH 201 | 02:00 PM | Hall B | Prof Adams"
        val parsed = ScheduleAndCalendarEngine.parseTimetableDocument(raw, "user_1")
        assertEquals(2, parsed.size)
        assertEquals("PHY 202", parsed[0].courseCode)
        assertEquals("Monday", parsed[0].dayOfWeek)
        assertEquals("LT 4", parsed[0].venue)

        val entry = TimetableEntry(
            id = "t_1",
            courseCode = "PHY 202",
            dayOfWeek = "Monday",
            timeLabel = "10:00 AM",
            venue = "LT 4",
            lecturer = "Dr Okoro"
        )
        val alerts = ScheduleAndCalendarEngine.evaluateDueReminders(
            timetable = listOf(entry),
            leadMinutesSet = setOf(30, 15),
            firedKeys = mutableSetOf()
        )
        assertNotNull(alerts)
    }

    @Test
    fun `system 6 - ambient awareness engine checks storage status and system alerts`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = AmbientAwarenessEngine(context)
        val storage = engine.readStorageStatus()
        assertTrue(storage.totalMb > 0L)

        val alerts = engine.evaluateSystemAlerts(quietModeActive = false, lowStorageThresholdMb = 100L)
        assertNotNull(alerts)
    }

    @Test
    fun `system 7 - background work scheduler initializes and schedules safely`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        JarvisWorkScheduler.ensurePeriodicScheduled(context)
        JarvisWorkScheduler.enqueueBackgroundResearch(context, "Fluid dynamics boundary layer overview", "task_bg_1")
        assertTrue(true)
    }

    @Test
    fun `system 8 - permission manager audits permissions and detects revoked statuses`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val permManager = JarvisPermissionManager(context)
        val audit = permManager.syncAndDetectRevokedPermissions()
        assertTrue(audit.isNotEmpty())
        val unasked = permManager.getUnaskedRuntimePermissions()
        assertNotNull(unasked)
    }

    @Test
    fun `system 9 - world interaction engine signs and verifies hmac payloads with replay protection`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val worldEngine = WorldInteractionEngine(context)
        val secretPreview = worldEngine.getPairingSecretPreview()
        assertTrue(secretPreview.isNotBlank())

        val rotated = worldEngine.rotatePairingSecret()
        assertTrue(rotated.isNotBlank())

        val vault = JarvisCredentialVault(context)
        val now = System.currentTimeMillis()
        val payload = "{\"action\":\"PING\"}"
        val nonce = "nonce_123"
        val signature = vault.signCrossDevicePayload(payload, now, nonce)
        assertTrue(worldEngine.verifyInboundDevicePayload(payload, now, nonce, signature))
        assertFalse(worldEngine.verifyInboundDevicePayload(payload, now - 600_000L, nonce, signature))
    }

    @Test
    fun `system 10 - navigation and location engine computes haversine eta and proximity triggers`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val navEngine = NavigationLocationEngine(context)
        val saved = navEngine.saveLocation("Main Library", SavedPlaceCategory.WORK_SCHOOL, "Campus North Quad", 9.350, 12.498)
        assertEquals("Main Library", saved.label)

        val retrieved = navEngine.getSavedLocations()
        assertTrue(retrieved.any { it.label == "Main Library" })

        val resolved = navEngine.resolveDestination("Main Library")
        assertTrue(resolved is ResolvedDestination.SavedPlace)

        val km = NavigationLocationEngine.haversineKm(9.350, 12.498, 9.360, 12.498)
        assertTrue(km > 0.5 && km < 2.0)
        assertTrue(NavigationLocationEngine.estimateTravelEtaMinutes(km, "walking") > 1)

        navEngine.addLocationReminder("Pick up lab manual", "Main Library", 9.350, 12.498, radiusMeters = 300f)
        val triggered = navEngine.evaluateProximityReminders(9.3501, 12.4981)
        assertTrue(triggered.any { it.title == "Pick up lab manual" })
    }
}
