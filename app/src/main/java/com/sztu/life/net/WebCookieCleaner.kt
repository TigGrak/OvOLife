package com.sztu.life.net

import android.webkit.CookieManager
import com.sztu.life.session.CookieCodec
import com.sztu.life.session.SessionKind
import java.net.URI

/**
 * Clears cookies for one school service only. Never calls removeAllCookies/deleteAllData, so
 * logging out of the campus card cannot affect the timetable session (and vice versa).
 * Timetable login also clears auth.sztu.edu.cn so a cancelled attempt cannot auto-redirect the
 * next login card straight into an already authenticated portal.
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
                    "https://auth.sztu.edu.cn/",
                    "https://auth.sztu.edu.cn/idp/",
                    "https://auth.sztu.edu.cn/idp/authcenter/",
                    "https://auth.sztu.edu.cn/idp/authcenter/ActionAuthChain",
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
            val scopes = urls.map { url ->
                val uri = URI(url)
                val origin = "${uri.scheme}://${uri.host}"
                val path = uri.path.orEmpty().ifBlank { "/" }
                val paths = linkedSetOf("/")
                var current = path.trimEnd('/')
                if (current.isNotEmpty()) {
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
                origin to paths
            }.distinct()
            scopes.forEach { (origin, paths) ->
                val host = URI(origin).host
                names.forEach { name ->
                    paths.forEach { cookiePath ->
                        val target = origin + (if (cookiePath == "/") "/" else cookiePath.trimEnd('/') + "/")
                        manager.setCookie(target, "$name=; Max-Age=0; path=$cookiePath")
                        // SSO cookies such as _idp_session are domain-scoped (.auth.sztu.edu.cn);
                        // an expired host-only cookie does not remove them.
                        manager.setCookie(
                            target,
                            "$name=; Max-Age=0; path=$cookiePath; Domain=.$host",
                        )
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
