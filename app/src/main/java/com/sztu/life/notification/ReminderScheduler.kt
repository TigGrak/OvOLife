package com.sztu.life.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.sztu.life.timetable.domain.WeekMath
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
internal data class ReminderWake(val ticket: String, val at: Long)

object ReminderScheduler {
    private const val RECOVER = "recover"
    private const val ALERT_WAKE = "wake"
    private const val MAINTENANCE_WAKE = "maintenance_wake"
    private const val PENDING_ALERT = "pending"
    private const val PENDING_MAINTENANCE = "pending_maintenance"
    const val ACTION_CLASS_REMINDER = "com.sztu.life.action.CLASS_REMINDER"
    internal const val ACTION_DISMISS = "com.sztu.life.action.DISMISS_REMINDER"
    private val tickHandler by lazy { Handler(Looper.getMainLooper()) }
    private var pendingTick: Runnable? = null
    // Only records armed successfully by this process are eligible for reuse.
    private val armedWakeModes = mutableMapOf<String, Boolean>()

    private fun store(context: Context) = context.getSharedPreferences("sztu_reminders", Context.MODE_PRIVATE)

    /** Arm recovery before committing source data. The same lock serializes saves and delivery. */
    @Synchronized
    internal fun <T> save(context: Context, write: () -> T): T {
        val prefs = store(context)
        arm(context, RECOVER, System.currentTimeMillis() + 5_000)
        check(prefs.edit().putBoolean("dirty", true)
            .putLong("revision", prefs.getLong("revision", 0) + 1).commit())
        val value = write()
        runCatching { reschedule(context) }
        return value
    }

    @Synchronized
    internal fun receive(context: Context, intent: Intent) {
        val key = intent.data?.host ?: return
        val prefs = store(context)
        if (intent.action == ACTION_DISMISS) {
            val previous = delivery(context, key) ?: return
            if (intent.data?.pathSegments?.singleOrNull() != previous.signature) return
            saveDelivery(context, key, previous.copy(dismissed = true))
        } else {
            if (intent.action != ACTION_CLASS_REMINDER) return
            if (key == RECOVER) {
                if (!prefs.getBoolean("dirty", false)) return
                arm(context, RECOVER, System.currentTimeMillis() + 60_000)
            } else {
                val wake = sequenceOf(ALERT_WAKE, PENDING_ALERT, MAINTENANCE_WAKE, PENDING_MAINTENANCE)
                    .mapNotNull { readWake(context, it) }.firstOrNull { it.ticket == key } ?: return
                if (System.currentTimeMillis() < wake.at) return
            }
        }
        reschedule(context)
    }

