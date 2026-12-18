package com.sztu.life.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

internal val reminderScope = CoroutineScope(Dispatchers.IO + kotlinx.coroutines.SupervisorJob())

private fun BroadcastReceiver.finishOnWorker(block: () -> Unit) {
    val pending = goAsync()
    reminderScope.launch {
        try {
            block()
        } catch (error: Exception) {
            android.util.Log.w("ScheduleReminders", "Reconciliation failed", error)
        } finally {
            pending?.finish()
        }
    }
}

class ClassReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = finishOnWorker {
        ReminderScheduler.receive(context, intent)
    }
}

/** Re-arms reminders after reboot/app update, since AlarmManager entries do not survive. */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = finishOnWorker {
        if (ReminderAlarmPolicy.shouldRescheduleAfterSystemChange(intent.action)) {
            ReminderScheduler.reschedule(context)
            com.sztu.life.widget.TodayTimetableWidgetProvider.refreshAll(context)
        }
    }
}

/** Re-arms reminders when the user grants/revokes exact-alarm access in system settings. */
class ExactAlarmPermissionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = finishOnWorker {
        if (ReminderAlarmPolicy.shouldRescheduleAfterPermissionChange(intent.action)) {
            ReminderScheduler.reschedule(context)
            com.sztu.life.widget.TodayTimetableWidgetProvider.refreshAll(context)
        }
    }
}

/** Recovery for system changes that do not deliver a broadcast, including exact access revocation. */
class ReminderRefreshWorker(
    appContext: Context,
    params: androidx.work.WorkerParameters,
) : androidx.work.CoroutineWorker(appContext, params) {
    override suspend fun doWork(): androidx.work.ListenableWorker.Result {
        return if (ReminderScheduler.reschedule(applicationContext)) androidx.work.ListenableWorker.Result.success()
        else androidx.work.ListenableWorker.Result.retry()
    }
}
