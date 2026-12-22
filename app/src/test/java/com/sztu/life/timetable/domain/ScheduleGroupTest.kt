package com.sztu.life.timetable.domain

import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.timetable.model.WeekRange
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ScheduleGroupTest {
    private val date = LocalDate(2026, 12, 14)
    private val a = Course("a", "Research", "T", "Lab", 1, 1, 2, listOf(WeekRange(1, 6)), 0)
    private val b = a.copy(id = "b", room = "Hall", weekday = 3, weeks = listOf(WeekRange(2, 5)))
    private val other = b.copy(id = "c", name = "Other", teacher = "T2", weekday = 4)
    private val exam = b.copy(id = "exam", exam = true, weekday = 7)
    private val source = Timetable("2026-2027-1", date.toString(), listOf(a, b, other, exam), accountScope = "A")
    private val window = ScheduleWindow(date, 6)
    private val local = PersonalSchedule()
    private fun PersonalSchedule.week(week: Int, table: Timetable = source) =
        ScheduleResolver.week(table, this, window, week)
    private val first = local.week(1).single()
    private val group = CourseGroup.open(source, window, local, first)
    private val form = EventDraft("", a.name, a.room, "", group.plan)
    private fun PersonalSchedule.roundTrip() = Json.decodeFromString(
        PersonalSchedule.serializer(), Json.encodeToString(PersonalSchedule.serializer(), this),
    )

    @Test fun editOneClassFromEitherDayKeepsDifferentWeekMasksAndRooms() {
        val second = local.week(2).first { it.course == b }
        assertEquals(setOf(a, b), group.courses)
        assertEquals(group.plan, CourseGroup.open(source, window, local, second).plan)
        val shift = group.plan.slots.map { if (it.weekday == 3) it.copy(weekday = 5) else it }
        val saved = local.editGroup(source, window, group, form,
            form.copy(plan = group.changeSlots(group.plan, shift), note = "Study"), false).roundTrip()
        assertTrue(saved.events.isEmpty())
        assertEquals(listOf(a), saved.week(1).map { it.course })
        assertEquals(listOf(a, other, b, exam), saved.week(2).map { it.course })
        assertEquals("Hall", saved.week(2).first { it.course == b }.room)
        assertEquals(listOf("Study", "", "Study", ""), saved.week(2).map { it.note })
        assertEquals(5, saved.week(2).first { it.course == b }.date.dayOfWeek.ordinal + 1)
        val next = source.copy(courses = listOf(a.copy(id = "new", room = "R"), b, exam))
        assertEquals("R", saved.week(2, next).first().room)
        assertEquals(5, saved.week(2, next)[1].date.dayOfWeek.ordinal + 1)
        assertFalse(saved.week(2, next.copy(accountScope = "B")).any { it.isEdited })
        assertFalse(saved.week(2, next.copy(term = "2026-2027-2")).any { it.isEdited })
    }

    @Test fun removeOneSlotResetBringsItBackWithNotesAndLatestLocations() {
        val single = group.changeSlots(group.plan, group.plan.slots.dropLast(1))
        val saved = local.editGroup(source, window, group, form,
            form.copy(plan = single, room = "Extra", note = "Keep"), false).roundTrip()
        assertTrue(saved.week(2).none { it.course == b })
        val updated = source.copy(courses = listOf(a.copy(room = "New A"), b.copy(room = "New B")))
        val opened = CourseGroup.open(updated, window, saved, saved.week(2, updated).single())
        val edited = form.copy(note = "Keep", room = "Extra", plan = opened.plan)
        val restored = saved.editGroup(updated, window, opened, edited, edited, true).roundTrip()
        assertEquals(listOf("New A", "New B"), restored.week(2, updated).map { it.room })
        assertEquals(listOf("Keep", "Keep"), restored.week(2, updated).map { it.note })
        val changedWeeks = updated.copy(courses = listOf(a, b.copy(weeks = listOf(WeekRange(2, 6)))))
        assertEquals(listOf("Keep", "Keep"), restored.week(6, changedWeeks).map { it.note })
    }

    @Test fun resetRetainsPerOccurrenceNotes() {
        val edits = listOf(1, 2).map { w ->
            source.patchFor(window, w, a, ScheduleTime(660, 700), "Note " + w, "R")
        }
        val old = PersonalSchedule(occurrenceEdits = edits)
        val selected = ScheduleResolver.sourceWeek(source, old, window, 1).single()
        val opened = CourseGroup.open(source, window, old, selected)
        val initial = form.copy(room = selected.room, note = selected.note, plan = opened.plan)
        val restored = old.editGroup(source, window, opened, initial, initial, true).roundTrip()
        assertEquals(listOf("Note 1", "Note 2", ""), (1..3).map { restored.week(it).first().note })
        assertEquals(a.room, restored.week(1).first().room)
        assertEquals(ScheduleResolver.originalTime(a), restored.week(1).first().time)
    }

    @Test fun detectRealConflictBeforeTitleWithoutSelfOrCrossProduct() {
        val plan = EventDraft("", "", "", "", SchedulePlan(setOf(1), listOf(WeeklySlot(1, ScheduleTime(540, 600)))))
        assertEquals(listOf(1 to "Research"), findPlanConflicts(plan.plan, "new", null) { local.week(it) })
        assertTrue(findPlanConflicts(group.plan, "", group.courses) { local.week(it) }.isEmpty())
        val ext = ScheduleItem("Other", date, ScheduleTime(510, 595), eventId = "other")
        assertEquals(listOf(1 to "Other"), findPlanConflicts(group.plan, "", group.courses) {
            if (it == 1) local.week(it) + ext else local.week(it)
        })
        val wed = ext.copy(date = LocalDate(2026, 12, 16))
        assertTrue(findPlanConflicts(group.plan, "", group.courses) {
            if (it == 1) local.week(it) + wed else local.week(it)
        }.isEmpty())
    }

    @Test fun pointHitDoesNotSelectEntireTransitiveOverlapCluster() {
        val cards = ScheduleResolver.layoutDay(listOf(first.copy(time = ScheduleTime(500, 580)),
            first.copy(time = ScheduleTime(550, 630)), first.copy(time = ScheduleTime(590, 680))))
        assertEquals(listOf(500), ScheduleResolver.cardsAt(cards, 530f).map { it.time.start })
        assertEquals(listOf(500, 550), ScheduleResolver.cardsAt(cards, 560f).map { it.time.start })
        assertEquals(listOf(550), ScheduleResolver.cardsAt(cards, 580f).map { it.time.start })
        assertEquals(listOf(550, 590), ScheduleResolver.cardsAt(cards, 600f).map { it.time.start })
        assertEquals(listOf(590), ScheduleResolver.cardsAt(cards, 640f).map { it.time.start })
    }

    @Test fun materializingImplicitRuleKeyDoesNotMakeAnUnchangedEditorDirty() {
        val changed = form.copy(plan = form.plan.copy(slots = form.plan.slots.map { it.copy(ruleId = "default") }))
        assertTrue(form.sameEditorContent(changed))
        assertFalse(form.sameEditorContent(changed.copy(note = "Edited")))
        assertFalse(form.sameEditorContent(changed.copy(plan = changed.plan.copy(
            slots = changed.plan.slots.map { it.copy(room = "Edited room") },
        ))))
    }

    @Test fun personalCreationRequiresAnImportedCourseEvenIfAnOldEventExists() {
        val saved = PersonalSchedule(events = listOf(PersonalEvent("persisted", "Keep", date.toString(), ScheduleTime(510, 540))))
        assertFalse(Timetable().canManagePersonalSchedule())
        assertFalse(source.copy(courses = listOf(exam), revision = 7).canManagePersonalSchedule())
        assertFalse(source.copy(courses = emptyList(), revision = 7).canManagePersonalSchedule())
        assertTrue(Timetable(courses = listOf(a)).canManagePersonalSchedule()) // A manual import needs no account.
        assertEquals("persisted", saved.events.single().id)
    }

    @Test fun parallelClassesGroupByNameWhileKeepingDistinctSourceBindings() {
        val parallel = source.copy(courses = listOf(a, a.copy(id = "parallel", room = "Other"), b))
        val focused = local.week(1, parallel).first { it.course == a }
        val grouped = CourseGroup.open(parallel, window, local, focused)
        assertEquals(3, grouped.courses.size)
        assertEquals(setOf("Lab", "Other", "Hall"), grouped.rows.map { it.room }.toSet())
        assertTrue(grouped.plan.overlaps)
    }
}
