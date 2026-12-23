package com.github.damontecres.wholphin.ui.components.reef

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES20
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Where the picture is seen from, and how far the light has moved. Worked out anew for every picture */
internal class ReefCamera {
    /** Camera x, camera y, zoom, and how much wider than 16:9 the screen is */
    val cam = FloatArray(4)

    /** How far the two nets of light have drifted */
    val drift = FloatArray(4)
    val rays = FloatArray(4)

    /** Seconds, starting over every 100 full turns: every wave in the shaders comes out even there */
    var clock = 0f
        private set

    fun move(
        t: Double,
        shape: Float,
    ) {
        cam[0] = sin(t * .021).toFloat() * .42f
        cam[1] = sin(t * .029 + 1).toFloat() * .05f
        // Fill the screen: a wider one loses a little top and bottom, a narrower one the sides
        cam[2] = if (shape >= 1f) ZOOM else ZOOM / shape
        cam[3] = shape
        drift[0] = part(t * .0070)
        drift[1] = part(t * .0045)
        drift[2] = part(-t * .0052)
        drift[3] = part(t * .0061)
        rays[0] = part(t * .0016)
        rays[1] = part(t * .0009)
        rays[2] = part(t * .0016 * 1.7)
        clock = (t % CLOCK).toFloat()
    }

    /** Where the window ends and the room begins on the screen (-1..1) */
    val floor get() = (.02f - ReefTank.EYE - cam[1]) * TALL * cam[3] * cam[2] / GLASS + ReefTank.HORIZON

    private fun part(x: Double) = (x - floor(x)).toFloat()

    companion object {
        const val TALL = ReefTank.WIDE * 16f / 9f
        private const val ZOOM = 1.02f
        private const val GLASS = 10f
        private const val CLOCK = 628.3185307
    }
}

/**
 * Draws the [ReefTank] with the graphics chip. All calls must come from one thread with a GL context.
 *
 * How it stays light enough for a slow TV:
 * - The water and the reef are kept as a picture ([ReefBackdrop]) and only a strip of it is redrawn each time.
 * - Near things are drawn first and the backdrop last, so the chip skips every dot that is already covered.
 * - Every animal has a rougher shape for when it is small on the screen, and a school is drawn in one go.
 * - Skins stay packed in the chip's memory, and nothing is made anew while it runs.
 */
