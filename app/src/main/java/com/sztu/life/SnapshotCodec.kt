package com.sztu.life

import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Compact large JSON snapshots only. Cookies and credentials stay separate. */
internal object SnapshotCodec {
    // SharedPreferences stores strings, so only compress if we also save the Base64 overhead.
    fun pack(value: String): String {
        val bytes = encode(value)
        if (!compressed(bytes)) return value
        val packed = "gz:" + Base64.getEncoder().encodeToString(bytes)
        return if (packed.length < value.toByteArray().size) packed else value
    }

    fun unpack(value: String): String =
        if (value.startsWith("gz:")) decode(Base64.getDecoder().decode(value.substring(3))) else value

    private fun compressed(bytes: ByteArray) =
        bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()


    fun encode(value: String): ByteArray {
        val raw = value.toByteArray()
        if (raw.size < 1024) return raw
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(raw) }
        return if (out.size() < raw.size) out.toByteArray() else raw
    }

    fun decode(bytes: ByteArray): String {
        if (!compressed(bytes)) {
            return bytes.toString(Charsets.UTF_8)
        }
        return GZIPInputStream(bytes.inputStream()).bufferedReader().use { it.readText() }
    }
}
