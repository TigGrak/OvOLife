package com.sztu.life.campuscard

import com.sztu.life.net.SessionExpiredException
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CampusCardFreshnessTest {
    private class Fixture(val scope: TestScope) {
        var frozen = 0L
        val now: Long get() = frozen + scope.testScheduler.currentTime
        var session = true
        var calls = 0
        var clears = 0
        var failure: Exception? = null
        var gate: CompletableDeferred<Unit>? = null
        val controller = CampusCardController(
            scope = scope.backgroundScope,
            hasSession = { session },
            fetch = {
                val n = ++calls
                gate?.let { g -> withContext(NonCancellable) { g.await() } }
                failure?.let { throw it }
                CampusCardSnapshot("demo-balance", qrPayload = "fixture-" + n)
            },
            clearSession = { session = false; clears++ },
            elapsedMs = { now },
            reportError = {},
        )
        fun ready() = (controller.state.value as CampusCardState.Ready).data
        fun open() { controller.onCardVisible(); scope.runCurrent() }
    }

    @Test fun consentWaitsForExistingRestoreAndOnlyPromptsWhenLoggedOut() = runTest {
        val valid = Fixture(this)
        valid.controller.restoreSession()
        assertFalse(valid.controller.needsLoginAfterConsent())
        assertEquals(1, valid.calls)
        assertFalse(valid.controller.needsLoginAfterConsent())
        assertEquals(1, valid.calls)
        val offline = Fixture(this).apply { failure = IOException() }
        assertFalse(offline.controller.needsLoginAfterConsent())
        val expired = Fixture(this).apply { failure = SessionExpiredException() }
        assertTrue(expired.controller.needsLoginAfterConsent())
        assertTrue(Fixture(this).apply { session = false }.controller.needsLoginAfterConsent())
    }

    @Test fun stoppedUiSkipsIdleFetchesAndResumesOnceAtExpiry() = runTest {
        val f = Fixture(this)
        f.open()
        f.controller.onAppStopped()
        advanceTimeBy(3_600_000); runCurrent()
        assertEquals(1, f.calls)
        f.controller.onAppResumed()
        f.controller.onCardVisible()
        runCurrent()
        assertEquals(2, f.calls)
        assertEquals("fixture-2", f.ready().qrPayload)
        advanceTimeBy(60_000); runCurrent()
        assertEquals(3, f.calls)
    }

    @Test fun backgroundCompletionCannotRestartTimerOrExtendExpiry() = runTest {
        val f = Fixture(this)
        f.open()
        val gate = CompletableDeferred<Unit>()
        f.gate = gate
        f.controller.refresh(); runCurrent()
        f.controller.onAppStopped()
        gate.complete(Unit); runCurrent()
        advanceTimeBy(50_000); runCurrent()
        f.controller.onAppResumed(); runCurrent()
        assertEquals(2, f.calls)
        advanceTimeBy(10_000); runCurrent()
        assertEquals(3, f.calls)
    }

    @Test fun processPollsEverySixtySecondsAfterCardOpenedWithoutAnyFurtherUiEvents() = runTest {
        val f = Fixture(this)
        f.open()
        assertEquals("fixture-1", f.ready().qrPayload)
        advanceTimeBy(59_999L); runCurrent()
        assertEquals(1, f.calls)
        advanceTimeBy(1); runCurrent()
        assertEquals("fixture-2", f.ready().qrPayload)
        advanceTimeBy(60_000); runCurrent()
        assertEquals("fixture-3", f.ready().qrPayload)
    }

    @Test fun frozenProcessWarmWidgetAndResumeImmediatelyHideOldCodeAndCoalesce() = runTest {
        val f = Fixture(this)
        f.open()
        f.frozen = 60_000 // elapsedRealtime includes sleep; the process timer did not run
        val gate = CompletableDeferred<Unit>()
        f.gate = gate
        f.controller.onAppResumed()
        f.controller.onCardVisible()
        assertEquals("fixture-1", f.ready().qrPayload) // veil input only, never fresh
        assertTrue(f.ready().refreshing)
        assertFalse(f.ready().freshAt(f.now))
        runCurrent()
        f.controller.onCardVisible(); f.controller.refresh(); runCurrent()
        assertEquals(2, f.calls)
        gate.complete(Unit); runCurrent()
        assertEquals("fixture-2", f.ready().qrPayload)
        assertEquals(60_000L, f.ready().updatedAtElapsedMs)
        f.controller.onAppResumed(); runCurrent()
        assertEquals(2, f.calls)
    }

    @Test fun startupPrefetchDoesNotPollUntilOpenedAndFreshResumeDoesNotReplaceCode() = runTest {
        val f = Fixture(this)
        f.controller.restoreSession(); runCurrent()
        advanceTimeBy(150_000L); runCurrent(); f.controller.onAppResumed(); runCurrent()
        assertEquals(1, f.calls)
        f.open()
        assertEquals(2, f.calls)
        advanceTimeBy(59_999L); f.controller.onAppResumed(); f.controller.onCardVisible(); runCurrent()
        assertEquals(2, f.calls)
        advanceTimeBy(1); runCurrent()
        assertEquals(3, f.calls)
    }

    @Test fun failedRefreshCannotExtendLifetimeOrRestoreExpiredBitmap() = runTest {
        val f = Fixture(this); f.open()
        advanceTimeBy(10_000L); f.failure = IOException("synthetic offline")
        f.controller.refresh(); runCurrent()
        assertEquals("fixture-1", f.ready().qrPayload) // still within its own lifetime
        assertEquals(0L, f.ready().updatedAtElapsedMs)
        advanceTimeBy(50_000L); runCurrent()
        assertFalse(f.ready().refreshing)
        assertNull(f.ready().qrPayload)
        assertTrue(f.ready().qrImageBase64.isEmpty())
        assertEquals("demo-balance", f.ready().balance)
        assertEquals(3, f.calls)
        f.failure = null; f.controller.onAppResumed(); runCurrent()
        assertEquals("fixture-4", f.ready().qrPayload)
        assertEquals(60_000L, f.ready().updatedAtElapsedMs)
    }

    @Test fun slowManualRequestKeepsOnlyACoveredExpiredPreviewAtDeadline() = runTest {
        val f = Fixture(this); f.open()
        advanceTimeBy(50_000)
        val gate = CompletableDeferred<Unit>()
        f.gate = gate; f.controller.refresh(); runCurrent()
        assertTrue(f.ready().refreshing)
        assertEquals("fixture-1", f.ready().qrPayload)
        advanceTimeBy(10_000); runCurrent()
        assertEquals("fixture-1", f.ready().qrPayload)
        assertFalse(f.ready().freshAt(f.now))
        assertTrue(f.ready().refreshing)
        assertEquals(2, f.calls)
        gate.complete(Unit); runCurrent()
        assertEquals("fixture-2", f.ready().qrPayload)
    }

    @Test fun noSessionOrExpiredSessionNeverPolls() = runTest {
        val f = Fixture(this)
        f.session = false; f.open()
        assertSame(CampusCardState.LoggedOut, f.controller.state.value)
        advanceTimeBy(200_000); runCurrent()
        assertEquals(0, f.calls)
        f.session = true; f.controller.refresh(); runCurrent()
        f.failure = SessionExpiredException("synthetic expiry")
        advanceTimeBy(60_000L); runCurrent()
        assertEquals(1, f.clears)
        assertSame(CampusCardState.LoggedOut, f.controller.state.value)
        advanceTimeBy(200_000L); f.controller.onAppResumed(); runCurrent()
        assertEquals(2, f.calls)
    }

    @Test fun logoutDiscardsOldInFlightCompletionAndDoesNotRestartPolling() = runTest {
        val f = Fixture(this); f.open()
        val gate = CompletableDeferred<Unit>()
        f.gate = gate; f.controller.refresh(); runCurrent()
        f.controller.logout()
        gate.complete(Unit); runCurrent()
        assertSame(CampusCardState.LoggedOut, f.controller.state.value)
        advanceTimeBy(200_000L); runCurrent()
        assertEquals(2, f.calls); assertEquals(1, f.clears)
    }

    @Test fun freezeAcrossDeadlineDuringAlreadyActiveFetchNeverRevealsOldCode() = runTest {
        val f = Fixture(this); f.open()
        val gate = CompletableDeferred<Unit>()
        f.gate = gate; f.controller.refresh(); runCurrent()
        f.frozen = 601_000L; f.controller.onAppResumed(); runCurrent()
        assertEquals("fixture-1", f.ready().qrPayload)
        assertTrue(f.ready().refreshing)
        assertFalse(f.ready().freshAt(f.now))
        assertEquals(2, f.calls)
        f.failure = IOException("synthetic late failure")
        gate.complete(Unit); runCurrent()
        assertNull(f.ready().qrPayload)
        assertFalse(f.ready().refreshing)
    }
}
