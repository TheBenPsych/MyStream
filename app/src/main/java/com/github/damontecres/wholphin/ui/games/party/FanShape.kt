package com.github.damontecres.wholphin.ui.games.party

import androidx.compose.ui.geometry.Offset
import kotlin.math.hypot

/** Where one player's line of light ends on the winner screen */
internal data class FanSpot(
    val at: Offset,
    /** How big their picture is */
    val size: Float,
    /** How wide their line is where it ends */
    val width: Float,
    val won: Boolean,
)

/** The shape of the lines that leave one point and end at each player, on the 960 x 540 page */
internal object FanShape {
    /** Where the lines start on the winner screen: the bottom left corner */
    val start = Offset(-10f, 528f)

    private const val TOP = 70f
    private const val TALL = 414f

    /** Nobody ends further left than this, so no line runs under the buttons */
    private const val NEAREST = 430f
    private const val FURTHEST = 692f
    private const val CLEAR = 5f
    private const val STEPS = 60

    /** The two points that bend line [i] from [from] to [to] */
    fun bends(
        from: Offset,
        to: Offset,
        i: Int,
    ): Pair<Offset, Offset> =
        Offset(from.x + 90 + i * 6, from.y - 6 - i * 2) to
            Offset(to.x - 150, to.y + (from.y - to.y) * .1f)

    /** Points along line [i] */
    fun along(
        from: Offset,
        to: Offset,
        i: Int,
    ): List<Offset> {
        val (a, b) = bends(from, to, i)
        return (0..STEPS).map {
            val t = it / STEPS.toFloat()
            val u = 1 - t
            from * (u * u * u) + a * (3 * u * u * t) + b * (3 * u * t * t) + to * (t * t * t)
        }
    }

    /**
     * The winner screen. [scores] go from most to fewest. More points reach further right, everyone who won is big, and a
     * player whose picture would stand on a better player's line moves right until it doesn't.
     */
    fun finish(scores: List<Int>): List<FanSpot> {
        if (scores.isEmpty()) return emptyList()
        val top = scores.first()
        val many = scores.size > 6
        val wanted =
            scores.map {
                when {
                    top > 0 && it == top -> if (many) 70f else 84f
                    many -> 42f
                    else -> 54f
                }
            }
        val gaps = scores.size - 1
        val fit = ((TALL - CLEAR * gaps) / wanted.sum()).coerceAtMost(1f)
        val sizes = wanted.map { it * fit }
        val gap = if (gaps == 0) 0f else (TALL - sizes.sum()) / gaps
        val spots = mutableListOf<FanSpot>()
        var y = TOP
        scores.forEachIndexed { i, score ->
            val size = sizes[i]
            val won = top > 0 && score == top
            val middle = y + size / 2
            y += size + gap
            val most = spots.lastOrNull()?.at?.x ?: FURTHEST
            var x = NEAREST + (FURTHEST - NEAREST) * (if (top > 0) score.coerceAtLeast(0) / top.toFloat() else 1f)
            while (x < most && spots.indices.any { !clear(spots[it], it, Offset(x, middle), size) }) x += 4f
            spots += FanSpot(Offset(minOf(x, most), middle), size, if (won) 30f * fit else 21f - i * 1.4f, won)
        }
        return spots
    }

    /** Line [i], which ends at [line], passes above a picture of [size] at [face] without touching it */
    private fun clear(
        line: FanSpot,
        i: Int,
        face: Offset,
        size: Float,
    ): Boolean {
        val points = along(start, line.at, i)
        val over = points.firstOrNull { it.x >= face.x } ?: points.last()
        return over.y < face.y && points.all { hypot(it.x - face.x, it.y - face.y) >= (size + line.width) / 2 + CLEAR }
    }
}
