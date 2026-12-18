package com.ovolife.app.ui.navigation3

import androidx.annotation.StringRes
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerScope
import com.ovolife.app.ui.component.bottombar.MainPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import com.ovolife.app.R
import top.yukonga.miuix.kmp.utils.PagerGestureNestedScrollConnection
import top.yukonga.miuix.kmp.utils.PagerInterceptionMode
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.pagerGestureOverride
import kotlin.math.abs

internal enum class MainPagerGestureMode(
    val storedValue: Int,
    @StringRes val label: Int,
    val interception: PagerInterceptionMode,
) {
    Native(0, R.string.settings_pager_gesture_native, PagerInterceptionMode.Native),
    CrossAxis(1, R.string.settings_pager_gesture_cross_axis, PagerInterceptionMode.CrossAxis);

    companion object {
        // Legacy value 2 ("iOS-like") never had custom behavior. Keep its previous native behavior.
        fun fromStored(value: Int): MainPagerGestureMode = if (value == CrossAxis.storedValue) CrossAxis else Native
    }
}

internal const val TIMETABLE_TAB = 0
private val TimetableTabScrollConnection = object : NestedScrollConnection {}

@Composable
internal fun MainTabPager(
    navigation: MainPagerState,
    mode: MainPagerGestureMode,
    beyondViewportPageCount: Int,
    modifier: Modifier = Modifier,
    onGestureIntercepted: (() -> Unit)? = null,
    pageContent: @Composable PagerScope.(Int) -> Unit,
) {
    val state = navigation.pagerState
    // A tab tap uses a separate spring owned by MainPagerState. Give the week
    // pager the whole next gesture, including DOWN during that spring. A swipe
    // from another tab, however, still needs its recognizer until it settles.
    val timetableOwnsGestures by remember(navigation) {
        derivedStateOf {
            if (navigation.isNavigating) navigation.selectedPage == TIMETABLE_TAB
            else state.settledPage == TIMETABLE_TAB && !state.isScrollInProgress &&
                abs(state.currentPageOffsetFraction) < 0.001f
        }
    }
    val crossAxis = mode == MainPagerGestureMode.CrossAxis
    val flingBehavior = PagerDefaults.flingBehavior(
        state = state,
        snapAnimationSpec = PagerNavigationSpringSpec,
    )
    HorizontalPager(
        modifier = modifier.pagerGestureOverride(
            pagerState = state,
            flingBehavior = flingBehavior,
            mode = mode.interception,
            enabled = !timetableOwnsGestures,
            onTriggered = onGestureIntercepted,
        ),
        state = state,
        beyondViewportPageCount = beyondViewportPageCount,
        overscrollEffect = null,
        userScrollEnabled = !timetableOwnsGestures && !crossAxis,
        pageNestedScrollConnection = when {
            timetableOwnsGestures -> TimetableTabScrollConnection
            crossAxis -> PagerGestureNestedScrollConnection
            else -> PagerDefaults.pageNestedScrollConnection(state, Orientation.Horizontal)
        },
        flingBehavior = flingBehavior,
        pageContent = pageContent,
    )
}
