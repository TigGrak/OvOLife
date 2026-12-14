package com.sztu.life.notification

import com.sztu.life.timetable.domain.WeekMath
import com.sztu.life.timetable.model.Course
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant

data class PlannedReminder(
    val course: Course,
    val triggerAtMillis: Long,
    val startsAtMillis: Long,
)

/**
 * Pure reminder planning logic, kept free of Android APIs so it can be unit tested.
 * Plans future occurrences instead of only the current day's remaining classes.
 */
object ReminderPlanner {

    fun plan(
        courses: List<Course>,
        firstMonday: kotlinx.datetime.LocalDate?,
        fromDate: kotlinx.datetime.LocalDate,
        nowMillis: Long,
        reminderMinutes: Int,
        horizonDays: Int = 14,
        zone: TimeZone = TimeZone.currentSystemDefault(),
    ): List<PlannedReminder> {
        val results = mutableListOf<PlannedReminder>()
        repeat(horizonDays.coerceAtLeast(1)) { offset ->
            val date = fromDate.plus(offset, DateTimeUnit.DAY)
            val weekday = date.dayOfWeek.ordinal + 1
            val week = firstMonday?.let { WeekMath.weekNumber(it, date) }
            if (week != null && week <= 0) return@repeat
            courses.asSequence()
                .filter { it.weekday == weekday }
                .filter { week == null || it.activeIn(week) }
                .forEach { course ->
                    val start = WeekMath.period(course.startPeriod)?.start ?: return@forEach
                    val startMillis = runCatching {
                        LocalDateTime(date, LocalTime.parse(start))
                            .toInstant(zone)
                            .toEpochMilliseconds()
                    }.getOrNull() ?: return@forEach
                    val trigger = startMillis - reminderMinutes * 60_000L
                    if (trigger > nowMillis) {
                        results += PlannedReminder(course, trigger, startMillis)
                    }
                }
        }
        return results
            .sortedWith(compareBy({ it.triggerAtMillis }, { it.course.startPeriod }, { it.course.name }))
            .distinctBy { it.course.id to it.triggerAtMillis }
    }
}
