package com.example.ui.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
        // Primary One-Tap Context Bridge Actions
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
                    contentColor = OnElectricCobalt
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("bridge_1_to_2_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = "Bridge 1 → 2",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            Button(
                onClick = { onBridgeOneTap(ProfileId.PROFILE_B, ProfileId.PROFILE_A, true) },
                enabled = !isBusy,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TealCyan,
                    contentColor = OnTealCyan
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("bridge_2_to_1_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = "Bridge 2 → 1",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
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

        // Editable Context Draft Composer
        OutlinedTextField(
            value = bridgeDraft,
            onValueChange = onDraftChange,
            placeholder = {
                Text(
                    text = "Extract an AI answer or type a prompt to send to Browser 1 or Browser 2...",
                    style = MaterialTheme.typography.bodySmall
                )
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
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("bridge_draft_input")
        )

        // Manual Extract & Targeted Insert/Send Controls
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

        // Insert-only (no send) secondary row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = { onSendDraft(ProfileId.PROFILE_A, false) },
                enabled = !isBusy && bridgeDraft.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, OutlineDark),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .testTag("insert_only_b1_button")
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(13.dp))
                Spacer(Modifier.size(4.dp))
                Text("Insert Only → 1", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            OutlinedButton(
                onClick = { onSendDraft(ProfileId.PROFILE_B, false) },
                enabled = !isBusy && bridgeDraft.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, OutlineDark),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .testTag("insert_only_b2_button")
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(13.dp))
                Spacer(Modifier.size(4.dp))
                Text("Insert Only → 2", style = MaterialTheme.typography.labelSmall, maxLines = 1)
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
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
        shape = RoundedCornerShape(10.dp),
        color = if (enabled) SurfaceContainerHigh else SurfaceContainer,
        border = BorderStroke(1.dp, if (enabled) accent.copy(alpha = 0.45f) else OutlineDark.copy(alpha = 0.4f)),
        modifier = modifier
            .height(38.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) accent else accent.copy(alpha = 0.35f),
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.size(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
