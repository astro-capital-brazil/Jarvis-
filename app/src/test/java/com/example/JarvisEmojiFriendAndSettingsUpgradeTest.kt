package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisAiRepository
import com.example.data.JarvisFirestoreRepository
import com.example.data.StudyBrainProvider
import com.example.hardware.JarvisSpeechManager
import com.example.hardware.PhoneControlManager
import com.example.intelligence.CentralJarvisBrain
import com.example.intelligence.EmojiEmotion
import com.example.intelligence.EmojiUnderstandingEngine
import com.example.intelligence.IntelligenceSurface
import com.example.model.JarvisMode
import com.example.model.JarvisSettingsState
import com.example.model.SupabaseConfig
import com.example.model.VoiceGender
import com.example.ui.CommandCentreUiState
import com.example.ui.SettingsFullScreen
import com.example.ui.theme.JarvisTheme
import com.example.viewmodel.JarvisViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisEmojiFriendAndSettingsUpgradeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `emoji understanding engine classifies emotions correctly and understands humor`() {
        val laugh = EmojiUnderstandingEngine.analyzeEmojis("😂😂😂 bro that was crazy 🤣")
        assertTrue(laugh.hasEmojis)
        assertFalse(laugh.isEmojiOnly)
        assertTrue(laugh.dominantEmotion == EmojiEmotion.LAUGHTER_JOY || laugh.dominantEmotion == EmojiEmotion.DYING_OF_LAUGHTER)

        val dying = EmojiUnderstandingEngine.analyzeEmojis("💀💀")
        assertTrue(dying.isEmojiOnly)
        assertEquals(EmojiEmotion.DYING_OF_LAUGHTER, dying.dominantEmotion)

        val cry = EmojiUnderstandingEngine.analyzeEmojis("😭😭 this exam will finish me 🥺")
        assertTrue(cry.hasEmojis)
        assertEquals(EmojiEmotion.SAD_CRYING, cry.dominantEmotion)

        val shock = EmojiUnderstandingEngine.analyzeEmojis("🤯🤯 wait really?!")
        assertTrue(shock.hasEmojis)
        assertEquals(EmojiEmotion.SHOCKED_MIND_BLOWN, shock.dominantEmotion)

        val hype = EmojiUnderstandingEngine.analyzeEmojis("🔥🔥🔥 100 on the quiz! 👏")
        assertTrue(hype.hasEmojis)
        assertEquals(EmojiEmotion.IMPRESSED_HYPE, hype.dominantEmotion)

        val reaction = EmojiUnderstandingEngine.generateFriendEmojiReaction(dying.dominantEmotion, "Commander")
        assertNotNull(reaction)
        assertTrue(reaction.contains("💀") || reaction.contains("😂") || reaction.contains("🤣"))
    }

    @Test
    fun `central jarvis brain responds to emoji-only gist with warm friend humor and expressive emojis`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val central = CentralJarvisBrain.getInstance(context)

        val ctx = central.prepareUnifiedContext(
            surface = IntelligenceSurface.MAIN_CHAT,
            rawInput = "😂😂😂",
            sessionTurns = emptyList(),
            isOnline = false,
            offlineForced = true
        )

        val reply = central.processLocalUnifiedTurn(
            ctx = ctx,
            sessionTurns = emptyList(),
            batteryPercent = 90
        )

        assertEquals(JarvisMode.JIST, reply.suggestedMode)
        assertTrue(reply.replyText.contains("😂") || reply.replyText.contains("🤣") || reply.replyText.contains("💀"))

        // Test casual gist request
        val gistCtx = central.prepareUnifiedContext(
            surface = IntelligenceSurface.MAIN_CHAT,
            rawInput = "let's gist and tell me a joke",
            sessionTurns = emptyList(),
            isOnline = false,
            offlineForced = true
        )
        val gistReply = central.processLocalUnifiedTurn(
            ctx = gistCtx,
            sessionTurns = emptyList(),
            batteryPercent = 90
        )
        assertEquals(JarvisMode.JIST, gistReply.suggestedMode)
        assertTrue(gistReply.replyText.contains("😂") || gistReply.replyText.contains("🤣") || gistReply.replyText.contains("gist"))
    }

    @Test
    fun `simplified settings screen renders basic toggles and internal brain card cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val speech = JarvisSpeechManager(context)
        val vm = JarvisViewModel(
            repository = JarvisFirestoreRepository(db = null),
            aiRepository = JarvisAiRepository(),
            phoneControlManager = PhoneControlManager(context),
            speechManager = speech,
            currentUserId = "test_settings_user",
            userDisplayName = "Commander",
            appContext = context,
            isFirebaseOfflineMode = true
        )

        try {
            composeRule.setContent {
                JarvisTheme {
                    SettingsFullScreen(
                        viewModel = vm,
                        settings = JarvisSettingsState(
                            autopilotEnabled = true,
                            alwaysListeningEnabled = true,
                            handsFreeModeEnabled = true
                        ),
                        voiceGender = VoiceGender.MALE,
                        isMuted = false,
                        activeMode = JarvisMode.NORMAL,
                        loggedInEmail = "test@example.com",
                        profile = null,
                        notes = emptyList(),
                        images = emptyList(),
                        supabaseConfig = SupabaseConfig(),
                        commandCentreState = CommandCentreUiState(),
                        selectedStudyProvider = StudyBrainProvider.AUTO,
                        studyEdgeSlug = "",
                        globalHistory = emptyList(),
                        onBack = {},
                        onSignOut = {},
                        onGoogleSignIn = {},
                        onOpenMemoryEditor = {},
                        onUploadMemoryPhoto = {},
                        onRunDiagnostics = {},
                        onSelectStudyProvider = {},
                        onUpdateStudyEdgeSlug = {}
                    )
                }
            }
            composeRule.waitForIdle()

            // Verify basic settings elements are displayed
            composeRule.onNodeWithTag("settings_fullscreen").assertIsDisplayed()
            composeRule.onNodeWithTag("settings_back_btn").assertIsDisplayed()
            composeRule.onNodeWithTag("settings_tab_general").assertIsDisplayed()
            composeRule.onNodeWithTag("settings_tab_system").assertIsDisplayed()

            // Switch to internal brain tab and verify diag notifier bar
            composeRule.onNodeWithTag("settings_tab_system").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("diag_notifier_bar").assertIsDisplayed()
        } finally {
            speech.release()
        }
    }
}
