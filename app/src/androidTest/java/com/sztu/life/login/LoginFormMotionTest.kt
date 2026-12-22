package com.sztu.life.login

import android.graphics.Bitmap
import android.graphics.Color
import android.provider.Settings
import android.util.Log
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.sztu.life.session.SessionKind
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * No LoginSession (and therefore no WebView or network) is constructed. The exact dialog
 * used by each login entry point renders only test state and a solid magenta fixture.
 */
class LoginFormMotionTest {
    @get:Rule val compose = createComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private fun s(id: Int) = context.getString(id)
    private fun animationScale() = Settings.Global.getFloat(
        context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
    )

    @Test fun campusInMiuix() = verifyMotion(SessionKind.CAMPUS_CARD, UiMode.Miuix)
    @Test fun timetableInMiuix() = verifyMotion(SessionKind.TIMETABLE, UiMode.Miuix)
    @Test fun campusInMaterial() = verifyMotion(SessionKind.CAMPUS_CARD, UiMode.Material)
    @Test fun timetableInMaterial() = verifyMotion(SessionKind.TIMETABLE, UiMode.Material)

    @Test fun campusReducedMotion() = verifyReducedMotion(SessionKind.CAMPUS_CARD, UiMode.Miuix)
    @Test fun timetableReducedMotion() = verifyReducedMotion(SessionKind.TIMETABLE, UiMode.Material)
    @Test fun timetableMiuixReducedMotion() = verifyReducedMotion(SessionKind.TIMETABLE, UiMode.Miuix)

    private class Fixture(kind: SessionKind) {
        val state = mutableStateOf(LoginFormUiState())
        val username = mutableStateOf("test-fixture-account")
        val password = mutableStateOf("test-fixture-password")
        val captcha = mutableStateOf("")
        val ready = LoginFormUiState(
            loading = false,
            pageReady = true,
            captchaRequired = true,
            rememberedForm = kind == SessionKind.TIMETABLE,
        )
        val tile = Bitmap.createBitmap(190, 80, Bitmap.Config.ARGB_8888)
            .apply { eraseColor(Color.MAGENTA) }.asImageBitmap()
        var retries = 0
        val visible = mutableStateOf(true)
        var exits = 0
    }

    private fun show(kind: SessionKind, mode: UiMode): Fixture {
        val f = Fixture(kind)
        compose.setContent {
            CompositionLocalProvider(LocalUiMode provides mode) {
                val form: @androidx.compose.runtime.Composable () -> Unit = {
                    LoginFormDialog(
                        kind = kind,
                        show = f.visible.value,
                        onDismissFinished = { f.exits++ },
                        state = f.state.value,
                        captchaImage = f.tile.takeIf { f.state.value.captchaRequired },
                        username = f.username.value, onUsernameChange = { f.username.value = it },
                        password = f.password.value, onPasswordChange = { f.password.value = it },
                        captcha = f.captcha.value, onCaptchaChange = { f.captcha.value = it },
                        onDismissRequest = {}, onCancel = {}, onManual = {}, onSubmit = { f.visible.value = false },
                        onRetry = {
                            f.retries++
                            f.captcha.value = ""
                            f.state.value = LoginFormUiState()
                        },
                    )
                }
                when (mode) {
                    UiMode.Miuix -> MiuixTheme { Scaffold { form() } }
                    UiMode.Material -> MaterialTheme { form() }
                }
            }
        }
        return f
    }

    @Test fun campusSubmitExit() = verifyExit(SessionKind.CAMPUS_CARD, UiMode.Miuix)
    @Test fun timetableSubmitExit() = verifyExit(SessionKind.TIMETABLE, UiMode.Material)

    private fun verifyExit(kind: SessionKind, mode: UiMode) {
        val f = show(kind, mode)
        compose.runOnIdle { f.state.value = f.ready.copy(captchaRequired = false) }
        submit().assertIsEnabled().performClick()
        compose.waitForIdle()
        compose.waitUntil(3000) { f.exits > 0 }
        assertEquals(1, f.exits)
        submit().assertDoesNotExist()
    }

    private fun title(kind: SessionKind) = s(
        if (kind == SessionKind.CAMPUS_CARD) R.string.login_form_title_campus
        else R.string.login_form_title_timetable,
    )

    private fun anchors(kind: SessionKind): List<Rect> {
        val titleBounds = compose.onNodeWithText(title(kind), useUnmergedTree = true)
            .fetchSemanticsNode().boundsInWindow
        val inputBounds = compose.onAllNodes(hasSetTextAction(), useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.boundsInWindow }.filterNot { it.isEmpty }.sortedBy { it.top }
        assertTrue("Both account and password fields are present", inputBounds.size >= 2)
        return listOf(titleBounds) + inputBounds.take(2)
    }

    private fun submit() = compose.onNodeWithText(s(R.string.login_form_submit))
    private fun loading() = compose.onNodeWithText(s(R.string.login_form_loading))
    private fun tile() = compose.onNodeWithContentDescription(s(R.string.login_form_captcha_image))

