package com.sztu.life.timetable.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.theme.AppSettings
import com.ovolife.app.ui.theme.ColorMode
import com.ovolife.app.ui.theme.LocalColorMode
import com.ovolife.app.ui.theme.LocalEnableBlur
import com.ovolife.app.ui.theme.TemplateTheme
import com.ovolife.app.ui.util.rememberGlassBackdrop
import com.sztu.life.timetable.data.FeaturePreferences
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.timetable.model.WeekRange
import com.sztu.life.ui.rememberPageColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

class TimetableThemeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun retainedTimetableRepaintsInBothDirectionsWithoutBlur() =
        assertRetainedTimetableRepaints(enableBlur = false)

    @Test
    fun retainedTimetableRepaintsInBothDirectionsWithBlur() =
        assertRetainedTimetableRepaints(enableBlur = true)

    private fun assertRetainedTimetableRepaints(enableBlur: Boolean) {
        val mode = mutableStateOf(ColorMode.LIGHT)
        val pureBlack = mutableStateOf(false)
        val selectedPage = mutableStateOf(0)
        val timetable = Timetable(
            courses = listOf(
                Course("synthetic", "Test class", "", "", 1, 1, 2, listOf(WeekRange(1, 3)), 0),
            ),
        )
        compose.setContent {
            val colorMode = mode.value
            val settings = AppSettings(
                colorMode = colorMode,
                keyColor = 0xFF406EFF.toInt(),
                paletteStyle = PaletteStyle.TonalSpot,
                colorSpec = ColorSpec.SpecVersion.SPEC_2025,
                miuixPureBlack = pureBlack.value,
            )
            CompositionLocalProvider(
                LocalUiMode provides UiMode.Miuix,
                LocalColorMode provides colorMode.value,
                LocalEnableBlur provides enableBlur,
            ) {
                TemplateTheme(appSettings = settings) {
                    val backdrop = rememberGlassBackdrop(enableBlur)
                    val pager = rememberPagerState(pageCount = { 2 })
                    LaunchedEffect(selectedPage.value) { pager.scrollToPage(selectedPage.value) }
                    HorizontalPager(
                        state = pager,
                        beyondViewportPageCount = 1,
                        modifier = Modifier.fillMaxSize()
                            .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
                    ) { page ->
                        if (page == 0) {
                            TimetableContent(
                                timetable = timetable,
                                preferences = FeaturePreferences(),
                                colors = rememberPageColors(),
                                onImport = {},
                                onRefresh = {},
                                refreshing = false,
                                contentBottomPadding = 0.dp,
                                modifier = Modifier.testTag("timetable"),
                            )
                        } else {
                            Box(Modifier.fillMaxSize().testTag("settings"))
                        }
                    }
                }
            }
        }

        fun background(): Color {
            // A blank portion of the time-axis gutter, outside the glass header and course cells.
            val pixels = compose.onNodeWithTag("timetable").captureToImage().toPixelMap()
            return pixels[2, pixels.height * 3 / 4]
        }

        fun switchOnSettingsPage(next: ColorMode, black: Boolean = false) {
            compose.runOnIdle { selectedPage.value = 1 }
            compose.onNodeWithTag("settings").assertExists()
            compose.runOnIdle {
                mode.value = next
                pureBlack.value = black
            }
            compose.waitForIdle()
            compose.runOnIdle { selectedPage.value = 0 }
        }

        val light = lightColorScheme().surface
        val dark = darkColorScheme().surface
        assertNotEquals(light, dark)
        assertEquals(light, background())
        switchOnSettingsPage(ColorMode.DARK)
        assertEquals(dark, background())
        switchOnSettingsPage(ColorMode.LIGHT)
        assertEquals(light, background())

        switchOnSettingsPage(ColorMode.MONET_LIGHT)
        val monetLight = background()
        switchOnSettingsPage(ColorMode.MONET_DARK)
        val monetDark = background()
        assertNotEquals(monetLight, monetDark)
        assertNotEquals(Color.Black, monetDark)
        switchOnSettingsPage(ColorMode.MONET_DARK, black = true)
        assertEquals(Color.Black, background())
        switchOnSettingsPage(ColorMode.MONET_LIGHT, black = true)
        assertEquals(monetLight, background())
    }
}
