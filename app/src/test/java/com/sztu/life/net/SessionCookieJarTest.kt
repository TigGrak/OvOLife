package com.sztu.life.net

import com.sztu.life.session.CookieCodec
import com.sztu.life.session.SessionKind
import com.sztu.life.session.SessionPersistence
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionCookieJarTest {

    private class FakePersistence : SessionPersistence {
        val values = mutableMapOf<SessionKind, String>()
        override fun load(kind: SessionKind): String? = values[kind]
        override fun save(kind: SessionKind, cookieHeader: String) {
            values[kind] = cookieHeader
        }
        override fun clear(kind: SessionKind) {
            values.remove(kind)
        }
    }

    @Test
    fun cookieHeaderCodecRoundTripsNamesAndValues() {
        val parsed = CookieCodec.parseHeader("a=1; b=two=parts; ; c=")
        assertEquals("1", parsed["a"])
        assertEquals("two=parts", parsed["b"])
        assertEquals("", parsed["c"])
        assertEquals("a=1; b=two=parts", CookieCodec.encodeHeader(listOf("a" to "1", "b" to "two=parts")))
    }

    @Test
    fun duplicateCookieNamesArePreservedForPathsOnTheSchoolPortal() {
        val persistence = FakePersistence()
        persistence.values[SessionKind.TIMETABLE] = "JSESSIONID=first; JSESSIONID=second; SERVERID=1"
        val jar = SessionCookieJar(persistence, SessionKind.TIMETABLE)
        val sent = jar.loadForRequest("https://jwxt.sztu.edu.cn/jsxsd/xskb/xskb_list.do".toHttpUrl())
        assertEquals(listOf("first", "second", "1"), sent.map { it.value })
        assertEquals(2, sent.count { it.name == "JSESSIONID" })
    }

    @Test
    fun scopedCampusCookiesRespectPathAndDeduplicateSharedToken() {
        val persistence = FakePersistence()
        persistence.values[SessionKind.CAMPUS_CARD] = CookieCodec.encodeScopes(
            listOf(
                "/" to "token=abc",
                "/sso/" to "JSESSIONID=sso; token=abc",
                "/boss/" to "SESSION=boss; token=abc",
                "/user/showQRcode" to "JSESSIONID=qr; token=abc",
            ),
        )
        val jar = SessionCookieJar(persistence, SessionKind.CAMPUS_CARD)
        val qr = jar.loadForRequest("https://sjdxykt.sztu.edu.cn/user/showQRcode".toHttpUrl())
        assertEquals(listOf("abc", "qr"), qr.map { it.value })
        assertEquals(1, qr.count { it.name == "token" })
        val boss = jar.loadForRequest("https://sjdxykt.sztu.edu.cn/boss/file".toHttpUrl())
        assertEquals(listOf("abc", "boss"), boss.map { it.value })
        assertTrue(boss.none { it.name == "JSESSIONID" })
    }

    @Test
    fun jarPersistsAndScopesCookiesPerServiceHost() {
        val persistence = FakePersistence()
        val jwxtUrl = "https://jwxt.sztu.edu.cn".toHttpUrl()
        val cookie = Cookie.parse(jwxtUrl, "JSESSIONID=abc123; Path=/")!!
        val jar = SessionCookieJar(persistence, SessionKind.TIMETABLE)
        jar.saveFromResponse(jwxtUrl, listOf(cookie))
        assertEquals("JSESSIONID=abc123", persistence.values[SessionKind.TIMETABLE])

        val reloaded = SessionCookieJar(persistence, SessionKind.TIMETABLE)
        val sent = reloaded.loadForRequest("https://jwxt.sztu.edu.cn/jsxsd/xskb/xskb_list.do".toHttpUrl())
        assertEquals("abc123", sent.single().value)
        assertTrue(reloaded.loadForRequest("https://sjdxykt.sztu.edu.cn/user/showQRcode".toHttpUrl()).isEmpty())

        val campusOnly = SessionCookieJar(persistence, SessionKind.CAMPUS_CARD)
        assertTrue(campusOnly.loadForRequest("https://sjdxykt.sztu.edu.cn/user/showQRcode".toHttpUrl()).isEmpty())
        assertFalse(persistence.values.containsKey(SessionKind.CAMPUS_CARD))
    }

    @Test
    fun urlPolicyAllowsOnlyHttpsSchoolHosts() {
        assertTrue(SztuUrls.isAllowedLoginUrl("https://jwxt.sztu.edu.cn/"))
        assertTrue(SztuUrls.isAllowedLoginUrl("https://sjdxykt.sztu.edu.cn/user/showQRcode"))
        assertFalse(SztuUrls.isAllowedLoginUrl("http://jwxt.sztu.edu.cn/"))
        assertFalse(SztuUrls.isAllowedLoginUrl("https://evil-sztu.edu.cn/"))
        assertFalse(SztuUrls.isAllowedLoginUrl("https://jwxt.sztu.edu.cn.evil.com/"))
        assertFalse(SztuUrls.isAllowedLoginUrl("javascript:alert(1)"))
        assertEquals(
            "https://jwxt.sztu.edu.cn/Logon.do?method=logout",
            SztuUrls.upgradeToHttps("http://jwxt.sztu.edu.cn/Logon.do?method=logout"),
        )
        assertTrue(SztuUrls.upgradeToHttps("https://jwxt.sztu.edu.cn/Logon.do") == null)
        assertTrue(SztuUrls.upgradeToHttps("http://jwxt.sztu.edu.cn.evil.com/Logon.do") == null)
        assertTrue(SztuUrls.upgradeToHttps("http://evil.com/") == null)
    }

    @Test
    fun lateResponseCannotRestoreLoggedOutSessionOrReplaceNewLogin() {
        val store = FakePersistence()
        val kind = SessionKind.CAMPUS_CARD
        val url = kind.cookieUrl.toHttpUrl()
        store.save(kind, "session=old")
        val jar = SessionCookieJar(store, kind)
        assertTrue(jar.loadForRequest(url).isNotEmpty())
        assertTrue(jar.loadForRequest(url.newBuilder().scheme("http").build()).isEmpty())
        assertTrue(jar.loadForRequest(url.newBuilder().port(8443).build()).isEmpty())
        val late = listOf(Cookie.parse(url, "session=late; Path=/")!!)
        store.clear(kind)
        jar.saveFromResponse(url, late)
        assertFalse(store.has(kind))
        store.save(kind, "session=new")
        jar.saveFromResponse(url, late)
        assertEquals("session=new", store.load(kind))
        assertTrue(jar.loadForRequest(url).isEmpty())
    }

    @Test
    fun readyRequiresSpecificServiceAndPath() {
        assertTrue(SztuUrls.isJwxtReadyUrl("https://jwxt.sztu.edu.cn/jsxsd/framework/xsMain.jsp?x=1"))
        assertTrue(SztuUrls.isJwxtReadyUrl("https://jwxt.sztu.edu.cn/jsxsd/framework/xsMain.htmlx"))
        assertTrue(SztuUrls.isJwxtReadyUrl("https://jwxt.sztu.edu.cn/jsxsd/framework/xsMain_new.htmlx"))
        assertTrue(SztuUrls.isCampusReadyUrl(SztuUrls.CAMPUS_QR))
        assertFalse(SztuUrls.isCampusReadyUrl(SztuUrls.CAMPUS_BASE + "/login?next=/user/showQRcode"))
        assertFalse(SztuUrls.isJwxtReadyUrl(SztuUrls.CAMPUS_BASE + "/jsxsd/framework/xsMain.jsp"))
        assertFalse(SztuUrls.isJwxtReadyUrl("https://example.org/xsMain"))
        assertFalse(SztuUrls.isAllowedLoginUrl("https://other@auth.sztu.edu.cn/"))
        assertFalse(SztuUrls.isAllowedLoginUrl("https://auth.sztu.edu.cn:8443/"))
    }
}
