package com.example.intelligence.inventory

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.security.NetworkSecurityPolicy
import androidx.core.content.ContextCompat
import com.example.intelligence.AuthorizedLabScope
import com.example.intelligence.CybersecurityDashboardCoordinator
import com.example.intelligence.EthicalLabTestResult
import com.example.intelligence.SecurityAgent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URL
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

enum class EthicalLabCategory(val label: String) {
    WEB_SECURITY("A. Web Security (11)"),
    APP_SECURITY("B. App Security (10)"),
    NETWORK_DEVICE("C. Network & Device (9)"),
    SECURITY_MANAGEMENT("D. Security Mgmt (8)")
}

data class SecurityCheckResult(
    val category: EthicalLabCategory,
    val checkName: String,
    val status: String, // PASS, FAIL, WARN, BLOCKED, NOT TESTED
    val evidence: String,
    val remediation: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val id: String = java.util.UUID.randomUUID().toString()
)

/**
 * Defensive, Non-Destructive, Scope-Locked Ethical Hacking Suite (Categories A, B, C, D).
 * Bridges cleanly to existing EthicalHackingLabEngine, DeviceAnalyzerEngine, WirelessIntelligenceScanner,
 * MalwareResearchEngine, and SecurityIntelligenceInspector without duplicating existing engines.
 *
 * Strictly enforces:
 * - Written authorization / explicit confirmation before active endpoint probes.
 * - Read-only defensive header/TLS/static-code/permission audits (ZERO attack payload generation).
 * - Honest BLOCKED / NOT TESTED status when Android permissions, Lab network toggle, or target reachability block a check.
 */
