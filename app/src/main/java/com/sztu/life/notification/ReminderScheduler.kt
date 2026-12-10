package com.sztu.life.notification

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.sztu.life.timetable.data.FeaturePreferencesStore
import com.sztu.life.timetable.data.TimetableStore
import com.sztu.life.timetable.domain.WeekMath
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import java.util.concurrent.TimeUnit

/**
 * Schedules one one-shot WorkManager job per remaining course today. Jobs are tagged so a
 * timetable/preference change can replace them cleanly.
 */
object ReminderScheduler {

    private const val TAG = "class-reminder"

    fun reschedule(context: Context) {
        val workManager = WorkManager.getInstance(context)
        workManager.cancelAllWorkByTag(TAG)

        val preferences = FeaturePreferencesStore(context).values.value
        if (!preferences.notificationsEnabled) return

        val timetable = TimetableStore(context).timetable.value
        if (timetable.courses.isEmpty()) return

        val baseline = preferences.semesterStart.ifBlank { timetable.firstMonday }
        val firstMonday = WeekMath.parseDate(baseline)
        val today = WeekMath.today()
        val week = WeekMath.weekNumber(firstMonday, today)
        val now = System.currentTimeMillis()
        val weekday = today.dayOfWeek.ordinal + 1

        timetable.courses
            .filter { course ->
                course.weekday == weekday &&
                    (firstMonday == null || week <= 0 || course.activeIn(week))
            }
            .forEach { course ->
                val start = WeekMath.period(course.startPeriod)?.start ?: return@forEach
                val startMillis = runCatching {
                    LocalDateTime(today, LocalTime.parse(start))
                        .toInstant(TimeZone.currentSystemDefault())
                        .toEpochMilliseconds()
                }.getOrNull() ?: return@forEach

                val delay = startMillis - preferences.reminderMinutes * 60_000L - now
                if (delay <= 0) return@forEach

                val request = OneTimeWorkRequestBuilder<ClassReminderWorker>()
                    .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                    .setInputData(
                        Data.Builder()
                            .putString(ClassReminderWorker.KEY_NAME, course.name)
                            .putString(ClassReminderWorker.KEY_ROOM, course.room)
                            .putString(ClassReminderWorker.KEY_TIME, start)
                            .build(),
                    )
                    .addTag(TAG)
                    .build()

                workManager.enqueueUniqueWork(
                    "class-reminder-${course.id}-$today",
                    ExistingWorkPolicy.REPLACE,
                    request,
                )
            }
    }
}


