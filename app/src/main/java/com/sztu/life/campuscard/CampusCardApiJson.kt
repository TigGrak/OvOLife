package com.sztu.life.campuscard

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

data class CampusCardApiResponse(
    val success: Boolean,
    val message: String?,
    val obj: JsonElement?,
)

/** Parsers for the JSON envelopes returned by the campus-card page's own AJAX endpoints. */
object CampusCardApiJson {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parse(body: String): CampusCardApiResponse? {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val ret = root["ret"]
        val success = when (ret) {
            is JsonPrimitive -> ret.booleanOrNull == true ||
                ret.contentOrNull.equals("1") ||
                ret.contentOrNull.equals("true", ignoreCase = true)
            else -> false
        }
        val message = (root["msg"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        return CampusCardApiResponse(success = success, message = message, obj = root["obj"])
    }

    fun codes(response: CampusCardApiResponse): List<String> {
        val obj = response.obj as? JsonObject ?: return emptyList()
        val codeVos = obj["codeVos"] as? JsonArray ?: return emptyList()
        return codeVos.mapNotNull { entry ->
            val item = entry as? JsonObject ?: return@mapNotNull null
            (item["code"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        }
    }

    fun scalar(response: CampusCardApiResponse): String? =
        (response.obj as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
}
