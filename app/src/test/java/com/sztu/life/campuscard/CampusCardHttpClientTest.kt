package com.sztu.life.campuscard

import kotlinx.coroutines.runBlocking
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class CampusCardHttpClientTest {

    private data class RecordedRequest(
        val path: String,
        val method: String,
        val form: Map<String, String>,
        val requestedWith: String?,
    )

    private fun fixture(): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/campus_card_real_sanitized.html")) {
            "Missing campus fixture"
        }.bufferedReader().use { it.readText() }

    @Test
    fun nativeQrFlowUsesTheQueuedCodesAndPageConstants() = runBlocking {
        val html = fixture()
        val config = requireNotNull(CampusCardHtml.parseQrShellConfig(html))
        val recorded = mutableListOf<RecordedRequest>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                val form = (request.body as? FormBody)?.let { body ->
                    buildMap {
                        for (index in 0 until body.size) put(body.name(index), body.value(index))
                    }
                }.orEmpty()
                recorded += RecordedRequest(
                    path = request.url.encodedPath,
                    method = request.method,
                    form = form,
                    requestedWith = request.header("X-Requested-With"),
                )
                val responseBody = when (request.url.encodedPath) {
                    "/user/showQRcode" -> html
                    "/user/user/account/replenishQRcodeWithCycle" ->
                        """{"ret":true,"obj":{"codeVos":[{"code":"code-one"},{"code":"code-two"}]}}"""
                    "/user/user/account/getAccountBalance" -> """{"ret":true,"obj":"12.34"}"""
                    "/user/createFullCode" -> """{"ret":true,"obj":"RFT://full-code"}"""
                    else -> error("unexpected request: ${request.url}")
                }
                val mediaType = if (request.url.encodedPath == "/user/showQRcode") {
                    "text/html".toMediaType()
                } else {
                    "application/json".toMediaType()
                }
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(responseBody.toResponseBody(mediaType))
                    .build()
            }
            .build()
        val cache = CampusCardCodeCache()
        val now = LocalDateTime.of(2026, 12, 16, 18, 30)
        val http = CampusCardHttpClient(
            client = client,
            codeCache = cache,
            now = { now },
            qrEncoder = { content -> "encoded:$content" },
        )

        val first = http.fetch()
        assertEquals("¥ 12.34", first.balance)
        assertEquals("encoded:RFT://full-code", first.qrImageBase64)

        val second = http.fetch()
        assertEquals("encoded:RFT://full-code", second.qrImageBase64)

        val replenish = recorded.filter { it.path == "/user/user/account/replenishQRcodeWithCycle" }
        assertEquals(1, replenish.size)
        assertEquals("2026121610", replenish.single().form["strDate"])

        val create = recorded.filter { it.path == "/user/createFullCode" }
        assertEquals(2, create.size)
        assertEquals("code-one", create[0].form["codeA"])
        assertEquals("code-two", create[1].form["codeA"])
        assertEquals("10", create[0].form["cycleNo"])
        assertEquals("1234", create[0].form["balance"])
        assertEquals("20000", create[0].form["limit"])
        assertEquals("0", create[0].form["status"])
        assertEquals(config.cCode, create[0].form["cCode"])
        assertEquals("RFT://", create[0].form["qrcodeProtocolHeader"])
        assertTrue(recorded.filter { it.method == "POST" }.all { it.requestedWith == "XMLHttpRequest" })
    }
}
