package com.sztu.life.campuscard

import com.sztu.life.net.SztuUrls
import org.jsoup.Jsoup
import java.net.URI
import java.util.Locale

/** Pure HTML parsing helpers for the campus-card page (unit-testable without WebView). */
object CampusCardHtml {

    data class Parsed(val balance: String, val qrSource: String?)

    data class QrShellConfig(
        val cCode: String,
        val protocolHeader: String,
        val limit: String,
    )

    private val balanceRegex = Regex(
        "(?:余额|账户余额|卡余额)[^0-9]{0,12}([0-9]+(?:,[0-9]{3})*(?:\\.[0-9]{1,2})?)",
    )
    private val currencyRegex = Regex("[¥￥]\\s*([0-9]+(?:\\.[0-9]{1,2})?)")
    private val cCodeRegex = Regex("""["']?cCode["']?\s*:\s*['"]([^'"]+)['"]""")
    private val limitRegex = Regex("""var\s+limit\s*=\s*['"]([^'"]+)['"]""")

    fun isLoginPage(finalUrl: String?, html: String): Boolean {
        val url = finalUrl.orEmpty().lowercase(Locale.ROOT)
        if (url.contains("/login") || url.contains("logon")) return true
        val lower = html.lowercase(Locale.ROOT)
        // The logged-in QR page also contains a hidden #sno field for the account number, so
        // only form-specific markers may be treated as a login page.
        return lower.contains("id=\"loginform\"") ||
            lower.contains("id='loginform'") ||
            lower.contains("id=\"loginbtn\"") ||
            lower.contains("captchacodeimg")
    }

    fun parse(html: String, baseUrl: String = SztuUrls.CAMPUS_BASE): Parsed {
        val document = Jsoup.parse(html, baseUrl)
        val text = document.body()?.text().orEmpty()
        val balanceMatch = balanceRegex.find(text) ?: currencyRegex.find(text)
        val balance = balanceMatch?.groupValues?.getOrNull(1)?.let { "¥ $it" }.orEmpty()

        val candidates = document.select("img").mapNotNull { image ->
            val src = image.attr("src").trim().ifBlank { image.attr("data-src").trim() }
            if (src.isBlank()) return@mapNotNull null
            val meta = (image.id() + " " + image.className() + " " + image.attr("alt") + " " + src)
                .lowercase(Locale.ROOT)
            val keyword = if (Regex("qr|code|card|pay").containsMatchIn(meta)) 10 else 0
            val width = image.attr("width").toIntOrNull() ?: 0
            val height = image.attr("height").toIntOrNull() ?: 0
            val size = if (width >= 80 || height >= 80) 2 else 0
            val score = keyword + size
            if (score == 0) null else score to src
        }.sortedByDescending { it.first }

        val source = candidates.firstOrNull()?.second?.let { resolve(it, baseUrl) }
        return Parsed(balance, source)
    }

    fun resolve(src: String, baseUrl: String): String {
        if (src.startsWith("data:")) return src
        return runCatching { URI(baseUrl).resolve(src).toString() }.getOrDefault(src)
    }

    /** Reads the server-provided constants used by the page's client-side QR request. */
    fun parseQrShellConfig(html: String): QrShellConfig? {
        val document = Jsoup.parse(html)
        val protocolHeader = document.getElementById("qrcodeProtocolHeader")?.attr("value")?.trim().orEmpty()
        val cCode = cCodeRegex.find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        if (cCode.isBlank() || protocolHeader.isBlank()) return null
        val limit = limitRegex.find(html)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "200.00"
        return QrShellConfig(cCode = cCode, protocolHeader = protocolHeader, limit = limit)
    }

    fun isAllowedImageUrl(url: String): Boolean =
        url.startsWith("data:image") || SztuUrls.isAllowedLoginUrl(url)
}
