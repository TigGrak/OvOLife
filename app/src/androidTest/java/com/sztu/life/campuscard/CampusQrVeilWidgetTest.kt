package com.sztu.life.campuscard

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.widgetPageOnEntry
import com.sztu.life.widget.TodayTimetableWidgetProvider
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Real widget intent, real production card and toolbar; network, clock and both codes are fixtures. */
class CampusQrVeilWidgetTest {
    @get:Rule val ui = createComposeRule()

    @Test fun materialWidgetRefresh() = verify(UiMode.Material, false)
    @Test fun miuixWidgetRefresh() = verify(UiMode.Miuix, false)
    @Test fun expiredFailureNeverRevealsOldCode() = verify(UiMode.Material, true)

    private fun verify(mode: UiMode, fail: Boolean) {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = TodayTimetableWidgetProvider.campusCardWidgetIntent(ctx)
        val desc = ctx.getString(R.string.campus_code_content_description)
        val action = ctx.getString(R.string.action_refresh)
        val clock = AtomicLong(10_000L)
        val calls = AtomicInteger()
        val gate = CompletableDeferred<Unit>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val card = CampusCardController(scope, { true }, {
            val n = calls.incrementAndGet()
            if (n == 2) { gate.await(); if (fail) throw IOException("synthetic") }
            CampusCardSnapshot("fixture", qrPayload = "offline-fixture-" + n)
        }, {}, clock::get, {})
        try {
            ui.setContent {
                CompositionLocalProvider(LocalUiMode provides mode) {
                    when (mode) {
                        UiMode.Material -> MaterialTheme { CampusCardPager(card, 0, true, 0.dp) }
                        UiMode.Miuix -> MiuixTheme { CampusCardPager(card, 0, true, 0.dp) }
                    }
                }
            }
            fun hasDesc() = ui.onAllNodesWithContentDescription(desc).fetchSemanticsNodes().isNotEmpty()
            ui.waitUntil(12_000) { hasDesc() }
            val bounds = ui.onNodeWithContentDescription(desc).fetchSemanticsNode().boundsInRoot
            fun scan(): String? {
                val root = ui.onRoot().captureToImage().asAndroidBitmap()
                val pixels = if (root.config == Bitmap.Config.HARDWARE) root.copy(Bitmap.Config.ARGB_8888, false) else root
                val x = bounds.left.toInt().coerceIn(0, pixels.width - 1)
                val y = bounds.top.toInt().coerceIn(0, pixels.height - 1)
                val w = bounds.width.toInt().coerceIn(1, pixels.width - x)
                val h = bounds.height.toInt().coerceIn(1, pixels.height - y)
                val colors = IntArray(w * h)
                pixels.getPixels(colors, 0, w, x, y, w, h)
                return runCatching { MultiFormatReader().decode(BinaryBitmap(
                    HybridBinarizer(RGBLuminanceSource(w, h, colors))),
                    mapOf(DecodeHintType.TRY_HARDER to true)).text }.getOrNull()
            }
            assertEquals("offline-fixture-1", scan())
            ui.runOnIdle {
                clock.addAndGet(60_000)
                widgetPageOnEntry(intent, card)
                card.onAppResumed()
                card.onCardVisible()
            }
            val ring = hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)
            ui.onNode(ring, useUnmergedTree = true).assertWidthIsEqualTo(20.dp).assertHeightIsEqualTo(20.dp)
            ui.onNodeWithContentDescription(desc).assertDoesNotExist()
            assertNull("a scanner read the covered old code", scan())
            assertEquals(2, calls.get())
            gate.complete(Unit)
            if (fail) {
                ui.waitUntil(10_000) { !(card.state.value as CampusCardState.Ready).data.refreshing }
                ui.onNodeWithContentDescription(action).assertExists()
                ui.onNodeWithContentDescription(desc).assertDoesNotExist()
                assertNull(scan())
            } else {
                ui.waitUntil(10_000) { hasDesc() }
                ui.onNodeWithContentDescription(action).assertExists()
                assertEquals("offline-fixture-2", scan())
            }
            assertEquals(2, calls.get())
        } finally { scope.cancel() }
    }
}
