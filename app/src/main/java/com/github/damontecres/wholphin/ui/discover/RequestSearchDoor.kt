package com.github.damontecres.wholphin.ui.discover

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.ui.theme.BenflixColors

/** The three Requests search columns, in the main Search look */
internal enum class RequestSearchDoor(
    val title: String,
    val color: Color,
) {
    MOVIES("Movies", BenflixColors.Movies),
    SHOWS("Shows", BenflixColors.Shows),
    ANIME("Anime", BenflixColors.Shows),
}

/** Splits search results into Movies, Shows and Anime, plus People. Titles already on Benflix are left out. */
internal fun splitRequestResults(
    results: List<DiscoverItem>,
    anime: Set<Int>,
): Pair<Map<RequestSearchDoor, List<DiscoverItem>>, List<DiscoverItem>> {
    val askable = results.filter { it.type == SeerrItemType.PERSON || it.availability != SeerrAvailability.AVAILABLE }
    val doors =
        mapOf(
            RequestSearchDoor.MOVIES to askable.filter { it.type == SeerrItemType.MOVIE && it.id !in anime },
            RequestSearchDoor.SHOWS to askable.filter { it.type == SeerrItemType.TV && it.id !in anime },
            RequestSearchDoor.ANIME to
                askable.filter { (it.type == SeerrItemType.MOVIE || it.type == SeerrItemType.TV) && it.id in anime },
        )
    return doors to askable.filter { it.type == SeerrItemType.PERSON }
}
