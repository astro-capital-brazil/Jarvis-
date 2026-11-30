package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisFirestoreRepository
import com.example.data.JarvisVaultRepository
import com.example.hardware.JarvisDiagnostics
import com.example.hardware.JarvisPermissionManager
import com.example.hardware.JarvisSpeechManager
import com.example.model.DeviceControlsState
import com.example.model.JarvisMode
import com.example.model.MessageSender
import com.example.model.SupabaseConfig
import com.example.model.SystemConsciousnessState
import com.example.model.TimetableEntry
import com.example.ui.ControlCenterScreen
import com.example.ui.ControlsPane
import com.example.ui.theme.JarvisTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `vault repository persists consciousness autopilot offline settings and timetable snapshot`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = JarvisVaultRepository(context)

        repo.updateSettings {
            it.copy(
                siriWakeOverlayEnabled = true,
                autopilotEnabled = true,
                autoOffIdleDataEnabled = true,
                autoOffUnusedRadiosEnabled = true,
                offlineModeForced = true
            )
        }
        repo.logAutopilotAction("Turned off idle Mobile Data")
        repo.saveTimetableSnapshot(
            listOf(
                TimetableEntry(
                    id = "t1",
                    courseCode = "MEE 201",
                    dayOfWeek = "Monday",
                    timeLabel = "8:00 AM",
                    venue = "SEET Hall",
                    lecturer = "Dr. Bello"
                )
            )
        )

        val reloaded = JarvisVaultRepository(context)
        assertTrue(reloaded.settings.value.siriWakeOverlayEnabled)
        assertTrue(reloaded.settings.value.autopilotEnabled)
        assertTrue(reloaded.settings.value.offlineModeForced)
        assertTrue(reloaded.autopilotLogs.value.first().contains("Turned off idle Mobile Data"))
        assertEquals("MEE 201", reloaded.getCachedTimetableSnapshot().first().courseCode)
    }

    @Test
    fun `diagnostics uses ephemeral siri wake hud check and never reports floating bubble`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val speech = JarvisSpeechManager(context)
        val diag = JarvisDiagnostics(context, JarvisPermissionManager(context), speech)
        val report = diag.runFullCheck(SupabaseConfig())
        speech.release()

        assertTrue(report.checks.isNotEmpty())
        assertTrue(report.checks.any { it.name == "Siri-Style Wake HUD Overlay (No Persistent Icon)" })
        assertFalse(report.checks.any { it.name.contains("Floating Bubble", ignoreCase = true) })
    }

    @Test
    fun `controls pane renders siri wake hud autopilot switches and navigation without floating bubble`() {
        composeRule.setContent {
            JarvisTheme {
                ControlsPane(
                    state = DeviceControlsState(),
                    onBrightnessChange = {},
                    onVolumeChange = {},
                    onToggleFlashlight = {},
                    onToggleWifi = {},
                    onToggleData = {},
                    onToggleBluetooth = {},
                    onConnectBluetooth = {},
                    onLaunchApp = {},
                    isAlwaysListening = true,
                    onToggleAlwaysListening = {},
                    systemConsciousness = SystemConsciousnessState(isOnline = false, offlineModeForced = true),
                    onRequestBatteryOptimization = {},
                    onRequestOverlayPermission = {},
                    onOpenControlCenter = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("siri_wake_overlay_switch").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("autopilot_switch").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("auto_off_data_switch").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("offline_mode_switch").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_back_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_home_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_recents_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Floating JARVIS Bubble").assertDoesNotExist()
    }

    @Test
    fun `control center exposes consciousness toggles and system navigation`() {
        composeRule.setContent {
            JarvisTheme {
                ControlCenterScreen(
                    state = DeviceControlsState(),
                    systemConsciousness = SystemConsciousnessState(activeForegroundApp = "WhatsApp"),
                    autopilotLogs = listOf("[4:00 PM] Bluetooth OFF (no accessory)"),
                    onWifiToggle = {},
                    onMobileDataToggle = {},
                    onHotspotToggle = {},
                    onAirplaneToggle = {},
                    onDataSaverToggle = {},
                    onBrightnessChange = {},
                    onEyeProtectionToggle = {},
                    onDarkModeToggle = {},
                    onAutoRotateToggle = {},
                    onAutoBrightnessToggle = {},
                    onMediaVolumeChange = {},
                    onRingVolumeChange = {},
                    onAlarmVolumeChange = {},
                    onRingerModeChange = {},
                    onDndToggle = {},
                    onFlashlightToggle = {},
                    onBluetoothToggle = {},
                    onLocationToggle = {},
                    onNfcToggle = {},
                    onBatterySaverToggle = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cc_siri_wake_toggle").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cc_autopilot_toggle").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cc_offline_mode_toggle").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cc_nav_back_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cc_nav_home_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cc_nav_recents_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Floating JARVIS Bubble").assertDoesNotExist()
    }

    @Test
    fun `offline repository fallback supports messages tasks notes and timetable without firebase`() = runTest {
        val repo = JarvisFirestoreRepository(db = null)
        assertTrue(repo.ensureSeededProfile("Boss Offline").isSuccess)
        assertEquals("Boss Offline", repo.observeProfileMemory("offline_boss").first()?.userName)

        assertTrue(repo.addTask("Test Offline Valve Task", "5:00 PM").isSuccess)
        assertTrue(repo.observeTasks("offline_boss").first().any { it.title == "Test Offline Valve Task" })

        assertTrue(repo.addMessage(MessageSender.USER, "Waxup offline Jarvis", JarvisMode.JIST).isSuccess)
        assertTrue(repo.observeMessages("offline_boss").first().any { it.text == "Waxup offline Jarvis" })

        assertTrue(repo.addNote("Thermo Law", "First Law dQ = dU + dW", "MEE 201").isSuccess)
        assertTrue(repo.observeNotes("offline_boss").first().any { it.title == "Thermo Law" })
    }
}
