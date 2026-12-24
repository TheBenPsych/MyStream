package com.github.damontecres.wholphin.util

import com.github.damontecres.wholphin.ui.pictureMemoryBytes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TestSilentClose {
    private fun told(
        seen: Long = 15_000L,
        now: Long = 60_000L,
        sameVersion: Boolean = true,
    ) = SilentClose.describe(5_000L, seen, now, sameVersion, "Glowfin used 300 MB", 15)

    @Test
    fun `a close while open says how long and how much memory`() {
        val note = told()!!
        assertTrue(note.startsWith("Closed by the TV"))
        assertTrue("Open for at least 10 s" in note)
        assertTrue("Glowfin used 300 MB" in note)
        assertTrue("level 15" in note)
    }

    @Test
    fun `an update or a restarted TV is not reported`() {
        assertNull(told(sameVersion = false))
        assertNull(told(now = 4_000L))
    }

    @Test
    fun `small TVs keep fewer pictures in memory`() {
        val mb = 1024L * 1024
        assertEquals(48 * mb, pictureMemoryBytes(102 * mb, 1536 * mb))
        assertEquals(40 * mb, pictureMemoryBytes(102 * mb, 1000 * mb))
        assertEquals(102 * mb, pictureMemoryBytes(102 * mb, 4096 * mb))
    }
}
