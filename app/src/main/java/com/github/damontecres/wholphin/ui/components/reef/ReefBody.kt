package com.github.damontecres.wholphin.ui.components.reef

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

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
 * The moving skeleton of one visitor. Every pose is a turn for each joint; the body eases from the pose
 * it has to the pose it wants, so nobody snaps from one to the next. Makes nothing anew while moving.
 */
class ReefBody(
    private val frame: ReefFrame,
) {
    /** Three rows of four numbers per joint, ready for the graphics chip */
    val bones = FloatArray(JOINTS * 12)
    var lift = 0f
        private set

    private val want = FloatArray(JOINTS * 3)
    private val have = FloatArray(JOINTS * 3)
    private val turned = FloatArray(9)
    private val slope = FloatArray(9)
    private val part = FloatArray(9)
    private var started = false
    private var drop = 0f
    private var seat = NO_SEAT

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

    private fun set(
        joint: Int,
        x: Float,
        y: Float,
        z: Float,
    ) {
        want[joint * 3] = x
        want[joint * 3 + 1] = y
        want[joint * 3 + 2] = z
    }

    private fun lean(
        joint: Int,
        axis: Int,
        by: Float,
    ) {
        want[joint * 3 + axis] += by
    }

    /** One arm: [side] 1 is their left on our right. Shoulder (x, y, z), elbow, wrist */
    private fun arm(
        side: Int,
        x: Float,
        y: Float,
        z: Float,
        elbow: Float,
        elbowTurn: Float = 0f,
        elbowRoll: Float = 0f,
        wrist: Float = 0f,
    ) {
        val up = if (side > 0) ARM_A else ARM_B
        set(up, x, y, z)
        set(up + 1, elbow, elbowTurn, elbowRoll)
        set(up + 2, wrist, 0f, 0f)
    }

    private fun arms(
        x: Float,
        out: Float,
        elbow: Float,
        wrist: Float = 0f,
        elbowRoll: Float = 0f,
    ) {
        arm(1, x, 0f, -out, elbow, elbowRoll = elbowRoll, wrist = wrist)
        arm(-1, x, 0f, out, elbow, elbowRoll = -elbowRoll, wrist = wrist)
    }

    private fun legs(
        hip: Float,
        knee: Float,
        foot: Float,
        apart: Float = 0f,
    ) {
        for (side in SIDES) {
            val leg = if (side > 0) LEG_A else LEG_B
            set(leg, hip, 0f, side * apart)
            set(leg + 1, knee, 0f, 0f)
            set(leg + 2, foot, 0f, 0f)
        }
    }

    internal fun follow(
        g: ReefGuest,
        dt: Float,
    ) {
        val walking = if (g.rolls) 0f else g.walk
        decide(g, walking)
        val ease = if (started) min(1f, dt * if (walking > .3f) 16f else 3.4f) else 1f
        for (i in have.indices) have[i] += (want[i] - have[i]) * ease
        lift += (drop - lift) * ease
        started = true
        bend(g.tall)
    }

    private fun wave(x: Float) = sin(x)

    /** 0..1, mostly at one of the ends */
    private fun now(
        x: Float,
        sharp: Float,
        plus: Float = 0f,
    ) = (sin(x) * sharp + plus).coerceIn(0f, 1f)

    private fun decide(
        g: ReefGuest,
        walking: Float,
    ) {
        val t = g.clock
        val breath = wave(t * 1.5f) * .012f
        val sway = wave(t * .37f + g.luck) * .03f
        val up = .16f + .12f * wave(t * .13f + g.luck * 3)
        // Standing, arms down, looking up at the tank
        for (side in SIDES) {
            arm(side, .10f + breath, 0f, -side * .54f, -.18f)
            val leg = if (side > 0) LEG_A else LEG_B
            set(leg, 0f, 0f, -side * .055f + sway)
            set(leg + 1, 0f, 0f, 0f)
            set(leg + 2, 0f, 0f, side * .055f - sway)
        }
        set(HIPS, 0f, 0f, 0f)
        set(BELLY, .02f, 0f, -sway * .7f)
        set(CHEST, breath, .05f * wave(t * .23f), 0f)
        set(NECK, -up * .4f, 0f, 0f)
        set(HEAD, -up * .8f, .34f * wave(t * .19f + g.luck) * wave(t * .071f), .05f * wave(t * .3f))
        drop = 0f
        seat = NO_SEAT
        val pose = if (g.prop == ReefProp.STROLLER) ReefPose.PUSH else g.pose
        val always = pose == ReefPose.CARRY || pose == ReefPose.PUSH || pose == ReefPose.RIDE
        if (walking < .5f || always) act(g, pose, t, up)
        if (walking > .01f && pose != ReefPose.RIDE) step(g, pose, walking)
        if (g.rolls) {
            legs(-1.50f, 1.46f, 0f, .08f)
            seat = .56f
        }
        if (seat >= 0f) {
            val chair = g.rolls || pose.sits || pose == ReefPose.WHEEL
            drop = seat * (if (chair) 1f else g.tall * .9f) - rest(HIPS, 1) * g.tall + .02f
        }
    }

    private fun act(
        g: ReefGuest,
        pose: ReefPose,
        t: Float,
        up: Float,
    ) {
        when (pose) {
            ReefPose.LOOK -> {}

            ReefPose.GLASS -> {
                arm(1, -1.75f + .06f * wave(t * .5f), .15f, -.62f, -.50f, wrist = -.35f)
                arm(-1, -1.62f + .06f * wave(t * .43f + 1), -.15f, .62f, -.55f, wrist = -.35f)
                want[BELLY * 3] = .07f
                want[HEAD * 3] = -.34f
            }

            ReefPose.LEAN -> {
                arm(1, -1.45f, .1f, -.45f, -.55f, wrist = -.7f)
                set(BELLY, .10f, 0f, .06f)
                set(LEG_B, .10f, 0f, .05f)
                set(LEG_B + 1, .18f, 0f, 0f)
            }

            ReefPose.POINT, ReefPose.POINT_RIGHT, ReefPose.POINT_LEFT -> {
                val side = if (pose == ReefPose.POINT_RIGHT) 1 else -1
                val k = now(t * .28f, 3f, .4f)
                val out = .54f + (if (pose == ReefPose.POINT) .06f else -.30f) * k
                arm(side, .1f - 2f * k, side * .15f * k, -side * out, -.18f)
                lean(HEAD, 0, -.12f * k)
                if (pose != ReefPose.POINT) lean(HEAD, 1, side * .25f * k)
            }

            ReefPose.WAVE -> {
                val k = now(t * .33f, 4f)
                arm(-1, .1f - .25f * k, 0f, .54f - 1.35f * k, -.18f, elbowRoll = k * (-.9f + .35f * wave(t * 6)))
            }

            ReefPose.PHONE -> {
                arm(1, -.62f, -.22f, -.46f, -1.35f, wrist = -.15f)
                arm(-1, -.55f, .25f, .50f, -1.40f)
                set(HEAD, .30f, 0f, 0f)
                set(NECK, .12f, 0f, 0f)
            }

            ReefPose.PHOTO -> {
                arm(1, -1.95f, -.42f, -.40f, -.45f, wrist = .1f)
                want[HEAD * 3] = -.30f
                want[HEAD * 3 + 1] = 0f
            }

            ReefPose.POCKETS -> {
                arm(1, .34f, 0f, -.40f, -.62f, .1f, .25f)
                arm(-1, .34f, 0f, .40f, -.62f, -.1f, -.25f)
            }

            ReefPose.CANE -> {
                arm(-1, -.20f, 0f, .50f, -.45f)
                want[BELLY * 3] = .13f
                want[HEAD * 3] = -.30f
            }

            ReefPose.HAND_RIGHT -> {
                arm(1, -.02f, 0f, -.30f, -.16f)
            }

            ReefPose.HAND_LEFT -> {
                arm(-1, -.05f, 0f, if (g.person.child) .02f else .30f, -.14f)
            }

            ReefPose.HUG -> {
                arm(1, .28f, -.2f, .20f, -.30f, elbowRoll = .75f)
                want[CHEST * 3 + 2] = -.03f
                want[HEAD * 3 + 2] = -.12f
            }

            ReefPose.REST_HEAD -> {
                set(BELLY, .02f, 0f, .06f)
                set(HEAD, -up * .5f, .1f, .30f)
                arm(1, -.05f, 0f, -.62f, -.5f)
            }

            ReefPose.CROUCH -> {
                legs(-1.62f, 2.25f, -.55f, .12f)
                set(LEG_B, -1.0f, 0f, -.10f)
                set(LEG_B + 1, 2.35f, 0f, 0f)
                set(LEG_B + 2, -.2f, 0f, 0f)
                drop = bent(-1.62f, 2.25f, g.tall)
                set(BELLY, .34f, 0f, 0f)
                val k = now(t * .24f, 3f)
                arm(-1, -.6f - 1.1f * k, 0f, .5f, -.7f + .5f * k)
                arm(1, -.7f, 0f, -.5f, -.8f)
                want[HEAD * 3] = -.45f
            }

            ReefPose.HOP -> {
                val k = if (wave(t * .5f) > .2f) abs(wave(t * 5.4f)) else 0f
                drop = .10f * k
                legs(-.22f * (1 - k), .45f * (1 - k), -.2f * (1 - k))
                arms(-1.9f * k - .2f, .5f, -.5f)
            }

            ReefPose.CARRY -> {
                arms(-.50f, .50f, -1.80f, elbowRoll = .10f)
            }

            ReefPose.PUSH -> {
                arms(-.62f, .50f, -.72f)
            }

            ReefPose.RIDE -> {
                legs(-1.42f, 1.35f, 0f, .14f)
                arms(-1.0f, .5f, -.8f)
                if (wave(t * .17f) > .55f) arm(-1, -2.1f, 0f, .5f, -.1f)
            }

            ReefPose.FLOOR, ReefPose.FLOOR_BACK -> {
                for (side in SIDES) {
                    val leg = if (side > 0) LEG_A else LEG_B
                    set(leg, -1.40f, side * .78f, 0f)
                    set(leg + 1, .10f, 0f, if (side > 0) -2.15f else 2.0f)
                    set(leg + 2, .5f, 0f, 0f)
                }
                seat = .13f
                if (pose == ReefPose.FLOOR_BACK) {
                    arms(.62f, .42f, -.05f, wrist = .7f)
                    set(BELLY, -.22f, 0f, 0f)
                } else {
                    arms(-.42f, .42f, -.75f)
                    set(BELLY, .14f, 0f, 0f)
                }
                want[HEAD * 3] = -.36f - up
            }

            else -> {
                sit(g, pose, t, up)
            }
        }
    }

    private fun sit(
        g: ReefGuest,
        pose: ReefPose,
        t: Float,
        up: Float,
    ) {
        // Children let their legs swing
        legs(-1.50f, if (g.person.child) 1.25f + .15f * wave(t * 1.6f) else 1.46f, 0f, .10f)
        seat = .545f
        set(BELLY, .04f, 0f, 0f)
        arms(-.42f, .50f, -.78f, elbowRoll = .1f)
        want[HEAD * 3] = -.22f - up
        when (pose) {
            ReefPose.SIT_FORWARD -> {
                set(BELLY, .42f, 0f, 0f)
                arm(1, -.55f, 0f, -.52f, -1.15f, .3f, .3f)
                arm(-1, -.55f, 0f, .52f, -1.15f, -.3f, -.3f)
                want[HEAD * 3] = -.55f
            }

            ReefPose.SIT_PHONE -> {
                arm(1, -.62f, -.1f, -.5f, -1.35f)
                arm(-1, -.55f, .1f, .5f, -1.4f)
                set(HEAD, .30f, 0f, 0f)
            }

            ReefPose.SIT_LEAN -> {
                set(BELLY, .04f, 0f, .09f)
                set(HEAD, -.2f, .1f, .30f)
            }

            ReefPose.SIT_ARM -> {
                arm(1, .30f, -.1f, .20f, -.25f, elbowRoll = .70f)
            }

            else -> {}
        }
    }

    /** Walking, mixed in as much as they walk */
    private fun step(
        g: ReefGuest,
        pose: ReefPose,
        walking: Float,
    ) {
        val hold = g.prop == ReefProp.STROLLER || pose == ReefPose.CARRY
        for (side in SIDES) {
            val at = g.stride + if (side > 0) 0f else PI.toFloat()
            val swing = sin(at)
            val knee = max(0f, sin(at + 1.45f))
            val leg = if (side > 0) LEG_A else LEG_B
            set(leg, (-.33f * swing - .05f) * walking, 0f, want[leg * 3 + 2] * (1 - walking))
            set(leg + 1, (.07f + .70f * knee) * walking, 0f, 0f)
            set(leg + 2, (.24f * swing - .12f * knee) * walking, 0f, 0f)
            if (!hold) {
                val arm = if (side > 0) ARM_A else ARM_B
                lean(arm, 0, (.10f + .27f * swing) * walking)
                lean(arm + 1, 0, -.10f * walking)
            }
        }
        lean(BELLY, 0, .04f * walking)
        drop += (.018f * abs(sin(g.stride)) - .012f) * walking
    }

    /** How far the body drops when the legs bend and the feet stay flat */
    private fun bent(
        hip: Float,
        knee: Float,
        tall: Float,
    ): Float {
        val thigh = abs(rest(LEG_A, 1) - rest(LEG_A + 1, 1))
        val shin = abs(rest(LEG_A + 1, 1) - rest(LEG_A + 2, 1))
        return (rest(LEG_A + 2, 1) + shin * cos(hip + knee) + thigh * cos(hip) - rest(LEG_A, 1)) * tall
    }

    /** From the turns of the joints to where every bone is, from the hips outward */
    private fun bend(tall: Float) {
        for (b in 0 until JOINTS) {
            turn(turned, have[b * 3], have[b * 3 + 1], have[b * 3 + 2])
            // The lower arms hang at a slant, so they turn around their own length
            val slant =
                if (b == ARM_A + 1 || b == ARM_A + 2) {
                    SLANT
                } else if (b == ARM_B + 1 || b == ARM_B + 2) {
                    -SLANT
                } else {
                    0f
                }
            if (slant != 0f) {
                turn(slope, 0f, 0f, -slant)
                times(turned, slope, part)
                turn(slope, 0f, 0f, slant)
                times(slope, part, turned)
            }
            val jx = rest(b, 0)
            val jy = rest(b, 1)
            val jz = rest(b, 2)
            val parent = PARENTS[b]
            val to = b * 12
            for (row in 0..2) {
                val r = row * 3
                val shift = rest(b, row) - turned[r] * jx - turned[r + 1] * jy - turned[r + 2] * jz
                bones[to + row * 4] = turned[r]
                bones[to + row * 4 + 1] = turned[r + 1]
                bones[to + row * 4 + 2] = turned[r + 2]
                bones[to + row * 4 + 3] = shift
            }
            if (parent >= 0) join(parent * 12, to)
        }
        for (i in bones.indices) bones[i] *= tall
    }

    /** bones[to] = bones[from] x bones[to] */
    private fun join(
        from: Int,
        to: Int,
    ) {
        for (col in 0..3) {
            val x = bones[to + col]
            val y = bones[to + 4 + col]
            val z = bones[to + 8 + col]
            for (row in 0..2) {
                val f = from + row * 4
                bones[to + row * 4 + col] = bones[f] * x + bones[f + 1] * y + bones[f + 2] * z + if (col == 3) bones[f + 3] else 0f
            }
        }
    }

    /** Turns around z, then x, then y */
    private fun turn(
        out: FloatArray,
        x: Float,
        y: Float,
        z: Float,
    ) {
        val a = cos(z)
        val b = sin(z)
        val c = cos(x)
        val d = sin(x)
        val e = cos(y)
        val f = sin(y)
        out[0] = e * a + f * d * b
        out[1] = -e * b + f * d * a
        out[2] = f * c
        out[3] = c * b
        out[4] = c * a
        out[5] = -d
        out[6] = -f * a + e * d * b
        out[7] = f * b + e * d * a
        out[8] = e * c
    }

    private fun times(
        a: FloatArray,
        b: FloatArray,
        out: FloatArray,
    ) {
        for (r in 0..2) {
            for (c in 0..2) out[r * 3 + c] = a[r * 3] * b[c] + a[r * 3 + 1] * b[3 + c] + a[r * 3 + 2] * b[6 + c]
        }
    }

    companion object {
        const val JOINTS = 17
        const val NECK = 3
        const val HAND_A = 7
        const val HAND_B = 10
        private const val HIPS = 0
        private const val BELLY = 1
        private const val CHEST = 2
        private const val HEAD = 4
        private const val ARM_A = 5
        private const val ARM_B = 8
        private const val LEG_A = 11
        private const val LEG_B = 14
        private const val SLANT = .72f
        private const val NO_SEAT = -1f
        private val SIDES = intArrayOf(1, -1)
        private val PARENTS = intArrayOf(-1, 0, 1, 2, 3, 2, 5, 6, 2, 8, 9, 0, 11, 12, 0, 14, 15)
    }
}
