package com.sztu.life.campuscard

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import com.ovolife.app.ui.MainActivity
import com.ovolife.app.ui.widgetPageOnEntry
import com.sztu.life.widget.TodayTimetableWidgetProvider
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class CampusCardWidgetEntryTest {
    @Test fun actualWidgetIntentAndMainActivityEntryCoalesceWithResumeAfterFreeze() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = TodayTimetableWidgetProvider.campusCardWidgetIntent(context)
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals(Intent.FLAG_ACTIVITY_SINGLE_TOP, intent.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP)
        assertEquals(Intent.FLAG_ACTIVITY_CLEAR_TOP, intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val calls = AtomicInteger()
        val replacement = CompletableDeferred<Unit>()
        val clock = java.util.concurrent.atomic.AtomicLong(10_000L)
        val card = CampusCardController(scope, { true }, {
            val n = calls.incrementAndGet()
            if (n == 2) replacement.await()
            CampusCardSnapshot("synthetic", qrPayload = "fixture-" + n)
        }, {}, clock::get, {})
        try {
            assertEquals(0, widgetPageOnEntry(Intent().putExtra("page", 0), card))
            assertEquals(0, calls.get())
            assertEquals(1, widgetPageOnEntry(intent, card))
            withTimeout(5_000) { card.state.filterIsInstance<CampusCardState.Ready>().first { it.data.qrPayload == "fixture-1" } }
            clock.addAndGet(60_000) // process delay was frozen, monotonic elapsed time moved on
            assertEquals(1, widgetPageOnEntry(intent, card)) // warm onNewIntent
            card.onAppResumed()
            val pending = (card.state.value as CampusCardState.Ready).data
            assertTrue(pending.refreshing)
            assertEquals("fixture-1", pending.qrPayload)
            assertFalse(pending.freshAt(clock.get()))
            replacement.complete(Unit)
            withTimeout(5_000) { card.state.filterIsInstance<CampusCardState.Ready>().first { it.data.qrPayload == "fixture-2" } }
            assertEquals(2, calls.get())
        } finally {
            scope.cancel()
        }
    }
}
