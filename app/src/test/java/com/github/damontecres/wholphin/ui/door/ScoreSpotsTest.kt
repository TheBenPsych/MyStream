package com.github.damontecres.wholphin.ui.door

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The best three scores on Games' line of light */
class ScoreSpotsTest {
    @Test
    fun `the best score is at the end and the others as far as they are of it`() {
        val spots = scoreSpots(listOf(100, 500, 1000))
        assertEquals(1f, spots[2], .001f)
        assertEquals(.5f, spots[1], .001f)
        assertEquals(.1f, spots[0], .001f)
    }

    @Test
    fun `scores close together still stand apart`() {
        val spots = scoreSpots(listOf(998, 999, 1000))
        assertEquals(1f, spots[2], .001f)
        assertTrue(spots[2] - spots[1] > .3f)
        assertTrue(spots[1] - spots[0] > .3f)
        assertTrue(spots[0] >= 0f)
    }

    @Test
    fun `one score or none`() {
        assertEquals(listOf(1f), scoreSpots(listOf(7)))
        assertEquals(emptyList<Float>(), scoreSpots(emptyList()))
    }
}
