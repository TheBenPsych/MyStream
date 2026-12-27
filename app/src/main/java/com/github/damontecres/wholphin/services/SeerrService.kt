package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.api.seerr.RequestApi
import com.github.damontecres.wholphin.api.seerr.SeerrApiClient
import com.github.damontecres.wholphin.api.seerr.model.CreditCast
import com.github.damontecres.wholphin.api.seerr.model.CreditCrew
import com.github.damontecres.wholphin.api.seerr.model.MediaInfo
import com.github.damontecres.wholphin.api.seerr.model.MediaRequest
import com.github.damontecres.wholphin.api.seerr.model.MovieDetails
import com.github.damontecres.wholphin.api.seerr.model.MovieResult
import com.github.damontecres.wholphin.api.seerr.model.RootFolder
import com.github.damontecres.wholphin.api.seerr.model.SearchGet200ResponseResultsInner
import com.github.damontecres.wholphin.api.seerr.model.Season
import com.github.damontecres.wholphin.api.seerr.model.ServiceProfile
import com.github.damontecres.wholphin.api.seerr.model.TvDetails
import com.github.damontecres.wholphin.api.seerr.model.TvResult
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.data.model.SeerrPermission
import com.github.damontecres.wholphin.data.model.askAvailability
import com.github.damontecres.wholphin.data.model.hasPermission
import com.github.damontecres.wholphin.ui.detail.discover.SeerrProfile
import com.github.damontecres.wholphin.ui.detail.discover.SeerrRequestData
import com.github.damontecres.wholphin.ui.detail.discover.SeerrRootFolder
import com.github.damontecres.wholphin.ui.detail.discover.isAnime
import com.github.damontecres.wholphin.ui.detail.discover.str
import com.github.damontecres.wholphin.ui.formatBytes
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.toLocalDate
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

typealias SeerrSearchResult = SearchGet200ResponseResultsInner

/** How many pages of Seerr search to read at once (20 names each) */
private const val SEARCH_PAGES = 3

private fun plainName(text: String?): String =
    text
        .orEmpty()
        .lowercase()
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()

/**
 * Main access for the current Seerr server (if any)
 *
 * Exposes a [SeerrApiClient] for queries
 */
