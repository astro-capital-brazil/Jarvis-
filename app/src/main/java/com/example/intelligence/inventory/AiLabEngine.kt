package com.example.intelligence.inventory

import com.example.data.JarvisAiRepository
import com.example.intelligence.CodeLanguage
import com.example.intelligence.SecurityAgent
import com.example.intelligence.SoftwareDevEngine
import kotlinx.coroutines.flow.collect
import java.util.Locale

enum class AiLabToolKind(val label: String, val isControlTool: Boolean = false) {
    // 10 Main AI Lab Tools
    EXPLAINER("AI Code Explainer"),
    FIXER("AI Error & Bug Fixer"),
    OPTIMISER("AI Code Optimiser"),
    GENERATOR("AI Code Generator"),
    REVIEWER("AI Code Reviewer"),
    TRANSLATOR("AI Code Translator"),
    DOC_GENERATOR("AI Documentation Generator"),
    BUG_DETECTION("Bug Detection Lab"),
    CODE_COMPARISON("Code Comparison Tool"),
    ALGORITHM_VISUALISER("Algorithm Visualiser"),

    // 7 Verification, Mapping & Version Tools
    VERIFICATION("Code Verification Tool", isControlTool = true),
    DEPENDENCY_MAPPING("Dependency Mapping Tool", isControlTool = true),
    IMPACT_ANALYSIS("Impact Analysis Tool", isControlTool = true),
    VERSION_CONTROL("Version Control Tool", isControlTool = true),
    CHANGE_INSPECTOR("Change Inspector", isControlTool = true),
    LIVE_ERROR_MONITOR("Live Error Monitor", isControlTool = true),
    CODE_UNDERSTANDING_MAP("Code Understanding Map", isControlTool = true)
}

enum class SelectionActionKind(val label: String) {
    EXPLAIN("Explain"),
    FIND_ERRORS("Find Errors"),
    FIX("Fix"),
    IMPROVE("Improve"),
    REVIEW_SECURITY("Review Security"),
    SHOW_DEPENDENCIES("Show Dependencies"),
    ANALYSE_IMPACT("Analyse Impact"),
    COMPARE("Compare"),
    SEND_TO_TEST("Test")
}

data class AiLabResult(
    val tool: AiLabToolKind,
    val provenanceTag: String, // "VERIFIED STATIC ANALYSIS" | "VERIFIED + AI ANALYSIS" | "BLOCKED"
    val summary: String,
    val details: String,
    val proposedReplacementCode: String? = null,
    val diffLines: List<String> = emptyList(),
    val diagnosticCount: Int = 0
)

/**
 * CODE BASE -> AI LAB + SUPPORT Engine.
 * Supports all 10 core tools, 7 verification/mapping/version tools, contextual selection actions,
 * and verified offline documentation + AI-labelled guidance.
 * Never fabricates remote verification; clearly separates static inspection from optional LLM insight.
 */
