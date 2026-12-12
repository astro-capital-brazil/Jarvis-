package com.example.intelligence

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import com.example.hardware.JarvisNotificationListenerService
import com.example.hardware.PhoneControlManager
import com.example.model.TimetableEntry
import java.util.Calendar

/**
 * System 11: Media & Entertainment Intelligence.
 * Reads real Android playback state (MediaController / AudioManager / active NotificationListener sessions),
 * routes playback/volume/playlist/search commands cleanly, and enforces context-aware announcement
 * suppression during active calls, Do Not Disturb, quiet hours, or scheduled class lectures.
 */
data class MediaPlaybackSnapshot(
    val isPlaying: Boolean,
    val title: String,
    val artist: String,
    val packageName: String,
    val volumePercent: Int,
    val playbackStateLabel: String,
    val inCallOrMeeting: Boolean,
    val isQuietOrDnd: Boolean,
    val activeClassName: String? = null
)

data class MediaAnnouncementDecision(
    val shouldSpeakAloud: Boolean,
    val reason: String,
    val queuedAlertText: String? = null
)

class MediaIntelligenceEngine(
    private val context: Context,
    private val devicePort: JarvisDevicePort,
    private val phoneControl: PhoneControlManager? = null
) {
    private val deferredAnnouncements = mutableListOf<String>()

    fun inspectPlaybackState(
        timetable: List<TimetableEntry> = emptyList(),
        nowMillis: Long = System.currentTimeMillis()
    ): MediaPlaybackSnapshot {
        val am = runCatching { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }.getOrNull()
        val mode = am?.mode ?: AudioManager.MODE_NORMAL
        val inCall = mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION || mode == AudioManager.MODE_RINGTONE
        val maxVol = (am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
        val curVol = am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        val volPct = ((curVol * 100f) / maxVol).toInt().coerceIn(0, 100)

        val nm = runCatching { context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager }.getOrNull()
        val dndActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && nm != null) {
            nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        } else false

        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val quietHours = hour >= 23 || hour < 6
        val activeClass = findOngoingClassCourse(timetable, nowMillis)

        // Attempt direct MediaController inspection first, fall back cleanly to AudioManager / NotificationListener cache
        var title = ""
        var artist = ""
        var pkg = ""
        var stateLabel = "Idle"
        var isPlaying = am?.isMusicActive == true

        val activePair = JarvisNotificationListenerService.activeInstance?.getActiveMediaTrack()
            ?: devicePort.getActiveMediaTrackInfo()
        if (activePair != null) {
            title = activePair.first
            artist = activePair.second
            pkg = activePair.third
            if (isPlaying) stateLabel = "Playing" else stateLabel = "Paused / Loaded"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            runCatching {
                val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                val component = android.content.ComponentName(context, JarvisNotificationListenerService::class.java)
                val controllers: List<MediaController> = msm?.getActiveSessions(component).orEmpty()
                val primary = controllers.firstOrNull {
                    it.playbackState?.state == PlaybackState.STATE_PLAYING
                } ?: controllers.firstOrNull()
                if (primary != null) {
                    pkg = primary.packageName.orEmpty().ifBlank { pkg }
                    val meta = primary.metadata
                    if (meta != null) {
                        title = meta.getString(android.media.MediaMetadata.METADATA_KEY_TITLE).orEmpty().ifBlank { title }
                        artist = meta.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST).orEmpty().ifBlank { artist }
                    }
                    when (primary.playbackState?.state) {
                        PlaybackState.STATE_PLAYING -> {
                            isPlaying = true
                            stateLabel = "Playing"
                        }
                        PlaybackState.STATE_PAUSED -> {
                            isPlaying = false
                            stateLabel = "Paused"
                        }
                        PlaybackState.STATE_BUFFERING -> stateLabel = "Buffering"
                        PlaybackState.STATE_STOPPED -> {
                            isPlaying = false
                            stateLabel = "Stopped"
                        }
                    }
                }
            }
        }

        return MediaPlaybackSnapshot(
            isPlaying = isPlaying,
            title = title.ifBlank { if (isPlaying) "Active Audio Stream" else "None" },
            artist = artist.ifBlank { "Unknown" },
            packageName = pkg,
            volumePercent = volPct,
            playbackStateLabel = stateLabel,
            inCallOrMeeting = inCall,
            isQuietOrDnd = dndActive || quietHours,
            activeClassName = activeClass
        )
    }

    fun evaluateAnnouncementPolicy(
        message: String,
        timetable: List<TimetableEntry> = emptyList(),
        isUrgentSecurityOrSos: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): MediaAnnouncementDecision {
        if (isUrgentSecurityOrSos) {
            return MediaAnnouncementDecision(
                shouldSpeakAloud = true,
                reason = "Critical security/emergency bypass."
            )
        }
        val snap = inspectPlaybackState(timetable, nowMillis)
        return when {
            snap.inCallOrMeeting -> {
                queueDeferredAnnouncement(message)
                MediaAnnouncementDecision(
                    shouldSpeakAloud = false,
                    reason = "Active phone call or VoIP meeting detected — voice announcement deferred silently.",
                    queuedAlertText = message
                )
            }
            snap.activeClassName != null -> {
                queueDeferredAnnouncement(message)
                MediaAnnouncementDecision(
                    shouldSpeakAloud = false,
                    reason = "Active class lecture (${snap.activeClassName}) — speech suppressed to respect quiet room.",
                    queuedAlertText = message
                )
            }
            snap.isQuietOrDnd -> {
                queueDeferredAnnouncement(message)
                MediaAnnouncementDecision(
                    shouldSpeakAloud = false,
                    reason = "Do Not Disturb / Quiet Hours active — showing silent notification instead.",
                    queuedAlertText = message
                )
            }
            else -> MediaAnnouncementDecision(
                shouldSpeakAloud = true,
                reason = "Environment clear for spoken output."
            )
        }
    }

    fun drainDeferredAnnouncements(): List<String> {
        val copy = deferredAnnouncements.toList()
        deferredAnnouncements.clear()
        return copy
    }

    fun handleNaturalMediaCommand(rawCommand: String, timetable: List<TimetableEntry> = emptyList()): ActionExecutionResult? {
        val lower = rawCommand.lowercase().trim()
        val snap = inspectPlaybackState(timetable)

        return when {
            lower.contains("what song") || lower.contains("what is playing") || lower.contains("now playing") || lower.contains("media status") -> {
                val trackDesc = if (snap.title == "None") {
                    "No active media playback detected right now (Volume ${snap.volumePercent}%)."
                } else {
                    "Currently ${snap.playbackStateLabel}: \"${snap.title}\" by ${snap.artist}" +
                        (if (snap.packageName.isNotBlank()) " on ${snap.packageName}" else "") +
                        " (Volume ${snap.volumePercent}%)."
                }
                ActionExecutionResult(
                    success = true,
                    toolName = "MEDIA_INSPECTOR",
                    target = snap.title,
                    methodUsed = "media_session_inspect",
                    userMessage = trackDesc
                )
            }
            lower.contains("mute volume") || lower.contains("mute media") -> {
                devicePort.setVolumePercentVerified(0)
            }
            lower.contains("volume ") || lower.contains("increase volume") || lower.contains("reduce volume") ||
                lower.contains("louder") || lower.contains("quieter") -> {
                val explicitPct = Regex("(\\d{1,3})\\s*%?").find(lower)?.groupValues?.get(1)?.toIntOrNull()
                val targetPct = when {
                    explicitPct != null -> explicitPct.coerceIn(0, 100)
                    lower.contains("up") || lower.contains("increase") || lower.contains("louder") -> (snap.volumePercent + 20).coerceAtMost(100)
                    else -> (snap.volumePercent - 20).coerceAtLeast(10)
                }
                devicePort.setVolumePercentVerified(targetPct)
            }
            lower.contains("pause music") || lower.contains("pause song") || lower.contains("pause media") || lower == "pause" ->
                devicePort.controlMediaVerified("pause")
            lower.contains("resume music") || lower.contains("resume song") || lower.contains("play music") || lower == "play" ->
                devicePort.controlMediaVerified("play")
            lower.contains("next song") || lower.contains("next track") || lower.contains("skip track") || lower.contains("skip song") ->
                devicePort.controlMediaVerified("next")
            lower.contains("previous song") || lower.contains("previous track") ->
                devicePort.controlMediaVerified("previous")
            (lower.contains("play ") && (lower.contains(" by ") || lower.contains("open music") || lower.contains("open my music") || lower.startsWith("play ") || lower.startsWith("play song") || lower.startsWith("play playlist"))) &&
                !lower.contains("play store") && !lower.contains("resume") && lower != "play music" && lower != "play" -> {
                val query = rawCommand
                    .replace(Regex("^(?:jarvis[,\\s]*)?(?:open\\s+(?:my\\s+)?(?:music|spotify|player)(?:\\s+app)?\\s+(?:and\\s+)?play|open\\s+music\\s+and\\s+play|play\\s+(?:playlist|song|track)|search\\s+music|play)\\s+", RegexOption.IGNORE_CASE), "")
                    .trim()
                if (query.isBlank()) {
                    devicePort.openMusicPlayerVerified()
                } else {
                    devicePort.playSpecificSongVerified(query)
                }
            }
            lower.contains("open spotify") || lower.contains("open youtube music") || lower.contains("open music") ||
                lower.contains("open audiomack") || lower.contains("open boomplay") -> {
                val pkgHint = when {
                    lower.contains("spotify") -> "spotify"
                    lower.contains("youtube music") -> "youtube music"
                    lower.contains("audiomack") -> "audiomack"
                    lower.contains("boomplay") -> "boomplay"
                    else -> null
                }
                if (pkgHint != null) devicePort.openAppVerified(pkgHint) else devicePort.openMusicPlayerVerified()
            }
            else -> null
        }
    }

    private fun queueDeferredAnnouncement(msg: String) {
        if (msg.isNotBlank() && !deferredAnnouncements.contains(msg)) {
            deferredAnnouncements.add(msg)
            if (deferredAnnouncements.size > 15) deferredAnnouncements.removeAt(0)
        }
    }

    companion object {
        fun findOngoingClassCourse(timetable: List<TimetableEntry>, nowMillis: Long = System.currentTimeMillis()): String? {
            if (timetable.isEmpty()) return null
            val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
            val dayName = when (cal.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> "Monday"
                Calendar.TUESDAY -> "Tuesday"
                Calendar.WEDNESDAY -> "Wednesday"
                Calendar.THURSDAY -> "Thursday"
                Calendar.FRIDAY -> "Friday"
                Calendar.SATURDAY -> "Saturday"
                else -> "Sunday"
            }
            val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            return timetable.firstOrNull { entry ->
                if (!entry.dayOfWeek.equals(dayName, ignoreCase = true)) return@firstOrNull false
                val range = parseTimeRangeMinutes(entry.timeLabel) ?: return@firstOrNull false
                nowMin in range.first until range.second
            }?.courseCode
        }

        private fun parseTimeRangeMinutes(label: String): Pair<Int, Int>? {
            val matches = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?", RegexOption.IGNORE_CASE)
                .findAll(label)
                .toList()
            if (matches.isEmpty()) return null
            fun toMinutes(m: MatchResult): Int? {
                var h = m.groupValues[1].toIntOrNull() ?: return null
                val min = m.groupValues[2].toIntOrNull() ?: 0
                val ampm = m.groupValues[3].lowercase()
                if (ampm == "pm" && h < 12) h += 12
                else if (ampm == "am" && h == 12) h = 0
                return if (h in 0..23 && min in 0..59) h * 60 + min else null
            }
            val start = toMinutes(matches.first()) ?: return null
            val end = if (matches.size >= 2) toMinutes(matches[1]) ?: (start + 60) else (start + 60)
            return start to maxOf(start + 15, end)
        }
    }
}
