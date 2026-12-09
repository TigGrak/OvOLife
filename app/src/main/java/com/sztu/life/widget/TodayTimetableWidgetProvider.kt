package com.sztu.life.widget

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
        ids.forEach { id -> manager.updateAppWidget(id, buildViews(context)) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TOGGLE -> {
                val prefs = context.getSharedPreferences("widget_state", Context.MODE_PRIVATE)
                prefs.edit()
                    .putBoolean("show_tomorrow", !prefs.getBoolean("show_tomorrow", false))
                    .apply()
                val manager = AppWidgetManager.getInstance(context)
                val component = ComponentName(context, TodayTimetableWidgetProvider::class.java)
                manager.getAppWidgetIds(component).forEach { id ->
                    manager.updateAppWidget(id, buildViews(context))
                }
            }
        }
    }

    private fun buildViews(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_ovolife)
        val settings = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val themeMode = settings.getInt("color_mode", 0)
        val systemNight = (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val dark = themeMode == 2 || themeMode == 3 || (themeMode == 0 && systemNight)
        val seed = settings.getInt("key_color", 0).takeIf { it != 0 } ?: 0xFF3B82F6.toInt()
        val scheme = com.materialkolor.scheme.SchemeTonalSpot(
            com.materialkolor.hct.Hct.fromInt(seed),
            dark,
            0.0,
        )
        val mdc = com.materialkolor.dynamiccolor.MaterialDynamicColors()
        val colors = Palette(
            background = mdc.surface().getArgb(scheme),
            title = mdc.onSurface().getArgb(scheme),
            subtitle = mdc.onSurfaceVariant().getArgb(scheme),
            accent = mdc.primary().getArgb(scheme),
            button = mdc.primaryContainer().getArgb(scheme),
        )

        views.setInt(
            R.id.widget_root,
            "setBackgroundResource",
            if (dark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light,
        )
        views.setInt(
            R.id.widget_toggle,
            "setBackgroundResource",
            if (dark) R.drawable.widget_button_bg_dark else R.drawable.widget_button_bg_light,
        )
        views.setInt(
            R.id.widget_qr,
            "setBackgroundResource",
            if (dark) R.drawable.widget_button_bg_dark else R.drawable.widget_button_bg_light,
        )
        views.setTextColor(R.id.widget_title, colors.title)
        views.setTextColor(R.id.widget_subtitle, colors.subtitle)
        views.setTextColor(R.id.widget_footer, colors.subtitle)
        views.setImageViewResource(
            R.id.widget_toggle,
            if (dark) R.drawable.ic_chevron_right else R.drawable.ic_chevron_right_black,
        )
        views.setImageViewResource(
            R.id.widget_qr,
            if (dark) R.drawable.ic_qr_code else R.drawable.ic_qr_code_black,
        )

        val prefs = context.getSharedPreferences("widget_state", Context.MODE_PRIVATE)
        val showTomorrow = prefs.getBoolean("show_tomorrow", false)
        val timetable = TimetableStore(context).timetable.value
        val featurePrefs = FeaturePreferencesStore(context).values.value
        val courses = coursesFor(
            timetable.courses,
            showTomorrow,
            featurePrefs.showWeekends,
            if (featurePrefs.semesterStart.isNotBlank()) featurePrefs.semesterStart else timetable.firstMonday,
        )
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
            when {
                showTomorrow && dark -> R.drawable.ic_chevron_left
                showTomorrow -> R.drawable.ic_chevron_left_black
                dark -> R.drawable.ic_chevron_right
                else -> R.drawable.ic_chevron_right_black
            },
        )

        views.removeAllViews(R.id.widget_courses)
        val nowMinutes = WeekMath.now().let { it.hour * 60 + it.minute }
        var completed = 0
        courses.forEach { course ->
            val row = RemoteViews(context.packageName, R.layout.widget_course_item)
            row.setTextViewText(R.id.course_name, course.name)
            row.setTextViewText(
                R.id.course_time,
                "${WeekMath.period(course.startPeriod)?.start.orEmpty()} · ${course.room}",
            )
            row.setTextColor(R.id.course_name, colors.title)
            row.setTextColor(R.id.course_time, colors.subtitle)
            val end = WeekMath.period(course.endPeriod)?.end.orEmpty()
            val done = !showTomorrow && end.isNotBlank() && nowMinutes >= toMinutes(end)
            if (done) completed++
            row.setInt(
                R.id.course_bar,
                "setBackgroundColor",
                if (done) Color.GRAY else courseColor(course),
            )
            row.setViewVisibility(R.id.course_badge, if (done) View.VISIBLE else View.GONE)
            views.addView(R.id.widget_courses, row)
        }
        if (courses.isEmpty()) {
            val empty = RemoteViews(context.packageName, R.layout.widget_empty_item)
            empty.setTextViewText(R.id.empty_text, "没有课程")
            empty.setTextColor(R.id.empty_text, colors.subtitle)
            views.addView(R.id.widget_courses, empty)
        }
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
            R.id.widget_courses,
            R.id.widget_footer,
        ).forEach { views.setOnClickPendingIntent(it, openApp) }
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

    private data class Palette(
        val background: Int,
        val title: Int,
        val subtitle: Int,
        val accent: Int,
        val button: Int,
    )

    companion object {
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, TodayTimetableWidgetProvider::class.java)
            manager.getAppWidgetIds(component).forEach { id ->
                manager.updateAppWidget(id, TodayTimetableWidgetProvider().buildViews(context))
            }
        }

        private const val ACTION_TOGGLE = "com.sztu.life.widget.TOGGLE_TOMORROW"
        private const val REQUEST_TOGGLE = 100
        private const val REQUEST_CAMPUS = 101
        private const val REQUEST_OPEN = 102
    }
}








