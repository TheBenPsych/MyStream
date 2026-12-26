package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.rateIcon
import com.github.damontecres.wholphin.ui.components.rateWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.UUID

/** "Loved" is one list shared with the browser version, and the thumb matches the answer (Ben 2026-12-26) */
class LovedTitlesTest {
    private val id = UUID.fromString("0a1b2c3d-0000-1111-2222-333344445555")

    @Test
    fun `reads and writes the browser's list`() {
        val key = LovedTitles.key(id)
        assertEquals("0a1b2c3d000011112222333344445555", key)
        assertEquals("""{"$key":1}""", LovedTitles.encode(setOf(key)))
        assertEquals(setOf(key, "other"), LovedTitles.decode("""{"$key":1,"other":1}"""))
    }

    @Test
    fun `an empty or broken list is no titles`() {
        assertEquals(emptySet<String>(), LovedTitles.decode(null))
        assertEquals(emptySet<String>(), LovedTitles.decode("oops"))
        assertEquals(emptySet<String>(), LovedTitles.decode("[1]"))
        assertNull(LovedTitles.encode(emptySet()))
    }

    @Test
    fun `the thumb matches the answer`() {
        assertEquals("Not for me", rateWord(false, loved = true))
        assertEquals(BenflixIcon.THUMB_DOWN, rateIcon(false))
        assertEquals("Liked", rateWord(true, loved = false))
        assertEquals("Loved", rateWord(true, loved = true))
        assertEquals("Rate", rateWord(null, loved = true))
        assertEquals(BenflixIcon.THUMB, rateIcon(null))
    }
}
