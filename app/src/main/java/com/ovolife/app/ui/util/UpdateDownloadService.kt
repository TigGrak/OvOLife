package com.ovolife.app.ui.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class UpdateDownloadService : Service() {

    @Volatile
    private var downloading = false

    override fun onCreate() {
        super.onCreate()
        ensureUpdateChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val url = intent?.getStringExtra(EXTRA_URL)
        if (url.isNullOrBlank() || downloading) {
            stopSelf()
            return START_NOT_STICKY
        }
        downloading = true
        startForeground(NOTIFICATION_ID, buildNotification(0, "准备下载…"))
        thread(name = "ovolife-update") { download(url) }
        return START_NOT_STICKY
    }

    private fun download(url: String) {
        val target = UpdateDownloader.file(this)
        target.parentFile?.mkdirs()
        try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = true
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.setRequestProperty("User-Agent", "OvOLife")
            conn.connect()
            if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var written = 0L
                    var lastNotify = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        written += read
                        val now = System.currentTimeMillis()
                        if (now - lastNotify > 300) {
                            lastNotify = now
                            val percent = if (total > 0) ((written * 100) / total).toInt() else 0
                            notifyProgress(percent, written, total)
                        }
                    }
                }
            }
            if (target.length() == 0L) error("下载内容为空")
            showDone()
            stopForeground(STOP_FOREGROUND_DETACH)
            UpdateDownloader.install(this)
            stopSelf()
        } catch (e: Exception) {
            showFailed()
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf()
        } finally {
            downloading = false
        }
    }

    private fun buildNotification(percent: Int, text: String) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(com.ovolife.app.R.drawable.ic_launcher_monochrome)
            .setContentTitle("OvOLife 更新")
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .apply {
                if (percent in 1..99) setProgress(100, percent, false)
                else if (percent == 0) setProgress(0, 0, true)
            }
            .build()

    private fun notifyProgress(percent: Int, written: Long, total: Long) {
        val text = if (total > 0) {
            "${formatMb(written)} / ${formatMb(total)}"
        } else {
            formatMb(written)
        }
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(percent, text))
    }

    private fun showDone() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(com.ovolife.app.R.drawable.ic_launcher_monochrome)
                .setContentTitle("OvOLife 下载完成")
                .setContentText("正在打开安装器…")
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun showFailed() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(com.ovolife.app.R.drawable.ic_launcher_monochrome)
                .setContentTitle("OvOLife 下载失败")
                .setContentText("请检查网络后重试")
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun formatMb(bytes: Long): String =
        String.format("%.1f MB", bytes / 1024.0 / 1024.0)

    override fun onDestroy() {
        downloading = false
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "ovolife_update"
        private const val NOTIFICATION_ID = 4100
        private const val EXTRA_URL = "url"

        fun start(context: Context, url: String) {
            val intent = Intent(context, UpdateDownloadService::class.java).putExtra(EXTRA_URL, url)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}

private fun Context.ensureUpdateChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel("ovolife_update", "应用更新", NotificationManager.IMPORTANCE_LOW),
        )
    }
}

