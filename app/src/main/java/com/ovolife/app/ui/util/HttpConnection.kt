package com.ovolife.app.ui.util

import java.net.HttpURLConnection
import java.net.Proxy
import java.net.ProxySelector
import java.net.URI
import java.net.URL

/**
 * Opens a connection that honours the system proxy (including HTTP proxies
 * configured by VPN / proxy apps such as FlClash).
 */
fun openHttpConnection(url: String): HttpURLConnection {
    val target = URL(url)
    val proxy = runCatching {
        ProxySelector.getDefault()?.select(URI(url)).orEmpty()
            .firstOrNull { it.type() != Proxy.Type.DIRECT }
    }.getOrNull()
    val connection = if (proxy != null) {
        target.openConnection(proxy) as HttpURLConnection
    } else {
        target.openConnection() as HttpURLConnection
    }
    connection.connectTimeout = 15000
    connection.readTimeout = 30000
    connection.instanceFollowRedirects = true
    connection.setRequestProperty("User-Agent", "OvOLife")
    return connection
}
