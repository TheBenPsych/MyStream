package com.github.damontecres.wholphin.ui.door

import com.github.damontecres.wholphin.data.model.BaseItem
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.util.UUID

class TestTonight {
    private val today = LocalDate.parse("2026-12-22")

    private fun item(
        name: String,
        type: BaseItemKind = BaseItemKind.MOVIE,
        addedDaysAgo: Long = 100,
        series: UUID? = null,
    ) = BaseItem(
        BaseItemDto(
            id = UUID.randomUUID(),
            type = type,
            name = name,
            seriesId = series,
            seriesName = if (type == BaseItemKind.EPISODE) name else null,
            parentIndexNumber = if (type == BaseItemKind.EPISODE) 2 else null,
            indexNumber = if (type == BaseItemKind.EPISODE) 4 else null,
            dateCreated = today.minusDays(addedDaysAgo).atTime(9, 0),
        ),
    )

    private fun episode(
        name: String,
        addedDaysAgo: Long = 100,
        series: UUID = UUID.randomUUID(),
    ) = item(name, BaseItemKind.EPISODE, addedDaysAgo, series)

    private fun DoorRowData.shape() =
        parts.mapIndexed { n, p -> p.name to items.subList(p.at, parts.getOrNull(n + 1)?.at ?: items.size).map { it.title } }

    @Test
    fun `one row holds watching, arrived and coming up`() {
        val asked = item("Asked", addedDaysAgo = 0)
        val soon = SoonShow(item("Fallout", BaseItemKind.SERIES), 2, 2, today.plusDays(1))
        val row =
            Tonight.row(
                partWay = listOf(episode("Severance"), item("Dune")),
                nextUp = listOf(episode("The Bear"), episode("Dandadan", addedDaysAgo = 0)),
                newest = listOf(item("Weapons", addedDaysAgo = 0), asked, item("Old", addedDaysAgo = 30)),
                asked = setOf(asked.id),
                soon = listOf(soon),
                today = today,
            )
        assertEquals(
            listOf(
                "Keep watching" to listOf("Severance", "Dune", "The Bear"),
                "Arrived today" to listOf("Asked", "Dandadan", "Weapons"),
                "Coming up" to listOf("Fallout"),
            ),
            row.shape(),
        )
        assertEquals("Three new things today, one on the way.", row.note)
        assertEquals("You asked for this", row.chips[asked.id.toString()])
        assertEquals("Tomorrow · S2 · E2", row.chips[soon.show.id.toString()])
    }

    @Test
    fun `a long list keeps the rest at the end and loses nothing`() {
        val row =
            Tonight.row(
                partWay = (1..9).map { item("Half $it") },
                nextUp = (1..6).map { episode("Next $it") },
                newest = listOf(item("New", addedDaysAgo = 3)),
                asked = emptySet(),
                soon = emptyList(),
                today = today,
            )
        assertEquals(listOf("Keep watching", "Arrived this week", "More you're watching"), row.parts.map { it.name })
        assertEquals(listOf(0, Tonight.WATCHING, Tonight.WATCHING + 1), row.parts.map { it.at })
        assertEquals(16, row.items.size)
        assertEquals(16, row.items.distinctBy { it.id }.size)
    }

    @Test
    fun `a show you are on does not stand in coming up too`() {
        val series = item("Severance", BaseItemKind.SERIES)
        val row =
            Tonight.row(
                partWay = listOf(episode("Severance", series = series.id)),
                nextUp = emptyList(),
                newest = emptyList(),
                asked = emptySet(),
                soon = listOf(SoonShow(series, 2, 5, today.plusDays(3))),
                today = today,
            )
        assertEquals(listOf("Keep watching"), row.parts.map { it.name })
    }

    @Test
    fun `the top line in words`() {
        assertEquals("Two new things today, three on the way.", Tonight.line(2, 3))
        assertEquals("One new thing today.", Tonight.line(1, 0))
        assertEquals("Nothing new today, one on the way.", Tonight.line(0, 1))
        assertEquals("12 new things today.", Tonight.line(12, 0))
        assertNull(Tonight.line(0, 0))
    }

    @Test
    fun `days in words`() {
        assertEquals("Today", Tonight.dayWords(today, today))
        assertEquals("Tomorrow", Tonight.dayWords(today.plusDays(1), today))
        assertEquals("Sunday", Tonight.dayWords(LocalDate.parse("2026-12-27"), today))
        assertEquals("January 9", Tonight.dayWords(LocalDate.parse("2027-01-09"), today))
    }
}
