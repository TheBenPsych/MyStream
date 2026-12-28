package com.github.damontecres.wholphin.ui.discover

import com.github.damontecres.wholphin.services.AnimeCard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ben 2026-12-27: "Hide this" did nothing on Requests > Browse > Anime > Fantasy's Top 10 */
class HiddenAnimeTest {
    private val hidden = setOf("TV-456")

    @Test
    fun `hidden by the AniList number Tower knows`() {
        val anime = HiddenAnime(hidden, mapped = mapOf("al:21" to "TV-456", "al:22" to "TV-9"))
        assertTrue(anime.has(AnimeCard(id = 21, titles = listOf("One"))))
        assertFalse(anime.has(AnimeCard(id = 22, titles = listOf("Two"))))
    }

    @Test
    fun `hidden by the MyAnimeList number, on a card that came from MyAnimeList too`() {
        val anime = HiddenAnime(hidden, mapped = mapOf("mal:5" to "TV-456"))
        assertTrue(anime.has(AnimeCard(id = 21, idMal = 5, titles = listOf("One"))))
        assertTrue(anime.has(AnimeCard(id = -5, titles = listOf("One"))))
    }

    @Test
    fun `hidden when only opening the cover told what it is`() {
        val card = AnimeCard(id = 21, titles = listOf("One"))
        assertFalse(HiddenAnime(hidden).has(card))
        assertTrue(HiddenAnime(hidden, found = mapOf("al:21" to "TV-456")).has(card))
    }

    @Test
    fun `nothing hidden hides nothing, and a movie is not the show with its number`() {
        val card = AnimeCard(id = 21, titles = listOf("One"))
        assertFalse(HiddenAnime(emptySet(), mapped = mapOf("al:21" to "TV-456")).has(card))
        assertFalse(HiddenAnime(hidden, mapped = mapOf("al:21" to "MOVIE-456")).has(card))
    }
}
