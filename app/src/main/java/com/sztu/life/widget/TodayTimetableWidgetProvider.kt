package com.sztu.life.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.ovolife.app.R
import com.ovolife.app.ui.MainActivity
import com.sztu.life.timetable.data.FeaturePreferencesStore
import com.sztu.life.timetable.data.TimetableStore
import com.sztu.life.timetable.domain.WeekMath
import com.sztu.life.timetable.model.Course
import kotlin.math.abs
import kotlinx.datetime.plus

/**
 * Classic RemoteViews widget. Native buttons + explicit PendingIntents are the
 * only reliable combination across AOSP, MIUI and ColorOS.
 */
class TodayTimetableWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refreshAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_REFRESH -> refreshAll(context)
            ACTION_TOGGLE -> {
                val now = System.currentTimeMillis()
                if (now - lastToggleAt < 400L) return
                lastToggleAt = now
                val prefs = context.getSharedPreferences("widget_state", Context.MODE_PRIVATE)
                prefs.edit()
                    .putBoolean("show_tomorrow", !prefs.getBoolean("show_tomorrow", false))
                    .commit()
                val manager = AppWidgetManager.getInstance(context)
                val component = ComponentName(context, TodayTimetableWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                ids.forEach { id -> manager.updateAppWidget(id, buildViews(context)) }
                manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_courses)
            }
        }
    }

    private fun buildViews(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_ovolife)
        fun cs(colorRes: Int) = android.content.res.ColorStateList.valueOf(context.getColor(colorRes))
        val bgLight = cs(R.color.widget_bg_light)
        val bgNight = cs(R.color.widget_bg_night)
        val buttonLight = cs(R.color.widget_button_bg_light)
        val buttonNight = cs(R.color.widget_button_bg_night)
        val titleLight = cs(R.color.widget_title_light)
        val titleNight = cs(R.color.widget_title_night)
        val subtitleLight = cs(R.color.widget_subtitle_light)
        val subtitleNight = cs(R.color.widget_subtitle_night)
        val iconLight = cs(R.color.widget_icon_light)
        val iconNight = cs(R.color.widget_icon_night)

        views.setInt(R.id.widget_root, "setBackgroundResource", R.drawable.widget_bg)
        views.setColorStateList(R.id.widget_root, "setBackgroundTintList", bgLight, bgNight)
        views.setInt(R.id.widget_toggle, "setBackgroundResource", R.drawable.widget_button_bg)
        views.setColorStateList(R.id.widget_toggle, "setBackgroundTintList", buttonLight, buttonNight)
        views.setInt(R.id.widget_qr, "setBackgroundResource", R.drawable.widget_button_bg)
        views.setColorStateList(R.id.widget_qr, "setBackgroundTintList", buttonLight, buttonNight)
        views.setColorStateList(R.id.widget_title, "setTextColor", titleLight, titleNight)
        views.setColorStateList(R.id.widget_subtitle, "setTextColor", subtitleLight, subtitleNight)
        views.setColorStateList(R.id.widget_footer, "setTextColor", subtitleLight, subtitleNight)
        views.setColorStateList(R.id.widget_toggle, "setImageTintList", iconLight, iconNight)
        views.setColorStateList(R.id.widget_qr, "setImageTintList", iconLight, iconNight)
        views.setImageViewResource(R.id.widget_toggle, R.drawable.ic_chevron_right)
        views.setImageViewResource(R.id.widget_qr, R.drawable.ic_qr_code)

        val prefs = context.getSharedPreferences("widget_state", Context.MODE_PRIVATE)
        val showTomorrow = prefs.getBoolean("show_tomorrow", false)
        val timetable = TimetableStore(context).timetable.value
        val featurePrefs = FeaturePreferencesStore(context).values.value
        val courses = WidgetData.courses(context, showTomorrow)
        views.setTextViewText(
            R.id.widget_title,
            if (showTomorrow) "明日课程" else "今日课程",
        )
        views.setTextViewText(
            R.id.widget_subtitle,
            timetable.term.ifBlank { "OvOLife" },
        )
        views.setImageViewResource(
            R.id.widget_toggle,
            if (showTomorrow) R.drawable.ic_chevron_left else R.drawable.ic_chevron_right,
        )
        views.setRemoteAdapter(
            R.id.widget_courses,
            android.content.Intent(context, WidgetCourseService::class.java),
        )
        views.setEmptyView(R.id.widget_courses, R.id.widget_empty)
        views.setColorStateList(R.id.widget_empty, "setTextColor", subtitleLight, subtitleNight)
        val completed = if (showTomorrow) 0 else courses.count { WidgetData.isCompleted(it, false) }
        views.setTextViewText(
            R.id.widget_footer,
            if (showTomorrow) "明天 ${courses.size} 节课" else "还剩 ${courses.size - completed} 节",
        )
        views.setOnClickPendingIntent(
            R.id.widget_toggle,
            PendingIntent.getBroadcast(
                context,
                REQUEST_TOGGLE,
                Intent(context, TodayTimetableWidgetProvider::class.java).setAction(ACTION_TOGGLE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        views.setOnClickPendingIntent(
            R.id.widget_qr,
            PendingIntent.getActivity(
                context,
                REQUEST_CAMPUS,
                Intent(context, MainActivity::class.java)
                    .putExtra("page", 1)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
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

    private fun coursesFor(
        all: List<Course>,
        tomorrow: Boolean,
        showWeekends: Boolean,
        firstMonday: String,
    ): List<Course> {
        val target = WeekMath.today().plus(if (tomorrow) 1 else 0, kotlinx.datetime.DateTimeUnit.DAY)
        val weekday = target.dayOfWeek.ordinal + 1
        if (!showWeekends && weekday > 5) return emptyList()
        val baseline = runCatching { kotlinx.datetime.LocalDate.parse(firstMonday) }.getOrNull()
        val week = WeekMath.weekNumber(baseline, target)
        return all.filter { it.weekday == weekday && (week < 1 || it.activeIn(week)) }
            .sortedBy { it.startPeriod }
            .take(5)
    }

    private fun toMinutes(value: String): Int {
        val parts = value.split(":")
        return (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 +
            (parts.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    private fun courseColor(course: Course): Int {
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
        return palette[abs(course.name.hashCode()) % palette.size]
    }

    companion object {
        @Volatile
        private var lastToggleAt = 0L

        fun refreshAll(context: Context) {
            scheduleNextPeriodRefresh(context)
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, TodayTimetableWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            ids.forEach { id ->
                manager.updateAppWidget(id, TodayTimetableWidgetProvider().buildViews(context))
            }
            manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_courses)
        }

        private const val ACTION_TOGGLE = "com.sztu.life.widget.TOGGLE_TOMORROW"
        private const val ACTION_REFRESH = "com.sztu.life.widget.REFRESH"
        private const val REQUEST_TOGGLE = 100
        private const val REQUEST_CAMPUS = 101
        private const val REQUEST_OPEN = 102
        private const val REQUEST_REFRESH = 103

        private fun scheduleNextPeriodRefresh(context: Context) {
            val now = WeekMath.now()
            val nowMinutes = now.hour * 60 + now.minute
            val nextEnd = WeekMath.periods.mapNotNull { period ->
                val parts = period.end.split(":")
                (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 +
                    (parts.getOrNull(1)?.toIntOrNull() ?: 0)
            }.filter { it > nowMinutes }.minOrNull()
            val delay = if (nextEnd != null) {
                ((nextEnd - nowMinutes) * 60_000L).coerceAtLeast(60_000L)
            } else {
                6 * 60 * 60_000L
            }
            val manager = context.getSystemService(AlarmManager::class.java) ?: return
            val pending = PendingIntent.getBroadcast(
                context,
                REQUEST_REFRESH,
                Intent(context, TodayTimetableWidgetProvider::class.java).setAction(ACTION_REFRESH),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            manager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + delay,
                pending,
            )
        }
    }
}

















