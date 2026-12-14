package com.sztu.life.session

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
