package com.sztu.life.timetable.sync

import com.ovolife.app.templateApp
import com.sztu.life.net.HttpClients
import com.sztu.life.net.SztuUrls
import com.sztu.life.timetable.data.FeaturePreferencesStore
import com.sztu.life.timetable.domain.WeekMath
import okhttp3.Request

/** Fetches and validates the semester calendar, caching the last good body + ETag. */
object SemesterApi {

    private const val PREFS = "sztu_semester_cache"
    private const val KEY_BODY = "body"
    private const val KEY_ETAG = "etag"

    fun syncBaseline(services: com.sztu.life.SztuServices) = syncBaseline(services.featurePreferences)

    fun syncBaseline(preferences: FeaturePreferencesStore) {
        val prefs = templateApp.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
        val snapshot = prefs.all
        val cached = snapshot[KEY_BODY] as? String
        val etag = snapshot[KEY_ETAG] as? String
        val request = Request.Builder()
            .url(SztuUrls.SEMESTERS_URL)
            .header("Accept", "application/json")
            .apply { if (!etag.isNullOrBlank()) header("If-None-Match", etag) }
            .build()
        runCatching {
            HttpClients.base().newCall(request).execute().use { response ->
                if (response.code != 304 && !response.isSuccessful) return@use
                val responseBody = if (response.isSuccessful) response.body?.string() else null
                val resolved = SemesterCalendar.resolveResponse(responseBody, cached, WeekMath.today())
                if (resolved.cacheResponse && responseBody != null) {
                    prefs.edit()
                        .putString(KEY_BODY, responseBody)
                        .putString(KEY_ETAG, response.header("ETag"))
                        .apply()
                }
                val semester = resolved.current ?: return@use
                preferences.update {
                    it.copy(calendarSemesterId = semester.id, calendarSemesterStart = semester.firstMonday.toString())
                }
            }
        }
    }
}
