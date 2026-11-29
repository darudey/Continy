package com.example.ui.workspace

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.PresetCategory
import com.example.engine.TaskerMode
import com.example.isolation.PendingSafDownload
import com.example.isolation.ProfileId
import com.example.isolation.WebDownloadKind
import com.example.isolation.WebDownloadPolicy
import com.example.isolation.WebDownloadSaver
import com.example.isolation.WebFileChooserKind
import com.example.setup.PhoneSetupChecker
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricCobalt
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.OnAmberSignal
import com.example.ui.theme.OutlineDark
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerHigh
import com.example.ui.theme.SurfaceContainerLow
import com.example.ui.theme.SurfaceContainerLowest
import com.example.ui.theme.TealCyan
import com.example.workspace.DualBridgeViewModel
import com.example.workspace.SplitLayoutMode
import com.example.workspace.SplitLayoutPolicy
import com.example.workspace.WorkspaceDockTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DualBridgeWorkspaceScreen(
    viewModel: DualBridgeViewModel,
    isSignedIn: Boolean,
    userEmail: String?,
    isSigningIn: Boolean,
    authErrorMessage: String?,
    onClearAuthError: () -> Unit,
    onKeepScreenAwakeChanged: (Boolean) -> Unit,
    onSignInWithGoogleClick: () -> Unit,
    onSignOutClick: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val generations by viewModel.recreationGenerations.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showAccountMenu by remember { mutableStateOf(false) }
    var showCloudSyncDialog by remember { mutableStateOf(false) }
    var phoneReadiness by remember(state.environment) {
        mutableStateOf(
            PhoneSetupChecker.inspect(
                context = context,
                webViewMultiProfileReady = state.environment?.multiProfileAvailable == true,
                webViewVersion = state.environment?.webViewVersion.orEmpty()
            )
        )
    }

    DisposableEffect(lifecycleOwner, state.environment) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                phoneReadiness = PhoneSetupChecker.inspect(
                    context = context,
                    webViewMultiProfileReady = state.environment?.multiProfileAvailable == true,
                    webViewVersion = state.environment?.webViewVersion.orEmpty()
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isSignedIn) {
        if (isSignedIn) {
            showCloudSyncDialog = false
        }
    }

    // Zero-permission Android Photo Picker & SAF document upload launchers for WebView <input type="file">
    val photoSingleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        viewModel.webViewController.submitFileChooserResult(uri?.let { arrayOf(it) })
    }
    val photoMultipleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        viewModel.webViewController.submitFileChooserResult(
            uris.takeIf { it.isNotEmpty() }?.toTypedArray()
        )
    }
    val docSingleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        viewModel.webViewController.submitFileChooserResult(uri?.let { arrayOf(it) })
    }
    val docMultipleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.webViewController.submitFileChooserResult(
            uris.takeIf { it.isNotEmpty() }?.toTypedArray()
        )
    }

    val downloadScope = rememberCoroutineScope()
    var pendingSafDownload by remember { mutableStateOf<PendingSafDownload?>(null) }

    // Zero-permission SAF CreateDocument launcher (used on Android 7–9 or as fallback)
    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { targetUri ->
        val pending = pendingSafDownload
        pendingSafDownload = null
        if (targetUri == null || pending == null) return@rememberLauncherForActivityResult
        downloadScope.launch {
            val result = if (pending.inlineBytes != null) {
                WebDownloadSaver.writeBytesToSafUri(
                    context = context,
                    targetUri = targetUri,
                    fileName = pending.fileName,
                    bytes = pending.inlineBytes
                )
            } else {
                WebDownloadSaver.downloadHttpsToSafUri(
                    context = context,
                    targetUri = targetUri,
                    pending = pending
                )
            }
            viewModel.notifyUserMessage(
                result.fold(
                    onSuccess = { it },
                    onFailure = { "Download failed: ${it.message ?: "Unable to save file"}" }
                )
            )
        }
    }

    fun launchSafSave(pending: PendingSafDownload) {
        pendingSafDownload = pending
        runCatching {
            createDocumentLauncher.launch(pending.fileName)
        }.onFailure {
            pendingSafDownload = null
            viewModel.notifyUserMessage("No file saver available on this device")
        }
    }

    fun saveInlineBytes(fileName: String, mimeType: String, bytes: ByteArray) {
        val ext = WebDownloadPolicy.extensionForMimeType(mimeType)
        val refinedName = if (fileName.endsWith(".bin") && ext.isNotBlank()) {
            fileName.removeSuffix(".bin") + ".$ext"
        } else {
            fileName
        }
        downloadScope.launch {
            if (WebDownloadSaver.canSaveDirectlyToDownloads()) {
                val directResult = WebDownloadSaver.saveBytesToDownloadsDirect(
                    context = context,
                    fileName = refinedName,
                    mimeType = mimeType,
                    bytes = bytes
                )
                directResult.onSuccess { msg ->
                    viewModel.notifyUserMessage(msg)
                    return@launch
                }
            }
            launchSafSave(
                PendingSafDownload(
                    fileName = refinedName,
                    mimeType = mimeType,
                    inlineBytes = bytes
                )
            )
        }
    }

    DisposableEffect(viewModel.webViewController) {
        viewModel.webViewController.setFileChooserHandler { request ->
            val mimeArray = request.mimeTypes.ifEmpty { listOf("*/*") }.toTypedArray()
            val launchedPhotoPicker = when (request.kind) {
                WebFileChooserKind.PHOTO_PICKER_IMAGES -> runCatching {
                    val mediaReq = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    if (request.allowMultiple) photoMultipleLauncher.launch(mediaReq)
                    else photoSingleLauncher.launch(mediaReq)
                }.isSuccess

                WebFileChooserKind.PHOTO_PICKER_VISUAL_MEDIA -> runCatching {
                    val mediaReq = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                    if (request.allowMultiple) photoMultipleLauncher.launch(mediaReq)
                    else photoSingleLauncher.launch(mediaReq)
                }.isSuccess

                WebFileChooserKind.DOCUMENT_PICKER -> false
            }

            if (!launchedPhotoPicker) {
                runCatching {
                    if (request.allowMultiple) docMultipleLauncher.launch(mimeArray)
                    else docSingleLauncher.launch(mimeArray)
                }.onFailure {
                    viewModel.webViewController.submitFileChooserResult(null)
                    viewModel.notifyUserMessage("No file picker available on this device")
                }
            }
        }

        viewModel.webViewController.setDownloadHandler { request ->
            when (request.kind) {
                WebDownloadKind.UNSUPPORTED -> {
                    viewModel.notifyUserMessage("Blocked unsupported download link")
                }

                WebDownloadKind.HTTPS -> {
                    val cookie = viewModel.webViewController.getProfileCookieForHttpsUrl(
                        id = request.profileId,
                        url = request.url
                    )
                    if (WebDownloadSaver.canSaveDirectlyToDownloads()) {
                        val direct = WebDownloadSaver.enqueueHttpsDownloadDirect(
                            context = context,
                            request = request,
                            cookieHeader = cookie
                        )
                        direct.onSuccess { msg ->
                            viewModel.notifyUserMessage(msg)
                            return@setDownloadHandler
                        }
                    }
                    launchSafSave(
                        PendingSafDownload(
                            fileName = request.fileName,
                            mimeType = request.mimeType,
                            httpsUrl = request.url,
                            cookieHeader = cookie,
                            userAgent = request.userAgent
                        )
                    )
                }

                WebDownloadKind.DATA -> {
                    downloadScope.launch {
                        val parsed = withContext(Dispatchers.Default) {
                            WebDownloadPolicy.parseDataUrl(request.url)
                        }
                        if (parsed == null) {
                            viewModel.notifyUserMessage("Could not decode downloaded file")
                        } else {
                            val mime = if (request.mimeType == "application/octet-stream") {
                                parsed.mimeType
                            } else {
                                request.mimeType
                            }
                            saveInlineBytes(request.fileName, mime, parsed.bytes)
                        }
                    }
                }

                WebDownloadKind.BLOB -> {
                    viewModel.notifyUserMessage("Preparing ${request.fileName}...")
                    viewModel.webViewController.fetchBlobInWebView(
                        id = request.profileId,
                        blobUrl = request.url
                    ) { result ->
                        result.onSuccess { parsed ->
                            val mime = if (request.mimeType == "application/octet-stream") {
                                parsed.mimeType
                            } else {
                                request.mimeType
                            }
                            saveInlineBytes(request.fileName, mime, parsed.bytes)
                        }.onFailure { err ->
                            viewModel.notifyUserMessage(
                                "Download failed: ${err.message ?: "Unable to read file"}"
                            )
                        }
                    }
                }
            }
        }

        onDispose {
            viewModel.webViewController.setFileChooserHandler(null)
            viewModel.webViewController.setDownloadHandler(null)
        }
    }

    // Auto-collapse the bottom dock when the keyboard opens (or is already open) for a WebView chat box.
    // Clear Compose dock focus immediately whenever either native WebView is touched or receives Android View focus.
    val focusManager = LocalFocusManager.current
    var dockHasInputFocus by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val latestImeVisible by rememberUpdatedState(isImeVisible)
    val latestDockExpanded by rememberUpdatedState(state.isDockExpanded)

    DisposableEffect(viewModel.webViewController, focusManager) {
        viewModel.webViewController.setOnWebViewFocusedHandler {
            if (dockHasInputFocus) {
                dockHasInputFocus = false
                runCatching { focusManager.clearFocus(force = true) }
            }
            if (latestImeVisible && latestDockExpanded) {
                viewModel.setDockExpanded(false)
            }
        }
        onDispose {
            viewModel.webViewController.setOnWebViewFocusedHandler(null)
        }
    }
    var wasImeVisible by remember { mutableStateOf(false) }
    LaunchedEffect(isImeVisible) {
        val webViewHoldsFocus = viewModel.webViewController.hasWebViewFocus()
        if (webViewHoldsFocus && dockHasInputFocus) {
            dockHasInputFocus = false
            runCatching { focusManager.clearFocus(force = true) }
        }
        if (isImeVisible && !wasImeVisible && (!dockHasInputFocus || webViewHoldsFocus) && state.isDockExpanded) {
            viewModel.setDockExpanded(false)
        }
        wasImeVisible = isImeVisible
    }

    // Accidental Back-exit guard: collapse dock first, confirm if Tasker/Relay is running, or double-tap to exit
    var showActiveTaskExitDialog by remember { mutableStateOf(false) }
    var lastBackPressMs by remember { mutableStateOf(0L) }
    val hostActivity = remember(context) { context.findHostActivity() }

    BackHandler(enabled = state.expandedBrowser == null && !state.showPhoneSetupOverlay) {
        when {
            state.isDockExpanded -> {
                viewModel.setDockExpanded(false)
            }
            state.tasker.isRunning -> {
                showActiveTaskExitDialog = true
            }
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressMs <= 2000L) {
                    hostActivity?.finish()
                } else {
                    lastBackPressMs = now
                    viewModel.notifyUserMessage("Press Back again to exit DualBridge")
                }
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Proceed with Tasker whether notification permission is granted or denied
        viewModel.startTasker()
    }

    val startTaskerWithPermissionCheck = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startTasker()
        }
    }

    LaunchedEffect(state.keepScreenAwake) {
        onKeepScreenAwakeChanged(state.keepScreenAwake)
    }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    val isStackedLayout = SplitLayoutPolicy.resolveStacked(state.splitLayoutMode)

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = ObsidianBackground,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            WorkspaceTopBar(
                isOnline = state.isOnline,
                isSignedIn = isSignedIn,
                cloudSyncStatus = state.cloudSyncStatus,
                isStackedLayout = isStackedLayout,
                keepScreenAwake = state.keepScreenAwake,
                phoneSetupNeedsAttention = phoneReadiness.hasPendingRecommendations,
                taskerRunning = state.tasker.isRunning,
                taskerBadgeText = if (state.tasker.mode == TaskerMode.AUTO_RELAY) {
                    "RELAY ${state.tasker.batchesSent}/${state.tasker.maxBatches}"
                } else {
                    "AUTO ${state.tasker.batchesSent}/${state.tasker.maxBatches}"
                },
                taskerIsRelay = state.tasker.mode == TaskerMode.AUTO_RELAY,
                userEmail = userEmail,
                showAccountMenu = showAccountMenu,
                onToggleSplitOrientation = viewModel::toggleSplitOrientation,
                    onToggleKeepAwake = viewModel::toggleKeepScreenAwake,
                    onOpenDiagnostics = {
                        phoneReadiness = PhoneSetupChecker.inspect(
                            context = context,
                            webViewMultiProfileReady = state.environment?.multiProfileAvailable == true,
                            webViewVersion = state.environment?.webViewVersion.orEmpty()
                        )
                        viewModel.probeBothBrowsers()
                        viewModel.setDiagnosticsSheetVisible(true)
                    },
                    onOpenCloudSyncDialog = {
                        onClearAuthError()
                        showCloudSyncDialog = true
                    },
                    onToggleAccountMenu = { showAccountMenu = !showAccountMenu },
                    onDismissAccountMenu = { showAccountMenu = false },
                    onSignOut = {
                        showAccountMenu = false
                        onSignOutClick()
                    }
                )
            }
        ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Recovery banner when reopening after an interrupted multi-batch task
            AnimatedVisibility(
                visible = state.recoverableCheckpoint != null,
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                state.recoverableCheckpoint?.let { checkpoint ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AmberContainer,
                        border = BorderStroke(1.dp, AmberSignal.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("task_recovery_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Restore,
                                contentDescription = null,
                                tint = AmberSignal,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Interrupted Task Found (${checkpoint.batchesSent}/${checkpoint.maxBatches})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = AmberSignal
                                )
                                Text(
                                    text = checkpoint.stopReason.ifBlank { "Tap Resume to continue safely." },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = { viewModel.resumeFromCheckpoint(checkpoint) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AmberSignal,
                                    contentColor = OnAmberSignal
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(32.dp)
                                    .testTag("recovery_resume_button")
                            ) {
                                Text("Resume", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                            TextButton(
                                onClick = viewModel::dismissRecoverableCheckpoint,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(32.dp)
                                    .testTag("recovery_dismiss_button")
                            ) {
                                Text("Dismiss", style = MaterialTheme.typography.labelSmall, color = AmberSignal)
                            }
                        }
                    }
                }
            }

            // Highlight whichever browser is currently monitored by Tasker / Auto-Relay
            val activeAutomationProfile = if (state.tasker.isRunning) {
                if (state.tasker.mode == TaskerMode.AUTO_RELAY) {
                    state.tasker.relayActiveSpeaker
                } else {
                    state.tasker.targetProfile
                }
            } else {
                null
            }

            // Area A + Area B: Dual Independent Isolated Browsers
            DualBrowserSplitArea(
                controller = viewModel.webViewController,
                browserA = state.browserA,
                browserB = state.browserB,
                genA = generations[ProfileId.PROFILE_A] ?: 0,
                genB = generations[ProfileId.PROFILE_B] ?: 0,
                splitRatio = state.splitRatio,
                isStackedLayout = isStackedLayout,
                expandedBrowser = state.expandedBrowser,
                savedUrlA = state.savedUrlA,
                savedUrlB = state.savedUrlB,
                prefsRestored = state.prefsRestored,
                activeAutomationProfile = activeAutomationProfile,
                onSplitDragDelta = viewModel::updateSplitRatio,
                onSplitReset = viewModel::resetSplitRatio,
                onToggleExpand = { viewModel.toggleExpandBrowser(it) },
                onNavigateUrl = viewModel::navigateBrowser,
                onLoadQuickSite = viewModel::loadQuickSite,
                onGoBack = viewModel::goBack,
                onGoForward = viewModel::goForward,
                onReload = viewModel::reload,
                onClearPageError = viewModel::clearPageError,
                onManualRecoverRenderer = viewModel::manualRecoverRenderer,
                onRequestClearSession = { viewModel.requestClearSession(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )

            // Area C: Collapsible Context Bridge & Auto-Continuation / Auto-Relay Dock
            val dockAccent = when {
                state.tasker.isRunning && state.tasker.mode == TaskerMode.AUTO_RELAY -> TealCyan
                state.tasker.isRunning -> AmberSignal
                state.activeDockTab == WorkspaceDockTab.BRIDGE -> ElectricCobalt
                state.activeDockTab == WorkspaceDockTab.TASKER -> AmberSignal
                else -> TealCyan
            }
            val animatedDockBorder by animateColorAsState(
                targetValue = if (state.tasker.isRunning) dockAccent.copy(alpha = 0.72f) else OutlineDark.copy(alpha = 0.75f),
                animationSpec = tween(220),
                label = "dockBorderColor"
            )
            val chevronRotation by animateFloatAsState(
                targetValue = if (state.isDockExpanded) 180f else 0f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "dockChevronRotation"
            )
            val dockPulseTransition = rememberInfiniteTransition(label = "dockLivePulse")
            val liveDotAlpha by dockPulseTransition.animateFloat(
                initialValue = 0.35f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 750),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dockLiveDotAlpha"
            )

            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 12.dp, bottomEnd = 12.dp),
                color = SurfaceContainerLow,
                border = BorderStroke(1.dp, animatedDockBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { dockHasInputFocus = it.hasFocus }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Subtle accent top sheen
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        dockAccent.copy(alpha = 0.85f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )

                    // Top Grip Strip: quick 1-tap bridge pills (when collapsed), dead-center grabber, rotating expand toggle
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = viewModel::toggleDockExpanded)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("dock_toggle_header")
                    ) {
                        // Left slot: quick-bridge pills while collapsed, or live status indicator while expanded
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.align(Alignment.CenterStart)
                        ) {
                            if (!state.isDockExpanded) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = ElectricCobalt.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, ElectricCobalt.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .clickable {
                                            viewModel.bridgeOneTap(ProfileId.PROFILE_A, ProfileId.PROFILE_B, true)
                                        }
                                        .testTag("collapsed_bridge_1_to_2")
                                ) {
                                    Text(
                                        text = "1 → 2",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ElectricCobalt,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = TealCyan.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, TealCyan.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .clickable {
                                            viewModel.bridgeOneTap(ProfileId.PROFILE_B, ProfileId.PROFILE_A, true)
                                        }
                                        .testTag("collapsed_bridge_2_to_1")
                                ) {
                                    Text(
                                        text = "2 → 1",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = TealCyan,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            } else if (state.tasker.isRunning) {
                                val liveAccent = if (state.tasker.mode == TaskerMode.AUTO_RELAY) TealCyan else AmberSignal
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(liveAccent)
                                            .alpha(liveDotAlpha)
                                    )
                                    Text(
                                        text = if (state.tasker.mode == TaskerMode.AUTO_RELAY) {
                                            "Relay ${state.tasker.batchesSent}/${state.tasker.maxBatches}"
                                        } else {
                                            "Auto ${state.tasker.batchesSent}/${state.tasker.maxBatches}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = liveAccent
                                    )
                                }
                            }
                        }

                        // Dead-center tactile grab handle
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .width(38.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (state.isDockExpanded || state.tasker.isRunning) {
                                        dockAccent.copy(alpha = 0.7f)
                                    } else {
                                        OutlineDark.copy(alpha = 0.95f)
                                    }
                                )
                        )

                        // Right slot: crisp circular expand/collapse chevron badge
                        Surface(
                            shape = CircleShape,
                            color = SurfaceContainer,
                            border = BorderStroke(1.dp, OutlineDark.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(26.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.ExpandLess,
                                    contentDescription = if (state.isDockExpanded) "Collapse dock" else "Expand dock",
                                    tint = if (state.isDockExpanded) dockAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .rotate(chevronRotation)
                                )
                            }
                        }
                    }

                    // Centered Equal-Space Segmented Tab Bar: Bridge | Tasker | Presets
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SurfaceContainerLowest,
                        border = BorderStroke(1.dp, OutlineDark.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WorkspaceDockTab.entries.forEach { tab ->
                                val selected = state.isDockExpanded && state.activeDockTab == tab
                                val accent = when (tab) {
                                    WorkspaceDockTab.BRIDGE -> ElectricCobalt
                                    WorkspaceDockTab.TASKER -> if (state.tasker.mode == TaskerMode.AUTO_RELAY) TealCyan else AmberSignal
                                    WorkspaceDockTab.PRESETS -> TealCyan
                                }
                                val tabIcon = when (tab) {
                                    WorkspaceDockTab.BRIDGE -> Icons.AutoMirrored.Filled.CompareArrows
                                    WorkspaceDockTab.TASKER -> Icons.Filled.Autorenew
                                    WorkspaceDockTab.PRESETS -> Icons.Filled.AutoAwesome
                                }
                                val tabBg by animateColorAsState(
                                    targetValue = if (selected) accent.copy(alpha = 0.18f) else Color.Transparent,
                                    animationSpec = tween(180),
                                    label = "dockTabBg_${tab.name}"
                                )
                                val tabBorder by animateColorAsState(
                                    targetValue = if (selected) accent.copy(alpha = 0.68f) else Color.Transparent,
                                    animationSpec = tween(180),
                                    label = "dockTabBorder_${tab.name}"
                                )
                                val tabContentColor by animateColorAsState(
                                    targetValue = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    animationSpec = tween(180),
                                    label = "dockTabContent_${tab.name}"
                                )

                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = tabBg,
                                    border = BorderStroke(1.dp, tabBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (selected) {
                                                viewModel.toggleDockExpanded()
                                            } else {
                                                viewModel.selectDockTab(tab)
                                            }
                                        }
                                        .testTag("dock_tab_${tab.name.lowercase()}")
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .padding(horizontal = 6.dp)
                                        ) {
                                            if (tab == WorkspaceDockTab.TASKER && state.tasker.isRunning) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(7.dp)
                                                        .clip(CircleShape)
                                                        .background(accent)
                                                        .alpha(liveDotAlpha)
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = tabIcon,
                                                    contentDescription = null,
                                                    tint = tabContentColor,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                            Text(
                                                text = tab.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = tabContentColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (selected) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .padding(bottom = 2.dp)
                                                    .width(22.dp)
                                                    .height(2.5.dp)
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(accent)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Expanded Dock Content with smooth spring collapse/expand and tab crossfade
                    AnimatedVisibility(
                        visible = state.isDockExpanded,
                        enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(150)),
                        exit = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(tween(120))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            HorizontalDivider(color = OutlineDark.copy(alpha = 0.5f))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = if (isImeVisible) 216.dp else 296.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                AnimatedContent(
                                    targetState = state.activeDockTab,
                                    transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(110)) },
                                    label = "dockTabTransition"
                                ) { activeTab ->
                                    when (activeTab) {
                                        WorkspaceDockTab.BRIDGE -> BridgeDockPanel(
                                            bridgeDraft = state.bridgeDraft,
                                            presets = state.presets,
                                            selectedPrefixId = state.selectedBridgePrefixId,
                                            isBusy = state.isBridgeBusy,
                                            onDraftChange = viewModel::updateBridgeDraft,
                                            onSelectPrefix = viewModel::selectBridgePrefix,
                                            onExtract = viewModel::extractFromBrowser,
                                            onBridgeOneTap = viewModel::bridgeOneTap,
                                            onSendDraft = viewModel::sendDraftToBrowser
                                        )

                                        WorkspaceDockTab.TASKER -> TaskerDockPanel(
                                            tasker = state.tasker,
                                            onSelectMode = viewModel::updateTaskerMode,
                                            onSelectTarget = viewModel::updateTaskerTarget,
                                            onApplyRelayTemplate = viewModel::applyRelayTemplate,
                                            onRelayPrefixAToBChange = viewModel::updateRelayPrefixAToB,
                                            onRelayPrefixBToAChange = viewModel::updateRelayPrefixBToA,
                                            onPromptChange = viewModel::updateContinuationPrompt,
                                            onMarkerChange = viewModel::updateCompletionMarker,
                                            onMaxBatchesChange = viewModel::updateMaxBatches,
                                            onStabilityChange = viewModel::updateStabilityWindow,
                                            onTogglePauseOnQuestion = viewModel::togglePauseOnQuestion,
                                            onStartOrResume = startTaskerWithPermissionCheck,
                                            onPause = { viewModel.pauseTasker() },
                                            onStop = { viewModel.stopTasker() }
                                        )

                                        WorkspaceDockTab.PRESETS -> PresetsAndHistoryPanel(
                                            presets = state.presets,
                                            history = state.history,
                                            onSavePreset = viewModel::savePreset,
                                            onApplyPreset = { preset ->
                                                viewModel.applyPreset(
                                                    presetTitle = preset.title,
                                                    category = PresetCategory.safeFrom(preset.category),
                                                    promptText = preset.promptText,
                                                    presetId = preset.id
                                                )
                                            },
                                            onDeletePreset = viewModel::deletePreset,
                                            onLoadHistoryToDraft = { snippet ->
                                                viewModel.updateBridgeDraft(snippet)
                                                viewModel.selectDockTab(WorkspaceDockTab.BRIDGE)
                                            },
                                            onDeleteHistory = viewModel::deleteHistoryEntry
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Clear Isolated Session Confirmation Dialog
    state.showClearSessionProfile?.let { profileToClear ->
        AlertDialog(
            onDismissRequest = { viewModel.requestClearSession(null) },
            containerColor = SurfaceContainer,
            title = {
                Text(
                    text = "Reset ${if (profileToClear == ProfileId.PROFILE_A) "Browser 1" else "Browser 2"} Session?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "This clears cookies, localStorage, and IndexedDB ONLY for ${profileToClear.profileName}. The other browser's login and session stay completely untouched.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmClearSession(profileToClear) },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralError),
                    modifier = Modifier.testTag("confirm_clear_session_button")
                ) {
                    Text("Reset Profile")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.requestClearSession(null) }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Profile Isolation & DOM Health Dialog
    if (state.showDiagnosticsSheet) {
        val env = state.environment
        AlertDialog(
            onDismissRequest = { viewModel.setDiagnosticsSheetVisible(false) },
            containerColor = SurfaceContainer,
            title = {
                Text(
                    text = "Profile & Bridge Health",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DiagnosticRow(
                        label = "WebKit Multi-Profile",
                        value = if (env?.multiProfileAvailable == true) "ACTIVE (${env.webViewVersion})" else "UNAVAILABLE",
                        ok = env?.multiProfileAvailable == true
                    )
                    DiagnosticRow(
                        label = "Browser 1 Profile",
                        value = "${state.browserA.boundProfileName ?: "unassigned"} • Input ${if (state.domProbeA.inputDetected) "Ready" else "Waiting"}",
                        ok = state.browserA.profileCreatedOk == true
                    )
                    DiagnosticRow(
                        label = "Browser 2 Profile",
                        value = "${state.browserB.boundProfileName ?: "unassigned"} • Input ${if (state.domProbeB.inputDetected) "Ready" else "Waiting"}",
                        ok = state.browserB.profileCreatedOk == true
                    )
                    DiagnosticRow(
                        label = "Storage & Sync",
                        value = if (isSignedIn) "Local Room + Firestore (${state.cloudSyncStatus})" else "Local Room Only (Sign in anytime for Cloud Sync)",
                        ok = state.isOnline
                    )
                    DiagnosticRow(
                        label = "Phone Continuous Work",
                        value = "Notifications ${if (phoneReadiness.notificationsAllowed) "On" else "Off"} • Battery ${if (phoneReadiness.batteryUnrestricted) "Unrestricted" else "Optimized"}",
                        ok = phoneReadiness.notificationsAllowed && phoneReadiness.batteryUnrestricted
                    )
                    DiagnosticRow(
                        label = "Split Layout",
                        value = if (state.splitLayoutMode == SplitLayoutMode.STACKED) {
                            "Top to Bottom (Mobile option)"
                        } else {
                            "Side by Side (Default)"
                        },
                        ok = true
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SplitLayoutMode.entries.forEach { mode ->
                            val selected = state.splitLayoutMode == mode
                            val accent = if (mode == SplitLayoutMode.STACKED) TealCyan else ElectricCobalt
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) accent.copy(alpha = 0.2f) else SurfaceContainerLowest,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) accent else OutlineDark
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clickable { viewModel.setSplitLayoutMode(mode) }
                                    .testTag("dialog_split_mode_${mode.storageKey}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = viewModel::openPhoneSetup,
                        border = BorderStroke(
                            1.dp,
                            if (phoneReadiness.hasPendingRecommendations) AmberSignal.copy(alpha = 0.75f)
                            else ElectricCobalt.copy(alpha = 0.6f)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .height(44.dp)
                            .testTag("open_phone_setup_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = null,
                            tint = if (phoneReadiness.hasPendingRecommendations) AmberSignal else ElectricCobalt,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = if (phoneReadiness.hasPendingRecommendations) {
                                "Finish Phone Setup"
                            } else {
                                "Open Phone Setup"
                            },
                            color = if (phoneReadiness.hasPendingRecommendations) AmberSignal else ElectricCobalt,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.probeBothBrowsers() }) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Re-Probe DOM")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.setDiagnosticsSheetVisible(false) }) {
                    Text("Close")
                }
            }
        )
    }

    // Optional Cloud Sync (Google Sign-In) Dialog — never forced on startup
    if (showCloudSyncDialog && !isSignedIn) {
        AlertDialog(
            onDismissRequest = { if (!isSigningIn) showCloudSyncDialog = false },
            containerColor = SurfaceContainer,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudSync,
                        contentDescription = null,
                        tint = ElectricCobalt,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Optional Cloud Sync",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "DualBridge works fully offline using local device storage. Sign in with Google only if you want to back up and sync your saved presets, bridge history, and task checkpoints across devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!authErrorMessage.isNullOrBlank()) {
                        Text(
                            text = authErrorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = CoralError
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onSignInWithGoogleClick,
                    enabled = !isSigningIn,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCobalt,
                        contentColor = Color(0xFF051937)
                    ),
                    modifier = Modifier.testTag("optional_google_sign_in_button")
                ) {
                    if (isSigningIn) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color(0xFF051937),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Sign in with Google", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCloudSyncDialog = false },
                    enabled = !isSigningIn
                ) {
                    Text("Stay Local")
                }
            }
        )
    }

    // Active Tasker / Relay Back-Exit Confirmation Dialog
    if (showActiveTaskExitDialog) {
        val modeLabel = if (state.tasker.mode == TaskerMode.AUTO_RELAY) "Auto-Relay" else "Auto-Continuation"
        AlertDialog(
            onDismissRequest = { showActiveTaskExitDialog = false },
            containerColor = SurfaceContainer,
            title = {
                Text(
                    text = "$modeLabel is still running",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "You can keep DualBridge running in the background while you use other apps, or pause safely and exit without losing your checkpoint.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showActiveTaskExitDialog = false
                        hostActivity?.moveTaskToBack(true)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCobalt,
                        contentColor = Color(0xFF051937)
                    ),
                    modifier = Modifier.testTag("active_task_keep_background_button")
                ) {
                    Text("Run in Background", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            showActiveTaskExitDialog = false
                            viewModel.pauseTasker("Paused before exit")
                            hostActivity?.finish()
                        },
                        modifier = Modifier.testTag("active_task_pause_exit_button")
                    ) {
                        Text("Pause & Exit", color = CoralError)
                    }
                    TextButton(
                        onClick = { showActiveTaskExitDialog = false },
                        modifier = Modifier.testTag("active_task_stay_button")
                    ) {
                        Text("Stay")
                    }
                }
            }
        )
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

@Composable
private fun WorkspaceTopBar(
    isOnline: Boolean,
    isSignedIn: Boolean,
    cloudSyncStatus: String,
    isStackedLayout: Boolean,
    keepScreenAwake: Boolean,
    phoneSetupNeedsAttention: Boolean,
    taskerRunning: Boolean,
    taskerBadgeText: String,
    taskerIsRelay: Boolean,
    userEmail: String?,
    showAccountMenu: Boolean,
    onToggleSplitOrientation: () -> Unit,
    onToggleKeepAwake: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenCloudSyncDialog: () -> Unit,
    onToggleAccountMenu: () -> Unit,
    onDismissAccountMenu: () -> Unit,
    onSignOut: () -> Unit
) {
    val splitIconRotation by animateFloatAsState(
        targetValue = if (isStackedLayout) 0f else 90f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "splitIconRotation"
    )
    Surface(
        color = SurfaceContainerLowest,
        modifier = Modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompactPhone = maxWidth < 400.dp
            val useIconOnlySyncChip = maxWidth < 375.dp || (taskerRunning && isCompactPhone)

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .padding(horizontal = if (isCompactPhone) 6.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = SurfaceContainer,
                            border = BorderStroke(1.dp, OutlineDark.copy(alpha = 0.8f))
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
                            ) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(ElectricCobalt))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp)
                                )
                                Box(Modifier.size(7.dp).clip(CircleShape).background(TealCyan))
                            }
                        }
                        // On compact smartphones, swap the brand wordmark for the live Tasker/Relay pill while running so neither clips
                        if (!(taskerRunning && isCompactPhone)) {
                            Text(
                                text = "DualBridge",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (taskerRunning) {
                            val badgeAccent = if (taskerIsRelay) TealCyan else AmberSignal
                            val badgeContainer = if (taskerIsRelay) TealCyan.copy(alpha = 0.2f) else AmberContainer
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = badgeContainer,
                                border = BorderStroke(1.dp, badgeAccent.copy(alpha = 0.55f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (taskerIsRelay) Icons.AutoMirrored.Filled.CompareArrows else Icons.Filled.PlayCircle,
                                        contentDescription = null,
                                        tint = badgeAccent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = taskerBadgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeAccent,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleSplitOrientation,
                            modifier = Modifier.testTag("split_orientation_toggle")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Splitscreen,
                                contentDescription = if (isStackedLayout) {
                                    "Switch to Side-by-Side split"
                                } else {
                                    "Switch to Top and Bottom split"
                                },
                                tint = if (isStackedLayout) TealCyan else ElectricCobalt,
                                modifier = Modifier
                                    .size(20.dp)
                                    .rotate(splitIconRotation)
                            )
                        }

                        IconButton(
                            onClick = onToggleKeepAwake,
                            modifier = Modifier.testTag("keep_awake_toggle")
                        ) {
                            Icon(
                                imageVector = if (keepScreenAwake) Icons.Filled.LightMode else Icons.Outlined.LightMode,
                                contentDescription = if (keepScreenAwake) "Disable Keep Screen Awake" else "Enable Keep Screen Awake",
                                tint = if (keepScreenAwake) AmberSignal else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(
                            onClick = onOpenDiagnostics,
                            modifier = Modifier.testTag("diagnostics_health_button")
                        ) {
                            Box {
                                Icon(
                                    imageVector = Icons.Outlined.VerifiedUser,
                                    contentDescription = "Profile, Phone Setup & Bridge Health",
                                    tint = ElectricCobalt,
                                    modifier = Modifier.size(20.dp)
                                )
                                if (phoneSetupNeedsAttention) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .align(Alignment.TopEnd)
                                            .clip(CircleShape)
                                            .background(AmberSignal)
                                    )
                                }
                            }
                        }

                        if (!isSignedIn) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = SurfaceContainerHigh,
                                border = BorderStroke(1.dp, ElectricCobalt.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .clickable(onClick = onOpenCloudSyncDialog)
                                    .testTag("cloud_sync_sign_in_chip")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(
                                        horizontal = if (useIconOnlySyncChip) 10.dp else 9.dp,
                                        vertical = 8.dp
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CloudSync,
                                        contentDescription = "Enable Cloud Sync",
                                        tint = ElectricCobalt,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    if (!useIconOnlySyncChip) {
                                        Text(
                                            text = "Sync",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ElectricCobalt
                                        )
                                    }
                                }
                            }
                        } else {
                            Box {
                                IconButton(
                                    onClick = onToggleAccountMenu,
                                    modifier = Modifier.testTag("account_menu_button")
                                ) {
                                    Icon(
                                        imageVector = if (isOnline) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                                        contentDescription = cloudSyncStatus,
                                        tint = if (isOnline) EmeraldSuccess else CoralError,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showAccountMenu,
                                    onDismissRequest = onDismissAccountMenu,
                                    containerColor = SurfaceContainerHigh
                                ) {
                                    if (!userEmail.isNullOrBlank()) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "Synced: $userEmail",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            },
                                            onClick = {},
                                            enabled = false
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Sign out (Keep local)", color = CoralError) },
                                        leadingIcon = {
                                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = CoralError)
                                        },
                                        onClick = onSignOut,
                                        modifier = Modifier.testTag("sign_out_menu_item")
                                    )
                                }
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    ElectricCobalt.copy(alpha = 0.55f),
                                    OutlineDark.copy(alpha = 0.35f),
                                    TealCyan.copy(alpha = 0.55f)
                                )
                            )
                        )
                )
            }
        }
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String, ok: Boolean) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = SurfaceContainerLowest,
        border = BorderStroke(1.dp, OutlineDark),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = if (ok) EmeraldSuccess else AmberSignal
            )
        }
    }
}
