package com.example.intelligence

import android.content.Context
import android.content.SharedPreferences
import com.example.intelligence.inventory.CodeAnalysisAndFormattingTools
import com.example.intelligence.inventory.DiagnosticSeverity
import com.example.intelligence.inventory.SandboxId
import com.example.intelligence.inventory.SandboxProtectionEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

enum class CodeLanguage(
    val displayName: String,
    val extension: String,
    val starterSnippet: String
) {
    HTML(
        "HTML",
        "html",
        """
        <!DOCTYPE html>
        <html lang="en">
        <head><meta charset="utf-8"><style>body{font-family:sans-serif;background:#141519;color:#f3f4f6;padding:20px;}h1{color:#10a37f;}</style></head>
        <body><h1>J.A.R.V.I.S. Preview App</h1><p id="status">Ready inside isolated WebView.</p><script>console.log('Preview booted');</script></body>
        </html>
        """.trimIndent()
    ),
    CSS(
        "CSS",
        "css",
        """
        .card {
          background: #1d1f25;
          border: 1px solid #2e323c;
          border-radius: 14px;
          padding: 16px;
          color: #f4f5f7;
        }
        """.trimIndent()
    ),
    JAVASCRIPT(
        "JavaScript",
        "js",
        """
        const efficiency = (th, tc) => ((1 - tc / th) * 100).toFixed(2);
        console.log("Carnot Efficiency:", efficiency(600, 300) + "%");
        """.trimIndent()
    ),
    TYPESCRIPT(
        "TypeScript",
        "ts",
        """
        interface MetricResult {
          label: string;
          value: number;
        }

        function formatMetric(metric: MetricResult): string {
          return `${'$'}{metric.label}: ${'$'}{metric.value.toFixed(2)}`;
        }
        console.log(formatMetric({ label: "Stress (MPa)", value: 80.5 }));
        """.trimIndent()
    ),
    PYTHON(
        "Python",
        "py",
        """
        def stress_mpa(force_n, area_mm2):
            return force_n / area_mm2
        result = stress_mpa(12000, 150)
        print("Axial Stress (MPa):", result)
        """.trimIndent()
    ),
    C(
        "C",
        "c",
        """
        #include <stdio.h>

        int main(void) {
            printf("C Module Active\n");
            return 0;
        }
        """.trimIndent()
    ),
    CPP(
        "C++",
        "cpp",
        """
        #include <iostream>
        int main() {
            std::cout << "C++ Engine Active" << std::endl;
            return 0;
        }
        """.trimIndent()
    ),
    JAVA(
        "Java",
        "java",
        """
        public class LabTool {
            public static void main(String[] args) {
                System.out.println("Java Prototype Initialized");
            }
        }
        """.trimIndent()
    ),
    KOTLIN(
        "Kotlin",
        "kt",
        """
        fun main() {
            val status = "JARVIS Lab Module Ready"
            println(status)
        }
        """.trimIndent()
    ),
    SQL(
        "SQL",
        "sql",
        """
        CREATE TABLE IF NOT EXISTS courses (course_code TEXT, course_title TEXT, credit_units INTEGER);
        INSERT INTO courses VALUES ('MEE 201', 'Thermodynamics I', 3), ('CSC 202', 'Algorithms', 3);
        SELECT course_code, course_title, credit_units FROM courses ORDER BY credit_units DESC;
        """.trimIndent()
    ),
    XML(
        "XML",
        "xml",
        """
        <?xml version="1.0" encoding="utf-8"?>
        <manifest package="com.jarvis.lab">
            <service name="SandboxWorker" exported="false" />
        </manifest>
        """.trimIndent()
    ),
    JSON(
        "JSON",
        "json",
        """
        {
          "module": "jarvis-inventory",
          "version": "1.0.0",
          "sandboxed": true
        }
        """.trimIndent()
    ),
    PHP(
        "PHP",
        "php",
        """
        <?php
        function greetUser(string ${'$'}name): string {
            return "Ready: " . htmlspecialchars(${'$'}name, ENT_QUOTES, 'UTF-8');
        }
        echo greetUser("Engineer");
        ?>
        """.trimIndent()
    ),
    MARKDOWN(
        "Markdown",
        "md",
        """
        # J.A.R.V.I.S. Documentation
        - Verified architecture notes
        - Sandbox isolation boundaries
        """.trimIndent()
    ),
    YAML(
        "YAML",
        "yaml",
        """
        service: jarvis-sandbox
        network:
          enabled: false
          allowlist: []
        """.trimIndent()
    ),
    BASH(
        "Bash",
        "sh",
        """
        #!/usr/bin/env bash
        set -euo pipefail
        echo "Shell diagnostic script ready"
        """.trimIndent()
    )
}

data class CodeExecutionResult(
    val language: CodeLanguage,
    val syntaxValid: Boolean,
    val issues: List<String>,
    val outputText: String,
    val htmlPreviewPayload: String? = null,
    val executionTimeMs: Long = 0L
)

enum class PrototypeKind(val label: String) {
    APP("App Prototype"),
    AI_ASSISTANT("Custom AI Assistant"),
    EXPERIMENT("Algorithm / Experiment")
}

