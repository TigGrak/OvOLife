package com.ovolife.app.ui.util

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.annotation.StringRes
import com.ovolife.app.R
import java.io.File
import java.security.MessageDigest

/** Verifies a downloaded update before handing it to the system installer. */
object ApkVerifier {

    /** Returns null when the APK is acceptable, otherwise a localized error identifier. */
    @StringRes
    fun verify(context: Context, apkFile: File, requireNewer: Boolean = true, expectedVersionCode: Int = 0): Int? {
        if (!apkFile.exists() || apkFile.length() == 0L) return R.string.update_package_missing
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val archive = context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: return R.string.update_package_unreadable
        if (archive.packageName != context.packageName) return R.string.update_package_wrong_app
        if (expectedVersionCode > 0 && archive.longVersionCode != expectedVersionCode.toLong()) {
            return R.string.update_package_verification_failed
        }
        val current = runCatching {
            context.packageManager.getPackageInfo(context.packageName, flags)
        }.getOrNull() ?: return R.string.update_package_verification_failed
        if (requireNewer && archive.longVersionCode <= current.longVersionCode) {
            return R.string.update_package_not_newer
        }
        val archiveCerts = certificateDigests(archive)
        val currentCerts = certificateDigests(current)
        if (archiveCerts.isEmpty() || currentCerts.isEmpty()) return R.string.update_package_signature_missing
        if (archiveCerts != currentCerts) return R.string.update_package_signature_mismatch
        return null
    }

    private fun certificateDigests(info: PackageInfo): Set<String> {
        val signing = info.signingInfo ?: return emptySet()
        val signatures = signing.apkContentsSigners
        return signatures?.map { sha256Hex(it.toByteArray()) }?.toSet().orEmpty()
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
