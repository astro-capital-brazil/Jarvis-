package com.example

import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.JarvisAiRepository
import com.example.data.JarvisFirestoreRepository
import com.example.firebase.authStateFlow
import com.example.firebase.configureAppCheck
import com.example.firebase.signOut
import com.example.hardware.JarvisSpeechManager
import com.example.hardware.JarvisUnlockReceiver
import com.example.hardware.PhoneControlManager
import com.example.ui.AuthScreen
import com.example.ui.JarvisScreen
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.JarvisTheme
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.JarvisViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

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

    private val incomingShareFlow = MutableStateFlow<IncomingShareContent?>(null)
    private val incomingBubbleActionFlow = MutableStateFlow<IncomingBubbleAction?>(null)
    private var unlockReceiver: JarvisUnlockReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        runCatching {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        }
        runCatching { configureAppCheck(this, intent) }
        runCatching { parseShareIntent(intent) }
        runCatching { parseBubbleIntent(intent) }

        val lastCrashReport = JarvisApplication.consumeLastCrashReport(this)

        runCatching {
            val receiver = JarvisUnlockReceiver()
            val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(receiver, filter)
            }
            unlockReceiver = receiver
        }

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
                AppNavigation(
                    incomingShareFlow = incomingShareFlow,
                    onConsumeShare = { incomingShareFlow.value = null },
                    incomingBubbleActionFlow = incomingBubbleActionFlow,
                    onConsumeBubbleAction = { incomingBubbleActionFlow.value = null },
                    initialCrashReport = lastCrashReport
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        runCatching { parseShareIntent(intent) }
        runCatching { parseBubbleIntent(intent) }
    }

    override fun onDestroy() {
        super.onDestroy()
        unlockReceiver?.let { runCatching { unregisterReceiver(it) } }
    }

    private fun parseBubbleIntent(intent: Intent?) {
        if (intent == null) return
        val prompt = intent.getStringExtra("jarvis_bubble_prompt")
        val triggerMic = intent.getBooleanExtra("jarvis_trigger_mic", false)
        if (!prompt.isNullOrBlank() || triggerMic) {
            incomingBubbleActionFlow.value = IncomingBubbleAction(prompt = prompt, triggerMic = triggerMic)
            intent.removeExtra("jarvis_bubble_prompt")
            intent.removeExtra("jarvis_trigger_mic")
        }
    }

    private fun parseShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val mime = intent.type
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        if (!text.isNullOrBlank() || uri != null) {
            incomingShareFlow.value = IncomingShareContent(
                text = text,
                streamUri = uri,
                mimeType = mime
            )
        }
    }
}

@Composable
fun AppNavigation(
    incomingShareFlow: MutableStateFlow<IncomingShareContent?>,
    onConsumeShare: () -> Unit,
    incomingBubbleActionFlow: MutableStateFlow<IncomingBubbleAction?>,
    onConsumeBubbleAction: () -> Unit,
    initialCrashReport: String? = null
) {
    val context = LocalContext.current
    var initRetryNonce by remember { mutableIntStateOf(0) }
    var lastCrashBanner by remember { mutableStateOf(initialCrashReport) }

    val authResult: Result<FirebaseAuth> = remember(initRetryNonce) {
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            Firebase.auth
        }
    }

    val auth = authResult.getOrNull()
    if (auth == null) {
        StartupRecoveryScreen(
            errorMessage = authResult.exceptionOrNull()?.localizedMessage
                ?: "JARVIS core services could not initialize cleanly on this device.",
            crashReport = lastCrashBanner,
            onRetry = { initRetryNonce++ }
        )
        return
    }

    val currentUser by remember(auth) {
        auth.authStateFlow()
    }.collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser

    if (user == null) {
        AuthScreen(
            onAuthSuccess = { },
            lastCrashReport = lastCrashBanner,
            onDismissCrashReport = { lastCrashBanner = null }
        )
    } else {
        val uid = user.uid
        val scope = rememberCoroutineScope()
        val credentialManager = remember(context) {
            runCatching { CredentialManager.create(context) }.getOrNull()
        }
        val firestoreResult = remember(context, initRetryNonce) {
            runCatching {
                val databaseId = context.getString(R.string.firestore_database_id)
                FirebaseFirestore.getInstance(databaseId)
            }
        }
        val db = firestoreResult.getOrNull()
        if (db == null) {
            StartupRecoveryScreen(
                errorMessage = firestoreResult.exceptionOrNull()?.localizedMessage
                    ?: "Cloud database initialization failed.",
                crashReport = lastCrashBanner,
                onRetry = { initRetryNonce++ }
            )
            return
        }

        key(uid) {
            val viewModel: JarvisViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        JarvisViewModel(
                            repository = JarvisFirestoreRepository(db),
                            aiRepository = JarvisAiRepository(),
                            phoneControlManager = PhoneControlManager(app),
                            speechManager = JarvisSpeechManager(app),
                            currentUserId = uid,
                            userDisplayName = user.displayName,
                            appContext = app,
                            userEmail = user.email
                        )
                    }
                }
            )

            LaunchedEffect(lastCrashBanner) {
                val crash = lastCrashBanner
                if (!crash.isNullOrBlank()) {
                    viewModel.reportStartupCrashBanner("Recovered from previous crash: $crash")
                    lastCrashBanner = null
                }
            }

            val pendingShare by incomingShareFlow.collectAsStateWithLifecycle()
            LaunchedEffect(pendingShare) {
                val payload = pendingShare ?: return@LaunchedEffect
                viewModel.handleIncomingShare(payload)
                onConsumeShare()
            }

            val pendingBubble by incomingBubbleActionFlow.collectAsStateWithLifecycle()
            LaunchedEffect(pendingBubble) {
                val action = pendingBubble ?: return@LaunchedEffect
                if (!action.prompt.isNullOrBlank()) {
                    viewModel.sendUserMessage(action.prompt)
                }
                if (action.triggerMic) {
                    viewModel.startVoiceListening(
                        hasPermission = viewModel.permissionManager.isMicGranted(),
                        onNeedPermission = {}
                    )
                }
                onConsumeBubbleAction()
            }

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner, viewModel) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        viewModel.checkUnlockMorningGreeting()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            JarvisScreen(
                viewModel = viewModel,
                onSignOut = {
                    if (credentialManager != null) {
                        signOut(context = context, credentialManager = credentialManager, scope = scope)
                    } else {
                        runCatching { auth.signOut() }
                    }
                }
            )
        }
    }
}

@Composable
private fun StartupRecoveryScreen(
    errorMessage: String,
    crashReport: String?,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = HudSurface),
            border = BorderStroke(1.dp, HudSurfaceBorder)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "J.A.R.V.I.S. DIAGNOSTIC RECOVERY",
                    style = MaterialTheme.typography.titleMedium,
                    color = StarkGold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AlertCrimson,
                    textAlign = TextAlign.Center
                )
                if (!crashReport.isNullOrBlank()) {
                    Text(
                        text = "Last trace: $crashReport",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan, contentColor = ObsidianBlack),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Retry Initialization", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
