package com.sztu.life.campuscard

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class CampusCardQrCodeTest {

    @Test
    fun cycleMatchesTheCampusPageJavaScript() {
        assertEquals(
            CampusCardQrCycle("202612160", 0),
            CampusCardQrCyclePolicy.at(LocalDateTime.of(2026, 12, 16, 0, 0, 0, 0)),
        )
        assertEquals(
            CampusCardQrCycle("202612169", 9),
            CampusCardQrCyclePolicy.at(LocalDateTime.of(2026, 12, 16, 18, 0, 0, 0)),
        )
        assertEquals(
            CampusCardQrCycle("2026121610", 10),
            CampusCardQrCyclePolicy.at(LocalDateTime.of(2026, 12, 16, 18, 0, 0, 500_000_000)),
        )
        assertEquals(
            CampusCardQrCycle("2026121610", 10),
            CampusCardQrCyclePolicy.at(LocalDateTime.of(2026, 12, 16, 18, 30)),
        )
    }

    @Test
    fun generatedQrContainsTheFullCode() {
        val content = "RFT://unit-test-payload"
        val matrix = CampusCardQrCode.encodeMatrix(content, 400)
        val pixels = IntArray(matrix.width * matrix.height)
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                pixels[y * matrix.width + x] = if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        val decoded = QRCodeReader().decode(
            BinaryBitmap(
                HybridBinarizer(RGBLuminanceSource(matrix.width, matrix.height, pixels)),
            ),
        )
        assertEquals(content, decoded.text)
    }

    @Test
    fun codeQueueConsumesOnlyForTheCurrentCycle() {
        val cache = CampusCardCodeCache()
        cache.add("cycle-a", listOf("one", "two"))
        assertEquals("one", cache.pop("cycle-a"))
        assertEquals("two", cache.pop("cycle-a"))
        assertEquals(null, cache.pop("cycle-a"))
        cache.add("cycle-a", listOf("three"))
        assertEquals("three", cache.pop("cycle-a"))
        cache.add("cycle-b", listOf("four"))
        assertEquals("four", cache.pop("cycle-b"))
        assertEquals(null, cache.pop("cycle-a"))
    }
}
