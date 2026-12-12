package com.sztu.life.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
        manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_courses)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TOGGLE -> {
                val prefs = context.getSharedPreferences("widget_state", Context.MODE_PRIVATE)
                val tomorrow = !prefs.getBoolean("show_tomorrow", false)
                prefs.edit().putBoolean("show_tomorrow", tomorrow).commit()
                syncAutoRevert(context)
                refreshAll(context)
            }
        }
    }

    private fun buildViews(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_ovolife)
        val settings = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val dark = WidgetData.isAppDark(context)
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
            when {
                showTomorrow && dark -> R.drawable.ic_chevron_left
                showTomorrow -> R.drawable.ic_chevron_left_black
                dark -> R.drawable.ic_chevron_right
                else -> R.drawable.ic_chevron_right_black
            },
        )
        views.setRemoteAdapter(
            R.id.widget_courses,
            android.content.Intent(context, WidgetCourseService::class.java),
        )
        views.setEmptyView(R.id.widget_courses, R.id.widget_empty)
        views.setTextColor(R.id.widget_empty, colors.subtitle)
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
            val ids = manager.getAppWidgetIds(component)
            ids.forEach { id ->
                manager.updateAppWidget(id, TodayTimetableWidgetProvider().buildViews(context))
            }
            manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_courses)
        }

        private val revertHandler = Handler(Looper.getMainLooper())
        @Volatile
        private var revertContext: Context? = null
        private val revertRunnable = Runnable {
            val context = revertContext ?: return@Runnable
            val prefs = context.getSharedPreferences("widget_state", Context.MODE_PRIVATE)
            if (prefs.getBoolean("show_tomorrow", false)) {
                prefs.edit().putBoolean("show_tomorrow", false).commit()
                refreshAll(context)
            }
        }

        fun syncAutoRevert(context: Context) {
            val widgetPrefs = context.getSharedPreferences("widget_state", Context.MODE_PRIVATE)
            val tomorrow = widgetPrefs.getBoolean("show_tomorrow", false)
            val seconds = FeaturePreferencesStore(context).values.value.widgetAutoRevertSeconds
            if (tomorrow && seconds > 0) scheduleRevert(context, seconds) else cancelRevert(context)
        }

        fun scheduleRevert(context: Context, seconds: Int = 3) {
            revertContext = context.applicationContext
            revertHandler.removeCallbacks(revertRunnable)
            revertHandler.postDelayed(revertRunnable, seconds * 1_000L)
        }

        fun cancelRevert(context: Context) {
            revertHandler.removeCallbacks(revertRunnable)
        }

        private const val ACTION_TOGGLE = "com.sztu.life.widget.TOGGLE_TOMORROW"
        private const val REQUEST_TOGGLE = 100
        private const val REQUEST_CAMPUS = 101
        private const val REQUEST_OPEN = 102
    }
}





