package com.example.isolation

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class IsolationUiState(
    val environment: EnvironmentInfo,
    val results: IsolationResultsTable = IsolationResultsTable(),
    val details: Map<String, String> = emptyMap(),
    val isRunningTests: Boolean = false,
    val currentStep: String? = null,
    val logs: List<String> = emptyList(),
    // Test 2: AI Website Authentication
    val authReports: Map<AiService, ServiceAuthReport> = AiService.entries.associateWith { ServiceAuthReport(it) },
    val activeServiceA: AiService? = null,
    val activeServiceB: AiService? = null,
    val lastProbeA: AuthPageProbe? = null,
    val lastProbeB: AuthPageProbe? = null,
    val isInspectingAuth: Boolean = false,
    // Test 3: Browser Automation & Context Bridge
    val domProbeA: DomProbeSnapshot? = null,
    val domProbeB: DomProbeSnapshot? = null,
    val isProbingDom: Boolean = false,
    val bridgeDraft: String = "",
    val automationResults: AutomationResultsTable = AutomationResultsTable(),
    val continuation: ContinuationState = ContinuationState()
)

class IsolationViewModel(application: Application) : AndroidViewModel(application) {

    val controller = IsolationWebViewController(
        appContext = application.applicationContext,
        onControllerLog = { msg -> log(msg) },
        onPageDiagnosticEvent = { id, url, title, errorMsg ->
            handlePageDiagnosticEvent(id, url, title, errorMsg)
        }
    )

    val browserStates: StateFlow<Map<ProfileId, BrowserControlState>> = controller.browserStates
    val recreationGenerations: StateFlow<Map<ProfileId, Int>> = controller.recreationGenerations

    private val initialEnv = controller.inspectEnvironment()

    private val _uiState = MutableStateFlow(
        IsolationUiState(
            environment = initialEnv,
            results = IsolationResultsTable(
                multiProfileApi = if (initialEnv.multiProfileAvailable) {
                    TestOutcome.AVAILABLE
                } else {
                    TestOutcome.UNAVAILABLE
                }
            ),
            details = mapOf(
                ROW_MULTI_PROFILE to if (initialEnv.multiProfileAvailable) {
                    "WebViewFeature.MULTI_PROFILE supported (${initialEnv.webViewPackage} ${initialEnv.webViewVersion})"
                } else {
                    initialEnv.unavailableReason ?: "MULTI_PROFILE unsupported"
                }
            )
        )
    )
    val uiState: StateFlow<IsolationUiState> = _uiState.asStateFlow()

    val automationEngine: AutomationEngine by lazy {
        AutomationEngine(
            controller = controller,
            scope = viewModelScope,
            uiState = _uiState,
            log = { msg -> log(msg) }
        )
    }

    private val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    init {
        log("Device: ${initialEnv.deviceName} | Android ${initialEnv.androidVersion} (API ${initialEnv.sdkInt})")
        log("WebView: ${initialEnv.webViewPackage} v${initialEnv.webViewVersion}")
        log("AndroidX WebKit: ${initialEnv.androidxWebKitVersion}")
        log("WebViewFeature.MULTI_PROFILE: ${if (initialEnv.multiProfileAvailable) "AVAILABLE" else "UNAVAILABLE"}")
        initialEnv.unavailableReason?.let { log("WARNING: $it") }
    }

