package com.sztu.life.timetable.sync

import kotlinx.datetime.LocalDate
import org.junit.Assert.*
import org.junit.Test

class SemesterResponseTest {
    private val fixture = """
        {"schemaVersion":1,"semesters":[{"id":"2026-2027-1","name":"Autumn",
         "firstMonday":"2026-09-07","startDate":"2026-09-07","endDate":"2026-09-20","weeks":2}]}
    """.trimIndent()
    private val today = LocalDate(2026, 9, 14)

    @Test fun invalidSuccessfulResponseAndNotModifiedBothUseTheGoodCache() {
        for (body in listOf(null, "<html>error</html>", """{"schemaVersion":1,"semesters":[]}""")) {
            val result = SemesterCalendar.resolveResponse(body, fixture, today)
            assertFalse(result.cacheResponse)
            assertEquals(LocalDate(2026, 9, 7), result.current?.firstMonday)
        }
        assertTrue(SemesterCalendar.resolveResponse(fixture, null, today).cacheResponse)
    }
}
