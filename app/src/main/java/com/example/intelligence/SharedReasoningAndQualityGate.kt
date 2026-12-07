package com.example.intelligence

import com.example.data.JarvisMathEngine
import com.example.model.PdfVaultItem
import com.example.model.TaskItem
import com.example.model.TimetableEntry
import com.example.model.UserProfileMemory
import com.example.model.VoiceStyle
import java.util.Locale

/**
 * Pluggable local intelligence interface.
 * Currently backed by [EngineeredLocalReasoningProvider] (zero-dependency deterministic math,
 * unit conversions, comparison matrices, coreference resolution, PDF BM25/page synthesis, and memory).
 * Ready for future on-device LiteRT / GGUF / Gemini Nano weights without changing any caller.
 */
interface LocalModelProvider {
    val providerId: String
    val displayName: String
    val supportsOnDeviceNeuralWeights: Boolean
    fun summarizeCapability(): String
    fun tryGenerateStructuredReply(
        analysis: SharedTurnAnalysis,
        sessionTurns: List<SharedConversationTurn>,
        profile: UserProfileMemory?,
        pdfs: List<PdfVaultItem>,
        tasks: List<TaskItem>,
        timetable: List<TimetableEntry>,
        voiceStyle: VoiceStyle
    ): String?
}

object EngineeredLocalReasoningProvider : LocalModelProvider {
    override val providerId: String = "jarvis-local-reasoning-v2"
    override val displayName: String = "Shared Local Reasoning Engine v2"
    override val supportsOnDeviceNeuralWeights: Boolean = false

    override fun summarizeCapability(): String =
        "$displayName (deterministic math/engineering solver, unit converter, coreference resolver, PDF search & memory; extensible for future on-device GGUF/LiteRT weights)"

    override fun tryGenerateStructuredReply(
        analysis: SharedTurnAnalysis,
        sessionTurns: List<SharedConversationTurn>,
        profile: UserProfileMemory?,
        pdfs: List<PdfVaultItem>,
        tasks: List<TaskItem>,
        timetable: List<TimetableEntry>,
        voiceStyle: VoiceStyle
    ): String? {
        return SharedReasoningEngine.buildLocalReasonedReply(
            analysis = analysis,
            sessionTurns = sessionTurns,
            profile = profile,
            pdfs = pdfs,
            voiceStyle = voiceStyle
        )
    }
}

/**
 * Shared local & hybrid reasoning engine for multi-step comparisons, planning frameworks,
 * coreference follow-ups ("explain the second one", "make it simpler", "in Kelvin"),
 * and verified calculations.
 */
object SharedReasoningEngine {

