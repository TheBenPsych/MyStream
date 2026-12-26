package com.github.damontecres.wholphin.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Values shared by the whole app must be made before any screen draws, or Compose can close the app (see SharedState) */
class TestSharedState {
    private val holder = Regex("^( *)(?:internal |private )?(?:data )?(?:object (\\w+)|companion object).*\\{$")
    private val state = Regex("\\bmutable(State|IntState|FloatState|LongState|DoubleState|StateList|StateMap)Of\\b")
    private val ownClass = Regex("^ *(?:\\w+ )*class (\\w+)")

    /** The objects in [text] that hold a shared value of their own */
    private fun holders(text: String): Set<String> {
        val found = mutableSetOf<String>()
        var name: String? = null
        var indent = 0
        var className = ""
        text.lineSequence().forEach { line ->
            val before = line.length - line.trimStart().length
            if (name != null && line.isNotBlank() && before <= indent) name = null
            ownClass.find(line)?.let { className = it.groupValues[1] }
            holder.find(line)?.let {
                indent = it.groupValues[1].length
                name = it.groupValues[2].ifEmpty { className }
            }
            val here = name
            if (here != null && before == indent + 4 && state.containsMatchIn(line)) found += here
        }
        return found
    }

    @Test
    fun `finds the values an object holds, not the ones a function makes`() {
        val text =
            """
            class Page {
                companion object {
                    var items by mutableStateOf(1)
                }
            }

            object Shared {
                val a = mutableStateMapOf<String, Int>()
            }

            object Plain {
                fun make() {
                    val b = mutableStateOf(1)
                }
            }
            """.trimIndent()
        assertEquals(setOf("Page", "Shared"), holders(text))
    }

    @Test
    fun `every shared value is made before the first screen`() {
        val sources = File("src/main/java")
        assertTrue("Run from the app folder", sources.isDirectory)
        val files = sources.walkTopDown().filter { it.extension == "kt" }.toList()
        val prepared = files.first { it.name == "SharedState.kt" }.readText().substringAfter("fun prepare")
        val missing =
            files
                .flatMap { holders(it.readText()) }
                .filterNot { Regex("\\b$it\\b").containsMatchIn(prepared) }
        assertEquals("Add these to SharedState.prepare", emptyList<String>(), missing)
    }
}
