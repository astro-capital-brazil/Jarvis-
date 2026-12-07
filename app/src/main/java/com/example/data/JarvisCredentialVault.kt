package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.example.model.PortalCredential
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private const val TAG = "JarvisCredVault"
private const val KEY_ALIAS = "jarvis_portal_aes_key"
private const val PREF_FILE = "jarvis_encrypted_portals"
private const val PREF_KEY = "portals_blob"
private const val PREF_CROSS_DEVICE_SECRET = "cross_device_hmac_secret"

/**
 * Stores website / MAU portal credentials encrypted via Android Keystore AES-GCM.
 */
class JarvisCredentialVault(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)

    fun saveCredential(label: String, url: String, username: String, password: String): PortalCredential {
        val current = getAllCredentials().toMutableList()
        val existingIdx = current.indexOfFirst {
            it.label.equals(label, ignoreCase = true) ||
                (url.isNotBlank() && it.url.equals(url, ignoreCase = true))
        }
        val item = PortalCredential(
            id = if (existingIdx >= 0) current[existingIdx].id else UUID.randomUUID().toString(),
            label = label.trim(),
            url = url.trim(),
            username = username.trim(),
            password = password
        )
        if (existingIdx >= 0) current[existingIdx] = item else current.add(0, item)
        persistList(current)
        return item
    }

    fun deleteCredential(id: String) {
        val filtered = getAllCredentials().filterNot { it.id == id }
        persistList(filtered)
    }

    fun findForUrlOrLabel(query: String): PortalCredential? {
        val lower = query.lowercase()
        return getAllCredentials().firstOrNull {
            lower.contains(it.label.lowercase()) ||
                (it.url.isNotBlank() && lower.contains(it.url.lowercase().removePrefix("https://").removePrefix("http://").substringBefore("/")))
        }
    }

    fun getAllCredentials(): List<PortalCredential> {
        val rawBlob = prefs.getString(PREF_KEY, null) ?: return emptyList()
        val decrypted = decrypt(rawBlob) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(decrypted)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                PortalCredential(
                    id = obj.optString("id"),
                    label = obj.optString("label"),
                    url = obj.optString("url"),
                    username = obj.optString("username"),
                    password = obj.optString("password")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun getOrCreateCrossDeviceSharedSecret(): String {
        val stored = prefs.getString(PREF_CROSS_DEVICE_SECRET, null)?.let { decrypt(it) }
        if (!stored.isNullOrBlank()) return stored
        return rotateCrossDeviceSharedSecret()
    }

    fun rotateCrossDeviceSharedSecret(): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        val hex = bytes.joinToString("") { "%02x".format(it) }
        prefs.edit().putString(PREF_CROSS_DEVICE_SECRET, encrypt(hex)).apply()
        return hex
    }

    fun setCrossDeviceSharedSecret(rawSecret: String): Boolean {
        val clean = rawSecret.trim()
        if (clean.length < 16) return false
        prefs.edit().putString(PREF_CROSS_DEVICE_SECRET, encrypt(clean)).apply()
        return true
    }

    fun signCrossDevicePayload(
        payloadJson: String,
        timestampMillis: Long,
        nonce: String
    ): String {
        val secret = getOrCreateCrossDeviceSharedSecret()
        return computeHmacSha256(secret, "$timestampMillis.$nonce.$payloadJson")
    }

    fun verifyCrossDeviceSignature(
        payloadJson: String,
        timestampMillis: Long,
        nonce: String,
        providedSignatureHex: String,
        maxSkewMillis: Long = 5 * 60_000L,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (kotlin.math.abs(nowMillis - timestampMillis) > maxSkewMillis) return false
        val expected = signCrossDevicePayload(payloadJson, timestampMillis, nonce)
        return MessageDigest.isEqual(
            expected.toByteArray(StandardCharsets.UTF_8),
            providedSignatureHex.trim().lowercase().toByteArray(StandardCharsets.UTF_8)
        )
    }

    private fun computeHmacSha256(secret: String, data: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(data.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    private fun persistList(list: List<PortalCredential>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("label", item.label)
                put("url", item.url)
                put("username", item.username)
                put("password", item.password)
            })
        }
        val encrypted = encrypt(arr.toString())
        prefs.edit().putString(PREF_KEY, encrypted).apply()
    }

    private fun getOrCreateKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey) ?: run {
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            gen.init(spec)
            gen.generateKey()
        }
    }.onFailure {
        Log.w(TAG, "AndroidKeyStore key creation fallback", it)
    }.getOrNull()

    private fun encrypt(plainText: String): String {
        val key = getOrCreateKey()
        if (key != null) {
            runCatching {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val iv = cipher.iv
                val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
                val combined = ByteArray(1 + iv.size + cipherBytes.size)
                combined[0] = iv.size.toByte()
                System.arraycopy(iv, 0, combined, 1, iv.size)
                System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
                return "AES:" + Base64.encodeToString(combined, Base64.NO_WRAP)
            }
        }
        return "B64:" + Base64.encodeToString(plainText.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
    }

    private fun decrypt(blob: String): String? {
        if (blob.startsWith("AES:")) {
            val key = getOrCreateKey() ?: return null
            return runCatching {
                val combined = Base64.decode(blob.removePrefix("AES:"), Base64.NO_WRAP)
                val ivLen = combined[0].toInt() and 0xFF
                val iv = combined.copyOfRange(1, 1 + ivLen)
                val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
            }.getOrNull()
        }
        if (blob.startsWith("B64:")) {
            return runCatching {
                String(Base64.decode(blob.removePrefix("B64:"), Base64.NO_WRAP), StandardCharsets.UTF_8)
            }.getOrNull()
        }
        return null
    }
}
