package com.github.damontecres.wholphin.ui.games.oneremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RideRulesTest {
    private val rides = List(2500) { RideGame(Random(it), Building.entries[it % Building.entries.size]) }

    @Test
    fun `every ride has 22 people and every floor comes once`() {
        rides.forEach { ride ->
            assertEquals(RideGame.PEOPLE, ride.stops.sumOf { it.people })
            assertEquals(RideGame.STOPS + 1, ride.stops.size)
            assertEquals("the big one is at the bottom", listOf(1), ride.stops.filter { it.big }.map { it.floor })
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
                    (stop.big || stop.walkers.isNotEmpty()) &&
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
            // Where the elevator is stuck, the doors have to work first
            val people = maxOf(stop.works, stop.walkers.filter { !it.monster }.maxOfOrNull { it.arrives } ?: 0f)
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
        rides.forEach { ride ->
            assertTrue(
                ride.stops
                    .filter { !it.big }
                    .zipWithNext()
                    .none { (a, b) -> a.hall == b.hall },
            )
        }
        listOf(Way.CEILING, Way.DOOR, Way.FLOOR).forEach { way ->
            val broken = stops.filter { it.hall.broken == way }
            val through = broken.count { stop -> stop.walkers.any { it.way == way } }
            assertTrue("$through of ${broken.size}", through in broken.size * 3 / 10..broken.size * 6 / 10)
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
    fun `one follows the elevator down and it gets stuck once`() {
        rides.forEach { ride ->
            val stuck = ride.stops.filter { it.stuck != 0 }
            assertEquals(1, stuck.size)
            assertTrue(ride.stops.indexOf(stuck.single()) >= 3 && stuck.single().people == 0)
            val seen = ride.stops.mapNotNull { it.watcher }
            assertEquals(listOf(1, 2, 3), seen.map { it.stage })
            val waits = ride.stops.indexOfFirst { stop -> stop.walkers.any { it.trick == Trick.WAITS } }
            assertEquals(
                ride.stops[waits]
                    .walkers
                    .single()
                    .who,
                seen.map { it.who }.distinct().single(),
            )
            assertTrue(waits > ride.stops.indexOfLast { it.watcher != null })
            assertTrue(ride.stops.none { stop -> stop.watcher != null && stop.walkers.any { it.who == stop.watcher?.who } })
        }
        val fell = rides.flatMap { it.stops }.flatMap { it.walkers }.filter { it.falls }
        assertTrue(fell.size > rides.size / 5 && fell.all { !it.monster && it.down(it.path[1].time + .1f) && !it.down(it.arrives) })
    }

    @Test
    fun `a moment too late catches an arm and quick presses push it out`() {
        var arms = 0
        rides.take(300).forEach { ride ->
            while (ride.step != RideGame.Step.OVER && !ride.stop.big) {
                ride.open()
                val monster = ride.stop.walkers.firstOrNull { it.monster }
                val press = if (monster == null) carefully(ride.stop) else monster.arrives - .2f
                var ticks = 0
                while (ride.step == RideGame.Step.HALL || ride.step == RideGame.Step.ARM) {
                    if (ride.step == RideGame.Step.ARM) {
                        if (++ticks % 15 == 0) ride.press()
                    } else if (ride.time >= press) {
                        ride.press()
                    }
                    ride.tick(1 / 60f)
                }
                assertEquals("four presses a second are enough", null, ride.monster)
                if (ride.reaches != null) arms++
                ride.next()
            }
            assertTrue(ride.calls > 0)
        }
        assertTrue("$arms arms", arms > 2000)
        // Nobody presses
        val ride = RideGame(Random(1))
        while (ride.stop.walkers.none { it.monster }) {
            ride.open()
            while (ride.step == RideGame.Step.HALL) {
                if (ride.time >= carefully(ride.stop)) ride.press()
                ride.tick(1 / 60f)
            }
            ride.next()
        }
        ride.open()
        val at =
            ride.stop.walkers
                .first { it.monster }
                .arrives - .2f
        while (ride.step != RideGame.Step.SHUT) {
            if (ride.time >= at && ride.step == RideGame.Step.HALL) ride.press()
            ride.tick(1 / 60f)
        }
        assertTrue(ride.monster != null)
    }

    @Test
    fun `really close is a close call and everything slows down`() {
        val ride = RideGame(Random(3))
        while (!ride.stop.big) {
            ride.open()
            val monster = ride.stop.walkers.firstOrNull { it.monster }
            var slow = false
            // The doors are shut a tenth of a second before it is there
            while (ride.step == RideGame.Step.HALL) {
                val shut = ride.stop.shut * if (Helper.DOORS in ride.helpers) .7f else 1f
                if (ride.time >= (monster?.let { it.arrives - shut - .12f } ?: carefully(ride.stop))) ride.press()
                ride.tick(1 / 120f)
                slow = slow || ride.slow
            }
            if (monster != null) assertTrue("${ride.hair}", slow && (ride.hair ?: 9f) < .13f)
            ride.next()
        }
        assertTrue(ride.calls > 5 && (ride.closest?.first ?: 9f) < .13f)
    }

    @Test
    fun `most monsters look human first and turn close to the doors`() {
        val monsters = rides.flatMap { it.stops }.flatMap { it.walkers }.filter { it.monster }
        val human = monsters.filter { it.trick != Trick.LOW && it.look(it.appears) == Look.HUMAN }
        assertTrue("${human.size} of ${monsters.size}", human.size > monsters.size / 2)
        val near = human.count { it.spot(it.looks.first { (_, look) -> look != Look.HUMAN }.first).depth < 2.5f }
        assertTrue("$near of ${human.size} turn near the doors", near > human.size / 2)
        val ways = human.map { listOf(it.trick, it.side != 0, it.path.size, it.looks.size) }.distinct().size
        assertTrue("$ways ways", ways >= 8)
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
        stops: Int = 99,
        press: (Stop) -> Float,
    ): RideGame {
        while (ride.step != RideGame.Step.OVER && ride.number < stops) {
            ride.open()
            while (ride.step == RideGame.Step.BIG) {
                if (ride.big?.asleep == true || ride.big?.arm != null) ride.press()
                ride.tick(1 / 60f)
            }
            while (ride.step == RideGame.Step.HALL) {
                if (ride.time >= press(ride.stop)) ride.press()
                ride.tick(1 / 60f)
            }
            ride.next()
        }
        return ride
    }

    private fun carefully(stop: Stop): Float {
        val people = stop.walkers.filter { !it.monster }.maxOfOrNull { it.arrives } ?: 0f
        val monsters = stop.walkers.filter { it.monster }.maxOfOrNull { it.shows } ?: 0f
        return maxOf(people, monsters) + .5f
    }

    @Test
    fun `a ride that doesn't end can always go on`() {
        repeat(60) {
            val done = ride(RideGame(Random(it), kind = RideKind.ENDLESS), stops = 90, press = ::carefully)
            assertEquals(null, done.monster)
            val passed = done.stops.take(done.number)
            assertEquals(passed.sumOf { stop -> stop.people }, done.saved)
            assertTrue(passed.zipWithNext().all { (a, b) -> b.floor < a.floor && (a.hall != b.hall || b.big) })
            assertEquals(Building.entries.toSet(), passed.map { stop -> Building.entries.first { b -> stop.hall in b.halls } }.toSet())
            assertTrue(passed.count { stop -> stop.big } in 4..7)
        }
    }

    @Test
    fun `the big one takes three hits and three mistakes are too many`() {
        repeat(200) {
            val big = BigOne(Random(it))
            // Pressing all the time never works
            while (!big.won && !big.lost) {
                big.press()
                big.tick(1 / 60f)
            }
            assertTrue(big.lost)
            val slow = BigOne(Random(it))
            var seen = 0f
            var ticks = 0
            while (!slow.won && !slow.lost) {
                seen = if (slow.asleep) seen + 1 / 60f else 0f
                // Four times a second is quick enough for the last arm
                if (if (slow.arm != null) ++ticks % 15 == 0 else seen > .6f) slow.press()
                slow.tick(1 / 60f)
            }
            assertTrue("0.6 seconds is quick enough", slow.won)
            assertTrue("${slow.time} seconds", slow.time in 7f..16f && slow.tricks > 0)
        }
    }

    @Test
    fun `helpers come along and one runs back once`() {
        assertEquals(Helper.entries.toSet(), Tenant.entries.mapNotNull { it.helps }.toSet())
        val careful = rides.take(300).map { ride(it, press = ::carefully) }
        assertTrue(careful.count { it.helpers.isNotEmpty() } > 290)
        // Always too soon, from the moment somebody can run back
        val hasty = List(300) { RideGame(Random(it)) }.map { game -> ride(game) { if (Helper.BACK in game.helpers) 0f else carefully(it) } }
        hasty.forEach { assertEquals(null, it.monster) }
        assertTrue("somebody ran back", hasty.count { Helper.BACK !in it.helpers } > 200)
    }

    @Test
    fun `somebody who waits for people and shuts out monsters saves everybody`() {
        rides.forEach { game ->
            val done = ride(game, press = ::carefully)
            assertEquals(RideGame.PEOPLE, done.saved)
            assertEquals(null, done.monster)
            assertTrue("the big one let go", done.big?.won == true)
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
