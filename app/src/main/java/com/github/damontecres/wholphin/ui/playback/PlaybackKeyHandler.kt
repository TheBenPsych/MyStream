package com.github.damontecres.wholphin.ui.playback

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.media3.common.Player
import androidx.media3.common.util.Util
import com.github.damontecres.wholphin.preferences.DpadSeekMode
import com.github.damontecres.wholphin.ui.seekBack
import kotlin.time.Duration

/**
 * Handles [KeyEvent]s during playback on [PlaybackPage]
 */
class PlaybackKeyHandler(
    private val player: Player,
    private val controlsEnabled: Boolean,
    private val skipWithLeftRight: Boolean,
    private val seekBack: Duration,
    private val seekForward: Duration,
    private val getDurationMs: () -> Long,
    private val controllerViewState: ControllerViewState,
    private val updateSkipIndicator: (Long) -> Unit,
    private val clearSkipIndicator: () -> Unit,
    private val skipBackOnResume: Duration?,
    private val oneClickPause: Boolean,
    private val onInteraction: () -> Unit,
    private val onStop: () -> Unit,
    private val onPlaybackDialogTypeClick: (PlaybackDialogType) -> Unit,
    private val isDpadSeekVisible: () -> Boolean = { false },
    private val onDpadSeek: (Long) -> Unit = { },
    private val dpadSeekMode: DpadSeekMode,
    private val onSeekToNext: () -> Unit,
    private val onPSeekToPrevious: () -> Unit,
    private val onDoubleSkipBack: () -> Unit = {},
) {
    private var lastSkipBackAt = 0L

    /** Benflix "What did they say?": two quick rewinds in a row */
    fun noteSkipBack() {
        val now = System.currentTimeMillis()
        if (now - lastSkipBackAt < DOUBLE_SKIP_BACK_MS) {
            lastSkipBackAt = 0L
            onDoubleSkipBack.invoke()
        } else {
            lastSkipBackAt = now
        }
    }

    private var leftHandledByRepeat = false
    private var rightHandledByRepeat = false

    /** A held skip got to the start or the end of the video: nothing more to skip until the button is let go */
    private var holdReachedEdge = false

    fun onKeyEvent(it: KeyEvent): Boolean {
        if (it.type == KeyEventType.KeyUp) onInteraction.invoke()

        if (!controlsEnabled) {
            return false
        } else if (handleHoldSkip(it)) {
            return true
        } else if (it.type != KeyEventType.KeyUp) {
            // Up acts when it's let go. The press itself is kept here while the controls are hidden, or Android moves
            // the highlight off the video first and the letting go never arrives (Up then did nothing).
            return isUp(it) && !controllerViewState.controlsVisible
        }

        var result = true
        if (isDirectionalDpad(it) || isEnterKey(it) || isControllerMedia(it)) {
            if (!controllerViewState.controlsVisible) {
                if (skipWithLeftRight && isSkipBack(it)) {
                    seekBy(-seekBack)
                    noteSkipBack()
                } else if (skipWithLeftRight && isSkipForward(it)) {
                    seekBy(seekForward)
                } else if (isUp(it)) {
                    // Ben 2026-12-27: Up goes straight to the seek bar (Story and details is in the player's Settings)
                    controllerViewState.showControls(onSeekBar = true)
                } else if (isEnterKey(it) && isDpadSeekVisible()) {
                    // If d-pad seek bar is visible, hide it
                    clearSkipIndicator.invoke()
                } else if (oneClickPause && isEnterKey(it)) {
                    val wasPlaying = player.isPlaying
                    Util.handlePlayPauseButtonAction(player)
                    if (!wasPlaying) {
                        skipBackOnResume?.let {
                            player.seekBack(it)
                        }
                    }
                } else {
                    controllerViewState.showControls()
                }
            } else {
                // When controller is visible, its buttons will handle pulsing
            }
        } else if (isMedia(it)) {
            when (it.key) {
                Key.MediaPlay, Key.MediaPause, Key.MediaPlayPause -> {
                    // no-op, MediaSession will handle
                }

                Key.MediaFastForward, Key.MediaSkipForward -> {
                    skipInPlayer(seekForward.inWholeMilliseconds)
                }

                Key.MediaRewind, Key.MediaSkipBackward -> {
                    skipInPlayer(-seekBack.inWholeMilliseconds)
                    noteSkipBack()
                }

                Key.MediaNext -> {
                    onSeekToNext.invoke()
                }

                Key.MediaPrevious -> {
                    onPSeekToPrevious.invoke()
                }

                Key.Captions -> {
                    onPlaybackDialogTypeClick.invoke(PlaybackDialogType.CAPTIONS)
                }

                Key.MediaAudioTrack -> {
                    onPlaybackDialogTypeClick.invoke(PlaybackDialogType.AUDIO)
                }

                Key.MediaStop -> {
                    onStop.invoke()
                }

                else -> {
                    result = false
                }
            }
        } else if (isEnterKey(it) && !controllerViewState.controlsVisible) {
            controllerViewState.showControls()
        } else if (isBackKey(it) && controllerViewState.controlsVisible) {
            // TODO change this to a BackHandler?
            controllerViewState.hideControls()
        } else {
            controllerViewState.pulseControls()
            result = false
        }
        return result
    }

    private fun handleHoldSkip(event: KeyEvent): Boolean {
        if (
            controllerViewState.controlsVisible ||
            !skipWithLeftRight ||
            (!isSkipBack(event) && !isSkipForward(event))
        ) {
            return false
        }

        val isBack = isSkipBack(event)
        return when (event.type) {
            KeyEventType.KeyDown -> {
                val repeatCount = event.nativeKeyEvent.repeatCount
                if (repeatCount > 0) {
                    if (repeatCount < HOLD_TO_SEEK_REPEAT_START_COUNT) {
                        setHandledByRepeat(isBack = isBack, handled = false)
                        return true
                    }
                    val multiplier =
                        calculateSeekAccelerationMultiplier(
                            repeatCount = repeatCount - HOLD_TO_SEEK_REPEAT_START_COUNT,
                            durationMs = normalizedDurationMs(),
                        )
                    setHandledByRepeat(isBack = isBack, handled = true)
                    if (!holdReachedEdge) {
                        seekWithMultiplier(isBack = isBack, multiplier = multiplier)
                    }
                } else {
                    holdReachedEdge = false
                    setHandledByRepeat(isBack = isBack, handled = false)
                }
                true
            }

            KeyEventType.KeyUp -> {
                if (!handledByRepeat(isBack = isBack)) {
                    seekWithMultiplier(isBack = isBack, multiplier = 1)
                    if (isBack) noteSkipBack()
                }
                setHandledByRepeat(isBack = isBack, handled = false)
                holdReachedEdge = false
                true
            }

            else -> {
                false
            }
        }
    }

    private fun seekWithMultiplier(
        isBack: Boolean,
        multiplier: Int,
    ) {
        if (isBack) {
            val skipDuration = seekBack * multiplier
            seekBy(-skipDuration)
        } else {
            val skipDuration = seekForward * multiplier
            seekBy(skipDuration)
        }
    }

    private fun seekBy(duration: Duration) {
        val durationMs = duration.inWholeMilliseconds
        if (dpadSeekMode == DpadSeekMode.SEEKBAR_TRICKPLAY) {
            onDpadSeek.invoke(durationMs)
        } else {
            skipInPlayer(durationMs)
        }
    }

    /** Skips, but never past the start or the end, and only counts what was really skipped */
    private fun skipInPlayer(deltaMs: Long) {
        val position = player.currentPosition
        val length = normalizedDurationMs()
        val fits = skipThatFits(positionMs = position, deltaMs = deltaMs, durationMs = length)
        val target = position + fits
        holdReachedEdge = if (deltaMs < 0) target <= 0L else length > 0L && target >= length
        if (fits != 0L) {
            player.seekTo(target)
            updateSkipIndicator(fits)
        }
    }

    private fun setHandledByRepeat(
        isBack: Boolean,
        handled: Boolean,
    ) {
        if (isBack) {
            leftHandledByRepeat = handled
        } else {
            rightHandledByRepeat = handled
        }
    }

    private fun handledByRepeat(isBack: Boolean): Boolean =
        if (isBack) {
            leftHandledByRepeat
        } else {
            rightHandledByRepeat
        }

    private fun normalizedDurationMs(): Long = getDurationMs().coerceAtLeast(0L)
}

private const val DOUBLE_SKIP_BACK_MS = 1_200L
