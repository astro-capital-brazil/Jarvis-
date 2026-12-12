package com.example.intelligence

import android.content.Context
import com.example.data.JarvisPdfManager
import com.example.data.JarvisVaultRepository
import com.example.data.LearnV2Repository
import com.example.hardware.JarvisAccessibilityService
import com.example.hardware.JarvisDeviceAdminController
import com.example.hardware.JarvisPermissionManager
import com.example.hardware.PhoneControlManager
import com.example.model.PdfVaultItem
import com.example.model.StudyMessage
import com.example.model.StudyPersona
import com.example.model.VoiceGender
import com.example.model.VoicePersona
import java.io.File
import java.util.Locale
import java.util.UUID

data class AutonomousActionOutcome(
    val handled: Boolean,
    val replyText: String = "",
    val postNotificationTitle: String? = null,
    val postNotificationBody: String? = null,
    val voiceGenderChangedTo: VoiceGender? = null,
    val isConversationalFollowUp: Boolean = false
)

/**
 * Shared Autonomous Background & Cross-Surface Execution Router.
 * Allows Jarvis to perform real background tasks without launching/changing the user's current foreground UI:
 * - Self-modification (voice gender, hands-free, always-listening, autonomous toggles)
 * - Device Admin privacy/security policies (lock screen, camera privacy lock, timeout/password policy, audit)
 * - Contact saving via voice
 * - Live screen & audio translation
 * - Background sandbox coding (HTML websites, Kotlin, Python, SQL) with completion alert
 * - Recent PDF summarize + silent background upload to Study with J + reminder
 */
object JarvisAutonomousActionRouter {

    fun tryExecute(
        context: Context,
        rawInput: String,
        preferredAddress: String,
        centralBrain: CentralJarvisBrain,
        phoneControlManager: PhoneControlManager,
        vaultRepository: JarvisVaultRepository,
        skipSyncCoding: Boolean = false
    ): AutonomousActionOutcome {
        val appCtx = context.applicationContext
        val clean = SharedIntelligenceCore.stripWakePrefix(rawInput).trim()
        val lower = clean.lowercase(Locale.ROOT)
        if (clean.isBlank()) return AutonomousActionOutcome(handled = false)

        // 0. Resolve any pending permission-first Worker Sub-AI / Self-Upgrade proposal
        centralBrain.tryResolvePendingProposal(clean, preferredAddress)?.let { resolved ->
            centralBrain.recordTurnOutcome(clean, resolved, surface = IntelligenceSurface.BACKGROUND_VOICE)
            return AutonomousActionOutcome(
                handled = true,
                replyText = resolved,
                isConversationalFollowUp = false
            )
        }

        // 1. Voice Gender & Settings Self-Modification
        handleSelfModification(clean, lower, preferredAddress, centralBrain, vaultRepository)?.let { outcome ->
            centralBrain.recordTurnOutcome(clean, outcome.replyText, surface = IntelligenceSurface.BACKGROUND_VOICE)
            return outcome
        }

        // 2. Device Admin & Privacy Policy Controls
        handleDeviceAdminCommand(appCtx, lower, preferredAddress, phoneControlManager)?.let { reply ->
            centralBrain.recordTurnOutcome(clean, reply, surface = IntelligenceSurface.BACKGROUND_VOICE)
            return AutonomousActionOutcome(handled = true, replyText = reply)
        }

        // 3. Voice Contact Saving ("save contact Michael 08031234567" / "save Charity's number 080...")
        handleContactSaveCommand(clean, lower, preferredAddress, phoneControlManager)?.let { reply ->
            centralBrain.recordTurnOutcome(clean, reply, surface = IntelligenceSurface.BACKGROUND_VOICE)
            return AutonomousActionOutcome(handled = true, replyText = reply)
        }

        // 4. Screen & Audio Translation (Reads visible screen via Accessibility when available)
        handleScreenOrAudioTranslation(appCtx, clean, lower, preferredAddress)?.let { outcome ->
            centralBrain.recordTurnOutcome(clean, outcome.replyText, surface = IntelligenceSurface.BACKGROUND_VOICE)
            return outcome
        }

        // 5. Background PDF Search / Summarize & Silent Study Upload
        handleBackgroundPdfWorkflow(appCtx, clean, lower, preferredAddress, vaultRepository)?.let { outcome ->
            centralBrain.recordTurnOutcome(clean, outcome.replyText, surface = IntelligenceSurface.BACKGROUND_VOICE, mediaLabel = "PDF Workflow")
            return outcome
        }

        // 6. Background Sandbox Code / Website Generation (never leaves foreground app)
        if (!skipSyncCoding) {
            handleBackgroundSandboxCoding(clean, lower, preferredAddress, centralBrain)?.let { outcome ->
                centralBrain.recordTurnOutcome(clean, outcome.replyText, surface = IntelligenceSurface.BACKGROUND_VOICE)
                return outcome
            }
        }

        // 7. Cross-Surface Temporal Recall ("what did we discuss in study?", "what picture did I send?")
        centralBrain.temporalMemoryStore.buildCrossSurfaceRecallReply(clean, preferredAddress)?.let { recallReply ->
            return AutonomousActionOutcome(handled = true, replyText = recallReply, isConversationalFollowUp = true)
        }

        // 8. Codebase Self-Understanding / Self-Upgrade / Worker Sub-AI Permission-First Proposals
        centralBrain.handleSelfArchitectureOrWorkerProposal(clean, preferredAddress)?.let { archReply ->
            return AutonomousActionOutcome(handled = true, replyText = archReply, isConversationalFollowUp = true)
        }

        // 9. Talk-first Diagnostic & Missing Permission Guidance
        if (lower.contains("what permissions") || lower.contains("missing permission") || lower.contains("check permissions")) {
            val guidance = JarvisPermissionManager(appCtx).buildSpokenMissingPermissionGuidance(preferredAddress)
                ?: "All key permissions are granted and healthy, $preferredAddress!"
            return AutonomousActionOutcome(handled = true, replyText = guidance)
        }

        return AutonomousActionOutcome(handled = false)
    }

