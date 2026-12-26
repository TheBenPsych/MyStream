package com.github.damontecres.wholphin.ui.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SafeSurfaceTest {
    /** The TV library's own Surface closes the app when it is squeezed thinner than its border */
    @Test
    fun `no screen uses the surface that closes the app when it has no room`() {
        val unsafe =
            Regex("^import androidx\\.tv\\.material3\\.(Surface|\\*)$|^ *androidx\\.tv\\.material3\\.Surface\\(", RegexOption.MULTILINE)
        val sources = File("src/main/java")
        assertTrue("Run from the app folder", sources.isDirectory)
        val found =
            sources
                .walkTopDown()
                .filter { it.extension == "kt" && unsafe.containsMatchIn(it.readText()) }
                .map { it.name }
                .toList()
        assertEquals("Import com.github.damontecres.wholphin.ui.util.Surface instead", emptyList<String>(), found)
    }
}
