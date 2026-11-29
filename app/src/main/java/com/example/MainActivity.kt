package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOutDualBridge
import com.example.data.DualBridgeRepository
import com.example.data.cloud.DualBridgeCloudRepository
import com.example.data.local.DualBridgeDatabase
import com.example.ui.setup.FirstTimeSetupScreen
import com.example.ui.theme.DualBridgeTheme
import com.example.ui.theme.ObsidianBackground
import com.example.ui.workspace.DualBridgeWorkspaceScreen
import com.example.workspace.DualBridgeViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.emptyFlow

class MainActivity : ComponentActivity() {

    private var activeViewModel: DualBridgeViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            DualBridgeTheme(darkTheme = true) {
                DualBridgeAppRoot(
                    onRegisterViewModel = { vm -> activeViewModel = vm },
                    onKeepScreenAwakeChanged = { keepAwake ->
                        if (keepAwake) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    }
                )
            }
        }
    }

    override fun onPause() {
        super.onPause()
        activeViewModel?.onAppPause()
    }

    override fun onResume() {
        super.onResume()
        activeViewModel?.onAppResume()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        activeViewModel?.onAppTrimMemory(level)
    }
}

@Composable
private fun DualBridgeAppRoot(
    onRegisterViewModel: (DualBridgeViewModel?) -> Unit,
    onKeepScreenAwakeChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth: FirebaseAuth? = remember(context) {
        runCatching {
            val appCtx = context.applicationContext
            if (FirebaseApp.getApps(appCtx).isEmpty()) {
                FirebaseApp.initializeApp(appCtx)
            }
            Firebase.auth
        }.getOrNull()
    }
    val currentUser by remember(auth) {
        auth?.authStateFlow() ?: emptyFlow()
    }.collectAsStateWithLifecycle(initialValue = auth?.currentUser)
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }

    var isSigningIn by remember { mutableStateOf(false) }
    var authErrorMessage by remember { mutableStateOf<String?>(null) }

    // Single persistent workspace ViewModel so optional Cloud Sync sign-in never reloads open browsers
    val viewModel: DualBridgeViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val cloudRepo = runCatching {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    DualBridgeCloudRepository(
                        dbProvider = {
                            if (FirebaseApp.getApps(app).isEmpty()) {
                                FirebaseApp.initializeApp(app)
                            }
                            FirebaseFirestore.getInstance(databaseId)
                        },
                        authProvider = {
                            if (FirebaseApp.getApps(app).isEmpty()) {
                                FirebaseApp.initializeApp(app)
                            }
                            Firebase.auth
                        }
                    )
                }.getOrNull()
                val localDao = DualBridgeDatabase.getInstance(app).dualBridgeDao()
                val repo = DualBridgeRepository(
                    dao = localDao,
                    cloud = cloudRepo
                )
                DualBridgeViewModel(
                    app = app,
                    repository = repo
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    DisposableEffect(viewModel) {
        onRegisterViewModel(viewModel)
        onDispose { onRegisterViewModel(null) }
    }

    LaunchedEffect(uiState.keepScreenAwake) {
        onKeepScreenAwakeChanged(uiState.keepScreenAwake)
    }

    // Attach or detach Firestore cloud sync strictly based on authenticated UID (never queries when null)
    LaunchedEffect(currentUser?.uid) {
        viewModel.onAuthUserChanged(currentUser?.uid)
    }

    when {
        !uiState.prefsRestored -> {
            // Brief Obsidian surface while DataStore resolves first-launch state (prevents screen flicker)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBackground)
            )
        }

        !uiState.hasCompletedPhoneSetup -> {
            FirstTimeSetupScreen(
                isFirstLaunch = true,
                environment = uiState.environment,
                keepScreenAwake = uiState.keepScreenAwake,
                splitLayoutMode = uiState.splitLayoutMode,
                onKeepScreenAwakeChange = viewModel::setKeepScreenAwake,
                onSplitLayoutModeChange = { viewModel.setSplitLayoutMode(it, showFeedback = false) },
                onCompleteSetup = viewModel::completePhoneSetup,
                onSkipOrDismiss = viewModel::dismissPhoneSetupOverlay
            )
        }

        else -> {
            Box(modifier = Modifier.fillMaxSize()) {
                DualBridgeWorkspaceScreen(
                    viewModel = viewModel,
                    isSignedIn = currentUser != null,
                    userEmail = currentUser?.email,
                    isSigningIn = isSigningIn,
                    authErrorMessage = authErrorMessage,
                    onClearAuthError = { authErrorMessage = null },
                    onKeepScreenAwakeChanged = onKeepScreenAwakeChanged,
                    onSignInWithGoogleClick = {
                        if (isSigningIn) return@DualBridgeWorkspaceScreen
                        val cm = credentialManager
                        if (auth == null || cm == null) {
                            authErrorMessage = "Cloud Sync is unavailable on this device. DualBridge continues working locally."
                            return@DualBridgeWorkspaceScreen
                        }
                        authErrorMessage = null
                        isSigningIn = true
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = cm,
                            onAuthSuccess = {
                                isSigningIn = false
                                authErrorMessage = null
                            },
                            onAuthError = { msg ->
                                isSigningIn = false
                                authErrorMessage = msg
                            },
                            scope = scope,
                            onAuthCancelled = {
                                isSigningIn = false
                            }
                        )
                    },
                    onSignOutClick = {
                        // Detach Firestore listeners BEFORE Firebase signOut() to avoid PERMISSION_DENIED races
                        viewModel.detachCloudSync()
                        credentialManager?.let { cm ->
                            signOutDualBridge(credentialManager = cm, scope = scope)
                        } ?: runCatching { auth?.signOut() }
                    }
                )

                // Reopening Phone Setup later overlays without detaching active WebViews
                AnimatedVisibility(
                    visible = uiState.showPhoneSetupOverlay,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(150))
                ) {
                    FirstTimeSetupScreen(
                        isFirstLaunch = false,
                        environment = uiState.environment,
                        keepScreenAwake = uiState.keepScreenAwake,
                        splitLayoutMode = uiState.splitLayoutMode,
                        onKeepScreenAwakeChange = viewModel::setKeepScreenAwake,
                        onSplitLayoutModeChange = { viewModel.setSplitLayoutMode(it, showFeedback = false) },
                        onCompleteSetup = viewModel::completePhoneSetup,
                        onSkipOrDismiss = viewModel::dismissPhoneSetupOverlay
                    )
                }
            }
        }
    }
}
