package com.sztu.life.campuscard

import com.sztu.life.net.HttpClients
import com.sztu.life.net.SessionCookieJar
import com.sztu.life.net.SessionExpiredException
import com.sztu.life.net.SztuUrls
import com.sztu.life.session.SessionKind
import com.sztu.life.session.SessionPersistence
import java.io.IOException
import java.math.RoundingMode
import java.time.YearMonth
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.jsoup.Jsoup

@Serializable
internal data class WalletEntry(
    val id: String, val time: String, val amount: String, val merchant: String,
    val type: String, val status: String, val balance: String, val order: String,
    val serial: String, val code: String, val unit: String, val item: String, val unitId: String,
) {
    val day get() = time.take(10)
    val credit get() = amount.toBigDecimal().signum() > 0
    val signed get() = if (credit) "+$amount" else amount
}

@Serializable
internal data class WalletMonth(
    val rows: List<WalletEntry>, val income: String, val expense: String,
    val total: Int, val pages: Int, val updated: Long = 0, val checked: Long = 0,
)

internal data class WalletShell(val first: YearMonth, val last: YearMonth, val token: String)
private fun JsonObject.field(key: String) =
    (get(key) as? JsonPrimitive)?.contentOrNull?.trim().orEmpty().takeUnless { it == "null" }.orEmpty()

internal fun money(value: String): String =
    value.toBigDecimalOrNull()?.setScale(2, RoundingMode.HALF_UP)?.toPlainString().orEmpty()

internal object WalletParser {
    fun shell(html: String): WalletShell {
        fun month(key: String) = YearMonth.parse(requireNotNull(
            Regex("""\b$key\s*=\s*['"](\d{4}-\d{2})['"]""").find(html)
        ).groupValues[1])
        val token = requireNotNull(Regex("""getAccountRecordList\?[^"']*?\btoken=([^&"']*)""").find(html))
        val first = month("strdata")
        val last = month("enddata")
        require(first <= last && last < first.plusYears(30))
        return WalletShell(first, last, token.groupValues[1])
    }

    fun page(body: String): WalletMonth {
        val envelope = CampusCardApiJson.parse(body)
        if (envelope?.success != true) throw IOException("Wallet request rejected")
        val obj = requireNotNull(envelope.obj as? JsonObject)
        val pages = requireNotNull(obj.field("totalPage").toIntOrNull())
        require(pages in 0..1000)
        val list = obj["list"] as? JsonArray
        require(list != null || pages == 0 && obj["list"] == JsonNull)
        val rows = list.orEmpty().map { element ->
            val o = element.jsonObject
            fun f(k: String) = o.field(k)
            val id = f("idStr").ifBlank { f("tranOrder") }
            val amount = money(f("amount"))
            require(id.isNotBlank() && amount.isNotEmpty())
            WalletEntry(id, f("strFinishTime").ifBlank { f("createTimeStr") }.replace('T',' '),
                amount, f("itemName").ifBlank { f("unitName") }.ifBlank { f("productName") },
                f("tranTypeDesc"), f("statusStr"), money(f("balance")), f("outOrder"),
                f("tranOrder"), f("tranType"), f("unitName"), f("itemName"), f("unitNo"))
        }
        require(pages == 0 || rows.isNotEmpty())
        return WalletMonth(rows, money(obj.field("income")), money(obj.field("expenditure")).removePrefix("-"),
            obj.field("total").toIntOrNull() ?: -1, pages)
    }

    fun details(html: String): List<Pair<String, String>> =
        Jsoup.parse(html).select(".labeltitle").mapNotNull { label ->
            val key = label.text().trim().trimEnd('：', ':')
            val value = label.parent()?.selectFirst(".labelcon")?.text()?.trim().orEmpty()
            if (key.isEmpty() || value.isEmpty() || key.contains("银行卡") || key.contains("手机号")) null
            else key to value
        }.also { require(it.isNotEmpty()) }
}

internal interface WalletSource {
    val shell: WalletShell
    fun page(month: YearMonth, number: Int): WalletMonth
    fun details(row: WalletEntry): List<Pair<String, String>>
}

// A read-only cookie snapshot keeps ledger requests from replacing a newer QR/login session.
internal class WalletApi(cookie: String) : WalletSource {
    private val base = SztuUrls.CAMPUS_BASE
    private val home = "$base/user/account/toAccountDetail"
    private val client = HttpClients.base().newBuilder().followRedirects(false)
        .cookieJar(SessionCookieJar(object : SessionPersistence {
            override fun load(kind: SessionKind) = cookie
            override fun save(kind: SessionKind, cookieHeader: String) = Unit
            override fun clear(kind: SessionKind) = Unit
        }, SessionKind.CAMPUS_CARD)).build()

    private fun read(builder: Request.Builder): String {
        val request = builder.header("Referer", home).build()
        return client.newCall(request).execute().use {
            if (it.isRedirect || it.code == 401 || it.code == 403) throw SessionExpiredException("Wallet session")
            if (!it.isSuccessful) throw IOException("Wallet HTTP ${it.code}")
            val text = it.body.string()
            if (CampusCardHtml.isLoginPage(null, text)) throw SessionExpiredException("Wallet session")
            text
        }
    }

    override val shell by lazy { WalletParser.shell(read(Request.Builder().url(home))) }

    private fun endpoint(path: String) = "$base/user/user/account/$path".toHttpUrl().newBuilder()
        .addQueryParameter("from", "").addEncodedQueryParameter("token", shell.token)

    override fun page(month: YearMonth, number: Int): WalletMonth {
        val url = endpoint("getAccountRecordList").addQueryParameter("yearMonth", month.toString())
            .addQueryParameter("pageNum", number.toString()).addQueryParameter("numPerPage", "20")
            .addQueryParameter("queryTotalAmount", (number == 1).toString()).build()
        return WalletParser.page(read(Request.Builder().url(url).header("X-Requested-With", "XMLHttpRequest")
            .post(FormBody.Builder().build())))
    }

    override fun details(row: WalletEntry): List<Pair<String, String>> {
        val url = endpoint("accountRecordDetail").addQueryParameter("id", row.id)
            .addQueryParameter("hideOrderIssue", "").addQueryParameter("outOrder", row.order)
            .addQueryParameter("tranType", row.code).addQueryParameter("tranOrder", row.serial)
            .addQueryParameter("unitName", row.unit).addQueryParameter("itemName", row.item)
            .addQueryParameter("unitNo", row.unitId).build()
        return WalletParser.details(read(Request.Builder().url(url)))
    }
}
