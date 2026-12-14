package com.sztu.life.campuscard

import android.util.Base64
import com.sztu.life.net.PageParseException
import com.sztu.life.net.SessionExpiredException
import com.sztu.life.net.SztuUrls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

data class CampusCardSnapshot(
    val balance: String,
    val qrImageBase64: String,
)

/** Native HTTP campus-card refresh using the session cookie saved after visible WebView login. */
class CampusCardHttpClient(
    private val client: OkHttpClient,
    private val baseUrl: String = SztuUrls.CAMPUS_BASE,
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
                ?: throw PageParseException("没有找到校园码图片，请重新登录或在网页中打开")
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

    private companion object {
        const val MAX_IMAGE_BYTES = 5 * 1024 * 1024
    }
}
