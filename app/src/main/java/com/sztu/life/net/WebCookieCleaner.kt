package com.sztu.life.net

import android.webkit.CookieManager
import com.sztu.life.session.CookieCodec
import com.sztu.life.session.SessionKind
import java.net.URI

/**
 * Clears cookies for one school service only. Never calls removeAllCookies/deleteAllData, so
 * logging out of the campus card cannot affect the timetable session (and vice versa).
 */
object WebCookieCleaner {

    fun clear(kind: SessionKind) {
        runCatching {
            val manager = CookieManager.getInstance()
            val urls = linkedSetOf(kind.baseUrl + "/", kind.cookieUrl)
            val names = urls.flatMap { url ->
                CookieCodec.parseHeader(manager.getCookie(url)).keys
            }.toSet()
            if (names.isEmpty()) return
            val path = runCatching {
                URI(kind.cookieUrl).path?.substringBeforeLast("/", "/").orEmpty()
            }.getOrDefault("")
            val paths = linkedSetOf("/", path.ifBlank { "/" }, path.trimEnd('/') + "/")
            urls.forEach { url ->
                names.forEach { name ->
                    paths.forEach { cookiePath ->
                        manager.setCookie(url, "$name=; Max-Age=0; path=$cookiePath")
                    }
                }
            }
            manager.flush()
        }
    }
}
