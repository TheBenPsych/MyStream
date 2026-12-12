package com.github.damontecres.wholphin.ui.playback

import org.junit.Assert
import org.junit.Test

class TestPlaybackStuck {
    private fun decide(
        loadingForMs: Long = 30_000,
        loadedAheadMs: Long = 0,
        waitingOnDecoder: Boolean = false,
        started: Boolean = false,
        live: Boolean = false,
        converted: Boolean = false,
    ) = decideStuck(loadingForMs, loadedAheadMs, waitingOnDecoder, started, live, converted)

    @Test
    fun `A normal short load is fine`() {
        Assert.assertEquals(StuckReason.NONE, decide(loadingForMs = 6_000, loadedAheadMs = 20_000, waitingOnDecoder = true))
        Assert.assertEquals(StuckReason.NONE, decide(loadingForMs = 14_000))
    }

    @Test
    fun `Waiting on the decoder for ages is a stuck decoder`() {
        Assert.assertEquals(StuckReason.DECODER, decide(waitingOnDecoder = true))
    }

    @Test
    fun `Plenty loaded but nothing on screen is a stuck decoder`() {
        Assert.assertEquals(StuckReason.DECODER, decide(loadedAheadMs = 12_000, started = true))
    }

    @Test
    fun `15 seconds straight from the file switches to the converted copy`() {
        Assert.assertEquals(StuckReason.SLOW, decide(loadingForMs = 15_000, loadedAheadMs = 500))
        Assert.assertEquals(StuckReason.SLOW, decide(loadingForMs = 16_000, started = true))
    }

    @Test
    fun `An already converted video is not switched again`() {
        Assert.assertEquals(StuckReason.NONE, decide(loadingForMs = 30_000, converted = true))
        Assert.assertEquals(StuckReason.UNKNOWN, decide(loadingForMs = 46_000, converted = true))
        Assert.assertEquals(StuckReason.NONE, decide(loadingForMs = 95_000, converted = true, started = true))
    }

    @Test
    fun `Live channels are not called out for loading alone`() {
        Assert.assertEquals(StuckReason.NONE, decide(loadingForMs = 95_000, live = true))
    }

    @Test
    fun `The player says what it waits on after 5 seconds`() {
        Assert.assertNull(stuckWords(4_000, 0, false, live = false, converted = false))
        Assert.assertEquals(
            "Still waiting on Tower",
            stuckWords(6_000, 0, false, live = false, converted = false)?.first,
        )
        Assert.assertEquals(
            "Your TV's player isn't answering yet",
            stuckWords(6_000, 0, true, live = false, converted = false)?.first,
        )
        Assert.assertEquals(
            "Tower is still converting this",
            stuckWords(6_000, 0, false, live = false, converted = true)?.first,
        )
        Assert.assertEquals("Waiting on the channel", stuckWords(6_000, 0, false, live = true, converted = false)?.first)
    }

    @Test
    fun `A video's first load gets 8 seconds before anything is said`() {
        Assert.assertNull(stuckWords(6_000, 0, false, live = false, converted = false, started = false))
        Assert.assertEquals(
            "Still waiting on Tower",
            stuckWords(9_000, 0, false, live = false, converted = false, started = false)?.first,
        )
    }

    @Test
    fun `A new load after the picture moved starts the clock over`() {
        // Seen loading at 3 s, played from 4 s, loading again from 8.5 s: the look at 9 s is a half second wait
        Assert.assertEquals(8_500L, loadingStartedAt(previous = 3_000, bufferingSince = 8_500, lastSeekAt = 0, now = 9_000))
    }

    @Test
    fun `The same load keeps its start`() {
        Assert.assertEquals(3_000L, loadingStartedAt(previous = 3_000, bufferingSince = 2_000, lastSeekAt = 0, now = 9_000))
        Assert.assertEquals(3_000L, loadingStartedAt(previous = 3_000, bufferingSince = 3_000, lastSeekAt = 0, now = 9_000))
    }

    @Test
    fun `The first look counts from the real start, or now when the player didn't say`() {
        Assert.assertEquals(1_000L, loadingStartedAt(previous = 0, bufferingSince = 1_000, lastSeekAt = 0, now = 3_000))
        Assert.assertEquals(3_000L, loadingStartedAt(previous = 0, bufferingSince = 0, lastSeekAt = 0, now = 3_000))
    }

    @Test
    fun `Skipping starts the wait again`() {
        Assert.assertEquals(7_000L, loadingStartedAt(previous = 3_000, bufferingSince = 3_000, lastSeekAt = 7_000, now = 9_000))
    }

    @Test
    fun `A waking drive gets 40 seconds before the switch to the converted copy`() {
        Assert.assertEquals(
            StuckReason.NONE,
            decideStuck(20_000, 0, false, started = false, live = false, converted = false, driveWaking = true),
        )
        Assert.assertEquals(
            StuckReason.SLOW,
            decideStuck(41_000, 0, false, started = false, live = false, converted = false, driveWaking = true),
        )
        Assert.assertEquals(
            StuckReason.SLOW,
            decideStuck(20_000, 0, false, started = false, live = false, converted = false),
        )
        Assert.assertEquals(
            "Waking a sleeping drive",
            stuckWords(9_000, 0, false, live = false, converted = false, started = false, driveWaking = true)?.first,
        )
    }
}
