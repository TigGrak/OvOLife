package com.ovolife.app.ui.util

import org.junit.Assert.assertEquals
import org.junit.Test

class ApkVerifierHashTest {
    @Test
    fun sha256MatchesKnownDigest() {
        assertEquals(
            "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
            ApkVerifier.sha256Hex("hello".toByteArray(Charsets.UTF_8)),
        )
    }
}
