package com.github.damontecres.wholphin.ui.games.puzzles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PuzzleRulesTest {
    @Test
    fun startsFarApartThenGetsCloser() {
        assertEquals(15, easing(15, 2, 0))
        assertEquals(2, easing(15, 2, 10))
        assertEquals(2, easing(15, 2, 50))
        val steps = (0..10).map { easing(15, 2, it) }
        assertEquals(steps.sortedDescending(), steps)
    }

    @Test
    fun takesTheFirstOneFarEnough() {
        val years = listOf(1999, 2003, 1980, 1950)
        assertEquals(2, pickFar(years, 15) { kotlin.math.abs(it - 2000) })
        // Nothing far enough: the widest gap there is
        assertEquals(3, pickFar(years, 90) { kotlin.math.abs(it - 2000) })
        assertEquals(0, pickFar(emptyList<Int>(), 5) { it })
    }

    @Test
    fun thirdInARowCountsDouble() {
        assertEquals(500, rowPoints(500, 0))
        assertEquals(500, rowPoints(500, 1))
        assertEquals(1_000, rowPoints(500, 2))
    }

    @Test
    fun takingTwoAwayKeepsTheAnswer() {
        val gone = twoToTake(listOf("A", "B", "C", "D"), "C")
        assertEquals(2, gone.size)
        assertFalse("C" in gone)
    }
}
