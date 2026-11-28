package com.example.ui.workspace

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.isolation.BrowserControlState
import com.example.isolation.DomSiteAdapter
import com.example.isolation.IsolationTestHtml
import com.example.isolation.IsolationWebViewController
import com.example.isolation.ProfileId
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CoralError
import com.example.ui.theme.CoralErrorContainer
import com.example.ui.theme.ElectricCobalt
import com.example.ui.theme.OnElectricCobalt
import com.example.ui.theme.OutlineDark
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerHigh
import com.example.ui.theme.SurfaceContainerLow
import com.example.ui.theme.SurfaceContainerLowest
import com.example.ui.theme.TealCyan
import com.example.workspace.QuickAiSite
import kotlinx.coroutines.delay

/**
 * Dual side-by-side resizable WebView panes with full-screen focus mode.
 * Keeps both isolated WebViews mounted at all times (Modifier.size(0.dp) when unfocused)
 * so switching full-screen never detaches, reloads, or loses login/chat state.
 */
@Composable
fun DualBrowserSplitArea(
    controller: IsolationWebViewController,
    browserA: BrowserControlState,
    browserB: BrowserControlState,
    genA: Int,
    genB: Int,
    splitRatio: Float,
    expandedBrowser: ProfileId?,
    savedUrlA: String? = null,
    savedUrlB: String? = null,
    prefsRestored: Boolean = true,
    activeAutomationProfile: ProfileId? = null,
    onSplitDragDelta: (Float) -> Unit,
    onSplitReset: () -> Unit,
    onToggleExpand: (ProfileId) -> Unit,
    onNavigateUrl: (ProfileId, String) -> Unit,
    onLoadQuickSite: (ProfileId, QuickAiSite) -> Unit,
    onGoBack: (ProfileId) -> Unit,
    onGoForward: (ProfileId) -> Unit,
    onReload: (ProfileId) -> Unit,
    onClearPageError: (ProfileId) -> Unit = {},
    onManualRecoverRenderer: (ProfileId) -> Unit = {},
    onRequestClearSession: (ProfileId) -> Unit,
    modifier: Modifier = Modifier
) {
    // Stagger WebView creation after DataStore prefs settle and the first Compose frame draws so
    // dual Chromium engines never collide with Activity surface initialization on cold start.
    var mountBrowserA by remember { mutableStateOf(false) }
    var mountBrowserB by remember { mutableStateOf(false) }
    LaunchedEffect(prefsRestored) {
        if (!prefsRestored) return@LaunchedEffect
        if (!mountBrowserA) {
            delay(180L)
            mountBrowserA = true
        }
        if (!mountBrowserB) {
            delay(480L)
            mountBrowserB = true
        }
    }

    // Hardware/gesture Back inside Full-Screen mode navigates WebView back or exits Full-Screen
    BackHandler(enabled = expandedBrowser != null) {
        val focused = expandedBrowser ?: return@BackHandler
        val state = if (focused == ProfileId.PROFILE_A) browserA else browserB
        if (state.canGoBack) {
            onGoBack(focused)
        } else {
            onToggleExpand(focused)
        }
    }

    val density = LocalDensity.current
    var isDraggingSplit by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val totalWidthPx = with(density) { maxWidth.toPx().coerceAtLeast(1f) }

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val paneAModifier = when (expandedBrowser) {
                ProfileId.PROFILE_B -> Modifier.size(0.dp)
                ProfileId.PROFILE_A -> Modifier
                    .weight(1f)
                    .fillMaxHeight()
                null -> Modifier
                    .weight(splitRatio.coerceIn(0.25f, 0.75f))
                    .fillMaxHeight()
            }

            if (mountBrowserA) {
                SingleBrowserPane(
                    profileId = ProfileId.PROFILE_A,
                    label = "Browser 1",
                    accent = ElectricCobalt,
                    initialUrl = savedUrlA ?: IsolationTestHtml.LAUNCHPAD_URL_A,
                    controller = controller,
                    state = browserA,
                    recreationGeneration = genA,
                    isExpanded = expandedBrowser == ProfileId.PROFILE_A,
                    isHidden = expandedBrowser == ProfileId.PROFILE_B,
                    isAutomationActive = activeAutomationProfile == ProfileId.PROFILE_A,
                    onToggleExpand = { onToggleExpand(ProfileId.PROFILE_A) },
                    onNavigateUrl = { onNavigateUrl(ProfileId.PROFILE_A, it) },
                    onLoadQuickSite = { onLoadQuickSite(ProfileId.PROFILE_A, it) },
                    onGoBack = { onGoBack(ProfileId.PROFILE_A) },
                    onGoForward = { onGoForward(ProfileId.PROFILE_A) },
                    onReload = { onReload(ProfileId.PROFILE_A) },
                    onClearPageError = { onClearPageError(ProfileId.PROFILE_A) },
                    onManualRecoverRenderer = { onManualRecoverRenderer(ProfileId.PROFILE_A) },
                    onRequestClearSession = { onRequestClearSession(ProfileId.PROFILE_A) },
                    modifier = paneAModifier
                )
            } else {
                BrowserInitPlaceholder(
                    label = "Profile 1",
                    accent = ElectricCobalt,
                    modifier = paneAModifier
                )
            }

            // Draggable vertical splitter between Browser 1 and Browser 2 in split mode
            if (expandedBrowser == null) {
                Box(
                    modifier = Modifier
                        .width(14.dp)
                        .fillMaxHeight()
                        .pointerInput(totalWidthPx) {
                            detectHorizontalDragGestures(
                                onDragStart = { isDraggingSplit = true },
                                onDragEnd = { isDraggingSplit = false },
                                onDragCancel = { isDraggingSplit = false }
                            ) { change, dragAmount ->
                                change.consume()
                                onSplitDragDelta(dragAmount / totalWidthPx)
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = { onSplitReset() })
                        }
                        .testTag("browser_split_handle"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(if (isDraggingSplit) 5.dp else 4.dp)
                            .height(if (isDraggingSplit) 64.dp else 46.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = if (isDraggingSplit) {
                                        listOf(ElectricCobalt, TealCyan)
                                    } else {
                                        listOf(
                                            ElectricCobalt.copy(alpha = 0.5f),
                                            OutlineDark,
                                            TealCyan.copy(alpha = 0.5f)
                                        )
                                    }
                                )
                            )
                    )
                }
            }

            val paneBModifier = when (expandedBrowser) {
                ProfileId.PROFILE_A -> Modifier.size(0.dp)
                ProfileId.PROFILE_B -> Modifier
                    .weight(1f)
                    .fillMaxHeight()
                null -> Modifier
                    .weight((1f - splitRatio).coerceIn(0.25f, 0.75f))
                    .fillMaxHeight()
            }

            if (mountBrowserB) {
                SingleBrowserPane(
                    profileId = ProfileId.PROFILE_B,
                    label = "Browser 2",
                    accent = TealCyan,
                    initialUrl = savedUrlB ?: IsolationTestHtml.LAUNCHPAD_URL_B,
                    controller = controller,
                    state = browserB,
                    recreationGeneration = genB,
                    isExpanded = expandedBrowser == ProfileId.PROFILE_B,
                    isHidden = expandedBrowser == ProfileId.PROFILE_A,
                    isAutomationActive = activeAutomationProfile == ProfileId.PROFILE_B,
                    onToggleExpand = { onToggleExpand(ProfileId.PROFILE_B) },
                    onNavigateUrl = { onNavigateUrl(ProfileId.PROFILE_B, it) },
                    onLoadQuickSite = { onLoadQuickSite(ProfileId.PROFILE_B, it) },
                    onGoBack = { onGoBack(ProfileId.PROFILE_B) },
                    onGoForward = { onGoForward(ProfileId.PROFILE_B) },
                    onReload = { onReload(ProfileId.PROFILE_B) },
                    onClearPageError = { onClearPageError(ProfileId.PROFILE_B) },
                    onManualRecoverRenderer = { onManualRecoverRenderer(ProfileId.PROFILE_B) },
                    onRequestClearSession = { onRequestClearSession(ProfileId.PROFILE_B) },
                    modifier = paneBModifier
                )
            } else {
                BrowserInitPlaceholder(
                    label = "Profile 2",
                    accent = TealCyan,
                    modifier = paneBModifier
                )
            }
        }
    }
}