    private fun handleSelfModification(
        clean: String,
        lower: String,
        addr: String,
        centralBrain: CentralJarvisBrain,
        vaultRepository: JarvisVaultRepository
    ): AutonomousActionOutcome? {
        val wantsFemaleVoice = (lower.contains("voice") || lower.contains("speak")) &&
            (lower.contains("female") || lower.contains("woman") || lower.contains("girl") || lower.contains("lady"))
        val wantsMaleVoice = (lower.contains("voice") || lower.contains("speak")) &&
            (lower.contains("male") || lower.contains("man") || lower.contains("boy") || lower.contains("british"))

        if (wantsFemaleVoice) {
            vaultRepository.updateSettings { it.copy(voicePersona = VoicePersona.WARM_FEMALE) }
            return AutonomousActionOutcome(
                handled = true,
                replyText = "Done, $addr — I switched my voice to Warm Female. How does this sound?",
                voiceGenderChangedTo = VoiceGender.FEMALE
            )
        }
        if (wantsMaleVoice) {
            vaultRepository.updateSettings { it.copy(voicePersona = VoicePersona.MCU_BRITISH_MALE) }
            return AutonomousActionOutcome(
                handled = true,
                replyText = "Voice switched back to British Male, $addr. Back in classic form!",
                voiceGenderChangedTo = VoiceGender.MALE
            )
        }

        if (lower.contains("hands free") || lower.contains("hands-free")) {
            val enable = !lower.contains("off") && !lower.contains("disable") && !lower.contains("stop")
            vaultRepository.updateSettings { it.copy(handsFreeModeEnabled = enable) }
            return AutonomousActionOutcome(
                handled = true,
                replyText = "Hands-free continuous voice relistening is now ${if (enable) "ON" else "OFF"}, $addr."
            )
        }

        if (lower.contains("always listen")) {
            val enable = !lower.contains("off") && !lower.contains("disable") && !lower.contains("stop")
            vaultRepository.updateSettings { it.copy(alwaysListeningEnabled = enable) }
            return AutonomousActionOutcome(
                handled = true,
                replyText = "Background wake listening ('Hey Jarvis') is now ${if (enable) "ON" else "OFF"}, $addr."
            )
        }

        val nameMatch = Regex("(?:call me|change my name to)\\s+([A-Za-z][A-Za-z0-9_-]{1,24})", RegexOption.IGNORE_CASE).find(clean)
        if (nameMatch != null) {
            val newName = nameMatch.groupValues[1].trim()
            centralBrain.setPreferredAddress(newName)
            return AutonomousActionOutcome(
                handled = true,
                replyText = "Got it! From now on I will call you $newName."
            )
        }
        return null
    }

