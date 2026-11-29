package com.example.isolation

enum class DomSiteAdapter(val displayName: String) {
    GEMINI("Gemini"),
    CHATGPT("ChatGPT"),
    CLAUDE("Claude"),
    DEEPSEEK("DeepSeek"),
    PERPLEXITY("Perplexity"),
    GENERIC("Generic");

    companion object {
        fun fromUrl(url: String): DomSiteAdapter {
            val lower = url.lowercase()
            return when {
                lower.contains("gemini.google.com") -> GEMINI
                lower.contains("chatgpt.com") || lower.contains("openai.com") -> CHATGPT
                lower.contains("claude.ai") -> CLAUDE
                lower.contains("deepseek.com") -> DEEPSEEK
                lower.contains("perplexity.ai") -> PERPLEXITY
                else -> GENERIC
            }
        }
    }
}

enum class GenerationStatus(val displayText: String) {
    IDLE("IDLE"),
    GENERATING("GENERATING"),
    STABILIZING("STABILIZING"),
    COMPLETED("STOPPED / READY"),
    UNKNOWN("UNKNOWN")
}

data class DomProbeSnapshot(
    val profileId: ProfileId,
    val url: String = "",
    val adapter: DomSiteAdapter = DomSiteAdapter.GENERIC,
    val inputDetected: Boolean = false,
    val inputSelectorUsed: String = "",
    val inputCurrentLength: Int = 0,
    val sendButtonDetected: Boolean = false,
    val sendButtonEnabled: Boolean = false,
    val stopButtonVisible: Boolean = false,
    val messageCount: Int = 0,
    val latestResponseText: String = "",
    val latestResponseLength: Int = 0,
    val latestResponseHash: String = "",
    val probeError: String? = null
)

data class DomActionResult(
    val ok: Boolean,
    val detail: String
)

data class AutomationResultsTable(
    val detectChatInput: TestOutcome = TestOutcome.NOT_RUN,
    val readVisibleResponse: TestOutcome = TestOutcome.NOT_RUN,
    val detectGenerationState: TestOutcome = TestOutcome.NOT_RUN,
    val detectResponseStopped: TestOutcome = TestOutcome.NOT_RUN,
    val insertText: TestOutcome = TestOutcome.NOT_RUN,
    val sendMessage: TestOutcome = TestOutcome.NOT_RUN,
    val verifyDelivery: TestOutcome = TestOutcome.NOT_RUN,
    val bridgeTransfer: TestOutcome = TestOutcome.NOT_RUN,
    val autoContinuation: TestOutcome = TestOutcome.NOT_RUN
)

data class ContinuationState(
    val targetProfile: ProfileId = ProfileId.PROFILE_A,
    val continuationPrompt: String = "Continue with the next batch and complete the remaining items.",
    val completionMarker: String = "TASK_COMPLETE",
    val maxContinuations: Int = 3,
    val isRunning: Boolean = false,
    val generationStatus: GenerationStatus = GenerationStatus.IDLE,
    val continuationsSent: Int = 0,
    val statusDetail: String = "Idle — open a logged-in AI chat, send batch 1, then start monitor.",
    val stopReason: String? = null
)

enum class ContinuationDecision {
    WAIT_GENERATING,
    WAIT_STABILIZING,
    SEND_CONTINUATION,
    STOP_COMPLETED_MARKER,
    STOP_DUPLICATE_STALL,
    STOP_SAFETY_LIMIT
}

/**
 * Pure deterministic stability & continuation decision evaluator (JVM unit-testable).
 */
object ResponseStabilityEvaluator {

    fun normalizeHash(text: String): String {
        val normalized = text.trim().replace(Regex("\\s+"), " ")
        if (normalized.isEmpty()) return ""
        return "${normalized.length}:${normalized.hashCode()}"
    }

    fun evaluateStep(
        probe: DomProbeSnapshot,
        unchangedDurationMs: Long,
        stabilityWindowMs: Long,
        lastSentAfterHash: String?,
        continuationsSent: Int,
        maxContinuations: Int,
        completionMarker: String
    ): ContinuationDecision {
        if (probe.stopButtonVisible) {
            return ContinuationDecision.WAIT_GENERATING
        }
        if (probe.latestResponseText.isBlank()) {
            return ContinuationDecision.WAIT_GENERATING
        }
        if (unchangedDurationMs < stabilityWindowMs) {
            return ContinuationDecision.WAIT_STABILIZING
        }
        val marker = completionMarker.trim()
        if (marker.isNotEmpty() && probe.latestResponseText.contains(marker, ignoreCase = true)) {
            return ContinuationDecision.STOP_COMPLETED_MARKER
        }
        if (lastSentAfterHash != null && probe.latestResponseHash == lastSentAfterHash) {
            return ContinuationDecision.STOP_DUPLICATE_STALL
        }
        if (continuationsSent >= maxContinuations) {
            return ContinuationDecision.STOP_SAFETY_LIMIT
        }
        return ContinuationDecision.SEND_CONTINUATION
    }
}
