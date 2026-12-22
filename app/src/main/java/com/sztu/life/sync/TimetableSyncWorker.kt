package com.sztu.life.sync

import android.content.Context
import android.util.Log
import com.ovolife.app.templateApp
import com.sztu.life.session.SessionKind
import com.sztu.life.timetable.data.TimetableDiff
import com.sztu.life.timetable.remote.TimetableRefreshResult

/**
 * Periodic timetable refresh. It uses the session cookie captured by the visible login WebView
 * with OkHttp. If it expires, mark the timetable for a visible re-login; workers cannot
 * safely present login verification or use the saved password in the background.
 */
internal object TimetableSyncWorker {
    /** False requests a bounded network retry. */
    suspend fun refresh(applicationContext: Context): Boolean {
        val services = templateApp.services
        if (!services.consent.state.value.accepted) return true
        val preferences = services.featurePreferences.values.value
        val days = preferences.autoRefreshDays
        if (days <= 0) return true

        val current = services.timetableStore.timetable.value
        val intervalMillis = days.toLong() * DAY_MILLIS
        val now = System.currentTimeMillis()
        if (current.updatedAt > 0 && now - current.updatedAt < intervalMillis) {
            Log.i(TAG, "Periodic refresh skipped: timetable still fresh")
            return true
        }

        if (!services.sessions.has(SessionKind.TIMETABLE)) {
            if (!current.isEmpty) services.setTimetableLoginRequired(true)
            return true
        }

        Log.i(TAG, "Periodic refresh fetching timetable")
        return when (val result = services.timetableImporter.refresh()) {
            is TimetableRefreshResult.Success -> {
                Log.i(TAG, "Periodic refresh saved timetable")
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
                true
            }
            TimetableRefreshResult.Superseded -> true
            TimetableRefreshResult.SessionExpired -> {
                if (!current.isEmpty) services.setTimetableLoginRequired(true)
                true
            }
            TimetableRefreshResult.Failure -> false
        }
    }

    private const val DAY_MILLIS = 24L * 60L * 60L * 1000L
    private const val TAG = "TimetableSync"
}
