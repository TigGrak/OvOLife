package com.sztu.life.settings

import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class SemesterStartDateTest {
    @Test
    fun monthAndYearChangesClampDaysToTheGregorianCalendar() {
        assertEquals(LocalDate(2024, 4, 30), semesterDateWithParts(2024, 4, 31))
        assertEquals(LocalDate(2024, 2, 29), semesterDateWithParts(2024, 2, 31))
        assertEquals(LocalDate(2023, 2, 28), semesterDateWithParts(2023, 2, 29))
        assertEquals(LocalDate(1900, 2, 28), semesterDateWithParts(1900, 2, 29))
        assertEquals(LocalDate(2000, 2, 29), semesterDateWithParts(2000, 2, 29))
        assertEquals(LocalDate(2100, 2, 28), semesterDateWithParts(2100, 2, 29))
    }

    @Test
    fun bothPickersRetainTheOldFullRange() {
        assertEquals(LocalDate(1900, 1, 1), semesterDateWithinRange(LocalDate(1899, 12, 31)))
        assertEquals(LocalDate(2100, 12, 31), semesterDateWithinRange(LocalDate(2101, 1, 1)))
        assertEquals(LocalDate(2024, 2, 29), semesterDateWithinRange(LocalDate(2024, 2, 29)))
    }

    @Test
    fun materialCardHasScreenGuttersAndDoesNotGrowOnTablets() {
        assertEquals(288.dp, materialSemesterDialogWidth(320.dp))
        assertEquals(306.dp, materialSemesterDialogWidth(327.dp))
        assertEquals(328.dp, materialSemesterDialogWidth(360.dp))
        assertEquals(344.dp, materialSemesterDialogWidth(392.dp))
        assertEquals(360.dp, materialSemesterDialogWidth(840.dp))
    }
}