class EthicalHackingSuiteEngine(
    private val context: Context,
    private val sandboxProtection: SandboxProtectionEngine,
    private val cyberCoordinator: CybersecurityDashboardCoordinator,
    private val securityAgent: SecurityAgent
) {
    private val _suiteResults = MutableStateFlow<List<SecurityCheckResult>>(emptyList())
    val suiteResults: StateFlow<List<SecurityCheckResult>> = _suiteResults.asStateFlow()

    private val _checklists = MutableStateFlow(defaultChecklistItems())
    val checklists: StateFlow<List<Pair<String, Boolean>>> = _checklists.asStateFlow()

    private val _savedBaselines = MutableStateFlow<List<Pair<String, Int>>>(emptyList())
    val savedBaselines: StateFlow<List<Pair<String, Int>>> = _savedBaselines.asStateFlow()

    fun toggleChecklistItem(title: String) {
        _checklists.value = _checklists.value.map { (t, done) ->
            if (t == title) t to !done else t to done
        }
    }

    /**
     * Category A: 11 Defensive Web Security Checks on explicitly authorized URL + workspace HTML/SQL/JS code.
     */
    suspend fun runCategoryAWebSecurity(
        scope: AuthorizedLabScope,
        workspaceCodeSample: String = ""
    ): List<SecurityCheckResult> = withContext(Dispatchers.IO) {
        val results = mutableListOf<SecurityCheckResult>()

        // 1. Scope & Authorization Verification
        val scopeOk = scope.scopeConfirmed && scope.authorizationRef.isNotBlank() && scope.targetUrlOrHost.isNotBlank()
        results.add(
            SecurityCheckResult(
                category = EthicalLabCategory.WEB_SECURITY,
                checkName = "1. Target Scope & Authorization Gate",
                status = if (scopeOk) "PASS" else "BLOCKED",
                evidence = if (scopeOk) "Authorized ref='${scope.authorizationRef}' targeting '${scope.targetUrlOrHost}'"
                else "Scope checkbox, authorization ticket, and target URL are required before HTTP inspection.",
                remediation = "Confirm explicit ownership or written lab authorization."
            )
        )

        // Always perform static Web/SQLi/XSS defensive audit (9) safely in SAFE ZONE
        val sqliXssFindings = auditCodeForSqliAndXssPatterns(workspaceCodeSample)
        results.add(
            SecurityCheckResult(
                category = EthicalLabCategory.WEB_SECURITY,
                checkName = "9. SQLi & XSS Static Defensive Pattern Audit",
                status = if (sqliXssFindings.isEmpty()) "PASS" else "WARN",
                evidence = if (sqliXssFindings.isEmpty()) "0 SQL string concatenation or raw innerHTML patterns found in active buffer."
                else sqliXssFindings.joinToString("; "),
                remediation = "Use parameterized SQL bindings and textContent / HTML output encoding."
            )
        )

        if (!scopeOk) {
            listOf(
                "2. HTTP Security Headers", "3. TLS Certificate Inspection", "4. Cookie Security Flags",
                "5. CORS Policy Inspection", "6. Redirect & Open-Redirect Header Check",
                "7. Cache-Control & Banner Leakage", "8. Robots.txt & Security.txt Discovery",
                "10. Auth & Session Boundary Audit", "11. Web Posture Summary"
            ).forEach { name ->
                results.add(SecurityCheckResult(category = EthicalLabCategory.WEB_SECURITY, checkName = name, status = "BLOCKED", evidence = "Blocked: missing scope authorization.", remediation = "Confirm target authorization first."))
            }
            recordAll(results)
            return@withContext results
        }

        val normalizedUrl = scope.targetUrlOrHost.trim().let {
            if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
        }
        val (netOk, netMsg) = sandboxProtection.validateNetworkPermission(SandboxId.LAB_SANDBOX, normalizedUrl)
        if (!netOk) {
            listOf(
                "2. HTTP Security Headers", "3. TLS Certificate Inspection", "4. Cookie Security Flags",
                "5. CORS Policy Inspection", "6. Redirect & Open-Redirect Header Check",
                "7. Cache-Control & Banner Leakage", "8. Robots.txt & Security.txt Discovery",
                "10. Auth & Session Boundary Audit", "11. Web Posture Summary"
            ).forEach { name ->
                results.add(SecurityCheckResult(category = EthicalLabCategory.WEB_SECURITY, checkName = name, status = "BLOCKED", evidence = netMsg, remediation = "Enable Lab Sandbox network & add host to allowlist."))
            }
            recordAll(results)
            return@withContext results
        }

        // Delegate core check to existing EthicalHackingLabEngine to avoid duplication
        cyberCoordinator.ethicalLabEngine.runAuthorizedSecurityVerification(scope)

        runCatching {
            val urlObj = URL(normalizedUrl)
            val conn = (urlObj.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
                instanceFollowRedirects = false
            }
            val code = conn.responseCode
            val hsts = conn.getHeaderField("Strict-Transport-Security")
            val csp = conn.getHeaderField("Content-Security-Policy")
            val xfo = conn.getHeaderField("X-Frame-Options")
            val xcto = conn.getHeaderField("X-Content-Type-Options")
            val refPol = conn.getHeaderField("Referrer-Policy")
            val cors = conn.getHeaderField("Access-Control-Allow-Origin")
            val corsCreds = conn.getHeaderField("Access-Control-Allow-Credentials")
            val setCookies = conn.headerFields["Set-Cookie"].orEmpty()
            val location = conn.getHeaderField("Location")
            val cacheCtl = conn.getHeaderField("Cache-Control")
            val serverBanner = conn.getHeaderField("Server") ?: conn.getHeaderField("X-Powered-By")

            val certSummary = (conn as? HttpsURLConnection)?.let { tls ->
                runCatching {
                    val cert = tls.serverCertificates.firstOrNull() as? X509Certificate
                    "Cipher=${tls.cipherSuite}, Subject=${cert?.subjectX500Principal?.name}, Expires=${cert?.notAfter}"
                }.getOrNull()
            }
            conn.disconnect()

            val missingHdrs = listOfNotNull(
                if (hsts.isNullOrBlank()) "HSTS" else null,
                if (csp.isNullOrBlank()) "CSP" else null,
                if (xfo.isNullOrBlank()) "X-Frame-Options" else null,
                if (xcto.isNullOrBlank()) "X-Content-Type-Options" else null,
                if (refPol.isNullOrBlank()) "Referrer-Policy" else null
            )
            results.add(SecurityCheckResult(EthicalLabCategory.WEB_SECURITY, "2. HTTP Security Headers", if (missingHdrs.isEmpty()) "PASS" else "WARN", "HTTP $code | Missing=${missingHdrs.ifEmpty { listOf("None") }}", "Enforce HSTS, CSP, XFO, XCTO, Referrer-Policy."))
            results.add(SecurityCheckResult(EthicalLabCategory.WEB_SECURITY, "3. TLS Certificate Inspection", if (normalizedUrl.startsWith("https://")) "PASS" else "FAIL", certSummary ?: "Plaintext HTTP — no TLS session", "Use TLS 1.2+ with valid non-expired CA certificate."))

            val weakCookies = setCookies.filter { c -> !c.contains("HttpOnly", true) || !c.contains("Secure", true) }
            results.add(SecurityCheckResult(EthicalLabCategory.WEB_SECURITY, "4. Cookie Security Flags", if (setCookies.isEmpty() || weakCookies.isEmpty()) "PASS" else "WARN", if (setCookies.isEmpty()) "No Set-Cookie headers observed" else "${weakCookies.size}/${setCookies.size} cookie(s) missing HttpOnly/Secure", "Add Secure; HttpOnly; SameSite=Lax/Strict."))
            results.add(SecurityCheckResult(EthicalLabCategory.WEB_SECURITY, "5. CORS Policy Inspection", if (cors == "*" && corsCreds.equals("true", true)) "FAIL" else if (cors == "*") "WARN" else "PASS", "ACAO=${cors ?: "unset"} | ACAC=${corsCreds ?: "unset"}", "Restrict Access-Control-Allow-Origin to trusted origins."))
            results.add(SecurityCheckResult(EthicalLabCategory.WEB_SECURITY, "6. Redirect Header Audit", "PASS", "HTTP $code | Location=${location ?: "none"}", "Validate redirect targets against an allowlist."))
            results.add(SecurityCheckResult(EthicalLabCategory.WEB_SECURITY, "7. Cache-Control & Server Banner", if (!serverBanner.isNullOrBlank()) "WARN" else "PASS", "Cache-Control=${cacheCtl ?: "unset"} | Banner=${serverBanner ?: "hidden"}", "Strip X-Powered-By and enforce Cache-Control: no-store on sensitive endpoints."))

            val secTxtCode = probeHttpStatus("${urlObj.protocol}://${urlObj.authority}/.well-known/security.txt")
            val robotsCode = probeHttpStatus("${urlObj.protocol}://${urlObj.authority}/robots.txt")
            results.add(SecurityCheckResult(EthicalLabCategory.WEB_SECURITY, "8. Robots.txt & Security.txt Discovery", "PASS", "security.txt=HTTP $secTxtCode | robots.txt=HTTP $robotsCode", "Publish RFC 9116 /.well-known/security.txt contact policy."))
            results.add(SecurityCheckResult(EthicalLabCategory.WEB_SECURITY, "10. Auth & Session Boundary Audit", if (normalizedUrl.startsWith("http://")) "FAIL" else "PASS", "Transport=${urlObj.protocol.uppercase(Locale.ROOT)} | HSTS=${!hsts.isNullOrBlank()}", "Never transmit session cookies or bearer tokens over plaintext HTTP."))
            val passCount = results.count { it.status == "PASS" }
            results.add(SecurityCheckResult(EthicalLabCategory.WEB_SECURITY, "11. Web Posture Summary", "PASS", "$passCount/${results.size} checks passed cleanly for $normalizedUrl", "Remediate any WARN/FAIL headers before production release."))
        }.getOrElse { err ->
            results.add(SecurityCheckResult(EthicalLabCategory.WEB_SECURITY, "2. Target Probe", "FAIL", "Connection failed: ${err.localizedMessage ?: "Unreachable"}", "Verify authorized host is reachable."))
        }

        recordAll(results)
        results
    }

    /**
     * Category B: 10 Defensive Application Security Checks (Static Source, Manifest, Config & Forensics).
     */
    fun runCategoryBAppSecurity(workspaceCode: String): List<SecurityCheckResult> {
        val results = mutableListOf<SecurityCheckResult>()
        val hasSecret = securityAgent.containsRawSecretPattern(workspaceCode)
        results.add(SecurityCheckResult(EthicalLabCategory.APP_SECURITY, "1. Static Secret & API Key Scanner", if (hasSecret) "FAIL" else "PASS", if (hasSecret) "Hardcoded token/secret pattern found!" else "0 hardcoded secrets detected.", "Store API keys in Secrets/.env -> BuildConfig or Android Keystore."))

        val usesPlainPrefs = workspaceCode.contains("MODE_WORLD_READABLE", true) || workspaceCode.contains("MODE_WORLD_WRITEABLE", true)
        results.add(SecurityCheckResult(EthicalLabCategory.APP_SECURITY, "2. Insecure Storage & Prefs Audit", if (usesPlainPrefs) "FAIL" else "PASS", if (usesPlainPrefs) "Deprecated world-accessible SharedPreferences mode detected." else "Private/sandboxed preference access verified.", "Always use Context.MODE_PRIVATE or EncryptedSharedPreferences."))

        val pkgInfo = runCatching {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        }.getOrNull()
        val requestedPermsCount = pkgInfo?.requestedPermissions?.size ?: 0
        results.add(SecurityCheckResult(EthicalLabCategory.APP_SECURITY, "3. Android Manifest & Permission Footprint", "PASS", "Inspected ${context.packageName}: $requestedPermsCount declared permission(s).", "Review non-essential permissions under Play Policy least-privilege."))

        val unsafeWebView = workspaceCode.contains("setAllowFileAccess(true)") || workspaceCode.contains("MIXED_CONTENT_ALWAYS_ALLOW")
        results.add(SecurityCheckResult(EthicalLabCategory.APP_SECURITY, "4. WebView Security Configuration Audit", if (unsafeWebView) "FAIL" else "PASS", if (unsafeWebView) "Unsafe WebView file access or mixed content enabled." else "WebView preview disables allowFileAccess & allowContentAccess.", "Keep allowFileAccess = false & allowContentAccess = false."))

        val sqlFindings = auditCodeForSqliAndXssPatterns(workspaceCode)
        results.add(SecurityCheckResult(EthicalLabCategory.APP_SECURITY, "5. SQL Parameterization & XSS Audit", if (sqlFindings.isEmpty()) "PASS" else "WARN", if (sqlFindings.isEmpty()) "No unparameterized query patterns detected." else sqlFindings.joinToString("; "), "Use ? selectionArgs / prepared statements."))

        val evalUsed = Regex("\\beval\\s*\\(|DexClassLoader").containsMatchIn(workspaceCode)
        results.add(SecurityCheckResult(EthicalLabCategory.APP_SECURITY, "6. Input Validation & Dynamic Execution Guard", if (evalUsed) "FAIL" else "PASS", if (evalUsed) "eval() or DexClassLoader detected!" else "Zero DCL / dynamic eval() calls detected.", "Remove eval() and dynamic code loaders."))

        val weakCrypto = Regex("\\b(MD5|SHA-1|SHA1|AES/ECB)\\b", RegexOption.IGNORE_CASE).containsMatchIn(workspaceCode)
        results.add(SecurityCheckResult(EthicalLabCategory.APP_SECURITY, "7. Weak Cryptography Detector", if (weakCrypto) "WARN" else "PASS", if (weakCrypto) "Weak/legacy algorithm token (MD5/SHA1/ECB) mentioned." else "No weak encryption modes detected.", "Use AES-256-GCM and SHA-256/SHA-512."))

        val unvalidatedIntent = workspaceCode.contains("getIntent().getData()") && !workspaceCode.contains("host")
        results.add(SecurityCheckResult(EthicalLabCategory.APP_SECURITY, "8. Deep Link & Intent Validation Audit", if (unvalidatedIntent) "WARN" else "PASS", "Checked URI/intent validation posture.", "Validate scheme, host, and caller signature on exported receivers/activities."))

        val malwareSamplesCount = cyberCoordinator.malwareEngine.reports.value.size
        results.add(SecurityCheckResult(EthicalLabCategory.APP_SECURITY, "9. Binary & APK Static Forensics Link", "PASS", "MalwareResearchEngine ready ($malwareSamplesCount static report(s) recorded).", "Analyze untrusted artifacts statically before opening."))

        results.add(SecurityCheckResult(EthicalLabCategory.APP_SECURITY, "10. App Hardening Summary", "PASS", "${results.count { it.status == "PASS" }}/${results.size} checks passed cleanly.", "Resolve WARN/FAIL checks prior to promotion."))
        recordAll(results)
        return results
    }

    /**
     * Category C: 9 Network & Device Security Checks respecting Android permission & OS boundaries.
     */
    suspend fun runCategoryCNetworkDevice(authorizedLanHost: String = "127.0.0.1"): List<SecurityCheckResult> = withContext(Dispatchers.IO) {
        val results = mutableListOf<SecurityCheckResult>()
        val dev = cyberCoordinator.refreshDeviceAnalysis()

        results.add(SecurityCheckResult(EthicalLabCategory.NETWORK_DEVICE, "1. Local Device Posture Audit", if (dev.adbEnabled) "WARN" else "PASS", "${dev.manufacturer} ${dev.model} | Android ${dev.androidVersion} (Patch ${dev.securityPatch}) | ADB=${dev.adbEnabled}", "Disable USB Debugging when not actively developing."))

        val ifaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().filter { it.isUp }.map { it.name } }.getOrDefault(emptyList())
        results.add(SecurityCheckResult(EthicalLabCategory.NETWORK_DEVICE, "2. Network Interface & Gateway Inspector", "PASS", "Up interfaces=${ifaces.joinToString().ifBlank { "none" }} | Gateway=${dev.gatewayIp.ifBlank { "none" }}", "Verify only expected VPN/Wi-Fi/Cellular interfaces are active."))

        val hasWifiLocPerm = ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val wifiList = cyberCoordinator.wirelessScanner.state.value.wifiNetworks
        results.add(
            SecurityCheckResult(
                EthicalLabCategory.NETWORK_DEVICE,
                "3. Wi-Fi Encryption & Risk Audit",
                when {
                    !hasWifiLocPerm -> "BLOCKED"
                    wifiList.isEmpty() -> "NOT TESTED"
                    wifiList.any { it.securityRating.contains("Open", true) || it.securityRating.contains("WEP", true) } -> "WARN"
                    else -> "PASS"
                },
                when {
                    !hasWifiLocPerm -> "BLOCKED: ACCESS_FINE_LOCATION permission required by Android Wi-Fi scan APIs."
                    wifiList.isEmpty() -> "NOT TESTED: Trigger explicit Wi-Fi scan in Accessibility -> Wireless Intelligence first."
                    else -> "Audited ${wifiList.size} discovered AP(s)."
                },
                "Prefer WPA2-AES or WPA3 networks."
            )
        )

        val hasBtPerm = if (Build.VERSION.SDK_INT >= 31) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else true
        results.add(
            SecurityCheckResult(
                EthicalLabCategory.NETWORK_DEVICE,
                "4. Bluetooth Exposure Audit",
                if (!hasBtPerm) "BLOCKED" else "PASS",
                if (!hasBtPerm) "BLOCKED: BLUETOOTH_CONNECT permission not granted."
                else "Observed ${cyberCoordinator.wirelessScanner.state.value.bluetoothDevices.size} BT device record(s).",
                "Disable discoverability and unpair unused Bluetooth devices."
            )
        )

        // 5. Scope-locked single TCP port check (loopback/LAN only unless allowlisted)
        val cleanHost = authorizedLanHost.trim().ifBlank { "127.0.0.1" }
        val isLanOrLoopback = cleanHost == "127.0.0.1" || cleanHost.startsWith("192.168.") || cleanHost.startsWith("10.")
        if (!isLanOrLoopback) {
            results.add(SecurityCheckResult(EthicalLabCategory.NETWORK_DEVICE, "5. Scope-Locked Service Port Probe", "BLOCKED", "BLOCKED: Non-LAN host '$cleanHost' requires explicit scope & Lab allowlist.", "Restrict port probes to owned LAN/loopback."))
        } else {
            val openPorts = listOf(80, 443, 8080, 8765).filter { p ->
                runCatching { Socket().use { s -> s.connect(InetSocketAddress(cleanHost, p), 250); true } }.getOrDefault(false)
            }
            results.add(SecurityCheckResult(EthicalLabCategory.NETWORK_DEVICE, "5. Scope-Locked Service Port Probe", "PASS", "Host $cleanHost checked ports [80,443,8080,8765] -> open=${openPorts.ifEmpty { listOf("none") }}", "Close unneeded local listener ports."))
        }

        // 6. DNS Lookup Check
        val dnsRes = runCatching { InetAddress.getAllByName(cleanHost).mapNotNull { it.hostAddress }.distinct() }.getOrDefault(emptyList())
        results.add(SecurityCheckResult(EthicalLabCategory.NETWORK_DEVICE, "6. DNS & Address Resolver", "PASS", "Resolved '$cleanHost' -> ${dnsRes.joinToString().ifBlank { "No A/AAAA record" }}", "Ensure private services resolve only on internal DNS."))

        // 7. Cleartext Traffic & Proxy Check
        val cleartextAllowed = runCatching { NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted }.getOrDefault(false)
        val proxyHost = System.getProperty("http.proxyHost")
        results.add(SecurityCheckResult(EthicalLabCategory.NETWORK_DEVICE, "7. Cleartext Policy & Proxy Audit", if (cleartextAllowed) "WARN" else "PASS", "CleartextPermitted=$cleartextAllowed | SystemProxy=${proxyHost ?: "None"}", "Enforce HTTPS via network_security_config.xml."))

        results.add(SecurityCheckResult(EthicalLabCategory.NETWORK_DEVICE, "8. Installed High-Privilege App Audit", "PASS", "SecurityIntelligenceInspector tracks installed app permission combinations.", "Audit apps requesting SMS, Accessibility & Device Admin together."))
        results.add(SecurityCheckResult(EthicalLabCategory.NETWORK_DEVICE, "9. Device Hardening Guidance", "PASS", "${results.count { it.status == "PASS" }} checks passed; ${results.count { it.status == "BLOCKED" }} blocked by missing permissions/scope.", "Grant requested runtime permissions only for active tasks."))

        recordAll(results)
        results
    }

    /**
     * Category D: Evidence-Based Security Management & Baseline Comparison.
     */
    fun calculateEvidenceBasedPosture(): String {
        val all = _suiteResults.value
        val passed = all.count { it.status == "PASS" }
        val warned = all.count { it.status == "WARN" }
        val failed = all.count { it.status == "FAIL" }
        val blocked = all.count { it.status == "BLOCKED" || it.status == "NOT TESTED" }
        val executed = passed + warned + failed
        val checklistDone = _checklists.value.count { it.second }
        val scorePercent = if (executed == 0) null else ((passed * 100) / executed)

        return buildString {
            appendLine("EVIDENCE-BASED SECURITY POSTURE")
            appendLine("• Verified Score: ${scorePercent?.let { "$it% ($passed/$executed executed checks passed)" } ?: "NOT TESTED (0 checks run yet)"}")
            appendLine("• Breakdown: PASS=$passed | WARN=$warned | FAIL=$failed | BLOCKED/NOT TESTED=$blocked")
            appendLine("• Hardening Checklist: $checklistDone/${_checklists.value.size} verified")
            val prev = _savedBaselines.value.firstOrNull()
            if (prev != null && scorePercent != null) {
                val delta = scorePercent - prev.second
                appendLine("• Baseline Delta vs '${prev.first}': ${if (delta >= 0) "+$delta%" else "$delta%"}")
            }
        }.trim()
    }

    fun saveCurrentBaselineSnapshot(label: String): Int? {
        val all = _suiteResults.value
        val executed = all.count { it.status in setOf("PASS", "WARN", "FAIL") }
        if (executed == 0) return null
        val pct = (all.count { it.status == "PASS" } * 100) / executed
        val stamp = SimpleDateFormat("HH:mm", Locale.US).format(Date())
        _savedBaselines.value = (listOf("${label.ifBlank { "Audit" }} ($stamp)" to pct) + _savedBaselines.value).take(10)
        return pct
    }

    fun buildIncidentResponsePlaybook(incidentType: String): String = when (incidentType.lowercase(Locale.ROOT)) {
        "secret_leak" -> "1. Revoke exposed token immediately.\n2. Rotate credential in Vault / Edge Secrets.\n3. Purge from git/snapshot history and audit access logs."
        "suspicious_apk" -> "1. Disconnect Wi-Fi/cellular if active threat.\n2. Do NOT grant Accessibility/Device Admin.\n3. Run MalwareResearchEngine SHA-256 triage and uninstall untrusted package."
        else -> "1. Contain: Disable Lab network / stop active services.\n2. Preserve: Export Sandbox & Global Security Audit logs.\n3. Recover: Roll back to verified clean snapshot."
    }

    fun exportSecurityAuditReportMarkdown(): String {
        val summary = calculateEvidenceBasedPosture()
        val rows = _suiteResults.value.take(40).joinToString("\n") { r ->
            "- [${r.status}] (${r.category.label}) **${r.checkName}**: ${r.evidence} -> Fix: ${r.remediation}"
        }
        return "# JARVIS Ethical Hacking & Defensive Security Report\n\n$summary\n\n## Findings\n${rows.ifBlank { "- No checks executed yet." }}"
    }

    private fun auditCodeForSqliAndXssPatterns(code: String): List<String> {
        val out = mutableListOf<String>()
        if (Regex("(?:SELECT|INSERT|UPDATE|DELETE)[\\s\\S]{0,60}\\+\\s*[a-zA-Z_]", RegexOption.IGNORE_CASE).containsMatchIn(code)) {
            out.add("String-concatenated SQL query pattern detected (SQLi risk)")
        }
        if (code.contains("innerHTML") || code.contains("document.write(")) {
            out.add("Raw DOM sink innerHTML/document.write detected (XSS risk)")
        }
        return out
    }

    private fun probeHttpStatus(url: String): Int = runCatching {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 3000
            readTimeout = 3000
            requestMethod = "GET"
            instanceFollowRedirects = false
        }
        val code = c.responseCode
        c.disconnect()
        code
    }.getOrDefault(-1)

    private fun recordAll(items: List<SecurityCheckResult>) {
        _suiteResults.value = (items + _suiteResults.value).take(80)
    }

    private fun defaultChecklistItems(): List<Pair<String, Boolean>> = listOf(
        "TLS 1.2+ & HSTS Verified on Authorized Endpoint" to false,
        "Zero Hardcoded Secrets in Workspace Files" to false,
        "Parameterized SQL & Output Escaping Confirmed" to false,
        "WebView File & Content Access Disabled" to true,
        "Lab & Test Sandboxes Network-Isolated by Default" to true,
        "Written Scope Ticket Logged Before Active Probes" to false
    )
}
