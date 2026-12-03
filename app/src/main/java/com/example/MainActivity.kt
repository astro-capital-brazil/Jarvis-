package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.example.data.JarvisAiRepository
import com.example.data.JarvisFirestoreRepository
import com.example.data.SupabaseAiClient
import com.example.data.SupabaseRepository
import com.example.diagnostics.JarvisStepCompatibilityProbe
import com.example.diagnostics.JarvisStepNotifier
import com.example.firebase.attemptAutoSignIn
import com.example.firebase.authStateFlow
import com.example.firebase.configureAppCheck
import com.example.firebase.getRememberedGoogleEmail
import com.example.firebase.getRememberedUserId
import com.example.firebase.signOut
import com.example.firebase.wasUserPreviouslySignedIn
import com.example.hardware.JarvisBackgroundService
import com.example.hardware.JarvisFloatingService
import com.example.hardware.JarvisSpeechManager
import com.example.hardware.PhoneControlManager
import com.example.model.JarvisMode
import com.example.ui.AuthScreen
import com.example.ui.JarvisHomeScreen
import com.example.ui.JarvisScreen
import com.example.ui.theme.JarvisTheme
import com.example.viewmodel.JarvisOfflineBrain
import com.example.viewmodel.JarvisViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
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

    private var pendingShareState by mutableStateOf<IncomingShareContent?>(null)
    private var pendingBubbleActionState by mutableStateOf<IncomingBubbleAction?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        JarvisStepNotifier.recordPass(
            "UI/Activity",
            "MainActivity.onCreate",
            "Full J.A.R.V.I.S. UI launched on Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        )

        runCatching {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            )
        }.onFailure {
            runCatching { WindowCompat.setDecorFitsSystemWindows(window, false) }
        }

        val firebaseAvailable = JarvisApplication.tryEnsureFirebase(this)
        if (firebaseAvailable) {
            runCatching {
                configureAppCheck(this, intent)
            }.onSuccess { configured ->
                if (configured) {
                    JarvisStepNotifier.recordPass("Firebase", "Firebase AppCheck Ready", "Configured cleanly in MainActivity")
                } else {
                    JarvisStepNotifier.recordWarn("Firebase", "Firebase AppCheck", "AppCheck deferred cleanly")
                }
            }.onFailure { err ->
                JarvisStepNotifier.recordWarn("Firebase", "Firebase AppCheck", err.localizedMessage ?: "AppCheck skipped safely")
            }
        }

        val initialCrash = JarvisApplication.consumeLastCrashReport(this)
        handleIncomingIntent(intent)

        setContent {
            JarvisTheme {
                JarvisAppRoot(
                    firebaseAvailable = firebaseAvailable,
                    initialCrashReport = initialCrash,
                    incomingShare = pendingShareState,
                    onConsumeShare = { pendingShareState = null },
                    incomingBubbleAction = pendingBubbleActionState,
                    onConsumeBubbleAction = { pendingBubbleActionState = null }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        JarvisBackgroundService.notifyAppForegroundState(this, isForeground = true)
    }

    override fun onPause() {
        super.onPause()
        JarvisBackgroundService.notifyAppForegroundState(this, isForeground = false)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            val mimeType = intent.type
            if (!sharedText.isNullOrBlank() || streamUri != null) {
                pendingShareState = IncomingShareContent(
                    text = sharedText,
                    streamUri = streamUri,
                    mimeType = mimeType
                )
            }
        }

        val bubblePrompt = intent.getStringExtra("extra_bubble_prompt")
            ?: intent.getStringExtra(JarvisFloatingService.EXTRA_STATUS_TEXT)
                ?.takeIf { intent.action == JarvisFloatingService.ACTION_SHOW_SIRI_WAKE }
        val triggerMic = intent.getBooleanExtra("extra_trigger_mic", false) ||
            intent.action == JarvisFloatingService.ACTION_SHOW_SIRI_WAKE
        if (!bubblePrompt.isNullOrBlank() || triggerMic) {
            pendingBubbleActionState = IncomingBubbleAction(
                prompt = bubblePrompt,
                triggerMic = triggerMic
            )
        }
    }
}

