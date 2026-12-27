package com.github.damontecres.wholphin.ui.games.oneremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class OneRemoteRulesTest {
    /** The tests run in the app folder, or in the repo's own folder */
    private fun file(path: String): File = listOf(File(path), File("../$path")).first { it.exists() }

    private val text = file("app/src/main/assets/games/one-remote.json").readText()
    private val words = OneRemoteWords.parse(text)

    @Test
    fun theBrowserHasTheSameWords() {
        assertEquals(text, file("server/web/one-remote.json").readText())
    }

    @Test
    fun everyWordAndStoryIsWhole() {
        assertTrue(words.words.size > 150)
        assertEquals(
            words.words.size,
            words.words
                .map { it.word }
                .toSet()
                .size,
        )
        assertTrue(words.words.all { it.no.size == 3 })
        val flags = words.island.events.flatMap { e -> e.c.flatMap { c -> c.o.mapNotNull { it.flag } } }
        words.island.events.forEach { e ->
            assertEquals(e.t, 3, e.c.size)
            assertTrue(e.t, e.needs == null || e.needs in flags)
            assertTrue(e.t, e.c.all { c -> c.o.isNotEmpty() && c.o.all { it.e.size == 4 } })
        }
        assertEquals(setOf("boat", "rescue", "food", "water", "spirits"), words.island.ends.keys)
    }

    @Test
    fun aOneWipesOutTheTurnOnly() {
        for (seed in 1..200) {
            val game = RollGame(3, Random(seed))
            var turns = 0
            while (game.winner == null && turns++ < 5000) {
                val at = game.at
                val before = game.totals[at]
                game.roll()
                if (game.lost != null) {
                    assertTrue(1 in game.dice)
                    assertEquals(before, game.totals[at])
                    assertFalse(game.canKeep)
                    game.next()
                    assertEquals((at + 1) % 3, game.at)
                } else if (game.turn >= 18) {
                    val turn = game.turn
                    game.keep()
                    assertEquals(before + turn, game.totals[at])
                }
            }
            assertTrue(game.totals[checkNotNull(game.winner)] >= game.goal)
        }
    }

    @Test
    fun keepingNothingDoesNothing() {
        val game = RollGame(2, Random(1))
        game.keep()
        assertEquals(0, game.at)
    }

    @Test
    fun theBearLeavesOneWinner() {
        for (players in 2..8) {
            for (seed in 1..50) {
                val game = BearGame(players, Random(seed))
                val pick = Random(seed + 1000)
                var steps = 0
                while (game.winner == null && steps++ < 5000) {
                    val at = game.at
                    assertTrue(game.awake || game.lives[at] > 0)
                    if (game.awake) {
                        game.sleep()
                    } else if (game.pick(pick.nextInt(BearGame.JARS)) && !game.awake) {
                        assertTrue(game.at != at)
                    }
                }
                assertNotNull(game.winner)
                assertEquals(1, game.left)
            }
        }
    }

    @Test
    fun everyoneGuessesEquallyOften() {
        for (players in 2..8) {
            val deck = WordDeck(words.words)
            val game = BackGame(players, deck::next)
            val turns = IntArray(players)
            while (game.step != BackGame.Step.OVER) {
                turns[game.at]++
                game.start()
                game.answer(true)
                game.answer(false)
                repeat(BackGame.SECONDS) { game.tick() }
                assertEquals(BackGame.Step.DONE, game.step)
                assertEquals(1, game.right)
                game.answer(true)
                assertEquals(2, game.seen.size)
                game.next()
            }
            assertTrue(turns.all { it == game.rounds })
            assertEquals(players, game.winners.size)
        }
    }

    @Test
    fun theIslandAlwaysEndsAndIsUsuallyKind() {
        val ends = mutableMapOf<String, Int>()
        val seen = mutableSetOf<String>()
        for (seed in 1..600) {
            val names = List(1 + seed % 8) { "P$it" }
            val game = IslandGame(words.island, names, Random(seed), seen)
            val pick = Random(seed + 5000)
            while (game.end == null) {
                assertTrue(game.day in 1..IslandGame.DAYS)
                assertFalse("{" in game.say(game.event.t))
                game.choose(pick.nextInt(3))
                assertFalse("{" in game.say(checkNotNull(game.outcome).t))
                assertTrue(game.bars.all { it in 0..IslandGame.FULL })
                game.next()
            }
            assertEquals(names.size, game.remembered().size)
            ends.merge(checkNotNull(game.end), 1, Int::plus)
        }
        val good = (ends["boat"] ?: 0) + (ends["rescue"] ?: 0)
        assertTrue("$ends", good in 330..560)
        assertTrue("$ends", (ends["boat"] ?: 0) in 90..330)
    }
}
