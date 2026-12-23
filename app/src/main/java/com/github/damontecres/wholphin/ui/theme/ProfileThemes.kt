package com.github.damontecres.wholphin.ui.theme

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import com.github.damontecres.wholphin.preferences.BenflixAccent
import java.util.UUID

/**
 * Benflix profile themes (Look Book pick C1 = full theme). Each person's colour is used for
 * buttons, progress bars and highlights, and also softly tints the page background and panels.
 * Benflix red keeps the classic red and black look, Mono is all greys.
 *
 * The order here is the order shown in Settings and in the welcome setup.
 */
val ProfileThemeChoices =
    listOf(
        BenflixAccent.ACCENT_RED,
        BenflixAccent.ACCENT_BLUE,
        BenflixAccent.ACCENT_GREEN,
        BenflixAccent.ACCENT_ORANGE,
        BenflixAccent.ACCENT_PURPLE,
        BenflixAccent.ACCENT_PINK,
        BenflixAccent.ACCENT_GOLD,
        BenflixAccent.ACCENT_MONO,
    )

/** Where a colour sits in [ProfileThemeChoices] (Teal from older versions shows as Ocean) */
fun BenflixAccent.themeIndex(): Int =
    ProfileThemeChoices.indexOf(this).takeIf { it >= 0 }
        ?: if (this == BenflixAccent.ACCENT_TEAL) 1 else 0

/**
 * Remembers each person's colour on this device, so the Who's watching tiles can glow in
 * everyone's own colour (not just the person who is signed in right now).
 */
object ProfileColours {
    private val colours = mutableStateMapOf<UUID, BenflixAccent>()
    private var prefs: android.content.SharedPreferences? = null

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("benflix_profile_colours", Context.MODE_PRIVATE)
        prefs = p
        p.all.forEach { (key, value) ->
            val id = runCatching { UUID.fromString(key) }.getOrNull()
            val accent = (value as? Int)?.let { BenflixAccent.forNumber(it) }
            if (id != null && accent != null) colours[id] = accent
        }
    }

    fun get(id: UUID): BenflixAccent? = colours[id]

    fun set(
        context: Context,
        id: UUID,
        accent: BenflixAccent,
    ) {
        if (accent == BenflixAccent.UNRECOGNIZED) return
        init(context)
        if (colours[id] == accent) return
        colours[id] = accent
        prefs?.edit()?.putInt(id.toString(), accent.number)?.apply()
    }
}
