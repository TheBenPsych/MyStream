package com.github.damontecres.wholphin.ui.playback

import androidx.compose.ui.input.key.KeyEvent
import androidx.media3.common.Player
import com.github.damontecres.wholphin.preferences.DpadSeekMode
import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.seconds
import android.view.KeyEvent as AndroidKeyEvent

/** Ben 2026-12-27: Up while watching brings the controls up with the remote on the seek bar; other buttons start on Play */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class TestUpGoesToSeekBar {
    private val controls = ControllerViewState(1_000L, true)
    private val handler =
        PlaybackKeyHandler(
            player = mockk<Player>(relaxed = true),
            controlsEnabled = true,
            skipWithLeftRight = true,
            seekBack = 10.seconds,
            seekForward = 30.seconds,
            getDurationMs = { 60_000L },
            controllerViewState = controls,
            updateSkipIndicator = {},
            clearSkipIndicator = {},
            skipBackOnResume = null,
            oneClickPause = false,
            onInteraction = {},
            onStop = {},
            onPlaybackDialogTypeClick = {},
            dpadSeekMode = DpadSeekMode.SEEKBAR_TRICKPLAY,
            onSeekToNext = {},
            onPSeekToPrevious = {},
        )

    private fun press(keyCode: Int) {
        handler.onKeyEvent(KeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_DOWN, keyCode)))
        handler.onKeyEvent(KeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_UP, keyCode)))
    }

    @Test
    fun upStartsOnTheSeekBar() {
        press(AndroidKeyEvent.KEYCODE_DPAD_UP)
        assertTrue(controls.controlsVisible)
        assertTrue(controls.startOnSeekBar)
    }

    @Test
    fun theVideoKeepsThePressItself() {
        val down = KeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_DPAD_UP))
        assertTrue(handler.onKeyEvent(down))
        assertFalse(controls.controlsVisible)
    }

    @Test
    fun downStartsOnPlayEvenAfterUp() {
        press(AndroidKeyEvent.KEYCODE_DPAD_UP)
        controls.hideControls()
        press(AndroidKeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue(controls.controlsVisible)
        assertFalse(controls.startOnSeekBar)
    }
}
