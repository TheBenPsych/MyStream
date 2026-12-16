@file:OptIn(markerClass = [UnstableApi::class])

package com.github.damontecres.wholphin.ui.playback

import android.os.Looper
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
class OwnDolbyDecoder(
    /**
     * True on the player's own working thread. The sound output may only ever be asked things there: asking
     * it from the app's main thread made the player refuse every video in 1.0.879 ("accessed on multiple
     * threads"), because Glowfin's own decoder asks the sound output before it answers.
     */
    private val onPlayerThread: () -> Boolean = {
        val looper = Looper.myLooper()
        looper != null && looper != Looper.getMainLooper()
    },
) {
    /** The kinds of Dolby sound Glowfin's own decoder can play on this device; null until it has been asked */
    @Volatile
    internal var ownCanPlay: Set<String>? = null

    /** The sound parts the player was built with. Kept only; nothing is asked of them until the player does */
    @Volatile
    private var renderers: List<Renderer> = emptyList()

    /** Hands out the device's decoders as before, except none for Dolby sound that Glowfin decodes itself */
    fun selector(base: MediaCodecSelector): MediaCodecSelector =
        MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            // Only Dolby sound makes it look at Glowfin's own decoder at all
            if (mimeType in DOLBY && skipDeviceDecoder(mimeType, requiresSecureDecoder, known())) {
                emptyList()
            } else {
                base.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
            }
        }

    /**
     * Remembers the sound parts the player was just built with. It must not ask them anything here: this
     * runs on the app's main thread, and the sound output behind them belongs to the player's thread.
     */
    fun built(renderers: List<Renderer>) {
        this.renderers = renderers.toList()
    }

    /**
     * What Glowfin's own decoder plays, found the first time the player itself asks for a decoder (on its
     * own thread). Anywhere else the device's decoders are simply offered as before.
     */
    private fun known(): Set<String> {
        ownCanPlay?.let { return it }
        val parts = renderers
        if (parts.isEmpty() || !onPlayerThread()) return emptySet()
        return look(parts).also {
            ownCanPlay = it
            Timber.i("Dolby sound decoded by Glowfin's own decoder: %s", it.ifEmpty { "none (the device's is used)" })
        }
    }

    /** Is there a sound part of Glowfin's own (not one that uses the device's decoders) that plays Dolby? */
    private fun look(renderers: List<Renderer>): Set<String> =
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
