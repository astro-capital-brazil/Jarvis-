package com.example

import com.example.viewmodel.JarvisOfflineBrain
import com.example.intelligence.SharedIntelligenceCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisPersonalityAndBanterVerificationTest {

    @Test
    fun testColloquialGreetingRecognition() {
        val greeting1 = "Jarvis, waxup bby girl, watchu saying?"
        assertTrue("Should recognize colloquial greeting", SharedIntelligenceCore.isGreeting(greeting1))
    }

    @Test
    fun testOfflineGreetingRepliesAreNatural() {
        val reply = JarvisOfflineBrain.buildGreetingReply(
            raw = "Jarvis, waxup bby girl, watchu saying?",
            userName = "Tony",
            isCasualMix = true,
            pdfCount = 3,
            batteryPercent = 90
        )
        assertFalse("Should not mention battery percentage in casual greeting", reply.contains("90%"))
        assertFalse("Should not mention PDF count in casual greeting", reply.contains("3 PDFs"))
        assertTrue("Should address the user as Tony", reply.contains("Tony"))
    }

    @Test
    fun testSystemInstructionProhibitsCustomerServiceFiller() {
        val instruction = com.example.data.JarvisPromptEngine.buildChatSystemInstruction(
            mode = com.example.model.JarvisMode.JIST,
            memory = null,
            tasks = emptyList(),
            timetable = emptyList(),
            shouldDropJoke = false,
            selectedJokePrompt = null,
            voiceStyle = com.example.model.VoiceStyle.ENGLISH,
            recentTimeline = emptyList(),
            savedPdfs = emptyList(),
            generalMemorySummary = "",
            preferredAddress = "Tony"
        )
        assertTrue("Must prohibit customer-service filler", instruction.contains("Never say") || instruction.contains("customer-service"))
    }
}
