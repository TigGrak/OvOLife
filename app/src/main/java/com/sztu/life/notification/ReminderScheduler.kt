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
 * exact-alarm permission is unavailable on Android 12+ it falls back to an inexact alarm.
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

    fun reschedule(context: Context) {
        val app = context.applicationContext
        val preferences = FeaturePreferencesStore(app).values.value
        val timetable = TimetableStore(app).timetable.value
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
                    exact = { alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.triggerAtMillis, pending) },
                    fallback = { alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.triggerAtMillis, pending) },
                )
                codes.add(code)
            }
        }
        prefs.edit().putStringSet(KEY_CODES, codes.map { it.toString() }.toSet()).apply()
        scheduleDailyRefresh(app)
    }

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
