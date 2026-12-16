package com.sztu.life.campuscard

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.junit.Assert.assertEquals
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

    @Test
    fun roundedBitmapStillDecodes() {
        val content = "RFT://rounded-style-test"
        val bitmap = CampusCardQrCode.encodeBitmap(
            content = content,
            size = 600,
            foreground = 0xFF111111.toInt(),
            background = 0xFFFFFFFF.toInt(),
        )
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val decoded = QRCodeReader().decode(
            BinaryBitmap(
                HybridBinarizer(RGBLuminanceSource(bitmap.width, bitmap.height, pixels)),
            ),
        )
        assertEquals(content, decoded.text)
        bitmap.recycle()
    }

    @Test
    fun transparentBitmapDecodesWhenCompositedOnCardSurface() {
        val content = "RFT://transparent-style-test"
        val qr = CampusCardQrCode.encodeBitmap(
            content = content,
            size = 600,
            foreground = 0xFF111111.toInt(),
            background = 0x00000000,
        )
        val surface = Bitmap.createBitmap(qr.width, qr.height, Bitmap.Config.ARGB_8888)
        Canvas(surface).apply {
            drawColor(0xFFFFFFFF.toInt())
            drawBitmap(qr, 0f, 0f, null)
        }
        val pixels = IntArray(surface.width * surface.height)
        surface.getPixels(pixels, 0, surface.width, 0, 0, surface.width, surface.height)
        val decoded = QRCodeReader().decode(
            BinaryBitmap(
                HybridBinarizer(RGBLuminanceSource(surface.width, surface.height, pixels)),
            ),
        )
        assertEquals(content, decoded.text)
        qr.recycle()
        surface.recycle()
    }
}
