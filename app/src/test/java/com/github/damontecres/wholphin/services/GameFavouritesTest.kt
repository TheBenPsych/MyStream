package com.github.damontecres.wholphin.services

import org.junit.Assert.assertEquals
import org.junit.Test

/** The game hearts follow the person: a device's own hearts are added once, after that the profile's list counts */
class GameFavouritesTest {
    @Test
    fun `a device that hasn't joined adds its hearts`() {
        assertEquals(setOf(5, 9, 3), GameFavourites.merge("5,9", setOf(3, 9), joined = false))
        assertEquals(setOf(3), GameFavourites.merge(null, setOf(3), joined = false))
    }

    @Test
    fun `after joining, a heart taken off elsewhere is gone here too`() {
        assertEquals(setOf(5), GameFavourites.merge("5", setOf(3, 5), joined = true))
        assertEquals(emptySet<Int>(), GameFavourites.merge("0", setOf(3), joined = true))
    }

    @Test
    fun `a profile that lost its list gets this device's back`() {
        assertEquals(setOf(3), GameFavourites.merge(null, setOf(3), joined = true))
    }

    @Test
    fun `an empty list is saved as none`() {
        assertEquals("0", GameFavourites.encode(emptySet()))
        assertEquals(emptySet<Int>(), GameFavourites.decode("0"))
        assertEquals(setOf(7, 2), GameFavourites.decode(GameFavourites.encode(setOf(7, 2))))
    }
}
