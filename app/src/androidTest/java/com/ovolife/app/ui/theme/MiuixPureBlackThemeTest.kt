package com.ovolife.app.ui.theme

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

class MiuixPureBlackThemeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun repeatedPureBlackTogglesRetainTheSameSwitchComposition() {
        val enabled = mutableStateOf(false)
        var mounted = 0
        var removed = 0
        var background = Color.Unspecified
        compose.setContent {
            val settings = AppSettings(
                colorMode = ColorMode.MONET_DARK,
                keyColor = 0xFF406EFF.toInt(),
                paletteStyle = PaletteStyle.TonalSpot,
                colorSpec = ColorSpec.SpecVersion.SPEC_2025,
                miuixPureBlack = enabled.value,
            )
            MiuixTemplateTheme(settings) {
                DisposableEffect(Unit) {
                    mounted++
                    onDispose { removed++ }
                }
                val color = MiuixTheme.colorScheme.background
                SideEffect { background = color }
                SwitchPreference(
                    title = "Pure black background",
                    checked = enabled.value,
                    onCheckedChange = { enabled.value = it },
                )
            }
        }

        val switch = compose.onNodeWithText("Pure black background")
        repeat(3) {
            switch.performClick()
            compose.runOnIdle {
                assertEquals(true, enabled.value)
                assertEquals(Color.Black, background)
                assertEquals(1, mounted)
                assertEquals(0, removed)
            }
            switch.performClick()
            compose.runOnIdle {
                assertEquals(false, enabled.value)
                assertNotEquals(Color.Black, background)
                assertEquals(1, mounted)
                assertEquals(0, removed)
            }
        }
    }
}

