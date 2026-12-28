package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/** What Glowfin can do with a show in the live guide besides turning its channel on */
sealed interface LiveMatch {
    /** Glowfin has it: the movie, or the very episode. Watch from the start plays it, without ads. */
    data class Have(
        val item: BaseItem,
    ) : LiveMatch

    /** Glowfin doesn't have it, and Requests knows it: Ask for it */
    data class Ask(
        val item: DiscoverItem,
    ) : LiveMatch
}

/**
 * Finds what's on live TV among Glowfin's own movies and shows (Ben 2026-12-28, "Build it with all four"). It only
 * answers when the guide names the title clearly: the same name, the same year where both say one, and for a show the
 * very episode. When in doubt it finds nothing, so a button never plays the wrong thing.
 */
@Singleton
class LiveTitles
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val seerr: SeerrService,
    ) {
        /** Answers from this run, by the show's name, year and episode. Something asked for can arrive, so not for ever. */
        private val answers = ConcurrentHashMap<String, Pair<Long, LiveMatch?>>()

        /** The movies and shows you watched or hearted, by [titleKey] */
        suspend fun known(): Map<String, KnownTitle> =
            withContext(WholphinDispatchers.IO) {
                coroutineScope {
                    val episodes =
                        async {
                            items(
                                played(BaseItemKind.EPISODE).copy(limit = EPISODES_BACK),
                            ).filter { it.seriesId != null }.distinctBy { it.seriesId }
                        }
                    val movies = async { items(played(BaseItemKind.MOVIE).copy(limit = MOVIES_BACK)) }
                    val hearts =
                        async {
                            items(
                                GetItemsRequest(
                                    userId = userId,
                                    includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                                    recursive = true,
                                    isFavorite = true,
                                    enableImages = false,
                                ),
                            )
                        }
                    buildMap {
                        hearts.await().forEach { put(titleKey(it.name), KnownTitle(it.id, watched = false)) }
                        movies.await().forEach { put(titleKey(it.name), KnownTitle(it.id, watched = true)) }
                        episodes.await().forEach { put(titleKey(it.seriesName), KnownTitle(it.seriesId!!, watched = true)) }
                        remove("")
                    }
                }
            }

        private val userId get() = serverRepository.currentUser?.id

        private fun played(type: BaseItemKind) =
            GetItemsRequest(
                userId = userId,
                includeItemTypes = listOf(type),
                recursive = true,
                isPlayed = true,
                sortBy = listOf(ItemSortBy.DATE_PLAYED),
                sortOrder = listOf(SortOrder.DESCENDING),
                enableImages = false,
            )

        private suspend fun items(request: GetItemsRequest): List<BaseItemDto> =
            quietly(emptyList()) {
                api.itemsApi
                    .getItems(request)
                    .content.items
            }

        /** What Glowfin can do with [program], or null when it can't tell for sure */
        suspend fun find(
            schedule: ChannelSchedule,
            program: ChannelProgram,
        ): LiveMatch? {
            val name = program.showName()
            if (program.noGuide || schedule.type in NEVER_LOOKED_UP || titleKey(name).length < 2) return null
            // "Movie", "News"... or the channel's own name says nothing about what is on
            if (titleKey(name) in NOT_A_TITLE) return null
            val data = program.item.data
            val movie = program.isMovie(schedule.type)
            val id =
                listOf(
                    titleKey(name),
                    movie,
                    data.productionYear,
                    data.parentIndexNumber,
                    data.indexNumber,
                    data.episodeTitle,
                ).joinToString("|")
            val now = System.currentTimeMillis()
            answers[id]?.let { (at, answer) -> if (now - at < ANSWER_MS) return answer }
            return withContext(WholphinDispatchers.IO) {
                val found =
                    quietly<Found>(Found.Unsure) {
                        if (movie) ownMovie(name, data.productionYear) else ownEpisode(name, data)
                    }
                val answer =
                    when (found) {
                        is Found.Yes -> LiveMatch.Have(found.item)
                        Found.Unsure -> null
                        Found.No -> quietly(null) { ask(name, data.productionYear, movie) }
                    }
                answers[id] = now to answer
                answer
            }
        }

        private sealed interface Found {
            class Yes(
                val item: BaseItem,
            ) : Found

            /** Not on Glowfin, so it can be asked for */
            data object No : Found

            /** Glowfin has the show, but not this episode or it can't tell which one it is */
            data object Unsure : Found
        }

        private suspend fun called(
            name: String,
            type: BaseItemKind,
        ): List<BaseItemDto> =
            api.itemsApi
                .getItems(
                    GetItemsRequest(
                        userId = userId,
                        searchTerm = name.replace(YEAR, "").trim(),
                        includeItemTypes = listOf(type),
                        recursive = true,
                        limit = 30,
                    ),
                ).content.items
                .filter { titleKey(it.name) == titleKey(name) }

        private suspend fun ownMovie(
            name: String,
            year: Int?,
        ): Found {
            val named = called(name, BaseItemKind.MOVIE)
            val same = named.filter { sameYear(it.productionYear, year) }
            return when {
                named.isEmpty() -> Found.No

                // Two movies with this name and no year in the guide: it could be either
                same.size > 1 -> Found.Unsure

                same.size == 1 -> Found.Yes(BaseItem(same.single()))

                else -> Found.No
            }
        }

        private suspend fun ownEpisode(
            name: String,
            on: BaseItemDto,
        ): Found {
            val series = called(name, BaseItemKind.SERIES)
            if (series.isEmpty()) return Found.No
            val show = series.singleOrNull() ?: return Found.Unsure
            val called = titleKey(on.episodeTitle)
            if (called.isEmpty() && (on.parentIndexNumber == null || on.indexNumber == null)) return Found.Unsure
            val episodes =
                api.tvShowsApi
                    .getEpisodes(GetEpisodesRequest(seriesId = show.id, userId = userId, enableUserData = false))
                    .content.items
                    .filter { it.locationType != org.jellyfin.sdk.model.api.LocationType.VIRTUAL }
            return pickEpisode(episodes, called, on.parentIndexNumber, on.indexNumber)
                ?.let { Found.Yes(BaseItem(it)) }
                ?: Found.Unsure
        }

        private suspend fun ask(
            name: String,
            year: Int?,
            movie: Boolean,
        ): LiveMatch.Ask? {
            if (KidsMode.isActive || !seerr.active.first()) return null
            val type = if (movie) SeerrItemType.MOVIE else SeerrItemType.TV
            val named =
                seerr
                    .search(name.replace(YEAR, "").trim(), pages = 1)
                    .filter { it.adult != true }
                    .map { seerr.createDiscoverItem(it) }
                    .filter { it.type == type && titleKey(it.title) == titleKey(name) && sameYear(it.releaseDate?.year, year) }
            // A movie with a namesake and no year in the guide: it could be either. For a show the best known one leads.
            val pick = if (movie && year == null) named.singleOrNull() else named.firstOrNull()
            return pick?.let { LiveMatch.Ask(it) }
        }

        /** Watch from the start, or Ask for it; [leavePlayer] when it was pressed while watching the channel */
        fun open(
            match: LiveMatch,
            navigation: NavigationManager,
            leavePlayer: Boolean = false,
        ) {
            if (leavePlayer) {
                ChannelSession.stopWatching()
                navigation.goBack()
            }
            navigation.navigateTo(
                when (match) {
                    is LiveMatch.Have -> Destination.Playback(match.item.id, 0L)
                    is LiveMatch.Ask -> Destination.DiscoveredItem(match.item)
                },
            )
        }

        private suspend fun <T> quietly(
            otherwise: T,
            block: suspend () -> T,
        ): T =
            try {
                block()
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.i(ex, "Live TV: looking a title up")
                otherwise
            }

        companion object {
            private const val EPISODES_BACK = 600
            private const val MOVIES_BACK = 400
            private const val ANSWER_MS = 20 * 60_000L

            /** These are never a title on Glowfin */
            private val NEVER_LOOKED_UP = BACKGROUND_TYPES + listOf("News", "Local News", "Sports", "Shopping & Faith")
            private val NOT_A_TITLE = setOf("movie", "movies", "news", "live", "tobeannounced", "tba", "paidprogramming", "infomercial")
        }
    }

private val YEAR = Regex("""\s*\((19|20)\d\d\)\s*$""")

/** The guide's year and Glowfin's can be one apart; when one of them doesn't say, that's no reason against it */
internal fun sameYear(
    one: Int?,
    other: Int?,
): Boolean = one == null || other == null || abs(one - other) <= 1

/** The episode called [called] (a [titleKey]), else the one with these numbers when no name speaks against it */
internal fun pickEpisode(
    episodes: List<BaseItemDto>,
    called: String,
    season: Int?,
    number: Int?,
): BaseItemDto? {
    val byNumber = episodes.firstOrNull { season != null && number != null && it.parentIndexNumber == season && it.indexNumber == number }
    if (called.isEmpty()) return byNumber
    val byName = episodes.filter { titleKey(it.name) == called }
    // Two episodes called "Pilot": the numbers say which. A guide that counts differently never plays the wrong one.
    return byName.firstOrNull { it.id == byNumber?.id } ?: byName.singleOrNull()
}
