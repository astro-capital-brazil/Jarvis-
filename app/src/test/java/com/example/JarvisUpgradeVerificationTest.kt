package com.example

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisAiRepository
import com.example.data.JarvisFirestoreRepository
import com.example.data.JarvisPromptEngine
import com.example.data.StudyBrainProvider
import com.example.data.SupabaseAiClient
import com.example.data.SupabaseRepository
import com.example.firebase.findActivity
import com.example.hardware.JarvisSpeechManager
import com.example.hardware.PhoneControlManager
import com.example.model.ChatMessageRecord
import com.example.model.DeviceControlsState
import com.example.model.JarvisMode
import com.example.model.JarvisSettingsState
import com.example.model.MessageSender
import com.example.model.StudyMessage
import com.example.model.StudyPersona
import com.example.model.UserProfileMemory
import com.example.model.VoiceGender
import com.example.model.VoiceStyle
import com.example.ui.ControlCenterScreen
import com.example.ui.ControlsPane
import com.example.ui.JarvisScreen
import com.example.ui.VoiceAndGreetingSettingsDialog
import com.example.ui.theme.JarvisTheme
import com.example.viewmodel.JarvisViewModel
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisUpgradeVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `prompt engine merges consecutive turns and injects reasoning and accuracy directives`() {
        val systemPrompt = JarvisPromptEngine.buildChatSystemInstruction(
            mode = JarvisMode.NORMAL,
            memory = UserProfileMemory(userName = "Elijah", school = "MAU Yola", courses = "MEE 201, PHY 202"),
            tasks = emptyList(),
            timetable = emptyList(),
            shouldDropJoke = false,
            selectedJokePrompt = null,
            voiceStyle = VoiceStyle.ENGLISH,
            recentTimeline = emptyList(),
            savedPdfs = emptyList(),
            generalMemorySummary = ""
        )
        assertTrue(systemPrompt.contains("never fabricate sources"))
        assertTrue(systemPrompt.contains("ADAPTIVE RESPONSE LENGTH"))

        val history = JarvisPromptEngine.buildChatHistoryTurns(
            recentMessages = listOf(
                ChatMessageRecord(id = "1", sender = MessageSender.USER.name, text = "Hey"),
                ChatMessageRecord(id = "2", sender = MessageSender.USER.name, text = "Explain Carnot efficiency"),
                ChatMessageRecord(id = "3", sender = MessageSender.JARVIS.name, text = "eta = 1 - Tc/Th"),
                ChatMessageRecord(id = "4", sender = MessageSender.USER.name, text = "And in Celsius?")
            ),
            currentUserMessage = "And in Celsius?"
        )
        // Current trailing message stripped + first two consecutive USER turns merged cleanly
        assertEquals(2, history.size)
        assertTrue(history[0].isUser)
        assertTrue(history[0].text.contains("Carnot efficiency"))
        assertEquals(false, history[1].isUser)
    }

    @Test
    fun `study brain routes text study through Supabase Groq OpenRouter OpenAI client first`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val supaRepo = SupabaseRepository(context)
        var capturedUrl = ""
        var capturedPayload = ""

        val mockHttp = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                capturedUrl = req.url.toString()
                val buf = okio.Buffer()
                req.body?.writeTo(buf)
                capturedPayload = buf.readUtf8()

                val jsonReply = """
                    {
                      "id": "chatcmpl-test",
                      "model": "llama-3.3-70b-versatile",
                      "provider": "groq",
                      "choices": [
                        {
                          "index": 0,
                          "message": {
                            "role": "assistant",
                            "content": "🔥 Heat moves from hot to cold! Do you understand this part?"
                          }
                        }
                      ]
                    }
                """.trimIndent()

                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(jsonReply.toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

        val client = SupabaseAiClient(context, supaRepo, mockHttp)
        client.setStudyProvider(StudyBrainProvider.GROQ)
        client.setEdgeFunctionSlug("study-brain")

        val aiRepo = JarvisAiRepository(supabaseAiClient = client)
        val historyMessages = listOf(
            StudyMessage(id = "m1", isFromUser = true, text = "Teach me thermodynamics")
        )

        val chunks = aiRepo.streamStudyV2Reply(
            userMessage = "Teach me thermodynamics",
            persona = StudyPersona.JARVIS_2_1,
            pdfItem = null,
            pageBitmaps = emptyList(),
            history = historyMessages,
            attachedImage = null,
            awaitingUnderstandConfirm = false
        ).toList()

        assertTrue(capturedUrl.contains("/functions/v1/study-brain"))
        assertTrue(capturedPayload.contains("\"provider\":\"groq\""))
        assertTrue(capturedPayload.contains("\"messages\""))
        assertTrue(chunks.last().contains("Do you understand this part?"))
        assertEquals("Groq (Supabase)", aiRepo.activeStudyBrainLabel.value)
    }

    @Test
    fun `learn tab renders full screen hiding outer chrome and returns via exit button`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val speech = JarvisSpeechManager(context)
        val vm = JarvisViewModel(
            repository = JarvisFirestoreRepository(db = null),
            aiRepository = JarvisAiRepository(),
            phoneControlManager = PhoneControlManager(context),
            speechManager = speech,
            currentUserId = "offline_boss",
            userDisplayName = "Boss Offline",
            appContext = context,
            isFirebaseOfflineMode = true
        )
        try {
            composeRule.setContent {
                JarvisTheme {
                    JarvisScreen(viewModel = vm, onSignOut = {})
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("nav_tab_learn").assertIsDisplayed().performClick()
            composeRule.waitForIdle()

            // Outer header/notifier/tabs hidden in full-screen Learn
            composeRule.onNodeWithTag("diag_notifier_bar").assertDoesNotExist()
            composeRule.onNodeWithTag("nav_tab_chat").assertDoesNotExist()

            // Clean 4-button Learn Home + exit arrow displayed
            composeRule.onNodeWithTag("learn_exit_button").assertIsDisplayed()
            composeRule.onNodeWithTag("learn_btn_study").assertIsDisplayed()
            composeRule.onNodeWithTag("learn_btn_quiz").assertIsDisplayed()
            composeRule.onNodeWithTag("learn_btn_exam").assertIsDisplayed()
            composeRule.onNodeWithTag("learn_btn_test").assertIsDisplayed()

            // Tapping exit returns cleanly to Chat
            composeRule.onNodeWithTag("learn_exit_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("nav_tab_chat").assertIsDisplayed()
        } finally {
            speech.release()
        }
    }

    @Test
    fun `redundant hardware controls are removed from ControlsPane while voice guide and autopilot remain`() {
        composeRule.setContent {
            JarvisTheme {
                ControlsPane(state = DeviceControlsState())
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("flashlight_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("wifi_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("data_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("brightness_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("volume_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("voice_hardware_guide_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("siri_wake_overlay_switch").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `redundant hardware controls are removed from ControlCenterScreen while voice guide and silent hud remain`() {
        composeRule.setContent {
            JarvisTheme {
                ControlCenterScreen(state = DeviceControlsState())
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("toggle_flashlight").assertDoesNotExist()
        composeRule.onNodeWithTag("toggle_wifi").assertDoesNotExist()
        composeRule.onNodeWithTag("toggle_mobile_data").assertDoesNotExist()
        composeRule.onNodeWithTag("control_brightness_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("media_vol_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("cc_voice_hardware_guide").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cc_silent_hud_toggle").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `jarvis settings exposes gmail sign in button and findActivity unwraps wrappers`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
        val activity = controller.get()
        val wrapped = ContextWrapper(ContextWrapper(activity))
        assertEquals(activity, wrapped.findActivity())
        assertNull(ApplicationProvider.getApplicationContext<Context>().findActivity())

        composeRule.setContent {
            JarvisTheme {
                VoiceAndGreetingSettingsDialog(
                    settings = JarvisSettingsState(),
                    voiceGender = VoiceGender.MALE,
                    isMuted = false,
                    loggedInEmail = null,
                    onDismiss = {},
                    onToggleGender = {},
                    onToggleMute = {},
                    onSelectSpeed = {},
                    onSelectStyle = {},
                    onToggleHandsFree = {},
                    onUpdateGreeting = { _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_account_card").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_google_signin_btn").assertIsDisplayed()
        composeRule.onNodeWithText("Sign in with Gmail").assertIsDisplayed()
    }
}
