package com.sztu.life.campuscard

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CampusCardQrBitmapTest {

    @Test
    fun bitmapUsesTheRequestedThemeColors() {
        val foreground = 0xFF112233.toInt()
        val background = 0xFFEEDDCC.toInt()
        val bitmap = CampusCardQrCode.encodeBitmap(
            content = "RFT://theme-test",
            size = 160,
            foreground = foreground,
            background = background,
        )
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        assertTrue(pixels.any { it == foreground })
        assertTrue(pixels.any { it == background })
        bitmap.recycle()
    }
}
