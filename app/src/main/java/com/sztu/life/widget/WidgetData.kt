package com.sztu.life.widget

import com.sztu.life.timetable.data.FeaturePreferences
import com.sztu.life.timetable.domain.PersonalSchedule
import com.sztu.life.timetable.domain.ScheduleColors
import com.sztu.life.timetable.domain.ScheduleItem
import com.sztu.life.timetable.domain.ScheduleResolver
import com.sztu.life.timetable.domain.ScheduleWindow
import com.sztu.life.timetable.domain.WeekMath
import com.sztu.life.timetable.model.Timetable
import java.time.ZonedDateTime
import kotlinx.datetime.LocalDate

internal data class WidgetDay(
    val entries: List<WidgetEntry>,
    val completed: List<Boolean>,
    val nextRefresh: Long,
) {
    val remaining get() = completed.count { !it }
}

internal data class WidgetEntry(
    val name: String, val room: String, val timeRange: String, val color: Int,
    val estimatedTime: Boolean = false,
)

internal object WidgetData {
    fun snapshot(
        timetable: Timetable,
        prefs: FeaturePreferences,
        tomorrow: Boolean,
        now: ZonedDateTime,
        local: PersonalSchedule = PersonalSchedule(),
    ): WidgetDay {
        val date = now.toLocalDate().plusDays(if (tomorrow) 1L else 0L)
        val day = LocalDate.parse(date.toString())
        val today = LocalDate.parse(now.toLocalDate().toString())
        val weekday = date.dayOfWeek.value
        val semesterStart = prefs.semesterStartFor(timetable)
        val window = ScheduleWindow.of(timetable, semesterStart, local, today)
        val hasBaseline = ScheduleWindow.hasOfficialAnchor(timetable, semesterStart) ||
            WeekMath.parseDate(local.standaloneFirstMonday) != null
        val items = (if (hasBaseline && window.includes(day)) {
            ScheduleResolver.week(timetable, local, window, window.weekOf(day)).filter { it.date == day }
        } else if (!hasBaseline) {
            // Preserve the original widget's preview when no semester anchor is configured.
            timetable.courses.filter { ScheduleResolver.examDate(it) == null && it.weekday == weekday }.map { course ->
                ScheduleItem(course.name, day, ScheduleResolver.originalTime(course), course = course)
            }
        } else emptyList()) + if (!hasBaseline || !window.includes(day)) {
            ScheduleResolver.datedExams(timetable).filter { it.date == day }
        } else emptyList()
        val visible = items.filter { it.eventId != null || it.isEdited || prefs.showWeekends || weekday <= 5 }
            .sortedBy { it.time.start }
        val colors = ScheduleColors.forSchedule(timetable, local)
        var next = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
        val completed = visible.map { item ->
            val end = item.time.end
            val finish = if (end == 1440) date.plusDays(1).atStartOfDay(now.zone)
                else date.atTime(end / 60, end % 60).atZone(now.zone)
            if (finish > now && finish < next) next = finish
            finish <= now
        }
        val entries = visible.map { item ->
            WidgetEntry(
                item.name, item.room, item.time.label(), colors.getValue(ScheduleColors.key(item.name)),
                estimatedTime = item.course?.let(ScheduleResolver::isExamTimeEstimated) == true,
            )
        }
        return WidgetDay(entries, completed, next.toInstant().toEpochMilli())
    }
}

