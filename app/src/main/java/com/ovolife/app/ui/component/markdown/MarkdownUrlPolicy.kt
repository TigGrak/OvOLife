package com.ovolife.app.ui.component.markdown

import java.net.URI

/** Restricts resources loaded into the Markdown preview WebView to GitHub's HTTPS hosts. */
object MarkdownUrlPolicy {
    private val allowedHosts = setOf(
        "github.com",
        "api.github.com",
        "raw.githubusercontent.com",
        "avatars.githubusercontent.com",
    )

    fun isAllowedResourceUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase().orEmpty()
        return host in allowedHosts ||
            host.endsWith(".githubusercontent.com") ||
            host.endsWith(".githubassets.com")
    }

    fun isSafeExternalUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return uri.scheme.equals("http", ignoreCase = true) ||
            uri.scheme.equals("https", ignoreCase = true)
    }
}
