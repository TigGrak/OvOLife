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
            val urls = when (kind) {
                SessionKind.TIMETABLE -> listOf(
                    kind.baseUrl + "/",
                    kind.baseUrl + "/jsxsd/",
                    kind.cookieUrl,
                )
                SessionKind.CAMPUS_CARD -> listOf(
                    kind.baseUrl + "/",
                    kind.baseUrl + "/sso/",
                    kind.baseUrl + "/boss/",
                    kind.cookieUrl,
                )
            }
            val names = urls.flatMap { url ->
                CookieCodec.parseHeader(manager.getCookie(url)).keys
            }.toSet()
            if (names.isEmpty()) return
            val paths = linkedSetOf("/")
            urls.forEach { url ->
                val path = runCatching { URI(url).path.orEmpty() }.getOrDefault("").ifBlank { "/" }
                var current = path.trimEnd('/')
                if (current.isEmpty()) return@forEach
                paths.add(current)
                paths.add("$current/")
                while (true) {
                    val slash = current.lastIndexOf('/')
                    if (slash < 0) break
                    current = current.substring(0, slash)
                    if (current.isEmpty()) break
                    paths.add(current)
                    paths.add("$current/")
                }
            }
            urls.forEach { url ->
                names.forEach { name ->
                    paths.forEach { cookiePath ->
                        val target = kind.baseUrl + (if (cookiePath == "/") "/" else cookiePath.trimEnd('/') + "/")
                        manager.setCookie(target, "$name=; Max-Age=0; path=$cookiePath")
                    }
                }
            }
            if ("token" in names) {
                // The school SSO also sets a domain-scoped token for .sztu.edu.cn.
                manager.setCookie(kind.baseUrl + "/", "token=; Max-Age=0; path=/; domain=.sztu.edu.cn")
            }
            manager.flush()
        }
    }
}
