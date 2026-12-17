package com.sztu.life.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.sztu.life.ui.KitTopBarIconButton
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import top.yukonga.miuix.kmp.theme.MiuixTheme

class TimetableToolbarFeedbackTest {
    @get:Rule
    val compose = createComposeRule()

    @Test fun glassLightPressStaysInsideCircle() = assertRoundFeedback(UiMode.Miuix)
    @Test fun materialLightPressStaysInsideCircle() = assertRoundFeedback(UiMode.Material)

    private fun assertRoundFeedback(mode: UiMode) {
        var clicks = 0
        compose.setContent {
            CompositionLocalProvider(LocalUiMode provides mode) {
                MaterialTheme {
                    MiuixTheme {
                        Box(
                            Modifier.size(100.dp).testTag("light-toolbar").background(Color.White),
                            contentAlignment = Alignment.Center,
                        ) {
                            KitTopBarIconButton(
                                icon = Icons.Rounded.Refresh,
                                contentDescription = "Refresh timetable",
                                onClick = { clicks++ },
                                glass = true,
                                roundFeedback = true,
                            )
                        }
                    }
                }
            }
        }

        val button = compose.onNodeWithContentDescription("Refresh timetable")
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        val radius = button.fetchSemanticsNode().boundsInRoot.width / 2f
        val toolbar = compose.onNodeWithTag("light-toolbar")
        val before = toolbar.captureToImage().toPixelMap()
        button.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(220)
        val pressed = toolbar.captureToImage().toPixelMap()
        var changedInside = 0
        var changedOutside = 0
        for (y in 0 until before.height) {
            for (x in 0 until before.width) {
                if (before[x, y] == pressed[x, y]) continue
                val distance = hypot(x + 0.5f - before.width / 2f, y + 0.5f - before.height / 2f)
                if (distance < radius - 2f) changedInside++
                if (distance > radius + 2f) changedOutside++
            }
        }
        button.performTouchInput { up() }
        compose.runOnIdle { assertEquals(1, clicks) }
        assertTrue("No visible press feedback inside the circle", changedInside > 20)
        assertEquals("Press feedback escaped the circle", 0, changedOutside)
    }
}