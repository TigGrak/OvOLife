package com.ovolife.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.MaterialDynamicColors
import com.materialkolor.hct.Hct
import com.materialkolor.material3.dynamicColorScheme
import com.materialkolor.scheme.SchemeTonalSpot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PaletteLinkageTest {
    @Test
    fun themePreviewGeneratesLightAndDarkSchemes() {
        val seed = Color(0xFF3B82F6)
        val light = dynamicColorScheme(seed, isDark = false, style = PaletteStyle.TonalSpot)
        val dark = dynamicColorScheme(seed, isDark = true, style = PaletteStyle.TonalSpot)

        assertNotEquals(light.surface, dark.surface)
        assertNotEquals(light.surface, light.onSurface)
        assertNotEquals(dark.surface, dark.onSurface)
    }

    @Test
    fun existingPaletteNamesStillRoundTrip() {
        for (style in supportedPaletteStyles) {
            assertEquals(style, paletteStyleOrDefault(style.name))
        }
        assertEquals(PaletteStyle.TonalSpot, paletteStyleOrDefault("unrecognized"))
    }

    @Test
    fun cmfIsRestoredInMiuixWithoutChangingMaterialPaletteFallback() {
        val cmf = miuixPaletteStyles.single { it is PaletteStyle.Cmf }
        assertEquals(cmf, paletteStyleOrDefault(cmf.name, allowCmf = true))
        assertEquals(PaletteStyle.TonalSpot, paletteStyleOrDefault(cmf.name))
    }

    @Test
    fun leavingFollowSystemKeepsTheCurrentlyDisplayedColors() {
        assertEquals(ColorMode.SYSTEM, themeModeForFollowSystem(followSystem = true, darkColors = true))
        assertEquals(ColorMode.DARK, themeModeForFollowSystem(followSystem = false, darkColors = true))
        assertEquals(ColorMode.LIGHT, themeModeForFollowSystem(followSystem = false, darkColors = false))
        assertEquals(true, ColorMode.MONET_SYSTEM.usesDarkColors(systemDark = true))
        assertEquals(false, ColorMode.MONET_SYSTEM.usesDarkColors(systemDark = false))
    }

    @Test
    fun widgetTonalSpotProducesOpaqueReadableTextInBothModes() {
        val seed = Hct.fromInt(0xFF3B82F6.toInt())
        val colors = MaterialDynamicColors()
        val light = SchemeTonalSpot(seed, false, 0.0)
        val dark = SchemeTonalSpot(seed, true, 0.0)
        val lightText = colors.onSurface.getArgb(light)
        val darkText = colors.onSurface.getArgb(dark)

        assertEquals(0xFF, lightText ushr 24)
        assertEquals(0xFF, darkText ushr 24)
        assertNotEquals(lightText, darkText)
    }
}
