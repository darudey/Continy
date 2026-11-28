package com.example.isolation

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Coordinates Test 3 Browser Automation, Context Bridge (A <-> B), and foreground
 * Auto-Continuation loop against live WebViews in Profile A and Profile B.
 */
class AutomationEngine(
    private val controller: IsolationWebViewController,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<IsolationUiState>,
    private val log: (String) -> Unit
) {
    private var continuationJob: Job? = null

    fun probeBothDoms() {
        if (uiState.value.isProbingDom) return
        scope.launch {
            uiState.update { it.copy(isProbingDom = true) }
            try {
                val probeA = controller.probeDom(ProfileId.PROFILE_A)
                val probeB = controller.probeDom(ProfileId.PROFILE_B)
                applyDomProbe(probeA)
                applyDomProbe(probeB)
                uiState.update { it.copy(domProbeA = probeA, domProbeB = probeB) }
            } finally {
                uiState.update { it.copy(isProbingDom = false) }
            }
        }
    }

    fun extractFromProfile(source: ProfileId) {
        scope.launch {
            val probe = controller.probeDom(source)
            uiState.update { state ->
                if (source == ProfileId.PROFILE_A) state.copy(domProbeA = probe)
                else state.copy(domProbeB = probe)
            }
            applyDomProbe(probe)
            if (probe.probeError != null) {
                log("Extract [${source.label}] ERROR: ${probe.probeError}")
                return@launch
            }
            if (probe.latestResponseText.isBlank()) {
                log("Extract [${source.label}]: No visible AI response detected yet (${probe.adapter.displayName})")
                updateAutoResults { it.copy(readVisibleResponse = TestOutcome.FAIL) }
                return@launch
            }
            uiState.update { it.copy(bridgeDraft = probe.latestResponseText) }
            updateAutoResults { it.copy(readVisibleResponse = TestOutcome.PASS) }
            log("Extracted ${probe.latestResponseLength} chars from ${source.label} (${probe.adapter.displayName})")
        }
    }

    fun sendDraftToProfile(target: ProfileId, alsoSend: Boolean) {
        val text = uiState.value.bridgeDraft.trim()
        if (text.isEmpty()) {
            log("Bridge action skipped: draft text is empty")
            return
        }
        scope.launch {
            deliverTextToProfile(target = target, text = text, alsoSend = alsoSend, isBridgeTransfer = false)
        }
    }

    fun transferBetweenBrowsers(source: ProfileId, target: ProfileId, alsoSend: Boolean) {
        scope.launch {
            val srcProbe = controller.probeDom(source)
            applyDomProbe(srcProbe)
            if (srcProbe.probeError != null || srcProbe.latestResponseText.isBlank()) {
                updateAutoResults { it.copy(bridgeTransfer = TestOutcome.FAIL) }
                log("Bridge ${source.label} -> ${target.label} FAILED: no visible response in ${source.label}")
                return@launch
            }
            val extracted = srcProbe.latestResponseText
            uiState.update { it.copy(bridgeDraft = extracted) }
            val delivered = deliverTextToProfile(
                target = target,
                text = extracted,
                alsoSend = alsoSend,
                isBridgeTransfer = true
            )
            updateAutoResults {
                it.copy(bridgeTransfer = if (delivered) TestOutcome.PASS else TestOutcome.FAIL)
            }
            log("Bridge ${source.label} -> ${target.label}: ${if (delivered) "PASS" else "FAIL"} (${extracted.length} chars)")
        }
    }

    fun updateBridgeDraft(text: String) {
        uiState.update { it.copy(bridgeDraft = text) }
    }

    fun updateContinuationTarget(target: ProfileId) {
        uiState.update { it.copy(continuation = it.continuation.copy(targetProfile = target)) }
    }

    fun updateContinuationPrompt(prompt: String) {
        uiState.update { it.copy(continuation = it.continuation.copy(continuationPrompt = prompt)) }
    }

    fun updateCompletionMarker(marker: String) {
        uiState.update { it.copy(continuation = it.continuation.copy(completionMarker = marker)) }
    }

    fun updateMaxContinuations(max: Int) {
        uiState.update {
            it.copy(continuation = it.continuation.copy(maxContinuations = max.coerceIn(1, 10)))
        }
    }

    fun startAutoContinuation() {
        if (continuationJob?.isActive == true) return
        val cfg = uiState.value.continuation
        if (cfg.continuationPrompt.isBlank()) {
            log("Auto-Continuation blocked: continuation prompt is empty")
            return
        }

        uiState.update {
            it.copy(
                continuation = it.continuation.copy(
                    isRunning = true,
                    continuationsSent = 0,
                    generationStatus = GenerationStatus.IDLE,
                    stopReason = null,
                    statusDetail = "Monitoring ${cfg.targetProfile.label} (${cfg.targetProfile.profileName})..."
                )
            )
        }
        log("=== Auto-Continuation started on ${cfg.targetProfile.label} (max=${cfg.maxContinuations}, marker='${cfg.completionMarker}') ===")

        continuationJob = scope.launch {
            var lastHash = ""
            var hashSinceMs = System.currentTimeMillis()
            var lastSentAfterHash: String? = null
            var sentCount = 0

            try {
                while (isActive) {
                    val currentCfg = uiState.value.continuation
                    val probe = controller.probeDom(currentCfg.targetProfile)
                    uiState.update { state ->
                        if (currentCfg.targetProfile == ProfileId.PROFILE_A) state.copy(domProbeA = probe)
                        else state.copy(domProbeB = probe)
                    }
                    applyDomProbe(probe)

                    if (probe.probeError != null) {
                        stopWithReason("DOM probe error: ${probe.probeError}")
                        break
                    }

                    val now = System.currentTimeMillis()
                    if (probe.latestResponseHash != lastHash) {
                        lastHash = probe.latestResponseHash
                        hashSinceMs = now
                    }
                    val unchangedMs = now - hashSinceMs

                    if (probe.stopButtonVisible) {
                        updateAutoResults { it.copy(detectGenerationState = TestOutcome.PASS) }
                    }

                    val decision = ResponseStabilityEvaluator.evaluateStep(
                        probe = probe,
                        unchangedDurationMs = unchangedMs,
                        stabilityWindowMs = STABILITY_WINDOW_MS,
                        lastSentAfterHash = lastSentAfterHash,
                        continuationsSent = sentCount,
                        maxContinuations = currentCfg.maxContinuations,
                        completionMarker = currentCfg.completionMarker
                    )

                    when (decision) {
                        ContinuationDecision.WAIT_GENERATING -> {
                            updateContinuation {
                                it.copy(
                                    generationStatus = GenerationStatus.GENERATING,
                                    statusDetail = "AI generating (${probe.latestResponseLength} chars, stopBtn=${probe.stopButtonVisible})..."
                                )
                            }
                        }

                        ContinuationDecision.WAIT_STABILIZING -> {
                            updateContinuation {
                                it.copy(
                                    generationStatus = GenerationStatus.STABILIZING,
                                    statusDetail = "Response stabilizing (${unchangedMs / 1000.0}s / ${STABILITY_WINDOW_MS / 1000.0}s)..."
                                )
                            }
                        }

                        ContinuationDecision.STOP_COMPLETED_MARKER -> {
                            updateAutoResults { it.copy(detectResponseStopped = TestOutcome.PASS) }
                            stopWithReason("Completion marker '${currentCfg.completionMarker}' detected")
                            break
                        }

                        ContinuationDecision.STOP_DUPLICATE_STALL -> {
                            stopWithReason("Duplicate/stalled response detected — stopped safely")
                            break
                        }

                        ContinuationDecision.STOP_SAFETY_LIMIT -> {
                            updateAutoResults { it.copy(detectResponseStopped = TestOutcome.PASS) }
                            stopWithReason("Safety limit reached ($sentCount/${currentCfg.maxContinuations} continuations)")
                            break
                        }

                        ContinuationDecision.SEND_CONTINUATION -> {
                            updateAutoResults { it.copy(detectResponseStopped = TestOutcome.PASS) }
                            updateContinuation {
                                it.copy(
                                    generationStatus = GenerationStatus.COMPLETED,
                                    statusDetail = "Sending continuation #${sentCount + 1}..."
                                )
                            }
                            val ok = deliverTextToProfile(
                                target = currentCfg.targetProfile,
                                text = currentCfg.continuationPrompt,
                                alsoSend = true,
                                isBridgeTransfer = false
                            )
                            if (!ok) {
                                updateAutoResults { it.copy(autoContinuation = TestOutcome.FAIL) }
                                stopWithReason("Failed to insert/send continuation #${sentCount + 1}")
                                break
                            }
                            sentCount++
                            lastSentAfterHash = probe.latestResponseHash
                            hashSinceMs = System.currentTimeMillis()
                            updateAutoResults { it.copy(autoContinuation = TestOutcome.PASS) }
                            updateContinuation {
                                it.copy(
                                    continuationsSent = sentCount,
                                    generationStatus = GenerationStatus.GENERATING,
                                    statusDetail = "Continuation #$sentCount sent — waiting for next batch..."
                                )
                            }
                            log("Auto-Continuation: sent #$sentCount/${currentCfg.maxContinuations} to ${currentCfg.targetProfile.label}")
                            delay(2500L)
                        }
                    }
                    delay(POLL_INTERVAL_MS)
                }
            } finally {
                updateContinuation { it.copy(isRunning = false) }
            }
        }
    }

    fun stopAutoContinuation(reason: String = "Stopped by user") {
        continuationJob?.cancel()
        continuationJob = null
        stopWithReason(reason)
    }

    private suspend fun deliverTextToProfile(
        target: ProfileId,
        text: String,
        alsoSend: Boolean,
        isBridgeTransfer: Boolean
    ): Boolean {
        val before = controller.probeDom(target)
        val insertRes = controller.insertChatText(target, text)
        updateAutoResults {
            it.copy(insertText = if (insertRes.ok) TestOutcome.PASS else TestOutcome.FAIL)
        }
        log("Insert [${target.label}]: ${if (insertRes.ok) "PASS" else "FAIL"} — ${insertRes.detail}")
        if (!insertRes.ok) return false
        if (!alsoSend) return true

        delay(300L)
        val sendRes = controller.sendChatMessage(target)
        updateAutoResults {
            it.copy(sendMessage = if (sendRes.ok) TestOutcome.PASS else TestOutcome.FAIL)
        }
        log("Send [${target.label}]: ${if (sendRes.ok) "PASS" else "FAIL"} — ${sendRes.detail}")
        if (!sendRes.ok) return false

        // Verify delivery: input cleared, message count grew, or generation stop button appeared
        val deadline = System.currentTimeMillis() + 4000L
        var verified = false
        while (System.currentTimeMillis() < deadline) {
            delay(450L)
            val after = controller.probeDom(target)
            val inputCleared = after.inputDetected && after.inputCurrentLength == 0
            val countIncreased = after.messageCount > before.messageCount
            val startedGenerating = after.stopButtonVisible
            if (inputCleared || countIncreased || startedGenerating) {
                verified = true
                if (startedGenerating) {
                    updateAutoResults { it.copy(detectGenerationState = TestOutcome.PASS) }
                }
                log(
                    "Verify Delivery [${target.label}]: PASS (inputCleared=$inputCleared, " +
                        "msgCount=${before.messageCount}->${after.messageCount}, generating=$startedGenerating)"
                )
                break
            }
        }
        updateAutoResults {
            it.copy(verifyDelivery = if (verified) TestOutcome.PASS else TestOutcome.UNKNOWN)
        }
        if (!verified) {
            log("Verify Delivery [${target.label}]: UNKNOWN (could not confirm input clear or generation start within 4s)")
        }
        return if (isBridgeTransfer) sendRes.ok else (sendRes.ok && verified)
    }

    private fun applyDomProbe(probe: DomProbeSnapshot) {
        if (probe.probeError != null) {
            log("DOM Probe [${probe.profileId.label}]: ERROR — ${probe.probeError}")
            return
        }
        updateAutoResults { current ->
            current.copy(
                detectChatInput = if (probe.inputDetected) TestOutcome.PASS else current.detectChatInput,
                readVisibleResponse = if (probe.latestResponseText.isNotBlank()) TestOutcome.PASS else current.readVisibleResponse,
                detectGenerationState = if (probe.stopButtonVisible) TestOutcome.PASS else current.detectGenerationState
            )
        }
        log(
            "DOM Probe [${probe.profileId.label}/${probe.adapter.displayName}]: " +
                "input=${probe.inputDetected} (${probe.inputSelectorUsed.ifBlank { "none" }}), " +
                "sendEnabled=${probe.sendButtonEnabled}, generating=${probe.stopButtonVisible}, " +
                "msgs=${probe.messageCount}, respLen=${probe.latestResponseLength}"
        )
    }

    private fun stopWithReason(reason: String) {
        updateContinuation {
            it.copy(
                isRunning = false,
                stopReason = reason,
                statusDetail = reason
            )
        }
        log("Auto-Continuation stopped: $reason")
    }

    private fun updateContinuation(transform: (ContinuationState) -> ContinuationState) {
        uiState.update { it.copy(continuation = transform(it.continuation)) }
    }

    private fun updateAutoResults(transform: (AutomationResultsTable) -> AutomationResultsTable) {
        uiState.update { it.copy(automationResults = transform(it.automationResults)) }
    }

    companion object {
        private const val POLL_INTERVAL_MS = 1200L
        private const val STABILITY_WINDOW_MS = 3500L
    }
}
