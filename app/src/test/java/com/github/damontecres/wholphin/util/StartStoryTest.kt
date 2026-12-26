package com.github.damontecres.wholphin.util

import org.junit.Assert.assertEquals
import org.junit.Test

/** A slow start says where the time went (Ben 2026-12-26: starts of 10 to 16 seconds, and no way to tell why) */
class StartStoryTest {
    @Test
    fun `says each part that took a while and how it played`() {
        assertEquals(
            "Took 11 s from Play to picture: the screen's speed 5.0 s, loading 5.6 s, straight from the file",
            PlayerTimer.startStory(
                11_200L,
                listOf("Tower's answer" to 90L, "the screen's speed" to 5_000L),
                5_600L,
                "straight from the file",
            ),
        )
    }

    @Test
    fun `short parts are left out`() {
        assertEquals(
            "Took 10 s from Play to picture: converted by Tower",
            PlayerTimer.startStory(10_000L, emptyList(), 0L, "converted by Tower"),
        )
    }
}
