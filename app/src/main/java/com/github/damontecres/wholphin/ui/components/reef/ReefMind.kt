package com.github.damontecres.wholphin.ui.components.reef

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Something in the tank that is worth looking at */
class ReefSight {
    var x = 0f
    var y = 0f
    var z = 0f

    /** Metres long; 0 = not there right now */
    var size = 0f

    fun set(
        x: Float,
        y: Float,
        z: Float,
        size: Float,
    ) {
        this.x = x
        this.y = y
        this.z = z
        this.size = size
    }
}

/**
 * What one visitor looks at, and what their hands are busy with. Hands stay down unless there is a reason:
 * pointing at a fish they really look at, a photo, a phone, a child, a stroller, somebody's hand.
 */
internal class ReefMind(
    private val me: ReefGuest,
    seed: Int,
) {
    val dice = Random(seed)

    /** They came along with these, and maybe they talk a lot */
    var party: ReefParty? = null
    var chatty = false

    // Where the eyes want to go, seen from where the body faces. [sees] = there is something to look at
    var sees = false
        private set
    var eyeYaw = 0f
        private set
    var eyeUp = 0f
        private set

    /** The same, but seen from the room */
    var eyeRoom = 0f
        private set

    /** For each hand: does it reach for something, where is that (on the person's own shape), does it point */
    val reaching = BooleanArray(2)
    val reachTo = FloatArray(6)
    val points = BooleanArray(2)

    /** How many seconds a hand takes to get there */
    var quick = USUAL
        private set

    /** For how long they have been doing what they do now */
    var acting = 0f

    private var sight: ReefSight? = null
    private var friend: ReefGuest? = null

    /** For how much longer they look at the same thing */
    private var watch = 0f

    fun step(
        sights: List<ReefSight>,
        dt: Float,
    ) {
        for (s in 0..1) {
            reaching[s] = false
            points[s] = false
        }
        quick = USUAL
        watch -= dt
        if (watch <= 0f) choose(sights)
        val other = friend
        if (other != null) {
            aim(other.x - me.x, other.height * .9f - eyes, other.z - me.z)
            // Whoever is looked at for a while looks back
            val mind = other.mind
            if (chatty && watch > .8f && other.looking && mind.friend == null && mind.watch < 4f) {
                mind.friend = me
                mind.watch = watch - .3f
            }
        } else {
            see()
        }
        hold()
        if (me.looking) {
            acting += dt
            act()
        }
    }

    /** A child on the shoulders looks at the same fish and holds on to the head in front of it */
    fun ride(on: ReefGuest) {
        sight = on.mind.sight
        me.x = on.x
        me.z = on.z
        me.yaw = on.yaw
        see()
        val lap = me.body.rest(ReefBody.HIPS, 1) + .15f
        for (s in 0..1) own(s, side(s) * .07f, lap, .17f)
    }

    private val eyes
        get() =
            when {
                me.rolls || me.pose.sits -> 1.2f
                me.pose == ReefPose.FLOOR -> .85f
                me.pose == ReefPose.RIDE -> 1.9f
                else -> me.height * .93f
            }

    // ---- Looking

    private fun choose(sights: List<ReefSight>) {
        friend = null
        watch = 3.5f + dice.nextFloat() * 7f
        val mates = party?.members.orEmpty().filter { it !== me && hypot(it.x - me.x, it.z - me.z) < 1.9f }
        val shared = mates.firstOrNull()?.mind?.sight
        if (mates.isNotEmpty() && dice.nextFloat() < if (chatty) .30f else .17f) {
            friend = mates.random(dice)
            watch = 1.3f + dice.nextFloat() * 2.2f
        } else if (shared != null && dice.nextFloat() < .5f) {
            sight = shared
        } else {
            sight = sights.filter { it.size > 0f }.maxByOrNull { interest(it) }
        }
        // Whoever walks past mostly looks where they go
        if (!me.looking && dice.nextFloat() < .45f) sight = null
    }

    /** Big and near things draw the eye, with some luck */
    private fun interest(s: ReefSight): Float {
        val outside = if (abs(s.x) > s.z / ReefTank.WIDE) 5f else 0f
        return s.size / hypot(s.x - me.x, s.z - me.z) * 6f - abs(s.x - me.x) * .22f + dice.nextFloat() * 2.2f - outside
    }

    private fun see() {
        val s = sight
        if (s != null && s.size > 0f && abs(s.x - me.x) < 9f) aim(s.x - me.x, s.y - eyes, s.z - me.z) else sees = false
    }

    private fun aim(
        dx: Float,
        dy: Float,
        dz: Float,
    ) {
        sees = true
        eyeRoom = atan2(dx, dz)
        val turn = (eyeRoom - me.yaw) / TURN
        eyeYaw = (turn - floor(turn + .5f)) * TURN
        eyeUp = atan2(dy, hypot(dx, dz))
    }

    // ---- Hands

    /** Things they hold on to, also while they walk */
    private fun hold() {
        if (me.prop == ReefProp.STROLLER) both(.17f, .90f, .36f)
        if (me.prop == ReefProp.CANE) own(1, -.27f, .79f, .15f + .10f * me.walk * sin(me.clock * 3.1f))
        if (me.rider != null) both(.125f, me.body.rest(ReefBody.NECK, 1) - .21f, .23f)
        if (me.balloon) own(1, -.20f, me.body.rest(ReefBody.CHEST, 1) - .02f, .17f)
    }

    private fun act() {
        when (me.pose) {
            ReefPose.POINT -> {
                point()
            }

            ReefPose.PHOTO -> {
                photo()
            }

            ReefPose.PHONE, ReefPose.SIT_PHONE -> {
                phone()
            }

            ReefPose.POCKETS -> {
                both(.20f, .80f, .055f)
            }

            ReefPose.HUG -> {
                hug()
            }

            ReefPose.HAND -> {
                holdHands()
            }

            else -> {}
        }
    }

    /** Only at something they really see, for a moment, and then the arm goes down again */
    private fun point() {
        val s = sight
        if (acting > 5f) me.pose = ReefPose.LOOK
        if (s == null || !sees || friend != null || acting !in 1.2f..4.6f || abs(eyeYaw) > .9f) return
        watch = max(watch, 1.2f)
        val hand = if (s.x > me.x) 0 else 1
        val shoulder = if (hand == 0) ReefBody.ARM_A else ReefBody.ARM_B
        val x = me.x + side(hand) * .17f * me.tall
        val y = me.body.rest(shoulder, 1) * me.tall
        val dx = s.x - x
        val dy = s.y - y
        val dz = s.z - me.z
        val arm = me.body.armLength(shoulder) * me.tall * .965f
        val far = sqrt(dx * dx + dy * dy + dz * dz)
        room(hand, x + dx / far * arm, y + (dy / far).coerceIn(-.1f, .62f) * arm, me.z + dz / far * arm)
        points[hand] = true
        quick = .75f
    }

    private fun photo() {
        if (acting > 7.5f) {
            me.pose = ReefPose.LOOK
            return
        }
        friend = null
        val yaw = eyeYaw.coerceIn(-.6f, .6f)
        val y = me.body.rest(ReefBody.NECK, 1) + .02f + (eyeUp * .5f).coerceIn(0f, .3f) * .3f
        for (s in 0..1) {
            val o = side(s) * .055f
            own(s, o * cos(yaw) + .36f * sin(yaw), y, .36f * cos(yaw) - o * sin(yaw))
        }
        quick = 1f
    }

    private fun phone() {
        val sits = me.pose == ReefPose.SIT_PHONE
        if (acting > 14f) {
            me.pose = if (sits) ReefPose.SIT else ReefPose.LOOK
            return
        }
        val low = if (sits) .52f / me.tall - me.body.rest(ReefBody.HIPS, 1) + .06f else 0f
        own(0, .045f, 1.02f + low, .29f)
        own(1, -.05f, .99f + low, .27f)
        sees = true
        eyeYaw = 0f
        eyeUp = -.52f
    }

    private fun hug() {
        val mate = mate() ?: return
        val d = sign(mate.x - me.x)
        room(if (d > 0) 0 else 1, mate.x + d * .07f, mate.height * .775f, mate.z - .16f)
    }

    private fun holdHands() {
        val mate = mate() ?: return
        if (hypot(mate.x - me.x, mate.z - me.z) > 1.05f) return
        val small = min(me.height, mate.height)
        val big = max(me.height, mate.height)
        val y = if (small < big * .8f) (small * .66f + big * .44f) / 2 else big * .455f
        val hand = if (mate.x > me.x) 0 else 1
        room(hand, (me.x + mate.x) / 2 - side(hand) * .02f, y, (me.z + mate.z) / 2 + .05f)
        quick = 1.1f
    }

    /** The one next to them who came along */
    private fun mate() =
        party
            ?.members
            ?.filter { it !== me && it.looking }
            ?.minByOrNull { abs(it.x - me.x) + if (it.pose == ReefPose.HAND) 0f else .5f }

    private fun both(
        x: Float,
        y: Float,
        z: Float,
    ) {
        own(0, x, y, z)
        own(1, -x, y, z)
    }

    /** A place on the person's own shape */
    private fun own(
        hand: Int,
        x: Float,
        y: Float,
        z: Float,
    ) {
        reachTo[hand * 3] = x
        reachTo[hand * 3 + 1] = y
        reachTo[hand * 3 + 2] = z
        reaching[hand] = true
    }

    /** A place in the room */
    private fun room(
        hand: Int,
        x: Float,
        y: Float,
        z: Float,
    ) {
        val dx = (x - me.x) / me.tall
        val dz = (z - me.z) / me.tall
        val c = cos(me.yaw)
        val s = sin(me.yaw)
        own(hand, dx * c - dz * s, y / me.tall, dx * s + dz * c)
    }

    private fun side(hand: Int) = if (hand == 0) 1f else -1f

    private companion object {
        const val USUAL = .85f
        const val TURN = (2 * PI).toFloat()
    }
}