@Singleton
class SeerrService
    @Inject
    constructor(
        private val seerApi: SeerrApi,
        private val seerrServerRepository: SeerrServerRepository,
        private val imageUrlService: ImageUrlService,
    ) {
        val api: SeerrApiClient get() = seerApi.api

        val active get() = seerrServerRepository.active

        /**
         * Benflix: requests newest first, a page at a time, up to [max] (Seerr only hands out one page per call,
         * so a busy list used to stop at the first page)
         */
        suspend fun allRequests(
            filter: RequestApi.FilterRequestGet? = null,
            requestedBy: Int? = null,
            max: Int = MAX_REQUESTS,
        ): List<MediaRequest> {
            val all = mutableListOf<MediaRequest>()
            while (all.size < max) {
                val page =
                    api.requestApi
                        .requestGet(
                            take = REQUEST_PAGE,
                            skip = all.size,
                            filter = filter,
                            requestedBy = requestedBy,
                        ).results
                        .orEmpty()
                all += page
                if (page.size < REQUEST_PAGE) break
            }
            return all.take(max)
        }

        /**
         * Search for movies, shows and people. One page from Seerr is only 20 names, and a short or common
         * name (like "Human") can push the right show off it, so the first few pages are read together.
         * Names that match what was typed exactly come first, then the rest in Seerr's order.
         */
        suspend fun search(
            query: String,
            pages: Int = SEARCH_PAGES,
        ): List<SeerrSearchResult> =
            coroutineScope {
                var first = api.searchApi.searchGet(query = query, page = 1)
                // An empty answer is never trusted (Ben 2026-12-14: "the voice" found nothing while "The Voice"
                // found 901): one failed look had been kept and handed back for the same words. A second look in
                // other letters (THE VOICE), which means the same to the movie database but fits no kept answer.
                var asked = query
                val other = if (query.uppercase() != query) query.uppercase() else query.lowercase()
                if (first.results.isNullOrEmpty() && other != query) {
                    try {
                        val second = api.searchApi.searchGet(query = other, page = 1)
                        if (!second.results.isNullOrEmpty()) {
                            first = second
                            asked = other
                        }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Search: second look")
                    }
                }
                val last = minOf(pages, first.totalPages ?: 1)
                val more =
                    (2..last)
                        .map { page ->
                            async {
                                try {
                                    api.searchApi
                                        .searchGet(query = asked, page = page)
                                        .results
                                        .orEmpty()
                                } catch (ex: CancellationException) {
                                    throw ex
                                } catch (ex: Exception) {
                                    Timber.w(ex, "Search page %d", page)
                                    emptyList()
                                }
                            }
                        }.awaitAll()
                        .flatten()
                val all = (first.results.orEmpty() + more).distinctBy { "${it.mediaType}:${it.id}" }
                val typed = plainName(query).removePrefix("the ")

                // The very name you typed comes first: English ones, then the best known (the American "The Voice"
                // before its namesakes from other countries)
                fun exact(it: SeerrSearchResult) = plainName(it.title ?: it.name).removePrefix("the ") == typed
                all.sortedWith(
                    compareBy<SeerrSearchResult>(
                        { if (exact(it)) 0 else 1 },
                        { if (exact(it) && it.originalLanguage != null && it.originalLanguage != "en") 1 else 0 },
                        { if (exact(it)) -(it.popularity?.toString()?.toDoubleOrNull() ?: 0.0) else 0.0 },
                    ),
                )
            }

        /**
         * One Search (Ben 2026-12-26: porn and hentai stay out "unless they search for it"): the titles the movie
         * database keeps apart as porn. Angler hands them out only when asked for them; Seerr doesn't know the
         * question, which is the same as finding nothing. The caller keeps only the very name that was typed.
         */
        suspend fun explicitCalled(name: String): List<DiscoverItem> =
            withContext(WholphinDispatchers.IO) {
                val words =
                    java.net.URLEncoder
                        .encode(name, "UTF-8")
                        .replace("+", "%20")
                val text = api.getRaw("/search?query=$words&page=1&includeAdult=true") ?: return@withContext emptyList()
                (Json.parseToJsonElement(text).jsonObject["results"] as? JsonArray)
                    .orEmpty()
                    .mapNotNull { it as? JsonObject }
                    .filter { it["adult"].str() == "true" }
                    .mapNotNull { found ->
                        val type = SeerrItemType.fromString(found["mediaType"].str())
                        val status = ((found["mediaInfo"] as? JsonObject)?.get("status")).str()?.toIntOrNull()
                        DiscoverItem(
                            id = found["id"].str()?.toIntOrNull() ?: return@mapNotNull null,
                            type = type,
                            title = found["title"].str() ?: found["name"].str(),
                            subtitle = null,
                            overview = found["overview"].str(),
                            availability = SeerrAvailability.from(status) ?: SeerrAvailability.UNKNOWN,
                            releaseDate = toLocalDate(found["releaseDate"].str() ?: found["firstAirDate"].str()),
                            posterUrl = createImageUrl(ImageType.PRIMARY, found["posterPath"].str(), null),
                            backDropUrl = null,
                            logoUrl = null,
                            jellyfinItemId = null,
                            explicit = true,
                        )
                    }
            }

        /** Titles like one that isn't on Glowfin, for the row under a search for it */
        suspend fun like(item: DiscoverItem): List<DiscoverItem> =
            when (item.type) {
                SeerrItemType.MOVIE -> {
                    api.moviesApi
                        .movieMovieIdRecommendationsGet(movieId = item.id, page = 1)
                        .results
                        ?.map { createDiscoverItem(it) }
                }

                SeerrItemType.TV -> {
                    api.tvApi
                        .tvTvIdRecommendationsGet(tvId = item.id, page = 1)
                        .results
                        ?.map { createDiscoverItem(it) }
                }

                else -> {
                    null
                }
            }.orEmpty().filter { it.posterUrl != null && it.availability != SeerrAvailability.AVAILABLE }

        suspend fun discoverTv(page: Int = 1): List<DiscoverItem> =
            api.searchApi
                .discoverTvGet(page = page)
                .results
                ?.map { createDiscoverItem(it) }
                .orEmpty()

        suspend fun discoverMovies(page: Int = 1): List<DiscoverItem> =
            api.searchApi
                .discoverMoviesGet(page = page)
                .results
                ?.map { createDiscoverItem(it) }
                .orEmpty()

        suspend fun trending(page: Int = 1): List<DiscoverItem> =
            api.searchApi
                .discoverTrendingGet(page = page)
                .results
                ?.map { createDiscoverItem(it) }
                .orEmpty()

        suspend fun upcomingMovies(page: Int = 1): List<DiscoverItem> =
            api.searchApi
                .discoverMoviesUpcomingGet(page = page)
                .results
                ?.map { createDiscoverItem(it) }
                .orEmpty()

        suspend fun upcomingTv(page: Int = 1): List<DiscoverItem> =
            api.searchApi
                .discoverTvUpcomingGet(page = page)
                .results
                ?.map { createDiscoverItem(it) }
                .orEmpty()

        /**
         * Get [DiscoverItem]s similar to the JF items such as movies, series, or people
         *
         * If Seerr integration is not active, this short circuits to return null
         *
         * @return the discovered items or null if no Seerr server configured
         */
        suspend fun similar(item: BaseItem): List<DiscoverItem>? =
            if (KidsMode.isActive) {
                // Benflix: Kids never see Seerr's titles (they aren't rating-checked)
                emptyList()
            } else if (active.first()) {
                item.data.providerIds
                    ?.get("Tmdb")
                    ?.toIntOrNull()
                    ?.let {
                        when (item.type) {
                            BaseItemKind.MOVIE -> {
                                api.moviesApi
                                    .movieMovieIdSimilarGet(movieId = it)
                                    .results
                                    ?.map { createDiscoverItem(it) }
                            }

                            BaseItemKind.SERIES, BaseItemKind.SEASON, BaseItemKind.EPISODE -> {
                                api.tvApi
                                    .tvTvIdSimilarGet(tvId = it)
                                    .results
                                    ?.map { createDiscoverItem(it) }
                            }

                            BaseItemKind.PERSON -> {
                                personCredits(it)
                            }

                            else -> {
                                null
                            }
                        }
                    }.orEmpty()
            } else {
                null
            }

        /**
         * Benflix (Ben, 2026-11-16): the "Ask for similar" tab on a movie or show page. Only titles of the same
         * kind as this one: anime gets anime, cartoons get cartoons (non-Japanese animation), live action gets
         * live action. [AskMore.best] = TMDB's recommendations then its similar list (two pages each);
         * [AskMore.more] tops that up with popular titles of the same kind sharing this one's genres. Leaves out
         * blocklisted ones, repeats and what Seerr says is here; callers also run it through
         * BenflixLibraryTmdb.notOnBenflix for the real library check. Empty for Kids, null when Seerr
         * isn't connected (the tab then stays hidden).
         */
        suspend fun moreToAsk(item: BaseItem): AskMore? {
            if (KidsMode.isActive) return AskMore.EMPTY
            if (!active.first()) return null
            val tmdbId =
                item.data.providerIds
                    ?.get("Tmdb")
                    ?.toIntOrNull() ?: return AskMore.EMPTY
            val isMovie = item.type == BaseItemKind.MOVIE
            if (!isMovie && item.type != BaseItemKind.SERIES) return AskMore.EMPTY

            // What kind is this one? Seerr's details know the genres, keywords and language
            val details =
                runCatching {
                    api
                        .getRaw(if (isMovie) "/movie/$tmdbId" else "/tv/$tmdbId")
                        ?.let { Json.parseToJsonElement(it).jsonObject }
                }.getOrNull()
            val genreIds =
                (details?.get("genres") as? JsonArray)
                    .orEmpty()
                    .mapNotNull { (it as? JsonObject)?.get("id").str()?.toIntOrNull() }
            val jfGenres =
                item.data.genres
                    .orEmpty()
                    .map { it.lowercase() }
            val kind =
                when {
                    details != null && isAnime(details) -> AskKind.ANIME
                    details == null && "anime" in jfGenres -> AskKind.ANIME
                    ANIMATION in genreIds -> AskKind.CARTOON
                    details == null && "animation" in jfGenres -> AskKind.CARTOON
                    else -> AskKind.LIVE
                }

            fun sameKind(d: DiscoverItem): Boolean =
                when (kind) {
                    AskKind.ANIME -> d.isAnime
                    AskKind.CARTOON -> d.isAnimation && !d.isAnime
                    AskKind.LIVE -> !d.isAnimation
                }

            fun usable(d: DiscoverItem): Boolean =
                d.id != tmdbId &&
                    d.jellyfinItemId == null &&
                    d.availability != SeerrAvailability.AVAILABLE &&
                    d.availability != SeerrAvailability.PARTIALLY_AVAILABLE &&
                    d.availability != SeerrAvailability.BLOCKLISTED &&
                    d.posterUrl != null &&
                    sameKind(d)

            suspend fun page(
                recommended: Boolean,
                number: Int,
            ): List<DiscoverItem> =
                runCatching {
                    when {
                        isMovie && recommended -> {
                            api.moviesApi
                                .movieMovieIdRecommendationsGet(movieId = tmdbId, page = number)
                                .results
                                ?.map { createDiscoverItem(it) }
                        }

                        isMovie -> {
                            api.moviesApi
                                .movieMovieIdSimilarGet(movieId = tmdbId, page = number)
                                .results
                                ?.map { createDiscoverItem(it) }
                        }

                        recommended -> {
                            api.tvApi
                                .tvTvIdRecommendationsGet(tvId = tmdbId, page = number)
                                .results
                                ?.map { createDiscoverItem(it) }
                        }

                        else -> {
                            api.tvApi
                                .tvTvIdSimilarGet(tvId = tmdbId, page = number)
                                .results
                                ?.map { createDiscoverItem(it) }
                        }
                    }
                }.getOrNull().orEmpty()

            val best =
                (page(true, 1) + page(true, 2) + page(false, 1) + page(false, 2))
                    .filter(::usable)
                    .distinctBy { it.id }
                    .take(30)

            // Top up with popular titles of the same kind sharing this one's main genres (TMDB: "," = all of them)
            val mainGenres = genreIds.filter { it != ANIMATION }.take(2)
            val genreSets =
                buildList {
                    if (mainGenres.size > 1) add(mainGenres.joinToString(","))
                    mainGenres.firstOrNull()?.let { add(it.toString()) }
                    if (isEmpty()) add(null)
                }.map { genres ->
                    if (kind == AskKind.CARTOON) listOfNotNull(ANIMATION.toString(), genres).joinToString(",") else genres
                }.let {
                    // Plain Animation too, so anime and cartoons still fill up when the genre mix is thin
                    if (kind == AskKind.LIVE) it else it + ANIMATION.toString()
                }
            val keywords = if (kind == AskKind.ANIME) ANIME_KEYWORD.toString() else null
            val seen = best.map { it.id }.toSet()
            val more =
                genreSets
                    .flatMap { genres -> listOf(1, 2).map { genres to it } }
                    .flatMap { (genres, number) ->
                        runCatching {
                            if (isMovie) {
                                api.searchApi
                                    .discoverMoviesGet(
                                        page = number,
                                        genre = genres,
                                        keywords = keywords,
                                        sortBy = "popularity.desc",
                                        voteCountGte = 30,
                                    ).results
                                    ?.map { createDiscoverItem(it) }
                            } else {
                                api.searchApi
                                    .discoverTvGet(
                                        page = number,
                                        genre = genres,
                                        keywords = keywords,
                                        sortBy = "popularity.desc",
                                        voteCountGte = 30,
                                    ).results
                                    ?.map { createDiscoverItem(it) }
                            }
                        }.getOrNull().orEmpty()
                    }.filter { usable(it) && it.id !in seen }
                    .distinctBy { it.id }
                    .take(30)
            return AskMore(kind = kind, best = best, more = more)
        }

        /**
         * Get the combined movie & TV credits of a person as [DiscoverItem]s
         *
         * The two lists returned by the API are merged, de-duplicated by id since a person can be
         * both cast and crew on the same title, and sorted by release date descending with undated
         * entries last
         */
        suspend fun personCredits(personId: Int): List<DiscoverItem> =
            if (KidsMode.isActive) {
                emptyList()
            } else {
                loadPersonCredits(personId)
            }

        private suspend fun loadPersonCredits(personId: Int): List<DiscoverItem> =
            api.personApi
                .personPersonIdCombinedCreditsGet(personId = personId)
                .let { credits ->
                    val cast = credits.cast?.map { createDiscoverItem(it) }.orEmpty()
                    val crew = credits.crew?.map { createDiscoverItem(it) }.orEmpty()
                    (cast + crew)
                        .distinctBy { it.id }
                        .sortedByDescending { it.releaseDate }
                }

        /**
         * Create a [DiscoverItem] for a person in the library so that the full grid of their
         * credits can be opened from their page
         *
         * @return the item or null if the person has no TMDB id
         */
        fun discoverPerson(item: BaseItem): DiscoverItem? =
            item.data.providerIds
                ?.get("Tmdb")
                ?.toIntOrNull()
                ?.let {
                    DiscoverItem(
                        id = it,
                        type = SeerrItemType.PERSON,
                        title = item.name,
                        subtitle = null,
                        overview = item.data.overview,
                        availability = SeerrAvailability.UNKNOWN,
                        releaseDate = null,
                        posterUrl = null,
                        backDropUrl = null,
                        logoUrl = null,
                        jellyfinItemId = null,
                    )
                }

        suspend fun getTvSeries(item: BaseItem): TvDetails? =
            if (active.first()) {
                item.data.providerIds
                    ?.get("Tmdb")
                    ?.toIntOrNull()
                    ?.let { tvId ->
                        api.tvApi.tvTvIdGet(tvId = tvId)
                    }
            } else {
                null
            }

        suspend fun createImageUrl(
            imageType: ImageType,
            path: String?,
            mediaInfo: MediaInfo?,
            backdropHeight: Int = 1080,
            backdropWidth: Int = 1920,
        ): String? {
            if (mediaInfo != null) {
                val itemId = mediaInfo.jellyfinId
                if (itemId != null) {
                    return imageUrlService.getItemImageUrl(
                        itemId = itemId,
                        imageType = imageType,
                    )
                }
            }
            return path?.takeIf { it.isNotNullOrBlank() }?.let {
                val current = seerrServerRepository.current.firstOrNull() ?: return null
                val cacheImages = current.serverConfig.cacheImages == true
                val base =
                    if (cacheImages) {
                        current.server.url.removeSuffix("/") + "/imageproxy/tmdb"
                    } else {
                        "https://image.tmdb.org"
                    }
                val prefix =
                    when (imageType) {
                        ImageType.PRIMARY -> "/t/p/w500"
                        ImageType.BACKDROP -> "/t/p/w${backdropWidth}_and_h${backdropHeight}_multi_faces"
                        else -> throw IllegalArgumentException("Image type not supported: $imageType")
                    }
                return "${base}${prefix}$path"
            }
        }

        /**
         * Benflix: the quality/folder choices are optional extras. Through Jellyfin Enhanced Seerr's
         * service settings can't be reached (it answers 400), and any other failure shouldn't block a
         * request either, so both just fall back to Seerr's own defaults.
         */
        suspend fun getProfilesAndFolders(type: SeerrItemType): SeerrRequestData {
            if (api.viaJellyfin) return SeerrRequestData()
            return try {
                loadProfilesAndFolders(type)
            } catch (ex: kotlinx.coroutines.CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "No quality/folder choices, using Seerr defaults")
                SeerrRequestData()
            }
        }

        private suspend fun loadProfilesAndFolders(type: SeerrItemType): SeerrRequestData {
            var result = SeerrRequestData()
            val current = seerrServerRepository.current.firstOrNull()
            if (current != null && current.config.hasPermission(SeerrPermission.REQUEST_ADVANCED)) {
                if (type == SeerrItemType.MOVIE) {
                    val radarrs = api.serviceApi.serviceRadarrGet()
                    val radarr =
                        radarrs.firstOrNull { it.isDefault && !it.is4k }
                            ?: radarrs.firstOrNull { !it.is4k }
                    val radarr4k =
                        radarrs.firstOrNull { it.isDefault && it.is4k }
                            ?: radarrs.firstOrNull { it.is4k }

                    if (radarr != null && radarr.id != null) {
                        val settings = api.serviceApi.serviceRadarrRadarrIdGet(radarr.id)

                        setProfilesAndFolder(
                            settings.profiles,
                            settings.rootFolders,
                            settings.server?.activeProfileId,
                            settings.server?.activeDirectory,
                        ) { profiles, rootFolders ->
                            result =
                                result.copy(
                                    serverId = radarr.id,
                                    profiles = profiles,
                                    rootFolders = rootFolders,
                                )
                        }
                    }
                    if (radarr4k != null && radarr4k.id != null) {
                        val settings = api.serviceApi.serviceRadarrRadarrIdGet(radarr4k.id)
                        setProfilesAndFolder(
                            settings.profiles,
                            settings.rootFolders,
                            settings.server?.activeProfileId,
                            settings.server?.activeDirectory,
                        ) { profiles, rootFolders ->
                            result =
                                result.copy(
                                    server4kId = radarr4k.id,
                                    profiles4k = profiles,
                                    rootFolders4k = rootFolders,
                                )
                        }
                    }
                } else {
                    val sonarrs = api.serviceApi.serviceSonarrGet()
                    val sonarr =
                        sonarrs.firstOrNull { it.isDefault && !it.is4k }
                            ?: sonarrs.firstOrNull { !it.is4k }
                    val sonarr4k =
                        sonarrs.firstOrNull { it.isDefault && it.is4k }
                            ?: sonarrs.firstOrNull { it.is4k }

                    if (sonarr != null && sonarr.id != null) {
                        val settings = api.serviceApi.serviceSonarrSonarrIdGet(sonarr.id)

                        setProfilesAndFolder(
                            settings.profiles,
                            settings.rootFolders,
                            settings.server?.activeProfileId,
                            settings.server?.activeDirectory,
                        ) { profiles, rootFolders ->
                            result =
                                result.copy(
                                    serverId = sonarr.id,
                                    profiles = profiles,
                                    rootFolders = rootFolders,
                                )
                        }
                    }
                    if (sonarr4k != null && sonarr4k.id != null) {
                        val settings = api.serviceApi.serviceSonarrSonarrIdGet(sonarr4k.id)
                        setProfilesAndFolder(
                            settings.profiles,
                            settings.rootFolders,
                            settings.server?.activeProfileId,
                            settings.server?.activeDirectory,
                        ) { profiles, rootFolders ->
                            result =
                                result.copy(
                                    server4kId = sonarr4k.id,
                                    profiles4k = profiles,
                                    rootFolders4k = rootFolders,
                                )
                        }
                    }
                }
            }
            return result
        }

        private fun setProfilesAndFolder(
            profiles: List<ServiceProfile>?,
            rootFolders: List<RootFolder>?,
            activeProfileId: Int?,
            activeDirectory: String?,
            setter: (List<SeerrProfile>, List<SeerrRootFolder>) -> Unit,
        ) {
            val profiles =
                profiles.orEmpty().mapNotNull {
                    if (it.id != null && it.name != null) {
                        SeerrProfile(it.id, it.name, activeProfileId == it.id)
                    } else {
                        null
                    }
                }
            val rootFolders =
                rootFolders.orEmpty().mapNotNull {
                    if (it.id != null && it.path != null) {
                        val freeSpace = it.freeSpace?.let { formatBytes(it) } ?: ""
                        SeerrRootFolder(it.id, it.path, freeSpace, activeDirectory == it.path)
                    } else {
                        null
                    }
                }
            setter.invoke(profiles, rootFolders)
        }

        suspend fun createDiscoverItem(item: Any): DiscoverItem =
            when (item) {
                is MovieResult -> createDiscoverItem(item)
                is MovieDetails -> createDiscoverItem(item)
                is TvResult -> createDiscoverItem(item)
                is TvDetails -> createDiscoverItem(item)
                is SeerrSearchResult -> createDiscoverItem(item)
                is CreditCast -> createDiscoverItem(item)
                is CreditCrew -> createDiscoverItem(item)
                else -> throw IllegalArgumentException("Unsupported type ${item::class.qualifiedName}")
            }

        suspend fun createDiscoverItem(movie: MovieResult): DiscoverItem =
            DiscoverItem(
                id = movie.id,
                type = SeerrItemType.MOVIE,
                title = movie.title,
                subtitle = null,
                overview = movie.overview,
                availability = movie.mediaInfo.askAvailability(),
                releaseDate = toLocalDate(movie.releaseDate),
                posterUrl = createImageUrl(ImageType.PRIMARY, movie.posterPath, movie.mediaInfo),
                backDropUrl = createImageUrl(ImageType.BACKDROP, movie.backdropPath, movie.mediaInfo),
                logoUrl = createImageUrl(ImageType.LOGO, null, movie.mediaInfo),
                jellyfinItemId = movie.mediaInfo?.jellyfinId,
                score =
                    movie.voteAverage
                        ?.toString()
                        ?.toDoubleOrNull()
                        ?.takeIf { it > 0 },
                isAnime = movie.genreIds?.contains(16) == true && movie.originalLanguage == "ja",
                isAnimation = movie.genreIds?.contains(16) == true,
            )

        suspend fun createDiscoverItem(movie: MovieDetails): DiscoverItem =
            DiscoverItem(
                id = movie.id ?: -1,
                type = SeerrItemType.MOVIE,
                title = movie.title,
                subtitle = null,
                overview = movie.overview,
                availability = movie.mediaInfo.askAvailability(),
                releaseDate = toLocalDate(movie.releaseDate),
                posterUrl = createImageUrl(ImageType.PRIMARY, movie.posterPath, movie.mediaInfo),
                backDropUrl = createImageUrl(ImageType.BACKDROP, movie.backdropPath, movie.mediaInfo),
                logoUrl = createImageUrl(ImageType.LOGO, null, movie.mediaInfo),
                jellyfinItemId = movie.mediaInfo?.jellyfinId,
            )

        suspend fun createDiscoverItem(tv: TvResult): DiscoverItem =
            DiscoverItem(
                id = tv.id!!,
                type = SeerrItemType.TV,
                title = tv.name,
                subtitle = null,
                overview = tv.overview,
                availability = tv.mediaInfo.askAvailability(),
                releaseDate = toLocalDate(tv.firstAirDate),
                posterUrl = createImageUrl(ImageType.PRIMARY, tv.posterPath, tv.mediaInfo),
                backDropUrl = createImageUrl(ImageType.BACKDROP, tv.backdropPath, tv.mediaInfo),
                logoUrl = createImageUrl(ImageType.LOGO, null, tv.mediaInfo),
                jellyfinItemId = tv.mediaInfo?.jellyfinId,
                score =
                    tv.voteAverage
                        ?.toString()
                        ?.toDoubleOrNull()
                        ?.takeIf { it > 0 },
                isAnime = tv.genreIds?.contains(16) == true && tv.originalLanguage == "ja",
                isAnimation = tv.genreIds?.contains(16) == true,
            )

        suspend fun createDiscoverItem(tv: TvDetails): DiscoverItem =
            DiscoverItem(
                id = tv.id!!,
                type = SeerrItemType.TV,
                title = tv.name,
                subtitle = null,
                overview = tv.overview,
                availability = tv.mediaInfo.askAvailability(),
                releaseDate = toLocalDate(tv.firstAirDate),
                posterUrl = createImageUrl(ImageType.PRIMARY, tv.posterPath, tv.mediaInfo),
                backDropUrl = createImageUrl(ImageType.BACKDROP, tv.backdropPath, tv.mediaInfo),
                logoUrl = createImageUrl(ImageType.LOGO, null, tv.mediaInfo),
                jellyfinItemId = tv.mediaInfo?.jellyfinId,
            )

        suspend fun createDiscoverItem(search: SeerrSearchResult): DiscoverItem =
            DiscoverItem(
                id = search.id,
                type = SeerrItemType.fromString(search.mediaType),
                title = search.title ?: search.name,
                subtitle = null,
                overview = search.overview,
                availability = search.mediaInfo.askAvailability(),
                releaseDate = toLocalDate(search.releaseDate ?: search.firstAirDate),
                posterUrl = createImageUrl(ImageType.PRIMARY, search.posterPath, search.mediaInfo),
                backDropUrl = createImageUrl(ImageType.BACKDROP, search.backdropPath, search.mediaInfo),
                logoUrl = createImageUrl(ImageType.LOGO, null, search.mediaInfo),
                jellyfinItemId = search.mediaInfo?.jellyfinId,
                isAnime = search.genreIds?.contains(16) == true && search.originalLanguage == "ja",
                isAnimation = search.genreIds?.contains(16) == true,
                popularity = search.popularity?.toString()?.toDoubleOrNull(),
                country = search.originCountry?.firstOrNull(),
                english = search.originalLanguage == null || search.originalLanguage == "en",
                explicit = search.adult == true,
            )

        suspend fun createDiscoverItem(credit: CreditCast): DiscoverItem =
            DiscoverItem(
                id = credit.id!!,
                type = SeerrItemType.fromString(credit.mediaType, SeerrItemType.PERSON),
                title = credit.name ?: credit.title,
                subtitle = credit.character,
                overview = credit.overview,
                availability = credit.mediaInfo.askAvailability(),
                releaseDate = toLocalDate(credit.releaseDate ?: credit.firstAirDate),
                posterUrl =
                    createImageUrl(
                        ImageType.PRIMARY,
                        credit.posterPath ?: credit.profilePath,
                        credit.mediaInfo,
                    ),
                backDropUrl =
                    createImageUrl(
                        ImageType.BACKDROP,
                        credit.backdropPath,
                        credit.mediaInfo,
                    ),
                logoUrl = createImageUrl(ImageType.LOGO, null, credit.mediaInfo),
                jellyfinItemId = credit.mediaInfo?.jellyfinId,
            )

        suspend fun createDiscoverItem(credit: CreditCrew): DiscoverItem =
            DiscoverItem(
                id = credit.id!!,
                type = SeerrItemType.fromString(credit.mediaType, SeerrItemType.PERSON),
                title = credit.name ?: credit.title,
                subtitle = credit.job,
                overview = credit.overview,
                availability = credit.mediaInfo.askAvailability(),
                releaseDate = toLocalDate(credit.releaseDate ?: credit.firstAirDate),
                posterUrl =
                    createImageUrl(
                        ImageType.PRIMARY,
                        credit.posterPath ?: credit.profilePath,
                        credit.mediaInfo,
                    ),
                backDropUrl =
                    createImageUrl(
                        ImageType.BACKDROP,
                        credit.backdropPath,
                        credit.mediaInfo,
                    ),
                logoUrl = createImageUrl(ImageType.LOGO, null, credit.mediaInfo),
                jellyfinItemId = credit.mediaInfo?.jellyfinId,
            )
    }

