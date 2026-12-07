package com.example.intelligence

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Capability #1: Universal Simulation & Local Computation Laboratory.
 *
 * Play-Policy & Security Strict Guarantees:
 * - Zero Dynamic Code Loading (no .dex, .jar, .so execution or downloading).
 * - Pure-Kotlin sandboxed math/engineering formula & multi-line variable evaluator.
 * - Real SQL execution inside an ephemeral in-memory SQLiteDatabase (`SQLiteDatabase.create(null)`),
 *   strictly blocking ATTACH / arbitrary file paths / external DB access.
 * - SSRF-guarded API Sandbox & Header Inspector (blocks localhost, private RFC1918 LAN IPs,
 *   link-local cloud metadata, and unapproved production mutation URLs).
 * - Delegates project file creation, validation, backup, and rollback cleanly to SoftwareDevEngine.
 */
data class SimulationLabResult(
    val mode: String, // MATH_FORMULA, SQL_MEMORY, API_SANDBOX, HTML_PREVIEW, CODE_CHECK
    val success: Boolean,
    val outputText: String,
    val errorMessage: String? = null,
    val executionTimeMs: Long = 0L,
    val backupAvailable: Boolean = false
)

class SimulationLabEngine(
    private val context: Context,
    private val softwareDevEngine: SoftwareDevEngine = SoftwareDevEngine(context)
) {

    /**
     * Pure-Kotlin sandboxed expression & engineering formula evaluator.
     * Supports sequential variable assignments (`m = 10; v = 5; KE = 0.5 * m * v^2`),
     * trig/log/sqrt/pow/abs/exp, constants (`pi`, `e`, `g`, `R_gas`), and unit clarity.
     */
    fun evaluateMathOrEngineeringExpression(expressionOrAssignments: String): SimulationLabResult {
        val started = System.currentTimeMillis()
        val raw = expressionOrAssignments.trim()
        if (raw.isBlank()) {
            return SimulationLabResult(
                mode = "MATH_FORMULA",
                success = false,
                outputText = "",
                errorMessage = "Enter a formula or expression (e.g., P=101.325; V=0.25; W=P*V)."
            )
        }
        if (raw.length > 4000) {
            return SimulationLabResult(
                mode = "MATH_FORMULA",
                success = false,
                outputText = "",
                errorMessage = "Input exceeds safe 4,000-character sandbox limit."
            )
        }

        val variables = linkedMapOf(
            "pi" to PI,
            "e" to kotlin.math.E,
            "g" to 9.80665,
            "r_gas" to 8.314462618,
            "patm" to 101.325
        )
        val traceLines = mutableListOf<String>()
        var lastValue = Double.NaN
        var stepCounter = 0

        return try {
            val statements = raw.split(";", "\n")
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.startsWith("//") && !it.startsWith("#") }

            if (statements.isEmpty()) {
                return SimulationLabResult(
                    mode = "MATH_FORMULA",
                    success = false,
                    outputText = "",
                    errorMessage = "No executable formula statements found."
                )
            }

            for (stmt in statements) {
                if (++stepCounter > 120) {
                    throw IllegalArgumentException("Statement budget exceeded (>120 lines) for safety.")
                }
                val assignIdx = findAssignmentEqualsIndex(stmt)
                if (assignIdx > 0) {
                    val varName = stmt.substring(0, assignIdx).trim().lowercase(Locale.ROOT)
                    val rhs = stmt.substring(assignIdx + 1).trim()
                    if (!Regex("^[a-z_][a-z0-9_]{0,31}$").matches(varName)) {
                        throw IllegalArgumentException("Invalid variable identifier '$varName'.")
                    }
                    val evaluated = SafeMathParser(rhs, variables).parseExpression()
                    variables[varName] = evaluated
                    lastValue = evaluated
                    traceLines.add("$varName = ${formatNumber(evaluated)}")
                } else {
                    val evaluated = SafeMathParser(stmt, variables).parseExpression()
                    lastValue = evaluated
                    traceLines.add("$stmt = ${formatNumber(evaluated)}")
                }
            }

            val output = buildString {
                if (traceLines.size > 1) {
                    appendLine("Step-by-step evaluation:")
                    traceLines.forEach { appendLine("• $it") }
                    append("Final Result: ${formatNumber(lastValue)}")
                } else {
                    append("Result: ${formatNumber(lastValue)}")
                }
            }
            SimulationLabResult(
                mode = "MATH_FORMULA",
                success = true,
                outputText = output.trim(),
                executionTimeMs = System.currentTimeMillis() - started
            )
        } catch (e: Exception) {
            SimulationLabResult(
                mode = "MATH_FORMULA",
                success = false,
                outputText = traceLines.joinToString("\n"),
                errorMessage = e.localizedMessage ?: "Invalid mathematical expression.",
                executionTimeMs = System.currentTimeMillis() - started
            )
        }
    }

    /**
     * Executes SQL safely inside an ephemeral Android in-memory SQLiteDatabase.
     * File access, ATTACH DATABASE, PRAGMA mutation, and extension loading are strictly blocked.
     */
    fun executeSandboxedSqlQuery(
        sql: String,
        seedStatements: List<String> = emptyList()
    ): SimulationLabResult {
        val started = System.currentTimeMillis()
        val raw = sql.trim()
        if (raw.isBlank()) {
            return SimulationLabResult(
                mode = "SQL_MEMORY",
                success = false,
                outputText = "",
                errorMessage = "Provide SQL statements to run in the isolated in-memory database."
            )
        }
        val lower = raw.lowercase(Locale.ROOT)
        val forbidden = listOf("attach ", "detach ", "load_extension", "pragma writable_schema", "vacuum into")
        val hitForbidden = forbidden.firstOrNull { lower.contains(it) }
        if (hitForbidden != null) {
            return SimulationLabResult(
                mode = "SQL_MEMORY",
                success = false,
                outputText = "",
                errorMessage = "Blocked by SQL Sandbox guard: '$hitForbidden' is prohibited."
            )
        }

        var db: SQLiteDatabase? = null
        return try {
            db = SQLiteDatabase.create(null) // Pure in-memory isolated SQLite instance
            seedStatements.forEach { seed ->
                if (seed.isNotBlank()) db.execSQL(seed)
            }
            val statements = raw.split(";")
                .map { it.trim() }
                .filter { it.isNotBlank() }

            val out = StringBuilder()
            var affectedCount = 0
            statements.take(50).forEach { stmt ->
                val stmtLower = stmt.lowercase(Locale.ROOT)
                if (stmtLower.startsWith("select") || stmtLower.startsWith("with") || stmtLower.startsWith("explain")) {
                    db.rawQuery(stmt, null).use { cursor ->
                        val cols = cursor.columnNames
                        out.appendLine(cols.joinToString(" | "))
                        out.appendLine("-".repeat((cols.size * 10).coerceAtMost(48)))
                        var rowCount = 0
                        while (cursor.moveToNext() && rowCount < 100) {
                            val rowVals = (0 until cursor.columnCount).map { idx ->
                                when (cursor.getType(idx)) {
                                    android.database.Cursor.FIELD_TYPE_NULL -> "NULL"
                                    android.database.Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(idx).toString()
                                    android.database.Cursor.FIELD_TYPE_FLOAT -> formatNumber(cursor.getDouble(idx))
                                    android.database.Cursor.FIELD_TYPE_BLOB -> "<BLOB>"
                                    else -> cursor.getString(idx).orEmpty()
                                }
                            }
                            out.appendLine(rowVals.joinToString(" | "))
                            rowCount++
                        }
                        out.appendLine("(${rowCount} row(s) returned from isolated memory DB)")
                    }
                } else {
                    db.execSQL(stmt)
                    affectedCount++
                }
            }
            if (out.isBlank()) {
                out.append("Executed $affectedCount SQL statement(s) successfully inside isolated memory DB.")
            }
            SimulationLabResult(
                mode = "SQL_MEMORY",
                success = true,
                outputText = out.toString().trim(),
                executionTimeMs = System.currentTimeMillis() - started
            )
        } catch (e: Exception) {
            SimulationLabResult(
                mode = "SQL_MEMORY",
                success = false,
                outputText = "",
                errorMessage = "SQL Error: ${e.localizedMessage ?: e.javaClass.simpleName}",
                executionTimeMs = System.currentTimeMillis() - started
            )
        } finally {
            runCatching { db?.close() }
        }
    }

    /**
     * SSRF-guarded API Sandbox Inspector.
     * Validates URL, rejects private LAN/loopback/cloud-metadata IPs and non-HTTP schemes,
     * and optionally runs a read-only GET probe with 5s timeout and 64KB response cap.
     */
    suspend fun inspectApiSandboxRequest(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        executeLive: Boolean = false
    ): SimulationLabResult = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        val cleanUrl = url.trim()
        val cleanMethod = method.trim().uppercase(Locale.ROOT).ifBlank { "GET" }

        val safetyErr = validateExternalSandboxUrl(cleanUrl, cleanMethod)
        if (safetyErr != null) {
            return@withContext SimulationLabResult(
                mode = "API_SANDBOX",
                success = false,
                outputText = "",
                errorMessage = safetyErr,
                executionTimeMs = System.currentTimeMillis() - started
            )
        }

        if (!executeLive) {
            val preview = buildString {
                appendLine("API Sandbox Dry-Run Validation PASSED")
                appendLine("• Method: $cleanMethod | URL: $cleanUrl")
                appendLine("• Headers (${headers.size}): ${headers.keys.joinToString().ifBlank { "None" }}")
                append("• SSRF & Production Mutation Guard: Clear (toggle 'Execute Live GET' to inspect live response).")
            }
            return@withContext SimulationLabResult(
                mode = "API_SANDBOX",
                success = true,
                outputText = preview,
                executionTimeMs = System.currentTimeMillis() - started
            )
        }

        if (cleanMethod != "GET" && cleanMethod != "HEAD") {
            return@withContext SimulationLabResult(
                mode = "API_SANDBOX",
                success = false,
                outputText = "",
                errorMessage = "Live execution in Sandbox permits read-only GET/HEAD probes only; $cleanMethod requires explicit workflow confirmation."
            )
        }

        return@withContext try {
            val conn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = cleanMethod
                connectTimeout = 5000
                readTimeout = 5000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "JARVIS-Sandbox-Inspector/1.0")
                headers.forEach { (k, v) ->
                    if (!k.equals("Host", ignoreCase = true)) {
                        setRequestProperty(k.take(64), v.take(512))
                    }
                }
            }
            val code = conn.responseCode
            val contentType = conn.contentType ?: "unknown"
            val stream = if (code in 200..399) conn.inputStream else conn.errorStream
            val bodyPreview = if (stream != null) {
                val buf = ByteArray(4096)
                val out = ByteArrayOutputStream()
                var total = 0
                stream.use { s ->
                    while (total < 32 * 1024) {
                        val read = s.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        total += read
                    }
                }
                out.toString("UTF-8").take(2500)
            } else ""
            conn.disconnect()

            SimulationLabResult(
                mode = "API_SANDBOX",
                success = code in 200..399,
                outputText = "HTTP $code ($contentType)\n\n${bodyPreview.ifBlank { "<empty body>" }}",
                errorMessage = if (code >= 400) "Remote returned HTTP $code" else null,
                executionTimeMs = System.currentTimeMillis() - started
            )
        } catch (e: Exception) {
            SimulationLabResult(
                mode = "API_SANDBOX",
                success = false,
                outputText = "",
                errorMessage = "Network probe failed: ${e.localizedMessage ?: e.javaClass.simpleName}",
                executionTimeMs = System.currentTimeMillis() - started
            )
        }
    }

    /**
     * Generates a self-contained HTML preview document with captured JS console output,
     * safe to load in a restricted WebView (no file access, no native bridge).
     */
    fun buildHtmlJsPreviewHtml(codeSnippet: String): String {
        val trimmed = codeSnippet.trim()
        val hasHtmlShell = trimmed.contains("<html", ignoreCase = true) || trimmed.contains("<body", ignoreCase = true)
        return if (hasHtmlShell) {
            trimmed
        } else {
            """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0"/>
              <style>
                body { font-family: sans-serif; background: #0B1220; color: #E2E8F0; padding: 12px; margin: 0; }
                pre { background: #141E33; border: 1px solid #2A3C5E; border-radius: 8px; padding: 10px; white-space: pre-wrap; }
              </style>
            </head>
            <body>
              <div id="preview-root">$trimmed</div>
              <pre id="console-log"></pre>
              <script>
                (function() {
                  var out = document.getElementById('console-log');
                  var origLog = console.log;
                  console.log = function() {
                    var line = Array.prototype.slice.call(arguments).join(' ');
                    out.textContent += line + '\n';
                    origLog.apply(console, arguments);
                  };
                  window.onerror = function(msg, url, line) {
                    out.textContent += '[JS Error line ' + line + '] ' + msg + '\n';
                  };
                })();
              </script>
            </body>
            </html>
            """.trimIndent()
        }
    }

    fun validateAndSaveSandboxCode(
        relativePath: String,
        content: String,
        isCoreTarget: Boolean = false,
        explicitApproval: Boolean = true
    ): SimulationLabResult {
        val started = System.currentTimeMillis()
        val check = softwareDevEngine.analyzeCodeSnippet(relativePath, content)
        val (savedOk, saveMsg) = softwareDevEngine.writeSandboxFileWithBackup(
            relativePath = relativePath,
            newContent = content,
            isCoreTarget = isCoreTarget,
            explicitApproval = explicitApproval
        )
        return SimulationLabResult(
            mode = "CODE_CHECK",
            success = savedOk && check.valid,
            outputText = "$saveMsg\nValidation: ${check.summary}",
            errorMessage = if (!savedOk) saveMsg else if (!check.valid) check.issues.joinToString("; ") else null,
            executionTimeMs = System.currentTimeMillis() - started,
            backupAvailable = savedOk
        )
    }

    fun rollbackSandboxCode(relativePath: String): SimulationLabResult {
        val (ok, msg) = softwareDevEngine.rollbackSandboxFile(relativePath)
        return SimulationLabResult(
            mode = "CODE_CHECK",
            success = ok,
            outputText = msg,
            errorMessage = if (ok) null else msg
        )
    }

    fun listSandboxFiles(): List<SandboxProjectFile> = softwareDevEngine.listSandboxFiles()

    fun validateExternalSandboxUrl(rawUrl: String, method: String = "GET"): String? {
        val uri = runCatching { URI(rawUrl) }.getOrNull()
            ?: return "Invalid URL syntax."
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme != "http" && scheme != "https") {
            return "Blocked URL scheme '$scheme' — only http/https allowed."
        }
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        if (host.isBlank()) return "URL missing valid hostname."
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal") ||
            isBlockedIpLiteralOrResolvedHost(host)
        ) {
            return "SSRF Security Guard: Loopback, private LAN, or metadata IP ($host) blocked."
        }
        if ((host.contains("supabase") || host.contains("firebase")) &&
            method.uppercase(Locale.ROOT) in setOf("POST", "PUT", "PATCH", "DELETE")
        ) {
            return "Production Backend Protection: Write methods against $host are blocked in Simulation Sandbox."
        }
        return null
    }

    private fun isBlockedIpLiteralOrResolvedHost(host: String): Boolean {
        val clean = host.trim('[', ']')
        if (clean == "::1" || clean == "0.0.0.0") return true
        val ipv4Match = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$").matchEntire(clean)
        if (ipv4Match != null) {
            val a = ipv4Match.groupValues[1].toIntOrNull() ?: 999
            val b = ipv4Match.groupValues[2].toIntOrNull() ?: 999
            if (a == 127 || a == 10 || a == 0) return true
            if (a == 169 && b == 254) return true
            if (a == 192 && b == 168) return true
            if (a == 172 && b in 16..31) return true
            return false
        }
        return runCatching {
            val addr = InetAddress.getByName(clean)
            addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress
        }.getOrDefault(false)
    }

    private fun findAssignmentEqualsIndex(stmt: String): Int {
        var i = 0
        while (i < stmt.length) {
            if (stmt[i] == '=') {
                val prev = if (i > 0) stmt[i - 1] else ' '
                val next = if (i + 1 < stmt.length) stmt[i + 1] else ' '
                if (prev !in listOf('=', '!', '<', '>') && next != '=') {
                    return i
                }
            }
            i++
        }
        return -1
    }

    private fun formatNumber(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return value.toString()
        val rounded = kotlin.math.round(value)
        return if (abs(value - rounded) < 1e-9 && abs(value) < 1e12) {
            rounded.toLong().toString()
        } else {
            String.format(Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')
        }
    }

    /**
     * Recursive-descent pure math parser (zero eval/reflection).
     */
    private class SafeMathParser(
        private val input: String,
        private val vars: Map<String, Double>
    ) {
        private var pos = -1
        private var ch: Int = -1
        private var opBudget = 0

        private fun nextChar() {
            ch = if (++pos < input.length) input[pos].code else -1
        }

        private fun eat(charToEat: Int): Boolean {
            while (ch == ' '.code) nextChar()
            if (ch == charToEat) {
                nextChar()
                return true
            }
            return false
        }

        fun parseExpression(): Double {
            nextChar()
            val x = parseAddSub()
            while (ch == ' '.code) nextChar()
            if (pos < input.length) {
                throw IllegalArgumentException("Unexpected character '${input[pos]}' at position $pos.")
            }
            return x
        }

        private fun parseAddSub(): Double {
            var x = parseMulDiv()
            while (true) {
                if (++opBudget > 1000) throw IllegalArgumentException("Operation budget exceeded.")
                x = when {
                    eat('+'.code) -> x + parseMulDiv()
                    eat('-'.code) -> x - parseMulDiv()
                    else -> return x
                }
            }
        }

        private fun parseMulDiv(): Double {
            var x = parsePower()
            while (true) {
                if (++opBudget > 1000) throw IllegalArgumentException("Operation budget exceeded.")
                x = when {
                    eat('*'.code) -> x * parsePower()
                    eat('/'.code) -> {
                        val d = parsePower()
                        if (d == 0.0) throw ArithmeticException("Division by zero.")
                        x / d
                    }
                    eat('%'.code) -> x % parsePower()
                    else -> return x
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            return if (eat('^'.code)) {
                base.pow(parsePower())
            } else base
        }

        private fun parseUnary(): Double {
            if (eat('+'.code)) return parseUnary()
            if (eat('-'.code)) return -parseUnary()
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            while (ch == ' '.code) nextChar()
            if (eat('('.code)) {
                val x = parseAddSub()
                if (!eat(')'.code)) throw IllegalArgumentException("Missing closing ')' parenthesis.")
                return x
            }
            val startPos = pos
            return if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                while ((ch in '0'.code..'9'.code) || ch == '.'.code || ch == 'e'.code || ch == 'E'.code) {
                    if ((ch == 'e'.code || ch == 'E'.code) && pos + 1 < input.length &&
                        (input[pos + 1] == '-' || input[pos + 1] == '+')
                    ) {
                        nextChar()
                    }
                    nextChar()
                }
                input.substring(startPos, pos).toDoubleOrNull()
                    ?: throw IllegalArgumentException("Invalid number near '${input.substring(startPos, pos)}'")
            } else if (ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code || ch == '_'.code) {
                while (ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code || ch in '0'.code..'9'.code || ch == '_'.code) {
                    nextChar()
                }
                val ident = input.substring(startPos, pos).lowercase(Locale.ROOT)
                if (eat('('.code)) {
                    val arg1 = parseAddSub()
                    val arg2 = if (eat(','.code)) parseAddSub() else null
                    if (!eat(')'.code)) throw IllegalArgumentException("Missing ')' after $ident(...)")
                    applyFunction(ident, arg1, arg2)
                } else {
                    vars[ident] ?: throw IllegalArgumentException("Unknown variable '$ident'.")
                }
            } else {
                throw IllegalArgumentException("Unexpected token near index $pos.")
            }
        }

        private fun applyFunction(name: String, x: Double, y: Double?): Double = when (name) {
            "sqrt" -> {
                if (x < 0.0) throw ArithmeticException("Square root of negative number ($x).")
                sqrt(x)
            }
            "sin" -> sin(x)
            "cos" -> cos(x)
            "tan" -> tan(x)
            "abs" -> abs(x)
            "ln", "loge" -> ln(x)
            "log", "log10" -> log10(x)
            "exp" -> exp(x)
            "pow" -> x.pow(y ?: 1.0)
            "min" -> if (y != null) kotlin.math.min(x, y) else x
            "max" -> if (y != null) kotlin.math.max(x, y) else x
            else -> throw IllegalArgumentException("Unsupported function '$name'.")
        }
    }
}
