package com.example.isolation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CoralError
import com.example.ui.theme.CoralErrorContainer
import com.example.ui.theme.ElectricCobalt
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.EmeraldSuccessContainer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutlineDark
import com.example.ui.theme.SurfaceContainerHigh
import com.example.ui.theme.SurfaceContainerLow
import com.example.ui.theme.TealCyan

@Composable
fun AutomationDiagnosticDashboardList(
    uiState: IsolationUiState,
    onProbeBoth: () -> Unit,
    onExtract: (ProfileId) -> Unit,
    onDraftChange: (String) -> Unit,
    onDeliverDraft: (ProfileId, Boolean) -> Unit,
    onTransfer: (ProfileId, ProfileId, Boolean) -> Unit,
    onTargetChange: (ProfileId) -> Unit,
    onPromptChange: (String) -> Unit,
    onMarkerChange: (String) -> Unit,
    onMaxChange: (Int) -> Unit,
    onStartContinuation: () -> Unit,
    onStopContinuation: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        item(key = "dom_probe_card") {
            DomTelemetryCard(
                probeA = uiState.domProbeA,
                probeB = uiState.domProbeB,
                isProbing = uiState.isProbingDom,
                onProbeBoth = onProbeBoth
            )
        }

        item(key = "context_bridge_card") {
            ContextBridgeCard(
                draft = uiState.bridgeDraft,
                onDraftChange = onDraftChange,
                onExtract = onExtract,
                onDeliverDraft = onDeliverDraft,
                onTransfer = onTransfer
            )
        }

        item(key = "continuation_card") {
            AutoContinuationCard(
                state = uiState.continuation,
                onTargetChange = onTargetChange,
                onPromptChange = onPromptChange,
                onMarkerChange = onMarkerChange,
                onMaxChange = onMaxChange,
                onStart = onStartContinuation,
                onStop = onStopContinuation
            )
        }

        item(key = "automation_results_card") {
            AutomationResultsCard(results = uiState.automationResults)
        }
    }
}

