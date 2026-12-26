package com.github.damontecres.wholphin.ui.playback

import android.os.SystemClock
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.github.damontecres.wholphin.services.AutoProblems
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.LoadingState
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.VideoRange
import timber.log.Timber
import java.util.UUID

/**
 * Glowfin: "it just loads forever" (Ben's older TCL, Android 9, 2026-11-21).
 *
 * The TV's own video decoder had stopped answering. The player asked it to start, never got a reply
 * and never got an error either, so the loading circle spun for ever, for everything, even after
 * Glowfin was closed and opened again. Network trouble can't do this (it times out and reports an
 * error after a few seconds), so loading this long means the picture or sound part of the TV is stuck.
 *
 * This keeps an eye on the loading circle. When it has been going far too long it starts the video
 * again once with a brand new player, and if that loads for ever too it says so in plain words
 * (see [StuckPlayerException]) instead of leaving the circle spinning.
 *
 * Glowfin (Ben 2026-12-08, P1 "never more than 15 seconds without an answer"): after 5 seconds of loading the
 * player says what it is waiting on, and at 15 seconds a video playing straight from the file switches to Tower's
 * converted copy by itself (like Plex and Infuse do), instead of spinning for up to a minute and a half.
 */
enum class StuckReason {
    /** Loading normally (or playing) */
    NONE,

    /** Loading too long straight from the file: switch to Tower's converted copy */
    SLOW,

    /** Video is loaded and waiting, or the player is waiting on the TV's decoder, and nothing comes out */
    DECODER,

    /** Never started and we can't tell why */
    UNKNOWN,
}

/** The video loaded for ever. Shown as a plain-words page by ErrorMessage */
class StuckPlayerException(
    val reason: StuckReason,
) : Exception("The player kept loading and never started ($reason)")

/**
 * Pure decision, so it can be unit tested.
 *
 * @param loadingForMs how long the loading circle has been showing without a break
 * @param loadedAheadMs how much video is already loaded and waiting to be shown
 * @param waitingOnDecoder the player has been found waiting inside the TV's decoder on every recent look
 * @param started this video has shown a picture before
 * @param live a live TV channel (these may take long to start, and never have much loaded ahead)
 * @param converted Tower is already converting this video (there's no lighter copy to switch to)
 * @param driveWaking Tower's drive for this video was asleep and its wake-up read hasn't answered yet (bug check B2,
 * Ben 2026-12-12): the file is fine, so it gets [STUCK_DRIVE_WAKE_MS] before the switch to the converted copy.
 * Before, a drive that needed 15 seconds to spin up pushed the whole video onto the converted copy
 */
fun decideStuck(
    loadingForMs: Long,
    loadedAheadMs: Long,
    waitingOnDecoder: Boolean,
    started: Boolean,
    live: Boolean,
    converted: Boolean = false,
    driveWaking: Boolean = false,
): StuckReason =
    when {
        loadingForMs < STUCK_AFTER_MS -> StuckReason.NONE
        waitingOnDecoder -> StuckReason.DECODER
        loadedAheadMs >= STUCK_LOADED_AHEAD_MS -> StuckReason.DECODER
        !live && !converted && driveWaking && loadingForMs < STUCK_DRIVE_WAKE_MS -> StuckReason.NONE
        !live && !converted -> StuckReason.SLOW
        !started && !live && loadingForMs >= STUCK_NEVER_STARTED_MS -> StuckReason.UNKNOWN
        else -> StuckReason.NONE
    }

/**
 * Pure decision, so it can be unit tested: the line the player shows once loading has gone on for
 * [STUCK_SAY_WHY_MS], saying what it is waiting on. Null when it's too soon to say anything.
 */
fun stuckWords(
    loadingForMs: Long,
    loadedAheadMs: Long,
    waitingOnDecoder: Boolean,
    live: Boolean,
    converted: Boolean,
    started: Boolean = true,
    driveWaking: Boolean = false,
): Pair<String, String?>? =
    when {
        // Glowfin (Ben 2026-12-10, "Still waiting on Tower" pretty quick after pressing play): the very first load of
        // a video includes Tower opening the file (and finding the resume spot), so it gets a little longer
        loadingForMs < (if (started) STUCK_SAY_WHY_MS else STUCK_SAY_WHY_START_MS) -> {
            null
        }

        waitingOnDecoder || loadedAheadMs >= STUCK_LOADED_AHEAD_MS -> {
            "Your TV's player isn't answering yet" to "If it doesn't start soon, Glowfin starts it again by itself."
        }

        live -> {
            "Waiting on the channel" to null
        }

        converted -> {
            "Tower is still converting this" to "It may take a moment to start."
        }

        driveWaking -> {
            "Waking a sleeping drive" to "Tower's drive was asleep. It starts as soon as the drive is ready."
        }

        else -> {
            "Still waiting on Tower" to "If it isn't playing in a few seconds, Glowfin switches to Tower's converted copy."
        }
    }

