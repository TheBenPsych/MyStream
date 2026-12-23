package com.github.damontecres.wholphin.ui.components.reef

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * The animals that swim by themselves. [file] is the name of the shape and the skin.
 * [speed] is in body lengths a second; then how the body waves and how the wings beat.
 */
enum class ReefKind(
    val file: String,
    val speed: Float,
    val waveSize: Float = 0f,
    val waves: Float = 1f,
    val waveBeats: Float = 0f,
    val wingReach: Float = .015f,
    val wingBeats: Float = 0f,
    val wingCurl: Float = 1f,
    val wingLift: Float = 0f,
    /** How deep the skin's small shapes look */
    val bump: Float = 2f,
) {
    WHALE_SHARK("whaleshark", .088f, .085f, 4.2f, .20f, bump = 1.5f),
    SHARK("shark", .30f, .10f, 5.4f, .55f, bump = 1.4f),
    HAMMERHEAD("hammer", .26f, .11f, 5.2f, .50f, bump = 1.4f),
    SAWFISH("sawfish", .16f, .10f, 5.4f, .42f, bump = 1.4f),
    MANTA("manta", .24f, wingReach = .30f, wingBeats = .22f, wingCurl = 1.5f, wingLift = .02f, bump = 1.3f),
    TURTLE("turtle", .22f, wingReach = .26f, wingBeats = .30f, wingCurl = 1.1f, wingLift = -.02f, bump = 1.6f),
    COWNOSE("cownose", .42f, wingReach = .24f, wingBeats = .48f, wingCurl = 1.4f, wingLift = .02f, bump = 1.3f),
    EAGLE_RAY("eagle", .30f, wingReach = .30f, wingBeats = .34f, wingCurl = 1.5f, wingLift = .02f, bump = 1.3f),
    GROUPER("grouper", .10f, .05f, 5f, .32f),
    NAPOLEON("napoleon", .15f, .045f, 5f, .40f),
    ANGELFISH("angel", .30f, .045f, 5.4f, .75f),

    /** The sucker fish that ride along on the whale sharks */
    REMORA("remora", 0f, .07f, 6f, 1.1f),
    ;

    val winged get() = wingBeats > 0f
}

/** The fish that swim in schools */
enum class ReefSchoolKind(
    val file: String,
) {
    GOLDEN("golden"),
    SPADEFISH("spade"),
    JACK("jack"),
    BARRACUDA("barra"),
    SNAPPER("snapper"),
    ANTHIAS("anthias"),
    CHROMIS("chromis"),
    TANG("tang"),
}

/** One big animal. Metres: x to the right, y up from the gallery floor, z into the tank */
class ReefAnimal(
    val kind: ReefKind,
    val length: Float,
    val lane: Float,
    val high: Float,
    way: Int,
    internal val rest: Float,
    internal val slowness: Float = 1f,
    internal val host: ReefAnimal? = null,
    internal val seat: FloatArray = NO_SEAT,
) {
    /** 1 = swims to the right, -1 = to the left. Only changes far outside the picture */
    var way = way
        internal set
    var x = 0f
        internal set
    var y = high
        internal set
    var z = lane
        internal set
    var yaw = 0f
        internal set
    var climb = 0f
        internal set
    var roll = 0f
        internal set

    /** Away from the window for now */
    val away get() = pause > 0f

    /** Where the body and the wings are in their beat */
    var beat = 0f
        internal set
    var wing = 0f
        internal set
    internal var pause = 0f
    internal var depth = lane
    internal var height = high
    internal var slant = 0f
    internal var bend = .5f
    internal var wobble = 0f

    /** The lane curves a little, so works out where the animal is and which way it looks */
    internal fun place(time: Double) {
        val on = host
        if (on != null) {
            way = on.way
            pause = on.pause
            val along = seat[0] * on.length
            x = on.x + on.way * along * cos(on.yaw)
            y = on.y + seat[1] * on.length + along * sin(on.climb) + .03f * sin(wobble + time * .4).toFloat()
            z = on.z + seat[2] * on.length + .05f * sin(wobble + time * 1.4).toFloat() + along * sin(on.yaw)
            yaw = on.yaw
            climb = on.climb
            // The ones underneath hang upside down
            roll = if (seat[1] > 0f) 0f else 3.14f
            return
        }
        val half = depth / ReefTank.WIDE
        val across = x / half
        // Never through the window
        z = max(NEAREST, depth + slant * x * .55f + (bend - .5f) * across * across * 2.2f)
        yaw = atan((slant * .55f + (bend - .5f) * 4.4f * across / half) * way)
        y = height + sin(x * .22f + wobble) * .35f
        climb = cos(x * .22f + wobble) * .077f * way + if (kind.winged) .05f * sin(wing + 2f) else 0f
        roll = if (kind.winged) .34f * sin(x * .16f + wobble) - .16f else .05f * sin(x * .16f + wobble)
    }

    private companion object {
        val NO_SEAT = FloatArray(3)
        const val NEAREST = 10.6f
    }
}