    private fun handleDeviceAdminCommand(
        appCtx: Context,
        lower: String,
        addr: String,
        phoneControlManager: PhoneControlManager
    ): String? {
        val adminController = JarvisDeviceAdminController(appCtx)
        return when {
            lower.contains("enable device admin") || lower.contains("grant device admin") || lower.contains("activate device admin") -> {
                if (adminController.isDeviceAdminActive()) {
                    "Device Administrator is already active for JARVIS, $addr!"
                } else {
                    adminController.openDeviceAdminActivation()
                    "I opened Phone Settings so you can tap Activate for JARVIS Device Administration, $addr."
                }
            }
            lower.contains("device admin status") || lower.contains("security audit") || lower.contains("security status") -> {
                adminController.getSecurityPolicySummary(addr)
            }
            lower.contains("disable camera") || lower.contains("lock camera") || lower.contains("turn off camera") -> {
                adminController.setCameraDisabled(true, addr).second
            }
            lower.contains("enable camera") || lower.contains("unlock camera") || lower.contains("allow camera") -> {
                adminController.setCameraDisabled(false, addr).second
            }
            lower.contains("auto lock") || lower.contains("lock timeout") -> {
                val secs = Regex("(\\d+)\\s*(?:sec|second|seconds)").find(lower)?.groupValues?.get(1)?.toLongOrNull()
                    ?: Regex("(\\d+)\\s*(?:min|minute|minutes)").find(lower)?.groupValues?.get(1)?.toLongOrNull()?.times(60L)
                    ?: 60L
                adminController.setMaximumTimeToLockMs(secs * 1000L, addr).second
            }
            lower.contains("password length") || lower.contains("minimum password") -> {
                val len = Regex("(\\d+)").find(lower)?.groupValues?.get(1)?.toIntOrNull() ?: 6
                adminController.setMinimumPasswordLength(len, addr).second
            }
            lower.contains("unlock my phone") || lower.contains("unlock phone") ||
                lower.contains("unlock screen") || lower.contains("unlock the phone") ||
                lower == "unlock" || lower.contains("open my phone") -> {
                phoneControlManager.wakeOrUnlockScreen()
            }
            lower.contains("lock screen") || lower.contains("lock my phone") ||
                lower.contains("lock the phone") || lower.contains("lock phone") -> {
                phoneControlManager.lockDeviceScreen()
            }
            else -> null
        }
    }

