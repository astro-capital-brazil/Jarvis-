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
import com.example.model.VoicePersona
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
    private var currentPersona: VoicePersona = VoicePersona.MCU_BRITISH_MALE
    private var currentSpeedRate: Float = 1.0f
    private val mainHandler = Handler(Looper.getMainLooper())
    var onSpeechDoneCallback: (() -> Unit)? = null
    private var pendingOneShotDoneCallback: (() -> Unit)? = null

    @Volatile
    private var manuallyStopped = false
    private var activeLocaleTag: String = resolveInitialLocaleTag()

    @Volatile
    private var activeUtteranceId: String? = null
    @Volatile
    private var lastSpokenNormalized: String = ""
    @Volatile
    private var lastSpokenEndedAtMillis: Long = 0L
    private var pendingResumeRunnable: Runnable? = null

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

    private val _voiceDiagnosticsSummary = MutableStateFlow(
        "TTS pending initialization (Modulates pitch, cadence & pause segments natively without SSML emotion claims)."
    )
    val voiceDiagnosticsSummary: StateFlow<String> = _voiceDiagnosticsSummary.asStateFlow()

    @Volatile
    private var ttsInitializing: Boolean = true
    @Volatile
    private var boundEnginePackage: String? = null
    @Volatile
    private var triedGoogleFallback: Boolean = false
    @Volatile
    private var pendingSpeakRequest: Triple<String, com.example.intelligence.SpeechProsodyPlanner.VocalDeliveryMode?, (() -> Unit)?>? = null

    data class TtsEngineDiagnostic(
        val ready: Boolean,
        val initializing: Boolean,
        val boundEnginePackage: String?,
        val installedEnginePackages: List<String>,
        val googleTtsInstalled: Boolean,
        val activeVoiceSummary: String,
        val lastError: String?
    )

    init {
        initTtsEngine(preferredEngine = null)
    }

    private fun initTtsEngine(preferredEngine: String?) {
        ttsInitializing = true
        runCatching {
            val appCtx = context.applicationContext
            val listener = TextToSpeech.OnInitListener { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts
                    if (engine != null) {
                        val langResult = engine.setLanguage(Locale.UK)
                        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                            engine.setLanguage(Locale.US)
                        }
                        boundEnginePackage = preferredEngine ?: runCatching { engine.defaultEngine }.getOrNull()
                        ttsReady = true
                        ttsInitializing = false
                        _ttsInitializedState.value = true
                        _lastDiagnosticError.value = null
                        applyVoiceProfile(currentPersona)
                        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                _isSpeaking.value = true
                                pendingResumeRunnable?.let { mainHandler.removeCallbacks(it) }
                            }

                            override fun onDone(utteranceId: String?) {
                                if (activeUtteranceId != null && utteranceId != null && utteranceId != activeUtteranceId) {
                                    return
                                }
                                lastSpokenEndedAtMillis = System.currentTimeMillis()
                                _isSpeaking.value = false
                                schedulePostSpeechResume()
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                lastSpokenEndedAtMillis = System.currentTimeMillis()
                                _isSpeaking.value = false
                                schedulePostSpeechResume()
                            }
                        })
                        val pending = pendingSpeakRequest
                        pendingSpeakRequest = null
                        if (pending != null) {
                            mainHandler.post {
                                speak(pending.first, pending.second, pending.third)
                            }
                        }
                    }
                } else {
                    val engines = getInstalledTtsEngines()
                    if (!triedGoogleFallback && preferredEngine != GOOGLE_TTS_PACKAGE && GOOGLE_TTS_PACKAGE in engines) {
                        triedGoogleFallback = true
                        runCatching { tts?.shutdown() }
                        tts = null
                        initTtsEngine(preferredEngine = GOOGLE_TTS_PACKAGE)
                        return@OnInitListener
                    }
                    ttsReady = false
                    ttsInitializing = false
                    _ttsInitializedState.value = false
                    _lastDiagnosticError.value = "TTS engine init failed (status=$status, engines=${engines.ifEmpty { listOf("none") }})"
                    pendingSpeakRequest?.third?.invoke()
                    pendingSpeakRequest = null
                    Log.w(TAG, "TextToSpeech initialization failed with status=$status")
                }
            }
            tts = if (!preferredEngine.isNullOrBlank()) {
                TextToSpeech(appCtx, listener, preferredEngine)
            } else {
                TextToSpeech(appCtx, listener)
            }
        }.onFailure { err ->
            ttsReady = false
            ttsInitializing = false
            _ttsInitializedState.value = false
            _lastDiagnosticError.value = "TTS unavailable on device: ${err.localizedMessage}"
            pendingSpeakRequest?.third?.invoke()
            pendingSpeakRequest = null
            Log.w(TAG, "TextToSpeech constructor failed safely", err)
        }
    }

    fun getInstalledTtsEngines(): List<String> {
        val packages = linkedSetOf<String>()
        runCatching {
            val pm = context.packageManager
            val services = pm.queryIntentServices(Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), 0)
            services.forEach { ri ->
                ri.serviceInfo?.packageName?.takeIf { it.isNotBlank() }?.let { packages.add(it) }
            }
            @Suppress("DEPRECATION")
            tts?.engines?.forEach { info ->
                info.name?.takeIf { it.isNotBlank() }?.let { packages.add(it) }
            }
            if (isPackageInstalled(GOOGLE_TTS_PACKAGE)) {
                packages.add(GOOGLE_TTS_PACKAGE)
            }
        }
        return packages.toList()
    }

    private fun isPackageInstalled(packageName: String): Boolean {
        return runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(packageName, 0)
            true
        }.getOrDefault(false)
    }

    fun retryInitIfNeeded(preferGoogleTts: Boolean = true) {
        if (ttsReady || ttsInitializing) return
        val engines = getInstalledTtsEngines()
        val chosen = if (preferGoogleTts && GOOGLE_TTS_PACKAGE in engines) GOOGLE_TTS_PACKAGE else engines.firstOrNull()
        runCatching { tts?.shutdown() }
        tts = null
        initTtsEngine(preferredEngine = chosen)
    }

    fun diagnoseTtsEngineStatus(): TtsEngineDiagnostic {
        val engines = getInstalledTtsEngines()
        val googleInstalled = GOOGLE_TTS_PACKAGE in engines || isPackageInstalled(GOOGLE_TTS_PACKAGE)
        val reportedEngine = boundEnginePackage
            ?: runCatching { tts?.defaultEngine }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: if (googleInstalled) GOOGLE_TTS_PACKAGE else engines.firstOrNull()
        return TtsEngineDiagnostic(
            ready = ttsReady,
            initializing = ttsInitializing,
            boundEnginePackage = reportedEngine,
            installedEnginePackages = engines,
            googleTtsInstalled = googleInstalled,
            activeVoiceSummary = _voiceDiagnosticsSummary.value,
            lastError = _lastDiagnosticError.value
        )
    }

    private fun schedulePostSpeechResume() {
        pendingResumeRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            pendingResumeRunnable = null
            if (!_isSpeaking.value && !manuallyStopped) {
                pendingOneShotDoneCallback?.invoke()
                pendingOneShotDoneCallback = null
                onSpeechDoneCallback?.invoke()
            }
        }
        pendingResumeRunnable = r
        // 1050ms acoustic tail cooldown prevents device microphone from picking up Jarvis speaker echo
        mainHandler.postDelayed(r, 1050L)
    }

    private fun resolveInitialLocaleTag(): String {
        val tag = Locale.getDefault().toLanguageTag()
        return if (tag.isBlank() || tag == "und") "en-US" else tag
    }

    fun isTtsReady(): Boolean = ttsReady

    fun setVoiceGender(gender: VoiceGender) {
        currentGender = gender
        if (currentPersona.baseGender != gender) {
            currentPersona = if (gender == VoiceGender.FEMALE) {
                VoicePersona.WARM_FEMALE
            } else {
                VoicePersona.MCU_BRITISH_MALE
            }
        }
        if (ttsReady) {
            applyVoiceProfile(currentPersona)
        }
    }

    fun setVoicePersona(persona: VoicePersona) {
        currentPersona = persona
        currentGender = persona.baseGender
        if (ttsReady) {
            applyVoiceProfile(persona)
        }
    }

    fun setSpeechSpeed(rate: Float) {
        currentSpeedRate = rate.coerceIn(0.65f, 1.6f)
        if (ttsReady) {
            applyVoiceProfile(currentPersona)
        }
    }

    fun isRecentTtsEcho(candidate: String): Boolean {
        val elapsed = System.currentTimeMillis() - lastSpokenEndedAtMillis
        return isLikelyEchoTranscript(candidate, lastSpokenNormalized, elapsed, maxWindowMs = 6000L)
    }

    companion object {
        const val GOOGLE_TTS_PACKAGE = "com.google.android.tts"
        private val ACADEMIC_CODE_MAP = listOf(
            Regex("\\b(?:me|emmy|mi|mee)\\s*-?\\s*(\\d{3})\\b", RegexOption.IGNORE_CASE) to "MEE $1",
            Regex("\\b(?:math|mat|mth)\\s*-?\\s*(\\d{3})\\b", RegexOption.IGNORE_CASE) to "MTH $1",
            Regex("\\b(?:pi|pie|fi|phy)\\s*-?\\s*(\\d{3})\\b", RegexOption.IGNORE_CASE) to "PHY $1",
            Regex("\\b(?:chem|chm)\\s*-?\\s*(\\d{3})\\b", RegexOption.IGNORE_CASE) to "CHM $1",
            Regex("\\b(?:bio)\\s*-?\\s*(\\d{3})\\b", RegexOption.IGNORE_CASE) to "BIO $1",
            Regex("\\b(?:gst)\\s*-?\\s*(\\d{3})\\b", RegexOption.IGNORE_CASE) to "GST $1",
            Regex("\\b(?:jar\\s+vis|javis|jarviz|gervis|jervis|charvis)\\b", RegexOption.IGNORE_CASE) to "Jarvis"
        )

        fun normalizeSpokenTranscript(raw: String): String {
            var out = raw.trim().replace(Regex("\\s+"), " ")
            if (out.isBlank()) return ""
            ACADEMIC_CODE_MAP.forEach { (pattern, replacement) ->
                out = out.replace(pattern, replacement)
            }
            return out.trim()
        }

        fun selectBestRecognitionCandidate(matches: List<String>?): String =
            selectBestRecognitionCandidate(matches, null)

        fun selectBestRecognitionCandidate(
            matches: List<String>?,
            confidenceScores: FloatArray?
        ): String {
            if (matches.isNullOrEmpty()) return ""
            val scoredCandidates = matches.mapIndexedNotNull { idx, raw ->
                val norm = normalizeSpokenTranscript(raw)
                if (norm.isBlank()) return@mapIndexedNotNull null
                val lower = norm.lowercase()
                var score = norm.length.coerceAtMost(60).toFloat()
                val conf = confidenceScores?.getOrNull(idx)
                if (conf != null && conf > 0f) {
                    score += conf * 45f
                }
                if (lower.contains("jarvis")) score += 50f
                if (Regex("\\b(MEE|MTH|PHY|CHM|BIO|GST)\\s*\\d{3}\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
                    score += 35f
                }
                if (Regex("\\b(call|timer|alarm|translate|summarize|open|lock|save|study|pdf|build|code)\\b").containsMatchIn(lower)) {
                    score += 18f
                }
                if (Regex("\\d").containsMatchIn(norm)) score += 10f
                norm to score
            }
            return scoredCandidates.maxByOrNull { it.second }?.first ?: ""
        }

        fun isLikelyEchoTranscript(
            heardRaw: String,
            lastSpokenNormalized: String,
            msSinceSpeechEnded: Long,
            maxWindowMs: Long = 6000L
        ): Boolean {
            if (lastSpokenNormalized.isBlank() || msSinceSpeechEnded > maxWindowMs) return false
            val heardNorm = heardRaw.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
            if (heardNorm.length < 4) return false
            if (lastSpokenNormalized.contains(heardNorm) || heardNorm.contains(lastSpokenNormalized.take(30))) {
                return true
            }
            val heardTokens = heardNorm.split(" ").filter { it.length >= 3 }.toSet()
            val spokenTokens = lastSpokenNormalized.split(" ").filter { it.length >= 3 }.toSet()
            if (heardTokens.isEmpty() || spokenTokens.isEmpty()) return false
            val overlap = heardTokens.count { it in spokenTokens }.toFloat() / heardTokens.size.toFloat()
            return overlap >= 0.45f
        }

        fun sanitizeForSpeech(raw: String): String =
            com.example.intelligence.NaturalSpeechNormalizer.normalizeForSpeech(raw, maxLength = 3200)

        fun applyMcuJarvisVoice(engine: TextToSpeech, gender: VoiceGender, speedRate: Float = 1.0f) {
            val defaultPersona = if (gender == VoiceGender.FEMALE) {
                VoicePersona.WARM_FEMALE
            } else {
                VoicePersona.MCU_BRITISH_MALE
            }
            applyVoicePersona(engine, defaultPersona, speedRate)
        }

        fun applyVoicePersona(
            engine: TextToSpeech,
            persona: VoicePersona,
            speedRate: Float = 1.0f
        ): String {
            return try {
                val voices = engine.voices?.toList().orEmpty()
                val englishVoices = voices.filter {
                    it.locale.language.equals("en", ignoreCase = true) && !it.isNetworkConnectionRequired
                }.ifEmpty {
                    voices.filter { it.locale.language.equals("en", ignoreCase = true) }
                }
                val countryVoices = englishVoices.filter {
                    it.locale.country.equals(persona.preferredCountry, ignoreCase = true)
                }
                val cleanRate = speedRate.coerceIn(0.65f, 1.6f)
                engine.setPitch(persona.pitch)
                engine.setSpeechRate(persona.rateMultiplier * cleanRate)

                fun scoreQualityAndGender(v: android.speech.tts.Voice, wantFemale: Boolean): Int {
                    val n = v.name.lowercase()
                    var score = 0
                    if (!v.isNetworkConnectionRequired) score += 200
                    if (v.locale.country.equals(persona.preferredCountry, ignoreCase = true)) score += 120
                    score += when {
                        v.quality >= android.speech.tts.Voice.QUALITY_VERY_HIGH -> 90
                        v.quality >= android.speech.tts.Voice.QUALITY_HIGH -> 65
                        v.quality >= android.speech.tts.Voice.QUALITY_NORMAL -> 30
                        else -> 0
                    }
                    val looksFemale = n.contains("female") || n.contains("-f-") || n.contains("gb-a") ||
                        n.contains("gba") || n.contains("gbb") || n.contains("us-s") || n.contains("tpf") || n.contains("iob")
                    val looksMale = n.contains("male") || n.contains("-m-") || n.contains("rjs") ||
                        n.contains("gbd") || n.contains("fis") || n.contains("gb-r") || n.contains("gb-d") ||
                        n.contains("us-d") || n.contains("tpd") || n.contains("iol") || n.contains("iom") || n.contains("iog")
                    if (wantFemale && looksFemale) score += 80
                    if (!wantFemale && looksMale) score += 80
                    if (wantFemale && looksMale) score -= 50
                    if (!wantFemale && looksFemale) score -= 50
                    return score
                }

                val wantFemale = persona.baseGender == VoiceGender.FEMALE
                val candidatePool = countryVoices.ifEmpty { englishVoices }
                val preferred = candidatePool.maxByOrNull { scoreQualityAndGender(it, wantFemale) }

                if (preferred != null) {
                    engine.voice = preferred
                    val qLabel = when {
                        preferred.quality >= android.speech.tts.Voice.QUALITY_VERY_HIGH -> "VERY_HIGH"
                        preferred.quality >= android.speech.tts.Voice.QUALITY_HIGH -> "HIGH"
                        preferred.quality >= android.speech.tts.Voice.QUALITY_NORMAL -> "NORMAL"
                        else -> "BASIC"
                    }
                    val offlineLabel = if (preferred.isNetworkConnectionRequired) "Network" else "Offline"
                    "Voice=${preferred.name} (${preferred.locale.toLanguageTag()}, $qLabel, $offlineLabel) | Persona=${persona.displayLabel} | Acoustic cadence active"
                } else {
                    val targetLocale = if (persona.preferredCountry.equals("GB", ignoreCase = true)) Locale.UK else Locale.US
                    val res = engine.setLanguage(targetLocale)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(Locale.US)
                    }
                    "Locale fallback=${targetLocale.toLanguageTag()} | Persona=${persona.displayLabel} (No voice list exposed by device OEM TTS)"
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to select specific voice profile, using locale pitch/rate fallback", e)
                "Fallback prosody active for ${persona.displayLabel} (${e.localizedMessage ?: "OEM limit"})"
            }
        }
    }

    private fun applyVoiceProfile(persona: VoicePersona) {
        val engine = tts ?: return
        _voiceDiagnosticsSummary.value = applyVoicePersona(engine, persona, currentSpeedRate)
    }

    fun speak(text: String, onComplete: (() -> Unit)? = null) {
        speak(text = text, deliveryMode = null, onComplete = onComplete)
    }

    fun speak(
        text: String,
        deliveryMode: com.example.intelligence.SpeechProsodyPlanner.VocalDeliveryMode?,
        onComplete: (() -> Unit)? = null
    ) {
        if (text.isBlank()) {
            onComplete?.invoke()
            return
        }
        if (!ttsReady) {
            pendingSpeakRequest = Triple(text, deliveryMode, onComplete)
            retryInitIfNeeded(preferGoogleTts = true)
            return
        }
        val cleanForSpeech = sanitizeForSpeech(text)
        if (cleanForSpeech.isBlank()) {
            onComplete?.invoke()
            return
        }
        val resolvedDelivery = deliveryMode ?: com.example.intelligence.SpeechProsodyPlanner.inferDeliveryMode(cleanForSpeech)
        val segments = com.example.intelligence.SpeechProsodyPlanner.planSegments(cleanForSpeech, resolvedDelivery)
        if (segments.isEmpty()) {
            onComplete?.invoke()
            return
        }
        pendingResumeRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingResumeRunnable = null
        pendingOneShotDoneCallback = onComplete
        lastSpokenNormalized = cleanForSpeech.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()

        val finalUtteranceId = UUID.randomUUID().toString()
        activeUtteranceId = finalUtteranceId
        try {
            // Stop active mic before speaking so mic cannot capture TTS output
            if (_isListening.value) {
                runCatching { speechRecognizer?.cancel() }
                _isListening.value = false
            }
            val basePitch = currentPersona.pitch
            val baseRate = currentPersona.rateMultiplier * currentSpeedRate.coerceIn(0.65f, 1.6f)
            val engine = tts
            if (engine == null) {
                pendingOneShotDoneCallback = null
                onComplete?.invoke()
                return
            }

            segments.forEachIndexed { index, seg ->
                val isFirst = index == 0
                val isLast = index == segments.lastIndex
                val queueMode = if (isFirst) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                val segPitch = (basePitch * seg.pitchMultiplier).coerceIn(0.75f, 1.45f)
                val segRate = (baseRate * seg.rateMultiplier).coerceIn(0.65f, 1.6f)
                val segUtteranceId = if (isLast && seg.pauseAfterMs <= 0L) {
                    finalUtteranceId
                } else {
                    "${finalUtteranceId}_seg_$index"
                }

                engine.setPitch(segPitch)
                engine.setSpeechRate(segRate)
                engine.speak(seg.text, queueMode, null, segUtteranceId)

                if (seg.pauseAfterMs > 0L) {
                    val pauseId = if (isLast) finalUtteranceId else "${finalUtteranceId}_pause_$index"
                    engine.playSilentUtterance(seg.pauseAfterMs, TextToSpeech.QUEUE_ADD, pauseId)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "TTS speak failed", e)
            pendingOneShotDoneCallback = null
            _isSpeaking.value = false
            onComplete?.invoke()
        }
    }

    fun stopSpeaking() {
        pendingResumeRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingResumeRunnable = null
        pendingOneShotDoneCallback = null
        activeUtteranceId = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _isSpeaking.value = false
        lastSpokenEndedAtMillis = System.currentTimeMillis()
    }

    fun startListening(
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        fastOneShot: Boolean = true
    ) {
        mainHandler.post {
            startListeningInternal(
                onResult = onResult,
                onError = onError,
                retryAttempt = 0,
                fastOneShot = fastOneShot
            )
        }
    }

    /**
     * Explicit single-shot tap-to-listen entry point.
     * Tunes SpeechRecognizer silence bounds tightly so commands trigger immediately when spoken.
     */
    fun startListeningOnceFast(
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        startListening(
            onResult = onResult,
            onError = onError,
            fastOneShot = true
        )
    }

    private fun startListeningInternal(
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        retryAttempt: Int,
        fastOneShot: Boolean = true
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            val addr = runCatching { com.example.data.JarvisVaultRepository(context.applicationContext).getPreferredAddress() }.getOrDefault("Sir")
            val msg = "No Speech Recognition app/service found on this device (install Google app/Speech Services). Type below, $addr."
            _lastDiagnosticError.value = msg
            onError(msg)
            return
        }

        manuallyStopped = false
        stopSpeaking()
        val listenStartedAt = System.currentTimeMillis()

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

                        if ((error == 12 || error == 13) && activeLocaleTag != "en-US" && retryAttempt == 0) {
                            activeLocaleTag = "en-US"
                            startListeningInternal(onResult, onError, retryAttempt = 1, fastOneShot = fastOneShot)
                            return
                        }
                        if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY && retryAttempt < 2) {
                            mainHandler.postDelayed({
                                if (!manuallyStopped) {
                                    startListeningInternal(onResult, onError, retryAttempt + 1, fastOneShot = fastOneShot)
                                }
                            }, if (fastOneShot) 180L else 350L)
                            return
                        }

                        val addr = runCatching { com.example.data.JarvisVaultRepository(context.applicationContext).getPreferredAddress() }.getOrDefault("Sir")
                        val message = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH -> "Sorry $addr, I caught a faint sound but missed the words — please repeat that once."
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I didn't hear you clearly, $addr. Tap the mic or J icon and speak right away."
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
                        val confidences = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                        val spoken = selectBestRecognitionCandidate(matches, confidences)
                        if (spoken.isNotEmpty()) {
                            if (_isSpeaking.value || isRecentTtsEcho(spoken)) {
                                Log.d(TAG, "Ignored TTS self-echo in foreground speech: $spoken")
                                return
                            }
                            Log.d(TAG, "One-shot speech recognized in ${System.currentTimeMillis() - listenStartedAt}ms: $spoken")
                            _lastDiagnosticError.value = null
                            onResult(spoken)
                        } else {
                            val addr = runCatching { com.example.data.JarvisVaultRepository(context.applicationContext).getPreferredAddress() }.getOrDefault("Sir")
                            onError("I didn't catch that clearly, $addr. Could you say it one more time?")
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                        if (partial.isNotBlank()) {
                            _partialTranscript.value = normalizeSpokenTranscript(partial)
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
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 6)
                if (fastOneShot) {
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1150L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 950L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 450L)
                } else {
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 900L)
                }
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
            pendingResumeRunnable?.let { mainHandler.removeCallbacks(it) }
            pendingResumeRunnable = null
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
