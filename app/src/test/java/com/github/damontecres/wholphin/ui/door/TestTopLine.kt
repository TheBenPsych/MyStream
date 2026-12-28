package com.github.damontecres.wholphin.ui.door

import com.github.damontecres.wholphin.WholphinApplication
import com.github.damontecres.wholphin.data.model.BaseItem
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.UserItemDataDto
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.util.UUID

/** The big thin sentence at the top of Home and of a title's page: short, true, and none when there is nothing to say */
class TestTopLine {
    private val today = LocalDate.parse("2026-12-22")
    private val at: (Long) -> String = { "+$it" }

    @Before
    fun words() {
        // (a title with a length asks the app for its words)
        mockkObject(WholphinApplication.Companion)
        every { WholphinApplication.instance } returns mockk(relaxed = true)
    }

    @After
    fun done() = unmockkObject(WholphinApplication.Companion)

    private fun item(
        type: BaseItemKind,
        minutes: Long? = null,
        watched: Long = 0,
        played: Boolean = false,
        unseen: Int? = null,
        all: Int? = null,
        addedDaysAgo: Long = 100,
        airsIn: Long? = null,
        seenDaysAgo: Long? = null,
    ) = BaseItem(
        BaseItemDto(
            id = UUID.randomUUID(),
            type = type,
            name = "Low Water",
            parentIndexNumber = 1,
            runTimeTicks = minutes?.let { it * TICKS },
            recursiveItemCount = all,
            dateCreated = today.minusDays(addedDaysAgo).atTime(9, 0),
            premiereDate = airsIn?.let { today.plusDays(it).atTime(9, 0) },
            userData =
                UserItemDataDto(
                    playbackPositionTicks = watched * TICKS,
                    playCount = 0,
                    isFavorite = false,
                    played = played,
                    unplayedItemCount = unseen,
                    lastPlayedDate = seenDaysAgo?.let { today.minusDays(it).atTime(20, 0) },
                    key = "",
                    itemId = UUID.randomUUID(),
                ),
        ),
    )

    private fun said(
        item: BaseItem,
        next: Boolean = false,
    ) = TopLine.about(item, today, at, next)

    @Test
    fun `something you started says what is left`() {
        assertEquals("22 minutes left. Done by +22.", said(item(BaseItemKind.EPISODE, 45, watched = 23)))
        assertEquals("1 h 5 min left. Done by +65.", said(item(BaseItemKind.MOVIE, 114, watched = 49)))
    }

    @Test
    fun `a movie says when it would be done, or when you watched it`() {
        assertEquals("Start now, done by +114.", said(item(BaseItemKind.MOVIE, 114)))
        assertEquals("You watched it yesterday.", said(item(BaseItemKind.MOVIE, 114, played = true, seenDaysAgo = 1)))
        assertEquals("You've seen this one.", said(item(BaseItemKind.MOVIE, 114, played = true)))
        assertNull(said(item(BaseItemKind.MOVIE)))
    }

    @Test
    fun `an episode says what is new about it`() {
        assertEquals("It came today. Done by +45.", said(item(BaseItemKind.EPISODE, 45, addedDaysAgo = 0)))
        assertEquals("The next episode. Done by +45.", said(item(BaseItemKind.EPISODE, 45), next = true))
        assertEquals("45 minutes. Done by +45.", said(item(BaseItemKind.EPISODE, 45)))
        assertEquals("It comes tomorrow.", said(item(BaseItemKind.EPISODE, 45, airsIn = 1)))
    }

    @Test
    fun `a show says how much of it there is`() {
        assertEquals("21 episodes. One a night is about three weeks.", said(item(BaseItemKind.SERIES, all = 21, unseen = 21)))
        assertEquals("4 episodes left.", said(item(BaseItemKind.SERIES, all = 21, unseen = 4)))
        assertEquals("4 episodes you haven't seen.", said(item(BaseItemKind.SERIES, unseen = 4)))
        assertEquals("You've seen all of it.", said(item(BaseItemKind.SERIES, all = 21, unseen = 0, played = true)))
        assertNull(said(item(BaseItemKind.SERIES)))
    }

    @Test
    fun `long shows are counted in months and years`() {
        assertEquals("Just one episode.", TopLine.nights(1))
        assertEquals("6 episodes. One a night is six nights.", TopLine.nights(6))
        assertEquals("100 episodes. One a night is about three months.", TopLine.nights(100))
        assertEquals("1000 episodes. One a night is about three years.", TopLine.nights(1000))
    }

    @Test
    fun `a show's own page says how far along you are`() {
        val season = List(8) { item(BaseItemKind.EPISODE, 45, played = it < 5) }
        val series = item(BaseItemKind.SERIES)

        fun page(
            next: BaseItem?,
            started: Boolean,
        ) = TopLine.showPage(series, next?.data, season, started, episodesLeft = 11, minutesLeft = 480, today, at)
        assertEquals("Three episodes left this season.", page(season[5], started = true))
        assertEquals("11 episodes left.", page(null, started = true))
        assertEquals("11 episodes, about 8 hours.", page(null, started = false))
    }

    @Test
    fun `watching a finished show again says what is left of the episode`() {
        val series = item(BaseItemKind.SERIES, played = true)
        val again = item(BaseItemKind.EPISODE, 45, watched = 31, played = true)

        fun page(next: BaseItem) = TopLine.showPage(series, next.data, listOf(next), true, episodesLeft = 0, minutesLeft = 0, today, at)
        assertEquals("14 minutes left. Done by +14.", page(again))
        assertEquals("You've seen all of it.", page(item(BaseItemKind.EPISODE, 45, played = true)))
    }

    @Test
    fun `days are said in words`() {
        assertEquals("It came out yesterday.", TopLine.released("2026-12-21", today))
        assertEquals("It came out on December 9.", TopLine.released("2026-12-09", today))
        assertNull(TopLine.released("2027-01-01", today))
        assertEquals("Season 2 starts on Sunday.", TopLine.coming(SoonShow(item(BaseItemKind.SERIES), 2, 1, today.plusDays(5)), today))
    }

    @Test
    fun `picks take turns and never name what they are about`() {
        val seen = item(BaseItemKind.MOVIE)
        val (a, b, c) = List(3) { item(BaseItemKind.MOVIE) }
        val mixed =
            Picks.mix(
                listOf(listOf(Pick(a, "1"), Pick(seen, "1"), Pick(b, "1")), listOf(Pick(c, "2"), Pick(a, "2"))),
                setOf(seen.id),
            )
        assertEquals(listOf(a.id, c.id, b.id), mixed.map { it.item.id })
        assertEquals("1", mixed.first().why)
    }

    private companion object {
        const val TICKS = 600_000_000L
    }
}
