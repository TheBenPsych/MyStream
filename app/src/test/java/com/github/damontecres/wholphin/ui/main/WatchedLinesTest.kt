package com.github.damontecres.wholphin.ui.main

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.util.UUID

/** "Watched today" is one line for each person and show, not one for every press of play (full check batch 10) */
class WatchedLinesTest {
    private fun entry(
        text: String,
        time: String,
    ) = WatchedEntry(text, UUID(0, 1), LocalDateTime.of(2026, 12, 21, 20, 0), time)

    @Test
    fun `a show's episodes become one line, newest first`() {
        val lines =
            watchedLines(
                listOf(
                    entry("Ben is playing Severance - The You You Are on Living room", "Mon 9:10 PM"),
                    entry("Sam is playing Cars on Bedroom", "Mon 8:40 PM"),
                    entry("Ben is playing Severance - Half Loop on Living room", "Mon 8:20 PM"),
                    entry("Ben is playing Severance - Half Loop on Living room", "Mon 8:19 PM"),
                ),
            )
        assertEquals(
            listOf(
                WatchedLine("Ben · Severance", "2 episodes, last The You You Are · Living room · Mon 9:10 PM"),
                WatchedLine("Sam · Cars", "Bedroom · Mon 8:40 PM"),
            ),
            lines,
        )
    }

    @Test
    fun `the same show by two people stays two lines`() {
        val lines =
            watchedLines(
                listOf(entry("Ben is playing Bluey - Rain on TV", "1"), entry("Kids is playing Bluey - Rain on Tablet", "2")),
            )
        assertEquals(listOf("Ben · Bluey", "Kids · Bluey"), lines.map { it.title })
    }

    @Test
    fun `words it doesn't know stay as they are`() {
        assertEquals(listOf(WatchedLine("Something else", "3")), watchedLines(listOf(entry("Something else", "3"))))
    }
}
