package com.sztu.life.account

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.nio.charset.CharacterCodingException
import java.security.KeyStore
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class TimetableCredential(val username: String, val password: String)

internal enum class TimetableCredentialSave { Stored, Stale, Failed }

/** Only used for verified academic credentials, never campus-card credentials. */
internal class TimetableCredentialStore(
    context: Context,
    private val file: AtomicFile = AtomicFile(File(context.noBackupFilesDir, FILE_NAME)),
    private val keys: TimetableCredentialKeys = AndroidTimetableCredentialKeys(ALIAS),
) {
    private val _remembered = MutableStateFlow(file.baseFile.exists())
    val remembered = _remembered.asStateFlow()
    private var revision = 0L

    @Synchronized
    fun revision(): Long = revision

    @Synchronized
    fun saveIfCurrent(value: TimetableCredential, expectedRevision: Long): TimetableCredentialSave {
        if (revision != expectedRevision) return TimetableCredentialSave.Stale
        val payload = (value.username + '\u0000' + value.password).encodeToByteArray()
        if (value.username.isBlank() || value.password.isBlank() || '\u0000' in value.username ||
            payload.size > MAX_PAYLOAD_SIZE
        ) {
            payload.fill(0)
            return TimetableCredentialSave.Failed
        }
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, keys.forWrite())
            cipher.updateAAD(AAD)
            check(cipher.iv.size == IV_BYTES)
            val encrypted = byteArrayOf(VERSION) + cipher.iv + cipher.doFinal(payload)
            val stream = file.startWrite()
            try {
                stream.write(encrypted)
                file.finishWrite(stream)
            } catch (e: Exception) {
                file.failWrite(stream)
                throw e
            }
            revision++
            _remembered.value = true
            TimetableCredentialSave.Stored
        } catch (_: Exception) {
            TimetableCredentialSave.Failed
        } finally {
            payload.fill(0)
        }
    }

    @Synchronized
    fun load(): TimetableCredential? {
        return try {
            val limit = MAX_PAYLOAD_SIZE + IV_BYTES + 18
            val bytes = file.openRead().use { stream ->
                val buffer = ByteArray(limit)
                var count = 0
                while (count < limit) {
                    val read = stream.read(buffer, count, limit - count)
                    if (read <= 0) break
                    count += read
                }
                buffer.copyOf(count)
            }
            if (bytes.size !in (1 + IV_BYTES + 17)..(MAX_PAYLOAD_SIZE + IV_BYTES + 17)) return discardUnreadable()
            if (bytes[0] != VERSION) return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val key = keys.forRead() ?: return discardUnreadable()
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 1, IV_BYTES))
            cipher.updateAAD(AAD)
            val clear = cipher.doFinal(bytes, 1 + IV_BYTES, bytes.size - 1 - IV_BYTES)
            try {
                val parts = clear.decodeToString(throwOnInvalidSequence = true).split('\u0000', limit = 2)
                if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) return discardUnreadable()
                _remembered.value = true
                TimetableCredential(parts[0], parts[1])
            } finally {
                clear.fill(0)
            }
        } catch (_: AEADBadTagException) {
            discardUnreadable()
        } catch (_: KeyPermanentlyInvalidatedException) {
            discardUnreadable()
        } catch (_: CharacterCodingException) {
            discardUnreadable()
        } catch (_: FileNotFoundException) {
            null
        } catch (_: Exception) {
            // A temporary I/O or Android Keystore failure can be retried on the next login.
            null
        }
    }

    private fun discardUnreadable(): TimetableCredential? {
        clear()
        return null
    }

    @Synchronized
    fun clear(): Boolean {
        revision++
        val fileGone = runCatching { file.delete(); !file.baseFile.exists() }.getOrDefault(false)
        val keyGone = runCatching { keys.delete(); true }.getOrDefault(false)
        if (fileGone || keyGone) _remembered.value = false
        return fileGone || keyGone
    }

    internal companion object {
        const val FILE_NAME = "ovolife_timetable_credential"
        const val ALIAS = "ovolife.timetable.remembered-login.v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val MAX_PAYLOAD_SIZE = 8 * 1024
        private const val VERSION: Byte = 1
        private val AAD = "com.ovolife|https://auth.sztu.edu.cn/idp/authcenter/ActionAuthChain|v1".encodeToByteArray()
    }
}

internal interface TimetableCredentialKeys {
    fun forRead(): SecretKey?
    fun forWrite(): SecretKey
    fun delete()
}

internal class AndroidTimetableCredentialKeys(private val alias: String) : TimetableCredentialKeys {
    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    override fun forRead(): SecretKey? =
        (keyStore().getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.secretKey

    override fun forWrite(): SecretKey = forRead() ?: KeyGenerator.getInstance(
        KeyProperties.KEY_ALGORITHM_AES,
        "AndroidKeyStore",
    ).apply {
        init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
    }.generateKey()

    override fun delete() = keyStore().deleteEntry(alias)
}
