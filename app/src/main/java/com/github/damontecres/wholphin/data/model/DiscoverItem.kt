@file:UseSerializers(UUIDSerializer::class)

package com.github.damontecres.wholphin.data.model

import androidx.compose.runtime.Stable
import com.github.damontecres.wholphin.api.seerr.model.MovieMovieIdRatingsGet200Response
import com.github.damontecres.wholphin.api.seerr.model.TvTvIdRatingsGet200Response
import com.github.damontecres.wholphin.ui.detail.CardGridItem
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.util.LocalDateSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.serializer.UUIDSerializer
import java.time.LocalDate
import java.util.UUID

/**
 * The type of a Seerr/Discover object with mapping to the Jellyfin [BaseItemKind]
 */
@Serializable
enum class SeerrItemType(
    val baseItemKind: BaseItemKind?,
) {
    @SerialName("movie")
    MOVIE(BaseItemKind.MOVIE),

    @SerialName("tv")
    TV(BaseItemKind.SERIES),

    @SerialName("person")
    PERSON(BaseItemKind.PERSON),

    @SerialName("unknown")
    UNKNOWN(null),
    ;

    companion object {
        fun fromString(
            str: String?,
            fallback: SeerrItemType = UNKNOWN,
        ) = when (str) {
            "movie" -> MOVIE
            "tv" -> TV
            "person" -> PERSON
            else -> fallback
        }
    }
}

/**
 * How available is a particular discovered item within the Jellyfin server
 */
@Serializable
enum class SeerrAvailability(
    val status: Int,
) {
    // https://github.com/seerr-team/seerr/blob/develop/server/constants/media.ts#L14
    UNKNOWN(1),
    PENDING(2),
    PROCESSING(3),
    PARTIALLY_AVAILABLE(4),
    AVAILABLE(5),
    BLOCKLISTED(6),
    DELETED(7),
    ;

    companion object {
        fun from(status: Int?) = entries.firstOrNull { it.status == status }
    }
}

@Serializable
enum class RequestStatus(
    val status: Int,
) {
    UNKNOWN(0),
    PENDING(1),
    APPROVED(2),
    DECLINED(3),
    FAILURE(4),
    COMPLETED(5),
    ;

    companion object {
        fun from(status: Int?) = RequestStatus.entries.firstOrNull { it.status == status } ?: UNKNOWN
    }
}

/**
 * An item provided by a discovery service (ie Seerr). It may exist on the JF server as well, see [availability].
 */
@Stable
@Serializable
data class DiscoverItem(
    val id: Int,
    val type: SeerrItemType,
    val title: String?,
    val subtitle: String?,
    val overview: String?,
    val availability: SeerrAvailability,
    @Serializable(LocalDateSerializer::class) val releaseDate: LocalDate?,
    val posterUrl: String?,
    val backDropUrl: String?,
    val logoUrl: String?,
    val jellyfinItemId: UUID?,
    // Benflix: TMDB's score out of 10, when the list it came from has one
    val score: Double? = null,
    // Benflix: Japanese animation, so the Requests Movies/Shows tabs leave it to the Anime tab
    val isAnime: Boolean = false,
    // Benflix: any animation (TMDB genre 16), so title pages can tell cartoons from live action
    val isAnimation: Boolean = false,
    // Search (Ben 2026-12-14): how well known it is and where it's from, so the best known "The Voice" leads and
    // covers that share a name can say which is which ([which], e.g. "2011 · US", is only set for those)
    val popularity: Double? = null,
    val country: String? = null,
    val english: Boolean = true,
    val which: String? = null,
    // Ben 2026-12-23: a movie's first official digital or disc day ([releaseDate] is its cinema day), and whether that
    // was looked up at all (null + looked up = none listed yet)
    @Serializable(LocalDateSerializer::class) val homeDate: LocalDate? = null,
    val homeChecked: Boolean = false,
    // One Search (Ben 2026-12-26): porn or hentai. Only ever found by its exact name, and its cover stays hidden first
    val explicit: Boolean = false,
) : CardGridItem {
    override val gridId: String get() = id.toString()
    override val playable: Boolean = false
    override val sortName: String get() = title ?: ""

    val destination: Destination
        get() {
            val jfType = type.baseItemKind
            return if (jellyfinItemId != null && jfType != null) {
                Destination.MediaItem(
                    itemId = jellyfinItemId,
                    type = jfType,
                )
            } else {
                Destination.DiscoveredItem(this)
            }
        }
}

/**
 * A rating for a discovered item which is usually fetched separately from the item
 */
data class DiscoverRating(
    val criticRating: Int?,
    val audienceRating: Float?,
) {
    constructor(rating: MovieMovieIdRatingsGet200Response) : this(
        criticRating = rating.criticsScore,
        audienceRating = rating.audienceScore?.div(10f),
    )
    constructor(rating: TvTvIdRatingsGet200Response) : this(
        criticRating = rating.criticsScore,
        audienceRating = null,
    )
}