@Composable
private fun JarvisAppRoot(
    firebaseAvailable: Boolean,
    initialCrashReport: String?,
    incomingShare: IncomingShareContent?,
    onConsumeShare: () -> Unit,
    incomingBubbleAction: IncomingBubbleAction?,
    onConsumeBubbleAction: () -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext ?: context
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) {
            JarvisStepCompatibilityProbe.runFullDeviceAndFeatureScan(appContext, null)
        }
        JarvisStepNotifier.postSystemSummaryNotification(appContext)
    }

    val firebaseAuth = remember(firebaseAvailable) {
        if (firebaseAvailable && JarvisApplication.tryEnsureFirebase(appContext)) {
            runCatching { Firebase.auth }.getOrNull()
        } else {
            null
        }
    }
    val currentFirebaseUser by (firebaseAuth?.authStateFlow() ?: flowOf(null))
        .collectAsStateWithLifecycle(initialValue = firebaseAuth?.currentUser)

    val rememberedEmail = remember(appContext) { getRememberedGoogleEmail(appContext) }
    val rememberedUid = remember(appContext) { getRememberedUserId(appContext) }
    val previouslySignedIn = remember(appContext) { wasUserPreviouslySignedIn(appContext) }

    var lastCrashReport by remember { mutableStateOf(initialCrashReport) }
    var userExplicitOffline by remember { mutableStateOf(false) }
    var isSignedInSession by remember(currentFirebaseUser, previouslySignedIn) {
        mutableStateOf(currentFirebaseUser != null || previouslySignedIn)
    }

    LaunchedEffect(currentFirebaseUser) {
        if (currentFirebaseUser != null) {
            userExplicitOffline = false
            isSignedInSession = true
        }
    }

    val isOfflineMode = userExplicitOffline || !firebaseAvailable || firebaseAuth == null || currentFirebaseUser == null

    val credentialManager = remember(appContext) {
        runCatching { CredentialManager.create(appContext) }.getOrNull()
    }

    // Actively restore Firebase Google session if Firebase is available and user previously signed in
    LaunchedEffect(firebaseAuth, currentFirebaseUser, userExplicitOffline, credentialManager) {
        if (firebaseAuth != null && currentFirebaseUser == null && previouslySignedIn && !userExplicitOffline && credentialManager != null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    userExplicitOffline = false
                    isSignedInSession = true
                },
                onUnauthenticated = {
                    // Keep app accessible locally without trapping signed-out users
                },
                scope = scope
            )
        }
    }

    val showMainSession = userExplicitOffline ||
        !firebaseAvailable ||
        firebaseAuth == null ||
        isSignedInSession ||
        currentFirebaseUser != null
    val liveUserEmail = currentFirebaseUser?.email
    val effectiveEmail = liveUserEmail ?: rememberedEmail
    val effectiveUserId = currentFirebaseUser?.uid ?: rememberedUid ?: "offline_boss"

    if (showMainSession) {
        if (userExplicitOffline && firebaseAvailable && firebaseAuth != null) {
            BackHandler {
                userExplicitOffline = false
            }
        }
        JarvisSessionHost(
            isOfflineMode = isOfflineMode,
            userId = effectiveUserId,
            userDisplayName = currentFirebaseUser?.displayName ?: effectiveEmail?.substringBefore("@") ?: "Elijah Limson (Boss)",
            userEmail = liveUserEmail,
            lastCrashReport = lastCrashReport,
            incomingShare = incomingShare,
            onConsumeShare = onConsumeShare,
            incomingBubbleAction = incomingBubbleAction,
            onConsumeBubbleAction = onConsumeBubbleAction,
            onAuthStateChanged = {
                userExplicitOffline = false
                isSignedInSession = true
            },
            onSignOut = {
                userExplicitOffline = false
                isSignedInSession = false
                if (credentialManager != null) {
                    signOut(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = {}
                    )
                } else {
                    runCatching { firebaseAuth?.signOut() }
                }
            }
        )
    } else {
        AuthScreen(
            onAuthSuccess = {
                userExplicitOffline = false
                isSignedInSession = true
            },
            lastCrashReport = lastCrashReport,
            onDismissCrashReport = { lastCrashReport = null },
            onContinueOffline = {
                userExplicitOffline = true
            }
        )
    }
}

