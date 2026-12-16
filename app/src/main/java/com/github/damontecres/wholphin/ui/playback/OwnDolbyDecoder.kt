@file:OptIn(markerClass = [UnstableApi::class])

package com.github.damontecres.wholphin.ui.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.mediacodec.MediaCodecRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import timber.log.Timber

/**
 * Glowfin (Ben 2026-12-15, the Living Room TV with the soundbar): Dolby sound played slow, deep and robotic,
 * like a voice disguiser, while Jellyfin's own app was fine on the same TV.
 *
 * His report showed the sound output getting exactly a third more sound than the time stamps covered for every
 * piece of Dolby sound (so it played at three quarter speed, with a time jump logged every 0.8 seconds). That is
 * what happens when a decoder hands out 8 channels while saying it hands out 6: every step after it reads the
 * channels wrong. With Surround to soundbar off, Glowfin asked the TV's own Dolby decoder to do that work, and
 * some TVs' Dolby decoders get it wrong. Jellyfin's app never asks that decoder on this TV (it sends Dolby to the
 * soundbar untouched).
 *
 * So whenever Dolby has to be turned into plain sound on the device, Glowfin now uses the decoder that ships
 * inside Glowfin (ffmpeg), which gives the same sound on every TV and phone. The device's own Dolby decoder is
 * only used when Glowfin's own one isn't there or can't play that kind. Dolby sent untouched to a soundbar
 * (Surround to soundbar on) needs no decoder at all, so that is not changed.
 */
class OwnDolbyDecoder {
    /** The kinds of Dolby sound Glowfin's own decoder can play on this device, found by [learn] */
    @Volatile
    internal var ownCanPlay: Set<String> = emptySet()

    /** Hands out the device's decoders as before, except none for Dolby sound that Glowfin decodes itself */
    fun selector(base: MediaCodecSelector): MediaCodecSelector =
        MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            if (skipDeviceDecoder(mimeType, requiresSecureDecoder, ownCanPlay)) {
                emptyList()
            } else {
                base.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
            }
        }

    /**
     * Looks at the sound parts the player was just built with: is there one of Glowfin's own (not one that
     * uses the device's decoders) that plays Dolby? Only then are the device's Dolby decoders left out.
     */
    fun learn(renderers: List<Renderer>) {
        ownCanPlay =
            DOLBY
                .filter { mimeType ->
                    val probe =
                        Format
                            .Builder()
                            .setSampleMimeType(mimeType)
                            .setChannelCount(6)
                            .setSampleRate(48_000)
                            .build()
                    renderers.any { renderer ->
                        renderer !is MediaCodecRenderer &&
                            runCatching {
                                RendererCapabilities.getFormatSupport(renderer.capabilities.supportsFormat(probe)) ==
                                    C.FORMAT_HANDLED
                            }.getOrDefault(false)
                    }
                }.toSet()
        Timber.i("Dolby sound decoded by Glowfin's own decoder: %s", ownCanPlay.ifEmpty { "none (the device's is used)" })
    }

    companion object {
        /** Dolby Digital, Dolby Digital Plus, and Dolby Digital Plus with Atmos */
        val DOLBY = listOf(MimeTypes.AUDIO_AC3, MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC)

        /**
         * Pure decision, so it can be unit tested: true when the device's own decoders must not be offered for
         * this kind of sound, because Glowfin's own decoder plays it.
         */
        fun skipDeviceDecoder(
            mimeType: String?,
            requiresSecureDecoder: Boolean,
            ownCanPlay: Set<String>,
        ): Boolean = !requiresSecureDecoder && mimeType != null && mimeType in DOLBY && mimeType in ownCanPlay
    }
}
