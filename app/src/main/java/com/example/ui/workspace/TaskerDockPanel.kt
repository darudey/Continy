package com.example.ui.workspace

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TaskRunStatus
import com.example.engine.RelayWorkflowTemplate
import com.example.engine.TaskerMode
import com.example.isolation.ProfileId
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CoralError
import com.example.ui.theme.CoralErrorContainer
import com.example.ui.theme.ElectricCobalt
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.EmeraldSuccessContainer
import com.example.ui.theme.OnAmberSignal
import com.example.ui.theme.OnCoralError
import com.example.ui.theme.OutlineDark
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerHigh
import com.example.ui.theme.SurfaceContainerLowest
import com.example.ui.theme.TealCyan
import com.example.workspace.TaskerLiveState

@Composable
fun TaskerDockPanel(
    tasker: TaskerLiveState,
    onSelectMode: (TaskerMode) -> Unit,
    onSelectTarget: (ProfileId) -> Unit,
    onApplyRelayTemplate: (RelayWorkflowTemplate) -> Unit,
    onRelayPrefixAToBChange: (String) -> Unit,
    onRelayPrefixBToAChange: (String) -> Unit,
    onPromptChange: (String) -> Unit,
    onMarkerChange: (String) -> Unit,
    onMaxBatchesChange: (Int) -> Unit,
    onStabilityChange: (Long) -> Unit,
    onTogglePauseOnQuestion: () -> Unit,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit
) {
    val isRelay = tasker.mode == TaskerMode.AUTO_RELAY
    val pulseTransition = rememberInfiniteTransition(label = "taskerPulse")
    val livePulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "taskerLivePulseAlpha"
    )
    val (badgeBg, badgeFg) = when (tasker.runStatus) {
        TaskRunStatus.RUNNING -> AmberContainer to AmberSignal
        TaskRunStatus.WAITING_FOR_USER -> AmberContainer to AmberSignal
        TaskRunStatus.COMPLETED -> EmeraldSuccessContainer to EmeraldSuccess
        TaskRunStatus.PAUSED -> SurfaceContainerHigh to ElectricCobalt
        TaskRunStatus.STOPPED -> SurfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Mode Switcher: Recessed Segmented Control (Auto-Continue vs Auto-Relay 1⇄2)
        Surface(
            shape = RoundedCornerShape(13.dp),
            color = SurfaceContainerLowest,
            border = BorderStroke(1.dp, OutlineDark.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TaskerModePill(
                    label = TaskerMode.AUTO_CONTINUE.label,
                    icon = Icons.Filled.Autorenew,
                    selected = !isRelay,
                    accent = AmberSignal,
                    enabled = !tasker.isRunning,
                    onClick = { onSelectMode(TaskerMode.AUTO_CONTINUE) },
                    modifier = Modifier.weight(1f),
                    tag = "tasker_mode_auto_continue"
                )
                TaskerModePill(
                    label = TaskerMode.AUTO_RELAY.label,
                    icon = Icons.AutoMirrored.Filled.CompareArrows,
                    selected = isRelay,
                    accent = TealCyan,
                    enabled = !tasker.isRunning,
                    onClick = { onSelectMode(TaskerMode.AUTO_RELAY) },
                    modifier = Modifier.weight(1f),
                    tag = "tasker_mode_auto_relay"
                )
            }
        }

        // Live FSM Status Banner (+ Relay Visual Pipeline when in Auto-Relay mode)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = SurfaceContainerLowest,
            border = BorderStroke(
                1.dp,
                when {
                    tasker.isRunning && isRelay -> TealCyan.copy(alpha = 0.72f)
                    tasker.isRunning -> AmberSignal.copy(alpha = 0.68f)
                    else -> OutlineDark
                }
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                when {
                                    tasker.isRunning && isRelay -> TealCyan.copy(alpha = 0.12f)
                                    tasker.isRunning -> AmberSignal.copy(alpha = 0.12f)
                                    else -> Color.Transparent
                                },
                                Color.Transparent
                            )
                        )
                    )
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = badgeBg
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            if (tasker.isRunning) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(badgeFg)
                                        .alpha(livePulseAlpha)
                                )
                            }
                            Text(
                                text = "${tasker.runStatus.name.replace('_', ' ')} • ${tasker.generationStatus.displayText}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = badgeFg
                            )
                        }
                    }
                    Text(
                        text = if (isRelay) "Turns: ${tasker.batchesSent} / ${tasker.maxBatches}"
                        else "Batches: ${tasker.batchesSent} / ${tasker.maxBatches}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (isRelay) {
                    RelayPipelineBar(
                        activeSpeaker = tasker.relayActiveSpeaker,
                        isRunning = tasker.isRunning,
                        pulseAlpha = livePulseAlpha
                    )
                }

                Text(
                    text = tasker.statusDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (isRelay && tasker.lastRelayPreview.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SurfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = tasker.lastRelayPreview,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Target / Start-From Selector + Safety Cap Stepper (adaptive so narrow phones never squeeze labels or tap targets)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isNarrow = maxWidth < 420.dp
            if (isNarrow) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TargetSelectorChip(
                            label = if (isRelay) "Start 1 → 2" else "Browser 1",
                            selected = tasker.targetProfile == ProfileId.PROFILE_A,
                            accent = ElectricCobalt,
                            enabled = !tasker.isRunning,
                            onClick = { onSelectTarget(ProfileId.PROFILE_A) },
                            modifier = Modifier.weight(1f),
                            tag = "tasker_target_b1"
                        )
                        TargetSelectorChip(
                            label = if (isRelay) "Start 2 → 1" else "Browser 2",
                            selected = tasker.targetProfile == ProfileId.PROFILE_B,
                            accent = TealCyan,
                            enabled = !tasker.isRunning,
                            onClick = { onSelectTarget(ProfileId.PROFILE_B) },
                            modifier = Modifier.weight(1f),
                            tag = "tasker_target_b2"
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SurfaceContainer,
                        border = BorderStroke(1.dp, OutlineDark),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (isRelay) "Safety Limit (Max Turns)" else "Safety Limit (Max Batches)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            SafetyCapStepperControls(
                                isRelay = isRelay,
                                maxBatches = tasker.maxBatches,
                                enabled = !tasker.isRunning,
                                onMaxBatchesChange = onMaxBatchesChange
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TargetSelectorChip(
                        label = if (isRelay) "Start 1 → 2" else "Browser 1",
                        selected = tasker.targetProfile == ProfileId.PROFILE_A,
                        accent = ElectricCobalt,
                        enabled = !tasker.isRunning,
                        onClick = { onSelectTarget(ProfileId.PROFILE_A) },
                        modifier = Modifier.weight(1f),
                        tag = "tasker_target_b1"
                    )
                    TargetSelectorChip(
                        label = if (isRelay) "Start 2 → 1" else "Browser 2",
                        selected = tasker.targetProfile == ProfileId.PROFILE_B,
                        accent = TealCyan,
                        enabled = !tasker.isRunning,
                        onClick = { onSelectTarget(ProfileId.PROFILE_B) },
                        modifier = Modifier.weight(1f),
                        tag = "tasker_target_b2"
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SurfaceContainer,
                        border = BorderStroke(1.dp, OutlineDark)
                    ) {
                        SafetyCapStepperControls(
                            isRelay = isRelay,
                            maxBatches = tasker.maxBatches,
                            enabled = !tasker.isRunning,
                            onMaxBatchesChange = onMaxBatchesChange,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        }

        AnimatedContent(
            targetState = isRelay,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
            label = "taskerModeForm"
        ) { relayMode ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (relayMode) {
                    // Quick Relay Workflow Templates
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RelayWorkflowTemplate.entries.forEach { template ->
                            val selected = tasker.selectedRelayTemplate == template
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) TealCyan.copy(alpha = 0.2f) else SurfaceContainer,
                                border = BorderStroke(1.dp, if (selected) TealCyan else OutlineDark),
                                modifier = Modifier
                                    .clickable(enabled = !tasker.isRunning) { onApplyRelayTemplate(template) }
                                    .testTag("relay_template_${template.name.lowercase()}")
                            ) {
                                Text(
                                    text = template.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) TealCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    // Directional Relay Instructions
                    OutlinedTextField(
                        value = tasker.relayPrefixAToB,
                        onValueChange = onRelayPrefixAToBChange,
                        enabled = !tasker.isRunning,
                        label = {
                            Text(
                                text = "Browser 1 → Browser 2 Instruction (optional)",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        placeholder = {
                            Text(
                                text = "Leave blank to forward raw reply from Browser 1",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        minLines = 1,
                        maxLines = 2,
                        textStyle = MaterialTheme.typography.bodySmall,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceContainerLowest,
                            unfocusedContainerColor = SurfaceContainerLowest,
                            focusedBorderColor = ElectricCobalt,
                            unfocusedBorderColor = OutlineDark
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("relay_prefix_a_to_b_input")
                    )

                    OutlinedTextField(
                        value = tasker.relayPrefixBToA,
                        onValueChange = onRelayPrefixBToAChange,
                        enabled = !tasker.isRunning,
                        label = {
                            Text(
                                text = "Browser 2 → Browser 1 Instruction (optional)",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        placeholder = {
                            Text(
                                text = "Leave blank to forward raw reply from Browser 2",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        minLines = 1,
                        maxLines = 2,
                        textStyle = MaterialTheme.typography.bodySmall,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceContainerLowest,
                            unfocusedContainerColor = SurfaceContainerLowest,
                            focusedBorderColor = TealCyan,
                            unfocusedBorderColor = OutlineDark
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("relay_prefix_b_to_a_input")
                    )
                } else {
                    // Single-Browser Auto-Continuation Prompt
                    OutlinedTextField(
                        value = tasker.continuationPrompt,
                        onValueChange = onPromptChange,
                        enabled = !tasker.isRunning,
                        label = { Text("Auto-Continuation Prompt", style = MaterialTheme.typography.labelSmall) },
                        minLines = 2,
                        maxLines = 3,
                        textStyle = MaterialTheme.typography.bodySmall,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceContainerLowest,
                            unfocusedContainerColor = SurfaceContainerLowest,
                            focusedBorderColor = AmberSignal,
                            unfocusedBorderColor = OutlineDark
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tasker_prompt_input")
                    )
                }
            }
        }

        // Completion Marker + Pause-on-Question Safety Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = tasker.completionMarker,
                onValueChange = onMarkerChange,
                enabled = !tasker.isRunning,
                singleLine = true,
                label = { Text("Stop Marker", style = MaterialTheme.typography.labelSmall) },
                textStyle = MaterialTheme.typography.bodySmall,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceContainerLowest,
                    unfocusedContainerColor = SurfaceContainerLowest,
                    focusedBorderColor = EmeraldSuccess,
                    unfocusedBorderColor = OutlineDark
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("tasker_marker_input")
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SurfaceContainer,
                border = BorderStroke(1.dp, OutlineDark)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Pause on ?",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(
                        checked = tasker.pauseOnQuestion,
                        onCheckedChange = { onTogglePauseOnQuestion() },
                        enabled = !tasker.isRunning,
                        colors = SwitchDefaults.colors(checkedThumbColor = AmberSignal),
                        modifier = Modifier.testTag("tasker_pause_question_switch")
                    )
                }
            }
        }

        // Stability Window Selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Stability wait:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            listOf(2500L to "2.5s", 3500L to "3.5s", 5000L to "5.0s").forEach { (ms, text) ->
                val active = tasker.stabilityWindowMs == ms
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) AmberContainer else SurfaceContainer,
                    border = BorderStroke(1.dp, if (active) AmberSignal else OutlineDark),
                    modifier = Modifier
                        .clickable(enabled = !tasker.isRunning) { onStabilityChange(ms) }
                        .testTag("stability_${ms}")
                ) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) AmberSignal else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Primary Start / Pause / Emergency STOP Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!tasker.isRunning) {
                val isResumable = tasker.runStatus in setOf(TaskRunStatus.PAUSED, TaskRunStatus.WAITING_FOR_USER)
                val primaryColor = if (isRelay) TealCyan else AmberSignal
                val primaryContent = if (isRelay) Color(0xFF041C1F) else OnAmberSignal
                Button(
                    onClick = onStartOrResume,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = primaryColor,
                        contentColor = primaryContent
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("tasker_start_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(
                        text = when {
                            isResumable && isRelay -> "Resume Relay"
                            isResumable -> "Resume Tasker"
                            isRelay -> "Start Auto-Relay"
                            else -> "Start Tasker"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Button(
                    onClick = onPause,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCobalt,
                        contentColor = Color(0xFF051937)
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .testTag("tasker_pause_button")
                ) {
                    Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(
                        text = "Pause",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Button(
                onClick = onStop,
                enabled = tasker.isRunning || tasker.activeTaskId != null,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CoralError,
                    contentColor = OnCoralError,
                    disabledContainerColor = CoralErrorContainer.copy(alpha = 0.35f),
                    disabledContentColor = CoralError.copy(alpha = 0.4f)
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(0.9f)
                    .height(48.dp)
                    .testTag("tasker_stop_button")
            ) {
                Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(4.dp))
                Text(
                    text = "STOP",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun TaskerModePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (selected) accent.copy(alpha = 0.18f) else Color.Transparent,
        border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.72f) else Color.Transparent),
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RelayPipelineBar(
    activeSpeaker: ProfileId,
    isRunning: Boolean,
    pulseAlpha: Float
) {
    val isB1Speaking = activeSpeaker == ProfileId.PROFILE_A
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("relay_pipeline_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RelayNodeChip(
            label = "Browser 1",
            accent = ElectricCobalt,
            active = isB1Speaking,
            isRunning = isRunning,
            pulseAlpha = pulseAlpha,
            modifier = Modifier.weight(1f)
        )
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = SurfaceContainerHigh,
            border = BorderStroke(1.dp, if (isRunning) AmberSignal.copy(alpha = 0.65f) else OutlineDark)
        ) {
            Icon(
                imageVector = if (isB1Speaking) {
                    Icons.AutoMirrored.Filled.ArrowForward
                } else {
                    Icons.AutoMirrored.Filled.ArrowBack
                },
                contentDescription = if (isB1Speaking) "Relaying Browser 1 to Browser 2" else "Relaying Browser 2 to Browser 1",
                tint = if (isRunning) AmberSignal else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .size(14.dp)
            )
        }
        RelayNodeChip(
            label = "Browser 2",
            accent = TealCyan,
            active = !isB1Speaking,
            isRunning = isRunning,
            pulseAlpha = pulseAlpha,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun RelayNodeChip(
    label: String,
    accent: Color,
    active: Boolean,
    isRunning: Boolean,
    pulseAlpha: Float,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (active) accent.copy(alpha = if (isRunning) 0.24f else 0.14f) else SurfaceContainer,
        border = BorderStroke(1.dp, if (active) accent else OutlineDark),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
                    .alpha(if (active && isRunning) pulseAlpha else 1f)
            )
            Text(
                text = if (active && isRunning) "$label • Live" else label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SafetyCapStepperControls(
    isRelay: Boolean,
    maxBatches: Int,
    enabled: Boolean,
    onMaxBatchesChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = enabled && maxBatches > 1) {
                    onMaxBatchesChange(maxBatches - 1)
                }
                .testTag("tasker_max_minus")
        ) {
            Icon(
                imageVector = Icons.Filled.Remove,
                contentDescription = if (isRelay) "Decrease max turns" else "Decrease max batches",
                tint = if (enabled && maxBatches > 1) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                },
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = if (isRelay) "$maxBatches Turns" else "Max $maxBatches",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = enabled && maxBatches < 20) {
                    onMaxBatchesChange(maxBatches + 1)
                }
                .testTag("tasker_max_plus")
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = if (isRelay) "Increase max turns" else "Increase max batches",
                tint = if (enabled && maxBatches < 20) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                },
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun TargetSelectorChip(
    label: String,
    selected: Boolean,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accent.copy(alpha = 0.2f) else SurfaceContainer,
        border = BorderStroke(1.dp, if (selected) accent else OutlineDark),
        modifier = modifier
            .height(42.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
