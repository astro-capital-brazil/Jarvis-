package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.example.model.ChatMessageRecord
import com.example.model.JarvisMemoryItem
import com.example.model.MemoryCategory
import com.example.model.MemoryRetentionTier
import com.example.model.MessageSender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

private const val TAG = "JarvisMemory"
private const val PREFS_NAME = "jarvis_persistent_memory_store_v2"
private const val KEY_MEMORIES_JSON = "persistent_memories_json"
private const val KEY_AUTO_COLLECT_ENABLED = "auto_memory_collection_enabled"

/**
 * Advanced, persistent multi-tier memory system for JARVIS.
 * Handles:
 * 1. Short-term conversation context & pronoun/follow-up resolution
 * 2. Categorized long-term memory (Preferences, Personal, Learning, Projects, People, Goals, Tech, Tasks)
 * 3. Intelligent scoring and contextual retrieval
 * 4. Memory updates, deduplication, and contradiction resolution
 * 5. Complete user control (view, edit, delete, clear, toggle auto-collection)
 * 6. Privacy protection (strictly filters out API keys, passwords, and sensitive credentials)
 * 7. Shared context across AI providers (Gemini, Groq, OpenRouter, OpenAI)
 */
class JarvisMemoryManager private constructor(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(Dispatchers.IO)

    private val _memories = MutableStateFlow<List<JarvisMemoryItem>>(loadMemories())
    val memories: StateFlow<List<JarvisMemoryItem>> = _memories.asStateFlow()

    private val _isAutoCollectionEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_AUTO_COLLECT_ENABLED, true)
    )
    val isAutoCollectionEnabled: StateFlow<Boolean> = _isAutoCollectionEnabled.asStateFlow()

    init {
        migrateLegacyFabricatedSeeds()
        if (_memories.value.isEmpty()) {
            val defaults = generateDefaultSeedMemories()
            _memories.value = defaults
            persistMemories(defaults)
        }
    }

    private fun migrateLegacyFabricatedSeeds() {
        val legacySeedIds = setOf("seed_id_1", "seed_id_2", "seed_id_3", "seed_id_5", "seed_id_8", "seed_id_9")
        val current = _memories.value
        val cleaned = current.filterNot { item ->
            item.source == "system" && (
                item.id in legacySeedIds ||
                    item.content.contains("Elijah Limson", ignoreCase = true) ||
                    item.content.contains("MAU", ignoreCase = true) ||
                    item.content.contains("Michael Yakubu", ignoreCase = true) ||
                    item.content.contains("Gombe", ignoreCase = true)
                )
        }
        if (cleaned.size != current.size) {
            _memories.value = cleaned
            persistMemories(cleaned)
        }
    }

    @Volatile
    private var supabaseAiClient: SupabaseAiClient? = null

    fun attachSupabaseAiClient(client: SupabaseAiClient?) {
        supabaseAiClient = client
    }

    companion object {
        @Volatile
        private var instance: JarvisMemoryManager? = null

        fun getInstance(context: Context): JarvisMemoryManager =
            instance ?: synchronized(this) {
                instance ?: JarvisMemoryManager(context.applicationContext).also { instance = it }
            }
    }

    // ==========================================
    // 1. User Control & CRUD Operations
    // ==========================================

    fun setAutoCollectionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_COLLECT_ENABLED, enabled).apply()
        _isAutoCollectionEnabled.value = enabled
        Log.i(TAG, "Auto memory collection set to: $enabled")
    }

    fun saveMemory(
        category: MemoryCategory,
        key: String,
        content: String,
        source: String = "user_manual",
        retentionTier: MemoryRetentionTier = MemoryRetentionTier.LONG_TERM,
        expiresAtMillis: Long? = null
    ): JarvisMemoryItem {
        pruneExpiredMemories()
        val cleanKey = key.trim().take(80)
        val cleanContent = content.trim().take(500)
        if (cleanKey.isBlank() || cleanContent.isBlank()) {
            throw IllegalArgumentException("Memory key and content must not be blank.")
        }
        if (isSensitiveContent(cleanContent) || isSensitiveContent(cleanKey)) {
            throw IllegalArgumentException("Sensitive credentials or keys cannot be saved to memory.")
        }

        val existingIndex = _memories.value.indexOfFirst {
            it.key.equals(cleanKey, ignoreCase = true) || it.id == cleanKey
        }

        val item: JarvisMemoryItem
        val currentList = _memories.value.toMutableList()
        val now = System.currentTimeMillis()

        if (existingIndex >= 0) {
            val old = currentList[existingIndex]
            item = old.copy(
                categoryId = category.id,
                content = cleanContent,
                source = source,
                retentionTier = retentionTier.name,
                expiresAtMillis = if (retentionTier == MemoryRetentionTier.LONG_TERM) null else expiresAtMillis,
                updatedAtMillis = now
            )
            currentList[existingIndex] = item
        } else {
            item = JarvisMemoryItem(
                id = UUID.randomUUID().toString(),
                categoryId = category.id,
                key = cleanKey,
                content = cleanContent,
                confidence = 1.0f,
                source = source,
                isAutoCollected = (source == "conversation"),
                retentionTier = retentionTier.name,
                expiresAtMillis = if (retentionTier == MemoryRetentionTier.LONG_TERM) null else expiresAtMillis,
                createdAtMillis = now,
                updatedAtMillis = now
            )
            currentList.add(0, item)
        }

        _memories.value = currentList
        persistMemories(currentList)
        return item
    }

    fun saveTemporaryMemory(
        key: String,
        content: String,
        ttlMinutes: Int = 120,
        category: MemoryCategory = MemoryCategory.ONGOING_TASKS,
        source: String = "temporary_context"
    ): JarvisMemoryItem {
        val now = System.currentTimeMillis()
        val expiry = now + (ttlMinutes.coerceAtLeast(1) * 60_000L)
        return saveMemory(
            category = category,
            key = key,
            content = content,
            source = source,
            retentionTier = MemoryRetentionTier.TEMPORARY,
            expiresAtMillis = expiry
        )
    }

    fun promoteToLongTerm(idOrKey: String): Boolean {
        val currentList = _memories.value.toMutableList()
        val idx = currentList.indexOfFirst { it.id == idOrKey || it.key.equals(idOrKey, ignoreCase = true) }
        if (idx < 0) return false
        currentList[idx] = currentList[idx].copy(
            retentionTier = MemoryRetentionTier.LONG_TERM.name,
            expiresAtMillis = null,
            updatedAtMillis = System.currentTimeMillis()
        )
        _memories.value = currentList
        persistMemories(currentList)
        return true
    }

    @Synchronized
    fun pruneExpiredMemories(nowMillis: Long = System.currentTimeMillis()): Int {
        val currentList = _memories.value
        val active = currentList.filterNot { it.isExpired(nowMillis) }
        val removedCount = currentList.size - active.size
        if (removedCount > 0) {
            _memories.value = active
            persistMemories(active)
        }
        return removedCount
    }

    fun getActiveTemporaryMemories(nowMillis: Long = System.currentTimeMillis()): List<JarvisMemoryItem> {
        pruneExpiredMemories(nowMillis)
        return _memories.value.filter { it.tier == MemoryRetentionTier.TEMPORARY }
    }

    fun getLongTermMemories(nowMillis: Long = System.currentTimeMillis()): List<JarvisMemoryItem> {
        pruneExpiredMemories(nowMillis)
        return _memories.value.filter { it.tier == MemoryRetentionTier.LONG_TERM }
    }

    fun getRoutineMemories(): List<JarvisMemoryItem> {
        pruneExpiredMemories()
        return _memories.value.filter {
            it.category == MemoryCategory.GOALS_PLANS ||
                it.category == MemoryCategory.ONGOING_TASKS ||
                it.key.contains("routine", ignoreCase = true) ||
                it.content.contains("every ", ignoreCase = true)
        }
    }

    fun getProjectMemories(): List<JarvisMemoryItem> {
        pruneExpiredMemories()
        return _memories.value.filter { it.category == MemoryCategory.PROJECTS }
    }

    fun getImportantContactMemories(): List<JarvisMemoryItem> {
        pruneExpiredMemories()
        return _memories.value.filter { it.category == MemoryCategory.RELATIONSHIPS }
    }

    fun updateMemory(
        id: String,
        category: MemoryCategory,
        key: String,
        content: String
    ): Boolean {
        val cleanKey = key.trim().take(80)
        val cleanContent = content.trim().take(500)
        if (cleanKey.isBlank() || cleanContent.isBlank()) return false
        if (isSensitiveContent(cleanContent) || isSensitiveContent(cleanKey)) return false

        val currentList = _memories.value.toMutableList()
        val index = currentList.indexOfFirst { it.id == id }
        if (index < 0) return false

        val old = currentList[index]
        currentList[index] = old.copy(
            categoryId = category.id,
            key = cleanKey,
            content = cleanContent,
            updatedAtMillis = System.currentTimeMillis()
        )
        _memories.value = currentList
        persistMemories(currentList)
        return true
    }

    fun deleteMemory(id: String): Boolean {
        val currentList = _memories.value.toMutableList()
        val removed = currentList.removeAll { it.id == id }
        if (removed) {
            _memories.value = currentList
            persistMemories(currentList)
        }
        return removed
    }

    fun clearAllMemories() {
        _memories.value = emptyList()
        persistMemories(emptyList())
    }

    @Synchronized
    fun mergeRemoteMemories(remote: List<JarvisMemoryItem>): Int {
        if (remote.isEmpty()) return 0
        val current = _memories.value.toMutableList()
        var mergedCount = 0
        remote.forEach { r ->
            if (r.isExpired() || isSensitiveContent(r.content) || isSensitiveContent(r.key)) return@forEach
            val idx = current.indexOfFirst { it.id == r.id || it.key.equals(r.key, ignoreCase = true) }
            if (idx < 0) {
                current.add(0, r)
                mergedCount++
            } else if (r.updatedAtMillis > current[idx].updatedAtMillis && current[idx].source != "user_manual") {
                current[idx] = r
                mergedCount++
            }
        }
        if (mergedCount > 0) {
            _memories.value = current
            persistMemories(current)
        }
        return mergedCount
    }

    @Synchronized
    fun forgetMatchingMemories(query: String): List<JarvisMemoryItem> {
        val clean = query.trim().lowercase(Locale.ROOT)
        if (clean.length < 2) return emptyList()
        val matched = _memories.value.filter { item ->
            item.source != "system" && (
                item.key.lowercase(Locale.ROOT).contains(clean) ||
                    item.content.lowercase(Locale.ROOT).contains(clean)
                )
        }
        if (matched.isNotEmpty()) {
            val ids = matched.map { it.id }.toSet()
            val next = _memories.value.filterNot { it.id in ids }
            _memories.value = next
            persistMemories(next)
        }
        return matched
    }

    fun resetToDefaults() {
        val defaults = generateDefaultSeedMemories()
        _memories.value = defaults
        persistMemories(defaults)
    }

    // ==========================================
    // 2. Intelligent Memory Extraction
    // ==========================================

    @Synchronized
    fun extractAndSaveMemories(userMessage: String, aiReply: String) {
        if (!_isAutoCollectionEnabled.value) return
        val text = userMessage.trim()
        if (text.length < 10) return
        if (isSensitiveContent(text) || isSensitiveContent(aiReply)) return

        val lower = text.lowercase(Locale.ROOT)
        if (isTransientQuery(lower) || isHypotheticalOrExampleStatement(lower)) return

        runCatching {
            val candidate = extractMemoryCandidate(text, lower)
            if (candidate != null) {
                saveCandidateWithDeduplication(candidate)
            }
        }.onFailure { Log.w(TAG, "Memory extraction skipped", it) }
    }

    /**
     * Distinguishes hypotheticals, classroom examples, roleplay, and questions from real user facts.
     */
    fun isHypotheticalOrExampleStatement(lower: String): Boolean {
        val trimmed = lower.trim()
        val cues = listOf(
            "suppose ", "suppose i", "suppose you", "imagine ", "for example", "e.g.",
            "let's say", "lets say", "hypothetically", "pretend ", "what if ", "if i were",
            "if someone ", "assume that ", "as an example", "in a story", "in this problem"
        )
        return cues.any { trimmed.contains(it) }
    }

    /**
     * Extracts an explicit preferred form of address if user states e.g.
     * "Jarvis, don't call me Boss again; call me Elijah" or "call me Sir".
     */
    fun parsePreferredAddressRequest(rawInput: String): String? {
        val clean = rawInput.trim()
        val lower = clean.lowercase()

        val matches = Regex(
            "(?:call\\s+me|address\\s+me\\s+as)\\s+([A-Za-z][A-Za-z\\s'-]{1,25}?)(?:[,.;!?]|\\s+instead|\\s+from\\s+now|$)",
            RegexOption.IGNORE_CASE
        ).findAll(clean).toList()

        val validMatches = matches.filter { m ->
            val g = m.groupValues.getOrNull(1)?.trim()?.lowercase().orEmpty()
            g !in setOf("boss", "me", "that", "it", "boss anymore")
        }

        val targetMatch = validMatches.lastOrNull()
        val extracted = targetMatch?.groupValues?.getOrNull(1)?.trim()?.trimEnd('.', ',', '!', ';')

        if (!extracted.isNullOrBlank() && extracted.lowercase() !in setOf("boss", "maybe", "later", "back", "on", "when")) {
            return extracted
        }

        val hasNegative = lower.contains("don't call me") || lower.contains("dont call me") ||
            lower.contains("stop calling me") || lower.contains("never call me")

        if (hasNegative || lower.contains("call me sir")) {
            return "Sir"
        }
        return null
    }

    private data class MemoryCandidate(
        val category: MemoryCategory,
        val key: String,
        val content: String,
        val confidence: Float = 0.9f
    )

    @Synchronized
    fun recordExplicitCorrection(correctionStatement: String) {
        val clean = correctionStatement.trim().take(260)
        if (clean.length < 4 || isSensitiveContent(clean)) return
        saveCandidateWithDeduplication(
            MemoryCandidate(
                category = MemoryCategory.USER_PREFERENCES,
                key = "User Correction #${(clean.hashCode() and 0x7FFFFFFF) % 97}",
                content = "Rule from user correction: $clean",
                confidence = 1.0f
            )
        )
    }

    private fun extractMemoryCandidate(original: String, lower: String): MemoryCandidate? {
        return when {
            // 0. Explicit User Corrections & Standing Rules (highest retention priority)
            lower.startsWith("no, ") || lower.startsWith("no ") && lower.contains("meant") ||
                lower.contains("not that") || lower.contains("that's wrong") ||
                lower.contains("you misunderstood") || lower.contains("i meant ") ||
                lower.startsWith("remember:") || lower.startsWith("remember that ") -> {
                MemoryCandidate(
                    MemoryCategory.USER_PREFERENCES,
                    "User Correction",
                    original.take(250),
                    confidence = 1.0f
                )
            }
            // 1. User preferences
            lower.contains("i prefer ") || lower.contains("i like ") || lower.contains("my favorite ") -> {
                val statement = cleanStatement(original, listOf("i prefer", "i like", "my favorite"))
                val key = extractKeyFromPreference(lower)
                MemoryCandidate(MemoryCategory.USER_PREFERENCES, key, statement)
            }
            lower.contains("always explain ") || lower.contains("never use ") || lower.contains("don't use ") ||
                lower.contains("stop using ") || lower.contains("always use ") -> {
                MemoryCandidate(
                    MemoryCategory.USER_PREFERENCES,
                    "Instruction Preference",
                    original.take(200)
                )
            }
            lower.contains("call me ") -> {
                val name = original.substringAfter("call me ").take(40).trim().trimEnd('.', '!')
                MemoryCandidate(MemoryCategory.USER_PREFERENCES, "Preferred Name / Alias", "Call the user: $name")
            }

            // 2. Education & Learning
            lower.contains("i am taking ") || lower.contains("studying ") || lower.contains("my exam ") || lower.contains("in class today") -> {
                val key = if (lower.contains("exam")) "Upcoming Exam" else "Academic Topic"
                MemoryCandidate(MemoryCategory.EDUCATION_LEARNING, key, original.take(250))
            }
            lower.contains("passed ") || lower.contains("scored ") -> {
                MemoryCandidate(MemoryCategory.EDUCATION_LEARNING, "Academic Milestone", original.take(200))
            }
            lower.contains("mee ") || lower.contains("mth ") || lower.contains("gst ") -> {
                if (lower.contains("test") || lower.contains("assignment") || lower.contains("formula")) {
                    MemoryCandidate(MemoryCategory.EDUCATION_LEARNING, "Course Note", original.take(250))
                } else null
            }

            // 3. Projects & Engineering
            lower.contains("building ") || lower.contains("working on ") || lower.contains("my project ") || lower.contains("in my code") -> {
                val statement = cleanStatement(original, listOf("working on", "building", "my project is"))
                val key = if (lower.contains("github") || lower.contains("repo")) "Repository / Software" else "Ongoing Project"
                MemoryCandidate(MemoryCategory.PROJECTS, key, statement)
            }
            lower.contains("created a ") || lower.contains("designing a ") -> {
                MemoryCandidate(MemoryCategory.PROJECTS, "Engineering Design", original.take(250))
            }

            // 4. Relationships & People
            lower.contains("best friend") || lower.contains("close friend") -> {
                MemoryCandidate(MemoryCategory.RELATIONSHIPS, "Best Friend / Inner Circle", original.take(220))
            }
            lower.contains("my friend ") || lower.contains("my lecturer ") || lower.contains("my teammate ") || lower.contains("my brother ") || lower.contains("my sister ") -> {
                val key = when {
                    lower.contains("lecturer") -> "Academic Lecturer"
                    lower.contains("teammate") -> "Project Teammate"
                    else -> "Personal Circle"
                }
                MemoryCandidate(MemoryCategory.RELATIONSHIPS, key, original.take(200))
            }
            (lower.contains("number is ") || lower.contains("phone is ")) && Regex("\\d{6,}").containsMatchIn(lower) -> {
                MemoryCandidate(MemoryCategory.RELATIONSHIPS, "Saved Phone Number", original.take(200))
            }

            // 5. Goals & Plans
            lower.contains("my goal is ") || lower.contains("i want to ") || lower.contains("planning to ") -> {
                val key = if (lower.contains("graduate") || lower.contains("score") || lower.contains("exam")) "Academic Goal" else "Personal Plan"
                MemoryCandidate(MemoryCategory.GOALS_PLANS, key, original.take(250))
            }

            // 6. Technical Configurations
            lower.contains("my phone is ") || lower.contains("using python ") || lower.contains("running on ") || lower.contains("my laptop ") -> {
                MemoryCandidate(MemoryCategory.TECHNICAL_CONFIG, "System / Dev Environment", original.take(200))
            }

            // 7. Ongoing Tasks
            lower.contains("need to submit ") || lower.contains("deadline is ") || lower.contains("must complete ") -> {
                MemoryCandidate(MemoryCategory.ONGOING_TASKS, "Assignment / Deadline", original.take(200))
            }

            // 8. Personal Context
            lower.contains("i live in ") || lower.contains("i am in ") || lower.contains("my department is ") ||
                lower.contains("my birthday") || lower.contains("my hobby") || lower.contains("my hobbies") -> {
                val key = when {
                    lower.contains("live") || lower.contains("city") -> "Home Location"
                    lower.contains("birthday") -> "Birthday"
                    lower.contains("hobby") || lower.contains("hobbies") -> "Hobbies & Interests"
                    else -> "Personal Background"
                }
                MemoryCandidate(MemoryCategory.PERSONAL_CONTEXT, key, original.take(200))
            }

            else -> null
        }
    }

    private fun saveCandidateWithDeduplication(candidate: MemoryCandidate) {
        val currentList = _memories.value.toMutableList()
        val existingIndex = currentList.indexOfFirst {
            it.categoryId == candidate.category.id &&
            (it.key.equals(candidate.key, ignoreCase = true) ||
             calculateTokenOverlap(it.key, candidate.key) > 0.6f)
        }

        val now = System.currentTimeMillis()
        if (existingIndex >= 0) {
            val old = currentList[existingIndex]
            val updated = old.copy(
                content = candidate.content,
                source = "conversation",
                updatedAtMillis = now
            )
            currentList[existingIndex] = updated
            Log.d(TAG, "Updated existing memory key: ${updated.key}")
        } else {
            val newMemory = JarvisMemoryItem(
                id = UUID.randomUUID().toString(),
                categoryId = candidate.category.id,
                key = candidate.key,
                content = candidate.content,
                confidence = candidate.confidence,
                source = "conversation",
                isAutoCollected = true,
                createdAtMillis = now,
                updatedAtMillis = now
            )
            currentList.add(0, newMemory)
            Log.d(TAG, "Created new memory: ${newMemory.key}")
        }

        _memories.value = currentList
        persistMemories(currentList)
    }

    // ==========================================
    // 3. Intelligent Memory Retrieval
    // ==========================================

    suspend fun retrieveRelevantMemoriesSemantic(query: String, maxItems: Int = 6): List<JarvisMemoryItem> {
        pruneExpiredMemories()
        val all = _memories.value
        if (all.isEmpty()) return emptyList()

        val candidatePool = if (all.size <= 16) all else retrieveRelevantMemories(query, maxItems = 14)
        val client = supabaseAiClient
        if (client != null && client.isConfigured() && candidatePool.size >= 2) {
            val docs = candidatePool.map { "[${it.tier.name} • ${it.category.displayName}] ${it.key}: ${it.content}" }
            val reranked = runCatching {
                client.requestCohereRerank(query, docs, topN = minOf(maxItems, candidatePool.size))
            }.getOrNull()
            if (!reranked.isNullOrEmpty()) {
                return reranked.map { (idx, _) -> candidatePool[idx] }.take(maxItems)
            }
        }
        return retrieveRelevantMemories(query, maxItems = maxItems)
    }

    fun retrieveRelevantMemories(query: String, maxItems: Int = 6): List<JarvisMemoryItem> {
        pruneExpiredMemories()
        val all = _memories.value
        if (all.isEmpty()) return emptyList()

        val cleanQuery = query.lowercase(Locale.ROOT)
        val queryTokens = tokenize(cleanQuery)
        if (queryTokens.isEmpty()) return all.take(maxItems)

        val scored = all.map { item ->
            val score = scoreMemoryRelevance(item, cleanQuery, queryTokens)
            item to score
        }

        // Return only items with positive relevance, sorted descending
        return scored
            .filter { it.second > 0.15f }
            .sortedByDescending { it.second }
            .map { it.first }
            .take(maxItems)
    }

    private fun scoreMemoryRelevance(
        item: JarvisMemoryItem,
        queryLower: String,
        queryTokens: Set<String>
    ): Float {
        var score = 0.0f
        val itemKeyLower = item.key.lowercase(Locale.ROOT)
        val itemContentLower = item.content.lowercase(Locale.ROOT)

        // Direct phrase match
        if (queryLower.contains(itemKeyLower) || itemKeyLower.contains(queryLower)) {
            score += 1.5f
        }

        // Token matches on key and content
        val keyTokens = tokenize(itemKeyLower)
        val contentTokens = tokenize(itemContentLower)

        val keyOverlap = queryTokens.intersect(keyTokens).size.toFloat()
        val contentOverlap = queryTokens.intersect(contentTokens).size.toFloat()

        score += (keyOverlap * 0.8f)
        score += (contentOverlap * 0.35f)

        // Category relevance weighting based on query domain
        when (item.category) {
            MemoryCategory.USER_PREFERENCES -> {
                if (queryLower.contains("how should") || queryLower.contains("tone") || queryLower.contains("prefer") || queryLower.contains("explain")) {
                    score += 0.8f
                }
            }
            MemoryCategory.EDUCATION_LEARNING -> {
                if (queryLower.contains("exam") || queryLower.contains("study") || queryLower.contains("course") ||
                    queryLower.contains("formula") || queryLower.contains("university") || queryLower.contains("class") ||
                    queryLower.contains("mechanic") || queryLower.contains("thermo")
                ) {
                    score += 0.9f
                }
            }
            MemoryCategory.PROJECTS, MemoryCategory.TECHNICAL_CONFIG -> {
                if (queryLower.contains("project") || queryLower.contains("code") || queryLower.contains("build") ||
                    queryLower.contains("api") || queryLower.contains("android") || queryLower.contains("app")
                ) {
                    score += 0.85f
                }
            }
            MemoryCategory.RELATIONSHIPS -> {
                if (queryLower.contains("friend") || queryLower.contains("who is") || queryLower.contains("michael") ||
                    queryLower.contains("david") || queryLower.contains("simon")
                ) {
                    score += 1.2f
                }
            }
            MemoryCategory.GOALS_PLANS, MemoryCategory.ONGOING_TASKS -> {
                if (queryLower.contains("task") || queryLower.contains("deadline") || queryLower.contains("plan") || queryLower.contains("goal")) {
                    score += 0.8f
                }
            }
            MemoryCategory.PERSONAL_CONTEXT -> {
                if (queryLower.contains("where") || queryLower.contains("who") || queryLower.contains("gombe") || queryLower.contains("yola")) {
                    score += 0.7f
                }
            }
        }

        return score
    }

    fun formatMemoriesForPrompt(memories: List<JarvisMemoryItem>): String {
        if (memories.isEmpty()) return ""
        val active = memories.filterNot { it.isExpired() }
        if (active.isEmpty()) return ""
        val grouped = active.groupBy { it.category }
        val sb = StringBuilder()
        grouped.forEach { (cat, items) ->
            sb.append("• [${cat.displayName.uppercase(Locale.ROOT)}]:\n")
            items.forEach { item ->
                val tierTag = if (item.tier == MemoryRetentionTier.TEMPORARY) "[TEMP] " else ""
                sb.append("  - $tierTag${item.key}: ${item.content}\n")
            }
        }
        return sb.toString().trimEnd()
    }

    // ==========================================
    // 4. Short-Term Memory & Pronoun Resolution
    // ==========================================

    fun resolvePronounReference(
        phrase: String,
        recentHistory: List<ChatMessageRecord>
    ): Pair<String?, String?> {
        val lower = phrase.lowercase(Locale.ROOT)
        val userAssistantTurns = recentHistory
            .filter { it.text.isNotBlank() }
            .takeLast(4)

        if (userAssistantTurns.isEmpty()) return null to null
        val lastModelMessage = userAssistantTurns.lastOrNull { MessageSender.fromRaw(it.sender) == MessageSender.JARVIS }
        val lastUserMessage = userAssistantTurns.lastOrNull { MessageSender.fromRaw(it.sender) == MessageSender.USER }

        val subject = lastUserMessage?.text?.take(60) ?: lastModelMessage?.text?.take(60)

        return when {
            lower.contains("what about it") || lower.contains("explain that") || lower.contains("continue that") || lower.contains("why is that") -> {
                "Topic" to subject
            }
            lower.contains("who is he") || lower.contains("what about him") || lower.contains("call him") -> {
                "Person" to subject
            }
            lower.contains("who is she") || lower.contains("what about her") || lower.contains("call her") -> {
                "Person" to subject
            }
            else -> null to null
        }
    }

    fun buildSummarizedConversationRecap(
        history: List<ChatMessageRecord>,
        maxRecentDetailed: Int = 8
    ): String {
        val nonBlank = history.filter { it.text.isNotBlank() }
        if (nonBlank.size <= maxRecentDetailed) return ""

        val earlierMessages = nonBlank.dropLast(maxRecentDetailed).takeLast(12)
        if (earlierMessages.isEmpty()) return ""

        val recapItems = earlierMessages.chunked(2).mapNotNull { pair ->
            val u = pair.firstOrNull { MessageSender.fromRaw(it.sender) == MessageSender.USER }?.text?.take(60)
            val a = pair.firstOrNull { MessageSender.fromRaw(it.sender) == MessageSender.JARVIS }?.text?.take(70)
            if (!u.isNullOrBlank()) "User asked: \"$u\" -> JARVIS summarized/answered: \"${a.orEmpty()}\"" else null
        }

        return if (recapItems.isNotEmpty()) {
            "EARLIER CONVERSATION RECAP (maintain continuity):\n" + recapItems.joinToString("\n") { "- $it" }
        } else ""
    }

    // ==========================================
    // 5. Privacy & Sensitive Content Filter
    // ==========================================

    private fun isSensitiveContent(text: String): Boolean {
        val lower = text.lowercase(Locale.ROOT)
        // Detect OpenAI, Groq, OpenRouter, Tavily, Cohere, Google API keys, Bearer tokens, private keys
        if (text.contains("AIzaSy", ignoreCase = false)) return true
        if (text.contains("gsk_", ignoreCase = false) && text.length > 20) return true
        if (text.contains("sk-or-v1-", ignoreCase = false)) return true
        if (text.contains("tvly-", ignoreCase = false)) return true
        if (text.contains("sb_secret_", ignoreCase = false)) return true
        if (text.contains("sk-", ignoreCase = false) && text.length > 25) return true
        if (text.contains("eyJhbGci", ignoreCase = false)) return true
        if (lower.contains("bearer ") && text.length > 30) return true
        if (lower.contains("private_key") || lower.contains("client_secret")) return true
        if (lower.contains("password:") || lower.contains("my password is")) return true
        if (lower.contains("pin:") || lower.contains("credit card") || lower.contains("cvv")) return true
        return false
    }

    private fun isTransientQuery(lower: String): Boolean {
        val transientPhrases = listOf(
            "hello", "hi", "hey", "good morning", "good evening", "ok", "okay",
            "thank you", "thanks", "what time is it", "turn on flash", "turn off flash",
            "open camera", "play music", "lock screen", "battery level"
        )
        return transientPhrases.any { lower == it || lower == "$it jarvis" }
    }

    // ==========================================
    // 6. Persistence & Serialization
    // ==========================================

    private fun persistMemories(list: List<JarvisMemoryItem>) {
        runCatching {
            val jsonArray = JSONArray()
            list.forEach { item ->
                jsonArray.put(JSONObject().apply {
                    put("id", item.id)
                    put("userId", item.userId)
                    put("categoryId", item.categoryId)
                    put("key", item.key)
                    put("content", item.content)
                    put("confidence", item.confidence.toDouble())
                    put("source", item.source)
                    put("isAutoCollected", item.isAutoCollected)
                    put("retentionTier", item.retentionTier)
                    if (item.expiresAtMillis != null) {
                        put("expiresAtMillis", item.expiresAtMillis)
                    }
                    put("createdAtMillis", item.createdAtMillis)
                    put("updatedAtMillis", item.updatedAtMillis)
                })
            }
            prefs.edit().putString(KEY_MEMORIES_JSON, jsonArray.toString()).apply()
        }.onFailure { Log.e(TAG, "Failed to persist memories", it) }
    }

    private fun loadMemories(): List<JarvisMemoryItem> {
        val raw = prefs.getString(KEY_MEMORIES_JSON, null) ?: return emptyList()
        val now = System.currentTimeMillis()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                val expiry = if (obj.has("expiresAtMillis") && !obj.isNull("expiresAtMillis")) {
                    obj.optLong("expiresAtMillis")
                } else null
                JarvisMemoryItem(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    userId = obj.optString("userId", ""),
                    categoryId = obj.optString("categoryId", MemoryCategory.PERSONAL_CONTEXT.id),
                    key = obj.optString("key", "General Context"),
                    content = obj.optString("content", ""),
                    confidence = obj.optDouble("confidence", 1.0).toFloat(),
                    source = obj.optString("source", "conversation"),
                    isAutoCollected = obj.optBoolean("isAutoCollected", true),
                    retentionTier = obj.optString("retentionTier", MemoryRetentionTier.LONG_TERM.name),
                    expiresAtMillis = expiry,
                    createdAtMillis = obj.optLong("createdAtMillis", now),
                    updatedAtMillis = obj.optLong("updatedAtMillis", now)
                )
            }.filter { it.content.isNotBlank() && !it.isExpired(now) }
        }.getOrDefault(emptyList())
    }

    // ==========================================
    // 7. Seed Memories (First-Principles Foundation)
    // ==========================================

    private fun generateDefaultSeedMemories(): List<JarvisMemoryItem> {
        val now = System.currentTimeMillis()
        return listOf(
            JarvisMemoryItem(
                id = "seed_sys_pref",
                categoryId = MemoryCategory.USER_PREFERENCES.id,
                key = "Preferred Address & Style",
                content = "Default address is Sir unless customized. Clear first-principles explanations and warm concise replies.",
                confidence = 1.0f,
                source = "system",
                isAutoCollected = false,
                createdAtMillis = now,
                updatedAtMillis = now
            ),
            JarvisMemoryItem(
                id = "seed_sys_context",
                categoryId = MemoryCategory.PERSONAL_CONTEXT.id,
                key = "Personal Context Management",
                content = "User profile and personal preferences are managed securely and updated via conversational interactions.",
                confidence = 1.0f,
                source = "system",
                isAutoCollected = false,
                createdAtMillis = now,
                updatedAtMillis = now
            ),
            JarvisMemoryItem(
                id = "seed_sys_learning",
                categoryId = MemoryCategory.EDUCATION_LEARNING.id,
                key = "Learning & Problem Solving",
                content = "First-principles explanations with explicit formulas, step-by-step derivations, and proper engineering units.",
                confidence = 1.0f,
                source = "system",
                isAutoCollected = false,
                createdAtMillis = now,
                updatedAtMillis = now
            ),
            JarvisMemoryItem(
                id = "seed_sys_projects",
                categoryId = MemoryCategory.PROJECTS.id,
                key = "Project Tracking",
                content = "Engineering designs, research topics, and workflows are tracked with milestone checkpoints.",
                confidence = 1.0f,
                source = "system",
                isAutoCollected = false,
                createdAtMillis = now,
                updatedAtMillis = now
            ),
            JarvisMemoryItem(
                id = "seed_sys_relations",
                categoryId = MemoryCategory.RELATIONSHIPS.id,
                key = "Contact & Communication Privacy",
                content = "Emergency contacts and personal communications are handled with strict device privacy and no data leakage.",
                confidence = 1.0f,
                source = "system",
                isAutoCollected = false,
                createdAtMillis = now,
                updatedAtMillis = now
            ),
            JarvisMemoryItem(
                id = "seed_sys_goals",
                categoryId = MemoryCategory.GOALS_PLANS.id,
                key = "Goals & Schedule Prioritization",
                content = "Academic commitments, exams, and daily priorities take precedence in automated schedule reminders.",
                confidence = 1.0f,
                source = "system",
                isAutoCollected = false,
                createdAtMillis = now,
                updatedAtMillis = now
            ),
            JarvisMemoryItem(
                id = "seed_sys_tech",
                categoryId = MemoryCategory.TECHNICAL_CONFIG.id,
                key = "System Architecture & Routing",
                content = "Multi-provider AI routing, offline neural fallback, and persistent background execution via Android services.",
                confidence = 1.0f,
                source = "system",
                isAutoCollected = false,
                createdAtMillis = now,
                updatedAtMillis = now
            ),
            JarvisMemoryItem(
                id = "seed_sys_tasks",
                categoryId = MemoryCategory.ONGOING_TASKS.id,
                key = "Autonomous Task Execution",
                content = "Background research, timers, and device actions continue safely even when the main app is closed.",
                confidence = 1.0f,
                source = "system",
                isAutoCollected = false,
                createdAtMillis = now,
                updatedAtMillis = now
            ),
            JarvisMemoryItem(
                id = "seed_sys_safety",
                categoryId = MemoryCategory.TECHNICAL_CONFIG.id,
                key = "Android Policy & Security Compliance",
                content = "Zero unauthorized data sharing, respectful background execution, and strict Android sandbox compliance.",
                confidence = 1.0f,
                source = "system",
                isAutoCollected = false,
                createdAtMillis = now,
                updatedAtMillis = now
            )
        )
    }

    // ==========================================
    // 8. String Utility Helpers
    // ==========================================

    private fun cleanStatement(original: String, triggers: List<String>): String {
        var res = original
        for (trigger in triggers) {
            val idx = res.indexOf(trigger, ignoreCase = true)
            if (idx >= 0) {
                res = res.substring(idx + trigger.length).trim()
            }
        }
        return res.take(300).trimEnd('.', '!')
    }

    private fun extractKeyFromPreference(lower: String): String {
        return when {
            lower.contains("language") || lower.contains("python") || lower.contains("kotlin") -> "Programming Language Preference"
            lower.contains("tone") || lower.contains("accent") || lower.contains("voice") -> "Voice & Tone Preference"
            lower.contains("model") || lower.contains("groq") || lower.contains("gemini") -> "AI Model Preference"
            lower.contains("dark mode") || lower.contains("theme") -> "Visual Theme Preference"
            else -> "User Preference"
        }
    }

    private fun tokenize(text: String): Set<String> {
        val stopWords = setOf("the", "a", "an", "is", "in", "at", "to", "for", "of", "and", "or", "my", "i", "me", "you", "it", "with")
        return text.split(Regex("[^a-zA-Z0-9_]+"))
            .filter { it.length > 2 && !stopWords.contains(it) }
            .toSet()
    }

    private fun calculateTokenOverlap(s1: String, s2: String): Float {
        val t1 = tokenize(s1.lowercase(Locale.ROOT))
        val t2 = tokenize(s2.lowercase(Locale.ROOT))
        if (t1.isEmpty() || t2.isEmpty()) return 0.0f
        val intersection = t1.intersect(t2).size
        return (2.0f * intersection) / (t1.size + t2.size)
    }
}
