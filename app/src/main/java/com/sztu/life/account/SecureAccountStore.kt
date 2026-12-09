package com.sztu.life.account

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class AccountKind(
    val key: String,
    val label: String,
    val summary: String,
) {
    TIMETABLE("timetable", "教务系统", "用于导入学期课表"),
    CAMPUS_CARD("campus_card", "校园卡", "校园码与余额查询"),
}

data class AccountCredential(
    val username: String,
    val password: String,
)

/**
 * Stores one credential per service, encrypted with an AES-GCM key that never leaves the
 * Android Keystore. Passwords are never written in plain text.
 */
class SecureAccountStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun save(kind: AccountKind, username: String, password: String) {
        val payload = "$username\u0000$password"
        val encrypted = encrypt(payload.toByteArray(Charsets.UTF_8))
        prefs.edit().putString(kind.key, encrypted).apply()
    }

    fun load(kind: AccountKind): AccountCredential? {
        val raw = prefs.getString(kind.key, null) ?: return null
        val decrypted = runCatching { String(decrypt(raw), Charsets.UTF_8) }.getOrNull() ?: return null
        val parts = decrypted.split('\u0000', limit = 2)
        if (parts.size != 2 || parts[0].isBlank()) return null
        return AccountCredential(parts[0], parts[1])
    }

    fun username(kind: AccountKind): String? = load(kind)?.username

    fun summary(kind: AccountKind): String? = username(kind)?.let { "已保存 · $it" }

    fun clear(kind: AccountKind) {
        prefs.edit().remove(kind.key).apply()
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    private fun encrypt(plain: ByteArray): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val body = cipher.doFinal(plain)
        return Base64.encodeToString(iv + body, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): ByteArray {
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        val iv = bytes.copyOfRange(0, IV_LENGTH)
        val body = bytes.copyOfRange(IV_LENGTH, bytes.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(body)
    }

    private companion object {
        const val PREFS = "sztu_accounts"
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "sztu_accounts_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
    }
}