    private fun verifyMotion(kind: SessionKind, mode: UiMode) {
        assumeTrue(animationScale() == 1f)
        val f = show(kind, mode)
        val suffix = "${mode.name}-${kind.name}"
        compose.waitForIdle()
        val baseline = anchors(kind)
        val loadingBottom = submit().fetchSemanticsNode().boundsInWindow.bottom
        fun checkBottom() {
            if (kind == SessionKind.TIMETABLE && mode == UiMode.Miuix) {
                val bottom = submit().fetchSemanticsNode().boundsInWindow.bottom
                Log.i("LoginFormMotion", "Submit bottom: loading=$loadingBottom current=$bottom")
                assertEquals("Loading must not lift the bottom actions", loadingBottom, bottom, 1f)
            }
        }
        loading().assertExists()
        verifyLoadingSpacing(kind, mode, baseline)
        tile().assertDoesNotExist()
        submit().assertIsNotEnabled()
        assertNull(frame("$suffix-loading"))

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { f.state.value = f.ready }
            val middle = intermediateFrame("$suffix-middle", kind)
            checkBottom()
            compose.mainClock.advanceTimeBy(272)
            val end = requireNotNull(frame("$suffix-ready"))
            checkBottom()
            verifyReflow(kind, baseline, middle.second, anchors(kind))
            assertTrue("Challenge travels upwards: ${middle.first} -> $end", middle.first.top - end.top >= 5)
            assertTrue("Challenge fades in: ${middle.first} -> $end", middle.first.maxRed - middle.first.minGreen < end.maxRed - end.minGreen)
            assertTrue("Challenge does not slide sideways: ${middle.first} -> $end", kotlin.math.abs(middle.first.left - end.left) <= 1)
            assertTrue("Once settled, the whole fixture should be visible: $end", end.height >= end.width * 0.39)
            loading().assertDoesNotExist()
            tile().assertExists()
            submit().assertIsNotEnabled()
            Log.i("LoginFormMotion", "$suffix anchor=$baseline; pixels loading=none middle=${middle.first} final=$end")
        } finally {
            compose.mainClock.autoAdvance = true
        }

