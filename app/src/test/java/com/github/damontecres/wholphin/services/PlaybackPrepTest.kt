package com.github.damontecres.wholphin.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Glowfin 2026-12-07: the drive wake-up reads where the video will start, not only the file's first bytes */
class PlaybackPrepTest {
    private val gb = 1024L * 1024 * 1024
    private val hourTicks = 60L * 60 * 1000 * 10_000

    @Test
    fun startOfVideoReadsTheStartAndFurtherOn() {
        val spots = PlaybackPrep.warmSpots(gb, hourTicks, 0L)
        assertEquals(listOf(0L, PlaybackPrep.FURTHER_BYTES), spots)
    }

    @Test
    fun resumeReadsWhereItResumes() {
        // Half way through a one hour, 1 GB episode
        val spots = PlaybackPrep.warmSpots(gb, hourTicks, 30L * 60 * 1000)
        assertEquals(gb / 2, spots[0])
        assertEquals(gb / 2 + PlaybackPrep.FURTHER_BYTES, spots[1])
    }

    @Test
    fun neverReadsPastTheEnd() {
        val spots = PlaybackPrep.warmSpots(gb, hourTicks, 60L * 60 * 1000 + 5_000)
        spots.forEach { assertTrue(it + PlaybackPrep.WARM_BYTES <= gb) }
    }

    @Test
    fun unknownSizeStillWakesTheDrive() {
        val spots = PlaybackPrep.warmSpots(null, null, 90_000L)
        assertEquals(listOf(0L, PlaybackPrep.FURTHER_BYTES), spots)
    }
}
