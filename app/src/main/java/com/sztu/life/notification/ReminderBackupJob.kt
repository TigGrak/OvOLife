package com.sztu.life.notification

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One backup for the next user-facing reminder, independent of AlarmManager. */
class ReminderBackupJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val running = mutableMapOf<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        running[params.jobId] = scope.launch {
            val success = withContext(Dispatchers.IO) {
                runCatching { ReminderScheduler.reschedule(applicationContext) }.getOrDefault(false)
            }
            running.remove(params.jobId)
            jobFinished(params, !success)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running.remove(params.jobId)?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val FIRST_ID = 0x4F564F01
        private const val SECOND_ID = FIRST_ID + 1
        private var registered: Pair<Int, Long>? = null

        internal fun schedule(context: Context, at: Long?, force: Boolean = false) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            val service = ComponentName(context, ReminderBackupJob::class.java)
            val existing = listOfNotNull(scheduler.getPendingJob(FIRST_ID), scheduler.getPendingJob(SECOND_ID))
                .filter { it.service == service }
            val now = System.currentTimeMillis()
            if (!force && at != null && at > now && existing.size == 1 &&
                registered == (existing.single().id to at)
            ) return
            val keep = if (at == null) null else {
                // Alternate IDs so scheduling the successor does not replace the running job.
                val previous = existing.firstOrNull()
                val id = if (previous?.id == FIRST_ID) SECOND_ID else FIRST_ID
                val delay = (at - now).coerceAtLeast(0L)
                val job = JobInfo.Builder(id, service)
                    .setMinimumLatency(delay)
                    .setOverrideDeadline(delay + 1_000L)
                    .build()
                check(scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS)
                registered = id to at
                id
            }
            if (keep == null) registered = null
            existing.filter { it.id != keep }.forEach { scheduler.cancel(it.id) }
        }
    }
}
