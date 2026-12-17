package com.github.damontecres.wholphin.services

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Interceptor
import okhttp3.ResponseBody.Companion.toResponseBody
import timber.log.Timber

/**
 * Ben 2026-12-17: "all my shows now show missing content since we added specials". Tower turns on Seerr's
 * special episodes switch (so Specials can be asked for), and from then on Seerr counts Season 0 too: every show
 * missing a special became "partly here", so Glowfin said "Missing episodes" / "Some of it is on Glowfin" on
 * shows that have every real episode. Glowfin now reads a show as fully here when every real season (1 and up)
 * is here, whatever Season 0 says. Season 0's own status is left alone, so the Specials choice still shows it.
 */
object SeerrSpecialsFix {
    private const val PARTLY = 4
    private const val HERE = 5
    private val json = Json { ignoreUnknownKeys = true }

    val interceptor =
        Interceptor { chain ->
            val request = chain.request()
            val path = request.url.encodedPath
            if (request.method != "GET" || !(path.contains("/jellyseerr") || path.contains("/api/v1/"))) {
                return@Interceptor chain.proceed(request)
            }
            val response = chain.proceed(request)
            val body = response.body
            val type = body.contentType()
            if (!response.isSuccessful || type?.subtype?.contains("json") != true) return@Interceptor response
            val text = body.string()
            val fixed =
                try {
                    fix(text)
                } catch (ex: Exception) {
                    Timber.w(ex, "Seerr specials fix: could not read the answer")
                    text
                }
            response.newBuilder().body(fixed.toResponseBody(type)).build()
        }

    /** The same answer, with shows that only miss specials read as fully here. Unchanged text when nothing moved. */
    fun fix(text: String): String {
        if (!text.contains("\"seasons\"")) return text
        val before = json.parseToJsonElement(text)
        val after = walk(before)
        return if (after == before) text else after.toString()
    }

    private fun walk(e: JsonElement): JsonElement =
        when (e) {
            is JsonArray -> JsonArray(e.map { walk(it) })
            is JsonObject -> fixMedia(JsonObject(e.mapValues { (_, v) -> walk(v) }))
            else -> e
        }

    private fun fixMedia(o: JsonObject): JsonObject {
        if ((o["mediaType"] as? JsonPrimitive)?.contentOrNull != "tv") return o
        val seasons = (o["seasons"] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: return o
        val real = seasons.filter { (it["seasonNumber"].int() ?: 0) > 0 }
        if (real.isEmpty()) return o
        var out = o
        for ((key, seasonKey) in listOf("status" to "status", "status4k" to "status4k")) {
            if (o[key].int() != PARTLY) continue
            if (real.all { it[seasonKey].int() == HERE }) out = JsonObject(out + (key to JsonPrimitive(HERE)))
        }
        return out
    }

    private fun JsonElement?.int(): Int? = (this as? JsonPrimitive)?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() }
}
