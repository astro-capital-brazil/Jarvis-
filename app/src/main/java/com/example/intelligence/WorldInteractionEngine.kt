package com.example.intelligence

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.JarvisCredentialVault
import com.example.model.CreationItem
import com.example.model.PdfVaultItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID

data class CrossDeviceCommandItem(
    val id: String,
    val sourceDevice: String,
    val targetDevice: String,
    val actionCommand: String,
    val payloadJson: String,
    val status: String,
    val timestampMillis: Long
)

data class CompanionDeviceBridgeConfig(
    val webhookUrl: String = "",
    val deviceLabel: String = "Companion PC / IoT Bridge",
    val lastDispatchedAction: String = "",
    val lastDispatchStatus: String = ""
) {
    fun isConfigured(): Boolean = webhookUrl.startsWith("http://") || webhookUrl.startsWith("https://")
}

data class PendingBrowserFormAssist(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val detectedFieldLabels: List<String>,
    val proposedValues: Map<String, String>
)

/**
 * Capability 9 & System #4: Real World Interaction Engine.
 * Handles:
 *  - Assisted in-app WebPortal form inspection & user-confirmed fill/submit JS
 *  - Indexed workspace PDF/Studio asset linking
 *  - Paired Bluetooth device inspection
 *  - Opt-in HTTP Companion Computer / IoT Webhook bridge (strictly requiring user confirmation
 *    and honest error reporting if endpoint is unconfigured or offline)
 */