    private fun handleContactSaveCommand(
        clean: String,
        lower: String,
        addr: String,
        phoneControlManager: PhoneControlManager
    ): String? {
        val looksLikeSaveContact = (lower.contains("save contact") || lower.contains("add contact") ||
            (lower.contains("save ") && (lower.contains("number") || lower.contains("phone"))))
        if (!looksLikeSaveContact) return null

        val phoneMatch = Regex("(\\+?\\d[\\d\\s\\-]{6,16}\\d)").find(clean)
        val phoneNumber = phoneMatch?.value?.replace(Regex("[\\s\\-]+"), "")?.trim().orEmpty()
        val beforePhone = if (phoneMatch != null) clean.substring(0, phoneMatch.range.first) else clean
        val nameGuess = beforePhone
            .replace(Regex("^(?:please\\s+)?(?:save|add)\\s+(?:new\\s+)?(?:contact|number|phone)\\s*(?:for|of|named|as)?\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\b(?:'s|s)?\\s*(?:number|phone|contact|as)\\b", RegexOption.IGNORE_CASE), "")
            .trim()
            .trimEnd(':', '-', ',')

        if (nameGuess.isBlank() || phoneNumber.isBlank()) {
            return "Sure $addr — say both the name and phone number, like 'save contact Charity 08031234567'."
        }
        return phoneControlManager.saveContact(nameGuess, phoneNumber)
    }

    private fun handleScreenOrAudioTranslation(
        appCtx: Context,
        clean: String,
        lower: String,
        addr: String
    ): AutonomousActionOutcome? {
        val isAudioTranslate = lower.contains("translate") && (lower.contains("audio") || lower.contains("voice note") || lower.contains("sound"))
        if (isAudioTranslate) {
            val targetLang = TranslationIntelligenceEngine.detectTranslationIntent(clean)?.targetLanguage ?: "English"
            val msg = "I'm ready to translate audio into $targetLang, $addr. " +
                "Note: Android isolates internal voice-note audio inside third-party apps for security, so share the audio file directly to JARVIS or play it near the mic and tell me what was heard!"
            return AutonomousActionOutcome(handled = true, replyText = msg, isConversationalFollowUp = true)
        }

        val isScreenTranslate = lower.contains("translate") && (
            lower.contains("this message") || lower.contains("this chat") ||
                lower.contains("this screen") || lower.contains("on my screen") ||
                lower == "translate" || lower.startsWith("translate to ") || lower.startsWith("translate into ")
            )
        if (!isScreenTranslate) return null

        val acc = JarvisAccessibilityService.activeInstance
        val visibleText = acc?.readVisibleScreenText(1600).orEmpty().trim()
        if (acc == null) {
            JarvisPermissionManager(appCtx).openPermissionSettingById("accessibility")
            return AutonomousActionOutcome(
                handled = true,
                replyText = "$addr, grant JARVIS Deep Control Accessibility once in Settings so I can read and translate WhatsApp or on-screen messages instantly!"
            )
        }
        if (visibleText.isBlank()) {
            return AutonomousActionOutcome(
                handled = true,
                replyText = "I checked your active screen, $addr, but didn't spot readable text yet. Open the message on screen and tap me again!"
            )
        }
        val targetLang = TranslationIntelligenceEngine.detectTranslationIntent(clean)?.targetLanguage ?: "English"
        val plan = TranslationRequestPlan(sourceText = visibleText.take(650), targetLanguage = targetLang, includeCulturalNotes = true)
        val offline = TranslationIntelligenceEngine.buildOfflineCulturalTranslation(plan)
        val detectedLang = TranslationIntelligenceEngine.detectLanguageHeuristic(visibleText)
        val reply = offline ?: "Screen message ($detectedLang -> $targetLang):\n\"${visibleText.take(260)}\"\n\nConnect online for full nuance translation of longer passages, $addr."
        return AutonomousActionOutcome(handled = true, replyText = reply)
    }

