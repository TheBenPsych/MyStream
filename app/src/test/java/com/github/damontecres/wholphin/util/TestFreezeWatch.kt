package com.github.damontecres.wholphin.util

import org.junit.Assert.assertEquals
import org.junit.Test

class TestFreezeWatch {
    @Test
    fun `says how long and where it was stuck`() {
        val stack = arrayOf(StackTraceElement("com.glowfin.Home", "draw", "Home.kt", 12))
        assertEquals(
            "Glowfin froze: no answer to the remote for 8 s\nat com.glowfin.Home.draw(Home.kt:12)",
            FreezeWatch.describe(8_000L, stack),
        )
    }

    @Test
    fun `a very long list of calls is cut short`() {
        val stack = Array(500) { StackTraceElement("A", "b", "A.kt", it) }
        assertEquals(41, FreezeWatch.describe(9_500L, stack).lines().size)
    }
}
