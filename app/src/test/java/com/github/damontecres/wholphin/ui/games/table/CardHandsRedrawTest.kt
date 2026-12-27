package com.github.damontecres.wholphin.ui.games.table

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Test
import kotlin.random.Random

/** The screen skips a list it already drew, so a hand with a new card has to be a new list */
class CardHandsRedrawTest {
    @Test
    fun aCardTakenAtBlackjackIsANewList() {
        // The first deal where the first player can take a card and stay under 21
        val g =
            generateSequence(1) { it + 1 }
                .map { seed -> Blackjack(listOf("Ana", "Theo"), Random(seed)) }
                .first {
                    it.press(0, "bet10", emptyList())
                    it.press(1, "bet10", emptyList())
                    it.current == 0 && Blackjack.total(it.handsOf(0)[0]).first <= 10
                }
        val before = g.handsOf(0)[0]
        g.press(0, "hit", emptyList())
        val after = g.handsOf(0)[0]
        assertNotSame(before, after)
        assertEquals(2, before.size)
        assertEquals(3, after.size)
    }

    @Test
    fun aCardDrawnAtCrazyEightsIsANewList() {
        val g = CrazyEights(listOf("Ana", "Theo"), Random(1))
        assertNotSame(g.hand(0), g.hand(0))
    }
}