    private fun handleBackgroundPdfWorkflow(
        appCtx: Context,
        clean: String,
        lower: String,
        addr: String,
        vaultRepository: JarvisVaultRepository
    ): AutonomousActionOutcome? {
        val mentionsPdf = lower.contains("pdf") || lower.contains("handout")
        val wantsPdfAction = mentionsPdf && (
            lower.contains("summarize") || lower.contains("summary") ||
                lower.contains("upload") || lower.contains("study") || lower.contains("recent") || lower.contains("latest")
            )
        if (!wantsPdfAction) return null

        val stopTokens = setOf("summarize", "summary", "upload", "recent", "latest", "the", "my", "pdf", "to", "study", "and", "set", "reminder", "for", "of", "in", "please", "jarvis")
        val hintTokens = lower.split(Regex("[^a-z0-9]+")).filter { it.length >= 3 && it !in stopTokens }

        // 1. Search Vault PDFs first
        var matchedPdf: PdfVaultItem? = vaultRepository.pdfs.value.firstOrNull { pdf ->
            hintTokens.isEmpty() || hintTokens.any { tok ->
                pdf.title.contains(tok, ignoreCase = true) ||
                    pdf.subject.contains(tok, ignoreCase = true) ||
                    pdf.extractedContent.contains(tok, ignoreCase = true)
            }
        }

        // 2. Fallback: scan Downloads/app storage via DownloadAndFileEngine
        if (matchedPdf == null) {
            val fileEngine = DownloadAndFileEngine(appCtx)
            val foundFile = fileEngine.searchFiles(hintTokens.firstOrNull().orEmpty())
                .firstOrNull { it.name.endsWith(".pdf", ignoreCase = true) || it.mimeType.contains("pdf", true) }
            if (foundFile != null) {
                val f = File(foundFile.pathOrUri)
                val extracted = if (f.exists()) JarvisPdfManager(appCtx).extractFullPdfContent(f.absolutePath) else ""
                matchedPdf = PdfVaultItem(
                    id = UUID.randomUUID().toString(),
                    title = foundFile.name.removeSuffix(".pdf"),
                    subject = hintTokens.firstOrNull()?.uppercase(Locale.US) ?: "Study",
                    filePath = foundFile.pathOrUri,
                    summaryText = extracted.take(450).ifBlank { "Imported from ${foundFile.sourceScope}: ${foundFile.name}" },
                    extractedContent = extracted.ifBlank { foundFile.name },
                    pageCount = 1,
                    progressPercent = 10
                )
                vaultRepository.upsertPdf(matchedPdf)
            }
        }

        if (matchedPdf == null) {
            return AutonomousActionOutcome(
                handled = true,
                replyText = "I searched your saved PDFs and recent downloads, $addr, and couldn't find a matching PDF yet. Share it to JARVIS once and I'll handle the rest in background!"
            )
        }

        val summarySnippet = matchedPdf.summaryText.ifBlank {
            matchedPdf.extractedContent.take(360).ifBlank { "${matchedPdf.title} (${matchedPdf.pageCount} pages)" }
        }

        // Silently create/attach Study session in background if requested
        val addedToStudy = lower.contains("study") || lower.contains("upload") || lower.contains("learn")
        if (addedToStudy) {
            val learnRepo = LearnV2Repository(appCtx)
            val created = learnRepo.createNewStudySession(
                title = "Study: ${matchedPdf.title}".take(65),
                pdfId = matchedPdf.id,
                pdfTitle = matchedPdf.title,
                persona = StudyPersona.JARVIS_1_0
            )
            val introMsg = StudyMessage(
                id = UUID.randomUUID().toString(),
                isFromUser = false,
                text = "Loaded **${matchedPdf.title}** silently in background for Study!\n\n**Quick Summary:** $summarySnippet"
            )
            learnRepo.upsertStudySession(created.copy(messages = listOf(introMsg)))
        }

        // Optional reminder ("set a reminder at 5pm" or "remind me later")
        var reminderNote = ""
        if (lower.contains("remind")) {
            val triggerAt = System.currentTimeMillis() + (60L * 60L * 1000L)
            vaultRepository.setPdfReminder(matchedPdf.id, triggerAt, "In 1 hour")
            reminderNote = " Reminder armed!"
        }

        val statusSummary = if (addedToStudy) {
            "Done in background, $addr! Uploaded \"${matchedPdf.title}\" to Study with J.$reminderNote Quick summary: ${summarySnippet.take(180)}"
        } else {
            "Summary of \"${matchedPdf.title}\", $addr: ${summarySnippet.take(240)}"
        }

        return AutonomousActionOutcome(
            handled = true,
            replyText = statusSummary,
            postNotificationTitle = "PDF Ready: ${matchedPdf.title}",
            postNotificationBody = statusSummary.take(180)
        )
    }

