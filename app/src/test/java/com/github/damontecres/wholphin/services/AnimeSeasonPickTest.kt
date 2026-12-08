package com.github.damontecres.wholphin.services

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.LocalDate

/** Ben 2026-12-07: "This season" follows MyAnimeList's seasons, and Tower's row cards read as AnimeCards */
class AnimeSeasonPickTest {
    @Test
    fun decemberIsStillFall() {
        assertEquals(AnimeSeasonPick(AnimeQuarter.FALL, 2026), AnimeSeasonPick.now(LocalDate.of(2026, 12, 8)))
    }

    @Test
    fun seasonsFollowMyAnimeList() {
        assertEquals(AnimeSeasonPick(AnimeQuarter.WINTER, 2027), AnimeSeasonPick.now(LocalDate.of(2027, 1, 2)))
        assertEquals(AnimeSeasonPick(AnimeQuarter.WINTER, 2027), AnimeSeasonPick.now(LocalDate.of(2027, 3, 31)))
        assertEquals(AnimeSeasonPick(AnimeQuarter.SPRING, 2027), AnimeSeasonPick.now(LocalDate.of(2027, 4, 1)))
        assertEquals(AnimeSeasonPick(AnimeQuarter.SUMMER, 2027), AnimeSeasonPick.now(LocalDate.of(2027, 9, 30)))
        assertEquals(AnimeSeasonPick(AnimeQuarter.FALL, 2027), AnimeSeasonPick.now(LocalDate.of(2027, 10, 1)))
    }

    @Test
    fun nextAndLastSeason() {
        val now = AnimeSeasonPick.now(LocalDate.of(2026, 12, 8))
        assertEquals(AnimeSeasonPick(AnimeQuarter.WINTER, 2027), now.next())
        assertEquals(AnimeSeasonPick(AnimeQuarter.SUMMER, 2026), now.previous())
    }

    @Test
    fun towerCardsRead() {
        val text =
            """[{"id": -5, "idMal": 5, "titles": ["Foo"], "format": "TV", "year": null, "score": 81, "malScore": 8.12,
            "popularity": 10, "episodes": null, "nextEpisode": 4, "status": "RELEASING", "cover": "http://c",
            "genres": ["Action"], "later": false, "banner": null, "story": "Hi"}]"""
        val json =
            Json {
                ignoreUnknownKeys = true
                coerceInputValues = true
            }
        val card = json.decodeFromString(ListSerializer(AnimeCard.serializer()), text).single()
        assertEquals(5, card.malId)
        assertEquals("Ep 3 out", card.airingLine)
        assertFalse(card.later)
    }
}
