package com.sztu.life.campuscard

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.sztu.life.ui.KitTopBarRefreshButton
import org.junit.Rule
import org.junit.Test
import top.yukonga.miuix.kmp.theme.MiuixTheme

class TopBarRefreshButtonTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun simulatedRefreshUsesTheCampusRingSize() {
        val refreshing = mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalUiMode provides UiMode.Miuix) {
                MiuixTheme {
                    KitTopBarRefreshButton(
                        refreshing = refreshing.value,
                        contentDescription = "Refresh test",
                        onRefresh = { refreshing.value = true },
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("Refresh test").performClick()
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate), useUnmergedTree = true)
            .assertWidthIsEqualTo(20.dp)
            .assertHeightIsEqualTo(20.dp)
    }
}
