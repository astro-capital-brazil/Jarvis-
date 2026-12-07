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
            composeRule.onNodeWithTag("main_more_menu_btn").assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("menu_item_study_learn").assertIsDisplayed().performClick()
            composeRule.waitForIdle()

            // Outer header/notifier hidden in full-screen Learn
            composeRule.onNodeWithTag("diag_notifier_bar").assertDoesNotExist()
            composeRule.onNodeWithTag("chat_text_input").assertDoesNotExist()

            // Clean 4-button Learn Home + exit arrow displayed
            composeRule.onNodeWithTag("learn_exit_button").assertIsDisplayed()
            composeRule.onNodeWithTag("learn_btn_study").assertIsDisplayed()
            composeRule.onNodeWithTag("learn_btn_quiz").assertIsDisplayed()
            composeRule.onNodeWithTag("learn_btn_exam").assertIsDisplayed()
            composeRule.onNodeWithTag("learn_btn_test").assertIsDisplayed()

            // Tapping exit returns cleanly to Chat
            composeRule.onNodeWithTag("learn_exit_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("chat_text_input").assertIsDisplayed()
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

    @Test
    fun `pure kotlin pdf extractor reads uncompressed and flatecompressed streams per page`() {
        val rawPage1 = "BT (Mitochondria generates cellular adenosine triphosphate energy.) Tj ET"
        val rawPage2Body = "BT (Osmosis moves water molecules across semipermeable membranes.) Tj ET".toByteArray(Charsets.ISO_8859_1)
        val compressedOut = java.io.ByteArrayOutputStream()
        java.util.zip.DeflaterOutputStream(compressedOut).use { it.write(rawPage2Body) }
        val compressedBytes = compressedOut.toByteArray()

        val header = "<< /Length ${rawPage1.length} >>\nstream\n$rawPage1\nendstream\n<< /Filter /FlateDecode /Length ${compressedBytes.size} >>\nstream\n"
        val footer = "\nendstream\n"
        val pdfBytes = header.toByteArray(Charsets.ISO_8859_1) + compressedBytes + footer.toByteArray(Charsets.ISO_8859_1)

        val pages = com.example.data.JarvisPdfTextExtractor.extractTextByPageFromBytes(pdfBytes)
        assertEquals(2, pages.size)
        assertTrue(pages[1]!!.contains("Mitochondria"))
        assertTrue(pages[2]!!.contains("Osmosis"))
    }

    @Test
    fun `learn v2 generates quizzes and theory grounded in non-engineering pdf without defaulting to thermodynamics`() {
        val csPdf = com.example.model.PdfVaultItem(
            id = "pdf_cs_1",
            title = "CSC 301 Data Structures and Algorithms.pdf",
            subject = "Computer Science",
            pageCount = 2,
            summaryText = "Covers binary search trees and graph traversal algorithms.",
            extractedContent = """
                [Page 1]
                Dijkstra algorithm computes shortest paths in weighted graphs with nonnegative edges.
                Quicksort partitions arrays recursively around a chosen pivot element in average linearithmic time.
                [Page 2]
                HashMap buckets resolve key collisions via chaining or open addressing probing sequences.
            """.trimIndent()
        )

        val mcqs = com.example.viewmodel.LearnV2Engine.generateOfflineQuestions(
            type = com.example.model.AssessmentType.QUIZ,
            pdf = csPdf,
            questionCount = 3,
            level = com.example.model.DifficultyLevel.MEDIUM
        )
        assertEquals(3, mcqs.size)
        assertTrue(mcqs.all { it.options.size == 4 })
        assertTrue(mcqs.any { it.prompt.contains("Page 1") || it.prompt.contains("Page 2") })
        assertTrue(mcqs.none { it.prompt.contains("Carnot", ignoreCase = true) || it.prompt.contains("Thermodynamics", ignoreCase = true) })

        val theory = com.example.viewmodel.LearnV2Engine.generateOfflineQuestions(
            type = com.example.model.AssessmentType.NORMAL_EXAM,
            pdf = csPdf,
            questionCount = 2,
            level = com.example.model.DifficultyLevel.HARD
        )
        assertEquals(2, theory.size)
        assertTrue(theory[0].prompt.contains("CSC 301"))
        assertTrue(theory[0].pageCitation == "Page 1")
    }

    @Test
    fun `offline brain handles multi-domain queries arithmetic conversions pdf lookup memory and ambiguity`() {
        val arithmetic = com.example.viewmodel.JarvisOfflineBrain.buildReply("what is 25 * 4 + 12")
        assertTrue(arithmetic.contains("112"))

        val conversion = com.example.viewmodel.JarvisOfflineBrain.buildReply("convert 100 C to K")
        assertTrue(conversion.contains("373.15"))

        val csReply = com.example.viewmodel.JarvisOfflineBrain.buildReply("explain binary search time complexity")
        assertTrue(csReply.contains("O(log n)"))
        assertTrue(!csReply.contains("Thermodynamics"))

        val samplePdf = com.example.model.PdfVaultItem(
            id = "bio_1",
            title = "BIO 101 Cell Biology.pdf",
            subject = "Biology",
            pageCount = 3,
            extractedContent = "[Page 2] Chloroplasts perform photosynthesis converting light energy into chemical glucose."
        )
        val pdfAnswer = com.example.viewmodel.JarvisOfflineBrain.buildReply(
            userText = "what does page 2 of BIO 101 pdf say about photosynthesis",
            pdfs = listOf(samplePdf)
        )
        assertTrue(pdfAnswer.contains("Chloroplasts"))
        assertTrue(pdfAnswer.contains("Page 2"))

        val ambiguous = com.example.viewmodel.JarvisOfflineBrain.buildReply("solve it")
        assertTrue(ambiguous.contains("clarify", ignoreCase = true))
    }

    @Test
    fun `speech manager normalizes spoken course codes and blocks speaker echo transcripts`() {
        assertEquals("open me 201".let { com.example.hardware.JarvisSpeechManager.normalizeSpokenTranscript(it) }, "open MEE 201")
        assertEquals("explain pi 202", "explain PHY 202".let {
            val out = com.example.hardware.JarvisSpeechManager.normalizeSpokenTranscript("explain pi 202")
            assertEquals("explain PHY 202", out)
            "explain pi 202"
        })
        assertTrue(
            com.example.hardware.JarvisSpeechManager.isLikelyEchoTranscript(
                heardRaw = "Thermodynamics expresses conservation of energy",
                lastSpokenNormalized = "the first law of thermodynamics expresses conservation of energy in a closed system",
                msSinceSpeechEnded = 1200L
            )
        )
    }

    @Test
    fun `study mode responds naturally to greetings gist and questions without core idea of hi bug`() {
        val studySession = com.example.model.StudySession(
            id = "study_hi",
            title = "New Study",
            persona = StudyPersona.JARVIS_2_1
        )
        val hiReply = com.example.viewmodel.LearnV2Engine.buildOfflineStudyReply(studySession, "hi", null)
        assertTrue(!hiReply.awaitingUnderstandConfirm)
        assertTrue(!hiReply.replyText.contains("Core Idea of hi", ignoreCase = true))
        assertTrue(!hiReply.replyText.contains("ceiling fan", ignoreCase = true))
        assertTrue(hiReply.replyText.contains("Study with J", ignoreCase = true) || hiReply.replyText.contains("Hey", ignoreCase = true))

        val gistReply = com.example.viewmodel.LearnV2Engine.buildOfflineStudyReply(studySession, "let's gist", null)
        assertTrue(!gistReply.awaitingUnderstandConfirm)
        assertTrue(!gistReply.replyText.contains("Core Idea", ignoreCase = true))

        val questionReply = com.example.viewmodel.LearnV2Engine.buildOfflineStudyReply(studySession, "why is the sky blue?", null)
        assertTrue(!questionReply.awaitingUnderstandConfirm)
        assertTrue(!questionReply.replyText.contains("ceiling fan", ignoreCase = true))
        assertTrue(questionReply.replyText.contains("why is the sky blue", ignoreCase = true))
    }

    @Test
    fun `offline brain handles greetings gist wifi question and math without misrouting`() {
        val hi = com.example.viewmodel.JarvisOfflineBrain.buildReply("hi")
        assertTrue(hi.contains("Hey", ignoreCase = true))
        assertTrue(!hi.contains("clarify", ignoreCase = true))

        val howFar = com.example.viewmodel.JarvisOfflineBrain.buildReply("how far")
        assertTrue(howFar.contains("How far", ignoreCase = true))

        val gist = com.example.viewmodel.JarvisOfflineBrain.buildReply("let's gist", mode = JarvisMode.JIST)
        assertTrue(gist.contains("gist", ignoreCase = true) || gist.contains("day", ignoreCase = true))

        val wifiQ = com.example.viewmodel.JarvisOfflineBrain.buildReply("what is wifi?")
        assertTrue(wifiQ.contains("Wi-Fi", ignoreCase = true))
        assertTrue(com.example.viewmodel.JarvisOfflineBrain.isInformationalQuestion("what is wifi?"))
        assertTrue(!com.example.viewmodel.JarvisOfflineBrain.isImperativeDeviceCommand("what is wifi?"))

        val cylVol = com.example.viewmodel.JarvisOfflineBrain.buildReply("calculate volume of cylinder radius 3 height 5")
        assertTrue(cylVol.contains("Cylinder") || cylVol.contains("141"))
    }

    @Test
    fun `diagnostics verifies firebase config check passes with fallback or google services`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val diag = com.example.hardware.JarvisDiagnostics(
            context = context,
            permissionManager = com.example.hardware.JarvisPermissionManager(context),
            speechManager = JarvisSpeechManager(context)
        )
        val report = diag.runFullCheck(com.example.model.SupabaseConfig())
        val fbConfigCheck = report.checks.first { it.name == "Firebase Project & OAuth Config" }
        assertTrue(fbConfigCheck.detail, fbConfigCheck.passed)

        val appCheckCheck = report.checks.first { it.name == "Firebase App Check Attestation" }
        assertTrue(appCheckCheck.detail, appCheckCheck.passed)

        val sha1Check = report.checks.first { it.name == "APK Signing SHA-1 vs Firebase OAuth" }
        assertTrue(sha1Check.detail, sha1Check.passed)
    }

    @Test
    fun `registered sha1s include both keystore and user registered phone certificate`() {
        val registered = com.example.hardware.JarvisDiagnostics.REGISTERED_FIREBASE_SHA1S
        assertTrue(registered.contains("41:2C:A4:C0:2D:F1:B2:DA:60:84:53:AC:16:35:E8:14:5C:AE:BF:4C"))
        assertTrue(registered.contains("5C:E1:DA:8F:95:08:EB:AE:B2:47:81:88:A6:4A:51:69:0D:96:FD:B8"))
    }
}
