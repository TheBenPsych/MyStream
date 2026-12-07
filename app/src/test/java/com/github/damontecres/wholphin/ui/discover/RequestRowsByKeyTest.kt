package com.github.damontecres.wholphin.ui.discover

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guard for the Requests > Anime crash (Ben 2026-12-07): the page picked its rows by a fixed place in a list
 * (trendRows[1]); when the MyAnimeList trending row was taken out the list had one row and the tab crashed on open.
 * The Requests pages must find a row by its key, never by a number in square brackets on a list of rows.
 */
class RequestRowsByKeyTest {
    @Test
    fun requestPagesNeverPickARowByAFixedPlace() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val dir = root.walkTopDown().first { it.isDirectory && it.path.endsWith("ui/discover") }
        val found =
            dir
                .listFiles { f -> f.extension == "kt" }
                .orEmpty()
                .flatMap { file ->
                    file.readLines().mapIndexedNotNull { i, line ->
                        val code = line.substringBefore("//")
                        if (FIXED_ROW.containsMatchIn(code)) "${file.name}:${i + 1}: ${line.trim()}" else null
                    }
                }
        assertTrue(
            "These lines pick a row by a fixed place. When a row is added or taken out the page crashes " +
                "(IndexOutOfBounds). Find it by its key instead, like rows.firstOrNull { it.key == \"top\" }:\n" +
                found.joinToString("\n"),
            found.isEmpty(),
        )
    }

    private companion object {
        /** someRows[1], firstRows[0], specs[2] ... */
        val FIXED_ROW = Regex("""\b\w*(Rows|rows|Specs|specs)\[\d+]""")
    }
}
