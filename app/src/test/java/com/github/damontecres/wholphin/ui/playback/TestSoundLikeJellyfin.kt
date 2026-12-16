package com.github.damontecres.wholphin.ui.playback

import android.content.Context
import androidx.core.content.edit
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import com.github.damontecres.wholphin.services.glowfinTrackSelector
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Ben 2026-12-15: "make it work consistently like Jellyfin does". Jellyfin's app hands Dolby to the TV or
 * soundbar untouched whenever they can take it, and picks the sound again when what they can take changes.
 * Glowfin's sound must stay set up the same way.
 */
@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class TestSoundLikeJellyfin {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `Dolby goes to the TV or soundbar as it is unless someone turns that off`() {
        assertTrue(SurroundPassthrough.isOn(context))
        SurroundPassthrough.toggle(context)
        assertFalse(SurroundPassthrough.isOn(context))
        SurroundPassthrough.toggle(context)
        assertTrue(SurroundPassthrough.isOn(context))
    }

    @Test
    fun `an old saved Off from before the change does not carry over`() {
        context.getSharedPreferences("benflix_audio", Context.MODE_PRIVATE).edit {
            putBoolean("surround_passthrough", false)
            putBoolean("surround_passthrough_v2", false)
        }
        assertTrue(SurroundPassthrough.isOn(context))
    }

    @Test
    fun `the player picks the sound again when what the TV can play changes`() {
        assertTrue(glowfinTrackSelector(context).parameters.allowInvalidateSelectionsOnRendererCapabilitiesChange)
        assertTrue(
            glowfinTrackSelector(context, tunneling = false, disableAudioOffload = true)
                .parameters.allowInvalidateSelectionsOnRendererCapabilitiesChange,
        )
    }
}
