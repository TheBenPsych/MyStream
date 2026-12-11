@file:OptIn(markerClass = [UnstableApi::class])

package com.github.damontecres.wholphin.util

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.text.SubtitleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * One Pace S18 E16 (2026-12-10): a block in the middle of an MKV whose track number byte was 0 stopped the whole
 * video ("No valid varint length mask found"). The test file is 4 seconds of tone plus ASS subtitles, a cluster
 * every half second; a block in the third cluster gets the same damage. Robolectric, because media3's byte
 * reader checks Android's build info on first use.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class SkipDamagedMkvExtractorTest {
    private val file: ByteArray =
        javaClass.classLoader!!.getResource("mkv/tone-and-ass.mkv")!!.readBytes()

    private fun mkv() = MatroskaExtractor(SubtitleParser.Factory.UNSUPPORTED)

    @Test
    fun theUndamagedFileReadsToTheEnd() {
        val out = RecordingOutput()
        readAll(SkipDamagedMkvExtractor(mkv()), file, out)
        assertTrue("last sample at ${out.lastTimeUs}", out.lastTimeUs > 3_500_000L)
    }

    @Test
    fun withoutTheHopTheDamageStopsEverything() {
        try {
            readAll(mkv(), damaged(), RecordingOutput())
            fail("expected the damaged block to stop the plain reader")
        } catch (e: IllegalStateException) {
            assertEquals("No valid varint length mask found", e.message)
        }
    }

    @Test
    fun hopsOverTheDamagedSpotAndKeepsGoing() {
        val out = RecordingOutput()
        var noted = 0
        val extractor = SkipDamagedMkvExtractor(mkv()) { noted++ }
        readAll(extractor, damaged(), out)
        assertEquals(1, extractor.hops)
        assertEquals(1, noted)
        // Everything after the damaged cluster still came out, to the end of the file
        assertTrue("last sample at ${out.lastTimeUs}", out.lastTimeUs > 3_500_000L)
        // And the times never went backwards
        assertEquals(out.times.sorted(), out.times)
    }

    /** The file with the track number byte of the first block in its third cluster set to 0 */
    private fun damaged(): ByteArray {
        val bytes = file.copyOf()
        val clusters = clusterStarts(bytes)
        var p = clusters[2] + 4
        p += vintLength(bytes[p]) // cluster size
        // Children until the first SimpleBlock (0xA3) or BlockGroup (0xA0 then Block 0xA1)
        while (true) {
            val id = bytes[p].toInt() and 0xFF
            if (id == 0xA3 || id == 0xA1) {
                p += 1
                p += vintLength(bytes[p])
                bytes[p] = 0
                return bytes
            }
            if (id == 0xA0) {
                p += 1
                p += vintLength(bytes[p])
                continue
            }
            // Skip a one-byte-ID child (Timecode 0xE7, Position 0xA7, PrevSize 0xAB)
            p += 1
            val sizeLen = vintLength(bytes[p])
            p += sizeLen + vintValue(bytes, p, sizeLen).toInt()
        }
    }

    private fun clusterStarts(bytes: ByteArray): List<Int> =
        (0..bytes.size - 4).filter {
            bytes[it] == 0x1F.toByte() &&
                bytes[it + 1] == 0x43.toByte() &&
                bytes[it + 2] == 0xB6.toByte() &&
                bytes[it + 3] == 0x75.toByte()
        }

    private fun vintLength(first: Byte): Int {
        val b = first.toInt() and 0xFF
        for (i in 0 until 8) if (b and (0x80 shr i) != 0) return i + 1
        error("bad vint")
    }

    private fun vintValue(
        bytes: ByteArray,
        at: Int,
        length: Int,
    ): Long {
        var v = (bytes[at].toLong() and 0xFF) and ((0x80 shr (length - 1)) - 1).toLong()
        for (i in 1 until length) v = (v shl 8) or (bytes[at + i].toLong() and 0xFF)
        return v
    }

    private fun readAll(
        extractor: Extractor,
        bytes: ByteArray,
        out: RecordingOutput,
    ) {
        val reader = ByteReader(bytes)
        var input = DefaultExtractorInput(reader, 0, bytes.size.toLong())
        assertTrue(extractor.sniff(input))
        input = DefaultExtractorInput(reader.at(0), 0, bytes.size.toLong())
        extractor.init(out)
        val holder = PositionHolder()
        var guard = 0
        while (guard++ < 100_000) {
            when (extractor.read(input, holder)) {
                Extractor.RESULT_END_OF_INPUT -> return
                Extractor.RESULT_SEEK -> input = DefaultExtractorInput(reader.at(holder.position), holder.position, bytes.size.toLong())
            }
        }
        fail("never finished")
    }

    private class ByteReader(
        private val bytes: ByteArray,
    ) : DataReader {
        private var pos = 0

        fun at(position: Long): ByteReader = also { pos = position.toInt() }

        override fun read(
            buffer: ByteArray,
            offset: Int,
            length: Int,
        ): Int {
            if (pos >= bytes.size) return C.RESULT_END_OF_INPUT
            // Small reads, like a network would give
            val n = minOf(length, bytes.size - pos, 777)
            System.arraycopy(bytes, pos, buffer, offset, n)
            pos += n
            return n
        }
    }

    private class RecordingOutput : ExtractorOutput {
        val times = mutableListOf<Long>()
        val lastTimeUs get() = times.maxOrNull() ?: -1L
        private val tracks = mutableMapOf<Int, TrackOutput>()

        override fun track(
            id: Int,
            type: Int,
        ): TrackOutput = tracks.getOrPut(id) { Track(if (type == C.TRACK_TYPE_AUDIO) times else null) }

        override fun endTracks() = Unit

        override fun seekMap(seekMap: SeekMap) = Unit
    }

    private class Track(
        private val times: MutableList<Long>?,
    ) : TrackOutput {
        private val sink = ByteArray(64 * 1024)

        override fun format(format: Format) = Unit

        override fun sampleData(
            input: DataReader,
            length: Int,
            allowEndOfInput: Boolean,
            sampleDataPart: Int,
        ): Int {
            val r = input.read(sink, 0, minOf(length, sink.size))
            if (r == C.RESULT_END_OF_INPUT && !allowEndOfInput) throw java.io.EOFException()
            return r
        }

        override fun sampleData(
            data: ParsableByteArray,
            length: Int,
            sampleDataPart: Int,
        ) {
            data.skipBytes(length)
        }

        override fun sampleMetadata(
            timeUs: Long,
            flags: Int,
            size: Int,
            offset: Int,
            cryptoData: TrackOutput.CryptoData?,
        ) {
            times?.add(timeUs)
        }
    }
}
