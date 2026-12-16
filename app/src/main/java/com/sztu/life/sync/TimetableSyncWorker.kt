package com.sztu.life.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.sztu.life.session.SecureSessionStore
import com.sztu.life.session.SessionKind
import com.sztu.life.timetable.data.FeaturePreferencesStore
import com.sztu.life.timetable.data.TimetableDiff
import com.sztu.life.timetable.data.TimetableStore
import com.sztu.life.timetable.remote.TimetableImporter
import com.sztu.life.timetable.remote.TimetableRefreshResult

/**
 * Periodic timetable refresh. It uses the session cookie captured by the visible login WebView
 * with OkHttp; there is no hidden WebView and no saved password auto-login in the background.
 */
class TimetableSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val preferencesStore = FeaturePreferencesStore(applicationContext)
        val preferences = preferencesStore.values.value
        val days = preferences.autoRefreshDays
        if (days <= 0) return Result.success()

        val store = TimetableStore(applicationContext)
        val current = store.timetable.value
        val intervalMillis = days.toLong() * DAY_MILLIS
        val now = System.currentTimeMillis()
        if (current.updatedAt > 0 && now - current.updatedAt < intervalMillis) {
            return Result.success()
        }

        val sessions = SecureSessionStore(applicationContext)
        if (!sessions.has(SessionKind.TIMETABLE)) return Result.success()

        return when (val result = TimetableImporter(store, preferencesStore, sessions).refresh()) {
            is TimetableRefreshResult.Success -> {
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
            TimetableRefreshResult.Superseded, TimetableRefreshResult.SessionExpired -> Result.success()
            is TimetableRefreshResult.Failure -> {
                if (runAttemptCount < 2) Result.retry() else Result.success()
            }
        }
    }

    private companion object {
        const val DAY_MILLIS = 24L * 60L * 60L * 1000L
    }
}
