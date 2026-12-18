package com.ovolife.app.ui.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import com.ovolife.app.R
import java.io.File

object UpdateDownloader {

    private const val FILE_NAME = "OvOLife-update.apk"
    const val PREFS = "ovolife_update"
    const val PENDING_DOWNLOAD_URL = "pending_download_url"
    const val PENDING_DOWNLOAD_SHA256 = "pending_download_sha256"
    const val PENDING_DOWNLOAD_TIME = "pending_download_time"
    const val PENDING_INSTALL = "pending_install"

    fun start(context: Context, url: String, sha256: String? = null) {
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(PENDING_DOWNLOAD_URL, url)
                .putString(PENDING_DOWNLOAD_SHA256, sha256)
                .putLong(PENDING_DOWNLOAD_TIME, System.currentTimeMillis())
                .apply()
            Toast.makeText(context, context.getString(R.string.update_allow_unknown_sources_continue), Toast.LENGTH_LONG).show()
            openUnknownSourcesSettings(context)
            return
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(PENDING_DOWNLOAD_URL)
            .remove(PENDING_DOWNLOAD_SHA256)
            .remove(PENDING_DOWNLOAD_TIME)
            .apply()
        UpdateDownloadService.start(context, url, sha256)
        Toast.makeText(context, context.getString(R.string.update_download_started), Toast.LENGTH_SHORT).show()
    }

    fun file(context: Context): File = File(context.cacheDir, "updates/$FILE_NAME")

    fun install(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(PENDING_INSTALL, false).apply()
        val apk = file(context)
        if (!apk.exists() || apk.length() == 0L) {
            Toast.makeText(context, context.getString(R.string.update_package_missing), Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            prefs.edit().putBoolean(PENDING_INSTALL, true).apply()
            Toast.makeText(context, context.getString(R.string.update_allow_unknown_sources_retry), Toast.LENGTH_LONG).show()
            openUnknownSourcesSettings(context)
            return
        }
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        }.getOrNull() ?: return
        installUri(context, uri)
    }

    fun installUri(context: Context, uri: Uri) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            prefs.edit().putBoolean(PENDING_INSTALL, true).apply()
            Toast.makeText(context, context.getString(R.string.update_allow_unknown_sources_retry), Toast.LENGTH_LONG).show()
            openUnknownSourcesSettings(context)
            return
        }
        runCatching { context.startActivity(installerIntent(uri)) }
            .onFailure { Toast.makeText(context, context.getString(R.string.update_installer_unavailable), Toast.LENGTH_LONG).show() }
    }

    private fun installerIntent(uri: Uri): Intent =
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)

    private fun openUnknownSourcesSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
