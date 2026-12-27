package com.github.damontecres.wholphin.ui.discover

import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.AnimeCard
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Ben 2026-12-23: Top 10 out now and Top 10 not out yet. "If it is in Cinemas I think we count that as not out yet. I
 * only want to go by official digital and physical copy releases."
 */
class TopTensTest {
    private val today = LocalDate.now()

    private fun movie(
        id: Int,
        cinema: LocalDate?,
        home: LocalDate? = null,
        checked: Boolean = true,
        type: SeerrItemType = SeerrItemType.MOVIE,
    ) = DiscoverItem(
        id = id,
        type = type,
        title = "Title $id",
        subtitle = null,
        overview = null,
        availability = SeerrAvailability.UNKNOWN,
        releaseDate = cinema,
        posterUrl = null,
        backDropUrl = null,
        logoUrl = null,
        jellyfinItemId = null,
        homeDate = home,
        homeChecked = checked,
    )

    private fun show(
        id: Int,
        first: LocalDate?,
    ) = movie(id, first, checked = false, type = SeerrItemType.TV)

    @Test
    fun onlyDigitalAndDiscDaysCount() {
        val details =
            Json
                .parseToJsonElement(
                    """{"releases":{"results":[
                    {"iso_3166_1":"US","release_dates":[
                      {"type":3,"release_date":"2026-06-01T00:00:00.000Z"},
                      {"type":6,"release_date":"2026-06-20T00:00:00.000Z"},
                      {"type":5,"release_date":"2026-09-09T00:00:00.000Z"}]},
                    {"iso_3166_1":"GB","release_dates":[{"type":4,"release_date":"2026-08-04T00:00:00.000Z"}]}]}}""",
                ).jsonObject
        // (the disc day in the US, not the earlier one in another country)
        assertEquals(LocalDate.of(2026, 9, 9), homeReleaseDay(details))
        assertNull(homeReleaseDay(Json.parseToJsonElement("""{"releases":{"results":[]}}""").jsonObject))
    }

    @Test
    fun aMovieInCinemasIsNotOutYet() {
        val inCinemas = movie(1, today.minusDays(100))
        assertEquals(OutState.LATER, inCinemas.outState(today))
        assertEquals("In cinemas", inCinemas.rqLabel(cantFind = false)?.words)
        assertEquals(OutState.OUT, movie(2, today.minusDays(20), home = today).outState(today))
        assertNull(movie(2, today.minusDays(20), home = today).rqLabel(cantFind = false))
        val soon = movie(3, today.minusDays(20), home = today.plusDays(9))
        assertEquals(OutState.LATER, soon.outState(today))
        assertTrue(soon.rqLabel(cantFind = false)!!.words.startsWith("Out "))
        assertTrue(movie(4, today.plusDays(30)).rqLabel(cantFind = false)!!.words.startsWith("Cinemas "))
        assertEquals("No date yet", movie(5, today.minusDays(200)).rqLabel(cantFind = false)?.words)
    }

    @Test
    fun aMovieThatCouldNotBeLookedUpIsInNeither() {
        assertEquals(OutState.UNKNOWN, movie(1, today.minusDays(30), checked = false).outState(today))
        assertEquals(OutState.UNKNOWN, movie(2, today.minusYears(20)).outState(today))
        assertEquals(OutState.LATER, movie(3, today.plusDays(30), checked = false).outState(today))
    }

    @Test
    fun bothTopTensFillToTenWithoutRepeats() {
        val trending = (1..6).map { show(it, today.minusDays(50)) } + show(20, today.plusDays(5))
        val popular = (4..15).map { show(it, today.minusDays(500)) }
        val coming = listOf(show(20, today.plusDays(5))) + (21..40).map { show(it, today.plusDays(it.toLong())) } + show(50, null)
        val (out, later) = topTens(trending, popular, coming, today)
        assertEquals((1..10).toList(), out.map { it.id })
        assertEquals((20..29).toList(), later.map { it.id })
    }

    @Test
    fun animeGoesByTheSameRule() {
        fun card(
            format: String,
            status: String,
            outOn: String?,
            cinema: Boolean = false,
        ) = AnimeCard(id = 1, titles = listOf("A"), format = format, status = status, outOn = outOn, cinema = cinema)

        assertTrue(card("TV", "RELEASING", today.minusDays(9).toString()).outNow(today))
        assertTrue(card("MOVIE", "FINISHED", today.toString()).outNow(today))
        assertFalse(card("MOVIE", "FINISHED", today.minusDays(9).toString(), cinema = true).outNow(today))
        assertFalse(card("MOVIE", "FINISHED", null).outNow(today))
        assertNull(card("TV", "RELEASING", today.minusDays(9).toString()).waitLabel(today))
        assertNull(card("TV", "NOT_YET_RELEASED", null).waitLabel(today))
        assertEquals("Out in 2031", card("TV", "NOT_YET_RELEASED", "2031").waitLabel(today)?.words)
        assertTrue(card("TV", "NOT_YET_RELEASED", "2031-04").waitLabel(today)!!.words.endsWith("'31"))
        assertEquals("No date yet", card("TV", "NOT_YET_RELEASED", "").waitLabel(today)?.words)
        assertEquals("In cinemas", card("MOVIE", "FINISHED", today.minusDays(9).toString(), cinema = true).waitLabel(today)?.words)
    }
}