/**
 * Pure decision, so it can be unit tested: when the load the player is in right now began.
 *
 * @param previous what the last look decided (0 when the last look wasn't loading, or it's a new video)
 * @param bufferingSince when the player last started loading, from its own report (0 when it didn't say)
 * @param lastSeekAt when the person last skipped (skipping around starts the wait again)
 * @param now the time of this look
 */
fun loadingStartedAt(
    previous: Long,
    bufferingSince: Long,
    lastSeekAt: Long,
    now: Long,
): Long {
    var since = if (previous == 0L) now else previous
    // The player started loading again after the last look: a new wait, so the clock starts over. When this
    // look is the first to see the load, it counts from when the load really began
    if (bufferingSince in 1..now && (previous == 0L || bufferingSince > previous)) since = bufferingSince
    if (lastSeekAt in (since + 1)..now) since = lastSeekAt
    return since
}

/** Where the player's own worker is right now (it is the one that talks to the TV's decoder) */
@OptIn(UnstableApi::class)
private fun playbackThreadStack(player: ExoPlayer): Array<StackTraceElement> =
    runCatching { player.playbackLooper.thread.stackTrace }.getOrDefault(emptyArray())

private fun inDecoder(stack: Array<StackTraceElement>): Boolean =
    stack.take(DECODER_FRAMES).any {
        it.className.startsWith("android.media.")
    }

/** Runs for as long as this player lives (it is one of the view model's jobs) */
@OptIn(UnstableApi::class)
internal fun PlaybackViewModel.watchForStuckPlayer(): Job =
    viewModelScope.launch(WholphinDispatchers.Main + ExceptionHandler()) {
        val exo = player as? ExoPlayer ?: return@launch
        var loadingSince = 0L
        var watchedItem: UUID? = null
        var decoderLooks = 0
        var saidWhyAt = -1L
        while (isActive) {
            delay(STUCK_LOOK_EVERY_MS)
            if (exo.isReleased || player !== exo || stuckGaveUp) return@launch
            val playback = state.value.currentPlayback
            if (playback == null ||
                state.value.loading != LoadingState.Success ||
                exo.playbackState != Player.STATE_BUFFERING
            ) {
                loadingSince = 0L
                decoderLooks = 0
                continue
            }
            val now = SystemClock.elapsedRealtime()
            if (playback.item.id != watchedItem) {
                watchedItem = playback.item.id
                loadingSince = 0L
                decoderLooks = 0
            }
            // Glowfin (Ben 2026-12-10): the wait is timed from when this load really began (the player says so the
            // moment it starts loading), not from an earlier look. Before, a short load, then a second or two of
            // picture, then another short load between two looks counted as one long wait, so "Still waiting on
            // Tower" popped up as the video started, and the 15 second switch could fire after a few seconds
            loadingSince = loadingStartedAt(loadingSince, bufferingSince, lastSeekAt, now)
            val stack = playbackThreadStack(exo)
            decoderLooks = if (inDecoder(stack)) decoderLooks + 1 else 0
            val live = playback.item.type == BaseItemKind.TV_CHANNEL
            // Glowfin (Ben 2026-12-17): loading on and on in the last seconds (Tower stuck on a damaged end) finishes
            // the video. Before, a converted copy stuck there loaded for ever on a black screen
            if (now - loadingSince >= NEAR_END_STUCK_MS && finishNearEndInstead("Kept loading")) return@launch
            val converted = playback.playMethod == PlayMethod.TRANSCODE
            val driveWaking = playbackPrep?.isWaking(playback.item.id) == true
            if (saidWhyAt != loadingSince && state.value.notice == null) {
                stuckWords(
                    loadingForMs = now - loadingSince,
                    loadedAheadMs = exo.totalBufferedDuration,
                    waitingOnDecoder = decoderLooks > 0,
                    live = live,
                    converted = converted,
                    started = firstReadyAt != 0L,
                    driveWaking = driveWaking,
                )?.let { (title, message) ->
                    saidWhyAt = loadingSince
                    // "busy" notes go away by themselves as soon as the picture moves again
                    showNotice(PlayerNotice(title = title, message = message, autoHideMs = 20_000L, busy = true))
                }
            }
            val reason =
                decideStuck(
                    loadingForMs = now - loadingSince,
                    loadedAheadMs = exo.totalBufferedDuration,
                    waitingOnDecoder = decoderLooks >= DECODER_LOOKS,
                    started = firstReadyAt != 0L,
                    live = live,
                    converted = converted,
                    driveWaking = driveWaking,
                )
            if (reason == StuckReason.NONE) continue
            Timber.w(
                "Player stuck loading (%s): item=%s, play=%s, loading for %s ms, loaded ahead %s ms, started=%s, player is at:\n%s",
                reason,
                playback.item.id,
                playback.playMethod,
                now - loadingSince,
                exo.totalBufferedDuration,
                firstReadyAt != 0L,
                stack.take(STACK_LINES).joinToString("\n") { "    at $it" },
            )
            onStuckPlayer(exo, playback, reason)
            return@launch
        }
    }