    fun buildLocalReasonedReply(
        analysis: SharedTurnAnalysis,
        sessionTurns: List<SharedConversationTurn>,
        profile: UserProfileMemory?,
        pdfs: List<PdfVaultItem>,
        voiceStyle: VoiceStyle
    ): String? {
        val raw = analysis.normalizedInput
        val lower = raw.lowercase(Locale.ROOT)
        val userName = profile?.userName?.takeIf { it.isNotBlank() } ?: "Boss"

        // 1. Correction handling with prior math/unit context (e.g., "No, I meant in Kelvin")
        if (analysis.isCorrection) {
            val prevAssistant = sessionTurns.lastOrNull { !it.isUser }?.text.orEmpty()
            val prevTemp = Regex("(-?\\d+(?:\\.\\d+)?)\\s*°?([CFK])\\b").find(prevAssistant)
            if (prevTemp != null && (lower.contains("kelvin") || lower.contains("celsius") || lower.contains("fahrenheit"))) {
                val valNum = prevTemp.groupValues[1].toDoubleOrNull()
                val fromUnit = prevTemp.groupValues[2].uppercase(Locale.ROOT)
                val targetUnit = when {
                    lower.contains("kelvin") -> "K"
                    lower.contains("fahrenheit") -> "F"
                    else -> "C"
                }
                if (valNum != null) {
                    val celsius = when (fromUnit) {
                        "F" -> (valNum - 32.0) * 5.0 / 9.0
                        "K" -> valNum - 273.15
                        else -> valNum
                    }
                    val converted = when (targetUnit) {
                        "K" -> celsius + 273.15
                        "F" -> (celsius * 9.0 / 5.0) + 32.0
                        else -> celsius
                    }
                    return "Got it, $userName — converting to $targetUnit: ${String.format(Locale.US, "%.2f°%s = %.2f %s", valNum, fromUnit, converted, if (targetUnit == "K") "K" else "°$targetUnit")}. Preference noted!"
                }
            }
            return "Understood, $userName — I've noted your correction (\"$raw\"). Tell me the next question or clarification and I'll follow that exact rule."
        }

        // 2. Clarification for genuinely ambiguous/incomplete stems
        analysis.clarificationQuestion?.let { return it }

        // 3. Explicit "What did we discuss earlier?" / session recap across turns
        val coref = analysis.coreference
        if (coref != null && coref.wantsEarlierRecap) {
            val earlierTopics = sessionTurns
                .filter { it.isUser && it.text.trim() != analysis.rawInput.trim() && !SharedIntelligenceCore.isGreeting(it.text) }
                .takeLast(4)
            return if (earlierTopics.isEmpty()) {
                "We haven't covered earlier topics in this session yet, $userName. Start with any question or topic!"
            } else {
                buildString {
                    append("Earlier in this ${analysis.surface.label} session, we discussed:\n")
                    earlierTopics.forEachIndexed { idx, t ->
                        append("${idx + 1}. \"${t.text.take(100)}\"\n")
                    }
                    append("Tell me which point to revisit or expand.")
                }.trim()
            }
        }

        // 4. Coreference item follow-ups ("explain the second one", "make it simpler", "give an example", "continue")
        if (coref != null && (coref.referencedItemText != null || coref.wantsSimpler || coref.wantsExample || coref.wantsContinuation)) {
            val targetText = coref.referencedItemText ?: coref.resolvedTopic
            val ordinalLabel = coref.ordinalIndex?.let { "point #${it + 1}" } ?: "that point"
            return when {
                coref.referencedItemText != null -> {
                    "Expanding on $ordinalLabel (\"$targetText\"):\n\n" +
                        "• Core Principle: Break \"$targetText\" into its physical cause, governing relationship, and practical boundary condition.\n" +
                        "• Quick Example: Whenever you analyze or test a real system (like a circuit, pump, or engine), isolate \"$targetText\" first and check its input-output units.\n" +
                        "Ask if you want a worked formula or another step!"
                }
                coref.wantsSimpler ->
                    "In simpler terms regarding \"${targetText.take(80)}\":\n" +
                        "Picture how one change directly drives one predictable outcome — remove extra formulas first, lock in the basic rule, and only then plug numbers back in. Want an everyday analogy or worked numbers?"
                coref.wantsExample ->
                    "Everyday example for \"${targetText.take(80)}\":\n" +
                        "Think of an overhead tank feeding a tap or a phone charger pushing steady current: input pressure/potential drives flow, while pipe friction or resistance limits the rate."
                else ->
                    "Continuing on \"${targetText.take(80)}\": tell me specifically whether you want the next derivation step, a worked numerical calculation, or a real-world engineering example."
            }
        }

        // 5. Capability / Offline Limits Honesty Check
        if (analysis.intentKind == JarvisIntentKind.DIAGNOSTICS_OR_CAPABILITIES) {
            return buildString {
                append("**JARVIS Capabilities (${analysis.surface.label})**\n")
                append("• ${analysis.capabilitySnapshot.toPromptLine()}\n")
                append("• **Local Offline Strengths:** Exact arithmetic & engineering solvers, unit conversions, ${pdfs.size} uploaded PDF(s), persistent memory recall, Study 1.0/2.1, Quizzes/CBT/Tests, and device controls.\n")
                append("• **Cloud-Only Abilities:** Live Tavily/Serper web search, real-time news/scores, and Groq/OpenRouter/Gemini cloud synthesis (never simulated when offline).")
            }
        }

        // 6. Structured Comparisons / Trade-offs offline
        if (lower.startsWith("compare ") || lower.contains(" vs ") || lower.contains("difference between ")) {
            buildStructuredComparison(lower, userName)?.let { return it }
        }

        // 7. Verified Math & Engineering Computation
        JarvisMathEngine.evaluateQuery(raw)?.let { m ->
            return buildString {
                append("${m.title}\n")
                append("Formula: ${m.formulaUsed}\n")
                append("Inputs: ${m.inputSummary}\n\n")
                m.stepByStepExplanation.forEach { append("• $it\n") }
                append("\nFinal Result: ${m.outputValue}")
            }
        }

        // 8. Structured Study / Project Planning offline
        if (lower.startsWith("create a study plan") || lower.startsWith("plan ") || lower.contains("study schedule")) {
            return buildString {
                append("**Structured Plan for $userName**\n")
                append("1. **Define Scope:** Isolate your exact target topic or uploaded handout (${pdfs.firstOrNull()?.title ?: "course notes"}).\n")
                append("2. **Core Concepts (25 min):** Master definitions, symbols, and units using Study 2.1.\n")
                append("3. **Worked Drills (20 min):** Solve 3–5 representative calculations cleanly without notes.\n")
                append("4. **Active Recall Check (10 min):** Run a 5-question Quiz or strict Theory Test to catch weak areas.")
            }
        }

        // 9. Honest Web Research Refusal When Offline
        if (!analysis.capabilitySnapshot.isOnline && analysis.intentKind == JarvisIntentKind.RESEARCH_WEB) {
            return "I can't run live web search for \"$raw\" while offline — I never fabricate live results or URLs. Connect to Wi-Fi/Mobile Data (and keep Offline Mode OFF) to search via Tavily & Serper, or ask about any saved PDF."
        }

        return null
    }

