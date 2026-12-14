package com.ovolife.app.ui.util

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import java.io.File
import java.security.MessageDigest

/** Verifies a downloaded update before handing it to the system installer. */
object ApkVerifier {

    /** Returns null when the APK is acceptable, otherwise a human-readable error. */
    fun verify(context: Context, apkFile: File, requireNewer: Boolean = true): String? {
        if (!apkFile.exists() || apkFile.length() == 0L) return "安装包不存在或为空"
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val archive = context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: return "无法解析安装包"
        if (archive.packageName != context.packageName) return "安装包包名不匹配"
        val current = runCatching {
            context.packageManager.getPackageInfo(context.packageName, flags)
        }.getOrNull() ?: return "无法读取当前应用信息"
        if (requireNewer && archive.longVersionCode <= current.longVersionCode) {
            return "安装包版本不高于当前版本"
        }
        val archiveCerts = certificateDigests(archive)
        val currentCerts = certificateDigests(current)
        if (archiveCerts.isEmpty() || currentCerts.isEmpty()) return "安装包缺少签名信息"
        if (archiveCerts.none { it in currentCerts }) return "安装包签名与当前应用不一致"
        return null
    }

    private fun certificateDigests(info: PackageInfo): Set<String> {
        val signing = info.signingInfo ?: return emptySet()
        val signatures = if (signing.hasMultipleSigners()) {
            signing.apkContentsSigners
        } else {
            signing.signingCertificateHistory
        }
        return signatures?.map { sha256Hex(it.toByteArray()) }?.toSet().orEmpty()
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
