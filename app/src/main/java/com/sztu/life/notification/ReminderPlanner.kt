package com.sztu.life.notification

import com.sztu.life.timetable.domain.WeekMath
import com.sztu.life.timetable.domain.ScheduleItem
import com.sztu.life.timetable.domain.ScheduleResolver
import com.sztu.life.timetable.domain.parseScheduleMinute
import com.sztu.life.timetable.domain.formatMinute
import com.sztu.life.timetable.model.Course
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant

internal data class PlannedReminder(
    val item: ScheduleItem,
    val triggerAtMillis: Long,
    val startsAtMillis: Long,
    val token: String,
    val identity: String,
    val endsAtMillis: Long,
) {
    val label: String get() = formatMinute(item.time.start)

    val notificationTag: String get() = "schedule:$identity"
    val timeEstimated: Boolean get() = item.course?.let(ScheduleResolver::isExamTimeEstimated) == true
    val presentation: String get() = reminderDigest(token, item.name, item.room, item.note,
        endsAtMillis.toString() + if (timeEstimated) ":estimated" else "")
}

internal object ReminderPlanner {
    fun plan(
        courses: List<Course>,
        firstMonday: LocalDate?,
        fromDate: LocalDate,
        nowMillis: Long,
        reminderMinutes: Int,
        horizonDays: Int = 14,
        zone: TimeZone = TimeZone.currentSystemDefault(),
        occurrences: ((LocalDate) -> List<Pair<Course, Int>>)? = null,
        startFor: (Course, LocalDate) -> Int? = { course, _ ->
            course.examStartMinute?.takeIf { course.exam }
                ?: WeekMath.period(course.startPeriod)?.start?.let(::parseScheduleMinute)
        },
    ): List<PlannedReminder> = planResolved(fromDate, nowMillis, horizonDays) { date ->
        val weekday = date.dayOfWeek.ordinal + 1
        val week = firstMonday?.let { WeekMath.weekNumber(it, date) }
        val starts = occurrences?.invoke(date) ?: courses.asSequence()
            .filter { course -> ScheduleResolver.examDate(course)?.let { it == date }
                ?: (course.weekday == weekday && (week == null || course.activeIn(week))) }
            .mapNotNull { course -> startFor(course, date)?.let { course to it } }
            .toList()
        starts.mapNotNull { (course, start) ->
            val item = ScheduleItem(course.name, date, ScheduleResolver.originalTime(course).copy(start = start), course = course)
            forItem(item, reminderDigest(course.id, date.toString()), reminderMinutes, zone)
        }
    }

    fun planResolved(
        fromDate: LocalDate,
        nowMillis: Long,
        horizonDays: Int = 14,
        byDate: (LocalDate) -> List<PlannedReminder>,
    ): List<PlannedReminder> = (0 until horizonDays.coerceAtLeast(1)).flatMap { offset ->
        byDate(fromDate.plus(offset, DateTimeUnit.DAY)).filter { it.triggerAtMillis > nowMillis }
    }.sortedWith(compareBy({ it.triggerAtMillis }, { it.item.name }, { it.token })).distinctBy { it.token }

    fun forItem(item: ScheduleItem, identity: String, reminderMinutes: Int, zone: TimeZone): PlannedReminder? {
        val start = item.time.start
        if (start !in 0 until 1440) return null
        val startsAt = runCatching {
            LocalDateTime(item.date, LocalTime(start / 60, start % 60)).toInstant(zone).toEpochMilliseconds()
        }.getOrNull() ?: return null
        val trigger = startsAt - reminderMinutes.coerceAtLeast(0) * 60_000L
        val end = item.time.end.coerceIn(start + 1, 1440)
        val endDate = if (end == 1440) item.date.plus(1, DateTimeUnit.DAY) else item.date
        val endsAt = LocalDateTime(endDate, LocalTime(end / 60 % 24, end % 60)).toInstant(zone)
        return PlannedReminder(item, trigger, startsAt,
            reminderDigest(identity, startsAt.toString(), trigger.toString()), identity, endsAt.toEpochMilliseconds())
    }
}
