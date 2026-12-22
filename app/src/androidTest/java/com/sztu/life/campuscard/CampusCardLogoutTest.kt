package com.sztu.life.campuscard

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sztu.life.account.SecureAccountStore
import com.sztu.life.session.SessionKind
import com.sztu.life.session.SessionPersistence
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CampusCardLogoutTest {

    private class FakeSessions : SessionPersistence {
        val values = mutableMapOf<SessionKind, String>()
        override fun load(kind: SessionKind): String? = values[kind]
        override fun save(kind: SessionKind, cookieHeader: String) { values[kind] = cookieHeader }
        override fun clear(kind: SessionKind) { values.remove(kind) }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @After
    fun cleanup() {
        scope.cancel()
    }

    @Test
    fun logoutClearsCampusSessionAndStateWithoutTouchingTimetableSession() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sessions = FakeSessions()
        sessions.save(SessionKind.CAMPUS_CARD, "JSESSIONID=campus")
        sessions.save(SessionKind.TIMETABLE, "JSESSIONID=timetable")
        val controller = CampusCardController(SecureAccountStore(context), sessions, scope) { true }

        controller.logout()

        assertNull(sessions.load(SessionKind.CAMPUS_CARD))
        assertTrue(controller.state.value is CampusCardState.LoggedOut)
        org.junit.Assert.assertEquals("JSESSIONID=timetable", sessions.load(SessionKind.TIMETABLE))
    }
}
