package com.sztu.life.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sztu.life.widget.refreshTimetableWidgetAndWait
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

internal val reminderScope = CoroutineScope(Dispatchers.IO + kotlinx.coroutines.SupervisorJob())

private fun BroadcastReceiver.finishOnWorker(block: suspend () -> Unit) {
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
            ReminderScheduler.reschedule(context, forceRearm = true)
            if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                // Keep any newer pending download. Only remove the installer's obsolete cache.
                runCatching {
                    val apk = com.ovolife.app.ui.util.UpdateDownloader.file(context)
                    if (apk.isFile && com.ovolife.app.ui.util.ApkVerifier.verify(context, apk) ==
                        com.ovolife.app.R.string.update_package_not_newer
                    ) apk.delete()
                }
            }
            refreshTimetableWidgetAndWait(context)
        }
    }
}

/** Re-arms reminders when the user grants/revokes exact-alarm access in system settings. */
class ExactAlarmPermissionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = finishOnWorker {
        if (ReminderAlarmPolicy.shouldRescheduleAfterPermissionChange(intent.action)) {
            ReminderScheduler.reschedule(context, forceRearm = true)
            refreshTimetableWidgetAndWait(context)
        }
    }
}
