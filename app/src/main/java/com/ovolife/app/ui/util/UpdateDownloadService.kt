package com.ovolife.app.ui.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.ovolife.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.io.File
import java.security.MessageDigest
import android.os.SystemClock

class UpdateDownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var downloading = false
    private var job: Job? = null

    override fun onCreate() {
        super.onCreate()
        ensureUpdateChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val url = intent?.getStringExtra(EXTRA_URL)
        if (url.isNullOrBlank() || !UpdateDownloadValidation.validDigest(intent.getStringExtra(EXTRA_SHA256))) {
            if (!downloading) stopSelf()
            return START_NOT_STICKY
        }
        // A second start while a download is running is ignored; the foreground service keeps
        // running instead of being stopped mid-download.
        if (downloading) return START_NOT_STICKY
        downloading = true
        val expectedSha = intent.getStringExtra(EXTRA_SHA256)
        val expectedVersionCode = intent.getIntExtra(EXTRA_VERSION_CODE, 0)
        val manager = getSystemService(NotificationManager::class.java)
        manager?.cancel(DONE_ID)
        manager?.cancel(FAILED_ID)
        startForeground(NOTIFICATION_ID, buildNotification(null, getString(R.string.update_download_preparing)))
        job = scope.launch { download(url, expectedSha, expectedVersionCode) }
        return START_NOT_STICKY
    }

    private suspend fun download(url: String, expectedSha: String?, expectedVersionCode: Int) {
        val target = UpdateDownloader.file(this)
        val temp = File(target.parentFile, target.name + ".part")
        try {
            target.parentFile?.mkdirs()
            val conn = openHttpConnection(url)
            try {
                conn.connect()
                if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
                val total = conn.contentLengthLong
                val digest = MessageDigest.getInstance("SHA-256")
                var written = 0L
                var lastNotify = -300L
                conn.inputStream.use { input ->
                    temp.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            kotlin.coroutines.coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            written += read
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastNotify >= 300) {
                                lastNotify = now
                                notifyProgress(written, total)
                            }
                        }
                    }
                }
                UpdateDownloadValidation.validateLength(total, written)?.let {
                    throw DownloadFailure(R.string.update_download_incomplete)
                }
                kotlin.coroutines.coroutineContext.ensureActive()
                notifyProgress(written, total)
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                UpdateDownloadValidation.validateSha256(expectedSha, actual)?.let {
                    throw DownloadFailure(R.string.update_package_verification_failed)
                }
                ApkVerifier.verify(this, temp, requireNewer = true, expectedVersionCode = expectedVersionCode)
                    ?.let { throw DownloadFailure(it) }
                if (target.exists()) target.delete()
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
                withContext(Dispatchers.Main.immediate) {
                    if (!UpdateDownloader.installIfVisible()) showDone()
                }
            } finally {
                runCatching { conn.disconnect() }
            }
        } catch (cancelled: CancellationException) {
            temp.delete()
            throw cancelled
        } catch (error: Exception) {
            temp.delete()
            val message = (error as? DownloadFailure)?.messageRes ?: R.string.update_download_failed
            android.util.Log.w("UpdateDownload", "Download failed: ${error.javaClass.simpleName}")
            showFailed(getString(message))
        } finally {
            withContext(NonCancellable + Dispatchers.Main.immediate) {
                // Service starts run on the main thread too: an accepted retry cannot
                // race this cleanup and lose its own foreground notification.
                runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                downloading = false
                stopSelf()
            }
        }
    }

    private fun buildNotification(percent: Int?, text: String) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(com.ovolife.app.R.drawable.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.update_notification_title))
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOngoing(true)
            .setProgress(100, percent ?: 0, percent == null)
            .build()

    private fun notifyProgress(written: Long, total: Long) {
        val percent = if (total > 0) (written.toDouble() * 100.0 / total).toInt().coerceIn(0, 100) else null
        val text = if (total > 0) {
            "${formatMb(written)} / ${formatMb(total)}"
        } else {
            formatMb(written)
        }
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(percent, text))
    }

    private fun installPendingIntent(): PendingIntent =
        PendingIntent.getActivity(
            this,
            REQUEST_INSTALL,
            Intent(this, UpdateInstallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun showDone() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(
            DONE_ID,
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(com.ovolife.app.R.drawable.ic_launcher_monochrome)
                .setContentTitle(getString(R.string.update_notification_download_complete))
                .setContentText(getString(R.string.update_notification_install_prompt))
                .setContentIntent(installPendingIntent())
                .setAutoCancel(true)
                .build(),
        )
    }

    private class DownloadFailure(@androidx.annotation.StringRes val messageRes: Int) : Exception()

    private fun showFailed(message: String) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(
            FAILED_ID,
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(com.ovolife.app.R.drawable.ic_launcher_monochrome)
                .setContentTitle(getString(R.string.update_notification_download_failed))
                .setContentText(message)
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun formatMb(bytes: Long): String =
        String.format("%.1f MB", bytes / 1024.0 / 1024.0)

    override fun onDestroy() {
        downloading = false
        job?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "ovolife_update"
        private const val NOTIFICATION_ID = 4100
        private const val DONE_ID = 4102
        private const val FAILED_ID = 4103
        private const val REQUEST_INSTALL = 4200
        private const val EXTRA_URL = "url"
        private const val EXTRA_SHA256 = "sha256"
        private const val EXTRA_VERSION_CODE = "version_code"

        fun start(context: Context, url: String, sha256: String? = null, versionCode: Int = 0) {
            val intent = Intent(context, UpdateDownloadService::class.java)
                .putExtra(EXTRA_URL, url)
                .putExtra(EXTRA_SHA256, sha256)
                .putExtra(EXTRA_VERSION_CODE, versionCode)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}

private fun Context.ensureUpdateChannel() {
    val manager = getSystemService(NotificationManager::class.java) ?: return
    if (manager.getNotificationChannel("ovolife_update") != null) return
    manager.createNotificationChannel(
        NotificationChannel(
            "ovolife_update",
            getString(R.string.update_notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply { description = getString(R.string.update_notification_channel_description) },
    )
}
