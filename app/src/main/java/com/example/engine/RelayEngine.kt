package com.example.engine

import com.example.isolation.DomProbeSnapshot
import com.example.isolation.ProfileId

enum class TaskerMode(val label: String) {
    AUTO_CONTINUE("Auto-Continue"),
    AUTO_RELAY("Auto-Relay 1⇄2")
}

enum class RelayWorkflowTemplate(
    val label: String,
    val prefixAToB: String,
    val prefixBToA: String
) {
    CODE_REVIEW(
        label = "Code Review",
        prefixAToB = "Review this response for bugs, edge cases, and architectural improvements:",
        prefixBToA = "Apply the review feedback and provide an improved version. Include TASK_COMPLETE when all issues are resolved:"
    ),
    DEBATE(
        label = "Debate",
        prefixAToB = "Challenge the reasoning below with strong counterarguments and blind spots:",
        prefixBToA = "Address these counterarguments and refine your thesis. Include TASK_COMPLETE when consensus is reached:"
    ),
    DRAFT_POLISH(
        label = "Draft & Polish",
        prefixAToB = "Critique clarity, structure, and accuracy of this draft with concrete edits:",
        prefixBToA = "Revise the draft using this feedback. Include TASK_COMPLETE when publication-ready:"
    ),
    RAW_PING_PONG(
        label = "Raw Ping-Pong",
        prefixAToB = "",
        prefixBToA = ""
    )
}

/**
 * Pure deterministic helper for Auto-Relay (AI-to-AI Ping-Pong) orchestration,
 * payload composition, receiver-reply detection, and checkpoint encoding.
 */
object RelayEngine {
    private const val CHECKPOINT_TAG = "[RELAY]"
    private const val CHECKPOINT_SEP = "|||RELAY_B2A|||"
    private const val MAX_RELAY_RESPONSE_CHARS = 12_000
    private const val MAX_CHECKPOINT_PROMPT_CHARS = 1950

    fun opposite(profile: ProfileId): ProfileId =
        if (profile == ProfileId.PROFILE_A) ProfileId.PROFILE_B else ProfileId.PROFILE_A

    fun buildRelayMessage(
        prefix: String,
        responseText: String
    ): String {
        val cleanResponse = responseText.trim().let { text ->
            if (text.length > MAX_RELAY_RESPONSE_CHARS) {
                text.take(MAX_RELAY_RESPONSE_CHARS) + "\n\n[Truncated for relay length]"
            } else {
                text
            }
        }
        val cleanPrefix = prefix.trim()
        return if (cleanPrefix.isNotEmpty()) {
            "$cleanPrefix\n\n$cleanResponse"
        } else {
            cleanResponse
        }
    }

    /**
     * Prevents false-positive triggers right after relaying a message to the opposite browser,
     * while the opposite browser still displays its previous turn's response before streaming starts.
     */
    fun hasReceiverStartedNewReply(
        probe: DomProbeSnapshot,
        baselineHash: String,
        baselineMessageCount: Int
    ): Boolean {
        if (probe.stopButtonVisible) return true
        if (probe.latestResponseText.isBlank()) return false
        if (probe.latestResponseHash.isNotEmpty() && probe.latestResponseHash != baselineHash) {
            return true
        }
        if (probe.messageCount > baselineMessageCount) {
            return true
        }
        return false
    }

    /**
     * Encodes both relay instructions into the existing checkpoint continuationPrompt field
     * (guaranteed 1..2000 chars so Firestore security rules and Room schema remain 100% compatible).
     */
    fun encodeCheckpointPrompt(prefixAToB: String, prefixBToA: String): String {
        val a = prefixAToB.trim().take(900)
        val b = prefixBToA.trim().take(900)
        return "$CHECKPOINT_TAG$a$CHECKPOINT_SEP$b".take(MAX_CHECKPOINT_PROMPT_CHARS)
    }

    fun decodeCheckpointPrompt(raw: String): Pair<String, String>? {
        if (!raw.startsWith(CHECKPOINT_TAG)) return null
        val payload = raw.removePrefix(CHECKPOINT_TAG)
        val idx = payload.indexOf(CHECKPOINT_SEP)
        return if (idx >= 0) {
            val a = payload.substring(0, idx)
            val b = payload.substring(idx + CHECKPOINT_SEP.length)
            a to b
        } else {
            payload to ""
        }
    }
}
