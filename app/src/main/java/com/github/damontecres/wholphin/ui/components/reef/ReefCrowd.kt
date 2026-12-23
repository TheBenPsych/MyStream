package com.github.damontecres.wholphin.ui.components.reef

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/** The people who can come by. The order is the order of the shapes in meshes.bin */
enum class ReefPerson {
    MAN,
    DAD,
    BIG,
    COAT,
    WOMAN,
    LADY,
    MUM,
    AFRO,
    CURVY,
    SCARF,
    GIRL,
    BOY,
    KID,
    GIRL2,
    BOY2,
    TOT,
    TEEN,
    GRAMPS,
    GRAN,
    TEACHER,
    ;

    val child get() = this in GIRL..TOT
}

/** Things they bring, and the benches. The order is the order of the shapes in meshes.bin */
enum class ReefProp { BENCH, STROLLER, CHAIR, CANE, PHONE, BALLOON }

/** What someone does while they look */
enum class ReefPose {
    LOOK,
    POINT,
    PHONE,
    PHOTO,
    POCKETS,
    HAND,
    HUG,
    REST_HEAD,
    RIDE,
    FLOOR,
    SIT,
    SIT_PHONE,
    SIT_LEAN,
    ;

    val sits get() = this in SIT..SIT_LEAN
    val holdsPhone get() = this == PHOTO || this == PHONE || this == SIT_PHONE
}

enum class ReefPartyKind { SINGLE, QUICK, PASS, COUPLE, FRIENDS, FAMILY, CLASS, FLOOR, BENCH, CHAIR }

/** A bench to sit on, with your back to the room */
class ReefBench(
    val x: Float,
    val z: Float,
) {
    internal var used = false
}

/** One visitor */
class ReefGuest internal constructor(
    val person: ReefPerson,
    /** How much bigger than their shape they are drawn */
    val tall: Float,
    /** Their own clock, so no two people move alike */
    clock: Float,
    luck: Int,
    private val frame: ReefFrame,
    moves: Map<ReefMoveKind, List<ReefMove>>,
) {
    internal var clock = clock
        private set
    internal val mind = ReefMind(this, luck)

    var x = 0f
        internal set
    var z = 9f
        internal set
    var yaw = 0f
        internal set

    val body = ReefBody(frame, moves)
    val height get() = frame.height * tall

    var pose = ReefPose.LOOK
        internal set
    var prop: ReefProp? = null
        internal set
    var rolls = false
        internal set
    var balloon = false
        internal set

    /** A child on the shoulders */
    var rider: ReefGuest? = null
        internal set

    /** 0 = stands, 1 = walks */
    var walk = 0f
        internal set

    /** Metres a second the feet have to cover, also while turning on the spot */
    internal var pace = 0f
    internal var mode = Mode.COMING
    internal var poses = LOOKING
    internal var offset = 0f
    internal var spotX = 0f
    internal var spotZ = 0f
    internal var speed = 1f
    internal var next = 0f
    internal var wait = 0f
    internal var passing = false

    // Up to two places to walk to
    internal val way = FloatArray(4)
    internal var steps = 0
    internal var at = 0

    val looking get() = mode == Mode.LOOKING
    internal val gone get() = mode == Mode.GONE
    internal val onTheWay get() = (mode == Mode.COMING || mode == Mode.LEAVING) && wait <= 0f

    internal fun tick(dt: Float) {
        clock += dt
    }

    internal fun walkTo(
        x1: Float,
        z1: Float,
    ) {
        way[0] = x1
        way[1] = z1
        steps = 1
        at = 0
    }

    internal fun thenTo(
        x2: Float,
        z2: Float,
    ) {
        way[2] = x2
        way[3] = z2
        steps = 2
    }

    internal enum class Mode { COMING, LOOKING, LEAVING, GONE }

    internal companion object {
        val LOOKING = listOf(ReefPose.LOOK)
    }
}

/** People who came together */
class ReefParty internal constructor(
    val kind: ReefPartyKind,
    val members: List<ReefGuest>,
    val width: Float,
    internal val stay: Float,
    internal val bench: ReefBench?,
    val x: Float,
    internal val side: Int,
) {
    internal var age = 0f
    var leaving = false
        internal set
}

