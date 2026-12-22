package com.sztu.life.timetable.ui

import com.ovolife.app.ui.navigation3.Route
import com.sztu.life.timetable.domain.EventDraft
import com.sztu.life.timetable.domain.SchedulePlan
import com.sztu.life.timetable.domain.PersonalSchedule
import org.junit.Assert.*
import org.junit.Test

class ScheduleReviewHostTest {
    private val route = Route.ScheduleEditor("2026-12-18")
    private val ready = ScheduleReviewResult(emptyList(), PersonalSchedule())
    private fun review(remove: Boolean = false, onCommit: () -> Unit = {}) =
        ScheduleReviewSession(route, remove, false, "") { _, _ -> onCommit() }

    @Test
    fun outgoingCancelCannotClearAReopenedPreview() {
        val host = ScheduleReviewHost()
        val first = review()
        host.present(first)
        first.preview = ready
        host.dismiss(first)
        assertSame(ready, first.preview)
        val second = review()
        host.present(second)
        host.finish(first)
        assertSame(second, host.active)
        assertNull(second.preview)
        assertTrue(host.visibleFor(route))
    }

    @Test
    fun acceptedSaveAndDeleteKeepTheirStableCardThroughRouteRemoval() {
        for (remove in listOf(false, true)) {
            val host = ScheduleReviewHost()
            var commits = 0
            val session = review(remove) { commits++ }
            host.present(session)
            session.preview = ready
            session.commit()
            session.commit()
            assertEquals(1, commits)
            host.dismiss(session)
            assertTrue(session.visible)
            assertTrue(session.saving)
            host.dismiss(session, committed = true)
            host.detach(route)
            assertFalse(session.visible)
            assertTrue(session.committed)
            assertSame(ready, session.preview)
            assertSame(session, host.active)
            host.finish(session)
            assertNull(host.active)
        }
    }

    @Test
    fun failureKeepsPreviewOpenAndAllowsRetryWithoutMeasuringAgain() {
        val host = ScheduleReviewHost()
        var commits = 0
        val session = review { commits++ }
        host.present(session)
        session.preview = ready
        session.commit()
        session.failed = true
        session.saving = false
        assertTrue(session.visible)
        assertSame(ready, session.preview)
        session.commit()
        assertEquals(2, commits)
        assertFalse(session.failed)
    }

    @Test fun widgetDismissesReviewAndOnlyRestoresMatchingEditsOnce() {
        val host = ScheduleReviewHost()
        val initial = EventDraft("", "Study", "", "", SchedulePlan(emptySet(), emptyList()))
        val edited = initial.copy(note = "uncommitted")
        host.present(review())
        host.track(route, "a", initial, edited)
        host.interruptForCard()
        host.forget(route)
        assertNull(host.active)
        assertEquals(edited, host.resume(route, "a", initial))
        assertEquals(initial, host.resume(route, "a", initial))
        host.track(route, "a", initial, edited)
        host.interruptForCard()
        assertEquals(initial, host.resume(route, "b", initial))
        host.track(route, "a", initial, edited)
        host.interruptForCard()
        val changed = initial.copy(name = "New")
        assertEquals(changed, host.resume(route, "a", changed))
    }
}
