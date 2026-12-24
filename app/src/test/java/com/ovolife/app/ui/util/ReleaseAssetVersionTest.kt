package com.ovolife.app.ui.util

import org.junit.Assert.*
import org.junit.Test

class ReleaseAssetVersionTest {
    @Test fun sameVersionNameWithHigherBuildIsAnUpdate() {
        val (name, build) = releaseAssetVersion("v0.13.0-pre.220", "OvOLife_v0.13.0_220-release.apk", prerelease = true)
        assertEquals("0.13.0", name)
        assertEquals(220, build)
        val candidate = LatestVersionInfo(versionName = name, versionCode = build)
        assertTrue(isNewerVersion(candidate, "0.13.0", 219))
        assertFalse(isNewerVersion(candidate, "0.13.0", 220))
        assertFalse(isNewerVersion(candidate, "0.13.0", 221))
        assertFalse(isNewerVersion(candidate.copy(versionCode = 0), "0.13.0", 219))
    }

    @Test fun unrelatedArtifactVersionIsNotUsedAsAnUpdateBuild() {
        assertEquals("0.13.0-pre" to 0, releaseAssetVersion("v0.13.0-pre", "OvOLife_v0.12.0_999-release.apk", true))
        assertEquals("0.13.0" to 0, releaseAssetVersion("v0.13.0", "legacy.apk", false))
    }
}
