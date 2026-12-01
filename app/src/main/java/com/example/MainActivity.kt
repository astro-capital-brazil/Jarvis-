package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.diagnostics.JarvisStepCompatibilityProbe
import com.example.diagnostics.JarvisStepNotifier
import com.example.hardware.JarvisSpeechManager
import com.example.model.JarvisMode
import com.example.ui.JarvisHomeScreen
import com.example.ui.theme.JarvisTheme
import com.example.viewmodel.JarvisOfflineBrain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

data class IncomingShareContent(
    val text: String? = null,
    val streamUri: Uri? = null,
    val mimeType: String? = null
)

data class IncomingBubbleAction(
    val prompt: String? = null,
    val triggerMic: Boolean = false
)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        JarvisStepNotifier.recordPass(
            "UI/Activity",
            "MainActivity.onCreate",
            "Restored Step-1 Jarvis Home on Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        )

        runCatching {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            )
        }.onFailure {
            runCatching { WindowCompat.setDecorFitsSystemWindows(window, false) }
        }

        setContent {
            JarvisTheme {
                JarvisStepOneHost()
            }
        }
    }
}

@Composable
private fun JarvisStepOneHost() {
    val context = LocalContext.current
    val appContext = context.applicationContext ?: context

    val speechManager = remember(appContext) {
        runCatching {
            JarvisSpeechManager(appContext).also {
                JarvisStepNotifier.recordPass("Voice", "JarvisSpeechManager Init", "Created TTS & SpeechRecognizer manager")
            }
        }.onFailure { err ->
            JarvisStepNotifier.recordCrash("Voice", "JarvisSpeechManager Init", err)
        }.getOrNull()
    }

    DisposableEffect(speechManager) {
        onDispose {
            runCatching { speechManager?.release() }
        }
    }

    val fallbackBoolFlow = remember { MutableStateFlow(false) }
    val fallbackTextFlow = remember { MutableStateFlow("") }
    val fallbackFloatFlow = remember { MutableStateFlow(0f) }

    val isListening by (speechManager?.isListening ?: fallbackBoolFlow).collectAsStateWithLifecycle()
    val isSpeaking by (speechManager?.isSpeaking ?: fallbackBoolFlow).collectAsStateWithLifecycle()
    val partialTranscript by (speechManager?.partialTranscript ?: fallbackTextFlow).collectAsStateWithLifecycle()
    val rmsLevel by (speechManager?.rmsLevel ?: fallbackFloatFlow).collectAsStateWithLifecycle()

    val diagLines by JarvisStepNotifier.lines.collectAsStateWithLifecycle()
    var lastVoiceMessage by remember { mutableStateOf<String?>(null) }
    var isScanning by remember { mutableStateOf(true) }
    var scanNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(scanNonce, speechManager) {
        isScanning = true
        withContext(Dispatchers.Default) {
            JarvisStepCompatibilityProbe.runFullDeviceAndFeatureScan(
                context = appContext,
                speechManager = speechManager
            )
        }
        JarvisStepNotifier.postSystemSummaryNotification(appContext)
        isScanning = false
    }

    val startVoiceCapture: () -> Unit = {
        val mgr = speechManager
        if (mgr == null) {
            val msg = "Speech engine failed to initialize on this device."
            lastVoiceMessage = msg
            JarvisStepNotifier.recordWarn("Voice", "Hey Jarvis Tap", msg)
        } else {
            JarvisStepNotifier.recordPass("Voice", "SpeechRecognizer.startListening", "Microphone listening requested")
            mgr.startListening(
                onResult = { spoken ->
                    JarvisStepNotifier.recordPass("Voice", "Speech Result", "Heard: $spoken")
                    val reply = runCatching {
                        JarvisOfflineBrain.buildReply(spoken, mode = JarvisMode.NORMAL)
                    }.onFailure { err ->
                        JarvisStepNotifier.recordCrash("Intelligence", "JarvisOfflineBrain.buildReply", err)
                    }.getOrElse {
                        "I heard \"$spoken\", Boss. Diagnostic mode active."
                    }
                    lastVoiceMessage = "You: $spoken\nJARVIS: $reply"
                    mgr.speak(reply)
                },
                onError = { errMsg ->
                    lastVoiceMessage = errMsg
                    JarvisStepNotifier.recordWarn("Voice", "SpeechRecognizer Callback", errMsg)
                }
            )
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            JarvisStepNotifier.recordPass("Voice", "RECORD_AUDIO Permission", "Granted by user")
            startVoiceCapture()
        } else {
            val msg = "Microphone permission denied — allow Microphone to use Hey Jarvis."
            lastVoiceMessage = msg
            JarvisStepNotifier.recordWarn("Voice", "RECORD_AUDIO Permission", msg)
        }
    }

    JarvisHomeScreen(
        isListening = isListening,
        isSpeaking = isSpeaking,
        rmsLevel = rmsLevel,
        partialTranscript = partialTranscript,
        lastVoiceMessage = lastVoiceMessage,
        diagLines = diagLines,
        isScanning = isScanning,
        onVoiceButtonClick = {
            if (isListening) {
                speechManager?.stopListening()
                JarvisStepNotifier.recordPass("Voice", "Stop Listening", "User stopped voice listening")
            } else {
                val hasMic = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasMic) {
                    startVoiceCapture()
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        },
        onRescanClick = { scanNonce++ }
    )
}
