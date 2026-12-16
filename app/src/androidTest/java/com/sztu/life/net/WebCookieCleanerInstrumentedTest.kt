package com.sztu.life.net

import android.webkit.CookieManager
import android.webkit.WebView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sztu.life.session.SessionKind
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WebCookieCleanerInstrumentedTest {

    private val manager: CookieManager get() = CookieManager.getInstance()

    @Before
    fun initializeCookieManager() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            WebView(context)
        }
        manager.setAcceptCookie(true)
        removeTestCookies()
    }

    @After
    fun cleanUp() {
        removeTestCookies()
    }

    @Test
    fun clearingTimetableCookiesLeavesCampusCookies() {
        setTestCookies()
        assertTrue(timetableCookie().contains("ovolife_test_timetable=1"))
        assertTrue(campusCookie().contains("ovolife_test_campus=1"))

        WebCookieCleaner.clear(SessionKind.TIMETABLE)

        assertFalse(timetableCookie().contains("ovolife_test_timetable=1"))
        assertFalse(ssoCookie().contains("ovolife_test_sso=1"))
        assertFalse(ssoCookie().contains("ovolife_test_sso_path=1"))
        assertFalse(ssoCookie().contains("ovolife_test_sso_domain=1"))
        assertTrue(campusCookie().contains("ovolife_test_campus=1"))
    }

    @Test
    fun clearingCampusCookiesLeavesTimetableCookies() {
        setTestCookies()

        WebCookieCleaner.clear(SessionKind.CAMPUS_CARD)

        assertTrue(timetableCookie().contains("ovolife_test_timetable=1"))
        assertTrue(ssoCookie().contains("ovolife_test_sso=1"))
        assertFalse(campusCookie().contains("ovolife_test_campus=1"))
    }

    private fun setTestCookies() {
        manager.setCookie("https://jwxt.sztu.edu.cn/", "ovolife_test_timetable=1; path=/")
        manager.setCookie("https://auth.sztu.edu.cn/", "ovolife_test_sso=1; path=/")
        manager.setCookie(
            "https://auth.sztu.edu.cn/idp/authcenter/ActionAuthChain",
            "ovolife_test_sso_path=1; path=/idp/authcenter/",
        )
        manager.setCookie(
            "https://auth.sztu.edu.cn/",
            "ovolife_test_sso_domain=1; path=/; domain=.auth.sztu.edu.cn",
        )
        manager.setCookie("https://sjdxykt.sztu.edu.cn/", "ovolife_test_campus=1; path=/")
        manager.flush()
        Thread.sleep(150)
    }

    private fun removeTestCookies() {
        manager.setCookie("https://jwxt.sztu.edu.cn/", "ovolife_test_timetable=; Max-Age=0; path=/")
        manager.setCookie("https://auth.sztu.edu.cn/", "ovolife_test_sso=; Max-Age=0; path=/")
        manager.setCookie(
            "https://auth.sztu.edu.cn/idp/authcenter/ActionAuthChain",
            "ovolife_test_sso_path=; Max-Age=0; path=/idp/authcenter/",
        )
        manager.setCookie(
            "https://auth.sztu.edu.cn/",
            "ovolife_test_sso_domain=; Max-Age=0; path=/; domain=.auth.sztu.edu.cn",
        )
        manager.setCookie("https://sjdxykt.sztu.edu.cn/", "ovolife_test_campus=; Max-Age=0; path=/")
        manager.flush()
        Thread.sleep(100)
    }

    private fun timetableCookie(): String = manager.getCookie("https://jwxt.sztu.edu.cn/").orEmpty()
    private fun ssoCookie(): String =
        manager.getCookie("https://auth.sztu.edu.cn/idp/authcenter/ActionAuthChain").orEmpty()
    private fun campusCookie(): String = manager.getCookie("https://sjdxykt.sztu.edu.cn/").orEmpty()
}