    fun runAllTests() {
        if (_uiState.value.isRunningTests) return

        viewModelScope.launch {
            _uiState.update { it.copy(isRunningTests = true, currentStep = "Inspecting WebView environment...") }
            try {
                val env = controller.inspectEnvironment()
                _uiState.update {
                    it.copy(
                        environment = env,
                        results = IsolationResultsTable(
                            multiProfileApi = if (env.multiProfileAvailable) {
                                TestOutcome.AVAILABLE
                            } else {
                                TestOutcome.UNAVAILABLE
                            }
                        ),
                        details = mapOf(
                            ROW_MULTI_PROFILE to if (env.multiProfileAvailable) {
                                "WebViewFeature.MULTI_PROFILE supported (${env.webViewVersion})"
                            } else {
                                env.unavailableReason ?: "MULTI_PROFILE unavailable"
                            }
                        )
                    )
                }

                log("=== Starting Isolation Test Suite (Tests A–H) ===")

                if (!env.multiProfileAvailable) {
                    log("ABORT: Multi-Profile API is UNAVAILABLE. Refusing to fall back to shared WebViews.")
                    _uiState.update { state ->
                        state.copy(
                            results = IsolationResultsTable(
                                multiProfileApi = TestOutcome.UNAVAILABLE,
                                profileACreation = TestOutcome.UNAVAILABLE,
                                profileBCreation = TestOutcome.UNAVAILABLE,
                                cookieIsolationAtoB = TestOutcome.UNAVAILABLE,
                                cookieIsolationBtoA = TestOutcome.UNAVAILABLE,
                                localStorageIsolation = TestOutcome.UNAVAILABLE,
                                indexedDbIsolation = TestOutcome.UNAVAILABLE,
                                profileAClearIsolation = TestOutcome.UNAVAILABLE,
                                profileBClearIsolation = TestOutcome.UNAVAILABLE,
                                profilePersistence = TestOutcome.UNAVAILABLE
                            ),
                            details = state.details + mapOf(
                                ROW_PROFILE_A to "Blocked: MULTI_PROFILE UNAVAILABLE",
                                ROW_PROFILE_B to "Blocked: MULTI_PROFILE UNAVAILABLE"
                            )
                        )
                    }
                    return@launch
                }

                // -------------------------------------------------------------
                // Test A — Profile Creation
                // -------------------------------------------------------------
                setStep("Test A: Verifying Profile A & Profile B creation...")
                withContext(Dispatchers.Main) {
                    controller.getOrCreateWebView(ProfileId.PROFILE_A)
                    controller.getOrCreateWebView(ProfileId.PROFILE_B)
                }
                delay(200L)

                val stateA = controller.browserStates.value[ProfileId.PROFILE_A]
                val stateB = controller.browserStates.value[ProfileId.PROFILE_B]
                val profileAOk = stateA?.profileCreatedOk == true && stateA.boundProfileName == ProfileId.PROFILE_A.profileName
                val profileBOk = stateB?.profileCreatedOk == true && stateB.boundProfileName == ProfileId.PROFILE_B.profileName

                val profileAOutcome = if (profileAOk) TestOutcome.PASS else TestOutcome.FAIL
                val profileBOutcome = if (profileBOk) TestOutcome.PASS else TestOutcome.FAIL
                val profileADetail = if (profileAOk) {
                    "Bound & verified via WebViewCompat.getProfile() == '${stateA?.boundProfileName}'"
                } else {
                    "Failed: ${stateA?.profileError ?: "bound='${stateA?.boundProfileName}'"}"
                }
                val profileBDetail = if (profileBOk) {
                    "Bound & verified via WebViewCompat.getProfile() == '${stateB?.boundProfileName}'"
                } else {
                    "Failed: ${stateB?.profileError ?: "bound='${stateB?.boundProfileName}'"}"
                }

                updateResult(ROW_PROFILE_A, profileADetail) { it.copy(profileACreation = profileAOutcome) }
                updateResult(ROW_PROFILE_B, profileBDetail) { it.copy(profileBCreation = profileBOutcome) }
                log("Test A [Profile A]: ${profileAOutcome.displayText} — $profileADetail")
                log("Test A [Profile B]: ${profileBOutcome.displayText} — $profileBDetail")

                if (!profileAOk || !profileBOk) {
                    log("ABORT: Profile creation failed; skipping storage isolation tests.")
                    return@launch
                }

                // Clean baseline before running Tests B–H
                setStep("Resetting clean baseline for Profile A & Profile B...")
                controller.clearProfileOnly(ProfileId.PROFILE_A)
                controller.clearProfileOnly(ProfileId.PROFILE_B)
                delay(350L)
                reloadBothAndAwaitReady()

                // -------------------------------------------------------------
                // Test B — Cookie Isolation A → B
                // -------------------------------------------------------------
                setStep("Test B: Testing Cookie isolation (A → B)...")
                val wroteCkA = controller.writeCookie(
                    ProfileId.PROFILE_A,
                    IsolationTestHtml.COOKIE_KEY_A,
                    IsolationTestHtml.COOKIE_VAL_A
                )
                delay(200L)
                val snapB1 = readBothSnapshots()
                val evalB = if (!wroteCkA) {
                    EvaluationOutput(TestOutcome.FAIL, "Failed to execute cookie write in Browser A")
                } else {
                    IsolationEvaluator.evaluateCookieAtoB(snapB1.first, snapB1.second)
                }
                updateResult(ROW_COOKIE_A_TO_B, evalB.detail) { it.copy(cookieIsolationAtoB = evalB.outcome) }
                log("Test B [Cookie A→B]: ${evalB.outcome.displayText} — ${evalB.detail}")

                // -------------------------------------------------------------
                // Test C — Cookie Isolation B → A
                // -------------------------------------------------------------
                setStep("Test C: Testing Cookie isolation (B → A)...")
                val wroteCkB = controller.writeCookie(
                    ProfileId.PROFILE_B,
                    IsolationTestHtml.COOKIE_KEY_B,
                    IsolationTestHtml.COOKIE_VAL_B
                )
                delay(200L)
                val snapC = readBothSnapshots()
                val evalC = if (!wroteCkB) {
                    EvaluationOutput(TestOutcome.FAIL, "Failed to execute cookie write in Browser B")
                } else {
                    IsolationEvaluator.evaluateCookieBtoA(snapC.first, snapC.second)
                }
                updateResult(ROW_COOKIE_B_TO_A, evalC.detail) { it.copy(cookieIsolationBtoA = evalC.outcome) }
                log("Test C [Cookie B→A]: ${evalC.outcome.displayText} — ${evalC.detail}")

                // -------------------------------------------------------------
                // Test D — LocalStorage Isolation
                // -------------------------------------------------------------
                setStep("Test D: Testing LocalStorage isolation...")
                controller.writeLocalStorage(ProfileId.PROFILE_A, IsolationTestHtml.LS_KEY_A, IsolationTestHtml.LS_VAL_A)
                controller.writeLocalStorage(ProfileId.PROFILE_B, IsolationTestHtml.LS_KEY_B, IsolationTestHtml.LS_VAL_B)
                delay(200L)
                val snapD = readBothSnapshots()
                val evalD = IsolationEvaluator.evaluateLocalStorageIsolation(snapD.first, snapD.second)
                updateResult(ROW_LOCAL_STORAGE, evalD.detail) { it.copy(localStorageIsolation = evalD.outcome) }
                log("Test D [LocalStorage]: ${evalD.outcome.displayText} — ${evalD.detail}")

                // -------------------------------------------------------------
                // Test E — IndexedDB Isolation
                // -------------------------------------------------------------
                setStep("Test E: Testing IndexedDB isolation...")
                controller.writeIndexedDb(ProfileId.PROFILE_A, IsolationTestHtml.IDB_KEY_A, IsolationTestHtml.IDB_VAL_A)
                controller.writeIndexedDb(ProfileId.PROFILE_B, IsolationTestHtml.IDB_KEY_B, IsolationTestHtml.IDB_VAL_B)
                delay(250L)
                val snapE = readBothSnapshots()
                val evalE = IsolationEvaluator.evaluateIndexedDbIsolation(snapE.first, snapE.second)
                updateResult(ROW_INDEXED_DB, evalE.detail) { it.copy(indexedDbIsolation = evalE.outcome) }
                log("Test E [IndexedDB]: ${evalE.outcome.displayText} — ${evalE.detail}")

                // -------------------------------------------------------------
                // Test F — Clear Profile A Isolation
                // -------------------------------------------------------------
                setStep("Test F: Clearing Profile A only & verifying Profile B intact...")
                val (clearAOk, clearAMsg) = controller.clearProfileOnly(ProfileId.PROFILE_A)
                log("Clear Profile A: $clearAMsg")
                delay(400L)
                reloadBothAndAwaitReady()
                val snapF = readBothSnapshots()
                val evalF = if (!clearAOk) {
                    EvaluationOutput(TestOutcome.FAIL, clearAMsg)
                } else {
                    IsolationEvaluator.evaluateClearProfileA(snapF.first, snapF.second)
                }
                updateResult(ROW_CLEAR_A, evalF.detail) { it.copy(profileAClearIsolation = evalF.outcome) }
                log("Test F [Clear Profile A]: ${evalF.outcome.displayText} — ${evalF.detail}")

                // -------------------------------------------------------------
                // Test G — Clear Profile B Isolation
                // -------------------------------------------------------------
                setStep("Test G: Repopulating A, clearing Profile B only & verifying Profile A intact...")
                populateProfile(ProfileId.PROFILE_A)
                delay(250L)
                val (clearBOk, clearBMsg) = controller.clearProfileOnly(ProfileId.PROFILE_B)
                log("Clear Profile B: $clearBMsg")
                delay(400L)
                reloadBothAndAwaitReady()
                val snapG = readBothSnapshots()
                val evalG = if (!clearBOk) {
                    EvaluationOutput(TestOutcome.FAIL, clearBMsg)
                } else {
                    IsolationEvaluator.evaluateClearProfileB(snapG.first, snapG.second)
                }
                updateResult(ROW_CLEAR_B, evalG.detail) { it.copy(profileBClearIsolation = evalG.outcome) }
                log("Test G [Clear Profile B]: ${evalG.outcome.displayText} — ${evalG.detail}")

                // -------------------------------------------------------------
                // Test H — Persistence Across Destroy & Recreate
                // -------------------------------------------------------------
                setStep("Test H: Writing both profiles, destroying & recreating WebViews...")
                populateProfile(ProfileId.PROFILE_A)
                populateProfile(ProfileId.PROFILE_B)
                controller.flushProfileCookies(ProfileId.PROFILE_A)
                controller.flushProfileCookies(ProfileId.PROFILE_B)
                delay(300L)

                controller.destroyAndRecreateBothWebViews()
                delay(300L)
                val readyA = controller.awaitPageReady(ProfileId.PROFILE_A)
                val readyB = controller.awaitPageReady(ProfileId.PROFILE_B)
                log("Test H recreated pages ready: A=$readyA, B=$readyB")

                val snapH = readBothSnapshots()
                val evalH = IsolationEvaluator.evaluatePersistence(snapH.first, snapH.second)
                updateResult(ROW_PERSISTENCE, evalH.detail) { it.copy(profilePersistence = evalH.outcome) }
                log("Test H [Persistence]: ${evalH.outcome.displayText} — ${evalH.detail}")
                log("TIP: Force-close & relaunch app now, then tap 'Re-Read Persistence' to verify full process restart.")
                log("=== Isolation Test Suite Complete ===")
            } finally {
                _uiState.update { it.copy(isRunningTests = false, currentStep = null) }
            }
        }
    }

