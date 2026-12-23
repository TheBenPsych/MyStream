package com.github.damontecres.wholphin.ui.components.reef

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.opengl.ETC1
import android.opengl.GLES20
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One small program on the graphics chip */
internal class ReefProgram(
    vertex: String,
    colour: String,
    /** Leaves out what the reef hides */
    masked: Boolean = false,
) {
    private val id = GLES20.glCreateProgram()
    private val places = HashMap<String, Int>()

    init {
        val extra = if (masked) "#define MASK\n" else ""
        attach(GLES20.GL_VERTEX_SHADER, vertex)
        attach(GLES20.GL_FRAGMENT_SHADER, extra + colour)
        INPUTS.forEachIndexed { i, name -> GLES20.glBindAttribLocation(id, i, name) }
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

    fun three(
        name: String,
        v: FloatArray,
    ) = GLES20.glUniform3fv(at(name), 1, v, 0)

    /** [count] times four numbers */
    fun four(
        name: String,
        v: FloatArray,
        count: Int = 1,
    ) = GLES20.glUniform4fv(at(name), count, v, 0)

    fun turn(
        name: String,
        v: FloatArray,
    ) = GLES20.glUniformMatrix3fv(at(name), 1, false, v, 0)

    private companion object {
        val INPUTS = arrayOf("a", "b", "c", "d")
    }
}

/** How the numbers of one corner lie in memory, and which inputs of the program get them */
internal enum class ReefLayout(
    val bytes: Int,
    private vararg val parts: Part,
) {
    /** Place and wing; direction and side; place on the skin; the skin's own direction */
    ANIMAL(20, Part(0, 4, SHORT, true, 0), Part(1, 4, BYTE, true, 8), Part(2, 2, USHORT, true, 12), Part(3, 4, BYTE, true, 16)),

    /** Place and which fish; direction; place on the skin */
    SCHOOL(16, Part(0, 4, SHORT, true, 0), Part(1, 4, BYTE, true, 8), Part(2, 2, USHORT, true, 12)),

    /** Place; direction; two bones and how much the first one pulls */
    PERSON(16, Part(0, 4, SHORT, true, 0), Part(1, 4, BYTE, true, 8), Part(3, 4, UBYTE, false, 12)),

    /** Four plain numbers */
    PLAIN(16, Part(0, 4, GLES20.GL_FLOAT, false, 0)),
    ;

    private class Part(
        val input: Int,
        val numbers: Int,
        val type: Int,
        val whole: Boolean,
        val from: Int,
    )

    /** Points the program's inputs at the shape that is bound now */
    fun point() {
        var used = 0
        for (p in parts) {
            GLES20.glEnableVertexAttribArray(p.input)
            GLES20.glVertexAttribPointer(p.input, p.numbers, p.type, p.whole, bytes, p.from)
            used = used or (1 shl p.input)
        }
        for (i in 0..3) if (used and (1 shl i) == 0) GLES20.glDisableVertexAttribArray(i)
    }
}

private const val BYTE = 0x1400
private const val UBYTE = 0x1401
private const val SHORT = 0x1402
private const val USHORT = 0x1403

/** A shape in the graphics chip's memory. [each] is the number of indices of one copy */
internal class ReefMesh(
    private val layout: ReefLayout,
    corners: ByteBuffer,
    indices: ByteBuffer,
    val each: Int,
) {
    private val ids = IntArray(2)

    init {
        GLES20.glGenBuffers(2, ids, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[0])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, corners.remaining(), corners, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ids[1])
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, indices.remaining(), indices, GLES20.GL_STATIC_DRAW)
    }

    fun draw(copies: Int = 1) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[0])
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ids[1])
        layout.point()
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, each * copies, GLES20.GL_UNSIGNED_SHORT, 0)
    }

    fun points(count: Int) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[0])
        layout.point()
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, count)
    }

    companion object {
        /** Four plain numbers per corner, made in the app itself */
        fun plain(
            corners: FloatArray,
            indices: IntArray,
        ): ReefMesh {
            val c = room(corners.size * 4)
            for (v in corners) c.putFloat(v)
            val i = room(max(2, indices.size * 2))
            for (v in indices) i.putShort(v.toShort())
            c.position(0)
            i.position(0)
            return ReefMesh(ReefLayout.PLAIN, c, i, indices.size)
        }

        private fun max(
            a: Int,
            b: Int,
        ) = if (a > b) a else b
    }
}

/** Reads the shapes that tools/reef/pack.py made, one after the other */
internal class ReefMeshes(
    from: ByteArray,
) {
    private val data = ByteBuffer.wrap(from).order(ByteOrder.LITTLE_ENDIAN)

    /** The next shape. With [copies] it is put in the chip's memory that many times, each with its own number */
    fun next(
        layout: ReefLayout,
        copies: Int = 1,
    ): ReefMesh {
        val corners = data.int
        val count = data.int
        val from = data.position()
        val order = from + corners * layout.bytes
        val c = room(corners * layout.bytes * copies)
        val i = room(count * 2 * copies)
        for (copy in 0 until copies) {
            val part = data.duplicate()
            part.limit(order)
            part.position(from)
            c.put(part)
            if (copies > 1) {
                for (n in 0 until corners) c.putShort((copy * corners + n) * layout.bytes + 6, copy.toShort())
            }
            for (n in 0 until count) i.putShort((data.getShort(order + n * 2) + copy * corners).toShort())
        }
        data.position(order + (count + count % 2) * 2)
        c.position(0)
        i.position(0)
        return ReefMesh(layout, c, i, count)
    }
}