@Composable
private fun JarvisSessionHost(
    isOfflineMode: Boolean,
    userId: String,
    userDisplayName: String?,
    userEmail: String?,
    lastCrashReport: String?,
    incomingShare: IncomingShareContent?,
    onConsumeShare: () -> Unit,
    incomingBubbleAction: IncomingBubbleAction?,
    onConsumeBubbleAction: () -> Unit,
    onAuthStateChanged: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext ?: context

    val viewModelResult = remember(userId, isOfflineMode) {
        runCatching {
            val db = if (!isOfflineMode && JarvisApplication.tryEnsureFirebase(appContext)) {
                runCatching {
                    val dbId = appContext.getString(R.string.firestore_database_id)
                    FirebaseFirestore.getInstance(dbId)
                }.onFailure { err ->
                    JarvisStepNotifier.recordWarn("Firebase", "Firestore Fallback", err.localizedMessage ?: "Using local mode")
                }.getOrNull()
            } else {
                null
            }
            val effectiveOffline = isOfflineMode || db == null
            val supabaseRepo = SupabaseRepository(appContext)
            val supabaseAi = SupabaseAiClient(appContext, supabaseRepo)
            val factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return JarvisViewModel(
                        repository = JarvisFirestoreRepository(db),
                        aiRepository = JarvisAiRepository(supabaseAi),
                        phoneControlManager = PhoneControlManager(appContext),
                        speechManager = JarvisSpeechManager(appContext),
                        currentUserId = if (effectiveOffline) "offline_boss" else userId,
                        userDisplayName = userDisplayName,
                        appContext = appContext,
                        userEmail = userEmail,
                        supabaseRepository = supabaseRepo,
                        isFirebaseOfflineMode = effectiveOffline
                    ) as T
                }
            }
            factory
        }.onFailure { err ->
            JarvisStepNotifier.recordCrash("ViewModel", "JarvisViewModel.Factory", err)
        }
    }

    val factory = viewModelResult.getOrNull()
    val storeOwner = LocalViewModelStoreOwner.current
    val ownerKey = "${userId}_${if (isOfflineMode) "off" else "on"}"
    val vmInstance = remember(factory, storeOwner, ownerKey) {
        if (factory != null && storeOwner != null) {
            runCatching {
                ViewModelProvider(storeOwner, factory)[ownerKey, JarvisViewModel::class.java]
            }.onFailure { err ->
                JarvisStepNotifier.recordCrash("ViewModel", "JarvisViewModel.init", err)
            }.getOrNull()
        } else {
            null
        }
    }

    if (vmInstance == null) {
        SafeFallbackHomeHost(appContext = appContext)
        return
    }

    LaunchedEffect(lastCrashReport, vmInstance) {
        if (!lastCrashReport.isNullOrBlank()) {
            vmInstance.reportStartupCrashBanner("Recovered safely from last error: $lastCrashReport")
        }
    }

    LaunchedEffect(incomingShare, vmInstance) {
        if (incomingShare != null) {
            vmInstance.handleIncomingShare(incomingShare)
            onConsumeShare()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            vmInstance.startVoiceListening(hasPermission = true, onNeedPermission = {})
        }
    }

    LaunchedEffect(incomingBubbleAction, vmInstance) {
        if (incomingBubbleAction != null) {
            if (!incomingBubbleAction.prompt.isNullOrBlank()) {
                vmInstance.sendUserMessage(incomingBubbleAction.prompt)
            } else if (incomingBubbleAction.triggerMic) {
                val hasMic = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasMic) {
                    vmInstance.startVoiceListening(hasPermission = true, onNeedPermission = {})
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            onConsumeBubbleAction()
        }
    }

    JarvisScreen(
        viewModel = vmInstance,
        onSignOut = onSignOut,
        onAuthSuccess = onAuthStateChanged
    )
}

@Composable
private fun SafeFallbackHomeHost(appContext: android.content.Context) {
    val speechManager = remember(appContext) {
        runCatching { JarvisSpeechManager(appContext) }.getOrNull()
    }
    DisposableEffect(speechManager) {
        onDispose { runCatching { speechManager?.release() } }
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
    var scanNonce by remember { mutableIntStateOf(0) }
    var isScanning by remember { mutableStateOf(false) }

    LaunchedEffect(scanNonce) {
        isScanning = true
        withContext(Dispatchers.Default) {
            JarvisStepCompatibilityProbe.runFullDeviceAndFeatureScan(appContext, speechManager)
        }
        isScanning = false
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
            } else {
                speechManager?.startListening(
                    onResult = { spoken ->
                        val reply = JarvisOfflineBrain.buildReply(spoken, mode = JarvisMode.NORMAL)
                        lastVoiceMessage = "You: $spoken\nJARVIS: $reply"
                        speechManager.speak(reply)
                    },
                    onError = { msg -> lastVoiceMessage = msg }
                )
            }
        },
        onRescanClick = { scanNonce++ }
    )
}
