package com.example.intelligence

import com.example.data.JarvisAiRepository
import com.example.data.JarvisMemoryManager
import com.example.data.StudyBrainProvider
import com.example.data.SupabaseAiClient
import com.example.model.ChatMessageRecord
import com.example.model.ExpenseItem
import com.example.model.HealthSleepLog
import com.example.model.InboxNotification
import com.example.model.ResearchBundle
import com.example.model.TaskItem
import com.example.model.TimetableEntry
import com.example.model.UserProfileMemory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Capabilities #2, #5, #6, #8, #10, #11, #12, #20:
 * Centralized Cognitive, Advisory, Deliberation, Reality Simulation, Truth Verification,
 * Strategic Foresight, Adaptive Personality/Humour Guard, and Universal Human Interaction engines.
 * Integrated directly into IntelligenceOrchestrator (zero duplicate orchestrators).
 */

// -----------------------------------------------------------------------------
// CAPABILITY #11 & #12: Adaptive Interaction Intelligence + Sensitive Humour Guard
// -----------------------------------------------------------------------------

enum class AdaptiveLengthProfile(val label: String) {
    TERSE_HUD("Terse Executive HUD (1-2 sentences)"),
    BALANCED("Balanced Clarity"),
    DEEP_STRUCTURED("Deep Analytical Breakdown")
}

enum class AdaptiveToneProfile(val label: String, val allowWit: Boolean) {
    URGENT_SERIOUS("Calm, Serious & Direct", allowWit = false),
    WARM_COUNSEL("Grounded, Honest & Constructive", allowWit = false),
    TECHNICAL_RIGOR("Structured Technical Precision", allowWit = false),
    WARM_CONVERSATIONAL("Warm Natural Rapport", allowWit = true),
    PLAYFUL_WIT("Light British Wit (Context-Safe)", allowWit = true)
}

data class InteractionAdaptation(
    val lengthProfile: AdaptiveLengthProfile,
    val toneProfile: AdaptiveToneProfile,
    val sensitivityLocked: Boolean,
    val sensitivityReason: String?,
    val deliveryMode: SpeechProsodyPlanner.VocalDeliveryMode,
    val promptDirective: String
)

object AdaptiveInteractionEngine {

    private val highSensitivityCues = listOf(
        "emergency", "sos", "hospital", "bleeding", "sick", "pain", "depressed", "anxiety",
        "grief", "died", "passed away", "funeral", "heartbroken", "failed exam", "failing",
        "scam", "hacked", "stolen", "fraud", "urgent deadline", "missed exam", "panic"
    )

    private val deepAnalyticalCues = listOf(
        "compare", "analyze", "architecture", "derive", "derivation", "design", "strategy",
        "roadmap", "simulate", "council", "counsel", "advise", "negotiate", "verify", "tradeoff",
        "trade-off", "pros and cons", "why did", "step by step"
    )

    fun evaluateInteractionContext(
        userText: String,
        isFocusOrQuietActive: Boolean = false,
        focusLabel: String? = null,
        recentMessages: List<ChatMessageRecord> = emptyList()
    ): InteractionAdaptation {
        val lower = userText.lowercase().trim()
        val sensitiveCue = highSensitivityCues.firstOrNull { lower.contains(it) }
        val isBriefRequest = lower.length < 42 ||
            lower.contains("briefly") || lower.contains("quick") || lower.contains("tl;dr") ||
            isFocusOrQuietActive
        val isDeepRequest = deepAnalyticalCues.any { lower.contains(it) } || lower.length > 140
        val isLightBanter = sensitiveCue == null && (
            lower.contains("haha") || lower.contains("lmao") || lower.contains("joke") ||
                lower.contains("roast") || lower.contains("buddy") || lower.contains("my ghee") ||
                lower.contains("waxup") || lower.contains("how far")
            )

        val tone = when {
            sensitiveCue != null -> AdaptiveToneProfile.URGENT_SERIOUS
            lower.contains("should i") || lower.contains("advice") || lower.contains("counsel") ||
                lower.contains("confused about my") -> AdaptiveToneProfile.WARM_COUNSEL
            isLightBanter -> AdaptiveToneProfile.PLAYFUL_WIT
            isDeepRequest -> AdaptiveToneProfile.TECHNICAL_RIGOR
            else -> AdaptiveToneProfile.WARM_CONVERSATIONAL
        }

        val length = when {
            isFocusOrQuietActive -> AdaptiveLengthProfile.TERSE_HUD
            isDeepRequest && sensitiveCue == null -> AdaptiveLengthProfile.DEEP_STRUCTURED
            isBriefRequest && !isDeepRequest -> AdaptiveLengthProfile.TERSE_HUD
            else -> AdaptiveLengthProfile.BALANCED
        }

        val deliveryMode = when (tone) {
            AdaptiveToneProfile.URGENT_SERIOUS -> SpeechProsodyPlanner.VocalDeliveryMode.SERIOUS_URGENT
            AdaptiveToneProfile.WARM_COUNSEL -> SpeechProsodyPlanner.VocalDeliveryMode.WARM_COUNSEL
            AdaptiveToneProfile.PLAYFUL_WIT -> SpeechProsodyPlanner.VocalDeliveryMode.PLAYFUL_WIT
            AdaptiveToneProfile.TECHNICAL_RIGOR -> SpeechProsodyPlanner.VocalDeliveryMode.BALANCED
            AdaptiveToneProfile.WARM_CONVERSATIONAL ->
                if (length == AdaptiveLengthProfile.TERSE_HUD) SpeechProsodyPlanner.VocalDeliveryMode.FOCUSED_BRIEF
                else SpeechProsodyPlanner.VocalDeliveryMode.BALANCED
        }

        val humorClause = if (tone.allowWit && sensitiveCue == null) {
            "Subtle dry British wit or natural warm cues (e.g., \"well played\", \"hmm\", \"bravo\") are welcome sparingly if they fit naturally."
        } else {
            "SENSITIVITY GUARD ACTIVE (${sensitiveCue ?: tone.label}): Zero jokes, zero roasting, zero playful sarcasm. Respond with calm respect and grounded clarity."
        }

        val focusClause = if (isFocusOrQuietActive && !focusLabel.isNullOrBlank()) {
            "User is currently in Focus state ($focusLabel): keep response concise and non-intrusive."
        } else ""

        val continuityHint = recentMessages.takeLast(2).joinToString(" | ") {
            "${if (it.sender == "USER") "User" else "Jarvis"}: ${it.text.take(70)}"
        }

        val directive = buildString {
            append("[ADAPTIVE INTERACTION PROFILE]\n")
            append("• Target Length: ${length.label} | Tone: ${tone.label}\n")
            append("• Personality Guard: $humorClause\n")
            if (focusClause.isNotBlank()) append("• Attention Context: $focusClause\n")
            if (continuityHint.isNotBlank()) append("• Recent Turn Thread: $continuityHint")
        }.trim()

        return InteractionAdaptation(
            lengthProfile = length,
            toneProfile = tone,
            sensitivityLocked = sensitiveCue != null,
            sensitivityReason = sensitiveCue,
            deliveryMode = deliveryMode,
            promptDirective = directive
        )
    }

