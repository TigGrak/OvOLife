package com.sztu.life.timetable.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.ovolife.app.R
import com.ovolife.app.templateApp
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.theme.LocalEnableBlur
import com.ovolife.app.ui.theme.LocalEnableFloatingBottomBar
import com.sztu.life.timetable.data.FeaturePreferences
import com.sztu.life.timetable.domain.WeekMath
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.timetable.model.WeekRange
import com.sztu.life.ui.rememberPageColors
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.datetime.toJavaLocalDate
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import top.yukonga.miuix.kmp.theme.MiuixTheme

class TimetableEdgeHapticTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = CopyOnWriteArrayList<HapticFeedbackType>()
    private var previousAutoCenter = false
    private val verticalAxis = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    @Before
    fun suppressOnlyTheInitialProgrammaticCenteringInTheTestFixture() {
        previousAutoCenter = templateApp.services.timetableAutoCentered
        templateApp.services.timetableAutoCentered = true
    }

    @After
    fun restoreTheTestProcessFlag() {
        templateApp.services.timetableAutoCentered = previousAutoCenter
    }

    @Test
    fun miuixGridFlingVibratesOnceAtEachEdgeNotAgainWhileStillAtTheEdge() {
        openTimetable()
        flingToEdge(top = false)
        assertHaptics(1)
        swipeEdge(top = false, duration = 100)
        assertAtEdge(top = false)
        assertHaptics(1)

        flingToEdge(top = true)
        assertHaptics(2)
        swipeEdge(top = true, duration = 100)
        assertAtEdge(top = true)
        assertHaptics(2)
    }

    @Test
    fun slowDragToExactEdgeDoesNotVibrate() {
        openTimetable()
        scrollToOffset(80f)
        body().performTouchInput {
            val start = Offset(center.x, height * 0.49f)
            down(start)
            repeat(10) { frame ->
                moveTo(start + Offset(0f, height * 0.22f * (frame + 1) / 10f), delayMillis = 55)
            }
            advanceEventTime(240)
            up()
        }
        assertAtEdge(top = true)
        assertHaptics(0)
    }

    @Test
    fun horizontalWeekPageAndEmptyWeekHaveNoEdgeHaptic() {
        openTimetable()
        body().performTouchInput { swipe(Offset(width * 0.83f, center.y), Offset(width * 0.14f, center.y), 130) }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.onNodeWithText(context.getString(R.string.timetable_week_number, 2)).assertExists()
        assertHaptics(0)
        flingToEdge(top = false)
        assertHaptics(0)
    }

    @Test
    fun materialKeepsItsExistingHapticBehaviorAndCanReachBothEdges() {
        openTimetable(mode = UiMode.Material)
        flingToEdge(top = false)
        flingToEdge(top = true)
        assertHaptics(0)
    }

    @Test
    fun noTimetableDoesNotExposeAScrollGridOrVibrate() {
        openTimetable(empty = true)
        assertTrue(compose.onAllNodes(verticalAxis, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        swipeEdge(top = false, duration = 100)
        swipeEdge(top = true, duration = 100)
        assertHaptics(0)
    }

    private fun openTimetable(mode: UiMode = UiMode.Miuix, empty: Boolean = false) {
        val today = WeekMath.today().toJavaLocalDate()
        val firstMonday = today.minusDays((today.dayOfWeek.value - 1).toLong()).toString()
        val timetable = Timetable(
            firstMonday = firstMonday,
            // Weeks 1 and 3 contain one local test course; week 2 is intentionally blank.
            courses = if (empty) emptyList() else listOf(
                Course("fixture", "Synthetic class", "", "", 1, 1, 2, listOf(WeekRange(1, 1), WeekRange(3, 3)), 0),
            ),
        )
        val recorder = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                events += hapticFeedbackType
            }
        }
        compose.setContent {
            CompositionLocalProvider(
                LocalUiMode provides mode,
                LocalHapticFeedback provides recorder,
                LocalEnableBlur provides false,
                LocalEnableFloatingBottomBar provides false,
            ) {
                MaterialTheme {
                    MiuixTheme {
                        TimetableContent(
                            timetable = timetable,
                            preferences = FeaturePreferences(),
                            colors = rememberPageColors(),
                            onImport = {},
                            onRefresh = {},
                            refreshing = false,
                            contentBottomPadding = 0.dp,
                            modifier = Modifier.fillMaxSize().testTag("timetable-body"),
                        )
                    }
                }
            }
        }
    }

    private fun body() = compose.onNodeWithTag("timetable-body")

    private fun grid() = compose.onAllNodes(verticalAxis, useUnmergedTree = true)
        .let { matches ->
            val visible = matches.fetchSemanticsNodes().withIndex()
                .maxBy { it.value.boundsInRoot.width }
            matches[visible.index]
        }

    private fun axis(): ScrollAxisRange =
        grid().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]

    private fun scrollToOffset(target: Float) {
        val scroll = axis()
        val delta = compose.runOnIdle { target - scroll.value() }
        grid().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, delta) }
        compose.waitUntil(5_000) { abs(scroll.value() - target) < 2f }
    }

    private fun flingToEdge(top: Boolean) {
        val scroll = axis()
        val max = compose.runOnIdle { scroll.maxValue() }
        val gestureDistance = body().fetchSemanticsNode().boundsInRoot.height * 0.24f
        // Leave actual travel to consume after pointer-up, then residual speed at the edge.
        val gap = (gestureDistance + 135f).coerceAtMost(max * 0.85f)
        assertTrue("Fixture must leave positive fling travel after the drag: max=$max gap=$gap", gap > gestureDistance)
        scrollToOffset(if (top) gap else max - gap)
        swipeEdge(top, duration = 95)
        assertAtEdge(top)
    }

    private fun assertAtEdge(top: Boolean) {
        val range = axis()
        compose.waitUntil(5_000) {
            abs(range.value() - if (top) 0f else range.maxValue()) <= 1f
        }
        compose.waitForIdle()
    }

    private fun swipeEdge(top: Boolean, duration: Long) {
        body().performTouchInput {
            val upper = Offset(center.x, height * 0.46f)
            val lower = Offset(center.x, height * 0.70f)
            swipe(if (top) upper else lower, if (top) lower else upper, duration)
        }
    }

    private fun assertHaptics(count: Int) {
        compose.runOnIdle { assertEquals(List(count) { HapticFeedbackType.TextHandleMove }, events.toList()) }
    }
}