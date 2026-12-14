package com.sztu.life.account

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SecureAccountStoreTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @After
    fun cleanup() {
        SecureAccountStore(context).clear(AccountKind.TIMETABLE)
    }

    @Test
    fun usernameIsCachedForUiAndClearedWithAccount() {
        val store = SecureAccountStore(context)
        store.clear(AccountKind.TIMETABLE)
        store.save(AccountKind.TIMETABLE, "20230001", "pw")
        assertEquals("20230001", store.username(AccountKind.TIMETABLE))
        assertEquals("20230001", SecureAccountStore(context).username(AccountKind.TIMETABLE))
        store.clear(AccountKind.TIMETABLE)
        assertNull(store.username(AccountKind.TIMETABLE))
        assertNull(store.load(AccountKind.TIMETABLE))
    }
}
