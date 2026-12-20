package com.github.damontecres.wholphin.services

import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.MediaStream
import timber.log.Timber
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Ben 2026-12-20 (BoJack Horseman started in Italian): a show or movie made in the US (or another
 * English-speaking country) starts in English, even when the file marks another language as its default.
 *
 * Only when nobody picked a sound language: a track picked by hand, a sound picked earlier for the show, the
 * profile's own Audio language and the anime Sub/Dub rules all still win. A title known to come from a country
 * that doesn't speak English keeps the file's default (its own voices). When the country isn't known, English.
 */
object BenflixOriginAudio {
    /** Countries Jellyfin writes in ProductionLocations whose shows and films are in English */
    private val ENGLISH_COUNTRIES =
        setOf(
            "united states of america",
            "united states",
            "usa",
            "us",
            "united kingdom",
            "uk",
            "great britain",
            "england",
            "scotland",
            "wales",
            "canada",
            "australia",
            "ireland",
            "new zealand",
        )

    /** Countries looked up, by show id (episodes don't carry them, their show does) or movie id */
    private val showCountries = ConcurrentHashMap<UUID, List<String>>()

    fun isEnglishCountry(country: String): Boolean = country.trim().lowercase() in ENGLISH_COUNTRIES

    /** The countries this title was made in, or null when not known (yet) */
    fun countriesOf(item: BaseItemDto): List<String>? =
        item.productionLocations?.takeIf { it.isNotEmpty() }
            ?: (item.seriesId ?: item.id).let { showCountries[it] }?.takeIf { it.isNotEmpty() }

    /** True only when the title is known to be made somewhere that doesn't speak English */
    fun madeOutsideEnglish(item: BaseItemDto): Boolean {
        val countries = countriesOf(item) ?: return false
        return countries.none { isEnglishCountry(it) }
    }

    /** Looks up the countries once for an episode's show or a movie (short wait, nothing happens when Tower is slow) */
    suspend fun remember(
        api: ApiClient,
        item: BaseItemDto,
    ) {
        if (!item.productionLocations.isNullOrEmpty()) return
        val seriesId =
            when (item.type) {
                BaseItemKind.EPISODE -> item.seriesId ?: return
                BaseItemKind.MOVIE -> item.id
                else -> return
            }
        if (showCountries.containsKey(seriesId)) return
        try {
            val countries =
                withTimeoutOrNull(2_000L) {
                    api.userLibraryApi
                        .getItem(seriesId)
                        .content.productionLocations
                        .orEmpty()
                } ?: return
            showCountries[seriesId] = countries
        } catch (ex: Exception) {
            Timber.w(ex, "Could not look up the show's country for %s", seriesId)
        }
    }

    /** For tests */
    internal fun rememberForTest(
        seriesId: UUID,
        countries: List<String>,
    ) {
        showCountries[seriesId] = countries
    }

    /**
     * The English track to start on, or null to leave the normal pick (file default) alone: not made in an
     * English-speaking country, no English track, or the default track is already English.
     */
    fun englishStart(
        item: BaseItemDto,
        mainTracks: List<MediaStream>,
    ): MediaStream? {
        if (madeOutsideEnglish(item)) return null
        val default = mainTracks.firstOrNull { it.isDefault } ?: mainTracks.firstOrNull()
        if (default == null || BenflixDubChoice.isEnglish(default.language)) return null
        return BenflixDubChoice.englishAudio(mainTracks)
    }
}
