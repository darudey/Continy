package com.example.isolation

enum class ProfileId(
    val profileName: String,
    val label: String
) {
    PROFILE_A("profile_A", "Browser A"),
    PROFILE_B("profile_B", "Browser B")
}

enum class TestOutcome(val displayText: String) {
    NOT_RUN("NOT RUN"),
    AVAILABLE("AVAILABLE"),
    UNAVAILABLE("UNAVAILABLE"),
    PASS("PASS"),
    FAIL("FAIL"),
    UNKNOWN("UNKNOWN")
}

data class EnvironmentInfo(
    val deviceName: String,
    val androidVersion: String,
    val sdkInt: Int,
    val webViewPackage: String,
    val webViewVersion: String,
    val androidxWebKitVersion: String,
    val multiProfileAvailable: Boolean,
    val unavailableReason: String?
)

data class BrowserStorageSnapshot(
    val rawCookie: String = "",
    val cookieA: String = "",
    val cookieB: String = "",
    val lsA: String = "",
    val lsB: String = "",
    val idbA: String = "",
    val idbB: String = "",
    val idbError: String = "",
    val idbOpDone: Boolean = false,
    val idbReadDone: Boolean = false,
    val probeError: String? = null
)

data class IsolationResultsTable(
    val multiProfileApi: TestOutcome = TestOutcome.NOT_RUN,
    val profileACreation: TestOutcome = TestOutcome.NOT_RUN,
    val profileBCreation: TestOutcome = TestOutcome.NOT_RUN,
    val cookieIsolationAtoB: TestOutcome = TestOutcome.NOT_RUN,
    val cookieIsolationBtoA: TestOutcome = TestOutcome.NOT_RUN,
    val localStorageIsolation: TestOutcome = TestOutcome.NOT_RUN,
    val indexedDbIsolation: TestOutcome = TestOutcome.NOT_RUN,
    val profileAClearIsolation: TestOutcome = TestOutcome.NOT_RUN,
    val profileBClearIsolation: TestOutcome = TestOutcome.NOT_RUN,
    val profilePersistence: TestOutcome = TestOutcome.NOT_RUN
)

data class EvaluationOutput(
    val outcome: TestOutcome,
    val detail: String
)

/**
 * Pure deterministic evaluator for Isolation Tests B through H.
 * Never hardcodes PASS — evaluates strictly against observed snapshots from Browser A and Browser B.
 */
object IsolationEvaluator {

    fun evaluateCookieAtoB(
        snapA: BrowserStorageSnapshot,
        snapB: BrowserStorageSnapshot
    ): EvaluationOutput {
        if (snapA.probeError != null || snapB.probeError != null) {
            return EvaluationOutput(
                TestOutcome.UNKNOWN,
                "Probe error: A=${snapA.probeError}, B=${snapB.probeError}"
            )
        }
        val aHasA = snapA.cookieA == IsolationTestHtml.COOKIE_VAL_A
        val bSeesA = snapB.cookieA.isNotEmpty() || snapB.rawCookie.contains(IsolationTestHtml.COOKIE_KEY_A)
        return when {
            !aHasA -> EvaluationOutput(
                TestOutcome.FAIL,
                "Browser A failed to store '${IsolationTestHtml.COOKIE_KEY_A}' (saw '${snapA.cookieA}')"
            )
            bSeesA -> EvaluationOutput(
                TestOutcome.FAIL,
                "COOKIE LEAK A→B: Browser B saw '${snapB.cookieA}' (raw='${snapB.rawCookie}')"
            )
            else -> EvaluationOutput(
                TestOutcome.PASS,
                "A='${snapA.cookieA}', B does not see '${IsolationTestHtml.COOKIE_KEY_A}'"
            )
        }
    }

