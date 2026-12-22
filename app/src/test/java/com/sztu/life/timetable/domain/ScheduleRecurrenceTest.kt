package com.sztu.life.timetable.domain

import com.sztu.life.timetable.data.TimetableCodec
import com.sztu.life.timetable.data.TimetableMerge
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.timetable.model.WeekRange
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

internal fun Timetable.patchFor(window: ScheduleWindow, week: Int, course: Course,
    time: ScheduleTime? = null, note: String? = null, room: String? = null): OccurrenceEdit {
    val original = ScheduleResolver.week(this, PersonalSchedule(), window, week).single { it.course == course }
    return OccurrenceEdit(requireNotNull(original.occurrence), time = time, note = note, room = room)
}

class ScheduleRecurrenceTest {
    private val monday = LocalDate(2026, 8, 31)
    private val math = Course("math-old", "Math Test", "T", "R1", 1, 1, 2, listOf(WeekRange(1, 8)), 0)
    private val source = Timetable("2026-2027-1", monday.toString(), listOf(math), accountScope = "test-a")
    private val window = ScheduleWindow.of(source, "", PersonalSchedule(), monday)

    @Test
    fun sameAccountAndSemesterSurvivesTwoRefreshesChangedRowsAndKeepsPrivateFields() {
        val owned = source.patchFor(window, 2, math, ScheduleTime(660, 710), note = "mine", room = "my room",
        )
        val local = PersonalSchedule(occurrenceEdits = listOf(owned))
        val imported1 = source.copy(courses = listOf(math.copy(id = "math-r2", room = "R2")), revision = 2)
        val imported2 = source.copy(courses = listOf(math.copy(id = "math-r3", room = "R3", weeks = listOf(WeekRange(2, 8)))), revision = 3)
        for (snapshot in listOf(source, imported1, imported2)) {
            val item = ScheduleResolver.week(snapshot, local, window, 2).single()
            assertEquals("mine", item.note)
            assertEquals("my room", item.room)
            assertEquals(ScheduleTime(660, 710), item.time)
        }
        assertEquals("R3", imported2.courses.single().room)
        assertFalse(ScheduleResolver.week(imported2.copy(accountScope = "test-b"), local, window, 2).single().isEdited)
        assertFalse(ScheduleResolver.week(imported2.copy(term = "2026-2027-2"), local, window, 2).single().isEdited)
        val ambiguous = imported2.copy(courses = imported2.courses + imported2.courses.single().copy(id = "parallel", room = "R4"))
        assertTrue(ScheduleResolver.week(ambiguous, local, window, 2).none { it.isEdited })
        val moved = imported2.copy(courses = listOf(imported2.courses.single().copy(startPeriod = 3, endPeriod = 4)))
        assertFalse(ScheduleResolver.week(moved, local, window, 2).single().isEdited)
        assertEquals(owned, local.occurrenceEdits.single())
    }

    @Test
    fun singleOverridesOnlyTheirFieldsOnTopOfRepeatingCourseRule() {
        val time = ScheduleTime(645, 730)
        val series = CoursePlan(ScheduleResolver.key(source, window, 1, math),
            SchedulePlan(setOf(1, 3, 5, 7), listOf(WeeklySlot(1, time))), "series room", "series")
        val base = PersonalSchedule(coursePlans = listOf(series))
        val ref = ScheduleResolver.week(source, base, window, 3).single().occurrence!!
        val local = base.copy(occurrenceEdits = listOf(OccurrenceEdit(ref, note = "", room = "single room")))
        assertEquals("series room", ScheduleResolver.week(source, local, window, 1).single().room)
        assertTrue(ScheduleResolver.week(source, local, window, 2).isEmpty())
        val special = ScheduleResolver.week(source, local, window, 3).single()
        assertEquals("single room", special.room)
        assertEquals("", special.note)
        assertEquals(time, special.time)
        assertEquals("series", ScheduleResolver.week(source, local, window, 7).single().note)
        assertTrue(ScheduleResolver.week(source, local, window, 8).isEmpty())
        assertEquals("R1", ScheduleResolver.week(source, PersonalSchedule(), window, 3).single().room)
    }