    @Synchronized
    fun reschedule(context: Context, forceRearm: Boolean = false): Boolean {
        val now = System.currentTimeMillis()
        val today = WeekMath.today()
        val schedule = ReminderSchedule.read(context, today)
        val enabled = schedule.preferences.notificationsEnabled
        val prefs = store(context)
        val recovering = prefs.getBoolean("dirty", false)
        val rearm = forceRearm || recovering
        if (enabled && !recovering) {
            arm(context, RECOVER, now + 30_000)
            if (!prefs.edit().putBoolean("dirty", true).commit()) return false
        }
        val reminders = if (enabled) schedule.candidates(today).filter { it.endsAtMillis > now } else emptyList()
        val visible = ClassReminderNotifier.visible(context)
        val allowed = ClassReminderNotifier.canPost(context)
        val promotion = allowed && ClassReminderNotifier.canPromote(context)
        // Forget only alerts withdrawn by moving their trigger into the future.
        // Persist before planning so a cold receiver sees the same eligibility.
        val withdrawn = reminders.filter {
            it.triggerAtMillis > now && delivery(context, it.identity)?.withdrawnForLaterAlert(it, now) == true
        }
        if (withdrawn.isNotEmpty()) {
            val edit = prefs.edit()
            withdrawn.forEach { edit.remove("delivery:${it.identity}") }
            if (!edit.commit()) return false
        }
        val nextAlert = nextAlertWake(reminders, now) { delivery(context, it.identity) }
        val nextCountdown = if (promotion) nextCountdownWake(reminders, now) else null
        val nextMaintenance = listOfNotNull(
            nextMaintenanceWake(reminders, now),
            nextCountdown,
        ).minOrNull()
        // Register each alarm independently. A failed re-arm must not suppress a due notification.
        val alertScheduled = runCatching {
            replaceWake(context, ALERT_WAKE, PENDING_ALERT, nextAlert, alerting = true, rearm = rearm)
        }.getOrDefault(false)
        // Some OEMs proxy both AlarmManager intents together while the app is frozen.
        // JobScheduler has a separate dispatch queue. Both paths reconcile under this lock.
        runCatching { ReminderBackupJob.schedule(context, nextAlert, force = rearm) }
            .onFailure { android.util.Log.w("ScheduleReminders", "Backup job registration failed", it) }
        val maintenanceScheduled = runCatching {
            replaceWake(context, MAINTENANCE_WAKE, PENDING_MAINTENANCE, nextMaintenance, alerting = false, rearm = rearm)
        }.getOrDefault(false)
        val scheduled = alertScheduled && maintenanceScheduled
        armInProcessTick(context, nextMaintenance)
        val validTags = mutableSetOf<String>()
        var posted = true
        for (item in reminders) {
            val old = delivery(context, item.identity)
            val isVisible = item.notificationTag in visible
            val live = promotion && now >= item.triggerAtMillis &&
                now < item.startsAtMillis + LIVE_STARTED_HOLD_MILLIS
            val signature = reminderDigest(
                item.presentation,
                when {
                    !live -> "false"
                    now >= item.startsAtMillis -> "live-started"
                    else -> "live-detailed-card:${liveCountdownMinutes(item.startsAtMillis, now)}"
                },
            )
            val action = reminderAction(item, live, now, old, isVisible, signature)
            if (!allowed || action == ReminderAction.END || action == ReminderAction.CANCEL) continue
            validTags += item.notificationTag
            if (action != ReminderAction.NONE) {
                val changedStart = old != null && old.epoch != item.startsAtMillis
                if (changedStart && isVisible) ClassReminderNotifier.cancel(context, item.notificationTag)
                val silent = !changedStart && (old?.alerted == true || isVisible)
                if (ClassReminderNotifier.notify(context, item, live, silent, signature, now)) {
                    saveDelivery(context, item.identity, Delivery(
                        item.startsAtMillis, signature, live = live, triggerAtMillis = item.triggerAtMillis,
                        retainUntil = item.endsAtMillis + 30L * 24 * 60 * 60_000, alerted = true,
                    ))
                } else posted = false
            }
        }
        ClassReminderNotifier.prune(context, validTags)
        val activeIds = reminders.mapTo(hashSetOf()) { it.identity }
        val cleanup = prefs.edit()
        for ((key, raw) in prefs.all) {
            if (key.startsWith("departure:")) cleanup.remove(key)
            if (key.startsWith("delivery:") && key.substringAfter(':') !in activeIds &&
                decode<Delivery>(raw as? String)?.let { it.retainUntil < now } == true
            ) cleanup.remove(key)
        }
        if (posted && scheduled) {
            cleanup.remove("dirty")
            if (cleanup.commit()) cancel(context, RECOVER)
        }
        runCatching {
            com.sztu.life.sync.TimetableSyncScheduler.scheduleReminderCheck(context, enabled)
        }
        return posted && scheduled
    }

    /**
     * An inexact fallback alarm may fire well after its boundary. While this process is alive,
     * refresh exactly on countdown, start and expiry boundaries; the AlarmManager entry remains
     * the backup that wakes us (possibly late) after process death or a frozen main looper.
     */
    private fun armInProcessTick(context: Context, at: Long?) {
        pendingTick?.let(tickHandler::removeCallbacks)
        pendingTick = null
        if (at == null) return
        val appContext = context.applicationContext
        val tick = Runnable {
            pendingTick = null
            reminderScope.launch { runCatching { reschedule(appContext) } }
        }
        pendingTick = tick
        tickHandler.postDelayed(tick, (at - System.currentTimeMillis()).coerceAtLeast(0L))
    }

