package com.sztu.life.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.sztu.life.account.AccountKind
import com.sztu.life.account.SecureAccountStore
import com.sztu.life.notification.ReminderScheduler
import com.sztu.life.timetable.data.FeaturePreferencesStore
import com.sztu.life.timetable.data.TimetableStore
import com.sztu.life.timetable.importer.SztuTimetableTablesParser
import com.sztu.life.widget.TodayTimetableWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Periodic timetable refresh. Uses the stored (Keystore encrypted) 教务 credentials, logs in
 * inside a headless WebView on the main thread, parses `xskb_list.do`, then updates the widget,
 * reminders and posts a change notification when courses changed.
 */
class TimetableSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val preferences = FeaturePreferencesStore(applicationContext).values.value
        val days = preferences.autoRefreshDays
        if (days <= 0) return Result.success()

        val store = TimetableStore(applicationContext)
        val current = store.timetable.value
        val intervalMillis = days.toLong() * DAY_MILLIS
        val now = System.currentTimeMillis()
        if (current.updatedAt > 0 && now - current.updatedAt < intervalMillis) {
            return Result.success()
        }

        val credential = SecureAccountStore(applicationContext).load(AccountKind.TIMETABLE)
            ?: return Result.success()

        val fetched = withContext(Dispatchers.Main) {
            HeadlessTimetableFetcher(applicationContext).fetch(credential.username, credential.password)
        }.getOrElse { error ->
            return if (runAttemptCount < 2) Result.retry() else Result.success()
        }

        val parsed = SztuTimetableTablesParser.parse(fetched.rows, fetched.term)
            ?: return if (runAttemptCount < 2) Result.retry() else Result.success()

        val oldNames = current.courses.map { it.name }.toSet()
        val newNames = parsed.courses.map { it.name }.toSet()

        runCatching {
            com.sztu.life.timetable.sync.SemesterApi.syncBaseline(com.ovolife.app.templateApp.services)
        }
        store.save(parsed)
        ReminderScheduler.reschedule(applicationContext)
        runCatching { TodayTimetableWidgetProvider.refreshAll(applicationContext) }

        if (preferences.notificationsEnabled && oldNames != newNames) {
            runCatching {
                SyncChangeNotifier.notifyChanges(
                    context = applicationContext,
                    added = newNames - oldNames,
                    removed = oldNames - newNames,
                )
            }
        }
        return Result.success()
    }

    private companion object {
        const val DAY_MILLIS = 24L * 60L * 60L * 1000L
    }
}