/** A school. The painter gets the place of every fish in two lists of four numbers per fish */
class ReefSchool internal constructor(
    val kind: ReefSchoolKind,
    val count: Int,
    val size: Float,
    val z: Float,
    private val high: Float,
    private val spreadX: Float,
    private val spreadY: Float,
    private val spreadZ: Float,
    way: Int,
    start: Float,
    private val speed: Float,
    /** Small fish over the coral drift about, but never leave */
    private val home: Boolean,
    random: Random,
) {
    var way = way
        private set
    var x = start * z / ReefTank.WIDE
        private set
    private val homeX = x
    var y = high
        private set
    private val phase = random.nextFloat() * 6f
    private val spot = FloatArray(count * 8)

    /** x, y, z, size for every fish */
    val places = FloatArray(MOST * 4)

    /** Way, turn, climb and tail beat for every fish */
    val moves = FloatArray(MOST * 4)

    init {
        val near = Array(count) { FloatArray(3) }
        for (p in near) {
            do {
                for (i in 0..2) p[i] = random.nextFloat() * 2 - 1
            } while (p[0] * p[0] + p[1] * p[1] + p[2] * p[2] > 1f)
        }
        // Near ones first: what they cover doesn't have to be drawn
        near.sortBy { it[2] }
        for (i in 0 until count) {
            val o = i * 8
            spot[o] = near[i][0] * spreadX
            spot[o + 1] = near[i][1] * spreadY
            spot[o + 2] = near[i][2] * spreadZ
            spot[o + 3] = size * (.82f + .36f * random.nextFloat())
            spot[o + 4] = random.nextFloat() * TURN
            spot[o + 5] = .8f + .5f * random.nextFloat()
            spot[o + 6] = random.nextFloat() * TURN
            spot[o + 7] = .16f + .2f * random.nextFloat()
        }
    }

    /** How far to the side the school reaches */
    val reach get() = spreadX + size + 1f

    /** How far down it reaches */
    val low get() = spreadY + size + .5f

    internal fun step(
        dt: Float,
        time: Double,
        random: Random,
    ) {
        if (home) {
            x = homeX + .9f * sin(time * .045 + phase).toFloat()
        } else {
            x += way * speed * dt * (1 + .2f * sin(time * .17 + phase).toFloat())
            val edge = z / ReefTank.WIDE + spreadX + 2f
            if (x * way > edge) {
                way = if (random.nextBoolean()) 1 else -1
                x = -way * edge
                y = high + (random.nextFloat() - .5f) * 2f
            }
        }
        val leaning = .12f * sin(time * .1 + phase).toFloat()
        for (i in 0 until count) {
            val s = i * 8
            val o = i * 4
            spot[s + 4] = (spot[s + 4] + dt * (7.5f + 3f * spot[s + 5]) * (.55f + speed)) % TURN
            val a = time * spot[s + 7] + spot[s + 6]
            places[o] = x + spot[s] + .35f * sin(a * 1.3).toFloat()
            places[o + 1] =
                max(-.2f, y + spot[s + 1] + .22f * sin(a).toFloat() + .3f * sin(time * .09 + spot[s] * .4).toFloat())
            places[o + 2] = z + spot[s + 2] + .3f * sin(a * .7 + 1).toFloat()
            places[o + 3] = spot[s + 3]
            moves[o] = way.toFloat()
            moves[o + 1] = .30f * sin(a * .8 + spot[s + 6]).toFloat() + leaning
            moves[o + 2] = .16f * cos(a).toFloat()
            moves[o + 3] = spot[s + 4]
        }
    }

    companion object {
        /** Most fish in one school: the graphics chip draws them all in one go */
        const val MOST = 30
        private const val TURN = 6.2831855f
    }
}

