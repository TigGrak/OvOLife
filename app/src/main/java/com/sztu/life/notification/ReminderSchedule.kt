package com.sztu.life.notification

import android.content.Context
import com.sztu.life.timetable.data.FeaturePreferences
import com.sztu.life.timetable.data.FeaturePreferencesStore
import com.sztu.life.timetable.data.PersonalScheduleStore
import com.sztu.life.timetable.data.TimetableStore
import com.sztu.life.timetable.domain.PersonalSchedule
import com.sztu.life.timetable.domain.ScheduleItem
import com.sztu.life.timetable.domain.ScheduleResolver
import com.sztu.life.timetable.domain.ScheduleWindow
import com.sztu.life.timetable.domain.WeekMath
import com.sztu.life.timetable.model.Timetable
import java.security.MessageDigest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/** Both scheduling and delivery see the same final dates, times, room and occurrence-level notes. */
internal class ReminderSchedule(
    private val timetable: Timetable,
    val preferences: FeaturePreferences,
    local: PersonalSchedule,
    today: LocalDate,
    private val zone: TimeZone = TimeZone.currentSystemDefault(),
) {
    private val semesterStart = preferences.semesterStartFor(timetable)
    private val window = ScheduleWindow.of(timetable, semesterStart, local, today)
    private val officialAnchor = ScheduleWindow.hasOfficialAnchor(timetable, semesterStart)
    private val anchored = officialAnchor ||
        WeekMath.parseDate(local.standaloneFirstMonday) != null
    private val resolved by lazy { ScheduleResolver.schedule(timetable, local, window) }
    private val datedOutsideResolved by lazy {
        ScheduleResolver.datedExams(timetable).filter { !anchored || !window.includes(it.date) }
    }

    fun on(date: LocalDate): List<PlannedReminder> {
        val effective = resolved[window.weekOf(date)].orEmpty().filter { it.date == date }
        val items = if (anchored) effective else effective.filter { it.eventId != null } + weeklySource(date)
        return (items + datedOutsideResolved.filter { it.date == date }).mapNotNull(::plan).distinctBy { it.identity }
    }

    // Preserve the legacy weekly behavior for imports with no semester date.
    private fun weeklySource(date: LocalDate): List<ScheduleItem> =
        timetable.courses.filter { !it.exam &&
            it.weekday == date.dayOfWeek.ordinal + 1 && WeekMath.period(it.startPeriod) != null }
            .map { ScheduleItem(it.name, date, ScheduleResolver.originalTime(it), course = it) }

    private fun plan(item: ScheduleItem): PlannedReminder? {
        val course = item.course
        if (course?.exam == true && ScheduleResolver.examDate(course) == null) {
            val week = course.weeks.firstOrNull()?.start ?: return null
            if (!officialAnchor || week < 1 || course.weeks.any { it.start != week || it.end != week }) return null
        }
        return ReminderPlanner.forItem(item, identity(item, timetable), preferences.reminderMinutes, zone)
    }

    fun candidates(today: LocalDate): List<PlannedReminder> {
        val anchoredItems = resolved.values.flatten().filter { anchored || it.eventId != null }
        val weekly = if (anchored) emptyList() else (-1..7).flatMap { weeklySource(today.plus(it, DateTimeUnit.DAY)) }
        return (anchoredItems + weekly + datedOutsideResolved).mapNotNull(::plan).distinctBy { it.identity }
    }

    companion object {
        fun identity(item: ScheduleItem, timetable: Timetable): String {
            val ref = item.occurrence
            return reminderDigest(timetable.accountScope, timetable.term,
                if (item.eventId != null) "event" else "course",
                item.eventId ?: item.course?.id.orEmpty(), ref?.rule ?: "default",
                ref?.date ?: item.date.toString())
        }

        fun read(context: Context, today: LocalDate): ReminderSchedule {
            val prefs = FeaturePreferencesStore(context)
            val preferences = try { prefs.values.value } finally { prefs.close() }
            val source = TimetableStore(context)
            val timetable = try { source.timetable.value } finally { source.close() }
            return ReminderSchedule(timetable, preferences, PersonalScheduleStore.snapshot(context), today)
        }
    }
}

// PendingIntent data and Notification tags contain no name, room, account or note.
internal fun reminderDigest(vararg fields: String): String = MessageDigest.getInstance("SHA-256").run {
    fields.forEach { field ->
        update(field.length.toString().toByteArray(Charsets.UTF_8))
        update(0)
        update(field.toByteArray(Charsets.UTF_8))
    }
    val hex = "0123456789abcdef"
    buildString(64) {
        digest().forEach { byte ->
            val b = byte.toInt() and 0xff
            append(hex[b ushr 4])
            append(hex[b and 15])
        }
    }
}
