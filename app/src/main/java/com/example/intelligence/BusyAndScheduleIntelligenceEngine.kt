package com.example.intelligence

import android.Manifest
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.provider.CallLog
import androidx.core.content.ContextCompat
import com.example.hardware.JarvisNotificationListenerService
import com.example.model.TimetableEntry
import com.example.viewmodel.JarvisCallButlerEngine
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class BusyReason(val label: String) {
    MOVIE_OR_MEDIA_PLAYING("Watching video / listening to media"),
    AUDIO_RECORDING("Recording audio"),
    IN_PHONE_CALL("On a phone call"),
    IN_CLASS("In a scheduled class")
}

data class BusyStateReport(
    val isBusy: Boolean,
    val reasons: List<BusyReason>,
    val activeCourseCode: String? = null
) {
    val summary: String
        get() = if (!isBusy) "Available" else reasons.joinToString(", ") { it.label }
}

data class DeferredSpokenAlert(
    val id: String,
    val badge: String,
    val spokenText: String,
    val tier: String,
    val timestampMillis: Long
)

data class TrackedUnseenNotification(
    val key: String,
    val appName: String,
    val senderOrTitle: String,
    val body: String,
    val tier: String,
    val timestampMillis: Long
)

data class TrackedMissedCall(
    val id: String,
    val callerName: String,
    val phoneNumber: String,
    val duringCourse: String? = null,
    val timestampMillis: Long
)

data class PostClassPendingDebrief(
    val courseCode: String,
    val endedAtMillis: Long,
    val triggerAtMillis: Long
)

data class PostClassDebriefResult(
    val courseCode: String,
    val unseenNotifications: List<TrackedUnseenNotification>,
    val unreturnedMissedCalls: List<TrackedMissedCall>,
    val spokenMessage: String?
) {
    val hasRemainingAlerts: Boolean
        get() = unseenNotifications.isNotEmpty() || unreturnedMissedCalls.isNotEmpty()
}

object RecordingStateTracker {
    @Volatile
    var isRecordingActive: Boolean = false
}

/**
 * Coordinates smart busy-state awareness, deferred notification speech queuing,
 * unseen notification + unreturned call tracking, and the 30-minute post-class debrief
 * that only speaks if genuine unseen items remain.
 */
