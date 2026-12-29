package com.github.damontecres.wholphin.ui.games.oneremote

import kotlin.math.abs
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
    SURGEON(1f),
    PATIENT(1.25f),
    ORDERLY(.9f),
    BELLHOP(.85f),
    WIDOW(1.2f),
    PIANIST(1f),
    COOK(1.1f),
    JANITOR(1.15f),
    COACH(.7f),
    DIVER(1.3f),
    CAPTAIN(1.05f),
    STOKER(.95f),
}

/** How something gets into the hallway: on foot, or through what is broken there */
internal enum class Way { WALK, CEILING, DOOR, FLOOR }

/**
 * What a floor looks like, in the order of the pictures (Ben: "various looking floors, some with broken ceilings or
 * doors or floors, and monsters can come through those"). [side] is where the broken door or floor is.
 */
internal enum class Hall(
    val broken: Way = Way.WALK,
    val side: Int = 0,
) {
    AMBER,
    RED,
    GREEN,
    BLUE,
    FLOODED,
    BURNT,
    CEILING_AMBER(Way.CEILING),
    CEILING_BLUE(Way.CEILING),
    DOOR_RED(Way.DOOR, -1),
    DOOR_GREEN(Way.DOOR, 1),
    FLOOR_AMBER(Way.FLOOR, -1),
    FLOOR_GREEN(Way.FLOOR, 1),
    LAUNDRY,
    BASEMENT,
    PLANTS,
    PLASTIC,
    HOSPITAL_WARD,
    HOSPITAL_NIGHT,
    HOSPITAL_ALARM,
    HOSPITAL_OLD,
    HOSPITAL_CEILING(Way.CEILING),
    HOSPITAL_DOOR(Way.DOOR, 1),
    HOSPITAL_FLOOR(Way.FLOOR, -1),
    HOSPITAL_FLOODED,
    HOSPITAL_MORGUE,
    HOSPITAL_KIDS,
    HOSPITAL_XRAY,
    HOSPITAL_SHEETS,
    HOTEL_RED,
    HOTEL_BLUE,
    HOTEL_GREEN,
    HOTEL_ALARM,
    HOTEL_CEILING(Way.CEILING),
    HOTEL_DOOR(Way.DOOR, -1),
    HOTEL_FLOOR(Way.FLOOR, 1),
    HOTEL_BURNT,
    HOTEL_BALLROOM,
    HOTEL_KITCHEN,
    HOTEL_POOL,
    HOTEL_ATTIC,
    SCHOOL_HALL,
    SCHOOL_NIGHT,
    SCHOOL_GYM,
    SCHOOL_LAB,
    SCHOOL_CEILING(Way.CEILING),
    SCHOOL_DOOR(Way.DOOR, 1),
    SCHOOL_FLOOR(Way.FLOOR, -1),
    SCHOOL_BURNT,
    SCHOOL_LIBRARY,
    SCHOOL_STAGE,
    SCHOOL_SHOWERS,
    SCHOOL_BOILER,
    SHIP_DECK,
    SHIP_NIGHT,
    SHIP_ALARM,
    SHIP_ENGINE,
    SHIP_CEILING(Way.CEILING),
    SHIP_DOOR(Way.DOOR, -1),
    SHIP_FLOOR(Way.FLOOR, 1),
    SHIP_SINKING,
    SHIP_CARGO,
    SHIP_FREEZER,
    SHIP_OFFICERS,
    SHIP_NETS,
}

/** Where the elevator is: its hallways, and who works there. The people from the apartments turn up everywhere. */
internal enum class Building(
    looks: ClosedRange<Hall>,
    val staff: List<Tenant>,
) {
    APARTMENTS(Hall.AMBER..Hall.PLASTIC, emptyList()),
    HOSPITAL(Hall.HOSPITAL_WARD..Hall.HOSPITAL_SHEETS, listOf(Tenant.SURGEON, Tenant.PATIENT, Tenant.ORDERLY)),
    HOTEL(Hall.HOTEL_RED..Hall.HOTEL_ATTIC, listOf(Tenant.BELLHOP, Tenant.WIDOW, Tenant.PIANIST)),
    SCHOOL(Hall.SCHOOL_HALL..Hall.SCHOOL_BOILER, listOf(Tenant.COOK, Tenant.JANITOR, Tenant.COACH)),
    SHIP(Hall.SHIP_DECK..Hall.SHIP_NETS, listOf(Tenant.DIVER, Tenant.CAPTAIN, Tenant.STOKER)),
    ;

    val halls: List<Hall> = Hall.entries.filter { it in looks }
}

/** What makes somebody human look like a monster for a moment. There is always a clue. */
internal enum class Disguise { MASK, HELMET, BOXES }

internal val Tenant.disguise: Disguise?
    get() =
        when (this) {
            Tenant.HOOD, Tenant.PATIENT, Tenant.PIANIST, Tenant.COACH, Tenant.CAPTAIN -> Disguise.MASK
            Tenant.WELDER -> Disguise.HELMET
            Tenant.NURSE, Tenant.ORDERLY, Tenant.BELLHOP, Tenant.JANITOR, Tenant.STOKER -> Disguise.BOXES
            else -> null
        }

/** What somebody does for the rest of the ride, once they are in the elevator */
internal enum class Helper {
    /** The doors shut faster */
    DOORS,

    /** More light where the power is out */
    LIGHT,