    fun isSandboxCodeRequest(lower: String): Boolean {
        val hasVerb = lower.contains("build ") || lower.contains("create ") ||
            lower.contains("generate ") || lower.contains("write ") || lower.contains("code ")
        val hasTarget = lower.contains("website") || lower.contains("web page") || lower.contains("webpage") ||
            lower.contains("landing page") || lower.contains("html") || lower.contains("css") ||
            lower.contains("javascript") || lower.contains("typescript") || lower.contains("python") ||
            lower.contains("kotlin") || lower.contains("java") || lower.contains("c++") ||
            lower.contains("sql") || lower.contains("php") || lower.contains("json") ||
            lower.contains("xml") || lower.contains("yaml") || lower.contains("bash") ||
            lower.contains("markdown") || lower.contains("code") || lower.contains("script") ||
            lower.contains("program") || lower.contains("sandbox")
        return hasVerb && hasTarget
    }

    fun detectRequestedCodeLanguage(lower: String): CodeLanguage = when {
        lower.contains("website") || lower.contains("web page") || lower.contains("webpage") ||
            lower.contains("landing page") || lower.contains("html") -> CodeLanguage.HTML
        lower.contains("css") || lower.contains("stylesheet") -> CodeLanguage.CSS
        lower.contains("typescript") || lower.contains(" ts ") -> CodeLanguage.TYPESCRIPT
        lower.contains("javascript") || lower.contains(" js ") || lower.contains("node") -> CodeLanguage.JAVASCRIPT
        lower.contains("python") || lower.contains(" py ") -> CodeLanguage.PYTHON
        lower.contains("c++") || lower.contains("cpp") -> CodeLanguage.CPP
        lower.contains(" c ") || lower.contains("c language") || lower.contains("c program") -> CodeLanguage.C
        lower.contains("kotlin") -> CodeLanguage.KOTLIN
        lower.contains("java") -> CodeLanguage.JAVA
        lower.contains("sql") || lower.contains("database") || lower.contains("schema") -> CodeLanguage.SQL
        lower.contains("php") -> CodeLanguage.PHP
        lower.contains("json") -> CodeLanguage.JSON
        lower.contains("xml") -> CodeLanguage.XML
        lower.contains("yaml") || lower.contains("yml") -> CodeLanguage.YAML
        lower.contains("bash") || lower.contains("shell") -> CodeLanguage.BASH
        lower.contains("markdown") || lower.contains("readme") -> CodeLanguage.MARKDOWN
        else -> CodeLanguage.HTML
    }

