package com.github.damontecres.wholphin.services

import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.UserItemDataDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.util.UUID

class NextEpisodeTest {
    private fun ep(
        season: Int,
        number: Int,
        played: Boolean = false,
        ticks: Long = 0L,
        lastPlayed: LocalDateTime? = null,
    ) = BaseItemDto(
        id = UUID.randomUUID(),
        type = BaseItemKind.EPISODE,
        name = "S${season}E$number",
        parentIndexNumber = season,
        indexNumber = number,
        userData =
            UserItemDataDto(
                playbackPositionTicks = ticks,
                playCount = if (played) 1 else 0,
                isFavorite = false,
                played = played,
                lastPlayedDate = lastPlayed,
                key = "k",
                itemId = UUID.randomUUID(),
            ),
    )

    @Test
    fun oldPartlyWatchedEpisodeDoesNotWin() {
        // Ben's Big Bang Theory: S6 E7 has old saved progress, but E1 to E23 are all watched
        val eps =
            (1..24).map { n ->
                when {
                    n == 7 -> ep(6, n, played = true, ticks = 5_000_000_000L)
                    n <= 23 -> ep(6, n, played = true)
                    else -> ep(6, n)
                }
            }
        assertEquals("S6E24", NextEpisode.choose(eps)?.name)
    }

    @Test
    fun episodeInProgressAfterTheLastWatchedIsResumed() {
        val eps = listOf(ep(1, 1, played = true), ep(1, 2, ticks = 100L), ep(1, 3))
        assertEquals("S1E2", NextEpisode.choose(eps)?.name)
    }

    @Test
    fun straySpotFurtherAheadDoesNotWin() {
        // R1 (Ben 2026-12-17): finished E5 today, E9 was opened by mistake last week: next is E6, not "Resume E9"
        val eps =
            (1..12).map { n ->
                when {
                    n == 5 -> ep(1, n, played = true, lastPlayed = today)
                    n < 5 -> ep(1, n, played = true, lastPlayed = lastWeek)
                    n == 9 -> ep(1, n, ticks = 3_000_000_000L, lastPlayed = lastWeek)
                    else -> ep(1, n)
                }
            }
        assertEquals("S1E6", NextEpisode.choose(eps)?.name)
    }

    @Test
    fun nextSeasonAndSpecialsLeftOut() {
        val eps = listOf(ep(0, 1), ep(2, 1), ep(1, 2, played = true), ep(1, 1, played = true))
        assertEquals("S2E1", NextEpisode.choose(eps)?.name)
    }

    @Test
    fun nothingWatchedStartsAtTheBeginning() {
        assertEquals("S1E1", NextEpisode.choose(listOf(ep(1, 2), ep(1, 1)))?.name)
    }

    @Test
    fun movieAfterSeasonOneComesNext() {
        // Demon Slayer: Mugen Train is filed as a special that airs after Season 1
        val movie =
            ep(0, 2).copy(
                name = "Mugen Train",
                runTimeTicks = 117L * 60L * 10_000_000L,
                airsAfterSeasonNumber = 1,
            )
        val eps = listOf(ep(1, 1, played = true), ep(1, 2, played = true), movie, ep(2, 1), ep(0, 1))
        assertEquals("Mugen Train", NextEpisode.choose(eps)?.name)
        assertEquals("Mugen Train", NextEpisode.movieBefore(eps, eps[3].id)?.name)
        assertNull(NextEpisode.movieBefore(eps, eps[1].id))
    }

    @Test
    fun movieByDateWhenThereIsNoNote() {
        val d = java.time.LocalDateTime.of(2020, 10, 16, 0, 0)
        val movie = ep(0, 5).copy(name = "Movie", runTimeTicks = 100L * 60L * 10_000_000L, premiereDate = d)
        val eps = listOf(ep(1, 1, played = true).copy(premiereDate = d.minusYears(1)), ep(2, 1).copy(premiereDate = d.plusYears(1)), movie)
        assertEquals("Movie", NextEpisode.choose(eps)?.name)
    }

    @Test
    fun allWatchedGivesNothing() {
        assertNull(NextEpisode.choose(listOf(ep(1, 1, played = true), ep(1, 2, played = true))))
    }

    private val lastWeek = LocalDateTime.of(2026, 11, 27, 20, 0)
    private val today = LocalDateTime.of(2026, 12, 4, 20, 0)