    fun clearProfile(id: ProfileId) {
        if (_uiState.value.isRunningTests) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningTests = true, currentStep = "Clearing ${id.profileName}...") }
            try {
                val (_, msg) = controller.clearProfileOnly(id)
                log("Manual Clear [${id.profileName}]: $msg")
                delay(350L)
                reloadBothAndAwaitReady()
                val (snapA, snapB) = readBothSnapshots()
                log("After clearing ${id.profileName} -> A(ckA='${snapA.cookieA}',lsA='${snapA.lsA}',idbA='${snapA.idbA}') | B(ckB='${snapB.cookieB}',lsB='${snapB.lsB}',idbB='${snapB.idbB}')")
            } finally {
                _uiState.update { it.copy(isRunningTests = false, currentStep = null) }
            }
        }
    }

    /**
     * Reads both profiles WITHOUT writing anything — intended for manual verification
     * after the user force-closes and reopens the app (Test H cold-start persistence).
     */
    fun reReadPersistenceAfterRestart() {
        if (_uiState.value.isRunningTests) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningTests = true, currentStep = "Reading persisted state without writing...") }
            try {
                if (!_uiState.value.environment.multiProfileAvailable) {
                    log("Re-Read aborted: MULTI_PROFILE UNAVAILABLE.")
                    return@launch
                }
                val readyA = controller.awaitPageReady(ProfileId.PROFILE_A)
                val readyB = controller.awaitPageReady(ProfileId.PROFILE_B)
                if (!readyA || !readyB) {
                    reloadBothAndAwaitReady()
                }
                val (snapA, snapB) = readBothSnapshots()
                val eval = IsolationEvaluator.evaluatePersistence(snapA, snapB)
                updateResult(ROW_PERSISTENCE, "Cold re-read: ${eval.detail}") {
                    it.copy(profilePersistence = eval.outcome)
                }
                log("Cold Re-Read [Persistence]: ${eval.outcome.displayText} — ${eval.detail}")
            } finally {
                _uiState.update { it.copy(isRunningTests = false, currentStep = null) }
            }
        }
    }

    fun loadAiService(profileId: ProfileId, service: AiService) {
        _uiState.update { state ->
            if (profileId == ProfileId.PROFILE_A) {
                state.copy(activeServiceA = service)
            } else {
                state.copy(activeServiceB = service)
            }
        }
        controller.loadUrl(profileId, service.url)
    }

    fun loadAiServiceInBoth(service: AiService) {
        _uiState.update { it.copy(activeServiceA = service, activeServiceB = service) }
        controller.loadUrl(ProfileId.PROFILE_A, service.url)
        controller.loadUrl(ProfileId.PROFILE_B, service.url)
    }

    fun inspectBothAuthStates() {
        if (_uiState.value.isInspectingAuth) return
        viewModelScope.launch {
            _uiState.update { it.copy(isInspectingAuth = true) }
            try {
                val probeA = controller.inspectAuthPage(ProfileId.PROFILE_A)
                val probeB = controller.inspectAuthPage(ProfileId.PROFILE_B)
                _uiState.update { it.copy(lastProbeA = probeA, lastProbeB = probeB) }
                applyAuthProbe(probeA)
                applyAuthProbe(probeB)
            } finally {
                _uiState.update { it.copy(isInspectingAuth = false) }
            }
        }
    }

    fun cycleServiceCheck(service: AiService, field: AuthCheckField) {
        _uiState.update { state ->
            val current = state.authReports[service] ?: ServiceAuthReport(service)
            val updated = when (field) {
                AuthCheckField.PAGE_LOADED -> current.copy(pageLoaded = current.pageLoaded.nextManualStatus())
                AuthCheckField.GOOGLE_OAUTH -> current.copy(googleOAuth = current.googleOAuth.nextManualStatus())
                AuthCheckField.EMAIL_PASSWORD -> current.copy(emailPasswordLogin = current.emailPasswordLogin.nextManualStatus())
                AuthCheckField.PASSKEY_2FA -> current.copy(passkeyAnd2fa = current.passkeyAnd2fa.nextManualStatus())
                AuthCheckField.DUAL_PROFILE -> current.copy(dualProfileIndependent = current.dualProfileIndependent.nextManualStatus())
                AuthCheckField.SURVIVES_RESTART -> current.copy(survivesRestart = current.survivesRestart.nextManualStatus())
            }
            state.copy(authReports = state.authReports + (service to updated))
        }
    }

    private fun handlePageDiagnosticEvent(
        id: ProfileId,
        url: String,
        title: String,
        errorMsg: String?
    ) {
        val state = _uiState.value
        val activeForPane = if (id == ProfileId.PROFILE_A) state.activeServiceA else state.activeServiceB
        val matched = AuthBlockerDetector.matchServiceByUrl(url) ?: activeForPane ?: return

        val isDisallowedUa = AuthBlockerDetector.detectDisallowedUserAgent(url, title, errorMsg.orEmpty())
        val isBot = AuthBlockerDetector.detectBotChallenge(title, errorMsg.orEmpty())

        _uiState.update { current ->
            val rep = current.authReports[matched] ?: ServiceAuthReport(matched)
            val newBlockers = rep.detectedBlockers.toMutableList()
            if (isDisallowedUa) {
                val tag = "[${id.label}] Google OAuth 403 disallowed_useragent detected"
                if (tag !in newBlockers) newBlockers.add(tag)
            }
            if (isBot) {
                val tag = "[${id.label}] Bot / Cloudflare challenge detected ('$title')"
                if (tag !in newBlockers) newBlockers.add(tag)
            }
            if (!errorMsg.isNullOrBlank()) {
                val tag = "[${id.label}] $errorMsg"
                if (tag !in newBlockers) newBlockers.add(tag.take(140))
            }

            val updated = rep.copy(
                pageLoaded = if (errorMsg == null && rep.pageLoaded == AuthCheckStatus.NOT_TESTED) {
                    AuthCheckStatus.PASS
                } else {
                    rep.pageLoaded
                },
                googleOAuth = if (isDisallowedUa) AuthCheckStatus.BLOCKED else rep.googleOAuth,
                lastObservedUrlA = if (id == ProfileId.PROFILE_A) url else rep.lastObservedUrlA,
                lastObservedUrlB = if (id == ProfileId.PROFILE_B) url else rep.lastObservedUrlB,
                detectedBlockers = newBlockers.takeLast(8)
            )
            current.copy(authReports = current.authReports + (matched to updated))
        }

        if (isDisallowedUa) {
            log("AUTH BLOCKER [${id.profileName} / ${matched.displayName}]: 403 disallowed_useragent detected!")
        } else if (isBot) {
            log("AUTH CHALLENGE [${id.profileName} / ${matched.displayName}]: Bot/Cloudflare challenge ('$title')")
        }
    }

    private fun applyAuthProbe(probe: AuthPageProbe) {
        if (probe.probeError != null) {
            log("Auth Probe [${probe.profileId.profileName}]: ERROR — ${probe.probeError}")
            return
        }
        val state = _uiState.value
        val activeForPane = if (probe.profileId == ProfileId.PROFILE_A) state.activeServiceA else state.activeServiceB
        val matched = AuthBlockerDetector.matchServiceByUrl(probe.url) ?: activeForPane

        log(
            "Auth Probe [${probe.profileId.profileName}]: host=${probe.host}, title='${probe.title.take(40)}', " +
                "cookies=${probe.cookieCount}, disallowedUA=${probe.hasDisallowedUserAgent}, " +
                "botChallenge=${probe.hasBotChallenge}, emailForm=${probe.hasEmailOrPasswordForm}, " +
                "chatComposer=${probe.hasChatComposer}"
        )

        if (matched == null) return
        _uiState.update { current ->
            val rep = current.authReports[matched] ?: ServiceAuthReport(matched)
            val blockers = rep.detectedBlockers.toMutableList()
            if (probe.hasDisallowedUserAgent) {
                val note = "[${probe.profileId.label}] 403 disallowed_useragent on ${probe.host}"
                if (note !in blockers) blockers.add(note)
            }
            if (probe.hasBotChallenge) {
                val note = "[${probe.profileId.label}] Bot/Cloudflare challenge on ${probe.host}"
                if (note !in blockers) blockers.add(note)
            }
            val updated = rep.copy(
                pageLoaded = if (probe.host.isNotBlank() && rep.pageLoaded == AuthCheckStatus.NOT_TESTED) {
                    AuthCheckStatus.PASS
                } else {
                    rep.pageLoaded
                },
                googleOAuth = if (probe.hasDisallowedUserAgent) AuthCheckStatus.BLOCKED else rep.googleOAuth,
                lastObservedUrlA = if (probe.profileId == ProfileId.PROFILE_A) probe.url else rep.lastObservedUrlA,
                lastObservedUrlB = if (probe.profileId == ProfileId.PROFILE_B) probe.url else rep.lastObservedUrlB,
                detectedBlockers = blockers.takeLast(8)
            )
            current.copy(authReports = current.authReports + (matched to updated))
        }
    }

    fun buildDiagnosticReport(): String = AuthReportFormatter.formatCombinedReport(_uiState.value)

    private suspend fun populateProfile(id: ProfileId) {
        if (id == ProfileId.PROFILE_A) {
            controller.writeCookie(id, IsolationTestHtml.COOKIE_KEY_A, IsolationTestHtml.COOKIE_VAL_A)
            controller.writeLocalStorage(id, IsolationTestHtml.LS_KEY_A, IsolationTestHtml.LS_VAL_A)
            controller.writeIndexedDb(id, IsolationTestHtml.IDB_KEY_A, IsolationTestHtml.IDB_VAL_A)
        } else {
            controller.writeCookie(id, IsolationTestHtml.COOKIE_KEY_B, IsolationTestHtml.COOKIE_VAL_B)
            controller.writeLocalStorage(id, IsolationTestHtml.LS_KEY_B, IsolationTestHtml.LS_VAL_B)
            controller.writeIndexedDb(id, IsolationTestHtml.IDB_KEY_B, IsolationTestHtml.IDB_VAL_B)
        }
    }

    private suspend fun reloadBothAndAwaitReady() {
        withContext(Dispatchers.Main) {
            controller.loadTestPage(ProfileId.PROFILE_A)
            controller.loadTestPage(ProfileId.PROFILE_B)
        }
        delay(250L)
        val okA = controller.awaitPageReady(ProfileId.PROFILE_A)
        val okB = controller.awaitPageReady(ProfileId.PROFILE_B)
        if (!okA || !okB) {
            log("WARN: Test page readiness check -> A=$okA, B=$okB")
        }
    }

    private suspend fun readBothSnapshots(): Pair<BrowserStorageSnapshot, BrowserStorageSnapshot> {
        val a = controller.readFullSnapshot(ProfileId.PROFILE_A)
        val b = controller.readFullSnapshot(ProfileId.PROFILE_B)
        return a to b
    }

    private fun setStep(label: String) {
        _uiState.update { it.copy(currentStep = label) }
    }

    private fun updateResult(
        rowKey: String,
        detail: String,
        transform: (IsolationResultsTable) -> IsolationResultsTable
    ) {
        _uiState.update { state ->
            state.copy(
                results = transform(state.results),
                details = state.details + (rowKey to detail)
            )
        }
    }

    private fun log(message: String) {
        val stamp = timeFmt.format(Date())
        _uiState.update { state ->
            state.copy(logs = (state.logs + "[$stamp] $message").takeLast(120))
        }
    }

    override fun onCleared() {
        super.onCleared()
        automationEngine.stopAutoContinuation("ViewModel cleared")
        controller.destroyAll()
    }

    companion object {
        const val ROW_MULTI_PROFILE = "multi_profile"
        const val ROW_PROFILE_A = "profile_a"
        const val ROW_PROFILE_B = "profile_b"
        const val ROW_COOKIE_A_TO_B = "cookie_a_to_b"
        const val ROW_COOKIE_B_TO_A = "cookie_b_to_a"
        const val ROW_LOCAL_STORAGE = "local_storage"
        const val ROW_INDEXED_DB = "indexed_db"
        const val ROW_CLEAR_A = "clear_a"
        const val ROW_CLEAR_B = "clear_b"
        const val ROW_PERSISTENCE = "persistence"
    }
}
