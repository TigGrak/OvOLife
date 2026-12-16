package com.ovolife.app.ui.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateDownloadValidationTest {
    @Test
    fun detectsTruncatedDownloads() {
        assertEquals("下载不完整", UpdateDownloadValidation.validateLength(100, 99))
        assertNull(UpdateDownloadValidation.validateLength(100, 100))
        assertNull(UpdateDownloadValidation.validateLength(-1, 99))
    }

    @Test
    fun validatesSha256WhenProvided() {
        val expected = "ab".repeat(32)
        assertNull(UpdateDownloadValidation.validateSha256(expected, expected.uppercase()))
        assertEquals("安装包校验失败", UpdateDownloadValidation.validateSha256(expected, "00".repeat(32)))
        assertNull(UpdateDownloadValidation.validateSha256(null, "anything"))
    }

    @Test
    fun serviceRequiresAFullDigestAndNonemptyFile() {
        assertEquals(false, UpdateDownloadValidation.validDigest(null))
        assertEquals(false, UpdateDownloadValidation.validDigest("z".repeat(64)))
        assertEquals(true, UpdateDownloadValidation.validDigest("0a".repeat(32)))
        assertEquals("下载不完整", UpdateDownloadValidation.validateLength(0, 20))
        assertEquals("下载不完整", UpdateDownloadValidation.validateLength(-1, 0))
    }
}
