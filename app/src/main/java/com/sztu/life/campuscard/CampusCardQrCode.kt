package com.sztu.life.campuscard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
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
    private const val QUIET_ZONE_MODULES = 4
    private const val MODULE_RADIUS_RATIO = 0.28f
    private val encodingHints = mapOf(
        EncodeHintType.CHARACTER_SET to "UTF-8",
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.Q,
    )

    fun encodeBitmap(
        content: String,
        size: Int = 600,
        foreground: Int,
        background: Int,
    ): Bitmap {
        val modules = Encoder.encode(content, ErrorCorrectionLevel.Q, encodingHints).matrix
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(background)

        val moduleCount = modules.width
        val totalModules = moduleCount + QUIET_ZONE_MODULES * 2
        val moduleSize = size.toFloat() / totalModules
        val origin = QUIET_ZONE_MODULES * moduleSize
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val radius = moduleSize * MODULE_RADIUS_RATIO

        for (y in 0 until moduleCount) {
            for (x in 0 until moduleCount) {
                if (modules.get(x, y).toInt() != 1 || isFinderModule(x, y, moduleCount)) continue
                val left = origin + x * moduleSize
                val top = origin + y * moduleSize
                paint.color = foreground
                canvas.drawRoundRect(
                    left,
                    top,
                    left + moduleSize,
                    top + moduleSize,
                    radius,
                    radius,
                    paint,
                )
            }
        }

        drawFinderPattern(canvas, paint, origin, moduleSize, 0, 0, foreground)
        drawFinderPattern(canvas, paint, origin, moduleSize, moduleCount - 7, 0, foreground)
        drawFinderPattern(canvas, paint, origin, moduleSize, 0, moduleCount - 7, foreground)
        return bitmap
    }

    private fun drawFinderPattern(
        canvas: Canvas,
        paint: Paint,
        origin: Float,
        moduleSize: Float,
        moduleX: Int,
        moduleY: Int,
        foreground: Int,
    ) {
        val left = origin + moduleX * moduleSize
        val top = origin + moduleY * moduleSize
        val right = left + 7 * moduleSize
        val bottom = top + 7 * moduleSize

        val ring = Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addRoundRect(
                RectF(left, top, right, bottom),
                moduleSize * 1.2f,
                moduleSize * 1.2f,
                Path.Direction.CW,
            )
            addRoundRect(
                RectF(
                    left + moduleSize,
                    top + moduleSize,
                    right - moduleSize,
                    bottom - moduleSize,
                ),
                moduleSize * 0.85f,
                moduleSize * 0.85f,
                Path.Direction.CW,
            )
        }
        paint.color = foreground
        canvas.drawPath(ring, paint)

        canvas.drawRoundRect(
            left + 2 * moduleSize,
            top + 2 * moduleSize,
            right - 2 * moduleSize,
            bottom - 2 * moduleSize,
            moduleSize * 0.5f,
            moduleSize * 0.5f,
            paint,
        )
    }

    private fun isFinderModule(x: Int, y: Int, moduleCount: Int): Boolean {
        val inTopLeft = x in 0..6 && y in 0..6
        val inTopRight = x in (moduleCount - 7) until moduleCount && y in 0..6
        val inBottomLeft = x in 0..6 && y in (moduleCount - 7) until moduleCount
        return inTopLeft || inTopRight || inBottomLeft
    }

    internal fun encodeMatrix(content: String, size: Int): BitMatrix {
        val hints = encodingHints + (EncodeHintType.MARGIN to 1)
        return QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
    }
}
