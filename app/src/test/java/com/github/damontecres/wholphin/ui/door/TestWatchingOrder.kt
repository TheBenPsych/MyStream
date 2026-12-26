package com.github.damontecres.wholphin.ui.door

import com.github.damontecres.wholphin.data.model.BaseItem
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.UserItemDataDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class TestWatchingOrder {
    private val today = LocalDate.parse("2026-12-26")

    private fun daysAgo(days: Long): LocalDateTime = today.minusDays(days).atTime(9, 0)

    private fun seen(
        at: LocalDateTime?,
        ticks: Long = 0,
        played: Boolean = false,
    ) = UserItemDataDto(
        playbackPositionTicks = ticks,
        playCount = 0,
        isFavorite = false,
        lastPlayedDate = at,
        played = played,
        key = "key",
        itemId = UUID.randomUUID(),
    )

    private fun movie(
        name: String,
        stoppedDaysAgo: Long,
    ) = BaseItem(
        BaseItemDto(
            id = UUID.randomUUID(),
            type = BaseItemKind.MOVIE,
            name = name,
            userData = seen(daysAgo(stoppedDaysAgo), ticks = 5),
        ),
    )

    private fun next(
        name: String,
        series: UUID = UUID.randomUUID(),
        arrivedDaysAgo: Long = 200,
        airedDaysAgo: Long = arrivedDaysAgo,
    ) = BaseItem(
        BaseItemDto(
            id = UUID.randomUUID(),
            type = BaseItemKind.EPISODE,
            name = name,
            seriesId = series,
            seriesName = name,
            dateCreated = daysAgo(arrivedDaysAgo),
            premiereDate = daysAgo(airedDaysAgo),
        ),
    )

    private fun names(list: List<BaseItem>) = list.map { it.data.name }

    @Test
    fun `what you watched last comes first, part of the way or not`() {
        val severance = next("Severance")
        val bear = next("The Bear")
        val order =
            WatchingOrder.sort(
                partWay = listOf(movie("Dune", stoppedDaysAgo = 3), movie("Heat", stoppedDaysAgo = 40)),
                nextUp = listOf(bear, severance),
                lastWatched = mapOf(severance.titleId to daysAgo(1), bear.titleId to daysAgo(10)),
                today = today,
            )
        assertEquals(listOf("Severance", "Dune", "The Bear", "Heat"), names(order))
    }

    @Test
    fun `a next episode that just arrived brings its show to the front`() {
        val dandadan = next("Dandadan", arrivedDaysAgo = 1)
        val order =
            WatchingOrder.sort(
                partWay = listOf(movie("Dune", stoppedDaysAgo = 3)),
                nextUp = listOf(dandadan),
                lastWatched = mapOf(dandadan.titleId to daysAgo(30)),
                today = today,
            )
        assertEquals(listOf("Dandadan", "Dune"), names(order))
    }

    @Test
    fun `an old episode whose file was replaced is not new`() {
        assertTrue(WatchingOrder.isNew(next("New", arrivedDaysAgo = 1), today))
        assertFalse(WatchingOrder.isNew(next("Replaced", arrivedDaysAgo = 1, airedDaysAgo = 4000), today))
        assertFalse(WatchingOrder.isNew(next("Last month", arrivedDaysAgo = 20), today))
    }

    @Test
    fun `shows it knows nothing about keep Jellyfin's order at the end`() {
        val order =
            WatchingOrder.sort(
                partWay = listOf(movie("Dune", stoppedDaysAgo = 90)),
                nextUp = listOf(next("One"), next("Two")),
                lastWatched = emptyMap(),
                today = today,
            )
        assertEquals(listOf("Dune", "One", "Two"), names(order))
    }

    @Test
    fun `one card per show, the part way one`() {
        val show = UUID.randomUUID()
        val half =
            BaseItem(
                BaseItemDto(
                    id = UUID.randomUUID(),
                    type = BaseItemKind.EPISODE,
                    name = "Half",
                    seriesId = show,
                    userData = seen(daysAgo(2), ticks = 5),
                ),
            )
        assertEquals(listOf("Half"), names(WatchingOrder.sort(listOf(half), listOf(next("Next", show)), emptyMap(), today)))
    }
}
