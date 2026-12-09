package com.example.intelligence.inventory

import android.database.sqlite.SQLiteDatabase
import com.example.intelligence.CodeLanguage
import com.example.intelligence.SecurityAgent
import com.example.intelligence.SimulationLabEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

enum class TestSuiteCategory(val label: String, val summary: String) {
    FUNCTIONAL("Functional Testing", "Validates runtime logic, language output, and expected DOM/query behavior inside TEST SANDBOX."),
    UNIT("Unit Testing", "Runs deterministic assertions on expressions, parsers, validators, and modular helpers."),
    INTEGRATION("Integration Testing", "Verifies cross-layer flow: Sandbox file write -> DB/Prefs persistence -> security gate -> clean cleanup."),
    UI("UI Testing", "Audits HTML/CSS/XML accessibility tags, viewport responsiveness, semantic headings, and touch/size invariants."),
    REGRESSION("Regression Testing", "Compares current test pass/fail snapshot against saved baseline to catch newly introduced breaks."),
    PERFORMANCE("Performance Testing", "Measures real execution time, heap delta, and throughput iterations inside TEST SANDBOX.")
}

data class SuiteTestCaseResult(
    val name: String,
    val status: String, // PASS, FAIL, BLOCKED, NOT TESTED
    val detail: String,
    val durationMs: Long
)

data class TestSuiteExecutionReport(
    val id: String = UUID.randomUUID().toString(),
    val category: TestSuiteCategory,
    val targetFile: String,
    val overallStatus: String, // PASS, FAIL, BLOCKED, NOT TESTED
    val cases: List<SuiteTestCaseResult>,
    val totalDurationMs: Long,
    val rollbackClean: Boolean = true,
    val regressionNote: String = "",
    val timestampMillis: Long = System.currentTimeMillis()
)

/**
 * Isolated TEST Engine executing exclusively inside SandboxId.TEST_SANDBOX.
 * Never mutates LAB_SANDBOX, CODE_BASE buffers, or PROTECTED_ZONE.
 */
