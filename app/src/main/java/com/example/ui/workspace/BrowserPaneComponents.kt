package com.example.ui.workspace

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.draw.clip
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
import com.example.ui.theme.ElectricCobalt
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
    onSplitDragDelta: (Float) -> Unit,
    onSplitReset: () -> Unit,
    onToggleExpand: (ProfileId) -> Unit,
    onNavigateUrl: (ProfileId, String) -> Unit,
    onLoadQuickSite: (ProfileId, QuickAiSite) -> Unit,
    onGoBack: (ProfileId) -> Unit,
    onGoForward: (ProfileId) -> Unit,
    onReload: (ProfileId) -> Unit,
    onRequestClearSession: (ProfileId) -> Unit,
    modifier: Modifier = Modifier
) {
    // Stagger WebView creation after the first Compose frame settles so dual Chromium engines
    // never collide with Activity surface initialization on cold start.
    var mountBrowserA by remember { mutableStateOf(false) }
    var mountBrowserB by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(180L)
        mountBrowserA = true
        delay(480L)
        mountBrowserB = true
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
                    initialUrl = IsolationTestHtml.LAUNCHPAD_URL_A,
                    controller = controller,
                    state = browserA,
                    recreationGeneration = genA,
                    isExpanded = expandedBrowser == ProfileId.PROFILE_A,
                    isHidden = expandedBrowser == ProfileId.PROFILE_B,
                    onToggleExpand = { onToggleExpand(ProfileId.PROFILE_A) },
                    onNavigateUrl = { onNavigateUrl(ProfileId.PROFILE_A, it) },
                    onLoadQuickSite = { onLoadQuickSite(ProfileId.PROFILE_A, it) },
                    onGoBack = { onGoBack(ProfileId.PROFILE_A) },
                    onGoForward = { onGoForward(ProfileId.PROFILE_A) },
                    onReload = { onReload(ProfileId.PROFILE_A) },
                    onRequestClearSession = { onRequestClearSession(ProfileId.PROFILE_A) },
                    modifier = paneAModifier
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceContainerLow,
                    border = BorderStroke(1.dp, ElectricCobalt.copy(alpha = 0.35f)),
                    modifier = paneAModifier
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Initializing Profile 1...",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCobalt
                        )
                    }
                }
            }

            // Draggable vertical splitter between Browser 1 and Browser 2 in split mode
            if (expandedBrowser == null) {
                Box(
                    modifier = Modifier
                        .width(14.dp)
                        .fillMaxHeight()
                        .pointerInput(totalWidthPx) {
                            detectHorizontalDragGestures { change, dragAmount ->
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
                            .width(4.dp)
                            .height(42.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(OutlineDark)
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
                    initialUrl = IsolationTestHtml.LAUNCHPAD_URL_B,
                    controller = controller,
                    state = browserB,
                    recreationGeneration = genB,
                    isExpanded = expandedBrowser == ProfileId.PROFILE_B,
                    isHidden = expandedBrowser == ProfileId.PROFILE_A,
                    onToggleExpand = { onToggleExpand(ProfileId.PROFILE_B) },
                    onNavigateUrl = { onNavigateUrl(ProfileId.PROFILE_B, it) },
                    onLoadQuickSite = { onLoadQuickSite(ProfileId.PROFILE_B, it) },
                    onGoBack = { onGoBack(ProfileId.PROFILE_B) },
                    onGoForward = { onGoForward(ProfileId.PROFILE_B) },
                    onReload = { onReload(ProfileId.PROFILE_B) },
                    onRequestClearSession = { onRequestClearSession(ProfileId.PROFILE_B) },
                    modifier = paneBModifier
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceContainerLow,
                    border = BorderStroke(1.dp, TealCyan.copy(alpha = 0.35f)),
                    modifier = paneBModifier
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Initializing Profile 2...",
                            style = MaterialTheme.typography.labelSmall,
                            color = TealCyan
                        )
                    }
                }
            }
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
    onToggleExpand: () -> Unit,
    onNavigateUrl: (String) -> Unit,
    onLoadQuickSite: (QuickAiSite) -> Unit,
    onGoBack: () -> Unit,
    onGoForward: () -> Unit,
    onReload: () -> Unit,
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

    Surface(
        shape = RoundedCornerShape(if (isExpanded) 8.dp else 12.dp),
        color = SurfaceContainerLowest,
        border = BorderStroke(1.dp, accent.copy(alpha = if (isExpanded) 0.7f else 0.45f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!isHidden) {
                // Header strip: tap header to toggle Full-Screen!
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceContainerLow)
                        .clickable(onClick = onToggleExpand)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .testTag("browser_header_${profileId.profileName}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(accent)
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
                            color = accent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = accent,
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
                            border = if (active) BorderStroke(1.dp, accent.copy(alpha = 0.6f)) else null,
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
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (showUrlBar) accent.copy(alpha = 0.22f) else SurfaceContainerHigh,
                        modifier = Modifier
                            .clickable { showUrlBar = !showUrlBar }
                            .testTag("url_toggle_${profileId.profileName}")
                    ) {
                        Text(
                            text = "URL",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = if (showUrlBar) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SurfaceContainerHigh,
                        modifier = Modifier
                            .clickable { onRequestClearSession() }
                            .testTag("clear_session_${profileId.profileName}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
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

                // Editable URL bar (visible when toggled or in full-screen)
                if (showUrlBar || isExpanded) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceContainerLowest)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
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
                                .weight(1f)
                                .background(SurfaceContainer, RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("url_input_${profileId.profileName}")
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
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
                                color = Color(0xFF051937),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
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
                }
            }

            // Live isolated WebView surface
            key(recreationGeneration) {
                AndroidView(
                    factory = { ctx ->
                        controller.attachWebView(profileId, ctx).also { wv ->
                            if (wv.url.isNullOrBlank()) {
                                wv.loadUrl(initialUrl)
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
            .clip(RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = 0.3f),
            modifier = Modifier.size(16.dp)
        )
    }
}
