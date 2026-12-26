package com.github.damontecres.wholphin.ui.games.oneremote

import kotlin.random.Random

/*
 * Going down (Ben 2026-12-26: "you let humans on and prevent monsters from getting on by timing when to shut the
 * elevator"). Plain Kotlin, so the tests can ride along. The browser has the same rules in server/web/js/bride.js:
 * change both.
 *
 * Ben's one promise: "it should always be possible to save the human on that floor". So on every stop everybody human
 * gets in before anything else does, and a monster shows itself long enough before it is at the doors.
 */

/** How somebody looks right now. A monster starts as HUMAN and turns, or has turned already. */
internal enum class Look { HUMAN, FACE, PART, FULL }

/** The tenants, in the order of the pictures */
internal enum class Tenant(
    /** How long the hallway takes them, next to everybody else */
    val pace: Float,
) {
    SUPER(1f),
    NURSE(.85f),
    HOOD(.7f),
    OLD(1.3f),
    WELDER(1.1f),
    SINGER(.95f),
}

/** At [time] seconds somebody is this far away (4 = the end of the hallway, 1 = the doors) and this far off the middle */
internal data class Spot(
    val time: Float,
    val depth: Float,
    val lane: Float,
)

internal class Walker(
    val who: Tenant,
    val monster: Boolean,
    val path: List<Spot>,
    /** From when it looks like what */
    val looks: List<Pair<Float, Look>> = listOf(0f to Look.HUMAN),
    /** Comes out of the side door on the left (-1) or right (1) instead of from the end of the hallway */
    val side: Int = 0,
) {
    val appears: Float get() = path.first().time

    /** When it steps into the elevator, if the doors are still open */
    val arrives: Float get() = path.last().time

    /** From when anybody can see it's a monster */
    val shows: Float get() = maxOf(appears, looks.first { it.second != Look.HUMAN }.first)

    fun look(time: Float): Look = looks.last { it.first <= time || it === looks.first() }.second

    fun spot(time: Float): Spot {
        if (time <= appears) return path.first()
        val next = path.indexOfFirst { it.time > time }
        if (next < 0) return path.last()
        val a = path[next - 1]
        val b = path[next]
        val part = (time - a.time) / (b.time - a.time)
        return Spot(time, a.depth + (b.depth - a.depth) * part, a.lane + (b.lane - a.lane) * part)
    }
}

/** One stop: a floor number, the light in the hallway and who is there */
internal class Stop(
    val floor: Int,
    val light: Int,
    val walkers: List<Walker>,
) {
    val people: Int get() = walkers.count { !it.monster }
}

