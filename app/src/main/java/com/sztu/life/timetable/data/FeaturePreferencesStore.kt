package com.sztu.life.timetable.data

import android.content.Context
import com.sztu.life.notification.ReminderScheduler
import com.sztu.life.timetable.domain.WeekMath
import com.sztu.life.timetable.model.Timetable
import kotlin.math.abs
import kotlinx.datetime.daysUntil
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Feature-level preferences that are separate from appearance settings. */
data class FeaturePreferences(
    val showWeekends: Boolean = true,
    val autoRefreshDays: Int = 1,
    val semesterStart: String = "",
    val notificationsEnabled: Boolean = false,
    val reminderMinutes: Int = 15,
    val widgetAutoRevertSeconds: Int = 3,
    val calendarSemesterId: String = "",
    val calendarSemesterStart: String = "",
    val legacySemesterStart: String = "",
) {
    fun semesterStartFor(timetable: Timetable): String {
        if (WeekMath.parseDate(semesterStart) != null) return semesterStart
        if (calendarSemesterId.isNotBlank() && calendarSemesterId == timetable.term &&
            WeekMath.parseDate(calendarSemesterStart) != null
        ) return calendarSemesterStart

        // Older versions stored both automatic and manual dates under one key.
        val legacy = WeekMath.parseDate(legacySemesterStart) ?: return ""
        val imported = WeekMath.parseDate(timetable.firstMonday)
        return if ((imported == null && timetable.term.isBlank()) ||
            (imported != null && abs(imported.daysUntil(legacy)) <= 42)
        ) legacySemesterStart else ""
    }
}

class FeaturePreferencesStore(context: Context) {
    private val app = context.applicationContext

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _values = MutableStateFlow(read())
    val values: StateFlow<FeaturePreferences> = _values.asStateFlow()

    private val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        _values.value = read()
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun close() {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    fun update(transform: (FeaturePreferences) -> FeaturePreferences) = synchronized(ReminderScheduler) {
        val previous = read()
        val next = transform(previous)
        val editor = prefs.edit()
            .putBoolean(KEY_WEEKENDS, next.showWeekends)
            .putString(KEY_MANUAL_SEMESTER_START, next.semesterStart)
            .putString(KEY_CALENDAR_TERM, next.calendarSemesterId)
            .putString(KEY_CALENDAR_START, next.calendarSemesterStart)
            .putString(KEY_SEMESTER_START, next.legacySemesterStart)
            .putInt(KEY_REFRESH_DAYS, next.autoRefreshDays)
            .putBoolean(KEY_NOTIFICATIONS, next.notificationsEnabled)
            .putInt(KEY_REMINDER, next.reminderMinutes)
            .putInt(KEY_WIDGET_AUTO_REVERT, next.widgetAutoRevertSeconds)
        if (previous.semesterStart != next.semesterStart ||
            previous.calendarSemesterId != next.calendarSemesterId ||
            previous.calendarSemesterStart != next.calendarSemesterStart ||
            previous.legacySemesterStart != next.legacySemesterStart ||
            previous.notificationsEnabled != next.notificationsEnabled ||
            previous.reminderMinutes != next.reminderMinutes
        ) ReminderScheduler.save(app) { check(editor.commit()) } else editor.apply()
        _values.value = next
    }

    private fun read(): FeaturePreferences = FeaturePreferences(
        showWeekends = prefs.getBoolean(KEY_WEEKENDS, true),
        autoRefreshDays = prefs.getInt(KEY_REFRESH_DAYS, 1),
        semesterStart = prefs.getString(KEY_MANUAL_SEMESTER_START, "").orEmpty(),
        calendarSemesterId = prefs.getString(KEY_CALENDAR_TERM, "").orEmpty(),
        calendarSemesterStart = prefs.getString(KEY_CALENDAR_START, "").orEmpty(),
        legacySemesterStart = prefs.getString(KEY_SEMESTER_START, "").orEmpty(),
        notificationsEnabled = prefs.getBoolean(KEY_NOTIFICATIONS, false),
        reminderMinutes = prefs.getInt(KEY_REMINDER, 15),
        widgetAutoRevertSeconds = prefs.getInt(KEY_WIDGET_AUTO_REVERT, 3),
    )

    private companion object {
        const val PREFS = "sztu_feature_prefs"
        const val KEY_WEEKENDS = "show_weekends"
        const val KEY_REFRESH_DAYS = "auto_refresh_days"
        const val KEY_SEMESTER_START = "semester_start"
        const val KEY_MANUAL_SEMESTER_START = "manual_semester_start"
        const val KEY_CALENDAR_TERM = "calendar_semester_id"
        const val KEY_CALENDAR_START = "calendar_semester_start"
        const val KEY_NOTIFICATIONS = "notifications_enabled"
        const val KEY_REMINDER = "reminder_minutes"
        const val KEY_WIDGET_AUTO_REVERT = "widget_auto_revert_seconds"
    }
}