    /**
     * Context-guarded humour helper: never permits jokes/banter in grief, crisis, exam stress,
     * security incidents, or strict counsel queries.
     */
    fun isHumourSafe(userText: String, sensitivityLocked: Boolean = false): Boolean {
        if (sensitivityLocked) return false
        val lower = userText.lowercase()
        if (highSensitivityCues.any { lower.contains(it) }) return false
        if (lower.contains("counsel") || lower.contains("serious advice") || lower.contains("security audit")) {
            return false
        }
        return true
    }
}

// -----------------------------------------------------------------------------
// CAPABILITY #2: Human-Level Personal Counsel (Non-sycophantic, Honest)
// -----------------------------------------------------------------------------

data class PersonalCounselAssessment(
    val domain: String,
    val coreTension: String,
    val verifiedFacts: List<String>,
    val questionableAssumptions: List<String>,
    val downsideConsequences: List<String>,
    val practicalNextSteps: List<String>,
    val uncertaintyNotes: List<String>
) {
    fun formatReport(): String = buildString {
        append("PERSONAL COUNSEL ($domain)\n")
        append("Core Decision / Tension: $coreTension\n\n")
        append("1. Verified Facts in Context:\n")
        verifiedFacts.forEach { append("• $it\n") }
        if (questionableAssumptions.isNotEmpty()) {
            append("\n2. Assumptions Worth Challenging Honestly:\n")
            questionableAssumptions.forEach { append("• $it\n") }
        }
        append("\n3. Downside Risks & Trade-Offs:\n")
        downsideConsequences.forEach { append("• $it\n") }
        append("\n4. Practical Next Steps:\n")
        practicalNextSteps.forEachIndexed { idx, step -> append("${idx + 1}. $step\n") }
        append("\nUncertainty & Limits: ${uncertaintyNotes.joinToString("; ")}")
    }.trim()
}

class HumanCounselEngine {

