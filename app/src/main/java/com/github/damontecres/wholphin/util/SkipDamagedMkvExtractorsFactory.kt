@file:OptIn(markerClass = [UnstableApi::class])

package com.github.damontecres.wholphin.util

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ParserException
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.ForwardingExtractor
import androidx.media3.extractor.ForwardingExtractorOutput
import androidx.media3.extractor.ForwardingExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.mkv.MatroskaExtractor
import timber.log.Timber

/**
 * Glowfin (Ben 2026-12-10, One Pace S18 E16 on the TCL): a small damaged bit in an MKV file stopped the whole video.
 *
 * About 18 minutes in, the player's MKV reader met a block that didn't make sense ("No valid varint length mask
 * found"), gave up on the whole file, and Glowfin had to fall back to Tower converting the rest of the episode.
 * Converting 1080p on Tower made the picture stutter and brought up "The video keeps stopping to load".
 *
 * Other players (mpv, VLC, ffmpeg on Tower) just look for the next group of frames (an MKV "cluster") and carry on,
 * and that's what this does: a damaged spot costs a second or two of the video instead of the whole episode playing
 * as a converted copy. Only once the file has started playing (its seek map is out), at most [MAX_HOPS] times per
 * load and at most [MAX_SCAN_BYTES] ahead each time; past that it reports the file as damaged like before.
 */
class SkipDamagedMkvExtractorsFactory(
    delegate: ExtractorsFactory,
    private val onHop: () -> Unit = {},
) : ForwardingExtractorsFactory(delegate) {
    override fun createExtractors(): Array<Extractor> = wrap(super.createExtractors())

    override fun createExtractors(
        uri: Uri,
        responseHeaders: Map<String, List<String>>,
    ): Array<Extractor> = wrap(super.createExtractors(uri, responseHeaders))

    private fun wrap(extractors: Array<Extractor>): Array<Extractor> =
        Array(extractors.size) { SkipDamagedMkvExtractor(extractors[it], onHop) }
}

/** Wraps one extractor; only acts when it turns out to be reading an MKV (Matroska/WebM) file */
class SkipDamagedMkvExtractor(
    delegate: Extractor,
    private val onHop: () -> Unit = {},
) : ForwardingExtractor(delegate) {
    private var isMkv = delegate.underlyingImplementation is MatroskaExtractor
    private var started = false
    private var hopping = false
    private var scanned = 0L

    /** How many damaged spots this load has hopped over */
    var hops = 0
        private set

    override fun sniff(input: ExtractorInput): Boolean {
        val ok = super.sniff(input)
        if (ok && !isMkv) {
            input.resetPeekPosition()
            val head = ByteArray(EBML_MAGIC.size)
            isMkv = input.peekFully(head, 0, head.size, true) && head.contentEquals(EBML_MAGIC)
            input.resetPeekPosition()
        }
        return ok
    }

    override fun init(output: ExtractorOutput) {
        super.init(
            object : ForwardingExtractorOutput(output) {
                override fun seekMap(seekMap: SeekMap) {
                    started = true
                    super.seekMap(seekMap)
                }
            },
        )
    }

    override fun seek(
        position: Long,
        timeUs: Long,
    ) {
        // The person skipped (or the player started over): reading starts afresh at a good spot
        hopping = false
        super.seek(position, timeUs)
    }

    override fun read(
        input: ExtractorInput,
        seekPosition: PositionHolder,
    ): Int {
        if (hopping) return hopToNextCluster(input)
        return try {
            super.read(input, seekPosition)
        } catch (e: IllegalStateException) {
            damaged(input, e)
        } catch (e: ParserException) {
            if (!e.contentIsMalformed) throw e
            damaged(input, e)
        }
    }

    private fun damaged(
        input: ExtractorInput,
        e: Exception,
    ): Int {
        if (!isMkv || !started || hops >= MAX_HOPS) {
            // Not something we can step over: say plainly that the file is damaged (the player then reports it
            // as a "Possibly damaged file" and plays Tower's copy)
            throw e as? ParserException ?: ParserException.createForMalformedContainer(e.message, e)
        }
        hops++
        Timber.w(e, "Damaged spot in the MKV at byte %s, looking for the next cluster (hop %s)", input.position, hops)
        runCatching { onHop() }
        // The reader's half-read block is no good: start it fresh, as after a skip
        super.seek(input.position, 0L)
        hopping = true
        scanned = 0L
        return hopToNextCluster(input)
    }

    /**
     * Moves the input to the next cluster's start. Safe to call again after a network hiccup part way (the bytes
     * already passed stay passed), which is why it is driven by [hopping].
     */
    private fun hopToNextCluster(input: ExtractorInput): Int {
        val buf = ByteArray(SCAN_CHUNK)
        while (true) {
            if (scanned > MAX_SCAN_BYTES) {
                hopping = false
                throw ParserException.createForMalformedContainer("No MKV cluster found after a damaged spot", null)
            }
            input.resetPeekPosition()
            val n = peekUpTo(input, buf)
            if (n <= 0) {
                hopping = false
                return Extractor.RESULT_END_OF_INPUT
            }
            val at = indexOf(buf, n, CLUSTER_ID)
            if (at >= 0) {
                input.resetPeekPosition()
                input.skipFully(at)
                hopping = false
                Timber.i("Carrying on from the next cluster at byte %s", input.position)
                return Extractor.RESULT_CONTINUE
            }
            if (n < CLUSTER_ID.size) {
                // The last few bytes of the file, and no cluster in them
                hopping = false
                return Extractor.RESULT_END_OF_INPUT
            }
            // Keep the last few bytes, in case the cluster's ID starts right at the edge of this chunk
            val step = n - (CLUSTER_ID.size - 1)
            input.resetPeekPosition()
            input.skipFully(step)
            scanned += step
        }
    }

    private fun peekUpTo(
        input: ExtractorInput,
        buf: ByteArray,
    ): Int {
        var filled = 0
        while (filled < buf.size) {
            val r = input.peek(buf, filled, buf.size - filled)
            if (r == C.RESULT_END_OF_INPUT) break
            filled += r
        }
        return filled
    }

    companion object {
        /** EBML header ID, the first 4 bytes of every MKV/WebM file */
        private val EBML_MAGIC = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte())

        /** Matroska Cluster element ID */
        private val CLUSTER_ID = byteArrayOf(0x1F, 0x43, 0xB6.toByte(), 0x75)

        private const val SCAN_CHUNK = 64 * 1024
        internal const val MAX_HOPS = 20
        internal const val MAX_SCAN_BYTES = 64L * 1024 * 1024

        internal fun indexOf(
            buf: ByteArray,
            length: Int,
            pattern: ByteArray,
        ): Int {
            outer@ for (i in 0..length - pattern.size) {
                for (j in pattern.indices) if (buf[i + j] != pattern[j]) continue@outer
                return i
            }
            return -1
        }
    }
}
