package com.github.damontecres.wholphin.ui.games.table

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Glowfin plays every seat of every card game to the end: a move it makes is always allowed, and every game finishes */
class CardGamesFinishTest {
    private fun finishes(
        seats: IntRange,
        runs: Int,
        make: (List<String>, Random) -> CardGame,
        check: (CardGame) -> Unit = {},
    ) {
        for (n in seats) {
            repeat(runs) { run ->
                val g = make((1..n).map { "P$it" }, Random(run * 31 + n))
                var steps = 0
                while (!g.over) {
                    assertTrue("still going after ${++steps} moves", steps < 20_000)
                    if (g.waiting) {
                        g.advance()
                        continue
                    }
                    val seat = (0 until n).first { g.turn(it) != null }
                    val (button, cards) = g.glowfin(seat)!!
                    assertTrue("$button was refused", g.press(seat, button, cards))
                    check(g)
                }
                assertTrue(g.winners().isNotEmpty())
            }
        }
    }

    @Test
    fun crazyEights() = finishes(2..6, 20, { n, r -> CrazyEights(n, r) })

    @Test
    fun goFish() = finishes(2..5, 20, { n, r -> GoFish(n, r) }) { assertTrue(it.message, "sixe " !in it.message + " ") }

    @Test
    fun blackjack() = finishes(1..6, 10, { n, r -> Blackjack(n, r) })
}
