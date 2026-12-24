package com.github.damontecres.wholphin.ui.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TestPictureRecord {
    private val fps = 23.976f

    private fun smooth() = PictureLook(movedMs = 10_000, rendered = 239, dropped = 1, aheadMs = 40_000, cpuPercent = 20)

    private fun choppy() = PictureLook(movedMs = 10_000, rendered = 180, dropped = 60, aheadMs = 30_000, cpuPercent = 90)

    @Test
    fun `A smooth video is never told to Tower`() {
        val record = PictureRecord()
        repeat(100) { assertFalse(record.add(smooth(), fps)) }
        assertTrue(record.report(fps).contains("choppy looks 0 of ${PictureRecord.KEEP_LOOKS}"))
    }

    @Test
    fun `One busy moment is not a stutter`() {
        val record = PictureRecord()
        assertFalse(record.add(choppy(), fps))
        repeat(PictureRecord.KEEP_LOOKS) { assertFalse(record.add(smooth(), fps)) }
        assertFalse(record.add(choppy(), fps))
    }

    @Test
    fun `A choppy video is told once, and again for the next video`() {
        val record = PictureRecord()
        repeat(2) {
            assertFalse(record.add(choppy(), fps))
            assertFalse(record.add(choppy(), fps))
            assertTrue(record.add(choppy(), fps))
            assertFalse(record.add(choppy(), fps))
            record.reset()
        }
    }

    @Test
    fun `The report tells frames thrown away from stops to load`() {
        val record = PictureRecord()
        record.add(smooth(), fps)
        record.add(choppy(), fps)
        record.stoppedToLoad(1_500)
        assertEquals(
            "last 20 s: dropped 61 of 480 frames, worst look 60, choppy looks 1 of 2, " +
                "stopped to load 1 times (1.5 s), least loaded ahead 30.0 s, app cpu usually 90% most 90%",
            record.report(fps),
        )
    }

    @Test
    fun `A report before anything was counted says so`() {
        assertEquals("not counted yet, stopped to load 0 times (0.0 s)", PictureRecord().report(null))
    }
}
