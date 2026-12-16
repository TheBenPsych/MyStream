package com.github.damontecres.wholphin.ui.playback

import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

/**
 * Ben 2026-12-15: Dolby sound was slow, deep and robotic on the Living Room TV, because that TV's own Dolby
 * decoder handed out the sound wrong. Dolby that Glowfin has to decode must go through Glowfin's own decoder.
 */
@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class TestOwnDolbyDecoder {
    private val all = OwnDolbyDecoder.DOLBY.toSet()

    /** A stand-in for Glowfin's own decoder that counts how often it is asked anything */
    private class OwnPart {
        var asked = 0
        private val abilities =
            Proxy.newProxyInstance(
                RendererCapabilities::class.java.classLoader,
                arrayOf(RendererCapabilities::class.java),
            ) { _, method, _ ->
                asked++
                when (method.name) {
                    "supportsFormat" -> RendererCapabilities.create(C.FORMAT_HANDLED)
                    else -> 0
                }
            } as RendererCapabilities
        val renderer =
            Proxy.newProxyInstance(Renderer::class.java.classLoader, arrayOf(Renderer::class.java)) { _, method, _ ->
                asked++
                when (method.name) {
                    "getCapabilities" -> abilities
                    else -> throw AssertionError("The player part was asked " + method.name)
                }
            } as Renderer
    }

    /**
     * Ben 2026-12-15, 1.0.879: no video played at all ("accessed on multiple threads"). The sound parts were
     * asked what they can play while the player was being built, on the app's main thread, and the sound
     * output behind them may only be used from the player's own thread. (A test runs on the main thread.)
     */
    @Test
    fun `nothing is asked of the sound parts while the player is built or on the main thread`() {
        val part = OwnPart()
        val deviceAsked = mutableListOf<String>()
        val own = OwnDolbyDecoder()
        val selector =
            own.selector { mimeType, _, _ ->
                deviceAsked += mimeType
                emptyList()
            }
        own.built(listOf(part.renderer))
        assertEquals(0, part.asked)

        selector.getDecoderInfos(MimeTypes.AUDIO_E_AC3, false, false)
        assertEquals(0, part.asked)
        assertNull(own.ownCanPlay)
        // The device's own decoder is offered as before
        assertEquals(listOf(MimeTypes.AUDIO_E_AC3), deviceAsked)
    }

    @Test
    fun `on the player's thread Glowfin's own decoder is asked once and then takes over Dolby`() {
        val part = OwnPart()
        val deviceAsked = mutableListOf<String>()
        val own = OwnDolbyDecoder(onPlayerThread = { true })
        val selector =
            own.selector { mimeType, _, _ ->
                deviceAsked += mimeType
                emptyList()
            }
        own.built(listOf(part.renderer))
        assertEquals(0, part.asked)

        selector.getDecoderInfos(MimeTypes.AUDIO_E_AC3, false, false)
        assertEquals(all, own.ownCanPlay)
        val askedOnce = part.asked
        assertTrue(askedOnce > 0)
        selector.getDecoderInfos(MimeTypes.AUDIO_AC3, false, false)
        selector.getDecoderInfos(MimeTypes.AUDIO_AAC, false, false)
        assertEquals(askedOnce, part.asked)
        assertEquals(listOf(MimeTypes.AUDIO_AAC), deviceAsked)
    }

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
        val own = OwnDolbyDecoder(onPlayerThread = { true })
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
