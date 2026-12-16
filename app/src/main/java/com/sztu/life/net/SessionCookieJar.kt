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
    private var snapshot: String? = null
    private var loaded = false
    private var scopedFormat = false
    private val cookies = mutableListOf<ScopedCookie>()

    private data class ScopedCookie(val scopePath: String, val cookie: Cookie)

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (!url.isHttps || url.port != baseUrl.port || url.host != baseUrl.host) return emptyList()
        ensureLoaded()
        if (snapshot != persistence.load(kind)) return emptyList()
        val now = System.currentTimeMillis()
        cookies.removeAll { it.cookie.expiresAt <= now }
        return cookies.filter { scopeMatches(it.scopePath, url.encodedPath) }.map { it.cookie }
    }

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (!url.isHttps || url.port != baseUrl.port || url.host != baseUrl.host) return
        ensureLoaded()
        val now = System.currentTimeMillis()
        cookies.forEach { incoming ->
            this.cookies.removeAll {
                it.cookie.name == incoming.name && it.cookie.path == incoming.path
            }
            if (incoming.expiresAt > now) this.cookies.add(ScopedCookie(incoming.path, incoming))
        }
        synchronized(kind) {
            if (persistence.load(kind) != snapshot) return
            persist()
            snapshot = persistence.load(kind)
        }
    }

    fun clear() {
        loaded = true
        cookies.clear()
        persistence.clear(kind)
    }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        snapshot = persistence.load(kind)
        val header = snapshot ?: return
        val scopes = CookieCodec.parseScopes(header)
        if (scopes.isEmpty()) {
            CookieCodec.parsePairs(header).forEach { (name, value) ->
                val cookie = Cookie.Builder()
                    .name(name)
                    .value(value)
                    .domain(baseUrl.host)
                    .path("/")
                    .build()
                cookies.add(ScopedCookie("/", cookie))
            }
            return
        }
        scopedFormat = true
        val seen = mutableSetOf<Pair<String, String>>()
        scopes.sortedBy { it.first.length }.forEach { (scopePath, scopeHeader) ->
            CookieCodec.parsePairs(scopeHeader).forEach { (name, value) ->
                if (!seen.add(name to value)) return@forEach
                val cookie = Cookie.Builder()
                    .name(name)
                    .value(value)
                    .domain(baseUrl.host)
                    .path(scopePath)
                    .build()
                cookies.add(ScopedCookie(scopePath, cookie))
            }
        }
    }

    private fun persist() {
        if (!scopedFormat) {
            persistence.save(kind, CookieCodec.encodeHeader(cookies.map { it.cookie.name to it.cookie.value }))
            return
        }
        val grouped = LinkedHashMap<String, MutableList<Pair<String, String>>>()
        cookies.sortedBy { it.scopePath.length }.forEach { scoped ->
            grouped.getOrPut(scoped.scopePath) { mutableListOf() }
                .add(scoped.cookie.name to scoped.cookie.value)
        }
        persistence.save(
            kind,
            CookieCodec.encodeScopes(
                grouped.map { (path, pairs) -> path to CookieCodec.encodeHeader(pairs) },
            ),
        )
    }

    private fun scopeMatches(scopePath: String, requestPath: String): Boolean {
        if (scopePath == "/") return true
        if (requestPath == scopePath) return true
        val prefix = if (scopePath.endsWith("/")) scopePath else "$scopePath/"
        return requestPath.startsWith(prefix)
    }
}
