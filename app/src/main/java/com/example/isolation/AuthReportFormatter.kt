package com.example.isolation

object AuthReportFormatter {

    fun formatCombinedReport(state: IsolationUiState): String {
        val env = state.environment
        val r = state.results
        return buildString {
            appendLine("=== DualBridge PoC Diagnostic Report (Tests 1 & 2) ===")
            appendLine("Device: ${env.deviceName}")
            appendLine("Android: ${env.androidVersion} (API ${env.sdkInt})")
            appendLine("WebView: ${env.webViewPackage} ${env.webViewVersion}")
            appendLine("AndroidX WebKit: ${env.androidxWebKitVersion}")
            val ua = state.lastProbeA?.userAgent?.ifBlank { state.lastProbeB?.userAgent.orEmpty() }.orEmpty()
            if (ua.isNotBlank()) {
                appendLine("Stock User-Agent (unmodified): $ua")
            }
            appendLine()
            appendLine("--- Test 1: Profile Isolation ---")
            appendLine("Multi-Profile API: ${r.multiProfileApi.displayText}")
            appendLine("Profile A creation: ${r.profileACreation.displayText}")
            appendLine("Profile B creation: ${r.profileBCreation.displayText}")
            appendLine("Cookie isolation A -> B: ${r.cookieIsolationAtoB.displayText}")
            appendLine("Cookie isolation B -> A: ${r.cookieIsolationBtoA.displayText}")
            appendLine("LocalStorage isolation: ${r.localStorageIsolation.displayText}")
            appendLine("IndexedDB isolation: ${r.indexedDbIsolation.displayText}")
            appendLine("Profile A clear isolation: ${r.profileAClearIsolation.displayText}")
            appendLine("Profile B clear isolation: ${r.profileBClearIsolation.displayText}")
            appendLine("Profile persistence: ${r.profilePersistence.displayText}")
            appendLine()
            appendLine("--- Test 2: AI Website Authentication ---")
            AiService.entries.forEach { svc ->
                val rep = state.authReports[svc] ?: ServiceAuthReport(svc)
                appendLine("[${svc.displayName}] (${svc.url})")
                appendLine("  Page loads in WebView: ${rep.pageLoaded.displayText}")
                appendLine("  Google OAuth: ${rep.googleOAuth.displayText}")
                appendLine("  Email/Password login: ${rep.emailPasswordLogin.displayText}")
                appendLine("  Passkey / 2FA: ${rep.passkeyAnd2fa.displayText}")
                appendLine("  Dual-profile independent login: ${rep.dualProfileIndependent.displayText}")
                appendLine("  Survives app restart: ${rep.survivesRestart.displayText}")
                if (rep.lastObservedUrlA != null) appendLine("  Last URL (Profile A): ${rep.lastObservedUrlA}")
                if (rep.lastObservedUrlB != null) appendLine("  Last URL (Profile B): ${rep.lastObservedUrlB}")
                if (rep.detectedBlockers.isNotEmpty()) {
                    appendLine("  Observed Errors/Blockers:")
                    rep.detectedBlockers.forEach { b -> appendLine("    - $b") }
                }
            }
            appendLine()
            appendLine("--- Test 3: Browser Automation & Context Bridge ---")
            val a = state.automationResults
            appendLine("Detect chat input: ${a.detectChatInput.displayText}")
            appendLine("Read visible response: ${a.readVisibleResponse.displayText}")
            appendLine("Detect generation state: ${a.detectGenerationState.displayText}")
            appendLine("Detect response stopped: ${a.detectResponseStopped.displayText}")
            appendLine("Insert text: ${a.insertText.displayText}")
            appendLine("Send message: ${a.sendMessage.displayText}")
            appendLine("Verify message delivery: ${a.verifyDelivery.displayText}")
            appendLine("Bridge transfer A <-> B: ${a.bridgeTransfer.displayText}")
            appendLine("Auto-continuation loop: ${a.autoContinuation.displayText}")
            appendLine("Continuations sent: ${state.continuation.continuationsSent}/${state.continuation.maxContinuations}")
            state.continuation.stopReason?.let { appendLine("Last loop stop reason: $it") }
            appendLine()
            appendLine("--- Recent Diagnostic Log ---")
            state.logs.takeLast(45).forEach { appendLine(it) }
        }
    }
}