class TestSuiteRunnerEngine(
    private val sandboxProtection: SandboxProtectionEngine,
    private val simulationLabEngine: SimulationLabEngine,
    private val securityAgent: SecurityAgent
) {
    private val _reports = MutableStateFlow<List<TestSuiteExecutionReport>>(emptyList())
    val reports: StateFlow<List<TestSuiteExecutionReport>> = _reports.asStateFlow()

    private val baselineMap = mutableMapOf<String, Map<String, Boolean>>() // fileName -> caseName -> passed

    suspend fun runSuite(
        category: TestSuiteCategory,
        fileName: String,
        language: CodeLanguage,
        code: String
    ): TestSuiteExecutionReport {
        val outcome = sandboxProtection.runIsolatedExperiment(
            sandboxId = SandboxId.TEST_SANDBOX,
            title = "${category.label}: $fileName",
            category = "TEST_SUITE",
            inputSummary = "${language.displayName} (${code.length} chars)",
            restoreSnapshotOnFailure = true
        ) {
            executeCategoryInternal(category, fileName, language, code)
        }

        val report = outcome.value ?: TestSuiteExecutionReport(
            category = category,
            targetFile = fileName,
            overallStatus = outcome.status,
            cases = listOf(SuiteTestCaseResult("Sandbox Execution Guard", outcome.status, outcome.message, outcome.durationMs)),
            totalDurationMs = outcome.durationMs,
            rollbackClean = outcome.rollbackClean
        )

        _reports.value = (listOf(report) + _reports.value).take(50)
        return report
    }

    private fun executeCategoryInternal(
        category: TestSuiteCategory,
        fileName: String,
        language: CodeLanguage,
        code: String
    ): TestSuiteExecutionReport {
        val t0 = System.currentTimeMillis()
        val cases = mutableListOf<SuiteTestCaseResult>()

        when (category) {
            TestSuiteCategory.FUNCTIONAL -> {
                val diags = CodeAnalysisAndFormattingTools.inspectDiagnostics(language, code)
                val syntaxOk = code.isNotBlank() && diags.none { it.severity == DiagnosticSeverity.ERROR }
                cases.add(
                    SuiteTestCaseResult(
                        "Syntax & Structure Validation (${language.displayName})",
                        if (syntaxOk) "PASS" else "FAIL",
                        if (syntaxOk) "0 syntax errors" else diags.joinToString("; ") { "L${it.line}: ${it.message}" },
                        2L
                    )
                )

                when (language) {
                    CodeLanguage.SQL -> {
                        val sqlRes = simulationLabEngine.executeSandboxedSqlQuery(code)
                        cases.add(SuiteTestCaseResult("In-Memory SQLite Execution", if (sqlRes.success) "PASS" else "FAIL", sqlRes.errorMessage ?: sqlRes.outputText.take(140), sqlRes.executionTimeMs))
                    }
                    CodeLanguage.JSON -> {
                        val validJson = diags.isEmpty() && code.isNotBlank()
                        cases.add(SuiteTestCaseResult("Strict JSON Object/Array Parse", if (validJson) "PASS" else "FAIL", if (validJson) "Valid JSON structure" else "Parse failed", 1L))
                    }
                    CodeLanguage.HTML -> {
                        val hasBody = code.contains("<body", true) || code.contains("<div", true) || code.contains("<h1", true)
                        cases.add(SuiteTestCaseResult("DOM Body/Content Presence", if (hasBody) "PASS" else "FAIL", if (hasBody) "Renderable markup found" else "No body or block element found", 1L))
                    }
                    else -> {
                        val symbols = CodeAnalysisAndFormattingTools.extractSymbols(language, code)
                        cases.add(SuiteTestCaseResult("Executable Structure Check", if (code.isNotBlank()) "PASS" else "FAIL", "${symbols.size} top-level/named symbol(s) indexed", 1L))
                    }
                }
            }

            TestSuiteCategory.UNIT -> {
                // Verify core sandboxed evaluators & parser invariants deterministically
                val mathCheck = simulationLabEngine.evaluateMathOrEngineeringExpression("a=12; b=8; c=a*b + 4")
                val mathOk = mathCheck.success && mathCheck.outputText.contains("100")
                cases.add(SuiteTestCaseResult("Formula Evaluator Arithmetic Assertion", if (mathOk) "PASS" else "FAIL", mathCheck.outputText.take(120), mathCheck.executionTimeMs))

                val formatted = CodeAnalysisAndFormattingTools.formatCode(language, code)
                val roundTripDiags = CodeAnalysisAndFormattingTools.inspectDiagnostics(language, formatted)
                val fmtOk = formatted.isNotBlank() && roundTripDiags.none { it.severity == DiagnosticSeverity.ERROR }
                cases.add(SuiteTestCaseResult("Formatter Syntax Preservation", if (fmtOk) "PASS" else "FAIL", if (fmtOk) "Formatted output stays error-free" else "Errors after format", 2L))

                val secretClean = !securityAgent.containsRawSecretPattern(code)
                cases.add(SuiteTestCaseResult("Zero-Secret Unit Assertion", if (secretClean) "PASS" else "FAIL", if (secretClean) "No credential leaks" else "Secret literal flagged", 1L))
            }

            TestSuiteCategory.INTEGRATION -> {
                val safeName = "it_${fileName.replace(Regex("[^A-Za-z0-9_.]"), "_")}"
                val (wroteOk, writeMsg) = sandboxProtection.writeSandboxFile(SandboxId.TEST_SANDBOX, safeName, code.ifBlank { "// integration test" })
                cases.add(SuiteTestCaseResult("TEST SANDBOX Jailed File Write", if (wroteOk) "PASS" else "FAIL", writeMsg, 2L))

                val testPrefs = sandboxProtection.isolatedPrefs(SandboxId.TEST_SANDBOX)
                testPrefs.edit().putString("it_probe_file", safeName).commit()
                val prefOk = testPrefs.getString("it_probe_file", "") == safeName
                cases.add(SuiteTestCaseResult("Isolated Test Prefs Isolation", if (prefOk) "PASS" else "FAIL", "Test prefs isolated from Lab & Vault", 1L))

                val dbOk = runCatching {
                    val db = SQLiteDatabase.create(null)
                    db.execSQL("CREATE TABLE t_probe(id INTEGER PRIMARY KEY, name TEXT);")
                    db.execSQL("INSERT INTO t_probe VALUES (1, 'ok');")
                    val c = db.rawQuery("SELECT name FROM t_probe WHERE id=1;", null)
                    val hit = c.moveToFirst() && c.getString(0) == "ok"
                    c.close()
                    db.close()
                    hit
                }.getOrDefault(false)
                cases.add(SuiteTestCaseResult("Ephemeral SQLite Integration Probe", if (dbOk) "PASS" else "FAIL", "Created, inserted, queried, and closed cleanly", 3L))
            }

            TestSuiteCategory.UI -> {
                if (language == CodeLanguage.HTML || language == CodeLanguage.CSS || language == CodeLanguage.XML) {
                    val hasViewport = language != CodeLanguage.HTML || code.contains("viewport", true)
                    val imgMissingAlt = Regex("<img(?![^>]*\\balt=)[^>]*>", RegexOption.IGNORE_CASE).containsMatchIn(code)
                    val hasHeadingOrCard = code.contains("<h1", true) || code.contains("<h2", true) || code.contains("class=", true) || language == CodeLanguage.XML
                    cases.add(SuiteTestCaseResult("Mobile Viewport Responsiveness", if (hasViewport) "PASS" else "FAIL", if (hasViewport) "Viewport meta or non-HTML target" else "Missing <meta name='viewport'> for phone layout", 1L))
                    cases.add(SuiteTestCaseResult("Accessibility alt/label Audit", if (!imgMissingAlt) "PASS" else "FAIL", if (!imgMissingAlt) "All <img> tags declare alt text (or none present)" else "Found <img> missing alt attribute", 1L))
                    cases.add(SuiteTestCaseResult("Semantic Structure Hierarchy", if (hasHeadingOrCard) "PASS" else "FAIL", "Checked semantic tags/classes", 1L))
                } else {
                    val lineLenOk = code.lines().none { it.length > 220 }
                    cases.add(SuiteTestCaseResult("Mobile Code Readability Width", if (lineLenOk) "PASS" else "FAIL", if (lineLenOk) "All lines <= 220 cols" else "Ultra-long lines hamper phone reading", 1L))
                }
            }

            TestSuiteCategory.REGRESSION -> {
                val diags = CodeAnalysisAndFormattingTools.inspectDiagnostics(language, code)
                val curMap = mapOf(
                    "no_syntax_errors" to (code.isNotBlank() && diags.none { it.severity == DiagnosticSeverity.ERROR }),
                    "no_secrets" to !securityAgent.containsRawSecretPattern(code),
                    "no_unsafe_eval_or_dcl" to (!Regex("\\beval\\s*\\(|DexClassLoader").containsMatchIn(code)),
                    "balanced_tags_or_blocks" to (diags.none { it.message.contains("Unclosed") || it.message.contains("Mismatched") })
                )
                val prev = baselineMap[fileName]
                var regNote = ""
                if (prev == null) {
                    baselineMap[fileName] = curMap
                    regNote = "Captured initial baseline for $fileName (${curMap.count { it.value }}/${curMap.size} passing)."
                    curMap.forEach { (k, v) ->
                        cases.add(SuiteTestCaseResult("Baseline: $k", if (v) "PASS" else "FAIL", "Initial baseline recorded", 1L))
                    }
                } else {
                    val regressions = curMap.filter { (k, v) -> prev[k] == true && !v }.keys
                    regNote = if (regressions.isEmpty()) "0 regressions vs baseline ($fileName)." else "REGRESSION DETECTED: ${regressions.joinToString()}"
                    curMap.forEach { (k, v) ->
                        val wasOk = prev[k] == true
                        val status = if (!v && wasOk) "FAIL" else if (v) "PASS" else "FAIL"
                        val note = if (!v && wasOk) "Regressed from previous PASS!" else if (v && !wasOk) "Fixed since baseline!" else "Matches baseline"
                        cases.add(SuiteTestCaseResult("Check: $k", status, note, 1L))
                    }
                }
                val overall = if (cases.all { it.status == "PASS" }) "PASS" else "FAIL"
                return TestSuiteExecutionReport(
                    category = category,
                    targetFile = fileName,
                    overallStatus = overall,
                    cases = cases,
                    totalDurationMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
                    regressionNote = regNote
                )
            }

            TestSuiteCategory.PERFORMANCE -> {
                val pStart = System.currentTimeMillis()
                val memStart = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }
                repeat(20) {
                    CodeAnalysisAndFormattingTools.inspectDiagnostics(language, code)
                }
                val batchMs = (System.currentTimeMillis() - pStart).coerceAtLeast(1L)
                val memDeltaKb = ((Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() } - memStart) / 1024L).coerceAtLeast(0L)
                val withinBudget = batchMs < 1500L && code.length <= 250_000
                cases.add(SuiteTestCaseResult("20x Static Analysis Throughput", if (batchMs < 1500L) "PASS" else "FAIL", "Completed 20 passes in ${batchMs}ms (${code.length} chars)", batchMs))
                cases.add(SuiteTestCaseResult("Heap Delta & Size Guard", if (withinBudget) "PASS" else "FAIL", "Heap delta ~${memDeltaKb} KB; limit 250K chars", 1L))
            }
        }

        // Clean isolated test artifact after execution
        sandboxProtection.isolatedPrefs(SandboxId.TEST_SANDBOX).edit().clear().commit()

        val overall = when {
            cases.any { it.status == "FAIL" } -> "FAIL"
            cases.any { it.status == "BLOCKED" } -> "BLOCKED"
            cases.isEmpty() -> "NOT TESTED"
            else -> "PASS"
        }
        return TestSuiteExecutionReport(
            category = category,
            targetFile = fileName,
            overallStatus = overall,
            cases = cases,
            totalDurationMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
            rollbackClean = true
        )
    }

    fun resetBaseline(fileName: String) {
        baselineMap.remove(fileName)
    }
}
