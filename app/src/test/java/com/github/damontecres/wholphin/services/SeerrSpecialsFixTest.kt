package com.github.damontecres.wholphin.services

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class SeerrSpecialsFixTest {
    private fun media(
        status: Int,
        vararg seasons: Pair<Int, Int>,
    ): String {
        val list = seasons.map { (n, st) -> "{\"seasonNumber\":$n,\"status\":$st}" }
        return """{"mediaType":"tv","status":$status,"seasons":[${list.joinToString(",")}]}"""
    }

    private fun statusOf(text: String) =
        Json
            .parseToJsonElement(text)
            .jsonObject["results"]!!
            .jsonArray[0]
            .jsonObject["mediaInfo"]!!
            .jsonObject["status"]!!
            .jsonPrimitive.int

    @Test
    fun onlySpecialsMissingReadsAsHere() {
        val text = """{"results":[{"id":1,"mediaType":"tv","mediaInfo":${media(4, 0 to 4, 1 to 5, 2 to 5)}}]}"""
        assertEquals(5, statusOf(SeerrSpecialsFix.fix(text)))
    }

    @Test
    fun aRealSeasonMissingStaysPartly() {
        val text = """{"results":[{"id":1,"mediaType":"tv","mediaInfo":${media(4, 0 to 4, 1 to 5, 2 to 4)}}]}"""
        assertEquals(4, statusOf(SeerrSpecialsFix.fix(text)))
    }

    @Test
    fun specialsSeasonKeepsItsOwnStatus() {
        val fixed = SeerrSpecialsFix.fix(media(4, 0 to 4, 1 to 5))
        val s0 =
            Json
                .parseToJsonElement(fixed)
                .jsonObject["seasons"]!!
                .jsonArray[0]
                .jsonObject
        assertEquals(4, s0["status"]!!.jsonPrimitive.int)
    }

    @Test
    fun moviesAreLeftAlone() {
        val text = """{"mediaType":"movie","status":4,"seasons":[{"seasonNumber":1,"status":5}]}"""
        assertEquals(text, SeerrSpecialsFix.fix(text))
    }
}
