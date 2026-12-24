package com.sztu.life.campuscard

import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import com.sztu.life.session.SecureSessionStore
import com.sztu.life.session.SessionKind
import java.io.IOException
import java.time.YearMonth
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class WalletSyncTest {
    @Test fun stoppingABatchCancelsItsPagination() = verifyBatchStop(keepSharedRequest = false)
    @Test fun stoppingABatchKeepsAMonthRequestedSeparately() = verifyBatchStop(keepSharedRequest = true)

    private fun verifyBatchStop(keepSharedRequest: Boolean) = runBlocking {
        val context = object : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
            override fun getApplicationContext() = this
            override fun getSharedPreferences(name: String, mode: Int) =
                baseContext.getSharedPreferences("wallet-stop-test-" + name, mode)
        }
        val store = SecureSessionStore(context)
        store.saveAuthenticated(SessionKind.CAMPUS_CARD, "test=fixture")
        val owner = requireNotNull(store.walletOwner())
        val month = walletToday()
        val started = CountDownLatch(1)
        val resume = CountDownLatch(1)
        val calls = AtomicInteger()
        val fake = object : WalletSource {
            override val shell = WalletShell(month, month, "")
            override fun page(month: YearMonth, number: Int): WalletMonth {
                calls.incrementAndGet()
                if (number == 1) {
                    started.countDown()
                    check(resume.await(5, TimeUnit.SECONDS))
                }
                val row = WalletEntry(number.toString(), "2026-12-01 11:00:00", "-1.80",
                    "Synthetic", "Purchase", "Success", "1.20", "O", "T", "103", "", "", "")
                return WalletMonth(listOf(row), "0.00", "3.60", 2, 2)
            }
            override fun details(row: WalletEntry) = emptyList<Pair<String, String>>()
        }
        val book = WalletBook(store, owner, this) { fake }
        try {
            book.syncAll()
            assertTrue(started.await(5, TimeUnit.SECONDS))
            val shared = if (keepSharedRequest) book.refresh(month) else null
            book.stopSync()
            resume.countDown()
            if (shared != null) {
                assertTrue(withTimeout(5_000) { shared.await() })
                assertEquals(2, calls.get())
                assertNotNull(store.walletRead(owner, month.toString()))
            } else {
                withTimeout(5_000) { while (book.months.value[month]?.loading != false) delay(10) }
                assertEquals(1, calls.get())
                assertNull(store.walletRead(owner, month.toString()))
            }
        } finally {
            resume.countDown()
            book.close()
            store.clear(SessionKind.CAMPUS_CARD)
        }
    }

    @Test fun paginationCoalescingCacheAndOfflineFailure() = runBlocking {
        val context = object : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
            override fun getApplicationContext() = this
            override fun getSharedPreferences(name: String, mode: Int) =
                baseContext.getSharedPreferences("wallet-test-" + name, mode)
        }
        val store = SecureSessionStore(context)
        store.saveAuthenticated(SessionKind.CAMPUS_CARD, "test=fixture")
        val owner = requireNotNull(store.walletOwner())
        val now = walletToday()
        val calls = AtomicInteger()
        val fake = object : WalletSource {
            override val shell = WalletShell(now.minusMonths(2), now, "")
            override fun page(month: YearMonth, number: Int): WalletMonth {
                calls.incrementAndGet()
                val row = WalletEntry(number.toString(), "2026-12-01 11:00:00", "-1.80",
                    "Synthetic", "Purchase", "Success", "1.20", "O", "T", "103", "", "", "")
                return WalletMonth(listOf(row), "0.00", "3.60", 2, 2)
            }
            override fun details(row: WalletEntry) = listOf("Status" to "Success")
        }
        val book = WalletBook(store, owner, this) { fake }
        try {
            val request = book.refresh(now)
            assertSame(request, book.refresh(now))
            assertTrue(request.await())
            assertEquals(2, calls.get())
            assertTrue(book.refresh(now).await())
            assertEquals(2, calls.get())
            assertTrue(book.refresh(now, changed = true).await())
            assertEquals(3, calls.get())
            assertEquals(2, book.months.value[now]?.data?.rows?.size)
        } finally { book.close() }
        val offline = WalletBook(store, owner, this) { throw IOException("offline") }
        try {
            assertTrue(offline.refresh(now).await())
            assertFalse(offline.refresh(now, force = true).await())
            assertEquals(true, offline.months.value[now]?.failed)
            assertEquals(2, offline.months.value[now]?.data?.rows?.size)
        } finally {
            offline.close()
            store.clear(SessionKind.CAMPUS_CARD)
        }
    }
}
