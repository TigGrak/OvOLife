package com.sztu.life.session

import com.sztu.life.SnapshotCodec
import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class WalletCacheCodecTest {
    private val month = (1..200).joinToString(",", "[", "]") {
        """{"id":"T$it","time":"2026-06-11 12:14:00","merchant":"食堂","amount":"-12.00","balance":"$it.50"}"""
    }

    @Test fun oldSnapshotsAndShortValuesRemainReadable() {
        val text = "2025-05,2026-12"
        assertArrayEquals(text.toByteArray(), SnapshotCodec.encode(text))
        assertEquals(text, SnapshotCodec.decode(text.toByteArray()))
        assertEquals(month, SnapshotCodec.decode(month.toByteArray()))
    }

    @Test fun monthlySnapshotRoundTrips() {
        val compressed = SnapshotCodec.encode(month)
        assertEquals(month, SnapshotCodec.decode(compressed))
        assertTrue(compressed.size < month.toByteArray().size / 2)
        println("Synthetic wallet bytes: " + month.toByteArray().size + " -> " + compressed.size)
    }

    @Test(expected = IOException::class)
    fun truncatedSnapshotIsRejected() {
        val bytes = SnapshotCodec.encode(month)
        SnapshotCodec.decode(bytes.copyOf(bytes.size - 4))
    }
}
