package com.ovolife.app.ui.util

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
    fun sameVersionAndOtherPackageAreRejected() {
        val own = File(context.applicationInfo.sourceDir)
        assertNotNull(ApkVerifier.verify(context, own))
        val testPackage = InstrumentationRegistry.getInstrumentation().context
        val foreign = File(testPackage.applicationInfo.sourceDir)
        assertTrue(foreign.exists())
        assertNotNull(ApkVerifier.verify(context, foreign, requireNewer = false))
    }
}
