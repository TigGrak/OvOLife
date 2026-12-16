package com.ovolife.app.ui.util

/** Pure checks used before installing a downloaded update. */
object UpdateDownloadValidation {

    fun validDigest(value: String?): Boolean =
        value != null && value.matches(Regex("[0-9a-fA-F]{64}"))

    fun validateLength(contentLength: Long, written: Long): String? =
        if (written <= 0 || (contentLength >= 0 && written != contentLength)) "下载不完整" else null

    fun validateSha256(expected: String?, actual: String): String? {
        if (expected.isNullOrBlank()) return null
        return if (expected.equals(actual, ignoreCase = true)) null else "安装包校验失败"
    }
}
