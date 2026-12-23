package com.github.damontecres.wholphin.ui.components.reef

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** What a recording shows. The order is the order of the numbers in moves.bin */
enum class ReefMoveKind { STAND, WALK, SIT, FLOOR }

/**
 * One recording of a real person, a few seconds long: for every moment how each of the 17 joints is turned,
 * and where the hips are (counted in leg lengths, so it fits tall and small visitors).
 *
 * The recordings come from mocap.cs.cmu.edu, see tools/reef/pack.py.
 */
class ReefMove(
    val kind: ReefMoveKind,
    val seconds: Float,
    /** Leg lengths a second, for walking */
    val speed: Float,
    private val moments: Int,
    private val data: ShortArray,
) {
    private val loops = kind == ReefMoveKind.WALK

    /**
     * How the body is after [time] seconds. A walk starts over at its end, all others hold still there.
     * [mirrored] swaps left and right, so the same recording doesn't look the same twice.
     */
    fun read(
        time: Float,
        mirrored: Boolean,
        turns: FloatArray,
        hips: FloatArray,
    ) {
        val part = time / seconds
        val at = if (loops) (part - floor(part)) * moments else part.coerceIn(0f, 1f) * (moments - 1)
        val from = min(at.toInt(), moments - 1)
        val to = if (loops) (from + 1) % moments else min(from + 1, moments - 1)
        val w = at - from
        val a = from * NUMBERS
        val b = to * NUMBERS
        for (joint in 0 until ReefBody.JOINTS) {
            val o = joint * 4
            val i = (if (mirrored) MIRROR[joint] else joint) * 4
            var same = 0f
            for (k in 0..3) same += data[a + i + k].toFloat() * data[b + i + k]
            // The same turn can be written in two ways; mix only those that are written alike
            val sign = if (same < 0) -1f else 1f
            for (k in 0..3) turns[o + k] = data[a + i + k] * (1 - w) + data[b + i + k] * sign * w
            if (mirrored) {
                turns[o + 2] = -turns[o + 2]
                turns[o + 3] = -turns[o + 3]
            }
            ReefTurn.unit(turns, o)
        }
        for (k in 0..2) hips[k] = (data[a + HIPS + k] * (1 - w) + data[b + HIPS + k] * w) / HIPS_ONE
        if (mirrored) hips[0] = -hips[0]
    }

    companion object {
        private const val HIPS = ReefBody.JOINTS * 4
        private const val NUMBERS = HIPS + 3
        private const val HIPS_ONE = 8192f
        private val MIRROR = intArrayOf(0, 1, 2, 3, 4, 8, 9, 10, 5, 6, 7, 14, 15, 16, 11, 12, 13)

        /** Reads assets/reef/moves.bin */
        fun load(from: InputStream): Map<ReefMoveKind, List<ReefMove>> {
            val data = ByteBuffer.wrap(from.use { it.readBytes() }).order(ByteOrder.LITTLE_ENDIAN)
            return List(data.int) {
                val kind = ReefMoveKind.entries[data.int]
                val moments = data.int
                ReefMove(kind, data.float, data.float, moments, ShortArray(moments * NUMBERS) { data.short })
            }.groupBy { it.kind }
        }
    }
}

/**
 * Turns, written as four numbers (w, x, y, z; mathematicians call them quaternions). They mix without the
 * jumps that plain angles have. Many of them sit in one list, so [i], [j] and [o] say where one starts.
 */
internal object ReefTurn {
    /** Makes the turn at [i] exactly one long again after it was mixed */
    fun unit(
        q: FloatArray,
        i: Int,
    ) {
        val length = sqrt(q[i] * q[i] + q[i + 1] * q[i + 1] + q[i + 2] * q[i + 2] + q[i + 3] * q[i + 3])
        for (k in 0..3) q[i + k] /= max(length, 1e-9f)
    }

    /** First the turn in [b], then the one in [a]. [out] may be one of them */
    fun times(
        a: FloatArray,
        i: Int,
        b: FloatArray,
        j: Int,
        out: FloatArray,
        o: Int,
    ) {
        val aw = a[i]
        val ax = a[i + 1]
        val ay = a[i + 2]
        val az = a[i + 3]
        val bw = b[j]
        val bx = b[j + 1]
        val by = b[j + 2]
        val bz = b[j + 3]
        out[o] = aw * bw - ax * bx - ay * by - az * bz
        out[o + 1] = aw * bx + ax * bw + ay * bz - az * by
        out[o + 2] = aw * by - ax * bz + ay * bw + az * bx
        out[o + 3] = aw * bz + ax * by - ay * bx + az * bw
    }

    /** Where the point x, y, z ends up */
    fun point(
        q: FloatArray,
        i: Int,
        x: Float,
        y: Float,
        z: Float,
        out: FloatArray,
    ) {
        val w = q[i]
        val a = q[i + 1]
        val b = q[i + 2]
        val c = q[i + 3]
        val tx = 2 * (b * z - c * y)
        val ty = 2 * (c * x - a * z)
        val tz = 2 * (a * y - b * x)
        out[0] = x + w * tx + b * tz - c * ty
        out[1] = y + w * ty + c * tx - a * tz
        out[2] = z + w * tz + a * ty - b * tx
    }

    /** The smallest turn that brings direction a to direction b */
    fun between(
        ax: Float,
        ay: Float,
        az: Float,
        bx: Float,
        by: Float,
        bz: Float,
        out: FloatArray,
    ) {
        out[0] = sqrt((ax * ax + ay * ay + az * az) * (bx * bx + by * by + bz * bz)) + ax * bx + ay * by + az * bz
        out[1] = ay * bz - az * by
        out[2] = az * bx - ax * bz
        out[3] = ax * by - ay * bx
        if (out[0] < 1e-6f) {
            // Exactly the other way: any half turn will do
            out[0] = 0f
            out[1] = 1f
            out[2] = 0f
            out[3] = 0f
        }
        unit(out, 0)
    }

    /** A turn from angles: first z (sideways), then x (forward), then y (around) */
    fun angles(
        x: Float,
        y: Float,
        z: Float,
        out: FloatArray,
        o: Int,
    ) {
        val cx = cos(x / 2)
        val sx = sin(x / 2)
        val cy = cos(y / 2)
        val sy = sin(y / 2)
        val cz = cos(z / 2)
        val sz = sin(z / 2)
        out[o] = cy * cx * cz + sy * sx * sz
        out[o + 1] = cy * sx * cz + sy * cx * sz
        out[o + 2] = sy * cx * cz - cy * sx * sz
        out[o + 3] = cy * cx * sz - sy * sx * cz
    }
}