    fun analyzeCounselSituation(
        situationText: String,
        profile: UserProfileMemory?,
        expenses: List<ExpenseItem> = emptyList(),
        tasks: List<TaskItem> = emptyList(),
        memories: List<String> = emptyList()
    ): PersonalCounselAssessment {
        val lower = situationText.lowercase()
        val domain = when {
            lower.contains("money") || lower.contains("naira") || lower.contains("₦") ||
                lower.contains("invest") || lower.contains("loan") || lower.contains("buy") ||
                lower.contains("business") || lower.contains("budget") -> "Financial & Practical"
            lower.contains("exam") || lower.contains("cgpa") || lower.contains("study") ||
                lower.contains("course") || lower.contains("carryover") || lower.contains("drop") -> "Academic Strategy"
            lower.contains("job") || lower.contains("internship") || lower.contains("siwes") ||
                lower.contains("career") || lower.contains("startup") || lower.contains("project") -> "Career & Engineering"
            lower.contains("friend") || lower.contains("relationship") || lower.contains("family") ||
                lower.contains("partner") || lower.contains("trust") -> "Relationships & People"
            else -> "Personal Decision"
        }

        val facts = mutableListOf<String>()
        profile?.let {
            facts.add("Profile context: ${it.userName}, ${it.school} (${it.courses}).")
        }
        if (expenses.isNotEmpty() && domain == "Financial & Practical") {
            val total = expenses.filter { !it.category.equals("Income", true) }.sumOf { it.amount }
            facts.add("Tracked spending on device: ₦${total.toInt()} across ${expenses.size} transaction(s).")
        }
        val pendingCount = tasks.count { !it.completed }
        if (pendingCount > 0) {
            facts.add("Active open commitments: $pendingCount pending task(s).")
        }
        memories.take(2).forEach { facts.add("Stored memory: $it") }
        if (facts.isEmpty()) {
            facts.add("Primary input provided directly in your message (${situationText.take(120)}).")
        }

        val assumptions = mutableListOf<String>()
        if (lower.contains("guaranteed") || lower.contains("100%") || lower.contains("easy money") ||
            lower.contains("double my") || lower.contains("no risk")
        ) {
            assumptions.add("Treating an uncertain outcome as guaranteed risk-free — high-return claims without verifiable cashflow or evidence carry major loss risk.")
        }
        if (lower.contains("all-nighter") || lower.contains("skip sleep") || lower.contains("don't need sleep")) {
            assumptions.add("Assuming skipping sleep raises exam output — acute sleep debt sharply reduces recall and calculation accuracy.")
        }
        if (lower.contains("quit") || lower.contains("drop out") || lower.contains("cut off")) {
            assumptions.add("Framing an irreversible exit as the only option before testing reversible adjustments or honest direct conversation.")
        }
        if (lower.contains("everybody") || lower.contains("always") || lower.contains("never")) {
            assumptions.add("All-or-nothing framing detected — checking specific instances usually reveals narrower, solvable issues.")
        }
        if (assumptions.isEmpty()) {
            assumptions.add("Implicit assumption that immediate action beats gathering one concrete piece of disconfirming evidence first.")
        }

        val downsides = when (domain) {
            "Financial & Practical" -> listOf(
                "Liquidity squeeze: locking scarce cash lowers emergency buffer for academics, health, or sudden bills.",
                "Unverified counterparty/scam exposure if returns or terms aren't documented in writing."
            )
            "Academic Strategy" -> listOf(
                "Passive re-reading consumes hours without catching problem-solving gaps tested under exam pressure.",
                "Overloading one course risks dragging down contiguous engineering/math prerequisites."
            )
            "Career & Engineering" -> listOf(
                "Spreading focus across too many unshipped ideas weakens portfolio depth and verifiable proof of work.",
                "Over-committing time without milestone deadlines risks missing MAU academic obligations."
            )
            "Relationships & People" -> listOf(
                "Reacting while tensions are high locks in defensiveness and damages trust unnecessarily.",
                "Guessing motives instead of stating observed behavior creates avoidable misunderstandings."
            )
            else -> listOf(
                "Short-term relief can mask long-term misalignment with your core engineering and personal goals.",
                "Irreversible decisions made without a 24-hour cooling-off check carry higher regret odds."
            )
        }

        val nextSteps = when (domain) {
            "Financial & Practical" -> listOf(
                "Verify hard numbers first: separate emergency reserve from any amount you can genuinely afford to lose.",
                "Wait 24 hours and test a tiny reversible pilot before committing capital or signing obligations."
            )
            "Academic Strategy" -> listOf(
                "Audit the highest-weight syllabus topics and solve past timed questions without notes first.",
                "Protect 6.5–7.5 hours of sleep before test days and focus remediation strictly on missed steps."
            )
            "Career & Engineering" -> listOf(
                "Pick ONE flagship deliverable with a 2-week verifiable milestone and finish it end-to-end.",
                "Document constraints, test results, and real trade-offs so employers/mentors see rigor."
            )
            "Relationships & People" -> listOf(
                "Pause until calm; separate specific observable facts from assumptions about intent.",
                "Ask one direct, respectful clarifying question before deciding boundaries or escalation."
            )
            else -> listOf(
                "Write down the reversible vs irreversible parts of this decision.",
                "Commit to one measurable 48-hour test step and review real feedback before scaling."
            )
        }

        val uncertainty = listOf(
            "Full external context (unspoken constraints, third-party motives, future market/exam variations) cannot be directly observed from a single prompt.",
            "Jarvis can provide structured counsel, not legal, licensed medical, or regulated financial advice."
        )

        return PersonalCounselAssessment(
            domain = domain,
            coreTension = situationText.trim().take(160),
            verifiedFacts = facts,
            questionableAssumptions = assumptions,
            downsideConsequences = downsides,
            practicalNextSteps = nextSteps,
            uncertaintyNotes = uncertainty
        )
    }

    fun isCounselRequest(lower: String): Boolean {
        return lower.contains("personal counsel") || lower.contains("give me counsel") ||
            lower.contains("honest advice") || lower.contains("should i ") ||
            lower.contains("challenge my assumption") || lower.contains("talk me through")
    }
}

// -----------------------------------------------------------------------------
// CAPABILITY #5: Independent Thinking Council
// -----------------------------------------------------------------------------

data class CouncilPerspective(
    val roleTitle: String,
    val stanceSummary: String,
    val keyEvidenceOrLogic: String,
    val criticalObjectionOrRisk: String
)

data class CouncilDeliberationResult(
    val topic: String,
    val perspectives: List<CouncilPerspective>,
    val dissentingConflicts: List<String>,
    val consolidatedRecommendation: String,
    val usedLiveMultiBrain: Boolean,
    val confidencePercent: Int
) {
    fun formatReport(): String = buildString {
        append("INDEPENDENT THINKING COUNCIL\n")
        append("Decision / Topic: $topic\n")
        append("Mode: ${if (usedLiveMultiBrain) "Multi-Perspective Live + Structural Synthesis" else "Deterministic Multi-Perspective Deliberation"} • Confidence: $confidencePercent%\n\n")
        perspectives.forEach { p ->
            append("• ${p.roleTitle}: ${p.stanceSummary}\n")
            append("  Logic: ${p.keyEvidenceOrLogic}\n")
            append("  Counter-Check: ${p.criticalObjectionOrRisk}\n")
        }
        if (dissentingConflicts.isNotEmpty()) {
            append("\nDissenting Trade-Offs Identified:\n")
            dissentingConflicts.forEach { append("• $it\n") }
        }
        append("\nConsolidated Recommendation: $consolidatedRecommendation")
    }.trim()
}

