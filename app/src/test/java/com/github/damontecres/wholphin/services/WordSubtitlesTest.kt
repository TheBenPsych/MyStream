package com.github.damontecres.wholphin.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Word subtitles go before blocky picture ones from a disc (Ben 2026-12-23, Family Guy) */
class WordSubtitlesTest {
    private fun pictures(
        index: Int,
        lang: String? = "eng",
        forced: Boolean = false,
    ) = subtitle(index, lang, default = true, forced = forced).copy(isTextSubtitleStream = false, codec = "DVDSUB")

    @Test
    fun wordsInTheSameLanguageWin() {
        val pictures = pictures(2)
        val candidates = listOf(pictures, subtitle(3, "spa"), subtitle(4, "eng", external = true))
        assertEquals(4, BenflixWordSubtitles.twin(pictures, candidates)?.index)
    }

    @Test
    fun plainWordsBeforeOnesThatDescribeSounds() {
        val pictures = pictures(2)
        val candidates = listOf(pictures, subtitle(3, "eng", sdh = true), subtitle(4, "eng"))
        assertEquals(4, BenflixWordSubtitles.twin(pictures, candidates)?.index)
    }

    @Test
    fun forcedAndFullNeverSwap() {
        val full = pictures(2)
        val forced = pictures(3, forced = true)
        assertNull(BenflixWordSubtitles.twin(full, listOf(full, subtitle(4, "eng", forced = true))))
        assertNull(BenflixWordSubtitles.twin(forced, listOf(forced, subtitle(4, "eng"))))
    }

    @Test
    fun nothingChangesWithoutAMatch() {
        val pictures = pictures(2)
        assertNull(BenflixWordSubtitles.twin(pictures, listOf(pictures, subtitle(3, "spa"))))
        assertNull(BenflixWordSubtitles.twin(subtitle(3, "eng"), listOf(pictures, subtitle(3, "eng"), subtitle(4, "eng"))))
        assertNull(BenflixWordSubtitles.twin(null, listOf(pictures)))
    }
}
