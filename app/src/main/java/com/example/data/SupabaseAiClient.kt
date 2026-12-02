package com.example.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "SupabaseAiClient"
private const val PREFS_NAME = "jarvis_supabase_ai_prefs"
private const val KEY_PROVIDER = "study_ai_provider"
private const val KEY_FUNCTION_SLUG = "study_edge_function_slug"

enum class StudyBrainProvider(val id: String, val label: String) {
    AUTO("auto", "Auto (Groq/OR/OpenAI)"),
    GROQ("groq", "Groq"),
    OPENROUTER("openrouter", "OpenRouter"),
    OPENAI("openai", "OpenAI");

    companion object {
        fun fromId(raw: String?): StudyBrainProvider {
            return values().firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: AUTO
        }
    }
}

data class SupabaseAiReply(
    val text: String,
    val providerLabel: String,
    val modelId: String? = null
)

/**
 * Calls Supabase Edge Functions configured with the user's OpenAI / Groq / OpenRouter keys
 * (no external AI API keys stored in the Android client) using OpenAI-compatible multi-turn
 * `messages` payloads.
 */
class SupabaseAiClient(
    context: Context,
    private val supabaseRepository: SupabaseRepository,
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _selectedProvider = MutableStateFlow(
        StudyBrainProvider.fromId(prefs.getString(KEY_PROVIDER, StudyBrainProvider.AUTO.id))
    )
    val selectedProvider: StateFlow<StudyBrainProvider> = _selectedProvider.asStateFlow()

    private val _edgeFunctionSlug = MutableStateFlow(
        prefs.getString(KEY_FUNCTION_SLUG, DEFAULT_EDGE_FUNCTION).orEmpty().ifBlank { DEFAULT_EDGE_FUNCTION }
    )
    val edgeFunctionSlug: StateFlow<String> = _edgeFunctionSlug.asStateFlow()

    private val _lastActiveProvider = MutableStateFlow("Supabase Auto (Groq/OR/OpenAI)")
    val lastActiveProvider: StateFlow<String> = _lastActiveProvider.asStateFlow()

    fun setStudyProvider(provider: StudyBrainProvider) {
        prefs.edit().putString(KEY_PROVIDER, provider.id).apply()
        _selectedProvider.value = provider
    }

    fun setEdgeFunctionSlug(slug: String) {
        val clean = slug.trim().trim('/').ifBlank { DEFAULT_EDGE_FUNCTION }
        prefs.edit().putString(KEY_FUNCTION_SLUG, clean).apply()
        _edgeFunctionSlug.value = clean
    }

    fun isConfigured(): Boolean {
        val cfg = supabaseRepository.configState.value
        return cfg.url.isNotBlank() && cfg.anonKey.isNotBlank()
    }

    suspend fun requestStudyChatCompletion(
        systemPrompt: String,
        history: List<JarvisPromptEngine.ConversationTurn>,
        userMessage: String,
        mode: String = "study"
    ): SupabaseAiReply? = withContext(Dispatchers.IO) {
        val cfg = supabaseRepository.configState.value
        val baseUrl = cfg.url.trim().trimEnd('/')
        val anonKey = cfg.anonKey.trim()
        if (baseUrl.isBlank() || anonKey.isBlank()) return@withContext null

        val preferred = _selectedProvider.value
        val candidates = candidateEndpoints(preferred, _edgeFunctionSlug.value)
        val payloadJson = buildChatPayload(
            preferred = preferred,
            mode = mode,
            systemPrompt = systemPrompt,
            history = history,
            userMessage = userMessage
        )

        for (slug in candidates) {
            val endpoint = "$baseUrl/functions/v1/$slug"
            val result = executeEdgeCall(endpoint, anonKey, preferred, payloadJson)
            if (result != null) {
                // Remember working custom/discovered slug for faster subsequent requests
                if (slug != _edgeFunctionSlug.value && _edgeFunctionSlug.value == DEFAULT_EDGE_FUNCTION) {
                    setEdgeFunctionSlug(slug)
                }
                _lastActiveProvider.value = result.providerLabel
                return@withContext result
            }
        }
        null
    }

    internal fun buildChatPayload(
        preferred: StudyBrainProvider,
        mode: String,
        systemPrompt: String,
        history: List<JarvisPromptEngine.ConversationTurn>,
        userMessage: String
    ): JSONObject {
        val messages = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", systemPrompt)
            })
            history.forEach { turn ->
                put(JSONObject().apply {
                    put("role", if (turn.isUser) "user" else "assistant")
                    put("content", turn.text)
                })
            }
            put(JSONObject().apply {
                put("role", "user")
                put("content", userMessage)
            })
        }

        val providerOrder = when (preferred) {
            StudyBrainProvider.GROQ -> listOf("groq", "openrouter", "openai")
            StudyBrainProvider.OPENROUTER -> listOf("openrouter", "groq", "openai")
            StudyBrainProvider.OPENAI -> listOf("openai", "groq", "openrouter")
            StudyBrainProvider.AUTO -> listOf("groq", "openrouter", "openai")
        }

        return JSONObject().apply {
            put("provider", preferred.id)
            put("providers", JSONArray(providerOrder))
            put("mode", mode)
            put("stream", false)
            put("temperature", if (mode == "exam" || mode == "test") 0.2 else 0.4)
            put("messages", messages)
        }
    }

    internal fun parseCompletionResponse(
        rawBody: String,
        preferred: StudyBrainProvider
    ): SupabaseAiReply? {
        val trimmed = rawBody.trim()
        if (trimmed.isBlank()) return null

        // Handle SSE responses cleanly if the Edge Function streams data: {...} chunks
        if (trimmed.startsWith("data:")) {
            val stitched = StringBuilder()
            var detectedModel: String? = null
            trimmed.lines().forEach { line ->
                val cleanLine = line.removePrefix("data:").trim()
                if (cleanLine.isBlank() || cleanLine == "[DONE]") return@forEach
                runCatching {
                    val obj = JSONObject(cleanLine)
                    if (detectedModel == null) {
                        detectedModel = obj.optString("model").takeIf { it.isNotBlank() }
                    }
                    val delta = obj.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("delta")
                        ?.optString("content")
                        .orEmpty()
                    if (delta.isNotEmpty()) {
                        stitched.append(delta)
                    } else {
                        val full = obj.optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("message")
                            ?.optString("content")
                            .orEmpty()
                        if (full.isNotEmpty()) stitched.append(full)
                    }
                }
            }
            val finalSse = stitched.toString().trim()
            if (finalSse.isNotBlank()) {
                return SupabaseAiReply(
                    text = finalSse,
                    providerLabel = inferProviderLabel(preferred, null, detectedModel),
                    modelId = detectedModel
                )
            }
            return null
        }

        val json = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
        if (json.has("error") && !json.isNull("error")) {
            return null
        }

        val modelId = json.optString("model").takeIf { it.isNotBlank() }
        val explicitProvider = json.optString("provider").takeIf { it.isNotBlank() }

        val openAiText = json.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            ?.trim()
            ?.takeIf { it.isNotBlank() }

        val flatText = openAiText
            ?: listOf("reply", "answer", "response", "text", "content", "output", "message")
                .firstNotNullOfOrNull { key ->
                    json.optString(key).trim().takeIf { it.isNotBlank() }
                }

        return flatText?.let { text ->
            SupabaseAiReply(
                text = text,
                providerLabel = inferProviderLabel(preferred, explicitProvider, modelId),
                modelId = modelId
            )
        }
    }

    private fun executeEdgeCall(
        endpoint: String,
        anonKey: String,
        preferred: StudyBrainProvider,
        payloadJson: JSONObject
    ): SupabaseAiReply? {
        return try {
            val mediaType = "application/json; charset=utf-8".toMediaType()
            val body = payloadJson.toString().toRequestBody(mediaType)
            val request = Request.Builder()
                .url(endpoint)
                .addHeader("apikey", anonKey)
                .addHeader("Content-Type", "application/json")
                .addHeader("x-jarvis-provider", preferred.id)
                .apply {
                    if (anonKey.startsWith("eyJ")) {
                        addHeader("Authorization", "Bearer $anonKey")
                    }
                }
                .post(body)
                .build()

            httpClient.newCall(request).execute().use { response ->
                val respBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    Log.d(TAG, "Edge function $endpoint returned HTTP ${response.code}")
                    return null
                }
                parseCompletionResponse(respBody, preferred)
            }
        } catch (e: Exception) {
            Log.d(TAG, "Edge function $endpoint unreachable: ${e.message}")
            null
        }
    }

    private fun candidateEndpoints(preferred: StudyBrainProvider, configuredSlug: String): List<String> {
        val providerSpecific = when (preferred) {
            StudyBrainProvider.GROQ -> listOf("groq", "groq-chat", "study-groq")
            StudyBrainProvider.OPENROUTER -> listOf("openrouter", "openrouter-chat", "study-openrouter")
            StudyBrainProvider.OPENAI -> listOf("openai", "openai-chat", "study-openai")
            StudyBrainProvider.AUTO -> emptyList()
        }
        return (listOf(configuredSlug) +
            providerSpecific +
            listOf("study-brain", "jarvis-brain", "ai-chat", "study-chat", "chat", "groq", "openrouter", "openai")
        ).distinct()
    }

    private fun inferProviderLabel(
        preferred: StudyBrainProvider,
        explicitProvider: String?,
        modelId: String?
    ): String {
        val raw = (explicitProvider ?: modelId ?: preferred.label).lowercase()
        return when {
            raw.contains("groq") || raw.contains("llama") || raw.contains("mixtral") -> "Groq (Supabase)"
            raw.contains("openrouter") || raw.contains("/") -> "OpenRouter (Supabase)"
            raw.contains("openai") || raw.contains("gpt") || raw.contains("o1") || raw.contains("o3") || raw.contains("o4") -> "OpenAI (Supabase)"
            preferred != StudyBrainProvider.AUTO -> "${preferred.label} (Supabase)"
            else -> "Supabase AI"
        }
    }

    companion object {
        const val DEFAULT_EDGE_FUNCTION = "study-brain"

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
