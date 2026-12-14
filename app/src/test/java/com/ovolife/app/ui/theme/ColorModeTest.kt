package com.ovolife.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorModeTest {
    @Test
    fun amoledIsDarkButNotCountedAsMonet() {
        assertTrue(ColorMode.DARK_AMOLED.isDark)
        assertFalse("AMOLED is an independent dark style, not a Monet variant", ColorMode.DARK_AMOLED.isMonet)
        assertFalse(ColorMode.DARK.isMonet)
        assertTrue(ColorMode.MONET_DARK.isMonet)
        assertTrue(ColorMode.MONET_LIGHT.isMonet)
    }

    @Test
    fun modeMappingsAreConsistent() {
        assertEquals(ColorMode.MONET_DARK.value, ColorMode.DARK.toMonetMode())
        assertEquals(ColorMode.MONET_DARK.value, ColorMode.DARK_AMOLED.toMonetMode())
        assertEquals(ColorMode.DARK.value, ColorMode.MONET_DARK.toNonMonetMode())
        assertEquals(ColorMode.DARK.value, ColorMode.DARK_AMOLED.toNonMonetMode())
    }
}
