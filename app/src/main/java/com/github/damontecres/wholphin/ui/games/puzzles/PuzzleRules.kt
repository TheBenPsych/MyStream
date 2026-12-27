package com.github.damontecres.wholphin.ui.games.puzzles

/*
 * The easier puzzle rules (Ben 2026-12-26: "Yes they should be easier but more than anything fun"): a miss
 * costs a life instead of ending the run, and the first ones are far apart so everyone gets going.
 */

/** Misses a run can take: the third one ends it */
internal const val PUZZLE_LIVES = 3

/** Right answers before the gap stops getting smaller */
private const val EASING_ROUNDS = 10

/** How far down the shuffled deck to look, so titles people know still come first */
private const val LOOK_AHEAD = 40

/** How far apart the next two should be after [done] right answers: from [start] down to [end] */
internal fun easing(
    start: Int,
    end: Int,
    done: Int,
): Int = start - (start - end) * done.coerceIn(0, EASING_ROUNDS) / EASING_ROUNDS

/** The first place in [deck] whose [gap] is at least [want], or the widest one there is */
internal fun <T> pickFar(
    deck: List<T>,
    want: Int,
    gap: (T) -> Int,
): Int {
    val gaps = deck.take(LOOK_AHEAD).map(gap)
    val far = gaps.indexOfFirst { it >= want }
    return if (far >= 0) far else gaps.indices.maxByOrNull { gaps[it] } ?: 0
}

/** Points for a right answer: a third one in a row (and every one after it) counts double */
internal fun rowPoints(
    points: Int,
    rowBefore: Int,
): Int = if (rowBefore >= 2) points * 2 else points

/** Two wrong names to take away, so the right one and one other are left */
internal fun twoToTake(
    choices: List<String>,
    answer: String,
): Set<String> =
    choices
        .filter { it != answer }
        .shuffled()
        .take(2)
        .toSet()
