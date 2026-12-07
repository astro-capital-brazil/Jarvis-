package com.example.intelligence

import android.app.DownloadManager
import android.content.Context
import android.database.Cursor
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import java.util.concurrent.ConcurrentHashMap

enum class AmbientPriority(val weight: Int) {
    LOW(1),
    NORMAL(2),
    HIGH(3),
    CRITICAL(4)
}

data class AmbientAlert(
    val signatureKey: String,
    val category: String,
    val title: String,
    val message: String,
    val priority: AmbientPriority,
    val shouldSpeakAloud: Boolean,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class StorageStatusSnapshot(
    val freeMb: Long,
    val totalMb: Long,
    val freePercent: Int,
    val isLowStorage: Boolean
)

data class AmbientDeviceSnapshot(
    val batteryPercent: Int,
    val networkState: String,
    val storage: StorageStatusSnapshot,
    val recentCompletedDownloads: List<String> = emptyList(),
    val summaryLine: String
)

/**
 * System 6: Ambient Awareness Engine.
 * Monitors battery thresholds, storage thresholds (StatFs), connectivity transitions,
 * DownloadManager file completions/transfers, and grouped incoming alerts with duplicate/spam suppression.
 */
class AmbientAwarenessEngine(private val context: Context) {

    private val cooldownMap = ConcurrentHashMap<String, Long>()
    @Volatile
    private var lastNetworkState: String? = null
    @Volatile
    private var lastDownloadIds = mutableSetOf<Long>()

    fun inspectDeviceSnapshot(lowStorageThresholdMb: Long = 1500L): AmbientDeviceSnapshot {
        val battery = readBatteryPercent()
        val net = readNetworkState()
        val storage = readStorageStatus(lowStorageThresholdMb)
        val downloads = readRecentDownloads()
        val line = "Battery $battery% • Net: $net • Storage: ${storage.freeMb} MB free (${storage.freePercent}%)"
        return AmbientDeviceSnapshot(
            batteryPercent = battery,
            networkState = net,
            storage = storage,
            recentCompletedDownloads = downloads,
            summaryLine = line
        )
    }

    fun evaluateSystemAlerts(
        quietModeActive: Boolean,
        lowStorageThresholdMb: Long = 1500L,
        lowBatteryThreshold: Int = 15,
        cooldownMillis: Long = 10 * 60_000L,
        nowMillis: Long = System.currentTimeMillis()
    ): List<AmbientAlert> {
        val alerts = mutableListOf<AmbientAlert>()
        val snap = inspectDeviceSnapshot(lowStorageThresholdMb)

        if (snap.batteryPercent <= lowBatteryThreshold) {
            emitIfNotSuppressed(
                alerts = alerts,
                signature = "battery_low_${snap.batteryPercent / 5}",
                category = "BATTERY",
                title = "Low Battery (${snap.batteryPercent}%)",
                message = "Battery is at ${snap.batteryPercent}%. Consider plugging in or enabling Battery Saver.",
                priority = AmbientPriority.HIGH,
                speak = !quietModeActive,
                cooldownMillis = cooldownMillis,
                nowMillis = nowMillis
            )
        }

        if (snap.storage.isLowStorage) {
            emitIfNotSuppressed(
                alerts = alerts,
                signature = "storage_low",
                category = "STORAGE",
                title = "Low Storage (${snap.storage.freeMb} MB left)",
                message = "Internal storage is down to ${snap.storage.freeMb} MB (${snap.storage.freePercent}% free).",
                priority = AmbientPriority.HIGH,
                speak = !quietModeActive,
                cooldownMillis = cooldownMillis * 3,
                nowMillis = nowMillis
            )
        }

        val prevNet = lastNetworkState
        lastNetworkState = snap.networkState
        if (prevNet != null && prevNet != snap.networkState) {
            emitIfNotSuppressed(
                alerts = alerts,
                signature = "net_transition_${snap.networkState}",
                category = "CONNECTIVITY",
                title = "Connectivity: ${snap.networkState}",
                message = "Network switched from $prevNet to ${snap.networkState}.",
                priority = if (snap.networkState == "Offline") AmbientPriority.HIGH else AmbientPriority.NORMAL,
                speak = !quietModeActive && snap.networkState == "Offline",
                cooldownMillis = 60_000L,
                nowMillis = nowMillis
            )
        }

        if (snap.recentCompletedDownloads.isNotEmpty()) {
            val latest = snap.recentCompletedDownloads.first()
            emitIfNotSuppressed(
                alerts = alerts,
                signature = "download_${latest.hashCode()}",
                category = "DOWNLOAD",
                title = "Download Complete",
                message = "Finished downloading \"$latest\".",
                priority = AmbientPriority.NORMAL,
                speak = !quietModeActive,
                cooldownMillis = cooldownMillis,
                nowMillis = nowMillis
            )
        }

        return alerts.sortedByDescending { it.priority.weight }
    }

    /**
     * Groups rapid incoming alerts/notifications from the same app/sender and filters repeated spam.
     */
    fun groupAndSuppressIncomingAlerts(
        items: List<Pair<String, String>>,
        quietModeActive: Boolean,
        cooldownMillis: Long = 120_000L,
        nowMillis: Long = System.currentTimeMillis()
    ): List<AmbientAlert> {
        if (items.isEmpty()) return emptyList()
        val grouped = items.groupBy { it.first.trim().ifBlank { "System" } }
        val results = mutableListOf<AmbientAlert>()
        for ((senderOrApp, msgs) in grouped) {
            val distinctTexts = msgs.map { it.second.trim() }.filter { it.isNotBlank() }.distinct()
            if (distinctTexts.isEmpty()) continue
            val signature = "group_${senderOrApp.lowercase()}_${distinctTexts.first().hashCode()}"
            val summary = if (distinctTexts.size == 1) {
                distinctTexts.first()
            } else {
                "${distinctTexts.size} grouped updates from $senderOrApp: ${distinctTexts.last().take(90)}"
            }
            emitIfNotSuppressed(
                alerts = results,
                signature = signature,
                category = "GROUPED_EVENT",
                title = if (distinctTexts.size > 1) "$senderOrApp (${distinctTexts.size})" else senderOrApp,
                message = summary,
                priority = AmbientPriority.NORMAL,
                speak = !quietModeActive,
                cooldownMillis = cooldownMillis,
                nowMillis = nowMillis
            )
        }
        return results
    }

    fun readStorageStatus(lowStorageThresholdMb: Long = 1500L): StorageStatusSnapshot {
        return runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val freeMb = stat.availableBytes / (1024L * 1024L)
            val totalMb = (stat.totalBytes / (1024L * 1024L)).coerceAtLeast(1L)
            val freePercent = ((freeMb * 100L) / totalMb).toInt().coerceIn(0, 100)
            StorageStatusSnapshot(
                freeMb = freeMb,
                totalMb = totalMb,
                freePercent = freePercent,
                isLowStorage = freeMb < lowStorageThresholdMb || freePercent < 10
            )
        }.getOrElse {
            StorageStatusSnapshot(freeMb = 4096L, totalMb = 32768L, freePercent = 12, isLowStorage = false)
        }
    }

    private fun readBatteryPercent(): Int {
        return runCatching {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 } ?: 100
        }.getOrDefault(100)
    }

    private fun readNetworkState(): String {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return "Offline"
            val net = cm.activeNetwork ?: return "Offline"
            val caps = cm.getNetworkCapabilities(net) ?: return "Offline"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                else -> "Online"
            }
        }.getOrDefault("Online")
    }

    private fun readRecentDownloads(): List<String> {
        val titles = mutableListOf<String>()
        var cursor: Cursor? = null
        try {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return emptyList()
            val query = DownloadManager.Query().setFilterByStatus(DownloadManager.STATUS_SUCCESSFUL)
            cursor = dm.query(query)
            while (cursor != null && cursor.moveToNext() && titles.size < 3) {
                val idIdx = cursor.getColumnIndex(DownloadManager.COLUMN_ID)
                val titleIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TITLE)
                val id = if (idIdx >= 0) cursor.getLong(idIdx) else -1L
                val title = if (titleIdx >= 0) cursor.getString(titleIdx)?.trim().orEmpty() else ""
                if (id >= 0 && title.isNotBlank() && lastDownloadIds.add(id)) {
                    titles.add(title)
                }
            }
        } catch (_: Exception) {
        } finally {
            cursor?.close()
        }
        return titles
    }

    private fun emitIfNotSuppressed(
        alerts: MutableList<AmbientAlert>,
        signature: String,
        category: String,
        title: String,
        message: String,
        priority: AmbientPriority,
        speak: Boolean,
        cooldownMillis: Long,
        nowMillis: Long
    ) {
        val lastSent = cooldownMap[signature]
        if (lastSent != null && (nowMillis - lastSent) < cooldownMillis) {
            return
        }
        cooldownMap[signature] = nowMillis
        alerts.add(
            AmbientAlert(
                signatureKey = signature,
                category = category,
                title = title,
                message = message,
                priority = priority,
                shouldSpeakAloud = speak,
                timestampMillis = nowMillis
            )
        )
    }
}
