package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisPromptEngine
import com.example.data.StudyBrainProvider
import com.example.data.SupabaseAiClient
import com.example.data.SupabaseRepository
import com.example.intelligence.BrainAvailabilityState
import com.example.intelligence.BrainId
import com.example.intelligence.SelfDiagnosticEngine
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SupabaseDiagnosticAndFailoverTest {

    private lateinit var context: Context
    private lateinit var supabaseRepo: SupabaseRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("jarvis_supabase_ai_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("jarvis_supabase_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        supabaseRepo = SupabaseRepository(context)
    }

    private fun buildClientWithHandler(
        handler: (url: String, body: JSONObject) -> Pair<Int, String>
    ): SupabaseAiClient {
        val http = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val buf = okio.Buffer()
                req.body?.writeTo(buf)
                val json = runCatching { JSONObject(buf.readUtf8()) }.getOrDefault(JSONObject())
                val (code, respBody) = handler(req.url.toString(), json)
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code in 200..299) "OK" else "Error")
                    .body(respBody.toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()
        return SupabaseAiClient(context, supabaseRepo, http)
    }

    @Test
    fun `legacy study-brain slug auto-migrates to jarvis-brain without 404`() {
        context.getSharedPreferences("jarvis_supabase_ai_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("study_edge_function_slug", "study-brain")
            .commit()

        val client = buildClientWithHandler { _, _ -> 200 to "{}" }
        assertEquals("jarvis-brain", client.edgeFunctionSlug.value)
    }

    @Test
    fun `buildChatPayload sends dual schema with message and structured messages`() {
        val client = buildClientWithHandler { _, _ -> 200 to "{}" }
        val payload = client.buildChatPayload(
            preferred = StudyBrainProvider.GROQ,
            mode = "study",
            systemPrompt = "You are JARVIS, concise engineering tutor.",
            history = listOf(JarvisPromptEngine.ConversationTurn(isUser = true, text = "Define enthalpy")),
            userMessage = "Give an example"
        )

        val messageField = payload.optString("message")
        assertTrue(messageField.contains("You are JARVIS"))
        assertTrue(messageField.contains("Define enthalpy"))
        assertTrue(messageField.contains("Give an example"))
        assertEquals("chat", payload.optString("action"))
        assertEquals("groq", payload.optString("provider"))
        assertTrue(payload.optJSONArray("messages")!!.length() >= 3)
    }

    @Test
    fun `parseCompletionResponse handles live v2 fallback telemetry fields cleanly`() {
        val client = buildClientWithHandler { _, _ -> 200 to "{}" }
        val raw = """
            {
              "success": true,
              "primary_provider": "Cohere",
              "mode": "fallback",
              "reply": "Hey Boss! All systems ready.",
              "available_providers": ["Groq", "OpenRouter", "Cohere"],
              "search_providers": ["Tavily", "Serper"]
            }
        """.trimIndent()

        val parsed = client.parseCompletionResponse(raw, StudyBrainProvider.AUTO, latencyMs = 310L)
        assertNotNull(parsed)
        assertEquals("Hey Boss! All systems ready.", parsed!!.text)
        assertEquals(BrainId.COHERE, parsed.brainId)
        assertEquals("Cohere (Supabase fallback)", parsed.providerLabel)
        assertEquals("fallback", parsed.modeUsed)
        assertEquals(listOf("Groq", "OpenRouter", "Cohere"), parsed.availableProviders)
        assertEquals(listOf("Tavily", "Serper"), parsed.searchProvidersUsed)
    }

    @Test
    fun `live two-call diagnostic detects Call 1 Cohere fallback success and Call 2 HTTP 500 failure`() = runTest {
        var messageProbeCount = 0
        val client = buildClientWithHandler { url, body ->
            assertTrue(url.endsWith("/functions/v1/jarvis-brain"))
            if (body.optString("action") == "health") {
                400 to """{"error":"Message is empty or exceeds the allowed length"}"""
            } else {
                messageProbeCount++
                if (messageProbeCount == 1) {
                    200 to """
                        {
                          "success": true,
                          "primary_provider": "Cohere",
                          "mode": "fallback",
                          "reply": "OK",
                          "available_providers": ["Groq", "OpenRouter", "Cohere"],
                          "search_providers": ["Tavily", "Serper"]
                        }
                    """.trimIndent()
                } else {
                    500 to """{"error":"All configured AI providers failed","providers_tried":["Groq","OpenRouter","Cohere"]}"""
                }
            }
        }

        val statuses = client.probeLiveBrainsHealth(verifyLiveProviders = true)
        val diag = client.lastDiagnosticResult.value
        assertNotNull(diag)
        assertEquals("jarvis-brain", diag!!.endpointSlug)
        assertTrue(diag.call1Ok)
        assertEquals(200, diag.call1HttpCode)
        assertEquals("Cohere", diag.call1Provider)
        assertFalse(diag.call2Ok)
        assertEquals(500, diag.call2HttpCode)
        assertTrue(diag.diagnosis.contains("Cohere"))
        assertTrue(diag.diagnosis.contains("HTTP 500"))

        assertEquals(BrainAvailabilityState.DEGRADED, statuses.first { it.brain == BrainId.COHERE }.state)
        assertEquals(BrainAvailabilityState.DEGRADED, statuses.first { it.brain == BrainId.GROQ }.state)
        assertEquals(BrainAvailabilityState.DEGRADED, statuses.first { it.brain == BrainId.OPENROUTER }.state)
        assertEquals(BrainAvailabilityState.ONLINE, statuses.first { it.brain == BrainId.GEMINI_VISION }.state)

        val checks = SelfDiagnosticEngine.buildMultiBrainDiagnosticChecks(statuses, edgeDiagnostic = diag)
        assertTrue(checks.any { it.name.contains("Supabase Edge") && it.detail.contains("Call #1") && it.detail.contains("Call #2") })
    }

    @Test
    fun `requestBrainChat retries once on HTTP 500 and recovers or fails over cleanly without leaking error json`() = runTest {
        var attempt = 0
        val recoveringClient = buildClientWithHandler { url, body ->
            if (url.endsWith("/functions/v1/jarvis-brain")) {
                attempt++
                assertTrue(body.optString("message").contains("Explain entropy"))
                if (attempt == 1) {
                    500 to """{"error":"All configured AI providers failed"}"""
                } else {
                    200 to """{"success":true,"primary_provider":"Groq","mode":"primary","reply":"Entropy measures thermal dispersal."}"""
                }
            } else {
                404 to """{"code":"NOT_FOUND"}"""
            }
        }

        val recovered = recoveringClient.requestBrainChat(
            primaryBrain = BrainId.GROQ,
            systemPrompt = "Be concise.",
            history = emptyList(),
            userMessage = "Explain entropy"
        )
        assertNotNull(recovered)
        assertEquals(2, attempt)
        assertTrue(recovered!!.text.contains("Entropy"))

        // Persistent HTTP 500 must return null cleanly so Gemini failover triggers instead of leaking JSON
        val failingClient = buildClientWithHandler { _, _ ->
            500 to """{"error":"All configured AI providers failed"}"""
        }
        val failed = failingClient.requestBrainChat(
            primaryBrain = BrainId.GROQ,
            systemPrompt = "Be concise.",
            history = emptyList(),
            userMessage = "Explain entropy"
        )
        assertNull(failed)
    }
}
