package com.github.damontecres.wholphin.ui.search

import com.github.damontecres.wholphin.data.model.BaseItem
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class TestSearchRows {
    private fun mine(
        name: String,
        year: Int? = null,
        type: BaseItemKind = BaseItemKind.MOVIE,
    ) = BaseItem(BaseItemDto(id = UUID.randomUUID(), type = type, name = name, productionYear = year), false)

    private fun song(
        name: String,
        id: Long = 1,
    ) = SearchMusicAsk("song", id, name, "Someone", null, null, 5, "An album")

    private fun manga(name: String) = SearchReadAsk(true, "al:1", name, "Someone", 2001, null, null, null)

    private fun List<SearchRowData>.names(kind: SearchKind) = first { it.kind == kind }.lines.map { it.name }

    @Test
    fun `the very name goes first, then a film series in the order it came out`() {
        val found =
            SearchFound(
                "harbor",
                items = listOf(mine("Harbor Three", 2009), mine("Harbor One", 2001), mine("Winter Harbor", 1990), mine("The Harbor", 2020)),
            )
        assertEquals(
            listOf("The Harbor", "Harbor One", "Harbor Three", "Winter Harbor"),
            searchRows(found, kids = false).names(SearchKind.TITLES),
        )
    }

    @Test
    fun `what can be asked for is in the same row as your own`() {
        val found = SearchFound("berserk", books = emptyList(), read = listOf(manga("Berserk")), music = listOf(song("Berserk")))
        val rows = searchRows(found, kids = false)
        assertEquals(setOf(SearchKind.BOOKS, SearchKind.MUSIC), rows.map { it.kind }.toSet())
    }

    @Test
    fun `half a word does not put a song above the movies`() {
        val found = SearchFound("har", items = listOf(mine("Harbor One", 2001), mine("Har", type = BaseItemKind.AUDIO)))
        assertEquals(SearchKind.TITLES, searchRows(found, kids = false).first().kind)
    }

    @Test
    fun `kids get movies and shows only`() {
        val found =
            SearchFound(
                "harbor",
                items = listOf(mine("Harbor One"), mine("Harbor", type = BaseItemKind.AUDIO)),
                music = listOf(song("Harbor")),
            )
        assertEquals(listOf(SearchKind.TITLES), searchRows(found, kids = true).map { it.kind })
    }

    @Test
    fun `a slow answer joins at the end and moves nothing`() {
        val one = ResultLine.Item(mine("Harbor One"))
        val two = ResultLine.Item(mine("Harbor Two"))
        val new = ResultLine.Item(mine("Harbor"))
        val book = ResultLine.Ask(AskEntry.Read(manga("Harbor")))
        val shown = listOf(SearchRowData(SearchKind.TITLES, "Movies and shows", listOf(one, two)))
        val now =
            listOf(
                SearchRowData(SearchKind.BOOKS, "Books and manga", listOf(book)),
                SearchRowData(SearchKind.TITLES, "Movies and shows", listOf(new, one, two)),
            )
        val kept = keepPlaces(shown, now)
        assertEquals(listOf(SearchKind.TITLES, SearchKind.BOOKS), kept.map { it.kind })
        assertEquals(listOf(one, two, new), kept.first().lines)
    }

    @Test
    fun `a name that is nowhere was spelled wrong`() {
        assertFalse(SearchFound("harbur", items = listOf(mine("Harbor"))).spelledRight())
        assertTrue(SearchFound("harbor", items = listOf(mine("Winter Harbor"))).spelledRight())
        assertTrue(SearchFound("winter harb", items = listOf(mine("Winter Harbor"))).spelledRight())
        assertTrue(SearchFound("funny movies", plainWords = "Comedy").spelledRight())
    }

    @Test
    fun `accents and small words do not matter`() {
        assertEquals(Closeness.EXACT, Closeness.of("Amélie", "amelie"))
        assertEquals(Closeness.EXACT, Closeness.of("The Office", "office"))
        assertEquals(Closeness.STARTS, Closeness.of("Harbor Lights", "harbor"))
        assertEquals(Closeness.STARTS_PART, Closeness.of("Harbors", "harbor"))
        assertEquals(Closeness.NONE, Closeness.of("Lanterns", "harbor"))
    }
}
