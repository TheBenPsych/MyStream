package com.github.damontecres.wholphin.ui.games.puzzles

import com.github.damontecres.wholphin.ui.games.turns.TurnPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PuzzleTableTest {
    private fun people(n: Int) = List(n) { TurnPlayer("g:$it", "P$it", 1) }

    @Test
    fun `alone keeps the turn until the lives are gone`() {
        var table = PuzzleTable.withLives(people(1))
        assertEquals(3, table.livesLeft)
        table = table.right().next()
        assertEquals(0, table.at)
        assertEquals(1, table.score)
        repeat(3) { table = table.wrong() }
        assertTrue(table.over)
        assertEquals(1, table.score)
    }

    @Test
    fun `turns go round and skip people without lives`() {
        var table = PuzzleTable.withLives(people(3))
        assertEquals(2, table.livesLeft)
        table = table.right().next()
        assertEquals(1, table.at)
        table = table.wrong().wrong().next()
        assertEquals(2, table.at)
        table = table.next().next()
        assertEquals("the second person is out", 2, table.at)
        assertFalse(table.over)
        assertEquals(listOf(1, 0, 0), table.scores)
    }

    @Test
    fun `a game without lives never ends by itself`() {
        var table = PuzzleTable(people(2)).right(500)
        assertEquals(1, table.row)
        repeat(9) { table = table.wrong() }
        assertFalse(table.over)
        assertEquals(0, table.row)
        assertEquals(500, table.score)
        assertEquals(1, table.next().at)
    }

    @Test
    fun `everyone gets the same number of movies`() {
        assertEquals(10, guessRounds(1))
        for (n in 2..PUZZLE_PEOPLE) {
            assertEquals(0, guessRounds(n) % n)
            assertTrue(guessRounds(n) in 10..16)
        }
    }
}
