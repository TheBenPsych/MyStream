package com.github.damontecres.wholphin.ui.door

import com.github.damontecres.wholphin.data.model.BaseItem
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertEquals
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

    private fun List<DoorRowData>.shape() = filter { !it.isEmpty }.map { row -> row.title to row.items.map { it.title } }

    @Test
    fun `four rows hold watching, new episodes, arrived and coming up`() {
        val asked = item("Asked", addedDaysAgo = 0)
        val soon = SoonShow(item("Fallout", BaseItemKind.SERIES), 2, 2, today.plusDays(1))
        val rows =
            Tonight.rows(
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
                "New episodes for you" to listOf("Dandadan"),
                "Arrived today" to listOf("Asked", "Weapons"),
                "Coming up" to listOf("Fallout"),
            ),
            rows.shape(),
        )
        val dandadan = rows[1].items[0].id.toString()
        assertEquals("S2 · E4 · Today", rows[1].chips[dandadan])
        assertEquals("S2 · E4 · arrived today", rows[1].notes[dandadan])
        assertEquals("You asked", rows[2].chips[asked.id.toString()])
        assertEquals("Tomorrow", rows[3].days[soon.show.id.toString()])
        assertEquals("Season 2, episode 2 · Tomorrow", rows[3].notes[soon.show.id.toString()])
    }

    @Test
    fun `a long list loses nothing`() {
        val rows =
            Tonight.rows(
                partWay = (1..9).map { item("Half $it") },
                nextUp = (1..6).map { episode("Next $it") },
                newest = listOf(item("New", addedDaysAgo = 3)),
                asked = emptySet(),
                soon = emptyList(),
                today = today,
            )
        assertEquals(listOf("Keep watching", "Arrived this week"), rows.shape().map { it.first })
        assertEquals(15, rows[0].items.size)
        assertEquals(16, rows.flatMap { it.items }.distinctBy { it.id }.size)
    }

    private fun watching(
        partWay: List<BaseItem> = emptyList(),
        nextUp: List<BaseItem>,
        withNewEpisodes: Boolean = true,
    ) = Tonight.rows(
        partWay = partWay,
        nextUp = nextUp,
        newest = emptyList(),
        asked = emptySet(),
        soon = emptyList(),
        today = today,
        withNewEpisodes = withNewEpisodes,
    )

    @Test
    fun `new episodes stand newest first for a week and then join keep watching`() {
        val rows =
            watching(
                nextUp =
                    listOf(
                        episode("Six days", addedDaysAgo = 6),
                        episode("A week", addedDaysAgo = 7),
                        episode("Yesterday", addedDaysAgo = 1),
                    ),
            )
        assertEquals(
            listOf("Keep watching" to listOf("A week"), "New episodes for you" to listOf("Yesterday", "Six days")),
            rows.shape(),
        )
        assertEquals(listOf("S2 · E4 · Yesterday", "S2 · E4 · Wednesday"), rows[1].items.map { rows[1].chips[it.id.toString()] })
        assertEquals("S2 · E4 · arrived Wednesday", rows[1].notes[rows[1].items[1].id.toString()])
    }

    @Test
    fun `a show you are part way through stays in keep watching only`() {
        val series = UUID.randomUUID()
        val rows =
            watching(
                partWay = listOf(episode("Severance", series = series)),
                nextUp = listOf(episode("Severance", addedDaysAgo = 0, series = series)),
            )
        assertEquals(listOf("Keep watching" to listOf("Severance")), rows.shape())
    }

    @Test
    fun `with the row switched off a new episode stands in keep watching`() {
        val rows = watching(nextUp = listOf(episode("Dandadan", addedDaysAgo = 0)), withNewEpisodes = false)
        assertEquals(listOf("Keep watching" to listOf("Dandadan")), rows.shape())
    }

    @Test
    fun `a show you are on does not stand in coming up too`() {
        val series = item("Severance", BaseItemKind.SERIES)
        val rows =
            Tonight.rows(
                partWay = listOf(episode("Severance", series = series.id)),
                nextUp = emptyList(),
                newest = emptyList(),
                asked = emptySet(),
                soon = listOf(SoonShow(series, 2, 5, today.plusDays(3))),
                today = today,
            )
        assertEquals(listOf("Keep watching"), rows.shape().map { it.first })
    }

    @Test
    fun `days in words`() {
        assertEquals("Today", Tonight.dayWords(today, today))
        assertEquals("Tomorrow", Tonight.dayWords(today.plusDays(1), today))
        assertEquals("Sunday", Tonight.dayWords(LocalDate.parse("2026-12-27"), today))
        assertEquals("January 9", Tonight.dayWords(LocalDate.parse("2027-01-09"), today))
    }
}