class ReefPainter(
    private val assets: AssetManager,
    private val tank: ReefTank,
    private var step: ReefStep,
) {
    private lateinit var animal: ReefProgram
    private lateinit var animalBehind: ReefProgram
    private lateinit var school: ReefProgram
    private lateinit var schoolBehind: ReefProgram
    private lateinit var jelly: ReefProgram
    private lateinit var dot: ReefProgram
    private lateinit var person: ReefProgram
    private lateinit var room: ReefProgram

    private lateinit var animals: Array<Array<ReefMesh>>
    private lateinit var schools: Array<Array<ReefMesh>>
    private lateinit var people: Array<ReefMesh>
    private lateinit var props: Array<ReefMesh>
    private lateinit var skins: IntArray
    private lateinit var shapes: IntArray
    private lateinit var schoolSkins: IntArray
    private lateinit var backdrop: ReefBackdrop
    private lateinit var quad: ReefMesh
    private lateinit var jellyShapes: Array<ReefMesh>
    private lateinit var dots: ReefMesh
    private var dotCount = 0
    private var net = 0
    private var stopped: () -> Boolean = { false }

    private val camera = ReefCamera()
    private val turn = FloatArray(9)
    private val still = FloatArray(ReefBody.JOINTS * 12)
    private val dark = floatArrayOf(.007f, .020f, .034f)

    /** What is in front is drawn first, so what it covers doesn't have to be drawn at all */
    private val nearFirst = tank.animals.sortedBy { it.lane }

    /** Loads everything. Takes a second or two on a slow TV, so it runs behind a black screen */
    fun load(stopped: () -> Boolean = { false }) {
        this.stopped = stopped
        val pictures = ReefPictures(assets, stopped)
        animal = ReefProgram(ReefShaders.ANIMAL_VERTEX, ReefShaders.ANIMAL)
        animalBehind = ReefProgram(ReefShaders.ANIMAL_VERTEX, ReefShaders.ANIMAL, masked = true)
        school = ReefProgram(ReefShaders.SCHOOL_VERTEX, ReefShaders.SCHOOL)
        schoolBehind = ReefProgram(ReefShaders.SCHOOL_VERTEX, ReefShaders.SCHOOL, masked = true)
        jelly = ReefProgram(ReefShaders.JELLY_VERTEX, ReefShaders.JELLY)
        dot = ReefProgram(ReefShaders.DOT_VERTEX, ReefShaders.DOT)
        person = ReefProgram(ReefShaders.PERSON_VERTEX, ReefShaders.PERSON)
        room = ReefProgram(ReefShaders.ROOM_VERTEX, ReefShaders.ROOM)

        val meshes = ReefMeshes(assets.open("${ReefPictures.FOLDER}/meshes.bin").use { it.readBytes() })
        animals = Array(ReefKind.entries.size) { Array(2) { meshes.next(ReefLayout.ANIMAL) } }
        schools = Array(ReefSchoolKind.entries.size) { Array(3) { meshes.next(ReefLayout.SCHOOL, ReefSchool.MOST) } }
        people = Array(ReefPerson.entries.size) { meshes.next(ReefLayout.PERSON) }
        props = Array(ReefProp.entries.size) { meshes.next(ReefLayout.PERSON) }
        quad =
            ReefMesh.plain(floatArrayOf(-1f, -1f, 0f, 0f, 1f, -1f, 0f, 0f, -1f, 1f, 0f, 0f, 1f, 1f, 0f, 0f), intArrayOf(0, 1, 2, 2, 1, 3))
        jellyShapes = arrayOf(jellyShape(1), jellyShape(2))
        dots = dots()

        net = pictures.picture("light", repeats = true)
        skins = IntArray(ReefKind.entries.size) { pictures.skin(ReefKind.entries[it].file) }
        shapes = IntArray(ReefKind.entries.size) { pictures.picture("${ReefKind.entries[it].file}_shape") }
        schoolSkins = IntArray(ReefSchoolKind.entries.size) { pictures.skin(ReefSchoolKind.entries[it].file) }
        backdrop = ReefBackdrop(pictures, meshes, net, quad, half = step.backdrop <= 640)
        val error = GLES20.glGetError()
        check(error == GLES20.GL_NO_ERROR) { "The reef did not load: GL error $error" }
    }

    /** From the next picture on, ask no more of the TV than this step does */
    fun use(step: ReefStep) {
        this.step = step
        tank.step = step
    }

    /**
     * How many milliseconds this TV needs for one picture of [width] x [height]. Draws a few on a hidden
     * canvas, the first ones only to wake the chip up.
     */
    fun trial(
        width: Int,
        height: Int,
    ): Float {
        val canvas = ReefCanvas(width, height, deep = true)
        val dot = ByteBuffer.allocateDirect(4)
        try {
            var start = 0L
            for (i in 0 until TRIAL_WARM + TRIAL) {
                if (stopped()) return 0f
                if (i == TRIAL_WARM) start = System.nanoTime()
                draw(width, height, canvas)
                // Asking for one dot makes us wait until the picture is really finished
                GLES20.glReadPixels(0, 0, 1, 1, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, dot)
            }
            return (System.nanoTime() - start) / 1_000_000f / TRIAL
        } finally {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            canvas.delete()
        }
    }

    /** Draws the tank as it is now, on the screen */
    fun draw(
        width: Int,
        height: Int,
    ) = draw(width, height, null)

    private fun draw(
        width: Int,
        height: Int,
        canvas: ReefCanvas?,
    ) {
        camera.move(tank.time, width.toFloat() / height / (16f / 9f))
        val by = min(1f, step.backdrop / max(width, height).toFloat())
        backdrop.fit((width * by).roundToInt(), (height * by).roundToInt(), step.strips, by == 1f, camera)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClearDepthf(1f)
        backdrop.work(camera)

        // Clearing also tells the chip that the last picture isn't needed, which saves it copying it back in
        GLES20.glDepthMask(true)
        if (canvas == null) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        } else {
            canvas.begin()
        }
        GLES20.glViewport(0, 0, width, height)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glDisable(GLES20.GL_BLEND)
        people(flipped = false)
        room()
        if (step.reflections) {
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            people(flipped = true)
            GLES20.glDisable(GLES20.GL_BLEND)
        }
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        animals(width, height)
        schools(width, height)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glDepthMask(false)
        backdrop.show()
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        jellies(width)
        dots(width)
    }

    // ---- Animals

    /** Only things behind a slice of reef and low enough need to look at the mask */
    private fun behindReef(
        lane: Float,
        bottom: Float,
        z: Float,
    ): FloatArray? {
        val low = (bottom - ReefTank.EYE - camera.cam[1]) * ReefCamera.TALL / z + ReefTank.HORIZON
        return when {
            lane < 13.5f -> null
            lane < 19f -> if (low < -.58f) BEHIND_FRONT else null
            lane < 27.5f -> if (low < -.34f) BEHIND_NEAR else null
            else -> if (low < -.09f) BEHIND_FAR else null
        }
    }

    /** How big something looks on the screen, in dots; what is deep in the water counts for less */
    private fun looks(
        size: Float,
        z: Float,
        width: Int,
    ) = size * ReefTank.WIDE / z * width / 2 * exp(-max(0f, z - 10f) * .031f)

    private fun begin(
        p: ReefProgram,
        width: Int,
        height: Int,
        masked: Boolean,
    ) {
        p.use()
        p.int("uTex", 0)
        p.four("uCam", camera.cam)
        if (masked) {
            p.int("uMask", 3)
            p.set("uPixel", 1f / width, 1f / height)
            ReefPictures.bind(3, backdrop.mask)
        }
    }

    private fun animals(
        width: Int,
        height: Int,
    ) {
        ReefPictures.bind(1, net)
        for (behind in 0..1) {
            val p = if (behind == 1) animalBehind else animal
            var begun = false
            for (i in nearFirst.indices) {
                val a = nearFirst[i]
                if (a.away || ReefTank.outOfSight(a.x, a.z, a.length * .66f)) continue
                val hide = behindReef(a.lane, a.y - a.length * .3f, a.z)
                if ((hide != null) != (behind == 1)) continue
                if (!begun) {
                    begun = true
                    begin(p, width, height, behind == 1)
                    p.int("uNet", 1)
                    p.int("uShape", 2)
                    p.four("uOff", camera.drift)
                }
                hide?.let { p.three("uHides", it) }
                animal(p, a, width)
            }
        }
        GLES20.glFrontFace(GLES20.GL_CCW)
    }

    private fun animal(
        p: ReefProgram,
        a: ReefAnimal,
        width: Int,
    ) {
        val k = a.kind
        val way = a.way.toFloat()
        val cr = cos(a.roll)
        val sr = sin(a.roll)
        val cp = cos(a.climb)
        val sp = sin(a.climb)
        val cy = cos(a.yaw)
        val sy = sin(a.yaw)
        // Roll, climb, then a little toward or away from the window. Column by column
        turn[0] = way * cy * cp
        turn[1] = sp
        turn[2] = sy * cp
        turn[3] = way * (-cy * sp * cr - sy * sr)
        turn[4] = cp * cr
        turn[5] = -sy * sp * cr + cy * sr
        turn[6] = way * (cy * sp * sr - sy * cr)
        turn[7] = -cp * sr
        turn[8] = sy * sp * sr + cy * cr
        p.turn("uTurn", turn)
        p.set("uWay", way)
        p.set("uAt", a.x, a.y, a.z, a.length)
        p.set("uWave", k.waveSize, k.waves, a.beat, 0f)
        p.set("uWing", k.wingReach, a.wing, k.wingCurl, k.wingLift)
        p.set("uBump", k.bump)
        ReefPictures.bind(0, skins[k.ordinal])
        ReefPictures.bind(2, shapes[k.ordinal])
        // Only the side you can see. A fish that swims the other way is a mirror image
        GLES20.glFrontFace(if (a.way > 0) FACES_RIGHT else FACES_LEFT)
        animals[k.ordinal][if (looks(a.length, a.z, width) > FINE_ANIMAL * step.rough) 0 else 1].draw()
    }

    private fun schools(
        width: Int,
        height: Int,
    ) {
        for (behind in 0..1) {
            val p = if (behind == 1) schoolBehind else school
            var begun = false
            for (i in tank.schools.indices) {
                val s = tank.schools[i]
                val count = tank.shown(s)
                if (count == 0 || ReefTank.outOfSight(s.x, s.z, s.reach)) continue
                val hide = behindReef(s.z, s.y - s.low, s.z)
                if ((hide != null) != (behind == 1)) continue
                if (!begun) {
                    begun = true
                    begin(p, width, height, behind == 1)
                }
                hide?.let { p.three("uHides", it) }
                p.four("uAt", s.places, ReefSchool.MOST)
                p.four("uMove", s.moves, ReefSchool.MOST)
                ReefPictures.bind(0, schoolSkins[s.kind.ordinal])
                GLES20.glFrontFace(if (s.way > 0) FACES_RIGHT else FACES_LEFT)
                val size = looks(s.size, s.z, width) / step.rough
                val shape =
                    if (size > FINE_SCHOOL) {
                        0
                    } else if (size > ROUGH_SCHOOL) {
                        1
                    } else {
                        2
                    }
                schools[s.kind.ordinal][shape].draw(count)
            }
        }
        GLES20.glFrontFace(GLES20.GL_CCW)
    }

    private fun jellies(width: Int) {
        jelly.use()
        jelly.four("uCam", camera.cam)
        jelly.set("uT", camera.clock)
        for (i in tank.jellies.indices) {
            val j = tank.jellies[i]
            if (!tank.shown(j) || ReefTank.outOfSight(j.x, j.z, j.size * 2)) continue
            jelly.set("uAt", j.x, j.y, j.z, j.beat)
            jelly.set("uTilt", j.tilt)
            jelly.set("uGolden", if (j.golden) 1f else 0f)
            if (j.golden) {
                jelly.set("uKind", j.size, .82f, 5.2f, 7.5f)
                jelly.set("uBody", 1f, .62f, .25f)
                jelly.set("uGlow", 1f, .86f, .70f)
            } else {
                jelly.set("uKind", j.size, .62f, 1.5f, 1.15f)
                jelly.set("uBody", .62f, .80f, 1f)
                jelly.set("uGlow", 1f, .66f, .92f)
            }
            jellyShapes[if (looks(j.size, j.z, width) > FINE_JELLY * step.rough) 0 else 1].draw()
        }
    }

    private fun dots(width: Int) {
        dot.use()
        dot.four("uCam", camera.cam)
        dot.set("uT", camera.clock)
        dot.set("uPx", width * ReefTank.WIDE / 2)
        dots.points(dotCount)
    }

    // ---- The room

    private fun room() {
        ReefPictures.bind(1, net)
        room.use()
        room.int("uNet", 1)
        room.set("uBase", camera.floor)
        room.four("uOff", camera.drift)
        quad.draw()
    }

    private fun people(flipped: Boolean) {
        person.use()
        person.four("uCam", camera.cam)
        person.set("uFlip", if (flipped) -1f else 1f)
        person.set("uRim", if (flipped) 0f else 1f)
        person.set("uDark", dark[0], dark[1], dark[2], if (flipped) .5f else 1f)
        val crowd = tank.crowd
        for (i in crowd.benches.indices) prop(ReefProp.BENCH, crowd.benches[i].x, 0f, crowd.benches[i].z, 0f)
        for (i in crowd.guests.indices) {
            val g = crowd.guests[i]
            if (abs(g.x) < ReefCrowd.edge(g.z)) guest(g, flipped)
        }
    }

    private fun guest(
        g: ReefGuest,
        flipped: Boolean,
    ) {
        val sy = sin(g.yaw)
        val cy = cos(g.yaw)
        body(g, g.x, 0f, g.z, g.yaw)
        when (g.prop) {
            ReefProp.STROLLER -> {
                prop(ReefProp.STROLLER, g.x + sy * .52f, 0f, g.z + cy * .52f, g.yaw, 1.08f)
            }

            ReefProp.CHAIR -> {
                prop(ReefProp.CHAIR, g.x, 0f, g.z, g.yaw, 1.05f)
            }

            ReefProp.CANE -> {
                val high = hand(g, ReefBody.HAND_B, 1)
                val x = hand(g, ReefBody.HAND_B, 0) + sy * .06f
                prop(ReefProp.CANE, x, high, hand(g, ReefBody.HAND_B, 2) + cy * .06f, g.yaw, max(.5f, high / .88f))
            }

            else -> {}
        }
        if (g.balloon) {
            val tip = .10f * sin(g.clock * .6f) - .25f * g.walk
            val turned = .1f * sin(g.clock * .4f)
            prop(ReefProp.BALLOON, hand(g, ReefBody.HAND_B, 0), hand(g, ReefBody.HAND_B, 1), hand(g, ReefBody.HAND_B, 2), turned, 1f, tip)
        }
        // It comes out of the pocket while the hands go up
        if (g.pose.holdsPhone && g.looking && g.mind.acting > .75f) phone(g, cy, flipped)
        g.rider?.let {
            val back = g.body.rest(ReefBody.NECK, 2) - .085f
            val high = g.body.rest(ReefBody.NECK, 1) * g.tall + .075f - it.body.rest(0, 1) * it.tall
            body(it, g.x + sy * back, high, g.z + cy * back, g.yaw)
        }
    }

    /** A phone in the hand, with the light of its screen on it */
    private fun phone(
        g: ReefGuest,
        cy: Float,
        flipped: Boolean,
    ) {
        val photo = g.pose == ReefPose.PHOTO
        val other = if (photo) ReefBody.HAND_A else ReefBody.HAND_B
        val x = (hand(g, ReefBody.HAND_A, 0) + hand(g, other, 0)) / 2
        val y = (hand(g, ReefBody.HAND_A, 1) + hand(g, other, 1)) / 2 + if (photo) .13f else .09f
        val z = (hand(g, ReefBody.HAND_A, 2) + hand(g, other, 2)) / 2 + cy * .03f
        val size = if (photo) 1.3f else 1.05f
        val tip = if (photo) 0f else -.55f
        prop(ReefProp.PHONE, x, y, z + .012f, g.yaw, size * 1.14f, tip)
        if (flipped) return
        person.set("uDark", .42f, .80f, .93f, 1f)
        prop(ReefProp.PHONE, x, y, z - .006f, g.yaw, size * .95f, tip)
        person.set("uDark", dark[0], dark[1], dark[2], 1f)
    }

    /** Where a hand is in the room: 0 = x, 1 = y, 2 = z */
    private fun hand(
        g: ReefGuest,
        joint: Int,
        axis: Int,
    ): Float {
        if (axis == 1) return g.body.place(joint, 1)
        val x = g.body.place(joint, 0)
        val z = g.body.place(joint, 2)
        return if (axis == 0) g.x + x * cos(g.yaw) + z * sin(g.yaw) else g.z - x * sin(g.yaw) + z * cos(g.yaw)
    }

    private fun body(
        g: ReefGuest,
        x: Float,
        y: Float,
        z: Float,
        yaw: Float,
    ) {
        person.four("uBones", g.body.bones, ReefBody.JOINTS * 3)
        person.set("uAt", x, y, z, yaw)
        people[g.person.ordinal].draw()
    }

    private fun prop(
        what: ReefProp,
        x: Float,
        y: Float,
        z: Float,
        yaw: Float,
        size: Float = 1f,
        tip: Float = 0f,
    ) {
        // One bone that only makes it bigger and tips it over
        still[0] = size
        still[5] = cos(tip) * size
        still[6] = -sin(tip) * size
        still[9] = sin(tip) * size
        still[10] = cos(tip) * size
        person.four("uBones", still, 3)
        person.set("uAt", x, y, z, yaw)
        props[what.ordinal].draw()
    }

    companion object {
        /** Animals, school fish and jellyfish that look smaller than this many dots get their rougher shapes */
        private const val FINE_ANIMAL = 200f
        private const val FINE_SCHOOL = 40f
        private const val ROUGH_SCHOOL = 22f
        private const val FINE_JELLY = 24f

        private const val TRIAL_WARM = 6
        private const val TRIAL = 6

        private const val FACES_RIGHT = GLES20.GL_CW
        private const val FACES_LEFT = GLES20.GL_CCW

        private val BEHIND_FRONT = floatArrayOf(1f, 0f, 0f)
        private val BEHIND_NEAR = floatArrayOf(0f, 1f, 0f)
        private val BEHIND_FAR = floatArrayOf(0f, 0f, 1f)

        /** Every jellyfish is this one shape; the shader gives it its form. Part, angle, along, across */
        private fun jellyShape(rough: Int): ReefMesh {
            val corners = ArrayList<Float>()
            val order = ArrayList<Int>()

            fun grid(
                around: Int,
                along: Int,
                corner: (Float, Float) -> FloatArray,
            ) {
                val from = corners.size / 4
                for (i in 0..around) for (j in 0..along) corners += corner(i / around.toFloat(), j / along.toFloat()).asList()
                for (i in 0 until around) {
                    for (j in 0 until along) {
                        val a = from + i * (along + 1) + j
                        order += listOf(a, a + along + 1, a + 1, a + 1, a + along + 1, a + along + 2)
                    }
                }
            }
            val round = 6.2831855f
            repeat(24 / rough) { n -> grid(9, 1) { u, v -> floatArrayOf(3f, (n + .5f) * rough / 24 * round, u, v * 2 - 1) } }
            repeat(6) { n -> grid(22 / rough, 2) { u, v -> floatArrayOf(2f, n / 6f * round + .3f, u, v * 2 - 1) } }
            grid(32 / rough, 4) { u, v -> floatArrayOf(1f, u * round, v, 0f) }
            grid(48 / rough, 9 / rough) { u, v -> floatArrayOf(0f, u * round, v, 0f) }
            return ReefMesh.plain(corners.toFloatArray(), order.toIntArray())
        }

        /** Where bubbles rise: x, height, distance, how many */
        private val VENTS =
            arrayOf(
                floatArrayOf(-6.9f, .4f, 13.4f, 26f),
                floatArrayOf(6.6f, .3f, 13.6f, 22f),
                floatArrayOf(3.4f, .1f, 17.6f, 18f),
                floatArrayOf(-9.5f, 1.2f, 17.6f, 18f),
            )
        private const val SPECKS = 420

        /** The aquarium as one still picture (1280 wide), for a TV whose graphics chip can't run it */
        fun still(assets: AssetManager): Bitmap =
            assets.open("${ReefPictures.FOLDER}/still.webp").use {
                checkNotNull(BitmapFactory.decodeStream(it)) { "Could not read the still aquarium" }
            }
    }

    /** Bubbles and drifting specks: x, y, z, luck. Below nothing = a bubble */
    private fun dots(): ReefMesh {
        val r = Random(77)
        val all = ArrayList<Float>()
        repeat(SPECKS) {
            all +=
                listOf(
                    r.nextFloat() * 28 - 14,
                    r.nextFloat() * 12,
                    10.6f + 13 * r.nextFloat() * r.nextFloat(),
                    .001f + r.nextFloat() * .99f,
                )
        }
        for (v in VENTS) {
            repeat(v[3].toInt()) {
                all +=
                    listOf(v[0] + (r.nextFloat() - .5f) * .16f, v[1], v[2] + (r.nextFloat() - .5f) * .16f, -(.001f + r.nextFloat() * .99f))
            }
        }
        dotCount = all.size / 4
        return ReefMesh.plain(all.toFloatArray(), IntArray(0))
    }
}
