package com.github.damontecres.wholphin.ui.playback

import org.junit.Assert
import org.junit.Test

class TestStuckVideoChip {
    @Test
    fun `Backup decoders are spotted`() {
        Assert.assertTrue(isSoftwareVideoDecoder("OMX.google.h264.decoder"))
        Assert.assertTrue(isSoftwareVideoDecoder("c2.android.avc.decoder"))
        Assert.assertFalse(isSoftwareVideoDecoder("OMX.realtek.video.decoder"))
    }

    @Test
    fun `Video chip stuck - free it once, then ask to unplug`() {
        // Ben's TCL 2026-12-08: realtek chip out of memory, 1080p on OMX.google.h264.decoder
        Assert.assertEquals(1, stuckChipStep("OMX.google.h264.decoder", true, 1080, false))
        Assert.assertEquals(2, stuckChipStep("OMX.google.h264.decoder", true, 1080, true))
    }

    @Test
    fun `Nothing to do when the chip opened or the video is small`() {
        Assert.assertEquals(0, stuckChipStep("OMX.realtek.video.decoder", true, 1080, false))
        Assert.assertEquals(0, stuckChipStep("OMX.google.h264.decoder", false, 1080, false))
        Assert.assertEquals(0, stuckChipStep("OMX.google.h264.decoder", true, 480, false))
    }
}