class IndependentThinkingCouncil(
    private val supabaseAiClient: SupabaseAiClient? = null
) {
    fun deliberateLocally(
        topic: String,
        options: List<String> = emptyList(),
        contextNotes: String = ""
    ): CouncilDeliberationResult {
        val cleanTopic = topic.trim().ifBlank { "Unspecified decision" }
        val lower = cleanTopic.lowercase()
        val optionSummary = if (options.isNotEmpty()) options.joinToString(" vs ") else cleanTopic

        val advocate = CouncilPerspective(
            roleTitle = "1. First-Principles Strategist",
            stanceSummary = "Break '$optionSummary' down to fundamental constraints, measurable upside, and compounding value.",
            keyEvidenceOrLogic = if (contextNotes.isNotBlank()) "Grounded in context: ${contextNotes.take(120)}" else "Focuses on direct capability building, clarity of objective, and highest-leverage bottleneck removal.",
            criticalObjectionOrRisk = "Optimism bias if hidden execution friction or prerequisites are underestimated."
        )

        val skeptic = CouncilPerspective(
            roleTitle = "2. Skeptic / Devil's Advocate",
            stanceSummary = "Assumes the initial plan fails in 60 days — stress-tests weak links and confirmation bias.",
            keyEvidenceOrLogic = "Challenges unverified assumptions, sunk-cost attachment, and optimistic time/cost projections.",
            criticalObjectionOrRisk = when {
                lower.contains("money") || lower.contains("buy") || lower.contains("invest") ->
                    "Capital preservation risk: irreversible spend before validating payback."
                lower.contains("exam") || lower.contains("study") ->
                    "Illusion of competence: passive review rarely survives timed problem variation."
                else -> "Scope creep and unvalidated dependencies often stall solo execution."
            }
        )

        val pragmatist = CouncilPerspective(
            roleTitle = "3. Execution Pragmatist",
            stanceSummary = "Optimizes for a small, reversible 48-hour experiment rather than an all-in bet.",
            keyEvidenceOrLogic = "Time, battery/device limits, academic schedule, and cash reserve are finite resources.",
            criticalObjectionOrRisk = "Analysis paralysis if deliberation delays simple empirical feedback."
        )

        val riskAuditor = CouncilPerspective(
            roleTitle = "4. Risk, Security & Ethics Auditor",
            stanceSummary = "Enforces safety boundaries, data privacy, legal/Play/academic integrity, and user confirmation gates.",
            keyEvidenceOrLogic = "Prevents unauthorized external actions, privacy leaks, or irreversible data/financial harm.",
            criticalObjectionOrRisk = "Rejects any shortcut that bypasses consent, verification, or ethical standards."
        )

        val conflicts = listOf(
            "Speed vs Safety: Advocate favors rapid launch; Skeptic & Risk Auditor require a reversible validation gate first.",
            "Depth vs Focus: Pursuing multiple tracks simultaneously trades off engineering rigor unless sequenced."
        )

        val recommendation = if (options.size >= 2) {
            "Compare ${options.take(3).joinToString(", ")} using a bounded trial: eliminate any option failing Risk/Budget bounds first, then pilot the highest-leverage choice for 48 hours with explicit success metrics."
        } else {
            "Adopt a phased, reversible path on \"$cleanTopic\": validate the riskiest assumption flagged by the Skeptic in a small low-cost test first, keep core safeguards intact, and commit fully only after measurable verification."
        }

        return CouncilDeliberationResult(
            topic = cleanTopic,
            perspectives = listOf(advocate, skeptic, pragmatist, riskAuditor),
            dissentingConflicts = conflicts,
            consolidatedRecommendation = recommendation,
            usedLiveMultiBrain = false,
            confidencePercent = 76
        )
    }

    suspend fun deliberateWithLiveSynthesisIfAvailable(
        topic: String,
        options: List<String> = emptyList(),
        contextNotes: String = ""
    ): CouncilDeliberationResult {
        val base = deliberateLocally(topic, options, contextNotes)
        val client = supabaseAiClient ?: return base
        if (!client.isConfigured()) return base

        val prompt = """
            Run an Independent Thinking Council deliberation on: "$topic"
            ${if (options.isNotEmpty()) "Options: ${options.joinToString(", ")}" else ""}
            ${if (contextNotes.isNotBlank()) "Context: ${contextNotes.take(400)}" else ""}
            Include 4 concise viewpoints: Strategist, Skeptic (Devil's Advocate), Pragmatist, Risk Auditor.
            Highlight key disagreements and finish with 1 crisp Consolidated Recommendation.
        """.trimIndent()

        val liveReply = runCatching {
            client.requestBrainChat(
                primaryBrain = BrainId.OPENROUTER,
                systemPrompt = "You are JARVIS Independent Thinking Council. Be balanced, candid, non-sycophantic, and surface real dissenting objections before synthesizing one practical decision.",
                history = emptyList(),
                userMessage = prompt,
                mode = "reasoning"
            )
        }.getOrNull()

        return if (liveReply != null && liveReply.text.isNotBlank()) {
            base.copy(
                consolidatedRecommendation = liveReply.text.trim(),
                usedLiveMultiBrain = true,
                confidencePercent = 82
            )
        } else {
            base
        }
    }
}

// -----------------------------------------------------------------------------
// CAPABILITY #6: Reality Simulation Engine (What-If Scenario Modeling)
// -----------------------------------------------------------------------------

data class SimulatedBranch(
    val label: String,
    val estimatedProbabilityRange: String,
    val expectedOutcome: String,
    val keyDriverOrTrigger: String
)

data class RealitySimulationResult(
    val scenarioQuery: String,
    val category: String,
    val branches: List<SimulatedBranch>,
    val dependenciesAndSecondOrderEffects: List<String>,
    val keyAssumptions: List<String>,
    val recommendation: String,
    val disclaimer: String = "Estimated Simulation Only — Not a Guaranteed Real-World Prediction."
) {
    fun formatReport(): String = buildString {
        append("REALITY SIMULATION ENGINE [$category]\n")
        append("Scenario: $scenarioQuery\n")
        append("Notice: $disclaimer\n\n")
        branches.forEach { b ->
            append("• ${b.label} (${b.estimatedProbabilityRange}): ${b.expectedOutcome}\n")
            append("  Driver: ${b.keyDriverOrTrigger}\n")
        }
        append("\nSecond-Order Effects & Dependencies:\n")
        dependenciesAndSecondOrderEffects.forEach { append("• $it\n") }
        append("\nAssumptions Used: ${keyAssumptions.joinToString("; ")}\n")
        append("Recommended Safeguard: $recommendation")
    }.trim()
}

class RealitySimulationEngine {

