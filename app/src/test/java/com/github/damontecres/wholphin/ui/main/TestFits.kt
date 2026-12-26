package com.github.damontecres.wholphin.ui.main

import com.github.damontecres.wholphin.data.model.BaseItem
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.util.UUID

class TestFits {
    private fun movie(name: String) = BaseItem(BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.MOVIE, name = name))

    private fun fit(
        name: String,
        minutes: Int,
    ) = FitTitle(movie(name), minutes, Fits.lengthWords(minutes))

    private fun at(time: String) = LocalDateTime.parse("2026-12-23T$time")

    @Test
    fun `the line has six half hours, the first at least a quarter of an hour away`() {
        val stops = Fits.stops(at("20:20"))
        assertEquals(listOf("21:00", "21:30", "22:00", "22:30", "23:00", "23:30"), stops.map { it.toLocalTime().toString() })
        assertEquals(
            "20:30",
            Fits
                .stops(at("20:15"))
                .first()
                .toLocalTime()
                .toString(),
        )
        // past midnight it goes on into tomorrow
        assertEquals(at("23:50").plusMinutes(40), Fits.stops(at("23:50")).first())
    }

    @Test
    fun `only what still fits, the longest first, and nothing someone here has seen`() {
        val titles = listOf(fit("Long", 170), fit("Short", 80), fit("Middle", 120), fit("Seen", 100))
        val sister = UUID.randomUUID()
        val seen = mapOf(sister to setOf(titles[3].item.id))
        assertEquals(listOf("Middle", "Seen", "Short"), Fits.fitting(titles, 130, seen, emptySet()).map { it.item.title })
        assertEquals(listOf("Middle", "Short"), Fits.fitting(titles, 130, seen, setOf(sister)).map { it.item.title })
        assertEquals(4, Fits.fitting(titles, null, seen, emptySet()).size)
    }

    @Test
    fun `a title says how long it takes`() {
        assertEquals("2h 6m", Fits.lengthWords(126))
        assertEquals("48m", Fits.lengthWords(48))
        // Jellyfin doesn't know how long it is, so it can't be said to fit
        assertNull(Fits.title(movie("Unknown")))
    }

    @Test
    fun `the count in words`() {
        assertEquals("14 things fit in the next 2 hours and 10 minutes", Fits.countWords(14, 130, false))
        assertEquals("1 thing fits in the next hour", Fits.countWords(1, 60, false))
        assertEquals("3 that you haven't finished", Fits.countWords(3, null, false))
    }

    @Test
    fun `times without the evening`() {
        assertEquals("8:30", shortTime("8:30 PM"))
        assertEquals("8:30", shortTime("8:30\u202fPM"))
        assertEquals("20:30", shortTime("20:30"))
        assertEquals("Done 8:30", doneTime("8:30 PM"))
    }
}