class WorldInteractionEngine(
    private val context: Context,
    private val httpClient: OkHttpClient = OkHttpClient()
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _bridgeConfig = MutableStateFlow(loadBridgeConfig())
    val bridgeConfig: StateFlow<CompanionDeviceBridgeConfig> = _bridgeConfig.asStateFlow()

    fun saveCompanionBridgeConfig(webhookUrl: String, deviceLabel: String = "Companion PC / IoT Bridge"): Pair<Boolean, String> {
        val cleanUrl = webhookUrl.trim()
        val cleanLabel = deviceLabel.trim().ifBlank { "Companion PC / IoT Bridge" }
        if (cleanUrl.isNotBlank() && !cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            return false to "Companion webhook URL must start with http:// or https://"
        }
        val updated = _bridgeConfig.value.copy(
            webhookUrl = cleanUrl,
            deviceLabel = cleanLabel,
            lastDispatchStatus = if (cleanUrl.isBlank()) "Cleared endpoint" else "Saved endpoint (ready on confirmation)"
        )
        _bridgeConfig.value = updated
        persistBridgeConfig(updated)
        return true to (if (cleanUrl.isBlank()) "Cleared Companion Bridge URL." else "Saved Companion Bridge endpoint: $cleanUrl")
    }

    private val credentialVault = JarvisCredentialVault(context.applicationContext)

    fun getPairingSecretPreview(): String {
        val full = credentialVault.getOrCreateCrossDeviceSharedSecret()
        return "${full.take(6)}••••${full.takeLast(4)}"
    }

    fun getFullPairingSecret(): String = credentialVault.getOrCreateCrossDeviceSharedSecret()

    fun rotatePairingSecret(): String = credentialVault.rotateCrossDeviceSharedSecret()

    fun setPairingSecret(secret: String): Boolean = credentialVault.setCrossDeviceSharedSecret(secret)

    suspend fun dispatchCompanionAction(
        actionCommand: String,
        payloadNote: String,
        confirmedByUser: Boolean,
        targetDeviceType: String = "WINDOWS_AGENT",
        fileTransferName: String? = null
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (!confirmedByUser) {
            return@withContext false to "Confirmation required before sending '$actionCommand' to external Companion/PC/IoT device."
        }
        val cfg = _bridgeConfig.value
        if (!cfg.isConfigured()) {
            return@withContext false to "Companion PC / IoT Webhook URL is not configured. Open Dashboard > Digital Twin to set your local webhook endpoint."
        }
        val now = System.currentTimeMillis()
        val nonce = UUID.randomUUID().toString()
        val bodyString = JSONObject().apply {
            put("source", "JARVIS_ANDROID")
            put("targetDevice", targetDeviceType)
            put("deviceLabel", cfg.deviceLabel)
            put("action", actionCommand.trim())
            put("note", payloadNote.trim().take(500))
            if (!fileTransferName.isNullOrBlank()) {
                put("fileName", fileTransferName)
            }
            put("nonce", nonce)
            put("timestampMillis", now)
        }.toString()

        val signature = credentialVault.signCrossDevicePayload(bodyString, now, nonce)
        val bodyJson = bodyString.toRequestBody("application/json; charset=utf-8".toMediaType())

        val req = Request.Builder()
            .url(cfg.webhookUrl)
            .addHeader("Content-Type", "application/json")
            .addHeader("X-Jarvis-Signature", signature)
            .addHeader("X-Jarvis-Timestamp", now.toString())
            .addHeader("X-Jarvis-Nonce", nonce)
            .addHeader("X-Jarvis-Device", cfg.deviceLabel)
            .post(bodyJson)
            .build()

        val result = runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    true to "Dispatched HMAC-signed '$actionCommand' to ${cfg.deviceLabel} (HTTP ${resp.code})."
                } else {
                    false to "Companion endpoint returned HTTP ${resp.code} for '$actionCommand'."
                }
            }
        }.getOrElse { err ->
            false to "Companion endpoint unreachable: ${err.localizedMessage ?: "connection error"}"
        }

        val updated = cfg.copy(
            lastDispatchedAction = actionCommand.take(80),
            lastDispatchStatus = result.second
        )
        _bridgeConfig.value = updated
        persistBridgeConfig(updated)
        result
    }

    fun verifyInboundDevicePayload(
        rawBody: String,
        timestampMillis: Long,
        nonce: String,
        signatureHex: String
    ): Boolean = credentialVault.verifyCrossDeviceSignature(rawBody, timestampMillis, nonce, signatureHex)

    @SuppressLint("MissingPermission")
    fun getPairedBluetoothDeviceNames(): List<String> {
        val adapter = runCatching { BluetoothAdapter.getDefaultAdapter() }.getOrNull() ?: return emptyList()
        val hasConnect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else true
        if (!hasConnect) return emptyList()
        return runCatching {
            adapter.bondedDevices.orEmpty().mapNotNull { dev ->
                dev.name?.takeIf { it.isNotBlank() }
            }.distinct()
        }.getOrDefault(emptyList())
    }

    fun buildWorkspaceAssetIndex(
        pdfs: List<PdfVaultItem>,
        creations: List<CreationItem>,
        installedApps: List<InstalledAppInfo>
    ): String = buildString {
        append("Workspace Index: ${pdfs.size} PDF(s), ${creations.size} Studio item(s), ${installedApps.size} installed app(s).")
        if (pdfs.isNotEmpty()) {
            append("\nRecent PDFs: ${pdfs.take(4).joinToString(", ") { it.title }}")
        }
        if (creations.isNotEmpty()) {
            append("\nRecent Studio Outputs: ${creations.take(3).joinToString(", ") { it.title }}")
        }
    }

    private fun persistBridgeConfig(cfg: CompanionDeviceBridgeConfig) {
        prefs.edit()
            .putString(KEY_WEBHOOK_URL, cfg.webhookUrl)
            .putString(KEY_DEVICE_LABEL, cfg.deviceLabel)
            .putString(KEY_LAST_ACTION, cfg.lastDispatchedAction)
            .putString(KEY_LAST_STATUS, cfg.lastDispatchStatus)
            .apply()
    }

    private fun loadBridgeConfig(): CompanionDeviceBridgeConfig {
        return CompanionDeviceBridgeConfig(
            webhookUrl = prefs.getString(KEY_WEBHOOK_URL, "").orEmpty(),
            deviceLabel = prefs.getString(KEY_DEVICE_LABEL, "Companion PC / IoT Bridge").orEmpty(),
            lastDispatchedAction = prefs.getString(KEY_LAST_ACTION, "").orEmpty(),
            lastDispatchStatus = prefs.getString(KEY_LAST_STATUS, "").orEmpty()
        )
    }

    companion object {
        private const val PREFS_NAME = "jarvis_world_bridge_store"
        private const val KEY_WEBHOOK_URL = "companion_webhook_url"
        private const val KEY_DEVICE_LABEL = "companion_device_label"
        private const val KEY_LAST_ACTION = "last_action"
        private const val KEY_LAST_STATUS = "last_status"

        /**
         * Safely inspects visible non-password text inputs inside WebPortalDialog.
         */
        fun buildBrowserFormInspectionJs(): String = """
            (function() {
              try {
                var fields = [];
                var els = document.querySelectorAll('input, textarea, select');
                for (var i = 0; i < els.length && fields.length < 15; i++) {
                  var el = els[i];
                  var type = (el.getAttribute('type') || 'text').toLowerCase();
                  if (type === 'hidden' || type === 'password' || type === 'submit' || type === 'button') continue;
                  var key = el.getAttribute('name') || el.getAttribute('id') || el.getAttribute('placeholder') || el.getAttribute('aria-label') || ('field_' + i);
                  fields.push(key.trim());
                }
                return JSON.stringify(fields);
              } catch (e) {
                return '[]';
              }
            })();
        """.trimIndent()

        /**
         * Populates matching non-password fields in WebPortalDialog WITHOUT auto-submitting.
         */
        fun buildBrowserFormFillJs(fieldValues: Map<String, String>): String {
            val jsonPairs = JSONObject(fieldValues).toString()
            return """
                (function() {
                  try {
                    var values = $jsonPairs;
                    var filled = 0;
                    var els = document.querySelectorAll('input, textarea, select');
                    for (var i = 0; i < els.length; i++) {
                      var el = els[i];
                      var type = (el.getAttribute('type') || 'text').toLowerCase();
                      if (type === 'hidden' || type === 'password' || type === 'submit' || type === 'button') continue;
                      var key = (el.getAttribute('name') || el.getAttribute('id') || el.getAttribute('placeholder') || el.getAttribute('aria-label') || ('field_' + i)).trim();
                      if (Object.prototype.hasOwnProperty.call(values, key)) {
                        el.focus();
                        el.value = values[key];
                        el.dispatchEvent(new Event('input', { bubbles: true }));
                        el.dispatchEvent(new Event('change', { bubbles: true }));
                        filled++;
                      }
                    }
                    return 'Filled ' + filled + ' field(s)';
                  } catch (e) {
                    return 'Error: ' + e;
                  }
                })();
            """.trimIndent()
        }
    }
}
