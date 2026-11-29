package com.example

import com.example.isolation.AiService
import com.example.isolation.AuthBlockerDetector
import com.example.isolation.BrowserStorageSnapshot
import com.example.isolation.ContinuationDecision
import com.example.isolation.DomProbeSnapshot
import com.example.isolation.IsolationEvaluator
import com.example.isolation.IsolationTestHtml
import com.example.isolation.ProfileId
import com.example.isolation.ResponseStabilityEvaluator
import com.example.isolation.TestOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IsolationEvaluatorTest {

    @Test
    fun cookieAtoB_passesWhenOnlyBrowserASeesCookieA() {
        val snapA = BrowserStorageSnapshot(
            rawCookie = "${IsolationTestHtml.COOKIE_KEY_A}=${IsolationTestHtml.COOKIE_VAL_A}",
            cookieA = IsolationTestHtml.COOKIE_VAL_A
        )
        val snapB = BrowserStorageSnapshot(rawCookie = "", cookieA = "")

        val res = IsolationEvaluator.evaluateCookieAtoB(snapA, snapB)
        assertEquals(TestOutcome.PASS, res.outcome)
    }

    @Test
    fun cookieAtoB_failsWhenBrowserBLeaksCookieA() {
        val snapA = BrowserStorageSnapshot(
            rawCookie = "${IsolationTestHtml.COOKIE_KEY_A}=${IsolationTestHtml.COOKIE_VAL_A}",
            cookieA = IsolationTestHtml.COOKIE_VAL_A
        )
        val snapB = BrowserStorageSnapshot(
            rawCookie = "${IsolationTestHtml.COOKIE_KEY_A}=${IsolationTestHtml.COOKIE_VAL_A}",
            cookieA = IsolationTestHtml.COOKIE_VAL_A
        )

        val res = IsolationEvaluator.evaluateCookieAtoB(snapA, snapB)
        assertEquals(TestOutcome.FAIL, res.outcome)
    }

    @Test
    fun cookieBtoA_passesWhenOnlyBrowserBSeesCookieB() {
        val snapA = BrowserStorageSnapshot(
            rawCookie = "${IsolationTestHtml.COOKIE_KEY_A}=${IsolationTestHtml.COOKIE_VAL_A}",
            cookieA = IsolationTestHtml.COOKIE_VAL_A,
            cookieB = ""
        )
        val snapB = BrowserStorageSnapshot(
            rawCookie = "${IsolationTestHtml.COOKIE_KEY_B}=${IsolationTestHtml.COOKIE_VAL_B}",
            cookieB = IsolationTestHtml.COOKIE_VAL_B
        )

        val res = IsolationEvaluator.evaluateCookieBtoA(snapA, snapB)
        assertEquals(TestOutcome.PASS, res.outcome)
    }

    @Test
    fun localStorage_failsOnCrossProfileLeak() {
        val snapA = BrowserStorageSnapshot(
            lsA = IsolationTestHtml.LS_VAL_A,
            lsB = IsolationTestHtml.LS_VAL_B
        )
        val snapB = BrowserStorageSnapshot(
            lsB = IsolationTestHtml.LS_VAL_B
        )

        val res = IsolationEvaluator.evaluateLocalStorageIsolation(snapA, snapB)
        assertEquals(TestOutcome.FAIL, res.outcome)
    }

    @Test
    fun indexedDb_returnsUnknownWhenApiErrors() {
        val snapA = BrowserStorageSnapshot(idbError = "IDB open error: quota")
        val snapB = BrowserStorageSnapshot(idbB = IsolationTestHtml.IDB_VAL_B)

        val res = IsolationEvaluator.evaluateIndexedDbIsolation(snapA, snapB)
        assertEquals(TestOutcome.UNKNOWN, res.outcome)
    }

    @Test
    fun clearProfileA_failsIfProfileBWasAlsoCleared() {
        val snapA = BrowserStorageSnapshot()
        val snapB = BrowserStorageSnapshot(
            cookieB = "", // damaged!
            lsB = IsolationTestHtml.LS_VAL_B,
            idbB = IsolationTestHtml.IDB_VAL_B
        )

        val res = IsolationEvaluator.evaluateClearProfileA(snapA, snapB)
        assertEquals(TestOutcome.FAIL, res.outcome)
    }

    @Test
    fun clearProfileB_passesWhenBClearedAndAIntact() {
        val snapA = BrowserStorageSnapshot(
            cookieA = IsolationTestHtml.COOKIE_VAL_A,
            lsA = IsolationTestHtml.LS_VAL_A,
            idbA = IsolationTestHtml.IDB_VAL_A
        )
        val snapB = BrowserStorageSnapshot()

        val res = IsolationEvaluator.evaluateClearProfileB(snapA, snapB)
        assertEquals(TestOutcome.PASS, res.outcome)
    }

    @Test
    fun persistence_passesOnlyWhenBothProfilesRetainOwnDataWithoutMixing() {
        val snapA = BrowserStorageSnapshot(
            cookieA = IsolationTestHtml.COOKIE_VAL_A,
            lsA = IsolationTestHtml.LS_VAL_A,
            idbA = IsolationTestHtml.IDB_VAL_A
        )
        val snapB = BrowserStorageSnapshot(
            cookieB = IsolationTestHtml.COOKIE_VAL_B,
            lsB = IsolationTestHtml.LS_VAL_B,
            idbB = IsolationTestHtml.IDB_VAL_B
        )
        assertEquals(TestOutcome.PASS, IsolationEvaluator.evaluatePersistence(snapA, snapB).outcome)

        val mixedA = snapA.copy(lsB = IsolationTestHtml.LS_VAL_B)
        assertEquals(TestOutcome.FAIL, IsolationEvaluator.evaluatePersistence(mixedA, snapB).outcome)
    }

    @Test
    fun authBlockerDetector_detectsDisallowedUserAgentAndCloudflare() {
        assertTrue(
            AuthBlockerDetector.detectDisallowedUserAgent(
                url = "https://accounts.google.com/o/oauth2/auth?error=disallowed_useragent",
                title = "Error 403",
                bodySnippet = "Access blocked: Error 403: disallowed_useragent"
            )
        )
        assertFalse(
            AuthBlockerDetector.detectDisallowedUserAgent(
                url = "https://chatgpt.com/",
                title = "ChatGPT",
                bodySnippet = "Sign in with email"
            )
        )
        assertTrue(
            AuthBlockerDetector.detectBotChallenge(
                title = "Just a moment...",
                bodySnippet = "Verify you are human"
            )
        )
        assertEquals(AiService.GEMINI, AuthBlockerDetector.matchServiceByUrl("https://gemini.google.com/app"))
        assertEquals(AiService.CHATGPT, AuthBlockerDetector.matchServiceByUrl("https://chatgpt.com/"))
        assertEquals(AiService.CLAUDE, AuthBlockerDetector.matchServiceByUrl("https://claude.ai/login"))
    }

    @Test
    fun stabilityEvaluator_enforcesGenerationStabilityMarkerStallAndCap() {
        val text = "Batch 1 completed items 1 to 10."
        val hash = ResponseStabilityEvaluator.normalizeHash(text)
        val baseProbe = DomProbeSnapshot(
            profileId = ProfileId.PROFILE_A,
            stopButtonVisible = false,
            latestResponseText = text,
            latestResponseLength = text.length,
            latestResponseHash = hash
        )

        assertEquals(
            ContinuationDecision.WAIT_GENERATING,
            ResponseStabilityEvaluator.evaluateStep(
                probe = baseProbe.copy(stopButtonVisible = true),
                unchangedDurationMs = 5000L,
                stabilityWindowMs = 3500L,
                lastSentAfterHash = null,
                continuationsSent = 0,
                maxContinuations = 3,
                completionMarker = "TASK_COMPLETE"
            )
        )

        assertEquals(
            ContinuationDecision.WAIT_STABILIZING,
            ResponseStabilityEvaluator.evaluateStep(
                probe = baseProbe,
                unchangedDurationMs = 1500L,
                stabilityWindowMs = 3500L,
                lastSentAfterHash = null,
                continuationsSent = 0,
                maxContinuations = 3,
                completionMarker = "TASK_COMPLETE"
            )
        )

        assertEquals(
            ContinuationDecision.SEND_CONTINUATION,
            ResponseStabilityEvaluator.evaluateStep(
                probe = baseProbe,
                unchangedDurationMs = 4000L,
                stabilityWindowMs = 3500L,
                lastSentAfterHash = null,
                continuationsSent = 0,
                maxContinuations = 3,
                completionMarker = "TASK_COMPLETE"
            )
        )

        assertEquals(
            ContinuationDecision.STOP_DUPLICATE_STALL,
            ResponseStabilityEvaluator.evaluateStep(
                probe = baseProbe,
                unchangedDurationMs = 4000L,
                stabilityWindowMs = 3500L,
                lastSentAfterHash = hash,
                continuationsSent = 1,
                maxContinuations = 3,
                completionMarker = "TASK_COMPLETE"
            )
        )

        assertEquals(
            ContinuationDecision.STOP_SAFETY_LIMIT,
            ResponseStabilityEvaluator.evaluateStep(
                probe = baseProbe,
                unchangedDurationMs = 4000L,
                stabilityWindowMs = 3500L,
                lastSentAfterHash = "prev_hash",
                continuationsSent = 3,
                maxContinuations = 3,
                completionMarker = "TASK_COMPLETE"
            )
        )

        assertEquals(
            ContinuationDecision.STOP_COMPLETED_MARKER,
            ResponseStabilityEvaluator.evaluateStep(
                probe = baseProbe.copy(latestResponseText = "All batches done. TASK_COMPLETE"),
                unchangedDurationMs = 4000L,
                stabilityWindowMs = 3500L,
                lastSentAfterHash = null,
                continuationsSent = 1,
                maxContinuations = 3,
                completionMarker = "TASK_COMPLETE"
            )
        )
    }

    @Test
    fun completionClassifier_pausesOnClarifyingQuestionAndErrorBanners() {
        val questionText = "I drafted items 1-10. Would you like me to include code samples in the next batch?"
        val questionProbe = DomProbeSnapshot(
            profileId = ProfileId.PROFILE_A,
            stopButtonVisible = false,
            latestResponseText = questionText,
            latestResponseLength = questionText.length,
            latestResponseHash = ResponseStabilityEvaluator.normalizeHash(questionText)
        )
        assertEquals(
            com.example.engine.TaskerStepDecision.PAUSE_WAITING_FOR_USER,
            com.example.engine.CompletionClassifier.evaluate(
                probe = questionProbe,
                unchangedDurationMs = 4500L,
                stabilityWindowMs = 3500L,
                lastSentAfterHash = null,
                batchesSent = 0,
                maxBatches = 5,
                completionMarker = "TASK_COMPLETE",
                pauseOnQuestion = true
            )
        )

        val errorText = "Something went wrong while generating the response. Please try again later."
        val errorProbe = questionProbe.copy(
            latestResponseText = errorText,
            latestResponseLength = errorText.length,
            latestResponseHash = ResponseStabilityEvaluator.normalizeHash(errorText)
        )
        assertEquals(
            com.example.engine.TaskerStepDecision.PAUSE_ERROR_DETECTED,
            com.example.engine.CompletionClassifier.evaluate(
                probe = errorProbe,
                unchangedDurationMs = 4500L,
                stabilityWindowMs = 3500L,
                lastSentAfterHash = null,
                batchesSent = 1,
                maxBatches = 5,
                completionMarker = "TASK_COMPLETE"
            )
        )

        val cleanBatch = "Completed items 11 to 20 cleanly."
        val cleanProbe = questionProbe.copy(
            latestResponseText = cleanBatch,
            latestResponseLength = cleanBatch.length,
            latestResponseHash = ResponseStabilityEvaluator.normalizeHash(cleanBatch)
        )
        assertEquals(
            com.example.engine.TaskerStepDecision.SEND_CONTINUATION,
            com.example.engine.CompletionClassifier.evaluate(
                probe = cleanProbe,
                unchangedDurationMs = 4500L,
                stabilityWindowMs = 3500L,
                lastSentAfterHash = "old_hash",
                batchesSent = 1,
                maxBatches = 5,
                completionMarker = "TASK_COMPLETE"
            )
        )
    }

    @Test
    fun relayEngine_swapsProfilesComposesPayloadDetectsNewReplyAndEncodesCheckpoint() {
        assertEquals(ProfileId.PROFILE_B, com.example.engine.RelayEngine.opposite(ProfileId.PROFILE_A))
        assertEquals(ProfileId.PROFILE_A, com.example.engine.RelayEngine.opposite(ProfileId.PROFILE_B))

        assertEquals(
            "Critique this:\n\nDraft response",
            com.example.engine.RelayEngine.buildRelayMessage("Critique this:", "  Draft response  ")
        )
        assertEquals(
            "Raw output",
            com.example.engine.RelayEngine.buildRelayMessage("   ", "Raw output")
        )

        val unchangedProbe = DomProbeSnapshot(
            profileId = ProfileId.PROFILE_B,
            stopButtonVisible = false,
            latestResponseText = "Old answer",
            latestResponseHash = "hash_old",
            messageCount = 2
        )
        assertFalse(
            com.example.engine.RelayEngine.hasReceiverStartedNewReply(
                probe = unchangedProbe,
                baselineHash = "hash_old",
                baselineMessageCount = 2
            )
        )
        assertTrue(
            com.example.engine.RelayEngine.hasReceiverStartedNewReply(
                probe = unchangedProbe.copy(stopButtonVisible = true),
                baselineHash = "hash_old",
                baselineMessageCount = 2
            )
        )
        assertTrue(
            com.example.engine.RelayEngine.hasReceiverStartedNewReply(
                probe = unchangedProbe.copy(latestResponseHash = "hash_new", latestResponseText = "New reply"),
                baselineHash = "hash_old",
                baselineMessageCount = 2
            )
        )

        val encoded = com.example.engine.RelayEngine.encodeCheckpointPrompt("Review this:", "Fix issues:")
        assertTrue(encoded.length in 1..2000)
        assertEquals(
            "Review this:" to "Fix issues:",
            com.example.engine.RelayEngine.decodeCheckpointPrompt(encoded)
        )
        assertEquals(null, com.example.engine.RelayEngine.decodeCheckpointPrompt("Continue with next batch"))
    }

    @Test
    fun workspaceUrlPolicy_persistsOnlySafeExternalHttpsUrls() {
        assertTrue(com.example.data.local.WorkspaceUrlPolicy.shouldPersistUrl("https://gemini.google.com/app"))
        assertTrue(com.example.data.local.WorkspaceUrlPolicy.shouldPersistUrl("https://claude.ai/chat/123"))
        assertFalse(com.example.data.local.WorkspaceUrlPolicy.shouldPersistUrl("https://appassets.androidplatform.net/launchpad/browser1.html"))
        assertFalse(com.example.data.local.WorkspaceUrlPolicy.shouldPersistUrl("http://example.com"))
        assertFalse(com.example.data.local.WorkspaceUrlPolicy.shouldPersistUrl("about:blank"))
        assertFalse(com.example.data.local.WorkspaceUrlPolicy.shouldPersistUrl(null))
    }

    @Test
    fun phoneReadinessStatus_countsCoreChecksAndValidatesStartSites() {
        val partial = com.example.setup.PhoneReadinessStatus(
            notificationsAllowed = true,
            needsRuntimeNotificationPermission = false,
            batteryUnrestricted = false,
            webViewMultiProfileReady = true,
            webViewVersion = "130.0"
        )
        assertEquals(2, partial.completedCoreChecks)
        assertEquals(3, partial.totalCoreChecks)
        assertTrue(partial.hasPendingRecommendations)

        val ready = partial.copy(batteryUnrestricted = true)
        assertEquals(3, ready.completedCoreChecks)
        assertFalse(ready.hasPendingRecommendations)

        assertEquals(null, com.example.setup.SetupStartSite.LAUNCHPAD.url)
        com.example.setup.SetupStartSite.entries
            .filter { it != com.example.setup.SetupStartSite.LAUNCHPAD }
            .forEach { site ->
                assertTrue(
                    "Expected ${site.label} URL to pass WorkspaceUrlPolicy",
                    com.example.data.local.WorkspaceUrlPolicy.shouldPersistUrl(site.url)
                )
            }
    }

    @Test
    fun renderPolicyAndSiteAdapters_matchPhysicalPhonesEmulatorsAndNewAiSites() {
        // Real physical phone should use hardware rendering (software = false)
        assertFalse(
            com.example.isolation.WebViewRenderPolicy.shouldUseSoftwareLayer(
                fingerprint = "google/husky/husky:15/AP3A.241005.015/12366759:user/release-keys",
                hardware = "husky",
                model = "Pixel 8 Pro",
                product = "husky",
                brand = "google",
                manufacturer = "Google"
            )
        )
        // Android emulator / cuttlefish should keep software layer fallback (software = true)
        assertTrue(
            com.example.isolation.WebViewRenderPolicy.shouldUseSoftwareLayer(
                fingerprint = "google/sdk_gphone64_x86_64/emu64xa:15/AE3A/123:userdebug/dev-keys",
                hardware = "ranchu",
                model = "sdk_gphone64_x86_64",
                product = "sdk_gphone64_x86_64",
                brand = "google",
                manufacturer = "Google"
            )
        )

        assertEquals(
            com.example.isolation.DomSiteAdapter.DEEPSEEK,
            com.example.isolation.DomSiteAdapter.fromUrl("https://chat.deepseek.com/")
        )
        assertEquals(
            com.example.isolation.DomSiteAdapter.PERPLEXITY,
            com.example.isolation.DomSiteAdapter.fromUrl("https://www.perplexity.ai/search/123")
        )
    }

    @Test
    fun webFileChooserPolicy_routesImagesMediaAndDocumentsSafely() {
        val imageOnly = com.example.isolation.WebFileChooserPolicy.resolveRequest(
            profileId = ProfileId.PROFILE_A,
            rawAcceptTypes = arrayOf("image/png,image/jpeg", ".webp"),
            allowMultiple = true
        )
        assertEquals(com.example.isolation.WebFileChooserKind.PHOTO_PICKER_IMAGES, imageOnly.kind)
        assertTrue(imageOnly.allowMultiple)

        val visualMedia = com.example.isolation.WebFileChooserPolicy.resolveRequest(
            profileId = ProfileId.PROFILE_B,
            rawAcceptTypes = arrayOf("image/*", "video/*"),
            allowMultiple = false
        )
        assertEquals(com.example.isolation.WebFileChooserKind.PHOTO_PICKER_VISUAL_MEDIA, visualMedia.kind)
        assertFalse(visualMedia.allowMultiple)

        val pdfAndCode = com.example.isolation.WebFileChooserPolicy.resolveRequest(
            profileId = ProfileId.PROFILE_A,
            rawAcceptTypes = arrayOf(".pdf", ".kt", ".txt"),
            allowMultiple = true
        )
        assertEquals(com.example.isolation.WebFileChooserKind.DOCUMENT_PICKER, pdfAndCode.kind)
        assertEquals(listOf("*/*"), pdfAndCode.mimeTypes)

        val pdfOnly = com.example.isolation.WebFileChooserPolicy.resolveRequest(
            profileId = ProfileId.PROFILE_A,
            rawAcceptTypes = arrayOf("application/pdf"),
            allowMultiple = false
        )
        assertEquals(com.example.isolation.WebFileChooserKind.DOCUMENT_PICKER, pdfOnly.kind)
        assertEquals(listOf("application/pdf"), pdfOnly.mimeTypes)
    }

    @Test
    fun longResponseProbe_tracksStreamingHashAndDetectsTailSignals() {
        val probeScript = com.example.isolation.DomAutomationScripts.probeDomJs()
        assertTrue(com.example.isolation.DomAutomationScripts.MAX_PROBE_RESPONSE_CHARS >= 12_000)
        assertTrue(probeScript.contains("latestResponseTail"))
        assertFalse(probeScript.contains("latestText.slice(0, 4000)"))

        val clippedBody = "A".repeat(com.example.isolation.DomAutomationScripts.MAX_PROBE_RESPONSE_CHARS)
        val hashAt18k = ResponseStabilityEvaluator.normalizeHash(
            text = clippedBody,
            fullLength = 18_000,
            tail = "Streaming paragraph 42..."
        )
        val hashAt18500 = ResponseStabilityEvaluator.normalizeHash(
            text = clippedBody,
            fullLength = 18_500,
            tail = "Streaming paragraph 43..."
        )
        assertFalse("Hash must change while streaming past probe cap", hashAt18k == hashAt18500)

        val completedLongProbe = DomProbeSnapshot(
            profileId = ProfileId.PROFILE_A,
            stopButtonVisible = false,
            latestResponseText = clippedBody,
            latestResponseTail = "...final section complete. TASK_COMPLETE",
            latestResponseLength = 19_200,
            latestResponseHash = ResponseStabilityEvaluator.normalizeHash(
                text = clippedBody,
                fullLength = 19_200,
                tail = "...final section complete. TASK_COMPLETE"
            )
        )
        assertEquals(
            com.example.engine.TaskerStepDecision.STOP_COMPLETED_MARKER,
            com.example.engine.CompletionClassifier.evaluate(
                probe = completedLongProbe,
                unchangedDurationMs = 4500L,
                stabilityWindowMs = 3500L,
                lastSentAfterHash = null,
                batchesSent = 1,
                maxBatches = 5,
                completionMarker = "TASK_COMPLETE"
            )
        )
        assertEquals(
            ContinuationDecision.STOP_COMPLETED_MARKER,
            ResponseStabilityEvaluator.evaluateStep(
                probe = completedLongProbe,
                unchangedDurationMs = 4500L,
                stabilityWindowMs = 3500L,
                lastSentAfterHash = null,
                continuationsSent = 1,
                maxContinuations = 5,
                completionMarker = "TASK_COMPLETE"
            )
        )

        val questionLongProbe = completedLongProbe.copy(
            latestResponseTail = "...finished module 3. Would you like me to generate unit tests next?"
        )
        assertEquals(
            com.example.engine.TaskerStepDecision.PAUSE_WAITING_FOR_USER,
            com.example.engine.CompletionClassifier.evaluate(
                probe = questionLongProbe,
                unchangedDurationMs = 4500L,
                stabilityWindowMs = 3500L,
                lastSentAfterHash = null,
                batchesSent = 1,
                maxBatches = 5,
                completionMarker = "TASK_COMPLETE",
                pauseOnQuestion = true
            )
        )

        val errorLongProbe = completedLongProbe.copy(
            latestResponseTail = "...partial output. Something went wrong while generating."
        )
        assertEquals(
            com.example.engine.TaskerStepDecision.PAUSE_ERROR_DETECTED,
            com.example.engine.CompletionClassifier.evaluate(
                probe = errorLongProbe,
                unchangedDurationMs = 4500L,
                stabilityWindowMs = 3500L,
                lastSentAfterHash = null,
                batchesSent = 1,
                maxBatches = 5,
                completionMarker = "TASK_COMPLETE"
            )
        )
    }

    @Test
    fun splitLayoutPolicy_defaultsToSideBySideAndSupportsTopToBottomOption() {
        // Default UI state and default storage fallback keep Side by Side
        assertEquals(
            com.example.workspace.SplitLayoutMode.SIDE_BY_SIDE,
            com.example.workspace.DualBridgeUiState().splitLayoutMode
        )
        assertFalse(
            com.example.workspace.SplitLayoutPolicy.resolveStacked(
                com.example.workspace.SplitLayoutMode.SIDE_BY_SIDE
            )
        )
        // Explicit mobile Top to Bottom option resolves to stacked layout
        assertTrue(
            com.example.workspace.SplitLayoutPolicy.resolveStacked(
                com.example.workspace.SplitLayoutMode.STACKED
            )
        )
        // Storage key round-trip + default fallback to Side by Side
        assertEquals(
            com.example.workspace.SplitLayoutMode.STACKED,
            com.example.workspace.SplitLayoutMode.fromStorageKey("stacked")
        )
        assertEquals(
            com.example.workspace.SplitLayoutMode.SIDE_BY_SIDE,
            com.example.workspace.SplitLayoutMode.fromStorageKey("side_by_side")
        )
        assertEquals(
            com.example.workspace.SplitLayoutMode.SIDE_BY_SIDE,
            com.example.workspace.SplitLayoutMode.fromStorageKey(null)
        )
        assertEquals(
            com.example.workspace.SplitLayoutMode.SIDE_BY_SIDE,
            com.example.workspace.SplitLayoutMode.fromStorageKey("legacy_or_unknown")
        )
    }

    @Test
    fun webDownloadPolicy_classifiesSchemesSanitizesFilenamesAndParsesDataUrls() {
        assertEquals(
            com.example.isolation.WebDownloadKind.HTTPS,
            com.example.isolation.WebDownloadPolicy.classifyScheme("https://files.oaiusercontent.com/file-abc.pdf")
        )
        assertEquals(
            com.example.isolation.WebDownloadKind.BLOB,
            com.example.isolation.WebDownloadPolicy.classifyScheme("blob:https://claude.ai/550e8400-e29b")
        )
        assertEquals(
            com.example.isolation.WebDownloadKind.DATA,
            com.example.isolation.WebDownloadPolicy.classifyScheme("data:text/csv;charset=utf-8,a,b%0A1,2")
        )
        assertEquals(
            com.example.isolation.WebDownloadKind.UNSUPPORTED,
            com.example.isolation.WebDownloadPolicy.classifyScheme("http://insecure.example.com/file.pdf")
        )
        assertEquals(
            com.example.isolation.WebDownloadKind.UNSUPPORTED,
            com.example.isolation.WebDownloadPolicy.classifyScheme("file:///etc/passwd")
        )

        // Content-Disposition RFC 5987 + standard filename + path-traversal stripping
        assertEquals(
            "quarterly report.pdf",
            com.example.isolation.WebDownloadPolicy.resolveFileName(
                url = "https://example.com/download?id=1",
                contentDisposition = "attachment; filename*=UTF-8''quarterly%20report.pdf",
                mimeType = "application/pdf"
            )
        )
        assertEquals(
            "evil_file.csv",
            com.example.isolation.WebDownloadPolicy.resolveFileName(
                url = "https://example.com/download",
                contentDisposition = "attachment; filename=\"../../etc/evil:file.csv\"",
                mimeType = "text/csv"
            )
        )
        assertEquals(
            "chart_output.png",
            com.example.isolation.WebDownloadPolicy.resolveFileName(
                url = "https://cdn.example.com/exports/chart_output.png?sig=xyz",
                contentDisposition = null,
                mimeType = "image/png"
            )
        )

        // Plain URL-encoded data URI
        val plainCsv = com.example.isolation.WebDownloadPolicy.parseDataUrl(
            "data:text/csv;charset=utf-8,name%2Cscore%0AAlice%2C95"
        )
        assertTrue(plainCsv != null)
        assertEquals("text/csv", plainCsv!!.mimeType)
        assertEquals("name,score\nAlice,95", plainCsv.bytes.toString(Charsets.UTF_8))

        // Base64 data URI (using pure JVM decoder in unit test)
        val b64Payload = java.util.Base64.getEncoder().encodeToString("hello pdf".toByteArray())
        val decoded = com.example.isolation.WebDownloadPolicy.parseDataUrl(
            dataUrl = "data:application/pdf;base64,$b64Payload",
            base64Decoder = { java.util.Base64.getDecoder().decode(it) }
        )
        assertTrue(decoded != null)
        assertEquals("application/pdf", decoded!!.mimeType)
        assertEquals("hello pdf", decoded.bytes.toString(Charsets.UTF_8))

        // Oversized data URI rejected before allocation
        val rejected = com.example.isolation.WebDownloadPolicy.parseDataUrl(
            dataUrl = "data:application/octet-stream;base64,${"A".repeat(200)}",
            maxBytes = 50,
            base64Decoder = { java.util.Base64.getDecoder().decode(it) }
        )
        assertEquals(null, rejected)
    }

    @Test
    fun phoneSetupChecker_resolvesBatteryGuidanceForMajorSmartphoneOems() {
        val samsung = com.example.setup.PhoneSetupChecker.resolveBatteryGuidance("samsung", "samsung")
        assertEquals("Samsung One UI", samsung.oemLabel)
        assertTrue(samsung.primarySteps.contains("Unrestricted"))
        assertTrue(samsung.extraTip?.contains("Never sleeping apps") == true)

        val xiaomi = com.example.setup.PhoneSetupChecker.resolveBatteryGuidance("Xiaomi", "POCO")
        assertEquals("Xiaomi / HyperOS / MIUI", xiaomi.oemLabel)
        assertTrue(xiaomi.primarySteps.contains("No restrictions"))

        val oneplus = com.example.setup.PhoneSetupChecker.resolveBatteryGuidance("OnePlus", "OnePlus")
        assertEquals("OxygenOS / ColorOS", oneplus.oemLabel)
        assertTrue(oneplus.primarySteps.contains("Allow background activity"))

        val vivo = com.example.setup.PhoneSetupChecker.resolveBatteryGuidance("vivo", "iQOO")
        assertEquals("Vivo / iQOO", vivo.oemLabel)

        val honor = com.example.setup.PhoneSetupChecker.resolveBatteryGuidance("HONOR", "HONOR")
        assertEquals("Honor / Huawei", honor.oemLabel)

        val pixel = com.example.setup.PhoneSetupChecker.resolveBatteryGuidance("Google", "google")
        assertEquals("Android", pixel.oemLabel)
        assertTrue(pixel.primarySteps.contains("Unrestricted"))
    }
}



