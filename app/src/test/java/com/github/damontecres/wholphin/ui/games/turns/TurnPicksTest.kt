package com.github.damontecres.wholphin.ui.games.turns

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnPicksTest {
    private val ana = TurnPlayer("u:1", "Ana", 100)
    private val theo = TurnPlayer("u:2", "Theo", 101)
    private val pictures = (100..115).toList()

    @Test
    fun lastTimesPlayersComeBack() {
        assertEquals(listOf(theo, ana), TurnPicks.start(listOf(ana, theo), listOf("u:2", "gone", "u:1"), "u:1", 6).playing)
        assertEquals(listOf(ana), TurnPicks.start(listOf(ana, theo), emptyList(), "u:1", 6).playing)
        assertEquals(listOf(theo), TurnPicks.start(listOf(ana, theo), listOf("u:2", "u:1"), "u:1", 1).playing)
    }

    @Test
    fun turnsGoInTheOrderPicked() {
        val picks = TurnPicks(listOf(ana, theo)).toggle("u:2", 6).toggle("u:1", 6)
        assertEquals(listOf("Theo", "Ana"), picks.playing.map { it.name })
        assertEquals(0, picks.toggle("u:2", 6).seat("u:1"))
        assertEquals(
            1,
            TurnPicks(listOf(ana, theo))
                .toggle("u:2", 1)
                .toggle("u:1", 1)
                .playing.size,
        )
    }

    @Test
    fun aNameOrAnInitialIsEnough() {
        val picks = TurnPicks(listOf(ana, theo)).add("  J ", pictures, 6).add("aunt   may from next door", pictures, 6)
        assertEquals(listOf("J", "aunt may fro"), picks.playing.map { it.name })
        assertEquals(
            4,
            picks.people
                .map { it.picture }
                .toSet()
                .size,
        )
        assertEquals(picks, picks.add("   ", pictures, 6))
    }

    @Test
    fun aKnownNamePicksThatPerson() {
        val picks = TurnPicks(listOf(ana, theo)).add("THEO", pictures, 6)
        assertEquals(listOf(theo), picks.playing)
        assertEquals(picks, picks.add("theo", pictures, 6))
    }

    @Test
    fun oldNamesMakeRoomButPlayersStay() {
        var picks = TurnPicks(listOf(ana))
        for (n in 1..TurnPicks.GUESTS_MOST) picks = picks.add("P$n", pictures, 20)
        picks = picks.toggle("g:p3", 20).add("New", pictures, 20)
        assertTrue(picks.people.none { it.name == "P3" })
        assertEquals(TurnPicks.GUESTS_MOST, picks.playing.size)
        assertTrue(ana in picks.people)
    }

    @Test
    fun theTurnSkipsWhoeverIsOut() {
        assertEquals(1, nextSeat(0, 3))
        assertEquals(0, nextSeat(2, 3))
        assertEquals(2, nextSeat(0, 3) { it == 1 })
        assertEquals(0, nextSeat(0, 3) { it != 0 })
    }
}
