package com.sztu.life.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object ClassReminderNotifier {

    const val CHANNEL_ID = "class_reminders"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(com.ovolife.app.R.string.notification_channel_classes),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(com.ovolife.app.R.string.notification_channel_classes_desc)
            },
        )
    }

    fun notify(context: Context, name: String, room: String, startTime: String) {
        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val launch = PendingIntent.getActivity(
            context,
            name.hashCode(),
            Intent(context, com.ovolife.app.ui.MainActivity::class.java)
                .putExtra("page", 0)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = context.getString(com.ovolife.app.R.string.notification_class_title, startTime, name)
        val text = if (room.isBlank()) {
            context.getString(com.ovolife.app.R.string.notification_class_soon)
        } else {
            context.getString(com.ovolife.app.R.string.notification_class_room, room)
        }
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(launch)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
        runCatching {
            NotificationManagerCompat.from(context)
                .notify((name + startTime).hashCode(), builder.build())
        }
    }
}
