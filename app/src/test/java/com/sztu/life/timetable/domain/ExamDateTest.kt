package com.sztu.life.timetable.domain

import com.sztu.life.notification.ReminderSchedule
import com.sztu.life.timetable.data.FeaturePreferences
import com.sztu.life.timetable.data.TimetableMerge
import com.sztu.life.timetable.importer.SztuExamImporter
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.widget.WidgetData
import java.time.ZonedDateTime
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.Assert.*
import org.junit.Test
import com.sztu.life.timetable.remote.JwxtClient
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

class ExamDateTest {
    @Test fun examQueryFallbackReplacesLegacyEstimateWithConfirmedTime() = runBlocking {
        val html = """<table id="dataList"><tr><th>课程名称</th><th>考试时间</th><th>考场</th></tr>
            <tr><td>Exam</td><td>2026-09-14 09:00–11:00</td><td>A101</td></tr></table>"""
        val methods = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            methods += request.method
            val post = request.method == "POST"
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(if (post) 503 else 200).message("Fixture")
                .body(if (post) "".toResponseBody() else html.toResponseBody()).build()
        }.build()
        val fresh = requireNotNull(JwxtClient(client).fetchExams("2026-2027-1", "2026-09-07"))
        val snapshot = Timetable(term = "2026-2027-1", accountScope = "fixture",
            courses = fresh.map { it.copy(examStartMinute = null, examEndMinute = null) })
        val refreshed = snapshot.copy(courses = fresh)
        assertEquals(listOf("POST", "GET"), methods)
        assertTrue(ScheduleResolver.isExamTimeEstimated(
            TimetableMerge.mergeExams(snapshot, refreshed.copy(courses = emptyList())).courses.single(),
        ))
        val confirmed = TimetableMerge.mergeExams(snapshot, refreshed, examsConfirmed = true).courses.single()
        assertFalse(ScheduleResolver.isExamTimeEstimated(confirmed))
        assertEquals(ScheduleTime(540, 660), ScheduleResolver.originalTime(confirmed))
    }

    @Test fun legacyExamsAreMarkedEstimatedUntilExactTimesAreAvailable() {
        val exam = SztuExamImporter.parseRows(listOf(
            listOf("课程名称", "考试时间", "考场"),
            listOf("Exam", "2026-09-14 09:00–11:00", "A101"),
        ), "2026-09-07").single()
        val legacy = exam.copy(examStartMinute = null, examEndMinute = null)
        fun widget(course: com.sztu.life.timetable.model.Course) = WidgetData.snapshot(
            Timetable(firstMonday = "2026-09-07", courses = listOf(course)),
            FeaturePreferences(), false, ZonedDateTime.parse("2026-09-14T08:00:00Z"),
        ).entries.single()
        assertTrue(widget(legacy).estimatedTime)
        assertFalse(widget(exam).estimatedTime)
        assertEquals("09:00–11:00", widget(exam).timeRange)
    }

    @Test fun shiftingTheSemesterBaselineDoesNotMoveAnExam() {
        val date = LocalDate(2026, 9, 14)
        val exams = SztuExamImporter.parseRows(listOf(
            listOf("课程名称", "考试时间", "考场"),
            listOf("Exam", "2026-09-14 09:00–11:00", "A101"),
        ), "2026-09-07")
        val timetable = Timetable(firstMonday = "2026-09-07", courses = exams)
        val local = PersonalSchedule()
        for (start in listOf("2026-09-07", "2026-09-14")) {
            val window = ScheduleWindow.of(timetable, start, local, date)
            val shown = ScheduleResolver.week(timetable, local, window, window.weekOf(date)).single()
            assertEquals(date, shown.date)
            assertEquals(ScheduleTime(540, 660), shown.time)
        }
        // Even outside the visible timetable weeks, the actual day still has its exam reminder and widget row.
        for (start in listOf("2026-09-14", "2026-09-21")) {
            val prefs = FeaturePreferences(semesterStart = start)
            val reminders = ReminderSchedule(timetable, prefs, local, date, TimeZone.UTC)
            assertEquals(date, reminders.on(date).single().item.date)
            assertEquals("09:00–11:00", WidgetData.snapshot(timetable, prefs, false,
                ZonedDateTime.parse("2026-09-14T08:00:00Z"), local).entries.single().timeRange)
            assertTrue(reminders.on(LocalDate(2026, 9, 21)).isEmpty())
        }
    }
}
