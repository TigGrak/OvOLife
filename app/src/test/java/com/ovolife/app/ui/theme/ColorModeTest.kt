package com.ovolife.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorModeTest {
    @Test
    fun legacyAmoledValueMigratesToDark() {
        assertEquals(ColorMode.DARK, ColorMode.fromValue(6))
        assertTrue(ColorMode.DARK.isDark)
        assertFalse("AMOLED is no longer a selectable mode", ColorMode.entries.any { it.value == 6 })
        assertFalse(ColorMode.DARK.isMonet)
        assertTrue(ColorMode.MONET_DARK.isMonet)
        assertTrue(ColorMode.MONET_LIGHT.isMonet)
    }

    @Test
    fun modeMappingsAreConsistent() {
        assertEquals(ColorMode.MONET_DARK.value, ColorMode.DARK.toMonetMode())
        assertEquals(ColorMode.DARK.value, ColorMode.MONET_DARK.toNonMonetMode())
        assertEquals(ColorMode.SYSTEM, ColorMode.fromValue(99))
    }
}
