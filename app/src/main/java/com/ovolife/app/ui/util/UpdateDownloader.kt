package com.ovolife.app.ui.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.app.Activity
import java.lang.ref.WeakReference
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import com.ovolife.app.R
import java.io.File

object UpdateDownloader {

    private const val FILE_NAME = "OvOLife-update.apk"
    private var foreground = WeakReference<Activity>(null)

    fun onResumed(activity: Activity) {
        foreground = WeakReference(activity)
    }

    fun onPaused(activity: Activity) {
        if (foreground.get() === activity) foreground.clear()
    }

    // Called on main, serialized with onPause. Never start an activity from the service.
    internal fun installIfVisible(): Boolean {
        val activity = foreground.get() ?: return false
        return !activity.isFinishing && !activity.isDestroyed && install(activity)
    }

    fun sourcesIntent(context: Context) = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName),
    )

    fun start(context: Context, url: String, sha256: String? = null, versionCode: Int = 0) {
        if (!UpdateDownloadValidation.validDigest(sha256)) {
            Toast.makeText(context, R.string.update_package_verification_failed, Toast.LENGTH_LONG).show()
            return
        }
        if (url.isBlank()) {
            Toast.makeText(context, context.getString(R.string.update_no_download_url), Toast.LENGTH_SHORT).show()
            return
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            // Also covers a permission revoked while we were in unknown-source settings.
            Toast.makeText(context, R.string.update_notification_permission_required, Toast.LENGTH_LONG).show()
            return
        }
        if (!context.packageManager.canRequestPackageInstalls()) return
        UpdateDownloadService.start(context, url, sha256, versionCode)
        Toast.makeText(context, context.getString(R.string.update_download_started), Toast.LENGTH_SHORT).show()
    }

    fun file(context: Context): File = File(context.cacheDir, "updates/$FILE_NAME")

    fun install(activity: Activity): Boolean {
        if (!activity.packageManager.canRequestPackageInstalls()) return false
        val apk = file(activity)
        if (!apk.isFile || apk.length() == 0L) {
            Toast.makeText(activity, R.string.update_package_missing, Toast.LENGTH_SHORT).show()
            return false
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(activity, activity.packageName + ".fileprovider", apk)
            activity.startActivity(Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }.onFailure {
            Toast.makeText(activity, R.string.update_installer_unavailable, Toast.LENGTH_LONG).show()
        }.isSuccess
    }
}
