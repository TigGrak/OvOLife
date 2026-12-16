package com.sztu.life.login

import com.sztu.life.session.SessionKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SztuLoginPagesTest {

    @Test
    fun injectionIsAllowedOnlyOnHttpsSchoolHosts() {
        assertTrue(SztuLoginPages.canInject("https://auth.sztu.edu.cn/idp/authcenter/ActionAuthChain"))
        assertTrue(SztuLoginPages.canInject("https://sjdxykt.sztu.edu.cn/sso//login"))
        assertFalse(SztuLoginPages.canInject("http://auth.sztu.edu.cn/idp/authcenter/ActionAuthChain"))
        assertFalse(SztuLoginPages.canInject("https://sztu.edu.cn.evil.example/"))
        assertFalse(SztuLoginPages.canInject("https://evil-sztu.edu.cn/"))
        assertFalse(SztuLoginPages.canInject("javascript:alert(1)"))
        assertFalse(SztuLoginPages.canInject(null))
    }

    @Test
    fun jwxtInjectionTargetsVisibleFormAndEscapesCredentials() {
        val script = SztuLoginPages.injectScript(
            SessionKind.TIMETABLE,
            "a\"b",
            "p\\q\n",
            "",
        )
        assertTrue(script.contains("findVisible('#j_username')"))
        assertTrue(script.contains("findVisible('#j_password')"))
        assertTrue(script.contains("findVisible('#loginButton')"))
        assertTrue(script.contains("setValue(u, \"a\\\"b\")"))
        assertTrue(script.contains("setValue(p, \"p\\\\q\\n\")"))
        assertTrue(script.contains("location.protocol === 'https:'"))
        assertTrue(script.contains("button.click()"))
    }

    @Test
    fun campusInjectionSelectsStudentAuthBeforeFilling() {
        val script = SztuLoginPages.injectScript(
            SessionKind.CAMPUS_CARD,
            "user",
            "pass",
            "1234",
        )
        assertTrue(script.contains("a[data-value=\"rftSigner\"]"))
        assertTrue(script.contains("findVisible('#sno')"))
        assertTrue(script.contains("findVisible('#pwd')"))
        assertTrue(script.contains("findVisible('#code')"))
        assertTrue(script.contains("findVisible('#loginbtn')"))
        assertTrue(script.contains("setValue(captcha, \"1234\")"))
        assertTrue(script.contains("button.click()"))
        val authIndex = script.indexOf("a[data-value=\"rftSigner\"]")
        val fillIndex = script.indexOf("setValue(u, \"user\")")
        assertTrue("auth type must be selected before filling", authIndex in 0 until fillIndex)
    }

    @Test
    fun detectionScriptsReadOnlyVisibleFieldsAndUseSchoolGuard() {
        val jwxt = SztuLoginPages.detectScript(SessionKind.TIMETABLE)
        assertTrue(jwxt.contains("#j_username"))
        assertTrue(jwxt.contains("#j_password"))
        assertTrue(jwxt.contains("j_checkcode"))
        assertTrue(jwxt.contains("requiresManual"))

        val campus = SztuLoginPages.detectScript(SessionKind.CAMPUS_CARD)
        assertTrue(campus.contains("#sno"))
        assertTrue(campus.contains("#captchaCodeImg"))
        assertTrue(campus.contains("toDataURL('image/png')"))
        assertTrue(campus.contains("location.protocol === 'https:'"))
        assertTrue(campus.contains("captchaData"))
    }

    @Test
    fun restrictInjectionToServiceOrigins() {
        assertTrue(SztuLoginPages.canInject("https://auth.sztu.edu.cn/", SessionKind.TIMETABLE))
        assertFalse(SztuLoginPages.canInject("https://other.sztu.edu.cn/", SessionKind.TIMETABLE))
        assertFalse(SztuLoginPages.canInject("https://auth.sztu.edu.cn/", SessionKind.CAMPUS_CARD))
        assertFalse(SztuLoginPages.canInject("https://sjdxykt.sztu.edu.cn/", SessionKind.TIMETABLE))
    }
}
