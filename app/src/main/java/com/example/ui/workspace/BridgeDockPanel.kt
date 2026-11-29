package com.example.ui.workspace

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.example.data.local.LocalPresetEntity
import com.example.data.local.PresetCategory
import com.example.isolation.ProfileId
import com.example.ui.theme.ElectricCobalt
import com.example.ui.theme.OnElectricCobalt
import com.example.ui.theme.OnTealCyan
import com.example.ui.theme.OutlineDark
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerHigh
import com.example.ui.theme.SurfaceContainerLowest
import com.example.ui.theme.TealCyan

@Composable
fun BridgeDockPanel(
    bridgeDraft: String,
    presets: List<LocalPresetEntity>,
    selectedPrefixId: String?,
    isBusy: Boolean,
    onDraftChange: (String) -> Unit,
    onSelectPrefix: (String?) -> Unit,
    onExtract: (ProfileId) -> Unit,
    onBridgeOneTap: (ProfileId, ProfileId, Boolean) -> Unit,
    onSendDraft: (ProfileId, Boolean) -> Unit
) {
    val bridgePresets = presets.filter { it.category == PresetCategory.BRIDGE.name }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Primary One-Tap Context Bridge Hero Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onBridgeOneTap(ProfileId.PROFILE_A, ProfileId.PROFILE_B, true) },
                enabled = !isBusy,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCobalt,
                    contentColor = OnElectricCobalt,
                    disabledContainerColor = ElectricCobalt.copy(alpha = 0.45f)
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("bridge_1_to_2_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        color = OnElectricCobalt,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Text(
                        text = "Bridge 1",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(
                        text = "2",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            Button(
                onClick = { onBridgeOneTap(ProfileId.PROFILE_B, ProfileId.PROFILE_A, true) },
                enabled = !isBusy,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TealCyan,
                    contentColor = OnTealCyan,
                    disabledContainerColor = TealCyan.copy(alpha = 0.45f)
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("bridge_2_to_1_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        color = OnTealCyan,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Text(
                        text = "Bridge 2",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(
                        text = "1",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        // Optional Bridge Prefix Template Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Prefix:",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TemplateChip(
                label = "Raw Copy",
                selected = selectedPrefixId == null,
                accent = ElectricCobalt,
                onClick = { onSelectPrefix(null) },
                tag = "bridge_prefix_raw"
            )
            bridgePresets.forEach { preset ->
                TemplateChip(
                    label = preset.title,
                    selected = selectedPrefixId == preset.id,
                    accent = TealCyan,
                    onClick = { onSelectPrefix(preset.id) },
                    tag = "bridge_prefix_${preset.id}"
                )
            }
        }

        // Editable Context Draft Composer with live char count & quick clear
        OutlinedTextField(
            value = bridgeDraft,
            onValueChange = onDraftChange,
            label = {
                Text(
                    text = if (bridgeDraft.isNotBlank()) "Bridge Draft • ${bridgeDraft.length} chars" else "Bridge Draft",
                    style = MaterialTheme.typography.labelSmall
                )
            },
            placeholder = {
                Text(
                    text = "Extract an AI answer or type a prompt to send to Browser 1 or Browser 2...",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            trailingIcon = if (bridgeDraft.isNotEmpty()) {
                {
                    IconButton(
                        onClick = { onDraftChange("") },
                        modifier = Modifier.testTag("clear_bridge_draft_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Clear draft",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            } else {
                null
            },
            minLines = 2,
            maxLines = 4,
            textStyle = MaterialTheme.typography.bodySmall,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = SurfaceContainerLowest,
                unfocusedContainerColor = SurfaceContainerLowest,
                focusedBorderColor = ElectricCobalt,
                unfocusedBorderColor = OutlineDark
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("bridge_draft_input")
        )

        // Manual Extract & Targeted Send Controls (2x2 on phones so labels never clip; 1x4 on tablets/landscape)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            if (maxWidth < 440.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompactBridgeChipButton(
                            label = "Extract 1",
                            icon = Icons.Filled.Download,
                            accent = ElectricCobalt,
                            enabled = !isBusy,
                            onClick = { onExtract(ProfileId.PROFILE_A) },
                            modifier = Modifier.weight(1f),
                            tag = "extract_b1_button"
                        )
                        CompactBridgeChipButton(
                            label = "Extract 2",
                            icon = Icons.Filled.Download,
                            accent = TealCyan,
                            enabled = !isBusy,
                            onClick = { onExtract(ProfileId.PROFILE_B) },
                            modifier = Modifier.weight(1f),
                            tag = "extract_b2_button"
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompactBridgeChipButton(
                            label = "Send → 1",
                            icon = Icons.AutoMirrored.Filled.Send,
                            accent = ElectricCobalt,
                            enabled = !isBusy && bridgeDraft.isNotBlank(),
                            onClick = { onSendDraft(ProfileId.PROFILE_A, true) },
                            modifier = Modifier.weight(1f),
                            tag = "send_draft_b1_button"
                        )
                        CompactBridgeChipButton(
                            label = "Send → 2",
                            icon = Icons.AutoMirrored.Filled.Send,
                            accent = TealCyan,
                            enabled = !isBusy && bridgeDraft.isNotBlank(),
                            onClick = { onSendDraft(ProfileId.PROFILE_B, true) },
                            modifier = Modifier.weight(1f),
                            tag = "send_draft_b2_button"
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompactBridgeChipButton(
                        label = "Extract 1",
                        icon = Icons.Filled.Download,
                        accent = ElectricCobalt,
                        enabled = !isBusy,
                        onClick = { onExtract(ProfileId.PROFILE_A) },
                        modifier = Modifier.weight(1f),
                        tag = "extract_b1_button"
                    )
                    CompactBridgeChipButton(
                        label = "Extract 2",
                        icon = Icons.Filled.Download,
                        accent = TealCyan,
                        enabled = !isBusy,
                        onClick = { onExtract(ProfileId.PROFILE_B) },
                        modifier = Modifier.weight(1f),
                        tag = "extract_b2_button"
                    )
                    CompactBridgeChipButton(
                        label = "Send → 1",
                        icon = Icons.AutoMirrored.Filled.Send,
                        accent = ElectricCobalt,
                        enabled = !isBusy && bridgeDraft.isNotBlank(),
                        onClick = { onSendDraft(ProfileId.PROFILE_A, true) },
                        modifier = Modifier.weight(1f),
                        tag = "send_draft_b1_button"
                    )
                    CompactBridgeChipButton(
                        label = "Send → 2",
                        icon = Icons.AutoMirrored.Filled.Send,
                        accent = TealCyan,
                        enabled = !isBusy && bridgeDraft.isNotBlank(),
                        onClick = { onSendDraft(ProfileId.PROFILE_B, true) },
                        modifier = Modifier.weight(1f),
                        tag = "send_draft_b2_button"
                    )
                }
            }
        }

        // Insert-only (no auto-send) secondary row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = { onSendDraft(ProfileId.PROFILE_A, false) },
                enabled = !isBusy && bridgeDraft.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    if (bridgeDraft.isNotBlank()) ElectricCobalt.copy(alpha = 0.45f) else OutlineDark.copy(alpha = 0.6f)
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .testTag("insert_only_b1_button")
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.size(4.dp))
                Text(
                    text = "Insert Only → 1",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = { onSendDraft(ProfileId.PROFILE_B, false) },
                enabled = !isBusy && bridgeDraft.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    if (bridgeDraft.isNotBlank()) TealCyan.copy(alpha = 0.45f) else OutlineDark.copy(alpha = 0.6f)
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .testTag("insert_only_b2_button")
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.size(4.dp))
                Text(
                    text = "Insert Only → 2",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TemplateChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) accent.copy(alpha = 0.2f) else SurfaceContainer,
        border = BorderStroke(1.dp, if (selected) accent else OutlineDark),
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.5.dp)
        )
    }
}

@Composable
private fun CompactBridgeChipButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (enabled) SurfaceContainerHigh else SurfaceContainer,
        border = BorderStroke(1.dp, if (enabled) accent.copy(alpha = 0.42f) else OutlineDark.copy(alpha = 0.38f)),
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (enabled) accent.copy(alpha = 0.16f) else Color.Transparent)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) accent else accent.copy(alpha = 0.35f),
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Normal,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
