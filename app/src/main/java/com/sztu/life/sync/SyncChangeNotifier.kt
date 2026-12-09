package com.sztu.life.sync

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ovolife.app.R

object SyncChangeNotifier {

    private const val CHANNEL_ID = "timetable_changes"

    fun notifyChanges(context: Context, added: Set<String>, removed: Set<String>) {
        ensureChannel(context)
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return

        val text = buildString {
            if (added.isNotEmpty()) {
                append("新增：")
                append(added.take(3).joinToString("、"))
                if (added.size > 3) append(" 等 ${added.size} 门")
            }
            if (added.isNotEmpty() && removed.isNotEmpty()) append("；")
            if (removed.isNotEmpty()) {
                append("移除：")
                append(removed.take(3).joinToString("、"))
            }
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("课表已更新")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(text.hashCode(), notification)
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_changes),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "定时同步发现课程变化时提醒" },
        )
    }
}

