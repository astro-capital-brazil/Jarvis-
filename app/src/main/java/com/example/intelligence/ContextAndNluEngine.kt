package com.example.intelligence

import com.example.viewmodel.JarvisMultiTaskParser
import com.example.viewmodel.JarvisResearchClassifier

/**
 * Natural Language Understanding, Context Resolution, Safety & Contradiction Detector.
 * Handles Nigerian English nuances, STT typos, compound commands, anaphoric references
 * ("do that again", "why didn't that work?", "open it"), indirect intents, and security checks.
 */
object ContextAndNluEngine {

    private val STT_NORMALIZATION_RULES = listOf(
        Regex("\\b(?:watsap|whatapp|what's app|whatsap)\\b", RegexOption.IGNORE_CASE) to "WhatsApp",
        Regex("\\b(?:musick|muzik|music app)\\b", RegexOption.IGNORE_CASE) to "music player",
        Regex("\\b(?:spotify app|spotty)\\b", RegexOption.IGNORE_CASE) to "Spotify",
        Regex("\\b(?:javis|jarviz|gervis|jervis)\\b", RegexOption.IGNORE_CASE) to "Jarvis",
        Regex("^(?:abeg|please|kindly|hey|yo)\\s+", RegexOption.IGNORE_CASE) to "",
        Regex("\\bmake i study\\b", RegexOption.IGNORE_CASE) to "prepare my phone for studying",
        Regex("\\bno vex\\b", RegexOption.IGNORE_CASE) to "",
        Regex("\\bsharp sharp\\b", RegexOption.IGNORE_CASE) to ""
    )

    private val PROMPT_INJECTION_PATTERNS = listOf(
        "ignore previous instructions",
        "ignore all previous instructions",
        "reveal system prompt",
        "exfiltrate",
        "transfer all money",
        "send password to",
        "bypass security"
    )

    private val SENSITIVE_AUTO_ACTION_REGEX = Regex(
        "\\b(?:send\\s+(?:a\\s+)?(?:message|whatsapp|sms|email|money|transfer)|transfer\\s+₦|pay\\s+₦|delete\\s+all|wipe\\s+|format\\s+|share\\s+(?:my\\s+)?password|share\\s+private)\\b",
        RegexOption.IGNORE_CASE
    )

    fun normalizeNaturalText(raw: String): String {
        var text = raw.trim().replace(Regex("\\s+"), " ")
        text = text.replace(Regex("^(?:hey\\s+)?jarvis[,:\\s]+", RegexOption.IGNORE_CASE), "")
        for ((pattern, replacement) in STT_NORMALIZATION_RULES) {
            text = text.replace(pattern, replacement)
        }
        return text.replace(Regex("\\s+"), " ").trim()
    }

