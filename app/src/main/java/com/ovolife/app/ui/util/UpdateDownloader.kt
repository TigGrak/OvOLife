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
                .edit()
                .putString("pending_download_url", url)
                .putLong("pending_download_time", System.currentTimeMillis())
                .apply()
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
        context.getSharedPreferences("ovolife_update", Context.MODE_PRIVATE)
            .edit().remove("pending_download_url").remove("pending_download_time").apply()
        UpdateDownloadService.start(context, url)
        Toast.makeText(context, "已开始下载，可在通知栏查看进度", Toast.LENGTH_SHORT).show()
    }
    fun file(context: Context): File =
        File(context.cacheDir, "updates/$FILE_NAME")

    fun install(context: Context) {
        val prefs = context.getSharedPreferences("ovolife_update", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("pending_install", false).apply()
        val apk = file(context)
        if (!apk.exists() || apk.length() == 0L) {
            Toast.makeText(context, "安装包不存在，请重新下载", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            prefs.edit().putBoolean("pending_install", true).apply()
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
        val prefs = context.getSharedPreferences("ovolife_update", Context.MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            prefs.edit().putBoolean("pending_install", true).apply()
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











