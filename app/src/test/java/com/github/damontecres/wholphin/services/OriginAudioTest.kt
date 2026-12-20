package com.github.damontecres.wholphin.services

import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert
import org.junit.Test
import java.util.UUID

/** Ben 2026-12-20: BoJack Horseman (US) started in Italian because the file marks Italian as default */
class OriginAudioTest {
    private val italianDefault = listOf(audio(1, "ita", default = true), audio(2, "eng"))

    private fun episode(seriesId: UUID) = BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.EPISODE, seriesId = seriesId)

    @Test
    fun usShowStartsInEnglish() {
        val show = UUID.randomUUID()
        BenflixOriginAudio.rememberForTest(show, listOf("United States of America"))
        Assert.assertEquals(2, BenflixOriginAudio.englishStart(episode(show), italianDefault)?.index)
    }

    @Test
    fun unknownCountryStartsInEnglish() {
        Assert.assertEquals(2, BenflixOriginAudio.englishStart(episode(UUID.randomUUID()), italianDefault)?.index)
    }

    @Test
    fun italianFilmKeepsItsOwnVoices() {
        val movie = BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.MOVIE, productionLocations = listOf("Italy"))
        Assert.assertNull(BenflixOriginAudio.englishStart(movie, italianDefault))
    }

    @Test
    fun englishDefaultLeftAlone() {
        val tracks = listOf(audio(1, "eng", default = true), audio(2, "ita"))
        Assert.assertNull(BenflixOriginAudio.englishStart(episode(UUID.randomUUID()), tracks))
    }

    @Test
    fun noEnglishTrackLeftAlone() {
        val tracks = listOf(audio(1, "ita", default = true), audio(2, "fre"))
        Assert.assertNull(BenflixOriginAudio.englishStart(episode(UUID.randomUUID()), tracks))
    }
}
