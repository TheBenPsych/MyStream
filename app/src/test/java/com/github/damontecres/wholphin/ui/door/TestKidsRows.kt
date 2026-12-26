package com.github.damontecres.wholphin.ui.door

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.UUID

/** The Kids profile's rows (Ben 2026-12-26) */
class TestKidsRows {
    private fun title(
        n: Long,
        name: String = "Title $n",
        show: Boolean = false,
        rating: String? = "G",
        score: Float = 5f,
        genres: List<String> = emptyList(),
        tags: List<String> = emptyList(),
        set: String? = null,
    ) = KidsTitle(UUID(0, n), name, show, rating, score, genres, tags, set)

    private fun ids(vararg n: Long) = n.map { UUID(0, it) }

    @Test
    fun `Top cartoons start with what is trending, then the best rated, without anime`() {
        val cartoons = listOf(6f, 9f, 7f, 8f).mapIndexed { i, s -> title(i + 1L, score = s, genres = listOf("Animation", "Family")) }
        val other = title(9, score = 10f, genres = listOf("Family"))
        val found = KidsRows.pick(KidsRows.CARTOONS, cartoons + other, trending = ids(9, 1), anime = ids(4).toSet())
        assertEquals(ids(1, 2, 3), found)
    }

    @Test
    fun `Top for kids has family titles that aren't cartoons`() {
        val titles =
            listOf(
                title(1, genres = listOf("Family")),
                title(2, genres = listOf("Animation", "Family")),
                title(3, genres = listOf("Reality"), rating = "TV-G"),
                title(4, genres = listOf("Comedy"), rating = "TV-Y7", score = 8f),
            )
        assertEquals(ids(4, 1), KidsRows.pick(KidsRows.TOP, titles, emptyList(), emptySet()))
    }

    @Test
    fun `every title is in the row for its age, and only there`() {
        val titles = listOf("TV-Y", "TV-G", "G", "TV-Y7", "PG", "TV-PG", "TV-MA", null).mapIndexed { i, r -> title(i + 1L, rating = r) }

        fun row(key: String) = KidsRows.pick(key, titles, emptyList(), emptySet()).toSet()
        assertEquals(ids(1, 2, 3).toSet(), row(KidsRows.LITTLE))
        assertEquals(ids(4).toSet(), row(KidsRows.SEVEN))
        assertEquals(ids(5, 6).toSet(), row(KidsRows.BIGGER))
    }

    @Test
    fun `an age row stays the same all day and is another mix the next day`() {
        val titles = (1L..40L).map { title(it) }
        val today = KidsRows.pick(KidsRows.LITTLE, titles, emptyList(), emptySet(), day = 100)
        assertEquals(today, KidsRows.pick(KidsRows.LITTLE, titles.reversed(), emptyList(), emptySet(), day = 100))
        assertTrue(today != KidsRows.pick(KidsRows.LITTLE, titles, emptyList(), emptySet(), day = 101))
    }

    @Test
    fun `learning titles are found by tag, documentary or a known show's name`() {
        fun learns(
            name: String,
            show: Boolean = true,
            rating: String = "PG",
            genres: List<String> = emptyList(),
            tags: List<String> = emptyList(),
        ) = KidsRows.isLearning(title(1, name, show, rating, genres = genres, tags = tags))
        assertTrue(learns("The Magic School Bus Rides Again"))
        assertTrue(learns("Blue's Clues & You!"))
        assertTrue(learns("Dora the Explorer"))
        assertTrue(learns("Anything", tags = listOf("educational show")))
        assertTrue(learns("March", show = false, rating = "G", genres = listOf("Documentary")))
        assertTrue(learns("Seas", show = false, genres = listOf("Documentary"), tags = listOf("ocean")))
        assertFalse(learns("A Band's Story", show = false, genres = listOf("Documentary")))
        assertFalse(learns("Curious George", show = false))
        assertFalse(learns("Cosmoswarriors"))
    }

    @Test
    fun `a movie set needs two movies Kids may see`() {
        val titles = listOf(title(1, set = "10"), title(2, set = "10"), title(3, set = "20"), title(4))
        assertEquals(setOf("10"), KidsRows.sets(titles))
    }

    @Test
    fun `the browser knows the same rows and learning shows`() {
        val file = listOf("../server/web/js/kids.js", "server/web/js/kids.js").map(::File).firstOrNull { it.exists() }
        assumeTrue("the browser's files are beside the app", file != null)
        val text = file!!.readText()
        val shows = text.substringAfter("const LEARN_SHOWS = [").substringBefore("];")
        assertEquals(KidsRows.LEARN_SHOWS, Regex("\"([^\"]+)\"").findAll(shows).map { it.groupValues[1] }.toList())
        KidsRows.NAMES.forEach { (key, name) -> assertTrue(name, text.contains("$key: \"$name\"")) }
    }
}
