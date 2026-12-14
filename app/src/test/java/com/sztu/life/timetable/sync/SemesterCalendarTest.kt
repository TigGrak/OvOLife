package com.sztu.life.timetable.sync

import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SemesterCalendarTest {

    private val valid = """
        {"schemaVersion":1,"updatedAt":"2026-08-01T00:00:00Z","semesters":[
          {"id":"2026-2027-1","name":"2026-2027 学年第一学期","firstMonday":"2026-08-31","startDate":"2026-08-31","endDate":"2027-01-17","weeks":20}
        ]}
    """.trimIndent()

    @Test
    fun selectsCurrentSemester() {
        val current = SemesterCalendar.current(valid, LocalDate(2026, 12, 14))
        assertNotNull(current)
        assertEquals("2026-2027-1", current!!.id)
        assertEquals(LocalDate(2026, 8, 31), current.firstMonday)
        assertNull(SemesterCalendar.current(valid, LocalDate(2027, 2, 1)))
    }

    @Test
    fun rejectsInvalidSchemaDatesAndWeekday() {
        assertNull(SemesterCalendar.parse(valid.replace("\"schemaVersion\":1", "\"schemaVersion\":2")))
        assertNull(SemesterCalendar.parse(valid.replace("\"firstMonday\":\"2026-08-31\"", "\"firstMonday\":\"2026-09-01\"")))
        assertNull(SemesterCalendar.parse(valid.replace("\"endDate\":\"2027-01-17\"", "\"endDate\":\"2027-01-16\"")))
        assertNull(SemesterCalendar.parse("not json"))
    }

    @Test
    fun rejectsSemesterNotStartingOnMonday() {
        val bad = valid.replace("\"firstMonday\":\"2026-08-31\"", "\"firstMonday\":\"2026-09-01\"")
        assertFalse(SemesterCalendar.parse(bad)?.isNotEmpty() == true)
    }
}
