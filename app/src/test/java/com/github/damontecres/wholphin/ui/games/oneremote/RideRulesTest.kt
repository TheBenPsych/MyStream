package com.github.damontecres.wholphin.ui.games.oneremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RideRulesTest {
    private val rides = List(2500) { RideGame(Random(it), Building.entries[it % Building.entries.size]) }

    @Test
    fun `every ride has 15 people and every floor comes once`() {
        rides.forEach { ride ->
            assertEquals(RideGame.PEOPLE, ride.stops.sumOf { it.people })
            assertEquals(RideGame.STOPS, ride.stops.size)
            assertEquals(
                ride.stops
                    .map { it.floor }
                    .sortedDescending()
                    .distinct(),
                ride.stops.map { it.floor },
            )
            assertTrue(
                "The first stop only teaches",
                ride.stops
                    .first()
                    .walkers
                    .none { it.monster },
            )
            assertTrue(
                ride.stops.all { stop ->
                    stop.walkers.isNotEmpty() &&
                        stop.walkers
                            .filter { it.trick != Trick.TWIN }
                            .map { it.who }
                            .distinct()
                            .size == stop.walkers.count { it.trick != Trick.TWIN }
                },
            )
        }
    }

    @Test
    fun `everybody human can always be saved`() {
        // Half a second to see it, and then the doors still have to shut
        rides.flatMap { it.stops }.forEach { stop ->
            val need = stop.shut + .7f
            val people = stop.walkers.filter { !it.monster }.maxOfOrNull { it.arrives } ?: 0f
            stop.walkers.filter { it.monster }.forEach {
                assertTrue("only ${it.arrives - people} after the last person", it.arrives - people >= need)
                assertTrue("shows itself ${it.arrives - it.shows} before the doors", it.arrives - it.shows >= need)
            }
        }
    }

    @Test
    fun `paths run forward and end at the doors`() {
        rides.flatMap { it.stops }.flatMap { it.walkers }.forEach { walker ->
            assertTrue(
                walker.path.toString(),
                walker.path.zipWithNext().all { (a, b) ->
                    b.time > a.time &&
                        (b.depth <= a.depth || walker.trick == Trick.BACK)
                },
            )
            assertEquals(1f, walker.path.last().depth, 0f)
            assertTrue(walker.path.toString(), walker.path.all { it.lane in -1f..1f })
            assertEquals(walker.monster, walker.looks.any { it.second != Look.HUMAN })
        }
    }

    @Test
    fun `broken floors let monsters through and nobody walks into a hole`() {
        val stops = rides.flatMap { it.stops }
        rides.forEach { ride -> assertTrue(ride.stops.zipWithNext().none { (a, b) -> a.hall == b.hall }) }
        listOf(Way.CEILING, Way.DOOR, Way.FLOOR).forEach { way ->
            val broken = stops.filter { it.hall.broken == way }
            val through = broken.count { stop -> stop.walkers.any { it.way == way } }
            assertTrue("$through of ${broken.size}", through in broken.size * 4 / 10..broken.size * 7 / 10)
        }
        stops.forEach { stop ->
            stop.walkers.forEach { walker ->
                assertTrue(walker.way == Way.WALK || (walker.monster && walker.way == stop.hall.broken))
                if (stop.hall.broken == Way.FLOOR && walker.way == Way.WALK) {
                    assertTrue(walker.path.filter { it.depth > 1f }.all { it.lane * stop.hall.side < 0f })
                }
            }
        }
    }

    @Test
    fun `every building has hallways and people of its own`() {
        assertEquals(Hall.entries, Building.entries.flatMap { it.halls })
        assertEquals(Tenant.entries.filter { it > Tenant.SINGER }, Building.entries.flatMap { it.staff })
        rides.groupBy { it.building }.forEach { (building, there) ->
            val stops = there.flatMap { it.stops }
            assertEquals(building.halls.toSet(), stops.map { it.hall }.toSet())
            val people = stops.flatMap { it.walkers }.map { it.who }
            assertEquals(Tenant.entries.filter { it <= Tenant.SINGER || it in building.staff }.toSet(), people.toSet())
            if (building.staff.isNotEmpty()) assertTrue(people.count { it in building.staff } > people.size / 2)
        }
    }

    @Test
    fun `every trick and every trouble comes by`() {
        rides.forEach { ride -> assertEquals(Trouble.entries.toSet(), ride.stops.mapNotNull { it.trouble }.toSet()) }
        val stops = rides.flatMap { it.stops }
        val tricks =
            stops
                .flatMap { it.walkers }
                .mapNotNull { it.trick }
                .groupingBy { it }
                .eachCount()
        Trick.entries.forEach { assertTrue("$it $tricks", (tricks[it] ?: 0) > rides.size / 5) }
        assertTrue("some hiding places are empty", stops.count { it.prop != 0 } > tricks.getValue(Trick.INSIDE) * 2)
        stops.flatMap { it.walkers }.filter { it.disguised }.forEach { assertTrue(!it.monster && it.who.disguise != null) }
        stops.forEach { stop ->
            stop.walkers.filter { it.trick == Trick.DARK }.forEach { walker ->
                assertTrue("in the light it stands still", !stop.dark(walker.path[1].time - .05f) && stop.dark(walker.path[1].time + .05f))
            }
            assertTrue(stop.prop == 0 || (stop.prop != stop.hall.side && stop.walkers.none { it.side == stop.prop }))
        }
    }

    @Test
    fun `everybody walks at their own speed`() {
        val times =
            rides
                .flatMap { it.stops }
                .flatMap { it.walkers }
                .filter { !it.monster && it.side == 0 }
                .groupBy({ it.who }, { it.arrives - it.appears })
        assertTrue(times.getValue(Tenant.OLD).average() > times.getValue(Tenant.HOOD).average() * 1.2)
        times.values.forEach { assertTrue("${it.min()} to ${it.max()}", it.max() > it.min() * 1.8f) }
    }

    /** Plays a whole ride. [press] says from when somebody with good eyes and slow hands presses OK. */
    private fun ride(
        ride: RideGame,
        press: (Stop) -> Float,
    ): RideGame {
        while (ride.step != RideGame.Step.OVER) {
            ride.open()
            while (ride.step == RideGame.Step.HALL) {
                if (ride.time >= press(ride.stop)) ride.press()
                ride.tick(1 / 60f)
            }
            ride.next()
        }
        return ride
    }

    @Test
    fun `somebody who waits for people and shuts out monsters saves all 15`() {
        rides.forEach { game ->
            val done =
                ride(game) { stop ->
                    val people = stop.walkers.filter { !it.monster }.maxOfOrNull { it.arrives } ?: 0f
                    val monsters = stop.walkers.filter { it.monster }.maxOfOrNull { it.shows } ?: 0f
                    maxOf(people, monsters) + .5f
                }
            assertEquals(RideGame.PEOPLE, done.saved)
            assertEquals(null, done.monster)
        }
    }

    @Test
    fun `the first monster inside ends the ride`() {
        rides.take(200).forEach { game ->
            val asleep = ride(game) { if (it.walkers.any { w -> w.monster }) 99f else 9f }
            assertTrue(asleep.monster != null || asleep.last)
            assertTrue("Nobody rides on with a monster", asleep.stops.take(asleep.number).none { stop -> stop.walkers.any { it.monster } })
        }
    }

    @Test
    fun `pressing at once is safe but saves nobody`() {
        val scared = ride(RideGame(Random(4))) { 0f }
        assertEquals(null, scared.monster)
        assertEquals(0, scared.saved)
    }
}
