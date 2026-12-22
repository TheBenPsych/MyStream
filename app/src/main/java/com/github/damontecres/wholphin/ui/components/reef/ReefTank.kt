package com.github.damontecres.wholphin.ui.components.reef

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val TAU = (PI * 2).toFloat()

/**
 * The ten kinds of fish. [size] is the body length, [speed] how far it swims in a second, [beat] and
 * [swing] how fast and how strongly the tail moves. [bottom] to [top] is the height its picture covers,
 * and the fin numbers are where the side fin sits, its length, its width and how far it stands out.
 * The order is the order of the grids in assets/reef/meshes.bin.
 */
enum class ReefFishKind(
    val file: String,
    val size: Float,
    val speed: Float,
    val beat: Float,
    val swing: Float,
    val bottom: Float,
    val top: Float,
    val finX: Float,
    val finY: Float,
    val finLength: Float,
    val finWidth: Float,
    val finOut: Float,
) {
    EMPEROR("emperor", 1.95f, .34f, 2.3f, .40f, -.40f, .40f, .285f, -.050f, .140f, .15f, .0736f),
    REGAL("regal", 1.45f, .52f, 3.3f, .46f, -.30f, .30f, .255f, -.035f, .150f, .14f, .0648f),
    YELLOW("yellow", 1.25f, .46f, 3.2f, .42f, -.40f, .40f, .260f, -.020f, .150f, .14f, .0593f),
    IDOL("idol", 1.38f, .38f, 2.7f, .38f, -.50f, .75f, .260f, -.045f, .120f, .12f, .0590f),
    COPPER("copper", 1.25f, .30f, 2.7f, .38f, -.35f, .35f, .280f, -.050f, .120f, .12f, .0559f),
    FLAME("flame", .92f, .44f, 4.0f, .46f, -.30f, .30f, .270f, -.040f, .130f, .14f, .0681f),
    GRAMMA("gramma", .72f, .30f, 4.4f, .46f, -.25f, .25f, .270f, -.020f, .120f, .12f, .0614f),
    CLOWN("clown", .92f, .22f, 4.6f, .52f, -.30f, .30f, .315f, -.045f, .135f, .15f, .0896f),
    CHROMIS("chromis", .50f, .60f, 6.2f, .52f, -.25f, .25f, .255f, -.015f, .130f, .10f, .0540f),
    ANTHIAS("anthias", .58f, .52f, 5.6f, .52f, -.25f, .25f, .250f, -.015f, .130f, .10f, .0540f),
}

/**
 * One fish: where it is ([x], height [z], distance from the glass [d]) and how it is swimming.
 * [phase] keeps it out of step with the others.
 */
class ReefFish internal constructor(
    val kind: ReefFishKind,
    internal val group: ReefGroup?,
    val size: Float,
    val phase: Float,
    internal val offX: Float = 0f,
    internal val offZ: Float = 0f,
    internal val offD: Float = 0f,
    internal val home: Int = -1,
    /** Not needed on a TV that struggles: fades out when [ReefTank.fewerFish] is set */
    internal val extra: Boolean = false,
) {
    /** 1 = swims to the right, -1 = to the left */
    var dir = 1
        internal set
    var x = 0f
        internal set
    var z = Float.NaN
        internal set
    var d = 12f
        internal set
    var pitch = 0f
        internal set
    var yaw = 0f
        internal set

    /** How hard it is swimming, around 1 */
    var effort = 0f
        internal set
    var beat = 0f
        internal set

    /** How fast the side fin rows */
    var flap = 1f
        internal set

    /** 1 = there, 0 = gone */
    var shown = 1f
        internal set
}

/** Fish that swim together. They cross the tank, leave at the side, and come back a little later */
internal class ReefGroup(
    val kind: ReefFishKind,
    val count: Int,
    val near: Float,
    val far: Float,
    val low: Float,
    val high: Float,
    val gap: Float = 0f,
) {
    val school get() = count > SCHOOL
    var x = 0f
    var z = 3f
    var d = near
    var dir = 1
    var end = 0f
    var wait = 0f
    var pace = 1f
    var speed = 0f
    var phase = 0f

    companion object {
        const val SCHOOL = 5
    }
}

/**
 * The life in the tank: who swims where. It knows nothing about drawing ([ReefPainter] does that).
 *
 * Rules from Ben: fish only swim side to side and never turn on screen; no hermit crab, seahorse or
 * eel; the night reef from 10 PM to 7 AM.
 */