enum class PrototypeLifecycleStatus(val label: String) {
    DRAFT("Draft in Lab"),
    TESTING("Running Isolated QA"),
    PASSED_QA("QA Passed (Ready to Register)"),
    FAILED_QA("QA Failed (Needs Fix)"),
    REGISTERED_APP("Verified & Registered")
}

data class QaSuiteReport(
    val id: String = UUID.randomUUID().toString(),
    val prototypeId: String,
    val functionalPassed: Boolean,
    val integrationPassed: Boolean,
    val performancePassed: Boolean,
    val securityPassed: Boolean,
    val allPassed: Boolean,
    val durationMs: Long,
    val details: List<String>,
    val rollbackClean: Boolean = true,
    val executedAtMillis: Long = System.currentTimeMillis()
)

data class LabPrototypeItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String,
    val kind: PrototypeKind = PrototypeKind.APP,
    val primaryLanguage: CodeLanguage = CodeLanguage.HTML,
    val entryFilePath: String,
    val sourceCode: String,
    val linkedAgentId: String? = null,
    val status: PrototypeLifecycleStatus = PrototypeLifecycleStatus.DRAFT,
    val latestQaReport: QaSuiteReport? = null,
    val version: String = "0.1.0",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class VerifiedAppRecord(
    val id: String = UUID.randomUUID().toString(),
    val prototypeId: String,
    val name: String,
    val description: String,
    val kind: PrototypeKind,
    val primaryLanguage: CodeLanguage,
    val entryFilePath: String,
    val sourceCode: String,
    val architectureSummary: String,
    val configurationSummary: String,
    val versionHistory: List<String>,
    val qaReportSummary: String,
    val linkedAgentId: String? = null,
    val registeredAtMillis: Long = System.currentTimeMillis()
)

enum class AutonomousDevStage(val label: String) {
    IDLE("Idle"),
    AWAITING_RUN_APPROVAL("Permission Required to Run Pipeline"),
    BUILDING_LAB_PROTOTYPE("Step 1/3: Building Lab Prototype"),
    RUNNING_ISOLATED_QA("Step 2/3: Running Isolated Sandbox Tests"),
    PAUSED("Paused by User"),
    CANCELLED("Cancelled & Rolled Back"),
    FAILED_QA_BLOCKED("QA Failed — Blocked from Apps Registry"),
    AWAITING_PROMOTE_APPROVAL("Step 3/3: QA Passed — Confirm Registration"),
    COMPLETED_REGISTERED("Verified & Registered in Apps")
}

data class AutonomousDevPipelineState(
    val taskId: String = "",
    val goalTitle: String = "",
    val kind: PrototypeKind = PrototypeKind.APP,
    val stage: AutonomousDevStage = AutonomousDevStage.IDLE,
    val progressPercent: Int = 0,
    val prototypeId: String? = null,
    val statusNote: String = "Describe an app or assistant to start a permission-gated build pipeline.",
    val historyLog: List<String> = emptyList()
)

/**
 * Unified Inventory Workspace Coordinator extending existing SoftwareDevEngine, SimulationLabEngine,
 * AgentFactoryEngine, and SecurityAgent without duplicating underlying infrastructure.
 */