/** A jellyfish: a see-through moon jelly, or a golden sea nettle with long arms */
class ReefJelly(
    val golden: Boolean,
    val size: Float,
    val z: Float,
    private val high: Float,
    across: Float,
    internal val number: Int,
) {
    private val home = across * z / ReefTank.WIDE
    private var drift = home
    private val wobble = number * 2.3f

    /** Where the bell is in its beat */
    var beat = number * 1.7f
        private set
    var x = home
        private set
    var y = high
        private set
    var tilt = 0f
        private set

    internal fun step(
        dt: Float,
        time: Double,
    ) {
        val pulse = .8f + .06f * (number % 5) + if (golden) -.12f else .1f
        beat = (beat + dt * pulse * 1.9f) % 6.2831855f
        drift += dt * .035f * sin(wobble + time * .05).toFloat()
        // Never too far from where it belongs, however long the screensaver runs
        drift += (home - drift) * dt * .002f
        x = drift + .25f * sin(time * .04 + wobble * 2).toFloat()
        y = high + .55f * sin(time * .055 + wobble).toFloat() + .035f * sin(beat - .8f)
        tilt = .28f * sin(time * .06 + wobble * 3).toFloat()
    }
}

/**
 * The big aquarium: who swims where, and who comes to look ([crowd]). It only knows about places and
 * time; [ReefPainter] draws it. Fish always swim to one side and never turn around in the picture.
 */