@OptIn(UnstableApi::class)
private fun PlaybackViewModel.onStuckPlayer(
    exo: ExoPlayer,
    playback: CurrentPlayback,
    reason: StuckReason,
) {
    val itemNow = playback.item.id
    if (stuckRetryFor == itemNow) {
        // A brand new player got stuck the same way: say so instead of loading for ever
        Timber.w("Still stuck after starting again, giving up on %s", itemNow)
        stuckGaveUp = true
        runCatching { exo.stop() }
        mutableState.update { it.copy(loading = LoadingState.Error(null, StuckPlayerException(reason))) }
        return
    }
    stuckRetryFor = itemNow
    val toConverted = reason == StuckReason.SLOW
    // Glowfin (W2): listed on Server > Health > Glowfin problems
    AutoProblems.note(
        if (toConverted) AutoProblems.FALLBACK else AutoProblems.STUCK,
        if (toConverted) {
            "Loaded too long (${playback.playMethod.serialName}), switched to Tower's converted copy"
        } else {
            "Player stuck ($reason, ${playback.playMethod.serialName}), started again"
        },
    )
    // Its own job: making the new player cancels the job this was called from
    viewModelScope.launch(WholphinDispatchers.Main + ExceptionHandler()) {
        if (toConverted) {
            showNotice(
                PlayerNotice(
                    title = "Switched to Tower's converted copy so it starts",
                    autoHideMs = 6_000L,
                    busy = true,
                ),
            )
        } else {
            showToast(context, "Still loading, so Glowfin is starting it again", Toast.LENGTH_SHORT)
        }
        val positionMs = exo.currentPosition.coerceAtLeast(0L)
        val video = playback.mediaSourceInfo.mediaStreams?.firstOrNull { it.type == MediaStreamType.VIDEO }
        withContext(WholphinDispatchers.IO) {
            createPlayer(
                isHdr = video?.videoRange == VideoRange.HDR,
                is4k = (video?.width ?: 0) > 2560,
                force = true,
            )
        }
        if (state.value.currentPlayback
                ?.item
                ?.id != itemNow
        ) {
            return@launch
        }
        mutableState.update { it.copy(currentPlayback = null) }
        changeStreams(
            item = currentItem.item,
            sourceId = playback.mediaSourceInfo.id,
            audioIndex = playback.audioIndex,
            subtitleIndex = playback.subtitleIndex,
            positionMs = positionMs,
            enableDirectPlay = !toConverted && playback.playMethod == PlayMethod.DIRECT_PLAY,
            enableDirectStream = !toConverted && playback.playMethod != PlayMethod.TRANSCODE,
        )
        player.prepare()
        player.play()
    }
}

/** Loading this long, the player says what it is waiting on (P1) */
internal const val STUCK_SAY_WHY_MS = 5_000L

/** The same for a video's very first load, before any picture (Tower is still opening the file) */
internal const val STUCK_SAY_WHY_START_MS = 8_000L

/** A video whose drive is still waking gets this long before the switch to Tower's converted copy */
internal const val STUCK_DRIVE_WAKE_MS = 40_000L

/** Loading this long without a break gets an answer: Tower's converted copy, or a new player (P1, was 20 s) */
internal const val STUCK_AFTER_MS = 15_000L

/** This much video loaded and still nothing on screen means the TV isn't showing what it is given */
internal const val STUCK_LOADED_AHEAD_MS = 8_000L

/** Never started at all, even as Tower's converted copy, and nothing above explains it (P1, was 90 s) */
internal const val STUCK_NEVER_STARTED_MS = 45_000L
private const val STUCK_LOOK_EVERY_MS = 3_000L

/** Looks in a row that must find the player waiting on the TV's decoder (it normally answers at once) */
private const val DECODER_LOOKS = 4
private const val DECODER_FRAMES = 6
private const val STACK_LINES = 12
