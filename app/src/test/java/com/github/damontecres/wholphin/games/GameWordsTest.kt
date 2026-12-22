package com.github.damontecres.wholphin.games

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameWordsTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 1_000L * day

    private fun game(
        id: Int,
        daysAgo: Long,
        pinned: Boolean = false,
    ) = DownloadedGame(
        ref = GameRef(id = id, name = "Game $id", slug = "snes", consoleName = "Super Nintendo", coverUrl = null),
        startFile = "g.sfc",
        bytes = 1000,
        lastPlayed = now - daysAgo * day,
        pinned = pinned,
    )

    @Test
    fun coverSaysDownloadOrDownloaded() {
        assertEquals("Download", GameWords.coverWord(false))
        assertEquals("Downloaded", GameWords.coverWord(true))
    }

    @Test
    fun nothingIsTidiedWhileThereIsSpace() {
        val games = listOf(game(1, 400))
        assertTrue(GameWords.tidyPicks(games, now, GameWords.TIDY_LOW_SPACE).isEmpty())
    }

    @Test
    fun lowSpaceTidiesOnlyOldUnpinnedGamesOldestFirst() {
        val games = listOf(game(1, 61), game(2, 59), game(3, 200), game(4, 300, pinned = true))
        assertEquals(listOf(3, 1), GameWords.tidyPicks(games, now, 100))
    }

    @Test
    fun smallGamesNeverStream() {
        assertTrue(GameWords.streamOffReason(PowerNeed.LIGHT).contains("never streams"))
        assertTrue(GameWords.streamOffReason(PowerNeed.HEAVY).contains("coming soon"))
    }

    @Test
    fun playStationGamesAreNotCalledSmall() {
        assertTrue(GameWords.streamOffReason(PowerNeed.MEDIUM).contains("doesn't stream"))
        assertTrue(!GameWords.streamOffReason(PowerNeed.MEDIUM).contains("seconds"))
    }

    @Test
    fun keepPlayingSaysWhenItDownloadsFirst() {
        assertEquals("Played 2 h 5 min", GameWords.keepPlayingNote(true, "400 MB", "Played 2 h 5 min"))
        assertTrue(GameWords.keepPlayingNote(false, "400 MB", "Played 2 h 5 min")!!.contains("400 MB"))
        assertTrue(GameWords.keepPlayingNote(false, null, null)!!.startsWith("Downloads first"))
    }
}
