package com.sztu.life.timetable.domain

import com.sztu.life.notification.ReminderSchedule
import com.sztu.life.timetable.data.FeaturePreferences
import com.sztu.life.timetable.importer.SztuExamImporter
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.widget.WidgetData
import java.time.ZonedDateTime
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.Assert.*
import org.junit.Test

class ExamDateTest {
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
            assertEquals("09:00", WidgetData.snapshot(timetable, prefs, false,
                ZonedDateTime.parse("2026-09-14T08:00:00Z"), local).entries.single().start)
            assertTrue(reminders.on(LocalDate(2026, 9, 21)).isEmpty())
        }
    }
}