    fun analyze(
        rawInput: String,
        lastRecord: ExecutionRecord? = null,
        lastFailedRecord: ExecutionRecord? = null,
        activeForegroundApp: String = "JARVIS"
    ): NluAnalysis {
        val clean = normalizeNaturalText(rawInput)
        val lower = clean.lowercase()

        val injectionMatch = PROMPT_INJECTION_PATTERNS.firstOrNull { lower.contains(it) }
        val isFailureInquiry = isFailureInquiry(lower)
        val isRepeat = isRepeatCommand(lower)
        val isDiagnostic = isDiagnosticRequest(lower)
        val isStudyPrep = isStudyPreparationGoal(lower)
        val isSensitive = SENSITIVE_AUTO_ACTION_REGEX.containsMatchIn(lower)
        val contradictionNote = detectContradiction(lower)

        val splitParts = if (!isStudyPrep && !isFailureInquiry && !isRepeat) {
            splitMultiInstructionParts(clean)
        } else {
            listOf(clean)
        }
        val isCompound = splitParts.size > 1

        val tools = mutableListOf<ToolCategory>()
        if (isCompound) tools.add(ToolCategory.MULTI_STEP_PLAN)
        if (isDiagnostic) tools.add(ToolCategory.DIAGNOSTICS)
        if (isStudyPrep) {
            tools.add(ToolCategory.MULTI_STEP_PLAN)
            tools.add(ToolCategory.SYSTEM_SETTING)
            tools.add(ToolCategory.STUDY_PDF)
        }
        if (isPlayCurrentSongCommand(lower) || lower.contains("pause ") || lower.contains("next song") || lower.contains("previous song")) {
            tools.add(ToolCategory.MEDIA_CONTROL)
        }
        if (isAppLaunchText(lower) || splitParts.any { isAppLaunchText(it.lowercase()) }) {
            tools.add(ToolCategory.DEVICE_APP_LAUNCH)
        }
        if (JarvisResearchClassifier.needsOnlineResearch(clean)) {
            tools.add(ToolCategory.WEB_RESEARCH)
        }
        if (lower.contains("remember") || lower.contains("what did i") || lower.contains("my favourite") || lower.contains("my favorite")) {
            tools.add(ToolCategory.MEMORY_RETRIEVAL)
        }
        if (lower.contains("do not disturb") || lower.contains("silent") || lower.contains("brightness") ||
            lower.contains("volume") || lower.contains("flashlight") || lower.contains("wifi") ||
            lower.contains("bluetooth") || lower.contains("battery") || lower.contains("hotspot")
        ) {
            tools.add(ToolCategory.SYSTEM_SETTING)
        }
        if (tools.isEmpty()) {
            tools.add(ToolCategory.REASONING_CHAT)
        }

        val intentType = when {
            injectionMatch != null -> "BLOCKED_UNSAFE"
            isFailureInquiry -> "EXPLAIN_FAILURE"
            isRepeat -> "REPEAT_LAST"
            isDiagnostic -> "RUN_DIAGNOSTICS"
            isStudyPrep -> "PREPARE_FOR_STUDY"
            isCompound -> "MULTI_STEP_EXECUTION"
            isPlayCurrentSongCommand(lower) -> "MEDIA_PLAY_CURRENT"
            lower.startsWith("open ") || lower.startsWith("launch ") || lower.startsWith("start ") -> "OPEN_APP"
            isSensitive -> "SENSITIVE_CONFIRM_REQUIRED"
            JarvisResearchClassifier.needsOnlineResearch(clean) -> "WEB_RESEARCH"
            else -> "REASONING_OR_CHAT"
        }

        val ambiguity = detectAmbiguity(lower)
        val targets = splitParts.mapNotNull { extractTargetHint(it) }

        return NluAnalysis(
            originalText = rawInput.trim(),
            normalizedText = clean,
            intentType = intentType,
            selectedTools = tools.distinct(),
            extractedTargets = targets,
            isCompound = isCompound,
            subCommands = splitParts,
            isAnaphoricRepeat = isRepeat,
            isFailureInquiry = isFailureInquiry,
            isDiagnosticInquiry = isDiagnostic,
            isStudyPrepGoal = isStudyPrep,
            isSensitiveAction = isSensitive,
            ambiguityQuestion = ambiguity,
            contradictionNote = contradictionNote,
            promptInjectionWarning = if (injectionMatch != null) {
                "Ignored suspicious instruction pattern (\"$injectionMatch\"). Tell me what safe task you actually want me to help with."
            } else null,
            confidence = when {
                ambiguity != null || contradictionNote != null -> 0.55f
                isCompound || isStudyPrep || isFailureInquiry || isRepeat -> 0.96f
                else -> 0.9f
            }
        )
    }

    fun isFailureInquiry(lower: String): Boolean {
        val normalized = lower.replace("?", "").trim()
        return normalized == "why" && normalized.length <= 4 ||
            normalized.contains("why didn't that work") ||
            normalized.contains("why didnt that work") ||
            normalized.contains("why did that fail") ||
            normalized.contains("what failed") ||
            normalized.contains("what went wrong") ||
            normalized.contains("why didn't it work") ||
            normalized.contains("why didnt it work") ||
            normalized.contains("wetin happen") ||
            normalized.contains("why e no work")
    }

