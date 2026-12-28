package com.github.damontecres.wholphin.ui.door

import com.github.damontecres.wholphin.WholphinApplication
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.UserItemDataDto
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.util.UUID

/** Find a movie, Movie sets and This week: which titles a word finds, and what the top says about a set or a show */
class TestFinds {
    private val today = LocalDate.parse("2026-12-28")

    @Before
    fun words() {
        mockkObject(WholphinApplication.Companion)
        every { WholphinApplication.instance } returns mockk(relaxed = true)
    }

    @After
    fun done() = unmockkObject(WholphinApplication.Companion)

    private fun item(
        name: String = "Low Water",
        type: BaseItemKind = BaseItemKind.MOVIE,
        minutes: Long? = 100,
        genres: List<String> = emptyList(),
        played: Boolean = false,
        watched: Long = 0,
        children: Int? = null,
        episodes: Int? = null,
        unseen: Int? = null,
    ) = BaseItem(
        BaseItemDto(
            id = UUID.randomUUID(),
            type = type,
            name = name,
            genres = genres,
            childCount = children,
            recursiveItemCount = episodes,
            runTimeTicks = minutes?.let { it * TICKS },
            userData =
                UserItemDataDto(
                    playbackPositionTicks = watched * TICKS,
                    playCount = 0,
                    isFavorite = false,
                    played = played,
                    unplayedItemCount = unseen,
                    key = "",
                    itemId = UUID.randomUUID(),
                ),
        ),
    )

    private fun find(
        door: BenflixDoor,
        key: String,
    ) = Finds.of(door, easy = false).first { it.key == key }

    @Test
    fun `a word finds its own titles`() {
        val funny = find(BenflixDoor.MOVIES, "funny")
        assertTrue(funny.keeps(item(genres = listOf("comedy")), emptySet()))
        assertFalse(funny.keeps(item(genres = listOf("Drama")), emptySet()))
        val short = find(BenflixDoor.MOVIES, "short")
        assertTrue(short.keeps(item(minutes = 95), emptySet()))
        assertFalse(short.keeps(item(minutes = 96), emptySet()))
        assertFalse("a movie without a length isn't short", short.keeps(item(minutes = null), emptySet()))
        val tagged = item()
        val trueStory = find(BenflixDoor.MOVIES, Finds.TRUE)
        assertTrue(trueStory.keeps(tagged, setOf(tagged.id)))
        assertFalse(trueStory.keeps(tagged, emptySet()))
        assertTrue(trueStory.keeps(item(genres = listOf("Documentary")), emptySet()))
    }

    @Test
    fun `a show without a length is as short as its episodes`() {
        val short = find(BenflixDoor.SHOWS, Finds.SHORT)
        val show = item(type = BaseItemKind.SERIES, minutes = null)

        fun episode(minutes: Long) =
            item(type = BaseItemKind.EPISODE, minutes = minutes).let { it.copy(data = it.data.copy(seriesId = show.id)) }
        assertTrue(short.keeps(show, Finds.shortShows(listOf(episode(24)))))
        assertFalse(short.keeps(show, Finds.shortShows(listOf(episode(52)))))
        assertTrue(Finds.asks(BenflixDoor.SHOWS, short))
        assertFalse(Finds.asks(BenflixDoor.MOVIES, find(BenflixDoor.MOVIES, Finds.SHORT)))
    }

    @Test
    fun `the count is said in plain words`() {
        assertEquals("funny movie" to "funny movies", find(BenflixDoor.MOVIES, "funny").noun("movie", "movies"))
        assertEquals("show with short episodes" to "shows with short episodes", find(BenflixDoor.SHOWS, "short").noun("show", "shows"))
    }

    @Test
    fun `Kids has no scary words`() {
        val keys = listOf(BenflixDoor.MOVIES, BenflixDoor.SHOWS).flatMap { Finds.of(it, easy = true) }.map { it.key }
        assertTrue(keys.none { it in setOf("scary", "crime", Finds.TRUE) })
        assertTrue(doorSections(BenflixDoor.MOVIES, easy = true).none { it.label in setOf("Movie sets", "Award winners") })
    }