    /** Runs back for somebody who was left behind, once */
    BACK,
}

internal val Tenant.helps: Helper?
    get() =
        when (this) {
            Tenant.SUPER, Tenant.ORDERLY, Tenant.BELLHOP, Tenant.JANITOR, Tenant.STOKER -> Helper.DOORS
            Tenant.HOOD, Tenant.SURGEON, Tenant.DIVER -> Helper.LIGHT
            Tenant.NURSE, Tenant.PIANIST, Tenant.COACH, Tenant.CAPTAIN -> Helper.BACK
            else -> null
        }

/** Down one building, on and on through all of them, or the ride everybody gets today */
internal enum class RideKind { WHOLE, ENDLESS, TODAY }

/** The ways of a monster that isn't just walking up to the doors */
internal enum class Trick {
    /** Along the ceiling, upside down */
    CEILING,

    /** The same person twice, and only one is real */
    TWIN,

    /** Only moves while the lights blink off */
    DARK,

    /** Waits inside something that stands in the hallway */
    INSIDE,

    /** Crawls behind somebody's legs */
    LOW,

    /** Stops, goes back into the dark and comes back changed */
    BACK,

    /** Right behind somebody who runs */
    CHASE,

    /** Followed the elevator down, and is at the doors when they open */
    WAITS,

    /** Looks in where the elevator is stuck between two floors */
    GAP,
}

