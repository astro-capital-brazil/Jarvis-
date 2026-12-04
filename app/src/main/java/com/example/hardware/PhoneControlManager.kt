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
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.intelligence.ActionExecutionResult
import com.example.intelligence.FailureRootCause
import com.example.intelligence.InstalledAppInfo
import com.example.intelligence.JarvisDevicePort
import com.example.model.BluetoothDeviceInfo
import java.io.File

private const val TAG = "PhoneControlManager"

class PhoneControlManager(private val context: Context) : JarvisDevicePort {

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

    fun getBatteryPercent(): Int {
        return try {
            val level = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100
            if (level in 0..100) level else 100
        } catch (_: Throwable) {
            100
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

        val hasScanPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }

        try {
            val paired = adapter.bondedDevices.orEmpty()
            for (dev in paired) {
                onDeviceFound(
                    BluetoothDeviceInfo(
                        name = dev.name ?: "Unknown Device",
                        type = "Paired Bluetooth",
                        signalStrength = "Connected / Paired"
                    )
                )
            }
        } catch (_: Exception) {}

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
                            onDeviceFound(
                                BluetoothDeviceInfo(
                                    name = device.name ?: "Nearby Device",
                                    type = "Bluetooth LE / Audio",
                                    signalStrength = "$rssi dBm"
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

        val candidates = mutableListOf<com.example.viewmodel.ContactEntryCandidate>()
        var cursor: Cursor? = null
        try {
            cursor = context.contentResolver.query(
                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null,
                null,
                null
            )
            while (cursor != null && cursor.moveToNext()) {
                val n = cursor.getString(0)?.trim().orEmpty()
                val num = cursor.getString(1)?.trim().orEmpty()
                if (n.isNotBlank() && num.isNotBlank()) {
                    candidates.add(com.example.viewmodel.ContactEntryCandidate(n, num))
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Contact search failed", e)
        } finally {
            cursor?.close()
        }
        return com.example.viewmodel.JarvisContactMatcher.resolveBestContact(cleanName, candidates, recentNames)
    }

    fun findContactNumber(
        contactQuery: String,
        recentNames: List<String> = emptyList()
    ): Pair<String, String>? {
        val outcome = findContactOutcome(contactQuery, recentNames)
        val pick = outcome.exactMatch ?: outcome.ambiguousCandidate
        return pick?.let { it.displayName to it.phoneNumber }
    }

    fun openExternalApp(appName: String): String {
        val lower = appName.lowercase().trim()
        return try {
            when {
                lower.contains("gallery") || lower.contains("photos") -> {
                    val galleryIntent = Intent(Intent.ACTION_VIEW).apply {
                        type = "image/*"
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (galleryIntent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(galleryIntent)
                        "Opening your Gallery right away, Boss!"
                    } else {
                        val photosPkg = context.packageManager.getLaunchIntentForPackage("com.google.android.apps.photos")
                        if (photosPkg != null) {
                            photosPkg.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(photosPkg)
                            "Opening Photos Gallery, Boss!"
                        } else {
                            "Gallery app not found on this device, Boss."
                        }
                    }
                }
                lower.contains("music") || lower == "player" -> openMusicApp()
                lower.contains("whatsapp") -> launchByPackage("com.whatsapp", "WhatsApp")
                lower.contains("xender") -> launchByPackage("cn.xender", "Xender")
                lower.contains("play store") || lower.contains("playstore") ->
                    launchByPackage("com.android.vending", "Google Play Store")
                lower.contains("gmail") || lower == "email" || lower == "mail" ->
                    launchByPackage("com.google.android.gm", "Gmail")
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
                    "Opening Settings, Boss!"
                }
                lower.contains("camera") -> {
                    val camIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (camIntent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(camIntent)
                        "Opening Camera, Boss!"
                    } else {
                        "Camera app not available."
                    }
                }
                else -> launchInstalledAppByLabel(appName)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to launch external app $appName", e)
            "I tried opening $appName, Boss, but Android blocked it or it isn't installed yet."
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
            "Opening $displayName, Boss!"
        }.getOrNull()
    }

    private fun launchByPackage(pkg: String, displayName: String): String {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
        return if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "Opening $displayName, Boss!"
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
                return "Opening ${exactLauncher.loadLabel(pm)} right away, Boss!"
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
                    return "Opening ${pm.getApplicationLabel(appInfo)} right away, Boss!"
                }
            }
        }
        return "I couldn't find $query installed on your phone, Boss."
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
                "Opened Play Store for $label, Boss — JARVIS Accessibility Assist is checking for the Update button automatically!"
            } else {
                "Opened Play Store for $label, Boss! Enable JARVIS Deep Control Accessibility once if you want me to auto-tap Update/Install for you."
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
                "Opened Play Store for \"$clean\", Boss — Accessibility Assist will tap Install/Update when ready!"
            } else {
                "Opened Play Store to download/install \"$clean\", Boss! Tap Install right there."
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
            "Downloading \"$fileName\" via Android Download Manager — check notification shade, Boss!"
        } catch (e: Exception) {
            openUrlInBrowser(rawUrl)
            "Direct download needed browser redirect (${e.localizedMessage ?: "fallback"}), opened link for you, Boss!"
        }
    }

    /**
     * Upgrade 17 & 25: Real Android FileProvider share to WhatsApp, Xender, Bluetooth, or universal Share sheet.
     */
    fun shareFileViaApp(filePath: String, mimeType: String = "application/pdf", targetPackage: String? = null): String {
        val file = File(filePath)
        if (!file.exists()) {
            return "File no longer exists on device storage, Boss."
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
                "Sharing \"${file.name}\" directly via $targetPackage, Boss!"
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
        val keyCode = when (action.lowercase()) {
            "next" -> android.view.KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev" -> android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "pause" -> android.view.KeyEvent.KEYCODE_MEDIA_PAUSE
            "play" -> android.view.KeyEvent.KEYCODE_MEDIA_PLAY
            "stop" -> android.view.KeyEvent.KEYCODE_MEDIA_STOP
            else -> android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        return try {
            val am = audioManager ?: return "Audio controller unavailable, Boss."
            val down = android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, keyCode)
            val up = android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, keyCode)
            am.dispatchMediaKeyEvent(down)
            am.dispatchMediaKeyEvent(up)
            when (action.lowercase()) {
                "next" -> "Skipped to the next track, Boss!"
                "previous", "prev" -> "Returned to the previous track, Boss!"
                "pause" -> "Media paused, Boss."
                "play" -> "Media playing now, Boss!"
                else -> "Media playback toggled, Boss!"
            }
        } catch (e: Exception) {
            Log.w(TAG, "Media key dispatch failed", e)
            "Sent the media command, Boss, but the player didn't respond. Try opening your music or video app first."
        }
    }

    fun playSpecificSong(songQuery: String): String {
        val clean = songQuery.trim()
        if (clean.isEmpty()) return controlMediaPlayback("play")
        return try {
            val mediaIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                putExtra(android.app.SearchManager.QUERY, clean)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (mediaIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(mediaIntent)
                "Searching and playing \"$clean\" on your music app, Boss!"
            } else {
                val ytUrl = "https://www.youtube.com/results?search_query=" +
                    java.net.URLEncoder.encode(clean, "UTF-8")
                openUrlInBrowser(ytUrl)
                "Opening \"$clean\" search for you, Boss!"
            }
        } catch (e: Exception) {
            Log.w(TAG, "Play specific song failed", e)
            "Searching your music player for \"$clean\", Boss!"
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
                        return "Answered the call for you, Boss!"
                    } else if (!accept && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        @Suppress("DEPRECATION")
                        tm.endCall()
                        return "Ended the call, Boss."
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "TelecomManager call control failed", e)
            }
        }

