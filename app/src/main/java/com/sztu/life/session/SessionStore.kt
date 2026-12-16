package com.sztu.life.session

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Per-service session cookie storage. Timetable and campus-card cookies never share a key. */
enum class SessionKind(val key: String, val baseUrl: String, val cookieUrl: String) {
    TIMETABLE(
        "timetable_session",
        "https://jwxt.sztu.edu.cn",
        "https://jwxt.sztu.edu.cn/jsxsd/xskb/xskb_list.do",
    ),
    CAMPUS_CARD(
        "campus_session",
        "https://sjdxykt.sztu.edu.cn",
        "https://sjdxykt.sztu.edu.cn/user/showQRcode",
    ),
}

interface SessionPersistence {
    fun load(kind: SessionKind): String?
    fun save(kind: SessionKind, cookieHeader: String)
    fun clear(kind: SessionKind)
    fun has(kind: SessionKind): Boolean = !load(kind).isNullOrBlank()
}

/** Cookie header codec, independent of Android so it can be unit tested. */
object CookieCodec {
    fun parseHeader(header: String?): LinkedHashMap<String, String> {
        val result = LinkedHashMap<String, String>()
        parsePairs(header).forEach { (name, value) -> result[name] = value }
        return result
    }

    /** Preserve duplicate names (the school portal sets more than one JSESSIONID path). */
    fun parsePairs(header: String?): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        header.orEmpty().split(';').forEach { part ->
            val trimmed = part.trim()
            val index = trimmed.indexOf('=')
            if (index <= 0) return@forEach
            val name = trimmed.substring(0, index).trim()
            if (name.isNotEmpty()) result.add(name to trimmed.substring(index + 1).trim())
        }
        return result
    }

    fun encodeHeader(cookies: List<Pair<String, String>>): String =
        cookies.joinToString("; ") { (name, value) -> "$name=$value" }

    /** Scoped format: one `path|header` group per line, e.g. `/boss/|SESSION=...; token=...`. */
    fun encodeScopes(scopes: List<Pair<String, String>>): String =
        scopes.filter { it.second.isNotBlank() }
            .joinToString("\n") { (path, header) -> "$path|$header" }

    fun parseScopes(encoded: String): List<Pair<String, String>> =
        encoded.lines().mapNotNull { line ->
            val index = line.indexOf('|')
            if (index <= 0) return@mapNotNull null
            val path = line.substring(0, index).trim().ifBlank { "/" }
            val header = line.substring(index + 1).trim()
            if (header.isBlank()) null else path to header
        }
}

/** AES-GCM encrypted SharedPreferences storage for session cookies. */
class SecureSessionStore(context: Context) : SessionPersistence {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    override fun load(kind: SessionKind): String? {
        val raw = prefs.getString(kind.key, null) ?: return null
        return runCatching { decrypt(raw) }.getOrNull()
    }

    override fun save(kind: SessionKind, cookieHeader: String) = synchronized(kind) {
        if (cookieHeader.isBlank()) {
            clear(kind)
            return
        }
        val encrypted = encrypt(cookieHeader)
        prefs.edit().putString(kind.key, encrypted).apply()
    }

    override fun clear(kind: SessionKind) = synchronized(kind) {
        prefs.edit().remove(kind.key).apply()
    }

    private fun secretKey(): SecretKey = synchronized(SecureSessionStore::class.java) {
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

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv + body, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        val iv = bytes.copyOfRange(0, IV_LENGTH)
        val body = bytes.copyOfRange(IV_LENGTH, bytes.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(body), Charsets.UTF_8)
    }

    private companion object {
        const val PREFS = "sztu_sessions"
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "sztu_session_key_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
    }
}