/** Draws up the ride: 15 people over all the stops, easier at the top than near the ground */
internal class RidePlan(
    private val random: Random,
) {
    private fun between(
        a: Float,
        b: Float,
    ) = a + random.nextFloat() * (b - a)

    fun stops(count: Int): List<Stop> {
        // Some stops have nobody to save. The first one teaches: somebody walks up and gets in.
        val busy = minOf(13, count - 3)
        val people = IntArray(count)
        val order = (1 until count).shuffled(random)
        people[0] = 1
        order.take(busy - 1).forEach { people[it] = 1 }
        order
            .take(busy - 1)
            .shuffled(random)
            .take(RideGame.PEOPLE - busy)
            .forEach { people[it]++ }
        val floors = (2..TOP - 1).shuffled(random).take(count - 1).sortedDescending()
        return List(count) { i ->
            Stop(if (i == 0) TOP else floors[i - 1], random.nextInt(LIGHTS), walkers(people[i], i / (count - 1f), i == 0))
        }
    }

    fun walkers(
        people: Int,
        /** 0 at the top, 1 at the bottom: people walk faster and there is less time to think */
        hard: Float,
        first: Boolean = false,
    ): List<Walker> {
        val cast = Tenant.entries.shuffled(random).toMutableList()
        val walk = 4.6f - 1.4f * hard
        val think = 1.25f - .4f * hard
        // Everybody walks at their own speed (Ben: "the speed should vary")
        val pace = { who: Tenant -> walk * who.pace * between(.85f, 1.15f) }
        val gap = { SHUT + think + between(0f, .3f) }
        val out = mutableListOf<Walker>()
        var last = 0f
        var chased = false
        repeat(people) { i ->
            val start = if (i == 0) between(.2f, .9f) else between(.1f, .6f)
            val how = if (first) 0 else random.nextInt(10)
            chased = false
            val next = last + between(.55f, 1.1f)
            val who = cast.removeAt(0)
            out +=
                when {
                    // Somebody opens a side door when it already looks as if nobody comes
                    how == 9 || (how == 8 && i > 0) -> sideDoor(who, maxOf(next, between(1.4f, 2.4f) + 2f), between(1.6f, 2.3f))

                    how >= 6 -> hallway(who, start, maxOf(next, start + walk * between(.45f, .6f))).also { chased = true }

                    else -> hallway(who, start, maxOf(next, start + pace(who)))
                }
            last = out.last().arrives
        }
        if (first || (people > 0 && random.nextInt(100) >= 68)) return out
        val who = cast.removeAt(0)
        val lead = out.lastOrNull()
        val turned =
            if (random.nextBoolean()) {
                Look.FULL
            } else if (random.nextBoolean()) {
                Look.FACE
            } else {
                Look.PART
            }
        val space = gap()
        val how = random.nextInt(10)
        out +=
            when {
                // Right after somebody who runs for their life
                lead != null && chased && lead.side == 0 && how < 6 -> {
                    val at = lead.arrives + space
                    val from = lead.path.first()
                    Walker(
                        who,
                        true,
                        listOf(Spot(from.time + .45f, 4f, from.lane), Spot(at, 1f, lead.path.last().lane)),
                        listOf(0f to Look.FULL),
                    )
                }

                // Close behind somebody, so it looks like one person
                lead != null && lead.side == 0 && how < 6 -> {
                    shadow(who, lead, lead.arrives + space)
                }

                // Looks like the next person, and then it doesn't
                how < 3 -> {
                    val start = between(.4f, 1.2f)
                    val at = maxOf(last + space + between(.1f, .9f), start + pace(who))
                    hallway(who, start, at, turning(at - space, turned))
                }

                // Stands at the far end, then sprints
                how < 6 -> {
                    val at = maxOf(last + space, .5f + space + between(.6f, 1.8f))
                    val run = maxOf(SHUT + .65f, 1.5f - .4f * hard)
                    val lane = between(-.5f, .5f)
                    Walker(
                        who,
                        true,
                        listOf(Spot(.1f, 4f, lane), Spot(at - run, 3.7f, lane), Spot(at, 1f, between(-.3f, .3f))),
                        listOf(0f to Look.FULL),
                    )
                }

                // Out of a side door. It looks wrong from the first moment.
                how < 8 -> {
                    val at = maxOf(last, .8f) + space + between(0f, .8f)
                    sideDoor(who, at, space, listOf(0f to if (turned == Look.HUMAN) Look.FULL else turned))
                }

                // Turned long ago, slow, and it never stops
                else -> {
                    hallway(who, .1f, maxOf(last + space, pace(who)), listOf(0f to turned))
                }
            }
        return out
    }

    /** Down the hallway, seldom straight down the middle (Ben: "they can vary"). Some dawdle and then hurry, some slow down. */
    private fun hallway(
        who: Tenant,
        start: Float,
        at: Float,
        looks: List<Pair<Float, Look>> = listOf(0f to Look.HUMAN),
    ): Walker {
        val from = between(-.6f, .6f)
        val to = between(-.4f, .4f)
        val drift = if (random.nextInt(3) == 0) -from else (from + to) / 2
        return Walker(
            who,
            looks.any { it.second != Look.HUMAN },
            listOf(Spot(start, 4f, from), Spot(start + (at - start) * between(.35f, .65f), 2.5f, drift), Spot(at, 1f, to)),
            looks,
        )
    }

    private fun sideDoor(
        who: Tenant,
        at: Float,
        takes: Float,
        looks: List<Pair<Float, Look>> = listOf(0f to Look.HUMAN),
    ): Walker {
        val side = if (random.nextBoolean()) 1 else -1
        return Walker(
            who,
            looks.any { it.second != Look.HUMAN },
            listOf(
                Spot(at - takes, DOOR, side * .92f),
                Spot(at - takes * .55f, DOOR - .12f, side * .5f),
                Spot(
                    at,
                    1f,
                    side * between(0f, .3f),
                ),
            ),
            looks,
            side,
        )
    }

    private fun shadow(
        who: Tenant,
        lead: Walker,
        at: Float,
    ): Walker {
        val beside = if (random.nextBoolean()) .16f else -.16f
        val path = lead.path.map { Spot(it.time + .12f, minOf(4f, it.depth + .3f), it.lane * (it.depth + .3f) / it.depth + beside) }
        return Walker(
            who,
            true,
            path + Spot(at - SHUT - .1f, 1.22f, path.last().lane) + Spot(at, 1f, path.last().lane * .6f),
            listOf(0f to Look.FACE, lead.arrives to Look.FULL),
        )
    }

    /** First only the face, then all of it */
    private fun turning(
        from: Float,
        into: Look,
    ): List<Pair<Float, Look>> =
        if (into == Look.FULL) {
            listOf(0f to Look.HUMAN, from to Look.FACE, from + .4f to Look.FULL)
        } else {
            listOf(0f to Look.HUMAN, from to into)
        }

    companion object {
        const val TOP = 50
        const val LIGHTS = 4

        /** How far away the side doors are */
        const val DOOR = 1.74f

        /** Seconds between pressing OK and the doors being shut */
        const val SHUT = .45f
    }
}

