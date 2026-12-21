package com.github.damontecres.wholphin.ui.detail.collection

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.UserItemDataDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.util.UUID

class CollectionOrderTest {
    private val today = LocalDate.of(2026, 12, 21)

    private fun movie(
        name: String,
        year: Int,
        played: Boolean = false,
        ticks: Long = 0L,
    ) = BaseItem(
        BaseItemDto(
            id = UUID.randomUUID(),
            type = BaseItemKind.MOVIE,
            name = name,
            productionYear = year,
            userData =
                UserItemDataDto(
                    playbackPositionTicks = ticks,
                    playCount = 0,
                    isFavorite = false,
                    played = played,
                    key = "k",
                    itemId = UUID.randomUUID(),
                ),
        ),
        false,
    )

    private fun missing(
        id: Int,
        date: LocalDate?,
        availability: SeerrAvailability = SeerrAvailability.UNKNOWN,
    ) = DiscoverItem(
        id = id,
        type = SeerrItemType.MOVIE,
        title = "Missing $id",
        subtitle = null,
        overview = null,
        availability = availability,
        releaseDate = date,
        posterUrl = null,
        backDropUrl = null,
        logoUrl = null,
        jellyfinItemId = null,
    )

    @Test
    fun missingMoviesSitInTheirOwnSpot() {
        val state =
            CollectionState(
                items = listOf(movie("One", 2000), movie("Three", 2010)),
                missing = listOf(missing(4, null), missing(2, LocalDate.of(2005, 5, 1))),
            )
        assertEquals(
            listOf("One", "Missing 2", "Three", "Missing 4"),
            state.parts.map { it.item?.name ?: it.missing?.title },
        )
    }

    @Test
    fun onlyMoviesThatAreOutAndNotAskedForCanBeAskedFor() {
        val state =
            CollectionState(
                missing =
                    listOf(
                        missing(1, LocalDate.of(2020, 1, 1)),
                        missing(2, LocalDate.of(2020, 1, 1), SeerrAvailability.PENDING),
                        missing(3, LocalDate.of(2027, 6, 1)),
                        missing(4, null),
                    ),
            )
        assertEquals(listOf(1), state.canAsk(today).map { it.id })
    }

    @Test
    fun playGoesOnWhereYouAre() {
        assertEquals("Two", collectionNext(listOf(movie("One", 2000), movie("Two", 2005, ticks = 5L)))?.name)
        assertEquals("Two", collectionNext(listOf(movie("One", 2000, played = true), movie("Two", 2005)))?.name)
        assertEquals("One", collectionNext(listOf(movie("One", 2000, played = true), movie("Two", 2005, played = true)))?.name)
        assertNull(collectionNext(emptyList()))
    }

    @Test
    fun yearsAreSaidOnce() {
        assertEquals("2000 to 2010", collectionYears(listOf(LocalDate.of(2010, 1, 1), null, LocalDate.of(2000, 1, 1))))
        assertEquals("2010", collectionYears(listOf(LocalDate.of(2010, 1, 1), LocalDate.of(2010, 9, 1))))
        assertNull(collectionYears(listOf(null)))
    }
}