    @Test
    fun recurringPersonalDatesStayBoundedAndCollisionsExistInLaterOccurrences() {
        val personal = PersonalEvent("E", "Study", monday.toString(), ScheduleTime(540, 600), room = "Lab",
            plan = SchedulePlan(setOf(1, 3, 5, 7), listOf(WeeklySlot(1, ScheduleTime(540, 600)))))
        val local = PersonalSchedule(events = listOf(personal))
        val weekdaysSeen = (1..8).filter { week -> ScheduleResolver.week(source, local, window, week).any { it.eventId == "E" } }
        assertEquals(listOf(1, 3, 5, 7), weekdaysSeen)
        assertTrue(ScheduleResolver.week(source, local, window, 9).isEmpty())
        for (weeks in listOf(emptySet(), setOf(0), setOf(9))) {
            assertFalse(personal.plan!!.copy(weeks = weeks).validFor(window))
        }
        val items = ScheduleResolver.week(source, local, window, 7)
        val event = items.single { it.eventId == "E" }
        assertEquals("Lab", event.room)
        assertEquals(listOf("Math Test"), ScheduleResolver.conflicts(items, event.date, event.time, event).map { it.name })
    }

    @Test
    fun selectedDaysRoundTripSkipEarlierDatesAndRespectBiweeklyBounds() {
        val event = PersonalEvent(
            "E", "Study", "2026-09-02", ScheduleTime(540, 600),
            plan = SchedulePlan(setOf(1, 3), listOf(1, 3, 7).map {
                WeeklySlot(it, ScheduleTime(540, 600), sourceWeeks = if (it == 1) setOf(3) else null)
            }),
        )
        val local = PersonalSchedule(events = listOf(event))
        val restored = Json.decodeFromString(PersonalSchedule.serializer(), Json.encodeToString(PersonalSchedule.serializer(), local))
        fun dates(schedule: PersonalSchedule) = (1..8).flatMap { week ->
            ScheduleResolver.week(source, schedule, window, week).filter { it.eventId == "E" }.map { it.date.toString() }
        }
        assertEquals(listOf("2026-09-02", "2026-09-06", "2026-09-14", "2026-09-16", "2026-09-20"), dates(restored))
        val onlyFirstWeek = event.copy(plan = event.plan!!.copy(weeks = setOf(1), slots = event.plan.slots.drop(1)))
        assertEquals(listOf("2026-09-02", "2026-09-06"), dates(local.copy(events = listOf(onlyFirstWeek))))
        assertEquals(listOf("2026-09-02"), dates(local.copy(events = listOf(event.copy(plan = null)))))
        val thirdWeek = ScheduleResolver.week(source, restored, window, 3)
        val mondayEvent = thirdWeek.single { it.eventId == "E" && it.date == LocalDate(2026, 9, 14) }
        assertEquals(listOf(math), ScheduleResolver.conflicts(thirdWeek, mondayEvent.date, event.time, mondayEvent).map { it.course })
    }

    @Test
    fun unscopedEditsCannotTransferToAnAuthenticatedAccount() {
        val oldSource = source.copy(accountScope = "")
        val restored = PersonalSchedule(occurrenceEdits = listOf(oldSource.patchFor(window, 1, math, note = "old personal")))
        assertEquals("old personal", ScheduleResolver.week(oldSource, restored, window, 1).single().note)
        assertEquals("", ScheduleResolver.week(source, restored, window, 1).single().note)
    }

    @Test
    fun importMetadataAndExamFlagRoundTripWithoutLeakingIntoRemarks() {
        val school = source.copy(courses = listOf(math.copy(sourceLabel = "source metadata"),
            math.copy(id = "e", name = "[考试]Fixture", exam = true)))
        val encoded = Json.encodeToString(Timetable.serializer(), school)
        val decoded = TimetableCodec.decode(encoded, null, Json)!!
        assertEquals("source metadata", decoded.courses.first().sourceLabel)
        assertTrue(TimetableMerge.isExam(decoded.courses.last()))
        assertFalse(TimetableMerge.isExam(decoded.courses.first()))
        assertTrue(ScheduleResolver.week(decoded, PersonalSchedule(), window, 1).all { it.note.isBlank() })
        val different = source.copy(term = "2026-2027-2")
        assertEquals(different, TimetableMerge.mergeExams(decoded, different))
    }
}
