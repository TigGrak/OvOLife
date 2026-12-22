package com.sztu.life.sync

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.widget.Toast
import com.ovolife.app.R
import com.sztu.life.notification.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

object TimetableSyncScheduler {
    internal const val SYNC = 0x4F564F03
    internal const val REMINDERS = 0x4F564F04

    fun reschedule(context: Context, intervalDays: Int) = schedule(context, SYNC, intervalDays)

    internal fun scheduleReminderCheck(context: Context, enabled: Boolean) =
        schedule(context, REMINDERS, if (enabled) 1 else 0)

    @Synchronized
    private fun schedule(context: Context, id: Int, days: Int) {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        val existing = scheduler.getPendingJob(id)
        if (days <= 0) {
            if (existing != null) scheduler.cancel(id)
            return
        }
        val interval = TimeUnit.DAYS.toMillis(days.toLong())
        val service = ComponentName(context, PeriodicMaintenanceJob::class.java)
        // Replacing an unchanged job on each cold start would reset its deadline and retries.
        if (existing?.service == service && existing.intervalMillis == interval) return
        val builder = JobInfo.Builder(id, service).setPersisted(true).setPeriodic(interval)
        if (id == SYNC) {
            builder.setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setBackoffCriteria(TimeUnit.MINUTES.toMillis(30), JobInfo.BACKOFF_POLICY_EXPONENTIAL)
        }
        if (scheduler.schedule(builder.build()) != JobScheduler.RESULT_SUCCESS) {
            android.util.Log.w("OvOLife", "Could not register periodic job $id")
        }
    }
}

/** Persistent fallback only. Time-critical reminder boundaries still use AlarmManager. */
class PeriodicMaintenanceJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val running = mutableMapOf<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        val id = params.jobId
        running[id] = scope.launch {
            val retry = withContext(Dispatchers.IO) {
                when (id) {
                    TimetableSyncScheduler.REMINDERS ->
                        !runCatching { ReminderScheduler.reschedule(applicationContext) }.getOrDefault(false)
                    TimetableSyncScheduler.SYNC -> {
                        val result = syncResult()
                        if (result == SyncResult.Failed) {
                            withContext(Dispatchers.Main) {
                                Toast.makeText(applicationContext, R.string.timetable_refresh_failed, Toast.LENGTH_SHORT)
                                    .show()
                            }
                        }
                        result == SyncResult.Retry
                    }
                    else -> false
                }
            }
            running.remove(id)
            jobFinished(params, retry)
        }
        return true
    }

    private enum class SyncResult { Finished, Retry, Failed }

    private suspend fun syncResult(): SyncResult {
        val ok = runCatching { TimetableSyncWorker.refresh(applicationContext) }.getOrDefault(false)
        currentCoroutineContext().ensureActive()
        val prefs = getSharedPreferences("timetable_refresh_state", MODE_PRIVATE)
        val count = prefs.getInt("sync_retries", 0)
        val retry = !ok && count < 2
        if (retry || count != 0) prefs.edit().putInt("sync_retries", if (retry) count + 1 else 0).commit()
        return when {
            ok -> SyncResult.Finished
            retry -> SyncResult.Retry
            else -> SyncResult.Failed
        }
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running.remove(params.jobId)?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
