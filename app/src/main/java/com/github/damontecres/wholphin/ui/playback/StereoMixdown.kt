package com.github.damontecres.wholphin.ui.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/**
 * Glowfin: surround sound (5.1, 7.1...) is mixed down to plain two-speaker sound inside the app
 * whenever "Surround to soundbar" is off (see [SurroundPassthrough]).
 *
 * Why (Ben, 2026-12-15): Ghosts and The Great North sounded tinny, quiet and robotic, but only on
 * the TV with the soundbar. Without this the app hands the TV six separate channels and leaves the
 * mixing to the TV and soundbar, and some do it badly: the voices (the centre channel) get lost or
 * mangled. Two-speaker shows were fine, which is why it looked random. Mixing here gives every TV,
 * phone and soundbar the same simple stereo sound.
 *
 * Sound that already has one or two channels passes through untouched.
 */
@OptIn(UnstableApi::class)
class StereoMixdown : BaseAudioProcessor() {
    private var mix: Mix? = null
    private var mixChannels = 0

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val floats = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        if (!floats && inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) return AudioFormat.NOT_SET
        mixFor(inputAudioFormat.channelCount) ?: return AudioFormat.NOT_SET
        return AudioFormat(inputAudioFormat.sampleRate, 2, inputAudioFormat.encoding)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val floats = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val channels = inputAudioFormat.channelCount
        if (mixChannels != channels) {
            mix = mixFor(channels)
            mixChannels = channels
        }
        val m = mix ?: return
        val sampleBytes = if (floats) 4 else 2
        val frames = inputBuffer.remaining() / (sampleBytes * channels)
        val out = replaceOutputBuffer(frames * 2 * sampleBytes)
        val frame = FloatArray(channels)
        repeat(frames) {
            for (c in 0 until channels) {
                frame[c] = if (floats) inputBuffer.float else inputBuffer.short.toFloat()
            }
            val l = m.left(frame)
            val r = m.right(frame)
            if (floats) {
                out.putFloat(l.coerceIn(-1f, 1f))
                out.putFloat(r.coerceIn(-1f, 1f))
            } else {
                out.putShort(l.coerceIn(-32768f, 32767f).toInt().toShort())
                out.putShort(r.coerceIn(-32768f, 32767f).toInt().toShort())
            }
        }
        // Whatever is left is less than one whole frame; a sink never sends that
        inputBuffer.position(inputBuffer.limit())
        out.flip()
    }

    override fun onReset() {
        mix = null
        mixChannels = 0
    }

    /** How much of each incoming channel goes to the left and to the right speaker */
    class Mix(
        val toLeft: FloatArray,
        val toRight: FloatArray,
    ) {
        fun left(frame: FloatArray): Float = sum(frame, toLeft)

        fun right(frame: FloatArray): Float = sum(frame, toRight)

        private fun sum(
            frame: FloatArray,
            gains: FloatArray,
        ): Float {
            var s = 0f
            for (i in gains.indices) s += frame[i] * gains[i]
            return s
        }
    }

    companion object {
        // Voices live in the centre channel, so it is kept as loud as the front pair; the sound
        // from behind is quieter, and the rumble channel only adds a little
        private const val FRONT = 0.5f
        private const val CENTRE = 0.5f
        private const val BACK = 0.35f
        private const val RUMBLE = 0.2f

        private enum class Spot { LEFT, RIGHT, CENTRE, RUMBLE, BACK_LEFT, BACK_RIGHT, BACK_CENTRE }

        /** Android's channel order for each channel count (the order every decoder here outputs) */
        private fun layout(channels: Int): List<Spot>? =
            when (channels) {
                3 -> {
                    listOf(Spot.LEFT, Spot.RIGHT, Spot.CENTRE)
                }

                4 -> {
                    listOf(Spot.LEFT, Spot.RIGHT, Spot.BACK_LEFT, Spot.BACK_RIGHT)
                }

                5 -> {
                    listOf(Spot.LEFT, Spot.RIGHT, Spot.CENTRE, Spot.BACK_LEFT, Spot.BACK_RIGHT)
                }

                6 -> {
                    listOf(Spot.LEFT, Spot.RIGHT, Spot.CENTRE, Spot.RUMBLE, Spot.BACK_LEFT, Spot.BACK_RIGHT)
                }

                7 -> {
                    listOf(
                        Spot.LEFT,
                        Spot.RIGHT,
                        Spot.CENTRE,
                        Spot.RUMBLE,
                        Spot.BACK_LEFT,
                        Spot.BACK_RIGHT,
                        Spot.BACK_CENTRE,
                    )
                }

                8 -> {
                    listOf(
                        Spot.LEFT,
                        Spot.RIGHT,
                        Spot.CENTRE,
                        Spot.RUMBLE,
                        Spot.BACK_LEFT,
                        Spot.BACK_RIGHT,
                        Spot.BACK_LEFT,
                        Spot.BACK_RIGHT,
                    )
                }

                else -> {
                    null
                }
            }

        /** The mix for this many channels, or null when there is nothing to mix (mono, stereo, unknown) */
        fun mixFor(channels: Int): Mix? {
            val spots = layout(channels) ?: return null
            val l = FloatArray(channels)
            val r = FloatArray(channels)
            spots.forEachIndexed { i, spot ->
                when (spot) {
                    Spot.LEFT -> {
                        l[i] = FRONT
                    }

                    Spot.RIGHT -> {
                        r[i] = FRONT
                    }

                    Spot.CENTRE -> {
                        l[i] = CENTRE
                        r[i] = CENTRE
                    }

                    Spot.RUMBLE -> {
                        l[i] = RUMBLE
                        r[i] = RUMBLE
                    }

                    Spot.BACK_LEFT -> {
                        l[i] = BACK
                    }

                    Spot.BACK_RIGHT -> {
                        r[i] = BACK
                    }

                    Spot.BACK_CENTRE -> {
                        l[i] = BACK * 0.7f
                        r[i] = BACK * 0.7f
                    }
                }
            }
            return Mix(l, r)
        }

        /** The sound steps for a player with surround passthrough off */
        fun processors(): Array<AudioProcessor> = arrayOf(StereoMixdown())
    }
}
