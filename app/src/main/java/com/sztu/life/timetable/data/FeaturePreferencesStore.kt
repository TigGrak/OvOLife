package com.sztu.life.timetable.data

import android.content.Context
import com.sztu.life.notification.ReminderScheduler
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
)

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
            .putString(KEY_SEMESTER_START, next.semesterStart)
            .putInt(KEY_REFRESH_DAYS, next.autoRefreshDays)
            .putBoolean(KEY_NOTIFICATIONS, next.notificationsEnabled)
            .putInt(KEY_REMINDER, next.reminderMinutes)
            .putInt(KEY_WIDGET_AUTO_REVERT, next.widgetAutoRevertSeconds)
        if (previous.semesterStart != next.semesterStart || previous.notificationsEnabled != next.notificationsEnabled ||
            previous.reminderMinutes != next.reminderMinutes
        ) ReminderScheduler.save(app) { check(editor.commit()) } else editor.apply()
        _values.value = next
    }

    private fun read(): FeaturePreferences = FeaturePreferences(
        showWeekends = prefs.getBoolean(KEY_WEEKENDS, true),
        autoRefreshDays = prefs.getInt(KEY_REFRESH_DAYS, 1),
        semesterStart = prefs.getString(KEY_SEMESTER_START, "").orEmpty(),
        notificationsEnabled = prefs.getBoolean(KEY_NOTIFICATIONS, false),
        reminderMinutes = prefs.getInt(KEY_REMINDER, 15),
        widgetAutoRevertSeconds = prefs.getInt(KEY_WIDGET_AUTO_REVERT, 3),
    )

    private companion object {
        const val PREFS = "sztu_feature_prefs"
        const val KEY_WEEKENDS = "show_weekends"
        const val KEY_REFRESH_DAYS = "auto_refresh_days"
        const val KEY_SEMESTER_START = "semester_start"
        const val KEY_NOTIFICATIONS = "notifications_enabled"
        const val KEY_REMINDER = "reminder_minutes"
        const val KEY_WIDGET_AUTO_REVERT = "widget_auto_revert_seconds"
    }
}



