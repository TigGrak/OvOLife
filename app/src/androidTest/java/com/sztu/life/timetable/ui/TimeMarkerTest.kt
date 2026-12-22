package com.sztu.life.timetable.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.sztu.life.ui.rememberPageColors
import kotlinx.datetime.LocalDate
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import top.yukonga.miuix.kmp.theme.MiuixTheme

class TimeMarkerTest {
    @get:Rule val ui = createComposeRule()

    @Test fun material() = verify(UiMode.Material)
    @Test fun miuix() = verify(UiMode.Miuix)

    private fun verify(mode: UiMode) {
        val date = mutableStateOf(LocalDate.parse("2026-04-13"))
        val minutes = mutableStateOf(30)
        ui.mainClock.autoAdvance = false
        ui.setContent {
            val content = @androidx.compose.runtime.Composable {
                Box(Modifier.size(160.dp, 230.dp).background(Color.White).testTag("grid")) {
                    TimeMarker(date.value, minutes.value, 26.dp, 44.dp, 60.dp,
                        rememberPageColors().copy(primary = Color.Magenta, onPrimary = Color.Black),
                        modifier = Modifier.offset(y = 12.dp))
                }
            }
            CompositionLocalProvider(LocalUiMode provides mode) {
                if (mode == UiMode.Miuix) MiuixTheme { content() } else MaterialTheme { content() }
            }
        }

        fun checkPosition(): Float {
            ui.waitForIdle()
            val pixels = ui.onNodeWithTag("grid").captureToImage().toPixelMap()
            val scale = pixels.width / 160f
            fun centerPx(x: Int): Float {
                val rows = (0 until pixels.height).filter { y ->
                    val pixel = pixels[(x * scale).toInt(), y]
                    // Allow for the partially transparent old-day marker during its fade.
                    pixel.green < .95f && pixel.red > .8f && pixel.blue > .8f
                }
                assertTrue("Missing marker at x=$x", rows.isNotEmpty())
                return (rows.first() + rows.last() + 1) / 2f
            }
            val pill = centerPx(13)
            assertEquals("Monday line and pill centers in pixels", pill, centerPx(29), 1f)
            return pill / scale - 12f
        }
        ui.mainClock.advanceTimeBy(64)
        assertEquals(30f, checkPosition(), 1f)
        minutes.value = 150
        ui.mainClock.advanceTimeBy(160)
        val mid = checkPosition()
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) assertTrue("midpoint: $mid", mid in 31f..149f)
        else assertEquals(150f, mid, 1f)
        minutes.value = 90
        ui.mainClock.advanceTimeBy(600)
        assertEquals(90f, checkPosition(), 1f)
        ui.onNodeWithText("01:30").assertExists()
        date.value = LocalDate.parse("2026-04-14")
        minutes.value = 5
        ui.mainClock.advanceTimeBy(96)
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) assertEquals(90f, checkPosition(), 1f)
        ui.mainClock.advanceTimeBy(500)
        assertEquals(5f, checkPosition(), 1f)
        ui.onNodeWithText("00:05").assertExists()
        minutes.value = 0
        ui.mainClock.advanceTimeBy(600)
        assertEquals(0f, checkPosition(), 1f)
    }
}
