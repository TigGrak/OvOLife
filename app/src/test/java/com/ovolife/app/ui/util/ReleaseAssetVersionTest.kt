package com.ovolife.app.ui.util

import org.junit.Assert.*
import org.junit.Test

class ReleaseAssetVersionTest {
    @Test fun weeklyNamesKeepTheirChannelAndOrderByBuildCode() {
        val (preview, previewCode) = releaseAssetVersion(
            "v27w05c-pre", "OvOLife_v27w05c-pre_20270504-release.apk", prerelease = true,
        )
        val (stable, stableCode) = releaseAssetVersion(
            "v27w05b", "OvOLife_v27w05b_20270505-release.apk", prerelease = false,
        )
        assertEquals("27w05c-pre" to 20270504, preview to previewCode)
        assertEquals("27w05b" to 20270505, stable to stableCode)
        assertTrue(isNewerVersion(LatestVersionInfo(versionName = preview, versionCode = previewCode), "0.13.1", 20270000))
        assertTrue(isNewerVersion(LatestVersionInfo(versionName = stable, versionCode = stableCode), preview, previewCode))
        assertFalse(isNewerVersion(LatestVersionInfo(versionName = preview, versionCode = previewCode), stable, stableCode))
        assertEquals("27w05c-pre" to 0, releaseAssetVersion(
            "v27w05c-pre", "OvOLife_v27w05c_20270504-release.apk", prerelease = true,
        ))
    }

    @Test fun oldNamingStillRecognizesTheTransitionBuild() {
        val (version, code) = releaseAssetVersion(
            "v0.13.1-pre.20270000", "OvOLife_v0.13.1_20270000-release.apk", prerelease = true,
        )
        assertEquals("0.13.1" to 20270000, version to code)
        assertTrue(isNewerVersion(LatestVersionInfo(versionName = version, versionCode = code), "0.13.1", 253))
    }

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
