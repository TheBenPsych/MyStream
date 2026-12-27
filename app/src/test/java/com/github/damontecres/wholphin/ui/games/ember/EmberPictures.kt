package com.github.damontecres.wholphin.ui.games.ember

import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream

/** Temporary: saves the pixel art as small pictures, for designing the new look */
class EmberPictures {
    private class Grid(
        val w: Int,
        val h: Int,
    ) : PixelSink {
        val px = IntArray(w * h)

        override fun rect(
            x: Int,
            y: Int,
            w: Int,
            h: Int,
            argb: Int,
        ) {
            val a = argb ushr 24
            for (yy in maxOf(0, y) until minOf(this.h, y + h)) {
                for (xx in maxOf(0, x) until minOf(this.w, x + w)) {
                    val i = yy * this.w + xx
                    px[i] = if (a == 255) argb else EmberArt.mix(px[i], argb, a / 255f)
                }
            }
        }

        fun save(name: String) {
            val raw = ByteArrayOutputStream()
            DataOutputStream(DeflaterOutputStream(raw)).use { out ->
                for (y in 0 until h) {
                    out.writeByte(0)
                    for (x in 0 until w) {
                        val v = px[y * w + x]
                        out.writeInt((v shl 8) or (v ushr 24))
                    }
                }
            }
            val file = File(System.getenv("EMBER_OUT") ?: return, "$name.png")
            file.parentFile?.mkdirs()
            DataOutputStream(file.outputStream()).use { out ->
                out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))

                fun chunk(
                    type: String,
                    data: ByteArray,
                ) {
                    val body = type.toByteArray() + data
                    out.writeInt(data.size)
                    out.write(body)
                    out.writeInt(CRC32().apply { update(body) }.value.toInt())
                }
                val head = ByteArrayOutputStream()
                DataOutputStream(head).use {
                    it.writeInt(w)
                    it.writeInt(h)
                    it.write(byteArrayOf(8, 6, 0, 0, 0))
                }
                chunk("IHDR", head.toByteArray())
                chunk("IDAT", raw.toByteArray())
                chunk("IEND", ByteArray(0))
            }
        }
    }

    @Test
    fun measure() {
        val out = File(System.getenv("EMBER_OUT") ?: return)
        out.mkdirs()
        File(out, "report.txt").writeText(EmberSimulator.report(EmberSimulator.loadStory(), 400))
    }

    @Test
    fun save() {
        EmberArt.allScenes.forEach { key ->
            Grid(EmberArt.W, EmberArt.H).also { EmberArt.scene(it, key, 40) }.save("scene/$key")
            Grid(EmberArt.W, EmberArt.H).also { EmberArt.scene(it, key, 40, SceneOpts(cart = true)) }.save("walk/$key")
        }
        val arts =
            listOf(
                "babydragon", "troll", "wisp", "goblin", "giant", "griffin", "sprite", "frostfox", "toad", "wolf",
                "serpent", "crab", "golem", "moth", "ghost", "salamander", "mushroomfolk", "hunter",
            )
        arts.forEach { a -> Grid(64, 64).also { EmberArt.creature(it, a, 20, 20, 0) }.save("creature/$a") }
        listOf("goblin" to "goblins", "troll" to "bridge", "wolf" to "snow", "griffin" to "mountain").forEach { (a, key) ->
            Grid(EmberArt.W, EmberArt.H).also { EmberArt.scene(it, key, 40, SceneOpts(creature = a)) }.save("meet/$a")
        }
        for (folk in listOf("human", "elf", "dwarf", "fox")) {
            for (face in 0..7) Grid(16, 16).also { EmberArt.portrait(it, folk, face, 0, 0) }.save("face/$folk$face")
        }
        listOf("owl", "mushdog", "cat", "toad").forEach { p -> Grid(16, 16).also { EmberArt.petPortrait(it, p, 0, 0) }.save("pet/$p") }
    }
}