    private fun readWake(context: Context, key: String): ReminderWake? = decode(store(context).getString(key, null))

    private fun replaceWake(
        context: Context, key: String, pendingKey: String, at: Long?, alerting: Boolean,
        rearm: Boolean,
    ): Boolean {
        val prefs = store(context)
        val old = readWake(context, key)
        val interrupted = readWake(context, pendingKey)
        if (at == null && old == null && interrupted == null) return true
        val exactAllowed = ReminderAlarmPolicy.canScheduleExact(context)
        if (!rearm && interrupted == null && old != null && at == old.at && old.at > System.currentTimeMillis() &&
            armedWakeModes[old.ticket] == exactAllowed &&
            pendingAlarm(context, old.ticket, 0) != null && pendingAlarm(context, old.ticket, 1) != null
        ) return true
        val next = at?.let { ReminderWake(UUID.randomUUID().toString(), it) }
        if (next != null) {
            if (!prefs.edit().putString(pendingKey, Json.encodeToString(next)).commit()) return false
            if (!arm(context, next.ticket, next.at, alerting)) return false
        }
        if (!prefs.edit().putString(key, next?.let { Json.encodeToString(it) }).remove(pendingKey).commit()) return false
        if (next != null) armedWakeModes[next.ticket] = exactAllowed
        old?.let { cancel(context, it.ticket) }
        interrupted?.let { cancel(context, it.ticket) }
        return true
    }

    private fun alarmIntent(context: Context, ticket: String) =
        Intent(context, ClassReminderReceiver::class.java).setAction(ACTION_CLASS_REMINDER)
            .setData(Uri.parse("sztu-reminder://$ticket"))

    private fun arm(context: Context, ticket: String, at: Long, alerting: Boolean = false): Boolean = runCatching {
        val manager = context.getSystemService(AlarmManager::class.java)
        val intent = alarmIntent(context, ticket)
        if (alerting) intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        val pending = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        // Android can kill the process and remove exact alarms when access is revoked.
        // This separately keyed inexact backup survives that change.
        val backup = PendingIntent.getBroadcast(context, 1, alarmIntent(context, ticket), PendingIntent.FLAG_IMMUTABLE)
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at + 60_000, backup)
        ReminderAlarmPolicy.schedule(
            ReminderAlarmPolicy.mode(Build.VERSION.SDK_INT, ReminderAlarmPolicy.canScheduleExact(context)),
            exact = {
                if (alerting) {
                    val showReminder = PendingIntent.getActivity(
                        context, 0,
                        Intent(context, com.ovolife.app.ui.MainActivity::class.java)
                            .putExtra("page", 0)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                    manager.setAlarmClock(AlarmManager.AlarmClockInfo(at, showReminder), pending)
                } else {
                    manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
                }
            },
            fallback = { manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending) },
        )
    }.isSuccess

    private fun cancel(context: Context, ticket: String) {
        armedWakeModes.remove(ticket)
        cancel(context, ticket, 0)
        cancel(context, ticket, 1)
    }

    private fun cancel(context: Context, ticket: String, code: Int) {
        val pending = pendingAlarm(context, ticket, code) ?: return
        context.getSystemService(AlarmManager::class.java).cancel(pending)
        pending.cancel()
    }

    private fun pendingAlarm(context: Context, ticket: String, code: Int): PendingIntent? =
        PendingIntent.getBroadcast(
            context, code, alarmIntent(context, ticket), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun delivery(context: Context, id: String): Delivery? = decode(store(context).getString("delivery:$id", null))

    private fun saveDelivery(context: Context, id: String, value: Delivery) {
        check(store(context).edit().putString("delivery:$id", Json.encodeToString(value)).commit())
    }

    private inline fun <reified T> decode(raw: String?): T? =
        raw?.let { runCatching { Json.decodeFromString<T>(it) }.getOrNull() }
}
