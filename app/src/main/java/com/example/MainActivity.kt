package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.VoxAiService
import com.example.core.VaultCryptoManager
import com.example.core.configureAppCheck
import com.example.core.signOutUser
import com.example.data.VoxRepository
import com.example.model.VoxScreen
import com.example.ui.auth.AuthScreen
import com.example.ui.components.PastelStatusBanner
import com.example.ui.screens.GalleryModeScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NotesModeScreen
import com.example.ui.screens.PhotosLockedScreen
import com.example.ui.theme.SkyCanvasMid
import com.example.ui.theme.VoxVaultTheme
import com.example.viewmodel.VoxVaultViewModel
import com.example.voice.VoiceEngine
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // CRITICAL: Configure App Check with launch intent before Compose UI or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            VoxVaultTheme {
                Surface(color = SkyCanvasMid, modifier = Modifier.fillMaxSize()) {
                    VoxVaultRoot()
                }
            }
        }
    }
}

@Composable
private fun VoxVaultRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedVoxVaultApp(
                currentUserId = user.uid,
                displayName = user.displayName ?: "Friend",
                email = user.email.orEmpty()
            )
        }
    }
}

@Composable
private fun AuthenticatedVoxVaultApp(
    currentUserId: String,
    displayName: String,
    email: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val voiceEngine = remember(context) { VoiceEngine(context) }

    DisposableEffect(voiceEngine) {
        onDispose { voiceEngine.release() }
    }

    val viewModel: VoxVaultViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                VoxVaultViewModel(
                    repository = VoxRepository(db),
                    aiService = VoxAiService(),
                    cryptoManager = VaultCryptoManager(app),
                    currentUserId = currentUserId,
                    userDisplayName = displayName,
                    userEmail = email
                )
            }
        }
    )

    LaunchedEffect(viewModel, voiceEngine) {
        viewModel.attachTtsCallback { text, lang -> voiceEngine.speak(text, lang) }
    }

    // Lifecycle auto-lock observer for private Photos folder
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                Lifecycle.Event.ON_RESUME -> viewModel.onAppResumed()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val activeScreen by viewModel.activeScreen.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()

    LaunchedEffect(statusBanner) {
        if (statusBanner != null) {
            delay(3200L)
            viewModel.clearBanners()
        }
    }

    val handleSignOut = {
        voiceEngine.stopListening()
        voiceEngine.stopSpeaking()
        signOutUser(credentialManager, scope)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Crossfade(targetState = activeScreen, label = "vox_screen_switch") { screen ->
            when (screen) {
                VoxScreen.HOME -> HomeScreen(
                    viewModel = viewModel,
                    voiceEngine = voiceEngine,
                    onSignOut = handleSignOut
                )
                VoxScreen.NOTES -> NotesModeScreen(
                    viewModel = viewModel,
                    voiceEngine = voiceEngine
                )
                VoxScreen.PHOTOS_LOCKED -> PhotosLockedScreen(
                    viewModel = viewModel
                )
                VoxScreen.PHOTOS -> GalleryModeScreen(
                    viewModel = viewModel
                )
            }
        }

        PastelStatusBanner(
            statusMessage = statusBanner,
            errorMessage = errorBanner,
            onDismiss = { viewModel.clearBanners() },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        )
    }
}
