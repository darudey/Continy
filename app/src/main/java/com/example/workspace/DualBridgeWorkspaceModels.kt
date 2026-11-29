package com.example.workspace

import com.example.data.local.LocalBridgeHistoryEntity
import com.example.data.local.LocalPresetEntity
import com.example.data.local.LocalTaskCheckpointEntity
import com.example.data.local.TaskRunStatus
import com.example.engine.RelayWorkflowTemplate
import com.example.engine.TaskerMode
import com.example.isolation.BrowserControlState
import com.example.isolation.DomProbeSnapshot
import com.example.isolation.EnvironmentInfo
import com.example.isolation.GenerationStatus
import com.example.isolation.ProfileId

enum class WorkspaceDockTab(val label: String) {
    BRIDGE("Bridge"),
    TASKER("Tasker"),
    PRESETS("Presets")
}

enum class QuickAiSite(val label: String, val url: String) {
    GEMINI("Gemini", "https://gemini.google.com/app"),
    CHATGPT("ChatGPT", "https://chatgpt.com/"),
    CLAUDE("Claude", "https://claude.ai/new")
}

enum class SplitLayoutMode(val storageKey: String, val label: String) {
    SIDE_BY_SIDE("side_by_side", "Side by Side"),
    STACKED("stacked", "Top to Bottom");

    companion object {
        fun fromStorageKey(raw: String?): SplitLayoutMode =
            entries.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) } ?: SIDE_BY_SIDE
    }
}

/**
 * Resolves whether dual panes stack Top-to-Bottom (true) or stay Side-by-Side (false).
 * Defaults to Side-by-Side, with an explicit Top-to-Bottom option for mobile users.
 */
object SplitLayoutPolicy {
    fun resolveStacked(mode: SplitLayoutMode): Boolean = mode == SplitLayoutMode.STACKED
}

data class TaskerLiveState(
    val activeTaskId: String? = null,
    val mode: TaskerMode = TaskerMode.AUTO_CONTINUE,
    val targetProfile: ProfileId = ProfileId.PROFILE_A,
    val relayActiveSpeaker: ProfileId = ProfileId.PROFILE_A,
    val continuationPrompt: String = "Continue with the next batch and complete the remaining items. Reply with TASK_COMPLETE when finished.",
    val relayPrefixAToB: String = RelayWorkflowTemplate.CODE_REVIEW.prefixAToB,
    val relayPrefixBToA: String = RelayWorkflowTemplate.CODE_REVIEW.prefixBToA,
    val selectedRelayTemplate: RelayWorkflowTemplate? = RelayWorkflowTemplate.CODE_REVIEW,
    val completionMarker: String = "TASK_COMPLETE",
    val maxBatches: Int = 5,
    val stabilityWindowMs: Long = 3500L,
    val pauseOnQuestion: Boolean = true,
    val runStatus: TaskRunStatus = TaskRunStatus.STOPPED,
    val generationStatus: GenerationStatus = GenerationStatus.IDLE,
    val batchesSent: Int = 0,
    val isRunning: Boolean = false,
    val awaitingReceiverStart: Boolean = false,
    val lastRelayPreview: String = "",
    val statusDetail: String = "Ready — start your first prompt in Browser 1 or 2, then tap Start Tasker."
)

data class DualBridgeUiState(
    val environment: EnvironmentInfo? = null,
    val browserA: BrowserControlState = BrowserControlState(
        id = ProfileId.PROFILE_A,
        currentUrl = QuickAiSite.GEMINI.url
    ),
    val browserB: BrowserControlState = BrowserControlState(
        id = ProfileId.PROFILE_B,
        currentUrl = QuickAiSite.CHATGPT.url
    ),
    val domProbeA: DomProbeSnapshot = DomProbeSnapshot(ProfileId.PROFILE_A),
    val domProbeB: DomProbeSnapshot = DomProbeSnapshot(ProfileId.PROFILE_B),
    val splitRatio: Float = 0.5f,
    val splitLayoutMode: SplitLayoutMode = SplitLayoutMode.SIDE_BY_SIDE,
    val savedUrlA: String? = null,
    val savedUrlB: String? = null,
    val prefsRestored: Boolean = false,
    val hasCompletedPhoneSetup: Boolean = false,
    val showPhoneSetupOverlay: Boolean = false,
    val expandedBrowser: ProfileId? = null,
    val isDockExpanded: Boolean = true,
    val activeDockTab: WorkspaceDockTab = WorkspaceDockTab.BRIDGE,
    val keepScreenAwake: Boolean = false,
    val isOnline: Boolean = true,
    val bridgeDraft: String = "",
    val selectedBridgePrefixId: String? = null,
    val isBridgeBusy: Boolean = false,
    val tasker: TaskerLiveState = TaskerLiveState(),
    val presets: List<LocalPresetEntity> = emptyList(),
    val history: List<LocalBridgeHistoryEntity> = emptyList(),
    val recoverableCheckpoint: LocalTaskCheckpointEntity? = null,
    val cloudSyncStatus: String = "Local Only",
    val toastMessage: String? = null,
    val showDiagnosticsSheet: Boolean = false,
    val showClearSessionProfile: ProfileId? = null
)
