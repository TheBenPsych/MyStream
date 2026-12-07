package com.github.damontecres.wholphin.services

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl

/**
 * Speed batch 2 (B1, Ben 2026-12-06): videos start after 1 second of picture is ready (the player's own default
 * waits for 2.5 s) and carry on 2 s after a jump or a stall (default 5 s). Tower is on the home network, so a
 * second is plenty almost always.
 *
 * This is the player's own [DefaultLoadControl] with shorter waits, nothing wrapped around it. 1.0.790 wrapped it
 * in a Kotlin `LoadControl by ...` class: Kotlin does NOT pass on Java's default methods that way, so the player's
 * onPrepared/shouldContinueLoading calls hit Media3's "not implemented" stubs and every video stayed on a black
 * loading screen (Ben 2026-12-07). Never wrap a Media3 interface with `by` (LoadControlTest + Media3DelegationRuleTest).
 */
@UnstableApi
object QuickStartLoadControl {
    private const val START_MS = 1_000
    private const val AFTER_JUMP_MS = 2_000

    fun create(): LoadControl =
        DefaultLoadControl
            .Builder()
            .setBufferDurationsMs(
                DefaultLoadControl.DEFAULT_MIN_BUFFER_MS,
                DefaultLoadControl.DEFAULT_MAX_BUFFER_MS,
                START_MS,
                AFTER_JUMP_MS,
            ).build()
}
