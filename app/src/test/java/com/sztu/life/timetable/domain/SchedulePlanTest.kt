package com.sztu.life.timetable.domain

import com.sztu.life.notification.ReminderPlanner
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.timetable.model.WeekRange
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class SchedulePlanTest {
    private val monday = LocalDate(2026, 12, 14)
    private val course = Course("c", "Studio", "T", "A", 2, 1, 2, listOf(WeekRange(1, 2), WeekRange(6, 8)), 1)
    private val source = Timetable("2026-2027-1", monday.toString(), listOf(course), accountScope = "me")
    private val window = ScheduleWindow(monday, 8)
    private val key = ScheduleResolver.key(source, window, 1, course)
    private val slots = listOf(WeeklySlot(6, ScheduleTime(510, 600)), WeeklySlot(6, ScheduleTime(720, 780)),
        WeeklySlot(7, ScheduleTime(600, 650)))
    private val plan = SchedulePlan(setOf(3, 5), slots)
    private val form = EventDraft("", "Studio", "B", "note", plan)
    private fun week(local: PersonalSchedule, week: Int) = ScheduleResolver.week(source, local, window, week)
    private fun roundTrip(local: PersonalSchedule) = Json.decodeFromString(
        PersonalSchedule.serializer(), Json.encodeToString(PersonalSchedule.serializer(), local),
    )

    private fun PersonalSchedule.applyForm(draft: EventDraft?): PersonalSchedule {
        val selected = (1..window.maxWeek).firstNotNullOf { week(this, it).firstOrNull() }
        val group = CourseGroup.open(source, window, this, selected)
        val original = EventDraft("", selected.name, selected.room, selected.note, group.plan)
        return editGroup(source, window, group, original, draft ?: original, reset = draft == null)
    }

    @Test fun movedCourseReplacesOriginalAndRestoresAcrossAllWeeks() {
        val saved = roundTrip(PersonalSchedule().applyForm(form))
        assertEquals(listOf(3, 5), (1..8).filter { week(saved, it).isNotEmpty() })
        val moved = week(saved, 3)
        assertEquals(slots.map { it.time }, moved.map { it.time })
        assertTrue(moved.all { it.courseKey == key && it.room == "B" && it.note == "note" })
        assertEquals(LocalDate(2027, 1, 2), moved.first().date)
        val other = source.copy(accountScope = "other")
        assertTrue(ScheduleResolver.week(other, saved, window, 3).isEmpty())
        assertFalse(ScheduleResolver.week(other, saved, window, 1).single().isEdited)
        val restored = saved.applyForm(null)
        assertEquals("note", week(restored, 1).single().note)
        assertEquals("A", week(restored, 1).single().room)
        assertEquals(ScheduleResolver.originalTime(course), week(restored, 1).single().time)
        assertEquals(listOf(1, 2, 6, 7, 8), (1..8).filter { week(restored, it).isNotEmpty() })
    }

    @Test fun draftDoesNotPublishAndNonconsecutiveWeeksPersistAsOneEvent() {
        val pending = roundTrip(PersonalSchedule(draft = form))
        assertEquals(form, pending.draft)
        assertTrue(week(pending, 3).isEmpty())
        val saved = roundTrip(PersonalSchedule().editEvent(source, window, "e", form))
        assertEquals(3, week(saved, 3).size)
        assertTrue(week(saved, 4).isEmpty())
        assertEquals(plan, saved.events.single().editorPlan(window))
        assertTrue(findPlanConflicts(plan, "e", null) { week(saved, it) }.isEmpty())
        assertEquals(listOf(3 to "Studio", 5 to "Studio"), findPlanConflicts(plan, "other", null) { week(saved, it) })
        assertTrue(saved.editEvent(source, window, "e", null).events.isEmpty())
    }

    @Test fun invalidSelectionsCannotPublishButOverlapCanBeConfirmed() {
        assertTrue(plan.validFor(window))
        assertFalse(plan.copy(weeks = emptySet()).validFor(window))
        assertFalse(plan.copy(weeks = setOf(0, 9)).validFor(window))
        assertFalse(plan.copy(slots = emptyList()).validFor(window))
        val overlaps = plan.copy(slots = slots + WeeklySlot(6, ScheduleTime(590, 720)))
        assertTrue(overlaps.validFor(window))
        assertTrue(overlaps.overlaps)
        assertTrue(plan.copy(slots = slots + WeeklySlot(6, ScheduleTime(600, 720))).validFor(window))
    }

    @Test fun movedCourseRemindersFollowEachSlotEvenOnTheSameDay() {
        val saved = PersonalSchedule().applyForm(form)
        val alarms = ReminderPlanner.plan(source.courses, monday, monday, 0L, 15, 21, TimeZone.UTC,
            occurrences = { date ->
                week(saved, window.weekOf(date)).filter { it.date == date }.map { course to it.time.start }
            })
        assertEquals(listOf("08:30", "12:00", "10:00"), alarms.map { it.label })
        assertEquals(listOf(6, 6, 7), alarms.map { it.item.date.dayOfWeek.ordinal + 1 })
    }
}
