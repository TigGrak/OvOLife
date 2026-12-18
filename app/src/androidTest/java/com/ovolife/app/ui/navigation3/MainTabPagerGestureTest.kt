package com.ovolife.app.ui.navigation3

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import com.ovolife.app.ui.component.bottombar.rememberMainPagerState
import com.sztu.life.timetable.ui.SettleIdleWeekPager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

class MainTabPagerGestureTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var tabs: PagerState
    private lateinit var weeks: PagerState
    private var intercepted = 0
    private lateinit var tapTimetable: () -> Unit
    private val mode = mutableStateOf(MainPagerGestureMode.Native)

    @Test
    fun changingModeChangesTheActualTouchRecognizer() {
        setPages(initialTab = 1)
        val pager = compose.onNodeWithTag("tabs")
        pager.performTouchInput {
            swipe(Offset(width * .8f, centerY), Offset(width * .2f, centerY), durationMillis = 180)
        }
        compose.runOnIdle {
            assertEquals(2, tabs.settledPage)
            assertEquals(0, intercepted)
            mode.value = MainPagerGestureMode.CrossAxis
        }
        pager.performTouchInput {
            swipe(Offset(width * .2f, centerY), Offset(width * .8f, centerY), durationMillis = 180)
        }
        compose.runOnIdle {
            assertEquals(1, tabs.settledPage)
            assertTrue("Cross-axis recognizer did not receive the swipe", intercepted > 0)
        }
        pager.performSemanticsAction(SemanticsActions.PageRight)
        compose.runOnIdle { assertEquals(2, tabs.settledPage) }
        pager.performTouchInput { swipeUp() }
        compose.runOnIdle { assertEquals(2, tabs.settledPage) }
    }

    @Test
    fun swipeIntoTimetableCompletesThenOnlyWeeksSwipe() {
        mode.value = MainPagerGestureMode.CrossAxis
        setPages(initialTab = 1)
        compose.onNodeWithTag("tabs").performTouchInput { swipeRight() }
        compose.waitUntil(timeoutMillis = 5_000) {
            tabs.settledPage == TIMETABLE_TAB && abs(tabs.currentPageOffsetFraction) < 0.001f
        }
        val interceptedBeforeWeekSwipe = compose.runOnIdle { intercepted }
        compose.onNodeWithTag("weeks").performTouchInput { swipeLeft() }
        compose.runOnIdle {
            assertEquals(TIMETABLE_TAB, tabs.settledPage)
            assertEquals(1, weeks.settledPage)
            assertEquals(interceptedBeforeWeekSwipe, intercepted)
        }
    }

    @Test
    fun timetableTapSharesTheNormalPagerSpringFromCampusCard() = timetableTapUsesPagerSpring(1)

    @Test
    fun timetableTapSharesTheNormalPagerSpringFromSettings() = timetableTapUsesPagerSpring(2)

    @Test fun immediateWeekSwipeFromSettings() = swipeDuringReturn(2, MainPagerGestureMode.CrossAxis)
    @Test fun immediateWeekSwipeFromCampus() = swipeDuringReturn(1, MainPagerGestureMode.CrossAxis)
    @Test fun nativeImmediateWeekSwipeFromSettings() = swipeDuringReturn(2, MainPagerGestureMode.Native)
    @Test fun nativeImmediateWeekSwipeFromCampus() = swipeDuringReturn(1, MainPagerGestureMode.Native)

    @Test
    fun interruptedWeekScrollSettlesWithoutAnotherTouch() {
        setPages(TIMETABLE_TAB)
        for (offset in listOf(.48f, -.48f)) {
            compose.runOnIdle { weeks.requestScrollToPage(1, offset) }
            compose.mainClock.advanceTimeBy(1200)
            compose.runOnIdle {
                assertEquals(1, weeks.settledPage)
                assertEquals(0f, weeks.currentPageOffsetFraction, .001f)
            }
        }
    }

    private fun swipeDuringReturn(source: Int, gestureMode: MainPagerGestureMode) {
        mode.value = gestureMode
        setPages(source)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { tapTimetable() }
            compose.mainClock.advanceTimeUntil(timeoutMillis = 2000) {
                tabs.currentPage == TIMETABLE_TAB && abs(tabs.currentPageOffsetFraction) < .28f
            }
            compose.runOnIdle { assertTrue("Return must still be running", tabs.isScrollInProgress) }
            compose.onNodeWithTag("tabs").performTouchInput {
                swipe(Offset(width * .63f, centerY), Offset(width * .08f, centerY), durationMillis = 150)
            }
            compose.mainClock.advanceTimeBy(2000)
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.runOnIdle {
            assertEquals("Wrong main tab", TIMETABLE_TAB, tabs.currentPage)
            assertEquals("Main tab left between pages", 0f, tabs.currentPageOffsetFraction, .001f)
            assertEquals("Week left between pages", 0f, weeks.currentPageOffsetFraction, .001f)
            assertEquals("First swipe must turn the week", 1, weeks.settledPage)
        }
    }

    private fun timetableTapUsesPagerSpring(source: Int) {
        setPages(initialTab = source)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { tapTimetable() }
            repeat(5) { compose.mainClock.advanceTimeByFrame() }
            compose.runOnIdle {
                assertTrue("Expected the top-level pager to still be animating", tabs.isScrollInProgress)
                assertTrue("Expected a real pager offset, not a draw-only effect", abs(tabs.currentPageOffsetFraction) > 0.001f)
                assertEquals(source, tabs.settledPage)
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.runOnIdle { assertEquals(TIMETABLE_TAB, tabs.settledPage) }
        compose.onNodeWithTag("weeks").performTouchInput { swipeLeft() }
        compose.runOnIdle {
            assertEquals(TIMETABLE_TAB, tabs.settledPage)
            assertEquals(1, weeks.settledPage)
        }
    }

    private fun setPages(initialTab: Int) {
        compose.setContent {
            val tabPager = rememberPagerState(initialPage = initialTab, pageCount = { 3 })
            val navigation = rememberMainPagerState(tabPager)
            SideEffect {
                tabs = tabPager
                tapTimetable = { navigation.animateToPage(TIMETABLE_TAB) }
            }
            MainTabPager(
                navigation = navigation,
                mode = mode.value,
                beyondViewportPageCount = 2,
                modifier = Modifier.fillMaxSize().testTag("tabs"),
                onGestureIntercepted = { intercepted++ },
            ) { page ->
                if (page == TIMETABLE_TAB) {
                    val weekPager = rememberPagerState(pageCount = { 3 })
                    SettleIdleWeekPager(weekPager)
                    SideEffect { weeks = weekPager }
                    HorizontalPager(
                        state = weekPager,
                        modifier = Modifier.fillMaxSize().testTag("weeks"),
                    ) { week -> Box(Modifier.fillMaxSize()) { Text("Week " + (week + 1)) } }
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(100) { item -> Text("Page $page / row $item") }
                    }
                }
            }
        }
    }
}
