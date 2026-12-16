package com.sztu.life.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sztu.life.timetable.data.FeaturePreferencesStore
import com.sztu.life.timetable.data.TimetableStore

/** AlarmManager fires this when a class reminder is due. */
class ClassReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReminderScheduler.ACTION_CLASS_REMINDER) return
        val preferenceStore = FeaturePreferencesStore(context)
        val prefs = try {
            preferenceStore.values.value
        } finally {
            preferenceStore.close()
        }
        if (!prefs.notificationsEnabled) return
        val courseId = intent.getStringExtra(ReminderScheduler.EXTRA_COURSE_ID).orEmpty()
        if (courseId.isNotBlank()) {
            val timetableStore = TimetableStore(context)
            val timetable = try {
                timetableStore.timetable.value
            } finally {
                timetableStore.close()
            }
            if (timetable.courses.none { it.id == courseId }) return
        }
        val name = intent.getStringExtra(ReminderScheduler.EXTRA_NAME) ?: return
        val room = intent.getStringExtra(ReminderScheduler.EXTRA_ROOM).orEmpty()
        val time = intent.getStringExtra(ReminderScheduler.EXTRA_TIME).orEmpty()
        ClassReminderNotifier.notify(context, name, room, time)
    }
}

/** Re-arms reminders after reboot/app update, since AlarmManager entries do not survive. */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (ReminderAlarmPolicy.shouldRescheduleAfterSystemChange(intent.action)) {
            ReminderScheduler.reschedule(context)
            com.sztu.life.widget.TodayTimetableWidgetProvider.refreshAll(context)
        }
    }
}

/** Re-arms reminders when the user grants/revokes exact-alarm access in system settings. */
class ExactAlarmPermissionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (ReminderAlarmPolicy.shouldRescheduleAfterPermissionChange(intent.action)) {
            ReminderScheduler.reschedule(context)
            com.sztu.life.widget.TodayTimetableWidgetProvider.refreshAll(context)
        }
    }
}

/** Daily top-up: extends the rolling 14-day alarm window without opening the app. */
class ReminderRefreshWorker(
    appContext: Context,
    params: androidx.work.WorkerParameters,
) : androidx.work.CoroutineWorker(appContext, params) {
    override suspend fun doWork(): androidx.work.ListenableWorker.Result {
        ReminderScheduler.reschedule(applicationContext)
        return androidx.work.ListenableWorker.Result.success()
    }
}