@Composable
private fun DomTelemetryCard(
    probeA: DomProbeSnapshot?,
    probeB: DomProbeSnapshot?,
    isProbing: Boolean,
    onProbeBoth: () -> Unit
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
            Text(
                text = "TEST 3: LIVE DOM TELEMETRY (GEMINI / CHATGPT / CLAUDE)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            DomPaneRow(label = "Browser A", accent = ElectricCobalt, probe = probeA)
            HorizontalDivider(color = OutlineDark.copy(alpha = 0.6f))
            DomPaneRow(label = "Browser B", accent = TealCyan, probe = probeB)

            Button(
                onClick = onProbeBoth,
                enabled = !isProbing,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCobalt,
                    contentColor = Color(0xFF051937)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("probe_dom_both_button")
            ) {
                if (isProbing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF051937)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Probing DOM (A & B)...")
                } else {
                    Icon(Icons.Default.FindInPage, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Probe DOM (A & B)", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DomPaneRow(
    label: String,
    accent: Color,
    probe: DomProbeSnapshot?
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, style = MaterialTheme.typography.titleSmall, color = accent)
            Text(
                text = probe?.adapter?.displayName ?: "Not probed",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (probe == null) {
            Text(
                text = "Open an AI chat in Tab 2, then tap Probe DOM.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (probe.probeError != null) {
            Text(
                text = "Error: ${probe.probeError}",
                style = MaterialTheme.typography.labelSmall,
                color = CoralError
            )
        } else {
            Text(
                text = "Input=${probe.inputDetected} | Send=${probe.sendButtonEnabled} | StopBtn=${probe.stopButtonVisible} | Msgs=${probe.messageCount}",
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (probe.latestResponseText.isNotBlank()) {
                Text(
                    text = "Latest (${probe.latestResponseLength}ch): ${probe.latestResponseText.take(90)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldSuccess,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ContextBridgeCard(
    draft: String,
    onDraftChange: (String) -> Unit,
    onExtract: (ProfileId) -> Unit,
    onDeliverDraft: (ProfileId, Boolean) -> Unit,
    onTransfer: (ProfileId, ProfileId, Boolean) -> Unit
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.SwapHoriz,
                    contentDescription = null,
                    tint = TealCyan,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "CONTEXT BRIDGE (EXTRACT / INSERT / TRANSFER)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onExtract(ProfileId.PROFILE_A) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("extract_a_button")
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Extract A", color = ElectricCobalt)
                }
                OutlinedButton(
                    onClick = { onExtract(ProfileId.PROFILE_B) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("extract_b_button")
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Extract B", color = TealCyan)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onTransfer(ProfileId.PROFILE_A, ProfileId.PROFILE_B, true) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("bridge_a_to_b_button")
                ) {
                    Text("Bridge A → B", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = { onTransfer(ProfileId.PROFILE_B, ProfileId.PROFILE_A, true) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("bridge_b_to_a_button")
                ) {
                    Text("Bridge B → A", style = MaterialTheme.typography.labelLarge)
                }
            }

            OutlinedTextField(
                value = draft,
                onValueChange = onDraftChange,
                label = { Text("Bridge Draft / Custom Prompt") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bridge_draft_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onDeliverDraft(ProfileId.PROFILE_A, false) },
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("insert_only_a_button")
                ) {
                    Text("Insert A", color = ElectricCobalt, style = MaterialTheme.typography.labelMedium)
                }
                Button(
                    onClick = { onDeliverDraft(ProfileId.PROFILE_A, true) },
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCobalt, contentColor = Color(0xFF051937)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("send_to_a_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Send A", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { onDeliverDraft(ProfileId.PROFILE_B, false) },
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("insert_only_b_button")
                ) {
                    Text("Insert B", color = TealCyan, style = MaterialTheme.typography.labelMedium)
                }
                Button(
                    onClick = { onDeliverDraft(ProfileId.PROFILE_B, true) },
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TealCyan, contentColor = Color(0xFF042623)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("send_to_b_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Send B", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AutoContinuationCard(
    state: ContinuationState,
    onTargetChange: (ProfileId) -> Unit,
    onPromptChange: (String) -> Unit,
    onMarkerChange: (String) -> Unit,
    onMaxChange: (Int) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceContainerLow),
        border = BorderStroke(1.dp, if (state.isRunning) AmberSignal else OutlineDark),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Autorenew,
                        contentDescription = null,
                        tint = AmberSignal,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "AUTO-CONTINUATION TASKER",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${state.generationStatus.displayText} (${state.continuationsSent}/${state.maxContinuations})",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.isRunning) AmberSignal else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onTargetChange(ProfileId.PROFILE_A) },
                    enabled = !state.isRunning,
                    border = BorderStroke(
                        1.dp,
                        if (state.targetProfile == ProfileId.PROFILE_A) ElectricCobalt else OutlineDark
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("target_a_button")
                ) {
                    Text("Target: Browser A", color = ElectricCobalt)
                }
                OutlinedButton(
                    onClick = { onTargetChange(ProfileId.PROFILE_B) },
                    enabled = !state.isRunning,
                    border = BorderStroke(
                        1.dp,
                        if (state.targetProfile == ProfileId.PROFILE_B) TealCyan else OutlineDark
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("target_b_button")
                ) {
                    Text("Target: Browser B", color = TealCyan)
                }
            }

            OutlinedTextField(
                value = state.continuationPrompt,
                onValueChange = onPromptChange,
                enabled = !state.isRunning,
                label = { Text("Continuation Prompt") },
                singleLine = false,
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("continuation_prompt_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.completionMarker,
                    onValueChange = onMarkerChange,
                    enabled = !state.isRunning,
                    label = { Text("Stop Marker") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("completion_marker_input")
                )
                listOf(1, 3, 5).forEach { cap ->
                    OutlinedButton(
                        onClick = { onMaxChange(cap) },
                        enabled = !state.isRunning,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (state.maxContinuations == cap) AmberSignal else OutlineDark
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("max_cap_$cap")
                    ) {
                        Text("×$cap", color = if (state.maxContinuations == cap) AmberSignal else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            Text(
                text = state.statusDetail,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = if (state.stopReason != null) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (state.isRunning) {
                Button(
                    onClick = onStop,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoralError,
                        contentColor = Color(0xFF3B0609)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("stop_continuation_button")
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("STOP AUTO-CONTINUATION", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = onStart,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberSignal,
                        contentColor = Color(0xFF271500)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("start_continuation_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Start Auto-Continuation Monitor", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AutomationResultsCard(results: AutomationResultsTable) {
    val rows = listOf(
        "Detect chat input" to results.detectChatInput,
        "Read visible response" to results.readVisibleResponse,
        "Detect generation/loading" to results.detectGenerationState,
        "Detect response stopped" to results.detectResponseStopped,
        "Insert text into input" to results.insertText,
        "Send message" to results.sendMessage,
        "Verify message delivery" to results.verifyDelivery,
        "Bridge transfer A ↔ B" to results.bridgeTransfer,
        "Auto-continuation loop" to results.autoContinuation
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceContainerLow),
        border = BorderStroke(1.dp, OutlineDark),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("automation_results_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Text(
                text = "TEST 3 AUTOMATION RESULTS",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            rows.forEachIndexed { idx, (label, outcome) ->
                if (idx > 0) {
                    HorizontalDivider(
                        color = OutlineDark.copy(alpha = 0.6f),
                        modifier = Modifier.padding(vertical = 5.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    AutoOutcomePill(outcome = outcome)
                }
            }
        }
    }
}

@Composable
private fun AutoOutcomePill(outcome: TestOutcome) {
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
