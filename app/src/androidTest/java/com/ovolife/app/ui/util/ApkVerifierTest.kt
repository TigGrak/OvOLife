package com.ovolife.app.ui.util

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ovolife.app.BuildConfig
import com.ovolife.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ApkVerifierTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun installedDebugApkPassesPackageAndSignatureVerification() {
        val installed = File(context.applicationInfo.sourceDir)
        assertTrue(installed.exists())
        assertNull(
            "own installed APK should pass signature/package verification when version check is disabled",
            ApkVerifier.verify(context, installed, requireNewer = false),
        )
    }

    @Test
    fun invalidApkIsRejected() {
        val invalid = File(context.cacheDir, "invalid-update.apk")
        invalid.writeText("not an apk")
        assertNotNull(ApkVerifier.verify(context, invalid, requireNewer = false))
        invalid.delete()
    }

    @Test
    fun archiveBuildMustMatchTheBuildAdvertisedByTheRelease() {
        val installed = File(context.applicationInfo.sourceDir)
        assertNull(ApkVerifier.verify(context, installed, requireNewer = false, expectedVersionCode = BuildConfig.VERSION_CODE))
        assertEquals(R.string.update_package_verification_failed,
            ApkVerifier.verify(context, installed, requireNewer = false, expectedVersionCode = BuildConfig.VERSION_CODE + 1))
    }

    @Test
    fun sameVersionAndOtherPackageAreRejected() {
        val own = File(context.applicationInfo.sourceDir)
        assertNotNull(ApkVerifier.verify(context, own))
        val testPackage = InstrumentationRegistry.getInstrumentation().context
        val foreign = File(testPackage.applicationInfo.sourceDir)
        assertTrue(foreign.exists())
        assertNotNull(ApkVerifier.verify(context, foreign, requireNewer = false))
    }
}
