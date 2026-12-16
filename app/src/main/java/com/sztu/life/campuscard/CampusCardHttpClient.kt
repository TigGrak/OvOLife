package com.sztu.life.campuscard

import android.util.Base64
import com.sztu.life.net.PageParseException
import com.sztu.life.net.SessionExpiredException
import com.sztu.life.net.SztuUrls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.math.BigDecimal
import java.time.LocalDateTime

data class CampusCardSnapshot(
    val balance: String,
    val qrImageBase64: String,
)

/** Native HTTP campus-card refresh using the session cookie saved after visible WebView login. */
class CampusCardHttpClient(
    private val client: OkHttpClient,
    private val baseUrl: String = SztuUrls.CAMPUS_BASE,
    private val codeCache: CampusCardCodeCache = CampusCardCodeCache(),
    private val now: () -> LocalDateTime = { LocalDateTime.now() },
    private val qrEncoder: (String) -> String = { CampusCardQrCode.encodePngBase64(it) },
) {

    suspend fun fetch(): CampusCardSnapshot = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(SztuUrls.CAMPUS_QR)
            .header("Referer", "$baseUrl/")
            .header("Accept", "text/html,application/xhtml+xml")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val html = response.body?.string().orEmpty()
            if (CampusCardHtml.isLoginPage(response.request.url.toString(), html)) {
                throw SessionExpiredException("校园卡登录已过期")
            }
            val parsed = CampusCardHtml.parse(html, baseUrl)
            val source = parsed.qrSource?.takeIf { it.isNotBlank() }
            if (source == null) {
                val shellConfig = CampusCardHtml.parseQrShellConfig(html)
                    ?: throw PageParseException("没有找到校园码图片，请重新登录或在网页中打开")
                return@use fetchNativeQr(shellConfig)
            }
            val bytes = if (source.startsWith("data:image")) {
                val marker = source.indexOf("base64,")
                if (marker < 0) throw PageParseException("校园码数据格式不支持")
                Base64.decode(source.substring(marker + "base64,".length), Base64.DEFAULT)
            } else {
                if (!CampusCardHtml.isAllowedImageUrl(source)) {
                    throw PageParseException("校园码图片地址不在学校域名内")
                }
                val imageRequest = Request.Builder()
                    .url(source)
                    .header("Referer", "$baseUrl/user/showQRcode")
                    .build()
                client.newCall(imageRequest).execute().use { imageResponse ->
                    if (!imageResponse.isSuccessful) throw IOException("HTTP ${imageResponse.code}")
                    val length = imageResponse.body?.contentLength() ?: 0L
                    if (length > MAX_IMAGE_BYTES) throw PageParseException("校园码图片过大")
                    val data = imageResponse.body?.bytes() ?: throw PageParseException("校园码图片为空")
                    if (data.size > MAX_IMAGE_BYTES) throw PageParseException("校园码图片过大")
                    data
                }
            }
            if (bytes.isEmpty()) throw PageParseException("校园码图片为空")
            CampusCardSnapshot(
                balance = parsed.balance.ifBlank { "—" },
                qrImageBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
            )
        }
    }

    private fun fetchNativeQr(config: CampusCardHtml.QrShellConfig): CampusCardSnapshot {
        val cycle = CampusCardQrCyclePolicy.at(now())
        val code = codeCache.pop(cycle.key) ?: run {
            val response = postEnvelope(
                path = PATH_REPLENISH,
                fields = listOf("strDate" to cycle.key),
            )
            requireSuccess(response)
            val codes = CampusCardApiJson.codes(response)
            if (codes.isEmpty()) throw PageParseException("校园码接口未返回可用二维码")
            codeCache.add(cycle.key, codes)
            codeCache.pop(cycle.key) ?: throw PageParseException("校园码接口未返回可用二维码")
        }

        val balanceResponse = postEnvelope(path = PATH_BALANCE, fields = emptyList())
        requireSuccess(balanceResponse)
        val balance = CampusCardApiJson.scalar(balanceResponse)
            ?: throw PageParseException("校园码接口未返回余额")

        val fullCodeResponse = postEnvelope(
            path = PATH_CREATE_FULL_CODE,
            fields = listOf(
                "codeA" to code,
                "cycleNo" to cycle.number.toString(),
                "balance" to numericForQr(balance),
                "limit" to numericForQr(config.limit),
                "status" to "0",
                "cCode" to config.cCode,
                "qrcodeProtocolHeader" to config.protocolHeader,
            ),
        )
        requireSuccess(fullCodeResponse)
        val fullCode = CampusCardApiJson.scalar(fullCodeResponse)
            ?: throw PageParseException("校园码接口未返回二维码内容")

        return CampusCardSnapshot(
            balance = "¥ $balance",
            qrImageBase64 = qrEncoder(fullCode),
        )
    }

    private fun postEnvelope(
        path: String,
        fields: List<Pair<String, String>>,
    ): CampusCardApiResponse {
        val origin = baseUrl.trimEnd('/')
        val form = FormBody.Builder().apply {
            fields.forEach { (name, value) -> add(name, value) }
        }.build()
        val request = Request.Builder()
            .url(origin + path)
            .header("Referer", "$origin/user/showQRcode")
            .header("Origin", origin)
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .header("X-Requested-With", "XMLHttpRequest")
            .post(form)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body?.string().orEmpty()
            if (CampusCardHtml.isLoginPage(response.request.url.toString(), body)) {
                throw SessionExpiredException("校园卡登录已过期")
            }
            return CampusCardApiJson.parse(body)
                ?: throw PageParseException("校园码接口返回格式异常")
        }
    }

    private fun requireSuccess(response: CampusCardApiResponse) {
        if (response.success) return
        val message = response.message.orEmpty()
        if (message.contains("登录") || message.contains("过期") || message.contains("重新")) {
            throw SessionExpiredException("校园卡登录已过期")
        }
        throw PageParseException(message.ifBlank { "校园码接口请求失败" })
    }

    private fun numericForQr(raw: String): String {
        val value = raw.trim().toBigDecimalOrNull() ?: return raw.trim()
        if (value.compareTo(BigDecimal("-1")) == 0) return "-1"
        return value.multiply(BigDecimal(100)).stripTrailingZeros().toPlainString()
    }

    private companion object {
        const val MAX_IMAGE_BYTES = 5 * 1024 * 1024
        const val PATH_REPLENISH = "/user/user/account/replenishQRcodeWithCycle"
        const val PATH_BALANCE = "/user/user/account/getAccountBalance"
        const val PATH_CREATE_FULL_CODE = "/user/createFullCode"
    }
}
