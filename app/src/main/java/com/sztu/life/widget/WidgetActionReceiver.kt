package com.sztu.life.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Non-exported receiver for widget clicks and refresh/revert alarms, so the exported
 * AppWidgetProvider never accepts custom actions from other apps.
 */
class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        dispatchWidgetUpdate(context) { handleAction(it, action) }
    }

    internal fun handleAction(context: Context, action: String?) {
        when (action) {
            TodayTimetableWidgetProvider.ACTION_REFRESH -> TodayTimetableWidgetProvider.refreshAll(context)
            TodayTimetableWidgetProvider.ACTION_TOGGLE -> {
                TodayTimetableWidgetProvider.toggleTomorrow(context)
                TodayTimetableWidgetProvider.refreshAll(context)
            }
            TodayTimetableWidgetProvider.ACTION_REVERT -> {
                if (TodayTimetableWidgetProvider.normalizeTomorrow(context)) {
                    TodayTimetableWidgetProvider.refreshAll(context)
                }
            }
        }
    }
}

// Keep widget broadcasts in delivery order and give each one time to finish off the main thread.
private val widgetDispatcher = Dispatchers.IO.limitedParallelism(1)
private val widgetScope = CoroutineScope(SupervisorJob() + widgetDispatcher)

// Keep one pending invalidation. If another save arrives during a render, the next
// pass reads the latest committed data instead of replaying every intermediate state.
private val widgetRefreshes = Channel<Context>(Channel.CONFLATED).also { requests ->
    widgetScope.launch {
        for (app in requests) try {
            TodayTimetableWidgetProvider.refreshAll(app)
        } catch (error: Exception) {
            Log.w("TimetableWidget", "Widget refresh failed: ${error.javaClass.simpleName}")
        }
    }
}

internal fun requestTimetableWidgetRefresh(context: Context) {
    widgetRefreshes.trySend(context.applicationContext)
}

// System broadcasts retain their pending result until their refresh completes.
internal suspend fun refreshTimetableWidgetAndWait(context: Context) = withContext(widgetDispatcher) {
    TodayTimetableWidgetProvider.refreshAll(context.applicationContext)
}

internal fun BroadcastReceiver.dispatchWidgetUpdate(context: Context, update: (Context) -> Unit) {
    val pending = goAsync()
    val app = context.applicationContext
    widgetScope.launch {
        try {
            update(app)
        } catch (error: Exception) {
            Log.w("TimetableWidget", "Widget update failed: ${error.javaClass.simpleName}")
        } finally {
            pending?.finish()
        }
    }
}
