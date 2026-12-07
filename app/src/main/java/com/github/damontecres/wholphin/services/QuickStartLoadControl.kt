package com.github.damontecres.wholphin.services

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl

/**
 * Speed batch 2 (B1, Ben 2026-12-06): videos start after 1 second of picture is ready (the player's own default
 * waits for 2.5 s) and carry on 2 s after a jump or a stall (default 5 s). Tower is on the home network, so a
 * second is plenty almost always. If a video stalls more than once anyway, that video goes back to the player's
 * own careful waits, so a slow connection doesn't stutter again and again.
 */
@UnstableApi
class QuickStartLoadControl private constructor(
    private val quick: DefaultLoadControl,
) : LoadControl by quick {
    private var stalls = 0
    private var inStall = false

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean {
        if (!parameters.rebuffering) {
            inStall = false
            return quick.shouldStartPlayback(parameters)
        }
        // Asked again and again while it waits: count each stall once
        if (!inStall) {
            inStall = true
            stalls++
        }
        val start =
            if (stalls < CAREFUL_AFTER_STALLS) {
                quick.shouldStartPlayback(parameters)
            } else {
                // Stalled a few times already: wait for the player's usual amount after a stall
                val bufferedMs = parameters.bufferedDurationUs / 1000 / parameters.playbackSpeed.coerceAtLeast(0.1f)
                bufferedMs >= DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS
            }
        if (start) inStall = false
        return start
    }

    companion object {
        private const val START_MS = 1_000
        private const val AFTER_JUMP_MS = 2_000
        private const val CAREFUL_AFTER_STALLS = 3

        fun create(): QuickStartLoadControl =
            QuickStartLoadControl(
                DefaultLoadControl
                    .Builder()
                    .setBufferDurationsMs(
                        DefaultLoadControl.DEFAULT_MIN_BUFFER_MS,
                        DefaultLoadControl.DEFAULT_MAX_BUFFER_MS,
                        START_MS,
                        AFTER_JUMP_MS,
                    ).build(),
            )
    }
}