/** One player rides from floor 50 to the lobby. OK shuts the doors, and one monster inside ends it. */
internal class RideGame(
    random: Random = Random.Default,
) {
    enum class Step { RIDING, HALL, SHUT, OVER }

    val stops: List<Stop> = RidePlan(random).stops(STOPS)
    var number = 0
        private set
    var step = Step.RIDING
        private set
    val stop: Stop get() = stops[number]

    /** Seconds since the doors were open */
    var time = 0f
        private set

    /** When the doors will be shut, once somebody pressed OK */
    var shutAt: Float? = null
        private set
    var saved = 0
        private set

    /** Who got in at this stop, and how many were too late */
    var aboard = 0
        private set
    var left = 0
        private set

    /** The one that got in. The ride is over then. */
    var monster: Walker? = null
        private set

    val last: Boolean get() = number == stops.lastIndex

    /** 0 = wide open, 1 = shut */
    val doors: Float get() = shutAt?.let { (1 - (it - time) / RidePlan.SHUT).coerceIn(0f, 1f) } ?: 0f

    fun open() {
        if (step != Step.RIDING) return
        time = 0f
        shutAt = null
        aboard = 0
        left = 0
        step = Step.HALL
    }

    /** OK. A second press changes nothing. */
    fun press() {
        if (step == Step.HALL && shutAt == null) shutAt = time + RidePlan.SHUT
    }

    /** True when somebody got in or the stop is over */
    fun tick(seconds: Float): Boolean {
        if (step != Step.HALL) return false
        val before = time
        time += seconds
        val open = minOf(time, shutAt ?: time)
        val inside = stop.walkers.filter { it.arrives > before && it.arrives <= open }
        val people = inside.count { !it.monster }
        aboard += people
        saved += people
        monster = inside.firstOrNull { it.monster }
        val done = monster != null || shutAt?.let { time >= it } == true
        if (done) {
            left = stop.people - aboard
            step = Step.SHUT
        }
        return done || people > 0
    }

    fun next() {
        if (step != Step.SHUT) return
        if (monster != null || last) {
            step = Step.OVER
        } else {
            number++
            step = Step.RIDING
        }
    }

    companion object {
        const val PEOPLE = 15

        /** About three minutes */
        const val STOPS = 15
    }
}
