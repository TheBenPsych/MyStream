@file:OptIn(markerClass = [UnstableApi::class])

package com.github.damontecres.wholphin.ui.playback

import android.os.Process
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.github.damontecres.wholphin.services.AutoProblems
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import timber.log.Timber
import java.util.Locale

/*
 * Glowfin (Ben 2026-12-24, "stuttering again" on the 55S450G): his report could not say why the picture stuttered.
 * It had "no picture check yet", because the picture check only runs from Fix a problem, and nothing else counts
 * frames. A stutter is one of three things, and each has its own fix:
 * - the TV throws frames away (its video chip or main chip can't keep up)
 * - the video runs out and stops to load (Tower, the drive or the Wi-Fi)
 * - neither, so every frame is shown on time (the file itself, or 24 pictures a second on a 60 Hz screen)
 *
 * This keeps those numbers for the last few minutes, so the next report answers it. It only reads counters the
 * player already keeps, every 10 seconds. It never restarts or changes anything (Ben 2026-11-18: no automatic pokes).
 */

/** The picture's counters between two looks while the video played straight through */
data class PictureLook(
    val movedMs: Long,
    val rendered: Int,
    val dropped: Int,
    /** How much video was loaded ahead at the end of this look */
    val aheadMs: Long,
    /** How busy Glowfin kept the TV's processor, 100 = one whole core */
    val cpuPercent: Int,
)

/** Pure (no Android), so it can be unit tested */
class PictureRecord {
    private val looks = ArrayDeque<PictureLook>()
    private var pauses = 0
    private var pausedMs = 0L
    private var told = false

    @Synchronized
    fun reset() {
        looks.clear()
        pauses = 0
        pausedMs = 0L
        told = false
    }

    /** @return true once per video, when the picture has clearly been choppy more than for a moment */
    @Synchronized
    fun add(
        look: PictureLook,
        videoFps: Float?,
    ): Boolean {
        looks.addLast(look)
        while (looks.size > KEEP_LOOKS) looks.removeFirst()
        if (told || looks.count { choppy(it, videoFps) } < TELL_AFTER_LOOKS) return false
        told = true
        return true
    }

    /** The video ran out and stopped to load (not after a skip, which always loads) */
    @Synchronized
    fun stoppedToLoad(ms: Long) {
        pauses++
        pausedMs += ms
    }

    @Synchronized
    fun report(videoFps: Float?): String {
        val loading = "stopped to load $pauses times (${seconds(pausedMs)} s)"
        if (looks.isEmpty()) return "not counted yet, $loading"
        val dropped = looks.sumOf { it.dropped }
        val all = dropped + looks.sumOf { it.rendered }
        return "last ${looks.sumOf { it.movedMs } / 1000} s: dropped $dropped of $all frames, " +
            "worst look ${looks.maxOf { it.dropped }}, choppy looks ${looks.count { choppy(it, videoFps) }} of ${looks.size}, " +
            "$loading, least loaded ahead ${seconds(looks.minOf { it.aheadMs })} s, " +
            "app cpu usually ${looks.map { it.cpuPercent }.sorted()[looks.size / 2]}% most ${looks.maxOf { it.cpuPercent }}%"
    }

    private fun choppy(
        look: PictureLook,
        videoFps: Float?,
    ) = decidePictureProblem(
        slowDecoderWhileChipCan = false,
        before = PictureSnapshot(0L, 0, 0),
        after = PictureSnapshot(look.movedMs, look.rendered, look.dropped),
        videoFps = videoFps,
    ) == PictureProblem.CHOPPY

    private fun seconds(ms: Long) = String.format(Locale.US, "%.1f", ms / 1000f)

    companion object {
        /** 5 minutes of looks */
        const val KEEP_LOOKS = 30

        /** This many choppy looks (of 10 seconds each) is a real stutter, not one busy moment */
        const val TELL_AFTER_LOOKS = 3
    }
}

/** What the picture has been doing, for problem reports (the picture's version of [SoundPath]) */
object PicturePath {
    private val record = PictureRecord()

    @Volatile private var decoder = "none yet"

    @Volatile private var video = "?"

    @Volatile private var fps: Float? = null

    /** A new video started: the counts start over (the decoder may be kept, so its name stays) */
    fun newVideo() {
        record.reset()
        video = "?"
        fps = null
    }

    fun decoder(name: String) {
        decoder = name
    }

    fun video(format: Format) {
        fps = format.frameRate.takeIf { it > 0f }
        video = "${format.sampleMimeType} ${format.codecs ?: ""} ${format.width}x${format.height} ${fps ?: "?"}fps"
    }

    fun stoppedToLoad(ms: Long) = record.stoppedToLoad(ms)

    fun add(look: PictureLook): Boolean = record.add(look, fps)

    fun report(): String = "decoder=$decoder, video=$video, ${record.report(fps)}"
}

/** Runs for as long as this player lives (it is one of the view model's jobs) */
internal fun PlaybackViewModel.recordPicture(): Job =
    viewModelScope.launch(WholphinDispatchers.Main + ExceptionHandler()) {
        val exo = player as? ExoPlayer ?: return@launch
        while (isActive) {
            val item = state.value.currentPlayback?.itemId
            val before = exo.pictureCounts()
            val cpuBefore = Process.getElapsedCpuTime()
            val startedAt = SystemClock.elapsedRealtime()
            delay(LOOK_MS)
            if (exo.isReleased || player !== exo) return@launch
            val after = exo.pictureCounts()
            // Only judged when it played straight through: no skip, pause, new video or stop to load in between
            if (item == null || before == null || after == null || item != state.value.currentPlayback?.itemId) continue
            if (lastSeekAt >= startedAt - SEEK_GRACE_MS || after.droppedFrames < before.droppedFrames ||
                after.renderedFrames < before.renderedFrames
            ) {
                continue
            }
            val wallMs = SystemClock.elapsedRealtime() - startedAt
            val movedMs = after.positionMs - before.positionMs
            if (exo.playbackParameters.speed != 1f || movedMs < wallMs * STRAIGHT_THROUGH || jumpedDuringCheck(movedMs, wallMs)) continue
            val look =
                PictureLook(
                    movedMs = movedMs,
                    rendered = after.renderedFrames - before.renderedFrames,
                    dropped = after.droppedFrames - before.droppedFrames,
                    aheadMs = exo.totalBufferedDuration,
                    cpuPercent = ((Process.getElapsedCpuTime() - cpuBefore) * 100 / wallMs).toInt(),
                )
            if (PicturePath.add(look)) {
                Timber.w("Picture isn't smooth: %s", PicturePath.report())
                AutoProblems.note(AutoProblems.FAIL, "Picture isn't smooth: ${PicturePath.report()}")
            }
        }
    }

private fun ExoPlayer.pictureCounts(): PictureSnapshot? {
    if (isReleased || playbackState != Player.STATE_READY || !isPlaying) return null
    val counters = videoDecoderCounters ?: return null
    counters.ensureUpdated()
    return PictureSnapshot(currentPosition, counters.renderedOutputBufferCount, counters.droppedBufferCount)
}

private const val LOOK_MS = 10_000L

/** The video must move on at least this share of the time that passed */
private const val STRAIGHT_THROUGH = 0.9f
