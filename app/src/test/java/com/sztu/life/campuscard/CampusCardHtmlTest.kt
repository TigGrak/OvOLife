package com.sztu.life.campuscard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CampusCardHtmlTest {

    private val qrHtml = """
        <html><body>
          <div>校园卡余额：¥ 12.34</div>
          <img id="qrCodeImg" width="200" height="200" src="/user/qr.png" />
        </body></html>
    """.trimIndent()

    @Test
    fun parsesBalanceAndQrImageSource() {
        val parsed = CampusCardHtml.parse(qrHtml)
        assertEquals("¥ 12.34", parsed.balance)
        assertNotNull(parsed.qrSource)
        assertEquals("https://sjdxykt.sztu.edu.cn/user/qr.png", parsed.qrSource)
    }

    @Test
    fun resolvesRelativeAndRejectsNonSchoolImages() {
        assertEquals(
            "https://sjdxykt.sztu.edu.cn/user/qr.png",
            CampusCardHtml.resolve("/user/qr.png", "https://sjdxykt.sztu.edu.cn"),
        )
        assertTrue(CampusCardHtml.isAllowedImageUrl("https://sjdxykt.sztu.edu.cn/user/qr.png"))
        assertTrue(CampusCardHtml.isAllowedImageUrl("data:image/png;base64,AAAA"))
        assertFalse(CampusCardHtml.isAllowedImageUrl("https://evil.example/qr.png"))
    }

    @Test
    fun detectsLoginPageMarkers() {
        assertTrue(CampusCardHtml.isLoginPage("https://sjdxykt.sztu.edu.cn/user/showQRcode", "<form id=\"loginForm\"></form>"))
        assertTrue(CampusCardHtml.isLoginPage("https://sjdxykt.sztu.edu.cn/login", ""))
        assertFalse(CampusCardHtml.isLoginPage("https://sjdxykt.sztu.edu.cn/user/showQRcode", qrHtml))
    }
}