class ReefTank(
    frames: List<ReefFrame>,
    moves: Map<ReefMoveKind, List<ReefMove>>,
    private val random: Random = Random.Default,
) {
    var time = 0.0
        private set

    /** What this TV gets to see: how many fish, visitors, jellyfish, and how far into the water */
    var step = ReefStep.FULL
        set(value) {
            field = value
            crowd.most = value.visitors
            // The first ones on the list may stay, the others go and wait for their turn
            var room = value.animals
            for (a in animals) {
                if (a.host != null || a.away) continue
                if (room > 0) room-- else a.pause = a.rest * random.nextFloat()
            }
        }

    val crowd = ReefCrowd(random, frames, moves)

    val animals: List<ReefAnimal>
    val schools: List<ReefSchool>
    val jellies: List<ReefJelly>
    private val sights: List<ReefSight>

    init {
        val big =
            CAST.map {
                ReefAnimal(it.kind, it.length, it.lane, it.high, it.way, it.rest, it.slowness).apply {
                    beat = random.nextFloat() * 6f
                    wing = random.nextFloat() * 6f
                    wobble = random.nextFloat() * 6f
                    slant = it.slant
                    x = it.start * lane / WIDE
                }
            }
        val riders =
            big.filter { it.kind == ReefKind.WHALE_SHARK }.flatMapIndexed { i, whale ->
                SEATS.take(3 - i).map { seat ->
                    ReefAnimal(ReefKind.REMORA, .62f, whale.lane, whale.high, whale.way, 0f, host = whale, seat = seat).apply {
                        beat = random.nextFloat() * 6f
                        wobble = random.nextFloat() * 6f
                    }
                }
            }
        // Whale sharks first, so their riders know where to be
        animals = big + riders
        schools = schools(random)
        jellies = JELLIES.mapIndexed { i, j -> ReefJelly(j[0] > 0f, j[1], j[2], j[3], j[4], i) }.sortedByDescending { it.z }
        sights = List(animals.size + schools.size) { ReefSight() }
        step(0f)
    }

    /** How many fish of this school to draw. The far ones are the first that a slow TV leaves out */
    fun shown(school: ReefSchool) = if (school.z > step.far) 0 else (school.count * step.fish + 99) / 100

    /** The near ones come first, so a slow TV keeps those */
    fun shown(jelly: ReefJelly) = jelly.number < step.jellies

    fun step(seconds: Float) {
        val dt = seconds.coerceIn(0f, .1f)
        time += dt
        for (a in animals) swim(a, dt)
        for (s in schools) s.step(dt, time, random)
        for (j in jellies) j.step(dt, time)
        for (i in animals.indices) {
            val a = animals[i]
            sights[i].set(a.x, a.y, a.z, if (a.host == null && !a.away) a.length else 0f)
        }
        for (i in schools.indices) {
            val s = schools[i]
            sights[animals.size + i].set(s.x, s.y, s.z, if (shown(s) > 0) SCHOOL_SIGHT else 0f)
        }
        crowd.step(dt, time, sights)
    }

    private fun swim(
        a: ReefAnimal,
        dt: Float,
    ) {
        val kind = a.kind
        if (a.host == null) {
            if (a.pause > 0f) {
                a.pause -= dt
                if (a.pause <= 0f) {
                    if (room(a)) {
                        comeBack(a)
                    } else {
                        a.pause = 1f + random.nextFloat() * 3f
                    }
                }
            } else {
                a.x += a.way * kind.speed * a.length * a.slowness * dt
                if (a.x * a.way > outside(a) + .2f) a.pause = restFor(a)
            }
        }
        a.beat = (a.beat + dt * kind.waveBeats * TURN * (1 + .12f * sin(time * .2 + a.wobble).toFloat())) % TURN
        a.wing = (a.wing + dt * kind.wingBeats * TURN * (1 + .25f * sin(time * .13 + a.wobble).toFloat())) % TURN
        a.place(time)
    }

    /** A whale shark may always come in: there should be one to see at any time */
    private fun room(a: ReefAnimal) =
        (a.kind == ReefKind.WHALE_SHARK && a.lane < NEAR_WHALE) || animals.count { it.host == null && !it.away } < step.animals

    /** How long an animal stays out of sight. Another whale shark follows at once if none is left in front */
    private fun restFor(a: ReefAnimal): Float {
        val alone =
            a.kind == ReefKind.WHALE_SHARK &&
                animals.none { it !== a && it.kind == a.kind && it.lane < NEAR_WHALE && !it.away && it.x * it.way < 0f }
        return if (alone) .1f else a.rest * (.5f + random.nextFloat())
    }

    /** Far enough to the side that not even its tail is in the picture */
    private fun outside(a: ReefAnimal) = max(a.z, a.depth) / WIDE + a.length * .66f + 1f

    /** A new way through the tank, starting outside the picture */
    private fun comeBack(a: ReefAnimal) {
        a.depth = a.lane + (random.nextFloat() - .5f) * 1.4f
        a.height = a.high + (random.nextFloat() - .5f) * if (a.high > 2.5f) 2.2f else .5f
        a.bend = random.nextFloat()
        a.way = if (random.nextBoolean()) 1 else -1
        a.slant = (random.nextFloat() - .5f) * .5f
        a.pause = 0f
        // Its lane curves, so how far it has to be to the side depends on where it is
        a.z = a.depth
        repeat(6) {
            a.x = -a.way * outside(a)
            a.place(time)
        }
    }

    private class Role(
        val kind: ReefKind,
        val length: Float,
        val lane: Float,
        val high: Float,
        val way: Int,
        val start: Float,
        val slant: Float,
        val rest: Float,
        val slowness: Float = 1f,
    )

    companion object {
        /** How wide the picture is: at distance z you see from -z / WIDE to z / WIDE metres */
        const val WIDE = 1.25f

        /** How high your eyes are above the gallery floor, and where the horizon sits on the screen (-1..1) */
        const val EYE = 2f
        const val HORIZON = -.45f

        private const val TURN = 6.2831855f

        /** Whale sharks nearer than this are the ones you come for */
        private const val NEAR_WHALE = 25f

        /** A school draws the eye like an animal of this length */
        private const val SCHOOL_SIGHT = 1.6f

        /** True when no part of something this [size] at [x], [z] can be in the picture */
        fun outOfSight(
            x: Float,
            z: Float,
            size: Float,
        ) = abs(x) > z / WIDE + size + .6f

        /** The most important ones first: a slow TV starts with those */
        private val CAST =
            listOf(
                Role(ReefKind.WHALE_SHARK, 8.8f, 15.4f, 7.6f, -1, .50f, -.26f, 4f),
                Role(ReefKind.MANTA, 2.3f, 21.0f, 9.6f, 1, -.40f, -.12f, 26f),
                Role(ReefKind.TURTLE, 1.35f, 12.7f, 4.4f, 1, -.62f, .06f, 14f),
                Role(ReefKind.SHARK, 2.6f, 17.0f, 1.9f, 1, -.75f, -.10f, 18f),
                Role(ReefKind.EAGLE_RAY, 1.25f, 14.6f, 3.2f, -1, 1.30f, .08f, 24f),
                Role(ReefKind.HAMMERHEAD, 3.9f, 18.2f, 5.4f, 1, -1.5f, .12f, 20f),
                Role(ReefKind.NAPOLEON, 1.8f, 14.0f, 2.4f, 1, .50f, .05f, 22f),
                Role(ReefKind.WHALE_SHARK, 8.4f, 19.6f, 3.9f, -1, .16f, .14f, 7f, slowness = .72f),
                Role(ReefKind.COWNOSE, 1.1f, 13.4f, 1.1f, -1, .84f, .08f, 20f),
                Role(ReefKind.GROUPER, 2.1f, 14.4f, .45f, -1, -.78f, .04f, 40f),
                Role(ReefKind.TURTLE, 1.2f, 16.4f, 8.8f, -1, 1.35f, -.1f, 24f),
                Role(ReefKind.SHARK, 2.3f, 25f, 6.2f, 1, .62f, .1f, 16f),
                Role(ReefKind.EAGLE_RAY, 1.15f, 15.0f, 3.9f, -1, 1.44f, .08f, 24f),
                Role(ReefKind.EAGLE_RAY, 1.2f, 15.4f, 2.9f, -1, 1.60f, .08f, 24f),
                Role(ReefKind.COWNOSE, 1.0f, 13.7f, 1.7f, -1, .98f, .08f, 20f),
                Role(ReefKind.COWNOSE, 1.1f, 14.0f, .8f, -1, 1.12f, .08f, 20f),
                Role(ReefKind.SAWFISH, 4.6f, 15.2f, .55f, 1, -1.9f, .02f, 46f),
                Role(ReefKind.ANGELFISH, .46f, 11.6f, 1.75f, 1, -.86f, .02f, 16f),
                Role(ReefKind.ANGELFISH, .42f, 11.7f, 1.95f, 1, -.90f, .02f, 16f),
                Role(ReefKind.MANTA, 2.1f, 25.0f, 8.7f, 1, -.72f, -.12f, 30f),
                Role(ReefKind.SHARK, 2.6f, 29f, 2.6f, 1, -.3f, .1f, 22f),
                Role(ReefKind.WHALE_SHARK, 8.2f, 34f, 7.4f, 1, -.95f, .1f, 26f),
            )

        /** Where the sucker fish hold on: along, up and across, in lengths of the whale shark */
        private val SEATS = listOf(floatArrayOf(-.02f, -.115f, -.02f), floatArrayOf(.10f, -.112f, .03f), floatArrayOf(-.16f, .09f, -.02f))

        /** Golden or not, size, distance, height, across (-1..1). A slow TV only gets the first few */
        private val JELLIES =
            listOf(
                floatArrayOf(0f, .30f, 12.3f, 6.6f, .56f),
                floatArrayOf(1f, .30f, 12.8f, 7.2f, -.74f),
                floatArrayOf(0f, .24f, 13.0f, 7.7f, .66f),
                floatArrayOf(1f, .24f, 13.8f, 8.4f, -.62f),
                floatArrayOf(0f, .20f, 12.0f, 5.7f, .70f),
                floatArrayOf(1f, .20f, 12.2f, 5.9f, -.86f),
                floatArrayOf(0f, .27f, 14.4f, 6.0f, .80f),
                floatArrayOf(0f, .17f, 12.6f, 8.3f, .50f),
                floatArrayOf(0f, .26f, 17f, 9.2f, .30f),
                floatArrayOf(1f, .28f, 17.5f, 9.4f, -.40f),
                floatArrayOf(0f, .22f, 18f, 8.2f, .40f),
            )

        private fun schools(random: Random): List<ReefSchool> {
            fun s(
                kind: ReefSchoolKind,
                count: Int,
                size: Float,
                z: Float,
                high: Float,
                spreadX: Float,
                spreadY: Float,
                spreadZ: Float,
                way: Int,
                start: Float,
                speed: Float,
                home: Boolean = false,
            ) = ReefSchool(kind, count, size, z, high, spreadX, spreadY, spreadZ, way, start, speed, home, random)
            return listOf(
                s(ReefSchoolKind.GOLDEN, 28, .50f, 12.0f, 5.3f, 1.7f, 1.6f, .9f, 1, -.42f, .22f),
                s(ReefSchoolKind.GOLDEN, 14, .48f, 12.2f, 5.4f, 6.5f, 3.0f, 1.2f, -1, .30f, .24f),
                s(ReefSchoolKind.SPADEFISH, 24, .48f, 12.6f, 6.9f, 2.0f, 1.0f, 1.0f, 1, -.20f, .20f),
                s(ReefSchoolKind.CHROMIS, 30, .15f, 12.9f, 1.15f, 1.4f, .6f, .6f, -1, .72f, .05f, home = true),
                s(ReefSchoolKind.ANTHIAS, 30, .15f, 13.0f, 1.05f, 1.35f, .55f, .6f, 1, -.70f, .05f, home = true),
                s(ReefSchoolKind.JACK, 26, .60f, 13.1f, 3.0f, 2.6f, .8f, .8f, -1, .40f, .40f),
                s(ReefSchoolKind.BARRACUDA, 13, 1.05f, 14.2f, 8.4f, 2.6f, .8f, .7f, 1, -.80f, .30f),
                s(ReefSchoolKind.SNAPPER, 30, .34f, 14.6f, 1.7f, 2.1f, .55f, .7f, 1, .30f, .20f),
                s(ReefSchoolKind.TANG, 14, .24f, 15.6f, 1.9f, 2.4f, .5f, .8f, 1, .64f, .07f, home = true),
                s(ReefSchoolKind.SPADEFISH, 18, .46f, 17.4f, 5.8f, 9.0f, 3.6f, .8f, -1, .1f, .18f),
                s(ReefSchoolKind.CHROMIS, 30, .19f, 18.0f, 2.0f, 2.4f, .8f, 1f, 1, -.62f, .06f, home = true),
                s(ReefSchoolKind.ANTHIAS, 30, .19f, 18.2f, 2.2f, 2.6f, .8f, 1f, -1, .60f, .06f, home = true),
                s(ReefSchoolKind.SPADEFISH, 30, .50f, 22.6f, 6.0f, 4.6f, 3.2f, 1.4f, 1, -.78f, .24f),
                s(ReefSchoolKind.JACK, 30, .60f, 23.4f, 3.2f, 5.0f, 1.4f, 1.6f, 1, .20f, .46f),
                s(ReefSchoolKind.SNAPPER, 30, .40f, 24f, 1.9f, 4f, .7f, 1.5f, 1, 0f, .22f),
                s(ReefSchoolKind.GOLDEN, 26, .52f, 24.8f, 8.6f, 5f, 1.6f, 2f, -1, .55f, .34f),
                s(ReefSchoolKind.BARRACUDA, 24, 1.1f, 27f, 9.6f, 5f, 1.2f, 2f, 1, -.2f, .30f),
                s(ReefSchoolKind.JACK, 30, .6f, 31.5f, 4.8f, 12f, 3.2f, 3f, 1, .1f, .30f),
                s(ReefSchoolKind.SPADEFISH, 30, .55f, 33f, 6.4f, 13f, 4.6f, 4f, -1, -.2f, .20f),
            )
        }
    }
}
