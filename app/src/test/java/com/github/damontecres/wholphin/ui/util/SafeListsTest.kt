package com.github.damontecres.wholphin.ui.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SafeListsTest {
    private fun keysOf(items: List<String>): List<Any> {
        val key = uniqueKeys(items) { _, item -> item }
        return items.indices.map(key)
    }

    @Test
    fun `a list without repeats keeps its own keys`() {
        assertEquals(listOf("a", "b", "c"), keysOf(listOf("a", "b", "c")))
    }

    @Test
    fun `every repeat gets a key of its own`() {
        val keys = keysOf(listOf("a", "b", "a", "a", "b"))
        assertEquals(5, keys.toSet().size)
        assertEquals("a", keys[0])
        assertEquals("b", keys[1])
    }

    @Test
    fun `an empty list is fine`() {
        assertEquals(emptyList<Any>(), keysOf(emptyList()))
    }

    /** Compose's own items() closes the app on a repeated key, so every screen uses the ones in SafeLists.kt */
    @Test
    fun `no screen uses the list functions that close the app on a repeat`() {
        val unsafe =
            Regex(
                "^import androidx\\.compose\\.foundation\\.lazy\\.(grid\\.)?(items|itemsIndexed|\\*)$",
                RegexOption.MULTILINE,
            )
        val sources = File("src/main/java")
        assertTrue("Run from the app folder", sources.isDirectory)
        val found =
            sources
                .walkTopDown()
                .filter { it.extension == "kt" && unsafe.containsMatchIn(it.readText()) }
                .map { it.name }
                .toList()
        assertEquals("Import com.github.damontecres.wholphin.ui.util.items instead", emptyList<String>(), found)
    }
}
