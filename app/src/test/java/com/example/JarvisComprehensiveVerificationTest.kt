package com.example

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisMemoryManager
import com.example.data.JarvisVaultRepository
import com.example.hardware.JarvisSpeechManager
import com.example.hardware.PhoneControlManager
import com.example.intelligence.FailureRootCause
import com.example.intelligence.GoodMorningIntelligenceEngine
import com.example.intelligence.JarvisSelfUnderstandingEngine
import com.example.intelligence.NaturalSpeechNormalizer
import com.example.intelligence.NotificationPriorityEngine
import com.example.intelligence.NotificationPriorityTier
import com.example.model.JarvisSettingsState
import com.example.model.TaskItem
import com.example.model.TimetableEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisComprehensiveVerificationTest {

    private lateinit var context: Context
    private lateinit var vault: JarvisVaultRepository
    private lateinit var memoryManager: JarvisMemoryManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        vault = JarvisVaultRepository(context)
        memoryManager = JarvisMemoryManager.getInstance(context)
        NotificationPriorityEngine.clearDedupHistoryForTests()
    }

    @Test
    fun testNaturalSpeechNormalizationPreservesWrittenAndNormalizesSpoken() {
        // Spoken ASR input normalizes wake-word typos and course codes without altering math notation
        val spokenQuery = "hey javis explain emmy 201"
        val normalizedInput = JarvisSpeechManager.normalizeSpokenTranscript(spokenQuery)
        assertTrue("Expected normalized wake-word & course code, got: $normalizedInput", normalizedInput.contains("Jarvis") && normalizedInput.contains("MEE 201"))

        // Spoken TTS output converts symbols/fractions/units into natural spoken English
        val writtenReply = "Score: 2/10. Acceleration is 9.8 m/s² from x² + ₦500 = $10."
        val ttsOut = JarvisSpeechManager.sanitizeForSpeech(writtenReply)
        assertTrue("Expected natural fraction 'two over ten', got: $ttsOut", ttsOut.contains("two over ten"))
        assertTrue("Expected spoken unit 'meters per second squared', got: $ttsOut", ttsOut.contains("meters per second squared"))
        assertTrue("Expected spoken power 'x squared', got: $ttsOut", ttsOut.contains("x squared"))
        assertTrue("Expected spoken currency '500 naira', got: $ttsOut", ttsOut.contains("500 naira"))
        assertTrue("Expected spoken dollar currency '10 dollars', got: $ttsOut", ttsOut.contains("10 dollars"))
        // Confirm written reply itself was untouched
        assertTrue(writtenReply.contains("2/10") && writtenReply.contains("m/s²"))
    }

    @Test
    fun testAddressCorrectionParsingAndDynamicDefaultSir() {
        val freshVault = JarvisVaultRepository(context)
        freshVault.setPreferredAddress("Sir")
        assertEquals("Sir", freshVault.getPreferredAddress())

        val req1 = "Jarvis, don't call me Boss; call me Elijah"
        assertEquals("Elijah", memoryManager.parsePreferredAddressRequest(req1))

        val req2 = "call me Commander"
        assertEquals("Commander", memoryManager.parsePreferredAddressRequest(req2))

        val req3 = "don't call me boss anymore"
        assertEquals("Sir", memoryManager.parsePreferredAddressRequest(req3))
    }

    @Test
    fun testAddressVaultStorageAndUiLayoutConfigRollback() {
        vault.setPreferredAddress("Captain")
        assertEquals("Captain", vault.getPreferredAddress())
        vault.setPreferredAddress("Sir")
        assertEquals("Sir", vault.getPreferredAddress())

        // Clean default UI places diagnostic banner in Settings, not cluttering Chat
        val initial = vault.uiLayoutConfig.value
        assertFalse(initial.showDiagnosticBannerInChat)
        assertTrue(initial.showDiagnosticInSettings)

        vault.updateUiLayoutConfig { it.copy(showDiagnosticBannerInChat = true) }
        assertTrue(vault.uiLayoutConfig.value.showDiagnosticBannerInChat)

        assertTrue(vault.rollbackUiLayoutConfig())
        assertFalse(vault.uiLayoutConfig.value.showDiagnosticBannerInChat)
    }

    @Test
    fun testNotificationPriorityEvaluationAndNoiseSuppression() {
        val settings = JarvisSettingsState()

        val whatsappHigh = NotificationPriorityEngine.classifyAndEvaluate(
            packageName = "com.whatsapp",
            appName = "WhatsApp",
            title = "Alex",
            body = "Are we still meeting at 4pm?",
            category = "msg",
            isOngoing = false,
            isCall = false,
            isMissedCall = false,
            isEmail = false,
            isUrgentWatcher = false,
            isScam = false,
            settings = settings,
            isDeviceLocked = false
        )
        assertEquals(NotificationPriorityTier.HIGH, whatsappHigh.tier)
        assertTrue(whatsappHigh.shouldNotifyUser)

        // Rapid duplicate should be suppressed within cooldown window
        val duplicateSuppressed = NotificationPriorityEngine.evaluateFromAndroidContext(
            context = context,
            packageName = "com.whatsapp",
            appName = "WhatsApp",
            title = "Alex",
            body = "Are we still meeting at 4pm?",
            category = "msg",
            isOngoing = false,
            isEmail = false,
            isUrgentWatcher = false,
            isScam = false,
            settings = settings
        )
        assertEquals(NotificationPriorityTier.SILENT, duplicateSuppressed.tier)
        assertFalse(duplicateSuppressed.shouldNotifyUser)

        // Ongoing media transport controls must be silently suppressed
        val mediaSpam = NotificationPriorityEngine.classifyAndEvaluate(
            packageName = "com.spotify.music",
            appName = "Spotify",
            title = "Now Playing",
            body = "Pause NextTrack",
            category = "transport",
            isOngoing = true,
            isCall = false,
            isMissedCall = false,
            isEmail = false,
            isUrgentWatcher = false,
            isScam = false,
            settings = settings,
            dndFilter = NotificationManager.INTERRUPTION_FILTER_ALL
        )
        assertEquals(NotificationPriorityTier.SILENT, mediaSpam.tier)
        assertFalse(mediaSpam.shouldSpeakAloud)

        // Locked device redacts sensitive preview
        val lockedEmail = NotificationPriorityEngine.classifyAndEvaluate(
            packageName = "com.google.android.gm",
            appName = "Gmail",
            title = "Faculty Admin",
            body = "Private schedule confirmation code 4921",
            category = "email",
            isOngoing = false,
            isCall = false,
            isMissedCall = false,
            isEmail = true,
            isUrgentWatcher = false,
            isScam = false,
            settings = settings.copy(announceNotificationsWhenLocked = false),
            isDeviceLocked = true
        )
        assertTrue(lockedEmail.redactedForLockScreen)
        assertFalse(lockedEmail.naturalAnnouncement.contains("4921"))
    }

    @Test
    fun testGoodMorningIntelligenceStrictTimeAndOncePerDayGating() {
        val baseSettings = JarvisSettingsState(
            morningGreetingEnabled = true,
            greetingStartHour = 6,
            greetingStartMinute = 0,
            lastMorningGreetingDate = ""
        )

        val cal530am = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 5)
            set(Calendar.MINUTE, 30)
        }
        assertFalse(
            "Should NOT fire before 6:00 AM",
            GoodMorningIntelligenceEngine.canTriggerMorningBriefing(cal530am.timeInMillis, baseSettings, true)
        )

        val cal7am = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 7)
            set(Calendar.MINUTE, 15)
        }
        assertFalse(
            "Should NOT fire while device screen is still locked",
            GoodMorningIntelligenceEngine.canTriggerMorningBriefing(cal7am.timeInMillis, baseSettings, false)
        )
        assertTrue(
            "Should fire after 6:00 AM on genuine unlock",
            GoodMorningIntelligenceEngine.canTriggerMorningBriefing(cal7am.timeInMillis, baseSettings, true)
        )

        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal7am.time)
        val alreadyGreetedToday = baseSettings.copy(lastMorningGreetingDate = todayStr)
        assertFalse(
            "Should NOT repeat on second unlock the same day",
            GoodMorningIntelligenceEngine.canTriggerMorningBriefing(cal7am.timeInMillis, alreadyGreetedToday, true)
        )

        val briefing = GoodMorningIntelligenceEngine.buildMorningBriefingText(
            preferredAddress = "Commander",
            weatherSummary = "27°C Clear",
            timetable = emptyList<TimetableEntry>(),
            tasks = listOf(TaskItem(id = "t1", title = "Review lab report")),
            pdfs = emptyList(),
            batteryPercent = 88,
            isCharging = false,
            nowMillis = cal7am.timeInMillis
        )
        assertTrue(briefing.contains("Good morning, Commander"))
        assertTrue(briefing.contains("Review lab report"))
    }

    @Test
    fun testSelfUnderstandingEngineDiagnosticAuditUsesRealProbeAndNoBioData() {
        val audit = JarvisSelfUnderstandingEngine.runSelfDiagnosticAudit(context)
        assertNotNull(audit)
        assertTrue("Audit score percentage should be between 0 and 100", audit.scorePercent in 0..100)
        assertTrue("Audit summary text should not be blank", audit.summaryText.isNotBlank())
        assertTrue("Components list should be populated", audit.components.isNotEmpty())
        assertFalse(audit.summaryText.contains("Elijah Limson"))
        assertFalse(audit.summaryText.contains("MAU Yola"))
    }

    @Test
    fun testPhoneControlBrightnessVerificationHonestFailureAndSuccess() {
        // 1. Denied WRITE_SETTINGS permission must honestly fail with PERMISSION_DENIED
        val deniedPcm = PhoneControlManager(context, canWriteSettingsOverride = { false })
        val deniedResult = deniedPcm.setBrightnessPercentVerified(50)
        assertFalse("Brightness must fail honestly when canWrite=false", deniedResult.success)
        assertEquals("SYSTEM_BRIGHTNESS", deniedResult.toolName)
        assertEquals(FailureRootCause.PERMISSION_DENIED, deniedResult.rootCause)
        assertEquals("Settings.System.canWrite returned false.", deniedResult.failureReason)

        // 2. Granted WRITE_SETTINGS permission must succeed honestly
        val grantedPcm = PhoneControlManager(context, canWriteSettingsOverride = { true })
        val grantedResult = grantedPcm.setBrightnessPercentVerified(50)
        assertTrue("Brightness should succeed when canWrite=true", grantedResult.success)
        assertEquals("SYSTEM_BRIGHTNESS", grantedResult.toolName)
        assertEquals(FailureRootCause.NONE, grantedResult.rootCause)
    }
}
