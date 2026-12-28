package com.github.damontecres.wholphin.ui.playback

import androidx.compose.ui.input.key.KeyEvent
import androidx.media3.common.Player
import com.github.damontecres.wholphin.preferences.DpadSeekMode
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.seconds
import android.view.KeyEvent as AndroidKeyEvent

/**
 * Ben 2026-12-27: holding fast forward or rewind kept counting until the button was let go, however short the
 * video was. A held skip now stops at the start and the end.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class TestHoldToSkip {
    private var position = 0L
    private var counted = 0L
    private var seeks = 0

    private val player =
        mockk<Player>(relaxed = true) {
            every { currentPosition } answers { position }
            every { seekTo(any<Long>()) } answers {
                position = firstArg()
                seeks++
            }
        }

    private val handler =
        PlaybackKeyHandler(
            player = player,
            controlsEnabled = true,
            skipWithLeftRight = true,
            seekBack = 10.seconds,
            seekForward = 30.seconds,
            getDurationMs = { LENGTH },
            controllerViewState = mockk(relaxed = true) { every { controlsVisible } returns false },
            updateSkipIndicator = { counted += it },
            clearSkipIndicator = {},
            skipBackOnResume = null,
            oneClickPause = false,
            onInteraction = {},
            onStop = {},
            onPlaybackDialogTypeClick = {},
            dpadSeekMode = DpadSeekMode.SEEKBAR_MINIMAL,
            onSeekToNext = {},
            onPSeekToPrevious = {},
        )

    private fun press(
        code: Int,
        repeat: Int,
    ) = handler.onKeyEvent(KeyEvent(AndroidKeyEvent(0L, 0L, AndroidKeyEvent.ACTION_DOWN, code, repeat)))

    private fun letGo(code: Int) = handler.onKeyEvent(KeyEvent(AndroidKeyEvent(0L, 0L, AndroidKeyEvent.ACTION_UP, code, 0)))

    @Test
    fun heldForwardStopsAtTheEnd() {
        position = LENGTH - 100_000L
        for (i in 0..200) press(AndroidKeyEvent.KEYCODE_DPAD_RIGHT, i)
        assertEquals(LENGTH, position)
        assertEquals(100_000L, counted)
        assertEquals(4, seeks)
    }

    @Test
    fun heldForwardDoesNotRunOnIntoTheNextEpisode() {
        position = LENGTH - 40_000L
        for (i in 0..50) press(AndroidKeyEvent.KEYCODE_DPAD_RIGHT, i)
        position = 0L
        for (i in 51..100) press(AndroidKeyEvent.KEYCODE_DPAD_RIGHT, i)
        letGo(AndroidKeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(0L, position)
        // A new press works again
        press(AndroidKeyEvent.KEYCODE_DPAD_RIGHT, 0)
        letGo(AndroidKeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(30_000L, position)
    }

    @Test
    fun heldRewindStopsAtTheStart() {
        position = 35_000L
        for (i in 0..200) {
            press(AndroidKeyEvent.KEYCODE_DPAD_LEFT, i)
            // The video keeps playing while the button is held
            if (position < 5_000L) position += 50L
        }
        assertEquals(-35_000L, counted)
        assertEquals(4, seeks)
    }

    @Test
    fun unknownLengthOnlyStopsAtTheStart() {
        assertEquals(30_000L, skipThatFits(positionMs = 5_000L, deltaMs = 30_000L, durationMs = 0L))
        assertEquals(-5_000L, skipThatFits(positionMs = 5_000L, deltaMs = -10_000L, durationMs = 0L))
        assertEquals(0L, skipThatFits(positionMs = LENGTH + 500L, deltaMs = 30_000L, durationMs = LENGTH))
    }

    private companion object {
        const val LENGTH = 20 * 60_000L
    }
}
