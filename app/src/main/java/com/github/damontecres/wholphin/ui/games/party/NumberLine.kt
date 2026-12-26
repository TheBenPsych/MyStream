package com.github.damontecres.wholphin.ui.games.party

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * Closest wins: where everyone's number goes on the line. Places are 0 (left end) to 1 (right end).
 * One wild guess (99,999 minutes) must not push everyone else into one spot, so the line only reaches as far as the
 * nearer half of the guesses needs and a guess beyond that stands at its end.
 */
internal class NumberLine(
    guesses: List<Double>,
    val truth: Double,
) {
    val from: Double
    val to: Double

    /** Round numbers to write under the line */
    val marks: List<Double>

    init {
        val off = guesses.map { abs(it - truth) }.sorted()
        val near = off.getOrNull((off.size - 1) / 2) ?: 0.0
        val far = off.lastOrNull() ?: 0.0
        val least = if (truth < 10) 1.0 else 5.0
        val reach = minOf(far, maxOf(near * 4, least * 3)).coerceAtLeast(least) * 1.15
        val low = guesses.minOrNull()?.takeIf { it < truth }?.let { maxOf(truth - reach, it - reach * .1) } ?: (truth - reach * .25)
        val high = guesses.maxOrNull()?.takeIf { it > truth }?.let { minOf(truth + reach, it + reach * .1) } ?: (truth + reach * .25)
        from = if (truth >= 0) low.coerceAtLeast(0.0) else low
        to = high
        val step = niceStep((to - from) / 4)
        marks = generateSequence(ceil(from / step) * step) { it + step }.takeWhile { it <= to + step / 1000 }.toList()
    }

    fun place(value: Double): Float = ((value - from) / (to - from)).coerceIn(0.0, 1.0).toFloat()

    companion object {
        /** 1, 2 or 5 and noughts, at least as big as [rough] */
        fun niceStep(rough: Double): Double {
            val ten = 10.0.pow(floor(log10(rough)))
            return listOf(1.0, 2.0, 5.0, 10.0).first { it * ten >= rough * .999 } * ten
        }

        /** Moves places that are too near each other apart, keeping their order, inside 0 to [width] */
        fun spread(
            wanted: List<Float>,
            gap: Float,
            width: Float,
        ): List<Float> {
            val order = wanted.indices.sortedBy { wanted[it] }
            val at = FloatArray(wanted.size)
            var last = -gap
            order.forEach { i ->
                last = maxOf(wanted[i], last + gap)
                at[i] = last
            }
            var next = width + gap
            order.asReversed().forEach { i ->
                next = minOf(at[i], next - gap)
                at[i] = next
            }
            return at.toList()
        }

        /** 1994, 7.4 */
        fun words(value: Double): String = if (value % 1.0 == 0.0) "%.0f".format(value) else "%.1f".format(value)
    }
}
