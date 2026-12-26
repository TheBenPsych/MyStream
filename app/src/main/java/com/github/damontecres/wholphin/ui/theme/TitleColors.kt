package com.github.damontecres.wholphin.ui.theme

import androidx.compose.animation.Animatable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Every title brings its colours (Ben 2026-12-24): what Home takes from the picture of the title you're on. The page
 * gets its main colour, so dark that words read as well as on black; the logo's five lines run from its main colour to
 * its second one. The browser works them out the same way (B.titleColors in server/web/js/light.js).
 */
class TitleColors(
    val ground: Color?,
    val lines: List<Color>,
) {
    companion object {
        /** The logo's own colours, until the first picture is there and when a title has none */
        val Glowfin =
            TitleColors(
                ground = null,
                lines = listOf(Color(0xFF4FE3E0), Color(0xFF3FC0EA), Color(0xFF4A96EE), Color(0xFF6F78EC), Color(0xFF9D5EE6)),
            )

        /** A picture that is as good as black and white: plain silver lines on the usual ground */
        val Silver =
            TitleColors(
                ground = null,
                lines = List(5) { lerp(Color(0xFFD5D8DF), Color(0xFF6E7480), it / 4f) },
            )

        /** The colours of a picture from some of its pixels */
        fun of(pixels: IntArray): TitleColors {
            val weight = FloatArray(HUES)
            val across = FloatArray(HUES)
            val up = FloatArray(HUES)
            val strong = FloatArray(HUES)
            pixels.forEach { px ->
                val r = (px shr 16 and 0xFF) / 255f
                val g = (px shr 8 and 0xFF) / 255f
                val b = (px and 0xFF) / 255f
                val top = max(r, max(g, b))
                val low = min(r, min(g, b))
                val light = (top + low) / 2f
                val gap = top - low
                if (gap <= 0f || light < DARKEST || light > LIGHTEST) return@forEach
                val s = gap / (1f - abs(2f * light - 1f))
                if (s < DULLEST) return@forEach
                val sixth =
                    when (top) {
                        r -> ((g - b) / gap + 6f) % 6f
                        g -> (b - r) / gap + 2f
                        else -> (r - g) / gap + 4f
                    }
                val at = (sixth * HUES / 6f).toInt() % HUES
                val turn = sixth * Math.PI.toFloat() / 3f
                weight[at] += gap
                across[at] += cos(turn) * gap
                up[at] += sin(turn) * gap
                strong[at] += s * gap
            }
            if (pixels.isEmpty() || weight.sum() / pixels.size < LEAST_COLOR) return Silver

            fun hue(at: Int) = (Math.toDegrees(atan2(up[at], across[at]).toDouble()).toFloat() + 360f) % 360f
            val main = weight.indices.maxBy { weight[it] }
            val h = hue(main)
            val s = strong[main] / weight[main]
            // The second colour: there is enough of it, and the further from the main one the better
            val other =
                weight.indices
                    .filter { weight[it] >= weight[main] * SECOND_SHARE && apart(hue(it), h) >= SECOND_APART }
                    .maxByOrNull { weight[it] * apart(hue(it), h) }
            val h2 = other?.let { hue(it) } ?: ((h + NEAR_HUE) % 360f)
            val s2 = other?.let { strong[it] / weight[it] } ?: s
            val first = Color.hsl(h, s.coerceIn(.3f, .85f), .74f)
            val last = Color.hsl(h2, s2.coerceIn(.3f, .75f), .58f)
            return TitleColors(
                ground = Color.hsl(h, .14f + .2f * s.coerceAtMost(1f), .075f),
                lines = List(LINES) { lerp(first, last, it / (LINES - 1f)) },
            )
        }

        private fun apart(
            a: Float,
            b: Float,
        ): Float = abs(a - b).let { min(it, 360f - it) }

        private const val LINES = 5
        private const val HUES = 12
        private const val DARKEST = .1f
        private const val LIGHTEST = .94f
        private const val DULLEST = .16f

        /** How colourful a picture is on average before its colours are used */
        private const val LEAST_COLOR = .03f

        /** A second colour has to be this much of the main one, and this far from it on the colour wheel */
        private const val SECOND_SHARE = .15f
        private const val SECOND_APART = 40f
        private const val NEAR_HUE = 30f
    }
}

/** The colour behind a page with a title's picture right now. The page, the side menu and the dimmed rows draw this one. */
object HomeLight {
    /** The colour of the title on screen, null for the usual ground */
    var ground by mutableStateOf<Color?>(null)
        private set

    private class Page(
        val who: Any,
        var color: Color? = null,
    )

    /**
     * The pages with a colour of their own, the one on top last. For a moment two are there: the new one and the one
     * fading away. A game's page also lies over the Games page, which gets its colour back when that one closes.
     */
    private val pages = mutableListOf<Page>()

    /** A page with a title's picture arrives. The colour stays as it is until the page knows its own. */
    fun arrive(who: Any) {
        pages += Page(who)
    }

    fun set(
        who: Any,
        color: Color?,
    ) {
        val page = pages.lastOrNull { it.who === who } ?: return
        page.color = color
        if (page === pages.last()) ground = color
    }

    fun leave(who: Any) {
        val top = pages.lastOrNull()?.who === who
        pages.removeAll { it.who === who }
        if (top) ground = pages.lastOrNull()?.color
    }

    /** On its way to [ground]; only read while drawing */
    val shown = Animatable(Color.Transparent)

    fun over(ink: Color): Color = shown.value.let { if (it.alpha == 0f) ink else it.compositeOver(ink) }
}