    fun buildOfflineSandboxProject(clean: String, lower: String): Triple<CodeLanguage, String, String> {
        val lang = detectRequestedCodeLanguage(lower)
        val stamp = System.currentTimeMillis() % 100_000L
        val slug = lang.name.lowercase(Locale.ROOT)
        val relPath = when (lang) {
            CodeLanguage.HTML -> "web/jarvis_site_$stamp.html"
            else -> "$slug/project_$stamp.${lang.extension}"
        }
        val safeTitle = clean.replace("\"", "'").replace("<", "&lt;").take(60)
        val code = when (lang) {
            CodeLanguage.HTML -> """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  <title>$safeTitle</title>
                  <style>
                    body { font-family: system-ui, sans-serif; background: #0b1220; color: #eef6ff; margin: 0; padding: 28px; }
                    .card { max-width: 720px; margin: auto; background: #132038; border: 1px solid #00e5ff44; border-radius: 14px; padding: 24px; }
                    h1 { color: #00e5ff; margin-top: 0; }
                    button { background: #00e5ff; color: #07101d; border: none; border-radius: 8px; padding: 10px 16px; font-weight: 700; cursor: pointer; }
                  </style>
                </head>
                <body>
                  <main class="card">
                    <h1>$safeTitle</h1>
                    <p id="status">Generated cleanly inside JARVIS Sandbox.</p>
                    <button type="button" onclick="document.getElementById('status').textContent='Interactive check passed!'">Test Action</button>
                  </main>
                </body>
                </html>
            """.trimIndent()
            CodeLanguage.PYTHON -> """
                # Generated by JARVIS Background Sandbox
                # Request: $clean

                def run_task(topic: str) -> str:
                    return f"Completed sandbox task: {topic}"

                if __name__ == "__main__":
                    print(run_task("$safeTitle"))
            """.trimIndent()
            CodeLanguage.KOTLIN -> """
                package sandbox

                // Generated by JARVIS Background Sandbox
                // Request: $clean
                data class SandboxModule(val goal: String, val ready: Boolean = true)

                fun main() {
                    println(SandboxModule("$safeTitle"))
                }
            """.trimIndent()
            CodeLanguage.SQL -> """
                -- Generated by JARVIS Background Sandbox
                -- Request: $clean
                CREATE TABLE IF NOT EXISTS jarvis_items (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    title TEXT NOT NULL,
                    created_at INTEGER NOT NULL
                );
                INSERT INTO jarvis_items (title, created_at) VALUES ('$safeTitle', 1);
                SELECT id, title FROM jarvis_items ORDER BY id DESC;
            """.trimIndent()
            CodeLanguage.JAVASCRIPT -> """
                // Generated by JARVIS Background Sandbox: $safeTitle
                function runProject(goal) {
                  const message = `Sandbox ready: ${'$'}{goal}`;
                  console.log(message);
                  return message;
                }
                runProject("$safeTitle");
            """.trimIndent()
            CodeLanguage.TYPESCRIPT -> """
                // Generated by JARVIS Background Sandbox: $safeTitle
                interface ProjectSpec {
                  goal: string;
                  active: boolean;
                }
                export function initProject(goal: string): ProjectSpec {
                  return { goal, active: true };
                }
                console.log(initProject("$safeTitle"));
            """.trimIndent()
            CodeLanguage.JAVA -> """
                // Generated by JARVIS Background Sandbox: $safeTitle
                public class Main {
                    public static void main(String[] args) {
                        System.out.println("Sandbox ready: $safeTitle");
                    }
                }
            """.trimIndent()
            CodeLanguage.C -> """
                #include <stdio.h>

                int main(void) {
                    printf("Sandbox ready: %s\n", "$safeTitle");
                    return 0;
                }
            """.trimIndent()
            CodeLanguage.CPP -> """
                #include <iostream>
                #include <string>

                int main() {
                    std::string goal = "$safeTitle";
                    std::cout << "Sandbox ready: " << goal << std::endl;
                    return 0;
                }
            """.trimIndent()
            else -> lang.starterSnippet
        }
        return Triple(lang, relPath, code)
    }

    private fun handleBackgroundSandboxCoding(
        clean: String,
        lower: String,
        addr: String,
        centralBrain: CentralJarvisBrain
    ): AutonomousActionOutcome? {
        if (!isSandboxCodeRequest(lower)) return null

        val (_, relPath, generatedCode) = buildOfflineSandboxProject(clean, lower)

        val (ok, msg) = centralBrain.softwareDevEngine.writeSandboxFileWithBackup(
            relativePath = relPath,
            newContent = generatedCode,
            isCoreTarget = false,
            explicitApproval = true
        )
        return if (ok) {
            val reply = "Built your file quietly in the background without disturbing your screen, $addr! Saved `jarvis_sandbox/$relPath`. $msg"
            AutonomousActionOutcome(
                handled = true,
                replyText = reply,
                postNotificationTitle = "Code Ready in Sandbox",
                postNotificationBody = "Generated $relPath cleanly."
            )
        } else {
            AutonomousActionOutcome(handled = true, replyText = msg)
        }
    }
}
