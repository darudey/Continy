package com.example.engine

import com.example.isolation.DomProbeSnapshot
import com.example.isolation.ResponseStabilityEvaluator

enum class TaskerStepDecision {
    WAIT_GENERATING,
    WAIT_STABILIZING,
    SEND_CONTINUATION,
    STOP_COMPLETED_MARKER,
    PAUSE_WAITING_FOR_USER,
    PAUSE_ERROR_DETECTED,
    STOP_DUPLICATE_STALL,
    STOP_SAFETY_LIMIT
}

/**
 * Pure deterministic production classifier for Auto-Continuation safety:
 * detects streaming, stability windows, completion markers, AI clarifying questions,
 * site error/rate-limit banners, duplicate stalls, and safety batch caps.
 */
object CompletionClassifier {

    private val clarifyingPhrases = listOf(
        "would you like me to",
        "do you want me to",
        "should i proceed",
        "should i continue",
        "please confirm",
        "which option",
        "let me know if you want",
        "before i continue",
        "how would you like"
    )

    private val errorPhrases = listOf(
        "something went wrong",
        "network error",
        "too many requests",
        "rate limit",
        "you've reached your limit",
        "unable to generate",
        "error generating response",
        "please try again later",
        "session expired"
    )

    fun detectClarifyingQuestion(responseText: String): String? {
        val trimmed = responseText.trim()
        if (trimmed.isEmpty()) return null
        val tail = trimmed.takeLast(320).lowercase()
        val matchedPhrase = clarifyingPhrases.firstOrNull { tail.contains(it) }
        if (matchedPhrase != null) {
            return "AI asked for confirmation ('$matchedPhrase')"
        }
        val lastLine = trimmed.lines().lastOrNull { it.isNotBlank() }?.trim().orEmpty()
        if (lastLine.endsWith("?") && lastLine.length in 10..220) {
            return "AI ended with a question — waiting for your input"
        }
        return null
    }

    fun detectErrorBanner(responseText: String): String? {
        val tail = responseText.trim().takeLast(300).lowercase()
        if (tail.isEmpty()) return null
        val matched = errorPhrases.firstOrNull { tail.contains(it) }
        return matched?.let { "AI error/limit detected ('$it')" }
    }

    fun evaluate(
        probe: DomProbeSnapshot,
        unchangedDurationMs: Long,
        stabilityWindowMs: Long,
        lastSentAfterHash: String?,
        batchesSent: Int,
        maxBatches: Int,
        completionMarker: String,
        pauseOnQuestion: Boolean = true
    ): TaskerStepDecision {
        if (probe.stopButtonVisible) {
            return TaskerStepDecision.WAIT_GENERATING
        }
        if (probe.latestResponseText.isBlank()) {
            return TaskerStepDecision.WAIT_GENERATING
        }
        if (unchangedDurationMs < stabilityWindowMs) {
            return TaskerStepDecision.WAIT_STABILIZING
        }
        if (probe.containsMarker(completionMarker)) {
            return TaskerStepDecision.STOP_COMPLETED_MARKER
        }
        val tailText = probe.effectiveResponseTail()
        if (detectErrorBanner(tailText) != null) {
            return TaskerStepDecision.PAUSE_ERROR_DETECTED
        }
        if (pauseOnQuestion && detectClarifyingQuestion(tailText) != null) {
            return TaskerStepDecision.PAUSE_WAITING_FOR_USER
        }
        val currentHash = probe.latestResponseHash.ifEmpty {
            ResponseStabilityEvaluator.normalizeHash(
                text = probe.latestResponseText,
                fullLength = probe.latestResponseLength,
                tail = probe.latestResponseTail
            )
        }
        if (lastSentAfterHash != null && currentHash == lastSentAfterHash) {
            return TaskerStepDecision.STOP_DUPLICATE_STALL
        }
        if (batchesSent >= maxBatches) {
            return TaskerStepDecision.STOP_SAFETY_LIMIT
        }
        return TaskerStepDecision.SEND_CONTINUATION
    }
}
