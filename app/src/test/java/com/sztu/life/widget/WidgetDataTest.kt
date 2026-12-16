package com.sztu.life.widget

import com.sztu.life.timetable.data.FeaturePreferences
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
