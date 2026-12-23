package com.github.damontecres.wholphin.ui.components.reef

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** How tall one kind of visitor is, and where their joints are (x, y, z for each of the 17) */
class ReefFrame(
    val height: Float,
    val joints: FloatArray,
) {
    companion object {
        /** Reads assets/reef/people.bin: one frame for every [ReefPerson] */
        fun load(from: InputStream): List<ReefFrame> {
            val data = ByteBuffer.wrap(from.use { it.readBytes() }).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            return ReefPerson.entries.map { ReefFrame(data.get(), FloatArray(ReefBody.JOINTS * 3) { data.get() }) }
        }
    }
}

/**
 * The moving skeleton of one visitor. It plays recordings of real people ([ReefMove]) and lets one flow into
 * the next. On top of that the head turns to what they look at, and a hand reaches for something when there
 * is a reason to ([ReefMind]). Makes nothing anew while moving.
 */
class ReefBody(
    private val frame: ReefFrame,
    private val moves: Map<ReefMoveKind, List<ReefMove>>,
) {
    /** Three rows of four numbers per joint, ready for the graphics chip */
    val bones = FloatArray(JOINTS * 12)

    /** One recording that is playing */
    private class Playing {
        var move: ReefMove? = null
        var clock = 0f
        var mirrored = false
    }

    private var now = Playing()
    private var before = Playing()

    // How far the change from [before] to [now] is (0..1), and how many seconds it takes
    private var mix = 1f
    private var mixTime = 1f

    // The body as it is being worked out: how each joint is turned, where the hips and all joints are
    private val turns = FloatArray(JOINTS * 4)
    private val hips = FloatArray(3)
    private val at = FloatArray(JOINTS * 3)
    private val turnsBefore = FloatArray(JOINTS * 4)
    private val hipsBefore = FloatArray(3)

    // How they were in the last picture. A change that starts during another one carries on from there
    private val last = FloatArray(JOINTS * 4)
    private val lastHips = FloatArray(3)
    private val held = FloatArray(JOINTS * 4)
    private val heldHips = FloatArray(3)
    private var holding = false

    // The two sides of a change as they were in the last picture, so a joint never picks the other way round
    private val near = FloatArray(JOINTS * 4)
    private val nearBefore = FloatArray(JOINTS * 4)
    private var fresh = true

    private val feet = FloatArray(6)
    private val feetBefore = FloatArray(6)

    // Where they look, and how fast that is changing
    private var lookYaw = 0f
    private var lookUp = 0f
    private var yawSpeed = 0f
    private var upSpeed = 0f
    private var tilt = 0f

    // How far each hand is on its way (0..1), and to where
    private val reach = FloatArray(2)
    private val goal = FloatArray(6)

    private val point = FloatArray(3)
    private val turn = FloatArray(4)
    private val leg = distance(LEG_A, LEG_A + 1) + distance(LEG_A + 1, FOOT_A)

    /** Where joint [joint] is, seen from the feet, before the person turns: 0 = x, 1 = y, 2 = z */
    fun place(
        joint: Int,
        axis: Int,
    ): Float {
        val b = joint * 12 + axis * 4
        val j = joint * 3
        val p = frame.joints
        return bones[b] * p[j] + bones[b + 1] * p[j + 1] + bones[b + 2] * p[j + 2] + bones[b + 3]
    }

    /** Where joint [joint] is while standing still, on this person's shape */
    fun rest(
        joint: Int,
        axis: Int,
    ) = frame.joints[joint * 3 + axis]

    /** From the shoulder to the hand, on this person's shape */
    internal fun armLength(arm: Int) = distance(arm, arm + 1) + distance(arm + 1, arm + 2)

    private fun distance(
        a: Int,
        b: Int,
    ): Float {
        val x = rest(a, 0) - rest(b, 0)
        val y = rest(a, 1) - rest(b, 1)
        val z = rest(a, 2) - rest(b, 2)
        return sqrt(x * x + y * y + z * z)
    }

    internal fun follow(
        g: ReefGuest,
        dt: Float,
    ) {
        choose(g)
        val move = now.move ?: return
        play(now, g, g.pace, dt)
        play(before, g, max(g.pace, .25f), dt)
        if (mix < 1f) mix = min(1f, mix + dt / mixTime)

        move.read(now.clock, now.mirrored, turns, hips)
        settle(g, move.kind, turns, hips)
        val old = before.move.takeIf { mix < 1f }
        if (old != null) change(g, old)
        turns.copyInto(last)
        hips.copyInto(lastHips)

        look(g, move.kind == ReefMoveKind.WALK, dt)
        relaxHands()
        chain(turns, hips)
        val floor = move.kind == ReefMoveKind.FLOOR || old?.kind == ReefMoveKind.FLOOR
        val seat = move.kind == ReefMoveKind.SIT || old?.kind == ReefMoveKind.SIT
        if (old != null && !floor && !seat && move.kind != ReefMoveKind.WALK) stepOver()
        if (floor) {
            rise()
        } else if (g.pose != ReefPose.RIDE && !g.rolls) {
            keepFeetUp(LEG_A)
            keepFeetUp(LEG_B)
        }
        hands(g, dt)
        write(g.tall)
    }

    // ---- Which recording plays

    private fun choose(g: ReefGuest) {
        val kind =
            when {
                g.rolls || g.pose == ReefPose.RIDE -> ReefMoveKind.SIT
                g.walk > .08f || g.onTheWay -> ReefMoveKind.WALK
                g.pose.sits -> ReefMoveKind.SIT
                g.pose == ReefPose.FLOOR -> ReefMoveKind.FLOOR
                else -> ReefMoveKind.STAND
            }
        val move = now.move
        when {
            move == null -> {
                start(g, kind, 1f)
            }

            move.kind != kind -> {
                val stops = move.kind == ReefMoveKind.WALK && kind == ReefMoveKind.STAND
                start(
                    g,
                    kind,
                    if (kind == ReefMoveKind.WALK) {
                        .55f
                    } else if (stops) {
                        .75f
                    } else {
                        1.3f
                    },
                )
            }

            // Nearly at its end: on to another one of the same kind
            kind != ReefMoveKind.WALK && mix >= 1f && now.clock > move.seconds - (if (kind == ReefMoveKind.FLOOR) 2f else 1.15f) -> {
                start(g, kind, 1.1f)
            }
        }
    }

    private fun start(
        g: ReefGuest,
        kind: ReefMoveKind,
        over: Float,
    ) {
        val from = now.move
        holding = from != null && mix < 1f
        if (holding) {
            last.copyInto(held)
            lastHips.copyInto(heldHips)
        }
        fresh = true
        val spare = before
        before = now
        now = spare
        now.move = pick(g, kind)
        now.mirrored = kind != ReefMoveKind.WALK && g.mind.dice.nextBoolean()
        // Whoever is there from the start is somewhere in the middle of it
        now.clock = if (from == null) g.mind.dice.nextFloat() * now.move!!.seconds * .7f else 0f
        mix = if (from == null) 1f else 0f
        mixTime =
            when {
                from?.kind == ReefMoveKind.FLOOR && kind == ReefMoveKind.FLOOR -> 3f
                from?.kind == ReefMoveKind.FLOOR || kind == ReefMoveKind.FLOOR -> 2.1f
                (from?.kind == ReefMoveKind.SIT) != (kind == ReefMoveKind.SIT) -> 1.6f
                else -> over
            }
    }

    private fun pick(
        g: ReefGuest,
        kind: ReefMoveKind,
    ): ReefMove {
        val all = moves.getValue(kind)
        val dice = g.mind.dice
        if (kind == ReefMoveKind.WALK) {
            // The walk that fits their speed best, but not the same one for everyone
            val want = g.speed / (leg * g.tall)
            return all.minBy { abs(it.speed - want) + dice.nextFloat() * .16f }
        }
        return all.filter { it !== before.move }.ifEmpty { all }.random(dice)
    }

    /** A walk goes as fast as the person moves over the floor, so the feet don't slide */
    private fun play(
        p: Playing,
        g: ReefGuest,
        pace: Float,
        dt: Float,
    ) {
        val move = p.move ?: return
        p.clock += if (move.kind == ReefMoveKind.WALK) dt * pace / (move.speed * leg * g.tall) else dt * CALM
    }

    /** Puts the hips of a recording where this person needs them */
    private fun settle(
        g: ReefGuest,
        kind: ReefMoveKind,
        turns: FloatArray,
        hips: FloatArray,
    ) {
        for (k in 0..2) hips[k] *= leg
        if (kind != ReefMoveKind.SIT && kind != ReefMoveKind.FLOOR) return
        hips[0] = 0f
        hips[2] = 0f
        if (kind == ReefMoveKind.FLOOR) return
        val rides = g.pose == ReefPose.RIDE
        hips[1] = if (rides) rest(HIPS, 1) else SEAT / g.tall
        if (!g.rolls && !rides && !g.person.child) return
        // Short legs hang over the edge of the bench and dangle a little
        for (side in SIDES) {
            val top = if (side > 0) LEG_A else LEG_B
            val knee =
                if (rides) {
                    .12f
                } else if (g.rolls) {
                    .05f
                } else {
                    -.12f + .13f * sin(g.clock * 1.5f + side * .8f)
                }
            ReefTurn.angles(-1.46f, side * .05f, side * if (rides) .22f else .02f, turns, top * 4)
            ReefTurn.angles(knee, 0f, 0f, turns, top * 4 + 4)
            ReefTurn.angles(if (g.rolls) 0f else .25f, 0f, 0f, turns, top * 4 + 8)
        }
    }

    // ---- From one recording to the next

    private fun change(
        g: ReefGuest,
        old: ReefMove,
    ) {
        if (holding) {
            held.copyInto(turnsBefore)
            heldHips.copyInto(hipsBefore)
        } else {
            old.read(before.clock, before.mirrored, turnsBefore, hipsBefore)
            settle(g, old.kind, turnsBefore, hipsBefore)
        }
        chain(turnsBefore, hipsBefore)
        at.copyInto(feetBefore, 0, FOOT_A * 3, FOOT_A * 3 + 3)
        at.copyInto(feetBefore, 3, FOOT_B * 3, FOOT_B * 3 + 3)
        chain(turns, hips)
        at.copyInto(feet, 0, FOOT_A * 3, FOOT_A * 3 + 3)
        at.copyInto(feet, 3, FOOT_B * 3, FOOT_B * 3 + 3)
        val w = soft(mix)
        for (i in turns.indices step 4) {
            // Which way round a joint goes is decided once, so an arm never changes its mind halfway
            if (!fresh && same(turns, near, i) < 0) flip(turns, i)
            if (!fresh && same(turnsBefore, nearBefore, i) < 0) flip(turnsBefore, i)
            if (fresh && same(turns, turnsBefore, i) < 0) flip(turnsBefore, i)
            turns.copyInto(near, i, i, i + 4)
            turnsBefore.copyInto(nearBefore, i, i, i + 4)
            val angle = acos(same(turns, turnsBefore, i).coerceIn(-.98f, 1f))
            val most = sin(angle)
            val a = if (angle < .02f) 1 - w else sin(angle * (1 - w)) / most
            val b = if (angle < .02f) w else sin(angle * w) / most
            for (k in i..i + 3) turns[k] = turnsBefore[k] * a + turns[k] * b
            ReefTurn.unit(turns, i)
        }
        fresh = false
        for (k in 0..2) hips[k] = hipsBefore[k] * (1 - w) + hips[k] * w
    }

    private fun same(
        a: FloatArray,
        b: FloatArray,
        i: Int,
    ) = a[i] * b[i] + a[i + 1] * b[i + 1] + a[i + 2] * b[i + 2] + a[i + 3] * b[i + 3]

    private fun flip(
        a: FloatArray,
        i: Int,
    ) {
        for (k in i..i + 3) a[k] = -a[k]
    }

    /** Feet that have to be somewhere else go there one after the other, each with a small step */
    private fun stepOver() {
        val hold = min(1f, min(mix, 1 - mix) * 7f)
        for (side in 0..1) {
            val part = soft(if ((side == 0) == now.mirrored) mix * 1.9f else mix * 1.9f - .9f)
            val i = side * 3
            val far = abs(feet[i] - feetBefore[i]) + abs(feet[i + 2] - feetBefore[i + 2])
            val up = min(.055f, far * .35f) * sin(part * PI.toFloat())
            leg(
                if (side == 0) LEG_A else LEG_B,
                feetBefore[i] + (feet[i] - feetBefore[i]) * part,
                feetBefore[i + 1] + (feet[i + 1] - feetBefore[i + 1]) * part + up,
                feetBefore[i + 2] + (feet[i + 2] - feetBefore[i + 2]) * part,
                hold,
            )
        }
    }

    /** Sitting down on the floor or getting up: the whole person rests on what touches it */
    private fun rise() {
        val a = rest(FOOT_A, 1) - at[FOOT_A * 3 + 1]
        val b = rest(FOOT_B, 1) - at[FOOT_B * 3 + 1]
        val sunk = max(0f, max(a, b) - .02f)
        for (j in 0 until JOINTS) at[j * 3 + 1] += sunk
    }

    /** Feet never sink into the floor */
    private fun keepFeetUp(top: Int) {
        val f = (top + 2) * 3
        val floor = rest(top + 2, 1)
        if (at[f + 1] < floor) leg(top, at[f], floor, at[f + 2], 1f)
    }

    // ---- What they look at and reach for

    /** Turns head, neck and chest to what they look at, like a real person: quick at first, then settling */
    private fun look(
        g: ReefGuest,
        walking: Boolean,
        dt: Float,
    ) {
        val mind = g.mind
        ReefTurn.point(turns, HEAD * 4, 0f, 0f, 1f, point)
        val hasYaw = atan2(point[0], point[2])
        val hasUp = asin(point[1].coerceIn(-1f, 1f))
        val wantYaw = if (mind.sees) (mind.eyeYaw - hasYaw * .7f).coerceIn(-1.05f, 1.05f) else 0f
        val wantUp =
            if (mind.sees) {
                (mind.eyeUp - hasUp * .75f).coerceIn(-.75f, .62f)
            } else {
                ((-.05f - hasUp) * .8f).coerceIn(-.4f, .6f)
            }
        val quick = if (walking && !mind.sees) 5f else 6.5f
        yawSpeed += ((wantYaw - lookYaw) * quick * quick * .5f - yawSpeed * quick * 1.45f) * dt
        upSpeed += ((wantUp - lookUp) * quick * quick * .5f - upSpeed * quick * 1.45f) * dt
        lookYaw += yawSpeed * dt
        lookUp += upSpeed * dt
        val leans = g.pose == ReefPose.REST_HEAD || g.pose == ReefPose.SIT_LEAN
        tilt += ((if (leans) .34f else 0f) - tilt) * min(1f, dt * 1.6f)
        turnAll(CHEST, ARM_B + 2, lookYaw * .22f, lookUp * .16f, 0f)
        turnAll(NECK, HEAD, lookYaw * .34f, lookUp * .34f, tilt * .5f)
        turnAll(HEAD, HEAD, lookYaw * .44f, lookUp * .50f, tilt * .5f)
    }

    /** Turns the joints [first] to [last], which all hang on the first one */
    private fun turnAll(
        first: Int,
        last: Int,
        yaw: Float,
        up: Float,
        tilt: Float,
    ) {
        ReefTurn.angles(-up, yaw, tilt, turn, 0)
        for (j in first..last) ReefTurn.times(turn, 0, turns, j * 4, turns, j * 4)
    }

    /** Recorded hands are stiff like paddles, so they mostly hang on from the lower arm */
    private fun relaxHands() {
        for (side in SIDES) {
            val hand = (if (side > 0) HAND_A else HAND_B) * 4
            val arm = hand - 4
            var same = 0f
            for (k in 0..3) same += turns[arm + k] * turns[hand + k]
            for (k in 0..3) turns[hand + k] = turns[hand + k] * .12f * same + turns[arm + k] * .88f
            ReefTurn.unit(turns, hand)
        }
    }

    private fun hands(
        g: ReefGuest,
        dt: Float,
    ) {
        val mind = g.mind
        for (s in 0..1) {
            val on = mind.reaching[s]
            reach[s] = (reach[s] + if (on) dt / mind.quick else -dt / 1.05f).coerceIn(0f, 1f)
            if (on) {
                for (k in s * 3..s * 3 + 2) {
                    val part = if (reach[s] < .1f) 1f else min(1f, dt * 3.5f)
                    goal[k] += (mind.reachTo[k] - goal[k]) * part
                }
            }
            if (reach[s] <= 0f) continue
            val arm = if (s == 0) ARM_A else ARM_B
            val out = if (s == 0) 1f else -1f
            val w = soft(reach[s])
            arm(arm, goal[s * 3], goal[s * 3 + 1], goal[s * 3 + 2], w, out * .55f)
            if (mind.points[s]) palmDown(arm, out * PALM * w)
        }
    }

    /** Whoever points turns the palm down: the lower arm half of the way, the hand all of it */
    private fun palmDown(
        arm: Int,
        by: Float,
    ) {
        val e = (arm + 1) * 3
        val x = at[e + 3] - at[e]
        val y = at[e + 4] - at[e + 1]
        val z = at[e + 5] - at[e + 2]
        val s = sin(by / 4) / sqrt(x * x + y * y + z * z).coerceAtLeast(1e-5f)
        turn[0] = cos(by / 4)
        turn[1] = x * s
        turn[2] = y * s
        turn[3] = z * s
        val lower = (arm + 1) * 4
        ReefTurn.times(turn, 0, turns, lower, turns, lower)
        ReefTurn.times(turn, 0, turns, lower, turns, lower + 4)
    }

    // ---- Joints

    /** Works out where every joint is, from the hips outward */
    private fun chain(
        turns: FloatArray,
        hips: FloatArray,
    ) {
        hips.copyInto(at)
        val drop = rest(NECK, 1) / 1.4f
        for (j in 1 until JOINTS) {
            val p = PARENTS[j]
            var x = rest(j, 0) - rest(p, 0)
            var y = rest(j, 1) - rest(p, 1)
            if (j == ARM_A || j == ARM_B) {
                // Arms that hang pull the shoulders down; the shapes were made with their arms spread
                x += if (j == ARM_A) -.016f * drop else .016f * drop
                y -= .030f * drop
            }
            ReefTurn.point(turns, p * 4, x, y, rest(j, 2) - rest(p, 2), point)
            for (k in 0..2) at[j * 3 + k] = at[p * 3 + k] + point[k]
        }
    }

    /** Bends a leg so the foot gets to a place. The knee stays on the side it is on, and never bends backward */
    private fun leg(
        top: Int,
        x: Float,
        y: Float,
        z: Float,
        w: Float,
    ) {
        val a = top * 3
        val ex = at[a + 6] - at[a]
        val ey = at[a + 7] - at[a + 1]
        val ez = at[a + 8] - at[a + 2]
        val kx = at[a + 3] - at[a]
        val ky = at[a + 4] - at[a + 1]
        val kz = at[a + 5] - at[a + 2]
        val part = (kx * ex + ky * ey + kz * ez) / (ex * ex + ey * ey + ez * ez).coerceAtLeast(1e-5f)
        val ahead = kz - ez * part
        val ok = (ahead / .03f).coerceIn(0f, 1f)
        bend(top, x, y, z, w, (kx - ex * part) * ok, (ky - ey * part) * ok, max(ahead + .03f, .05f), keep = 0f, push = 1f)
    }

    /** Bends an arm so the hand gets to a place. The elbow hangs down, a little to the side ([out]) */
    private fun arm(
        top: Int,
        x: Float,
        y: Float,
        z: Float,
        w: Float,
        out: Float,
    ) = bend(top, x, y, z, w, out, -1f, -.25f, keep = 1 - w * .85f, push = w * .12f)

    /**
     * Moves the end of an arm or leg toward x, y, z; [w] says how far. The joint in the middle goes partly where
     * it was ([keep]) and partly toward px, py, pz ([push]).
     */
    private fun bend(
        top: Int,
        x: Float,
        y: Float,
        z: Float,
        w: Float,
        px: Float,
        py: Float,
        pz: Float,
        keep: Float,
        push: Float,
    ) {
        val a = top * 3
        val b = a + 3
        val c = a + 6
        var tx = at[c] + (x - at[c]) * w - at[a]
        var ty = at[c + 1] + (y - at[c + 1]) * w - at[a + 1]
        var tz = at[c + 2] + (z - at[c + 2]) * w - at[a + 2]
        val upper = distance(top, top + 1)
        val lower = distance(top + 1, top + 2)
        val want = length(tx, ty, tz).coerceAtLeast(1e-4f)
        var far = want
        if (top >= LEG_A) {
            // A leg never snaps straight: the last bit comes slowly
            val has = length(at[c] - at[a], at[c + 1] - at[a + 1], at[c + 2] - at[a + 2])
            val room = ((upper + lower) * .998f - has).coerceAtLeast(1e-4f)
            if (want > has) far = has + room * (1 - exp(-(want - has) / room))
        }
        far = far.coerceIn(abs(upper - lower) * 1.05f + .01f, (upper + lower) * .9985f)
        tx /= want
        ty /= want
        tz /= want
        // Which way the middle joint sticks out, seen from the straight line
        var ex = at[b] - at[a]
        var ey = at[b + 1] - at[a + 1]
        var ez = at[b + 2] - at[a + 2]
        val along = ex * tx + ey * ty + ez * tz
        val pushed = px * tx + py * ty + pz * tz
        ex = (ex - along * tx) * keep + (px - pushed * tx) * push
        ey = (ey - along * ty) * keep + (py - pushed * ty) * push
        ez = (ez - along * tz) * keep + (pz - pushed * tz) * push
        val e = length(ex, ey, ez).coerceAtLeast(1e-5f)
        val on = (upper * upper - lower * lower + far * far) / (2 * far)
        val off = sqrt(max(0f, upper * upper - on * on)) / e
        val bx = at[a] + tx * on + ex * off
        val by = at[a + 1] + ty * on + ey * off
        val bz = at[a + 2] + tz * on + ez * off
        val cx = at[a] + tx * far
        val cy = at[a + 1] + ty * far
        val cz = at[a + 2] + tz * far
        ReefTurn.between(at[b] - at[a], at[b + 1] - at[a + 1], at[b + 2] - at[a + 2], bx - at[a], by - at[a + 1], bz - at[a + 2], turn)
        ReefTurn.times(turn, 0, turns, top * 4, turns, top * 4)
        ReefTurn.between(at[c] - at[b], at[c + 1] - at[b + 1], at[c + 2] - at[b + 2], cx - bx, cy - by, cz - bz, turn)
        ReefTurn.times(turn, 0, turns, top * 4 + 4, turns, top * 4 + 4)
        // A hand turns along with its arm; a foot stays flat
        if (top < LEG_A) ReefTurn.times(turn, 0, turns, top * 4 + 8, turns, top * 4 + 8)
        at[b] = bx
        at[b + 1] = by
        at[b + 2] = bz
        at[c] = cx
        at[c + 1] = cy
        at[c + 2] = cz
    }

    /** Turns the joints into what the graphics chip needs, as big as this person is */
    private fun write(tall: Float) {
        for (j in 0 until JOINTS) {
            val w = turns[j * 4]
            val x = turns[j * 4 + 1]
            val y = turns[j * 4 + 2]
            val z = turns[j * 4 + 3]
            val b = j * 12
            bones[b] = 1 - 2 * (y * y + z * z)
            bones[b + 1] = 2 * (x * y - w * z)
            bones[b + 2] = 2 * (x * z + w * y)
            bones[b + 4] = 2 * (x * y + w * z)
            bones[b + 5] = 1 - 2 * (x * x + z * z)
            bones[b + 6] = 2 * (y * z - w * x)
            bones[b + 8] = 2 * (x * z - w * y)
            bones[b + 9] = 2 * (y * z + w * x)
            bones[b + 10] = 1 - 2 * (x * x + y * y)
            for (r in 0..2) {
                val i = b + r * 4
                bones[i + 3] = at[j * 3 + r] - bones[i] * rest(j, 0) - bones[i + 1] * rest(j, 1) - bones[i + 2] * rest(j, 2)
            }
        }
        for (i in bones.indices) bones[i] *= tall
    }

    companion object {
        const val JOINTS = 17
        const val HIPS = 0
        const val CHEST = 2
        const val NECK = 3
        const val HEAD = 4

        /** Shoulder, elbow, hand; then the other arm. A = their left, which is on our right in the glass */
        const val ARM_A = 5
        const val HAND_A = 7
        const val ARM_B = 8
        const val HAND_B = 10

        /** Hip, knee, foot; then the other leg */
        const val LEG_A = 11
        const val FOOT_A = 13
        const val LEG_B = 14
        const val FOOT_B = 16

        private val PARENTS = intArrayOf(-1, 0, 1, 2, 3, 2, 5, 6, 2, 8, 9, 0, 11, 12, 0, 14, 15)
        private val SIDES = intArrayOf(1, -1)

        /** How high the hips are on a bench */
        private const val SEAT = .575f

        /** Recordings play a little slower than life: nobody is in a hurry here */
        private const val CALM = .92f

        private const val PALM = 2.2f

        private fun length(
            x: Float,
            y: Float,
            z: Float,
        ) = sqrt(x * x + y * y + z * z)

        /** 0..1 with a soft start and a soft end */
        private fun soft(x: Float): Float {
            val c = x.coerceIn(0f, 1f)
            return c * c * c * (c * (c * 6 - 15) + 10)
        }
    }
}