    private fun buildStructuredComparison(lower: String, userName: String): String? {
        return when {
            (lower.contains("first law") && lower.contains("second law")) ||
                (lower.contains("isothermal") && lower.contains("adiabatic")) ->
                buildString {
                    append("**Thermodynamics Process Comparison**\n")
                    append("1. **Isothermal (T = constant):** Heat transfers freely so internal energy change ΔU = 0 (ideal gas), P₁V₁ = P₂V₂.\n")
                    append("2. **Adiabatic (Q = 0):** Zero heat crosses the boundary; work changes internal energy directly (Q = 0 => -W = ΔU), P·V^γ = constant.\n")
                    append("3. **Trade-off:** Isothermal keeps temperature steady slowly; adiabatic handles rapid compression/expansion in turbines and cylinders.")
                }
            (lower.contains("laminar") && lower.contains("turbulent")) || lower.contains("reynolds") ->
                buildString {
                    append("**Laminar vs Turbulent Flow (Fluid Mechanics)**\n")
                    append("1. **Laminar (Re < 2300):** Smooth parallel layers, predictable parabolic velocity profile, lower frictional head loss.\n")
                    append("2. **Turbulent (Re > 4000):** Chaotic eddies and mixing, flatter velocity profile, higher heat/mass transfer rate but higher pumping loss.\n")
                    append("3. **Engineering Trade-off:** Pipe sizing balances pumping cost against mixing/heat-exchange efficiency.")
                }
            (lower.contains("stress") && lower.contains("strain")) ->
                buildString {
                    append("**Stress vs Strain (Strength of Materials)**\n")
                    append("1. **Stress (σ = F/A):** Internal resisting force per unit area, measured in Pascals (N/m²).\n")
                    append("2. **Strain (ε = ΔL/L):** Relative fractional deformation, dimensionless.\n")
                    append("3. **Connection:** Inside the elastic limit, Young's Modulus E = σ / ε links both cleanly.")
                }
            (lower.contains("kotlin") && lower.contains("java")) || (lower.contains("python") && lower.contains("kotlin")) ->
                buildString {
                    append("**Language Comparison**\n")
                    append("1. **Kotlin:** Null-safe static typing, coroutines for async concurrency, native Jetpack Compose & Android tooling.\n")
                    append("2. **Python:** Rapid prototyping, rich scientific/AI libraries, dynamic typing with slower tight CPU loops.\n")
                    append("3. **Trade-off:** Choose Kotlin for Android apps & reliable systems; Python for quick data scripts & ML pipelines.")
                }
            else -> {
                val cleaned = lower.replace(Regex("^(?:compare|difference between|contrast)\\s+"), "").trim()
                if (cleaned.length < 4) return null
                "Comparison Framework for \"$cleaned\" ($userName — Offline Mode):\n" +
                    "1. Core Mechanism: Define how each option works and its governing inputs.\n" +
                    "2. Advantages vs Trade-offs: Weigh speed, cost, efficiency, and failure modes.\n" +
                    "3. Practical Fit: Ask me while online for a full live-verified technical breakdown, or paste specific specs here."
            }
        }
    }
}