class BusyAndScheduleIntelligenceEngine private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "jarvis_busy_schedule_intel_v1"
        private const val KEY_DEFERRED_ALERTS = "deferred_spoken_alerts"
        private const val KEY_UNSEEN_NOTIFS = "unseen_notifications"
        private const val KEY_MISSED_CALLS = "missed_calls"
        private const val KEY_OUTGOING_CALLS = "outgoing_call_logs"
        private const val KEY_PENDING_DEBRIEF = "pending_post_class_debrief"
        private const val POST_CLASS_DELAY_MS = 30L * 60L * 1000L

        @Volatile
        private var instance: BusyAndScheduleIntelligenceEngine? = null

        fun getInstance(context: Context): BusyAndScheduleIntelligenceEngine {
            return instance ?: synchronized(this) {
                instance ?: BusyAndScheduleIntelligenceEngine(context).also { instance = it }
            }
        }

        fun evaluateBusyStatePure(
            isMusicOrVideoActive: Boolean,
            isRecordingAudio: Boolean,
            isInPhoneCall: Boolean,
            activeClassCourse: String?,
            activeForegroundApp: String = ""
        ): BusyStateReport {
            val reasons = mutableListOf<BusyReason>()
            val fgLower = activeForegroundApp.lowercase()
            val videoAppForeground = listOf(
                "youtube", "netflix", "mxplayer", "vlc", "primevideo",
                "disney", "tiktok", "twitch", "hulu", "crunchyroll", "video player"
            ).any { fgLower.contains(it) }

            if (isMusicOrVideoActive || videoAppForeground) {
                reasons.add(BusyReason.MOVIE_OR_MEDIA_PLAYING)
            }
            if (isRecordingAudio) {
                reasons.add(BusyReason.AUDIO_RECORDING)
            }
            if (isInPhoneCall) {
                reasons.add(BusyReason.IN_PHONE_CALL)
            }
            if (!activeClassCourse.isNullOrBlank()) {
                reasons.add(BusyReason.IN_CLASS)
            }
            return BusyStateReport(
                isBusy = reasons.isNotEmpty(),
                reasons = reasons,
                activeCourseCode = activeClassCourse
            )
        }
    }

    fun detectCurrentBusyState(
        timetable: List<TimetableEntry>,
        activeForegroundApp: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): BusyStateReport {
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val mode = runCatching { am?.mode ?: AudioManager.MODE_NORMAL }.getOrDefault(AudioManager.MODE_NORMAL)
        val inCall = mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE

        var isMediaPlaying = runCatching { am?.isMusicActive == true }.getOrDefault(false)
        if (!isMediaPlaying) {
            isMediaPlaying = runCatching {
                val msm = appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                val listenerComp = ComponentName(appContext, JarvisNotificationListenerService::class.java)
                val sessions = msm?.getActiveSessions(listenerComp).orEmpty()
                sessions.any { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            }.getOrDefault(false)
        }

        val osRecording = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && am != null) {
            runCatching { am.activeRecordingConfigurations.isNotEmpty() }.getOrDefault(false)
        } else false
        val isRecording = RecordingStateTracker.isRecordingActive || osRecording

        val activeClass = JarvisCallButlerEngine.findActiveClass(timetable, nowMillis)?.courseCode
        return evaluateBusyStatePure(
            isMusicOrVideoActive = isMediaPlaying,
            isRecordingAudio = isRecording,
            isInPhoneCall = inCall,
            activeClassCourse = activeClass,
            activeForegroundApp = activeForegroundApp
        )
    }

    @Synchronized
    fun enqueueDeferredAlert(badge: String, spokenText: String, tier: String, nowMillis: Long = System.currentTimeMillis()) {
        if (spokenText.isBlank()) return
        val current = loadDeferredAlerts().toMutableList()
        if (current.any { it.spokenText.equals(spokenText.trim(), ignoreCase = true) }) return
        current.add(
            DeferredSpokenAlert(
                id = UUID.randomUUID().toString(),
                badge = badge,
                spokenText = spokenText.trim(),
                tier = tier,
                timestampMillis = nowMillis
            )
        )
        val capped = current.takeLast(12)
        saveDeferredAlerts(capped)
    }

    @Synchronized
    fun getDeferredAlertCount(): Int = loadDeferredAlerts().size

    @Synchronized
    fun popAllDeferredAlerts(): List<DeferredSpokenAlert> {
        val current = loadDeferredAlerts()
        if (current.isNotEmpty()) {
            saveDeferredAlerts(emptyList())
        }
        return current
    }

    @Synchronized
    fun recordIncomingNotification(
        key: String,
        appName: String,
        senderOrTitle: String,
        body: String,
        tier: String,
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        if (tier == "SILENT" || tier == "LOW") return
        val normalizedKey = key.ifBlank { "${appName}|${senderOrTitle}|${timestampMillis}" }
        val list = loadUnseenNotifications()
            .filterNot { it.key == normalizedKey }
            .toMutableList()
        list.add(
            TrackedUnseenNotification(
                key = normalizedKey,
                appName = appName.take(40),
                senderOrTitle = senderOrTitle.take(60),
                body = body.take(140),
                tier = tier,
                timestampMillis = timestampMillis
            )
        )
        saveUnseenNotifications(list.takeLast(40))
    }

    @Synchronized
    fun markNotificationSeenOrRemoved(key: String?, senderOrTitle: String? = null) {
        val list = loadUnseenNotifications()
        val updated = list.filterNot { item ->
            (!key.isNullOrBlank() && item.key == key) ||
                (!senderOrTitle.isNullOrBlank() && item.senderOrTitle.equals(senderOrTitle, ignoreCase = true))
        }
        if (updated.size != list.size) {
            saveUnseenNotifications(updated)
        }
    }

    @Synchronized
    fun reconcileWithActiveNotificationKeys(activeKeys: Set<String>?) {
        if (activeKeys == null) return
        val list = loadUnseenNotifications()
        val filtered = list.filter { it.key in activeKeys }
        if (filtered.size != list.size) {
            saveUnseenNotifications(filtered)
        }
    }

    @Synchronized
    fun recordMissedOrDeclinedCall(
        callerName: String,
        phoneNumber: String,
        duringCourse: String? = null,
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        val list = loadMissedCalls().toMutableList()
        list.add(
            TrackedMissedCall(
                id = UUID.randomUUID().toString(),
                callerName = callerName.ifBlank { phoneNumber.ifBlank { "Unknown Caller" } },
                phoneNumber = phoneNumber,
                duringCourse = duringCourse,
                timestampMillis = timestampMillis
            )
        )
        saveMissedCalls(list.takeLast(30))
    }

    @Synchronized
    fun recordOutgoingCall(target: String, timestampMillis: Long = System.currentTimeMillis()) {
        val clean = normalizeCallerToken(target)
        if (clean.isBlank()) return
        val logs = loadOutgoingCallMap().toMutableMap()
        val prev = logs[clean] ?: 0L
        if (timestampMillis > prev) {
            logs[clean] = timestampMillis
            saveOutgoingCallMap(logs)
        }
    }

    @Synchronized
    fun armPostClassDebriefIfNeeded(
        previousSilentCourse: String?,
        nextSilentCourse: String?,
        nowMillis: Long = System.currentTimeMillis()
    ): PostClassPendingDebrief? {
        if (!previousSilentCourse.isNullOrBlank() && nextSilentCourse.isNullOrBlank()) {
            val pending = PostClassPendingDebrief(
                courseCode = previousSilentCourse,
                endedAtMillis = nowMillis,
                triggerAtMillis = nowMillis + POST_CLASS_DELAY_MS
            )
            savePendingDebrief(pending)
            return pending
        }
        return null
    }

    @Synchronized
    fun getPendingPostClassDebrief(): PostClassPendingDebrief? = loadPendingDebrief()

    @Synchronized
    fun evaluateDuePostClassDebrief(
        preferredAddress: String = "Sir",
        nowMillis: Long = System.currentTimeMillis(),
        activeNotificationKeys: Set<String>? = null
    ): PostClassDebriefResult? {
        val pending = loadPendingDebrief() ?: return null
        if (nowMillis < pending.triggerAtMillis) return null

        // Clear once triggered so we never repeat the same post-class debrief
        savePendingDebrief(null)

        if (activeNotificationKeys != null) {
            reconcileWithActiveNotificationKeys(activeNotificationKeys)
        }

        // Prune notifications/calls older than 12 hours
        val cutoff = nowMillis - (12L * 60L * 60L * 1000L)
        val remainingNotifs = loadUnseenNotifications()
            .filter { it.timestampMillis >= cutoff }
        val systemOutgoing = readDeviceOutgoingCallTimestamps(cutoff)
        val recordedOutgoing = loadOutgoingCallMap()

        val remainingCalls = loadMissedCalls()
            .filter { it.timestampMillis >= cutoff }
            .filter { missed ->
                val callerKey = normalizeCallerToken(missed.callerName)
                val numKey = normalizeCallerToken(missed.phoneNumber)
                val localReplyAt = listOfNotNull(recordedOutgoing[callerKey], recordedOutgoing[numKey]).maxOrNull() ?: 0L
                val sysReplyAt = listOfNotNull(systemOutgoing[callerKey], systemOutgoing[numKey]).maxOrNull() ?: 0L
                val latestReturn = maxOf(localReplyAt, sysReplyAt)
                latestReturn <= missed.timestampMillis
            }

        saveUnseenNotifications(remainingNotifs)
        saveMissedCalls(remainingCalls)

        if (remainingNotifs.isEmpty() && remainingCalls.isEmpty()) {
            // Strict requirement: stay silent if all notifications/calls were already handled!
            return PostClassDebriefResult(
                courseCode = pending.courseCode,
                unseenNotifications = emptyList(),
                unreturnedMissedCalls = emptyList(),
                spokenMessage = null
            )
        }

        val addr = preferredAddress.trim().ifBlank { "Sir" }
        val parts = mutableListOf<String>()
        if (remainingCalls.isNotEmpty()) {
            val callers = remainingCalls.map { it.callerName }.distinct().take(3).joinToString(", ")
            parts.add(
                if (remainingCalls.size == 1) "1 unreturned missed call from $callers"
                else "${remainingCalls.size} unreturned missed calls (including $callers)"
            )
        }
        if (remainingNotifs.isNotEmpty()) {
            val first = remainingNotifs.first()
            parts.add(
                if (remainingNotifs.size == 1) "1 unread ${first.appName} alert from ${first.senderOrTitle}"
                else "${remainingNotifs.size} unread alerts (latest on ${first.appName} from ${first.senderOrTitle})"
            )
        }

        val msg = "$addr, your ${pending.courseCode} class wrapped up 30 minutes ago and you still have ${parts.joinToString(" plus ")}."
        return PostClassDebriefResult(
            courseCode = pending.courseCode,
            unseenNotifications = remainingNotifs,
            unreturnedMissedCalls = remainingCalls,
            spokenMessage = msg
        )
    }

    @Synchronized
    fun clearAllForTests() {
        prefs.edit().clear().apply()
        RecordingStateTracker.isRecordingActive = false
    }

    private fun readDeviceOutgoingCallTimestamps(sinceMillis: Long): Map<String, Long> {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            return emptyMap()
        }
        val result = mutableMapOf<String, Long>()
        runCatching {
            val projection = arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.DATE, CallLog.Calls.TYPE)
            val selection = "${CallLog.Calls.TYPE} = ? AND ${CallLog.Calls.DATE} >= ?"
            val args = arrayOf(CallLog.Calls.OUTGOING_TYPE.toString(), sinceMillis.toString())
            appContext.contentResolver.query(CallLog.Calls.CONTENT_URI, projection, selection, args, null)?.use { c ->
                val numIdx = c.getColumnIndex(CallLog.Calls.NUMBER)
                val nameIdx = c.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val dateIdx = c.getColumnIndex(CallLog.Calls.DATE)
                while (c.moveToNext()) {
                    val dt = if (dateIdx >= 0) c.getLong(dateIdx) else 0L
                    if (numIdx >= 0) {
                        val n = normalizeCallerToken(c.getString(numIdx).orEmpty())
                        if (n.isNotBlank()) result[n] = maxOf(result[n] ?: 0L, dt)
                    }
                    if (nameIdx >= 0) {
                        val nm = normalizeCallerToken(c.getString(nameIdx).orEmpty())
                        if (nm.isNotBlank()) result[nm] = maxOf(result[nm] ?: 0L, dt)
                    }
                }
            }
        }
        return result
    }

    private fun normalizeCallerToken(raw: String): String {
        val trimmed = raw.trim().lowercase()
        val digits = trimmed.filter { it.isDigit() }
        return if (digits.length >= 7) digits.takeLast(10) else trimmed.replace(Regex("\\s+"), " ")
    }

    private fun loadDeferredAlerts(): List<DeferredSpokenAlert> {
        val raw = prefs.getString(KEY_DEFERRED_ALERTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                DeferredSpokenAlert(
                    id = o.optString("id"),
                    badge = o.optString("badge"),
                    spokenText = o.optString("spokenText"),
                    tier = o.optString("tier"),
                    timestampMillis = o.optLong("ts")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveDeferredAlerts(list: List<DeferredSpokenAlert>) {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(JSONObject().apply {
                put("id", a.id)
                put("badge", a.badge)
                put("spokenText", a.spokenText)
                put("tier", a.tier)
                put("ts", a.timestampMillis)
            })
        }
        prefs.edit().putString(KEY_DEFERRED_ALERTS, arr.toString()).apply()
    }

    private fun loadUnseenNotifications(): List<TrackedUnseenNotification> {
        val raw = prefs.getString(KEY_UNSEEN_NOTIFS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                TrackedUnseenNotification(
                    key = o.optString("key"),
                    appName = o.optString("appName"),
                    senderOrTitle = o.optString("sender"),
                    body = o.optString("body"),
                    tier = o.optString("tier"),
                    timestampMillis = o.optLong("ts")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveUnseenNotifications(list: List<TrackedUnseenNotification>) {
        val arr = JSONArray()
        list.forEach { n ->
            arr.put(JSONObject().apply {
                put("key", n.key)
                put("appName", n.appName)
                put("sender", n.senderOrTitle)
                put("body", n.body)
                put("tier", n.tier)
                put("ts", n.timestampMillis)
            })
        }
        prefs.edit().putString(KEY_UNSEEN_NOTIFS, arr.toString()).apply()
    }

    private fun loadMissedCalls(): List<TrackedMissedCall> {
        val raw = prefs.getString(KEY_MISSED_CALLS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                TrackedMissedCall(
                    id = o.optString("id"),
                    callerName = o.optString("caller"),
                    phoneNumber = o.optString("number"),
                    duringCourse = o.optString("course").ifBlank { null },
                    timestampMillis = o.optLong("ts")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveMissedCalls(list: List<TrackedMissedCall>) {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(JSONObject().apply {
                put("id", c.id)
                put("caller", c.callerName)
                put("number", c.phoneNumber)
                put("course", c.duringCourse.orEmpty())
                put("ts", c.timestampMillis)
            })
        }
        prefs.edit().putString(KEY_MISSED_CALLS, arr.toString()).apply()
    }

    private fun loadOutgoingCallMap(): Map<String, Long> {
        val raw = prefs.getString(KEY_OUTGOING_CALLS, null) ?: return emptyMap()
        return runCatching {
            val o = JSONObject(raw)
            val map = mutableMapOf<String, Long>()
            o.keys().forEach { k -> map[k] = o.optLong(k, 0L) }
            map
        }.getOrDefault(emptyMap())
    }

    private fun saveOutgoingCallMap(map: Map<String, Long>) {
        val o = JSONObject()
        map.entries.take(60).forEach { (k, v) -> o.put(k, v) }
        prefs.edit().putString(KEY_OUTGOING_CALLS, o.toString()).apply()
    }

    private fun loadPendingDebrief(): PostClassPendingDebrief? {
        val raw = prefs.getString(KEY_PENDING_DEBRIEF, null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            PostClassPendingDebrief(
                courseCode = o.optString("courseCode"),
                endedAtMillis = o.optLong("endedAt"),
                triggerAtMillis = o.optLong("triggerAt")
            )
        }.getOrNull()
    }

    private fun savePendingDebrief(pending: PostClassPendingDebrief?) {
        if (pending == null) {
            prefs.edit().remove(KEY_PENDING_DEBRIEF).apply()
        } else {
            val o = JSONObject().apply {
                put("courseCode", pending.courseCode)
                put("endedAt", pending.endedAtMillis)
                put("triggerAt", pending.triggerAtMillis)
            }
            prefs.edit().putString(KEY_PENDING_DEBRIEF, o.toString()).apply()
        }
    }
}
