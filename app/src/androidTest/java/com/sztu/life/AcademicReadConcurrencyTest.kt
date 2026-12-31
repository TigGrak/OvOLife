package com.sztu.life

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import com.sztu.life.net.SessionExpiredException
import com.sztu.life.net.SztuUrls
import com.sztu.life.session.SessionKind
import com.sztu.life.timetable.remote.JwxtClient
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AcademicReadConcurrencyTest {
    @Test fun slowReadDoesNotBlockAnotherPageAndCannotReturnAcrossAccountSwitch() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val prefix = "academic_read_fixture_${UUID.randomUUID()}_"
        val usedPrefs = mutableSetOf<String>()
        val context = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String, mode: Int) =
                app.getSharedPreferences(prefix + name, mode).also { usedPrefs += prefix + name }
        }
        val fixtureScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val services = SztuServices(context, fixtureScope)
        val kind = SessionKind.TIMETABLE
        services.consent.answer(true)
        services.sessions.saveAuthenticated(kind, "session=one", "fixture-one")
        val started = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val client = JwxtClient(OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val html = if (request.url.encodedPath == SztuUrls.JWXT_STUDY_PROGRESS_INDEX) {
                started.complete(Unit)
                check(release.await(10, TimeUnit.SECONDS))
                ""
            } else {
                """<table id="dataList"><tr><th>开课学期</th><th>课程名称</th><th>课程编号</th>
                    <th>开课单位</th><th>学分</th><th>课程属性</th></tr></table>"""
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200)
                .message("Fixture").body(html.toResponseBody()).build()
        }.build())
        try {
            withTimeout(5000) {
                val slow = async {
                    try {
                        services.readAcademicPage(null) { client.fetchStudyProgress() }
                        false
                    } catch (_: SessionExpiredException) {
                        true
                    }
                }
                started.await()
                val plan = services.readAcademicPage(null) { client.fetchTrainingPlan() }
                assertEquals(true, plan?.complete)
                services.sessions.saveAuthenticated(kind, "session=two", "fixture-two")
                release.countDown()
                assertTrue(slow.await())
            }
        } finally {
            release.countDown()
            fixtureScope.cancel()
            usedPrefs.forEach(app::deleteSharedPreferences)
        }
    }
}
