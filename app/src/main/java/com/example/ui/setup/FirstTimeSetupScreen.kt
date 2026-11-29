package com.example.ui.setup

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.isolation.EnvironmentInfo
import com.example.setup.PhoneReadinessStatus
import com.example.setup.PhoneSetupChecker
import com.example.setup.SetupStartSite
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.ElectricCobalt
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.EmeraldSuccessContainer
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.OnElectricCobalt
import com.example.ui.theme.OutlineDark
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerHigh
import com.example.ui.theme.SurfaceContainerLow
import com.example.ui.theme.SurfaceContainerLowest
import com.example.ui.theme.TealCyan
import com.example.workspace.SplitLayoutMode

@Composable
fun FirstTimeSetupScreen(
    isFirstLaunch: Boolean,
    environment: EnvironmentInfo?,
    keepScreenAwake: Boolean,
    splitLayoutMode: SplitLayoutMode,
    onKeepScreenAwakeChange: (Boolean) -> Unit,
    onSplitLayoutModeChange: (SplitLayoutMode) -> Unit,
    onCompleteSetup: (startUrlA: String?, startUrlB: String?) -> Unit,
    onSkipOrDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val multiProfileReady = environment?.multiProfileAvailable == true
    val webViewVersion = environment?.webViewVersion.orEmpty()

    var readiness by remember(multiProfileReady, webViewVersion) {
        mutableStateOf(
            PhoneSetupChecker.inspect(
                context = context,
                webViewMultiProfileReady = multiProfileReady,
                webViewVersion = webViewVersion
            )
        )
    }
    var notificationPromptedOnce by remember { mutableStateOf(false) }
    var selectedSiteA by remember { mutableStateOf(SetupStartSite.LAUNCHPAD) }
    var selectedSiteB by remember { mutableStateOf(SetupStartSite.LAUNCHPAD) }

    // Automatically re-check notification & battery status whenever user returns from Android Settings
    DisposableEffect(lifecycleOwner, multiProfileReady, webViewVersion) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                readiness = PhoneSetupChecker.inspect(
                    context = context,
                    webViewMultiProfileReady = multiProfileReady,
                    webViewVersion = webViewVersion
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        notificationPromptedOnce = true
        readiness = PhoneSetupChecker.inspect(
            context = context,
            webViewMultiProfileReady = multiProfileReady,
            webViewVersion = webViewVersion
        )
    }

    BackHandler(enabled = !isFirstLaunch) {
        onSkipOrDismiss()
    }

    val allCoreReady = !readiness.hasPendingRecommendations

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = ObsidianBackground,
        bottomBar = {
            SetupBottomActionBar(
                isFirstLaunch = isFirstLaunch,
                allCoreReady = allCoreReady,
                onPrimaryClick = {
                    if (isFirstLaunch) {
                        onCompleteSetup(selectedSiteA.url, selectedSiteB.url)
                    } else {
                        onSkipOrDismiss()
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            ElectricCobalt.copy(alpha = 0.09f),
                            ObsidianBackground,
                            ObsidianBackground
                        )
                    )
                ),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SetupTopHeader(
                    isFirstLaunch = isFirstLaunch,
                    readiness = readiness,
                    onSkipOrDismiss = onSkipOrDismiss
                )

                // Step 01: Tasker & Relay Notifications
                SetupChecklistCard(
                    stepNumber = "01",
                    icon = Icons.Filled.NotificationsActive,
                    iconTint = ElectricCobalt,
                    title = stringResource(R.string.setup_step_notifications_title),
                    description = stringResource(R.string.setup_step_notifications_desc),
                    statusText = stringResource(
                        if (readiness.notificationsAllowed) R.string.setup_status_ready
                        else R.string.setup_status_recommended
                    ),
                    isReady = readiness.notificationsAllowed,
                    testTag = "setup_card_notifications"
                ) {
                    if (!readiness.notificationsAllowed) {
                        Button(
                            onClick = {
                                if (readiness.needsRuntimeNotificationPermission && !notificationPromptedOnce) {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    PhoneSetupChecker.openAppNotificationSettings(context)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCobalt,
                                contentColor = OnElectricCobalt
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("setup_allow_notifications_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = stringResource(
                                    if (readiness.needsRuntimeNotificationPermission && !notificationPromptedOnce) {
                                        R.string.setup_action_allow_notifications
                                    } else {
                                        R.string.setup_action_notification_settings
                                    }
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Step 02: Unrestricted Background Battery (tailored to Samsung One UI, Xiaomi, OnePlus, Vivo, Honor, Pixel/AOSP)
                val batteryGuidance = remember { PhoneSetupChecker.currentBatteryGuidance() }
                SetupChecklistCard(
                    stepNumber = "02",
                    icon = Icons.Filled.BatteryChargingFull,
                    iconTint = AmberSignal,
                    title = stringResource(R.string.setup_step_battery_title),
                    description = "${stringResource(R.string.setup_step_battery_desc)} ${batteryGuidance.primarySteps}",
                    statusText = stringResource(
                        if (readiness.batteryUnrestricted) R.string.setup_status_unrestricted
                        else R.string.setup_status_recommended
                    ),
                    isReady = readiness.batteryUnrestricted,
                    testTag = "setup_card_battery"
                ) {
                    if (!batteryGuidance.extraTip.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SurfaceContainerHigh,
                            border = BorderStroke(1.dp, AmberSignal.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_oem_battery_tip")
                        ) {
                            Text(
                                text = "${batteryGuidance.oemLabel} tip: ${batteryGuidance.extraTip}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { PhoneSetupChecker.openBatterySettings(context) },
                        border = BorderStroke(
                            1.dp,
                            if (readiness.batteryUnrestricted) EmeraldSuccess.copy(alpha = 0.55f)
                            else AmberSignal.copy(alpha = 0.7f)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("setup_open_battery_settings_button")
                    ) {
                        Text(
                            text = stringResource(
                                if (readiness.batteryUnrestricted) R.string.setup_action_review_battery
                                else R.string.setup_action_battery_settings
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (readiness.batteryUnrestricted) EmeraldSuccess else AmberSignal
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = if (readiness.batteryUnrestricted) EmeraldSuccess else AmberSignal,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Step 03: Keep Screen Awake Toggle
                SetupChecklistCard(
                    stepNumber = "03",
                    icon = Icons.Filled.LightMode,
                    iconTint = TealCyan,
                    title = stringResource(R.string.setup_step_awake_title),
                    description = stringResource(R.string.setup_step_awake_desc),
                    statusText = stringResource(
                        if (keepScreenAwake) R.string.setup_status_enabled
                        else R.string.setup_status_optional
                    ),
                    isReady = keepScreenAwake,
                    testTag = "setup_card_keep_awake",
                    trailingHeader = {
                        Switch(
                            checked = keepScreenAwake,
                            onCheckedChange = onKeepScreenAwakeChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OnElectricCobalt,
                                checkedTrackColor = TealCyan,
                                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                uncheckedTrackColor = SurfaceContainerHigh
                            ),
                            modifier = Modifier.testTag("setup_keep_awake_switch")
                        )
                    }
                )

                // Step 04: Dual Browser Layout (Side by Side default, Top to Bottom mobile option)
                SetupChecklistCard(
                    stepNumber = "04",
                    icon = Icons.Filled.Splitscreen,
                    iconTint = ElectricCobalt,
                    title = stringResource(R.string.setup_step_layout_title),
                    description = stringResource(R.string.setup_step_layout_desc),
                    statusText = splitLayoutMode.label,
                    isReady = true,
                    testTag = "setup_card_split_layout"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SplitLayoutMode.entries.forEach { mode ->
                            val selected = splitLayoutMode == mode
                            val isStacked = mode == SplitLayoutMode.STACKED
                            val accent = if (isStacked) TealCyan else ElectricCobalt
                            val hintText = stringResource(
                                if (isStacked) R.string.setup_layout_top_to_bottom_hint
                                else R.string.setup_layout_side_by_side_hint
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) accent.copy(alpha = 0.18f) else SurfaceContainer,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) accent else OutlineDark.copy(alpha = 0.75f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onSplitLayoutModeChange(mode) }
                                    .testTag("setup_layout_${mode.storageKey}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Splitscreen,
                                        contentDescription = null,
                                        tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .rotate(if (isStacked) 0f else 90f)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) accent else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = hintText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Step 05: Starting AI Workspace Pair (first install only so revisiting never resets active tabs)
                if (isFirstLaunch) {
                    SetupChecklistCard(
                        stepNumber = "05",
                        icon = Icons.AutoMirrored.Filled.CompareArrows,
                        iconTint = ElectricCobalt,
                        title = stringResource(R.string.setup_step_pair_title),
                        description = stringResource(R.string.setup_step_pair_desc),
                        statusText = "${selectedSiteA.label} + ${selectedSiteB.label}",
                        isReady = true,
                        testTag = "setup_card_starting_pair"
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            StartSitePickerRow(
                                paneLabel = "Browser 1",
                                accent = ElectricCobalt,
                                selected = selectedSiteA,
                                onSelect = { selectedSiteA = it },
                                testTagPrefix = "setup_site_a"
                            )
                            StartSitePickerRow(
                                paneLabel = "Browser 2",
                                accent = TealCyan,
                                selected = selectedSiteB,
                                onSelect = { selectedSiteB = it },
                                testTagPrefix = "setup_site_b"
                            )
                        }
                    }
                }

                // Device Isolation & Local-First Readiness Summary
                DeviceEngineReadinessStrip(
                    readiness = readiness,
                    onUpdateWebView = { PhoneSetupChecker.openWebViewStorePage(context) }
                )

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun SetupTopHeader(
    isFirstLaunch: Boolean,
    readiness: PhoneReadinessStatus,
    onSkipOrDismiss: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SurfaceContainer,
                    border = BorderStroke(1.dp, OutlineDark)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(ElectricCobalt))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Box(Modifier.size(8.dp).clip(CircleShape).background(TealCyan))
                    }
                }
                Text(
                    text = stringResource(
                        if (isFirstLaunch) R.string.setup_header_badge
                        else R.string.setup_header_badge_revisit
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = ElectricCobalt
                )
            }

            if (isFirstLaunch) {
                TextButton(
                    onClick = onSkipOrDismiss,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("setup_skip_button")
                ) {
                    Text(
                        text = stringResource(R.string.setup_skip),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                IconButton(
                    onClick = onSkipOrDismiss,
                    modifier = Modifier.testTag("setup_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.setup_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.setup_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        Text(
            text = stringResource(R.string.setup_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Live readiness counter pill
        val readyAll = !readiness.hasPendingRecommendations
        val pillColor by animateColorAsState(
            targetValue = if (readyAll) EmeraldSuccessContainer else SurfaceContainer,
            label = "readinessPillBg"
        )
        val pillBorder by animateColorAsState(
            targetValue = if (readyAll) EmeraldSuccess.copy(alpha = 0.6f) else OutlineDark,
            label = "readinessPillBorder"
        )
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = pillColor,
            border = BorderStroke(1.dp, pillBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (readyAll) Icons.Filled.CheckCircle else Icons.Filled.VerifiedUser,
                    contentDescription = null,
                    tint = if (readyAll) EmeraldSuccess else ElectricCobalt,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (readyAll) {
                        "All ${readiness.totalCoreChecks} phone checks ready for uninterrupted work"
                    } else {
                        "${readiness.completedCoreChecks} of ${readiness.totalCoreChecks} phone checks ready"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (readyAll) EmeraldSuccess else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun SetupChecklistCard(
    stepNumber: String,
    icon: ImageVector,
    iconTint: Color,
    title: String,
    description: String,
    statusText: String,
    isReady: Boolean,
    testTag: String,
    trailingHeader: (@Composable () -> Unit)? = null,
    content: (@Composable () -> Unit)? = null
) {
    val borderColor = if (isReady) EmeraldSuccess.copy(alpha = 0.45f) else OutlineDark.copy(alpha = 0.9f)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceContainerLow,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isReady) EmeraldSuccessContainer else SurfaceContainerHigh,
                    border = BorderStroke(
                        1.dp,
                        if (isReady) EmeraldSuccess.copy(alpha = 0.45f) else iconTint.copy(alpha = 0.35f)
                    )
                ) {
                    Box(
                        modifier = Modifier.size(40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isReady && trailingHeader == null) Icons.Filled.CheckCircle else icon,
                            contentDescription = null,
                            tint = if (isReady && trailingHeader == null) EmeraldSuccess else iconTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stepNumber,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isReady) EmeraldSuccessContainer else AmberContainer
                        ) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isReady) EmeraldSuccess else AmberSignal,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (trailingHeader != null) {
                    trailingHeader()
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (content != null) {
                content()
            }
        }
    }
}

@Composable
private fun StartSitePickerRow(
    paneLabel: String,
    accent: Color,
    selected: SetupStartSite,
    onSelect: (SetupStartSite) -> Unit,
    testTagPrefix: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Text(
                text = paneLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = accent
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SetupStartSite.entries.forEach { site ->
                val isSelected = site == selected
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) accent.copy(alpha = 0.22f) else SurfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) accent else OutlineDark.copy(alpha = 0.75f)
                    ),
                    modifier = Modifier
                        .height(40.dp)
                        .clickable { onSelect(site) }
                        .testTag("${testTagPrefix}_${site.name.lowercase()}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = site.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceEngineReadinessStrip(
    readiness: PhoneReadinessStatus,
    onUpdateWebView: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SurfaceContainerLowest,
        border = BorderStroke(1.dp, OutlineDark.copy(alpha = 0.75f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (readiness.webViewMultiProfileReady) Icons.Filled.Security else Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = if (readiness.webViewMultiProfileReady) EmeraldSuccess else AmberSignal,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (readiness.webViewMultiProfileReady) {
                            "Isolated Multi-Profile Engine Ready"
                        } else {
                            "Android WebView Update Recommended"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (readiness.webViewMultiProfileReady) EmeraldSuccess else AmberSignal
                    )
                    Text(
                        text = "Android WebView ${readiness.webViewVersion}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!readiness.webViewMultiProfileReady) {
                    TextButton(
                        onClick = onUpdateWebView,
                        modifier = Modifier.testTag("setup_update_webview_button")
                    ) {
                        Text("Update", color = AmberSignal, fontWeight = FontWeight.Bold)
                    }
                }
            }

            HorizontalDivider(color = OutlineDark.copy(alpha = 0.45f))

            Text(
                text = stringResource(R.string.setup_local_privacy_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SetupBottomActionBar(
    isFirstLaunch: Boolean,
    allCoreReady: Boolean,
    onPrimaryClick: () -> Unit
) {
    Surface(
        color = SurfaceContainerLowest,
        border = BorderStroke(1.dp, OutlineDark.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Button(
                onClick = onPrimaryClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (allCoreReady) EmeraldSuccess else ElectricCobalt,
                    contentColor = OnElectricCobalt
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .height(52.dp)
                    .testTag("setup_continue_button")
            ) {
                Text(
                    text = stringResource(
                        when {
                            !isFirstLaunch -> R.string.setup_done_button
                            allCoreReady -> R.string.setup_start_working_button
                            else -> R.string.setup_continue_button
                        }
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.size(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (isFirstLaunch) {
                Text(
                    text = stringResource(R.string.setup_footer_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
