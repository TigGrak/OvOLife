package com.ovolife.app.ui.util

/** Removes common credential/session patterns from diagnostic log output. */
object LogSanitizer {
    private val patterns = listOf(
        Regex("(?i)(JSESSIONID|sessionid|session_token|access_token|refresh_token|token|password|passwd|pwd)(\\s*[=:]\\s*)[^\\s;,&]+") to "$1$2<redacted>",
        Regex("(?i)(Cookie:\\s*)[^\\r\\n]+") to "$1<redacted>",
        Regex("(?i)(Authorization:\\s*[A-Za-z]+\\s+)[^\\s]+") to "$1<redacted>",
        Regex("(?i)(https?://[^\\s?]+\\?[^\\s]*)") to "<url-with-query-redacted>",
    )

    fun sanitize(text: String): String {
        var result = text
        patterns.forEach { (regex, replacement) ->
            result = regex.replace(result, replacement)
        }
        return result
    }
}
