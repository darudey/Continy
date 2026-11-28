package com.example.isolation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CoralError
import com.example.ui.theme.CoralErrorContainer
import com.example.ui.theme.ElectricCobalt
import com.example.ui.theme.ElectricCobaltContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.EmeraldSuccessContainer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutlineDark
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerHigh
import com.example.ui.theme.SurfaceContainerLow
import com.example.ui.theme.TealCyan
import com.example.ui.theme.TealCyanContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class PocTab {
    ISOLATION,
    AI_AUTH,
    AUTOMATION
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IsolationDiagnosticScreen(
    viewModel: IsolationViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val browserStates by viewModel.browserStates.collectAsStateWithLifecycle()
    val recreationGens by viewModel.recreationGenerations.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableStateOf(PocTab.AUTOMATION) }
    var browsersExpanded by remember { mutableStateOf(false) }
    var focusedPane by remember { mutableStateOf<ProfileId?>(null) }
    var mountBrowserB by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(350L)
        mountBrowserB = true
    }

    BackHandler(enabled = focusedPane != null) {
        val active = focusedPane
        if (active != null && browserStates[active]?.canGoBack == true) {
            viewModel.controller.goBack(active)
        } else {
            focusedPane = null
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SurfaceContainerLow,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                ),
                title = {
                    Column {
                        Text(
                            text = when (selectedTab) {
                                PocTab.ISOLATION -> stringResource(R.string.title_isolation_poc)
                                PocTab.AI_AUTH -> "DualBridge • Test 2: AI Auth"
                                PocTab.AUTOMATION -> "DualBridge • Test 3: Bridge"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Profile A vs Profile B • WebKit ${uiState.environment.androidxWebKitVersion}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val report = viewModel.buildDiagnosticReport()
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("DualBridge PoC Report", report))
                            scope.launch {
                                snackbarHostState.showSnackbar("Combined Tests 1–3 report copied")
                            }
                        },
                        modifier = Modifier.testTag("copy_report_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_report)
                        )
                    }
                }
            )
        },
        bottomBar = {
            if (focusedPane == null) {
                NavigationBar(
                    containerColor = SurfaceContainerLow
                ) {
                    NavigationBarItem(
                        selected = selectedTab == PocTab.ISOLATION,
                        onClick = { selectedTab = PocTab.ISOLATION },
                        icon = { Icon(Icons.Default.Shield, contentDescription = null) },
                        label = { Text(stringResource(R.string.tab_isolation)) },
                        modifier = Modifier.testTag("tab_isolation")
                    )
                    NavigationBarItem(
                        selected = selectedTab == PocTab.AI_AUTH,
                        onClick = { selectedTab = PocTab.AI_AUTH },
                        icon = { Icon(Icons.Default.Login, contentDescription = null) },
                        label = { Text(stringResource(R.string.tab_ai_auth)) },
                        modifier = Modifier.testTag("tab_ai_auth")
                    )
                    NavigationBarItem(
                        selected = selectedTab == PocTab.AUTOMATION,
                        onClick = { selectedTab = PocTab.AUTOMATION },
                        icon = { Icon(Icons.Default.SwapHoriz, contentDescription = null) },
                        label = { Text(stringResource(R.string.tab_automation)) },
                        modifier = Modifier.testTag("tab_automation")
                    )
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            val isWide = maxWidth >= 720.dp

            if (isWide && focusedPane == null) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DualBrowserSplitPanel(
                        controller = viewModel.controller,
                        browserStates = browserStates,
                        recreationGens = recreationGens,
                        mountBrowserB = mountBrowserB,
                        focusedPane = focusedPane,
                        onToggleFocus = { id ->
                            focusedPane = if (focusedPane == id) null else id
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    when (selectedTab) {
                        PocTab.ISOLATION -> DiagnosticDashboardList(
                            uiState = uiState,
                            onRunAll = viewModel::runAllTests,
                            onClearA = { viewModel.clearProfile(ProfileId.PROFILE_A) },
                            onClearB = { viewModel.clearProfile(ProfileId.PROFILE_B) },
                            onReReadPersistence = viewModel::reReadPersistenceAfterRestart,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        PocTab.AI_AUTH -> AuthDiagnosticDashboardList(
                            uiState = uiState,
                            onLoadServiceA = { svc -> viewModel.loadAiService(ProfileId.PROFILE_A, svc) },
                            onLoadServiceB = { svc -> viewModel.loadAiService(ProfileId.PROFILE_B, svc) },
                            onLoadServiceBoth = viewModel::loadAiServiceInBoth,
                            onInspectBoth = viewModel::inspectBothAuthStates,
                            onCycleCheck = viewModel::cycleServiceCheck,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        PocTab.AUTOMATION -> AutomationDiagnosticDashboardList(
                            uiState = uiState,
                            onProbeBoth = viewModel.automationEngine::probeBothDoms,
                            onExtract = viewModel.automationEngine::extractFromProfile,
                            onDraftChange = viewModel.automationEngine::updateBridgeDraft,
                            onDeliverDraft = viewModel.automationEngine::sendDraftToProfile,
                            onTransfer = viewModel.automationEngine::transferBetweenBrowsers,
                            onTargetChange = viewModel.automationEngine::updateContinuationTarget,
                            onPromptChange = viewModel.automationEngine::updateContinuationPrompt,
                            onMarkerChange = viewModel.automationEngine::updateCompletionMarker,
                            onMaxChange = viewModel.automationEngine::updateMaxContinuations,
                            onStartContinuation = viewModel.automationEngine::startAutoContinuation,
                            onStopContinuation = { viewModel.automationEngine.stopAutoContinuation() },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = if (focusedPane != null) 4.dp else 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (focusedPane == null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "TAP A HEADER FOR FULL-SCREEN LOGIN",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = { browsersExpanded = !browsersExpanded },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("toggle_browser_height_button")
                            ) {
                                Icon(
                                    imageVector = if (browsersExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (browsersExpanded) "Compact" else "Expand",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }

                    DualBrowserSplitPanel(
                        controller = viewModel.controller,
                        browserStates = browserStates,
                        recreationGens = recreationGens,
                        mountBrowserB = mountBrowserB,
                        focusedPane = focusedPane,
                        onToggleFocus = { id ->
                            focusedPane = if (focusedPane == id) null else id
                        },
                        modifier = if (focusedPane != null) {
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .height(if (browsersExpanded) 340.dp else 210.dp)
                        }
                    )

                    if (focusedPane == null) {
                        when (selectedTab) {
                            PocTab.ISOLATION -> DiagnosticDashboardList(
                                uiState = uiState,
                                onRunAll = viewModel::runAllTests,
                                onClearA = { viewModel.clearProfile(ProfileId.PROFILE_A) },
                                onClearB = { viewModel.clearProfile(ProfileId.PROFILE_B) },
                                onReReadPersistence = viewModel::reReadPersistenceAfterRestart,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                            PocTab.AI_AUTH -> AuthDiagnosticDashboardList(
                                uiState = uiState,
                                onLoadServiceA = { svc -> viewModel.loadAiService(ProfileId.PROFILE_A, svc) },
                                onLoadServiceB = { svc -> viewModel.loadAiService(ProfileId.PROFILE_B, svc) },
                                onLoadServiceBoth = viewModel::loadAiServiceInBoth,
                                onInspectBoth = viewModel::inspectBothAuthStates,
                                onCycleCheck = viewModel::cycleServiceCheck,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                            PocTab.AUTOMATION -> AutomationDiagnosticDashboardList(
                                uiState = uiState,
                                onProbeBoth = viewModel.automationEngine::probeBothDoms,
                                onExtract = viewModel.automationEngine::extractFromProfile,
                                onDraftChange = viewModel.automationEngine::updateBridgeDraft,
                                onDeliverDraft = viewModel.automationEngine::sendDraftToProfile,
                                onTransfer = viewModel.automationEngine::transferBetweenBrowsers,
                                onTargetChange = viewModel.automationEngine::updateContinuationTarget,
                                onPromptChange = viewModel.automationEngine::updateContinuationPrompt,
                                onMarkerChange = viewModel.automationEngine::updateCompletionMarker,
                                onMaxChange = viewModel.automationEngine::updateMaxContinuations,
                                onStartContinuation = viewModel.automationEngine::startAutoContinuation,
                                onStopContinuation = { viewModel.automationEngine.stopAutoContinuation() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DualBrowserSplitPanel(
    controller: IsolationWebViewController,
    browserStates: Map<ProfileId, BrowserControlState>,
    recreationGens: Map<ProfileId, Int>,
    mountBrowserB: Boolean,
    focusedPane: ProfileId?,
    onToggleFocus: (ProfileId) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = if (focusedPane == null) Arrangement.spacedBy(8.dp) else Arrangement.spacedBy(0.dp)
    ) {
        val hideA = focusedPane == ProfileId.PROFILE_B
        val hideB = focusedPane == ProfileId.PROFILE_A

        SingleBrowserPane(
            id = ProfileId.PROFILE_A,
            accentColor = ElectricCobalt,
            accentContainer = ElectricCobaltContainer,
            state = browserStates[ProfileId.PROFILE_A] ?: BrowserControlState(ProfileId.PROFILE_A),
            controller = controller,
            recreationGen = recreationGens[ProfileId.PROFILE_A] ?: 0,
            mountWebView = true,
            isFocused = focusedPane == ProfileId.PROFILE_A,
            onToggleFocus = { onToggleFocus(ProfileId.PROFILE_A) },
            modifier = if (hideA) {
                Modifier.size(0.dp)
            } else {
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
            }
        )
        SingleBrowserPane(
            id = ProfileId.PROFILE_B,
            accentColor = TealCyan,
            accentContainer = TealCyanContainer,
            state = browserStates[ProfileId.PROFILE_B] ?: BrowserControlState(ProfileId.PROFILE_B),
            controller = controller,
            recreationGen = recreationGens[ProfileId.PROFILE_B] ?: 0,
            mountWebView = mountBrowserB,
            isFocused = focusedPane == ProfileId.PROFILE_B,
            onToggleFocus = { onToggleFocus(ProfileId.PROFILE_B) },
            modifier = if (hideB) {
                Modifier.size(0.dp)
            } else {
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
            }
        )
    }
}

@Composable
private fun SingleBrowserPane(
    id: ProfileId,
    accentColor: Color,
    accentContainer: Color,
    state: BrowserControlState,
    controller: IsolationWebViewController,
    recreationGen: Int,
    mountWebView: Boolean,
    isFocused: Boolean,
    onToggleFocus: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.testTag("browser_pane_${id.profileName}"),
        colors = CardDefaults.cardColors(containerColor = SurfaceContainerLow),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header + Profile status (tap to toggle full screen)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accentContainer.copy(alpha = 0.65f))
                    .clickable(onClick = onToggleFocus)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("header_${id.profileName}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = id.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = accentColor,
                        maxLines = 1
                    )
                    if (isFocused) {
                        Text(
                            text = state.currentUrl.removePrefix("https://"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val badgeText = when {
                        state.profileCreatedOk == true -> state.boundProfileName ?: id.profileName
                        state.profileCreatedOk == false -> "UNAVAILABLE"
                        else -> "INIT"
                    }
                    val badgeColor = when (state.profileCreatedOk) {
                        true -> EmeraldSuccess
                        false -> CoralError
                        null -> AmberSignal
                    }
                    Surface(
                        color = badgeColor.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = if (isFocused) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
                        contentDescription = stringResource(R.string.cd_fullscreen_pane),
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Independent navigation controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceContainer),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { controller.goBack(id) },
                    enabled = state.canGoBack,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("back_${id.profileName}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = { controller.goForward(id) },
                    enabled = state.canGoForward,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("forward_${id.profileName}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = stringResource(R.string.cd_forward),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = { controller.reload(id) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reload_${id.profileName}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.cd_reload),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = { controller.loadTestPage(id) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("home_${id.profileName}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Home,
                        contentDescription = stringResource(R.string.action_reset_test_page),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (state.isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = accentColor
                )
            }

            // Mounted WebView tied to per-profile recreationGen for Test H
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                if (mountWebView) {
                    key(recreationGen, id) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                controller.attachWebView(id, ctx).also { wv ->
                                    if (wv.url.isNullOrBlank()) {
                                        controller.loadTestPage(id)
                                    }
                                }
                            },
                            onRelease = {
                                controller.detachWebView(id)
                            }
                        )
                    }
                } else {
                    Text(
                        text = "Initializing ${id.profileName}...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticDashboardList(
    uiState: IsolationUiState,
    onRunAll: () -> Unit,
    onClearA: () -> Unit,
    onClearB: () -> Unit,
    onReReadPersistence: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        item(key = "env_card") {
            EnvironmentInfoCard(env = uiState.environment)
        }

        item(key = "controls_card") {
            ControlsCard(
                isRunning = uiState.isRunningTests,
                currentStep = uiState.currentStep,
                multiProfileAvailable = uiState.environment.multiProfileAvailable,
                onRunAll = onRunAll,
                onClearA = onClearA,
                onClearB = onClearB,
                onReReadPersistence = onReReadPersistence
            )
        }

        item(key = "results_table") {
            ResultsTableCard(
                results = uiState.results,
                details = uiState.details
            )
        }

        item(key = "log_header") {
            Text(
                text = "RAW DIAGNOSTIC LOG (${uiState.logs.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        item(key = "log_card") {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceContainerLow),
                border = BorderStroke(1.dp, OutlineDark),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (uiState.logs.isEmpty()) {
                        Text(
                            text = "No log entries yet.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        uiState.logs.asReversed().take(35).forEach { entry ->
                            Text(
                                text = entry,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EnvironmentInfoCard(env: EnvironmentInfo) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceContainerLow),
        border = BorderStroke(1.dp, OutlineDark),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("environment_info_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RUNTIME ENVIRONMENT",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutcomePill(
                    outcome = if (env.multiProfileAvailable) TestOutcome.AVAILABLE else TestOutcome.UNAVAILABLE
                )
            }

            EnvRow("Device", env.deviceName)
            EnvRow("Android Version", "${env.androidVersion} (API ${env.sdkInt})")
            EnvRow("System WebView", "${env.webViewPackage} (${env.webViewVersion})")
            EnvRow("AndroidX WebKit", env.androidxWebKitVersion)

            if (!env.multiProfileAvailable && env.unavailableReason != null) {
                Surface(
                    color = CoralErrorContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = CoralError,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = env.unavailableReason,
                            style = MaterialTheme.typography.bodySmall,
                            color = CoralError
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EnvRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ControlsCard(
    isRunning: Boolean,
    currentStep: String?,
    multiProfileAvailable: Boolean,
    onRunAll: () -> Unit,
    onClearA: () -> Unit,
    onClearB: () -> Unit,
    onReReadPersistence: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceContainerLow),
        border = BorderStroke(1.dp, OutlineDark),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onRunAll,
                enabled = !isRunning,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCobalt,
                    contentColor = Color(0xFF051937)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("run_all_tests_button")
            ) {
                if (isRunning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF051937)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(text = "Running Diagnostic Suite...")
                } else {
                    Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_run_all_tests),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (currentStep != null) {
                Text(
                    text = currentStep,
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberSignal
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onClearA,
                    enabled = !isRunning && multiProfileAvailable,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("clear_profile_a_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = null,
                        tint = ElectricCobalt,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_clear_profile_a),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = onClearB,
                    enabled = !isRunning && multiProfileAvailable,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("clear_profile_b_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = null,
                        tint = TealCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_clear_profile_b),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }

            OutlinedButton(
                onClick = onReReadPersistence,
                enabled = !isRunning && multiProfileAvailable,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("reread_persistence_button")
            ) {
                Icon(
                    imageVector = Icons.Default.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.action_retest_persistence) + " (Cold Restart Check)",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

private data class ResultRowModel(
    val key: String,
    val label: String,
    val outcome: TestOutcome
)

@Composable
private fun ResultsTableCard(
    results: IsolationResultsTable,
    details: Map<String, String>
) {
    val rows = listOf(
        ResultRowModel(IsolationViewModel.ROW_MULTI_PROFILE, "Multi-Profile API", results.multiProfileApi),
        ResultRowModel(IsolationViewModel.ROW_PROFILE_A, "Profile A creation", results.profileACreation),
        ResultRowModel(IsolationViewModel.ROW_PROFILE_B, "Profile B creation", results.profileBCreation),
        ResultRowModel(IsolationViewModel.ROW_COOKIE_A_TO_B, "Cookie isolation A → B", results.cookieIsolationAtoB),
        ResultRowModel(IsolationViewModel.ROW_COOKIE_B_TO_A, "Cookie isolation B → A", results.cookieIsolationBtoA),
        ResultRowModel(IsolationViewModel.ROW_LOCAL_STORAGE, "LocalStorage isolation", results.localStorageIsolation),
        ResultRowModel(IsolationViewModel.ROW_INDEXED_DB, "IndexedDB isolation", results.indexedDbIsolation),
        ResultRowModel(IsolationViewModel.ROW_CLEAR_A, "Profile A clear isolation", results.profileAClearIsolation),
        ResultRowModel(IsolationViewModel.ROW_CLEAR_B, "Profile B clear isolation", results.profileBClearIsolation),
        ResultRowModel(IsolationViewModel.ROW_PERSISTENCE, "Profile persistence", results.profilePersistence)
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceContainerLow),
        border = BorderStroke(1.dp, OutlineDark),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("results_table_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "TEST",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "RESULT",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            rows.forEachIndexed { index, row ->
                if (index > 0) {
                    HorizontalDivider(
                        color = OutlineDark.copy(alpha = 0.6f),
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = row.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        OutcomePill(outcome = row.outcome)
                    }
                    val detail = details[row.key]
                    if (!detail.isNullOrBlank()) {
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OutcomePill(outcome: TestOutcome) {
    val (bg, fg) = when (outcome) {
        TestOutcome.PASS, TestOutcome.AVAILABLE -> EmeraldSuccessContainer to EmeraldSuccess
        TestOutcome.FAIL, TestOutcome.UNAVAILABLE -> CoralErrorContainer to CoralError
        TestOutcome.UNKNOWN -> AmberContainer to AmberSignal
        TestOutcome.NOT_RUN -> SurfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.45f))
    ) {
        Text(
            text = outcome.displayText,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
