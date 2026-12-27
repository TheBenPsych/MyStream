package com.github.damontecres.wholphin.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.damontecres.wholphin.ui.touch.isTvKnown

/**
 * The Glowfin rulebook. Every screen picks from these so the app looks like one thing: the text
 * sizes, 3 corner sizes plus pills, the speeds for movement, and the same page edges. Nothing on a
 * TV is smaller than 14.
 *
 * Glowfin Finish (Ben 2026-12-15): on TVs the sizes are further apart so one thing leads on each
 * page: 40 big moments, 34 the lit title's name (DoorTop), 30 page names, 20 row names, 16 reading
 * and buttons, 14 facts and labels. Phones keep their sizes until their own pass. A pull request
 * that types its own size, corner, colour or speed is stopped by tools/finish/check.py.
 */
object BenflixType {
    /** Big name on a hero page (TV 40, phone 30) */
    val hero: TextUnit get() = if (isTvKnown) 40.sp else 30.sp

    /** Page titles like "Movies" (TV 30, phone 24) */
    val pageTitle: TextUnit get() = if (isTvKnown) 30.sp else 24.sp

    /** Row names and section names like "Keep watching" (TV 20, phone 18) */
    val rowName: TextUnit get() = if (isTvKnown) 20.sp else 18.sp

    /** Lead lines (TV 16, the same as reading text since the Finish pass; phone 16) */
    val lead: TextUnit get() = 16.sp

    /** Normal reading text and buttons (TV 16, phone 15) */
    val body: TextUnit get() = if (isTvKnown) 16.sp else 15.sp

    /** Facts and small helper text (TV 14, phone 13) */
    val small: TextUnit get() = if (isTvKnown) 14.sp else 13.sp

    /** Tags and tiny labels like "NEW" (TV 14, phone 12) */
    val tag: TextUnit get() = if (isTvKnown) 14.sp else 12.sp

    /** Light Trails: a title's name at the top of Home, and a long one's */
    val title: TextUnit get() = 34.sp
    val titleLong: TextUnit get() = 26.sp

    /** Light Trails: the names in the side menu, which always show */
    val menu: TextUnit get() = 15.sp

    /** The small number on Requests' icon in the menu */
    val badge: TextUnit get() = 11.sp

    /**
     * The sizes from before the Finish pass. Only the video player uses these: Ben asked for the
     * player to stay exactly as it is.
     */
    object Before {
        val rowName: TextUnit get() = if (isTvKnown) 22.sp else 18.sp
        val lead: TextUnit get() = if (isTvKnown) 18.sp else 16.sp
        val small: TextUnit get() = if (isTvKnown) 15.sp else 13.sp
    }
}

/**
 * The three weights (Glowfin Finish). One thing on a page is loud, usually a name. Things you
 * press are medium. Things you read are regular.
 */
object BenflixWeight {
    /** Names, page names and row names */
    val Name = FontWeight.SemiBold

    /**
     * Jellyfin feel T3 (Ben 2026-12-16): the one big name on a title page and at the top of Home, Movies and Shows
     * is set light, like Jellyfin's thin large titles. Lexend stays. Kids and the other looks keep the heavy name.
     */
    val BigName: FontWeight get() = if (GlowfinTheme.calm) FontWeight.Normal else FontWeight.SemiBold

    /** Buttons, tabs, labels and anything else you press or glance at */
    val Press = FontWeight.Medium

    /** Descriptions, facts and anything you read */
    val Read = FontWeight.Normal
}

/** The only corner sizes Glowfin uses. Each theme sets its own ([ThemeLook]). */
object BenflixShapes {
    /** Tags, chips, small bars */
    val Small: RoundedCornerShape get() = GlowfinTheme.look.small

    /** Posters, tiles, cards */
    val Card: RoundedCornerShape get() = GlowfinTheme.look.card

    /** Menus, side panels, phone sheets */
    val Panel: RoundedCornerShape get() = GlowfinTheme.look.panel

    /** Buttons, tabs and filter pills (round on Glowfin; a theme may square them) */
    val Pill: RoundedCornerShape get() = GlowfinTheme.look.button

    /** Things that are round in every theme: dots, progress lines, round pictures */
    val Round = RoundedCornerShape(percent = 50)
}

/** One speed for all movement: arrive in 0.18 s, leave in 0.12 s, same smooth ease */
object BenflixMotion {
    /** Finish F7: three speeds for the whole app. Quick (things leaving), normal (things arriving), slow (pictures) */
    const val IN_MS = 180
    const val OUT_MS = 120
    const val SLOW_MS = 240

    /**
     * Jellyfin feel J2 (Ben 2026-12-15): how soft the glide is when a row or page slides to the cover you moved
     * to. Higher is quicker: 500 settled in about a quarter of a second, 3000 was the old snap. Jellyfin feel M4
     * (Ben 2026-12-16): 1300 settles in about 150 thousandths of a second, which is what Jellyfin's own TV app
     * measured at. If the glide ever stutters on the TCL, raise this instead of leaving it choppy.
     */
    const val GLIDE_STIFFNESS = 1300f

    /** Jellyfin feel J3 + K1: how long a highlight takes to fade on or off */
    const val LIGHT_MS = 130

    /** Light Trails, the start-up: the lines being uncovered on Home, and on Who's watching */
    const val LIGHT_UP_MS = 700

    /** The five lines sweeping in once on Who's watching */
    const val SWEEP_MS = 1500
    val Ease = CubicBezierEasing(.2f, 0f, 0f, 1f)

    /** How everything arrives: 0.18 seconds, smooth ease */
    fun <T> enter(): FiniteAnimationSpec<T> = tween(IN_MS, easing = Ease)

    /** How everything leaves: 0.12 seconds, same ease */
    fun <T> exit(): FiniteAnimationSpec<T> = tween(OUT_MS, easing = Ease)

    /** How a picture swaps for the next one: 0.24 seconds, same ease */
    fun <T> slow(): FiniteAnimationSpec<T> = tween(SLOW_MS, easing = Ease)
}

/**
 * The same page edges everywhere. Ben 2026-11-18 + 2026-11-21: on TV every page starts right next to the side
 * menu ([tvEdge], the same 16 as Movies, Shows and title pages), so Live TV, Music, Books and Requests line up
 * with them. Screens with no side menu (sign-in, screensaver) keep [tvOuterEdge] from the screen's real edge,
 * because some older TVs cut edges off.
 */
object BenflixSpace {
    /**
     * Finish F3: the one left line. The tucked side menu is 66 wide, so words, row names and the first cover of
     * every row start 82 from the screen's edge. A highlight around a word may hang left of the line; the word may not.
     */
    val tvEdge = 16.dp

    /** Finish F3: the top of the screen that older TVs may cut off. The logo and the clock start below it. */
    val tvSafeTop = 27.dp
    val tvOuterEdge = 48.dp
    val phoneEdge = 16.dp
    val tvRowGap = 30.dp
    val phoneRowGap = 22.dp
}
