package com.sztu.life.widget

import com.sztu.life.timetable.data.FeaturePreferences
import com.sztu.life.timetable.domain.WeekMath
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.datetime.LocalDate

internal data class WidgetDay(
    val courses: List<Course>,
    val completed: List<Boolean>,
    val nextRefresh: Long,
) {
    val remaining get() = completed.count { !it }
}

internal object WidgetData {
    fun snapshot(
        timetable: Timetable,
        prefs: FeaturePreferences,
        tomorrow: Boolean,
        now: ZonedDateTime,
    ): WidgetDay {
        val date = now.toLocalDate().plusDays(if (tomorrow) 1L else 0L)
        val baseline = WeekMath.parseDate(prefs.semesterStart.ifBlank { timetable.firstMonday })
        val week = WeekMath.weekNumber(baseline, LocalDate.parse(date.toString()))
        val weekday = date.dayOfWeek.value
        val courses = timetable.courses
            .filter { (prefs.showWeekends || weekday <= 5) && it.weekday == weekday &&
                (week < 1 || it.activeIn(week)) }
            .sortedBy { WeekMath.rowOf(it.startPeriod) }
        var next = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
        val completed = courses.map { course ->
            val end = WeekMath.period(course.endPeriod)?.end ?: return@map false
            val finish = date.atTime(LocalTime.parse(end)).atZone(now.zone)
            if (finish > now && finish < next) next = finish
            finish <= now
        }
        return WidgetDay(courses, completed, next.toInstant().toEpochMilli())
    }

    fun colorFor(course: Course): Int {
        val palette = intArrayOf(
            0xFF3B82F6.toInt(),
            0xFF10B981.toInt(),
            0xFF8B5CF6.toInt(),
            0xFFF59E0B.toInt(),
            0xFFEC4899.toInt(),
            0xFF06B6D4.toInt(),
            0xFF84CC16.toInt(),
            0xFFF97316.toInt(),
        )
        return palette[kotlin.math.abs(course.name.hashCode() % palette.size)]
    }
}

