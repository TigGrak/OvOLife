package com.sztu.life.notification

import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.WeekRange
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderPlannerTest {

    private val zone = TimeZone.UTC

    private fun millis(date: LocalDate, hour: Int, minute: Int): Long =
        LocalDateTime(date, LocalTime(hour, minute)).toInstant(zone).toEpochMilliseconds()

    private fun course(
        id: String,
        weekday: Int,
        weeks: List<WeekRange> = listOf(WeekRange(1, 20)),
    ) = Course(
        id = id,
        name = id,
        teacher = "",
        room = "C-101",
        weekday = weekday,
        startPeriod = 1,
        endPeriod = 2,
        weeks = weeks,
        colorIndex = 0,
    )

    @Test
    fun plansFutureClassesAcrossDaysInsteadOfOnlyToday() {
        val monday = LocalDate(2026, 12, 14)
        val firstMonday = LocalDate(2026, 8, 31)
        val plan = ReminderPlanner.plan(
            courses = listOf(course("tuesday", weekday = 2)),
            firstMonday = firstMonday,
            fromDate = monday,
            nowMillis = millis(monday, 0, 0),
            reminderMinutes = 15,
            horizonDays = 3,
            zone = zone,
        )
        assertEquals(1, plan.size)
        assertEquals(
            millis(LocalDate(2026, 12, 15), 8, 15),
            plan.single().triggerAtMillis,
        )
    }

    @Test
    fun customStartAppliesOnlyToTheSelectedOccurrenceAndMovesItsAlarm() {
        val tuesday = LocalDate(2026, 12, 15)
        val plan = ReminderPlanner.plan(
            listOf(course("demo", weekday = 2)), LocalDate(2026, 8, 31), tuesday,
            millis(tuesday, 0, 0), 15, horizonDays = 8, zone = zone,
            startFor = { _, date -> if (date == tuesday) 10 * 60 else 8 * 60 + 30 },
        )
        assertEquals(listOf("10:00", "08:30"), plan.map { it.label })
        assertEquals(millis(tuesday, 9, 45), plan.first().triggerAtMillis)
    }

    @Test
    fun skipsRemindersWhoseTriggerTimeAlreadyPassed() {
        val tuesday = LocalDate(2026, 12, 15)
        val plan = ReminderPlanner.plan(
            courses = listOf(course("today", weekday = 2)),
            firstMonday = LocalDate(2026, 8, 31),
            fromDate = tuesday,
            nowMillis = millis(tuesday, 8, 20),
            reminderMinutes = 15,
            horizonDays = 1,
            zone = zone,
        )
        assertTrue(plan.isEmpty())
    }

    @Test
    fun filtersOutCoursesOutsideTheirActiveWeeks() {
        val monday = LocalDate(2026, 12, 14)
        val plan = ReminderPlanner.plan(
            courses = listOf(course("old", weekday = 2, weeks = listOf(WeekRange(1, 5)))),
            firstMonday = LocalDate(2026, 8, 31),
            fromDate = monday,
            nowMillis = millis(monday, 0, 0),
            reminderMinutes = 15,
            horizonDays = 3,
            zone = zone,
        )
        assertTrue(plan.isEmpty())
    }

    @Test
    fun plansOnlyUpToTheRequestedHorizon() {
        val monday = LocalDate(2026, 12, 14)
        val plan = ReminderPlanner.plan(
            courses = listOf(course("weekly", weekday = 2)),
            firstMonday = LocalDate(2026, 8, 31),
            fromDate = monday,
            nowMillis = millis(monday, 0, 0),
            reminderMinutes = 10,
            horizonDays = 14,
            zone = zone,
        )
        assertEquals(2, plan.size)
    }
}
