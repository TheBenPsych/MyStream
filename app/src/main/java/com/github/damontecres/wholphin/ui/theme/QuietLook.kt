package com.github.damontecres.wholphin.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.github.damontecres.wholphin.ui.touch.isTvKnown

/**
 * The pages before Home (Ben 2026-12-27): finding the server, Who's watching, signing in and the PIN. Each page is one
 * flat color with one big thin sentence and its answer right under it. They look the same in every theme and on Kids.
 */
object QuietLook {
    /** The pages about the server */
    val Night = Color(0xFF0F1B33)

    /** Signing in, and "Someone new" on Who's watching */
    val Plum = Color(0xFF3B2440)

    val Words = Color.White
    val Soft = Color.White.copy(alpha = .8f)
    val Quiet = Color.White.copy(alpha = .72f)

    /** A button, a key or a box the remote is not on, and one that is switched on */
    val Raised = Color.White.copy(alpha = .12f)
    val Picked = Color.White.copy(alpha = .24f)
    val Rule = Color.White.copy(alpha = .25f)

    /** Words on something lit */
    val Ink = Color(0xFF11131A)

    /** The typed word, and a long one's */
    val typed: TextUnit get() = if (isTvKnown) 46.sp else 30.sp
    val typedLong: TextUnit get() = 30.sp

    /** The names under the faces, and the words on buttons */
    val name: TextUnit get() = if (isTvKnown) 19.sp else 18.sp
    val button: TextUnit get() = 17.sp
    val line: TextUnit get() = if (isTvKnown) 18.sp else 17.sp

    /** The page of someone's picture: its [backdrop], calm and dark enough for white words on any of them */
    fun page(backdrop: Color): Color = hueOf(backdrop)?.let { Color.hsl(it, PAGE_COLOR, PAGE_LIGHT) } ?: Color.hsl(0f, 0f, PAGE_LIGHT)

    /** The first and the last of the five lines on that page, bright. The logo's own colors without a picture. */
    fun lines(backdrop: Color?): Pair<Color, Color> {
        if (backdrop == null) return TitleColors.Glowfin.lines.let { it.first() to it.last() }
        val hue = hueOf(backdrop) ?: return TitleColors.Silver.lines.let { it.first() to it.last() }
        return Color.hsl(hue, .8f, .72f) to Color.hsl((hue + NEXT_HUE) % 360f, .75f, .62f)
    }

    /** Where a color is on the color wheel, null for a gray */
    private fun hueOf(color: Color): Float? {
        val top = maxOf(color.red, color.green, color.blue)
        val gap = top - minOf(color.red, color.green, color.blue)
        if (gap < LEAST_COLOR) return null
        val sixth =
            when (top) {
                color.red -> ((color.green - color.blue) / gap + 6f) % 6f
                color.green -> (color.blue - color.red) / gap + 2f
                else -> (color.red - color.green) / gap + 4f
            }
        return (sixth * 60f).coerceIn(0f, 360f)
    }

    private const val LEAST_COLOR = .04f
    private const val PAGE_COLOR = .4f
    private const val PAGE_LIGHT = .22f
    private const val NEXT_HUE = 38f
}
