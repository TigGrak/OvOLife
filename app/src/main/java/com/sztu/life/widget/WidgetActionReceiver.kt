package com.sztu.life.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Non-exported receiver for widget clicks and refresh/revert alarms, so the exported
 * AppWidgetProvider never accepts custom actions from other apps.
 */
class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences("widget_state", Context.MODE_PRIVATE)
        when (intent.action) {
            TodayTimetableWidgetProvider.ACTION_REFRESH -> TodayTimetableWidgetProvider.refreshAll(context)
            TodayTimetableWidgetProvider.ACTION_TOGGLE -> {
                val tomorrow = !prefs.getBoolean("show_tomorrow", false)
                prefs.edit().putBoolean("show_tomorrow", tomorrow).apply()
                TodayTimetableWidgetProvider.syncAutoRevert(context)
                TodayTimetableWidgetProvider.refreshAll(context)
            }
            TodayTimetableWidgetProvider.ACTION_REVERT -> {
                if (prefs.getBoolean("show_tomorrow", false)) {
                    prefs.edit()
                        .putBoolean("show_tomorrow", false)
                        .putLong("show_tomorrow_until", 0L)
                        .apply()
                    TodayTimetableWidgetProvider.refreshAll(context)
                }
            }
        }
    }
}