@Composable
private fun BrowserInitPlaceholder(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SurfaceContainerLow,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(
                color = accent,
                trackColor = accent.copy(alpha = 0.16f),
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Starting $label",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = accent
            )
        }
    }
}

@Composable
private fun SingleBrowserPane(
    profileId: ProfileId,
    label: String,
    accent: Color,
    initialUrl: String,
    controller: IsolationWebViewController,
    state: BrowserControlState,
    recreationGeneration: Int,
    isExpanded: Boolean,
    isHidden: Boolean,
    isAutomationActive: Boolean,
    onToggleExpand: () -> Unit,
    onNavigateUrl: (String) -> Unit,
    onLoadQuickSite: (QuickAiSite) -> Unit,
    onGoBack: () -> Unit,
    onGoForward: () -> Unit,
    onReload: () -> Unit,
    onClearPageError: () -> Unit,
    onManualRecoverRenderer: () -> Unit,
    onRequestClearSession: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val isLaunchpad = state.currentUrl.contains("appassets.androidplatform.net/launchpad")
    var urlInput by remember(state.currentUrl) {
        mutableStateOf(if (isLaunchpad) "" else state.currentUrl)
    }
    var showUrlBar by remember { mutableStateOf(false) }
    val badgeLabel = remember(state.currentUrl) {
        if (isLaunchpad) "Start" else DomSiteAdapter.fromUrl(state.currentUrl).displayName
    }

    val pulseTransition = rememberInfiniteTransition(label = "panePulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "panePulseAlpha"
    )

    val borderColor = when {
        isAutomationActive -> AmberSignal.copy(alpha = pulseAlpha)
        isExpanded -> accent.copy(alpha = 0.78f)
        else -> accent.copy(alpha = 0.42f)
    }

    Surface(
        shape = RoundedCornerShape(if (isExpanded) 10.dp else 14.dp),
        color = SurfaceContainerLowest,
        border = BorderStroke(if (isAutomationActive) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!isHidden) {
                // Header strip: tap header to toggle Full-Screen
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    accent.copy(alpha = 0.16f),
                                    SurfaceContainerLow,
                                    SurfaceContainerLow
                                )
                            )
                        )
                        .clickable(onClick = onToggleExpand)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .testTag("browser_header_${profileId.profileName}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isAutomationActive) AmberSignal else accent)
                                .alpha(if (isAutomationActive) pulseAlpha else 1f)
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            maxLines = 1
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isAutomationActive) AmberSignal.copy(alpha = 0.2f) else accent.copy(alpha = 0.14f),
                            border = BorderStroke(
                                0.5.dp,
                                if (isAutomationActive) AmberSignal.copy(alpha = 0.55f) else accent.copy(alpha = 0.25f)
                            )
                        ) {
                            Text(
                                text = if (isAutomationActive) "LIVE" else badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.5.sp,
                                fontWeight = if (isAutomationActive) FontWeight.Bold else FontWeight.Medium,
                                color = if (isAutomationActive) AmberSignal else accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        SmallPaneAction(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back in $label",
                            enabled = state.canGoBack,
                            onClick = onGoBack,
                            tag = "back_${profileId.profileName}"
                        )
                        if (isExpanded) {
                            SmallPaneAction(
                                icon = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Forward in $label",
                                enabled = state.canGoForward,
                                onClick = onGoForward,
                                tag = "forward_${profileId.profileName}"
                            )
                        }
                        SmallPaneAction(
                            icon = Icons.Filled.Refresh,
                            contentDescription = "Reload $label",
                            enabled = true,
                            onClick = onReload,
                            tag = "reload_${profileId.profileName}"
                        )
                        SmallPaneAction(
                            icon = if (isExpanded) Icons.Filled.CloseFullscreen else Icons.Filled.OpenInFull,
                            contentDescription = if (isExpanded) "Exit full screen" else "Expand $label full screen",
                            enabled = true,
                            tint = accent,
                            onClick = onToggleExpand,
                            tag = "expand_${profileId.profileName}"
                        )
                    }
                }

                // Quick-launch AI pills & compact URL bar toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceContainer)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    QuickAiSite.entries.forEach { site ->
                        val active = state.currentUrl.contains(
                            site.url.removePrefix("https://").substringBefore("/"),
                            ignoreCase = true
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) accent.copy(alpha = 0.22f) else SurfaceContainerHigh,
                            border = BorderStroke(
                                1.dp,
                                if (active) accent.copy(alpha = 0.65f) else OutlineDark.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .clickable {
                                    showUrlBar = false
                                    onLoadQuickSite(site)
                                }
                                .testTag("quick_${profileId.profileName}_${site.name.lowercase()}")
                        ) {
                            Text(
                                text = site.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.5.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (showUrlBar) accent.copy(alpha = 0.22f) else SurfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (showUrlBar) accent.copy(alpha = 0.65f) else OutlineDark.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .clickable { showUrlBar = !showUrlBar }
                            .testTag("url_toggle_${profileId.profileName}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Language,
                                contentDescription = null,
                                tint = if (showUrlBar) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "URL",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = if (showUrlBar) FontWeight.Bold else FontWeight.Medium,
                                color = if (showUrlBar) accent else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SurfaceContainerHigh,
                        border = BorderStroke(1.dp, OutlineDark.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clickable { onRequestClearSession() }
                            .testTag("clear_session_${profileId.profileName}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = "Clear $label session",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "Reset",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Editable URL bar with smooth expand/collapse
                AnimatedVisibility(
                    visible = showUrlBar || isExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceContainerLowest)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(SurfaceContainer)
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (urlInput.isBlank()) {
                                Text(
                                    text = "https://...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                )
                            }
                            BasicTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.labelSmall.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(
                                    onGo = {
                                        focusManager.clearFocus()
                                        onNavigateUrl(urlInput)
                                        showUrlBar = false
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("url_input_${profileId.profileName}")
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = accent,
                            modifier = Modifier
                                .clickable {
                                    focusManager.clearFocus()
                                    onNavigateUrl(urlInput)
                                    showUrlBar = false
                                }
                                .testTag("url_go_${profileId.profileName}")
                        ) {
                            Text(
                                text = "Go",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = OnElectricCobalt,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Compact inline error & retry banner for network / HTTP failures
                val pageError = state.lastNetworkError ?: state.lastHttpError
                AnimatedVisibility(
                    visible = !pageError.isNullOrBlank(),
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CoralErrorContainer.copy(alpha = 0.85f))
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                            .testTag("error_banner_${profileId.profileName}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = CoralError,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = pageError.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = CoralError.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, CoralError.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .clickable {
                                    onClearPageError()
                                    onReload()
                                }
                                .testTag("retry_error_${profileId.profileName}")
                        ) {
                            Text(
                                text = "Retry",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = CoralError,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss error",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { onClearPageError() }
                                .testTag("dismiss_error_${profileId.profileName}")
                        )
                    }
                }

                if (state.isLoading) {
                    LinearProgressIndicator(
                        color = accent,
                        trackColor = SurfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    )
                } else {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = OutlineDark.copy(alpha = 0.45f)
                    )
                }
            }

            // Live isolated WebView surface (or clean manual recovery card if renderer crashed repeatedly)
            if (state.rendererNeedsManualRecovery) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(SurfaceContainerLowest)
                        .padding(16.dp)
                        .testTag("renderer_recovery_${profileId.profileName}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = AmberSignal,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "$label paused due to low memory",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Your cookies and session are safely saved. Tap below to restart this browser.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onManualRecoverRenderer,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = OnElectricCobalt
                        ),
                        modifier = Modifier.testTag("manual_recover_button_${profileId.profileName}")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Recover $label", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                key(recreationGeneration) {
                    AndroidView(
                        factory = { ctx ->
                            controller.attachWebView(profileId, ctx).also { wv ->
                                if (wv.url.isNullOrBlank()) {
                                    val targetUrl = controller.consumeInitialOrRecoveryUrl(profileId, initialUrl)
                                    wv.loadUrl(targetUrl)
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("webview_${profileId.profileName}")
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallPaneAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    tag: String,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (enabled) SurfaceContainerHigh.copy(alpha = 0.45f) else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = 0.28f),
            modifier = Modifier.size(15.dp)
        )
    }
}
