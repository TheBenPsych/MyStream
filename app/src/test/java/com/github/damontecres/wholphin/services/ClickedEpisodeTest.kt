package com.github.damontecres.wholphin.services

import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.UserItemDataDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.UUID

/**
 * Ben 2026-12-07: a show opened from Continue watching must say "Resume S2 · E5" on Play straight away
 * (not plain "Play"), and Play must start exactly that episode.
 */
class ClickedEpisodeTest {
    private val show = UUID.randomUUID()

    private fun ep(
        season: Int,
        number: Int,
        played: Boolean = false,
        ticks: Long = 0L,
    ) = BaseItemDto(
        id = UUID.randomUUID(),
        type = BaseItemKind.EPISODE,
        name = "Episode $number",
        seriesId = show,
        parentIndexNumber = season,
        indexNumber = number,
        userData =
            UserItemDataDto(
                playbackPositionTicks = ticks,
                playCount = if (played) 1 else 0,
                isFavorite = false,
                played = played,
                key = "k",
                itemId = UUID.randomUUID(),
            ),
    )

    @Before
    fun reset() = ClickedEpisode.clear()

    @Test
    fun continueWatchingEpisodeIsRememberedForTheShowPage() {
        val e = ep(2, 5, ticks = 6_000_000_000L)
        ClickedEpisode.remember(e)
        assertEquals(e.id, ClickedEpisode.take(e.id)?.id)
        assertEquals("Resume S2 · E5", ClickedEpisode.playLabel(e))
    }

    @Test
    fun holidayRowEpisodeIsPinnedOnceEvenWhenWatched() {
        // Ben 2026-12-19: a watched Christmas special picked in the holiday row still opens on that episode
        val special = ep(0, 3, played = true)
        ClickedEpisode.pin(special)
        assertEquals(special.id, ClickedEpisode.takePinned(special.id)?.id)
        assertNull(ClickedEpisode.takePinned(special.id))
        assertEquals("Play Episode 3", ClickedEpisode.playLabel(special))
    }

    @Test
    fun onlyEpisodesPartWayThroughAreRemembered() {
        val fresh = ep(3, 1)
        val done = ep(1, 2, played = true, ticks = 100L)
        ClickedEpisode.remember(fresh)
        ClickedEpisode.remember(done)
        assertNull(ClickedEpisode.take(fresh.id))
        assertNull(ClickedEpisode.take(done.id))
        assertNull(ClickedEpisode.take(null))
    }

    @Test
    fun labels() {
        assertEquals("Play S2 · E6", ClickedEpisode.playLabel(ep(2, 6)))
        val movie = ep(0, 1).copy(name = "Mugen Train")
        assertEquals("Play Mugen Train", ClickedEpisode.playLabel(movie))
    }

    private fun source(path: String): String {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        return File(root, "com/github/damontecres/wholphin/$path").readText()
    }

    @Test
    fun showPageIsWiredToTheClickedEpisode() {
        // The episode card remembers itself, the show page is told which episode opened it, and the page's first
        // showing never wipes it (the old "Play" first, right episode later)
        assertTrue(source("data/model/BaseItem.kt").contains("ClickedEpisode"))
        assertTrue(source("ui/nav/DestinationContent.kt").contains("startEpisodeId = destination.seasonEpisode?.episodeId"))
        assertTrue(source("ui/detail/series/SeriesDetails.kt").contains(".take(startEpisodeId)"))
        val vm = source("ui/detail/series/SeriesViewModel.kt")
        assertTrue(vm.contains("if (returning) {\n                    nextUpReady = null"))
        // Play waits for the lookup already under way rather than asking again
        assertTrue(vm.contains("nextUpJob?.await()"))
    }
}
