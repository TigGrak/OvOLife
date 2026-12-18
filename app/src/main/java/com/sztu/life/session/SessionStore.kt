package com.sztu.life.session

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID
import java.util.Locale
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

data class TimetableSessionScope(val fingerprint: String = "", val allowLegacy: Boolean = false)

interface SessionPersistence {
    fun load(kind: SessionKind): String?
    fun save(kind: SessionKind, cookieHeader: String)
    fun clear(kind: SessionKind)
    fun has(kind: SessionKind): Boolean = !load(kind).isNullOrBlank()
    fun timetableScope(): TimetableSessionScope = TimetableSessionScope()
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

    // Send only invalidations across threads. Never expose or cache a cookie in UI state.
    internal fun observePresence(kind: SessionKind): Flow<Boolean> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == kind.key) trySend(Unit)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(Unit)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.conflate().map { has(kind) }.distinctUntilChanged().flowOn(Dispatchers.IO)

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

    /** Called by successful WebView capture, not by HTTP cookie rotation. */
    fun saveAuthenticated(kind: SessionKind, cookieHeader: String, verifiedLoginName: String? = null) = synchronized(kind) {
        if (kind != SessionKind.TIMETABLE || cookieHeader.isBlank()) {
            save(kind, cookieHeader)
            return@synchronized
        }
        val unchanged = cookieHeader == load(kind)
        val current = prefs.getString(KEY_SCOPE, null)
        val login = verifiedLoginName?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        val fingerprint = if (login != null) {
            val salt = prefs.getString(KEY_SCOPE_SALT, null) ?: UUID.randomUUID().toString().also {
                prefs.edit().putString(KEY_SCOPE_SALT, it).apply()
            }
            "u:" + MessageDigest.getInstance("SHA-256")
                .digest("$salt|$login".toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        } else if (unchanged && current != null) {
            current
        } else {
            "s:" + UUID.randomUUID().toString()
        }
        val allowLegacy = unchanged && (current == null ||
            (current == fingerprint && prefs.getBoolean(KEY_LEGACY_SCOPE, false)))
        prefs.edit().putString(kind.key, encrypt(cookieHeader)).putString(KEY_SCOPE, fingerprint)
            .putBoolean(KEY_LEGACY_SCOPE, allowLegacy).apply()
    }

    override fun timetableScope(): TimetableSessionScope = synchronized(SessionKind.TIMETABLE) {
        if (load(SessionKind.TIMETABLE).isNullOrBlank()) return@synchronized TimetableSessionScope()
        val stored = prefs.getString(KEY_SCOPE, null)
        if (stored != null) {
            TimetableSessionScope(stored, prefs.getBoolean(KEY_LEGACY_SCOPE, false))
        } else {
            // A pre-upgrade existing authenticated session may still own v1 local overrides.
            val scope = "s:" + UUID.randomUUID().toString()
            prefs.edit().putString(KEY_SCOPE, scope).putBoolean(KEY_LEGACY_SCOPE, true).apply()
            TimetableSessionScope(scope, true)
        }
    }

    override fun clear(kind: SessionKind) = synchronized(kind) {
        prefs.edit().remove(kind.key).apply {
            if (kind == SessionKind.TIMETABLE) remove(KEY_SCOPE).remove(KEY_LEGACY_SCOPE)
        }.apply()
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
        const val KEY_SCOPE = "timetable_scope"
        const val KEY_SCOPE_SALT = "timetable_scope_salt"
        const val KEY_LEGACY_SCOPE = "timetable_scope_legacy"
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "sztu_session_key_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
    }
}
