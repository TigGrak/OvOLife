package com.sztu.life.timetable.sync

import android.content.Context
import com.sztu.life.SztuServices
import com.sztu.life.timetable.domain.WeekMath
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Fetches the semester calendar and stores the current first Monday as the baseline. */
object SemesterApi {

    private const val URL = "https://ovolife.pages.dev/semesters.json"

    fun syncBaseline(context: Context, services: SztuServices) {
        val body = runCatching {
            val conn = URL(URL).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.requestMethod = "GET"
            if (conn.responseCode != 200) return
            conn.inputStream.bufferedReader().use { it.readText() }
        }.getOrNull() ?: return

        val firstMonday = runCatching {
            val semesters = JSONObject(body).optJSONArray("semesters") ?: return
            val today = WeekMath.today().toString()
            for (i in 0 until semesters.length()) {
                val item = semesters.optJSONObject(i) ?: continue
                val start = item.optString("startDate")
                val end = item.optString("endDate")
                if (start.isNotBlank() && end.isNotBlank() && today in start..end) {
                    return@runCatching item.optString("firstMonday").takeIf { it.isNotBlank() }
                }
            }
            null
        }.getOrNull() ?: return

        services.featurePreferences.update { it.copy(semesterStart = firstMonday) }
    }
}