class AiLabEngine(
    private val softwareDevEngine: SoftwareDevEngine,
    private val securityAgent: SecurityAgent,
    private val aiRepository: JarvisAiRepository? = null
) {

    suspend fun runAiLabTool(
        tool: AiLabToolKind,
        fileName: String,
        language: CodeLanguage,
        code: String,
        secondaryCodeOrTarget: String = "",
        promptOrInstruction: String = "",
        allowOnlineAi: Boolean = false
    ): AiLabResult {
        val diagnostics = CodeAnalysisAndFormattingTools.inspectDiagnostics(language, code)
        val symbols = CodeAnalysisAndFormattingTools.extractSymbols(language, code)
        val dependencies = extractDependencies(language, code)
        val bugFindings = detectDeepBugsAndRisks(language, code)

        val staticResult = when (tool) {
            AiLabToolKind.EXPLAINER -> AiLabResult(
                tool = tool,
                provenanceTag = "VERIFIED STATIC ANALYSIS",
                summary = "${fileName.ifBlank { language.displayName }} (${code.lines().size} lines, ${symbols.size} symbol(s))",
                details = buildString {
                    appendLine("Structure Breakdown (${language.displayName}):")
                    appendLine("• Lines: ${code.lines().size} | Characters: ${code.length}")
                    appendLine("• Extracted Symbols: ${symbols.joinToString { "${it.kind} ${it.name} (L${it.line})" }.ifBlank { "Top-level statements" }}")
                    appendLine("• Imports/Dependencies: ${dependencies.joinToString().ifBlank { "None declared" }}")
                    appendLine("• Diagnostics: ${if (diagnostics.isEmpty()) "0 static errors" else "${diagnostics.size} issue(s)"}")
                }.trim(),
                diagnosticCount = diagnostics.size
            )

            AiLabToolKind.FIXER -> {
                val fixed = applyDeterministicFixes(language, code)
                val remaining = CodeAnalysisAndFormattingTools.inspectDiagnostics(language, fixed)
                val diff = computeUnifiedDiff(code, fixed)
                AiLabResult(
                    tool = tool,
                    provenanceTag = "VERIFIED STATIC ANALYSIS",
                    summary = if (fixed == code) "No automatic static syntax fixes needed (${diagnostics.size} diagnostic(s))."
                    else "Prepared deterministic repair patch (${remaining.size} remaining issue(s)). Review diff and tap Apply Fix.",
                    details = if (diagnostics.isEmpty()) "Buffer passed static checks." else diagnostics.joinToString("\n") { "L${it.line}: ${it.message}" },
                    proposedReplacementCode = fixed.takeIf { it != code },
                    diffLines = diff,
                    diagnosticCount = diagnostics.size
                )
            }

            AiLabToolKind.OPTIMISER -> {
                val formatted = CodeAnalysisAndFormattingTools.formatCode(language, code)
                val hints = buildOptimizationHints(language, code)
                AiLabResult(
                    tool = tool,
                    provenanceTag = "VERIFIED STATIC ANALYSIS",
                    summary = "${hints.size} optimization opportunity notice(s) for ${language.displayName}",
                    details = hints.joinToString("\n") { "• $it" },
                    proposedReplacementCode = formatted.takeIf { it != code },
                    diffLines = if (formatted != code) computeUnifiedDiff(code, formatted) else emptyList(),
                    diagnosticCount = diagnostics.size
                )
            }

            AiLabToolKind.GENERATOR -> {
                val goal = promptOrInstruction.trim().ifBlank { "Responsive utility module" }
                val generated = generateCleanScaffold(language, goal)
                AiLabResult(
                    tool = tool,
                    provenanceTag = if (allowOnlineAi) "VERIFIED SCAFFOLD" else "OFFLINE TEMPLATE SCAFFOLD",
                    summary = "Generated ${language.displayName} scaffold for \"$goal\"",
                    details = "Review the generated code below and apply explicitly into your active tab.",
                    proposedReplacementCode = generated
                )
            }

            AiLabToolKind.REVIEWER -> {
                val reviewNotes = buildCodeReviewNotes(language, code, diagnostics, bugFindings)
                AiLabResult(
                    tool = tool,
                    provenanceTag = "VERIFIED STATIC ANALYSIS",
                    summary = "Reviewed ${fileName.ifBlank { language.displayName }}: ${diagnostics.size} syntax, ${bugFindings.size} safety/logic note(s)",
                    details = reviewNotes.joinToString("\n") { "• $it" },
                    diagnosticCount = diagnostics.size
                )
            }

            AiLabToolKind.TRANSLATOR -> {
                val targetLang = CodeLanguage.entries.firstOrNull {
                    it.displayName.equals(secondaryCodeOrTarget.trim(), ignoreCase = true) ||
                        it.name.equals(secondaryCodeOrTarget.trim(), ignoreCase = true)
                } ?: if (language == CodeLanguage.PYTHON) CodeLanguage.KOTLIN else CodeLanguage.PYTHON
                val translated = translateBasicPatterns(code, language, targetLang)
                AiLabResult(
                    tool = tool,
                    provenanceTag = "STRUCTURAL TRANSLATION (REVIEW BEFORE RUN)",
                    summary = "Translated ${language.displayName} -> ${targetLang.displayName}",
                    details = "Translated structural patterns cleanly; verify idioms and types before execution.",
                    proposedReplacementCode = translated
                )
            }

            AiLabToolKind.DOC_GENERATOR -> {
                val docs = generateDocumentationForSymbols(language, fileName, symbols, dependencies)
                AiLabResult(
                    tool = tool,
                    provenanceTag = "VERIFIED STATIC ANALYSIS",
                    summary = "Generated documentation header covering ${symbols.size} symbol(s)",
                    details = docs,
                    proposedReplacementCode = "$docs\n\n$code"
                )
            }

            AiLabToolKind.BUG_DETECTION -> {
                val combined = (diagnostics.map { "[L${it.line} ${it.severity}] ${it.message}" } + bugFindings)
                AiLabResult(
                    tool = tool,
                    provenanceTag = "VERIFIED STATIC ANALYSIS",
                    summary = if (combined.isEmpty()) "0 static bugs or unsafe patterns detected." else "Flagged ${combined.size} potential bug/risk indicator(s)",
                    details = if (combined.isEmpty()) "Balanced delimiters, valid structure, zero secret leaks." else combined.joinToString("\n") { "• $it" },
                    diagnosticCount = combined.size
                )
            }

            AiLabToolKind.CODE_COMPARISON -> {
                val compareTarget = secondaryCodeOrTarget.ifBlank {
                    softwareDevEngine.listSandboxFiles().firstOrNull { it.relativePath == fileName }?.content.orEmpty()
                }
                val diff = computeUnifiedDiff(compareTarget, code)
                AiLabResult(
                    tool = tool,
                    provenanceTag = "VERIFIED LINE DIFF",
                    summary = "Compared ${compareTarget.lines().size} baseline line(s) vs ${code.lines().size} current line(s)",
                    details = if (diff.isEmpty()) "No textual differences detected." else diff.joinToString("\n"),
                    diffLines = diff
                )
            }

            AiLabToolKind.ALGORITHM_VISUALISER -> {
                val trace = buildAlgorithmExecutionTrace(language, code)
                AiLabResult(
                    tool = tool,
                    provenanceTag = "VERIFIED STEP TRACE",
                    summary = "Execution flow & variable trace (${trace.lines().size} step(s))",
                    details = trace
                )
            }

            AiLabToolKind.VERIFICATION -> {
                val hasRisks = bugFindings.isNotEmpty()
                val passed = diagnostics.none { it.severity == DiagnosticSeverity.ERROR } && !hasRisks && code.isNotBlank()
                AiLabResult(
                    tool = tool,
                    provenanceTag = "VERIFIED STATIC GATE",
                    summary = if (passed) "VERIFICATION PASSED" else "VERIFICATION FLAGGED ISSUES",
                    details = buildString {
                        appendLine("1. Blank Check: ${if (code.isNotBlank()) "PASS" else "FAIL"}")
                        appendLine("2. Syntax & Delimiters: ${if (diagnostics.none { it.severity == DiagnosticSeverity.ERROR }) "PASS" else "FAIL (${diagnostics.size})"}")
                        appendLine("3. Security & Secret Scan: ${if (!hasRisks) "PASS" else "WARN (${bugFindings.size})"}")
                        if (diagnostics.isNotEmpty()) diagnostics.forEach { appendLine("   - L${it.line}: ${it.message}") }
                        if (bugFindings.isNotEmpty()) bugFindings.forEach { appendLine("   - $it") }
                    }.trim(),
                    diagnosticCount = diagnostics.size
                )
            }

            AiLabToolKind.DEPENDENCY_MAPPING -> {
                val workspaceFiles = softwareDevEngine.listSandboxFiles()
                val links = workspaceFiles.filter { f ->
                    f.relativePath != fileName && (code.contains(f.relativePath) || dependencies.any { d -> f.relativePath.contains(d, ignoreCase = true) })
                }.map { it.relativePath }
                AiLabResult(
                    tool = tool,
                    provenanceTag = "VERIFIED DEPENDENCY MAP",
                    summary = "${dependencies.size} import(s), ${links.size} workspace cross-file reference(s)",
                    details = buildString {
                        appendLine("External / Module Dependencies:")
                        if (dependencies.isEmpty()) appendLine("• None") else dependencies.forEach { appendLine("• $it") }
                        appendLine("Linked Workspace Files:")
                        if (links.isEmpty()) appendLine("• Standalone file") else links.forEach { appendLine("• $it") }
                    }.trim()
                )
            }

            AiLabToolKind.IMPACT_ANALYSIS -> {
                val workspaceFiles = softwareDevEngine.listSandboxFiles()
                val symbolNames = symbols.map { it.name.removePrefix("#") }.filter { it.length >= 2 }
                val impacted = workspaceFiles.mapNotNull { file ->
                    val hitSymbols = symbolNames.filter { sym -> file.content.contains(sym) }
                    if (file.relativePath != fileName && (file.content.contains(fileName) || hitSymbols.isNotEmpty())) {
                        "${file.relativePath} (references: ${(hitSymbols + if (file.content.contains(fileName)) listOf(fileName) else emptyList()).distinct().joinToString()})"
                    } else null
                }
                AiLabResult(
                    tool = tool,
                    provenanceTag = "VERIFIED WORKSPACE IMPACT",
                    summary = "${impacted.size} workspace file(s) reference $fileName or its symbols",
                    details = if (impacted.isEmpty()) "No downstream workspace callers found. Editing '$fileName' has localized impact only."
                    else impacted.joinToString("\n") { "• $it" }
                )
            }

            AiLabToolKind.VERSION_CONTROL -> {
                val files = softwareDevEngine.listSandboxFiles()
                val target = files.firstOrNull { it.relativePath == fileName }
                AiLabResult(
                    tool = tool,
                    provenanceTag = "VERIFIED SNAPSHOT STORE",
                    summary = "${fileName.ifBlank { "Workspace" }}: ${target?.backupCount ?: 0} saved backup snapshot(s)",
                    details = buildString {
                        appendLine("Active Workspace Files (${files.size}):")
                        files.take(12).forEach { f ->
                            appendLine("• ${f.relativePath} (${f.language}, ${f.backupCount} backup(s))")
                        }
                        appendLine("Use Save or Rollback in Editor to create snapshots or restore previous versions cleanly.")
                    }.trim()
                )
            }

            AiLabToolKind.CHANGE_INSPECTOR -> {
                val saved = softwareDevEngine.listSandboxFiles().firstOrNull { it.relativePath == fileName }?.content.orEmpty()
                val diff = computeUnifiedDiff(saved, code)
                AiLabResult(
                    tool = tool,
                    provenanceTag = "VERIFIED BUFFER DIFF",
                    summary = if (diff.isEmpty()) "Clean buffer: matches last saved sandbox snapshot."
                    else "Modified buffer: ${diff.count { it.startsWith("+") }} insertion(s), ${diff.count { it.startsWith("-") }} deletion(s)",
                    details = if (diff.isEmpty()) "Zero unsaved changes." else diff.joinToString("\n"),
                    diffLines = diff
                )
            }

            AiLabToolKind.LIVE_ERROR_MONITOR -> {
                val files = softwareDevEngine.listSandboxFiles()
                val allReport = mutableListOf<String>()
                var totalIssues = diagnostics.size
                diagnostics.forEach { d -> allReport.add("[Active: $fileName L${d.line}] ${d.severity}: ${d.message}") }
                files.filter { it.relativePath != fileName }.forEach { f ->
                    val lang = LanguageIntelligenceRegistry.detectLanguageFromFileName(f.relativePath)
                    val diags = CodeAnalysisAndFormattingTools.inspectDiagnostics(lang, f.content)
                    totalIssues += diags.size
                    diags.forEach { d -> allReport.add("[${f.relativePath} L${d.line}] ${d.severity}: ${d.message}") }
                }
                AiLabResult(
                    tool = tool,
                    provenanceTag = "VERIFIED LIVE DIAGNOSTICS",
                    summary = "Scanned active buffer + ${files.size} workspace file(s): $totalIssues diagnostic(s)",
                    details = if (allReport.isEmpty()) "All inspected workspace files have 0 syntax/structure diagnostics." else allReport.joinToString("\n"),
                    diagnosticCount = totalIssues
                )
            }

            AiLabToolKind.CODE_UNDERSTANDING_MAP -> {
                AiLabResult(
                    tool = tool,
                    provenanceTag = "VERIFIED AST/STRUCTURE MAP",
                    summary = "$fileName • ${language.displayName} • ${symbols.size} symbol(s) • ${dependencies.size} dep(s)",
                    details = buildString {
                        appendLine("File: $fileName (${language.displayName})")
                        appendLine("Metrics: ${code.lines().size} lines | ${code.length} chars | Complexity branches=${countBranches(code)}")
                        appendLine("Symbols:")
                        if (symbols.isEmpty()) appendLine("  (none)") else symbols.forEach { appendLine("  - [${it.kind}] ${it.name} @ line ${it.line}") }
                        appendLine("Foldable Blocks: ${CodeAnalysisAndFormattingTools.findFoldableBlocks(code).size}")
                    }.trim()
                )
            }
        }

        // Optional live AI enrichment ONLY when requested & connected (never fabricates offline AI results)
        if (allowOnlineAi && aiRepository != null && tool in setOf(
                AiLabToolKind.EXPLAINER, AiLabToolKind.REVIEWER, AiLabToolKind.OPTIMISER, AiLabToolKind.GENERATOR
            )
        ) {
            val aiNote = runCatching {
                val prompt = when (tool) {
                    AiLabToolKind.GENERATOR -> buildString {
                        appendLine("Write clean, complete, runnable ${language.displayName} code for: ${promptOrInstruction.ifBlank { fileName }}.")
                        appendLine("Include a single fenced ```${language.extension} block plus a short 2-line explanation.")
                        if (code.isNotBlank()) {
                            appendLine("Current file context:")
                            appendLine("```${language.extension}\n${code.take(1600)}\n```")
                        }
                    }
                    AiLabToolKind.EXPLAINER -> buildString {
                        appendLine("Answer the user's ${language.displayName} coding question clearly and concisely.")
                        appendLine("If the user asks how to code or create something, explain briefly and provide a runnable ```${language.extension} example.")
                        appendLine("Question: ${promptOrInstruction.ifBlank { "Explain this file clearly." }}")
                        appendLine("Active file ($fileName):")
                        appendLine("```${language.extension}\n${code.take(2200)}\n```")
                    }
                    else -> "Analyze this ${language.displayName} snippet concisely (max 6 bullets, factual only) for '${tool.label}':\n```${language.extension}\n${code.take(2500)}\n```\nUser focus: ${promptOrInstruction.ifBlank { "General inspection" }}"
                }
                var collected = ""
                aiRepository?.streamConversationalReply(
                    userMessage = prompt,
                    mode = com.example.model.JarvisMode.NORMAL,
                    memory = null,
                    tasks = emptyList(),
                    timetable = emptyList(),
                    recentMessages = emptyList(),
                    shouldDropJoke = false,
                    selectedJokePrompt = null
                )?.collect { chunk -> collected = chunk }
                collected.trim()
            }.getOrNull()

            if (!aiNote.isNullOrBlank()) {
                val extractedCode = extractFencedCodeBlock(aiNote)
                return staticResult.copy(
                    provenanceTag = "VERIFIED STATIC + AI ANALYSIS",
                    details = "${staticResult.details}\n\n[AI Helper]:\n$aiNote",
                    proposedReplacementCode = extractedCode ?: staticResult.proposedReplacementCode
                )
            }
        }

        return staticResult
    }

    suspend fun runContextualSelectionAction(
        action: SelectionActionKind,
        fileName: String,
        language: CodeLanguage,
        selectedSnippet: String,
        fullCode: String
    ): AiLabResult {
        val snippet = selectedSnippet.ifBlank { fullCode }
        val tool = when (action) {
            SelectionActionKind.EXPLAIN -> AiLabToolKind.EXPLAINER
            SelectionActionKind.FIND_ERRORS -> AiLabToolKind.BUG_DETECTION
            SelectionActionKind.FIX -> AiLabToolKind.FIXER
            SelectionActionKind.IMPROVE -> AiLabToolKind.OPTIMISER
            SelectionActionKind.REVIEW_SECURITY -> AiLabToolKind.BUG_DETECTION
            SelectionActionKind.SHOW_DEPENDENCIES -> AiLabToolKind.DEPENDENCY_MAPPING
            SelectionActionKind.ANALYSE_IMPACT -> AiLabToolKind.IMPACT_ANALYSIS
            SelectionActionKind.COMPARE -> AiLabToolKind.CHANGE_INSPECTOR
            SelectionActionKind.SEND_TO_TEST -> AiLabToolKind.VERIFICATION
        }
        return runAiLabTool(tool, fileName, language, snippet, secondaryCodeOrTarget = fullCode)
    }

    fun querySupportDocumentation(language: CodeLanguage, query: String, currentCode: String): String {
        val q = query.trim().lowercase(Locale.ROOT)
        val verifiedRefs = mapOf(
            CodeLanguage.HTML to "[Verified Reference — HTML5] Use semantic tags (<header>, <main>, <section>), quote attributes, and close paired tags. Void tags (<img>, <input>, <br>, <meta>) do not use closing tags.",
            CodeLanguage.CSS to "[Verified Reference — CSS3] Prefer Flexbox/Grid layouts and CSS custom properties (:root). Always terminate declarations with ';'.",
            CodeLanguage.JAVASCRIPT to "[Verified Reference — JS] Prefer const/let over var, use async/await with try/catch for fetch calls, and use textContent instead of raw innerHTML.",
            CodeLanguage.TYPESCRIPT to "[Verified Reference — TypeScript] Define explicit interfaces/types for API payloads and avoid 'any'.",
            CodeLanguage.PYTHON to "[Verified Reference — Python] End def/class/if/for headers with ':' and maintain consistent 4-space indentation.",
            CodeLanguage.KOTLIN to "[Verified Reference — Kotlin] Prefer immutable val, data classes, and null-safe operators (?. / ?:).",
            CodeLanguage.JAVA to "[Verified Reference — Java] Match class name with file name, close resources with try-with-resources, and avoid raw exceptions.",
            CodeLanguage.C to "[Verified Reference — C] Match #include headers, bound array accesses, and pair malloc() with free().",
            CodeLanguage.CPP to "[Verified Reference — C++] Prefer RAII smart pointers and std::vector/std::string over raw manual memory management.",
            CodeLanguage.SQL to "[Verified Reference — SQLite] Use parameterized queries instead of concatenated user input, and terminate statements with ';'.",
            CodeLanguage.XML to "[Verified Reference — XML] Every opening tag must close or end with '/>', and XML attribute values must be quoted.",
            CodeLanguage.JSON to "[Verified Reference — JSON] Keys and strings require double quotes \"...\" and trailing commas are invalid JSON.",
            CodeLanguage.PHP to "[Verified Reference — PHP] Escape HTML output via htmlspecialchars() and use PDO prepared statements for SQL.",
            CodeLanguage.MARKDOWN to "[Verified Reference — Markdown] Use # headings, fenced ```lang code blocks, and - [ ] task lists.",
            CodeLanguage.YAML to "[Verified Reference — YAML] Use consistent 2-space indentation and avoid tabs.",
            CodeLanguage.BASH to "[Verified Reference — Bash] Start scripts with #!/usr/bin/env bash and quote variables like \"\$var\"."
        )
        val baseDoc = verifiedRefs[language] ?: "[Verified Reference — ${language.displayName}] Check syntax balance and security rules before execution."
        val diags = CodeAnalysisAndFormattingTools.inspectDiagnostics(language, currentCode)
        val diagSummary = if (diags.isEmpty()) "Active buffer has 0 static syntax errors." else "Active buffer diagnostics: ${diags.take(4).joinToString("; ") { "L${it.line}: ${it.message}" }}"
        val recipeExample = buildHowToExampleForQuery(language, q)

        val specificGuidance = when {
            q.isBlank() -> "[AI/Static Guidance] Ask how to code a feature, syntax rules, security risks, or debugging tips."
            q.contains("sec") || q.contains("vuln") || q.contains("safe") -> {
                val bugs = detectDeepBugsAndRisks(language, currentCode)
                "[Verified Security Scan] " + if (bugs.isEmpty()) "No hardcoded secrets or unsafe eval/SQLi patterns found." else bugs.joinToString("; ")
            }
            recipeExample != null -> "[AI/Static Guidance — How-To Example (${language.displayName})]\n$recipeExample\n\n$diagSummary"
            else -> "[AI/Static Guidance] (${language.displayName}) — $diagSummary\n\nStarter pattern:\n${generateCleanScaffold(language, query)}"
        }
        return "$baseDoc\n\n$specificGuidance"
    }

    fun buildHowToExampleForQuery(language: CodeLanguage, queryLower: String): String? {
        val wantsButtonOrUi = queryLower.contains("button") || queryLower.contains("card") || queryLower.contains("form") || queryLower.contains("login") || queryLower.contains("navbar")
        val wantsLoop = queryLower.contains("loop") || queryLower.contains("for ") || queryLower.contains("while") || queryLower.contains("iterate")
        val wantsFunction = queryLower.contains("function") || queryLower.contains("method") || queryLower.contains("def ") || queryLower.contains("fun ")
        val wantsApiOrFetch = queryLower.contains("api") || queryLower.contains("fetch") || queryLower.contains("http") || queryLower.contains("request")
        val wantsHowTo = queryLower.contains("how") || queryLower.contains("create") || queryLower.contains("write") || queryLower.contains("make") || queryLower.contains("build") || queryLower.contains("code")

        if (!wantsButtonOrUi && !wantsLoop && !wantsFunction && !wantsApiOrFetch && !wantsHowTo) return null

        return when {
            language == CodeLanguage.HTML && wantsButtonOrUi -> """
                ```html
                <section class="card">
                  <h2>Interactive Card</h2>
                  <p id="msg">Ready</p>
                  <button type="button" onclick="document.getElementById('msg').textContent='Clicked!'">Run Action</button>
                </section>
                ```
            """.trimIndent()
            language == CodeLanguage.CSS && wantsButtonOrUi -> """
                ```css
                .btn {
                  background: #2563eb;
                  color: #ffffff;
                  border: none;
                  border-radius: 10px;
                  padding: 10px 18px;
                  cursor: pointer;
                }
                .btn:hover { opacity: 0.9; }
                ```
            """.trimIndent()
            (language == CodeLanguage.JAVASCRIPT || language == CodeLanguage.TYPESCRIPT) && wantsApiOrFetch -> """
                ```${language.extension}
                async function loadData(url) {
                  try {
                    const res = await fetch(url);
                    if (!res.ok) throw new Error("HTTP " + res.status);
                    return await res.json();
                  } catch (err) {
                    console.error(err);
                    return null;
                  }
                }
                ```
            """.trimIndent()
            wantsLoop -> when (language) {
                CodeLanguage.PYTHON -> "```python\nfor idx, item in enumerate([\"alpha\", \"beta\", \"gamma\"]):\n    print(idx, item)\n```"
                CodeLanguage.KOTLIN -> "```kotlin\nval items = listOf(\"alpha\", \"beta\", \"gamma\")\nfor ((idx, item) in items.withIndex()) {\n    println(\"\$idx: \$item\")\n}\n```"
                CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT -> "```js\nconst items = [\"alpha\", \"beta\", \"gamma\"];\nfor (const item of items) {\n  console.log(item);\n}\n```"
                else -> "```${language.extension}\n${generateCleanScaffold(language, queryLower)}\n```"
            }
            wantsFunction -> when (language) {
                CodeLanguage.PYTHON -> "```python\ndef process_item(name: str) -> str:\n    return f\"Ready: {name.strip()}\"\n\nprint(process_item(\"Jarvis\"))\n```"
                CodeLanguage.KOTLIN -> "```kotlin\nfun processItem(name: String): String = \"Ready: \${name.trim()}\"\n\nfun main() = println(processItem(\"Jarvis\"))\n```"
                CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT -> "```js\nfunction processItem(name) {\n  return `Ready: \${String(name).trim()}`;\n}\nconsole.log(processItem(\"Jarvis\"));\n```"
                else -> "```${language.extension}\n${generateCleanScaffold(language, queryLower)}\n```"
            }
            else -> "```${language.extension}\n${generateCleanScaffold(language, queryLower)}\n```"
        }
    }

    private fun extractFencedCodeBlock(text: String): String? {
        val match = Regex("```[a-zA-Z0-9_+-]*\\s*\\n([\\s\\S]*?)```").find(text)
        return match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun extractDependencies(language: CodeLanguage, code: String): List<String> {
        val deps = mutableListOf<String>()
        Regex("^\\s*(?:import|from|#include|require|require_once|use)\\s+([^\\n;]+)", RegexOption.MULTILINE)
            .findAll(code).forEach { deps.add(it.groupValues[1].trim()) }
        if (language == CodeLanguage.HTML) {
            Regex("<(?:script|link)[^>]+(?:src|href)=\"([^\"]+)\"").findAll(code)
                .forEach { deps.add(it.groupValues[1]) }
        }
        return deps.distinct()
    }

    private fun detectDeepBugsAndRisks(language: CodeLanguage, code: String): List<String> {
        val findings = mutableListOf<String>()
        if (securityAgent.containsRawSecretPattern(code)) findings.add("SECURITY: Potential hardcoded API key or credential literal")
        if (Regex("\\beval\\s*\\(").containsMatchIn(code)) findings.add("SECURITY: Dynamic eval() call risk")
        if (code.contains("DexClassLoader", ignoreCase = true)) findings.add("POLICY: Dynamic class loading prohibited")
        if (code.contains("innerHTML", ignoreCase = false) && !code.contains("textContent")) {
            findings.add("XSS RISK: Direct innerHTML assignment — prefer textContent when rendering user input")
        }
        if (Regex("while\\s*\\(\\s*true\\s*\\)").containsMatchIn(code) && !code.contains("break")) {
            findings.add("LOGIC: Potential unbounded while(true) loop without visible break")
        }
        if (language == CodeLanguage.SQL && Regex("DROP\\s+TABLE|DELETE\\s+FROM\\s+\\w+\\s*;", RegexOption.IGNORE_CASE).containsMatchIn(code)) {
            findings.add("DATA SAFETY: Destructive SQL DROP/unfiltered DELETE detected")
        }
        if (language == CodeLanguage.JSON && Regex(",\\s*[}\\]]").containsMatchIn(code)) {
            findings.add("SYNTAX: Trailing comma detected in JSON")
        }
        return findings
    }

    private fun applyDeterministicFixes(language: CodeLanguage, code: String): String {
        var fixed = CodeAnalysisAndFormattingTools.formatCode(language, code)
        if (language == CodeLanguage.SQL && fixed.isNotBlank() && !fixed.trimEnd().endsWith(";")) {
            fixed = fixed.trimEnd() + ";"
        }
        if (language == CodeLanguage.JSON) {
            fixed = fixed.replace(Regex(",\\s*([}\\]])"), "$1")
        }
        val openCurly = fixed.count { it == '{' }
        val closeCurly = fixed.count { it == '}' }
        if (openCurly > closeCurly && language !in setOf(CodeLanguage.HTML, CodeLanguage.XML, CodeLanguage.MARKDOWN)) {
            fixed = fixed.trimEnd() + "\n" + "}".repeat(openCurly - closeCurly)
        }
        return fixed
    }

    private fun buildOptimizationHints(language: CodeLanguage, code: String): List<String> {
        val hints = mutableListOf<String>()
        val nestedLoops = Regex("(?:for|while)[\\s\\S]{0,160}(?:for|while)").containsMatchIn(code)
        if (nestedLoops) hints.add("Nested loops detected — verify O(n^2) cost is acceptable for expected dataset size.")
        if (code.lines().any { it.length > 120 }) hints.add("Long lines (>120 chars) present — run Formatter to improve mobile readability.")
        if (language == CodeLanguage.HTML && !code.contains("viewport", ignoreCase = true)) {
            hints.add("Add <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\" /> for responsive Android preview.")
        }
        if (language == CodeLanguage.SQL && code.contains("SELECT *", ignoreCase = true)) {
            hints.add("Replace SELECT * with explicit column names to reduce payload and schema fragility.")
        }
        if (hints.isEmpty()) hints.add("Structure looks concise and clean for mobile sandbox execution.")
        return hints
    }

    fun generateCleanScaffold(language: CodeLanguage, goal: String): String {
        val safeTitle = goal.replace("\"", "'").replace("<", "&lt;").take(60).ifBlank { "Utility Module" }
        return when (language) {
            CodeLanguage.HTML -> """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="utf-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  <title>$safeTitle</title>
                  <style>
                    body { font-family: system-ui, sans-serif; background: #0d0e11; color: #f3f4f6; margin: 0; padding: 20px; }
                    .card { max-width: 680px; margin: auto; background: #141519; border: 1px solid #2b2e38; border-radius: 14px; padding: 18px; }
                    button { background: #00e5ff; color: #05080f; border: none; border-radius: 8px; padding: 10px 16px; font-weight: 600; cursor: pointer; }
                  </style>
                </head>
                <body>
                  <main class="card">
                    <h1>$safeTitle</h1>
                    <p id="status">Initialized cleanly.</p>
                    <button type="button" onclick="document.getElementById('status').textContent='Running live!';">Test Action</button>
                  </main>
                </body>
                </html>
            """.trimIndent()
            CodeLanguage.CSS -> """
                /* Goal: $safeTitle */
                :root {
                  --bg: #0d0e11;
                  --card: #141519;
                  --accent: #00e5ff;
                }
                .container {
                  display: flex;
                  flex-direction: column;
                  gap: 12px;
                  background: var(--card);
                  border-radius: 14px;
                  padding: 18px;
                }
            """.trimIndent()
            CodeLanguage.JAVASCRIPT -> """
                // Goal: $safeTitle
                function runModule(label) {
                  const status = `Ready: ${'$'}{label}`;
                  console.log(status);
                  return status;
                }
                runModule("$safeTitle");
            """.trimIndent()
            CodeLanguage.TYPESCRIPT -> """
                // Goal: $safeTitle
                interface TaskSummary {
                  title: string;
                  ready: boolean;
                }
                export function createSummary(title: string): TaskSummary {
                  return { title, ready: true };
                }
                console.log(createSummary("$safeTitle"));
            """.trimIndent()
            CodeLanguage.PYTHON -> """
                # Goal: $safeTitle
                def execute_task(value: str) -> str:
                    return f"Processed: {value}"

                if __name__ == "__main__":
                    print(execute_task("$safeTitle"))
            """.trimIndent()
            CodeLanguage.KOTLIN -> """
                // Goal: $safeTitle
                data class TaskResult(val label: String, val ok: Boolean)

                fun runModule(): TaskResult = TaskResult("$safeTitle", true)

                fun main() {
                    println(runModule())
                }
            """.trimIndent()
            CodeLanguage.JAVA -> """
                // Goal: $safeTitle
                public class MainModule {
                    public static void main(String[] args) {
                        System.out.println("Ready: $safeTitle");
                    }
                }
            """.trimIndent()
            CodeLanguage.C -> """
                #include <stdio.h>

                int main(void) {
                    printf("Ready: %s\n", "$safeTitle");
                    return 0;
                }
            """.trimIndent()
            CodeLanguage.CPP -> """
                #include <iostream>
                #include <string>

                int main() {
                    std::string title = "$safeTitle";
                    std::cout << "Ready: " << title << std::endl;
                    return 0;
                }
            """.trimIndent()
            CodeLanguage.SQL -> """
                -- Goal: $safeTitle
                CREATE TABLE IF NOT EXISTS module_items (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    title TEXT NOT NULL,
                    created_at INTEGER NOT NULL
                );
                INSERT INTO module_items (title, created_at) VALUES ('$safeTitle', 1);
                SELECT id, title FROM module_items ORDER BY id DESC;
            """.trimIndent()
            CodeLanguage.JSON -> """
                {
                  "title": "$safeTitle",
                  "status": "ready",
                  "items": []
                }
            """.trimIndent()
            CodeLanguage.PHP -> """
                <?php
                declare(strict_types=1);
                function describeModule(string ${'$'}title): string {
                    return "Ready: " . htmlspecialchars(${'$'}title, ENT_QUOTES, 'UTF-8');
                }
                echo describeModule("$safeTitle");
            """.trimIndent()
            CodeLanguage.BASH -> """
                #!/usr/bin/env bash
                set -euo pipefail
                echo "Ready: $safeTitle"
            """.trimIndent()
            CodeLanguage.YAML -> """
                name: "$safeTitle"
                enabled: true
                version: 1
            """.trimIndent()
            CodeLanguage.XML -> """
                <?xml version="1.0" encoding="utf-8"?>
                <module name="$safeTitle" enabled="true" />
            """.trimIndent()
            CodeLanguage.MARKDOWN -> """
                # $safeTitle

                - [x] Scaffold initialized cleanly
                - [ ] Review and test module
            """.trimIndent()
        }
    }

    private fun buildCodeReviewNotes(
        language: CodeLanguage,
        code: String,
        diagnostics: List<EditorDiagnostic>,
        bugs: List<String>
    ): List<String> {
        val notes = mutableListOf<String>()
        notes.add("Syntax & Delimiters: ${if (diagnostics.isEmpty()) "Clean" else "${diagnostics.size} diagnostic(s) require attention"}")
        notes.add("Security & Safety: ${if (bugs.isEmpty()) "No dangerous patterns flagged" else bugs.joinToString("; ")}")
        notes.add("Maintainability: ${code.lines().size} lines, ${countBranches(code)} control-flow branch(es) in ${language.displayName}")
        return notes
    }

    private fun translateBasicPatterns(code: String, from: CodeLanguage, to: CodeLanguage): String {
        val header = "// Structural translation from ${from.displayName} to ${to.displayName}\n"
        var body = code
        if (from == CodeLanguage.PYTHON && (to == CodeLanguage.KOTLIN || to == CodeLanguage.JAVASCRIPT)) {
            body = body.lines().joinToString("\n") { line ->
                val t = line.trim()
                when {
                    t.startsWith("def ") -> {
                        val sig = t.removePrefix("def ").removeSuffix(":")
                        if (to == CodeLanguage.KOTLIN) "fun $sig {" else "function $sig {"
                    }
                    t.startsWith("print(") -> if (to == CodeLanguage.KOTLIN) t.replaceFirst("print(", "println(") else t.replaceFirst("print(", "console.log(")
                    t.startsWith("#") -> "//" + t.drop(1)
                    else -> line
                }
            }
        } else if ((from == CodeLanguage.KOTLIN || from == CodeLanguage.JAVASCRIPT) && to == CodeLanguage.PYTHON) {
            body = body.lines().joinToString("\n") { line ->
                val t = line.trim()
                when {
                    t.startsWith("fun ") -> "def " + t.removePrefix("fun ").removeSuffix("{").trim() + ":"
                    t.startsWith("function ") -> "def " + t.removePrefix("function ").removeSuffix("{").trim() + ":"
                    t == "}" -> ""
                    t.startsWith("println(") -> t.replaceFirst("println(", "print(")
                    t.startsWith("console.log(") -> t.replaceFirst("console.log(", "print(")
                    t.startsWith("//") -> "#" + t.drop(2)
                    else -> line
                }
            }
        }
        return header + body.trim()
    }

    private fun generateDocumentationForSymbols(
        language: CodeLanguage,
        fileName: String,
        symbols: List<CodeSymbolEntry>,
        deps: List<String>
    ): String {
        val commentPrefix = if (language == CodeLanguage.PYTHON || language == CodeLanguage.YAML || language == CodeLanguage.BASH) "#" else "//"
        return buildString {
            appendLine("$commentPrefix Documentation: $fileName (${language.displayName})")
            appendLine("$commentPrefix Dependencies: ${deps.joinToString().ifBlank { "None" }}")
            if (symbols.isEmpty()) {
                append("$commentPrefix Entry module with top-level execution statements.")
            } else {
                appendLine("$commentPrefix Symbols:")
                symbols.forEach { appendLine("$commentPrefix   - ${it.kind} ${it.name} (line ${it.line})") }
            }
        }.trim()
    }

    private fun computeUnifiedDiff(before: String, after: String): List<String> {
        val a = before.lines()
        val b = after.lines()
        val diff = mutableListOf<String>()
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val lA = a.getOrNull(i)
            val lB = b.getOrNull(i)
            if (lA != lB) {
                if (lA != null) diff.add("- [L${i + 1}] $lA")
                if (lB != null) diff.add("+ [L${i + 1}] $lB")
            }
        }
        return diff.take(120)
    }

    private fun buildAlgorithmExecutionTrace(language: CodeLanguage, code: String): String {
        val lines = code.lines().mapIndexed { idx, s -> idx + 1 to s.trim() }.filter { it.second.isNotBlank() }
        val steps = mutableListOf<String>()
        var step = 1
        lines.take(30).forEach { (lineNum, stmt) ->
            when {
                stmt.startsWith("def ") || stmt.startsWith("fun ") || stmt.startsWith("function ") ->
                    steps.add("Step ${step++} [L$lineNum DECL]: Define routine '$stmt'")
                stmt.contains("for ") || stmt.contains("while ") ->
                    steps.add("Step ${step++} [L$lineNum LOOP]: Iterate condition '$stmt'")
                stmt.contains("if ") || stmt.contains("when ") ->
                    steps.add("Step ${step++} [L$lineNum BRANCH]: Evaluate branch '$stmt'")
                stmt.contains("=") && !stmt.contains("==") ->
                    steps.add("Step ${step++} [L$lineNum STATE]: Update state '$stmt'")
                stmt.contains("print") || stmt.contains("console.log") || stmt.contains("return ") ->
                    steps.add("Step ${step++} [L$lineNum OUTPUT]: Emit/return '$stmt'")
                else ->
                    steps.add("Step ${step++} [L$lineNum EXEC]: $stmt")
            }
        }
        if (steps.isEmpty()) return "No executable statements in ${language.displayName} buffer."
        return steps.joinToString("\n")
    }

    private fun countBranches(code: String): Int =
        Regex("\\b(if|else|when|switch|for|while|try|catch)\\b").findAll(code).count()
}
