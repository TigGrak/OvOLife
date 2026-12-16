package com.sztu.life.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.sztu.life.timetable.data.FeaturePreferencesStore
import com.sztu.life.timetable.data.TimetableStore
import com.sztu.life.timetable.domain.WeekMath
import java.util.concurrent.TimeUnit

/**
 * Schedules exact class reminders for the next two weeks and keeps them topped up with a
 * daily WorkManager job. Reminders are recomputed on every app start, import and save; if the
 * exact-alarm permission is unavailable on Android 12+ it falls back to a 10-minute-window
 * inexact alarm instead of the platform's one-hour default. Alarms are serialized so a worker
 * refresh cannot race an app-start reschedule and drop an alarm that was just installed.
 */
object ReminderScheduler {

    private const val PREFS = "sztu_reminders"
    private const val KEY_CODES = "scheduled_codes"
    private const val DAILY_WORK = "class-reminder-daily-refresh"
    const val ACTION_CLASS_REMINDER = "com.sztu.life.action.CLASS_REMINDER"
    const val EXTRA_COURSE_ID = "course_id"
    const val EXTRA_NAME = "course_name"
    const val EXTRA_ROOM = "course_room"
    const val EXTRA_TIME = "course_start"

    @Synchronized
    fun reschedule(context: Context) {
        val app = context.applicationContext
        val preferenceStore = FeaturePreferencesStore(app)
        val preferences = try {
            preferenceStore.values.value
        } finally {
            preferenceStore.close()
        }
        val timetableStore = TimetableStore(app)
        val timetable = try {
            timetableStore.timetable.value
        } finally {
            timetableStore.close()
        }
        if (!preferences.notificationsEnabled || timetable.courses.isEmpty()) {
            cancelAll(app)
            return
        }
        val baseline = preferences.semesterStart.ifBlank { timetable.firstMonday }
        val firstMonday = WeekMath.parseDate(baseline)
        val now = System.currentTimeMillis()
        val today = WeekMath.today()
        val planned = ReminderPlanner.plan(
            courses = timetable.courses,
            firstMonday = firstMonday,
            fromDate = today,
            nowMillis = now,
            reminderMinutes = preferences.reminderMinutes,
        )
        cancelScheduledAlarms(app)
        val alarmManager = app.getSystemService(AlarmManager::class.java) ?: return
        val mode = ReminderAlarmPolicy.mode(
            Build.VERSION.SDK_INT,
            ReminderAlarmPolicy.canScheduleExact(app),
        )
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val alarmClockShowIntent = PendingIntent.getActivity(
            app,
            0,
            Intent(app, com.ovolife.app.ui.MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val codes = mutableSetOf<Int>()
        for (item in planned) {
            val code = "${item.course.id}|${item.triggerAtMillis}".hashCode()
            if (code in codes) continue
            val intent = Intent(app, ClassReminderReceiver::class.java)
                .setAction(ACTION_CLASS_REMINDER)
                .setData(Uri.parse("sztu-reminder://$code"))
                .putExtra(EXTRA_COURSE_ID, item.course.id)
                .putExtra(EXTRA_NAME, item.course.name)
                .putExtra(EXTRA_ROOM, item.course.room)
                .putExtra(EXTRA_TIME, WeekMath.period(item.course.startPeriod)?.start.orEmpty())
            val pending = PendingIntent.getBroadcast(
                app,
                code,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            runCatching {
                ReminderAlarmPolicy.schedule(
                    mode,
                    exact = {
                        // Alarm-clock delivery is more reliable on OEMs that de-batch
                        // setExactAndAllowWhileIdle (observed on ColorOS) while still honoring
                        // the exact-alarm permission.
                        alarmManager.setAlarmClock(
                            AlarmManager.AlarmClockInfo(item.triggerAtMillis, alarmClockShowIntent),
                            pending,
                        )
                    },
                    fallback = {
                        try {
                            alarmManager.setWindow(
                                AlarmManager.RTC_WAKEUP,
                                item.triggerAtMillis,
                                ReminderAlarmPolicy.INEXACT_WINDOW_MILLIS,
                                pending,
                            )
                        } catch (_: SecurityException) {
                            // Some vendor builds treat a short window as exact; keep a last-resort
                            // fallback instead of dropping the reminder entirely.
                            alarmManager.setAndAllowWhileIdle(
                                AlarmManager.RTC_WAKEUP,
                                item.triggerAtMillis,
                                pending,
                            )
                        } catch (_: IllegalArgumentException) {
                            alarmManager.setAndAllowWhileIdle(
                                AlarmManager.RTC_WAKEUP,
                                item.triggerAtMillis,
                                pending,
                            )
                        }
                    },
                )
                codes.add(code)
            }
        }
        prefs.edit().putStringSet(KEY_CODES, codes.map { it.toString() }.toSet()).apply()
        scheduleDailyRefresh(app)
    }

    @Synchronized
    fun cancelAll(context: Context) {
        val app = context.applicationContext
        cancelScheduledAlarms(app)
        runCatching {
            WorkManager.getInstance(app).cancelUniqueWork(DAILY_WORK)
        }
    }

    private fun cancelScheduledAlarms(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val codes = prefs.getStringSet(KEY_CODES, emptySet()).orEmpty()
        codes.forEach { codeText ->
            val code = codeText.toIntOrNull() ?: return@forEach
            val intent = Intent(context, ClassReminderReceiver::class.java)
                .setAction(ACTION_CLASS_REMINDER)
                .setData(Uri.parse("sztu-reminder://$code"))
            val pending = PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (pending != null) {
                alarmManager.cancel(pending)
                pending.cancel()
            }
        }
        prefs.edit().remove(KEY_CODES).apply()
    }

    private fun scheduleDailyRefresh(context: Context) {
        val request = PeriodicWorkRequestBuilder<ReminderRefreshWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(millisUntilNextMidnight(), TimeUnit.MILLISECONDS)
            .build()
        runCatching {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                DAILY_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }

    private fun millisUntilNextMidnight(): Long {
        val now = System.currentTimeMillis()
        val zone = java.util.TimeZone.getDefault()
        val calendar = java.util.Calendar.getInstance(zone).apply {
            timeInMillis = now
            add(java.util.Calendar.DAY_OF_YEAR, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 5)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return (calendar.timeInMillis - now).coerceAtLeast(60_000L)
    }
}
