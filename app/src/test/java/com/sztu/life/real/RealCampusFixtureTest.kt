package com.sztu.life.real

import com.sztu.life.campuscard.CampusCardHtml
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Regression tests for the real, sanitized campus-card QR shell captured during acceptance. */
class RealCampusFixtureTest {

    private fun fixture(name: String): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/$name")) {
            "Missing fixture: $name"
        }.bufferedReader().use { it.readText() }

    @Test
    fun loggedInQrShellIsNotMisidentifiedAsLoginPage() {
        val html = fixture("campus_card_real_sanitized.html")
        assertFalse(
            CampusCardHtml.isLoginPage("https://sjdxykt.sztu.edu.cn/user/showQRcode", html),
        )
        // The real page renders the QR code client-side; HTTP static parsing must not invent one.
        assertNull(CampusCardHtml.parse(html).qrSource)
        assertNotNull(CampusCardHtml.parseQrShellConfig(html))
    }
}
