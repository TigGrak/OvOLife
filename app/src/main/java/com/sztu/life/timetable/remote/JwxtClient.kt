package com.sztu.life.timetable.remote

import com.sztu.life.net.JwxtHtml
import com.sztu.life.net.PageParseException
import com.sztu.life.net.SessionExpiredException
import com.sztu.life.net.SztuUrls
import com.sztu.life.timetable.importer.SztuExamImporter
import com.sztu.life.timetable.importer.StudyProgressParser
import com.sztu.life.timetable.importer.TrainingPlanParser
import com.sztu.life.timetable.importer.SelectionResultsParser
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.StudyProgress
import com.sztu.life.timetable.model.Timetable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import kotlin.coroutines.resumeWithException
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Fetches the timetable and exam pages with the session cookie extracted from the visible login. */
internal class JwxtClient(
    private val client: OkHttpClient,
    private val baseUrl: String = SztuUrls.JWXT_BASE,
) {
    data class Result(val timetable: Timetable, val examsConfirmed: Boolean, val planRead: Boolean, val selectionsRead: Boolean)

    data class EnrichedPlan(val timetable: Timetable, val complete: Boolean)
    data class EnrichedCourses(val timetable: Timetable, val planRead: Boolean, val selectionsRead: Boolean)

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
        val enriched = enrichCourses(timetable)
        val source = enriched.timetable
        Result(
            source.copy(courses = source.courses + exams.orEmpty()),
            examsConfirmed = exams != null,
            planRead = enriched.planRead,
            selectionsRead = enriched.selectionsRead,
        )
    }

    internal suspend fun enrichCourses(timetable: Timetable): EnrichedCourses {
        val selection = try {
            readSelectionResults(timetable.term)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            null
        }
        val selected = selection?.entries?.let { SelectionResultsParser.enrich(timetable, it) } ?: timetable
        val plan = enrichWithTrainingPlan(selected)
        return EnrichedCourses(plan?.timetable ?: selected, plan?.complete == true, selection?.complete == true)
    }

    private suspend fun readSelectionResults(term: String): SelectionResultsParser.Page? {
        if (term.isBlank()) return null
        val endpoint = SztuUrls.JWXT_SELECTION_LIST.toHttpUrl()
        suspend fun read(request: Request): SelectionResultsParser.Page? {
            val call = client.newCall(request)
            call.timeout().timeout(6, TimeUnit.SECONDS)
            return call.readResponse { response ->
                val actual = response.request.url
                if (!response.isSuccessful || actual.host != endpoint.host || actual.scheme != endpoint.scheme ||
                    actual.port != endpoint.port || actual.encodedPath != endpoint.encodedPath
                ) return@readResponse null
                val body = response.peekBody(1_048_577)
                if (body.contentLength() > 1_048_576) return@readResponse null
                SelectionResultsParser.parse(body.string(), term, termRequested = true)
            }
        }
        val request = Request.Builder().url(endpoint).header("Referer", SztuUrls.JWXT_SELECTION_RESULTS)
            .header("X-Requested-With", "XMLHttpRequest")
        return read(request.post(FormBody.Builder().add("xnxqid", term).build()).build())
    }

    /** An optional lookup. Failure must not discard the timetable or expire an otherwise valid session. */
    suspend fun enrichWithTrainingPlan(timetable: Timetable): EnrichedPlan? {
        val plan = try {
            readTrainingPlan()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            return null
        } ?: return null
        return EnrichedPlan(TrainingPlanParser.enrich(timetable, plan.entries), plan.complete)
    }

    suspend fun fetchTrainingPlan(): TrainingPlanParser.Plan? = readTrainingPlan()

    private suspend fun readTrainingPlan(): TrainingPlanParser.Plan? {
        val request = Request.Builder()
            .url(SztuUrls.JWXT_TRAINING_PLAN)
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Referer", SztuUrls.JWXT_TIMETABLE)
            .build()
        val call = client.newCall(request)
        call.timeout().timeout(6, TimeUnit.SECONDS)
        return call.readResponse { response ->
                val url = response.request.url.toString()
                val expected = request.url
                val actual = response.request.url
                if (response.code == 401 || JwxtHtml.isLoginPage(url, "")) throw SessionExpiredException()
                if (!response.isSuccessful || actual.scheme != expected.scheme || actual.host != expected.host ||
                    actual.port != expected.port || actual.encodedPath != expected.encodedPath) return@readResponse null
                val body = response.peekBody(1_048_577)
                if (body.contentLength() > 1_048_576) return@readResponse null
                val html = body.string()
                if (JwxtHtml.isLoginPage(url, html)) throw SessionExpiredException()
                TrainingPlanParser.parse(html)
        }
    }

    suspend fun fetchStudyProgress(): StudyProgress? {
        val index = (baseUrl + SztuUrls.JWXT_STUDY_PROGRESS_INDEX).toHttpUrl()
        val indexRequest = Request.Builder().url(index)
            .header("Referer", "$baseUrl/jsxsd/framework/xsMain.htmlx").build()
        val fields = StudyProgressParser.detailFields(readProgressHtml(indexRequest)) ?: return null
        val body = FormBody.Builder().apply { fields.forEach { (key, value) -> add(key, value) } }.build()
        val detailRequest = Request.Builder().url(baseUrl + SztuUrls.JWXT_STUDY_PROGRESS_DETAIL)
            .header("Referer", index.toString()).post(body).build()
        return StudyProgressParser.parse(readProgressHtml(detailRequest))
    }

    private suspend fun readProgressHtml(request: Request): String {
        val call = client.newCall(request.newBuilder().header("Accept", "text/html,application/xhtml+xml").build())
        call.timeout().timeout(12, TimeUnit.SECONDS)
        return call.readResponse { response ->
            val actual = response.request.url
            if (response.code == 401 || JwxtHtml.isLoginPage(actual.toString(), "")) throw SessionExpiredException()
            if (!response.isSuccessful || actual != request.url) throw IOException("Unexpected study progress response")
            val body = response.peekBody(4_194_305)
            if (body.contentLength() > 4_194_304) throw IOException("Study progress response too large")
            val html = body.string()
            if (JwxtHtml.isLoginPage(actual.toString(), html)) throw SessionExpiredException()
            html
        }
    }

    suspend fun verifyAcademicSession() {
        val request = Request.Builder().url(baseUrl + SztuUrls.JWXT_STUDY_PROGRESS_INDEX).build()
        try {
            // The protected index can confirm accounts with no timetable for the current term.
            if (StudyProgressParser.detailFields(readProgressHtml(request)) != null) return
        } catch (error: SessionExpiredException) {
            throw error
        } catch (_: IOException) {
            // Fall back to the standard academic route if the report module is unavailable.
        }
        fetchTimetable(termHint = "", firstMondayFallback = "", timeoutSeconds = 12)
    }

    private suspend fun fetchTimetable(termHint: String, firstMondayFallback: String, timeoutSeconds: Long? = null): Timetable {
        val request = Request.Builder()
            .url(SztuUrls.JWXT_TIMETABLE)
            .header("Referer", "$baseUrl/jsxsd/")
            .header("Accept", "text/html,application/xhtml+xml")
            .build()
        val (finalUrl, html) = execute(request, timeoutSeconds)
        if (JwxtHtml.isLoginPage(finalUrl, html)) throw SessionExpiredException()
        return JwxtHtml.parseTimetable(html, firstMondayFallback, termHint)
            ?: throw PageParseException("教务页面没有解析到课程，请确认已登录并打开课表页")
    }

    internal suspend fun fetchExams(term: String, firstMonday: String): List<Course>? {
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
        val exams = try {
            readExams(post, firstMonday)
        } catch (expired: SessionExpiredException) {
            throw expired
        } catch (_: IOException) {
            null
        }
        return exams ?: run {
            val queryUrl = SztuUrls.JWXT_EXAMS.toHttpUrl().newBuilder()
                .addQueryParameter("xnxqid", term)
                .build()
            val query = Request.Builder()
                .url(queryUrl)
                .header("Referer", "$baseUrl/jsxsd/xsks/xsksap_list")
                .build()
            readExams(query, firstMonday)
        }
    }

    private suspend fun readExams(request: Request, firstMonday: String): List<Course>? {
        val (url, html) = execute(request, timeoutSeconds = 8)
        if (JwxtHtml.isLoginPage(url, html)) throw SessionExpiredException()
        return parseExams(html, firstMonday)
    }

    private fun parseExams(html: String, firstMonday: String): List<Course>? =
        SztuExamImporter.parseConfirmedRows(JwxtHtml.extractExamRows(html, requireExamTable = true), firstMonday)

    private suspend fun execute(request: Request, timeoutSeconds: Long? = null): Pair<String, String> {
        val call = client.newCall(request)
        timeoutSeconds?.let { call.timeout().timeout(it, TimeUnit.SECONDS) }
        return call.readResponse { response ->
            if (response.code == 401) throw SessionExpiredException()
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            response.request.url.toString() to response.body?.string().orEmpty()
        }
    }
}

/** Keep the call cancellable until its body has been read and closed. */
private suspend fun <T> Call.readResponse(read: (Response) -> T): T =
    suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                val result = runCatching { response.use(read) }
                continuation.resumeWith(result)
            }
        })
    }