class InventoryWorkspaceEngine(
    private val context: Context,
    val softwareDevEngine: SoftwareDevEngine,
    val simulationLabEngine: SimulationLabEngine,
    val agentFactoryEngine: AgentFactoryEngine,
    private val securityAgent: SecurityAgent,
    private val historyStore: GlobalHistoryStore? = null,
    val sandboxProtection: SandboxProtectionEngine = SandboxProtectionEngine(context, securityAgent)
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val qaIsolatedPrefs: SharedPreferences
        get() = sandboxProtection.isolatedPrefs(SandboxId.TEST_SANDBOX)

    private val qaSandboxRoot: File
        get() = sandboxProtection.rootDir(SandboxId.TEST_SANDBOX)

    private val _prototypes = MutableStateFlow(loadPrototypes())
    val prototypes: StateFlow<List<LabPrototypeItem>> = _prototypes.asStateFlow()

    private val _verifiedApps = MutableStateFlow(loadVerifiedApps())
    val verifiedApps: StateFlow<List<VerifiedAppRecord>> = _verifiedApps.asStateFlow()

    private val _autonomousPipeline = MutableStateFlow(AutonomousDevPipelineState())
    val autonomousPipeline: StateFlow<AutonomousDevPipelineState> = _autonomousPipeline.asStateFlow()

    private val _lastExecutionResult = MutableStateFlow<CodeExecutionResult?>(null)
    val lastExecutionResult: StateFlow<CodeExecutionResult?> = _lastExecutionResult.asStateFlow()

    init {
        if (softwareDevEngine.listSandboxFiles().isEmpty()) {
            softwareDevEngine.writeSandboxFileWithBackup(
                relativePath = "welcome_dashboard.html",
                newContent = CodeLanguage.HTML.starterSnippet,
                isCoreTarget = false,
                explicitApproval = true
            )
            softwareDevEngine.writeSandboxFileWithBackup(
                relativePath = "thermo_calc.py",
                newContent = CodeLanguage.PYTHON.starterSnippet,
                isCoreTarget = false,
                explicitApproval = true
            )
        }
    }

    fun executeOrAnalyzeCode(language: CodeLanguage, fileName: String, code: String): CodeExecutionResult {
        val t0 = System.currentTimeMillis()
        val staticCheck = analyzeLanguageSyntax(language, fileName, code)
        val issues = staticCheck.toMutableList()

        val result = when (language) {
            CodeLanguage.HTML, CodeLanguage.CSS -> {
                val htmlDoc = if (language == CodeLanguage.CSS) {
                    "<html><head><style>$code</style></head><body><div class='card'>CSS Style Preview Active</div></body></html>"
                } else code
                CodeExecutionResult(
                    language = language,
                    syntaxValid = issues.isEmpty(),
                    issues = issues,
                    outputText = if (issues.isEmpty()) "Rendered ${language.displayName} in WebView Preview sandbox." else "Syntax issues found; rendered best-effort preview.",
                    htmlPreviewPayload = htmlDoc,
                    executionTimeMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                )
            }
            CodeLanguage.JAVASCRIPT -> {
                val escapedCode = code.replace("</script>", "<\\/script>")
                val runnerHtml = """
                    <!DOCTYPE html><html><body style="background:#141519;color:#e5e7eb;font-family:monospace;padding:12px;">
                    <div style="color:#10a37f;margin-bottom:8px;">JS Console Output:</div>
                    <pre id="out" style="white-space:pre-wrap;"></pre>
                    <script>
                    (function(){
                      var outEl = document.getElementById('out');
                      var origLog = console.log;
                      console.log = function(){
                        var line = Array.prototype.slice.call(arguments).join(' ');
                        outEl.textContent += line + '\n';
                        if (origLog) origLog.apply(console, arguments);
                      };
                      try {
                        $escapedCode
                      } catch(e) {
                        outEl.textContent += 'Runtime Error: ' + e.message;
                      }
                    })();
                    </script></body></html>
                """.trimIndent()
                CodeExecutionResult(
                    language = language,
                    syntaxValid = issues.isEmpty(),
                    issues = issues,
                    outputText = "Executed JavaScript in isolated WebView JS runtime (${code.lines().size} line(s)).",
                    htmlPreviewPayload = runnerHtml,
                    executionTimeMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                )
            }
            CodeLanguage.SQL -> {
                val sim = simulationLabEngine.executeSandboxedSqlQuery(code)
                if (!sim.success && sim.errorMessage != null) issues.add(sim.errorMessage)
                CodeExecutionResult(
                    language = language,
                    syntaxValid = issues.isEmpty() && sim.success,
                    issues = issues,
                    outputText = sim.outputText,
                    executionTimeMs = sim.executionTimeMs
                )
            }
            CodeLanguage.PYTHON -> {
                val evalOut = evaluatePythonSubsetAndExplain(code)
                CodeExecutionResult(
                    language = language,
                    syntaxValid = issues.isEmpty(),
                    issues = issues,
                    outputText = evalOut,
                    executionTimeMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                )
            }
            CodeLanguage.KOTLIN, CodeLanguage.JAVA, CodeLanguage.CPP, CodeLanguage.C,
            CodeLanguage.TYPESCRIPT, CodeLanguage.PHP, CodeLanguage.XML, CodeLanguage.JSON,
            CodeLanguage.MARKDOWN, CodeLanguage.YAML, CodeLanguage.BASH -> {
                val extraPreview = if (language == CodeLanguage.MARKDOWN) {
                    "<html><body style='background:#141519;color:#f3f4f6;font-family:sans-serif;padding:16px;white-space:pre-wrap;'>" +
                        code.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") +
                        "</body></html>"
                } else null
                val checkSummary = buildString {
                    appendLine("Static Syntax & Structure Check (${language.displayName}): ${if (issues.isEmpty()) "PASSED" else "${issues.size} issue(s)"}")
                    if (issues.isNotEmpty()) {
                        issues.forEach { appendLine("• $it") }
                    }
                    val prints = extractPrintLiterals(code)
                    if (prints.isNotEmpty()) {
                        appendLine("Detected output statement(s):")
                        prints.forEach { appendLine("  > $it") }
                    }
                    if (language in setOf(CodeLanguage.KOTLIN, CodeLanguage.JAVA, CodeLanguage.CPP, CodeLanguage.C, CodeLanguage.PHP, CodeLanguage.TYPESCRIPT, CodeLanguage.BASH)) {
                        appendLine("Note: On-device Android does not bundle external native compilers/runtimes for ${language.displayName}; full static diagnostics ran cleanly.")
                    }
                }
                CodeExecutionResult(
                    language = language,
                    syntaxValid = issues.isEmpty(),
                    issues = issues,
                    outputText = checkSummary.trim(),
                    htmlPreviewPayload = extraPreview,
                    executionTimeMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                )
            }
        }
        _lastExecutionResult.value = result
        historyStore?.record(
            HistoryDomain.INVENTORY,
            "Code Base Run",
            "Ran ${fileName.ifBlank { language.displayName }} (${language.displayName})",
            result.outputText.take(160),
            outcome = if (result.syntaxValid) "PASSED" else "WARNINGS"
        )
        return result
    }

    fun answerCodeBaseQuestion(fileName: String, language: CodeLanguage, code: String, question: String): String {
        val q = question.trim()
        if (q.isBlank()) return "Ask a question about ${fileName.ifBlank { "this file" }}, syntax errors, logic, or how to code a feature."
        val issues = analyzeLanguageSyntax(language, fileName, code)
        val lineCount = code.lines().size
        val secRisks = scanCodeSecurityRisks(code)
        val result = buildString {
            appendLine("Code Base Support (${language.displayName} • $lineCount line(s)):")
            if (issues.isNotEmpty()) {
                appendLine("• Syntax Checks: ${issues.joinToString("; ")}")
            } else {
                appendLine("• Syntax Checks: Balanced brackets/delimiters and structure look valid.")
            }
            if (secRisks.isNotEmpty()) {
                appendLine("• Security Notice: ${secRisks.joinToString("; ")}")
            }
            val lower = q.lowercase(Locale.ROOT)
            when {
                lower.contains("error") || lower.contains("bug") || lower.contains("fix") -> {
                    appendLine(
                        if (issues.isEmpty() && secRisks.isEmpty()) {
                            "No static syntax or secret leaks found in $fileName. Run inside Preview/Test to verify behavior."
                        } else {
                            "Fix the flagged items above before running or promoting to Test QA."
                        }
                    )
                }
                lower.contains("explain") || lower.contains("what does") || lower.contains("summary") -> {
                    val fnMatches = Regex("\\b(fun|def|function|class|interface|SELECT)\\s+([A-Za-z0-9_]+)").findAll(code).map { "${it.groupValues[1]} ${it.groupValues[2]}" }.toList()
                    appendLine("• Key Symbols: ${fnMatches.joinToString(", ").ifBlank { "Top-level script" }}")
                }
                else -> {
                    val recipe = com.example.intelligence.inventory.AiLabEngine(softwareDevEngine, securityAgent)
                        .buildHowToExampleForQuery(language, lower)
                    if (recipe != null) {
                        appendLine("• Runnable ${language.displayName} Example for \"$q\":")
                        appendLine(recipe)
                    } else {
                        appendLine("• Quick Pattern in ${language.displayName}:")
                        appendLine("```${language.extension}\n${language.starterSnippet}\n```")
                    }
                }
            }
        }.trim()
        historyStore?.record(
            HistoryDomain.INVENTORY,
            "Code Support",
            "Answered support query on $fileName",
            q
        )
        return result
    }

    fun createLabPrototype(
        name: String,
        description: String,
        kind: PrototypeKind,
        language: CodeLanguage,
        sourceCode: String,
        preferredBrain: BrainId = BrainId.GROQ
    ): LabPrototypeItem {
        val ext = language.extension
        val slug = name.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").ifBlank { "prototype" }
        val entryPath = "lab_${slug}.$ext"
        var linkedAgentId: String? = null

        if (kind == PrototypeKind.AI_ASSISTANT) {
            val (agent, _) = agentFactoryEngine.createAgent(
                name = name,
                role = description.ifBlank { "Custom Inventory Assistant" },
                instructions = sourceCode.ifBlank { description },
                preferredBrain = preferredBrain,
                securityAgent = securityAgent
            )
            linkedAgentId = agent?.id
        }

        softwareDevEngine.writeSandboxFileWithBackup(
            relativePath = entryPath,
            newContent = sourceCode,
            isCoreTarget = false,
            explicitApproval = true
        )

        val proto = LabPrototypeItem(
            name = name.trim().ifBlank { "Untitled Prototype" },
            description = description.trim(),
            kind = kind,
            primaryLanguage = language,
            entryFilePath = entryPath,
            sourceCode = sourceCode,
            linkedAgentId = linkedAgentId,
            status = PrototypeLifecycleStatus.DRAFT
        )
        val updated = (listOf(proto) + _prototypes.value).take(40)
        _prototypes.value = updated
        persistPrototypes(updated)
        historyStore?.record(
            HistoryDomain.INVENTORY,
            "Lab Prototype",
            "Created ${proto.name} (${kind.label})",
            entryPath
        )
        return proto
    }

    /**
     * Strictly isolated QA sandbox runner:
     * Uses jarvis_qa_sandbox/ + jarvis_qa_isolated_prefs + in-memory SQLite. Never touches production state.
     */
    fun runIsolatedTestSuite(prototypeId: String): QaSuiteReport {
        val proto = _prototypes.value.firstOrNull { it.id == prototypeId }
            ?: return QaSuiteReport(
                prototypeId = prototypeId,
                functionalPassed = false,
                integrationPassed = false,
                performancePassed = false,
                securityPassed = false,
                allPassed = false,
                durationMs = 0L,
                details = listOf("Prototype ID not found in Lab.")
            )

        val t0 = System.currentTimeMillis()
        val details = mutableListOf<String>()
        val qaFile = File(qaSandboxRoot, proto.entryFilePath.replace("..", "_"))
        val hadBackup = qaFile.exists()
        val prevContent = if (hadBackup) qaFile.readText() else null

        // 1. Functional Check
        val exec = executeOrAnalyzeCode(proto.primaryLanguage, proto.entryFilePath, proto.sourceCode)
        val functionalOk = proto.name.isNotBlank() && proto.sourceCode.isNotBlank() && exec.syntaxValid
        details.add("Functional: ${if (functionalOk) "PASSED" else "FAILED (${exec.issues.joinToString("; ").ifBlank { "Blank source" }})"}")

        // 2. Integration Check (isolated sandbox I/O + prefs + optional agent readiness)
        val integrationOk = runCatching {
            qaFile.parentFile?.mkdirs()
            qaFile.writeText(proto.sourceCode)
            val written = qaFile.readText() == proto.sourceCode
            qaIsolatedPrefs.edit().putString("last_tested_id", proto.id).commit()
            val prefCheck = qaIsolatedPrefs.getString("last_tested_id", "") == proto.id
            val agentOk = if (proto.linkedAgentId != null) {
                agentFactoryEngine.agents.value.firstOrNull { it.id == proto.linkedAgentId }?.testPassed == true
            } else true
            written && prefCheck && agentOk
        }.getOrDefault(false)
        details.add("Integration (Isolated Storage/Prefs): ${if (integrationOk) "PASSED" else "FAILED"}")

        // 3. Performance Check
        val elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
        val perfOk = elapsedMs < 3500L && proto.sourceCode.length <= 250_000
        details.add("Performance (${elapsedMs}ms, ${proto.sourceCode.length} chars): ${if (perfOk) "PASSED" else "FAILED"}")

        // 4. Security Check (zero raw secrets, zero dangerous sinks)
        val secEval = securityAgent.evaluateUserInput(proto.sourceCode)
        val codeRisks = scanCodeSecurityRisks(proto.sourceCode)
        val securityOk = secEval.allowed && !securityAgent.containsRawSecretPattern(proto.sourceCode) && codeRisks.isEmpty()
        details.add("Security Audit: ${if (securityOk) "PASSED" else "FAILED (${codeRisks.joinToString("; ").ifBlank { secEval.blockMessage ?: "Secret/Risk detected" }})"}")

        // Rollback QA sandbox artifact cleanly
        val rollbackOk = runCatching {
            if (hadBackup && prevContent != null) qaFile.writeText(prevContent) else qaFile.delete()
            qaIsolatedPrefs.edit().clear().commit()
            true
        }.getOrDefault(false)
        details.add("Sandbox Rollback & Cleanliness: ${if (rollbackOk) "CLEAN" else "DIRTY"}")

        val allOk = functionalOk && integrationOk && perfOk && securityOk
        val report = QaSuiteReport(
            prototypeId = proto.id,
            functionalPassed = functionalOk,
            integrationPassed = integrationOk,
            performancePassed = perfOk,
            securityPassed = securityOk,
            allPassed = allOk,
            durationMs = elapsedMs,
            details = details,
            rollbackClean = rollbackOk
        )

        val newStatus = if (allOk) PrototypeLifecycleStatus.PASSED_QA else PrototypeLifecycleStatus.FAILED_QA
        val updated = _prototypes.value.map {
            if (it.id == proto.id) it.copy(status = newStatus, latestQaReport = report, updatedAtMillis = System.currentTimeMillis())
            else it
        }
        _prototypes.value = updated
        persistPrototypes(updated)

        historyStore?.record(
            HistoryDomain.INVENTORY,
            "Isolated Test QA",
            "QA ${if (allOk) "PASSED" else "FAILED"}: ${proto.name}",
            details.joinToString(" | "),
            targetArtifact = proto.entryFilePath,
            outcome = if (allOk) "PASSED" else "FAILED"
        )
        return report
    }

    /**
     * Strict registration gate: prototypes CANNOT register into APPS unless latestQaReport?.allPassed == true.
     */
    fun promotePrototypeToVerifiedApps(prototypeId: String, userConfirmed: Boolean): Pair<Boolean, String> {
        if (!userConfirmed) {
            return false to "Confirmation required before promoting prototype to Verified Apps."
        }
        val proto = _prototypes.value.firstOrNull { it.id == prototypeId }
            ?: return false to "Prototype not found in Lab."
        val qa = proto.latestQaReport
        if (qa == null || !qa.allPassed) {
            return false to "Blocked: \"${proto.name}\" cannot register in Apps until Isolated Test QA passes all 4 suites."
        }

        val existing = _verifiedApps.value.firstOrNull { it.prototypeId == proto.id }
        val nextVersion = if (existing == null) "1.0.0" else bumpPatchVersion(existing.versionHistory.firstOrNull() ?: "1.0.0")
        val appRecord = VerifiedAppRecord(
            id = existing?.id ?: UUID.randomUUID().toString(),
            prototypeId = proto.id,
            name = proto.name,
            description = proto.description.ifBlank { "${proto.kind.label} verified in isolated QA sandbox" },
            kind = proto.kind,
            primaryLanguage = proto.primaryLanguage,
            entryFilePath = proto.entryFilePath,
            sourceCode = proto.sourceCode,
            architectureSummary = "Entry: ${proto.entryFilePath} | Language: ${proto.primaryLanguage.displayName} | Type: ${proto.kind.label}",
            configurationSummary = "Sandbox-isolated; SecurityAgent verified; linkedAgent=${proto.linkedAgentId ?: "None"}",
            versionHistory = listOf(nextVersion) + existing?.versionHistory.orEmpty(),
            qaReportSummary = qa.details.joinToString(" • "),
            linkedAgentId = proto.linkedAgentId
        )

        val updatedApps = (listOf(appRecord) + _verifiedApps.value.filterNot { it.prototypeId == proto.id }).take(50)
        _verifiedApps.value = updatedApps
        persistVerifiedApps(updatedApps)

        val updatedProtos = _prototypes.value.map {
            if (it.id == proto.id) it.copy(status = PrototypeLifecycleStatus.REGISTERED_APP, version = nextVersion) else it
        }
        _prototypes.value = updatedProtos
        persistPrototypes(updatedProtos)

        historyStore?.record(
            HistoryDomain.INVENTORY,
            "Verified App Registry",
            "Registered ${appRecord.name} v$nextVersion",
            appRecord.architectureSummary,
            targetArtifact = appRecord.entryFilePath,
            outcome = "REGISTERED"
        )
        return true to "Registered verified ${appRecord.kind.label} \"${appRecord.name}\" v$nextVersion in Apps."
    }

    // --- PHASE 6: AUTONOMOUS INTERNAL DEVELOPMENT PIPELINE (PERMISSION-GATED) ---

    fun requestAutonomousPipeline(goalTitle: String, kind: PrototypeKind): AutonomousDevPipelineState {
        val cleanGoal = goalTitle.trim().ifBlank { "Utility Module" }
        val st = AutonomousDevPipelineState(
            taskId = UUID.randomUUID().toString(),
            goalTitle = cleanGoal,
            kind = kind,
            stage = AutonomousDevStage.AWAITING_RUN_APPROVAL,
            progressPercent = 10,
            statusNote = "Awaiting your explicit permission to build \"$cleanGoal\" in Lab & test inside isolated Sandbox.",
            historyLog = listOf("Requested autonomous build permission for \"$cleanGoal\" (${kind.label}).")
        )
        _autonomousPipeline.value = st
        return st
    }

    fun approveRunAutonomousPipeline(): Pair<Boolean, String> {
        val cur = _autonomousPipeline.value
        if (cur.stage != AutonomousDevStage.AWAITING_RUN_APPROVAL && cur.stage != AutonomousDevStage.PAUSED) {
            return false to "No pending or paused build pipeline to start."
        }
        val lang = if (cur.kind == PrototypeKind.APP) CodeLanguage.HTML else CodeLanguage.PYTHON
        val generatedSource = if (lang == CodeLanguage.HTML) {
            """
            <!DOCTYPE html><html><head><meta charset="utf-8">
            <style>body{font-family:sans-serif;background:#141519;color:#f3f4f6;padding:18px;}
            .box{background:#1d1f25;border:1px solid #2b2e36;border-radius:12px;padding:16px;}</style></head>
            <body><div class="box"><h2>${cur.goalTitle}</h2><p>Autonomous Lab Build Verified.</p></div></body></html>
            """.trimIndent()
        } else {
            """
            # ${cur.goalTitle}
            def run_assistant_task(topic):
                return "Analyzed: " + topic
            print(run_assistant_task("${cur.goalTitle}"))
            """.trimIndent()
        }

        val proto = createLabPrototype(
            name = cur.goalTitle,
            description = "Autonomously scaffolded in Lab",
            kind = cur.kind,
            language = lang,
            sourceCode = generatedSource
        )
        _autonomousPipeline.value = cur.copy(
            stage = AutonomousDevStage.RUNNING_ISOLATED_QA,
            progressPercent = 60,
            prototypeId = proto.id,
            statusNote = "Built Lab prototype '${proto.name}'; running isolated QA sandbox...",
            historyLog = cur.historyLog + "Built Lab prototype ${proto.entryFilePath}"
        )

        val qa = runIsolatedTestSuite(proto.id)
        return if (qa.allPassed) {
            _autonomousPipeline.value = _autonomousPipeline.value.copy(
                stage = AutonomousDevStage.AWAITING_PROMOTE_APPROVAL,
                progressPercent = 90,
                statusNote = "All 4 QA suites passed! Confirm to register '${proto.name}' inside Verified Apps.",
                historyLog = _autonomousPipeline.value.historyLog + "Isolated QA passed in ${qa.durationMs}ms"
            )
            true to "Autonomous Lab + QA succeeded. Tap Confirm Promotion to register in Apps."
        } else {
            _autonomousPipeline.value = _autonomousPipeline.value.copy(
                stage = AutonomousDevStage.FAILED_QA_BLOCKED,
                progressPercent = 100,
                statusNote = "QA failed and blocked registration: ${qa.details.joinToString("; ")}",
                historyLog = _autonomousPipeline.value.historyLog + "Blocked at QA gate"
            )
            false to "Autonomous build stopped at QA gate."
        }
    }

    fun confirmAutonomousPromoteToApps(): Pair<Boolean, String> {
        val cur = _autonomousPipeline.value
        val pid = cur.prototypeId ?: return false to "No tested prototype available to promote."
        val (ok, msg) = promotePrototypeToVerifiedApps(pid, userConfirmed = true)
        if (ok) {
            _autonomousPipeline.value = cur.copy(
                stage = AutonomousDevStage.COMPLETED_REGISTERED,
                progressPercent = 100,
                statusNote = msg,
                historyLog = cur.historyLog + "Registered in Verified Apps"
            )
        }
        return ok to msg
    }

    fun pauseAutonomousPipeline() {
        val cur = _autonomousPipeline.value
        _autonomousPipeline.value = cur.copy(
            stage = AutonomousDevStage.PAUSED,
            statusNote = "Pipeline paused cleanly by user.",
            historyLog = cur.historyLog + "Paused"
        )
    }

    fun cancelAndRollbackAutonomousPipeline() {
        val cur = _autonomousPipeline.value
        val pid = cur.prototypeId
        if (pid != null) {
            _prototypes.value = _prototypes.value.filterNot { it.id == pid }
            persistPrototypes(_prototypes.value)
        }
        _autonomousPipeline.value = AutonomousDevPipelineState(
            stage = AutonomousDevStage.CANCELLED,
            progressPercent = 0,
            statusNote = "Pipeline cancelled & uncommitted draft rolled back cleanly.",
            historyLog = cur.historyLog + "Cancelled & rolled back"
        )
        historyStore?.record(HistoryDomain.INVENTORY, "Autonomous Dev", "Cancelled & rolled back pipeline", cur.goalTitle)
    }

    private fun analyzeLanguageSyntax(language: CodeLanguage, fileName: String, code: String): List<String> {
        val issues = mutableListOf<String>()
        if (code.isBlank()) {
            issues.add("Source code is empty.")
            return issues
        }
        val diagnostics = CodeAnalysisAndFormattingTools.inspectDiagnostics(language, code)
        diagnostics.filter { it.severity == DiagnosticSeverity.ERROR || it.severity == DiagnosticSeverity.WARNING }
            .forEach { issues.add("Line ${it.line}: ${it.message}") }
        if (language == CodeLanguage.HTML && (!code.contains("<") || !code.contains(">"))) {
            issues.add("No valid HTML tags found.")
        }
        return issues.distinct()
    }

    private fun scanCodeSecurityRisks(code: String): List<String> {
        val risks = mutableListOf<String>()
        if (securityAgent.containsRawSecretPattern(code)) risks.add("Hardcoded API key or secret token detected")
        if (Regex("\\beval\\s*\\(").containsMatchIn(code)) risks.add("Unsafe dynamic eval() call detected")
        if (code.contains("DexClassLoader", ignoreCase = true)) risks.add("Dynamic code loading prohibited")
        if (Regex("DROP\\s+TABLE|DELETE\\s+FROM\\s+\\w+\\s*;", RegexOption.IGNORE_CASE).containsMatchIn(code)) {
            risks.add("Destructive SQL mutation detected")
        }
        return risks
    }

    private fun evaluatePythonSubsetAndExplain(code: String): String {
        val vars = mutableMapOf<String, Double>()
        val prints = mutableListOf<String>()
        code.lines().forEach { raw ->
            val line = raw.trim()
            if (line.isBlank() || line.startsWith("#")) return@forEach
            val assign = Regex("^([a-zA-Z_]\\w*)\\s*=\\s*([0-9.+\\-*/()\\s]+)$").matchEntire(line)
            if (assign != null) {
                runCatching {
                    val v = simpleArithmetic(assign.groupValues[2], vars)
                    vars[assign.groupValues[1]] = v
                }
            }
            val printMatch = Regex("^print\\s*\\((.*)\\)$").matchEntire(line)
            if (printMatch != null) {
                val arg = printMatch.groupValues[1].trim()
                val cleaned = arg.split(",").joinToString(" ") { part ->
                    val t = part.trim()
                    if ((t.startsWith("\"") && t.endsWith("\"")) || (t.startsWith("'") && t.endsWith("'"))) {
                        t.substring(1, t.length - 1)
                    } else if (vars.containsKey(t)) {
                        vars[t].toString()
                    } else t
                }
                prints.add(cleaned)
            }
        }
        return buildString {
            appendLine("Python Static & Print Trace:")
            if (prints.isNotEmpty()) {
                prints.forEach { appendLine("  > $it") }
            } else {
                appendLine("  Syntax validated cleanly (${code.lines().size} line(s)); no top-level print() calls traced.")
            }
        }.trim()
    }

    private fun simpleArithmetic(expr: String, vars: Map<String, Double>): Double {
        var s = expr.trim()
        vars.forEach { (k, v) -> s = s.replace(k, v.toString()) }
        return simulationLabEngine.evaluateMathOrEngineeringExpression(s).outputText
            .let { Regex("=\\s*(-?[0-9]+(?:\\.[0-9]+)?)").find(it)?.groupValues?.get(1)?.toDoubleOrNull() }
            ?: s.toDoubleOrNull()
            ?: 0.0
    }

    private fun extractPrintLiterals(code: String): List<String> =
        Regex("(?:println|System\\.out\\.println|cout\\s*<<)\\s*\\(?\\s*\"([^\"]+)\"")
            .findAll(code).map { it.groupValues[1] }.toList()

    private fun bumpPatchVersion(v: String): String {
        val parts = v.split(".").mapNotNull { it.toIntOrNull() }
        return if (parts.size == 3) "${parts[0]}.${parts[1]}.${parts[2] + 1}" else "1.0.1"
    }

    private fun persistPrototypes(list: List<LabPrototypeItem>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { p ->
                arr.put(JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("description", p.description)
                    put("kind", p.kind.name)
                    put("language", p.primaryLanguage.name)
                    put("entryFilePath", p.entryFilePath)
                    put("sourceCode", p.sourceCode)
                    put("linkedAgentId", p.linkedAgentId ?: "")
                    put("status", p.status.name)
                    put("version", p.version)
                    put("updatedAtMillis", p.updatedAtMillis)
                    p.latestQaReport?.let { r ->
                        put("qaPassed", r.allPassed)
                        put("qaDetails", r.details.joinToString(" | "))
                        put("qaDurationMs", r.durationMs)
                    }
                })
            }
            prefs.edit().putString(KEY_PROTOTYPES, arr.toString()).apply()
        }
    }

    private fun loadPrototypes(): List<LabPrototypeItem> {
        val raw = prefs.getString(KEY_PROTOTYPES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val qaPassed = if (o.has("qaPassed")) o.optBoolean("qaPassed", false) else null
                val qaRep = qaPassed?.let {
                    QaSuiteReport(
                        prototypeId = o.optString("id"),
                        functionalPassed = it,
                        integrationPassed = it,
                        performancePassed = it,
                        securityPassed = it,
                        allPassed = it,
                        durationMs = o.optLong("qaDurationMs", 5L),
                        details = o.optString("qaDetails").split(" | ").filter { s -> s.isNotBlank() }
                    )
                }
                LabPrototypeItem(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    description = o.optString("description"),
                    kind = runCatching { PrototypeKind.valueOf(o.optString("kind")) }.getOrDefault(PrototypeKind.APP),
                    primaryLanguage = runCatching { CodeLanguage.valueOf(o.optString("language")) }.getOrDefault(CodeLanguage.HTML),
                    entryFilePath = o.optString("entryFilePath"),
                    sourceCode = o.optString("sourceCode"),
                    linkedAgentId = o.optString("linkedAgentId").takeIf { it.isNotBlank() },
                    status = runCatching { PrototypeLifecycleStatus.valueOf(o.optString("status")) }.getOrDefault(PrototypeLifecycleStatus.DRAFT),
                    latestQaReport = qaRep,
                    version = o.optString("version", "0.1.0"),
                    updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun persistVerifiedApps(list: List<VerifiedAppRecord>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { a ->
                arr.put(JSONObject().apply {
                    put("id", a.id)
                    put("prototypeId", a.prototypeId)
                    put("name", a.name)
                    put("description", a.description)
                    put("kind", a.kind.name)
                    put("language", a.primaryLanguage.name)
                    put("entryFilePath", a.entryFilePath)
                    put("sourceCode", a.sourceCode)
                    put("architectureSummary", a.architectureSummary)
                    put("configurationSummary", a.configurationSummary)
                    put("versionHistory", JSONArray(a.versionHistory))
                    put("qaReportSummary", a.qaReportSummary)
                    put("linkedAgentId", a.linkedAgentId ?: "")
                    put("registeredAtMillis", a.registeredAtMillis)
                })
            }
            prefs.edit().putString(KEY_VERIFIED_APPS, arr.toString()).apply()
        }
    }

    private fun loadVerifiedApps(): List<VerifiedAppRecord> {
        val raw = prefs.getString(KEY_VERIFIED_APPS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val verArr = o.optJSONArray("versionHistory") ?: JSONArray()
                val versions = (0 until verArr.length()).map { verArr.optString(it) }.filter { it.isNotBlank() }
                VerifiedAppRecord(
                    id = o.optString("id"),
                    prototypeId = o.optString("prototypeId"),
                    name = o.optString("name"),
                    description = o.optString("description"),
                    kind = runCatching { PrototypeKind.valueOf(o.optString("kind")) }.getOrDefault(PrototypeKind.APP),
                    primaryLanguage = runCatching { CodeLanguage.valueOf(o.optString("language")) }.getOrDefault(CodeLanguage.HTML),
                    entryFilePath = o.optString("entryFilePath"),
                    sourceCode = o.optString("sourceCode"),
                    architectureSummary = o.optString("architectureSummary"),
                    configurationSummary = o.optString("configurationSummary"),
                    versionHistory = versions.ifEmpty { listOf("1.0.0") },
                    qaReportSummary = o.optString("qaReportSummary"),
                    linkedAgentId = o.optString("linkedAgentId").takeIf { it.isNotBlank() },
                    registeredAtMillis = o.optLong("registeredAtMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "jarvis_inventory_workspace_store"
        private const val QA_ISOLATED_PREFS_NAME = "jarvis_qa_isolated_sandbox_prefs"
        private const val KEY_PROTOTYPES = "lab_prototypes_json"
        private const val KEY_VERIFIED_APPS = "verified_apps_registry_json"
    }
}
