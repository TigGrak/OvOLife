package com.sztu.life.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import com.ovolife.app.R
import com.ovolife.app.ui.MainActivity
import com.sztu.life.notification.ReminderAlarmPolicy
import com.sztu.life.timetable.data.FeaturePreferencesStore
import com.sztu.life.timetable.data.TimetableStore
import com.sztu.life.timetable.data.PersonalScheduleStore
import java.time.ZonedDateTime

/**
 * Classic RemoteViews widget. Native buttons + explicit PendingIntents are the
 * only reliable combination across AOSP, MIUI and ColorOS.
 */
class TodayTimetableWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        dispatchWidgetUpdate(context, ::refreshAll)
    }

    override fun onDisabled(context: Context) {
        dispatchWidgetUpdate(context) {
            cancelRevert(it)
            it.getSystemService(AlarmManager::class.java)?.cancel(refreshIntent(it))
        }
    }

    internal fun buildViews(
        context: Context,
        day: WidgetDay,
        showTomorrow: Boolean,
        term: String,
    ): RemoteViews {
        val appearance = WidgetAppearance(context)
        val layout = if (appearance.isDark) R.layout.widget_ovolife_night else R.layout.widget_ovolife
        val views = RemoteViews(context.packageName, layout)
        appearance.applyTo(views, showTomorrow)
        views.setTextViewText(
            R.id.widget_title,
            context.getString(if (showTomorrow) R.string.widget_title_tomorrow else R.string.widget_title_today),
        )
        views.setTextViewText(R.id.widget_subtitle, term.ifBlank { "OvOLife" })

        // A single binder update replaces the header, rows and count together.
        val items = RemoteViews.RemoteCollectionItems.Builder().setViewTypeCount(1)
        day.entries.forEachIndexed { index, entry ->
            val row = RemoteViews(context.packageName, R.layout.widget_course_item)
            val done = day.completed[index]
            row.setTextViewText(R.id.course_name, entry.name)
            val time = if (entry.estimatedTime) context.getString(R.string.exam_estimated_time, entry.timeRange) else entry.timeRange
            row.setTextViewText(R.id.course_time, time)
            row.setTextViewText(R.id.course_room, entry.room)
            row.setViewVisibility(R.id.course_room, if (entry.room.isBlank()) View.GONE else View.VISIBLE)
            appearance.text(row, R.id.course_name, primary = true)
            appearance.text(row, R.id.course_time)
            appearance.text(row, R.id.course_room)
            appearance.text(row, R.id.course_badge)
            row.setInt(R.id.course_bar, "setBackgroundColor", if (done) Color.GRAY else entry.color)
            row.setViewVisibility(R.id.course_badge, if (done) View.VISIBLE else View.GONE)
            items.addItem(index.toLong(), row)
        }
        views.setRemoteAdapter(R.id.widget_courses, items.build())
        views.setEmptyView(R.id.widget_courses, R.id.widget_empty)
        views.setTextViewText(
            R.id.widget_footer,
            context.getString(
                if (showTomorrow) R.string.widget_footer_tomorrow else R.string.widget_footer_remaining,
                day.remaining,
            ),
        )
        views.setOnClickPendingIntent(
            R.id.widget_toggle,
            PendingIntent.getBroadcast(
                context,
                REQUEST_TOGGLE,
                Intent(context, WidgetActionReceiver::class.java).setAction(ACTION_TOGGLE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        views.setOnClickPendingIntent(
            R.id.widget_qr,
            PendingIntent.getActivity(
                context,
                REQUEST_CAMPUS,
                campusCardWidgetIntent(context),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        val openApp = PendingIntent.getActivity(
            context,
            REQUEST_OPEN,
            Intent(context, MainActivity::class.java)
                .putExtra("page", 0)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        listOf(
            R.id.widget_title,
            R.id.widget_subtitle,
            R.id.widget_footer,
        ).forEach { views.setOnClickPendingIntent(it, openApp) }
        views.setPendingIntentTemplate(R.id.widget_courses, openApp)
        views.setOnClickPendingIntent(R.id.widget_root, openApp)
        return views
    }


    companion object {
        internal fun campusCardWidgetIntent(context: Context): Intent = Intent(context, MainActivity::class.java)
            .putExtra("page", 1)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        const val ACTION_TOGGLE = "com.sztu.life.widget.TOGGLE_TOMORROW"
        const val ACTION_REVERT = "com.sztu.life.widget.REVERT_TOMORROW"
        private const val REQUEST_TOGGLE = 100
        private const val REQUEST_CAMPUS = 101
        private const val REQUEST_OPEN = 102
        private const val REQUEST_REVERT = 103

        const val ACTION_REFRESH = "com.sztu.life.widget.REFRESH"

        private fun refreshIntent(context: Context) = PendingIntent.getBroadcast(
            context, 104, Intent(context, WidgetActionReceiver::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        @Synchronized
        internal fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, TodayTimetableWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            normalizeTomorrow(context)
            val tomorrow = context.getSharedPreferences("widget_state", Context.MODE_PRIVATE)
                .getBoolean("show_tomorrow", false)
            val store = TimetableStore(context)
            val timetable = try { store.timetable.value } finally { store.close() }
            val preferences = FeaturePreferencesStore(context)
            val prefs = try { preferences.values.value } finally { preferences.close() }
            val local = PersonalScheduleStore.snapshot(context)
            val day = WidgetData.snapshot(timetable, prefs, tomorrow, ZonedDateTime.now(), local)
            val views = TodayTimetableWidgetProvider().buildViews(context, day, tomorrow, timetable.term)
            manager.updateAppWidget(ids, views)

            // Separate from tomorrow auto-revert and independent of notification preferences.
            val alarm = context.getSystemService(AlarmManager::class.java) ?: return
            val pending = refreshIntent(context)
            ReminderAlarmPolicy.schedule(
                ReminderAlarmPolicy.mode(Build.VERSION.SDK_INT, ReminderAlarmPolicy.canScheduleExact(context)),
                exact = { alarm.setExactAndAllowWhileIdle(AlarmManager.RTC, day.nextRefresh, pending) },
                fallback = { alarm.setAndAllowWhileIdle(AlarmManager.RTC, day.nextRefresh, pending) },
            )
        }

        @Synchronized
        fun normalizeTomorrow(context: Context): Boolean {
            val prefs = context.getSharedPreferences("widget_state", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("show_tomorrow", false)) return false
            val until = prefs.getLong("show_tomorrow_until", 0L)
            if (until in 1..System.currentTimeMillis()) {
                prefs.edit().putBoolean("show_tomorrow", false).putLong("show_tomorrow_until", 0L).apply()
                return true
            }
            return false
        }

        @Synchronized
        internal fun toggleTomorrow(context: Context) {
            val prefs = context.getSharedPreferences("widget_state", Context.MODE_PRIVATE)
            prefs.edit().putBoolean("show_tomorrow", !prefs.getBoolean("show_tomorrow", false)).apply()
            syncAutoRevert(context)
        }

        @Synchronized
        fun syncAutoRevert(context: Context) {
            val prefs = context.getSharedPreferences("widget_state", Context.MODE_PRIVATE)
            val tomorrow = prefs.getBoolean("show_tomorrow", false)
            val store = FeaturePreferencesStore(context)
            val seconds = try { store.values.value.widgetAutoRevertSeconds } finally { store.close() }
            val alarmManager = context.getSystemService(AlarmManager::class.java)
            val pending = revertPendingIntent(context)
            if (!tomorrow || seconds <= 0) {
                alarmManager?.cancel(pending)
                pending.cancel()
                prefs.edit().putLong("show_tomorrow_until", 0L).apply()
                return
            }
            val triggerAt = System.currentTimeMillis() + seconds * 1000L
            prefs.edit().putLong("show_tomorrow_until", triggerAt).apply()
            val exact = ReminderAlarmPolicy.canScheduleExact(context)
            runCatching {
                if (exact) {
                    alarmManager?.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                } else {
                    alarmManager?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                }
            }
        }

        fun cancelRevert(context: Context) {
            val alarmManager = context.getSystemService(AlarmManager::class.java)
            val pending = PendingIntent.getBroadcast(
                context,
                REQUEST_REVERT,
                Intent(context, WidgetActionReceiver::class.java).setAction(ACTION_REVERT),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (pending != null) {
                alarmManager?.cancel(pending)
                pending.cancel()
            }
        }

        private fun revertPendingIntent(context: Context): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                REQUEST_REVERT,
                Intent(context, WidgetActionReceiver::class.java).setAction(ACTION_REVERT),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}





