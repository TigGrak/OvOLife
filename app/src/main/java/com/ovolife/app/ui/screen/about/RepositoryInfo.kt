package com.ovolife.app.ui.screen.about

import android.content.Context
import com.sztu.life.net.HttpClients
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request

internal const val REPOSITORY = "https://github.com/TigGrak/OvOLife"

internal data class RepositoryInfo(val stars: Int, val branch: String) {
    val sourceUrl get() = REPOSITORY.toHttpUrl().newBuilder()
        .addPathSegment("tree").addPathSegments(branch).build().toString()
}

internal fun parseRepositoryInfo(body: String): RepositoryInfo? = runCatching {
    val json = Json.parseToJsonElement(body).jsonObject
    val count = json["stargazers_count"]?.jsonPrimitive?.intOrNull ?: return null
    val branch = json["default_branch"]?.jsonPrimitive?.takeIf { it.isString }?.content ?: return null
    if (count < 0 || branch.isBlank() || branch.contains("..")) return null
    RepositoryInfo(count, branch)
}.getOrNull()

private val publicClient by lazy { HttpClients.base() }

internal suspend fun loadRepositoryInfo(context: Context, online: Boolean, show: (RepositoryInfo) -> Unit) {
    val prefs = context.getSharedPreferences("github_repository", Context.MODE_PRIVATE)
    val cached = withContext(Dispatchers.IO) {
        val stars = prefs.getInt("stars", -1)
        if (stars < 0) null else RepositoryInfo(stars, prefs.getString("branch", null) ?: "main")
    }
    if (cached != null) {
        show(cached)
        val age = System.currentTimeMillis() - prefs.getLong("updated", 0L)
        if (age in 0 until TimeUnit.MINUTES.toMillis(15)) return
    }
    if (!online) return
    val info = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("https://api.github.com/repos/TigGrak/OvOLife")
            .header("User-Agent", "OvOLife").build()
        runCatching {
            val call = publicClient.newCall(request)
            call.timeout().timeout(6, TimeUnit.SECONDS)
            call.execute().use { response ->
                if (response.isSuccessful) parseRepositoryInfo(response.body.string()) else null
            }
        }.getOrNull()
    } ?: return
    prefs.edit().putInt("stars", info.stars).putString("branch", info.branch)
        .putLong("updated", System.currentTimeMillis()).apply()
    show(info)
}
