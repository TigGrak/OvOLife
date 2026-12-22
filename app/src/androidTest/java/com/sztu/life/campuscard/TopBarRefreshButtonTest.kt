package com.sztu.life.campuscard

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.sztu.life.timetable.ui.RefreshProgress
import org.junit.Rule
import org.junit.Test
import top.yukonga.miuix.kmp.theme.MiuixTheme

class TopBarRefreshButtonTest {
    @get:Rule val compose = createComposeRule()

    @Test fun miuix() = verify(UiMode.Miuix)
    @Test fun material() = verify(UiMode.Material)

    private fun verify(mode: UiMode) {
        val refreshing = mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalUiMode provides mode) {
                if (mode == UiMode.Miuix) MiuixTheme { RefreshProgress(refreshing.value) }
                else MaterialTheme { RefreshProgress(refreshing.value) }
            }
        }
        val progress = hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)
        compose.onAllNodes(progress).assertCountEquals(0)
        refreshing.value = true
        compose.mainClock.advanceTimeBy(96)
        compose.onAllNodes(progress).assertCountEquals(0)
        compose.mainClock.advanceTimeBy(800)
        compose.onAllNodes(progress).onFirst().assertIsDisplayed()
        refreshing.value = false
        compose.mainClock.advanceTimeBy(64)
        compose.onAllNodes(progress).onFirst().assertExists()
        refreshing.value = true
        compose.mainClock.advanceTimeBy(800)
        compose.onAllNodes(progress).onFirst().assertIsDisplayed()
        refreshing.value = false
        compose.mainClock.advanceTimeBy(1000)
        compose.onAllNodes(progress).assertCountEquals(0)
    }
}
