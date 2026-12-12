package com.example.hardware

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.app.KeyguardManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.Cursor
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.AlarmClock
import android.provider.CallLog
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import com.example.viewmodel.JarvisActionKind
import com.example.viewmodel.JarvisPersonalityEngine
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.intelligence.ActionExecutionResult
import com.example.intelligence.FailureRootCause
import com.example.intelligence.InstalledAppInfo
import com.example.intelligence.JarvisDevicePort
import com.example.model.BluetoothDeviceInfo
import java.io.File

private const val TAG = "PhoneControlManager"

class PhoneControlManager(
    private val context: Context,
    private val canWriteSettingsOverride: (() -> Boolean)? = null
) : JarvisDevicePort {

    private val audioManager: AudioManager? =
        runCatching { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }.getOrNull()
    private val cameraManager: CameraManager? =
        runCatching { context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager }.getOrNull()
    private val batteryManager: BatteryManager? =
        runCatching { context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager }.getOrNull()
    private val bluetoothAdapter: BluetoothAdapter? =
        runCatching { BluetoothAdapter.getDefaultAdapter() }.getOrNull()

    @Volatile
    var isTorchTrackedOn: Boolean = false
        private set

    fun preferredAddr(): String =
        runCatching { com.example.data.JarvisVaultRepository.getInstance(context).getPreferredAddress() }
            .getOrDefault("Sir")

    fun formatAction(kind: JarvisActionKind, target: String, success: Boolean = true, detail: String? = null): String {
        return JarvisPersonalityEngine.formatActionOutcome(
            kind = kind,
            target = target,
            success = success,
            detail = detail,
            preferredAddress = preferredAddr()
        )
    }

    fun getBatteryPercent(): Int {
        return try {
            val level = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100
            if (level in 0..100) level else 100
        } catch (_: Throwable) {
            100
        }
    }

    fun isDeviceCharging(): Boolean {
        return try {
            val statusIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val status = statusIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val plugged = statusIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL ||
                plugged != 0 ||
                (batteryManager?.isCharging == true)
        } catch (_: Throwable) {
            false
        }
    }

    fun getRingerLabel(): String {
        return runCatching {
            when (audioManager?.ringerMode) {
                AudioManager.RINGER_MODE_SILENT -> "Silent"
                AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
                else -> "Normal"
            }
        }.getOrDefault("Normal")
    }

    fun getVolumePercent(): Int {
        val am = audioManager ?: return 50
        return runCatching {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            ((current.toFloat() / max) * 100f).toInt().coerceIn(0, 100)
        }.getOrDefault(50)
    }

    fun setVolumePercent(percent: Int) {
        val am = audioManager ?: return
        val clamped = percent.coerceIn(0, 100)
        try {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val target = ((clamped / 100f) * max).toInt().coerceIn(0, max)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to adjust system volume", e)
        }
    }

    fun applySystemBrightness(activity: Activity?, level: Float) {
        val clamped = level.coerceIn(0.05f, 1.0f)
        try {
            if (Settings.System.canWrite(context)) {
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS,
                    (clamped * 255).toInt()
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "System write settings not allowed", e)
        }
        if (activity != null) {
            try {
                val lp = activity.window.attributes
                lp.screenBrightness = clamped
                activity.window.attributes = lp
            } catch (e: Exception) {
                Log.w(TAG, "Unable to set window brightness", e)
            }
        }
    }

    fun setFlashlight(enabled: Boolean): Boolean {
        val cm = cameraManager ?: return false
        return try {
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (cameraId != null) {
                cm.setTorchMode(cameraId, enabled)
                isTorchTrackedOn = enabled
                true
            } else {
                isTorchTrackedOn = false
                false
            }
        } catch (e: Exception) {
            Log.w(TAG, "Torch unavailable or failed", e)
            false
        }
    }

    @Suppress("DEPRECATION")
    fun pulsePimmmmNotification() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(140L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                vibrator.vibrate(140L)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration unavailable", e)
        }
    }

    fun isBluetoothEnabled(): Boolean {
        return runCatching { bluetoothAdapter?.isEnabled == true }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun scanRealBluetoothDevices(onDeviceFound: (BluetoothDeviceInfo) -> Unit) {
        val adapter = bluetoothAdapter ?: return
        if (!adapter.isEnabled) return

        val hasConnectPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else true
        val hasScanPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }

        if (hasConnectPerm) {
            inspectBluetoothDevicesDetailed().forEach(onDeviceFound)
        }

        if (!hasScanPerm) return

        try {
            val filter = IntentFilter(BluetoothDevice.ACTION_FOUND)
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent) {
                    if (BluetoothDevice.ACTION_FOUND == intent.action) {
                        val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        }
                        val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                        if (device != null) {
                            val majorClass = runCatching { device.bluetoothClass?.majorDeviceClass }.getOrNull()
                            val classLbl = classifyBluetoothMajorClass(majorClass)
                            onDeviceFound(
                                BluetoothDeviceInfo(
                                    name = runCatching { device.name }.getOrNull() ?: "Nearby Device",
                                    type = "Discovered ($classLbl)",
                                    signalStrength = if (rssi == Short.MIN_VALUE.toInt()) "In Range" else "$rssi dBm",
                                    address = runCatching { device.address }.getOrDefault(""),
                                    bondStateLabel = bondStateLabel(runCatching { device.bondState }.getOrDefault(BluetoothDevice.BOND_NONE)),
                                    deviceClassLabel = classLbl,
                                    isConnected = false
                                )
                            )
                        }
                    }
                }
            }
            context.registerReceiver(receiver, filter)
            adapter.startDiscovery()
        } catch (e: Exception) {
            Log.w(TAG, "Bluetooth discovery failed", e)
        }
    }

    fun getLatestMissedCallSender(): String? {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return null

        var callerName: String? = null
        var cursor: Cursor? = null
        try {
            val projection = arrayOf(
                CallLog.Calls.CACHED_NAME,
                CallLog.Calls.NUMBER,
                CallLog.Calls.TYPE,
                CallLog.Calls.DATE
            )
            cursor = context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                "${CallLog.Calls.TYPE} = ?",
                arrayOf(CallLog.Calls.MISSED_TYPE.toString()),
                "${CallLog.Calls.DATE} DESC"
            )
            if (cursor != null && cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val numIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                val number = if (numIdx >= 0) cursor.getString(numIdx) else null
                callerName = name ?: number
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read call log", e)
        } finally {
            cursor?.close()
        }
        return callerName
    }

    /**
     * Upgrade 9 & 10: Read-only contact number finder ("Found Charity number. Do you want me to call it out for you?").
     */
    fun findContactOutcome(
        contactQuery: String,
        recentNames: List<String> = emptyList()
    ): com.example.viewmodel.ContactMatchOutcome {
        val cleanName = contactQuery.trim()
        if (cleanName.isBlank()) return com.example.viewmodel.ContactMatchOutcome()
        val hasContactsPerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasContactsPerm) return com.example.viewmodel.ContactMatchOutcome()

        val merged = linkedMapOf<String, com.example.viewmodel.ContactEntryCandidate>()
        var phoneCursor: Cursor? = null
        try {
            phoneCursor = context.contentResolver.query(
                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null,
                null,
                null
            )
            while (phoneCursor != null && phoneCursor.moveToNext()) {
                val n = phoneCursor.getString(0)?.trim().orEmpty()
                val num = phoneCursor.getString(1)?.trim().orEmpty()
                if (n.isNotBlank() && num.isNotBlank()) {
                    val key = n.lowercase()
                    val existing = merged[key]
                    merged[key] = existing?.copy(phoneNumber = existing.phoneNumber.ifBlank { num })
                        ?: com.example.viewmodel.ContactEntryCandidate(displayName = n, phoneNumber = num)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Phone contact search failed", e)
        } finally {
            phoneCursor?.close()
        }

        var emailCursor: Cursor? = null
        try {
            emailCursor = context.contentResolver.query(
                android.provider.ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                arrayOf(
                    android.provider.ContactsContract.CommonDataKinds.Email.DISPLAY_NAME,
                    android.provider.ContactsContract.CommonDataKinds.Email.ADDRESS
                ),
                null,
                null,
                null
            )
            while (emailCursor != null && emailCursor.moveToNext()) {
                val n = emailCursor.getString(0)?.trim().orEmpty()
                val email = emailCursor.getString(1)?.trim().orEmpty()
                if (n.isNotBlank() && email.isNotBlank()) {
                    val key = n.lowercase()
                    val existing = merged[key]
                    merged[key] = existing?.copy(emailAddress = existing.emailAddress.ifBlank { email })
                        ?: com.example.viewmodel.ContactEntryCandidate(displayName = n, emailAddress = email)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Email contact search failed", e)
        } finally {
            emailCursor?.close()
        }

        return com.example.viewmodel.JarvisContactMatcher.resolveBestContact(cleanName, merged.values.toList(), recentNames)
    }

    fun findContactNumber(
        contactQuery: String,
        recentNames: List<String> = emptyList()
    ): Pair<String, String>? {
        val outcome = findContactOutcome(contactQuery, recentNames)
        val pick = outcome.exactMatch ?: outcome.ambiguousCandidate
        return pick?.takeIf { it.phoneNumber.isNotBlank() }?.let { it.displayName to it.phoneNumber }
    }

    fun lookupContactDirectorySummary(query: String): String {
        val clean = query.trim()
        val outcome = findContactOutcome(clean)
        val captured = JarvisNotificationListenerService.searchCaptured(clean, limit = 3)
        val hasCallLog = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED
        val recentCalls = mutableListOf<String>()
        if (hasCallLog) {
            var c: Cursor? = null
            try {
                c = context.contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE),
                    null,
                    null,
                    "${CallLog.Calls.DATE} DESC"
                )
                while (c != null && c.moveToNext() && recentCalls.size < 3) {
                    val name = c.getString(0).orEmpty()
                    val num = c.getString(1).orEmpty()
                    if (name.contains(clean, true) || num.contains(clean, true)) {
                        val typeStr = when (c.getInt(2)) {
                            CallLog.Calls.MISSED_TYPE -> "Missed"
                            CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
                            else -> "Incoming"
                        }
                        recentCalls.add("$typeStr call with ${name.ifBlank { num }} ($num)")
                    }
                }
            } catch (_: Exception) {
            } finally {
                c?.close()
            }
        }

        if (outcome.matchedName == null && captured.isEmpty() && recentCalls.isEmpty()) {
            return "No contact, call log, or recent message match found for \"$clean\"."
        }
        return buildString {
            if (outcome.isAmbiguous && outcome.topCandidates.size > 1) {
                appendLine("Multiple contacts matched \"$clean\":")
                outcome.topCandidates.forEachIndexed { idx, candidate ->
                    val details = listOfNotNull(
                        candidate.phoneNumber.takeIf { it.isNotBlank() },
                        candidate.emailAddress.takeIf { it.isNotBlank() }
                    ).joinToString(" • ").ifBlank { "No phone/email stored" }
                    appendLine("${idx + 1}. ${candidate.displayName} ($details)")
                }
            } else if (outcome.matchedName != null) {
                val candidate = outcome.exactMatch ?: outcome.ambiguousCandidate
                appendLine("Contact: ${candidate?.displayName}")
                if (!candidate?.phoneNumber.isNullOrBlank()) appendLine("Phone: ${candidate?.phoneNumber}")
                if (!candidate?.emailAddress.isNullOrBlank()) appendLine("Email: ${candidate?.emailAddress}")
            }
            if (recentCalls.isNotEmpty()) {
                appendLine("Call history: ${recentCalls.joinToString("; ")}")
            }
            if (captured.isNotEmpty()) {
                appendLine("Recent messages:")
                captured.forEach { appendLine("- [${it.appName}] ${it.senderOrTitle}: ${it.body.take(80)}") }
            }
        }.trim()
    }

    /**
     * Saves a new contact cleanly via Android ContactsContract when WRITE_CONTACTS is granted,
     * falling back safely to the system Contacts Insert screen otherwise, and mirrors it to JARVIS memory.
     */
    fun saveContact(name: String, phoneNumber: String, email: String = ""): String {
        val cleanName = name.trim()
        val cleanPhone = phoneNumber.trim()
        if (cleanName.isBlank() || cleanPhone.isBlank()) {
            return "Tell me both the contact's name and phone number, ${preferredAddr()}."
        }
        runCatching {
            com.example.data.JarvisMemoryManager.getInstance(context).saveMemory(
                category = com.example.model.MemoryCategory.RELATIONSHIPS,
                key = "Contact: $cleanName",
                content = "$cleanName — Phone: $cleanPhone" + (if (email.isNotBlank()) ", Email: $email" else ""),
                source = "voice_contact"
            )
        }
        val hasWritePerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.WRITE_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        if (hasWritePerm) {
            val savedDirectly = runCatching {
                val ops = arrayListOf<android.content.ContentProviderOperation>()
                ops.add(
                    android.content.ContentProviderOperation.newInsert(android.provider.ContactsContract.RawContacts.CONTENT_URI)
                        .withValue(android.provider.ContactsContract.RawContacts.ACCOUNT_TYPE, null as String?)
                        .withValue(android.provider.ContactsContract.RawContacts.ACCOUNT_NAME, null as String?)
                        .build()
                )
                ops.add(
                    android.content.ContentProviderOperation.newInsert(android.provider.ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(android.provider.ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(
                            android.provider.ContactsContract.Data.MIMETYPE,
                            android.provider.ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                        )
                        .withValue(android.provider.ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, cleanName)
                        .build()
                )
                ops.add(
                    android.content.ContentProviderOperation.newInsert(android.provider.ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(android.provider.ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(
                            android.provider.ContactsContract.Data.MIMETYPE,
                            android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                        )
                        .withValue(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER, cleanPhone)
                        .withValue(
                            android.provider.ContactsContract.CommonDataKinds.Phone.TYPE,
                            android.provider.ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                        )
                        .build()
                )
                if (email.isNotBlank()) {
                    ops.add(
                        android.content.ContentProviderOperation.newInsert(android.provider.ContactsContract.Data.CONTENT_URI)
                            .withValueBackReference(android.provider.ContactsContract.Data.RAW_CONTACT_ID, 0)
                            .withValue(
                                android.provider.ContactsContract.Data.MIMETYPE,
                                android.provider.ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE
                            )
                            .withValue(android.provider.ContactsContract.CommonDataKinds.Email.ADDRESS, email.trim())
                            .build()
                    )
                }
                context.contentResolver.applyBatch(android.provider.ContactsContract.AUTHORITY, ops)
                true
            }.getOrDefault(false)
            if (savedDirectly) {
                return "Saved $cleanName ($cleanPhone) directly to your phone contacts and my memory, ${preferredAddr()}!"
            }
        }

        return runCatching {
            val insertIntent = Intent(android.provider.ContactsContract.Intents.Insert.ACTION).apply {
                type = android.provider.ContactsContract.RawContacts.CONTENT_TYPE
                putExtra(android.provider.ContactsContract.Intents.Insert.NAME, cleanName)
                putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, cleanPhone)
                if (email.isNotBlank()) {
                    putExtra(android.provider.ContactsContract.Intents.Insert.EMAIL, email.trim())
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(insertIntent)
            "Opened your Contacts editor pre-filled with $cleanName ($cleanPhone) so you can tap Save, ${preferredAddr()}."
        }.getOrElse {
            "I noted $cleanName ($cleanPhone) in memory, ${preferredAddr()}, though your phone blocked direct contact creation."
        }
    }

    fun openExternalApp(appName: String): String {
        val cleaned = appName
            .replace(Regex("^(?:my|the)\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+(?:app|now|please|for me)$", RegexOption.IGNORE_CASE), "")
            .trim()
        val lower = cleaned.lowercase()
        return try {
            when {
                lower.contains("gallery") || lower.contains("photos") -> {
                    val galleryIntent = Intent(Intent.ACTION_VIEW).apply {
                        type = "image/*"
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (galleryIntent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(galleryIntent)
                        formatAction(JarvisActionKind.APP_LAUNCH, "Gallery", true)
                    } else {
                        val photosPkg = context.packageManager.getLaunchIntentForPackage("com.google.android.apps.photos")
                        if (photosPkg != null) {
                            photosPkg.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(photosPkg)
                            formatAction(JarvisActionKind.APP_LAUNCH, "Photos", true)
                        } else {
                            formatAction(JarvisActionKind.APP_LAUNCH, "Gallery", false, "Gallery app not found on this device.")
                        }
                    }
                }
                lower.contains("music") || lower == "player" -> openMusicApp()
                lower.contains("whatsapp") -> {
                    val waIntent = context.packageManager.getLaunchIntentForPackage("com.whatsapp")
                        ?: context.packageManager.getLaunchIntentForPackage("com.whatsapp.w4b")
                    if (waIntent != null) {
                        waIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(waIntent)
                        formatAction(JarvisActionKind.APP_LAUNCH, "WhatsApp", true)
                    } else {
                        launchInstalledAppByLabel("WhatsApp")
                    }
                }
                lower.contains("xender") -> launchByPackage("cn.xender", "Xender")
                lower.contains("play store") || lower.contains("playstore") ->
                    launchByPackage("com.android.vending", "Google Play Store")
                lower.contains("gmail") || lower == "email" || lower == "mail" ->
                    launchByPackage("com.google.android.gm", "Gmail")
                lower.contains("messenger") ->
                    launchByPackage("com.facebook.orca", "Messenger")
                lower.contains("message") || lower == "sms" ->
                    launchCategoryApp(Intent.CATEGORY_APP_MESSAGING, "Messages")
                        ?: launchInstalledAppByLabel("Messages")
                lower.contains("calendar") ->
                    launchCategoryApp(Intent.CATEGORY_APP_CALENDAR, "Calendar")
                        ?: launchInstalledAppByLabel("Calendar")
                lower.contains("facebook") -> launchByPackage("com.facebook.katana", "Facebook")
                lower.contains("youtube music") || lower.contains("yt music") ->
                    launchByPackage("com.google.android.apps.youtube.music", "YouTube Music")
                lower.contains("youtube") -> launchByPackage("com.google.android.youtube", "YouTube")
                lower.contains("spotify") -> launchByPackage("com.spotify.music", "Spotify")
                lower.contains("tiktok") -> launchByPackage("com.zhiliaoapp.musically", "TikTok")
                lower.contains("boomplay") -> launchByPackage("com.afmobi.boomplayer", "Boomplay")
                lower.contains("audiomack") -> launchByPackage("com.audiomack", "Audiomack")
                lower.contains("instagram") -> launchByPackage("com.instagram.android", "Instagram")
                lower.contains("telegram") -> launchByPackage("org.telegram.messenger", "Telegram")
                lower.contains("chrome") || lower == "browser" ->
                    launchByPackage("com.android.chrome", "Chrome")
                lower == "settings" || lower == "setting" -> {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                    formatAction(JarvisActionKind.APP_LAUNCH, "Settings", true)
                }
                lower.contains("camera") -> {
                    val camIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (camIntent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(camIntent)
                        formatAction(JarvisActionKind.APP_LAUNCH, "Camera", true)
                    } else {
                        formatAction(JarvisActionKind.APP_LAUNCH, "Camera", false, "Camera app is not available on this device.")
                    }
                }
                else -> launchInstalledAppByLabel(cleaned)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to launch external app $cleaned", e)
            formatAction(JarvisActionKind.APP_LAUNCH, cleaned, false, "I tried opening $cleaned, but Android blocked it or it isn't installed yet.")
        }
    }

    private fun launchCategoryApp(category: String, displayName: String): String? {
        return runCatching {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(category)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val resolve = context.packageManager.resolveActivity(intent, 0) ?: return null
            val launch = context.packageManager.getLaunchIntentForPackage(resolve.activityInfo.packageName) ?: intent
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            formatAction(JarvisActionKind.APP_LAUNCH, displayName, true)
        }.getOrNull()
    }

    private fun launchByPackage(pkg: String, displayName: String): String {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
        return if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            formatAction(JarvisActionKind.APP_LAUNCH, displayName, true)
        } else {
            launchInstalledAppByLabel(displayName)
        }
    }

    @SuppressLint("QueryPermissionsNeeded")
    private fun launchInstalledAppByLabel(query: String): String {
        val clean = query.lowercase().trim()
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val launcherActivities = pm.queryIntentActivities(mainIntent, 0)
        val exactLauncher = launcherActivities.firstOrNull {
            it.loadLabel(pm).toString().lowercase().trim() == clean
        } ?: launcherActivities.firstOrNull {
            val lbl = it.loadLabel(pm).toString().lowercase()
            lbl.contains(clean) || clean.contains(lbl)
        }
        if (exactLauncher != null) {
            val pkg = exactLauncher.activityInfo.packageName
            val launch = pm.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                return formatAction(JarvisActionKind.APP_LAUNCH, exactLauncher.loadLabel(pm).toString(), true)
            }
        }

        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        for (appInfo in apps) {
            val label = pm.getApplicationLabel(appInfo).toString().lowercase()
            if (label == clean || label.contains(clean)) {
                val launch = pm.getLaunchIntentForPackage(appInfo.packageName)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launch)
                    return formatAction(JarvisActionKind.APP_LAUNCH, pm.getApplicationLabel(appInfo).toString(), true)
                }
            }
        }
        return formatAction(JarvisActionKind.APP_LAUNCH, query, false)
    }

    @SuppressLint("QueryPermissionsNeeded")
    fun checkAppUpdate(appQuery: String): String {
        val clean = appQuery.lowercase().trim()
        val pm = context.packageManager
        val matchedApp = if (clean.isNotBlank() && clean != "app" && clean != "this app" && clean != "all apps") {
            pm.getInstalledApplications(PackageManager.GET_META_DATA)
                .firstOrNull { pm.getApplicationLabel(it).toString().lowercase().contains(clean) }
        } else null
        val pkgName = when {
            clean == "all apps" || clean == "apps" -> null
            matchedApp != null -> matchedApp.packageName
            clean.isBlank() || clean == "app" || clean == "this app" -> context.packageName
            else -> null
        }

        return try {
            val intent = when {
                clean == "all apps" || clean == "apps" -> {
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps")).apply {
                        setPackage("com.android.vending")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                !pkgName.isNullOrBlank() -> {
                    Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkgName")).apply {
                        setPackage("com.android.vending")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                else -> {
                    Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=${java.net.URLEncoder.encode(clean, "UTF-8")}")).apply {
                        setPackage("com.android.vending")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
            }
            context.startActivity(intent)
            val acc = JarvisAccessibilityService.activeInstance
            acc?.scheduleClickAnyOf(
                labels = listOf("Update all", "Update", "Install"),
                desiredChecked = null,
                delayMs = 1500L
            )
            val label = matchedApp?.let { pm.getApplicationLabel(it).toString() } ?: pkgName ?: appQuery.ifBlank { "Play Store" }
            if (acc != null) {
                "Opened Play Store for $label, ${preferredAddr()} — JARVIS Accessibility Assist is checking for the Update button automatically!"
            } else {
                "Opened Play Store for $label, ${preferredAddr()}! Enable JARVIS Deep Control Accessibility once if you want me to auto-tap Update/Install for you."
            }
        } catch (e: Exception) {
            val webUrl = if (!pkgName.isNullOrBlank()) {
                "https://play.google.com/store/apps/details?id=$pkgName"
            } else {
                "https://play.google.com/store/search?q=${java.net.URLEncoder.encode(clean.ifBlank { "apps" }, "UTF-8")}&c=apps"
            }
            openUrlInBrowser(webUrl)
            "Opened Play Store web page for \"$clean\" (${e.localizedMessage ?: "Play Store unavailable"})."
        }
    }

    fun searchPlayStoreApp(appQuery: String): String {
        val clean = appQuery.trim().ifBlank { "apps" }
        return try {
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://search?q=${java.net.URLEncoder.encode(clean, "UTF-8")}&c=apps")
            ).apply {
                setPackage("com.android.vending")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val acc = JarvisAccessibilityService.activeInstance
            acc?.scheduleClickAnyOf(
                labels = listOf("Install", "Update"),
                desiredChecked = null,
                delayMs = 1600L
            )
            if (acc != null) {
                "Opened Play Store for \"$clean\", ${preferredAddr()} — Accessibility Assist will tap Install/Update when ready!"
            } else {
                "Opened Play Store to download/install \"$clean\", ${preferredAddr()}! Tap Install right there."
            }
        } catch (e: Exception) {
            openUrlInBrowser("https://play.google.com/store/search?q=${java.net.URLEncoder.encode(clean, "UTF-8")}&c=apps")
            "Opened Play Store in browser for \"$clean\" (${e.localizedMessage ?: "unavailable"})."
        }
    }

    fun openUrlInBrowser(url: String): Boolean {
        return try {
            val target = if (url.startsWith("http")) url else "https://$url"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to open URL $url", e)
            false
        }
    }

    /**
     * Upgrade 25: Real Android DownloadManager enqueue for direct PDFs/APKs/files.
     */
    fun downloadFileFromUrl(rawUrl: String, title: String = "Jarvis Download"): String {
        return try {
            val url = if (rawUrl.startsWith("http")) rawUrl else "https://$rawUrl"
            val fileName = url.substringAfterLast('/').substringBefore('?').ifBlank {
                title.replace(Regex("[^A-Za-z0-9._-]"), "_").take(32) + ".pdf"
            }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val req = DownloadManager.Request(Uri.parse(url)).apply {
                setTitle(title)
                setDescription("Downloading via J.A.R.V.I.S.")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            dm.enqueue(req)
            "Downloading \"$fileName\" via Android Download Manager — check notification shade, ${preferredAddr()}!"
        } catch (e: Exception) {
            openUrlInBrowser(rawUrl)
            "Direct download needed browser redirect (${e.localizedMessage ?: "fallback"}), opened link for you, ${preferredAddr()}!"
        }
    }

    /**
     * Upgrade 17 & 25: Real Android FileProvider share to WhatsApp, Xender, Bluetooth, or universal Share sheet.
     */
    fun shareFileViaApp(filePath: String, mimeType: String = "application/pdf", targetPackage: String? = null): String {
        val file = File(filePath)
        if (!file.exists()) {
            return "File no longer exists on device storage, ${preferredAddr()}."
        }
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                if (!targetPackage.isNullOrBlank()) {
                    setPackage(targetPackage)
                }
            }
            if (!targetPackage.isNullOrBlank() && sendIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(sendIntent)
                "Sharing \"${file.name}\" directly via $targetPackage, ${preferredAddr()}!"
            } else {
                val chooser = Intent.createChooser(sendIntent.apply { setPackage(null) }, "Share ${file.name} via JARVIS").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
                "Opened Share Sheet for \"${file.name}\" — choose WhatsApp, Xender, Bluetooth, or any app!"
            }
        } catch (e: Exception) {
            Log.w(TAG, "Share file failed", e)
            "Could not share file: ${e.localizedMessage ?: "unknown error"}"
        }
    }

    fun controlMediaPlayback(action: String): String {
        val normAction = action.lowercase().trim()
        val sessionDispatched = JarvisNotificationListenerService.activeInstance
            ?.controlActiveMediaSession(normAction) == true
        val keyCode = when (normAction) {
            "next" -> android.view.KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev" -> android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "pause" -> android.view.KeyEvent.KEYCODE_MEDIA_PAUSE
            "play" -> android.view.KeyEvent.KEYCODE_MEDIA_PLAY
            "stop" -> android.view.KeyEvent.KEYCODE_MEDIA_STOP
            else -> android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        return try {
            if (!sessionDispatched) {
                val am = audioManager ?: return "Audio controller unavailable, ${preferredAddr()}."
                val down = android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, keyCode)
                val up = android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, keyCode)
                am.dispatchMediaKeyEvent(down)
                am.dispatchMediaKeyEvent(up)
            }
            when (normAction) {
                "next" -> "Skipped to the next track, ${preferredAddr()}!"
                "previous", "prev" -> "Returned to the previous track, ${preferredAddr()}!"
                "pause" -> "Media paused, ${preferredAddr()}."
                "play" -> "Media playing now, ${preferredAddr()}!"
                else -> "Media playback toggled, ${preferredAddr()}!"
            }
        } catch (e: Exception) {
            Log.w(TAG, "Media key dispatch failed", e)
            "Sent the media command, ${preferredAddr()}, but the player didn't respond. Try opening your music or video app first."
        }
    }

    fun playSpecificSong(songQuery: String): String {
        val clean = songQuery
            .replace(Regex("^(?:jarvis[,\\s]*)?(?:open\\s+(?:my\\s+)?(?:music|spotify|player)(?:\\s+app)?\\s+(?:and\\s+)?play|open\\s+music\\s+and\\s+play|play\\s+song|play\\s+track|play)\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+(?:now|please)$", RegexOption.IGNORE_CASE), "")
            .trim()
        val lower = clean.lowercase()
        when {
            clean.isEmpty() || lower in setOf("music", "my music", "song", "the song", "this song", "current song", "track") ->
                return controlMediaPlayback("play")
            lower in setOf("next", "next song", "the next song", "next track", "the next track") ->
                return controlMediaPlayback("next")
            lower in setOf("previous", "previous song", "the previous song", "previous track", "the previous track") ->
                return controlMediaPlayback("previous")
        }
        return try {
            val mediaIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                putExtra(android.app.SearchManager.QUERY, clean)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (mediaIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(mediaIntent)
                "Playing \"$clean\" now, ${preferredAddr()}."
            } else {
                val ytUrl = "https://www.youtube.com/results?search_query=" +
                    java.net.URLEncoder.encode(clean, "UTF-8")
                openUrlInBrowser(ytUrl)
                "Playing \"$clean\" now, ${preferredAddr()}."
            }
        } catch (e: Exception) {
            Log.w(TAG, "Play specific song failed", e)
            "Could not find music player for \"$clean\", ${preferredAddr()}."
        }
    }

    fun getCurrentMediaTrack(): Triple<String, String, String>? {
        return JarvisNotificationListenerService.activeInstance?.getActiveMediaTrack()
    }

    @SuppressLint("MissingPermission")
    fun answerOrRejectCall(accept: Boolean): String {
        val hasPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED
        } else false

        if (hasPerm) {
            try {
                val tm = context.getSystemService(Context.TELECOM_SERVICE) as? android.telecom.TelecomManager
                if (tm != null) {
                    if (accept && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        @Suppress("DEPRECATION")
                        tm.acceptRingingCall()
                        return "Answered the call for you, ${preferredAddr()}!"
                    } else if (!accept && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        @Suppress("DEPRECATION")
                        tm.endCall()
                        return "Ended the call, ${preferredAddr()}."
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "TelecomManager call control failed", e)
            }
        }

        val notifOk = JarvisNotificationListenerService.activeInstance?.tryActionActiveCall(accept) == true
        if (notifOk) {
            return if (accept) "Answered the call via notification control, ${preferredAddr()}!" else "Declined the call, ${preferredAddr()}."
        }

        return if (accept) {
            "${preferredAddr()}, please grant Phone permission once or Notification Access so I can answer incoming calls directly."
        } else {
            "${preferredAddr()}, please grant Phone permission once or Notification Access so I can decline incoming calls directly."
        }
    }

    @SuppressLint("MissingPermission")
    fun callContactByName(contactQuery: String): String {
        val cleanName = contactQuery.trim()
        if (cleanName.isBlank()) return "Tell me who you'd like to call, ${preferredAddr()}."

        val digitsOnly = cleanName.replace(Regex("[^0-9+]"), "")
        if (digitsOnly.length >= 7 && cleanName.none { it.isLetter() }) {
            return placeOrDialNumber(cleanName, digitsOnly)
        }

        val hasContactsPerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasContactsPerm) {
            return "${preferredAddr()}, grant Contacts permission once inside Permissions so I can look up $cleanName and place the call!"
        }

        val match = findContactNumber(cleanName)
            ?: return "I couldn't find \"$cleanName\" in your contacts, ${preferredAddr()}."
        return placeOrDialNumber(match.first, match.second)
    }

    fun lookupContactPhoneNumber(contactQuery: String): String {
        val clean = contactQuery
            .replace(Regex("^(?:what(?:'s|\\s+is)?|find|search|get|tell\\s+me|show\\s+me)\\s+(?:the\\s+)?(?:phone\\s+)?(?:number\\s+of\\s+|contact\\s+for\\s+)?", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\b(?:'s|s)?\\s*(?:phone\\s+)?(?:number|contact|digits)\\b.*$", RegexOption.IGNORE_CASE), "")
            .trim()
        if (clean.isBlank()) return "Tell me the name of the contact you'd like me to look up, ${preferredAddr()}."
        val match = findContactNumber(clean)
        return if (match != null) {
            val (name, number) = match
            "$name's phone number is $number. Say 'call $name' or 'dial $name' to call them, ${preferredAddr()}."
        } else {
            "I couldn't find \"$clean\" in your contacts, ${preferredAddr()}."
        }
    }

    @SuppressLint("MissingPermission")
    private fun placeOrDialNumber(label: String, phoneNumber: String): String {
        val hasCallPerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
        return try {
            val action = if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
            val intent = Intent(action, Uri.parse("tel:$phoneNumber")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            if ((phoneNumber.startsWith("*") && phoneNumber.endsWith("#")) ||
                label.contains("balance", ignoreCase = true) ||
                label.contains("data", ignoreCase = true)
            ) {
                com.example.intelligence.NotificationPriorityEngine.recordBalanceCheckEvent()
            }
            runCatching {
                val busyEng = com.example.intelligence.BusyAndScheduleIntelligenceEngine.getInstance(context)
                busyEng.recordOutgoingCall(label)
                busyEng.recordOutgoingCall(phoneNumber)
            }
            if (hasCallPerm) "Calling $label ($phoneNumber) now, ${preferredAddr()}!" else "Opening dialer for $label ($phoneNumber), ${preferredAddr()}!"
        } catch (e: Exception) {
            Log.w(TAG, "Unable to initiate call", e)
            "Could not dial $label right now, ${preferredAddr()}."
        }
    }

    fun hasWriteSecureSettings(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun getAdbUnlockCommand(): String {
        return "adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"
    }

    fun isAccessibilityActive(): Boolean = JarvisAccessibilityService.activeInstance != null

    override fun isNetworkConnected(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            val hasTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) || hasTransport)
        } catch (_: Exception) {
            false
        }
    }

    fun isWifiConnected(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        } catch (_: Exception) {
            false
        }
    }

    fun isUnmeteredWifiConnected(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) &&
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        } catch (_: Exception) {
            false
        }
    }

    override fun isNetworkMetered(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            if (cm.isActiveNetworkMetered) return true
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        } catch (_: Exception) {
            false
        }
    }

    fun isWifiEnabled(): Boolean {
        return try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
            wm?.isWifiEnabled == true
        } catch (_: Exception) {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun isMobileDataEnabledHeuristic(): Boolean {
        return try {
            val globalVal = Settings.Global.getInt(context.contentResolver, "mobile_data", -1)
            if (globalVal == 0) return false
            if (globalVal == 1) return true
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val net = cm?.activeNetwork
            val caps = if (net != null) cm.getNetworkCapabilities(net) else null
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        } catch (_: Exception) {
            isNetworkConnected() && !isWifiConnected()
        }
    }

    @SuppressLint("MissingPermission")
    fun isBluetoothAudioConnected(): Boolean {
        val adapter = bluetoothAdapter ?: return false
        if (!adapter.isEnabled) return false
        return try {
            val a2dp = adapter.getProfileConnectionState(BluetoothProfile.A2DP)
            val headset = adapter.getProfileConnectionState(BluetoothProfile.HEADSET)
            a2dp == BluetoothProfile.STATE_CONNECTED || headset == BluetoothProfile.STATE_CONNECTED
        } catch (_: Exception) {
            false
        }
    }

    fun isScreenInteractive(): Boolean {
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isInteractive != false
        } catch (_: Exception) {
            true
        }
    }

    fun isDeviceLocked(): Boolean {
        return try {
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.isKeyguardLocked == true || !isScreenInteractive()
        } catch (_: Exception) {
            false
        }
    }

    fun getTotalTrafficBytes(): Long {
        return try {
            val rx = TrafficStats.getTotalRxBytes()
            val tx = TrafficStats.getTotalTxBytes()
            if (rx >= 0 && tx >= 0) rx + tx else 0L
        } catch (_: Exception) {
            0L
        }
    }

    fun getFormattedDataUsage(): String {
        com.example.intelligence.NotificationPriorityEngine.recordBalanceCheckEvent()
        val totalBytes = getTotalTrafficBytes()
        val mb = totalBytes / (1024.0 * 1024.0)
        val usageStr = if (mb >= 1024.0) {
            String.format(java.util.Locale.US, "%.1f GB", mb / 1024.0)
        } else {
            String.format(java.util.Locale.US, "%.1f MB", mb)
        }
        return "You have spent approximately $usageStr of data, ${preferredAddr()}."
    }

    @Suppress("DEPRECATION")
    fun wakeOrUnlockScreen(): String {
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val wl = pm?.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                "jarvis:wake_screen"
            )
            wl?.acquire(3500)
            wl?.release()

            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            if (km?.isKeyguardLocked == false) {
                return "Your phone is already unlocked and ready, ${preferredAddr()}."
            }

            val unlockLaunched = runCatching {
                val intent = Intent(context, JarvisUnlockActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP
                    )
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)

            when {
                unlockLaunched && km?.isKeyguardSecure == false ->
                    "Screen awakened and unlocking your phone now, ${preferredAddr()}."
                unlockLaunched && km?.isKeyguardSecure == true ->
                    "Woke your screen and opened the unlock prompt — enter your PIN, pattern, or biometric to complete unlock, ${preferredAddr()}."
                else ->
                    "Screen awakened, ${preferredAddr()}."
            }
        } catch (e: Exception) {
            "Awakened the screen, ${preferredAddr()}."
        }
    }

    fun getActiveForegroundLabel(): String {
        val accPkg = JarvisAccessibilityService.activeInstance?.rootInActiveWindow?.packageName?.toString()
            ?.takeIf { it.isNotBlank() }
            ?: JarvisAccessibilityService.lastForegroundPackage
        val pkg = if (accPkg.isNotBlank()) {
            accPkg
        } else {
            queryUsageStatsTopApps(hoursBack = 1)
                .maxByOrNull { it.third }
                ?.first
                .orEmpty()
        }
        return when {
            pkg.isBlank() || pkg == context.packageName -> "JARVIS"
            pkg.contains("whatsapp", true) -> "WhatsApp"
            pkg.contains("youtube", true) -> "YouTube"
            pkg.contains("chrome", true) -> "Chrome"
            pkg.contains("vending", true) -> "Play Store"
            pkg.contains("gm", true) -> "Gmail"
            pkg.contains("spotify", true) -> "Spotify"
            pkg.contains("audiomack", true) -> "Audiomack"
            pkg.contains("boomplayer", true) -> "Boomplay"
            else -> resolveAppLabel(pkg)
        }
    }

    fun openSystemConnectivitySettings(type: String) {
        try {
            val action = when (type) {
                "wifi" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Settings.Panel.ACTION_WIFI
                } else {
                    Settings.ACTION_WIFI_SETTINGS
                }
                "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
                else -> Settings.ACTION_WIRELESS_SETTINGS
            }
            val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to open connectivity settings", e)
        }
    }

    private fun openSettingsIntent(action: String, customMessage: String? = null): String {
        try {
            val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
            return customMessage
                ?: "Android doesn't allow direct toggling here, ${preferredAddr()}, so I've opened the settings screen for you to switch it."
        } catch (e: Exception) {
            Log.w(TAG, "Failed to open settings action $action", e)
            return "Android prevented opening that settings screen automatically, ${preferredAddr()}."
        }
    }

    @Suppress("DEPRECATION")
    fun controlWifi(enable: Boolean): String {
        try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && wm != null) {
                if (wm.setWifiEnabled(enable)) {
                    return formatAction(JarvisActionKind.CONNECTIVITY, "wifi", true, if (enable) "on" else "off")
                }
            }
            if (hasWriteSecureSettings()) {
                Settings.Global.putInt(context.contentResolver, Settings.Global.WIFI_ON, if (enable) 1 else 0)
                if (wm != null && wm.setWifiEnabled(enable)) {
                    return formatAction(JarvisActionKind.CONNECTIVITY, "wifi", true, if (enable) "on" else "off")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Direct Wi-Fi toggle restricted", e)
        }
        return openSettingsIntent(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
        )
    }

    @SuppressLint("MissingPermission")
    fun controlMobileData(enable: Boolean): String {
        val secureGranted = hasWriteSecureSettings()
        if (secureGranted) {
            var updated = false
            try {
                Settings.Global.putInt(context.contentResolver, "mobile_data", if (enable) 1 else 0)
                Settings.Global.putInt(context.contentResolver, "mobile_data0", if (enable) 1 else 0)
                Settings.Global.putInt(context.contentResolver, "mobile_data1", if (enable) 1 else 0)
                updated = true
            } catch (e: Exception) {
                Log.w(TAG, "Settings.Global mobile_data write failed", e)
            }
            try {
                val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
                if (tm != null) {
                    val m1 = runCatching { tm.javaClass.getMethod("setDataEnabled", Boolean::class.javaPrimitiveType) }.getOrNull()
                    if (m1 != null) {
                        m1.invoke(tm, enable)
                        updated = true
                    } else {
                        val m2 = runCatching {
                            tm.javaClass.getMethod("setDataEnabled", Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType)
                        }.getOrNull()
                        if (m2 != null) {
                            m2.invoke(tm, android.telephony.SubscriptionManager.getDefaultDataSubscriptionId(), enable)
                            updated = true
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "TelephonyManager.setDataEnabled reflection failed", e)
            }
            if (updated) {
                return formatAction(JarvisActionKind.CONNECTIVITY, "data", true, if (enable) "on" else "off")
            }
        }

        val stateWord = if (enable) "ON" else "OFF"
        val acc = JarvisAccessibilityService.activeInstance
        return try {
            val intent = Intent(Settings.ACTION_DATA_USAGE_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
            acc?.scheduleClickAnyOf(
                labels = listOf("Mobile data", "Cellular data", "Data", "Use mobile data"),
                desiredChecked = enable,
                delayMs = 1100L
            )
            if (acc != null) {
                "Opened Mobile Data settings and JARVIS Accessibility Assist is toggling it $stateWord for you, ${preferredAddr()}."
            } else {
                "Android requires manual confirmation for Mobile Data — opened Data settings so you can tap $stateWord."
            }
        } catch (_: Exception) {
            openSettingsIntent(
                Settings.ACTION_WIRELESS_SETTINGS,
                "Opened Wireless settings so you can switch Mobile Data $stateWord, ${preferredAddr()}."
            )
        }
    }

    fun controlHotspot(enable: Boolean): String {
        if (hasWriteSecureSettings() || Settings.System.canWrite(context)) {
            try {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
                val method = wm?.javaClass?.getMethod(
                    "setWifiApEnabled",
                    Class.forName("android.net.wifi.WifiConfiguration"),
                    Boolean::class.javaPrimitiveType
                )
                val result = method?.invoke(wm, null, enable) as? Boolean
                if (result == true) {
                    return formatAction(JarvisActionKind.CONNECTIVITY, "hotspot", true, if (enable) "on" else "off")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Direct Hotspot reflection restricted", e)
            }
        }
        val stateWord = if (enable) "ON" else "OFF"
        val acc = JarvisAccessibilityService.activeInstance
        acc?.scheduleClickAnyOf(
            labels = listOf("Wi-Fi hotspot", "Personal hotspot", "Portable hotspot", "Hotspot"),
            desiredChecked = enable,
            delayMs = 1100L
        )
        return try {
            openSettingsIntent(
                "android.settings.TETHER_SETTINGS",
                if (acc != null) {
                    "Opened Hotspot settings and JARVIS Accessibility Assist is toggling Hotspot $stateWord, ${preferredAddr()}."
                } else {
                    "Opened Hotspot settings — switch Hotspot $stateWord right there, ${preferredAddr()}."
                }
            )
        } catch (_: Exception) {
            openSettingsIntent(Settings.ACTION_WIRELESS_SETTINGS)
        }
    }

    fun controlAirplaneMode(enable: Boolean): String {
        if (hasWriteSecureSettings()) {
            try {
                Settings.Global.putInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, if (enable) 1 else 0)
                return formatAction(JarvisActionKind.CONNECTIVITY, "airplane", true, if (enable) "on" else "off")
            } catch (_: Exception) {}
        }
        return openSettingsIntent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
    }

    fun controlDataSaver(enable: Boolean): String {
        return openSettingsIntent("android.settings.DATA_SAVER_SETTINGS")
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun setBluetoothEnabled(enable: Boolean): String {
        val adapter = bluetoothAdapter ?: return "Bluetooth hardware unavailable on this device, ${preferredAddr()}."
        val hasConnectPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADMIN) == PackageManager.PERMISSION_GRANTED
        }
        if (hasConnectPerm) {
            try {
                val ok = if (enable) adapter.enable() else adapter.disable()
                if (ok) {
                    return formatAction(JarvisActionKind.CONNECTIVITY, "bluetooth", true, if (enable) "on" else "off")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Direct Bluetooth toggle failed", e)
            }
        }
        return openSettingsIntent(Settings.ACTION_BLUETOOTH_SETTINGS)
    }

    fun controlAutoRotate(enable: Boolean): String {
        return try {
            if (Settings.System.canWrite(context)) {
                Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (enable) 1 else 0)
                formatAction(JarvisActionKind.DEVICE_SETTING, "auto_rotate", true, if (enable) "on" else "off")
            } else {
                openSettingsIntent(Settings.ACTION_DISPLAY_SETTINGS)
            }
        } catch (e: Exception) {
            openSettingsIntent(Settings.ACTION_DISPLAY_SETTINGS)
        }
    }

    fun controlAutoBrightness(enable: Boolean): String {
        return try {
            if (Settings.System.canWrite(context)) {
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    if (enable) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                formatAction(JarvisActionKind.DEVICE_SETTING, "auto_brightness", true, if (enable) "on" else "off")
            } else {
                openSettingsIntent(Settings.ACTION_DISPLAY_SETTINGS)
            }
        } catch (e: Exception) {
            openSettingsIntent(Settings.ACTION_DISPLAY_SETTINGS)
        }
    }

    fun controlDarkMode(enable: Boolean): String {
        try {
            if (hasWriteSecureSettings()) {
                Settings.Secure.putInt(
                    context.contentResolver,
                    "ui_night_mode",
                    if (enable) 2 else 1
                )
            }
            val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? android.app.UiModeManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && uiModeManager != null) {
                uiModeManager.setApplicationNightMode(
                    if (enable) android.app.UiModeManager.MODE_NIGHT_YES else android.app.UiModeManager.MODE_NIGHT_NO
                )
                return formatAction(JarvisActionKind.DEVICE_SETTING, "dark_mode", true, if (enable) "on" else "off")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Dark mode direct attempt warning", e)
        }
        JarvisAccessibilityService.activeInstance?.scheduleClickAnyOf(
            labels = listOf("Dark theme", "Dark mode", "Dark"),
            desiredChecked = enable,
            delayMs = 1100L
        )
        return openSettingsIntent(
            Settings.ACTION_DISPLAY_SETTINGS,
            "Opened Display settings to switch Dark Mode ${if (enable) "ON" else "OFF"}, ${preferredAddr()}."
        )
    }

    fun controlEyeProtection(enable: Boolean): String {
        if (hasWriteSecureSettings()) {
            try {
                Settings.Secure.putInt(context.contentResolver, "night_display_activated", if (enable) 1 else 0)
                return formatAction(JarvisActionKind.DEVICE_SETTING, "eye_protection", true, if (enable) "on" else "off")
            } catch (e: Exception) {
                Log.w(TAG, "Night display write failed", e)
            }
        }
        val acc = JarvisAccessibilityService.activeInstance
        acc?.scheduleClickAnyOf(
            labels = listOf("Eye comfort", "Eye protection", "Night Light", "Night light", "Blue light filter", "Use Night Light"),
            desiredChecked = enable,
            delayMs = 1100L
        )
        val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Settings.ACTION_NIGHT_DISPLAY_SETTINGS
        } else {
            Settings.ACTION_DISPLAY_SETTINGS
        }
        return try {
            val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
            if (acc != null) {
                "Opened Eye Comfort / Night Light settings and JARVIS Assist is toggling it ${if (enable) "ON" else "OFF"}, ${preferredAddr()}."
            } else {
                "Opened Eye Comfort / Night Light settings so you can toggle it ${if (enable) "ON" else "OFF"}, ${preferredAddr()}."
            }
        } catch (_: Exception) {
            openSettingsIntent(Settings.ACTION_DISPLAY_SETTINGS)
        }
    }

    fun setStreamVolumePercent(streamType: Int, percent: Int) {
        val am = audioManager ?: return
        val clamped = percent.coerceIn(0, 100)
        try {
            val max = am.getStreamMaxVolume(streamType).coerceAtLeast(1)
            val target = ((clamped / 100f) * max).toInt().coerceIn(0, max)
            am.setStreamVolume(streamType, target, 0)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to set stream volume", e)
        }
    }

    fun setRingerMode(mode: String): String {
        try {
            val am = audioManager ?: return openSettingsIntent(Settings.ACTION_SOUND_SETTINGS)
            when (mode.lowercase()) {
                "silent" -> am.ringerMode = AudioManager.RINGER_MODE_SILENT
                "vibrate" -> am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                else -> am.ringerMode = AudioManager.RINGER_MODE_NORMAL
            }
            return formatAction(JarvisActionKind.DEVICE_SETTING, mode.lowercase(), true)
        } catch (e: Exception) {
            return openSettingsIntent(Settings.ACTION_SOUND_SETTINGS)
        }
    }

    fun controlDoNotDisturb(enable: Boolean): String {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            if (nm.isNotificationPolicyAccessGranted) {
                nm.setInterruptionFilter(
                    if (enable) android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY
                    else android.app.NotificationManager.INTERRUPTION_FILTER_ALL
                )
                return formatAction(JarvisActionKind.DEVICE_SETTING, "dnd", true, if (enable) "on" else "off")
            }
        } catch (e: Exception) {
            Log.w(TAG, "DND direct toggle failed", e)
        }
        return openSettingsIntent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
    }

    fun controlLocation(enable: Boolean): String {
        return openSettingsIntent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
    }

    fun controlNfc(enable: Boolean): String {
        return openSettingsIntent(Settings.ACTION_NFC_SETTINGS)
    }

    fun controlBatterySaver(enable: Boolean): String {
        if (hasWriteSecureSettings()) {
            try {
                Settings.Global.putInt(context.contentResolver, "low_power", if (enable) 1 else 0)
                return formatAction(JarvisActionKind.DEVICE_SETTING, "battery_saver", true, if (enable) "on" else "off")
            } catch (_: Exception) {}
        }
        return openSettingsIntent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
    }

    fun sendWhatsAppMessage(recipient: String, messageText: String): String {
        val contactMatch = findContactNumber(recipient)
        val encoded = java.net.URLEncoder.encode(messageText, "UTF-8")
        return try {
            val uri = if (contactMatch != null) {
                val cleanDigits = contactMatch.second.replace(Regex("[^0-9]"), "").let { d ->
                    if (d.startsWith("0") && d.length == 11) "234" + d.drop(1) else d
                }
                Uri.parse("https://wa.me/$cleanDigits?text=$encoded")
            } else {
                Uri.parse("https://api.whatsapp.com/send?text=$encoded")
            }
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage("com.whatsapp")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
            } else {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
            }
            val acc = JarvisAccessibilityService.activeInstance
            if (contactMatch != null) {
                acc?.scheduleClickAnyOf(labels = listOf("Send"), desiredChecked = null, delayMs = 1700L)
                if (acc != null) {
                    "Opened WhatsApp chat for ${contactMatch.first} — JARVIS Accessibility Assist is sending your message!"
                } else {
                    "Opened WhatsApp chat for ${contactMatch.first} with your message ready, ${preferredAddr()}!"
                }
            } else {
                "Opened WhatsApp with your draft ready — select $recipient or enable Accessibility Assist for hands-free sending."
            }
        } catch (e: Exception) {
            Log.w(TAG, "WhatsApp intent failed", e)
            openExternalApp("WhatsApp")
        }
    }

    fun sendMessengerMessage(recipient: String, messageText: String): String {
        val shareIntent = com.example.intelligence.CommunicationIntelligenceEngine.createMessengerShareIntent(messageText)
        return try {
            if (shareIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(shareIntent)
                "Opened Messenger with your draft for ${recipient.ifBlank { "your contact" }} ready to select and send."
            } else {
                val launch = context.packageManager.getLaunchIntentForPackage("com.facebook.orca")
                if (launch != null && startLaunchIntentSafely(launch)) {
                    "Opened Messenger for ${recipient.ifBlank { "your conversation" }}."
                } else {
                    "Messenger (com.facebook.orca) is not installed on this device."
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Messenger dispatch failed", e)
            "Could not launch Messenger: ${e.localizedMessage ?: "unavailable"}."
        }
    }

    fun openEmailDraft(recipientEmail: String, subject: String, body: String): String {
        val draft = com.example.intelligence.EmailDraftSpec(
            recipientEmail = recipientEmail,
            subject = subject,
            body = body
        )
        val intent = com.example.intelligence.CommunicationIntelligenceEngine.createMailtoIntent(draft)
        return if (startLaunchIntentSafely(intent)) {
            "Opened your email composer for ${recipientEmail.ifBlank { "your recipient" }} with the draft ready for final send."
        } else {
            "No email app (such as Gmail or Outlook) handled mailto on this device."
        }
    }

    fun openSmsDraft(recipientOrNumber: String, body: String): String {
        val contact = if (recipientOrNumber.any { it.isLetter() }) {
            findContactNumber(recipientOrNumber)?.second ?: recipientOrNumber
        } else {
            recipientOrNumber
        }
        val intent = com.example.intelligence.CommunicationIntelligenceEngine.createSmsDraftIntent(contact, body)
        return if (startLaunchIntentSafely(intent)) {
            "Opened Messages draft for $recipientOrNumber."
        } else {
            "Could not open an SMS composer on this device."
        }
    }

    fun tapScreenElement(label: String): String {
        val acc = JarvisAccessibilityService.activeInstance
            ?: return openSettingsIntent(
                Settings.ACTION_ACCESSIBILITY_SETTINGS,
                "Enable JARVIS Deep Control Accessibility once so I can tap buttons inside other apps, ${preferredAddr()}."
            )
        val ok = acc.clickNodeByText(label.trim())
        return if (ok) {
            "Tapped \"$label\" on screen, ${preferredAddr()}."
        } else {
            "Couldn't find an interactive button matching \"$label\" on the current screen, ${preferredAddr()}."
        }
    }

    fun typeIntoFocusedField(textToType: String, hint: String? = null): String {
        val acc = JarvisAccessibilityService.activeInstance
            ?: return openSettingsIntent(
                Settings.ACTION_ACCESSIBILITY_SETTINGS,
                "Enable JARVIS Deep Control Accessibility once so I can type into fields inside other apps, ${preferredAddr()}."
            )
        val ok = acc.inputTextIntoNode(hint, textToType)
        return if (ok) {
            "Typed \"$textToType\" into the active field, ${preferredAddr()}."
        } else {
            "No editable input box is currently active on screen, ${preferredAddr()}."
        }
    }

    fun scrollActiveWindow(forward: Boolean): String {
        val acc = JarvisAccessibilityService.activeInstance
            ?: return openSettingsIntent(
                Settings.ACTION_ACCESSIBILITY_SETTINGS,
                "Enable JARVIS Deep Control Accessibility once so I can scroll inside apps, ${preferredAddr()}."
            )
        val ok = acc.scrollWindow(forward)
        val dir = if (forward) "down" else "up"
        return if (ok) "Scrolled $dir on screen, ${preferredAddr()}." else "Nothing scrollable on this screen right now, ${preferredAddr()}."
    }

    fun openGalleryApp(): String {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Opening Gallery / Photos, ${preferredAddr()}!"
        } catch (e: Exception) {
            openExternalApp("Gallery")
        }
    }

    fun openFilesApp(): String {
        return try {
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "*/*"
                addCategory(Intent.CATEGORY_OPENABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Opening Files Manager, ${preferredAddr()}!"
        } catch (e: Exception) {
            openExternalApp("Files")
        }
    }

    fun openMusicApp(): String {
        val activeSessionPkg = JarvisNotificationListenerService.activeInstance?.getActiveMediaTrack()?.third
        if (!activeSessionPkg.isNullOrBlank()) {
            val sessionLaunch = context.packageManager.getLaunchIntentForPackage(activeSessionPkg)
            if (sessionLaunch != null) {
                sessionLaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(sessionLaunch)
                return "Opening your Music Player, ${preferredAddr()}!"
            }
        }
        launchCategoryApp(Intent.CATEGORY_APP_MUSIC, "Music Player")?.let { return it }

        val knownMusicPackages = listOf(
            "com.google.android.apps.youtube.music" to "YouTube Music",
            "com.spotify.music" to "Spotify",
            "com.audiomack" to "Audiomack",
            "com.afmobi.boomplayer" to "Boomplay",
            "com.miui.player" to "Music",
            "com.sec.android.app.music" to "Samsung Music",
            "org.videolan.vlc" to "VLC"
        )
        for ((pkg, label) in knownMusicPackages) {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                return "Opening $label, ${preferredAddr()}!"
            }
        }

        return try {
            val intent = Intent(MediaStore.INTENT_ACTION_MUSIC_PLAYER).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Opening Music Player, ${preferredAddr()}!"
        } catch (_: Exception) {
            "Couldn't find an installed Music Player on your device, ${preferredAddr()}."
        }
    }

    fun saveBitmapToGalleryDownloads(
        bitmap: android.graphics.Bitmap,
        titlePrefix: String = "JARVIS_Studio"
    ): Pair<Boolean, String> {
        val fileName = "${titlePrefix}_${System.currentTimeMillis()}.png"
        return try {
            val values = android.content.ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/JARVIS")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false to "Could not create MediaStore entry."
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            } ?: return false to "Could not open output stream for image."
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            true to "Saved to Pictures/JARVIS/$fileName"
        } catch (e: Exception) {
            Log.w(TAG, "MediaStore gallery save failed, saving to app external files", e)
            runCatching {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "JARVIS").apply { mkdirs() }
                val outFile = File(dir, fileName)
                outFile.outputStream().use { out ->
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
                }
                true to "Saved to ${outFile.absolutePath}"
            }.getOrElse { fallbackErr ->
                false to "Save failed: ${fallbackErr.localizedMessage ?: "Storage error"}"
            }
        }
    }

    fun setScreenTimeoutSeconds(seconds: Int): String {
        val clamped = seconds.coerceIn(15, 1800)
        return try {
            if (Settings.System.canWrite(context)) {
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_OFF_TIMEOUT,
                    clamped * 1000
                )
                val label = if (clamped >= 60) "${clamped / 60} min" else "$clamped sec"
                "All set, ${preferredAddr()}! Screen timeout updated to $label."
            } else {
                openSettingsIntent(
                    Settings.ACTION_DISPLAY_SETTINGS,
                    "Grant 'Modify system settings' permission once or pick Screen Timeout inside Display settings, ${preferredAddr()}."
                )
            }
        } catch (e: Exception) {
            openSettingsIntent(Settings.ACTION_DISPLAY_SETTINGS)
        }
    }

    fun setAlarm(hour24: Int, minute: Int, label: String = "J.A.R.V.I.S. Alarm"): String {
        val hr = hour24.coerceIn(0, 23)
        val min = minute.coerceIn(0, 59)
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hr)
                putExtra(AlarmClock.EXTRA_MINUTES, min)
                putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "J.A.R.V.I.S. Alarm" })
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            String.format(java.util.Locale.US, "Alarm set for %02d:%02d (%s), ${preferredAddr()}!", hr, min, label)
        } catch (e: Exception) {
            Log.w(TAG, "Set alarm failed", e)
            "Couldn't schedule the system alarm automatically, ${preferredAddr()} — open your Clock app to confirm."
        }
    }

    fun setTimer(seconds: Int, label: String = "J.A.R.V.I.S. Timer"): String {
        val secs = seconds.coerceIn(5, 86_400)
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, secs)
                putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "J.A.R.V.I.S. Timer" })
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val pretty = if (secs >= 60) "${secs / 60} min" else "$secs sec"
            "Countdown timer started for $pretty ($label), ${preferredAddr()}!"
        } catch (e: Exception) {
            Log.w(TAG, "Set timer failed", e)
            "Couldn't start the Clock timer directly, ${preferredAddr()}."
        }
    }

    fun openQuickSettingsPanel(): String {
        val ok = JarvisAccessibilityService.activeInstance?.openQuickSettings() == true
        return if (ok) {
            "Opened Android Quick Settings shade, ${preferredAddr()}."
        } else {
            openSettingsIntent(Settings.ACTION_SETTINGS, "Enable JARVIS Deep Control Accessibility once to pull down Quick Settings hands-free.")
        }
    }

    fun openNotificationsPanel(): String {
        val ok = JarvisAccessibilityService.activeInstance?.openNotificationsShade() == true
        return if (ok) {
            "Pulled down the Notifications shade, ${preferredAddr()}."
        } else {
            "Enable JARVIS Deep Control Accessibility once to pull down Notifications hands-free, ${preferredAddr()}."
        }
    }

    fun lockDeviceScreen(): String {
        val adminController = JarvisDeviceAdminController(context)
        if (adminController.lockScreenViaAdmin()) {
            return "Screen locked via Device Admin, ${preferredAddr()}."
        }
        val ok = JarvisAccessibilityService.activeInstance?.performLockScreen() == true
        if (ok) {
            return "Screen locked, ${preferredAddr()}."
        }
        adminController.openDeviceAdminActivation()
        return "To lock your screen immediately from anywhere, grant JARVIS Device Administration in the screen I just opened, ${preferredAddr()}."
    }

    fun setCameraPrivacyLock(disableCamera: Boolean): String =
        JarvisDeviceAdminController(context).setCameraDisabled(disableCamera, preferredAddr()).second

    fun getDeviceAdminSecuritySummary(): String =
        JarvisDeviceAdminController(context).getSecurityPolicySummary(preferredAddr())

    fun takeDeviceScreenshot(): String {
        val ok = JarvisAccessibilityService.activeInstance?.performTakeScreenshot() == true
        return if (ok) {
            "Captured a screenshot right now, ${preferredAddr()}!"
        } else {
            openSettingsIntent(Settings.ACTION_ACCESSIBILITY_SETTINGS, "Enable JARVIS Deep Control Accessibility once so I can take screenshots hands-free.")
        }
    }

    fun navigateBack(): String {
        val ok = JarvisAccessibilityService.activeInstance?.performNavigateBack() == true
        return if (ok) {
            "Navigated Back, ${preferredAddr()}."
        } else {
            openSettingsIntent(
                Settings.ACTION_ACCESSIBILITY_SETTINGS,
                "Enable JARVIS Deep Control Accessibility once so I can navigate Back inside any app hands-free."
            )
        }
    }

    fun navigateHome(): String {
        val acc = JarvisAccessibilityService.activeInstance
        if (acc?.performNavigateHome() == true) {
            return "Back on Home Screen, ${preferredAddr()}!"
        }
        return try {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(homeIntent)
            "Returned to Home Screen, ${preferredAddr()}!"
        } catch (_: Exception) {
            "Could not switch to Home Screen right now, ${preferredAddr()}."
        }
    }

    fun openRecentApps(): String {
        val ok = JarvisAccessibilityService.activeInstance?.openRecentApps() == true
        return if (ok) {
            "Opened Recent Apps switcher, ${preferredAddr()}!"
        } else {
            openSettingsIntent(
                Settings.ACTION_ACCESSIBILITY_SETTINGS,
                "Enable JARVIS Deep Control Accessibility once so I can open Recent Apps hands-free."
            )
        }
    }

    /**
     * Background-safe silent shutoff helpers used by Autopilot when phone is locked/idle.
     * Returns true if hardware state was changed silently without popping up lockscreen settings UI.
     */
    @SuppressLint("MissingPermission")
    fun turnOffMobileDataSilently(): Boolean {
        if (!hasWriteSecureSettings()) return false
        return try {
            Settings.Global.putInt(context.contentResolver, "mobile_data", 0)
            Settings.Global.putInt(context.contentResolver, "mobile_data0", 0)
            Settings.Global.putInt(context.contentResolver, "mobile_data1", 0)
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
            val m1 = runCatching { tm?.javaClass?.getMethod("setDataEnabled", Boolean::class.javaPrimitiveType) }.getOrNull()
            m1?.invoke(tm, false)
            true
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    fun turnOffWifiSilently(): Boolean {
        return try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && wm != null) {
                wm.setWifiEnabled(false)
            } else if (hasWriteSecureSettings()) {
                Settings.Global.putInt(context.contentResolver, Settings.Global.WIFI_ON, 0)
                wm?.setWifiEnabled(false) ?: true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun turnOffBluetoothSilently(): Boolean {
        val adapter = bluetoothAdapter ?: return false
        val hasPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADMIN) == PackageManager.PERMISSION_GRANTED
        }
        if (!hasPerm) return false
        return runCatching { adapter.disable() }.getOrDefault(false)
    }

    fun turnOffHotspotSilently(): Boolean {
        if (!hasWriteSecureSettings() && !Settings.System.canWrite(context)) return false
        return runCatching {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
            val method = wm?.javaClass?.getMethod(
                "setWifiApEnabled",
                Class.forName("android.net.wifi.WifiConfiguration"),
                Boolean::class.javaPrimitiveType
            )
            (method?.invoke(wm, null, false) as? Boolean) == true
        }.getOrDefault(false)
    }

    // --- JarvisDevicePort Verified Intelligence Implementations ---

    @SuppressLint("QueryPermissionsNeeded")
    override fun discoverInstalledApps(): List<InstalledAppInfo> {
        return com.example.intelligence.AndroidAppCapabilityRegistry
            .getInstance(context)
            .toInstalledAppInfos()
    }

    @SuppressLint("QueryPermissionsNeeded")
    override fun discoverMusicPlayerApps(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val out = linkedMapOf<String, InstalledAppInfo>()
        runCatching {
            val musicIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_MUSIC) }
            pm.queryIntentActivities(musicIntent, 0).forEach { info ->
                val pkg = info.activityInfo?.packageName ?: return@forEach
                val label = runCatching { info.loadLabel(pm).toString().trim() }.getOrDefault(pkg).ifBlank { pkg }
                out[pkg] = InstalledAppInfo(pkg, label, setOf("APP_MUSIC"))
            }
        }
        val musicKeywords = listOf("music", "spotify", "audiomack", "boomplay", "vlc", "player", "deezer", "tidal", "apple.android.music")
        discoverInstalledApps().forEach { app ->
            val lowerPkg = app.packageName.lowercase()
            val lowerLbl = app.label.lowercase()
            if (musicKeywords.any { lowerPkg.contains(it) || lowerLbl.contains(it) } &&
                !lowerPkg.contains("videoplayer") && !lowerLbl.contains("mx player")
            ) {
                val existing = out[app.packageName]
                out[app.packageName] = app.copy(categories = (existing?.categories.orEmpty() + app.categories + "MUSIC"))
            }
        }
        return out.values.toList()
    }

    @SuppressLint("QueryPermissionsNeeded")
    override fun discoverMessagingApps(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val out = linkedMapOf<String, InstalledAppInfo>()
        runCatching {
            val msgIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_MESSAGING) }
            pm.queryIntentActivities(msgIntent, 0).forEach { info ->
                val pkg = info.activityInfo?.packageName ?: return@forEach
                val label = runCatching { info.loadLabel(pm).toString().trim() }.getOrDefault(pkg).ifBlank { pkg }
                out[pkg] = InstalledAppInfo(pkg, label, setOf("MESSAGING"))
            }
        }
        val msgCues = listOf("whatsapp", "telegram", "messages", "messenger", "signal")
        discoverInstalledApps().forEach { app ->
            val l = "${app.packageName} ${app.label}".lowercase()
            if (msgCues.any { l.contains(it) }) {
                out[app.packageName] = app.copy(categories = app.categories + "MESSAGING")
            }
        }
        return out.values.toList()
    }

    override fun getActiveForegroundAppLabel(): String = getActiveForegroundLabel()

    override fun getActiveMediaTrackInfo(): Triple<String, String, String>? = getCurrentMediaTrack()

    override fun openMusicPlayerVerified(preferredPackage: String?): ActionExecutionResult {
        val pm = context.packageManager
        val activeSessionPkg = getCurrentMediaTrack()?.third?.takeIf { it.isNotBlank() }
        if (activeSessionPkg != null) {
            val intent = pm.getLaunchIntentForPackage(activeSessionPkg)
            if (intent != null && startLaunchIntentSafely(intent)) {
                val label = resolveAppLabel(activeSessionPkg)
                return ActionExecutionResult(
                    success = true,
                    toolName = "DEVICE_APP_LAUNCH",
                    target = label,
                    methodUsed = "active_media_session",
                    packageLaunched = activeSessionPkg,
                    userMessage = "Opening active music player $label, ${preferredAddr()}."
                )
            }
        }
        if (!preferredPackage.isNullOrBlank()) {
            val intent = pm.getLaunchIntentForPackage(preferredPackage)
            if (intent != null && startLaunchIntentSafely(intent)) {
                val label = resolveAppLabel(preferredPackage)
                return ActionExecutionResult(
                    success = true,
                    toolName = "DEVICE_APP_LAUNCH",
                    target = label,
                    methodUsed = "learned_preferred_package",
                    packageLaunched = preferredPackage,
                    userMessage = "Opening your preferred music player, $label."
                )
            }
        }
        val musicCandidates = discoverMusicPlayerApps()
        for (candidate in musicCandidates) {
            val launch = pm.getLaunchIntentForPackage(candidate.packageName) ?: Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_APP_MUSIC)
                setPackage(candidate.packageName)
            }
            if (startLaunchIntentSafely(launch)) {
                return ActionExecutionResult(
                    success = true,
                    toolName = "DEVICE_APP_LAUNCH",
                    target = candidate.label,
                    methodUsed = "category_music_discovery",
                    packageLaunched = candidate.packageName,
                    userMessage = "Opening ${candidate.label}, ${preferredAddr()}!"
                )
            }
        }
        return ActionExecutionResult(
            success = false,
            toolName = "DEVICE_APP_LAUNCH",
            target = "Music Player",
            methodUsed = "music_package_discovery",
            userMessage = "No installed music player was found on this device. Install Spotify, YouTube Music, Boomplay, or Audiomack.",
            failureReason = "Zero launchable apps matched CATEGORY_APP_MUSIC or known music player packages.",
            rootCause = FailureRootCause.NOT_INSTALLED,
            recoverySuggestion = "Open Play Store to search Music Player"
        )
    }

    override fun openWhatsAppVerified(preferredPackage: String?): ActionExecutionResult {
        val pm = context.packageManager
        val candidates = linkedSetOf<String>().apply {
            if (!preferredPackage.isNullOrBlank() && preferredPackage.contains("whatsapp", true)) {
                add(preferredPackage)
            }
            add("com.whatsapp")
            add("com.whatsapp.w4b")
        }
        for (pkg in candidates) {
            val intent = pm.getLaunchIntentForPackage(pkg)
            if (intent != null && startLaunchIntentSafely(intent)) {
                val label = resolveAppLabel(pkg)
                return ActionExecutionResult(
                    success = true,
                    toolName = "DEVICE_APP_LAUNCH",
                    target = label,
                    methodUsed = "package_launch:$pkg",
                    packageLaunched = pkg,
                    userMessage = "Opening $label, ${preferredAddr()}!"
                )
            }
        }
        val byLabel = discoverMessagingApps().firstOrNull { it.label.contains("whatsapp", ignoreCase = true) }
        if (byLabel != null) {
            val intent = pm.getLaunchIntentForPackage(byLabel.packageName)
            if (intent != null && startLaunchIntentSafely(intent)) {
                return ActionExecutionResult(
                    success = true,
                    toolName = "DEVICE_APP_LAUNCH",
                    target = byLabel.label,
                    methodUsed = "discovered_messaging_label",
                    packageLaunched = byLabel.packageName,
                    userMessage = "Opening ${byLabel.label}, ${preferredAddr()}!"
                )
            }
        }
        return ActionExecutionResult(
            success = false,
            toolName = "DEVICE_APP_LAUNCH",
            target = "WhatsApp",
            methodUsed = "whatsapp_package_check",
            userMessage = "WhatsApp is not installed on this device, so I couldn't open it. You can open WhatsApp Web in your browser or install it from the Play Store.",
            failureReason = "Neither com.whatsapp nor com.whatsapp.w4b is installed.",
            rootCause = FailureRootCause.NOT_INSTALLED,
            recoverySuggestion = "Open Play Store or web.whatsapp.com"
        )
    }

    override fun openAppVerified(appQuery: String, preferredPackage: String?): ActionExecutionResult {
        val clean = appQuery
            .replace(Regex("^(?:my|the)\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+(?:app|now|please|for me)$", RegexOption.IGNORE_CASE), "")
            .trim()
        if (clean.lowercase().contains("whatsapp")) return openWhatsAppVerified(preferredPackage)
        if (clean.lowercase().contains("music") || clean.lowercase() == "player") {
            return openMusicPlayerVerified(preferredPackage)
        }
        val pm = context.packageManager
        if (!preferredPackage.isNullOrBlank()) {
            val prefIntent = pm.getLaunchIntentForPackage(preferredPackage)
            if (prefIntent != null && startLaunchIntentSafely(prefIntent)) {
                val label = resolveAppLabel(preferredPackage)
                return ActionExecutionResult(
                    success = true,
                    toolName = "DEVICE_APP_LAUNCH",
                    target = label,
                    methodUsed = "preferred_package",
                    packageLaunched = preferredPackage,
                    userMessage = "Opening $label, ${preferredAddr()}!"
                )
            }
        }
        val knownPkg = when (clean.lowercase()) {
            "youtube" -> "com.google.android.youtube"
            "spotify" -> "com.spotify.music"
            "audiomack" -> "com.audiomack"
            "boomplay" -> "com.afmobi.boomplayer"
            "vlc" -> "org.videolan.vlc"
            "chrome", "browser" -> "com.android.chrome"
            "gmail", "email", "mail" -> "com.google.android.gm"
            "messenger" -> "com.facebook.orca"
            "telegram" -> "org.telegram.messenger"
            "instagram" -> "com.instagram.android"
            "facebook" -> "com.facebook.katana"
            "tiktok" -> "com.zhiliaoapp.musically"
            "play store", "playstore" -> "com.android.vending"
            else -> null
        }
        if (knownPkg != null) {
            val intent = pm.getLaunchIntentForPackage(knownPkg)
            if (intent != null && startLaunchIntentSafely(intent)) {
                return ActionExecutionResult(
                    success = true,
                    toolName = "DEVICE_APP_LAUNCH",
                    target = clean,
                    methodUsed = "known_package:$knownPkg",
                    packageLaunched = knownPkg,
                    userMessage = "Opening ${resolveAppLabel(knownPkg)}, ${preferredAddr()}!"
                )
            }
        }
        if (clean.equals("settings", ignoreCase = true) || clean.equals("setting", ignoreCase = true)) {
            val settingsIntent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (startLaunchIntentSafely(settingsIntent)) {
                return ActionExecutionResult(
                    success = true,
                    toolName = "DEVICE_APP_LAUNCH",
                    target = "Settings",
                    methodUsed = "settings_intent",
                    userMessage = "Opening Settings, ${preferredAddr()}!"
                )
            }
        }
        val lower = clean.lowercase()
        val match = discoverInstalledApps().firstOrNull { it.label.lowercase() == lower }
            ?: discoverInstalledApps().firstOrNull {
                val lbl = it.label.lowercase()
                lbl.contains(lower) || lower.contains(lbl)
            }
        if (match != null) {
            val launch = pm.getLaunchIntentForPackage(match.packageName)
            if (launch != null && startLaunchIntentSafely(launch)) {
                return ActionExecutionResult(
                    success = true,
                    toolName = "DEVICE_APP_LAUNCH",
                    target = match.label,
                    methodUsed = "launcher_label_match",
                    packageLaunched = match.packageName,
                    userMessage = "Opening ${match.label}, ${preferredAddr()}!"
                )
            }
        }
        return ActionExecutionResult(
            success = false,
            toolName = "DEVICE_APP_LAUNCH",
            target = clean,
            methodUsed = "launcher_discovery",
            userMessage = "I couldn't find \"$clean\" installed on your device, ${preferredAddr()}.",
            failureReason = "No installed launcher activity matched \"$clean\".",
            rootCause = FailureRootCause.NOT_INSTALLED,
            recoverySuggestion = "Check Play Store or install \"$clean\""
        )
    }

    override fun controlMediaVerified(action: String): ActionExecutionResult {
        val am = audioManager ?: return ActionExecutionResult(
            success = false,
            toolName = "MEDIA_CONTROL",
            target = action,
            methodUsed = "audio_manager",
            userMessage = "Audio controller service is unavailable on this device.",
            failureReason = "AUDIO_SERVICE returned null.",
            rootCause = FailureRootCause.UNAVAILABLE_HARDWARE
        )
        val keyCode = when (action.lowercase()) {
            "next" -> android.view.KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev" -> android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "pause" -> android.view.KeyEvent.KEYCODE_MEDIA_PAUSE
            "play" -> android.view.KeyEvent.KEYCODE_MEDIA_PLAY
            "stop" -> android.view.KeyEvent.KEYCODE_MEDIA_STOP
            else -> android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        return try {
            val activeTrack = getCurrentMediaTrack()
            val down = android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, keyCode)
            val up = android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, keyCode)
            am.dispatchMediaKeyEvent(down)
            am.dispatchMediaKeyEvent(up)
            val trackLabel = activeTrack?.let { "\"${it.first}\"" } ?: "your current track"
            val msg = when (action.lowercase()) {
                "next" -> "Skipped to the next track, ${preferredAddr()}."
                "previous", "prev" -> "Returned to the previous track, ${preferredAddr()}."
                "pause" -> "Paused $trackLabel."
                "play" -> "Playing $trackLabel, ${preferredAddr()}."
                else -> "Toggled media playback, ${preferredAddr()}."
            }
            ActionExecutionResult(
                success = true,
                toolName = "MEDIA_CONTROL",
                target = action,
                methodUsed = "audio_manager_media_key",
                packageLaunched = activeTrack?.third,
                userMessage = msg
            )
        } catch (e: Exception) {
            ActionExecutionResult(
                success = false,
                toolName = "MEDIA_CONTROL",
                target = action,
                methodUsed = "audio_manager_media_key",
                userMessage = "Could not dispatch media control ($action): ${e.localizedMessage ?: "unknown error"}.",
                failureReason = e.localizedMessage ?: e.javaClass.simpleName,
                rootCause = FailureRootCause.NO_ACTIVE_MEDIA_SESSION
            )
        }
    }

    override fun playSpecificSongVerified(songQuery: String): ActionExecutionResult {
        val msg = playSpecificSong(songQuery)
        val ok = !msg.startsWith("Couldn't", ignoreCase = true)
        return ActionExecutionResult(
            success = ok,
            toolName = "MEDIA_SEARCH_PLAY",
            target = songQuery,
            methodUsed = "media_play_from_search",
            userMessage = msg,
            failureReason = if (ok) null else msg,
            rootCause = if (ok) FailureRootCause.NONE else FailureRootCause.ACTIVITY_NOT_FOUND
        )
    }

    override fun setDoNotDisturbVerified(enable: Boolean): ActionExecutionResult {
        return try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
            if (nm != null && nm.isNotificationPolicyAccessGranted) {
                nm.setInterruptionFilter(
                    if (enable) android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY
                    else android.app.NotificationManager.INTERRUPTION_FILTER_ALL
                )
                ActionExecutionResult(
                    success = true,
                    toolName = "SYSTEM_DND",
                    target = if (enable) "Do Not Disturb ON" else "Do Not Disturb OFF",
                    methodUsed = "notification_manager_policy",
                    userMessage = "Do Not Disturb is now ${if (enable) "ON" else "OFF"}."
                )
            } else {
                ActionExecutionResult(
                    success = false,
                    toolName = "SYSTEM_DND",
                    target = if (enable) "Do Not Disturb ON" else "Do Not Disturb OFF",
                    methodUsed = "notification_manager_policy",
                    userMessage = "Do Not Disturb permission isn't granted yet — falling back to ringer mute or open Notification Policy Access.",
                    failureReason = "Notification Policy Access permission is not granted.",
                    rootCause = FailureRootCause.PERMISSION_DENIED,
                    recoverySuggestion = "Grant Do Not Disturb access or switch ringer to Silent"
                )
            }
        } catch (e: Exception) {
            ActionExecutionResult(
                success = false,
                toolName = "SYSTEM_DND",
                target = "Do Not Disturb",
                methodUsed = "notification_manager_policy",
                userMessage = "Do Not Disturb update failed: ${e.localizedMessage ?: "restricted"}.",
                failureReason = e.localizedMessage,
                rootCause = FailureRootCause.PERMISSION_DENIED
            )
        }
    }

    override fun setRingerModeVerified(mode: String): ActionExecutionResult {
        return try {
            val am = audioManager ?: return ActionExecutionResult(
                success = false,
                toolName = "SYSTEM_RINGER",
                target = mode,
                methodUsed = "audio_manager_ringer",
                userMessage = "AudioManager unavailable.",
                failureReason = "AUDIO_SERVICE returned null.",
                rootCause = FailureRootCause.UNAVAILABLE_HARDWARE
            )
            when (mode.lowercase()) {
                "silent" -> am.ringerMode = AudioManager.RINGER_MODE_SILENT
                "vibrate" -> am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                else -> am.ringerMode = AudioManager.RINGER_MODE_NORMAL
            }
            ActionExecutionResult(
                success = true,
                toolName = "SYSTEM_RINGER",
                target = mode,
                methodUsed = "audio_manager_ringer",
                userMessage = "Ringer switched to $mode."
            )
        } catch (e: SecurityException) {
            ActionExecutionResult(
                success = false,
                toolName = "SYSTEM_RINGER",
                target = mode,
                methodUsed = "audio_manager_ringer",
                userMessage = "Android blocked Silent ringer change without Do Not Disturb permission.",
                failureReason = e.localizedMessage ?: "SecurityException",
                rootCause = FailureRootCause.PERMISSION_DENIED
            )
        }
    }

    override fun setVolumePercentVerified(percent: Int): ActionExecutionResult {
        val clamped = percent.coerceIn(0, 100)
        setVolumePercent(clamped)
        return ActionExecutionResult(
            success = true,
            toolName = "SYSTEM_VOLUME",
            target = "$clamped%",
            methodUsed = "audio_manager_stream",
            userMessage = "Media volume set to $clamped%."
        )
    }

    override fun setBrightnessPercentVerified(percent: Int): ActionExecutionResult {
        val clamped = percent.coerceIn(5, 100)
        val canWrite = canWriteSettingsOverride?.invoke()
            ?: runCatching { Settings.System.canWrite(context) }.getOrDefault(false)
        if (canWrite) {
            applySystemBrightness(null, clamped / 100f)
        }
        return if (canWrite) {
            ActionExecutionResult(
                success = true,
                toolName = "SYSTEM_BRIGHTNESS",
                target = "$clamped%",
                methodUsed = "settings_system_brightness",
                userMessage = "System brightness adjusted to $clamped%, ${preferredAddr()}."
            )
        } else {
            ActionExecutionResult(
                success = false,
                toolName = "SYSTEM_BRIGHTNESS",
                target = "$clamped%",
                methodUsed = "missing_write_settings_permission",
                userMessage = "System-wide brightness cannot be modified yet because 'Modify system settings' permission is not granted, ${preferredAddr()}.",
                failureReason = "Settings.System.canWrite returned false.",
                rootCause = FailureRootCause.PERMISSION_DENIED
            )
        }
    }

    override fun setFlashlightVerified(enable: Boolean): ActionExecutionResult {
        val ok = setFlashlight(enable)
        return ActionExecutionResult(
            success = ok,
            toolName = "SYSTEM_TORCH",
            target = if (enable) "ON" else "OFF",
            methodUsed = "camera_manager_torch",
            userMessage = if (ok) "Flashlight turned ${if (enable) "ON" else "OFF"}." else "Camera torch hardware is unavailable on this device.",
            failureReason = if (ok) null else "No camera with FLASH_INFO_AVAILABLE or CameraManager blocked.",
            rootCause = if (ok) FailureRootCause.NONE else FailureRootCause.UNAVAILABLE_HARDWARE
        )
    }

    override fun openGalleryVerified(): ActionExecutionResult {
        val msg = openGalleryApp()
        val ok = !msg.contains("not found", true) && !msg.contains("not available", true)
        return ActionExecutionResult(
            success = ok,
            toolName = "DEVICE_APP_LAUNCH",
            target = "Gallery",
            methodUsed = "gallery_intent",
            userMessage = msg,
            rootCause = if (ok) FailureRootCause.NONE else FailureRootCause.NOT_INSTALLED
        )
    }

    override fun openFilesVerified(): ActionExecutionResult {
        val msg = openFilesApp()
        val ok = !msg.contains("couldn't find", true)
        return ActionExecutionResult(
            success = ok,
            toolName = "DEVICE_APP_LAUNCH",
            target = "Files",
            methodUsed = "files_intent",
            userMessage = msg,
            rootCause = if (ok) FailureRootCause.NONE else FailureRootCause.ACTIVITY_NOT_FOUND
        )
    }

    override fun openPlayStoreSearch(query: String): ActionExecutionResult {
        val msg = searchPlayStoreApp(query)
        return ActionExecutionResult(
            success = true,
            toolName = "PLAY_STORE_SEARCH",
            target = query,
            methodUsed = "play_store_intent",
            userMessage = msg
        )
    }

    override fun openUrlSafe(url: String, label: String): ActionExecutionResult {
        val ok = openUrlInBrowser(url)
        return ActionExecutionResult(
            success = ok,
            toolName = "WEB_OPEN",
            target = label,
            methodUsed = "browser_intent",
            userMessage = if (ok) "Opened $label in your browser." else "Could not open browser for $label.",
            failureReason = if (ok) null else "No browser Activity resolved URL.",
            rootCause = if (ok) FailureRootCause.NONE else FailureRootCause.ACTIVITY_NOT_FOUND
        )
    }

    @SuppressLint("MissingPermission")
    override fun inspectBluetoothDevicesDetailed(): List<BluetoothDeviceInfo> {
        val adapter = bluetoothAdapter ?: return emptyList()
        if (!hasBtConnectPermission()) return emptyList()
        val paired = runCatching { adapter.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        val audioConnected = isBluetoothAudioConnected()
        return paired.map { dev ->
            val name = runCatching { dev.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Paired Bluetooth Device"
            val address = runCatching { dev.address }.getOrDefault("")
            val majorClass = runCatching { dev.bluetoothClass?.majorDeviceClass }.getOrNull()
            val classLabel = classifyBluetoothMajorClass(majorClass)
            val battery = runCatching {
                val m = dev.javaClass.getMethod("getBatteryLevel")
                (m.invoke(dev) as? Int)?.takeIf { it in 0..100 }
            }.getOrNull()
            val connectedFlag = runCatching {
                val m = dev.javaClass.getMethod("isConnected")
                m.invoke(dev) as? Boolean
            }.getOrNull() ?: (audioConnected && classLabel.contains("Audio", ignoreCase = true))
            val bondLabel = bondStateLabel(runCatching { dev.bondState }.getOrDefault(BluetoothDevice.BOND_BONDED))

            BluetoothDeviceInfo(
                name = name,
                type = "Paired • $classLabel",
                signalStrength = if (connectedFlag) "Connected" else "Paired",
                address = address,
                bondStateLabel = bondLabel,
                deviceClassLabel = classLabel,
                isConnected = connectedFlag,
                batteryPercent = battery
            )
        }
    }

    @SuppressLint("MissingPermission")
    override fun pairBluetoothDeviceVerified(nameOrAddress: String): ActionExecutionResult {
        val adapter = bluetoothAdapter ?: return ActionExecutionResult(
            success = false,
            toolName = "BLUETOOTH_PAIR",
            target = nameOrAddress,
            methodUsed = "bluetooth_adapter",
            userMessage = "No Bluetooth hardware adapter found on this device.",
            failureReason = "BluetoothAdapter.getDefaultAdapter() returned null.",
            rootCause = FailureRootCause.UNAVAILABLE_HARDWARE
        )
        if (!hasBtConnectPermission()) {
            return ActionExecutionResult(
                success = false,
                toolName = "BLUETOOTH_PAIR",
                target = nameOrAddress,
                methodUsed = "bluetooth_connect_permission",
                userMessage = "Bluetooth permission (BLUETOOTH_CONNECT) is required before pairing devices.",
                failureReason = "Missing BLUETOOTH_CONNECT runtime permission.",
                rootCause = FailureRootCause.PERMISSION_DENIED
            )
        }
        if (!adapter.isEnabled) {
            openSystemConnectivitySettings("bluetooth")
            return ActionExecutionResult(
                success = false,
                toolName = "BLUETOOTH_PAIR",
                target = nameOrAddress,
                methodUsed = "bluetooth_settings_redirect",
                userMessage = "Bluetooth is OFF. Enable Bluetooth first — I opened Bluetooth Settings for you.",
                failureReason = "BluetoothAdapter is disabled.",
                rootCause = FailureRootCause.UNAVAILABLE_HARDWARE
            )
        }

        val cleanTarget = nameOrAddress.trim()
        val matchedBonded = adapter.bondedDevices.orEmpty().firstOrNull {
            it.address.equals(cleanTarget, ignoreCase = true) ||
                it.name.orEmpty().contains(cleanTarget, ignoreCase = true)
        }
        if (matchedBonded != null) {
            return ActionExecutionResult(
                success = true,
                toolName = "BLUETOOTH_PAIR",
                target = matchedBonded.name ?: cleanTarget,
                methodUsed = "already_bonded",
                userMessage = "\"${matchedBonded.name ?: cleanTarget}\" is already paired (${matchedBonded.address})."
            )
        }

        val isMac = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$").matches(cleanTarget)
        if (isMac) {
            val remote = runCatching { adapter.getRemoteDevice(cleanTarget.uppercase(java.util.Locale.ROOT)) }.getOrNull()
            if (remote != null) {
                val bondStarted = runCatching { remote.createBond() }.getOrDefault(false)
                if (bondStarted) {
                    return ActionExecutionResult(
                        success = true,
                        toolName = "BLUETOOTH_PAIR",
                        target = cleanTarget,
                        methodUsed = "remote_device_create_bond",
                        userMessage = "Pairing initiated for $cleanTarget — confirm the Android system pairing prompt on screen."
                    )
                }
            }
        }

        openSystemConnectivitySettings("bluetooth")
        return ActionExecutionResult(
            success = true,
            toolName = "BLUETOOTH_PAIR",
            target = cleanTarget.ifBlank { "Bluetooth Device" },
            methodUsed = "android_bluetooth_settings_pairing",
            userMessage = "Opened Android Bluetooth Settings to pair \"${cleanTarget.ifBlank { "new device" }}\" (Android requires system-level user confirmation to bond unseen Bluetooth addresses)."
        )
    }

    @SuppressLint("MissingPermission")
    override fun connectBluetoothAudioVerified(nameOrAddress: String): ActionExecutionResult {
        val adapter = bluetoothAdapter ?: return ActionExecutionResult(
            success = false,
            toolName = "BLUETOOTH_CONNECT",
            target = nameOrAddress,
            methodUsed = "bluetooth_adapter",
            userMessage = "Bluetooth hardware unavailable on this device.",
            rootCause = FailureRootCause.UNAVAILABLE_HARDWARE
        )
        if (!hasBtConnectPermission()) {
            return ActionExecutionResult(
                success = false,
                toolName = "BLUETOOTH_CONNECT",
                target = nameOrAddress,
                methodUsed = "bluetooth_connect_permission",
                userMessage = "Grant Bluetooth Connect permission first so I can inspect and connect paired audio devices.",
                rootCause = FailureRootCause.PERMISSION_DENIED
            )
        }
        var btTurnedOn = false
        if (!adapter.isEnabled) {
            runCatching {
                if (adapter.enable()) {
                    btTurnedOn = true
                }
            }
            if (!adapter.isEnabled && !btTurnedOn) {
                openSystemConnectivitySettings("bluetooth")
                return ActionExecutionResult(
                    success = false,
                    toolName = "BLUETOOTH_CONNECT",
                    target = nameOrAddress,
                    methodUsed = "bluetooth_disabled",
                    userMessage = "Bluetooth was off. Opened Bluetooth Settings so you can enable it and connect, ${preferredAddr()}.",
                    rootCause = FailureRootCause.UNAVAILABLE_HARDWARE
                )
            }
        }
        val clean = nameOrAddress.trim().lowercase(java.util.Locale.ROOT)
        val dev = adapter.bondedDevices.orEmpty().firstOrNull {
            clean.isNotBlank() && (it.address.equals(clean, true) || it.name.orEmpty().lowercase(java.util.Locale.ROOT).contains(clean))
        } ?: adapter.bondedDevices.orEmpty().firstOrNull {
            val n = it.name.orEmpty().lowercase(java.util.Locale.ROOT)
            n.contains("earbud") || n.contains("bud") || n.contains("airpod") || n.contains("headset") || n.contains("headphone") || n.contains("tws") || n.contains("wireless")
        } ?: adapter.bondedDevices.orEmpty().firstOrNull()
            ?: run {
                openSystemConnectivitySettings("bluetooth")
                return ActionExecutionResult(
                    success = false,
                    toolName = "BLUETOOTH_CONNECT",
                    target = clean,
                    methodUsed = "no_bonded_devices",
                    userMessage = "No paired Bluetooth audio device found matching \"$nameOrAddress\". Opened Bluetooth Settings so you can pair it first.",
                    rootCause = FailureRootCause.NOT_INSTALLED
                )
            }

        var proxyInvoked = false
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                runCatching {
                    val m = proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
                    m.invoke(proxy, dev)
                    proxyInvoked = true
                }
                adapter.closeProfileProxy(profile, proxy)
            }
            override fun onServiceDisconnected(profile: Int) {}
        }
        val profileOk = runCatching {
            adapter.getProfileProxy(context, listener, BluetoothProfile.A2DP) ||
                adapter.getProfileProxy(context, listener, BluetoothProfile.HEADSET)
        }.getOrDefault(false)

        if (!profileOk && !proxyInvoked) {
            openSystemConnectivitySettings("bluetooth")
        }
        val label = dev.name ?: dev.address
        val prefix = if (btTurnedOn) "Turned on Bluetooth and connecting to \"$label\"" else "Connecting to \"$label\""
        return ActionExecutionResult(
            success = true,
            toolName = "BLUETOOTH_CONNECT",
            target = label,
            methodUsed = if (profileOk) "bluetooth_a2dp_profile_proxy" else "bluetooth_settings_fallback",
            userMessage = if (profileOk) {
                "$prefix, ${preferredAddr()}."
            } else {
                "Opened Bluetooth Settings to connect \"$label\", ${preferredAddr()}."
            }
        )
    }

    @SuppressLint("MissingPermission")
    override fun disconnectBluetoothAudioVerified(nameOrAddress: String): ActionExecutionResult {
        val adapter = bluetoothAdapter ?: return ActionExecutionResult(
            success = false,
            toolName = "BLUETOOTH_DISCONNECT",
            target = nameOrAddress,
            methodUsed = "bluetooth_adapter",
            userMessage = "Bluetooth hardware unavailable on this device.",
            rootCause = FailureRootCause.UNAVAILABLE_HARDWARE
        )
        if (!hasBtConnectPermission()) {
            return ActionExecutionResult(
                success = false,
                toolName = "BLUETOOTH_DISCONNECT",
                target = nameOrAddress,
                methodUsed = "bluetooth_connect_permission",
                userMessage = "Bluetooth permission required to manage connected devices.",
                rootCause = FailureRootCause.PERMISSION_DENIED
            )
        }
        val clean = nameOrAddress.trim()
        val dev = adapter.bondedDevices.orEmpty().firstOrNull {
            clean.isNotBlank() && (it.address.equals(clean, true) || it.name.orEmpty().contains(clean, true))
        } ?: adapter.bondedDevices.orEmpty().firstOrNull()

        if (dev != null) {
            val listener = object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    runCatching {
                        val m = proxy.javaClass.getMethod("disconnect", BluetoothDevice::class.java)
                        m.invoke(proxy, dev)
                    }
                    adapter.closeProfileProxy(profile, proxy)
                }
                override fun onServiceDisconnected(profile: Int) {}
            }
            runCatching {
                adapter.getProfileProxy(context, listener, BluetoothProfile.A2DP)
                adapter.getProfileProxy(context, listener, BluetoothProfile.HEADSET)
            }
            return ActionExecutionResult(
                success = true,
                toolName = "BLUETOOTH_DISCONNECT",
                target = dev.name ?: dev.address,
                methodUsed = "bluetooth_profile_disconnect",
                userMessage = "Sent disconnect request for \"${dev.name ?: dev.address}\". If Android holds the system audio route, use Bluetooth Settings."
            )
        }
        openSystemConnectivitySettings("bluetooth")
        return ActionExecutionResult(
            success = false,
            toolName = "BLUETOOTH_DISCONNECT",
            target = clean,
            methodUsed = "bluetooth_settings_fallback",
            userMessage = "No matching paired device found for \"$clean\"; opened Bluetooth Settings.",
            rootCause = FailureRootCause.NOT_INSTALLED
        )
    }

    @SuppressLint("MissingPermission")
    override fun diagnoseBluetoothStatus(): String {
        val adapter = bluetoothAdapter ?: return "Bluetooth Diagnostics: No Bluetooth radio present on this hardware."
        val enabled = runCatching { adapter.isEnabled }.getOrDefault(false)
        val hasConnect = hasBtConnectPermission()
        val hasScan = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
        val pairedCount = if (hasConnect) runCatching { adapter.bondedDevices?.size ?: 0 }.getOrDefault(0) else 0
        val audioConnected = isBluetoothAudioConnected()

        return buildString {
            append("**Universal Device Connectivity & Bluetooth Diagnostics**\n")
            append("• Adapter State: ${if (enabled) "ON" else "OFF"}\n")
            append("• Permissions: Connect=${if (hasConnect) "GRANTED" else "DENIED"} | Scan=${if (hasScan) "GRANTED" else "DENIED"}\n")
            append("• Paired Devices: $pairedCount | Audio Route Active: ${if (audioConnected) "YES (A2DP/Headset)" else "No active BT audio"}\n")
            val tips = buildList {
                if (!enabled) add("Turn Bluetooth ON first.")
                if (!hasConnect || !hasScan) add("Grant Nearby Devices / Bluetooth permissions in App Settings.")
                if (enabled && hasConnect && pairedCount == 0) add("Put headset/PC/speaker into pairing mode and tap Pair.")
                if (enabled && pairedCount > 0 && !audioConnected) add("If audio doesn't play on earbuds, tap Connect or switch Media Output in Android Quick Settings.")
            }
            if (tips.isNotEmpty()) {
                append("• Troubleshooting: ${tips.joinToString(" ")}")
            } else {
                append("• Status: Bluetooth stack healthy & ready for audio/file transfer.")
            }
        }
    }

    override fun shareFilesViaBluetoothOrNearbyVerified(
        filePaths: List<String>,
        channel: String
    ): ActionExecutionResult {
        val existingFiles = filePaths.map { File(it) }.filter { it.exists() && it.isFile }
        if (existingFiles.isEmpty()) {
            return ActionExecutionResult(
                success = false,
                toolName = "FILE_SHARE",
                target = channel,
                methodUsed = "file_exists_check",
                userMessage = "Selected file(s) no longer exist on device storage.",
                rootCause = FailureRootCause.NOT_INSTALLED
            )
        }

        val targetPkg = when {
            channel.contains("xender", true) -> "cn.xender"
            channel.contains("whatsapp", true) -> "com.whatsapp"
            channel.contains("bluetooth", true) -> "com.android.bluetooth"
            else -> null
        }

        return try {
            val uris = ArrayList<Uri>(existingFiles.map { file ->
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            })
            val intent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = "*/*"
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "*/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                }
            }.apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                if (!targetPkg.isNullOrBlank()) setPackage(targetPkg)
            }

            if (!targetPkg.isNullOrBlank() && intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                ActionExecutionResult(
                    success = true,
                    toolName = "FILE_SHARE",
                    target = "$targetPkg (${existingFiles.size} file(s))",
                    methodUsed = "direct_package_fileprovider",
                    userMessage = "Opened $channel transfer with ${existingFiles.size} file(s) attached via FileProvider."
                )
            } else {
                val chooser = Intent.createChooser(
                    intent.apply { setPackage(null) },
                    "Send ${existingFiles.size} file(s) via Bluetooth / Nearby / Share"
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
                ActionExecutionResult(
                    success = true,
                    toolName = "FILE_SHARE",
                    target = "${existingFiles.size} file(s)",
                    methodUsed = "android_share_chooser_fallback",
                    userMessage = "Opened Android Share Sheet for ${existingFiles.size} file(s) — pick Bluetooth, Quick Share, Xender, or any installed app."
                )
            }
        } catch (e: Exception) {
            ActionExecutionResult(
                success = false,
                toolName = "FILE_SHARE",
                target = channel,
                methodUsed = "fileprovider_share",
                userMessage = "Could not launch file share intent: ${e.localizedMessage ?: "error"}.",
                failureReason = e.localizedMessage,
                rootCause = FailureRootCause.ACTIVITY_NOT_FOUND
            )
        }
    }

    private fun hasBtConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    private fun classifyBluetoothMajorClass(major: Int?): String = when (major) {
        android.bluetooth.BluetoothClass.Device.Major.AUDIO_VIDEO -> "Audio / Headphones / Speaker"
        android.bluetooth.BluetoothClass.Device.Major.COMPUTER -> "Computer / Laptop"
        android.bluetooth.BluetoothClass.Device.Major.PHONE -> "Phone"
        android.bluetooth.BluetoothClass.Device.Major.WEARABLE -> "Wearable / Watch"
        android.bluetooth.BluetoothClass.Device.Major.PERIPHERAL -> "Keyboard / Mouse / Input"
        android.bluetooth.BluetoothClass.Device.Major.HEALTH -> "Health Sensor"
        else -> "Bluetooth Device"
    }

    private fun bondStateLabel(bondState: Int): String = when (bondState) {
        BluetoothDevice.BOND_BONDED -> "Paired"
        BluetoothDevice.BOND_BONDING -> "Pairing..."
        else -> "Unpaired"
    }

    @SuppressLint("QueryPermissionsNeeded")
    override fun discoverAppsByCategory(category: String): List<InstalledAppInfo> {
        val norm = category.lowercase().trim()
        if (norm.contains("music") || norm.contains("audio")) return discoverMusicPlayerApps()
        if (norm.contains("messag") || norm.contains("chat") || norm.contains("sms")) return discoverMessagingApps()

        val pm = context.packageManager
        val out = linkedMapOf<String, InstalledAppInfo>()
        val probeIntent = when {
            norm.contains("browser") || norm.contains("web") ->
                Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_BROWSER) }
            norm.contains("email") || norm.contains("mail") ->
                Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
            norm.contains("calendar") || norm.contains("schedule") ->
                Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_CALENDAR) }
            norm.contains("camera") ->
                Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            norm.contains("phone") || norm.contains("call") || norm.contains("dial") ->
                Intent(Intent.ACTION_DIAL)
            norm.contains("map") || norm.contains("nav") ->
                Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=map"))
            norm.contains("file") || norm.contains("download") ->
                Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
            else -> null
        }

        if (probeIntent != null) {
            runCatching {
                pm.queryIntentActivities(probeIntent, 0).forEach { info ->
                    val pkg = info.activityInfo?.packageName ?: return@forEach
                    val label = runCatching { info.loadLabel(pm).toString().trim() }.getOrDefault(pkg).ifBlank { pkg }
                    out[pkg] = InstalledAppInfo(pkg, label, setOf(norm.uppercase()))
                }
            }
        }
        val registryCat = when {
            norm.contains("bank") || norm.contains("pay") || norm.contains("finan") -> com.example.intelligence.AppFunctionalCategory.FINANCE_PAYMENT
            norm.contains("social") -> com.example.intelligence.AppFunctionalCategory.SOCIAL
            norm.contains("video") -> com.example.intelligence.AppFunctionalCategory.MEDIA_VIDEO
            norm.contains("product") -> com.example.intelligence.AppFunctionalCategory.PRODUCTIVITY
            norm.contains("shop") -> com.example.intelligence.AppFunctionalCategory.SHOPPING
            else -> null
        }
        if (registryCat != null) {
            com.example.intelligence.AndroidAppCapabilityRegistry
                .getInstance(context)
                .toInstalledAppInfos(registryCat)
                .forEach { info -> out.putIfAbsent(info.packageName, info) }
        }
        return out.values.toList()
    }

    override fun openBrowserVerified(url: String?): ActionExecutionResult {
        val targetUrl = url?.trim()?.takeIf { it.isNotBlank() } ?: "https://www.google.com"
        val finalUrl = if (targetUrl.startsWith("http://") || targetUrl.startsWith("https://")) targetUrl else "https://$targetUrl"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(finalUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val browserApps = discoverAppsByCategory("browser")
        return if (startLaunchIntentSafely(intent)) {
            val preferredLabel = browserApps.firstOrNull()?.label ?: "Browser"
            ActionExecutionResult(
                success = true,
                toolName = "BROWSER_OPEN",
                target = finalUrl,
                methodUsed = "android_view_https",
                packageLaunched = browserApps.firstOrNull()?.packageName,
                userMessage = "Opened $finalUrl in $preferredLabel, ${preferredAddr()}."
            )
        } else {
            ActionExecutionResult(
                success = false,
                toolName = "BROWSER_OPEN",
                target = finalUrl,
                methodUsed = "android_view_https",
                userMessage = "No installed web browser was found to open $finalUrl.",
                failureReason = "No activity handled ACTION_VIEW for https.",
                rootCause = FailureRootCause.NOT_INSTALLED
            )
        }
    }

    override fun openEmailComposerVerified(
        recipientEmail: String,
        subject: String,
        body: String
    ): ActionExecutionResult {
        val resolvedEmail = if (recipientEmail.contains("@") || recipientEmail.isBlank()) recipientEmail else {
            findContactOutcome(recipientEmail).let { it.exactMatch ?: it.ambiguousCandidate }?.emailAddress ?: recipientEmail
        }
        val emailApps = discoverAppsByCategory("email")
        if (emailApps.isEmpty() && context.packageManager.getLaunchIntentForPackage("com.google.android.gm") == null) {
            return ActionExecutionResult(
                success = false,
                toolName = "EMAIL_COMPOSER",
                target = resolvedEmail.ifBlank { "Email" },
                methodUsed = "mailto_probe",
                userMessage = "No email app (like Gmail or Outlook) is installed on this device.",
                failureReason = "Zero activities handle mailto: intent.",
                rootCause = FailureRootCause.NOT_INSTALLED
            )
        }
        val msg = openEmailDraft(resolvedEmail, subject, body)
        val ok = !msg.startsWith("No email app", ignoreCase = true)
        return ActionExecutionResult(
            success = ok,
            toolName = "EMAIL_COMPOSER",
            target = resolvedEmail.ifBlank { "Email Draft" },
            methodUsed = "mailto_intent",
            packageLaunched = emailApps.firstOrNull()?.packageName,
            userMessage = msg,
            failureReason = if (ok) null else msg,
            rootCause = if (ok) FailureRootCause.NONE else FailureRootCause.ACTIVITY_NOT_FOUND
        )
    }

    override fun openSmsComposerVerified(
        recipientOrNumber: String,
        body: String
    ): ActionExecutionResult {
        val msg = openSmsDraft(recipientOrNumber, body)
        val ok = !msg.startsWith("Could not", ignoreCase = true)
        return ActionExecutionResult(
            success = ok,
            toolName = "SMS_COMPOSER",
            target = recipientOrNumber.ifBlank { "Messages" },
            methodUsed = "smsto_intent",
            packageLaunched = discoverMessagingApps().firstOrNull()?.packageName,
            userMessage = msg,
            failureReason = if (ok) null else msg,
            rootCause = if (ok) FailureRootCause.NONE else FailureRootCause.ACTIVITY_NOT_FOUND
        )
    }

    override fun dialOrCallVerified(recipientOrNumber: String): ActionExecutionResult {
        val msg = callContactByName(recipientOrNumber)
        val lower = msg.lowercase()
        val ok = lower.contains("calling ") || lower.contains("dial") || lower.contains("opening ")
        val root = when {
            ok -> FailureRootCause.NONE
            lower.contains("permission") || lower.contains("grant") -> FailureRootCause.PERMISSION_DENIED
            lower.contains("couldn't find") || lower.contains("no ") -> FailureRootCause.NOT_INSTALLED
            else -> FailureRootCause.ACTIVITY_NOT_FOUND
        }
        return ActionExecutionResult(
            success = ok,
            toolName = "PHONE_CALL",
            target = recipientOrNumber,
            methodUsed = "telephony_call_or_dial",
            userMessage = msg,
            failureReason = if (ok) null else msg,
            rootCause = root
        )
    }

    override fun openCameraVerified(): ActionExecutionResult {
        val camApps = discoverAppsByCategory("camera")
        val launchIntent = camApps.firstOrNull()?.packageName?.let { pkg ->
            context.packageManager.getLaunchIntentForPackage(pkg)
        } ?: Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (startLaunchIntentSafely(launchIntent)) {
            ActionExecutionResult(
                success = true,
                toolName = "CAMERA_LAUNCH",
                target = camApps.firstOrNull()?.label ?: "Camera",
                methodUsed = "camera_launch",
                packageLaunched = camApps.firstOrNull()?.packageName,
                userMessage = "Opening Camera, ${preferredAddr()}!"
            )
        } else {
            ActionExecutionResult(
                success = false,
                toolName = "CAMERA_LAUNCH",
                target = "Camera",
                methodUsed = "camera_launch",
                userMessage = "Could not open a Camera app on this device.",
                failureReason = "No camera activity resolved.",
                rootCause = FailureRootCause.ACTIVITY_NOT_FOUND
            )
        }
    }

    override fun createCalendarEventVerified(title: String, beginTimeMillis: Long): ActionExecutionResult {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = android.provider.CalendarContract.Events.CONTENT_URI
            putExtra(android.provider.CalendarContract.Events.TITLE, title.ifBlank { "JARVIS Event" })
            putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginTimeMillis)
            putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, beginTimeMillis + 3_600_000L)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (startLaunchIntentSafely(intent)) {
            ActionExecutionResult(
                success = true,
                toolName = "CALENDAR_INSERT",
                target = title,
                methodUsed = "calendar_insert_intent",
                packageLaunched = discoverAppsByCategory("calendar").firstOrNull()?.packageName,
                userMessage = "Opened Calendar to save \"$title\", ${preferredAddr()}."
            )
        } else {
            ActionExecutionResult(
                success = false,
                toolName = "CALENDAR_INSERT",
                target = title,
                methodUsed = "calendar_insert_intent",
                userMessage = "No Calendar app handled event creation on this device.",
                failureReason = "Calendar ACTION_INSERT failed.",
                rootCause = FailureRootCause.NOT_INSTALLED
            )
        }
    }

    /**
     * Queries Android UsageStatsManager strictly gated on PACKAGE_USAGE_STATS AppOps permission.
     * Returns Triple(packageName, foregroundTimeMillis, lastTimeUsedMillis).
     */
    fun queryUsageStatsTopApps(hoursBack: Int = 24): List<Triple<String, Long, Long>> {
        if (!JarvisPermissionManager(context).isUsageStatsGranted()) return emptyList()
        return runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? android.app.usage.UsageStatsManager
                ?: return emptyList()
            val end = System.currentTimeMillis()
            val start = end - (hoursBack.coerceIn(1, 168) * 3_600_000L)
            val stats = usm.queryUsageStats(android.app.usage.UsageStatsManager.INTERVAL_DAILY, start, end).orEmpty()
            stats.filter { it.totalTimeInForeground > 0L && it.packageName != context.packageName }
                .sortedByDescending { it.totalTimeInForeground }
                .take(10)
                .map { Triple(it.packageName, it.totalTimeInForeground, it.lastTimeUsed) }
        }.getOrDefault(emptyList())
    }

    override fun getRecentAppUsageSummary(hoursBack: Int): ActionExecutionResult {
        if (!JarvisPermissionManager(context).isUsageStatsGranted()) {
            return ActionExecutionResult(
                success = false,
                toolName = "USAGE_STATS",
                target = "${hoursBack}h App Usage",
                methodUsed = "usage_stats_permission_check",
                userMessage = "Usage Access permission isn't granted yet, ${preferredAddr()}. Enable 'Usage access' for JARVIS in Settings so I can read app usage and screen time.",
                failureReason = "PACKAGE_USAGE_STATS not granted via AppOpsManager.",
                rootCause = FailureRootCause.PERMISSION_DENIED,
                recoverySuggestion = "Grant Usage Access in Android Settings"
            )
        }
        val top = queryUsageStatsTopApps(hoursBack)
        if (top.isEmpty()) {
            return ActionExecutionResult(
                success = true,
                toolName = "USAGE_STATS",
                target = "${hoursBack}h App Usage",
                methodUsed = "usage_stats_manager",
                userMessage = "Usage Access is enabled, and no third-party foreground app usage was recorded in the past ${hoursBack}h yet."
            )
        }
        val summary = buildString {
            append("**Most Used Apps (Last ${hoursBack}h)**\n")
            top.take(6).forEachIndexed { idx, (pkg, ms, _) ->
                val mins = (ms / 60_000L).coerceAtLeast(1L)
                append("${idx + 1}. **${resolveAppLabel(pkg)}** — ${mins} min foreground\n")
            }
        }.trim()
        return ActionExecutionResult(
            success = true,
            toolName = "USAGE_STATS",
            target = "${hoursBack}h App Usage",
            methodUsed = "usage_stats_manager",
            userMessage = summary
        )
    }

    override fun setAlarmVerified(hour24: Int, minute: Int, label: String): ActionExecutionResult {
        val msg = setAlarm(hour24, minute, label)
        val ok = msg.startsWith("Alarm set", ignoreCase = true)
        return ActionExecutionResult(
            success = ok,
            toolName = "CLOCK_ALARM",
            target = String.format(java.util.Locale.US, "%02d:%02d", hour24.coerceIn(0, 23), minute.coerceIn(0, 59)),
            methodUsed = "alarm_clock_intent",
            userMessage = msg,
            failureReason = if (ok) null else msg,
            rootCause = if (ok) FailureRootCause.NONE else FailureRootCause.ACTIVITY_NOT_FOUND
        )
    }

    override fun setTimerVerified(seconds: Int, label: String): ActionExecutionResult {
        val msg = setTimer(seconds, label)
        val ok = msg.startsWith("Countdown timer started", ignoreCase = true)
        return ActionExecutionResult(
            success = ok,
            toolName = "CLOCK_TIMER",
            target = "${seconds}s",
            methodUsed = "timer_clock_intent",
            userMessage = msg,
            failureReason = if (ok) null else msg,
            rootCause = if (ok) FailureRootCause.NONE else FailureRootCause.ACTIVITY_NOT_FOUND
        )
    }

    private fun resolveAppLabel(packageName: String): String {
        val pm = context.packageManager
        return runCatching {
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString().trim()
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }

    private fun startLaunchIntentSafely(intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Activity launch blocked or unavailable", e)
            false
        }
    }
}