class ReefTank(
    val night: Boolean,
    private val random: Random = Random.Default,
) {
    /** Seconds since the tank started. A Double, so it stays smooth after days of running */
    var time = 0.0
        private set

    /** Set when the TV struggles: more than half of the two big schools fades away */
    var fewerFish = false

    /** Every fish, farthest first */
    val fish: Array<ReefFish>

    private val groups =
        listOf(
            ReefGroup(ReefFishKind.EMPEROR, 1, 11.6f, 12.6f, 2.3f, 4.1f),
            ReefGroup(ReefFishKind.IDOL, 2, 11.8f, 13.0f, 2.5f, 4.2f, 1.75f),
            ReefGroup(ReefFishKind.REGAL, 2, 11.2f, 12.9f, 1.9f, 4.6f, 1.7f),
            ReefGroup(ReefFishKind.YELLOW, 2, 11.6f, 13.0f, 2.2f, 4.5f, 1.7f),
            ReefGroup(ReefFishKind.COPPER, 1, 11.4f, 12.4f, 1.7f, 3.4f),
            ReefGroup(ReefFishKind.FLAME, 1, 11.2f, 12.6f, 1.35f, 2.6f),
            ReefGroup(ReefFishKind.GRAMMA, 2, 11.6f, 12.8f, 1.25f, 2.2f, .9f),
            ReefGroup(ReefFishKind.CHROMIS, 13, 16.4f, 18.4f, 3.1f, 4.9f, .62f),
            ReefGroup(ReefFishKind.ANTHIAS, 10, 16.6f, 18.6f, 2.2f, 3.9f, .68f),
            ReefGroup(ReefFishKind.YELLOW, 1, 17.0f, 19.0f, 2.4f, 4.2f),
            ReefGroup(ReefFishKind.REGAL, 1, 16.6f, 18.5f, 2.0f, 3.8f),
        )

    init {
        val all = ArrayList<ReefFish>()
        groups.forEach { g ->
            g.phase = rnd(9f)
            send(g, first = true)
            repeat(g.count) { i -> all += makeFish(g, i) }
        }
        // The two clownfish stay home by the pink anemone
        repeat(2) { i ->
            all +=
                ReefFish(
                    ReefFishKind.CLOWN,
                    null,
                    size = ReefFishKind.CLOWN.size * (if (i == 1) .78f else 1f),
                    phase = 7f + i * 13f,
                    home = i,
                )
        }
        fish = all.toTypedArray()
        step(0f)
    }

    private fun rnd(to: Float) = random.nextFloat() * to

    private fun makeFish(
        g: ReefGroup,
        i: Int,
    ): ReefFish {
        val turn = i * 2.39996f
        val out = sqrt(i.toFloat()) * g.gap
        val offX =
            when {
                i == 0 -> 0f
                g.school -> cos(turn) * out * 1.5f
                else -> -i * g.gap * (1f + rnd(.5f))
            }
        val offZ =
            when {
                i == 0 -> 0f
                g.school -> sin(turn) * out * .62f
                else -> (rnd(1f) - .5f) * 1.3f
            }
        return ReefFish(
            g.kind,
            g,
            size = g.kind.size * (.88f + rnd(.22f)),
            phase = rnd(40f),
            offX = offX,
            offZ = offZ,
            offD = if (i == 0) 0f else (rnd(1f) - .5f) * (if (g.school) 1.6f else .8f),
            extra = g.school && i >= max(4, (g.count * .4f).roundToInt()),
        ).apply { beat = rnd(9f) }
    }

    /** Send a group into the tank from one side, at the emptiest height */
    private fun send(
        g: ReefGroup,
        first: Boolean,
    ) {
        val half = HALF_W * g.far + 2.2f
        g.dir = if (random.nextBoolean()) 1 else -1
        g.d = g.near + rnd(g.far - g.near)
        var best = -1f
        repeat(7) {
            val z = g.low + rnd(g.high - g.low)
            var room = 9f
            for (o in groups) {
                if (o !== g && (o.d < BEHIND) == (g.d < BEHIND)) {
                    room = min(room, abs(o.z - z) + (if (o.dir == g.dir) 0f else .25f))
                }
            }
            if (room > best) {
                best = room
                g.z = z
            }
        }
        g.end = half + (if (g.school) 3.6f else (g.count - 1) * g.gap * 1.3f)
        g.wait = 0f
        g.pace = .85f + rnd(.35f)
        g.x = if (first) (rnd(2f) - 1f) * half * .8f else -g.dir * (half + (if (g.school) 2.4f else 0f))
    }

    /** Move everything on by [dt] seconds */
    fun step(dt: Float) {
        time += dt
        val slow = if (night) .68f else 1f
        for (g in groups) {
            if (g.wait > 0f) {
                g.wait -= dt
                if (g.wait <= 0f) send(g, first = false)
                continue
            }
            // Swim a bit, glide a bit
            val mood = (.5 + .5 * sin(time * .41 + g.phase) * cos(time * .17 + g.phase * 2)).toFloat()
            g.speed = g.kind.speed * g.pace * (.72f + .88f * mood.pow(1.5f)) * slow
            g.x += g.speed * g.dir * dt
            if (g.x * g.dir > g.end) g.wait = 1f + rnd(7f)
        }
        for (f in fish) {
            if (f.group == null) stayHome(f, dt, slow) else swim(f, f.group, dt, slow)
            val wanted = if (fewerFish && f.extra) 0f else 1f
            f.shown = if (dt == 0f) wanted else f.shown + (wanted - f.shown).coerceIn(-dt / 3f, dt / 3f)
        }
        sortFarthestFirst()
    }

    private fun stayHome(
        f: ReefFish,
        dt: Float,
        slow: Float,
    ) {
        val p = f.phase
        f.dir = if (f.home == 1) 1 else -1
        f.x = HOMES[f.home * 3] + wobble(time * .8, p) * .34f
        f.z = HOMES[f.home * 3 + 1] + wobble(time * 1.05, p + 3f) * .15f
        f.d = HOMES[f.home * 3 + 2]
        f.pitch = wobble(time * 1.3, p + 5f) * .16f
        f.yaw = wobble(time * .9, p + 1f) * .30f
        f.effort = .55f + .35f * wobble(time * .7, p + 9f)
        f.beat = (f.beat + dt * f.kind.beat * (1f + f.effort) * slow) % TAU
        f.flap = 2.2f
    }

    private fun swim(
        f: ReefFish,
        g: ReefGroup,
        dt: Float,
        slow: Float,
    ) {
        val p = f.phase
        f.dir = g.dir
        f.d = if (g.d < BEHIND) (g.d + f.offD).coerceIn(10.6f, 13.1f) else (g.d + f.offD).coerceIn(16f, 20f)
        f.x = g.x + f.offX * g.dir + wobble(time * .55, p) * (if (g.school) .30f else .36f)
        val z = g.z + f.offZ + wobble(time * .42, p + 2f) * (if (g.school) .20f else .34f)
        val climb = if (dt > 0f && !f.z.isNaN()) (z - f.z) / dt else 0f
        f.z = z
        f.pitch += ((climb * .9f).coerceIn(-.15f, .15f) - f.pitch) * min(1f, dt * 2.5f)
        f.yaw = wobble(time * .33, p + 4f) * .36f
        val wanted = (g.speed / g.kind.speed).coerceIn(.3f, 1.6f)
        f.effort = if (f.effort <= 0f) wanted else f.effort + (wanted - f.effort) * min(1f, dt * 1.5f)
        f.beat = (f.beat + dt * f.kind.beat * (.35f + .75f * f.effort) * (slow * .5f + .5f)) % TAU
        f.flap = if (f.effort > .95f) .5f else 1.5f
    }

    /** Hardly anything changes place between two frames, so this is quick and makes no garbage */
    private fun sortFarthestFirst() {
        for (i in 1 until fish.size) {
            val f = fish[i]
            var j = i - 1
            while (j >= 0 && fish[j].d < f.d) {
                fish[j + 1] = fish[j]
                j--
            }
            fish[j + 1] = f
        }
    }

    companion object {
        /** Half of the picture's width, for something one step away from the glass */
        const val HALF_W = 11.4f / 2f / 14f
        const val HALF_H = HALF_W * 9f / 16f

        /** Fish farther than this swim behind the reef */
        const val BEHIND = 15f

        /** Where the two clownfish live: x, height, distance */
        private val HOMES = floatArrayOf(3.83f, 2.33f, 12.89f, 4.65f, 2.61f, 13.04f)

        /** 10 PM to 7 AM uses the night reef */
        fun isNightHour(hour: Int) = hour >= 22 || hour < 7

        /** A slow, never quite repeating drift between -1 and 1 */
        private fun wobble(
            t: Double,
            p: Float,
        ) = (sin(t * .37 + p) * .5 + sin(t * .83 + p * 2.3) * .3 + sin(t * 1.71 + p * 4.1) * .2).toFloat()
    }
}
