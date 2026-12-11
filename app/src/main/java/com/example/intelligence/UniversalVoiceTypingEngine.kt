package com.example.intelligence

import com.example.hardware.JarvisAccessibilityService
import java.util.Locale

enum class VoiceTypingAction {
    APPEND_DICTATION,
    DELETE_LAST_WORD,
    DELETE_LAST_SENTENCE,
    REPLACE_SEGMENT,
    CLEAR_FIELD,
    START_SESSION,
    STOP_SESSION,
    NOT_VOICE_TYPING
}

data class VoiceTypingEditResult(
    val action: VoiceTypingAction,
    val updatedText: String,
    val succeeded: Boolean,
    val statusMessage: String
)

/**
 * Capability #12 & Universal Hands-Free Typing:
 * Pure dictation formatting + live Accessibility text editing engine.
 * - Converts spoken punctuation ("comma", "period", "question mark", "new line", "new paragraph")
 * - Edits active text non-destructively ("delete last word", "delete that sentence", "replace X with Y", "clear field")
 * - Works across any active Accessibility editable field and reports honest failure when Accessibility
 *   permission is disabled or no editable field has focus.
 */
object UniversalVoiceTypingEngine {

    @Volatile
    var isVoiceTypingSessionActive: Boolean = false
        private set

    fun startSession() {
        isVoiceTypingSessionActive = true
    }

    fun stopSession() {
        isVoiceTypingSessionActive = false
    }

    /**
     * Converts raw speech tokens into cleanly punctuated text with real newlines and paragraphs.
     */
    fun formatDictatedSegment(rawSpoken: String): String {
        var text = rawSpoken.trim()
        if (text.isBlank()) return ""

        val tokenReplacements = listOf(
            Regex("\\b(?:new|next)\\s+paragraph\\b", RegexOption.IGNORE_CASE) to "\n\n",
            Regex("\\b(?:new|next)\\s+line\\b", RegexOption.IGNORE_CASE) to "\n",
            Regex("\\bquestion\\s+mark\\b", RegexOption.IGNORE_CASE) to "?",
            Regex("\\bexclamation\\s+(?:mark|point)\\b", RegexOption.IGNORE_CASE) to "!",
            Regex("\\bfull\\s+stop\\b", RegexOption.IGNORE_CASE) to ".",
            Regex("\\bperiod\\b", RegexOption.IGNORE_CASE) to ".",
            Regex("\\bcomma\\b", RegexOption.IGNORE_CASE) to ",",
            Regex("\\bsemicolon\\b", RegexOption.IGNORE_CASE) to ";",
            Regex("\\bcolon\\b", RegexOption.IGNORE_CASE) to ":",
            Regex("\\bopen\\s+(?:parenthesis|bracket)\\b", RegexOption.IGNORE_CASE) to "(",
            Regex("\\bclose\\s+(?:parenthesis|bracket)\\b", RegexOption.IGNORE_CASE) to ")"
        )
        for ((regex, symbol) in tokenReplacements) {
            text = text.replace(regex, " $symbol ")
        }

        // Normalize spacing around punctuation and newlines
        text = text.replace(Regex("[ \\t]+([.,?!:;)])"), "$1")
            .replace(Regex("([(])[ \\t]+"), "$1")
            .replace(Regex("[ \\t]*\\n\\n[ \\t]*"), "\n\n")
            .replace(Regex("[ \\t]*\\n[ \\t]*"), "\n")
            .replace(Regex("[ \\t]{2,}"), " ")
            .trim()

        // Capitalize first letter and letters following sentence-ending punctuation or paragraph breaks
        val sb = StringBuilder(text.length)
        var capNext = true
        for (i in text.indices) {
            val ch = text[i]
            if (capNext && ch.isLetter()) {
                sb.append(ch.uppercaseChar())
                capNext = false
            } else {
                sb.append(ch)
                if (ch == '.' || ch == '?' || ch == '!' || ch == '\n') {
                    capNext = true
                } else if (!ch.isWhitespace()) {
                    capNext = false
                }
            }
        }
        return sb.toString()
    }

