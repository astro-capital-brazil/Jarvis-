package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisAiRepository
import com.example.data.JarvisMemoryManager
import com.example.data.JarvisPromptEngine
import com.example.data.JarvisWebAgent
import com.example.data.StudyBrainProvider
import com.example.data.SupabaseAiClient
import com.example.data.SupabaseRepository
import com.example.model.ChatMessageRecord
import com.example.model.JarvisMemoryItem
import com.example.model.MemoryCategory
import com.example.model.MessageSender
import com.example.model.ResearchBundle
import com.example.model.StudyMessage
import com.example.model.StudyPersona
import com.example.model.SupabaseConfig
import com.example.model.UserProfileMemory
import com.example.model.VoiceStyle
import com.example.model.WebSearchResult
import com.example.ui.MemoryScreen
import com.example.ui.theme.JarvisTheme
import com.example.viewmodel.JarvisResearchClassifier
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisMemoryAndResearchTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `memory manager supports 8 categories, crud, deduplication, and sensitive data filtering`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = JarvisMemoryManager.getInstance(context)
        manager.clearAllMemories()
        manager.setAutoCollectionEnabled(true)

        assertEquals(8, MemoryCategory.values().size)

        // Manual save & update in-place by same key
        val saved = manager.saveMemory(
            category = MemoryCategory.PROJECTS,
            key = "Turbine Project",
            content = "Designing a single-stage axial impulse turbine for MEE 201."
        )
        assertEquals(1, manager.memories.value.size)

        manager.saveMemory(
            category = MemoryCategory.PROJECTS,
            key = "Turbine Project",
            content = "Upgraded to two-stage Curtis turbine blade design."
        )
        assertEquals(1, manager.memories.value.size)
        assertTrue(manager.memories.value.first().content.contains("Curtis turbine"))

        // Update by ID
        val updated = manager.updateMemory(
            id = saved.id,
            category = MemoryCategory.EDUCATION_LEARNING,
            key = "Turbine Coursework",
            content = "MEE 201 Curtis turbine efficiency lab report"
        )
        assertTrue(updated)
        assertEquals(MemoryCategory.EDUCATION_LEARNING, manager.memories.value.first().category)

        // Sensitive credentials rejected
        assertThrows(IllegalArgumentException::class.java) {
            manager.saveMemory(
                category = MemoryCategory.TECHNICAL_CONFIG,
                key = "Secret",
                content = "AIzaSyDummySecretKeyValue1234567890"
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            manager.saveMemory(
                category = MemoryCategory.TECHNICAL_CONFIG,
                key = "OpenAI",
                content = "sk-1234567890abcdefghijklmnop"
            )
        }

        // Auto-extract respects toggle and filters sensitive text
        manager.setAutoCollectionEnabled(false)
        manager.extractAndSaveMemories("I prefer Python for CFD simulations", "Noted.")
        delay(80)
        assertEquals(1, manager.memories.value.size)

        manager.setAutoCollectionEnabled(true)
        manager.extractAndSaveMemories("I prefer Kotlin for Android engineering", "Got it.")
        delay(120)
        assertTrue(manager.memories.value.any { it.content.contains("Kotlin", ignoreCase = true) })

        // Relevance retrieval & formatting
        val retrieved = manager.retrieveRelevantMemories("How is my turbine coursework coming along?")
        assertTrue(retrieved.any { it.key == "Turbine Coursework" })
        val formatted = manager.formatMemoriesForPrompt(retrieved)
        assertTrue(formatted.contains("EDUCATION & LEARNING"))
        assertTrue(formatted.contains("Curtis turbine"))

        // Delete & Reset
        assertTrue(manager.deleteMemory(saved.id))
        manager.resetToDefaults()
        assertEquals(9, manager.memories.value.size)
    }

    @Test
    fun `short term recap and pronoun resolution preserve multi-turn continuity`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = JarvisMemoryManager.getInstance(context)
        val history = (1..12).map { i ->
            ChatMessageRecord(
                id = "$i",
                sender = if (i % 2 == 1) MessageSender.USER.name else MessageSender.JARVIS.name,
                text = if (i == 1) "Let us calculate Carnot efficiency" else "Turn $i content"
            )
        }
        val recap = manager.buildSummarizedConversationRecap(history, maxRecentDetailed = 6)
        assertTrue(recap.contains("EARLIER CONVERSATION RECAP"))
        assertTrue(recap.contains("Carnot efficiency"))

        val (kind, subject) = manager.resolvePronounReference("Explain that in detail", history)
        assertEquals("Topic", kind)
        assertTrue(!subject.isNullOrBlank())
    }

    @Test
    fun `memory screen displays categories, search filter, and auto memory switch`() {
        val items = listOf(
            JarvisMemoryItem(
                id = "m1",
                categoryId = MemoryCategory.EDUCATION_LEARNING.id,
                key = "MEE 201 Formula",
                content = "First law of thermodynamics: Q - W = dU"
            ),
            JarvisMemoryItem(
                id = "m2",
                categoryId = MemoryCategory.PROJECTS.id,
                key = "JARVIS Engine",
                content = "Kotlin + Jetpack Compose AI assistant"
            )
        )

        composeRule.setContent {
            JarvisTheme {
                MemoryScreen(
                    profile = UserProfileMemory(),
                    notes = emptyList(),
                    images = emptyList(),
                    supabaseConfig = SupabaseConfig(),
                    persistentMemories = items,
                    isAutoMemoryEnabled = true,
                    onSaveSupabaseConfig = { _, _ -> },
                    onTestSupabaseConnection = { _, _, _ -> },
                    onSyncNow = {},
                    onAddNote = { _, _, _ -> },
                    onDeleteNote = {},
                    onDeleteImage = {},
                    onOpenEditProfile = {},
                    onUploadNewPhoto = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("auto_memory_toggle").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("memory_search_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("MEE 201 Formula").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("JARVIS Engine").performScrollTo().assertIsDisplayed()

        // Search narrows results cleanly
        composeRule.onNodeWithTag("memory_search_input").performScrollTo().performTextInput("Thermodynamics")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("MEE 201 Formula").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("JARVIS Engine").assertDoesNotExist()
    }

    @Test
    fun `research classifier avoids simple queries and enables study research for academic citations`() {
        assertFalse(JarvisResearchClassifier.needsOnlineResearch("hi"))
        assertFalse(JarvisResearchClassifier.needsOnlineResearch("2 + 2"))
        assertTrue(JarvisResearchClassifier.needsOnlineResearch("Verify whether solid-state batteries launched in 2026"))
        assertTrue(JarvisResearchClassifier.needsOnlineResearch("Summarize https://arxiv.org/abs/2401.00001"))

        assertFalse(JarvisResearchClassifier.needsStudyResearch("yes"))
        assertFalse(JarvisResearchClassifier.needsStudyResearch("explain entropy"))
        assertTrue(JarvisResearchClassifier.needsStudyResearch("find academic paper references on Brayton cycle"))
        assertTrue(JarvisResearchClassifier.needsStudyResearch("check ASME standard for pressure vessels"))
    }

    @Test
    fun `web agent ranks authoritative domains, parses dates, strips boilerplate, and handles unreachable pages honestly`() = runTest {
        val mockHttp = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val url = chain.request().url.toString()
                val (code, contentType, body) = when {
                    url.contains("html.duckduckgo.com") -> Triple(
                        200,
                        "text/html",
                        """
                        <html><body>
                          <a class="result__a" href="https://blog.example.com/post">Random Blog Post</a>
                          <div class="result__snippet">Casual opinion on turbines.</div>
                          <a class="result__a" href="https://mit.edu/mech/rankine">MIT Rankine Cycle Notes</a>
                          <div class="result__snippet">University thermodynamic derivation of Rankine cycle.</div>
                        </body></html>
                        """.trimIndent()
                    )
                    url.contains("en.wikipedia.org/w/api.php") -> Triple(
                        200,
                        "application/json",
                        """{"query":{"search":[{"title":"Rankine cycle","snippet":"Thermodynamic cycle for steam turbines","timestamp":"2026-03-11T10:00:00Z"}]}}"""
                    )
                    url.contains("api.openalex.org/works") -> Triple(
                        200,
                        "application/json",
                        """{"results":[{"id":"https://openalex.org/W123","title":"Organic Rankine Cycle Efficiency Analysis","publication_year":2025,"doi":"https://doi.org/10.1016/j.energy.2025.01","primary_location":{"landing_page_url":"https://sciencedirect.com/article/orc-2025","source":{"display_name":"Energy Journal"}}}]}"""
                    )
                    url.contains("sciencedirect.com/article/orc-2025") -> Triple(
                        403,
                        "text/html",
                        "Access denied"
                    )
                    url.contains("mit.edu/mech/rankine") -> Triple(
                        200,
                        "text/html",
                        """
                        <html>
                        <head>
                          <title>MIT Rankine Cycle</title>
                          <meta property="article:published_time" content="2025-09-14T00:00:00Z" />
                        </head>
                        <body>
                          <nav>Home | About</nav>
                          <script>console.log('ignore me');</script>
                          <main>The ideal Rankine cycle consists of isentropic compression in a pump, constant pressure heat addition in a boiler, isentropic expansion in a turbine, and constant pressure heat rejection.</main>
                          <footer>Copyright MIT</footer>
                        </body>
                        </html>
                        """.trimIndent()
                    )
                    url.contains("en.wikipedia.org/wiki/") -> Triple(
                        200,
                        "text/html",
                        """<html><head><title>Rankine cycle - Wikipedia</title></head><body><p>The Rankine cycle closely describes the process by which steam engines and thermal power plants generate mechanical work from heat.</p></body></html>"""
                    )
                    else -> Triple(404, "text/html", "Not found")
                }

                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code == 200) "OK" else "Error")
                    .body(body.toResponseBody(contentType.toMediaType()))
                    .build()
            })
            .build()

        val agent = JarvisWebAgent(mockHttp)
        val bundle = agent.researchTopic("Rankine cycle efficiency", isAcademicFocus = true)

        assertTrue(bundle.searchResults.isNotEmpty())
        // Academic domains ranked ahead of General Web blog
        assertEquals("Academic / Scientific", bundle.searchResults.first().authorityTier)
        assertTrue(bundle.searchResults.last().url.contains("blog.example.com"))

        // Fetched readable page stripped <nav>/<script>/<footer> and parsed publication date
        val mitFetched = bundle.fetchedSources.firstOrNull { it.url.contains("mit.edu") }
        assertTrue(mitFetched != null && mitFetched.fetchSucceeded)
        assertEquals("2025-09-14", mitFetched?.publishedDate)
        assertFalse(mitFetched!!.excerpt.contains("console.log"))
        assertTrue(mitFetched.excerpt.contains("isentropic expansion in a turbine"))

        // Failed 403 page recorded honestly without fabrication
        assertTrue(bundle.unavailableSources.any { it.contains("sciencedirect.com") && it.contains("403") })
    }

    @Test
    fun `provider independence shares identical research bundle, memories, and history across Groq OpenRouter and OpenAI`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val supaRepo = SupabaseRepository(context)
        val capturedBodies = mutableListOf<String>()

        val mockHttp = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val buf = okio.Buffer()
                req.body?.writeTo(buf)
                capturedBodies.add(buf.readUtf8())
                val providerEcho = JSONHelperEcho.extractProvider(buf.clone().readUtf8())
                val replyJson = """
                    {
                      "provider": "$providerEcho",
                      "choices": [
                        {
                          "index": 0,
                          "message": {
                            "role": "assistant",
                            "content": "Verified via $providerEcho. Sources:\nhttps://mit.edu/mech/rankine"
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
                    .body(replyJson.toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

        val client = SupabaseAiClient(context, supaRepo, mockHttp)
        client.setEdgeFunctionSlug("study-brain")
        val aiRepo = JarvisAiRepository(supabaseAiClient = client)

        val bundle = ResearchBundle(
            query = "Explain Rankine cycle",
            searchResults = listOf(
                WebSearchResult(
                    title = "MIT Rankine Cycle",
                    url = "https://mit.edu/mech/rankine",
                    snippet = "Steam turbine thermodynamic cycle",
                    publishedDate = "2025-09-14",
                    domain = "mit.edu",
                    authorityTier = "Academic / Scientific"
                )
            ),
            fetchedSources = emptyList(),
            isAcademicFocus = true
        )
        val history = listOf(
            ChatMessageRecord(id = "h1", sender = MessageSender.USER.name, text = "We discussed Carnot earlier"),
            ChatMessageRecord(id = "h2", sender = MessageSender.JARVIS.name, text = "Yes, Carnot efficiency is 1 - Tc/Th.")
        )

        for (provider in listOf(StudyBrainProvider.GROQ, StudyBrainProvider.OPENROUTER, StudyBrainProvider.OPENAI)) {
            client.setStudyProvider(provider)
            val chunks = aiRepo.streamWebGroundedReply(
                query = "How does Rankine compare to that?",
                searchResults = bundle.searchResults,
                webpageTitle = null,
                webpageText = null,
                memory = UserProfileMemory(),
                voiceStyle = VoiceStyle.ENGLISH,
                deepResearch = true,
                recentMessages = history,
                relevantMemoriesSummary = "• [EDUCATION & LEARNING]:\n  - Academic Enrollment: MAU Yola 200L Mechanical Engineering",
                researchBundle = bundle,
                preferSupabaseBrain = true
            ).toList()
            assertTrue(chunks.last().contains("https://mit.edu/mech/rankine"))
        }

        assertEquals(3, capturedBodies.size)
        capturedBodies.forEach { rawPayload ->
            val payload = rawPayload.replace("\\/", "/")
            assertTrue(payload.contains("https://mit.edu/mech/rankine"))
            assertTrue(payload.contains("MAU Yola 200L Mechanical Engineering"))
            assertTrue(payload.contains("Carnot efficiency is 1 - Tc/Th"))
            assertTrue(payload.contains("2025-09-14"))
        }

        // Also verify Study Mode injects live academic researchContext across providers
        client.setStudyProvider(StudyBrainProvider.OPENROUTER)
        val studyChunks = aiRepo.streamStudyV2Reply(
            userMessage = "Find references on Rankine cycle",
            persona = StudyPersona.JARVIS_2_1,
            pdfItem = null,
            pageBitmaps = emptyList(),
            history = listOf(StudyMessage(id = "s1", isFromUser = true, text = "Find references on Rankine cycle")),
            relevantMemoriesSummary = "• [EDUCATION & LEARNING]:\n  - Core Courses: MEE 201",
            researchContext = JarvisPromptEngine.formatResearchBundleForPrompt(bundle)
        ).toList()
        assertTrue(studyChunks.last().contains("https://mit.edu/mech/rankine"))
        assertTrue(capturedBodies.last().contains("LIVE ACADEMIC & ENGINEERING WEB RESEARCH"))
        assertTrue(capturedBodies.last().contains("MEE 201"))
    }

    @Test
    fun `math engine solves carnot efficiency reynolds number quadratic equations and graphing data`() {
        val carnot = com.example.data.JarvisMathEngine.evaluateQuery("Solve Carnot cycle Th=600 Tc=300")
        assertNotNull(carnot)
        assertTrue(carnot!!.outputValue.contains("50%"))
        assertTrue(carnot.stepByStepExplanation.isNotEmpty())

        val reynolds = com.example.data.JarvisMathEngine.evaluateQuery("Calculate Reynolds number density=998 velocity=2 diameter=0.05 viscosity=0.001")
        assertNotNull(reynolds)
        assertTrue(reynolds!!.outputValue.contains("Flow"))

        val quadratic = com.example.data.JarvisMathEngine.evaluateQuery("Solve quadratic equation x^2 - 5x + 6 = 0")
        assertNotNull(quadratic)
        assertTrue(quadratic!!.outputValue.contains("x₁"))
        assertTrue(quadratic.plotPoints.isNotEmpty())

        val graphing = com.example.data.JarvisMathEngine.evaluateQuery("Plot function sine curve")
        assertNotNull(graphing)
        assertEquals("sine", graphing!!.graphFunctionType)
        assertTrue(graphing.plotPoints.size > 10)
    }

    private object JSONHelperEcho {
        fun extractProvider(payload: String): String {
            return Regex("\"provider\"\\s*:\\s*\"([^\"]+)\"").find(payload)?.groupValues?.get(1) ?: "groq"
        }
    }
}
