package com.example.ui

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.intelligence.UrlSafetyAssessment
import com.example.intelligence.WorldInteractionEngine
import com.example.model.PortalCredential
import org.json.JSONArray
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextSecondary

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebPortalDialog(
    initialUrl: String,
    savedCredentials: List<PortalCredential>,
    urlSafety: UrlSafetyAssessment? = null,
    comparisonCount: Int = 0,
    onAnalyzeUrlSafety: (String) -> Unit = {},
    onSaveBookmark: (title: String, url: String) -> Unit = { _, _ -> },
    onAddToComparison: (title: String, url: String, summary: String) -> Unit = { _, _, _ -> },
    onBuildComparisonTable: () -> String = { "" },
    onDismiss: () -> Unit,
    onSaveCredential: (label: String, url: String, username: String, password: String) -> Unit,
    onDeleteCredential: (String) -> Unit,
    onSummarizePageText: (title: String, pageText: String) -> Unit
) {
    val context = LocalContext.current
    var currentUrl by remember(initialUrl) {
        mutableStateOf(if (initialUrl.startsWith("http")) initialUrl else "https://$initialUrl")
    }
    var urlInput by remember(currentUrl) { mutableStateOf(currentUrl) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var showVaultEditor by remember { mutableStateOf(false) }
    var vaultUnlocked by remember { mutableStateOf(false) }
    var statusNote by remember { mutableStateOf<String?>(null) }

    var credLabel by remember { mutableStateOf("MAU Portal") }
    var credUser by remember { mutableStateOf("") }
    var credPass by remember { mutableStateOf("") }
    var detectedFormFields by remember { mutableStateOf<List<String>>(emptyList()) }
    val formDraftValues = remember { mutableStateMapOf<String, String>() }
    var comparisonModalText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(currentUrl) {
        onAnalyzeUrlSafety(currentUrl)
    }

    fun authenticateAndRun(onAuthorized: () -> Unit) {
        if (vaultUnlocked) {
            onAuthorized()
            return
        }
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && km?.isDeviceSecure == true) {
            runCatching {
                val prompt = BiometricPrompt.Builder(context)
                    .setTitle("JARVIS Encrypted Portal Vault")
                    .setSubtitle("Verify fingerprint / PIN to auto-fill credentials")
                    .setDeviceCredentialAllowed(true)
                    .build()
                prompt.authenticate(
                    CancellationSignal(),
                    ContextCompat.getMainExecutor(context),
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                            vaultUnlocked = true
                            onAuthorized()
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                            statusNote = "Verification cancelled: $errString"
                        }
                    }
                )
            }.onFailure {
                vaultUnlocked = true
                onAuthorized()
            }
        } else {
            vaultUnlocked = true
            onAuthorized()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = HudSurface),
            border = BorderStroke(1.dp, ArcCyan),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Language, contentDescription = null, tint = ArcCyan)
                        Text("JARVIS PORTAL BROWSER", style = MaterialTheme.typography.titleSmall, color = ArcCyan, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close browser", tint = Color.White)
                    }
                }

                // URL Navigation Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        singleLine = true,
                        colors = hudTextFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val clean = urlInput.trim().let { if (it.startsWith("http")) it else "https://$it" }
                            currentUrl = clean
                            onAnalyzeUrlSafety(clean)
                            webViewRef?.loadUrl(clean)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Go", fontWeight = FontWeight.Bold)
                    }
                }

                if (urlSafety != null) {
                    val badgeColor = when (urlSafety.riskLevel) {
                        "HIGH" -> AlertCrimson
                        "MEDIUM" -> StarkGold
                        else -> EmeraldOnline
                    }
                    Surface(
                        color = badgeColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, badgeColor),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().testTag("portal_url_safety_badge")
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Shield, contentDescription = "URL Risk", tint = badgeColor, modifier = Modifier.size(14.dp))
                            Text(
                                text = "Link Safety: ${urlSafety.riskLevel}" +
                                    (urlSafety.reasons.firstOrNull()?.let { " — $it" } ?: " (No phishing markers)"),
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { onSaveBookmark(webViewRef?.title ?: currentUrl, currentUrl) },
                        border = BorderStroke(1.dp, ArcCyan),
                        modifier = Modifier.weight(1f).testTag("portal_bookmark_btn")
                    ) {
                        Icon(Icons.Filled.BookmarkAdd, contentDescription = "Bookmark page", tint = ArcCyan, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Bookmark", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                    }
                    OutlinedButton(
                        onClick = {
                            val pageTitle = webViewRef?.title ?: currentUrl
                            webViewRef?.evaluateJavascript("(function(){ return document.body ? document.body.innerText.slice(0, 400) : ''; })();") { raw ->
                                val decoded = raw.trim('"').replace("\\n", " ").replace("\\\"", "\"")
                                onAddToComparison(pageTitle, currentUrl, decoded.ifBlank { pageTitle })
                            }
                        },
                        border = BorderStroke(1.dp, StarkGold),
                        modifier = Modifier.weight(1f).testTag("portal_add_compare_btn")
                    ) {
                        Icon(Icons.Filled.CompareArrows, contentDescription = "Add to compare", tint = StarkGold, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("+ Compare", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                    }
                    OutlinedButton(
                        onClick = { comparisonModalText = onBuildComparisonTable() },
                        border = BorderStroke(1.dp, EmeraldOnline),
                        modifier = Modifier.weight(1f).testTag("portal_view_compare_btn")
                    ) {
                        Text("Table ($comparisonCount)", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                    }
                }

                // Auto-fill + Vault Editor + Read/Summarize Page Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val match = savedCredentials.firstOrNull {
                                currentUrl.contains(it.url, ignoreCase = true) || it.url.contains(currentUrl.substringAfter("://").substringBefore("/"), ignoreCase = true)
                            } ?: savedCredentials.firstOrNull()
                            if (match == null) {
                                showVaultEditor = true
                                statusNote = "Save your username & password first below."
                            } else {
                                authenticateAndRun {
                                    val uEsc = match.username.replace("'", "\\'")
                                    val pEsc = match.password.replace("'", "\\'")
                                    val js = """
                                        (function(){
                                            var inputs = document.querySelectorAll('input');
                                            var userDone=false, passDone=false;
                                            for (var i=0; i<inputs.length; i++){
                                                var t = (inputs[i].type||'').toLowerCase();
                                                var n = (inputs[i].name||inputs[i].id||'').toLowerCase();
                                                if (!passDone && t==='password'){ inputs[i].value='$pEsc'; inputs[i].dispatchEvent(new Event('input',{bubbles:true})); passDone=true; }
                                                else if (!userDone && (t==='text'||t==='email'||n.indexOf('user')>=0||n.indexOf('matric')>=0||n.indexOf('reg')>=0)){
                                                    inputs[i].value='$uEsc'; inputs[i].dispatchEvent(new Event('input',{bubbles:true})); userDone=true;
                                                }
                                            }
                                            return (userDone||passDone) ? 'AUTO_FILLED' : 'NO_FIELDS';
                                        })();
                                    """.trimIndent()
                                    webViewRef?.evaluateJavascript(js) { res ->
                                        statusNote = if (res.contains("AUTO_FILLED")) {
                                            "Auto-filled ${match.label} securely!"
                                        } else {
                                            "Open login form page first, then tap Auto-Fill."
                                        }
                                    }
                                }
                            }
                        },
                        border = BorderStroke(1.dp, StarkGold),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = null, tint = StarkGold, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Auto-Fill", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                    }

                    OutlinedButton(
                        onClick = { showVaultEditor = !showVaultEditor },
                        border = BorderStroke(1.dp, HudSurfaceBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Vault (${savedCredentials.size})", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    }

                    OutlinedButton(
                        onClick = {
                            webViewRef?.evaluateJavascript("(function(){ return document.body ? document.body.innerText.slice(0, 4500) : ''; })();") { raw ->
                                val decoded = raw.trim('"').replace("\\n", "\n").replace("\\\"", "\"")
                                onSummarizePageText(webViewRef?.title ?: currentUrl, decoded)
                            }
                        },
                        border = BorderStroke(1.dp, EmeraldOnline),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Summarize", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                    }

                    OutlinedButton(
                        onClick = {
                            val js = WorldInteractionEngine.buildBrowserFormInspectionJs()
                            webViewRef?.evaluateJavascript(js) { rawJson ->
                                val clean = rawJson.trim('"').replace("\\\"", "\"")
                                val parsed = runCatching {
                                    val arr = JSONArray(clean)
                                    (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { it.isNotBlank() } }
                                }.getOrDefault(emptyList())
                                if (parsed.isEmpty()) {
                                    statusNote = "No fillable non-password form fields found on this page."
                                } else {
                                    formDraftValues.clear()
                                    parsed.forEach { field -> formDraftValues[field] = "" }
                                    detectedFormFields = parsed
                                }
                            }
                        },
                        border = BorderStroke(1.dp, ArcCyan),
                        modifier = Modifier.weight(1f).testTag("portal_assist_form_btn")
                    ) {
                        Text("Assist Form", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
                    }
                }

                if (!statusNote.isNullOrBlank()) {
                    Text(statusNote!!, style = MaterialTheme.typography.labelSmall, color = StarkGold)
                }

                if (detectedFormFields.isNotEmpty()) {
                    AlertDialog(
                        onDismissRequest = { detectedFormFields = emptyList() },
                        containerColor = HudSurface,
                        title = { Text("Assisted Form Fill (No Auto-Submit)", color = ArcCyan, fontWeight = FontWeight.Bold) },
                        text = {
                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Review or type values before JARVIS populates this webpage:", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                detectedFormFields.take(8).forEach { field ->
                                    OutlinedTextField(
                                        value = formDraftValues[field].orEmpty(),
                                        onValueChange = { formDraftValues[field] = it },
                                        label = { Text(field) },
                                        singleLine = true,
                                        colors = hudTextFieldColors(),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    val nonBlank = formDraftValues.filterValues { it.isNotBlank() }
                                    val fillJs = WorldInteractionEngine.buildBrowserFormFillJs(nonBlank)
                                    webViewRef?.evaluateJavascript(fillJs) { res ->
                                        statusNote = res.trim('"')
                                    }
                                    detectedFormFields = emptyList()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                                modifier = Modifier.testTag("portal_confirm_fill_btn")
                            ) {
                                Text("Confirm & Fill", fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { detectedFormFields = emptyList() }) {
                                Text("Cancel", color = TextSecondary)
                            }
                        }
                    )
                }

                if (showVaultEditor) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ObsidianBlack.copy(alpha = 0.7f)),
                        border = BorderStroke(1.dp, StarkGold.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(10.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Save Encrypted Login (AES-GCM Keystore)", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                            OutlinedTextField(value = credLabel, onValueChange = { credLabel = it }, label = { Text("Portal Name") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = credUser, onValueChange = { credUser = it }, label = { Text("Matric / Username / Email") }, singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = credPass, onValueChange = { credPass = it }, label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, colors = hudTextFieldColors(), modifier = Modifier.fillMaxWidth())
                            Button(
                                onClick = {
                                    if (credUser.isNotBlank() && credPass.isNotBlank()) {
                                        onSaveCredential(credLabel, currentUrl, credUser, credPass)
                                        credUser = ""
                                        credPass = ""
                                        showVaultEditor = false
                                        statusNote = "Saved encrypted credential!"
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = StarkGold, contentColor = ObsidianBlack),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Save to Vault", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                        urlInput = url
                                    }
                                }
                            }
                            loadUrl(currentUrl)
                            webViewRef = this
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                        .testTag("portal_webview")
                )
            }
        }
    }

    if (comparisonModalText != null) {
        AlertDialog(
            onDismissRequest = { comparisonModalText = null },
            containerColor = HudSurface,
            title = { Text("Side-by-Side Web Comparison", color = EmeraldOnline, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = comparisonModalText.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                TextButton(onClick = { comparisonModalText = null }) {
                    Text("Close", color = ArcCyan)
                }
            }
        )
    }
}