    /**
     * Pure deterministic transformation on existing editable field text.
     */
    fun applyVoiceTypingOperation(
        existingText: String,
        rawInput: String
    ): VoiceTypingEditResult {
        val clean = SharedIntelligenceCore.stripWakePrefix(rawInput).trim()
        val lower = clean.lowercase(Locale.ROOT)
        if (clean.isBlank()) {
            return VoiceTypingEditResult(VoiceTypingAction.NOT_VOICE_TYPING, existingText, false, "")
        }

        if (lower in setOf("start voice typing", "voice typing mode", "enable voice typing", "dictation mode")) {
            startSession()
            return VoiceTypingEditResult(
                VoiceTypingAction.START_SESSION,
                existingText,
                true,
                "Voice typing mode active. Speak naturally with punctuation like 'comma', 'period', or 'new paragraph', or say 'stop voice typing'."
            )
        }

        if (lower in setOf("stop voice typing", "exit voice typing", "end voice typing", "stop dictation")) {
            stopSession()
            return VoiceTypingEditResult(
                VoiceTypingAction.STOP_SESSION,
                existingText,
                true,
                "Voice typing mode ended."
            )
        }

        if (lower in setOf("clear field", "clear text", "delete everything", "erase all", "clear input")) {
            return VoiceTypingEditResult(
                VoiceTypingAction.CLEAR_FIELD,
                "",
                true,
                "Cleared the active text field."
            )
        }

        if (lower in setOf("delete last word", "remove last word", "undo last word")) {
            val trimmed = existingText.trimEnd()
            if (trimmed.isEmpty()) {
                return VoiceTypingEditResult(VoiceTypingAction.DELETE_LAST_WORD, "", false, "The field is already empty.")
            }
            val lastBreak = trimmed.lastIndexOfAny(charArrayOf(' ', '\n', '\t'))
            val updated = if (lastBreak >= 0) trimmed.substring(0, lastBreak).trimEnd() else ""
            return VoiceTypingEditResult(VoiceTypingAction.DELETE_LAST_WORD, updated, true, "Deleted the last word.")
        }

        if (lower in setOf("delete that sentence", "delete last sentence", "remove last sentence", "undo last sentence", "delete the last sentence")) {
            val trimmed = existingText.trimEnd()
            if (trimmed.isEmpty()) {
                return VoiceTypingEditResult(VoiceTypingAction.DELETE_LAST_SENTENCE, "", false, "The field is already empty.")
            }
            // Strip terminal punctuation of the last sentence, then find previous sentence boundary
            val withoutEndPunct = trimmed.trimEnd('.', '?', '!', ' ')
            val prevBoundary = maxOf(
                withoutEndPunct.lastIndexOf('.'),
                withoutEndPunct.lastIndexOf('?'),
                withoutEndPunct.lastIndexOf('!'),
                withoutEndPunct.lastIndexOf('\n')
            )
            val updated = if (prevBoundary >= 0) {
                withoutEndPunct.substring(0, prevBoundary + 1).trimEnd()
            } else {
                ""
            }
            return VoiceTypingEditResult(VoiceTypingAction.DELETE_LAST_SENTENCE, updated, true, "Deleted the last sentence.")
        }

        val replaceMatch = Regex(
            "^(?:please\\s+)?(?:replace|change)\\s+[\"']?(.+?)[\"']?\\s+(?:with|to)\\s+[\"']?(.+?)[\"']?$",
            RegexOption.IGNORE_CASE
        ).find(clean)
        if (replaceMatch != null) {
            val target = replaceMatch.groupValues[1].trim()
            val replacement = replaceMatch.groupValues[2].trim()
            val idx = existingText.indexOf(target, ignoreCase = true)
            return if (target.isNotBlank() && idx >= 0) {
                val updated = existingText.substring(0, idx) + replacement + existingText.substring(idx + target.length)
                VoiceTypingEditResult(
                    VoiceTypingAction.REPLACE_SEGMENT,
                    updated,
                    true,
                    "Replaced \"$target\" with \"$replacement\"."
                )
            } else {
                VoiceTypingEditResult(
                    VoiceTypingAction.REPLACE_SEGMENT,
                    existingText,
                    false,
                    "Could not find \"$target\" in the current field."
                )
            }
        }

        val dictationPrefix = Regex(
            "^(?:please\\s+)?(?:voice\\s+type|dictate|type\\s+in\\s+field|type\\s+out|type\\s+this|type|write)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).find(clean)
        val payloadRaw = when {
            dictationPrefix != null && !lower.startsWith("type am ") -> dictationPrefix.groupValues[1].trim()
            isVoiceTypingSessionActive -> clean
            else -> return VoiceTypingEditResult(VoiceTypingAction.NOT_VOICE_TYPING, existingText, false, "")
        }

        val formatted = formatDictatedSegment(payloadRaw)
        if (formatted.isBlank()) {
            return VoiceTypingEditResult(VoiceTypingAction.NOT_VOICE_TYPING, existingText, false, "")
        }

        val updated = when {
            existingText.isBlank() -> formatted
            formatted.startsWith("\n") || formatted.firstOrNull() in setOf('.', ',', '?', '!', ':', ';', ')') ->
                existingText.trimEnd() + formatted
            existingText.endsWith("\n") || existingText.endsWith(" ") ->
                existingText + formatted
            else -> "$existingText $formatted"
        }
        return VoiceTypingEditResult(
            VoiceTypingAction.APPEND_DICTATION,
            updated,
            true,
            "Typed: \"$formatted\""
        )
    }

    /**
     * Executes voice typing against the live Android Accessibility focused editable field.
     * Returns null if input is NOT a voice-typing command; otherwise returns an honest status message.
     */
    fun tryHandleAccessibilityVoiceTyping(
        rawInput: String,
        preferredAddress: String = "Sir"
    ): String? {
        val previewCheck = applyVoiceTypingOperation("", rawInput)
        if (previewCheck.action == VoiceTypingAction.NOT_VOICE_TYPING) {
            return null
        }
        if (previewCheck.action == VoiceTypingAction.START_SESSION || previewCheck.action == VoiceTypingAction.STOP_SESSION) {
            return previewCheck.statusMessage
        }
        val acc = JarvisAccessibilityService.activeInstance
            ?: return "Voice typing requires JARVIS Accessibility Assist to be enabled in Android Accessibility Settings, $preferredAddress."
        if (!acc.hasFocusedEditableField()) {
            return "No editable text box is currently focused on screen, $preferredAddress. Tap inside any input box first."
        }
        val currentText = acc.readFocusedEditableText().orEmpty()
        val result = applyVoiceTypingOperation(currentText, rawInput)
        if (!result.succeeded) {
            return result.statusMessage.ifBlank { "Could not update the active text field, $preferredAddress." }
        }
        val written = acc.updateFocusedEditableText(newText = result.updatedText)
        return if (written) {
            "${result.statusMessage}"
        } else {
            "This app's input field rejected programmatic text updates, $preferredAddress."
        }
    }
}
