package com.example.intelligence

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/**
 * Capabilities #3, #4, and #9:
 * - #3: EyesAndEarsMonitor (Permission-checked foreground camera frame cadence + live ambient audio level check)
 * - #4: RecordingIntelligenceEngine (Authorized Android MediaRecorder audio studio with Pause/Resume/Stop,
 *       visible duration state, FileProvider sharing, local playback, and AudioIntelligence handoff)
 * - #9: AttentionAndFocusEngine (Focus/Deep Study/Class/Driving/Rest modes, VIP senders, Pomodoro timer,
 *       notification/voice suppression, and deferred interruption digest)
 */

// -----------------------------------------------------------------------------
// CAPABILITY #3: Continuous Foreground Sight & Ambient Sound Gate
// -----------------------------------------------------------------------------

enum class AmbientAcousticLevel(val label: String) {
    UNKNOWN("Unmeasured"),
    QUIET_STUDY("Quiet Room (<40 dB rel.)"),
    CONVERSATIONAL("Moderate / Conversational"),
    LOUD_NOISE("Noisy / High Ambient Sound")
}

data class EyesAndEarsStatus(
    val liveCameraVisionActive: Boolean = false,
    val liveFramesAnalyzed: Int = 0,
    val lastCameraSummary: String = "",
    val lastFrameProcessedAtMillis: Long = 0L,
    val ambientAcousticLevel: AmbientAcousticLevel = AmbientAcousticLevel.UNKNOWN,
    val lastSoundSampleSummary: String = "Mic ambient monitor idle"
)

class EyesAndEarsMonitor(private val context: Context) {

    private val _status = MutableStateFlow(EyesAndEarsStatus())
    val status: StateFlow<EyesAndEarsStatus> = _status.asStateFlow()

    fun setCameraLiveActive(active: Boolean) {
        val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        _status.value = _status.value.copy(liveCameraVisionActive = active && hasCam)
    }

    fun canAnalyzeThrottledFrame(nowMillis: Long = System.currentTimeMillis(), minIntervalMs: Long = 1800L): Boolean {
        if (!_status.value.liveCameraVisionActive) return false
        return nowMillis - _status.value.lastFrameProcessedAtMillis >= minIntervalMs
    }

    fun recordLiveCameraObservation(summary: String, nowMillis: Long = System.currentTimeMillis()) {
        _status.value = _status.value.copy(
            liveFramesAnalyzed = _status.value.liveFramesAnalyzed + 1,
            lastCameraSummary = summary.take(360),
            lastFrameProcessedAtMillis = nowMillis
        )
    }

    /**
     * Takes a short single-burst (300ms) foreground microphone RMS energy sample if RECORD_AUDIO is granted.
     * Never records or saves audio to disk here; simply classifies ambient room acoustic level honestly.
     */
    fun measureAmbientSoundOnce(): Pair<AmbientAcousticLevel, String> {
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            val msg = "Microphone permission is required before checking room ambient sound level."
            _status.value = _status.value.copy(
                ambientAcousticLevel = AmbientAcousticLevel.UNKNOWN,
                lastSoundSampleSummary = msg
            )
            return AmbientAcousticLevel.UNKNOWN to msg
        }

        val sampleRate = 8000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(1024)

        var recorder: AudioRecord? = null
        return try {
            recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                val msg = "Microphone hardware busy or unavailable in emulator/device right now."
                _status.value = _status.value.copy(lastSoundSampleSummary = msg)
                return AmbientAcousticLevel.UNKNOWN to msg
            }
            val buf = ShortArray(minBuf / 2)
            recorder.startRecording()
            val read = recorder.read(buf, 0, buf.size)
            recorder.stop()
            val avgAmp = if (read > 0) (0 until read).sumOf { abs(buf[it].toInt()) }.toDouble() / read else 0.0
            val level = when {
                avgAmp < 350.0 -> AmbientAcousticLevel.QUIET_STUDY
                avgAmp < 2200.0 -> AmbientAcousticLevel.CONVERSATIONAL
                else -> AmbientAcousticLevel.LOUD_NOISE
            }
            val summary = "${level.label} (mean PCM amplitude=${avgAmp.toInt()})"
            _status.value = _status.value.copy(
                ambientAcousticLevel = level,
                lastSoundSampleSummary = summary
            )
            level to summary
        } catch (e: Exception) {
            val msg = "Ambient audio check unavailable (${e.localizedMessage ?: "hardware error"})."
            _status.value = _status.value.copy(lastSoundSampleSummary = msg)
            AmbientAcousticLevel.UNKNOWN to msg
        } finally {
            runCatching { recorder?.release() }
        }
    }
}

