package com.sztu.life.campuscard

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TopAppBarState
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme

class CampusCardScrollTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var barState: TopAppBarState

    @Test
    fun returningToTopReexpandsTheCampusTitle() {
        setCampusContent(height = 760.dp)
        val body = compose.onNodeWithTag("campus-scroll")
        compose.runOnIdle { assertEquals(0f, barState.collapsedFraction, 0.01f) }

        body.performTouchInput { swipeUp() }
        compose.runOnIdle { assertTrue(barState.collapsedFraction > 0.9f) }

        repeat(4) { body.performTouchInput { swipeDown() } }
        compose.runOnIdle {
            assertEquals(0f, barState.collapsedFraction, 0.01f)
            assertEquals(0f, barState.contentOffset, 0.01f)
        }
    }

    @Test
    fun shortContentCanStillCollapseAndReexpandTheTitle() {
        setCampusContent(height = 40.dp)
        val body = compose.onNodeWithTag("campus-scroll")
        body.performTouchInput { swipeUp() }
        compose.runOnIdle { assertTrue(barState.collapsedFraction > 0.9f) }
        body.performTouchInput { swipeDown() }
        compose.runOnIdle { assertEquals(0f, barState.collapsedFraction, 0.01f) }
    }

    private fun setCampusContent(height: Dp) {
        compose.setContent {
            MiuixTheme {
                val behavior = MiuixScrollBehavior()
                barState = behavior.state
                Scaffold(topBar = { GlassTopAppBar(title = "Campus card", scrollBehavior = behavior) }) {
                    CampusCardScrollColumn(
                        scrollBehavior = behavior,
                        modifier = Modifier.fillMaxWidth().height(300.dp).testTag("campus-scroll"),
                        contentPadding = it,
                    ) {
                        Spacer(Modifier.height(height))
                    }
                }
            }
        }
    }
}

