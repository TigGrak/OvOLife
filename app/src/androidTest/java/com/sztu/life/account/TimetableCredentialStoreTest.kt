package com.sztu.life.account

import android.util.AtomicFile
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import javax.crypto.SecretKey
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimetableCredentialStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val id = UUID.randomUUID().toString()
    private val file = File(context.noBackupFilesDir, "fixture-credential-$id")
    private val keys = AndroidTimetableCredentialKeys("fixture-timetable-$id")
    private val credential = TimetableCredential("fixture-academic-id", "fictional-password-42")
    private fun store(keyProvider: TimetableCredentialKeys = keys) =
        TimetableCredentialStore(context, AtomicFile(file), keyProvider)

    @After
    fun cleanOnlyTheSyntheticAliasAndFile() {
        AtomicFile(file).delete()
        keys.delete()
    }

    @Test
    fun optInRoundTripFromNewStoreWithNoPlaintextAndSafeForget() {
        val first = store()
        assertFalse(first.remembered.value)
        assertNull(first.load())
        assertEquals(TimetableCredentialSave.Stored, first.saveIfCurrent(credential, first.revision()))
        assertTrue(file.exists())
        val raw = file.readBytes().toString(Charsets.ISO_8859_1)
        assertFalse(raw.contains(credential.username))
        assertFalse(raw.contains(credential.password))

        val restarted = store()
        assertTrue(restarted.remembered.value)
        val recovered = requireNotNull(restarted.load())
        assertEquals(credential.username, recovered.username)
        assertEquals(credential.password, recovered.password)
        val stale = restarted.revision()
        assertTrue(restarted.clear())
        assertEquals(TimetableCredentialSave.Stale, restarted.saveIfCurrent(credential, stale))
        assertNull(store().load())
        assertNull(keys.forRead())
    }

    @Test
    fun missingKeystoreKeyFailsClosedAndNeverRecreatesItOnRead() {
        val first = store()
        assertEquals(TimetableCredentialSave.Stored, first.saveIfCurrent(credential, first.revision()))
        keys.delete()
        val restarted = store()
        assertNull(restarted.load())
        assertFalse(restarted.remembered.value)
        assertFalse(file.exists())
        assertNull(keys.forRead())
    }

    @Test
    fun missingKeystoreAccessNeverWritesPlaintextFallback() {
        val denied = object : TimetableCredentialKeys {
            override fun forRead(): SecretKey? = throw SecurityException("fixture")
            override fun forWrite(): SecretKey = throw SecurityException("fixture")
            override fun delete() = throw SecurityException("fixture")
        }
        val vault = store(denied)
        assertEquals(TimetableCredentialSave.Failed, vault.saveIfCurrent(credential, vault.revision()))
        assertFalse(file.exists())
        assertFalse(vault.remembered.value)
    }

    @Test
    fun temporaryReadFailureKeepsPreviouslySavedCredentials() {
        val first = store()
        assertEquals(TimetableCredentialSave.Stored, first.saveIfCurrent(credential, first.revision()))
        val temporaryFailure = object : TimetableCredentialKeys by keys {
            override fun forRead(): SecretKey? = throw java.security.KeyStoreException("temporary fixture failure")
        }
        val unavailable = store(temporaryFailure)
        assertNull(unavailable.load())
        assertTrue(unavailable.remembered.value)
        assertTrue(file.exists())
        val recovered = requireNotNull(store().load())
        assertEquals(credential.username, recovered.username)
        assertEquals(credential.password, recovered.password)
    }

    @Test
    fun corruptedAuthenticatedCiphertextIsDiscardedWithoutReusingThePassword() {
        val first = store()
        assertEquals(TimetableCredentialSave.Stored, first.saveIfCurrent(credential, first.revision()))
        val bytes = file.readBytes()
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        file.writeBytes(bytes)
        val restarted = store()
        assertNull(restarted.load())
        assertFalse(restarted.remembered.value)
    }
}
