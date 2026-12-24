package com.sztu.life.real

import com.sztu.life.net.JwxtHtml
import com.sztu.life.timetable.importer.SztuExamImporter
import com.sztu.life.timetable.importer.SztuTimetableTablesParser
import com.sztu.life.timetable.domain.ScheduleResolver
import com.sztu.life.timetable.domain.ScheduleTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression tests from real, sanitized JWXT responses captured during manual acceptance. */
class RealJwxtFixtureTest {

    private fun fixture(name: String): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/$name")) {
            "Missing fixture: $name"
        }.bufferedReader().use { it.readText() }

    @Test
    fun realTimetableFixtureParsesAndIsSanitized() {
        val html = fixture("jwxt_timetable_real_sanitized.html")
        assertFalse(html.contains("学号"))
        assertFalse(html.contains("班级"))
        assertFalse(html.contains("通知单编号"))
        assertFalse(JwxtHtml.isLoginPage("https://jwxt.sztu.edu.cn/jsxsd/xskb/xskb_list.do", html))

        val rows = JwxtHtml.extractTimetableRows(html)
        assertTrue(rows.size >= 10)
        val parsed = SztuTimetableTablesParser.parse(rows, "2026-2027-1")
        assertNotNull(parsed)
        val courses = requireNotNull(parsed).courses
        assertEquals(23, courses.size)
        assertTrue(courses.all { it.startPeriod in 1..15 && it.endPeriod <= 15 })
        assertTrue(courses.all { it.weekday in 1..7 })
        assertTrue(courses.all { it.weeks.isNotEmpty() })
        assertTrue(courses.all { it.room.isNotBlank() })
        assertTrue(courses.none { "【" in it.room || "】" in it.room })
        assertTrue(courses.any { it.room == "C-5-226" })
        assertTrue(courses.any { it.weeks.any { week -> week.start != week.end } })
    }

    @Test
    fun realExamFixtureParsesAllExamsAndIsSanitized() {
        val html = fixture("jwxt_exams_real_sanitized.html")
        assertFalse(JwxtHtml.isLoginPage("https://jwxt.sztu.edu.cn/jsxsd/xsks/xsksap_list", html))
        val rows = JwxtHtml.extractExamRows(html)
        assertTrue(rows.size >= 9)
        val exams = SztuExamImporter.parseRows(rows, "2026-08-31")
        assertEquals(8, exams.size)
        assertTrue(exams.all { it.name.startsWith("[考试]") })
        assertTrue(exams.all { it.room.isNotBlank() })
        assertTrue(exams.all { it.weeks.isNotEmpty() })
        assertEquals(exams.size, exams.map { it.id }.distinct().size)
        val confirmed = SztuExamImporter.parseConfirmedRows(JwxtHtml.extractExamRows(html, requireExamTable = true), "2026-08-31")
        assertEquals(exams, confirmed)
        val times = exams.map(ScheduleResolver::originalTime)
        assertTrue(ScheduleTime(9 * 60, 11 * 60) in times)
        assertTrue(ScheduleTime(14 * 60 + 30, 16 * 60 + 30) in times)
    }
}
