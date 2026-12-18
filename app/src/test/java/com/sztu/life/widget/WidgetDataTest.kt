package com.sztu.life.widget

import com.sztu.life.timetable.data.FeaturePreferences
import com.sztu.life.timetable.domain.CourseOverride
import com.sztu.life.timetable.domain.PersonalEvent
import com.sztu.life.timetable.domain.PersonalSchedule
import com.sztu.life.timetable.domain.ScheduleResolver
import com.sztu.life.timetable.domain.ScheduleTime
import com.sztu.life.timetable.domain.ScheduleWindow
import kotlinx.datetime.LocalDate
import com.sztu.life.timetable.model.WeekRange
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetDataTest {
    private val now = ZonedDateTime.parse("2026-12-16T09:09:59+08:00[Asia/Shanghai]")
    private val course = Course("a", "A", "", "", 3, 1, 1, emptyList(), 0)
    private val timetable = Timetable(courses = listOf(
        course, course.copy(id = "b", startPeriod = 2, endPeriod = 2),
        course.copy(id = "c", weekday = 4),
    ))

    @Test
    fun nextAlarmAndCountAdvanceAtEachEndIncludingExactBoundary() {
        val before = WidgetData.snapshot(timetable, FeaturePreferences(), false, now)
        assertEquals(2, before.remaining)
        assertEquals(now.plusSeconds(1).toInstant().toEpochMilli(), before.nextRefresh)
        val after = WidgetData.snapshot(timetable, FeaturePreferences(), false, now.plusSeconds(1))
        assertEquals(listOf(true, false), after.completed)
        assertEquals(1, after.remaining)
        assertEquals(now.plusSeconds(1).plusMinutes(45).toInstant().toEpochMilli(), after.nextRefresh)
    }

    @Test
    fun widgetRendersEffectiveCourseTimesAndPersonalEventsTogether() {
        val synthetic = course.copy(weeks = listOf(WeekRange(1, 2)))
        val source = Timetable("demo", "2026-12-14", listOf(synthetic))
        val window = ScheduleWindow.of(source, "", PersonalSchedule(), LocalDate(2026, 12, 16))
        val local = PersonalSchedule(
            events = listOf(PersonalEvent("event", "B", "2026-12-16", ScheduleTime(630, 645))),
            overrides = listOf(CourseOverride(ScheduleResolver.key(source, window, 1, synthetic), ScheduleTime(600, 630))),
        )
        val day = WidgetData.snapshot(source, FeaturePreferences(), false, now, local)
        assertEquals(listOf("A", "B"), day.entries.map { it.name })
        assertEquals(listOf("10:00", "10:30"), day.entries.map { it.start })
        assertEquals(now.withHour(10).withMinute(30).withSecond(0).toInstant().toEpochMilli(), day.nextRefresh)
    }

    @Test
    fun tomorrowAndFinishedDayRefreshAtLocalMidnight() {
        val late = now.withHour(23)
        val midnight = late.toLocalDate().plusDays(1).atStartOfDay(late.zone).toInstant().toEpochMilli()
        val today = WidgetData.snapshot(timetable, FeaturePreferences(), false, late)
        val tomorrow = WidgetData.snapshot(timetable, FeaturePreferences(), true, late)
        assertEquals(0, today.remaining)
        assertEquals(1, tomorrow.remaining)
        assertEquals(midnight, today.nextRefresh)
        assertEquals(midnight, tomorrow.nextRefresh)
    }
}
