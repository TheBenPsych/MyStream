package com.github.damontecres.wholphin.util

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.github.damontecres.wholphin.services.BenflixWatchTime
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.playback.CurrentPlayback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackOrder
import org.jellyfin.sdk.model.api.PlaybackProgressInfo
import org.jellyfin.sdk.model.api.PlaybackStartInfo
import org.jellyfin.sdk.model.api.PlaybackStopInfo
import org.jellyfin.sdk.model.api.RepeatMode
import org.jellyfin.sdk.model.extensions.inWholeTicks
import timber.log.Timber
import java.util.Timer
import java.util.TimerTask
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Listens to playback and periodically saves playback activity to the server
 */
@OptIn(UnstableApi::class)
class TrackActivityPlaybackListener(
    private val api: ApiClient,
    private val player: Player,
    /** Benflix: count real watch time for the monthly and yearly stats (movies and episodes only) */
    private val countWatchTime: Boolean = false,
    /** Benflix: which door this is ("movies", "shows", "livetv") for this week's bar on My watching */
    private val watchDoor: String? = null,
    private val getState: () -> PlaybackItemState?,
) : Player.Listener {
    private val watchUser = if (countWatchTime || watchDoor != null) BenflixWatchTime.instance?.currentUserId() else null

    /** When it last started playing (or was last counted), 0 while paused or stopped */
    private var playingSinceMs = 0L

    /** Adds the time played since last time; null = keep counting only if it was already playing */
    @Synchronized
    private fun countWatched(stillPlaying: Boolean?) {
        if (watchUser == null) return
        val now = SystemClock.elapsedRealtime()
        if (playingSinceMs > 0) {
            BenflixWatchTime.instance?.add(
                userId = watchUser,
                ms = (now - playingSinceMs).coerceIn(0L, MAX_STEP_MS),
                door = watchDoor,
                monthly = countWatchTime,
            )
        }
        playingSinceMs = if (stillPlaying ?: (playingSinceMs > 0)) now else 0L
    }

    private val coroutineScope = CoroutineScope(SupervisorJob() + WholphinDispatchers.Main)
    private val task: TimerTask =
        object : TimerTask() {
            override fun run() {
                try {
                    countWatched(stillPlaying = null)
                    saveActivity(-1L)
                } catch (ex: Exception) {
                    Timber.w(ex, "Exception during track activity timer")
                }
            }
        }

    @Volatile
    private var initialized = false

    fun init() {
        launch("reportPlaybackStart") {
            getState.invoke()?.let { state ->
                Timber.v("reportPlaybackStart for ${state.itemId}")
                api.playStateApi.reportPlaybackStart(
                    PlaybackStartInfo(
                        canSeek = true,
                        itemId = state.itemId,
                        isPaused = withContext(WholphinDispatchers.Main) { !player.isPlaying },
                        playMethod = state.playMethod,
                        repeatMode = RepeatMode.REPEAT_NONE,
                        playbackOrder = PlaybackOrder.DEFAULT,
                        isMuted = false,
                        audioStreamIndex = state.audioStreamIndex,
                        subtitleStreamIndex = state.subtitleStreamIndex,
                        playSessionId = state.playSessionId,
                        liveStreamId = state.liveStreamId,
                    ),
                )

                val delay = 5.seconds.inWholeMilliseconds
                // Every x seconds, check if the video is playing
                TIMER.schedule(task, delay, delay)
                initialized = true
            }
        }
    }

    @Volatile
    private var released = false

    /**
     * Benflix (Batch list 1, A1): where this video's end credits start, or -1 when we don't know.
     * Stopping once the credits are rolling counts as watched, so a movie or episode quit during the
     * credits no longer stays in Continue watching.
     */
    @Volatile
    private var creditsStartMs = -1L

    /** Benflix: the end credits of [itemId] start at [startMs] (ignored for any other video) */
    fun creditsStartAt(
        itemId: UUID,
        startMs: Long,
    ) {
        if (getState.invoke()?.itemId == itemId) creditsStartMs = startMs
    }

    /**
     * Reports "stopped" once. Call it before the player itself is released, since it reads the
     * position from the player (a released player can report 0, which would wipe the resume spot)
     */
    fun release() {
//        player.removeListener(this)
        if (released) return
        released = true
        task.cancel()
        TIMER.purge()
        countWatched(false)
        BenflixWatchTime.instance?.flush(watchUser)
        val position = player.currentPosition.milliseconds
        val durationMs = player.duration
        // Benflix (A1): stopped while the end credits roll = watched (97% and up already counts, see WATCHED_PERCENT)
        val creditsAt = creditsStartMs
        val inCredits =
            creditsAt > 0 && durationMs > 0 &&
                position.inWholeMilliseconds >= creditsAt &&
                position.inWholeMilliseconds < durationMs * WATCHED_PERCENT / 100
        val countedMs = if (inCredits) durationMs else position.inWholeMilliseconds
        // Benflix: a finished anime episode gets ticked off on AniList (if the person signed in)
        getState.invoke()?.let { state ->
            com.github.damontecres.wholphin.services.AniListSync.instance
                ?.watched(state.itemId, countedMs, durationMs)
        }
        val after = afterStopped
        afterStopped = null
        // Benflix (Idea Box 25): the people ticked under "Also counts for", read now before the player forgets them
        val alsoFor =
            com.github.damontecres.wholphin.services.AlsoCountsFor.chosen.value
        com.github.damontecres.wholphin.services.DetailsPrefetch
            .playbackStopped()
        launch("reportPlaybackStopped") {
            try {
                getState.invoke()?.let { state ->
                    Timber.v("reportPlaybackStopped for ${state.itemId} at $position")
                    if (position < Duration.ZERO) {
                        Timber.w("Negative position when reporting playback stopped: %s", position)
                    }
                    try {
                        api.playStateApi.reportPlaybackStopped(
                            PlaybackStopInfo(
                                itemId = state.itemId,
                                positionTicks = position.inWholeTicks.takeIf { it >= 0 },
                                failed = false,
                                playSessionId = state.playSessionId,
                                liveStreamId = state.liveStreamId,
                            ),
                        )
                    } catch (ex: Exception) {
                        // Benflix (A2): Tower didn't hear "stopped" (Wi-Fi dropped?): keep the spot and send it later
                        if (countWatchTime && state.liveStreamId == null && position.inWholeMilliseconds > 0) {
                            com.github.damontecres.wholphin.services.WatchProgressQueue.instance?.let { queue ->
                                queue.add(
                                    queue.currentUserId(),
                                    state.itemId,
                                    position.inWholeMilliseconds,
                                    inCredits || (durationMs > 0 && position.inWholeMilliseconds >= durationMs * WATCHED_PERCENT / 100),
                                )
                            }
                        }
                        throw ex
                    }
                    if (inCredits) {
                        Timber.v("Stopped during the credits, marking ${state.itemId} watched")
                        api.playStateApi.markPlayedItem(state.itemId)
                    }
                    com.github.damontecres.wholphin.services.AlsoCountsFor.copyTo(
                        api = api,
                        people = alsoFor,
                        itemId = state.itemId,
                        positionMs = countedMs,
                        durationMs = durationMs,
                    )
                }
            } finally {
                // Benflix: runs after "stopped" is sent, so the server doesn't undo it
                if (after != null) launch("afterStopped") { after.invoke() }
            }
        }
    }

    @Volatile
    private var afterStopped: (suspend () -> Unit)? = null

    /**
     * Benflix: run [block] once "stopped" has been sent to the server (straight away if it
     * already was). Call it on the main thread.
     */
    fun runAfterStopped(block: suspend () -> Unit) {
        if (released) {
            launch("afterStopped") { block.invoke() }
        } else {
            afterStopped = block
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        countWatched(isPlaying)
        if (initialized) {
            saveActivity(-1)
        } else if (isPlaying) {
            init()
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) {
            Timber.v("onPlaybackStateChanged STATE_ENDED")
            saveActivity(player.duration)
        }
    }

    private fun saveActivity(position: Long) {
        launch("saveActivity") {
            getState.invoke()?.let { state ->
                val calcPosition =
                    withContext(WholphinDispatchers.Main) {
                        (if (position >= 0) position else player.currentPosition)
                    }
                if (calcPosition > 0) {
                    val isPaused = withContext(WholphinDispatchers.Main) { !player.isPlaying }
                    Timber.v("saveActivity: itemId=${state.itemId}, pos=$calcPosition")
                    api.playStateApi.reportPlaybackProgress(
                        PlaybackProgressInfo(
                            itemId = state.itemId,
                            positionTicks = calcPosition.milliseconds.inWholeTicks,
                            canSeek = true,
                            isPaused = isPaused,
                            isMuted = false,
                            playMethod = state.playMethod,
                            repeatMode = RepeatMode.REPEAT_NONE,
                            playbackOrder = PlaybackOrder.DEFAULT,
                            audioStreamIndex = state.audioStreamIndex,
                            subtitleStreamIndex = state.subtitleStreamIndex,
                            playSessionId = state.playSessionId,
                            liveStreamId = state.liveStreamId,
                        ),
                    )
                }
            }
        }
    }

    private fun launch(
        name: String,
        block: suspend CoroutineScope.() -> Unit,
    ) {
        coroutineScope.launchIO {
            try {
                block.invoke(this)
            } catch (ex: Exception) {
                Timber.w(ex, "Exception during %s", name)
            }
        }
    }

    companion object {
        private const val TAG = "TrackActivityPlaybackListener"

        private const val MAX_STEP_MS = 60_000L

        private val TIMER by lazy { Timer("$TAG-timer", true) }
    }
}

data class PlaybackItemState(
    val itemId: UUID,
    val playMethod: PlayMethod,
    val audioStreamIndex: Int? = null,
    val subtitleStreamIndex: Int? = null,
    val playSessionId: String? = null,
    val liveStreamId: String? = null,
) {
    constructor(
        playback: CurrentPlayback,
    ) : this(
        itemId = playback.item.id,
        playMethod = playback.playMethod,
        audioStreamIndex = playback.audioIndex.takeIf { it >= 0 },
        subtitleStreamIndex = playback.subtitleIndex.takeIf { it >= 0 },
        playSessionId = playback.playSessionId,
        liveStreamId = playback.liveStreamId,
    )
}

/**
 * Ben 2026-12-17 (E3): past this much of a video it counts as watched. Tower sets Jellyfin's own "watched" line to
 * the same 97% (benflix_keeper RESUME_MAX_PCT); it used to be Jellyfin's 90%, which marked an anime episode with no
 * ending song watched with 2 minutes of story left. Stopping in the credits still counts as watched.
 */
const val WATCHED_PERCENT = 97L
