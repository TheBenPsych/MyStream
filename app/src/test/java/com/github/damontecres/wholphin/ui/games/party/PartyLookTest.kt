package com.github.damontecres.wholphin.ui.games.party

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PartyLookTest {
    @Test
    fun everyoneGetsTheirOwnColorAndPicture() {
        val seats = mutableListOf<Int>()
        val pictures = mutableListOf<Int>()
        repeat(MOST_PLAYERS) {
            seats += PartyViewModel.freeSeat(seats)
            // Eight phones signed in with the same name still look different
            pictures += PartyViewModel.freePicture("Ben", pictures)
        }
        assertEquals(MOST_PLAYERS, seats.toSet().size)
        assertEquals(MOST_PLAYERS, pictures.toSet().size)
        assertEquals(2, PartyViewModel.freeSeat(listOf(0, 1, 3)))
    }

    @Test
    fun undoTakesBackAWholeStroke() {
        val drawn = listOf("a", "b", "c", "d")
        assertEquals(listOf("a", "b"), PartyViewModel.drawnLines(drawn, "undo 2"))
        assertEquals(emptyList<String>(), PartyViewModel.drawnLines(drawn, "undo 9"))
        assertEquals(emptyList<String>(), PartyViewModel.drawnLines(drawn, "clear"))
        assertEquals(drawn + "e", PartyViewModel.drawnLines(drawn, "e"))
    }

    @Test
    fun placesAndWhoIsAhead() {
        val ana = PartyPlayer("1", "Ana", 900)
        val ben = PartyPlayer("2", "Ben", 400)
        val cy = PartyPlayer("3", "Cy", 400)
        val all = listOf(ben, ana, cy)
        assertEquals(1, PartyViewModel.placeOf(ana, all))
        assertEquals(2, PartyViewModel.placeOf(ben, all))
        assertEquals(2, PartyViewModel.placeOf(cy, all))
        assertEquals("500 points behind Ana", PartyViewModel.behindWords(ben, all))
        assertEquals("", PartyViewModel.behindWords(ana, all))
    }

    @Test
    fun winnerScreenNeverPutsAPictureOnALineOrAnotherPicture() {
        val games =
            listOf(
                listOf(4102, 1713, 820, 0),
                listOf(2500, 2500, 1500, 1000),
                listOf(0, 0, 0),
                listOf(900),
                listOf(5000, 0, 0, 0, 0, 0, 0, 0),
                List(MOST_PLAYERS) { 1000 },
                listOf(8000, 7900, 300, 200, 100, 0),
            )
        games.forEach { scores ->
            val spots = FanShape.finish(scores)
            assertEquals(scores.size, spots.size)
            assertEquals(if (scores.first() == 0) 0 else scores.count { it == scores.first() }, spots.count { it.won })
            spots.forEachIndexed { i, spot ->
                assertTrue("$scores: $i is on the page", spot.at.x in 430f..692f && spot.at.y + spot.size / 2 <= 485f)
                if (i > 0) {
                    val above = spots[i - 1]
                    assertTrue("$scores: more points never end further left", above.at.x >= spot.at.x)
                    assertTrue("$scores: $i touches the picture above", spot.at.y - above.at.y >= (spot.size + above.size) / 2)
                }
                (0 until i).forEach { j ->
                    val near = FanShape.along(FanShape.start, spots[j].at, j).minOf { (it - spot.at).getDistance() }
                    assertTrue("$scores: $i stands on line $j", near >= (spot.size + spots[j].width) / 2)
                }
            }
        }
    }

    @Test
    fun numberLineKeepsOrderAndSurvivesWildGuesses() {
        val line = NumberLine(listOf(1979.0, 1987.0, 1992.0, 1996.0, 99999.0), 1994.0)
        assertTrue(line.place(1987.0) < line.place(1992.0))
        assertTrue(line.place(1992.0) < line.place(1994.0))
        assertTrue(line.place(1994.0) < line.place(1996.0))
        assertEquals(1f, line.place(99999.0), 0f)
        assertTrue("2 years apart must be told apart", line.place(1996.0) - line.place(1994.0) > .01f)
        assertTrue(line.marks.size in 2..7)
        // Nobody guessed, everyone was right, or a score out of ten
        listOf(NumberLine(emptyList(), 7.4), NumberLine(listOf(7.4), 7.4), NumberLine(listOf(1.0, 9.9), 7.4)).forEach {
            assertTrue(it.from < it.to)
            assertTrue(it.place(7.4) in 0f..1f)
            assertTrue(it.marks.size in 1..12)
        }
    }

    @Test
    fun facesStandApartOnTheNumberLine() {
        val at = NumberLine.spread(listOf(100f, 100f, 101f, 579f, 580f), 48f, 580f)
        val sorted = at.sorted()
        sorted.zipWithNext().forEach { (a, b) -> assertTrue(b - a >= 47.9f) }
        assertTrue(sorted.last() <= 580f)
        val eight = NumberLine.spread(List(8) { 580f }, 48f, 580f)
        assertTrue(eight.min() >= 0f)
    }

    @Test
    fun linesReadFromAPhone() {
        assertEquals(2, linePoints("0,0 1000,500").size)
        assertEquals(.5f, linePoints("0,0 1000,500")[1].y, 0f)
        assertEquals(0, linePoints("undo 3").size)
    }
}
