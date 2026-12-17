package com.github.damontecres.wholphin.ui.playback

import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import com.github.damontecres.wholphin.services.AutoProblems
import com.github.damontecres.wholphin.ui.launchIO
import kotlinx.coroutines.CancellationException
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber
import java.util.UUID

/**
 * Glowfin (Ben 2026-12-17, One Pace S19 E18 on the Living Room TV): "it occurs in the last 25 seconds and I can't
 * finish the episode".
 *
 * The last bit of the file was damaged. The TV's player showed coloured blocks there and then gave up, so Glowfin
 * did what it does for any broken file: asked Tower to repackage it, then to convert it. Tower copied the same
 * damaged bit (more coloured blocks), then got stuck on it, and the player sat on a black screen saying Tower was
 * converting. The episode never ended, so it never counted as watched and Up next never came.
 *
 * Near the very end there's nothing worth that rescue: what's left is a few seconds of the closing scene or the
 * credits. So when the player fails, or keeps loading, in the last [NEAR_END_MS] of a video (or once its credits
 * have started), Glowfin finishes the video instead: it counts as watched, Up next comes as usual, and Ben's Server
 * page gets a "Last part of the file is damaged" report so the file can be swapped.
 */
fun shouldFinishNearEnd(
    positionMs: Long,
    durationMs: Long,
    creditsStarted: Boolean,
    live: Boolean,
): Boolean {
    if (live) return false
    if (creditsStarted) return true
    if (durationMs <= 0L || positionMs < 0L) return false
    // A very short video (a trailer, a clip) isn't "mostly watched" 60 seconds from its end
    if (durationMs < MIN_VIDEO_MS) return false
    return durationMs - positionMs <= NEAR_END_MS
}

/** How long the player may keep loading this close to the end before the video is finished instead */
internal const val NEAR_END_STUCK_MS = 8_000L

/** The last this-much of a video counts as "the very end" */
internal const val NEAR_END_MS = 60_000L

/** Videos shorter than this never get finished early */
internal const val MIN_VIDEO_MS = 10 * 60_000L

/** Videos already finished early since the app started (once each, so a person who goes back can still try) */
private val finishedEarly: MutableSet<UUID> = java.util.Collections.synchronizedSet(mutableSetOf())

/**
 * Finishes the current video when it is at its very end (see [shouldFinishNearEnd]). Returns true when it did, so
 * the caller leaves the player alone (no restart, no switch to Tower's converted copy).
 */
internal fun PlaybackViewModel.finishNearEndInstead(why: String): Boolean {
    val playback = state.value.currentPlayback ?: return false
    val item = playback.item
    if (item.type == BaseItemKind.TV_CHANNEL || item.type == BaseItemKind.TRAILER) return false
    val positionMs = player.currentPosition
    val durationMs =
        player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
            ?: item.data.runTimeTicks?.let { it / 10_000L }
            ?: 0L
    if (!shouldFinishNearEnd(positionMs, durationMs, outroReached || creditsReached, live = false)) return false
    if (!finishedEarly.add(item.id)) return false
    Timber.w("%s %s ms from the end of %s, finishing the video instead", why, durationMs - positionMs, item.id)
    AutoProblems.note(AutoProblems.FIXER, "$why in the last seconds of a video, so it was finished instead")
    runCatching { player.pause() }
    runCatching { player.stop() }
    showNotice(
        PlayerNotice(
            title = "The last few seconds of this file are damaged",
            message = "So Glowfin finished it for you. Ben gets a note to swap the file.",
            autoHideMs = 8_000L,
        ),
    )
    val data = item.data
    val title =
        if (data.seriesName != null) {
            "${data.seriesName} S${data.parentIndexNumber ?: 0}E${data.indexNumber ?: 0} - ${data.name.orEmpty()}"
        } else {
            data.name.orEmpty()
        }
    // First, while this is still the current episode (Up next moves on from it)
    viewModelScope.launchIO { markLeavingEpisodeWatched() }
    viewModelScope.launchIO {
        try {
            benflixProblems?.report(item.id, title, NEAR_END_PROBLEM)
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.w(ex, "Could not report the damaged end")
        }
    }
    onVideoFinished()
    return true
}

private const val NEAR_END_PROBLEM = "Last part of the file is damaged (found automatically)"