// -----------------------------------------------------------------------------
// CAPABILITY #4: Authorized Audio & Media Recording Intelligence
// -----------------------------------------------------------------------------

enum class RecordingSessionState {
    IDLE,
    RECORDING,
    PAUSED
}

data class RecordedAudioClip(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val filePath: String,
    val durationSeconds: Long,
    val sizeBytes: Long,
    val transcriptSummary: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class RecordingStatusSnapshot(
    val state: RecordingSessionState = RecordingSessionState.IDLE,
    val activeClipTitle: String = "",
    val elapsedSeconds: Long = 0L,
    val playingClipId: String? = null,
    val statusNote: String = "Recorder ready (Mic permission gated)"
)

class RecordingIntelligenceEngine(private val context: Context) {

    private val recordingsDir: File by lazy {
        File(context.filesDir, "jarvis_recordings").apply { if (!exists()) mkdirs() }
    }
    private val metaFile = File(context.filesDir, "jarvis_recordings_index_v1.json")

    private var mediaRecorder: MediaRecorder? = null
    private var mediaPlayer: MediaPlayer? = null
    private var activeOutputFile: File? = null
    private var activeTitle: String = ""
    private var activeStartMillis: Long = 0L
    private var accumulatedPausedElapsedMs: Long = 0L

    private val _status = MutableStateFlow(RecordingStatusSnapshot())
    val status: StateFlow<RecordingStatusSnapshot> = _status.asStateFlow()

    private val _clips = MutableStateFlow(loadClips())
    val clips: StateFlow<List<RecordedAudioClip>> = _clips.asStateFlow()

    fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun startAudioRecording(titleHint: String = "Jarvis Voice Note"): Pair<Boolean, String> {
        if (!hasRecordAudioPermission()) {
            val msg = "Microphone permission required before recording audio. Grant mic access first."
            _status.value = _status.value.copy(statusNote = msg)
            return false to msg
        }
        if (_status.value.state != RecordingSessionState.IDLE) {
            return false to "A recording is already active (${_status.value.activeClipTitle}). Stop it first."
        }
        stopPlayback()

        val stamp = System.currentTimeMillis()
        val safeName = titleHint.trim().replace(Regex("[^A-Za-z0-9_ -]"), "_").take(36).ifBlank { "Recording" }
        val outFile = File(recordingsDir, "rec_${stamp}_${safeName.replace(' ', '_')}.m4a")

        return try {
            @Suppress("DEPRECATION")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(96000)
            mr.setAudioSamplingRate(44100)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()

            mediaRecorder = mr
            activeOutputFile = outFile
            activeTitle = safeName
            activeStartMillis = System.currentTimeMillis()
            accumulatedPausedElapsedMs = 0L
            RecordingStateTracker.isRecordingActive = true
            _status.value = RecordingStatusSnapshot(
                state = RecordingSessionState.RECORDING,
                activeClipTitle = safeName,
                elapsedSeconds = 0L,
                statusNote = "Recording active: \"$safeName\""
            )
            true to "Started audio recording \"$safeName\"."
        } catch (e: Exception) {
            runCatching { mediaRecorder?.release() }
            mediaRecorder = null
            activeOutputFile = null
            RecordingStateTracker.isRecordingActive = false
            val msg = "Android MediaRecorder could not start (${e.localizedMessage ?: "hardware unavailable"})."
            _status.value = RecordingStatusSnapshot(state = RecordingSessionState.IDLE, statusNote = msg)
            false to msg
        }
    }

    fun pauseRecording(): Pair<Boolean, String> {
        if (_status.value.state != RecordingSessionState.RECORDING) {
            return false to "No active recording to pause."
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return false to "Android pause requires API 24+."
        }
        return try {
            mediaRecorder?.pause()
            RecordingStateTracker.isRecordingActive = false
            accumulatedPausedElapsedMs += (System.currentTimeMillis() - activeStartMillis).coerceAtLeast(0L)
            _status.value = _status.value.copy(
                state = RecordingSessionState.PAUSED,
                elapsedSeconds = accumulatedPausedElapsedMs / 1000L,
                statusNote = "Recording paused (${accumulatedPausedElapsedMs / 1000L}s)"
            )
            true to "Recording paused."
        } catch (e: Exception) {
            false to "Pause failed: ${e.localizedMessage ?: "error"}"
        }
    }

    fun resumeRecording(): Pair<Boolean, String> {
        if (_status.value.state != RecordingSessionState.PAUSED) {
            return false to "Recording is not currently paused."
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return false to "Android resume requires API 24+."
        }
        return try {
            mediaRecorder?.resume()
            RecordingStateTracker.isRecordingActive = true
            activeStartMillis = System.currentTimeMillis()
            _status.value = _status.value.copy(
                state = RecordingSessionState.RECORDING,
                statusNote = "Recording resumed: \"$activeTitle\""
            )
            true to "Recording resumed."
        } catch (e: Exception) {
            false to "Resume failed: ${e.localizedMessage ?: "error"}"
        }
    }

    fun refreshElapsedSeconds(): Long {
        val st = _status.value
        val totalMs = when (st.state) {
            RecordingSessionState.RECORDING -> accumulatedPausedElapsedMs + (System.currentTimeMillis() - activeStartMillis)
            RecordingSessionState.PAUSED -> accumulatedPausedElapsedMs
            RecordingSessionState.IDLE -> 0L
        }.coerceAtLeast(0L)
        val secs = totalMs / 1000L
        if (st.state != RecordingSessionState.IDLE && st.elapsedSeconds != secs) {
            _status.value = st.copy(elapsedSeconds = secs)
        }
        return secs
    }

    fun stopRecording(): Pair<RecordedAudioClip?, String> {
        if (_status.value.state == RecordingSessionState.IDLE) {
            return null to "No active recording."
        }
        val finalSecs = refreshElapsedSeconds().coerceAtLeast(1L)
        val outFile = activeOutputFile
        val clipTitle = activeTitle.ifBlank { "Voice Recording" }

        runCatching { mediaRecorder?.stop() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        activeOutputFile = null
        RecordingStateTracker.isRecordingActive = false

        return if (outFile != null && outFile.exists() && outFile.length() > 0L) {
            val clip = RecordedAudioClip(
                title = clipTitle,
                filePath = outFile.absolutePath,
                durationSeconds = finalSecs,
                sizeBytes = outFile.length()
            )
            val updated = listOf(clip) + _clips.value
            _clips.value = updated
            persistClips(updated)
            _status.value = RecordingStatusSnapshot(
                state = RecordingSessionState.IDLE,
                statusNote = "Saved \"$clipTitle\" (${finalSecs}s, ${outFile.length() / 1024L} KB)"
            )
            clip to "Saved audio recording \"$clipTitle\" (${finalSecs}s)."
        } else {
            _status.value = RecordingStatusSnapshot(
                state = RecordingSessionState.IDLE,
                statusNote = "Recording stopped (empty or too short)."
            )
            null to "Recording stopped — audio buffer was empty or too short."
        }
    }

    fun attachTranscriptSummary(clipId: String, summary: String) {
        val updated = _clips.value.map {
            if (it.id == clipId) it.copy(transcriptSummary = summary.take(500)) else it
        }
        _clips.value = updated
        persistClips(updated)
    }

    fun renameClip(clipId: String, newTitle: String): Boolean {
        val clean = newTitle.trim().take(60)
        if (clean.isBlank()) return false
        val updated = _clips.value.map { if (it.id == clipId) it.copy(title = clean) else it }
        _clips.value = updated
        persistClips(updated)
        return true
    }

    fun deleteClip(clipId: String): Boolean {
        val target = _clips.value.firstOrNull { it.id == clipId } ?: return false
        if (_status.value.playingClipId == clipId) stopPlayback()
        runCatching { File(target.filePath).delete() }
        val updated = _clips.value.filterNot { it.id == clipId }
        _clips.value = updated
        persistClips(updated)
        return true
    }

    fun playClip(clipId: String): Pair<Boolean, String> {
        val clip = _clips.value.firstOrNull { it.id == clipId }
            ?: return false to "Recording not found."
        val f = File(clip.filePath)
        if (!f.exists()) return false to "Recording file missing from internal storage."
        stopPlayback()
        return try {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(f.absolutePath)
                prepare()
                setOnCompletionListener {
                    _status.value = _status.value.copy(playingClipId = null)
                }
                start()
            }
            _status.value = _status.value.copy(playingClipId = clipId, statusNote = "Playing \"${clip.title}\"")
            true to "Playing \"${clip.title}\"."
        } catch (e: Exception) {
            stopPlayback()
            false to "Playback error: ${e.localizedMessage ?: "codec unavailable"}"
        }
    }

    fun stopPlayback() {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        if (_status.value.playingClipId != null) {
            _status.value = _status.value.copy(playingClipId = null)
        }
    }

    data class RecordedAudioAttachment(
        val bytes: ByteArray,
        val mimeType: String,
        val displayName: String
    )

    fun buildAudioAttachmentForAi(clipId: String): Pair<RecordedAudioAttachment?, String> {
        val clip = _clips.value.firstOrNull { it.id == clipId }
            ?: return null to "Recording not found."
        val file = File(clip.filePath)
        if (!file.exists()) return null to "Recording file no longer exists."
        if (file.length() > AudioIntelligenceEngine.MAX_INLINE_AUDIO_BYTES) {
            return null to "Recording exceeds 20 MB AI inline upload limit."
        }
        val bytes = file.readBytes()
        return RecordedAudioAttachment(
            bytes = bytes,
            mimeType = "audio/mp4",
            displayName = "${clip.title}.m4a"
        ) to "Prepared \"${clip.title}\" (${bytes.size / 1024L} KB) for Audio Intelligence transcription."
    }

    fun prepareAuthorizedVideoCaptureUri(titleHint: String = "Jarvis Video"): Uri {
        val safe = titleHint.replace(Regex("[^A-Za-z0-9_-]"), "_").take(28).ifBlank { "video" }
        val videoFile = File(recordingsDir, "vid_${System.currentTimeMillis()}_$safe.mp4")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", videoFile)
    }

    private fun loadClips(): List<RecordedAudioClip> {
        return runCatching {
            if (!metaFile.exists()) return emptyList()
            val arr = JSONArray(metaFile.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val path = o.optString("filePath")
                if (path.isBlank()) null
                else RecordedAudioClip(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    filePath = path,
                    durationSeconds = o.optLong("durationSeconds"),
                    sizeBytes = o.optLong("sizeBytes"),
                    transcriptSummary = o.optString("transcriptSummary"),
                    createdAtMillis = o.optLong("createdAtMillis")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun persistClips(list: List<RecordedAudioClip>) {
        runCatching {
            val arr = JSONArray()
            list.take(50).forEach { c ->
                arr.put(JSONObject().apply {
                    put("id", c.id)
                    put("title", c.title)
                    put("filePath", c.filePath)
                    put("durationSeconds", c.durationSeconds)
                    put("sizeBytes", c.sizeBytes)
                    put("transcriptSummary", c.transcriptSummary)
                    put("createdAtMillis", c.createdAtMillis)
                })
            }
            metaFile.writeText(arr.toString())
        }
    }
}

// -----------------------------------------------------------------------------
// CAPABILITY #9: Attention, Deep Work & Focus Protection
// -----------------------------------------------------------------------------

enum class FocusModeProfile(val label: String, val blocksNonVip: Boolean) {
    NORMAL("Normal Balanced", false),
    DEEP_STUDY("Deep Study (VIP Only)", true),
    IN_CLASS("In Class Lecture", true),
    DRIVING("Driving Focus (Urgent Only)", true),
    REST_QUIET("Rest & Sleep Quiet", true)
}

data class FocusDecision(
    val allowImmediateAlert: Boolean,
    val shouldSpeakAloud: Boolean,
    val reason: String
)

data class SuppressedAlertItem(
    val id: String = UUID.randomUUID().toString(),
    val appName: String,
    val sender: String,
    val preview: String,
    val reasonSuppressed: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class AttentionFocusState(
    val profile: FocusModeProfile = FocusModeProfile.NORMAL,
    val sessionEndsAtMillis: Long? = null,
    val vipContacts: List<String> = listOf("Mummy", "Daddy", "Emergency"),
    val suppressedCount: Int = 0
)

class AttentionAndFocusEngine(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<AttentionFocusState> = _state.asStateFlow()

    private val _suppressedDigest = MutableStateFlow<List<SuppressedAlertItem>>(emptyList())
    val suppressedDigest: StateFlow<List<SuppressedAlertItem>> = _suppressedDigest.asStateFlow()

    fun setFocusProfile(profile: FocusModeProfile, durationMinutes: Int? = null): String {
        val endsAt = if (durationMinutes != null && durationMinutes > 0 && profile != FocusModeProfile.NORMAL) {
            System.currentTimeMillis() + durationMinutes * 60_000L
        } else null
        _state.value = _state.value.copy(profile = profile, sessionEndsAtMillis = endsAt)
        persistPrefs()
        val timeNote = if (durationMinutes != null && durationMinutes > 0 && profile != FocusModeProfile.NORMAL) {
            " for $durationMinutes minute(s)"
        } else ""
        return "Focus mode set to **${profile.label}**$timeNote. Non-VIP interruptions will be held silently in your Post-Focus Digest."
    }

    fun setVipContacts(contacts: List<String>) {
        val clean = contacts.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(20)
        _state.value = _state.value.copy(vipContacts = clean)
        persistPrefs()
    }

    fun checkTimerExpiry(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val endsAt = _state.value.sessionEndsAtMillis ?: return false
        if (nowMillis >= endsAt && _state.value.profile != FocusModeProfile.NORMAL) {
            _state.value = _state.value.copy(profile = FocusModeProfile.NORMAL, sessionEndsAtMillis = null)
            persistPrefs()
            return true
        }
        return false
    }

    fun evaluateNotificationInterruptibility(
        appName: String,
        sender: String,
        body: String,
        ongoingClassCourse: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): FocusDecision {
        checkTimerExpiry(nowMillis)
        val combinedLower = "$sender $body".lowercase(Locale.ROOT)
        val isEmergency = listOf("emergency", "urgent", "hospital", "911", "sos", "fire", "accident", "security alert")
            .any { combinedLower.contains(it) }
        if (isEmergency) {
            return FocusDecision(
                allowImmediateAlert = true,
                shouldSpeakAloud = _state.value.profile != FocusModeProfile.IN_CLASS,
                reason = "Emergency/urgent keyword bypassed Focus shield."
            )
        }

        val isVip = _state.value.vipContacts.any { vip ->
            vip.isNotBlank() && sender.contains(vip, ignoreCase = true)
        }
        if (isVip) {
            return FocusDecision(
                allowImmediateAlert = true,
                shouldSpeakAloud = _state.value.profile != FocusModeProfile.IN_CLASS && _state.value.profile != FocusModeProfile.REST_QUIET,
                reason = "VIP sender \"$sender\" allowed through Focus shield."
            )
        }

        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val isLateRestHours = hour >= 23 || hour < 6

        val activeProfile = _state.value.profile
        val blockReason = when {
            activeProfile.blocksNonVip -> "${activeProfile.label} active"
            ongoingClassCourse != null -> "Ongoing lecture ($ongoingClassCourse)"
            isLateRestHours && activeProfile != FocusModeProfile.NORMAL -> "Quiet rest hours"
            else -> null
        }

        if (blockReason != null) {
            val suppressed = SuppressedAlertItem(
                appName = appName,
                sender = sender.ifBlank { appName },
                preview = body.take(140),
                reasonSuppressed = blockReason,
                timestampMillis = nowMillis
            )
            val updated = (listOf(suppressed) + _suppressedDigest.value).take(40)
            _suppressedDigest.value = updated
            _state.value = _state.value.copy(suppressedCount = updated.size)
            return FocusDecision(
                allowImmediateAlert = false,
                shouldSpeakAloud = false,
                reason = "Deferred silently ($blockReason) to Post-Focus Digest."
            )
        }

        return FocusDecision(
            allowImmediateAlert = true,
            shouldSpeakAloud = true,
            reason = "Focus shield open (Normal mode)."
        )
    }

    fun drainSuppressedDigestSummary(): String {
        val items = _suppressedDigest.value
        if (items.isEmpty()) return "No missed interruptions were deferred during focus."
        _suppressedDigest.value = emptyList()
        _state.value = _state.value.copy(suppressedCount = 0)
        return buildString {
            appendLine("**Post-Focus Interruption Digest (${items.size} held safely):**")
            items.take(8).forEachIndexed { idx, item ->
                appendLine("${idx + 1}. [${item.appName}] ${item.sender}: \"${item.preview}\" _(${item.reasonSuppressed})_")
            }
        }.trim()
    }

    private fun loadInitialState(): AttentionFocusState {
        val prof = runCatching {
            FocusModeProfile.valueOf(prefs.getString(KEY_PROFILE, FocusModeProfile.NORMAL.name) ?: FocusModeProfile.NORMAL.name)
        }.getOrDefault(FocusModeProfile.NORMAL)
        val ends = prefs.getLong(KEY_ENDS_AT, 0L).takeIf { it > System.currentTimeMillis() }
        val vips = prefs.getString(KEY_VIPS, "Mummy,Daddy,Emergency")
            ?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }
            ?: listOf("Mummy", "Daddy")
        return AttentionFocusState(
            profile = if (ends == null && prefs.getLong(KEY_ENDS_AT, 0L) > 0L) FocusModeProfile.NORMAL else prof,
            sessionEndsAtMillis = ends,
            vipContacts = vips
        )
    }

    private fun persistPrefs() {
        prefs.edit()
            .putString(KEY_PROFILE, _state.value.profile.name)
            .putLong(KEY_ENDS_AT, _state.value.sessionEndsAtMillis ?: 0L)
            .putString(KEY_VIPS, _state.value.vipContacts.joinToString(","))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "jarvis_attention_focus_prefs"
        private const val KEY_PROFILE = "focus_profile"
        private const val KEY_ENDS_AT = "focus_ends_at"
        private const val KEY_VIPS = "focus_vips"
    }
}