    @Test
    fun `the words along the top`() {
        fun top(door: BenflixDoor) = doorTopTabs(doorSections(door, easy = false), findName(door)).map { it.label }
        assertEquals(listOf("For you", "Find a movie", "Movie sets", "My List"), top(BenflixDoor.MOVIES))
        assertEquals(listOf("For you", "Find a show", "My List"), top(BenflixDoor.SHOWS))
        assertEquals(listOf("For you", "This week", "Find an anime", "My List"), top(BenflixDoor.ANIME))
    }

    @Test
    fun `a set says which movie is next`() {
        val seen = listOf(item("Ninth Moon", minutes = 100, played = true), item("The Last Orbit", minutes = 120, played = true))
        val next = item("Second Sun", minutes = 121)
        val set = seen + next
        assertEquals("You've seen two of these. Second Sun is next.", MovieSets.line(set))
        assertEquals("3 movies · 5 h 41 min", MovieSets.facts(set))
        assertEquals(listOf("Second Sun", "The Last Orbit", "Ninth Moon"), MovieSets.standing(set).map { it.name })
        assertEquals("You've seen all of these.", MovieSets.line(seen))
        assertEquals("It starts with Second Sun.", MovieSets.line(listOf(next, item("More"))))
        assertNull(MovieSets.line(emptyList()))
    }

    @Test
    fun `a set is started when some of it is seen`() {
        fun set(unseen: Int) = item(type = BaseItemKind.BOX_SET, minutes = null, children = 3, unseen = unseen)
        assertTrue(MovieSets.isStarted(set(1)))
        assertFalse(MovieSets.isStarted(set(3)))
        assertFalse(MovieSets.isStarted(set(0)))
    }

    @Test
    fun `this week goes day by day`() {
        fun show(
            name: String,
            inDays: Long?,
        ): AiringShow {
            val show = item(name, BaseItemKind.SERIES, minutes = null, episodes = 12, unseen = 0)
            return AiringShow(show, inDays?.let { SoonShow(show, 2, 5, today.plusDays(it)) })
        }
        val days = ThisWeek.days(listOf(show("Late", 12), show("B", 1), show("None", null), show("A", 0), show("C", 1)), today)
        assertEquals(listOf("Today", "Tomorrow", "Later", "Any day now"), days.map { it.title })
        assertEquals(listOf("B", "C"), days[1].items.map { it.name })
        val row = sideBySide("week", days)!!
        assertEquals(listOf("A", "B", "C", "Late", "None"), row.items.map { it.name })
        assertEquals("Tomorrow", row.heads[row.items[1].id.toString()])
        assertNull("only the first cover of a day has its name", row.heads[row.items[2].id.toString()])
        assertEquals("The next episode comes today.", row.notes[row.items[0].id.toString()])
        assertNull(sideBySide("week", emptyList()))
    }

    @Test
    fun `where you are in an airing show`() {
        fun show(
            unseen: Int,
            all: Int = 12,
        ) = ThisWeek.story(item(type = BaseItemKind.SERIES, minutes = null, episodes = all, unseen = unseen))
        assertEquals("1 episode you haven't seen is ready to play.", show(1))
        assertEquals("3 episodes you haven't seen are ready to play.", show(3))
        assertNull("one you haven't started says its own story", show(12))
        assertTrue(show(0)!!.startsWith("You're all caught up"))
    }

    @Test
    fun `late in the evening short movies go first`() {
        val long = item("Long", minutes = 160)
        val short = item("Short", minutes = 88)
        assertEquals(listOf("Short", "Long"), TopLine.shortFirst(listOf(long, short), 22).map { it.name })
        assertEquals(listOf("Short", "Long"), TopLine.shortFirst(listOf(long, short), 1).map { it.name })
        assertEquals(listOf("Long", "Short"), TopLine.shortFirst(listOf(long, short), 20).map { it.name })
        assertEquals("Short enough for tonight. You'd be done by +88.", TopLine.late(short) { "+$it" })
        assertNull(TopLine.late(long) { "+$it" })
    }

    private companion object {
        const val TICKS = 600_000_000L
    }
}
