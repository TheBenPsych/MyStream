package com.github.damontecres.wholphin.ui.components.reef

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.opengl.GLES20
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Draws the [ReefTank] with the graphics chip. All calls must come from one thread with a GL context.
 *
 * The reef was modelled and lit in 3D on a computer and saved as finished pictures (assets/reef, made by
 * tools/reef/pack.py), so the TV only slides them past each other, moves the light over them and bends
 * the fish. Nothing is made anew per frame, so there are no pauses to clean up memory.
 */
class ReefPainter(
    private val assets: AssetManager,
    private val tank: ReefTank,
    /** How wide the reef's pictures are loaded; the saved ones are [FULL_LAYER] wide */
    private val layerWidth: Int,
) {
    private class Program(
        vertex: String,
        colour: String,
    ) {
        val id = GLES20.glCreateProgram()
        private val places = HashMap<String, Int>()

        init {
            attach(GLES20.GL_VERTEX_SHADER, vertex)
            attach(GLES20.GL_FRAGMENT_SHADER, colour)
            GLES20.glBindAttribLocation(id, 0, "a")
            GLES20.glBindAttribLocation(id, 1, "b")
            GLES20.glLinkProgram(id)
            val ok = IntArray(1)
            GLES20.glGetProgramiv(id, GLES20.GL_LINK_STATUS, ok, 0)
            check(ok[0] != 0) { "Reef program did not link: ${GLES20.glGetProgramInfoLog(id)}" }
        }

        private fun attach(
            type: Int,
            code: String,
        ) {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, code)
            GLES20.glCompileShader(shader)
            val ok = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { "Reef shader did not compile: ${GLES20.glGetShaderInfoLog(shader)}" }
            GLES20.glAttachShader(id, shader)
            GLES20.glDeleteShader(shader)
        }

        fun use() = GLES20.glUseProgram(id)

        private fun at(name: String): Int = places.getOrPut(name) { GLES20.glGetUniformLocation(id, name) }

        fun int(
            name: String,
            v: Int,
        ) = GLES20.glUniform1i(at(name), v)

        fun set(
            name: String,
            x: Float,
        ) = GLES20.glUniform1f(at(name), x)

        fun set(
            name: String,
            x: Float,
            y: Float,
        ) = GLES20.glUniform2f(at(name), x, y)

        fun set(
            name: String,
            x: Float,
            y: Float,
            z: Float,
        ) = GLES20.glUniform3f(at(name), x, y, z)

        fun set(
            name: String,
            x: Float,
            y: Float,
            z: Float,
            w: Float,
        ) = GLES20.glUniform4f(at(name), x, y, z, w)

        fun rgb(
            name: String,
            v: FloatArray,
        ) = GLES20.glUniform3fv(at(name), 1, v, 0)

        fun four(
            name: String,
            v: FloatArray,
        ) = GLES20.glUniform4fv(at(name), 1, v, 0)
    }

    private class Mesh(
        val corners: Int,
        val order: Int,
        val count: Int,
    )

    private class Skin(
        val body: Int,
        val shape: Int,
        val fin: Int,
    )

    private class Bubble(
        val vent: Int,
        val start: Float,
        val phase: Float,
        val size: Float,
        val luck: Float,
    )

    private class Speck(
        val x: Float,
        val z: Float,
        val d: Float,
        val phase: Float,
        val drift: Float,
    )

    /** The light in the water: day or night */
    private class Light(
        val sun: FloatArray,
        val around: FloatArray,
        val waterA: FloatArray,
        val waterB: FloatArray,
        val rays: FloatArray,
        val bubble: FloatArray,
        val speck: FloatArray,
        val glow: Float,
        val fishNet: Float,
        val reefNet: Float,
        val speckBright: Float,
    )

    private val light = if (tank.night) MOON else SUN
    private val tag = if (tank.night) "n" else "d"

    private lateinit var surface: Program
    private lateinit var rays: Program
    private lateinit var solid: Program
    private lateinit var reef: Program
    private lateinit var soft: Program
    private lateinit var body: Program
    private lateinit var fin: Program
    private lateinit var bubble: Program
    private lateinit var speck: Program

    private lateinit var layers: Array<Mesh>
    private lateinit var bodies: Array<Mesh>
    private val pictures = IntArray(LAYERS.size)
    private var waterMask = 0
    private var reefMask = 0
    private var net = 0
    private lateinit var skins: Array<Skin>

    private val random = Random(12)
    private val bubbles =
        Array(34) { Bubble(it % 3, r(14f), r(9f), .025f + r(1f) * r(1f) * .075f, r(1f)) }
    private val specks =
        Array(60) { Speck((r(1f) - .5f) * 13f, r(6.2f) - .2f, 9f + r(9f), r(9f), .02f + r(.05f)) }
    private val dots = floats(max(bubbles.size, specks.size) * 5)
    private val finShape = floats(FIN_CORNERS * 6)
    private val finOrder =
        ByteBuffer.allocateDirect(12).apply {
            put(byteArrayOf(0, 1, 2, 2, 1, 3, 2, 3, 4, 4, 3, 5))
            position(0)
        }

    private var stopped: () -> Boolean = { false }

    // Set at the start of every frame
    private var camX = 0f
    private var camY = 0f
    private var scaleX = 1f
    private var scaleY = 1f
    private var dotSize = 1f
    private val drift = FloatArray(4)
    private val rayDrift = FloatArray(4)
    private val surfaceDrift = FloatArray(4)

    private fun r(to: Float) = random.nextFloat() * to

    /**
     * Loads everything. Takes a second or so on a slow TV, so it runs behind a black screen. [stopped] is
     * asked before every picture, so someone who presses a button meanwhile doesn't have to wait.
     */
    fun load(stopped: () -> Boolean = { false }) {
        this.stopped = stopped
        surface = Program(ReefShaders.LAYER_VERTEX, ReefShaders.solid(sand = true, rays = true, surface = true))
        rays = Program(ReefShaders.LAYER_VERTEX, ReefShaders.solid(sand = true, rays = true, surface = false))
        solid = Program(ReefShaders.LAYER_VERTEX, ReefShaders.solid(sand = true, rays = false, surface = false))
        reef = Program(ReefShaders.LAYER_VERTEX, ReefShaders.solid(sand = false, rays = false, surface = false))
        soft = Program(ReefShaders.LAYER_VERTEX, ReefShaders.SOFT)
        body = Program(ReefShaders.FISH_VERTEX, ReefShaders.fishColour(fin = false))
        fin = Program(ReefShaders.FIN_VERTEX, ReefShaders.fishColour(fin = true))
        bubble = Program(ReefShaders.DOT_VERTEX, ReefShaders.BUBBLE)
        speck = Program(ReefShaders.DOT_VERTEX, ReefShaders.SPECK)

        val data = ByteBuffer.wrap(assets.open("$FOLDER/meshes.bin").use { it.readBytes() }).order(ByteOrder.LITTLE_ENDIAN)
        layers = Array(WATER_PARTS + LAYERS.size - 1) { mesh(data) }
        bodies = Array(ReefFishKind.entries.size) { mesh(data) }

        LAYERS.forEachIndexed { i, name -> pictures[i] = texture("${name}_$tag", layerWidth) }
        waterMask = texture("base_mask_$tag")
        reefMask = texture("reef_mask_$tag")
        net = texture("caustic", repeats = true)
        skins =
            Array(ReefFishKind.entries.size) {
                val name = ReefFishKind.entries[it].file
                Skin(texture(name), texture("${name}_shape"), texture("${name}_fin"))
            }
        val error = GLES20.glGetError()
        check(error == GLES20.GL_NO_ERROR) { "The reef did not load: GL error $error" }
    }

    private fun mesh(data: ByteBuffer): Mesh {
        val corners = data.int
        val count = data.int
        val ids = IntArray(2)
        GLES20.glGenBuffers(2, ids, 0)
        upload(data, GLES20.GL_ARRAY_BUFFER, ids[0], corners * CORNER_BYTES)
        upload(data, GLES20.GL_ELEMENT_ARRAY_BUFFER, ids[1], count * 2)
        if (count % 2 != 0) data.position(data.position() + 2)
        return Mesh(ids[0], ids[1], count)
    }

    private fun upload(
        data: ByteBuffer,
        target: Int,
        id: Int,
        bytes: Int,
    ) {
        val part = ByteBuffer.allocateDirect(bytes)
        val end = data.position() + bytes
        part.put(data.duplicate().apply { limit(end) })
        part.position(0)
        data.position(end)
        GLES20.glBindBuffer(target, id)
        GLES20.glBufferData(target, bytes, part, GLES20.GL_STATIC_DRAW)
    }

    private fun texture(
        name: String,
        width: Int = 0,
        repeats: Boolean = false,
    ): Int {
        check(!stopped()) { "Stopped while loading" }
        val picture = picture(assets, name, width)
        val id = IntArray(1)
        GLES20.glGenTextures(1, id, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id[0])
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, picture, 0)
        // Old chips can only make the smaller copies for sizes like 256 and 512
        val copies = powerOfTwo(picture.width) && powerOfTwo(picture.height)
        if (copies) GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        val wrap = if (repeats) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        param(GLES20.GL_TEXTURE_MIN_FILTER, if (copies) GLES20.GL_LINEAR_MIPMAP_LINEAR else GLES20.GL_LINEAR)
        param(GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        param(GLES20.GL_TEXTURE_WRAP_S, wrap)
        param(GLES20.GL_TEXTURE_WRAP_T, wrap)
        picture.recycle()
        return id[0]
    }

    private fun param(
        name: Int,
        value: Int,
    ) = GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, name, value)

    /** Draws the tank as it is now */
    fun draw(
        width: Int,
        height: Int,
    ) {
        val t = tank.time
        val shape = width.toFloat() / height / (16f / 9f)
        // Fill the screen: a wider screen loses a little top and bottom, a narrower one the sides
        scaleX = 1f / ReefTank.HALF_W / min(1f, shape)
        scaleY = 1f / ReefTank.HALF_H * max(1f, shape)
        dotSize = height / 2f * scaleY
        camX = (sin(t * .071) * .145 + sin(t * .031) * .055).toFloat()
        camY = (sin(t * .053 + 1) * .05).toFloat()
        flow(drift, t, 1.0)
        flow(surfaceDrift, t, .6)
        rayDrift[0] = (t * .0050 % 1).toFloat()
        rayDrift[1] = (t * .0042 % 1).toFloat()
        rayDrift[2] = (-t * .0062 % 1).toFloat()
        rayDrift[3] = (t * .0031 % 1).toFloat()

        GLES20.glViewport(0, 0, width, height)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        // Tells the chip that last frame's picture isn't needed, which saves it copying it back in
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glEnableVertexAttribArray(0)
        GLES20.glDisable(GLES20.GL_BLEND)
        layer(surface, 0, WATER)
        layer(rays, 1, WATER)
        layer(solid, 2, WATER)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        fish(behind = true)
        layer(reef, 3, REEF)
        layer(soft, 4, SOFT)
        bubbles(t)
        fish(behind = false)
        specks(t)
        layer(soft, 5, FRONT)
    }

    private fun flow(
        into: FloatArray,
        t: Double,
        by: Double,
    ) {
        into[0] = (t * .0105 * by % 1).toFloat()
        into[1] = (t * .0072 * by % 1).toFloat()
        into[2] = (-t * .0088 * by % 1).toFloat()
        into[3] = (t * .0119 * by % 1).toFloat()
    }

    private fun bind(
        unit: Int,
        texture: Int,
    ) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
    }

    private fun mesh(m: Mesh) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, m.corners)
        GLES20.glVertexAttribPointer(0, 4, GLES20.GL_FLOAT, false, 0, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, m.order)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, m.count, GLES20.GL_UNSIGNED_SHORT, 0)
    }

    private fun layer(
        p: Program,
        part: Int,
        which: Int,
    ) {
        val cut = CUTS[which]
        p.use()
        bind(0, pictures[which])
        bind(1, if (which == WATER) waterMask else reefMask)
        bind(2, net)
        p.int("uTex", 0)
        p.int("uMask", 1)
        p.int("uNet", 2)
        p.set("uCam", camX, camY)
        p.set("uScale", scaleX, scaleY)
        val clock = (tank.time % CLOCK).toFloat()
        p.set("uT", clock)
        p.set("uClock", clock)
        p.set("uSway", if (which == SOFT || which == FRONT) 1f else 0f)
        p.set("uCut", 1f / (2f * SPARE_W), 1f / (2f * SPARE_H), cut, 1f / (1f - cut))
        p.four("uOff", drift)
        p.four("uOff2", rayDrift)
        p.four("uOff3", surfaceDrift)
        p.set("uLight", light.reefNet)
        p.rgb("uRayC", light.rays)
        mesh(layers[part])
    }

    private fun fishLight(p: Program) {
        p.use()
        p.int("uTex", 0)
        p.int("uShape", 1)
        p.int("uNet", 2)
        p.set("uScale", scaleX, scaleY)
        p.set("uCam", camX, camY + CAMERA_HEIGHT)
        p.four("uOff", drift)
        p.set("uLight", light.fishNet)
        p.rgb("uSun", light.sun)
        p.rgb("uAmb", light.around)
        p.set("uNight", light.glow)
        p.rgb("uWatA", light.waterA)
        p.rgb("uWatB", light.waterB)
    }

    private fun placeFish(
        p: Program,
        f: ReefFish,
    ) {
        val away = max(f.d - 10.5f, 0f)
        p.set("uFog", exp(-away * .15f), exp(-away * .085f), exp(-away * .06f))
        p.set("uPos", f.x, f.z, f.d, f.size)
        p.set("uSwim", f.beat, f.kind.swing * 1.75f * (.45f + .55f * f.effort), f.yaw + .07f * sin(f.beat + 1.1f), f.pitch)
        p.set("uDir", if (f.dir > 0) -1f else 1f, ((tank.time + f.phase) % CLOCK).toFloat())
        p.set("uShown", f.shown)
    }

    private fun fish(behind: Boolean) {
        fishLight(fin)
        fishLight(body)
        bind(2, net)
        for (f in tank.fish) {
            if ((f.d > ReefTank.BEHIND) != behind || f.shown <= 0f) continue
            if (abs(f.x) > ReefTank.HALF_W * f.d + f.size) continue
            val skin = skins[f.kind.ordinal]
            body.use()
            placeFish(body, f)
            body.set("uTall", f.kind.bottom, f.kind.top)
            bind(0, skin.body)
            bind(1, skin.shape)
            mesh(bodies[f.kind.ordinal])
            sideFin(f, skin)
        }
    }

    /** The side fin: a small sheet hinged on the body, rowing */
    private fun sideFin(
        f: ReefFish,
        skin: Skin,
    ) {
        val k = f.kind
        val open = .55f + .42f * sin((tank.time * 2.4 + f.phase) * f.flap).toFloat()
        val tilt = -.42f + .22f * open
        val tiltX = cos(tilt)
        val tiltY = sin(tilt)
        finShape.position(0)
        for (i in 0..2) {
            val q = i / 2f
            val angle = open * (.7f + .5f * q)
            val along = cos(angle) * q * k.finLength
            val out = k.finOut + sin(angle) * q * k.finLength
            for (side in 0..1) {
                val y = if (side == 0) k.finWidth / 2f else -k.finWidth / 2f
                finShape.put(k.finX + along * tiltX - y * tiltY)
                finShape.put(k.finY + along * tiltY + y * tiltX)
                finShape.put(out)
                finShape.put(0f)
                finShape.put(q)
                finShape.put(side.toFloat())
            }
        }
        fin.use()
        placeFish(fin, f)
        bind(0, skin.fin)
        fromMemory(finShape, 2, 6)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, 12, GLES20.GL_UNSIGNED_BYTE, finOrder)
        GLES20.glDisableVertexAttribArray(1)
    }

    /** Points both inputs at numbers made this frame: 4 for place, then [extra] more */
    private fun fromMemory(
        data: FloatBuffer,
        extra: Int,
        step: Int,
    ) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        data.position(0)
        GLES20.glVertexAttribPointer(0, 4, GLES20.GL_FLOAT, false, step * 4, data)
        data.position(4)
        GLES20.glEnableVertexAttribArray(1)
        GLES20.glVertexAttribPointer(1, extra, GLES20.GL_FLOAT, false, step * 4, data)
    }

    private fun bubbles(t: Double) {
        dots.position(0)
        for (b in bubbles) {
            val age = ((t * (.75 + b.size * 3) + b.start) % 14).toFloat()
            val z = VENTS[b.vent * 3 + 1] + age * .62f
            // The vents bubble in bursts
            val bursting = sin(t * .11 + b.vent * 2.1) > -.35 - b.luck
            if ((!bursting && age < 1f) || z > 6.6f) continue
            dots.put(VENTS[b.vent * 3] + sin(age * 2.1f + b.phase) * .06f * min(1f, age) + (b.luck - .5f) * .10f * min(2f, age))
            dots.put(z)
            dots.put(VENTS[b.vent * 3 + 2])
            dots.put(b.size * (1f + age * .035f))
            dots.put(.8f * min(1f, age * 4f))
        }
        drawDots(bubble, light.bubble)
    }

    private fun specks(t: Double) {
        dots.position(0)
        for (s in specks) {
            val x = ((s.x + t * s.drift + sin(t * .2 + s.phase) * .3 + 26) % 13).toFloat() - 6.5f
            dots.put(x * s.d / 13f)
            dots.put(s.z + sin(t * .16 + s.phase * 2).toFloat() * .3f)
            dots.put(s.d)
            dots.put(.034f)
            dots.put(light.speckBright * (.5f + .5f * sin(t * .9 + s.phase * 5).toFloat()))
        }
        drawDots(speck, light.speck)
    }

    private fun drawDots(
        p: Program,
        colour: FloatArray,
    ) {
        val count = dots.position() / 5
        if (count == 0) return
        p.use()
        p.set("uScale", scaleX, scaleY)
        p.set("uCam", camX, camY + CAMERA_HEIGHT)
        p.set("uPx", dotSize)
        p.rgb("uCol", colour)
        fromMemory(dots, 1, 5)
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, count)
        GLES20.glDisableVertexAttribArray(1)
    }

    companion object {
        const val FULL_LAYER = 2048
        private const val FOLDER = "reef"
        private const val CORNER_BYTES = 16
        private const val FIN_CORNERS = 6
        private const val CAMERA_HEIGHT = 2.75f

        /** 100 full turns: every wave in the shaders comes out even here, so nothing jumps */
        private const val CLOCK = 628.3185307

        /** The pictures are 6% bigger than the screen, so the camera can drift */
        private const val SPARE_W = ReefTank.HALF_W * 1.06f
        private const val SPARE_H = SPARE_W * 9f / 16f

        private const val WATER = 0
        private const val REEF = 1
        private const val SOFT = 2
        private const val FRONT = 3
        private val LAYERS = arrayOf("base", "reef", "soft", "frontsoft")

        /** The water is three meshes: with the surface, with light rays, and plain */
        private const val WATER_PARTS = 3

        /** Where each picture starts, from the top: the empty part above was cut off */
        private val CUTS = floatArrayOf(0f, .24479167f, .27690972f, .62326389f)

        /** Where bubbles come up: x, height, distance */
        private val VENTS = floatArrayOf(-3.28f, .84f, 13.61f, .12f, .46f, 16.01f, 5.85f, .61f, 15.18f)

        private val SUN =
            Light(
                sun = floatArrayOf(1.42f, 1.36f, 1.20f),
                around = floatArrayOf(.20f, .36f, .50f),
                waterA = floatArrayOf(.013f, .215f, .56f),
                waterB = floatArrayOf(.002f, .026f, .125f),
                rays = floatArrayOf(.42f, .66f, .80f),
                bubble = floatArrayOf(.85f, .97f, 1f),
                speck = floatArrayOf(.85f, .97f, 1f),
                glow = 0f,
                fishNet = 1f,
                reefNet = .62f,
                speckBright = .28f,
            )
        private val MOON =
            Light(
                sun = floatArrayOf(.16f, .30f, .62f),
                around = floatArrayOf(.05f, .12f, .34f),
                waterA = floatArrayOf(.0044f, .044f, .187f),
                waterB = floatArrayOf(.0015f, .008f, .045f),
                rays = floatArrayOf(.055f, .132f, .3025f),
                bubble = floatArrayOf(.35f, .55f, .9f),
                speck = floatArrayOf(.35f, .9f, 1f),
                glow = .28f,
                fishNet = .5f,
                reefNet = .50f,
                speckBright = .55f,
            )

        private fun powerOfTwo(n: Int) = n and (n - 1) == 0

        private fun floats(n: Int): FloatBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

        private fun picture(
            assets: AssetManager,
            name: String,
            width: Int,
        ): Bitmap {
            val options = BitmapFactory.Options()
            if (width in 1 until FULL_LAYER) {
                options.inScaled = true
                options.inDensity = FULL_LAYER
                options.inTargetDensity = width
            }
            return assets.open("$FOLDER/$name.webp").use {
                checkNotNull(BitmapFactory.decodeStream(it, null, options)) { "Could not read the reef picture $name" }
            }
        }

        /**
         * The reef as one still picture, without fish, for a TV whose graphics chip can't run the tank.
         * [width] x width * 9 / 16.
         */
        fun still(
            assets: AssetManager,
            night: Boolean,
            width: Int,
        ): Bitmap {
            val height = width * 9 / 16
            val full = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(full)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            LAYERS.forEachIndexed { i, name ->
                val part = picture(assets, "${name}_${if (night) "n" else "d"}", width)
                val top = CUTS[i] * height
                canvas.drawBitmap(part, null, RectF(0f, top, width.toFloat(), height.toFloat()), paint)
                part.recycle()
            }
            return full
        }
    }
}
