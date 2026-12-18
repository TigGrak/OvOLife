package com.sztu.life.timetable.domain

import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class TimetableWeekNavigationTest {
    @Test
    fun manualMidweekStartUsesTheSameMondayForWeekDatesAndWeekIndex() {
        val chosenWednesday = LocalDate(2026, 9, 9)
        val weekTwo = LocalDate(2026, 9, 16)
        val page = WeekMath.pageWeek(chosenWednesday, weekTwo, 16)
        val dates = WeekMath.datesOfWeek(chosenWednesday, page)
        assertEquals(2, page)
        assertEquals(LocalDate(2026, 9, 14), dates.first())
        assertEquals(weekTwo, dates[2])
    }

    @Test
    fun beforeAndAfterSemesterUseAnActualPageRatherThanAnImpossibleWeek() {
        val start = LocalDate(2026, 9, 9)
        assertEquals(1, WeekMath.pageWeek(start, LocalDate(2026, 9, 1), 16))
        assertEquals(16, WeekMath.pageWeek(start, LocalDate(2027, 2, 8), 16))
        assertEquals(1, WeekMath.pageWeek(null, LocalDate(2026, 9, 1), 0))
    }
}
