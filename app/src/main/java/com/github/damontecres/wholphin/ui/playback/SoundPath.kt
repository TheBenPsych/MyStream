@file:OptIn(markerClass = [UnstableApi::class])

package com.github.damontecres.wholphin.ui.playback

import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.audio.AudioSink

/**
 * Counts the times the sound output found the sound off its time stamps during one video.
 * Pure, so it can be unit tested.
 */
class SoundTimeJumps {
    var count = 0
        private set

    /** How far ahead (+) or behind (-) of its time stamps the sound was at the last jump, in microseconds */
    var lastGapUs = 0L
        private set

    private var noted = false

    /** @return true once, when this video has had so many jumps that the sound is clearly playing wrong */
    fun add(
        expectedUs: Long,
        gotUs: Long,
    ): Boolean {
        count++
        lastGapUs = expectedUs - gotUs
        if (!noted && count >= MANY) {
            noted = true
            return true
        }
        return false
    }

    fun reset() {
        count = 0
        lastGapUs = 0L
        noted = false
    }

    companion object {
        /** A normal video has none; one or two can follow a damaged spot. This many means the sound is wrong */
        const val MANY = 5
    }
}

/**
 * Glowfin (Ben 2026-12-15): which way the sound took to the speakers, kept for problem reports. The robotic
 * sound on the Living Room TV could not be pinned on a decoder from his report, because the report never said
 * which decoder was in use. Now every report says: the decoder, what went in, what came out, and how often the
 * sound output found the sound off its time stamps.
 */
object SoundPath {
    @Volatile private var decoder = "none yet"

    @Volatile private var input = "?"

    @Volatile private var output = "?"

    @Volatile private var otherErrors = 0

    @Volatile private var lastOtherError = ""
    private val jumps = SoundTimeJumps()

    /** A new video started: the counts start over (the decoder may be kept, so its name stays) */
    @Synchronized
    fun newVideo() {
        jumps.reset()
        otherErrors = 0
        lastOtherError = ""
    }

    fun decoder(name: String) {
        decoder = name
    }

    fun input(format: Format) {
        input = "${format.sampleMimeType} ${format.channelCount}ch ${format.sampleRate}Hz"
    }

    fun output(config: AudioSink.AudioTrackConfig) {
        // Dolby handed to the TV or soundbar untouched: no decoder is used at all
        if (!Util.isEncodingLinearPcm(config.encoding)) decoder = "none (sent as it is)"
        output =
            "encoding=${config.encoding} channels=${Integer.bitCount(config.channelConfig)} ${config.sampleRate}Hz" +
            (if (config.tunneling) " tunneling" else "") + (if (config.offload) " offload" else "")
    }

    /** @return true once per video, when the sound is clearly off its time stamps again and again */
    @Synchronized
    fun sinkError(error: Exception): Boolean {
        if (error is AudioSink.UnexpectedDiscontinuityException) {
            return jumps.add(error.expectedPresentationTimeUs, error.actualPresentationTimeUs)
        }
        otherErrors++
        lastOtherError = error.javaClass.simpleName
        return false
    }

    @Synchronized
    fun report(): String =
        "decoder=$decoder, in=$input, out=$output, timeJumps=${jumps.count}" +
            (if (jumps.count > 0) " (last ${jumps.lastGapUs / 1000} ms)" else "") +
            (if (otherErrors > 0) ", otherErrors=$otherErrors ($lastOtherError)" else "")
}
