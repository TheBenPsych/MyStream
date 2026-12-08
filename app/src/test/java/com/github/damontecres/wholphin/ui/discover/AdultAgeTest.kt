package com.github.damontecres.wholphin.ui.discover

import com.github.damontecres.wholphin.ui.detail.discover.isAdultAge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ben 2026-12-08 ("This one is very much an adult anime"): adults-only ratings put "Adult" on Requests covers,
 * everyday grown-up ratings (R, TV-MA, MyAnimeList's R 17+) only show on the title page.
 */
class AdultAgeTest {
    @Test
    fun adultsOnlyRatingsCount() {
        listOf("R+", "Rx", "NC-17", "X", "18", "R18+", " r+ ").forEach { assertTrue(it, isAdultAge(it)) }
    }

    @Test
    fun everydayRatingsDoNot() {
        listOf(null, "", "G", "PG", "PG-13", "R", "R 17+", "TV-MA", "TV-14").forEach { assertFalse("$it", isAdultAge(it)) }
    }

    @Test
    fun adultLabelSaysAdult() {
        assertEquals("Adult", RqLabels.adult.words)
    }
}
