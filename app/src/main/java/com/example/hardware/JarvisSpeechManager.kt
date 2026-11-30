package com.example.hardware

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.model.VoiceGender
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

private const val TAG = "JarvisSpeech"

class JarvisSpeechManager(private val context: Context) {

    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var currentGender: VoiceGender = VoiceGender.MALE
    private var currentSpeedRate: Float = 1.0f
    private val mainHandler = Handler(Looper.getMainLooper())
    var onSpeechDoneCallback: (() -> Unit)? = null
    private var pendingOneShotDoneCallback: (() -> Unit)? = null

    @Volatile
    private var manuallyStopped = false
    private var activeLocaleTag: String = resolveInitialLocaleTag()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _lastDiagnosticError = MutableStateFlow<String?>(null)
    val lastDiagnosticError: StateFlow<String?> = _lastDiagnosticError.asStateFlow()

    private val _ttsInitializedState = MutableStateFlow(false)
    val ttsInitializedState: StateFlow<Boolean> = _ttsInitializedState.asStateFlow()

    init {
        runCatching {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val langResult = tts?.setLanguage(Locale.UK)
                    if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts?.setLanguage(Locale.US)
                    }
                    ttsReady = true
                    _ttsInitializedState.value = true
                    applyVoiceProfile(currentGender)
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                            mainHandler.post {
                                pendingOneShotDoneCallback?.invoke()
                                pendingOneShotDoneCallback = null
                                onSpeechDoneCallback?.invoke()
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                            mainHandler.post {
                                pendingOneShotDoneCallback?.invoke()
                                pendingOneShotDoneCallback = null
                                onSpeechDoneCallback?.invoke()
                            }
                        }
                    })
                } else {
                    ttsReady = false
                    _ttsInitializedState.value = false
                    _lastDiagnosticError.value = "TTS engine init failed (status=$status)"
                    Log.w(TAG, "TextToSpeech initialization failed with status=$status")
                }
            }
        }.onFailure { err ->
            ttsReady = false
            _ttsInitializedState.value = false
            _lastDiagnosticError.value = "TTS unavailable on device: ${err.localizedMessage}"
            Log.w(TAG, "TextToSpeech constructor failed safely", err)
        }
    }

    private fun resolveInitialLocaleTag(): String {
        val tag = Locale.getDefault().toLanguageTag()
        return if (tag.isBlank() || tag == "und") "en-US" else tag
    }

    fun isTtsReady(): Boolean = ttsReady

    fun setVoiceGender(gender: VoiceGender) {
        currentGender = gender
        if (ttsReady) {
            applyVoiceProfile(gender)
        }
    }

    fun setSpeechSpeed(rate: Float) {
        currentSpeedRate = rate.coerceIn(0.65f, 1.6f)
        if (ttsReady) {
            applyVoiceProfile(currentGender)
        }
    }

    companion object {
        fun sanitizeForSpeech(raw: String): String {
            return raw
                .replace(Regex("\\[STUDIO_IMG:[^\\]]+\\]"), " ")
                .replace(Regex("https?://\\S+"), "link available on screen")
                .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), " ")
                .replace(Regex("[\\u2600-\\u27BF\\uFE0F\\u200D]+"), " ")
                .replace("**", "")
                .replace(Regex("\\*[^*\\n]{1,45}\\*"), " ") // strip *dramatic stage directions* for clean voice
                .replace(Regex("[*_`#>]"), "")
                .replace("\n", ". ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(3200)
        }

        fun applyMcuJarvisVoice(engine: TextToSpeech, gender: VoiceGender, speedRate: Float = 1.0f) {
            try {
                val voices = engine.voices?.toList().orEmpty()
                val ukVoices = voices.filter {
                    it.locale.language.equals("en", ignoreCase = true) &&
                        it.locale.country.equals("GB", ignoreCase = true)
                }
                val englishVoices = voices.filter { it.locale.language.equals("en", ignoreCase = true) }
                val cleanRate = speedRate.coerceIn(0.65f, 1.6f)

                val preferred = when (gender) {
                    VoiceGender.MALE -> {
                        // Calm, charismatic British accent delivering natural conversational American-English phrasing
                        engine.setPitch(0.91f)
                        engine.setSpeechRate(0.98f * cleanRate)
                        ukVoices.firstOrNull { v ->
                            val n = v.name.lowercase()
                            n.contains("rjs") || n.contains("gbd") || n.contains("fis") ||
                                n.contains("gb-r") || n.contains("gb-d") || n.contains("male") || n.contains("-m-")
                        } ?: ukVoices.firstOrNull { v ->
                            val n = v.name.lowercase()
                            !n.contains("female") && !n.contains("gb-a") && !n.contains("gba") &&
                                !n.contains("gbb") && !n.contains("gbc")
                        } ?: englishVoices.firstOrNull { v ->
                            val n = v.name.lowercase()
                            n.contains("male") || n.contains("-m-") || n.contains("iol") ||
                                n.contains("gb-r") || n.contains("us-d") || n.contains("sfg")
                        } ?: ukVoices.firstOrNull()
                    }
                    VoiceGender.FEMALE -> {
                        engine.setPitch(1.14f)
                        engine.setSpeechRate(1.01f * cleanRate)
                        ukVoices.firstOrNull { v ->
                            val n = v.name.lowercase()
                            n.contains("female") || n.contains("-f-") || n.contains("gb-a") || n.contains("gba")
                        } ?: englishVoices.firstOrNull { v ->
                            val n = v.name.lowercase()
                            n.contains("female") || n.contains("-f-") ||
                                n.contains("gb-a") || n.contains("us-s") || n.contains("iob")
                        }
                    }
                }
                if (preferred != null) {
                    engine.voice = preferred
                } else {
                    val res = engine.setLanguage(Locale.UK)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(Locale.US)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to select specific MCU voice profile, using UK pitch/rate fallback", e)
            }
        }
    }

    private fun applyVoiceProfile(gender: VoiceGender) {
        val engine = tts ?: return
        applyMcuJarvisVoice(engine, gender, currentSpeedRate)
    }

    fun speak(text: String, onComplete: (() -> Unit)? = null) {
        if (text.isBlank()) {
            onComplete?.invoke()
            return
        }
        if (!ttsReady) {
            onComplete?.invoke()
            return
        }
        val cleanForSpeech = sanitizeForSpeech(text)
        if (cleanForSpeech.isBlank()) {
            onComplete?.invoke()
            return
        }
        pendingOneShotDoneCallback = onComplete
        try {
            tts?.speak(cleanForSpeech, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        } catch (e: Exception) {
            Log.w(TAG, "TTS speak failed", e)
            pendingOneShotDoneCallback = null
            onComplete?.invoke()
        }
    }

    fun stopSpeaking() {
        pendingOneShotDoneCallback = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _isSpeaking.value = false
    }

    fun startListening(
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        mainHandler.post {
            startListeningInternal(
                onResult = onResult,
                onError = onError,
                retryAttempt = 0
            )
        }
    }

    private fun startListeningInternal(
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        retryAttempt: Int
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            val msg = "No Speech Recognition app/service found on this device (install Google app/Speech Services). Type below, Boss."
            _lastDiagnosticError.value = msg
            onError(msg)
            return
        }

        manuallyStopped = false
        stopSpeaking()

        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                        _partialTranscript.value = "Listening..."
                        _lastDiagnosticError.value = null
                    }

                    override fun onBeginningOfSpeech() {}

                    override fun onRmsChanged(rmsdB: Float) {
                        _rmsLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        _isListening.value = false
                        _rmsLevel.value = 0f
                    }

                    override fun onError(error: Int) {
                        _isListening.value = false
                        _rmsLevel.value = 0f
                        _partialTranscript.value = ""
                        if (manuallyStopped) return

                        // Automatic fallback if locale is unsupported or recognizer was briefly busy
                        if ((error == 12 || error == 13) && activeLocaleTag != "en-US" && retryAttempt == 0) {
                            activeLocaleTag = "en-US"
                            startListeningInternal(onResult, onError, retryAttempt = 1)
                            return
                        }
                        if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY && retryAttempt < 2) {
                            mainHandler.postDelayed({
                                if (!manuallyStopped) {
                                    startListeningInternal(onResult, onError, retryAttempt + 1)
                                }
                            }, 350L)
                            return
                        }

                        val message = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH -> "I didn't hear words clearly, Boss. Speak closer and try again."
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No voice detected. Tap 'Hey Jarvis' and speak right away, Boss."
                            SpeechRecognizer.ERROR_AUDIO -> "Microphone hardware audio error on device."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required — grant it once in Permissions."
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech engine was busy; tap mic again in a moment."
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                "Speech service needs internet or offline English pack installed."
                            12, 13 -> "Device speech language pack missing — switched fallback to en-US."
                            else -> "Voice recognition code $error — check Google Speech Services or type below."
                        }
                        _lastDiagnosticError.value = "SpeechRecognizer error #$error: $message"
                        onError(message)
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        _rmsLevel.value = 0f
                        _partialTranscript.value = ""
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val spoken = matches?.firstOrNull()?.trim().orEmpty()
                        if (spoken.isNotEmpty()) {
                            _lastDiagnosticError.value = null
                            onResult(spoken)
                        } else {
                            onError("Nothing recognized, Boss. Try again.")
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                        if (partial.isNotBlank()) {
                            _partialTranscript.value = partial
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeLocaleTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, activeLocaleTag)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1200L)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            }
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            _isListening.value = false
            val msg = "Could not start microphone: ${e.localizedMessage ?: "unknown error"}"
            _lastDiagnosticError.value = msg
            onError(msg)
        }
    }

    fun stopListening() {
        mainHandler.post {
            manuallyStopped = true
            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
            } catch (_: Exception) {
            }
            _isListening.value = false
            _rmsLevel.value = 0f
            _partialTranscript.value = ""
        }
    }

    fun release() {
        mainHandler.post {
            manuallyStopped = true
            pendingOneShotDoneCallback = null
            try {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
                speechRecognizer = null
                tts?.stop()
                tts?.shutdown()
                tts = null
            } catch (_: Exception) {
            }
        }
    }
}
