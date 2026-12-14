package com.sztu.life.widget

import android.content.Context
import com.sztu.life.timetable.data.FeaturePreferencesStore
import com.sztu.life.timetable.data.TimetableStore
import com.sztu.life.timetable.domain.WeekMath
import com.sztu.life.timetable.model.Course
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

object WidgetData {

    fun context(context: Context) = context.applicationContext

    fun isAppDark(context: Context): Boolean {
        val mode = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
            .getInt("color_mode", 0)
        val systemNight = (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        return when (mode) {
            2, 5, 6 -> true
            1, 4 -> false
            else -> systemNight
        }
    }

    fun courses(context: Context, tomorrow: Boolean): List<Course> {
        TodayTimetableWidgetProvider.normalizeTomorrow(context)
        val timetable = TimetableStore(context).timetable.value
        val prefs = FeaturePreferencesStore(context).values.value
        val target = WeekMath.today().plus(if (tomorrow) 1 else 0, DateTimeUnit.DAY)
        val weekday = target.dayOfWeek.ordinal + 1
        if (!prefs.showWeekends && weekday > 5) return emptyList()
        val baselineText =
            if (prefs.semesterStart.isNotBlank()) prefs.semesterStart else timetable.firstMonday
        val baseline = runCatching { LocalDate.parse(baselineText) }.getOrNull()
        val week = WeekMath.weekNumber(baseline, target)
        return timetable.courses
            .filter { it.weekday == weekday && (week < 1 || it.activeIn(week)) }
            .sortedBy { it.startPeriod }
    }

    fun isCompleted(course: Course, tomorrow: Boolean): Boolean {
        if (tomorrow) return false
        val end = WeekMath.period(course.endPeriod)?.end.orEmpty()
        if (end.isBlank()) return false
        val parts = end.split(":")
        val endMinutes = (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 +
            (parts.getOrNull(1)?.toIntOrNull() ?: 0)
        val now = WeekMath.now()
        return now.hour * 60 + now.minute >= endMinutes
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
        return palette[kotlin.math.abs(course.name.hashCode()) % palette.size]
    }
}

