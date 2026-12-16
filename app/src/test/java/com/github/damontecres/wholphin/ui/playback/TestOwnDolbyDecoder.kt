package com.github.damontecres.wholphin.ui.playback

import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ben 2026-12-15: Dolby sound was slow, deep and robotic on the Living Room TV, because that TV's own Dolby
 * decoder handed out the sound wrong. Dolby that Glowfin has to decode must go through Glowfin's own decoder.
 */
@UnstableApi
class TestOwnDolbyDecoder {
    private val all = OwnDolbyDecoder.DOLBY.toSet()

    @Test
    fun `the device's Dolby decoders are left out when Glowfin's own decoder plays Dolby`() {
        for (mimeType in listOf(MimeTypes.AUDIO_AC3, MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC)) {
            assertTrue(mimeType, OwnDolbyDecoder.skipDeviceDecoder(mimeType, false, all))
        }
    }

    @Test
    fun `other sound still uses the device's decoders`() {
        for (mimeType in listOf(MimeTypes.AUDIO_AAC, MimeTypes.AUDIO_OPUS, MimeTypes.AUDIO_MPEG, MimeTypes.AUDIO_FLAC)) {
            assertFalse(mimeType, OwnDolbyDecoder.skipDeviceDecoder(mimeType, false, all))
        }
        assertFalse(OwnDolbyDecoder.skipDeviceDecoder(null, false, all))
    }

    @Test
    fun `without Glowfin's own decoder the device's Dolby decoder is still used`() {
        assertFalse(OwnDolbyDecoder.skipDeviceDecoder(MimeTypes.AUDIO_E_AC3, false, emptySet()))
        // Only the kinds Glowfin's own decoder really plays are taken over
        assertFalse(OwnDolbyDecoder.skipDeviceDecoder(MimeTypes.AUDIO_E_AC3, false, setOf(MimeTypes.AUDIO_AC3)))
        assertTrue(OwnDolbyDecoder.skipDeviceDecoder(MimeTypes.AUDIO_AC3, false, setOf(MimeTypes.AUDIO_AC3)))
    }

    @Test
    fun `protected sound keeps the device's decoder`() {
        assertFalse(OwnDolbyDecoder.skipDeviceDecoder(MimeTypes.AUDIO_E_AC3, true, all))
    }

    @Test
    fun `the player is not offered the device's Dolby decoders, and is offered the rest`() {
        val asked = mutableListOf<String>()
        val device =
            MediaCodecSelector { mimeType, _, _ ->
                asked += mimeType
                emptyList()
            }
        val own = OwnDolbyDecoder()
        val selector = own.selector(device)

        // Before Glowfin's own decoder is known to play Dolby, nothing changes
        selector.getDecoderInfos(MimeTypes.AUDIO_E_AC3, false, false)
        assertEquals(listOf(MimeTypes.AUDIO_E_AC3), asked)

        own.ownCanPlay = all
        asked.clear()
        selector.getDecoderInfos(MimeTypes.AUDIO_E_AC3, false, false)
        selector.getDecoderInfos(MimeTypes.AUDIO_AC3, false, false)
        selector.getDecoderInfos(MimeTypes.AUDIO_AAC, false, false)
        assertEquals(listOf(MimeTypes.AUDIO_AAC), asked)
    }

    @Test
    fun `sound off its time stamps again and again is noted once per video`() {
        val jumps = SoundTimeJumps()
        val noted = (1..12).map { jumps.add(expectedUs = it * 608_000L + 202_667L, gotUs = it * 608_000L) }
        assertEquals(1, noted.count { it })
        assertTrue(noted[SoundTimeJumps.MANY - 1])
        assertEquals(12, jumps.count)
        assertEquals(202_667L, jumps.lastGapUs)

        jumps.reset()
        assertEquals(0, jumps.count)
        assertFalse(jumps.add(1_000_000L, 700_000L))
    }
}
