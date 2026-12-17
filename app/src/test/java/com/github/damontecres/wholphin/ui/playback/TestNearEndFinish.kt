package com.github.damontecres.wholphin.ui.playback

import org.junit.Assert
import org.junit.Test

class TestNearEndFinish {
    private val episode = 25 * 60_000L

    @Test
    fun `A damaged last 25 seconds finishes the episode`() {
        Assert.assertTrue(shouldFinishNearEnd(episode - 25_000L, episode, creditsStarted = false, live = false))
    }

    @Test
    fun `Earlier in the video the usual rescue runs`() {
        Assert.assertFalse(shouldFinishNearEnd(episode - 5 * 60_000L, episode, creditsStarted = false, live = false))
        Assert.assertFalse(shouldFinishNearEnd(0L, episode, creditsStarted = false, live = false))
    }

    @Test
    fun `Once the credits have started it finishes`() {
        Assert.assertTrue(shouldFinishNearEnd(episode - 3 * 60_000L, episode, creditsStarted = true, live = false))
    }

    @Test
    fun `Live TV, short clips and unknown lengths never finish early`() {
        Assert.assertFalse(shouldFinishNearEnd(episode - 10_000L, episode, creditsStarted = true, live = true))
        Assert.assertFalse(shouldFinishNearEnd(110_000L, 120_000L, creditsStarted = false, live = false))
        Assert.assertFalse(shouldFinishNearEnd(10_000L, 0L, creditsStarted = false, live = false))
    }
}
