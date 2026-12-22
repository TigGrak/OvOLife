package com.sztu.life.campuscard

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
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

    @Test fun miuixLoginProgress() = verifyFirstLogin(UiMode.Miuix)
    @Test fun materialLoginProgress() = verifyFirstLogin(UiMode.Material)

    private fun verifyFirstLogin(mode: UiMode) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val gate = CompletableDeferred<Unit>()
        var signedIn = false
        val controller = CampusCardController(scope, { signedIn }, {
            gate.await()
            CampusCardSnapshot("fixture", qrPayload = "first-login")
        }, {}, { 10_000L }, {})
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val progress = hasProgressBarRangeInfo(androidx.compose.ui.semantics.ProgressBarRangeInfo.Indeterminate)
        val code = ctx.getString(R.string.campus_code_content_description)
        try {
            ui.setContent {
                CompositionLocalProvider(LocalUiMode provides mode) {
                    val content = @androidx.compose.runtime.Composable { CampusCardPager(controller, 0, true, 0.dp) }
                    if (mode == UiMode.Miuix) MiuixTheme { content() } else MaterialTheme { content() }
                }
            }
            ui.onNodeWithText(ctx.getString(R.string.campus_login_action)).assertIsDisplayed()
            ui.runOnIdle {
                signedIn = true
                controller.onLoginSuccess()
                assertEquals(CampusCardState.Loading, controller.state.value)
            }
            ui.mainClock.advanceTimeBy(600)
            ui.onAllNodes(progress).onFirst().assertIsDisplayed()
            ui.onNodeWithText(ctx.getString(R.string.campus_loading_title)).assertDoesNotExist()
            ui.onNodeWithContentDescription(code).assertDoesNotExist()
            gate.complete(Unit)
            ui.waitUntil(5000) { ui.onAllNodesWithContentDescription(code).fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithContentDescription(code).assertIsDisplayed()
            ui.onAllNodes(progress).assertCountEquals(0)
        } finally { scope.cancel() }
    }

    @Test fun materialWidgetRefresh() = verify(UiMode.Material, false)
    @Test fun miuixWidgetRefresh() = verify(UiMode.Miuix, false)
    @Test fun expiredFailureNeverRevealsOldCode() = verify(UiMode.Material, true)

    @Test fun materialPullRefresh() = verify(UiMode.Material, false, manual = true)
    @Test fun miuixPullRefresh() = verify(UiMode.Miuix, false, manual = true)

    @Test fun emptyPageAlignmentMiuix() = verifyAlignment(UiMode.Miuix)
    @Test fun emptyPageAlignmentMaterial() = verifyAlignment(UiMode.Material)

    private fun verifyAlignment(mode: UiMode) {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val card = CampusCardController(scope, { false }, { error("No network") }, {}, { 0L }, {})
        val campus = androidx.compose.runtime.mutableStateOf(false)
        try {
            ui.setContent {
                CompositionLocalProvider(LocalUiMode provides mode) {
                    val page: @androidx.compose.runtime.Composable () -> Unit = {
                        if (campus.value) CampusCardPager(card, 0, true, 80.dp)
                        else com.sztu.life.timetable.ui.EmptyTimetablePage(
                            false, com.sztu.life.ui.rememberPageColors(), {}, 80.dp,
                        )
                    }
                    if (mode == UiMode.Material) MaterialTheme { page() } else MiuixTheme { page() }
                }
            }
            fun center(id: Int) = ui.onNodeWithText(ctx.getString(id)).fetchSemanticsNode().boundsInRoot.center.y
            val title = center(R.string.timetable_empty_title)
            val action = center(R.string.timetable_empty_action)
            ui.runOnIdle { campus.value = true }
            assertEquals("Title center", title, center(R.string.campus_logged_out_title), 1f)
            assertEquals("Action center", action, center(R.string.campus_login_action), 1f)
        } finally { scope.cancel() }
    }

    @Test fun miuixFailureActionsHaveEqualSpacing() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val card = CampusCardController(scope, { true }, { throw IOException("synthetic") }, {}, { 10_000L }, {})
        try {
            ui.setContent {
                CompositionLocalProvider(LocalUiMode provides UiMode.Miuix) {
                    MiuixTheme { CampusCardPager(card, 0, true, 0.dp) }
                }
            }
            val labels = listOf(R.string.campus_open_web_action, R.string.wallet_title, R.string.campus_relogin_action)
                .map { ctx.getString(it) }
            ui.waitUntil(4000) { ui.onAllNodesWithText(labels.first()).fetchSemanticsNodes().isNotEmpty() }
            val buttons = labels.map {
                ui.onNodeWithText(it).assertHasClickAction().assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            }
            val gaps = buttons.zipWithNext { a, b ->
                assertEquals(a.width, b.width, 1f)
                b.top - a.bottom
            }
            org.junit.Assert.assertTrue(gaps.first() > 0f)
            assertEquals(gaps.first(), gaps.last(), 1f)
        } finally { scope.cancel() }
    }

    @Test fun materialScrollBackBeforeRefresh() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val count = AtomicInteger()
        val card = CampusCardController(scope, { true }, {
            count.incrementAndGet()
            CampusCardSnapshot("fixture", qrPayload = "scroll-fixture")
        }, {}, { 10_000L }, {})
        try {
            ui.setContent {
                CompositionLocalProvider(LocalUiMode provides UiMode.Material) {
                    MaterialTheme { CampusCardPager(card, 0, true, 0.dp) }
                }
            }
            val desc = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.campus_code_content_description)
            ui.waitUntil(10_000) { ui.onAllNodesWithContentDescription(desc).fetchSemanticsNodes().isNotEmpty() }
            val qr = ui.onNodeWithContentDescription(desc)
            fun top() = qr.fetchSemanticsNode().boundsInRoot.top
            val expanded = top()
            qr.performTouchInput { swipeUp() }
            ui.waitForIdle()
            val collapsed = top()
            assertTrue("App bar did not collapse: $expanded -> $collapsed", collapsed < expanded)
            qr.performTouchInput { swipeDown(startY = height * .2f, endY = height * .59f, durationMillis = 450) }
            ui.waitForIdle()
            assertEquals("Downward drag should expand the app bar first", expanded, top(), 3f)
            assertEquals(1, count.get())
        } finally { scope.cancel() }
    }

    private fun verify(mode: UiMode, fail: Boolean, manual: Boolean = false) {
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
            ui.onNodeWithContentDescription(ctx.getString(R.string.campus_logout_confirm)).assertDoesNotExist()
            val hint = ctx.getString(R.string.campus_auto_refreshing)
            ui.onNodeWithContentDescription(action).assertDoesNotExist()
            if (manual) {
                // Start inside the QR area, below the overlaid expanding toolbar.
                ui.onNodeWithContentDescription(desc).performTouchInput { swipeDown() }
                ui.waitUntil(5000) { calls.get() == 2 }
                ui.onNodeWithText(hint).assertDoesNotExist()
            } else {
                ui.runOnIdle {
                    clock.addAndGet(60_000)
                    widgetPageOnEntry(intent, card)
                    card.onAppResumed()
                    card.onCardVisible()
                }
                ui.onNodeWithText(hint).assertIsDisplayed()
            }
            ui.onNodeWithContentDescription(desc).assertDoesNotExist()
            assertNull("a scanner read the covered old code", scan())
            assertEquals(2, calls.get())
            gate.complete(Unit)
            if (fail) {
                ui.waitUntil(10_000) { !(card.state.value as CampusCardState.Ready).data.refreshing }
                ui.onNodeWithText(hint).assertDoesNotExist()
                ui.onNodeWithContentDescription(desc).assertDoesNotExist()
                assertNull(scan())
            } else {
                ui.waitUntil(10_000) { hasDesc() }
                ui.onNodeWithText(hint).assertDoesNotExist()
                assertEquals("offline-fixture-2", scan())
            }
            assertEquals(2, calls.get())
        } finally { scope.cancel() }
    }
}
