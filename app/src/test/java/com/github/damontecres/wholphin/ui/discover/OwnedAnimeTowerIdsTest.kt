package com.github.damontecres.wholphin.ui.discover

import com.github.damontecres.wholphin.services.AnimeCard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ben 2026-12-08: Sword Art Online Ordinal Scale had the yellow "not on Glowfin" dot on Requests > Anime, then
 * opened on Watch now. A card whose TMDB title (from Tower's anime id list) is on Glowfin must count as here,
 * even when its name doesn't match anything in the anime libraries.
 */
class OwnedAnimeTowerIdsTest {
    private val ordinalScale =
        AnimeCard(id = 21507, idMal = 31765, titles = listOf("Sword Art Online the Movie: Ordinal Scale"), format = "MOVIE", year = 2017)

    @Test
    fun movieOnGlowfinByTmdbCountsAsHere() {
        val owned =
            OwnedAnime(
                emptySet(),
                emptySet(),
                emptySet(),
                library = setOf("MOVIE-413594"),
                mapped =
                    mapOf("mal:31765" to "MOVIE-413594"),
            )
        assertTrue(owned.has(ordinalScale))
    }

    @Test
    fun aniListIdWorksToo() {
        val owned =
            OwnedAnime(
                emptySet(),
                emptySet(),
                emptySet(),
                library = setOf("MOVIE-413594"),
                mapped =
                    mapOf("al:21507" to "MOVIE-413594"),
            )
        assertTrue(owned.has(ordinalScale))
    }

    @Test
    fun mappedButNotOnGlowfinStaysAskable() {
        val owned =
            OwnedAnime(emptySet(), emptySet(), emptySet(), library = setOf("MOVIE-1"), mapped = mapOf("mal:31765" to "MOVIE-413594"))
        assertFalse(owned.has(ordinalScale))
    }

    @Test
    fun malOnlyCardUsesItsMalNumber() {
        val malCard = AnimeCard(id = -31765, titles = listOf("Gekijouban Sword Art Online"), format = "MOVIE")
        val owned =
            OwnedAnime(
                emptySet(),
                emptySet(),
                emptySet(),
                library = setOf("MOVIE-413594"),
                mapped =
                    mapOf("mal:31765" to "MOVIE-413594"),
            )
        assertTrue(owned.has(malCard))
    }
}
