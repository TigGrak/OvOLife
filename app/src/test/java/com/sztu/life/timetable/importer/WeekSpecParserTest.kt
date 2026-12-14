package com.sztu.life.timetable.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekSpecParserTest {

    @Test
    fun parsesOrdinaryWeekRange() {
        val weeks = WeekSpecParser.parseWeeks("[1-2节] 1-16(周)")
        assertEquals(1, weeks.size)
        assertEquals(1, weeks.first().start)
        assertEquals(16, weeks.first().end)
    }

    @Test
    fun parsesOddAndEvenMarkersInAllSupportedPositions() {
        val odd = WeekSpecParser.parseWeeks("1-16(单周)")
        assertTrue(odd.isNotEmpty())
        assertTrue(odd.all { it.start % 2 == 1 && it.start == it.end })

        val even = WeekSpecParser.parseWeeks("1-16周(双)")
        assertTrue(even.isNotEmpty())
        assertTrue(even.all { it.start % 2 == 0 && it.start == it.end })
    }

    @Test
    fun courseNameWithDanOrShuangIsNotTreatedAsOddEvenMarker() {
        assertFalse(WeekSpecParser.containsWeek("单片机原理"))
        assertTrue(WeekSpecParser.parseWeeks("单片机原理").isEmpty())
        assertEquals(1, WeekSpecParser.parseWeeks("1-16周").size)
    }

    @Test
    fun preservesDisjointPeriodSegments() {
        val periods = WeekSpecParser.parseBracketPeriods("[1-2,7-8节]")
        assertEquals(listOf(1..2, 7..8), periods)
    }

    @Test
    fun parsesMultipleWeekExpressions() {
        val weeks = WeekSpecParser.parseWeeks("1-8周,10-16周(双)")
        assertTrue(weeks.any { it.start == 1 && it.end == 8 })
        assertTrue(weeks.filter { it.start >= 10 }.all { it.start % 2 == 0 })
        assertTrue(weeks.none { it.start == 9 || it.end == 9 })
    }
}
