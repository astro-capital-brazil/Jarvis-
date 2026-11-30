package com.example

import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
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
import com.example.ui.theme.JarvisTheme
import com.example.viewmodel.JarvisViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow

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

        configureAppCheck(this, intent)
        parseShareIntent(intent)
        parseBubbleIntent(intent)

        val receiver = JarvisUnlockReceiver()
        unlockReceiver = receiver
        val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }

        enableEdgeToEdge()
        setContent {
            JarvisTheme {
                AppNavigation(
                    incomingShareFlow = incomingShareFlow,
                    onConsumeShare = { incomingShareFlow.value = null },
                    incomingBubbleActionFlow = incomingBubbleActionFlow,
                    onConsumeBubbleAction = { incomingBubbleActionFlow.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseShareIntent(intent)
        parseBubbleIntent(intent)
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
    onConsumeBubbleAction: () -> Unit
) {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { })
    } else {
        val uid = user.uid
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val credentialManager = remember(context) { CredentialManager.create(context) }

        key(uid) {
            val viewModel: JarvisViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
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
                    signOut(context = context, credentialManager = credentialManager, scope = scope)
                }
            )
        }
    }
}
