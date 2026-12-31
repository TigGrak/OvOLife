package com.sztu.life.timetable.domain

import com.sztu.life.notification.ReminderSchedule
import com.sztu.life.timetable.data.FeaturePreferences
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.timetable.model.WeekRange
import com.sztu.life.widget.WidgetData
import java.time.ZonedDateTime
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SemesterAnchorTest {
    private val spring = LocalDate.parse("2026-03-02")
    private val autumn = LocalDate.parse("2026-09-07")
    private val history = Timetable(
        term = "2025-2026-2", firstMonday = spring.toString(),
        courses = listOf(Course("history", "Historical course", "", "", 1, 1, 2, listOf(WeekRange(1, 1)), 0)),
    )
    private val local = PersonalSchedule()

    @Test fun currentCalendarCannotMoveAHistoricalCourseIntoTheCurrentTerm() {
        for (prefs in listOf(
            FeaturePreferences(calendarSemesterId = "2026-2027-1", calendarSemesterStart = autumn.toString()),
            FeaturePreferences(legacySemesterStart = autumn.toString()),
        )) {
            val window = ScheduleWindow.of(history, prefs.semesterStartFor(history), local, autumn)
            assertEquals(spring, ScheduleResolver.week(history, local, window, 1).single().date)
            val reminders = ReminderSchedule(history, prefs, local, autumn, TimeZone.UTC)
            assertEquals(spring, reminders.on(spring).single().item.date)
            assertTrue(reminders.on(autumn).isEmpty())
            assertTrue(WidgetData.snapshot(history, prefs, false, ZonedDateTime.parse("2026-09-07T08:00:00Z")).entries.isEmpty())
        }
    }

    @Test fun matchingCalendarIsUsedAndManualDateTakesPriority() {
        val current = history.copy(term = "2026-2027-1", firstMonday = "2026-08-31")
        val calendar = FeaturePreferences(calendarSemesterId = current.term, calendarSemesterStart = autumn.toString())
        assertEquals(autumn.toString(), calendar.semesterStartFor(current))
        val manual = calendar.copy(semesterStart = "2026-09-14")
        assertEquals("2026-09-14", manual.semesterStartFor(current))
        assertEquals("2026-09-14", manual.copy(calendarSemesterStart = "2026-09-21").semesterStartFor(current))
    }
}
