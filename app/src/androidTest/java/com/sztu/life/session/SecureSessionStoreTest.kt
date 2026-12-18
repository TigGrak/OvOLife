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