/** What is wrong on a floor. The panel says so before the doors open. */
internal enum class Trouble { POWER, SMOKE, SPRINKLERS, STICKY, LAMPS }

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
    val way: Way = Way.WALK,
    val trick: Trick? = null,
    /** Somebody human in a mask, or behind too many boxes */
    val disguised: Boolean = false,
    /** Somebody who trips and gets up again */
    val falls: Boolean = false,
) {
    /** Whether somebody who tripped is on the floor */
    fun down(time: Float): Boolean = falls && time >= path[1].time && time < path[2].time

    val appears: Float get() = path.first().time

    /** When it steps into the elevator, if the doors are still open */
    val arrives: Float get() = path.last().time

    /** 0 = still inside the hole it comes out of, 1 = all of it is in the hallway */
    fun out(time: Float): Float = if (way == Way.WALK && trick != Trick.INSIDE) 1f else ((time - appears) / RidePlan.OUT).coerceIn(0f, 1f)

    /** From when anybody can see it's a monster */
    val shows: Float get() = maxOf(appears, looks.first { it.second != Look.HUMAN }.first)

    fun look(time: Float): Look = looks.last { it.first <= time || it === looks.first() }.second

    /** Whether it gets any closer at this moment */
    fun moves(time: Float): Boolean {
        val next = path.indexOfFirst { it.time > time }
        return next > 0 && path[next].depth != path[next - 1].depth
    }

    fun with(
        path: List<Spot> = this.path,
        trick: Trick? = this.trick,
        disguised: Boolean = this.disguised,
    ) = Walker(who, monster, path, looks, side, way, trick, disguised, falls)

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

/** One stop: a floor number, what the hallway looks like and who is there */
internal class Stop(
    val floor: Int,
    val hall: Hall,
    val walkers: List<Walker>,
    val trouble: Trouble? = null,
    /** Something big enough to hide in stands on the left (-1) or right (1). Not every one has something in it. */
    val prop: Int = 0,
    /** Nobody to save: the big one holds the doors */
    val big: Boolean = false,
    /** The one that follows the elevator down looks on from here. It never gets in. */
    val watcher: Watcher? = null,
    /** The elevator is stuck between two floors, and something looks in from above (-1) or from below (1) */
    val stuck: Int = 0,
    /** From when the doors work */
    val works: Float = 0f,
) {
    val people: Int get() = walkers.count { !it.monster }

    /** Seconds between pressing OK and the doors being shut */
    val shut: Float get() = if (trouble == Trouble.STICKY) RidePlan.STICKY else RidePlan.SHUT

    /** The lights go off for a moment, exactly when the one that only moves in the dark moves */
    fun dark(time: Float): Boolean = walkers.any { it.trick == Trick.DARK && it.moves(time) }
}

/** [stage]: far away (1), a few steps closer (2), or at the glass once the doors are shut (3) */
internal data class Watcher(
    val who: Tenant,
    val stage: Int,
)

/** Draws up the ride: 22 people over all the stops, easier at the top than near the ground */
internal class RidePlan(
    private val random: Random,
    private val building: Building = Building.APARTMENTS,
) {
    private fun between(
        a: Float,
        b: Float,
    ) = a + random.nextFloat() * (b - a)

    fun stops(count: Int): List<Stop> {
        // Some stops have nobody to save. The first one teaches: somebody walks up and gets in.
        val busy = count - 3
        val people = IntArray(count)
        // On three floors nobody is left to save, never on the first ones
        val waits = random.nextInt(count / 2, count)
        val empty = (CALM until waits).shuffled(random).take(2).sorted() + waits
        val order = ((1 until count) - empty.toSet()).shuffled(random)
        people[0] = 1
        order.take(busy - 1).forEach { people[it] = 1 }
        order
            .take(busy - 1)
            .shuffled(random)
            .take(RideGame.PEOPLE - busy)
            .forEach { people[it]++ }
        val floors = (2..TOP - 1).shuffled(random).take(count - 1).sortedDescending()
        val halls = halls(count)
        // Each kind of trouble once and some twice, when everybody knows how it goes
        val wrong = Trouble.entries + Trouble.entries.shuffled(random).take(1)
        val trouble = ((CALM until count) - setOf(empty.first(), empty.last())).shuffled(random).zip(wrong).toMap()
        val stops =
            MutableList(count) { i ->
                val walkers = walkers(people[i], i / (count - 1f), i == 0, halls[i], trouble[i], i >= CALM - 1)
                Stop(if (i == 0) TOP else floors[i - 1], halls[i], walkers, trouble[i], if (i < CALM - 1) 0 else prop(walkers, halls[i]))
            }
        stops[empty.first()] = stuck(stops[empty.first()], empty.first() / (count - 1f))
        follow(stops, empty.last())
        return stops
    }

    /** The elevator stops by itself, and the doors open between two floors. They need a few seconds before they work again. */
    private fun stuck(
        stop: Stop,
        hard: Float,
    ): Stop {
        val works = between(2.4f, 3.6f)
        val side = between(-.5f, .5f)
        val at = works + SHUT + 1.5f - .4f * hard + between(0f, .3f)
        val path = listOf(Spot(.9f, 3f, side), Spot(works, 2f, side), Spot(at, 1f, side * .4f))
        return Stop(
            stop.floor,
            stop.hall,
            listOf(Walker(cast().first(), true, path, FROM_THE_START, trick = Trick.GAP).around(stop.hall)),
            stuck = if (random.nextBoolean()) 1 else -1,
            works = works,
        )
    }

    /**
     * One of them follows the elevator down: far away, a few steps closer, at the glass, and then it is there first.
     * [last] is the floor (without people) where it waits.
     */
    private fun follow(
        stops: MutableList<Stop>,
        last: Int,
    ) {
        val clear = { i: Int -> stops[i].stuck == 0 && stops[i].trouble !in setOf(Trouble.POWER, Trouble.SMOKE, Trouble.LAMPS) }
        val before = (1 until last).filter(clear)
        val without = { who: Tenant -> before.filter { i -> stops[i].walkers.none { it.who == who } } }
        val who = cast().firstOrNull { without(it).size >= 3 } ?: return
        without(who).shuffled(random).take(3).sorted().forEachIndexed { n, i ->
            val stop = stops[i]
            stops[i] = Stop(stop.floor, stop.hall, stop.walkers, stop.trouble, stop.prop, watcher = Watcher(who, n + 1))
        }
        val at = SHUT + between(1.35f, 1.6f)
        val path = listOf(Spot(0f, 1.6f, 0f), Spot(at - .45f, 1.3f, 0f), Spot(at, 1f, 0f))
        stops[last] =
            Stop(
                stops[last].floor,
                stops[last].hall,
                listOf(Walker(who, true, path, FROM_THE_START, trick = Trick.WAITS).around(stops[last].hall)),
            )
    }

    /** The next few floors of a ride that doesn't end. [done] says how many there were already. */
    fun more(
        from: Int,
        done: Int,
    ): List<Stop> {
        val halls = building.halls.shuffled(random)
        val trouble = random.nextInt(BATCH)
        var floor = from
        val out =
            MutableList(BATCH) { i ->
                val number = done + i
                val people = if (number == 0) 1 else listOf(0, 1, 1, 1, 1, 2, 2).random(random)
                // Faster and faster, up to where good eyes can still keep up
                val hard = minOf(1.35f, number / 26f)
                val wrong = if (i == trouble && number >= CALM) Trouble.entries.random(random) else null
                val walkers = walkers(people, hard, number == 0, halls[i], wrong, number >= CALM - 1)
                if (number > 0) floor -= random.nextInt(1, 4)
                Stop(floor, halls[i], walkers, wrong, if (number < CALM - 1) 0 else prop(walkers, halls[i]))
            }
        val empty = out.indices.lastOrNull { done + it >= CALM && out[it].people == 0 }
        if (empty == BATCH - 1) {
            follow(out, empty)
        } else if (empty != null) {
            out[empty] = stuck(out[empty], 1f)
        }
        return if (done / BATCH % 3 == 2) out + Stop(floor - 1, halls.last(), emptyList(), big = true) else out
    }

    private fun prop(
        walkers: List<Walker>,
        hall: Hall,
    ): Int {
        walkers.firstOrNull { it.trick == Trick.INSIDE }?.let { return if (it.path.first().lane < 0f) -1 else 1 }
        return if (random.nextInt(4) == 0) free(walkers, hall).randomOrNull(random) ?: 0 else 0
    }

    /** Every look comes by before one comes back, and never twice in a row */
    private fun halls(count: Int): List<Hall> {
        val out = mutableListOf(building.halls.first())
        while (out.size < count) {
            val round = building.halls.shuffled(random)
            out += if (round.first() == out.last()) round.drop(1) else round
        }
        return out.take(count)
    }

    /** Whoever could be on this floor, in a new order each time. The ones who work here come first more often. */
    private fun cast(): MutableList<Tenant> =
        (RESIDENTS + building.staff)
            .map { it to random.nextFloat() - if (it in building.staff) STAFF else 0f }
            .sortedBy { it.second }
            .map { it.first }
            .toMutableList()

    fun walkers(
        people: Int,
        /** 0 at the top, 1 at the bottom: people walk faster and there is less time to think */
        hard: Float,
        first: Boolean = false,
        hall: Hall = Hall.AMBER,
        trouble: Trouble? = null,
        tricks: Boolean = false,
    ): List<Walker> {
        val cast = cast()
        // Everybody runs from the water, monsters too
        val walk = (4.6f - 1.4f * hard) * if (trouble == Trouble.SPRINKLERS) .62f else 1f
        val think = 1.25f - .4f * hard
        val shut = if (trouble == Trouble.STICKY) STICKY else SHUT
        // Everybody walks at their own speed (Ben: "the speed should vary")
        val pace = { who: Tenant -> walk * who.pace * between(.85f, 1.15f) }
        val gap = { shut + think + between(0f, .3f) }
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
                    how == 9 || (how == 8 && i > 0) -> sideDoor(who, maxOf(next, between(1.4f, 2.4f) + 2f), between(1.6f, 2.3f), hall)

                    how >= 6 -> hallway(who, start, maxOf(next, start + walk * between(.45f, .6f)), waits = false).also { chased = true }

                    else -> hallway(who, start, maxOf(next, start + pace(who)))
                }
            if (tricks && who.disguise != null && random.nextInt(10) < 3) out[i] = out[i].with(disguised = true)
            last = out.last().arrives
        }
        // Not every hole has something in it
        val broken = hall.broken != Way.WALK
        if (first || (people > 0 && random.nextInt(100) >= if (broken) 80 else 68)) return out.map { it.around(hall) }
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
        // Most of them look like anybody else until the last moment (Ben: "they transform late too")
        val early = random.nextInt(100) < EARLY
        val looks = { at: Float, into: Look -> if (early) listOf(0f to into) else late(at - space, into) }
        out +=
            when {
                broken && random.nextInt(100) < 45 -> {
                    through(who, maxOf(last, .8f) + space + between(0f, .8f), space, hall)
                }

                tricks && people > 0 && random.nextInt(100) < CHASES -> {
                    chase(who, out, space, walk)
                }

                tricks && random.nextInt(100) < TRICKS -> {
                    trick(who, out, space, start = pace(who), hall = hall, trouble = trouble)
                }

                // Right after somebody who runs for their life. It looks as if two of them run.
                lead != null && chased && lead.side == 0 && how < 6 -> {
                    val at = lead.arrives + space
                    val from = lead.path.first()
                    Walker(
                        who,
                        true,
                        listOf(Spot(from.time + .45f, 4f, from.lane), Spot(at, 1f, lead.path.last().lane)),
                        looks(at, Look.FULL),
                    )
                }

                // Close behind somebody, so it looks like one person
                lead != null && lead.side == 0 && how < 6 -> {
                    shadow(who, lead, lead.arrives + space, shut, if (early) Look.FACE else Look.HUMAN)
                }

                // Looks like the next person, and then it doesn't
                how < 3 -> {
                    val start = between(.4f, 1.2f)
                    val at = maxOf(last + space + between(.1f, .9f), start + pace(who))
                    hallway(who, start, at, late(at - space, turned))
                }

                // Stands at the far end, then sprints
                how < 6 -> {
                    val at = maxOf(last + space, .5f + space + between(.6f, 1.8f))
                    val run = maxOf(shut + .7f, 1.5f - .4f * hard)
                    val lane = between(-.5f, .5f)
                    Walker(
                        who,
                        true,
                        listOf(Spot(.1f, 4f, lane), Spot(at - run, 3.7f, lane), Spot(at, 1f, between(-.3f, .3f))),
                        looks(at, Look.FULL),
                    )
                }

                // Out of a side door, already wrong or only once it is in the hallway
                how < 8 -> {
                    val more = if (early) 0f else between(.45f, .8f)
                    val at = maxOf(last, .8f) + space + more + between(0f, .8f)
                    sideDoor(who, at, space + more, hall, looks(at, turned))
                }

                // Slow, and it never stops
                else -> {
                    val at = maxOf(last + space, pace(who))
                    hallway(who, .1f, at, looks(at, turned))
                }
            }
        return out.map { it.around(hall) }
    }

    /**
     * Somebody runs, and it is right behind them. Some trip and get up again, and some just can't go any faster. It has
     * to stop and snatch at them, so there is always time to shut the doors behind their last foot.
     */
    private fun chase(
        who: Tenant,
        people: MutableList<Walker>,
        space: Float,
        walk: Float,
    ): Walker {
        val before = if (people.size > 1) people[people.lastIndex - 1].arrives else 0f
        val how = random.nextInt(3)
        val falls = how == 1
        val lane = between(-.4f, .4f)
        val to = between(-.3f, .3f)
        val half = (lane + to) / 2
        val start = between(.2f, .5f)
        val takes =
            when (how) {
                0 -> walk * .62f
                1 -> walk * .5f + FELL + .6f
                else -> walk * 1.15f
            }
        val at = maxOf(before + .7f, start + takes)
        val fell = at - .75f - FELL
        val middle = start + (at - start) * .5f
        val way = if (falls) listOf(Spot(fell, 2.1f, lane), Spot(fell + FELL, 2f, lane)) else listOf(Spot(middle, 2.5f, half))
        people[people.lastIndex] =
            Walker(people.last().who, false, listOf(Spot(start, 4f, lane)) + way + Spot(at, 1f, to), falls = falls)
        val near = if (falls) Spot(fell + FELL * .8f, 2.45f, lane) else Spot(middle + .1f, 2.95f, half)
        val path =
            listOf(
                Spot(start + .25f, 4f, lane),
                near,
                Spot(at + .05f, 1.55f, to),
                Spot(at + space - .4f, 1.4f, to),
                Spot(at + space, 1f, to),
            )
        // Sometimes it looks as if two of them run
        val looks = if (random.nextBoolean()) FROM_THE_START else turning(near.time, Look.FULL)
        return Walker(who, true, path, looks, trick = Trick.CHASE)
    }

    /** Nobody walks across a hole in the floor */
    private fun Walker.around(hall: Hall): Walker =
        if (hall.broken != Way.FLOOR || side != 0 || way != Way.WALK || trick == Trick.INSIDE) {
            this
        } else {
            with(path = path.map { it.copy(lane = -hall.side * (.22f + abs(it.lane) * .45f)) })
        }

    /** One of the moves nobody expects. Like everything else it shows itself in time, and after the last person. */
    private fun trick(
        who: Tenant,
        people: List<Walker>,
        space: Float,
        /** How long it would take to walk here */
        start: Float,
        hall: Hall,
        trouble: Trouble?,
    ): Walker {
        val lead = people.lastOrNull()
        val last = lead?.arrives ?: 0f
        val behind = lead != null && lead.side == 0
        val could =
            Trick.entries.filter {
                when (it) {
                    // Those have floors of their own
                    Trick.CHASE, Trick.WAITS, Trick.GAP -> false

                    Trick.TWIN -> behind && !lead.disguised

                    Trick.LOW -> behind

                    Trick.DARK -> trouble != Trouble.POWER && trouble != Trouble.LAMPS

                    Trick.INSIDE -> free(people, hall).isNotEmpty()

                    else -> true
                }
            }
        val full = FROM_THE_START
        val lane = between(-.35f, .35f)
        val soon = last + space
        // The ones that look human first come by more often
        return when (val trick = (could + could.filter { it in HUMAN_FIRST } + could.filter { it in HUMAN_FIRST }).random(random)) {
            Trick.CEILING -> {
                hallway(who, .2f, maxOf(soon, start), full).with(trick = trick)
            }

            Trick.TWIN -> {
                val at = lead!!.arrives + space
                val beside = if (lead.path.first().lane > 0f) -.45f else .45f
                val path = lead.path.dropLast(1).map { Spot(it.time + .1f, it.depth, (it.lane + beside).coerceIn(-.9f, .9f)) }
                Walker(
                    lead.who,
                    true,
                    path + Spot(lead.arrives + .1f, 1.4f, beside) + Spot(at, 1f, beside * .5f),
                    turning(lead.arrives, if (random.nextBoolean()) Look.FACE else Look.FULL),
                    trick = trick,
                )
            }

            Trick.DARK -> {
                val at = maxOf(soon, 3.4f)
                val step = (at - .4f - BLINK) / 3
                val path =
                    listOf(4f, 3.1f, 2.2f, 1.5f).flatMapIndexed { i, depth ->
                        val from = .4f + step * i
                        listOf(Spot(from, depth, lane), Spot(from + BLINK, listOf(3.1f, 2.2f, 1.5f, 1f)[i], lane))
                    }
                Walker(who, true, listOf(Spot(.1f, 4f, lane)) + path, full, trick = trick)
            }

            Trick.INSIDE -> {
                val side = free(people, hall).random(random)
                val at = maxOf(last, .9f) + space + between(.1f, .9f)
                val from = at - space - OUT * .9f
                Walker(
                    who,
                    true,
                    listOf(
                        Spot(from, PROP, side * PROP_LANE),
                        Spot(from + OUT, PROP, side * PROP_LANE),
                        Spot(from + OUT + .2f, 1.6f, side * .45f),
                        Spot(at, 1f, side * abs(lane)),
                    ),
                    full,
                    trick = trick,
                )
            }

            Trick.LOW -> {
                val at = lead!!.arrives + space
                val path = lead.path.map { Spot(it.time + .12f, minOf(4f, it.depth + .22f), it.lane * (it.depth + .22f) / it.depth) }
                Walker(who, true, path + Spot(at, 1f, lead.path.last().lane), full, trick = trick)
            }

            Trick.BACK -> {
                val run = space + .15f
                val at = maxOf(soon, 2.9f + run)
                val takes = at - run - .65f
                Walker(
                    who,
                    true,
                    listOf(
                        Spot(.2f, 4f, lane),
                        Spot(.2f + takes * .5f, 2.3f, lane),
                        Spot(.2f + takes * .65f, 2.3f, lane),
                        Spot(.2f + takes, 3.6f, lane),
                        Spot(at - run, 3.6f, lane),
                        Spot(at, 1f, -lane),
                    ),
                    turning(at - run - .4f, Look.FULL),
                    trick = trick,
                )
            }

            Trick.CHASE, Trick.WAITS, Trick.GAP -> {
                error("$trick has floors of its own")
            }
        }
    }

    /** The sides where nothing is broken and nobody comes out of a door */
    private fun free(
        walkers: List<Walker>,
        hall: Hall,
    ): List<Int> = listOf(-1, 1).filter { side -> side != hall.side && walkers.none { it.side == side } }

    /** Drops out of the ceiling, bursts through what is left of a door, or climbs out of the floor */
    private fun through(
        who: Tenant,
        at: Float,
        space: Float,
        hall: Hall,
    ): Walker {
        val from = at - space - OUT * .9f
        val lane = between(-.3f, .3f)
        val path =
            when (hall.broken) {
                Way.CEILING -> {
                    listOf(Spot(from, 1.7f, lane), Spot(from + OUT, 1.7f, lane), Spot(at, 1f, between(-.3f, .3f)))
                }

                Way.FLOOR -> {
                    listOf(
                        Spot(from, 1.8f, hall.side * .55f),
                        Spot(from + OUT, 1.8f, hall.side * .55f),
                        Spot(from + OUT + .3f, 1.7f, hall.side * -.05f),
                        Spot(at, 1f, lane),
                    )
                }

                else -> {
                    listOf(
                        Spot(from, DOOR, hall.side * .95f),
                        Spot(from + OUT, DOOR - .1f, hall.side * .6f),
                        Spot(at, 1f, hall.side * abs(lane)),
                    )
                }
            }
        return Walker(who, true, path, listOf(0f to Look.FULL), way = hall.broken)
    }

    /** Down the hallway, seldom straight down the middle (Ben: "they can vary"). Some dawdle and then hurry, some slow down, and some stop for a moment. */
    private fun hallway(
        who: Tenant,
        start: Float,
        at: Float,
        looks: List<Pair<Float, Look>> = listOf(0f to Look.HUMAN),
        waits: Boolean = true,
    ): Walker {
        val from = between(-.6f, .6f)
        val to = between(-.4f, .4f)
        val drift = if (random.nextInt(3) == 0) -from else (from + to) / 2
        val takes = at - start
        val half =
            if (waits && random.nextInt(4) == 0) {
                val depth = between(1.9f, 2.6f)
                listOf(Spot(start + takes * .45f, depth, drift), Spot(start + takes * between(.58f, .66f), depth, drift))
            } else {
                listOf(Spot(start + takes * between(.35f, .65f), 2.5f, drift))
            }
        return Walker(who, looks.any { it.second != Look.HUMAN }, listOf(Spot(start, 4f, from)) + half + Spot(at, 1f, to), looks)
    }

    private fun sideDoor(
        who: Tenant,
        at: Float,
        takes: Float,
        hall: Hall,
        looks: List<Pair<Float, Look>> = listOf(0f to Look.HUMAN),
    ): Walker {
        // Never the side where the door or the floor is broken
        val side =
            if (hall.side != 0) {
                -hall.side
            } else if (random.nextBoolean()) {
                1
            } else {
                -1
            }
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
        shut: Float,
        /** Until the one in front is in */
        before: Look,
    ): Walker {
        val beside = if (random.nextBoolean()) .16f else -.16f
        val path = lead.path.map { Spot(it.time + .12f, minOf(4f, it.depth + .3f), it.lane * (it.depth + .3f) / it.depth + beside) }
        return Walker(
            who,
            true,
            path + Spot(at - shut - .1f, 1.22f, path.last().lane) + Spot(at, 1f, path.last().lane * .6f),
            listOf(0f to before, lead.arrives to Look.FULL),
        )
    }

    /** Turns at the last moment. Sometimes its face slips for a blink long before that. */
    private fun late(
        from: Float,
        into: Look,
    ): List<Pair<Float, Look>> {
        val turns = turning(from, into)
        val slip = from - between(.6f, 1.3f)
        if (slip < .8f || random.nextInt(4) != 0) return turns
        return listOf(0f to Look.HUMAN, slip to Look.FACE, slip + SLIP to Look.HUMAN) + turns.drop(1)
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

        /** Where the ride that doesn't end begins */
        const val HIGHEST = 999

        /** It moves on to another building after this many floors */
        const val BATCH = 5

        /** How far away the side doors are */
        const val DOOR = 1.74f

        /** Seconds it takes to get out of the ceiling, a door or the floor */
        const val OUT = .5f

        /** Seconds between pressing OK and the doors being shut */
        const val SHUT = .45f

        /** The same on a floor where they stick */
        const val STICKY = .95f

        /** How long the lights are off when they blink */
        const val BLINK = .32f

        /** Where something to hide in stands */
        const val PROP = 1.8f
        const val PROP_LANE = .76f

        /** The first stops are plain ones */
        private const val CALM = 3

        /** Out of 100 monsters that don't come through something broken, this many do something nobody expects */
        private const val TRICKS = 38

        /** Out of 100 on a floor with people, this many run after somebody */
        private const val CHASES = 22

        /** Seconds somebody who trips is down */
        private const val FELL = .8f

        /** When a lamp goes out, and how far away the dark begins then. The one over the doors stays on. */
        val LAMPS = listOf(.9f to 2.95f, 1.9f to 2.06f, 2.9f to 1.5f)

        private val FROM_THE_START = listOf(0f to Look.FULL)

        /** Out of 100 of the others, this many look wrong from the first moment */
        private const val EARLY = 6

        /** Seconds a face slips */
        private const val SLIP = .22f

        private val HUMAN_FIRST = setOf(Trick.TWIN, Trick.BACK)

        /** How much sooner the ones who work here have their turn */
        private const val STAFF = .4f

        private val RESIDENTS = Tenant.entries.filter { it <= Tenant.SINGER }
    }
}