    fun evaluateCookieBtoA(
        snapA: BrowserStorageSnapshot,
        snapB: BrowserStorageSnapshot
    ): EvaluationOutput {
        if (snapA.probeError != null || snapB.probeError != null) {
            return EvaluationOutput(
                TestOutcome.UNKNOWN,
                "Probe error: A=${snapA.probeError}, B=${snapB.probeError}"
            )
        }
        val bHasB = snapB.cookieB == IsolationTestHtml.COOKIE_VAL_B
        val aSeesB = snapA.cookieB.isNotEmpty() || snapA.rawCookie.contains(IsolationTestHtml.COOKIE_KEY_B)
        return when {
            !bHasB -> EvaluationOutput(
                TestOutcome.FAIL,
                "Browser B failed to store '${IsolationTestHtml.COOKIE_KEY_B}' (saw '${snapB.cookieB}')"
            )
            aSeesB -> EvaluationOutput(
                TestOutcome.FAIL,
                "COOKIE LEAK B→A: Browser A saw '${snapA.cookieB}' (raw='${snapA.rawCookie}')"
            )
            else -> EvaluationOutput(
                TestOutcome.PASS,
                "B='${snapB.cookieB}', A does not see '${IsolationTestHtml.COOKIE_KEY_B}'"
            )
        }
    }

    fun evaluateLocalStorageIsolation(
        snapA: BrowserStorageSnapshot,
        snapB: BrowserStorageSnapshot
    ): EvaluationOutput {
        if (snapA.probeError != null || snapB.probeError != null) {
            return EvaluationOutput(
                TestOutcome.UNKNOWN,
                "Probe error: A=${snapA.probeError}, B=${snapB.probeError}"
            )
        }
        val aOwn = snapA.lsA == IsolationTestHtml.LS_VAL_A
        val bOwn = snapB.lsB == IsolationTestHtml.LS_VAL_B
        val aLeakedFromB = snapA.lsB.isNotEmpty()
        val bLeakedFromA = snapB.lsA.isNotEmpty()
        return when {
            !aOwn || !bOwn -> EvaluationOutput(
                TestOutcome.FAIL,
                "Write check failed: A.lsA='${snapA.lsA}', B.lsB='${snapB.lsB}'"
            )
            aLeakedFromB || bLeakedFromA -> EvaluationOutput(
                TestOutcome.FAIL,
                "LOCALSTORAGE LEAK: A.lsB='${snapA.lsB}', B.lsA='${snapB.lsA}'"
            )
            else -> EvaluationOutput(
                TestOutcome.PASS,
                "A sees only '${snapA.lsA}', B sees only '${snapB.lsB}'"
            )
        }
    }

    fun evaluateIndexedDbIsolation(
        snapA: BrowserStorageSnapshot,
        snapB: BrowserStorageSnapshot
    ): EvaluationOutput {
        if (snapA.probeError != null || snapB.probeError != null) {
            return EvaluationOutput(
                TestOutcome.UNKNOWN,
                "Probe error: A=${snapA.probeError}, B=${snapB.probeError}"
            )
        }
        if (snapA.idbError.isNotEmpty() || snapB.idbError.isNotEmpty()) {
            return EvaluationOutput(
                TestOutcome.UNKNOWN,
                "IndexedDB API error: A='${snapA.idbError}', B='${snapB.idbError}'"
            )
        }
        val aOwn = snapA.idbA == IsolationTestHtml.IDB_VAL_A
        val bOwn = snapB.idbB == IsolationTestHtml.IDB_VAL_B
        val aLeakedFromB = snapA.idbB.isNotEmpty()
        val bLeakedFromA = snapB.idbA.isNotEmpty()
        return when {
            !aOwn || !bOwn -> EvaluationOutput(
                TestOutcome.FAIL,
                "IndexedDB write/read failed: A.idbA='${snapA.idbA}', B.idbB='${snapB.idbB}'"
            )
            aLeakedFromB || bLeakedFromA -> EvaluationOutput(
                TestOutcome.FAIL,
                "INDEXEDDB LEAK: A.idbB='${snapA.idbB}', B.idbA='${snapB.idbA}'"
            )
            else -> EvaluationOutput(
                TestOutcome.PASS,
                "A sees only '${snapA.idbA}', B sees only '${snapB.idbB}'"
            )
        }
    }

