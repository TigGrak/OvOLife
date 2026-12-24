package com.sztu.life.campuscard

import com.sun.net.httpserver.HttpServer
import com.sztu.life.net.HttpClients
import com.sztu.life.net.SztuUrls
import com.sztu.life.session.SessionKind
import com.sztu.life.session.SessionPersistence
import java.net.InetSocketAddress
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Test

class CampusPollingConnectionTest {
    private val sessions = object : SessionPersistence {
        private val saved = mutableMapOf<SessionKind, String>()
        override fun load(kind: SessionKind) = saved[kind]
        override fun save(kind: SessionKind, cookieHeader: String) { saved[kind] = cookieHeader }
        override fun clear(kind: SessionKind) { saved.remove(kind) }
    }

    @Test
    fun consecutiveRefreshesReuseATcpConnectionWhileTheirCookiesStaySeparate() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.use {
                val body = exchange.remoteAddress.port.toString().toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.write(body)
            }
        }
        server.start()
        try {
            val request = Request.Builder().url("http://127.0.0.1:${server.address.port}/").build()
            fun connection(client: OkHttpClient) = client.newCall(request).execute().use {
                check(it.isSuccessful)
                it.body?.string().orEmpty().toInt()
            }

            val baseline = List(3) { HttpClients.base() }
            try {
                assertEquals(3, baseline.map(::connection).distinct().size)
            } finally {
                baseline.forEach { it.connectionPool.evictAll() }
            }

            sessions.save(SessionKind.CAMPUS_CARD, "JSESSIONID=fixture-one")
            sessions.save(SessionKind.TIMETABLE, "JSESSIONID=independent")
            val campusUrl = SztuUrls.CAMPUS_QR.toHttpUrl()
            val timetableUrl = SztuUrls.JWXT_TIMETABLE.toHttpUrl()
            val first = campusPollingClient(sessions)
            assertEquals("fixture-one", first.cookieJar.loadForRequest(campusUrl).single().value)
            val firstConnection = connection(first)

            sessions.save(SessionKind.CAMPUS_CARD, "JSESSIONID=fixture-two")
            val second = campusPollingClient(sessions)
            assertSame(first.connectionPool, second.connectionPool)
            assertNotSame(first.cookieJar, second.cookieJar)
            assertTrue(first.cookieJar.loadForRequest(campusUrl).isEmpty())
            assertTrue(second.cookieJar.loadForRequest(timetableUrl).isEmpty())
            assertEquals("fixture-two", second.cookieJar.loadForRequest(campusUrl).single().value)
            assertEquals(firstConnection, connection(second))
            assertEquals(firstConnection, connection(campusPollingClient(sessions)))
        } finally {
            server.stop(0)
        }
    }
}