/** Benflix: how many requests are fetched at most, and how many per call */
const val MAX_REQUESTS = 500
private const val REQUEST_PAGE = 100

/**
 * Benflix: whether what this request asked for is on Benflix. A movie, or a show asked for as a whole, goes by
 * the title. A show asked for by season goes by those seasons, so it counts as here once they're all in, even
 * while other seasons are still missing (Seerr then says "partially available").
 *
 * @param mediaSeasons the show's seasons from Seerr's details (the request list often leaves them out)
 */
fun MediaRequest.requestedArrived(mediaSeasons: List<Season>? = media?.seasons): Boolean {
    if (media?.status == SeerrAvailability.AVAILABLE.status) return true
    if (SeerrItemType.fromString(type) == SeerrItemType.MOVIE) return false
    val wanted = seasons.orEmpty().mapNotNull { it.seasonNumber }
    if (wanted.isEmpty()) return false
    val fourK = is4k == true
    val here =
        mediaSeasons
            .orEmpty()
            .filter { (if (fourK) it.status4k else it.status) == SeerrAvailability.AVAILABLE.status }
            .mapNotNull { it.seasonNumber }
            .toSet()
    return wanted.all { it in here }
}

val MediaInfo.jellyfinId: UUID?
    get() = jellyfinMediaId4k?.toUUIDOrNull() ?: jellyfinMediaId?.toUUIDOrNull()

val MediaInfo.jellyfinIdAsString: String?
    get() = jellyfinMediaId4k ?: jellyfinMediaId

/** Benflix: which kind of title the "Ask for similar" tab sticks to */
enum class AskKind(
    val label: String,
) {
    ANIME("anime"),
    CARTOON("cartoons"),
    LIVE("live action"),
}

/** Benflix: the "Ask for similar" tab's two rows (see SeerrService.moreToAsk) */
data class AskMore(
    val kind: AskKind,
    val best: List<DiscoverItem>,
    val more: List<DiscoverItem>,
) {
    val isEmpty get() = best.isEmpty() && more.isEmpty()

    companion object {
        val EMPTY = AskMore(AskKind.LIVE, emptyList(), emptyList())
    }
}

private const val ANIMATION = 16
private const val ANIME_KEYWORD = 210024