    fun evaluateClearProfileA(
        snapA: BrowserStorageSnapshot,
        snapB: BrowserStorageSnapshot
    ): EvaluationOutput {
        if (snapA.probeError != null || snapB.probeError != null) {
            return EvaluationOutput(TestOutcome.UNKNOWN, "Probe error after clearing Profile A")
        }
        val aCleared = snapA.cookieA.isEmpty() && snapA.lsA.isEmpty() && snapA.idbA.isEmpty()
        val bIntact = snapB.cookieB == IsolationTestHtml.COOKIE_VAL_B &&
            snapB.lsB == IsolationTestHtml.LS_VAL_B &&
            snapB.idbB == IsolationTestHtml.IDB_VAL_B
        return when {
            !aCleared -> EvaluationOutput(
                TestOutcome.FAIL,
                "Profile A data not fully cleared: ck='${snapA.cookieA}', ls='${snapA.lsA}', idb='${snapA.idbA}'"
            )
            !bIntact -> EvaluationOutput(
                TestOutcome.FAIL,
                "CROSS-CLEAR LEAK: Clearing A damaged Profile B (ck='${snapB.cookieB}', ls='${snapB.lsB}', idb='${snapB.idbB}')"
            )
            else -> EvaluationOutput(
                TestOutcome.PASS,
                "Profile A cleared completely; Profile B Cookie, LS & IDB remain intact"
            )
        }
    }

    fun evaluateClearProfileB(
        snapA: BrowserStorageSnapshot,
        snapB: BrowserStorageSnapshot
    ): EvaluationOutput {
        if (snapA.probeError != null || snapB.probeError != null) {
            return EvaluationOutput(TestOutcome.UNKNOWN, "Probe error after clearing Profile B")
        }
        val bCleared = snapB.cookieB.isEmpty() && snapB.lsB.isEmpty() && snapB.idbB.isEmpty()
        val aIntact = snapA.cookieA == IsolationTestHtml.COOKIE_VAL_A &&
            snapA.lsA == IsolationTestHtml.LS_VAL_A &&
            snapA.idbA == IsolationTestHtml.IDB_VAL_A
        return when {
            !bCleared -> EvaluationOutput(
                TestOutcome.FAIL,
                "Profile B data not fully cleared: ck='${snapB.cookieB}', ls='${snapB.lsB}', idb='${snapB.idbB}'"
            )
            !aIntact -> EvaluationOutput(
                TestOutcome.FAIL,
                "CROSS-CLEAR LEAK: Clearing B damaged Profile A (ck='${snapA.cookieA}', ls='${snapA.lsA}', idb='${snapA.idbA}')"
            )
            else -> EvaluationOutput(
                TestOutcome.PASS,
                "Profile B cleared completely; Profile A Cookie, LS & IDB remain intact"
            )
        }
    }

    fun evaluatePersistence(
        snapA: BrowserStorageSnapshot,
        snapB: BrowserStorageSnapshot
    ): EvaluationOutput {
        if (snapA.probeError != null || snapB.probeError != null) {
            return EvaluationOutput(TestOutcome.UNKNOWN, "Probe error after recreating WebViews")
        }
        val aRetainedOnlyA = snapA.cookieA == IsolationTestHtml.COOKIE_VAL_A &&
            snapA.lsA == IsolationTestHtml.LS_VAL_A &&
            snapA.idbA == IsolationTestHtml.IDB_VAL_A &&
            snapA.cookieB.isEmpty() && snapA.lsB.isEmpty() && snapA.idbB.isEmpty()

        val bRetainedOnlyB = snapB.cookieB == IsolationTestHtml.COOKIE_VAL_B &&
            snapB.lsB == IsolationTestHtml.LS_VAL_B &&
            snapB.idbB == IsolationTestHtml.IDB_VAL_B &&
            snapB.cookieA.isEmpty() && snapB.lsA.isEmpty() && snapB.idbA.isEmpty()

        return when {
            aRetainedOnlyA && bRetainedOnlyB -> EvaluationOutput(
                TestOutcome.PASS,
                "Recreated WebViews retained A & B data independently with zero cross-mixing"
            )
            else -> EvaluationOutput(
                TestOutcome.FAIL,
                "Persistence/mixing mismatch: A(ckA='${snapA.cookieA}',ckB='${snapA.cookieB}',lsA='${snapA.lsA}',idbA='${snapA.idbA}') | B(ckB='${snapB.cookieB}',ckA='${snapB.cookieA}',lsB='${snapB.lsB}',idbB='${snapB.idbB}')"
            )
        }
    }
}
