package com.github.damontecres.wholphin.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TestClosedRecord {
    private fun close(
        reason: Int,
        at: Long = 1_000L,
        onScreen: Boolean = true,
        words: String = "",
    ) = ClosedRecord.Close(at, reason, 9, onScreen, words)

    @Test
    fun `the first look lists every close on screen, newest first`() {
        val note =
            ClosedRecord.describe(
                listOf(close(16, at = 1_000L), close(4, at = 90_000L, words = "it broke"), close(3, onScreen = false)),
                firstLook = true,
            )!!
        val lines = note.lines()
        assertEquals(3, lines.size)
        assertTrue("crash (9) it broke" in lines[1])
        assertTrue("an update went in" in lines[2])
    }

    @Test
    fun `later looks leave out what Glowfin notes by itself`() {
        assertNull(ClosedRecord.describe(listOf(close(4), close(1), close(2), close(10), close(16)), firstLook = false))
        assertTrue("memory" in ClosedRecord.describe(listOf(close(3), close(4)), firstLook = false)!!)
    }

    @Test
    fun `only updates and people closing it is nothing to tell`() {
        assertNull(ClosedRecord.describe(listOf(close(16), close(10)), firstLook = true))
        assertNull(ClosedRecord.describe(emptyList(), firstLook = true))
    }

    @Test
    fun `it fits in what Tower keeps`() {
        val note = ClosedRecord.describe(List(16) { close(5, words = "x".repeat(400)) }, firstLook = true)!!
        assertTrue(note.lines().size <= 7)
        assertTrue(note.length < 1_000)
    }

    @Test
    fun `a freeze keeps the main thread's lines, a fault the readable words`() {
        val frozen = "\"other\" prio=5\n  at a.b.C\n\n\"main\" prio=5 tid=1\n  | state=S\n  at x.y.Z\n  at q.r.S\n\n\"next\"\n  at n.o.P"
        assertEquals("at x.y.Z\nat q.r.S", ClosedRecord.pickLines(frozen, frozen = true))
        val fault = "\u0001\u0002SIGSEGV\u0003\u0000ab\u0001/system/lib/libhwui.so\u0002\u0001something else\u0001"
        val words = ClosedRecord.pickLines(fault, frozen = false)!!
        assertEquals("SIGSEGV\n/system/lib/libhwui.so", words)
        assertFalse("something" in words)
        assertNull(ClosedRecord.pickLines("", frozen = true))
    }
}