/** An arm between the doors. Every press pushes it out a bit, and it pushes too. */
internal class Arm(
    /** 1 = pushed out, 0 = the doors are open */
    var power: Float = .45f,
) {
    var time = 0f
        private set
    private var pushedAt = -9f

    val out: Boolean get() = power >= 1f
    val inside: Boolean get() = power <= 0f

    fun press() {
        if (out || inside) return
        power += .2f
        pushedAt = time
    }

    fun tick(seconds: Float) {
        if (out || inside) return
        time += seconds
        power -= .4f * seconds
    }

    val doors: Float
        get() = if (out) 1f else .76f + .16f * maxOf(0f, power) + .03f * maxOf(0f, 1f - (time - pushedAt) / .15f)
}

/**
 * The big one at the bottom. It is too big to get in, so it pulls at the doors the whole time. OK while all its eyes are
 * shut hits its hands and wins some of it back. Sometimes only half of them shut: that is a trick. After three hits one
 * last arm reaches in. Every wrong press lets it pull further, and so does a blink nobody used.
 */
internal class BigOne(
    private val random: Random,
) {
    var time = 0f
        private set
    var hits = 0
        private set

    /** How much of the doors is still ours. At 0 they come off. */
    var held = .8f
        private set

    /** When the doors last hit its hands, and when it last pulled at them */
    var hitAt = -9f
        private set
    var pulledAt = -9f
        private set

    /** The last one, after three hits */
    var arm: Arm? = null
        private set
    var tricks = 0
        private set
    private var trick = false
    private var blinkAt = 2.4f

    private val blinks: Float get() = if (trick) .7f else .95f - .08f * hits
    private val shut: Boolean get() = arm == null && time >= blinkAt

    val asleep: Boolean get() = shut && !trick

    /** Only half of its eyes are shut */
    val winks: Boolean get() = shut && trick
    val won: Boolean get() = arm?.out == true
    val lost: Boolean get() = held <= 0f || arm?.inside == true

    fun press() {
        if (won || lost) return
        arm?.let {
            it.press()
            return
        }
        // Nobody means to press twice within half a second
        if (time - maxOf(hitAt, pulledAt) < .5f) return
        if (asleep) {
            hits++
            held = minOf(.85f, held + .2f)
            hitAt = time
            if (hits == HITS) arm = Arm(.55f) else rest()
        } else {
            held -= .22f
            pulledAt = time
        }
    }

    fun tick(seconds: Float) {
        if (won || lost) return
        time += seconds
        arm?.let {
            if (time - hitAt > .5f) it.tick(seconds)
            return
        }
        held -= .045f * seconds
        if (time >= blinkAt + blinks) {
            if (!trick) {
                held -= .12f
                pulledAt = time
            }
            rest()
        }
    }

    private fun rest() {
        // Never two tricks in a row, and at least one before the last hit
        trick = !trick && hits > 0 && (random.nextFloat() < .45f || (hits == HITS - 1 && tricks == 0))
        if (trick) tricks++
        blinkAt = time + .8f + random.nextFloat() * 1.2f
    }

    /** How far the doors are shut */
    val doors: Float
        get() {
            val slam = (1f - (time - hitAt) / .45f).coerceIn(0f, 1f)
            return if (won) 1f else arm?.doors ?: (.36f * held + .3f * slam).coerceIn(0f, 1f)
        }

    private companion object {
        const val HITS = 3
    }
}

