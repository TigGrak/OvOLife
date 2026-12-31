package com.sztu.life.timetable.remote

import com.sztu.life.net.HttpClients
import com.sztu.life.net.SessionCookieJar
import com.sztu.life.net.SessionExpiredException
import com.sztu.life.session.SessionKind
import com.sztu.life.session.SessionPersistence
import com.sztu.life.timetable.data.FeaturePreferencesStore
import com.sztu.life.timetable.data.TimetableStore
import com.sztu.life.timetable.data.TimetableChanges
import com.sztu.life.timetable.model.Timetable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

sealed interface TimetableRefreshResult {
    data class Success(val timetable: Timetable, val previous: Timetable, val changes: TimetableChanges) : TimetableRefreshResult
    data object Superseded : TimetableRefreshResult
    data object SessionExpired : TimetableRefreshResult
    data object Failure : TimetableRefreshResult
}

/**
 * Native HTTP timetable refresh. The session cookie was obtained from the visible login WebView
 * and stored encrypted per service; no password is used here and no hidden WebView is involved.
 */
class TimetableImporter(
    private val store: TimetableStore,
    private val preferences: FeaturePreferencesStore,
    private val sessions: SessionPersistence,
    private val baseClient: OkHttpClient = HttpClients.base(),
    private val allowed: () -> Boolean = { true },
) {
    suspend fun refresh(): TimetableRefreshResult = withContext(Dispatchers.IO) {
        if (!allowed()) return@withContext TimetableRefreshResult.Superseded
        val generation = store.generation()
        if (!sessions.has(SessionKind.TIMETABLE)) return@withContext TimetableRefreshResult.SessionExpired
        val source = sessions.timetableScope()
        val jar = SessionCookieJar(sessions, SessionKind.TIMETABLE)
        val client = baseClient.newBuilder().cookieJar(jar).build()
        try {
            val fetched = JwxtClient(client).fetch()
            val timetable = fetched.timetable.copy(accountScope = source)
            ensureActive()
            val saved = synchronized(SessionKind.TIMETABLE) {
                if (allowed() && sessions.has(SessionKind.TIMETABLE) && sessions.timetableScope() == source) {
                    store.saveIfCurrent(
                        timetable, generation, examsConfirmed = fetched.examsConfirmed,
                        planRead = fetched.planRead, selectionsRead = fetched.selectionsRead,
                    )
                } else null
            } ?: return@withContext TimetableRefreshResult.Superseded
            if (allowed()) runCatching { com.sztu.life.timetable.sync.SemesterApi.syncBaseline(preferences) }
            TimetableRefreshResult.Success(saved.saved, saved.before, saved.changes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SessionExpiredException) {
            TimetableRefreshResult.SessionExpired
        } catch (e: Exception) {
            android.util.Log.w("TimetableRefresh", "Refresh failed: ${e.javaClass.simpleName}")
            TimetableRefreshResult.Failure
        }
    }

    internal suspend fun enrichManualImport(timetable: Timetable, capturedCookie: String): JwxtClient.EnrichedCourses? =
        withContext(Dispatchers.IO) {
            if (!allowed()) return@withContext null
            val temporarySession = object : SessionPersistence {
                private var cookie: String? = capturedCookie
                override fun load(kind: SessionKind) = cookie.takeIf { kind == SessionKind.TIMETABLE }
                override fun save(kind: SessionKind, cookieHeader: String) {
                    if (kind == SessionKind.TIMETABLE) cookie = cookieHeader
                }
                override fun clear(kind: SessionKind) {
                    if (kind == SessionKind.TIMETABLE) cookie = null
                }
            }
            val client = baseClient.newBuilder().cookieJar(SessionCookieJar(temporarySession, SessionKind.TIMETABLE)).build()
            JwxtClient(client).enrichCourses(timetable)
        }

    internal suspend fun loadTrainingPlan(): com.sztu.life.timetable.importer.TrainingPlanParser.Plan? =
        readAcademicPage { it.fetchTrainingPlan() }

    internal suspend fun loadStudyProgress() = readAcademicPage(JwxtClient::fetchStudyProgress)

    internal suspend fun verifyAcademicSession() = readAcademicPage(JwxtClient::verifyAcademicSession)

    private suspend fun <T> readAcademicPage(fetch: suspend (JwxtClient) -> T): T = withContext(Dispatchers.IO) {
        if (!allowed() || !sessions.has(SessionKind.TIMETABLE)) throw SessionExpiredException()
        val account = sessions.timetableScope()
        val client = baseClient.newBuilder()
            .cookieJar(SessionCookieJar(sessions, SessionKind.TIMETABLE)).build()
        val result = fetch(JwxtClient(client))
        ensureActive()
        if (!allowed() || !sessions.has(SessionKind.TIMETABLE) || sessions.timetableScope() != account) {
            throw SessionExpiredException()
        }
        result
    }
}
