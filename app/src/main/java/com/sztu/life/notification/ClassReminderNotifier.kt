package com.sztu.life.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object ClassReminderNotifier {

    const val CHANNEL_ID = "class_reminders"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(com.ovolife.app.R.string.notification_channel_classes),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "上课前的课程提醒"
            },
        )
    }

    fun notify(context: Context, name: String, room: String, startTime: String) {
        ensureChannel(context)
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("$startTime · $name")
            .setContentText(if (room.isBlank()) "即将上课" else "地点：$room")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
        runCatching {
            NotificationManagerCompat.from(context)
                .notify((name + startTime).hashCode(), builder.build())
        }
    }
}