        val image = tile().fetchSemanticsNode().boundsInWindow
        val manual = compose.onNodeWithText(s(R.string.login_form_manual_login)).fetchSemanticsNode().boundsInWindow
        assertTrue("Captcha follows password", image.top >= anchors(kind).last().bottom)
        assertTrue("Captcha precedes web login", image.bottom <= manual.top)
        val label = hasText(s(R.string.login_form_captcha))
        compose.onNode(hasSetTextAction() and (label or hasAnyDescendant(label)), useUnmergedTree = true)
            .performTextInput("QA")
        submit().assertIsEnabled()
        compose.runOnIdle { f.state.value = f.ready.copy(submitting = true) }
        submit().assertIsNotEnabled()
        compose.onNodeWithText(s(R.string.login_form_submitting)).assertDoesNotExist()
        compose.runOnIdle { f.state.value = LoginFormUiState(loading = false, error = "Synthetic failed page") }
        tile().assertDoesNotExist()
        compose.onNodeWithText(s(R.string.login_form_captcha)).assertDoesNotExist()
        val notice = compose.onNodeWithText("Synthetic failed page", useUnmergedTree = true)
        val link = compose.onNodeWithText(s(R.string.login_form_manual_login))
        assertTrue("Notice is below web login", notice.fetchSemanticsNode().boundsInWindow.top >=
            link.fetchSemanticsNode().boundsInWindow.bottom)
        val panel = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
            .fetchSemanticsNode().boundsInWindow
        val entry = link.fetchSemanticsNode().boundsInWindow
        assertEquals("Notice left matches entry", entry.left, panel.left, 1f)
        assertEquals("Notice right matches entry", entry.right, panel.right, 1f)
        frame("$suffix-error")
        compose.onNodeWithText(s(R.string.login_form_retry)).assertHasClickAction().performClick()
        loading().assertExists()
        assertNull(frame("$suffix-retry-loading"))
        val retryBaseline = anchors(kind)
        assertEquals(baseline, retryBaseline)
        verifyLoadingSpacing(kind, mode, retryBaseline)
        assertEquals(1, f.retries)

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { f.state.value = f.ready }
            val again = intermediateFrame("$suffix-retry-middle", kind)
            compose.mainClock.advanceTimeBy(272)
            val settled = requireNotNull(frame("$suffix-retry-ready"))
            assertTrue("Retry gets a fresh entrance: ${again.first} -> $settled", again.first.top - settled.top >= 5)
            verifyReflow(kind, retryBaseline, again.second, anchors(kind))
        } finally {
            compose.mainClock.autoAdvance = true
        }
        submit().assertIsNotEnabled()
        loading().assertDoesNotExist()
        if (kind == SessionKind.TIMETABLE) {
            // Some pages do not ask for a challenge. The measured-only field must
            // stay absent and the legitimate non-challenge form stays usable.
            compose.runOnIdle { f.state.value = f.ready.copy(captchaRequired = false, rememberedForm = false) }
            tile().assertDoesNotExist()
            compose.onNodeWithText(s(R.string.login_form_captcha)).assertDoesNotExist()
            submit().assertIsEnabled()
            checkBottom()
            val rise = baseline.last().top - anchors(kind).last().top
            val density = context.resources.displayMetrics.density
            assertTrue("A form without a challenge should reclaim the loader space: $rise",
                rise in -40 * density..1f)
        }
    }

    private fun verifyLoadingSpacing(kind: SessionKind, mode: UiMode, anchors: List<Rect>) {
        val hint = loading().fetchSemanticsNode().boundsInWindow
        val manual = compose.onNodeWithText(s(R.string.login_form_manual_login))
            .fetchSemanticsNode().boundsInWindow
        val buttons = submit().fetchSemanticsNode().boundsInWindow
        assertTrue("$kind $mode manual entry below fields", manual.top >= anchors.last().bottom)
        assertTrue("$kind $mode hint follows manual entry", hint.top >= manual.bottom)
        assertTrue("$kind $mode hint precedes actions", hint.bottom <= buttons.top)
    }

    private fun verifyReflow(kind: SessionKind, start: List<Rect>, mid: List<Rect>, end: List<Rect>) {
        if (kind == SessionKind.CAMPUS_CARD) {
            assertEquals(start, mid)
            assertEquals(start, end)
        } else {
            start.indices.forEach { index ->
                val range = start[index].top - end[index].top
                val moved = start[index].top - mid[index].top
                val density = context.resources.displayMetrics.density
                assertTrue("Challenge must expand from a lower loading position: $start -> $end", range in 12 * density..120 * density)
                assertTrue("Top row $index should move up through a real intermediate position: $moved of $range", moved in 1f..(range - 1f))
                assertEquals(start[index].left, end[index].left)
            }
            Log.i("LoginFormMotion", "Timetable reflow account Y=${start[1].top}->${mid[1].top}->${end[1].top}; password Y=${start[2].top}->${mid[2].top}->${end[2].top}")
        }
    }

    private fun verifyReducedMotion(kind: SessionKind, mode: UiMode) {
        assumeTrue(animationScale() == 0f)
        val f = show(kind, mode)
        val suffix = "${mode.name}-${kind.name}-reduced"
        val baseline = anchors(kind)
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { f.state.value = f.ready }
            compose.mainClock.advanceTimeBy(64)
            val first = requireNotNull(frame("$suffix-first"))
            loading().assertDoesNotExist()
            val firstAnchors = anchors(kind)
            if (kind == SessionKind.CAMPUS_CARD) {
                assertEquals(baseline, firstAnchors)
            } else {
                assertTrue(firstAnchors.last().top < baseline.last().top)
            }
            compose.mainClock.advanceTimeBy(256)
            assertEquals(first, frame("$suffix-final"))
            assertEquals(firstAnchors, anchors(kind))
            Log.i("LoginFormMotion", "$suffix no intermediate displacement or opacity at duration 0: $first")
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    private fun intermediateFrame(name: String, kind: SessionKind): Pair<Marker, List<Rect>> {
        compose.mainClock.advanceTimeBy(80)
        // Android Dialog and the Miuix popup attach through different owners.
        // Allow a few extra ticks to get the first visible presented frame.
        repeat(10) {
            frame(name)?.let { return it to anchors(kind) }
            compose.mainClock.advanceTimeByFrame()
        }
        error("No visible challenge in the intermediate frames")
    }

    private data class Marker(
        val left: Int, val top: Int, val right: Int, val bottom: Int, val maxRed: Int, val minGreen: Int,
    ) {
        val width get() = right - left + 1
        val height get() = bottom - top + 1
    }

    private fun frame(name: String): Marker? {
        compose.waitForIdle()
        // The virtual clock drives Compose; the headless Android compositor still needs
        // time to present that exact frozen frame before UiAutomation captures it.
        Thread.sleep(220)
        val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
            .copy(Bitmap.Config.ARGB_8888, false)
        val directory = checkNotNull(context.getExternalFilesDir("login-motion-qa"))
        File(directory, "$name.png").outputStream().use { screenshot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val pixels = IntArray(screenshot.width * screenshot.height)
        screenshot.getPixels(pixels, 0, screenshot.width, 0, 0, screenshot.width, screenshot.height)
        var left = screenshot.width
        var top = screenshot.height
        var right = 0
        var bottom = 0
        var maxRed = 0
        var minGreen = 255
        pixels.forEachIndexed { i, c ->
            val red = Color.red(c)
            val blue = Color.blue(c)
            val green = Color.green(c)
            if (red - green > 48 && blue - green > 48 && kotlin.math.abs(red - blue) < 38) {
                left = minOf(left, i % screenshot.width)
                top = minOf(top, i / screenshot.width)
                right = maxOf(right, i % screenshot.width)
                bottom = maxOf(bottom, i / screenshot.width)
                maxRed = maxOf(maxRed, red)
                minGreen = minOf(minGreen, green)
            }
        }
        return if (top == screenshot.height) null else Marker(left, top, right, bottom, maxRed, minGreen)
    }
}
