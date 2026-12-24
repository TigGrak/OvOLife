package com.sztu.life.timetable.domain

import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.timetable.model.WeekRange
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class OccurrenceLedgerTest {
    private val monday = LocalDate(2026, 12, 14)
    private val window = ScheduleWindow(monday, 8)
    private val source = Timetable("2026-2027-1", monday.toString(), listOf(
        Course("a", "Signals", "Teacher", "R1", 1, 1, 2, listOf(WeekRange(1, 8)), 0, sourceLabel = "edu"),
        Course("b", "Signals", "Teacher", "R2", 3, 3, 4, listOf(WeekRange(1, 8)), 0, sourceLabel = "edu"),
    ), accountScope = "scope")
    private val a = source.courses[0]
    private val b = source.courses[1]
    private val base = PersonalSchedule()
    private val civicRule = WeeklySlot(2, ScheduleTime(540, 600), sourceWeeks = setOf(1, 3, 5), ruleId = "tue", room = "L1")
    private val wedRule = WeeklySlot(3, ScheduleTime(650, 710), sourceWeeks = setOf(2, 3, 6), ruleId = "wed", room = "L2")
    private val plan = SchedulePlan(setOf(1, 2, 3, 5, 6), listOf(civicRule, wedRule))
    private val local = base.editEvent(source, window, "e", EventDraft("", "Personal", "Default", "Note", plan))
    private fun PersonalSchedule.roundTrip() = Json.decodeFromString(PersonalSchedule.serializer(),
        Json.encodeToString(PersonalSchedule.serializer(), this))

    @Test fun resolvedScheduleIsReusedOnlyForTheSameSnapshotsAndWindow() {
        val original = ScheduleResolver.schedule(source, local, window)
        assertSame(original, ScheduleResolver.schedule(source.copy(), local.roundTrip(), window.copy()))
        assertSame(original.getValue(1), ScheduleResolver.week(source, local, window, 1))
        val ref = requireNotNull(original.getValue(1).first { it.eventId == "e" }.occurrence)
        val edited = local.copy(occurrenceEdits = listOf(OccurrenceEdit(ref, room = "Changed")))
        val updated = ScheduleResolver.schedule(source, edited, window)
        assertEquals("Changed", updated.getValue(1).first { it.eventId == "e" }.room)
        val renamedSource = source.copy(courses = listOf(a.copy(name = "New title"), b))
        assertTrue(ScheduleResolver.schedule(renamedSource, edited, window).getValue(1).any { it.name == "New title" })
        val longerWindow = window.copy(maxWeek = 9)
        assertTrue(9 in ScheduleResolver.schedule(source, edited, longerWindow))
    }

    @Test fun independentSparseRulesDoNotCrossProductWhenWeeksOverlap() {
        assertTrue(plan.validFor(window))
        fun rooms(week: Int) = ScheduleResolver.week(source, local.roundTrip(), window, week)
            .filter { it.eventId == "e" }.map { it.room }
        assertEquals(listOf("L1"), rooms(1))
        assertEquals(listOf("L2"), rooms(2))
        assertEquals(listOf("L1", "L2"), rooms(3))
        assertEquals(emptyList<String>(), rooms(4))
    }

    @Test fun batchChangesOnlySpecifiedFieldAndOnwardStaysInRule() {
        val ledger = OccurrenceLedger.open(source, local, window)
        val rows = ledger.rows(null, "e")
        val focus = rows.first { it.ref.rule == "tue" && window.weekOf(it.original.date) == 3 }
        val after = rows.filter { it.original.date >= focus.original.date && ledger.sameRule(focus.ref, it.ref) }
        assertEquals(listOf(3, 5), after.map { window.weekOf(it.original.date) })
        val roomChanges = ledger.changes(after, room = "Edited")
        val reloaded = local.copy(occurrenceEdits = ledger.result(roomChanges)).roundTrip()
        val next = OccurrenceLedger.open(source, reloaded, window)
        assertEquals(listOf("L1", "L2", "Edited", "L2", "Edited", "L2"), next.rows(null, "e").map { it.current.room })
        assertTrue(next.rows(null, "e").all { it.current.time == it.original.time && it.current.date == it.original.date })
        assertTrue(ScheduleResolver.schedule(source, reloaded, window).values.flatten().count { it.room == "Edited" } == 2)
    }

    @Test fun movedCourseSurvivesSameAccountRefreshAndNeverAppliesWhenAmbiguousOrDifferentScope() {
        val ledger = OccurrenceLedger.open(source, base, window)
        val row = ledger.rows(setOf(a), "").first()
        val changes = ledger.changes(listOf(row), weekday = 6, week = 2, time = ScheduleTime(570, 630), room = "New room")
        val edits = base.copy(occurrenceEdits = ledger.result(changes)).roundTrip()
        val refreshed = source.copy(courses = listOf(a.copy(id = "new-id", room = "New official room"), b))
        val moved = ScheduleResolver.week(refreshed, edits, window, 2).single { it.room == "New room" }
        assertEquals(LocalDate(2026, 12, 26), moved.date)
        assertEquals(ScheduleTime(570, 630), moved.time)
        assertFalse(ScheduleResolver.week(refreshed, edits, window, 1).any { it.course?.weekday == 1 })
        val wrong = listOf(refreshed.copy(term = "2026-2027-2"), refreshed.copy(accountScope = "other"),
            refreshed.copy(courses = refreshed.courses + a.copy(id = "parallel", room = "R3")),
            refreshed.copy(courses = listOf(a.copy(weekday = 5), b)))
        for (table in wrong) {
            val unresolved = OccurrenceLedger.open(table, edits, window)
            assertEquals(1, unresolved.pending.size)
            assertTrue(unresolved.visible.none { it.room == "New room" })
        }
    }

    @Test fun noteOnlyUsesTheTappedOriginalOccurrenceEvenForTheSameName() {
        val seen = OccurrenceLedger.open(source, local, window)
        val row = seen.rows(setOf(a, b), "e").first { it.original.course == a && window.weekOf(it.original.date) == 2 }
        val annotated = local.saveOccurrenceNote(source, window, row, " Private ").roundTrip()
        assertEquals(local.events, annotated.events)
        assertEquals(local.coursePlans, annotated.coursePlans)
        assertEquals(row.ref, annotated.occurrenceEdits.single().ref)
        assertEquals("Private", annotated.occurrenceEdits.single().note)
        val visible = ScheduleResolver.schedule(source, annotated, window).values.flatten()
        val noted = visible.single { it.note == "Private" }
        assertEquals(row.original.date, noted.date)
        assertEquals(a, noted.course)
        assertFalse(noted.isEdited)
        assertTrue(visible.filter { it.course == b }.all { it.note.isEmpty() })
        val other = source.copy(accountScope = "other")
        assertTrue(ScheduleResolver.schedule(other, annotated, window).values.flatten().none { it.note == "Private" })
        val updated = source.copy(courses = listOf(a.copy(id = "new-import-id", room = "New location"), b))
        assertEquals("Private", ScheduleResolver.week(updated, annotated, window, 2).single { it.course?.id == "new-import-id" }.note)
        val ambiguous = updated.copy(courses = updated.courses + a.copy(id = "other-section", room = "Another location"))
        assertEquals(1, OccurrenceLedger.open(ambiguous, annotated, window).pending.size)
    }

    @Test fun restoringAShiftRestoresTheScheduleWithoutClearingTheSingleNote() {
        val ledger = OccurrenceLedger.open(source, local, window)
        val row = ledger.rows(setOf(a, b), "e").first { it.original.course == a }
        val moved = ledger.changes(listOf(row), time = ScheduleTime(700, 750), room = "B", note = "One note")
        val shifted = local.copy(occurrenceEdits = ledger.result(moved))
        val shiftedLedger = OccurrenceLedger.open(source, shifted, window)
        val candidate = shiftedLedger.rows(setOf(a), "").first()
        val restored = shifted.copy(occurrenceEdits = shiftedLedger.result(shiftedLedger.changes(listOf(candidate), restore = true)))
        val restoredRow = OccurrenceLedger.open(source, restored, window).rows(setOf(a), "").first()
        assertEquals("One note", restoredRow.current.note)
        assertEquals(row.original.room, restoredRow.current.room)
        assertEquals(row.original.time, restoredRow.current.time)
        assertEquals(OccurrenceEdit(row.ref, note = "One note"), restored.occurrenceEdits.single())
    }

    @Test fun perOccurrenceBlankCanOverrideDefaultAndWholeCourseResetKeepsIt() {
        val seed = local.copy(coursePlans = listOf(
            CoursePlan(ScheduleResolver.key(source, window, 1, a), ScheduleResolver.originalPlan(a, window), note = "Default note", room = "Default room", followsSource = true),
        ))
        val ledger = OccurrenceLedger.open(source, seed, window)
        val row = ledger.rows(setOf(a), "").first()
        val marked = seed.saveOccurrenceNote(source, window, row, "")
        assertEquals("", marked.occurrenceEdits.single().note)
        val item = ScheduleResolver.sourceWeek(source, marked, window, 1).first { it.course == a }
        val group = CourseGroup.open(source, window, marked, item)
        val form = EventDraft("", a.name, item.room, item.note, group.plan)
        val reset = marked.editGroup(source, window, group, form, form, reset = true)
        assertEquals("", reset.occurrenceEdits.single().note)
        val effective = ScheduleResolver.week(source, reset, window, 1).single { it.course == a }
        assertEquals("", effective.note)
        assertEquals(a.room, effective.room)
    }

    @Test fun cancellationNeverDeletesTheBaseAndRestoreKeepsPersonalNote() {
        val ledger = OccurrenceLedger.open(source, local, window)
        val row = ledger.rows(null, "e").first()
        val changes = ledger.changes(listOf(row), cancel = true)
        val cancelled = local.copy(occurrenceEdits = ledger.result(changes))
        assertEquals(local.events, cancelled.events)
        assertTrue(ScheduleResolver.week(source, cancelled, window, 1).none { it.eventId == "e" })
        val after = OccurrenceLedger.open(source, cancelled, window)
        val undo = after.changes(listOf(after.rows(null, "e").first()), restore = true)
        val recovered = cancelled.copy(occurrenceEdits = after.result(undo))
        assertEquals("Note", ScheduleResolver.week(source, recovered, window, 1).single { it.eventId == "e" }.note)
    }

    @Test fun immediateConflictsReportOnlyAffectedWeeksAndOtherOccurrences() {
        val ledger = OccurrenceLedger.open(source, local, window)
        val row = ledger.rows(null, "e").first()
        val moves = ledger.changes(listOf(row), weekday = 1, week = 4, time = ScheduleTime(525, 570))
        assertEquals(listOf(4 to "Signals"), ledger.preview(moves))
        assertEquals(emptyList<Pair<Int, String>>(), ledger.preview(ledger.changes(listOf(row), cancel = true)))
    }

    @Test fun rulePreviewPairsChangedFieldsAndListsOnlyActuallyAffectedOccurrences() {
        val ledger = OccurrenceLedger.open(source, local, window)
        val rows = ledger.rows(null, "e")
        val replacements = ledger.changes(rows.filter { it.ref.rule == "tue" && window.weekOf(it.original.date) >= 3 },
            room = "Extra")
        val visible = local.copy(occurrenceEdits = ledger.result(replacements))
        val old = ScheduleResolver.schedule(source, local, window).values.flatten()
        val new = ScheduleResolver.schedule(source, visible, window).values.flatten()
        val preview = scheduleDelta(old, new, window)
        assertEquals(listOf(3, 5), preview.map { window.weekOf(it.previous!!.date) })
        assertTrue(preview.all { it.previous!!.room == "L1" && it.next!!.room == "Extra" && it.previous.time == it.next.time })
    }

    @Test fun exactTrimmedNameFindsExistingButLongerNamesStayAvailable() {
        assertEquals(a, existingSchedule(source, local, "  Signals ")!!.course)
        assertEquals("e", existingSchedule(source, local, "Personal")!!.eventId)
        assertNull(existingSchedule(source, local, "Personal Plus"))
        assertNull(existingSchedule(source, local, "Person"))
        assertNull(existingSchedule(source, local, "Personal", setOf("e")))
        assertNull(existingSchedule(source, local, "personal"))
    }

    @Test fun sameNameMixedScheduleCombinesRulesWithoutDeletingOriginalEventRows() {
        val sameA = local.events.single().copy(name = a.name, id = "a-event")
        val sameB = local.events.single().copy(name = "  Signals  ", id = "b-event")
        val events = listOf(sameA, sameB)
        val full = local.copy(events = events)
        val focused = ScheduleResolver.sourceWeek(source, full, window, 1).first { it.course == a }
        val group = CourseGroup.open(source, window, full, focused)
        val plan = combinedRules(group, events, window)!!
        assertEquals(6, plan.slots.size)
        assertEquals(setOf(0, 1, 2, 3), plan.slots.mapNotNull { it.sourceRow }.toSet())
        val draft = EventDraft("", a.name, a.room, "", plan)
        val saved = full.editCombinedEvents(source, window, events, 2, draft, draft, false)
        assertEquals(events, saved.events)
        assertEquals(6, OccurrenceLedger.open(source, saved, window)
            .rows(group.courses, events.map { it.id }.toSet()).count { window.weekOf(it.current.date) == 3 })
    }

    @Test fun wholeCourseResetKeepsNoteAndRemovesMatchedExceptionsOnly() {
        val ledger = OccurrenceLedger.open(source, local, window)
        val rows = listOf(ledger.rows(null, "e").first(), ledger.rows(setOf(a), "").first())
        val edits = local.copy(occurrenceEdits = ledger.result(ledger.changes(rows, time = ScheduleTime(740, 790))))
        val original = ScheduleResolver.sourceWeek(source, edits, window, 1).first { it.course == a }
        val group = CourseGroup.open(source, window, edits, original)
        val draft = EventDraft("", a.name, a.room, "", group.plan)
        val reset = edits.editGroup(source, window, group, draft, draft.copy(note = "keep"), reset = true)
        assertEquals("e", reset.occurrenceEdits.single().ref.eventId)
        assertEquals("keep", ScheduleResolver.week(source, reset, window, 1).first { it.course == a }.note)
    }
}
