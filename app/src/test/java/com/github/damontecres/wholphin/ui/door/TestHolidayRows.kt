package com.github.damontecres.wholphin.ui.door

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TestHolidayRows {
    private fun on(date: String) = Holiday.forDate(LocalDate.parse(date))?.key

    @Test
    fun `christmas all of december`() {
        assertEquals("christmas", on("2026-12-01"))
        assertEquals("christmas", on("2026-12-26"))
        assertEquals("newyear", on("2026-12-27"))
        assertEquals("newyear", on("2027-01-01"))
        assertNull(on("2027-01-02"))
    }

    @Test
    fun `other holidays in their season`() {
        assertEquals("halloween", on("2026-10-01"))
        assertEquals("halloween", on("2026-10-31"))
        // Thanksgiving 2026 is Thursday Nov 26
        assertEquals("thanksgiving", on("2026-11-16"))
        assertEquals("thanksgiving", on("2026-11-26"))
        assertNull(on("2026-11-27"))
        assertEquals("july4", on("2026-07-04"))
        assertEquals("valentines", on("2026-02-14"))
        assertNull(on("2026-02-15"))
        assertEquals("stpatricks", on("2026-03-17"))
    }

    @Test
    fun `easter week`() {
        assertEquals(LocalDate.parse("2026-04-05"), Holiday.easter(2026))
        assertEquals(LocalDate.parse("2027-03-28"), Holiday.easter(2027))
        assertEquals("easter", on("2026-03-29"))
        assertNull(on("2026-04-06"))
    }

    @Test
    fun `holiday row is only on pages with movies`() {
        // Ben 2026-12-26: only movies in the holiday row, so the Shows page has none
        fun has(page: PageRows.Page) = PageRows.all(page).any { it.first == DoorViewModel.HOLIDAY }
        assertTrue(has(PageRows.Page.HOME))
        assertTrue(has(PageRows.Page.MOVIES))
        assertFalse(has(PageRows.Page.SHOWS))
    }

    @Test
    fun `only titles that really fit`() {
        val xmas = Holiday.CHRISTMAS
        assertTrue(xmas.isPicked("Home Alone"))
        assertFalse(xmas.isPicked("Home Alone 3"))
        assertTrue(xmas.hasWord("National Lampoon's Christmas Vacation"))
        assertTrue(xmas.hasWord("The Santa Clause 2"))
        assertFalse(xmas.hasWord("Christmasville Murders"))
    }
}