/** Memory that the graphics chip can read from */
private fun room(bytes: Int): ByteBuffer = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())

/** Reads pictures from assets/reef into the graphics chip */
internal class ReefPictures(
    private val assets: AssetManager,
    /** Asked before every picture, so someone who presses a button meanwhile doesn't have to wait */
    private val stopped: () -> Boolean,
) {
    private val packed = GLES20.glGetString(GLES20.GL_EXTENSIONS)?.contains("GL_OES_compressed_ETC1_RGB8_texture") == true

    /** A .webp picture. [half] loads it at half its size, for a slow TV with little memory */
    fun picture(
        name: String,
        repeats: Boolean = false,
        half: Boolean = false,
    ): Int {
        check(!stopped()) { "Stopped while loading" }
        val options = BitmapFactory.Options().apply { if (half) inSampleSize = 2 }
        val bitmap =
            assets.open("$FOLDER/$name.webp").use {
                checkNotNull(BitmapFactory.decodeStream(it, null, options)) { "Could not read the reef picture $name" }
            }
        val id = begin()
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        // Old chips can only make the smaller copies for sizes like 256 and 512
        val copies = powerOfTwo(bitmap.width) && powerOfTwo(bitmap.height)
        if (copies) GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        smooth(copies, repeats)
        bitmap.recycle()
        return id
    }

    /** A skin that is already packed the way graphics chips read them: an eighth of the memory */
    fun skin(name: String): Int {
        check(!stopped()) { "Stopped while loading" }
        val bytes = assets.open("$FOLDER/$name.etc1").use { it.readBytes() }
        val data = room(bytes.size).put(bytes).order(ByteOrder.LITTLE_ENDIAN)
        data.position(0)
        var w = data.int
        var h = data.int
        val id = begin()
        var level = 0
        while (true) {
            val size = (w + 3) / 4 * ((h + 3) / 4) * 8
            if (packed) {
                GLES20.glCompressedTexImage2D(GLES20.GL_TEXTURE_2D, level, ETC1.ETC1_RGB8_OES, w, h, 0, size, data)
            } else {
                unpack(data, level, w, h)
            }
            data.position(data.position() + size)
            if (w == 1 && h == 1) break
            w = maxOf(1, w / 2)
            h = maxOf(1, h / 2)
            level++
        }
        smooth(copies = true, repeats = false)
        return id
    }

    private fun unpack(
        data: ByteBuffer,
        level: Int,
        w: Int,
        h: Int,
    ) {
        val plain = room(w * h * 2)
        ETC1.decodeImage(data, plain, w, h, 2, w * 2)
        plain.position(0)
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 2)
        val rgb = GLES20.GL_RGB
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, level, rgb, w, h, 0, rgb, GLES20.GL_UNSIGNED_SHORT_5_6_5, plain)
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
    }

    companion object {
        const val FOLDER = "reef"

        private fun powerOfTwo(n: Int) = n and (n - 1) == 0

        fun begin(): Int {
            val id = IntArray(1)
            GLES20.glGenTextures(1, id, 0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id[0])
            return id[0]
        }

        fun smooth(
            copies: Boolean,
            repeats: Boolean,
        ) {
            val wrap = if (repeats) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
            param(GLES20.GL_TEXTURE_MIN_FILTER, if (copies) GLES20.GL_LINEAR_MIPMAP_LINEAR else GLES20.GL_LINEAR)
            param(GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            param(GLES20.GL_TEXTURE_WRAP_S, wrap)
            param(GLES20.GL_TEXTURE_WRAP_T, wrap)
        }

        private fun param(
            name: Int,
            value: Int,
        ) = GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, name, value)

        fun bind(
            unit: Int,
            picture: Int,
        ) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, picture)
        }
    }
}

/** A picture in the graphics chip's memory that can be drawn on */
internal class ReefCanvas(
    val width: Int,
    val height: Int,
    /** With room for how far away things are, so near things hide far ones */
    deep: Boolean = false,
) {
    private val frame = IntArray(1)
    private val picture = IntArray(1)
    private val depth = IntArray(1)
    val id get() = picture[0]

    init {
        GLES20.glGenFramebuffers(1, frame, 0)
        picture[0] = ReefPictures.begin()
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D,
            0,
            GLES20.GL_RGBA,
            width,
            height,
            0,
            GLES20.GL_RGBA,
            GLES20.GL_UNSIGNED_BYTE,
            null,
        )
        ReefPictures.smooth(copies = false, repeats = false)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, frame[0])
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, id, 0)
        if (deep) {
            GLES20.glGenRenderbuffers(1, depth, 0)
            GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, depth[0])
            GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, width, height)
            GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, depth[0])
        }
        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        check(status == GLES20.GL_FRAMEBUFFER_COMPLETE) { "This chip can't draw on a picture of its own: $status" }
    }

    /** Everything drawn from now on lands on this picture, which starts out empty */
    fun begin() {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, frame[0])
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or if (depth[0] != 0) GLES20.GL_DEPTH_BUFFER_BIT else 0)
    }

    fun delete() {
        GLES20.glDeleteFramebuffers(1, frame, 0)
        GLES20.glDeleteTextures(1, picture, 0)
        if (depth[0] != 0) GLES20.glDeleteRenderbuffers(1, depth, 0)
    }
}
