package com.github.damontecres.wholphin.ui.games.table

import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.ui.games.turns.TurnPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Who may see which cards when a card game is played on one screen */
class CardTurnsTest {
    private val names = listOf("Ben", "Maya", "Glowfin")
    private val players = names.mapIndexed { i, n -> TurnPlayer("g:$i", n, 101 + i) }

    private fun table(
        people: Int,
        shown: Int = -1,
        lastLook: Int = -1,
    ) = CardTableUi(TablePhase.PLAYING, players, people, shown, lastLook)

    /** A game where it's a person's turn */
    private fun eights(): CrazyEights = (0..99).asSequence().map { CrazyEights(names, Random(it)) }.first { it.current == 1 }

    @Test
    fun handsStayHiddenUntilTheirPlayerAsks() {
        val g = eights()
        assertTrue(table(2).asksFirst(g))
        assertEquals(-1, table(2).sees(g))
        assertFalse(table(2, shown = 1).asksFirst(g))
        assertEquals(1, table(2, shown = 1).sees(g))
    }

    @Test
    fun anotherPlayersOkShowsNothing() {
        val g = eights()
        assertEquals(-1, table(2, shown = 0).sees(g))
        assertTrue(table(2, shown = 0).asksFirst(g))
    }

    @Test
    fun aTurnThatJustEndedStaysAMoment() {
        val g = eights()
        assertEquals(0, table(2, lastLook = 0).sees(g))
        assertFalse(table(2, lastLook = 0).asksFirst(g))
    }

    @Test
    fun playingAloneNeverAsks() {
        val g = eights()
        assertFalse(table(1).asksFirst(g))
        assertEquals(0, table(1).sees(g))
    }

    @Test
    fun blackjackHidesNothing() {
        val g = Blackjack(names, Random(4))
        assertFalse(table(2).asksFirst(g))
        assertEquals(0, table(2).sees(g))
    }

    @Test
    fun blackjackOffersOnlyBetsYouCanPay() {
        val g = Blackjack(listOf("Ben"), Random(1), start = 20)
        assertEquals(listOf("bet10", "bet20"), g.turn(0)!!.buttons.map { it.id })
        assertEquals(
            "Bet all 20",
            g
                .turn(0)!!
                .buttons
                .last()
                .label,
        )
        assertFalse(g.press(0, "bet50", emptyList()))
        assertTrue(g.press(0, "bet20", emptyList()))
    }

    @Test
    fun aBigHandStillFits() {
        val few = HandSpots.of(7, 864.dp, 86.dp)
        assertEquals(98.dp, few.step)
        assertFalse(few.tight)
        val many = HandSpots.of(30, 864.dp, 86.dp)
        assertTrue(many.tight)
        assertTrue(many.x(29) + 86.dp <= 864.5.dp)
        assertTrue(many.x(0) >= (-.5).dp)
    }

    @Test
    fun cardsInWords() {
        assertEquals("ace of spades", Card(1, 3).spoken)
        assertEquals("6 of diamonds", Card(6, 1).spoken)
        val g = GoFish(names, Random(2))
        assertEquals(listOf("an ace", "a 6", "an 8", "a queen"), listOf(1, 6, 8, 12).map { g.aWord(it) })
    }
}
