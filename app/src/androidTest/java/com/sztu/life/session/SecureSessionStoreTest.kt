package com.sztu.life.session

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SecureSessionStoreTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun academicRecoveryRequiresTheSameKnownAccount() {
        val store = SecureSessionStore(context)
        val kind = SessionKind.TIMETABLE
        try {
            store.saveAuthenticated(kind, "session=synthetic", "Student123")
            store.save(kind, "session=rotated")
            assertEquals(true, store.matchesLogin("student123"))
            assertEquals(false, store.matchesLogin("student456"))
            store.saveAuthenticated(kind, "session=anonymous")
            assertEquals(false, store.matchesLogin("student123"))
        } finally {
            store.clear(kind)
        }
    }

    @Test
    fun walletCacheSurvivesCookieRotationButNotLogoutOrAccountSwitch() {
        val store = SecureSessionStore(context)
        val kind = SessionKind.CAMPUS_CARD
        store.saveAuthenticated(kind, "session=synthetic")
        val first = requireNotNull(store.walletOwner())
        val month = """{"merchant":"食堂","amount":"-7.00"}""".repeat(500)
        store.walletWrite(first, "month", month)
        store.walletWrite(first, "test", "private fixture")
        store.save(kind, "session=rotated")
        org.junit.Assert.assertEquals("private fixture", SecureSessionStore(context).walletRead(first, "test"))
        assertEquals(month, SecureSessionStore(context).walletRead(first, "month"))
        store.saveAuthenticated(kind, "session=different")
        assertNull(store.walletRead(first, "month"))
        val next = requireNotNull(store.walletOwner())
        org.junit.Assert.assertNotEquals(first, next)
        org.junit.Assert.assertNull(store.walletRead(first, "test"))
        org.junit.Assert.assertNull(store.walletRead(next, "test"))
        store.clear(kind)
        store.walletWrite(next, "test", "late response")
        org.junit.Assert.assertNull(store.walletOwner())
        org.junit.Assert.assertNull(store.walletRead(next, "test"))
    }

    @After
    fun clean() {
        val store = SecureSessionStore(context)
        store.clear(SessionKind.TIMETABLE)
        store.clear(SessionKind.CAMPUS_CARD)
    }

    @Test
    fun campusPresenceTracksLoginAndLogoutAcrossStoreInstances() = runBlocking {
        val kind = SessionKind.CAMPUS_CARD
        val writer = SecureSessionStore(context)
        writer.clear(kind)
        withTimeout(10_000) {
            val presence = SecureSessionStore(context).observePresence(kind).produceIn(this)
            try {
                assertEquals(false, presence.receive())
                writer.save(kind, "JSESSIONID=test")
                assertEquals(true, presence.receive())
                writer.clear(kind)
                assertEquals(false, presence.receive())
            } finally {
                presence.cancel()
            }
        }
    }

    @Test
    fun encryptsSessionsPerServiceAndClearsOnlyTheRequestedService() {
        val store = SecureSessionStore(context)
        store.clear(SessionKind.TIMETABLE)
        store.clear(SessionKind.CAMPUS_CARD)
        store.save(SessionKind.TIMETABLE, "JSESSIONID=timetable-secret")
        store.save(SessionKind.CAMPUS_CARD, "JSESSIONID=campus-secret")

        assertEquals("JSESSIONID=timetable-secret", store.load(SessionKind.TIMETABLE))
        assertEquals("JSESSIONID=campus-secret", store.load(SessionKind.CAMPUS_CARD))
        assertEquals("JSESSIONID=timetable-secret", SecureSessionStore(context).load(SessionKind.TIMETABLE))

        store.clear(SessionKind.CAMPUS_CARD)
        assertNull(store.load(SessionKind.CAMPUS_CARD))
        assertEquals("JSESSIONID=timetable-secret", store.load(SessionKind.TIMETABLE))
    }
}