    fun simulateScenario(
        scenarioText: String,
        monthlyBudgetNaira: Double = 45000.0,
        currentSpentNaira: Double = 0.0,
        pendingTasksCount: Int = 0
    ): RealitySimulationResult {
        val lower = scenarioText.lowercase()
        val numberMatches = Regex("\\d+(?:\\.\\d+)?").findAll(lower).mapNotNull { it.value.toDoubleOrNull() }.toList()

        return when {
            lower.contains("budget") || lower.contains("spend") || lower.contains("save") ||
                lower.contains("₦") || lower.contains("naira") || lower.contains("price") -> {
                val deltaAmt = numberMatches.firstOrNull { it >= 100.0 } ?: 5000.0
                val projectedTotal = currentSpentNaira + deltaAmt
                val remaining = monthlyBudgetNaira - projectedTotal
                val overBudget = remaining < 0
                RealitySimulationResult(
                    scenarioQuery = scenarioText,
                    category = "Financial What-If",
                    branches = listOf(
                        SimulatedBranch(
                            label = "Best Case",
                            estimatedProbabilityRange = "25%–35%",
                            expectedOutcome = "Discretionary costs stay trimmed and cycle closes with buffer >= ₦${(remaining + 3000).toInt().coerceAtLeast(0)}.",
                            keyDriverOrTrigger = "No unbudgeted transport/data/health spikes for remainder of cycle."
                        ),
                        SimulatedBranch(
                            label = "Most Likely",
                            estimatedProbabilityRange = "45%–55%",
                            expectedOutcome = if (overBudget) "Projected spend reaches ₦${projectedTotal.toInt()}, exceeding ₦${monthlyBudgetNaira.toInt()} budget by ₦${(-remaining).toInt()}." else "Projected spend reaches ₦${projectedTotal.toInt()}, leaving ₦${remaining.toInt()} remaining.",
                            keyDriverOrTrigger = "Includes typical routine food, data, and transit baseline."
                        ),
                        SimulatedBranch(
                            label = "Downside Case",
                            estimatedProbabilityRange = "15%–25%",
                            expectedOutcome = "Emergency expense or price inflation triggers deficit of ₦${(deltaAmt * 1.4).toInt()} requiring borrowing or task cuts.",
                            keyDriverOrTrigger = "Zero contingency margin left after outlay."
                        )
                    ),
                    dependenciesAndSecondOrderEffects = listOf(
                        "Affects available emergency buffer for coursework printing, transit, and essentials.",
                        "High burn rate mid-month increases stress during exam preparation weeks."
                    ),
                    keyAssumptions = listOf(
                        "Baseline budget cap = ₦${monthlyBudgetNaira.toInt()}",
                        "Current tracked spent = ₦${currentSpentNaira.toInt()}"
                    ),
                    recommendation = if (overBudget) {
                        "Offset the ₦${deltaAmt.toInt()} change by cutting non-essential spend or staging the outlay across two cycles."
                    } else {
                        "Proceed only while preserving at least 20% emergency reserve (₦${(monthlyBudgetNaira * 0.2).toInt()})."
                    }
                )
            }
            lower.contains("study") || lower.contains("hour") || lower.contains("sleep") ||
                lower.contains("exam") || lower.contains("schedule") -> {
                val hoursDelta = numberMatches.firstOrNull { it in 1.0..18.0 } ?: 3.0
                RealitySimulationResult(
                    scenarioQuery = scenarioText,
                    category = "Study & Cognitive Capacity",
                    branches = listOf(
                        SimulatedBranch(
                            label = "Best Case",
                            estimatedProbabilityRange = "30%–40%",
                            expectedOutcome = "Active problem sets over ${hoursDelta.toInt()}h lift recall stability and reduce careless algebra errors.",
                            keyDriverOrTrigger = "Active recall + timed derivation practice + >= 7h sleep."
                        ),
                        SimulatedBranch(
                            label = "Most Likely",
                            estimatedProbabilityRange = "45%–55%",
                            expectedOutcome = "Steady improvement on core MEE/MTH topics when distraction notifications are suppressed; diminishing returns past ~4 uninterrupted hours.",
                            keyDriverOrTrigger = "Balanced Pomodoro breaks and Focus mode active."
                        ),
                        SimulatedBranch(
                            label = "Downside Case",
                            estimatedProbabilityRange = "15%–25%",
                            expectedOutcome = "Fatigue or passive reading without worked self-tests produces shallow familiarity and weak exam transfer.",
                            keyDriverOrTrigger = "Sleep < 6h or high notification interruptions ($pendingTasksCount open tasks competing)."
                        )
                    ),
                    dependenciesAndSecondOrderEffects = listOf(
                        "Competes directly with recovery sleep, pending assignments, and next-day 8 AM lectures."
                    ),
                    keyAssumptions = listOf(
                        "Retention efficiency peaks in focused 45–60 minute active-testing blocks.",
                        "Tracked open tasks competing for bandwidth: $pendingTasksCount"
                    ),
                    recommendation = "Split ${hoursDelta.toInt()}h into focused active-problem blocks with Attention/Focus mode enabled and protect overnight sleep."
                )
            }
            else -> {
                RealitySimulationResult(
                    scenarioQuery = scenarioText,
                    category = "Systems & Engineering Decision",
                    branches = listOf(
                        SimulatedBranch(
                            label = "Best Case",
                            estimatedProbabilityRange = "25%–35%",
                            expectedOutcome = "All core dependencies hold and target objective meets nominal performance within constraints.",
                            keyDriverOrTrigger = "Inputs validated upfront and boundary conditions verified in Simulation Lab."
                        ),
                        SimulatedBranch(
                            label = "Most Likely",
                            estimatedProbabilityRange = "45%–55%",
                            expectedOutcome = "Partial friction emerges on 1–2 bottlenecks (time, power/thermal margin, or API latency) requiring iterative tuning.",
                            keyDriverOrTrigger = "Standard real-world variance from idealized assumptions."
                        ),
                        SimulatedBranch(
                            label = "Downside Case",
                            estimatedProbabilityRange = "15%–25%",
                            expectedOutcome = "Single-point dependency failure cascades and forces rollback or redesign.",
                            keyDriverOrTrigger = "Uncaught edge case, resource exhaustion, or unverified external dependency."
                        )
                    ),
                    dependenciesAndSecondOrderEffects = listOf(
                        "Check upstream input sensitivity, safety factors (>=1.5x for engineering), and rollback readiness."
                    ),
                    keyAssumptions = listOf(
                        "Scenario modeled structurally from stated variables without hidden external telemetry."
                    ),
                    recommendation = "Test critical parameters quantitatively in the Universal Simulation Lab before committing irreversible execution."
                )
            }
        }
    }
}

