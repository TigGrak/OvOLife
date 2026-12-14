package com.ovolife.app.ui.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorTest {

    @Test
    fun comparesNumericSegments() {
        assertTrue(VersionComparator.compare("0.11.6", "0.11.5") > 0)
        assertTrue(VersionComparator.compare("1.0.0", "0.99.99") > 0)
        assertEquals(0, VersionComparator.compare("v0.11.5", "0.11.5"))
    }

    @Test
    fun releaseIsNewerThanPrereleaseOfSameBase() {
        assertTrue(VersionComparator.compare("0.11.5", "0.11.5-pre") > 0)
        assertFalse(VersionComparator.compare("0.11.5-pre", "0.11.5") > 0)
    }

    @Test
    fun laterPrereleaseIsNewer() {
        assertTrue(VersionComparator.compare("0.11.5-pre2", "0.11.5-pre") > 0)
        assertTrue(VersionComparator.compare("0.11.5-rc1", "0.11.5-pre") > 0)
    }
}
