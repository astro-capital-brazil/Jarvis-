package com.example

import com.example.viewmodel.JarvisActionKind
import com.example.viewmodel.JarvisPersonalityEngine
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisUnifiedConversationalArchitectureTest {

    @Test
    fun testAppLaunchOutcomesAreSharpAndNatural() {
        val waReply = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.APP_LAUNCH,
            target = "WhatsApp",
            success = true,
            preferredAddress = "Tony"
        )
        assertNotNull(waReply)
        assertTrue(waReply.contains("WhatsApp", ignoreCase = true))
        assertFalse("Should not contain robotic customer service template", waReply.startsWith("All set,"))

        val cameraReply = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.APP_LAUNCH,
            target = "Camera",
            success = true,
            preferredAddress = "Sir"
        )
        assertTrue(cameraReply.contains("Camera", ignoreCase = true))

        val failReply = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.APP_LAUNCH,
            target = "NonExistentApp",
            success = false,
            preferredAddress = "Tony"
        )
        assertTrue(failReply.contains("NonExistentApp") || failReply.contains("installed", ignoreCase = true))
    }

    @Test
    fun testFlashlightFormattingIsWittyAndVaried() {
        val torchOn = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.FLASHLIGHT,
            target = "on",
            success = true,
            detail = "on",
            preferredAddress = "Sir"
        )
        assertNotNull(torchOn)
        assertTrue(torchOn.contains("light", ignoreCase = true) || torchOn.contains("torch", ignoreCase = true))
        assertFalse(torchOn.startsWith("All set,"))

        val torchOff = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.FLASHLIGHT,
            target = "off",
            success = true,
            detail = "off",
            preferredAddress = "Sir"
        )
        assertNotNull(torchOff)
        assertTrue(torchOff.contains("off", ignoreCase = true) || torchOff.contains("lights out", ignoreCase = true) || torchOff.contains("shadows", ignoreCase = true) || torchOff.contains("disabled", ignoreCase = true))

        val torchFail = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.FLASHLIGHT,
            target = "on",
            success = false
        )
        assertTrue(torchFail.contains("unavailable", ignoreCase = true) || torchFail.contains("hardware", ignoreCase = true))
    }

    @Test
    fun testBrightnessAndVolumeAdaptiveFormatting() {
        val highBright = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.BRIGHTNESS,
            target = "95%",
            success = true,
            detail = "95%",
            preferredAddress = "Sir"
        )
        assertTrue(highBright.contains("95%"))

        val lowBright = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.BRIGHTNESS,
            target = "15%",
            success = true,
            detail = "15%",
            preferredAddress = "Sir"
        )
        assertTrue(lowBright.contains("15%"))

        val muteVol = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.VOLUME,
            target = "0%",
            success = true,
            detail = "0%",
            preferredAddress = "Sir"
        )
        assertTrue(muteVol.contains("muted", ignoreCase = true) || muteVol.contains("silence", ignoreCase = true) || muteVol.contains("zero", ignoreCase = true))

        val loudVol = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.VOLUME,
            target = "90%",
            success = true,
            detail = "90%",
            preferredAddress = "Sir"
        )
        assertTrue(loudVol.contains("90%"))
    }

    @Test
    fun testConnectivityAndDeviceSettingsOutcomes() {
        val wifiOn = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.CONNECTIVITY,
            target = "wifi",
            success = true,
            detail = "on",
            preferredAddress = "Sir"
        )
        assertTrue(wifiOn.contains("Wi-Fi", ignoreCase = true))

        val dataOn = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.CONNECTIVITY,
            target = "data",
            success = true,
            detail = "on",
            preferredAddress = "Sir"
        )
        assertTrue(dataOn.contains("Data", ignoreCase = true))

        val darkOn = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.DEVICE_SETTING,
            target = "dark_mode",
            success = true,
            detail = "on",
            preferredAddress = "Sir"
        )
        assertTrue(darkOn.contains("Dark mode", ignoreCase = true))

        val silentOn = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.DEVICE_SETTING,
            target = "silent",
            success = true,
            preferredAddress = "Sir"
        )
        assertTrue(silentOn.contains("Silent", ignoreCase = true))
    }

    @Test
    fun testSystemModeAndTaskManagementOutcomes() {
        val offMode = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.SYSTEM_MODE,
            target = "offline_on",
            success = true,
            preferredAddress = "Tony"
        )
        assertTrue(offMode.contains("Offline Mode", ignoreCase = true))
        assertTrue(offMode.contains("Tony"))

        val onMode = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.SYSTEM_MODE,
            target = "offline_off",
            success = true,
            preferredAddress = "Tony"
        )
        assertTrue(onMode.contains("Online Mode", ignoreCase = true))

        val taskAdd = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.TASK_MANAGEMENT,
            target = "add",
            success = true,
            detail = "Review Thermo Notes",
            preferredAddress = "Tony"
        )
        assertTrue(taskAdd.contains("Review Thermo Notes"))

        val taskDone = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.TASK_MANAGEMENT,
            target = "complete",
            success = true,
            detail = "Submit Assignment",
            preferredAddress = "Tony"
        )
        assertTrue(taskDone.contains("Submit Assignment"))
    }

    @Test
    fun testNotificationActionsOutcomes() {
        val dismissReply = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.NOTIFICATION_ACTION,
            target = "dismiss",
            success = true,
            preferredAddress = "Sir"
        )
        assertTrue(dismissReply.contains("cleared", ignoreCase = true) || dismissReply.contains("notification", ignoreCase = true))

        val failDismiss = JarvisPersonalityEngine.formatActionOutcome(
            kind = JarvisActionKind.NOTIFICATION_ACTION,
            target = "dismiss",
            success = false,
            preferredAddress = "Sir"
        )
        assertFalse("Failure must not report success", failDismiss.contains("cleared", ignoreCase = true))
    }

    @Test
    fun testProvocationAndHumanReactions() {
        val roast = JarvisPersonalityEngine.handleProvocation("you are stupid", "Chief")
        assertNotNull(roast)
        assertTrue(roast!!.contains("arc reactor") || roast.contains("roast", ignoreCase = true))

        val teaseFail = JarvisPersonalityEngine.handleProvocation("hope this doesn't fail", "Chief")
        assertNotNull(teaseFail)
        assertTrue(teaseFail!!.contains("circuits") || teaseFail.contains("bruised", ignoreCase = true))

        val cheer = JarvisPersonalityEngine.pickHumanReaction("I passed my exam!", com.example.model.JarvisMode.NORMAL, "Chief")
        assertTrue(cheer.contains("Bravoooo", ignoreCase = true) || cheer.contains("crushed", ignoreCase = true))
    }
}