/**
 * The visitors in front of the window. Families, couples, friends, a school class now and then: each
 * party comes in, finds a free place, looks for a while and leaves together. There are quiet and busy
 * spells, and the middle of the window fills up last.
 */
class ReefCrowd internal constructor(
    private val random: Random,
    private val frames: List<ReefFrame>,
    private val moves: Map<ReefMoveKind, List<ReefMove>>,
) {
    val benches = listOf(ReefBench(-3.35f, 6.62f), ReefBench(3.65f, 6.62f))
    private val here = ArrayList<ReefGuest>()
    private val together = ArrayList<ReefParty>()
    val guests: List<ReefGuest> get() = here
    val parties: List<ReefParty> get() = together

    /**
     * At most this many people, not counting those who walk past. Fewer for a TV that can't keep up; then those
     * who are too many leave, one party at a time.
     */
    internal var most = MOST
        set(value) {
            field = value
            // Nobody has seen them yet
            while (time == 0.0 && here.size > value && together.size > 1) {
                val p = together.removeAt(together.lastIndex)
                p.bench?.used = false
                here.removeAll(p.members)
            }
        }

    private var time = 0.0
    private var soon = 5f
    private var lastClass = -40.0
    private var lastPoint = -9.0
    private val lately = ArrayDeque<ReefPerson>()
    private val families = IntArray(2) { -1 }

    init {
        val first = listOf(ReefPartyKind.FAMILY, ReefPartyKind.COUPLE, ReefPartyKind.BENCH, ReefPartyKind.SINGLE, ReefPartyKind.FLOOR)
        // Someone is already there when the screensaver starts, and they don't all leave at once
        first.forEachIndexed { i, kind -> party(kind, already = true, stay = 35f + i * 22f) }
    }

    /** [sights] = what there is to look at in the tank */
    internal fun step(
        dt: Float,
        now: Double,
        sights: List<ReefSight>,
    ) {
        time = now
        direct(dt)
        for (i in here.indices) {
            val g = here[i]
            move(g, dt)
            g.mind.step(sights, dt)
            g.body.follow(g, dt)
            g.rider?.let {
                it.tick(dt)
                it.mind.ride(g)
                it.body.follow(it, dt)
            }
        }
    }

    /** Who comes and who goes */
    private fun direct(dt: Float) {
        val crowded = here.size > most + PASSING && together.none { it.leaving }
        for (i in together.indices) {
            val p = together[i]
            if (p.leaving || p.kind == ReefPartyKind.PASS) continue
            if (p.members.any { !it.looking }) continue
            p.age += dt
            if (p.age > p.stay || crowded) leave(p)
        }
        if (here.any { it.gone }) {
            here.removeAll { it.gone }
            together.removeAll { p -> p.members.all { it.gone } }
        }
        soon -= dt
        if (soon > 0f) return
        soon = 3f + r() * 6f
        val count = here.size
        val busy = (9 + 6 * sin(time * .0135 + .6) + 2.5 * sin(time * .041)).toFloat() * most / MOST
        if (most >= ENOUGH_FOR_CLASS && time - lastClass > 210 && count < most * .55f) {
            if (party(ReefPartyKind.CLASS)) {
                lastClass = time
                soon = 14f
                return
            }
        }
        if (count < most && r() < .22f) {
            party(if (r() < .6f) ReefPartyKind.PASS else ReefPartyKind.QUICK)
        } else if (count < busy) {
            party(USUAL[random.nextInt(USUAL.size)])
        }
    }

    private fun leave(p: ReefParty) {
        p.leaving = true
        p.bench?.used = false
        val out = if (r() < .6f) -p.side else p.side
        for (g in p.members) {
            g.mode = ReefGuest.Mode.LEAVING
            // Getting up comes first
            val up =
                if (g.pose == ReefPose.FLOOR) {
                    2.2f
                } else if (g.pose.sits && !g.rolls) {
                    1.7f
                } else {
                    0f
                }
            g.wait = abs(g.offset) * .25f + r() * .8f + up
            val z = if (p.bench != null) BENCH_LANE else 8.14f + .10f * r()
            g.walkTo(g.x + out * .35f, z)
            g.thenTo(out * (edge(z) + 1f), z)
        }
    }

    private fun move(
        g: ReefGuest,
        dt: Float,
    ) {
        g.tick(dt)
        g.pace = 0f
        if (g.looking) {
            g.walk = max(0f, g.walk - dt * 4f)
            // The body turns along with the eyes, but only a little and not all the time
            val to = if (g.pose.sits || g.rolls || !g.mind.sees) 0f else g.mind.eyeRoom.coerceIn(-1f, 1f) * .26f
            if (abs(to - g.yaw) > .10f || g.walk > 0f) turn(g, to, dt * if (abs(g.yaw) > .5f) 3f else .9f)
            g.next -= dt
            if (g.next < 0f) {
                g.next = 7f + r() * 18f
                pose(g, g.poses[random.nextInt(g.poses.size)])
            }
            return
        }
        if (g.gone) return
        if (g.wait > 0f) {
            g.wait -= dt
            g.pose = ReefPose.LOOK
            return
        }
        val dx = g.way[g.at * 2] - g.x
        val dz = g.way[g.at * 2 + 1] - g.z
        val far = hypot(dx, dz)
        val before = g.yaw
        val off = turn(g, atan2(dx, dz), dt * 4.2f)
        if (dt > 0f) g.pace = abs(g.yaw - before) / dt * .16f
        if (off < 1.15f) {
            val go = min(far, g.speed * min(1f, .35f + g.walk) * min(1f, .4f + far * 2f) * dt)
            if (far > 1e-4f) {
                // They walk where they look, and only drift into place at the end
                val ahead = ((far - .25f) / .35f).coerceIn(0f, 1f)
                g.x += (dx / far * (1 - ahead) + sin(g.yaw) * ahead) * go
                g.z += (dz / far * (1 - ahead) + cos(g.yaw) * ahead) * go
                if (dt > 0f) g.pace = max(g.pace, go / dt)
            }
            g.walk = min(1f, g.walk + dt * 2.5f)
        } else {
            g.walk = max(0f, g.walk - dt * 3f)
        }
        // Around a corner on the way they don't have to be exact
        if (far >= if (g.at < g.steps - 1) .22f else .05f) return
        g.at++
        if (g.at < g.steps) return
        if (g.mode == ReefGuest.Mode.LEAVING || g.passing) {
            g.mode = ReefGuest.Mode.GONE
        } else {
            g.mode = ReefGuest.Mode.LOOKING
            pose(g, g.poses[0])
            g.next = 5f + r() * 12f
        }
    }

    /** Raised hands look odd when many people do it, so at most one points and one has a phone out */
    private fun pose(
        g: ReefGuest,
        wish: ReefPose,
    ) {
        val fine =
            when (wish) {
                ReefPose.PHOTO, ReefPose.PHONE -> here.none { it !== g && (it.pose == ReefPose.PHOTO || it.pose == ReefPose.PHONE) }
                ReefPose.POINT -> time - lastPoint > POINT_REST
                else -> true
            }
        if (fine && wish == ReefPose.POINT) lastPoint = time
        val pose = if (fine) wish else ReefPose.LOOK
        if (pose != g.pose) g.mind.acting = 0f
        g.pose = pose
    }

    private fun turn(
        g: ReefGuest,
        to: Float,
        by: Float,
    ): Float {
        var d = to - g.yaw
        d -= floor(d / (2 * PI) + .5f) * 2 * PI
        g.yaw += d * min(1f, by)
        return abs(d)
    }

    private fun r() = random.nextFloat()

    private fun someone(person: ReefPerson) =
        ReefGuest(
            person,
            (if (person.child) 1.24f else 1.12f) * (.97f + .06f * r()),
            r() * 60f,
            random.nextInt(),
            frames[person.ordinal],
            moves,
        )

    /** Someone who isn't there yet, and wasn't there a moment ago */
    private fun one(from: List<ReefPerson>): ReefGuest {
        val fresh = from.filter { p -> p !in lately && here.none { it.person == p } }
        val pick = fresh.ifEmpty { from.filter { it != lately.lastOrNull() }.ifEmpty { from } }.random(random)
        lately.addLast(pick)
        if (lately.size > 6) lately.removeFirst()
        return someone(pick)
    }

    /** A free stretch of window. The middle is taken last, so the view stays open */
    private fun free(width: Float): Float? {
        var best: Float? = null
        var least = 9f
        repeat(26) {
            val x = (r() * 2 - 1) * (6.7f - width / 2)
            val taken = together.any { it.bench == null && !it.leaving && abs(it.x - x) < (it.width + width) / 2 + .25f }
            val cost = 1.2f * exp(-x * x / 3f) + r() * .8f
            if (!taken && cost < least) {
                least = cost
                best = x
            }
        }
        return best
    }

    /** Puts a party together and sends it in. False when there is no room */
    private fun party(
        kind: ReefPartyKind,
        already: Boolean = false,
        stay: Float? = null,
    ): Boolean {
        val m = ArrayList<ReefGuest>()

        fun add(
            g: ReefGuest,
            offset: Float,
            z: Float,
            vararg poses: ReefPose,
        ): ReefGuest {
            g.offset = offset
            g.spotZ = z
            g.poses = poses.asList()
            m += g
            return g
        }

        var width = 1f
        var time = 60f + r() * 90f
        var bench: ReefBench? = null
        when (kind) {
            ReefPartyKind.SINGLE -> {
                val g = one(MEN + WOMEN + TEEN + ReefPerson.GRAMPS + ReefPerson.GRAN)
                add(g, 0f, 8.75f + r() * .4f, *ALONE[random.nextInt(ALONE.size)])
                if (g.person == ReefPerson.GRAMPS) {
                    g.prop = ReefProp.CANE
                    g.poses = ReefGuest.LOOKING
                }
                width = .9f
            }

            ReefPartyKind.QUICK -> {
                add(one(MEN + WOMEN + TEEN), 0f, 8.6f, listOf(ReefPose.PHOTO, ReefPose.POCKETS, ReefPose.LOOK).random(random))
                time = 7f + r() * 9f
                width = .8f
            }

            ReefPartyKind.PASS -> {
                repeat(if (r() < .5f) 1 else 2) {
                    add(one(MEN + WOMEN + TEEN + ReefPerson.BOY2 + ReefPerson.GIRL2), it * .75f, 8.15f + .1f * it, ReefPose.LOOK)
                }
                width = 0f
            }

            ReefPartyKind.COUPLE -> {
                val a = one(MEN)
                val b = one(PARTNERS)
                when (random.nextInt(3)) {
                    0 -> {
                        add(a, -.21f, 8.85f, ReefPose.HUG)
                        add(b, .22f, 8.90f, ReefPose.REST_HEAD)
                    }

                    1 -> {
                        add(a, -.40f, 8.85f, ReefPose.HAND, ReefPose.HAND, ReefPose.POINT)
                        add(b, .40f, 8.88f, ReefPose.HAND)
                    }

                    else -> {
                        add(a, -.27f, 8.85f, ReefPose.LOOK, ReefPose.POCKETS)
                        add(b, .27f, 8.92f, ReefPose.REST_HEAD, ReefPose.PHONE)
                    }
                }
                width = 1.5f
                time = 70f + r() * 130f
            }

            ReefPartyKind.FRIENDS -> {
                val n = if (r() < .5f) 3 else 2
                repeat(n) {
                    add(one(FRIENDS), (it - (n - 1) / 2f) * .72f, 8.75f + r() * .35f, *CHATTING[random.nextInt(CHATTING.size)])
                }
                width = n * .8f
            }

            ReefPartyKind.FAMILY -> {
                width = family(::add)
                time = 80f + r() * 120f
            }

            ReefPartyKind.CLASS -> {
                add(someone(ReefPerson.TEACHER), -3.0f, 8.75f, ReefPose.POINT, ReefPose.LOOK, ReefPose.LOOK)
                repeat(9) {
                    val z =
                        if (it % 3 == 0) {
                            9.0f
                        } else if (it % 3 == 1) {
                            8.8f
                        } else {
                            9.4f + r() * .15f
                        }
                    val poses = if (it % 3 == 0) arrayOf(ReefPose.FLOOR) else PUPILS[random.nextInt(PUPILS.size)]
                    add(someone(KIDS[(it * 2 + random.nextInt(2)) % KIDS.size]), -2.35f + it * .56f, z, *poses)
                }
                add(one(listOf(ReefPerson.MAN, ReefPerson.AFRO)), 2.75f, 8.65f, ReefPose.LOOK, ReefPose.POCKETS, ReefPose.PHOTO)
                width = 6.4f
                time = 60f + r() * 45f
            }

            ReefPartyKind.FLOOR -> {
                val two = r() < .6f
                add(
                    one(listOf(ReefPerson.TEEN, ReefPerson.AFRO, ReefPerson.WOMAN, ReefPerson.MAN)),
                    if (two) -.42f else 0f,
                    8.85f,
                    ReefPose.FLOOR,
                )
                if (two) {
                    val friend = one(listOf(ReefPerson.TEEN, ReefPerson.GIRL2, ReefPerson.COAT, ReefPerson.KID))
                    add(friend, .42f, 8.9f, ReefPose.FLOOR)
                }
                width = if (two) 1.9f else 1.1f
                time = 130f + r() * 150f
            }

            ReefPartyKind.BENCH -> {
                val seat = benches.firstOrNull { !it.used } ?: return false
                seat.used = true
                bench = seat
                when (random.nextInt(4)) {
                    0 -> {
                        add(someone(ReefPerson.GRAMPS), -.32f, seat.z, ReefPose.SIT)
                        add(someone(ReefPerson.GRAN), .30f, seat.z, ReefPose.SIT_LEAN)
                    }

                    1 -> {
                        val g = one(listOf(ReefPerson.MAN, ReefPerson.WOMAN, ReefPerson.COAT, ReefPerson.CURVY))
                        add(g, .1f, seat.z, ReefPose.SIT, ReefPose.SIT, ReefPose.SIT_PHONE)
                    }

                    2 -> {
                        add(one(MEN), -.30f, seat.z, ReefPose.SIT)
                        add(one(listOf(ReefPerson.WOMAN, ReefPerson.LADY, ReefPerson.SCARF)), .22f, seat.z, ReefPose.SIT_LEAN)
                    }

                    else -> {
                        val g = one(listOf(ReefPerson.MUM, ReefPerson.GRAN, ReefPerson.BIG))
                        add(g, -.40f, seat.z, ReefPose.SIT, ReefPose.SIT_PHONE)
                        add(someone(ReefPerson.KID), .30f, seat.z, ReefPose.SIT)
                    }
                }
                width = 0f
                time = 150f + r() * 170f
            }

            ReefPartyKind.CHAIR -> {
                val g = add(one(listOf(ReefPerson.GRAN, ReefPerson.GRAMPS, ReefPerson.TEEN)), 0f, 8.8f, ReefPose.LOOK)
                g.prop = ReefProp.CHAIR
                g.rolls = true
                val friend = one(listOf(ReefPerson.AFRO, ReefPerson.MAN, ReefPerson.WOMAN))
                add(friend, .68f, 8.75f, ReefPose.LOOK, ReefPose.POINT, ReefPose.POCKETS)
                width = 1.8f
                time = 90f + r() * 90f
            }
        }
        val x = bench?.x ?: if (width == 0f) 0f else free(width) ?: return false
        // Whoever stands on one side mostly comes in from there
        val side =
            if (abs(x) > 2f && r() < .75f) {
                sign(x).toInt()
            } else if (r() < .5f) {
                -1
            } else {
                1
            }
        val party = ReefParty(kind, m, width, stay ?: time, bench, x, side)
        if (kind == ReefPartyKind.FAMILY && r() < .4f) {
            m.firstOrNull { it.person.child && it.person != ReefPerson.TOT }?.balloon = true
        }
        for (g in m) {
            g.mind.party = party
            g.mind.chatty = kind == ReefPartyKind.FRIENDS || (kind == ReefPartyKind.COUPLE && r() < .4f)
        }
        comeIn(party, already)
        together += party
        here += m
        return true
    }

    /** One of four families, never the one that was there last. Gives back how wide they stand */
    private fun family(add: (ReefGuest, Float, Float, Array<out ReefPose>) -> ReefGuest): Float {
        var which: Int
        do which = random.nextInt(4) while (which in families)
        families[1] = families[0]
        families[0] = which

        fun p(vararg p: ReefPose) = p
        when (which) {
            0 -> {
                val dad = add(one(listOf(ReefPerson.DAD, ReefPerson.MAN, ReefPerson.BIG)), -.38f, 8.7f, p(ReefPose.LOOK))
                val small = one(listOf(ReefPerson.GIRL, ReefPerson.KID, ReefPerson.TOT)).person
                dad.rider =
                    ReefGuest(small, 1.08f, 0f, random.nextInt(), frames[small.ordinal], moves).apply {
                        pose = ReefPose.RIDE
                        mode = ReefGuest.Mode.LOOKING
                    }
                val mum = one(listOf(ReefPerson.MUM, ReefPerson.WOMAN, ReefPerson.LADY, ReefPerson.CURVY))
                add(mum, .42f, 8.8f, p(ReefPose.LOOK, ReefPose.PHOTO, ReefPose.POINT))
                add(one(KIDS), .98f, 9.3f, p(ReefPose.LOOK, ReefPose.POINT, ReefPose.LOOK))
                return 2.4f
            }

            1 -> {
                val mum = one(listOf(ReefPerson.WOMAN, ReefPerson.SCARF, ReefPerson.CURVY))
                add(mum, -.50f, 8.7f, p(ReefPose.LOOK))
                add(one(KIDS), .02f, 9.2f, p(ReefPose.POINT, ReefPose.LOOK))
                add(someone(ReefPerson.TOT), .55f, 9.42f, p(ReefPose.LOOK))
                add(one(MEN), 1.05f, 8.75f, p(ReefPose.POCKETS, ReefPose.LOOK, ReefPose.PHOTO))
                return 2.6f
            }

            2 -> {
                val mum = one(listOf(ReefPerson.MUM, ReefPerson.LADY, ReefPerson.AFRO))
                add(mum, -.45f, 8.45f, p(ReefPose.LOOK)).prop = ReefProp.STROLLER
                add(someone(ReefPerson.KID), .30f, 9.4f, p(ReefPose.LOOK, ReefPose.LOOK, ReefPose.POINT))
                add(one(listOf(ReefPerson.MAN, ReefPerson.BIG)), .85f, 8.7f, p(ReefPose.LOOK, ReefPose.POINT))
                return 2.4f
            }

            else -> {
                add(one(listOf(ReefPerson.SCARF, ReefPerson.WOMAN)), -.42f, 8.8f, p(ReefPose.HAND))
                add(someone(ReefPerson.GIRL), .18f, 8.95f, p(ReefPose.HAND, ReefPose.HAND, ReefPose.POINT))
                add(someone(ReefPerson.BOY), .85f, 9.35f, p(ReefPose.LOOK, ReefPose.POINT, ReefPose.LOOK))
                add(someone(ReefPerson.GRAN), 1.45f, 8.75f, p(ReefPose.LOOK, ReefPose.POINT))
                return 2.9f
            }
        }
    }

    private fun comeIn(
        p: ReefParty,
        already: Boolean,
    ) {
        val side = p.side
        val hurry =
            if (p.kind == ReefPartyKind.QUICK) {
                1.15f
            } else if (p.kind == ReefPartyKind.PASS) {
                1.25f
            } else {
                1f
            }
        // They walk as fast as the slowest of them
        val speed = p.members.minOf { (.62f + .30f * it.height) * if (it.person.child) 1.02f else .86f } * hurry
        p.members.forEachIndexed { i, g ->
            g.passing = p.kind == ReefPartyKind.PASS
            g.speed = speed * if (g.person.child && p.kind == ReefPartyKind.FAMILY && r() < .45f) 1.7f else 1f
            g.spotX = p.x + g.offset
            when {
                already -> {
                    g.x = g.spotX
                    g.z = g.spotZ
                    g.mode = ReefGuest.Mode.LOOKING
                    pose(g, g.poses[0])
                    g.next = 6f + r() * 14f
                    return@forEachIndexed
                }

                g.passing -> {
                    g.z = g.spotZ
                    g.x = side * (edge(g.z) + g.offset)
                    g.walkTo(-side * (edge(g.z) + 1f), g.z)
                }

                else -> {
                    val inClass = p.kind == ReefPartyKind.CLASS
                    g.z = if (p.bench != null) BENCH_LANE else LANE + if (inClass) .16f * (i % 2) else .04f * g.offset
                    val behind = if (side > 0) g.offset + p.width / 2 else p.width / 2 - g.offset
                    g.x = side * (edge(g.z) + behind * if (inClass) 1.05f else 1f)
                    g.walkTo(g.spotX + side * if (p.bench != null) .05f else .30f, g.z)
                    g.thenTo(g.spotX, g.spotZ)
                }
            }
            g.mode = ReefGuest.Mode.COMING
            g.pose = ReefPose.LOOK
            g.walk = .9f
            g.yaw = -side * 1.57f
        }
    }

    companion object {
        private const val PI = 3.1415927f

        /** Where people walk past, behind those who stand at the window and behind the benches */
        private const val LANE = 8.18f
        private const val BENCH_LANE = 7.45f

        const val MOST = 24

        /** A school class only comes when there is room for it */
        private const val ENOUGH_FOR_CLASS = 18

        /** This many too many is fine: people who walk past are gone soon */
        private const val PASSING = 3

        /** Seconds between one person pointing and the next */
        private const val POINT_REST = 22.0

        /** Just outside the picture at this distance */
        fun edge(z: Float) = z / ReefTank.WIDE + 1.3f

        private val MEN = listOf(ReefPerson.MAN, ReefPerson.DAD, ReefPerson.BIG, ReefPerson.COAT)
        private val WOMEN =
            listOf(ReefPerson.WOMAN, ReefPerson.LADY, ReefPerson.MUM, ReefPerson.AFRO, ReefPerson.CURVY, ReefPerson.SCARF)
        private val PARTNERS =
            listOf(ReefPerson.WOMAN, ReefPerson.LADY, ReefPerson.AFRO, ReefPerson.SCARF, ReefPerson.CURVY, ReefPerson.COAT)
        private val FRIENDS =
            listOf(ReefPerson.TEEN, ReefPerson.GIRL2, ReefPerson.AFRO, ReefPerson.WOMAN, ReefPerson.BOY2, ReefPerson.COAT)
        private val KIDS = listOf(ReefPerson.GIRL, ReefPerson.BOY, ReefPerson.KID, ReefPerson.GIRL2, ReefPerson.BOY2)
        private val TEEN = listOf(ReefPerson.TEEN)

        private val ALONE =
            listOf(
                arrayOf(ReefPose.LOOK, ReefPose.POCKETS, ReefPose.PHONE),
                arrayOf(ReefPose.LOOK, ReefPose.POCKETS, ReefPose.LOOK),
                arrayOf(ReefPose.LOOK, ReefPose.PHOTO, ReefPose.LOOK),
                arrayOf(ReefPose.POCKETS, ReefPose.LOOK, ReefPose.POINT),
                arrayOf(ReefPose.LOOK),
            )
        private val CHATTING =
            listOf(
                arrayOf(ReefPose.POINT, ReefPose.LOOK),
                arrayOf(ReefPose.PHOTO, ReefPose.LOOK, ReefPose.PHONE),
                arrayOf(ReefPose.LOOK),
                arrayOf(ReefPose.PHONE, ReefPose.LOOK),
            )
        private val PUPILS =
            listOf(
                arrayOf(ReefPose.LOOK),
                arrayOf(ReefPose.POINT, ReefPose.LOOK),
                arrayOf(ReefPose.LOOK, ReefPose.POINT),
            )

        /** What most parties are; kinds that are named more often come more often */
        private val USUAL =
            listOf(
                ReefPartyKind.SINGLE,
                ReefPartyKind.SINGLE,
                ReefPartyKind.COUPLE,
                ReefPartyKind.COUPLE,
                ReefPartyKind.FAMILY,
                ReefPartyKind.FAMILY,
                ReefPartyKind.FAMILY,
                ReefPartyKind.FRIENDS,
                ReefPartyKind.FLOOR,
                ReefPartyKind.BENCH,
                ReefPartyKind.BENCH,
                ReefPartyKind.QUICK,
                ReefPartyKind.CHAIR,
            )
    }
}
