package com.github.damontecres.wholphin.ui.playback

import android.content.Context
import androidx.core.content.edit

/**
 * Glowfin: whether Dolby/DTS sound (AC3, EAC3, DTS) is sent to the TV or soundbar as it is ("passthrough",
 * real 5.1) whenever they say they can take it, or always turned into plain sound by Glowfin first.
 *
 * On by default on every device (Ben, 2026-12-15: "make it work consistently like Jellyfin does"). This is
 * exactly how Jellyfin's own app sets up its sound: the player asks the TV what it can play directly, hands
 * Dolby over untouched when it can, and decodes it only when it can't. On his Living Room TV the other way
 * (always decode first) went through the TV's own Dolby decoder, which played slow, deep and robotic.
 *
 * It was off by default from 2026-11-18 to 2026-12-15, because the sound had gone silent after a pause on
 * that TV's soundbar. Glowfin then still poked the sound output by itself after pauses and jumps and had a
 * Night mode; both are gone, and the player now re-picks the sound when the TV's abilities change, as
 * Jellyfin's does. Anyone who still loses sound can turn this off in the player's Settings ("Surround to
 * soundbar"). Remembered on this device.
 */
object SurroundPassthrough {
    private const val PREFS = "benflix_audio"

    /**
     * A new name each time the default changes, so every device starts from the new default whatever was
     * saved before ("surround_passthrough": automatic on TCL, "surround_passthrough_v2": off)
     */
    private const val KEY = "surround_passthrough_v3"

    fun isOn(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true)

    fun toggle(context: Context) {
        val on = !isOn(context)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY, on) }
    }
}