        val notifOk = JarvisNotificationListenerService.activeInstance?.tryActionActiveCall(accept) == true
        if (notifOk) {
            return if (accept) "Answered the call via notification control, Boss!" else "Declined the call, Boss."
        }

        return if (accept) {
            "Boss, please grant Phone permission once or Notification Access so I can answer incoming calls directly."
        } else {
            "Boss, please grant Phone permission once or Notification Access so I can decline incoming calls directly."
        }
    }

    @SuppressLint("MissingPermission")
    fun callContactByName(contactQuery: String): String {
        val cleanName = contactQuery.trim()
        if (cleanName.isBlank()) return "Tell me who you'd like to call, Boss."

        val digitsOnly = cleanName.replace(Regex("[^0-9+]"), "")
        if (digitsOnly.length >= 7 && cleanName.none { it.isLetter() }) {
            return placeOrDialNumber(cleanName, digitsOnly)
        }

        val hasContactsPerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasContactsPerm) {
            return "Boss, grant Contacts permission once inside Permissions so I can look up $cleanName and place the call!"
        }

        val match = findContactNumber(cleanName)
            ?: return "I couldn't find \"$cleanName\" in your contacts, Boss."
        return placeOrDialNumber(match.first, match.second)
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
            if (hasCallPerm) "Calling $label ($phoneNumber) now, Boss!" else "Opening dialer for $label ($phoneNumber), Boss!"
        } catch (e: Exception) {
            Log.w(TAG, "Unable to initiate call", e)
            "Could not dial $label right now, Boss."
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

    fun getActiveForegroundLabel(): String {
        val pkg = JarvisAccessibilityService.activeInstance?.rootInActiveWindow?.packageName?.toString()
            ?.takeIf { it.isNotBlank() }
            ?: JarvisAccessibilityService.lastForegroundPackage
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
            else -> pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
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
                ?: "Android doesn't allow direct toggling here, Boss, so I've opened the settings screen for you to switch it."
        } catch (e: Exception) {
            Log.w(TAG, "Failed to open settings action $action", e)
            return "Android prevented opening that settings screen automatically, Boss."
        }
    }

    @Suppress("DEPRECATION")
    fun controlWifi(enable: Boolean): String {
        try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && wm != null) {
                if (wm.setWifiEnabled(enable)) {
                    return "All set, Boss! Wi-Fi is now ${if (enable) "ON" else "OFF"}."
                }
            }
            if (hasWriteSecureSettings()) {
                Settings.Global.putInt(context.contentResolver, Settings.Global.WIFI_ON, if (enable) 1 else 0)
                if (wm != null && wm.setWifiEnabled(enable)) {
                    return "All set, Boss! Wi-Fi is now ${if (enable) "ON" else "OFF"}."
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
                return "All set, Boss! Mobile Data is now ${if (enable) "ON" else "OFF"}."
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
                "Opened Mobile Data settings and JARVIS Accessibility Assist is toggling it $stateWord for you, Boss."
            } else {
                "Android requires manual confirmation for Mobile Data — opened Data settings so you can tap $stateWord."
            }
        } catch (_: Exception) {
            openSettingsIntent(
                Settings.ACTION_WIRELESS_SETTINGS,
                "Opened Wireless settings so you can switch Mobile Data $stateWord, Boss."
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
                    return "All set, Boss! Hotspot is now ${if (enable) "ON" else "OFF"}."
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
                    "Opened Hotspot settings and JARVIS Accessibility Assist is toggling Hotspot $stateWord, Boss."
                } else {
                    "Opened Hotspot settings — switch Hotspot $stateWord right there, Boss."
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
                return "All set, Boss! Airplane Mode is now ${if (enable) "ON" else "OFF"}."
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
        val adapter = bluetoothAdapter ?: return "Bluetooth hardware unavailable on this device, Boss."
        val hasConnectPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADMIN) == PackageManager.PERMISSION_GRANTED
        }
        if (hasConnectPerm) {
            try {
                val ok = if (enable) adapter.enable() else adapter.disable()
                if (ok) {
                    return "All set, Boss! Bluetooth is now ${if (enable) "ON" else "OFF"}."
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
                "All set, Boss! Auto-rotate updated."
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
                "All set, Boss! Adaptive brightness updated."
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
                return "All set, Boss! Dark Mode is ${if (enable) "ON" else "OFF"}."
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
            "Opened Display settings to switch Dark Mode ${if (enable) "ON" else "OFF"}, Boss."
        )
    }

    fun controlEyeProtection(enable: Boolean): String {
        if (hasWriteSecureSettings()) {
            try {
                Settings.Secure.putInt(context.contentResolver, "night_display_activated", if (enable) 1 else 0)
                return "All set, Boss! Eye Protection is ${if (enable) "ON" else "OFF"}."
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
                "Opened Eye Comfort / Night Light settings and JARVIS Assist is toggling it ${if (enable) "ON" else "OFF"}, Boss."
            } else {
                "Opened Eye Comfort / Night Light settings so you can toggle it ${if (enable) "ON" else "OFF"}, Boss."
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
            return "All set, Boss! Ringer switched to $mode."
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
                return "All set, Boss! Do Not Disturb is now ${if (enable) "ON" else "OFF"}."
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
                return "All set, Boss! Battery Saver is now ${if (enable) "ON" else "OFF"}."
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
                    "Opened WhatsApp chat for ${contactMatch.first} with your message ready, Boss!"
                }
            } else {
                "Opened WhatsApp with your draft ready — select $recipient or enable Accessibility Assist for hands-free sending."
            }
        } catch (e: Exception) {
            Log.w(TAG, "WhatsApp intent failed", e)
            openExternalApp("WhatsApp")
        }
    }

    fun tapScreenElement(label: String): String {
        val acc = JarvisAccessibilityService.activeInstance
            ?: return openSettingsIntent(
                Settings.ACTION_ACCESSIBILITY_SETTINGS,
                "Enable JARVIS Deep Control Accessibility once so I can tap buttons inside other apps, Boss."
            )
        val ok = acc.clickNodeByText(label.trim())
        return if (ok) {
            "Tapped \"$label\" on screen, Boss."
        } else {
            "Couldn't find an interactive button matching \"$label\" on the current screen, Boss."
        }
    }

    fun typeIntoFocusedField(textToType: String, hint: String? = null): String {
        val acc = JarvisAccessibilityService.activeInstance
            ?: return openSettingsIntent(
                Settings.ACTION_ACCESSIBILITY_SETTINGS,
                "Enable JARVIS Deep Control Accessibility once so I can type into fields inside other apps, Boss."
            )
        val ok = acc.inputTextIntoNode(hint, textToType)
        return if (ok) {
            "Typed \"$textToType\" into the active field, Boss."
        } else {
            "No editable input box is currently active on screen, Boss."
        }
    }

    fun scrollActiveWindow(forward: Boolean): String {
        val acc = JarvisAccessibilityService.activeInstance
            ?: return openSettingsIntent(
                Settings.ACTION_ACCESSIBILITY_SETTINGS,
                "Enable JARVIS Deep Control Accessibility once so I can scroll inside apps, Boss."
            )
        val ok = acc.scrollWindow(forward)
        val dir = if (forward) "down" else "up"
        return if (ok) "Scrolled $dir on screen, Boss." else "Nothing scrollable on this screen right now, Boss."
    }

    fun openGalleryApp(): String {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Opening Gallery / Photos, Boss!"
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
            "Opening Files Manager, Boss!"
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
                return "Opening your Music Player, Boss!"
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
                return "Opening $label, Boss!"
            }
        }

        return try {
            val intent = Intent(MediaStore.INTENT_ACTION_MUSIC_PLAYER).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Opening Music Player, Boss!"
        } catch (_: Exception) {
            "Couldn't find an installed Music Player on your device, Boss."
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
                "All set, Boss! Screen timeout updated to $label."
            } else {
                openSettingsIntent(
                    Settings.ACTION_DISPLAY_SETTINGS,
                    "Grant 'Modify system settings' permission once or pick Screen Timeout inside Display settings, Boss."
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
            String.format(java.util.Locale.US, "Alarm set for %02d:%02d (%s), Boss!", hr, min, label)
        } catch (e: Exception) {
            Log.w(TAG, "Set alarm failed", e)
            "Couldn't schedule the system alarm automatically, Boss — open your Clock app to confirm."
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
            "Countdown timer started for $pretty ($label), Boss!"
        } catch (e: Exception) {
            Log.w(TAG, "Set timer failed", e)
            "Couldn't start the Clock timer directly, Boss."
        }
    }

    fun openQuickSettingsPanel(): String {
        val ok = JarvisAccessibilityService.activeInstance?.openQuickSettings() == true
        return if (ok) {
            "Opened Android Quick Settings shade, Boss."
        } else {
            openSettingsIntent(Settings.ACTION_SETTINGS, "Enable JARVIS Deep Control Accessibility once to pull down Quick Settings hands-free.")
        }
    }

    fun openNotificationsPanel(): String {
        val ok = JarvisAccessibilityService.activeInstance?.openNotificationsShade() == true
        return if (ok) {
            "Pulled down the Notifications shade, Boss."
        } else {
            "Enable JARVIS Deep Control Accessibility once to pull down Notifications hands-free, Boss."
        }
    }

    fun lockDeviceScreen(): String {
        val ok = JarvisAccessibilityService.activeInstance?.performLockScreen() == true
        return if (ok) {
            "Screen locked, Boss."
        } else {
            openSettingsIntent(Settings.ACTION_ACCESSIBILITY_SETTINGS, "Enable JARVIS Deep Control Accessibility once so I can lock the screen on command.")
        }
    }

    fun takeDeviceScreenshot(): String {
        val ok = JarvisAccessibilityService.activeInstance?.performTakeScreenshot() == true
        return if (ok) {
            "Captured a screenshot right now, Boss!"
        } else {
            openSettingsIntent(Settings.ACTION_ACCESSIBILITY_SETTINGS, "Enable JARVIS Deep Control Accessibility once so I can take screenshots hands-free.")
        }
    }

    fun navigateBack(): String {
        val ok = JarvisAccessibilityService.activeInstance?.performNavigateBack() == true
        return if (ok) {
            "Navigated Back, Boss."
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
            return "Back on Home Screen, Boss!"
        }
        return try {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(homeIntent)
            "Returned to Home Screen, Boss!"
        } catch (_: Exception) {
            "Could not switch to Home Screen right now, Boss."
        }
    }

    fun openRecentApps(): String {
        val ok = JarvisAccessibilityService.activeInstance?.openRecentApps() == true
        return if (ok) {
            "Opened Recent Apps switcher, Boss!"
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
        val pm = context.packageManager
        val discovered = linkedMapOf<String, InstalledAppInfo>()
        runCatching {
            val mainIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
            pm.queryIntentActivities(mainIntent, 0).forEach { info ->
                val pkg = info.activityInfo?.packageName ?: return@forEach
                val label = runCatching { info.loadLabel(pm).toString().trim() }.getOrDefault(pkg).ifBlank { pkg }
                discovered[pkg] = InstalledAppInfo(pkg, label, setOf("LAUNCHER"))
            }
        }
        val knownProbePackages = listOf(
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business",
            "com.spotify.music" to "Spotify",
            "com.google.android.apps.youtube.music" to "YouTube Music",
            "com.audiomack" to "Audiomack",
            "com.afmobi.boomplayer" to "Boomplay",
            "com.sec.android.app.music" to "Samsung Music",
            "com.miui.player" to "Mi Music",
            "org.videolan.vlc" to "VLC",
            "com.google.android.apps.photos" to "Photos",
            "com.android.chrome" to "Chrome",
            "com.google.android.gm" to "Gmail",
            "org.telegram.messenger" to "Telegram",
            "com.android.vending" to "Google Play Store"
        )
        knownProbePackages.forEach { (pkg, fallbackLabel) ->
            if (!discovered.containsKey(pkg) && pm.getLaunchIntentForPackage(pkg) != null) {
                discovered[pkg] = InstalledAppInfo(pkg, fallbackLabel, setOf("KNOWN_PROBE"))
            }
        }
        return discovered.values.toList()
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
                    userMessage = "Opening active music player $label, Boss."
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
                    userMessage = "Opening ${candidate.label}, Boss!"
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
                    userMessage = "Opening $label, Boss!"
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
                    userMessage = "Opening ${byLabel.label}, Boss!"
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
        val clean = appQuery.trim()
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
                    userMessage = "Opening $label, Boss!"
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
                    userMessage = "Opening ${resolveAppLabel(knownPkg)}, Boss!"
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
                    userMessage = "Opening Settings, Boss!"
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
                    userMessage = "Opening ${match.label}, Boss!"
                )
            }
        }
        return ActionExecutionResult(
            success = false,
            toolName = "DEVICE_APP_LAUNCH",
            target = clean,
            methodUsed = "launcher_discovery",
            userMessage = "I couldn't find \"$clean\" installed on your device, Boss.",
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
                "next" -> "Skipped to the next track, Boss."
                "previous", "prev" -> "Returned to the previous track, Boss."
                "pause" -> "Paused $trackLabel."
                "play" -> "Playing $trackLabel, Boss."
                else -> "Toggled media playback, Boss."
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
        val canWrite = runCatching { Settings.System.canWrite(context) }.getOrDefault(false)
        applySystemBrightness(null, clamped / 100f)
        return ActionExecutionResult(
            success = true,
            toolName = "SYSTEM_BRIGHTNESS",
            target = "$clamped%",
            methodUsed = if (canWrite) "settings_system_brightness" else "app_window_brightness",
            userMessage = if (canWrite) {
                "Display brightness adjusted to $clamped%."
            } else {
                "Study comfort brightness queued at $clamped% (enable Modify System Settings for system-wide dimming)."
            }
        )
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
