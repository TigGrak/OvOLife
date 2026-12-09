package com.ovolife.app.ui.util

import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import java.io.File

object UpdateDownloader {

    private const val FILE_NAME = "OvOLife-update.apk"
    private const val CHANNEL_ID = "ovolife_update"
    private const val NOTIFICATION_ID = 4102

    fun start(context: Context, url: String) {
        if (url.isBlank()) {
            Toast.makeText(context, "未找到下载地址", Toast.LENGTH_SHORT).show()
            return
        }
        val target = file(context)
        target.parentFile?.mkdirs()
        if (target.exists()) target.delete()

        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("OvOLife 更新")
            .setDescription("正在下载新版本…")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, null, "updates/$FILE_NAME")
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)

        val manager = context.getSystemService(DownloadManager::class.java)
        runCatching { manager.enqueue(request) }
            .onSuccess {
                Toast.makeText(context, "已开始下载，可在通知栏查看进度", Toast.LENGTH_SHORT).show()
            }
            .onFailure {
                Toast.makeText(context, "下载启动失败：${it.message}", Toast.LENGTH_LONG).show()
            }
    }

    fun file(context: Context): File =
        File(context.getExternalFilesDir(null), "updates/$FILE_NAME")

    fun install(context: Context) {
        val apk = file(context)
        if (!apk.exists() || apk.length() == 0L) {
            Toast.makeText(context, "安装包不存在，请重新下载", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            Toast.makeText(context, "请允许安装未知来源应用后重试", Toast.LENGTH_LONG).show()
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk,
        )
        val intent = installerIntent(uri)
        runCatching { context.startActivity(intent) }
            .onFailure { postInstallNotification(context, intent) }
    }

    private fun installerIntent(uri: Uri): Intent =
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)

    private fun postInstallNotification(context: Context, intent: Intent) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "应用更新", NotificationManager.IMPORTANCE_HIGH),
            )
        }
        val pending = PendingIntent.getActivity(
            context,
            42,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("OvOLife 下载完成")
            .setContentText("点击安装新版本")
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }
}

class UpdateDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == DownloadManager.ACTION_DOWNLOAD_COMPLETE) {
            UpdateDownloader.install(context)
        }
    }
}
