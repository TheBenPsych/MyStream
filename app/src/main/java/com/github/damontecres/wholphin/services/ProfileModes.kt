package com.github.damontecres.wholphin.services

import android.content.Context
import timber.log.Timber
import java.util.UUID

/**
 * Keeps Kids on disk, so when Android closes the app (or "Sign in automatically" brings back the borrowed grown-up
 * sign-in) a child doesn't come back on the full grown-up profile.
 *
 * Calm D3 + E2 (Ben 2026-12-02): Big kids and Guest are gone. A device that was left on Big kids comes back as Kids;
 * a device left on Guest goes to Who's watching ([leftOnGuest]) instead of opening the owner's own profile.
 */
object ProfileModes {
    private const val PREFS = "benflix_profile_mode"
    private const val KEY_USER = "user"
    private const val KEY_KIDS = "kids"
    private const val KEY_GUEST = "guest"

    /** Turn Kids on or off in memory only (saved with [save] once the switch worked) */
    fun set(kids: Boolean) {
        KidsMode.set(kids)
        GuestMode.set(false)
        RequestFor.clear()
    }

    /** Save the current Kids state for this sign-in */
    fun save(
        context: Context,
        userId: UUID,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_USER, userId.toString())
            .putBoolean(KEY_KIDS, KidsMode.isActive)
            .remove(KEY_GUEST)
            .apply()
    }

    /**
     * Whether this device saved Kids for [userId]. The game player runs in its own process, so it reads this itself
     * instead of only trusting what it was told when it started.
     */
    fun savedKids(
        context: Context,
        userId: String?,
    ): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // The game player gets the id without dashes (Jellyfin's style), but it's saved with them: compare both bare
        val savedUser = prefs.getString(KEY_USER, null)?.replace("-", "")
        val sameUser = userId.isNullOrBlank() || savedUser.equals(userId.replace("-", ""), ignoreCase = true)
        return sameUser && prefs.getBoolean(KEY_KIDS, false)
    }

    /** When Benflix opens: bring back Kids if it was saved, before anything is drawn (checked again by [restore]) */
    fun restoreEarly(context: Context) {
        if (KidsMode.isActive) return
        if (savedKids(context, null)) set(true)
    }

    /**
     * Calm E2: this device was left on Guest for [userId] before Guest was removed. Forgets it, and says so once, so
     * the device goes to Who's watching instead of opening the owner's profile.
     */
    fun leftOnGuest(
        context: Context,
        userId: UUID,
    ): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_GUEST, false)) return false
        val sameUser = prefs.getString(KEY_USER, null) == userId.toString()
        prefs.edit().remove(KEY_GUEST).apply()
        return sameUser
    }

    /** Bring back the saved Kids state if it was saved for this sign-in, otherwise turn it off */
    fun restore(
        context: Context,
        userId: UUID,
    ) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val kids = prefs.getString(KEY_USER, null) == userId.toString() && prefs.getBoolean(KEY_KIDS, false)
        if (KidsMode.isActive != kids) KidsMode.set(kids)
        GuestMode.set(false)
        RequestFor.clear()
        Timber.i("Restored profile mode: kids=%s", kids)
    }
}
