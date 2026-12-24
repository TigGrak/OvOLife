package com.sztu.life.timetable.remote

import com.sztu.life.net.JwxtHtml
import com.sztu.life.net.PageParseException
import com.sztu.life.net.SessionExpiredException
import com.sztu.life.net.SztuUrls
import com.sztu.life.timetable.importer.SztuExamImporter
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** Fetches the timetable and exam pages with the session cookie extracted from the visible login. */
internal class JwxtClient(
    private val client: OkHttpClient,
    private val baseUrl: String = SztuUrls.JWXT_BASE,
) {
    data class Result(val timetable: Timetable, val examsConfirmed: Boolean)

    suspend fun fetch(
        firstMondayFallback: String = "",
        termHint: String = "",
    ): Result = withContext(Dispatchers.IO) {
        val timetable = fetchTimetable(termHint, firstMondayFallback)
        val exams = try {
            fetchExams(timetable.term, firstMondayFallback.ifBlank { timetable.firstMonday })
        } catch (e: SessionExpiredException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        Result(timetable.copy(courses = timetable.courses + exams.orEmpty()), examsConfirmed = exams != null)
    }

    private fun fetchTimetable(termHint: String, firstMondayFallback: String): Timetable {
        val request = Request.Builder()
            .url(SztuUrls.JWXT_TIMETABLE)
            .header("Referer", "$baseUrl/jsxsd/")
            .header("Accept", "text/html,application/xhtml+xml")
            .build()
        val (finalUrl, html) = execute(request)
        if (JwxtHtml.isLoginPage(finalUrl, html)) throw SessionExpiredException()
        return JwxtHtml.parseTimetable(html, firstMondayFallback, termHint)
            ?: throw PageParseException("教务页面没有解析到课程，请确认已登录并打开课表页")
    }

    private fun fetchExams(term: String, firstMonday: String): List<Course>? {
        if (term.isBlank()) return null
        val body = FormBody.Builder()
            .add("xqlbmc", "")
            .add("sxxnxq", "")
            .add("dqxnxq", "")
            .add("ckbz", "")
            .add("xnxqid", term)
            .add("xqlb", "")
            .add("key", "")
            .build()
        val post = Request.Builder()
            .url(SztuUrls.JWXT_EXAMS)
            .header("Referer", "$baseUrl/jsxsd/xsks/xsksap_query")
            .post(body)
            .build()
        val (finalUrl, html) = execute(post)
        if (JwxtHtml.isLoginPage(finalUrl, html)) throw SessionExpiredException()
        return parseExams(html, firstMonday) ?: run {
            val queryUrl = SztuUrls.JWXT_EXAMS.toHttpUrl().newBuilder()
                .addQueryParameter("xnxqid", term)
                .build()
            val query = Request.Builder()
                .url(queryUrl)
                .header("Referer", "$baseUrl/jsxsd/xsks/xsksap_list")
                .build()
            val (queryFinalUrl, queryHtml) = execute(query)
            if (JwxtHtml.isLoginPage(queryFinalUrl, queryHtml)) throw SessionExpiredException()
            parseExams(queryHtml, firstMonday)
        }
    }

    private fun parseExams(html: String, firstMonday: String): List<Course>? =
        SztuExamImporter.parseConfirmedRows(JwxtHtml.extractExamRows(html, requireExamTable = true), firstMonday)

    private fun execute(request: Request): Pair<String, String> {
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            return response.request.url.toString() to response.body?.string().orEmpty()
        }
    }
}