/**
 * Shared pre-delivery quality control validator applied before emitting responses to the user
 * across Main JARVIS, Offline Brain, and Study with J.
 */
object QualityControlGate {

    fun validateAndRefine(
        candidateReply: String,
        analysis: SharedTurnAnalysis,
        userName: String = "Boss",
        safeFallbackSupplier: () -> String
    ): String {
        val trimmed = candidateReply.trim()
        if (trimmed.isBlank()) return safeFallbackSupplier()

        val lowerReply = trimmed.lowercase(Locale.ROOT)

        // 1. Catch raw leaked HTTP / stacktrace / HTML error payloads
        val looksLikeErrorLeak = lowerReply.startsWith("<!doctype") ||
            lowerReply.startsWith("<html") ||
            (lowerReply.contains("\"code\":\"not_found\"") && lowerReply.contains("requested function")) ||
            lowerReply.contains("all configured ai providers failed")
        if (looksLikeErrorLeak) {
            return safeFallbackSupplier()
        }

        // 2. Catch greeting-as-lecture bug (e.g., "Core Idea of hi man" / "break \"hi man\" down" / quiz check on casual greeting)
        if (analysis.isGreeting) {
            val accidentalLecture = lowerReply.contains("core idea of") ||
                lowerReply.contains("break \"") ||
                lowerReply.contains("do you understand this part?") ||
                lowerReply.contains("part 1 —")
            if (accidentalLecture) {
                return buildCleanGreetingFallback(analysis, userName)
            }
        }

        // 3. Catch offline fake web search hallucinations
        if (!analysis.capabilitySnapshot.isOnline) {
            val fakeLiveClaim = lowerReply.contains("i just searched google") ||
                lowerReply.contains("live search results from today") ||
                lowerReply.contains("fetched live from the internet")
            if (fakeLiveClaim) {
                return "I'm currently offline, so I cannot perform a live internet search. Here is what I can verify locally: " +
                    trimmed.replace(Regex("(?i)(i just searched google|fetched live from the internet)"), "based on local knowledge")
            }
        }

        return trimmed
    }

    fun buildCleanGreetingFallback(analysis: SharedTurnAnalysis, userName: String): String {
        val lower = analysis.normalizedInput.lowercase(Locale.ROOT)
        val opener = when {
            lower.contains("morning") -> "Good morning"
            lower.contains("afternoon") -> "Good afternoon"
            lower.contains("evening") -> "Good evening"
            lower.contains("how far") || lower.contains("sup") || lower.contains("waxup") -> "How far"
            else -> "Hey"
        }
        return if (analysis.surface == IntelligenceSurface.STUDY_TUTOR) {
            "$opener $userName! Study with J is ready whenever you are — drop a topic, ask a question, attach a PDF (+), or tell me what's on your mind."
        } else {
            "$opener $userName! Ready to help — ask a question, work through a problem, run a task, or just gist."
        }
    }
}
