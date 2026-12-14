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
        normalizeTomorrow(context)
        ids.forEach { id -> manager.updateAppWidget(id, buildViews(context)) }
        manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_courses)
    }

    private fun buildViews(context: Context): RemoteViews {
        normalizeTomorrow(context)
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
        val courses = WidgetData.courses(context, showTomorrow)
        views.setTextViewText(
            R.id.widget_title,
            if (showTomorrow) context.getString(R.string.widget_title_tomorrow) else context.getString(R.string.widget_title_today),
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
            if (showTomorrow) {
                context.getString(R.string.widget_footer_tomorrow, courses.size)
            } else {
                context.getString(R.string.widget_footer_remaining, courses.size - completed)
            },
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


    private data class Palette(
        val background: Int,
        val title: Int,
        val subtitle: Int,
        val accent: Int,
        val button: Int,
    )

    companion object {
        const val ACTION_TOGGLE = "com.sztu.life.widget.TOGGLE_TOMORROW"
        const val ACTION_REVERT = "com.sztu.life.widget.REVERT_TOMORROW"
        private const val REQUEST_TOGGLE = 100
        private const val REQUEST_CAMPUS = 101
        private const val REQUEST_OPEN = 102
        private const val REQUEST_REVERT = 103

        fun refreshAll(context: Context) {
            normalizeTomorrow(context)
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, TodayTimetableWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            ids.forEach { id -> manager.updateAppWidget(id, TodayTimetableWidgetProvider().buildViews(context)) }
            manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_courses)
        }

        fun normalizeTomorrow(context: Context) {
            val prefs = context.getSharedPreferences("widget_state", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("show_tomorrow", false)) return
            val until = prefs.getLong("show_tomorrow_until", 0L)
            if (until in 1 until System.currentTimeMillis()) {
                prefs.edit().putBoolean("show_tomorrow", false).putLong("show_tomorrow_until", 0L).apply()
            }
        }

        fun syncAutoRevert(context: Context) {
            val prefs = context.getSharedPreferences("widget_state", Context.MODE_PRIVATE)
            val tomorrow = prefs.getBoolean("show_tomorrow", false)
            val seconds = FeaturePreferencesStore(context).values.value.widgetAutoRevertSeconds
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
            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager?.canScheduleExactAlarms() == true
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





