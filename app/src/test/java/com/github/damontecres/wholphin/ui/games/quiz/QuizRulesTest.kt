package com.github.damontecres.wholphin.ui.games.quiz

import com.github.damontecres.wholphin.ui.games.puzzles.PuzzlePerson
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID
import kotlin.random.Random

class QuizRulesTest {
    private fun title(
        name: String,
        year: Int?,
        series: Boolean = false,
    ) = PuzzleTitle(
        id = UUID.randomUUID(),
        name = name,
        year = year,
        isSeries = series,
        anime = false,
        poster = "poster",
        stills = listOf("still"),
        overview = "$name is about an old lamp by the sea that never goes out. Then it does.",
        genres = listOf("Drama"),
        studios = emptyList(),
        actors = listOf(PuzzlePerson(UUID.randomUUID(), "Star of $name", null)),
        runtimeMin = 95,
        rating = 71,
        episodes = null,
    )

    private val all = listOf(1950, 1972, 1990, 1991, 1992, 2004, 2010, 2020).mapIndexed { i, year -> title("Lantern ${'A' + i}", year) }

    @Test
    fun everyKindOfQuestionHasFourDifferentAnswersAndOneIsRight() {
        repeat(50) {
            QuizKind.entries.forEach { kind ->
                val t = all.first()
                val q = QuizRules.question(t, all, kind)!!
                assertEquals(4, q.choices.toSet().size)
                assertEquals(if (kind == QuizKind.ACTOR) "Star of ${t.name}" else t.name, q.choices[q.answer])
            }
        }
    }

    @Test
    fun theFirstOneIsClearlyTheFirst() {
        repeat(50) {
            val q = QuizRules.question(all[2], all, QuizKind.FIRST)!!
            val years = q.choices.map { name -> all.first { it.name == name }.year!! }
            assertTrue(years.filter { it != 1990 }.all { it >= 1990 + QuizRules.CLEAR_YEARS })
        }
        // Nothing came out long enough after the newest one
        assertNull(QuizRules.question(all.last(), all, QuizKind.FIRST))
    }

    @Test
    fun aStoryNeverSaysItsOwnName() {
        val q = QuizRules.question(all[4], all, QuizKind.STORY)!!
        assertFalse(q.plot.contains(all[4].name))
        assertTrue(q.plot.endsWith("goes out."))
    }

    @Test
    fun fastAnswersGetMore() {
        assertEquals(150, QuizRules.points(20_000, 20_000))
        assertEquals(125, QuizRules.points(10_000, 20_000))
        assertEquals(100, QuizRules.points(-5, 20_000))
    }

    @Test
    fun theClosestGuessWins() {
        assertEquals(listOf(0, 100, 0), QuizRules.closestPoints(listOf(90, 118, 140), 121))
        assertEquals(listOf(100, 100, 0), QuizRules.closestPoints(listOf(119, 123, 140), 121))
        assertEquals(listOf(150, 0), QuizRules.closestPoints(listOf(121, 120), 121))
        assertEquals(emptyList<Int>(), QuizRules.closestPoints(emptyList(), 121))
    }

    @Test
    fun numbersAreAskedOnlyWhenTheyAreKnownAndTheStartGivesNothingAway() {
        val questions = QuizRules.numbers(all[5], 2026)
        assertEquals(3, questions.size)
        questions.forEach {
            assertTrue(it.value in it.range)
            assertTrue(it.start in it.range)
        }
        assertEquals("7.1", questions.last().shown)
        assertEquals(7.1, questions.last().real(71), 1e-9)
        assertTrue(QuizRules.numbers(all[5].copy(year = null, runtimeMin = null, rating = 0), 2026).isEmpty())
    }

    @Test
    fun glowfinIsNeverExactlyRight() {
        val questions = QuizRules.numbers(title("New", 2026), 2026)
        val random = Random(1)
        repeat(300) {
            questions.forEach { q ->
                val guess = QuizRules.glowfinGuess(q, random)
                assertNotEquals(q.value, guess)
                assertTrue(guess in q.range)
            }
        }
    }
}