// -----------------------------------------------------------------------------
// CAPABILITY #8: Truth and Verification Engine
// -----------------------------------------------------------------------------

enum class ClaimVerificationStatus(val label: String) {
    VERIFIED_FACT("VERIFIED FACT"),
    ESTIMATE_OR_PROJECTION("ESTIMATE / MODEL"),
    OPINION_OR_VALUE("OPINION / VALUE JUDGMENT"),
    UNVERIFIED_OFFLINE_OR_MISSING("UNVERIFIED (NO SOURCE)"),
    CONFLICTING_SOURCES("CONFLICTING SOURCES DETECTED")
}

data class VerifiedClaimAssessment(
    val claimText: String,
    val status: ClaimVerificationStatus,
    val confidencePercent: Int,
    val supportingSources: List<String>,
    val conflictsOrStaleWarnings: List<String>,
    val remainingGaps: String
) {
    fun formatReport(): String = buildString {
        append("TRUTH & VERIFICATION REPORT\n")
        append("Claim: \"$claimText\"\n")
        append("Status: ${status.label} • Confidence: $confidencePercent%\n")
        if (supportingSources.isNotEmpty()) {
            append("Sources Checked:\n")
            supportingSources.forEach { append("• $it\n") }
        }
        if (conflictsOrStaleWarnings.isNotEmpty()) {
            append("Conflicts / Staleness Checks:\n")
            conflictsOrStaleWarnings.forEach { append("• $it\n") }
        }
        append("Unverified Gaps: $remainingGaps")
    }.trim()
}

class TruthAndVerificationEngine(
    private val researchKnowledgeEngine: ResearchAndKnowledgeEngine? = null
) {
    fun verifyClaim(
        claim: String,
        researchBundle: ResearchBundle? = null,
        isOnline: Boolean = true
    ): VerifiedClaimAssessment {
        val clean = claim.trim()
        val lower = clean.lowercase()

        // Detect opinion / subjective claims cleanly
        val isOpinion = lower.startsWith("i think") || lower.contains("best ever") ||
            lower.contains("should be") || lower.contains("better than") && !lower.contains("%")

        // Check local Knowledge Vault first
        val localMatches = researchKnowledgeEngine?.searchKnowledge(clean).orEmpty()
        val verifiedLocal = localMatches.filter { it.classification == EpistemicClassification.FACT && it.citations.isNotEmpty() }

        val webSources = researchBundle?.fetchedSources.orEmpty().filter { it.fetchSucceeded }
        val searchHits = researchBundle?.searchResults.orEmpty()

        val sourceLines = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        verifiedLocal.take(3).forEach { entry ->
            sourceLines.add("[Knowledge Vault • Fact] ${entry.topic}: ${entry.citations.firstOrNull()?.sourceUriOrId ?: entry.citations.firstOrNull()?.sourceTitle ?: "Verified local citation"}")
        }
        webSources.take(4).forEach { src ->
            sourceLines.add("[${src.authorityTier}] ${src.title} (${src.url})${if (src.publishedDate.isNotBlank()) " • Date: ${src.publishedDate}" else ""}")
            if (isLikelyStaleYear(src.publishedDate) && (lower.contains("latest") || lower.contains("current") || lower.contains("2025") || lower.contains("2026"))) {
                warnings.add("Source '${src.title}' is dated '${src.publishedDate}', which may be stale for current status.")
            }
        }
        if (webSources.isEmpty()) {
            searchHits.take(4).forEach { hit ->
                sourceLines.add("[${hit.authorityTier}] ${hit.title} (${hit.url})")
            }
        }

        // Detect simple disagreement cues across snippets (contradictory numbers or negation across sources)
        if (searchHits.size >= 2) {
            val snippets = searchHits.map { it.snippet.lowercase() }
            val hasDeny = snippets.any { it.contains("false") || it.contains("hoax") || it.contains("debunked") || it.contains("incorrect") }
            val hasConfirm = snippets.any { it.contains("confirmed") || it.contains("official") || it.contains("announced") }
            if (hasDeny && hasConfirm) {
                warnings.add("Sources disagree between confirmation and debunking/denial signals — inspect primary links directly.")
            }
        }

        val status = when {
            warnings.any { it.contains("disagree") } -> ClaimVerificationStatus.CONFLICTING_SOURCES
            isOpinion && sourceLines.isEmpty() -> ClaimVerificationStatus.OPINION_OR_VALUE
            sourceLines.isNotEmpty() && webSources.isNotEmpty() -> ClaimVerificationStatus.VERIFIED_FACT
            sourceLines.isNotEmpty() -> ClaimVerificationStatus.VERIFIED_FACT
            lower.contains("predict") || lower.contains("estimate") || lower.contains("projection") ->
                ClaimVerificationStatus.ESTIMATE_OR_PROJECTION
            else -> ClaimVerificationStatus.UNVERIFIED_OFFLINE_OR_MISSING
        }

        val confidence = when (status) {
            ClaimVerificationStatus.VERIFIED_FACT -> if (webSources.size >= 2) 86 else 72
            ClaimVerificationStatus.CONFLICTING_SOURCES -> 42
            ClaimVerificationStatus.ESTIMATE_OR_PROJECTION -> 50
            ClaimVerificationStatus.OPINION_OR_VALUE -> 35
            ClaimVerificationStatus.UNVERIFIED_OFFLINE_OR_MISSING -> 25
        }

        val gaps = when {
            !isOnline && status == ClaimVerificationStatus.UNVERIFIED_OFFLINE_OR_MISSING ->
                "Offline right now — no live sources could be fetched; cannot verify external claim."
            sourceLines.isEmpty() ->
                "No independent verified citation matched this claim locally or from fetched web pages."
            warnings.isNotEmpty() ->
                "Review conflicting/dated citations above before treating as settled fact."
            else ->
                "Verify numerical edge conditions against authoritative primary specs if safety-critical."
        }

        return VerifiedClaimAssessment(
            claimText = clean,
            status = status,
            confidencePercent = confidence,
            supportingSources = sourceLines,
            conflictsOrStaleWarnings = warnings,
            remainingGaps = gaps
        )
    }

    private fun isLikelyStaleYear(dateStr: String): Boolean {
        val m = Regex("\\b(20\\d{2})\\b").find(dateStr) ?: return false
        val yr = m.groupValues[1].toIntOrNull() ?: return false
        return yr < 2024
    }
}

