package com.github.damontecres.wholphin.services

import androidx.media3.common.Player
import com.github.damontecres.wholphin.data.model.AudioItem
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Benflix (Batch list 1, B1): "Fade between songs", off unless turned on in Settings.
 *
 * When on, a song fades out over its last few seconds and the next one fades in, but never between
 * two songs of the same album played in order: albums made to flow together (live albums, DJ mixes,
 * concept albums) stay seamless. When off the volume is never touched, so songs play back to back
 * with no gap (the player already lines up the next song before this one ends).
 */
class MusicFade(
    private val player: Player,
    private val scope: CoroutineScope,
    private val isOn: suspend () -> Boolean,
) : Player.Listener {
    @Volatile private var on = false
    private var job: Job? = null

    /** This song started by fading in (the one before faded out into it) */
    private var fadeInFrom = -1

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) start() else stop()
    }

    override fun onMediaItemTransition(
        mediaItem: androidx.media3.common.MediaItem?,
        reason: Int,
    ) {
        // Picked or skipped by hand: no fade-in, play at full volume straight away
        if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
            fadeInFrom = -1
            if (player.volume < 1f) player.volume = 1f
        }
    }

    private fun start() {
        if (job?.isActive == true) return
        job =
            scope.launch(WholphinDispatchers.Main) {
                var checked = 0L
                while (isActive) {
                    if (checked <= 0L) {
                        on = runCatching { isOn() }.getOrDefault(false)
                        checked = 5_000L
                    }
                    step()
                    delay(STEP_MS)
                    checked -= STEP_MS
                }
            }
    }

    private fun stop() {
        job?.cancel()
        job = null
    }

    private fun step() {
        if (!on) {
            if (player.volume < 1f) player.volume = 1f
            fadeInFrom = -1
            return
        }
        val duration = player.duration
        val position = player.currentPosition
        if (duration <= 0 || position < 0) return
        val index = player.currentMediaItemIndex
        val fadeOut =
            player.hasNextMediaItem() && !flowsOn(index) && duration > MIN_SONG_MS && duration - position < FADE_OUT_MS
        val out = if (fadeOut) ((duration - position).toFloat() / FADE_OUT_MS).coerceIn(0f, 1f) else 1f
        if (fadeOut) fadeInFrom = index + 1
        val into = if (fadeInFrom == index && position < FADE_IN_MS) (position.toFloat() / FADE_IN_MS).coerceIn(0.05f, 1f) else 1f
        if (fadeInFrom == index && position >= FADE_IN_MS) fadeInFrom = -1
        val volume = minOf(out, into)
        if (kotlin.math.abs(player.volume - volume) > 0.01f) player.volume = volume
    }

    /** The next song is the next one of the same album, so they flow together */
    private fun flowsOn(index: Int): Boolean {
        if (index < 0 || index + 1 >= player.mediaItemCount) return false
        val now = player.getMediaItemAt(index).localConfiguration?.tag as? AudioItem
        val next = player.getMediaItemAt(index + 1).localConfiguration?.tag as? AudioItem
        return now?.albumId != null && now.albumId == next?.albumId
    }

    companion object {
        private const val STEP_MS = 100L
        private const val FADE_OUT_MS = 4_000L
        private const val FADE_IN_MS = 2_000L
        private const val MIN_SONG_MS = 30_000L
    }
}