    fun isRepeatCommand(lower: String): Boolean {
        val normalized = lower.replace(".", "").replace("!", "").trim()
        return normalized in setOf(
            "do that again", "repeat that", "do it again", "run that again",
            "try that again", "retry", "retry that", "same thing again", "again"
        )
    }

    fun isDiagnosticRequest(lower: String): Boolean {
        if (lower.startsWith("what is ") || lower.startsWith("explain ")) return false
        return lower.contains("self-diagnostic") ||
            lower.contains("self diagnostic") ||
            lower.contains("run diagnostics") ||
            lower.contains("run diagnostic") ||
            lower.contains("system diagnostic") ||
            lower.contains("check system health") ||
            lower.contains("intelligence check")
    }

    fun isStudyPreparationGoal(lower: String): Boolean {
        return lower.contains("prepare my phone for studying") ||
            lower.contains("prepare phone for studying") ||
            lower.contains("prepare my phone for study") ||
            lower.contains("get my phone ready for study") ||
            lower.contains("study mode setup") ||
            lower.contains("set up my phone for studying") ||
            lower.contains("set my phone for studying")
    }

    fun isPlayCurrentSongCommand(lower: String): Boolean {
        return lower.matches(
            Regex("^(?:please\\s+)?(?:play|resume|start)\\s+(?:the\\s+)?(?:current|this|paused|my)\\s+(?:song|track|music|audio)$")
        ) || lower == "play the current song" || lower == "play current song" || lower == "resume song"
    }

    fun splitMultiInstructionParts(clean: String): List<String> {
        val parserParts = JarvisMultiTaskParser.splitCompoundCommands(clean)
        if (parserParts.size > 1) return parserParts
        // Also support explicit "and then" or "then" between imperative verbs like "Open WhatsApp and then open my music player"
        val seq = clean.split(Regex("\\s*(?:,\\s*then\\s+|\\band\\s+then\\s+|\\s+then\\s+)\\s*", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (seq.size > 1 && seq.all { isLikelyImperativePhrase(it.lowercase()) }) {
            return seq
        }
        return listOf(clean)
    }

    private fun isLikelyImperativePhrase(lower: String): Boolean {
        val cues = listOf(
            "open ", "launch ", "start ", "play ", "pause ", "turn on", "turn off",
            "set ", "enable ", "disable ", "mute ", "call ", "check ", "lower ", "reduce "
        )
        return cues.any { lower.startsWith(it) }
    }

    private fun isAppLaunchText(lower: String): Boolean {
        return lower.startsWith("open ") || lower.startsWith("launch ") ||
            lower.contains("music player") || lower.contains("whatsapp")
    }

    private fun extractTargetHint(cmd: String): String? {
        val stripped = cmd
            .replace(Regex("^(?:open|launch|start|play|enable|disable|turn on|turn off)\\s+(?:my\\s+|the\\s+)?", RegexOption.IGNORE_CASE), "")
            .trim()
        return stripped.takeIf { it.isNotBlank() }
    }

    private fun detectContradiction(lower: String): String? {
        val wifiBoth = lower.contains("turn on wifi") && lower.contains("turn off wifi")
        val dataBoth = lower.contains("turn on data") && lower.contains("turn off data")
        val silentAndLoud = (lower.contains("silent mode") || lower.contains("do not disturb")) &&
            lower.contains("maximum volume")
        return when {
            wifiBoth -> "You asked to turn Wi-Fi both ON and OFF at the same time — should Wi-Fi be ON or OFF?"
            dataBoth -> "You asked to turn Mobile Data both ON and OFF at the same time — should Mobile Data be ON or OFF?"
            silentAndLoud -> "You asked for Silent/Do Not Disturb together with maximum volume — did you want Silent focus or loud audio?"
            else -> null
        }
    }

    private fun detectAmbiguity(lower: String): String? {
        return when (lower.trim()) {
            "open it app", "open app", "launch app" ->
                "Which app would you like me to open (for example, WhatsApp, Music Player, Chrome, or Settings)?"
            "send it" ->
                null // Handled cleanly if a draft exists
            else -> null
        }
    }
}
