package com.github.damontecres.wholphin.ui.components.reef

import android.opengl.GLES20
import kotlin.math.exp

/**
 * Everything behind the animals: the water, its surface, the light rays, the sand and the reef.
 *
 * It is by far the most work to draw, and it hardly moves. So it is drawn on pictures of its own, in upright
 * strips: one strip for every picture the TV shows. When all strips of a new backdrop are done, the screen
 * slides softly from the one before to the new one. Nothing in it moves more than a pixel in that time,
 * so it looks like it is drawn anew every time, at a fraction of the cost.
 */
internal class ReefBackdrop(
    pictures: ReefPictures,
    meshes: ReefMeshes,
    private val net: Int,
    private val quad: ReefMesh,
    half: Boolean,
) {
    private val water = ReefProgram(ReefShaders.WHOLE_VERTEX, ReefShaders.OPEN_WATER)
    private val sand = ReefProgram(ReefShaders.SLICE_VERTEX, ReefShaders.SAND_FLOOR)
    private val slice = ReefProgram(ReefShaders.SLICE_VERTEX, ReefShaders.SLICE)
    private val hides = ReefProgram(ReefShaders.SLICE_VERTEX, ReefShaders.SLICE_MASK)
    private val kept = ReefProgram(ReefShaders.KEPT_VERTEX, ReefShaders.KEPT)

    private val shapes = Array(SLICES.size) { meshes.next(ReefLayout.PLAIN) }
    private val slices = IntArray(SLICES.size) { pictures.picture(SLICES[it].file, half = half) }
    private val sunOnSand = pictures.picture("sand_light")

    /** One whole backdrop: its strips, and the mask that says where the reef hides fish */
    private class Version(
        val strips: List<ReefCanvas>,
        val mask: ReefCanvas,
    )

    private var versions = emptyList<Version>()
    private var strips = emptyList<ReefMesh>()
    private var width = 0
    private var height = 0
    private var stripWidth = 0

    // Which version is fading out, fading in and being drawn
    private var old = 0
    private var new = 0
    private var next = 1
    private var done = 0

    // The moment the version that is being drawn shows
    private val cam = FloatArray(4)
    private val drift = FloatArray(4)
    private val rays = FloatArray(4)
    private var clock = 0f

    val mask get() = versions[new].mask.id

    /** Makes room for a backdrop of this size and draws a first one. Does nothing when it has that already */
    fun fit(
        w: Int,
        h: Int,
        parts: Int,
        exact: Boolean,
        camera: ReefCamera,
    ) {
        if (w == width && h == height && versions.isNotEmpty() && strips.size == parts) return
        forget()
        width = w
        height = h
        stripWidth = (w + parts - 1) / parts
        versions =
            List(3) {
                Version(List(parts) { ReefCanvas(stripWidth + SPARE * 2, h) }, ReefCanvas((w + 1) / 2, (h + 1) / 2))
            }
        strips = List(parts) { strip(it, parts, exact) }
        next = 0
        begin(camera)
        repeat(parts) { drawStrip(it) }
        old = 0
        new = 0
        next = 1
        done = 0
    }

    /** Where strip [i] goes on the screen, and which part of its picture that is */
    private fun strip(
        i: Int,
        parts: Int,
        exact: Boolean,
    ): ReefMesh {
        val from = i * stripWidth
        val to = minOf(width, from + stripWidth)
        // Half a dot away from the outer edges, where a stretched picture would mix in what isn't there
        val off = if (exact) 0f else .5f
        val whole = (stripWidth + SPARE * 2).toFloat()
        val u0 = (SPARE + if (i == 0) off else 0f) / whole
        val u1 = (SPARE + to - from - if (i == parts - 1) off else 0f) / whole
        val x0 = from * 2f / width - 1
        val x1 = to * 2f / width - 1
        return ReefMesh.plain(
            floatArrayOf(x0, -1f, u0, 0f, x1, -1f, u1, 0f, x0, 1f, u0, 1f, x1, 1f, u1, 1f),
            intArrayOf(0, 1, 2, 2, 1, 3),
        )
    }

    /** Call once for every picture on the screen, before anything is drawn on the screen itself */
    fun work(camera: ReefCamera) {
        // The first turn is for the mask, so no picture has to wait for both
        if (done == 0) begin(camera) else drawStrip(done - 1)
        done++
        if (done <= strips.size) return
        done = 0
        old = new
        new = next
        // The one of the three that is not on the screen
        next = 3 - old - new
    }

    private fun begin(camera: ReefCamera) {
        camera.cam.copyInto(cam)
        camera.drift.copyInto(drift)
        camera.rays.copyInto(rays)
        clock = camera.clock
        val mask = versions[next].mask
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        mask.begin()
        GLES20.glViewport(0, 0, mask.width, mask.height)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_COLOR)
        hides.use()
        for (i in 1 until SLICES.size) {
            hides.three("uHides", SLICES[i].hides)
            slice(hides, i)
        }
    }

    private fun drawStrip(i: Int) {
        val strip = versions[next].strips[i]
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_BLEND)
        strip.begin()
        // The whole picture, moved to the side so that this strip of it lands on the canvas
        GLES20.glViewport(SPARE - i * stripWidth, 0, width, height)
        ReefPictures.bind(1, net)
        water.use()
        water.int("uNet", 1)
        water.four("uCam", cam)
        water.four("uOff", drift)
        water.four("uRays", rays)
        quad.draw()
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        sand.use()
        sand.int("uNet", 1)
        sand.int("uMask", 2)
        sand.four("uSee", cam)
        sand.four("uFlow", drift)
        ReefPictures.bind(2, sunOnSand)
        slice(sand, 0)
        slice.use()
        slice.int("uNet", 1)
        for (n in 1 until SLICES.size) slice(slice, n)
    }

    private fun slice(
        p: ReefProgram,
        i: Int,
    ) {
        val s = SLICES[i]
        ReefPictures.bind(0, slices[i])
        p.int("uTex", 0)
        p.four("uCam", cam)
        p.four("uOff", drift)
        val clear = .36f * exp(-(s.away - 10f) * .062f)
        if (i == 0) {
            p.set("uDeep", s.away, 0f, 0f)
        } else {
            val up = -cam[1] * ReefCamera.TALL * cam[3] / s.away
            p.set("uDeep", s.away, up, cam[0] * ReefTank.WIDE / PICTURE_WIDTH / s.away)
        }
        p.set("uLight", clear)
        p.set("uT", clock)
        p.set("uSoft", s.sway)
        shapes[i].draw()
    }

    /** Fills every spot on the screen that nothing nearer covers */
    fun show() {
        kept.use()
        kept.int("uTex", 0)
        kept.int("uNext", 1)
        kept.set("uMix", (done + 1f) / (strips.size + 1))
        for (i in strips.indices) {
            ReefPictures.bind(0, versions[old].strips[i].id)
            ReefPictures.bind(1, versions[new].strips[i].id)
            strips[i].draw()
        }
    }

    private fun forget() {
        for (v in versions) {
            v.strips.forEach { it.delete() }
            v.mask.delete()
        }
        versions = emptyList()
    }

    private class Slice(
        val file: String,
        val away: Float,
        val sway: Float,
        val hides: FloatArray,
    )

    private companion object {
        /** Dots around a strip that its neighbour also has, so no seam shows when the TV stretches them */
        const val SPARE = 2

        /** The reef's pictures reach from -1.1 to 1.1 of the screen */
        const val PICTURE_WIDTH = 2.2f

        // From far to near
        val SLICES =
            arrayOf(
                Slice("sand", 10f, 0f, floatArrayOf(0f, 0f, 0f)),
                Slice("xfar", 37f, 0f, floatArrayOf(0f, 0f, 0f)),
                Slice("far", 27f, 0f, floatArrayOf(0f, 0f, 1f)),
                Slice("near", 19f, 0f, floatArrayOf(0f, 1f, 1f)),
                Slice("soft", 18.5f, 1f, floatArrayOf(0f, 1f, 1f)),
                Slice("front", 13f, 0f, floatArrayOf(1f, 1f, 1f)),
                Slice("softf", 13f, 1.6f, floatArrayOf(1f, 1f, 1f)),
            )
    }
}
