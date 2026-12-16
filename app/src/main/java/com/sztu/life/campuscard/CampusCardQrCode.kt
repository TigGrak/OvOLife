package com.sztu.life.campuscard

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.time.LocalDateTime
import java.util.Locale

data class CampusCardQrCycle(
    val key: String,
    val number: Int,
)

/**
 * Mirrors the cycle arithmetic in the campus-card page's JavaScript:
 * `floor(hour / 2) + 1`, except at the exact start of a two-hour window.
 */
object CampusCardQrCyclePolicy {
    fun at(now: LocalDateTime): CampusCardQrCycle {
        val base = now.hour / 2
        val increment = now.minute > 0 || now.nano / 1_000_000 > 0
        val cycle = base + if (increment) 1 else 0
        val date = String.format(
            Locale.ROOT,
            "%04d%02d%02d",
            now.year,
            now.monthValue,
            now.dayOfMonth,
        )
        return CampusCardQrCycle(key = date + cycle, number = cycle)
    }
}

object CampusCardQrCode {
    fun encodeBitmap(
        content: String,
        size: Int = 600,
        foreground: Int,
        background: Int,
    ): Bitmap {
        val matrix = encodeMatrix(content, size)
        val pixels = IntArray(matrix.width * matrix.height)
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                pixels[y * matrix.width + x] = if (matrix[x, y]) foreground else background
            }
        }
        return Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
    }

    internal fun encodeMatrix(content: String, size: Int): BitMatrix {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 1,
        )
        return QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
    }
}
