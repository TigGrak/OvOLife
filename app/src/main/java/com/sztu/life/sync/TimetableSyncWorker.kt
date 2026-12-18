package com.sztu.life.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.ovolife.app.templateApp
import com.sztu.life.session.SessionKind
import com.sztu.life.timetable.data.TimetableDiff
import com.sztu.life.timetable.remote.TimetableRefreshResult

/**
 * Periodic timetable refresh. It uses the session cookie captured by the visible login WebView
 * with OkHttp. If it expires, mark the timetable for a visible re-login; workers cannot
 * safely present login verification or use the saved password in the background.
 */
class TimetableSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val services = templateApp.services
        val preferences = services.featurePreferences.values.value
        val days = preferences.autoRefreshDays
        if (days <= 0) return Result.success()

        val current = services.timetableStore.timetable.value
        val intervalMillis = days.toLong() * DAY_MILLIS
        val now = System.currentTimeMillis()
        if (current.updatedAt > 0 && now - current.updatedAt < intervalMillis) {
            return Result.success()
        }

        if (!services.sessions.has(SessionKind.TIMETABLE)) {
            if (!current.isEmpty) services.setTimetableLoginRequired(true)
            return Result.success()
        }

        return when (val result = services.timetableImporter.refresh()) {
            is TimetableRefreshResult.Success -> {
                services.setTimetableLoginRequired(false)
                val changes = TimetableDiff.compute(current, result.timetable)
                if (preferences.notificationsEnabled && changes.hasAny) {
                    runCatching {
                        SyncChangeNotifier.notifyChanges(
                            context = applicationContext,
                            changes = changes,
                        )
                    }
                }
                Result.success()
            }
            TimetableRefreshResult.Superseded -> Result.success()
            TimetableRefreshResult.SessionExpired -> {
                if (!current.isEmpty) services.setTimetableLoginRequired(true)
                Result.success()
            }
            TimetableRefreshResult.Failure -> {
                if (runAttemptCount < 2) Result.retry() else Result.success()
            }
        }
    }

    private companion object {
        const val DAY_MILLIS = 24L * 60L * 60L * 1000L
    }
}