// -----------------------------------------------------------------------------
// CAPABILITY #10: Strategic Foresight Engine (Long-Horizon Trend Synthesis)
// -----------------------------------------------------------------------------

data class StrategicScenario(
    val scenarioType: String,
    val horizonLabel: String,
    val summary: String,
    val earlyWarningIndicator: String
)

data class StrategicForesightReport(
    val focusArea: String,
    val trajectorySummary: String,
    val scenarios: List<StrategicScenario>,
    val strategicMoves: List<String>,
    val explicitAssumptions: List<String>
) {
    fun formatReport(): String = buildString {
        append("STRATEGIC FORESIGHT SYNTHESIS ($focusArea)\n")
        append("Trajectory: $trajectorySummary\n\n")
        append("Scenario Matrix (Structured Foresight — Not Certainty):\n")
        scenarios.forEach { s ->
            append("• [${s.scenarioType} • ${s.horizonLabel}] ${s.summary}\n")
            append("  Early Indicator: ${s.earlyWarningIndicator}\n")
        }
        append("\nRecommended Strategic Positioning:\n")
        strategicMoves.forEachIndexed { idx, move -> append("${idx + 1}. $move\n") }
        append("\nDriving Assumptions: ${strategicMoves.size} strategic options grounded on: ${explicitAssumptions.joinToString("; ")}")
    }.trim()
}

class StrategicForesightEngine {

    fun synthesizeLongHorizon(
        focusArea: String,
        expenses: List<ExpenseItem>,
        monthlyBudget: Double,
        tasks: List<TaskItem>,
        sleepLogs: List<HealthSleepLog>,
        examAveragePercent: Int? = null
    ): StrategicForesightReport {
        val cleanFocus = focusArea.ifBlank { "Academic, Engineering & Financial Roadmap" }
        val spent = expenses.filter { !it.category.equals("Income", true) }.sumOf { it.amount }
        val burnRatio = if (monthlyBudget > 0) (spent / monthlyBudget) else 0.0
        val avgSleep = if (sleepLogs.isNotEmpty()) sleepLogs.take(7).map { it.durationHours }.average() else null
        val completionRate = if (tasks.isNotEmpty()) (tasks.count { it.completed } * 100 / tasks.size) else null

        val trajectory = buildString {
            append("Exam Avg: ${examAveragePercent?.let { "$it%" } ?: "Not logged yet"}")
            append(" | Budget Burn: ${(burnRatio * 100).toInt()}% of ₦${monthlyBudget.toInt()}")
            append(" | Avg Sleep: ${avgSleep?.let { String.format(Locale.US, "%.1fh", it) } ?: "N/A"}")
            append(" | Task Closure: ${completionRate?.let { "$it%" } ?: "N/A"}")
        }

        val scenarios = listOf(
            StrategicScenario(
                scenarioType = "Base Case",
                horizonLabel = "4–12 Weeks",
                summary = "Steady semester momentum if weekly problem-set closure stays >=70% and burn rate stays under 100% of monthly budget.",
                earlyWarningIndicator = "Weekly quiz score holding >=65% and remaining monthly buffer >20%."
            ),
            StrategicScenario(
                scenarioType = "Upside Acceleration",
                horizonLabel = "1–2 Semesters",
                summary = "Compounding engineering mastery + verified project/scholarship portfolio opens SIWES/fellowship/internship advantage.",
                earlyWarningIndicator = "1 completed engineering simulation/project + consistent active-recall mastery >80%."
            ),
            StrategicScenario(
                scenarioType = "Disruption Risk",
                horizonLabel = "2–6 Weeks",
                summary = "Schedule crunch, unplanned expenses, or sleep deficit (<6h) erodes deep technical concentration right before exams.",
                earlyWarningIndicator = "Pending tasks >8 overdue OR monthly spend >85% before day 20."
            )
        )

        val moves = listOf(
            "Lock weekly fixed study blocks for highest-credit MEE/MTH courses and track failed problem types explicitly.",
            "Automate monthly budget alert before 75% spend threshold and protect an emergency liquidity buffer.",
            "Convert 1 recurring engineering interest into a documented build or lab experiment using the Simulation Lab & Opportunity pipeline."
        )

        val assumptions = listOf(
            "Assumes MAU semester schedule cadence stays intact without major calendar disruption.",
            "Quantitative precision increases as more real expenses, exams, and sleep logs are recorded."
        )

        return StrategicForesightReport(
            focusArea = cleanFocus,
            trajectorySummary = trajectory,
            scenarios = scenarios,
            strategicMoves = moves,
            explicitAssumptions = assumptions
        )
    }
}

// -----------------------------------------------------------------------------
// CAPABILITY #20: Universal Human Interaction Intelligence
// -----------------------------------------------------------------------------

