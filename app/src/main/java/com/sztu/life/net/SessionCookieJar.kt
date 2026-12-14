package com.sztu.life.net

import com.sztu.life.session.CookieCodec
import com.sztu.life.session.SessionKind
import com.sztu.life.session.SessionPersistence
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * OkHttp CookieJar backed by the encrypted per-service session store. Cookies are scoped to the
 * service host: timetable cookies are never sent to the campus-card host and vice versa.
 */
class SessionCookieJar(
    private val persistence: SessionPersistence,
    private val kind: SessionKind,
) : CookieJar {

    private val baseUrl: HttpUrl = kind.baseUrl.toHttpUrl()
    private var loaded = false
    private val cookies = mutableListOf<Cookie>()

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (url.host != baseUrl.host) return emptyList()
        ensureLoaded()
        val now = System.currentTimeMillis()
        cookies.removeAll { it.expiresAt <= now }
        return cookies.toList()
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (url.host != baseUrl.host) return
        ensureLoaded()
        val now = System.currentTimeMillis()
        cookies.forEach { incoming ->
            this.cookies.removeAll { it.name == incoming.name && it.path == incoming.path }
            if (incoming.expiresAt > now) this.cookies.add(incoming)
        }
        persist()
    }

    fun clear() {
        loaded = true
        cookies.clear()
        persistence.clear(kind)
    }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        val header = persistence.load(kind) ?: return
        CookieCodec.parseHeader(header).forEach { (name, value) ->
            Cookie.parse(baseUrl, "$name=$value")?.let { cookies.add(it) }
        }
    }

    private fun persist() {
        persistence.save(
            kind,
            CookieCodec.encodeHeader(cookies.map { it.name to it.value }),
        )
    }
}
