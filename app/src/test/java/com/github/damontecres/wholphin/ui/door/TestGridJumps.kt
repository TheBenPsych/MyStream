package com.github.damontecres.wholphin.ui.door

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class TestGridJumps {
    private val today = LocalDate.of(2026, 12, 26)

    private fun words(
        sort: TitleSort,
        vararg headings: String,
    ): List<GridJump> {
        Locale.setDefault(Locale.US)
        return gridJumps(headings.mapIndexed { index, it -> it to index * 10 }, sort, today)
    }

    @Test
    fun `This year has its months and older ones fold into their year`() {
        assertEquals(
            listOf(
                GridJump("New", 0),
                GridJump("Dec", 10),
                GridJump("Nov", 20),
                GridJump("2025", 30),
                GridJump("2024", 50),
                GridJump("Older", 60),
            ),
            words(
                TitleSort.NEWEST,
                "This week",
                "This month",
                "November 2026",
                "December 2025",
                "March 2025",
                "June 2024",
                "Some time ago",
            ),
        )
    }

    @Test
    fun `The last cover of every line is known`() {
        val heads = listOf(true, false, false, false, false, true, false, false, false)
        assertEquals(setOf(3, 4, 8), lineEnds(heads, 3))
        assertEquals(setOf(2, 4, 7, 8), lineEnds(heads, 2))
    }

    @Test
    fun `Scores and letters stay short`() {
        assertEquals(
            listOf(
                "8+",
                "7+",
                "6+",
                "Low",
                "?",
            ),
            words(TitleSort.SCORE, "8 and up", "7 to 8", "6 to 7", "Under 6", "No score").map {
                it.label
            },
        )
        assertEquals(listOf("#", "A", "B"), words(TitleSort.A_TO_Z, "#", "A", "B").map { it.label })
    }
}
