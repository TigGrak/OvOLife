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
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object UpdateDownloader {

    private const val FILE_NAME = "OvOLife-update.apk"
    private const val CHANNEL_ID = "ovolife_update"
    private const val PROGRESS_ID = 4101
    private const val DONE_ID = 4102
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun start(context: Context, url: String) {
        if (url.isBlank()) {
            Toast.makeText(context, "未找到下载地址", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            context.getSharedPreferences("ovolife_update", Context.MODE_PRIVATE)
                .edit().putString("pending_download_url", url).apply()
            Toast.makeText(context, "请允许安装未知应用，返回后自动继续下载", Toast.LENGTH_LONG).show()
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
        val target = file(context)
        target.parentFile?.mkdirs()
        if (target.exists()) target.delete()

        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("OvOLife 更新")
            .setDescription("正在下载新版本…")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, FILE_NAME)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)

        val manager = context.getSystemService(DownloadManager::class.java)
        val id = runCatching { manager.enqueue(request) }.getOrNull()
        if (id == null) {
            Toast.makeText(context, "下载启动失败", Toast.LENGTH_LONG).show()
            return
        }
        context.getSharedPreferences("ovolife_update", Context.MODE_PRIVATE).edit().putLong("download_id", id).apply()
        Toast.makeText(context, "已开始下载，可在通知栏查看进度", Toast.LENGTH_SHORT).show()
    }

    private suspend fun poll(context: Context, manager: DownloadManager, id: Long) {
        ensureChannel(context)
        while (true) {
            val (status, done, total) = query(manager, id)
            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    notifyDone(context)
                    install(context)
                    return
                }
                DownloadManager.STATUS_FAILED -> {
                    notifyFailed(context)
                    return
                }
                else -> {
                    val percent = if (total > 0) ((done * 100) / total).toInt() else 0
                    notifyProgress(context, percent)
                }
            }
            delay(600)
        }
    }

    private fun query(manager: DownloadManager, id: Long): Triple<Int, Long, Long> {
        manager.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
            if (cursor != null && cursor.moveToFirst()) {
                val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val done = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                return Triple(status, done, total)
            }
        }
        return Triple(DownloadManager.STATUS_PENDING, 0L, 0L)
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "应用更新", NotificationManager.IMPORTANCE_LOW),
            )
        }
    }

    private fun notifyProgress(context: Context, percent: Int) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("OvOLife 正在下载")
            .setContentText("$percent%")
            .setProgress(100, percent, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        manager.notify(PROGRESS_ID, notification)
    }

    private fun notifyDone(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.cancel(PROGRESS_ID)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("OvOLife 下载完成")
            .setContentText("点击安装新版本")
            .setAutoCancel(true)
            .setContentIntent(installPendingIntent(context))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        manager.notify(DONE_ID, notification)
    }

    private fun notifyFailed(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.cancel(PROGRESS_ID)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("OvOLife 下载失败")
            .setContentText("请检查网络后重试")
            .setAutoCancel(true)
            .build()
        manager.notify(DONE_ID, notification)
    }

    private fun installPendingIntent(context: Context): PendingIntent {
        val apk = file(context)
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        }.getOrNull() ?: Uri.EMPTY
        val intent = installerIntent(uri)
        return PendingIntent.getActivity(
            context,
            42,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun file(context: Context): File =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FILE_NAME)

    fun install(context: Context) {
        context.getSharedPreferences("ovolife_update", Context.MODE_PRIVATE).edit().putBoolean("pending_install", true).apply()
        val manager = context.getSystemService(DownloadManager::class.java)
        val id = context.getSharedPreferences("ovolife_update", Context.MODE_PRIVATE).getLong("download_id", -1L)
        val downloadUri = if (id > 0) runCatching { manager.getUriForDownloadedFile(id) }.getOrNull() else null
        if (downloadUri != null) {
            installUri(context, downloadUri)
            return
        }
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
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        }.getOrNull() ?: return
        installUri(context, uri)
    }

    fun installUri(context: Context, uri: Uri) {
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
        runCatching { context.startActivity(installerIntent(uri)) }
            .onFailure { Toast.makeText(context, "无法调起安装器", Toast.LENGTH_LONG).show() }
    }

    private fun installerIntent(uri: Uri): Intent =
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

class UpdateDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == DownloadManager.ACTION_DOWNLOAD_COMPLETE) {
            UpdateDownloader.install(context)
        }
    }
}








