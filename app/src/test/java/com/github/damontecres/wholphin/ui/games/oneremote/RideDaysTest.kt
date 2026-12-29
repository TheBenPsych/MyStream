package com.github.damontecres.wholphin.ui.games.oneremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RideDaysTest {
    private val text = listOf("server/web", "../server/web").map { File(it, "ride-days.json") }.first { it.exists() }.readText()

    @Test
    fun `every day has a whole ride and everybody can be saved`() {
        (20_800L until 20_920L).forEach { day ->
            val stops = RideDays.read(text, day)
            assertEquals(RideGame.PEOPLE, stops.sumOf { it.people })
            assertEquals(RideGame.STOPS + 1, stops.size)
            assertTrue(stops.last().big)
            assertEquals(1, stops.map { stop -> Building.entries.first { stop.hall in it.halls } }.distinct().size)
            assertEquals(listOf(1, 2, 3), stops.mapNotNull { it.watcher?.stage })
            assertEquals(1, stops.count { it.stuck != 0 && it.works > 2f })
            stops.forEach { stop ->
                val people = stop.walkers.filter { !it.monster }.maxOfOrNull { it.arrives } ?: 0f
                stop.walkers.filter { it.monster }.forEach {
                    assertTrue(it.arrives - people >= stop.shut + .69f && it.arrives - it.shows >= stop.shut + .69f)
                }
            }
        }
    }
}
