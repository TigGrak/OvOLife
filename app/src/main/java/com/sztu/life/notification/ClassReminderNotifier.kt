package com.sztu.life.notification

import android.Manifest
import android.net.Uri
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ovolife.app.R

object ClassReminderNotifier {

    const val CHANNEL_ID = "class_reminders"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val name = context.getString(R.string.notification_channel_classes)
        val description = context.getString(R.string.notification_channel_classes_desc)
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing?.name?.toString() == name && existing.description == description) return
        // Reuse the channel ID and its settings so the user's sound/importance
        // preferences survive the change from class-only reminders.
        val channel = existing ?: NotificationChannel(CHANNEL_ID, name, NotificationManager.IMPORTANCE_DEFAULT)
        channel.name = name
        channel.description = description
        manager.createNotificationChannel(channel)
    }

    internal fun canPost(context: Context): Boolean {
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = manager.getNotificationChannel(CHANNEL_ID) ?: return false
        val blocked = channel.group?.let { manager.getNotificationChannelGroup(it)?.isBlocked } == true
        return !blocked && (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    internal fun canPromote(context: Context): Boolean =
        Build.VERSION.SDK_INT >= 36 && context.getSystemService(NotificationManager::class.java).let {
            it.canPostPromotedNotifications() &&
                (it.getNotificationChannel(CHANNEL_ID)?.importance ?: 0) > NotificationManager.IMPORTANCE_MIN
        }

    internal fun visible(context: Context): Set<String> =
        context.getSystemService(NotificationManager::class.java).activeNotifications
            .filter { it.notification.channelId == CHANNEL_ID }.mapNotNull { it.tag }.toSet()

    internal fun notify(
        context: Context, reminder: PlannedReminder, live: Boolean,
        silent: Boolean, signature: String, now: Long,
    ): Boolean {
        val item = reminder.item
        val dismiss = PendingIntent.getBroadcast(
            context, 0, Intent(context, ClassReminderReceiver::class.java)
                .setAction(ReminderScheduler.ACTION_DISMISS)
                .setData(Uri.parse("sztu-reminder://${reminder.identity}/$signature")),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val launch = PendingIntent.getActivity(
            context,
            0,
            Intent(context, com.ovolife.app.ui.MainActivity::class.java)
                .putExtra("page", 0)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fun displayTime(time: String) = if (reminder.timeEstimated) {
            context.getString(R.string.exam_estimated_time, time)
        } else time
        val title = if (live) item.name else
            context.getString(R.string.notification_class_title, displayTime(reminder.label), item.name)
        val icon = if (live) R.drawable.egg_24 else android.R.drawable.ic_dialog_info
        val text = when {
            item.room.isNotBlank() -> context.getString(R.string.notification_class_room, item.room)
            item.eventId != null -> context.getString(R.string.notification_event_soon)
            else -> context.getString(R.string.notification_class_soon)
        }
        val note = displayReminderNote(item.note)
        val liveStarted = live && now >= reminder.startsAtMillis
        val countdownMinutes = if (live && !liveStarted) liveCountdownMinutes(reminder.startsAtMillis, now) else 0
        val liveEndsAt = reminder.startsAtMillis + LIVE_STARTED_HOLD_MILLIS
        val public = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(icon)
            .setContentTitle(context.getString(R.string.notification_schedule_private))
            .build()
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(text.takeUnless { live })
            .setContentIntent(launch)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(!live)
            .setOnlyAlertOnce(true)
            .setSilent(silent)
            .setDeleteIntent(dismiss)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setTimeoutAfter(((if (live) liveEndsAt else reminder.endsAtMillis) - now).coerceAtLeast(1))
            .apply {
                if (live) {
                    setWhen(reminder.startsAtMillis)
                    setShowWhen(true)
                    addAction(0, context.getString(R.string.reminder_live_close), dismiss)
                    if (Build.VERSION.SDK_INT >= 36) {
                        setOngoing(true)
                        setRequestPromotedOngoing(true)
                        // ColorOS renders only this text in its capsule; refresh it from our own
                        // minute ticks (see ReminderScheduler), keeping the `when` time for AOSP.
                        setShortCriticalText(
                            if (liveStarted) context.getString(R.string.reminder_live_started)
                            else context.getString(R.string.reminder_live_countdown, countdownMinutes),
                        )
                    }
                }
            }
            .apply {
                if (live) {
                    val dark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                        Configuration.UI_MODE_NIGHT_YES
                    val timeColor = if (dark) Color.rgb(176, 176, 176) else Color.rgb(89, 89, 89)
                    val details = SpannableStringBuilder(displayTime(item.time.label()))
                    val room = item.room.trim()
                    if (room.isNotEmpty()) details.append("\n").append(room)
                    if (note.isNotEmpty()) details.append("\n").append(note)
                    details.setSpan(ForegroundColorSpan(timeColor), 0, details.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    setStyle(NotificationCompat.BigTextStyle().setBigContentTitle(item.name).bigText(details))
                } else if (note.isNotEmpty()) {
                    setStyle(NotificationCompat.BigTextStyle()
                        .bigText(text + "\n" + context.getString(R.string.notification_schedule_note, note)))
                }
            }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return runCatching {
            NotificationManagerCompat.from(context).notify(reminder.notificationTag, 0, builder.build())
        }.isSuccess
    }

    internal fun cancel(context: Context, tag: String) {
        context.getSystemService(NotificationManager::class.java).cancel(tag, 0)
    }

    internal fun prune(context: Context, validTags: Set<String>) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching {
            manager.activeNotifications.filter {
                val tag = it.tag.orEmpty()
                it.notification.channelId == CHANNEL_ID && tag !in validTags &&
                    tag.startsWith("schedule:")
            }
                .forEach { manager.cancel(it.tag, it.id) }
        }
    }
}

/** Bound the expanded notification, not the stored note; never split a surrogate pair. */
internal fun displayReminderNote(value: String): String {
    val note = value.trim()
    val max = 360
    return if (note.codePointCount(0, note.length) <= max) note
        else note.substring(0, note.offsetByCodePoints(0, max - 1)).trimEnd() + "…"
}
