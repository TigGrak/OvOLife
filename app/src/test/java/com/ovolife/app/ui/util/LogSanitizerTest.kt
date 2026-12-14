package com.ovolife.app.ui.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogSanitizerTest {
    @Test
    fun redactsCookiesTokensPasswordsAndQueryStrings() {
        val raw = """
            D/Http: Cookie: JSESSIONID=secretCookie; Path=/
            D/Auth: password=hunter2 token=abc123
            D/Web: https://jwxt.sztu.edu.cn/x?JSESSIONID=abc&foo=bar
        """.trimIndent()
        val sanitized = LogSanitizer.sanitize(raw)
        assertFalse(sanitized.contains("secretCookie"))
        assertFalse(sanitized.contains("hunter2"))
        assertFalse(sanitized.contains("abc123"))
        assertFalse(sanitized.contains("foo=bar"))
        assertTrue(sanitized.contains("<redacted>"))
    }
}