    @Test
    fun rewatchingAFinishedShowResumesTheEpisodeYouWentBackTo() {
        // Finished all 10 last week, went back to E3 today and stopped half way
        val eps =
            (1..10).map { n ->
                if (n ==
                    3
                ) {
                    ep(1, n, played = true, ticks = 9_000_000_000L, lastPlayed = today)
                } else {
                    ep(1, n, played = true, lastPlayed = lastWeek)
                }
            }
        assertEquals("S1E3", NextEpisode.choose(eps)?.name)
    }

    @Test
    fun finishingARewatchedEpisodeOffersTheOneRightAfter() {
        // Far into the show (E1 to E8 of 12), went back and finished E3 today: next is E4, not E9
        val eps =
            (1..12).map { n ->
                when {
                    n == 3 -> ep(1, n, played = true, lastPlayed = today)
                    n <= 8 -> ep(1, n, played = true, lastPlayed = lastWeek)
                    else -> ep(1, n)
                }
            }
        assertEquals("S1E4", NextEpisode.choose(eps)?.name)
    }

    @Test
    fun episodesMarkedWatchedTogetherAreNotARewatch() {
        // A batch marked watched a few seconds apart, in any order: still the first unwatched one
        val eps =
            (1..6).map { n ->
                if (n <= 4) ep(1, n, played = true, lastPlayed = today.plusSeconds((5 - n).toLong())) else ep(1, n)
            }
        assertEquals("S1E5", NextEpisode.choose(eps)?.name)
    }

    @Test
    fun episodeStoppedPartWayMostRecentlyIsResumedEvenWhenLaterOnesAreWatched() {
        // Ben's Overlord (2026-12-09): S2 E4 marked watched, but S2 E3 was the last one played and stopped half way
        val eps =
            (1..8).map { n ->
                when {
                    n == 3 -> ep(2, n, ticks = 9_000_000_000L, lastPlayed = today)
                    n <= 4 -> ep(2, n, played = true, lastPlayed = today.minusMinutes(5))
                    else -> ep(2, n)
                }
            }
        assertEquals("S2E3", NextEpisode.choose(eps)?.name)
    }

    @Test
    fun watchedEpisodeWithASpotPlayedMostRecentlyIsResumed() {
        val eps =
            (1..6).map { n ->
                when {
                    n == 5 -> ep(2, n, played = true, ticks = 9_000_000_000L, lastPlayed = today)
                    n < 5 -> ep(2, n, played = true, lastPlayed = lastWeek)
                    else -> ep(2, n)
                }
            }
        assertEquals("S2E5", NextEpisode.choose(eps)?.name)
    }

    @Test
    fun rewatchReachingTheFurthestEpisodeCarriesOn() {
        val eps =
            (1..6).map { n ->
                when {
                    n == 4 -> ep(1, n, played = true, lastPlayed = today)
                    n < 4 -> ep(1, n, played = true, lastPlayed = lastWeek)
                    else -> ep(1, n)
                }
            }
        assertEquals("S1E5", NextEpisode.choose(eps)?.name)
    }

    @Test
    fun partWayEpisodePlayedLastSettlesItsShowWithoutTheWholeList() {
        val show = UUID.randomUUID()
        val now = ep(3, 7, ticks = 100L, lastPlayed = today).copy(seriesId = show)
        val before = ep(3, 6, played = true, lastPlayed = lastWeek).copy(seriesId = show)
        assertEquals(setOf(now.id), NextEpisode.settledByLastPlayed(listOf(now), listOf(now, before)))
        assertEquals(now.id, NextEpisode.choose(listOf(before, now))?.id)
    }

    @Test
    fun straySpotIsNotSettledSoTheShowIsCheckedInFull() {
        val show = UUID.randomUUID()
        val stray = ep(1, 9, ticks = 100L, lastPlayed = lastWeek).copy(seriesId = show)
        val finished = ep(1, 5, played = true, lastPlayed = today).copy(seriesId = show)
        assertEquals(emptySet<UUID>(), NextEpisode.settledByLastPlayed(listOf(stray), listOf(finished, stray)))
        // Not in the short list at all, or the list couldn't be asked: checked in full too
        assertEquals(emptySet<UUID>(), NextEpisode.settledByLastPlayed(listOf(stray), emptyList()))
    }

    @Test
    fun shortSpecialNeverSettlesItsShow() {
        val special = ep(0, 1, ticks = 100L, lastPlayed = today).copy(seriesId = UUID.randomUUID())
        assertEquals(emptySet<UUID>(), NextEpisode.settledByLastPlayed(listOf(special), listOf(special)))
    }
}