/** One player rides down, floor by floor. OK shuts the doors, and one monster inside ends it. */
internal class RideGame(
    private val random: Random = Random.Default,
    building: Building = Building.APARTMENTS,
    val kind: RideKind = RideKind.WHOLE,
    /** The floors of today's ride */
    given: List<Stop>? = null,
) {
    enum class Step {
        RIDING,
        HALL,

        /** The doors caught an arm */
        ARM,
        BIG,
        SHUT,
        OVER,
    }

    private val ahead = Building.entries.shuffled(random).toMutableList()
    private val all: MutableList<Stop> =
        when {
            given != null -> given.toMutableList()
            kind == RideKind.ENDLESS -> RidePlan(random, ahead.removeAt(0)).more(RidePlan.HIGHEST, 0).toMutableList()
            else -> RidePlan(random, building).stops(STOPS).let { it + Stop(1, it.last().hall, emptyList(), big = true) }.toMutableList()
        }
    val stops: List<Stop> get() = all
    var number = 0
        private set
    var step = Step.RIDING
        private set
    val stop: Stop get() = all[number]
    val building: Building get() = Building.entries.first { stop.hall in it.halls }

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
    var big: BigOne? = null
        private set
    val caught: Boolean get() = big?.lost == true

    /** Between the doors at this stop, and whose it is */
    var arm: Arm? = null
        private set
    var reaches: Walker? = null
        private set

    /** How many seconds the doors were ahead of a monster here, if it was really close, and whether somebody just made it */
    var hair: Float? = null
        private set
    var squeezed = false
        private set

    /** Close calls on this ride, and the closest one: how many seconds, and on which floor */
    var calls = 0
        private set
    var closest: Pair<Float, Int>? = null
        private set

    /** Everything slows down while it is really close */
    val slow: Boolean
        get() {
            val shut = shutAt ?: return false
            return step == Step.HALL && shut - time < .24f &&
                stop.walkers.any {
                    it.arrives > (if (it.monster) shut else shut - SQUEEZE) &&
                        it.arrives <= (if (it.monster) shut + HAIR else shut)
                }
        }

    /** Everybody in the elevator who is good for something */
    private val with = linkedMapOf<Helper, Tenant>()
    val helpers: Map<Helper, Tenant> get() = with
    private var ran = false

    /** Who began to help at this stop, and who was fetched back */
    var joined: Tenant? = null
        private set
    var fetched: Pair<Tenant, Tenant>? = null
        private set

    /** Whose pictures go on the wall in the lobby */
    val wall = mutableSetOf<String>()

    val last: Boolean get() = kind != RideKind.ENDLESS && number == all.lastIndex

    /** Seconds the doors need */
    private val shut: Float get() = stop.shut * if (Helper.DOORS in with) OILED else 1f
    private var took = RidePlan.SHUT

    /** 0 = wide open, 1 = shut */
    val doors: Float get() =
        big?.doors ?: arm?.takeIf { monster == null }?.doors
            ?: shutAt?.let { (1 - (it - time) / took).coerceIn(0f, 1f) }
            ?: 0f

    fun open() {
        if (step != Step.RIDING) return
        time = 0f
        shutAt = null
        aboard = 0
        left = 0
        joined = null
        fetched = null
        arm = null
        reaches = null
        hair = null
        squeezed = false
        big = if (stop.big) BigOne(random) else null
        step = if (stop.big) Step.BIG else Step.HALL
    }

    /** OK. A second press changes nothing, unless there is an arm in the doors. Between two floors they don't work right away. */
    fun press() {
        if (step == Step.BIG) big?.press()
        if (step == Step.ARM) arm?.press()
        if (step == Step.HALL && shutAt == null && time >= stop.works) {
            took = shut
            shutAt = time + took
        }
    }

    /** True when something changed: somebody got in, the doors work again or the stop is over */
    fun tick(seconds: Float): Boolean {
        big?.takeIf { step == Step.BIG }?.let { return hold(it, seconds) }
        arm?.takeIf { step == Step.ARM }?.let { return push(it, seconds) }
        if (step != Step.HALL) return false
        val before = time
        time += seconds
        val open = minOf(time, shutAt ?: time)
        val inside = stop.walkers.filter { it.arrives > before && it.arrives <= open }
        val people = inside.filter { !it.monster }.map { it.who }
        aboard += people.size
        saved += people.size
        people.forEach { board(it) }
        monster = inside.firstOrNull { it.monster }
        val late = monster
        // A moment too late: the doors catch its arm
        if (late != null && shutAt != null) {
            reaches = late
            monster = null
            arm = Arm()
            step = Step.ARM
            time = late.arrives
            shutAt = time - .001f
            return true
        }
        val done = monster != null || shutAt?.let { time >= it } == true
        if (done) finish()
        return done || people.isNotEmpty() || (before < stop.works && time >= stop.works)
    }

    private fun push(
        arm: Arm,
        seconds: Float,
    ): Boolean {
        time += seconds
        arm.tick(seconds)
        if (arm.inside) monster = reaches
        if (arm.inside || arm.out) finish()
        return arm.inside || arm.out
    }

    private fun hold(
        big: BigOne,
        seconds: Float,
    ): Boolean {
        time += seconds
        val hits = big.hits
        val held = big.pulledAt
        big.tick(seconds)
        if (big.won || big.lost) {
            if (big.won) wall += "big_$building".lowercase()
            step = Step.SHUT
        }
        return big.won || big.lost || hits != big.hits || held != big.pulledAt
    }

    private fun board(who: Tenant) {
        wall += who.name.lowercase()
        val help = who.helps ?: return
        if (help in with || (help == Helper.BACK && ran)) return
        with[help] = who
        joined = who
    }

    private fun finish() {
        left = stop.people - aboard
        step = Step.SHUT
        if (monster != null) return
        val shut = shutAt ?: time
        hair =
            stop.walkers
                .filter { it.monster && it !== reaches && it.shows <= shut }
                .map { it.arrives - shut }
                .filter { it <= HAIR }
                .minOrNull()
        hair?.let { if (it < (closest?.first ?: 9f)) closest = it to stop.floor }
        squeezed = stop.walkers.any { !it.monster && it.arrives <= shut && it.arrives > shut - SQUEEZE }
        if (hair != null || reaches != null || squeezed) calls++
        // Not the ones that never came close
        stop.walkers.filter { it.monster && it.shows <= time }.forEach {
            wall += if (it.trick == Trick.LOW) "crawler" else "${it.who.name}_face".lowercase()
        }
        val runner = with[Helper.BACK]
        if (left > 0 && runner != null) {
            val lost = stop.walkers.last { !it.monster && it.arrives > (shutAt ?: 0f) }.who
            with.remove(Helper.BACK)
            ran = true
            left--
            saved++
            board(lost)
            fetched = runner to lost
        }
    }

    fun next() {
        if (step != Step.SHUT) return
        if (monster != null || caught || last) {
            step = Step.OVER
            return
        }
        if (number == all.lastIndex) {
            // Every building comes by before one comes back
            if (ahead.isEmpty()) ahead += Building.entries.shuffled(random).sortedBy { it == building }
            all += RidePlan(random, ahead.removeAt(0)).more(stop.floor - 1, all.count { !it.big })
        }
        number++
        big = null
        step = Step.RIDING
    }

    companion object {
        const val PEOPLE = 22

        /** About four minutes, and then the big one */
        const val STOPS = 20

        /** Seconds: a monster this much too late was really close, and so was somebody who got in this long before the end */
        private const val HAIR = .35f
        private const val SQUEEZE = .25f

        /** How long oiled doors take, next to plain ones */
        private const val OILED = .7f
    }
}
