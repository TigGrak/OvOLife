package com.sztu.life

import com.sztu.life.net.SessionExpiredException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AcademicRecoveryTest {
    @Test fun retriesOriginalPageOnlyOnce() = runBlocking {
        var attempts = 0
        var restores = 0
        val page = readWithSessionRecovery({
            if (++attempts == 1) throw SessionExpiredException()
            "plan"
        }) { restores++; true }
        assertEquals("plan", page)
        assertEquals(2, attempts)
        assertEquals(1, restores)
    }

    @Test fun rejectedLoginAndExpiredRetryStop() = runBlocking {
        for (accepted in listOf(false, true)) {
            var attempts = 0
            var restores = 0
            val failure = runCatching {
                readWithSessionRecovery<Unit>({ attempts++; throw SessionExpiredException() }) { restores++; accepted }
            }.exceptionOrNull()
            assertTrue(failure is SessionExpiredException)
            assertEquals(if (accepted) 2 else 1, attempts)
            assertEquals(1, restores)
        }
    }

    @Test fun networkErrorDoesNotSubmitPassword() = runBlocking {
        val offline = java.io.IOException()
        val failure = runCatching {
            readWithSessionRecovery<Unit>({ throw offline }) { error("unexpected sign-in") }
        }.exceptionOrNull()
        assertSame(offline, failure)
    }
}
