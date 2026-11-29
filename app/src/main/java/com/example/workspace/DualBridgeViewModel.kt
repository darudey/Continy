package com.example.workspace

import android.app.Application
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DualBridgeRepository
import com.example.data.local.BridgeDirection
import com.example.data.local.LocalTaskCheckpointEntity
import com.example.data.local.PresetCategory
import com.example.data.local.TaskRunStatus
import com.example.data.local.WorkspacePreferencesStore
import com.example.engine.CompletionClassifier
import com.example.engine.RelayEngine
import com.example.engine.RelayWorkflowTemplate
import com.example.engine.TaskerMode
import com.example.engine.TaskerStepDecision
import com.example.isolation.BrowserControlState
import com.example.isolation.DomProbeSnapshot
import com.example.isolation.GenerationStatus
import com.example.isolation.IsolationWebViewController
import com.example.isolation.ProfileId
import com.example.service.NetworkConnectivityMonitor
import com.example.service.TaskerForegroundService
import com.example.service.TaskerServiceBridge
import com.example.service.TaskerServiceCommand
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

class DualBridgeViewModel(
    private val app: Application,
    private val repository: DualBridgeRepository
) : ViewModel() {

    private val prefsStore = WorkspacePreferencesStore(app)

    val webViewController: IsolationWebViewController = IsolationWebViewController(
        appContext = app,
        onControllerLog = { msg -> Log.d(TAG, msg) },
        onRendererGone = { profileId, autoRecovering ->
            handleRendererGone(profileId, autoRecovering)
        },
        onPageUrlVisited = { profileId, visitedUrl ->
            viewModelScope.launch {
                prefsStore.saveBrowserUrl(profileId, visitedUrl)
            }
        }
    )

    private val networkMonitor = NetworkConnectivityMonitor(app)

    private val _uiState = MutableStateFlow(
        DualBridgeUiState(
            environment = webViewController.inspectEnvironment()
        )
    )
    val uiState: StateFlow<DualBridgeUiState> = _uiState.asStateFlow()

    val recreationGenerations: StateFlow<Map<ProfileId, Int>> =
        webViewController.recreationGenerations

    private var taskerJob: Job? = null
    private var splitSaveJob: Job? = null
    private var cloudSyncPresetsJob: Job? = null
    private var cloudSyncHistoryJob: Job? = null
    private var activeSyncedUid: String? = null
    private var lastSentHash: String? = null
    private val lastRelayedHashByProfile: MutableMap<ProfileId, String> = mutableMapOf()

    init {
        restoreWorkspacePrefs()
        observeBrowsers()
        observeLocalData()
        observeNetworkAndService()
        viewModelScope.launch {
            runCatching {
                repository.ensureStarterPresets()
            }.onFailure { err ->
                Log.w(TAG, "Starter presets init warning", err)
            }
        }
    }

    private fun restoreWorkspacePrefs() {
        viewModelScope.launch {
            val saved = runCatching {
                prefsStore.snapshotFlow.first()
            }.onFailure { err ->
                Log.w(TAG, "Workspace preferences restore warning", err)
            }.getOrNull()

            _uiState.update { state ->
                if (saved != null) {
                    state.copy(
                        splitRatio = saved.splitRatio,
                        splitLayoutMode = SplitLayoutMode.fromStorageKey(saved.splitLayoutModeKey),
                        keepScreenAwake = saved.keepScreenAwake,
                        savedUrlA = saved.lastUrlA,
                        savedUrlB = saved.lastUrlB,
                        hasCompletedPhoneSetup = saved.phoneSetupCompleted,
                        prefsRestored = true
                    )
                } else {
                    state.copy(prefsRestored = true)
                }
            }
        }
    }

    private fun handleRendererGone(profileId: ProfileId, autoRecovering: Boolean) {
        val t = _uiState.value.tasker
        val affectsTasker = t.isRunning && (t.mode == TaskerMode.AUTO_RELAY || t.targetProfile == profileId)
        if (affectsTasker) {
            pauseTasker("${profileId.label} renderer restarted — paused safely so nothing is lost")
        }
        showToast(
            if (autoRecovering) "${profileId.label} recovered from memory pressure — restoring page"
            else "${profileId.label} needs manual recovery — tap Recover in that pane"
        )
    }

    // --- Host Activity Lifecycle & Memory Hooks ---

    fun onAppPause() {
        webViewController.onHostPause(keepActiveForTasker = _uiState.value.tasker.isRunning)
    }

    fun onAppResume() {
        webViewController.onHostResume()
    }

    fun onAppTrimMemory(level: Int) {
        webViewController.onTrimMemory(level)
    }

    private fun observeBrowsers() {
        viewModelScope.launch {
            webViewController.browserStates.collectLatest { map ->
                _uiState.update { state ->
                    state.copy(
                        browserA = map[ProfileId.PROFILE_A] ?: BrowserControlState(ProfileId.PROFILE_A),
                        browserB = map[ProfileId.PROFILE_B] ?: BrowserControlState(ProfileId.PROFILE_B)
                    )
                }
            }
        }
    }

    private fun observeLocalData() {
        viewModelScope.launch {
            repository.localPresets
                .catch { err -> Log.w(TAG, "Local presets observer warning", err) }
                .collectLatest { list ->
                    _uiState.update { it.copy(presets = list) }
                }
        }
        viewModelScope.launch {
            repository.localHistory
                .catch { err -> Log.w(TAG, "Local history observer warning", err) }
                .collectLatest { list ->
                    _uiState.update { it.copy(history = list) }
                }
        }
        viewModelScope.launch {
            repository.observeRecoverableCheckpoint()
                .catch { err -> Log.w(TAG, "Local checkpoint observer warning", err) }
                .collectLatest { cp ->
                    // Only surface recovery banner when tasker is NOT currently running in-memory
                    _uiState.update { state ->
                        val shouldShow = cp != null && !state.tasker.isRunning && state.tasker.activeTaskId != cp.id
                        state.copy(recoverableCheckpoint = if (shouldShow) cp else null)
                    }
                }
        }
    }

    fun onAuthUserChanged(userId: String?) {
        val cleanUid = userId?.takeIf { it.isNotBlank() }
        if (cleanUid == activeSyncedUid) return

        detachCloudSync()
        repository.setAuthenticatedUserId(cleanUid)

        if (cleanUid == null) {
            _uiState.update { it.copy(cloudSyncStatus = "Local Only") }
            return
        }

        activeSyncedUid = cleanUid
        _uiState.update { it.copy(cloudSyncStatus = "Syncing...") }

        cloudSyncPresetsJob = viewModelScope.launch {
            repository.observeCloudPresets(cleanUid)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Cloud preset sync warning", root)
                    _uiState.update { it.copy(cloudSyncStatus = "Local (Sync paused)") }
                }
                .collect { cloudPresets ->
                    repository.syncPresetsFromCloud(cloudPresets)
                    _uiState.update { it.copy(cloudSyncStatus = "Cloud Synced") }
                }
        }

        cloudSyncHistoryJob = viewModelScope.launch {
            repository.observeCloudHistory(cleanUid)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Cloud history sync warning", firestoreError ?: error)
                }
                .collect { cloudHistory ->
                    repository.syncHistoryFromCloud(cloudHistory)
                }
        }
    }

    fun detachCloudSync() {
        cloudSyncPresetsJob?.cancel()
        cloudSyncPresetsJob = null
        cloudSyncHistoryJob?.cancel()
        cloudSyncHistoryJob = null
        activeSyncedUid = null
        repository.setAuthenticatedUserId(null)
    }

    private fun observeNetworkAndService() {
        networkMonitor.start()
        viewModelScope.launch {
            networkMonitor.isOnline.collectLatest { online ->
                _uiState.update { it.copy(isOnline = online) }
                if (!online && _uiState.value.tasker.isRunning) {
                    pauseTasker("Network offline — paused safely so no batches are lost")
                }
            }
        }
        viewModelScope.launch {
            TaskerServiceBridge.commands.collect { cmd ->
                when (cmd) {
                    TaskerServiceCommand.PAUSE -> pauseTasker("Paused from notification")
                    TaskerServiceCommand.STOP -> stopTasker("Stopped from notification")
                    TaskerServiceCommand.TIMEOUT -> pauseTasker("Foreground service time limit reached — state saved safely")
                }
            }
        }
    }

    // --- Browser Navigation & Split Workspace ---

    fun navigateBrowser(profileId: ProfileId, rawInput: String) {
        val cleaned = normalizeHttpsUrl(rawInput)
        if (cleaned == null) {
            showToast("Enter a valid HTTPS address (e.g. gemini.google.com)")
            return
        }
        webViewController.loadUrl(profileId, cleaned)
    }

    fun loadQuickSite(profileId: ProfileId, site: QuickAiSite) {
        webViewController.loadUrl(profileId, site.url)
    }

    fun goBack(profileId: ProfileId) = webViewController.goBack(profileId)
    fun goForward(profileId: ProfileId) = webViewController.goForward(profileId)
    fun reload(profileId: ProfileId) = webViewController.reload(profileId)
    fun clearPageError(profileId: ProfileId) = webViewController.clearPageError(profileId)
    fun manualRecoverRenderer(profileId: ProfileId) {
        webViewController.manualRecoverRenderer(profileId)
        showToast("Recovering ${profileId.label}...")
    }

    fun requestClearSession(profileId: ProfileId?) {
        _uiState.update { it.copy(showClearSessionProfile = profileId) }
    }

    fun confirmClearSession(profileId: ProfileId) {
        _uiState.update { it.copy(showClearSessionProfile = null) }
        viewModelScope.launch {
            val (ok, detail) = webViewController.clearProfileOnly(profileId)
            if (ok) {
                prefsStore.clearBrowserUrl(profileId)
                _uiState.update { state ->
                    if (profileId == ProfileId.PROFILE_A) state.copy(savedUrlA = null)
                    else state.copy(savedUrlB = null)
                }
                val launchpadUrl = if (profileId == ProfileId.PROFILE_A) {
                    com.example.isolation.IsolationTestHtml.LAUNCHPAD_URL_A
                } else {
                    com.example.isolation.IsolationTestHtml.LAUNCHPAD_URL_B
                }
                webViewController.loadUrl(profileId, launchpadUrl)
                showToast("Cleared ${profileId.label} session only")
            } else {
                showToast(detail)
            }
        }
    }

    fun updateSplitRatio(deltaFraction: Float) {
        var clamped = 0.5f
        _uiState.update { state ->
            clamped = (state.splitRatio + deltaFraction).coerceIn(0.25f, 0.75f)
            state.copy(splitRatio = clamped)
        }
        splitSaveJob?.cancel()
        splitSaveJob = viewModelScope.launch {
            delay(350L)
            prefsStore.saveSplitRatio(clamped)
        }
    }

    fun resetSplitRatio() {
        _uiState.update { it.copy(splitRatio = 0.5f) }
        splitSaveJob?.cancel()
        viewModelScope.launch {
            prefsStore.saveSplitRatio(0.5f)
        }
    }

    fun toggleSplitOrientation() {
        val nextMode = if (_uiState.value.splitLayoutMode == SplitLayoutMode.STACKED) {
            SplitLayoutMode.SIDE_BY_SIDE
        } else {
            SplitLayoutMode.STACKED
        }
        setSplitLayoutMode(nextMode, showFeedback = true)
    }

    fun setSplitLayoutMode(mode: SplitLayoutMode, showFeedback: Boolean = true) {
        _uiState.update { it.copy(splitLayoutMode = mode, expandedBrowser = null) }
        viewModelScope.launch {
            prefsStore.saveSplitLayoutMode(mode.storageKey)
        }
        if (showFeedback) {
            val msg = when (mode) {
                SplitLayoutMode.STACKED -> "Top to Bottom layout — drag divider to resize"
                SplitLayoutMode.SIDE_BY_SIDE -> "Side by Side layout — drag divider to resize"
            }
            showToast(msg)
        }
    }

    fun toggleExpandBrowser(profileId: ProfileId?) {
        _uiState.update { state ->
            state.copy(expandedBrowser = if (state.expandedBrowser == profileId) null else profileId)
        }
    }

    fun toggleDockExpanded() {
        _uiState.update { it.copy(isDockExpanded = !it.isDockExpanded) }
    }

    fun setDockExpanded(expanded: Boolean) {
        _uiState.update { state ->
            if (state.isDockExpanded == expanded) state else state.copy(isDockExpanded = expanded)
        }
    }

    fun notifyUserMessage(message: String) {
        showToast(message)
    }

    fun selectDockTab(tab: WorkspaceDockTab) {
        _uiState.update { it.copy(activeDockTab = tab, isDockExpanded = true) }
    }

    fun toggleKeepScreenAwake() {
        var next = false
        _uiState.update { state ->
            next = !state.keepScreenAwake
            state.copy(
                keepScreenAwake = next,
                toastMessage = if (next) "Keep Screen Awake enabled" else "Keep Screen Awake disabled"
            )
        }
        viewModelScope.launch {
            prefsStore.saveKeepScreenAwake(next)
        }
    }

    fun setKeepScreenAwake(enabled: Boolean) {
        _uiState.update { it.copy(keepScreenAwake = enabled) }
        viewModelScope.launch {
            prefsStore.saveKeepScreenAwake(enabled)
        }
    }

    fun openPhoneSetup() {
        _uiState.update {
            it.copy(
                showDiagnosticsSheet = false,
                showPhoneSetupOverlay = true
            )
        }
    }

    fun dismissPhoneSetupOverlay() {
        val wasFirstLaunch = !_uiState.value.hasCompletedPhoneSetup
        _uiState.update {
            it.copy(
                hasCompletedPhoneSetup = true,
                showPhoneSetupOverlay = false
            )
        }
        if (wasFirstLaunch) {
            viewModelScope.launch {
                prefsStore.savePhoneSetupCompleted(true)
            }
        }
    }

    fun completePhoneSetup(startUrlA: String?, startUrlB: String?) {
        val cleanA = startUrlA?.takeIf { com.example.data.local.WorkspaceUrlPolicy.shouldPersistUrl(it) }
        val cleanB = startUrlB?.takeIf { com.example.data.local.WorkspaceUrlPolicy.shouldPersistUrl(it) }
        val wasFirstLaunch = !_uiState.value.hasCompletedPhoneSetup

        _uiState.update { state ->
            state.copy(
                savedUrlA = if (wasFirstLaunch) cleanA ?: state.savedUrlA else state.savedUrlA,
                savedUrlB = if (wasFirstLaunch) cleanB ?: state.savedUrlB else state.savedUrlB,
                hasCompletedPhoneSetup = true,
                showPhoneSetupOverlay = false
            )
        }
        viewModelScope.launch {
            prefsStore.savePhoneSetupCompleted(true)
            if (wasFirstLaunch) {
                if (cleanA != null) prefsStore.saveBrowserUrl(ProfileId.PROFILE_A, cleanA)
                if (cleanB != null) prefsStore.saveBrowserUrl(ProfileId.PROFILE_B, cleanB)
            }
        }
    }

    fun setDiagnosticsSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showDiagnosticsSheet = visible) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    // --- Context Bridge ---

    fun updateBridgeDraft(text: String) {
        _uiState.update { it.copy(bridgeDraft = text) }
    }

    fun selectBridgePrefix(presetId: String?) {
        _uiState.update { state ->
            val next = if (state.selectedBridgePrefixId == presetId) null else presetId
            state.copy(selectedBridgePrefixId = next)
        }
    }

    fun probeBothBrowsers() {
        viewModelScope.launch {
            val probeA = webViewController.probeDom(ProfileId.PROFILE_A)
            val probeB = webViewController.probeDom(ProfileId.PROFILE_B)
            _uiState.update { it.copy(domProbeA = probeA, domProbeB = probeB) }
            showToast(
                "B1: ${if (probeA.inputDetected) "Ready" else "No chat"} • " +
                    "B2: ${if (probeB.inputDetected) "Ready" else "No chat"}"
            )
        }
    }

    fun extractFromBrowser(source: ProfileId) {
        if (_uiState.value.isBridgeBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBridgeBusy = true) }
            try {
                val probe = webViewController.probeDom(source)
                updateProbe(source, probe)
                if (probe.probeError != null) {
                    showToast("Could not read ${source.label}: ${probe.probeError}")
                } else if (probe.latestResponseText.isBlank()) {
                    showToast("No visible AI response found in ${source.label}")
                } else {
                    _uiState.update { it.copy(bridgeDraft = probe.latestResponseText) }
                    val extractedCount = probe.latestResponseText.length
                    val msg = if (probe.latestResponseLength > extractedCount) {
                        "Extracted $extractedCount of ${probe.latestResponseLength} chars from ${source.label}"
                    } else {
                        "Extracted $extractedCount chars from ${source.label}"
                    }
                    showToast(msg)
                }
            } finally {
                _uiState.update { it.copy(isBridgeBusy = false) }
            }
        }
    }

    fun bridgeOneTap(source: ProfileId, target: ProfileId, alsoSend: Boolean = true) {
        if (_uiState.value.isBridgeBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBridgeBusy = true) }
            try {
                val srcProbe = webViewController.probeDom(source)
                updateProbe(source, srcProbe)
                if (srcProbe.probeError != null || srcProbe.latestResponseText.isBlank()) {
                    showToast("No visible AI response in ${source.label} to bridge")
                    return@launch
                }
                val prefix = _uiState.value.selectedBridgePrefixId?.let { id ->
                    _uiState.value.presets.firstOrNull { it.id == id }?.promptText
                }.orEmpty()
                val combined = if (prefix.isNotBlank()) {
                    "$prefix\n${srcProbe.latestResponseText}".trim()
                } else {
                    srcProbe.latestResponseText
                }
                _uiState.update { it.copy(bridgeDraft = combined) }
                val delivered = deliverText(target, combined, alsoSend)
                if (delivered) {
                    val direction = if (source == ProfileId.PROFILE_A) BridgeDirection.A_TO_B else BridgeDirection.B_TO_A
                    repository.recordBridgeHistory(direction, combined)
                    showToast(
                        if (alsoSend) "Bridged ${source.label} → ${target.label} & sent"
                        else "Inserted ${source.label} → ${target.label} draft"
                    )
                } else {
                    showToast("Open an AI chat in ${target.label} before bridging")
                }
            } finally {
                _uiState.update { it.copy(isBridgeBusy = false) }
            }
        }
    }

    fun sendDraftToBrowser(target: ProfileId, alsoSend: Boolean) {
        val text = _uiState.value.bridgeDraft.trim()
        if (text.isEmpty()) {
            showToast("Draft is empty")
            return
        }
        if (_uiState.value.isBridgeBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBridgeBusy = true) }
            try {
                val ok = deliverText(target, text, alsoSend)
                if (ok) {
                    if (alsoSend) {
                        val dir = if (target == ProfileId.PROFILE_A) BridgeDirection.TO_A else BridgeDirection.TO_B
                        repository.recordBridgeHistory(dir, text)
                    }
                    showToast(if (alsoSend) "Sent to ${target.label}" else "Inserted into ${target.label}")
                } else {
                    showToast("Could not find chat input in ${target.label}")
                }
            } finally {
                _uiState.update { it.copy(isBridgeBusy = false) }
            }
        }
    }

    // --- Auto-Continuation & Auto-Relay Tasker ---

    fun updateTaskerMode(mode: TaskerMode) {
        if (_uiState.value.tasker.isRunning) return
        updateTasker { current ->
            val defaultDetail = when (mode) {
                TaskerMode.AUTO_CONTINUE ->
                    "Ready — start your first prompt in Browser 1 or 2, then tap Start Tasker."
                TaskerMode.AUTO_RELAY ->
                    "Ready — open AI chats in both browsers, start a prompt in ${current.targetProfile.label}, then tap Start Relay."
            }
            current.copy(
                mode = mode,
                activeTaskId = null,
                runStatus = TaskRunStatus.STOPPED,
                relayActiveSpeaker = current.targetProfile,
                awaitingReceiverStart = false,
                statusDetail = defaultDetail
            )
        }
    }

    fun updateTaskerTarget(profileId: ProfileId) {
        updateTasker {
            it.copy(
                targetProfile = profileId,
                relayActiveSpeaker = profileId
            )
        }
    }

    fun applyRelayTemplate(template: RelayWorkflowTemplate) {
        updateTasker {
            it.copy(
                selectedRelayTemplate = template,
                relayPrefixAToB = template.prefixAToB,
                relayPrefixBToA = template.prefixBToA
            )
        }
    }

    fun updateRelayPrefixAToB(prompt: String) {
        updateTasker {
            it.copy(
                relayPrefixAToB = prompt,
                selectedRelayTemplate = null
            )
        }
    }

    fun updateRelayPrefixBToA(prompt: String) {
        updateTasker {
            it.copy(
                relayPrefixBToA = prompt,
                selectedRelayTemplate = null
            )
        }
    }

    fun updateContinuationPrompt(prompt: String) {
        updateTasker { it.copy(continuationPrompt = prompt) }
    }

    fun updateCompletionMarker(marker: String) {
        updateTasker { it.copy(completionMarker = marker) }
    }

    fun updateMaxBatches(max: Int) {
        updateTasker { it.copy(maxBatches = max.coerceIn(1, 20)) }
    }

    fun updateStabilityWindow(ms: Long) {
        updateTasker { it.copy(stabilityWindowMs = ms.coerceIn(2000L, 6000L)) }
    }

    fun togglePauseOnQuestion() {
        updateTasker { it.copy(pauseOnQuestion = !it.pauseOnQuestion) }
    }

    fun resumeFromCheckpoint(checkpoint: LocalTaskCheckpointEntity) {
        val target = if (checkpoint.targetProfile == ProfileId.PROFILE_B.profileName) {
            ProfileId.PROFILE_B
        } else {
            ProfileId.PROFILE_A
        }
        val decodedRelay = RelayEngine.decodeCheckpointPrompt(checkpoint.continuationPrompt)
        lastSentHash = checkpoint.lastResponseHash.ifBlank { null }
        lastRelayedHashByProfile.clear()
        if (decodedRelay != null && checkpoint.lastResponseHash.isNotBlank()) {
            lastRelayedHashByProfile[target] = checkpoint.lastResponseHash
        }
        _uiState.update { state ->
            state.copy(
                recoverableCheckpoint = null,
                activeDockTab = WorkspaceDockTab.TASKER,
                isDockExpanded = true,
                tasker = if (decodedRelay != null) {
                    val activeSpeaker = if (checkpoint.batchesSent % 2 == 0) target else RelayEngine.opposite(target)
                    state.tasker.copy(
                        activeTaskId = checkpoint.id,
                        mode = TaskerMode.AUTO_RELAY,
                        targetProfile = target,
                        relayActiveSpeaker = activeSpeaker,
                        relayPrefixAToB = decodedRelay.first,
                        relayPrefixBToA = decodedRelay.second,
                        selectedRelayTemplate = null,
                        completionMarker = checkpoint.completionMarker,
                        batchesSent = checkpoint.batchesSent,
                        maxBatches = checkpoint.maxBatches
                    )
                } else {
                    state.tasker.copy(
                        activeTaskId = checkpoint.id,
                        mode = TaskerMode.AUTO_CONTINUE,
                        targetProfile = target,
                        continuationPrompt = checkpoint.continuationPrompt,
                        completionMarker = checkpoint.completionMarker,
                        batchesSent = checkpoint.batchesSent,
                        maxBatches = checkpoint.maxBatches
                    )
                }
            )
        }
        startTasker(existingTaskId = checkpoint.id, initialBatchesSent = checkpoint.batchesSent)
    }

    fun dismissRecoverableCheckpoint() {
        val cp = _uiState.value.recoverableCheckpoint ?: return
        _uiState.update { it.copy(recoverableCheckpoint = null) }
        viewModelScope.launch {
            repository.dismissCheckpoint(cp.id)
        }
    }

    fun startTasker(existingTaskId: String? = null, initialBatchesSent: Int? = null) {
        if (taskerJob?.isActive == true) return
        val cfg = _uiState.value.tasker
        val isRelay = cfg.mode == TaskerMode.AUTO_RELAY
        if (!isRelay && cfg.continuationPrompt.isBlank()) {
            showToast("Enter a continuation prompt first")
            return
        }
        if (!_uiState.value.isOnline) {
            showToast("You are offline — reconnect before starting Tasker")
            return
        }

        val isResuming = existingTaskId != null ||
            (cfg.activeTaskId != null && cfg.runStatus in setOf(TaskRunStatus.PAUSED, TaskRunStatus.WAITING_FOR_USER))
        val taskId = existingTaskId
            ?: if (isResuming) cfg.activeTaskId!! else "task_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        var sentCount = initialBatchesSent ?: if (isResuming) cfg.batchesSent else 0
        if (!isResuming) {
            lastSentHash = null
            lastRelayedHashByProfile.clear()
        }

        var currentSpeaker = if (isRelay) {
            if (isResuming) cfg.relayActiveSpeaker else cfg.targetProfile
        } else {
            cfg.targetProfile
        }

        val checkpointPrompt = if (isRelay) {
            RelayEngine.encodeCheckpointPrompt(cfg.relayPrefixAToB, cfg.relayPrefixBToA)
        } else {
            cfg.continuationPrompt
        }

        val initialDetail = if (isRelay) {
            "Relay Turn $sentCount/${cfg.maxBatches} • Listening to ${currentSpeaker.label}..."
        } else {
            "Monitoring ${cfg.targetProfile.label} ($sentCount/${cfg.maxBatches})..."
        }

        updateTasker {
            it.copy(
                activeTaskId = taskId,
                isRunning = true,
                runStatus = TaskRunStatus.RUNNING,
                batchesSent = sentCount,
                relayActiveSpeaker = currentSpeaker,
                awaitingReceiverStart = false,
                lastRelayPreview = if (isResuming) it.lastRelayPreview else "",
                generationStatus = GenerationStatus.IDLE,
                statusDetail = initialDetail
            )
        }

        TaskerForegroundService.startOrUpdate(
            context = app,
            title = if (isRelay) "DualBridge Auto-Relay • 1⇄2" else "DualBridge Tasker • ${cfg.targetProfile.label}",
            detail = if (isRelay) {
                "Turn $sentCount/${cfg.maxBatches} • Monitoring ${currentSpeaker.label}"
            } else {
                "Batch $sentCount/${cfg.maxBatches} • Monitoring AI response"
            }
        )

        taskerJob = viewModelScope.launch {
            if (isResuming) {
                repository.updateTaskCheckpoint(
                    taskId = taskId,
                    status = TaskRunStatus.RUNNING,
                    batchesSent = sentCount,
                    lastResponseHash = lastSentHash.orEmpty(),
                    stopReason = ""
                )
            } else {
                repository.createTaskCheckpoint(
                    taskId = taskId,
                    targetProfile = cfg.targetProfile.profileName,
                    status = TaskRunStatus.RUNNING,
                    continuationPrompt = checkpointPrompt,
                    completionMarker = cfg.completionMarker,
                    batchesSent = sentCount,
                    maxBatches = cfg.maxBatches,
                    lastResponseHash = "",
                    stopReason = ""
                )
            }

            var lastObservedHash = ""
            var hashSinceMs = System.currentTimeMillis()
            var awaitingReceiver = false
            var receiverBaselineHash = ""
            var receiverBaselineMsgCount = 0
            var awaitingSinceMs = 0L

            try {
                while (isActive) {
                    val current = _uiState.value.tasker
                    val monitoredProfile = if (isRelay) currentSpeaker else current.targetProfile
                    val probe = probeDomWithRetry(monitoredProfile)
                    updateProbe(monitoredProfile, probe)

                    if (probe.probeError != null) {
                        finishTasker(taskId, TaskRunStatus.PAUSED, sentCount, lastObservedHash, "DOM error in ${monitoredProfile.label}: ${probe.probeError}")
                        break
                    }

                    val now = System.currentTimeMillis()

                    // In Auto-Relay mode, after forwarding to the opposite browser, wait until it
                    // actually starts generating or updates its latest reply before evaluating stability.
                    if (isRelay && awaitingReceiver) {
                        if (RelayEngine.hasReceiverStartedNewReply(probe, receiverBaselineHash, receiverBaselineMsgCount)) {
                            awaitingReceiver = false
                            lastObservedHash = probe.latestResponseHash
                            hashSinceMs = now
                            updateTasker {
                                it.copy(
                                    awaitingReceiverStart = false,
                                    generationStatus = GenerationStatus.GENERATING,
                                    statusDetail = "${monitoredProfile.label} started replying..."
                                )
                            }
                        } else if (now - awaitingSinceMs > RELAY_RECEIVER_START_TIMEOUT_MS) {
                            finishTasker(
                                taskId = taskId,
                                status = TaskRunStatus.PAUSED,
                                sentCount = sentCount,
                                hash = lastObservedHash,
                                reason = "${monitoredProfile.label} did not start replying in time — paused safely"
                            )
                            break
                        } else {
                            val waitSec = ((now - awaitingSinceMs) / 1000L).coerceAtLeast(0L)
                            updateTasker {
                                it.copy(
                                    awaitingReceiverStart = true,
                                    generationStatus = GenerationStatus.GENERATING,
                                    statusDetail = "Waiting for ${monitoredProfile.label} to start replying (${waitSec}s)..."
                                )
                            }
                            delay(POLL_INTERVAL_MS)
                            continue
                        }
                    }

                    if (probe.latestResponseHash != lastObservedHash) {
                        lastObservedHash = probe.latestResponseHash
                        hashSinceMs = now
                    }
                    val unchangedMs = now - hashSinceMs
                    val previousActedHash = if (isRelay) {
                        lastRelayedHashByProfile[monitoredProfile]
                    } else {
                        lastSentHash
                    }

                    val decision = CompletionClassifier.evaluate(
                        probe = probe,
                        unchangedDurationMs = unchangedMs,
                        stabilityWindowMs = current.stabilityWindowMs,
                        lastSentAfterHash = previousActedHash,
                        batchesSent = sentCount,
                        maxBatches = current.maxBatches,
                        completionMarker = current.completionMarker,
                        pauseOnQuestion = current.pauseOnQuestion
                    )

                    when (decision) {
                        TaskerStepDecision.WAIT_GENERATING -> {
                            updateTasker {
                                it.copy(
                                    generationStatus = GenerationStatus.GENERATING,
                                    statusDetail = "${monitoredProfile.label} generating (${probe.latestResponseLength} chars)..."
                                )
                            }
                        }

                        TaskerStepDecision.WAIT_STABILIZING -> {
                            val sec = String.format("%.1f", unchangedMs / 1000.0)
                            val targetSec = String.format("%.1f", current.stabilityWindowMs / 1000.0)
                            updateTasker {
                                it.copy(
                                    generationStatus = GenerationStatus.STABILIZING,
                                    statusDetail = "${monitoredProfile.label} stabilizing (${sec}s / ${targetSec}s)..."
                                )
                            }
                        }

                        TaskerStepDecision.STOP_COMPLETED_MARKER -> {
                            finishTasker(
                                taskId = taskId,
                                status = TaskRunStatus.COMPLETED,
                                sentCount = sentCount,
                                hash = lastObservedHash,
                                reason = "Completed — marker '${current.completionMarker}' detected in ${monitoredProfile.label}"
                            )
                            break
                        }

                        TaskerStepDecision.PAUSE_WAITING_FOR_USER -> {
                            val detail = CompletionClassifier.detectClarifyingQuestion(probe.effectiveResponseTail())
                                ?: "${monitoredProfile.label} asked a question — waiting for your answer"
                            finishTasker(taskId, TaskRunStatus.WAITING_FOR_USER, sentCount, lastObservedHash, detail)
                            break
                        }

                        TaskerStepDecision.PAUSE_ERROR_DETECTED -> {
                            val detail = CompletionClassifier.detectErrorBanner(probe.effectiveResponseTail())
                                ?: "${monitoredProfile.label} reported an error — paused safely"
                            finishTasker(taskId, TaskRunStatus.PAUSED, sentCount, lastObservedHash, detail)
                            break
                        }

                        TaskerStepDecision.STOP_DUPLICATE_STALL -> {
                            finishTasker(
                                taskId,
                                TaskRunStatus.PAUSED,
                                sentCount,
                                lastObservedHash,
                                "Duplicate/stalled reply in ${monitoredProfile.label} — paused safely"
                            )
                            break
                        }

                        TaskerStepDecision.STOP_SAFETY_LIMIT -> {
                            val unit = if (isRelay) "relay turns" else "batches"
                            finishTasker(
                                taskId,
                                TaskRunStatus.COMPLETED,
                                sentCount,
                                lastObservedHash,
                                "Reached safety cap ($sentCount/${current.maxBatches} $unit)"
                            )
                            break
                        }

                        TaskerStepDecision.SEND_CONTINUATION -> {
                            if (isRelay) {
                                val sender = currentSpeaker
                                val receiver = RelayEngine.opposite(sender)
                                val prefix = if (sender == ProfileId.PROFILE_A) {
                                    current.relayPrefixAToB
                                } else {
                                    current.relayPrefixBToA
                                }
                                val relayPayload = RelayEngine.buildRelayMessage(
                                    prefix = prefix,
                                    responseText = probe.latestResponseText
                                )
                                val arrow = if (sender == ProfileId.PROFILE_A) "1 → 2" else "2 → 1"

                                updateTasker {
                                    it.copy(
                                        generationStatus = GenerationStatus.COMPLETED,
                                        statusDetail = "Relaying turn #${sentCount + 1} ($arrow)..."
                                    )
                                }

                                // Capture receiver baseline BEFORE injecting so we know when receiver actually responds
                                val receiverBefore = webViewController.probeDom(receiver)
                                updateProbe(receiver, receiverBefore)
                                if (receiverBefore.probeError != null) {
                                    finishTasker(
                                        taskId,
                                        TaskRunStatus.PAUSED,
                                        sentCount,
                                        lastObservedHash,
                                        "Could not access ${receiver.label} — open an AI chat in both browsers"
                                    )
                                    break
                                }

                                val ok = deliverText(receiver, relayPayload, alsoSend = true)
                                if (!ok) {
                                    finishTasker(
                                        taskId,
                                        TaskRunStatus.PAUSED,
                                        sentCount,
                                        lastObservedHash,
                                        "Could not send relay turn #${sentCount + 1} to ${receiver.label} — open an AI chat there"
                                    )
                                    break
                                }

                                sentCount++
                                lastRelayedHashByProfile[sender] = probe.latestResponseHash
                                lastSentHash = probe.latestResponseHash
                                currentSpeaker = receiver
                                receiverBaselineHash = receiverBefore.latestResponseHash
                                receiverBaselineMsgCount = receiverBefore.messageCount
                                awaitingReceiver = true
                                awaitingSinceMs = System.currentTimeMillis()
                                lastObservedHash = ""
                                hashSinceMs = awaitingSinceMs

                                repository.updateTaskCheckpoint(
                                    taskId = taskId,
                                    status = TaskRunStatus.RUNNING,
                                    batchesSent = sentCount,
                                    lastResponseHash = probe.latestResponseHash,
                                    stopReason = ""
                                )
                                val dir = if (sender == ProfileId.PROFILE_A) BridgeDirection.A_TO_B else BridgeDirection.B_TO_A
                                repository.recordBridgeHistory(dir, "Relay #$sentCount ($arrow): ${probe.latestResponseText.take(3600)}")

                                val previewSnippet = probe.latestResponseText.trim().replace("\n", " ").take(120)
                                updateTasker {
                                    it.copy(
                                        batchesSent = sentCount,
                                        relayActiveSpeaker = receiver,
                                        awaitingReceiverStart = true,
                                        lastRelayPreview = "$arrow • $previewSnippet",
                                        generationStatus = GenerationStatus.GENERATING,
                                        statusDetail = "Turn #$sentCount/${current.maxBatches} sent ($arrow) — waiting for ${receiver.label}..."
                                    )
                                }
                                TaskerForegroundService.startOrUpdate(
                                    context = app,
                                    title = "DualBridge Relay • Turn $sentCount/${current.maxBatches}",
                                    detail = "$arrow sent • Waiting for ${receiver.label}"
                                )
                                delay(2200L)
                            } else {
                                updateTasker {
                                    it.copy(
                                        generationStatus = GenerationStatus.COMPLETED,
                                        statusDetail = "Sending continuation #${sentCount + 1}..."
                                    )
                                }
                                val ok = deliverText(current.targetProfile, current.continuationPrompt, alsoSend = true)
                                if (!ok) {
                                    finishTasker(
                                        taskId,
                                        TaskRunStatus.PAUSED,
                                        sentCount,
                                        lastObservedHash,
                                        "Could not inject/send continuation #${sentCount + 1}"
                                    )
                                    break
                                }
                                sentCount++
                                lastSentHash = probe.latestResponseHash
                                hashSinceMs = System.currentTimeMillis()
                                repository.updateTaskCheckpoint(
                                    taskId = taskId,
                                    status = TaskRunStatus.RUNNING,
                                    batchesSent = sentCount,
                                    lastResponseHash = lastSentHash.orEmpty(),
                                    stopReason = ""
                                )
                                val dir = if (current.targetProfile == ProfileId.PROFILE_A) BridgeDirection.AUTO_A else BridgeDirection.AUTO_B
                                repository.recordBridgeHistory(dir, "Batch #$sentCount: ${current.continuationPrompt}")
                                updateTasker {
                                    it.copy(
                                        batchesSent = sentCount,
                                        generationStatus = GenerationStatus.GENERATING,
                                        statusDetail = "Sent batch #$sentCount/${current.maxBatches} — waiting for AI..."
                                    )
                                }
                                TaskerForegroundService.startOrUpdate(
                                    context = app,
                                    title = "DualBridge Tasker • ${current.targetProfile.label}",
                                    detail = "Batch $sentCount/${current.maxBatches} sent • Waiting for AI"
                                )
                                delay(2500L)
                            }
                        }
                    }
                    delay(POLL_INTERVAL_MS)
                }
            } finally {
                updateTasker { it.copy(isRunning = false, awaitingReceiverStart = false) }
                TaskerForegroundService.stop(app)
            }
        }
    }

    fun pauseTasker(reason: String = "Paused by user") {
        val current = _uiState.value.tasker
        taskerJob?.cancel()
        taskerJob = null
        TaskerForegroundService.stop(app)
        updateTasker {
            it.copy(
                isRunning = false,
                awaitingReceiverStart = false,
                runStatus = TaskRunStatus.PAUSED,
                statusDetail = reason
            )
        }
        current.activeTaskId?.let { id ->
            viewModelScope.launch {
                repository.updateTaskCheckpoint(
                    taskId = id,
                    status = TaskRunStatus.PAUSED,
                    batchesSent = current.batchesSent,
                    lastResponseHash = lastSentHash.orEmpty(),
                    stopReason = reason
                )
            }
        }
    }

    fun stopTasker(reason: String = "Stopped by user") {
        val current = _uiState.value.tasker
        taskerJob?.cancel()
        taskerJob = null
        TaskerForegroundService.stop(app)
        lastSentHash = null
        lastRelayedHashByProfile.clear()
        updateTasker {
            it.copy(
                activeTaskId = null,
                isRunning = false,
                awaitingReceiverStart = false,
                runStatus = TaskRunStatus.STOPPED,
                generationStatus = GenerationStatus.IDLE,
                statusDetail = reason
            )
        }
        current.activeTaskId?.let { id ->
            viewModelScope.launch {
                repository.updateTaskCheckpoint(
                    taskId = id,
                    status = TaskRunStatus.STOPPED,
                    batchesSent = current.batchesSent,
                    lastResponseHash = "",
                    stopReason = reason
                )
            }
        }
    }

    // --- Presets & History CRUD ---

    fun savePreset(title: String, category: PresetCategory, promptText: String) {
        viewModelScope.launch {
            val result = repository.savePreset(title, category, promptText)
            if (result.isSuccess) {
                val synced = result.getOrDefault(false)
                showToast(if (synced) "Preset saved & synced to cloud" else "Preset saved locally")
            } else {
                showToast("Saved locally (${result.exceptionOrNull()?.localizedMessage ?: "offline"})")
            }
        }
    }

    fun deletePreset(presetId: String) {
        viewModelScope.launch {
            repository.deletePreset(presetId)
            if (_uiState.value.selectedBridgePrefixId == presetId) {
                _uiState.update { it.copy(selectedBridgePrefixId = null) }
            }
            showToast("Preset deleted")
        }
    }

    fun deleteHistoryEntry(entryId: String) {
        viewModelScope.launch {
            repository.deleteHistory(entryId)
        }
    }

    fun applyPreset(presetTitle: String, category: PresetCategory, promptText: String, presetId: String) {
        when (category) {
            PresetCategory.BRIDGE -> {
                _uiState.update {
                    it.copy(
                        selectedBridgePrefixId = presetId,
                        activeDockTab = WorkspaceDockTab.BRIDGE,
                        isDockExpanded = true,
                        toastMessage = "Bridge template active: $presetTitle"
                    )
                }
            }
            PresetCategory.CONTINUATION -> {
                _uiState.update {
                    it.copy(
                        activeDockTab = WorkspaceDockTab.TASKER,
                        isDockExpanded = true,
                        tasker = it.tasker.copy(continuationPrompt = promptText),
                        toastMessage = "Loaded continuation prompt: $presetTitle"
                    )
                }
            }
        }
    }

    // --- Internal Helpers ---

    private suspend fun finishTasker(
        taskId: String,
        status: TaskRunStatus,
        sentCount: Int,
        hash: String,
        reason: String
    ) {
        repository.updateTaskCheckpoint(
            taskId = taskId,
            status = status,
            batchesSent = sentCount,
            lastResponseHash = hash,
            stopReason = reason
        )
        updateTasker {
            it.copy(
                activeTaskId = if (status == TaskRunStatus.COMPLETED) null else taskId,
                isRunning = false,
                runStatus = status,
                generationStatus = if (status == TaskRunStatus.COMPLETED) GenerationStatus.COMPLETED else it.generationStatus,
                statusDetail = reason
            )
        }
    }

    private suspend fun probeDomWithRetry(profileId: ProfileId, maxAttempts: Int = 2): DomProbeSnapshot {
        var latest = webViewController.probeDom(profileId)
        var attempt = 1
        while (latest.probeError != null && attempt < maxAttempts) {
            delay(650L)
            latest = webViewController.probeDom(profileId)
            attempt++
        }
        return latest
    }

    private suspend fun deliverText(target: ProfileId, text: String, alsoSend: Boolean): Boolean {
        for (attempt in 1..2) {
            val before = probeDomWithRetry(target)
            if (before.probeError != null) {
                if (attempt == 2) return false
                delay(550L)
                continue
            }

            val insertRes = webViewController.insertChatText(target, text)
            if (!insertRes.ok) {
                if (attempt == 2) return false
                delay(550L)
                continue
            }
            if (!alsoSend) return true

            delay(320L)
            val sendRes = webViewController.sendChatMessage(target)
            if (!sendRes.ok) {
                if (attempt == 2) return false
                delay(600L)
                continue
            }

            // Confirm submission via input clear, new message node, or streaming stop button
            val deadline = System.currentTimeMillis() + 3600L
            while (System.currentTimeMillis() < deadline) {
                delay(400L)
                val after = webViewController.probeDom(target)
                if ((after.inputDetected && after.inputCurrentLength == 0) ||
                    after.messageCount > before.messageCount ||
                    after.stopButtonVisible
                ) {
                    return true
                }
            }

            // If composer still holds the exact unsent text, retry clicking send once before failing
            val postCheck = webViewController.probeDom(target)
            if (postCheck.inputDetected && postCheck.inputCurrentLength > 0 && attempt == 1) {
                Log.w(TAG, "Composer still populated in ${target.label} after attempt 1 — retrying send")
                delay(450L)
                continue
            }
            return postCheck.probeError == null && (!postCheck.inputDetected || postCheck.inputCurrentLength == 0)
        }
        return false
    }

    private fun normalizeHttpsUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.removePrefix("http://")
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> return null
        }
        return withScheme
    }

    private fun updateProbe(profileId: ProfileId, probe: com.example.isolation.DomProbeSnapshot) {
        _uiState.update { state ->
            if (profileId == ProfileId.PROFILE_A) state.copy(domProbeA = probe)
            else state.copy(domProbeB = probe)
        }
    }

    private fun updateTasker(transform: (TaskerLiveState) -> TaskerLiveState) {
        _uiState.update { it.copy(tasker = transform(it.tasker)) }
    }

    private fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    override fun onCleared() {
        super.onCleared()
        detachCloudSync()
        taskerJob?.cancel()
        TaskerForegroundService.stop(app)
        networkMonitor.stop()
        webViewController.destroyAll()
    }

    companion object {
        private const val TAG = "DualBridgeVM"
        private const val POLL_INTERVAL_MS = 1200L
        private const val RELAY_RECEIVER_START_TIMEOUT_MS = 28_000L
    }
}
