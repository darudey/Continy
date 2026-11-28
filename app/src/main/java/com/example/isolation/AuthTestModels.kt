package com.example.isolation

enum class AiService(
    val displayName: String,
    val url: String,
    val hostHint: String
) {
    GEMINI("Gemini", "https://gemini.google.com", "gemini.google.com"),
    CHATGPT("ChatGPT", "https://chatgpt.com", "chatgpt.com"),
    CLAUDE("Claude", "https://claude.ai", "claude.ai")
}

enum class AuthCheckStatus(val displayText: String) {
    NOT_TESTED("NOT TESTED"),
    PASS("PASS"),
    PARTIAL("PARTIAL"),
    BLOCKED("BLOCKED"),
    FAIL("FAIL");

    fun nextManualStatus(): AuthCheckStatus = when (this) {
        NOT_TESTED -> PASS
        PASS -> PARTIAL
        PARTIAL -> BLOCKED
        BLOCKED -> FAIL
        FAIL -> NOT_TESTED
    }
}

data class AuthPageProbe(
    val profileId: ProfileId,
    val url: String = "",
    val host: String = "",
    val title: String = "",
    val userAgent: String = "",
    val cookieCount: Int = 0,
    val hasDisallowedUserAgent: Boolean = false,
    val hasBotChallenge: Boolean = false,
    val hasEmailOrPasswordForm: Boolean = false,
    val hasChatComposer: Boolean = false,
    val snippet: String = "",
    val probeError: String? = null
)

data class ServiceAuthReport(
    val service: AiService,
    val pageLoaded: AuthCheckStatus = AuthCheckStatus.NOT_TESTED,
    val googleOAuth: AuthCheckStatus = AuthCheckStatus.NOT_TESTED,
    val emailPasswordLogin: AuthCheckStatus = AuthCheckStatus.NOT_TESTED,
    val passkeyAnd2fa: AuthCheckStatus = AuthCheckStatus.NOT_TESTED,
    val dualProfileIndependent: AuthCheckStatus = AuthCheckStatus.NOT_TESTED,
    val survivesRestart: AuthCheckStatus = AuthCheckStatus.NOT_TESTED,
    val lastObservedUrlA: String? = null,
    val lastObservedUrlB: String? = null,
    val detectedBlockers: List<String> = emptyList()
)

enum class AuthCheckField {
    PAGE_LOADED,
    GOOGLE_OAUTH,
    EMAIL_PASSWORD,
    PASSKEY_2FA,
    DUAL_PROFILE,
    SURVIVES_RESTART
}

object AuthBlockerDetector {

    fun detectDisallowedUserAgent(url: String, title: String, bodySnippet: String): Boolean {
        val combined = "$url $title $bodySnippet".lowercase()
        return combined.contains("disallowed_useragent") ||
            (combined.contains("403") && combined.contains("google") && combined.contains("browser")) ||
            combined.contains("this browser or app may not be secure")
    }

    fun detectBotChallenge(title: String, bodySnippet: String): Boolean {
        val combined = "$title $bodySnippet".lowercase()
        return combined.contains("just a moment") ||
            combined.contains("verify you are human") ||
            combined.contains("checking your browser") ||
            combined.contains("attention required! | cloudflare")
    }

    fun matchServiceByUrl(url: String): AiService? {
        val lower = url.lowercase()
        return when {
            lower.contains("gemini.google.com") -> AiService.GEMINI
            lower.contains("chatgpt.com") || lower.contains("openai.com") -> AiService.CHATGPT
            lower.contains("claude.ai") || lower.contains("anthropic.com") -> AiService.CLAUDE
            else -> null
        }
    }
}
