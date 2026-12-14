package com.sztu.life.sync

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
import com.ovolife.app.R
import com.sztu.life.timetable.data.TimetableChanges

object SyncChangeNotifier {

    private const val CHANNEL_ID = "timetable_changes"

    fun notifyChanges(context: Context, changes: TimetableChanges) {
        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        if (!changes.hasAny) return

        val lines = buildList {
            changes.added.takeIf { it.isNotEmpty() }?.let {
                add(context.getString(R.string.notification_changes_added, it.display()))
            }
            changes.removed.takeIf { it.isNotEmpty() }?.let {
                add(context.getString(R.string.notification_changes_removed, it.display()))
            }
            changes.roomChanged.takeIf { it.isNotEmpty() }?.let {
                add(context.getString(R.string.notification_changes_room, it.display()))
            }
            changes.timeChanged.takeIf { it.isNotEmpty() }?.let {
                add(context.getString(R.string.notification_changes_time, it.display()))
            }
            changes.weekChanged.takeIf { it.isNotEmpty() }?.let {
                add(context.getString(R.string.notification_changes_week, it.display()))
            }
            changes.teacherChanged.takeIf { it.isNotEmpty() }?.let {
                add(context.getString(R.string.notification_changes_teacher, it.display()))
            }
            changes.examAdded.takeIf { it.isNotEmpty() }?.let {
                add(context.getString(R.string.notification_changes_exam_added, it.display()))
            }
            changes.examRemoved.takeIf { it.isNotEmpty() }?.let {
                add(context.getString(R.string.notification_changes_exam_removed, it.display()))
            }
        }
        val text = lines.joinToString("\n")
        val launch = PendingIntent.getActivity(
            context,
            text.hashCode(),
            Intent(context, com.ovolife.app.ui.MainActivity::class.java)
                .putExtra("page", 0)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(context.getString(R.string.notification_changes_title))
            .setContentText(lines.firstOrNull().orEmpty())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(launch)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(text.hashCode(), notification)
        }
    }

    private fun List<String>.display(): String =
        if (size <= 3) joinToString("、")
        else joinToString("、", postfix = " 等 ${size} 项")

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_changes),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = context.getString(R.string.notification_channel_changes_desc) },
        )
    }
}