data class CommitmentRecord(
    val id: String = UUID.randomUUID().toString(),
    val counterpart: String,
    val description: String,
    val direction: String, // "OWED_BY_ME" or "OWED_TO_ME"
    val dueHint: String,
    val completed: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class PreMeetingBrief(
    val counterpart: String,
    val purpose: String,
    val recentMessages: List<String>,
    val openCommitments: List<CommitmentRecord>,
    val etiquetteAndToneTips: String,
    val suggestedOpeningLine: String
) {
    fun formatBrief(): String = buildString {
        append("PRE-MEETING / CALL BRIEF: $counterpart\n")
        append("Purpose: $purpose\n")
        if (recentMessages.isNotEmpty()) {
            append("\nRecent Interaction Context:\n")
            recentMessages.forEach { append("• $it\n") }
        }
        if (openCommitments.isNotEmpty()) {
            append("\nOpen Commitments (${openCommitments.size}):\n")
            openCommitments.forEach { append("• [${it.direction}] ${it.description} (${it.dueHint})\n") }
        }
        append("\nCommunication Guidance: $etiquetteAndToneTips\n")
        append("Suggested Opening: \"$suggestedOpeningLine\"\n")
        append("Policy: Jarvis never impersonates you or sends messages autonomously without your confirmation.")
    }.trim()
}

class HumanInteractionIntelligenceEngine {

    private val commitmentsList = mutableListOf<CommitmentRecord>()
    private val _commitments = kotlinx.coroutines.flow.MutableStateFlow<List<CommitmentRecord>>(emptyList())
    val commitments: kotlinx.coroutines.flow.StateFlow<List<CommitmentRecord>> = _commitments

    fun recordCommitment(
        counterpart: String,
        description: String,
        owedByUser: Boolean = true,
        dueHint: String = "Follow-up pending"
    ): CommitmentRecord {
        val rec = CommitmentRecord(
            counterpart = counterpart.trim().ifBlank { "Contact" },
            description = description.trim(),
            direction = if (owedByUser) "OWED_BY_ME" else "OWED_TO_ME",
            dueHint = dueHint.trim()
        )
        commitmentsList.add(0, rec)
        _commitments.value = commitmentsList.toList()
        return rec
    }

    fun getOpenCommitments(): List<CommitmentRecord> = commitmentsList.filterNot { it.completed }

    fun markCommitmentCompleted(id: String): Boolean {
        val idx = commitmentsList.indexOfFirst { it.id == id }
        if (idx < 0) return false
        commitmentsList[idx] = commitmentsList[idx].copy(completed = true)
        _commitments.value = commitmentsList.toList()
        return true
    }

    fun extractCommitmentsFromNotifications(notifications: List<InboxNotification>): List<CommitmentRecord> {
        val newlyAdded = mutableListOf<CommitmentRecord>()
        val cues = listOf("send", "submit", "pay", "call me", "bring", "deadline", "by tomorrow", "by friday", "promise")
        notifications.take(25).forEach { notif ->
            val lower = notif.body.lowercase()
            if (cues.any { lower.contains(it) }) {
                val already = commitmentsList.any {
                    it.counterpart.equals(notif.senderName, true) && it.description == notif.body.take(100)
                }
                if (!already) {
                    val rec = recordCommitment(
                        counterpart = notif.senderName.ifBlank { notif.appName },
                        description = notif.body.take(100),
                        owedByUser = lower.contains("please") || lower.contains("send") || lower.contains("submit"),
                        dueHint = "From ${notif.appName}"
                    )
                    newlyAdded.add(rec)
                }
            }
        }
        return newlyAdded
    }

    fun buildPreMeetingBrief(
        counterpart: String,
        purpose: String,
        notifications: List<InboxNotification>,
        memoryManager: JarvisMemoryManager? = null
    ): PreMeetingBrief {
        val cleanName = counterpart.trim().ifBlank { "Participant" }
        val matchingNotifs = notifications.filter {
            it.senderName.contains(cleanName, ignoreCase = true) ||
                it.body.contains(cleanName, ignoreCase = true)
        }.take(4).map { "[${it.appName}] ${it.senderName}: ${it.body.take(120)}" }

        val relatedMemories = memoryManager?.retrieveRelevantMemories(cleanName, maxItems = 2)
            ?.map { "[Memory] ${it.key}: ${it.content}" }
            .orEmpty()

        val openForPerson = getOpenCommitments().filter {
            it.counterpart.contains(cleanName, ignoreCase = true)
        }

        val isFormal = cleanName.contains("dr", true) || cleanName.contains("prof", true) ||
            cleanName.contains("engr", true) || purpose.contains("lecturer", true) ||
            purpose.contains("interview", true) || purpose.contains("official", true)

        val etiquette = if (isFormal) {
            "Use respectful formal salutation, state exact objective clearly within the first 20 seconds, and confirm next action/date cleanly."
        } else {
            "Keep tone warm, concise, and direct; acknowledge any pending follow-up first."
        }

        val opener = if (isFormal) {
            "Good day $cleanName, thank you for your time regarding ${purpose.ifBlank { "our discussion" }}."
        } else {
            "Hi $cleanName, hope you're doing well — wanted to touch base quickly on ${purpose.ifBlank { "our plan" }}."
        }

        return PreMeetingBrief(
            counterpart = cleanName,
            purpose = purpose.ifBlank { "General check-in" },
            recentMessages = matchingNotifs + relatedMemories,
            openCommitments = openForPerson,
            etiquetteAndToneTips = etiquette,
            suggestedOpeningLine = opener
        )
    }

    fun buildNegotiationStrategy(
        topic: String,
        userGoal: String,
        fallbackBatna: String = "Walk away cleanly or defer to alternative supplier/option"
    ): String {
        return buildString {
            append("NEGOTIATION & DIPLOMACY STRATEGY\n")
            append("• Issue: ${topic.trim()}\n")
            append("• Target Outcome: ${userGoal.trim()}\n")
            append("• Best Alternative (BATNA): $fallbackBatna\n")
            append("• Framing Principle: Anchor calmly on shared value and objective criteria rather than confrontation.\n")
            append("• Constructive Concession Rule: Never concede unilaterally; pair any adjustment with a reciprocal requirement (timeline, scope, or price).\n")
            append("• Sample Phrase: \"I really value working together here — to make this sustainable on my end, could we adjust [term] in exchange for [commitment]?\"\n")
            append("• Approval Rule: Any drafted message/email requires your review and Send confirmation before dispatch.")
        }.trim()
    }
}
