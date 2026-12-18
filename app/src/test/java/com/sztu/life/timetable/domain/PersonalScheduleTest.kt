package com.sztu.life.timetable.domain

import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.timetable.model.WeekRange
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalScheduleTest {
    private val first = LocalDate(2026, 8, 31)
    private val weekTwoMonday = LocalDate(2026, 9, 7)
    private val thirdSunday = LocalDate(2026, 9, 20)
    private val original = Course("course-1", "Physics", "Tester", "R1", 1, 1, 2, listOf(WeekRange(1, 3)), 0, "source")
    private val source = Timetable(term = "test-term", firstMonday = first.toString(), courses = listOf(original))
    private val window = ScheduleWindow.of(source, "", PersonalSchedule(), first)

    @Test
    fun inclusiveWeekBoundsAndStandaloneAnchor() {
        assertFalse(window.includes(LocalDate(2026, 8, 30)))
        assertTrue(window.includes(first))
        assertTrue(window.includes(thirdSunday))
        assertFalse(window.includes(LocalDate(2026, 9, 21)))
        val standalone = PersonalSchedule(standaloneFirstMonday = first.toString())
        assertEquals(first, ScheduleWindow.of(Timetable(), "", standalone, thirdSunday).firstMonday)
        val manual = ScheduleWindow.of(source, "2026-09-02", PersonalSchedule(), thirdSunday)
        assertEquals(first, manual.firstMonday)
    }

    @Test
    fun allowsMidnightEndOnlyAndRejectsInvalidTimes() {
        assertEquals(9 * 60 + 5, parseScheduleMinute("9:05"))
        assertEquals(MINUTES_PER_DAY, parseScheduleMinute("24:00"))
        assertNull(parseScheduleMinute("24:01"))
        assertNull(parseScheduleMinute("09:60"))
        assertNull(parseScheduleMinute("09:+5"))
        assertTrue(ScheduleTime(1439, 1440).isValid)
        assertFalse(ScheduleTime(1440, 1440).isValid)
        assertFalse(ScheduleTime(600, 590).isValid)
    }

    @Test
    fun courseOverrideRoundTripChangesOnlyOneWeekAndKeepsSourceNoteUntouched() {
        val key = ScheduleResolver.key(source, window, 2, original)
        val local = PersonalSchedule(overrides = listOf(CourseOverride(key, ScheduleTime(600, 660), "personal")))
        val restored = Json.decodeFromString(PersonalSchedule.serializer(), Json.encodeToString(PersonalSchedule.serializer(), local))
        assertEquals(local, restored)
        val edited = ScheduleResolver.week(source, restored, window, 2).single()
        assertEquals(ScheduleTime(600, 660), edited.time)
        assertEquals("personal", edited.note)
        assertEquals("source", edited.course!!.note)
        assertEquals(ScheduleResolver.originalTime(original), ScheduleResolver.week(source, restored, window, 1).single().time)
        assertEquals(ScheduleResolver.originalTime(original), ScheduleResolver.week(source, PersonalSchedule(), window, 2).single().time)
        assertEquals(weekTwoMonday, edited.date)
    }

    @Test
    fun refreshMatchesIdenticalOriginalSlotButDoesNotGuessNewOrAmbiguousSlots() {
        val key = ScheduleResolver.key(source, window, 2, original)
        val local = PersonalSchedule(overrides = listOf(CourseOverride(key, ScheduleTime(600, 660), "mine")))
        val sameSlot = original.copy(id = "new-id", weeks = listOf(WeekRange(2, 3)))
        assertTrue(ScheduleResolver.week(source.copy(courses = listOf(sameSlot), revision = 3), local, window, 2).single().isEdited)
        assertFalse(ScheduleResolver.week(source.copy(courses = listOf(sameSlot.copy(startPeriod = 2))), local, window, 2).single().isEdited)
        assertTrue(ScheduleResolver.week(source.copy(courses = listOf(original, sameSlot)), local, window, 2).all { !it.isEdited && it.courseKey == null })
        assertFalse(ScheduleResolver.week(source.copy(term = "new-term"), local, window, 2).single().isEdited)
    }

    @Test
    fun sameNameAcrossWeeksAndSourcesHasOneColorAndDistinctNamesCannotShareColor() {
        val many = (1..90).map { "Event $it" }
        val events = listOf(
            PersonalEvent("a", "Physics", first.toString(), ScheduleTime(600, 640)),
            PersonalEvent("b", " physics ", weekTwoMonday.toString(), ScheduleTime(700, 740)),
        ) + many.map { PersonalEvent(it, it, first.toString(), ScheduleTime(100, 140)) }
        val originalColors = ScheduleColors.forSchedule(source, PersonalSchedule(events = events))
        assertEquals(many.size + 1, originalColors.size)
        assertEquals(originalColors.size, originalColors.values.toSet().size)
        assertEquals(ScheduleColors.key(events[0].name), ScheduleColors.key(events[1].name))
        assertNotEquals(originalColors[ScheduleColors.key(events[0].name)], originalColors[ScheduleColors.key(events.last().name)])
        val reserved = mapOf("physics" to originalColors.getValue("physics"))
        val local = PersonalSchedule(events = events.reversed(), eventColors = reserved)
        assertEquals(reserved.getValue("physics"), ScheduleColors.forSchedule(source.copy(courses = emptyList()), local).getValue("physics"))
        val notPersisted = ScheduleColors.forSchedule(source, PersonalSchedule(events = events.reversed()))
        assertEquals(originalColors, notPersisted)
        assertTrue(ScheduleResolver.week(source, local, window, 1).any { it.eventId == "a" })
        assertTrue(ScheduleResolver.week(source, local, window, 2).any { it.eventId == "b" })
        assertTrue(ScheduleResolver.week(source, local, window, 3).none { it.eventId != null })
    }

    @Test
    fun editableConflictsIgnoreSelfAndAdjacentTimesWhileStackingVisibleCards() {
        val event = ScheduleItem("Personal", first, ScheduleTime(530, 540), eventId = "id")
        val course = ScheduleResolver.week(source, PersonalSchedule(), window, 1).single()
        assertEquals(listOf(course), ScheduleResolver.conflicts(listOf(course, event), first, event.time, event))
        assertTrue(ScheduleResolver.conflicts(listOf(event), first, ScheduleTime(540, 600), null).isEmpty())
        val tail = ScheduleItem("Late", first, ScheduleTime(1435, 1440), eventId = "late")
        val cards = ScheduleResolver.layoutDay(listOf(course, event, tail))
        assertEquals(listOf(course), ScheduleResolver.cardsAt(cards, 525f))
        assertEquals(listOf(course, event), ScheduleResolver.cardsAt(cards, 532f))
        assertEquals(listOf(course), ScheduleResolver.cardsAt(cards, 560f))
        assertEquals(listOf(course), ScheduleResolver.cardsForTap(cards, 560f))
        assertEquals(listOf(tail), ScheduleResolver.cardsAt(cards, 1438f))
        assertEquals(1440, cards.last().end)
        assertEquals(1435, cards.last().start)
        assertEquals(listOf(tail), ScheduleResolver.cardsForTap(cards, 1420f))
        assertTrue(ScheduleResolver.cardsAt(cards, 1410f).isEmpty())
    }

    @Test
    fun lateAndMidnightBlocksHaveTruePaintRangesWithIndependentHitTargets() {
        val late = ScheduleItem("23:40", first, ScheduleTime(1420, 1427), eventId = "late")
        val tail = late.copy(name = "Last minute", time = ScheduleTime(1439, 1440))
        val morning = late.copy(name = "First minute", time = ScheduleTime(0, 1))
        val cards = ScheduleResolver.layoutDay(listOf(late, tail, morning))
        assertEquals(listOf(0 to 1, 1420 to 1427, 1439 to 1440), cards.map { it.start to it.end })
        assertTrue(ScheduleResolver.cardsAt(cards, 1410f).isEmpty()) // 23:30
        assertEquals(listOf(late), ScheduleResolver.cardsAt(cards, 1420f)) // 23:40
        assertTrue(ScheduleResolver.cardsAt(cards, 1427f).isEmpty())
        assertEquals(listOf(tail), ScheduleResolver.cardsForTap(cards, 1439f))
        assertTrue(ScheduleResolver.cardsForTap(cards, 1440f).isEmpty())
        assertEquals(listOf(morning), ScheduleResolver.cardsForTap(cards, 0f))
    }
}
